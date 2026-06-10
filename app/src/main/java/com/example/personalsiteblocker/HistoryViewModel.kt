package com.example.personalsiteblocker

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.personalsiteblocker.database.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.hours

class HistoryViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application).historyDao()

    val historyLogs = dao.getAllLogs()
        .map { logs -> logs.map { it.action } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        deleteOldLogs()
    }

    private fun deleteOldLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            val cutoffTime = System.currentTimeMillis() - 24.hours.inWholeMilliseconds
            dao.deleteOldLogs(cutoffTime)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            dao.clearAll()
        }
    }
}