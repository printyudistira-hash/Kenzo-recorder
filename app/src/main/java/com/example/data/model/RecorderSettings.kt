package com.example.data.model

import com.example.data.local.StorageVolumeHelper

enum class VideoResolution(val label: String, val shortLabel: String, val maxShortSide: Int?) {
    NATIVE("Asli Perangkat", "Asli", null),
    P1080("1080p Full HD", "1080p", 1080),
    P720("720p HD", "720p", 720),
    P480("480p SD", "480p", 480)
}

enum class VideoFps(val value: Int, val label: String) {
    FPS_60(60, "60 FPS"),
    FPS_30(30, "30 FPS"),
    FPS_24(24, "24 FPS")
}

enum class VideoBitrate(val bitsPerSecond: Int?, val label: String, val shortLabel: String) {
    AUTO(null, "Otomatis (Adaptif)", "Auto"),
    MBPS_12(12_000_000, "12 Mbps (Tinggi)", "12 Mbps"),
    MBPS_8(8_000_000, "8 Mbps (Standar)", "8 Mbps"),
    MBPS_4(4_000_000, "4 Mbps (Hemat)", "4 Mbps")
}

enum class AudioSourceOption(val label: String, val shortLabel: String) {
    NONE("Tanpa Audio", "Senyap"),
    MIC("Mikrofon", "Mikrofon"),
    INTERNAL("Audio Internal", "Internal"),
    BOTH("Internal + Mikrofon", "Keduanya");

    val requiresMicPermission: Boolean
        get() = this == MIC || this == BOTH

    val requiresInternalCapture: Boolean
        get() = this == INTERNAL || this == BOTH

    val usesMicrophoneServiceType: Boolean
        get() = this == MIC || this == BOTH
}

enum class CaptureOrientation(val label: String, val shortLabel: String) {
    AUTO("Otomatis", "Auto"),
    PORTRAIT("Potret", "Potret"),
    LANDSCAPE("Landscape", "Landscape")
}

enum class RecordingMode(val label: String, val shortLabel: String) {
    SCREEN_AND_CAM("Screen + Cam", "Screen + Cam"),
    SCREEN_ONLY("Screen Only", "Screen Only"),
    CAMERA_ONLY("Cam Only", "Cam Only");

    val requiresCamera: Boolean
        get() = this == SCREEN_AND_CAM || this == CAMERA_ONLY

    val requiresScreenCapture: Boolean
        get() = this == SCREEN_AND_CAM || this == SCREEN_ONLY
}

data class RecorderSettings(
    val resolution: VideoResolution = VideoResolution.P1080,
    val fps: VideoFps = VideoFps.FPS_30,
    val bitrate: VideoBitrate = VideoBitrate.AUTO,
    val audioSource: AudioSourceOption = AudioSourceOption.MIC,
    val countdownSeconds: Int = 3,
    val orientation: CaptureOrientation = CaptureOrientation.AUTO,
    val autoExportToGallery: Boolean = true,
    val editBeforeSave: Boolean = false,
    val storageVolumeId: String = StorageVolumeHelper.DEFAULT_VOLUME_ID,
    val customStorageTreeUri: String? = null,
    val floatingBubbleEnabled: Boolean = false,
    val floatingBubbleAlpha: Float = 0.5f,
    val recordingMode: RecordingMode = RecordingMode.SCREEN_ONLY
)
