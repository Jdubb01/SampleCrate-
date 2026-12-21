package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.SampleAnalysisRepository
import com.example.audio.AudioCaptureManager
import com.example.audio.AudioFileLoader
import com.example.audio.WinampAudioEngine
import com.example.audio.WinampPlayerState
import com.example.data.local.AppSettings
import com.example.data.local.EqPresetOption
import com.example.data.local.LibraryTrackEntity
import com.example.data.local.SampleCrateDatabase
import com.example.data.local.SettingsRepository
import com.example.data.local.TagStandardizer
import com.example.data.local.TrackTagAudit
import com.example.data.local.WinampSkinTheme
import com.example.data.model.AudioSourceType
import com.example.data.model.ExternalUsageCategory
import com.example.data.model.HumCandidate
import com.example.data.model.SampleAnalysisResult
import com.example.data.model.SampleElementType
import com.example.data.remote.CloudCrateRepository
import com.example.data.remote.CloudSyncState
import com.example.data.repository.SampleCrateRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "SampleCrateViewModel"

sealed interface ListenUiState {
    data object Idle : ListenUiState
    data class Listening(
        val amplitudes: List<Float>,
        val elapsedSeconds: Int,
        val qualityLabel: String = "HD 48kHz PCM"
    ) : ListenUiState

    data class Analyzing(val sourceLabel: String) : ListenUiState
    data class Success(val result: SampleAnalysisResult) : ListenUiState
    data class Error(val message: String) : ListenUiState
}

sealed interface DeepScanUiState {
    data object Idle : DeepScanUiState
    data class Scanning(val current: Int, val total: Int, val currentTrackTitle: String) : DeepScanUiState
    data class Completed(val message: String) : DeepScanUiState
    data class Error(val message: String) : DeepScanUiState
}

sealed interface ExpandAppearancesUiState {
    data object Idle : ExpandAppearancesUiState
    data object Loading : ExpandAppearancesUiState
    data class Completed(val message: String) : ExpandAppearancesUiState
    data class Error(val message: String) : ExpandAppearancesUiState
}

sealed interface TagFixUiState {
    data object Idle : TagFixUiState
    data class Running(val current: Int, val total: Int, val message: String) : TagFixUiState
    data class Completed(val message: String) : TagFixUiState
    data class Error(val message: String) : TagFixUiState
}

class SampleCrateViewModel(
    private val appContext: Context,
    database: SampleCrateDatabase,
    cloudRepo: CloudCrateRepository,
    private val settingsRepo: SettingsRepository,
    val currentUserId: String
) : ViewModel() {

    private val aiRepository = SampleAnalysisRepository()
    private val repository = SampleCrateRepository(
        context = appContext,
        dao = database.sampleCrateDao(),
        aiRepo = aiRepository,
        cloudRepo = cloudRepo
    )

    private val captureManager = AudioCaptureManager(
        context = appContext,
        scope = viewModelScope
    )
    private val winampEngine = WinampAudioEngine(
        context = appContext,
        scope = viewModelScope
    )

    private val _listenState = MutableStateFlow<ListenUiState>(ListenUiState.Idle)
    val listenState: StateFlow<ListenUiState> = _listenState.asStateFlow()

    private val _isHumMode = MutableStateFlow(false)
    val isHumMode: StateFlow<Boolean> = _isHumMode.asStateFlow()

    private val _humClueText = MutableStateFlow("")
    val humClueText: StateFlow<String> = _humClueText.asStateFlow()

    private val _deepScanState = MutableStateFlow<DeepScanUiState>(DeepScanUiState.Idle)
    val deepScanState: StateFlow<DeepScanUiState> = _deepScanState.asStateFlow()

    private val _expandState = MutableStateFlow<ExpandAppearancesUiState>(ExpandAppearancesUiState.Idle)
    val expandState: StateFlow<ExpandAppearancesUiState> = _expandState.asStateFlow()

    private val _tagFixState = MutableStateFlow<TagFixUiState>(TagFixUiState.Idle)
    val tagFixState: StateFlow<TagFixUiState> = _tagFixState.asStateFlow()

    private val _selectedDetailScan = MutableStateFlow<SampleAnalysisResult?>(null)
    val selectedDetailScan: StateFlow<SampleAnalysisResult?> = _selectedDetailScan.asStateFlow()

    private val _selectedBreakdownScan = MutableStateFlow<SampleAnalysisResult?>(null)
    val selectedBreakdownScan: StateFlow<SampleAnalysisResult?> = _selectedBreakdownScan.asStateFlow()

    private val _selectedElementFilter = MutableStateFlow<SampleElementType?>(null)
    val selectedElementFilter: StateFlow<SampleElementType?> = _selectedElementFilter.asStateFlow()

    private val _selectedExternalCategory = MutableStateFlow<ExternalUsageCategory?>(null)
    val selectedExternalCategory: StateFlow<ExternalUsageCategory?> = _selectedExternalCategory.asStateFlow()

    private val _librarySearchQuery = MutableStateFlow("")
    val librarySearchQuery: StateFlow<String> = _librarySearchQuery.asStateFlow()

    private val _showMatchedOnlyInLibrary = MutableStateFlow(false)
    val showMatchedOnlyInLibrary: StateFlow<Boolean> = _showMatchedOnlyInLibrary.asStateFlow()

    private val _isScanningLibrary = MutableStateFlow(false)
    val isScanningLibrary: StateFlow<Boolean> = _isScanningLibrary.asStateFlow()

    private val _libraryStatusMessage = MutableStateFlow<String?>(null)
    val libraryStatusMessage: StateFlow<String?> = _libraryStatusMessage.asStateFlow()

    val appSettings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val winampState: StateFlow<WinampPlayerState> = winampEngine.state

    val playingUri: StateFlow<String?> = winampEngine.state
        .map { it.activeUri }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val isAudioPlaying: StateFlow<Boolean> = winampEngine.state
        .map { it.playing }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val hdInputQualityLabel: StateFlow<String> = combine(
        captureManager.captureQualityLabel,
        appSettings
    ) { liveLabel, settings ->
        if (captureManager.isRecording.value) {
            liveLabel
        } else {
            val rateKhz = if (settings.hdSampleRateHz == 44_100) "44.1kHz" else "48kHz"
            val modeTag = if (settings.preferUnprocessedMic) "Raw" else "Auto"
            "HD $rateKhz $modeTag"
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "HD 48kHz Raw")

    val libraryTracks: StateFlow<List<LibraryTrackEntity>> = repository.libraryTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tagAudits: StateFlow<List<TrackTagAudit>> = libraryTracks
        .map { TagStandardizer.auditLibrary(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cloudSyncState: StateFlow<CloudSyncState> = repository.cloudScansFlow
        .map<List<SampleAnalysisResult>, CloudSyncState> { CloudSyncState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(CloudSyncState.Error(rootError.localizedMessage ?: "Failed to sync Sample Crate"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CloudSyncState.Loading)

    val scanHistory: StateFlow<List<SampleAnalysisResult>> = cloudSyncState
        .map { state ->
            when (state) {
                is CloudSyncState.Success -> state.scans
                else -> emptyList()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredLibraryTracks: StateFlow<List<LibraryTrackEntity>> = combine(
        libraryTracks,
        librarySearchQuery,
        showMatchedOnlyInLibrary,
        scanHistory
    ) { tracks, query, matchedOnly, history ->
        val matchedIds = history.flatMap { it.libraryMatches }.map { it.trackId }.toSet()
        tracks.filter { track ->
            val matchesFilter = !matchedOnly || track.id in matchedIds
            val q = query.trim()
            val matchesQuery = q.isBlank() ||
                track.title.contains(q, ignoreCase = true) ||
                track.artist.contains(q, ignoreCase = true) ||
                track.album.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.syncUserProfile()
        }

        viewModelScope.launch {
            val initialSettings = settingsRepo.settingsFlow.first()
            winampEngine.applyEqPreset(initialSettings.defaultEqPreset)
        }

        viewModelScope.launch {
            combine(libraryTracks, appSettings) { tracks, settings ->
                tracks to settings.autoLoadWinampQueue
            }.collect { (tracks, autoLoad) ->
                winampEngine.syncQueueIfNeeded(tracks, autoLoad)
            }
        }

        viewModelScope.launch {
            combine(
                captureManager.isRecording,
                captureManager.amplitudes,
                captureManager.elapsedSeconds,
                captureManager.captureQualityLabel
            ) { recording, amps, secs, quality ->
                if (recording) ListenUiState.Listening(amps, secs, quality) else null
            }.collect { liveState ->
                if (liveState != null) {
                    _listenState.value = liveState
                }
            }
        }
    }

    fun startListening() {
        winampEngine.stop()
        _deepScanState.value = DeepScanUiState.Idle
        _selectedElementFilter.value = null
        val settings = appSettings.value
        try {
            captureManager.startListening(
                sampleRateHz = settings.hdSampleRateHz,
                preferUnprocessed = settings.preferUnprocessedMic,
                adaptiveGainBoost = settings.adaptiveGainBoost,
                maxDurationSeconds = settings.maxCaptureSeconds,
                onMaxDurationReached = {
                    stopListeningAndAnalyze()
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Unable to start HD microphone recording", e)
            _listenState.value = ListenUiState.Error(
                e.localizedMessage ?: "Unable to access microphone. Check audio permissions and try again."
            )
        }
    }

    fun stopListeningAndAnalyze() {
        val humModeActive = _isHumMode.value
        val clueSnapshot = _humClueText.value.trim()
        val rateLabel = if (appSettings.value.hdSampleRateHz == 44_100) "44.1kHz" else "48kHz"
        viewModelScope.launch {
            _listenState.value = ListenUiState.Analyzing(
                if (humModeActive) "It Goes Like This!! (HD $rateLabel)" else "HD $rateLabel Captured Clip"
            )
            try {
                val captured = captureManager.stopListening()
                if (captured == null) {
                    _listenState.value = ListenUiState.Error(
                        if (humModeActive) {
                            "No melody was captured. Hum or sing closer to your phone mic for a few seconds."
                        } else {
                            "No audio was captured. Hold near the audio source for a few seconds and try again."
                        }
                    )
                    return@launch
                }
                val result = if (humModeActive) {
                    repository.analyzeHummedMelodyAndMatchLibrary(
                        captured = captured,
                        optionalClue = clueSnapshot
                    )
                } else {
                    repository.analyzeAudioAndMatchLibrary(
                        captured = captured,
                        sourceType = AudioSourceType.MIC
                    )
                }
                _listenState.value = ListenUiState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Audio recognition timed out", e)
                _listenState.value = ListenUiState.Error(
                    "Audio analysis timed out. Please check your connection and try a shorter clip."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to analyze captured audio", e)
                _listenState.value = ListenUiState.Error(
                    e.localizedMessage ?: "Failed to identify audio clip."
                )
            }
        }
    }

    fun cancelListening() {
        captureManager.cancelListening()
        _listenState.value = ListenUiState.Idle
    }

    fun analyzePickedAudioUri(uri: Uri) {
        winampEngine.stop()
        _deepScanState.value = DeepScanUiState.Idle
        _selectedElementFilter.value = null
        viewModelScope.launch {
            _listenState.value = ListenUiState.Analyzing("Selected Audio File")
            try {
                val loaded = AudioFileLoader.loadAudioForAi(
                    context = appContext,
                    uri = uri,
                    fallbackLabel = "Uploaded Audio"
                )
                if (loaded == null) {
                    _listenState.value = ListenUiState.Error(
                        "Could not read the selected audio file."
                    )
                    return@launch
                }
                val result = repository.analyzeAudioAndMatchLibrary(
                    captured = loaded,
                    sourceType = AudioSourceType.FILE
                )
                _listenState.value = ListenUiState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Audio file analysis timed out", e)
                _listenState.value = ListenUiState.Error(
                    "Audio analysis timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to analyze picked audio file", e)
                _listenState.value = ListenUiState.Error(
                    e.localizedMessage ?: "Failed to analyze audio file."
                )
            }
        }
    }

    fun analyzeLibraryTrack(track: LibraryTrackEntity, navigateToListenResult: () -> Unit) {
        winampEngine.stop()
        _deepScanState.value = DeepScanUiState.Idle
        _selectedElementFilter.value = null
        navigateToListenResult()
        viewModelScope.launch {
            _listenState.value = ListenUiState.Analyzing(track.title)
            try {
                val uri = Uri.parse(track.uriString)
                val loaded = AudioFileLoader.loadAudioForAi(
                    context = appContext,
                    uri = uri,
                    fallbackLabel = track.title
                )
                if (loaded == null) {
                    _listenState.value = ListenUiState.Error(
                        "Unable to read \"${track.title}\" from device storage."
                    )
                    return@launch
                }
                val hint = "${track.artist} - ${track.title} (${track.album})"
                val result = repository.analyzeAudioAndMatchLibrary(
                    captured = loaded,
                    sourceType = AudioSourceType.LIBRARY,
                    metadataHint = hint
                )
                _listenState.value = ListenUiState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Library track analysis timed out", e)
                _listenState.value = ListenUiState.Error(
                    "Analysis timed out for ${track.title}. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to analyze library track", e)
                _listenState.value = ListenUiState.Error(
                    e.localizedMessage ?: "Failed to analyze ${track.title}."
                )
            }
        }
    }

    fun scanDeviceMediaLibrary() {
        viewModelScope.launch {
            _isScanningLibrary.value = true
            _libraryStatusMessage.value = null
            try {
                val autoStd = appSettings.value.autoStandardizeTagsOnScan
                val tracks = repository.scanDeviceMediaLibrary(autoStandardize = autoStd)
                _libraryStatusMessage.value = if (tracks.isEmpty()) {
                    "No audio files found in MediaStore. Use \"Add Audio Files\" to pick local files directly."
                } else {
                    val stdSuffix = if (autoStd) " with standardized tags." else "."
                    "Indexed ${tracks.size} audio track${if (tracks.size == 1) "" else "s"}$stdSuffix"
                }
                refreshActiveResultLibraryMatches()
            } catch (e: SecurityException) {
                Log.w(TAG, "Missing audio permission for MediaStore scan", e)
                _libraryStatusMessage.value = "Audio library permission is required to scan MediaStore."
            } catch (e: Exception) {
                Log.e(TAG, "MediaStore scan failed", e)
                _libraryStatusMessage.value = e.localizedMessage ?: "Media library scan failed."
            } finally {
                _isScanningLibrary.value = false
            }
        }
    }

    fun importAudioFilesToLibrary(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isScanningLibrary.value = true
            try {
                val autoStd = appSettings.value.autoStandardizeTagsOnScan
                val total = repository.importAudioFilesToLibrary(uris, autoStandardize = autoStd)
                _libraryStatusMessage.value = "Added ${uris.size} file${if (uris.size == 1) "" else "s"} (${total.size} total in library)."
                refreshActiveResultLibraryMatches()
            } catch (e: Exception) {
                Log.e(TAG, "SAF import failed", e)
                _libraryStatusMessage.value = e.localizedMessage ?: "Failed to import audio files."
            } finally {
                _isScanningLibrary.value = false
            }
        }
    }

    // --- Smart Zero-Touch Tag Editor & Standardizer ---

    fun autoStandardizeLibrary(useAiForUnknowns: Boolean = true) {
        if (_tagFixState.value is TagFixUiState.Running) return
        viewModelScope.launch {
            _tagFixState.value = TagFixUiState.Running(0, 0, "Standardizing track tags…")
            try {
                val (ruleFixed, aiFixed) = repository.autoStandardizeAllTracks(
                    useAiForUnknowns = useAiForUnknowns
                ) { current, total, title ->
                    _tagFixState.value = TagFixUiState.Running(
                        current = current,
                        total = total,
                        message = "Identifying audio tags ($current/$total): $title"
                    )
                }
                val totalFixed = ruleFixed + aiFixed
                _tagFixState.value = TagFixUiState.Completed(
                    if (totalFixed == 0) {
                        "Your library tags already follow the clean standard."
                    } else {
                        "Cleaned $ruleFixed metadata tag${if (ruleFixed == 1) "" else "s"}" +
                            if (aiFixed > 0) " and identified $aiFixed missing track${if (aiFixed == 1) "" else "s"} via audio." else "."
                    }
                )
                refreshActiveResultLibraryMatches()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto-standardize tags failed", e)
                _tagFixState.value = TagFixUiState.Error(
                    e.localizedMessage ?: "Failed to standardize library tags."
                )
            }
        }
    }

    fun updateTrackTags(track: LibraryTrackEntity, title: String, artist: String, album: String) {
        viewModelScope.launch {
            repository.updateTrackTags(track, title, artist, album)
            _libraryStatusMessage.value = "Updated standardized tags for \"$title\"."
            refreshActiveResultLibraryMatches()
        }
    }

    suspend fun aiIdentifyTrackTags(track: LibraryTrackEntity): LibraryTrackEntity? {
        return repository.aiIdentifyTagsForTrack(track)
    }

    fun dismissTagFixMessage() {
        _tagFixState.value = TagFixUiState.Idle
    }

    fun clearLocalLibraryCache() {
        viewModelScope.launch {
            winampEngine.stop()
            repository.clearAllLibraryTracks()
            _libraryStatusMessage.value = "Cleared local media library index."
        }
    }

    private suspend fun refreshActiveResultLibraryMatches() {
        val currentListen = _listenState.value
        if (currentListen is ListenUiState.Success) {
            val updated = repository.recheckLibraryMatches(currentListen.result)
            _listenState.value = ListenUiState.Success(updated)
        }
        val currentDetail = _selectedDetailScan.value
        if (currentDetail != null) {
            _selectedDetailScan.value = repository.recheckLibraryMatches(currentDetail)
        }
    }

    fun runDeepAudioScan(targetScan: SampleAnalysisResult, isFromDetailTab: Boolean) {
        viewModelScope.launch {
            _deepScanState.value = DeepScanUiState.Scanning(0, 0, "Preparing audio index…")
            try {
                val beforeCount = targetScan.libraryMatches.size
                val updated = repository.deepScanLibraryTracks(
                    scan = targetScan,
                    maxTracksToScan = 12
                ) { current, total, title ->
                    _deepScanState.value = DeepScanUiState.Scanning(current, total, title)
                }
                if (isFromDetailTab) {
                    _selectedDetailScan.value = updated
                } else if (_listenState.value is ListenUiState.Success) {
                    _listenState.value = ListenUiState.Success(updated)
                }
                val added = updated.libraryMatches.size - beforeCount
                _deepScanState.value = DeepScanUiState.Completed(
                    if (added > 0) {
                        "Found $added additional track${if (added == 1) "" else "s"} containing this sample!"
                    } else {
                        "Deep scan complete — no additional audio matches found."
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deep library audio scan failed", e)
                _deepScanState.value = DeepScanUiState.Error(
                    e.localizedMessage ?: "Deep library scan failed."
                )
            }
        }
    }

    fun expandAllAppearances(targetScan: SampleAnalysisResult, isFromDetailTab: Boolean) {
        if (_expandState.value is ExpandAppearancesUiState.Loading) return
        viewModelScope.launch {
            _expandState.value = ExpandAppearancesUiState.Loading
            try {
                val (updated, addedCount) = repository.expandAllAppearances(targetScan)
                if (isFromDetailTab) {
                    _selectedDetailScan.value = updated
                } else if (_listenState.value is ListenUiState.Success) {
                    _listenState.value = ListenUiState.Success(updated)
                }
                _expandState.value = ExpandAppearancesUiState.Completed(
                    if (addedCount > 0) {
                        "Added $addedCount more placement${if (addedCount == 1) "" else "s"} across songs & media."
                    } else {
                        "All major known placements are already listed."
                    }
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Appearance expansion timed out", e)
                _expandState.value = ExpandAppearancesUiState.Error("Search timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to expand appearances", e)
                _expandState.value = ExpandAppearancesUiState.Error(
                    e.localizedMessage ?: "Failed to search for more places."
                )
            }
        }
    }

    fun openDetailScan(scan: SampleAnalysisResult) {
        _selectedElementFilter.value = null
        _selectedExternalCategory.value = null
        _deepScanState.value = DeepScanUiState.Idle
        _expandState.value = ExpandAppearancesUiState.Idle
        _selectedDetailScan.value = scan
    }

    fun openBreakdownScan(scan: SampleAnalysisResult) {
        _selectedBreakdownScan.value = scan
    }

    fun closeDetailScan() {
        _selectedDetailScan.value = null
        _deepScanState.value = DeepScanUiState.Idle
        _expandState.value = ExpandAppearancesUiState.Idle
    }

    fun deleteHistoryScan(scanId: String) {
        viewModelScope.launch {
            repository.deleteScan(scanId)
            if (_selectedDetailScan.value?.scanId == scanId) {
                _selectedDetailScan.value = null
            }
        }
    }

    fun removeLibraryTrack(trackId: String) {
        viewModelScope.launch {
            repository.removeLibraryTrack(trackId)
        }
    }

    fun setHumMode(enabled: Boolean) {
        if (_listenState.value is ListenUiState.Listening || _listenState.value is ListenUiState.Analyzing) {
            return
        }
        _isHumMode.value = enabled
    }

    fun setHumClueText(clue: String) {
        _humClueText.value = clue
    }

    fun selectHumCandidate(
        candidate: HumCandidate,
        sourceUriString: String?,
        isFromDetailTab: Boolean
    ) {
        winampEngine.stop()
        _deepScanState.value = DeepScanUiState.Idle
        _selectedElementFilter.value = null
        _selectedExternalCategory.value = null
        viewModelScope.launch {
            if (!isFromDetailTab) {
                _listenState.value = ListenUiState.Analyzing("${candidate.artist} – ${candidate.title}")
            }
            try {
                val result = repository.traceHumCandidateAndMatchLibrary(candidate, sourceUriString)
                if (isFromDetailTab) {
                    _selectedDetailScan.value = result
                } else {
                    _listenState.value = ListenUiState.Success(result)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to trace candidate song", e)
                if (!isFromDetailTab) {
                    _listenState.value = ListenUiState.Error(
                        e.localizedMessage ?: "Failed to load ${candidate.title}."
                    )
                }
            }
        }
    }

    fun setElementFilter(filter: SampleElementType?) {
        _selectedElementFilter.value = filter
    }

    fun setExternalCategoryFilter(category: ExternalUsageCategory?) {
        _selectedExternalCategory.value = category
    }

    fun setLibrarySearchQuery(query: String) {
        _librarySearchQuery.value = query
    }

    fun setShowMatchedOnlyInLibrary(matchedOnly: Boolean) {
        _showMatchedOnlyInLibrary.value = matchedOnly
    }

    // --- Winamp Player & Equalizer Controls ---

    fun toggleAudioPreview(uriString: String?) {
        winampEngine.togglePlayUri(uriString)
    }

    fun playTrackInWinamp(track: LibraryTrackEntity) {
        winampEngine.playLibraryTrack(track, libraryTracks.value)
    }

    fun toggleWinampPlayPause() = winampEngine.togglePlayPause()

    fun stopWinamp() = winampEngine.stop()

    fun nextWinampTrack() = winampEngine.playNext()

    fun prevWinampTrack() = winampEngine.playPrevious()

    fun seekWinamp(positionMs: Long) = winampEngine.seekTo(positionMs)

    fun toggleWinampShuffle() = winampEngine.toggleShuffle()

    fun cycleWinampRepeat() = winampEngine.cycleRepeatMode()

    fun cycleWinampSpeed() {
        val current = winampEngine.state.value.playbackSpeed
        val next = when {
            current < 0.9f -> 1.0f
            current < 1.15f -> 1.25f
            current < 1.4f -> 1.5f
            else -> 0.85f
        }
        winampEngine.setPlaybackSpeed(next)
    }

    fun toggleWinampEq() = winampEngine.toggleEqEnabled()

    fun selectWinampEqPreset(preset: EqPresetOption) {
        winampEngine.applyEqPreset(preset)
        viewModelScope.launch { settingsRepo.setDefaultEqPreset(preset) }
    }

    fun setWinampEqBand(bandIndex: Int, levelRatio: Float) {
        winampEngine.setEqBandLevel(bandIndex, levelRatio)
    }

    // --- Settings Persistence Controls ---

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setDarkTheme(enabled) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setDynamicColor(enabled) }
    }

    fun setHdSampleRateHz(sampleRateHz: Int) {
        viewModelScope.launch { settingsRepo.setHdSampleRateHz(sampleRateHz) }
    }

    fun setPreferUnprocessedMic(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setPreferUnprocessedMic(enabled) }
    }

    fun setAdaptiveGainBoost(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAdaptiveGainBoost(enabled) }
    }

    fun setMaxCaptureSeconds(seconds: Int) {
        viewModelScope.launch { settingsRepo.setMaxCaptureSeconds(seconds) }
    }

    fun setWinampSkin(skin: WinampSkinTheme) {
        viewModelScope.launch { settingsRepo.setWinampSkin(skin) }
    }

    fun setAutoLoadWinampQueue(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAutoLoadWinampQueue(enabled) }
    }

    fun setAutoStandardizeTagsOnScan(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAutoStandardizeTagsOnScan(enabled) }
    }

    fun resetToListen() {
        winampEngine.stop()
        _deepScanState.value = DeepScanUiState.Idle
        _expandState.value = ExpandAppearancesUiState.Idle
        _selectedElementFilter.value = null
        _selectedExternalCategory.value = null
        _listenState.value = ListenUiState.Idle
    }

    override fun onCleared() {
        super.onCleared()
        captureManager.cancelListening()
        winampEngine.stop()
    }
}
