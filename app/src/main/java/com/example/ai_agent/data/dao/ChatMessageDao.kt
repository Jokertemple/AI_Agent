package com.example.ai_agent.data.dao

import androidx.room.*
import com.example.ai_agent.data.entity.ChatMessageEntity
import com.example.ai_agent.data.entity.ChatSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatMessageDao {
    
    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun getMessagesBySession(sessionId: String): Flow<List<ChatMessageEntity>>
    
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC LIMIT :limit")
    fun getRecentMessages(limit: Int = 100): Flow<List<ChatMessageEntity>>
    
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC LIMIT :limit")
    suspend fun getRecentMessagesOnce(limit: Int = 100): List<ChatMessageEntity>
    
    @Query("SELECT * FROM chat_messages WHERE id = :id")
    suspend fun getMessageById(id: Long): ChatMessageEntity?
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<ChatMessageEntity>)
    
    @Update
    suspend fun updateMessage(message: ChatMessageEntity)
    
    @Query("UPDATE chat_messages SET responseEffectiveness = :effectiveness WHERE id = :messageId")
    suspend fun updateEffectiveness(messageId: Long, effectiveness: String)
    
    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun deleteMessagesBySession(sessionId: String)
    
    @Query("DELETE FROM chat_messages")
    suspend fun clearAllMessages()
    
    @Query("SELECT COUNT(*) FROM chat_messages")
    suspend fun getMessageCount(): Int
    
    @Query("SELECT COUNT(*) FROM chat_messages WHERE isFromUser = 1")
    suspend fun getUserMessageCount(): Int
    
    @Query("SELECT COUNT(*) FROM chat_messages WHERE isFromUser = 0")
    suspend fun getAssistantMessageCount(): Int
    
    @Query("SELECT * FROM chat_messages WHERE content LIKE '%' || :keyword || '%' ORDER BY timestamp DESC")
    fun searchMessages(keyword: String): Flow<List<ChatMessageEntity>>
    
    @Query("SELECT * FROM chat_messages WHERE responseEffectiveness IS NULL OR responseEffectiveness = '' ORDER BY timestamp DESC")
    fun getUnratedMessages(): Flow<List<ChatMessageEntity>>
}

@Dao
interface ChatSessionDao {
    
    @Query("SELECT * FROM chat_sessions ORDER BY startTime DESC")
    fun getAllSessions(): Flow<List<ChatSessionEntity>>
    
    @Query("SELECT * FROM chat_sessions WHERE sessionId = :sessionId")
    suspend fun getSessionById(sessionId: String): ChatSessionEntity?
    
    @Query("SELECT * FROM chat_sessions ORDER BY startTime DESC LIMIT 1")
    suspend fun getLatestSession(): ChatSessionEntity?
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSessionEntity)
    
    @Update
    suspend fun updateSession(session: ChatSessionEntity)
    
    @Query("UPDATE chat_sessions SET endTime = :endTime, messageCount = :count WHERE sessionId = :sessionId")
    suspend fun updateSessionEnd(sessionId: String, endTime: Long, count: Int)
    
    @Delete
    suspend fun deleteSession(session: ChatSessionEntity)
    
    @Query("DELETE FROM chat_sessions WHERE sessionId = :sessionId")
    suspend fun deleteSessionById(sessionId: String)
    
    @Query("SELECT COUNT(*) FROM chat_sessions")
    suspend fun getSessionCount(): Int
}
