package com.bardject.safeguard.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "history_logs")
data class HistoryLog(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long,
    val type: Int,
    val target: String,
    val packageName: String,
    val detail: String = "",
    val sourceText: String = ""
)