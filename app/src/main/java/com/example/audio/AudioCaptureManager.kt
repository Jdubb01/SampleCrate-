package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.math.tanh

private const val TAG = "AudioCaptureManager"
private const val MAX_INLINE_AUDIO_BYTES = 14 * 1024 * 1024 // Keep well below 20MB Gemini limit
private const val WAVEFORM_BARS = 40
private const val HD_SAMPLE_RATE = 48_000
private const val MAX_RECORDING_SECONDS = 45

data class CapturedAudio(
    val bytes: ByteArray,
    val mimeType: String,
    val fileUriString: String,
    val displayLabel: String,
    val durationSeconds: Int,
    val qualityLabel: String = "HD 48kHz PCM"
)

class AudioCaptureManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private var audioRecord: AudioRecord? = null
    private var fallbackMediaRecorder: MediaRecorder? = null
    private var recordJob: Job? = null
    private var pcmBufferStream: ByteArrayOutputStream? = null
    private var currentFile: File? = null
    private var startTimeMs: Long = 0L
    private var usingFallbackAac: Boolean = false

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _elapsedSeconds = MutableStateFlow(0)
    val elapsedSeconds: StateFlow<Int> = _elapsedSeconds.asStateFlow()

    private val _amplitudes = MutableStateFlow(List(WAVEFORM_BARS) { 0.08f })
    val amplitudes: StateFlow<List<Float>> = _amplitudes.asStateFlow()

    private val _captureQualityLabel = MutableStateFlow("HD 48kHz PCM")
    val captureQualityLabel: StateFlow<String> = _captureQualityLabel.asStateFlow()

    private var activeSampleRateHz: Int = HD_SAMPLE_RATE
    private var activeGainBoost: Boolean = true
    private var activeMaxSeconds: Int = MAX_RECORDING_SECONDS

    fun startListening(
        sampleRateHz: Int = HD_SAMPLE_RATE,
        preferUnprocessed: Boolean = true,
        adaptiveGainBoost: Boolean = true,
        maxDurationSeconds: Int = MAX_RECORDING_SECONDS,
        onMaxDurationReached: () -> Unit
    ) {
        if (_isRecording.value) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("RECORD_AUDIO permission is required to capture audio.")
        }
        cleanupCapture()
        activeSampleRateHz = if (sampleRateHz == 44_100) 44_100 else HD_SAMPLE_RATE
        activeGainBoost = adaptiveGainBoost
        activeMaxSeconds = maxDurationSeconds.coerceIn(15, MAX_RECORDING_SECONDS)

        val startedHd = tryStartHdAudioRecord(
            sampleRateHz = activeSampleRateHz,
            preferUnprocessed = preferUnprocessed,
            maxDurationSeconds = activeMaxSeconds,
            onMaxDurationReached = onMaxDurationReached
        )
        if (!startedHd) {
            Log.w(TAG, "HD AudioRecord unavailable on this device, falling back to AAC")
            startFallbackMediaRecorder(
                sampleRateHz = activeSampleRateHz,
                maxDurationSeconds = activeMaxSeconds,
                onMaxDurationReached = onMaxDurationReached
            )
        }
    }

    private fun tryStartHdAudioRecord(
        sampleRateHz: Int,
        preferUnprocessed: Boolean,
        maxDurationSeconds: Int,
        onMaxDurationReached: () -> Unit
    ): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val supportsUnprocessed = preferUnprocessed &&
            audioManager?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"

        val candidateSources = buildList {
            if (supportsUnprocessed) add(MediaRecorder.AudioSource.UNPROCESSED)
            add(MediaRecorder.AudioSource.CAMCORDER)
            add(MediaRecorder.AudioSource.MIC)
        }

        val minBuf = AudioRecord.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return false
        val bufferSize = max(minBuf * 4, sampleRateHz / 5 * 2) // >= 200ms buffer

        var initializedRecord: AudioRecord? = null
        var chosenSource = MediaRecorder.AudioSource.MIC

        for (source in candidateSources) {
            val candidate = runCatching {
                AudioRecord(
                    source,
                    sampleRateHz,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            }.getOrNull()

            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                initializedRecord = candidate
                chosenSource = source
                break
            } else {
                runCatching { candidate?.release() }
            }
        }

        val recorder = initializedRecord ?: return false

        val pcmOut = ByteArrayOutputStream(sampleRateHz * 2 * 10)
        val outputFile = File(context.cacheDir, "samplecrate_hd_${System.currentTimeMillis()}.wav")

        return try {
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                runCatching { recorder.release() }
                return false
            }

            audioRecord = recorder
            pcmBufferStream = pcmOut
            currentFile = outputFile
            usingFallbackAac = false
            startTimeMs = System.currentTimeMillis()
            _isRecording.value = true
            _elapsedSeconds.value = 0
            _amplitudes.value = List(WAVEFORM_BARS) { 0.08f }
            val rateLabel = if (sampleRateHz == 44_100) "44.1kHz" else "48kHz"
            _captureQualityLabel.value = if (chosenSource == MediaRecorder.AudioSource.UNPROCESSED) {
                "HD $rateLabel Raw PCM"
            } else {
                "HD $rateLabel PCM"
            }

            val shortChunk = ShortArray(2048) // ~42.6ms frames at 48kHz
            val byteChunk = ByteArray(shortChunk.size * 2)

            recordJob = scope.launch(Dispatchers.IO) {
                var lastMeterPushMs = 0L
                while (isActive && _isRecording.value) {
                    val readShorts = runCatching {
                        recorder.read(shortChunk, 0, shortChunk.size)
                    }.getOrDefault(-1)

                    if (readShorts > 0) {
                        var sumSquares = 0.0
                        var peak = 0
                        for (i in 0 until readShorts) {
                            val sample = shortChunk[i]
                            val sampleInt = sample.toInt()
                            sumSquares += sampleInt * sampleInt
                            val absVal = abs(sampleInt)
                            if (absVal > peak) peak = absVal
                            byteChunk[i * 2] = (sampleInt and 0xFF).toByte()
                            byteChunk[i * 2 + 1] = ((sampleInt ushr 8) and 0xFF).toByte()
                        }
                        synchronized(pcmOut) {
                            if (pcmOut.size() + readShorts * 2 <= MAX_INLINE_AUDIO_BYTES - 128) {
                                pcmOut.write(byteChunk, 0, readShorts * 2)
                            }
                        }

                        val now = System.currentTimeMillis()
                        if (now - lastMeterPushMs >= 55L) {
                            lastMeterPushMs = now
                            val rms = sqrt(sumSquares / readShorts)
                            // Blend RMS and peak for a responsive, sharp HD studio level meter
                            val blendedLevel = (rms * 0.72 + peak * 0.28) / 32767.0
                            val db = 20.0 * ln(blendedLevel + 0.0005) / ln(10.0)
                            val normalized = ((db + 58.0) / 54.0).toFloat().coerceIn(0.08f, 1.0f)
                            _amplitudes.value = _amplitudes.value.drop(1) + normalized
                        }
                    } else if (readShorts < 0) {
                        delay(15L)
                    }

                    val secs = ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt()
                    _elapsedSeconds.value = secs
                    if (secs >= maxDurationSeconds) {
                        withContext(Dispatchers.Main) {
                            onMaxDurationReached()
                        }
                        break
                    }
                }
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "HD AudioRecord startRecording failed", e)
            runCatching { recorder.release() }
            cleanupCapture()
            false
        }
    }

    private fun startFallbackMediaRecorder(
        sampleRateHz: Int,
        maxDurationSeconds: Int,
        onMaxDurationReached: () -> Unit
    ) {
        val outputFile = File(context.cacheDir, "samplecrate_hd_${System.currentTimeMillis()}.m4a")
        currentFile = outputFile
        usingFallbackAac = true
        val rateLabel = if (sampleRateHz == 44_100) "44.1kHz" else "48kHz"
        _captureQualityLabel.value = "HD $rateLabel 256kbps AAC"

        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        try {
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.CAMCORDER)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(sampleRateHz)
                setAudioEncodingBitRate(256_000)
                setOutputFile(outputFile.absolutePath)
                prepare()
                start()
            }
            fallbackMediaRecorder = recorder
            startTimeMs = System.currentTimeMillis()
            _isRecording.value = true
            _elapsedSeconds.value = 0
            _amplitudes.value = List(WAVEFORM_BARS) { 0.1f }

            recordJob = scope.launch(Dispatchers.Default) {
                while (isActive && _isRecording.value) {
                    val rawAmp = runCatching { fallbackMediaRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    val normalized = if (rawAmp <= 0) {
                        0.08f
                    } else {
                        val db = 20.0 * ln(rawAmp.toDouble() / 32767.0 + 0.001) / ln(10.0)
                        ((db + 54.0) / 54.0).toFloat().coerceIn(0.08f, 1.0f)
                    }
                    _amplitudes.value = _amplitudes.value.drop(1) + normalized

                    val secs = ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt()
                    _elapsedSeconds.value = secs
                    if (secs >= maxDurationSeconds) {
                        withContext(Dispatchers.Main) {
                            onMaxDurationReached()
                        }
                        break
                    }
                    delay(70L)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start fallback MediaRecorder", e)
            cleanupCapture()
            throw e
        }
    }

    suspend fun stopListening(): CapturedAudio? = withContext(Dispatchers.IO) {
        val durationSecs = max(1, ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt())
        _isRecording.value = false
        recordJob?.cancel()
        recordJob?.join()
        recordJob = null

        if (usingFallbackAac) {
            val recorder = fallbackMediaRecorder
            fallbackMediaRecorder = null
            try {
                recorder?.stop()
            } catch (e: Exception) {
                Log.w(TAG, "MediaRecorder stop error", e)
            } finally {
                runCatching { recorder?.release() }
            }

            val file = currentFile ?: return@withContext null
            if (!file.exists() || file.length() < 512L) return@withContext null

            val bytes = file.readBytes()
            return@withContext CapturedAudio(
                bytes = bytes,
                mimeType = "audio/mp4",
                fileUriString = Uri.fromFile(file).toString(),
                displayLabel = "Mic Capture HD (${durationSecs}s)",
                durationSeconds = durationSecs,
                qualityLabel = _captureQualityLabel.value
            )
        }

        val recorder = audioRecord
        audioRecord = null
        try {
            recorder?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "AudioRecord stop error", e)
        } finally {
            runCatching { recorder?.release() }
        }

        val pcmStream = pcmBufferStream
        pcmBufferStream = null
        val rawPcm = if (pcmStream != null) {
            synchronized(pcmStream) { pcmStream.toByteArray() }
        } else {
            ByteArray(0)
        }

        if (rawPcm.size < 4096) {
            currentFile?.delete()
            return@withContext null
        }

        val enhancedPcm = enhanceAndNormalizePcm16(rawPcm, applyAdaptiveGain = activeGainBoost)
        val wavBytes = wrapPcmAsWav(enhancedPcm, activeSampleRateHz, channels = 1, bitsPerSample = 16)

        val outFile = currentFile
        if (outFile != null) {
            runCatching {
                FileOutputStream(outFile).use { it.write(wavBytes) }
            }.onFailure {
                Log.w(TAG, "Failed writing WAV preview file", it)
            }
        }

        val actualDuration = max(1, (enhancedPcm.size / (activeSampleRateHz * 2)))
        CapturedAudio(
            bytes = wavBytes,
            mimeType = "audio/wav",
            fileUriString = outFile?.let { Uri.fromFile(it).toString() }.orEmpty(),
            displayLabel = "HD Mic Capture (${actualDuration}s)",
            durationSeconds = actualDuration,
            qualityLabel = _captureQualityLabel.value
        )
    }

    fun cancelListening() {
        _isRecording.value = false
        recordJob?.cancel()
        recordJob = null
        _elapsedSeconds.value = 0
        _amplitudes.value = List(WAVEFORM_BARS) { 0.08f }
        cleanupCapture()
        currentFile?.delete()
        currentFile = null
    }

    private fun cleanupCapture() {
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { fallbackMediaRecorder?.stop() }
        runCatching { fallbackMediaRecorder?.release() }
        fallbackMediaRecorder = null
        pcmBufferStream = null
    }

    /**
     * Removes DC offset and applies adaptive clean gain normalization with a soft limiter knee
     * so distant speakers and quiet hummed melodies arrive sharp and clear without clipping.
     */
    private fun enhanceAndNormalizePcm16(rawPcm: ByteArray, applyAdaptiveGain: Boolean): ByteArray {
        val sampleCount = rawPcm.size / 2
        if (sampleCount <= 0) return rawPcm

        val shortBuf = ByteBuffer.wrap(rawPcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val samples = ShortArray(sampleCount)
        shortBuf.get(samples)

        // 1. Compute DC offset
        var meanSum = 0.0
        for (i in 0 until sampleCount) {
            meanSum += samples[i].toDouble()
        }
        val dcOffset = meanSum / sampleCount

        // 2. Find peak magnitude after DC removal
        var peakAfterDc = 1.0
        for (i in 0 until sampleCount) {
            val centered = abs(samples[i].toDouble() - dcOffset)
            if (centered > peakAfterDc) peakAfterDc = centered
        }

        // 3. Adaptive gain: target ~84% full scale (-1.5 dBFS), capped at 10x (+20 dB) when enabled
        val targetPeak = 32767.0 * 0.84
        val gain = if (applyAdaptiveGain) (targetPeak / peakAfterDc).coerceIn(1.0, 10.0) else 1.0

        val outBytes = ByteArray(sampleCount * 2)
        for (i in 0 until sampleCount) {
            val scaled = ((samples[i].toDouble() - dcOffset) * gain) / 32767.0
            // Soft-knee limiter above 0.90 to avoid digital clipping on sharp transients
            val limited = if (abs(scaled) <= 0.90) {
                scaled
            } else {
                val sign = if (scaled >= 0.0) 1.0 else -1.0
                sign * (0.90 + 0.095 * tanh((abs(scaled) - 0.90) / 0.10))
            }
            val finalSample = (limited * 32767.0).toInt().coerceIn(-32768, 32767)
            outBytes[i * 2] = (finalSample and 0xFF).toByte()
            outBytes[i * 2 + 1] = ((finalSample ushr 8) and 0xFF).toByte()
        }
        return outBytes
    }

    private fun wrapPcmAsWav(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val totalAudioLen = pcmData.size
        val totalDataLen = totalAudioLen + 36

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalDataLen)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM subchunk size
        header.putShort(1) // AudioFormat = 1 (PCM)
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(totalAudioLen)

        return ByteArray(44 + pcmData.size).also { out ->
            System.arraycopy(header.array(), 0, out, 0, 44)
            System.arraycopy(pcmData, 0, out, 44, pcmData.size)
        }
    }
}

object AudioFileLoader {

    suspend fun loadAudioForAi(
        context: Context,
        uri: Uri,
        fallbackLabel: String = "Audio Track"
    ): CapturedAudio? = withContext(Dispatchers.IO) {
        val resolvedName = queryDisplayName(context, uri) ?: fallbackLabel
        val rawMime = context.contentResolver.getType(uri) ?: guessMimeType(resolvedName)
        val normalizedMime = normalizeAudioMime(rawMime)

        val retriever = MediaMetadataRetriever()
        val durationSec = runCatching {
            retriever.setDataSource(context, uri)
            val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ((durStr?.toLongOrNull() ?: 0L) / 1000L).toInt().coerceAtLeast(1)
        }.getOrDefault(0).also {
            runCatching { retriever.release() }
        }

        val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            val buffer = ByteArray(1024 * 64)
            val out = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_INLINE_AUDIO_BYTES) {
                    return@use null
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }

        if (rawBytes != null && rawBytes.isNotEmpty()) {
            return@withContext CapturedAudio(
                bytes = rawBytes,
                mimeType = normalizedMime,
                fileUriString = uri.toString(),
                displayLabel = resolvedName,
                durationSeconds = durationSec,
                qualityLabel = normalizedMime.substringAfter("/").uppercase()
            )
        }

        // File exceeds MAX_INLINE_AUDIO_BYTES -> extract a 45-second representative snippet
        val trimmedFile = extractAudioSnippetMp4(context, uri)
        if (trimmedFile != null && trimmedFile.exists() && trimmedFile.length() in 1024L..MAX_INLINE_AUDIO_BYTES.toLong()) {
            val bytes = trimmedFile.readBytes()
            trimmedFile.delete()
            return@withContext CapturedAudio(
                bytes = bytes,
                mimeType = "audio/mp4",
                fileUriString = uri.toString(),
                displayLabel = resolvedName,
                durationSeconds = durationSec,
                qualityLabel = "45s Snippet"
            )
        }

        // Fallback: read first 12MB slice if container cannot be muxed to mp4 (e.g. MP3/WAV)
        val slicedBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            val cap = 12 * 1024 * 1024
            val out = ByteArray(cap)
            var offset = 0
            while (offset < cap) {
                val read = stream.read(out, offset, cap - offset)
                if (read <= 0) break
                offset += read
            }
            if (offset > 0) out.copyOf(offset) else null
        } ?: return@withContext null

        CapturedAudio(
            bytes = slicedBytes,
            mimeType = normalizedMime,
            fileUriString = uri.toString(),
            displayLabel = resolvedName,
            durationSeconds = durationSec,
            qualityLabel = normalizedMime.substringAfter("/").uppercase()
        )
    }

    private fun extractAudioSnippetMp4(context: Context, uri: Uri): File? {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        val outFile = File(context.cacheDir, "snippet_${System.currentTimeMillis()}.mp4")
        return try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return null

            extractor.selectTrack(audioTrackIndex)
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxTrackIndex = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodecInfoBuffer()
            val maxTimeUs = 45_000_000L
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val sampleTime = extractor.sampleTime
                if (sampleTime > maxTimeUs) break

                info.bufferInfo.set(0, sampleSize, sampleTime, extractor.sampleFlags)
                muxer.writeSampleData(muxTrackIndex, buffer, info.bufferInfo)
                extractor.advance()
            }
            muxer.stop()
            outFile
        } catch (e: Exception) {
            Log.w(TAG, "Snippet muxing skipped for $uri: ${e.message}")
            outFile.delete()
            null
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private class MediaCodecInfoBuffer {
        val bufferInfo = android.media.MediaCodec.BufferInfo()
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun guessMimeType(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".ogg") || lower.endsWith(".oga") -> "audio/ogg"
            lower.endsWith(".flac") -> "audio/flac"
            lower.endsWith(".aac") -> "audio/aac"
            else -> "audio/mp4"
        }
    }

    private fun normalizeAudioMime(raw: String): String {
        return when {
            raw.contains("mpeg") || raw.contains("mp3") -> "audio/mpeg"
            raw.contains("wav") || raw.contains("x-wav") -> "audio/wav"
            raw.contains("flac") -> "audio/flac"
            raw.contains("ogg") -> "audio/ogg"
            raw.contains("aac") -> "audio/aac"
            else -> "audio/mp4"
        }
    }
}

class AudioPreviewPlayer(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null

    private val _activeUri = MutableStateFlow<String?>(null)
    val activeUri: StateFlow<String?> = _activeUri.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    fun togglePlay(uriString: String?) {
        if (uriString.isNullOrBlank()) return
        if (_activeUri.value == uriString && _isPlaying.value) {
            pause()
            return
        }
        if (_activeUri.value == uriString && mediaPlayer != null) {
            runCatching {
                mediaPlayer?.start()
                _isPlaying.value = true
            }
            return
        }
        stop()
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull() ?: return
        try {
            val player = MediaPlayer().apply {
                setDataSource(context, parsed)
                setOnCompletionListener {
                    _isPlaying.value = false
                    _activeUri.value = null
                    release()
                    mediaPlayer = null
                }
                setOnErrorListener { mp, _, _ ->
                    _isPlaying.value = false
                    _activeUri.value = null
                    mp.release()
                    mediaPlayer = null
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _activeUri.value = uriString
            _isPlaying.value = true
        } catch (e: Exception) {
            Log.e(TAG, "Unable to play preview URI: $uriString", e)
            stop()
        }
    }

    fun pause() {
        runCatching {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
            _isPlaying.value = false
        }
    }

    fun stop() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        _isPlaying.value = false
        _activeUri.value = null
    }
}
