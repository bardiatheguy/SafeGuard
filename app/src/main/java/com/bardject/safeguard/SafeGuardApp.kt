package com.bardject.safeguard

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.view.View
import com.bardject.safeguard.data.AppLockManager
import com.bardject.safeguard.data.ClockManager
import com.bardject.safeguard.data.GuardScreenManager
import com.bardject.safeguard.ui.applock.AppLockActivity
import com.bardject.safeguard.ui.common.appLockPrefs
import com.bardject.safeguard.ui.common.blockerPrefs
import com.bardject.safeguard.ui.common.updateScreenshotBlock
import com.bardject.safeguard.ui.warning.WarningActivity
import java.lang.ref.WeakReference

class SafeGuardApp : Application() {
    private var startedActivities = 0
    private val hiddenScreens = mutableListOf<WeakReference<View>>()

    override fun onCreate() {
        super.onCreate()
        AppLockManager.onUnlocked = { showHiddenScreens() }
        ClockManager.ensureAnchor(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                GuardScreenManager.recordArmedScreen(this@SafeGuardApp, blockerPrefs())
                startedActivities++
                activity.updateScreenshotBlock()

                if (activity !is WarningActivity && activity !is AppLockActivity)
                    gate(activity)
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivities--
                if (startedActivities == 0 && !activity.isChangingConfigurations)
                    AppLockManager.onAppBackgrounded(appLockPrefs())
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    private fun gate(activity: Activity) {
        val isLocked = AppLockManager.isLockRequired(appLockPrefs())
        val content = activity.findViewById<View>(android.R.id.content)
        content.visibility = if (isLocked) View.INVISIBLE else View.VISIBLE

        if (isLocked) {
            hiddenScreens.add(WeakReference(content))
            activity.startActivity(Intent(activity, AppLockActivity::class.java).apply {
                putExtra(Constants.Intents.EXTRA_APP_LOCK_MODE, Constants.Intents.APP_LOCK_MODE_UNLOCK)
            })
        }
    }

    private fun showHiddenScreens() {
        hiddenScreens.forEach { it.get()?.visibility = View.VISIBLE }
        hiddenScreens.clear()
    }
}