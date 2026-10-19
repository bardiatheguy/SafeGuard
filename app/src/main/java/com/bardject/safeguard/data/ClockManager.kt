package com.bardject.safeguard.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import com.bardject.safeguard.Constants
import com.bardject.safeguard.ui.common.blockerPrefs
import kotlin.math.abs
import kotlin.time.Duration.Companion.minutes

object ClockManager {
    private val TOLERANCE = 1.minutes.inWholeMilliseconds


    private fun bootTime() = System.currentTimeMillis() - SystemClock.elapsedRealtime()

    private fun bootCount(context: Context) =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    private fun isAnchorValid(context: Context): Boolean {
        val count = bootCount(context)
        return count >= 0 && context.blockerPrefs().getInt(Constants.Keys.CLOCK_BOOT_COUNT, -1) == count
    }

    fun saveAnchor(context: Context) {
        context.blockerPrefs().edit(commit = true) {
            putLong(Constants.Keys.CLOCK_BOOT_TIME, bootTime())
            putInt(Constants.Keys.CLOCK_BOOT_COUNT, bootCount(context))
        }
    }

    fun ensureAnchor(context: Context) {
        if (!isAnchorValid(context))
            saveAnchor(context)
    }


    fun measureJump(context: Context): Long {
        if (!isAnchorValid(context))
            return 0L

        val jump = bootTime() - context.blockerPrefs().getLong(Constants.Keys.CLOCK_BOOT_TIME, 0L)
        return if (abs(jump) > TOLERANCE) jump else 0L
    }
}