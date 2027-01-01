package com.example.ui.components

import android.graphics.Bitmap
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.StayCurrentLandscape
import androidx.compose.material.icons.filled.StayCurrentPortrait
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.CaptureOrientation
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanGlow
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.TungstenWhite
import java.util.function.Consumer
import kotlin.random.Random

/**
 * Cached tiny micro-frost grain texture (96x96) giving the charcoal popup surface
 * a realistic sandblasted frosted-glass finish with zero per-frame allocation cost.
 */
@Volatile
private var cachedFrostBrush: ShaderBrush? = null

private fun getFrostNoiseBrush(): ShaderBrush {
    cachedFrostBrush?.let { return it }
    val size = 96
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val rng = Random(4207)
    val pixels = IntArray(size * size)
    for (i in pixels.indices) {
        val luminance = rng.nextInt(185, 255)
        val alpha = rng.nextInt(6, 20)
        pixels[i] = (alpha shl 24) or (luminance shl 16) or (luminance shl 8) or luminance
    }
    bmp.setPixels(pixels, 0, size, 0, 0, size, size)
    val brush = ShaderBrush(ImageShader(bmp.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
    cachedFrostBrush = brush
    return brush
}

/**
 * Tracks whether Android 12+ real cross-window background blur is currently enabled
 * on this device (respecting OEM support & battery-saver toggle in real time).
 */
@Composable
fun rememberCrossWindowBlurEnabled(): Boolean {
    val context = LocalContext.current
    var enabled by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                runCatching {
                    context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
                }.getOrDefault(false)
        )
    }

    DisposableEffect(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val wm = context.getSystemService(WindowManager::class.java)
            val listener = Consumer<Boolean> { isOn -> enabled = isOn }
            if (wm != null) {
                runCatching {
                    wm.addCrossWindowBlurEnabledListener(ContextCompat.getMainExecutor(context), listener)
                }
            }
            onDispose {
                if (wm != null) {
                    runCatching { wm.removeCrossWindowBlurEnabledListener(listener) }
                }
            }
        } else {
            onDispose { }
        }
    }
    return enabled
}

/**
 * Layered dark charcoal frosted-glass container matching the reference popups:
 * - Translucent charcoal base calibrated for real OS blur-behind (or deeper frosted fallback)
 * - Sandblasted micro-frost grain texture (never blurs text/icons)
 * - Diagonal specular sheen & top rim reflection
 * - Multi-pass glowing neon cyan border (#00D5E8)
 *
 * Text and icons rendered inside `content` stay 100% crisp and unblurred.
 */
@Composable
fun FrostedGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    osBlurActive: Boolean = false,
    useTranslucentGlass: Boolean = true,
    accentGlowCenter: Offset = Offset(0.25f, 0.05f),
    accentGlowAlpha: Float = 0.16f,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val frostNoise = remember { getFrostNoiseBrush() }

    // Calibrated charcoal glass density:
    // - When Android 12+ real cross-window blur is active behind the card, use a balanced
    //   charcoal frost tint so the blurred wallpaper glows softly through.
    // - When real OS blur is unavailable/disabled (older devices, emulators, battery saver),
    //   use a denser frosted charcoal layer so it reads as frosted glass rather than clear tint.
    val charcoalBase = when {
        !useTranslucentGlass -> Brush.verticalGradient(
            colors = listOf(
                Color(0xF51E242B),
                Color(0xF514181E),
                Color(0xF5101418)
            )
        )
        osBlurActive -> Brush.verticalGradient(
            colors = listOf(
                Color(0xA6202830),
                Color(0x9614191F),
                Color(0xAB10151B)
            )
        )
        else -> Brush.verticalGradient(
            colors = listOf(
                Color(0xD6212931),
                Color(0xCF151A20),
                Color(0xD910151B)
            )
        )
    }

    Box(
        modifier = modifier
            .drawBehind {
                // Soft outer neon cyan aura drawn cleanly inside padding so WindowManager never clips hard edges
                val cr = cornerRadius.toPx()
                drawRoundRect(
                    color = ElectricCyan.copy(alpha = 0.14f),
                    topLeft = Offset(-3.dp.toPx(), -3.dp.toPx()),
                    size = Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()),
                    cornerRadius = CornerRadius(cr + 3.dp.toPx(), cr + 3.dp.toPx()),
                    style = Stroke(width = 6.dp.toPx())
                )
                drawRoundRect(
                    color = ElectricCyanGlow.copy(alpha = 0.22f),
                    topLeft = Offset(-1.dp.toPx(), -1.dp.toPx()),
                    size = Size(size.width + 2.dp.toPx(), size.height + 2.dp.toPx()),
                    cornerRadius = CornerRadius(cr + 1.dp.toPx(), cr + 1.dp.toPx()),
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }
            .clip(shape)
            .background(charcoalBase)
    ) {
        // Frost grain texture + glass specular sheen + soft cyan interior edge aura
        Canvas(modifier = Modifier.matchParentSize()) {
            // Subtle sandblasted frosted glass texture
            drawRect(brush = frostNoise)

            // Diagonal upper-left frosted specular glass reflection
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.11f),
                        Color.White.copy(alpha = 0.03f),
                        Color.Transparent,
                        Color.White.copy(alpha = 0.04f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                )
            )

            // Soft cyan atmospheric scatter
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ElectricCyan.copy(alpha = accentGlowAlpha), Color.Transparent),
                    center = Offset(size.width * accentGlowCenter.x, size.height * accentGlowCenter.y),
                    radius = size.width * 0.78f
                )
            )

            // Inner white top glass bevel highlight
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.24f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.26f
                ),
                topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
                cornerRadius = CornerRadius(cornerRadius.toPx() - 1.dp.toPx(), cornerRadius.toPx() - 1.dp.toPx()),
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // Sharp unblurred foreground content
        content()

        // Crisp luminous cyan perimeter border on top of card edge
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(
                    width = 1.5.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            ElectricCyanGlow.copy(alpha = 0.92f),
                            ElectricCyan.copy(alpha = 0.48f),
                            ElectricCyanGlow.copy(alpha = 0.88f)
                        )
                    ),
                    shape = shape
                )
        )
    }
}

/**
 * Compact frosted glass orientation selector (Auto / Potret / Landscape)
 * designed to blend seamlessly into Popup 1 and StudioScreen.
 */
@Composable
fun OrientationModeSelector(
    selected: CaptureOrientation,
    enabled: Boolean = true,
    onSelect: (CaptureOrientation) -> Unit,
    testTagPrefix: String = "popup1_orientation",
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0x36FFFFFF))
            .border(0.9.dp, GlassBorderSubtle, RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OrientationPillItem(
            label = "Auto",
            icon = Icons.Filled.ScreenRotation,
            selected = selected == CaptureOrientation.AUTO,
            enabled = enabled,
            testTag = "${testTagPrefix}_auto",
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelect(CaptureOrientation.AUTO)
            },
            modifier = Modifier.weight(1f)
        )
        OrientationPillItem(
            label = "Potret",
            icon = Icons.Filled.StayCurrentPortrait,
            selected = selected == CaptureOrientation.PORTRAIT,
            enabled = enabled,
            testTag = "${testTagPrefix}_portrait",
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelect(CaptureOrientation.PORTRAIT)
            },
            modifier = Modifier.weight(1f)
        )
        OrientationPillItem(
            label = "Landscape",
            icon = Icons.Filled.StayCurrentLandscape,
            selected = selected == CaptureOrientation.LANDSCAPE,
            enabled = enabled,
            testTag = "${testTagPrefix}_landscape",
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelect(CaptureOrientation.LANDSCAPE)
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun OrientationPillItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(shape)
            .background(
                if (selected) {
                    Brush.horizontalGradient(
                        colors = listOf(
                            ElectricCyan.copy(alpha = 0.28f),
                            ElectricCyan.copy(alpha = 0.16f)
                        )
                    )
                } else {
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                }
            )
            .border(
                width = if (selected) 1.2.dp else 0.dp,
                color = if (selected) ElectricCyan else Color.Transparent,
                shape = shape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) ElectricCyanGlow else SteelMuted,
            modifier = Modifier.size(16.dp)
        )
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
