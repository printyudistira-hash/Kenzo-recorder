package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.recorder.FloatingBubbleService
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanGlow
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.TungstenWhite

data class AppPermissionsStatus(
    val micGranted: Boolean,
    val cameraGranted: Boolean,
    val notificationsGranted: Boolean,
    val overlayGranted: Boolean
) {
    val allGranted: Boolean
        get() = micGranted && cameraGranted && notificationsGranted && overlayGranted

    val missingRuntimePermissions: List<String>
        get() = buildList {
            if (!micGranted) add(Manifest.permission.RECORD_AUDIO)
            if (!cameraGranted) add(Manifest.permission.CAMERA)
            if (!notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
}

fun checkAppPermissionsStatus(context: Context): AppPermissionsStatus {
    val mic = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED
    val camera = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED
    val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    val overlay = FloatingBubbleService.canDrawOverlays(context)
    return AppPermissionsStatus(
        micGranted = mic,
        cameraGranted = camera,
        notificationsGranted = notifications,
        overlayGranted = overlay
    )
}

/**
 * First-launch dark frosted-glass permissions modal matching Kenzo Recorder's
 * cyan glassmorphism popups. Requests Microphone, Camera, Notifications (Android 13+),
 * and Display Over Other Apps upfront so floating popups work immediately.
 */
@Composable
fun PermissionsOnboardingDialog(
    status: AppPermissionsStatus,
    osBlurActive: Boolean,
    onGrantAll: () -> Unit,
    onGrantMic: () -> Unit,
    onGrantCamera: () -> Unit,
    onGrantNotifications: () -> Unit,
    onGrantOverlay: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var shown by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        shown = true
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .padding(horizontal = 16.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = shown,
            enter = fadeIn() + scaleIn(
                initialScale = 0.92f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        ) {
            FrostedGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .testTag("permissions_onboarding_dialog"),
                cornerRadius = 28.dp,
                osBlurActive = osBlurActive,
                useTranslucentGlass = true,
                isPopup2Style = false,
                accentGlowCenter = Offset(0.50f, 0.08f),
                accentGlowAlpha = 0.24f
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Glowing cyan shield badge
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .drawBehind {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            ElectricCyanGlow.copy(alpha = 0.34f),
                                            Color.Transparent
                                        ),
                                        radius = size.minDimension * 0.78f
                                    )
                                )
                            }
                            .clip(CircleShape)
                            .background(Color(0x5513A4BD))
                            .border(1.4.dp, ElectricCyanGlow, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Izin Aplikasi",
                            tint = Color(0xFF7AFBFF),
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Izin Aplikasi Diperlukan",
                        color = TungstenWhite,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Aktifkan izin di bawah agar perekaman, audio, dan popup melayang berjalan lancar di atas aplikasi lain.",
                        color = Color(0xFFB4C6D6),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PermissionStatusRow(
                            icon = Icons.Filled.Layers,
                            title = "Tampil di Atas Aplikasi",
                            subtitle = "Agar popup tetap stay & bisa digeser di semua aplikasi",
                            granted = status.overlayGranted,
                            highlightRequired = true,
                            testTag = "perm_row_overlay",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onGrantOverlay()
                            }
                        )
                        PermissionStatusRow(
                            icon = Icons.Filled.Mic,
                            title = "Mikrofon",
                            subtitle = "Rekam suara mikrofon & visualizer audio real-time",
                            granted = status.micGranted,
                            highlightRequired = false,
                            testTag = "perm_row_mic",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onGrantMic()
                            }
                        )
                        PermissionStatusRow(
                            icon = Icons.Filled.CameraAlt,
                            title = "Kamera",
                            subtitle = "Mode Screen + Cam dan rekaman Camera Only",
                            granted = status.cameraGranted,
                            highlightRequired = false,
                            testTag = "perm_row_camera",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onGrantCamera()
                            }
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            PermissionStatusRow(
                                icon = Icons.Filled.Notifications,
                                title = "Notifikasi",
                                subtitle = "Tampilkan kontrol rekam & status simpan video",
                                granted = status.notificationsGranted,
                                highlightRequired = false,
                                testTag = "perm_row_notifications",
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onGrantNotifications()
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Primary glowing cyan action button
                    val pillShape = RoundedCornerShape(50)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .drawBehind {
                                drawRoundRect(
                                    color = ElectricCyanGlow.copy(alpha = 0.28f),
                                    topLeft = Offset(-2.dp.toPx(), -2.dp.toPx()),
                                    size = Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()),
                                    cornerRadius = CornerRadius(30.dp.toPx(), 30.dp.toPx()),
                                    style = Stroke(width = 6.dp.toPx())
                                )
                            }
                            .clip(pillShape)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xDD119EB8),
                                        Color(0xDD12C8E0)
                                    )
                                )
                            )
                            .border(1.5.dp, Color(0xFFB5FDFF), pillShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onGrantAll()
                            }
                            .testTag("perm_btn_allow_all"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (status.allGranted) "Mulai Gunakan" else "Izinkan Semua",
                            color = TungstenWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Secondary skip button with 48dp touch height
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(pillShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSkip()
                            }
                            .testTag("perm_btn_skip"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Nanti",
                            color = SteelMuted,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    highlightRequired: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val bgBrush = when {
        granted -> Brush.horizontalGradient(
            listOf(Color(0x420D5F70), Color(0x380D3E4A))
        )
        highlightRequired -> Brush.horizontalGradient(
            listOf(Color(0x52174D61), Color(0x441B2D3D))
        )
        else -> Brush.horizontalGradient(
            listOf(Color(0x454E6478), Color(0x3A2E3F50))
        )
    }
    val borderColor = when {
        granted -> ElectricCyan.copy(alpha = 0.65f)
        highlightRequired -> ElectricCyanGlow.copy(alpha = 0.78f)
        else -> Color(0x38FFFFFF)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, borderColor, shape)
            .clickable(enabled = !granted, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (granted) Color(0x4D00D5E8) else Color(0x3DFFFFFF)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (granted) Color(0xFF7AFBFF) else ElectricCyan,
                modifier = Modifier.size(20.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = TungstenWhite,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = subtitle,
                color = Color(0xFFB4C6D6),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                maxLines = 2
            )
        }

        if (granted) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x4000D5E8))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Diizinkan",
                    tint = Color(0xFF7AFBFF),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Aktif",
                    color = Color(0xFF9EFCFF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x5212B2CB))
                    .border(1.dp, ElectricCyanGlow.copy(alpha = 0.8f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Aktifkan",
                    color = TungstenWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
