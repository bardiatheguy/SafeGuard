package com.bardject.safeguard.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.edit
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.ui.locks.CustomLock
import kotlin.time.Duration.Companion.hours

class TimeCheatReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_TIME_CHANGED && intent.action != Intent.ACTION_DATE_CHANGED)
            return
        val prefs = context.getSharedPreferences(Constants.Prefs.BLOCKER, Context.MODE_PRIVATE)
        val currentTime = System.currentTimeMillis()
        val lockKeys = mutableListOf(
            Constants.Keys.LIST_LOCK_END,
            Constants.Keys.SETTINGS_LOCK_END,
            Constants.Keys.TEMP_TELEGRAM_LOCK_END,
            Constants.Keys.TEMP_REDDIT_LOCK_END,
            Constants.Keys.TEMP_TWITTER_LOCK_END
        )
        val customLocksJson = prefs.getString(Constants.Keys.CUSTOM_PLATFORM_LOCKS, "") ?: ""
        CustomLock.listFromJson(customLocksJson).forEach { lock -> lockKeys.add(lock.prefKey) }
        var cheatDetected = false
        prefs.edit(commit = true) {
            for (key in lockKeys) {
                val endTime = prefs.getLong(key, 0L)
                if (endTime > 0L) {
                    putLong(key, currentTime + 24.hours.inWholeMilliseconds)
                    cheatDetected = true
                }
            }
        }
        if (cheatDetected) {
            Toast.makeText(
                context,
                context.getString(R.string.toast_time_tampering),
                Toast.LENGTH_LONG
            ).show()
        }
    }
}