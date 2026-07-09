package com.example.ai_agent.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.ai_agent.data.dao.ChatMessageDao
import com.example.ai_agent.data.dao.ChatSessionDao
import com.example.ai_agent.data.dao.CommandHistoryDao
import com.example.ai_agent.data.entity.ChatMessageEntity
import com.example.ai_agent.data.entity.ChatSessionEntity
import com.example.ai_agent.data.entity.CommandHistoryEntity

@Database(
    entities = [ChatMessageEntity::class, ChatSessionEntity::class, CommandHistoryEntity::class],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun chatSessionDao(): ChatSessionDao
    abstract fun commandHistoryDao(): CommandHistoryDao
    
    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null
        
        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ai_agent_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
        
        fun destroyInstance() {
            INSTANCE = null
        }
    }
}
