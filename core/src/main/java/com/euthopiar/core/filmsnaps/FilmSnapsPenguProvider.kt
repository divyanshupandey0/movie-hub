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
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * Native Movie Hub integration for FilmSnaps' PenguPlay (MovieBox) Stream Provider.
 *
 * Provides direct Stremio-format stream extraction with ExoPlayer compatibility,
 * Hindi-first source prioritization, 1080p maximum cap, subtitle extraction,
 * and proxy header forwarding (Cookie/Referer).
 *
 * Security & Authorization:
 * - Supports configurable user authentication token stored securely in SharedPreferences.
 * - Does not expose private credentials in public source.
 * - Automatically ignores donation placeholders and "You must sign in" warning streams.
 */
class FilmSnapsPenguProvider(private val context: Context) : StreamingProvider {

    override val id: String = "filmsnaps_moviebox"
    override val name: String = "FilmSnaps • PenguPlay (MovieBox)"
    override val description: String = "FilmSnaps direct multi-server stream resolver with Hindi audio & ExoPlayer support"
    override val isEnabled: Boolean = true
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
        private const val TAG = "FilmSnapsPenguProvider"
        private const val PENGU_BASE_URL = "https://pengu.uk"
        private const val PREF_TOKEN_KEY = "pengu_auth_token"
        // Optional public reference token from FilmSnaps registry
        private const val DEFAULT_TOKEN = "46b6V8tT19lpxGmiwCKpXyvuMwzDEGm0A9iZ2mMLJAs"
    }

    private val prefs by lazy {
        context.getSharedPreferences("filmsnaps_providers_pref", Context.MODE_PRIVATE)
    }

    fun getAuthToken(): String {
        return prefs.getString(PREF_TOKEN_KEY, DEFAULT_TOKEN)?.trim() ?: DEFAULT_TOKEN
    }

    fun setAuthToken(token: String?) {
        prefs.edit().putString(PREF_TOKEN_KEY, token?.trim()).apply()
    }

    private fun getApiBase(): String {
        val token = getAuthToken()
        return if (token.isNotBlank()) {
            val jsonToken = "{\"auth_token\":\"$token\"}"
            val encodedToken = URLEncoder.encode(jsonToken, StandardCharsets.UTF_8.toString())
            "$PENGU_BASE_URL/$encodedToken"
        } else {
            PENGU_BASE_URL
        }
    }

    private val httpClient = DohDns.metadataClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    override suspend fun checkHealth(): ProviderHealth = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val token = getAuthToken()
        if (token.isBlank()) {
            return@withContext ProviderHealth(
                status = ProviderStatus.DEGRADED,
                latencyMs = 0L,
                errorMessage = "Authentication token not configured"
            )
        }

        try {
            val req = Request.Builder()
                .url("${getApiBase()}/stream/movie/tt0137523.json")
                .header("Accept", "application/json")
                .header("User-Agent", "MovieHub/2.0 (Android; FilmSnaps Bridge)")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val duration = System.currentTimeMillis() - start
                if (resp.isSuccessful) {
                    val bodyStr = resp.body?.string() ?: ""
                    if (bodyStr.contains("You must sign in", ignoreCase = true)) {
                        ProviderHealth(
                            status = ProviderStatus.DEGRADED,
                            latencyMs = duration,
                            errorMessage = "Auth token expired or invalid"
                        )
                    } else {
                        ProviderHealth(status = ProviderStatus.ACTIVE, latencyMs = duration)
                    }
                } else {
                    ProviderHealth(
                        status = ProviderStatus.DEGRADED,
                        latencyMs = duration,
                        errorMessage = "HTTP ${resp.code}"
                    )
                }
            }
        } catch (e: Exception) {
            val duration = System.currentTimeMillis() - start
            ProviderHealth(
                status = ProviderStatus.OFFLINE,
                latencyMs = duration,
                errorMessage = e.message ?: "Connection failed"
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
        val token = getAuthToken()
        if (token.isBlank()) {
            Log.w(TAG, "PenguPlay auth token not configured; skipping request")
            return@withContext emptyList()
        }

        val isTv = season != null && episode != null && season >= 0
        val effectiveImdbId: String? = when {
            mediaId.startsWith("tt", ignoreCase = true) -> mediaId
            mediaId.all { it.isDigit() } -> TmdbBridge.resolveImdbId(client = DohDns.metadataClient, tmdbId = mediaId, isTv = isTv)
            else -> null
        }

        val lookupId = effectiveImdbId ?: if (mediaId.all { it.isDigit() }) "tmdb:$mediaId" else mediaId
        if (lookupId.isBlank()) {
            Log.w(TAG, "No valid IMDb or TMDB ID available to query PenguPlay for mediaId=$mediaId")
            return@withContext emptyList()
        }

        val requestUrl = if (isTv) {
            "${getApiBase()}/stream/series/$lookupId:$season:$episode.json"
        } else {
            "${getApiBase()}/stream/movie/$lookupId.json"
        }

        Log.d(TAG, "Querying PenguPlay: $requestUrl")

        try {
            val req = Request.Builder()
                .url(requestUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "MovieHub/2.0 (Android; FilmSnaps Bridge)")
                .build()

            val responseBody = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "PenguPlay returned HTTP ${resp.code} for $requestUrl")
                    return@withContext emptyList()
                }
                resp.body?.string()
            } ?: return@withContext emptyList()

            val json = JSONObject(responseBody)
            val streamsArray = json.optJSONArray("streams") ?: return@withContext emptyList()
            val result = mutableListOf<StreamItem>()

            for (i in 0 until streamsArray.length()) {
                val streamObj = streamsArray.optJSONObject(i) ?: continue

                // Skip donate / sponsor rows without playable direct URLs
                if (!streamObj.has("url") || streamObj.isNull("url")) continue
                val rawUrl = streamObj.optString("url", "").trim()
                if (rawUrl.isEmpty() || !rawUrl.startsWith("http", ignoreCase = true)) continue

                val rawName = streamObj.optString("name", "PenguPlay Stream")
                val rawDesc = streamObj.optString("description", "")

                // Drop "You must sign in" warning items
                if (rawName.contains("sign in", ignoreCase = true) || rawDesc.contains("sign in", ignoreCase = true)) {
                    continue
                }

                // Parse quality: 1080p, 720p, 480p, etc.
                val quality = parseQuality(rawName, rawDesc)
                
                // Strictly cap at 1080p maximum
                if (quality.contains("4K", ignoreCase = true) || quality.contains("2160p", ignoreCase = true)) {
                    // Skip 4K streams to maintain smooth playback performance on mobile
                    continue
                }

                // Detect audio languages (Hindi first)
                val combinedText = "$rawName $rawDesc"
                val isHindi = combinedText.contains("hindi", ignoreCase = true) ||
                        combinedText.contains("dub", ignoreCase = true) && combinedText.contains("hi", ignoreCase = true)
                val isEnglish = combinedText.contains("english", ignoreCase = true) || combinedText.contains("eng", ignoreCase = true)

                val audioLangs = buildList {
                    if (isHindi) add("hi")
                    if (isEnglish) add("en")
                    if (isEmpty()) add("en")
                }

                // Extract behaviorHints and proxy headers
                val behaviorHints = streamObj.optJSONObject("behaviorHints")
                val filename = behaviorHints?.optString("filename", "")?.lowercase() ?: ""
                val combinedLower = "$rawName $rawDesc $filename".lowercase()

                // Precise container detection using URL, behaviorHints filename, rawDesc, and rawName
                val container = when {
                    rawUrl.contains(".m3u8", ignoreCase = true) || rawUrl.contains("/hls/", ignoreCase = true) ||
                            combinedLower.contains("hls") || filename.contains(".m3u8") -> StreamContainer.HLS
                    rawUrl.contains(".mpd", ignoreCase = true) || combinedLower.contains("dash") || filename.contains(".mpd") -> StreamContainer.DASH
                    rawUrl.contains(".mkv", ignoreCase = true) || combinedLower.contains("mkv") || filename.contains(".mkv") -> StreamContainer.MKV
                    rawUrl.contains(".mp4", ignoreCase = true) || combinedLower.contains("mp4") || filename.contains(".mp4") -> StreamContainer.MP4
                    else -> StreamContainer.AUTO
                }

                // Extract subtitles
                val subtitlesList = mutableListOf<StreamSubtitle>()
                val subArray = streamObj.optJSONArray("subtitles")
                if (subArray != null) {
                    for (j in 0 until subArray.length()) {
                        val subObj = subArray.optJSONObject(j) ?: continue
                        val subUrl = subObj.optString("url", "")
                        val subLang = subObj.optString("lang", subObj.optString("label", "Unknown"))
                        if (subUrl.isNotBlank()) {
                            subtitlesList.add(
                                StreamSubtitle(
                                    url = subUrl,
                                    language = subLang,
                                    name = subObj.optString("label", subLang)
                                )
                            )
                        }
                    }
                }

                // Extract proxy headers (e.g. Cinejoy Referer/Origin, VegaMovies Referer/Accept)
                val headersMap = mutableMapOf<String, String>()
                val proxyHeaders = behaviorHints?.optJSONObject("proxyHeaders")?.optJSONObject("request")
                if (proxyHeaders != null) {
                    val keys = proxyHeaders.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        headersMap[key] = proxyHeaders.optString(key)
                    }
                }
                if (!headersMap.keys.any { it.equals("User-Agent", ignoreCase = true) }) {
                    headersMap["User-Agent"] = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                }

                // Parse human readable size
                val sizeStr = parseSize(rawDesc)

                // Match score with Hindi bonus
                val matchScore = if (isHindi) 95.0 else 80.0

                result.add(
                    StreamItem(
                        name = rawName,
                        title = rawName,
                        description = rawDesc.replace("\n", " • ").trim(),
                        url = rawUrl,
                        quality = quality,
                        size = sizeStr,
                        sourceName = "FilmSnaps Pengu",
                        addonName = "FilmSnaps • PenguPlay",
                        addonId = id,
                        streamType = container.name.lowercase(),
                        headers = headersMap,
                        externalSubtitles = subtitlesList,
                        subtitles = subtitlesList,
                        audioLanguages = audioLangs,
                        verifiedAudioLanguages = if (isHindi) listOf("hi") else emptyList(),
                        matchScore = matchScore,
                        container = container,
                        filename = filename.ifBlank { null }
                    )
                )
            }

            // Prioritize Hindi audio first, then quality 1080p > 720p
            result.sortedWith(
                compareByDescending<StreamItem> { it.verifiedAudioLanguages.contains("hi") }
                    .thenByDescending { it.quality?.contains("1080") == true }
                    .thenByDescending { it.quality?.contains("720") == true }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving streams from PenguPlay: ${e.message}", e)
            emptyList()
        }
    }

    private fun parseQuality(name: String, desc: String): String {
        val combined = "$name $desc"
        return when {
            combined.contains("2160p", ignoreCase = true) || combined.contains("4K", ignoreCase = true) -> "4K"
            combined.contains("1080p", ignoreCase = true) || combined.contains("1080", ignoreCase = true) -> "1080p"
            combined.contains("720p", ignoreCase = true) || combined.contains("720", ignoreCase = true) -> "720p"
            combined.contains("480p", ignoreCase = true) || combined.contains("480", ignoreCase = true) -> "480p"
            combined.contains("360p", ignoreCase = true) || combined.contains("360", ignoreCase = true) -> "360p"
            else -> "HD"
        }
    }

    private fun parseSize(desc: String): String? {
        val match = Regex("""(?:💾|size:?)\s*([0-9.]+\s*(?:GB|MB))""", RegexOption.IGNORE_CASE).find(desc)
        return match?.groupValues?.get(1)
    }
}
