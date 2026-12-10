package com.euthopiar.core.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorReportSanitizerTest {

    @Test
    fun sanitizeRedactsTokensCookiesSignedParamsAndEmails() {
        val raw = "Failed GET https://api.example.com/v1/stream?apikey=secret123&sig=abc999&user=test@mail.com " +
            "Authorization: Bearer super_secret_token_xyz bot12345678:AAH_FakeTelegramSecretToken99"
        val clean = ErrorReportSanitizer.sanitize(raw)

        assertFalse(clean.contains("secret123"))
        assertFalse(clean.contains("abc999"))
        assertFalse(clean.contains("test@mail.com"))
        assertFalse(clean.contains("super_secret_token_xyz"))
        assertFalse(clean.contains("AAH_FakeTelegramSecretToken99"))
        assertTrue(clean.contains("[REDACTED]"))
    }

    @Test
    fun formatTelegramMessageMatchesExactReportTemplate() {
        val report = DiagnosticErrorReport(
            errorType = "Playback Failure",
            mediaTitle = "Inception",
            mediaId = "27205",
            provider = "Torrentio",
            errorCode = "ERROR_CODE_IO_BAD_HTTP_STATUS",
            network = "Wi-Fi",
            appVersion = "2.1.0 (123)",
            androidVersion = "Android 14 (API 34)",
            timeIso = "2026-12-09T12:00:00Z",
            failureDetails = "HTTP 403 on bearer=abc"
        )
        val msg = ErrorReportSanitizer.formatTelegramMessage(report)
        assertTrue(msg.startsWith("MOVIE HUB — ERROR REPORT"))
        assertTrue(msg.contains("Error Type: Playback Failure"))
        assertTrue(msg.contains("Media: Inception"))
        assertTrue(msg.contains("Media ID: 27205"))
        assertTrue(msg.contains("Provider: Torrentio"))
        assertTrue(msg.contains("Error Code: ERROR_CODE_IO_BAD_HTTP_STATUS"))
        assertTrue(msg.contains("Network: Wi-Fi"))
        assertTrue(msg.contains("App Version: 2.1.0 (123)"))
        assertTrue(msg.contains("Android Version: Android 14 (API 34)"))
        assertTrue(msg.contains("Time: 2026-12-09T12:00:00Z"))
        assertTrue(msg.contains("Failure Details:"))
    }

    @Test
    fun rateLimiterGroupsDuplicatesAndRespectsGlobalCap() {
        var now = 1_000_000L
        val limiter = ErrorRateLimiter(
            duplicateCooldownMs = 60_000L,
            globalWindowMs = 300_000L,
            maxReportsPerWindow = 3,
            clockMs = { now }
        )

        val d1 = limiter.evaluate("playback|p1|500|timeout")
        assertTrue(d1 is ErrorRateLimiter.Decision.Allow && d1.groupedCount == 1)

        // Repeated within cooldown should be suppressed
        now += 10_000L
        assertEquals(ErrorRateLimiter.Decision.SuppressedDuplicate, limiter.evaluate("playback|p1|500|timeout"))
        assertEquals(ErrorRateLimiter.Decision.SuppressedDuplicate, limiter.evaluate("playback|p1|500|timeout"))

        // After cooldown expires, report passes with grouped count = 3
        now += 65_000L
        val d2 = limiter.evaluate("playback|p1|500|timeout")
        assertTrue(d2 is ErrorRateLimiter.Decision.Allow && d2.groupedCount == 3)

        // Distinct errors hit global cap of 3
        assertTrue(limiter.evaluate("tmdb|ep1|429|limit") is ErrorRateLimiter.Decision.Allow)
        assertEquals(ErrorRateLimiter.Decision.SuppressedGlobalLimit, limiter.evaluate("tmdb|ep2|500|err"))
    }
}
