package com.bardject.safeguard.ui.websites

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.lifecycle.viewModelScope
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.data.GuardScreenManager
import com.bardject.safeguard.data.SiteMatcher
import com.bardject.safeguard.ui.common.BasePrefsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

data class SiteList(val sites: List<String>, val total: Int)

class WebsitesViewModel(application: Application) : BasePrefsViewModel(application) {
    private val _masterSites = MutableStateFlow<Set<String>>(emptySet())
    private val _searchQuery = MutableStateFlow("")
    private val _shareFile = MutableSharedFlow<Uri>()
    private val _shareApps = MutableStateFlow<List<ShareApp>>(emptyList())
    val shareFile = _shareFile.asSharedFlow()
    val shareApps = _shareApps.asStateFlow()
    val displayedSites: StateFlow<SiteList> = combine(
        _masterSites,
        _searchQuery
    ) { sites, query ->
        SiteList(searchSites(sites, query), sites.size)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, SiteList(emptyList(), 0))

    init {
        loadSites()
    }

    fun loadSites() {
        val savedSites = prefs.getStringSet(Constants.Keys.BLOCKED_SITES, emptySet()).orEmpty()
        val websites = savedSites.filter { SiteMatcher.isWebsite(it) }.toSet()
        if (websites.size != savedSites.size)
            prefs.edit { putStringSet(Constants.Keys.BLOCKED_SITES, websites) }
        _masterSites.value = websites
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = SiteMatcher.clean(query)
    }

    private fun searchSites(sites: Set<String>, query: String): List<String> {
        if (query.isEmpty())
            return sites.sorted()

        val blockingSites = SiteMatcher(sites).findAll(query).toSet()
        return sites
            .groupBy { site ->
                when {
                    site == query -> 0
                    site.startsWith(query) -> 1
                    site.contains(query) -> 2
                    site in blockingSites -> 3
                    else -> -1
                }
            }
            .filterKeys { it >= 0 }
            .toSortedMap()
            .flatMap { (_, group) -> group.sorted() }
    }

    fun addSite(rawInput: String): Boolean {
        val finalUrl = SiteMatcher.normalize(rawInput)
        if (!SiteMatcher.isWebsite(finalUrl)) {
            emitUiEvent(str(R.string.toast_enter_website))
            return false
        }

        if (_masterSites.value.contains(finalUrl)) {
            emitUiEvent(str(R.string.toast_site_exists))
            return false
        }

        val updatedSet = _masterSites.value.toMutableSet().apply { add(finalUrl) }
        saveSites(updatedSet)
        emitUiEvent(str(R.string.toast_item_added, finalUrl))
        return true
    }

    fun removeSite(site: String) {
        if (isListLockActive()) {
            emitUiEvent(str(R.string.toast_cannot_remove_locked))
            return
        }

        val updatedSet = _masterSites.value.toMutableSet().apply { remove(site) }
        saveSites(updatedSet)
        emitUiEvent(str(R.string.toast_item_removed, site))
    }

    private fun saveSites(newSet: Set<String>) {
        _masterSites.value = newSet
        prefs.edit { putStringSet(Constants.Keys.BLOCKED_SITES, newSet) }
    }

    fun importSitesFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val newSites = mutableSetOf<String>()
            try {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { inputStream ->
                    BufferedReader(InputStreamReader(inputStream)).use { reader ->
                        reader.forEachLine { line ->
                            val site = SiteMatcher.normalize(line)
                            if (SiteMatcher.isWebsite(site) && !_masterSites.value.contains(site)) {
                                newSites.add(site)
                            }
                        }
                    }
                }

                if (newSites.isNotEmpty()) {
                    val updatedSet = _masterSites.value.toMutableSet().apply { addAll(newSites) }
                    saveSites(updatedSet)
                    emitUiEvent(plural(R.plurals.toast_import_success, newSites.size, newSites.size))
                }
            }
            catch (_: Exception) {
                emitUiEvent(str(R.string.toast_import_failed))
            }
        }
    }

    fun exportSitesToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { stream ->
                    val text = _masterSites.value.joinToString("\n")
                    stream.write(text.toByteArray())
                }
                emitUiEvent(str(R.string.toast_list_saved))
            }
            catch (_: Exception) {
                emitUiEvent(str(R.string.toast_save_failed))
            }
        }
    }

    fun exportSites() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val context = getApplication<Application>()
                val folder = File(context.cacheDir, Constants.System.SHARE_FOLDER).apply { mkdirs() }
                val file = File(folder, Constants.System.BACKUP_FILE_NAME)
                file.writeText(_masterSites.value.joinToString("\n"))
                _shareFile.emit(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
            }
            catch (_: Exception) {
                emitUiEvent(str(R.string.toast_save_failed))
            }
        }
    }

    @Suppress("DEPRECATION")
    fun loadShareApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val packageManager = context.packageManager
            val fileIntent = Intent(Intent.ACTION_SEND).apply { type = Constants.System.MIME_TYPE_ANY_FILE }
            val fileApps = packageManager.queryIntentActivities(fileIntent, 0)
                .map { it.activityInfo.packageName }
                .toSet()
            val textIntent = Intent(Intent.ACTION_SEND).apply { type = Constants.System.MIME_TYPE_TEXT }
            _shareApps.value = packageManager.queryIntentActivities(textIntent, 0)
                .filter { it.activityInfo.exported && it.activityInfo.packageName in fileApps && it.activityInfo.packageName != context.packageName }
                .distinctBy { it.activityInfo.packageName }
                .map { ShareApp(it.loadLabel(packageManager).toString(), it.activityInfo.packageName, it.activityInfo.name) }
                .sortedWith(compareBy({ shareRank(it.packageName) }, { it.label.lowercase() }))
        }
    }

    private fun shareRank(packageName: String): Int {
        val index = Constants.Defaults.SHARE_APP_FIRST.indexOf(packageName)
        return if (index == -1) Int.MAX_VALUE else index
    }

    fun armScreenRecording(key: String) {
        GuardScreenManager.arm(key)
    }
}