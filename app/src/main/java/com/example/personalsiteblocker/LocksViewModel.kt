package com.example.personalsiteblocker

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import androidx.core.content.edit

class LocksViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(Constants.Prefs.BLOCKER, Context.MODE_PRIVATE)
    private val _uiEvent = MutableSharedFlow<String>()
    val uiEvent = _uiEvent.asSharedFlow()
    private val _isTelegramBlockerActive = MutableStateFlow(false)
    val isTelegramBlockerActive = _isTelegramBlockerActive.asStateFlow()
    private fun str(id: Int, vararg args: Any) = getApplication<Application>().getString(id, *args)

    init {
        refreshStates()
    }

    fun refreshStates() {
        _isTelegramBlockerActive.value = prefs.getBoolean(Constants.Keys.TELEGRAM_BLOCKER_ACTIVE, false)
    }

    fun toggleTelegramBlocker() {
        val listLockEnd = prefs.getLong(Constants.Keys.LIST_LOCK_END, 0L)
        val currentState = _isTelegramBlockerActive.value

        if (currentState && listLockEnd > System.currentTimeMillis()) {
            emitUiEvent(str(R.string.toast_list_lock_restricts_disable))
            return
        }

        val newState = !currentState
        prefs.edit { putBoolean(Constants.Keys.TELEGRAM_BLOCKER_ACTIVE, newState) }
        _isTelegramBlockerActive.value = newState
    }

    fun triggerPauseDetection(durationMillis: Long) {
        val endTime = System.currentTimeMillis() + durationMillis
        prefs.edit { putLong(Constants.Keys.PAUSE_DETECTION_END, endTime) }
    }

    fun canDisableUninstallLock(): Boolean {
        val listLockEnd = prefs.getLong(Constants.Keys.LIST_LOCK_END, 0L)
        if (listLockEnd > System.currentTimeMillis()) {
            emitUiEvent(str(R.string.toast_list_lock_restricts_disable))
            return false
        }
        return true
    }

    fun getLockEndTime(prefKey: String): Long {
        return prefs.getLong(prefKey, 0L)
    }

    fun clearLockTimer(prefKey: String) {
        prefs.edit { putLong(prefKey, 0L) }
    }

    fun isListLockActive(): Boolean {
        return prefs.getLong(Constants.Keys.LIST_LOCK_END, 0L) > System.currentTimeMillis()
    }

    private fun emitUiEvent(message: String) {
        viewModelScope.launch { _uiEvent.emit(message) }
    }
}