package com.example.ai_agent.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "chat_messages",
    indices = [Index(value = ["sessionId"]), Index(value = ["timestamp"])]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    
    val content: String,
    val isFromUser: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val sessionId: String,
    
    val intentType: String? = null,
    val confidence: Float? = null,
    val responseEffectiveness: String? = null
)

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey
    val sessionId: String,
    val startTime: Long = System.currentTimeMillis(),
    val endTime: Long? = null,
    val messageCount: Int = 0,
    val title: String? = null
)
