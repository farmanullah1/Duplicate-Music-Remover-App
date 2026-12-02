package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.testTag
import com.example.core.Formatters
import com.example.data.ai.SuggestedAudioTag
import com.example.domain.model.MediaFile
import com.example.ui.theme.CatAudio
import com.example.ui.theme.Danger
import com.example.ui.theme.Gold400
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning
import kotlinx.coroutines.launch
import java.util.Calendar

data class EntryMetadataState(
    var title: String = "",
    var artist: String = "",
    var album: String = "",
    var year: String = ""
)

/**
 * High-performance, expressive batch ID3 audio metadata editor dialog.
 * Enables editing Title, Artist, Album, and Year for selected duplicate audio entries,
 * supporting both uniform multi-track application and track-by-track per-entry editing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchAudioMetadataEditorDialog(
    selectedFiles: List<MediaFile>,
    onSaveBatch: (Map<String, EntryMetadataState>) -> Unit,
    onDismiss: () -> Unit,
    onAiSuggestTags: (suspend (List<MediaFile>) -> Result<List<SuggestedAudioTag>>)? = null,
    cloudAiEnabled: Boolean = false,
    onAllowCloudAi: (suspend () -> Unit)? = null
) {
    if (selectedFiles.isEmpty()) return

    val scope = rememberCoroutineScope()

    // 0: Apply to All (Batch), 1: Per-Entry Form
    var selectedTab by remember { mutableIntStateOf(0) }
    var isAiSuggesting by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var aiNotesByPath by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var preAiSnapshot by remember { mutableStateOf<Map<String, EntryMetadataState>?>(null) }
    var aiRevision by remember { mutableIntStateOf(0) }
    var showCloudAiConsent by remember { mutableStateOf(false) }

    // Uniform batch inputs
    var batchTitle by remember { mutableStateOf("") }
    var batchArtist by remember { mutableStateOf("") }
    var batchAlbum by remember { mutableStateOf("") }
    var batchYear by remember { mutableStateOf("") }

    var applyTitleToAll by remember { mutableStateOf(false) }
    var applyArtistToAll by remember { mutableStateOf(true) }
    var applyAlbumToAll by remember { mutableStateOf(true) }
    var applyYearToAll by remember { mutableStateOf(true) }

    // Per-entry states map (path -> EntryMetadataState)
    val entryStates = remember(selectedFiles) {
        val map = mutableStateMapOf<String, EntryMetadataState>()
        for (f in selectedFiles) {
            val initialTitle = f.title ?: f.name.substringBeforeLast('.')
            val initialArtist = f.artist ?: ""
            val initialAlbum = f.album ?: ""
            val initialYear = extractYearFromText(f.album ?: "") ?: extractYearFromText(f.name) ?: ""
            map[f.path] = EntryMetadataState(
                title = initialTitle,
                artist = initialArtist,
                album = initialAlbum,
                year = initialYear
            )
        }
        map
    }

    // Auto-prepopulate common artist / album if all or majority share it
    remember(selectedFiles) {
        val commonArt = selectedFiles.mapNotNull { it.artist }.groupBy { it }.maxByOrNull { it.value.size }?.key
        val commonAlb = selectedFiles.mapNotNull { it.album }.groupBy { it }.maxByOrNull { it.value.size }?.key
        if (!commonArt.isNullOrBlank()) batchArtist = commonArt
        if (!commonAlb.isNullOrBlank()) batchAlbum = commonAlb
    }

    val executeAiSuggest: () -> Unit = {
        if (onAiSuggestTags != null && !isAiSuggesting) {
            scope.launch {
                isAiSuggesting = true
                aiError = null
                val snapshot = selectedFiles.associate { f ->
                    val cur = entryStates[f.path] ?: EntryMetadataState()
                    f.path to cur.copy()
                }
                val res = onAiSuggestTags(selectedFiles)
                res.onSuccess { suggestions ->
                    if (suggestions.isEmpty()) {
                        aiError = "No tag changes suggested for these tracks."
                    } else {
                        preAiSnapshot = snapshot
                        val notes = mutableMapOf<String, String>()
                        suggestions.forEach { s ->
                            val cur = entryStates[s.path] ?: EntryMetadataState()
                            entryStates[s.path] = cur.copy(
                                title = s.cleanTitle,
                                artist = s.cleanArtist,
                                album = s.cleanAlbum
                            )
                            notes[s.path] = "${s.genre} · ${s.note}"
                        }
                        aiNotesByPath = notes
                        aiRevision++
                        selectedTab = 1
                    }
                }.onFailure { err ->
                    if (err is com.example.data.ai.CloudAiConsentRequiredException && onAllowCloudAi != null) {
                        showCloudAiConsent = true
                    } else {
                        aiError = err.localizedMessage ?: "AI tag suggestion failed"
                    }
                }
                isAiSuggesting = false
            }
        }
    }

    val runAiSuggest: () -> Unit = {
        if (onAiSuggestTags != null && !isAiSuggesting) {
            if (!cloudAiEnabled && onAllowCloudAi != null) {
                showCloudAiConsent = true
            } else {
                executeAiSuggest()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 620.dp)
                .heightIn(max = 720.dp)
                .clip(RoundedCornerShape(28.dp))
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(28.dp)),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(CatAudio.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EditNote,
                                contentDescription = null,
                                tint = CatAudio,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Batch ID3 Tag Editor",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${selectedFiles.size} audio duplicate entries selected",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                // Mode Tabs
                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Apply to All") },
                        icon = { Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Per-Entry Form") },
                        icon = { Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }

                if (onAiSuggestTags != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AssistChip(
                            onClick = runAiSuggest,
                            enabled = !isAiSuggesting,
                            label = {
                                Text(if (isAiSuggesting) "Analyzing track tags…" else "AI Clean Tags")
                            },
                            leadingIcon = {
                                if (isAiSuggesting) {
                                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("batch_id3_ai_suggest_btn")
                        )

                        if (preAiSnapshot != null) {
                            AssistChip(
                                onClick = {
                                    preAiSnapshot?.forEach { (path, snap) ->
                                        entryStates[path] = snap.copy()
                                    }
                                    preAiSnapshot = null
                                    aiNotesByPath = emptyMap()
                                    aiRevision++
                                },
                                label = { Text("Revert AI") },
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("batch_id3_ai_revert_btn")
                            )
                        }
                    }
                }

                if (aiError != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Danger.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Danger.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = aiError!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = Danger,
                            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 6.dp)
                        )
                    }
                }

                // Tab Content
                Box(modifier = Modifier.weight(1f, fill = false)) {
                    if (selectedTab == 0) {
                        // UNIFORM / BATCH FORM
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                Text(
                                    text = "Select which ID3 tags to apply across all ${selectedFiles.size} duplicate entries:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // 1. Title Input
                            item {
                                TagInputRow(
                                    enabled = applyTitleToAll,
                                    onToggle = { applyTitleToAll = it },
                                    label = "Title",
                                    icon = Icons.Rounded.MusicNote,
                                    value = batchTitle,
                                    onValueChange = { batchTitle = it },
                                    placeholder = "Leave unchecked to retain individual titles"
                                )
                            }

                            // 2. Artist Input
                            item {
                                TagInputRow(
                                    enabled = applyArtistToAll,
                                    onToggle = { applyArtistToAll = it },
                                    label = "Artist",
                                    icon = Icons.Rounded.Person,
                                    value = batchArtist,
                                    onValueChange = { batchArtist = it },
                                    placeholder = "e.g. Queen, Daft Punk"
                                )
                            }

                            // 3. Album Input
                            item {
                                TagInputRow(
                                    enabled = applyAlbumToAll,
                                    onToggle = { applyAlbumToAll = it },
                                    label = "Album",
                                    icon = Icons.Rounded.Album,
                                    value = batchAlbum,
                                    onValueChange = { batchAlbum = it },
                                    placeholder = "e.g. Discovery, A Night at the Opera"
                                )
                            }

                            // 4. Year Input
                            item {
                                TagInputRow(
                                    enabled = applyYearToAll,
                                    onToggle = { applyYearToAll = it },
                                    label = "Year",
                                    icon = Icons.Rounded.DateRange,
                                    value = batchYear,
                                    onValueChange = { if (it.length <= 4) batchYear = it },
                                    placeholder = "e.g. 2024, 1997",
                                    keyboardType = KeyboardType.Number
                                )
                            }

                            // Quick Assistant Presets
                            item {
                                Spacer(Modifier.height(Spacing.xxs))
                                Text("Smart Tag Tools", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                                ) {
                                    AssistChip(
                                        onClick = {
                                            val first = selectedFiles.firstOrNull()?.name?.substringBeforeLast('.') ?: ""
                                            if (first.contains(" - ")) {
                                                val parts = first.split(" - ", limit = 2)
                                                batchArtist = parts[0].trim()
                                                batchTitle = parts[1].trim()
                                                applyArtistToAll = true
                                            }
                                        },
                                        label = { Text("Extract from Filename") },
                                        leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        shape = RoundedCornerShape(10.dp)
                                    )

                                    AssistChip(
                                        onClick = {
                                            batchYear = Calendar.getInstance().get(Calendar.YEAR).toString()
                                            applyYearToAll = true
                                        },
                                        label = { Text("Set Current Year") },
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        // PER-ENTRY FORM LIST
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(Spacing.md),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                Text(
                                    text = "Inspect and customize metadata for each individual audio file:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            itemsIndexed(selectedFiles, key = { _, it -> it.path }) { idx, file ->
                                val state = entryStates.getOrPut(file.path) { EntryMetadataState() }
                                EntryCardForm(
                                    index = idx + 1,
                                    file = file,
                                    state = state,
                                    aiRevision = aiRevision,
                                    aiNote = aiNotesByPath[file.path],
                                    onCopyFromFirst = if (idx > 0) {
                                        {
                                            val firstState = entryStates[selectedFiles.first().path]
                                            if (firstState != null) {
                                                state.artist = firstState.artist
                                                state.album = firstState.album
                                                state.year = firstState.year
                                            }
                                        }
                                    } else null,
                                    onAutoClean = {
                                        val base = file.name.substringBeforeLast('.')
                                        val cleaned = base.replace(Regex("(?i)\\s*\\([0-9]+\\)"), "")
                                            .replace(Regex("(?i)\\s*[-_]\\s*(copy|duplicate|320kbps|128kbps|official video|audio)"), "")
                                            .trim()
                                        if (cleaned.contains(" - ")) {
                                            val parts = cleaned.split(" - ", limit = 2)
                                            state.artist = parts[0].trim()
                                            state.title = parts[1].trim()
                                        } else {
                                            state.title = cleaned
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Footer Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Cancel")
                    }

                    Button(
                        onClick = {
                            val resultMap = mutableMapOf<String, EntryMetadataState>()
                            if (selectedTab == 0) {
                                // Apply batch fields to all
                                for (f in selectedFiles) {
                                    val current = entryStates[f.path] ?: EntryMetadataState()
                                    resultMap[f.path] = EntryMetadataState(
                                        title = if (applyTitleToAll && batchTitle.isNotBlank()) batchTitle else current.title,
                                        artist = if (applyArtistToAll && batchArtist.isNotBlank()) batchArtist else current.artist,
                                        album = if (applyAlbumToAll && batchAlbum.isNotBlank()) batchAlbum else current.album,
                                        year = if (applyYearToAll && batchYear.isNotBlank()) batchYear else current.year
                                    )
                                }
                            } else {
                                // Per-entry edits
                                for (f in selectedFiles) {
                                    val s = entryStates[f.path] ?: EntryMetadataState()
                                    resultMap[f.path] = s.copy()
                                }
                            }
                            onSaveBatch(resultMap)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Tags")
                    }
                }
            }
        }
    }

    if (showCloudAiConsent && onAllowCloudAi != null) {
        CloudAiConsentDialog(
            featureTitle = "AI Clean Track Tags",
            sharedDataSummary = "Sends up to 25 audio filenames, folder names, and existing ID3 tag strings to Gemini to normalize titles, artists, and albums. Audio files are never uploaded.",
            onAllowAndContinue = {
                showCloudAiConsent = false
                scope.launch {
                    onAllowCloudAi()
                    executeAiSuggest()
                }
            },
            onDismiss = { showCloudAiConsent = false }
        )
    }
}

@Composable
private fun TagInputRow(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Checkbox(
            checked = enabled,
            onCheckedChange = onToggle,
            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            leadingIcon = {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(20.dp)
                )
            },
            enabled = enabled,
            singleLine = true,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                keyboardType = keyboardType
            )
        )
    }
}

@Composable
private fun EntryCardForm(
    index: Int,
    file: MediaFile,
    state: EntryMetadataState,
    aiRevision: Int,
    aiNote: String?,
    onCopyFromFirst: (() -> Unit)?,
    onAutoClean: () -> Unit
) {
    var title by remember(file.path, aiRevision) { mutableStateOf(state.title) }
    var artist by remember(file.path, aiRevision) { mutableStateOf(state.artist) }
    var album by remember(file.path, aiRevision) { mutableStateOf(state.album) }
    var year by remember(file.path, aiRevision) { mutableStateOf(state.year) }

    LaunchedEffect(state.title, state.artist, state.album, state.year, aiRevision) {
        title = state.title
        artist = state.artist
        album = state.album
        year = state.year
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            // Entry Header Info
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                        modifier = Modifier.size(24.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(index.toString(), style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = "${file.extension.uppercase()} · ${file.bitrateKbps ?: 128} kbps · ${Formatters.formatBytes(file.sizeBytes)}",
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!aiNote.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    Text(
                        text = "AI · $aiNote",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(Spacing.xxs))

            // Text Input Form: Title & Artist
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        state.title = it
                    },
                    label = { Text("Title") },
                    leadingIcon = { Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp), tint = CatAudio) },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = artist,
                    onValueChange = {
                        artist = it
                        state.artist = it
                    },
                    label = { Text("Artist") },
                    leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // Text Input Form: Album & Year
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                OutlinedTextField(
                    value = album,
                    onValueChange = {
                        album = it
                        state.album = it
                    },
                    label = { Text("Album") },
                    leadingIcon = { Icon(Icons.Rounded.Album, contentDescription = null, modifier = Modifier.size(18.dp), tint = Gold400) },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = year,
                    onValueChange = {
                        if (it.length <= 4) {
                            year = it
                            state.year = it
                        }
                    },
                    label = { Text("Year") },
                    leadingIcon = { Icon(Icons.Rounded.DateRange, contentDescription = null, modifier = Modifier.size(18.dp), tint = Warning) },
                    singleLine = true,
                    modifier = Modifier.weight(0.8f),
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }

            // Action chips per entry
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (onCopyFromFirst != null) {
                    AssistChip(
                        onClick = {
                            onCopyFromFirst()
                            artist = state.artist
                            album = state.album
                            year = state.year
                        },
                        label = { Text("Copy from 1st entry", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        shape = RoundedCornerShape(8.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }

                AssistChip(
                    onClick = {
                        onAutoClean()
                        title = state.title
                        artist = state.artist
                    },
                    label = { Text("Clean from filename", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    shape = RoundedCornerShape(8.dp)
                )
            }
        }
    }
}

private fun extractYearFromText(text: String): String? {
    val regex = Regex("\\b(19[5-9][0-9]|20[0-2][0-9])\\b")
    return regex.find(text)?.value
}
