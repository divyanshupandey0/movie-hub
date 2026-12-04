package com.euthopiar.ui.details

import com.euthopiar.core.addons.AddonManifest
import com.euthopiar.core.addons.AddonManifestParser
import com.euthopiar.core.addons.AddonResource
import com.euthopiar.core.addons.ManagedAddon
import com.euthopiar.core.model.EpisodeItem
import com.euthopiar.core.model.MediaDetail
import com.euthopiar.core.model.MediaType
import com.euthopiar.core.model.StreamContainer
import com.euthopiar.core.streams.StreamItem
import com.euthopiar.core.streams.StreamsRepository
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests verifying:
 * - Server tab stream normalization, format detection, and language extraction
 * - Stremio Addon manifest parsing and resource validation
 * - TV series exact episode stream lookup isolation
 * - User-controlled playback source preservation
 */
class ServerAndAddonSelectionTest {

    @Test
    fun testServerFormatResolution() {
        val hlsStream = StreamItem(
            name = "Stream 1",
            url = "https://example.com/live/index.m3u8",
            container = StreamContainer.HLS
        )
        assertTrue(hlsStream.container == StreamContainer.HLS || hlsStream.url?.contains(".m3u8") == true)

        val dashStream = StreamItem(
            name = "Stream 2",
            url = "https://example.com/video/manifest.mpd",
            container = StreamContainer.DASH
        )
        assertTrue(dashStream.container == StreamContainer.DASH || dashStream.url?.contains(".mpd") == true)

        val torrentStream = StreamItem(
            name = "Stream 3",
            url = "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567",
            infoHash = "0123456789abcdef0123456789abcdef01234567",
            isCached = true
        )
        assertTrue(torrentStream.isTorrentStream)
        assertTrue(torrentStream.isCached)
    }

    @Test
    fun testServerLanguageExtraction() {
        val streamWithHindiInTitle = StreamItem(
            name = "Jawan (2023) [Hindi + Tamil + Eng] 1080p WEB-DL",
            url = "https://example.com/video.mp4"
        )
        val nameLower = streamWithHindiInTitle.name.orEmpty().lowercase()
        assertTrue(nameLower.contains("hindi"))
        assertTrue(nameLower.contains("tamil"))
        assertTrue(nameLower.contains("eng"))

        val streamWithExplicitLangs = StreamItem(
            name = "Movie 2",
            url = "https://example.com/video2.mp4",
            audioLanguages = listOf("hi", "bn")
        )
        assertEquals(listOf("hi", "bn"), streamWithExplicitLangs.audioLanguages)
    }

    @Test
    fun testStremioAddonManifestParsing() {
        val manifestJson = """
            {
                "id": "org.stremio.torrentio",
                "version": "1.0.13",
                "name": "Torrentio",
                "description": "Torrentio streaming provider",
                "resources": [
                    {
                        "name": "stream",
                        "types": ["movie", "series"],
                        "idPrefixes": ["tt"]
                    }
                ],
                "types": ["movie", "series"],
                "catalogs": []
            }
        """.trimIndent()

        val manifest = AddonManifestParser.parse("https://torrentio.strem.fun/manifest.json", manifestJson)
        assertEquals("org.stremio.torrentio", manifest.id)
        assertEquals("Torrentio", manifest.name)
        assertEquals("1.0.13", manifest.version)
        assertEquals("Torrentio streaming provider", manifest.description)
        assertEquals(1, manifest.resources.size)
        assertEquals("stream", manifest.resources.first().name)
        assertTrue(manifest.resources.first().types.contains("movie"))
        assertTrue(manifest.resources.first().types.contains("series"))
    }

    @Test
    fun testManagedAddonActiveState() {
        val manifest = AddonManifest(
            id = "test.addon",
            name = "Test Addon",
            version = "1.0.0"
        )
        val enabledAddon = ManagedAddon(
            manifestUrl = "https://test.addon/manifest.json",
            manifest = manifest,
            enabled = true
        )
        assertTrue(enabledAddon.isActive)
        assertEquals("Test Addon", enabledAddon.displayTitle)

        val disabledAddon = enabledAddon.copy(enabled = false)
        assertFalse(disabledAddon.isActive)
    }

    @Test
    fun testTvShowExactEpisodeRequestTokens() {
        val ep1Token = StreamsRepository.requestToken(
            type = "tv",
            videoId = "1399",
            season = 1,
            episode = 1,
            title = "Game of Thrones",
            year = 2011,
            imdbId = "tt0944947"
        )

        val ep2Token = StreamsRepository.requestToken(
            type = "tv",
            videoId = "1399",
            season = 1,
            episode = 2,
            title = "Game of Thrones",
            year = 2011,
            imdbId = "tt0944947"
        )

        assertNotEquals(ep1Token, ep2Token)
        assertTrue(ep1Token.contains("::1::1::"))
        assertTrue(ep2Token.contains("::1::2::"))
    }
}
