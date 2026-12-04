package com.euthopiar.core.filmsnaps

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.euthopiar.core.network.DohDns
import com.euthopiar.core.provider.StreamingSourceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Modular Provider Manager for FilmSnaps Provider Integration and Audit Tracking.
 *
 * Implements:
 * 1. Comprehensive tracking and status reporting for all 20 audited FilmSnaps providers.
 * 2. Dynamic Enable/Disable toggles persisted via SharedPreferences across app restarts.
 * 3. Health status probing and latency estimation with fast-fail timeouts.
 * 4. Automatic synchronization of verified direct stream providers with StreamingSourceManager.
 */
class FilmSnapsProviderManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "FilmSnapsManager"
        private const val PREFS_NAME = "filmsnaps_providers_pref"

        @Volatile
        private var instance: FilmSnapsProviderManager? = null

        fun getInstance(context: Context? = null): FilmSnapsProviderManager {
            return instance ?: synchronized(this) {
                instance ?: FilmSnapsProviderManager(context!!.applicationContext).also { instance = it }
            }
        }

        fun getInstanceOrNull(): FilmSnapsProviderManager? = instance
    }

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pingClient = DohDns.metadataClient.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    // Working compatible direct providers
    val penguProvider = FilmSnapsPenguProvider(context)
    val way2MoviesProvider = FilmSnapsWay2MoviesProvider(context)

    // 20 Audited Providers Dictionary
    private val auditedProvidersList = listOf(
        FilmSnapsProviderAuditInfo(
            id = "nxsha",
            name = "NXsha",
            displayName = "Source 1",
            baseUrl = "https://web.nxsha.app",
            status = FilmSnapsAuditStatus.PARTIALLY_COMPATIBLE,
            implementationFound = true,
            apiAvailability = "HTTP 200 (Embed HTML)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = true,
            subtitleSupport = true,
            playerCompatibility = "WebView Embed Only (Encrypted JS/Wasm Stream)",
            requiredDependencies = listOf("WebView", "Cosmetic CSS Adblock"),
            licensingStatus = "Third-party scraper embed (Unlicensed)",
            integrationFeasibility = "Compatible as WebView embed; incompatible with direct Media3/ExoPlayer stream extraction",
            technicalNotes = "Supports &lang=hi query. Serves obfuscated client-side React webview player. Web page is reachable (HTTP 200), but raw media stream is not exposed for direct ExoPlayer playback."
        ),
        FilmSnapsProviderAuditInfo(
            id = "peachify",
            name = "Peachify",
            displayName = "Source 2",
            baseUrl = "https://peachify.top/embed",
            status = FilmSnapsAuditStatus.UNAVAILABLE,
            implementationFound = true,
            apiAvailability = "HTTP 523 (Cloudflare Origin Unreachable)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = true,
            subtitleSupport = true,
            playerCompatibility = "Incompatible (Upstream Host Offline)",
            requiredDependencies = listOf("Cloudflare Turnstile Bypass", "WebView"),
            licensingStatus = "Third-party streaming mirror (Unlicensed)",
            integrationFeasibility = "Unavailable until upstream restores server connectivity",
            technicalNotes = "Configured for ?dub=Hi. Upstream server eat-peach.sbs is unreachable (Cloudflare error 523)."
        ),
        FilmSnapsProviderAuditInfo(
            id = "screenscape",
            name = "ScreenScape",
            displayName = "Source 3",
            baseUrl = "https://screenscape.me/embed",
            status = FilmSnapsAuditStatus.PARTIALLY_COMPATIBLE,
            implementationFound = true,
            apiAvailability = "HTTP 200 (Embed HTML)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = true,
            playerCompatibility = "WebView Embed Only with Synthetic Intercepts",
            requiredDependencies = listOf("WebView", "Synthetic API Intercept (/api/ads/cycles)", "CSS Grooming"),
            licensingStatus = "Third-party streaming aggregator (Unlicensed)",
            integrationFeasibility = "Embed compatible with ad-cycle bypass; incompatible with direct Media3 stream extraction",
            technicalNotes = "Forces ads cycle API and Telegram redirects unless intercepted by mobile WebView. Web host returns HTTP 200, but raw stream URL is not accessible to ExoPlayer."
        ),
        FilmSnapsProviderAuditInfo(
            id = "nhdapi",
            name = "NHD API",
            displayName = "Source 4",
            baseUrl = "https://nhdapi.com",
            status = FilmSnapsAuditStatus.CONFIGURATION_ONLY_MISSING_IMPLEMENTATION,
            implementationFound = false,
            apiAvailability = "HTTP 307 (Redirects to player.brandgrowth.to ad gateway)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = true,
            subtitleSupport = false,
            playerCompatibility = "Incompatible (Ad Gateway Redirect)",
            requiredDependencies = listOf("WebView", "Ad-gate filter"),
            licensingStatus = "Commercial Ad Redirect (Unlicensed)",
            integrationFeasibility = "Disabled in FilmSnaps repo (enabled: false); redirects away to monetization ad gate",
            technicalNotes = "No real direct media extraction implementation; redirects to brandgrowth.to advertising network."
        ),
        FilmSnapsProviderAuditInfo(
            id = "zxcstream",
            name = "ZXCStream",
            displayName = "Source 5",
            baseUrl = "https://zxcstream.xyz",
            status = FilmSnapsAuditStatus.UNAVAILABLE,
            implementationFound = true,
            apiAvailability = "DNS NXDOMAIN (getaddrinfo ENOTFOUND)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = true,
            subtitleSupport = false,
            playerCompatibility = "Incompatible (Domain Dead / Expired)",
            requiredDependencies = listOf("N/A"),
            licensingStatus = "N/A",
            integrationFeasibility = "Unavailable (Domain offline)",
            technicalNotes = "Marked enabled: false in FilmSnaps. Domain zxcstream.xyz has expired and does not resolve in DNS."
        ),
        FilmSnapsProviderAuditInfo(
            id = "cinemaos",
            name = "CinemaOS",
            displayName = "CinemaOS",
            baseUrl = "https://cinemaos.live",
            status = FilmSnapsAuditStatus.UNAVAILABLE,
            implementationFound = true,
            apiAvailability = "HTTP Request Timeout (Server Unresponsive)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = true,
            playerCompatibility = "Incompatible (Server Dead)",
            requiredDependencies = listOf("WebView"),
            licensingStatus = "Third-party streaming mirror (Unlicensed)",
            integrationFeasibility = "Unavailable due to server non-responsiveness",
            technicalNotes = "CinemaOS servers are non-responsive across multiple regions (connection timed out)."
        ),
        FilmSnapsProviderAuditInfo(
            id = "vidnest",
            name = "VidNest",
            displayName = "Source 14",
            baseUrl = "https://vidnest.fun",
            status = FilmSnapsAuditStatus.PARTIALLY_COMPATIBLE,
            implementationFound = true,
            apiAvailability = "HTTP 200 (Embed HTML)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = true,
            playerCompatibility = "WebView Embed Only (wyzie/vdrk packer)",
            requiredDependencies = listOf("WebView", "postMessage progress bridge"),
            licensingStatus = "Third-party streaming embed (Unlicensed)",
            integrationFeasibility = "Embed compatible; direct stream requires decrypting wyzie.io iframe handshake",
            technicalNotes = "Supports postMessage progress and ?startAt= resume parameter. Host responds with HTTP 200 embed player."
        ),
        FilmSnapsProviderAuditInfo(
            id = "chillflix",
            name = "ChillFlix",
            displayName = "Source 18",
            baseUrl = "https://www.chillflix.lol/embed",
            status = FilmSnapsAuditStatus.PARTIALLY_COMPATIBLE,
            implementationFound = true,
            apiAvailability = "HTTP 200 (Embed HTML)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = true,
            playerCompatibility = "WebView Embed Only",
            requiredDependencies = listOf("WebView", "allow-scripts allow-same-origin sandbox"),
            licensingStatus = "Third-party streaming embed (Unlicensed)",
            integrationFeasibility = "Partially compatible as WebView embed (slow loading, original audio only)",
            technicalNotes = "Disabled by default in FilmSnaps registry. Emits no playback events. Host is online (HTTP 200) for embed display."
        ),
        FilmSnapsProviderAuditInfo(
            id = "toustream",
            name = "TouStream",
            displayName = "Source 20",
            baseUrl = "https://toustream.xyz",
            status = FilmSnapsAuditStatus.PARTIALLY_COMPATIBLE,
            implementationFound = true,
            apiAvailability = "HTTP 200 (Embed HTML)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = true,
            playerCompatibility = "WebView Embed Only (French/Original Audio)",
            requiredDependencies = listOf("WebView"),
            licensingStatus = "Third-party streaming embed (Unlicensed)",
            integrationFeasibility = "Partially compatible as embed; disabled by default in FilmSnaps",
            technicalNotes = "French language primary. Incompatible with direct ExoPlayer stream extractor."
        ),
        FilmSnapsProviderAuditInfo(
            id = "vidking",
            name = "VidKing",
            displayName = "Source 19",
            baseUrl = "https://www.vidking.net",
            status = FilmSnapsAuditStatus.UNAVAILABLE,
            implementationFound = true,
            apiAvailability = "HTTP Request Timeout",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = false,
            playerCompatibility = "Incompatible (Server Dead)",
            requiredDependencies = listOf("WebView"),
            licensingStatus = "Third-party streaming embed (Unlicensed)",
            integrationFeasibility = "Unavailable (Host timed out)",
            technicalNotes = "vidking.net is unresponsive. Marked enabled: false in FilmSnaps."
        ),
        FilmSnapsProviderAuditInfo(
            id = "streamguide",
            name = "StreamGuide",
            displayName = "StreamGuide",
            baseUrl = "https://streamguide.cfd",
            status = FilmSnapsAuditStatus.UNAVAILABLE,
            implementationFound = true,
            apiAvailability = "DNS NXDOMAIN (getaddrinfo ENOTFOUND)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = false,
            playerCompatibility = "Incompatible (Domain Dead)",
            requiredDependencies = listOf("N/A"),
            licensingStatus = "N/A",
            integrationFeasibility = "Unavailable (Domain expired)",
            technicalNotes = "Domain streamguide.cfd has been abandoned and has no DNS records."
        ),
        FilmSnapsProviderAuditInfo(
            id = "vidzee",
            name = "VidZee",
            displayName = "VidZee",
            baseUrl = "https://player.vidzee.wtf",
            status = FilmSnapsAuditStatus.CONFIGURATION_ONLY_MISSING_IMPLEMENTATION,
            implementationFound = false,
            apiAvailability = "HTTP 200 (Embed HTML)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = true,
            playerCompatibility = "WebView Embed Only",
            requiredDependencies = listOf("WebView"),
            licensingStatus = "Third-party streaming embed (Unlicensed)",
            integrationFeasibility = "Commented out in FilmSnaps registry code; not integrated in active builds",
            technicalNotes = "Commented out with lines // id: vidzee in FilmSnaps registry.ts."
        ),
        FilmSnapsProviderAuditInfo(
            id = "vidsrc",
            name = "VidSrc 1",
            displayName = "Server 8",
            baseUrl = "https://www.viduki.net",
            status = FilmSnapsAuditStatus.PARTIALLY_COMPATIBLE,
            implementationFound = true,
            apiAvailability = "HTTP 308/307 (Redirects to /1/movie/ HTML embed)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = true,
            playerCompatibility = "WebView Embed Only (Viduki Player)",
            requiredDependencies = listOf("WebView"),
            licensingStatus = "Third-party streaming embed (Unlicensed)",
            integrationFeasibility = "Partially compatible as WebView embed; disabled by default in FilmSnaps",
            technicalNotes = "Redirects to viduki.net HTML player. No direct stream JSON endpoint."
        ),
        FilmSnapsProviderAuditInfo(
            id = "vidsrc2",
            name = "VidSrc 2",
            displayName = "Server 9",
            baseUrl = "https://www.viduki.net",
            status = FilmSnapsAuditStatus.PARTIALLY_COMPATIBLE,
            implementationFound = true,
            apiAvailability = "HTTP 200 (Next.js Embed HTML)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = true,
            playerCompatibility = "WebView Embed Only with DevTools Patch",
            requiredDependencies = listOf("WebView", "reactSafe: true", "disableDevtoolPatch: true"),
            licensingStatus = "Third-party streaming embed (Unlicensed)",
            integrationFeasibility = "Requires disable-devtool patch to prevent crashing Android WebView console bridge",
            technicalNotes = "Loads disable-devtool@latest which crashes WebView bridge without monkey-patch. Web page is reachable, but media is locked inside embed player."
        ),
        FilmSnapsProviderAuditInfo(
            id = "vidsrc3",
            name = "VidSrc 3",
            displayName = "Server 10",
            baseUrl = "https://www.viduki.net",
            status = FilmSnapsAuditStatus.PARTIALLY_COMPATIBLE,
            implementationFound = true,
            apiAvailability = "HTTP 308/307 (Redirects to /3/movie/ HTML embed)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = true,
            playerCompatibility = "WebView Embed Only",
            requiredDependencies = listOf("WebView"),
            licensingStatus = "Third-party streaming embed (Unlicensed)",
            integrationFeasibility = "Partially compatible as embed; disabled by default in FilmSnaps",
            technicalNotes = "Mirror of viduki server 3."
        ),
        FilmSnapsProviderAuditInfo(
            id = "vidsrc4",
            name = "VidSrc 4",
            displayName = "Server 11",
            baseUrl = "https://www.viduki.net",
            status = FilmSnapsAuditStatus.PARTIALLY_COMPATIBLE,
            implementationFound = true,
            apiAvailability = "HTTP 308/307 (Redirects to /4/movie/ HTML embed)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = true,
            playerCompatibility = "WebView Embed Only",
            requiredDependencies = listOf("WebView"),
            licensingStatus = "Third-party streaming embed (Unlicensed)",
            integrationFeasibility = "Partially compatible as embed; disabled by default in FilmSnaps",
            technicalNotes = "Mirror of viduki server 4."
        ),
        FilmSnapsProviderAuditInfo(
            id = "vidsrc5",
            name = "VidSrc 5",
            displayName = "Server 12",
            baseUrl = "https://vidsrc.su",
            status = FilmSnapsAuditStatus.PARTIALLY_COMPATIBLE,
            implementationFound = true,
            apiAvailability = "HTTP 200 (Vite HTML App)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = true,
            playerCompatibility = "WebView Embed Only",
            requiredDependencies = listOf("WebView"),
            licensingStatus = "Third-party streaming embed (Unlicensed)",
            integrationFeasibility = "Partially compatible as embed; disabled in FilmSnaps",
            technicalNotes = "Redirect mesh to viduki.net."
        ),
        FilmSnapsProviderAuditInfo(
            id = "vidsrc6",
            name = "VidSrc 6",
            displayName = "Server 13",
            baseUrl = "https://vidsrc-embed.ru",
            status = FilmSnapsAuditStatus.UNAVAILABLE,
            implementationFound = true,
            apiAvailability = "SSL Handshake Failure (Invalid certificate)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = false,
            playerCompatibility = "Incompatible (Broken TLS/SSL Certificate)",
            requiredDependencies = listOf("Insecure SSL TrustManager (Not recommended)"),
            licensingStatus = "Third-party streaming embed (Unlicensed)",
            integrationFeasibility = "Unavailable due to SSL/TLS certificate validation failure",
            technicalNotes = "Certificate untrusted or expired."
        ),
        FilmSnapsProviderAuditInfo(
            id = "videasy",
            name = "Videasy",
            displayName = "Server 20",
            baseUrl = "https://player.videasy.net",
            status = FilmSnapsAuditStatus.UNAVAILABLE,
            implementationFound = true,
            apiAvailability = "HTTP 301 -> player.videasy.to (Connection Timeout)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = true,
            playerCompatibility = "Incompatible (Cloudflare Timeout)",
            requiredDependencies = listOf("WebView"),
            licensingStatus = "Third-party streaming embed (Unlicensed)",
            integrationFeasibility = "Unavailable (Destination host unresponsive)",
            technicalNotes = "Redirects to player.videasy.to which times out behind Cloudflare."
        ),
        FilmSnapsProviderAuditInfo(
            id = "megaplay",
            name = "MegaPlay",
            displayName = "MegaPlay",
            baseUrl = "https://megaplay.buzz",
            status = FilmSnapsAuditStatus.PARTIALLY_COMPATIBLE,
            implementationFound = true,
            apiAvailability = "HTTP 200 (Embed HTML)",
            movieSupport = true,
            tvSupport = true,
            hindiAudioSupported = false,
            subtitleSupport = true,
            playerCompatibility = "WebView Embed Only (Adblock must be disabled)",
            requiredDependencies = listOf("WebView", "MAL/AniList ID space", "Adblock disabled"),
            licensingStatus = "Third-party anime streaming embed (Unlicensed)",
            integrationFeasibility = "Requires AniList/MAL IDs and unblocked ads for video authentication; incompatible with ExoPlayer",
            technicalNotes = "Anime-only; video auth tokens are coupled with its advertisement scripts."
        )
    )

    private val _auditStateFlow = MutableStateFlow(loadProviderStates())
    val auditStateFlow: StateFlow<List<FilmSnapsProviderAuditInfo>> = _auditStateFlow.asStateFlow()

    private fun loadProviderStates(): List<FilmSnapsProviderAuditInfo> {
        return auditedProvidersList.map { p ->
            // Only direct providers can be enabled; embeds and dead servers default to false
            val defaultEnabled = when (p.id) {
                penguProvider.id -> true
                else -> false
            }
            val isEnabledSaved = prefs.getBoolean("provider_enabled_${p.id}", defaultEnabled)
            p.copy(isEnabled = isEnabledSaved)
        }
    }

    fun initialize() {
        Log.d(TAG, "Initializing FilmSnaps Provider Manager...")
        // Register verified direct streaming providers with Movie Hub's StreamingSourceManager
        try {
            StreamingSourceManager.getInstance().registerProvider(penguProvider)
            StreamingSourceManager.getInstance().registerProvider(way2MoviesProvider)

            // Restore persisted enable/disable state
            val penguEnabled = prefs.getBoolean("provider_enabled_${penguProvider.id}", true)
            val w2mEnabled = prefs.getBoolean("provider_enabled_${way2MoviesProvider.id}", false)
            StreamingSourceManager.getInstance().setProviderEnabled(penguProvider.id, penguEnabled)
            StreamingSourceManager.getInstance().setProviderEnabled(way2MoviesProvider.id, w2mEnabled)

            Log.i(TAG, "Registered FilmSnaps providers (PenguPlay enabled: $penguEnabled, Way2Movies enabled: $w2mEnabled)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register FilmSnaps providers: ${e.message}", e)
        }

        // Perform parallel background health check
        scope.launch {
            checkAllProvidersHealth()
        }
    }

    fun setProviderEnabled(providerId: String, enabled: Boolean) {
        prefs.edit().putBoolean("provider_enabled_$providerId", enabled).apply()
        _auditStateFlow.update { current ->
            current.map { if (it.id == providerId) it.copy(isEnabled = enabled) else it }
        }
        if (providerId == penguProvider.id) {
            StreamingSourceManager.getInstance().setProviderEnabled(penguProvider.id, enabled)
        } else if (providerId == way2MoviesProvider.id) {
            StreamingSourceManager.getInstance().setProviderEnabled(way2MoviesProvider.id, enabled)
        }
    }

    suspend fun checkProviderHealth(providerId: String, force: Boolean = false): FilmSnapsProviderAuditInfo? = withContext(Dispatchers.IO) {
        val provider = _auditStateFlow.value.find { it.id == providerId } ?: return@withContext null
        
        // Prevent repeated requests to unavailable or dead endpoints (5-minute cooldown unless forced)
        val now = System.currentTimeMillis()
        if (!force && provider.lastCheckedMs > 0L && (now - provider.lastCheckedMs) < 300_000L && !provider.isHealthy) {
            return@withContext provider
        }

        val start = System.currentTimeMillis()
        var reachable = false
        var latency = 0L

        try {
            val req = Request.Builder()
                .url(provider.baseUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .build()

            pingClient.newCall(req).execute().use { resp ->
                latency = System.currentTimeMillis() - start
                reachable = resp.isSuccessful || resp.code in 200..399
            }
        } catch (_: Exception) {
            latency = System.currentTimeMillis() - start
            reachable = false
        }

        val updated = provider.copy(
            isHealthy = reachable,
            healthLatencyMs = latency,
            lastCheckedMs = System.currentTimeMillis()
        )

        _auditStateFlow.update { list ->
            list.map { if (it.id == providerId) updated else it }
        }
        updated
    }

    suspend fun checkAllProvidersHealth() = withContext(Dispatchers.IO) {
        val providers = _auditStateFlow.value
        providers.map { provider ->
            async {
                checkProviderHealth(provider.id)
            }
        }.awaitAll()
    }

    fun getAuditedProviders(): List<FilmSnapsProviderAuditInfo> = _auditStateFlow.value
}
