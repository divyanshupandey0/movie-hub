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
                version = AddonRepository.DEFAULT_TORRENTIO_MANIFEST.version,
                manifestUrl = AddonRepository.DEFAULT_TORRENTIO_MANIFEST_URL,
                supportedFeatures = listOf("Movies", "Series", "Anime", "Streams")
            ),
            VerifiedAddonStoreItem(
                id = AddonRepository.DEFAULT_PLAVIOHD_MANIFEST.id,
                name = "PlavioHD",
                description = AddonRepository.DEFAULT_PLAVIOHD_MANIFEST.description,
                version = AddonRepository.DEFAULT_PLAVIOHD_MANIFEST.version,
                manifestUrl = AddonRepository.DEFAULT_PLAVIOHD_MANIFEST_URL,
                supportedFeatures = listOf("Movies", "Series", "Hindi/Multi", "Streams", "Subtitles")
            ),
            VerifiedAddonStoreItem(
                id = AddonRepository.DEFAULT_MEDIAFUSION_MANIFEST.id,
                name = "MediaFusion",
                description = AddonRepository.DEFAULT_MEDIAFUSION_MANIFEST.description,
                version = AddonRepository.DEFAULT_MEDIAFUSION_MANIFEST.version,
                manifestUrl = AddonRepository.DEFAULT_MEDIAFUSION_MANIFEST_URL,
                supportedFeatures = listOf("Movies", "Series", "Debrid", "Streams")
            ),
            VerifiedAddonStoreItem(
                id = "nuvio.catalog",
                name = "Nuvio Catalog",
                description = "Stremio-compatible catalog & metadata addon for movies and TV series",
                version = "1.0.0",
                manifestUrl = AddonRepository.DEFAULT_CATALOG_MANIFEST_URL,
                supportedFeatures = listOf("Catalogs", "Metadata")
            ),
            VerifiedAddonStoreItem(
                id = "org.stremio.opensubtitlesv3",
                name = "OpenSubtitles v3",
                description = "Multi-language subtitle provider supporting Hindi, English and global tracks",
                version = "1.0.0",
                manifestUrl = AddonRepository.DEFAULT_OPENSUBTITLES_MANIFEST_URL,
                supportedFeatures = listOf("Subtitles", "Hindi", "English")
            )
        )

        fun isVerifiedManifestUrl(manifestUrl: String): Boolean {
            val norm = AddonRepository.normalizeAddonUrl(manifestUrl)
            return VERIFIED_ADDON_STORE.any {
                AddonRepository.normalizeAddonUrl(it.manifestUrl).equals(norm, ignoreCase = true)
            }
        }
    }
}
