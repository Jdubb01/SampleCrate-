package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppSettings
import com.example.data.local.EqPresetOption
import com.example.data.local.WinampSkinTheme
import com.example.ui.theme.CrateCyan
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.StudioAmber

@Composable
fun SettingsScreen(
    settings: AppSettings,
    userDisplayName: String,
    userEmail: String?,
    libraryTrackCount: Int,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onSelectSampleRate: (Int) -> Unit,
    onTogglePreferRawMic: (Boolean) -> Unit,
    onToggleAdaptiveGain: (Boolean) -> Unit,
    onSelectMaxDuration: (Int) -> Unit,
    onSelectWinampSkin: (WinampSkinTheme) -> Unit,
    onSelectDefaultEqPreset: (EqPresetOption) -> Unit,
    onToggleAutoLoadWinamp: (Boolean) -> Unit,
    onToggleAutoStandardizeTags: (Boolean) -> Unit,
    onRescanLibrary: () -> Unit,
    onClearLibraryCache: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(max = 700.dp)
                .fillMaxSize()
        ) {
            // Top Bar
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Studio mic, Winamp deck & tag automation",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 1. Account & Cloud Sync
            item {
                SettingsSectionCard(
                    title = "Account & Cloud Sync",
                    icon = Icons.Rounded.Person,
                    accentColor = CrateCyan
                ) {
                    Text(
                        text = userDisplayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!userEmail.isNullOrBlank()) {
                        Text(
                            text = userEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("settings_sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            tint = ElectricCoral,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.sign_out))
                    }
                }
            }

            // 2. HD Microphone & Audio Capture
            item {
                SettingsSectionCard(
                    title = "HD Microphone Input",
                    icon = Icons.Rounded.Mic,
                    accentColor = StudioAmber
                ) {
                    Text(
                        text = "PCM Capture Sample Rate",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(48_000 to "48 kHz HD", 44_100 to "44.1 kHz CD").forEach { (rate, label) ->
                            FilterChip(
                                selected = settings.hdSampleRateHz == rate,
                                onClick = { onSelectSampleRate(rate) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StudioAmber.copy(alpha = 0.2f),
                                    selectedLabelColor = StudioAmber
                                ),
                                modifier = Modifier.testTag("settings_sample_rate_$rate")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    SettingsSwitchRow(
                        title = "Unprocessed Raw Studio Mic",
                        subtitle = "Bypass phone voice filters so music harmonics stay sharp",
                        checked = settings.preferUnprocessedMic,
                        onCheckedChange = onTogglePreferRawMic,
                        testTag = "settings_raw_mic_switch"
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsSwitchRow(
                        title = "Adaptive Pre-Amp Gain",
                        subtitle = "Automatically boosts quiet or distant room recordings",
                        checked = settings.adaptiveGainBoost,
                        onCheckedChange = onToggleAdaptiveGain,
                        testTag = "settings_gain_boost_switch"
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Max Listening Window",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 45).forEach { seconds ->
                            FilterChip(
                                selected = settings.maxCaptureSeconds == seconds,
                                onClick = { onSelectMaxDuration(seconds) },
                                label = { Text("${seconds}s") },
                                modifier = Modifier.testTag("settings_duration_$seconds")
                            )
                        }
                    }
                }
            }

            // 3. Smart Zero-Touch Tag Standardizer
            item {
                SettingsSectionCard(
                    title = "Smart Tag Standardizer",
                    icon = Icons.Rounded.AutoFixHigh,
                    accentColor = CrateCyan
                ) {
                    SettingsSwitchRow(
                        title = "Zero-Touch Auto-Standardize on Scan",
                        subtitle = "Automatically strips .mp3 extensions, fixes Title Case, splits Artist - Title, and sets clean defaults during library scans",
                        checked = settings.autoStandardizeTagsOnScan,
                        onCheckedChange = onToggleAutoStandardizeTags,
                        testTag = "settings_auto_standardize_switch"
                    )
                }
            }

            // 4. Winamp Media Player Deck
            item {
                SettingsSectionCard(
                    title = "Winamp Player & Equalizer",
                    icon = Icons.Rounded.Equalizer,
                    accentColor = StudioAmber
                ) {
                    Text(
                        text = "Winamp Phosphor Skin",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        WinampSkinTheme.entries.forEach { skin ->
                            FilterChip(
                                selected = settings.winampSkin == skin,
                                onClick = { onSelectWinampSkin(skin) },
                                label = { Text(skin.label) },
                                modifier = Modifier.testTag("settings_skin_${skin.name}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Default 5-Band EQ Preset",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        EqPresetOption.entries.forEach { preset ->
                            FilterChip(
                                selected = settings.defaultEqPreset == preset,
                                onClick = { onSelectDefaultEqPreset(preset) },
                                label = { Text(preset.label) },
                                modifier = Modifier.testTag("settings_eq_${preset.name}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    SettingsSwitchRow(
                        title = "Auto-Load Library Playlist",
                        subtitle = "Keep Winamp playlist synced with your scanned device tracks",
                        checked = settings.autoLoadWinampQueue,
                        onCheckedChange = onToggleAutoLoadWinamp,
                        testTag = "settings_autoload_winamp_switch"
                    )
                }
            }

            // 5. Appearance
            item {
                SettingsSectionCard(
                    title = "Appearance",
                    icon = Icons.Rounded.Palette,
                    accentColor = CrateCyan
                ) {
                    SettingsSwitchRow(
                        title = "Studio Dark Mode",
                        subtitle = "Warm obsidian studio palette optimized for low-light crates",
                        checked = settings.darkTheme,
                        onCheckedChange = onToggleDarkTheme,
                        testTag = "settings_dark_theme_switch"
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsSwitchRow(
                        title = "Material You Dynamic Color",
                        subtitle = "Adapt app accents to your Android wallpaper palette",
                        checked = settings.dynamicColor,
                        onCheckedChange = onToggleDynamicColor,
                        testTag = "settings_dynamic_color_switch"
                    )
                }
            }

            // 6. Media Library Index Management
            item {
                SettingsSectionCard(
                    title = "Media Library Index ($libraryTrackCount tracks)",
                    icon = Icons.Rounded.GraphicEq,
                    accentColor = StudioAmber
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onRescanLibrary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_rescan_library_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Rescan Device")
                        }
                        OutlinedButton(
                            onClick = onClearLibraryCache,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCoral),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_clear_library_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear Index")
                        }
                    }
                }
            }

            // 7. About DuBBWorX
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                            MaterialTheme.shapes.medium
                        )
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.logo_dubbworx),
                            contentDescription = "DuBB WorX logo",
                            contentScale = ContentScale.Fit,
                            colorFilter = ColorFilter.tint(StudioAmber),
                            modifier = Modifier.size(width = 56.dp, height = 44.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Created and provided by DuBB WorX",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = StudioAmber
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "SampleCrate Studio Audio • v3.0",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    accentColor: androidx.compose.ui.graphics.Color,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                MaterialTheme.shapes.medium
            )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
