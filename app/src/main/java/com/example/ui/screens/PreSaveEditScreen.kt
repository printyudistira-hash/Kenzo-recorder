package com.example.ui.screens

import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.recorder.PendingRecordingDraft
import com.example.recorder.VideoTrimmer
import com.example.ui.theme.AmberPause
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.SignalCrimson
import com.example.util.Formatters
import kotlinx.coroutines.delay

@Composable
fun PreSaveEditScreen(
    draft: PendingRecordingDraft,
    initialCopyToGallery: Boolean,
    isSaving: Boolean,
    onSave: (
        desiredName: String,
        trimStartMs: Long,
        trimEndMs: Long,
        removeAudio: Boolean,
        copyToGallery: Boolean
    ) -> Unit,
    onDiscard: () -> Unit
) {
    val isExisting = draft.existingRecordingId != null
    var showDiscardConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = !isSaving) {
        if (isExisting) onDiscard() else showDiscardConfirm = true
    }

    val context = LocalContext.current
    val sourceUriKey = draft.sourceUri.toString()

    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var totalDurationMs by remember(sourceUriKey) {
        mutableIntStateOf(draft.durationMs.toInt().coerceAtLeast(1000))
    }
    var currentPosMs by remember { mutableIntStateOf(0) }

    var fileName by remember(draft.suggestedName) {
        mutableStateOf(draft.suggestedName)
    }
    var trimStartFraction by remember(sourceUriKey) { mutableFloatStateOf(0f) }
    var trimEndFraction by remember(sourceUriKey) { mutableFloatStateOf(1f) }
    var removeAudio by remember(sourceUriKey) { mutableStateOf(false) }
    var copyToGallery by remember(initialCopyToGallery) { mutableStateOf(true) }

    var thumbnails by remember(sourceUriKey) { mutableStateOf<List<Bitmap>>(emptyList()) }

    val trimStartMs = (trimStartFraction * totalDurationMs).toLong()
    val trimEndMs = (trimEndFraction * totalDurationMs).toLong().coerceAtLeast(trimStartMs + 500L)
    val resultDurationMs = (trimEndMs - trimStartMs).coerceAtLeast(0L)

    LaunchedEffect(sourceUriKey) {
        thumbnails = VideoTrimmer.extractThumbnailStrip(context, draft.sourceUri, frameCount = 8)
    }

    // Apply live mute preview whenever toggle changes
    LaunchedEffect(removeAudio, mediaPlayerRef) {
        val vol = if (removeAudio) 0f else 1f
        try {
            mediaPlayerRef?.setVolume(vol, vol)
        } catch (_: Exception) {
        }
    }

    // Loop preview inside selected trim range
    LaunchedEffect(isPlaying, trimStartMs, trimEndMs) {
        while (isPlaying) {
            val vv = videoViewRef
            if (vv != null && vv.isPlaying) {
                val pos = vv.currentPosition
                currentPosMs = pos
                if (pos >= trimEndMs) {
                    vv.seekTo(trimStartMs.toInt())
                }
            }
            delay(120L)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                videoViewRef?.pause()
                isPlaying = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            try {
                videoViewRef?.stopPlayback()
            } catch (_: Exception) {
            }
            thumbnails.forEach {
                if (!it.isRecycled) it.recycle()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (isExisting) onDiscard() else showDiscardConfirm = true
                        },
                        enabled = !isSaving,
                        modifier = Modifier.testTag("editor_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.editor_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${draft.width}×${draft.height} • ${draft.fps} FPS",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = Formatters.formatDuration(resultDurationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Scrollable Editor Content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Live Video Preview Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(MaterialTheme.shapes.large)
                        .background(Color.Black)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                        .clickable {
                            val vv = videoViewRef ?: return@clickable
                            if (vv.isPlaying) {
                                vv.pause()
                                isPlaying = false
                            } else {
                                if (vv.currentPosition < trimStartMs || vv.currentPosition >= trimEndMs) {
                                    vv.seekTo(trimStartMs.toInt())
                                }
                                vv.start()
                                isPlaying = true
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoURI(draft.sourceUri)
                                setOnPreparedListener { mp ->
                                    mediaPlayerRef = mp
                                    mp.isLooping = false
                                    val vol = if (removeAudio) 0f else 1f
                                    mp.setVolume(vol, vol)
                                    totalDurationMs = mp.duration.coerceAtLeast(1000)
                                    start()
                                    isPlaying = true
                                }
                                setOnCompletionListener {
                                    seekTo(trimStartMs.toInt())
                                    start()
                                }
                                videoViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (!isPlaying) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(SignalCrimson.copy(alpha = 0.9f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play_pause),
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    // Live position pill
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${Formatters.formatDuration(currentPosMs.toLong())} / ${Formatters.formatDuration(totalDurationMs.toLong())}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }

                    if (removeAudio) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(SignalCrimson.copy(alpha = 0.85f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeOff,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Bisukan",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // Trim Timeline Filmstrip Card
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCut,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.editor_trim_label),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "${Formatters.formatDuration(trimStartMs)} → ${Formatters.formatDuration(trimEndMs)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan
                            )
                        }

                        // Thumbnail filmstrip behind range slider
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            if (thumbnails.isNotEmpty()) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    thumbnails.forEach { bmp ->
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    }
                                }
                            }

                            // Dimmed left & right trimmed regions
                            Row(modifier = Modifier.fillMaxSize()) {
                                if (trimStartFraction > 0.001f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .weight(trimStartFraction)
                                            .background(Color.Black.copy(alpha = 0.68f))
                                    )
                                }
                                val activeWeight = (trimEndFraction - trimStartFraction).coerceAtLeast(0.01f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .weight(activeWeight)
                                        .border(2.dp, ElectricCyan, RoundedCornerShape(4.dp))
                                )
                                val rightWeight = (1f - trimEndFraction)
                                if (rightWeight > 0.001f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .weight(rightWeight)
                                            .background(Color.Black.copy(alpha = 0.68f))
                                    )
                                }
                            }
                        }

                        RangeSlider(
                            value = trimStartFraction..trimEndFraction,
                            onValueChange = { range ->
                                val minSpan = (500f / totalDurationMs.toFloat()).coerceIn(0.05f, 0.5f)
                                val start = range.start.coerceIn(0f, (1f - minSpan).coerceAtLeast(0f))
                                val end = range.endInclusive.coerceIn(start + minSpan, 1f)
                                val movedStart = kotlin.math.abs(start - trimStartFraction) > 0.002f
                                trimStartFraction = start
                                trimEndFraction = end
                                val seekTarget = if (movedStart) {
                                    (start * totalDurationMs).toInt()
                                } else {
                                    ((end * totalDurationMs).toInt() - 400).coerceAtLeast(0)
                                }
                                videoViewRef?.seekTo(seekTarget)
                                currentPosMs = seekTarget
                            },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = ElectricCyan,
                                activeTrackColor = ElectricCyan,
                                inactiveTrackColor = MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_trim_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Mulai: ${Formatters.formatDuration(trimStartMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Selesai: ${Formatters.formatDuration(trimEndMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // File Name Input
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text(stringResource(R.string.dialog_rename_label)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = null,
                            tint = ElectricCyan
                        )
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_filename_input")
                )

                // Audio & Gallery Options Card
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = draft.hasAudioTrack) { removeAudio = !removeAudio }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("editor_mute_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (removeAudio || !draft.hasAudioTrack) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = null,
                                tint = if (removeAudio) SignalCrimson else AmberPause
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.editor_mute_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (draft.hasAudioTrack) {
                                        stringResource(R.string.editor_mute_desc)
                                    } else {
                                        stringResource(R.string.editor_no_audio_notice)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = removeAudio,
                                enabled = draft.hasAudioTrack,
                                onCheckedChange = { removeAudio = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = SignalCrimson
                                )
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 52.dp)
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { copyToGallery = !copyToGallery }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("editor_gallery_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SaveAlt,
                                contentDescription = null,
                                tint = ElectricCyan
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.editor_copy_gallery),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.editor_replace_notice),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = copyToGallery,
                                onCheckedChange = { copyToGallery = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.background,
                                    checkedTrackColor = ElectricCyan
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // Fixed Bottom Action Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            if (isExisting) onDiscard() else showDiscardConfirm = true
                        },
                        enabled = !isSaving,
                        shape = CircleShape,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("editor_discard_button")
                    ) {
                        Icon(
                            imageVector = if (isExisting) Icons.Filled.Close else Icons.Filled.Delete,
                            contentDescription = null,
                            tint = SignalCrimson,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(if (isExisting) R.string.action_cancel else R.string.editor_discard),
                            color = SignalCrimson
                        )
                    }

                    Button(
                        onClick = {
                            videoViewRef?.pause()
                            isPlaying = false
                            onSave(
                                fileName,
                                trimStartMs,
                                trimEndMs,
                                removeAudio && draft.hasAudioTrack,
                                copyToGallery
                            )
                        },
                        enabled = !isSaving && fileName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = SignalCrimson),
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("editor_save_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.editor_saving))
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Save,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(if (isExisting) R.string.editor_save_copy else R.string.editor_save),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text(stringResource(R.string.editor_discard_title)) },
            text = { Text(stringResource(R.string.editor_discard_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardConfirm = false
                        onDiscard()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalCrimson),
                    modifier = Modifier.testTag("editor_confirm_discard_button")
                ) {
                    Text(stringResource(R.string.editor_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
