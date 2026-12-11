package com.euthopiar.core.streams

import com.euthopiar.core.addons.isCustomStremioAddonId
import com.euthopiar.core.js.JsPluginStorage
import com.euthopiar.core.js.PluginRuntime
import com.euthopiar.core.js.normalizePluginType
import com.euthopiar.core.js.pluginContentId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull

object StreamsRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _uiState = MutableStateFlow(StreamsUiState())
    val uiState: StateFlow<StreamsUiState> = _uiState.asStateFlow()

    private const val STREAM_CACHE_TTL_MS = 10 * 60 * 1000L // 10 minutes cache
    data class CachedStreams(
        val timestampMs: Long,
        val groups: List<AddonStreamGroup>
    )
    private val streamCache = object : android.util.LruCache<String, CachedStreams>(60) {}

    private var activeJob: Job? = null
    private var activeRequestKey: String? = null
    private var lastLoadedKey: String? = null

    // Session-level failed streams tracking to auto-hide non-working sources in active session
    val sessionFailedStreamKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    val sessionFailedReasons = java.util.concurrent.ConcurrentHashMap<String, String>()

    @Volatile
    var onSourceFailure: ((providerId: String, providerName: String, contentKey: String, reason: String, url: String?) -> Unit)? = null

    private fun isAutoPlayQualityEligible(stream: StreamItem): Boolean {
        val text = listOfNotNull(stream.quality, stream.name, stream.title, stream.filename, stream.description).joinToString(" ").lowercase()
        val is4kOr2k = Regex("""(?i)\b(?:4k|uhd|2160p?|1440p?|2k)\b""").containsMatchIn(text)
        val isHdrOrDv = Regex("""(?i)\b(?:hdr10\+?|hdr|dolby[\s._-]*vision|dovi|dv)\b""").containsMatchIn(text)
        return !is4kOr2k && !isHdrOrDv
    }

    fun recordFailedStream(urlOrId: String, reason: String) {
        val clean = urlOrId.trim()
        if (clean.isBlank()) return
        sessionFailedStreamKeys.add(clean)
        sessionFailedReasons[clean] = reason
        if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            com.euthopiar.core.backend.cache.SmartSourceCache.getInstance().markUrlFailed(clean)
        }
        android.util.Log.w("MovieHubStreaming", "Recorded non-working stream [$clean]: $reason")
        runCatching {
            onSourceFailure?.invoke(
                clean,
                clean,
                lastLoadedKey ?: activeRequestKey ?: "",
                reason,
                clean.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            )
        }

        _uiState.update { current ->
            val updatedGroups = current.groups.map { g ->
                val remaining = g.streams.filterNot { s ->
                    val sKey = s.playableDirectUrl ?: s.url ?: s.effectiveMagnetOrHash ?: s.addonId
                    sessionFailedStreamKeys.contains(sKey) || sessionFailedStreamKeys.contains(s.addonId)
                }
                g.copy(streams = remaining)
            }
            val allRemaining = updatedGroups.flatMap { it.streams }
            current.copy(
                groups = updatedGroups,
                autoPlayStream = current.autoPlayStream?.takeIf {
                    val k = it.playableDirectUrl ?: it.url ?: it.effectiveMagnetOrHash ?: it.addonId
                    !sessionFailedStreamKeys.contains(k) && isAutoPlayQualityEligible(it)
                } ?: allRemaining.firstOrNull { it.playableDirectUrl != null && isAutoPlayQualityEligible(it) }
            )
        }
    }

    fun clearSessionFailures() {
        sessionFailedStreamKeys.clear()
        sessionFailedReasons.clear()
    }

    fun canonicalContentKey(type: String, videoId: String, season: Int? = null, episode: Int? = null): String {
        val normType = normalizePluginType(type)
        val isCustomId = isCustomStremioAddonId(videoId)
        val isLiveTv = normType == "live" || normType == "channel" || normType == "live_tv" || (normType == "tv" && isCustomId)
        val cleanId = if (isLiveTv) videoId.trim() else pluginContentId(videoId, season, episode)
        val s = if (!isLiveTv && season != null && season >= 0) season.toString() else "0"
        val ep = if (!isLiveTv && episode != null && episode >= 0) episode.toString() else "0"
        return "$normType::$cleanId::$s::$ep"
    }

    fun canonicalContentKeyFromToken(token: String?): String? {
        if (token.isNullOrBlank()) return null
        val parts = token.split("::")
        if (parts.size < 4) return null
        val normType = normalizePluginType(parts[0])
        val videoId = parts[1]
        val season = parts[2].toIntOrNull()
        val episode = parts[3].toIntOrNull()
        return canonicalContentKey(normType, videoId, season, episode)
    }

    data class CanonicalMetadata(
        val imdbId: String? = null,
        val title: String? = null,
        val year: Int? = null,
        val originalLanguage: String? = null
    )
    private val canonicalMetadataMap = java.util.concurrent.ConcurrentHashMap<String, CanonicalMetadata>()

    @Volatile
    var lastSelectedStream: StreamItem? = null

    fun findStreamItem(url: String?, id: String? = null): StreamItem? {
        val selected = lastSelectedStream
        if (selected != null) {
            val cleanUrl = url?.trim()
            if (cleanUrl != null && (selected.playableDirectUrl == cleanUrl || selected.url == cleanUrl || selected.effectiveMagnetOrHash == cleanUrl)) {
                return selected
            }
        }
        if (url.isNullOrBlank() && id.isNullOrBlank()) return null
        val cleanUrl = url?.trim()
        val all = _uiState.value.groups.flatMap { it.streams }
        return all.firstOrNull { it.playableDirectUrl == cleanUrl || it.url == cleanUrl }
            ?: all.firstOrNull { it.effectiveMagnetOrHash == cleanUrl }
            ?: all.firstOrNull { id != null && (it.addonId == id || "${it.addonName}::${it.quality}::${it.playableDirectUrl ?: it.effectiveMagnetOrHash}" == id) }
            ?: all.firstOrNull { cleanUrl != null && (it.url?.contains(cleanUrl) == true || cleanUrl.contains(it.playableDirectUrl ?: "___")) }
    }

    fun requestToken(
        type: String,
        videoId: String,
        season: Int? = null,
        episode: Int? = null,
        title: String? = null,
        year: Int? = null,
        imdbId: String? = null
    ): String = "$type::$videoId::$season::$episode::$title::$year::$imdbId"

    private data class ProviderSnapshot(
        val scrapers: List<com.euthopiar.core.js.PluginScraper>,
        val addons: List<com.euthopiar.core.addons.ManagedAddon>,
        val nativeProviders: List<com.euthopiar.core.provider.StreamingProvider>,
        val nuvioScrapers: List<com.euthopiar.core.nuvio.NuvioScraperMeta>,
        val nuvioProvider: com.euthopiar.core.nuvio.NuvioProvider?
    ) {
        val isEmpty: Boolean get() = scrapers.isEmpty() && addons.isEmpty() && nativeProviders.isEmpty() && nuvioScrapers.isEmpty()
    }

    private fun getProviderSnapshot(normType: String, cleanTmdbId: String, isLiveTv: Boolean): ProviderSnapshot {
        val storage = JsPluginStorage.getInstanceOrNull()
        val rawScrapers = if (isLiveTv) emptyList() else (storage?.getEnabledScrapersForType(normType) ?: emptyList())
        val scrapers = rawScrapers.filterNot {
            it.id.contains("dahmer", ignoreCase = true) || it.name.contains("dahmer", ignoreCase = true) ||
            it.id.contains("dharma", ignoreCase = true) || it.name.contains("dharma", ignoreCase = true)
        }.sortedWith(
            compareByDescending<com.euthopiar.core.js.PluginScraper> {
                it.name.contains("4khdhub", ignoreCase = true) || it.id.contains("4khdhub", ignoreCase = true) ||
                it.name.contains("desiflix", ignoreCase = true) || it.id.contains("desiflix", ignoreCase = true) ||
                it.name.contains("moviesmod", ignoreCase = true) || it.id.contains("moviesmod", ignoreCase = true) ||
                it.name.contains("puretoons", ignoreCase = true) || it.id.contains("puretoons", ignoreCase = true)
            }.thenBy { it.name }
        )
        val addonRepo = com.euthopiar.core.addons.AddonRepository.getInstanceOrNull()
        val targetAddonType = if (isLiveTv) "live" else normType
        val rawAddons = (addonRepo?.getEnabledAddonsForType(targetAddonType, cleanTmdbId) ?: emptyList())
            .filterNot { addon ->
                val id = addon.manifest?.id ?: addon.displayTitle
                com.euthopiar.core.firebase.FirebaseProviderRegistryBridge.isProviderRemotelyDisabled(id)
            }
        val addons = rawAddons.sortedWith(
            compareByDescending<com.euthopiar.core.addons.ManagedAddon> {
                val id = it.manifest?.id ?: it.displayTitle
                com.euthopiar.core.firebase.FirebaseProviderRegistryBridge.resolvePriority(id, it.priority)
            }.thenByDescending {
                it.displayTitle.contains("Torrentio", ignoreCase = true) ||
                it.manifest?.id?.contains("torrentio", ignoreCase = true) == true
            }.thenByDescending {
                it.displayTitle.contains("MediaFusion", ignoreCase = true) ||
                it.manifest?.id?.contains("mediafusion", ignoreCase = true) == true
            }.thenByDescending {
                it.displayTitle.contains("Plavio", ignoreCase = true) ||
                it.manifest?.id?.contains("plavio", ignoreCase = true) == true
            }
        )
        val nativeProviders = try {
            com.euthopiar.core.provider.StreamingSourceManager.getInstance().getEnabledProviders().filter { provider ->
                // STRICT SEPARATION: Only query providers authorized and capable of direct media playback.
                // Catalog-only providers (e.g. HDHub4u) are excluded from stream resolution groups.
                provider.capabilities.supportsDirectPlayback &&
                when (normType) {
                    "movie", "movies" -> provider.supportedTypes.contains(com.euthopiar.core.model.MediaType.MOVIE)
                    "tv", "series" -> provider.supportedTypes.contains(com.euthopiar.core.model.MediaType.TV_SERIES)
                    "live", "live_tv", "channel" -> provider.supportedTypes.contains(com.euthopiar.core.model.MediaType.LIVE_TV)
                    else -> true
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
        val nuvioProvider = com.euthopiar.core.nuvio.NuvioProvider.getInstanceOrNull()
        val nuvioScrapers = if (isLiveTv) emptyList() else (nuvioProvider?.getEnabledScrapersForType(normType) ?: emptyList())

        return ProviderSnapshot(scrapers, addons, nativeProviders, nuvioScrapers, nuvioProvider)
    }

    fun load(
        type: String,
        videoId: String,
        season: Int? = null,
        episode: Int? = null,
        title: String? = null,
        year: Int? = null,
        forceRefresh: Boolean = false,
        originalLanguage: String? = null,
        imdbId: String? = null
    ) {
        val contentKey = canonicalContentKey(type, videoId, season, episode)
        val requestToken = requestToken(type, videoId, season, episode, title, year, imdbId)
        val currentState = _uiState.value

        // Enrich canonical metadata map
        val existingMeta = canonicalMetadataMap[contentKey]
        val mergedImdbId = imdbId?.takeIf { it.isNotBlank() } ?: existingMeta?.imdbId
        val mergedTitle = title?.takeIf { it.isNotBlank() } ?: existingMeta?.title
        val mergedYear = year ?: existingMeta?.year
        canonicalMetadataMap[contentKey] = CanonicalMetadata(
            imdbId = mergedImdbId,
            title = mergedTitle,
            year = mergedYear,
            originalLanguage = originalLanguage ?: existingMeta?.originalLanguage
        )

        if (!forceRefresh) {
            // Check if already loaded with available streams for this canonical content
            if (lastLoadedKey == contentKey && currentState.groups.any { it.streams.isNotEmpty() }) {
                if (currentState.requestToken != requestToken) {
                    _uiState.value = currentState.copy(requestToken = requestToken)
                }
                return
            }

            // Check if actively fetching for this exact canonical content; reuse in-flight execution
            if (activeRequestKey == contentKey && activeJob?.isActive == true) {
                return
            }
        } else {
            clearSessionFailures()
        }

        val cached = if (!forceRefresh) (streamCache.get(contentKey) ?: streamCache.get(requestToken)) else null
        val now = System.currentTimeMillis()
        if (cached != null && (now - cached.timestampMs) < STREAM_CACHE_TTL_MS && cached.groups.any { it.streams.isNotEmpty() }) {
            val filteredGroups = cached.groups.map { g ->
                g.copy(
                    streams = g.streams.filterNot { s ->
                        val sKey = s.playableDirectUrl ?: s.url ?: s.effectiveMagnetOrHash ?: s.addonId
                        sessionFailedStreamKeys.contains(sKey) ||
                            sessionFailedStreamKeys.contains(s.addonId) ||
                            com.euthopiar.core.provider.StreamingSourceManager.isSignedUrlExpired(s.playableDirectUrl)
                    }
                )
            }
            val allCached = filteredGroups.flatMap { it.streams }
            if (allCached.isNotEmpty()) {
                _uiState.value = StreamsUiState(
                    requestToken = requestToken,
                    groups = filteredGroups,
                    isAnyLoading = false,
                    autoPlayStream = com.euthopiar.core.provider.StreamingSourceManager.getInstance().selectBestStream(allCached)
                        ?: allCached.firstOrNull { it.playableDirectUrl != null && isAutoPlayQualityEligible(it) },
                    emptyStateReason = null
                )
                lastLoadedKey = contentKey
                activeRequestKey = null
                return
            } else {
                streamCache.remove(contentKey)
                streamCache.remove(requestToken)
            }
        }

        lastLoadedKey = contentKey
        activeRequestKey = contentKey
        activeJob?.cancel()
        _uiState.value = StreamsUiState(requestToken = requestToken, isAnyLoading = true)

        val normType = normalizePluginType(type)
        val isCustomId = isCustomStremioAddonId(videoId)
        val isLiveTv = normType == "live" || normType == "channel" || normType == "live_tv" || (normType == "tv" && isCustomId)
        val cleanTmdbId = if (isLiveTv) videoId.trim() else pluginContentId(videoId, season, episode)
        val effectiveOriginalLanguage = originalLanguage ?: if (normType == "anime") "ja" else null

        activeJob = scope.launch {
            // Cold-start initialization guard: if storage or repos haven't finished loading, wait briefly
            var snapshot = getProviderSnapshot(normType, cleanTmdbId, isLiveTv)
            if (snapshot.isEmpty) {
                withTimeoutOrNull(1500L) {
                    val storage = JsPluginStorage.getInstanceOrNull()
                    val addonRepo = com.euthopiar.core.addons.AddonRepository.getInstanceOrNull()
                    storage?.ensureInitialized()
                    addonRepo?.initialize()
                }
                snapshot = getProviderSnapshot(normType, cleanTmdbId, isLiveTv)
            }

            val scrapers = snapshot.scrapers
            val addons = snapshot.addons
            val nativeProviders = snapshot.nativeProviders
            val nuvioScrapers = snapshot.nuvioScrapers
            val nuvioProvider = snapshot.nuvioProvider

            android.util.Log.d(
                "MovieHubStreaming",
                "StreamsRepository.load: normType=$normType, videoId=$cleanTmdbId, season=$season, episode=$episode, title=$title, year=$year, imdbId=$mergedImdbId, scrapers=${scrapers.size}, nuvio=${nuvioScrapers.size}, addons=${addons.size}, nativeProviders=${nativeProviders.size}"
            )

            if (snapshot.isEmpty) {
                _uiState.value = StreamsUiState(
                    requestToken = requestToken,
                    isAnyLoading = false,
                    emptyStateReason = StreamsEmptyStateReason.NoCompatibleAddons
                )
                return@launch
            }

            // Initialize placeholder loading groups for all providers
            val scraperGroups = scrapers.map { scraper ->
                AddonStreamGroup(
                    addonName = scraper.name,
                    addonId = "plugin:${scraper.id}",
                    streams = emptyList(),
                    isLoading = true
                )
            }
            val nuvioGroups = nuvioScrapers.map { scraper ->
                AddonStreamGroup(
                    addonName = "Nuvio • ${scraper.name}",
                    addonId = "nuvio:${scraper.id}",
                    streams = emptyList(),
                    isLoading = true
                )
            }
            val nativeGroups = nativeProviders.map { provider ->
                AddonStreamGroup(
                    addonName = provider.name,
                    addonId = "native:${provider.id}",
                    streams = emptyList(),
                    isLoading = true
                )
            }
            val addonGroups = addons.map { addon ->
                AddonStreamGroup(
                    addonName = addon.displayTitle,
                    addonId = addon.streamAddonInstanceId(addon.manifest?.id ?: addon.displayTitle),
                    streams = emptyList(),
                    isLoading = true
                )
            }
            val torrentioGroups = addonGroups.filter {
                it.addonName.contains("Torrentio", ignoreCase = true) || it.addonId.contains("torrentio", ignoreCase = true)
            }
            val mediafusionGroups = addonGroups.filter {
                it.addonName.contains("MediaFusion", ignoreCase = true) || it.addonId.contains("mediafusion", ignoreCase = true)
            }
            val plaviohdGroups = addonGroups.filter {
                it.addonName.contains("Plavio", ignoreCase = true) || it.addonId.contains("plavio", ignoreCase = true)
            }
            val otherAddonGroups = addonGroups.filterNot {
                it.addonName.contains("Torrentio", ignoreCase = true) || it.addonId.contains("torrentio", ignoreCase = true) ||
                it.addonName.contains("MediaFusion", ignoreCase = true) || it.addonId.contains("mediafusion", ignoreCase = true) ||
                it.addonName.contains("Plavio", ignoreCase = true) || it.addonId.contains("plavio", ignoreCase = true)
            }
            val initialGroups = torrentioGroups + mediafusionGroups + plaviohdGroups + scraperGroups + nuvioGroups + nativeGroups + otherAddonGroups

            _uiState.value = StreamsUiState(
                requestToken = requestToken,
                groups = initialGroups,
                isAnyLoading = true,
                emptyStateReason = null
            )

            val baseId = if (isLiveTv || isCustomId) cleanTmdbId else cleanTmdbId.substringBefore(':')
            val isTv = !isLiveTv && (normType == "series" || normType == "tv")

            val canonicalTmdbId: String
            val effectiveImdbId: String?
            val effectiveTitle: String?
            val effectiveYear: Int?
            var cachedEnriched: com.euthopiar.core.util.TmdbBridge.EnrichedMetadata? = null

            if (isLiveTv || isCustomId) {
                canonicalTmdbId = cleanTmdbId
                effectiveImdbId = null
                effectiveTitle = mergedTitle
                effectiveYear = mergedYear
            } else {
                var resolvedTmdbId = if (baseId.startsWith("tt")) {
                    com.euthopiar.core.util.TmdbBridge.findTmdbIdByImdb(
                        client = com.euthopiar.core.network.DohDns.metadataClient,
                        imdbId = baseId,
                        isTv = isTv
                    ) ?: baseId
                } else {
                    baseId
                }

                if (resolvedTmdbId.startsWith("mal:", ignoreCase = true) ||
                    resolvedTmdbId.startsWith("jikan:", ignoreCase = true) ||
                    (!resolvedTmdbId.all { it.isDigit() } && !resolvedTmdbId.startsWith("tt"))
                ) {
                    if (!mergedTitle.isNullOrBlank()) {
                        val searched = com.euthopiar.core.util.TmdbBridge.searchTmdbId(
                            client = com.euthopiar.core.network.DohDns.metadataClient,
                            title = mergedTitle,
                            year = mergedYear,
                            isTv = isTv
                        )
                        if (searched != null) {
                            resolvedTmdbId = searched
                        }
                    }
                }

                canonicalTmdbId = resolvedTmdbId

                val canonicalImdbId = when {
                    !mergedImdbId.isNullOrBlank() && mergedImdbId.startsWith("tt") -> mergedImdbId
                    baseId.startsWith("tt") -> baseId
                    canonicalTmdbId.all { it.isDigit() } -> com.euthopiar.core.util.TmdbBridge.resolveImdbId(
                        tmdbId = canonicalTmdbId,
                        isTv = isTv
                    )
                    else -> null
                }

                cachedEnriched = com.euthopiar.core.util.TmdbBridge.getCachedEnrichedDetails(canonicalTmdbId, isTv = isTv)
                if (cachedEnriched == null && (canonicalTmdbId.all { it.isDigit() } || canonicalTmdbId.startsWith("tt"))) {
                    cachedEnriched = withTimeoutOrNull(2500L) {
                        com.euthopiar.core.util.TmdbBridge.fetchEnrichedDetails(
                            client = com.euthopiar.core.network.DohDns.metadataClient,
                            tmdbId = canonicalTmdbId,
                            isTv = isTv,
                            providerName = "tmdb"
                        )
                    }
                }

                effectiveImdbId = canonicalImdbId?.takeIf { it.startsWith("tt") }
                    ?: cachedEnriched?.imdbId?.takeIf { it.startsWith("tt") }
                    ?: if (canonicalTmdbId.all { it.isDigit() }) {
                        com.euthopiar.core.util.TmdbBridge.resolveImdbId(
                            tmdbId = canonicalTmdbId,
                            isTv = isTv
                        )
                    } else null
                effectiveTitle = mergedTitle ?: cachedEnriched?.title
                effectiveYear = mergedYear ?: cachedEnriched?.year

                // Update metadata store with newly resolved values
                canonicalMetadataMap[contentKey] = CanonicalMetadata(
                    imdbId = effectiveImdbId,
                    title = effectiveTitle,
                    year = effectiveYear,
                    originalLanguage = effectiveOriginalLanguage
                )
            }

            val isAnime = !isLiveTv && (normType == "anime" || effectiveOriginalLanguage.equals("ja", ignoreCase = true))
            val absoluteEpisode = if (!isLiveTv && season != null && episode != null) {
                val shouldCalculate = isAnime || (cachedEnriched?.isAnime == true)
                if (shouldCalculate) {
                    com.euthopiar.core.util.TmdbBridge.resolveAnimeAbsoluteEpisode(
                        tmdbId = canonicalTmdbId,
                        imdbId = effectiveImdbId,
                        season = season,
                        episode = episode,
                        seasonEpisodeCounts = cachedEnriched?.seasonEpisodeCounts ?: emptyMap()
                    )
                } else null
            } else null

            val effectiveAddonId = effectiveImdbId ?: canonicalTmdbId
            val addonStreamId = if (!isLiveTv && season != null && episode != null && season >= 0) "$effectiveAddonId:$season:$episode" else effectiveAddonId

            val streamHints = cachedEnriched?.toMatchHints(
                isTv = isTv,
                season = season,
                episode = episode,
                absoluteEpisode = absoluteEpisode
            ) ?: com.euthopiar.core.model.MatchHints(
                tmdbId = canonicalTmdbId.toIntOrNull() ?: 0,
                imdbId = effectiveImdbId,
                type = if (isAnime) com.euthopiar.core.model.ContentType.ANIME else if (isTv) com.euthopiar.core.model.ContentType.TV_SERIES else com.euthopiar.core.model.ContentType.MOVIE,
                titles = setOfNotNull(effectiveTitle).filter { it.isNotBlank() }.toSet(),
                year = effectiveYear,
                season = season,
                episode = episode,
                absoluteEpisode = absoluteEpisode
            )

            fun updateGroupResult(addonId: String, streams: List<StreamItem>, error: String?) {
                val cleanStreams = streams.filterNot { s ->
                    val sKey = s.playableDirectUrl ?: s.url ?: s.effectiveMagnetOrHash ?: s.addonId
                    sessionFailedStreamKeys.contains(sKey) || sessionFailedStreamKeys.contains(s.addonId)
                }.filterNot { s ->
                    val hasPlayableResource = !s.playableDirectUrl.isNullOrBlank() || !s.url.isNullOrBlank() || !s.effectiveMagnetOrHash.isNullOrBlank()
                    if (!hasPlayableResource) return@filterNot true
                    val raw = (s.playableDirectUrl ?: s.url).orEmpty().lowercase()
                    val cleanRaw = raw.substringBefore('?')
                    cleanRaw.endsWith(".html") || cleanRaw.endsWith(".htm") || cleanRaw.endsWith(".php") ||
                        raw.contains("youtube.com") || raw.contains("youtu.be")
                }.filterNot { s ->
                    val url = s.playableDirectUrl ?: s.url
                    if (url != null) {
                        val expMatch = Regex("""[?&](?:exp|expires|token_exp)=([0-9]+)""").find(url)
                        if (expMatch != null) {
                            val expTimestamp = expMatch.groupValues[1].toLongOrNull()
                            if (expTimestamp != null && expTimestamp < (System.currentTimeMillis() / 1000L)) {
                                android.util.Log.w("MovieHubStreaming", "Discarding expired stream token: $url")
                                return@filterNot true
                            }
                        }
                    }
                    false
                }

                _uiState.update { current ->
                    val currentContentKey = canonicalContentKeyFromToken(current.requestToken)
                    if (current.requestToken != requestToken && currentContentKey != contentKey) return@update current
                    val updatedGroups = current.groups.map { group ->
                        if (group.addonId != addonId) {
                            group
                        } else {
                            val mergedStreams = if (isLiveTv || isCustomId) {
                                (group.streams + cleanStreams).deduplicated()
                            } else {
                                (group.streams + cleanStreams).deduplicated().sortedForGroupedDisplay()
                            }
                            group.copy(
                                streams = mergedStreams,
                                isLoading = false,
                                error = if (mergedStreams.isEmpty()) error else null
                            )
                        }
                    }

                    val stillLoading = updatedGroups.any { it.isLoading }
                    val allAvailable = updatedGroups.flatMap { it.streams }
                    val bestAutoPlay = current.autoPlayStream ?: allAvailable.firstOrNull {
                        it.playableDirectUrl != null && isAutoPlayQualityEligible(it)
                    }

                    val cacheableGroups = updatedGroups.map { g ->
                        g.copy(streams = g.streams.filterNot {
                            com.euthopiar.core.provider.StreamingSourceManager.isSignedUrlExpired(it.playableDirectUrl)
                        })
                    }
                    if (cacheableGroups.any { it.streams.isNotEmpty() }) {
                        val cachedData = CachedStreams(System.currentTimeMillis(), cacheableGroups)
                        streamCache.put(contentKey, cachedData)
                        streamCache.put(requestToken, cachedData)
                    }

                    current.copy(
                        groups = updatedGroups,
                        isAnyLoading = stillLoading,
                        autoPlayStream = bestAutoPlay,
                        emptyStateReason = if (!stillLoading && allAvailable.isEmpty()) {
                            StreamsEmptyStateReason.NoStreamsFound
                        } else null
                    )
                }
            }

            val discoveryWatchdog = launch {
                kotlinx.coroutines.delay(10_000L)
                _uiState.update { current ->
                    val currentContentKey = canonicalContentKeyFromToken(current.requestToken)
                    if (current.requestToken != requestToken && currentContentKey != contentKey) return@update current
                    val finalized = current.groups.map { g ->
                        if (g.isLoading) g.copy(isLoading = false, error = g.error ?: "Timed out") else g
                    }
                    val allAvailable = finalized.flatMap { it.streams }
                    current.copy(
                        groups = finalized,
                        isAnyLoading = false,
                        emptyStateReason = if (allAvailable.isEmpty()) StreamsEmptyStateReason.NoStreamsFound else null
                    )
                }
            }

            supervisorScope {
                // Concurrently query each enabled JS scraper
                scrapers.forEach { scraper ->
                    val addonId = "plugin:${scraper.id}"
                    val jsMediaType = when {
                        normType.equals("movie", ignoreCase = true) && (season == null || season <= 0) -> "movie"
                        scraper.supportedTypes.any { it.equals("tv", ignoreCase = true) } -> "tv"
                        scraper.supportedTypes.any { it.equals("series", ignoreCase = true) } -> "tv"
                        else -> normType.lowercase()
                    }
                    launch(Dispatchers.IO) {
                        val startScraperTime = System.currentTimeMillis()
                        try {
                            android.util.Log.d(
                                "MovieHubStreaming",
                                "Scraper [${scraper.name}] Request: TMDB=$canonicalTmdbId, IMDb=$effectiveImdbId, Type=$jsMediaType, Season=$season, Episode=$episode, Title='$effectiveTitle'"
                            )
                            val results = withTimeoutOrNull(8_000L) {
                                PluginRuntime.executePlugin(
                                    code = scraper.code,
                                    tmdbId = canonicalTmdbId,
                                    mediaType = jsMediaType,
                                    season = season,
                                    episode = episode,
                                    scraperId = scraper.id,
                                    imdbId = effectiveImdbId,
                                    absoluteEpisode = absoluteEpisode,
                                    title = effectiveTitle,
                                    year = effectiveYear,
                                    repoId = scraper.canonicalRepoId,
                                    originalTitle = cachedEnriched?.originalTitle,
                                    alternativeTitles = cachedEnriched?.alternativeTitles ?: emptySet(),
                                    tvdbId = cachedEnriched?.tvdbId,
                                    seasonYear = season?.let { cachedEnriched?.seasonYears?.get(it) },
                                    seasonName = season?.let { cachedEnriched?.seasonNames?.get(it) },
                                    malId = cachedEnriched?.malId,
                                    anilistId = cachedEnriched?.anilistId,
                                    romajiTitle = cachedEnriched?.romajiTitle,
                                    englishTitle = cachedEnriched?.englishTitle,
                                    seasonSpecificTitle = season?.let { cachedEnriched?.seasonSpecificTitles?.get(it)?.firstOrNull() }
                                )
                            }
                            val duration = System.currentTimeMillis() - startScraperTime
                            if (results == null) {
                                com.euthopiar.core.provider.StreamingSourceManager.getInstance()
                                    .recordRequestOutcome(addonId, duration, false, "Request timed out (8s)")
                                runCatching { onSourceFailure?.invoke(addonId, scraper.name, contentKey, "Timed out after ${duration}ms", null) }
                                updateGroupResult(addonId, emptyList(), "Request timed out")
                                return@launch
                            }

                            val streamItems = results.map { res ->
                                res.toStreamItem(
                                    scraper = scraper,
                                    addonName = scraper.name,
                                    addonId = addonId,
                                    originalLanguage = effectiveOriginalLanguage
                                )
                            }
                            val verifiedStreams = com.euthopiar.core.matcher.MatchScorer.filterAndRankStreams(streamHints, streamItems)
                                .filterNot { com.euthopiar.core.provider.StreamingSourceManager.isSignedUrlExpired(it.playableDirectUrl) }
                            com.euthopiar.core.provider.StreamingSourceManager.getInstance()
                                .recordRequestOutcome(addonId, duration, true)
                            android.util.Log.d("MovieHubStreaming", "Scraper [${scraper.name}] delivered ${verifiedStreams.size} verified streams (raw: ${streamItems.size}) in ${duration}ms")

                            updateGroupResult(addonId, verifiedStreams, null)
                        } catch (t: Throwable) {
                            if (t is kotlinx.coroutines.CancellationException) throw t
                            val duration = System.currentTimeMillis() - startScraperTime
                            val errMsg = t.localizedMessage ?: "Failed to resolve streams"
                            com.euthopiar.core.provider.StreamingSourceManager.getInstance()
                                .recordRequestOutcome(addonId, duration, false, errMsg)
                            runCatching { onSourceFailure?.invoke(addonId, scraper.name, contentKey, errMsg, null) }
                            android.util.Log.e("MovieHubStreaming", "Scraper [${scraper.name}] failed: ${t.localizedMessage}", t)
                            updateGroupResult(addonId, emptyList(), errMsg)
                        }
                    }
                }

                // Concurrently query each enabled Nuvio scraper
                nuvioScrapers.forEach { scraper ->
                    val addonId = "nuvio:${scraper.id}"
                    val jsMediaType = when {
                        normType.equals("movie", ignoreCase = true) && (season == null || season <= 0) -> "movie"
                        scraper.supportedTypes.any { it.equals("tv", ignoreCase = true) } -> "tv"
                        scraper.supportedTypes.any { it.equals("series", ignoreCase = true) } -> "tv"
                        else -> normType.lowercase()
                    }
                    launch(Dispatchers.IO) {
                        val startNuvioTime = System.currentTimeMillis()
                        try {
                            android.util.Log.d(
                                "MovieHubStreaming",
                                "Nuvio Scraper [${scraper.name}] Request: TMDB=$canonicalTmdbId, IMDb=$effectiveImdbId, Type=$jsMediaType, Season=$season, Episode=$episode, Title='$effectiveTitle'"
                            )
                            val streams = withTimeoutOrNull(8_000L) {
                                nuvioProvider?.extractFromScraper(
                                    scraper = scraper,
                                    tmdbId = canonicalTmdbId,
                                    imdbId = effectiveImdbId,
                                    mediaType = jsMediaType,
                                    season = season,
                                    episode = episode,
                                    title = effectiveTitle,
                                    year = effectiveYear,
                                    originalLanguage = effectiveOriginalLanguage,
                                    originalTitle = cachedEnriched?.originalTitle,
                                    alternativeTitles = cachedEnriched?.alternativeTitles ?: emptySet(),
                                    tvdbId = cachedEnriched?.tvdbId,
                                    seasonYear = season?.let { cachedEnriched?.seasonYears?.get(it) },
                                    seasonName = season?.let { cachedEnriched?.seasonNames?.get(it) },
                                    malId = cachedEnriched?.malId,
                                    anilistId = cachedEnriched?.anilistId,
                                    romajiTitle = cachedEnriched?.romajiTitle,
                                    englishTitle = cachedEnriched?.englishTitle,
                                    seasonSpecificTitle = season?.let { cachedEnriched?.seasonSpecificTitles?.get(it)?.firstOrNull() }
                                )
                            }
                            val duration = System.currentTimeMillis() - startNuvioTime
                            if (streams == null) {
                                com.euthopiar.core.provider.StreamingSourceManager.getInstance()
                                    .recordRequestOutcome(addonId, duration, false, "Request timed out (8s)")
                                runCatching { onSourceFailure?.invoke(addonId, scraper.name, contentKey, "Timed out after ${duration}ms", null) }
                                updateGroupResult(addonId, emptyList(), "Request timed out")
                                return@launch
                            }

                            val verifiedStreams = com.euthopiar.core.matcher.MatchScorer.filterAndRankStreams(streamHints, streams)
                                .filterNot { com.euthopiar.core.provider.StreamingSourceManager.isSignedUrlExpired(it.playableDirectUrl) }
                            com.euthopiar.core.provider.StreamingSourceManager.getInstance()
                                .recordRequestOutcome(addonId, duration, true)
                            android.util.Log.d("MovieHubStreaming", "Nuvio Scraper [${scraper.name}] delivered ${verifiedStreams.size} verified streams (raw: ${streams.size}) in ${duration}ms")

                            updateGroupResult(addonId, verifiedStreams, null)
                        } catch (t: Throwable) {
                            if (t is kotlinx.coroutines.CancellationException) throw t
                            val duration = System.currentTimeMillis() - startNuvioTime
                            val errMsg = t.localizedMessage ?: "Failed to resolve Nuvio streams"
                            com.euthopiar.core.provider.StreamingSourceManager.getInstance()
                                .recordRequestOutcome(addonId, duration, false, errMsg)
                            runCatching { onSourceFailure?.invoke(addonId, scraper.name, contentKey, errMsg, null) }
                            android.util.Log.e("MovieHubStreaming", "Nuvio Scraper [${scraper.name}] failed: ${t.localizedMessage}", t)
                            updateGroupResult(addonId, emptyList(), errMsg)
                        }
                    }
                }

                // Concurrently query each enabled Stremio addon
                addons.forEach { addon ->
                    val addonId = addon.streamAddonInstanceId(addon.manifest?.id ?: addon.displayTitle)
                    val streamResource = addon.manifest?.resources?.firstOrNull { it.name.equals("stream", ignoreCase = true) }
                    val streamTypes = streamResource?.types?.takeIf { it.isNotEmpty() } ?: addon.manifest?.types.orEmpty()
                    val declaredTypes = streamTypes.map { it.lowercase() }
                    val effectivePrefixes = if (!streamResource?.idPrefixes.isNullOrEmpty()) {
                        streamResource!!.idPrefixes
                    } else {
                        addon.manifest?.idPrefixes.orEmpty()
                    }
                    val addonSupportsTt = effectivePrefixes.isEmpty() || effectivePrefixes.any { it.startsWith("tt", ignoreCase = true) }
                    val supportsTmdb = effectivePrefixes.any { it.startsWith("tmdb", ignoreCase = true) }
                    val matchesPrefixes = effectivePrefixes.any { prefix ->
                        cleanTmdbId.startsWith(prefix, ignoreCase = true) ||
                        (prefix.endsWith(":") && cleanTmdbId.startsWith(prefix.removeSuffix(":"), ignoreCase = true))
                    }
                    val isSeries = !isLiveTv && (normType == "tv" || normType == "series" || (season != null && episode != null && season >= 0))

                    val perAddonStreamId = when {
                        isLiveTv -> cleanTmdbId
                        !effectiveImdbId.isNullOrBlank() && effectiveImdbId.startsWith("tt") && addonSupportsTt -> {
                            if (isSeries && season != null && episode != null && season >= 0 && !effectiveImdbId.endsWith(":$season:$episode")) {
                                "$effectiveImdbId:$season:$episode"
                            } else {
                                effectiveImdbId
                            }
                        }
                        supportsTmdb && cleanTmdbId.all { it.isDigit() } -> {
                            val baseTmdb = "tmdb:$cleanTmdbId"
                            if (isSeries && season != null && episode != null && season >= 0 && !baseTmdb.endsWith(":$season:$episode")) {
                                "$baseTmdb:$season:$episode"
                            } else {
                                baseTmdb
                            }
                        }
                        matchesPrefixes || (isCustomId && !addonSupportsTt) -> {
                            if (isSeries && season != null && episode != null && season >= 0 && !cleanTmdbId.endsWith(":$season:$episode")) {
                                "$cleanTmdbId:$season:$episode"
                            } else {
                                cleanTmdbId
                            }
                        }
                        isCustomId -> {
                            if (isSeries && season != null && episode != null && season >= 0 && !cleanTmdbId.endsWith(":$season:$episode")) {
                                "$cleanTmdbId:$season:$episode"
                            } else {
                                cleanTmdbId
                            }
                        }
                        else -> addonStreamId
                    }

                    val targetType = when {
                        isLiveTv -> {
                            listOf("tv", "channel", "live", "live_tv").firstOrNull { it in declaredTypes } ?: "tv"
                        }
                        normType == "anime" && ("anime" in declaredTypes) -> {
                            "anime"
                        }
                        isSeries -> {
                            if ("series" in declaredTypes) "series" else if ("tv" in declaredTypes) "tv" else "series"
                        }
                        normType == "movie" -> {
                            if ("movie" in declaredTypes) "movie" else if ("movies" in declaredTypes) "movies" else "movie"
                        }
                        else -> {
                            listOf(normType, "movie").firstOrNull { it in declaredTypes } ?: normType
                        }
                    }

                    launch(Dispatchers.IO) {
                        val startReqTime = System.currentTimeMillis()
                        try {
                            val url = com.euthopiar.core.addons.buildAddonResourceUrl(
                                manifestUrl = addon.manifestUrl,
                                resource = "stream",
                                type = targetType,
                                id = perAddonStreamId,
                                extraPathSegment = null
                            )
                            val addonTimeoutMs = (com.euthopiar.core.addons.AddonRepository.getInstanceOrNull()
                                ?.getSettings()?.connectionTimeoutMs ?: 8_000L).coerceIn(3_000L, 25_000L)
                            val response = withTimeoutOrNull(addonTimeoutMs) {
                                com.euthopiar.core.js.network.httpRequestRaw("GET", url, emptyMap(), "", followRedirects = true)
                            }
                            val duration = System.currentTimeMillis() - startReqTime

                            if (response == null) {
                                com.euthopiar.core.provider.StreamingSourceManager.getInstance().recordRequestOutcome(addonId, duration, false, "Request timed out (${addonTimeoutMs / 1000}s)")
                                scope.launch { com.euthopiar.core.addons.AddonRepository.getInstanceOrNull()?.recordConnectionResult(addon.manifestUrl, false, "Timed out (${addonTimeoutMs / 1000}s)") }
                                runCatching { onSourceFailure?.invoke(addonId, addon.displayTitle, contentKey, "Timed out (${addonTimeoutMs / 1000}s)", url) }
                                updateGroupResult(addonId, emptyList(), "Request timed out")
                                return@launch
                            }

                            val isSuccess = response.status in 200..299
                            com.euthopiar.core.provider.StreamingSourceManager.getInstance().recordRequestOutcome(
                                addonId,
                                duration,
                                isSuccess,
                                if (!isSuccess) "HTTP ${response.status}" else null
                            )
                            scope.launch {
                                com.euthopiar.core.addons.AddonRepository.getInstanceOrNull()?.recordConnectionResult(
                                    addon.manifestUrl,
                                    isSuccess,
                                    if (!isSuccess) "HTTP ${response.status}" else null
                                )
                            }
                            if (!isSuccess) {
                                runCatching { onSourceFailure?.invoke(addonId, addon.displayTitle, contentKey, "HTTP ${response.status}", url) }
                            }

                            android.util.Log.d(
                                "MovieHubStreaming",
                                "Series/Movie Addon Request: Addon=[${addon.displayTitle}], URL=$url, HTTP=${response.status}, TMDB=$cleanTmdbId, IMDb=$effectiveImdbId, Type=$targetType, Season=$season, Episode=$episode, Title='$effectiveTitle'"
                            )

                            val streamItems = if (isSuccess && response.body.isNotBlank()) {
                                try {
                                    StreamParser.parse(
                                        payload = response.body,
                                        addonName = addon.displayTitle,
                                        addonId = addonId,
                                        addonLogo = addon.manifest?.logoUrl,
                                        originalLanguage = effectiveOriginalLanguage
                                    )
                                } catch (pe: Throwable) {
                                    android.util.Log.e("MovieHubStreaming", "Parsing error for addon [${addon.displayTitle}]: ${pe.localizedMessage}", pe)
                                    emptyList()
                                }
                            } else {
                                android.util.Log.w("MovieHubStreaming", "Addon [${addon.displayTitle}] returned HTTP ${response.status} for $url")
                                emptyList()
                            }

                            val shouldBypassMatchScorer = isLiveTv || isCustomId || streamItems.any { it.isLive }

                            val verifiedStreams = if (shouldBypassMatchScorer) {
                                streamItems.map { item ->
                                    if (item.matchScore <= 0.0) {
                                        item.copy(matchScore = 1.0, isLive = item.isLive || isLiveTv)
                                    } else {
                                        item.copy(isLive = item.isLive || isLiveTv)
                                    }
                                }
                            } else {
                                // Strict content verification: never revive streams rejected by MatchScorer
                                com.euthopiar.core.matcher.MatchScorer.filterAndRankStreams(streamHints, streamItems)
                            }
                            android.util.Log.d("MovieHubStreaming", "Addon [${addon.displayTitle}] delivered ${verifiedStreams.size} verified streams (raw: ${streamItems.size}) for $perAddonStreamId")

                            updateGroupResult(addonId, verifiedStreams, null)
                        } catch (t: Throwable) {
                            if (t is kotlinx.coroutines.CancellationException) throw t
                            android.util.Log.e("MovieHubStreaming", "Addon [${addon.displayTitle}] failed: ${t.localizedMessage}", t)
                            updateGroupResult(addonId, emptyList(), t.localizedMessage ?: "Failed to resolve addon streams")
                        }
                    }
                }

                // Concurrently query native authorized and public-domain providers
                nativeProviders.forEach { provider ->
                    val nativeId = "native:${provider.id}"
                    launch(Dispatchers.IO) {
                        val startNativeTime = System.currentTimeMillis()
                        try {
                            val resolved = withTimeoutOrNull(8_000L) {
                                provider.getStreamItems(
                                    mediaId = canonicalTmdbId,
                                    season = season,
                                    episode = episode,
                                    title = effectiveTitle,
                                    year = effectiveYear
                                )
                            } ?: emptyList()
                            val duration = System.currentTimeMillis() - startNativeTime
                            com.euthopiar.core.provider.StreamingSourceManager.getInstance().recordRequestOutcome(nativeId, duration, true)
                            android.util.Log.d("MovieHubStreaming", "Native Provider [${provider.name}] delivered ${resolved.size} streams in ${duration}ms")
                            updateGroupResult(nativeId, resolved, null)
                        } catch (t: Throwable) {
                            if (t is kotlinx.coroutines.CancellationException) throw t
                            val duration = System.currentTimeMillis() - startNativeTime
                            val errMsg = t.localizedMessage ?: "Provider query failed"
                            com.euthopiar.core.provider.StreamingSourceManager.getInstance().recordRequestOutcome(nativeId, duration, false, errMsg)
                            runCatching { onSourceFailure?.invoke(nativeId, provider.name, contentKey, errMsg, null) }
                            android.util.Log.e("MovieHubStreaming", "Native provider [${provider.name}] failed: ${t.localizedMessage}", t)
                            updateGroupResult(nativeId, emptyList(), errMsg)
                        }
                    }
                }
            }

            discoveryWatchdog.cancel()
            _uiState.update { current ->
                val currentContentKey = canonicalContentKeyFromToken(current.requestToken)
                if (current.requestToken != requestToken && currentContentKey != contentKey) return@update current
                val finalizedGroups = current.groups.map { g ->
                    if (g.isLoading) g.copy(isLoading = false, error = g.error ?: "Timed out") else g
                }
                val allAvailable = finalizedGroups.flatMap { it.streams }
                current.copy(
                    groups = finalizedGroups,
                    isAnyLoading = false,
                    emptyStateReason = if (allAvailable.isEmpty()) StreamsEmptyStateReason.NoStreamsFound else null
                )
            }
        }
    }

    fun reload(
        type: String,
        videoId: String,
        season: Int? = null,
        episode: Int? = null,
        title: String? = null,
        year: Int? = null,
        imdbId: String? = null
    ) {
        load(type, videoId, season, episode, title, year, forceRefresh = true, imdbId = imdbId)
    }

    fun clear() {
        activeJob?.cancel()
        activeJob = null
        activeRequestKey = null
        _uiState.value = StreamsUiState()
    }
}
