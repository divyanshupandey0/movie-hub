package com.appmovie.util

import com.appmovie.data.model.MovieSubject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleMetadataParserTest {

    @Test
    fun `movie with valid official logo keeps logoUrl and cleanTitle`() {
        val subject = MovieSubject(
            id = "1",
            name = "Home Alone",
            poster = "https://example.com/poster.jpg",
            year = "1990"
        )
        val parsed = TitleMetadataParser.parse(
            subject = subject,
            logoUrl = "https://image.tmdb.org/t/p/w500/home_alone_logo.png"
        )
        assertEquals("Home Alone", parsed.originalTitle)
        assertEquals("Home Alone", parsed.cleanTitle)
        assertEquals("https://image.tmdb.org/t/p/w500/home_alone_logo.png", parsed.titleLogoUrl)
        assertEquals("1990", parsed.releaseYear)
        assertEquals("Movie", parsed.contentType)
    }

    @Test
    fun `movie without logo has null titleLogoUrl and falls back to cleanTitle`() {
        val subject = MovieSubject(
            id = "2",
            name = "Indie Film",
            poster = "https://example.com/poster.jpg"
        )
        val parsed = TitleMetadataParser.parse(subject = subject, logoUrl = null)
        assertNull(parsed.titleLogoUrl)
        assertEquals("Indie Film", parsed.cleanTitle)
    }

    @Test
    fun `movie with Hindi and CAM metadata separates cleanTitle, language, and quality`() {
        val subject = MovieSubject(
            id = "3",
            name = "Gunmaaster G9 [Hindi] [CAM]",
            poster = "https://example.com/poster.jpg"
        )
        val parsed = TitleMetadataParser.parse(subject)
        assertEquals("Gunmaaster G9 [Hindi] [CAM]", parsed.originalTitle)
        assertEquals("Gunmaaster G9", parsed.cleanTitle)
        assertEquals("Hindi", parsed.language)
        assertEquals(listOf("Hindi"), parsed.languages)
        assertEquals("CAM", parsed.quality)
    }

    @Test
    fun `movie with multiple languages and quality extracts all languages cleanly`() {
        val parsed = TitleMetadataParser.parseRaw(
            rawTitle = "Action Hero (2025) [Hindi + English + Tamil] [1080p] [WEB-DL]",
            isTvShow = false
        )
        assertEquals("Action Hero", parsed.cleanTitle)
        assertEquals(listOf("Hindi", "English", "Tamil"), parsed.languages)
        assertEquals("Hindi • English • Tamil", parsed.language)
        assertEquals("1080p", parsed.quality)
        assertEquals("2025", parsed.releaseYear)
    }

    @Test
    fun `blank logo url is normalized to null for safe fallback`() {
        val parsed = TitleMetadataParser.parseRaw(
            rawTitle = "Fallback Title [English] [HD]",
            logoUrl = "   "
        )
        assertNull(parsed.titleLogoUrl)
        assertEquals("Fallback Title", parsed.cleanTitle)
        assertEquals("English", parsed.language)
        assertEquals("HD", parsed.quality)
    }

    @Test
    fun `tv series with official title logo sets contentType Series`() {
        val subject = MovieSubject(
            id = "4",
            name = "Frisco King [English] [1080p]",
            poster = "https://example.com/poster.jpg",
            isTvShow = true,
            year = "2026"
        )
        val parsed = TitleMetadataParser.parse(
            subject = subject,
            logoUrl = "https://image.tmdb.org/t/p/w500/frisco_king.png"
        )
        assertEquals("Frisco King", parsed.cleanTitle)
        assertEquals("Series", parsed.contentType)
        assertEquals("English", parsed.language)
        assertEquals("1080p", parsed.quality)
        assertEquals("https://image.tmdb.org/t/p/w500/frisco_king.png", parsed.titleLogoUrl)
    }

    @Test
    fun `long movie title preserves full clean title without truncation`() {
        val longTitle = "The Extraordinary Adventures of the Forgotten Kingdom Across the Horizon"
        val parsed = TitleMetadataParser.parseRaw("$longTitle [Dual Audio] [4K]")
        assertEquals(longTitle, parsed.cleanTitle)
        assertTrue(parsed.languages.contains("Dual Audio"))
        assertEquals("4K", parsed.quality)
    }
}
