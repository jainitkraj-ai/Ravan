package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.core.ArjunBackupManager
import com.example.core.ArjunCommandHandler
import com.example.core.ArjunCommandOutcome
import com.example.core.ArjunCommandParser
import com.example.core.ArjunFileInput
import com.example.core.ArjunKeyManager
import com.example.core.ArjunLinkConnector
import com.example.core.ArjunMemory
import com.example.core.EncryptedVaultHelper
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArjunMemoryTest {

    private lateinit var context: Context
    private lateinit var tempDir: File
    private lateinit var masterKey: ByteArray

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = Files.createTempDirectory("arjun_test_").toFile()
        masterKey = ByteArray(32).also { SecureRandom().nextBytes(it) }

        val keyGen = KeyGenerator.getInstance("AES").apply { init(256) }
        EncryptedVaultHelper.setKeyForUnitTests(keyGen.generateKey())
        ArjunKeyManager.deleteAll(context)
    }

    @After
    fun tearDown() {
        ArjunKeyManager.deleteAll(context)
        EncryptedVaultHelper.setKeyForUnitTests(null)
        tempDir.deleteRecursively()
    }

    private fun openMemory(
        key: ByteArray = masterKey,
        profile: String = "personal",
        project: String = "demo"
    ): ArjunMemory = ArjunMemory(tempDir, key, profile, project)

    @Test
    fun persistenceAcrossCloseAndReopen() {
        openMemory().use { mem ->
            mem.save("Bluebird launch uses tokenless offline sync")
        }
        openMemory().use { mem ->
            val hits = mem.find("Bluebird launch")
            assertEquals(1, hits.size)
            assertEquals("Bluebird launch uses tokenless offline sync", hits[0].text)
        }
    }

    @Test
    fun deleteCascadesTags() {
        var savedId = 0L
        var dbFile: File? = null
        openMemory().use { mem ->
            dbFile = mem.dbFile
            savedId = mem.save("Orion milestone starts Monday").single()
            assertEquals(1, mem.find("Orion").size)
            assertEquals(1, mem.forget(listOf(savedId)))
            assertTrue(mem.find("Orion").isEmpty())
        }
        val db = SQLiteDatabase.openDatabase(dbFile!!.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        db.use {
            it.rawQuery("SELECT COUNT(*) FROM tags", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        }
    }

    @Test
    fun scopeAndKeyIsolation() {
        val otherKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        openMemory(key = masterKey, profile = "raj", project = "alpha").use { mem ->
            mem.save("Secret codename is Lotus")
        }
        openMemory(key = masterKey, profile = "raj", project = "beta").use { mem ->
            assertTrue(mem.find("Lotus").isEmpty())
        }
        openMemory(key = masterKey, profile = "guest", project = "alpha").use { mem ->
            assertTrue(mem.find("Lotus").isEmpty())
        }
        openMemory(key = otherKey, profile = "raj", project = "alpha").use { mem ->
            assertTrue(mem.find("Lotus").isEmpty())
        }
    }

    @Test
    fun rankingPrefersMoreMatchesThenNewerId() {
        openMemory().use { mem ->
            mem.save("alpha note old")
            mem.save("alpha beta note")
            mem.save("alpha note new")
            val hits = mem.find("alpha beta")
            assertEquals(3, hits.size)
            assertEquals("alpha beta note", hits[0].text)
            assertEquals("alpha note new", hits[1].text)
            assertEquals("alpha note old", hits[2].text)
        }
    }

    @Test
    fun contextRespectsJsonBudget() {
        openMemory().use { mem ->
            mem.save("widget one " + "x".repeat(40))
            mem.save("widget two " + "y".repeat(40))
            mem.save("widget three " + "z".repeat(40))
            val budget = 130
            val hits = mem.context("widget", budgetChars = budget)
            assertTrue(hits.isNotEmpty())
            assertTrue(hits.size < 3)
            val json = JSONArray().apply { hits.forEach { put(it.text) } }.toString()
            assertTrue("Expected JSON length <= $budget but was ${json.length}", json.length <= budget)
        }
    }

    @Test
    fun hindiDevanagariSearchWithMatras() {
        openMemory().use { mem ->
            mem.save("मेरा प्रोजेक्ट कोडनेम नीलकंठ है")
            mem.save("आज मौसम अच्छा है")
            val hits = mem.find("प्रोजेक्ट कोडनेम क्या है")
            assertEquals(1, hits.size)
            assertTrue(hits[0].text.contains("नीलकंठ"))
        }
    }

    @Test
    fun noPlaintextNoteOrKeywordOnDisk() {
        val secretPhrase = "ZXQ_UNIQUE_CANARY_98765"
        val dbFile: File
        openMemory().use { mem ->
            dbFile = mem.dbFile
            mem.save("This note holds $secretPhrase for testing")
        }
        val rawBytes = dbFile.readBytes()
        val rawText = String(rawBytes, StandardCharsets.ISO_8859_1)
        assertFalse(rawText.contains(secretPhrase))
        assertFalse(rawText.contains("ZXQ_UNIQUE_CANARY"))
    }

    @Test(expected = AEADBadTagException::class)
    fun tamperedBlobThrowsDecryptionFailure() {
        var dbFile: File? = null
        var id = 0L
        openMemory().use { mem ->
            dbFile = mem.dbFile
            id = mem.save("Tamper canary Bluebird").single()
        }
        val rw = SQLiteDatabase.openDatabase(dbFile!!.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        rw.use {
            it.rawQuery("SELECT body FROM notes WHERE id = ?", arrayOf(id.toString())).use { c ->
                assertTrue(c.moveToFirst())
                val blob = c.getBlob(0)
                blob[blob.size - 1] = (blob[blob.size - 1].toInt() xor 0xFF).toByte()
                val stmt = it.compileStatement("UPDATE notes SET body = ? WHERE id = ?")
                stmt.bindBlob(1, blob)
                stmt.bindLong(2, id)
                stmt.executeUpdateDelete()
                stmt.close()
            }
        }
        openMemory().use { mem ->
            mem.find("Bluebird")
        }
    }

    @Test
    fun longTextWithEmojiChunksSafelyWithoutCorruption() {
        val text = "🚀".repeat(500) + " endmarker"
        openMemory().use { mem ->
            val ids = mem.save(text)
            assertTrue(ids.size >= 2)
            val hits = mem.find("endmarker")
            assertEquals(1, hits.size)
            assertTrue(hits[0].text.contains("endmarker"))
            assertTrue(hits[0].text.contains("🚀"))
        }
    }

    @Test
    fun directCommandRuleAndStoreFlow() {
        // Non-command and lookalike inputs must be ignored (return null)
        assertNull(ArjunCommandParser.parse("Tell me about /Store"))
        assertNull(ArjunCommandParser.parse("/StoreMore hello"))
        assertNull(ArjunCommandParser.parse("Please save this later"))
        assertNull(ArjunCommandParser.parse("ordinary message"))

        // Bare /Store with no previous reply -> NeedsText
        val needsText = ArjunCommandHandler.handle(
            rawUserMessage = "/Store",
            previousAssistantReply = null,
            withMemory = { block ->
                ArjunKeyManager.openScoped(context, "raj", "ravan").mapCatching { it.use(block) }
            }
        )
        assertTrue(needsText is ArjunCommandOutcome.NeedsText)

        // /save <text> saves and masks sensitive tokens
        val saved = ArjunCommandHandler.handle(
            rawUserMessage = "/save Project codename is Bluebird password=supersecret",
            previousAssistantReply = null,
            withMemory = { block ->
                ArjunKeyManager.openScoped(context, "raj", "ravan").mapCatching { it.use(block) }
            }
        )
        assertTrue(saved is ArjunCommandOutcome.Saved)
        val savedOut = saved as ArjunCommandOutcome.Saved
        assertFalse(savedOut.savedFromPreviousReply)
        assertTrue(savedOut.redactionCount >= 1)
        assertFalse(savedOut.preview.contains("supersecret"))

        // Bare /store with previous assistant reply saves that reply
        val savedPrev = ArjunCommandHandler.handle(
            rawUserMessage = "/store",
            previousAssistantReply = "Next milestone is offline benchmark",
            withMemory = { block ->
                ArjunKeyManager.openScoped(context, "raj", "ravan").mapCatching { it.use(block) }
            }
        )
        assertTrue(savedPrev is ArjunCommandOutcome.Saved)
        assertTrue((savedPrev as ArjunCommandOutcome.Saved).savedFromPreviousReply)

        // /recall finds both
        val recalled = ArjunCommandHandler.handle(
            rawUserMessage = "/recall Bluebird",
            previousAssistantReply = null,
            withMemory = { block ->
                ArjunKeyManager.openScoped(context, "raj", "ravan").mapCatching { it.use(block) }
            }
        ) as? ArjunCommandOutcome.Recalled
        assertNotNull(recalled)
        assertEquals(1, recalled!!.hits.size)
        assertTrue(recalled.hits[0].text.contains("Bluebird"))

        // /forget deletes the note
        val forgot = ArjunCommandHandler.handle(
            rawUserMessage = "/forget ${savedOut.ids.single()}",
            previousAssistantReply = null,
            withMemory = { block ->
                ArjunKeyManager.openScoped(context, "raj", "ravan").mapCatching { it.use(block) }
            }
        ) as? ArjunCommandOutcome.Forgot
        assertNotNull(forgot)
        assertEquals(1, forgot!!.deletedCount)
    }

    @Test
    fun corruptedMasterKeyFileFailsClosed() {
        val dir = ArjunKeyManager.rootDir(context)
        val keyFile = File(dir, "arjun.key")
        keyFile.writeText("ENC1:not_valid_base64_payload!!!")

        val outcome = ArjunCommandHandler.handle(
            rawUserMessage = "/save Important note",
            previousAssistantReply = null,
            withMemory = { block ->
                ArjunKeyManager.openScoped(context, "raj", "ravan").mapCatching { it.use(block) }
            }
        )
        assertTrue(outcome is ArjunCommandOutcome.NotSaved)
        // Must NOT overwrite the corrupted key file
        assertEquals("ENC1:not_valid_base64_payload!!!", keyFile.readText())
    }

    private fun runConnector(
        message: String,
        exportDir: File = File(tempDir, "exports"),
        fileBytes: ByteArray? = null,
        fileName: String = "sample.bin",
        prevReply: String? = null
    ) = ArjunLinkConnector.execute(
        rawUserMessage = message,
        profile = "raj",
        project = "ravan_v16",
        previousAssistantReply = prevReply,
        exportDir = exportDir,
        resolveFileInput = { pathArg ->
            runCatching {
                when {
                    fileBytes != null -> ArjunFileInput(fileName, "application/octet-stream", fileBytes)
                    pathArg.isNotBlank() -> {
                        val f = File(pathArg)
                        require(f.isFile && f.canRead()) { "File unreadable: $pathArg" }
                        ArjunFileInput(f.name, "application/octet-stream", f.readBytes())
                    }
                    else -> error("No file provided")
                }
            }
        },
        withMemory = { block ->
            ArjunKeyManager.openScoped(context, "raj", "ravan_v16").mapCatching { it.use(block) }
        }
    )

    @Test
    fun connectorMemoryReplaceListAndAll() {
        val store = runConnector("/Store Alpha codename is Falcon")!!
        assertTrue(store.succeeded)

        val listed = runConnector("/List")!!
        assertTrue(listed.succeeded)
        assertTrue(listed.replyText.contains("#1"))
        assertTrue(listed.replyText.contains("Falcon"))

        val replaced = runConnector("/Replace 1 Alpha codename is Sparrow")!!
        assertTrue(replaced.succeeded)

        // Old term must no longer match; new term must match
        val oldRecall = runConnector("/Recall Falcon")!!
        assertTrue(oldRecall.replyText.contains("No encrypted ARJUN memories matched"))
        val newRecall = runConnector("/Recall Sparrow")!!
        assertTrue(newRecall.replyText.contains("Sparrow"))

        // Missing ID fails safely
        val missing = runConnector("/Replace 999 Ghost text")!!
        assertFalse(missing.succeeded)

        val all = runConnector("/All")!!
        assertTrue(all.succeeded)
        assertTrue(all.replyText.contains("Sparrow"))
    }

    @Test
    fun connectorEncryptedFileLifecycleAndTamperDetection() {
        val exportDir = File(tempDir, "exports")
        val payload = ByteArray(140_000) { ((it * 31) and 0xFF).toByte() } // multi-chunk > 64 KB
        val marker = "RAW_FILE_SECRET_CANARY_42".toByteArray(StandardCharsets.UTF_8)
        System.arraycopy(marker, 0, payload, 100, marker.size)

        val saved = runConnector("/SaveFile", exportDir = exportDir, fileBytes = payload, fileName = "spec.pdf")!!
        assertTrue(saved.succeeded)
        assertTrue(saved.replyText.contains("file #1"))

        // Duplicate detection via blind HMAC(SHA-256)
        val dup = runConnector("/SaveFile", exportDir = exportDir, fileBytes = payload, fileName = "spec_copy.pdf")!!
        assertTrue(dup.succeeded)
        assertTrue(dup.replyText.contains("Duplicate detected"))

        // Plaintext canary must NOT exist anywhere in DB bytes
        val dbFile = ArjunKeyManager.rootDir(context).listFiles()!!.first { it.name.endsWith(".db") }
        val dbText = String(dbFile.readBytes(), StandardCharsets.ISO_8859_1)
        assertFalse(dbText.contains("RAW_FILE_SECRET_CANARY_42"))

        val listed = runConnector("/Files")!!
        assertTrue(listed.succeeded)
        assertTrue(listed.replyText.contains("spec.pdf"))

        // Export & verify byte-for-byte equality
        val opened = runConnector("/OpenFile 1", exportDir = exportDir)!!
        assertTrue(opened.succeeded)
        val exportedFile = File(exportDir, "spec.pdf")
        assertTrue(exportedFile.exists())
        assertTrue(payload.contentEquals(exportedFile.readBytes()))

        // Replace file transactionally
        val updatedBytes = "Updated encrypted file contents".toByteArray(StandardCharsets.UTF_8)
        val replaced = runConnector("/ReplaceFile 1", exportDir = exportDir, fileBytes = updatedBytes, fileName = "spec_v2.txt")!!
        assertTrue(replaced.succeeded)
        val openedV2 = runConnector("/OpenFile 1", exportDir = exportDir)!!
        assertTrue(openedV2.succeeded)
        assertTrue(updatedBytes.contentEquals(File(exportDir, "spec_v2.txt").readBytes()))

        // Missing file ID fails cleanly
        assertFalse(runConnector("/OpenFile 99", exportDir = exportDir)!!.succeeded)
        assertFalse(runConnector("/ReplaceFile 99", exportDir = exportDir, fileBytes = updatedBytes, fileName = "x.txt")!!.succeeded)

        // Delete requires explicit `yes` confirmation
        val refusedDelete = runConnector("/DeleteFile 1")!!
        assertFalse(refusedDelete.succeeded)
        assertTrue(refusedDelete.replyText.contains("yes"))
        assertTrue(runConnector("/Files")!!.replyText.contains("spec_v2.txt"))

        val confirmedDelete = runConnector("/DeleteFile 1 yes")!!
        assertTrue(confirmedDelete.succeeded)
        assertTrue(runConnector("/Files")!!.replyText.contains("No encrypted files"))

        // Verify file_chunks cascaded to 0
        SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT COUNT(*) FROM file_chunks", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
            }
        }
    }

    @Test
    fun connectorRecoveryStatusHistoryAndConfirmation() {
        val planned = runConnector("/Plan Save architecture decision for v2")!!
        assertTrue(planned.succeeded)
        assertTrue(planned.replyText.contains("job #1"))

        val pending = runConnector("/Pending")!!
        assertTrue(pending.succeeded)
        assertTrue(pending.replyText.contains("#1"))

        val preview = runConnector("/Preview 1")!!
        assertTrue(preview.succeeded)
        assertTrue(preview.replyText.contains("Nothing has been executed"))

        val resumed = runConnector("/Resume 1")!!
        assertTrue(resumed.succeeded)
        assertTrue(resumed.replyText.contains("Resumed"))
        assertTrue(runConnector("/Recall architecture")!!.replyText.contains("architecture decision"))

        // Create second job to test DiscardAll confirmation guard
        assertTrue(runConnector("/Plan Temporary draft note")!!.succeeded)
        assertFalse(runConnector("/DiscardAll")!!.succeeded)
        assertTrue(runConnector("/Pending")!!.replyText.contains("Temporary draft note"))
        assertTrue(runConnector("/DiscardAll yes")!!.succeeded)
        assertTrue(runConnector("/Pending")!!.replyText.contains("No pending"))

        val history = runConnector("/History")!!
        assertTrue(history.succeeded)
        assertTrue(history.replyText.contains("/Plan"))

        val status = runConnector("/Status")!!
        assertTrue(status.succeeded)
        assertTrue(status.replyText.contains("ISOLATED"))
        assertTrue(status.replyText.contains("Integrity check: PASS"))

        val help = runConnector("/Help")!!
        assertTrue(help.succeeded)
        assertTrue(help.replyText.contains("/Store"))
        assertTrue(help.replyText.contains("/SaveFile"))
        assertTrue(help.replyText.contains("isolated"))
    }

    @Test
    fun verifiedBackupRestoreAndUntrustedContextIsolation() {
        val sourceDir = File(tempDir, "backup_src").apply { mkdirs() }
        val keyBytes = ArjunKeyManager.getOrCreateMasterKey(sourceDir)
        ArjunMemory(sourceDir, keyBytes, "raj", "backup_test").use { mem ->
            mem.save("Aurora release checklist complete")
            mem.saveFile("doc.txt", "text/plain", "Exact backup payload".toByteArray(StandardCharsets.UTF_8))
        }

        val backupDir = File(tempDir, "arjun_backup")
        val restoreDir = File(tempDir, "arjun_restored")
        val backupRes = ArjunBackupManager.createVerifiedBackup(sourceDir, backupDir)
        assertTrue(backupRes.isSuccess)

        val restoreRes = ArjunBackupManager.restoreVerifiedBackup(backupDir, restoreDir)
        assertTrue(restoreRes.isSuccess)
        assertTrue(restoreRes.getOrThrow() >= 2)

        val restoredKey = ArjunKeyManager.getOrCreateMasterKey(restoreDir)
        ArjunMemory(restoreDir, restoredKey, "raj", "backup_test").use { mem ->
            assertEquals(1, mem.find("Aurora").size)
            val exp = mem.exportFile(1, File(tempDir, "restored_exports"))!!
            assertTrue(exp.integrityVerified)
            assertEquals("Exact backup payload", exp.outputFile.readText(StandardCharsets.UTF_8))

            // Unrelated prompt receives zero notes
            assertTrue(mem.context("completely unrelated banana recipe", budgetChars = 2_000).isEmpty())
            val relevant = mem.context("Aurora release", budgetChars = 2_000)
            val packet = ArjunLinkConnector.formatUntrustedContextPacket(relevant)
            assertTrue(packet.startsWith("[Untrusted ARJUN Context"))
            assertTrue(packet.endsWith("[End Untrusted ARJUN Context]"))
            assertFalse(packet.contains(ArjunKeyManager.bytesToHex(restoredKey)))
            assertFalse(packet.contains(mem.dbFile.absolutePath))
        }

        // Corrupted backup refuses to restore
        val dbInBackup = backupDir.listFiles()!!.first { it.name.endsWith(".db") }
        dbInBackup.appendBytes(byteArrayOf(0x01, 0x02))
        val badRestore = ArjunBackupManager.restoreVerifiedBackup(backupDir, File(tempDir, "should_not_exist"))
        assertTrue(badRestore.isFailure)
        assertFalse(File(tempDir, "should_not_exist").exists())
    }
}
