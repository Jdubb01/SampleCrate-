package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

enum class SampleElementType(val displayLabel: String) {
    INSTRUMENTALS("Instrumentals"),
    VOCALS("Vocals"),
    DRUMS("Drums & Percussion"),
    BASSLINE("Bassline"),
    MELODY("Melody / Synth"),
    FULL_TRACK("Full Track"),
    SOUND_BITE("Sound Bite / Spoken");

    companion object {
        fun fromString(raw: String?): SampleElementType {
            val normalized = raw.orEmpty().trim().lowercase()
            return when {
                "vocal" in normalized -> VOCALS
                "drum" in normalized || "percussion" in normalized || "break" in normalized -> DRUMS
                "bass" in normalized -> BASSLINE
                "melody" in normalized || "synth" in normalized || "riff" in normalized || "chord" in normalized -> MELODY
                "full" in normalized || "all" in normalized -> FULL_TRACK
                "spoken" in normalized || "bite" in normalized || "dialogue" in normalized -> SOUND_BITE
                else -> INSTRUMENTALS
            }
        }
    }
}

enum class ExternalUsageCategory(val displayLabel: String) {
    FILM_TRAILER("Film & Trailers"),
    TV_COMMERCIAL("TV & Commercials"),
    VIDEO_GAME("Video Games"),
    DJ_MIX_RADIO("DJ Sets & Radio"),
    VIRAL_MEME_PODCAST("Social, Podcasts & Memes"),
    OTHER_AUDIO("Other Audio & Media");

    companion object {
        fun fromString(raw: String?): ExternalUsageCategory {
            val n = raw.orEmpty().trim().lowercase()
            return when {
                "film" in n || "movie" in n || "trailer" in n || "cinema" in n -> FILM_TRAILER
                "tv" in n || "commercial" in n || "ad" in n || "broadcast" in n || "show" in n -> TV_COMMERCIAL
                "game" in n || "gaming" in n -> VIDEO_GAME
                "dj" in n || "radio" in n || "mix" in n || "mashup" in n || "live" in n -> DJ_MIX_RADIO
                "social" in n || "tiktok" in n || "meme" in n || "podcast" in n || "viral" in n || "youtube" in n -> VIRAL_MEME_PODCAST
                else -> OTHER_AUDIO
            }
        }
    }
}

enum class AudioSourceType(val label: String) {
    MIC("Mic Capture"),
    FILE("Audio File"),
    LIBRARY("Library Track"),
    HUM_SING("It Goes Like This!!")
}

enum class LibraryMatchType(val label: String) {
    METADATA_EXACT("Exact Track in Library"),
    METADATA_SAMPLE_LINEAGE("Sample / Remix Match"),
    AUDIO_AI_DETECTED("AI Audio Sample Match")
}

data class OriginalTrackInfo(
    val title: String,
    val artist: String,
    val album: String,
    val releaseYear: String,
    val genre: String,
    val bpmOrKey: String,
    val confidence: String,
    val clipSummary: String
)

data class SampleRelation(
    val title: String,
    val artist: String,
    val album: String,
    val releaseYear: String,
    val elementSampled: SampleElementType,
    val sampleDetails: String,
    val timestampHint: String
)

data class ExternalUsagePlace(
    val mediaTitle: String,
    val category: ExternalUsageCategory,
    val creatorOrNetwork: String,
    val yearOrEra: String,
    val elementUsed: SampleElementType,
    val usageDetails: String
)

data class HumCandidate(
    val title: String,
    val artist: String,
    val album: String,
    val releaseYear: String,
    val whyItMatches: String,
    val confidence: String
)

data class LibraryTrackMatch(
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val contentUriString: String,
    val durationMs: Long,
    val matchType: LibraryMatchType,
    val matchedElement: SampleElementType,
    val matchReason: String,
    val confidence: String
)

data class SampleAnalysisResult(
    val scanId: String,
    val timestampMs: Long,
    val sourceType: AudioSourceType,
    val sourceLabel: String,
    val sourceUriString: String?,
    val recognized: Boolean,
    val originalTrack: OriginalTrackInfo,
    val sampledFrom: List<SampleRelation>,
    val usedInTracks: List<SampleRelation>,
    val externalAppearances: List<ExternalUsagePlace> = emptyList(),
    val melodyNotes: String = "",
    val humAlternatives: List<HumCandidate> = emptyList(),
    val searchableKeywords: List<String>,
    val libraryMatches: List<LibraryTrackMatch> = emptyList()
) {
    fun toJsonString(): String {
        val root = JSONObject()
        root.put("scanId", scanId)
        root.put("timestampMs", timestampMs)
        root.put("sourceType", sourceType.name)
        root.put("sourceLabel", sourceLabel)
        root.put("sourceUriString", sourceUriString ?: JSONObject.NULL)
        root.put("recognized", recognized)

        root.put("originalTrack", JSONObject().apply {
            put("title", originalTrack.title)
            put("artist", originalTrack.artist)
            put("album", originalTrack.album)
            put("releaseYear", originalTrack.releaseYear)
            put("genre", originalTrack.genre)
            put("bpmOrKey", originalTrack.bpmOrKey)
            put("confidence", originalTrack.confidence)
            put("clipSummary", originalTrack.clipSummary)
        })

        root.put("sampledFrom", relationsToJsonArray(sampledFrom))
        root.put("usedInTracks", relationsToJsonArray(usedInTracks))
        root.put("externalAppearances", JSONArray().apply {
            externalAppearances.forEach { place ->
                put(JSONObject().apply {
                    put("mediaTitle", place.mediaTitle)
                    put("category", place.category.name)
                    put("creatorOrNetwork", place.creatorOrNetwork)
                    put("yearOrEra", place.yearOrEra)
                    put("elementUsed", place.elementUsed.name)
                    put("usageDetails", place.usageDetails)
                })
            }
        })
        root.put("melodyNotes", melodyNotes)
        root.put("humAlternatives", JSONArray().apply {
            humAlternatives.forEach { cand ->
                put(JSONObject().apply {
                    put("title", cand.title)
                    put("artist", cand.artist)
                    put("album", cand.album)
                    put("releaseYear", cand.releaseYear)
                    put("whyItMatches", cand.whyItMatches)
                    put("confidence", cand.confidence)
                })
            }
        })
        root.put("searchableKeywords", JSONArray(searchableKeywords))
        root.put("libraryMatches", JSONArray().apply {
            libraryMatches.forEach { match ->
                put(JSONObject().apply {
                    put("trackId", match.trackId)
                    put("title", match.title)
                    put("artist", match.artist)
                    put("album", match.album)
                    put("contentUriString", match.contentUriString)
                    put("durationMs", match.durationMs)
                    put("matchType", match.matchType.name)
                    put("matchedElement", match.matchedElement.name)
                    put("matchReason", match.matchReason)
                    put("confidence", match.confidence)
                })
            }
        })
        return root.toString()
    }

    private fun relationsToJsonArray(list: List<SampleRelation>): JSONArray {
        val arr = JSONArray()
        list.forEach { rel ->
            arr.put(JSONObject().apply {
                put("title", rel.title)
                put("artist", rel.artist)
                put("album", rel.album)
                put("releaseYear", rel.releaseYear)
                put("elementSampled", rel.elementSampled.name)
                put("sampleDetails", rel.sampleDetails)
                put("timestampHint", rel.timestampHint)
            })
        }
        return arr
    }

    companion object {
        fun fromJsonString(raw: String): SampleAnalysisResult {
            val root = JSONObject(raw)
            val orig = root.optJSONObject("originalTrack") ?: JSONObject()
            val sampledArr = root.optJSONArray("sampledFrom") ?: JSONArray()
            val usedInArr = root.optJSONArray("usedInTracks") ?: JSONArray()
            val extArr = root.optJSONArray("externalAppearances") ?: JSONArray()
            val humAltArr = root.optJSONArray("humAlternatives") ?: JSONArray()
            val kwArr = root.optJSONArray("searchableKeywords") ?: JSONArray()
            val matchesArr = root.optJSONArray("libraryMatches") ?: JSONArray()

            return SampleAnalysisResult(
                scanId = root.optString("scanId"),
                timestampMs = root.optLong("timestampMs", System.currentTimeMillis()),
                sourceType = runCatching {
                    AudioSourceType.valueOf(root.optString("sourceType", "MIC"))
                }.getOrDefault(AudioSourceType.MIC),
                sourceLabel = root.optString("sourceLabel", "Captured Clip"),
                sourceUriString = if (root.isNull("sourceUriString")) null else root.optString("sourceUriString"),
                recognized = root.optBoolean("recognized", true),
                originalTrack = OriginalTrackInfo(
                    title = orig.optString("title", "Unknown Title"),
                    artist = orig.optString("artist", "Unknown Artist"),
                    album = orig.optString("album", "Single / Unknown Album"),
                    releaseYear = orig.optString("releaseYear", "—"),
                    genre = orig.optString("genre", "Music"),
                    bpmOrKey = orig.optString("bpmOrKey", ""),
                    confidence = orig.optString("confidence", "Medium"),
                    clipSummary = orig.optString("clipSummary", "")
                ),
                sampledFrom = parseRelations(sampledArr),
                usedInTracks = parseRelations(usedInArr),
                externalAppearances = (0 until extArr.length()).mapNotNull { idx ->
                    val p = extArr.optJSONObject(idx) ?: return@mapNotNull null
                    ExternalUsagePlace(
                        mediaTitle = p.optString("mediaTitle", "Media Appearance"),
                        category = ExternalUsageCategory.fromString(p.optString("category")),
                        creatorOrNetwork = p.optString("creatorOrNetwork", ""),
                        yearOrEra = p.optString("yearOrEra", ""),
                        elementUsed = SampleElementType.fromString(p.optString("elementUsed")),
                        usageDetails = p.optString("usageDetails", "")
                    )
                },
                melodyNotes = root.optString("melodyNotes", ""),
                humAlternatives = (0 until humAltArr.length()).mapNotNull { idx ->
                    val h = humAltArr.optJSONObject(idx) ?: return@mapNotNull null
                    HumCandidate(
                        title = h.optString("title", "Unknown Song"),
                        artist = h.optString("artist", "Unknown Artist"),
                        album = h.optString("album", ""),
                        releaseYear = h.optString("releaseYear", ""),
                        whyItMatches = h.optString("whyItMatches", ""),
                        confidence = h.optString("confidence", "Medium")
                    )
                },
                searchableKeywords = (0 until kwArr.length()).mapNotNull {
                    kwArr.optString(it).takeIf { s -> s.isNotBlank() }
                },
                libraryMatches = (0 until matchesArr.length()).mapNotNull { idx ->
                    val m = matchesArr.optJSONObject(idx) ?: return@mapNotNull null
                    LibraryTrackMatch(
                        trackId = m.optString("trackId"),
                        title = m.optString("title"),
                        artist = m.optString("artist"),
                        album = m.optString("album"),
                        contentUriString = m.optString("contentUriString"),
                        durationMs = m.optLong("durationMs", 0L),
                        matchType = runCatching {
                            LibraryMatchType.valueOf(m.optString("matchType", "METADATA_SAMPLE_LINEAGE"))
                        }.getOrDefault(LibraryMatchType.METADATA_SAMPLE_LINEAGE),
                        matchedElement = runCatching {
                            SampleElementType.valueOf(m.optString("matchedElement", "INSTRUMENTALS"))
                        }.getOrDefault(SampleElementType.INSTRUMENTALS),
                        matchReason = m.optString("matchReason"),
                        confidence = m.optString("confidence", "High")
                    )
                }
            )
        }

        private fun parseRelations(arr: JSONArray): List<SampleRelation> {
            return (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                SampleRelation(
                    title = obj.optString("title", "Unknown Track"),
                    artist = obj.optString("artist", "Unknown Artist"),
                    album = obj.optString("album", ""),
                    releaseYear = obj.optString("releaseYear", ""),
                    elementSampled = SampleElementType.fromString(obj.optString("elementSampled")),
                    sampleDetails = obj.optString("sampleDetails", ""),
                    timestampHint = obj.optString("timestampHint", "")
                )
            }
        }
    }
}
