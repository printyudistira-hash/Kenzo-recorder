package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AudioSourceOption
import com.example.data.model.RecorderSettings
import com.example.data.model.RecordingMode
import com.example.data.model.VideoFps
import com.example.data.model.VideoResolution
import com.example.recorder.RealMicAudioMeter
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanGlow
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.TungstenWhite

/**
 * Glassmorphism Popup 1 (Pre-recording Floating Control Panel).
 * Matches Reference Image 1 with dark translucent bluish-black glass, luminous cyan border,
 * draggable top handle, 3 horizontal recording modes, glass dropdowns, live AudioRecord
 * visualizer, and glowing capsule "Start Recording" button.
 */
@Composable
fun PreRecordGlassPopup(
    settings: RecorderSettings,
    visible: Boolean,
    useTranslucentGlass: Boolean = true,
    onDrag: (dx: Float, dy: Float) -> Unit = { _, _ -> },
    onSelectMode: (RecordingMode) -> Unit,
    onSelectResolution: (VideoResolution) -> Unit,
    onSelectFps: (VideoFps) -> Unit,
    onSelectAudio: (AudioSourceOption) -> Unit,
    onToggleMic: () -> Unit,
    onStartRecording: () -> Unit,
    onMinimize: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val micEnabled = settings.audioSource.requiresMicPermission

    var liveAmplitude by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(micEnabled, visible) {
        if (visible && micEnabled) {
            RealMicAudioMeter.observeAmplitude(context, enabled = true).collect { amp ->
                liveAmplitude = amp
            }
        } else {
            liveAmplitude = 0f
        }
    }

    var showResMenu by remember { mutableStateOf(false) }
    var showAudioMenu by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + scaleIn(
            initialScale = 0.88f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
        ),
        exit = fadeOut(tween(170)) + scaleOut(targetScale = 0.90f, animationSpec = tween(170)),
        modifier = modifier
    ) {
        val cardShape = RoundedCornerShape(26.dp)
        val baseFill = if (useTranslucentGlass) {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0x6616222C),
                    Color(0x52101418),
                    Color(0x660E161E)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF162028),
                    ObsidianBackground,
                    Color(0xFF0E151C)
                )
            )
        }

        Box(
            modifier = Modifier
                .widthIn(min = 296.dp, max = 368.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = 20.dp,
                    shape = cardShape,
                    ambientColor = ElectricCyan.copy(alpha = 0.35f),
                    spotColor = ElectricCyan.copy(alpha = 0.45f)
                )
                .clip(cardShape)
                .background(baseFill)
                .border(
                    width = 1.4.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            ElectricCyan.copy(alpha = 0.85f),
                            ElectricCyan.copy(alpha = 0.35f),
                            ElectricCyan.copy(alpha = 0.75f)
                        )
                    ),
                    shape = cardShape
                )
                .testTag("glass_popup_pre_record")
        ) {
            // Subtle top radial cyan edge aura (does NOT blur text/icons)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(ElectricCyan.copy(alpha = 0.14f), Color.Transparent),
                                center = Offset(size.width * 0.2f, 0f),
                                radius = size.width * 0.85f
                            )
                        )
                    }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Draggable Handle + Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                onDrag(dragAmount.x, dragAmount.y)
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Top pill handle
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(ElectricCyan.copy(alpha = 0.55f))
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(ElectricCyan.copy(alpha = 0.2f))
                                    .border(1.dp, ElectricCyan.copy(alpha = 0.45f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Videocam,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.popup1_title),
                                color = TungstenWhite,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            GlassHeaderIconButton(
                                icon = Icons.Filled.Remove,
                                contentDescription = stringResource(R.string.cd_popup_minimize),
                                testTag = "popup1_minimize_button",
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onMinimize()
                                }
                            )
                            GlassHeaderIconButton(
                                icon = Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.cd_popup_settings),
                                testTag = "popup1_settings_button",
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenSettings()
                                }
                            )
                            GlassHeaderIconButton(
                                icon = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_popup_close),
                                testTag = "popup1_close_button",
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClose()
                                }
                            )
                        }
                    }
                }

                // 3 Horizontal Recording Mode Cards
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecordingModeCard(
                        label = stringResource(R.string.mode_screen_and_cam),
                        icon = Icons.Filled.Smartphone,
                        badgeIcon = Icons.Filled.PhotoCamera,
                        selected = settings.recordingMode == RecordingMode.SCREEN_AND_CAM,
                        testTag = "popup1_mode_screen_cam",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectMode(RecordingMode.SCREEN_AND_CAM)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    RecordingModeCard(
                        label = stringResource(R.string.mode_screen_only),
                        icon = Icons.Filled.Smartphone,
                        selected = settings.recordingMode == RecordingMode.SCREEN_ONLY,
                        testTag = "popup1_mode_screen_only",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectMode(RecordingMode.SCREEN_ONLY)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    RecordingModeCard(
                        label = stringResource(R.string.mode_cam_only),
                        icon = Icons.Filled.PhotoCamera,
                        selected = settings.recordingMode == RecordingMode.CAMERA_ONLY,
                        testTag = "popup1_mode_cam_only",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectMode(RecordingMode.CAMERA_ONLY)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Resolution & FPS Glass Dropdown
                Box(modifier = Modifier.fillMaxWidth()) {
                    GlassDropdownPill(
                        icon = Icons.Filled.Tv,
                        text = "${settings.resolution.shortLabel} • ${settings.fps.label}",
                        testTag = "popup1_res_fps_dropdown",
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

                // Audio Source Glass Dropdown
                Box(modifier = Modifier.fillMaxWidth()) {
                    GlassDropdownPill(
                        icon = if (settings.audioSource == AudioSourceOption.NONE) {
                            Icons.AutoMirrored.Filled.VolumeOff
                        } else {
                            Icons.AutoMirrored.Filled.VolumeUp
                        },
                        text = settings.audioSource.label,
                        testTag = "popup1_audio_dropdown",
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

                // Mic Toggle + Real-Time Cyan Audio Visualizer Row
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
                        testTag = "popup1_mic_toggle_left",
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
                            .height(34.dp)
                    )

                    GlassMicCircleButton(
                        micOn = micEnabled,
                        highlight = false,
                        testTag = "popup1_mic_toggle_right",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleMic()
                        }
                    )
                }

                // Wide Glowing Capsule Start Recording Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .shadow(
                            elevation = 14.dp,
                            shape = CircleShape,
                            ambientColor = ElectricCyan.copy(alpha = 0.45f),
                            spotColor = ElectricCyan.copy(alpha = 0.55f)
                        )
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0x52122630),
                                    Color(0x47101418),
                                    Color(0x52122630)
                                )
                            )
                        )
                        .border(
                            width = 1.6.dp,
                            brush = Brush.horizontalGradient(
                                colors = listOf(ElectricCyan, ElectricCyanGlow, ElectricCyan)
                            ),
                            shape = CircleShape
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStartRecording()
                        }
                        .testTag("popup1_start_record_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(15.dp)
                                .shadow(6.dp, CircleShape, spotColor = SignalCrimson)
                                .clip(CircleShape)
                                .background(SignalCrimson)
                        )
                        Text(
                            text = stringResource(R.string.action_start_recording_en),
                            color = TungstenWhite,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassHeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color(0x3DFFFFFF))
                .border(0.8.dp, Color(0x40FFFFFF), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = TungstenWhite,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun RecordingModeCard(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeIcon: ImageVector? = null
) {
    val shape = RoundedCornerShape(18.dp)
    val bgBrush = if (selected) {
        Brush.verticalGradient(
            colors = listOf(
                ElectricCyan.copy(alpha = 0.28f),
                Color(0x4D10232C)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0x33FFFFFF),
                Color(0x261B2630)
            )
        )
    }

    Box(
        modifier = modifier
            .height(82.dp)
            .then(
                if (selected) {
                    Modifier.shadow(10.dp, shape, spotColor = ElectricCyan.copy(alpha = 0.65f))
                } else Modifier
            )
            .clip(shape)
            .background(bgBrush)
            .border(
                width = if (selected) 1.6.dp else 0.9.dp,
                color = if (selected) ElectricCyan else GlassBorderSubtle,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) ElectricCyanGlow else ElectricCyan,
                    modifier = Modifier.size(28.dp)
                )
                if (badgeIcon != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF101418))
                            .border(0.8.dp, ElectricCyan, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(9.dp)
                        )
                    }
                }
            }
            Text(
                text = label,
                color = if (selected) TungstenWhite else SteelMuted,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GlassDropdownPill(
    icon: ImageVector,
    text: String,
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
            .clickable(onClick = onClick)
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
fun GlassMicCircleButton(
    micOn: Boolean,
    highlight: Boolean,
    testTag: String,
    onClick: () -> Unit,
    size: Dp = 44.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (highlight) ElectricCyan.copy(alpha = 0.16f) else Color(0x30FFFFFF))
            .border(
                width = 1.dp,
                color = if (highlight) ElectricCyan.copy(alpha = 0.6f) else GlassBorderSubtle,
                shape = CircleShape
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (micOn) Icons.Filled.Mic else Icons.Filled.MicOff,
            contentDescription = stringResource(R.string.cd_toggle_mic),
            tint = when {
                !micOn -> SignalCrimson
                highlight -> ElectricCyan
                else -> TungstenWhite.copy(alpha = 0.85f)
            },
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Real-time cyan equalizer bars driven strictly by actual AudioRecord amplitude.
 */
@Composable
fun RealtimeAudioVisualizer(
    amplitude: Float,
    active: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 20
) {
    val smoothAmp by animateFloatAsState(
        targetValue = if (active) amplitude.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 80),
        label = "mic_amp"
    )

    Canvas(modifier = modifier) {
        val spacing = size.width / barCount.toFloat()
        val barWidth = (spacing * 0.48f).coerceAtLeast(3f)
        val centerIdx = (barCount - 1) / 2f
        val maxHeight = size.height

        for (i in 0 until barCount) {
            val dist = kotlin.math.abs(i - centerIdx) / centerIdx.coerceAtLeast(1f)
            val envelope = (1f - dist * 0.62f).coerceIn(0.25f, 1f)
            val waveScale = 0.72f + 0.28f * kotlin.math.sin((i * 1.1f) + smoothAmp * 6f).toFloat().let { kotlin.math.abs(it) }
            val heightRatio = if (active) {
                (0.14f + smoothAmp * 0.86f * envelope * waveScale).coerceIn(0.14f, 1f)
            } else {
                0.12f
            }
            val barH = maxHeight * heightRatio
            val left = i * spacing + (spacing - barWidth) / 2f
            val top = (maxHeight - barH) / 2f
            val alpha = if (active) (0.38f + 0.62f * envelope * (0.4f + smoothAmp * 0.6f)).coerceIn(0.25f, 1f) else 0.22f

            drawRoundRect(
                color = ElectricCyan.copy(alpha = alpha),
                topLeft = Offset(left, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
            // Soft outer glow stroke on active taller bars
            if (active && smoothAmp > 0.12f && barH > maxHeight * 0.35f) {
                drawRoundRect(
                    color = ElectricCyanGlow.copy(alpha = 0.28f * smoothAmp),
                    topLeft = Offset(left - 1f, top - 1f),
                    size = Size(barWidth + 2f, barH + 2f),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                    style = Stroke(width = 1.5f)
                )
            }
        }
    }
}
