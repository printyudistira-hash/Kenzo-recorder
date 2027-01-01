package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.recorder.RecordingPhase
import com.example.ui.theme.AmberPause
import com.example.ui.theme.AmberPauseSoft
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.EmeraldReadySoft
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SignalCrimsonSoft

@Composable
fun StatusPillBadge(
    phase: RecordingPhase,
    modifier: Modifier = Modifier
) {
    val (bgColor, dotColor, labelRes) = when (phase) {
        RecordingPhase.IDLE -> Triple(EmeraldReadySoft, EmeraldReady, R.string.status_ready)
        RecordingPhase.COUNTDOWN -> Triple(AmberPauseSoft, AmberPause, R.string.status_countdown)
        RecordingPhase.RECORDING -> Triple(SignalCrimsonSoft, SignalCrimson, R.string.status_recording)
        RecordingPhase.PAUSED -> Triple(AmberPauseSoft, AmberPause, R.string.status_paused)
        RecordingPhase.SAVING -> Triple(MaterialTheme.colorScheme.secondaryContainer, ElectricCyan, R.string.status_saving)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "status_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = if (phase == RecordingPhase.RECORDING) 1f else 0.9f,
        targetValue = if (phase == RecordingPhase.RECORDING) 0.25f else 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, dotColor.copy(alpha = 0.35f), CircleShape)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor.copy(alpha = if (phase == RecordingPhase.RECORDING) pulseAlpha else 1f))
        )
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = dotColor,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp
        )
    }
}

@Composable
fun StudioRecordButton(
    phase: RecordingPhase,
    countdownRemaining: Int,
    onStartClick: () -> Unit,
    onStopClick: () -> Unit,
    onCancelCountdown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRecording = phase == RecordingPhase.RECORDING
    val isPaused = phase == RecordingPhase.PAUSED
    val isCountdown = phase == RecordingPhase.COUNTDOWN
    val isSaving = phase == RecordingPhase.SAVING

    val infiniteTransition = rememberInfiniteTransition(label = "record_ring")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRecording) 1.14f else 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isRecording) 950 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring_scale"
    )
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = if (isRecording) 0.45f else 0.16f,
        targetValue = if (isRecording) 0.12f else 0.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isRecording) 950 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_alpha"
    )

    val coreColor by animateColorAsState(
        targetValue = when (phase) {
            RecordingPhase.IDLE -> SignalCrimson
            RecordingPhase.COUNTDOWN -> AmberPause
            RecordingPhase.RECORDING -> SignalCrimson
            RecordingPhase.PAUSED -> AmberPause
            RecordingPhase.SAVING -> ElectricCyan
        },
        animationSpec = tween(260),
        label = "core_color"
    )

    val innerCorner by animateDpAsState(
        targetValue = if (isRecording || isPaused) 14.dp else 44.dp,
        animationSpec = spring(dampingRatio = 0.7f),
        label = "inner_corner"
    )

    val cdText = when (phase) {
        RecordingPhase.IDLE -> stringResource(R.string.cd_record_button)
        RecordingPhase.COUNTDOWN -> stringResource(R.string.action_cancel_countdown)
        RecordingPhase.RECORDING, RecordingPhase.PAUSED -> stringResource(R.string.cd_stop_button)
        RecordingPhase.SAVING -> stringResource(R.string.status_saving)
    }

    Box(
        modifier = modifier.size(196.dp),
        contentAlignment = Alignment.Center
    ) {
        // Outer ambient studio glow
        Canvas(
            modifier = Modifier
                .size(196.dp)
                .scale(pulseScale)
        ) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreColor.copy(alpha = glowAlpha),
                        Color.Transparent
                    ),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = size.minDimension / 2f
                )
            )
        }

        // Precision outer bezel ring
        Box(
            modifier = Modifier
                .size(144.dp)
                .clip(CircleShape)
                .border(
                    width = 2.dp,
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            coreColor.copy(alpha = 0.75f),
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            if (isRecording) ElectricCyan.copy(alpha = 0.65f) else coreColor.copy(alpha = 0.25f),
                            coreColor.copy(alpha = 0.75f)
                        )
                    ),
                    shape = CircleShape
                )
                .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f))
        )

        // Tactile core shutter button
        Box(
            modifier = Modifier
                .size(116.dp)
                .clip(CircleShape)
                .background(coreColor.copy(alpha = 0.16f))
                .border(1.5.dp, coreColor.copy(alpha = 0.55f), CircleShape)
                .testTag("studio_primary_record_button")
                .semantics { contentDescription = cdText }
                .clickable(enabled = !isSaving) {
                    when (phase) {
                        RecordingPhase.IDLE -> onStartClick()
                        RecordingPhase.COUNTDOWN -> onCancelCountdown()
                        RecordingPhase.RECORDING, RecordingPhase.PAUSED -> onStopClick()
                        RecordingPhase.SAVING -> Unit
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            when {
                isSaving -> {
                    CircularProgressIndicator(
                        color = ElectricCyan,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(44.dp)
                    )
                }
                isCountdown -> {
                    Text(
                        text = countdownRemaining.toString(),
                        style = MaterialTheme.typography.displayLarge,
                        color = AmberPause,
                        fontWeight = FontWeight.Bold
                    )
                }
                isRecording || isPaused -> {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(innerCorner))
                            .background(SignalCrimson),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        SignalCrimson,
                                        SignalCrimson.copy(alpha = 0.85f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FiberManualRecord,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SecondaryTransportButton(
    isPaused: Boolean,
    onPauseResume: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onPauseResume,
            shape = CircleShape,
            color = if (isPaused) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
            tonalElevation = 2.dp,
            modifier = Modifier
                .height(48.dp)
                .testTag("studio_pause_resume_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = if (isPaused) {
                        stringResource(R.string.cd_resume_button)
                    } else {
                        stringResource(R.string.cd_pause_button)
                    },
                    tint = if (isPaused) ElectricCyan else AmberPause,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(if (isPaused) R.string.action_resume_record else R.string.action_pause_record),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isPaused) ElectricCyan else AmberPause
                )
            }
        }

        Surface(
            onClick = onStop,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            tonalElevation = 2.dp,
            modifier = Modifier
                .height(48.dp)
                .testTag("studio_stop_pill_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Stop,
                    contentDescription = stringResource(R.string.cd_stop_button),
                    tint = SignalCrimson,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.action_stop_record),
                    style = MaterialTheme.typography.labelLarge,
                    color = SignalCrimson
                )
            }
        }
    }
}

@Composable
fun LiveSignalBars(
    active: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "signal_bars")
    val barFactors = listOf(
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = if (active) 0.95f else 0.25f,
            animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
            label = "b1"
        ),
        transition.animateFloat(
            initialValue = 0.55f,
            targetValue = if (active) 0.30f else 0.25f,
            animationSpec = infiniteRepeatable(tween(580), RepeatMode.Reverse),
            label = "b2"
        ),
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = if (active) 1.0f else 0.25f,
            animationSpec = infiniteRepeatable(tween(360), RepeatMode.Reverse),
            label = "b3"
        ),
        transition.animateFloat(
            initialValue = 0.65f,
            targetValue = if (active) 0.28f else 0.25f,
            animationSpec = infiniteRepeatable(tween(510), RepeatMode.Reverse),
            label = "b4"
        ),
        transition.animateFloat(
            initialValue = 0.30f,
            targetValue = if (active) 0.85f else 0.25f,
            animationSpec = infiniteRepeatable(tween(460), RepeatMode.Reverse),
            label = "b5"
        )
    )

    Row(
        modifier = modifier.height(20.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        barFactors.forEach { anim ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((4 + (16 * anim.value)).dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = if (active) 0.9f else 0.35f))
            )
        }
    }
}

@Composable
fun QuickConfigTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = MaterialTheme.shapes.medium
            )
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = accent,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
