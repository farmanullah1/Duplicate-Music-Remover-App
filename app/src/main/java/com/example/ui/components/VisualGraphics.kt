package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.example.data.settings.GlassSurfacePreset
import com.example.ui.theme.LocalGlassSurfacePreset
import com.example.ui.theme.LocalHighContrast
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalIsPowerSaveMode
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalReduceTransparency

/**
 * Static, GPU-friendly radial ambient glow layer anchored behind translucent glass cards.
 * Automatically disabled under High Contrast, Reduce Transparency, Solid Glass, or Power Saver.
 */
@Composable
fun AmbientGlowBackdrop(
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val highContrast = LocalHighContrast.current
    val reduceTransparency = LocalReduceTransparency.current
    val glassPreset = LocalGlassSurfacePreset.current
    val isPowerSave = LocalIsPowerSaveMode.current

    if (highContrast || reduceTransparency || isPowerSave || glassPreset == GlassSurfacePreset.SOLID) {
        return
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val primaryAlpha = if (isDark) 0.14f else 0.08f
    val secondaryAlpha = if (isDark) 0.11f else 0.06f
    val tertiaryAlpha = if (isDark) 0.07f else 0.04f

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = primaryAlpha), Color.Transparent),
                center = Offset(w * 0.18f, h * 0.08f),
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = Offset(w * 0.18f, h * 0.08f)
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(secondary.copy(alpha = secondaryAlpha), Color.Transparent),
                center = Offset(w * 0.88f, h * 0.22f),
                radius = w * 0.62f
            ),
            radius = w * 0.62f,
            center = Offset(w * 0.88f, h * 0.22f)
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(tertiary.copy(alpha = tertiaryAlpha), Color.Transparent),
                center = Offset(w * 0.50f, h * 0.76f),
                radius = w * 0.68f
            ),
            radius = w * 0.68f,
            center = Offset(w * 0.50f, h * 0.76f)
        )
    }
}

/**
 * Battery-safe animated radar sweep graphic for active storage scans.
 * Freezes gently into clean concentric rings when Reduce Motion or Power Saver is enabled.
 */
@Composable
fun ScanRadarGraphic(
    modifier: Modifier = Modifier,
    progressFraction: Float? = null,
    accentColor: Color = Color.White
) {
    val reduceMotion = LocalReduceMotion.current
    val isPowerSave = LocalIsPowerSaveMode.current
    val animate = !reduceMotion && !isPowerSave

    val sweepAngle: Float
    val pulseFactor: Float
    if (animate) {
        val transition = rememberInfiniteTransition(label = "scan_radar_transition")
        val rot by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "radar_rotation"
        )
        val pulse by transition.animateFloat(
            initialValue = 0.28f,
            targetValue = 0.96f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "radar_pulse"
        )
        sweepAngle = rot
        pulseFactor = pulse
    } else {
        sweepAngle = 45f
        pulseFactor = 0.60f
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = (minOf(size.width, size.height) / 2f) - 2.dp.toPx()
            if (radius <= 4f) return@Canvas
            val center = Offset(size.width / 2f, size.height / 2f)
            val ringStroke = 1.25.dp.toPx()

            // Outer ambient glow disc
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = 0.22f), Color.Transparent),
                    center = center,
                    radius = radius * 1.15f
                ),
                radius = radius * 1.15f,
                center = center
            )

            // Concentric frosted radar rings
            listOf(1.0f, 0.68f, 0.36f).forEach { scale ->
                drawCircle(
                    color = accentColor.copy(alpha = if (scale == 1f) 0.42f else 0.22f),
                    radius = radius * scale,
                    center = center,
                    style = Stroke(width = ringStroke)
                )
            }

            // Expanding pulse ring while animated
            if (animate) {
                val pulseRadius = radius * pulseFactor
                val pulseAlpha = (1f - pulseFactor) * 0.48f
                drawCircle(
                    color = accentColor.copy(alpha = pulseAlpha.coerceIn(0f, 0.5f)),
                    radius = pulseRadius,
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }

            // Sweep cone gradient
            rotate(degrees = sweepAngle, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to Color.Transparent,
                        0.72f to Color.Transparent,
                        0.96f to accentColor.copy(alpha = 0.48f),
                        1.0f to accentColor.copy(alpha = 0.78f),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = true,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f)
                )
                drawLine(
                    color = accentColor.copy(alpha = 0.90f),
                    start = center,
                    end = Offset(center.x + radius, center.y),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Optional outer determinate progress arc
            if (progressFraction != null) {
                val clamped = progressFraction.coerceIn(0f, 1f)
                if (clamped > 0.01f) {
                    drawArc(
                        color = accentColor,
                        startAngle = -90f,
                        sweepAngle = 360f * clamped,
                        useCenter = false,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f),
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Center beacon dot
            drawCircle(
                color = accentColor,
                radius = 3.2.dp.toPx(),
                center = center
            )
        }
    }
}
