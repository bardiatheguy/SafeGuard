package com.bardject.safeguard

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.view.View
import com.bardject.safeguard.data.AppLockManager
import com.bardject.safeguard.data.ClockManager
import com.bardject.safeguard.ui.applock.AppLockActivity
import com.bardject.safeguard.ui.common.appLockPrefs
import com.bardject.safeguard.ui.common.updateScreenshotBlock
import com.bardject.safeguard.ui.warning.WarningActivity

class SafeGuardApp : Application() {
    private var startedActivities = 0

    override fun onCreate() {
        super.onCreate()
        ClockManager.ensureAnchor(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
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
        activity.findViewById<View>(android.R.id.content).visibility = if (isLocked) View.INVISIBLE else View.VISIBLE

        if (isLocked) {
            activity.startActivity(Intent(activity, AppLockActivity::class.java).apply {
                putExtra(Constants.Intents.EXTRA_APP_LOCK_MODE, Constants.Intents.APP_LOCK_MODE_UNLOCK)
            })
        }
    }
}