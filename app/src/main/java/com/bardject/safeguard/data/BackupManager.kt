package com.bardject.safeguard.data

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.bardject.safeguard.Constants
import com.bardject.safeguard.ui.locks.CustomLock
import com.bardject.safeguard.ui.settings.ThemeMode
import org.json.JSONArray
import org.json.JSONObject

object BackupManager {
    private const val TAG = "BackupManager"
    private const val VERSION = 1
    private const val KEY_VERSION = "version"
    private const val KEY_TIMESTAMP = "timestamp"
    private const val KEY_BLOCKED_SITES = "blocked_sites"
    private const val KEY_APP_BLOCKER_ACTIVE = "app_blocker_active"
    private const val KEY_TELEGRAM_BLOCKER_ACTIVE = "telegram_blocker_active"
    private const val KEY_CUSTOM_TEMP_APPS = "custom_temp_apps"
    private const val KEY_CUSTOM_PERM_APPS = "custom_perm_apps"
    private const val KEY_CUSTOM_PLATFORM_LOCKS = "custom_platform_locks"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_DEFAULT_LOCK_DAYS = "default_lock_days"
    private const val KEY_DEFAULT_LOCK_HOURS = "default_lock_hours"
    private const val KEY_DEFAULT_LOCK_MINUTES = "default_lock_minutes"
    private const val KEY_BYPASS_SECONDS = "bypass_seconds"
    private const val KEY_CUSTOM_BLOCK_MESSAGE = "custom_block_message"
    private const val KEY_CUSTOM_SAFE_URL = "custom_safe_url"
    private const val KEY_REMOVED_DEFAULT_LOCKS = "removed_default_locks"

    private val DEFAULT_LOCK_KEYS = setOf(
        Constants.Keys.TEMP_TELEGRAM_LOCK_END,
        Constants.Keys.TEMP_REDDIT_LOCK_END,
        Constants.Keys.TEMP_TWITTER_LOCK_END
    )

    fun createBackupJson(prefs: SharedPreferences): String {
        val root = JSONObject()

        root.put(KEY_VERSION, VERSION)

        root.put(KEY_TIMESTAMP, System.currentTimeMillis())

        val sitesArray = JSONArray()
        prefs.getStringSet(Constants.Keys.BLOCKED_SITES, emptySet())?.forEach { sitesArray.put(it) }
        root.put(KEY_BLOCKED_SITES, sitesArray)

        root.put(KEY_APP_BLOCKER_ACTIVE, prefs.getBoolean(Constants.Keys.APP_BLOCKER_ACTIVE, false))

        root.put(KEY_TELEGRAM_BLOCKER_ACTIVE, prefs.getBoolean(Constants.Keys.TELEGRAM_BLOCKER_ACTIVE, false))

        val tempAppsArray = JSONArray()
        prefs.getStringSet(Constants.Keys.CUSTOM_TEMP_APPS, emptySet())?.forEach { tempAppsArray.put(it) }
        root.put(KEY_CUSTOM_TEMP_APPS, tempAppsArray)

        val permAppsArray = JSONArray()
        prefs.getStringSet(Constants.Keys.CUSTOM_PERM_APPS, emptySet())?.forEach { permAppsArray.put(it) }
        root.put(KEY_CUSTOM_PERM_APPS, permAppsArray)

        root.put(KEY_CUSTOM_PLATFORM_LOCKS, prefs.getString(Constants.Keys.CUSTOM_PLATFORM_LOCKS, "") ?: "")

        root.put(KEY_THEME_MODE, prefs.getInt(Constants.Keys.THEME_MODE, ThemeMode.SYSTEM_DEFAULT.ordinal))

        root.put(KEY_DEFAULT_LOCK_DAYS, prefs.getInt(Constants.Keys.DEFAULT_LOCK_DAYS, 0))

        root.put(KEY_DEFAULT_LOCK_HOURS, prefs.getInt(Constants.Keys.DEFAULT_LOCK_HOURS, 1))

        root.put(KEY_DEFAULT_LOCK_MINUTES, prefs.getInt(Constants.Keys.DEFAULT_LOCK_MINUTES, 0))

        root.put(KEY_BYPASS_SECONDS, prefs.getInt(Constants.Keys.BYPASS_SECONDS, Constants.Defaults.BYPASS_SECONDS))

        root.put(KEY_CUSTOM_BLOCK_MESSAGE, prefs.getString(Constants.Keys.CUSTOM_BLOCK_MESSAGE, "").orEmpty())

        root.put(KEY_CUSTOM_SAFE_URL, prefs.getString(Constants.Keys.CUSTOM_SAFE_URL, "").orEmpty())

        val removedArray = JSONArray()
        prefs.getStringSet(Constants.Keys.REMOVED_DEFAULT_LOCKS, emptySet())?.forEach { removedArray.put(it) }
        root.put(KEY_REMOVED_DEFAULT_LOCKS, removedArray)

        return root.toString(2)
    }

    fun restoreFromJson(json: String, prefs: SharedPreferences): Boolean {
        return try {
            val root = JSONObject(json)

            prefs.edit {
                root.optJSONArray(KEY_BLOCKED_SITES)?.let { array ->
                    val sites = mutableSetOf<String>()
                    for (i in 0 until array.length()) {
                        val site = SiteMatcher.normalize(array.getString(i))
                        if (SiteMatcher.isWebsite(site))
                            sites.add(site)
                    }
                    putStringSet(Constants.Keys.BLOCKED_SITES, sites)
                }

                if (root.has(KEY_APP_BLOCKER_ACTIVE))
                    putBoolean(Constants.Keys.APP_BLOCKER_ACTIVE, root.getBoolean(KEY_APP_BLOCKER_ACTIVE))

                if (root.has(KEY_TELEGRAM_BLOCKER_ACTIVE))
                    putBoolean(Constants.Keys.TELEGRAM_BLOCKER_ACTIVE, root.getBoolean(KEY_TELEGRAM_BLOCKER_ACTIVE))

                root.optJSONArray(KEY_CUSTOM_TEMP_APPS)?.let { array ->
                    val apps = mutableSetOf<String>()
                    for (i in 0 until array.length()) apps.add(array.getString(i))
                    putStringSet(Constants.Keys.CUSTOM_TEMP_APPS, apps)
                }

                root.optJSONArray(KEY_CUSTOM_PERM_APPS)?.let { array ->
                    val apps = prefs.getStringSet(Constants.Keys.CUSTOM_PERM_APPS, emptySet()).orEmpty().toMutableSet()
                    for (i in 0 until array.length()) apps.add(array.getString(i))
                    putStringSet(Constants.Keys.CUSTOM_PERM_APPS, apps)
                }

                val locksJson = root.optString(KEY_CUSTOM_PLATFORM_LOCKS, "")
                if (locksJson.isNotEmpty()) {
                    val restored = CustomLock.listFromJson(locksJson)
                    val running = CustomLock.listFromJson(prefs.getString(Constants.Keys.CUSTOM_PLATFORM_LOCKS, "").orEmpty())
                        .filter { lock -> prefs.getLong(lock.prefKey, 0L) > System.currentTimeMillis() && restored.none { it.id == lock.id } }
                    putString(Constants.Keys.CUSTOM_PLATFORM_LOCKS, CustomLock.listToJson(restored + running))
                }

                if (root.has(KEY_THEME_MODE))
                    putInt(Constants.Keys.THEME_MODE, root.getInt(KEY_THEME_MODE))

                if (root.has(KEY_DEFAULT_LOCK_DAYS))
                    putInt(Constants.Keys.DEFAULT_LOCK_DAYS, root.getInt(KEY_DEFAULT_LOCK_DAYS).coerceIn(0, 30))

                if (root.has(KEY_DEFAULT_LOCK_HOURS))
                    putInt(Constants.Keys.DEFAULT_LOCK_HOURS, root.getInt(KEY_DEFAULT_LOCK_HOURS).coerceIn(0, 23))

                if (root.has(KEY_DEFAULT_LOCK_MINUTES))
                    putInt(Constants.Keys.DEFAULT_LOCK_MINUTES, root.getInt(KEY_DEFAULT_LOCK_MINUTES).coerceIn(0, 59))

                if (root.has(KEY_BYPASS_SECONDS))
                    putInt(Constants.Keys.BYPASS_SECONDS, root.getInt(KEY_BYPASS_SECONDS).coerceIn(Constants.Defaults.BYPASS_SECONDS_MIN, Constants.Defaults.BYPASS_SECONDS_MAX))

                if (root.has(KEY_CUSTOM_BLOCK_MESSAGE))
                    putString(Constants.Keys.CUSTOM_BLOCK_MESSAGE, root.getString(KEY_CUSTOM_BLOCK_MESSAGE).trim())

                if (root.has(KEY_CUSTOM_SAFE_URL))
                    putString(Constants.Keys.CUSTOM_SAFE_URL, root.getString(KEY_CUSTOM_SAFE_URL).trim())

                root.optJSONArray(KEY_REMOVED_DEFAULT_LOCKS)?.let { array ->
                    val removed = mutableSetOf<String>()
                    for (i in 0 until array.length()) {
                        val key = array.getString(i)
                        if (key in DEFAULT_LOCK_KEYS && prefs.getLong(key, 0L) <= System.currentTimeMillis())
                            removed.add(key)
                    }
                    putStringSet(Constants.Keys.REMOVED_DEFAULT_LOCKS, removed)
                }
            }
            true
        }
        catch (e: Exception) {
            Log.e(TAG, "Failed to restore backup", e)
            false
        }
    }
}