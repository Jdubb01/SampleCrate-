package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.LibraryTrackEntity
import com.example.data.local.TrackTagAudit
import com.example.data.model.LibraryTrackMatch
import com.example.data.model.SampleAnalysisResult
import com.example.ui.TagFixUiState
import com.example.ui.components.ElementBadgeChip
import com.example.ui.components.TagEditorDialog
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.CrateCyan
import com.example.ui.theme.CrateCyanContainer
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberContainer
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh

@Composable
fun LibraryScreen(
    allTracks: List<LibraryTrackEntity>,
    filteredTracks: List<LibraryTrackEntity>,
    tagAudits: List<TrackTagAudit>,
    tagFixState: TagFixUiState,
    scanHistory: List<SampleAnalysisResult>,
    searchQuery: String,
    showMatchedOnly: Boolean,
    isScanning: Boolean,
    statusMessage: String?,
    playingUri: String?,
    isAudioPlaying: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onToggleMatchedOnly: (Boolean) -> Unit,
    onScanDeviceLibrary: () -> Unit,
    onImportAudioFiles: (List<Uri>) -> Unit,
    onAutoFixAllTags: (Boolean) -> Unit,
    onUpdateTrackTags: (LibraryTrackEntity, String, String, String) -> Unit,
    onAiIdentifyTrackTags: suspend (LibraryTrackEntity) -> LibraryTrackEntity?,
    onAnalyzeTrack: (LibraryTrackEntity) -> Unit,
    onPlayInWinamp: (LibraryTrackEntity) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val requiredAudioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var permissionDenied by remember { mutableStateOf(false) }
    var editingAudit by remember { mutableStateOf<TrackTagAudit?>(null) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDenied = false
            onScanDeviceLibrary()
        } else {
            permissionDenied = true
        }
    }

    val multiFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportAudioFiles(uris)
        }
    }

    val matchedByTrackId = remember(scanHistory) {
        val map = mutableMapOf<String, Pair<SampleAnalysisResult, LibraryTrackMatch>>()
        scanHistory.forEach { scan ->
            scan.libraryMatches.forEach { match ->
                if (!map.containsKey(match.trackId)) {
                    map[match.trackId] = scan to match
                }
            }
        }
        map
    }

    val auditByTrackId = remember(tagAudits) {
        tagAudits.associateBy { it.track.id }
    }
    val tracksNeedingCleanup = remember(tagAudits) {
        tagAudits.count { !it.isClean }
    }
    val matchedCount = remember(allTracks, matchedByTrackId) {
        allTracks.count { it.id in matchedByTrackId }
    }

    val activeEdit = editingAudit
    if (activeEdit != null) {
        TagEditorDialog(
            audit = activeEdit,
            onDismiss = { editingAudit = null },
            onSaveTags = { newTitle, newArtist, newAlbum ->
                onUpdateTrackTags(activeEdit.track, newTitle, newArtist, newAlbum)
            },
            onAiIdentifyTrack = onAiIdentifyTrackTags
        )
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(max = 700.dp)
                .fillMaxSize()
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.library_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.library_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.open_settings),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            // Scan & Import Action Row
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                requiredAudioPermission
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                permissionDenied = false
                                onScanDeviceLibrary()
                            } else {
                                audioPermissionLauncher.launch(requiredAudioPermission)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CrateCyan,
                            contentColor = StudioObsidian
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("scan_device_library_button")
                    ) {
                        Icon(
                            imageVector = if (allTracks.isEmpty()) Icons.Rounded.FolderOpen else Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (allTracks.isEmpty()) {
                                stringResource(R.string.scan_library)
                            } else {
                                stringResource(R.string.rescan_library)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = { multiFileLauncher.launch(arrayOf("audio/*")) },
                        modifier = Modifier.testTag("add_audio_files_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = StudioAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.add_audio_files))
                    }
                }
            }

            if (isScanning) {
                item {
                    LinearProgressIndicator(
                        color = CrateCyan,
                        trackColor = StudioSurfaceHigh,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Smart Zero-Touch Tag Health & One-Tap Auto-Fix Banner
            if (allTracks.isNotEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                (if (tracksNeedingCleanup > 0) StudioAmber else CrateCyan).copy(alpha = 0.45f),
                                MaterialTheme.shapes.medium
                            )
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoFixHigh,
                                        contentDescription = null,
                                        tint = if (tracksNeedingCleanup > 0) StudioAmber else CrateCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = if (tracksNeedingCleanup > 0) {
                                                "Tag Standardizer: $tracksNeedingCleanup track${if (tracksNeedingCleanup == 1) "" else "s"} need cleanup"
                                            } else {
                                                "All ${allTracks.size} tracks follow clean standard"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Fixes filenames, missing artist/album, casing & identifies unknowns",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = { onAutoFixAllTags(true) },
                                    enabled = tagFixState !is TagFixUiState.Running,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StudioAmber,
                                        contentColor = StudioObsidian
                                    ),
                                    modifier = Modifier.testTag("auto_fix_all_tags_button")
                                ) {
                                    Text(
                                        text = if (tracksNeedingCleanup > 0) "Auto-Fix All" else "Re-Check"
                                    )
                                }
                            }

                            when (tagFixState) {
                                is TagFixUiState.Running -> {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LinearProgressIndicator(
                                        color = StudioAmber,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = tagFixState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioAmber
                                    )
                                }
                                is TagFixUiState.Completed -> {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = tagFixState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CrateCyan
                                    )
                                }
                                is TagFixUiState.Error -> {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = tagFixState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                TagFixUiState.Idle -> Unit
                            }
                        }
                    }
                }
            }

            if (permissionDenied) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StudioSurfaceHigh),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.library_permission_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { audioPermissionLauncher.launch(requiredAudioPermission) },
                                    modifier = Modifier.testTag("retry_library_permission_button")
                                ) {
                                    Text(stringResource(R.string.grant_permission))
                                }
                                OutlinedButton(
                                    onClick = { multiFileLauncher.launch(arrayOf("audio/*")) }
                                ) {
                                    Text("Pick Files Instead")
                                }
                            }
                        }
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                item {
                    Surface(
                        color = StudioSurfaceHigh,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CrateCyan,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            // Search & Filter Controls
            if (allTracks.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("Search songs, artists, albums…") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search library"
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear search"
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CrateCyan,
                                unfocusedBorderColor = StudioOutline,
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("library_search_input")
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !showMatchedOnly,
                                onClick = { onToggleMatchedOnly(false) },
                                label = { Text("All (${allTracks.size})") },
                                modifier = Modifier.testTag("library_filter_all")
                            )
                            FilterChip(
                                selected = showMatchedOnly,
                                onClick = { onToggleMatchedOnly(true) },
                                label = { Text("Sample Matches ($matchedCount)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrateCyanContainer,
                                    selectedLabelColor = CrateCyan
                                ),
                                modifier = Modifier.testTag("library_filter_matched")
                            )
                        }
                    }
                }
            }

            // Empty / Indexed Track List
            if (allTracks.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioOutline.copy(alpha = 0.6f), MaterialTheme.shapes.large)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LibraryMusic,
                                contentDescription = null,
                                tint = CrateCyan,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No local tracks indexed yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Tap \"Scan Device Library\" to index and auto-clean your stored music, or \"Add Audio Files\" to import tracks directly.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (filteredTracks.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (showMatchedOnly) {
                                "No tracks matched your identified samples yet. Identify a clip on the Listen tab or run Deep-Scan on a result."
                            } else {
                                "No tracks match \"$searchQuery\"."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(filteredTracks, key = { it.id }) { track ->
                    val matchPair = matchedByTrackId[track.id]
                    val audit = auditByTrackId[track.id]
                    val isPlaying = isAudioPlaying && playingUri == track.uriString
                    LibraryTrackRow(
                        track = track,
                        audit = audit,
                        matchPair = matchPair,
                        isPlaying = isPlaying,
                        onPlayInWinamp = { onPlayInWinamp(track) },
                        onEditTags = {
                            if (audit != null) {
                                editingAudit = audit
                            }
                        },
                        onAnalyzeTrack = { onAnalyzeTrack(track) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun LibraryTrackRow(
    track: LibraryTrackEntity,
    audit: TrackTagAudit?,
    matchPair: Pair<SampleAnalysisResult, LibraryTrackMatch>?,
    isPlaying: Boolean,
    onPlayInWinamp: () -> Unit,
    onEditTags: () -> Unit,
    onAnalyzeTrack: () -> Unit
) {
    val isMatched = matchPair != null
    val needsTagCleanup = audit != null && !audit.isClean
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isMatched) CrateCyanContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface
        ),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isMatched) CrateCyan.copy(alpha = 0.55f) else StudioOutline.copy(alpha = 0.5f),
                shape = MaterialTheme.shapes.medium
            )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isMatched) CrateCyanContainer else StudioSurfaceHigh)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = if (isMatched) CrateCyan else StudioAmber,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.artist} • ${formatDurationMs(track.durationMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (needsTagCleanup && audit != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            color = StudioAmberContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = audit.issues.firstOrNull()?.label ?: "Tag Cleanup Ready",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioAmber,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onPlayInWinamp,
                    modifier = Modifier.testTag("play_library_${track.id}")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Playing in Winamp" else "Play ${track.title} in Winamp",
                        tint = if (isMatched) CrateCyan else MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = onEditTags,
                    modifier = Modifier.testTag("edit_tags_${track.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit tags for ${track.title}",
                        tint = if (needsTagCleanup) StudioAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onAnalyzeTrack,
                    modifier = Modifier.testTag("trace_library_${track.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Trace samples in ${track.title}",
                        tint = StudioAmber
                    )
                }
            }

            AnimatedVisibility(visible = matchPair != null) {
                if (matchPair != null) {
                    val (scan, match) = matchPair
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(CrateCyanContainer.copy(alpha = 0.45f))
                            .padding(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ElementBadgeChip(element = match.matchedElement)
                            Text(
                                text = "Linked to: ${scan.originalTrack.title}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrateCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (match.matchReason.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = match.matchReason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
            }
        }
    }
}
