package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Videocam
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
import com.example.data.model.CaptureOrientation
import com.example.data.model.RecorderSettings
import com.example.data.model.RecordingMode
import com.example.data.model.VideoFps
import com.example.data.model.VideoResolution
import com.example.recorder.RealMicAudioMeter
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanGlow
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.TungstenWhite

/**
 * Glassmorphism Popup 1 (Pre-recording Floating Control Panel).
 * Styled closely after Reference Image 1 with cool bluish-slate frosted glass,
 * luminous cyan neon perimeter bloom, inline glass accordion dropdowns
 * (compatible with FLAG_NOT_FOCUSABLE persistent overlays), tapered live cyan
 * AudioRecord visualizer, Auto/Potret/Landscape selector, and glowing Start Recording capsule.
 */
@Composable
fun PreRecordGlassPopup(
    settings: RecorderSettings,
    visible: Boolean,
    useTranslucentGlass: Boolean = true,
    osBlurActive: Boolean = false,
    onSelectMode: (RecordingMode) -> Unit,
    onSelectOrientation: (CaptureOrientation) -> Unit = {},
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

    var resExpanded by remember { mutableStateOf(false) }
    var audioExpanded by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + scaleIn(
            initialScale = 0.88f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
        ),
        exit = fadeOut(tween(170)) + scaleOut(targetScale = 0.90f, animationSpec = tween(170)),
        modifier = modifier
    ) {
        FrostedGlassCard(
            cornerRadius = 24.dp,
            osBlurActive = osBlurActive,
            useTranslucentGlass = useTranslucentGlass,
            isPopup2Style = false,
            accentGlowCenter = Offset(0.20f, 0.04f),
            accentGlowAlpha = 0.22f,
            modifier = Modifier
                .widthIn(min = 252.dp, max = 320.dp)
                .fillMaxWidth()
                .testTag("glass_popup_pre_record")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 13.dp, end = 13.dp, top = 10.dp, bottom = 13.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                // Top Handle + Header Row
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(Color(0xB89AD4E4))
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x660D3847))
                                    .border(1.dp, Color(0x6600E5FF), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Videocam,
                                    contentDescription = null,
                                    tint = Color(0xFF1DF2FF),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.popup1_title),
                                color = TungstenWhite,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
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

                // 3 Horizontal Recording Mode Cards matching Reference 1
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    RecordingModeCard(
                        label = stringResource(R.string.mode_screen_and_cam),
                        icon = Icons.Filled.Smartphone,
                        badgeIcon = Icons.Filled.PhotoCamera,
                        selected = settings.recordingMode == RecordingMode.SCREEN_AND_CAM,
                        compact = true,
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
                        compact = true,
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
                        compact = true,
                        testTag = "popup1_mode_cam_only",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectMode(RecordingMode.CAMERA_ONLY)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Inline Expandable Resolution & FPS Glass Capsule (safe inside FLAG_NOT_FOCUSABLE overlay)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassDropdownPill(
                        icon = Icons.Filled.Tv,
                        text = "${settings.resolution.shortLabel} • ${settings.fps.label}",
                        expanded = resExpanded,
                        testTag = "popup1_res_fps_dropdown",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            audioExpanded = false
                            resExpanded = !resExpanded
                        }
                    )
                    AnimatedVisibility(
                        visible = resExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xA6162433))
                                .border(0.9.dp, Color(0x456CEBFF), RoundedCornerShape(16.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                VideoResolution.entries.forEach { res ->
                                    GlassChoiceChip(
                                        label = res.shortLabel,
                                        selected = res == settings.resolution,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectResolution(res)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                VideoFps.entries.forEach { fps ->
                                    GlassChoiceChip(
                                        label = fps.label,
                                        selected = fps == settings.fps,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectFps(fps)
                                            resExpanded = false
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Inline Expandable Audio Source Glass Capsule
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassDropdownPill(
                        icon = if (settings.audioSource == AudioSourceOption.NONE) {
                            Icons.AutoMirrored.Filled.VolumeOff
                        } else {
                            Icons.AutoMirrored.Filled.VolumeUp
                        },
                        text = settings.audioSource.label,
                        expanded = audioExpanded,
                        testTag = "popup1_audio_dropdown",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            resExpanded = false
                            audioExpanded = !audioExpanded
                        }
                    )
                    AnimatedVisibility(
                        visible = audioExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xA6162433))
                                .border(0.9.dp, Color(0x456CEBFF), RoundedCornerShape(16.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            AudioSourceOption.entries.forEach { src ->
                                val isSel = src == settings.audioSource
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSel) Color(0x4400D5E8) else Color.Transparent)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectAudio(src)
                                            audioExpanded = false
                                        }
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = src.label,
                                        color = if (isSel) TungstenWhite else Color(0xFFD0DCE8),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    if (isSel) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = ElectricCyanGlow,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Compact Orientation Mode Selector (Auto / Potret / Landscape)
                OrientationModeSelector(
                    selected = settings.orientation,
                    compact = true,
                    onSelect = onSelectOrientation,
                    testTagPrefix = "popup1_orientation"
                )

                // Mic Toggle Circles + Tapered Real-Time Cyan Equalizer matching Reference 1
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassMicCircleButton(
                        micOn = micEnabled,
                        highlight = true,
                        size = 37.dp,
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
                            .height(32.dp)
                    )

                    GlassMicCircleButton(
                        micOn = micEnabled,
                        highlight = false,
                        size = 37.dp,
                        testTag = "popup1_mic_toggle_right",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleMic()
                        }
                    )
                }

                // Wide Glowing Capsule Start Recording Button matching Reference 1
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .drawBehind {
                            drawRoundRect(
                                color = ElectricCyan.copy(alpha = 0.25f),
                                topLeft = Offset(-2.dp.toPx(), -2.dp.toPx()),
                                size = Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()),
                                cornerRadius = CornerRadius(size.height / 2f + 2.dp.toPx()),
                                style = Stroke(width = 5.dp.toPx())
                            )
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x961D3A4A),
                                    Color(0x88132632),
                                    Color(0x960F2430)
                                )
                            )
                        )
                        .border(
                            width = 1.6.dp,
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xCC3CEBFF),
                                    Color(0xFF6EFBFF),
                                    Color(0xCC3CEBFF)
                                )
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
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(29.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) Color(0x6600D5E8) else Color(0x2EFFFFFF))
            .border(
                width = if (selected) 1.1.dp else 0.7.dp,
                color = if (selected) ElectricCyanGlow else Color(0x33FFFFFF),
                shape = RoundedCornerShape(9.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) TungstenWhite else Color(0xFFD0DCE8),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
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
            .size(32.dp)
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
                .size(27.dp)
                .clip(CircleShape)
                .background(Color(0x4A3A4F62))
                .border(0.9.dp, Color(0x4AFFFFFF), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = TungstenWhite,
                modifier = Modifier.size(14.5.dp)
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
    badgeIcon: ImageVector? = null,
    compact: Boolean = false
) {
    val shape = RoundedCornerShape(if (compact) 15.dp else 18.dp)
    val bgBrush = if (selected) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0x94169FB8),
                Color(0x88105C70),
                Color(0x900D4454)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0x5263788D),
                Color(0x46415467)
            )
        )
    }

    Box(
        modifier = modifier
            .height(if (compact) 73.dp else 86.dp)
            .then(
                if (selected) {
                    Modifier.drawBehind {
                        drawRoundRect(
                            color = ElectricCyanGlow.copy(alpha = 0.28f),
                            topLeft = Offset(-2.dp.toPx(), -2.dp.toPx()),
                            size = Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()),
                            cornerRadius = CornerRadius((if (compact) 16.dp else 19.dp).toPx()),
                            style = Stroke(width = (if (compact) 5.dp else 6.dp).toPx())
                        )
                    }
                } else Modifier
            )
            .clip(shape)
            .background(bgBrush)
            .border(
                width = if (selected) (if (compact) 1.7.dp else 2.dp) else 0.9.dp,
                color = if (selected) Color(0xFF5AF4FF) else Color(0x38FFFFFF),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 4.dp else 6.dp, vertical = if (compact) 8.dp else 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) Color(0xFF3BF7FF) else Color(0xFF14EBFF),
                    modifier = Modifier.size(if (compact) 25.dp else 30.dp)
                )
                if (badgeIcon != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(if (compact) 13.dp else 15.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0D4454))
                            .border(0.9.dp, Color(0xFF3BF7FF), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = Color(0xFF3BF7FF),
                            modifier = Modifier.size(if (compact) 8.dp else 9.dp)
                        )
                    }
                }
            }
            Text(
                text = label,
                color = TungstenWhite,
                style = MaterialTheme.typography.labelSmall,
                fontSize = if (compact) 9.5.sp else 11.sp,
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
    expanded: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(41.dp)
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0x5A677C91),
                        Color(0x4E46586B)
                    )
                )
            )
            .border(
                width = if (expanded) 1.2.dp else 0.9.dp,
                color = if (expanded) ElectricCyanGlow else Color(0x3DFFFFFF),
                shape = CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color(0xFF1CEBFF),
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = text,
            color = TungstenWhite,
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = TungstenWhite,
            modifier = Modifier.size(18.dp)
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
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0x523F5366),
                        Color(0x4A2B3A49)
                    )
                )
            )
            .border(
                width = 1.dp,
                color = if (micOn && highlight) Color(0x554BEFFF) else Color(0x3DFFFFFF),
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
                highlight -> Color(0xFF1EF0FF)
                else -> TungstenWhite
            },
            modifier = Modifier.size(size * 0.48f)
        )
    }
}

/**
 * Tapered real-time cyan equalizer matching Reference Image 1's iconic silhouette,
 * driven strictly by actual AudioRecord RMS amplitude.
 */
@Composable
fun RealtimeAudioVisualizer(
    amplitude: Float,
    active: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 18
) {
    val smoothAmp by animateFloatAsState(
        targetValue = if (active) amplitude.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 80),
        label = "mic_amp"
    )

    Canvas(modifier = modifier) {
        val spacing = size.width / barCount.toFloat()
        val barWidth = (spacing * 0.50f).coerceAtLeast(3.5f)
        val peakIdx = barCount * 0.34f // Matches Reference 1 peak toward left-center
        val maxHeight = size.height

        for (i in 0 until barCount) {
            val normalizedPos = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val distFromPeak = kotlin.math.abs(i - peakIdx) / (barCount * 0.55f)
            val shapeEnvelope = (1f - distFromPeak * distFromPeak * 0.72f).coerceIn(0.24f, 1f)
            val dynamicMod = 0.68f + 0.32f * kotlin.math.abs(kotlin.math.sin(i * 0.95f + smoothAmp * 7f))

            val heightRatio = if (active) {
                // Keeps graceful idle contour while pulsing strongly with real microphone audio
                val baseContour = 0.20f + 0.42f * shapeEnvelope
                (baseContour * 0.55f + smoothAmp * 0.90f * shapeEnvelope * dynamicMod).coerceIn(0.18f, 1f)
            } else {
                0.14f
            }

            val barH = maxHeight * heightRatio
            val left = i * spacing + (spacing - barWidth) / 2f
            val top = (maxHeight - barH) / 2f

            // Reference 1: bright glowing cyan on left/center tapering to deep muted teal on right
            val fadeRight = (1f - normalizedPos * 0.72f).coerceIn(0.22f, 1f)
            val barAlpha = if (active) (fadeRight * (0.65f + 0.35f * smoothAmp)).coerceIn(0.22f, 1f) else 0.22f

            drawRoundRect(
                color = if (normalizedPos < 0.65f) {
                    Color(0xFF1CF0FF).copy(alpha = barAlpha)
                } else {
                    Color(0xFF0E7D8C).copy(alpha = barAlpha)
                },
                topLeft = Offset(left, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
