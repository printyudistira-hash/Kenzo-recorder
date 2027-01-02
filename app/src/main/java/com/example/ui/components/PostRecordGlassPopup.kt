package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.os.Build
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
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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
            accentGlowAlpha = 0.28f,
            modifier = Modifier
                .widthIn(min = 268.dp, max = 354.dp)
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
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xA631475B), Color(0xA61D2E3E))
                            )
                        )
                        .border(
                            width = 0.55.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0x66FFFFFF), Color(0x20FFFFFF))
                            ),
                            shape = CircleShape
                        ),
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
                    .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                // Animated glowing cyan checkmark circle with Gaussian BlurMaskFilter halo + inner bloom (Reference 2)
                Box(
                    modifier = Modifier
                        .size((72f * ringScale.value).dp)
                        .drawWithCache {
                            val ringRadius = (size.minDimension / 2f) - 3.dp.toPx()
                            val wideBloomPaint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    style = Paint.Style.STROKE
                                    strokeWidth = 9.dp.toPx()
                                    color = Color(0xFF00EEFF).copy(alpha = 0.56f).toArgb()
                                    maskFilter = BlurMaskFilter(11.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                                }
                            } else null
                            val innerRimPaint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    style = Paint.Style.STROKE
                                    strokeWidth = 4.5.dp.toPx()
                                    color = Color(0xFF6EFBFF).copy(alpha = 0.72f).toArgb()
                                    maskFilter = BlurMaskFilter(3.5.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                                }
                            } else null
                            onDrawBehind {
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                if (wideBloomPaint != null && innerRimPaint != null) {
                                    drawIntoCanvas { canvas ->
                                        canvas.nativeCanvas.drawCircle(cx, cy, ringRadius, wideBloomPaint)
                                        canvas.nativeCanvas.drawCircle(cx, cy, ringRadius, innerRimPaint)
                                    }
                                } else {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(Color(0x6600E5FF), Color.Transparent)
                                        ),
                                        radius = (size.minDimension / 2f) * 1.45f
                                    )
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val radius = size.minDimension / 2f
                        drawCircle(
                            color = Color(0x700B2A38),
                            radius = radius - 3.dp.toPx()
                        )
                        drawCircle(
                            color = Color(0xFF3BF7FF),
                            radius = radius - 3.dp.toPx(),
                            style = Stroke(width = 2.2.dp.toPx())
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
                                    Color(0xA6293D50),
                                    Color(0xAD182938)
                                )
                            )
                        )
                        .softInnerGlow(
                            color = Color(0xFFB8ECFF),
                            cornerRadius = 15.dp,
                            blurRadius = 6.dp,
                            spread = 2.5.dp,
                            alpha = 0.16f
                        )
                        .border(
                            width = 0.6.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0x4DFFFFFF), Color(0x18FFFFFF))
                            ),
                            shape = RoundedCornerShape(15.dp)
                        )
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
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
                Color(0xEB00D0EB),
                Color(0xDE008FA8),
                Color(0xE6006B82)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xB3283D50),
                Color(0xBD172636)
            )
        )
    }

    Box(
        modifier = modifier
            .height(58.dp)
            .then(
                if (highlighted) {
                    Modifier.softNeonGlow(
                        color = ElectricCyanGlow,
                        cornerRadius = 19.dp,
                        blurRadius = 3.dp,
                        strokeWidth = 1.dp,
                        alpha = 0.22f
                    )
                } else Modifier
            )
            .clip(shape)
            .background(bgBrush)
            .softInnerGlow(
                color = if (highlighted) Color(0xFF75FDFF) else Color(0xFFB8ECFF),
                cornerRadius = 19.dp,
                blurRadius = if (highlighted) 10.dp else 6.dp,
                spread = if (highlighted) 6.dp else 2.8.dp,
                alpha = if (highlighted) 0.74f else 0.20f
            )
            .border(
                width = if (highlighted) 0.95.dp else 0.55.dp,
                brush = if (highlighted) {
                    Brush.verticalGradient(listOf(Color(0xFFC8FEFF), Color(0xFF5AF6FF)))
                } else {
                    Brush.verticalGradient(listOf(Color(0x52FFFFFF), Color(0x18FFFFFF)))
                },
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
