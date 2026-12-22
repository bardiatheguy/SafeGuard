package com.bardject.safeguard.ui.locks

import android.app.Application
import androidx.core.content.edit
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.data.GuardScreenManager
import com.bardject.safeguard.ui.common.BasePrefsViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class LocksViewModel(application: Application) : BasePrefsViewModel(application) {
    private val _isTelegramBlockerActive = MutableStateFlow(false)
    val isTelegramBlockerActive = _isTelegramBlockerActive.asStateFlow()
    private val _customLocks = MutableStateFlow<List<CustomLock>>(emptyList())
    val customLocks = _customLocks.asStateFlow()
    private val _removedDefaults = MutableStateFlow<Set<String>>(emptySet())
    val removedDefaults = _removedDefaults.asStateFlow()
    val bypassSeconds get() = prefs.getInt(Constants.Keys.BYPASS_SECONDS, Constants.Defaults.BYPASS_SECONDS)

    init {
        refreshStates()
    }

    fun refreshStates() {
        _isTelegramBlockerActive.value = prefs.getBoolean(Constants.Keys.TELEGRAM_BLOCKER_ACTIVE, false)
        _removedDefaults.value = prefs.getStringSet(Constants.Keys.REMOVED_DEFAULT_LOCKS, emptySet()).orEmpty()
        loadCustomLocks()
    }

    fun toggleTelegramBlocker() {
        val currentState = _isTelegramBlockerActive.value

        if (currentState && isListLockActive()) {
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

    fun checkAndBlockIfListLocked(): Boolean {
        if (isListLockActive()) {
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

    fun loadCustomLocks() {
        val json = prefs.getString(Constants.Keys.CUSTOM_PLATFORM_LOCKS, "") ?: ""
        _customLocks.value = CustomLock.listFromJson(json)
    }

    fun addCustomLock(name: String, packageName: String) {
        val newLock = CustomLock(
            id = UUID.randomUUID().toString(),
            name = name,
            packageName = packageName
        )
        val updated = _customLocks.value + newLock
        _customLocks.value = updated
        prefs.edit { putString(Constants.Keys.CUSTOM_PLATFORM_LOCKS, CustomLock.listToJson(updated)) }
        emitUiEvent(str(R.string.toast_custom_lock_added, name))
    }

    fun removeCustomLock(lock: CustomLock) {
        if (getLockEndTime(lock.prefKey) > System.currentTimeMillis()) {
            emitUiEvent(str(R.string.toast_cannot_remove_timer_active))
            return
        }
        val updated = _customLocks.value.filter { it.id != lock.id }
        _customLocks.value = updated
        prefs.edit {
            putString(Constants.Keys.CUSTOM_PLATFORM_LOCKS, CustomLock.listToJson(updated))
            remove(lock.prefKey)
        }
        emitUiEvent(str(R.string.toast_custom_lock_removed, lock.name))
    }

    fun removeDefaultLock(prefKey: String, name: String) {
        if (getLockEndTime(prefKey) > System.currentTimeMillis()) {
            emitUiEvent(str(R.string.toast_cannot_remove_timer_active))
            return
        }
        val updated = _removedDefaults.value + prefKey
        _removedDefaults.value = updated
        prefs.edit {
            putStringSet(Constants.Keys.REMOVED_DEFAULT_LOCKS, updated)
            remove(prefKey)
        }
        emitUiEvent(str(R.string.toast_custom_lock_removed, name))
    }

    fun setUninstallLockEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(Constants.Keys.UNINSTALL_LOCK_ENABLED, enabled) }
    }

    fun startAdminFlow() {
        GuardScreenManager.arm(Constants.Keys.GUARD_SCREEN_ADMIN)
        prefs.edit { putLong(Constants.Keys.GUARD_ADMIN_FLOW_END, System.currentTimeMillis() + 2.minutes.inWholeMilliseconds) }
    }

    fun endAdminFlow() {
        prefs.edit { putLong(Constants.Keys.GUARD_ADMIN_FLOW_END, System.currentTimeMillis() + 3.seconds.inWholeMilliseconds) }
    }
}