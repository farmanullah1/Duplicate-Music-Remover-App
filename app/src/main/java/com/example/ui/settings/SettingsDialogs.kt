package com.example.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DiagnosticsEntry
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSeverity
import com.example.core.Formatters
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.data.db.ExclusionEntity
import com.example.ui.components.GlassDialog
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.CatArchive
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Warning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun SettingsFolderPickerDialog(
    onSelectPath: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val root = remember(context) { StorageAccess.primaryExternalRoot(context) ?: context.filesDir }
    var currentDir by remember { mutableStateOf(root) }
    val subDirs by produceState(initialValue = emptyList<File>(), key1 = currentDir.absolutePath) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                currentDir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }.orEmpty()
                    .sortedBy { it.name.lowercase() }
            }.getOrDefault(emptyList())
        }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.Folder,
        title = "Select Folder",
        text = {
            Column(modifier = Modifier.heightIn(max = 300.dp)) {
                Text(currentDir.absolutePath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(Spacing.xs))
                LazyColumn(modifier = Modifier.weight(1f)) {
                    val parent = currentDir.parentFile
                    if (parent != null && currentDir != root) {
                        item {
                            TextButton(
                                onClick = { currentDir = parent },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(".. (Up one level)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    items(subDirs) { d ->
                        TextButton(
                            onClick = { currentDir = d },
                            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = CatArchive)
                                Text(
                                    text = d.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSelectPath(currentDir.absolutePath) },
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Select This Folder", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", maxLines = 1)
            }
        }
    )
}

@Composable
internal fun IgnoredPairsDialog(
    exclusions: List<ExclusionEntity>,
    resolveFileName: suspend (String) -> String?,
    onRemoveExclusion: (ExclusionEntity) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.ContentCopy,
        title = "Ignored Pairs (${exclusions.size})",
        text = {
            if (exclusions.isEmpty()) {
                Text("You haven't ignored any pairs.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onClearAll,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Clear all", color = Danger, maxLines = 1)
                        }
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                        items(exclusions) { exclusion ->
                            var nameA by remember { mutableStateOf<String?>(null) }
                            var nameB by remember { mutableStateOf<String?>(null) }
                            LaunchedEffect(exclusion) {
                                nameA = resolveFileName(exclusion.hashA) ?: "(file removed)"
                                nameB = resolveFileName(exclusion.hashB) ?: "(file removed)"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = nameA ?: "Loading…",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "↔ " + (nameB ?: "Loading…"),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveExclusion(exclusion) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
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
                Text("Close", maxLines = 1)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DiagnosticsLogDialog(
    context: Context,
    diagnosticsEntries: List<DiagnosticsEntry>,
    diagnosticsLogger: DiagnosticsLogger,
    severityFilter: DiagnosticsSeverity?,
    onSelectSeverity: (DiagnosticsSeverity?) -> Unit,
    onClearDiagnostics: () -> Unit,
    exportDiagnosticsText: () -> String,
    onShowSnackbar: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val visibleDiagEntries = remember(diagnosticsEntries, severityFilter) {
        diagnosticsEntries.reversed().filter { entry ->
            severityFilter == null || entry.severity == severityFilter
        }
    }
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.BugReport,
        title = "Diagnostics (${visibleDiagEntries.size})",
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    listOf(
                        null to "All",
                        DiagnosticsSeverity.ERROR to "Errors",
                        DiagnosticsSeverity.WARNING to "Warnings"
                    ).forEach { (sev, label) ->
                        val selected = severityFilter == sev
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectSeverity(sev) },
                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 40.dp)
                        )
                    }
                    if (diagnosticsEntries.isNotEmpty()) {
                        TextButton(
                            onClick = onClearDiagnostics,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Clear", color = Danger, maxLines = 1)
                        }
                    }
                }
                if (visibleDiagEntries.isEmpty()) {
                    Text(
                        text = if (diagnosticsEntries.isEmpty()) {
                            "No errors or warnings recorded. Safai is running cleanly."
                        } else {
                            "No entries match this filter."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        items(visibleDiagEntries) { entry ->
                            val sevColor = when (entry.severity) {
                                DiagnosticsSeverity.ERROR -> Danger
                                DiagnosticsSeverity.WARNING -> Warning
                                DiagnosticsSeverity.INFO -> MaterialTheme.colorScheme.primary
                            }
                            Surface(
                                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(Spacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${entry.severity.name} · ${entry.subsystem.name}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = sevColor
                                        )
                                        Text(
                                            text = Formatters.formatDate(entry.timestampMs),
                                            style = MonoMetricStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = entry.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (!entry.detail.isNullOrBlank()) {
                                        Text(
                                            text = entry.detail,
                                            style = MonoMetricStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                TextButton(
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("Safai Diagnostics", exportDiagnosticsText()))
                        onShowSnackbar("Diagnostics copied to clipboard")
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Copy", maxLines = 1)
                }
                TextButton(
                    onClick = {
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Safai Diagnostics Log")
                            putExtra(Intent.EXTRA_TEXT, exportDiagnosticsText())
                        }
                        val res = SafeFileActions.openSystemIntent(
                            context = context,
                            primaryIntent = Intent.createChooser(share, "Share diagnostics"),
                            diagnostics = diagnosticsLogger,
                            errorMessage = "No app available to share diagnostics"
                        )
                        if (!res.success && res.message != null) onShowSnackbar(res.message)
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Share", maxLines = 1)
                }
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close", maxLines = 1)
                }
            }
        }
    )
}

@Composable
internal fun VaultPinSetupDialog(
    onSavePins: (realPin: String, decoyPin: String) -> Result<Unit>,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    var realPin by remember { mutableStateOf("") }
    var decoyPin by remember { mutableStateOf("") }
    var pinErr by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.Calculate,
        title = "Configure Calculator Vault PIN",
        text = {
            Column(
                modifier = Modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Text(
                    text = "Enter numeric PINs (4+ digits). Press '=' on the disguised calculator keypad to unlock.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = realPin,
                    onValueChange = { if (it.length <= 10 && it.all { c -> c.isDigit() }) realPin = it },
                    label = { Text("Real Vault PIN (4+ digits)") },
                    singleLine = true,
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("setup_real_pin_input")
                )
                OutlinedTextField(
                    value = decoyPin,
                    onValueChange = { if (it.length <= 10 && it.all { c -> c.isDigit() }) decoyPin = it },
                    label = { Text("Decoy PIN (optional, shows empty vault)") },
                    singleLine = true,
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("setup_decoy_pin_input")
                )
                pinErr?.let { errText ->
                    Text(errText, style = MaterialTheme.typography.labelSmall, color = Danger)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSavePins(realPin, decoyPin)
                        .onSuccess { onSuccess() }
                        .onFailure { err -> pinErr = err.localizedMessage ?: "Invalid PIN" }
                },
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_vault_pin_btn")
            ) {
                Text("Save PINs", maxLines = 1)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", maxLines = 1)
            }
        }
    )
}
