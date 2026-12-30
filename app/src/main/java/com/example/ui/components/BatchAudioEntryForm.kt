package com.example.ui.components

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.domain.model.MediaFile
import com.example.ui.theme.CatAudio
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Gold400
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Warning
import java.util.Calendar

@Composable
internal fun BatchAudioUniformForm(
    selectedFiles: List<MediaFile>,
    batchTitle: String,
    onBatchTitleChange: (String) -> Unit,
    applyTitleToAll: Boolean,
    onToggleTitle: (Boolean) -> Unit,
    batchArtist: String,
    onBatchArtistChange: (String) -> Unit,
    applyArtistToAll: Boolean,
    onToggleArtist: (Boolean) -> Unit,
    batchAlbum: String,
    onBatchAlbumChange: (String) -> Unit,
    applyAlbumToAll: Boolean,
    onToggleAlbum: (Boolean) -> Unit,
    batchYear: String,
    onBatchYearChange: (String) -> Unit,
    applyYearToAll: Boolean,
    onToggleYear: (Boolean) -> Unit
) {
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

        item {
            TagInputRow(
                enabled = applyTitleToAll,
                onToggle = onToggleTitle,
                label = "Title",
                icon = Icons.Rounded.MusicNote,
                value = batchTitle,
                onValueChange = onBatchTitleChange,
                placeholder = "Leave unchecked to retain individual titles"
            )
        }

        item {
            TagInputRow(
                enabled = applyArtistToAll,
                onToggle = onToggleArtist,
                label = "Artist",
                icon = Icons.Rounded.Person,
                value = batchArtist,
                onValueChange = onBatchArtistChange,
                placeholder = "e.g. Queen, Daft Punk"
            )
        }

        item {
            TagInputRow(
                enabled = applyAlbumToAll,
                onToggle = onToggleAlbum,
                label = "Album",
                icon = Icons.Rounded.Album,
                value = batchAlbum,
                onValueChange = onBatchAlbumChange,
                placeholder = "e.g. Discovery, A Night at the Opera"
            )
        }

        item {
            TagInputRow(
                enabled = applyYearToAll,
                onToggle = onToggleYear,
                label = "Year",
                icon = Icons.Rounded.DateRange,
                value = batchYear,
                onValueChange = { if (it.length <= 4) onBatchYearChange(it) },
                placeholder = "e.g. 2024, 1997",
                keyboardType = KeyboardType.Number
            )
        }

        item {
            Spacer(Modifier.height(Spacing.xxs))
            Text(stringResource(R.string.w22_smart_tag_tools_148c7), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                AssistChip(
                    onClick = {
                        val first = selectedFiles.firstOrNull()?.name?.substringBeforeLast('.') ?: ""
                        if (first.contains(" - ")) {
                            val parts = first.split(" - ", limit = 2)
                            onBatchArtistChange(parts[0].trim())
                            onBatchTitleChange(parts[1].trim())
                            onToggleArtist(true)
                        }
                    },
                    label = { Text(stringResource(R.string.w22_extract_from_filename_10d37)) },
                    leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                )

                AssistChip(
                    onClick = {
                        onBatchYearChange(Calendar.getInstance().get(Calendar.YEAR).toString())
                        onToggleYear(true)
                    },
                    label = { Text(stringResource(R.string.w22_set_current_year_54bed)) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
    }
}

@Composable
internal fun TagInputRow(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    label: String,
    icon: ImageVector,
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
            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                keyboardType = keyboardType
            )
        )
    }
}

@Composable
internal fun EntryCardForm(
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
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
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
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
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
                    label = { Text(stringResource(R.string.w22_title_b78a3)) },
                    leadingIcon = { Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp), tint = CatAudio) },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f),
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius)
                )

                OutlinedTextField(
                    value = artist,
                    onValueChange = {
                        artist = it
                        state.artist = it
                    },
                    label = { Text(stringResource(R.string.w22_artist_4047c)) },
                    leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius)
                )
            }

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
                    label = { Text(stringResource(R.string.w22_album_c4f83)) },
                    leadingIcon = { Icon(Icons.Rounded.Album, contentDescription = null, modifier = Modifier.size(18.dp), tint = Gold400) },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius)
                )

                OutlinedTextField(
                    value = year,
                    onValueChange = {
                        if (it.length <= 4) {
                            year = it
                            state.year = it
                        }
                    },
                    label = { Text(stringResource(R.string.w22_year_537c6)) },
                    leadingIcon = { Icon(Icons.Rounded.DateRange, contentDescription = null, modifier = Modifier.size(18.dp), tint = Warning) },
                    singleLine = true,
                    modifier = Modifier.weight(0.8f),
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }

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
                        label = { Text(stringResource(R.string.w22_copy_from_1st_entry_fb7b2), fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }

                AssistChip(
                    onClick = {
                        onAutoClean()
                        title = state.title
                        artist = state.artist
                    },
                    label = { Text(stringResource(R.string.w22_clean_from_filename_ad755), fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
    }
}

internal fun extractYearFromText(text: String): String? {
    val regex = Regex("\\b(19[5-9][0-9]|20[0-2][0-9])\\b")
    return regex.find(text)?.value
}
