package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.ai.SampleAnalysisRepository
import com.example.audio.AudioFileLoader
import com.example.audio.CapturedAudio
import com.example.audio.MediaLibraryScanner
import com.example.data.local.LibraryTrackEntity
import com.example.data.local.SampleCrateDao
import com.example.data.local.ScanHistoryEntity
import com.example.data.local.TagStandardizer
import com.example.data.model.AudioSourceType
import com.example.data.model.HumCandidate
import com.example.data.model.LibraryTrackMatch
import com.example.data.model.SampleAnalysisResult
import com.example.data.remote.CloudCrateRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val TAG = "SampleCrateRepository"

class SampleCrateRepository(
    private val context: Context,
    private val dao: SampleCrateDao,
    private val aiRepo: SampleAnalysisRepository,
    private val cloudRepo: CloudCrateRepository
) {
    val libraryTracks: Flow<List<LibraryTrackEntity>> = dao.observeLibraryTracks()

    val cloudScansFlow: Flow<List<SampleAnalysisResult>> = cloudRepo.observeUserScans()

    val localScanHistory: Flow<List<SampleAnalysisResult>> = dao.observeScanHistory().map { entities ->
        entities.mapNotNull { entity ->
            runCatching { SampleAnalysisResult.fromJsonString(entity.analysisJson) }.getOrNull()
        }
    }

    suspend fun syncUserProfile(): Result<Unit> = cloudRepo.syncUserProfile()

    suspend fun scanDeviceMediaLibrary(autoStandardize: Boolean = true): List<LibraryTrackEntity> {
        val rawScanned = MediaLibraryScanner.scanDeviceMediaStore(context)
        val scanned = if (autoStandardize) {
            rawScanned.map { TagStandardizer.applyStandardization(it) }
        } else {
            rawScanned
        }
        dao.clearMediaStoreTracks()
        if (scanned.isNotEmpty()) {
            dao.upsertLibraryTracks(scanned)
        }
        return dao.getAllLibraryTracks()
    }

    suspend fun importAudioFilesToLibrary(
        uris: List<Uri>,
        autoStandardize: Boolean = true
    ): List<LibraryTrackEntity> {
        val rawImported = MediaLibraryScanner.importSafAudioFiles(context, uris)
        val imported = if (autoStandardize) {
            rawImported.map { TagStandardizer.applyStandardization(it) }
        } else {
            rawImported
        }
        if (imported.isNotEmpty()) {
            dao.upsertLibraryTracks(imported)
        }
        return dao.getAllLibraryTracks()
    }

    suspend fun updateTrackTags(
        track: LibraryTrackEntity,
        newTitle: String,
        newArtist: String,
        newAlbum: String
    ): LibraryTrackEntity {
        val normalized = TagStandardizer.applyStandardization(
            track.copy(
                title = newTitle.trim().ifBlank { track.displayName },
                artist = newArtist.trim().ifBlank { "Unknown Artist" },
                album = newAlbum.trim().ifBlank { "Single" }
            )
        )
        dao.upsertLibraryTracks(listOf(normalized))
        return normalized
    }

    suspend fun aiIdentifyTagsForTrack(track: LibraryTrackEntity): LibraryTrackEntity? {
        val uri = runCatching { Uri.parse(track.uriString) }.getOrNull() ?: return null
        val loaded = AudioFileLoader.loadAudioForAi(context, uri, track.displayName) ?: return null
        val tags = aiRepo.identifyTrackTags(track, loaded.bytes, loaded.mimeType) ?: return null
        return updateTrackTags(track, tags.first, tags.second, tags.third)
    }

    suspend fun autoStandardizeAllTracks(
        useAiForUnknowns: Boolean,
        onProgress: (current: Int, total: Int, title: String) -> Unit
    ): Pair<Int, Int> {
        val allTracks = dao.getAllLibraryTracks()
        if (allTracks.isEmpty()) return 0 to 0

        val audits = TagStandardizer.auditLibrary(allTracks)
        var ruleFixedCount = 0
        var aiFixedCount = 0
        val updatedTracks = mutableListOf<LibraryTrackEntity>()

        audits.forEach { audit ->
            if (audit.hasFixableChanges) {
                ruleFixedCount++
                updatedTracks.add(
                    audit.track.copy(
                        title = audit.proposedTitle,
                        artist = audit.proposedArtist,
                        album = audit.proposedAlbum
                    )
                )
            }
        }
        if (updatedTracks.isNotEmpty()) {
            dao.upsertLibraryTracks(updatedTracks)
        }

        if (useAiForUnknowns) {
            val latestTracks = dao.getAllLibraryTracks()
            val aiCandidates = TagStandardizer.auditLibrary(latestTracks)
                .filter { it.needsAiLookup }
                .map { it.track }
                .take(10)

            aiCandidates.forEachIndexed { index, track ->
                onProgress(index + 1, aiCandidates.size, track.title)
                runCatching {
                    val identified = aiIdentifyTagsForTrack(track)
                    if (identified != null) aiFixedCount++
                }.onFailure {
                    Log.w(TAG, "AI tag identify skipped for ${track.title}: ${it.message}")
                }
            }
        }
        return ruleFixedCount to aiFixedCount
    }

    suspend fun clearAllLibraryTracks() {
        dao.clearAllLibraryTracks()
    }

    suspend fun removeLibraryTrack(trackId: String) {
        dao.deleteLibraryTrack(trackId)
    }

    suspend fun analyzeAudioAndMatchLibrary(
        captured: CapturedAudio,
        sourceType: AudioSourceType,
        metadataHint: String? = null
    ): SampleAnalysisResult {
        val rawAnalysis = aiRepo.identifyAndTraceAudio(
            audioBytes = captured.bytes,
            mimeType = captured.mimeType,
            sourceType = sourceType,
            sourceLabel = captured.displayLabel,
            sourceUriString = captured.fileUriString,
            metadataHint = metadataHint
        )

        val localTracks = dao.getAllLibraryTracks()
        val metadataMatches = MediaLibraryScanner.findMetadataMatches(rawAnalysis, localTracks)
        val enriched = rawAnalysis.copy(libraryMatches = metadataMatches)

        saveScan(enriched)
        return enriched
    }

    suspend fun analyzeHummedMelodyAndMatchLibrary(
        captured: CapturedAudio,
        optionalClue: String
    ): SampleAnalysisResult {
        val rawAnalysis = aiRepo.identifyHummedMelody(
            audioBytes = captured.bytes,
            mimeType = captured.mimeType,
            optionalClue = optionalClue,
            sourceLabel = "It Goes Like This!! (${captured.durationSeconds}s)",
            sourceUriString = captured.fileUriString
        )

        val localTracks = dao.getAllLibraryTracks()
        val metadataMatches = MediaLibraryScanner.findMetadataMatches(rawAnalysis, localTracks)
        val enriched = rawAnalysis.copy(libraryMatches = metadataMatches)

        saveScan(enriched)
        return enriched
    }

    suspend fun traceHumCandidateAndMatchLibrary(
        candidate: HumCandidate,
        sourceUriString: String?
    ): SampleAnalysisResult {
        val rawAnalysis = aiRepo.traceNamedCandidate(
            candidate = candidate,
            sourceUriString = sourceUriString
        )
        val localTracks = dao.getAllLibraryTracks()
        val metadataMatches = MediaLibraryScanner.findMetadataMatches(rawAnalysis, localTracks)
        val enriched = rawAnalysis.copy(libraryMatches = metadataMatches)
        saveScan(enriched)
        return enriched
    }

    suspend fun recheckLibraryMatches(scan: SampleAnalysisResult): SampleAnalysisResult {
        val localTracks = dao.getAllLibraryTracks()
        val metadataMatches = MediaLibraryScanner.findMetadataMatches(scan, localTracks)
        val merged = mergeMatches(scan.libraryMatches, metadataMatches)
        val updated = scan.copy(libraryMatches = merged)
        saveScan(updated)
        return updated
    }

    suspend fun expandAllAppearances(scan: SampleAnalysisResult): Pair<SampleAnalysisResult, Int> {
        val (moreTracks, moreExternal) = aiRepo.findMoreAppearances(scan)

        val existingTrackKeys = scan.usedInTracks
            .map { "${it.title.lowercase().trim()}|${it.artist.lowercase().trim()}" }
            .toSet()
        val newTracks = moreTracks.filter {
            "${it.title.lowercase().trim()}|${it.artist.lowercase().trim()}" !in existingTrackKeys
        }

        val existingExtKeys = scan.externalAppearances
            .map { it.mediaTitle.lowercase().trim() }
            .toSet()
        val newExternal = moreExternal.filter {
            it.mediaTitle.lowercase().trim() !in existingExtKeys
        }

        val mergedScan = scan.copy(
            usedInTracks = scan.usedInTracks + newTracks,
            externalAppearances = scan.externalAppearances + newExternal
        )
        val localTracks = dao.getAllLibraryTracks()
        val refreshedMatches = mergeMatches(
            mergedScan.libraryMatches,
            MediaLibraryScanner.findMetadataMatches(mergedScan, localTracks)
        )
        val finalScan = mergedScan.copy(libraryMatches = refreshedMatches)
        saveScan(finalScan)
        return finalScan to (newTracks.size + newExternal.size)
    }

    suspend fun deepScanLibraryTracks(
        scan: SampleAnalysisResult,
        maxTracksToScan: Int = 12,
        onProgress: (scanned: Int, total: Int, currentTrackTitle: String) -> Unit
    ): SampleAnalysisResult {
        val allTracks = dao.getAllLibraryTracks()
        val alreadyMatchedIds = scan.libraryMatches.map { it.trackId }.toSet()
        val candidates = allTracks
            .filter { it.id !in alreadyMatchedIds }
            .take(maxTracksToScan)

        if (candidates.isEmpty()) return scan

        val discovered = mutableListOf<LibraryTrackMatch>()
        candidates.forEachIndexed { index, track ->
            onProgress(index + 1, candidates.size, track.title)
            val uri = runCatching { Uri.parse(track.uriString) }.getOrNull() ?: return@forEachIndexed
            val loaded = runCatching {
                AudioFileLoader.loadAudioForAi(context, uri, track.title)
            }.getOrNull() ?: return@forEachIndexed

            try {
                val match = aiRepo.deepScanTrackForSample(
                    track = track,
                    audioBytes = loaded.bytes,
                    mimeType = loaded.mimeType,
                    targetAnalysis = scan
                )
                if (match != null) {
                    discovered.add(match)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Deep scan skipped for ${track.title}: ${e.message}")
            }
        }

        if (discovered.isEmpty()) return scan
        val updated = scan.copy(libraryMatches = mergeMatches(scan.libraryMatches, discovered))
        saveScan(updated)
        return updated
    }

    suspend fun deleteScan(scanId: String): Result<Unit> {
        dao.deleteScanById(scanId)
        return cloudRepo.deleteScan(scanId)
    }

    private suspend fun saveScan(result: SampleAnalysisResult) {
        dao.upsertScan(
            ScanHistoryEntity(
                id = result.scanId,
                createdAtMs = result.timestampMs,
                sourceType = result.sourceType.name,
                sourceLabel = result.sourceLabel,
                sourceUriString = result.sourceUriString,
                recognized = result.recognized,
                originalTitle = result.originalTrack.title,
                originalArtist = result.originalTrack.artist,
                originalAlbum = result.originalTrack.album,
                analysisJson = result.toJsonString(),
                libraryMatchCount = result.libraryMatches.size
            )
        )
        cloudRepo.saveScan(result)
            .onFailure { Log.w(TAG, "Cloud scan save failed for ${result.scanId}: ${it.message}") }
    }

    private fun mergeMatches(
        existing: List<LibraryTrackMatch>,
        incoming: List<LibraryTrackMatch>
    ): List<LibraryTrackMatch> {
        val byId = LinkedHashMap<String, LibraryTrackMatch>()
        existing.forEach { byId[it.trackId] = it }
        incoming.forEach { match ->
            if (!byId.containsKey(match.trackId)) {
                byId[match.trackId] = match
            }
        }
        return byId.values.toList()
    }
}
