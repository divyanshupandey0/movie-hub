package com.euthopiar.data.firebase

import android.content.Context
import android.util.Log
import com.euthopiar.BuildConfig
import com.euthopiar.core.addons.AddonSecurityValidator
import com.euthopiar.core.firebase.FirebaseFeatureFlags
import com.euthopiar.core.firebase.FirebaseProviderRegistryBridge
import com.euthopiar.core.firebase.RemoteAddonEntry
import com.euthopiar.core.firebase.RemoteProviderConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

/**
 * Central coordinator for Movie Hub's Firebase-powered backend:
 * - Firestore (central provider registry, addon directory, feature config with offline persistence)
 * - Remote Config (low-latency discovery window, concurrency & cache TTL flags)
 * - App Check (Play Integrity in release, Debug provider in debug)
 * - Crashlytics (non-fatal error breadcrumbs & crash reporting)
 * - Cloud Functions (provider registry sync & health reporting; zero video byte proxying)
 *
 * All operations are non-blocking, safe in Guest Mode (no login required), and coexist with Supabase.
 */
class FirebaseBackendManager private constructor(
    private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val prefs = context.getSharedPreferences("moviehub_firebase_cache", Context.MODE_PRIVATE)
    private val lastHealthReportMs = ConcurrentHashMap<String, Long>()

    @Volatile
    private var initialized = false

    @Volatile
    private var providersListener: ListenerRegistration? = null

    fun initializeAsync() {
        if (initialized) return
        initialized = true

        // 1. Immediately hydrate cached provider configs & flags synchronously from local cache (0ms)
        restoreLocalCache()

        // 2. Hook provider health metrics (throttled per provider)
        FirebaseProviderRegistryBridge.onProviderHealthMetric = { providerId, durationMs, isSuccess, error ->
            reportProviderHealthThrottled(providerId, durationMs, isSuccess, error)
        }

        // Skip Play Services / Firebase Sessions IPC inside Robolectric JVM sandbox
        if (android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
            return
        }

        // 3. Initialize Firebase SDK services asynchronously without blocking UI
        scope.launch {
            runCatching {
                val app = FirebaseApp.initializeApp(context) ?: FirebaseApp.getInstance()
                initAppCheck(app)
                initCrashlytics()
                initRemoteConfig()
                initFirestoreListeners()
            }.onFailure { err ->
                Log.w(TAG, "Firebase initialization warning (offline/test fallback active): ${err.message}")
            }
        }
    }

    private fun initAppCheck(app: FirebaseApp) {
        runCatching {
            val appCheck = FirebaseAppCheck.getInstance(app)
            val factory = if (BuildConfig.DEBUG) {
                DebugAppCheckProviderFactory.getInstance()
            } else {
                PlayIntegrityAppCheckProviderFactory.getInstance()
            }
            appCheck.installAppCheckProviderFactory(factory)
        }.onFailure { err ->
            Log.w(TAG, "AppCheck setup skipped: ${err.message}")
        }
    }

    private fun initCrashlytics() {
        runCatching {
            val crashlytics = FirebaseCrashlytics.getInstance()
            val flags = FirebaseProviderRegistryBridge.getFlags()
            crashlytics.setCrashlyticsCollectionEnabled(flags.enableCrashlyticsCollection)
            crashlytics.setCustomKey("app_version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            val isGuest = runCatching { FirebaseAuth.getInstance().currentUser == null }.getOrDefault(true)
            crashlytics.setCustomKey("guest_mode", isGuest)
        }.onFailure { err ->
            Log.w(TAG, "Crashlytics init skipped: ${err.message}")
        }
    }

    private suspend fun initRemoteConfig() {
        runCatching {
            val rc = FirebaseRemoteConfig.getInstance()
            val settings = FirebaseRemoteConfigSettings.Builder()
                .setMinimumFetchIntervalInSeconds(if (BuildConfig.DEBUG) 300L else 3600L)
                .build()
            rc.setConfigSettingsAsync(settings).await()
            rc.setDefaultsAsync(
                mapOf(
                    KEY_ENABLE_FIREBASE_PROVIDER_SYNC to true,
                    KEY_ENABLE_NEXT_EPISODE_PREFETCH to true,
                    KEY_FAST_START_WINDOW_MS to 900L,
                    KEY_MAX_CONCURRENT_PROVIDERS to 6L,
                    KEY_STREAM_CACHE_TTL_MS to 600_000L,
                    KEY_ENABLE_CRASHLYTICS to true
                )
            ).await()
            rc.fetchAndActivate().await()

            val updatedFlags = FirebaseFeatureFlags(
                enableFirebaseProviderSync = rc.getBoolean(KEY_ENABLE_FIREBASE_PROVIDER_SYNC),
                enableNextEpisodePrefetch = rc.getBoolean(KEY_ENABLE_NEXT_EPISODE_PREFETCH),
                fastStartDiscoveryWindowMs = rc.getLong(KEY_FAST_START_WINDOW_MS).coerceIn(300L, 4_000L),
                maxConcurrentProviders = rc.getLong(KEY_MAX_CONCURRENT_PROVIDERS).toInt().coerceIn(2, 12),
                streamUrlCacheTtlMs = rc.getLong(KEY_STREAM_CACHE_TTL_MS).coerceIn(60_000L, 1_800_000L),
                enableCrashlyticsCollection = rc.getBoolean(KEY_ENABLE_CRASHLYTICS)
            )
            FirebaseProviderRegistryBridge.applyFeatureFlags(updatedFlags)
            prefs.edit().putString(PREF_FEATURE_FLAGS, json.encodeToString(updatedFlags)).apply()
        }.onFailure { err ->
            Log.w(TAG, "RemoteConfig fetch warning: ${err.message}")
        }
    }

    private fun initFirestoreListeners() {
        if (!FirebaseProviderRegistryBridge.getFlags().enableFirebaseProviderSync) return
        runCatching {
            val db = FirebaseFirestore.getInstance()
            runCatching {
                val fsSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                    .build()
                db.firestoreSettings = fsSettings
            }

            // Single lightweight listener on `providers` collection (no per-movie Firestore reads)
            providersListener?.remove()
            providersListener = db.collection(COLLECTION_PROVIDERS)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Firestore providers listener warning: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    val parsed = snapshot.documents.mapNotNull { doc ->
                        val id = doc.getString("id") ?: doc.id
                        val name = doc.getString("name") ?: id
                        RemoteProviderConfig(
                            id = id,
                            name = name,
                            enabled = doc.getBoolean("enabled") ?: true,
                            priority = (doc.getLong("priority") ?: 100L).toInt(),
                            supportedTypes = (doc.get("supportedTypes") as? List<*>)
                                ?.mapNotNull { it?.toString() } ?: listOf("movie", "series"),
                            timeoutMs = (doc.getLong("timeoutMs") ?: 8_000L).coerceIn(3_000L, 25_000L),
                            healthStatus = doc.getString("healthStatus") ?: "ACTIVE",
                            averageLatencyMs = doc.getLong("averageLatencyMs") ?: 0L,
                            updatedAtMs = doc.getLong("updatedAtMs") ?: System.currentTimeMillis()
                        )
                    }
                    if (parsed.isNotEmpty()) {
                        FirebaseProviderRegistryBridge.applyProviderConfigs(parsed)
                        prefs.edit().putString(PREF_PROVIDER_CONFIGS, json.encodeToString(parsed)).apply()
                    }
                }

            // One-time startup read for `addons_registry` (cached in Firestore offline storage)
            db.collection(COLLECTION_ADDONS_REGISTRY)
                .get()
                .addOnSuccessListener { snapshot ->
                    val addons = snapshot.documents.mapNotNull { doc ->
                        val manifestUrl = doc.getString("manifestUrl")?.trim() ?: return@mapNotNull null
                        if (!AddonSecurityValidator.isSafeExternalHttpUrl(manifestUrl)) return@mapNotNull null
                        RemoteAddonEntry(
                            id = doc.getString("id") ?: doc.id,
                            name = doc.getString("name") ?: doc.id,
                            manifestUrl = manifestUrl,
                            enabled = doc.getBoolean("enabled") ?: true,
                            priority = (doc.getLong("priority") ?: 100L).toInt(),
                            verified = doc.getBoolean("verified") ?: true,
                            supportedTypes = (doc.get("supportedTypes") as? List<*>)
                                ?.mapNotNull { it?.toString() } ?: listOf("movie", "series")
                        )
                    }
                    if (addons.isNotEmpty()) {
                        FirebaseProviderRegistryBridge.applyRemoteAddons(addons)
                        prefs.edit().putString(PREF_REMOTE_ADDONS, json.encodeToString(addons)).apply()
                    }
                }
        }.onFailure { err ->
            Log.w(TAG, "Firestore setup warning: ${err.message}")
        }
    }

    /**
     * Calls Firebase Cloud Function `getDiscoveryConfig` to fetch server-validated discovery configuration.
     * Never proxies video bytes or returns private API secrets.
     */
    suspend fun fetchRemoteDiscoveryConfigViaFunction(): Result<Map<String, Any?>> = runCatching {
        val result = FirebaseFunctions.getInstance()
            .getHttpsCallable("getDiscoveryConfig")
            .call()
            .await()
        @Suppress("UNCHECKED_CAST")
        (result.getData() as? Map<String, Any?>) ?: emptyMap()
    }

    fun recordNonFatal(tag: String, throwable: Throwable) {
        runCatching {
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.log(tag)
            crashlytics.recordException(throwable)
        }
    }

    private fun reportProviderHealthThrottled(
        providerId: String,
        durationMs: Long,
        isSuccess: Boolean,
        error: String?
    ) {
        val now = System.currentTimeMillis()
        val last = lastHealthReportMs[providerId] ?: 0L
        if (now - last < HEALTH_REPORT_COOLDOWN_MS) return
        lastHealthReportMs[providerId] = now

        scope.launch {
            runCatching {
                val payload = hashMapOf(
                    "providerId" to providerId.take(80),
                    "latencyMs" to durationMs.coerceAtLeast(0L),
                    "isSuccess" to isSuccess,
                    "error" to (error?.take(120) ?: "")
                )
                FirebaseFunctions.getInstance()
                    .getHttpsCallable("reportProviderHealth")
                    .call(payload)
                    .await()
            }
        }
    }

    private fun restoreLocalCache() {
        runCatching {
            prefs.getString(PREF_FEATURE_FLAGS, null)?.let { raw ->
                FirebaseProviderRegistryBridge.applyFeatureFlags(json.decodeFromString<FirebaseFeatureFlags>(raw))
            }
            prefs.getString(PREF_PROVIDER_CONFIGS, null)?.let { raw ->
                FirebaseProviderRegistryBridge.applyProviderConfigs(json.decodeFromString<List<RemoteProviderConfig>>(raw))
            }
            prefs.getString(PREF_REMOTE_ADDONS, null)?.let { raw ->
                FirebaseProviderRegistryBridge.applyRemoteAddons(json.decodeFromString<List<RemoteAddonEntry>>(raw))
            }
        }
    }

    fun release() {
        providersListener?.remove()
        providersListener = null
    }

    companion object {
        private const val TAG = "FirebaseBackendManager"
        private const val COLLECTION_PROVIDERS = "providers"
        private const val COLLECTION_ADDONS_REGISTRY = "addons_registry"

        private const val PREF_FEATURE_FLAGS = "cached_feature_flags"
        private const val PREF_PROVIDER_CONFIGS = "cached_provider_configs"
        private const val PREF_REMOTE_ADDONS = "cached_remote_addons"

        private const val KEY_ENABLE_FIREBASE_PROVIDER_SYNC = "enable_firebase_provider_sync"
        private const val KEY_ENABLE_NEXT_EPISODE_PREFETCH = "enable_next_episode_prefetch"
        private const val KEY_FAST_START_WINDOW_MS = "fast_start_discovery_window_ms"
        private const val KEY_MAX_CONCURRENT_PROVIDERS = "max_concurrent_providers"
        private const val KEY_STREAM_CACHE_TTL_MS = "stream_url_cache_ttl_ms"
        private const val KEY_ENABLE_CRASHLYTICS = "enable_crashlytics_collection"

        private const val HEALTH_REPORT_COOLDOWN_MS = 5 * 60 * 1000L

        @Volatile
        private var instance: FirebaseBackendManager? = null

        fun getInstance(context: Context): FirebaseBackendManager {
            return instance ?: synchronized(this) {
                instance ?: FirebaseBackendManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
