package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChatThreadEntity::class,
        ChatMessageEntity::class,
        MemoryNoteEntity::class,
        CustomAnswerEntity::class,
        ProjectEntity::class,
        ProjectProposalEntity::class,
        TaskResponsibilityEntity::class,
        SavedWorkflowEntity::class,
        ActivityLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class RavanDatabase : RoomDatabase() {
    abstract fun ravanDao(): RavanDao

    companion object {
        @Volatile
        private var INSTANCE: RavanDatabase? = null

        fun getInstance(context: Context): RavanDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RavanDatabase::class.java,
                    "ravan_vault.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
