package com.example

import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.data.local.RecordingEntity
import com.example.recorder.ScreenRecordService
import com.example.ui.components.PostRecordGlassPopup
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Translucent fallback host for Popup 2 (Post-recording Glassmorphism Popup)
 * when SYSTEM_ALERT_WINDOW is not granted, or when launched from a completion notification.
 * Strictly renders Popup 2 with real saved video metadata and zero extra chrome.
 */
class PostRecordPopupActivity : ComponentActivity() {

    private var autoActionHandled = false

    private fun appContainer() = (application as RekamLayarApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        disableTransitions()
        cancelCompletedNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply {
                    blurBehindRadius = (28 * resources.displayMetrics.density).toInt()
                    dimAmount = 0f
                }
                window.setBackgroundBlurRadius((28 * resources.displayMetrics.density).toInt())
            }
        }

        val savedId = intent?.getLongExtra(EXTRA_SAVED_RECORDING_ID, -1L) ?: -1L
        val autoAction = intent?.getStringExtra(EXTRA_AUTO_ACTION)

        setContent {
            MyApplicationTheme {
                val osBlurActive = com.example.ui.components.rememberCrossWindowBlurEnabled()
                var recording by remember {
                    mutableStateOf(
                        appContainer().sessionStateHolder.lastSavedRecording.value?.takeIf {
                            savedId <= 0L || it.id == savedId
                        }
                    )
                }
                var visible by remember { mutableStateOf(false) }

                LaunchedEffect(savedId) {
                    if (recording == null && savedId > 0L) {
                        recording = withContext(Dispatchers.IO) {
                            appContainer().recordingsRepository.getRecordingById(savedId)
                        }
                    }
                    if (recording == null) {
                        finishSilently()
                    } else if (!autoActionHandled && !autoAction.isNullOrBlank()) {
                        autoActionHandled = true
                        val item = recording!!
                        when (autoAction) {
                            ACTION_MODE_SHARE -> shareAndFinish(item)
                            ACTION_MODE_EDIT -> openMainAndFinish(editRecordingId = item.id)
                            else -> visible = true
                        }
                    } else {
                        visible = true
                    }
                }

                BackHandler {
                    dismissAndFinish()
                }

                val current = recording
                if (current != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.25f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = ::dismissAndFinish
                            )
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        PostRecordGlassPopup(
                            recording = current,
                            visible = visible,
                            useTranslucentGlass = true,
                            osBlurActive = osBlurActive,
                            onPlay = { openMainAndFinish(playRecordingId = current.id) },
                            onEdit = { openMainAndFinish(editRecordingId = current.id) },
                            onShare = { shareAndFinish(current) },
                            onOpenGallery = { openMainTabAndFinish("recordings") },
                            onDismiss = ::dismissAndFinish
                        )
                    }
                }
            }
        }
    }

    private fun shareAndFinish(item: RecordingEntity) {
        lifecycleScope.launch {
            val shareUri = appContainer().recordingsRepository.getShareUri(item)
            if (shareUri != null) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "video/mp4"
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    putExtra(Intent.EXTRA_TITLE, item.displayName)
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
            finishSilently()
        }
    }

    private fun openMainTabAndFinish(tab: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_TAB, tab)
        }
        startActivity(intent)
        finishSilently()
    }

    private fun openMainAndFinish(editRecordingId: Long? = null, playRecordingId: Long? = null) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            editRecordingId?.let { putExtra(MainActivity.EXTRA_EDIT_RECORDING_ID, it) }
            playRecordingId?.let { putExtra(MainActivity.EXTRA_PLAY_RECORDING_ID, it) }
        }
        startActivity(intent)
        finishSilently()
    }

    private fun dismissAndFinish() {
        appContainer().sessionStateHolder.setLastSavedRecording(null)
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
        const val EXTRA_SAVED_RECORDING_ID = "extra_saved_recording_id"
        const val EXTRA_AUTO_ACTION = "extra_auto_action"
        const val ACTION_MODE_EDIT = "edit"
        const val ACTION_MODE_SAVE = "save"
        const val ACTION_MODE_SHARE = "share"
    }
}
