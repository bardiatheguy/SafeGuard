package com.bardject.safeguard.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.database.ContentObserver
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.WindowManager
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.data.GuardScreenManager
import com.bardject.safeguard.databinding.OverlayGuardBinding
import com.bardject.safeguard.receiver.MyDeviceAdminReceiver
import com.bardject.safeguard.ui.common.blockerPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class AccessibilityGuardService : Service() {

    companion object {
        private const val CHANNEL_ID = "accessibility_guard_channel"
        private const val NOTIFICATION_ID = 7421
        private val GRACE_PERIOD = 4.seconds
        private val POLL_INTERVAL = 500.milliseconds

        fun start(context: Context) = ContextCompat.startForegroundService(context, Intent(context, AccessibilityGuardService::class.java))
    }

    private enum class Guard(
        @param:StringRes val titleRes: Int,
        @param:StringRes val descRes: Int,
        @param:StringRes val buttonRes: Int,
        val screenKey: String
    ) {
        ACCESSIBILITY(R.string.guard_overlay_title, R.string.guard_overlay_desc, R.string.guard_btn_open_accessibility, Constants.Keys.GUARD_SCREEN_ACCESSIBILITY),
        DEVICE_ADMIN(R.string.guard_admin_overlay_title, R.string.guard_admin_overlay_desc, R.string.guard_btn_open_admin, Constants.Keys.GUARD_SCREEN_ADMIN),
        OVERLAY_PERMISSION(R.string.guard_permission_overlay_title, R.string.guard_permission_overlay_desc, R.string.guard_btn_open_overlay_permission, Constants.Keys.GUARD_SCREEN_OVERLAY),
        USAGE_ACCESS(R.string.guard_usage_overlay_title, R.string.guard_usage_overlay_desc, R.string.guard_btn_open_usage, Constants.Keys.GUARD_SCREEN_USAGE)
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var prefs: SharedPreferences
    private lateinit var dpm: DevicePolicyManager
    private lateinit var adminComponent: ComponentName
    private lateinit var windowManager: WindowManager
    private var overlayBinding: OverlayGuardBinding? = null
    private var overlayManager: WindowManager? = null
    private var activeGuard: Guard? = null
    private var graceJob: Job? = null
    private var contentObserver: ContentObserver? = null

    override fun onCreate() {
        super.onCreate()
        prefs = blockerPrefs()
        dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
        adminComponent = ComponentName(this, MyDeviceAdminReceiver::class.java)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        startForeground(NOTIFICATION_ID, buildNotification())

        contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = evaluateState()
        }
        contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), false, contentObserver!!
        )

        watchSettingsLock()
    }

    override fun onBind(intent: Intent?): IBinder? = null



    private fun watchSettingsLock() {
        serviceScope.launch {
            while (isSettingsLockActive()) {
                evaluateState()
                delay(POLL_INTERVAL)
            }
            stopSelf()
        }
    }

    private fun evaluateState() {
        GuardScreenManager.recordArmedScreen(this, prefs)
        val violation = findViolation()
        val inAllowedScreen = violation != null && isInAllowedScreen(violation)
        if (violation != activeGuard || inAllowedScreen)
            removeOverlay()
        if (violation != null && !inAllowedScreen && graceJob == null)
            showOverlay(violation)
    }

    private fun isInAllowedScreen(guard: Guard): Boolean =
        GuardScreenManager.isInAllowedScreen(this, prefs, guard.screenKey)

    private fun needsGrace(guard: Guard): Boolean {
        return !GuardScreenManager.hasUsageAccess(this) && (MyAccessibilityService.overlayWindowManager == null || !prefs.contains(guard.screenKey))
    }

    private fun findViolation(): Guard? {
        if (!isSettingsLockActive())
            return null

        val accessibilityEnabled = isAccessibilityServiceEnabled()
        val overlayEnabled = Settings.canDrawOverlays(this)
        val usageEnabled = GuardScreenManager.hasUsageAccess(this)
        val watchAccessibility = rememberEnabled(Constants.Keys.GUARD_WATCH_ACCESSIBILITY, accessibilityEnabled)
        val watchOverlay = rememberEnabled(Constants.Keys.GUARD_WATCH_OVERLAY, overlayEnabled)
        val watchUsage = rememberEnabled(Constants.Keys.GUARD_WATCH_USAGE, usageEnabled)

        return when {
            watchAccessibility && !accessibilityEnabled -> Guard.ACCESSIBILITY
            isUninstallLockEnabled() && !dpm.isAdminActive(adminComponent) -> Guard.DEVICE_ADMIN
            watchOverlay && !overlayEnabled && !isAdminFlowActive() -> Guard.OVERLAY_PERMISSION
            watchUsage && !usageEnabled -> Guard.USAGE_ACCESS
            else -> null
        }
    }

    private fun rememberEnabled(key: String, isEnabled: Boolean): Boolean {
        if (isEnabled && !prefs.getBoolean(key, false))
            prefs.edit { putBoolean(key, true) }
        return isEnabled || prefs.getBoolean(key, false)
    }

    private fun isSettingsLockActive(): Boolean =
        prefs.getLong(Constants.Keys.SETTINGS_LOCK_END, 0L) > System.currentTimeMillis()

    private fun isUninstallLockEnabled(): Boolean =
        prefs.getBoolean(Constants.Keys.UNINSTALL_LOCK_ENABLED, false)

    private fun isAdminFlowActive(): Boolean =
        prefs.getLong(Constants.Keys.GUARD_ADMIN_FLOW_END, 0L) > System.currentTimeMillis()

    private fun isAccessibilityServiceEnabled(): Boolean {
        val service = "$packageName/${MyAccessibilityService::class.java.canonicalName}"
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return enabled?.contains(service, ignoreCase = true) == true
    }

    private fun showOverlay(guard: Guard) {
        if (overlayBinding != null)
            return

        val canDraw = Settings.canDrawOverlays(this)
        val manager = if (canDraw) windowManager else MyAccessibilityService.overlayWindowManager
        if (manager == null)
            return

        val binding = OverlayGuardBinding.inflate(LayoutInflater.from(ContextThemeWrapper(this, R.style.Theme_PersonalSiteBlocker)))
        overlayBinding = binding
        overlayManager = manager
        activeGuard = guard

        binding.tvGuardTitle.setText(guard.titleRes)
        binding.tvGuardDesc.setText(guard.descRes)
        binding.btnGuardAction.setText(guard.buttonRes)
        binding.btnGuardAction.setOnClickListener {
            GuardScreenManager.arm(guard.screenKey)
            startActivity(buildActionIntent(guard))
            if (needsGrace(guard))
                startGracePeriod()
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (canDraw) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }

        if (runCatching { manager.addView(binding.root, params) }.isFailure)
            removeOverlay()
    }

    private fun buildActionIntent(guard: Guard): Intent {
        val intent = when (guard) {
            Guard.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            Guard.DEVICE_ADMIN -> Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_explanation))
            }
            Guard.OVERLAY_PERMISSION -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                data = "package:$packageName".toUri()
            }
            Guard.USAGE_ACCESS -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        }
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun removeOverlay() {
        overlayBinding?.let { runCatching { overlayManager?.removeView(it.root) } }
        overlayBinding = null
        overlayManager = null
        activeGuard = null
    }

    private fun startGracePeriod() {
        removeOverlay()
        graceJob?.cancel()
        graceJob = serviceScope.launch {
            delay(GRACE_PERIOD)
            graceJob = null
            evaluateState()
        }
    }

    private fun buildNotification(): android.app.Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, getString(R.string.guard_notification_channel), NotificationManager.IMPORTANCE_MIN))
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.guard_notification_title))
            .setSmallIcon(R.drawable.ic_locks)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        contentObserver?.let { contentResolver.unregisterContentObserver(it) }
        removeOverlay()
        serviceScope.cancel()
    }
}