package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.core.EncryptedVaultHelper
import com.example.core.GsdWorkflowEngine
import com.example.core.ProjectFolderManager
import com.example.data.ProjectEntity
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
import java.util.zip.ZipInputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36]) // Pinned to 36 per Robolectric compatibility
class ProjectSecurityAndStorageTest {

    private lateinit var context: Context
    private lateinit var primaryKey: SecretKey
    private lateinit var secondaryKey: SecretKey

    private fun generateAesKey(): SecretKey =
        KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private fun sampleProject(name: String = "TestVaultProject") = ProjectEntity(
        id = 1L,
        name = name,
        goal = "Verify encrypted storage and safe exports",
        decisions = "Use AES-256-GCM",
        builtSoFar = "Core vault",
        status = "Active",
        nextSteps = "Run tests"
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        primaryKey = generateAesKey()
        secondaryKey = generateAesKey()
        EncryptedVaultHelper.setKeyForUnitTests(primaryKey)
        ProjectFolderManager.deleteProjectFolder(context, sampleProject().name)
    }

    @After
    fun tearDown() {
        ProjectFolderManager.deleteProjectFolder(context, sampleProject().name)
        EncryptedVaultHelper.setKeyForUnitTests(null)
    }

    @Test
    fun `encrypt and decryptStrict round trip and reject corrupted payloads`() {
        val secret = "RAVAN offline vault payload — सुरक्षित डेटा"
        val encrypted = EncryptedVaultHelper.encrypt(secret)
        assertTrue(encrypted.startsWith("ENC1:"))
        assertFalse(encrypted.contains(secret))

        assertEquals(secret, EncryptedVaultHelper.decryptStrict(encrypted).getOrThrow())

        // Truncated payload must fail strictly
        assertTrue(EncryptedVaultHelper.decryptStrict("ENC1:AAAA").isFailure)

        // Malformed Base64 must fail strictly
        assertTrue(EncryptedVaultHelper.decryptStrict("ENC1:!!!not_base64!!!").isFailure)

        // Tampered ciphertext must fail authentication tag verification
        val tampered = encrypted.dropLast(2) + if (encrypted.endsWith("AA")) "BB" else "AA"
        assertTrue(EncryptedVaultHelper.decryptStrict(tampered).isFailure)

        // Wrong key must fail strictly while decrypt() returns placeholder
        EncryptedVaultHelper.setKeyForUnitTests(secondaryKey)
        assertTrue(EncryptedVaultHelper.decryptStrict(encrypted).isFailure)
        assertEquals(
            EncryptedVaultHelper.UNAVAILABLE_PLACEHOLDER,
            EncryptedVaultHelper.decrypt(encrypted)
        )
    }

    @Test
    fun `backup encryption round trip and rejects wrong passphrase`() {
        val json = """{"project":"RAVAN","items":[1,2,3]}"""
        val bundle = EncryptedVaultHelper.encryptBackup(json, "correct-horse-battery-staple")
        assertTrue(bundle.startsWith("RAVAN_BACKUP_V1:"))

        assertEquals(
            json,
            EncryptedVaultHelper.decryptBackup(bundle, "correct-horse-battery-staple").getOrThrow()
        )
        assertTrue(EncryptedVaultHelper.decryptBackup(bundle, "wrong-pass").isFailure)
    }

    @Test
    fun `gsd save and reopen round trip encrypts files and rejects unreadable state`() {
        val project = sampleProject()
        val seed = GsdWorkflowEngine.createSeedState(
            projectId = project.id,
            projectName = project.name,
            goal = "Build encrypted offline planner",
            existingDecisions = "Keystore backed AES-GCM",
            existingNextSteps = "Ship v1"
        )

        val stateSave = ProjectFolderManager.writeGsdFile(
            context, project.name, GsdWorkflowEngine.FILE_STATE, GsdWorkflowEngine.serializeStateMd(seed)
        )
        val roadmapSave = ProjectFolderManager.writeGsdFile(
            context, project.name, GsdWorkflowEngine.FILE_ROADMAP, GsdWorkflowEngine.serializeRoadmapMd(seed)
        )
        val planSave = ProjectFolderManager.writeGsdFile(
            context, project.name, GsdWorkflowEngine.FILE_PLAN, GsdWorkflowEngine.serializePlanMd(seed)
        )
        val decisionsSave = ProjectFolderManager.writeGsdFile(
            context, project.name, GsdWorkflowEngine.FILE_DECISIONS, GsdWorkflowEngine.serializeDecisionsMd(seed)
        )
        val verifySave = ProjectFolderManager.writeGsdFile(
            context, project.name, GsdWorkflowEngine.FILE_VERIFY, GsdWorkflowEngine.serializeVerifyMd(seed)
        )
        assertTrue(stateSave.isSuccess && roadmapSave.isSuccess && planSave.isSuccess && decisionsSave.isSuccess && verifySave.isSuccess)

        // Verify disk file is encrypted (never plaintext)
        val diskState = stateSave.getOrThrow().readText(Charsets.UTF_8)
        assertTrue(diskState.startsWith("ENC1:"))
        assertFalse(diskState.contains("Build encrypted offline planner"))

        // Clean reopen round-trip
        val stateMd = ProjectFolderManager.readGsdFileResult(context, project.name, GsdWorkflowEngine.FILE_STATE).getOrThrow()
        val roadmapMd = ProjectFolderManager.readGsdFileResult(context, project.name, GsdWorkflowEngine.FILE_ROADMAP).getOrThrow()
        val planMd = ProjectFolderManager.readGsdFileResult(context, project.name, GsdWorkflowEngine.FILE_PLAN).getOrThrow()
        val decisionsMd = ProjectFolderManager.readGsdFileResult(context, project.name, GsdWorkflowEngine.FILE_DECISIONS).getOrThrow()
        val verifyMd = ProjectFolderManager.readGsdFileResult(context, project.name, GsdWorkflowEngine.FILE_VERIFY).getOrThrow()
        assertNotNull(stateMd)

        val reopened = GsdWorkflowEngine.parseFromFiles(
            projectId = project.id,
            projectName = project.name,
            stateMd = stateMd!!,
            roadmapMd = roadmapMd.orEmpty(),
            planMd = planMd.orEmpty(),
            decisionsMd = decisionsMd.orEmpty(),
            verifyMd = verifyMd.orEmpty()
        )
        assertEquals(seed.objective, reopened.objective)
        assertEquals(seed.projectName, reopened.projectName)

        // Missing file returns Result.success(null)
        assertNull(ProjectFolderManager.readGsdFileResult(context, project.name, "DOES_NOT_EXIST.md").getOrThrow())

        // Unreadable key returns Result.failure instead of empty/placeholder
        EncryptedVaultHelper.setKeyForUnitTests(secondaryKey)
        assertTrue(ProjectFolderManager.readGsdFileResult(context, project.name, GsdWorkflowEngine.FILE_STATE).isFailure)

        // Legacy placeholder file is also treated as unreadable error
        EncryptedVaultHelper.setKeyForUnitTests(primaryKey)
        val encryptedPlaceholder = EncryptedVaultHelper.encrypt(EncryptedVaultHelper.UNAVAILABLE_PLACEHOLDER)
        stateSave.getOrThrow().writeText(encryptedPlaceholder, Charsets.UTF_8)
        assertTrue(ProjectFolderManager.readGsdFileResult(context, project.name, GsdWorkflowEngine.FILE_STATE).isFailure)
    }

    @Test
    fun `project notes and chat copies are encrypted on disk and fail closed if unreadable`() {
        val project = sampleProject()
        val noteFile = ProjectFolderManager.saveNoteFile(
            context = context,
            projectName = project.name,
            titleOrFileName = "Architecture Note",
            content = "My private architecture design notes"
        ).getOrThrow()

        val rawNoteOnDisk = noteFile.readText(Charsets.UTF_8)
        assertTrue(rawNoteOnDisk.startsWith("ENC1:"))
        assertFalse(rawNoteOnDisk.contains("private architecture"))

        val relNotePath = "notes/${noteFile.name}"
        assertEquals(
            "My private architecture design notes",
            ProjectFolderManager.readFileText(context, project.name, relNotePath)
        )

        // Chat copies encrypt and preserve multiple turns
        val turn1 = ProjectFolderManager.appendChatTurn(
            context, project.name, 42L, "Vault Chat", "Hello RAVAN", "Hi there"
        )
        val turn2 = ProjectFolderManager.appendChatTurn(
            context, project.name, 42L, "Vault Chat", "Second question", "Second reply"
        )
        assertTrue(turn1.isSuccess && turn2.isSuccess)

        val chatFile = ProjectFolderManager.listFiles(context, project.name)
            .first { it.folderGroup == "Project Chats" }
        val diskChat = File(ProjectFolderManager.ensureProjectFolder(context, project.name), chatFile.relativePath)
            .readText(Charsets.UTF_8)
        assertTrue(diskChat.startsWith("ENC1:"))
        assertFalse(diskChat.contains("Hello RAVAN"))

        val decryptedChat = ProjectFolderManager.readFileText(context, project.name, chatFile.relativePath)
        assertTrue(decryptedChat.contains("Hello RAVAN"))
        assertTrue(decryptedChat.contains("Second question"))
        assertTrue(decryptedChat.contains("Second reply"))

        // Corrupted chat copy must fail closed without overwriting existing content
        val diskChatFile = File(ProjectFolderManager.ensureProjectFolder(context, project.name), chatFile.relativePath)
        val originalCipher = diskChatFile.readText(Charsets.UTF_8)
        EncryptedVaultHelper.setKeyForUnitTests(secondaryKey)
        val failAppend = ProjectFolderManager.appendChatTurn(
            context, project.name, 42L, "Vault Chat", "Should fail", "Must not overwrite"
        )
        assertTrue(failAppend.isFailure)
        assertEquals(originalCipher, diskChatFile.readText(Charsets.UTF_8))
    }

    @Test
    fun `unreadable link list is surfaced and never overwritten by link or unlink`() {
        val project = sampleProject()
        val firstUri = Uri.parse("content://com.example.docs/file1.pdf")
        val secondUri = Uri.parse("content://com.example.docs/file2.txt")

        assertTrue(
            ProjectFolderManager.linkFile(
                context, project.name, firstUri, "file1.pdf", "application/pdf", 1024L, true
            ).isSuccess
        )

        val manifest = File(ProjectFolderManager.ensureProjectFolder(context, project.name), "linked_files.json")
        val savedCipher = manifest.readText(Charsets.UTF_8)
        assertTrue(savedCipher.startsWith("ENC1:"))

        // Switch key so manifest cannot be decrypted
        EncryptedVaultHelper.setKeyForUnitTests(secondaryKey)

        // listFilesWithStatus must surface the error instead of hiding it silently
        val listing = ProjectFolderManager.listFilesWithStatus(context, project.name)
        assertNotNull(listing.linkedFilesError)
        assertTrue(listing.files.none { it.isLinked })

        // linkFile must fail closed and leave original manifest intact
        val linkAttempt = ProjectFolderManager.linkFile(
            context, project.name, secondUri, "file2.txt", "text/plain", 512L, true
        )
        assertTrue(linkAttempt.isFailure)
        assertEquals(savedCipher, manifest.readText(Charsets.UTF_8))

        // deleteFile (unlink) must also fail closed and leave original manifest intact
        val unlinkAttempt = ProjectFolderManager.deleteFile(context, project.name, "linked://any-id")
        assertTrue(unlinkAttempt.isFailure)
        assertEquals(savedCipher, manifest.readText(Charsets.UTF_8))
    }

    @Test
    fun `zip export decrypts gsd notes and chats and fails closed on unreadable data`() {
        val project = sampleProject()
        val seed = GsdWorkflowEngine.createSeedState(
            projectId = project.id,
            projectName = project.name,
            goal = "Export encrypted workspace cleanly",
            existingDecisions = "Local only",
            existingNextSteps = "Verify ZIP"
        )
        ProjectFolderManager.writeGsdFile(
            context, project.name, GsdWorkflowEngine.FILE_STATE, GsdWorkflowEngine.serializeStateMd(seed)
        ).getOrThrow()
        ProjectFolderManager.writeGsdFile(
            context, project.name, GsdWorkflowEngine.FILE_PLAN, GsdWorkflowEngine.serializePlanMd(seed)
        ).getOrThrow()
        ProjectFolderManager.saveNoteFile(
            context, project.name, "ExportNote", "Secret note text for export"
        ).getOrThrow()
        ProjectFolderManager.appendChatTurn(
            context, project.name, 7L, "ExportChat", "Export prompt", "Export response"
        ).getOrThrow()
        ProjectFolderManager.linkFile(
            context, project.name, Uri.parse("content://com.example.docs/design.pdf"), "design.pdf", "application/pdf", 4096L, true
        ).getOrThrow()

        val zipFile = File.createTempFile("ravan_export_test_", ".zip", context.cacheDir)
        try {
            val exportRes = ProjectFolderManager.exportProjectToZip(context, project, Uri.fromFile(zipFile))
            assertTrue(exportRes.isSuccess)
            assertTrue(exportRes.getOrThrow() >= 5)

            val entries = mutableMapOf<String, String>()
            ZipInputStream(zipFile.inputStream()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entries[entry.name] = String(zis.readBytes(), Charsets.UTF_8)
                    zis.closeEntry()
                }
            }

            assertTrue(entries.keys.none { it.endsWith(".tmp") })
            val stateText = entries.entries.first { it.key.endsWith("/gsd/${GsdWorkflowEngine.FILE_STATE}") }.value
            val planText = entries.entries.first { it.key.endsWith("/gsd/${GsdWorkflowEngine.FILE_PLAN}") }.value
            val noteText = entries.entries.first { it.key.contains("/notes/") }.value
            val chatText = entries.entries.first { it.key.contains("/chats/") }.value
            val linkedText = entries.entries.first { it.key.endsWith("/linked_files.txt") }.value

            assertFalse(stateText.startsWith("ENC1:"))
            assertTrue(stateText.contains("# GSD State: ${project.name}"))
            assertFalse(planText.startsWith("ENC1:"))
            assertTrue(planText.contains("Export encrypted workspace cleanly"))
            assertFalse(noteText.startsWith("ENC1:"))
            assertEquals("Secret note text for export", noteText)
            assertFalse(chatText.startsWith("ENC1:"))
            assertTrue(chatText.contains("Export prompt"))
            assertTrue(linkedText.contains("design.pdf"))

            // When key changes, ZIP export must fail closed instead of exporting placeholder or ciphertext
            EncryptedVaultHelper.setKeyForUnitTests(secondaryKey)
            val failZip = ProjectFolderManager.exportProjectToZip(context, project, Uri.fromFile(zipFile))
            assertTrue(failZip.isFailure)
        } finally {
            zipFile.delete()
        }
    }
}
