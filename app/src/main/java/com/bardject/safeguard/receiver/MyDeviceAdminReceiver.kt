package com.bardject.safeguard.receiver

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.edit
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.ui.common.blockerPrefs

class MyDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Toast.makeText(context, context.getString(R.string.toast_admin_enabled), Toast.LENGTH_SHORT).show()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Toast.makeText(context, context.getString(R.string.toast_admin_disabled), Toast.LENGTH_SHORT).show()

        // TODO(samsung-olaf): temporary Samsung workaround, remove once Samsung fixes the delay
        if (context.blockerPrefs().getLong(Constants.Keys.SETTINGS_LOCK_END, 0L) <= System.currentTimeMillis())
            context.blockerPrefs().edit { putBoolean(Constants.Keys.UNINSTALL_LOCK_ENABLED, false) }
    }
}