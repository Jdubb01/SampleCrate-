package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.audio.RepeatMode
import com.example.audio.WinampPlayerState
import com.example.data.local.EqPresetOption
import com.example.data.local.LibraryTrackEntity
import com.example.data.local.WinampSkinTheme
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.CrateCyan
import com.example.ui.theme.StudioAmber

private val WinampChassisTop = Color(0xFF2B2F3B)
private val WinampChassisBottom = Color(0xFF171920)
private val WinampLcdBg = Color(0xFF0A0D0B)
private val WinampBevelLight = Color(0xFF474E61)
private val WinampBevelDark = Color(0xFF101218)

@Composable
fun WinampPlayerScreen(
    playerState: WinampPlayerState,
    skinTheme: WinampSkinTheme,
    libraryTracks: List<LibraryTrackEntity>,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleEq: () -> Unit,
    onSelectEqPreset: (EqPresetOption) -> Unit,
    onChangeEqBand: (Int, Float) -> Unit,
    onPlayTrack: (LibraryTrackEntity) -> Unit,
    onTraceTrack: (LibraryTrackEntity) -> Unit,
    onScanLibrary: () -> Unit,
    onImportAudioFiles: (List<Uri>) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var eqExpanded by remember { mutableStateOf(true) }

    val requiredAudioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onScanLibrary()
    }

    val multiFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onImportAudioFiles(uris)
    }

    val phosphorColor = when (skinTheme) {
        WinampSkinTheme.CLASSIC_GREEN -> Color(0xFF22FF66)
        WinampSkinTheme.STUDIO_AMBER -> StudioAmber
        WinampSkinTheme.CYBER_CYAN -> CrateCyan
    }

    val displayQueue = if (playerState.queue.isNotEmpty()) playerState.queue else libraryTracks

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
        ) {
            // Top Header + Settings Menu Trigger
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.winamp_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.winamp_subtitle),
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

            // Classic Winamp Brushed-Metal Main Deck
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.verticalGradient(listOf(WinampChassisTop, WinampChassisBottom)))
                        .border(1.5.dp, WinampBevelLight, RoundedCornerShape(14.dp))
                        .padding(14.dp)
                        .testTag("winamp_main_deck")
                ) {
                    // Winamp Title Bar Strip
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF14161D))
                            .border(1.dp, WinampBevelLight.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.logo_dubbworx),
                                contentDescription = "DuBB WorX logo",
                                contentScale = ContentScale.Fit,
                                colorFilter = ColorFilter.tint(phosphorColor),
                                modifier = Modifier.size(width = 20.dp, height = 16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "WINAMP STUDIO DECK // DuBB WorX",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = phosphorColor
                            )
                        }
                        Text(
                            text = if (playerState.playing) "PLAY" else if (playerState.paused) "PAUSE" else "IDLE",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // LCD Readout + 18-Band Spectrum Visualizer
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Left: Phosphor Digital Timer + Spectrum Analyzer
                        Column(
                            modifier = Modifier
                                .weight(1.05f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(WinampLcdBg)
                                .border(1.5.dp, WinampBevelDark, RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = formatDurationMs(playerState.positionMs),
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = phosphorColor
                            )
                            Text(
                                text = "/ ${formatDurationMs(playerState.durationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = phosphorColor.copy(alpha = 0.65f)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            WinampSpectrumVisualizer(
                                bars = playerState.spectrumBars,
                                primaryColor = phosphorColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            )
                        }

                        // Right: Track Marquee + Tech Specs + Speed / EQ quick pills
                        Column(
                            verticalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .weight(1.35f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(WinampLcdBg)
                                .border(1.5.dp, WinampBevelDark, RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = playerState.currentTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = phosphorColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = playerState.currentArtist,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = Color(0xFFD1D5DB),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LcdSpecChip(label = playerState.currentMimeLabel, accent = phosphorColor)
                                LcdSpecChip(label = "STEREO", accent = phosphorColor)
                                LcdSpecChip(
                                    label = "${playerState.playbackSpeed}x",
                                    accent = StudioAmber,
                                    onClick = onCycleSpeed,
                                    modifier = Modifier.testTag("winamp_speed_chip")
                                )
                            }
                        }
                    }

                    if (!playerState.playbackError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = playerState.playbackError,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFF6B6B)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Scrub Seekbar
                    val safeDuration = playerState.durationMs.coerceAtLeast(1L).toFloat()
                    Slider(
                        value = playerState.positionMs.coerceIn(0L, playerState.durationMs.coerceAtLeast(0L)).toFloat(),
                        onValueChange = { onSeekTo(it.toLong()) },
                        valueRange = 0f..safeDuration,
                        enabled = playerState.durationMs > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = phosphorColor,
                            activeTrackColor = phosphorColor,
                            inactiveTrackColor = WinampLcdBg
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("winamp_seek_slider")
                    )

                    // Classic Winamp Transport Buttons (Prev, Play/Pause, Stop, Next, Shuffle, Repeat, EQ)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            WinampTransportButton(
                                icon = Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous track",
                                tint = Color.White,
                                onClick = onPrevious,
                                testTag = "winamp_prev_button"
                            )
                            WinampTransportButton(
                                icon = if (playerState.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playerState.playing) "Pause" else "Play",
                                tint = phosphorColor,
                                highlighted = true,
                                onClick = onTogglePlayPause,
                                testTag = "winamp_play_pause_button"
                            )
                            WinampTransportButton(
                                icon = Icons.Rounded.Stop,
                                contentDescription = "Stop playback",
                                tint = Color.White,
                                onClick = onStop,
                                testTag = "winamp_stop_button"
                            )
                            WinampTransportButton(
                                icon = Icons.Rounded.SkipNext,
                                contentDescription = "Next track",
                                tint = Color.White,
                                onClick = onNext,
                                testTag = "winamp_next_button"
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            WinampTransportButton(
                                icon = Icons.Rounded.Shuffle,
                                contentDescription = "Toggle shuffle",
                                tint = if (playerState.shuffleEnabled) phosphorColor else Color.Gray,
                                onClick = onToggleShuffle,
                                testTag = "winamp_shuffle_button"
                            )
                            WinampTransportButton(
                                icon = if (playerState.repeatMode == RepeatMode.ONE) {
                                    Icons.Rounded.RepeatOne
                                } else {
                                    Icons.Rounded.Repeat
                                },
                                contentDescription = "Repeat mode ${playerState.repeatMode.shortLabel}",
                                tint = if (playerState.repeatMode != RepeatMode.OFF) phosphorColor else Color.Gray,
                                onClick = onCycleRepeat,
                                testTag = "winamp_repeat_button"
                            )
                            WinampTransportButton(
                                icon = Icons.Rounded.Equalizer,
                                contentDescription = "Toggle Equalizer Panel",
                                tint = if (eqExpanded) StudioAmber else Color.Gray,
                                onClick = { eqExpanded = !eqExpanded },
                                testTag = "winamp_toggle_eq_panel"
                            )
                        }
                    }

                    // Active Track Sample Trace Quick Button
                    val activeTrack = playerState.currentTrack
                    if (activeTrack != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { onTraceTrack(activeTrack) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("winamp_trace_active_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = StudioAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Trace Samples in \"${activeTrack.title}\"",
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Expandable 5-Band Hardware Equalizer Deck
            item {
                AnimatedVisibility(visible = eqExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.verticalGradient(listOf(WinampChassisTop, WinampChassisBottom)))
                            .border(1.5.dp, WinampBevelLight, RoundedCornerShape(14.dp))
                            .padding(14.dp)
                            .testTag("winamp_eq_deck")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "GRAPHIC EQUALIZER (5-BAND)",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = phosphorColor
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (playerState.eqEnabled) "ON" else "BYPASS",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (playerState.eqEnabled) phosphorColor else Color.Gray
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Switch(
                                    checked = playerState.eqEnabled,
                                    onCheckedChange = { onToggleEq() },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = WinampLcdBg,
                                        checkedTrackColor = phosphorColor
                                    ),
                                    modifier = Modifier.testTag("winamp_eq_switch")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            EqPresetOption.entries.forEach { preset ->
                                val selected = playerState.activePreset == preset
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectEqPreset(preset) },
                                    label = {
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = phosphorColor.copy(alpha = 0.22f),
                                        selectedLabelColor = phosphorColor,
                                        containerColor = WinampLcdBg,
                                        labelColor = Color(0xFFCBD5E1)
                                    ),
                                    modifier = Modifier.testTag("winamp_eq_preset_${preset.name}")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // 5 Band Sliders
                        playerState.eqBands.forEach { band ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = band.centerFreqLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFFE2E8F0),
                                    modifier = Modifier.width(54.dp)
                                )
                                Slider(
                                    value = band.levelRatio,
                                    onValueChange = { onChangeEqBand(band.index, it) },
                                    valueRange = -1f..1f,
                                    enabled = playerState.eqEnabled,
                                    colors = SliderDefaults.colors(
                                        thumbColor = if (playerState.eqEnabled) phosphorColor else Color.Gray,
                                        activeTrackColor = phosphorColor,
                                        inactiveTrackColor = WinampLcdBg
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("winamp_eq_band_${band.index}")
                                )
                                val dbApprox = (band.levelRatio * 15f).toInt()
                                Text(
                                    text = if (dbApprox > 0) "+${dbApprox}dB" else "${dbApprox}dB",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = phosphorColor,
                                    modifier = Modifier.width(46.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Playlist Window Header
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = phosphorColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "PLAYLIST QUEUE (${displayQueue.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { multiFileLauncher.launch(arrayOf("audio/*")) },
                            modifier = Modifier.testTag("winamp_add_files_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add")
                        }
                        Button(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    requiredAudioPermission
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) onScanLibrary() else audioPermissionLauncher.launch(requiredAudioPermission)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = phosphorColor,
                                contentColor = Color(0xFF0A0D0B)
                            ),
                            modifier = Modifier.testTag("winamp_load_library_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Load Library")
                        }
                    }
                }
            }

            if (displayQueue.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(22.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = phosphorColor,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Playlist is empty",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tap \"Load Library\" to pull your device songs or \"Add\" to queue local audio files.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(displayQueue, key = { _, t -> t.id }) { idx, track ->
                    val isCurrent = playerState.activeUri == track.uriString
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isCurrent) WinampLcdBg else MaterialTheme.colorScheme.surface
                            )
                            .border(
                                1.dp,
                                if (isCurrent) phosphorColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onPlayTrack(track) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("winamp_queue_item_${track.id}")
                    ) {
                        Text(
                            text = String.format(java.util.Locale.US, "%02d.", idx + 1),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            color = if (isCurrent) phosphorColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(34.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isCurrent) phosphorColor else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${track.artist} • ${track.album}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isCurrent) phosphorColor.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = formatDurationMs(track.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (isCurrent) phosphorColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(
                            onClick = { onTraceTrack(track) },
                            modifier = Modifier.testTag("winamp_trace_queue_${track.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Identify samples in ${track.title}",
                                tint = StudioAmber,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun WinampSpectrumVisualizer(
    bars: List<Float>,
    primaryColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val count = bars.size.coerceAtLeast(1)
        val gapX = 3.dp.toPx()
        val colWidth = ((size.width - gapX * (count - 1)) / count).coerceAtLeast(2.dp.toPx())
        val segments = 8
        val gapY = 2.dp.toPx()
        val segHeight = ((size.height - gapY * (segments - 1)) / segments).coerceAtLeast(1.5.dp.toPx())

        bars.forEachIndexed { colIdx, value ->
            val litCount = (value.coerceIn(0f, 1f) * segments).toInt().coerceIn(0, segments)
            val x = colIdx * (colWidth + gapX)
            for (seg in 0 until segments) {
                val y = size.height - (seg + 1) * segHeight - seg * gapY
                val isLit = seg < litCount
                val segColor = when {
                    !isLit -> primaryColor.copy(alpha = 0.08f)
                    seg >= segments - 2 -> Color(0xFFFF4D4D)
                    seg >= segments - 4 -> Color(0xFFFACC15)
                    else -> primaryColor
                }
                drawRoundRect(
                    color = segColor,
                    topLeft = Offset(x, y),
                    size = Size(colWidth, segHeight),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun WinampTransportButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String,
    highlighted: Boolean = false
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlighted) WinampBevelLight.copy(alpha = 0.45f) else WinampLcdBg)
            .border(1.dp, WinampBevelLight.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun LcdSpecChip(
    label: String,
    accent: Color,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(4.dp),
        modifier = if (onClick != null) {
            modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable(onClick = onClick)
        } else {
            modifier
        }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = accent,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}
