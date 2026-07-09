package com.example.ai_agent.core

data class PendingCommand(
    val command: String,
    val originalInput: String,
    val timestamp: Long = System.currentTimeMillis()
)

object PendingCommandManager {

    private var pendingCommand: PendingCommand? = null

    fun setPending(command: String, originalInput: String) {
        pendingCommand = PendingCommand(command, originalInput)
    }

    fun getPending(): PendingCommand? {
        val pending = pendingCommand
        if (pending != null && System.currentTimeMillis() - pending.timestamp > 60000) {
            pendingCommand = null
            return null
        }
        return pending
    }

    fun clear() {
        pendingCommand = null
    }

    fun hasPending(): Boolean = pendingCommand != null
}
