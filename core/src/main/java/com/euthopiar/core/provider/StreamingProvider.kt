package com.euthopiar.core.provider

import com.euthopiar.core.model.MediaDetail
import com.euthopiar.core.model.MediaItem
import com.euthopiar.core.model.MediaType
import com.euthopiar.core.streams.StreamItem

enum class ProviderStatus(val displayName: String) {
    ACTIVE("Active"),
    DEGRADED("Degraded"),
    OFFLINE("Offline"),
    CATALOG_SEARCH_AVAILABLE("Catalog Search Available"),
    PLAYBACK_SUPPORTED("Playback Supported"),
    PLAYBACK_UNAVAILABLE("Playback Unavailable"),
    AUTHORIZATION_REQUIRED("Authorization Required"),
    PROVIDER_BLOCKED("Provider Blocked"),
    PROVIDER_ERROR("Provider Error")
}

data class ProviderHealth(
    val status: ProviderStatus = ProviderStatus.ACTIVE,
    val latencyMs: Long = 0L,
    val errorMessage: String? = null
) {
    val isPlaybackReady: Boolean
        get() = status == ProviderStatus.ACTIVE || status == ProviderStatus.PLAYBACK_SUPPORTED
}

data class ProviderCapabilities(
    val supportsSearch: Boolean = true,
    val supportsDetails: Boolean = true,
    val supportsCatalog: Boolean = false,
    val supportsDirectPlayback: Boolean = true,
    val supportsSubtitles: Boolean = false
)

data class ProviderStats(
    val providerId: String,
    val name: String,
    val enabled: Boolean = true,
    val health: ProviderHealth = ProviderHealth(),
    val supportedLanguages: List<String> = listOf("en"),
    val lastSuccessfulResponseMs: Long? = null,
    val averageResponseTimeMs: Long = 0L,
    val totalRequests: Long = 0L,
    val successfulRequests: Long = 0L,
    val lastError: String? = null
)

/**
 * Base contract for modular streaming source providers.
 * Implementations provide discovery, metadata querying, and direct stream resolution.
 */
interface StreamingProvider {
    val id: String
    val name: String
    val description: String
    val isEnabled: Boolean
    val supportedTypes: Set<MediaType>
    val capabilities: ProviderCapabilities
    val supportedLanguages: List<String> get() = listOf("en")

    suspend fun checkHealth(): ProviderHealth = ProviderHealth(status = ProviderStatus.ACTIVE)

    suspend fun search(query: String): List<MediaItem>

    suspend fun getDetails(mediaId: String): MediaDetail?

    suspend fun getStreamItems(
        mediaId: String,
        season: Int? = null,
        episode: Int? = null,
        title: String? = null,
        year: Int? = null
    ): List<StreamItem>
}
