package com.example.ai_agent.data.repository

import com.example.ai_agent.data.AppDatabase
import com.example.ai_agent.data.entity.ChatMessageEntity
import com.example.ai_agent.data.entity.ChatSessionEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ChatRepository(private val database: AppDatabase) {
    
    private val messageDao = database.chatMessageDao()
    private val sessionDao = database.chatSessionDao()
    
    private var currentSessionId: String = UUID.randomUUID().toString()
    
    suspend fun startNewSession(): String {
        currentSessionId = UUID.randomUUID().toString()
        val session = ChatSessionEntity(
            sessionId = currentSessionId,
            startTime = System.currentTimeMillis()
        )
        sessionDao.insertSession(session)
        return currentSessionId
    }
    
    fun getCurrentSessionId(): String = currentSessionId
    
    suspend fun saveUserMessage(
        content: String,
        intentType: String? = null,
        confidence: Float? = null
    ): Long {
        val message = ChatMessageEntity(
            content = content,
            isFromUser = true,
            sessionId = currentSessionId,
            intentType = intentType,
            confidence = confidence
        )
        return messageDao.insertMessage(message)
    }
    
    suspend fun saveAssistantMessage(content: String): Long {
        val message = ChatMessageEntity(
            content = content,
            isFromUser = false,
            sessionId = currentSessionId
        )
        return messageDao.insertMessage(message)
    }
    
    suspend fun saveMessagePair(
        userContent: String,
        assistantContent: String,
        intentType: String? = null,
        confidence: Float? = null
    ): Pair<Long, Long> {
        val userId = saveUserMessage(userContent, intentType, confidence)
        val assistantId = saveAssistantMessage(assistantContent)
        return Pair(userId, assistantId)
    }
    
    fun getCurrentSessionMessages(): Flow<List<ChatMessageEntity>> {
        return messageDao.getMessagesBySession(currentSessionId)
    }
    
    fun getRecentMessages(limit: Int = 100): Flow<List<ChatMessageEntity>> {
        return messageDao.getRecentMessages(limit)
    }
    
    suspend fun getRecentMessagesOnce(limit: Int = 100): List<ChatMessageEntity> {
        return messageDao.getRecentMessagesOnce(limit)
    }
    
    fun getMessagesBySession(sessionId: String): Flow<List<ChatMessageEntity>> {
        return messageDao.getMessagesBySession(sessionId)
    }
    
    fun searchMessages(keyword: String): Flow<List<ChatMessageEntity>> {
        return messageDao.searchMessages(keyword)
    }
    
    fun getUnratedMessages(): Flow<List<ChatMessageEntity>> {
        return messageDao.getUnratedMessages()
    }
    
    suspend fun updateMessageEffectiveness(messageId: Long, effectiveness: String) {
        messageDao.updateEffectiveness(messageId, effectiveness)
    }
    
    suspend fun getMessageById(id: Long): ChatMessageEntity? {
        return messageDao.getMessageById(id)
    }
    
    suspend fun clearCurrentSession() {
        messageDao.deleteMessagesBySession(currentSessionId)
        sessionDao.deleteSessionById(currentSessionId)
        startNewSession()
    }
    
    suspend fun clearAllData() {
        messageDao.clearAllMessages()
        val sessions = sessionDao.getSessionCount()
        if (sessions > 0) {
            database.clearAllTables()
        }
        startNewSession()
    }
    
    suspend fun getTotalMessageCount(): Int {
        return messageDao.getMessageCount()
    }
    
    suspend fun getUserMessageCount(): Int {
        return messageDao.getUserMessageCount()
    }
    
    suspend fun getAssistantMessageCount(): Int {
        return messageDao.getAssistantMessageCount()
    }
    
    fun getAllSessions(): Flow<List<ChatSessionEntity>> {
        return sessionDao.getAllSessions()
    }
    
    suspend fun getSessionCount(): Int {
        return sessionDao.getSessionCount()
    }
    
    suspend fun endCurrentSession() {
        val count = messageDao.getMessageCount()
        sessionDao.updateSessionEnd(
            sessionId = currentSessionId,
            endTime = System.currentTimeMillis(),
            count = count
        )
    }
}
