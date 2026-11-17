package com.bardject.safeguard.ui.websites

import android.app.Application
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.viewModelScope
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.data.SiteMatcher
import com.bardject.safeguard.ui.common.BasePrefsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader

data class SiteList(val sites: List<String>, val total: Int)

class WebsitesViewModel(application: Application) : BasePrefsViewModel(application) {
    private val _masterSites = MutableStateFlow<Set<String>>(emptySet())
    private val _searchQuery = MutableStateFlow("")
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
        val savedSites = prefs.getStringSet(Constants.Keys.BLOCKED_SITES, emptySet()) ?: emptySet()
        _masterSites.value = savedSites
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

    fun addSite(rawInput: String) {
        val finalUrl = formatUrl(rawInput)

        if (_masterSites.value.contains(finalUrl)) {
            emitUiEvent(str(R.string.toast_site_exists))
            return
        }

        val updatedSet = _masterSites.value.toMutableSet().apply { add(finalUrl) }
        saveSites(updatedSet)
        emitUiEvent(str(R.string.toast_item_added, finalUrl))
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
            val newSites = mutableListOf<String>()
            try {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { inputStream ->
                    BufferedReader(InputStreamReader(inputStream)).use { reader ->
                        reader.forEachLine { line ->
                            val trimmed = line.trim().lowercase()
                            if (trimmed.isNotEmpty() && !_masterSites.value.contains(trimmed)) {
                                newSites.add(trimmed)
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

    private fun formatUrl(rawInput: String): String {
        val urlWithScheme = if (!rawInput.startsWith("http://") && !rawInput.startsWith("https://")) {
            "https://$rawInput"
        }
        else
            rawInput

        val uri = urlWithScheme.toUri()
        return uri.host?.removePrefix("www.") ?: rawInput
    }
}