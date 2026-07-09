package com.example.ai_agent.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "command_history",
    indices = [Index(value = ["timestamp"]), Index(value = ["intentName"])]
)
data class CommandHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val userInput: String,
    val intentName: String,
    val slots: String = "",
    val executionResult: Boolean,
    val responseMessage: String,
    val timestamp: Long = System.currentTimeMillis()
)
