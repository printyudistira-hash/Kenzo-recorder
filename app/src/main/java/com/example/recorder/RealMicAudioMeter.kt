package com.example.recorder

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlin.math.sqrt

/**
 * Emits real-time normalized microphone amplitude (0f..1f) sampled directly from AudioRecord.
 * Never emits simulated audio levels when muted or when RECORD_AUDIO is not granted.
 */
object RealMicAudioMeter {

    @SuppressLint("MissingPermission")
    fun observeAmplitude(context: Context, enabled: Boolean): Flow<Float> = flow {
        if (!enabled) {
            emit(0f)
            return@flow
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            emit(0f)
            return@flow
        }

        val sampleRate = 16_000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            emit(0f)
            return@flow
        }

        val bufferSize = (minBuf * 2).coerceAtLeast(1024)
        var recorder: AudioRecord? = null
        try {
            recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                emit(0f)
                return@flow
            }
            recorder.startRecording()
            val samples = ShortArray(512)
            var smoothed = 0f

            while (currentCoroutineContext().isActive) {
                val read = recorder.read(samples, 0, samples.size)
                if (read > 0) {
                    var sum = 0.0
                    for (i in 0 until read) {
                        val v = samples[i].toDouble()
                        sum += v * v
                    }
                    val rms = sqrt(sum / read.toDouble())
                    // Map typical speech RMS (0..6500) to 0..1 smoothly
                    val raw = (rms / 5500.0).toFloat().coerceIn(0f, 1f)
                    smoothed = if (raw > smoothed) {
                        smoothed * 0.35f + raw * 0.65f
                    } else {
                        smoothed * 0.72f + raw * 0.28f
                    }
                    emit(smoothed)
                } else {
                    emit(0f)
                }
                delay(55L)
            }
        } catch (_: Exception) {
            emit(0f)
        } finally {
            try {
                recorder?.stop()
            } catch (_: Exception) {
            }
            try {
                recorder?.release()
            } catch (_: Exception) {
            }
        }
    }.flowOn(Dispatchers.IO)
}
