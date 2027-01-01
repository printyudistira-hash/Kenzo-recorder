package com.example.recorder

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Build
import android.view.Surface
import androidx.annotation.RequiresApi
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hardware H.264 + AAC MediaCodec/MediaMuxer recorder supporting real Android 10+
 * AudioPlaybackCapture internal audio and optional PCM microphone mixing.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class MediaCodecAudioVideoRecorder(
    private val outputFile: File,
    private val width: Int,
    private val height: Int,
    private val fps: Int,
    private val videoBitrate: Int,
    private val mediaProjection: MediaProjection,
    private val includeInternalAudio: Boolean,
    private val includeMicAudio: Boolean
) {
    private val sampleRate = 44_100
    private val channelCount = 2
    private val audioBitrate = 128_000

    private var videoEncoder: MediaCodec? = null
    private var audioEncoder: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var internalAudioRecord: AudioRecord? = null
    private var micAudioRecord: AudioRecord? = null

    private var videoTrackIndex = -1
    private var audioTrackIndex = -1
    private var muxerStarted = false
    private val muxerLock = Object()

    private val isRunning = AtomicBoolean(false)
    private val isPaused = AtomicBoolean(false)

    @Volatile
    private var pauseStartNs = 0L

    @Volatile
    private var totalPausedUs = 0L

    private var hasAudioTrack = false
    private var videoDrainThread: Thread? = null
    private var audioLoopThread: Thread? = null

    var inputSurface: Surface? = null
        private set

    @SuppressLint("MissingPermission")
    fun prepareAndStart() {
        muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, videoBitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
            configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = createInputSurface()
            start()
        }

        // Try setting up requested audio capture sources
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(sampleRate * 4 / 10) // >= 100ms

        if (includeInternalAudio) {
            try {
                val playbackConfig = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()
                val audioFormat = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                    .build()
                val record = AudioRecord.Builder()
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(minBuf * 2)
                    .setAudioPlaybackCaptureConfig(playbackConfig)
                    .build()
                if (record.state == AudioRecord.STATE_INITIALIZED) {
                    internalAudioRecord = record
                } else {
                    record.release()
                }
            } catch (_: Exception) {
                internalAudioRecord = null
            }
        }

        if (includeMicAudio) {
            try {
                val record = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (record.state == AudioRecord.STATE_INITIALIZED) {
                    micAudioRecord = record
                } else {
                    record.release()
                }
            } catch (_: Exception) {
                micAudioRecord = null
            }
        }

        hasAudioTrack = internalAudioRecord != null || micAudioRecord != null

        if (hasAudioTrack) {
            val aacFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                channelCount
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, audioBitrate)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, minBuf * 2)
            }
            audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            internalAudioRecord?.startRecording()
            micAudioRecord?.startRecording()
        }

        isRunning.set(true)
        isPaused.set(false)
        totalPausedUs = 0L

        videoDrainThread = Thread({ drainVideoLoop() }, "RekamVideoDrain").apply { start() }
        if (hasAudioTrack) {
            audioLoopThread = Thread({ captureAndDrainAudioLoop(minBuf) }, "RekamAudioLoop").apply { start() }
        }
    }

    fun pause() {
        if (isPaused.compareAndSet(false, true)) {
            pauseStartNs = System.nanoTime()
        }
    }

    fun resume() {
        if (isPaused.compareAndSet(true, false)) {
            val pausedDeltaUs = (System.nanoTime() - pauseStartNs) / 1000L
            if (pausedDeltaUs > 0L) {
                totalPausedUs += pausedDeltaUs
            }
        }
    }

    fun stopAndRelease() {
        if (!isRunning.compareAndSet(true, false)) {
            cleanupResources()
            return
        }
        try {
            videoEncoder?.signalEndOfInputStream()
        } catch (_: Exception) {
        }
        try {
            videoDrainThread?.join(3000L)
        } catch (_: Exception) {
        }
        try {
            audioLoopThread?.join(3000L)
        } catch (_: Exception) {
        }
        cleanupResources()
    }

    private fun cleanupResources() {
        try {
            internalAudioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            internalAudioRecord?.release()
        } catch (_: Exception) {
        }
        internalAudioRecord = null

        try {
            micAudioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            micAudioRecord?.release()
        } catch (_: Exception) {
        }
        micAudioRecord = null

        try {
            videoEncoder?.stop()
        } catch (_: Exception) {
        }
        try {
            videoEncoder?.release()
        } catch (_: Exception) {
        }
        videoEncoder = null

        try {
            audioEncoder?.stop()
        } catch (_: Exception) {
        }
        try {
            audioEncoder?.release()
        } catch (_: Exception) {
        }
        audioEncoder = null

        synchronized(muxerLock) {
            if (muxerStarted) {
                try {
                    muxer?.stop()
                } catch (_: Exception) {
                }
                muxerStarted = false
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
            muxer = null
        }

        try {
            inputSurface?.release()
        } catch (_: Exception) {
        }
        inputSurface = null
    }

    private fun tryStartMuxerLocked() {
        if (muxerStarted) return
        val ready = videoTrackIndex >= 0 && (!hasAudioTrack || audioTrackIndex >= 0)
        if (ready) {
            muxer?.start()
            muxerStarted = true
            muxerLock.notifyAll()
        }
    }

    private fun drainVideoLoop() {
        val encoder = videoEncoder ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        var firstPtsUs = -1L

        while (true) {
            val outIndex = try {
                encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
            } catch (_: Exception) {
                break
            }
            when {
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        if (videoTrackIndex < 0) {
                            videoTrackIndex = muxer?.addTrack(encoder.outputFormat) ?: -1
                            tryStartMuxerLocked()
                        }
                    }
                }
                outIndex >= 0 -> {
                    val encoded = encoder.getOutputBuffer(outIndex)
                    val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                    val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0

                    if (!isConfig && encoded != null && bufferInfo.size > 0 && !isPaused.get()) {
                        synchronized(muxerLock) {
                            if (!muxerStarted && isRunning.get()) {
                                try {
                                    muxerLock.wait(1500L)
                                } catch (_: InterruptedException) {
                                }
                            }
                            if (muxerStarted && videoTrackIndex >= 0) {
                                val rawPts = bufferInfo.presentationTimeUs - totalPausedUs
                                if (firstPtsUs < 0L) firstPtsUs = rawPts
                                val normalizedPts = (rawPts - firstPtsUs).coerceAtLeast(0L)
                                bufferInfo.presentationTimeUs = normalizedPts
                                encoded.position(bufferInfo.offset)
                                encoded.limit(bufferInfo.offset + bufferInfo.size)
                                try {
                                    muxer?.writeSampleData(videoTrackIndex, encoded, bufferInfo)
                                } catch (_: Exception) {
                                }
                            }
                        }
                    }
                    try {
                        encoder.releaseOutputBuffer(outIndex, false)
                    } catch (_: Exception) {
                        break
                    }
                    if (isEos) break
                }
                !isRunning.get() -> {
                    // Drain finished after stop requested
                    if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) break
                }
            }
        }
    }

    private fun captureAndDrainAudioLoop(bufferSizeBytes: Int) {
        val encoder = audioEncoder ?: return
        val chunkBytes = minOf(bufferSizeBytes, 4096)
        val internalBuf = ByteArray(chunkBytes)
        val micBuf = ByteArray(chunkBytes)
        val mixedBuf = ByteArray(chunkBytes)
        val bufferInfo = MediaCodec.BufferInfo()
        val startNs = System.nanoTime()
        var totalSamplesWritten = 0L

        while (isRunning.get()) {
            val bytesInternal = internalAudioRecord?.read(internalBuf, 0, chunkBytes) ?: 0
            val bytesMic = micAudioRecord?.read(micBuf, 0, chunkBytes) ?: 0

            val readCount = maxOf(bytesInternal, bytesMic)
            if (readCount <= 0) {
                try {
                    Thread.sleep(5L)
                } catch (_: InterruptedException) {
                    break
                }
                continue
            }

            if (isPaused.get()) {
                drainAudioOutput(encoder, bufferInfo, false)
                continue
            }

            val outputArray = when {
                internalAudioRecord != null && micAudioRecord != null && bytesInternal > 0 && bytesMic > 0 -> {
                    val sampleCount = readCount / 2
                    val internalShorts = ByteBuffer.wrap(internalBuf).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val micShorts = ByteBuffer.wrap(micBuf).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val mixedShorts = ByteBuffer.wrap(mixedBuf).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val maxI = bytesInternal / 2
                    val maxM = bytesMic / 2
                    for (i in 0 until sampleCount) {
                        val s1 = if (i < maxI) internalShorts.get(i).toInt() else 0
                        val s2 = if (i < maxM) micShorts.get(i).toInt() else 0
                        val mixed = (s1 + s2).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        mixedShorts.put(i, mixed.toShort())
                    }
                    mixedBuf
                }
                bytesInternal > 0 -> internalBuf
                else -> micBuf
            }

            val inIndex = try {
                encoder.dequeueInputBuffer(10_000L)
            } catch (_: Exception) {
                break
            }
            if (inIndex >= 0) {
                val inputBuffer = encoder.getInputBuffer(inIndex)
                if (inputBuffer != null) {
                    inputBuffer.clear()
                    val writeLen = readCount.coerceAtMost(inputBuffer.remaining())
                    inputBuffer.put(outputArray, 0, writeLen)
                    val ptsUs = (totalSamplesWritten * 1_000_000L) / sampleRate
                    val frames = writeLen / (2 * channelCount)
                    totalSamplesWritten += frames
                    try {
                        encoder.queueInputBuffer(inIndex, 0, writeLen, ptsUs, 0)
                    } catch (_: Exception) {
                        break
                    }
                }
            }

            drainAudioOutput(encoder, bufferInfo, true)
        }

        // Send EOS to audio encoder
        try {
            val inIndex = encoder.dequeueInputBuffer(10_000L)
            if (inIndex >= 0) {
                val elapsedUs = ((System.nanoTime() - startNs) / 1000L - totalPausedUs).coerceAtLeast(0L)
                encoder.queueInputBuffer(inIndex, 0, 0, elapsedUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
        } catch (_: Exception) {
        }
        repeat(10) {
            if (!drainAudioOutput(encoder, bufferInfo, true)) return@repeat
        }
    }

    private fun drainAudioOutput(
        encoder: MediaCodec,
        bufferInfo: MediaCodec.BufferInfo,
        writeSamples: Boolean
    ): Boolean {
        val outIndex = try {
            encoder.dequeueOutputBuffer(bufferInfo, 5_000L)
        } catch (_: Exception) {
            return false
        }
        when {
            outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                synchronized(muxerLock) {
                    if (audioTrackIndex < 0) {
                        audioTrackIndex = muxer?.addTrack(encoder.outputFormat) ?: -1
                        tryStartMuxerLocked()
                    }
                }
                return true
            }
            outIndex >= 0 -> {
                val encoded = encoder.getOutputBuffer(outIndex)
                val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                if (writeSamples && !isConfig && encoded != null && bufferInfo.size > 0) {
                    synchronized(muxerLock) {
                        if (muxerStarted && audioTrackIndex >= 0) {
                            encoded.position(bufferInfo.offset)
                            encoded.limit(bufferInfo.offset + bufferInfo.size)
                            try {
                                muxer?.writeSampleData(audioTrackIndex, encoded, bufferInfo)
                            } catch (_: Exception) {
                            }
                        }
                    }
                }
                try {
                    encoder.releaseOutputBuffer(outIndex, false)
                } catch (_: Exception) {
                    return false
                }
                return !isEos
            }
            else -> return false
        }
    }
}
