package com.example.ui.components

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import com.example.core.Formatters
import com.example.data.db.ScanSessionEntity
import com.example.data.repository.HomeStats
import com.example.domain.usecase.ComputeHealthScoreUseCase
import com.example.domain.usecase.HealthBreakdown
import com.example.domain.usecase.HealthFactor
import com.example.domain.usecase.HealthFactorSeverity
import com.example.domain.usecase.HealthGrade
import com.example.ui.nav.Route
import com.example.ui.theme.CatImage
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalIsPowerSaveMode
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Motion
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning

@Composable
fun HealthScoreCard(
    stats: HomeStats?,
    history: List<ScanSessionEntity>,
    onNavigateRoute: (Route) -> Unit,
    onExploreStorage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val breakdown: HealthBreakdown = remember(stats, history) {
        ComputeHealthScoreUseCase().compute(stats, history)
    }
    val gradeColor = when (breakdown.grade) {
        HealthGrade.OPTIMAL -> Success
        HealthGrade.HEALTHY -> CatImage
        HealthGrade.NEEDS_CLEAN -> Warning
        HealthGrade.LOW_SPACE -> Danger
    }

    var expanded by rememberSaveable { mutableStateOf(false) }
    val skipAnim = LocalReduceMotion.current || LocalIsPowerSaveMode.current
    var hasAppeared by remember { mutableStateOf(skipAnim) }
    LaunchedEffect(skipAnim) { hasAppeared = true }
    val animScore by animateFloatAsState(
        targetValue = if (hasAppeared) breakdown.score / 100f else 0f,
        animationSpec = if (skipAnim) tween(0) else tween(850, easing = Motion.Emphasized),
        label = "health_score_arc"
    )
    val animDisplayScore by animateIntAsState(
        targetValue = if (hasAppeared) breakdown.score else 0,
        animationSpec = if (skipAnim) tween(0) else tween(850, easing = Motion.Emphasized),
        label = "health_score_num"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    SafaiCard(
        modifier = modifier
            .animateContentSize()
            .testTag("health_score_card")
    ) {
        // Header row (clickable to expand/collapse)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                .clickable { expanded = !expanded }
                .padding(vertical = 2.dp)
                .testTag("health_score_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier.size(60.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val radius = size.minDimension / 2f
                        val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                        val glowStroke = Stroke(width = 8.5.dp.toPx(), cap = StrokeCap.Round)

                        // Subtle 16-tick inner radial dial marks (clearly inside the ring, clear of center text)
                        val outerTick = radius - 4.8.dp.toPx()
                        val innerTick = radius - 6.5.dp.toPx()
                        for (i in 0 until 16) {
                            val angleRad = (i * 22.5 - 90.0) * (PI / 180.0)
                            val cosA = cos(angleRad).toFloat()
                            val sinA = sin(angleRad).toFloat()
                            drawLine(
                                color = trackColor.copy(alpha = 0.72f),
                                start = Offset(center.x + innerTick * cosA, center.y + innerTick * sinA),
                                end = Offset(center.x + outerTick * cosA, center.y + outerTick * sinA),
                                strokeWidth = 1.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }

                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = stroke
                        )
                        if (animScore > 0.005f) {
                            val sweep = 360f * animScore
                            // Soft radial halo behind active score arc
                            drawArc(
                                color = gradeColor.copy(alpha = 0.22f),
                                startAngle = -90f,
                                sweepAngle = sweep,
                                useCenter = false,
                                style = glowStroke
                            )
                            drawArc(
                                color = gradeColor,
                                startAngle = -90f,
                                sweepAngle = sweep,
                                useCenter = false,
                                style = stroke
                            )
                            if (animScore > 0.02f) {
                                val tipAngleRad = (-90.0 + sweep) * (PI / 180.0)
                                val tip = Offset(
                                    center.x + radius * cos(tipAngleRad).toFloat(),
                                    center.y + radius * sin(tipAngleRad).toFloat()
                                )
                                drawCircle(
                                    color = gradeColor.copy(alpha = 0.36f),
                                    radius = 5.5.dp.toPx(),
                                    center = tip
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.92f),
                                    radius = 2.2.dp.toPx(),
                                    center = tip
                                )
                            }
                        }
                    }
                    Text(
                        text = "$animDisplayScore",
                        style = MonoMetricStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HealthAndSafety,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.w22_storage_health_aa70f),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${Formatters.formatBytes(breakdown.freeBytes)} free · ${breakdown.usedPercent}% used",
                        style = MonoMetricStyle.copy(fontSize = 11.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                SafetyBadgeChip(
                    text = breakdown.grade.label,
                    icon = Icons.Rounded.HealthAndSafety,
                    tint = gradeColor
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Hide health breakdown" else "Show health breakdown",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Storage Health Trend Sparkline across scans
        val trendSessions = remember(history) {
            history.filter { it.healthScore != null }
                .sortedBy { it.startedAt }
                .takeLast(12)
        }
        if (trendSessions.size >= 2) {
            Spacer(Modifier.height(Spacing.sm))
            HealthTrendSparklineSection(
                sessions = trendSessions,
                accentColor = gradeColor
            )
        }

        // Expandable factors list
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                breakdown.factors.forEach { factor ->
                    HealthFactorRow(
                        factor = factor,
                        onClick = factor.targetRoute?.let { route -> { onNavigateRoute(route) } }
                    )
                }
            }
        }

        Spacer(Modifier.height(Spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            if (breakdown.topIssueLabel != null && breakdown.topIssueRoute != null) {
                Button(
                    onClick = { onNavigateRoute(breakdown.topIssueRoute) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("health_fix_top_issue_btn")
                ) {
                    Text(
                        text = breakdown.topIssueLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }

            OutlinedButton(
                onClick = onExploreStorage,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .then(if (breakdown.topIssueLabel == null) Modifier.fillMaxWidth() else Modifier)
                    .heightIn(min = 48.dp)
                    .testTag("health_explore_storage_btn")
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (breakdown.topIssueLabel == null) "Explore Storage" else "Explorer",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HealthFactorRow(
    factor: HealthFactor,
    onClick: (() -> Unit)?
) {
    val (tint, icon) = when (factor.severity) {
        HealthFactorSeverity.GOOD -> Success to Icons.Rounded.CheckCircle
        HealthFactorSeverity.INFO -> MaterialTheme.colorScheme.primary to Icons.Rounded.Info
        HealthFactorSeverity.WARN -> Warning to Icons.Rounded.WarningAmber
        HealthFactorSeverity.CRITICAL -> Danger to Icons.Rounded.WarningAmber
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = factor.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = factor.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (factor.penaltyPoints > 0) {
                Text(
                    text = "-${factor.penaltyPoints} pts",
                    style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = tint
                )
            } else {
                Text(
                    text = stringResource(R.string.w22_ok_e0aa0),
                    style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = Success
                )
            }
        }
    }
}

@Composable
private fun HealthTrendSparklineSection(
    sessions: List<ScanSessionEntity>,
    accentColor: Color
) {
    var selectedIdx by remember(sessions) { mutableStateOf(sessions.lastIndex) }
    val firstScore = sessions.first().healthScore ?: 0
    val latestScore = sessions.last().healthScore ?: 0
    val delta = latestScore - firstScore
    val deltaColor = when {
        delta > 0 -> Success
        delta < 0 -> Danger
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val deltaText = when {
        delta > 0 -> "+$delta pts"
        delta < 0 -> "$delta pts"
        else -> "Steady"
    }
    val inspected = sessions.getOrNull(selectedIdx) ?: sessions.last()
    val dotCenterTint = MaterialTheme.colorScheme.surfaceContainer
    val normalizedPoints = remember(sessions) {
        val scores = sessions.map { (it.healthScore ?: 0).coerceIn(0, 100) }
        val minScore = (scores.minOrNull() ?: 0).coerceAtMost(85)
        val maxScore = (scores.maxOrNull() ?: 100).coerceAtLeast(minScore + 10)
        val range = (maxScore - minScore).toFloat()
        scores.mapIndexed { idx, score ->
            val normX = if (scores.size == 1) 0.5f else idx.toFloat() / (scores.size - 1)
            val normY = ((score - minScore).toFloat() / range).coerceIn(0f, 1f)
            normX to normY
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Health Trend (${sessions.size} scans)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    color = deltaColor.copy(alpha = 0.14f),
                    modifier = Modifier.testTag("health_delta_badge")
                ) {
                    Text(
                        text = deltaText,
                        style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = deltaColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .pointerInput(sessions) {
                        detectTapGestures { offset ->
                            if (sessions.size > 1 && size.width > 0) {
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                selectedIdx = (frac * (sessions.size - 1)).roundToInt().coerceIn(0, sessions.lastIndex)
                            }
                        }
                    }
                    .testTag("health_sparkline_canvas")
            ) {
                val padX = 8.dp.toPx()
                val padY = 8.dp.toPx()
                val plotW = (size.width - padX * 2f).coerceAtLeast(1f)
                val plotH = (size.height - padY * 2f).coerceAtLeast(1f)
                val points = normalizedPoints.map { (normX, normY) ->
                    Offset(
                        x = padX + normX * plotW,
                        y = padY + plotH * (1f - normY)
                    )
                }

                if (points.size >= 2) {
                    val linePath = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        for (i in 1 until points.size) {
                            val prev = points[i - 1]
                            val curr = points[i]
                            val midX = (prev.x + curr.x) / 2f
                            cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                        }
                    }
                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(points.last().x, padY + plotH)
                        lineTo(points.first().x, padY + plotH)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(accentColor.copy(alpha = 0.28f), accentColor.copy(alpha = 0.02f)),
                            startY = padY,
                            endY = padY + plotH
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = accentColor,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                points.forEachIndexed { idx, pt ->
                    val isSelected = idx == selectedIdx
                    if (isSelected) {
                        drawCircle(
                            color = accentColor.copy(alpha = 0.24f),
                            radius = 8.5.dp.toPx(),
                            center = pt
                        )
                    }
                    drawCircle(
                        color = if (isSelected) accentColor else accentColor.copy(alpha = 0.7f),
                        radius = if (isSelected) 5.dp.toPx() else 3.dp.toPx(),
                        center = pt
                    )
                    if (isSelected) {
                        drawCircle(
                            color = dotCenterTint,
                            radius = 2.2.dp.toPx(),
                            center = pt
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Formatters.formatDate(inspected.startedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val freeSnippet = inspected.freeBytesSnapshot?.let { " · ${Formatters.formatBytes(it)} free" } ?: ""
                Text(
                    text = "Score ${inspected.healthScore ?: 0}$freeSnippet",
                    style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

