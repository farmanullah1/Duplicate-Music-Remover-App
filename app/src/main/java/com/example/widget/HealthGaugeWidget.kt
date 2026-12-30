package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.R
import com.example.core.Formatters
import com.example.domain.usecase.ComputeHealthScoreUseCase
import com.example.domain.usecase.HealthGrade
import com.example.ui.theme.GlassTokens

/**
 * Compact 2x2 Honey Liquid Glass Storage Health Gauge widget.
 * Draws a crisp circular score ring bitmap because Glance does not support
 * native Compose Canvas arcs, paired with live free space and Smart Clean CTA.
 */
class HealthGaugeWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val stats = runCatching { WidgetData.stats(context) }.getOrNull()
        val theme = resolveWidgetColors(context)
        val breakdown = ComputeHealthScoreUseCase().compute(stats, emptyList())
        val gaugeColorArgb = when (breakdown.grade) {
            HealthGrade.OPTIMAL -> 0xFF2E9E5B.toInt()
            HealthGrade.HEALTHY -> if (theme.isDark) 0xFFF1CA62.toInt() else 0xFFB88400.toInt()
            HealthGrade.NEEDS_CLEAN -> 0xFFD9820B.toInt()
            HealthGrade.LOW_SPACE -> 0xFFD14343.toInt()
        }
        val trackColorArgb = if (theme.isDark) 0x33FFFFFF else 0x26685F52
        val textColorArgb = if (theme.isDark) 0xFFF7F5F0.toInt() else 0xFF1D1B16.toInt()
        val gaugeBitmap = renderHealthGaugeBitmap(
            score = breakdown.score,
            arcColor = gaugeColorArgb,
            trackColor = trackColorArgb,
            textColor = textColorArgb,
            sizePx = 220
        )

        provideContent {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(ImageProvider(if (theme.isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light))
                    .cornerRadius(GlassTokens.CardCornerRadius)
                    .padding(12.dp)
                    .clickable(openApp(context, "smart_clean")),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Image(
                        provider = ImageProvider(gaugeBitmap),
                        contentDescription = context.getString(R.string.widget_health_gauge_cd, breakdown.score),
                        modifier = GlanceModifier.size(72.dp)
                    )
                }
                Spacer(GlanceModifier.height(6.dp))
                Text(
                    text = breakdown.grade.label,
                    style = TextStyle(
                        color = theme.highlight,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                if (stats != null && stats.freeBytes > 0L) {
                    Text(
                        text = context.getString(R.string.widget_free, Formatters.formatBytes(stats.freeBytes)),
                        style = TextStyle(
                            color = theme.onSurfaceVariant,
                            fontSize = 10.sp
                        ),
                        maxLines = 1
                    )
                }
                Spacer(GlanceModifier.height(6.dp))
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(theme.primary)
                        .cornerRadius(20.dp)
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = context.getString(R.string.widget_action_clean),
                        style = TextStyle(
                            color = theme.onPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

class HealthGaugeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HealthGaugeWidget()
}

internal fun renderHealthGaugeBitmap(
    score: Int,
    arcColor: Int,
    trackColor: Int,
    textColor: Int,
    sizePx: Int = 220
): Bitmap {
    val safeSize = sizePx.coerceAtLeast(64)
    val clamped = score.coerceIn(0, 100)
    val bitmap = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val stroke = safeSize * 0.11f
    val inset = stroke * 0.7f
    val rect = RectF(inset, inset, safeSize - inset, safeSize - inset)

    val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        color = trackColor
    }
    canvas.drawArc(rect, 135f, 270f, false, trackPaint)

    if (clamped > 0) {
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = arcColor
        }
        val sweep = (clamped / 100f) * 270f
        canvas.drawArc(rect, 135f, sweep, false, arcPaint)
    }

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        textAlign = Paint.Align.CENTER
        textSize = safeSize * 0.30f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val textY = (safeSize / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
    canvas.drawText(clamped.toString(), safeSize / 2f, textY, textPaint)

    return bitmap
}
