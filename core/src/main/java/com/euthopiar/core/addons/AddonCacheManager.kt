package com.euthopiar.core.addons

import android.util.LruCache
import com.euthopiar.core.model.MediaDetail
import com.euthopiar.core.model.MediaItem
import com.euthopiar.core.streams.StreamSubtitle

/**
 * Bounded, TTL-aware cache for third-party addon Catalog, Metadata, and Subtitle responses.
 * Intentionally does NOT cache signed/ephemeral streaming URLs beyond active session lifetimes.
 */
class AddonCacheManager private constructor() {

    private data class TimedEntry<T>(
        val value: T,
        val cachedAtMs: Long,
        val ttlMs: Long
    ) {
        fun isValid(nowMs: Long = System.currentTimeMillis()): Boolean =
            (nowMs - cachedAtMs) < ttlMs
    }

    private val catalogCache = object : LruCache<String, TimedEntry<List<MediaItem>>>(48) {}
    private val metaCache = object : LruCache<String, TimedEntry<MediaDetail>>(64) {}
    private val subtitleCache = object : LruCache<String, TimedEntry<List<StreamSubtitle>>>(64) {}
    private val lock = Any()

    fun getCatalog(key: String): List<MediaItem>? = synchronized(lock) {
        val entry = catalogCache.get(key) ?: return null
        if (!entry.isValid()) {
            catalogCache.remove(key)
            return null
        }
        entry.value
    }

    fun putCatalog(key: String, items: List<MediaItem>, ttlMs: Long = CATALOG_TTL_MS) {
        if (items.isEmpty()) return
        synchronized(lock) {
            catalogCache.put(key, TimedEntry(items, System.currentTimeMillis(), ttlMs))
        }
    }

    fun getMeta(key: String): MediaDetail? = synchronized(lock) {
        val entry = metaCache.get(key) ?: return null
        if (!entry.isValid()) {
            metaCache.remove(key)
            return null
        }
        entry.value
    }

    fun putMeta(key: String, detail: MediaDetail, ttlMs: Long = META_TTL_MS) {
        synchronized(lock) {
            metaCache.put(key, TimedEntry(detail, System.currentTimeMillis(), ttlMs))
        }
    }

    fun getSubtitles(key: String): List<StreamSubtitle>? = synchronized(lock) {
        val entry = subtitleCache.get(key) ?: return null
        if (!entry.isValid()) {
            subtitleCache.remove(key)
            return null
        }
        entry.value
    }

    fun putSubtitles(key: String, subtitles: List<StreamSubtitle>, ttlMs: Long = SUBTITLE_TTL_MS) {
        if (subtitles.isEmpty()) return
        synchronized(lock) {
            subtitleCache.put(key, TimedEntry(subtitles, System.currentTimeMillis(), ttlMs))
        }
    }

    fun totalCachedEntries(): Int = synchronized(lock) {
        catalogCache.size() + metaCache.size() + subtitleCache.size()
    }

    fun clearAll() = synchronized(lock) {
        catalogCache.evictAll()
        metaCache.evictAll()
        subtitleCache.evictAll()
    }

    companion object {
        const val CATALOG_TTL_MS = 15 * 60 * 1000L
        const val META_TTL_MS = 30 * 60 * 1000L
        const val SUBTITLE_TTL_MS = 20 * 60 * 1000L

        @Volatile
        private var instance: AddonCacheManager? = null

        fun getInstance(): AddonCacheManager {
            return instance ?: synchronized(this) {
                instance ?: AddonCacheManager().also { instance = it }
            }
        }
    }
}
