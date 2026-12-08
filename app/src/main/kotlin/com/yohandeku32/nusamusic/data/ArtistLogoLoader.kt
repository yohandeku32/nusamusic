package com.yohandeku32.nusamusic.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.URI
import java.security.MessageDigest

internal data class ArtistLogo(val bitmap: Bitmap, val sourceUrl: String)

internal object ArtistLogoLoader {
    private val store = AppleArtistLogoStore()

    fun cached(name: String): ArtistLogo? = store.cached(name)

    fun hasPrefetched(context: Context, name: String): Boolean =
        store.hasPrefetched(context, name)

    suspend fun load(context: Context, name: String): ArtistLogo? = store.load(context, name)

    suspend fun warm(context: Context, name: String): Unit = withContext(Dispatchers.IO) {
        if (buildAppleMusicPortraitUrl(name) != null && !hasPrefetched(context, name) &&
            AppleArtistPortraitLoader.reserveArtistPrefetch(context, name)
        ) load(context, name)
    }
}

internal class AppleArtistLogoStore(
    private val request: suspend (String) -> PortraitHttpResponse = ::requestAppleArtistResource,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val logos = object : LruCache<String, ArtistLogo>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ArtistLogo): Int = value.bitmap.byteCount
    }
    private val locks = Array(64) { Mutex() }

    fun cached(name: String): ArtistLogo? = logos.get(key(name, appleArtistWordmarkStorefront()))

    fun hasPrefetched(context: Context, name: String): Boolean {
        if (cached(name) != null) return true
        val file = imageFile(context, key(name, appleArtistWordmarkStorefront()))
        return fresh(file) || failureUntil(missFile(file)) > clock()
    }

    suspend fun load(context: Context, name: String): ArtistLogo? = withContext(Dispatchers.IO) {
        if (buildAppleMusicPortraitUrl(name) == null) return@withContext null
        val storefront = appleArtistWordmarkStorefront()
        val key = key(name, storefront)
        logos.get(key)?.let { return@withContext it }
        locks[(key.hashCode() and Int.MAX_VALUE) % locks.size].withLock {
            logos.get(key)?.let { return@withLock it }
            val file = imageFile(context, key)
            val miss = missFile(file)
            val saved = readLogo(file)
            if (saved != null && fresh(file)) {
                logos.put(key, saved)
                return@withLock saved
            }
            if (failureUntil(miss) > clock()) return@withLock saved
            try {
                val urls = resolveAppleArtistWordmark(name, storefront, request)
                if (urls == null) {
                    writeFailure(miss, NO_LOGO_TTL)
                    return@withLock saved
                }
                val (sourceUrl, imageUrl) = urls
                val response = request(imageUrl)
                if (response.status != 200 || !response.contentType.startsWith("image/", true)) {
                    throw IOException("Apple Music artist logo unavailable: ${response.status}")
                }
                val bitmap = decode(response.bytes) ?: throw IOException("Invalid artist logo")
                currentCoroutineContext().ensureActive()
                val logo = ArtistLogo(bitmap, sourceUrl)
                logos.put(key, logo)
                saveLogo(file, sourceUrl, response.bytes)
                miss.delete()
                logo
            } catch (_: IOException) {
                currentCoroutineContext().ensureActive()
                writeFailure(miss, RETRY_TTL)
                saved
            } catch (_: JSONException) {
                currentCoroutineContext().ensureActive()
                writeFailure(miss, RETRY_TTL)
                saved
            }
        }
    }

    private fun key(name: String, storefront: String) =
        "$storefront:${ArtistNameUtils.cacheKey(name)}"

    private fun imageFile(context: Context, key: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return File(File(context.applicationContext.cacheDir, "apple_artist_wordmarks"), "$digest.logo")
    }

    private fun missFile(file: File): File = File(file.parentFile, "${file.nameWithoutExtension}.miss")

    private fun fresh(file: File): Boolean =
        file.isFile && clock() - file.lastModified() in 0 until LOGO_TTL

    private fun readLogo(file: File): ArtistLogo? = runCatching {
        if (!file.isFile) return@runCatching null
        DataInputStream(AtomicFile(file).openRead()).use { input ->
            val source = input.readUTF()
            if (!isApplePortraitResource(source) || URI(source).host != "music.apple.com") {
                return@use null
            }
            val size = input.readInt()
            if (size !in 1..MAX_LOGO_BYTES) return@use null
            val bytes = ByteArray(size)
            input.readFully(bytes)
            decode(bytes)?.let { ArtistLogo(it, source) }
        }
    }.getOrNull()

    private fun saveLogo(file: File, source: String, bytes: ByteArray) {
        runCatching {
            val disk = AtomicFile(file)
            val stream = disk.startWrite()
            try {
                val output = DataOutputStream(stream)
                output.writeUTF(source)
                output.writeInt(bytes.size)
                output.write(bytes)
                disk.finishWrite(stream)
            } catch (error: IOException) {
                disk.failWrite(stream)
                throw error
            }
            file.setLastModified(clock())
            trim(file, "logo")
        }
    }

    private fun failureUntil(file: File): Long =
        runCatching { file.readText().toLong() }.getOrDefault(0L)

    private fun writeFailure(file: File, ttl: Long) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText((clock() + ttl).toString())
            trim(file, "miss")
        }
    }

    private fun trim(file: File, extension: String) {
        file.parentFile?.listFiles { candidate -> candidate.extension == extension }
            ?.sortedByDescending(File::lastModified)?.drop(APPLE_ARTIST_PREFETCH_LIMIT)
            ?.forEach(File::delete)
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        if (bytes.size !in 1..MAX_LOGO_BYTES) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..1100 || bounds.outHeight !in 1..1100) return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }
}

private const val MAX_LOGO_BYTES = 2 * 1024 * 1024
private const val LOGO_TTL = 30L * 24 * 60 * 60 * 1_000
private const val NO_LOGO_TTL = 6L * 60 * 60 * 1_000
private const val RETRY_TTL = 2L * 60 * 1_000
