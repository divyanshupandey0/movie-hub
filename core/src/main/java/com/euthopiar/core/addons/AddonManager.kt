package com.euthopiar.core.addons

import android.content.Context

/**
 * Unified facade for Movie Hub's Universal Third-Party Add-on Ecosystem.
 * Coordinates repository persistence, installation preview/confirmation, health probing,
 * and modular Catalog/Metadata/Stream/Subtitle services.
 */
class AddonManager private constructor(context: Context) {
    val repository: AddonRepository = AddonRepository.getInstance(context)
    val cacheManager: AddonCacheManager = AddonCacheManager.getInstance()
    val installationManager: AddonInstallationManager = AddonInstallationManager(repository)
    val healthChecker: AddonHealthChecker = AddonHealthChecker(repository)
    val catalogService: AddonCatalogService = AddonCatalogService(repository, cacheManager)
    val metadataService: AddonMetadataService = AddonMetadataService(repository, cacheManager)
    val streamService: AddonStreamService = AddonStreamService(repository)
    val subtitleService: AddonSubtitleService = AddonSubtitleService(repository, cacheManager)

    companion object {
        @Volatile
        private var instance: AddonManager? = null

        fun getInstance(context: Context): AddonManager {
            return instance ?: synchronized(this) {
                instance ?: AddonManager(context.applicationContext).also { instance = it }
            }
        }

        fun getInstanceOrNull(): AddonManager? = instance
    }
}
