package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.RecordingEntity
import com.example.data.local.StorageInfo
import com.example.data.model.AudioSourceOption
import com.example.data.model.RecorderSettings
import com.example.data.model.VideoFps
import com.example.data.model.VideoResolution
import com.example.recorder.RecordingPhase
import com.example.recorder.RecordingSessionState
import com.example.ui.components.LiveSignalBars
import com.example.ui.components.LocalThumbnailImage
import com.example.ui.components.QuickConfigTile
import com.example.ui.components.SecondaryTransportButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StudioRecordButton
import com.example.ui.theme.AmberPause
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.SignalCrimson
import com.example.util.Formatters
import java.io.File

private enum class QuickPicker { NONE, AUDIO, RESOLUTION, FPS, COUNTDOWN }

@Composable
fun StudioScreen(
    settings: RecorderSettings,
    sessionState: RecordingSessionState,
    latestRecording: RecordingEntity?,
    totalRecordingsCount: Int,
    storageInfo: StorageInfo,
    onStartRecord: () -> Unit,
    onPauseResume: () -> Unit,
    onStopRecord: () -> Unit,
    onCancelCountdown: () -> Unit,
    onSelectAudio: (AudioSourceOption) -> Unit,
    onSelectResolution: (VideoResolution) -> Unit,
    onSelectFps: (VideoFps) -> Unit,
    onSelectCountdown: (Int) -> Unit,
    onToggleEditBeforeSave: (Boolean) -> Unit,
    onRequestAddQsTile: () -> Unit,
    onOpenRecording: (RecordingEntity) -> Unit,
    onNavigateToRecordings: () -> Unit,
    contentPadding: PaddingValues
) {
    var activePicker by remember { mutableStateOf(QuickPicker.NONE) }
    val isIdle = sessionState.phase == RecordingPhase.IDLE
    val isRecordingOrPaused = sessionState.phase == RecordingPhase.RECORDING ||
        sessionState.phase == RecordingPhase.PAUSED

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .padding(contentPadding),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Top Studio Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_kenzo_logo),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${settings.resolution.shortLabel} • ${settings.fps.label} • ${settings.audioSource.shortLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

            // Main Broadcast Control Cockpit Card
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = when (sessionState.phase) {
                            RecordingPhase.RECORDING -> SignalCrimson.copy(alpha = 0.45f)
                            RecordingPhase.PAUSED -> AmberPause.copy(alpha = 0.45f)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = MaterialTheme.shapes.extraLarge
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    when (sessionState.phase) {
                                        RecordingPhase.RECORDING -> SignalCrimson.copy(alpha = 0.14f)
                                        RecordingPhase.PAUSED -> AmberPause.copy(alpha = 0.11f)
                                        else -> ElectricCyan.copy(alpha = 0.08f)
                                    },
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatusPillBadge(phase = sessionState.phase)

                    Text(
                        text = Formatters.formatTimecodeFull(sessionState.elapsedMs),
                        style = MaterialTheme.typography.displayLarge,
                        color = when (sessionState.phase) {
                            RecordingPhase.RECORDING -> MaterialTheme.colorScheme.onBackground
                            RecordingPhase.PAUSED -> AmberPause
                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                        },
                        modifier = Modifier.testTag("studio_timecode_text")
                    )

                    StudioRecordButton(
                        phase = sessionState.phase,
                        countdownRemaining = sessionState.countdownRemaining,
                        onStartClick = onStartRecord,
                        onStopClick = onStopRecord,
                        onCancelCountdown = onCancelCountdown
                    )

                    AnimatedVisibility(
                        visible = isRecordingOrPaused,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        SecondaryTransportButton(
                            isPaused = sessionState.phase == RecordingPhase.PAUSED,
                            onPauseResume = onPauseResume,
                            onStop = onStopRecord
                        )
                    }

                    AnimatedVisibility(
                        visible = isIdle,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Text(
                            text = stringResource(R.string.action_start_record),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(
                        visible = sessionState.phase == RecordingPhase.COUNTDOWN,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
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

                    if (isRecordingOrPaused && sessionState.activeWidth > 0) {
                        Text(
                            text = "${sessionState.activeWidth}×${sessionState.activeHeight} • ${sessionState.activeFps} FPS • ${sessionState.activeAudioSource.shortLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan
                        )
                    }
                }
            }

            // Quick Configuration Grid
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.label_quick_config),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )

                val audioIcon = when (settings.audioSource) {
                    AudioSourceOption.NONE -> Icons.Filled.MicOff
                    AudioSourceOption.MIC -> Icons.Filled.Mic
                    AudioSourceOption.INTERNAL -> Icons.Filled.VolumeUp
                    AudioSourceOption.BOTH -> Icons.Filled.GraphicEq
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickConfigTile(
                        icon = audioIcon,
                        label = stringResource(R.string.label_audio),
                        value = settings.audioSource.shortLabel,
                        accent = ElectricCyan,
                        enabled = isIdle,
                        testTag = "quick_audio_tile",
                        onClick = { activePicker = QuickPicker.AUDIO },
                        modifier = Modifier.weight(1f)
                    )
                    QuickConfigTile(
                        icon = Icons.Filled.AspectRatio,
                        label = stringResource(R.string.label_resolution),
                        value = settings.resolution.shortLabel,
                        accent = SignalCrimson,
                        enabled = isIdle,
                        testTag = "quick_resolution_tile",
                        onClick = { activePicker = QuickPicker.RESOLUTION },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickConfigTile(
                        icon = Icons.Filled.Speed,
                        label = stringResource(R.string.label_fps),
                        value = settings.fps.label,
                        accent = ElectricCyan,
                        enabled = isIdle,
                        testTag = "quick_fps_tile",
                        onClick = { activePicker = QuickPicker.FPS },
                        modifier = Modifier.weight(1f)
                    )
                    QuickConfigTile(
                        icon = Icons.Filled.Timer,
                        label = stringResource(R.string.label_countdown),
                        value = if (settings.countdownSeconds == 0) "Mati" else "${settings.countdownSeconds} dtk",
                        accent = AmberPause,
                        enabled = isIdle,
                        testTag = "quick_countdown_tile",
                        onClick = { activePicker = QuickPicker.COUNTDOWN },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Edit Before Save quick toggle + Quick Settings Tile shortcut
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                        .clickable { onToggleEditBeforeSave(!settings.editBeforeSave) }
                        .testTag("studio_edit_before_save_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SignalCrimson.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCut,
                                contentDescription = null,
                                tint = SignalCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_edit_before_save),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (settings.editBeforeSave) "Aktif • Potong & bisukan sebelum simpan" else "Mati • Langsung simpan ke Pustaka",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.editBeforeSave,
                            onCheckedChange = onToggleEditBeforeSave,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.background,
                                checkedTrackColor = ElectricCyan
                            )
                        )
                    }
                }

                Surface(
                    onClick = onRequestAddQsTile,
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ElectricCyan.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
                        .testTag("studio_add_qs_tile_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElectricCyan.copy(alpha = 0.2f)),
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
                                color = MaterialTheme.colorScheme.onSurface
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
            }

            // Storage & Library Summary Row
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${stringResource(R.string.label_free_storage)}: ${Formatters.formatFileSize(storageInfo.freeBytes)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.label_total_recordings),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$totalRecordingsCount video",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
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
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                    )
                }
            }

            // Latest Recording Preview Card
            if (latestRecording != null) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.label_latest_recording),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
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
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                            .testTag("studio_latest_recording_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(100.dp)
                                    .aspectRatio(16f / 10f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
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
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.VideoLibrary,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.6f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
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
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${Formatters.formatDuration(latestRecording.durationMs)} • ${Formatters.formatFileSize(latestRecording.fileSizeBytes)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricCyan
                                )
                                Text(
                                    text = Formatters.formatDateTime(latestRecording.createdAtMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                // Subtle decorative studio card before the first recording is captured
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 7.5f)
                        .clip(MaterialTheme.shapes.large)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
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
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.25f)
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
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.settings_show_touches_tip),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    when (activePicker) {
        QuickPicker.AUDIO -> {
            SingleChoiceDialog(
                title = stringResource(R.string.label_audio),
                options = AudioSourceOption.entries,
                selected = settings.audioSource,
                labelProvider = { it.label },
                subtitle = stringResource(R.string.audio_internal_note),
                onSelect = {
                    onSelectAudio(it)
                    activePicker = QuickPicker.NONE
                },
                onDismiss = { activePicker = QuickPicker.NONE }
            )
        }
        QuickPicker.RESOLUTION -> {
            SingleChoiceDialog(
                title = stringResource(R.string.label_resolution),
                options = VideoResolution.entries,
                selected = settings.resolution,
                labelProvider = { it.label },
                onSelect = {
                    onSelectResolution(it)
                    activePicker = QuickPicker.NONE
                },
                onDismiss = { activePicker = QuickPicker.NONE }
            )
        }
        QuickPicker.FPS -> {
            SingleChoiceDialog(
                title = stringResource(R.string.label_fps),
                options = VideoFps.entries,
                selected = settings.fps,
                labelProvider = { it.label },
                onSelect = {
                    onSelectFps(it)
                    activePicker = QuickPicker.NONE
                },
                onDismiss = { activePicker = QuickPicker.NONE }
            )
        }
        QuickPicker.COUNTDOWN -> {
            SingleChoiceDialog(
                title = stringResource(R.string.label_countdown),
                options = listOf(0, 3, 5, 10),
                selected = settings.countdownSeconds,
                labelProvider = { if (it == 0) "Tanpa hitung mundur" else "$it detik" },
                onSelect = {
                    onSelectCountdown(it)
                    activePicker = QuickPicker.NONE
                },
                onDismiss = { activePicker = QuickPicker.NONE }
            )
        }
        QuickPicker.NONE -> Unit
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
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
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
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
