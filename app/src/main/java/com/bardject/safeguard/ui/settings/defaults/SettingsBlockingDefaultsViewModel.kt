package com.bardject.safeguard.ui.settings.defaults

import android.app.Application
import androidx.core.content.edit
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.ui.common.BasePrefsViewModel

class SettingsBlockingDefaultsViewModel(application: Application) : BasePrefsViewModel(application) {
    val defaultDays get() = prefs.getInt(Constants.Keys.DEFAULT_LOCK_DAYS, 0)
    val defaultHours get() = prefs.getInt(Constants.Keys.DEFAULT_LOCK_HOURS, 1)
    val defaultMinutes get() = prefs.getInt(Constants.Keys.DEFAULT_LOCK_MINUTES, 0)
    val customBlockMessage get() = prefs.getString(Constants.Keys.CUSTOM_BLOCK_MESSAGE, "").orEmpty()
    val bypassSeconds get() = prefs.getInt(Constants.Keys.BYPASS_SECONDS, Constants.Defaults.BYPASS_SECONDS)

    fun setDefaultDuration(days: Int, hours: Int, minutes: Int) {
        prefs.edit {
            putInt(Constants.Keys.DEFAULT_LOCK_DAYS, days)
            putInt(Constants.Keys.DEFAULT_LOCK_HOURS, hours)
            putInt(Constants.Keys.DEFAULT_LOCK_MINUTES, minutes)
        }
        emitUiEvent(str(R.string.toast_default_timer_saved))
    }

    fun saveBlockMessage(message: String) {
        prefs.edit { putString(Constants.Keys.CUSTOM_BLOCK_MESSAGE, message.trim()) }
        emitUiEvent(str(R.string.toast_block_message_saved))
    }

    fun setBypassSeconds(seconds: Int) {
        if (isListLockActive()) {
            emitUiEvent(str(R.string.toast_list_lock_restricts_change))
            return
        }
        prefs.edit { putInt(Constants.Keys.BYPASS_SECONDS, seconds) }
        emitUiEvent(str(R.string.toast_bypass_duration_saved))
    }
}