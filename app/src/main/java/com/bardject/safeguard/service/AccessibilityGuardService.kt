/**
 * TODO(samsung-olaf): temporary workaround, remove once Samsung fixes the delay.
 *
 * Samsung's Freecess/OLAF (restrictJobsByOlaf, reason=ACT_START) appears to hold back
 * accessibility events from Settings for ~1.5s after an activity starts. That window lets
 * the accessibility service or device admin be disabled before the settings lock reacts.
 * While a settings lock is running, this service watches both outside the accessibility
 * event pipeline and covers the screen until they are re-enabled.
 */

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
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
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
        @param:StringRes val buttonRes: Int
    ) {
        ACCESSIBILITY(R.string.guard_overlay_title, R.string.guard_overlay_desc, R.string.guard_btn_open_accessibility),
        DEVICE_ADMIN(R.string.guard_admin_overlay_title, R.string.guard_admin_overlay_desc, R.string.guard_btn_open_admin)
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var prefs: SharedPreferences
    private lateinit var dpm: DevicePolicyManager
    private lateinit var adminComponent: ComponentName
    private lateinit var windowManager: WindowManager
    private var overlayBinding: OverlayGuardBinding? = null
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
        val violation = findViolation()
        if (violation != activeGuard)
            removeOverlay()
        if (violation != null && graceJob == null)
            showOverlay(violation)
    }


    private fun findViolation(): Guard? = when {
        !isSettingsLockActive() -> null
        !isAccessibilityServiceEnabled() -> Guard.ACCESSIBILITY
        isUninstallLockEnabled() && !dpm.isAdminActive(adminComponent) -> Guard.DEVICE_ADMIN
        else -> null
    }

    private fun isSettingsLockActive(): Boolean =
        prefs.getLong(Constants.Keys.SETTINGS_LOCK_END, 0L) > System.currentTimeMillis()

    private fun isUninstallLockEnabled(): Boolean =
        prefs.getBoolean(Constants.Keys.UNINSTALL_LOCK_ENABLED, false)

    private fun isAccessibilityServiceEnabled(): Boolean {
        val service = "$packageName/${MyAccessibilityService::class.java.canonicalName}"
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return enabled?.contains(service, ignoreCase = true) == true
    }

    private fun showOverlay(guard: Guard) {
        if (overlayBinding != null || !Settings.canDrawOverlays(this))
            return

        val binding = OverlayGuardBinding.inflate(LayoutInflater.from(ContextThemeWrapper(this, R.style.Theme_PersonalSiteBlocker)))
        overlayBinding = binding
        activeGuard = guard

        binding.tvGuardTitle.setText(guard.titleRes)
        binding.tvGuardDesc.setText(guard.descRes)
        binding.btnGuardAction.setText(guard.buttonRes)
        binding.btnGuardAction.setOnClickListener {
            startActivity(buildActionIntent(guard))
            startGracePeriod()
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }

        windowManager.addView(binding.root, params)
    }

    private fun buildActionIntent(guard: Guard): Intent {
        val intent = when (guard) {
            Guard.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            Guard.DEVICE_ADMIN -> Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_explanation))
            }
        }
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun removeOverlay() {
        overlayBinding?.let { runCatching { windowManager.removeView(it.root) } }
        overlayBinding = null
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