package com.euthopiar.data.diagnostics

import androidx.test.core.app.ApplicationProvider
import com.euthopiar.core.diagnostics.ErrorRateLimiter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramErrorReporterTest {

    private lateinit var queueFile: File

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        queueFile = File(ctx.cacheDir, "test_pending_telegram_reports_${System.nanoTime()}.json")
    }

    @Test
    fun disabledOptInNeverSendsOrQueuesReports() = runTest {
        var calls = 0
        val reporter = TelegramErrorReporter(
            context = ApplicationProvider.getApplicationContext(),
            queueFile = queueFile,
            rateLimiter = ErrorRateLimiter(),
            transport = TelegramErrorReporter.Transport { _, _, _ ->
                calls++
                true
            },
            networkChecker = { true },
            supabaseUrlProvider = { "https://example.supabase.co" },
            anonKeyProvider = { "anon_test_key" }
        )

        assertFalse(reporter.isOptInEnabled)
        val prepared = reporter.prepareRateLimitedReport("Playback Failure", "Test", "1", "Torrentio", "403", "Bearer secret")
        assertEquals(null, prepared)
        assertEquals(0, calls)
        assertEquals(0, reporter.pendingQueueSize())
    }

    @Test
    fun offlineReportQueuesToDiskAndFlushesWhenOnline() = runTest {
        var online = false
        val deliveredBodies = mutableListOf<String>()
        val reporter = TelegramErrorReporter(
            context = ApplicationProvider.getApplicationContext(),
            queueFile = queueFile,
            rateLimiter = ErrorRateLimiter(),
            transport = TelegramErrorReporter.Transport { _, _, body ->
                deliveredBodies.add(body)
                true
            },
            networkChecker = { online },
            supabaseUrlProvider = { "https://example.supabase.co" },
            anonKeyProvider = { "anon_test_key" }
        )
        reporter.isOptInEnabled = true

        val report = reporter.prepareRateLimitedReport(
            errorType = "TMDB API Failure",
            mediaTitle = "Dune",
            mediaId = "438631",
            provider = "discover/movie",
            errorCode = "HTTP_429",
            rawDetails = "apikey=my_tmdb_secret&limit=1"
        )!!
        assertFalse(reporter.deliverOrQueue(report))
        assertEquals(0, deliveredBodies.size)
        assertEquals(1, reporter.pendingQueueSize())

        // Network returns: queued report flushes and redacts secrets
        online = true
        val flushed = reporter.flushPendingReports()
        assertEquals(1, flushed)
        assertEquals(0, reporter.pendingQueueSize())
        assertEquals(1, deliveredBodies.size)
        assertFalse(deliveredBodies[0].contains("my_tmdb_secret"))
        assertTrue(deliveredBodies[0].contains("TMDB API Failure"))
    }
}
