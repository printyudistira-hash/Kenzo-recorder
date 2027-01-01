package com.example.recorder

import android.net.Uri
import com.example.data.local.RecordingEntity
import com.example.data.model.AudioSourceOption
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

enum class RecordingPhase {
    IDLE,
    COUNTDOWN,
    RECORDING,
    PAUSED,
    SAVING
}

data class PendingRecordingDraft(
    val sourceUri: Uri,
    val localTempFile: File?,
    val suggestedName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fps: Int,
    val audioSourceLabel: String,
    val hasAudioTrack: Boolean,
    val existingRecordingId: Long? = null
)

data class RecordingSessionState(
    val phase: RecordingPhase = RecordingPhase.IDLE,
    val elapsedMs: Long = 0L,
    val countdownRemaining: Int = 0,
    val activeAudioSource: AudioSourceOption = AudioSourceOption.MIC,
    val activeWidth: Int = 0,
    val activeHeight: Int = 0,
    val activeFps: Int = 30
)

sealed interface RecorderEvent {
    data class Saved(val recording: RecordingEntity) : RecorderEvent
    data class ReadyToEdit(val draft: PendingRecordingDraft) : RecorderEvent
    data class Error(val message: String) : RecorderEvent
    data class Notice(val message: String) : RecorderEvent
}

class RecordingStateHolder {
    private val _state = MutableStateFlow(RecordingSessionState())
    val state: StateFlow<RecordingSessionState> = _state.asStateFlow()

    private val _pendingDraft = MutableStateFlow<PendingRecordingDraft?>(null)
    val pendingDraft: StateFlow<PendingRecordingDraft?> = _pendingDraft.asStateFlow()

    private val _postRecordDraft = MutableStateFlow<PendingRecordingDraft?>(null)
    val postRecordDraft: StateFlow<PendingRecordingDraft?> = _postRecordDraft.asStateFlow()

    private val _lastSavedRecording = MutableStateFlow<RecordingEntity?>(null)
    val lastSavedRecording: StateFlow<RecordingEntity?> = _lastSavedRecording.asStateFlow()

    @Volatile
    var isMainActivityVisible: Boolean = false

    private val _events = MutableSharedFlow<RecorderEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<RecorderEvent> = _events.asSharedFlow()

    fun updatePhase(phase: RecordingPhase) {
        _state.update { it.copy(phase = phase) }
    }

    fun startCountdown(seconds: Int) {
        _state.update {
            it.copy(
                phase = RecordingPhase.COUNTDOWN,
                countdownRemaining = seconds,
                elapsedMs = 0L
            )
        }
    }

    fun updateCountdown(remaining: Int) {
        _state.update { it.copy(countdownRemaining = remaining) }
    }

    fun markRecordingStarted(
        width: Int,
        height: Int,
        fps: Int,
        audioSource: AudioSourceOption
    ) {
        _state.value = RecordingSessionState(
            phase = RecordingPhase.RECORDING,
            elapsedMs = 0L,
            countdownRemaining = 0,
            activeAudioSource = audioSource,
            activeWidth = width,
            activeHeight = height,
            activeFps = fps
        )
    }

    fun updateElapsed(elapsedMs: Long) {
        _state.update { it.copy(elapsedMs = elapsedMs) }
    }

    fun markIdle() {
        _state.value = RecordingSessionState(phase = RecordingPhase.IDLE)
    }

    fun setPendingDraft(draft: PendingRecordingDraft?) {
        _pendingDraft.value = draft
        if (draft != null) {
            _events.tryEmit(RecorderEvent.ReadyToEdit(draft))
        }
    }

    fun clearPendingDraft() {
        _pendingDraft.value = null
    }

    fun setPostRecordDraft(draft: PendingRecordingDraft?) {
        _postRecordDraft.value = draft
    }

    fun promotePostRecordToEditor(): PendingRecordingDraft? {
        val draft = _postRecordDraft.value ?: return null
        _postRecordDraft.value = null
        _pendingDraft.value = draft
        _events.tryEmit(RecorderEvent.ReadyToEdit(draft))
        return draft
    }

    fun clearPostRecordDraft() {
        _postRecordDraft.value = null
    }

    fun setLastSavedRecording(entity: RecordingEntity?) {
        _lastSavedRecording.value = entity
    }

    fun emitSaved(entity: RecordingEntity) {
        _events.tryEmit(RecorderEvent.Saved(entity))
    }

    fun emitError(message: String) {
        _events.tryEmit(RecorderEvent.Error(message))
    }

    fun emitNotice(message: String) {
        _events.tryEmit(RecorderEvent.Notice(message))
    }
}
