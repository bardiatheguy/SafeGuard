package com.example.personalsiteblocker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.example.personalsiteblocker.database.AppDatabase
import com.example.personalsiteblocker.database.HistoryLog
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.*

@SuppressLint("AccessibilityPolicy")
class MyAccessibilityService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {

    companion object {
        const val TAG = "MyAccessibilityService"
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val masterBlockedSites = mutableSetOf<String>()
    private val customTempBlockedApps = mutableSetOf<String>()
    private val customPermBlockedApps = mutableSetOf<String>()
    private var isAppBlockerActive = false
    private var isTelegramChatSettingsBlocked = false
    private var telegramBlockEndTime = 0L
    private var redditBlockEndTime = 0L
    private var twitterBlockEndTime = 0L
    private var listLockEndTime = 0L
    private var pauseDetectionEndTime = 0L
    private var samsungPollingJob: Job? = null
    private lateinit var prefs: SharedPreferences
    private lateinit var dpm: DevicePolicyManager
    private lateinit var adminComponent: ComponentName
    private val nodeQueue = ArrayDeque<AccessibilityNodeInfo>(32)
    private val foundClueSet = mutableSetOf<String>()
    private val dateFormat = SimpleDateFormat(Constants.System.DATE_FORMAT_HISTORY, Locale.getDefault())
    private val historyDao by lazy { AppDatabase.getDatabase(applicationContext).historyDao() }
    private val customPlatformLockEndTimes = mutableMapOf<String, Long>()
    private val customPlatformLockNames = mutableMapOf<String, String>()
    private val prefKeyToPackage = mutableMapOf<String, String>()

    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences(Constants.Prefs.BLOCKER, MODE_PRIVATE)
        prefs.registerOnSharedPreferenceChangeListener(this)
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        if (sharedPreferences == null || key == null)
            return


        when (key) {
            Constants.Keys.APP_BLOCKER_ACTIVE -> isAppBlockerActive = sharedPreferences.getBoolean(key, false)
            Constants.Keys.TELEGRAM_BLOCKER_ACTIVE -> isTelegramChatSettingsBlocked = sharedPreferences.getBoolean(key, false)
            Constants.Keys.TEMP_TELEGRAM_LOCK_END -> telegramBlockEndTime = sharedPreferences.getLong(key, 0L)
            Constants.Keys.TEMP_REDDIT_LOCK_END -> redditBlockEndTime = sharedPreferences.getLong(key, 0L)
            Constants.Keys.TEMP_TWITTER_LOCK_END -> twitterBlockEndTime = sharedPreferences.getLong(key, 0L)
            Constants.Keys.LIST_LOCK_END -> listLockEndTime = sharedPreferences.getLong(key, 0L)
            Constants.Keys.PAUSE_DETECTION_END -> pauseDetectionEndTime = sharedPreferences.getLong(key, 0L)
            Constants.Keys.BLOCKED_SITES -> {
                masterBlockedSites.clear()
                masterBlockedSites.addAll(sharedPreferences.getStringSet(key, emptySet()) ?: emptySet())
            }
            Constants.Keys.CUSTOM_TEMP_APPS, Constants.Keys.CUSTOM_PERM_APPS -> {
                val targetSet = if (key == Constants.Keys.CUSTOM_TEMP_APPS) customTempBlockedApps else customPermBlockedApps
                targetSet.clear()
                targetSet.addAll(sharedPreferences.getStringSet(key, emptySet()) ?: emptySet())
            }
            Constants.Keys.CUSTOM_PLATFORM_LOCKS -> reloadCustomPlatformLocks()
            else -> {
                if (key.startsWith("custom_lock_end_")) {
                    prefKeyToPackage[key]?.let { pkg ->
                        customPlatformLockEndTimes[pkg] = sharedPreferences.getLong(key, 0L)
                    }
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        loadSettingsFromStorage()
        updateServiceInfo()
        dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
        adminComponent = ComponentName(this, MyDeviceAdminReceiver::class.java)
    }

    private fun loadSettingsFromStorage() {
        masterBlockedSites.clear()
        customTempBlockedApps.clear()
        customPermBlockedApps.clear()

        masterBlockedSites.addAll(prefs.getStringSet(Constants.Keys.BLOCKED_SITES, emptySet()) ?: emptySet())
        customTempBlockedApps.addAll(prefs.getStringSet(Constants.Keys.CUSTOM_TEMP_APPS, emptySet()) ?: emptySet())
        customPermBlockedApps.addAll(prefs.getStringSet(Constants.Keys.CUSTOM_PERM_APPS, emptySet()) ?: emptySet())

        isAppBlockerActive = prefs.getBoolean(Constants.Keys.APP_BLOCKER_ACTIVE, false)
        isTelegramChatSettingsBlocked = prefs.getBoolean(Constants.Keys.TELEGRAM_BLOCKER_ACTIVE, false)

        telegramBlockEndTime = prefs.getLong(Constants.Keys.TEMP_TELEGRAM_LOCK_END, 0L)
        redditBlockEndTime = prefs.getLong(Constants.Keys.TEMP_REDDIT_LOCK_END, 0L)
        twitterBlockEndTime = prefs.getLong(Constants.Keys.TEMP_TWITTER_LOCK_END, 0L)
        listLockEndTime = prefs.getLong(Constants.Keys.LIST_LOCK_END, 0L)

        pauseDetectionEndTime = prefs.getLong(Constants.Keys.PAUSE_DETECTION_END, 0L)

        reloadCustomPlatformLocks()
    }

    private fun updateServiceInfo() {
        this.serviceInfo = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED

            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            notificationTimeout = 100
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val packageName = event?.packageName?.toString() ?: return

        val rootNode = rootInActiveWindow
        val ownPackage = applicationContext.packageName
        if (packageName == ownPackage || rootNode?.packageName?.toString() == ownPackage) {
            return
        }

        val isPaused = System.currentTimeMillis() < pauseDetectionEndTime

        if (packageName == Constants.Packages.SAMSUNG_BROWSER) {
            if (!isPaused)
                handleSamsungBrowser(rootNode)
            else
                stopSamsungPolling()
        }
        else {
            stopSamsungPolling()
            if (performPackageChecks(packageName, rootNode, isPaused))
                return
            if (rootNode != null)
                checkUrlAndContent(packageName, rootNode, isPaused)
        }
    }

    private fun performPackageChecks(packageName: String, rootNode: AccessibilityNodeInfo?, isPaused: Boolean): Boolean {
        if (prefs.getLong(Constants.Keys.SETTINGS_LOCK_END, 0L) > System.currentTimeMillis()) {
            if (isRestrictedSettingsPage(rootNode)) {
                blockAction(getString(R.string.reason_settings_locked))
                return true
            }
        }

        if (isPaused)
            return false

        val currentTime = System.currentTimeMillis()
        val reason = when {
            packageName == Constants.Packages.TELEGRAM && telegramBlockEndTime > currentTime -> R.string.reason_telegram_temp
            packageName == Constants.Packages.REDDIT && redditBlockEndTime > currentTime -> R.string.reason_reddit_temp
            (packageName == Constants.Packages.TWITTER || packageName == Constants.Packages.X_APP) && twitterBlockEndTime > currentTime -> R.string.reason_twitter_temp
            customPermBlockedApps.contains(packageName) -> R.string.reason_perm_app
            isAppBlockerActive && customTempBlockedApps.contains(packageName) -> R.string.reason_temp_app
            (customPlatformLockEndTimes[packageName] ?: 0L) > currentTime -> R.string.reason_custom_lock
            else -> null
        }

        if (reason == null)
            return false

        val finalLogMessage = if (reason == R.string.reason_custom_lock) {
            val customName = customPlatformLockNames[packageName] ?: packageName
            "${getString(reason)}: $customName"
        }
        else {
            val readableAppName = getReadableAppName(packageName)
            "${getString(reason)}: $readableAppName"
        }

        blockAction(finalLogMessage)
        return true
    }

    private fun checkUrlAndContent(packageName: String, rootNode: AccessibilityNodeInfo, isPaused: Boolean) {
        if (packageName == Constants.Packages.TELEGRAM && isTelegramChatSettingsBlocked) {
            if (isOnTelegramChatSettingsPage(rootNode)) {
                Toast.makeText(this, getString(R.string.toast_chat_settings_blocked), Toast.LENGTH_SHORT).show()
                addToHistory(getString(R.string.log_blocked_telegram_chat))
                performGlobalAction(GLOBAL_ACTION_BACK)
                return
            }
        }

        if (isPaused)
            return

        findUrlBarText(rootNode)?.let { url -> checkForBannedWords(url, packageName) }
    }

    private fun blockAction(reason: String) {
        Toast.makeText(this, reason, Toast.LENGTH_SHORT).show()
        addToHistory(reason)
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    private fun checkForBannedWords(url: String, packageName: String): Boolean {

        val lowerText = url.lowercase(Locale.getDefault())

        for (site in masterBlockedSites) {
            if (site.isNotBlank() && lowerText.contains(site)) {
                Log.d(TAG, "Blocked detected! -> '$site' in '$url'")
                addToHistory(getString(R.string.log_blocked_keyword, site, url))
                launchWarningScreen(packageName)
                return true
            }
        }
        return false
    }


    private fun isOnTelegramChatSettingsPage(rootNode: AccessibilityNodeInfo?): Boolean {
        if (rootNode == null) return false
        val clues = Constants.Defaults.TELEGRAM_CHAT_CLUES
        foundClueSet.clear()
        nodeQueue.clear()
        nodeQueue.add(rootNode)

        while (nodeQueue.isNotEmpty()) {
            val currentNode = nodeQueue.removeFirst()
            val text = currentNode.text?.toString()

            if (text != null) {
                clues.forEach { clue ->
                    if (text.equals(clue, ignoreCase = true))
                        foundClueSet.add(clue)
                }
                if (foundClueSet.size == clues.size)
                    return true
            }
            for (i in 0 until currentNode.childCount) {
                currentNode.getChild(i)?.let { nodeQueue.add(it) }
            }
        }
        return false
    }

    private fun findUrlBarText(rootNode: AccessibilityNodeInfo?): String? {
        if (rootNode == null)
            return null

        val knownUrlBarIds = setOf(
            Constants.Views.CHROME_URL_BAR, Constants.Views.SAMSUNG_URL_BAR, Constants.Views.FIREFOX_URL_BAR,
            Constants.Views.EDGE_URL_BAR, Constants.Views.BRAVE_URL_BAR, Constants.Views.DUCK_URL_BAR, Constants.Views.OPERA_URL_BAR
        )

        var bestCandidate: String? = null
        var bestScore = 0

        nodeQueue.clear()
        nodeQueue.add(rootNode)

        while (nodeQueue.isNotEmpty()) {
            val currentNode = nodeQueue.removeFirst()
            val viewId = currentNode.viewIdResourceName ?: ""
            val viewIdLower = viewId.lowercase(Locale.getDefault())
            val text = currentNode.text?.toString()
            val className = currentNode.className?.toString()
            val contentDesc = currentNode.contentDescription?.toString()?.lowercase(Locale.getDefault()) ?: ""

            if (knownUrlBarIds.contains(viewId) && !text.isNullOrEmpty())
                return text

            if (!text.isNullOrEmpty()) {
                var score = 0

                if (Constants.Detection.URL_ID_KEYWORDS.any { viewIdLower.contains(it) })
                    score += 4

                if (Constants.Detection.URL_DESC_KEYWORDS.any { contentDesc.contains(it) })
                    score += 3

                if (looksLikeUrl(text))
                    score += 2

                if (currentNode.isEditable || className == Constants.Detection.CLASS_EDIT_TEXT)
                    score += 1

                if (score > bestScore) {
                    bestScore = score
                    bestCandidate = text
                }
            }

            for (i in 0 until currentNode.childCount) {
                currentNode.getChild(i)?.let { nodeQueue.add(it) }
            }
        }

        return if (bestScore >= 3) bestCandidate else null
    }

    private fun looksLikeUrl(text: String): Boolean {
        val lower = text.trim().lowercase(Locale.getDefault())
        return when {
            lower.startsWith("http://") || lower.startsWith("https://") -> true
            lower.startsWith("www.") -> true
            !lower.contains(" ") && lower.contains(".") -> {
                val tld = lower.substringAfterLast(".")
                tld.length in 2..6 && tld.all { it.isLetter() }
            }
            else -> false
        }
    }

    private fun isRestrictedSettingsPage(rootNode: AccessibilityNodeInfo?): Boolean {
        if (rootNode == null)
            return false

        val isUninstallLockActive = dpm.isAdminActive(adminComponent)

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)

        while (queue.isNotEmpty()) {
            val currentNode = queue.removeFirst()
            val text = currentNode.text?.toString() ?: currentNode.contentDescription?.toString()

            if (text != null) {
                if (Constants.Detection.DEVICE_ADMIN_PAGE_KEYWORDS.any { text.contains(it, ignoreCase = true) }) {
                    return isUninstallLockActive
                }

                if (Constants.Detection.ACCESSIBILITY_PAGE_KEYWORDS.any { text.contains(it, ignoreCase = true) }) {
                    return true
                }
            }
            for (i in 0 until currentNode.childCount) {
                currentNode.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }

    private fun handleSamsungBrowser(rootNode: AccessibilityNodeInfo?) {

        val capturedText = findUrlBarText(rootNode)
        if (!capturedText.isNullOrEmpty() && checkForBannedWords(capturedText, Constants.Packages.SAMSUNG_BROWSER)) {
            stopSamsungPolling()
            return
        }

        startSamsungPolling()
    }

    private fun startSamsungPolling() {
        if (samsungPollingJob?.isActive == true)
            return

        samsungPollingJob = serviceScope.launch {
            repeat(20) {
                val rootNode = rootInActiveWindow
                if (rootNode != null) {
                    val capturedText = findUrlBarText(rootNode)
                    if (!capturedText.isNullOrEmpty() && checkForBannedWords(capturedText, Constants.Packages.SAMSUNG_BROWSER)) {
                        return@launch
                    }
                }
                delay(200.milliseconds)
            }
        }
    }

    private fun stopSamsungPolling() {
        samsungPollingJob?.cancel()
        samsungPollingJob = null
    }

    private fun getReadableAppName(packageName: String): String {
        val pm = packageManager
        return try {
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    private fun addToHistory(detectedItem: String) {
        val timestamp = System.currentTimeMillis()
        val entry = "${dateFormat.format(Date(timestamp))} - $detectedItem"
        serviceScope.launch(Dispatchers.IO) {
            historyDao.insertLog(HistoryLog(timestamp = timestamp, action = entry))
        }
    }

    private fun launchWarningScreen(browserPackage: String) {
        val intent = Intent(this, WarningActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(Constants.Intents.EXTRA_BROWSER_PACKAGE, browserPackage)
        }
        startActivity(intent)
    }

    private fun reloadCustomPlatformLocks() {
        customPlatformLockEndTimes.clear()
        customPlatformLockNames.clear()
        prefKeyToPackage.clear()
        val json = prefs.getString(Constants.Keys.CUSTOM_PLATFORM_LOCKS, "") ?: ""
        val locks = CustomLock.listFromJson(json)
        for (lock in locks) {
            customPlatformLockNames[lock.packageName] = lock.name
            customPlatformLockEndTimes[lock.packageName] = prefs.getLong(lock.prefKey, 0L)
            prefKeyToPackage[lock.prefKey] = lock.packageName
        }
    }

    override fun onInterrupt() { stopSamsungPolling() }

    override fun onDestroy() {
        super.onDestroy()
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        serviceScope.cancel()
    }
}