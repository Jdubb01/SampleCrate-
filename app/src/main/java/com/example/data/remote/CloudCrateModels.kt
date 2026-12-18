package com.example.data.remote

import androidx.annotation.Keep
import com.example.data.model.AudioSourceType
import com.example.data.model.ExternalUsageCategory
import com.example.data.model.ExternalUsagePlace
import com.example.data.model.HumCandidate
import com.example.data.model.LibraryMatchType
import com.example.data.model.LibraryTrackMatch
import com.example.data.model.OriginalTrackInfo
import com.example.data.model.SampleAnalysisResult
import com.example.data.model.SampleElementType
import com.example.data.model.SampleRelation
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudSampleScan(
    @DocumentId val id: String = "",
    val userId: String = "",
    val timestampMs: Long = 0L,
    val sourceType: String = AudioSourceType.MIC.name,
    val sourceLabel: String = "Captured Clip",
    val sourceUriString: String? = null,
    val recognized: Boolean = true,
    val originalTrack: Map<String, Any?> = emptyMap(),
    val sampledFrom: List<Map<String, Any?>> = emptyList(),
    val usedInTracks: List<Map<String, Any?>> = emptyList(),
    val externalAppearances: List<Map<String, Any?>> = emptyList(),
    val melodyNotes: String = "",
    val humAlternatives: List<Map<String, Any?>> = emptyList(),
    val searchableKeywords: List<String> = emptyList(),
    val libraryMatches: List<Map<String, Any?>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): SampleAnalysisResult {
        val origTitle = originalTrack["title"] as? String ?: "Unknown Title"
        val origArtist = originalTrack["artist"] as? String ?: "Unknown Artist"
        val origAlbum = originalTrack["album"] as? String ?: "Single / Unknown Album"
        val origYear = originalTrack["releaseYear"] as? String ?: "—"
        val origGenre = originalTrack["genre"] as? String ?: "Music"
        val origBpm = originalTrack["bpmOrKey"] as? String ?: ""
        val origConf = originalTrack["confidence"] as? String ?: "Medium"
        val origSummary = originalTrack["clipSummary"] as? String ?: ""

        return SampleAnalysisResult(
            scanId = id,
            timestampMs = timestampMs,
            sourceType = enumValues<AudioSourceType>().firstOrNull { it.name == sourceType }
                ?: AudioSourceType.MIC,
            sourceLabel = sourceLabel,
            sourceUriString = sourceUriString,
            recognized = recognized,
            originalTrack = OriginalTrackInfo(
                title = origTitle,
                artist = origArtist,
                album = origAlbum,
                releaseYear = origYear,
                genre = origGenre,
                bpmOrKey = origBpm,
                confidence = origConf,
                clipSummary = origSummary
            ),
            sampledFrom = sampledFrom.map { parseRelationMap(it) },
            usedInTracks = usedInTracks.map { parseRelationMap(it) },
            externalAppearances = externalAppearances.map { map ->
                ExternalUsagePlace(
                    mediaTitle = map["mediaTitle"] as? String ?: "Media Appearance",
                    category = ExternalUsageCategory.fromString(map["category"] as? String),
                    creatorOrNetwork = map["creatorOrNetwork"] as? String ?: "",
                    yearOrEra = map["yearOrEra"] as? String ?: "",
                    elementUsed = SampleElementType.fromString(map["elementUsed"] as? String),
                    usageDetails = map["usageDetails"] as? String ?: ""
                )
            },
            melodyNotes = melodyNotes,
            humAlternatives = humAlternatives.map { map ->
                HumCandidate(
                    title = map["title"] as? String ?: "Unknown Song",
                    artist = map["artist"] as? String ?: "Unknown Artist",
                    album = map["album"] as? String ?: "",
                    releaseYear = map["releaseYear"] as? String ?: "",
                    whyItMatches = map["whyItMatches"] as? String ?: "",
                    confidence = map["confidence"] as? String ?: "Medium"
                )
            },
            searchableKeywords = searchableKeywords.filter { it.isNotBlank() },
            libraryMatches = libraryMatches.map { map ->
                val rawMatchType = map["matchType"] as? String
                val rawElement = map["matchedElement"] as? String
                LibraryTrackMatch(
                    trackId = map["trackId"] as? String ?: "",
                    title = map["title"] as? String ?: "",
                    artist = map["artist"] as? String ?: "",
                    album = map["album"] as? String ?: "",
                    contentUriString = map["contentUriString"] as? String ?: "",
                    durationMs = (map["durationMs"] as? Number)?.toLong() ?: 0L,
                    matchType = enumValues<LibraryMatchType>().firstOrNull { it.name == rawMatchType }
                        ?: LibraryMatchType.METADATA_SAMPLE_LINEAGE,
                    matchedElement = enumValues<SampleElementType>().firstOrNull { it.name == rawElement }
                        ?: SampleElementType.INSTRUMENTALS,
                    matchReason = map["matchReason"] as? String ?: "",
                    confidence = map["confidence"] as? String ?: "High"
                )
            }
        )
    }

    private fun parseRelationMap(map: Map<String, Any?>): SampleRelation {
        return SampleRelation(
            title = map["title"] as? String ?: "Unknown Track",
            artist = map["artist"] as? String ?: "Unknown Artist",
            album = map["album"] as? String ?: "",
            releaseYear = map["releaseYear"] as? String ?: "",
            elementSampled = SampleElementType.fromString(map["elementSampled"] as? String),
            sampleDetails = map["sampleDetails"] as? String ?: "",
            timestampHint = map["timestampHint"] as? String ?: ""
        )
    }
}

object CloudScanSerializer {
    fun toCreatePayload(userId: String, scan: SampleAnalysisResult): Map<String, Any> {
        val base = toMutableFields(scan).toMutableMap()
        base["userId"] = userId
        base["createdAt"] = FieldValue.serverTimestamp()
        base["updatedAt"] = FieldValue.serverTimestamp()
        return base.filterValues { it != null }.mapValues { it.value!! }
    }

    fun toUpdatePayload(scan: SampleAnalysisResult): Map<String, Any> {
        val base = toMutableFields(scan).toMutableMap()
        base["updatedAt"] = FieldValue.serverTimestamp()
        return base.filterValues { it != null }.mapValues { it.value!! }
    }

    private fun toMutableFields(scan: SampleAnalysisResult): Map<String, Any?> {
        return mapOf(
            "timestampMs" to scan.timestampMs.coerceAtLeast(0L),
            "sourceType" to scan.sourceType.name,
            "sourceLabel" to scan.sourceLabel.ifBlank { "Captured Clip" }.take(240),
            "sourceUriString" to scan.sourceUriString?.take(1000)?.takeIf { it.isNotBlank() },
            "recognized" to scan.recognized,
            "originalTrack" to mapOf(
                "title" to scan.originalTrack.title.take(240),
                "artist" to scan.originalTrack.artist.take(240),
                "album" to scan.originalTrack.album.take(240),
                "releaseYear" to scan.originalTrack.releaseYear.take(40),
                "genre" to scan.originalTrack.genre.take(120),
                "bpmOrKey" to scan.originalTrack.bpmOrKey.take(120),
                "confidence" to scan.originalTrack.confidence.take(60),
                "clipSummary" to scan.originalTrack.clipSummary.take(2000)
            ),
            "sampledFrom" to scan.sampledFrom.take(40).map { rel ->
                mapOf(
                    "title" to rel.title.take(240),
                    "artist" to rel.artist.take(240),
                    "album" to rel.album.take(240),
                    "releaseYear" to rel.releaseYear.take(40),
                    "elementSampled" to rel.elementSampled.name,
                    "sampleDetails" to rel.sampleDetails.take(1000),
                    "timestampHint" to rel.timestampHint.take(60)
                )
            },
            "usedInTracks" to scan.usedInTracks.take(80).map { rel ->
                mapOf(
                    "title" to rel.title.take(240),
                    "artist" to rel.artist.take(240),
                    "album" to rel.album.take(240),
                    "releaseYear" to rel.releaseYear.take(40),
                    "elementSampled" to rel.elementSampled.name,
                    "sampleDetails" to rel.sampleDetails.take(1000),
                    "timestampHint" to rel.timestampHint.take(60)
                )
            },
            "externalAppearances" to scan.externalAppearances.take(80).map { place ->
                mapOf(
                    "mediaTitle" to place.mediaTitle.take(240),
                    "category" to place.category.name,
                    "creatorOrNetwork" to place.creatorOrNetwork.take(240),
                    "yearOrEra" to place.yearOrEra.take(60),
                    "elementUsed" to place.elementUsed.name,
                    "usageDetails" to place.usageDetails.take(1000)
                )
            },
            "melodyNotes" to scan.melodyNotes.take(2000),
            "humAlternatives" to scan.humAlternatives.take(20).map { cand ->
                mapOf(
                    "title" to cand.title.take(240),
                    "artist" to cand.artist.take(240),
                    "album" to cand.album.take(240),
                    "releaseYear" to cand.releaseYear.take(40),
                    "whyItMatches" to cand.whyItMatches.take(1000),
                    "confidence" to cand.confidence.take(60)
                )
            },
            "searchableKeywords" to scan.searchableKeywords
                .filter { it.isNotBlank() }
                .take(50)
                .map { it.take(120) },
            "libraryMatches" to scan.libraryMatches.take(50).map { match ->
                mapOf(
                    "trackId" to match.trackId.take(128),
                    "title" to match.title.take(240),
                    "artist" to match.artist.take(240),
                    "album" to match.album.take(240),
                    "contentUriString" to match.contentUriString.take(1000),
                    "durationMs" to match.durationMs.coerceAtLeast(0L),
                    "matchType" to match.matchType.name,
                    "matchedElement" to match.matchedElement.name,
                    "matchReason" to match.matchReason.take(500),
                    "confidence" to match.confidence.take(60)
                )
            }
        )
    }
}
