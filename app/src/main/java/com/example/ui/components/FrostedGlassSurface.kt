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
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.CaptureOrientation
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanGlow
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.TungstenWhite
import java.util.function.Consumer
import kotlin.random.Random

/**
 * Cached micro-frost texture (128x128) delivering realistic etched frosted glass
 * grain with zero per-frame allocation cost.
 */
@Volatile
private var cachedFrostBrush: ShaderBrush? = null

private fun getFrostNoiseBrush(): ShaderBrush {
    cachedFrostBrush?.let { return it }
    val size = 128
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val rng = Random(8403)
    val pixels = IntArray(size * size)
    for (i in pixels.indices) {
        val luminance = rng.nextInt(195, 255)
        val alpha = rng.nextInt(4, 15)
        pixels[i] = (alpha shl 24) or (luminance shl 16) or (luminance shl 8) or luminance
    }
    bmp.setPixels(pixels, 0, size, 0, 0, size, size)
    val brush = ShaderBrush(ImageShader(bmp.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
    cachedFrostBrush = brush
    return brush
}

/**
 * Tracks whether Android 12+ real cross-window background blur is currently active.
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
 * Reference-faithful dark bluish-slate frosted glass container matching both
 * attached reference images:
 * - Translucent deep slate-blue/charcoal glass (so blurred wallpaper glows warmly behind)
 * - Soft luminous cyan outer bloom hugging the rounded border (multi-pass, never clipped harshly)
 * - Subtle diagonal skylight reflection + etched frost grain texture
 * - Razor-sharp unblurred inner text & icons
 */
@Composable
fun FrostedGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    osBlurActive: Boolean = false,
    useTranslucentGlass: Boolean = true,
    isPopup2Style: Boolean = false,
    accentGlowCenter: Offset = Offset(0.20f, 0.04f),
    accentGlowAlpha: Float = 0.22f,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val frostNoise = remember { getFrostNoiseBrush() }

    val glassBase = when {
        !useTranslucentGlass -> Brush.verticalGradient(
            colors = listOf(
                Color(0xF01C2836),
                Color(0xF2121A24),
                Color(0xF50E151E)
            )
        )
        isPopup2Style -> {
            // Popup 2 Reference: rich deep translucent teal-black glass
            val aTop = if (osBlurActive) 0x7A else 0xB8
            val aMid = if (osBlurActive) 0x82 else 0xBD
            val aBot = if (osBlurActive) 0x90 else 0xC4
            Brush.linearGradient(
                colors = listOf(
                    Color((aTop shl 24) or 0x162936),
                    Color((aMid shl 24) or 0x0D1924),
                    Color((aBot shl 24) or 0x0B1E29)
                ),
                start = Offset(0f, 0f),
                end = Offset(900f, 700f)
            )
        }
        else -> {
            // Popup 1 Reference: cool bluish-slate frosted glass so blurred icons glow gently behind
            val aTop = if (osBlurActive) 0x6E else 0xB0
            val aMid = if (osBlurActive) 0x73 else 0xB6
            val aBot = if (osBlurActive) 0x7C else 0xBF
            Brush.verticalGradient(
                colors = listOf(
                    Color((aTop shl 24) or 0x223244),
                    Color((aMid shl 24) or 0x162230),
                    Color((aBot shl 24) or 0x111B26)
                )
            )
        }
    }

    val perimeterBorder = if (isPopup2Style) {
        // Popup 2: brightest neon cyan at top-left & bottom-right corners
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF7AFBFF),
                ElectricCyan.copy(alpha = 0.55f),
                Color(0xFF53A8BA).copy(alpha = 0.45f),
                ElectricCyanGlow.copy(alpha = 0.98f),
                Color(0xFF78FDFF)
            )
        )
    } else {
        // Popup 1: crisp luminous ice-cyan perimeter glow
        Brush.verticalGradient(
            colors = listOf(
                Color(0xCC6CEBFF),
                ElectricCyan.copy(alpha = 0.62f),
                Color(0xCC5CEAFF)
            )
        )
    }

    Box(
        modifier = modifier
            .padding(6.dp) // Reserves room inside WindowManager bounds for soft outer cyan bloom
            .drawBehind {
                val cr = cornerRadius.toPx()
                // Multi-pass soft neon cyan bloom halo around the rounded glass card
                drawRoundRect(
                    color = ElectricCyan.copy(alpha = if (isPopup2Style) 0.22f else 0.16f),
                    topLeft = Offset(-4.dp.toPx(), -4.dp.toPx()),
                    size = Size(size.width + 8.dp.toPx(), size.height + 8.dp.toPx()),
                    cornerRadius = CornerRadius(cr + 4.dp.toPx(), cr + 4.dp.toPx()),
                    style = Stroke(width = 9.dp.toPx())
                )
                drawRoundRect(
                    color = ElectricCyanGlow.copy(alpha = if (isPopup2Style) 0.34f else 0.26f),
                    topLeft = Offset(-1.5.dp.toPx(), -1.5.dp.toPx()),
                    size = Size(size.width + 3.dp.toPx(), size.height + 3.dp.toPx()),
                    cornerRadius = CornerRadius(cr + 1.5.dp.toPx(), cr + 1.5.dp.toPx()),
                    style = Stroke(width = 3.6.dp.toPx())
                )
                if (isPopup2Style) {
                    // Extra bottom-right cyan flare halo behind Buka Galeri button
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(ElectricCyanGlow.copy(alpha = 0.34f), Color.Transparent),
                            center = Offset(size.width * 0.80f, size.height * 0.90f),
                            radius = size.width * 0.42f
                        )
                    )
                    // Extra top-left cyan edge sheen
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x4580FFFF), Color.Transparent),
                            center = Offset(size.width * 0.08f, size.height * 0.06f),
                            radius = size.width * 0.38f
                        )
                    )
                }
            }
            .clip(shape)
            .background(glassBase)
    ) {
        // Glass interior layer: micro-frost texture + specular highlights + atmospheric cyan bloom
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRect(brush = frostNoise)

            // Diagonal skylight sheen across glass pane
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.04f),
                        Color.Transparent,
                        ElectricCyan.copy(alpha = 0.07f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                )
            )

            // Soft cyan atmospheric scatter inside card
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ElectricCyan.copy(alpha = accentGlowAlpha), Color.Transparent),
                    center = Offset(size.width * accentGlowCenter.x, size.height * accentGlowCenter.y),
                    radius = size.width * 0.72f
                )
            )

            if (isPopup2Style) {
                // Iconic diagonal light flare streak behind the checkmark circle (Reference 2)
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0x3D6CF6FF),
                            Color(0x146CF6FF),
                            Color.Transparent
                        ),
                        start = Offset(size.width * 0.42f, size.height * 0.28f),
                        end = Offset(size.width * 0.78f, size.height * 0.02f)
                    ),
                    start = Offset(size.width * 0.42f, size.height * 0.28f),
                    end = Offset(size.width * 0.78f, size.height * 0.02f),
                    strokeWidth = 22.dp.toPx()
                )
                // Inner bottom-right glow reflecting Buka Galeri cyan pill
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ElectricCyan.copy(alpha = 0.26f), Color.Transparent),
                        center = Offset(size.width * 0.80f, size.height * 0.88f),
                        radius = size.width * 0.45f
                    )
                )
            }

            // Inner white top glass edge reflection
            val cr = cornerRadius.toPx() - 1.dp.toPx()
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.30f),
                        Color.White.copy(alpha = 0.05f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.25f
                ),
                topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
                cornerRadius = CornerRadius(cr, cr),
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // Sharp unblurred foreground content
        content()

        // Crisp luminous cyan border
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(
                    width = if (isPopup2Style) 1.7.dp else 1.5.dp,
                    brush = perimeterBorder,
                    shape = shape
                )
        )
    }
}

/**
 * Sleek compact frosted glass orientation selector (Auto / Potret / Landscape)
 * styled with the exact frosted slate-grey capsule aesthetic of Reference 1.
 */
@Composable
fun OrientationModeSelector(
    selected: CaptureOrientation,
    enabled: Boolean = true,
    compact: Boolean = false,
    onSelect: (CaptureOrientation) -> Unit,
    testTagPrefix: String = "popup1_orientation",
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(Color(0x474E6478))
            .border(0.9.dp, Color(0x36FFFFFF), RoundedCornerShape(50))
            .padding(if (compact) 2.5.dp else 3.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OrientationPillItem(
            label = "Auto",
            icon = Icons.Filled.ScreenRotation,
            selected = selected == CaptureOrientation.AUTO,
            enabled = enabled,
            compact = compact,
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
            compact = compact,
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
            compact = compact,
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
    compact: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .height(if (compact) 32.dp else 38.dp)
            .clip(shape)
            .background(
                if (selected) {
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0x8813A4BD),
                            Color(0x700F6175)
                        )
                    )
                } else {
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                }
            )
            .border(
                width = if (selected) 1.2.dp else 0.dp,
                color = if (selected) ElectricCyanGlow else Color.Transparent,
                shape = shape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (compact) 4.dp else 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp, Alignment.CenterHorizontally)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color(0xFF7AFBFF) else SteelMuted,
            modifier = Modifier.size(if (compact) 13.dp else 15.dp)
        )
        Text(
            text = label,
            color = if (selected) TungstenWhite else Color(0xFFD6E2EE),
            style = MaterialTheme.typography.labelSmall,
            fontSize = if (compact) 9.5.sp else 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
