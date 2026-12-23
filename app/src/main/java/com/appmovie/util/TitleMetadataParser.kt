package com.appmovie.util

import com.appmovie.data.model.MovieSubject

data class ParsedTitleMetadata(
    val originalTitle: String,
    val cleanTitle: String,
    val titleLogoUrl: String? = null,
    val language: String? = null,
    val languages: List<String> = emptyList(),
    val quality: String? = null,
    val releaseYear: String? = null,
    val contentType: String = "Movie"
)

object TitleMetadataParser {

    private val KNOWN_QUALITIES = listOf(
        "4K UHD", "4K", "UHD", "2160P", "1080P", "720P", "480P", "360P",
        "HDCAM", "HD-CAM", "CAMRIP", "CAM", "HDTS", "TS", "TC",
        "WEB-DL", "WEBDL", "WEBRIP", "WEB-RIP", "BLURAY", "BLU-RAY", "BDRIP", "BRRIP",
        "HDRIP", "HD-RIP", "DVDRIP", "DVD-RIP", "PRE-DVD", "PREDVD", "HD", "SD"
    )

    private val KNOWN_LANGUAGES = listOf(
        "Dual Audio", "Multi Audio", "Hindi", "English", "Tamil", "Telugu",
        "Malayalam", "Kannada", "Bengali", "Punjabi", "Marathi", "Gujarati",
        "Japanese", "Korean", "Chinese", "Spanish", "French", "German",
        "Italian", "Arabic", "Indonesian", "Russian", "Turkish", "Subbed", "Dubbed",
        "Eng Sub", "ESub", "Hin", "Eng"
    )

    private val BRACKET_TAG_REGEX = Regex("""\[([^\]]+)\]|\(([^)]+)\)""")
    private val YEAR_REGEX = Regex("""^(19\d{2}|20\d{2})$""")

    fun parse(subject: MovieSubject, logoUrl: String? = null): ParsedTitleMetadata {
        return parseRaw(
            rawTitle = subject.name,
            isTvShow = subject.isTvShow,
            year = subject.year,
            dubs = subject.dubs,
            logoUrl = logoUrl
        )
    }

    fun parseRaw(
        rawTitle: String,
        isTvShow: Boolean = false,
        year: String? = null,
        dubs: List<String> = emptyList(),
        logoUrl: String? = null
    ): ParsedTitleMetadata {
        val original = rawTitle.trim()
        val foundLanguages = linkedSetOf<String>()
        var foundQuality: String? = null
        var foundYear: String? = year?.trim()?.takeIf { it.isNotBlank() && it != "Not available" }

        val cleaned = BRACKET_TAG_REGEX.replace(original) { match ->
            val inner = (match.groupValues[1].ifEmpty { match.groupValues[2] }).trim()
            if (inner.isEmpty()) return@replace match.value

            val tokens = inner.split(Regex("""[,/+|•&]+|\s+-\s+"""))
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            var consumedAnyMetadata = false
            for (token in tokens) {
                if (YEAR_REGEX.matches(token)) {
                    if (foundYear == null) foundYear = token
                    consumedAnyMetadata = true
                    continue
                }
                val matchedQuality = KNOWN_QUALITIES.firstOrNull { it.equals(token, ignoreCase = true) }
                if (matchedQuality != null) {
                    if (foundQuality == null) foundQuality = normalizeQuality(matchedQuality)
                    consumedAnyMetadata = true
                    continue
                }
                val matchedLang = KNOWN_LANGUAGES.firstOrNull { it.equals(token, ignoreCase = true) }
                if (matchedLang != null) {
                    foundLanguages.add(normalizeLanguage(matchedLang))
                    consumedAnyMetadata = true
                    continue
                }
                // Handle compound phrases like "Hindi Dubbed" or "Hindi CAM"
                val words = token.split(Regex("""\s+"""))
                var wordMatched = false
                for (w in words) {
                    val q = KNOWN_QUALITIES.firstOrNull { it.equals(w, ignoreCase = true) }
                    if (q != null) {
                        if (foundQuality == null) foundQuality = normalizeQuality(q)
                        wordMatched = true
                    }
                    val l = KNOWN_LANGUAGES.firstOrNull { it.equals(w, ignoreCase = true) }
                    if (l != null) {
                        foundLanguages.add(normalizeLanguage(l))
                        wordMatched = true
                    }
                }
                if (wordMatched) {
                    consumedAnyMetadata = true
                }
            }

            if (consumedAnyMetadata) "" else match.value
        }.replace(Regex("""\s{2,}"""), " ")
            .trim()
            .trimEnd('-', '|', '•', ':')
            .trim()

        if (foundLanguages.isEmpty() && dubs.isNotEmpty()) {
            dubs.forEach { d ->
                val trimmed = d.trim()
                if (trimmed.isNotEmpty() && !trimmed.equals("Not available", ignoreCase = true)) {
                    foundLanguages.add(trimmed)
                }
            }
        }

        val finalCleanTitle = cleaned.ifBlank { original }
        val langList = foundLanguages.toList()

        return ParsedTitleMetadata(
            originalTitle = original,
            cleanTitle = finalCleanTitle,
            titleLogoUrl = logoUrl?.takeIf { it.isNotBlank() },
            language = langList.takeIf { it.isNotEmpty() }?.joinToString(" • "),
            languages = langList,
            quality = foundQuality,
            releaseYear = foundYear,
            contentType = if (isTvShow) "Series" else "Movie"
        )
    }

    private fun normalizeQuality(raw: String): String {
        return when (raw.uppercase()) {
            "2160P", "4K UHD" -> "4K"
            "1080P" -> "1080p"
            "720P" -> "720p"
            "480P" -> "480p"
            "360P" -> "360p"
            "CAMRIP", "CAM" -> "CAM"
            "HD-CAM", "HDCAM" -> "HDCAM"
            "WEBDL", "WEB-DL" -> "WEB-DL"
            "WEB-RIP", "WEBRIP" -> "WEBRIP"
            "BLU-RAY", "BLURAY" -> "BluRay"
            "HD-RIP", "HDRIP" -> "HDRip"
            "DVD-RIP", "DVDRIP" -> "DVDRip"
            "PREDVD", "PRE-DVD" -> "PreDVD"
            else -> raw.uppercase()
        }
    }

    private fun normalizeLanguage(raw: String): String {
        return when (raw.lowercase()) {
            "hin" -> "Hindi"
            "eng" -> "English"
            "esub", "eng sub" -> "Eng Sub"
            else -> raw.split(" ").joinToString(" ") { part ->
                part.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
        }
    }
}
