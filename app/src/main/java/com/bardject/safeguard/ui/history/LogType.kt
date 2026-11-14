package com.bardject.safeguard.ui.history

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.bardject.safeguard.R

enum class LogType(
    @param:DrawableRes val iconRes: Int,
    @param:StringRes val reasonRes: Int
) {
    WEBSITE(R.drawable.ic_websites, R.string.log_reason_website),
    PERMANENT_APP(R.drawable.ic_apps, R.string.log_reason_permanent_app),
    TEMPORARY_APP(R.drawable.ic_apps, R.string.log_reason_temporary_app),
    PLATFORM_LOCK(R.drawable.ic_locks, R.string.log_reason_platform_lock),
    TELEGRAM_CHAT(R.drawable.ic_apps, R.string.log_reason_telegram_chat);

    companion object {
        fun fromOrdinalSafe(ordinal: Int): LogType = entries.getOrElse(ordinal) { WEBSITE }
    }
}