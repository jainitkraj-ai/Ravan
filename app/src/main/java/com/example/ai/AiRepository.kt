package com.example.ai

import com.example.core.RavanLanguage

data class MemoryMatch(
    val title: String,
    val content: String,
    val category: String
)

data class ProjectSnapshot(
    val id: Long,
    val name: String,
    val goal: String,
    val decisions: String,
    val status: String,
    val nextSteps: String
)

enum class ChatMode(val label: String, val description: String) {
    DEFAULT("Default", "Normal chat • auto-logs plan changes"),
    PLAN("Plan", "Builds project plan from all chat notes & saves")
}

data class AiReply(
    val text: String,
    val sourceRef: String? = null,
    val isSampleResponse: Boolean = false,
    val proposedProjectNote: String? = null,
    val proposedField: String? = null,
    val suggestedMemoryTitle: String? = null,
    val suggestedMemoryContent: String? = null,
    val suggestedMemoryCategory: String? = null,
    val planEntryToAppend: String? = null,
    val planEntryLabel: String? = null
)

interface AiRepository {
    val isCloudAiConnected: Boolean
    val engineLabel: String

    suspend fun chatReply(
        prompt: String,
        language: RavanLanguage,
        memoryMatches: List<MemoryMatch>,
        customAnswerMatch: Pair<String, String>?,
        activeProject: ProjectSnapshot?,
        activeTaskCount: Int,
        chatMode: ChatMode = ChatMode.DEFAULT,
        chatPlanNotes: List<MemoryMatch> = emptyList()
    ): AiReply

    suspend fun explainScreen(
        descriptionOrTitle: String,
        extractedText: String?,
        question: String,
        watchOnly: Boolean,
        formAssistMode: Boolean,
        language: RavanLanguage
    ): AiReply

    suspend fun inspectCameraScene(
        mode: String,
        question: String,
        language: RavanLanguage
    ): AiReply

    suspend fun explainCode(
        codeSnippet: String,
        errorText: String,
        language: RavanLanguage
    ): AiReply

    suspend fun liveVoiceTurn(
        spokenText: String,
        language: RavanLanguage,
        memoryMatches: List<MemoryMatch>,
        customAnswerMatch: Pair<String, String>?
    ): AiReply
}
