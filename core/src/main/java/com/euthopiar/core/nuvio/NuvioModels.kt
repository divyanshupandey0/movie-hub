package com.euthopiar.core.nuvio

import com.euthopiar.core.js.StringListFlexibleSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NuvioManifest(
    val name: String = "All-in-One-Nuvio",
    val version: String = "1.0.0",
    val scrapers: List<NuvioScraperMeta> = emptyList()
)

@Serializable
data class NuvioScraperMeta(
    val id: String = "",
    val name: String = "",
    val description: String? = null,
    val version: String = "1.0.0",
    val author: String? = null,
    @Serializable(with = StringListFlexibleSerializer::class)
    @SerialName("supportedTypes")
    val supportedTypes: List<String> = listOf("movie", "tv"),
    val filename: String = "",
    val enabled: Boolean = true,
    val hasSettings: Boolean = false,
    val logo: String? = null,
    @Serializable(with = StringListFlexibleSerializer::class)
    @SerialName("contentLanguage")
    val contentLanguage: List<String> = emptyList(),
    @Serializable(with = StringListFlexibleSerializer::class)
    val formats: List<String> = emptyList()
) {
    fun supportsType(type: String): Boolean {
        val canonical = type.lowercase().trim()
        return supportedTypes.any { st ->
            st.equals(canonical, ignoreCase = true) ||
            (canonical == "movies" && st.equals("movie", ignoreCase = true)) ||
            (canonical == "movie" && st.equals("movies", ignoreCase = true)) ||
            (canonical == "series" && (st.equals("tv", ignoreCase = true) || st.equals("series", ignoreCase = true))) ||
            (canonical == "tv" && (st.equals("series", ignoreCase = true) || st.equals("tv", ignoreCase = true))) ||
            (canonical == "anime" && (st.equals("anime", ignoreCase = true) || st.equals("tv", ignoreCase = true) || st.equals("movie", ignoreCase = true)))
        }
    }

    val isHindiSupported: Boolean
        get() = contentLanguage.any { it.equals("hi", ignoreCase = true) || it.equals("hin", ignoreCase = true) || it.equals("hindi", ignoreCase = true) }
}

enum class NuvioScraperStatus {
    REGISTERED,
    COMPATIBLE,
    EXTRACTING,
    SUCCESS,
    NO_RESULTS,
    ERROR,
    DISABLED,
    UNSUPPORTED
}

@Serializable
data class NuvioDiagnostics(
    val scraperId: String,
    val name: String,
    val status: NuvioScraperStatus = NuvioScraperStatus.REGISTERED,
    val requestStatus: String = "Manifest Loaded",
    val requestCount: Int = 0,
    val actualSourceCount: Int = 0,
    val playableSourceCount: Int = 0,
    val responseTimeMs: Long = 0L,
    val errorMessage: String? = null,
    val lastUpdated: Long = System.currentTimeMillis(),
    val supportedLanguages: List<String> = emptyList(),
    val supportedFormats: List<String> = emptyList(),
    val supportedTypes: List<String> = listOf("movie", "tv")
)

@Serializable
data class NuvioProviderConfig(
    val isEnabled: Boolean = true,
    val disabledScraperIds: Set<String> = emptySet(),
    val lastManifestRefresh: Long = 0L
)
