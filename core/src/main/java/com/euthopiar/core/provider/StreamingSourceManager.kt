package com.euthopiar.core.provider

import com.euthopiar.core.model.MediaDetail
import com.euthopiar.core.model.MediaItem
import com.euthopiar.core.model.MediaType
import com.euthopiar.core.model.StreamContainer
import com.euthopiar.core.provider.custom.CustomStreamProvider
import com.euthopiar.core.provider.metadata.StreamingMetadataManager
import com.euthopiar.core.provider.wikimedia.WikimediaCommonsProvider
import com.euthopiar.core.registry.PluginRegistry
import com.euthopiar.core.streams.StreamItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * High-performance, modular streaming source manager.
 * Coordinates authorized, public-domain, creative commons, and custom streaming providers.
 * Manages source discovery, health probing, multi-provider search, stream resolution, and automatic fallback.
 */
class StreamingSourceManager private constructor() {

    private val providers = CopyOnWriteArrayList<StreamingProvider>()
    private val disabledProviderIds = ConcurrentHashMap.newKeySet<String>()
    private val statsMap = ConcurrentHashMap<String, ProviderStats>()

    val metadataManager: StreamingMetadataManager by lazy { StreamingMetadataManager.getInstance() }
    val wikimediaCommonsProvider: WikimediaCommonsProvider by lazy { WikimediaCommonsProvider() }
    val customStreamProvider: CustomStreamProvider by lazy { CustomStreamProvider() }
    val castleTvProvider: com.euthopiar.core.provider.castle.CastleTvProvider by lazy { com.euthopiar.core.provider.castle.CastleTvProvider() }
    val jellyfinProvider: com.euthopiar.core.provider.media.JellyfinMediaServerProvider by lazy { com.euthopiar.core.provider.media.JellyfinMediaServerProvider() }

    init {
        // Register default official and authorized streaming source providers
        registerProvider(wikimediaCommonsProvider)
        registerProvider(customStreamProvider)
        registerProvider(castleTvProvider)
        registerProvider(jellyfinProvider)

        // Also register with UniversalPlugin registry for catalog and search visibility
        PluginRegistry.Default.registerPlugin(wikimediaCommonsProvider)
    }

    /**
     * Reference to the dedicated Content Providers system (Catalog, Search, Details).
     */
    val contentProviderRegistry: com.euthopiar.core.provider.catalog.ContentProviderRegistry
        get() = com.euthopiar.core.provider.catalog.ContentProviderRegistry.getInstance()

    /**
     * Reference to the dedicated Streaming Sources system (Playable Streams).
     */
    val streamingSourceRegistry: com.euthopiar.core.provider.source.StreamingSourceRegistry
        get() = com.euthopiar.core.provider.source.StreamingSourceRegistry.getInstance()

    fun registerProvider(provider: StreamingProvider) {
        val existingIndex = providers.indexOfFirst { it.id == provider.id }
        if (existingIndex >= 0) {
            providers[existingIndex] = provider
        } else {
            providers.add(provider)
        }
    }

    fun unregisterProvider(id: String) {
        providers.removeAll { it.id == id }
    }

    fun getProviders(): List<StreamingProvider> = providers.toList()

    fun getEnabledProviders(): List<StreamingProvider> {
        return providers.filter { it.isEnabled && !disabledProviderIds.contains(it.id) }
    }

    fun isProviderEnabled(id: String): Boolean {
        val p = providers.find { it.id == id } ?: return false
        return p.isEnabled && !disabledProviderIds.contains(id)
    }

    fun setProviderEnabled(id: String, enabled: Boolean) {
        if (enabled) {
            disabledProviderIds.remove(id)
        } else {
            disabledProviderIds.add(id)
        }
    }

    fun recordRequestOutcome(
        providerId: String,
        durationMs: Long,
        isSuccess: Boolean,
        errorMessage: String? = null
    ) {
        val provider = providers.find { it.id == providerId }
        val name = provider?.name ?: providerId
        val languages = provider?.supportedLanguages ?: listOf("en")
        val enabled = isProviderEnabled(providerId)

        runCatching {
            com.euthopiar.core.firebase.FirebaseProviderRegistryBridge.onProviderHealthMetric
                ?.invoke(providerId, durationMs, isSuccess, errorMessage)
        }

        statsMap.compute(providerId) { _, current ->
            val prev = current ?: ProviderStats(
                providerId = providerId,
                name = name,
                enabled = enabled,
                supportedLanguages = languages
            )
            val total = prev.totalRequests + 1
            val successful = if (isSuccess) prev.successfulRequests + 1 else prev.successfulRequests
            val newAvg = if (prev.totalRequests == 0L) durationMs else ((prev.averageResponseTimeMs * prev.totalRequests) + durationMs) / total
            val newHealth = when {
                !isSuccess && errorMessage != null -> ProviderHealth(status = ProviderStatus.DEGRADED, latencyMs = durationMs, errorMessage = errorMessage)
                isSuccess -> ProviderHealth(status = ProviderStatus.ACTIVE, latencyMs = durationMs)
                else -> prev.health
            }
            prev.copy(
                enabled = enabled,
                health = newHealth,
                lastSuccessfulResponseMs = if (isSuccess) System.currentTimeMillis() else prev.lastSuccessfulResponseMs,
                averageResponseTimeMs = newAvg,
                totalRequests = total,
                successfulRequests = successful,
                lastError = if (!isSuccess) errorMessage ?: "Request failed" else prev.lastError
            )
        }
    }

    fun recordSuccess(providerId: String, durationMs: Long) {
        recordRequestOutcome(providerId = providerId, durationMs = durationMs, isSuccess = true, errorMessage = null)
    }

    fun recordFailure(providerId: String, durationMs: Long, reason: String) {
        recordRequestOutcome(providerId = providerId, durationMs = durationMs, isSuccess = false, errorMessage = reason)
    }

    fun getHealthSnapshot(): Map<String, ProviderStats> {
        val snapshot = LinkedHashMap<String, ProviderStats>()
        providers.forEach { provider ->
            snapshot[provider.id] = getProviderStats(provider.id)
        }
        statsMap.forEach { (id, stats) ->
            snapshot.putIfAbsent(id, stats)
        }
        return snapshot
    }

    fun getProviderStats(providerId: String): ProviderStats {
        return statsMap[providerId] ?: run {
            val provider = providers.find { it.id == providerId }
            ProviderStats(
                providerId = providerId,
                name = provider?.name ?: providerId,
                enabled = isProviderEnabled(providerId),
                supportedLanguages = provider?.supportedLanguages ?: listOf("en")
            )
        }
    }

    fun getAllProviderStats(): List<ProviderStats> {
        return providers.map { getProviderStats(it.id) }
    }

    /**
     * Probes all registered providers for connectivity and health status.
     */
    suspend fun discoverAndCheckProviders(): Map<String, ProviderHealth> = withContext(Dispatchers.IO) {
        coroutineScope {
            providers.map { provider ->
                async {
                    val health = withTimeoutOrNull(8000L) {
                        provider.checkHealth()
                    } ?: ProviderHealth(status = ProviderStatus.OFFLINE, errorMessage = "Timeout")
                    provider.id to health
                }
            }.awaitAll().toMap()
        }
    }

    /**
     * Executes federated search across all enabled providers.
     */
    suspend fun searchAll(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext emptyList()

        val activeProviders = getEnabledProviders().filter { it.capabilities.supportsSearch }
        coroutineScope {
            activeProviders.map { provider ->
                async {
                    runCatching {
                        withTimeoutOrNull(10_000L) {
                            provider.search(cleanQuery)
                        } ?: emptyList()
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten().distinctBy { it.id }
        }
    }

    /**
     * Concurrently queries all enabled providers for playable streams.
     */
    suspend fun resolveStreams(
        mediaId: String,
        normType: String,
        title: String? = null,
        year: Int? = null,
        season: Int? = null,
        episode: Int? = null,
        imdbId: String? = null
    ): List<StreamItem> = withContext(Dispatchers.IO) {
        val activeProviders = getEnabledProviders()
        coroutineScope {
            activeProviders.map { provider ->
                async {
                    runCatching {
                        withTimeoutOrNull(15_000L) {
                            provider.getStreamItems(
                                mediaId = mediaId,
                                season = season,
                                episode = episode,
                                title = title,
                                year = year
                            )
                        } ?: emptyList()
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }
    }

    /**
     * Selects the highest priority, healthy, and most reliable stream for immediate playback.
     * - Strictly requires a verified match score >= 0.60 and non-expired signed URLs.
     * - Excludes 4K/2160p/1440p/2K/HDR/Dolby Vision from automatic selection (max 1080p).
     * - Prioritizes verified Hindi audio > verified multi-audio with Hindi > original language,
     *   then provider health/responsiveness, then 1080p > 720p > 480p.
     */
    fun selectBestStream(streams: List<StreamItem>): StreamItem? {
        val eligible = streams.filter { stream ->
            val url = stream.playableDirectUrl
            url != null &&
                !isSignedUrlExpired(url) &&
                stream.matchScore >= 0.60 &&
                isAutoSelectQualityEligible(stream)
        }
        if (eligible.isEmpty()) return null

        return eligible.maxWithOrNull(
            compareBy<StreamItem> { stream ->
                val verified = stream.verifiedAudioLanguages.map { it.lowercase() }
                val declared = stream.audioLanguages.map { it.lowercase() }
                val hasVerifiedHindi = verified.any { it == "hi" || it == "hin" || it.contains("hindi") }
                val hasDeclaredHindi = declared.any { it == "hi" || it == "hin" || it.contains("hindi") }
                when {
                    hasVerifiedHindi && verified.size == 1 -> 30
                    hasVerifiedHindi -> 20
                    hasDeclaredHindi -> 5
                    else -> 0
                }
            }.thenBy { stream ->
                val stats = statsMap[stream.addonId] ?: statsMap[stream.addonId.substringAfter(':')]
                if (stats == null) {
                    0
                } else {
                    val statusScore = when (stats.health.status) {
                        ProviderStatus.ACTIVE, ProviderStatus.PLAYBACK_SUPPORTED -> 2
                        ProviderStatus.DEGRADED, ProviderStatus.PROVIDER_ERROR -> -2
                        ProviderStatus.OFFLINE, ProviderStatus.PROVIDER_BLOCKED, ProviderStatus.AUTHORIZATION_REQUIRED -> -5
                        else -> 0
                    }
                    val ratePenalty = if (stats.totalRequests >= 3 && stats.successfulRequests * 100 / stats.totalRequests < 40) -2 else 0
                    statusScore + ratePenalty
                }
            }.thenBy { stream ->
                when (stream.quality?.uppercase()) {
                    "1080P", "FHD" -> 90
                    "720P", "HD" -> 80
                    "480P", "SD" -> 60
                    else -> 50
                }
            }.thenBy { stream ->
                when (stream.container) {
                    StreamContainer.HLS -> 20
                    StreamContainer.DASH -> 18
                    StreamContainer.MP4 -> 15
                    StreamContainer.WEBM -> 12
                    else -> 10
                }
            }.thenBy { stream ->
                val stats = statsMap[stream.addonId] ?: statsMap[stream.addonId.substringAfter(':')]
                val avgLatency = stats?.averageResponseTimeMs ?: 2000L
                -avgLatency.coerceIn(0L, 20_000L)
            }.thenBy { stream ->
                stream.matchScore
            }
        )
    }

    /**
     * Automatic fallback: returns the next best candidate stream excluding failed URLs.
     */
    fun getNextFallbackStream(failedUrl: String, allStreams: List<StreamItem>): StreamItem? {
        val candidates = allStreams.filter { it.playableDirectUrl != null && it.playableDirectUrl != failedUrl }
        return selectBestStream(candidates)
    }

    companion object {
        private val EXCLUDED_4K_HDR_REGEX = Regex("""(?i)\b(?:4k|uhd|2160p?|1440p?|2k|hdr10\+?|hdr|dolby[\s._-]*vision|dovi|dv)\b""")
        private val SIGNED_EXP_PARAM_REGEX = Regex("""(?i)(?:^|[?&])(exp|expires|expire|e)=([0-9]{10,13})(?:&|$)""")
        private val AMZ_DATE_REGEX = Regex("""(?i)(?:^|[?&])x-amz-date=([0-9]{8}T[0-9]{6}Z)(?:&|$)""")
        private val AMZ_EXPIRES_REGEX = Regex("""(?i)(?:^|[?&])x-amz-expires=([0-9]{1,7})(?:&|$)""")

        fun isAutoSelectQualityEligible(stream: StreamItem): Boolean {
            val text = listOfNotNull(stream.quality, stream.name, stream.title, stream.filename, stream.description)
                .joinToString(" ")
            return !EXCLUDED_4K_HDR_REGEX.containsMatchIn(text)
        }

        fun isSignedUrlExpired(
            url: String?,
            nowMs: Long = System.currentTimeMillis(),
            leewaySeconds: Long = 30L
        ): Boolean {
            if (url.isNullOrBlank()) return false
            val nowSec = nowMs / 1000L

            AMZ_DATE_REGEX.find(url)?.let { dateMatch ->
                AMZ_EXPIRES_REGEX.find(url)?.let { expMatch ->
                    val rawDate = dateMatch.groupValues[1]
                    val expSec = expMatch.groupValues[1].toLongOrNull()
                    if (expSec != null) {
                        val signedSec = parseBasicIsoUtcSeconds(rawDate)
                        if (signedSec != null && signedSec + expSec <= nowSec + leewaySeconds) {
                            return true
                        }
                    }
                }
            }

            SIGNED_EXP_PARAM_REGEX.findAll(url).forEach { match ->
                val rawVal = match.groupValues[2].toLongOrNull() ?: return@forEach
                val expSec = if (rawVal >= 1_000_000_000_000L) rawVal / 1000L else rawVal
                if (expSec in 1_000_000_000L..(nowSec + leewaySeconds)) {
                    return true
                }
            }
            return false
        }

        private fun parseBasicIsoUtcSeconds(isoBasic: String): Long? {
            return try {
                val fmt = java.text.SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }
                fmt.parse(isoBasic)?.time?.div(1000L)
            } catch (_: Throwable) {
                null
            }
        }

        @Volatile
        private var instance: StreamingSourceManager? = null

        fun getInstance(): StreamingSourceManager {
            return instance ?: synchronized(this) {
                instance ?: StreamingSourceManager().also { instance = it }
            }
        }
    }
}
