package com.af.youtube.service

import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class MediaArtworkCache(
    private val okHttpClient: OkHttpClient
) {
    private val cache = object : LruCache<String, ByteArray>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size
    }

    fun getCached(videoId: String): ByteArray? {
        if (videoId.isBlank()) return null
        return cache.get(videoId)
    }

    suspend fun fetchArtworkBytes(videoId: String): ByteArray? = withContext(Dispatchers.IO) {
        if (videoId.isBlank() || !VIDEO_ID_REGEX.matches(videoId)) return@withContext null
        cache.get(videoId)?.let { return@withContext it }

        val candidates = listOf(
            "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"
        )
        for (url in candidates) {
            val bytes = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .addHeader("User-Agent", "AFYouTube-Android/2.0")
                    .build()
                okHttpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@runCatching null
                    val contentType = res.header("Content-Type").orEmpty()
                    if (!contentType.startsWith("image/")) return@runCatching null
                    val raw = res.body?.bytes() ?: return@runCatching null
                    if (raw.size in 1024..(2 * 1024 * 1024)) raw else null
                }
            }.getOrNull()

            if (bytes != null) {
                cache.put(videoId, bytes)
                return@withContext bytes
            }
        }
        null
    }

    companion object {
        private val VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{6,20}$")
    }
}
