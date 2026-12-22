package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.GlassDialog
import com.example.ui.theme.CustomAccentColorMath
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing

@Composable
internal fun CustomAccentPickerDialog(
    initialArgb: Long?,
    onApply: (Long) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val startHsv = remember(initialArgb) {
        CustomAccentColorMath.argbToHsv(initialArgb ?: 0xFF0EA5E9L)
    }
    var hue by remember(initialArgb) { mutableFloatStateOf(startHsv.first) }
    var sat by remember(initialArgb) { mutableFloatStateOf(startHsv.second.coerceAtLeast(0.35f)) }
    var value by remember(initialArgb) { mutableFloatStateOf(startHsv.third.coerceAtLeast(0.55f)) }

    val rawArgb = remember(hue, sat, value) { CustomAccentColorMath.hsvToArgb(hue, sat, value) }
    val hexLabel = remember(rawArgb) { CustomAccentColorMath.formatHex(rawArgb) }
    val darkPreview = remember(rawArgb) { CustomAccentColorMath.deriveDarkPrimaryArgb(rawArgb) }
    val lightPreview = remember(rawArgb) { CustomAccentColorMath.deriveLightPrimaryArgb(rawArgb) }
    val darkOn = remember(darkPreview) { CustomAccentColorMath.bestOnColorArgb(darkPreview) }
    val lightOn = remember(lightPreview) { CustomAccentColorMath.bestOnColorArgb(lightPreview) }
    val darkContrast = remember(darkPreview, darkOn) { CustomAccentColorMath.contrastRatio(darkOn, darkPreview) }
    val lightContrast = remember(lightPreview, lightOn) { CustomAccentColorMath.contrastRatio(lightOn, lightPreview) }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.Palette,
        title = stringResource(R.string.custom_accent_dialog_title),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(CustomAccentColorMath.toColor(rawArgb))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = hexLabel,
                            style = MonoMetricStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(
                                R.string.custom_accent_contrast_summary,
                                lightContrast,
                                darkContrast
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Live dark & light chip preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = CustomAccentColorMath.toColor(lightPreview),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.custom_accent_light_preview),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = CustomAccentColorMath.toColor(lightOn),
                                maxLines = 1
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = CustomAccentColorMath.toColor(darkPreview),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.custom_accent_dark_preview),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = CustomAccentColorMath.toColor(darkOn),
                                maxLines = 1
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.custom_accent_hue, hue.toInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = hue,
                        onValueChange = { hue = it },
                        valueRange = 0f..359f,
                        modifier = Modifier.fillMaxWidth().testTag("custom_accent_hue_slider")
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.custom_accent_saturation, (sat * 100).toInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = sat,
                        onValueChange = { sat = it },
                        valueRange = 0.15f..1f,
                        modifier = Modifier.fillMaxWidth().testTag("custom_accent_sat_slider")
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.custom_accent_brightness, (value * 100).toInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = value,
                        onValueChange = { value = it },
                        valueRange = 0.25f..1f,
                        modifier = Modifier.fillMaxWidth().testTag("custom_accent_val_slider")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(rawArgb) },
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CustomAccentColorMath.toColor(darkPreview),
                    contentColor = CustomAccentColorMath.toColor(darkOn)
                ),
                modifier = Modifier.heightIn(min = 48.dp).testTag("custom_accent_apply_btn")
            ) {
                Text(stringResource(R.string.custom_accent_apply), maxLines = 1)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                if (initialArgb != null) {
                    TextButton(
                        onClick = onReset,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("custom_accent_reset_btn")
                    ) {
                        Text(stringResource(R.string.custom_accent_reset), maxLines = 1)
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.dup_dialog_cancel), maxLines = 1)
                }
            }
        }
    )
}
