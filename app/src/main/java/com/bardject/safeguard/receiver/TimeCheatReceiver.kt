package com.bardject.safeguard.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.bardject.safeguard.Constants
import com.bardject.safeguard.data.ClockManager
import com.bardject.safeguard.ui.common.appLockPrefs
import com.bardject.safeguard.ui.common.blockerPrefs
import com.bardject.safeguard.ui.locks.CustomLock
import kotlin.time.Duration.Companion.days

class TimeCheatReceiver : BroadcastReceiver() {

    companion object {
        private val MAX_LOCK_TIME = 31.days.inWholeMilliseconds
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_TIME_CHANGED)
            return

        val jump = ClockManager.measureJump(context)
        if (jump == 0L)
            return
        ClockManager.saveAnchor(context)

        val prefs = context.blockerPrefs()
        val timeBefore = System.currentTimeMillis() - jump
        val lockKeys = mutableListOf(
            Constants.Keys.LIST_LOCK_END,
            Constants.Keys.SETTINGS_LOCK_END,
            Constants.Keys.TEMP_TELEGRAM_LOCK_END,
            Constants.Keys.TEMP_REDDIT_LOCK_END,
            Constants.Keys.TEMP_TWITTER_LOCK_END,
            Constants.Keys.PAUSE_DETECTION_END
        )
        val customLocksJson = prefs.getString(Constants.Keys.CUSTOM_PLATFORM_LOCKS, "") ?: ""
        CustomLock.listFromJson(customLocksJson).forEach { lock -> lockKeys.add(lock.prefKey) }
        prefs.edit(commit = true) {
            for (key in lockKeys) {
                val endTime = prefs.getLong(key, 0L)
                val timeLeft = endTime - timeBefore
                if (timeLeft in 1..MAX_LOCK_TIME) {
                    putLong(key, endTime + jump)
                }
            }
        }
        val lockPrefs = context.appLockPrefs()
        val removeEnd = lockPrefs.getLong(Constants.Keys.APP_LOCK_AUTO_REMOVE_END, 0L)
        if (removeEnd - timeBefore in 1..MAX_LOCK_TIME)
            lockPrefs.edit(commit = true) { putLong(Constants.Keys.APP_LOCK_AUTO_REMOVE_END, removeEnd + jump) }
    }
}