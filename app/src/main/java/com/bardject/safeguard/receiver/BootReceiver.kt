// TODO(samsung-olaf): temporary workaround, remove with AccessibilityGuardService

package com.bardject.safeguard.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bardject.safeguard.Constants
import com.bardject.safeguard.service.AccessibilityGuardService
import com.bardject.safeguard.ui.common.blockerPrefs
import com.bardject.safeguard.ui.common.isSamsungGuardEnabled

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED)
            return

        val settingsLockEnd = context.blockerPrefs().getLong(Constants.Keys.SETTINGS_LOCK_END, 0L)
        if (isSamsungGuardEnabled() && settingsLockEnd > System.currentTimeMillis())
            runCatching { AccessibilityGuardService.start(context) }
    }
}