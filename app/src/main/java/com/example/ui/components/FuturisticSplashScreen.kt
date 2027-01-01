package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanGlow
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.TungstenWhite

/**
 * Lightweight 3.5-second dark futuristic startup animation driven by a single
 * hardware-accelerated clock (smooth even on entry-level Android devices):
 * - 0–1s: Pure black screen; cyan neon light traces the logo frame.
 * - 1–2s: Existing app logo zooms in with holographic glow & two counter-rotating energy rings.
 * - 2–3s: "Screen Recorder" title + thin cyan progress indicator + diagonal scanning light across logo.
 * - 3–3.5s: Logo gently shrinks, light ring expands, overlay fades out with zoom transition.
 *
 * Non-blocking: composes over the already-initialized Studio screen and can be skipped with a tap.
 */
@Composable
fun FuturisticSplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 3500, easing = LinearEasing)
        )
        onFinished()
    }

    val t = progress.value

    // Phase 1 (0.00..0.28): Frame trace
    val frameTrace = segment(t, 0.00f, 0.28f)

    // Phase 2 (0.28..0.57): Logo zoom-in + dual rotating energy rings
    val logoAppear = easeOutCubic(segment(t, 0.26f, 0.56f))
    val ringAppear = easeOutCubic(segment(t, 0.30f, 0.55f))

    // Phase 3 (0.57..0.85): Title, thin cyan loading bar, diagonal scanning beam
    val titleAppear = easeOutCubic(segment(t, 0.56f, 0.72f))
    val scanSweep = segment(t, 0.58f, 0.84f)
    val loadBarProgress = easeOutCubic(segment(t, 0.54f, 0.86f))

    // Phase 4 (0.85..1.00): Exit shrink logo, expanding light ring, fade + zoom out
    val exitProgress = easeInOutCubic(segment(t, 0.85f, 1.00f))
    val overlayAlpha = 1f - exitProgress
    val overlayZoom = 1f + exitProgress * 0.08f
    val logoScale = (0.80f + logoAppear * 0.20f) * (1f - exitProgress * 0.14f)

    // Reusable paths for minimal per-frame GC pressure
    val framePath = remember { Path() }
    val segmentPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha
                scaleX = overlayZoom
                scaleY = overlayZoom
            }
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
            .testTag("futuristic_splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        // Center ambient holographic aura + expanding exit ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f - 28.dp.toPx())
            val auraRadius = size.minDimension * (0.28f + 0.10f * logoAppear)
            if (logoAppear > 0f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ElectricCyan.copy(alpha = 0.22f * logoAppear * (1f - exitProgress)),
                            Color.Transparent
                        ),
                        center = center,
                        radius = auraRadius
                    ),
                    center = center,
                    radius = auraRadius
                )
            }

            // Expanding light ring during exit (3–4s)
            if (exitProgress > 0.01f) {
                val expandRadius = 72.dp.toPx() + exitProgress * (size.maxDimension * 0.52f)
                drawCircle(
                    color = ElectricCyanGlow.copy(alpha = (1f - exitProgress) * 0.75f),
                    center = center,
                    radius = expandRadius,
                    style = Stroke(width = (3.dp.toPx() * (1f - exitProgress)).coerceAtLeast(0.8f))
                )
                drawCircle(
                    color = SignalCrimson.copy(alpha = (1f - exitProgress) * 0.35f),
                    center = center,
                    radius = expandRadius * 0.82f,
                    style = Stroke(width = (1.6.dp.toPx() * (1f - exitProgress)).coerceAtLeast(0.5f))
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Logo stage: frame trace + two rotating energy rings + existing logo + diagonal scan beam
            Box(
                modifier = Modifier.size(210.dp),
                contentAlignment = Alignment.Center
            ) {
                // Two counter-rotating energy rings (cyan + red accent)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val ringFade = ringAppear * (1f - exitProgress)
                    if (ringFade > 0.01f) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val outerR = size.minDimension * 0.45f
                        val innerR = size.minDimension * 0.39f
                        val angleCw = t * 520f
                        val angleCcw = -t * 420f

                        // Outer cyan energy ring
                        rotate(degrees = angleCw, pivot = center) {
                            drawArc(
                                color = ElectricCyan.copy(alpha = 0.22f * ringFade),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(center.x - outerR, center.y - outerR),
                                size = Size(outerR * 2, outerR * 2),
                                style = Stroke(width = 1.2.dp.toPx())
                            )
                            drawArc(
                                color = ElectricCyanGlow.copy(alpha = 0.90f * ringFade),
                                startAngle = 0f,
                                sweepAngle = 105f,
                                useCenter = false,
                                topLeft = Offset(center.x - outerR, center.y - outerR),
                                size = Size(outerR * 2, outerR * 2),
                                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = ElectricCyan.copy(alpha = 0.65f * ringFade),
                                startAngle = 180f,
                                sweepAngle = 70f,
                                useCenter = false,
                                topLeft = Offset(center.x - outerR, center.y - outerR),
                                size = Size(outerR * 2, outerR * 2),
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }

                        // Inner ring with subtle red accent (#FF3045)
                        rotate(degrees = angleCcw, pivot = center) {
                            drawArc(
                                color = SignalCrimson.copy(alpha = 0.85f * ringFade),
                                startAngle = 30f,
                                sweepAngle = 54f,
                                useCenter = false,
                                topLeft = Offset(center.x - innerR, center.y - innerR),
                                size = Size(innerR * 2, innerR * 2),
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = ElectricCyan.copy(alpha = 0.55f * ringFade),
                                startAngle = 200f,
                                sweepAngle = 82f,
                                useCenter = false,
                                topLeft = Offset(center.x - innerR, center.y - innerR),
                                size = Size(innerR * 2, innerR * 2),
                                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }

                // Existing app logo with holographic glow & zoom-in
                val logoBoxSize = 114.dp
                val logoCorner = 28.dp
                Box(
                    modifier = Modifier
                        .size(logoBoxSize)
                        .graphicsLayer {
                            scaleX = logoScale
                            scaleY = logoScale
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // Existing app logo image (fades in during 1–2s)
                    Image(
                        painter = painterResource(R.drawable.ic_kenzo_logo),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = logoAppear }
                            .clip(RoundedCornerShape(logoCorner))
                    )

                    // Diagonal scanning light beam across the logo (2–3s)
                    if (scanSweep in 0.01f..0.99f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(logoCorner))
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val sweepX = -size.width * 0.6f + scanSweep * (size.width * 2.2f)
                                val beamWidth = size.width * 0.34f
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            ElectricCyanGlow.copy(alpha = 0.55f),
                                            Color.White.copy(alpha = 0.45f),
                                            ElectricCyan.copy(alpha = 0.2f),
                                            Color.Transparent
                                        ),
                                        start = Offset(sweepX - beamWidth, 0f),
                                        end = Offset(sweepX + beamWidth, size.height)
                                    )
                                )
                            }
                        }
                    }

                    // Cyan neon frame trace (0–1s) + soft luminous persistent border
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cr = logoCorner.toPx()
                        framePath.reset()
                        framePath.addRoundRect(
                            RoundRect(
                                rect = Rect(Offset.Zero, size),
                                cornerRadius = CornerRadius(cr, cr)
                            )
                        )
                        pathMeasure.setPath(framePath, false)
                        val totalLen = pathMeasure.length
                        segmentPath.reset()
                        val endLen = (totalLen * easeOutCubic(frameTrace)).coerceIn(0f, totalLen)
                        pathMeasure.getSegment(0f, endLen, segmentPath, true)

                        // Soft outer glow stroke
                        drawPath(
                            path = segmentPath,
                            color = ElectricCyan.copy(alpha = 0.35f),
                            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                        )
                        // Sharp neon cyan core line
                        drawPath(
                            path = segmentPath,
                            color = ElectricCyanGlow,
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // App name "Screen Recorder" + thin cyan loading indicator (2–3s)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.graphicsLayer {
                    alpha = titleAppear * (1f - exitProgress)
                    translationY = (1f - titleAppear) * 14.dp.toPx()
                }
            ) {
                Text(
                    text = stringResource(R.string.popup1_title),
                    color = TungstenWhite,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp
                )

                // Thin sleek neon cyan loading bar with tiny red leading accent dot
                Box(
                    modifier = Modifier
                        .width(148.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(loadBarProgress.coerceIn(0.02f, 1f))
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(ElectricCyan, ElectricCyanGlow, SignalCrimson)
                                )
                            )
                    )
                }
            }
        }
    }
}

private fun segment(value: Float, start: Float, end: Float): Float {
    if (end <= start) return 1f
    return ((value - start) / (end - start)).coerceIn(0f, 1f)
}

private fun easeOutCubic(x: Float): Float {
    val inv = 1f - x.coerceIn(0f, 1f)
    return 1f - inv * inv * inv
}

private fun easeInOutCubic(x: Float): Float {
    val v = x.coerceIn(0f, 1f)
    return if (v < 0.5f) 4f * v * v * v else 1f - (-2f * v + 2f).let { it * it * it } / 2f
}
