package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ExternalUsageCategory
import com.example.data.model.SampleAnalysisResult
import com.example.ui.components.CueOrigin
import com.example.ui.components.ElementBadgeChip
import com.example.ui.components.MultiStemTimelineChart
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.components.StemLane
import com.example.ui.components.TimestampCue
import com.example.ui.components.TimestampCueBuilder
import com.example.ui.theme.CrateCyan
import com.example.ui.theme.CrateViolet
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioObsidian

@Composable
fun SampleBreakdownScreen(
    scanHistory: List<SampleAnalysisResult>,
    selectedScan: SampleAnalysisResult?,
    playingUri: String?,
    isAudioPlaying: Boolean,
    onSelectScan: (SampleAnalysisResult) -> Unit,
    onTogglePlayUri: (String?) -> Unit,
    onOpenFullDetails: (SampleAnalysisResult) -> Unit,
    onGoToListen: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeScan = selectedScan ?: scanHistory.firstOrNull()
    var selectedLane by remember(activeScan?.scanId) { mutableStateOf<StemLane?>(null) }
    var selectedCueId by remember(activeScan?.scanId) { mutableStateOf<String?>(null) }

    val (totalDurationSec, allCues) = remember(activeScan) {
        if (activeScan == null) 180 to emptyList()
        else TimestampCueBuilder.buildCues(activeScan)
    }

    val filteredCues = remember(allCues, selectedLane) {
        if (selectedLane == null) allCues else allCues.filter { it.lane == selectedLane }
    }

    val vocalCount = remember(allCues) { allCues.count { it.lane == StemLane.VOCALS } }
    val instrumentalCount = remember(allCues) { allCues.count { it.lane == StemLane.INSTRUMENTALS } }
    val drumsBassCount = remember(allCues) { allCues.count { it.lane == StemLane.DRUMS_BASS } }
    val djSampleCount = remember(activeScan) {
        if (activeScan == null) 0
        else activeScan.usedInTracks.size +
            activeScan.externalAppearances.count { it.category == ExternalUsageCategory.DJ_MIX_RADIO }
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
        ) {
            // Top Header
            item {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.breakdown_title),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.breakdown_subtitle),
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

            if (activeScan == null) {
                item {
                    EmptyBreakdownCard(onGoToListen = onGoToListen)
                }
            } else {
                // Track Switcher when multiple scans exist
                if (scanHistory.size > 1) {
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            scanHistory.take(12).forEach { scan ->
                                val isSelected = scan.scanId == activeScan.scanId
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { onSelectScan(scan) },
                                    label = {
                                        Text(
                                            text = "${scan.originalTrack.artist} – ${scan.originalTrack.title}",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StudioAmber.copy(alpha = 0.22f),
                                        selectedLabelColor = StudioAmber
                                    ),
                                    modifier = Modifier.testTag("breakdown_scan_chip_${scan.scanId}")
                                )
                            }
                        }
                    }
                }

                // Original Artist & Matched Track Hero Card
                item {
                    OriginalArtistHeroCard(
                        scan = activeScan,
                        djSampleCount = djSampleCount,
                        vocalCount = vocalCount,
                        instrumentalCount = instrumentalCount,
                        isPlayingSource = isAudioPlaying && playingUri == activeScan.sourceUriString,
                        onTogglePlaySource = { onTogglePlayUri(activeScan.sourceUriString) },
                        onOpenFullDetails = { onOpenFullDetails(activeScan) }
                    )
                }

                // Visual Vocal & Instrumental Timestamp Timeline
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeaderLabel(
                            title = "VOCAL & INSTRUMENTAL TIMELINE",
                            count = filteredCues.size,
                            accentColor = CrateCyan
                        )

                        MultiStemTimelineChart(
                            cues = filteredCues,
                            totalDurationSeconds = totalDurationSec,
                            selectedCueId = selectedCueId,
                            onSelectCue = { cue -> selectedCueId = cue.id },
                            modifier = Modifier.testTag("breakdown_timeline_chart")
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            StemFilterChip(
                                label = "All (${allCues.size})",
                                accent = CrateCyan,
                                selected = selectedLane == null,
                                onClick = { selectedLane = null },
                                testTag = "breakdown_filter_ALL"
                            )
                            StemFilterChip(
                                label = "Vocals ($vocalCount)",
                                accent = ElectricCoral,
                                selected = selectedLane == StemLane.VOCALS,
                                onClick = { selectedLane = StemLane.VOCALS },
                                testTag = "breakdown_filter_VOCALS"
                            )
                            StemFilterChip(
                                label = "Instrumentals ($instrumentalCount)",
                                accent = StudioAmber,
                                selected = selectedLane == StemLane.INSTRUMENTALS,
                                onClick = { selectedLane = StemLane.INSTRUMENTALS },
                                testTag = "breakdown_filter_INSTRUMENTALS"
                            )
                            StemFilterChip(
                                label = "Drums & Bass ($drumsBassCount)",
                                accent = CrateViolet,
                                selected = selectedLane == StemLane.DRUMS_BASS,
                                onClick = { selectedLane = StemLane.DRUMS_BASS },
                                testTag = "breakdown_filter_DRUMS_BASS"
                            )
                            StemFilterChip(
                                label = "Full Mix",
                                accent = CrateCyan,
                                selected = selectedLane == StemLane.FULL_MIX,
                                onClick = { selectedLane = StemLane.FULL_MIX },
                                testTag = "breakdown_filter_FULL_MIX"
                            )
                        }
                    }
                }

                // Chronological Timestamp Breakdown Rows
                if (filteredCues.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    MaterialTheme.shapes.medium
                                )
                        ) {
                            Text(
                                text = if (selectedLane != null) {
                                    "No ${selectedLane!!.label.lowercase()} cues logged for this track yet. Switch back to All to inspect every sample."
                                } else {
                                    "No timestamped sample cues were found for this scan yet. Tap \"Full Details\" to expand appearances."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(filteredCues, key = { it.id }) { cue ->
                        val isSelected = cue.id == selectedCueId
                        val isPlaying = cue.playableUri != null && isAudioPlaying && playingUri == cue.playableUri
                        TimestampCueRow(
                            cue = cue,
                            isSelected = isSelected,
                            isPlaying = isPlaying,
                            onClick = { selectedCueId = cue.id },
                            onTogglePlay = cue.playableUri?.let { uri -> { onTogglePlayUri(uri) } }
                        )
                    }
                }

                // Original Artists Sampled From Section
                if (activeScan.sampledFrom.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        SectionHeaderLabel(
                            title = "ORIGINAL ARTISTS SAMPLED",
                            count = activeScan.sampledFrom.size,
                            accentColor = ElectricCoral
                        )
                    }
                    items(activeScan.sampledFrom) { source ->
                        DjMatchCard(
                            title = source.title,
                            artist = source.artist,
                            originalCredit = "Original source • ${source.releaseYear.ifBlank { "Archive" }}",
                            album = source.album,
                            timestampHint = source.timestampHint.ifBlank { "Source Sample" },
                            element = source.elementSampled,
                            details = source.sampleDetails,
                            accent = ElectricCoral
                        )
                    }
                }

                // Matched DJ Samples & Remixes Section
                if (activeScan.usedInTracks.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        SectionHeaderLabel(
                            title = "MATCHED DJ SAMPLES & REMIXES",
                            count = activeScan.usedInTracks.size,
                            accentColor = StudioAmber
                        )
                    }
                    items(activeScan.usedInTracks) { rel ->
                        DjMatchCard(
                            title = rel.title,
                            artist = rel.artist,
                            originalCredit = "Samples ${activeScan.originalTrack.artist}",
                            album = listOf(rel.album, rel.releaseYear).filter { it.isNotBlank() }.joinToString(" • "),
                            timestampHint = rel.timestampHint.ifBlank { "Throughout" },
                            element = rel.elementSampled,
                            details = rel.sampleDetails,
                            accent = StudioAmber
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun OriginalArtistHeroCard(
    scan: SampleAnalysisResult,
    djSampleCount: Int,
    vocalCount: Int,
    instrumentalCount: Int,
    isPlayingSource: Boolean,
    onTogglePlaySource: () -> Unit,
    onOpenFullDetails: () -> Unit
) {
    val orig = scan.originalTrack
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, StudioAmber.copy(alpha = 0.45f), MaterialTheme.shapes.large)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            StudioAmber.copy(alpha = 0.14f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = StudioAmber.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (scan.recognized) "${orig.confidence.uppercase()} MATCH" else "UNRECOGNIZED",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = StudioAmber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (!scan.sourceUriString.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = onTogglePlaySource,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("breakdown_play_source_button")
                        ) {
                            Icon(
                                imageVector = if (isPlayingSource) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlayingSource) "Pause clip" else "Play clip",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isPlayingSource) "Pause" else "Play Clip")
                        }
                    }
                }

                Column {
                    Text(
                        text = orig.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Original Artist: ${orig.artist}",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioAmber,
                        fontWeight = FontWeight.SemiBold
                    )
                    val meta = listOf(orig.album, orig.releaseYear, orig.genre, orig.bpmOrKey)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Compact Metrics Strip
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    BreakdownStatPill(
                        icon = Icons.Rounded.Headphones,
                        label = "DJ Samples",
                        value = djSampleCount.toString(),
                        accent = StudioAmber,
                        modifier = Modifier.weight(1f)
                    )
                    BreakdownStatPill(
                        icon = Icons.Rounded.RecordVoiceOver,
                        label = "Vocals",
                        value = vocalCount.toString(),
                        accent = ElectricCoral,
                        modifier = Modifier.weight(1f)
                    )
                    BreakdownStatPill(
                        icon = Icons.Rounded.MusicNote,
                        label = "Instrumentals",
                        value = instrumentalCount.toString(),
                        accent = CrateCyan,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onOpenFullDetails,
                        modifier = Modifier.testTag("breakdown_open_full_details")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            tint = CrateCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Full Lineage & Media")
                    }
                }
            }
        }
    }
}

@Composable
private fun BreakdownStatPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = accent
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TimestampCueRow(
    cue: TimestampCue,
    isSelected: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onTogglePlay: (() -> Unit)?
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                cue.lane.accent.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) cue.lane.accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.medium
            )
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("timestamp_cue_${cue.id}")
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.padding(14.dp)
        ) {
            // Left Timestamp Badge & Stem Rail Dot
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(86.dp)
            ) {
                Surface(
                    color = cue.lane.accent.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = cue.lane.accent,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = cue.timestampLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = cue.lane.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = 26.dp)
                        .clip(CircleShape)
                        .background(cue.lane.accent.copy(alpha = 0.65f))
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Details Column
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ElementBadgeChip(element = cue.element)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = cue.origin.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = cue.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = when (cue.origin) {
                        CueOrigin.ORIGINAL_SOURCE -> "Original Artist: ${cue.artist}"
                        else -> "${cue.artist} • Orig: ${cue.originalArtistLabel}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = cue.lane.accent
                )

                if (cue.details.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = cue.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (onTogglePlay != null) {
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.testTag("play_cue_${cue.id}")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause ${cue.title}" else "Play ${cue.title}",
                        tint = CrateCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun DjMatchCard(
    title: String,
    artist: String,
    originalCredit: String,
    album: String,
    timestampHint: String,
    element: com.example.data.model.SampleElementType,
    details: String,
    accent: Color
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.4f), MaterialTheme.shapes.medium)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                ElementBadgeChip(element = element)
                Text(
                    text = timestampHint,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = accent
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$artist${if (album.isNotBlank()) " — $album" else ""}",
                style = MaterialTheme.typography.bodyMedium,
                color = accent
            )
            Text(
                text = originalCredit,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (details.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                )
            }
        }
    }
}

@Composable
private fun StemFilterChip(
    label: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accent.copy(alpha = 0.22f),
            selectedLabelColor = accent
        ),
        modifier = Modifier.testTag(testTag)
    )
}

@Composable
private fun EmptyBreakdownCard(onGoToListen: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                MaterialTheme.shapes.large
            )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(28.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(CrateCyan.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = CrateCyan,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "No Sample Breakdown Yet",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Listen to a song, hum a melody, or upload an audio clip to inspect matched DJ samples, original artists, and vocal/instrumental timestamps here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onGoToListen,
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioAmber,
                    contentColor = StudioObsidian
                ),
                modifier = Modifier.testTag("breakdown_go_listen_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Listen to Identify")
            }
        }
    }
}
