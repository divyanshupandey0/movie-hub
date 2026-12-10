package com.euthopiar.core.diagnostics

import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class DiagnosticErrorReport(
    val errorType: String,
    val mediaTitle: String = "N/A",
    val mediaId: String = "N/A",
    val provider: String = "N/A",
    val errorCode: String = "UNKNOWN",
    val network: String = "Unknown",
    val appVersion: String = "Unknown",
    val androidVersion: String = "Unknown",
    val timeIso: String,
    val failureDetails: String,
    val groupedCount: Int = 1,
    val fingerprint: String = ""
)

object ErrorReportSanitizer {
    private val bearerRegex = Regex("""(?i)Bearer\s+[A-Za-z0-9._~+/-]+=*""")
    private val jwtRegex = Regex("""eyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{6,}""")
    private val telegramTokenRegex = Regex("""\bbot\d{6,12}:[A-Za-z0-9_-]{20,}\b""")
    private val secretParamRegex = Regex(
        """(?i)(^|[?&;,\s])(api[_-]?key|apikey|token|access_token|refresh_token|authorization|cookie|set-cookie|password|secret|x-amz-signature|x-amz-credential|x-amz-security-token|sig|signature|exp|expires|expire)=([^&\s;,\)]+)"""
    )
    private val emailRegex = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val headerLineSecretRegex = Regex("""(?im)^((?:Authorization|Cookie|Set-Cookie|apikey|X-Api-Key)\s*:\s*)(.+)$""")
    private val numberNormRegex = Regex("""\b\d{4,}\b""")
    private val signedUrlRegex = Regex("""https?://[^\s\)]+\?[^\s\)]+""")

    fun sanitize(raw: String?, maxLength: Int = 1200): String {
        if (raw.isNullOrBlank()) return "None"
        var clean = raw.trim()
        clean = bearerRegex.replace(clean, "Bearer [REDACTED]")
        clean = jwtRegex.replace(clean, "[JWT_REDACTED]")
        clean = telegramTokenRegex.replace(clean, "bot[REDACTED]")
        clean = headerLineSecretRegex.replace(clean) { m -> "${m.groupValues[1]}[REDACTED]" }
        clean = secretParamRegex.replace(clean) { m -> "${m.groupValues[1]}${m.groupValues[2]}=[REDACTED]" }
        clean = emailRegex.replace(clean, "[EMAIL_REDACTED]")
        return clean.take(maxLength)
    }

    fun buildFingerprint(
        errorType: String,
        provider: String,
        errorCode: String,
        sanitizedDetails: String
    ): String {
        val normDetails = numberNormRegex.replace(
            signedUrlRegex.replace(sanitizedDetails, "<URL>"),
            "<N>"
        ).take(120)
        return listOf(
            errorType.trim().lowercase(),
            provider.trim().lowercase(),
            errorCode.trim().lowercase(),
            normDetails.lowercase()
        ).joinToString("|")
    }

    fun formatTelegramMessage(report: DiagnosticErrorReport): String {
        val sb = StringBuilder()
        sb.appendLine("MOVIE HUB — ERROR REPORT")
        sb.appendLine()
        sb.appendLine("Error Type: ${sanitize(report.errorType, 120)}")
        sb.appendLine("Media: ${sanitize(report.mediaTitle, 160)}")
        sb.appendLine("Media ID: ${sanitize(report.mediaId, 80)}")
        sb.appendLine("Provider: ${sanitize(report.provider, 120)}")
        sb.appendLine("Error Code: ${sanitize(report.errorCode, 80)}")
        sb.appendLine("Network: ${sanitize(report.network, 80)}")
        sb.appendLine("App Version: ${sanitize(report.appVersion, 60)}")
        sb.appendLine("Android Version: ${sanitize(report.androidVersion, 60)}")
        sb.appendLine("Time: ${sanitize(report.timeIso, 60)}")
        sb.append("Failure Details: ${sanitize(report.failureDetails, 1000)}")
        if (report.groupedCount > 1) {
            sb.appendLine()
            sb.append("Occurrences: ${report.groupedCount}")
        }
        return sb.toString()
    }
}

/**
 * Duplicate error grouping and global rate limiter for Telegram diagnostic reports.
 * - Identical fingerprints are grouped within [duplicateCooldownMs] (default 10 min) so
 *   repeated errors do not flood the Telegram group.
 * - At most [maxReportsPerWindow] reports can pass within [globalWindowMs] (default 20/hr).
 */
class ErrorRateLimiter(
    private val duplicateCooldownMs: Long = 10 * 60 * 1000L,
    private val globalWindowMs: Long = 60 * 60 * 1000L,
    private val maxReportsPerWindow: Int = 20,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private data class Bucket(var lastSentMs: Long, var suppressedCount: Int = 0)

    private val buckets = ConcurrentHashMap<String, Bucket>()
    private val globalTimestamps = ArrayDeque<Long>()

    sealed interface Decision {
        data class Allow(val groupedCount: Int) : Decision
        data object SuppressedDuplicate : Decision
        data object SuppressedGlobalLimit : Decision
    }

    @Synchronized
    fun evaluate(fingerprint: String): Decision {
        val now = clockMs()
        while (globalTimestamps.isNotEmpty() && now - globalTimestamps.first() > globalWindowMs) {
            globalTimestamps.removeFirst()
        }

        val existing = buckets[fingerprint]
        if (existing != null && now - existing.lastSentMs < duplicateCooldownMs) {
            existing.suppressedCount++
            return Decision.SuppressedDuplicate
        }

        if (globalTimestamps.size >= maxReportsPerWindow) {
            return Decision.SuppressedGlobalLimit
        }

        val totalCount = 1 + (existing?.suppressedCount ?: 0)
        buckets[fingerprint] = Bucket(lastSentMs = now, suppressedCount = 0)
        globalTimestamps.addLast(now)
        return Decision.Allow(groupedCount = totalCount)
    }

    @Synchronized
    fun clear() {
        buckets.clear()
        globalTimestamps.clear()
    }
}
