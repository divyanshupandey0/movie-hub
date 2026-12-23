package com.appmovie.util

import com.appmovie.data.local.FavoriteEntity
import com.appmovie.data.local.HistoryEntity
import com.appmovie.data.model.CategorySection
import com.appmovie.data.model.MovieSubject

/**
 * Centralized adult/pornographic content exclusion policy.
 * Blocks explicit adult/pornographic titles while preserving ordinary
 * mature-rated (R, TV-MA, 18+) movies and TV series.
 */
object ContentSafetyFilter {

    private val EXPLICIT_CERTIFICATIONS = setOf(
        "XXX", "X-RATED", "ADULT", "ADULT ONLY", "EXPLICIT"
    )

    private val EXPLICIT_GENRES = setOf(
        "erotica", "erotic", "porn", "pornography", "hentai", "adult", "adult video", "jav", "nsfw"
    )

    private val EXPLICIT_KEYWORD_REGEX = Regex(
        """\b(porn|pornography|porno|xxx|hentai|brazzers|xvideos|pornhub|onlyfans|jav\s+uncensored|softcore|hardcore\s+sex)\b""",
        RegexOption.IGNORE_CASE
    )

    fun isExplicitAdult(
        adultFlag: Boolean? = null,
        certification: String? = null,
        title: String? = null,
        overview: String? = null,
        genres: List<String> = emptyList()
    ): Boolean {
        if (adultFlag == true) return true

        val certNorm = certification?.trim()?.uppercase()
        if (!certNorm.isNullOrEmpty() && certNorm in EXPLICIT_CERTIFICATIONS) {
            return true
        }

        if (genres.any { g -> g.trim().lowercase() in EXPLICIT_GENRES }) {
            return true
        }

        val combinedText = buildString {
            if (!title.isNullOrBlank()) append(title).append(' ')
            if (!overview.isNullOrBlank()) append(overview)
        }
        if (combinedText.isNotBlank() && EXPLICIT_KEYWORD_REGEX.containsMatchIn(combinedText)) {
            return true
        }

        return false
    }

    fun isSafeSubject(subject: MovieSubject): Boolean {
        return !isExplicitAdult(
            adultFlag = null,
            certification = null,
            title = subject.name,
            overview = subject.description,
            genres = subject.genres
        )
    }

    fun filterSubjects(items: List<MovieSubject>): List<MovieSubject> {
        if (items.isEmpty()) return items
        return items.filter { isSafeSubject(it) }
    }

    fun filterSections(sections: List<CategorySection>): List<CategorySection> {
        if (sections.isEmpty()) return sections
        return sections.mapNotNull { sec ->
            if (isExplicitAdult(title = sec.title)) return@mapNotNull null
            val safeItems = filterSubjects(sec.items)
            if (sec.items.isNotEmpty() && safeItems.isEmpty()) return@mapNotNull null
            sec.copy(items = safeItems)
        }
    }

    fun filterFavorites(items: List<FavoriteEntity>): List<FavoriteEntity> {
        if (items.isEmpty()) return items
        return items.filter { !isExplicitAdult(title = it.name) }
    }

    fun filterHistory(items: List<HistoryEntity>): List<HistoryEntity> {
        if (items.isEmpty()) return items
        return items.filter { !isExplicitAdult(title = it.name) }
    }
}
