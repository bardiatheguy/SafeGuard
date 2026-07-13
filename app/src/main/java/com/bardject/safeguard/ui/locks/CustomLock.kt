package com.bardject.safeguard.ui.locks

import android.util.Log
import com.bardject.safeguard.Constants
import org.json.JSONArray
import org.json.JSONObject

data class CustomLock(
    val id: String,
    val name: String,
    val packageName: String
) {
    val prefKey: String get() = "${Constants.Keys.CUSTOM_LOCK_PREF_PREFIX}$id"

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("packageName", packageName)
    }

    companion object {
        private const val TAG = "CustomLock"

        fun fromJson(json: JSONObject) = CustomLock(
            id = json.getString("id"),
            name = json.getString("name"),
            packageName = json.getString("packageName")
        )

        fun listFromJson(jsonString: String): List<CustomLock> {
            if (jsonString.isEmpty()) return emptyList()
            return try {
                val array = JSONArray(jsonString)
                (0 until array.length()).map { fromJson(array.getJSONObject(it)) }
            }
            catch (e: Exception) {
                Log.e(TAG, "Failed to parse platform locks JSON", e)
                emptyList()
            }
        }

        fun listToJson(locks: List<CustomLock>): String {
            val array = JSONArray()
            locks.forEach { array.put(it.toJson()) }
            return array.toString()
        }
    }
}