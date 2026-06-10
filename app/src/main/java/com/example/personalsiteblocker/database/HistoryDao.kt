package com.example.personalsiteblocker.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Insert
    suspend fun insertLog(log: HistoryLog)

    @Query("SELECT * FROM history_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<HistoryLog>>

    @Query("DELETE FROM history_logs WHERE timestamp <= :cutoffTime")
    suspend fun deleteOldLogs(cutoffTime: Long)

    @Query("DELETE FROM history_logs")
    suspend fun clearAll()
}