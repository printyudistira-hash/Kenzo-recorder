package com.example.recorder

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

data class VideoTrimSpec(
    val sourceUri: Uri,
    val outputFile: File,
    val startMs: Long,
    val endMs: Long,
    val removeAudio: Boolean
)

object VideoTrimmer {

    suspend fun extractThumbnailStrip(
        context: Context,
        sourceUri: Uri,
        frameCount: Int = 8
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (frameCount <= 0) return@withContext emptyList()
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            if (sourceUri.scheme == "file" && sourceUri.path != null) {
                retriever.setDataSource(sourceUri.path)
            } else {
                retriever.setDataSource(context, sourceUri)
            }
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (durationMs <= 0L) {
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let {
                    frames.add(scaleDownThumbnail(it))
                }
                return@withContext frames
            }

            val stepUs = (durationMs * 1000L) / frameCount.coerceAtLeast(1)
            for (i in 0 until frameCount) {
                val timeUs = (i * stepUs + stepUs / 2L).coerceAtMost((durationMs * 1000L).coerceAtLeast(0L))
                val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                if (raw != null) {
                    frames.add(scaleDownThumbnail(raw))
                }
            }
        } catch (_: Exception) {
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
        frames
    }

    private fun scaleDownThumbnail(source: Bitmap): Bitmap {
        val targetHeight = 96
        val ratio = source.width.toFloat() / source.height.coerceAtLeast(1).toFloat()
        val targetWidth = (targetHeight * ratio).toInt().coerceIn(48, 200)
        return if (source.height > targetHeight) {
            val scaled = Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
            if (scaled !== source) source.recycle()
            scaled
        } else {
            source
        }
    }

    /**
     * Performs a fast lossless MP4 trim and/or audio track removal from any
     * file:// or content:// (MediaStore/SAF) source URI.
     */
    suspend fun trimAndProcess(context: Context, spec: VideoTrimSpec): Boolean = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            if (spec.sourceUri.scheme == "file" && spec.sourceUri.path != null) {
                extractor.setDataSource(spec.sourceUri.path!!)
            } else {
                extractor.setDataSource(context, spec.sourceUri, null)
            }
            val trackCount = extractor.trackCount
            if (trackCount <= 0) return@withContext false

            muxer = MediaMuxer(spec.outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val trackMap = HashMap<Int, Int>()
            var maxBufferSize = 1024 * 1024
            var videoExtractorIndex = -1
            var rotationDegrees = 0

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                val isVideo = mime.startsWith("video/")
                val isAudio = mime.startsWith("audio/")

                if (isVideo || (isAudio && !spec.removeAudio)) {
                    extractor.selectTrack(i)
                    val dstIndex = muxer.addTrack(format)
                    trackMap[i] = dstIndex
                    if (isVideo) {
                        videoExtractorIndex = i
                        if (format.containsKey(MediaFormat.KEY_ROTATION)) {
                            rotationDegrees = format.getInteger(MediaFormat.KEY_ROTATION)
                        }
                    }
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        val size = format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                        if (size > maxBufferSize) maxBufferSize = size
                    }
                }
            }

            if (trackMap.isEmpty()) return@withContext false
            if (rotationDegrees != 0) {
                muxer.setOrientationHint(rotationDegrees)
            }

            val startUs = (spec.startMs * 1000L).coerceAtLeast(0L)
            val endUs = (spec.endMs * 1000L)

            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val actualStartUs = extractor.sampleTime.coerceAtLeast(0L)
            val buffer = ByteBuffer.allocate(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()
            val trackOffsets = HashMap<Int, Long>()

            muxer.start()
            muxerStarted = true

            var sawVideoFrame = videoExtractorIndex < 0

            while (true) {
                val sampleTrack = extractor.sampleTrackIndex
                if (sampleTrack < 0) break

                val sampleTimeUs = extractor.sampleTime
                if (endUs > 0L && sampleTimeUs > endUs) {
                    if (sampleTrack == videoExtractorIndex) break
                    extractor.advance()
                    continue
                }

                val dstTrack = trackMap[sampleTrack]
                if (dstTrack == null) {
                    extractor.advance()
                    continue
                }

                if (sampleTrack == videoExtractorIndex) {
                    val isSync = (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                    if (!sawVideoFrame) {
                        if (!isSync && sampleTimeUs < startUs) {
                            extractor.advance()
                            continue
                        }
                        sawVideoFrame = true
                    }
                } else if (!sawVideoFrame) {
                    extractor.advance()
                    continue
                }

                buffer.clear()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                val baseOffset = trackOffsets.getOrPut(sampleTrack) { sampleTimeUs.coerceAtLeast(actualStartUs) }
                val normalizedPts = (sampleTimeUs - baseOffset).coerceAtLeast(0L)

                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = normalizedPts
                bufferInfo.flags = extractor.sampleFlags

                muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                extractor.advance()
            }

            spec.outputFile.exists() && spec.outputFile.length() > 0L
        } catch (_: Exception) {
            try {
                spec.outputFile.delete()
            } catch (_: Exception) {
            }
            false
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {
            }
            if (muxerStarted) {
                try {
                    muxer?.stop()
                } catch (_: Exception) {
                }
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
        }
    }
}
