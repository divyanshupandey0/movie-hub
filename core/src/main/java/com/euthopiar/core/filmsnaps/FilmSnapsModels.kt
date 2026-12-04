package com.euthopiar.core.filmsnaps

import kotlinx.serialization.Serializable

/**
 * 6 Explicit Provider Audit Statuses required for FilmSnaps Compatibility Audit.
 */
@Serializable
enum class FilmSnapsAuditStatus(val title: String) {
    COMPATIBLE("Compatible"),
    PARTIALLY_COMPATIBLE("Partially compatible"),
    UNAVAILABLE("Unavailable"),
    REQUIRES_CREDENTIALS("Requires credentials"),
    NOT_AUTHORIZED("Not authorized for integration"),
    CONFIGURATION_ONLY_MISSING_IMPLEMENTATION("Configuration only — implementation missing")
}

/**
 * Detailed 10-point audit specification for each FilmSnaps provider.
 */
@Serializable
data class FilmSnapsProviderAuditInfo(
    val id: String,
    val name: String,
    val displayName: String,
    val baseUrl: String,
    val status: FilmSnapsAuditStatus,
    val implementationFound: Boolean,
    val apiAvailability: String,
    val movieSupport: Boolean,
    val tvSupport: Boolean,
    val hindiAudioSupported: Boolean,
    val subtitleSupport: Boolean,
    val playerCompatibility: String,
    val requiredDependencies: List<String>,
    val licensingStatus: String,
    val integrationFeasibility: String,
    val technicalNotes: String,
    var isEnabled: Boolean = false,
    var healthLatencyMs: Long = 0L,
    var isHealthy: Boolean = false,
    var lastCheckedMs: Long = 0L
)
