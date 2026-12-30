package com.example.data

import com.example.ai.MemoryMatch
import com.example.core.EncryptedVaultHelper
import com.example.core.SensitiveDataMasker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

data class DecryptedChatMessage(
    val id: Long,
    val threadId: Long,
    val promptText: String,
    val promptDeleted: Boolean,
    val responseText: String,
    val responseDeleted: Boolean,
    val attachmentName: String?,
    val attachmentUri: String?,
    val attachmentDeleted: Boolean,
    val sourceRef: String?,
    val maskedItemsCount: Int,
    val isSampleAi: Boolean,
    val createdAt: Long
)

data class SearchHit(
    val id: String,
    val type: String, // "Memory", "Chat", "Project", "Custom Answer", "Task", "Workflow"
    val title: String,
    val snippet: String,
    val score: Int = 0,
    val targetThreadId: Long? = null
)

class RavanRepository(
    private val dao: RavanDao,
    val preferences: RavanPreferences
) {
    /** Invoked whenever vault encryption fails so UI surfaces a clear "not saved" message. */
    var onEncryptionFailure: ((String) -> Unit)? = null

    val threads: Flow<List<ChatThreadEntity>> = dao.observeThreads()
    val memoryNotes: Flow<List<MemoryNoteEntity>> = dao.observeMemoryNotes()
    val customAnswers: Flow<List<CustomAnswerEntity>> = dao.observeCustomAnswers()
    val projects: Flow<List<ProjectEntity>> = dao.observeProjects()
    val pendingProposals: Flow<List<ProjectProposalEntity>> = dao.observePendingProposals()
    val tasks: Flow<List<TaskResponsibilityEntity>> = dao.observeTasks()
    val workflows: Flow<List<SavedWorkflowEntity>> = dao.observeWorkflows()
    val activityLogs: Flow<List<ActivityLogEntity>> = dao.observeActivityLogs()

    fun observeMessages(threadId: Long): Flow<List<DecryptedChatMessage>> =
        dao.observeMessages(threadId).map { list -> list.map(::decryptMessage) }

    suspend fun getMessagesForThreadOnce(threadId: Long): List<DecryptedChatMessage> =
        dao.getAllMessagesOnce()
            .filter { it.threadId == threadId }
            .sortedBy { it.createdAt }
            .map(::decryptMessage)

    suspend fun buildThreadTranscript(threadId: Long): String {
        val msgs = getMessagesForThreadOnce(threadId)
        return buildString {
            msgs.forEach { m ->
                if (!m.promptDeleted && m.promptText.isNotBlank()) {
                    append("You: ${m.promptText}\n")
                }
                if (!m.responseDeleted && m.responseText.isNotBlank()) {
                    append("RAVAN: ${m.responseText}\n")
                }
            }
        }.trim()
    }

    val allMessages: Flow<List<DecryptedChatMessage>> =
        dao.observeAllMessages().map { list -> list.map(::decryptMessage) }

    private fun decryptMessage(entity: ChatMessageEntity) = DecryptedChatMessage(
        id = entity.id,
        threadId = entity.threadId,
        promptText = if (entity.promptDeleted) "" else EncryptedVaultHelper.decrypt(entity.promptText),
        promptDeleted = entity.promptDeleted,
        responseText = if (entity.responseDeleted) "" else EncryptedVaultHelper.decrypt(entity.responseText),
        responseDeleted = entity.responseDeleted,
        attachmentName = if (entity.attachmentDeleted) null else entity.attachmentName,
        attachmentUri = if (entity.attachmentDeleted) null else entity.attachmentUri,
        attachmentDeleted = entity.attachmentDeleted,
        sourceRef = entity.sourceRef,
        maskedItemsCount = entity.maskedItemsCount,
        isSampleAi = entity.isSampleAi,
        createdAt = entity.createdAt
    )

    suspend fun createThread(title: String, projectId: Long? = null): Long {
        val masked = SensitiveDataMasker.mask(title).sanitizedText.take(60).ifBlank { "New Conversation" }
        val id = dao.insertThread(ChatThreadEntity(title = masked, projectId = projectId))
        logActivity("saved", "Created conversation: $masked")
        return id
    }

    suspend fun saveChatTurn(
        threadId: Long,
        promptRaw: String,
        responseRaw: String,
        attachmentName: String? = null,
        attachmentUri: String? = null,
        sourceRef: String? = null,
        isSampleAi: Boolean = false,
        updateTitleIfFirst: Boolean = false
    ): Long {
        val promptMasked = SensitiveDataMasker.mask(promptRaw)
        val responseMasked = SensitiveDataMasker.mask(responseRaw)
        val totalMasked = promptMasked.maskedCount + responseMasked.maskedCount

        val encryptedPrompt: String
        val encryptedResponse: String
        try {
            encryptedPrompt = EncryptedVaultHelper.encrypt(promptMasked.sanitizedText)
            encryptedResponse = EncryptedVaultHelper.encrypt(responseMasked.sanitizedText)
        } catch (_: IllegalStateException) {
            logActivity("security", "Chat turn not saved: vault encryption failed.")
            onEncryptionFailure?.invoke("Chat turn not saved: encryption failed.")
            return -1L
        }

        val entity = ChatMessageEntity(
            threadId = threadId,
            promptText = encryptedPrompt,
            responseText = encryptedResponse,
            attachmentName = attachmentName,
            attachmentUri = attachmentUri,
            sourceRef = sourceRef,
            maskedItemsCount = totalMasked,
            isSampleAi = isSampleAi
        )
        val msgId = dao.insertMessage(entity)
        if (updateTitleIfFirst) {
            dao.touchThread(threadId, promptMasked.sanitizedText.take(42).ifBlank { "Conversation" })
        } else {
            dao.touchThreadTime(threadId)
        }
        if (totalMasked > 0) {
            logActivity("security", "Masked $totalMasked sensitive item(s) before local encryption.")
        }
        return msgId
    }

    suspend fun updateMessageContinuation(
        messageId: Long,
        stitchedResponseRaw: String,
        sourceRef: String?
    ): Boolean {
        val masked = SensitiveDataMasker.mask(stitchedResponseRaw)
        val encryptedResponse = try {
            EncryptedVaultHelper.encrypt(masked.sanitizedText)
        } catch (_: IllegalStateException) {
            logActivity("security", "Continuation not saved: vault encryption failed.")
            onEncryptionFailure?.invoke("Continuation not saved: encryption failed.")
            return false
        }
        dao.updateMessageResponse(messageId, encryptedResponse, sourceRef)
        return true
    }

    suspend fun deletePromptOnly(messageId: Long) {
        dao.deletePromptOnly(messageId)
        logActivity("did", "Deleted prompt only from encrypted chat (response preserved).")
    }

    suspend fun deleteResponseOnly(messageId: Long) {
        dao.deleteResponseOnly(messageId)
        logActivity("did", "Deleted response only from encrypted chat (prompt preserved).")
    }

    suspend fun deleteAttachmentOnly(messageId: Long) {
        dao.deleteAttachmentOnly(messageId)
        logActivity("did", "Removed RAVAN's attached file copy (original file untouched).")
    }

    suspend fun deleteMessageBoth(messageId: Long) {
        dao.deleteMessageBoth(messageId)
        logActivity("did", "Deleted chat turn from vault and search index.")
    }

    suspend fun deleteThread(threadId: Long) {
        dao.deleteMessagesForThread(threadId)
        dao.deleteThread(threadId)
        preferences.unpinThread(threadId)
        logActivity("did", "Deleted conversation thread.")
    }

    suspend fun renameThread(threadId: Long, newTitle: String) {
        val clean = SensitiveDataMasker.mask(newTitle).sanitizedText.trim().take(60).ifBlank { "Conversation" }
        dao.touchThread(threadId, clean)
        logActivity("saved", "Renamed chat to: $clean")
    }

    suspend fun buildExportDocumentText(threadId: Long, threadTitle: String): String {
        val msgs = getMessagesForThreadOnce(threadId)
        val sdf = java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault())
        return buildString {
            append("RAVAN Encrypted Vault — Exported Chat\n")
            append("Title: $threadTitle\n")
            append("Exported: ${sdf.format(java.util.Date())}\n")
            append("Messages: ${msgs.size}\n")
            append("----------------------------------------\n\n")
            if (msgs.isEmpty()) {
                append("(No messages in this chat yet.)\n")
            } else {
                msgs.forEach { m ->
                    append("[${sdf.format(java.util.Date(m.createdAt))}]\n")
                    if (!m.promptDeleted && m.promptText.isNotBlank()) {
                        append("You: ${m.promptText}\n")
                    }
                    if (!m.attachmentDeleted && !m.attachmentName.isNullOrBlank()) {
                        append("Attachment: ${m.attachmentName}\n")
                    }
                    if (!m.responseDeleted && m.responseText.isNotBlank()) {
                        append("RAVAN: ${m.responseText}\n")
                    }
                    append("\n")
                }
            }
        }
    }

    // Memory Notes (masked & encrypted before saving)
    suspend fun saveMemoryNote(
        title: String,
        content: String,
        category: String = "fact",
        sourceChatId: Long? = null
    ): Long {
        val cleanTitle = SensitiveDataMasker.mask(title).sanitizedText.take(80).ifBlank { "Saved Note" }
        val cleanBody = SensitiveDataMasker.mask(content).sanitizedText
        val encryptedBody = try {
            EncryptedVaultHelper.encrypt(cleanBody)
        } catch (_: IllegalStateException) {
            logActivity("security", "Note '$cleanTitle' not saved: vault encryption failed.")
            onEncryptionFailure?.invoke("Note not saved: encryption failed.")
            return -1L
        }
        val id = dao.insertMemoryNote(
            MemoryNoteEntity(
                title = cleanTitle,
                content = encryptedBody,
                category = category,
                sourceChatId = sourceChatId
            )
        )
        logActivity("saved", "Saved memory note ($category): $cleanTitle")
        return id
    }

    suspend fun updateMemoryNote(note: MemoryNoteEntity, newTitle: String, newContent: String): Boolean {
        val cleanBody = SensitiveDataMasker.mask(newContent).sanitizedText
        val encryptedBody = try {
            EncryptedVaultHelper.encrypt(cleanBody)
        } catch (_: IllegalStateException) {
            logActivity("security", "Note update not saved: vault encryption failed.")
            onEncryptionFailure?.invoke("Note update not saved: encryption failed.")
            return false
        }
        val cleanTitle = SensitiveDataMasker.mask(newTitle).sanitizedText.ifBlank { note.title }
        dao.updateMemoryNote(
            note.copy(
                title = cleanTitle,
                content = encryptedBody,
                updatedAt = System.currentTimeMillis()
            )
        )
        logActivity("saved", "Updated memory note: $cleanTitle")
        return true
    }

    suspend fun deleteMemoryNote(id: Long) {
        dao.deleteMemoryNote(id)
        logActivity("did", "Removed memory note from encrypted vault.")
    }

    fun decryptNoteContent(note: MemoryNoteEntity): String = EncryptedVaultHelper.decrypt(note.content)

    suspend fun getPlanNotesForThread(threadId: Long): List<MemoryMatch> {
        return dao.getAllMemoryNotesOnce()
            .filter { it.category == "plan" && it.sourceChatId == threadId }
            .map { MemoryMatch(it.title, decryptNoteContent(it), it.category) }
    }

    suspend fun getBranchSummaryNotesForThread(threadId: Long): List<MemoryMatch> {
        return dao.getAllMemoryNotesOnce()
            .filter { it.category == "branch_summary" && it.sourceChatId == threadId }
            .map { MemoryMatch(it.title, decryptNoteContent(it), it.category) }
    }

    suspend fun getInheritedContextNotesForThread(threadId: Long): List<MemoryMatch> {
        return dao.getAllMemoryNotesOnce()
            .filter { it.sourceChatId == threadId && (it.category == "branch_summary" || it.category == "plan") }
            .sortedByDescending { it.category == "branch_summary" }
            .map { MemoryMatch(it.title, decryptNoteContent(it), it.category) }
    }

    /**
     * Creates a NEW conversation branch without modifying or deleting the parent chat or its notes.
     * Stores the generated summary as a permanent encrypted 'branch_summary' note linked to the new
     * branch, copies any parent plan/branch-summary context non-destructively onto the new branch,
     * and inserts the summary as the opening message of the branched chat.
     */
    suspend fun createBranchFromThread(
        parentThreadId: Long,
        parentTitle: String,
        branchName: String,
        summaryText: String
    ): Long {
        val cleanParent = parentTitle.trim().ifBlank { "Parent Chat" }
        val cleanBranchTitle = SensitiveDataMasker.mask(branchName).sanitizedText
            .trim()
            .ifBlank { "${cleanParent.take(36)} • Branch" }
            .take(60)

        val newThreadId = createThread(cleanBranchTitle)
        val stamp = java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault())
            .format(java.util.Date())

        val summaryNoteBody = buildString {
            append("=== Branch Summary ($stamp) ===\n")
            append("Branched from: $cleanParent (original chat & notes untouched)\n\n")
            append(summaryText.trim())
        }
        saveMemoryNote(
            title = "Branch Summary: ${cleanParent.take(26)} → ${cleanBranchTitle.take(26)}",
            content = summaryNoteBody,
            category = "branch_summary",
            sourceChatId = newThreadId
        )

        // Copy prior plan & branch_summary notes non-destructively so the branch never forgets parent context.
        val parentNotes = dao.getAllMemoryNotesOnce()
            .filter { it.sourceChatId == parentThreadId && (it.category == "plan" || it.category == "branch_summary") }
        parentNotes.forEach { oldNote ->
            val copiedBody = "Inherited from '$cleanParent' ($stamp):\n\n${decryptNoteContent(oldNote)}"
            saveMemoryNote(
                title = oldNote.title.take(80),
                content = copiedBody,
                category = oldNote.category,
                sourceChatId = newThreadId
            )
        }

        // Seed the opening turn of the branch chat so the summary is immediately visible.
        saveChatTurn(
            threadId = newThreadId,
            promptRaw = "Branch created from: $cleanParent",
            responseRaw = summaryNoteBody,
            sourceRef = "Branch Summary • Preserved in Notes",
            updateTitleIfFirst = false
        )

        logActivity(
            "saved",
            "Created non-destructive branch '$cleanBranchTitle' from '$cleanParent' (summary + ${parentNotes.size} note(s) preserved in Notes)."
        )
        return newThreadId
    }

    /**
     * Non-destructively stores a new Plan note or appends a versioned Update section
     * to the existing Plan note for a chat thread so previous plans are NEVER deleted.
     */
    suspend fun saveOrAppendPlanNote(
        threadId: Long,
        threadTitle: String,
        entryText: String,
        modeLabel: String
    ): Pair<Int, Long> {
        val existing = dao.getAllMemoryNotesOnce()
            .firstOrNull { it.category == "plan" && it.sourceChatId == threadId }
        val stamp = java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault())
            .format(java.util.Date())
        val cleanEntry = SensitiveDataMasker.mask(entryText.trim()).sanitizedText

        return if (existing == null) {
            val initialBody = "=== Plan v1 ($stamp) [$modeLabel] ===\n$cleanEntry"
            val id = saveMemoryNote(
                title = "Plan: ${threadTitle.take(48)}",
                content = initialBody,
                category = "plan",
                sourceChatId = threadId
            )
            1 to id
        } else {
            val previous = decryptNoteContent(existing)
            val versionRegex = Regex("---\\s*Update v(\\d+)")
            val maxPrev = versionRegex.findAll(previous)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .maxOrNull() ?: 1
            val nextVersion = maxPrev + 1
            val appended = "$previous\n\n--- Update v$nextVersion ($stamp) [$modeLabel] ---\n$cleanEntry"
            val ok = updateMemoryNote(existing, existing.title, appended)
            if (ok) {
                logActivity("saved", "Appended Plan Update v$nextVersion to '${existing.title}' (previous plans preserved).")
                nextVersion to existing.id
            } else {
                0 to -1L
            }
        }
    }

    // Custom Answers
    suspend fun saveCustomAnswer(query: String, body: String, sourceCount: Int = 1): Long {
        val masked = SensitiveDataMasker.mask(body).sanitizedText
        val encryptedBody = try {
            EncryptedVaultHelper.encrypt(masked)
        } catch (_: IllegalStateException) {
            logActivity("security", "Custom answer not saved: vault encryption failed.")
            onEncryptionFailure?.invoke("Custom answer not saved: encryption failed.")
            return -1L
        }
        val id = dao.insertCustomAnswer(
            CustomAnswerEntity(
                triggerQuery = SensitiveDataMasker.mask(query).sanitizedText.take(100),
                answerBody = encryptedBody,
                sourceCount = sourceCount
            )
        )
        logActivity("saved", "Saved custom word-for-word answer.")
        return id
    }

    suspend fun updateCustomAnswer(answer: CustomAnswerEntity, newQuery: String, newBody: String): Boolean {
        val encryptedBody = try {
            EncryptedVaultHelper.encrypt(SensitiveDataMasker.mask(newBody).sanitizedText)
        } catch (_: IllegalStateException) {
            logActivity("security", "Custom answer update not saved: vault encryption failed.")
            onEncryptionFailure?.invoke("Custom answer update not saved: encryption failed.")
            return false
        }
        dao.updateCustomAnswer(
            answer.copy(
                triggerQuery = SensitiveDataMasker.mask(newQuery).sanitizedText.take(100),
                answerBody = encryptedBody,
                updatedAt = System.currentTimeMillis()
            )
        )
        logActivity("saved", "Updated custom answer.")
        return true
    }

    suspend fun deleteCustomAnswer(id: Long) {
        dao.deleteCustomAnswer(id)
        logActivity("did", "Deleted custom answer.")
    }

    fun decryptCustomAnswer(answer: CustomAnswerEntity): String =
        EncryptedVaultHelper.decrypt(answer.answerBody)

    // Projects & Proposals
    suspend fun saveProject(
        name: String,
        goal: String,
        decisions: String = "",
        builtSoFar: String = "",
        status: String = "Active",
        nextSteps: String = ""
    ): Long {
        val id = dao.insertProject(
            ProjectEntity(
                name = name.trim().ifBlank { "Untitled Project" },
                goal = SensitiveDataMasker.mask(goal).sanitizedText,
                decisions = SensitiveDataMasker.mask(decisions).sanitizedText,
                builtSoFar = SensitiveDataMasker.mask(builtSoFar).sanitizedText,
                status = status.trim().ifBlank { "Active" },
                nextSteps = SensitiveDataMasker.mask(nextSteps).sanitizedText
            )
        )
        logActivity("saved", "Created project: $name")
        return id
    }

    suspend fun updateProject(project: ProjectEntity) {
        dao.updateProject(
            project.copy(
                name = project.name.trim().ifBlank { "Untitled Project" },
                goal = SensitiveDataMasker.mask(project.goal).sanitizedText,
                decisions = SensitiveDataMasker.mask(project.decisions).sanitizedText,
                builtSoFar = SensitiveDataMasker.mask(project.builtSoFar).sanitizedText,
                nextSteps = SensitiveDataMasker.mask(project.nextSteps).sanitizedText,
                updatedAt = System.currentTimeMillis()
            )
        )
        logActivity("saved", "Updated project notes: ${project.name}")
    }

    suspend fun deleteProject(id: Long) {
        dao.deleteProject(id)
        logActivity("did", "Deleted project.")
    }

    suspend fun proposeProjectUpdate(
        projectId: Long,
        fieldName: String,
        proposedText: String,
        reason: String,
        sourceChatId: Long? = null
    ) {
        dao.insertProposal(
            ProjectProposalEntity(
                projectId = projectId,
                fieldName = fieldName,
                proposedText = SensitiveDataMasker.mask(proposedText).sanitizedText,
                reason = reason,
                sourceChatId = sourceChatId
            )
        )
        logActivity("saw", "Proposed update for project notes — awaiting your approval.")
    }

    /**
     * Requirement 9: Rereads saved encrypted chats in parts, matches mentions of the project,
     * and proposes updated notes for explicit user approval (never overwrites silently).
     */
    suspend fun rebuildProjectProposalsFromChats(project: ProjectEntity): Int {
        val tokens = project.name.lowercase().split(Regex("\\s+")).filter { it.length >= 3 }
        if (tokens.isEmpty()) return 0
        val messages = dao.getAllMessagesOnce().map(::decryptMessage)
        val matched = messages.filter { msg ->
            val combined = "${msg.promptText} ${msg.responseText}".lowercase()
            tokens.any { combined.contains(it) } && !msg.promptDeleted && msg.promptText.isNotBlank()
        }.take(3)

        matched.forEach { msg ->
            val field = when {
                msg.promptText.lowercase().contains("decision") -> "decisions"
                msg.promptText.lowercase().contains("built") -> "builtSoFar"
                else -> "nextSteps"
            }
            proposeProjectUpdate(
                projectId = project.id,
                fieldName = field,
                proposedText = msg.promptText.take(180),
                reason = "Rebuilt from saved encrypted chat referencing '${project.name}'",
                sourceChatId = msg.id
            )
        }
        return matched.size
    }

    suspend fun approveProposal(proposal: ProjectProposalEntity) {
        val project = dao.getProjectById(proposal.projectId) ?: return
        val updated = when (proposal.fieldName) {
            "goal" -> project.copy(goal = proposal.proposedText)
            "decisions" -> project.copy(decisions = appendLine(project.decisions, proposal.proposedText))
            "builtSoFar" -> project.copy(builtSoFar = appendLine(project.builtSoFar, proposal.proposedText))
            "status" -> project.copy(status = proposal.proposedText)
            else -> project.copy(nextSteps = appendLine(project.nextSteps, proposal.proposedText))
        }.copy(updatedAt = System.currentTimeMillis())
        dao.updateProject(updated)
        dao.setProposalStatus(proposal.id, "approved")
        logActivity("saved", "Approved update to project '${project.name}'.")
    }

    suspend fun rejectProposal(proposalId: Long) {
        dao.setProposalStatus(proposalId, "rejected")
        logActivity("did", "Rejected proposed project note update.")
    }

    private fun appendLine(existing: String, addition: String): String =
        if (existing.isBlank()) "• $addition" else "$existing\n• $addition"

    // Tasks / Persistent Responsibilities
    suspend fun addTask(title: String, boundaries: String, requiresConfirmation: Boolean = true): Long {
        val id = dao.insertTask(
            TaskResponsibilityEntity(
                title = title.trim().ifBlank { "Responsibility" },
                boundaries = boundaries.trim().ifBlank { "Notify only; no automatic actions." },
                stage = "Monitoring",
                enabled = true,
                requiresConfirmation = requiresConfirmation
            )
        )
        logActivity("saved", "Assigned responsibility: $title")
        return id
    }

    suspend fun updateTask(task: TaskResponsibilityEntity) {
        dao.updateTask(task.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteTask(id: Long) {
        dao.deleteTask(id)
        logActivity("did", "Removed assigned responsibility.")
    }

    // Named Workflows (from Watch Only)
    suspend fun saveWorkflow(name: String, steps: List<String>): Long {
        val safeSteps = steps
            .map { SensitiveDataMasker.mask(it).sanitizedText }
            .filter { it.isNotBlank() }
            .joinToString("\n")
        val id = dao.insertWorkflow(SavedWorkflowEntity(name = name.trim(), stepsJoined = safeSteps))
        logActivity("saved", "Saved named workflow '$name' (${steps.size} steps, secrets excluded).")
        return id
    }

    suspend fun deleteWorkflow(id: Long) {
        dao.deleteWorkflow(id)
        logActivity("did", "Deleted saved workflow.")
    }

    // Activity History
    suspend fun logActivity(category: String, summary: String) {
        dao.insertActivityLog(ActivityLogEntity(category = category, summary = summary))
    }

    suspend fun clearActivityLogs() {
        dao.clearActivityLogs()
    }

    /**
     * Multi-entity relevance-ranked vault search with contextual snippet windows.
     */
    suspend fun searchVault(query: String, typeFilter: String = "All"): List<SearchHit> {
        val q = query.trim().lowercase()
        if (q.isBlank()) return emptyList()
        val tokens = q.split(Regex("\\s+")).filter { it.length >= 2 }.distinct()
        if (tokens.isEmpty()) return emptyList()

        val hits = mutableListOf<SearchHit>()

        fun scoreText(title: String, body: String): Int {
            val tLow = title.lowercase()
            val bLow = body.lowercase()
            val titleWords = tLow.split(Regex("[^a-z0-9\\u0900-\\u097F]+")).filter { it.length >= 3 }
            val bodyWords = bLow.split(Regex("[^a-z0-9\\u0900-\\u097F]+")).filter { it.length >= 3 }.take(180)
            var score = 0
            if (tLow.contains(q)) score += 32
            if (bLow.contains(q)) score += 20
            tokens.forEach { tok ->
                if (tLow.contains(tok)) score += 12
                else if (titleWords.any { com.example.core.AdvancedAnalysisEngine.isFuzzyMatch(tok, it) }) score += 7

                if (bLow.contains(tok)) score += 6
                else if (bodyWords.any { com.example.core.AdvancedAnalysisEngine.isFuzzyMatch(tok, it) }) score += 3
            }
            return score
        }

        if (typeFilter == "All" || typeFilter == "Memory") {
            dao.getAllMemoryNotesOnce().forEach { note ->
                val body = decryptNoteContent(note)
                val s = scoreText(note.title, "$body ${note.category}")
                if (s > 0) {
                    hits += SearchHit(
                        id = "note_${note.id}",
                        type = "Memory",
                        title = "${note.title} (${note.category})",
                        snippet = contextualSnippet(body, tokens.first()),
                        score = s + 4
                    )
                }
            }
        }

        if (typeFilter == "All" || typeFilter == "Answers") {
            dao.getAllCustomAnswersOnce().forEach { ca ->
                val body = decryptCustomAnswer(ca)
                val s = scoreText(ca.triggerQuery, body)
                if (s > 0) {
                    hits += SearchHit(
                        id = "ca_${ca.id}",
                        type = "Custom Answer",
                        title = ca.triggerQuery,
                        snippet = contextualSnippet(body, tokens.first()),
                        score = s + 8
                    )
                }
            }
        }

        if (typeFilter == "All" || typeFilter == "Projects") {
            dao.getAllProjectsOnce().forEach { p ->
                val body = "Goal: ${p.goal}\nDecisions: ${p.decisions}\nNext: ${p.nextSteps}\nStatus: ${p.status}"
                val s = scoreText(p.name, body)
                if (s > 0) {
                    hits += SearchHit(
                        id = "proj_${p.id}",
                        type = "Project",
                        title = p.name,
                        snippet = contextualSnippet(body, tokens.first()),
                        score = s + 6
                    )
                }
            }
        }

        if (typeFilter == "All" || typeFilter == "Tasks") {
            dao.getAllTasksOnce().forEach { t ->
                val body = "${t.boundaries} (${t.stage})"
                val s = scoreText(t.title, body)
                if (s > 0) {
                    hits += SearchHit(
                        id = "task_${t.id}",
                        type = "Task",
                        title = t.title,
                        snippet = contextualSnippet(body, tokens.first()),
                        score = s + 2
                    )
                }
            }
        }

        if (typeFilter == "All" || typeFilter == "Workflows") {
            dao.getAllWorkflowsOnce().forEach { wf ->
                val s = scoreText(wf.name, wf.stepsJoined)
                if (s > 0) {
                    hits += SearchHit(
                        id = "wf_${wf.id}",
                        type = "Workflow",
                        title = wf.name,
                        snippet = contextualSnippet(wf.stepsJoined.replace("\n", " → "), tokens.first()),
                        score = s + 2
                    )
                }
            }
        }

        if (typeFilter == "All" || typeFilter == "Chats") {
            dao.getAllMessagesOnce().forEach { entity ->
                val msg = decryptMessage(entity)
                val pScore = if (!msg.promptDeleted) scoreText("", msg.promptText) else 0
                val rScore = if (!msg.responseDeleted) scoreText("", msg.responseText) else 0
                val maxS = maxOf(pScore, rScore)
                if (maxS > 0) {
                    val usePrompt = pScore >= rScore
                    hits += SearchHit(
                        id = "msg_${msg.id}",
                        type = "Chat",
                        title = if (usePrompt) "Your Prompt" else "RAVAN Reply",
                        snippet = contextualSnippet(if (usePrompt) msg.promptText else msg.responseText, tokens.first()),
                        score = maxS,
                        targetThreadId = msg.threadId
                    )
                }
            }
        }

        return hits.sortedByDescending { it.score }.take(60)
    }

    private fun contextualSnippet(full: String, firstToken: String): String {
        val clean = full.replace("\n", " ").trim()
        if (clean.length <= 130) return clean
        val idx = clean.lowercase().indexOf(firstToken.lowercase())
        if (idx < 0) return clean.take(130) + "…"
        val start = (idx - 35).coerceAtLeast(0)
        val end = (idx + 95).coerceAtMost(clean.length)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < clean.length) "…" else ""
        return prefix + clean.substring(start, end) + suffix
    }

    suspend fun findBestCustomAnswer(query: String): Pair<String, String>? {
        val q = query.trim().lowercase()
        val tokens = q.split(Regex("\\W+")).filter { it.length >= 3 }.toSet()
        if (q.isBlank()) return null
        return dao.getAllCustomAnswersOnce().mapNotNull { ca ->
            val trig = ca.triggerQuery.lowercase()
            val score = when {
                trig == q -> 100
                q.contains(trig) || trig.contains(q) -> 70
                tokens.isNotEmpty() -> {
                    val trigTokens = trig.split(Regex("\\W+")).filter { it.length >= 3 }.toSet()
                    val overlap = tokens.intersect(trigTokens).size
                    if (overlap >= 2 || (trigTokens.isNotEmpty() && overlap.toFloat() / trigTokens.size >= 0.6f)) 50 + overlap * 5 else 0
                }
                else -> 0
            }
            if (score >= 50) score to (ca.triggerQuery to decryptCustomAnswer(ca)) else null
        }.maxByOrNull { it.first }?.second
    }

    suspend fun getRelevantMemoryMatches(query: String): List<MemoryMatch> {
        val lowerQ = query.lowercase().trim()
        val isIdentityQuestion = lowerQ.contains("who am i") ||
            lowerQ.contains("my name") ||
            lowerQ.contains("mera naam") ||
            lowerQ.contains("main kaun") ||
            lowerQ.contains("who i am")
        val words = lowerQ.split(Regex("[^a-zA-Z0-9\\u0900-\\u097F]+")).filter { it.length >= 3 }.toSet()
        if (words.isEmpty() && !isIdentityQuestion) return emptyList()
        return dao.getAllMemoryNotesOnce()
            .filter { it.approved }
            .mapNotNull { n ->
                val body = decryptNoteContent(n)
                val combined = "${n.title} $body ${n.category}".lowercase()
                var hits = words.count { combined.contains(it) }
                if (isIdentityQuestion && (combined.contains("identity:") || combined.contains("i am ") || combined.contains("my name") || combined.contains("mera naam"))) {
                    hits += 5
                }
                if (hits > 0) hits to MemoryMatch(n.title, body, n.category) else null
            }
            .sortedByDescending { it.first }
            .take(3)
            .map { it.second }
    }

    // Encrypted Backup Export/Import
    suspend fun exportEncryptedBackup(passphrase: String): Result<String> = runCatching {
        require(passphrase.length >= 6) { "Backup passphrase must be at least 6 characters." }
        val root = JSONObject()
        val notesArr = JSONArray()
        dao.getAllMemoryNotesOnce().forEach { n ->
            val plain = EncryptedVaultHelper.decryptStrict(n.content).getOrElse { err ->
                throw IllegalStateException(
                    "Could not decrypt memory note '${n.title}'. Backup stopped so placeholder text isn't saved.",
                    err
                )
            }
            if (plain.trim() == EncryptedVaultHelper.UNAVAILABLE_PLACEHOLDER) {
                error("Memory note '${n.title}' is unreadable. Backup stopped.")
            }
            notesArr.put(
                JSONObject()
                    .put("title", n.title)
                    .put("content", plain)
                    .put("category", n.category)
            )
        }
        val answersArr = JSONArray()
        dao.getAllCustomAnswersOnce().forEach { ca ->
            val plain = EncryptedVaultHelper.decryptStrict(ca.answerBody).getOrElse { err ->
                throw IllegalStateException(
                    "Could not decrypt custom answer '${ca.triggerQuery}'. Backup stopped so placeholder text isn't saved.",
                    err
                )
            }
            if (plain.trim() == EncryptedVaultHelper.UNAVAILABLE_PLACEHOLDER) {
                error("Custom answer '${ca.triggerQuery}' is unreadable. Backup stopped.")
            }
            answersArr.put(
                JSONObject()
                    .put("query", ca.triggerQuery)
                    .put("body", plain)
            )
        }
        root.put("version", 2)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("memoryNotes", notesArr)
        root.put("customAnswers", answersArr)
        val encryptedBundle = EncryptedVaultHelper.encryptBackup(root.toString(), passphrase)
        logActivity("security", "Exported encrypted passphrase-protected backup.")
        encryptedBundle
    }

    suspend fun importEncryptedBackup(bundle: String, passphrase: String): Result<Int> = runCatching {
        val jsonText = EncryptedVaultHelper.decryptBackup(bundle, passphrase).getOrThrow()
        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("memoryNotes") ?: JSONArray()
        var imported = 0
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = saveMemoryNote(
                title = obj.optString("title", "Restored Note"),
                content = obj.optString("content", ""),
                category = obj.optString("category", "fact")
            )
            check(id > 0L) { "Encryption failed while restoring memory notes." }
            imported++
        }
        val caArr = root.optJSONArray("customAnswers") ?: JSONArray()
        for (i in 0 until caArr.length()) {
            val obj = caArr.optJSONObject(i) ?: continue
            val id = saveCustomAnswer(
                query = obj.optString("query", "Restored Answer"),
                body = obj.optString("body", "")
            )
            check(id > 0L) { "Encryption failed while restoring custom answers." }
            imported++
        }
        logActivity("security", "Restored $imported record(s) from encrypted backup.")
        imported
    }

    suspend fun clearAllData() {
        dao.clearAllMessages()
        dao.clearAllThreads()
        dao.clearAllNotes()
        dao.clearAllCustomAnswers()
        dao.clearAllProposals()
        dao.clearAllProjects()
        dao.clearAllTasks()
        dao.clearAllWorkflows()
        dao.clearActivityLogs()
    }
}
