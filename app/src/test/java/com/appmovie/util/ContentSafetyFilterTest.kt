package com.appmovie.util

import com.appmovie.data.local.FavoriteEntity
import com.appmovie.data.local.HistoryEntity
import com.appmovie.data.model.MovieSubject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentSafetyFilterTest {

    @Test
    fun `explicit tmdb adult flag is blocked`() {
        assertTrue(ContentSafetyFilter.isExplicitAdult(adultFlag = true, title = "Sample Title"))
    }

    @Test
    fun `explicit pornographic tags and certifications are blocked`() {
        assertTrue(ContentSafetyFilter.isExplicitAdult(certification = "XXX", title = "Explicit Film"))
        assertTrue(ContentSafetyFilter.isExplicitAdult(title = "Uncensored Hentai OVA", genres = listOf("Hentai")))
        assertTrue(ContentSafetyFilter.isExplicitAdult(title = "Adult Erotica", genres = listOf("Erotica")))
    }

    @Test
    fun `ordinary mature rated movies and series are NOT blocked`() {
        assertFalse(
            ContentSafetyFilter.isExplicitAdult(
                adultFlag = false,
                certification = "TV-MA",
                title = "Frisco King",
                overview = "A New Orleans gangster lands in Frisco, Texas.",
                genres = listOf("Crime", "Drama")
            )
        )
        assertFalse(
            ContentSafetyFilter.isExplicitAdult(
                adultFlag = false,
                certification = "R",
                title = "John Wick",
                overview = "An ex-hitman comes out of retirement.",
                genres = listOf("Action", "Thriller")
            )
        )
        assertFalse(
            ContentSafetyFilter.isExplicitAdult(
                adultFlag = null,
                certification = null,
                title = "Missing Rating Movie",
                overview = "A family mystery drama."
            )
        )
    }

    @Test
    fun `filterSubjects removes explicit adult items across pagination and caches`() {
        val list = listOf(
            MovieSubject(id = "1", name = "Home Alone", poster = "p1"),
            MovieSubject(id = "2", name = "Hardcore XXX Special", poster = "p2", genres = listOf("Pornography")),
            MovieSubject(id = "3", name = "Avengers: Doomsday", poster = "p3")
        )
        val filtered = ContentSafetyFilter.filterSubjects(list)
        assertEquals(listOf("1", "3"), filtered.map { it.id })
    }

    @Test
    fun `filterFavorites and filterHistory remove explicit adult entries`() {
        val favs = listOf(
            FavoriteEntity(id = "1", name = "Dune: Part Three", poster = "p1", isTvShow = false),
            FavoriteEntity(id = "2", name = "Hentai Collection", poster = "p2", isTvShow = true)
        )
        val hist = listOf(
            HistoryEntity(id = "1", subjectId = "1", name = "My Demon", poster = "p1", isTvShow = true, season = 1, episode = 1, seeTime = 1000L, totalTime = 2000L),
            HistoryEntity(id = "2", subjectId = "2", name = "Pornhub Documentary XXX", poster = "p2", isTvShow = false, season = 0, episode = 0, seeTime = 500L, totalTime = 1000L)
        )
        assertEquals(listOf("1"), ContentSafetyFilter.filterFavorites(favs).map { it.id })
        assertEquals(listOf("1"), ContentSafetyFilter.filterHistory(hist).map { it.id })
    }
}
