package com.euthopiar.core.addons

import com.euthopiar.core.js.network.httpRequestRaw
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Probes installed third-party addons safely, measures response latency,
 * and records connection health back to [AddonRepository].
 */
class AddonHealthChecker(
    private val repository: AddonRepository,
    private val fetcher: suspend (String, Long) -> Pair<Int, String> = { url, timeoutMs ->
        val res = withTimeoutOrNull(timeoutMs) {
            httpRequestRaw("GET", url, emptyMap(), "", followRedirects = true)
        } ?: error("Timed out (${timeoutMs / 1000}s)")
        res.status to res.body
    }
) {
    suspend fun checkAddon(addon: ManagedAddon): AddonHealthReport = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val timeoutMs = repository.getSettings().connectionTimeoutMs.coerceIn(3_000L, 25_000L)
        val validation = AddonSecurityValidator.validateManifestUrl(addon.manifestUrl)
        if (validation is AddonSecurityValidator.ValidationResult.Invalid) {
            val checkedAt = System.currentTimeMillis()
            repository.recordConnectionResult(addon.manifestUrl, false, validation.reason)
            return@withContext AddonHealthReport(
                manifestUrl = addon.manifestUrl,
                addonName = addon.displayTitle,
                isOnline = false,
                latencyMs = checkedAt - start,
                checkedAtMs = checkedAt,
                errorMessage = validation.reason
            )
        }

        val result = runCatching {
            val (status, body) = fetcher(addon.manifestUrl, timeoutMs)
            if (status !in 200..299 || body.isBlank()) {
                error("HTTP $status")
            }
            if (!AddonSecurityValidator.isWithinSizeLimit(body, AddonSecurityValidator.MAX_MANIFEST_BYTES)) {
                error("Manifest size exceeded")
            }
            AddonManifestParser.parse(addon.manifestUrl, body)
        }

        val now = System.currentTimeMillis()
        val latency = (now - start).coerceAtLeast(1L)
        return@withContext result.fold(
            onSuccess = {
                repository.recordConnectionResult(addon.manifestUrl, true, null)
                AddonHealthReport(
                    manifestUrl = addon.manifestUrl,
                    addonName = addon.displayTitle,
                    isOnline = true,
                    latencyMs = latency,
                    checkedAtMs = now
                )
            },
            onFailure = { err ->
                val msg = err.message ?: "Addon unavailable"
                repository.recordConnectionResult(addon.manifestUrl, false, msg)
                AddonHealthReport(
                    manifestUrl = addon.manifestUrl,
                    addonName = addon.displayTitle,
                    isOnline = false,
                    latencyMs = latency,
                    checkedAtMs = now,
                    errorMessage = msg
                )
            }
        )
    }

    suspend fun checkAllEnabled(): List<AddonHealthReport> = coroutineScope {
        repository.uiState.value.addons
            .filter { it.enabled }
            .map { addon -> async { checkAddon(addon) } }
            .awaitAll()
    }
}
