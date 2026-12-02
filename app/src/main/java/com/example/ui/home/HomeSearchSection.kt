package com.example.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.paging.compose.LazyPagingItems
import com.example.R
import com.example.core.Formatters
import com.example.data.db.ScannedFileEntity
import com.example.data.db.ScreenshotOcrEntity
import com.example.data.repository.toMediaFile
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.QuickFilterOption
import com.example.ui.components.ThumbnailImage
import com.example.ui.components.UnifiedFilterBar
import com.example.ui.nav.Route
import com.example.ui.theme.Danger
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.SafaiHaptics
import com.example.ui.theme.Spacing
import java.io.File

internal fun LazyListScope.addHomeSearchSection(
    searchQuery: String,
    searchFilter: GlobalSearchFilter,
    searchActive: Boolean,
    searchResults: List<ScannedFileEntity>,
    toolSearchMatches: List<GlobalSearchToolItem>,
    ocrSearchMatches: List<ScreenshotOcrEntity>,
    pagedSearchResults: LazyPagingItems<ScannedFileEntity>,
    hasScannedBefore: Boolean,
    focusManager: FocusManager,
    haptics: SafaiHaptics,
    onQueryChange: (String) -> Unit,
    onSetSearchActive: (Boolean) -> Unit,
    onSelectFilter: (GlobalSearchFilter) -> Unit,
    onResetFilters: () -> Unit,
    onNavigateToRoute: (Route) -> Unit,
    onPrepareSmartClean: () -> Unit,
    onPreviewFile: (MediaFile) -> Unit,
    onVaultItem: (ScannedFileEntity) -> Unit,
    onTrashItem: (ScannedFileEntity) -> Unit,
    searchFocusRequester: FocusRequester? = null
) {
    item {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    if (!searchActive) onSetSearchActive(true)
                    onQueryChange(it)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (searchFocusRequester != null) Modifier.focusRequester(searchFocusRequester) else Modifier)
                    .onFocusChanged { state ->
                        if (state.isFocused && !searchActive) {
                            onSetSearchActive(true)
                        }
                    }
                    .testTag("home_global_search"),
                placeholder = {
                    Text(
                        text = stringResource(R.string.global_search_hint),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    if (searchActive || searchQuery.isNotEmpty()) {
                        IconButton(onClick = {
                            haptics.tap()
                            onSetSearchActive(false)
                            focusManager.clearFocus()
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close global search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )

            AnimatedVisibility(visible = searchActive || searchQuery.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    val filterOptions = remember {
                        GlobalSearchFilter.entries.map { QuickFilterOption(it, it.label) }
                    }
                    UnifiedFilterBar(
                        options = filterOptions,
                        selectedId = searchFilter,
                        onSelect = onSelectFilter,
                        showReset = searchQuery.isNotBlank() || searchFilter != GlobalSearchFilter.ALL,
                        onReset = onResetFilters
                    )

                    if (toolSearchMatches.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(Spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Quick Tools",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                    items(toolSearchMatches.size, key = { toolSearchMatches[it].id }) { idx ->
                                        val tool = toolSearchMatches[idx]
                                        AssistChip(
                                            onClick = {
                                                haptics.tap()
                                                onSetSearchActive(false)
                                                focusManager.clearFocus()
                                                if (tool.route != null) {
                                                    onNavigateToRoute(tool.route)
                                                } else if (tool.id == "smart_clean") {
                                                    onPrepareSmartClean()
                                                }
                                            },
                                            label = { Text(tool.title, fontWeight = FontWeight.SemiBold) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.AutoAwesome,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            modifier = Modifier.testTag("search_tool_${tool.id}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (ocrSearchMatches.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(Spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DocumentScanner,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Screenshot & Receipt OCR (${ocrSearchMatches.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                ocrSearchMatches.take(5).forEach { ocr ->
                                    val ioFile = remember(ocr.path) { File(ocr.path) }
                                    val ocrMedia = remember(ocr) {
                                        MediaFile(
                                            path = ocr.path,
                                            name = ocr.fileName,
                                            sizeBytes = if (ioFile.exists()) ioFile.length() else 0L,
                                            modifiedMs = ocr.fileModifiedMs,
                                            category = MediaCategory.IMAGE,
                                            extension = ioFile.extension,
                                            mime = "image/*"
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .clickable {
                                                haptics.tap()
                                                onPreviewFile(ocrMedia)
                                            }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ThumbnailImage(file = ocrMedia, size = 38.dp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = ocr.fileName,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = ocr.extractedText.ifBlank { ocr.detectedTagsCsv },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (pagedSearchResults.itemCount == 0 && searchResults.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(Spacing.md),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (!hasScannedBefore) {
                                        "Run a storage scan first to index files"
                                    } else {
                                        "No matching files found"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Search checks filenames, folder paths, tools & offline screenshot OCR text.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier.padding(Spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (searchQuery.isBlank()) {
                                            "Indexed Files (${pagedSearchResults.itemCount})"
                                        } else {
                                            "Matches (${pagedSearchResults.itemCount})"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Paged index",
                                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 360.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(
                                        count = pagedSearchResults.itemCount,
                                        key = { idx -> pagedSearchResults[idx]?.path ?: "ph_$idx" }
                                    ) { idx ->
                                        val entity = pagedSearchResults[idx] ?: return@items
                                        val media = remember(entity) { entity.toMediaFile() }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                .clickable {
                                                    haptics.tap()
                                                    onPreviewFile(media)
                                                }
                                                .semantics(mergeDescendants = true) {}
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            ThumbnailImage(file = media, size = 40.dp)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = entity.name,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${Formatters.formatBytes(entity.sizeBytes)} · ${entity.path.substringBeforeLast('/').substringAfterLast('/')}",
                                                    style = MonoMetricStyle.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    haptics.snap()
                                                    onVaultItem(entity)
                                                },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Lock,
                                                    contentDescription = "Lock in Private Vault",
                                                    tint = MaterialTheme.colorScheme.secondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    haptics.warning()
                                                    onTrashItem(entity)
                                                },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Move to Recycle Bin",
                                                    tint = Danger,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
