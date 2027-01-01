package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AudioSourceOption
import com.example.data.model.CaptureOrientation
import com.example.data.model.RecorderSettings
import com.example.data.model.RecordingMode
import com.example.data.model.VideoBitrate
import com.example.data.model.VideoFps
import com.example.data.model.VideoResolution
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.recorderDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "rekamlayar_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val RESOLUTION = stringPreferencesKey("resolution")
        val FPS = intPreferencesKey("fps")
        val BITRATE = stringPreferencesKey("bitrate")
        val AUDIO_SOURCE = stringPreferencesKey("audio_source")
        val COUNTDOWN = intPreferencesKey("countdown_seconds")
        val ORIENTATION = stringPreferencesKey("orientation")
        val AUTO_EXPORT = booleanPreferencesKey("auto_export_gallery")
        val EDIT_BEFORE_SAVE = booleanPreferencesKey("edit_before_save")
        val STORAGE_VOLUME_ID = stringPreferencesKey("storage_volume_id")
        val CUSTOM_STORAGE_TREE_URI = stringPreferencesKey("custom_storage_tree_uri")
        val FLOATING_BUBBLE_ENABLED = booleanPreferencesKey("floating_bubble_enabled")
        val FLOATING_BUBBLE_ALPHA = androidx.datastore.preferences.core.floatPreferencesKey("floating_bubble_alpha")
        val RECORDING_MODE = stringPreferencesKey("recording_mode")
    }

    val settings: Flow<RecorderSettings> = context.recorderDataStore.data.map { prefs ->
        val resolution = prefs[Keys.RESOLUTION]?.let { name ->
            VideoResolution.entries.firstOrNull { it.name == name }
        } ?: VideoResolution.P1080

        val fps = prefs[Keys.FPS]?.let { v ->
            VideoFps.entries.firstOrNull { it.value == v }
        } ?: VideoFps.FPS_30

        val bitrate = prefs[Keys.BITRATE]?.let { name ->
            VideoBitrate.entries.firstOrNull { it.name == name }
        } ?: VideoBitrate.AUTO

        val audioSource = prefs[Keys.AUDIO_SOURCE]?.let { name ->
            AudioSourceOption.entries.firstOrNull { it.name == name }
        } ?: AudioSourceOption.MIC

        val countdown = prefs[Keys.COUNTDOWN] ?: 3

        val orientation = prefs[Keys.ORIENTATION]?.let { name ->
            CaptureOrientation.entries.firstOrNull { it.name == name }
        } ?: CaptureOrientation.AUTO

        // Default to true so every recording is saved straight to Gallery
        val autoExport = prefs[Keys.AUTO_EXPORT] ?: true
        val editBeforeSave = prefs[Keys.EDIT_BEFORE_SAVE] ?: false
        val storageVolumeId = prefs[Keys.STORAGE_VOLUME_ID] ?: StorageVolumeHelper.DEFAULT_VOLUME_ID
        val customTreeUri = prefs[Keys.CUSTOM_STORAGE_TREE_URI]
        val floatingBubbleEnabled = prefs[Keys.FLOATING_BUBBLE_ENABLED] ?: false
        val floatingBubbleAlpha = (prefs[Keys.FLOATING_BUBBLE_ALPHA] ?: 0.5f).coerceIn(0.2f, 0.9f)
        val recordingMode = prefs[Keys.RECORDING_MODE]?.let { name ->
            RecordingMode.entries.firstOrNull { it.name == name }
        } ?: RecordingMode.SCREEN_ONLY

        RecorderSettings(
            resolution = resolution,
            fps = fps,
            bitrate = bitrate,
            audioSource = audioSource,
            countdownSeconds = countdown,
            orientation = orientation,
            autoExportToGallery = autoExport,
            editBeforeSave = editBeforeSave,
            storageVolumeId = storageVolumeId,
            customStorageTreeUri = customTreeUri,
            floatingBubbleEnabled = floatingBubbleEnabled,
            floatingBubbleAlpha = floatingBubbleAlpha,
            recordingMode = recordingMode
        )
    }

    suspend fun setResolution(resolution: VideoResolution) {
        context.recorderDataStore.edit { it[Keys.RESOLUTION] = resolution.name }
    }

    suspend fun setFps(fps: VideoFps) {
        context.recorderDataStore.edit { it[Keys.FPS] = fps.value }
    }

    suspend fun setBitrate(bitrate: VideoBitrate) {
        context.recorderDataStore.edit { it[Keys.BITRATE] = bitrate.name }
    }

    suspend fun setAudioSource(source: AudioSourceOption) {
        context.recorderDataStore.edit { it[Keys.AUDIO_SOURCE] = source.name }
    }

    suspend fun setCountdownSeconds(seconds: Int) {
        context.recorderDataStore.edit { it[Keys.COUNTDOWN] = seconds }
    }

    suspend fun setOrientation(orientation: CaptureOrientation) {
        context.recorderDataStore.edit { it[Keys.ORIENTATION] = orientation.name }
    }

    suspend fun setAutoExportToGallery(enabled: Boolean) {
        context.recorderDataStore.edit { it[Keys.AUTO_EXPORT] = enabled }
    }

    suspend fun setEditBeforeSave(enabled: Boolean) {
        context.recorderDataStore.edit { it[Keys.EDIT_BEFORE_SAVE] = enabled }
    }

    suspend fun setStorageVolume(volumeId: String, treeUri: String? = null) {
        context.recorderDataStore.edit {
            it[Keys.STORAGE_VOLUME_ID] = volumeId
            if (volumeId == StorageVolumeHelper.CUSTOM_SAF_ID && treeUri != null) {
                it[Keys.CUSTOM_STORAGE_TREE_URI] = treeUri
            }
        }
    }

    suspend fun setFloatingBubbleEnabled(enabled: Boolean) {
        context.recorderDataStore.edit { it[Keys.FLOATING_BUBBLE_ENABLED] = enabled }
    }

    suspend fun setFloatingBubbleAlpha(alpha: Float) {
        context.recorderDataStore.edit { it[Keys.FLOATING_BUBBLE_ALPHA] = alpha.coerceIn(0.2f, 0.9f) }
    }

    suspend fun setRecordingMode(mode: RecordingMode) {
        context.recorderDataStore.edit { it[Keys.RECORDING_MODE] = mode.name }
    }
}
