package com.example.ai_agent.data.dao

import androidx.room.*
import com.example.ai_agent.data.entity.CommandHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CommandHistoryDao {
    
    @Query("SELECT * FROM command_history ORDER BY timestamp DESC")
    fun getAllHistory(): Flow<List<CommandHistoryEntity>>
    
    @Query("SELECT * FROM command_history ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentHistory(limit: Int = 50): Flow<List<CommandHistoryEntity>>
    
    @Query("SELECT * FROM command_history WHERE intentName = :intentName ORDER BY timestamp DESC")
    fun getHistoryByIntent(intentName: String): Flow<List<CommandHistoryEntity>>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: CommandHistoryEntity): Long
    
    @Query("DELETE FROM command_history")
    suspend fun clearAllHistory()
    
    @Query("SELECT COUNT(*) FROM command_history")
    suspend fun getHistoryCount(): Int
    
    @Query("SELECT COUNT(*) FROM command_history WHERE executionResult = 1")
    suspend fun getSuccessCount(): Int
    
    @Query("SELECT COUNT(*) FROM command_history WHERE executionResult = 0")
    suspend fun getFailCount(): Int
}
