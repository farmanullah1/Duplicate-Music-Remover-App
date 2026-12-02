package com.example.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.DiagnosticsEntry
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSeverity
import com.example.core.Formatters
import com.example.core.SafeFileActions
import com.example.data.db.ExclusionEntity
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.CatArchive
import com.example.ui.theme.Danger
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Warning
import java.io.File

@Composable
internal fun SettingsFolderPickerDialog(
    onSelectPath: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val root = Environment.getExternalStorageDirectory()
    var currentDir by remember { mutableStateOf(root) }
    val subDirs: List<File> = currentDir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") } ?: emptyList()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Select Folder") },
        text = {
            Column(modifier = Modifier.heightIn(max = 300.dp)) {
                Text(currentDir.absolutePath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(Spacing.xs))
                LazyColumn(modifier = Modifier.weight(1f)) {
                    if (currentDir.parentFile != null && currentDir != root) {
                        item {
                            TextButton(onClick = { currentDir = currentDir.parentFile!! }) {
                                Text(".. (Up one level)")
                            }
                        }
                    }
                    items(subDirs) { d ->
                        TextButton(
                            onClick = { currentDir = d },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = CatArchive)
                                Text(d.name, maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSelectPath(currentDir.absolutePath) }) {
                Text("Select This Folder")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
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
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Ignored Pairs (${exclusions.size})")
                if (exclusions.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Text("Clear all", color = Danger)
                    }
                }
            }
        },
        text = {
            if (exclusions.isEmpty()) {
                Text("You haven't ignored any pairs.")
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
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
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(nameA ?: "Loading…", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text("↔ " + (nameB ?: "Loading…"), style = MaterialTheme.typography.bodySmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onRemoveExclusion(exclusion) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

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
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Diagnostics (${visibleDiagEntries.size})")
                if (diagnosticsEntries.isNotEmpty()) {
                    TextButton(onClick = onClearDiagnostics) {
                        Text("Clear", color = Danger)
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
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
                            label = { Text(label) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(8.dp)
                        )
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
                                shape = RoundedCornerShape(10.dp),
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
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                TextButton(
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("Safai Diagnostics", exportDiagnosticsText()))
                        onShowSnackbar("Diagnostics copied to clipboard")
                    }
                ) {
                    Text("Copy")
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
                    }
                ) {
                    Text("Share")
                }
                Button(onClick = onDismiss) {
                    Text("Close")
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

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Configure Calculator Vault PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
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
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("setup_real_pin_input")
                )
                OutlinedTextField(
                    value = decoyPin,
                    onValueChange = { if (it.length <= 10 && it.all { c -> c.isDigit() }) decoyPin = it },
                    label = { Text("Decoy PIN (optional, shows empty vault)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("setup_decoy_pin_input")
                )
                if (pinErr != null) {
                    Text(pinErr!!, style = MaterialTheme.typography.labelSmall, color = Danger)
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
                modifier = Modifier.testTag("save_vault_pin_btn")
            ) {
                Text("Save PINs")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
