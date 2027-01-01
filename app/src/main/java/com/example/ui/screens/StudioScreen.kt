package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.RecordingEntity
import com.example.data.local.StorageInfo
import com.example.data.model.AudioSourceOption
import com.example.data.model.CaptureOrientation
import com.example.data.model.RecorderSettings
import com.example.data.model.RecordingMode
import com.example.data.model.VideoFps
import com.example.data.model.VideoResolution
import com.example.recorder.RealMicAudioMeter
import com.example.recorder.RecordingPhase
import com.example.recorder.RecordingSessionState
import com.example.ui.components.FrostedGlassCard
import com.example.ui.components.GlassMicCircleButton
import com.example.ui.components.LiveSignalBars
import com.example.ui.components.LocalThumbnailImage
import com.example.ui.components.OrientationModeSelector
import com.example.ui.components.RealtimeAudioVisualizer
import com.example.ui.components.RecordingModeCard
import com.example.ui.components.SecondaryTransportButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.theme.AmberPause
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanGlow
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.TungstenWhite
import com.example.util.Formatters
import java.io.File

private enum class StudioPicker { NONE, COUNTDOWN }

@Composable
fun StudioScreen(
    settings: RecorderSettings,
    sessionState: RecordingSessionState,
    latestRecording: RecordingEntity?,
    totalRecordingsCount: Int,
    storageInfo: StorageInfo,
    entranceReady: Boolean = true,
    onStartRecord: () -> Unit,
    onPauseResume: () -> Unit,
    onStopRecord: () -> Unit,
    onCancelCountdown: () -> Unit,
    onSelectMode: (RecordingMode) -> Unit,
    onSelectOrientation: (CaptureOrientation) -> Unit,
    onToggleMic: () -> Unit,
    onSelectAudio: (AudioSourceOption) -> Unit,
    onSelectResolution: (VideoResolution) -> Unit,
    onSelectFps: (VideoFps) -> Unit,
    onSelectCountdown: (Int) -> Unit,
    onOpenFloatingPopup: () -> Unit,
    onRequestAddQsTile: () -> Unit,
    onOpenRecording: (RecordingEntity) -> Unit,
    onNavigateToRecordings: () -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var activePicker by remember { mutableStateOf(StudioPicker.NONE) }
    var showResMenu by remember { mutableStateOf(false) }
    var showAudioMenu by remember { mutableStateOf(false) }

    val isIdle = sessionState.phase == RecordingPhase.IDLE
    val isRecordingOrPaused = sessionState.phase == RecordingPhase.RECORDING ||
        sessionState.phase == RecordingPhase.PAUSED
    val micEnabled = settings.audioSource.requiresMicPermission

    // Smooth staggered slide-up & fade-in entrance triggered once splash exits
    val entranceProgress = remember { Animatable(if (entranceReady) 1f else 0f) }
    LaunchedEffect(entranceReady) {
        if (entranceReady && entranceProgress.value < 1f) {
            entranceProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
            )
        }
    }
    val ep = entranceProgress.value

    // Soft cyan breathing glow on Start Recording button
    val glowPulse = rememberInfiniteTransition(label = "studio_start_glow")
    val ctaGlowAlpha by glowPulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.68f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cta_glow_alpha"
    )

    var liveAmplitude by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(micEnabled, isIdle, sessionState.phase) {
        if (micEnabled && (isIdle || sessionState.phase == RecordingPhase.RECORDING)) {
            RealMicAudioMeter.observeAmplitude(context, enabled = true).collect { amp ->
                liveAmplitude = amp
            }
        } else {
            liveAmplitude = 0f
        }
    }

    fun Modifier.staggeredSlideFade(start: Float, end: Float): Modifier {
        val local = ((ep - start) / (end - start).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        val eased = 1f - (1f - local) * (1f - local) * (1f - local)
        return this.graphicsLayer {
            alpha = eased
            translationY = (1f - eased) * 26.dp.toPx()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ElectricCyan.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.22f, size.height * 0.08f),
                        radius = size.width * 0.78f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ElectricCyan.copy(alpha = 0.09f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.45f),
                        radius = size.width * 0.65f
                    )
                )
            }
            .padding(contentPadding),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredSlideFade(0.00f, 0.45f),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(ElectricCyan.copy(alpha = 0.18f))
                            .border(1.2.dp, ElectricCyan.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = stringResource(R.string.app_name),
                            tint = ElectricCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            color = TungstenWhite,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${settings.resolution.shortLabel} • ${settings.fps.label} • ${settings.orientation.shortLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SteelMuted
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(Color(0x2EFFFFFF))
                            .border(1.dp, ElectricCyan.copy(alpha = 0.45f), CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenFloatingPopup()
                            }
                            .padding(horizontal = 12.dp)
                            .testTag("studio_open_popup_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Layers,
                                contentDescription = stringResource(R.string.studio_open_floating_popup),
                                tint = ElectricCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.studio_popup_chip),
                                style = MaterialTheme.typography.labelSmall,
                                color = TungstenWhite,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    LiveSignalBars(
                        active = sessionState.phase == RecordingPhase.RECORDING,
                        tint = when (sessionState.phase) {
                            RecordingPhase.RECORDING -> SignalCrimson
                            RecordingPhase.PAUSED -> AmberPause
                            else -> ElectricCyan
                        }
                    )
                }
            }

            // Unified Frosted Charcoal Glass Cockpit Card
            FrostedGlassCard(
                cornerRadius = 26.dp,
                osBlurActive = false,
                useTranslucentGlass = true,
                accentGlowCenter = Offset(0.22f, 0.06f),
                accentGlowAlpha = 0.14f,
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredSlideFade(0.12f, 0.72f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    AnimatedVisibility(visible = !isIdle, enter = fadeIn(), exit = fadeOut()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatusPillBadge(phase = sessionState.phase)

                            Text(
                                text = if (sessionState.phase == RecordingPhase.COUNTDOWN) {
                                    sessionState.countdownRemaining.toString()
                                } else {
                                    Formatters.formatTimecodeFull(sessionState.elapsedMs)
                                },
                                style = MaterialTheme.typography.displayLarge,
                                color = when (sessionState.phase) {
                                    RecordingPhase.RECORDING -> TungstenWhite
                                    RecordingPhase.PAUSED -> AmberPause
                                    RecordingPhase.COUNTDOWN -> ElectricCyanGlow
                                    else -> TungstenWhite.copy(alpha = 0.85f)
                                },
                                modifier = Modifier.testTag("studio_timecode_text")
                            )

                            if (isRecordingOrPaused && sessionState.activeWidth > 0) {
                                Text(
                                    text = "${sessionState.activeWidth}×${sessionState.activeHeight} • ${sessionState.activeFps} FPS • ${sessionState.activeAudioSource.shortLabel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricCyan
                                )
                            }

                            if (isRecordingOrPaused) {
                                SecondaryTransportButton(
                                    isPaused = sessionState.phase == RecordingPhase.PAUSED,
                                    onPauseResume = onPauseResume,
                                    onStop = onStopRecord
                                )
                            } else if (sessionState.phase == RecordingPhase.COUNTDOWN) {
                                TextButton(
                                    onClick = onCancelCountdown,
                                    modifier = Modifier.testTag("studio_cancel_countdown_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_cancel_countdown),
                                        color = AmberPause,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }

                    // 3 Horizontal Recording Modes (Matching Popup 1)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecordingModeCard(
                            label = stringResource(R.string.mode_screen_and_cam),
                            icon = Icons.Filled.Smartphone,
                            badgeIcon = Icons.Filled.PhotoCamera,
                            selected = settings.recordingMode == RecordingMode.SCREEN_AND_CAM,
                            testTag = "studio_mode_screen_cam",
                            onClick = {
                                if (isIdle) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectMode(RecordingMode.SCREEN_AND_CAM)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        RecordingModeCard(
                            label = stringResource(R.string.mode_screen_only),
                            icon = Icons.Filled.Smartphone,
                            selected = settings.recordingMode == RecordingMode.SCREEN_ONLY,
                            testTag = "studio_mode_screen_only",
                            onClick = {
                                if (isIdle) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectMode(RecordingMode.SCREEN_ONLY)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        RecordingModeCard(
                            label = stringResource(R.string.mode_cam_only),
                            icon = Icons.Filled.PhotoCamera,
                            selected = settings.recordingMode == RecordingMode.CAMERA_ONLY,
                            testTag = "studio_mode_cam_only",
                            onClick = {
                                if (isIdle) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectMode(RecordingMode.CAMERA_ONLY)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Resolution & FPS Glass Dropdown
                    Box(modifier = Modifier.fillMaxWidth()) {
                        StudioGlassDropdownRow(
                            icon = Icons.Filled.Tv,
                            text = "${settings.resolution.shortLabel} • ${settings.fps.label}",
                            enabled = isIdle,
                            testTag = "quick_resolution_tile",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showResMenu = true
                            }
                        )
                        DropdownMenu(
                            expanded = showResMenu,
                            onDismissRequest = { showResMenu = false },
                            containerColor = Color(0xEE141D25)
                        ) {
                            VideoResolution.entries.forEach { res ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = res.label,
                                            color = if (res == settings.resolution) ElectricCyan else TungstenWhite
                                        )
                                    },
                                    onClick = {
                                        onSelectResolution(res)
                                        showResMenu = false
                                    }
                                )
                            }
                            VideoFps.entries.forEach { fps ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "FPS: ${fps.label}",
                                            color = if (fps == settings.fps) ElectricCyan else SteelMuted
                                        )
                                    },
                                    onClick = {
                                        onSelectFps(fps)
                                        showResMenu = false
                                    }
                                )
                            }
                        }
                    }

                    // Audio Source Glass Dropdown + Countdown Chip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            StudioGlassDropdownRow(
                                icon = if (settings.audioSource == AudioSourceOption.NONE) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                text = settings.audioSource.label,
                                enabled = isIdle,
                                testTag = "quick_audio_tile",
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showAudioMenu = true
                                }
                            )
                            DropdownMenu(
                                expanded = showAudioMenu,
                                onDismissRequest = { showAudioMenu = false },
                                containerColor = Color(0xEE141D25)
                            ) {
                                AudioSourceOption.entries.forEach { src ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = src.label,
                                                color = if (src == settings.audioSource) ElectricCyan else TungstenWhite
                                            )
                                        },
                                        onClick = {
                                            onSelectAudio(src)
                                            showAudioMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(CircleShape)
                                .background(Color(0x38FFFFFF))
                                .border(0.9.dp, Color(0x33FFFFFF), CircleShape)
                                .clickable(enabled = isIdle) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activePicker = StudioPicker.COUNTDOWN
                                }
                                .padding(horizontal = 12.dp)
                                .testTag("quick_countdown_tile"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = stringResource(R.string.label_countdown),
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (settings.countdownSeconds == 0) "0d" else "${settings.countdownSeconds}d",
                                color = TungstenWhite,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    // Orientation Mode Selector (Auto / Potret / Landscape)
                    OrientationModeSelector(
                        selected = settings.orientation,
                        enabled = isIdle,
                        onSelect = onSelectOrientation,
                        testTagPrefix = "studio_orientation"
                    )

                    // Live Real-Time AudioRecord Visualizer Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassMicCircleButton(
                            micOn = micEnabled,
                            highlight = micEnabled,
                            testTag = "studio_mic_toggle_left",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleMic()
                            }
                        )

                        RealtimeAudioVisualizer(
                            amplitude = liveAmplitude,
                            active = micEnabled,
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        )

                        GlassMicCircleButton(
                            micOn = micEnabled,
                            highlight = false,
                            testTag = "studio_mic_toggle_right",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleMic()
                            }
                        )
                    }

                    // Wide Glowing Capsule Start Recording Button with subtle breathing cyan glow
                    if (isIdle) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .shadow(
                                    elevation = 16.dp,
                                    shape = CircleShape,
                                    ambientColor = ElectricCyan.copy(alpha = ctaGlowAlpha * 0.7f),
                                    spotColor = ElectricCyanGlow.copy(alpha = ctaGlowAlpha)
                                )
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color(0x66122630),
                                            Color(0x52101418),
                                            Color(0x66122630)
                                        )
                                    )
                                )
                                .border(
                                    width = 1.6.dp,
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            ElectricCyan.copy(alpha = 0.75f + ctaGlowAlpha * 0.25f),
                                            ElectricCyanGlow,
                                            ElectricCyan.copy(alpha = 0.75f + ctaGlowAlpha * 0.25f)
                                        )
                                    ),
                                    shape = CircleShape
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onStartRecord()
                                }
                                .testTag("studio_start_record_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .shadow(8.dp, CircleShape, spotColor = SignalCrimson)
                                        .clip(CircleShape)
                                        .background(SignalCrimson)
                                )
                                Text(
                                    text = stringResource(R.string.action_start_recording_en),
                                    color = TungstenWhite,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Quick Settings Tile Prompt Glass Card
            Surface(
                onClick = onRequestAddQsTile,
                shape = RoundedCornerShape(20.dp),
                color = Color(0x4216222C),
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredSlideFade(0.32f, 0.88f)
                    .border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                    .testTag("studio_add_qs_tile_card")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(ElectricCyan.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DashboardCustomize,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.studio_qs_prompt),
                            style = MaterialTheme.typography.titleMedium,
                            color = TungstenWhite
                        )
                        Text(
                            text = stringResource(R.string.studio_qs_prompt_sub),
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = ElectricCyan
                    )
                }
            }

            // Storage & Library Glass Summary Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0x42141D25),
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredSlideFade(0.42f, 0.96f)
                    .border(1.dp, GlassBorderSubtle, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Storage,
                                contentDescription = stringResource(R.string.label_free_storage),
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = storageInfo.activeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SteelMuted
                                )
                                Text(
                                    text = "${stringResource(R.string.label_free_storage)}: ${Formatters.formatFileSize(storageInfo.freeBytes)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TungstenWhite
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.label_total_recordings),
                                style = MaterialTheme.typography.labelSmall,
                                color = SteelMuted
                            )
                            Text(
                                text = "$totalRecordingsCount video",
                                style = MaterialTheme.typography.titleMedium,
                                color = TungstenWhite
                            )
                        }
                    }

                    val usedRatio = if (storageInfo.totalBytes > 0L) {
                        ((storageInfo.totalBytes - storageInfo.freeBytes).toFloat() / storageInfo.totalBytes.toFloat())
                            .coerceIn(0f, 1f)
                    } else 0f
                    LinearProgressIndicator(
                        progress = { usedRatio },
                        color = if (usedRatio > 0.88f) SignalCrimson else ElectricCyan,
                        trackColor = Color(0x33FFFFFF),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                    )
                }
            }

            // Latest Recording Glass Preview Card
            if (latestRecording != null) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.staggeredSlideFade(0.50f, 1.00f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.label_latest_recording),
                            style = MaterialTheme.typography.titleMedium,
                            color = TungstenWhite
                        )
                        TextButton(
                            onClick = onNavigateToRecordings,
                            modifier = Modifier.testTag("studio_view_all_button")
                        ) {
                            Text(
                                text = stringResource(R.string.action_view_all),
                                color = ElectricCyan
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = { onOpenRecording(latestRecording) },
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0x38FFFFFF),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(0.9.dp, GlassBorderSubtle, RoundedCornerShape(20.dp))
                            .testTag("studio_latest_recording_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(102.dp)
                                    .aspectRatio(16f / 10f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF0A0D12)),
                                contentAlignment = Alignment.Center
                            ) {
                                val thumbFile = latestRecording.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                                if (thumbFile != null) {
                                    LocalThumbnailImage(
                                        file = thumbFile,
                                        contentDescription = stringResource(R.string.cd_video_thumbnail, latestRecording.displayName),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                        fallback = {
                                            Icon(
                                                imageVector = Icons.Filled.VideoLibrary,
                                                contentDescription = null,
                                                tint = ElectricCyan,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.VideoLibrary,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.58f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        tint = TungstenWhite,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = latestRecording.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TungstenWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${Formatters.formatTimecodeFull(latestRecording.durationMs)}  |  ${Formatters.formatFileSize(latestRecording.fileSizeBytes)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricCyan
                                )
                                Text(
                                    text = Formatters.formatDateTime(latestRecording.createdAtMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SteelMuted
                                )
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredSlideFade(0.50f, 1.00f)
                        .aspectRatio(16f / 7.5f)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, GlassBorderSubtle, RoundedCornerShape(20.dp))
                ) {
                    Image(
                        painter = painterResource(R.drawable.img_studio_empty_1798819752442),
                        contentDescription = stringResource(R.string.empty_recordings_title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        ObsidianBackground.copy(alpha = 0.9f),
                                        ObsidianBackground.copy(alpha = 0.25f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(20.dp)
                            .widthIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.empty_recordings_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TungstenWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.settings_show_touches_tip),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SteelMuted
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    if (activePicker == StudioPicker.COUNTDOWN) {
        SingleChoiceDialog(
            title = stringResource(R.string.label_countdown),
            options = listOf(0, 3, 5, 10),
            selected = settings.countdownSeconds,
            labelProvider = { if (it == 0) "Tanpa hitung mundur" else "$it detik" },
            onSelect = {
                onSelectCountdown(it)
                activePicker = StudioPicker.NONE
            },
            onDismiss = { activePicker = StudioPicker.NONE }
        )
    }
}

@Composable
private fun StudioGlassDropdownRow(
    icon: ImageVector,
    text: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(CircleShape)
            .background(Color(0x38FFFFFF))
            .border(0.9.dp, Color(0x33FFFFFF), CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = text,
            color = TungstenWhite,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = TungstenWhite.copy(alpha = 0.85f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun <T> SingleChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    labelProvider: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    subtitle: String? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141D25),
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TungstenWhite
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { option ->
                    val isSelected = option == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onSelect(option) }
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelect(option) }
                        )
                        Text(
                            text = labelProvider(option),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isSelected) TungstenWhite else SteelMuted,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                if (subtitle != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SteelMuted
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = ElectricCyan)
            }
        }
    )
}
