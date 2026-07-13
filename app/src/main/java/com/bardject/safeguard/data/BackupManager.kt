package com.bardject.safeguard.data

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.bardject.safeguard.Constants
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

        return root.toString(2)
    }

    fun restoreFromJson(json: String, prefs: SharedPreferences): Boolean {
        return try {
            val root = JSONObject(json)

            prefs.edit {
                root.optJSONArray(KEY_BLOCKED_SITES)?.let { array ->
                    val sites = mutableSetOf<String>()
                    for (i in 0 until array.length()) sites.add(array.getString(i))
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
                    val apps = mutableSetOf<String>()
                    for (i in 0 until array.length()) apps.add(array.getString(i))
                    putStringSet(Constants.Keys.CUSTOM_PERM_APPS, apps)
                }

                val locksJson = root.optString(KEY_CUSTOM_PLATFORM_LOCKS, "")
                if (locksJson.isNotEmpty())
                    putString(Constants.Keys.CUSTOM_PLATFORM_LOCKS, locksJson)

                if (root.has(KEY_THEME_MODE))
                    putInt(Constants.Keys.THEME_MODE, root.getInt(KEY_THEME_MODE))
            }
            true
        }
        catch (e: Exception) {
            Log.e(TAG, "Failed to restore backup", e)
            false
        }
    }
}