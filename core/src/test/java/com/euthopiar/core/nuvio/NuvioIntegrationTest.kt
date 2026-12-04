package com.euthopiar.core.nuvio

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NuvioIntegrationTest {

    private val json = Json { ignoreUnknownKeys = true }

    private val sampleManifestJson = """
        {
            "name": "All-in-One-Nuvio",
            "version": "1.0.0",
            "scrapers": [
                {
                    "id": "1shows",
                    "name": "1Shows",
                    "description": "1Shows- Movies | Series in 4k, 1080p, 720p & 480p",
                    "version": "1.0.0",
                    "author": "Nuvio Team",
                    "supportedTypes": ["movie", "tv"],
                    "filename": "providers/1shows.js",
                    "enabled": true,
                    "hasSettings": false,
                    "formats": ["mkv", "mp4", "m3u8"],
                    "contentLanguage": ["en", "hi"]
                },
                {
                    "id": "allanime",
                    "name": "AllAnime",
                    "description": "Anime streaming",
                    "version": "1.0.0",
                    "author": "Paregi",
                    "supportedTypes": ["movie", "tv", "anime"],
                    "filename": "providers/allanime.js",
                    "enabled": true,
                    "formats": ["mp4", "m3u8"],
                    "contentLanguage": ["en", "ja"]
                },
                {
                    "id": "movieshunt",
                    "name": "MoviesHunt",
                    "description": "Bollywood and Hollywood movies",
                    "version": "1.0.0",
                    "supportedTypes": ["movie"],
                    "filename": "providers/movieshunt.js",
                    "enabled": true,
                    "formats": ["mkv", "mp4"],
                    "contentLanguage": ["hi", "en"]
                },
                {
                    "id": "dahmermovies",
                    "name": "Dahmermovies",
                    "supportedTypes": ["movie", "tv"],
                    "filename": "providers/dahmermovies.js",
                    "enabled": true
                }
            ]
        }
    """.trimIndent()

    @Test
    fun testManifestParsing() {
        val manifest = json.decodeFromString<NuvioManifest>(sampleManifestJson)
        assertEquals("All-in-One-Nuvio", manifest.name)
        assertEquals(4, manifest.scrapers.size)

        val oneShows = manifest.scrapers.first { it.id == "1shows" }
        assertEquals("1Shows", oneShows.name)
        assertTrue(oneShows.supportsType("movie"))
        assertTrue(oneShows.supportsType("tv"))
        assertTrue(oneShows.isHindiSupported)
        assertEquals(listOf("mkv", "mp4", "m3u8"), oneShows.formats)
    }

    @Test
    fun testTypeSupportMatching() {
        val manifest = json.decodeFromString<NuvioManifest>(sampleManifestJson)
        val moviesHunt = manifest.scrapers.first { it.id == "movieshunt" }

        assertTrue(moviesHunt.supportsType("movie"))
        assertTrue(moviesHunt.supportsType("movies"))
        assertFalse(moviesHunt.supportsType("tv"))
        assertFalse(moviesHunt.supportsType("series"))

        val allAnime = manifest.scrapers.first { it.id == "allanime" }
        assertTrue(allAnime.supportsType("movie"))
        assertTrue(allAnime.supportsType("tv"))
        assertTrue(allAnime.supportsType("anime"))
    }

    @Test
    fun testHindiDetection() {
        val manifest = json.decodeFromString<NuvioManifest>(sampleManifestJson)
        val oneShows = manifest.scrapers.first { it.id == "1shows" }
        val allAnime = manifest.scrapers.first { it.id == "allanime" }

        assertTrue(oneShows.isHindiSupported)
        assertFalse(allAnime.isHindiSupported)
    }

    @Test
    fun testDiagnosticsTransitions() {
        val diag = NuvioDiagnostics(
            scraperId = "1shows",
            name = "1Shows",
            status = NuvioScraperStatus.REGISTERED,
            requestStatus = "Manifest Loaded"
        )

        assertEquals(NuvioScraperStatus.REGISTERED, diag.status)
        assertEquals(0, diag.requestCount)

        val running = diag.copy(
            status = NuvioScraperStatus.EXTRACTING,
            requestStatus = "Search/Extraction Started",
            requestCount = diag.requestCount + 1
        )
        assertEquals(NuvioScraperStatus.EXTRACTING, running.status)
        assertEquals(1, running.requestCount)

        val success = running.copy(
            status = NuvioScraperStatus.SUCCESS,
            requestStatus = "Playable Results Verified (3)",
            actualSourceCount = 5,
            playableSourceCount = 3,
            responseTimeMs = 450L
        )
        assertEquals(NuvioScraperStatus.SUCCESS, success.status)
        assertEquals(5, success.actualSourceCount)
        assertEquals(3, success.playableSourceCount)
        assertEquals(450L, success.responseTimeMs)
    }
}
