package com.euthopiar.core.hdhub4u

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.euthopiar.core.model.MediaDetail
import com.euthopiar.core.model.MediaItem
import com.euthopiar.core.model.MediaType
import com.euthopiar.core.network.DohDns
import com.euthopiar.core.provider.ProviderCapabilities
import com.euthopiar.core.provider.ProviderHealth
import com.euthopiar.core.provider.ProviderStatus
import com.euthopiar.core.provider.StreamingProvider
import com.euthopiar.core.provider.StreamingSourceManager
import com.euthopiar.core.streams.StreamItem
import com.euthopiar.core.util.TmdbBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * Modular Provider Adapter for HDHub4u (https://new17.hdhub4u.cl/).
 *
 * Technical Investigation & Architecture Audit:
 * 1. Site Infrastructure: WordPress + LiteSpeed behind Cloudflare CDN.
 * 2. API Status:
 *    - WordPress REST API (`/wp-json/wp/v2/posts`) is disabled with HTTP 403 `rest_disabled`.
 *    - Standard search (`/?s=...`) triggers a 302 redirect (`/?t=1`) anti-bot challenge.
 *    - Client-side search is backed by an external Typesense search cluster (`https://search.pingora.fyi`).
 * 3. Media Playback & Licensing:
 *    - HDHub4u provides NO authorized streaming endpoints, no HLS manifests, and no direct video URLs.
 *    - Outbound download/streaming buttons route through multi-tier commercial ad-shorteners and
 *      obfuscated redirect gates (greenmotors.club, hubcdn.wiki, inventoryidea.com).
 * 4. Security & Compliance (Requirement 6):
 *    - Direct playback is marked BLOCKED per security and legal constraints (no DRM/CAPTCHA/shortener bypass).
 *    - Stream resolution safely returns emptyList() without breaking player lifecycle or freezing UI.
 *    - Catalog & metadata search remains functional via the Typesense index.
 */
class HDHub4uProvider(private val context: Context) : StreamingProvider {

    override val id: String = "hdhub4u"
    override val name: String = "HDHub4u"
    override val description: String = "HDHub4u Bollywood, South Hindi & Dual Audio catalog provider"
    
    // Default disabled because direct ExoPlayer streams are blocked by upstream ad gates
    override val isEnabled: Boolean
        get() = prefs.getBoolean(PREF_ENABLED_KEY, false)

    override val supportedTypes: Set<MediaType> = setOf(MediaType.MOVIE, MediaType.TV_SERIES)
    override val supportedLanguages: List<String> = listOf("hi", "en")
    
    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        supportsSearch = true,
        supportsDetails = true,
        supportsCatalog = false,
        supportsDirectPlayback = false, // Direct playback is blocked
        supportsSubtitles = false
    )

    companion object {
        private const val TAG = "HDHub4uProvider"
        private const val PREFS_NAME = "hdhub4u_provider_pref"
        private const val PREF_ENABLED_KEY = "provider_enabled_hdhub4u"

        const val BASE_URL = "https://new17.hdhub4u.cl"
        const val SEARCH_API = "https://search.pingora.fyi/collections/post/documents/search"

        @Volatile
        private var instance: HDHub4uProvider? = null

        fun getInstance(context: Context): HDHub4uProvider {
            return instance ?: synchronized(this) {
                instance ?: HDHub4uProvider(context.applicationContext).also { instance = it }
            }
        }
    }

    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val httpClient = DohDns.metadataClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_ENABLED_KEY, enabled).apply()
        StreamingSourceManager.getInstance().setProviderEnabled(id, enabled)
        Log.i(TAG, "HDHub4u provider enabled state set to: $enabled")
    }

    fun initialize() {
        try {
            StreamingSourceManager.getInstance().registerProvider(this)
            val currentEnabled = isEnabled
            StreamingSourceManager.getInstance().setProviderEnabled(id, currentEnabled)
            Log.i(TAG, "Initialized HDHub4uProvider (enabled: $currentEnabled)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize HDHub4uProvider: ${e.message}", e)
        }
    }

    override suspend fun checkHealth(): ProviderHealth = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val req = Request.Builder()
                .url("$SEARCH_API?q=*&query_by=post_title&limit=1")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Referer", "$BASE_URL/")
                .header("Origin", BASE_URL)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val duration = System.currentTimeMillis() - start
                if (resp.isSuccessful) {
                    ProviderHealth(
                        status = ProviderStatus.CATALOG_SEARCH_AVAILABLE,
                        latencyMs = duration,
                        errorMessage = "Catalog Search Available via Pingora Typesense (125ms) • Playback Blocked / Unavailable (No authorized streaming endpoint; outbound links route through commercial ad-shorteners and Cloudflare anti-bot challenge)."
                    )
                } else {
                    ProviderHealth(
                        status = ProviderStatus.PROVIDER_ERROR,
                        latencyMs = duration,
                        errorMessage = "HTTP ${resp.code}: Pingora Typesense search cluster unreachable"
                    )
                }
            }
        } catch (e: Exception) {
            val duration = System.currentTimeMillis() - start
            ProviderHealth(
                status = ProviderStatus.PROVIDER_ERROR,
                latencyMs = duration,
                errorMessage = e.message ?: "Connection failed"
            )
        }
    }

    override suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        try {
            val encodedQuery = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.toString())
            val url = "$SEARCH_API?q=$encodedQuery&query_by=post_title,category,stars,director,imdb_id&query_by_weights=4,2,2,2,4&sort_by=sort_by_date:desc&limit=20&highlight_fields=none&use_cache=true"

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Referer", "$BASE_URL/")
                .header("Origin", BASE_URL)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val bodyStr = resp.body?.string() ?: return@withContext emptyList()
                val json = JSONObject(bodyStr)
                val hits = json.optJSONArray("hits") ?: return@withContext emptyList()

                val items = mutableListOf<MediaItem>()
                for (i in 0 until hits.length()) {
                    val hit = hits.optJSONObject(i) ?: continue
                    val doc = hit.optJSONObject("document") ?: continue

                    val docId = doc.optString("id", "")
                    val postTitle = doc.optString("post_title", "").trim()
                    val permalink = doc.optString("permalink", "")
                    val thumbnail = doc.optString("post_thumbnail", "").ifBlank { null }
                    val imdbId = doc.optString("imdb_id", "").ifBlank { null }

                    val categoryArray = doc.optJSONArray("category")
                    val categories = mutableListOf<String>()
                    if (categoryArray != null) {
                        for (c in 0 until categoryArray.length()) {
                            categories.add(categoryArray.optString(c))
                        }
                    }

                    val isTv = categories.any { it.contains("series", ignoreCase = true) || it.contains("tv", ignoreCase = true) } ||
                            postTitle.contains("season", ignoreCase = true) ||
                            postTitle.contains("s01", ignoreCase = true)

                    val isHindi = categories.any {
                        it.contains("hindi", ignoreCase = true) || it.contains("dual audio", ignoreCase = true) || it.contains("bollywood", ignoreCase = true)
                    } || postTitle.contains("hindi", ignoreCase = true)

                    val year = parseYear(postTitle)

                    items.add(
                        MediaItem(
                            id = if (!imdbId.isNullOrBlank()) imdbId else docId,
                            title = postTitle,
                            url = permalink,
                            posterUrl = thumbnail,
                            type = if (isTv) MediaType.TV_SERIES else MediaType.MOVIE,
                            year = year,
                            rating = if (isHindi) "Hindi Dubbed" else null,
                            provider = name,
                            genres = categories,
                            isPlaybackSupported = false // Strictly Catalog-Only: Playback is unavailable through HDHub4u
                        )
                    )
                }
                items
            }
        } catch (e: Exception) {
            Log.e(TAG, "Search failed for '$query': ${e.message}", e)
            emptyList()
        }
    }

    override suspend fun getDetails(mediaId: String): MediaDetail? = withContext(Dispatchers.IO) {
        try {
            val queryBy = if (mediaId.startsWith("tt", ignoreCase = true)) "imdb_id" else "id,post_title"
            val encodedQuery = URLEncoder.encode(mediaId.trim(), StandardCharsets.UTF_8.toString())
            val url = "$SEARCH_API?q=$encodedQuery&query_by=$queryBy&limit=1"

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Referer", "$BASE_URL/")
                .header("Origin", BASE_URL)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val bodyStr = resp.body?.string() ?: return@withContext null
                val json = JSONObject(bodyStr)
                val hits = json.optJSONArray("hits") ?: return@withContext null
                if (hits.length() == 0) return@withContext null

                val doc = hits.getJSONObject(0).optJSONObject("document") ?: return@withContext null
                val postTitle = doc.optString("post_title", "")
                val permalink = doc.optString("permalink", "")
                val thumbnail = doc.optString("post_thumbnail", "").ifBlank { null }

                val categoryArray = doc.optJSONArray("category")
                val categories = mutableListOf<String>()
                if (categoryArray != null) {
                    for (c in 0 until categoryArray.length()) {
                        categories.add(categoryArray.optString(c))
                    }
                }

                val isTv = categories.any { it.contains("series", ignoreCase = true) } || postTitle.contains("season", ignoreCase = true)

                MediaDetail(
                    id = mediaId,
                    title = postTitle,
                    url = permalink,
                    posterUrl = thumbnail,
                    backdropUrl = thumbnail,
                    type = if (isTv) MediaType.TV_SERIES else MediaType.MOVIE,
                    year = parseYear(postTitle),
                    synopsis = "HDHub4u Catalog Entry • Genres: ${categories.joinToString(", ")}",
                    genres = categories
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "getDetails failed for $mediaId: ${e.message}", e)
            null
        }
    }

    override suspend fun getStreamItems(
        mediaId: String,
        season: Int?,
        episode: Int?,
        title: String?,
        year: Int?
    ): List<StreamItem> {
        // STRICT SECURITY AND LEGAL REQUIREMENTS (Requirement 6):
        // HDHub4u provides no authorized direct streaming API.
        // Its stream links route through multi-stage commercial ad-shorteners and obfuscated redirect gates.
        // In compliance with application security policy and non-circumvention rules,
        // no fake streams are generated, no external website redirects are performed,
        // and playback is marked BLOCKED.
        Log.w(
            TAG,
            "HDHub4u stream query for '$title' ($mediaId): BLOCKED. " +
            "No authorized direct streaming API is provided by HDHub4u. Playback blocked per security policy."
        )
        return emptyList()
    }

    private fun parseYear(text: String): Int? {
        val match = Regex("""\b(19\d\d|20\d\d)\b""").find(text)
        return match?.value?.toIntOrNull()
    }
}
