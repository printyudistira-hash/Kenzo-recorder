package com.example

import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.data.local.StorageVolumeHelper
import com.example.recorder.PendingRecordingDraft
import com.example.recorder.ScreenRecordService
import com.example.ui.components.PostRecordPopupDialog
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lightweight translucent popup Activity displayed right after recording stops
 * so the user can Edit, Save directly, or auto-Save & Share without opening
 * the full Kenzo Recorder app.
 */
class PostRecordPopupActivity : ComponentActivity() {

    private var isBusy = mutableStateOf(false)
    private var autoActionHandled = false

    private fun appContainer() = (application as RekamLayarApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        disableTransitions()
        cancelCompletedNotification()

        val initialDraft = appContainer().sessionStateHolder.postRecordDraft.value
        if (initialDraft == null) {
            finishSilently()
            return
        }

        val autoAction = intent?.getStringExtra(EXTRA_AUTO_ACTION)

        setContent {
            MyApplicationTheme {
                val draft by appContainer().sessionStateHolder.postRecordDraft.collectAsStateWithLifecycle()
                var storageLabel by remember { mutableStateOf("Galeri (Movies/Kenzo Recorder)") }

                LaunchedEffect(Unit) {
                    val label = withContext(Dispatchers.IO) {
                        val cfg = try {
                            appContainer().settingsRepository.settings.first()
                        } catch (_: Exception) {
                            null
                        }
                        val active = StorageVolumeHelper.resolveActiveVolume(
                            context = this@PostRecordPopupActivity,
                            selectedVolumeId = cfg?.storageVolumeId ?: StorageVolumeHelper.DEFAULT_VOLUME_ID,
                            savedSafUri = cfg?.customStorageTreeUri
                        )
                        active?.label ?: "Galeri (Movies/Kenzo Recorder)"
                    }
                    storageLabel = label
                }

                LaunchedEffect(autoAction, draft) {
                    val current = draft ?: return@LaunchedEffect
                    if (!autoActionHandled && !autoAction.isNullOrBlank()) {
                        autoActionHandled = true
                        when (autoAction) {
                            ACTION_MODE_EDIT -> handleEdit()
                            ACTION_MODE_SAVE -> handleSave(current, openShare = false)
                            ACTION_MODE_SHARE -> handleSave(current, openShare = true)
                        }
                    }
                }

                BackHandler(enabled = !isBusy.value) {
                    // Keep draft safe in notification or dismiss popup without deleting
                    finishSilently()
                }

                val current = draft
                if (current != null) {
                    PostRecordPopupDialog(
                        draft = current,
                        storageLabel = storageLabel,
                        isBusy = isBusy.value,
                        onEdit = ::handleEdit,
                        onSave = { handleSave(current, openShare = false) },
                        onShare = { handleSave(current, openShare = true) },
                        onDiscard = { handleDiscard(current) }
                    )
                }
            }
        }
    }

    private fun handleEdit() {
        cancelCompletedNotification()
        appContainer().sessionStateHolder.promotePostRecordToEditor()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        startActivity(intent)
        finishSilently()
    }

    private fun handleSave(draft: PendingRecordingDraft, openShare: Boolean) {
        if (isBusy.value) return
        isBusy.value = true
        cancelCompletedNotification()

        lifecycleScope.launch {
            val file = draft.localTempFile
            if (file == null || !file.exists() || file.length() == 0L) {
                isBusy.value = false
                appContainer().sessionStateHolder.clearPostRecordDraft()
                Toast.makeText(this@PostRecordPopupActivity, getString(R.string.msg_file_missing), Toast.LENGTH_SHORT).show()
                finishSilently()
                return@launch
            }

            val saved = withContext(Dispatchers.IO) {
                val cfg = try {
                    appContainer().settingsRepository.settings.first()
                } catch (_: Exception) {
                    null
                }
                val activeVolume = StorageVolumeHelper.resolveActiveVolume(
                    context = this@PostRecordPopupActivity,
                    selectedVolumeId = cfg?.storageVolumeId ?: StorageVolumeHelper.DEFAULT_VOLUME_ID,
                    savedSafUri = cfg?.customStorageTreeUri
                )
                appContainer().recordingsRepository.registerCompletedRecording(
                    file = file,
                    width = draft.width,
                    height = draft.height,
                    fps = draft.fps,
                    audioSource = draft.audioSourceLabel,
                    fallbackDurationMs = draft.durationMs,
                    autoExportToGallery = cfg?.autoExportToGallery ?: true,
                    targetVolume = activeVolume
                )
            }

            appContainer().sessionStateHolder.clearPostRecordDraft()
            isBusy.value = false

            if (saved != null) {
                appContainer().sessionStateHolder.emitSaved(saved)
                if (openShare) {
                    Toast.makeText(
                        this@PostRecordPopupActivity,
                        getString(R.string.popup_saved_and_sharing),
                        Toast.LENGTH_SHORT
                    ).show()
                    val shareUri = appContainer().recordingsRepository.getShareUri(saved)
                    if (shareUri != null) {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "video/mp4"
                            putExtra(Intent.EXTRA_STREAM, shareUri)
                            putExtra(Intent.EXTRA_TITLE, saved.displayName)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        try {
                            startActivity(Intent.createChooser(shareIntent, getString(R.string.action_share)))
                        } catch (_: Exception) {
                            Toast.makeText(this@PostRecordPopupActivity, getString(R.string.msg_share_error), Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(this@PostRecordPopupActivity, getString(R.string.msg_file_missing), Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(
                        this@PostRecordPopupActivity,
                        getString(R.string.msg_recording_saved, saved.displayName),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } else {
                Toast.makeText(
                    this@PostRecordPopupActivity,
                    getString(R.string.msg_recording_error, "Gagal menyimpan file"),
                    Toast.LENGTH_SHORT
                ).show()
            }

            finishSilently()
        }
    }

    private fun handleDiscard(draft: PendingRecordingDraft) {
        if (isBusy.value) return
        cancelCompletedNotification()
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                draft.localTempFile?.delete()
            } catch (_: Exception) {
            }
        }
        appContainer().sessionStateHolder.clearPostRecordDraft()
        Toast.makeText(this, getString(R.string.editor_discarded), Toast.LENGTH_SHORT).show()
        finishSilently()
    }

    private fun cancelCompletedNotification() {
        try {
            getSystemService(NotificationManager::class.java)
                .cancel(ScreenRecordService.NOTIFICATION_ID_COMPLETED)
        } catch (_: Exception) {
        }
    }

    private fun disableTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun finishSilently() {
        finish()
        disableTransitions()
    }

    companion object {
        const val EXTRA_AUTO_ACTION = "extra_auto_action"
        const val ACTION_MODE_EDIT = "edit"
        const val ACTION_MODE_SAVE = "save"
        const val ACTION_MODE_SHARE = "share"
    }
}
