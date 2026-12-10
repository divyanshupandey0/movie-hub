package com.euthopiar.data.diagnostics

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import com.euthopiar.core.BuildConfig
import com.euthopiar.core.diagnostics.DiagnosticErrorReport
import com.euthopiar.core.diagnostics.ErrorRateLimiter
import com.euthopiar.core.diagnostics.ErrorReportSanitizer
import com.euthopiar.core.network.DohDns
import com.euthopiar.core.streams.StreamsRepository
import com.euthopiar.core.sync.supabase.SupabaseRestClient
import com.euthopiar.core.util.TmdbBridge
import com.euthopiar.data.auth.FirebaseAuthManager
import com.euthopiar.data.preferences.PreferencesRepository
import com.euthopiar.ui.player.PlayerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Privacy-safe, opt-in diagnostic reporter that delivers sanitized failure reports to
 * Movie Hub's Supabase Edge Function (`telegram-error-report`), which holds the
 * server-side `TELEGRAM_BOT_TOKEN` & `TELEGRAM_CHAT_ID` secrets.
 *
 * Guarantees:
 * - Zero Telegram secrets embedded in the APK.
 * - Strict user opt-in via PreferencesRepository (`diagnosticErrorReportingEnabled`, default false).
 * - Automatic duplicate grouping and hourly rate limiting.
 * - Offline disk queue flushed automatically when network returns.
 * - Never throws or blocks UI threads.
 */
class TelegramErrorReporter internal constructor(
    private val context: Context,
    private val queueFile: File,
    private val rateLimiter: ErrorRateLimiter = ErrorRateLimiter(),
    private val transport: Transport = DefaultOkHttpTransport(),
    private val networkChecker: () -> Boolean = { checkNetworkConnected(context) },
    private val supabaseUrlProvider: () -> String = { BuildConfig.SUPABASE_URL },
    private val anonKeyProvider: () -> String = { BuildConfig.SUPABASE_ANON_KEY },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    fun interface Transport {
        fun post(endpointUrl: String, anonKey: String, jsonBody: String): Boolean
    }

    private val queueMutex = Mutex()
    private val fileLock = Any()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Volatile
    var isOptInEnabled: Boolean = false
        internal set

    @Volatile
    private var installed: Boolean = false

    fun installHooksAndObserve(preferencesRepository: PreferencesRepository) {
        if (installed) return
        installed = true

        // 1. Observe opt-in preference reactively (always starts false unless opted in)
        scope.launch {
            runCatching {
                preferencesRepository.diagnosticErrorReportingEnabled.collect { enabled ->
                    isOptInEnabled = enabled
                    if (enabled) {
                        flushPendingReportsAsync()
                    }
                }
            }
        }

        // 2. Wire module telemetry callbacks
        TmdbBridge.onTmdbFailure = { errorCode, endpoint, details ->
            report(
                errorType = "TMDB API Failure",
                mediaTitle = "N/A",
                mediaId = "N/A",
                provider = endpoint.substringAfter("/3/", "TMDB"),
                errorCode = errorCode,
                rawDetails = "$endpoint -> $details"
            )
        }

        StreamsRepository.onSourceFailure = { _, providerName, contentKey, reason, url ->
            val mediaId = contentKey.split("::").getOrNull(1)?.ifBlank { "N/A" } ?: "N/A"
            val errorType = when {
                reason.contains("timeout", ignoreCase = true) -> "Source Connection Timeout"
                reason.contains("manifest", ignoreCase = true) || reason.contains("HTML", ignoreCase = true) -> "Invalid Media Response"
                else -> "Source Connection Failure"
            }
            report(
                errorType = errorType,
                mediaTitle = "N/A",
                mediaId = mediaId,
                provider = providerName,
                errorCode = reason.take(60),
                rawDetails = if (url != null) "$reason [$url]" else reason
            )
        }

        PlayerViewModel.onPlaybackFailure = { errorType, mediaTitle, mediaId, provider, errorCode, details ->
            report(
                errorType = errorType,
                mediaTitle = mediaTitle,
                mediaId = mediaId.ifBlank { "N/A" },
                provider = provider,
                errorCode = errorCode,
                rawDetails = details
            )
        }

        FirebaseAuthManager.onAuthFailure = { stage, errorCode, details ->
            report(
                errorType = "Authentication Error",
                mediaTitle = "N/A",
                mediaId = "N/A",
                provider = stage,
                errorCode = errorCode,
                rawDetails = details
            )
        }

        SupabaseRestClient.onBackendError = { operation, statusCode, details ->
            report(
                errorType = "Backend / Sync Error",
                mediaTitle = "N/A",
                mediaId = "N/A",
                provider = operation,
                errorCode = "HTTP_$statusCode",
                rawDetails = details
            )
        }

        // 3. Install uncaught crash handler safely preserving existing handler
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                if (isOptInEnabled) {
                    val stackPreview = throwable.stackTraceToString().take(900)
                    queueSynchronously(
                        buildReport(
                            errorType = "Application Crash",
                            mediaTitle = "N/A",
                            mediaId = "N/A",
                            provider = "Thread:${thread.name}",
                            errorCode = throwable::class.java.simpleName,
                            rawDetails = "${throwable.message ?: "Uncaught exception"}\n$stackPreview",
                            groupedCount = 1
                        )
                    )
                }
            } catch (_: Throwable) {
                // Never break crash propagation
            } finally {
                prevHandler?.uncaughtException(thread, throwable)
            }
        }

        // 4. Flush pending offline reports when connectivity returns
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm?.registerNetworkCallback(req, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (isOptInEnabled) {
                        flushPendingReportsAsync()
                    }
                }
            })
        }
    }

    fun report(
        errorType: String,
        mediaTitle: String = "N/A",
        mediaId: String = "N/A",
        provider: String = "N/A",
        errorCode: String = "UNKNOWN",
        rawDetails: String? = null
    ) {
        if (!isOptInEnabled) return
        val report = prepareRateLimitedReport(
            errorType = errorType,
            mediaTitle = mediaTitle,
            mediaId = mediaId,
            provider = provider,
            errorCode = errorCode,
            rawDetails = rawDetails
        ) ?: return

        scope.launch {
            deliverOrQueue(report)
        }
    }

    internal fun prepareRateLimitedReport(
        errorType: String,
        mediaTitle: String = "N/A",
        mediaId: String = "N/A",
        provider: String = "N/A",
        errorCode: String = "UNKNOWN",
        rawDetails: String? = null
    ): DiagnosticErrorReport? {
        if (!isOptInEnabled) return null
        val sanitizedDetails = ErrorReportSanitizer.sanitize(rawDetails)
        val fingerprint = ErrorReportSanitizer.buildFingerprint(errorType, provider, errorCode, sanitizedDetails)
        val decision = rateLimiter.evaluate(fingerprint)
        val groupedCount = when (decision) {
            is ErrorRateLimiter.Decision.Allow -> decision.groupedCount
            ErrorRateLimiter.Decision.SuppressedDuplicate,
            ErrorRateLimiter.Decision.SuppressedGlobalLimit -> return null
        }
        return buildReport(
            errorType = errorType,
            mediaTitle = mediaTitle,
            mediaId = mediaId,
            provider = provider,
            errorCode = errorCode,
            rawDetails = sanitizedDetails,
            groupedCount = groupedCount,
            fingerprint = fingerprint
        )
    }

    internal suspend fun deliverOrQueue(report: DiagnosticErrorReport): Boolean = queueMutex.withLock {
        val baseUrl = supabaseUrlProvider().trimEnd('/')
        val anonKey = anonKeyProvider().trim()
        if (baseUrl.isBlank() || anonKey.isBlank()) {
            appendToDiskQueueLocked(report)
            return@withLock false
        }

        if (!networkChecker()) {
            appendToDiskQueueLocked(report)
            return@withLock false
        }

        val sent = runCatching {
            val payload = json.encodeToString(report)
            transport.post("$baseUrl/functions/v1/telegram-error-report", anonKey, payload)
        }.getOrDefault(false)

        if (!sent) {
            appendToDiskQueueLocked(report)
            return@withLock false
        }
        true
    }

    fun flushPendingReportsAsync() {
        scope.launch {
            flushPendingReports()
        }
    }

    internal suspend fun flushPendingReports(): Int = queueMutex.withLock {
        if (!isOptInEnabled || !networkChecker()) return@withLock 0
        val baseUrl = supabaseUrlProvider().trimEnd('/')
        val anonKey = anonKeyProvider().trim()
        if (baseUrl.isBlank() || anonKey.isBlank()) return@withLock 0

        val pending = readDiskQueueLocked()
        if (pending.isEmpty()) return@withLock 0

        var deliveredCount = 0
        val remaining = mutableListOf<DiagnosticErrorReport>()
        var stoppedDueToFailure = false

        for (item in pending) {
            if (stoppedDueToFailure) {
                remaining.add(item)
                continue
            }
            val ok = runCatching {
                val payload = json.encodeToString(item)
                transport.post("$baseUrl/functions/v1/telegram-error-report", anonKey, payload)
            }.getOrDefault(false)
            if (ok) {
                deliveredCount++
            } else {
                remaining.add(item)
                stoppedDueToFailure = true
            }
        }
        writeDiskQueueLocked(remaining)
        deliveredCount
    }

    internal fun pendingQueueSize(): Int = readDiskQueueLocked().size

    private fun queueSynchronously(report: DiagnosticErrorReport) {
        appendToDiskQueueLocked(report)
    }

    private fun readDiskQueueLocked(): List<DiagnosticErrorReport> = synchronized(fileLock) {
        if (!queueFile.exists()) return emptyList()
        return runCatching {
            val raw = queueFile.readText()
            if (raw.isBlank()) emptyList() else json.decodeFromString<List<DiagnosticErrorReport>>(raw)
        }.getOrDefault(emptyList())
    }

    private fun writeDiskQueueLocked(items: List<DiagnosticErrorReport>) = synchronized(fileLock) {
        runCatching {
            if (items.isEmpty()) {
                if (queueFile.exists()) queueFile.delete()
            } else {
                queueFile.parentFile?.mkdirs()
                queueFile.writeText(json.encodeToString(items.takeLast(MAX_QUEUE_SIZE)))
            }
        }
    }

    private fun appendToDiskQueueLocked(report: DiagnosticErrorReport) = synchronized(fileLock) {
        val current = readDiskQueueLocked().toMutableList()
        current.add(report)
        writeDiskQueueLocked(current)
    }

    private fun buildReport(
        errorType: String,
        mediaTitle: String,
        mediaId: String,
        provider: String,
        errorCode: String,
        rawDetails: String,
        groupedCount: Int,
        fingerprint: String = ErrorReportSanitizer.buildFingerprint(errorType, provider, errorCode, rawDetails)
    ): DiagnosticErrorReport {
        return DiagnosticErrorReport(
            errorType = ErrorReportSanitizer.sanitize(errorType, 120),
            mediaTitle = ErrorReportSanitizer.sanitize(mediaTitle.ifBlank { "N/A" }, 160),
            mediaId = ErrorReportSanitizer.sanitize(mediaId.ifBlank { "N/A" }, 80),
            provider = ErrorReportSanitizer.sanitize(provider.ifBlank { "N/A" }, 120),
            errorCode = ErrorReportSanitizer.sanitize(errorCode.ifBlank { "UNKNOWN" }, 80),
            network = currentNetworkLabel(context),
            appVersion = resolveAppVersion(context),
            androidVersion = "Android ${Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT} (API ${Build.VERSION.SDK_INT})",
            timeIso = Instant.now().toString(),
            failureDetails = ErrorReportSanitizer.sanitize(rawDetails, 1000),
            groupedCount = groupedCount,
            fingerprint = fingerprint
        )
    }

    private class DefaultOkHttpTransport : Transport {
        private val client: OkHttpClient by lazy {
            DohDns.sharedBaseClient.newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .build()
        }

        override fun post(endpointUrl: String, anonKey: String, jsonBody: String): Boolean {
            val req = Request.Builder()
                .url(endpointUrl)
                .header("apikey", anonKey)
                .header("Authorization", "Bearer $anonKey")
                .header("Content-Type", "application/json")
                .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            return client.newCall(req).execute().use { resp -> resp.isSuccessful }
        }
    }

    companion object {
        private const val MAX_QUEUE_SIZE = 25

        @Volatile
        private var instance: TelegramErrorReporter? = null

        fun getInstance(context: Context): TelegramErrorReporter {
            return instance ?: synchronized(this) {
                instance ?: TelegramErrorReporter(
                    context = context.applicationContext,
                    queueFile = File(context.applicationContext.filesDir, "pending_telegram_reports.json")
                ).also { instance = it }
            }
        }

        fun install(context: Context) {
            val prefs = PreferencesRepository.getInstance(context)
            getInstance(context).installHooksAndObserve(prefs)
        }

        private fun resolveAppVersion(context: Context): String {
            return try {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
                "${info.versionName ?: "unknown"} ($code)"
            } catch (_: PackageManager.NameNotFoundException) {
                "unknown"
            } catch (_: Throwable) {
                "unknown"
            }
        }

        private fun checkNetworkConnected(context: Context): Boolean {
            return try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
                val active = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(active) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } catch (_: Throwable) {
                true
            }
        }

        private fun currentNetworkLabel(context: Context): String {
            return try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return "Unknown"
                val active = cm.activeNetwork ?: return "Offline"
                val caps = cm.getNetworkCapabilities(active) ?: return "Offline"
                when {
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular / Mobile Data"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                    else -> "Connected"
                }
            } catch (_: Throwable) {
                "Unknown"
            }
        }
    }
}
