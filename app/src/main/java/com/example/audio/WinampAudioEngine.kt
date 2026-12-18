package com.example.audio

import android.content.Context
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.audiofx.Equalizer
import android.net.Uri
import android.util.Log
import com.example.data.local.EqPresetOption
import com.example.data.local.LibraryTrackEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

private const val TAG = "WinampAudioEngine"
private const val SPECTRUM_BAND_COUNT = 18

enum class RepeatMode(val shortLabel: String) {
    OFF("OFF"),
    ALL("ALL"),
    ONE("ONE");

    fun next(): RepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }
}

data class EqBandState(
    val index: Int,
    val centerFreqLabel: String,
    val levelRatio: Float // -1f .. +1f mapped to hardware bandLevelRange
)

data class WinampPlayerState(
    val queue: List<LibraryTrackEntity> = emptyList(),
    val currentIndex: Int = -1,
    val activeUri: String? = null,
    val currentTitle: String = "WINAMP READY — SELECT A LIBRARY TRACK",
    val currentArtist: String = "SampleCrate Studio Deck",
    val currentMimeLabel: String = "48kHz",
    val playing: Boolean = false,
    val paused: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.ALL,
    val playbackSpeed: Float = 1.0f,
    val eqEnabled: Boolean = true,
    val activePreset: EqPresetOption = EqPresetOption.STUDIO_MASTER,
    val eqBands: List<EqBandState> = defaultEqBands(),
    val spectrumBars: List<Float> = List(SPECTRUM_BAND_COUNT) { 0.06f },
    val playbackError: String? = null
) {
    val currentTrack: LibraryTrackEntity?
        get() = queue.getOrNull(currentIndex)

    companion object {
        fun defaultEqBands(): List<EqBandState> {
            val labels = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
            val defaults = EqPresetOption.STUDIO_MASTER.bandFactors
            return labels.mapIndexed { idx, label ->
                EqBandState(index = idx, centerFreqLabel = label, levelRatio = defaults.getOrElse(idx) { 0f })
            }
        }
    }
}

class WinampAudioEngine(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private var mediaPlayer: MediaPlayer? = null
    private var equalizer: Equalizer? = null
    private var progressJob: Job? = null
    private var minEqMb: Short = -1500
    private var maxEqMb: Short = 1500

    private val _state = MutableStateFlow(WinampPlayerState())
    val state: StateFlow<WinampPlayerState> = _state.asStateFlow()

    fun syncQueueIfNeeded(tracks: List<LibraryTrackEntity>, autoLoad: Boolean) {
        if (!autoLoad) return
        val currentQueue = _state.value.queue
        if (currentQueue.isEmpty() && tracks.isNotEmpty()) {
            _state.update { it.copy(queue = tracks) }
        } else if (tracks.isNotEmpty() && currentQueue != tracks) {
            val activeUri = _state.value.activeUri
            val newIndex = if (activeUri != null) tracks.indexOfFirst { it.uriString == activeUri } else -1
            _state.update {
                it.copy(
                    queue = tracks,
                    currentIndex = newIndex
                )
            }
        }
    }

    fun playLibraryTrack(track: LibraryTrackEntity, fullQueue: List<LibraryTrackEntity>) {
        val queueToUse = if (fullQueue.isNotEmpty()) fullQueue else listOf(track)
        val index = queueToUse.indexOfFirst { it.id == track.id }.let { if (it >= 0) it else 0 }
        _state.update { it.copy(queue = queueToUse, currentIndex = index, playbackError = null) }
        startTrackInternal(queueToUse[index], index)
    }

    fun togglePlayUri(uriString: String?) {
        if (uriString.isNullOrBlank()) return
        val cur = _state.value
        if (cur.activeUri == uriString && cur.playing) {
            pause()
            return
        }
        if (cur.activeUri == uriString && cur.paused && mediaPlayer != null) {
            resume()
            return
        }
        val queueIdx = cur.queue.indexOfFirst { it.uriString == uriString }
        if (queueIdx >= 0) {
            startTrackInternal(cur.queue[queueIdx], queueIdx)
        } else {
            val transientTrack = LibraryTrackEntity(
                id = "uri_${uriString.hashCode()}",
                uriString = uriString,
                title = Uri.parse(uriString).lastPathSegment?.substringAfterLast("/") ?: "Audio Clip",
                artist = "SampleCrate Preview",
                album = "",
                durationMs = 0L,
                mimeType = "audio/*",
                sizeBytes = 0L,
                displayName = "Audio Clip",
                indexedAtMs = System.currentTimeMillis()
            )
            startTrackInternal(transientTrack, -1)
        }
    }

    fun togglePlayPause() {
        val cur = _state.value
        when {
            cur.playing -> pause()
            cur.paused && mediaPlayer != null -> resume()
            cur.currentIndex in cur.queue.indices -> startTrackInternal(cur.queue[cur.currentIndex], cur.currentIndex)
            cur.queue.isNotEmpty() -> startTrackInternal(cur.queue.first(), 0)
        }
    }

    fun pause() {
        runCatching {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
            _state.update {
                it.copy(
                    playing = false,
                    paused = true,
                    spectrumBars = List(SPECTRUM_BAND_COUNT) { 0.06f }
                )
            }
        }
    }

    fun resume() {
        val player = mediaPlayer ?: return
        runCatching {
            player.start()
            _state.update { it.copy(playing = true, paused = false, playbackError = null) }
            startTicker()
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        releaseAudioObjects()
        _state.update {
            it.copy(
                playing = false,
                paused = false,
                positionMs = 0L,
                spectrumBars = List(SPECTRUM_BAND_COUNT) { 0.06f }
            )
        }
    }

    fun seekTo(positionMs: Long) {
        val player = mediaPlayer ?: return
        val dur = _state.value.durationMs
        val target = positionMs.coerceIn(0L, if (dur > 0L) dur else Long.MAX_VALUE)
        runCatching {
            player.seekTo(target.toInt())
            _state.update { it.copy(positionMs = target) }
        }
    }

    fun playNext(fromAutoComplete: Boolean = false) {
        val cur = _state.value
        if (cur.queue.isEmpty()) {
            stop()
            return
        }
        if (fromAutoComplete && cur.repeatMode == RepeatMode.ONE && cur.currentIndex in cur.queue.indices) {
            startTrackInternal(cur.queue[cur.currentIndex], cur.currentIndex)
            return
        }
        val nextIndex = if (cur.shuffleEnabled && cur.queue.size > 1) {
            val candidates = cur.queue.indices.filter { it != cur.currentIndex }
            candidates.random()
        } else {
            val candidate = cur.currentIndex + 1
            if (candidate < cur.queue.size) {
                candidate
            } else if (!fromAutoComplete || cur.repeatMode == RepeatMode.ALL) {
                0
            } else {
                stop()
                return
            }
        }
        startTrackInternal(cur.queue[nextIndex], nextIndex)
    }

    fun playPrevious() {
        val cur = _state.value
        if (cur.queue.isEmpty()) return
        if (cur.positionMs > 3000L && mediaPlayer != null) {
            seekTo(0L)
            return
        }
        val prevIndex = if (cur.currentIndex <= 0) cur.queue.lastIndex else cur.currentIndex - 1
        startTrackInternal(cur.queue[prevIndex], prevIndex)
    }

    fun toggleShuffle() {
        _state.update { it.copy(shuffleEnabled = !it.shuffleEnabled) }
    }

    fun cycleRepeatMode() {
        _state.update { it.copy(repeatMode = it.repeatMode.next()) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        _state.update { it.copy(playbackSpeed = safeSpeed) }
        runCatching {
            val player = mediaPlayer ?: return
            if (player.isPlaying || _state.value.paused) {
                player.playbackParams = PlaybackParams().setSpeed(safeSpeed)
            }
        }
    }

    fun toggleEqEnabled() {
        val next = !_state.value.eqEnabled
        _state.update { it.copy(eqEnabled = next) }
        runCatching { equalizer?.enabled = next }
    }

    fun applyEqPreset(preset: EqPresetOption) {
        val currentBands = _state.value.eqBands
        val updatedBands = currentBands.mapIndexed { idx, band ->
            band.copy(levelRatio = preset.bandFactors.getOrElse(idx) { 0f })
        }
        _state.update {
            it.copy(
                activePreset = preset,
                eqBands = updatedBands
            )
        }
        pushBandLevelsToEqualizer(updatedBands)
    }

    fun setEqBandLevel(bandIndex: Int, levelRatio: Float) {
        val clamped = levelRatio.coerceIn(-1f, 1f)
        val updatedBands = _state.value.eqBands.map { band ->
            if (band.index == bandIndex) band.copy(levelRatio = clamped) else band
        }
        _state.update { it.copy(eqBands = updatedBands) }
        pushBandLevelsToEqualizer(updatedBands)
    }

    private fun startTrackInternal(track: LibraryTrackEntity, queueIndex: Int) {
        progressJob?.cancel()
        progressJob = null
        releaseAudioObjects()

        val parsed = runCatching { Uri.parse(track.uriString) }.getOrNull()
        if (parsed == null) {
            _state.update { it.copy(playbackError = "Invalid audio track URI.") }
            return
        }

        try {
            val player = MediaPlayer().apply {
                setDataSource(context, parsed)
                setOnCompletionListener {
                    playNext(fromAutoComplete = true)
                }
                setOnErrorListener { mp, _, _ ->
                    Log.w(TAG, "MediaPlayer playback error for ${track.title}")
                    runCatching { mp.release() }
                    mediaPlayer = null
                    _state.update {
                        it.copy(
                            playing = false,
                            paused = false,
                            playbackError = "Unable to play \"${track.title}\".",
                            spectrumBars = List(SPECTRUM_BAND_COUNT) { 0.06f }
                        )
                    }
                    true
                }
                prepare()
                if (_state.value.playbackSpeed != 1.0f) {
                    runCatching { playbackParams = PlaybackParams().setSpeed(_state.value.playbackSpeed) }
                }
                start()
            }

            mediaPlayer = player
            attachEqualizer(player.audioSessionId)

            val durMs = runCatching { player.duration.toLong() }.getOrDefault(track.durationMs)
                .let { if (it > 0L) it else track.durationMs }
            val mimeBadge = when {
                track.mimeType.contains("flac", ignoreCase = true) -> "FLAC"
                track.mimeType.contains("wav", ignoreCase = true) -> "WAV"
                track.mimeType.contains("mpeg", ignoreCase = true) -> "MP3"
                track.mimeType.contains("mp4", ignoreCase = true) || track.mimeType.contains("aac", ignoreCase = true) -> "AAC"
                else -> "PCM"
            }

            _state.update {
                it.copy(
                    currentIndex = queueIndex,
                    activeUri = track.uriString,
                    currentTitle = track.title.ifBlank { track.displayName },
                    currentArtist = track.artist.ifBlank { "Unknown Artist" },
                    currentMimeLabel = mimeBadge,
                    playing = true,
                    paused = false,
                    positionMs = 0L,
                    durationMs = durMs,
                    playbackError = null
                )
            }
            startTicker()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start Winamp playback for ${track.uriString}", e)
            releaseAudioObjects()
            _state.update {
                it.copy(
                    playing = false,
                    paused = false,
                    playbackError = e.localizedMessage ?: "Failed to play ${track.title}"
                )
            }
        }
    }

    private fun attachEqualizer(audioSessionId: Int) {
        runCatching {
            val eq = Equalizer(0, audioSessionId)
            val range = eq.bandLevelRange
            if (range != null && range.size >= 2) {
                minEqMb = range[0]
                maxEqMb = range[1]
            }
            val count = eq.numberOfBands.toInt().coerceIn(1, 5)
            val existingRatios = _state.value.eqBands.map { it.levelRatio }
            val bands = (0 until count).map { idx ->
                val centerKhzOrHz = eq.getCenterFreq(idx.toShort()) / 1000
                val label = if (centerKhzOrHz >= 1000) {
                    val khz = centerKhzOrHz / 1000f
                    if (khz % 1f == 0f) "${khz.toInt()}kHz" else String.format(java.util.Locale.US, "%.1fkHz", khz)
                } else {
                    "${centerKhzOrHz}Hz"
                }
                EqBandState(
                    index = idx,
                    centerFreqLabel = label,
                    levelRatio = existingRatios.getOrElse(idx) { 0f }
                )
            }
            eq.enabled = _state.value.eqEnabled
            equalizer = eq
            _state.update { it.copy(eqBands = bands) }
            pushBandLevelsToEqualizer(bands)
        }.onFailure {
            Log.w(TAG, "Hardware Equalizer unavailable on this session: ${it.message}")
        }
    }

    private fun pushBandLevelsToEqualizer(bands: List<EqBandState>) {
        val eq = equalizer ?: return
        runCatching {
            val mid = (maxEqMb + minEqMb) / 2f
            val halfSpan = (maxEqMb - minEqMb) / 2f
            val maxHardwareBand = eq.numberOfBands.toInt() - 1
            bands.forEach { band ->
                if (band.index in 0..maxHardwareBand) {
                    val targetMb = (mid + band.levelRatio * halfSpan).toInt()
                        .coerceIn(minEqMb.toInt(), maxEqMb.toInt())
                        .toShort()
                    eq.setBandLevel(band.index.toShort(), targetMb)
                }
            }
        }
    }

    private fun startTicker() {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            var phase = 0.0
            while (isActive && _state.value.playing) {
                val player = mediaPlayer
                val pos = runCatching { player?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)
                val dur = runCatching { player?.duration?.toLong() ?: 0L }.getOrDefault(0L)
                phase += 0.38 * _state.value.playbackSpeed

                val eqFactors = _state.value.eqBands
                val eqOn = _state.value.eqEnabled
                val bars = List(SPECTRUM_BAND_COUNT) { idx ->
                    val bandBucket = ((idx.toFloat() / SPECTRUM_BAND_COUNT) * eqFactors.size)
                        .toInt()
                        .coerceIn(0, (eqFactors.size - 1).coerceAtLeast(0))
                    val eqBoost = if (eqOn) {
                        1.0f + (eqFactors.getOrNull(bandBucket)?.levelRatio ?: 0f) * 0.32f
                    } else {
                        1.0f
                    }
                    // Organic multi-harmonic Winamp analyzer motion tilted toward bass/mids
                    val tilt = 1.05f - (idx.toFloat() / SPECTRUM_BAND_COUNT) * 0.35f
                    val wave = 0.42f +
                        0.28f * abs(sin(phase + idx * 0.52)).toFloat() +
                        0.18f * abs(sin(phase * 1.9 - idx * 0.31)).toFloat() +
                        Random.nextFloat() * 0.14f
                    (wave * tilt * eqBoost).coerceIn(0.08f, 1.0f)
                }

                _state.update { cur ->
                    cur.copy(
                        positionMs = pos.coerceAtLeast(0L),
                        durationMs = if (dur > 0L) dur else cur.durationMs,
                        spectrumBars = bars
                    )
                }
                delay(75L)
            }
        }
    }

    private fun releaseAudioObjects() {
        runCatching { equalizer?.release() }
        equalizer = null
        runCatching {
            if (mediaPlayer?.isPlaying == true) mediaPlayer?.stop()
        }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
    }
}
