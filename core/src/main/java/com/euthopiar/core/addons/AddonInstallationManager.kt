package com.euthopiar.core.addons

import com.euthopiar.core.js.network.httpRequestRaw
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Handles URL validation, manifest preview fetching, duplicate detection, and explicit
 * user-confirmed installation of third-party Stremio/Nuvio addons.
 * Never installs addons silently.
 */
class AddonInstallationManager(
    private val repository: AddonRepository,
    private val manifestFetcher: suspend (String, Long) -> Pair<Int, String> = { url, timeoutMs ->
        val res = withTimeoutOrNull(timeoutMs) {
            httpRequestRaw("GET", url, emptyMap(), "", followRedirects = true)
        } ?: error("Manifest request timed out after ${timeoutMs / 1000}s")
        res.status to res.body
    }
) {
    suspend fun previewInstall(rawUrl: String): Result<AddonInstallPreview> = withContext(Dispatchers.IO) {
        val validation = AddonSecurityValidator.validateManifestUrl(rawUrl, resolveDns = true)
        if (validation is AddonSecurityValidator.ValidationResult.Invalid) {
            return@withContext Result.failure(IllegalArgumentException(validation.reason))
        }
        val normalizedUrl = (validation as AddonSecurityValidator.ValidationResult.Valid).normalizedUrl

        runCatching {
            val timeoutMs = repository.getSettings().connectionTimeoutMs.coerceIn(3_000L, 25_000L)
            val (status, body) = manifestFetcher(normalizedUrl, timeoutMs)
            if (status !in 200..299 || body.isBlank()) {
                error("Failed to fetch addon manifest (HTTP $status)")
            }
            if (!AddonSecurityValidator.isWithinSizeLimit(body, AddonSecurityValidator.MAX_MANIFEST_BYTES)) {
                error("Addon manifest exceeds maximum size limit (${AddonSecurityValidator.MAX_MANIFEST_BYTES / 1024} KB)")
            }

            val manifest = AddonManifestParser.parse(normalizedUrl, body)
            val isVerified = isVerifiedManifestUrl(normalizedUrl)
            val alreadyInstalled = repository.isDuplicateAddon(normalizedUrl, manifest.id)
            val warnings = buildList {
                if (!isVerified) {
                    add("Unverified third-party addon — external requests will be sent to ${manifest.name}.")
                }
                if (manifest.behaviorHints.configurationRequired) {
                    add("This addon reports configurationRequired=true and may need a configured manifest URL.")
                }
                if (alreadyInstalled) {
                    add("An addon with this ID or URL is already installed.")
                }
            }
            AddonInstallPreview(
                normalizedUrl = normalizedUrl,
                manifest = manifest,
                isVerified = isVerified,
                alreadyInstalled = alreadyInstalled,
                warnings = warnings
            )
        }
    }

    suspend fun confirmInstall(
        preview: AddonInstallPreview,
        customName: String? = null
    ): Result<ManagedAddon> = withContext(Dispatchers.IO) {
        runCatching {
            if (preview.alreadyInstalled) {
                error("Addon '${preview.manifest.name}' is already installed.")
            }
            repository.installConfirmedManifest(
                manifestUrl = preview.normalizedUrl,
                manifest = preview.manifest,
                customName = customName ?: preview.manifest.name,
                isVerified = preview.isVerified
            )
        }
    }

    companion object {
        val VERIFIED_ADDON_STORE: List<VerifiedAddonStoreItem> = listOf(
            VerifiedAddonStoreItem(
                id = AddonRepository.DEFAULT_TORRENTIO_MANIFEST.id,
                name = "Torrentio",
                description = AddonRepository.DEFAULT_TORRENTIO_MANIFEST.description,
                version = "0.0.15",
                manifestUrl = AddonRepository.DEFAULT_TORRENTIO_MANIFEST_URL,
                supportedFeatures = listOf("Movies", "Series", "Anime", "Streams"),
                developer = "TheBeastLT",
                category = AddonStoreCategory.MOVIE_STREAMING,
                supportedResources = listOf("stream"),
                supportedTypes = listOf("movie", "series", "anime"),
                verificationStage = AddonVerificationStage.MOVIE_HUB_COMPATIBLE,
                sourceRepoUrl = "https://github.com/TheBeastLT/torrentio-scraper",
                isFeatured = true
            ),
            VerifiedAddonStoreItem(
                id = AddonRepository.DEFAULT_PLAVIOHD_MANIFEST.id,
                name = "PlavioHD",
                description = AddonRepository.DEFAULT_PLAVIOHD_MANIFEST.description,
                version = "1.9.37",
                manifestUrl = AddonRepository.DEFAULT_PLAVIOHD_MANIFEST_URL,
                supportedFeatures = listOf("Movies", "Series", "Hindi/Multi", "Streams", "Subtitles"),
                developer = "PlavioHD",
                category = AddonStoreCategory.MOVIE_STREAMING,
                supportedResources = listOf("stream", "subtitles"),
                supportedTypes = listOf("movie", "series"),
                verificationStage = AddonVerificationStage.MOVIE_HUB_COMPATIBLE,
                isFeatured = true
            ),
            VerifiedAddonStoreItem(
                id = AddonRepository.DEFAULT_MEDIAFUSION_MANIFEST.id,
                name = "MediaFusion | ElfHosted",
                description = AddonRepository.DEFAULT_MEDIAFUSION_MANIFEST.description,
                version = "6.2.0",
                manifestUrl = AddonRepository.DEFAULT_MEDIAFUSION_MANIFEST_URL,
                supportedFeatures = listOf("Movies", "Series", "Debrid", "Streams"),
                developer = "mhdzumair / ElfHosted",
                category = AddonStoreCategory.MOVIE_STREAMING,
                supportedResources = listOf("catalog", "meta", "stream"),
                supportedTypes = listOf("movie", "series"),
                verificationStage = AddonVerificationStage.MOVIE_HUB_COMPATIBLE,
                sourceRepoUrl = "https://github.com/mhdzumair/MediaFusion",
                isFeatured = true
            ),
            VerifiedAddonStoreItem(
                id = "comet.elfhosted.com",
                name = "Comet | ElfHosted",
                description = "Fast Stremio torrent/debrid stream addon with multi-source aggregation.",
                version = "2.0.0",
                manifestUrl = "https://comet.elfhosted.com/manifest.json",
                supportedFeatures = listOf("Movies", "Series", "Debrid", "Streams"),
                developer = "g0ldyy / ElfHosted",
                category = AddonStoreCategory.MOVIE_STREAMING,
                supportedResources = listOf("stream"),
                supportedTypes = listOf("movie", "series"),
                verificationStage = AddonVerificationStage.MANIFEST_REACHABLE,
                sourceRepoUrl = "https://github.com/g0ldyy/comet",
                isRecentlyAdded = true
            ),
            VerifiedAddonStoreItem(
                id = "jackettio.elfhosted.com",
                name = "Jackettio",
                description = "Stremio addon resolving movie and series streams via Jackett/Debrid.",
                version = "1.7.0",
                manifestUrl = "https://jackettio.elfhosted.com/manifest.json",
                supportedFeatures = listOf("Movies", "Series", "Streams"),
                developer = "arthurdest / ElfHosted",
                category = AddonStoreCategory.TV_SERIES_STREAMING,
                supportedResources = listOf("stream"),
                supportedTypes = listOf("movie", "series"),
                verificationStage = AddonVerificationStage.MANIFEST_REACHABLE,
                isRecentlyAdded = true
            ),
            VerifiedAddonStoreItem(
                id = "com.keopps.peerflix",
                name = "Peerflix",
                description = "Multi-language P2P & debrid streaming addon for movies and TV series.",
                version = "2.7.4",
                manifestUrl = "https://peerflix.mov/manifest.json",
                supportedFeatures = listOf("Movies", "Series", "Multi-Audio", "Streams"),
                developer = "Keopps",
                category = AddonStoreCategory.TV_SERIES_STREAMING,
                supportedResources = listOf("stream"),
                supportedTypes = listOf("movie", "series"),
                verificationStage = AddonVerificationStage.MANIFEST_REACHABLE,
                isRecentlyAdded = true
            ),
            VerifiedAddonStoreItem(
                id = "com.linvo.cinemeta",
                name = "Cinemeta",
                description = "Official Stremio catalog and metadata addon for movies and series.",
                version = "3.0.14",
                manifestUrl = "https://v3-cinemeta.strem.io/manifest.json",
                supportedFeatures = listOf("Catalogs", "Metadata", "Movies", "Series"),
                developer = "Stremio",
                category = AddonStoreCategory.MOVIE_METADATA,
                supportedResources = listOf("catalog", "meta"),
                supportedTypes = listOf("movie", "series"),
                verificationStage = AddonVerificationStage.MOVIE_HUB_COMPATIBLE,
                sourceRepoUrl = "https://github.com/Stremio/cinemeta"
            ),
            VerifiedAddonStoreItem(
                id = "tmdb-addon",
                name = "The Movie Database Addon",
                description = "TMDB-powered catalogs, trending lists, and rich movie/series metadata.",
                version = "3.1.7",
                manifestUrl = "https://94c8cb9f702d-tmdb-addon.baby-beamup.club/manifest.json",
                supportedFeatures = listOf("Catalogs", "Metadata", "TMDB"),
                developer = "mrcanelas",
                category = AddonStoreCategory.MOVIE_METADATA,
                supportedResources = listOf("catalog", "meta"),
                supportedTypes = listOf("movie", "series"),
                verificationStage = AddonVerificationStage.MANIFEST_REACHABLE,
                sourceRepoUrl = "https://github.com/mrcanelas/tmdb-addon",
                isRecentlyAdded = true
            ),
            VerifiedAddonStoreItem(
                id = "community.trakt-tv",
                name = "Trakt Tv",
                description = "Trending, popular, and curated Trakt.tv movie and series discovery lists.",
                version = "0.2.7",
                manifestUrl = "https://2ecbbd610840-trakt.baby-beamup.club/manifest.json",
                supportedFeatures = listOf("Catalogs", "Discovery", "Trakt"),
                developer = "dexter21767",
                category = AddonStoreCategory.MOVIE_DISCOVERY,
                supportedResources = listOf("catalog"),
                supportedTypes = listOf("movie", "series"),
                verificationStage = AddonVerificationStage.MANIFEST_REACHABLE,
                isRecentlyAdded = true
            ),
            VerifiedAddonStoreItem(
                id = "pw.ers.netflix-catalog",
                name = "Streaming Catalogs",
                description = "Browse trending catalogs across global streaming platforms.",
                version = "1.1.1",
                manifestUrl = "https://7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club/manifest.json",
                supportedFeatures = listOf("Catalogs", "Discovery", "Series"),
                developer = "rab1t",
                category = AddonStoreCategory.SERIES_DISCOVERY,
                supportedResources = listOf("catalog"),
                supportedTypes = listOf("movie", "series"),
                verificationStage = AddonVerificationStage.MANIFEST_REACHABLE,
                isRecentlyAdded = true
            ),
            VerifiedAddonStoreItem(
                id = "community.anime.kitsu",
                name = "Anime Kitsu",
                description = "Anime catalog, metadata, and episode discovery powered by Kitsu.",
                version = "0.0.10",
                manifestUrl = "https://anime-kitsu.strem.fun/manifest.json",
                supportedFeatures = listOf("Anime", "Catalogs", "Metadata"),
                developer = "TheBeastLT",
                category = AddonStoreCategory.SERIES_DISCOVERY,
                supportedResources = listOf("catalog", "meta"),
                supportedTypes = listOf("anime", "series", "movie"),
                verificationStage = AddonVerificationStage.MANIFEST_REACHABLE,
                sourceRepoUrl = "https://github.com/TheBeastLT/stremio-kitsu-anime"
            ),
            VerifiedAddonStoreItem(
                id = "org.stremio.opensubtitlesv3",
                name = "OpenSubtitles v3",
                description = "Multi-language subtitle provider supporting Hindi, English and global tracks.",
                version = "1.0.0",
                manifestUrl = AddonRepository.DEFAULT_OPENSUBTITLES_MANIFEST_URL,
                supportedFeatures = listOf("Subtitles", "Hindi", "English"),
                developer = "Stremio",
                category = AddonStoreCategory.SUBTITLE_PROVIDERS,
                supportedResources = listOf("subtitles"),
                supportedTypes = listOf("movie", "series"),
                verificationStage = AddonVerificationStage.MOVIE_HUB_COMPATIBLE,
                isFeatured = true
            ),
            VerifiedAddonStoreItem(
                id = "org.stremio.watchhub",
                name = "WatchHub",
                description = "Official legal streaming & availability links for movies and TV series.",
                version = "1.15.0",
                manifestUrl = "https://watchhub.strem.io/manifest.json",
                supportedFeatures = listOf("Legal Streams", "Movies", "Series"),
                developer = "Stremio",
                category = AddonStoreCategory.LEGAL_FREE_STREAMING,
                supportedResources = listOf("stream"),
                supportedTypes = listOf("movie", "series"),
                verificationStage = AddonVerificationStage.MANIFEST_REACHABLE
            )
        )

        fun mergeRemoteRegistry(remoteItems: List<VerifiedAddonStoreItem>): List<VerifiedAddonStoreItem> {
            val byUrl = LinkedHashMap<String, VerifiedAddonStoreItem>()
            VERIFIED_ADDON_STORE.forEach { byUrl[AddonRepository.normalizeAddonUrl(it.manifestUrl).lowercase()] = it }
            remoteItems.forEach { item ->
                val norm = AddonRepository.normalizeAddonUrl(item.manifestUrl).lowercase()
                if (norm.isNotBlank()) byUrl[norm] = item
            }
            return byUrl.values.toList()
        }

        fun isVerifiedManifestUrl(manifestUrl: String): Boolean {
            val norm = AddonRepository.normalizeAddonUrl(manifestUrl)
            return VERIFIED_ADDON_STORE.any {
                AddonRepository.normalizeAddonUrl(it.manifestUrl).equals(norm, ignoreCase = true)
            }
        }
    }
}
