package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.core.AnswerContinuationHelper
import com.example.core.ArjunKeyManager
import com.example.core.ArjunMemory
import com.example.core.EncryptedVaultHelper
import com.example.core.IncompleteReason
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
import java.nio.file.Files
import java.security.SecureRandom
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SelfImproveAndContinueTest {

    private lateinit var context: Context
    private lateinit var tempDir: File
    private lateinit var masterKey: ByteArray

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = Files.createTempDirectory("ravan_self_improve_").toFile()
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

    @Test
    fun detectsIncompleteRepliesAcrossFormats() {
        assertEquals(
            IncompleteReason.UNCLOSED_CODE_FENCE,
            AnswerContinuationHelper.detectIncomplete("Here is code:\n```kotlin\nfun main() {")
        )
        assertEquals(
            IncompleteReason.TRAILING_PUNCTUATION,
            AnswerContinuationHelper.detectIncomplete("The key advantages are speed, safety,")
        )
        assertEquals(
            IncompleteReason.TRAILING_CONNECTOR,
            AnswerContinuationHelper.detectIncomplete("We chose offline mode because")
        )
        assertEquals(
            IncompleteReason.TRAILING_CONNECTOR,
            AnswerContinuationHelper.detectIncomplete("हमने ऑफलाइन मोड चुना क्योंकि")
        )
        assertEquals(
            IncompleteReason.INCOMPLETE_LIST_ITEM,
            AnswerContinuationHelper.detectIncomplete("Steps:\n1. Open settings\n2.")
        )
        assertEquals(
            IncompleteReason.UNCLOSED_BRACKET,
            AnswerContinuationHelper.detectIncomplete("Save the encrypted file (using AES-256")
        )
        assertEquals(
            IncompleteReason.MISSING_ENDING,
            AnswerContinuationHelper.detectIncomplete(
                "This is a longer generated explanation that stops abruptly in the middle of explaining how memory works on small devices"
            )
        )

        // Complete replies and receipts must return null
        assertNull(AnswerContinuationHelper.detectIncomplete("All done. Your note is encrypted."))
        assertNull(AnswerContinuationHelper.detectIncomplete("यह पूरा उत्तर है।"))
        assertNull(AnswerContinuationHelper.detectIncomplete("Saved to ARJUN as #1"))
    }

    @Test
    fun recognizesContinueCommandsInEnglishAndHindi() {
        assertTrue(AnswerContinuationHelper.isContinueCommand("continue"))
        assertTrue(AnswerContinuationHelper.isContinueCommand("/continue"))
        assertTrue(AnswerContinuationHelper.isContinueCommand("Continue from there."))
        assertTrue(AnswerContinuationHelper.isContinueCommand("aage batao"))
        assertTrue(AnswerContinuationHelper.isContinueCommand("आगे बताओ"))
        assertFalse(AnswerContinuationHelper.isContinueCommand("Tell me what continue means in Kotlin"))
    }

    @Test
    fun buildsCompactLowRamPromptAndStitchesWithoutOverlap() {
        val longAnswer = "Part one. ".repeat(120) + "The engine stores chunks encrypted inside SQLite using"
        val lowRamPrompt = AnswerContinuationHelper.buildContinuationPrompt(
            originalPrompt = "Explain ARJUN storage",
            existingAnswer = longAnswer,
            lowRamMode = true
        )
        assertTrue(lowRamPrompt.tailAnchor.length <= AnswerContinuationHelper.LOW_RAM_TAIL_ANCHOR_CHARS)
        assertTrue(lowRamPrompt.contextPacket.contains("using"))

        val stitched = AnswerContinuationHelper.stitchContinuation(
            existing = "The engine stores chunks encrypted inside SQLite using",
            continuation = "Continuing from where I left off: inside SQLite using AES-256-GCM tags."
        )
        assertEquals(
            "The engine stores chunks encrypted inside SQLite using AES-256-GCM tags.",
            stitched
        )

        val punctStitched = AnswerContinuationHelper.stitchContinuation(
            existing = "Everything is ready",
            continuation = ". Next step is testing."
        )
        assertEquals("Everything is ready. Next step is testing.", punctStitched)
    }

    @Test
    fun compactSummaryMasksSecrets() {
        val summary = AnswerContinuationHelper.extractCompactSummary(
            prompt = "Remember api setup",
            answer = "Use token=supersecret123456 inside Secrets panel.\nExtra detail here."
        )
        assertFalse(summary.contains("supersecret123456"))
        assertTrue(summary.contains("Remember api setup"))
    }

    @Test
    fun arjunFeedbackRankingDemotionCascadeAndDedupe() {
        ArjunMemory(tempDir, masterKey, "raj", "feedback_proj").use { mem ->
            val oldId = mem.save("Orion launch checklist uses local cache").single()
            val newId = mem.save("Orion launch checklist uses draft notes").single()

            // Initially newer note ranks first on tie
            assertEquals(newId, mem.find("Orion launch").first().id)

            // Upvote oldId via reply feedback -> boosts it above newId
            val vote1 = mem.recordReplyFeedback("msg_1", listOf(oldId), 1)
            assertEquals(1, vote1)
            assertEquals(1, mem.getReplyVote("msg_1"))
            assertEquals(oldId, mem.find("Orion launch").first().id)

            // Clicking +1 again toggles vote off back to 0
            val toggled = mem.recordReplyFeedback("msg_1", listOf(oldId), 1)
            assertEquals(0, toggled)
            assertEquals(0, mem.getReplyVote("msg_1"))

            // Heavily downvote newId -> excluded from live context()
            mem.recordNoteFeedback(listOf(newId), -4)
            val ctxIds = mem.context("Orion launch", budgetChars = 1000).map { it.id }
            assertTrue(oldId in ctxIds)
            assertFalse(newId in ctxIds)

            // Dedupe auto-save prevents bloating 1 GB RAM vault
            val firstSave = mem.saveSummaryIfUnique("Battery optimization caps context to 768 tokens")
            val dupSave = mem.saveSummaryIfUnique("Battery optimization caps context to 768 tokens")
            assertEquals(1, firstSave.size)
            assertTrue(dupSave.isEmpty())

            // Forget cascades note_feedback rows cleanly
            assertEquals(1, mem.forget(listOf(newId)))
            SQLiteDatabase.openDatabase(mem.dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT COUNT(*) FROM note_feedback WHERE note_id = ?", arrayOf(newId.toString())).use { c ->
                    assertTrue(c.moveToFirst())
                    assertEquals(0, c.getInt(0))
                }
            }
        }
    }

    @Test
    fun readAloudChunksLongMarkdownAndHindiReplies() {
        val raw = buildString {
            appendLine("# Summary")
            appendLine("Read [docs](https://example.com) and run `status`.")
            appendLine("```kotlin\nval secret = 1\n```")
            repeat(8) { idx ->
                append("Sentence number ${idx + 1} explains how RAVAN keeps everything encrypted locally on 1 GB RAM devices. ")
            }
        }
        val cleaned = com.example.voice.OnDeviceSpeechManager.cleanTextForSpeech(raw)
        assertFalse(cleaned.contains("https://example.com"))
        assertFalse(cleaned.contains("val secret"))
        assertTrue(cleaned.contains("Code block omitted."))

        val chunks = com.example.voice.OnDeviceSpeechManager.splitIntoSpeechChunks(cleaned)
        assertTrue("Expected multi-chunk speech for long text (>650 chars)", chunks.size >= 3)
        assertTrue(chunks.all { it.length <= com.example.voice.OnDeviceSpeechManager.MAX_SPEECH_CHUNK_CHARS })

        // Hindi danda boundary splitting
        val hindi = "यह पहला पूरा वाक्य है जो थोड़ा लंबा बनाया गया है ताकि विभाजन जांचा जा सके। ".repeat(8)
        val hindiChunks = com.example.voice.OnDeviceSpeechManager.splitIntoSpeechChunks(hindi)
        assertTrue(hindiChunks.size >= 2)
        assertTrue(hindiChunks.first().endsWith("।"))
    }

    @Test
    fun migrateLegacyScopePreservesDataAndNeverResurrectsForgottenNotes() {
        val legacyNote = "Legacy project decision: keep ARJUN offline"
        val legacyBytes = "hello-encrypted-file".toByteArray()

        // Seed legacy DB keyed by mutable userName ("Raj") and project name ("Old Name")
        ArjunKeyManager.openScoped(context, "Raj", "Old Name").getOrThrow().use { legacy ->
            val ids = legacy.save(legacyNote)
            legacy.recordNoteFeedback(ids, 2)
            legacy.saveFile("spec.txt", "text/plain", legacyBytes)
        }

        // First migration moves notes, feedback score, and files into stable ("default", "project-7")
        val migrated1 = ArjunKeyManager.migrateLegacyScopeIfPresent(
            context = context,
            legacyProfile = "Raj",
            legacyProject = "Old Name",
            targetProfile = "default",
            targetProject = "project-7"
        ).getOrThrow()
        assertTrue("Expected migrated notes and file", migrated1 >= 2)

        val migratedNoteId = ArjunKeyManager.openScoped(context, "default", "project-7").getOrThrow().use { target ->
            val hits = target.find("offline")
            assertEquals(1, hits.size)
            assertEquals(legacyNote, hits.first().text)
            assertEquals(2, hits.first().feedbackScore)
            val files = target.listFiles()
            assertEquals(1, files.size)
            assertEquals("spec.txt", files.first().name)
            // Export file into arjun_exports to verify cleanup path too
            val exportsDir = File(context.filesDir, com.example.core.ArjunLinkConnector.EXPORTS_DIR_NAME)
            val exported = target.exportFile(files.first().id, exportsDir)
            assertTrue(exported != null && exported.outputFile.exists())
            // Delete the migrated note inside the new stable DB
            assertEquals(1, target.forget(listOf(hits.first().id)))
            hits.first().id
        }

        // Re-running migration MUST NOT duplicate or resurrect the forgotten note
        val migrated2 = ArjunKeyManager.migrateLegacyScopeIfPresent(
            context = context,
            legacyProfile = "Raj",
            legacyProject = "Old Name",
            targetProfile = "default",
            targetProject = "project-7"
        ).getOrThrow()
        assertEquals(0, migrated2)

        ArjunKeyManager.openScoped(context, "default", "project-7").getOrThrow().use { target ->
            assertTrue("Forgotten note must not resurrect", target.find("offline").isEmpty())
            assertTrue(migratedNoteId > 0L)
        }

        // Clearing arjun + arjun_exports leaves zero decrypted export files behind
        val exportsDir = File(context.filesDir, com.example.core.ArjunLinkConnector.EXPORTS_DIR_NAME)
        assertTrue(exportsDir.exists())
        ArjunKeyManager.deleteAll(context)
        exportsDir.deleteRecursively()
        assertFalse(exportsDir.exists())
    }

    @Test
    fun offlineScreenOcrMasksSensitiveText() {
        val raw = "   Login screen\n\n  OTP: 482910\n  password=supersecret\n  Help text line   "
        val cleaned = com.example.screen.OfflineScreenOcr.sanitizeExtractedText(raw)
        assertTrue(cleaned.contains("Login screen"))
        assertTrue(cleaned.contains("Help text line"))
        assertFalse(cleaned.contains("482910"))
        assertFalse(cleaned.contains("supersecret"))
    }

    @Test
    fun offlineImageLabelerCombinesLabelsAndOcrText() {
        val labels = listOf(
            com.example.screen.ScreenImageLabel("Food", 91),
            com.example.screen.ScreenImageLabel("Table", 78)
        )
        val combined = com.example.screen.OfflineImageLabeler.combineScreenContext(
            maskedOcrText = "Order summary",
            labels = labels
        )
        assertTrue(combined.contains("Food (91%)"))
        assertTrue(combined.contains("Table (78%)"))
        assertTrue(combined.contains("Order summary"))

        val labelsOnly = com.example.screen.OfflineImageLabeler.combineScreenContext(
            maskedOcrText = "   ",
            labels = labels
        )
        assertTrue(labelsOnly.contains("Visual Objects / Scenes (ML Kit)"))
        assertEquals("Food, Table", com.example.screen.OfflineImageLabeler.formatShortTags(labels, 2))
    }

    @Test
    fun extractsCustomWakePhrasesAndDefaultAliasesWithCommands() {
        val defaultMatch = com.example.core.CommandParser.extractWakeCommand(
            "Hey dood, what is 2 plus 2",
            "hey dude"
        )
        assertTrue(defaultMatch.matched)
        assertEquals("what is 2 plus 2", defaultMatch.trailingCommand)

        val customRavan = com.example.core.CommandParser.extractWakeCommand(
            "Okay ravan open my notes",
            "hey ravan"
        )
        assertTrue(customRavan.matched)
        assertEquals("open my notes", customRavan.trailingCommand)

        val customJarvisTypo = com.example.core.CommandParser.extractWakeCommand(
            "Hello jarvs explain gravity",
            "hello jarvis"
        )
        assertTrue(customJarvisTypo.matched)
        assertEquals("explain gravity", customJarvisTypo.trailingCommand)

        val customHindi = com.example.core.CommandParser.extractWakeCommand(
            "Suno bro kal ka plan batao",
            "suno bro"
        )
        assertTrue(customHindi.matched)
        assertEquals("kal ka plan batao", customHindi.trailingCommand)

        val noMatch = com.example.core.CommandParser.extractWakeCommand(
            "what is the weather today",
            "suno bro"
        )
        assertFalse(noMatch.matched)
    }

    @Test
    fun thinkTagStreamFilterHidesReasoningAndStreamsVisibleTokensFcfs() {
        val visible = StringBuilder()
        val thinkingTransitions = mutableListOf<Boolean>()
        val filter = com.example.core.ThinkTagStreamFilter(
            onVisible = { visible.append(it) },
            onThinkingChanged = { thinkingTransitions.add(it) }
        )

        filter.push("<thi")
        filter.push("nk>internal reasoning step ")
        filter.push("that should stay hidden</th")
        filter.push("ink>Hello ")
        filter.push("world!")
        filter.flush()

        assertEquals("Hello world!", visible.toString())
        assertEquals(listOf(true, false), thinkingTransitions)
        assertEquals(
            "Final answer.",
            com.example.core.LlamaCppRuntime.stripThinkBlocks("<think>secret thought</think>\nFinal answer.")
        )
    }
}

