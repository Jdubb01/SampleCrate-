package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.data.local.AppSettings
import com.example.data.local.SampleCrateDatabase
import com.example.data.local.SettingsRepository
import com.example.data.remote.CloudCrateRepository
import com.example.ui.ListenUiState
import com.example.ui.SampleCrateViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.DubbWorxSplashScreen
import com.example.ui.auth.signOutFromSampleCrate
import com.example.ui.screens.CrateHistoryScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ListenScreen
import com.example.ui.screens.SampleBreakdownScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WinampPlayerScreen
import com.example.ui.theme.SampleCrateTheme
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberContainer
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val ROUTE_LISTEN = "listen"
private const val ROUTE_LIBRARY = "library"
private const val ROUTE_SAMPLES = "samples"
private const val ROUTE_PLAYER = "player"
private const val ROUTE_CRATE = "crate"
private const val ROUTE_SETTINGS = "settings"

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val settingsRepo = remember { SettingsRepository(applicationContext) }
            val rootSettings by settingsRepo.settingsFlow
                .collectAsStateWithLifecycle(initialValue = AppSettings())
            var showSplash by rememberSaveable { mutableStateOf(true) }

            SampleCrateTheme(
                darkTheme = rootSettings.darkTheme,
                dynamicColor = rootSettings.dynamicColor
            ) {
                Crossfade(targetState = showSplash, label = "splash_to_app") { displayingSplash ->
                    if (displayingSplash) {
                        DubbWorxSplashScreen(
                            onFinished = { showSplash = false }
                        )
                    } else {
                        SampleCrateAuthGate(settingsRepo = settingsRepo)
                    }
                }
            }
        }
    }
}

@Composable
fun SampleCrateAuthGate(settingsRepo: SettingsRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val activeUser = currentUser
    if (activeUser == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = activeUser.uid
        val displayName = activeUser.displayName?.takeIf { it.isNotBlank() }
            ?: activeUser.email?.substringBefore("@")
            ?: "Producer"

        key(uid) {
            val appContext = context.applicationContext
            val viewModel: SampleCrateViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val db = FirebaseFirestore.getInstance(
                            appContext.getString(R.string.firestore_database_id)
                        )
                        SampleCrateViewModel(
                            appContext = appContext,
                            database = SampleCrateDatabase.getInstance(appContext),
                            cloudRepo = CloudCrateRepository(db),
                            settingsRepo = settingsRepo,
                            currentUserId = uid
                        )
                    }
                }
            )
            SampleCrateApp(
                viewModel = viewModel,
                userDisplayName = displayName,
                userEmail = activeUser.email,
                onSignOut = {
                    signOutFromSampleCrate(
                        credentialManager = credentialManager,
                        scope = scope
                    )
                }
            )
        }
    }
}

@Composable
fun SampleCrateApp(
    viewModel: SampleCrateViewModel,
    userDisplayName: String,
    userEmail: String?,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isSettingsRoute = currentDestination?.route == ROUTE_SETTINGS

    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val winampState by viewModel.winampState.collectAsStateWithLifecycle()
    val listenState by viewModel.listenState.collectAsStateWithLifecycle()
    val isHumMode by viewModel.isHumMode.collectAsStateWithLifecycle()
    val humClueText by viewModel.humClueText.collectAsStateWithLifecycle()
    val hdInputQualityLabel by viewModel.hdInputQualityLabel.collectAsStateWithLifecycle()
    val deepScanState by viewModel.deepScanState.collectAsStateWithLifecycle()
    val expandState by viewModel.expandState.collectAsStateWithLifecycle()
    val tagFixState by viewModel.tagFixState.collectAsStateWithLifecycle()
    val libraryTracks by viewModel.libraryTracks.collectAsStateWithLifecycle()
    val filteredLibraryTracks by viewModel.filteredLibraryTracks.collectAsStateWithLifecycle()
    val tagAudits by viewModel.tagAudits.collectAsStateWithLifecycle()
    val scanHistory by viewModel.scanHistory.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
    val selectedDetailScan by viewModel.selectedDetailScan.collectAsStateWithLifecycle()
    val selectedBreakdownScan by viewModel.selectedBreakdownScan.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedElementFilter.collectAsStateWithLifecycle()
    val selectedExternalCategory by viewModel.selectedExternalCategory.collectAsStateWithLifecycle()
    val librarySearchQuery by viewModel.librarySearchQuery.collectAsStateWithLifecycle()
    val showMatchedOnly by viewModel.showMatchedOnlyInLibrary.collectAsStateWithLifecycle()
    val isScanningLibrary by viewModel.isScanningLibrary.collectAsStateWithLifecycle()
    val libraryStatusMessage by viewModel.libraryStatusMessage.collectAsStateWithLifecycle()
    val playingUri by viewModel.playingUri.collectAsStateWithLifecycle()
    val isAudioPlaying by viewModel.isAudioPlaying.collectAsStateWithLifecycle()

    val tabs = listOf(
        NavTab(ROUTE_LISTEN, R.string.nav_listen, Icons.Rounded.Mic, Icons.Outlined.Mic),
        NavTab(ROUTE_LIBRARY, R.string.nav_library, Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
        NavTab(ROUTE_SAMPLES, R.string.nav_samples, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
        NavTab(ROUTE_PLAYER, R.string.nav_player, Icons.Rounded.Equalizer, Icons.Outlined.Equalizer),
        NavTab(ROUTE_CRATE, R.string.nav_crate, Icons.Rounded.Album, Icons.Outlined.Album)
    )

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openSettings() {
        navController.navigate(ROUTE_SETTINGS) {
            launchSingleTop = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail && !isSettingsRoute) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = StudioAmber,
                                    selectedTextColor = StudioAmber,
                                    indicatorColor = StudioAmberContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && !isSettingsRoute) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = StudioAmber,
                                    selectedTextColor = StudioAmber,
                                    indicatorColor = StudioAmberContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_rail_${tab.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_LISTEN,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_LISTEN) {
                        ListenScreen(
                            listenState = listenState,
                            deepScanState = deepScanState,
                            expandState = expandState,
                            isHumMode = isHumMode,
                            humClueText = humClueText,
                            hdInputQualityLabel = hdInputQualityLabel,
                            maxCaptureSeconds = appSettings.maxCaptureSeconds,
                            libraryTrackCount = libraryTracks.size,
                            selectedFilter = selectedFilter,
                            selectedExternalCategory = selectedExternalCategory,
                            playingUri = playingUri,
                            isAudioPlaying = isAudioPlaying,
                            onToggleHumMode = viewModel::setHumMode,
                            onHumClueChange = viewModel::setHumClueText,
                            onStartListening = viewModel::startListening,
                            onStopListening = viewModel::stopListeningAndAnalyze,
                            onCancelListening = viewModel::cancelListening,
                            onPickAudioFile = viewModel::analyzePickedAudioUri,
                            onResetToListen = viewModel::resetToListen,
                            onSelectFilter = viewModel::setElementFilter,
                            onSelectExternalCategory = viewModel::setExternalCategoryFilter,
                            onSelectHumCandidate = { cand, uri ->
                                viewModel.selectHumCandidate(cand, uri, isFromDetailTab = false)
                            },
                            onTogglePlayUri = viewModel::toggleAudioPreview,
                            onScanDeviceLibrary = { navigateToTab(ROUTE_LIBRARY) },
                            onRunDeepScan = {
                                val current = (listenState as? ListenUiState.Success)?.result
                                if (current != null) {
                                    viewModel.runDeepAudioScan(current, isFromDetailTab = false)
                                }
                            },
                            onExpandAppearances = {
                                val current = (listenState as? ListenUiState.Success)?.result
                                if (current != null) {
                                    viewModel.expandAllAppearances(current, isFromDetailTab = false)
                                }
                            },
                            onOpenLibraryTab = { navigateToTab(ROUTE_LIBRARY) },
                            onOpenSettings = ::openSettings,
                            onOpenBreakdown = { scan ->
                                viewModel.openBreakdownScan(scan)
                                navigateToTab(ROUTE_SAMPLES)
                            }
                        )
                    }

                    composable(ROUTE_LIBRARY) {
                        LibraryScreen(
                            allTracks = libraryTracks,
                            filteredTracks = filteredLibraryTracks,
                            tagAudits = tagAudits,
                            tagFixState = tagFixState,
                            scanHistory = scanHistory,
                            searchQuery = librarySearchQuery,
                            showMatchedOnly = showMatchedOnly,
                            isScanning = isScanningLibrary,
                            statusMessage = libraryStatusMessage,
                            playingUri = playingUri,
                            isAudioPlaying = isAudioPlaying,
                            onSearchQueryChange = viewModel::setLibrarySearchQuery,
                            onToggleMatchedOnly = viewModel::setShowMatchedOnlyInLibrary,
                            onScanDeviceLibrary = viewModel::scanDeviceMediaLibrary,
                            onImportAudioFiles = viewModel::importAudioFilesToLibrary,
                            onAutoFixAllTags = viewModel::autoStandardizeLibrary,
                            onUpdateTrackTags = viewModel::updateTrackTags,
                            onAiIdentifyTrackTags = viewModel::aiIdentifyTrackTags,
                            onAnalyzeTrack = { track ->
                                viewModel.analyzeLibraryTrack(track) {
                                    navigateToTab(ROUTE_LISTEN)
                                }
                            },
                            onPlayInWinamp = { track ->
                                viewModel.playTrackInWinamp(track)
                                navigateToTab(ROUTE_PLAYER)
                            },
                            onOpenSettings = ::openSettings
                        )
                    }

                    composable(ROUTE_SAMPLES) {
                        SampleBreakdownScreen(
                            scanHistory = scanHistory,
                            selectedScan = selectedBreakdownScan,
                            playingUri = playingUri,
                            isAudioPlaying = isAudioPlaying,
                            onSelectScan = viewModel::openBreakdownScan,
                            onTogglePlayUri = viewModel::toggleAudioPreview,
                            onOpenFullDetails = { scan ->
                                viewModel.openDetailScan(scan)
                                navigateToTab(ROUTE_CRATE)
                            },
                            onGoToListen = { navigateToTab(ROUTE_LISTEN) },
                            onOpenSettings = ::openSettings
                        )
                    }

                    composable(ROUTE_PLAYER) {
                        WinampPlayerScreen(
                            playerState = winampState,
                            skinTheme = appSettings.winampSkin,
                            libraryTracks = libraryTracks,
                            onTogglePlayPause = viewModel::toggleWinampPlayPause,
                            onStop = viewModel::stopWinamp,
                            onNext = viewModel::nextWinampTrack,
                            onPrevious = viewModel::prevWinampTrack,
                            onSeekTo = viewModel::seekWinamp,
                            onToggleShuffle = viewModel::toggleWinampShuffle,
                            onCycleRepeat = viewModel::cycleWinampRepeat,
                            onCycleSpeed = viewModel::cycleWinampSpeed,
                            onToggleEq = viewModel::toggleWinampEq,
                            onSelectEqPreset = viewModel::selectWinampEqPreset,
                            onChangeEqBand = viewModel::setWinampEqBand,
                            onPlayTrack = viewModel::playTrackInWinamp,
                            onTraceTrack = { track ->
                                viewModel.analyzeLibraryTrack(track) {
                                    navigateToTab(ROUTE_LISTEN)
                                }
                            },
                            onScanLibrary = viewModel::scanDeviceMediaLibrary,
                            onImportAudioFiles = viewModel::importAudioFilesToLibrary,
                            onOpenSettings = ::openSettings
                        )
                    }

                    composable(ROUTE_CRATE) {
                        CrateHistoryScreen(
                            scanHistory = scanHistory,
                            cloudSyncState = cloudSyncState,
                            userDisplayName = userDisplayName,
                            selectedScan = selectedDetailScan,
                            libraryTrackCount = libraryTracks.size,
                            selectedFilter = selectedFilter,
                            selectedExternalCategory = selectedExternalCategory,
                            deepScanState = deepScanState,
                            expandState = expandState,
                            playingUri = playingUri,
                            isAudioPlaying = isAudioPlaying,
                            onOpenScan = viewModel::openDetailScan,
                            onCloseScan = viewModel::closeDetailScan,
                            onDeleteScan = viewModel::deleteHistoryScan,
                            onSignOut = onSignOut,
                            onSelectFilter = viewModel::setElementFilter,
                            onSelectExternalCategory = viewModel::setExternalCategoryFilter,
                            onSelectHumCandidate = { cand, uri ->
                                viewModel.selectHumCandidate(cand, uri, isFromDetailTab = true)
                            },
                            onTogglePlayUri = viewModel::toggleAudioPreview,
                            onScanDeviceLibrary = { navigateToTab(ROUTE_LIBRARY) },
                            onRunDeepScan = { scan ->
                                viewModel.runDeepAudioScan(scan, isFromDetailTab = true)
                            },
                            onExpandAppearances = { scan ->
                                viewModel.expandAllAppearances(scan, isFromDetailTab = true)
                            },
                            onOpenSettings = ::openSettings,
                            onOpenBreakdown = { scan ->
                                viewModel.openBreakdownScan(scan)
                                navigateToTab(ROUTE_SAMPLES)
                            }
                        )
                    }

                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(
                            settings = appSettings,
                            userDisplayName = userDisplayName,
                            userEmail = userEmail,
                            libraryTrackCount = libraryTracks.size,
                            onToggleDarkTheme = viewModel::setDarkTheme,
                            onToggleDynamicColor = viewModel::setDynamicColor,
                            onSelectSampleRate = viewModel::setHdSampleRateHz,
                            onTogglePreferRawMic = viewModel::setPreferUnprocessedMic,
                            onToggleAdaptiveGain = viewModel::setAdaptiveGainBoost,
                            onSelectMaxDuration = viewModel::setMaxCaptureSeconds,
                            onSelectWinampSkin = viewModel::setWinampSkin,
                            onSelectDefaultEqPreset = viewModel::selectWinampEqPreset,
                            onToggleAutoLoadWinamp = viewModel::setAutoLoadWinampQueue,
                            onToggleAutoStandardizeTags = viewModel::setAutoStandardizeTagsOnScan,
                            onRescanLibrary = viewModel::scanDeviceMediaLibrary,
                            onClearLibraryCache = viewModel::clearLocalLibraryCache,
                            onSignOut = onSignOut,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
