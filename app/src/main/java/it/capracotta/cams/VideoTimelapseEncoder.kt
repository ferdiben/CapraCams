package it.capracotta.cams

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.view.Surface
import androidx.core.graphics.withClip
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object VideoTimelapseEncoder {

    fun encode(
        frameFiles: List<File>,
        outputFile: File,
        fps: Int,
        onProgress: (percent: Int) -> Unit,
    ) {
        val validFrames = frameFiles.filter { decodeBounds(it) != null }
        require(validFrames.size >= 2) { "Servono almeno 2 fotogrammi validi per creare il timelapse" }

        val firstBounds = decodeBounds(validFrames.first())
            ?: error("Impossibile leggere il primo fotogramma")
        val (videoWidth, videoHeight) = computeVideoSize(firstBounds.first, firstBounds.second)

        val tempOutput = File(
            outputFile.parentFile ?: error("Directory di output non valida"),
            "${outputFile.name}.tmp",
        )
        if (tempOutput.exists()) tempOutput.delete()
        if (outputFile.exists()) outputFile.delete()

        val format = MediaFormat.createVideoFormat(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            videoWidth,
            videoHeight,
        ).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface,
            )
            setInteger(MediaFormat.KEY_BIT_RATE, 3_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var inputSurface: Surface? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1
        val bufferInfo = MediaCodec.BufferInfo()
        val frameDurationUs = 1_000_000L / fps.coerceAtLeast(1)
        var outputFrameIndex = 0L
        var lastPtsUs = -1L

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) {
                encoder.signalEndOfInputStream()
            }
            val timeoutUs = if (endOfStream) 10_000L else 0L
            var eosRetries = 0
            while (true) {
                val outputIndex = encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
                when {
                    outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream || ++eosRetries > 250) break
                    }

                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        check(!muxerStarted) { "Formato output cambiato dopo l'avvio del muxer" }
                        val activeMuxer = MediaMuxer(
                            tempOutput.absolutePath,
                            MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
                        )
                        trackIndex = activeMuxer.addTrack(encoder.outputFormat)
                        activeMuxer.start()
                        muxer = activeMuxer
                        muxerStarted = true
                    }

                    outputIndex >= 0 -> {
                        val encodedData = encoder.getOutputBuffer(outputIndex)
                        if (encodedData != null) {
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                bufferInfo.size = 0
                            }
                            if ((bufferInfo.size > 0) && muxerStarted) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)

                                val ptsUs = max(lastPtsUs + 1L, outputFrameIndex * frameDurationUs)
                                lastPtsUs = ptsUs
                                outputFrameIndex++

                                bufferInfo.presentationTimeUs = ptsUs
                                muxer?.writeSampleData(trackIndex, encodedData, bufferInfo)
                            }
                        }
                        encoder.releaseOutputBuffer(outputIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }
        }

        var succeeded = false
        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            validFrames.forEachIndexed { index, file ->
                val bitmap = decodeSampledBitmap(file, videoWidth, videoHeight)
                if (bitmap != null) {
                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        drawScaledFrame(canvas, bitmap, videoWidth, videoHeight, paint)
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                        bitmap.recycle()
                    }
                    Thread.sleep(12L)
                    drainEncoder(endOfStream = false)
                }
                val percent = (((index + 1) * 100f) / validFrames.size).roundToInt().coerceIn(0, 99)
                onProgress(percent)
            }

            drainEncoder(endOfStream = true)
            succeeded = true
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            runCatching { inputSurface?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            if (!succeeded) {
                runCatching { tempOutput.delete() }
            }
        }

        check(tempOutput.exists() && tempOutput.length() > 0L) {
            "File video vuoto o non generato"
        }
        if (!tempOutput.renameTo(outputFile)) {
            tempOutput.copyTo(outputFile, overwrite = true)
            tempOutput.delete()
        }
        onProgress(100)
    }

    private fun drawScaledFrame(
        canvas: Canvas,
        bitmap: Bitmap,
        targetW: Int,
        targetH: Int,
        paint: Paint,
    ) {
        canvas.drawColor(Color.BLACK)
        val scale = min(
            targetW.toFloat() / bitmap.width.toFloat(),
            targetH.toFloat() / bitmap.height.toFloat(),
        )
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val left = (targetW - drawW) / 2f
        val top = (targetH - drawH) / 2f
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postTranslate(left, top)
        }
        canvas.withClip(RectF(0f, 0f, targetW.toFloat(), targetH.toFloat())) {
            drawBitmap(bitmap, matrix, paint)
        }
    }

    private fun decodeBounds(file: File): Pair<Int, Int>? {
        if (!file.exists() || file.length() <= 0L) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        return if (opts.outWidth > 0 && opts.outHeight > 0) {
            opts.outWidth to opts.outHeight
        } else {
            null
        }
    }

    private fun decodeSampledBitmap(file: File, reqW: Int, reqH: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null

        var sampleSize = 1
        while (opts.outWidth / (sampleSize * 2) >= reqW && opts.outHeight / (sampleSize * 2) >= reqH) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }

    private fun computeVideoSize(srcW: Int, srcH: Int): Pair<Int, Int> {
        val maxW = 1280
        val maxH = 720
        val scale = min(1f, min(maxW.toFloat() / srcW, maxH.toFloat() / srcH))
        val rawW = (srcW * scale).roundToInt().coerceAtLeast(320)
        val rawH = (srcH * scale).roundToInt().coerceAtLeast(240)
        val alignedW = (rawW / 16) * 16
        val alignedH = (rawH / 16) * 16
        return alignedW.coerceAtLeast(320) to alignedH.coerceAtLeast(240)
    }
}
