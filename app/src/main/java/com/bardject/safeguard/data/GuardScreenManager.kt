package com.bardject.safeguard.data

import android.Manifest
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.edit
import androidx.core.net.toUri
import com.bardject.safeguard.Constants
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

object GuardScreenManager {
    private const val OP_USAGE_STATS = "android:get_usage_stats"
    private val HISTORY = 10.minutes.inWholeMilliseconds
    private val AHEAD = 1.minutes.inWholeMilliseconds
    private val LEARN_TIME = 5.seconds.inWholeMilliseconds
    private val CHAIN_GAP = 1.5.seconds.inWholeMilliseconds

    @Volatile
    private var currentScreen = ""

    @Volatile
    private var previousScreen = ""

    @Volatile
    private var armedKey: String? = null

    @Volatile
    private var armedAt = 0L

    fun onScreenChanged(packageName: String, className: String) {
        if (className.isEmpty() || className.startsWith("android."))
            return

        val screen = "$packageName/$className"
        if (screen == currentScreen)
            return

        previousScreen = currentScreen
        currentScreen = screen
    }

    fun reset() {
        currentScreen = ""
        previousScreen = ""
    }

    @Suppress("DEPRECATION")
    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(OP_USAGE_STATS, Process.myUid(), context.packageName)
        return if (mode == AppOpsManager.MODE_DEFAULT)
            context.checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        else
            mode == AppOpsManager.MODE_ALLOWED
    }

    fun arm(key: String) {
        armedKey = key
        armedAt = System.currentTimeMillis()
    }

    fun recordArmedScreen(context: Context, prefs: SharedPreferences) {
        val key = armedKey ?: return
        val age = System.currentTimeMillis() - armedAt
        if (age > HISTORY) {
            armedKey = null
            return
        }
        if (!hasUsageAccess(context))
            return

        val pages = learnPages(context, key) ?: return
        if (pages != prefs.getString(key, null))
            prefs.edit { putString(key, pages) }
        if (age > LEARN_TIME)
            armedKey = null
    }

    fun isInAllowedScreen(context: Context, prefs: SharedPreferences, key: String): Boolean {
        val pages = prefs.getString(key, null)?.split('\n').orEmpty()
        val (last, previous) = screens(context)
        return last in pages || (previous in pages && packageOf(last) == packageOf(previous))
    }

    private fun learnPages(context: Context, key: String): String? {
        val anchor = anchorScreen(context, key) ?: return null
        val events = resumedEvents(context).filter { !it.second.startsWith("${context.packageName}/") }
        val start = events.indexOfLast { it.second == anchor }
        if (start == -1)
            return null

        var end = start
        while (end + 1 < events.size && events[end + 1].first - events[end].first < CHAIN_GAP)
            end++
        return events.subList(start, end + 1).map { it.second }.distinct().joinToString("\n")
    }

    @Suppress("DEPRECATION")
    private fun anchorScreen(context: Context, key: String): String? {
        val intent = when (key) {
            Constants.Keys.GUARD_SCREEN_ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            Constants.Keys.GUARD_SCREEN_ADMIN -> Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            Constants.Keys.GUARD_SCREEN_OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri())
            else -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        }
        val info = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo ?: return null
        return "${info.packageName}/${info.targetActivity ?: info.name}"
    }

    private fun screens(context: Context): Pair<String, String> {
        if (!hasUsageAccess(context))
            return currentScreen to previousScreen

        var last = ""
        var previous = ""
        for ((_, screen) in resumedEvents(context)) {
            if (screen != last) {
                previous = last
                last = screen
            }
        }
        return last to previous
    }

    @Suppress("DEPRECATION")
    private fun resumedEvents(context: Context): List<Pair<Long, String>> {
        val usageStats = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val events = usageStats.queryEvents(now - HISTORY, now + AHEAD) ?: return emptyList()
        val event = UsageEvents.Event()
        val resumed = mutableListOf<Pair<Long, String>>()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND && event.className != null)
                resumed.add(event.timeStamp to "${event.packageName}/${event.className}")
        }
        return resumed
    }

    private fun packageOf(screen: String) = screen.substringBefore('/')
}