package com.appmovie.data.network

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.appmovie.R
import com.appmovie.data.model.CastMember
import com.appmovie.data.model.MovieSubject
import com.appmovie.data.model.MovieSubjectAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class TvShowsHubData(
    val featured: List<MovieSubject> = emptyList(),
    val trending: List<MovieSubject> = emptyList(),
    val popular: List<MovieSubject> = emptyList(),
    val topRated: List<MovieSubject> = emptyList(),
    val airingToday: List<MovieSubject> = emptyList(),
    val onTheAir: List<MovieSubject> = emptyList(),
    val recentlyAdded: List<MovieSubject> = emptyList()
)

@JsonClass(generateAdapter = true)
data class HomeCuratedFeeds(
    val top10Today: List<MovieSubject> = emptyList(),
    val trendingNow: List<MovieSubject> = emptyList(),
    val recommendedForYou: List<MovieSubject> = emptyList(),
    val upcomingMovies: List<MovieSubject> = emptyList(),
    val popularFranchises: List<MovieSubject> = emptyList(),
    val topRatedMixed: List<MovieSubject> = emptyList(),
    val popularMovies: List<MovieSubject> = emptyList(),
    val popularTvShows: List<MovieSubject> = emptyList(),
    val upcomingTvShows: List<MovieSubject> = emptyList(),
    val recentlyAddedSeries: List<MovieSubject> = emptyList(),
    val recentlyAddedMovies: List<MovieSubject> = emptyList(),
    val trendingMovies: List<MovieSubject> = emptyList(),
    val topRatedMovies: List<MovieSubject> = emptyList(),
    val popularAnime: List<MovieSubject> = emptyList(),
    val hollywoodCollection: List<MovieSubject> = emptyList(),
    val indianCinema: List<MovieSubject> = emptyList()
) {
    val isReady: Boolean
        get() = top10Today.isNotEmpty() || trendingNow.isNotEmpty() || popularMovies.isNotEmpty()
}

data class TmdbTitleAssets(
    val tmdbId: Int? = null,
    val logoUrl: String? = null,
    val backdropUrl: String? = null,
    val ageRating: String? = null,
    val director: String? = null,
    val runtime: String? = null,
    val releaseDate: String? = null,
    val language: String? = null,
    val imdbRating: String? = null,
    val trailerKey: String? = null,
    val genres: List<String> = emptyList(),
    val cast: List<CastMember> = emptyList()
)

data class OttPlatform(
    val id: String,
    val name: String,
    val iconRes: Int,
    val brandColor: Color,
    val bgGradientTop: Color,
    val watchProviderId: Int? = null,
    val networkId: Int? = null,
    val companyId: Int? = null,
    val castlePlatformId: Int? = null
)

object TmdbOttService {
    private val plainClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val dohDns = object : Dns {
        private val fallbackIps = listOf(
            InetAddress.getByName("3.175.86.50"),
            InetAddress.getByName("3.175.86.37"),
            InetAddress.getByName("3.175.86.103"),
            InetAddress.getByName("3.175.86.67")
        )

        override fun lookup(hostname: String): List<InetAddress> {
            try {
                val appDoh = AppDohDns.lookup(hostname)
                if (appDoh.isNotEmpty()) return appDoh
            } catch (_: Exception) {}

            try {
                val sys = Dns.SYSTEM.lookup(hostname)
                if (sys.isNotEmpty()) return sys
            } catch (_: Exception) {}

            if (hostname.contains("themoviedb.org")) {
                try {
                    val req = Request.Builder()
                        .url("https://dns.google/resolve?name=$hostname&type=A")
                        .build()
                    val resp = plainClient.newCall(req).execute().use { r ->
                        if (r.isSuccessful) r.body?.string() else null
                    }
                    if (resp != null) {
                        val obj = JSONObject(resp)
                        val ans = obj.optJSONArray("Answer")
                        val list = mutableListOf<InetAddress>()
                        if (ans != null) {
                            for (i in 0 until ans.length()) {
                                val item = ans.getJSONObject(i)
                                if (item.optInt("type") == 1) {
                                    val ip = item.optString("data")
                                    if (ip.isNotBlank()) {
                                        list.add(InetAddress.getByName(ip))
                                    }
                                }
                            }
                        }
                        if (list.isNotEmpty()) return list
                    }
                } catch (_: Exception) {}

                return fallbackIps
            }

            return Dns.SYSTEM.lookup(hostname)
        }
    }

    private val client = OkHttpClient.Builder()
        .dns(dohDns)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val tmdbApiKey: String
        get() = com.appmovie.BuildConfig.TMDB_API_KEY.trim()

    val movieBoxPlatforms = listOf(
        OttPlatform(
            id = "netflix",
            name = "Netflix",
            iconRes = R.drawable.ic_ott_netflix,
            brandColor = Color(0xFFE50914),
            bgGradientTop = Color(0xFF260608),
            watchProviderId = 8,
            networkId = 213
        ),
        OttPlatform(
            id = "prime",
            name = "Prime Video",
            iconRes = R.drawable.ic_ott_prime,
            brandColor = Color(0xFF00A8E1),
            bgGradientTop = Color(0xFF0C1826),
            watchProviderId = 119,
            networkId = 1024
        ),
        OttPlatform(
            id = "hotstar",
            name = "JioHotstar",
            iconRes = R.drawable.ic_ott_hotstar,
            brandColor = Color(0xFF8338EC),
            bgGradientTop = Color(0xFF1B0E38),
            watchProviderId = 2336,
            networkId = 2739
        ),
        OttPlatform(
            id = "pikashow",
            name = "PikaShow",
            iconRes = R.drawable.ic_ott_pikashow,
            brandColor = Color(0xFFFBBF24),
            bgGradientTop = Color(0xFF261A05)
        ),
        OttPlatform(
            id = "mxplayer",
            name = "MX Player",
            iconRes = R.drawable.ic_ott_mxplayer,
            brandColor = Color(0xFF0088FF),
            bgGradientTop = Color(0xFF061A33),
            watchProviderId = 515
        ),
        OttPlatform(
            id = "appletv",
            name = "Apple TV+",
            iconRes = R.drawable.ic_ott_appletv,
            brandColor = Color(0xFFFFFFFF),
            bgGradientTop = Color(0xFF1A1A1E),
            watchProviderId = 350,
            networkId = 2552
        ),
        OttPlatform(
            id = "hbo",
            name = "HBO",
            iconRes = R.drawable.ic_ott_hbo,
            brandColor = Color(0xFF5822B4),
            bgGradientTop = Color(0xFF140D2E),
            networkId = 49,
            companyId = 174
        ),
        OttPlatform(
            id = "sonyliv",
            name = "Sony LIV",
            iconRes = R.drawable.ic_ott_sonyliv,
            brandColor = Color(0xFFFF9900),
            bgGradientTop = Color(0xFF1E1408),
            watchProviderId = 237
        ),
        OttPlatform(
            id = "zee5",
            name = "ZEE5",
            iconRes = R.drawable.ic_ott_zee5,
            brandColor = Color(0xFFE81C76),
            bgGradientTop = Color(0xFF1F0815),
            watchProviderId = 232
        )
    )

    val castlePlatforms = listOf(
        OttPlatform(
            id = "castle_netflix",
            name = "Netflix",
            iconRes = R.drawable.ic_ott_netflix,
            brandColor = Color(0xFFE50914),
            bgGradientTop = Color(0xFF260608),
            castlePlatformId = 5
        ),
        OttPlatform(
            id = "castle_disney",
            name = "Disney+ Hotstar",
            iconRes = R.drawable.ic_ott_disney,
            brandColor = Color(0xFF0C2054),
            bgGradientTop = Color(0xFF081232),
            castlePlatformId = 19
        ),
        OttPlatform(
            id = "castle_prime",
            name = "Prime Video",
            iconRes = R.drawable.ic_ott_prime,
            brandColor = Color(0xFF00A8E1),
            bgGradientTop = Color(0xFF0C1826),
            castlePlatformId = 22
        ),
        OttPlatform(
            id = "castle_zee5",
            name = "ZEE5",
            iconRes = R.drawable.ic_ott_zee5,
            brandColor = Color(0xFFE81C76),
            bgGradientTop = Color(0xFF1F0815),
            castlePlatformId = 20
        ),
        OttPlatform(
            id = "castle_mxplayer",
            name = "MX Player",
            iconRes = R.drawable.ic_ott_mxplayer,
            brandColor = Color(0xFF0056FF),
            bgGradientTop = Color(0xFF0A1C40),
            castlePlatformId = 9
        ),
        OttPlatform(
            id = "castle_crunchyroll",
            name = "Crunchyroll",
            iconRes = R.drawable.ic_ott_crunchyroll,
            brandColor = Color(0xFFF47521),
            bgGradientTop = Color(0xFF2E1505),
            castlePlatformId = 26
        )
    )

    val allPlatforms: List<OttPlatform> get() = movieBoxPlatforms

    private fun makeRequest(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.string() else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun queryTmdb(endpoint: String, params: String): List<MovieSubject> {
        val key = tmdbApiKey
        if (key.isEmpty()) return emptyList()
        val safeParams = if (params.contains("include_adult=")) params else "$params&include_adult=false"
        val url = "https://api.themoviedb.org/3/$endpoint?api_key=$key&$safeParams"
        val json = makeRequest(url) ?: return emptyList()

        return parseTmdbResults(json, isTv = endpoint.startsWith("tv/") || endpoint.contains("/tv"))
    }

    private fun parseTmdbResults(jsonStr: String, isTv: Boolean): List<MovieSubject> {
        val list = mutableListOf<MovieSubject>()
        try {
            val root = JSONObject(jsonStr)
            val results = root.optJSONArray("results") ?: return emptyList()
            for (i in 0 until results.length()) {
                val item = results.getJSONObject(i)
                if (item.optBoolean("adult", false)) continue
                val mediaType = item.optString("media_type", "")
                val isTvItem = when {
                    mediaType.equals("tv", ignoreCase = true) -> true
                    mediaType.equals("movie", ignoreCase = true) -> false
                    else -> isTv
                }
                val id = item.optLong("id")
                val title = if (isTvItem) item.optString("name") else item.optString("title")
                val origTitle = if (isTvItem) item.optString("original_name") else item.optString("original_title")
                val name = if (title.isNotBlank()) title else origTitle
                val posterPath = item.optString("poster_path")
                val backdropPath = item.optString("backdrop_path")
                val overview = item.optString("overview")
                if (com.appmovie.util.ContentSafetyFilter.isExplicitAdult(
                        adultFlag = item.optBoolean("adult", false),
                        title = name,
                        overview = overview
                    )
                ) continue
                val voteAvg = item.optDouble("vote_average", 0.0)
                val dateStr = if (isTvItem) item.optString("first_air_date") else item.optString("release_date")
                val cleanReleaseDate = dateStr.takeIf { it.isNotBlank() && it != "null" && it.length >= 10 }?.substring(0, 10)
                val year = if (dateStr.length >= 4) dateStr.substring(0, 4) else null

                val posterUrl = if (posterPath.isNotBlank() && posterPath != "null") {
                    "https://image.tmdb.org/t/p/w500$posterPath"
                } else if (backdropPath.isNotBlank() && backdropPath != "null") {
                    "https://image.tmdb.org/t/p/w500$backdropPath"
                } else ""

                val backdropUrl = if (backdropPath.isNotBlank() && backdropPath != "null") {
                    "https://image.tmdb.org/t/p/w1280$backdropPath"
                } else null

                if (name.isNotBlank() && posterUrl.isNotBlank()) {
                    list.add(
                        MovieSubject(
                            id = "tmdb_$id",
                            name = name,
                            poster = posterUrl,
                            description = overview,
                            rating = if (voteAvg > 0.0) String.format("%.1f", voteAvg) else null,
                            year = year,
                            isTvShow = isTvItem,
                            backdrop = backdropUrl,
                            releaseDate = cleanReleaseDate
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        return list
    }

    suspend fun getTopMovies(platform: OttPlatform): List<MovieSubject> = withContext(Dispatchers.IO) {
        val paramBuilder = StringBuilder("sort_by=popularity.desc&page=1")
        if (platform.watchProviderId != null) {
            paramBuilder.append("&watch_region=IN&with_watch_providers=${platform.watchProviderId}")
        } else if (platform.companyId != null) {
            paramBuilder.append("&with_companies=${platform.companyId}")
        }
        queryTmdb("discover/movie", paramBuilder.toString()).take(10)
    }

    suspend fun getTopShows(platform: OttPlatform): List<MovieSubject> = withContext(Dispatchers.IO) {
        val paramBuilder = StringBuilder("sort_by=popularity.desc&page=1")
        if (platform.networkId != null) {
            paramBuilder.append("&with_networks=${platform.networkId}")
        } else if (platform.watchProviderId != null) {
            paramBuilder.append("&watch_region=IN&with_watch_providers=${platform.watchProviderId}")
        }
        queryTmdb("discover/tv", paramBuilder.toString()).take(10)
    }

    suspend fun getRecentlyAdded(platform: OttPlatform, page: Int = 1): List<MovieSubject> = withContext(Dispatchers.IO) {
        val paramBuilder = StringBuilder("sort_by=popularity.desc&page=$page")
        if (platform.watchProviderId != null) {
            paramBuilder.append("&watch_region=IN&with_watch_providers=${platform.watchProviderId}")
        } else if (platform.networkId != null) {
            paramBuilder.append("&with_networks=${platform.networkId}")
        } else if (platform.companyId != null) {
            paramBuilder.append("&with_companies=${platform.companyId}")
        }
        queryTmdb("discover/movie", paramBuilder.toString())
    }

    suspend fun getPopularShows(platform: OttPlatform): List<MovieSubject> = withContext(Dispatchers.IO) {
        val paramBuilder = StringBuilder("sort_by=popularity.desc&page=2")
        if (platform.networkId != null) {
            paramBuilder.append("&with_networks=${platform.networkId}")
        } else if (platform.watchProviderId != null) {
            paramBuilder.append("&watch_region=IN&with_watch_providers=${platform.watchProviderId}")
        }
        queryTmdb("discover/tv", paramBuilder.toString())
    }

    suspend fun getGenreContent(platform: OttPlatform, genreId: Int, isTv: Boolean = false): List<MovieSubject> = withContext(Dispatchers.IO) {
        val endpoint = if (isTv) "discover/tv" else "discover/movie"
        val paramBuilder = StringBuilder("sort_by=popularity.desc&with_genres=$genreId&page=1")
        if (platform.watchProviderId != null) {
            paramBuilder.append("&watch_region=IN&with_watch_providers=${platform.watchProviderId}")
        } else if (platform.networkId != null && isTv) {
            paramBuilder.append("&with_networks=${platform.networkId}")
        } else if (platform.companyId != null) {
            paramBuilder.append("&with_companies=${platform.companyId}")
        }
        queryTmdb(endpoint, paramBuilder.toString())
    }

    suspend fun searchPlatform(platform: OttPlatform, query: String): List<MovieSubject> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        val movies = queryTmdb("search/movie", "query=$encoded&page=1")
        val shows = queryTmdb("search/tv", "query=$encoded&page=1")
        (movies + shows).sortedByDescending { it.rating?.toDoubleOrNull() ?: 0.0 }
    }

    private val starRatingCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    suspend fun fetchStarRating(title: String, isTv: Boolean): String? = withContext(Dispatchers.IO) {
        val cleanTitle = title.replace(Regex("\\[.*?\\]|\\(.*?\\)"), "").trim()
        if (cleanTitle.isBlank()) return@withContext null
        val cacheKey = "${if (isTv) "tv" else "mv"}_${cleanTitle.lowercase()}"
        starRatingCache[cacheKey]?.let { return@withContext it.ifEmpty { null } }

        val encoded = java.net.URLEncoder.encode(cleanTitle, "UTF-8")
        val endpoint = if (isTv) "search/tv" else "search/movie"
        val key = tmdbApiKey
        if (key.isEmpty()) return@withContext null
        val url = "https://api.themoviedb.org/3/$endpoint?api_key=$key&query=$encoded&language=en-US&page=1"
        val json = makeRequest(url) ?: return@withContext null
        try {
            val results = JSONObject(json).optJSONArray("results") ?: return@withContext null
            val first = results.optJSONObject(0) ?: return@withContext null
            val voteAvg = first.optDouble("vote_average", 0.0)
            val formatted = if (voteAvg > 0.0) String.format(java.util.Locale.US, "%.1f", voteAvg) else ""
            starRatingCache[cacheKey] = formatted
            formatted.ifEmpty { null }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchTitleMetadata(title: String, isTv: Boolean): Pair<List<Int>, String?> = withContext(Dispatchers.IO) {
        val cleanTitle = title.replace(Regex("\\[.*?\\]|\\(.*?\\)"), "").trim()
        if (cleanTitle.isBlank()) return@withContext Pair(emptyList(), null)
        val encoded = java.net.URLEncoder.encode(cleanTitle, "UTF-8")
        val endpoint = if (isTv) "search/tv" else "search/movie"
        val key = tmdbApiKey
        if (key.isEmpty()) return@withContext Pair(emptyList(), null)
        val url = "https://api.themoviedb.org/3/$endpoint?api_key=$key&query=$encoded&language=en-US&page=1"
        val json = makeRequest(url) ?: return@withContext Pair(emptyList(), null)
        try {
            val results = JSONObject(json).optJSONArray("results") ?: return@withContext Pair(emptyList(), null)
            val first = results.optJSONObject(0) ?: return@withContext Pair(emptyList(), null)
            val genreArr = first.optJSONArray("genre_ids")
            val genres = mutableListOf<Int>()
            if (genreArr != null) {
                for (i in 0 until genreArr.length()) {
                    genres.add(genreArr.optInt(i))
                }
            }
            val origLang = first.optString("original_language").takeIf { it.isNotBlank() }
            Pair(genres, origLang)
        } catch (_: Exception) {
            Pair(emptyList(), null)
        }
    }

    suspend fun discoverRecentReleases(
        isTv: Boolean,
        genreIds: List<Int>,
        language: String?,
        isAnime: Boolean
    ): List<MovieSubject> = withContext(Dispatchers.IO) {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, -30)
        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val minDate = dateFormat.format(cal.time)
        val today = dateFormat.format(java.util.Date())

        val endpoint = if (isTv) "discover/tv" else "discover/movie"
        val dateParam = if (isTv) "first_air_date" else "primary_release_date"

        val params = StringBuilder("language=en-US&sort_by=popularity.desc&page=1&vote_count.gte=5")
        params.append("&$dateParam.gte=$minDate&$dateParam.lte=$today")

        if (isAnime) {
            params.append("&with_genres=16&with_original_language=ja")
        } else {
            if (genreIds.isNotEmpty()) {
                params.append("&with_genres=${genreIds.take(2).joinToString("|")}")
            }
            if (!language.isNullOrBlank()) {
                params.append("&with_original_language=$language")
            }
        }
        val strictResults = queryTmdb(endpoint, params.toString())
        if (strictResults.size >= 8) return@withContext strictResults

        // Broaden window (180 days) & drop strict language filter if recent niche results are sparse
        val calBroad = java.util.Calendar.getInstance()
        calBroad.add(java.util.Calendar.DAY_OF_YEAR, -180)
        val broadMinDate = dateFormat.format(calBroad.time)
        val broadParams = StringBuilder("language=en-US&sort_by=popularity.desc&page=1&vote_count.gte=20")
        broadParams.append("&$dateParam.gte=$broadMinDate&$dateParam.lte=$today")
        if (isAnime) {
            broadParams.append("&with_genres=16&with_original_language=ja")
        } else if (genreIds.isNotEmpty()) {
            broadParams.append("&with_genres=${genreIds.take(2).joinToString("|")}")
        }
        val broadResults = queryTmdb(endpoint, broadParams.toString())
        val combined = (strictResults + broadResults).distinctBy { it.id }
        if (combined.size >= 5) return@withContext combined

        val trendingEndpoint = if (isTv) "trending/tv/week" else "trending/movie/week"
        val trendingResults = queryTmdb(trendingEndpoint, "language=en-US")
        (combined + trendingResults).distinctBy { it.id }
    }

    private val posterFallbackCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    suspend fun searchPosterUrl(rawTitle: String, isTvShow: Boolean): String? = withContext(Dispatchers.IO) {
        val cleaned = rawTitle
            .replace(Regex("\\[.*?\\]|\\(.*?\\)"), " ")
            .replace(Regex("(?i)\\b(hindi|english|tamil|telugu|dual|dubbed|dub|sub|season\\s*\\d+|s\\d+)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) return@withContext null

        val cacheKey = "${isTvShow}_${cleaned.lowercase()}"
        posterFallbackCache[cacheKey]?.let { return@withContext it.ifEmpty { null } }

        val encoded = java.net.URLEncoder.encode(cleaned, "UTF-8")
        val endpoint = if (isTvShow) "search/tv" else "search/movie"
        val key = tmdbApiKey
        if (key.isEmpty()) return@withContext null
        var json = makeRequest("https://api.themoviedb.org/3/$endpoint?api_key=$key&query=$encoded&language=en-US&include_adult=false&page=1")
        if (json == null) {
            json = makeRequest("https://api.themoviedb.org/3/search/multi?api_key=$key&query=$encoded&language=en-US&include_adult=false&page=1")
        }
        if (json == null) return@withContext null

        try {
            val root = JSONObject(json)
            val results = root.optJSONArray("results") ?: return@withContext null
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val posterPath = item.optString("poster_path")
                if (posterPath.isNotBlank() && posterPath != "null") {
                    val fullUrl = "https://image.tmdb.org/t/p/w500$posterPath"
                    posterFallbackCache[cacheKey] = fullUrl
                    return@withContext fullUrl
                }
            }
        } catch (_: Exception) {}
        posterFallbackCache[cacheKey] = ""
        null
    }

    suspend fun searchSuggestions(query: String, animeOnly: Boolean = false): List<String> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val encoded = java.net.URLEncoder.encode(clean, "UTF-8")
        val key = tmdbApiKey
        if (key.isEmpty()) return@withContext emptyList()
        val url = "https://api.themoviedb.org/3/search/multi?api_key=$key&query=$encoded&language=en-US&include_adult=false&page=1"
        val json = makeRequest(url) ?: return@withContext emptyList()

        val titles = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        try {
            val root = JSONObject(json)
            val results = root.optJSONArray("results") ?: return@withContext emptyList()
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val mediaType = item.optString("media_type")
                if (mediaType != "movie" && mediaType != "tv") continue
                if (item.optBoolean("adult", false)) continue

                if (animeOnly) {
                    val genreIds = item.optJSONArray("genre_ids")
                    var hasAnimation = false
                    if (genreIds != null) {
                        for (g in 0 until genreIds.length()) {
                            if (genreIds.optInt(g) == 16) {
                                hasAnimation = true
                                break
                            }
                        }
                    }
                    if (!hasAnimation) continue

                    val origLang = item.optString("original_language")
                    val originCountries = item.optJSONArray("origin_country")
                    var isJapan = origLang.equals("ja", ignoreCase = true)
                    if (!isJapan && originCountries != null) {
                        for (c in 0 until originCountries.length()) {
                            if (originCountries.optString(c).equals("JP", ignoreCase = true)) {
                                isJapan = true
                                break
                            }
                        }
                    }
                    if (!isJapan) continue
                }

                val title = (if (mediaType == "tv") item.optString("name") else item.optString("title"))
                    .ifBlank { if (mediaType == "tv") item.optString("original_name") else item.optString("original_title") }
                    .trim()
                if (title.isNotEmpty() && seen.add(title.lowercase())) {
                    titles.add(title)
                    if (titles.size >= 15) break
                }
            }
        } catch (_: Exception) {}
        titles
    }

    private val titleAssetsCache = ConcurrentHashMap<String, TmdbTitleAssets>()
    private val seasonOverviewCache = ConcurrentHashMap<String, Map<Int, Pair<String, String>>>()

    suspend fun fetchTitleAssets(
        title: String,
        year: String?,
        isTvShow: Boolean
    ): TmdbTitleAssets = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return@withContext TmdbTitleAssets()

        val cacheKey = "${cleanTitle.lowercase()}|${year.orEmpty().trim()}|$isTvShow"
        titleAssetsCache[cacheKey]?.let { return@withContext it }

        val mediaType = if (isTvShow) "tv" else "movie"
        val encodedQuery = URLEncoder.encode(cleanTitle, "UTF-8")
        val numericYear = year?.filter { it.isDigit() }?.takeIf { it.length == 4 }

        val apiKey = tmdbApiKey
        if (apiKey.isEmpty()) return@withContext TmdbTitleAssets()

        run {
            try {
                val yearParam = if (numericYear != null) {
                    if (isTvShow) "&first_air_date_year=$numericYear" else "&year=$numericYear"
                } else ""

                var searchUrl = "https://api.themoviedb.org/3/search/$mediaType?api_key=$apiKey&query=$encodedQuery$yearParam"
                var searchBody = executeGet(searchUrl)
                var results = searchBody?.let { JSONObject(it).optJSONArray("results") }

                if ((results == null || results.length() == 0) && yearParam.isNotEmpty()) {
                    searchUrl = "https://api.themoviedb.org/3/search/$mediaType?api_key=$apiKey&query=$encodedQuery"
                    searchBody = executeGet(searchUrl)
                    results = searchBody?.let { JSONObject(it).optJSONArray("results") }
                }

                if (results == null || results.length() == 0) {
                    val altType = if (isTvShow) "movie" else "tv"
                    searchUrl = "https://api.themoviedb.org/3/search/$altType?api_key=$apiKey&query=$encodedQuery"
                    searchBody = executeGet(searchUrl)
                    results = searchBody?.let { JSONObject(it).optJSONArray("results") }
                }

                if (results == null || results.length() == 0) return@run

                val bestMatch = results.getJSONObject(0)
                val tmdbId = bestMatch.optInt("id", 0)
                if (tmdbId <= 0) return@run

                val detailUrl = "https://api.themoviedb.org/3/$mediaType/$tmdbId?api_key=$apiKey&append_to_response=images,videos,credits,content_ratings,release_dates&include_image_language=en,null"
                val detailBody = executeGet(detailUrl) ?: return@run
                val detailJson = JSONObject(detailBody)

                // 1. Official Transparent Clear Logo (prefer English, fallback to any available)
                val logosArr = detailJson.optJSONObject("images")?.optJSONArray("logos")
                var selectedLogoPath: String? = null
                if (logosArr != null && logosArr.length() > 0) {
                    var bestScore = -1.0
                    var fallbackPath: String? = null
                    for (i in 0 until logosArr.length()) {
                        val logoObj = logosArr.getJSONObject(i)
                        val fp = logoObj.optString("file_path")
                        if (fp.isBlank()) continue
                        if (fallbackPath == null) fallbackPath = fp
                        val lang = logoObj.optString("iso_639_1")
                        val vote = logoObj.optDouble("vote_average", 0.0)
                        val isPng = fp.endsWith(".png", ignoreCase = true)
                        val score = (if (lang.equals("en", ignoreCase = true)) 100.0 else 0.0) +
                            (if (isPng) 20.0 else 0.0) + vote
                        if (score > bestScore) {
                            bestScore = score
                            selectedLogoPath = fp
                        }
                    }
                    if (selectedLogoPath == null) selectedLogoPath = fallbackPath
                }
                val logoUrl = selectedLogoPath?.let { "https://image.tmdb.org/t/p/w500$it" }

                val backdropPath = detailJson.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" }
                val backdropUrl = backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" }

                // 2. Age rating
                var ageRating: String? = null
                if (isTvShow) {
                    val ratings = detailJson.optJSONObject("content_ratings")?.optJSONArray("results")
                    if (ratings != null) {
                        for (i in 0 until ratings.length()) {
                            val r = ratings.getJSONObject(i)
                            val iso = r.optString("iso_3166_1")
                            val valStr = r.optString("rating")
                            if (valStr.isNotBlank() && (iso == "US" || iso == "IN" || ageRating == null)) {
                                ageRating = valStr
                                if (iso == "US") break
                            }
                        }
                    }
                } else {
                    val releases = detailJson.optJSONObject("release_dates")?.optJSONArray("results")
                    if (releases != null) {
                        for (i in 0 until releases.length()) {
                            val r = releases.getJSONObject(i)
                            val iso = r.optString("iso_3166_1")
                            if (iso == "US" || iso == "IN" || ageRating == null) {
                                val rdArr = r.optJSONArray("release_dates")
                                if (rdArr != null) {
                                    for (j in 0 until rdArr.length()) {
                                        val cert = rdArr.getJSONObject(j).optString("certification")
                                        if (cert.isNotBlank()) {
                                            ageRating = cert
                                            break
                                        }
                                    }
                                }
                                if (iso == "US" && !ageRating.isNullOrBlank()) break
                            }
                        }
                    }
                }

                // 3. Director / Creator
                val credits = detailJson.optJSONObject("credits")
                var director: String? = null
                val createdBy = detailJson.optJSONArray("created_by")
                if (createdBy != null && createdBy.length() > 0) {
                    director = (0 until createdBy.length())
                        .mapNotNull { createdBy.getJSONObject(it).optString("name").takeIf { n -> n.isNotBlank() } }
                        .joinToString(", ")
                }
                if (director.isNullOrBlank()) {
                    val crew = credits?.optJSONArray("crew")
                    if (crew != null) {
                        for (i in 0 until crew.length()) {
                            val c = crew.getJSONObject(i)
                            if (c.optString("job").equals("Director", ignoreCase = true)) {
                                director = c.optString("name")
                                break
                            }
                        }
                    }
                }

                // 4. Cast fallback
                val castArr = credits?.optJSONArray("cast")
                val castList = mutableListOf<CastMember>()
                if (castArr != null) {
                    for (i in 0 until minOf(12, castArr.length())) {
                        val c = castArr.getJSONObject(i)
                        val name = c.optString("name")
                        if (name.isBlank()) continue
                        val role = c.optString("character")
                        val profile = c.optString("profile_path").takeIf { it.isNotBlank() && it != "null" }
                        castList.add(
                            CastMember(
                                name = name,
                                role = role,
                                avatar = profile?.let { "https://image.tmdb.org/t/p/w185$it" } ?: ""
                            )
                        )
                    }
                }

                // 5. Runtime, Release Date, Language, Rating, Trailer, Genres
                val runtimeMin = if (isTvShow) {
                    detailJson.optJSONArray("episode_run_time")?.optInt(0, 0) ?: 0
                } else {
                    detailJson.optInt("runtime", 0)
                }
                val runtimeStr = if (runtimeMin > 0) {
                    val h = runtimeMin / 60
                    val m = runtimeMin % 60
                    if (h > 0) "${h}h ${m}m" else "${m}m"
                } else null

                val releaseDate = detailJson.optString(if (isTvShow) "first_air_date" else "release_date")
                    .takeIf { it.isNotBlank() && it != "null" }
                val origLang = detailJson.optString("original_language")
                    .takeIf { it.isNotBlank() && it != "null" }?.uppercase()
                val voteAvg = detailJson.optDouble("vote_average", 0.0)
                val imdbRating = if (voteAvg > 0.0) String.format("%.1f", voteAvg) else null

                val genresArr = detailJson.optJSONArray("genres")
                val genres = mutableListOf<String>()
                if (genresArr != null) {
                    for (i in 0 until genresArr.length()) {
                        genresArr.getJSONObject(i).optString("name").takeIf { it.isNotBlank() }?.let { genres.add(it) }
                    }
                }

                val videosArr = detailJson.optJSONObject("videos")?.optJSONArray("results")
                var trailerKey: String? = null
                if (videosArr != null) {
                    for (i in 0 until videosArr.length()) {
                        val v = videosArr.getJSONObject(i)
                        if (v.optString("site").equals("YouTube", ignoreCase = true)) {
                            val type = v.optString("type")
                            val key = v.optString("key")
                            if (key.isNotBlank()) {
                                if (type.equals("Trailer", ignoreCase = true)) {
                                    trailerKey = key
                                    break
                                } else if (trailerKey == null) {
                                    trailerKey = key
                                }
                            }
                        }
                    }
                }

                val assets = TmdbTitleAssets(
                    tmdbId = tmdbId,
                    logoUrl = logoUrl,
                    backdropUrl = backdropUrl,
                    ageRating = ageRating,
                    director = director?.takeIf { it.isNotBlank() },
                    runtime = runtimeStr,
                    releaseDate = releaseDate,
                    language = origLang,
                    imdbRating = imdbRating,
                    trailerKey = trailerKey,
                    genres = genres,
                    cast = castList
                )
                titleAssetsCache[cacheKey] = assets
                return@withContext assets
            } catch (_: Exception) {}
        }

        val empty = TmdbTitleAssets()
        titleAssetsCache[cacheKey] = empty
        empty
    }

    suspend fun fetchSeasonEpisodeOverviews(
        tmdbId: Int,
        seasonNumber: Int
    ): Map<Int, Pair<String, String>> = withContext(Dispatchers.IO) {
        val key = "$tmdbId|$seasonNumber"
        seasonOverviewCache[key]?.let { return@withContext it }

        val apiKey = tmdbApiKey
        if (apiKey.isEmpty()) return@withContext emptyMap()

        try {
            val url = "https://api.themoviedb.org/3/tv/$tmdbId/season/$seasonNumber?api_key=$apiKey"
            val body = executeGet(url) ?: return@withContext emptyMap()
            val eps = JSONObject(body).optJSONArray("episodes") ?: return@withContext emptyMap()
            val map = mutableMapOf<Int, Pair<String, String>>()
            for (i in 0 until eps.length()) {
                val ep = eps.getJSONObject(i)
                val num = ep.optInt("episode_number", 0)
                val overview = ep.optString("overview").trim()
                val still = ep.optString("still_path").takeIf { it.isNotBlank() && it != "null" }
                    ?.let { "https://image.tmdb.org/t/p/w500$it" } ?: ""
                if (num > 0) {
                    map[num] = overview to still
                }
            }
            seasonOverviewCache[key] = map
            return@withContext map
        } catch (_: Exception) {}
        emptyMap()
    }

    private val genreIdByName = mapOf(
        "action" to 28, "adventure" to 12, "animation" to 16, "comedy" to 35,
        "crime" to 80, "documentary" to 99, "drama" to 18, "family" to 10751,
        "fantasy" to 14, "history" to 36, "horror" to 27, "music" to 10402,
        "mystery" to 9648, "romance" to 10749, "sci-fi" to 878, "thriller" to 53,
        "war" to 10752, "western" to 37
    )

    suspend fun searchMulti(query: String, page: Int = 1): List<MovieSubject> = withContext(Dispatchers.IO) {
        val key = tmdbApiKey
        val clean = query.trim()
        if (key.isEmpty() || clean.isEmpty()) return@withContext emptyList()
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val url = "https://api.themoviedb.org/3/search/multi?api_key=$key&query=$encoded&language=en-US&include_adult=false&page=$page"
        val json = executeGet(url) ?: return@withContext emptyList()
        val list = mutableListOf<MovieSubject>()
        try {
            val results = JSONObject(json).optJSONArray("results") ?: return@withContext emptyList()
            for (i in 0 until results.length()) {
                val item = results.getJSONObject(i)
                if (item.optBoolean("adult", false)) continue
                val mediaType = item.optString("media_type")
                if (mediaType != "movie" && mediaType != "tv") continue
                val isTv = mediaType == "tv"
                val id = item.optLong("id")
                val name = (if (isTv) item.optString("name") else item.optString("title"))
                    .ifBlank { if (isTv) item.optString("original_name") else item.optString("original_title") }
                val overview = item.optString("overview")
                if (com.appmovie.util.ContentSafetyFilter.isExplicitAdult(
                        adultFlag = item.optBoolean("adult", false),
                        title = name,
                        overview = overview
                    )
                ) continue
                val posterPath = item.optString("poster_path")
                val backdropPath = item.optString("backdrop_path")
                val posterUrl = if (posterPath.isNotBlank() && posterPath != "null") {
                    "https://image.tmdb.org/t/p/w500$posterPath"
                } else if (backdropPath.isNotBlank() && backdropPath != "null") {
                    "https://image.tmdb.org/t/p/w500$backdropPath"
                } else ""
                if (name.isBlank() || posterUrl.isBlank()) continue
                val dateStr = if (isTv) item.optString("first_air_date") else item.optString("release_date")
                val voteAvg = item.optDouble("vote_average", 0.0)
                list.add(
                    MovieSubject(
                        id = "tmdb_$id",
                        name = name,
                        poster = posterUrl,
                        description = overview,
                        rating = if (voteAvg > 0.0) String.format(java.util.Locale.US, "%.1f", voteAvg) else null,
                        year = if (dateStr.length >= 4) dateStr.substring(0, 4) else null,
                        isTvShow = isTv,
                        backdrop = backdropPath.takeIf { it.isNotBlank() && it != "null" }?.let { "https://image.tmdb.org/t/p/w1280$it" }
                    )
                )
            }
        } catch (_: Exception) {}
        list
    }

    suspend fun discoverFiltered(
        type: String,
        genre: String,
        year: String,
        page: Int = 1
    ): List<MovieSubject> = withContext(Dispatchers.IO) {
        val isTv = type.equals("TV Shows", ignoreCase = true)
        val isAnime = type.equals("Anime", ignoreCase = true)
        val endpoint = if (isTv) "discover/tv" else "discover/movie"
        val sb = StringBuilder("language=en-US&sort_by=popularity.desc&page=$page")
        val gId = genreIdByName[genre.lowercase()]
        if (isAnime) {
            sb.append("&with_genres=16&with_original_language=ja")
        } else if (gId != null) {
            sb.append("&with_genres=$gId")
        }
        val yr = year.toIntOrNull()
        if (yr != null) {
            sb.append(if (isTv) "&first_air_date_year=$yr" else "&primary_release_year=$yr")
        }
        queryTmdb(endpoint, sb.toString())
    }

    suspend fun fetchTvShowsHub(): TvShowsHubData = withContext(Dispatchers.IO) {
        val filter = com.appmovie.util.ContentSafetyFilter
        val today = java.time.LocalDate.now()
        coroutineScope {
            val trendingDef = async { filterReleased(filter.filterSubjects(queryTmdb("trending/tv/week", "language=en-US&page=1")), today) }
            val popularDef = async { filterReleased(filter.filterSubjects(queryTmdb("tv/popular", "language=en-US&page=1")), today) }
            val topRatedDef = async { filterReleased(filter.filterSubjects(queryTmdb("tv/top_rated", "language=en-US&page=1")), today) }
            val airingTodayDef = async { filterReleased(filter.filterSubjects(queryTmdb("tv/airing_today", "language=en-US&page=1")), today) }
            val onTheAirDef = async { filterReleased(filter.filterSubjects(queryTmdb("tv/on_the_air", "language=en-US&page=1")), today) }
            val recentDef = async {
                filterReleased(
                    filter.filterSubjects(
                        queryTmdb(
                            "discover/tv",
                            "language=en-US&sort_by=popularity.desc&first_air_date.lte=$today&vote_count.gte=20&page=1"
                        )
                    ),
                    today
                )
            }
            val trendingList = trendingDef.await()
            val popularList = popularDef.await()
            TvShowsHubData(
                featured = trendingList.ifEmpty { popularList }.take(6),
                trending = trendingList,
                popular = popularList,
                topRated = topRatedDef.await(),
                airingToday = airingTodayDef.await(),
                onTheAir = onTheAirDef.await(),
                recentlyAdded = recentDef.await()
            )
        }
    }

    suspend fun fetchTvShowsPage(
        category: String,
        genre: String = "All",
        query: String = "",
        page: Int = 1
    ): List<MovieSubject> = withContext(Dispatchers.IO) {
        val filter = com.appmovie.util.ContentSafetyFilter
        val cleanQuery = query.trim()
        val raw = if (cleanQuery.isNotEmpty()) {
            val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
            queryTmdb("search/tv", "language=en-US&query=$encoded&page=$page")
        } else {
            val gId = tvGenreIdByName[genre.lowercase()]
            if (gId != null) {
                queryTmdb("discover/tv", "language=en-US&sort_by=popularity.desc&with_genres=$gId&page=$page")
            } else {
                when (category) {
                    "Trending" -> queryTmdb("trending/tv/week", "language=en-US&page=$page")
                    "Popular" -> queryTmdb("tv/popular", "language=en-US&page=$page")
                    "Top Rated" -> queryTmdb("tv/top_rated", "language=en-US&page=$page")
                    "Airing Today" -> queryTmdb("tv/airing_today", "language=en-US&page=$page")
                    "On The Air" -> queryTmdb("tv/on_the_air", "language=en-US&page=$page")
                    "Recently Added" -> queryTmdb("discover/tv", "language=en-US&sort_by=first_air_date.desc&vote_count.gte=15&page=$page")
                    else -> queryTmdb("tv/popular", "language=en-US&page=$page")
                }
            }
        }
        filter.filterSubjects(raw)
    }

    private val tvGenreIdByName = mapOf(
        "action" to 10759,
        "animation" to 16,
        "comedy" to 35,
        "crime" to 80,
        "documentary" to 99,
        "drama" to 18,
        "family" to 10751,
        "mystery" to 9648,
        "sci-fi" to 10765,
        "reality" to 10764
    )

    suspend fun fetchFullTmdbDetail(
        tmdbId: Int,
        isTvShow: Boolean
    ): Pair<MovieSubject?, List<MovieSubject>> = withContext(Dispatchers.IO) {
        val key = tmdbApiKey
        if (key.isEmpty() || tmdbId <= 0) return@withContext (null to emptyList())
        val mediaType = if (isTvShow) "tv" else "movie"
        val url = "https://api.themoviedb.org/3/$mediaType/$tmdbId?api_key=$key&append_to_response=images,videos,credits,content_ratings,release_dates,recommendations&include_image_language=en,null"
        val body = executeGet(url) ?: return@withContext (null to emptyList())
        try {
            val json = JSONObject(body)
            if (json.optBoolean("adult", false)) return@withContext (null to emptyList())
            val name = json.optString(if (isTvShow) "name" else "title")
                .ifBlank { json.optString(if (isTvShow) "original_name" else "original_title") }
            val posterPath = json.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }
            val backdropPath = json.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" }
            val posterUrl = posterPath?.let { "https://image.tmdb.org/t/p/w500$it" }
                ?: backdropPath?.let { "https://image.tmdb.org/t/p/w500$it" }
                ?: ""
            val backdropUrl = backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" }
            val voteAvg = json.optDouble("vote_average", 0.0)
            val dateStr = json.optString(if (isTvShow) "first_air_date" else "release_date")
            val totalSeasons = if (isTvShow) json.optInt("number_of_seasons", 1).coerceAtLeast(1) else 1

            val genres = mutableListOf<String>()
            val gArr = json.optJSONArray("genres")
            if (gArr != null) {
                for (i in 0 until gArr.length()) {
                    gArr.getJSONObject(i).optString("name").takeIf { it.isNotBlank() }?.let { genres.add(it) }
                }
            }

            val castList = mutableListOf<CastMember>()
            val cArr = json.optJSONObject("credits")?.optJSONArray("cast")
            if (cArr != null) {
                for (i in 0 until minOf(12, cArr.length())) {
                    val c = cArr.getJSONObject(i)
                    val cName = c.optString("name")
                    if (cName.isBlank()) continue
                    val pPath = c.optString("profile_path").takeIf { it.isNotBlank() && it != "null" }
                    castList.add(
                        CastMember(
                            name = cName,
                            role = c.optString("character"),
                            avatar = pPath?.let { "https://image.tmdb.org/t/p/w185$it" } ?: ""
                        )
                    )
                }
            }

            val runtimeMin = if (isTvShow) {
                json.optJSONArray("episode_run_time")?.optInt(0, 0) ?: 0
            } else {
                json.optInt("runtime", 0)
            }
            val durationStr = if (runtimeMin > 0) "${runtimeMin}m" else null

            val recs = mutableListOf<MovieSubject>()
            val recArr = json.optJSONObject("recommendations")?.optJSONArray("results")
            if (recArr != null) {
                for (i in 0 until minOf(15, recArr.length())) {
                    val r = recArr.getJSONObject(i)
                    if (r.optBoolean("adult", false)) continue
                    val rId = r.optLong("id")
                    val rName = r.optString(if (isTvShow) "name" else "title")
                        .ifBlank { r.optString(if (isTvShow) "original_name" else "original_title") }
                    val rOverview = r.optString("overview")
                    if (com.appmovie.util.ContentSafetyFilter.isExplicitAdult(
                            adultFlag = r.optBoolean("adult", false),
                            title = rName,
                            overview = rOverview
                        )
                    ) continue
                    val rPoster = r.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }
                        ?.let { "https://image.tmdb.org/t/p/w500$it" } ?: ""
                    if (rName.isNotBlank() && rPoster.isNotBlank()) {
                        val rVote = r.optDouble("vote_average", 0.0)
                        val rDate = r.optString(if (isTvShow) "first_air_date" else "release_date")
                        recs.add(
                            MovieSubject(
                                id = "tmdb_$rId",
                                name = rName,
                                poster = rPoster,
                                description = r.optString("overview"),
                                rating = if (rVote > 0.0) String.format(java.util.Locale.US, "%.1f", rVote) else null,
                                year = if (rDate.length >= 4) rDate.substring(0, 4) else null,
                                isTvShow = isTvShow
                            )
                        )
                    }
                }
            }

            val subject = MovieSubject(
                id = "tmdb_$tmdbId",
                name = name,
                poster = posterUrl,
                description = json.optString("overview"),
                rating = if (voteAvg > 0.0) String.format(java.util.Locale.US, "%.1f", voteAvg) else null,
                year = if (dateStr.length >= 4) dateStr.substring(0, 4) else null,
                genres = genres,
                isTvShow = isTvShow,
                totalSeasons = totalSeasons,
                duration = durationStr,
                cast = castList,
                backdrop = backdropUrl
            )
            subject to recs
        } catch (_: Exception) {
            null to emptyList()
        }
    }

    suspend fun fetchSeasonEpisodes(
        tmdbId: Int,
        seasonNumber: Int
    ): List<com.appmovie.data.model.Episode> = withContext(Dispatchers.IO) {
        val key = tmdbApiKey
        if (key.isEmpty() || tmdbId <= 0) return@withContext emptyList()
        val url = "https://api.themoviedb.org/3/tv/$tmdbId/season/$seasonNumber?api_key=$key"
        val body = executeGet(url) ?: return@withContext emptyList()
        val list = mutableListOf<com.appmovie.data.model.Episode>()
        try {
            val eps = JSONObject(body).optJSONArray("episodes") ?: return@withContext emptyList()
            for (i in 0 until eps.length()) {
                val ep = eps.getJSONObject(i)
                val num = ep.optInt("episode_number", i + 1)
                val epTitle = ep.optString("name").ifBlank { "Episode $num" }
                val runtime = ep.optInt("runtime", 0)
                val still = ep.optString("still_path").takeIf { it.isNotBlank() && it != "null" }
                    ?.let { "https://image.tmdb.org/t/p/w500$it" } ?: ""
                list.add(
                    com.appmovie.data.model.Episode(
                        episodeId = "tmdb_ep_${tmdbId}_${seasonNumber}_$num",
                        title = epTitle,
                        episodeNumber = num,
                        seasonNumber = seasonNumber,
                        duration = if (runtime > 0) "$runtime min" else "45 min",
                        stillPath = still
                    )
                )
            }
        } catch (_: Exception) {}
        list
    }

    @Volatile
    private var cachedHomeFeeds: HomeCuratedFeeds? = null

    private val homeFeedsMoshi by lazy {
        Moshi.Builder().add(MovieSubjectAdapter()).build()
    }

    private fun parseReleaseDateOrNull(rawDate: String?): java.time.LocalDate? {
        val clean = rawDate?.trim()?.takeIf { it.length >= 10 && it != "null" }?.substring(0, 10) ?: return null
        return try {
            java.time.LocalDate.parse(clean)
        } catch (_: Exception) {
            null
        }
    }

    internal fun isReleased(subject: MovieSubject, today: java.time.LocalDate = java.time.LocalDate.now()): Boolean {
        val date = parseReleaseDateOrNull(subject.releaseDate) ?: return false
        return !date.isAfter(today)
    }

    internal fun isUpcoming(subject: MovieSubject, today: java.time.LocalDate = java.time.LocalDate.now()): Boolean {
        val date = parseReleaseDateOrNull(subject.releaseDate) ?: return false
        return date.isAfter(today)
    }

    private fun filterReleased(items: List<MovieSubject>, today: java.time.LocalDate = java.time.LocalDate.now()): List<MovieSubject> {
        return com.appmovie.util.ContentSafetyFilter.filterSubjects(items).filter { isReleased(it, today) }
    }

    private fun filterUpcoming(items: List<MovieSubject>, today: java.time.LocalDate = java.time.LocalDate.now()): List<MovieSubject> {
        return com.appmovie.util.ContentSafetyFilter.filterSubjects(items).filter { isUpcoming(it, today) }
    }

    private fun sanitizeHomeFeeds(feeds: HomeCuratedFeeds): HomeCuratedFeeds {
        val today = java.time.LocalDate.now()
        return feeds.copy(
            top10Today = filterReleased(feeds.top10Today, today).take(10),
            trendingNow = filterReleased(feeds.trendingNow, today),
            recommendedForYou = filterReleased(feeds.recommendedForYou, today),
            upcomingMovies = filterUpcoming(feeds.upcomingMovies, today),
            popularFranchises = filterReleased(feeds.popularFranchises, today),
            topRatedMixed = filterReleased(feeds.topRatedMixed, today),
            popularMovies = filterReleased(feeds.popularMovies, today),
            popularTvShows = filterReleased(feeds.popularTvShows, today),
            upcomingTvShows = filterUpcoming(feeds.upcomingTvShows, today),
            recentlyAddedSeries = filterReleased(feeds.recentlyAddedSeries, today),
            recentlyAddedMovies = filterReleased(feeds.recentlyAddedMovies, today),
            trendingMovies = filterReleased(feeds.trendingMovies, today),
            topRatedMovies = filterReleased(feeds.topRatedMovies, today),
            popularAnime = filterReleased(feeds.popularAnime, today),
            hollywoodCollection = filterReleased(feeds.hollywoodCollection, today),
            indianCinema = filterReleased(feeds.indianCinema, today)
        )
    }

    fun getCachedHomeFeedsSync(context: Context): HomeCuratedFeeds? {
        cachedHomeFeeds?.let {
            val revalidated = sanitizeHomeFeeds(it)
            if (revalidated.isReady) return revalidated
        }
        return try {
            val file = File(context.cacheDir, "tmdb_home_feeds_v2.json")
            if (!file.exists()) return null
            val raw = file.readText()
            if (raw.isBlank()) return null
            val adapter = homeFeedsMoshi.adapter(HomeCuratedFeeds::class.java)
            val parsed = adapter.fromJson(raw)?.let { sanitizeHomeFeeds(it) }
            if (parsed != null && parsed.isReady) {
                cachedHomeFeeds = parsed
                parsed
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun saveHomeFeedsToDisk(context: Context, feeds: HomeCuratedFeeds) {
        try {
            val file = File(context.cacheDir, "tmdb_home_feeds_v2.json")
            val adapter = homeFeedsMoshi.adapter(HomeCuratedFeeds::class.java)
            file.writeText(adapter.toJson(feeds))
        } catch (_: Exception) {}
    }

    suspend fun fetchHomeCuratedFeeds(context: Context? = null): HomeCuratedFeeds = withContext(Dispatchers.IO) {
        val existing = cachedHomeFeeds?.let { sanitizeHomeFeeds(it) } ?: context?.let { getCachedHomeFeedsSync(it) }
        val today = java.time.LocalDate.now()
        val tomorrow = today.plusDays(1)
        val fresh = coroutineScope {
            val top10Def = async { queryTmdb("trending/all/day", "language=en-US&page=1") }
            val trendingMoviesDef = async { queryTmdb("trending/movie/week", "language=en-US&page=1") }
            val trendingTvDef = async { queryTmdb("trending/tv/week", "language=en-US&page=1") }
            val popularMoviesDef = async { queryTmdb("movie/popular", "language=en-US&page=1") }
            val popularTvDef = async { queryTmdb("tv/popular", "language=en-US&page=1") }
            val topRatedMoviesDef = async { queryTmdb("movie/top_rated", "language=en-US&page=1") }
            val topRatedTvDef = async { queryTmdb("tv/top_rated", "language=en-US&page=1") }
            val recentMoviesDef = async { queryTmdb("movie/now_playing", "language=en-US&page=1") }
            val recentSeriesDef = async { queryTmdb("tv/on_the_air", "language=en-US&page=1") }
            val upcomingMoviesDef = async {
                queryTmdb("discover/movie", "language=en-US&sort_by=popularity.desc&primary_release_date.gte=$tomorrow&page=1")
            }
            val upcomingTvDef = async {
                queryTmdb("discover/tv", "language=en-US&sort_by=popularity.desc&first_air_date.gte=$tomorrow&page=1")
            }
            val franchisesDef = async {
                queryTmdb("discover/movie", "language=en-US&sort_by=revenue.desc&primary_release_date.lte=$today&vote_count.gte=500&page=1")
            }
            val animeTvDef = async { queryTmdb("discover/tv", "with_genres=16&with_original_language=ja&sort_by=popularity.desc&first_air_date.lte=$today&page=1") }
            val animeMoviesDef = async { queryTmdb("discover/movie", "with_genres=16&with_original_language=ja&sort_by=popularity.desc&primary_release_date.lte=$today&page=1") }
            val hollywoodDef = async { queryTmdb("discover/movie", "with_origin_country=US&with_original_language=en&sort_by=popularity.desc&primary_release_date.lte=$today&page=1") }
            val indianDef = async { queryTmdb("discover/movie", "with_origin_country=IN&sort_by=popularity.desc&primary_release_date.lte=$today&page=1") }

            val trendingMovies = filterReleased(trendingMoviesDef.await(), today)
            val trendingTv = filterReleased(trendingTvDef.await(), today)
            val trendingNow = (trendingMovies.take(10) + trendingTv.take(10))
                .distinctBy { "${it.id}_${it.isTvShow}" }
                .shuffled()

            val topRatedMovies = filterReleased(topRatedMoviesDef.await(), today)
                .sortedByDescending { it.rating?.toDoubleOrNull() ?: 0.0 }
            val topRatedTv = filterReleased(topRatedTvDef.await(), today)
                .sortedByDescending { it.rating?.toDoubleOrNull() ?: 0.0 }
            val topRatedMixed = (topRatedMovies.take(10) + topRatedTv.take(10))
                .sortedByDescending { it.rating?.toDoubleOrNull() ?: 0.0 }
                .distinctBy { "${it.id}_${it.isTvShow}" }

            val popularMovies = filterReleased(popularMoviesDef.await(), today)
            val popularTv = filterReleased(popularTvDef.await(), today)
            val recommended = (popularMovies.take(8) + topRatedTv.take(6) + popularTv.take(6))
                .distinctBy { "${it.id}_${it.isTvShow}" }

            val animeTv = filterReleased(animeTvDef.await(), today)
            val animeMovies = filterReleased(animeMoviesDef.await(), today)
            val popularAnime = (animeTv.take(10) + animeMovies.take(6)).distinctBy { it.id }

            HomeCuratedFeeds(
                top10Today = filterReleased(top10Def.await(), today).take(10),
                trendingNow = trendingNow,
                recommendedForYou = recommended,
                upcomingMovies = filterUpcoming(upcomingMoviesDef.await(), today),
                popularFranchises = filterReleased(franchisesDef.await(), today),
                topRatedMixed = topRatedMixed,
                popularMovies = popularMovies,
                popularTvShows = popularTv,
                upcomingTvShows = filterUpcoming(upcomingTvDef.await(), today),
                recentlyAddedSeries = filterReleased(recentSeriesDef.await(), today),
                recentlyAddedMovies = filterReleased(recentMoviesDef.await(), today),
                trendingMovies = trendingMovies,
                topRatedMovies = topRatedMovies,
                popularAnime = popularAnime,
                hollywoodCollection = filterReleased(hollywoodDef.await(), today),
                indianCinema = filterReleased(indianDef.await(), today)
            )
        }

        if (fresh.isReady) {
            val sanitized = sanitizeHomeFeeds(fresh)
            cachedHomeFeeds = sanitized
            if (context != null) {
                saveHomeFeedsToDisk(context, sanitized)
            }
            sanitized
        } else {
            existing ?: fresh
        }
    }

    private fun executeGet(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
