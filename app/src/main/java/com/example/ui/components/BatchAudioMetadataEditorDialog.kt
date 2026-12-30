package com.example.ui.components

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ai.SuggestedAudioTag
import com.example.domain.model.MediaFile
import com.example.ui.theme.CatAudio
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Spacing
import kotlinx.coroutines.launch

data class EntryMetadataState(
    var title: String = "",
    var artist: String = "",
    var album: String = "",
    var year: String = ""
)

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

    var selectedTab by remember { mutableIntStateOf(0) }
    var isAiSuggesting by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var aiNotesByPath by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var preAiSnapshot by remember { mutableStateOf<Map<String, EntryMetadataState>?>(null) }
    var aiRevision by remember { mutableIntStateOf(0) }
    var showCloudAiConsent by remember { mutableStateOf(false) }

    var batchTitle by remember { mutableStateOf("") }
    var batchArtist by remember { mutableStateOf("") }
    var batchAlbum by remember { mutableStateOf("") }
    var batchYear by remember { mutableStateOf("") }

    var applyTitleToAll by remember { mutableStateOf(false) }
    var applyArtistToAll by remember { mutableStateOf(true) }
    var applyAlbumToAll by remember { mutableStateOf(true) }
    var applyYearToAll by remember { mutableStateOf(true) }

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

    LaunchedEffect(selectedFiles) {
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
                .clip(RoundedCornerShape(GlassTokens.SheetCornerRadius))
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(GlassTokens.SheetCornerRadius)),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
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
                                .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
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
                                text = stringResource(R.string.w22_batch_id3_tag_editor_b3990),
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

                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                GlassSegmentedControl(
                    options = listOf(0 to "Apply to All", 1 to "Per-Entry Form"),
                    selectedId = selectedTab,
                    onSelect = { selectedTab = it }
                )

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
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("batch_id3_ai_suggest_btn")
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
                                label = { Text(stringResource(R.string.w22_revert_ai_55359)) },
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("batch_id3_ai_revert_btn")
                            )
                        }
                    }
                }

                aiError?.let { errMsg ->
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        color = Danger.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Danger.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errMsg,
                            style = MaterialTheme.typography.labelSmall,
                            color = Danger,
                            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 6.dp)
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f, fill = false)) {
                    if (selectedTab == 0) {
                        BatchAudioUniformForm(
                            selectedFiles = selectedFiles,
                            batchTitle = batchTitle,
                            onBatchTitleChange = { batchTitle = it },
                            applyTitleToAll = applyTitleToAll,
                            onToggleTitle = { applyTitleToAll = it },
                            batchArtist = batchArtist,
                            onBatchArtistChange = { batchArtist = it },
                            applyArtistToAll = applyArtistToAll,
                            onToggleArtist = { applyArtistToAll = it },
                            batchAlbum = batchAlbum,
                            onBatchAlbumChange = { batchAlbum = it },
                            applyAlbumToAll = applyAlbumToAll,
                            onToggleAlbum = { applyAlbumToAll = it },
                            batchYear = batchYear,
                            onBatchYearChange = { batchYear = it },
                            applyYearToAll = applyYearToAll,
                            onToggleYear = { applyYearToAll = it }
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(Spacing.md),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                Text(
                                    text = stringResource(R.string.w22_inspect_and_customize_metada_c847b),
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
                    ) {
                        Text(stringResource(R.string.w22_cancel_ea478), maxLines = 1)
                    }

                    Button(
                        onClick = {
                            val resultMap = mutableMapOf<String, EntryMetadataState>()
                            if (selectedTab == 0) {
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
                                for (f in selectedFiles) {
                                    val s = entryStates[f.path] ?: EntryMetadataState()
                                    resultMap[f.path] = s.copy()
                                }
                            }
                            onSaveBatch(resultMap)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.w22_save_tags_094ae), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
