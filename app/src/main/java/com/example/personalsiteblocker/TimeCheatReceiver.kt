package com.example.personalsiteblocker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import kotlin.time.Duration.Companion.hours
import androidx.core.content.edit


class TimeCheatReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences(Constants.Prefs.BLOCKER, Context.MODE_PRIVATE)
        val currentTime = System.currentTimeMillis()
        val lockKeys = listOf(
            Constants.Keys.LIST_LOCK_END,
            Constants.Keys.SETTINGS_LOCK_END,
            Constants.Keys.TEMP_TELEGRAM_LOCK_END,
            Constants.Keys.TEMP_REDDIT_LOCK_END,
            Constants.Keys.TEMP_TWITTER_LOCK_END
        )
        var cheatDetected = false
        prefs.edit {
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