package com.example.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.settings.CornerStylePreset
import com.example.data.settings.GlassSurfacePreset
import com.example.data.settings.LightSurfaceStyle

enum class GlassSurfaceLevel {
    /** Top bars, bottom navigation bars, navigation rails, drawers. */
    Chrome,
    /** Standard frosted dashboard & tool cards. */
    Card,
    /** Tonal frosted secondary cards without pill-shaped corner distortion. */
    TonalCard,
    /** Segmented pills, chips, badges, search pills. */
    Pill,
    /** Modal bottom sheets & dialogs. */
    Sheet,
    /** Recessed inset containers inside cards. */
    Recessed
}

data class GlassStyleSpec(
    val containerColor: Color,
    val borderColor: Color,
    val specularTopColor: Color,
    val specularBottomColor: Color,
    val borderWidth: Dp,
    val blurRadius: Dp,
    val useBlur: Boolean,
    val shadowElevation: Dp,
    val cornerRadius: Dp
)

object GlassTokens {
    val ChromeBlurRadius: Dp = 22.dp
    val OverlayBlurRadius: Dp = 26.dp
    val ChromeCornerRadius: Dp = 32.dp
    val CardCornerRadius: Dp = 26.dp
    val PillCornerRadius: Dp = 999.dp
    val SheetCornerRadius: Dp = 32.dp
    val RecessedCornerRadius: Dp = 20.dp

    @Composable
    @ReadOnlyComposable
    fun resolveStyle(
        level: GlassSurfaceLevel,
        allowBlur: Boolean = false,
        tintOverride: Color? = null
    ): GlassStyleSpec {
        val isDark = LocalIsDarkTheme.current
        val lightStyle = LocalLightSurfaceStyle.current
        val glassPreset = LocalGlassSurfacePreset.current
        val cornerPreset = LocalCornerStylePreset.current
        val highContrast = LocalHighContrast.current
        val reduceMotion = LocalReduceMotion.current
        val reduceTransparency = LocalReduceTransparency.current
        val isPowerSave = LocalIsPowerSaveMode.current
        val scheme = MaterialTheme.colorScheme

        val opaqueFallback = highContrast || reduceTransparency || glassPreset == GlassSurfacePreset.SOLID
        val blurEnabled = allowBlur &&
            glassPreset.allowBlur &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !opaqueFallback &&
            !reduceMotion &&
            !isPowerSave

        val baseSurface = tintOverride ?: when (level) {
            GlassSurfaceLevel.Chrome -> scheme.surfaceContainerLow
            GlassSurfaceLevel.Card -> scheme.surfaceContainer
            GlassSurfaceLevel.TonalCard -> scheme.surfaceContainerHigh
            GlassSurfaceLevel.Pill -> scheme.surfaceContainerHigh
            GlassSurfaceLevel.Sheet -> scheme.surfaceContainerLow
            GlassSurfaceLevel.Recessed -> scheme.surfaceContainerHighest
        }

        val baseAlpha = when {
            opaqueFallback -> 0.98f
            level == GlassSurfaceLevel.Chrome -> if (isDark) 0.74f else if (lightStyle == LightSurfaceStyle.WARM_PAPER) 0.84f else 0.78f
            level == GlassSurfaceLevel.Sheet -> if (isDark) 0.90f else 0.92f
            level == GlassSurfaceLevel.Card -> if (isDark) 0.72f else if (lightStyle == LightSurfaceStyle.WARM_PAPER) 0.86f else 0.80f
            level == GlassSurfaceLevel.TonalCard -> if (isDark) 0.78f else if (lightStyle == LightSurfaceStyle.WARM_PAPER) 0.90f else 0.84f
            level == GlassSurfaceLevel.Pill -> if (isDark) 0.78f else 0.84f
            else -> if (isDark) 0.66f else 0.76f
        }
        val tintLevel = LocalGlassTintLevel.current
        val borderPreset = LocalCardBorderStyle.current
        val opacityScale = LocalGlassOpacityScale.current
        val blurScale = LocalGlassBlurScale.current
        val cornerOverrideDp = LocalCornerRadiusOverrideDp.current
        val elevationScale = LocalElevationScale.current
        val alpha = if (opaqueFallback) baseAlpha else {
            val blended = baseAlpha * (0.75f + opacityScale * 0.4f)
            (blended + glassPreset.alphaDelta + tintLevel.tintAlphaBoost * 0.4f).coerceIn(0.45f, 0.99f)
        }

        val borderWidth = if (highContrast) 1.5.dp else borderPreset.strokeWidthDp.dp
        val borderColor = when {
            highContrast -> scheme.outline
            borderPreset == com.example.data.settings.CardBorderStyle.NONE -> Color.Transparent
            else -> scheme.outlineVariant.copy(
                alpha = ((if (isDark) 0.68f else 0.74f) * borderPreset.alphaMultiplier).coerceIn(0f, 1f)
            )
        }

        val specularTop = when {
            highContrast -> scheme.outline
            isDark -> Color.White.copy(alpha = if (level == GlassSurfaceLevel.Chrome || level == GlassSurfaceLevel.Sheet) 0.28f else 0.17f)
            else -> Color.White.copy(alpha = 0.94f)
        }

        val specularBottom = when {
            highContrast -> scheme.outline.copy(alpha = 0.7f)
            isDark -> scheme.primary.copy(alpha = 0.12f)
            else -> scheme.outlineVariant.copy(alpha = 0.42f)
        }

        val radiusScale = cornerPreset.radiusScale
        val cardRadius = (cornerOverrideDp * radiusScale).coerceIn(0f, 36f).dp
        val cornerRadius = when (level) {
            GlassSurfaceLevel.Chrome -> ((cornerOverrideDp + 6f) * radiusScale).coerceIn(0f, 40f).dp
            GlassSurfaceLevel.Card, GlassSurfaceLevel.TonalCard -> cardRadius
            GlassSurfaceLevel.Pill -> PillCornerRadius
            GlassSurfaceLevel.Sheet -> ((cornerOverrideDp + 6f) * radiusScale).coerceIn(0f, 40f).dp
            GlassSurfaceLevel.Recessed -> ((cornerOverrideDp - 6f).coerceAtLeast(0f) * radiusScale).coerceIn(0f, 28f).dp
        }

        val blurRadius = when {
            level == GlassSurfaceLevel.Sheet -> (OverlayBlurRadius.value * blurScale).coerceIn(0f, 40f).dp
            level == GlassSurfaceLevel.Chrome -> (ChromeBlurRadius.value * blurScale).coerceIn(0f, 36f).dp
            else -> 0.dp
        }

        val elevation = when {
            highContrast -> 0.dp
            level == GlassSurfaceLevel.Chrome -> (2f * elevationScale).coerceIn(0f, 12f).dp
            level == GlassSurfaceLevel.Sheet -> (8f * elevationScale).coerceIn(0f, 20f).dp
            else -> (0.5f * elevationScale).coerceIn(0f, 8f).dp
        }

        return GlassStyleSpec(
            containerColor = baseSurface.copy(alpha = alpha),
            borderColor = borderColor,
            specularTopColor = specularTop,
            specularBottomColor = specularBottom,
            borderWidth = borderWidth,
            blurRadius = blurRadius,
            useBlur = blurEnabled,
            shadowElevation = elevation,
            cornerRadius = cornerRadius
        )
    }
}

/**
 * Applies Android 12+ hardware RenderEffect blur to a dedicated backdrop layer ONLY.
 * Never attach this modifier to containers holding foreground text or scrolling list items.
 */
fun Modifier.glassBackdropBlur(enabled: Boolean, radius: Dp): Modifier = composed {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S || radius <= 0.dp) {
        return@composed this
    }
    val radiusPx = with(LocalDensity.current) { radius.toPx() }.coerceAtLeast(1f)
    graphicsLayer {
        renderEffect = android.graphics.RenderEffect.createBlurEffect(
            radiusPx,
            radiusPx,
            android.graphics.Shader.TileMode.CLAMP
        ).asComposeRenderEffect()
        clip = true
    }
}

/**
 * Draws an Apple Glass subtle vertical specular rim highlight inside the container bounds.
 */
fun Modifier.glassSpecularRim(
    cornerRadius: Dp,
    topColor: Color,
    bottomColor: Color,
    strokeWidth: Dp = 1.dp,
    topSheenAlpha: Float = 0.11f
): Modifier = drawWithContent {
    drawContent()
    val strokePx = strokeWidth.toPx()
    val halfStroke = strokePx / 2f
    val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
    if (topSheenAlpha > 0f && size.height > 8f) {
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    topColor.copy(alpha = (topColor.alpha * topSheenAlpha).coerceIn(0f, 0.28f)),
                    Color.Transparent
                ),
                startY = 0f,
                endY = (size.height * 0.34f).coerceAtLeast(1f)
            ),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = CornerRadius(radiusPx, radiusPx)
        )
    }
    // Outer optical rim stroke catching upper light and warm lower bounce
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(topColor, Color.Transparent, bottomColor),
            startY = 0f,
            endY = size.height
        ),
        topLeft = Offset(halfStroke, halfStroke),
        size = androidx.compose.ui.geometry.Size(
            (size.width - strokePx).coerceAtLeast(0f),
            (size.height - strokePx).coerceAtLeast(0f)
        ),
        cornerRadius = CornerRadius(radiusPx, radiusPx),
        style = Stroke(width = strokePx)
    )
    // Delicate inner caustic glint line along upper edge on larger glass cards
    if (size.width > 64f && size.height > 44f) {
        val insetX = (radiusPx * 0.65f).coerceAtLeast(strokePx * 2f)
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    topColor.copy(alpha = (topColor.alpha * 0.55f).coerceIn(0f, 0.5f)),
                    Color.Transparent
                ),
                startX = insetX,
                endX = (size.width - insetX).coerceAtLeast(insetX + 1f)
            ),
            start = Offset(insetX, strokePx * 1.4f),
            end = Offset((size.width - insetX).coerceAtLeast(insetX + 1f), strokePx * 1.4f),
            strokeWidth = (strokePx * 0.75f).coerceAtLeast(0.75f)
        )
    }
}

/**
 * Draws an ultra-soft static ambient glow behind translucent Liquid Glass surfaces.
 * Automatically flattens to the solid base background in High Contrast or Power Save modes.
 */
@Composable
fun Modifier.liquidAmbientBackdrop(): Modifier {
    val isDark = LocalIsDarkTheme.current
    val highContrast = LocalHighContrast.current
    val isPowerSave = LocalIsPowerSaveMode.current
    val palette = LocalAccentPalette.current
    val bgStyle = LocalAmbientBackgroundStyle.current
    val tintLevel = LocalGlassTintLevel.current
    val scheme = MaterialTheme.colorScheme
    val baseBg = scheme.background

    if (highContrast || isPowerSave || bgStyle == com.example.data.settings.AmbientBackgroundStyle.SOLID_CLEAN) {
        return this.drawBehind { drawRect(baseBg) }
    }

    val mult = tintLevel.glowMultiplier
    val topGlow = when {
        palette == com.example.data.settings.AccentPalette.HONEY && isDark -> HoneySoft.copy(alpha = (0.15f * mult).coerceIn(0f, 0.4f))
        palette == com.example.data.settings.AccentPalette.HONEY -> Color(0xFFF6D97A).copy(alpha = (0.25f * mult).coerceIn(0f, 0.55f))
        isDark -> scheme.primary.copy(alpha = (0.13f * mult).coerceIn(0f, 0.4f))
        else -> scheme.primaryContainer.copy(alpha = (0.45f * mult).coerceIn(0f, 0.7f))
    }
    val midGlow = when {
        palette == com.example.data.settings.AccentPalette.HONEY && isDark -> Color(0xFF8C7341).copy(alpha = (0.11f * mult).coerceIn(0f, 0.35f))
        palette == com.example.data.settings.AccentPalette.HONEY -> Color(0xFFEDE2C7).copy(alpha = (0.26f * mult).coerceIn(0f, 0.55f))
        isDark -> scheme.secondary.copy(alpha = (0.09f * mult).coerceIn(0f, 0.32f))
        else -> scheme.surfaceContainerHigh.copy(alpha = (0.48f * mult).coerceIn(0f, 0.7f))
    }
    val bottomGlow = when {
        palette == com.example.data.settings.AccentPalette.HONEY && isDark -> HoneySoft.copy(alpha = (0.10f * mult).coerceIn(0f, 0.3f))
        palette == com.example.data.settings.AccentPalette.HONEY -> Color(0xFFF8E4A2).copy(alpha = (0.20f * mult).coerceIn(0f, 0.45f))
        isDark -> scheme.primary.copy(alpha = (0.08f * mult).coerceIn(0f, 0.28f))
        else -> scheme.primaryContainer.copy(alpha = (0.32f * mult).coerceIn(0f, 0.6f))
    }
    val gridColor = scheme.outlineVariant.copy(alpha = if (isDark) 0.14f else 0.22f)
    val grainColor = if (isDark) Color.White.copy(alpha = 0.032f) else Color.Black.copy(alpha = 0.025f)

    return this.drawBehind {
        drawRect(baseBg)
        val maxDim = maxOf(size.width, size.height).coerceAtLeast(1f)
        when (bgStyle) {
            com.example.data.settings.AmbientBackgroundStyle.AURORA_MESH -> {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(scheme.primary.copy(alpha = (0.20f * mult).coerceIn(0f, 0.42f)), Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.12f),
                        radius = maxDim * 0.58f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(scheme.secondary.copy(alpha = (0.18f * mult).coerceIn(0f, 0.40f)), Color.Transparent),
                        center = Offset(size.width * 0.90f, size.height * 0.36f),
                        radius = maxDim * 0.62f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(scheme.tertiary.copy(alpha = (0.14f * mult).coerceIn(0f, 0.35f)), Color.Transparent),
                        center = Offset(size.width * 0.45f, size.height * 0.90f),
                        radius = maxDim * 0.55f
                    )
                )
            }
            com.example.data.settings.AmbientBackgroundStyle.SUBTLE_GRID -> {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(topGlow.copy(alpha = topGlow.alpha * 0.7f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.08f),
                        radius = maxDim * 0.6f
                    )
                )
                val step = 36.dp.toPx().coerceAtLeast(24f)
                var x = 0f
                while (x <= size.width) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += step
                }
                var y = 0f
                while (y <= size.height) {
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += step
                }
            }
            com.example.data.settings.AmbientBackgroundStyle.WARM_GRAIN -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(topGlow.copy(alpha = topGlow.alpha * 0.85f), baseBg, midGlow.copy(alpha = midGlow.alpha * 0.65f))
                    )
                )
                val dotSpacing = 26.dp.toPx().coerceAtLeast(18f)
                var gy = 10f
                var row = 0
                while (gy < size.height) {
                    var gx = if (row % 2 == 0) 8f else dotSpacing * 0.5f + 8f
                    while (gx < size.width) {
                        drawCircle(color = grainColor, radius = 1.4f, center = Offset(gx, gy))
                        gx += dotSpacing
                    }
                    gy += dotSpacing
                    row++
                }
            }
            else -> {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(topGlow, Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.06f),
                        radius = maxDim * 0.68f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(midGlow, Color.Transparent),
                        center = Offset(size.width * 0.08f, size.height * 0.44f),
                        radius = maxDim * 0.62f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(bottomGlow, Color.Transparent),
                        center = Offset(size.width * 0.50f, size.height * 0.96f),
                        radius = maxDim * 0.52f
                    )
                )
            }
        }
    }
}
