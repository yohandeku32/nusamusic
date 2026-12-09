package com.yohandeku32.nusamusic.data

import android.content.Context
import com.yohandeku32.nusamusic.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal const val APPLE_ARTIST_PREFETCH_LIMIT = 512

internal suspend fun preloadAppleArtistLibrary(
    context: Context,
    songs: List<Song>,
    awaitIdle: suspend () -> Unit
) = withContext(Dispatchers.IO) {
    awaitIdle()
    val app = context.applicationContext
    val played = PlaybackHistory.counts(PlaybackHistory.preferences(app))
    val artists = songs.asSequence()
        .map { song -> ArtistNameUtils.firstArtist(song.artist) to (played[song.uri] ?: 0L) }
        .filter { (name, _) -> buildAppleMusicPortraitUrl(name) != null }
        .groupingBy { (name, _) -> ArtistNameUtils.cacheKey(name) }
        .fold("" to 0L) { (name, total), (artist, count) ->
            name.ifEmpty { artist } to (total + count)
        }.values.sortedByDescending { it.second }
        .take(APPLE_ARTIST_PREFETCH_LIMIT).map { it.first }

    if (artists.isEmpty()) return@withContext
    while (true) {
        for ((index, artist) in artists.withIndex()) {
            currentCoroutineContext().ensureActive()
            if (index % 8 == 0) awaitIdle()
            val needsPhoto = !AppleArtistPortraitLoader.hasPrefetched(app, artist)
            val needsLogo = !ArtistLogoLoader.hasPrefetched(app, artist)
            if (!needsPhoto && !needsLogo) continue
            awaitIdle()
            if (!AppleArtistPortraitLoader.reserveArtistPrefetch(app, artist)) continue
            if (needsPhoto) AppleArtistPortraitLoader.load(app, artist)
            if (needsLogo) ArtistLogoLoader.load(app, artist)
            delay(250L)
        }
        // Resume later after transient failures or when a new daily
        // prefetch allowance becomes available.
        delay(15 * 60 * 1_000L)
    }
}
