package com.euthopiar.core.addons

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.euthopiar.core.streams.StreamSubtitle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UniversalAddonEcosystemTest {

    private lateinit var repository: AddonRepository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        repository = AddonRepository.getInstance(ctx)
        AddonCacheManager.getInstance().clearAll()
    }

    @Test
    fun securityValidatorRejectsUnsafeAndPrivateUrlsAndAcceptsHttps() {
        assertTrue(AddonSecurityValidator.validateManifestUrl("https://addon.example.com/manifest.json") is AddonSecurityValidator.ValidationResult.Valid)
        assertTrue(AddonSecurityValidator.validateManifestUrl("stremio://addon.example.com/manifest.json") is AddonSecurityValidator.ValidationResult.Valid)

        assertTrue(AddonSecurityValidator.validateManifestUrl("") is AddonSecurityValidator.ValidationResult.Invalid)
        assertTrue(AddonSecurityValidator.validateManifestUrl("http://127.0.0.1:8080/manifest.json") is AddonSecurityValidator.ValidationResult.Invalid)
        assertTrue(AddonSecurityValidator.validateManifestUrl("https://localhost/manifest.json") is AddonSecurityValidator.ValidationResult.Invalid)
        assertTrue(AddonSecurityValidator.validateManifestUrl("https://192.168.1.50/manifest.json") is AddonSecurityValidator.ValidationResult.Invalid)
        assertTrue(AddonSecurityValidator.validateManifestUrl("https://10.0.0.5/manifest.json") is AddonSecurityValidator.ValidationResult.Invalid)
        assertTrue(AddonSecurityValidator.validateManifestUrl("https://169.254.169.254/latest/meta-data") is AddonSecurityValidator.ValidationResult.Invalid)
        assertTrue(AddonSecurityValidator.validateManifestUrl("javascript:alert(1)") is AddonSecurityValidator.ValidationResult.Invalid)
        assertTrue(AddonSecurityValidator.validateManifestUrl("file:///etc/passwd") is AddonSecurityValidator.ValidationResult.Invalid)
    }

    @Test
    fun installationManagerPreviewsConfirmsPreventsDuplicatesAndUninstalls() = runBlocking {
        val validManifestJson = """
            {
              "id": "org.test.customaddon",
              "name": "Custom Test Addon",
              "version": "1.2.0",
              "description": "Test streaming & subtitles addon",
              "types": ["movie", "series"],
              "resources": ["stream", "subtitles"],
              "idPrefixes": ["tt", "tmdb:"]
            }
        """.trimIndent()

        val installer = AddonInstallationManager(
            repository = repository,
            manifestFetcher = { _, _ -> 200 to validManifestJson }
        )

        val preview = installer.previewInstall("https://custom.example.org/manifest.json").getOrThrow()
        assertEquals("org.test.customaddon", preview.manifest.id)
        assertFalse(preview.isVerified)
        assertFalse(preview.alreadyInstalled)

        // Confirm install
        val installed = installer.confirmInstall(preview).getOrThrow()
        assertEquals("Custom Test Addon", installed.displayTitle)
        assertTrue(repository.isDuplicateAddon("https://custom.example.org/manifest.json", "org.test.customaddon"))

        // Duplicate preview must flag alreadyInstalled
        val dupPreview = installer.previewInstall("https://custom.example.org/manifest.json").getOrThrow()
        assertTrue(dupPreview.alreadyInstalled)
        assertTrue(installer.confirmInstall(dupPreview).isFailure)

        // Priority & toggle & uninstall
        repository.setAddonPriority("https://custom.example.org/manifest.json", 250)
        repository.toggleAddon("https://custom.example.org/manifest.json", false)
        val disabled = repository.uiState.value.addons.first { it.manifest?.id == "org.test.customaddon" }
        assertFalse(disabled.enabled)
        assertEquals(250, disabled.priority)

        repository.removeAddon("https://custom.example.org/manifest.json")
        assertFalse(repository.isDuplicateAddon("https://custom.example.org/manifest.json", "org.test.customaddon"))
    }

    @Test
    fun subtitleServicePrioritizesHindiThenEnglishAndRejectsUnsafeUrls() {
        val service = AddonSubtitleService(repository = repository)
        val payload = """
            {
              "subtitles": [
                { "url": "https://subs.example.com/fr.srt", "lang": "fre", "name": "French" },
                { "url": "https://subs.example.com/en.srt", "lang": "eng", "name": "English" },
                { "url": "https://subs.example.com/hi.srt", "lang": "hin", "name": "Hindi" },
                { "url": "http://127.0.0.1/bad.srt", "lang": "hi", "name": "Blocked" }
              ]
            }
        """.trimIndent()

        val parsed = service.parseSubtitlesPayload(payload, "TestSubs")
        assertEquals(3, parsed.size) // 127.0.0.1 blocked

        val sorted = AddonSubtitleService.sortSubtitles(parsed, preferHindiFirst = true)
        assertEquals("hin", sorted[0].language)
        assertEquals("eng", sorted[1].language)
        assertEquals("fre", sorted[2].language)
    }

    @Test
    fun cacheManagerStoresAndClearsCatalogAndSubtitles() {
        val cache = AddonCacheManager.getInstance()
        cache.putSubtitles(
            "k1",
            listOf(StreamSubtitle(url = "https://subs.example.com/hi.vtt", language = "hi"))
        )
        assertNotNull(cache.getSubtitles("k1"))
        assertTrue(cache.totalCachedEntries() >= 1)

        cache.clearAll()
        assertNull(cache.getSubtitles("k1"))
        assertEquals(0, cache.totalCachedEntries())
    }
}
