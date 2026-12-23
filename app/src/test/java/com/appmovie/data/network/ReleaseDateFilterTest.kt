package com.appmovie.data.network

import com.appmovie.data.model.MovieSubject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReleaseDateFilterTest {

    private fun subjectWithDate(date: String?) = MovieSubject(
        id = "tmdb_1",
        name = "Test Title",
        poster = "https://image.tmdb.org/t/p/w500/test.jpg",
        releaseDate = date
    )

    @Test
    fun releasedAndTodayAreAllowedInReleasedOnly() {
        val today = LocalDate.of(2026, 12, 23)
        val past = subjectWithDate("2025-05-10")
        val sameDay = subjectWithDate("2026-12-23")

        assertTrue(TmdbOttService.isReleased(past, today))
        assertFalse(TmdbOttService.isUpcoming(past, today))

        assertTrue(TmdbOttService.isReleased(sameDay, today))
        assertFalse(TmdbOttService.isUpcoming(sameDay, today))
    }

    @Test
    fun futureDateIsAllowedInUpcomingOnly() {
        val today = LocalDate.of(2026, 12, 23)
        val future = subjectWithDate("2027-03-15")

        assertFalse(TmdbOttService.isReleased(future, today))
        assertTrue(TmdbOttService.isUpcoming(future, today))
    }

    @Test
    fun missingOrInvalidDatesAreExcludedFromBoth() {
        val today = LocalDate.of(2026, 12, 23)
        for (bad in listOf(null, "", "null", "2026", "invalid-date")) {
            val subject = subjectWithDate(bad)
            assertFalse("Expected isReleased=false for $bad", TmdbOttService.isReleased(subject, today))
            assertFalse("Expected isUpcoming=false for $bad", TmdbOttService.isUpcoming(subject, today))
        }
    }
}
