package com.example.audio

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.local.LibraryTrackEntity
import com.example.data.model.LibraryMatchType
import com.example.data.model.LibraryTrackMatch
import com.example.data.model.SampleAnalysisResult
import com.example.data.model.SampleElementType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "MediaLibraryScanner"

object MediaLibraryScanner {

    suspend fun scanDeviceMediaStore(context: Context): List<LibraryTrackEntity> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<LibraryTrackEntity>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DISPLAY_NAME
        )
        val selection = "${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf("2000")
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        val now = System.currentTimeMillis()
        try {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val displayCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val displayName = cursor.getString(displayCol) ?: "audio_$id"
                    val rawTitle = cursor.getString(titleCol).orEmpty()
                    val title = if (rawTitle.isBlank()) displayName.substringBeforeLast('.') else rawTitle
                    val rawArtist = cursor.getString(artistCol).orEmpty()
                    val artist = if (rawArtist.isBlank() || rawArtist == "<unknown>") "Unknown Artist" else rawArtist
                    val rawAlbum = cursor.getString(albumCol).orEmpty()
                    val album = if (rawAlbum.isBlank() || rawAlbum == "<unknown>") "Single / Unknown Album" else rawAlbum

                    tracks.add(
                        LibraryTrackEntity(
                            id = "ms_$id",
                            uriString = contentUri.toString(),
                            title = title,
                            artist = artist,
                            album = album,
                            durationMs = cursor.getLong(durationCol),
                            mimeType = cursor.getString(mimeCol) ?: "audio/mpeg",
                            sizeBytes = cursor.getLong(sizeCol),
                            displayName = displayName,
                            indexedAtMs = now,
                            isSafAdded = false
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "MediaStore permission missing", e)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed querying MediaStore audio", e)
        }
        tracks
    }

    suspend fun importSafAudioFiles(
        context: Context,
        uris: List<Uri>
    ): List<LibraryTrackEntity> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        uris.mapNotNull { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            extractTrackFromSafUri(context, uri, now)
        }
    }

    private fun extractTrackFromSafUri(context: Context, uri: Uri, now: Long): LibraryTrackEntity? {
        var displayName = uri.lastPathSegment ?: "audio_file"
        var sizeBytes = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { displayName = it }
                    sizeBytes = c.getLong(1)
                }
            }
        }

        val retriever = MediaMetadataRetriever()
        var title = displayName.substringBeforeLast('.')
        var artist = "Unknown Artist"
        var album = "Local File"
        var durationMs = 0L
        val mimeType = context.contentResolver.getType(uri) ?: "audio/mpeg"

        runCatching {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }?.let { title = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }?.let { artist = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() }?.let { album = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.let { durationMs = it }
        }
        runCatching { retriever.release() }

        return LibraryTrackEntity(
            id = "saf_${uri.toString().hashCode().toUInt()}",
            uriString = uri.toString(),
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            displayName = displayName,
            indexedAtMs = now,
            isSafAdded = true
        )
    }

    fun findMetadataMatches(
        analysis: SampleAnalysisResult,
        libraryTracks: List<LibraryTrackEntity>
    ): List<LibraryTrackMatch> {
        if (!analysis.recognized || libraryTracks.isEmpty()) return emptyList()

        val origTitleNorm = normalizeTitle(analysis.originalTrack.title)
        val origArtistNorm = normalizeArtist(analysis.originalTrack.artist)

        val matches = mutableListOf<LibraryTrackMatch>()
        val seenIds = mutableSetOf<String>()

        for (track in libraryTracks) {
            val trackTitleNorm = normalizeTitle(track.title)
            val trackFileNorm = normalizeTitle(track.displayName.substringBeforeLast('.'))
            val trackArtistNorm = normalizeArtist(track.artist)
            val trackAlbumNorm = normalizeTitle(track.album)

            // 1. Exact or near-exact match with Original Track
            val matchesOriginalTitle = isTitleMatch(trackTitleNorm, origTitleNorm) ||
                isTitleMatch(trackFileNorm, origTitleNorm)
            val matchesOriginalArtist = origArtistNorm.isBlank() ||
                isArtistMatch(trackArtistNorm, origArtistNorm) ||
                origArtistNorm in trackFileNorm

            if (matchesOriginalTitle && matchesOriginalArtist) {
                seenIds.add(track.id)
                matches.add(
                    LibraryTrackMatch(
                        trackId = track.id,
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        contentUriString = track.uriString,
                        durationMs = track.durationMs,
                        matchType = LibraryMatchType.METADATA_EXACT,
                        matchedElement = SampleElementType.FULL_TRACK,
                        matchReason = "Matches original track: ${analysis.originalTrack.artist} – ${analysis.originalTrack.title}",
                        confidence = "High"
                    )
                )
                continue
            }

            // 2. Match against any track that sampled this sound (usedInTracks)
            val usedInMatch = analysis.usedInTracks.firstOrNull { rel ->
                val relTitle = normalizeTitle(rel.title)
                val relArtist = normalizeArtist(rel.artist)
                val titleHit = isTitleMatch(trackTitleNorm, relTitle) || isTitleMatch(trackFileNorm, relTitle)
                val artistHit = relArtist.isBlank() || isArtistMatch(trackArtistNorm, relArtist) || relArtist in trackFileNorm
                titleHit && artistHit
            }
            if (usedInMatch != null) {
                seenIds.add(track.id)
                matches.add(
                    LibraryTrackMatch(
                        trackId = track.id,
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        contentUriString = track.uriString,
                        durationMs = track.durationMs,
                        matchType = LibraryMatchType.METADATA_SAMPLE_LINEAGE,
                        matchedElement = usedInMatch.elementSampled,
                        matchReason = "Contains ${usedInMatch.elementSampled.displayLabel.lowercase()} from ${analysis.originalTrack.title}: ${usedInMatch.sampleDetails}",
                        confidence = "High"
                    )
                )
                continue
            }

            // 3. Match against any earlier source track sampled by this audio (sampledFrom)
            val sampledFromMatch = analysis.sampledFrom.firstOrNull { rel ->
                val relTitle = normalizeTitle(rel.title)
                val relArtist = normalizeArtist(rel.artist)
                val titleHit = isTitleMatch(trackTitleNorm, relTitle) || isTitleMatch(trackFileNorm, relTitle)
                val artistHit = relArtist.isBlank() || isArtistMatch(trackArtistNorm, relArtist) || relArtist in trackFileNorm
                titleHit && artistHit
            }
            if (sampledFromMatch != null) {
                seenIds.add(track.id)
                matches.add(
                    LibraryTrackMatch(
                        trackId = track.id,
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        contentUriString = track.uriString,
                        durationMs = track.durationMs,
                        matchType = LibraryMatchType.METADATA_SAMPLE_LINEAGE,
                        matchedElement = sampledFromMatch.elementSampled,
                        matchReason = "Original source sampled in ${analysis.originalTrack.title} (${sampledFromMatch.elementSampled.displayLabel})",
                        confidence = "High"
                    )
                )
                continue
            }

            // 4. Keyword / Remix / Album cross-check
            val keywordHit = analysis.searchableKeywords.firstOrNull { kw ->
                val kwNorm = normalizeTitle(kw)
                kwNorm.length >= 5 && (
                    kwNorm in trackTitleNorm ||
                        kwNorm in trackFileNorm ||
                        (kwNorm in trackAlbumNorm && origArtistNorm in trackArtistNorm)
                    )
            }
            if (keywordHit != null && track.id !in seenIds) {
                seenIds.add(track.id)
                matches.add(
                    LibraryTrackMatch(
                        trackId = track.id,
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        contentUriString = track.uriString,
                        durationMs = track.durationMs,
                        matchType = LibraryMatchType.METADATA_SAMPLE_LINEAGE,
                        matchedElement = SampleElementType.INSTRUMENTALS,
                        matchReason = "Title/metadata references \"$keywordHit\" linked to this sample lineage",
                        confidence = "Medium"
                    )
                )
            }
        }

        return matches
    }

    private fun normalizeTitle(raw: String): String {
        return raw.lowercase()
            .replace(Regex("\\(feat\\..*?\\)|\\[feat\\..*?\\]|\\(ft\\..*?\\)|\\(remaster.*?\\)|\\(radio edit\\)|\\(explicit\\)|\\(clean\\)"), " ")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun normalizeArtist(raw: String): String {
        return raw.lowercase()
            .replace(Regex("feat\\..*|ft\\..*"), " ")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun isTitleMatch(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        if (a == b) return true
        if (b.length >= 4 && a.contains(b)) return true
        if (a.length >= 4 && b.contains(a)) return true
        return false
    }

    private fun isArtistMatch(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        if (a == b) return true
        if (b.length >= 3 && a.contains(b)) return true
        if (a.length >= 3 && b.contains(a)) return true
        return false
    }
}
