package com.euthopiar.core.backend

import com.euthopiar.core.backend.cache.SmartSourceCache
import com.euthopiar.core.backend.matching.StrictContentMatchingEngine
import com.euthopiar.core.backend.model.BackendContentDescriptor
import com.euthopiar.core.backend.model.BackendSourceItem
import com.euthopiar.core.backend.model.BackendSourceResponse
import com.euthopiar.core.backend.model.PlayableSourceState
import com.euthopiar.core.backend.ranking.IntelligentSourceRanker
import com.euthopiar.core.backend.session.BackendPlaybackSessionManager
import com.euthopiar.core.backend.validation.BackendUrlValidationEngine
import com.euthopiar.core.model.ContentType
import com.euthopiar.core.model.MatchHints
import com.euthopiar.core.provider.ProviderStatus
import com.euthopiar.core.provider.adapter.ProviderAdapterRegistry
import com.euthopiar.core.streams.AudioLanguageDiscovery
import com.euthopiar.core.streams.StreamItem
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class MultiSourceStreamingSystemTest {

    @Before
    fun setUp() {
        SmartSourceCache.getInstance().clear()
    }

    @Test
    fun testAuditedProviderAdaptersReportAccurateAuthorizationStatus() = runBlocking {
        val msbox = ProviderAdapterRegistry.getAdapter("msbox")
        val elite = ProviderAdapterRegistry.getAdapter("elite")
        val fogs = ProviderAdapterRegistry.getAdapter("fogs")
        val fourK = ProviderAdapterRegistry.getAdapter("4khdhub")
        val hdhub = ProviderAdapterRegistry.getAdapter("hdhub")

        assertNotNull(msbox)
        assertNotNull(elite)
        assertNotNull(fogs)
        assertNotNull(fourK)
        assertNotNull(hdhub)

        assertFalse(msbox!!.isEnabled)
        assertFalse(elite!!.isEnabled)
        assertFalse(fogs!!.isEnabled)
        assertFalse(fourK!!.isEnabled)
        assertFalse(hdhub!!.isEnabled)

        val healthMap = ProviderAdapterRegistry.checkAllHealth()
        assertEquals(ProviderStatus.AUTHORIZATION_REQUIRED, healthMap["msbox"]?.status)
        assertEquals(ProviderStatus.AUTHORIZATION_REQUIRED, healthMap["elite"]?.status)
        assertEquals(ProviderStatus.AUTHORIZATION_REQUIRED, healthMap["fogs"]?.status)
        assertEquals(ProviderStatus.PROVIDER_BLOCKED, healthMap["4khdhub"]?.status)
        assertEquals(ProviderStatus.PROVIDER_BLOCKED, healthMap["hdhub"]?.status)

        // Never report unauthorized/blocked adapters as playback-ready
        healthMap.values.forEach { health ->
            assertFalse("Unauthorized adapter must not be playback-ready", health.isPlaybackReady)
        }
    }

    @Test
    fun testMovieYearMismatchAndTrailerRejection() {
        val hints = MatchHints(
            tmdbId = 155,
            imdbId = "tt0468569",
            type = ContentType.MOVIE,
            titles = setOf("The Dark Knight"),
            year = 2008
        )

        val validMovie = StreamItem(
            name = "The Dark Knight (2008) Hindi Dual Audio 1080p WEB-DL",
            url = "https://cdn.example.com/dk2008.mp4",
            quality = "1080p",
            audioLanguages = listOf("Hindi", "English")
        )
        val wrongYearMovie = StreamItem(
            name = "The Dark Knight (1990) Hindi 1080p",
            url = "https://cdn.example.com/dk1990.mp4",
            quality = "1080p"
        )
        val trailerStream = StreamItem(
            name = "The Dark Knight (2008) Official Trailer 1080p",
            url = "https://cdn.example.com/trailer.mp4",
            quality = "1080p"
        )
        val tvEpisodeStream = StreamItem(
            name = "The Dark Knight S01E01 1080p",
            url = "https://cdn.example.com/s01e01.mp4",
            quality = "1080p"
        )

        assertTrue(StrictContentMatchingEngine.match(hints, validMovie).isMatch)
        assertFalse(StrictContentMatchingEngine.match(hints, wrongYearMovie).isMatch)
        assertFalse(StrictContentMatchingEngine.match(hints, trailerStream).isMatch)
        assertFalse(StrictContentMatchingEngine.match(hints, tvEpisodeStream).isMatch)
    }

    @Test
    fun testSeriesMultipleSeasonsAndEpisodesIsolation() {
        val hintsS2E3 = MatchHints(
            tmdbId = 1396,
            imdbId = "tt0903747",
            type = ContentType.TV_SERIES,
            titles = setOf("Breaking Bad"),
            year = 2008,
            season = 2,
            episode = 3
        )

        val exactMatch = StreamItem(
            name = "Breaking Bad S02E03 1080p Hindi English WEB-DL",
            url = "https://cdn.example.com/bb_s02e03.mkv",
            quality = "1080p"
        )
        val wrongEpisode = StreamItem(
            name = "Breaking Bad S02E04 1080p Hindi",
            url = "https://cdn.example.com/bb_s02e04.mkv",
            quality = "1080p"
        )
        val wrongSeason = StreamItem(
            name = "Breaking Bad S01E03 1080p Hindi",
            url = "https://cdn.example.com/bb_s01e03.mkv",
            quality = "1080p"
        )

        assertTrue(StrictContentMatchingEngine.match(hintsS2E3, exactMatch).isMatch)
        assertFalse(StrictContentMatchingEngine.match(hintsS2E3, wrongEpisode).isMatch)
        assertFalse(StrictContentMatchingEngine.match(hintsS2E3, wrongSeason).isMatch)
    }

    @Test
    fun testHindiPriorityAndQualityHierarchy1080To720To480() {
        val pureHindi1080 = BackendSourceItem(
            id = "h1080",
            provider = "ProviderA",
            status = "verified",
            contentMatch = true,
            url = "https://cdn.example.com/h1080.m3u8",
            format = "hls",
            language = listOf("Hindi"),
            quality = "1080p",
            matchScore = 0.95,
            hasHindi = true,
            state = PlayableSourceState.VERIFIED
        )
        val multiHindi1080 = pureHindi1080.copy(
            id = "mh1080",
            language = listOf("Hindi", "English"),
            isMultiAudio = true,
            hasHindiEnglishMulti = true
        )
        val hindi720 = pureHindi1080.copy(
            id = "h720",
            quality = "720p"
        )
        val hindi480 = pureHindi1080.copy(
            id = "h480",
            quality = "480p"
        )
        val english1080 = pureHindi1080.copy(
            id = "en1080",
            language = listOf("English"),
            hasHindi = false,
            isOriginalLanguage = true
        )
        val hindi4k = pureHindi1080.copy(
            id = "h4k",
            quality = "2160p"
        )

        val ranked = IntelligentSourceRanker.rankSources(
            sources = listOf(hindi4k, english1080, hindi480, multiHindi1080, hindi720, pureHindi1080),
            preferredLanguage = "hi",
            originalLanguage = "en",
            allow4k = false
        )

        assertEquals("Pure Hindi 1080p must rank first", "h1080", ranked[0].id)
        assertEquals("Hindi+English Multi 1080p must rank second", "mh1080", ranked[1].id)
        assertEquals("Pure Hindi 720p must rank third", "h720", ranked[2].id)
        assertEquals("Pure Hindi 480p must rank fourth", "h480", ranked[3].id)
        assertTrue("4K must be deprioritized below 1080p/720p/480p Hindi", ranked.indexOfFirst { it.id == "h4k" } > ranked.indexOfFirst { it.id == "h480" })
        assertEquals("English-only must be last when verified Hindi is available", "en1080", ranked.last().id)

        // When Hindi is unavailable, original language 1080p -> 720p -> 480p applies
        val eng720 = english1080.copy(id = "en720", quality = "720p")
        val eng480 = english1080.copy(id = "en480", quality = "480p")
        val origRanked = IntelligentSourceRanker.rankSources(
            sources = listOf(eng480, eng720, english1080),
            preferredLanguage = "hi",
            originalLanguage = "en",
            allow4k = false
        )
        assertEquals(listOf("en1080", "en720", "en480"), origRanked.map { it.id })
    }

    @Test
    fun testAudioLanguageDiscoveryNeverInventsHindiFromUnrelatedTitle() {
        val englishOnly = AudioLanguageDiscovery.parseAudioLanguagesFromMetadata(
            "Inception 2010 1080p BluRay x264 ENG",
            originalLanguage = "en"
        )
        assertFalse(englishOnly.contains("HIN"))
        assertTrue(englishOnly.contains("ENG"))

        val hindiDual = AudioLanguageDiscovery.parseAudioLanguagesFromMetadata(
            "Inception 2010 1080p Dual Audio Hindi English",
            originalLanguage = "en"
        )
        assertTrue(hindiDual.contains("HIN"))
        assertTrue(hindiDual.contains("ENG"))
    }

    @Test
    fun testAutomaticFallbackCascadeAcrossProvidersAndResolutions() {
        val manager = BackendPlaybackSessionManager.getInstance()
        val content = BackendContentDescriptor(
            id = "27205",
            type = "movie",
            title = "Inception",
            year = 2010
        )

        val pA1080 = BackendSourceItem(
            id = "pa_1080",
            provider = "ProviderA",
            status = "verified",
            contentMatch = true,
            url = "https://a.example.com/1080.m3u8",
            format = "hls",
            quality = "1080p",
            sourceName = "Provider A • 1080p",
            state = PlayableSourceState.VERIFIED
        )
        val pA720 = pA1080.copy(
            id = "pa_720",
            url = "https://a.example.com/720.m3u8",
            quality = "720p",
            sourceName = "Provider A • 720p"
        )
        val pB1080 = pA1080.copy(
            id = "pb_1080",
            provider = "ProviderB",
            url = "https://b.example.com/1080.mp4",
            quality = "1080p",
            sourceName = "Provider B • 1080p"
        )
        val pC720 = pA1080.copy(
            id = "pc_720",
            provider = "ProviderC",
            url = "https://c.example.com/720.mp4",
            quality = "720p",
            sourceName = "Provider C • 720p"
        )

        val sessionId = manager.startSession(
            content = content,
            initialSource = pA1080,
            availableCandidates = listOf(pA1080, pA720, pB1080, pC720),
            resumePositionMs = 45_000L
        )

        // Never switch during normal buffering or seeking
        manager.setBufferingOrSeeking(sessionId, true)
        assertTrue(manager.isSourceSwitchingForbidden(sessionId))
        manager.setBufferingOrSeeking(sessionId, false)

        // Cascade: Provider A 1080p fails -> Provider A 720p -> Provider B 1080p -> Provider C 720p -> null
        val next1 = manager.onPlaybackError(sessionId, "HTTP_403", "Expired")
        assertEquals("pa_720", next1?.id)

        val next2 = manager.onPlaybackError(sessionId, "HTTP_404", "Not found")
        assertEquals("pb_1080", next2?.id)

        val next3 = manager.onPlaybackError(sessionId, "TIMEOUT", "Read timeout")
        assertEquals("pc_720", next3?.id)

        val next4 = manager.onPlaybackError(sessionId, "IO_ERROR", "Network unreachable")
        assertNull("After exhausting all sources, must return null without infinite retries", next4)

        // Failed URL must be blacklisted in SmartSourceCache
        val cachedCheck = BackendSourceResponse(
            success = true,
            content = content,
            sources = listOf(pA1080, pA720, pB1080, pC720),
            requestId = "req_1"
        )
        SmartSourceCache.getInstance().putSourceResponse("test_key", cachedCheck)
        assertNull("All failed URLs must evict stale response from cache", SmartSourceCache.getInstance().getSourceResponse("test_key"))

        manager.endSession(sessionId)
    }

    @Test
    fun testExpiredUrlAndSsrfRejectionInUrlValidation() = runBlocking {
        val expiredResult = BackendUrlValidationEngine.validateUrl("https://cdn.example.com/video.m3u8?expires=1000000000")
        assertFalse(expiredResult.isValid)
        assertEquals(PlayableSourceState.EXPIRED, expiredResult.state)

        val ssrfResult = BackendUrlValidationEngine.validateUrl("http://127.0.0.1:8080/internal.m3u8")
        assertFalse(ssrfResult.isValid)
        assertEquals(PlayableSourceState.INVALID, ssrfResult.state)

        val badSchemeResult = BackendUrlValidationEngine.validateUrl("javascript:alert(1)")
        assertFalse(badSchemeResult.isValid)
        assertEquals(PlayableSourceState.INVALID, badSchemeResult.state)
    }

    @Test
    fun testSingleFlightRequestDeduplication() = runBlocking {
        val counter = AtomicInteger(0)
        val cache = SmartSourceCache.getInstance()

        val results = (1..5).map {
            async {
                cache.executeSingleFlight("dedup_key_1") {
                    counter.incrementAndGet()
                    delay(100)
                    "resolved"
                }
            }
        }.awaitAll()

        assertEquals(1, counter.get())
        assertTrue(results.all { it == "resolved" })
    }
}
