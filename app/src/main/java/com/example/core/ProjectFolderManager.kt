package com.example.core

import android.content.Context
import android.net.Uri
import com.example.data.ProjectEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ProjectFolderFile(
    val relativePath: String,
    val name: String,
    val folderGroup: String, // "Details", "GSD State", "Linked Files", "Notes & Files", "Project Chats"
    val sizeBytes: Long,
    val lastModified: Long,
    val isTextReadable: Boolean,
    val isLinked: Boolean = false,
    val linkedUri: String? = null,
    val isPersistent: Boolean = true
)

data class ProjectFolderListing(
    val files: List<ProjectFolderFile>,
    val linkedFilesError: String? = null
)

private data class LinkedFileEntry(
    val id: String,
    val name: String,
    val uri: String,
    val mimeType: String,
    val sizeBytes: Long,
    val addedAt: Long,
    val isPersistent: Boolean
)

/**
 * Manages real app-private folders named after each project:
 *   filesDir/ravan_projects/<sanitized_project_name>/
 *     ├── project_details.md
 *     ├── linked_files.json   (encrypted manifest of zero-copy device URI links)
 *     ├── gsd/                (encrypted GSD state markdown files)
 *     ├── notes/              (saved notes, plans, optional imported files)
 *     └── chats/              (project-scoped chat transcripts)
 *
 * Strictly zero-network and zero broad storage permissions required.
 * Secrets are masked via SensitiveDataMasker before text is written.
 */
object ProjectFolderManager {

    private const val ROOT_DIR = "ravan_projects"
    private const val LINKED_MANIFEST_FILE = "linked_files.json"
    private const val LINKED_PREFIX = "linked://"
    private const val MAX_PREVIEW_BYTES = 256_000 // 256 KB bounded preview cap (fits 6,000 UTF-8 words)
    private const val MAX_GSD_FILE_BYTES = 2 * 1024 * 1024 // 2 MB encrypted GSD/manifest/note/chat cap
    private const val ENC_PREFIX = "ENC1:"
    private val chatWriteLock = Any()
    private val projectDirLock = Any()

    private fun encryptWithinLimit(plainText: String, label: String): String {
        val encrypted = EncryptedVaultHelper.encrypt(plainText)
        if (encrypted.toByteArray(Charsets.UTF_8).size > MAX_GSD_FILE_BYTES) {
            error("$label is too large to encrypt safely (max 2 MB encrypted). Split it into smaller parts.")
        }
        return encrypted
    }

    private fun startsWithEncryptedPrefix(file: File): Boolean {
        if (!file.isFile || file.length() < ENC_PREFIX.length) return false
        return runCatching {
            val header = ByteArray(ENC_PREFIX.length)
            file.inputStream().use { input ->
                var offset = 0
                while (offset < header.size) {
                    val read = input.read(header, offset, header.size - offset)
                    if (read <= 0) return false
                    offset += read
                }
            }
            String(header, Charsets.UTF_8) == ENC_PREFIX
        }.getOrDefault(false)
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream(minOf(maxBytes, 16_384))
        val buf = ByteArray(8192)
        var remaining = maxBytes
        while (remaining > 0) {
            val toRead = minOf(buf.size, remaining)
            val read = input.read(buf, 0, toRead)
            if (read <= 0) break
            out.write(buf, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }

    private fun isLikelyBinary(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        var nulCount = 0
        var controlCount = 0
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            if (v == 0) nulCount++
            if (v < 0x09 || (v in 0x0E..0x1F && v != 0x1B)) controlCount++
        }
        return nulCount > 0 || controlCount > bytes.size / 10
    }

    private fun isTextFileName(name: String, mimeType: String? = null): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        if (lower.endsWith(".md") || lower.endsWith(".txt") || lower.endsWith(".json") ||
            lower.endsWith(".csv") || lower.endsWith(".kt") || lower.endsWith(".java") ||
            lower.endsWith(".py") || lower.endsWith(".xml") || lower.endsWith(".sql") ||
            lower.endsWith(".js") || lower.endsWith(".ts") || lower.endsWith(".log") ||
            lower.endsWith(".yaml") || lower.endsWith(".yml") || lower.endsWith(".html") ||
            lower.endsWith(".css")
        ) return true
        return mimeType != null && (
            mimeType.startsWith("text/") ||
                mimeType == "application/json" ||
                mimeType == "application/xml"
            )
    }

    fun formatByteSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L * 1024L -> String.format(Locale.getDefault(), "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
        bytes > 0L -> "$bytes B"
        else -> "linked"
    }

    fun folderSlug(projectName: String): String {
        val trimmed = projectName.trim()
        val cleaned = trimmed
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), "_")
            .trim('_', '.')
            .take(36)
            .ifBlank { "Untitled_Project" }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(trimmed.lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8))
        val shortHash = digest.take(4).joinToString("") { "%02x".format(it) }
        return "${cleaned}_$shortHash"
    }

    fun displayFolderPath(projectName: String): String = "ravan_projects/${folderSlug(projectName)}/"

    private fun rootDir(context: Context): File {
        val dir = File(context.filesDir, ROOT_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun legacyFolderSlug(projectName: String): String =
        projectName.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), "_")
            .trim('_', '.')
            .take(48)
            .ifBlank { "Untitled_Project" }

    /**
     * Resolves the hashed project directory and transparently migrates any pre-hash
     * legacy folder (`ravan_projects/<legacySlug>/`) on first access.
     */
    private fun projectDir(context: Context, projectName: String): File = synchronized(projectDirLock) {
        val current = File(rootDir(context), folderSlug(projectName))
        val legacy = File(rootDir(context), legacyFolderSlug(projectName))
        if (legacy != current && !current.exists() && legacy.isDirectory) {
            check(legacy.renameTo(current)) { "Could not move the old project folder." }
        }
        current
    }

    fun ensureProjectFolder(context: Context, projectName: String): File {
        val projDir = projectDir(context, projectName)
        if (!projDir.exists()) projDir.mkdirs()
        File(projDir, "notes").apply { if (!exists()) mkdirs() }
        File(projDir, "chats").apply { if (!exists()) mkdirs() }
        File(projDir, "gsd").apply { if (!exists()) mkdirs() }
        return projDir
    }

    fun renameProjectFolder(context: Context, oldName: String, newName: String) {
        val oldDir = projectDir(context, oldName)
        val newDir = projectDir(context, newName)
        if (oldDir == newDir) return
        if (oldDir.exists() && !newDir.exists()) {
            check(oldDir.renameTo(newDir)) { "Could not rename the project folder." }
        } else {
            ensureProjectFolder(context, newName)
        }
    }

    fun syncProjectDetails(context: Context, project: ProjectEntity) {
        runCatching {
            val dir = ensureProjectFolder(context, project.name)
            val stamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
            val content = buildString {
                append("# ${project.name}\n")
                append("Status: ${project.status}\n")
                append("Updated: $stamp\n")
                append("Folder: ${displayFolderPath(project.name)}\n\n")
                append("## Goal\n${project.goal.ifBlank { "(not set)" }}\n\n")
                append("## Key Decisions\n${project.decisions.ifBlank { "(none yet)" }}\n\n")
                append("## Built So Far\n${project.builtSoFar.ifBlank { "(none yet)" }}\n\n")
                append("## Next Steps\n${project.nextSteps.ifBlank { "(none yet)" }}\n")
            }
            val masked = SensitiveDataMasker.mask(content).sanitizedText
            val encrypted = encryptWithinLimit(masked, "Project details")
            writeTextAtomically(File(dir, "project_details.md"), encrypted)
        }
    }

    fun saveNoteFile(
        context: Context,
        projectName: String,
        titleOrFileName: String,
        content: String
    ): Result<File> = runCatching {
        val dir = ensureProjectFolder(context, projectName)
        val notesDir = File(dir, "notes").apply { if (!exists()) mkdirs() }
        val base = titleOrFileName
            .trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), "_")
            .trim('_', '.')
            .take(48)
            .ifBlank { "note_${System.currentTimeMillis()}" }
        val finalName = if (base.contains('.')) base else "$base.md"
        val file = File(notesDir, finalName)
        val masked = SensitiveDataMasker.mask(content).sanitizedText
        // Fail closed: encryptWithinLimit throws if encryption fails or exceeds the 2 MB read limit.
        val encrypted = encryptWithinLimit(masked, "Note '$finalName'")
        writeTextAtomically(file, encrypted)
        file
    }

    fun appendChatTurn(
        context: Context,
        projectName: String,
        threadId: Long,
        threadTitle: String,
        promptText: String,
        responseText: String
    ): Result<Unit> = runCatching {
        synchronized(chatWriteLock) {
            val dir = ensureProjectFolder(context, projectName)
            val chatsDir = File(dir, "chats").apply { if (!exists()) mkdirs() }
            val safeTitle = folderSlug(threadTitle).take(28)
            val file = File(chatsDir, "chat_${threadId}_$safeTitle.txt")
            val target = chatsDir.listFiles()?.firstOrNull { it.name.startsWith("chat_${threadId}_") } ?: file
            val existingText = if (target.isFile) {
                if (target.length() > MAX_GSD_FILE_BYTES) {
                    error("Saved chat copy '${target.name}' is too large to update safely. Nothing was overwritten.")
                }
                val raw = target.inputStream().use { s ->
                    String(readBoundedBytes(s, MAX_GSD_FILE_BYTES), Charsets.UTF_8)
                }
                val decrypted = EncryptedVaultHelper.decryptStrict(raw).getOrElse { err ->
                    throw IllegalStateException(
                        "Could not decrypt chat copy '${target.name}'. Nothing was overwritten.",
                        err
                    )
                }
                if (decrypted.trim() == EncryptedVaultHelper.UNAVAILABLE_PLACEHOLDER) {
                    error("Saved chat copy '${target.name}' is unreadable. Nothing was overwritten.")
                }
                decrypted
            } else {
                ""
            }
            val stamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
            val safePrompt = SensitiveDataMasker.mask(promptText).sanitizedText
            val safeResp = SensitiveDataMasker.mask(responseText).sanitizedText
            val block = buildString {
                if (existingText.isNotEmpty()) append(existingText)
                append("[$stamp]\n")
                if (safePrompt.isNotBlank()) append("You: $safePrompt\n")
                if (safeResp.isNotBlank()) append("RAVAN: $safeResp\n")
                append("\n")
            }
            // Fail closed: encryptWithinLimit throws if encryption fails or exceeds the 2 MB read limit.
            val encrypted = encryptWithinLimit(block, "Chat copy '${target.name}'")
            writeTextAtomically(target, encrypted)
        }
    }

    /**
     * Streams a file into the project folder with no artificial upload size limit.
     * For zero-copy referencing, prefer [linkFile].
     */
    fun importFile(
        context: Context,
        projectName: String,
        uri: Uri,
        displayName: String
    ): Result<File> = runCatching {
        val dir = ensureProjectFolder(context, projectName)
        val notesDir = File(dir, "notes").apply { if (!exists()) mkdirs() }
        val safeName = displayName
            .trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .take(64)
            .ifBlank { "imported_${System.currentTimeMillis()}.bin" }
        val target = File(notesDir, safeName)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                    }
                }
            } ?: error("Unable to open selected file.")
        } catch (t: Throwable) {
            target.delete()
            throw t
        }
        target
    }

    private fun writeTextAtomically(target: File, text: String) {
        val tmp = File(target.parentFile, "${target.name}.${UUID.randomUUID()}.tmp")
        try {
            tmp.writeText(text, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(text, Charsets.UTF_8)
                tmp.delete()
            }
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    private fun readLinkedEntriesResult(context: Context, projectName: String): Result<List<LinkedFileEntry>> {
        val manifest = File(ensureProjectFolder(context, projectName), LINKED_MANIFEST_FILE)
        if (!manifest.isFile) return Result.success(emptyList())
        return runCatching {
            if (manifest.length() > MAX_GSD_FILE_BYTES) {
                error("Linked files list is too large to read safely. Existing links were left unchanged.")
            }
            val raw = manifest.inputStream().use { s ->
                String(readBoundedBytes(s, MAX_GSD_FILE_BYTES), Charsets.UTF_8)
            }
            val json = EncryptedVaultHelper.decryptStrict(raw).getOrElse { err ->
                throw IllegalStateException(
                    "Could not decrypt linked files list. Existing links were left unchanged.",
                    err
                )
            }
            if (json.trim() == EncryptedVaultHelper.UNAVAILABLE_PLACEHOLDER) {
                error("Linked files list is unreadable. Existing links were left unchanged.")
            }
            val arr = try {
                JSONArray(json)
            } catch (e: Exception) {
                throw IllegalStateException(
                    "Linked files list is corrupted or unreadable. Existing links were left unchanged.",
                    e
                )
            }
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val uri = obj.optString("uri").takeIf { it.isNotBlank() } ?: continue
                    add(
                        LinkedFileEntry(
                            id = id,
                            name = obj.optString("name", "Linked File"),
                            uri = uri,
                            mimeType = obj.optString("mimeType", ""),
                            sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                            addedAt = obj.optLong("addedAt", System.currentTimeMillis()),
                            isPersistent = obj.optBoolean("isPersistent", true)
                        )
                    )
                }
            }
        }
    }

    private fun writeLinkedEntries(context: Context, projectName: String, entries: List<LinkedFileEntry>): Result<Unit> =
        runCatching {
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("name", e.name)
                        put("uri", e.uri)
                        put("mimeType", e.mimeType)
                        put("sizeBytes", e.sizeBytes)
                        put("addedAt", e.addedAt)
                        put("isPersistent", e.isPersistent)
                    }
                )
            }
            // Fail closed: encryptWithinLimit throws if encryption fails or exceeds the 2 MB read limit.
            val encrypted = encryptWithinLimit(arr.toString(), "Linked files list")
            val manifest = File(ensureProjectFolder(context, projectName), LINKED_MANIFEST_FILE)
            writeTextAtomically(manifest, encrypted)
        }

    /**
     * Links an on-device file by persistent content URI — ZERO copy made and NO file-size limit.
     * The manifest entry is stored encrypted inside the project folder.
     */
    fun linkFile(
        context: Context,
        projectName: String,
        uri: Uri,
        displayName: String,
        mimeType: String?,
        sizeBytes: Long,
        isPersistent: Boolean
    ): Result<ProjectFolderFile> = runCatching {
        val uriString = uri.toString()
        require(uriString.isNotBlank()) { "Invalid file address." }
        val safeName = displayName.trim().ifBlank { "linked_file" }
        // Fail closed: abort before writing if the existing link manifest cannot be decrypted or parsed.
        val existing = readLinkedEntriesResult(context, projectName).getOrThrow()
        val existingMatch = existing.firstOrNull { it.uri == uriString }
        val entry = LinkedFileEntry(
            id = existingMatch?.id ?: UUID.randomUUID().toString(),
            name = safeName,
            uri = uriString,
            mimeType = mimeType.orEmpty(),
            sizeBytes = sizeBytes.coerceAtLeast(0L),
            addedAt = System.currentTimeMillis(),
            isPersistent = isPersistent
        )
        val updated = existing.filterNot { it.uri == uriString } + entry
        writeLinkedEntries(context, projectName, updated).getOrThrow()
        ProjectFolderFile(
            relativePath = "$LINKED_PREFIX${entry.id}",
            name = entry.name,
            folderGroup = "Linked Files",
            sizeBytes = entry.sizeBytes,
            lastModified = entry.addedAt,
            isTextReadable = isTextFileName(entry.name, entry.mimeType),
            isLinked = true,
            linkedUri = entry.uri,
            isPersistent = entry.isPersistent
        )
    }

    fun listFiles(context: Context, projectName: String): List<ProjectFolderFile> =
        listFilesWithStatus(context, projectName).files

    fun listFilesWithStatus(context: Context, projectName: String): ProjectFolderListing {
        val projDir = ensureProjectFolder(context, projectName)
        val result = mutableListOf<ProjectFolderFile>()

        fun collect(file: File, group: String) {
            if (!file.isFile) return
            if (file.name.endsWith(".tmp")) return
            if (group == "Details" && file.name == LINKED_MANIFEST_FILE) return
            val rel = file.relativeTo(projDir).path.replace('\\', '/')
            result.add(
                ProjectFolderFile(
                    relativePath = rel,
                    name = file.name,
                    folderGroup = group,
                    sizeBytes = file.length(),
                    lastModified = file.lastModified(),
                    isTextReadable = isTextFileName(file.name)
                )
            )
        }

        projDir.listFiles()?.forEach { collect(it, "Details") }
        File(projDir, "gsd").listFiles()?.forEach { collect(it, "GSD State") }
        val linkedRes = readLinkedEntriesResult(context, projectName)
        val linkedError = linkedRes.exceptionOrNull()?.let { err ->
            err.localizedMessage ?: "Could not read linked files list. Existing links were left unchanged."
        }
        linkedRes.getOrNull()?.forEach { entry ->
            result.add(
                ProjectFolderFile(
                    relativePath = "$LINKED_PREFIX${entry.id}",
                    name = entry.name,
                    folderGroup = "Linked Files",
                    sizeBytes = entry.sizeBytes,
                    lastModified = entry.addedAt,
                    isTextReadable = isTextFileName(entry.name, entry.mimeType),
                    isLinked = true,
                    linkedUri = entry.uri,
                    isPersistent = entry.isPersistent
                )
            )
        }
        File(projDir, "notes").listFiles()?.forEach { collect(it, "Notes & Files") }
        File(projDir, "chats").listFiles()?.forEach { collect(it, "Project Chats") }

        val sorted = result.sortedWith(compareBy<ProjectFolderFile> {
            when (it.folderGroup) {
                "Details" -> 0
                "GSD State" -> 1
                "Linked Files" -> 2
                "Notes & Files" -> 3
                else -> 4
            }
        }.thenByDescending { it.lastModified })
        return ProjectFolderListing(files = sorted, linkedFilesError = linkedError)
    }

    fun writeGsdFile(
        context: Context,
        projectName: String,
        fileName: String,
        content: String
    ): Result<File> = runCatching {
        val dir = ensureProjectFolder(context, projectName)
        val gsdDir = File(dir, "gsd").apply { if (!exists()) mkdirs() }
        val safeName = fileName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val file = File(gsdDir, safeName)
        val masked = SensitiveDataMasker.mask(content).sanitizedText
        // Fail closed: encryptWithinLimit throws if encryption fails or exceeds the 2 MB read limit.
        val encrypted = encryptWithinLimit(masked, "GSD file '$safeName'")
        writeTextAtomically(file, encrypted)
        file
    }

    /**
     * Strictly reads and decrypts a GSD file.
     * Returns Result.success(null) if the file does not exist,
     * Result.success(text) if decrypted cleanly, or
     * Result.failure(...) if the file exists but cannot be read or decrypted.
     */
    fun readGsdFileResult(
        context: Context,
        projectName: String,
        fileName: String
    ): Result<String?> {
        val dir = ensureProjectFolder(context, projectName)
        val file = File(File(dir, "gsd"), fileName)
        if (!file.isFile) return Result.success(null)
        return runCatching {
            if (file.length() > MAX_GSD_FILE_BYTES) {
                error("Saved GSD file '$fileName' is too large to read safely. Nothing was overwritten.")
            }
            val raw = file.inputStream().use { s ->
                String(readBoundedBytes(s, MAX_GSD_FILE_BYTES), Charsets.UTF_8)
            }
            val decrypted = EncryptedVaultHelper.decryptStrict(raw).getOrElse { err ->
                throw IllegalStateException(
                    "Could not decrypt '$fileName'. Your saved file was left unchanged.",
                    err
                )
            }
            if (decrypted.trim() == EncryptedVaultHelper.UNAVAILABLE_PLACEHOLDER) {
                error("Saved GSD file '$fileName' is unreadable. Nothing was overwritten.")
            }
            decrypted
        }
    }

    fun hasGsdState(context: Context, projectName: String): Boolean {
        val dir = File(projectDir(context, projectName), "gsd")
        return File(dir, GsdWorkflowEngine.FILE_STATE).isFile
    }

    fun readFileText(context: Context, projectName: String, relativePath: String): String {
        if (relativePath.startsWith(LINKED_PREFIX)) {
            val id = relativePath.removePrefix(LINKED_PREFIX)
            val entries = readLinkedEntriesResult(context, projectName).getOrElse { err ->
                return err.localizedMessage
                    ?: "Could not decrypt linked files list. Existing links were left unchanged."
            }
            val entry = entries.firstOrNull { it.id == id } ?: return ""
            return try {
                val uri = Uri.parse(entry.uri)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bytes = readBoundedBytes(stream, MAX_PREVIEW_BYTES)
                    if (isLikelyBinary(bytes)) {
                        "Binary or unsupported file format (${formatByteSize(entry.sizeBytes)}).\nLinked directly from device (no copy stored).\nAddress: ${entry.uri}"
                    } else {
                        String(bytes, Charsets.UTF_8)
                    }
                } ?: "Could not open linked file. It may have been moved or deleted."
            } catch (_: SecurityException) {
                "Read permission expired for '${entry.name}'. Unlink and re-link it from the file picker to continue."
            } catch (_: Exception) {
                "Linked file '${entry.name}' could not be read (it may have been moved or deleted)."
            }
        }

        val projDir = ensureProjectFolder(context, projectName).canonicalFile
        val target = File(projDir, relativePath).canonicalFile
        if (!target.path.startsWith(projDir.path + File.separator) || !target.isFile) return ""
        return runCatching {
            val gsdDir = File(projDir, "gsd").canonicalFile
            val isGsdFile = target.path.startsWith(gsdDir.path + File.separator)
            val isEncryptedPayload = isGsdFile || startsWithEncryptedPrefix(target)
            val limit = if (isEncryptedPayload) MAX_GSD_FILE_BYTES else MAX_PREVIEW_BYTES
            if (isEncryptedPayload && target.length() > MAX_GSD_FILE_BYTES) {
                return "Saved file '${target.name}' is too large to decrypt and preview safely."
            }
            val bytes = target.inputStream().use { s -> readBoundedBytes(s, limit) }
            val raw = String(bytes, Charsets.UTF_8)
            if (isEncryptedPayload) {
                EncryptedVaultHelper.decryptStrict(raw).getOrElse {
                    "Could not decrypt '${target.name}'. The saved file was left unchanged."
                }
            } else if (isLikelyBinary(bytes)) {
                "Binary file (${formatByteSize(target.length())}) — text preview unavailable."
            } else {
                raw
            }
        }.getOrElse { "Could not read '${target.name}'." }
    }

    /**
     * Deletes a local copy inside the project folder, OR unlinks a zero-copy linked file
     * without touching the user's original file on the device.
     * Fails closed if the linked files manifest cannot be decrypted or parsed.
     */
    fun deleteFile(context: Context, projectName: String, relativePath: String): Result<Boolean> = runCatching {
        if (relativePath.startsWith(LINKED_PREFIX)) {
            val id = relativePath.removePrefix(LINKED_PREFIX)
            val existing = readLinkedEntriesResult(context, projectName).getOrThrow()
            val updated = existing.filterNot { it.id == id }
            if (updated.size == existing.size) return@runCatching false
            writeLinkedEntries(context, projectName, updated).getOrThrow()
            return@runCatching true
        }
        val projDir = ensureProjectFolder(context, projectName).canonicalFile
        val target = File(projDir, relativePath).canonicalFile
        if (!target.path.startsWith(projDir.path + File.separator) || !target.isFile) return@runCatching false
        target.delete()
    }

    fun deleteProjectFolder(context: Context, projectName: String) {
        runCatching {
            val dir = projectDir(context, projectName)
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    fun deleteAllProjectFolders(context: Context) {
        synchronized(projectDirLock) {
            runCatching {
                val root = File(context.filesDir, ROOT_DIR)
                if (root.exists()) root.deleteRecursively()
            }
        }
    }

    /**
     * Exports a project folder (details, decrypted GSD state, notes, chats, and linked_files.txt
     * reference list) into a user-selected ZIP archive via SAF (zero storage permissions needed).
     * Linked on-device files are referenced in linked_files.txt instead of duplicated into the ZIP.
     */
    fun exportProjectToZip(
        context: Context,
        project: ProjectEntity,
        destinationUri: Uri
    ): Result<Int> = runCatching {
        syncProjectDetails(context, project)
        val projDir = ensureProjectFolder(context, project.name)
        val slug = folderSlug(project.name)
        var entryCount = 0

        context.contentResolver.openOutputStream(destinationUri)?.use { rawOut ->
            ZipOutputStream(rawOut.buffered(8192)).use { zip ->
                val buf = ByteArray(8192)

                fun addTextEntry(entryName: String, text: String) {
                    zip.putNextEntry(ZipEntry("$slug/$entryName"))
                    zip.write(text.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    entryCount++
                }

                fun addRawFile(entryName: String, file: File) {
                    zip.putNextEntry(ZipEntry("$slug/$entryName"))
                    file.inputStream().use { input ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            zip.write(buf, 0, read)
                        }
                    }
                    zip.closeEntry()
                    entryCount++
                }

                fun addMaybeEncryptedFile(entryName: String, file: File) {
                    if (startsWithEncryptedPrefix(file)) {
                        if (file.length() > MAX_GSD_FILE_BYTES) {
                            error("Saved file '${file.name}' is too large to decrypt for export.")
                        }
                        val raw = file.inputStream().use { s ->
                            String(readBoundedBytes(s, MAX_GSD_FILE_BYTES), Charsets.UTF_8)
                        }
                        val decrypted = EncryptedVaultHelper.decryptStrict(raw).getOrElse { err ->
                            throw IllegalStateException(
                                "Could not decrypt '${file.name}' for export. Export aborted so nothing unreadable is included.",
                                err
                            )
                        }
                        if (decrypted.trim() == EncryptedVaultHelper.UNAVAILABLE_PLACEHOLDER) {
                            error("Saved file '${file.name}' is unreadable. Export aborted.")
                        }
                        addTextEntry(entryName, decrypted)
                    } else {
                        addRawFile(entryName, file)
                    }
                }

                val details = File(projDir, "project_details.md")
                if (details.isFile) {
                    addMaybeEncryptedFile("project_details.md", details)
                }

                File(projDir, "gsd").listFiles()?.sortedBy { it.name }?.forEach { file ->
                    if (!file.isFile || file.name.endsWith(".tmp")) return@forEach
                    if (file.length() > MAX_GSD_FILE_BYTES) {
                        error("Saved GSD file '${file.name}' is too large to export safely.")
                    }
                    val raw = file.inputStream().use { s ->
                        String(readBoundedBytes(s, MAX_GSD_FILE_BYTES), Charsets.UTF_8)
                    }
                    val decrypted = EncryptedVaultHelper.decryptStrict(raw).getOrElse { err ->
                        throw IllegalStateException(
                            "Could not decrypt '${file.name}' for export. Export aborted so nothing unreadable is included.",
                            err
                        )
                    }
                    if (decrypted.trim() == EncryptedVaultHelper.UNAVAILABLE_PLACEHOLDER) {
                        error("Saved GSD file '${file.name}' is unreadable. Export aborted.")
                    }
                    addTextEntry("gsd/${file.name}", decrypted)
                }

                File(projDir, "notes").listFiles()?.sortedBy { it.name }?.forEach { file ->
                    if (file.isFile && !file.name.endsWith(".tmp")) {
                        addMaybeEncryptedFile("notes/${file.name}", file)
                    }
                }

                File(projDir, "chats").listFiles()?.sortedBy { it.name }?.forEach { file ->
                    if (file.isFile && !file.name.endsWith(".tmp")) {
                        addMaybeEncryptedFile("chats/${file.name}", file)
                    }
                }

                val linkedEntries = readLinkedEntriesResult(context, project.name).getOrThrow()
                if (linkedEntries.isNotEmpty()) {
                    val linkedReport = buildString {
                        appendLine("# Linked On-Device Files (${project.name})")
                        appendLine("These files are referenced directly on your device (no copy was made in RAVAN or this ZIP):")
                        appendLine()
                        linkedEntries.forEachIndexed { idx, e ->
                            val access = if (e.isPersistent) "persistent" else "temporary"
                            appendLine("${idx + 1}. ${e.name} (${formatByteSize(e.sizeBytes)} • $access)")
                            appendLine("   URI: ${e.uri}")
                        }
                    }
                    addTextEntry("linked_files.txt", linkedReport)
                }
            }
        } ?: error("Unable to open download destination.")

        entryCount
    }
}
