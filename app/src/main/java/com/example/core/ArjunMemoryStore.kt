package com.example.core

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Locale
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Unicode-aware tokenizer matching ARJUN's retrieval design:
 * - NFKC normalization + case-folding
 * - Keeps Letters (L), Combining Marks (M — required for Devanagari/Hindi matras), and Numbers (N)
 * - Removes common English and Hinglish stop words
 */
object ArjunTokenizer {
    private val stopWords = setOf(
        "a", "the", "is", "of", "for", "on", "my", "me", "and", "to", "what",
        "in", "i", "are", "was", "from", "with", "please", "how", "do", "you",
        "hai", "ka", "ki", "ke",
        "है", "का", "की", "के", "क्या"
    )

    private val whitespaceRegex = Regex("\\s+")

    fun terms(text: String): Set<String> {
        if (text.isBlank()) return emptySet()
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val cleaned = StringBuilder(normalized.length)
        var i = 0
        while (i < normalized.length) {
            val cp = normalized.codePointAt(i)
            val charCount = Character.charCount(cp)
            if (isTermCodePoint(cp)) {
                cleaned.appendCodePoint(cp)
            } else {
                cleaned.append(' ')
            }
            i += charCount
        }
        return cleaned.toString()
            .split(whitespaceRegex)
            .filter { it.isNotEmpty() && it !in stopWords }
            .toSet()
    }

    private fun isTermCodePoint(cp: Int): Boolean {
        return when (Character.getType(cp).toByte()) {
            Character.UPPERCASE_LETTER,
            Character.LOWERCASE_LETTER,
            Character.TITLECASE_LETTER,
            Character.MODIFIER_LETTER,
            Character.OTHER_LETTER,
            Character.NON_SPACING_MARK,
            Character.ENCLOSING_MARK,
            Character.COMBINING_SPACING_MARK,
            Character.DECIMAL_DIGIT_NUMBER,
            Character.LETTER_NUMBER,
            Character.OTHER_NUMBER -> true
            else -> false
        }
    }
}

data class ArjunMemoryHit(
    val id: Long,
    val text: String,
    val matchCount: Int,
    val feedbackScore: Int = 0
)

data class ArjunFileRecord(
    val id: Long,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256Hex: String,
    val createdAt: Long,
    val updatedAt: Long
)

data class ArjunSaveFileResult(
    val record: ArjunFileRecord,
    val isDuplicate: Boolean
)

data class ArjunExportedFile(
    val record: ArjunFileRecord,
    val outputFile: File,
    val integrityVerified: Boolean
)

data class ArjunHistoryEntry(
    val id: Long,
    val command: String,
    val status: String,
    val summary: String,
    val createdAt: Long
)

data class ArjunRecoveryJob(
    val id: Long,
    val action: String,
    val targetSummary: String,
    val status: String,
    val payload: String,
    val createdAt: Long,
    val updatedAt: Long
)

data class ArjunHealthStatus(
    val profile: String,
    val project: String,
    val dbName: String,
    val dbExists: Boolean,
    val keyValidated: Boolean,
    val noteCount: Int,
    val fileCount: Int,
    val pendingJobCount: Int,
    val historyCount: Int,
    val integrityOk: Boolean,
    val integrityMessage: String,
    val nativeModelHasKeyAccess: Boolean = false
)

/**
 * Manages the per-device 32-byte ARJUN master key wrapped at rest by Android Keystore
 * AES-256-GCM via [EncryptedVaultHelper]. Fails closed if the wrapped key file is corrupted
 * or cannot be decrypted.
 */
object ArjunKeyManager {
    private const val DIR_NAME = "arjun"
    private const val KEY_FILE_NAME = "arjun.key"
    private const val MASTER_KEY_BYTES = 32
    private val keyLock = Any()

    fun rootDir(context: Context): File = File(context.filesDir, DIR_NAME).apply { mkdirs() }

    fun scopedDbFile(
        rootDir: File,
        masterKey: ByteArray,
        profile: String,
        project: String
    ): File {
        val normProfile = profile.ifBlank { "default" }
        val normProject = project.ifBlank { "general" }
        val fileHash = ArjunMemory.computeDbFileHash(masterKey, normProfile, normProject)
        return File(rootDir, "$fileHash.db")
    }

    fun openScoped(
        context: Context,
        profile: String,
        project: String
    ): Result<ArjunMemory> = runCatching {
        val dir = rootDir(context)
        val masterKey = getOrCreateMasterKey(dir)
        ArjunMemory(
            rootDir = dir,
            masterKey = masterKey,
            profile = profile.ifBlank { "default" },
            project = project.ifBlank { "general" }
        )
    }

    /**
     * One-time, lossless, non-destructive migration from a legacy (profile, project) DB
     * (derived from mutable userName / project.name) into a stable scope DB
     * (e.g. "default" / "project-<id>" or "general").
     *
     * Records migrated opaque DB hashes in migrated_scopes.json (no plaintext names) so
     * notes forgotten later are never resurrected from the untouched legacy DB.
     */
    fun migrateLegacyScopeIfPresent(
        context: Context,
        legacyProfile: String,
        legacyProject: String,
        targetProfile: String,
        targetProject: String
    ): Result<Int> = runCatching {
        synchronized(keyLock) {
            val dir = rootDir(context)
            val normLegacyProfile = legacyProfile.ifBlank { "default" }
            val normLegacyProject = legacyProject.ifBlank { "general" }
            val normTargetProfile = targetProfile.ifBlank { "default" }
            val normTargetProject = targetProject.ifBlank { "general" }
            if (normLegacyProfile == normTargetProfile && normLegacyProject == normTargetProject) {
                return@runCatching 0
            }

            val keyFile = File(dir, KEY_FILE_NAME)
            if (!keyFile.exists()) return@runCatching 0
            val masterKey = getOrCreateMasterKey(dir)

            val legacyHash = ArjunMemory.computeDbFileHash(masterKey, normLegacyProfile, normLegacyProject)
            val targetHash = ArjunMemory.computeDbFileHash(masterKey, normTargetProfile, normTargetProject)
            val legacyFile = File(dir, "$legacyHash.db")
            if (!legacyFile.exists() || legacyHash == targetHash) return@runCatching 0

            val markerKey = "$legacyHash->$targetHash"
            val markerFile = File(dir, MIGRATED_SCOPES_FILE)
            val markers = runCatching {
                if (markerFile.isFile) JSONObject(markerFile.readText(StandardCharsets.UTF_8)) else JSONObject()
            }.getOrDefault(JSONObject())
            if (markers.optBoolean(markerKey, false)) return@runCatching 0

            var migratedCount = 0
            ArjunMemory(dir, masterKey, normLegacyProfile, normLegacyProject).use { legacyMem ->
                val legacyNotes = legacyMem.listAllNotesWithFeedback()
                val legacyFiles = legacyMem.listFiles()
                if (legacyNotes.isNotEmpty() || legacyFiles.isNotEmpty()) {
                    ArjunMemory(dir, masterKey, normTargetProfile, normTargetProject).use { targetMem ->
                        val existingTexts = targetMem.listAllNotesWithFeedback()
                            .mapTo(HashSet()) { it.first }
                        for ((text, score) in legacyNotes) {
                            if (text.isBlank() || existingTexts.contains(text)) continue
                            val newIds = targetMem.save(text)
                            if (score != 0 && newIds.isNotEmpty()) {
                                targetMem.recordNoteFeedback(newIds, score)
                            }
                            existingTexts.add(text)
                            migratedCount += newIds.size
                        }
                        for (fileRec in legacyFiles) {
                            val payload = legacyMem.readFileBytes(fileRec.id) ?: continue
                            val saveRes = targetMem.saveFile(payload.first.name, payload.first.mimeType, payload.second)
                            if (!saveRes.isDuplicate) migratedCount += 1
                        }
                    }
                }
            }

            markers.put(markerKey, true)
            val tmp = File(dir, "$MIGRATED_SCOPES_FILE.${UUID.randomUUID()}.tmp")
            try {
                tmp.writeText(markers.toString(), StandardCharsets.UTF_8)
                if (!tmp.renameTo(markerFile)) {
                    markerFile.writeText(markers.toString(), StandardCharsets.UTF_8)
                    tmp.delete()
                }
            } catch (e: Exception) {
                tmp.delete()
                throw e
            }
            migratedCount
        }
    }

    private const val MIGRATED_SCOPES_FILE = "migrated_scopes.json"

    fun getOrCreateMasterKey(dir: File): ByteArray = synchronized(keyLock) {
        dir.mkdirs()
        val keyFile = File(dir, KEY_FILE_NAME)
        if (keyFile.exists()) {
            val wrapped = keyFile.readText(StandardCharsets.UTF_8).trim()
            val decryptedHex = EncryptedVaultHelper.decryptStrict(wrapped)
                .getOrElse { throw IllegalStateException("ARJUN encryption key could not be unlocked.", it) }
            val bytes = hexToBytes(decryptedHex)
            if (bytes.size != MASTER_KEY_BYTES) {
                throw IllegalStateException("ARJUN encryption key file is invalid or truncated.")
            }
            return bytes
        }

        val fresh = ByteArray(MASTER_KEY_BYTES).also { SecureRandom().nextBytes(it) }
        val wrapped = EncryptedVaultHelper.encrypt(bytesToHex(fresh))
        val tmp = File(dir, "$KEY_FILE_NAME.${UUID.randomUUID()}.tmp")
        try {
            tmp.writeText(wrapped, StandardCharsets.UTF_8)
            if (!tmp.renameTo(keyFile)) {
                keyFile.writeText(wrapped, StandardCharsets.UTF_8)
                tmp.delete()
            }
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
        return fresh
    }

    fun deleteAll(context: Context): Boolean = synchronized(keyLock) {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) return true
        dir.deleteRecursively()
    }

    internal fun bytesToHex(bytes: ByteArray): String {
        val hexChars = CharArray(bytes.size * 2)
        val digits = "0123456789abcdef"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            hexChars[i * 2] = digits[v ushr 4]
            hexChars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(hexChars)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0) { "Invalid hex length" }
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) {
            val hi = clean[i * 2].digitToInt(16)
            val lo = clean[i * 2 + 1].digitToInt(16)
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }
}

/**
 * Standalone encrypted local memory store (Kotlin port of ARJUN):
 * - Scoped per (masterKey, profile, project) with HMAC-SHA256 derived content key, index key, and DB filename
 * - SQLite with foreign_keys=ON, secure_delete=ON, temp_store=MEMORY
 * - Chunked at 800 characters with 60-character overlap (surrogate-pair safe for emoji)
 * - AES-256-GCM encryption with 12-byte random nonce and row ID bound as AAD
 * - Blind HMAC-SHA256 term index so neither notes nor search keywords appear in plaintext on disk
 * - Strict decryption: tampered blobs throw [AEADBadTagException] instead of returning placeholders
 */
class ArjunMemory(
    rootDir: File,
    masterKey: ByteArray,
    val profile: String,
    val project: String
) : AutoCloseable {

    private val contentKeyBytes: ByteArray
    private val indexKeyBytes: ByteArray
    val dbFile: File
    private val db: SQLiteDatabase

    init {
        require(masterKey.size == 32) { "ARJUN master key must be 32 bytes." }
        rootDir.mkdirs()
        val scope = JSONArray().put(profile).put(project).toString().toByteArray(StandardCharsets.UTF_8)
        contentKeyBytes = deriveKey(masterKey, "content", scope)
        indexKeyBytes = deriveKey(masterKey, "index", scope)
        val fileHash = computeDbFileHash(masterKey, profile, project)
        dbFile = File(rootDir, "$fileHash.db")

        db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        // On Android SQLite, PRAGMAs that return a row (like secure_delete) must use rawQuery, not execSQL.
        db.setForeignKeyConstraintsEnabled(true)
        db.rawQuery("PRAGMA secure_delete = ON", null).use { it.moveToFirst() }
        db.rawQuery("PRAGMA temp_store = MEMORY", null).use { it.moveToFirst() }
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS notes (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "body BLOB" +
                ")"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS tags (" +
                "term BLOB, " +
                "id INTEGER REFERENCES notes(id) ON DELETE CASCADE, " +
                "PRIMARY KEY(term, id)" +
                ")"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS bynote ON tags(id)")
        // Additive v0.16 tables — existing notes & tags are preserved untouched.
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS files (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "meta_blob BLOB NOT NULL, " +
                "sha256_tag BLOB NOT NULL, " +
                "size_bytes INTEGER NOT NULL, " +
                "created_at INTEGER NOT NULL, " +
                "updated_at INTEGER NOT NULL" +
                ")"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_files_sha ON files(sha256_tag)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS file_chunks (" +
                "file_id INTEGER NOT NULL REFERENCES files(id) ON DELETE CASCADE, " +
                "chunk_index INTEGER NOT NULL, " +
                "body BLOB NOT NULL, " +
                "PRIMARY KEY(file_id, chunk_index)" +
                ")"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS command_history (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "command_blob BLOB NOT NULL, " +
                "status TEXT NOT NULL, " +
                "created_at INTEGER NOT NULL" +
                ")"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS recovery_jobs (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "job_blob BLOB NOT NULL, " +
                "status TEXT NOT NULL, " +
                "created_at INTEGER NOT NULL, " +
                "updated_at INTEGER NOT NULL" +
                ")"
        )
        // Additive self-improvement feedback tables (zero extra RAM; cascades on /Forget).
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS note_feedback (" +
                "note_id INTEGER PRIMARY KEY REFERENCES notes(id) ON DELETE CASCADE, " +
                "score INTEGER NOT NULL DEFAULT 0, " +
                "updated_at INTEGER NOT NULL" +
                ")"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS reply_feedback (" +
                "msg_key BLOB PRIMARY KEY, " +
                "vote INTEGER NOT NULL, " +
                "updated_at INTEGER NOT NULL" +
                ")"
        )
    }

    fun save(text: String): List<Long> {
        if (text.isBlank()) return emptyList()
        val ids = mutableListOf<Long>()
        val chunks = chunkText(text)
        db.beginTransaction()
        try {
            val insertNote = db.compileStatement("INSERT INTO notes(body) VALUES(NULL)")
            val updateNote = db.compileStatement("UPDATE notes SET body = ? WHERE id = ?")
            val insertTag = db.compileStatement("INSERT OR IGNORE INTO tags(term, id) VALUES(?, ?)")
            try {
                for (chunk in chunks) {
                    val id = insertNote.executeInsert()
                    if (id <= 0L) throw IllegalStateException("Failed to insert ARJUN note row.")
                    val encrypted = encryptChunk(chunk, id)
                    updateNote.clearBindings()
                    updateNote.bindBlob(1, encrypted)
                    updateNote.bindLong(2, id)
                    updateNote.executeUpdateDelete()

                    for (term in ArjunTokenizer.terms(chunk)) {
                        insertTag.clearBindings()
                        insertTag.bindBlob(1, hmacSha256(indexKeyBytes, term.toByteArray(StandardCharsets.UTF_8)))
                        insertTag.bindLong(2, id)
                        insertTag.executeInsert()
                    }
                    ids += id
                }
            } finally {
                insertNote.close()
                updateNote.close()
                insertTag.close()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return ids
    }

    fun find(query: String): List<ArjunMemoryHit> {
        val queryTerms = ArjunTokenizer.terms(query)
        if (queryTerms.isEmpty()) return emptyList()

        val matched = mutableListOf<Triple<Long, Int, Int>>()
        db.beginTransaction()
        try {
            db.execSQL("CREATE TEMP TABLE IF NOT EXISTS query(term BLOB PRIMARY KEY)")
            db.execSQL("DELETE FROM query")
            val insertQueryTerm = db.compileStatement("INSERT OR IGNORE INTO query(term) VALUES(?)")
            try {
                for (term in queryTerms) {
                    insertQueryTerm.clearBindings()
                    insertQueryTerm.bindBlob(1, hmacSha256(indexKeyBytes, term.toByteArray(StandardCharsets.UTF_8)))
                    insertQueryTerm.executeInsert()
                }
            } finally {
                insertQueryTerm.close()
            }

            db.rawQuery(
                "SELECT tags.id, COUNT(*) AS hits, COALESCE(fb.score, 0) AS fb_score " +
                    "FROM tags JOIN query USING(term) " +
                    "LEFT JOIN note_feedback fb ON fb.note_id = tags.id " +
                    "GROUP BY tags.id " +
                    "ORDER BY (hits * 3 + fb_score) DESC, hits DESC, tags.id DESC",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    matched += Triple(cursor.getLong(0), cursor.getInt(1), cursor.getInt(2))
                }
            }
            db.execSQL("DELETE FROM query")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        val results = ArrayList<ArjunMemoryHit>(matched.size)
        for ((id, matchCount, fbScore) in matched) {
            val body = readNoteBlob(id) ?: continue
            val plain = decryptChunk(body, id)
            results += ArjunMemoryHit(id = id, text = plain, matchCount = matchCount, feedbackScore = fbScore)
        }
        return results
    }

    fun listRecent(limit: Int = 20): List<ArjunMemoryHit> {
        val safeLimit = limit.coerceIn(1, 100)
        val rows = mutableListOf<Pair<Long, ByteArray>>()
        db.rawQuery(
            "SELECT id, body FROM notes ORDER BY id DESC LIMIT ?",
            arrayOf(safeLimit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val blob = cursor.getBlob(1) ?: continue
                rows += id to blob
            }
        }
        return rows.map { (id, blob) ->
            ArjunMemoryHit(id = id, text = decryptChunk(blob, id), matchCount = 0)
        }
    }

    fun context(query: String, budgetChars: Int): List<ArjunMemoryHit> {
        if (budgetChars <= 2) return emptyList()
        val chosen = mutableListOf<ArjunMemoryHit>()
        val jsonArray = JSONArray()
        for (hit in find(query)) {
            // Demote repeatedly downvoted notes out of live prompt context so quality improves over time.
            if (hit.feedbackScore <= MIN_CONTEXT_FEEDBACK_SCORE) continue
            jsonArray.put(hit.text)
            if (jsonArray.toString().length > budgetChars) {
                break
            }
            chosen += hit
        }
        return chosen
    }

    /**
     * Records a user thumbs-up (+1), thumbs-down (-1), or cleared (0) vote for a reply and adjusts
     * feedback scores on any ARJUN note IDs used to generate that reply.
     * Returns the newly stored vote.
     */
    fun recordReplyFeedback(
        messageKey: String,
        noteIds: Collection<Long>,
        newVote: Int
    ): Int {
        val clampedVote = newVote.coerceIn(-1, 1)
        val keyTag = hmacSha256(indexKeyBytes, "reply:$messageKey".toByteArray(StandardCharsets.UTF_8))
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            var oldVote = 0
            // Query existing vote safely using direct scan on primary key hex via SQLite hex()
            val keyHex = ArjunKeyManager.bytesToHex(keyTag).uppercase(Locale.ROOT)
            db.rawQuery(
                "SELECT vote FROM reply_feedback WHERE hex(msg_key) = ?",
                arrayOf(keyHex)
            ).use { c ->
                if (c.moveToFirst()) oldVote = c.getInt(0)
            }
            val effectiveVote = if (oldVote == clampedVote && clampedVote != 0) 0 else clampedVote
            val delta = effectiveVote - oldVote

            if (effectiveVote == 0) {
                db.execSQL("DELETE FROM reply_feedback WHERE hex(msg_key) = ?", arrayOf(keyHex))
            } else {
                val stmt = db.compileStatement(
                    "INSERT OR REPLACE INTO reply_feedback(msg_key, vote, updated_at) VALUES(?, ?, ?)"
                )
                try {
                    stmt.bindBlob(1, keyTag)
                    stmt.bindLong(2, effectiveVote.toLong())
                    stmt.bindLong(3, now)
                    stmt.executeInsert()
                } finally {
                    stmt.close()
                }
            }

            if (delta != 0 && noteIds.isNotEmpty()) {
                adjustNoteScoresInternal(noteIds, delta, now)
            }
            db.setTransactionSuccessful()
            return effectiveVote
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Adjusts the ranking score for the given note IDs directly (clamped to [-5, +10]).
     */
    fun recordNoteFeedback(noteIds: Collection<Long>, delta: Int) {
        if (delta == 0 || noteIds.isEmpty()) return
        db.beginTransaction()
        try {
            adjustNoteScoresInternal(noteIds, delta, System.currentTimeMillis())
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Looks up stored vote (-1, 0, +1) for a specific reply key using blind HMAC matching.
     */
    fun getReplyVote(messageKey: String): Int {
        val keyHex = ArjunKeyManager.bytesToHex(
            hmacSha256(indexKeyBytes, "reply:$messageKey".toByteArray(StandardCharsets.UTF_8))
        ).uppercase(Locale.ROOT)
        db.rawQuery("SELECT vote FROM reply_feedback WHERE hex(msg_key) = ?", arrayOf(keyHex)).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    /**
     * Saves a compact masked summary only if no near-duplicate note already exists.
     * Prevents vault bloat on 1 GB RAM devices during opt-in auto-save.
     */
    fun saveSummaryIfUnique(summaryText: String): List<Long> {
        val clean = SensitiveDataMasker.mask(summaryText.trim()).sanitizedText
        if (clean.length < 16) return emptyList()
        val newTerms = ArjunTokenizer.terms(clean)
        if (newTerms.size < 2) return emptyList()
        val existingTop = find(clean).take(5)
        for (hit in existingTop) {
            if (hit.text.equals(clean, ignoreCase = true)) return emptyList()
            val oldTerms = ArjunTokenizer.terms(hit.text)
            if (oldTerms.isNotEmpty()) {
                val overlap = newTerms.intersect(oldTerms).size.toDouble() / maxOf(newTerms.size, oldTerms.size)
                if (overlap >= 0.85) return emptyList()
            }
        }
        return save(clean)
    }

    private fun adjustNoteScoresInternal(noteIds: Collection<Long>, delta: Int, now: Long) {
        val cleanIds = noteIds.filter { it > 0L }.distinct()
        if (cleanIds.isEmpty()) return
        val upsert = db.compileStatement(
            "INSERT INTO note_feedback(note_id, score, updated_at) VALUES(?, ?, ?) " +
                "ON CONFLICT(note_id) DO UPDATE SET " +
                "score = MAX(-5, MIN(10, score + ?)), updated_at = ?"
        )
        try {
            for (id in cleanIds) {
                if (readNoteBlob(id) == null) continue
                upsert.clearBindings()
                upsert.bindLong(1, id)
                upsert.bindLong(2, delta.coerceIn(-5, 10).toLong())
                upsert.bindLong(3, now)
                upsert.bindLong(4, delta.toLong())
                upsert.bindLong(5, now)
                upsert.executeInsert()
            }
        } finally {
            upsert.close()
        }
    }

    fun forget(ids: Collection<Long>): Int {
        val cleanIds = ids.filter { it > 0L }.distinct()
        if (cleanIds.isEmpty()) return 0
        var totalDeleted = 0
        db.beginTransaction()
        try {
            val deleteNote = db.compileStatement("DELETE FROM notes WHERE id = ?")
            try {
                for (id in cleanIds) {
                    deleteNote.clearBindings()
                    deleteNote.bindLong(1, id)
                    totalDeleted += deleteNote.executeUpdateDelete()
                }
            } finally {
                deleteNote.close()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return totalDeleted
    }

    /**
     * Transactionally replaces an existing memory note's encrypted body and rebuilds its HMAC tags.
     * Returns false without changing anything if [id] does not exist.
     */
    fun replace(id: Long, newText: String): Boolean {
        if (id <= 0L || newText.isBlank()) return false
        db.beginTransaction()
        try {
            val exists = readNoteBlob(id) != null
            if (!exists) return false

            val encrypted = encryptChunk(newText, id)
            val updateNote = db.compileStatement("UPDATE notes SET body = ? WHERE id = ?")
            val deleteTags = db.compileStatement("DELETE FROM tags WHERE id = ?")
            val insertTag = db.compileStatement("INSERT OR IGNORE INTO tags(term, id) VALUES(?, ?)")
            try {
                updateNote.bindBlob(1, encrypted)
                updateNote.bindLong(2, id)
                updateNote.executeUpdateDelete()

                deleteTags.bindLong(1, id)
                deleteTags.executeUpdateDelete()

                for (term in ArjunTokenizer.terms(newText)) {
                    insertTag.clearBindings()
                    insertTag.bindBlob(1, hmacSha256(indexKeyBytes, term.toByteArray(StandardCharsets.UTF_8)))
                    insertTag.bindLong(2, id)
                    insertTag.executeInsert()
                }
            } finally {
                updateNote.close()
                deleteTags.close()
                insertTag.close()
            }
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    fun listAll(limit: Int = 500): List<ArjunMemoryHit> {
        val safeLimit = limit.coerceIn(1, 500)
        val rows = mutableListOf<Pair<Long, ByteArray>>()
        db.rawQuery(
            "SELECT id, body FROM notes ORDER BY id ASC LIMIT ?",
            arrayOf(safeLimit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val blob = cursor.getBlob(1) ?: continue
                rows += id to blob
            }
        }
        return rows.map { (id, blob) ->
            ArjunMemoryHit(id = id, text = decryptChunk(blob, id), matchCount = 0)
        }
    }

    internal fun listAllNotesWithFeedback(): List<Pair<String, Int>> {
        val rows = mutableListOf<Triple<Long, ByteArray, Int>>()
        db.rawQuery(
            "SELECT n.id, n.body, COALESCE(fb.score, 0) " +
                "FROM notes n LEFT JOIN note_feedback fb ON fb.note_id = n.id " +
                "ORDER BY n.id ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val blob = cursor.getBlob(1) ?: continue
                val score = cursor.getInt(2)
                rows += Triple(id, blob, score)
            }
        }
        return rows.map { (id, blob, score) -> decryptChunk(blob, id) to score }
    }

    // --- Encrypted File Storage (SHA-256 integrity + duplicate check + chunked AES-256-GCM) ---

    fun saveFile(name: String, mimeType: String, bytes: ByteArray): ArjunSaveFileResult {
        require(bytes.size <= MAX_FILE_BYTES) {
            "File exceeds the ${MAX_FILE_BYTES / (1024 * 1024)} MB encrypted storage limit."
        }
        val cleanName = sanitizeFileName(name)
        val sha256Bytes = sha256(bytes)
        val sha256Hex = ArjunKeyManager.bytesToHex(sha256Bytes)
        val shaTag = hmacSha256(indexKeyBytes, sha256Bytes)

        // Duplicate check via blind keyed HMAC of SHA-256
        findFileByShaTag(shaTag)?.let { existing ->
            return ArjunSaveFileResult(record = existing, isDuplicate = true)
        }

        val now = System.currentTimeMillis()
        val recordId: Long
        db.beginTransaction()
        try {
            val placeholderMeta = byteArrayOf(0)
            val insertFile = db.compileStatement(
                "INSERT INTO files(meta_blob, sha256_tag, size_bytes, created_at, updated_at) VALUES(?, ?, ?, ?, ?)"
            )
            try {
                insertFile.bindBlob(1, placeholderMeta)
                insertFile.bindBlob(2, shaTag)
                insertFile.bindLong(3, bytes.size.toLong())
                insertFile.bindLong(4, now)
                insertFile.bindLong(5, now)
                recordId = insertFile.executeInsert()
                if (recordId <= 0L) throw IllegalStateException("Failed to insert ARJUN file record.")
            } finally {
                insertFile.close()
            }

            val metaJson = JSONObject()
                .put("name", cleanName)
                .put("mime", mimeType.ifBlank { "application/octet-stream" })
                .put("sha256", sha256Hex)
                .put("size", bytes.size.toLong())
                .toString()
            val metaBlob = encryptBytes(
                metaJson.toByteArray(StandardCharsets.UTF_8),
                aad = "file_meta:$recordId"
            )
            val updateMeta = db.compileStatement("UPDATE files SET meta_blob = ? WHERE id = ?")
            try {
                updateMeta.bindBlob(1, metaBlob)
                updateMeta.bindLong(2, recordId)
                updateMeta.executeUpdateDelete()
            } finally {
                updateMeta.close()
            }

            writeFileChunks(recordId, bytes)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        val record = ArjunFileRecord(
            id = recordId,
            name = cleanName,
            mimeType = mimeType.ifBlank { "application/octet-stream" },
            sizeBytes = bytes.size.toLong(),
            sha256Hex = sha256Hex,
            createdAt = now,
            updatedAt = now
        )
        return ArjunSaveFileResult(record = record, isDuplicate = false)
    }

    fun listFiles(): List<ArjunFileRecord> {
        val out = mutableListOf<ArjunFileRecord>()
        db.rawQuery(
            "SELECT id, meta_blob, size_bytes, created_at, updated_at FROM files ORDER BY id ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val metaBlob = cursor.getBlob(1) ?: continue
                val size = cursor.getLong(2)
                val createdAt = cursor.getLong(3)
                val updatedAt = cursor.getLong(4)
                out += decodeFileRecord(id, metaBlob, size, createdAt, updatedAt)
            }
        }
        return out
    }

    internal fun readFileBytes(id: Long): Pair<ArjunFileRecord, ByteArray>? {
        val record = readFileRecord(id) ?: return null
        val outStream = ByteArrayOutputStream(record.sizeBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        val chunks = mutableListOf<Pair<Int, ByteArray>>()
        db.rawQuery(
            "SELECT chunk_index, body FROM file_chunks WHERE file_id = ? ORDER BY chunk_index ASC",
            arrayOf(id.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                chunks += cursor.getInt(0) to cursor.getBlob(1)
            }
        }
        for ((idx, blob) in chunks) {
            val plain = decryptBytes(blob, aad = "file_chunk:$id:$idx")
            outStream.write(plain)
        }
        val bytes = outStream.toByteArray()
        val actualSha = ArjunKeyManager.bytesToHex(sha256(bytes))
        if (!actualSha.equals(record.sha256Hex, ignoreCase = true) || bytes.size.toLong() != record.sizeBytes) {
            throw SecurityException("ARJUN file #$id failed SHA-256 integrity verification; export aborted.")
        }
        return record to bytes
    }

    fun exportFile(id: Long, exportDir: File): ArjunExportedFile? {
        val (record, bytes) = readFileBytes(id) ?: return null

        exportDir.mkdirs()
        val outFile = File(exportDir, sanitizeFileName(record.name))
        val tmp = File(exportDir, "${outFile.name}.${UUID.randomUUID()}.tmp")
        try {
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(outFile)) {
                outFile.writeBytes(bytes)
                tmp.delete()
            }
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
        return ArjunExportedFile(record = record, outputFile = outFile, integrityVerified = true)
    }

    /**
     * Transactionally replaces a stored file's encrypted chunks and metadata.
     * Existing file data stays untouched if [id] does not exist or any error occurs.
     */
    fun replaceFile(id: Long, name: String, mimeType: String, bytes: ByteArray): ArjunFileRecord? {
        if (id <= 0L) return null
        require(bytes.size <= MAX_FILE_BYTES) {
            "File exceeds the ${MAX_FILE_BYTES / (1024 * 1024)} MB encrypted storage limit."
        }
        val cleanName = sanitizeFileName(name)
        val sha256Bytes = sha256(bytes)
        val sha256Hex = ArjunKeyManager.bytesToHex(sha256Bytes)
        val shaTag = hmacSha256(indexKeyBytes, sha256Bytes)
        val now = System.currentTimeMillis()

        db.beginTransaction()
        try {
            val existing = readFileRecord(id) ?: return null
            val metaJson = JSONObject()
                .put("name", cleanName)
                .put("mime", mimeType.ifBlank { "application/octet-stream" })
                .put("sha256", sha256Hex)
                .put("size", bytes.size.toLong())
                .toString()
            val metaBlob = encryptBytes(metaJson.toByteArray(StandardCharsets.UTF_8), aad = "file_meta:$id")

            val deleteChunks = db.compileStatement("DELETE FROM file_chunks WHERE file_id = ?")
            val updateFile = db.compileStatement(
                "UPDATE files SET meta_blob = ?, sha256_tag = ?, size_bytes = ?, updated_at = ? WHERE id = ?"
            )
            try {
                deleteChunks.bindLong(1, id)
                deleteChunks.executeUpdateDelete()

                updateFile.bindBlob(1, metaBlob)
                updateFile.bindBlob(2, shaTag)
                updateFile.bindLong(3, bytes.size.toLong())
                updateFile.bindLong(4, now)
                updateFile.bindLong(5, id)
                updateFile.executeUpdateDelete()
            } finally {
                deleteChunks.close()
                updateFile.close()
            }
            writeFileChunks(id, bytes)
            db.setTransactionSuccessful()
            return ArjunFileRecord(
                id = id,
                name = cleanName,
                mimeType = mimeType.ifBlank { "application/octet-stream" },
                sizeBytes = bytes.size.toLong(),
                sha256Hex = sha256Hex,
                createdAt = existing.createdAt,
                updatedAt = now
            )
        } finally {
            db.endTransaction()
        }
    }

    fun deleteFile(id: Long): Boolean {
        if (id <= 0L) return false
        val stmt = db.compileStatement("DELETE FROM files WHERE id = ?")
        return try {
            stmt.bindLong(1, id)
            stmt.executeUpdateDelete() > 0
        } finally {
            stmt.close()
        }
    }

    // --- Command History & Recovery Jobs (encrypted metadata) ---

    fun recordHistory(command: String, status: String, summary: String) {
        val maskedCmd = SensitiveDataMasker.mask(command.take(240)).sanitizedText
        val maskedSummary = SensitiveDataMasker.mask(summary.take(240)).sanitizedText
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            val insertStmt = db.compileStatement(
                "INSERT INTO command_history(command_blob, status, created_at) VALUES(?, ?, ?)"
            )
            val id: Long
            try {
                insertStmt.bindBlob(1, byteArrayOf(0))
                insertStmt.bindString(2, status.take(32))
                insertStmt.bindLong(3, now)
                id = insertStmt.executeInsert()
            } finally {
                insertStmt.close()
            }
            if (id > 0L) {
                val json = JSONObject()
                    .put("cmd", maskedCmd)
                    .put("summary", maskedSummary)
                    .toString()
                val blob = encryptBytes(json.toByteArray(StandardCharsets.UTF_8), aad = "history:$id")
                val updateStmt = db.compileStatement("UPDATE command_history SET command_blob = ? WHERE id = ?")
                try {
                    updateStmt.bindBlob(1, blob)
                    updateStmt.bindLong(2, id)
                    updateStmt.executeUpdateDelete()
                } finally {
                    updateStmt.close()
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun listHistory(limit: Int = 30): List<ArjunHistoryEntry> {
        val safeLimit = limit.coerceIn(1, 100)
        val out = mutableListOf<ArjunHistoryEntry>()
        db.rawQuery(
            "SELECT id, command_blob, status, created_at FROM command_history ORDER BY id DESC LIMIT ?",
            arrayOf(safeLimit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val blob = cursor.getBlob(1) ?: continue
                val status = cursor.getString(2).orEmpty()
                val createdAt = cursor.getLong(3)
                val json = JSONObject(String(decryptBytes(blob, aad = "history:$id"), StandardCharsets.UTF_8))
                out += ArjunHistoryEntry(
                    id = id,
                    command = json.optString("cmd"),
                    status = status,
                    summary = json.optString("summary"),
                    createdAt = createdAt
                )
            }
        }
        return out
    }

    fun createRecoveryJob(action: String, targetSummary: String, payload: String): ArjunRecoveryJob {
        val now = System.currentTimeMillis()
        val maskedPayload = SensitiveDataMasker.mask(payload).sanitizedText
        val id: Long
        db.beginTransaction()
        try {
            val insert = db.compileStatement(
                "INSERT INTO recovery_jobs(job_blob, status, created_at, updated_at) VALUES(?, ?, ?, ?)"
            )
            try {
                insert.bindBlob(1, byteArrayOf(0))
                insert.bindString(2, "PENDING")
                insert.bindLong(3, now)
                insert.bindLong(4, now)
                id = insert.executeInsert()
                if (id <= 0L) throw IllegalStateException("Failed to create ARJUN recovery job.")
            } finally {
                insert.close()
            }
            val json = JSONObject()
                .put("action", action)
                .put("target", targetSummary)
                .put("payload", maskedPayload)
                .toString()
            val blob = encryptBytes(json.toByteArray(StandardCharsets.UTF_8), aad = "job:$id")
            val update = db.compileStatement("UPDATE recovery_jobs SET job_blob = ? WHERE id = ?")
            try {
                update.bindBlob(1, blob)
                update.bindLong(2, id)
                update.executeUpdateDelete()
            } finally {
                update.close()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return ArjunRecoveryJob(
            id = id,
            action = action,
            targetSummary = targetSummary,
            status = "PENDING",
            payload = maskedPayload,
            createdAt = now,
            updatedAt = now
        )
    }

    fun listRecoveryJobs(onlyPending: Boolean = true): List<ArjunRecoveryJob> {
        val sql = if (onlyPending) {
            "SELECT id, job_blob, status, created_at, updated_at FROM recovery_jobs WHERE status = 'PENDING' ORDER BY id ASC"
        } else {
            "SELECT id, job_blob, status, created_at, updated_at FROM recovery_jobs ORDER BY id DESC LIMIT 50"
        }
        val out = mutableListOf<ArjunRecoveryJob>()
        db.rawQuery(sql, null).use { cursor ->
            while (cursor.moveToNext()) {
                out += decodeRecoveryJob(
                    id = cursor.getLong(0),
                    blob = cursor.getBlob(1),
                    status = cursor.getString(2).orEmpty(),
                    createdAt = cursor.getLong(3),
                    updatedAt = cursor.getLong(4)
                )
            }
        }
        return out
    }

    fun getRecoveryJob(id: Long): ArjunRecoveryJob? {
        db.rawQuery(
            "SELECT id, job_blob, status, created_at, updated_at FROM recovery_jobs WHERE id = ?",
            arrayOf(id.toString())
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return decodeRecoveryJob(
                id = cursor.getLong(0),
                blob = cursor.getBlob(1),
                status = cursor.getString(2).orEmpty(),
                createdAt = cursor.getLong(3),
                updatedAt = cursor.getLong(4)
            )
        }
    }

    fun updateRecoveryJobStatus(id: Long, status: String): Boolean {
        val stmt = db.compileStatement("UPDATE recovery_jobs SET status = ?, updated_at = ? WHERE id = ?")
        return try {
            stmt.bindString(1, status)
            stmt.bindLong(2, System.currentTimeMillis())
            stmt.bindLong(3, id)
            stmt.executeUpdateDelete() > 0
        } finally {
            stmt.close()
        }
    }

    fun discardRecoveryJob(id: Long): Boolean {
        val stmt = db.compileStatement("DELETE FROM recovery_jobs WHERE id = ?")
        return try {
            stmt.bindLong(1, id)
            stmt.executeUpdateDelete() > 0
        } finally {
            stmt.close()
        }
    }

    fun discardAllRecoveryJobs(): Int {
        val stmt = db.compileStatement("DELETE FROM recovery_jobs")
        return try {
            stmt.executeUpdateDelete()
        } finally {
            stmt.close()
        }
    }

    fun healthStatus(): ArjunHealthStatus {
        val noteCount = queryCount("SELECT COUNT(*) FROM notes")
        val fileCount = queryCount("SELECT COUNT(*) FROM files")
        val pendingCount = queryCount("SELECT COUNT(*) FROM recovery_jobs WHERE status = 'PENDING'")
        val historyCount = queryCount("SELECT COUNT(*) FROM command_history")
        var integrityOk = true
        var integrityMsg = "All records passed authenticated decryption check."
        try {
            listAll(limit = 500)
            listFiles()
            listRecoveryJobs(onlyPending = false)
        } catch (e: Exception) {
            integrityOk = false
            integrityMsg = "Integrity check failed: ${e.localizedMessage ?: "decryption error"}"
        }
        return ArjunHealthStatus(
            profile = profile,
            project = project,
            dbName = dbFile.name,
            dbExists = dbFile.exists(),
            keyValidated = true,
            noteCount = noteCount,
            fileCount = fileCount,
            pendingJobCount = pendingCount,
            historyCount = historyCount,
            integrityOk = integrityOk,
            integrityMessage = integrityMsg,
            nativeModelHasKeyAccess = false
        )
    }

    override fun close() {
        if (db.isOpen) {
            db.close()
        }
        contentKeyBytes.fill(0)
        indexKeyBytes.fill(0)
    }

    private fun readNoteBlob(id: Long): ByteArray? {
        db.rawQuery("SELECT body FROM notes WHERE id = ?", arrayOf(id.toString())).use { cursor ->
            if (!cursor.moveToFirst() || cursor.isNull(0)) return null
            return cursor.getBlob(0)
        }
    }

    private fun queryCount(sql: String): Int {
        db.rawQuery(sql, null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    private fun readFileRecord(id: Long): ArjunFileRecord? {
        db.rawQuery(
            "SELECT id, meta_blob, size_bytes, created_at, updated_at FROM files WHERE id = ?",
            arrayOf(id.toString())
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return decodeFileRecord(
                id = cursor.getLong(0),
                metaBlob = cursor.getBlob(1),
                size = cursor.getLong(2),
                createdAt = cursor.getLong(3),
                updatedAt = cursor.getLong(4)
            )
        }
    }

    private fun findFileByShaTag(shaTag: ByteArray): ArjunFileRecord? {
        val stmt = db.compileStatement("SELECT COUNT(*) FROM files WHERE sha256_tag = ?")
        val hasMatch = try {
            stmt.bindBlob(1, shaTag)
            stmt.simpleQueryForLong() > 0L
        } finally {
            stmt.close()
        }
        if (!hasMatch) return null
        db.rawQuery(
            "SELECT id, meta_blob, size_bytes, created_at, updated_at, sha256_tag FROM files",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val tag = cursor.getBlob(5) ?: continue
                if (tag.contentEquals(shaTag)) {
                    return decodeFileRecord(
                        id = cursor.getLong(0),
                        metaBlob = cursor.getBlob(1),
                        size = cursor.getLong(2),
                        createdAt = cursor.getLong(3),
                        updatedAt = cursor.getLong(4)
                    )
                }
            }
        }
        return null
    }

    private fun decodeFileRecord(
        id: Long,
        metaBlob: ByteArray,
        size: Long,
        createdAt: Long,
        updatedAt: Long
    ): ArjunFileRecord {
        val json = JSONObject(String(decryptBytes(metaBlob, aad = "file_meta:$id"), StandardCharsets.UTF_8))
        return ArjunFileRecord(
            id = id,
            name = json.optString("name", "file_$id"),
            mimeType = json.optString("mime", "application/octet-stream"),
            sizeBytes = size,
            sha256Hex = json.optString("sha256"),
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    private fun decodeRecoveryJob(
        id: Long,
        blob: ByteArray,
        status: String,
        createdAt: Long,
        updatedAt: Long
    ): ArjunRecoveryJob {
        val json = JSONObject(String(decryptBytes(blob, aad = "job:$id"), StandardCharsets.UTF_8))
        return ArjunRecoveryJob(
            id = id,
            action = json.optString("action"),
            targetSummary = json.optString("target"),
            status = status,
            payload = json.optString("payload"),
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    private fun writeFileChunks(fileId: Long, bytes: ByteArray) {
        val insertChunk = db.compileStatement(
            "INSERT INTO file_chunks(file_id, chunk_index, body) VALUES(?, ?, ?)"
        )
        try {
            if (bytes.isEmpty()) {
                insertChunk.bindLong(1, fileId)
                insertChunk.bindLong(2, 0L)
                insertChunk.bindBlob(3, encryptBytes(ByteArray(0), aad = "file_chunk:$fileId:0"))
                insertChunk.executeInsert()
                return
            }
            var offset = 0
            var idx = 0
            while (offset < bytes.size) {
                val end = minOf(bytes.size, offset + FILE_CHUNK_BYTES)
                val slice = bytes.copyOfRange(offset, end)
                val encrypted = encryptBytes(slice, aad = "file_chunk:$fileId:$idx")
                insertChunk.clearBindings()
                insertChunk.bindLong(1, fileId)
                insertChunk.bindLong(2, idx.toLong())
                insertChunk.bindBlob(3, encrypted)
                insertChunk.executeInsert()
                offset = end
                idx++
            }
        } finally {
            insertChunk.close()
        }
    }

    private fun encryptBytes(plainBytes: ByteArray, aad: String): ByteArray {
        val nonce = ByteArray(NONCE_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(contentKeyBytes, "AES"),
            GCMParameterSpec(TAG_BITS, nonce)
        )
        cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        val cipherBytes = cipher.doFinal(plainBytes)
        val out = ByteArray(nonce.size + cipherBytes.size)
        System.arraycopy(nonce, 0, out, 0, nonce.size)
        System.arraycopy(cipherBytes, 0, out, nonce.size, cipherBytes.size)
        return out
    }

    private fun decryptBytes(blob: ByteArray, aad: String): ByteArray {
        if (blob.size < NONCE_BYTES + (TAG_BITS / 8)) {
            throw AEADBadTagException("ARJUN encrypted payload ($aad) is truncated or corrupted.")
        }
        val nonce = blob.copyOfRange(0, NONCE_BYTES)
        val cipherBytes = blob.copyOfRange(NONCE_BYTES, blob.size)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(contentKeyBytes, "AES"),
            GCMParameterSpec(TAG_BITS, nonce)
        )
        cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        return cipher.doFinal(cipherBytes)
    }

    private fun encryptChunk(text: String, id: Long): ByteArray =
        encryptBytes(text.toByteArray(StandardCharsets.UTF_8), aad = id.toString())

    private fun decryptChunk(blob: ByteArray, id: Long): String =
        String(decryptBytes(blob, aad = id.toString()), StandardCharsets.UTF_8)

    private fun chunkText(text: String): List<String> {
        val chunks = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            var from = maxOf(0, start - CHUNK_OVERLAP)
            var to = minOf(text.length, start + CHUNK_SIZE)
            if (from > 0 && Character.isLowSurrogate(text[from])) {
                from -= 1
            }
            if (to < text.length && Character.isLowSurrogate(text[to])) {
                to -= 1
            }
            if (to > from) {
                chunks += text.substring(from, to)
            }
            start += CHUNK_SIZE
        }
        return chunks
    }

    companion object {
        private const val CHUNK_SIZE = 800
        private const val CHUNK_OVERLAP = 60
        private const val MIN_CONTEXT_FEEDBACK_SCORE = -3
        const val FILE_CHUNK_BYTES = 64 * 1024
        const val MAX_FILE_BYTES = 20 * 1024 * 1024 // 20 MB encrypted DB cap per file
        private const val NONCE_BYTES = 12
        private const val TAG_BITS = 128
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"

        internal fun sha256(bytes: ByteArray): ByteArray =
            MessageDigest.getInstance("SHA-256").digest(bytes)

        internal fun sanitizeFileName(rawName: String): String {
            val base = rawName.substringAfterLast('/').substringAfterLast('\\')
            val cleaned = base.replace(Regex("[^A-Za-z0-9._\\- ]"), "_").trim('_', ' ', '.')
            return cleaned.take(96).ifBlank { "stored_file.bin" }
        }

        internal fun computeDbFileHash(masterKey: ByteArray, profile: String, project: String): String {
            val scope = JSONArray().put(profile).put(project).toString().toByteArray(StandardCharsets.UTF_8)
            return ArjunKeyManager.bytesToHex(deriveKey(masterKey, "file", scope))
        }

        private fun deriveKey(masterKey: ByteArray, label: String, scope: ByteArray): ByteArray {
            val labelBytes = "$label\u0000".toByteArray(StandardCharsets.UTF_8)
            val input = ByteArray(labelBytes.size + scope.size)
            System.arraycopy(labelBytes, 0, input, 0, labelBytes.size)
            System.arraycopy(scope, 0, input, labelBytes.size, scope.size)
            return hmacSha256(masterKey, input)
        }

        private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            return mac.doFinal(data)
        }
    }
}

/**
 * Verified backup and restore for ARJUN's encrypted key and scoped SQLite databases.
 * Never overwrites existing live files without verifying every SHA-256 manifest checksum first.
 */
object ArjunBackupManager {
    private const val MANIFEST_NAME = "manifest.json"

    fun createVerifiedBackup(sourceDir: File, backupDir: File): Result<File> = runCatching {
        require(sourceDir.isDirectory) { "ARJUN source directory does not exist." }
        val filesToCopy = sourceDir.listFiles()
            ?.filter { it.isFile && (it.name == "arjun.key" || it.name.endsWith(".db")) }
            .orEmpty()
        require(filesToCopy.isNotEmpty()) { "No ARJUN key or database files found to back up." }

        backupDir.mkdirs()
        val manifest = JSONObject()
        val entries = JSONObject()
        for (file in filesToCopy) {
            val bytes = file.readBytes()
            val expectedHash = ArjunKeyManager.bytesToHex(ArjunMemory.sha256(bytes))
            val dst = File(backupDir, file.name)
            dst.writeBytes(bytes)
            val actualHash = ArjunKeyManager.bytesToHex(ArjunMemory.sha256(dst.readBytes()))
            check(actualHash == expectedHash) { "Backup verification failed for ${file.name}." }
            entries.put(file.name, expectedHash)
        }
        manifest.put("version", 1)
        manifest.put("createdAt", System.currentTimeMillis())
        manifest.put("files", entries)
        File(backupDir, MANIFEST_NAME).writeText(manifest.toString(2), StandardCharsets.UTF_8)
        backupDir
    }

    fun restoreVerifiedBackup(backupDir: File, targetDir: File): Result<Int> = runCatching {
        val manifestFile = File(backupDir, MANIFEST_NAME)
        require(manifestFile.isFile) { "Backup manifest is missing." }
        val manifest = JSONObject(manifestFile.readText(StandardCharsets.UTF_8))
        val entries = manifest.getJSONObject("files")
        val names = entries.keys().asSequence().toList()
        require(names.isNotEmpty()) { "Backup manifest has no files." }

        // Verify ALL backup files before modifying targetDir
        val verifiedPayloads = mutableMapOf<String, ByteArray>()
        for (name in names) {
            require(!name.contains('/') && !name.contains('\\') && !name.contains("..")) {
                "Invalid backup entry name: $name"
            }
            val expected = entries.getString(name)
            val src = File(backupDir, name)
            require(src.isFile) { "Backup file missing: $name" }
            val bytes = src.readBytes()
            val actual = ArjunKeyManager.bytesToHex(ArjunMemory.sha256(bytes))
            check(actual.equals(expected, ignoreCase = true)) {
                "Backup checksum mismatch for $name; restore aborted."
            }
            verifiedPayloads[name] = bytes
        }

        targetDir.mkdirs()
        for ((name, bytes) in verifiedPayloads) {
            val dst = File(targetDir, name)
            val tmp = File(targetDir, "$name.${UUID.randomUUID()}.tmp")
            try {
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(dst)) {
                    dst.writeBytes(bytes)
                    tmp.delete()
                }
            } catch (e: Exception) {
                tmp.delete()
                throw e
            }
        }
        verifiedPayloads.size
    }
}

sealed interface ArjunCommand {
    data class Save(val textArg: String) : ArjunCommand
    data class Recall(val query: String) : ArjunCommand
    data class Forget(val rawIds: String) : ArjunCommand
}

/**
 * Strict parser for DIRECT user slash commands ONLY.
 * Never call this on generated model replies or retrieved note text.
 */
object ArjunCommandParser {
    private val splitRegex = Regex("\\s+")

    fun parse(rawUserMessage: String): ArjunCommand? {
        val trimmed = rawUserMessage.trim()
        if (!trimmed.startsWith("/")) return null
        val parts = trimmed.split(splitRegex, limit = 2)
        val cmd = parts[0].lowercase(Locale.ROOT)
        val arg = if (parts.size > 1) parts[1].trim() else ""
        return when (cmd) {
            "/save", "/store" -> ArjunCommand.Save(arg)
            "/recall", "/find" -> ArjunCommand.Recall(arg)
            "/forget" -> ArjunCommand.Forget(arg)
            else -> null
        }
    }
}

sealed interface ArjunCommandOutcome {
    data class Saved(
        val ids: List<Long>,
        val savedFromPreviousReply: Boolean,
        val redactionCount: Int,
        val preview: String
    ) : ArjunCommandOutcome

    data class NeedsText(val message: String) : ArjunCommandOutcome

    data class Recalled(
        val query: String,
        val hits: List<ArjunMemoryHit>
    ) : ArjunCommandOutcome

    data class Forgot(
        val requestedIds: List<Long>,
        val deletedCount: Int
    ) : ArjunCommandOutcome

    data class InvalidIds(val rawIds: String) : ArjunCommandOutcome

    data class NotSaved(val reason: String) : ArjunCommandOutcome
}

object ArjunCommandHandler {
    private val idSeparatorRegex = Regex("[\\s,#]+")

    /**
     * Handles direct user ARJUN slash commands (`/save`, `/store`, `/recall`, `/find`, `/forget`).
     * Returns `null` when [rawUserMessage] is not an ARJUN slash command.
     */
    fun handle(
        rawUserMessage: String,
        previousAssistantReply: String?,
        withMemory: (block: (ArjunMemory) -> ArjunCommandOutcome) -> Result<ArjunCommandOutcome>
    ): ArjunCommandOutcome? {
        val command = ArjunCommandParser.parse(rawUserMessage) ?: return null
        return when (command) {
            is ArjunCommand.Save -> {
                val usingPrevious = command.textArg.isBlank()
                val noteSource = if (usingPrevious) {
                    previousAssistantReply?.trim().orEmpty()
                } else {
                    command.textArg
                }
                if (noteSource.isBlank()) {
                    return ArjunCommandOutcome.NeedsText(
                        "Send `/save <note>` or `/store <note>`, or reply with `/save` after an answer to store the previous reply."
                    )
                }
                val masked = SensitiveDataMasker.mask(noteSource)
                withMemory { memory ->
                    val ids = memory.save(masked.sanitizedText)
                    if (ids.isEmpty()) {
                        ArjunCommandOutcome.NotSaved("No note text was saved.")
                    } else {
                        ArjunCommandOutcome.Saved(
                            ids = ids,
                            savedFromPreviousReply = usingPrevious,
                            redactionCount = masked.maskedCount,
                            preview = masked.sanitizedText.take(180)
                        )
                    }
                }.getOrElse { err ->
                    ArjunCommandOutcome.NotSaved(
                        err.localizedMessage ?: "Encrypted note storage failed."
                    )
                }
            }

            is ArjunCommand.Recall -> {
                withMemory { memory ->
                    val hits = if (command.query.isBlank()) {
                        memory.listRecent(limit = 20)
                    } else {
                        memory.find(command.query)
                    }
                    ArjunCommandOutcome.Recalled(query = command.query, hits = hits)
                }.getOrElse { err ->
                    ArjunCommandOutcome.NotSaved(
                        err.localizedMessage ?: "Could not read encrypted ARJUN memory."
                    )
                }
            }

            is ArjunCommand.Forget -> {
                val parsedIds = command.rawIds
                    .split(idSeparatorRegex)
                    .filter { it.isNotBlank() }
                    .mapNotNull { it.toLongOrNull() }
                    .filter { it > 0L }
                    .distinct()
                if (parsedIds.isEmpty()) {
                    return ArjunCommandOutcome.InvalidIds(command.rawIds)
                }
                withMemory { memory ->
                    val deleted = memory.forget(parsedIds)
                    ArjunCommandOutcome.Forgot(requestedIds = parsedIds, deletedCount = deleted)
                }.getOrElse { err ->
                    ArjunCommandOutcome.NotSaved(
                        err.localizedMessage ?: "Could not delete from encrypted ARJUN memory."
                    )
                }
            }
        }
    }

    fun formatReply(
        outcome: ArjunCommandOutcome,
        profile: String,
        project: String
    ): String = when (outcome) {
        is ArjunCommandOutcome.Saved -> buildString {
            val idList = outcome.ids.joinToString(", ") { "#$it" }
            val origin = if (outcome.savedFromPreviousReply) "previous reply" else "note"
            append("Saved $origin to encrypted ARJUN memory ($profile / $project).\n")
            append("Chunk ID${if (outcome.ids.size == 1) "" else "s"}: $idList\n")
            if (outcome.redactionCount > 0) {
                append("Masked ${outcome.redactionCount} sensitive item${if (outcome.redactionCount == 1) "" else "s"} before encryption.\n")
            }
            append("\nUse `/recall <keywords>` to search or `/forget ${outcome.ids.first()}` to remove it. Normal questions in this project will automatically retrieve it for the model.")
        }

        is ArjunCommandOutcome.NeedsText -> outcome.message

        is ArjunCommandOutcome.Recalled -> {
            if (outcome.hits.isEmpty()) {
                if (outcome.query.isBlank()) {
                    "No encrypted ARJUN notes saved yet for $profile / $project.\nUse `/save <text>` or `/store <text>` to add one."
                } else {
                    "No encrypted ARJUN notes matched \"${outcome.query}\" in $profile / $project."
                }
            } else {
                buildString {
                    if (outcome.query.isBlank()) {
                        append("Recent encrypted ARJUN notes ($profile / $project):\n\n")
                    } else {
                        append("Found ${outcome.hits.size} ARJUN match${if (outcome.hits.size == 1) "" else "es"} for \"${outcome.query}\" ($profile / $project):\n\n")
                    }
                    outcome.hits.take(10).forEach { hit ->
                        val tag = if (hit.matchCount > 0) " • ${hit.matchCount} term${if (hit.matchCount == 1) "" else "s"}" else ""
                        append("• **#${hit.id}**$tag\n${hit.text.take(400)}\n\n")
                    }
                    append("To delete an entry, send `/forget <id>`.")
                }.trim()
            }
        }

        is ArjunCommandOutcome.Forgot -> {
            val idList = outcome.requestedIds.joinToString(", ") { "#$it" }
            if (outcome.deletedCount > 0) {
                "Deleted ${outcome.deletedCount} encrypted ARJUN note chunk${if (outcome.deletedCount == 1) "" else "s"} ($idList) and cleared their search tags."
            } else {
                "No ARJUN note matched $idList in $profile / $project."
            }
        }

        is ArjunCommandOutcome.InvalidIds -> {
            "Provide one or more note IDs to delete, e.g. `/forget 1` or `/forget 1 2`."
        }

        is ArjunCommandOutcome.NotSaved -> {
            "ARJUN memory error (nothing was overwritten): ${outcome.reason}"
        }
    }

    fun formatContextPacket(hits: List<ArjunMemoryHit>): String {
        if (hits.isEmpty()) return ""
        return buildString {
            append("[Encrypted ARJUN Memory Context]\n")
            hits.forEach { hit ->
                append("- (#${hit.id}) ${hit.text}\n")
            }
        }.trim()
    }
}
