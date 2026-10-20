package com.bardject.safeguard.ui.settings.applock

import android.app.Application
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.bardject.safeguard.R
import com.bardject.safeguard.data.AppLockManager
import com.bardject.safeguard.ui.applock.AppLockType
import com.bardject.safeguard.ui.common.BasePrefsViewModel
import com.bardject.safeguard.ui.common.appLockPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SettingsAppLockViewModel(application: Application) : BasePrefsViewModel(application) {
    private val lockPrefs = application.appLockPrefs()
    private val _lockType = MutableStateFlow(AppLockType.NONE)
    val lockType = _lockType.asStateFlow()
    private val _isBiometricEnabled = MutableStateFlow(false)
    val isBiometricEnabled = _isBiometricEnabled.asStateFlow()
    private val _isScreenshotBlockEnabled = MutableStateFlow(false)
    val isScreenshotBlockEnabled = _isScreenshotBlockEnabled.asStateFlow()
    private val _isAutoUnlockEnabled = MutableStateFlow(false)
    val isAutoUnlockEnabled = _isAutoUnlockEnabled.asStateFlow()
    private val _recoveryKeys = MutableStateFlow<List<String>>(emptyList())
    val recoveryKeys = _recoveryKeys.asStateFlow()
    private val _autoRemoveEnd = MutableStateFlow(0L)
    val autoRemoveEnd = _autoRemoveEnd.asStateFlow()
    private val _lockDelayMinutes = MutableStateFlow(0)
    val lockDelayMinutes = _lockDelayMinutes.asStateFlow()
    var pendingAutoRemove = false
    var pendingRegenerate = false
    var pendingLockType: AppLockType? = null

    init {
        refresh()
    }

    fun refresh() {
        AppLockManager.removeIfExpired(lockPrefs)
        _lockType.value = AppLockManager.getType(lockPrefs)
        _isBiometricEnabled.value = AppLockManager.isBiometricEnabled(lockPrefs)
        _isScreenshotBlockEnabled.value = AppLockManager.isScreenshotBlockEnabled(lockPrefs)
        _isAutoUnlockEnabled.value = AppLockManager.isAutoUnlockEnabled(lockPrefs)
        _recoveryKeys.value = AppLockManager.getRecoveryKeys(lockPrefs)
        _autoRemoveEnd.value = AppLockManager.getAutoRemoveEnd(lockPrefs)
        _lockDelayMinutes.value = AppLockManager.getLockDelayMinutes(lockPrefs)
    }

    fun disableLock() {
        AppLockManager.clear(lockPrefs)
        refresh()
        emitUiEvent(str(R.string.toast_app_lock_disabled))
    }

    fun setBiometricEnabled(enabled: Boolean) {
        AppLockManager.setBiometricEnabled(lockPrefs, enabled)
        _isBiometricEnabled.value = enabled
    }

    fun setScreenshotBlockEnabled(enabled: Boolean) {
        AppLockManager.setScreenshotBlockEnabled(lockPrefs, enabled)
        _isScreenshotBlockEnabled.value = enabled
    }

    fun setAutoUnlockEnabled(enabled: Boolean) {
        AppLockManager.setAutoUnlockEnabled(lockPrefs, enabled)
        _isAutoUnlockEnabled.value = enabled
    }

    fun canEnableBiometric(): Boolean {
        if (!AppLockManager.canUseBiometric(getApplication())) {
            emitUiEvent(str(R.string.toast_biometric_unavailable))
            return false
        }
        return true
    }

    fun regenerateRecoveryKeys() {
        if (AppLockManager.getType(lockPrefs) == AppLockType.NONE)
            return
        _recoveryKeys.value = AppLockManager.generateRecoveryKeys(lockPrefs)
        emitUiEvent(str(R.string.toast_recovery_keys_regenerated))
    }

    fun startAutoRemove(durationMillis: Long) {
        if (AppLockManager.getType(lockPrefs) == AppLockType.NONE)
            return
        AppLockManager.setAutoRemove(lockPrefs, durationMillis)
        refresh()
        emitUiEvent(str(R.string.toast_auto_remove_started))
    }

    fun stopAutoRemove() {
        AppLockManager.cancelAutoRemove(lockPrefs)
        refresh()
    }

    fun saveRecoveryKeys(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val keys = _recoveryKeys.value.mapIndexed { index, key -> "${index + 1}. $key" }
                val text = str(R.string.recovery_file_header) + "\n\n" + keys.joinToString("\n")
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(text.toByteArray())
                }
                emitUiEvent(str(R.string.toast_recovery_keys_saved))
            }
            catch (_: Exception) {
                emitUiEvent(str(R.string.toast_save_failed))
            }
        }
    }

    fun setLockDelayMinutes(minutes: Int) {
        AppLockManager.setLockDelayMinutes(lockPrefs, minutes)
        _lockDelayMinutes.value = minutes
    }
}