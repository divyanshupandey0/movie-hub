package com.euthopiar.ui.sources

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.euthopiar.core.model.AudioTrackDescriptor
import com.euthopiar.core.model.StreamSource
import com.euthopiar.core.streams.StreamItem
import com.euthopiar.ui.player.PlayerViewModel
import com.euthopiar.ui.player.ServerHealthCategory
import com.euthopiar.ui.player.ServerSourceOption
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SourceRankingAndFallbackTest {

    @Test
    fun testSourceSelectionSortingHindiFirstAnd1080To720To480() {
        val eng1080 = StreamItem(
            name = "Inception 2010 1080p WEB-DL English",
            url = "https://cdn.example.com/en1080.mp4",
            quality = "1080p",
            audioLanguages = listOf("en"),
            matchScore = 0.95
        )
        val hin480 = StreamItem(
            name = "Inception 2010 480p Hindi",
            url = "https://cdn.example.com/hi480.mp4",
            quality = "480p",
            audioLanguages = listOf("hi"),
            verifiedAudioLanguages = listOf("Hindi"),
            matchScore = 0.95
        )
        val hin720 = StreamItem(
            name = "Inception 2010 720p Hindi",
            url = "https://cdn.example.com/hi720.mp4",
            quality = "720p",
            audioLanguages = listOf("hi"),
            verifiedAudioLanguages = listOf("Hindi"),
            matchScore = 0.95
        )
        val hin1080 = StreamItem(
            name = "Inception 2010 1080p Hindi",
            url = "https://cdn.example.com/hi1080.mp4",
            quality = "1080p",
            audioLanguages = listOf("hi"),
            verifiedAudioLanguages = listOf("Hindi"),
            matchScore = 0.95
        )
        val hinMulti1080 = StreamItem(
            name = "Inception 2010 1080p Hindi English Dual Audio",
            url = "https://cdn.example.com/himulti1080.mp4",
            quality = "1080p",
            audioLanguages = listOf("hi", "en"),
            verifiedAudioLanguages = listOf("Hindi", "English"),
            matchScore = 0.95
        )
        val stream4k = StreamItem(
            name = "Inception 2010 4K 2160p Hindi",
            url = "https://cdn.example.com/hi4k.mp4",
            quality = "4K 2160p",
            audioLanguages = listOf("hi"),
            verifiedAudioLanguages = listOf("Hindi"),
            matchScore = 0.95
        )
        val hinHdr1080 = StreamItem(
            name = "Inception 2010 1080p HDR10 Hindi",
            url = "https://cdn.example.com/hihdr1080.mp4",
            quality = "1080p HDR",
            audioLanguages = listOf("hi"),
            verifiedAudioLanguages = listOf("Hindi"),
            matchScore = 0.95
        )

        val sorted = sortStreamsPrioritizingHindiAndQuality(
            listOf(eng1080, hin480, stream4k, hinHdr1080, hin720, hinMulti1080, hin1080)
        )

        // 4K must not be auto-selected / included
        assertFalse(sorted.any { it.quality?.contains("4K") == true })

        assertEquals("Pure Verified Hindi 1080p SDR must be first", hin1080.url, sorted[0].url)
        assertEquals("Verified Hindi 720p SDR precedes HDR within same verified pure Hindi tier", hin720.url, sorted[1].url)
        assertEquals("Verified Hindi 480p SDR precedes HDR", hin480.url, sorted[2].url)
        assertEquals("Verified Hindi HDR10 comes after SDR", hinHdr1080.url, sorted[3].url)
        assertEquals("Verified Hindi+English Multi 1080p next", hinMulti1080.url, sorted[4].url)
        assertEquals("English-only 1080p must rank after Hindi sources", eng1080.url, sorted.last().url)
    }

    @Test
    fun testPlayerAutoPlayExcludes4kHdrAndDolbyVision() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PlayerViewModel(app)

        val opt1080Sdr = ServerSourceOption(
            id = "sdr_1080",
            serverName = "Torrentio 1080p Hindi",
            resolutionLabel = "1080p",
            label = "Inception 2010 1080p WEB-DL Hindi",
            audioBadge = "HIN",
            healthCategory = ServerHealthCategory.EXCELLENT,
            streamSource = StreamSource(
                url = "https://cdn.example.com/sdr1080.mp4",
                quality = "1080p",
                matchScore = 0.95,
                audioTracks = listOf(AudioTrackDescriptor(languageName = "Hindi", isoCode = "hi"))
            )
        )
        val opt720Sdr = opt1080Sdr.copy(
            id = "sdr_720",
            resolutionLabel = "720p",
            label = "Inception 2010 720p WEB-DL Hindi",
            streamSource = opt1080Sdr.streamSource.copy(
                url = "https://cdn.example.com/sdr720.mp4",
                quality = "720p"
            )
        )
        val opt480Sdr = opt1080Sdr.copy(
            id = "sdr_480",
            resolutionLabel = "480p",
            label = "Inception 2010 480p WEB-DL Hindi",
            streamSource = opt1080Sdr.streamSource.copy(
                url = "https://cdn.example.com/sdr480.mp4",
                quality = "480p"
            )
        )
        val optDolbyVision = opt1080Sdr.copy(
            id = "dv_1080",
            hdrType = "Dolby Vision",
            label = "Inception 2010 1080p Dolby Vision Hindi",
            streamSource = opt1080Sdr.streamSource.copy(
                url = "https://cdn.example.com/dv1080.mp4",
                quality = "1080p"
            )
        )
        val opt4k = opt1080Sdr.copy(
            id = "uhd_4k",
            resolutionLabel = "4K",
            label = "Inception 2010 4K 2160p HDR Hindi",
            hdrType = "HDR10",
            streamSource = opt1080Sdr.streamSource.copy(
                url = "https://cdn.example.com/4k.mp4",
                quality = "4K"
            )
        )

        val s1080 = vm.scoreServerForInitialAutoPlay(opt1080Sdr, hasDebrid = false, preferredQualityHeight = 1080)
        val s720 = vm.scoreServerForInitialAutoPlay(opt720Sdr, hasDebrid = false, preferredQualityHeight = 1080)
        val s480 = vm.scoreServerForInitialAutoPlay(opt480Sdr, hasDebrid = false, preferredQualityHeight = 1080)
        val sDv = vm.scoreServerForInitialAutoPlay(optDolbyVision, hasDebrid = false, preferredQualityHeight = 1080)
        val s4k = vm.scoreServerForInitialAutoPlay(opt4k, hasDebrid = false, preferredQualityHeight = 1080)

        assertTrue("1080p must beat 720p", s1080 > s720)
        assertTrue("720p must beat 480p", s720 > s480)
        assertTrue("480p SDR must beat Dolby Vision for automatic selection", s480 > sDv)
        assertTrue("480p SDR must beat 4K for automatic selection", s480 > s4k)

        assertTrue(vm.isPrimeCandidate(opt1080Sdr, hasDebrid = false, prefHeight = 1080))
        assertFalse("Dolby Vision must not be prime auto-play candidate", vm.isPrimeCandidate(optDolbyVision, hasDebrid = false, prefHeight = 1080))
        assertFalse("4K must not be prime auto-play candidate", vm.isPrimeCandidate(opt4k, hasDebrid = false, prefHeight = 1080))
    }
}
