package com.euthopiar.core.util

import com.euthopiar.core.model.ContentRegionPreset
import com.euthopiar.core.model.StreamContainer
import com.euthopiar.core.provider.StreamingSourceManager
import com.euthopiar.core.streams.StreamItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TmdbDiscoveryUpgradeTest {

    @Test
    fun releasedAndUpcomingDateFiltersExcludeFutureAndMissingDates() {
        val referenceToday = LocalDate.of(2026, 6, 15)

        // Released today or earlier
        assertTrue(TmdbBridge.isConfirmedReleasedDate("2026-06-15", referenceToday))
        assertTrue(TmdbBridge.isConfirmedReleasedDate("2026-05-01", referenceToday))

        // Future release date must be excluded from Trending / Recent Releases and included in Upcoming
        assertFalse(TmdbBridge.isConfirmedReleasedDate("2026-06-16", referenceToday))
        assertTrue(TmdbBridge.isStrictlyUpcomingDate("2026-06-16", referenceToday))

        // Past dates are never upcoming
        assertFalse(TmdbBridge.isStrictlyUpcomingDate("2026-06-15", referenceToday))

        // Missing or malformed dates must not be mislabeled as released or upcoming
        assertFalse(TmdbBridge.isConfirmedReleasedDate(null, referenceToday))
        assertFalse(TmdbBridge.isConfirmedReleasedDate("", referenceToday))
        assertFalse(TmdbBridge.isConfirmedReleasedDate("TBA", referenceToday))
        assertFalse(TmdbBridge.isStrictlyUpcomingDate(null, referenceToday))
    }

    @Test
    fun parseWatchProvidersExtractsRegionalStreamingAndRentalOptions() {
        val payload = """
            {
              "results": {
                "IN": {
                  "link": "https://www.themoviedb.org/movie/550/watch?locale=IN",
                  "flatrate": [
                    { "provider_id": 8, "provider_name": "Netflix", "logo_path": "/net.jpg", "display_priority": 1 }
                  ],
                  "rent": [
                    { "provider_id": 2, "provider_name": "Apple TV", "logo_path": "/atv.jpg", "display_priority": 2 }
                  ]
                },
                "US": {
                  "link": "https://www.themoviedb.org/movie/550/watch?locale=US",
                  "flatrate": [
                    { "provider_id": 15, "provider_name": "Hulu", "logo_path": "/hulu.jpg", "display_priority": 3 }
                  ]
                }
              }
            }
        """.trimIndent()
        val root = Json.parseToJsonElement(payload).jsonObject

        val inInfo = TmdbBridge.parseWatchProvidersFromPayload(root, ContentRegionPreset.INDIA_ALL.regionCode ?: "IN")
        assertNotNull(inInfo)
        assertEquals("IN", inInfo?.regionCode)
        assertEquals("Netflix", inInfo?.flatrate?.firstOrNull()?.providerName)
        assertEquals("Apple TV", inInfo?.rent?.firstOrNull()?.providerName)
        assertEquals("https://www.themoviedb.org/movie/550/watch?locale=IN", inInfo?.link)

        val usInfo = TmdbBridge.parseWatchProvidersFromPayload(root, "US")
        assertNotNull(usInfo)
        assertEquals("US", usInfo?.regionCode)
        assertEquals("Hulu", usInfo?.flatrate?.firstOrNull()?.providerName)
    }

    @Test
    fun selectBestStreamPrioritizesVerifiedHindiAndExcludes4kHdrDolbyAndExpiredUrls() {
        val manager = StreamingSourceManager.getInstance()
        val expiredTimeSec = (System.currentTimeMillis() / 1000L) - 3600L
        val validFutureSec = (System.currentTimeMillis() / 1000L) + 3600L

        val expiredHindi = StreamItem(
            name = "Expired Hindi 1080p",
            url = "https://cdn.example.com/hindi.mp4?exp=$expiredTimeSec",
            quality = "1080p",
            addonId = "p_exp",
            container = StreamContainer.HLS,
            verifiedAudioLanguages = listOf("hi"),
            matchScore = 0.98
        )
        val fourKStream = StreamItem(
            name = "4K Dolby Vision",
            url = "https://cdn.example.com/4k.mp4?exp=$validFutureSec",
            quality = "2160p",
            addonId = "p_4k",
            container = StreamContainer.HLS,
            verifiedAudioLanguages = listOf("hi"),
            matchScore = 0.99
        )
        val english1080 = StreamItem(
            name = "English 1080p",
            url = "https://cdn.example.com/en1080.mp4?exp=$validFutureSec",
            quality = "1080p",
            addonId = "p_en",
            container = StreamContainer.HLS,
            verifiedAudioLanguages = listOf("en"),
            matchScore = 0.95
        )
        val hindi720 = StreamItem(
            name = "Hindi 720p",
            url = "https://cdn.example.com/hi720.mp4?exp=$validFutureSec",
            quality = "720p",
            addonId = "p_hi720",
            container = StreamContainer.HLS,
            verifiedAudioLanguages = listOf("hi"),
            matchScore = 0.92
        )

        val best = manager.selectBestStream(listOf(expiredHindi, fourKStream, english1080, hindi720))
        assertNotNull(best)
        assertEquals("Hindi 720p", best?.name)
        assertTrue(StreamingSourceManager.isSignedUrlExpired(expiredHindi.url))
        assertFalse(StreamingSourceManager.isSignedUrlExpired(hindi720.url))

        // If only 4K/HDR exist, auto-selection returns null
        assertNull(manager.selectBestStream(listOf(fourKStream)))
    }
}
