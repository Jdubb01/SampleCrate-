package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ExternalUsageCategory
import com.example.data.model.HumCandidate
import com.example.data.model.SampleAnalysisResult
import com.example.data.model.SampleElementType
import com.example.ui.DeepScanUiState
import com.example.ui.ExpandAppearancesUiState
import com.example.ui.components.ExternalUsageCard
import com.example.ui.components.HumCandidateCard
import com.example.ui.components.LibraryMatchCard
import com.example.ui.components.SampleRelationCard
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.theme.CrateCyan
import com.example.ui.theme.CrateCyanContainer
import com.example.ui.theme.CrateViolet
import com.example.ui.theme.CrateVioletContainer
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberContainer
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh

@Composable
fun SampleDetailView(
    result: SampleAnalysisResult,
    libraryTrackCount: Int,
    selectedFilter: SampleElementType?,
    selectedExternalCategory: ExternalUsageCategory?,
    deepScanState: DeepScanUiState,
    expandState: ExpandAppearancesUiState,
    playingUri: String?,
    isAudioPlaying: Boolean,
    onSelectFilter: (SampleElementType?) -> Unit,
    onSelectExternalCategory: (ExternalUsageCategory?) -> Unit,
    onSelectHumCandidate: (HumCandidate) -> Unit,
    onTogglePlayUri: (String?) -> Unit,
    onScanDeviceLibrary: () -> Unit,
    onRunDeepScan: () -> Unit,
    onExpandAppearances: () -> Unit,
    onBack: () -> Unit,
    onOpenBreakdown: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val filteredUsedIn = remember(result.usedInTracks, selectedFilter) {
        if (selectedFilter == null) {
            result.usedInTracks
        } else {
            result.usedInTracks.filter { it.elementSampled == selectedFilter }
        }
    }

    val filteredExternal = remember(result.externalAppearances, selectedExternalCategory) {
        if (selectedExternalCategory == null) {
            result.externalAppearances
        } else {
            result.externalAppearances.filter { it.category == selectedExternalCategory }
        }
    }

    val filterOptions = remember(result.usedInTracks) {
        listOf(
            null to "All (${result.usedInTracks.size})",
            SampleElementType.INSTRUMENTALS to "Instrumentals",
            SampleElementType.VOCALS to "Vocals",
            SampleElementType.DRUMS to "Drums",
            SampleElementType.FULL_TRACK to "Full Track"
        )
    }

    val externalFilterOptions = remember(result.externalAppearances) {
        listOf(
            null to "All (${result.externalAppearances.size})",
            ExternalUsageCategory.FILM_TRAILER to "Film & Trailers",
            ExternalUsageCategory.TV_COMMERCIAL to "TV & Ads",
            ExternalUsageCategory.VIDEO_GAME to "Games",
            ExternalUsageCategory.DJ_MIX_RADIO to "DJ & Radio",
            ExternalUsageCategory.VIRAL_MEME_PODCAST to "Social & Podcasts"
        )
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .widthIn(max = 700.dp)
                .fillMaxSize()
        ) {
            // Top bar
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = result.sourceType.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioAmber
                        )
                        Text(
                            text = result.sourceLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    if (!result.sourceUriString.isNullOrBlank()) {
                        val isSourcePlaying = isAudioPlaying && playingUri == result.sourceUriString
                        OutlinedButton(
                            onClick = { onTogglePlayUri(result.sourceUriString) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("play_captured_clip_button")
                        ) {
                            Icon(
                                imageVector = if (isSourcePlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isSourcePlaying) "Pause clip" else "Play clip",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isSourcePlaying) "Pause" else "Play Clip")
                        }
                    }
                }
            }

            // Original Source Hero Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StudioAmber.copy(alpha = 0.4f), MaterialTheme.shapes.large)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        StudioAmberContainer.copy(alpha = 0.42f),
                                        StudioSurface
                                    )
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                SectionHeaderLabel(
                                    title = stringResource(R.string.original_track_label),
                                    accentColor = StudioAmber,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = if (result.recognized) StudioAmberContainer else StudioSurfaceHigh,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (result.recognized) {
                                            "${result.originalTrack.confidence} Confidence"
                                        } else {
                                            "Unrecognized"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (result.recognized) StudioAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = result.originalTrack.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = result.originalTrack.artist,
                                style = MaterialTheme.typography.titleLarge,
                                color = StudioAmber
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                val chips = listOfNotNull(
                                    result.originalTrack.album.takeIf { it.isNotBlank() },
                                    result.originalTrack.releaseYear.takeIf { it.isNotBlank() },
                                    result.originalTrack.genre.takeIf { it.isNotBlank() },
                                    result.originalTrack.bpmOrKey.takeIf { it.isNotBlank() }
                                )
                                chips.forEach { chipText ->
                                    Surface(
                                        color = StudioSurfaceHigh,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = chipText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            if (result.originalTrack.clipSummary.isNotBlank()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = result.originalTrack.clipSummary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                                )
                            }

                            if (result.melodyNotes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    color = CrateVioletContainer.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Melody heard: ${result.melodyNotes}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = CrateViolet,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            if (onOpenBreakdown != null) {
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedButton(
                                    onClick = onOpenBreakdown,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("detail_open_breakdown_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = StudioAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.open_breakdown),
                                        color = StudioAmber
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Runner-up melodic matches when using "It Goes Like This!!"
            if (result.humAlternatives.isNotEmpty()) {
                item {
                    SectionHeaderLabel(
                        title = stringResource(R.string.hum_alternatives_label),
                        count = result.humAlternatives.size,
                        accentColor = CrateViolet
                    )
                }
                items(result.humAlternatives) { candidate ->
                    HumCandidateCard(
                        candidate = candidate,
                        onTraceCandidate = { onSelectHumCandidate(candidate) }
                    )
                }
            }

            // Dedicated "In Your Media Library" section
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, CrateCyan.copy(alpha = 0.45f), MaterialTheme.shapes.large)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        SectionHeaderLabel(
                            title = stringResource(R.string.in_your_library_label),
                            count = result.libraryMatches.size,
                            accentColor = CrateCyan
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        if (libraryTrackCount == 0) {
                            Text(
                                text = "Your local music library has not been scanned yet. Scan your device library to see which of your songs contain this track or sound clip.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onScanDeviceLibrary,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CrateCyan,
                                    contentColor = StudioObsidian
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detail_scan_library_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.scan_library))
                            }
                        } else {
                            if (result.libraryMatches.isEmpty()) {
                                Text(
                                    text = "No metadata matches among $libraryTrackCount indexed local tracks yet. Run an AI audio deep-scan to inspect your audio files directly for instrumentals, vocals, or hidden sound clips.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    result.libraryMatches.forEach { match ->
                                        LibraryMatchCard(
                                            match = match,
                                            isPlaying = isAudioPlaying && playingUri == match.contentUriString,
                                            onTogglePlay = { onTogglePlayUri(match.contentUriString) }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            when (deepScanState) {
                                is DeepScanUiState.Scanning -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(CrateCyanContainer.copy(alpha = 0.45f))
                                            .padding(12.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.GraphicEq,
                                                contentDescription = null,
                                                tint = CrateCyan,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (deepScanState.total > 0) {
                                                    "Scanning ${deepScanState.current}/${deepScanState.total}: ${deepScanState.currentTrackTitle}"
                                                } else {
                                                    deepScanState.currentTrackTitle
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = CrateCyan
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        if (deepScanState.total > 0) {
                                            LinearProgressIndicator(
                                                progress = { deepScanState.current.toFloat() / deepScanState.total.toFloat() },
                                                color = CrateCyan,
                                                trackColor = StudioSurfaceHigh,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        } else {
                                            LinearProgressIndicator(
                                                color = CrateCyan,
                                                trackColor = StudioSurfaceHigh,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }

                                else -> {
                                    AnimatedVisibility(visible = deepScanState is DeepScanUiState.Completed) {
                                        if (deepScanState is DeepScanUiState.Completed) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(bottom = 8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = null,
                                                    tint = CrateCyan,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = deepScanState.message,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = CrateCyan
                                                )
                                            }
                                        }
                                    }
                                    if (deepScanState is DeepScanUiState.Error) {
                                        Text(
                                            text = deepScanState.message,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = ElectricCoral,
                                            modifier = Modifier.padding(bottom = 8.dp)
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onRunDeepScan,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("deep_scan_library_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = CrateCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.deep_scan_library),
                                            color = CrateCyan
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sampled From (Earlier source tracks that this clip samples)
            if (result.sampledFrom.isNotEmpty()) {
                item {
                    SectionHeaderLabel(
                        title = stringResource(R.string.sampled_from_label),
                        count = result.sampledFrom.size,
                        accentColor = ElectricCoral
                    )
                }
                items(result.sampledFrom) { relation ->
                    SampleRelationCard(
                        relation = relation,
                        isSourceSample = true
                    )
                }
            }

            // Used In / Sampled By (Tracks, DJs, Albums)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeaderLabel(
                        title = stringResource(R.string.used_in_label),
                        count = result.usedInTracks.size,
                        accentColor = StudioAmber
                    )
                    if (result.usedInTracks.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            filterOptions.forEach { (type, label) ->
                                val selected = selectedFilter == type
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectFilter(type) },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StudioAmberContainer,
                                        selectedLabelColor = StudioAmber
                                    ),
                                    modifier = Modifier.testTag("filter_${type?.name ?: "ALL"}")
                                )
                            }
                        }
                    }
                }
            }

            if (filteredUsedIn.isEmpty()) {
                item {
                    Surface(
                        color = StudioSurface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioOutline.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(StudioSurfaceHigh)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LibraryMusic,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = if (selectedFilter != null) {
                                    "No ${selectedFilter.displayLabel.lowercase()} samples found for this track. Switch filter to All."
                                } else {
                                    "No downstream DJ mixes or sampling tracks identified yet."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredUsedIn) { relation ->
                    SampleRelationCard(
                        relation = relation,
                        isSourceSample = false
                    )
                }
            }

            // ALL OTHER AUDIO, FILM, TV, GAMES & MEDIA
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeaderLabel(
                        title = stringResource(R.string.external_appearances_label),
                        count = result.externalAppearances.size,
                        accentColor = CrateViolet
                    )
                    if (result.externalAppearances.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            externalFilterOptions.forEach { (category, label) ->
                                val selected = selectedExternalCategory == category
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectExternalCategory(category) },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CrateVioletContainer,
                                        selectedLabelColor = CrateViolet
                                    ),
                                    modifier = Modifier.testTag("ext_filter_${category?.name ?: "ALL"}")
                                )
                            }
                        }
                    }
                }
            }

            if (filteredExternal.isEmpty()) {
                item {
                    Surface(
                        color = StudioSurface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioOutline.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(StudioSurfaceHigh)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = if (selectedExternalCategory != null) {
                                    "No ${selectedExternalCategory.displayLabel.lowercase()} appearances listed. Try All or tap Find More Places Used."
                                } else {
                                    "Tap \"Find More Places Used\" below to search across films, TV shows, commercials, video games, DJ radio sets, podcasts, and viral audio."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredExternal) { place ->
                    ExternalUsageCard(place = place)
                }
            }

            // Expand / Search All Places Used CTA
            if (result.recognized) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (expandState is ExpandAppearancesUiState.Completed) {
                            Text(
                                text = expandState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CrateViolet
                            )
                        } else if (expandState is ExpandAppearancesUiState.Error) {
                            Text(
                                text = expandState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ElectricCoral
                            )
                        }

                        OutlinedButton(
                            onClick = onExpandAppearances,
                            enabled = expandState !is ExpandAppearancesUiState.Loading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("expand_appearances_button")
                        ) {
                            if (expandState is ExpandAppearancesUiState.Loading) {
                                CircularProgressIndicator(
                                    color = CrateViolet,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Searching songs, films, TV, games & DJ sets…", color = CrateViolet)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.TravelExplore,
                                    contentDescription = null,
                                    tint = CrateViolet,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.expand_appearances), color = CrateViolet)
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
