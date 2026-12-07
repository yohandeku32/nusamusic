package com.yohandeku32.nusamusic.playback

import android.content.ContentResolver
import android.net.Uri
import android.webkit.MimeTypeMap
import fi.iki.elonen.NanoHTTPD
import java.io.ByteArrayInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** A LAN endpoint scoped to one Cast receiver and to URIs explicitly added to its queue. */
internal class CastTrackServer(private val resolver: ContentResolver) : AutoCloseable {
    private val tracksByPath = ConcurrentHashMap<String, Uri>()
    private val pathsByTrack = ConcurrentHashMap<Uri, String>()
    private val mediaTypes = ConcurrentHashMap<Uri, String>()
    private var server: NanoHTTPD? = null
    private var origin: String? = null

    @Synchronized
    @Throws(IOException::class)
    fun start(receiver: InetAddress) {
        close()
        val address = DatagramSocket().use { socket ->
            socket.connect(receiver, 9)
            socket.localAddress
        }
        if (address !is Inet4Address || address.isAnyLocalAddress || address.isLoopbackAddress) {
            throw IOException("No local IPv4 route to the receiver")
        }
        val receiverHost = receiver.hostAddress
        val localServer = object : NanoHTTPD(address.hostAddress, 0) {
            override fun serve(session: IHTTPSession): Response {
                if (session.remoteIpAddress != receiverHost) return notFound()
                val track = tracksByPath[session.uri] ?: return notFound()
                return when (session.method) {
                    Method.GET, Method.HEAD -> respondWithTrack(session, track)
                    Method.OPTIONS -> withCastHeaders(newFixedLengthResponse(Response.Status.OK, null, ""))
                    else -> newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED, null, "")
                }
            }
        }
        localServer.start(5_000, true)
        server = localServer
        origin = "http://${address.hostAddress}:${localServer.listeningPort}"
    }

    @Synchronized
    fun urlFor(uri: Uri): Uri {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT)
        val host = checkNotNull(origin)
        val path = pathsByTrack.computeIfAbsent(uri) {
            "/track/${UUID.randomUUID()}".also { path -> tracksByPath[path] = uri }
        }
        return Uri.parse(host + path)
    }

    @Synchronized
    fun originalUri(url: Uri): Uri? {
        val host = origin ?: return null
        if (!url.toString().startsWith("$host/")) return null
        return url.path?.let(tracksByPath::get)
    }

    fun mimeType(uri: Uri): String = mediaTypes.computeIfAbsent(uri) {
        runCatching { resolver.getType(uri) }.getOrNull()?.takeUnless { it.endsWith("/*") }
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(
                uri.lastPathSegment.orEmpty().substringAfterLast('.', "").lowercase()
            )
            ?: "application/octet-stream"
    }

    private fun respondWithTrack(session: NanoHTTPD.IHTTPSession, uri: Uri): NanoHTTPD.Response {
        val descriptor = try {
            resolver.openAssetFileDescriptor(uri, "r")
        } catch (_: Exception) {
            null
        } ?: return notFound()
        val totalLength = descriptor.length
        val header = session.headers["range"]
        val range = if (totalLength >= 0 && header != null) castByteRange(header, totalLength) else null
        if (totalLength >= 0 && header != null && range == null) {
            descriptor.close()
            return withCastHeaders(
                NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.RANGE_NOT_SATISFIABLE, null, "")
                    .apply { addHeader("Content-Range", "bytes */$totalLength") }
            )
        }

        val first = range?.first ?: 0L
        val length = if (range != null) range.last - first + 1 else totalLength
        val mime = mimeType(uri)
        val status = if (range == null) NanoHTTPD.Response.Status.OK else NanoHTTPD.Response.Status.PARTIAL_CONTENT
        val response = try {
            if (session.method == NanoHTTPD.Method.HEAD) {
                descriptor.close()
                NanoHTTPD.newFixedLengthResponse(status, mime, ByteArrayInputStream(byteArrayOf()), length.coerceAtLeast(0))
            } else {
                // AutoCloseInputStream releases the asset descriptor when NanoHTTPD closes the response.
                val stream = descriptor.createInputStream()
                advance(stream, first)
                if (length >= 0) NanoHTTPD.newFixedLengthResponse(status, mime, stream, length)
                else NanoHTTPD.newChunkedResponse(status, mime, stream)
            }
        } catch (_: IOException) {
            runCatching { descriptor.close() }
            return notFound()
        }
        if (totalLength >= 0) response.addHeader("Accept-Ranges", "bytes")
        if (range != null) response.addHeader("Content-Range", "bytes $first-${range.last}/$totalLength")
        return withCastHeaders(response)
    }

    private fun advance(stream: InputStream, bytes: Long) {
        var left = bytes
        while (left > 0) {
            val skipped = stream.skip(left)
            if (skipped > 0) left -= skipped
            else if (stream.read() < 0) throw EOFException("Requested range exceeds the file")
            else left--
        }
    }

    @Synchronized
    override fun close() {
        server?.stop()
        server = null
        origin = null
        tracksByPath.clear()
        pathsByTrack.clear()
        mediaTypes.clear()
    }

    private fun notFound() =
        NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.NOT_FOUND, null, "")

    private fun withCastHeaders(response: NanoHTTPD.Response): NanoHTTPD.Response = response.apply {
        addHeader("Access-Control-Allow-Origin", "*")
        addHeader("Access-Control-Allow-Methods", "GET, HEAD, OPTIONS")
        addHeader("Access-Control-Allow-Headers", "Range, Content-Type")
        addHeader("Access-Control-Expose-Headers", "Accept-Ranges, Content-Length, Content-Range")
    }
}

internal fun castByteRange(header: String, length: Long): LongRange? {
    if (length <= 0 || !header.startsWith("bytes=")) return null
    val range = header.removePrefix("bytes=").split('-', limit = 2)
    if (range.size != 2) return null
    val (start, end) = range
    if (start.isEmpty()) {
        val suffix = end.toLongOrNull()?.takeIf { it > 0 } ?: return null
        return (length - suffix.coerceAtMost(length))..(length - 1)
    }
    val first = start.toLongOrNull()?.takeIf { it in 0 until length } ?: return null
    val last = if (end.isEmpty()) length - 1 else end.toLongOrNull() ?: return null
    if (last < first) return null
    return first..last.coerceAtMost(length - 1)
}
