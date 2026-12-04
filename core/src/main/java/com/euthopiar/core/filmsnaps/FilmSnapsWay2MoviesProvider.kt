package com.euthopiar.core.filmsnaps

import android.content.Context
import android.util.Log
import com.euthopiar.core.model.MediaDetail
import com.euthopiar.core.model.MediaItem
import com.euthopiar.core.model.MediaType
import com.euthopiar.core.model.StreamContainer
import com.euthopiar.core.network.DohDns
import com.euthopiar.core.provider.ProviderCapabilities
import com.euthopiar.core.provider.ProviderHealth
import com.euthopiar.core.provider.ProviderStatus
import com.euthopiar.core.provider.StreamingProvider
import com.euthopiar.core.streams.StreamItem
import com.euthopiar.core.streams.StreamSubtitle
import com.euthopiar.core.util.TmdbBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Native Movie Hub integration for FilmSnaps' Way2Movies (NetMirror) Stream Provider.
 *
 * Current Health Status: DEGRADED / UNAVAILABLE.
 * Upstream server scraper.way2movies.fun actively resets TLS connections (ECONNRESET)
 * and beta.way2movies.live is offline.
 *
 * Performance & Stability:
 * - Disabled by default to prevent failed network requests and UI delays.
 * - Strict 4-second timeout to fast-fail if enabled by user for testing.
 */
class FilmSnapsWay2MoviesProvider(private val context: Context) : StreamingProvider {

    override val id: String = "filmsnaps_way2movies"
    override val name: String = "FilmSnaps • NetMirror (Way2Movies)"
    override val description: String = "FilmSnaps multi-server direct HLS scraper with Hindi language support (Currently Degraded)"
    // Default disabled due to upstream ECONNRESET / CORS 403
    override val isEnabled: Boolean = false
    override val supportedTypes: Set<MediaType> = setOf(MediaType.MOVIE, MediaType.TV_SERIES)
    override val supportedLanguages: List<String> = listOf("hi", "en")
    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        supportsSearch = false,
        supportsDetails = false,
        supportsCatalog = false,
        supportsDirectPlayback = true,
        supportsSubtitles = true
    )

    companion object {
        private const val TAG = "FilmSnapsWay2Movies"
        private val SERVERS = listOf("31", "39")
    }

    private val httpClient = DohDns.metadataClient.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    override suspend fun checkHealth(): ProviderHealth = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val req = Request.Builder()
                .url("https://scraper.way2movies.fun/server/31/movie/550?language=Hindi")
                .header("Referer", "https://beta.way2movies.live/")
                .header("Origin", "https://beta.way2movies.live")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val duration = System.currentTimeMillis() - start
                if (resp.isSuccessful) {
                    ProviderHealth(status = ProviderStatus.ACTIVE, latencyMs = duration)
                } else {
                    ProviderHealth(
                        status = ProviderStatus.DEGRADED,
                        latencyMs = duration,
                        errorMessage = "HTTP ${resp.code} (CORS / Cloudflare blocked)"
                    )
                }
            }
        } catch (e: Exception) {
            val duration = System.currentTimeMillis() - start
            ProviderHealth(
                status = ProviderStatus.OFFLINE,
                latencyMs = duration,
                errorMessage = e.message ?: "Connection reset / Host unreachable"
            )
        }
    }

    override suspend fun search(query: String): List<MediaItem> = emptyList()

    override suspend fun getDetails(mediaId: String): MediaDetail? = null

    override suspend fun getStreamItems(
        mediaId: String,
        season: Int?,
        episode: Int?,
        title: String?,
        year: Int?
    ): List<StreamItem> = withContext(Dispatchers.IO) {
        val isTv = season != null && episode != null && season >= 0
        val tmdbId = if (mediaId.startsWith("tt", ignoreCase = true)) {
            TmdbBridge.findTmdbIdByImdb(DohDns.metadataClient, mediaId, isTv = isTv) ?: return@withContext emptyList()
        } else if (mediaId.all { it.isDigit() }) {
            mediaId
        } else {
            return@withContext emptyList()
        }

        val languages = listOf("Hindi", "English")

        // Fast-fail with 5s timeout total across all server queries
        val result = withTimeoutOrNull(5000L) {
            val deferredList = SERVERS.flatMap { serverId ->
                languages.map { lang ->
                    async {
                        queryServer(serverId, tmdbId, lang, season, episode)
                    }
                }
            }
            deferredList.awaitAll().flatten()
        } ?: emptyList()

        // Sort with Hindi first, then 1080p > 720p
        result.sortedWith(
            compareByDescending<StreamItem> { it.verifiedAudioLanguages.contains("hi") }
                .thenByDescending { it.quality?.contains("1080") == true }
                .thenByDescending { it.quality?.contains("720") == true }
        )
    }

    private fun queryServer(
        serverId: String,
        tmdbId: String,
        language: String,
        season: Int?,
        episode: Int?
    ): List<StreamItem> {
        val path = if (season != null && episode != null && season >= 0) {
            "https://scraper.way2movies.fun/server/$serverId/tv/$tmdbId/$season/$episode?language=$language"
        } else {
            "https://scraper.way2movies.fun/server/$serverId/movie/$tmdbId?language=$language"
        }

        try {
            val req = Request.Builder()
                .url(path)
                .header("Referer", "https://beta.way2movies.live/")
                .header("Origin", "https://beta.way2movies.live")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .build()

            val body = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                resp.body?.string()
            } ?: return emptyList()

            val json = JSONObject(body)
            val mediaUrls = json.optJSONArray("media_urls") ?: return emptyList()
            val respLang = json.optString("language", language)
            val isHindi = respLang.equals("Hindi", ignoreCase = true)

            val subtitlesList = mutableListOf<StreamSubtitle>()
            val subArray = json.optJSONArray("subtitles")
            if (subArray != null) {
                for (i in 0 until subArray.length()) {
                    val subObj = subArray.optJSONObject(i) ?: continue
                    val subUrl = subObj.optString("url", "")
                    val subLang = subObj.optString("language", subObj.optString("label", "English"))
                    if (subUrl.isNotBlank()) {
                        subtitlesList.add(StreamSubtitle(url = subUrl, language = subLang, name = subObj.optString("label", subLang)))
                    }
                }
            }

            val items = mutableListOf<StreamItem>()
            for (i in 0 until mediaUrls.length()) {
                val mediaUrl = mediaUrls.optString(i, "").trim()
                if (mediaUrl.isEmpty() || !mediaUrl.startsWith("http", ignoreCase = true)) continue

                val quality = parseQualityFromUrl(mediaUrl)
                if (quality.contains("4K", ignoreCase = true) || quality.contains("2160p", ignoreCase = true)) {
                    continue // 1080p maximum cap
                }

                val headers = mutableMapOf<String, String>()
                if (mediaUrl.contains("hakunaymatata.com", ignoreCase = true)) {
                    headers["Referer"] = "https://netfilm.world/"
                }

                val container = if (mediaUrl.contains(".m3u8", ignoreCase = true)) StreamContainer.HLS else StreamContainer.MP4

                items.add(
                    StreamItem(
                        name = "NetMirror S$serverId • $quality • $respLang",
                        title = "NetMirror S$serverId • $quality • $respLang",
                        description = "Direct stream from FilmSnaps NetMirror cluster ($respLang)",
                        url = mediaUrl,
                        quality = quality,
                        sourceName = "FilmSnaps NetMirror",
                        addonName = "FilmSnaps • NetMirror",
                        addonId = id,
                        streamType = container.name.lowercase(),
                        headers = headers,
                        externalSubtitles = subtitlesList,
                        subtitles = subtitlesList,
                        audioLanguages = if (isHindi) listOf("hi") else listOf("en"),
                        verifiedAudioLanguages = if (isHindi) listOf("hi") else emptyList(),
                        matchScore = if (isHindi) 92.0 else 78.0,
                        container = container
                    )
                )
            }
            return items
        } catch (_: Exception) {
            return emptyList()
        }
    }

    private fun parseQualityFromUrl(url: String): String {
        val match = Regex("""/(480|720|1080|2160)/""").find(url)
        return match?.let { "${it.groupValues[1]}p" } ?: "1080p"
    }
}
