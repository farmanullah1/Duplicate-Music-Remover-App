package com.example.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.Formatters
import com.example.core.StorageAccess
import com.example.ui.components.AnimatedCounterText
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassButtonTone
import com.example.ui.components.GlassProgressIndicator
import com.example.ui.components.IconBadge
import com.example.ui.components.PrimaryButton
import com.example.ui.components.ProgressRing
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.theme.CatImage
import com.example.ui.theme.GlassSurfaceLevel
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Gold400
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.glassSpecularRim

@Composable
internal fun OnboardingWelcomePage(onNext: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.xl, vertical = Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val context = LocalContext.current
                val density = LocalDensity.current
                val welcomeArtReq = remember(context, density.density) {
                    val px = with(density) { 84.dp.roundToPx().coerceAtLeast(128) }
                    ImageRequest.Builder(context)
                        .data(R.drawable.img_onboarding_welcome)
                        .size(px)
                        .crossfade(true)
                        .build()
                }
                ProgressRing(
                    progress = 0.78f,
                    segments = listOf(
                        0.34f to MaterialTheme.colorScheme.primary,
                        0.26f to CatImage,
                        0.18f to Gold400
                    ),
                    modifier = Modifier.size(116.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.size(84.dp)
                    ) {
                        val isInspection = LocalInspectionMode.current
                        AsyncImage(
                            model = welcomeArtReq,
                            contentDescription = stringResource(R.string.onboarding_icon_cd),
                            contentScale = ContentScale.Crop,
                            placeholder = if (isInspection) painterResource(R.drawable.img_onboarding_welcome) else null,
                            error = if (isInspection) painterResource(R.drawable.img_onboarding_welcome) else null,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = stringResource(R.string.onboarding_welcome_title),
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = stringResource(R.string.onboarding_welcome_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                BenefitRow(
                    icon = Icons.Rounded.ContentCopy,
                    title = stringResource(R.string.onboarding_benefit_dup_title),
                    desc = stringResource(R.string.onboarding_benefit_dup_desc)
                )
                BenefitRow(
                    icon = Icons.Rounded.DeleteOutline,
                    title = stringResource(R.string.onboarding_benefit_bin_title),
                    desc = stringResource(R.string.onboarding_benefit_bin_desc)
                )
                BenefitRow(
                    icon = Icons.Rounded.Lock,
                    title = stringResource(R.string.onboarding_benefit_vault_title),
                    desc = stringResource(R.string.onboarding_benefit_vault_desc)
                )
            }
        }

        Spacer(Modifier.height(Spacing.md))

        PrimaryButton(
            text = stringResource(R.string.onboarding_get_started),
            onClick = onNext,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_next_btn")
        )
    }
}

private data class DemoClutterCategory(
    val id: String,
    val title: String,
    val detail: String,
    val bytes: Long
)

@Composable
internal fun OnboardingInteractivePreviewPage(onNext: () -> Unit) {
    val cachesTitle = stringResource(R.string.onboarding_demo_caches_title)
    val cachesDesc = stringResource(R.string.onboarding_demo_caches_desc)
    val apksTitle = stringResource(R.string.onboarding_demo_apks_title)
    val apksDesc = stringResource(R.string.onboarding_demo_apks_desc)
    val burstsTitle = stringResource(R.string.onboarding_demo_bursts_title)
    val burstsDesc = stringResource(R.string.onboarding_demo_bursts_desc)
    val demoCategories = remember(cachesTitle, apksTitle, burstsTitle) {
        listOf(
            DemoClutterCategory("caches", cachesTitle, cachesDesc, 420_000_000L),
            DemoClutterCategory("apks", apksTitle, apksDesc, 680_000_000L),
            DemoClutterCategory("bursts", burstsTitle, burstsDesc, 540_000_000L)
        )
    }
    var selectedIds by remember { mutableStateOf(setOf("caches", "apks", "bursts")) }
    val estimatedBytes = demoCategories.filter { it.id in selectedIds }.sumOf { it.bytes }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.xl, vertical = Spacing.md)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(
                text = stringResource(R.string.onboarding_preview_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.onboarding_preview_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SafaiCard(
                tonal = true,
                modifier = Modifier.testTag("onboarding_demo_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.onboarding_preview_estimate),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    SafetyBadgeChip(
                        text = stringResource(R.string.onboarding_preview_demo_badge),
                        icon = Icons.Rounded.AutoAwesome,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                AnimatedCounterText(
                    value = estimatedBytes,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("onboarding_demo_total")
                )
                Spacer(Modifier.height(Spacing.xs))
                GlassProgressIndicator(
                    progress = (estimatedBytes.toFloat() / 1_640_000_000f).coerceIn(0f, 1f),
                    height = 8.dp
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                demoCategories.forEachIndexed { index, cat ->
                    val checked = cat.id in selectedIds
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
                        color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(GlassTokens.CardCornerRadius))
                            .clickable {
                                selectedIds = if (checked) selectedIds - cat.id else selectedIds + cat.id
                            }
                            .testTag("onboarding_demo_toggle_$index")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedIds = if (isChecked) selectedIds + cat.id else selectedIds - cat.id
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cat.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = cat.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = Formatters.formatBytes(cat.bytes),
                                style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.md))

        PrimaryButton(
            text = stringResource(R.string.action_continue),
            onClick = onNext,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_preview_continue_btn")
        )
    }
}

@Composable
private fun BenefitRow(icon: ImageVector, title: String, desc: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon = icon, tint = MaterialTheme.colorScheme.primary, size = 44.dp)
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun OnboardingPermissionsPage(
    storageMode: StorageAccess.Mode,
    safGrantCount: Int = 0,
    onGrantAllFiles: () -> Unit,
    onGrantMedia: () -> Unit,
    onPickSafFolder: () -> Unit = {},
    onNext: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.xl, vertical = Spacing.md)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = stringResource(R.string.onboarding_storage_access_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.onboarding_storage_access_desc),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(Spacing.md))

            val privacyContext = LocalContext.current
            val privacyDensity = LocalDensity.current
            val privacyBannerReq = remember(privacyContext, privacyDensity.density) {
                val wPx = with(privacyDensity) { 360.dp.roundToPx().coerceAtLeast(360) }
                val hPx = with(privacyDensity) { 116.dp.roundToPx().coerceAtLeast(160) }
                ImageRequest.Builder(privacyContext)
                    .data(R.drawable.img_onboarding_privacy)
                    .size(wPx, hPx)
                    .crossfade(true)
                    .build()
            }
            val isPrivacyInspection = LocalInspectionMode.current
            val bannerStyle = GlassTokens.resolveStyle(level = GlassSurfaceLevel.Card)
            Surface(
                shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
            ) {
                AsyncImage(
                    model = privacyBannerReq,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    placeholder = if (isPrivacyInspection) painterResource(R.drawable.img_onboarding_privacy) else null,
                    error = if (isPrivacyInspection) painterResource(R.drawable.img_onboarding_privacy) else null,
                    modifier = Modifier
                        .fillMaxSize()
                        .glassSpecularRim(
                            cornerRadius = GlassTokens.CardCornerRadius,
                            topColor = bannerStyle.specularTopColor,
                            bottomColor = bannerStyle.specularBottomColor
                        )
                )
            }
            Spacer(Modifier.height(Spacing.md))

            SafaiCard(
                tonal = storageMode == StorageAccess.Mode.MEDIA_ONLY || storageMode == StorageAccess.Mode.FULL,
                onClick = onGrantMedia,
                modifier = Modifier.testTag("onboarding_media_access_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.onboarding_media_only_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (storageMode == StorageAccess.Mode.MEDIA_ONLY || storageMode == StorageAccess.Mode.FULL) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = stringResource(R.string.onboarding_granted_cd), tint = Success)
                            }
                        }
                        Text(
                            text = stringResource(R.string.onboarding_media_only_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.md))

            SafaiCard(
                tonal = safGrantCount > 0,
                onClick = onPickSafFolder,
                modifier = Modifier.testTag("onboarding_saf_folder_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.onboarding_saf_folder_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (safGrantCount > 0) {
                                Text(
                                    text = stringResource(R.string.onboarding_saf_grants_badge, safGrantCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Success,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.onboarding_saf_folder_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.md))

            SafaiCard(
                tonal = storageMode == StorageAccess.Mode.FULL,
                onClick = onGrantAllFiles,
                modifier = Modifier.testTag("onboarding_all_files_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.onboarding_full_access_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (storageMode == StorageAccess.Mode.FULL) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = stringResource(R.string.onboarding_granted_cd), tint = Success)
                            }
                        }
                        Text(
                            text = stringResource(R.string.onboarding_full_access_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.md))

        Column(modifier = Modifier.fillMaxWidth()) {
            PrimaryButton(
                text = stringResource(R.string.action_continue),
                onClick = onNext,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_perms_continue_btn")
            )
            TextButton(
                onClick = onNext,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.onboarding_skip_for_now), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun OnboardingReadyPage(
    cleanupReminder: Boolean,
    weeklyDigestEnabled: Boolean,
    onToggleReminder: (Boolean) -> Unit,
    onToggleWeeklyDigest: (Boolean) -> Unit,
    onFinish: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.xl, vertical = Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(Spacing.sm))
            IconBadge(
                icon = Icons.Rounded.Verified,
                tint = Success,
                size = 64.dp
            )
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = stringResource(R.string.onboarding_ready_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.onboarding_ready_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(Spacing.lg))

            SafaiCard(tonal = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.onboarding_weekly_digest_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.onboarding_weekly_digest_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = weeklyDigestEnabled,
                        onCheckedChange = onToggleWeeklyDigest,
                        modifier = Modifier.testTag("onboarding_digest_switch")
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.sm))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.onboarding_monthly_reminder_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.onboarding_monthly_reminder_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = cleanupReminder,
                        onCheckedChange = onToggleReminder,
                        modifier = Modifier.testTag("onboarding_reminder_switch")
                    )
                }
            }
        }

        Spacer(Modifier.height(Spacing.md))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            PrimaryButton(
                text = stringResource(R.string.action_scan_now),
                onClick = { onFinish(true) },
                icon = Icons.Rounded.Radar,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_finish_scan_btn")
            )
            GlassButton(
                text = stringResource(R.string.onboarding_go_home),
                onClick = { onFinish(false) },
                tone = GlassButtonTone.Tonal,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_finish_home_btn")
            )
        }
    }
}
