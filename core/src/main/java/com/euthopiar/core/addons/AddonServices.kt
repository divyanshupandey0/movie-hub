package com.euthopiar.core.addons

import com.euthopiar.core.js.network.httpRequestRaw
import com.euthopiar.core.model.MediaDetail
import com.euthopiar.core.model.MediaItem
import com.euthopiar.core.provider.StreamingSourceManager
import com.euthopiar.core.streams.StreamItem
import com.euthopiar.core.streams.StreamParser
import com.euthopiar.core.streams.StreamSubtitle
import com.euthopiar.core.streams.deduplicated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Modular Stremio/Nuvio-compatible services for Catalog, Metadata, Streams, and Subtitles.
 * Every service isolates per-addon failures, validates URLs/payload sizes, and respects
 * priority, resource toggles, and configured timeouts.
 */
class AddonCatalogService(
    private val repository: AddonRepository,
    private val cache: AddonCacheManager = AddonCacheManager.getInstance(),
    private val httpGet: suspend (String, Long) -> Pair<Int, String> = defaultAddonHttpGet
) {
    suspend fun fetchCatalog(
        addon: ManagedAddon,
        catalogType: String,
        catalogId: String,
        extraPath: String? = null
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val settings = repository.getSettings()
        if (!settings.isGlobalResourceEnabled("catalog") || !addon.isResourceEnabled("catalog")) {
            return@withContext emptyList()
        }
        val cacheKey = "${addon.manifestUrl}::$catalogType::$catalogId::${extraPath.orEmpty()}"
        cache.getCatalog(cacheKey)?.let { return@withContext it }

        val url = buildAddonResourceUrl(addon.manifestUrl, "catalog", catalogType, catalogId, extraPath)
        if (!AddonSecurityValidator.isSafeExternalHttpUrl(url)) return@withContext emptyList()

        val items = runCatching {
            val (status, body) = httpGet(url, settings.connectionTimeoutMs)
            if (status in 200..299 && body.isNotBlank() &&
                AddonSecurityValidator.isWithinSizeLimit(body, AddonSecurityValidator.MAX_RESOURCE_JSON_BYTES)
            ) {
                repository.recordConnectionResult(addon.manifestUrl, true, null)
                HomeCatalogParser.parseCatalog(body, addon.displayTitle)
            } else {
                repository.recordConnectionResult(addon.manifestUrl, false, "Catalog HTTP $status")
                emptyList()
            }
        }.getOrElse { err ->
            repository.recordConnectionResult(addon.manifestUrl, false, err.message)
            emptyList()
        }
        if (items.isNotEmpty()) cache.putCatalog(cacheKey, items)
        items
    }
}

class AddonMetadataService(
    private val repository: AddonRepository,
    private val cache: AddonCacheManager = AddonCacheManager.getInstance(),
    private val httpGet: suspend (String, Long) -> Pair<Int, String> = defaultAddonHttpGet
) {
    suspend fun fetchMeta(type: String, id: String): MediaDetail? = withContext(Dispatchers.IO) {
        val settings = repository.getSettings()
        if (!settings.isGlobalResourceEnabled("meta")) return@withContext null

        val cacheKey = "meta::$type::$id"
        cache.getMeta(cacheKey)?.let { return@withContext it }

        val candidates = repository.getEnabledAddonsForResource("meta", type, id)
        for (addon in candidates) {
            val url = buildAddonResourceUrl(addon.manifestUrl, "meta", type, id)
            if (!AddonSecurityValidator.isSafeExternalHttpUrl(url)) continue
            val detail = runCatching {
                val (status, body) = httpGet(url, settings.connectionTimeoutMs)
                if (status in 200..299 && body.isNotBlank() &&
                    AddonSecurityValidator.isWithinSizeLimit(body, AddonSecurityValidator.MAX_RESOURCE_JSON_BYTES)
                ) {
                    AddonMetaParser.parse(body, id = id, type = type, addonName = addon.displayTitle)?.also {
                        repository.recordConnectionResult(addon.manifestUrl, true, null)
                    }
                } else {
                    repository.recordConnectionResult(addon.manifestUrl, false, "Meta HTTP $status")
                    null
                }
            }.getOrElse { err ->
                repository.recordConnectionResult(addon.manifestUrl, false, err.message)
                null
            }
            if (detail != null) {
                cache.putMeta(cacheKey, detail)
                return@withContext detail
            }
        }
        null
    }
}

class AddonStreamService(
    private val repository: AddonRepository,
    private val httpGet: suspend (String, Long) -> Pair<Int, String> = defaultAddonHttpGet
) {
    suspend fun fetchStreams(
        type: String,
        id: String,
        originalLanguage: String? = null
    ): List<StreamItem> = withContext(Dispatchers.IO) {
        val settings = repository.getSettings()
        if (!settings.isGlobalResourceEnabled("stream")) return@withContext emptyList()

        val addons = repository.getEnabledAddonsForType(type, id)
        if (addons.isEmpty()) return@withContext emptyList()

        val semaphore = Semaphore(settings.maxConcurrentAddons.coerceIn(2, 10))
        val results = coroutineScope {
            addons.map { addon ->
                async {
                    semaphore.withPermit {
                        val addonId = addon.streamAddonInstanceId(addon.manifest?.id ?: addon.displayTitle)
                        val url = buildAddonResourceUrl(addon.manifestUrl, "stream", type, id)
                        if (!AddonSecurityValidator.isSafeExternalHttpUrl(url)) return@withPermit emptyList()

                        runCatching {
                            val (status, body) = httpGet(url, settings.connectionTimeoutMs)
                            if (status in 200..299 && body.isNotBlank() &&
                                AddonSecurityValidator.isWithinSizeLimit(body, AddonSecurityValidator.MAX_RESOURCE_JSON_BYTES)
                            ) {
                                repository.recordConnectionResult(addon.manifestUrl, true, null)
                                StreamParser.parse(
                                    payload = body,
                                    addonName = addon.displayTitle,
                                    addonId = addonId,
                                    addonLogo = addon.manifest?.logoUrl,
                                    originalLanguage = originalLanguage
                                ).filter { item ->
                                    val directUrl = item.playableDirectUrl
                                    directUrl == null || (
                                        AddonSecurityValidator.isSafeExternalHttpUrl(directUrl) &&
                                            !StreamingSourceManager.isSignedUrlExpired(directUrl)
                                    )
                                }
                            } else {
                                repository.recordConnectionResult(addon.manifestUrl, false, "Stream HTTP $status")
                                emptyList()
                            }
                        }.getOrElse { err ->
                            repository.recordConnectionResult(addon.manifestUrl, false, err.message)
                            emptyList()
                        }
                    }
                }
            }.awaitAll().flatten()
        }

        results.deduplicated()
    }
}

class AddonSubtitleService(
    private val repository: AddonRepository,
    private val cache: AddonCacheManager = AddonCacheManager.getInstance(),
    private val httpGet: suspend (String, Long) -> Pair<Int, String> = defaultAddonHttpGet
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchSubtitles(
        type: String,
        contentId: String,
        season: Int? = null,
        episode: Int? = null
    ): List<StreamSubtitle> = withContext(Dispatchers.IO) {
        val settings = repository.getSettings()
        if (!settings.isGlobalResourceEnabled("subtitles")) return@withContext emptyList()

        val normType = when (type.lowercase()) {
            "tv", "tv_series", "series" -> "series"
            "anime" -> if (season != null && episode != null) "series" else "movie"
            else -> "movie"
        }
        val queryId = if (normType == "series" && season != null && episode != null && !contentId.contains(":")) {
            "$contentId:$season:$episode"
        } else {
            contentId
        }
        if (queryId.isBlank()) return@withContext emptyList()

        val cacheKey = "sub::$normType::$queryId"
        cache.getSubtitles(cacheKey)?.let { cached ->
            return@withContext sortSubtitles(cached, settings.preferHindiSubtitles)
        }

        val addons = repository.getEnabledAddonsForResource("subtitles", normType, queryId)
        if (addons.isEmpty()) return@withContext emptyList()

        val semaphore = Semaphore(settings.maxConcurrentAddons.coerceIn(2, 10))
        val collected = coroutineScope {
            addons.map { addon ->
                async {
                    semaphore.withPermit {
                        val url = buildAddonResourceUrl(addon.manifestUrl, "subtitles", normType, queryId)
                        if (!AddonSecurityValidator.isSafeExternalHttpUrl(url)) return@withPermit emptyList()

                        runCatching {
                            val (status, body) = httpGet(url, settings.connectionTimeoutMs)
                            if (status in 200..299 && body.isNotBlank() &&
                                AddonSecurityValidator.isWithinSizeLimit(body, AddonSecurityValidator.MAX_SUBTITLE_BYTES)
                            ) {
                                repository.recordConnectionResult(addon.manifestUrl, true, null)
                                parseSubtitlesPayload(body, addon.displayTitle)
                            } else {
                                repository.recordConnectionResult(addon.manifestUrl, false, "Subtitles HTTP $status")
                                emptyList()
                            }
                        }.getOrElse { err ->
                            repository.recordConnectionResult(addon.manifestUrl, false, err.message)
                            emptyList()
                        }
                    }
                }
            }.awaitAll().flatten()
        }.distinctBy { it.url }

        if (collected.isNotEmpty()) {
            cache.putSubtitles(cacheKey, collected)
        }
        sortSubtitles(collected, settings.preferHindiSubtitles)
    }

    fun parseSubtitlesPayload(payload: String, addonName: String): List<StreamSubtitle> {
        val root = runCatching { json.parseToJsonElement(payload) as? JsonObject }.getOrNull() ?: return emptyList()
        val arr = root["subtitles"] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val url = (obj["url"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf {
                AddonSecurityValidator.isSafeExternalHttpUrl(it)
            } ?: return@mapNotNull null
            val lang = (obj["lang"] as? JsonPrimitive)?.contentOrNull?.trim()
                ?: (obj["language"] as? JsonPrimitive)?.contentOrNull?.trim()
                ?: "und"
            val name = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim()
                ?: "$lang ($addonName)"
            StreamSubtitle(
                url = url,
                language = lang,
                name = name
            )
        }
    }

    companion object {
        fun sortSubtitles(
            subtitles: List<StreamSubtitle>,
            preferHindiFirst: Boolean = true
        ): List<StreamSubtitle> {
            return subtitles.sortedByDescending { sub ->
                val lang = "${sub.language} ${sub.name.orEmpty()}".lowercase()
                when {
                    preferHindiFirst && (lang == "hi" || lang == "hin" || lang.contains("hindi")) -> 30
                    lang == "en" || lang == "eng" || lang.contains("english") -> 20
                    else -> 10
                }
            }
        }
    }
}

private val defaultAddonHttpGet: suspend (String, Long) -> Pair<Int, String> = { url, timeoutMs ->
    val res = withTimeoutOrNull(timeoutMs.coerceIn(3_000L, 25_000L)) {
        httpRequestRaw("GET", url, emptyMap(), "", followRedirects = true)
    } ?: error("Request timed out (${timeoutMs / 1000}s)")
    res.status to res.body
}
