package com.example.ai_agent.core

import android.content.Context
import android.util.Log
import com.example.ai_agent.data.AppDatabase
import com.example.ai_agent.data.repository.ChatRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

object ChatMessageManager {

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private var context: Context? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    private var repository: ChatRepository? = null
    
    private var isInitialized = false

    data class ChatMessage(
        val id: String,
        val content: String,
        val isFromUser: Boolean,
        val timestamp: Long = System.currentTimeMillis(),
        val responseEffectiveness: String? = null
    )

    fun init(ctx: Context) {
        if (isInitialized) {
            Log.d("ChatMessageManager", "Already initialized, skipping")
            return
        }
        
        context = ctx.applicationContext
        isInitialized = true
        
        val database = AppDatabase.getInstance(ctx)
        repository = ChatRepository(database)
        
        scope.launch {
            loadRecentMessages()
        }
    }
    
    private suspend fun loadRecentMessages() {
        try {
            val entities = repository?.getRecentMessagesOnce(100) ?: emptyList()
            val chatMessages = entities.map { entity ->
                ChatMessage(
                    id = entity.id.toString(),
                    content = entity.content,
                    isFromUser = entity.isFromUser,
                    timestamp = entity.timestamp,
                    responseEffectiveness = entity.responseEffectiveness
                )
            }
            mainHandler.post {
                _messages.value = chatMessages
                Log.d("ChatMessageManager", "Loaded ${chatMessages.size} messages from database")
            }
        } catch (e: Exception) {
            Log.e("ChatMessageManager", "Error loading messages: ${e.message}", e)
        }
    }

    fun addUserMessage(content: String) {
        val tempId = UUID.randomUUID().toString()
        val message = ChatMessage(
            id = tempId,
            content = content,
            isFromUser = true
        )
        
        val currentList = _messages.value.toMutableList()
        currentList.add(message)
        _messages.value = currentList
        Log.d("ChatMessageManager", "Added user message: $content, total messages: ${currentList.size}")
        
        scope.launch {
            try {
                val messageId = repository?.saveUserMessage(content)
                if (messageId != null) {
                    mainHandler.post {
                        val updatedList = _messages.value.toMutableList()
                        val index = updatedList.indexOfFirst { it.id == tempId }
                        if (index != -1) {
                            updatedList[index] = updatedList[index].copy(id = messageId.toString())
                            _messages.value = updatedList
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("ChatMessageManager", "Error saving user message: ${e.message}", e)
            }
        }
    }

    fun addAssistantMessage(content: String) {
        val tempId = UUID.randomUUID().toString()
        val message = ChatMessage(
            id = tempId,
            content = content,
            isFromUser = false
        )
        
        val currentList = _messages.value.toMutableList()
        currentList.add(message)
        _messages.value = currentList
        Log.d("ChatMessageManager", "Added assistant message: $content, total messages: ${currentList.size}")
        
        scope.launch {
            try {
                val messageId = repository?.saveAssistantMessage(content)
                if (messageId != null) {
                    mainHandler.post {
                        val updatedList = _messages.value.toMutableList()
                        val index = updatedList.indexOfFirst { it.id == tempId }
                        if (index != -1) {
                            updatedList[index] = updatedList[index].copy(id = messageId.toString())
                            _messages.value = updatedList
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("ChatMessageManager", "Error saving assistant message: ${e.message}", e)
            }
        }
    }
    
    fun addMessagePair(userContent: String, assistantContent: String) {
        val userTempId = UUID.randomUUID().toString()
        val assistantTempId = UUID.randomUUID().toString()
        
        val userMsg = ChatMessage(
            id = userTempId,
            content = userContent,
            isFromUser = true,
            timestamp = System.currentTimeMillis()
        )
        val assistantMsg = ChatMessage(
            id = assistantTempId,
            content = assistantContent,
            isFromUser = false,
            timestamp = System.currentTimeMillis()
        )
        
        val currentList = _messages.value.toMutableList()
        currentList.add(userMsg)
        currentList.add(assistantMsg)
        _messages.value = currentList
        
        scope.launch {
            try {
                val (userId, assistantId) = repository?.saveMessagePair(userContent, assistantContent)
                    ?: Pair(0L, 0L)
                
                mainHandler.post {
                    val updatedList = _messages.value.toMutableList()
                    val userIndex = updatedList.indexOfFirst { it.id == userTempId }
                    if (userIndex != -1) {
                        updatedList[userIndex] = updatedList[userIndex].copy(id = userId.toString())
                    }
                    val assistantIndex = updatedList.indexOfFirst { it.id == assistantTempId }
                    if (assistantIndex != -1) {
                        updatedList[assistantIndex] = updatedList[assistantIndex].copy(id = assistantId.toString())
                    }
                    _messages.value = updatedList
                }
            } catch (e: Exception) {
                Log.e("ChatMessageManager", "Error saving message pair: ${e.message}", e)
            }
        }
    }

    fun updateLastAssistantMessage(content: String) {
        val currentMessages = _messages.value.toMutableList()
        if (currentMessages.isNotEmpty() && !currentMessages.last().isFromUser) {
            currentMessages[currentMessages.size - 1] = currentMessages.last().copy(
                content = content
            )
            _messages.value = currentMessages
        }
    }
    
    fun updateMessageEffectiveness(messageId: Long, effectiveness: String) {
        scope.launch {
            try {
                repository?.updateMessageEffectiveness(messageId, effectiveness)
                
                mainHandler.post {
                    val currentMessages = _messages.value.toMutableList()
                    val index = currentMessages.indexOfFirst { it.id == messageId.toString() }
                    if (index != -1) {
                        currentMessages[index] = currentMessages[index].copy(
                            responseEffectiveness = effectiveness
                        )
                        _messages.value = currentMessages
                    }
                }
            } catch (e: Exception) {
                Log.e("ChatMessageManager", "Error updating effectiveness: ${e.message}", e)
            }
        }
    }

    fun clearMessages() {
        _messages.value = emptyList()
        
        scope.launch {
            try {
                repository?.clearCurrentSession()
            } catch (e: Exception) {
                Log.e("ChatMessageManager", "Error clearing messages: ${e.message}", e)
            }
        }
    }
    
    fun clearAllHistory() {
        _messages.value = emptyList()
        
        scope.launch {
            try {
                repository?.clearAllData()
            } catch (e: Exception) {
                Log.e("ChatMessageManager", "Error clearing all data: ${e.message}", e)
            }
        }
    }

    fun getMessages(): List<ChatMessage> = _messages.value
    
    suspend fun getMessageCount(): Int {
        return repository?.getTotalMessageCount() ?: 0
    }
    
    fun getRecentMessagesFlow() = repository?.getRecentMessages(100)

    fun release() {
        context = null
        isInitialized = false
    }
}
