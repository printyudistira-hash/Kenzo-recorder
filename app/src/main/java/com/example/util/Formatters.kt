package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object Formatters {
    private val indonesianLocale = Locale.Builder().setLanguage("id").setRegion("ID").build()

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = max(0L, durationMs / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatTimecodeFull(durationMs: Long): String {
        val totalSeconds = max(0L, durationMs / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(indonesianLocale, "%.1f GB", bytes / gb)
            bytes >= mb -> String.format(indonesianLocale, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(indonesianLocale, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatDateTime(timestampMs: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy • HH:mm", indonesianLocale)
        return sdf.format(Date(timestampMs))
    }

    fun generateRecordingFileName(timestampMs: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        return "KenzoRecorder_${sdf.format(Date(timestampMs))}"
    }

    /**
     * Computes encoder-safe (even-aligned, max bounded) video dimensions
     * while preserving aspect ratio.
     */
    fun computeSafeDimensions(
        rawWidth: Int,
        rawHeight: Int,
        maxShortSide: Int?,
        forcePortrait: Boolean? = null
    ): Pair<Int, Int> {
        var w = max(2, rawWidth)
        var h = max(2, rawHeight)

        if (forcePortrait == true && w > h) {
            val tmp = w
            w = h
            h = tmp
        } else if (forcePortrait == false && h > w) {
            val tmp = w
            w = h
            h = tmp
        }

        val shortSide = min(w, h)
        if (maxShortSide != null && shortSide > maxShortSide) {
            val scale = maxShortSide.toDouble() / shortSide.toDouble()
            w = (w * scale).roundToInt()
            h = (h * scale).roundToInt()
        }

        // Align to multiples of 16 (or at least 2) for wide H.264 encoder compatibility
        val alignedW = max(160, (w / 16) * 16)
        val alignedH = max(160, (h / 16) * 16)
        return alignedW to alignedH
    }

    fun computeAdaptiveBitrate(width: Int, height: Int, fps: Int): Int {
        val pixels = width.toLong() * height.toLong()
        val base = when {
            pixels >= 1920L * 1080L -> 10_000_000
            pixels >= 1280L * 720L -> 6_500_000
            else -> 3_500_000
        }
        val multiplier = if (fps >= 60) 1.35 else 1.0
        return (base * multiplier).roundToInt().coerceIn(2_000_000, 20_000_000)
    }

    fun sanitizeFileName(raw: String): String {
        return raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\.mp4$", RegexOption.IGNORE_CASE), "")
            .trim()
            .take(64)
            .ifBlank { generateRecordingFileName() }
    }
}
