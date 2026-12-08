package com.yohandeku32.nusamusic.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.SystemClock
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

internal data class ArtistLogo(val bitmap: Bitmap, val sourceUrl: String, val darkMonochrome: Boolean)

internal object ArtistLogoLoader {
    private const val Wikidata = "www.wikidata.org"
    private const val Commons = "commons.wikimedia.org"
    private const val Upload = "upload.wikimedia.org"
    private const val MaxBytes = 1_500_000
    private const val HindiaLogoUrl =
        "https://images.squarespace-cdn.com/content/v1/674b29aedcab3e30b082980a/" +
            "94ba74ae-a90f-43f4-a9fc-870cdd110153/logo%2Bhindia%2Bbaru%2Bitem.png?format=750w"
    private val entityId = Regex("Q[1-9][0-9]*")
    private val spaces = Regex("\\s+")
    private val logos = object : LruCache<String, ArtistLogo>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ArtistLogo): Int = value.bitmap.byteCount
    }
    private val retryAfter = LruCache<String, Long>(128)
    private val lookup = Mutex()

    fun cached(name: String): ArtistLogo? = logos.get(nameKey(name))

    suspend fun load(name: String): ArtistLogo? = withContext(Dispatchers.IO) {
        val key = nameKey(name)
        if (key.isBlank() || key.length > 180) return@withContext null
        lookup.withLock {
            logos.get(key)?.let { return@withLock it }
            if (SystemClock.elapsedRealtime() < (retryAfter.get(key) ?: 0L)) return@withLock null
            try {
                val logo = publishedLogo(key) ?: findLogo(name, key)
                currentCoroutineContext().ensureActive()
                if (logo != null) logos.put(key, logo)
                else retryAfter.put(key, SystemClock.elapsedRealtime() + 6 * 60 * 60 * 1000L)
                logo
            } catch (_: IOException) {
                retryAfter.put(key, SystemClock.elapsedRealtime() + 2 * 60 * 1000L)
                null
            } catch (_: JSONException) {
                retryAfter.put(key, SystemClock.elapsedRealtime() + 2 * 60 * 1000L)
                null
            }
        }
    }

    private suspend fun publishedLogo(key: String): ArtistLogo? {
        if (key != "hindia") return null
        // ZAM Consultant publishes Hindia's wordmark in its client gallery.
        return try {
            readLogo(HindiaLogoUrl, "https://www.zamconsultant.com/")
        } catch (_: IOException) {
            null
        }
    }

    private suspend fun findLogo(name: String, key: String): ArtistLogo? {
        val matches = json(
            Wikidata, "action" to "wbsearchentities", "search" to name, "type" to "item",
            "language" to if (Locale.getDefault().language == "id") "id" else "en", "limit" to "12"
        ).optJSONArray("search").objects()
        val ids = matches.filter {
            key == nameKey(it.optString("label")) ||
                key == nameKey(it.optJSONObject("match")?.optString("text").orEmpty())
        }.map { it.optString("id") }.filter(entityId::matches).distinct()
        if (ids.isEmpty()) return null

        val entities = json(
            Wikidata, "action" to "wbgetentities", "ids" to ids.joinToString("|"), "props" to "claims"
        ).getJSONObject("entities")
        val artist = ids.mapNotNull { entities.optJSONObject(it)?.optJSONObject("claims") }
            .filter { it.optJSONArray("P434").objects().any { claim -> claim.optString("rank") != "deprecated" } }
            .singleOrNull() ?: return null

        val files = artist.optJSONArray("P154").objects()
            .filter { it.optString("rank") != "deprecated" }
            .sortedBy { it.optString("rank") != "preferred" }
            .mapNotNull { it.optJSONObject("mainsnak")?.optJSONObject("datavalue")?.opt("value") as? String }
            .filter { it.isNotBlank() && '|' !in it }
            .distinct().take(4)
        if (files.isEmpty()) return null

        val pages = json(
            Commons, "action" to "query", "prop" to "imageinfo",
            "titles" to files.joinToString("|") { "File:$it" }, "iiprop" to "url|extmetadata",
            "iiurlwidth" to "960", "iiextmetadatafilter" to "LicenseShortName", "redirects" to "1"
        ).getJSONObject("query").optJSONArray("pages").objects()
        val order = files.mapIndexed { index, file -> nameKey("File:$file") to index }.toMap()
        for (page in pages.sortedBy { order[nameKey(it.optString("title"))] ?: files.size }) {
            val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val license = info.optJSONObject("extmetadata")?.optJSONObject("LicenseShortName")
                ?.optString("value").orEmpty()
            if (license != "Public domain" && license != "CC0") continue
            val source = info.optString("descriptionurl")
            val thumbnail = info.optString("thumburl").ifBlank { info.optString("url") }
            if (!isHttpsHost(source, Commons) || !isHttpsHost(thumbnail, Upload)) continue
            readLogo(thumbnail, source)?.let { return it }
        }
        return null
    }

    private suspend fun readLogo(imageUrl: String, sourceUrl: String): ArtistLogo? {
        val bytes = get(imageUrl)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..1100 || bounds.outHeight !in 1..1100) return null
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        return ArtistLogo(bitmap, sourceUrl, isDarkMonochrome(bitmap))
    }

    private fun nameKey(text: String) = Normalizer.normalize(text, Normalizer.Form.NFC)
        .trim().lowercase(Locale.ROOT).replace('_', ' ').replace(spaces, " ")

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun isHttpsHost(text: String, host: String): Boolean {
        val uri = Uri.parse(text)
        return uri.scheme == "https" && uri.host == host && uri.userInfo == null &&
            (uri.port == -1 || uri.port == 443)
    }

    private suspend fun json(host: String, vararg parameters: Pair<String, String>): JSONObject {
        val uri = Uri.Builder().scheme("https").authority(host).appendPath("w").appendPath("api.php")
            .appendQueryParameter("format", "json").appendQueryParameter("formatversion", "2")
        parameters.forEach { (name, value) -> uri.appendQueryParameter(name, value) }
        val body = JSONObject(get(uri.build().toString()).toString(Charsets.UTF_8))
        if (body.has("error")) throw IOException("Wikimedia API request failed")
        return body
    }

    private suspend fun get(address: String): ByteArray {
        currentCoroutineContext().ensureActive()
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 2_000
            readTimeout = 3_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "ArunaMusic/1.0 (https://github.com/yohandeku32/nusamusic)")
        }
        try {
            if (connection.responseCode != 200 || connection.contentLengthLong > MaxBytes) {
                throw IOException("Wikimedia resource unavailable")
            }
            return connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8_192)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count == -1) break
                    if (output.size() + count > MaxBytes) throw IOException("Wikimedia resource too large")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun isDarkMonochrome(bitmap: Bitmap): Boolean {
        if (!bitmap.hasAlpha()) return false
        var colored = 0
        var dark = 0
        for (y in 0 until bitmap.height step maxOf(1, bitmap.height / 40)) {
            for (x in 0 until bitmap.width step maxOf(1, bitmap.width / 60)) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.alpha(pixel) < 100) continue
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                if (maxOf(r, g, b) > 100 || abs(r - g) + abs(g - b) > 40) colored++ else dark++
            }
        }
        return dark > 0 && colored == 0
    }
}
