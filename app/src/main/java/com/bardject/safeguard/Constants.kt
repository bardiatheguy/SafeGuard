package com.bardject.safeguard

import android.os.Build

object Constants {
    object Prefs {
        const val BLOCKER = "BlockedSitesPrefs"
        const val APP_LOCK = "AppLockPrefs"
    }

    object Keys {
        const val BLOCKED_SITES = "blocked_sites_key"
        const val APP_BLOCKER_ACTIVE = "app_blocker_active"
        const val TELEGRAM_BLOCKER_ACTIVE = "telegram_blocker_active"
        const val TEMP_TELEGRAM_LOCK_END = "temp_telegram_lock_end_time"
        const val LIST_LOCK_END = "list_lock_end_time"
        const val SETTINGS_LOCK_END = "settings_lock_end_time"
        const val CUSTOM_TEMP_APPS = "custom_temp_apps_key"
        const val CUSTOM_PERM_APPS = "custom_perm_apps_key"
        const val TEMP_REDDIT_LOCK_END = "temp_reddit_lock_end_time"
        const val TEMP_TWITTER_LOCK_END = "temp_twitter_lock_end_time"
        const val PAUSE_DETECTION_END = "pause_detection_end_time"
        const val CUSTOM_PLATFORM_LOCKS = "custom_platform_locks"
        const val REMOVED_DEFAULT_LOCKS = "removed_default_locks"
        const val CUSTOM_LOCK_PREF_PREFIX = "custom_lock_end_"
        const val THEME_MODE = "theme_mode_key"
        const val DEFAULT_LOCK_DAYS = "default_lock_days"
        const val DEFAULT_LOCK_HOURS = "default_lock_hours"
        const val DEFAULT_LOCK_MINUTES = "default_lock_minutes"
        const val CUSTOM_BLOCK_MESSAGE = "custom_block_message"
        const val CACHED_URL_FIELDS = "cached_url_fields"
        const val URL_FIELD_CACHE_RESET_AT = "url_field_cache_reset_at"
        const val LEARNED_BROWSERS = "learned_browsers"
        const val APP_LOCK_TYPE = "app_lock_type"
        const val APP_LOCK_HASH = "app_lock_hash"
        const val APP_LOCK_SALT = "app_lock_salt"
        const val APP_LOCK_BIOMETRIC = "app_lock_biometric"
        const val APP_LOCK_FAILED_ATTEMPTS = "app_lock_failed_attempts"
        const val APP_LOCK_COOLDOWN_END = "app_lock_cooldown_end"
        const val APP_LOCK_COOLDOWN_END_CLOCK = "app_lock_cooldown_end_clock"
        const val APP_LOCK_BLOCK_SCREENSHOTS = "app_lock_block_screenshots"
        const val APP_LOCK_LENGTH = "app_lock_length"
        const val APP_LOCK_AUTO_UNLOCK = "app_lock_auto_unlock"
        const val APP_LOCK_RECOVERY_KEYS = "app_lock_recovery_keys"
        const val APP_LOCK_AUTO_REMOVE_END = "app_lock_auto_remove_end"
        const val APP_LOCK_DELAY_MINUTES = "app_lock_delay_minutes"
        const val CLOCK_BOOT_TIME = "clock_boot_time"
        const val CLOCK_BOOT_COUNT = "clock_boot_count"

        // TODO(samsung-olaf): temporary Samsung workaround
        const val UNINSTALL_LOCK_ENABLED = "uninstall_lock_enabled"
        const val GUARD_WATCH_ACCESSIBILITY = "guard_watch_accessibility"
        const val GUARD_WATCH_OVERLAY = "guard_watch_overlay"
    }

    object Packages {
        const val SAMSUNG_BROWSER = "com.sec.android.app.sbrowser"
        const val TELEGRAM = "org.telegram.messenger"
        const val REDDIT = "com.reddit.frontpage"
        const val TWITTER = "com.twitter.android"
        const val X_APP = "com.x.android"
        val BROWSERS = setOf(
            SAMSUNG_BROWSER,
            "com.android.chrome",
            "org.mozilla.firefox",
            "com.microsoft.emmx",
            "com.brave.browser",
            "com.duckduckgo.mobile.android",
            "com.opera.browser"
        )
    }

    object Views {
        const val CHROME_URL_BAR = "com.android.chrome:id/url_bar"
        const val SAMSUNG_URL_BAR = "com.sec.android.app.sbrowser:id/location_bar_edit_text"
        const val FIREFOX_URL_BAR = "org.mozilla.firefox:id/url_bar_title"
        const val EDGE_URL_BAR = "com.microsoft.emmx:id/url_bar"
        const val BRAVE_URL_BAR = "com.brave.browser:id/url_bar"
        const val DUCK_URL_BAR = "com.duckduckgo.mobile.android:id/omnibarTextInput"
        const val OPERA_URL_BAR = "com.opera.browser:id/url_field"
    }


    object Intents {
        const val EXTRA_LOCK_TYPE = "LOCK_TYPE"
        const val LOCK_TYPE_SETTINGS = "SETTINGS"
        const val LOCK_TYPE_LIST = "LIST"
        const val LOCK_TYPE_TELEGRAM = "TELEGRAM"
        const val EXTRA_BROWSER_PACKAGE = "BROWSER_PACKAGE_NAME"
        const val LOCK_TYPE_REDDIT = "REDDIT"
        const val LOCK_TYPE_TWITTER = "TWITTER"
        const val LOCK_TYPE_CUSTOM = "CUSTOM"
        const val EXTRA_CUSTOM_LOCK_PREF_KEY = "EXTRA_CUSTOM_LOCK_PREF_KEY"
        const val EXTRA_CUSTOM_LOCK_NAME = "EXTRA_CUSTOM_LOCK_NAME"
        const val EXTRA_CUSTOM_LOCK_PACKAGE = "EXTRA_CUSTOM_LOCK_PACKAGE"
        const val EXTRA_PICKED_APP_NAME = "EXTRA_PICKED_APP_NAME"
        const val EXTRA_PICKED_APP_PACKAGE = "EXTRA_PICKED_APP_PACKAGE"
        const val EXTRA_APP_LOCK_MODE = "APP_LOCK_MODE"
        const val EXTRA_APP_LOCK_TYPE = "APP_LOCK_TYPE"
        const val APP_LOCK_MODE_UNLOCK = "UNLOCK"
        const val APP_LOCK_MODE_VERIFY = "VERIFY"
        const val APP_LOCK_MODE_SETUP = "SETUP"
    }

    // Accessibility Detection Keywords
    object Detection {
        const val CLASS_EDIT_TEXT = "android.widget.EditText"

        // Keywords in a view's resource ID that strongly suggest it is a URL bar
        val URL_ID_KEYWORDS = setOf(
            "url", "address", "location", "omnibar",
            "url_bar", "address_bar", "web_address", "url_field",
            "location_bar", "browser_url", "search_url"
        )

        // Phrases in a view's content description that suggest it is a URL bar
        val URL_DESC_KEYWORDS = setOf(
            "url", "web address", "address bar", "location bar",
            "search or type url", "enter address", "enter url",
            "address and search bar"
        )

        // Phrases that suggest the current screen is within Settings' Accessibility section
        val ACCESSIBILITY_PAGE_KEYWORDS = setOf(
            "about accessibility", "accessibility shortcut", "accessibility menu",
            "About accessibility", "Accessibility shortcut", "Accessibility menu",
            "About Accessibility", "select to speak", "Display text"
        )

        // Phrases that suggest the current screen is within the device admin settings
        val DEVICE_ADMIN_PAGE_KEYWORDS = setOf(
            "enforce password requirements", "device admin", "Find Hub"
        )
    }


    object System {
        const val BACKUP_FILE_NAME = "my_blocked_sites_backup.txt"
        const val MIME_TYPE_TEXT = "text/plain"
        const val DATE_FORMAT_HISTORY = "yyyy-MM-dd HH:mm:ss"
        const val SAFE_URL = "https://www.google.com"
        const val BACKUP_JSON_FILE_NAME = "safeguard_backup.json"
        const val MIME_TYPE_JSON = "application/json"
        const val RECOVERY_KEYS_FILE_NAME = "safeguard_recovery_keys.txt"
    }

    object Defaults {
        val TELEGRAM_CHAT_CLUES = listOf("Chat Settings", "Message text size")
    }

    // TODO(samsung-olaf): temporary. Kill switch for the Samsung guard workaround.
    object Workarounds {
        const val SAMSUNG_OLAF_GUARD = true

        // One UI 7 (Android 15) is the first version with the delay, older versions are fine
        const val SAMSUNG_OLAF_MIN_SDK = Build.VERSION_CODES.VANILLA_ICE_CREAM
    }
}