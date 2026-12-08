package com.yohandeku32.nusamusic.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

object ArtworkLoader {
    // Thumbnails can keep loading during a fling even if a full cover is
    // being decoded, and list requests cannot queue ahead of the player.
    private val thumbnailDecodePermits = Semaphore(2)
    private val fullCoverDecodePermits = Semaphore(1)
    // The same album and size share one disk/decode operation, even across rows.
    private val thumbnailLocks = Array(64) { Mutex() }
    private val fullCoverLocks = Array(64) { Mutex() }
    // Many local files have no embedded artwork. Remember that result so
    // scrolling past them again never reopens a metadata retriever.
    private val noArtworkCache = LruCache<String, Boolean>(8_192)

    // Keep a bounded memory cache instead of retaining dozens of large album covers.
    private val cache = object : LruCache<String, Bitmap>(36 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.byteCount / 1024
        }
    }

    // Large player artwork should not evict a whole screen of list thumbnails.
    private val thumbnailCache = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val missingDiskThumbnails = LruCache<String, Boolean>(4_096)
    private data class ThumbnailWrite(val context: Context, val key: String, val bitmap: Bitmap)

    // Publish the decoded image before WebP compression and cache pruning.
    // If storage is slow during a fling, keep only the newest pending writes.
    private val thumbnailWrites by lazy {
        Channel<ThumbnailWrite>(capacity = 24, onBufferOverflow = BufferOverflow.DROP_OLDEST)
            .also { queue ->
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    for (write in queue) saveDiskThumbnail(write.context, write.key, write.bitmap)
                }
            }
    }

    private fun memoryCache(size: Int): LruCache<String, Bitmap> =
        if (size <= THUMBNAIL_MAX_EDGE) thumbnailCache else cache

    // The CD player, its carousel and the library request different image
    // sizes. Reuse an already decoded album cover immediately instead of
    // showing the placeholder and reopening the same audio file.
    private val commonSizes = intArrayOf(128, 144, 160, 256, 512, 768)
    private const val THUMBNAIL_MAX_EDGE = 160
    private const val MAX_DISK_THUMBNAILS = 2_400
    private val diskWrites = AtomicInteger()

    private fun thumbnailFile(context: Context, key: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val hex = "0123456789abcdef"
        val name = buildString(32) {
            repeat(16) { index ->
                val byte = digest[index].toInt() and 0xff
                append(hex[byte ushr 4])
                append(hex[byte and 0x0f])
            }
        }
        return File(File(context.cacheDir, "library_artwork_thumbnails"), "$name.webp")
    }

    private fun loadDiskThumbnail(context: Context, key: String): Bitmap? =
        runCatching {
            val file = thumbnailFile(context, key)
            if (!file.isFile) return@runCatching null
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
            ) ?: run {
                file.delete()
                null
            }
        }.getOrNull()

    // Disk thumbnails replace repeated MediaMetadataRetriever calls once
    // the small in-memory LRU rotates through large music libraries.
    // All operations happen on Dispatchers.IO and only for <=160px covers.
    private fun saveDiskThumbnail(context: Context, key: String, bitmap: Bitmap) {
        runCatching {
            val target = thumbnailFile(context, key)
            if (target.isFile) return@runCatching
            val dir = target.parentFile ?: return@runCatching
            if (!dir.isDirectory && !dir.mkdirs()) return@runCatching
            val temporary = File.createTempFile("cover-", ".tmp", dir)
            try {
                temporary.outputStream().use { output ->
                    if (!bitmap.compress(Bitmap.CompressFormat.WEBP, 82, output)) {
                        return@runCatching
                    }
                }
                if (!temporary.renameTo(target) && !target.isFile) {
                    // Racing rows can share an album; never replace an
                    // existing thumbnail while another row decodes it.
                    temporary.copyTo(target, overwrite = false)
                }
                missingDiskThumbnails.remove(key)
                if (diskWrites.incrementAndGet() % 80 == 0) {
                    dir.listFiles { it -> it.extension == "webp" }
                        ?.sortedByDescending { it.lastModified() }
                        ?.drop(MAX_DISK_THUMBNAILS)
                        ?.forEach(File::delete)
                }
            } finally {
                temporary.delete()
            }
        }
    }

    fun cached(
        uriString: String,
        maxSize: Int = 512,
        cacheKey: String? = null,
        allowSmallerPreview: Boolean = true,
        allowLargerPreview: Boolean = true
    ): Bitmap? {
        val identity = cacheKey ?: uriString
        memoryCache(maxSize).get("$identity@$maxSize")?.let { return it }
        // Prefer images at least as sharp as requested, then a smaller
        // cached preview while the correct size is decoded asynchronously.
        if (allowLargerPreview) {
            cachedLarger(identity, maxSize)?.let { return it }
        }
        if (!allowSmallerPreview) return null
        for (index in commonSizes.indices.reversed()) {
            val size = commonSizes[index]
            if (size < maxSize) {
                memoryCache(size).get("$identity@$size")?.let { return it }
            }
        }
        return null
    }

    private fun cachedLarger(
        identity: String,
        maxSize: Int
    ): Bitmap? {
        for (size in commonSizes) {
            if (size > maxSize) {
                memoryCache(size).get("$identity@$size")?.let { return it }
            }
        }
        return null
    }

    suspend fun load(
        context: Context,
        uriString: String,
        maxSize: Int = 512,
        cacheKey: String? = null
    ): Bitmap? = withContext(Dispatchers.IO) {
        val memoryKey = resolvedCacheKey(uriString, maxSize, cacheKey)
        val memory = memoryCache(maxSize)
        memory.get(memoryKey)?.let { return@withContext it }
        val thumbnail = maxSize <= THUMBNAIL_MAX_EDGE
        val permits = if (thumbnail) thumbnailDecodePermits else fullCoverDecodePermits
        val locks = if (thumbnail) thumbnailLocks else fullCoverLocks
        val lock = locks[(memoryKey.hashCode() and Int.MAX_VALUE) % locks.size]
        lock.withLock {
            memory.get(memoryKey)?.let { return@withLock it }
            permits.withPermit {
                if (thumbnail && missingDiskThumbnails.get(memoryKey) != true) {
                    val diskBitmap = loadDiskThumbnail(context, memoryKey)
                    if (diskBitmap != null) {
                        memory.put(memoryKey, diskBitmap)
                        return@withPermit diskBitmap
                    }
                    missingDiskThumbnails.put(memoryKey, true)
                }
                val bitmap = cachedLarger(cacheKey ?: uriString, maxSize)?.let { scaleDown(it, maxSize) }
                    ?: decodeArtwork(context, uriString, maxSize)
                    ?: return@withPermit null
                memory.put(memoryKey, bitmap)
                if (thumbnail) {
                    thumbnailWrites.trySend(ThumbnailWrite(context.applicationContext, memoryKey, bitmap))
                }
                bitmap
            }
        }
    }

    private fun decodeArtwork(context: Context, uriString: String, maxSize: Int): Bitmap? {
        if (noArtworkCache.get(uriString) == true) return null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(uriString))
            val bytes = retriever.embeddedPicture ?: run {
                noArtworkCache.put(uriString, true)
                return null
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxSize)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
            val bitmap = scaleDown(decoded, maxSize)
            if (bitmap !== decoded) decoded.recycle()
            return bitmap
        } catch (_: Exception) {
            return null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun resolvedCacheKey(uriString: String, maxSize: Int, cacheKey: String?): String {
        return (cacheKey ?: uriString) + "@" + maxSize
    }

    private fun calculateInSampleSize(
        width: Int,
        height: Int,
        maxSize: Int
    ): Int {
        if (width <= 0 || height <= 0) return 1

        var sample = 1
        val largest = maxOf(width, height)
        while (largest / (sample * 2) >= maxSize) {
            sample *= 2
        }
        return sample
    }

    private fun scaleDown(source: Bitmap, maxSize: Int): Bitmap {
        val largest = maxOf(source.width, source.height)
        if (largest <= maxSize) return source

        val ratio = maxSize.toFloat() / largest.toFloat()
        val width = (source.width * ratio).toInt().coerceAtLeast(1)
        val height = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }
}
