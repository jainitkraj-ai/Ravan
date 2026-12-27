package com.example.core

import android.content.Context
import android.net.Uri
import com.example.data.ProjectEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ProjectFolderFile(
    val relativePath: String,
    val name: String,
    val folderGroup: String, // "Details", "Notes & Files", "Project Chats"
    val sizeBytes: Long,
    val lastModified: Long,
    val isTextReadable: Boolean
)

/**
 * Manages real app-private folders named after each project:
 *   filesDir/ravan_projects/<sanitized_project_name>/
 *     ├── project_details.md
 *     ├── notes/   (saved notes, plans, imported files)
 *     └── chats/   (project-scoped chat transcripts)
 *
 * Strictly zero-network and zero storage permissions required.
 * Secrets are masked via SensitiveDataMasker before text is written.
 */
object ProjectFolderManager {

    private const val ROOT_DIR = "ravan_projects"
    private const val MAX_IMPORT_BYTES = 5L * 1024L * 1024L // 5 MB safety guard

    fun folderSlug(projectName: String): String {
        val cleaned = projectName
            .trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), "_")
            .trim('_', '.')
        return cleaned.take(48).ifBlank { "Untitled_Project" }
    }

    fun displayFolderPath(projectName: String): String = "ravan_projects/${folderSlug(projectName)}/"

    private fun rootDir(context: Context): File {
        val dir = File(context.filesDir, ROOT_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun ensureProjectFolder(context: Context, projectName: String): File {
        val projDir = File(rootDir(context), folderSlug(projectName))
        if (!projDir.exists()) projDir.mkdirs()
        File(projDir, "notes").apply { if (!exists()) mkdirs() }
        File(projDir, "chats").apply { if (!exists()) mkdirs() }
        File(projDir, "gsd").apply { if (!exists()) mkdirs() }
        return projDir
    }

    fun renameProjectFolder(context: Context, oldName: String, newName: String) {
        val oldSlug = folderSlug(oldName)
        val newSlug = folderSlug(newName)
        if (oldSlug == newSlug) return
        val oldDir = File(rootDir(context), oldSlug)
        val newDir = File(rootDir(context), newSlug)
        if (oldDir.exists() && !newDir.exists()) {
            oldDir.renameTo(newDir)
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
            File(dir, "project_details.md").writeText(SensitiveDataMasker.mask(content).sanitizedText)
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
        file.writeText(masked)
        file
    }

    fun appendChatTurn(
        context: Context,
        projectName: String,
        threadId: Long,
        threadTitle: String,
        promptText: String,
        responseText: String
    ) {
        runCatching {
            val dir = ensureProjectFolder(context, projectName)
            val chatsDir = File(dir, "chats").apply { if (!exists()) mkdirs() }
            val safeTitle = folderSlug(threadTitle).take(28)
            val file = File(chatsDir, "chat_${threadId}_$safeTitle.txt")
            // Reuse existing file for this threadId if title changed later
            val target = chatsDir.listFiles()?.firstOrNull { it.name.startsWith("chat_${threadId}_") } ?: file
            val stamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
            val safePrompt = SensitiveDataMasker.mask(promptText).sanitizedText
            val safeResp = SensitiveDataMasker.mask(responseText).sanitizedText
            val block = buildString {
                append("[$stamp]\n")
                if (safePrompt.isNotBlank()) append("You: $safePrompt\n")
                if (safeResp.isNotBlank()) append("RAVAN: $safeResp\n")
                append("\n")
            }
            target.appendText(block)
        }
    }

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
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output ->
                val buf = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_IMPORT_BYTES) {
                        error("File exceeds 5 MB project folder limit.")
                    }
                    output.write(buf, 0, read)
                }
            }
        } ?: error("Unable to open selected file.")
        target
    }

    fun listFiles(context: Context, projectName: String): List<ProjectFolderFile> {
        val projDir = ensureProjectFolder(context, projectName)
        val result = mutableListOf<ProjectFolderFile>()

        fun collect(file: File, group: String) {
            if (!file.isFile) return
            val rel = file.relativeTo(projDir).path.replace('\\', '/')
            val lower = file.name.lowercase()
            val readable = lower.endsWith(".md") || lower.endsWith(".txt") || lower.endsWith(".json") ||
                lower.endsWith(".csv") || lower.endsWith(".kt") || lower.endsWith(".java") ||
                lower.endsWith(".py") || lower.endsWith(".xml") || lower.endsWith(".sql") ||
                lower.endsWith(".js") || lower.endsWith(".ts") || lower.endsWith(".log")
            result.add(
                ProjectFolderFile(
                    relativePath = rel,
                    name = file.name,
                    folderGroup = group,
                    sizeBytes = file.length(),
                    lastModified = file.lastModified(),
                    isTextReadable = readable
                )
            )
        }

        projDir.listFiles()?.forEach { collect(it, "Details") }
        File(projDir, "gsd").listFiles()?.forEach { collect(it, "GSD State") }
        File(projDir, "notes").listFiles()?.forEach { collect(it, "Notes & Files") }
        File(projDir, "chats").listFiles()?.forEach { collect(it, "Project Chats") }

        return result.sortedWith(compareBy<ProjectFolderFile> {
            when (it.folderGroup) {
                "Details" -> 0
                "GSD State" -> 1
                "Notes & Files" -> 2
                else -> 3
            }
        }.thenByDescending { it.lastModified })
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
        file.writeText(SensitiveDataMasker.mask(content).sanitizedText)
        file
    }

    fun readGsdFile(
        context: Context,
        projectName: String,
        fileName: String
    ): String {
        val dir = ensureProjectFolder(context, projectName)
        val file = File(File(dir, "gsd"), fileName)
        if (!file.isFile) return ""
        return runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
    }

    fun hasGsdState(context: Context, projectName: String): Boolean {
        val dir = File(File(rootDir(context), folderSlug(projectName)), "gsd")
        return File(dir, GsdWorkflowEngine.FILE_STATE).isFile
    }

    fun readFileText(context: Context, projectName: String, relativePath: String): String {
        val projDir = ensureProjectFolder(context, projectName).canonicalFile
        val target = File(projDir, relativePath).canonicalFile
        if (!target.path.startsWith(projDir.path) || !target.isFile) return ""
        return runCatching {
            target.inputStream().use { s ->
                val bytes = s.readBytes().take(32_000).toByteArray()
                String(bytes, Charsets.UTF_8)
            }
        }.getOrDefault("")
    }

    fun deleteFile(context: Context, projectName: String, relativePath: String): Boolean {
        val projDir = ensureProjectFolder(context, projectName).canonicalFile
        val target = File(projDir, relativePath).canonicalFile
        if (!target.path.startsWith(projDir.path) || !target.isFile) return false
        return target.delete()
    }

    fun deleteProjectFolder(context: Context, projectName: String) {
        runCatching {
            val dir = File(rootDir(context), folderSlug(projectName))
            if (dir.exists()) dir.deleteRecursively()
        }
    }
}
