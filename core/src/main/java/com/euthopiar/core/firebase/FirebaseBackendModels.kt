package com.euthopiar.core.firebase

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

@Serializable
data class RemoteProviderConfig(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val priority: Int = 100,
    val supportedTypes: List<String> = listOf("movie", "series"),
    val timeoutMs: Long = 8_000L,
    val healthStatus: String = "ACTIVE",
    val averageLatencyMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

@Serializable
data class RemoteAddonEntry(
    val id: String,
    val name: String,
    val manifestUrl: String,
    val enabled: Boolean = true,
    val priority: Int = 100,
    val verified: Boolean = true,
    val supportedTypes: List<String> = listOf("movie", "series")
)

@Serializable
data class FirebaseFeatureFlags(
    val enableFirebaseProviderSync: Boolean = true,
    val enableNextEpisodePrefetch: Boolean = true,
    val fastStartDiscoveryWindowMs: Long = 900L,
    val maxConcurrentProviders: Int = 6,
    val streamUrlCacheTtlMs: Long = 10 * 60 * 1000L,
    val enableCrashlyticsCollection: Boolean = true
)

/**
 * Zero-latency in-memory bridge populated by Firebase Firestore & Remote Config.
 * Prevents Firestore network reads on individual movie/episode clicks while allowing
 * real-time remote provider configuration updates without an APK release.
 */
object FirebaseProviderRegistryBridge {
    private val _providerConfigs = MutableStateFlow<Map<String, RemoteProviderConfig>>(emptyMap())
    val providerConfigs: StateFlow<Map<String, RemoteProviderConfig>> = _providerConfigs.asStateFlow()

    private val _featureFlags = MutableStateFlow(FirebaseFeatureFlags())
    val featureFlags: StateFlow<FirebaseFeatureFlags> = _featureFlags.asStateFlow()

    private val _remoteAddons = MutableStateFlow<List<RemoteAddonEntry>>(emptyList())
    val remoteAddons: StateFlow<List<RemoteAddonEntry>> = _remoteAddons.asStateFlow()

    @Volatile
    var onProviderHealthMetric: ((providerId: String, durationMs: Long, isSuccess: Boolean, error: String?) -> Unit)? = null

    fun applyProviderConfigs(configs: List<RemoteProviderConfig>) {
        if (configs.isEmpty()) return
        _providerConfigs.value = configs.associateBy { it.id.lowercase() }
    }

    fun applyFeatureFlags(flags: FirebaseFeatureFlags) {
        _featureFlags.value = flags
    }

    fun applyRemoteAddons(addons: List<RemoteAddonEntry>) {
        _remoteAddons.value = addons
    }

    fun getFlags(): FirebaseFeatureFlags = _featureFlags.value

    fun getProviderConfig(providerId: String): RemoteProviderConfig? {
        val clean = providerId.lowercase().substringAfter(':')
        return _providerConfigs.value[providerId.lowercase()] ?: _providerConfigs.value[clean]
    }

    fun isProviderRemotelyDisabled(providerId: String): Boolean {
        val cfg = getProviderConfig(providerId) ?: return false
        return !cfg.enabled
    }

    fun resolvePriority(providerId: String, fallbackPriority: Int = 100): Int =
        getProviderConfig(providerId)?.priority ?: fallbackPriority

    fun resolveTimeoutMs(providerId: String, fallbackTimeoutMs: Long = 8_000L): Long =
        getProviderConfig(providerId)?.timeoutMs?.coerceIn(3_000L, 25_000L) ?: fallbackTimeoutMs

    fun resetForTesting() {
        _providerConfigs.value = emptyMap()
        _featureFlags.value = FirebaseFeatureFlags()
        _remoteAddons.value = emptyList()
    }
}
