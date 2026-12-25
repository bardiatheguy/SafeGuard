package com.bardject.safeguard.ui.settings.defaults

import android.app.Application
import android.util.Patterns
import androidx.core.content.edit
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.data.SiteMatcher
import com.bardject.safeguard.ui.common.BasePrefsViewModel

class SettingsBlockingDefaultsViewModel(application: Application) : BasePrefsViewModel(application) {
    val defaultDays get() = prefs.getInt(Constants.Keys.DEFAULT_LOCK_DAYS, 0)
    val defaultHours get() = prefs.getInt(Constants.Keys.DEFAULT_LOCK_HOURS, 1)
    val defaultMinutes get() = prefs.getInt(Constants.Keys.DEFAULT_LOCK_MINUTES, 0)
    val customBlockMessage get() = prefs.getString(Constants.Keys.CUSTOM_BLOCK_MESSAGE, "").orEmpty()
    val bypassSeconds get() = prefs.getInt(Constants.Keys.BYPASS_SECONDS, Constants.Defaults.BYPASS_SECONDS)
    val customSafeUrl get() = prefs.getString(Constants.Keys.CUSTOM_SAFE_URL, "").orEmpty()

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

    fun saveSafeUrl(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            prefs.edit { remove(Constants.Keys.CUSTOM_SAFE_URL) }
            emitUiEvent(str(R.string.toast_safe_url_saved))
            return true
        }

        val url = if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true))
            trimmed
        else
            "https://$trimmed"
        if (!Patterns.WEB_URL.matcher(url).matches()) {
            emitUiEvent(str(R.string.toast_safe_url_invalid))
            return false
        }

        val blockedSites = prefs.getStringSet(Constants.Keys.BLOCKED_SITES, emptySet()).orEmpty()
        if (SiteMatcher(blockedSites).find(url.lowercase()) != null) {
            emitUiEvent(str(R.string.toast_safe_url_blocked))
            return false
        }

        prefs.edit { putString(Constants.Keys.CUSTOM_SAFE_URL, url) }
        emitUiEvent(str(R.string.toast_safe_url_saved))
        return true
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