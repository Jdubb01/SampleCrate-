package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.ExternalUsageCategory
import com.example.data.model.HumCandidate
import com.example.data.model.SampleElementType
import com.example.ui.DeepScanUiState
import com.example.ui.ExpandAppearancesUiState
import com.example.ui.ListenUiState
import com.example.ui.components.LiveWaveformStrip
import com.example.ui.components.VinylPulseOrb
import com.example.ui.theme.CrateCyan
import com.example.ui.theme.CrateCyanContainer
import com.example.ui.theme.CrateViolet
import com.example.ui.theme.CrateVioletContainer
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.ElectricCoralContainer
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberContainer
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import java.util.Locale

@Composable
fun ListenScreen(
    listenState: ListenUiState,
    deepScanState: DeepScanUiState,
    expandState: ExpandAppearancesUiState,
    isHumMode: Boolean,
    humClueText: String,
    hdInputQualityLabel: String,
    maxCaptureSeconds: Int,
    libraryTrackCount: Int,
    selectedFilter: SampleElementType?,
    selectedExternalCategory: ExternalUsageCategory?,
    playingUri: String?,
    isAudioPlaying: Boolean,
    onToggleHumMode: (Boolean) -> Unit,
    onHumClueChange: (String) -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onCancelListening: () -> Unit,
    onPickAudioFile: (Uri) -> Unit,
    onResetToListen: () -> Unit,
    onSelectFilter: (SampleElementType?) -> Unit,
    onSelectExternalCategory: (ExternalUsageCategory?) -> Unit,
    onSelectHumCandidate: (HumCandidate, String?) -> Unit,
    onTogglePlayUri: (String?) -> Unit,
    onScanDeviceLibrary: () -> Unit,
    onRunDeepScan: () -> Unit,
    onExpandAppearances: () -> Unit,
    onOpenLibraryTab: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBreakdown: (com.example.data.model.SampleAnalysisResult) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    if (listenState is ListenUiState.Success) {
        SampleDetailView(
            result = listenState.result,
            libraryTrackCount = libraryTrackCount,
            selectedFilter = selectedFilter,
            selectedExternalCategory = selectedExternalCategory,
            deepScanState = deepScanState,
            expandState = expandState,
            playingUri = playingUri,
            isAudioPlaying = isAudioPlaying,
            onSelectFilter = onSelectFilter,
            onSelectExternalCategory = onSelectExternalCategory,
            onSelectHumCandidate = { cand ->
                onSelectHumCandidate(cand, listenState.result.sourceUriString)
            },
            onTogglePlayUri = onTogglePlayUri,
            onScanDeviceLibrary = onScanDeviceLibrary,
            onRunDeepScan = onRunDeepScan,
            onExpandAppearances = onExpandAppearances,
            onBack = onResetToListen,
            onOpenBreakdown = { onOpenBreakdown(listenState.result) },
            modifier = modifier
        )
        return
    }

    var micPermissionDenied by remember { mutableStateOf(false) }
    var noMicHardwareMessage by remember { mutableStateOf(false) }
    val hasMicHardware = remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionDenied = false
            onStartListening()
        } else {
            micPermissionDenied = true
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onPickAudioFile(uri)
        }
    }

    val isListening = listenState is ListenUiState.Listening
    val isAnalyzing = listenState is ListenUiState.Analyzing
    val amplitudes = (listenState as? ListenUiState.Listening)?.amplitudes ?: emptyList()
    val elapsedSeconds = (listenState as? ListenUiState.Listening)?.elapsedSeconds ?: 0
    val liveQualityLabel = (listenState as? ListenUiState.Listening)?.qualityLabel ?: hdInputQualityLabel

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            // Atmospheric Hero Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(164.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_hero),
                    contentDescription = "Analog vinyl studio turntable",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    StudioObsidian.copy(alpha = 0.28f),
                                    StudioObsidian.copy(alpha = 0.72f),
                                    StudioObsidian
                                )
                            )
                        )
                )
                Column(
                    verticalArrangement = Arrangement.Bottom,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = StudioAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = CrateCyanContainer.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(50),
                                onClick = onOpenLibraryTab,
                                modifier = Modifier.testTag("hero_library_chip")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LibraryMusic,
                                        contentDescription = null,
                                        tint = CrateCyan,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "$libraryTrackCount tracks",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CrateCyan
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("open_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = stringResource(R.string.open_settings),
                                    tint = Color.White
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isHumMode) {
                            stringResource(R.string.hum_hero_title)
                        } else {
                            stringResource(R.string.listen_hero_title)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 20.dp)
            ) {
                // Mode Switcher: Listen to Audio vs It Goes Like This!!
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(StudioSurface)
                        .border(1.dp, StudioOutline.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                        .padding(4.dp)
                ) {
                    ModeSwitchPill(
                        label = stringResource(R.string.listen_mode_title),
                        icon = Icons.Rounded.GraphicEq,
                        selected = !isHumMode,
                        accentColor = StudioAmber,
                        containerColor = StudioAmberContainer,
                        enabled = !isListening && !isAnalyzing,
                        onClick = { onToggleHumMode(false) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_listen_pill")
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    ModeSwitchPill(
                        label = stringResource(R.string.hum_mode_title),
                        icon = Icons.Rounded.RecordVoiceOver,
                        selected = isHumMode,
                        accentColor = CrateViolet,
                        containerColor = CrateVioletContainer,
                        enabled = !isListening && !isAnalyzing,
                        onClick = { onToggleHumMode(true) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_hum_pill")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = if (isHumMode) {
                        stringResource(R.string.hum_hero_subtitle)
                    } else {
                        stringResource(R.string.listen_hero_subtitle)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                // Optional clue input when in "It Goes Like This!!" mode
                AnimatedVisibility(visible = isHumMode && !isListening && !isAnalyzing) {
                    OutlinedTextField(
                        value = humClueText,
                        onValueChange = onHumClueChange,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.hum_clue_hint),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = {
                            if (humClueText.isNotEmpty()) {
                                IconButton(onClick = { onHumClueChange("") }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear clue"
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CrateViolet,
                            unfocusedBorderColor = StudioOutline,
                            focusedContainerColor = StudioSurface,
                            unfocusedContainerColor = StudioSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .testTag("hum_clue_input")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // HD Audio Input Spec Pill
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .border(
                            1.dp,
                            (if (isHumMode) CrateViolet else StudioAmber).copy(alpha = 0.45f),
                            RoundedCornerShape(50)
                        )
                        .testTag("hd_mic_badge")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = if (isHumMode) CrateViolet else StudioAmber,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${liveQualityLabel.uppercase()} • STUDIO GAIN",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isHumMode) CrateViolet else StudioAmber,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Interactive Vinyl Pulse Orb
                VinylPulseOrb(
                    isListening = isListening,
                    isAnalyzing = isAnalyzing,
                    isHumMode = isHumMode,
                    amplitudes = amplitudes,
                    onClick = {
                        if (isListening) {
                            onStopListening()
                        } else if (!isAnalyzing) {
                            if (!hasMicHardware) {
                                noMicHardwareMessage = true
                            } else {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    micPermissionDenied = false
                                    noMicHardwareMessage = false
                                    onStartListening()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Live listening waveform & timer
                AnimatedVisibility(visible = isListening) {
                    val liveAccent = if (isHumMode) CrateViolet else ElectricCoral
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(StudioSurface)
                            .border(1.dp, liveAccent.copy(alpha = 0.45f), MaterialTheme.shapes.medium)
                            .padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Text(
                                    text = if (isHumMode) {
                                        stringResource(R.string.hum_listening_live)
                                    } else {
                                        stringResource(R.string.listening_live)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = liveAccent
                                )
                                Text(
                                    text = liveQualityLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "00:%02d / 00:%02d", elapsedSeconds, maxCaptureSeconds),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        LiveWaveformStrip(
                            amplitudes = amplitudes,
                            accentColor = liveAccent
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = onCancelListening,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cancel_listening_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.cancel))
                            }
                            Button(
                                onClick = onStopListening,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = liveAccent,
                                    contentColor = if (isHumMode) StudioObsidian else Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stop_and_identify_button")
                            ) {
                                Text(stringResource(R.string.tap_to_stop))
                            }
                        }
                    }
                }

                // Analyzing spinner card
                AnimatedVisibility(visible = isAnalyzing) {
                    val label = (listenState as? ListenUiState.Analyzing)?.sourceLabel ?: ""
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StudioSurface),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CrateCyan.copy(alpha = 0.45f), MaterialTheme.shapes.medium)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(18.dp)
                        ) {
                            CircularProgressIndicator(
                                color = CrateCyan,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(
                                    text = if (isHumMode) {
                                        stringResource(R.string.hum_analyzing)
                                    } else {
                                        stringResource(R.string.analyzing_audio)
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = CrateCyan
                                )
                                if (label.isNotBlank()) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // No microphone hardware fallback (e.g. some TVs / desktops)
                AnimatedVisibility(visible = noMicHardwareMessage && !isListening && !isAnalyzing) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StudioSurfaceHigh),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "No built-in microphone detected",
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioAmber
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Connect an external USB/Bluetooth microphone, or use \"Pick Audio File\" or \"My Library\" below to identify and trace samples.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Mic permission prompt
                AnimatedVisibility(visible = micPermissionDenied && !isListening && !isAnalyzing) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StudioSurfaceHigh),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = null,
                                    tint = StudioAmber
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.mic_permission_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.mic_permission_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                modifier = Modifier.testTag("grant_mic_button")
                            ) {
                                Text(stringResource(R.string.grant_permission))
                            }
                        }
                    }
                }

                // Error card
                if (listenState is ListenUiState.Error) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ElectricCoralContainer.copy(alpha = 0.6f)),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ElectricCoral.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = ElectricCoral
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Recognition Issue",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ElectricCoral
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = listenState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                onClick = onResetToListen,
                                modifier = Modifier.testTag("dismiss_error_button")
                            ) {
                                Text("Dismiss", color = StudioAmber)
                            }
                        }
                    }
                }

                if (!isListening && !isAnalyzing) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                            contentPadding = PaddingValues(vertical = 14.dp, horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_audio_file_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AudioFile,
                                contentDescription = null,
                                tint = StudioAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.pick_audio_file),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        OutlinedButton(
                            onClick = onOpenLibraryTab,
                            contentPadding = PaddingValues(vertical = 14.dp, horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_library_shortcut_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LibraryMusic,
                                contentDescription = null,
                                tint = CrateCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "My Library",
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeSwitchPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accentColor: Color,
    containerColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) containerColor else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
