package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.data.model.RecorderSettings
import com.example.recorder.FloatingBubbleService
import com.example.recorder.RecordingPhase
import com.example.recorder.ScreenRecordService
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.SignalCrimson
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Transparent zero-chrome launcher Activity used by Quick Settings Tile,
 * Floating Bubble, and app shortcuts so the full Kenzo Recorder app never
 * opens. Only shows the system capture prompt followed by a 50% translucent
 * centered countdown overlay, then clears itself before recording starts.
 */
class QuickRecordActivity : ComponentActivity() {

    private var countdownJob: Job? = null
    private var launchStarted = false
    private var activeSettings: RecorderSettings = RecorderSettings()

    private val countdownRemaining = mutableIntStateOf(0)
    private val countdownTotal = mutableIntStateOf(1)
    private val showCountdownOverlay = mutableStateOf(false)

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            beginCountdownThenStartService(result.resultCode, data)
        } else {
            Toast.makeText(this, getString(R.string.msg_projection_denied), Toast.LENGTH_SHORT).show()
            finishSilently()
        }
    }

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (activeSettings.audioSource.requiresMicPermission &&
            grants[Manifest.permission.RECORD_AUDIO] == false
        ) {
            Toast.makeText(this, getString(R.string.msg_permission_mic_denied), Toast.LENGTH_SHORT).show()
        }
        launchScreenCapturePrompt()
    }

    private fun appContainer() = (application as RekamLayarApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        disableTransitions()

        val sessionHolder = appContainer().sessionStateHolder
        if (sessionHolder.state.value.phase != RecordingPhase.IDLE) {
            // If already recording or paused, stop right away without opening UI
            if (sessionHolder.state.value.phase == RecordingPhase.RECORDING ||
                sessionHolder.state.value.phase == RecordingPhase.PAUSED
            ) {
                ScreenRecordService.sendAction(this, ScreenRecordService.ACTION_STOP)
            }
            finishSilently()
            return
        }

        setContent {
            MyApplicationTheme {
                BackHandler {
                    cancelAndFinish()
                }
                if (showCountdownOverlay.value) {
                    TranslucentCountdownOverlay(
                        remaining = countdownRemaining.intValue,
                        total = countdownTotal.intValue,
                        onCancel = ::cancelAndFinish
                    )
                }
            }
        }

        lifecycleScope.launch {
            activeSettings = try {
                appContainer().settingsRepository.settings.first()
            } catch (_: Exception) {
                RecorderSettings()
            }
            requestPermissionsThenCapture()
        }
    }

    private fun requestPermissionsThenCapture() {
        val needed = mutableListOf<String>()
        if (activeSettings.audioSource.requiresMicPermission &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        } else {
            launchScreenCapturePrompt()
        }
    }

    private fun launchScreenCapturePrompt() {
        val manager = getSystemService(MediaProjectionManager::class.java)
        try {
            projectionLauncher.launch(manager.createScreenCaptureIntent())
        } catch (_: Exception) {
            finishSilently()
        }
    }

    private fun beginCountdownThenStartService(resultCode: Int, projectionData: Intent) {
        FloatingBubbleService.hideImmediately(this)
        val countdown = activeSettings.countdownSeconds.coerceAtLeast(0)
        val holder = appContainer().sessionStateHolder

        countdownJob?.cancel()
        countdownJob = lifecycleScope.launch {
            if (countdown > 0) {
                holder.startCountdown(countdown)
                countdownTotal.intValue = countdown
                countdownRemaining.intValue = countdown
                showCountdownOverlay.value = true

                for (sec in countdown downTo 1) {
                    countdownRemaining.intValue = sec
                    holder.updateCountdown(sec)
                    delay(1000L)
                }
            }

            // Remove all overlay pixels before capture starts so zero countdown frames are recorded
            showCountdownOverlay.value = false
            delay(180L)

            launchStarted = true
            val serviceIntent = Intent(this@QuickRecordActivity, ScreenRecordService::class.java).apply {
                action = ScreenRecordService.ACTION_START
                putExtra(ScreenRecordService.EXTRA_RESULT_CODE, resultCode)
                putExtra(ScreenRecordService.EXTRA_RESULT_DATA, projectionData)
                putExtra(ScreenRecordService.EXTRA_RESOLUTION, activeSettings.resolution.name)
                putExtra(ScreenRecordService.EXTRA_FPS, activeSettings.fps.value)
                putExtra(ScreenRecordService.EXTRA_BITRATE, activeSettings.bitrate.name)
                putExtra(ScreenRecordService.EXTRA_AUDIO_SOURCE, activeSettings.audioSource.name)
                putExtra(ScreenRecordService.EXTRA_ORIENTATION, activeSettings.orientation.name)
            }
            ContextCompat.startForegroundService(this@QuickRecordActivity, serviceIntent)
            finishSilently()
        }
    }

    private fun cancelAndFinish() {
        countdownJob?.cancel()
        countdownJob = null
        showCountdownOverlay.value = false
        if (!launchStarted && appContainer().sessionStateHolder.state.value.phase == RecordingPhase.COUNTDOWN) {
            appContainer().sessionStateHolder.markIdle()
        }
        finishSilently()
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

    override fun onDestroy() {
        countdownJob?.cancel()
        if (!launchStarted && appContainer().sessionStateHolder.state.value.phase == RecordingPhase.COUNTDOWN) {
            appContainer().sessionStateHolder.markIdle()
        }
        super.onDestroy()
    }
}

@Composable
private fun TranslucentCountdownOverlay(
    remaining: Int,
    total: Int,
    onCancel: () -> Unit
) {
    val progress by animateFloatAsState(
        targetValue = (remaining.toFloat() / total.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 320),
        label = "quick_countdown_ring"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onCancel
            )
            .testTag("quick_countdown_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.alpha(0.5f)
        ) {
            Box(
                modifier = Modifier
                    .size(132.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0D0F14))
                    .border(2.dp, ElectricCyan, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    progress = { progress },
                    color = SignalCrimson,
                    trackColor = Color.White.copy(alpha = 0.2f),
                    strokeWidth = 6.dp,
                    modifier = Modifier.size(116.dp)
                )
                Text(
                    text = remaining.toString(),
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF0D0F14))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = stringResource(R.string.countdown_tap_cancel),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
            }
        }
    }
}
