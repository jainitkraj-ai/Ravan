package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_threads")
data class ChatThreadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val projectId: Long? = null
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val threadId: Long,
    val promptText: String, // Encrypted when vault encryption is enabled
    val promptDeleted: Boolean = false,
    val responseText: String, // Encrypted when vault encryption is enabled
    val responseDeleted: Boolean = false,
    val attachmentName: String? = null,
    val attachmentUri: String? = null,
    val attachmentDeleted: Boolean = false,
    val sourceRef: String? = null,
    val maskedItemsCount: Int = 0,
    val isSampleAi: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "memory_notes")
data class MemoryNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val category: String, // "correction", "preference", "fact", "visible_chat", "excerpt"
    val sourceChatId: Long? = null,
    val approved: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_answers")
data class CustomAnswerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val triggerQuery: String,
    val answerBody: String,
    val sourceCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val goal: String,
    val decisions: String,
    val builtSoFar: String,
    val status: String,
    val nextSteps: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "project_proposals")
data class ProjectProposalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val fieldName: String, // "goal", "decisions", "builtSoFar", "status", "nextSteps"
    val proposedText: String,
    val reason: String,
    val sourceChatId: Long? = null,
    val status: String = "pending", // "pending", "approved", "rejected"
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "task_responsibilities")
data class TaskResponsibilityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val boundaries: String,
    val stage: String, // "Monitoring", "Detecting", "Investigating", "Action Proposed", "Paused"
    val enabled: Boolean = true,
    val requiresConfirmation: Boolean = true,
    val lastEventNote: String = "Configured locally — waiting for next authorized check.",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_workflows")
data class SavedWorkflowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val stepsJoined: String, // newline-separated steps (passwords/OTPs excluded)
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String, // "saw", "saved", "did", "security", "system"
    val summary: String,
    val timestamp: Long = System.currentTimeMillis()
)
