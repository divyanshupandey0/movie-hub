package com.euthopiar.ui.settings.pages

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.euthopiar.core.addons.AddonEcosystemSettings
import com.euthopiar.core.addons.AddonHealthReport
import com.euthopiar.core.addons.AddonInstallPreview
import com.euthopiar.core.addons.AddonInstallationManager
import com.euthopiar.core.addons.AddonManager
import com.euthopiar.core.addons.AddonStoreCategory
import com.euthopiar.core.addons.AddonsUiState
import com.euthopiar.core.addons.ManagedAddon
import com.euthopiar.core.addons.VerifiedAddonStoreItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class StoreQuickFilter(val label: String) {
    ALL("All"),
    FEATURED("Featured"),
    VERIFIED("Verified"),
    RECENTLY_ADDED("Recently Added"),
    INSTALLED("Installed")
}

class AddonManagerViewModel(application: Application) : AndroidViewModel(application) {
    private val manager = AddonManager.getInstance(application)
    private val repository = manager.repository

    val uiState: StateFlow<AddonsUiState> = repository.uiState
    val settings: StateFlow<AddonEcosystemSettings> = repository.settings
    val storeItems: List<VerifiedAddonStoreItem> = AddonInstallationManager.VERIFIED_ADDON_STORE

    private val _storeSearchQuery = MutableStateFlow("")
    val storeSearchQuery: StateFlow<String> = _storeSearchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<AddonStoreCategory?>(null)
    val selectedCategory: StateFlow<AddonStoreCategory?> = _selectedCategory.asStateFlow()

    private val _selectedQuickFilter = MutableStateFlow(StoreQuickFilter.ALL)
    val selectedQuickFilter: StateFlow<StoreQuickFilter> = _selectedQuickFilter.asStateFlow()

    val filteredStoreItems: StateFlow<List<VerifiedAddonStoreItem>> = combine(
        _storeSearchQuery,
        _selectedCategory,
        _selectedQuickFilter,
        uiState
    ) { query, category, quickFilter, state ->
        val installedUrls = state.addons.map { it.manifestUrl.lowercase() }.toSet()
        val installedIds = state.addons.mapNotNull { it.manifest?.id?.lowercase() }.toSet()
        val q = query.trim().lowercase()
        storeItems.filter { item ->
            val matchesQuery = q.isBlank() ||
                item.name.lowercase().contains(q) ||
                item.description.lowercase().contains(q) ||
                item.developer.lowercase().contains(q) ||
                item.category.displayName.lowercase().contains(q) ||
                item.supportedFeatures.any { it.lowercase().contains(q) }
            val matchesCategory = category == null || item.category == category
            val isInstalled = installedUrls.contains(item.manifestUrl.lowercase()) ||
                installedIds.contains(item.id.lowercase())
            val matchesQuick = when (quickFilter) {
                StoreQuickFilter.ALL -> true
                StoreQuickFilter.FEATURED -> item.isFeatured
                StoreQuickFilter.VERIFIED -> item.isVerified
                StoreQuickFilter.RECENTLY_ADDED -> item.isRecentlyAdded
                StoreQuickFilter.INSTALLED -> isInstalled
            }
            matchesQuery && matchesCategory && matchesQuick
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), storeItems)

    fun setStoreSearchQuery(query: String) {
        _storeSearchQuery.value = query
    }

    fun setSelectedCategory(category: AddonStoreCategory?) {
        _selectedCategory.value = category
    }

    fun setSelectedQuickFilter(filter: StoreQuickFilter) {
        _selectedQuickFilter.value = filter
    }

    private val _preview = MutableStateFlow<AddonInstallPreview?>(null)
    val preview: StateFlow<AddonInstallPreview?> = _preview.asStateFlow()

    private val _isPreviewLoading = MutableStateFlow(false)
    val isPreviewLoading: StateFlow<Boolean> = _isPreviewLoading.asStateFlow()

    private val _previewError = MutableStateFlow<String?>(null)
    val previewError: StateFlow<String?> = _previewError.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _healthReports = MutableStateFlow<Map<String, AddonHealthReport>>(emptyMap())
    val healthReports: StateFlow<Map<String, AddonHealthReport>> = _healthReports.asStateFlow()

    private val _isCheckingHealth = MutableStateFlow(false)
    val isCheckingHealth: StateFlow<Boolean> = _isCheckingHealth.asStateFlow()

    private val _cacheCount = MutableStateFlow(manager.cacheManager.totalCachedEntries())
    val cacheCount: StateFlow<Int> = _cacheCount.asStateFlow()

    fun refreshCacheCount() {
        _cacheCount.value = manager.cacheManager.totalCachedEntries()
    }

    fun previewManifestUrl(rawUrl: String) {
        viewModelScope.launch {
            _isPreviewLoading.value = true
            _previewError.value = null
            _preview.value = null
            val res = manager.installationManager.previewInstall(rawUrl)
            res.onSuccess { p ->
                _preview.value = p
            }.onFailure { err ->
                _previewError.value = err.message ?: "Failed to load addon manifest"
            }
            _isPreviewLoading.value = false
        }
    }

    fun clearPreview() {
        _preview.value = null
        _previewError.value = null
    }

    fun confirmInstall(preview: AddonInstallPreview, customName: String? = null) {
        viewModelScope.launch {
            val res = manager.installationManager.confirmInstall(preview, customName)
            res.onSuccess { addon ->
                _preview.value = null
                _previewError.value = null
                _actionMessage.value = "Installed ${addon.displayTitle}"
            }.onFailure { err ->
                _previewError.value = err.message ?: "Installation failed"
            }
        }
    }

    fun toggleAddon(manifestUrl: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleAddon(manifestUrl, enabled)
        }
    }

    fun uninstallAddon(manifestUrl: String) {
        viewModelScope.launch {
            repository.removeAddon(manifestUrl)
            _actionMessage.value = "Addon removed"
        }
    }

    fun refreshAddon(manifestUrl: String) {
        viewModelScope.launch {
            val addon = uiState.value.addons.firstOrNull { it.manifestUrl == manifestUrl } ?: return@launch
            val report = manager.healthChecker.checkAddon(addon)
            _healthReports.value = _healthReports.value + (manifestUrl to report)
            if (report.isOnline) {
                repository.refreshAddon(manifestUrl)
                _actionMessage.value = "${addon.displayTitle} updated (${report.latencyMs} ms)"
            } else {
                _actionMessage.value = "${addon.displayTitle}: ${report.errorMessage ?: "Unavailable"}"
            }
        }
    }

    fun checkAllHealth() {
        viewModelScope.launch {
            _isCheckingHealth.value = true
            val reports = manager.healthChecker.checkAllEnabled()
            _healthReports.value = reports.associateBy { it.manifestUrl }
            _isCheckingHealth.value = false
        }
    }

    fun adjustPriority(addon: ManagedAddon, delta: Int) {
        viewModelScope.launch {
            repository.setAddonPriority(addon.manifestUrl, addon.priority + delta)
        }
    }

    fun toggleAddonResource(addon: ManagedAddon, resource: String) {
        viewModelScope.launch {
            val supported = addon.manifest?.resources?.map { it.name.lowercase() }?.distinct().orEmpty()
            val current = if (addon.enabledResources.isEmpty()) supported.toSet() else addon.enabledResources.toMutableSet()
            val norm = resource.lowercase()
            val updated = if (norm in current) current - norm else current + norm
            repository.setAddonEnabledResources(addon.manifestUrl, updated)
        }
    }

    fun setGlobalResourceEnabled(resource: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { s ->
                val next = if (enabled) s.enabledResourceTypes + resource else s.enabledResourceTypes - resource
                s.copy(enabledResourceTypes = next)
            }
        }
    }

    fun setConnectionTimeoutMs(timeoutMs: Long) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(connectionTimeoutMs = timeoutMs) }
        }
    }

    fun setAutoStreamRefresh(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(autoStreamRefresh = enabled) }
        }
    }

    fun setPreferHindiSubtitles(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(preferHindiSubtitles = enabled) }
        }
    }

    fun clearAddonCache() {
        manager.cacheManager.clearAll()
        refreshCacheCount()
        _actionMessage.value = "Add-on cache cleared"
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }
}
