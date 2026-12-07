package com.yohandeku32.nusamusic.playback

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.cast.DefaultMediaItemConverter
import androidx.media3.cast.MediaItemConverter
import androidx.media3.cast.RemoteCastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlayerTransferState
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import com.google.android.gms.cast.MediaQueueItem
import com.google.android.gms.cast.framework.CastContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(UnstableApi::class)
internal class LocalCastPlayback private constructor(
    private val context: Context,
    private val session: MediaSession,
    private val localPlayer: () -> Player?,
    private val beforeTransfer: () -> Unit,
    private val castContext: CastContext
) : SessionAvailabilityListener, AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val server = CastTrackServer(context.contentResolver)
    private val converter = DefaultMediaItemConverter()
    private val remote = RemoteCastPlayer.Builder(context)
        .setMediaItemConverter(object : MediaItemConverter {
            override fun toMediaQueueItem(mediaItem: MediaItem): MediaQueueItem {
                val uri = mediaItem.localConfiguration?.uri
                val resolved = if (uri?.scheme == "content") {
                    mediaItem.buildUpon()
                        .setUri(server.urlFor(uri))
                        .setMimeType(server.mimeType(uri))
                        .setMediaMetadata(mediaItem.mediaMetadata.buildUpon()
                            .setMediaType(androidx.media3.common.MediaMetadata.MEDIA_TYPE_MUSIC)
                            .build())
                        .build()
                } else mediaItem
                return converter.toMediaQueueItem(resolved)
            }

            override fun toMediaItem(mediaQueueItem: MediaQueueItem): MediaItem {
                val item = converter.toMediaItem(mediaQueueItem)
                val original = item.localConfiguration?.uri?.let(server::originalUri)
                return if (original == null) item else item.buildUpon().setUri(original).build()
            }
        }).build()
    private var pendingTransfer: Job? = null
    private var lastLocalState: PlayerTransferState? = null

    init {
        remote.setSessionAvailabilityListener(this)
        if (remote.isCastSessionAvailable) onCastSessionAvailable()
    }

    override fun onCastSessionAvailable() {
        pendingTransfer?.cancel()
        if (session.player === remote) return
        val source = localPlayer() ?: return
        val receiver = castContext.sessionManager.currentCastSession?.castDevice?.inetAddress
        if (receiver == null) {
            showUnavailable()
            return
        }
        val candidateItems = PlayerTransferState.fromPlayer(source).mediaItems
        pendingTransfer = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    server.start(receiver)
                    candidateItems.forEach { item ->
                        ensureActive()
                        item.localConfiguration?.uri?.takeIf { it.scheme == "content" }?.let(server::mimeType)
                    }
                }
                if (!remote.isCastSessionAvailable) {
                    server.close()
                    return@launch
                }
                val activeLocal = localPlayer() ?: return@launch
                beforeTransfer()
                val state = PlayerTransferState.fromPlayer(activeLocal)
                lastLocalState = state
                if (state.mediaItems.isNotEmpty()) {
                    state.setToPlayer(remote)
                    if (activeLocal.playbackState != Player.STATE_IDLE) remote.prepare()
                }
                activeLocal.stop()
                session.player = remote
            } catch (error: java.io.IOException) {
                Log.w("ArunaCast", "Could not start the track server", error)
                showUnavailable()
            } catch (error: IllegalStateException) {
                Log.w("ArunaCast", "Could not transfer playback", error)
                showUnavailable()
            }
        }
    }

    override fun onCastSessionUnavailable() {
        pendingTransfer?.cancel()
        pendingTransfer = null
        if (session.player === remote) {
            localPlayer()?.let { local ->
                val remoteState = PlayerTransferState.fromPlayer(remote)
                val state = if (remoteState.mediaItems.isNotEmpty()) remoteState else lastLocalState
                state?.setToPlayer(local)
                if (state?.mediaItems?.isNotEmpty() == true) local.prepare()
                session.player = local
            }
        }
        lastLocalState = null
        server.close()
    }

    private fun showUnavailable() {
        server.close()
        castContext.sessionManager.endCurrentSession(true)
        val message = if (Locale.getDefault().language == "id")
            "Cast gagal tersambung. Periksa Wi-Fi perangkat." else "Couldn't start casting. Check the device's Wi-Fi."
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    override fun close() {
        scope.cancel()
        remote.setSessionAvailabilityListener(null)
        localPlayer()?.let { if (session.player === remote) session.player = it }
        remote.release()
        server.close()
    }

    companion object {
        fun create(
            context: Context,
            session: MediaSession,
            localPlayer: () -> Player?,
            beforeTransfer: () -> Unit
        ): LocalCastPlayback? = try {
            LocalCastPlayback(context, session, localPlayer, beforeTransfer, CastContext.getSharedInstance(context))
        } catch (error: Exception) {
            Log.w("ArunaCast", "Cast services unavailable", error)
            null
        }
    }
}
