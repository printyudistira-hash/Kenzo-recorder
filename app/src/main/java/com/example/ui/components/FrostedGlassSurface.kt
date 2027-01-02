package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Paint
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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
        val luminance = rng.nextInt(190, 255)
        val alpha = rng.nextInt(6, 19)
        pixels[i] = (alpha shl 24) or (luminance shl 16) or (luminance shl 8) or luminance
    }
    bmp.setPixels(pixels, 0, size, 0, 0, size, size)
    val brush = ShaderBrush(ImageShader(bmp.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
    cachedFrostBrush = brush
    return brush
}

/**
 * True Gaussian-soft neon glow drawn around a rounded rectangle using BlurMaskFilter
 * (with smooth multi-pass fallback on API 24-27). Zero per-frame allocation via drawWithCache.
 */
fun Modifier.softNeonGlow(
    color: Color,
    cornerRadius: Dp,
    blurRadius: Dp = 11.dp,
    strokeWidth: Dp = 2.6.dp,
    alpha: Float = 0.68f
): Modifier = this.drawWithCache {
    val blurPx = blurRadius.toPx().coerceAtLeast(1f)
    val strokePx = strokeWidth.toPx().coerceAtLeast(1f)
    val cr = cornerRadius.toPx()
    val outerPaint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokePx * 1.9f
            this.color = color.copy(alpha = (alpha * 0.62f).coerceIn(0f, 1f)).toArgb()
            maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
        }
    } else null
    val corePaint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokePx
            this.color = color.copy(alpha = alpha.coerceIn(0f, 1f)).toArgb()
            maskFilter = BlurMaskFilter((blurPx * 0.36f).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
        }
    } else null

    onDrawBehind {
        if (outerPaint != null && corePaint != null) {
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                native.drawRoundRect(0f, 0f, size.width, size.height, cr, cr, outerPaint)
                native.drawRoundRect(0f, 0f, size.width, size.height, cr, cr, corePaint)
            }
        } else {
            val steps = 5
            for (i in steps downTo 1) {
                val t = i.toFloat() / steps.toFloat()
                val expand = blurPx * 0.55f * t
                val layerAlpha = alpha * (1f - t * 0.78f) * 0.28f
                drawRoundRect(
                    color = color.copy(alpha = layerAlpha),
                    topLeft = Offset(-expand, -expand),
                    size = Size(size.width + expand * 2f, size.height + expand * 2f),
                    cornerRadius = CornerRadius(cr + expand, cr + expand),
                    style = Stroke(width = strokePx + expand * 0.75f)
                )
            }
        }
    }
}

/**
 * Hardware-accelerated Gaussian-feathered INNER glow (CSS `box-shadow: inset` style).
 * Clips strictly to the rounded shape and draws blurred cyan strokes along the perimeter
 * so light radiates smoothly inward into the glass while the outer edge stays crisp and clean.
 * Uses `BlurMaskFilter.NORMAL` on API 28+ (safe with hardware acceleration) and a smooth
 * multi-pass feathered fallback on API 24-27. Place AFTER `.clip(shape).background(...)`.
 */
fun Modifier.softInnerGlow(
    color: Color,
    cornerRadius: Dp,
    blurRadius: Dp = 14.dp,
    spread: Dp = 8.dp,
    alpha: Float = 0.58f
): Modifier = this.drawWithCache {
    val blurPx = blurRadius.toPx().coerceAtLeast(1f)
    val spreadPx = spread.toPx().coerceAtLeast(1f)
    val cr = cornerRadius.toPx().coerceAtLeast(0f)
    val clipRoundedPath = Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                cornerRadius = CornerRadius(cr, cr)
            )
        )
    }

    val widePaint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = spreadPx * 1.55f
            this.color = color.copy(alpha = (alpha * 0.54f).coerceIn(0f, 1f)).toArgb()
            maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
        }
    } else null
    val corePaint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = (spreadPx * 0.62f).coerceAtLeast(2.dp.toPx())
            this.color = color.copy(alpha = (alpha * 0.88f).coerceIn(0f, 1f)).toArgb()
            maskFilter = BlurMaskFilter((blurPx * 0.30f).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
        }
    } else null

    onDrawBehind {
        clipPath(clipRoundedPath) {
            if (widePaint != null && corePaint != null) {
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    native.drawRoundRect(0f, 0f, size.width, size.height, cr, cr, widePaint)
                    native.drawRoundRect(0f, 0f, size.width, size.height, cr, cr, corePaint)
                }
            } else {
                val steps = 6
                for (i in steps downTo 1) {
                    val t = i.toFloat() / steps.toFloat()
                    val strokeW = (blurPx + spreadPx) * t * 1.35f
                    val layerAlpha = alpha * (1f - t * 0.80f) * 0.24f
                    drawRoundRect(
                        color = color.copy(alpha = layerAlpha),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = CornerRadius(cr, cr),
                        style = Stroke(width = strokeW)
                    )
                }
            }
        }
    }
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
                Color(0xF2152331),
                Color(0xF50E1823),
                Color(0xF70A121B)
            )
        )
        isPopup2Style -> {
            // Popup 2 Reference: deep velvety teal-black smoky glass with crisp contrast
            val aTop = if (osBlurActive) 0xCE else 0xDA
            val aMid = if (osBlurActive) 0xD6 else 0xE0
            val aBot = if (osBlurActive) 0xDF else 0xE7
            Brush.linearGradient(
                colors = listOf(
                    Color((aTop shl 24) or 0x132635),
                    Color((aMid shl 24) or 0x0B1622),
                    Color((aBot shl 24) or 0x081A24)
                ),
                start = Offset(0f, 0f),
                end = Offset(900f, 700f)
            )
        }
        else -> {
            // Popup 1 Reference: deep smoky blue-black glass so wallpaper glows gently without clashing with text
            val aTop = if (osBlurActive) 0xC6 else 0xD4
            val aMid = if (osBlurActive) 0xD0 else 0xDC
            val aBot = if (osBlurActive) 0xD9 else 0xE3
            Brush.verticalGradient(
                colors = listOf(
                    Color((aTop shl 24) or 0x162636),
                    Color((aMid shl 24) or 0x0E1A26),
                    Color((aBot shl 24) or 0x0A1520)
                )
            )
        }
    }

    val perimeterBorder = if (isPopup2Style) {
        // Popup 2: brightest neon cyan at top-left & bottom-right corners
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF88FCFF),
                ElectricCyan.copy(alpha = 0.62f),
                Color(0xFF4CAEC2).copy(alpha = 0.48f),
                ElectricCyanGlow.copy(alpha = 0.98f),
                Color(0xFF7AFDFF)
            )
        )
    } else {
        // Popup 1: crisp luminous ice-cyan perimeter glow
        Brush.verticalGradient(
            colors = listOf(
                Color(0xEB6FF2FF),
                Color(0xBF18D2EA),
                Color(0xEB5CEDFF)
            )
        )
    }

    Box(
        modifier = modifier
            .padding(14.dp) // Safe margin so tight outer edge rim fades smoothly to 0% without clipping
            .softNeonGlow(
                color = if (isPopup2Style) Color(0xFF28F5FF) else Color(0xFF1EEBFF),
                cornerRadius = cornerRadius,
                blurRadius = if (isPopup2Style) 3.5.dp else 2.8.dp,
                strokeWidth = if (isPopup2Style) 1.1.dp else 0.9.dp,
                alpha = if (isPopup2Style) 0.24f else 0.16f
            )
            .clip(shape)
            .background(glassBase)
    ) {
        // Glass interior layer: frosted grain + skylight reflection + atmospheric glow
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRect(brush = frostNoise)

            // Soft diagonal skylight reflection across top glass surface
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0x28FFFFFF),
                        Color(0x0AFFFFFF),
                        Color.Transparent,
                        ElectricCyan.copy(alpha = 0.08f)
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

            val cr = cornerRadius.toPx() - 1.dp.toPx()
            if (isPopup2Style) {
                // Iconic diagonal light flare streak behind the checkmark circle (Reference 2)
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0x456CF6FF),
                            Color(0x186CF6FF),
                            Color.Transparent
                        ),
                        start = Offset(size.width * 0.42f, size.height * 0.28f),
                        end = Offset(size.width * 0.78f, size.height * 0.02f)
                    ),
                    start = Offset(size.width * 0.42f, size.height * 0.28f),
                    end = Offset(size.width * 0.78f, size.height * 0.02f),
                    strokeWidth = 20.dp.toPx()
                )
                // Inner bottom-right glow reflecting Buka Galeri cyan pill
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ElectricCyan.copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(size.width * 0.80f, size.height * 0.88f),
                        radius = size.width * 0.45f
                    )
                )
                // Inner top-left edge flare
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x3880FFFF), Color.Transparent),
                        center = Offset(size.width * 0.08f, size.height * 0.06f),
                        radius = size.width * 0.36f
                    )
                )
            }

            // Crisp inner white top glass edge reflection
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.36f),
                        Color.White.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.24f
                ),
                topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
                cornerRadius = CornerRadius(cr, cr),
                style = Stroke(width = 0.65.dp.toPx())
            )
        }

        // True Gaussian-feathered cyan INNER glow radiating inward from the rounded glass border
        Box(
            modifier = Modifier
                .matchParentSize()
                .softInnerGlow(
                    color = if (isPopup2Style) Color(0xFF2CF8FF) else Color(0xFF26F2FF),
                    cornerRadius = cornerRadius,
                    blurRadius = if (isPopup2Style) 18.dp else 15.dp,
                    spread = if (isPopup2Style) 11.dp else 9.dp,
                    alpha = if (isPopup2Style) 0.68f else 0.56f
                )
        )

        // Sharp unblurred foreground content
        content()

        // Crisp luminous cyan core border
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(
                    width = if (isPopup2Style) 0.9.dp else 0.75.dp,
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
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0x9C203244),
                        Color(0xA614212E)
                    )
                )
            )
            .border(
                width = 0.55.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x4AFFFFFF), Color(0x18FFFFFF))
                ),
                shape = RoundedCornerShape(50)
            )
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
                            Color(0xA813A4BD),
                            Color(0x940D5F74)
                        )
                    )
                } else {
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                }
            )
            .then(
                if (selected) {
                    Modifier.softInnerGlow(
                        color = Color(0xFF62FBFF),
                        cornerRadius = 20.dp,
                        blurRadius = 7.dp,
                        spread = 3.5.dp,
                        alpha = 0.62f
                    )
                } else Modifier
            )
            .border(
                width = if (selected) 0.75.dp else 0.dp,
                color = if (selected) Color(0xFF88FCFF) else Color.Transparent,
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
            tint = if (selected) Color(0xFF88FCFF) else SteelMuted,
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
