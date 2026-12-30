package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RavanDao {
    // Threads
    @Query("SELECT * FROM chat_threads ORDER BY updatedAt DESC")
    fun observeThreads(): Flow<List<ChatThreadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertThread(thread: ChatThreadEntity): Long

    @Query("UPDATE chat_threads SET updatedAt = :ts, title = :title WHERE id = :id")
    suspend fun touchThread(id: Long, title: String, ts: Long = System.currentTimeMillis())

    @Query("UPDATE chat_threads SET updatedAt = :ts WHERE id = :id")
    suspend fun touchThreadTime(id: Long, ts: Long = System.currentTimeMillis())

    @Query("DELETE FROM chat_threads WHERE id = :threadId")
    suspend fun deleteThread(threadId: Long)

    // Messages
    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY createdAt ASC")
    fun observeMessages(threadId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY createdAt DESC LIMIT 200")
    fun observeAllMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY createdAt DESC")
    suspend fun getAllMessagesOnce(): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(msg: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET responseText = :encryptedResponse, sourceRef = :sourceRef WHERE id = :id")
    suspend fun updateMessageResponse(id: Long, encryptedResponse: String, sourceRef: String?)

    @Query("UPDATE chat_messages SET promptDeleted = 1, promptText = '' WHERE id = :id")
    suspend fun deletePromptOnly(id: Long)

    @Query("UPDATE chat_messages SET responseDeleted = 1, responseText = '' WHERE id = :id")
    suspend fun deleteResponseOnly(id: Long)

    @Query("UPDATE chat_messages SET attachmentDeleted = 1, attachmentName = NULL, attachmentUri = NULL WHERE id = :id")
    suspend fun deleteAttachmentOnly(id: Long)

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun deleteMessageBoth(id: Long)

    @Query("DELETE FROM chat_messages WHERE threadId = :threadId")
    suspend fun deleteMessagesForThread(threadId: Long)

    // Memory Notes
    @Query("SELECT * FROM memory_notes ORDER BY updatedAt DESC")
    fun observeMemoryNotes(): Flow<List<MemoryNoteEntity>>

    @Query("SELECT * FROM memory_notes ORDER BY updatedAt DESC")
    suspend fun getAllMemoryNotesOnce(): List<MemoryNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemoryNote(note: MemoryNoteEntity): Long

    @Update
    suspend fun updateMemoryNote(note: MemoryNoteEntity)

    @Query("DELETE FROM memory_notes WHERE id = :id")
    suspend fun deleteMemoryNote(id: Long)

    // Custom Answers
    @Query("SELECT * FROM custom_answers ORDER BY updatedAt DESC")
    fun observeCustomAnswers(): Flow<List<CustomAnswerEntity>>

    @Query("SELECT * FROM custom_answers ORDER BY updatedAt DESC")
    suspend fun getAllCustomAnswersOnce(): List<CustomAnswerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomAnswer(answer: CustomAnswerEntity): Long

    @Update
    suspend fun updateCustomAnswer(answer: CustomAnswerEntity)

    @Query("DELETE FROM custom_answers WHERE id = :id")
    suspend fun deleteCustomAnswer(id: Long)

    // Projects
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    suspend fun getAllProjectsOnce(): List<ProjectEntity>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: Long): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity): Long

    @Update
    suspend fun updateProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProject(id: Long)

    // Project Proposals
    @Query("SELECT * FROM project_proposals WHERE status = 'pending' ORDER BY createdAt DESC")
    fun observePendingProposals(): Flow<List<ProjectProposalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProposal(proposal: ProjectProposalEntity): Long

    @Query("UPDATE project_proposals SET status = :status WHERE id = :id")
    suspend fun setProposalStatus(id: Long, status: String)

    // Tasks / Responsibilities
    @Query("SELECT * FROM task_responsibilities ORDER BY updatedAt DESC")
    fun observeTasks(): Flow<List<TaskResponsibilityEntity>>

    @Query("SELECT * FROM task_responsibilities ORDER BY updatedAt DESC")
    suspend fun getAllTasksOnce(): List<TaskResponsibilityEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskResponsibilityEntity): Long

    @Update
    suspend fun updateTask(task: TaskResponsibilityEntity)

    @Query("DELETE FROM task_responsibilities WHERE id = :id")
    suspend fun deleteTask(id: Long)

    // Workflows
    @Query("SELECT * FROM saved_workflows ORDER BY createdAt DESC")
    fun observeWorkflows(): Flow<List<SavedWorkflowEntity>>

    @Query("SELECT * FROM saved_workflows ORDER BY createdAt DESC")
    suspend fun getAllWorkflowsOnce(): List<SavedWorkflowEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkflow(workflow: SavedWorkflowEntity): Long

    @Query("DELETE FROM saved_workflows WHERE id = :id")
    suspend fun deleteWorkflow(id: Long)

    // Activity Logs
    @Query("SELECT * FROM activity_logs ORDER BY timestamp DESC LIMIT 150")
    fun observeActivityLogs(): Flow<List<ActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivityLog(log: ActivityLogEntity): Long

    @Query("DELETE FROM activity_logs")
    suspend fun clearActivityLogs()

    // Clear all user data
    @Query("DELETE FROM chat_messages")
    suspend fun clearAllMessages()

    @Query("DELETE FROM chat_threads")
    suspend fun clearAllThreads()

    @Query("DELETE FROM memory_notes")
    suspend fun clearAllNotes()

    @Query("DELETE FROM custom_answers")
    suspend fun clearAllCustomAnswers()

    @Query("DELETE FROM project_proposals")
    suspend fun clearAllProposals()

    @Query("DELETE FROM projects")
    suspend fun clearAllProjects()

    @Query("DELETE FROM task_responsibilities")
    suspend fun clearAllTasks()

    @Query("DELETE FROM saved_workflows")
    suspend fun clearAllWorkflows()
}
