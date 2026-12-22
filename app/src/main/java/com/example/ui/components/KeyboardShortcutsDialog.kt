package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing

@Composable
fun KeyboardShortcutsDialog(
    onDismiss: () -> Unit
) {
    val rows = listOf(
        stringResource(R.string.shortcuts_key_find) to stringResource(R.string.shortcuts_desc_find),
        stringResource(R.string.shortcuts_key_select_all) to stringResource(R.string.shortcuts_desc_select_all),
        stringResource(R.string.shortcuts_key_undo) to stringResource(R.string.shortcuts_desc_undo),
        stringResource(R.string.shortcuts_key_arrows) to stringResource(R.string.shortcuts_desc_arrows),
        stringResource(R.string.shortcuts_key_enter) to stringResource(R.string.shortcuts_desc_enter),
        stringResource(R.string.shortcuts_key_delete) to stringResource(R.string.shortcuts_desc_delete),
        stringResource(R.string.shortcuts_key_escape) to stringResource(R.string.shortcuts_desc_escape),
        stringResource(R.string.shortcuts_key_help) to stringResource(R.string.shortcuts_desc_help)
    )

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.Keyboard,
        title = stringResource(R.string.shortcuts_dialog_title),
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("keyboard_shortcuts_dialog"),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                rows.forEachIndexed { idx, (keyLabel, desc) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(end = Spacing.xs)
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = keyLabel,
                                style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (idx < rows.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.shortcuts_dialog_close))
            }
        }
    )
}
