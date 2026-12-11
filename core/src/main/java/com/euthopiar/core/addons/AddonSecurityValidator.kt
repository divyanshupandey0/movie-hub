package com.euthopiar.core.addons

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI

/**
 * Security & SSRF guard for third-party Stremio/Nuvio addon URLs and manifests.
 * - Enforces HTTPS (converting stremio:// to https://; rejects plain HTTP, file://, javascript:, etc.).
 * - Blocks localhost, loopback, link-local, multicast, and RFC1918 private network destinations.
 * - Enforces response size bounds to protect memory on mobile devices.
 */
object AddonSecurityValidator {
    const val MAX_MANIFEST_BYTES = 2 * 1024 * 1024      // 2 MB
    const val MAX_RESOURCE_JSON_BYTES = 4 * 1024 * 1024 // 4 MB
    const val MAX_SUBTITLE_BYTES = 1 * 1024 * 1024      // 1 MB

    sealed interface ValidationResult {
        data class Valid(val normalizedUrl: String) : ValidationResult
        data class Invalid(val reason: String) : ValidationResult
    }

    fun validateManifestUrl(
        rawUrl: String,
        resolveDns: Boolean = false
    ): ValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            return ValidationResult.Invalid("Manifest URL cannot be empty")
        }
        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("file:") ||
            lower.startsWith("content:") || lower.startsWith("data:")
        ) {
            return ValidationResult.Invalid("Unsupported URL scheme")
        }

        val normalized = AddonRepository.normalizeAddonUrl(trimmed)
        val uri = try {
            URI(normalized)
        } catch (_: Throwable) {
            return ValidationResult.Invalid("Malformed URL format")
        }

        val scheme = uri.scheme?.lowercase()
        if (scheme != "https") {
            return ValidationResult.Invalid("Only HTTPS addon URLs are permitted")
        }

        val host = uri.host?.trim()?.lowercase()?.removePrefix("[")?.removeSuffix("]")
        if (host.isNullOrBlank()) {
            return ValidationResult.Invalid("URL must include a valid hostname")
        }

        if (isBlockedHostnameOrLiteralIp(host)) {
            return ValidationResult.Invalid("Private, loopback, or local network hosts are blocked")
        }

        if (resolveDns) {
            val resolved = runCatching { InetAddress.getAllByName(host) }.getOrNull()
            if (resolved != null && resolved.any { isBlockedInetAddress(it) }) {
                return ValidationResult.Invalid("Destination resolves to a blocked private or loopback IP")
            }
        }

        return ValidationResult.Valid(normalized)
    }

    fun isSafeExternalHttpUrl(url: String?, resolveDns: Boolean = false): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = try { URI(url.trim()) } catch (_: Throwable) { return false }
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "https" && scheme != "http") return false
        val host = uri.host?.trim()?.lowercase()?.removePrefix("[")?.removeSuffix("]") ?: return false
        if (isBlockedHostnameOrLiteralIp(host)) return false
        if (resolveDns) {
            val resolved = runCatching { InetAddress.getAllByName(host) }.getOrNull()
            if (resolved != null && resolved.any { isBlockedInetAddress(it) }) return false
        }
        return true
    }

    fun isBlockedHostnameOrLiteralIp(host: String): Boolean {
        val h = host.trim().lowercase().removePrefix("[").removeSuffix("]")
        if (h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local") ||
            h.endsWith(".internal") || h == "::1" || h == "0.0.0.0"
        ) {
            return true
        }
        // Check IPv4 literal
        val ipv4Parts = h.split('.')
        if (ipv4Parts.size == 4 && ipv4Parts.all { it.toIntOrNull() in 0..255 }) {
            val b0 = ipv4Parts[0].toInt()
            val b1 = ipv4Parts[1].toInt()
            return b0 == 10 ||
                b0 == 127 ||
                b0 == 0 ||
                (b0 == 169 && b1 == 254) ||
                (b0 == 172 && b1 in 16..31) ||
                (b0 == 192 && b1 == 168) ||
                (b0 == 100 && b1 in 64..127)
        }
        // Check IPv6 literal ULA/loopback/link-local
        if (h.contains(':') && (h.startsWith("fe80") || h.startsWith("fc") || h.startsWith("fd") || h == "::" || h == "::1")) {
            return true
        }
        return false
    }

    private fun isBlockedInetAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress || addr.isMulticastAddress
        ) {
            return true
        }
        if (addr is Inet4Address) {
            val bytes = addr.address
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 100 && b1 in 64..127) return true // CGNAT
        }
        if (addr is Inet6Address) {
            val b0 = addr.address[0].toInt() and 0xFF
            if (b0 == 0xFC || b0 == 0xFD) return true // Unique local IPv6
        }
        return false
    }

    fun isWithinSizeLimit(payload: String, maxBytes: Int): Boolean =
        payload.toByteArray(Charsets.UTF_8).size <= maxBytes
}
