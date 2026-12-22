package com.bardject.safeguard.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import androidx.core.content.edit
import androidx.core.net.toUri
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.data.GuardScreenManager
import com.bardject.safeguard.data.SiteMatcher
import com.bardject.safeguard.database.AppDatabase
import com.bardject.safeguard.database.HistoryLog
import com.bardject.safeguard.receiver.MyDeviceAdminReceiver
import com.bardject.safeguard.ui.common.blockerPrefs
import com.bardject.safeguard.ui.common.getReadableAppName
import com.bardject.safeguard.ui.history.LogType
import com.bardject.safeguard.ui.locks.CustomLock
import com.bardject.safeguard.ui.warning.WarningActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.ArrayDeque
import java.util.Locale
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@SuppressLint("AccessibilityPolicy")
class MyAccessibilityService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {

    companion object {
        const val TAG = "MyAccessibilityService"

        @Volatile
        var overlayWindowManager: WindowManager? = null
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var siteMatcher = SiteMatcher(emptyList())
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
    private val historyDao by lazy { AppDatabase.getDatabase(applicationContext).historyDao() }
    private val customPlatformLockEndTimes = mutableMapOf<String, Long>()
    private val customPlatformLockNames = mutableMapOf<String, String>()
    private val prefKeyToPackage = mutableMapOf<String, String>()
    private var pauseEndRecheckJob: Job? = null
    private val cachedUrlFields = mutableMapOf<String, String>()
    private val lastKnownUrls = mutableMapOf<String, String>()
    private val learnedBrowsers = mutableSetOf<String>()
    private var urlFieldCacheResetAt = 0L
    private val urlFieldCacheMaxAgeMillis = 15.days.inWholeMilliseconds
    private val duplicateLogWindowMillis = 3.seconds.inWholeMilliseconds
    private var lastLogKey = ""
    private var lastLogTime = 0L
    private data class UrlBarResult(val text: String, val viewId: String?)

    override fun onCreate() {
        super.onCreate()
        prefs = blockerPrefs()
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
            Constants.Keys.PAUSE_DETECTION_END -> {
                pauseDetectionEndTime = sharedPreferences.getLong(key, 0L)
                schedulePauseEndRecheck()
            }
            Constants.Keys.BLOCKED_SITES -> siteMatcher =
                SiteMatcher(sharedPreferences.getStringSet(key, emptySet()).orEmpty())
            Constants.Keys.CUSTOM_TEMP_APPS, Constants.Keys.CUSTOM_PERM_APPS -> {
                val targetSet = if (key == Constants.Keys.CUSTOM_TEMP_APPS) customTempBlockedApps else customPermBlockedApps
                targetSet.clear()
                targetSet.addAll(sharedPreferences.getStringSet(key, emptySet()) ?: emptySet())
            }
            Constants.Keys.CUSTOM_PLATFORM_LOCKS -> reloadCustomPlatformLocks()
            else -> {
                if (key.startsWith(Constants.Keys.CUSTOM_LOCK_PREF_PREFIX)) {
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
        overlayWindowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        if (dpm.isAdminActive(adminComponent))
            prefs.edit { putBoolean(Constants.Keys.UNINSTALL_LOCK_ENABLED, true) }
        if (prefs.getLong(Constants.Keys.SETTINGS_LOCK_END, 0L) > System.currentTimeMillis())
            AccessibilityGuardService.start(this)
    }

    private fun loadSettingsFromStorage() {
        customTempBlockedApps.clear()
        customPermBlockedApps.clear()

        siteMatcher = SiteMatcher(prefs.getStringSet(Constants.Keys.BLOCKED_SITES, emptySet()).orEmpty())
        customTempBlockedApps.addAll(prefs.getStringSet(Constants.Keys.CUSTOM_TEMP_APPS, emptySet()) ?: emptySet())
        customPermBlockedApps.addAll(prefs.getStringSet(Constants.Keys.CUSTOM_PERM_APPS, emptySet()) ?: emptySet())

        learnedBrowsers.clear()
        learnedBrowsers.addAll(prefs.getStringSet(Constants.Keys.LEARNED_BROWSERS, emptySet()) ?: emptySet())

        isAppBlockerActive = prefs.getBoolean(Constants.Keys.APP_BLOCKER_ACTIVE, false)
        isTelegramChatSettingsBlocked = prefs.getBoolean(Constants.Keys.TELEGRAM_BLOCKER_ACTIVE, false)

        telegramBlockEndTime = prefs.getLong(Constants.Keys.TEMP_TELEGRAM_LOCK_END, 0L)
        redditBlockEndTime = prefs.getLong(Constants.Keys.TEMP_REDDIT_LOCK_END, 0L)
        twitterBlockEndTime = prefs.getLong(Constants.Keys.TEMP_TWITTER_LOCK_END, 0L)
        listLockEndTime = prefs.getLong(Constants.Keys.LIST_LOCK_END, 0L)

        pauseDetectionEndTime = prefs.getLong(Constants.Keys.PAUSE_DETECTION_END, 0L)
        schedulePauseEndRecheck()

        reloadCustomPlatformLocks()
        loadCachedUrlFields()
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
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
            GuardScreenManager.onScreenChanged(packageName, event.className?.toString().orEmpty())
        val rootNode = rootInActiveWindow
        val ownPackage = applicationContext.packageName
        if (packageName == ownPackage || rootNode?.packageName?.toString() == ownPackage) {
            return
        }

        val isPaused = System.currentTimeMillis() < pauseDetectionEndTime

        evaluateForegroundState(packageName, rootNode, isPaused)
    }

    private fun evaluateForegroundState(
        packageName: String,
        rootNode: AccessibilityNodeInfo?,
        isPaused: Boolean
    ) {
        if (packageName == Constants.Packages.SAMSUNG_BROWSER) {
            if (performPackageChecks(packageName, isPaused))
                return
            if (!isPaused)
                handleSamsungBrowser(rootNode)
            else {
                stopSamsungPolling()
                findCurrentUrl(rootNode, packageName)
            }
        }
        else {
            stopSamsungPolling()
            if (performPackageChecks(packageName, isPaused))
                return
            if (rootNode != null)
                checkUrlAndContent(packageName, rootNode, isPaused)
        }
    }

    private fun performPackageChecks(packageName: String, isPaused: Boolean): Boolean {
        if (isPaused)
            return false

        val currentTime = System.currentTimeMillis()
        val type = when {
            packageName == Constants.Packages.TELEGRAM && telegramBlockEndTime > currentTime -> LogType.PLATFORM_LOCK
            packageName == Constants.Packages.REDDIT && redditBlockEndTime > currentTime -> LogType.PLATFORM_LOCK
            (packageName == Constants.Packages.TWITTER || packageName == Constants.Packages.X_APP) && twitterBlockEndTime > currentTime -> LogType.PLATFORM_LOCK
            customPermBlockedApps.contains(packageName) -> LogType.PERMANENT_APP
            isAppBlockerActive && customTempBlockedApps.contains(packageName) -> LogType.TEMPORARY_APP
            (customPlatformLockEndTimes[packageName] ?: 0L) > currentTime -> LogType.PLATFORM_LOCK
            else -> null
        }

        if (type == null)
            return false

        val appName = customPlatformLockNames[packageName] ?: getReadableAppName(packageName)
        blockAction(type, appName, packageName)
        return true
    }

    private fun checkUrlAndContent(packageName: String, rootNode: AccessibilityNodeInfo, isPaused: Boolean) {
        if (packageName == Constants.Packages.TELEGRAM && isTelegramChatSettingsBlocked) {
            if (isOnTelegramChatSettingsPage(rootNode)) {
                Toast.makeText(this, getString(R.string.toast_chat_settings_blocked), Toast.LENGTH_SHORT).show()
                addToHistory(LogType.TELEGRAM_CHAT, getReadableAppName(packageName), packageName)
                performGlobalAction(GLOBAL_ACTION_BACK)
                return
            }
        }
        val urlResult = findCurrentUrl(rootNode, packageName)
        if (isPaused)
            return
        urlResult?.let { checkForBannedWords(it.text, packageName, it.viewId) }
    }

    private fun blockAction(type: LogType, target: String, packageName: String) {
        addToHistory(type, target, packageName)
        launchWarningScreen(isAppBlock = true)
    }

    private fun checkForBannedWords(url: String, packageName: String, viewId: String? = null): Boolean {
        if (viewId != null)
            cacheUrlField(packageName, viewId)

        val site = siteMatcher.find(url.lowercase()) ?: return false
        addToHistory(LogType.WEBSITE, extractLogTarget(url), packageName, site, url.trim().take(200))
        launchWarningScreen(packageName)
        return true
    }

    private fun isOnTelegramChatSettingsPage(rootNode: AccessibilityNodeInfo?): Boolean {
        if (rootNode == null)
            return false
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

    private fun findUrlBarText(rootNode: AccessibilityNodeInfo?): UrlBarResult? {
        if (rootNode == null)
            return null

        val knownUrlBarIds = setOf(
            Constants.Views.CHROME_URL_BAR, Constants.Views.SAMSUNG_URL_BAR, Constants.Views.FIREFOX_URL_BAR,
            Constants.Views.EDGE_URL_BAR, Constants.Views.BRAVE_URL_BAR, Constants.Views.DUCK_URL_BAR, Constants.Views.OPERA_URL_BAR
        )

        var bestCandidate: String? = null
        var bestCandidateViewId: String? = null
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
                return UrlBarResult(text, viewId)

            if (!text.isNullOrEmpty() && '\n' !in text) {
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
                    bestCandidateViewId = viewId.ifEmpty { null }
                }
            }

            for (i in 0 until currentNode.childCount) {
                currentNode.getChild(i)?.let { nodeQueue.add(it) }
            }
        }

        val finalCandidate = bestCandidate ?: return null
        return if (bestScore >= 3) UrlBarResult(finalCandidate, bestCandidateViewId) else null
    }

    private fun isKnownBrowser(packageName: String): Boolean =
        packageName in Constants.Packages.BROWSERS || packageName in learnedBrowsers

    private fun learnBrowser(packageName: String) {
        if (isKnownBrowser(packageName))
            return

        learnedBrowsers.add(packageName)
        prefs.edit { putStringSet(Constants.Keys.LEARNED_BROWSERS, learnedBrowsers.toSet()) }
    }

    private fun findCurrentUrl(rootNode: AccessibilityNodeInfo?, packageName: String): UrlBarResult? {
        if (rootNode == null || rootNode.packageName?.toString() != packageName)
            return null

        val result = findCachedUrlField(rootNode, packageName) ?: findUrlBarText(rootNode)
        if (result != null && looksLikeUrl(result.text))
            learnBrowser(packageName)
        if (!isKnownBrowser(packageName))
            return null

        if (result != null)
            lastKnownUrls[packageName] = result.text
        return result ?: lastKnownUrls[packageName]?.let { UrlBarResult(it, null) }
    }

    private fun findCachedUrlField(rootNode: AccessibilityNodeInfo?, packageName: String): UrlBarResult? {
        if (rootNode == null)
            return null

        if (System.currentTimeMillis() - urlFieldCacheResetAt >= urlFieldCacheMaxAgeMillis) {
            resetUrlFieldCache()
            return null
        }

        val cachedViewId = cachedUrlFields[packageName] ?: return null
        val text = rootNode.findAccessibilityNodeInfosByViewId(cachedViewId).firstOrNull()?.text?.toString()

        return if (text.isNullOrEmpty()) null else UrlBarResult(text, cachedViewId)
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

    private fun handleSamsungBrowser(rootNode: AccessibilityNodeInfo?) {

        val result = findCurrentUrl(rootNode, Constants.Packages.SAMSUNG_BROWSER)
        if (result != null && checkForBannedWords(result.text, Constants.Packages.SAMSUNG_BROWSER, result.viewId)) {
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
                    val result = findCurrentUrl(rootNode, Constants.Packages.SAMSUNG_BROWSER)
                    if (result != null && checkForBannedWords(result.text, Constants.Packages.SAMSUNG_BROWSER, result.viewId)) {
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

    private fun schedulePauseEndRecheck() {
        val delayMillis = pauseDetectionEndTime - System.currentTimeMillis()
        if (delayMillis <= 0L)
            return

        pauseEndRecheckJob?.cancel()
        pauseEndRecheckJob = serviceScope.launch {
            delay(delayMillis.milliseconds)
            recheckForegroundApp()
        }
    }

    private fun recheckForegroundApp() {
        val rootNode = rootInActiveWindow
        val packageName = rootNode?.packageName?.toString() ?: return

        if (packageName == applicationContext.packageName)
            return

        evaluateForegroundState(packageName, rootNode, isPaused = false)
    }

    private fun addToHistory(type: LogType, target: String, packageName: String, detail: String = "", sourceText: String = "") {
        val timestamp = System.currentTimeMillis()
        val key = "${type.ordinal}|$target|$detail"
        val isRepeat = key == lastLogKey && timestamp - lastLogTime < duplicateLogWindowMillis
        lastLogKey = key
        lastLogTime = timestamp
        if (isRepeat)
            return

        serviceScope.launch(Dispatchers.IO) {
            historyDao.insertLog(
                HistoryLog(
                    timestamp = timestamp,
                    type = type.ordinal,
                    target = target,
                    packageName = packageName,
                    detail = detail,
                    sourceText = sourceText
                )
            )
        }
    }

    private fun extractLogTarget(text: String): String {
        val trimmed = text.trim()
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://"))
            trimmed
        else
            "https://$trimmed"
        val host = withScheme.toUri().host?.removePrefix("www.")
        return (host ?: trimmed).take(60)
    }

    private fun launchWarningScreen(browserPackage: String? = null, isAppBlock: Boolean = false) {
        val intent = Intent(this, WarningActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(Constants.Intents.EXTRA_BROWSER_PACKAGE, browserPackage)
            putExtra(Constants.Intents.EXTRA_IS_APP_BLOCK, isAppBlock)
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

    private fun loadCachedUrlFields() {
        cachedUrlFields.clear()
        urlFieldCacheResetAt = prefs.getLong(Constants.Keys.URL_FIELD_CACHE_RESET_AT, 0L)

        if (urlFieldCacheResetAt == 0L || System.currentTimeMillis() - urlFieldCacheResetAt >= urlFieldCacheMaxAgeMillis) {
            resetUrlFieldCache()
            return
        }

        val json = prefs.getString(Constants.Keys.CACHED_URL_FIELDS, null) ?: return
        try {
            val obj = JSONObject(json)
            for (pkg in obj.keys())
                cachedUrlFields[pkg] = obj.getString(pkg)
        }
        catch (e: Exception) {
            Log.e(TAG, "Failed to parse cached URL fields JSON", e)
        }
    }

    private fun resetUrlFieldCache() {
        cachedUrlFields.clear()
        urlFieldCacheResetAt = System.currentTimeMillis()
        prefs.edit {
            remove(Constants.Keys.CACHED_URL_FIELDS)
            putLong(Constants.Keys.URL_FIELD_CACHE_RESET_AT, urlFieldCacheResetAt)
        }
    }

    private fun cacheUrlField(packageName: String, viewId: String) {
        if (cachedUrlFields[packageName] == viewId)
            return

        cachedUrlFields[packageName] = viewId
        persistCachedUrlFields()
    }

    private fun persistCachedUrlFields() {
        val json = JSONObject()
        for ((pkg, viewId) in cachedUrlFields)
            json.put(pkg, viewId)
        prefs.edit { putString(Constants.Keys.CACHED_URL_FIELDS, json.toString()) }
    }

    override fun onInterrupt() { stopSamsungPolling() }

    override fun onDestroy() {
        super.onDestroy()
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        serviceScope.cancel()
        overlayWindowManager = null
        GuardScreenManager.reset()
    }
}