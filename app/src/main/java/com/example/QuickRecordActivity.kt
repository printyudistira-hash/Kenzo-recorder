package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.model.AudioSourceOption
import com.example.data.model.RecorderSettings
import com.example.data.model.RecordingMode
import com.example.recorder.CameraRecordService
import com.example.recorder.FloatingBubbleService
import com.example.recorder.RecordingPhase
import com.example.recorder.ScreenRecordService
import com.example.ui.components.PreRecordGlassPopup
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.SignalCrimson
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Transparent zero-chrome launcher Activity used by Quick Settings Tile,
 * Floating Bubble, Popup 1, and app shortcuts so the full Kenzo Recorder app
 * never opens automatically.
 *
 * - If overlay permission is granted and launched from QS Tile, immediately
 *   hands off to FloatingBubbleService Popup 1 (with native Android 12+ blur-behind)
 *   and closes itself so the QS shade collapses smoothly.
 * - If overlay permission is missing, renders Popup 1 inline over a transparent window.
 * - Handles Screen Only, Screen + Cam (with PiP), and Cam Only (no MediaProjection).
 */
class QuickRecordActivity : ComponentActivity() {

    private var countdownJob: Job? = null
    private var launchStarted = false
    private var activeSettings: RecorderSettings = RecorderSettings()

    private val countdownRemaining = mutableIntStateOf(0)
    private val countdownTotal = mutableIntStateOf(1)
    private val showCountdownOverlay = mutableStateOf(false)
    private val showInlinePopup1 = mutableStateOf(false)

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            beginCountdownThenStartScreenService(result.resultCode, data)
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
        val needsCam = activeSettings.recordingMode == RecordingMode.CAMERA_ONLY ||
            activeSettings.recordingMode == RecordingMode.SCREEN_AND_CAM
        if (needsCam && grants[Manifest.permission.CAMERA] == false) {
            Toast.makeText(this, getString(R.string.msg_camera_permission_needed), Toast.LENGTH_SHORT).show()
            if (activeSettings.recordingMode == RecordingMode.CAMERA_ONLY) {
                finishSilently()
                return@registerForActivityResult
            }
        }
        continueAfterPermissions()
    }

    private fun appContainer() = (application as RekamLayarApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        disableTransitions()

        val sessionHolder = appContainer().sessionStateHolder
        if (sessionHolder.state.value.phase != RecordingPhase.IDLE) {
            if (sessionHolder.state.value.phase == RecordingPhase.RECORDING ||
                sessionHolder.state.value.phase == RecordingPhase.PAUSED
            ) {
                ScreenRecordService.sendAction(this, ScreenRecordService.ACTION_STOP)
                CameraRecordService.sendStop(this)
            }
            finishSilently()
            return
        }

        val skipPopup = intent?.getBooleanExtra(EXTRA_SKIP_POPUP, false) == true
        val showPopup1 = intent?.getBooleanExtra(EXTRA_SHOW_POPUP1, !skipPopup) ?: !skipPopup
        val forceInline = intent?.getBooleanExtra(EXTRA_FORCE_INLINE_POPUP, false) == true

        // When launched from QS Tile with overlay permission, delegate directly to real floating Popup 1
        if (showPopup1 && !skipPopup && !forceInline && FloatingBubbleService.canDrawOverlays(this)) {
            val launched = FloatingBubbleService.showPreRecordPopup(this)
            if (launched) {
                // Keep transparent host alive briefly so startForeground() gets foreground exemption on Android 14+
                lifecycleScope.launch {
                    delay(140L)
                    if (!isFinishing && !isDestroyed) {
                        finishSilently()
                    }
                }
                return
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !skipPopup) {
            runCatching {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply {
                    blurBehindRadius = (28 * resources.displayMetrics.density).toInt()
                    dimAmount = 0f
                }
                window.setBackgroundBlurRadius((28 * resources.displayMetrics.density).toInt())
            }
        }

        setContent {
            MyApplicationTheme {
                val liveSettings by appContainer().settingsRepository.settings.collectAsState(initial = activeSettings)
                val osBlurActive = com.example.ui.components.rememberCrossWindowBlurEnabled()

                BackHandler {
                    cancelAndFinish()
                }

                if (showCountdownOverlay.value) {
                    TranslucentCountdownOverlay(
                        remaining = countdownRemaining.intValue,
                        total = countdownTotal.intValue,
                        onCancel = ::cancelAndFinish
                    )
                } else if (showInlinePopup1.value) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.25f))
                            .padding(horizontal = 22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        PreRecordGlassPopup(
                            settings = liveSettings,
                            visible = showInlinePopup1.value,
                            useTranslucentGlass = true,
                            osBlurActive = osBlurActive,
                            onSelectMode = { mode ->
                                lifecycleScope.launch {
                                    appContainer().settingsRepository.setRecordingMode(mode)
                                }
                            },
                            onSelectOrientation = { orientation ->
                                lifecycleScope.launch {
                                    appContainer().settingsRepository.setOrientation(orientation)
                                }
                            },
                            onSelectResolution = { res ->
                                lifecycleScope.launch {
                                    appContainer().settingsRepository.setResolution(res)
                                }
                            },
                            onSelectFps = { fps ->
                                lifecycleScope.launch {
                                    appContainer().settingsRepository.setFps(fps)
                                }
                            },
                            onSelectAudio = { audio ->
                                lifecycleScope.launch {
                                    appContainer().settingsRepository.setAudioSource(audio)
                                }
                            },
                            onToggleMic = {
                                lifecycleScope.launch {
                                    val next = when (liveSettings.audioSource) {
                                        AudioSourceOption.NONE -> AudioSourceOption.MIC
                                        AudioSourceOption.INTERNAL -> AudioSourceOption.BOTH
                                        AudioSourceOption.MIC -> AudioSourceOption.NONE
                                        AudioSourceOption.BOTH -> AudioSourceOption.INTERNAL
                                    }
                                    appContainer().settingsRepository.setAudioSource(next)
                                }
                            },
                            onStartRecording = {
                                activeSettings = liveSettings
                                showInlinePopup1.value = false
                                requestPermissionsThenCapture()
                            },
                            onMinimize = ::cancelAndFinish,
                            onOpenSettings = {
                                val settingsIntent = Intent(this@QuickRecordActivity, MainActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                    putExtra(MainActivity.EXTRA_OPEN_TAB, "settings")
                                }
                                startActivity(settingsIntent)
                                finishSilently()
                            },
                            onClose = ::cancelAndFinish
                        )
                    }
                }
            }
        }

        lifecycleScope.launch {
            activeSettings = try {
                appContainer().settingsRepository.settings.first()
            } catch (_: Exception) {
                RecorderSettings()
            }
            if (showPopup1 && !skipPopup) {
                showInlinePopup1.value = true
            } else {
                requestPermissionsThenCapture()
            }
        }
    }

    private fun requestPermissionsThenCapture() {
        val needed = mutableListOf<String>()
        if (activeSettings.audioSource.requiresMicPermission &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        val needsCam = activeSettings.recordingMode == RecordingMode.CAMERA_ONLY ||
            activeSettings.recordingMode == RecordingMode.SCREEN_AND_CAM
        if (needsCam &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.CAMERA)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        } else {
            continueAfterPermissions()
        }
    }

    private fun continueAfterPermissions() {
        if (activeSettings.recordingMode == RecordingMode.CAMERA_ONLY) {
            beginCountdownThenStartCameraService()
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

    private fun beginCountdownThenStartCameraService() {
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

            showCountdownOverlay.value = false
            delay(140L)

            launchStarted = true
            val camIntent = Intent(this@QuickRecordActivity, CameraRecordService::class.java).apply {
                action = CameraRecordService.ACTION_START
                putExtra(ScreenRecordService.EXTRA_RESOLUTION, activeSettings.resolution.name)
                putExtra(ScreenRecordService.EXTRA_FPS, activeSettings.fps.value)
                putExtra(ScreenRecordService.EXTRA_BITRATE, activeSettings.bitrate.name)
                putExtra(ScreenRecordService.EXTRA_AUDIO_SOURCE, activeSettings.audioSource.name)
                putExtra(ScreenRecordService.EXTRA_ORIENTATION, activeSettings.orientation.name)
            }
            ContextCompat.startForegroundService(this@QuickRecordActivity, camIntent)
            finishSilently()
        }
    }

    private fun beginCountdownThenStartScreenService(resultCode: Int, projectionData: Intent) {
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
                putExtra(ScreenRecordService.EXTRA_RECORDING_MODE, activeSettings.recordingMode.name)
            }
            ContextCompat.startForegroundService(this@QuickRecordActivity, serviceIntent)
            finishSilently()
        }
    }

    private fun cancelAndFinish() {
        countdownJob?.cancel()
        countdownJob = null
        showCountdownOverlay.value = false
        showInlinePopup1.value = false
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

    companion object {
        const val EXTRA_SHOW_POPUP1 = "extra_show_popup1"
        const val EXTRA_SKIP_POPUP = "extra_skip_popup"
        const val EXTRA_FORCE_INLINE_POPUP = "extra_force_inline_popup"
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
                    .background(Color(0xFF101418))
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
                    .background(Color(0xFF101418))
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
