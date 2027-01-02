package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.RecordingEntity
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanGlow
import com.example.ui.theme.TungstenWhite
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Glassmorphism Popup 2 (Post-recording Completion Popup).
 * Faithfully matches Reference Image 2:
 * - NO app logo, NO "Screen Recorder" text, NO unnecessary header.
 * - Glowing cyan perimeter brightest at top-left & bottom-right corners + diagonal flare streak.
 * - Close X at top-right, animated glowing cyan checkmark circle at center.
 * - Title "Rekaman Selesai!", subtitle "Video tersimpan di galeri".
 * - Horizontal video card with real thumbnail + Play icon, real name, duration, and file size.
 * - 3 equal glass buttons: Edit, Bagikan, Buka Galeri (brightest glowing electric cyan pill).
 */
@Composable
fun PostRecordGlassPopup(
    recording: RecordingEntity,
    visible: Boolean,
    useTranslucentGlass: Boolean = true,
    osBlurActive: Boolean = false,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onOpenGallery: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var thumbnail by remember(recording.id, recording.thumbnailPath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(recording.id, recording.thumbnailPath) {
        val loaded = withContext(Dispatchers.IO) {
            val thumbFile = recording.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
            if (thumbFile != null) {
                try {
                    BitmapFactory.decodeFile(thumbFile.absolutePath)
                } catch (_: Exception) {
                    null
                }
            } else {
                val uri = recording.resolveMediaUri() ?: return@withContext null
                val retriever = MediaMetadataRetriever()
                try {
                    if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                        retriever.setDataSource(uri.path)
                    } else {
                        retriever.setDataSource(context, uri)
                    }
                    retriever.getFrameAtTime(300_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(0L)
                } catch (_: Exception) {
                    null
                } finally {
                    try {
                        retriever.release()
                    } catch (_: Exception) {
                    }
                }
            }
        }
        thumbnail = loaded
    }

    DisposableEffect(Unit) {
        onDispose {
            val bmp = thumbnail
            if (bmp != null && !bmp.isRecycled) bmp.recycle()
        }
    }

    val checkProgress = remember { Animatable(0f) }
    val ringScale = remember { Animatable(0.6f) }
    LaunchedEffect(visible, recording.id) {
        if (visible) {
            checkProgress.snapTo(0f)
            ringScale.snapTo(0.6f)
            ringScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)
            )
            checkProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 380)
            )
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + scaleIn(
            initialScale = 0.88f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
        ),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.9f, animationSpec = tween(180)),
        modifier = modifier
    ) {
        FrostedGlassCard(
            cornerRadius = 24.dp,
            osBlurActive = osBlurActive,
            useTranslucentGlass = useTranslucentGlass,
            isPopup2Style = true,
            accentGlowCenter = Offset(0.50f, 0.22f),
            accentGlowAlpha = 0.26f,
            modifier = Modifier
                .widthIn(min = 252.dp, max = 326.dp)
                .fillMaxWidth()
                .testTag("glass_popup_post_record")
        ) {
            // Top-right close X button (no header/logo/title!)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(41.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                        }
                    )
                    .testTag("popup2_close_button"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(29.dp)
                        .clip(CircleShape)
                        .background(Color(0x4D344C60))
                        .border(1.dp, Color(0x52FFFFFF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_popup_close),
                        tint = TungstenWhite,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 15.dp, end = 15.dp, top = 24.dp, bottom = 15.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Animated glowing cyan checkmark circle with halo bloom (Reference 2)
                Box(
                    modifier = Modifier.size((71f * ringScale.value).dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val radius = size.minDimension / 2f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x5900E5FF), Color.Transparent)
                            ),
                            radius = radius * 1.45f
                        )
                        drawCircle(
                            color = Color(0x660E2E3C),
                            radius = radius - 3.dp.toPx()
                        )
                        drawCircle(
                            color = Color(0xFF28F5FF),
                            radius = radius - 3.dp.toPx(),
                            style = Stroke(width = 3.6.dp.toPx())
                        )

                        val path = Path().apply {
                            moveTo(size.width * 0.30f, size.height * 0.52f)
                            lineTo(size.width * 0.44f, size.height * 0.66f)
                            lineTo(size.width * 0.72f, size.height * 0.36f)
                        }
                        val measure = PathMeasure()
                        measure.setPath(path, false)
                        val animatedPath = Path()
                        measure.getSegment(0f, measure.length * checkProgress.value, animatedPath, true)
                        drawPath(
                            path = animatedPath,
                            color = TungstenWhite,
                            style = Stroke(
                                width = 5.2.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }

                // Title & subtitle
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.popup2_title),
                        color = TungstenWhite,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val subtitle = if (recording.exportedToGallery || recording.storageLabel.contains("Internal", ignoreCase = true)) {
                        stringResource(R.string.popup2_subtitle_gallery)
                    } else {
                        stringResource(R.string.popup2_subtitle_custom, recording.storageLabel)
                    }
                    Text(
                        text = subtitle,
                        color = Color(0xFFB4C6D6),
                        fontSize = 12.5.sp
                    )
                }

                // Real video horizontal info card matching Reference 2
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(15.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0x474B6174),
                                    Color(0x3D2E4253)
                                )
                            )
                        )
                        .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(15.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPlay()
                        }
                        .padding(8.dp)
                        .testTag("popup2_video_card"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(92.dp)
                            .aspectRatio(16f / 10f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0A0D12)),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = thumbnail
                        if (bmp != null && !bmp.isRecycled) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = recording.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Videocam,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(29.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.62f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = stringResource(R.string.action_play),
                                tint = TungstenWhite,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = if (recording.displayName.endsWith(".mp4", true)) {
                                recording.displayName
                            } else {
                                "${recording.displayName}.mp4"
                            },
                            color = TungstenWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = Color(0xFFC2D2E2),
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = Formatters.formatTimecodeFull(recording.durationMs),
                                color = Color(0xFFC2D2E2),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp
                            )
                            Text(
                                text = "|",
                                color = Color(0x80C2D2E2),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp
                            )
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = null,
                                tint = Color(0xFFC2D2E2),
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = Formatters.formatFileSize(recording.fileSizeBytes),
                                color = Color(0xFFC2D2E2),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    }
                }

                // 3 Bottom Action Buttons: Edit, Bagikan, Buka Galeri (brightest glowing electric cyan)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassPopupActionButton(
                        icon = Icons.Filled.Edit,
                        label = stringResource(R.string.popup_action_edit),
                        highlighted = false,
                        testTag = "popup2_edit_button",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEdit()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    GlassPopupActionButton(
                        icon = Icons.Filled.Share,
                        label = stringResource(R.string.popup_action_share),
                        highlighted = false,
                        testTag = "popup2_share_button",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onShare()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    GlassPopupActionButton(
                        icon = Icons.Filled.FolderOpen,
                        label = stringResource(R.string.popup2_action_open_gallery),
                        highlighted = true,
                        testTag = "popup2_gallery_button",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenGallery()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassPopupActionButton(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(19.dp)
    val bgBrush = if (highlighted) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xD900CBE6),
                Color(0xC2008FA8),
                Color(0xCC00718A)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0x663B5266),
                Color(0x521F2F3F)
            )
        )
    }

    Box(
        modifier = modifier
            .height(58.dp)
            .then(
                if (highlighted) {
                    Modifier.drawBehind {
                        drawRoundRect(
                            color = ElectricCyanGlow.copy(alpha = 0.42f),
                            topLeft = Offset(-2.dp.toPx(), -2.dp.toPx()),
                            size = Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()),
                            cornerRadius = CornerRadius(21.dp.toPx()),
                            style = Stroke(width = 6.dp.toPx())
                        )
                    }
                } else Modifier
            )
            .clip(shape)
            .background(bgBrush)
            .border(
                width = if (highlighted) 1.7.dp else 0.9.dp,
                color = if (highlighted) Color(0xFFB5FDFF) else Color(0x4DFFFFFF),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 6.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = TungstenWhite,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = label,
                color = TungstenWhite,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
