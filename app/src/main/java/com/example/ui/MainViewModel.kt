package com.example.ui

import android.app.Application
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.RekamLayarApp
import com.example.data.local.DetectedStorageVolume
import com.example.data.local.RecordingEntity
import com.example.data.local.StorageInfo
import com.example.data.local.StorageVolumeHelper
import com.example.data.model.AudioSourceOption
import com.example.data.model.CaptureOrientation
import com.example.data.model.RecorderSettings
import com.example.data.model.RecordingMode
import com.example.data.model.VideoBitrate
import com.example.data.model.VideoFps
import com.example.data.model.VideoResolution
import com.example.recorder.CameraRecordService
import com.example.recorder.FloatingBubbleService
import com.example.recorder.PendingRecordingDraft
import com.example.recorder.RecorderEvent
import com.example.recorder.RecordingPhase
import com.example.recorder.RecordingSessionState
import com.example.recorder.ScreenRecordService
import com.example.recorder.VideoTrimSpec
import com.example.recorder.VideoTrimmer
import com.example.util.Formatters
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

enum class RecordingFilter(val labelRes: Int) {
    ALL(R.string.filter_all),
    TODAY(R.string.filter_today),
    LARGE(R.string.filter_large)
}

enum class RecordingSort(val labelRes: Int) {
    NEWEST(R.string.sort_newest),
    OLDEST(R.string.sort_oldest),
    LARGEST(R.string.sort_largest),
    DURATION(R.string.sort_duration)
}

data class PendingProjection(
    val resultCode: Int,
    val data: Intent
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as RekamLayarApp).container
    private val settingsRepo = container.settingsRepository
    private val recordingsRepo = container.recordingsRepository
    private val sessionHolder = container.sessionStateHolder

    private var countdownJob: Job? = null

    val settings: StateFlow<RecorderSettings> = settingsRepo.settings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = RecorderSettings()
        )

    val sessionState: StateFlow<RecordingSessionState> = sessionHolder.state
    val pendingDraft: StateFlow<PendingRecordingDraft?> = sessionHolder.pendingDraft
    val postRecordDraft: StateFlow<PendingRecordingDraft?> = sessionHolder.postRecordDraft
    val lastSavedRecording: StateFlow<RecordingEntity?> = sessionHolder.lastSavedRecording

    private val _isSavingDraft = MutableStateFlow(false)
    val isSavingDraft: StateFlow<Boolean> = _isSavingDraft.asStateFlow()

    private val _isSavingPostRecord = MutableStateFlow(false)
    val isSavingPostRecord: StateFlow<Boolean> = _isSavingPostRecord.asStateFlow()

    val allRecordings: StateFlow<List<RecordingEntity>> = recordingsRepo.recordings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(RecordingFilter.ALL)
    val selectedFilter: StateFlow<RecordingFilter> = _selectedFilter.asStateFlow()

    private val _selectedSort = MutableStateFlow(RecordingSort.NEWEST)
    val selectedSort: StateFlow<RecordingSort> = _selectedSort.asStateFlow()

    private val _storageInfo = MutableStateFlow(StorageInfo())
    val storageInfo: StateFlow<StorageInfo> = _storageInfo.asStateFlow()

    private val _availableVolumes = MutableStateFlow<List<DetectedStorageVolume>>(emptyList())
    val availableVolumes: StateFlow<List<DetectedStorageVolume>> = _availableVolumes.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    val filteredRecordings: StateFlow<List<RecordingEntity>> = combine(
        allRecordings,
        _searchQuery,
        _selectedFilter,
        _selectedSort
    ) { items, query, filter, sort ->
        val startOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val filtered = items.filter { item ->
            val matchesQuery = query.isBlank() || item.displayName.contains(query, ignoreCase = true)
            val matchesFilter = when (filter) {
                RecordingFilter.ALL -> true
                RecordingFilter.TODAY -> item.createdAtMs >= startOfToday
                RecordingFilter.LARGE -> item.fileSizeBytes >= 10L * 1024L * 1024L
            }
            matchesQuery && matchesFilter
        }

        when (sort) {
            RecordingSort.NEWEST -> filtered.sortedByDescending { it.createdAtMs }
            RecordingSort.OLDEST -> filtered.sortedBy { it.createdAtMs }
            RecordingSort.LARGEST -> filtered.sortedByDescending { it.fileSizeBytes }
            RecordingSort.DURATION -> filtered.sortedByDescending { it.durationMs }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    init {
        refreshLibraryAndStorage()
        viewModelScope.launch {
            sessionHolder.events.collect { event ->
                when (event) {
                    is RecorderEvent.Saved -> {
                        refreshStorage()
                        _snackbarMessages.tryEmit(
                            getApplication<Application>().getString(
                                R.string.msg_recording_saved,
                                event.recording.displayName
                            )
                        )
                    }
                    is RecorderEvent.ReadyToEdit -> {
                        refreshStorage()
                    }
                    is RecorderEvent.Error -> {
                        _snackbarMessages.tryEmit(event.message)
                    }
                    is RecorderEvent.Notice -> {
                        _snackbarMessages.tryEmit(event.message)
                    }
                }
            }
        }
    }

    fun refreshLibraryAndStorage() {
        viewModelScope.launch {
            recordingsRepo.syncWithDisk()
            refreshStorage()
        }
    }

    fun refreshStorage() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val currentSettings = settings.value
            val volumes = withContext(Dispatchers.IO) {
                StorageVolumeHelper.getAvailableVolumes(app, currentSettings.customStorageTreeUri)
            }
            _availableVolumes.value = volumes
            val active = volumes.firstOrNull { it.id == currentSettings.storageVolumeId && it.isAvailable }
                ?: volumes.firstOrNull()
            _storageInfo.value = recordingsRepo.getStorageInfo(active)
        }
    }

    fun selectStorageVolume(volume: DetectedStorageVolume) {
        viewModelScope.launch {
            settingsRepo.setStorageVolume(volume.id, volume.treeUri)
            _storageInfo.value = recordingsRepo.getStorageInfo(volume)
            _snackbarMessages.tryEmit(
                getApplication<Application>().getString(R.string.msg_storage_changed, volume.label)
            )
        }
    }

    fun setCustomSafFolder(treeUri: String) {
        viewModelScope.launch {
            settingsRepo.setStorageVolume(StorageVolumeHelper.CUSTOM_SAF_ID, treeUri)
            val app = getApplication<Application>()
            val volumes = withContext(Dispatchers.IO) {
                StorageVolumeHelper.getAvailableVolumes(app, treeUri)
            }
            _availableVolumes.value = volumes
            val active = volumes.firstOrNull { it.id == StorageVolumeHelper.CUSTOM_SAF_ID }
                ?: volumes.firstOrNull()
            _storageInfo.value = recordingsRepo.getStorageInfo(active)
            _snackbarMessages.tryEmit(
                app.getString(R.string.msg_storage_changed, active?.label ?: "Folder Kustom")
            )
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onFilterChange(filter: RecordingFilter) {
        _selectedFilter.value = filter
    }

    fun onSortChange(sort: RecordingSort) {
        _selectedSort.value = sort
    }

    fun setResolution(resolution: VideoResolution) {
        viewModelScope.launch { settingsRepo.setResolution(resolution) }
    }

    fun setFps(fps: VideoFps) {
        viewModelScope.launch { settingsRepo.setFps(fps) }
    }

    fun setBitrate(bitrate: VideoBitrate) {
        viewModelScope.launch { settingsRepo.setBitrate(bitrate) }
    }

    fun setAudioSource(source: AudioSourceOption) {
        viewModelScope.launch { settingsRepo.setAudioSource(source) }
    }

    fun setRecordingMode(mode: RecordingMode) {
        viewModelScope.launch { settingsRepo.setRecordingMode(mode) }
    }

    fun toggleMicQuick() {
        val next = when (settings.value.audioSource) {
            AudioSourceOption.NONE -> AudioSourceOption.MIC
            AudioSourceOption.INTERNAL -> AudioSourceOption.BOTH
            AudioSourceOption.MIC -> AudioSourceOption.NONE
            AudioSourceOption.BOTH -> AudioSourceOption.INTERNAL
        }
        setAudioSource(next)
    }

    fun clearLastSavedRecording() {
        sessionHolder.setLastSavedRecording(null)
    }

    fun setCountdownSeconds(seconds: Int) {
        viewModelScope.launch { settingsRepo.setCountdownSeconds(seconds) }
    }

    fun setOrientation(orientation: CaptureOrientation) {
        viewModelScope.launch { settingsRepo.setOrientation(orientation) }
    }

    fun setAutoExportToGallery(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAutoExportToGallery(enabled) }
    }

    fun setEditBeforeSave(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setEditBeforeSave(enabled) }
    }

    fun setFloatingBubbleEnabled(enabled: Boolean) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            settingsRepo.setFloatingBubbleEnabled(enabled)
            if (enabled && FloatingBubbleService.canDrawOverlays(app)) {
                if (sessionState.value.phase == RecordingPhase.IDLE) {
                    FloatingBubbleService.show(app)
                }
                _snackbarMessages.tryEmit(app.getString(R.string.msg_floating_bubble_on))
            } else {
                FloatingBubbleService.stop(app)
                if (!enabled) {
                    _snackbarMessages.tryEmit(app.getString(R.string.msg_floating_bubble_off))
                }
            }
        }
    }

    fun setFloatingBubbleAlpha(alpha: Float) {
        viewModelScope.launch { settingsRepo.setFloatingBubbleAlpha(alpha) }
    }

    fun syncFloatingBubbleState() {
        val app = getApplication<Application>()
        val enabled = settings.value.floatingBubbleEnabled
        if (enabled) {
            if (FloatingBubbleService.canDrawOverlays(app)) {
                if (sessionState.value.phase == RecordingPhase.IDLE) {
                    FloatingBubbleService.show(app)
                }
            } else {
                viewModelScope.launch { settingsRepo.setFloatingBubbleEnabled(false) }
                FloatingBubbleService.stop(app)
            }
        } else {
            FloatingBubbleService.stop(app)
        }
    }

    fun openEditorForRecording(item: RecordingEntity) {
        val uri = item.resolveMediaUri()
        if (uri == null) {
            notifyMessage(getApplication<Application>().getString(R.string.msg_file_missing))
            return
        }
        val app = getApplication<Application>()
        viewModelScope.launch {
            val hasAudio = withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                try {
                    if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                        retriever.setDataSource(uri.path)
                    } else {
                        retriever.setDataSource(app, uri)
                    }
                    val flag = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                    flag?.equals("yes", ignoreCase = true) ?: !item.audioSource.contains("Tanpa", ignoreCase = true)
                } catch (_: Exception) {
                    !item.audioSource.contains("Tanpa", ignoreCase = true)
                } finally {
                    try {
                        retriever.release()
                    } catch (_: Exception) {
                    }
                }
            }
            val localFile = item.filePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
            sessionHolder.setPendingDraft(
                PendingRecordingDraft(
                    sourceUri = uri,
                    localTempFile = localFile,
                    suggestedName = item.displayName,
                    durationMs = item.durationMs.coerceAtLeast(1000L),
                    width = item.width,
                    height = item.height,
                    fps = item.fps,
                    audioSourceLabel = item.audioSource,
                    hasAudioTrack = hasAudio,
                    existingRecordingId = item.id
                )
            )
        }
    }

    fun saveEditedDraft(
        draft: PendingRecordingDraft,
        desiredName: String,
        trimStartMs: Long,
        trimEndMs: Long,
        removeAudio: Boolean,
        copyToGallery: Boolean
    ) {
        if (_isSavingDraft.value) return
        _isSavingDraft.value = true

        viewModelScope.launch {
            val app = getApplication<Application>()
            val currentSettings = settings.value
            val activeVolume = withContext(Dispatchers.IO) {
                StorageVolumeHelper.resolveActiveVolume(
                    app,
                    currentSettings.storageVolumeId,
                    currentSettings.customStorageTreeUri
                )
            }
            val isTrimmed = trimStartMs > 250L || (draft.durationMs - trimEndMs) > 250L
            val needsProcess = isTrimmed || removeAudio
            val existingId = draft.existingRecordingId
            val isExisting = existingId != null

            val targetFile = withContext(Dispatchers.IO) {
                val cleanBase = Formatters.sanitizeFileName(desiredName)
                if (needsProcess) {
                    val processedFile = recordingsRepo.createNewOutputFile(cleanBase, activeVolume)
                    val ok = VideoTrimmer.trimAndProcess(
                        app,
                        VideoTrimSpec(
                            sourceUri = draft.sourceUri,
                            outputFile = processedFile,
                            startMs = trimStartMs,
                            endMs = trimEndMs,
                            removeAudio = removeAudio
                        )
                    )
                    if (ok) {
                        if (!isExisting) draft.localTempFile?.delete()
                        processedFile
                    } else {
                        processedFile.delete()
                        withContext(Dispatchers.Main) {
                            _snackbarMessages.tryEmit(app.getString(R.string.editor_trim_failed))
                        }
                        if (isExisting) {
                            copyDraftUriToFile(app, draft.sourceUri, recordingsRepo.createNewOutputFile(cleanBase, activeVolume))
                        } else {
                            draft.localTempFile?.takeIf { it.exists() }?.let {
                                renameDraftFileIfNeeded(it, cleanBase, activeVolume)
                            } ?: copyDraftUriToFile(app, draft.sourceUri, recordingsRepo.createNewOutputFile(cleanBase, activeVolume))
                        }
                    }
                } else {
                    if (isExisting) {
                        copyDraftUriToFile(app, draft.sourceUri, recordingsRepo.createNewOutputFile(cleanBase, activeVolume))
                    } else {
                        draft.localTempFile?.takeIf { it.exists() }?.let {
                            renameDraftFileIfNeeded(it, cleanBase, activeVolume)
                        } ?: copyDraftUriToFile(app, draft.sourceUri, recordingsRepo.createNewOutputFile(cleanBase, activeVolume))
                    }
                }
            }

            val saved = recordingsRepo.registerCompletedRecording(
                file = targetFile,
                width = draft.width,
                height = draft.height,
                fps = draft.fps,
                audioSource = if (removeAudio) app.getString(R.string.audio_none) else draft.audioSourceLabel,
                fallbackDurationMs = (trimEndMs - trimStartMs).coerceAtLeast(0L),
                autoExportToGallery = copyToGallery,
                targetVolume = activeVolume
            )

            // Replace & delete original recording (file, thumbnail, Gallery/SAF entry, DB row) once edited file is safely saved
            if (saved != null && existingId != null) {
                recordingsRepo.deleteRecordingById(existingId)
            }

            _isSavingDraft.value = false
            sessionHolder.clearPendingDraft()
            refreshStorage()

            if (saved != null) {
                _snackbarMessages.tryEmit(app.getString(R.string.msg_recording_saved, saved.displayName))
            } else {
                _snackbarMessages.tryEmit(app.getString(R.string.msg_recording_error, "Gagal menyimpan file"))
            }
        }
    }

    private fun copyDraftUriToFile(app: Application, sourceUri: Uri, destFile: File): File {
        try {
            if (sourceUri.scheme == "file" && !sourceUri.path.isNullOrBlank()) {
                File(sourceUri.path!!).copyTo(destFile, overwrite = true)
            } else {
                app.contentResolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
            }
        } catch (_: Exception) {
        }
        return destFile
    }

    private fun renameDraftFileIfNeeded(
        source: File,
        cleanBase: String,
        targetVolume: DetectedStorageVolume? = null
    ): File {
        if (source.nameWithoutExtension == cleanBase) return source
        val dir = source.parentFile ?: recordingsRepo.getRecordingsDir(targetVolume)
        var target = File(dir, "$cleanBase.mp4")
        var counter = 1
        while (target.exists() && target.absolutePath != source.absolutePath) {
            target = File(dir, "${cleanBase}_$counter.mp4")
            counter++
        }
        return if (source.renameTo(target)) target else source
    }

    fun discardDraft(draft: PendingRecordingDraft) {
        if (draft.existingRecordingId == null) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    draft.localTempFile?.delete()
                } catch (_: Exception) {
                }
            }
            _snackbarMessages.tryEmit(getApplication<Application>().getString(R.string.editor_discarded))
        }
        sessionHolder.clearPendingDraft()
    }

    fun setMainActivityVisible(visible: Boolean) {
        sessionHolder.isMainActivityVisible = visible
    }

    fun editPostRecordDraft() {
        cancelCompletedNotification()
        sessionHolder.promotePostRecordToEditor()
    }

    fun savePostRecordDraft(
        draft: PendingRecordingDraft,
        onSavedForShare: ((RecordingEntity) -> Unit)? = null
    ) {
        if (_isSavingPostRecord.value) return
        _isSavingPostRecord.value = true
        cancelCompletedNotification()

        viewModelScope.launch {
            val app = getApplication<Application>()
            val file = draft.localTempFile
            if (file == null || !file.exists() || file.length() == 0L) {
                _isSavingPostRecord.value = false
                sessionHolder.clearPostRecordDraft()
                _snackbarMessages.tryEmit(app.getString(R.string.msg_file_missing))
                return@launch
            }

            val currentSettings = settings.value
            val saved = withContext(Dispatchers.IO) {
                val activeVolume = StorageVolumeHelper.resolveActiveVolume(
                    app,
                    currentSettings.storageVolumeId,
                    currentSettings.customStorageTreeUri
                )
                recordingsRepo.registerCompletedRecording(
                    file = file,
                    width = draft.width,
                    height = draft.height,
                    fps = draft.fps,
                    audioSource = draft.audioSourceLabel,
                    fallbackDurationMs = draft.durationMs,
                    autoExportToGallery = currentSettings.autoExportToGallery,
                    targetVolume = activeVolume
                )
            }

            _isSavingPostRecord.value = false
            sessionHolder.clearPostRecordDraft()
            refreshStorage()

            if (saved != null) {
                if (onSavedForShare != null) {
                    _snackbarMessages.tryEmit(app.getString(R.string.popup_saved_and_sharing))
                    onSavedForShare(saved)
                } else {
                    _snackbarMessages.tryEmit(app.getString(R.string.msg_recording_saved, saved.displayName))
                }
            } else {
                _snackbarMessages.tryEmit(app.getString(R.string.msg_recording_error, "Gagal menyimpan file"))
            }
        }
    }

    fun discardPostRecordDraft(draft: PendingRecordingDraft) {
        if (_isSavingPostRecord.value) return
        cancelCompletedNotification()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                draft.localTempFile?.delete()
            } catch (_: Exception) {
            }
        }
        sessionHolder.clearPostRecordDraft()
        _snackbarMessages.tryEmit(getApplication<Application>().getString(R.string.editor_discarded))
    }

    private fun cancelCompletedNotification() {
        try {
            getApplication<Application>()
                .getSystemService(android.app.NotificationManager::class.java)
                .cancel(ScreenRecordService.NOTIFICATION_ID_COMPLETED)
        } catch (_: Exception) {
        }
    }

    fun startWithCountdownAndLaunchService(projection: PendingProjection) {
        val app = getApplication<Application>()
        FloatingBubbleService.hideImmediately(app)
        val currentSettings = settings.value
        val countdown = currentSettings.countdownSeconds
        countdownJob?.cancel()

        if (countdown <= 0) {
            launchRecordingService(projection, currentSettings)
            return
        }

        countdownJob = viewModelScope.launch {
            sessionHolder.startCountdown(countdown)
            for (remaining in countdown downTo 1) {
                sessionHolder.updateCountdown(remaining)
                delay(1000L)
            }
            launchRecordingService(projection, settings.value)
        }
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        if (sessionState.value.phase == RecordingPhase.COUNTDOWN) {
            sessionHolder.markIdle()
        }
    }

    fun startCameraOnlyWithCountdown() {
        val app = getApplication<Application>()
        FloatingBubbleService.hideImmediately(app)
        val currentSettings = settings.value
        val countdown = currentSettings.countdownSeconds
        countdownJob?.cancel()

        if (countdown <= 0) {
            launchCameraRecordingService(currentSettings)
            return
        }

        countdownJob = viewModelScope.launch {
            sessionHolder.startCountdown(countdown)
            for (remaining in countdown downTo 1) {
                sessionHolder.updateCountdown(remaining)
                delay(1000L)
            }
            launchCameraRecordingService(settings.value)
        }
    }

    private fun launchCameraRecordingService(cfg: RecorderSettings) {
        val app = getApplication<Application>()
        val camIntent = Intent(app, CameraRecordService::class.java).apply {
            action = CameraRecordService.ACTION_START
            putExtra(ScreenRecordService.EXTRA_RESOLUTION, cfg.resolution.name)
            putExtra(ScreenRecordService.EXTRA_FPS, cfg.fps.value)
            putExtra(ScreenRecordService.EXTRA_BITRATE, cfg.bitrate.name)
            putExtra(ScreenRecordService.EXTRA_AUDIO_SOURCE, cfg.audioSource.name)
            putExtra(ScreenRecordService.EXTRA_ORIENTATION, cfg.orientation.name)
        }
        ContextCompat.startForegroundService(app, camIntent)
    }

    private fun launchRecordingService(projection: PendingProjection, cfg: RecorderSettings) {
        val app = getApplication<Application>()
        val serviceIntent = Intent(app, ScreenRecordService::class.java).apply {
            action = ScreenRecordService.ACTION_START
            putExtra(ScreenRecordService.EXTRA_RESULT_CODE, projection.resultCode)
            putExtra(ScreenRecordService.EXTRA_RESULT_DATA, projection.data)
            putExtra(ScreenRecordService.EXTRA_RESOLUTION, cfg.resolution.name)
            putExtra(ScreenRecordService.EXTRA_FPS, cfg.fps.value)
            putExtra(ScreenRecordService.EXTRA_BITRATE, cfg.bitrate.name)
            putExtra(ScreenRecordService.EXTRA_AUDIO_SOURCE, cfg.audioSource.name)
            putExtra(ScreenRecordService.EXTRA_ORIENTATION, cfg.orientation.name)
            putExtra(ScreenRecordService.EXTRA_RECORDING_MODE, cfg.recordingMode.name)
        }
        ContextCompat.startForegroundService(app, serviceIntent)
    }

    fun togglePauseResume() {
        val app = getApplication<Application>()
        when (sessionState.value.phase) {
            RecordingPhase.RECORDING -> ScreenRecordService.sendAction(app, ScreenRecordService.ACTION_PAUSE)
            RecordingPhase.PAUSED -> ScreenRecordService.sendAction(app, ScreenRecordService.ACTION_RESUME)
            else -> Unit
        }
    }

    fun stopRecording() {
        val app = getApplication<Application>()
        ScreenRecordService.sendAction(app, ScreenRecordService.ACTION_STOP)
        CameraRecordService.sendStop(app)
    }

    fun renameRecording(item: RecordingEntity, newName: String) {
        viewModelScope.launch {
            val ok = recordingsRepo.renameRecording(item, newName)
            if (ok) {
                _snackbarMessages.tryEmit(getApplication<Application>().getString(R.string.msg_recording_renamed))
            }
        }
    }

    fun deleteRecording(item: RecordingEntity) {
        viewModelScope.launch {
            recordingsRepo.deleteRecording(item)
            refreshStorage()
            _snackbarMessages.tryEmit(getApplication<Application>().getString(R.string.msg_recording_deleted))
        }
    }

    fun deleteAllRecordings() {
        viewModelScope.launch {
            recordingsRepo.deleteAllRecordings()
            refreshStorage()
            _snackbarMessages.tryEmit(getApplication<Application>().getString(R.string.msg_recording_deleted))
        }
    }

    fun exportToGallery(item: RecordingEntity) {
        viewModelScope.launch {
            val ok = recordingsRepo.exportToGallery(item)
            val msgRes = if (ok) R.string.msg_saved_gallery else R.string.msg_export_failed
            _snackbarMessages.tryEmit(getApplication<Application>().getString(msgRes))
        }
    }

    fun getShareUri(item: RecordingEntity) = recordingsRepo.getShareUri(item)

    fun notifyMessage(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    override fun onCleared() {
        countdownJob?.cancel()
        super.onCleared()
    }
}
