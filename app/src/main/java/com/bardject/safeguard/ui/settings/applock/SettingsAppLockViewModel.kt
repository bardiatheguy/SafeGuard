package com.bardject.safeguard.ui.settings.applock

import android.app.Application
import com.bardject.safeguard.R
import com.bardject.safeguard.data.AppLockManager
import com.bardject.safeguard.ui.applock.AppLockType
import com.bardject.safeguard.ui.common.BasePrefsViewModel
import com.bardject.safeguard.ui.common.appLockPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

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
    var pendingLockType: AppLockType? = null

    init {
        refresh()
    }

    fun refresh() {
        _lockType.value = AppLockManager.getType(lockPrefs)
        _isBiometricEnabled.value = AppLockManager.isBiometricEnabled(lockPrefs)
        _isScreenshotBlockEnabled.value = AppLockManager.isScreenshotBlockEnabled(lockPrefs)
        _isAutoUnlockEnabled.value = AppLockManager.isAutoUnlockEnabled(lockPrefs)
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
}