package com.yohandeku32.nusamusic.data

import android.util.LruCache
import com.yohandeku32.nusamusic.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

internal object AppleSongwriterLoader {
    private data class Entry(val credits: SongCredits, val expiresAt: Long)
    private val cache = LruCache<String, Entry>(160)

    fun cached(song: Song): SongCredits? = cache.get(key(song, appleArtistWordmarkStorefront()))
        ?.takeIf { it.expiresAt > System.currentTimeMillis() }?.credits

    suspend fun load(song: Song): SongCredits = withContext(Dispatchers.IO) {
        val artist = ArtistNameUtils.firstArtist(song.artist)
        if (song.title.isBlank() || buildAppleMusicPortraitUrl(artist) == null) {
            return@withContext SongCredits()
        }

        val storefront = appleArtistWordmarkStorefront()
        val cacheKey = key(song, storefront)
        cache.get(cacheKey)?.takeIf { it.expiresAt > System.currentTimeMillis() }?.let {
            return@withContext it.credits
        }

        val credits = try {
            val term = URLEncoder.encode("$artist ${song.title}", "UTF-8")
            val region = storefront.uppercase(Locale.ROOT)
            val response = requestAppleArtistResource(
                "https://itunes.apple.com/search?entity=song&media=music&country=$region&limit=20&term=$term"
            )
            if (response.status != 200) return@withContext SongCredits()
            val matches = matchedAppleSongIds(response.bytes.toString(Charsets.UTF_8), song)
            matches.firstNotNullOfOrNull { id ->
                val page = requestAppleArtistResource("https://music.apple.com/$storefront/song/$id")
                if (page.status != 200) null
                else appleSongCreditsFromPage(page.bytes.toString(Charsets.UTF_8), id)
                    .takeIf { !it.isEmpty }
            } ?: SongCredits()
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            return@withContext SongCredits()
        } catch (_: JSONException) {
            return@withContext SongCredits()
        }
        currentCoroutineContext().ensureActive()
        val ttl = if (credits.isEmpty) 10 * 60_000L else 24 * 60 * 60_000L
        cache.put(cacheKey, Entry(credits, System.currentTimeMillis() + ttl))
        credits
    }

    private fun key(song: Song, storefront: String) =
        listOf(storefront, song.title, song.artist, song.album, song.durationMs.toString()).joinToString("\u0000")
}

private fun normalizedCreditTag(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

internal fun matchedAppleSongIds(search: String, song: Song): List<String> {
    val title = normalizedCreditTag(song.title)
    val artist = normalizedCreditTag(ArtistNameUtils.firstArtist(song.artist))
    val album = normalizedCreditTag(song.album).removeSuffix(" single")
    if (title.isBlank() || artist.isBlank()) return emptyList()
    val candidates = JSONObject(search).optJSONArray("results").objects().filter { track ->
        val duration = track.optLong("trackTimeMillis")
        track.optString("kind") == "song" &&
            track.optLong("trackId") > 0 &&
            normalizedCreditTag(track.optString("trackName")) == title &&
            normalizedCreditTag(ArtistNameUtils.firstArtist(track.optString("artistName"))) == artist &&
            (song.durationMs <= 0 || (duration > 0 && kotlin.math.abs(duration - song.durationMs) <= 5_000L))
    }
    val ranked = candidates.sortedWith(
        compareByDescending<JSONObject> {
            album.isNotBlank() && normalizedCreditTag(it.optString("collectionName")).removeSuffix(" single") == album
        }.thenBy { kotlin.math.abs(it.optLong("trackTimeMillis") - song.durationMs) }
    )
    return ranked.map { it.optLong("trackId").toString() }.distinct().take(2).toList()
}

internal fun appleSongCreditsFromPage(html: String, songId: String): SongCredits {
    val writers = linkedSetOf<String>()
    val composers = linkedSetOf<String>()
    val publishers = linkedSetOf<String>()
    val pages = appleMusicServerData(html) ?: return SongCredits()
    for (page in pages) {
        val entries = page.optJSONArray("data").objects()
        for (entry in entries) {
            val sections = entry.optJSONObject("data")?.optJSONArray("sections").objects().toList()
            val header = sections.firstOrNull { it.optString("itemKind") == "songDetailHeader" }
                ?.optJSONArray("items")?.optJSONObject(0)
            val resolvedId = header?.optJSONObject("contentDescriptor")
                ?.optJSONObject("identifiers")?.optString("storeAdamID")
            if (resolvedId != songId) continue
            for (section in sections.filter { it.optString("itemKind") == "songDetailItemLockup" }) {
                for (credit in section.optJSONArray("items").objects()) {
                    val name = credit.optString("name", "").trim().takeIf { it.isNotBlank() && !it.equals("null", true) }
                        ?: continue
                    val roles = credit.optJSONArray("roleNames") ?: continue
                    for (index in 0 until roles.length()) {
                        when (roles.optString(index).lowercase(Locale.ROOT)) {
                            "songwriter" -> writers.add(name)
                            "composer", "composer lyricist" -> composers.add(name)
                            "publisher", "music publisher" -> publishers.add(name)
                        }
                    }
                }
            }
        }
    }
    return SongCredits(songwriters = (writers + composers).toList(), publishers = publishers.toList())
}
