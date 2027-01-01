package com.example.ui.audit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.Formatters
import com.example.data.quality.OcrIndexProgress
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassProgressIndicator
import com.example.ui.components.QuickFilterOption
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.components.UnifiedFilterBar
import com.example.ui.theme.GlassSurfaceLevel
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Danger
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Motion
import com.example.ui.theme.SafaiHaptics
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun SwipeableAuditCardStack(
    top: AuditCandidate,
    next: AuditCandidate?,
    haptics: SafaiHaptics,
    onSwipeDecision: (SwipeDecision) -> Unit,
    onPreviewCandidate: (AuditCandidate) -> Unit
) {
    val reduce = LocalReduceMotion.current
    val swipeMapping = com.example.ui.theme.LocalSwipeDirectionMapping.current
    val swipeUpVault = com.example.ui.theme.LocalSwipeUpVaultEnabled.current
    val playSound = com.example.ui.theme.rememberSafaiSound()
    val inverted = swipeMapping == com.example.data.settings.SwipeDirectionMapping.INVERTED
    val rightDecision = if (inverted) SwipeDecision.TRASH else SwipeDecision.KEEP
    val leftDecision = if (inverted) SwipeDecision.KEEP else SwipeDecision.TRASH
    val scope = rememberCoroutineScope()

    if (next != null) {
        AuditCardView(
            candidate = next,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .graphicsLayer {
                    scaleX = 0.94f
                    scaleY = 0.94f
                    translationY = 22f
                }
                .alpha(0.65f)
        )
    }

    key(top.file.path) {
        val offsetX = remember { Animatable(0f) }
        val offsetY = remember { Animatable(0f) }
        var snappedSide by remember { mutableStateOf<SwipeDecision?>(null) }

        val dragThresholdX = 240f
        val dragThresholdY = -200f

        val triggerSwipe: (SwipeDecision) -> Unit = { decision ->
            scope.launch {
                if (!reduce) {
                    val rightX = 900f
                    val leftX = -900f
                    when (decision) {
                        SwipeDecision.KEEP -> offsetX.animateTo(if (inverted) leftX else rightX, tween(200))
                        SwipeDecision.TRASH -> offsetX.animateTo(if (inverted) rightX else leftX, tween(200))
                        SwipeDecision.VAULT -> offsetY.animateTo(-900f, tween(200))
                    }
                }
                if (decision == SwipeDecision.TRASH) {
                    haptics.warning()
                    playSound(false)
                } else {
                    haptics.confirm()
                    playSound(true)
                }
                onSwipeDecision(decision)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                .graphicsLayer { rotationZ = (offsetX.value / 28f).coerceIn(-16f, 16f) }
                .pointerInput(top.file.path, inverted, swipeUpVault) {
                    detectDragGestures(
                        onDragEnd = {
                            val x = offsetX.value
                            val y = offsetY.value
                            when {
                                x > dragThresholdX -> triggerSwipe(rightDecision)
                                x < -dragThresholdX -> triggerSwipe(leftDecision)
                                swipeUpVault && y < dragThresholdY -> triggerSwipe(SwipeDecision.VAULT)
                                else -> scope.launch {
                                    offsetX.animateTo(0f, Motion.springBouncy())
                                    offsetY.animateTo(0f, Motion.springBouncy())
                                    snappedSide = null
                                }
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                val nx = offsetX.value + dragAmount.x
                                val ny = offsetY.value + dragAmount.y
                                offsetX.snapTo(nx)
                                offsetY.snapTo(ny)
                                val candidateSide = when {
                                    nx > dragThresholdX -> rightDecision
                                    nx < -dragThresholdX -> leftDecision
                                    swipeUpVault && ny < dragThresholdY -> SwipeDecision.VAULT
                                    else -> null
                                }
                                if (candidateSide != null && candidateSide != snappedSide) {
                                    haptics.snap()
                                }
                                snappedSide = candidateSide
                            }
                        }
                    )
                }
                .clickable { onPreviewCandidate(top) }
                .testTag("photo_audit_active_card")
        ) {
            AuditCardView(candidate = top, modifier = Modifier.fillMaxSize())

            val rightAlpha = (offsetX.value / dragThresholdX).coerceIn(0f, 1f)
            val leftAlpha = (-offsetX.value / dragThresholdX).coerceIn(0f, 1f)
            val vaultAlpha = (-offsetY.value / abs(dragThresholdY)).coerceIn(0f, 1f)

            val semantic = com.example.ui.theme.LocalSemanticColors.current
            if (rightAlpha > 0.1f) {
                SwipeStampBadge(
                    label = if (inverted) "TRASH" else "KEEP",
                    color = if (inverted) semantic.trash else semantic.keep,
                    modifier = Modifier.align(Alignment.TopStart).padding(Spacing.lg).alpha(rightAlpha)
                )
            }
            if (leftAlpha > 0.1f) {
                SwipeStampBadge(
                    label = if (inverted) "KEEP" else "TRASH",
                    color = if (inverted) semantic.keep else semantic.trash,
                    modifier = Modifier.align(Alignment.TopEnd).padding(Spacing.lg).alpha(leftAlpha)
                )
            }
            if (swipeUpVault && vaultAlpha > 0.15f && rightAlpha < 0.4f && leftAlpha < 0.4f) {
                SwipeStampBadge(
                    label = "PRIVATE VAULT",
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 100.dp).alpha(vaultAlpha)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AuditCardView(
    candidate: AuditCandidate,
    modifier: Modifier = Modifier
) {
    val semantic = com.example.ui.theme.LocalSemanticColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 6.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = candidate.file.uri ?: candidate.file.path,
                contentDescription = candidate.file.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))))
                    .padding(Spacing.md)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val isCorrupt = candidate.corruptReason != null
                    val isRisk = isCorrupt || candidate.isReceiptOrDoc ||
                        candidate.quality?.isBlurry == true ||
                        candidate.quality?.isDark == true ||
                        candidate.isOldScreenshot
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SafetyBadgeChip(
                            text = candidate.issueTag,
                            icon = when {
                                isCorrupt -> Icons.Rounded.BrokenImage
                                candidate.isReceiptOrDoc -> Icons.AutoMirrored.Rounded.ReceiptLong
                                isRisk -> Icons.Rounded.AutoFixHigh
                                else -> Icons.Rounded.Verified
                            },
                            tint = when {
                                isCorrupt -> semantic.trash
                                isRisk -> semantic.warning
                                else -> semantic.keep
                            }
                        )
                        if (candidate.ocrTags.isNotEmpty()) {
                            SafetyBadgeChip(
                                text = "OCR · ${candidate.ocrTags.first()}",
                                icon = Icons.Rounded.DocumentScanner,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (!candidate.ocrText.isNullOrBlank()) {
                        Text(
                            text = candidate.ocrText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = candidate.file.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = Formatters.formatBytes(candidate.file.sizeBytes),
                            style = MonoMetricStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = "${candidate.ageDays}d old · Sharpness ${candidate.quality?.sharpnessScore ?: 0}%",
                            style = MonoMetricStyle.copy(fontSize = 12.sp),
                            color = Color.White.copy(alpha = 0.82f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeStampBadge(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.22f),
        border = BorderStroke(2.dp, color)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = color,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

@Composable
internal fun PhotoAuditFilterAndStageBar(
    filter: AuditFilter,
    deckCount: Int,
    indexedOcrCount: Int = 0,
    ocrProgress: OcrIndexProgress? = null,
    showOcrSearch: Boolean = false,
    ocrSearchQuery: String = "",
    onOcrSearchChange: (String) -> Unit = {},
    onOcrFocusChanged: (Boolean) -> Unit = {},
    burstClustersCount: Int = 0,
    burstReclaimableBytes: Long = 0L,
    onOpenBurstPicker: () -> Unit = {},
    onSelectFilter: (AuditFilter) -> Unit,
    onResetFilter: () -> Unit,
    onStageAllFlagged: () -> Unit
) {
    UnifiedFilterBar(
        options = AuditFilter.entries.map { QuickFilterOption(it, it.label) },
        selectedId = filter,
        onSelect = onSelectFilter,
        showReset = filter != AuditFilter.FLAGGED || ocrSearchQuery.isNotBlank(),
        onReset = onResetFilter
    )
    if (burstClustersCount > 0) {
        GlassCard(
            onClick = onOpenBurstPicker,
            level = GlassSurfaceLevel.Pill,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xs),
            modifier = Modifier
                .semantics(mergeDescendants = true) {}
                .testTag("audit_burst_banner")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BurstMode,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "$burstClustersCount camera burst group(s) · Save ${Formatters.formatBytes(burstReclaimableBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = stringResource(R.string.w22_pick_best_97dd3),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
        }
    }
    if (ocrProgress != null) {
        GlassProgressIndicator(
            progress = if (ocrProgress.totalPending > 0) {
                ocrProgress.indexedNow.toFloat() / ocrProgress.totalPending.toFloat()
            } else 0f,
            label = "Indexing offline OCR text…",
            metricText = "${ocrProgress.indexedNow}/${ocrProgress.totalPending}",
            height = 6.dp
        )
    }
    if (showOcrSearch) {
        OutlinedTextField(
            value = ocrSearchQuery,
            onValueChange = onOcrSearchChange,
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (ocrSearchQuery.isNotEmpty()) {
                    IconButton(onClick = { onOcrSearchChange("") }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            placeholder = {
                Text(
                    text = "Search receipts, OTPs, or screenshot text ($indexedOcrCount indexed)",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { onOcrFocusChanged(it.isFocused) }
                .testTag("audit_ocr_search_input")
        )
    }
    if (deckCount > 0) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$deckCount in ${filter.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onStageAllFlagged,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("audit_stage_flagged_btn")
            ) {
                Text(stringResource(R.string.photo_audit_stage_all_flagged), maxLines = 1)
            }
        }
    }
}
