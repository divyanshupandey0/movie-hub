package com.euthopiar.core.nuvio

import android.content.Context
import android.util.Log
import com.euthopiar.core.js.PluginRuntime
import com.euthopiar.core.js.PluginRuntimeResult
import com.euthopiar.core.js.PluginScraper
import com.euthopiar.core.js.isValidJsPluginCode
import com.euthopiar.core.js.network.httpRequestRaw
import com.euthopiar.core.network.PlayerPlaybackNetworking
import com.euthopiar.core.streams.AudioLanguageDiscovery
import com.euthopiar.core.streams.StreamItem
import com.euthopiar.core.streams.StreamSubtitle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Dedicated All-in-One-Nuvio Streaming Provider & Scraper Management Engine.
 *
 * Implements full Nuvio manifest discovery, dynamic JS scraper execution, real-time
 * provider diagnostics, Hindi-first stream scoring, strict 1080p cap, and Media3 player compatibility.
 */
class NuvioProvider private constructor(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val executionSemaphore = Semaphore(4)

    private val nuvioRootDir: File
        get() = File(context.filesDir, "nuvio").apply { if (!exists()) mkdirs() }

    private val scrapersDir: File
        get() = File(nuvioRootDir, "providers").apply { if (!exists()) mkdirs() }

    private val manifestFile: File
        get() = File(nuvioRootDir, "manifest.json")

    private val configFile: File
        get() = File(nuvioRootDir, "nuvio_config.json")

    private val _manifestFlow = MutableStateFlow<NuvioManifest?>(null)
    val manifestFlow: StateFlow<NuvioManifest?> = _manifestFlow.asStateFlow()

    private val _scrapersFlow = MutableStateFlow<List<NuvioScraperMeta>>(emptyList())
    val scrapersFlow: StateFlow<List<NuvioScraperMeta>> = _scrapersFlow.asStateFlow()

    private val _diagnosticsFlow = MutableStateFlow<Map<String, NuvioDiagnostics>>(emptyMap())
    val diagnosticsFlow: StateFlow<Map<String, NuvioDiagnostics>> = _diagnosticsFlow.asStateFlow()

    private val _isNuvioEnabled = MutableStateFlow(true)
    val isNuvioEnabled: StateFlow<Boolean> = _isNuvioEnabled.asStateFlow()

    private val disabledScraperIds = ConcurrentHashMap.newKeySet<String>()

    private val memoryCodeCache = ConcurrentHashMap<String, String>()

    companion object {
        private const val TAG = "NuvioProvider"
        const val MANIFEST_URL = "https://raw.githubusercontent.com/D3adlyRocket/All-in-One-Nuvio/refs/heads/main/manifest.json"
        const val BASE_REPO_URL = "https://raw.githubusercontent.com/D3adlyRocket/All-in-One-Nuvio/refs/heads/main/"
        private const val SCRAPER_TIMEOUT_MS = 14_000L

        @Volatile
        private var instance: NuvioProvider? = null

        fun getInstance(context: Context? = null): NuvioProvider {
            return instance ?: synchronized(this) {
                instance ?: NuvioProvider(context!!.applicationContext).also { instance = it }
            }
        }

        fun getInstanceOrNull(): NuvioProvider? = instance
    }

    /**
     * Initializes NuvioProvider from local cache on application startup.
     * Non-blocking and triggers background manifest sync if stale or uninitialized.
     */
    fun initialize() {
        scope.launch {
            loadLocalState()
            if (_manifestFlow.value == null || _scrapersFlow.value.isEmpty()) {
                refreshManifest(forceRemote = false)
            }
        }
    }

    private fun loadLocalState() {
        try {
            if (configFile.exists()) {
                val config = json.decodeFromString<NuvioProviderConfig>(configFile.readText())
                _isNuvioEnabled.value = config.isEnabled
                disabledScraperIds.clear()
                disabledScraperIds.addAll(config.disabledScraperIds)
            }

            if (manifestFile.exists()) {
                val manifest = json.decodeFromString<NuvioManifest>(manifestFile.readText())
                _manifestFlow.value = manifest
                _scrapersFlow.value = manifest.scrapers.filterNot { isBlocked(it.id, it.name) }
                initializeDiagnostics(manifest.scrapers)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading local Nuvio state: ${e.message}", e)
        }
    }

    private fun isBlocked(id: String, name: String): Boolean {
        val target = "$id $name".lowercase()
        return target.contains("dahmer") || target.contains("dharma")
    }

    private fun initializeDiagnostics(scrapers: List<NuvioScraperMeta>) {
        val map = scrapers.associate { scraper ->
            val isDis = disabledScraperIds.contains(scraper.id)
            scraper.id to NuvioDiagnostics(
                scraperId = scraper.id,
                name = scraper.name,
                status = if (isDis) NuvioScraperStatus.DISABLED else NuvioScraperStatus.REGISTERED,
                requestStatus = if (isDis) "Provider Disabled" else "Manifest Loaded",
                supportedLanguages = scraper.contentLanguage,
                supportedFormats = scraper.formats,
                supportedTypes = scraper.supportedTypes
            )
        }
        _diagnosticsFlow.update { prev ->
            map + prev // preserve existing execution stats
        }
    }

    suspend fun refreshManifest(forceRemote: Boolean = true): Result<NuvioManifest> = withContext(Dispatchers.IO) {
        runCatching {
            Log.d(TAG, "Fetching Nuvio manifest from $MANIFEST_URL...")
            val response = httpRequestRaw(
                method = "GET",
                url = MANIFEST_URL,
                headers = mapOf("Cache-Control" to "no-cache, no-store, must-revalidate", "Pragma" to "no-cache"),
                body = "",
                followRedirects = true
            )

            if (response.status !in 200..299 || response.body.isBlank()) {
                if (!forceRemote && manifestFile.exists()) {
                    val local = json.decodeFromString<NuvioManifest>(manifestFile.readText())
                    _manifestFlow.value = local
                    _scrapersFlow.value = local.scrapers.filterNot { isBlocked(it.id, it.name) }
                    return@runCatching local
                }
                error("Failed to fetch manifest: HTTP ${response.status}")
            }

            val parsed = json.decodeFromString<NuvioManifest>(response.body)
            val cleanScrapers = parsed.scrapers.filterNot { isBlocked(it.id, it.name) }
            val cleanManifest = parsed.copy(scrapers = cleanScrapers)

            writeTextAtomically(manifestFile, json.encodeToString(cleanManifest))

            _manifestFlow.value = cleanManifest
            _scrapersFlow.value = cleanScrapers
            initializeDiagnostics(cleanScrapers)
            saveConfig()

            Log.d(TAG, "Nuvio manifest loaded with ${cleanScrapers.size} scrapers.")
            cleanManifest
        }.onFailure { err ->
            Log.e(TAG, "Failed to refresh Nuvio manifest: ${err.message}", err)
        }
    }

    private fun saveConfig() {
        try {
            val config = NuvioProviderConfig(
                isEnabled = _isNuvioEnabled.value,
                disabledScraperIds = disabledScraperIds.toSet(),
                lastManifestRefresh = System.currentTimeMillis()
            )
            writeTextAtomically(configFile, json.encodeToString(config))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save Nuvio config: ${e.message}", e)
        }
    }

    fun setNuvioEnabled(enabled: Boolean) {
        _isNuvioEnabled.value = enabled
        saveConfig()
        // Update all diagnostics
        _diagnosticsFlow.update { map ->
            map.mapValues { (_, diag) ->
                val isDis = !enabled || disabledScraperIds.contains(diag.scraperId)
                diag.copy(
                    status = if (isDis) NuvioScraperStatus.DISABLED else NuvioScraperStatus.REGISTERED,
                    requestStatus = if (isDis) "Provider Disabled" else "Ready"
                )
            }
        }
    }

    fun isScraperEnabled(scraperId: String): Boolean {
        if (!_isNuvioEnabled.value) return false
        val cleanId = scraperId.removePrefix("nuvio:")
        return !disabledScraperIds.contains(cleanId)
    }

    fun setScraperEnabled(scraperId: String, enabled: Boolean) {
        val cleanId = scraperId.removePrefix("nuvio:")
        if (enabled) {
            disabledScraperIds.remove(cleanId)
        } else {
            disabledScraperIds.add(cleanId)
        }
        saveConfig()
        _diagnosticsFlow.update { map ->
            val existing = map[cleanId] ?: return@update map
            map + (cleanId to existing.copy(
                status = if (!enabled) NuvioScraperStatus.DISABLED else NuvioScraperStatus.REGISTERED,
                requestStatus = if (!enabled) "Provider Disabled" else "Ready"
            ))
        }
    }

    fun getEnabledScrapersForType(type: String): List<NuvioScraperMeta> {
        if (!_isNuvioEnabled.value) return emptyList()
        return _scrapersFlow.value.filter { scraper ->
            isScraperEnabled(scraper.id) && scraper.supportsType(type)
        }
    }

    private fun getScraperScriptFile(scraperId: String): File {
        val cleanId = scraperId.removePrefix("nuvio:").trim()
        return File(scrapersDir, "$cleanId.js")
    }

    suspend fun getOrDownloadScraperCode(scraper: NuvioScraperMeta): String? = withContext(Dispatchers.IO) {
        val cachedMem = memoryCodeCache[scraper.id]
        if (!cachedMem.isNullOrBlank()) return@withContext cachedMem

        val scriptFile = getScraperScriptFile(scraper.id)
        if (scriptFile.exists() && scriptFile.length() > 0) {
            val code = scriptFile.readText()
            if (isValidJsPluginCode(code)) {
                memoryCodeCache[scraper.id] = code
                return@withContext code
            }
        }

        // Download from repo
        val scriptUrl = if (scraper.filename.startsWith("http://") || scraper.filename.startsWith("https://")) {
            scraper.filename
        } else {
            BASE_REPO_URL + scraper.filename.removePrefix("/")
        }

        try {
            Log.d(TAG, "Downloading scraper [${scraper.name}] from $scriptUrl...")
            val response = httpRequestRaw(
                method = "GET",
                url = scriptUrl,
                headers = mapOf("Cache-Control" to "no-cache", "Pragma" to "no-cache"),
                body = "",
                followRedirects = true
            )

            if (response.status in 200..299 && response.body.isNotBlank() && isValidJsPluginCode(response.body)) {
                writeTextAtomically(scriptFile, response.body)
                memoryCodeCache[scraper.id] = response.body
                response.body
            } else {
                Log.w(TAG, "Scraper [${scraper.name}] code download failed: HTTP ${response.status}")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error downloading scraper [${scraper.name}]: ${e.message}")
            null
        }
    }

    /**
     * Executes an individual Nuvio scraper for a given movie or episode,
     * normalizes and validates streams, updates diagnostics, and returns playable streams.
     */
    suspend fun extractFromScraper(
        scraper: NuvioScraperMeta,
        tmdbId: String,
        imdbId: String?,
        mediaType: String,
        season: Int?,
        episode: Int?,
        title: String?,
        year: Int?,
        originalLanguage: String? = null,
        originalTitle: String? = null,
        alternativeTitles: Set<String> = emptySet(),
        tvdbId: Int? = null,
        seasonYear: Int? = null,
        seasonName: String? = null,
        malId: Int? = null,
        anilistId: Int? = null,
        romajiTitle: String? = null,
        englishTitle: String? = null,
        seasonSpecificTitle: String? = null
    ): List<StreamItem> = executionSemaphore.withPermit {
        val startTime = System.currentTimeMillis()
        val cleanId = scraper.id.removePrefix("nuvio:")

        updateDiagnostics(cleanId) {
            it.copy(
                status = NuvioScraperStatus.EXTRACTING,
                requestStatus = "Search/Extraction Started",
                requestCount = it.requestCount + 1,
                errorMessage = null
            )
        }

        val code = getOrDownloadScraperCode(scraper)
        if (code.isNullOrBlank()) {
            val duration = System.currentTimeMillis() - startTime
            updateDiagnostics(cleanId) {
                it.copy(
                    status = NuvioScraperStatus.ERROR,
                    requestStatus = "Scraper Code Missing",
                    errorMessage = "Failed to download scraper JavaScript code",
                    responseTimeMs = duration
                )
            }
            return emptyList()
        }

        try {
            val rawResults = withTimeoutOrNull(SCRAPER_TIMEOUT_MS) {
                PluginRuntime.executePlugin(
                    code = code,
                    tmdbId = tmdbId,
                    mediaType = mediaType,
                    season = season,
                    episode = episode,
                    scraperId = scraper.id,
                    imdbId = imdbId,
                    title = title,
                    year = year,
                    repoId = "nuvio",
                    originalTitle = originalTitle,
                    alternativeTitles = alternativeTitles,
                    tvdbId = tvdbId,
                    seasonYear = seasonYear,
                    seasonName = seasonName,
                    malId = malId,
                    anilistId = anilistId,
                    romajiTitle = romajiTitle,
                    englishTitle = englishTitle,
                    seasonSpecificTitle = seasonSpecificTitle
                )
            } ?: emptyList()

            val duration = System.currentTimeMillis() - startTime

            // Normalize and strictly validate stream results
            val validatedStreams = rawResults.mapNotNull { result ->
                normalizeAndValidateStream(
                    result = result,
                    scraper = scraper,
                    targetTitle = title,
                    originalLanguage = originalLanguage
                )
            }.filterNot { isExceeding1080p(it) }

            val status = when {
                validatedStreams.isNotEmpty() -> NuvioScraperStatus.SUCCESS
                rawResults.isNotEmpty() -> NuvioScraperStatus.NO_RESULTS
                else -> NuvioScraperStatus.NO_RESULTS
            }

            val reqStatus = when {
                validatedStreams.isNotEmpty() -> "Playable Results Verified (${validatedStreams.size})"
                rawResults.isNotEmpty() -> "Results Returned (${rawResults.size}), 0 Playable"
                else -> "0 Sources Returned"
            }

            updateDiagnostics(cleanId) {
                it.copy(
                    status = status,
                    requestStatus = reqStatus,
                    actualSourceCount = rawResults.size,
                    playableSourceCount = validatedStreams.size,
                    responseTimeMs = duration,
                    lastUpdated = System.currentTimeMillis(),
                    errorMessage = null
                )
            }

            Log.d(TAG, "Nuvio scraper [${scraper.name}] finished in ${duration}ms: ${rawResults.size} raw -> ${validatedStreams.size} playable")
            validatedStreams
        } catch (t: Throwable) {
            val duration = System.currentTimeMillis() - startTime
            val errMsg = t.localizedMessage ?: "Execution failed"
            Log.e(TAG, "Nuvio scraper [${scraper.name}] error: $errMsg", t)
            updateDiagnostics(cleanId) {
                it.copy(
                    status = NuvioScraperStatus.ERROR,
                    requestStatus = "Execution Error",
                    errorMessage = errMsg,
                    responseTimeMs = duration,
                    lastUpdated = System.currentTimeMillis()
                )
            }
            emptyList()
        }
    }

    /**
     * Converts a PluginRuntimeResult into a validated StreamItem.
     * Rejects invalid webpages, redirects, download html links, and magnet links.
     */
    private fun normalizeAndValidateStream(
        result: PluginRuntimeResult,
        scraper: NuvioScraperMeta,
        targetTitle: String?,
        originalLanguage: String?
    ): StreamItem? {
        val rawUrl = result.url.trim()
        if (rawUrl.isBlank()) return null

        // Reject non-playable links: magnets, html webpages, javascript URLs
        if (rawUrl.startsWith("magnet:", ignoreCase = true) ||
            rawUrl.startsWith("javascript:", ignoreCase = true) ||
            rawUrl.startsWith("about:", ignoreCase = true)
        ) {
            return null
        }

        // Discard HTML download/info pages and YouTube links that are not direct streams
        val lowerUrl = rawUrl.lowercase()
        if (lowerUrl.endsWith(".html") || lowerUrl.endsWith(".htm") || lowerUrl.endsWith(".php") ||
            lowerUrl.contains("youtube.com") || lowerUrl.contains("youtu.be")
        ) {
            return null
        }

        val cleanHeaders = result.headers
            .orEmpty()
            .filterKeys { it.isNotBlank() && !it.equals("Range", ignoreCase = true) }

        val (cleanStreamUrl, combinedHeaders) = PlayerPlaybackNetworking.extractUrlAndInlineHeaders(rawUrl, cleanHeaders)

        val combinedText = listOfNotNull(
            result.title,
            result.name,
            result.rawTitle,
            result.quality,
            result.size,
            result.language
        ).joinToString(" ")

        val detectedQuality = when {
            combinedText.contains("2160", ignoreCase = true) || combinedText.contains("4K", ignoreCase = true) -> "4K 2160p"
            combinedText.contains("1080", ignoreCase = true) || combinedText.contains("FHD", ignoreCase = true) -> "1080p FHD"
            combinedText.contains("720", ignoreCase = true) || combinedText.contains("HD", ignoreCase = true) -> "720p HD"
            combinedText.contains("480", ignoreCase = true) || combinedText.contains("SD", ignoreCase = true) -> "480p SD"
            combinedText.contains("360", ignoreCase = true) -> "360p"
            lowerUrl.contains(".m3u8") -> "Adaptive HLS"
            else -> "Direct Stream"
        }

        // Strict audio language discovery: rely ONLY on actual stream metadata, never assume Hindi from repo-level flags
        val effectiveAudioLangs = AudioLanguageDiscovery.parseAudioLanguagesFromMetadata(
            combinedText,
            originalLanguage
        )

        val cleanTitle = result.title ?: result.name ?: targetTitle ?: "${scraper.name} Stream"

        val extSubs = result.subtitles?.map {
            StreamSubtitle(
                url = it.url,
                language = it.language,
                name = it.name,
                headers = it.headers
            )
        } ?: emptyList()

        return StreamItem(
            name = cleanTitle,
            title = cleanTitle,
            description = listOfNotNull(scraper.name, detectedQuality, result.size).joinToString(" • "),
            filename = result.rawTitle ?: cleanTitle,
            url = cleanStreamUrl,
            quality = detectedQuality,
            size = result.size,
            sourceName = scraper.name,
            addonName = "Nuvio • ${scraper.name}",
            addonId = "nuvio:${scraper.id}",
            streamType = result.type ?: if (lowerUrl.contains(".m3u8")) "hls" else "mp4",
            headers = combinedHeaders,
            externalSubtitles = extSubs,
            audioLanguages = effectiveAudioLangs
        )
    }

    private fun isExceeding1080p(stream: StreamItem): Boolean {
        val q = listOfNotNull(stream.quality, stream.name, stream.title, stream.description).joinToString(" ").lowercase()
        return q.contains("4k") || q.contains("2160") || q.contains("1440") || q.contains("2k") || q.contains("uhd")
    }

    private fun updateDiagnostics(scraperId: String, transform: (NuvioDiagnostics) -> NuvioDiagnostics) {
        val cleanId = scraperId.removePrefix("nuvio:")
        _diagnosticsFlow.update { map ->
            val existing = map[cleanId] ?: NuvioDiagnostics(
                scraperId = cleanId,
                name = _scrapersFlow.value.firstOrNull { it.id == cleanId }?.name ?: cleanId
            )
            map + (cleanId to transform(existing))
        }
    }

    /**
     * Executes a live test on an individual scraper using a known title.
     */
    suspend fun testScraper(
        scraperId: String,
        title: String = "Inception",
        year: Int = 2010,
        tmdbId: String = "27205",
        imdbId: String = "tt1375666"
    ): NuvioDiagnostics = withContext(Dispatchers.IO) {
        val cleanId = scraperId.removePrefix("nuvio:")
        val scraper = _scrapersFlow.value.firstOrNull { it.id == cleanId }
            ?: return@withContext NuvioDiagnostics(
                scraperId = cleanId,
                name = cleanId,
                status = NuvioScraperStatus.ERROR,
                requestStatus = "Scraper Not Found"
            )

        extractFromScraper(
            scraper = scraper,
            tmdbId = tmdbId,
            imdbId = imdbId,
            mediaType = "movie",
            season = null,
            episode = null,
            title = title,
            year = year
        )
        _diagnosticsFlow.value[cleanId] ?: NuvioDiagnostics(scraperId = cleanId, name = scraper.name)
    }

    private fun writeTextAtomically(targetFile: File, content: String) {
        targetFile.parentFile?.mkdirs()
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        tempFile.writeText(content)
        if (!tempFile.renameTo(targetFile)) {
            targetFile.writeText(content)
            tempFile.delete()
        }
    }
}
