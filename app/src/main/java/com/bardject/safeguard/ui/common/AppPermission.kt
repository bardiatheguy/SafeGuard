package com.bardject.safeguard.ui.common

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.net.toUri
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.data.GuardScreenManager
import com.bardject.safeguard.service.MyAccessibilityService

enum class AppPermission(
    @param:StringRes val titleRes: Int,
    @param:StringRes val descRes: Int,
    @param:DrawableRes val iconRes: Int,
    private val screenKey: String?
) {
    USAGE(R.string.permission_usage, R.string.help_msg_usage, R.drawable.ic_history, Constants.Keys.GUARD_SCREEN_USAGE),
    ACCESSIBILITY(R.string.permission_accessibility, R.string.help_msg_accessibility, R.drawable.ic_warning, Constants.Keys.GUARD_SCREEN_ACCESSIBILITY),
    BATTERY(R.string.permission_battery, R.string.help_msg_battery, R.drawable.ic_battery, null),
    OVERLAY(R.string.permission_overlay, R.string.help_msg_overlay, R.drawable.ic_overlay, Constants.Keys.GUARD_SCREEN_OVERLAY);

    fun isGranted(context: Context): Boolean = when (this) {
        USAGE -> GuardScreenManager.hasUsageAccess(context)
        ACCESSIBILITY -> isAccessibilityServiceEnabled(context)
        BATTERY -> (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
        OVERLAY -> Settings.canDrawOverlays(context)
    }

    fun request(context: Context) {
        screenKey?.let { GuardScreenManager.arm(it) }
        context.startActivity(buildIntent(context))
    }

    @SuppressLint("BatteryLife")
    private fun buildIntent(context: Context): Intent {
        val packageUri = "package:${context.packageName}".toUri()
        return when (this) {
            USAGE -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri)
            OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)
        }
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val service = "${context.packageName}/${MyAccessibilityService::class.java.canonicalName}"
        val enabledServices = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return enabledServices?.contains(service, ignoreCase = true) == true
    }
}