package it.capracotta.cams

import android.graphics.Bitmap
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Estrae un fotogramma JPEG dall'ultimo segmento del flusso HLS live di una webcam. */
object LiveFrameGrabber {

    fun grabJpeg(webcam: Webcam): ByteArray {
        val streamUrl = webcam.liveStreamUrl ?: error("Flusso live non configurato")
        val referrer = webcam.liveStreamReferrer ?: webcam.pageUrl
        val segment = latestSegment(streamUrl, referrer)

        val retriever = MediaMetadataRetriever()
        val frame: Bitmap? = try {
            retriever.setDataSource(ByteArrayMediaDataSource(segment))
            retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime()
        } finally {
            retriever.release()
        }
        val bitmap = frame ?: error("Nessun fotogramma nel segmento live")

        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    private fun latestSegment(playlistUrl: String, referrer: String): ByteArray {
        var url = playlistUrl
        var text = fetchBytes(url, referrer).toString(Charsets.UTF_8)
        if ("#EXT-X-STREAM-INF" in text) {
            val variant = text.lineSequence().map { it.trim() }.first { it.isNotEmpty() && !it.startsWith("#") }
            url = resolve(url, variant)
            text = fetchBytes(url, referrer).toString(Charsets.UTF_8)
        }

        val segmentUri = text.lineSequence()
            .map { it.trim() }
            .lastOrNull { it.isNotEmpty() && !it.startsWith("#") }
            ?: error("Playlist senza segmenti")
        val initUri = Regex("""#EXT-X-MAP:URI="([^"]+)"""").find(text)?.groupValues?.get(1)

        val init = initUri?.let { fetchBytes(resolve(url, it), referrer) } ?: ByteArray(0)
        val segment = fetchBytes(resolve(url, segmentUri), referrer)
        return init + segment
    }

    private fun resolve(base: String, relative: String): String =
        URL(URL(base), relative).toString()

    private fun fetchBytes(url: String, referrer: String): ByteArray {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", WebcamScraper.USER_AGENT)
            setRequestProperty("Referer", referrer)
        }
        try {
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    private class ByteArrayMediaDataSource(private val data: ByteArray) : MediaDataSource() {
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= data.size) return -1
            val count = minOf(size.toLong(), data.size - position).toInt()
            System.arraycopy(data, position.toInt(), buffer, offset, count)
            return count
        }

        override fun getSize(): Long = data.size.toLong()

        override fun close() = Unit
    }
}
