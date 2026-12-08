package com.yohandeku32.nusamusic.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.IOException

internal data class ArtistLogo(val bitmap: Bitmap, val sourceUrl: String)

internal object ArtistLogoLoader {
    private val logos = object : LruCache<String, ArtistLogo>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ArtistLogo): Int = value.bitmap.byteCount
    }
    private val retryAfter = LruCache<String, Long>(128)
    private val lookup = Mutex()

    fun cached(name: String): ArtistLogo? = logos.get(ArtistNameUtils.cacheKey(name))

    suspend fun load(name: String): ArtistLogo? = withContext(Dispatchers.IO) {
        val key = ArtistNameUtils.cacheKey(name)
        if (key.isBlank()) return@withContext null
        lookup.withLock {
            logos.get(key)?.let { return@withLock it }
            if (SystemClock.elapsedRealtime() < (retryAfter.get(key) ?: 0L)) return@withLock null
            try {
                val logo = findLogo(name)
                currentCoroutineContext().ensureActive()
                if (logo != null) logos.put(key, logo)
                else retryAfter.put(key, SystemClock.elapsedRealtime() + 6 * 60 * 60 * 1_000L)
                logo
            } catch (_: IOException) {
                retryAfter.put(key, SystemClock.elapsedRealtime() + 2 * 60 * 1_000L)
                null
            } catch (_: JSONException) {
                retryAfter.put(key, SystemClock.elapsedRealtime() + 2 * 60 * 1_000L)
                null
            }
        }
    }

    private suspend fun findLogo(name: String): ArtistLogo? {
        val (sourceUrl, imageUrl) = resolveAppleArtistWordmark(name) ?: return null
        val response = requestAppleArtistResource(imageUrl)
        if (response.status != 200 || !response.contentType.startsWith("image/", ignoreCase = true)) {
            throw IOException("Apple Music artist logo unavailable: ${response.status}")
        }
        val bytes = response.bytes
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..1100 || bounds.outHeight !in 1..1100) return null
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        return ArtistLogo(bitmap, sourceUrl)
    }
}
