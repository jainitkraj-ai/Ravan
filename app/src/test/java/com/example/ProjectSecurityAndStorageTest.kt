package com.example

import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.EncryptedVaultHelper
import com.example.core.GsdWorkflowEngine
import com.example.core.ProjectFolderManager
import com.example.core.RavanBackgroundService
import com.example.overlay.OverlayStateHolder
import com.example.overlay.RavanOverlayService
import com.example.screen.RavanScreenShareService
import com.example.screen.ScreenShareStateHolder
import com.example.data.ProjectEntity
import com.example.data.RavanDatabase
import com.example.data.RavanPreferences
import com.example.data.RavanRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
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
            val detailsText = entries.entries.first { it.key.endsWith("/project_details.md") }.value
            val stateText = entries.entries.first { it.key.endsWith("/gsd/${GsdWorkflowEngine.FILE_STATE}") }.value
            val planText = entries.entries.first { it.key.endsWith("/gsd/${GsdWorkflowEngine.FILE_PLAN}") }.value
            val noteText = entries.entries.first { it.key.contains("/notes/") }.value
            val chatText = entries.entries.first { it.key.contains("/chats/") }.value
            val linkedText = entries.entries.first { it.key.endsWith("/linked_files.txt") }.value

            // Verify project_details.md is encrypted on disk and decrypted in ZIP
            val diskDetails = File(ProjectFolderManager.ensureProjectFolder(context, project.name), "project_details.md")
                .readText(Charsets.UTF_8)
            assertTrue(diskDetails.startsWith("ENC1:"))
            assertFalse(detailsText.startsWith("ENC1:"))
            assertTrue(detailsText.contains(project.name))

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

    @Test
    fun `oversized notes and chat copies are rejected before exceeding 2 MB encrypted limit`() {
        val project = sampleProject()
        val oversized = "A".repeat(1_700_000) // > 2 MB after Base64 + ENC1 overhead

        val noteRes = ProjectFolderManager.saveNoteFile(context, project.name, "TooBig", oversized)
        assertTrue(noteRes.isFailure)

        assertTrue(
            ProjectFolderManager.appendChatTurn(context, project.name, 99L, "SizeChat", "Small", "Reply").isSuccess
        )
        val chatFile = ProjectFolderManager.listFiles(context, project.name)
            .first { it.folderGroup == "Project Chats" }
        val diskChat = File(ProjectFolderManager.ensureProjectFolder(context, project.name), chatFile.relativePath)
        val originalCipher = diskChat.readText(Charsets.UTF_8)

        val oversizedAppend = ProjectFolderManager.appendChatTurn(
            context, project.name, 99L, "SizeChat", oversized, "Too large"
        )
        assertTrue(oversizedAppend.isFailure)
        assertEquals(originalCipher, diskChat.readText(Charsets.UTF_8))
    }

    @Test
    fun `similar project names map to distinct folders`() {
        val slugSpace = ProjectFolderManager.folderSlug("My App")
        val slugSlash = ProjectFolderManager.folderSlug("My/App")
        val slugUnderscore = ProjectFolderManager.folderSlug("My_App")

        assertNotEquals(slugSpace, slugSlash)
        assertNotEquals(slugSpace, slugUnderscore)
        assertNotEquals(slugSlash, slugUnderscore)

        try {
            ProjectFolderManager.saveNoteFile(context, "My App", "Note", "Space folder").getOrThrow()
            ProjectFolderManager.saveNoteFile(context, "My/App", "Note", "Slash folder").getOrThrow()

            assertEquals("Space folder", ProjectFolderManager.readFileText(context, "My App", "notes/Note.md"))
            assertEquals("Slash folder", ProjectFolderManager.readFileText(context, "My/App", "notes/Note.md"))
        } finally {
            ProjectFolderManager.deleteProjectFolder(context, "My App")
            ProjectFolderManager.deleteProjectFolder(context, "My/App")
        }
    }

    @Test
    fun `encrypted backup fails closed when a note or custom answer cannot be decrypted`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, RavanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = RavanRepository(db.ravanDao(), RavanPreferences(context))
            assertTrue(repo.saveMemoryNote("Note A", "Readable secret", "fact") > 0L)
            assertTrue(repo.saveCustomAnswer("where keys", "In my drawer") > 0L)

            // Succeeds cleanly when everything decrypts
            val okBackup = repo.exportEncryptedBackup("strong-pass-123")
            assertTrue(okBackup.isSuccess)

            // Fails closed when key cannot decrypt saved note
            EncryptedVaultHelper.setKeyForUnitTests(secondaryKey)
            val failedBackup = repo.exportEncryptedBackup("strong-pass-123")
            assertTrue(failedBackup.isFailure)
        } finally {
            db.close()
        }
    }

    @Test
    fun `background service returns START_NOT_STICKY and stops on null restart intent`() {
        val controller = Robolectric.buildService(RavanBackgroundService::class.java).create()
        val service = controller.get()

        val startIntent = Intent(context, RavanBackgroundService::class.java).apply {
            action = "com.example.ravan.BG_START_OR_UPDATE"
            putExtra("extra_title", "Test Task")
            putExtra("extra_detail", "Running test")
            putExtra("extra_keep_awake", false)
        }
        val startResult = service.onStartCommand(startIntent, 0, 1)
        assertEquals(Service.START_NOT_STICKY, startResult)
        assertTrue(RavanBackgroundService.workState.value.isRunning)

        val nullResult = service.onStartCommand(null, 0, 2)
        assertEquals(Service.START_NOT_STICKY, nullResult)
        assertFalse(RavanBackgroundService.workState.value.isRunning)

        service.onStartCommand(startIntent, 0, 3)
        assertTrue(RavanBackgroundService.workState.value.isRunning)
        service.onTimeout(3, 1)
        assertFalse(RavanBackgroundService.workState.value.isRunning)
    }

    @Test
    fun `legacy unhashed project folder is migrated and its files still open`() {
        val projectName = "Legacy App"
        val legacyDir = File(File(context.filesDir, "ravan_projects"), "Legacy_App")
        val legacyNotes = File(legacyDir, "notes").apply { mkdirs() }
        val legacyChats = File(legacyDir, "chats").apply { mkdirs() }
        val legacyGsd = File(legacyDir, "gsd").apply { mkdirs() }
        val hashedDir = File(File(context.filesDir, "ravan_projects"), ProjectFolderManager.folderSlug(projectName))

        try {
            // Ensure clean starting state
            if (hashedDir.exists()) hashedDir.deleteRecursively()
            val seedNote = "Old saved note from before folder rename"
            File(legacyNotes, "plan.md").writeText(EncryptedVaultHelper.encrypt(seedNote), Charsets.UTF_8)
            File(legacyChats, "chat_1_Old.txt").writeText(EncryptedVaultHelper.encrypt("Old chat turn"), Charsets.UTF_8)
            File(legacyGsd, GsdWorkflowEngine.FILE_STATE).writeText(
                EncryptedVaultHelper.encrypt("# GSD State: $projectName\nphase: PLAN\n"),
                Charsets.UTF_8
            )
            File(legacyDir, "linked_files.json").writeText(
                EncryptedVaultHelper.encrypt("""[{"id":"l1","name":"spec.pdf","uri":"content://docs/spec.pdf","mimeType":"application/pdf","sizeBytes":100,"addedAt":1,"isPersistent":true}]"""),
                Charsets.UTF_8
            )

            assertTrue(legacyDir.isDirectory)
            assertFalse(hashedDir.exists())

            // First access via hasGsdState migrates legacy folder transparently
            assertTrue(ProjectFolderManager.hasGsdState(context, projectName))
            assertFalse(legacyDir.exists())
            assertTrue(hashedDir.isDirectory)

            // All saved notes, chats, GSD state, and links remain readable
            assertEquals(seedNote, ProjectFolderManager.readFileText(context, projectName, "notes/plan.md"))
            assertEquals("Old chat turn", ProjectFolderManager.readFileText(context, projectName, "chats/chat_1_Old.txt"))
            assertTrue(
                ProjectFolderManager.readGsdFileResult(context, projectName, GsdWorkflowEngine.FILE_STATE)
                    .getOrThrow()!!
                    .contains("phase: PLAN")
            )
            val listing = ProjectFolderManager.listFilesWithStatus(context, projectName)
            assertNull(listing.linkedFilesError)
            assertTrue(listing.files.any { it.isLinked && it.name == "spec.pdf" })
        } finally {
            if (legacyDir.exists()) legacyDir.deleteRecursively()
            if (hashedDir.exists()) hashedDir.deleteRecursively()
        }
    }

    @Test
    fun `theft phrase is encrypted at rest and decrypted on read`() = runBlocking {
        val prefs = RavanPreferences(context)
        prefs.setTheftMode(true, "red falcon 42")

        val state = prefs.settingsFlow.first()
        assertTrue(state.theftModeEnabled)
        assertEquals("red falcon 42", state.theftPhrase)

        // Verify DataStore file does NOT contain the plaintext phrase
        val dsDir = File(context.filesDir, "datastore")
        val dsFile = dsDir.listFiles()?.firstOrNull { it.name.contains("ravan_settings") }
        assertNotNull(dsFile)
        val rawBytes = dsFile!!.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse(rawBytes.contains("red falcon 42"))
        assertTrue(rawBytes.contains("ENC1:"))

        // Changing key returns empty safely instead of crashing
        EncryptedVaultHelper.setKeyForUnitTests(secondaryKey)
        assertEquals("", prefs.settingsFlow.first().theftPhrase)
        EncryptedVaultHelper.setKeyForUnitTests(primaryKey)
    }

    @Test
    fun `backup rejects blank passphrase and deleteAllProjectFolders wipes disk folders`() {
        val bundle = EncryptedVaultHelper.encryptBackup("""{"ok":true}""", "secret-pass-123")
        assertTrue(EncryptedVaultHelper.decryptBackup(bundle, "   ").isFailure)

        val proj = sampleProject("WipeMe")
        ProjectFolderManager.saveNoteFile(context, proj.name, "note", "private").getOrThrow()
        val folder = ProjectFolderManager.ensureProjectFolder(context, proj.name)
        assertTrue(folder.isDirectory)

        ProjectFolderManager.deleteAllProjectFolders(context)
        assertFalse(folder.exists())
    }

    @Test
    fun `overlay and screen share services return START_NOT_STICKY and handle null intent and timeout`() {
        val overlayController = Robolectric.buildService(RavanOverlayService::class.java).create()
        val overlayService = overlayController.get()
        assertEquals(Service.START_NOT_STICKY, overlayService.onStartCommand(null, 0, 1))
        assertFalse(OverlayStateHolder.isRunning.value)
        assertEquals(
            Service.START_NOT_STICKY,
            overlayService.onStartCommand(
                Intent(context, RavanOverlayService::class.java).setAction(RavanOverlayService.ACTION_EXPAND),
                0,
                2
            )
        )
        overlayService.onTimeout(2, 1)
        assertFalse(OverlayStateHolder.isRunning.value)

        val shareController = Robolectric.buildService(RavanScreenShareService::class.java).create()
        val shareService = shareController.get()
        assertEquals(Service.START_NOT_STICKY, shareService.onStartCommand(null, 0, 1))
        assertFalse(ScreenShareStateHolder.state.value.isSharing)
        shareService.onTimeout(1, 1)
        assertFalse(ScreenShareStateHolder.state.value.isSharing)
    }
}
