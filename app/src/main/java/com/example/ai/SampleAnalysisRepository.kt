package com.example.ai

import android.util.Log
import com.example.data.local.LibraryTrackEntity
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
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val TAG = "SampleAnalysisRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class SampleAnalysisRepository {

    private val elementEnumValues = listOf(
        "Instrumentals",
        "Vocals",
        "Drums & Percussion",
        "Bassline",
        "Melody / Synth",
        "Full Track",
        "Sound Bite / Spoken"
    )

    private val externalCategoryValues = listOf(
        "Film & Trailers",
        "TV & Commercials",
        "Video Games",
        "DJ Sets & Radio",
        "Social, Podcasts & Memes",
        "Other Audio & Media"
    )

    private val sampleRelationSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Song or track title"),
            "artist" to Schema.string(description = "Artist, DJ, or producer name"),
            "album" to Schema.string(description = "Album, EP, or mixtape name"),
            "releaseYear" to Schema.string(description = "4-digit release year or era"),
            "elementSampled" to Schema.enumeration(
                values = elementEnumValues,
                description = "Which part of the audio was sampled or used"
            ),
            "sampleDetails" to Schema.string(
                description = "Specific explanation of how the DJ/artist used the instrumental, vocal, beat, or full clip"
            ),
            "timestampHint" to Schema.string(
                description = "Approximate timestamp range or section where the vocal or instrumental sample appears (e.g. '0:00–0:24 Intro', '0:48–1:12 Chorus')"
            )
        ),
        optionalProperties = listOf("album", "releaseYear", "timestampHint")
    )

    private val externalAppearanceSchema = Schema.obj(
        properties = mapOf(
            "mediaTitle" to Schema.string(
                description = "Name of the movie, trailer, TV show/episode, commercial, video game, DJ set, podcast, or viral social trend"
            ),
            "category" to Schema.enumeration(
                values = externalCategoryValues,
                description = "Type of non-album media or external audio placement"
            ),
            "creatorOrNetwork" to Schema.string(
                description = "Director, studio, brand, game developer, DJ/radio station, or platform"
            ),
            "yearOrEra" to Schema.string(description = "Year or era of appearance"),
            "elementUsed" to Schema.enumeration(
                values = elementEnumValues,
                description = "Whether it used the instrumentals, vocals, sound bite, or full track"
            ),
            "usageDetails" to Schema.string(
                description = "Specific context of how and where this audio or sound bite is used"
            )
        ),
        optionalProperties = listOf("creatorOrNetwork", "yearOrEra")
    )

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "recognized" to Schema.boolean(
                description = "True if recognizable music, song, beat, or spoken sound bite was heard; false if silent or unintelligible noise."
            ),
            "originalTrack" to Schema.obj(
                properties = mapOf(
                    "title" to Schema.string(description = "Original song or sound bite title"),
                    "artist" to Schema.string(description = "Original performing artist or creator"),
                    "album" to Schema.string(description = "Original album or release"),
                    "releaseYear" to Schema.string(description = "Release year"),
                    "genre" to Schema.string(description = "Primary musical genre or style"),
                    "bpmOrKey" to Schema.string(description = "Estimated tempo and musical key if identifiable"),
                    "confidence" to Schema.enumeration(
                        values = listOf("High", "Medium", "Low"),
                        description = "Confidence in the identification"
                    ),
                    "clipSummary" to Schema.string(
                        description = "Concise description of what is heard in this audio clip (vocals, instruments, production)."
                    )
                ),
                optionalProperties = listOf("album", "releaseYear", "bpmOrKey")
            ),
            "sampledFrom" to Schema.array(
                items = sampleRelationSchema,
                description = "Earlier original tracks or sound bites that THIS heard song samples (if it is itself a sampled/remix track)."
            ),
            "usedInTracks" to Schema.array(
                items = sampleRelationSchema,
                description = "All notable songs, DJ tracks, remixes, covers, interpolations, and albums that sample or reuse this original track or sound bite."
            ),
            "externalAppearances" to Schema.array(
                items = externalAppearanceSchema,
                description = "All other places and non-album audio where this track or sound bite is used: films, trailers, TV shows, commercials, video games, live DJ sets/radio mixes, viral social/TikTok audio, memes, and podcasts."
            ),
            "searchableKeywords" to Schema.array(
                items = Schema.string(),
                description = "Short normalized song titles, artist names, and alternate remix titles for searching a local music library."
            )
        )
    )

    private val humCandidateSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Candidate song title"),
            "artist" to Schema.string(description = "Candidate artist"),
            "album" to Schema.string(description = "Album or release"),
            "releaseYear" to Schema.string(description = "Release year"),
            "whyItMatches" to Schema.string(
                description = "How the hummed/sung melody, rhythm, bassline, or lyrics match this candidate"
            ),
            "confidence" to Schema.enumeration(
                values = listOf("High", "Medium", "Low"),
                description = "Match likelihood"
            )
        ),
        optionalProperties = listOf("album", "releaseYear")
    )

    private val humAnalysisSchema = Schema.obj(
        properties = mapOf(
            "recognized" to Schema.boolean(
                description = "True if humming, singing, whistling, or beatboxing was audible; false if silent."
            ),
            "melodyNotes" to Schema.string(
                description = "Musical breakdown of the hummed/sung pitch contour, rhythm, tempo, or partial lyrics heard."
            ),
            "originalTrack" to Schema.obj(
                properties = mapOf(
                    "title" to Schema.string(description = "Best matching song title"),
                    "artist" to Schema.string(description = "Best matching performing artist"),
                    "album" to Schema.string(description = "Album or release"),
                    "releaseYear" to Schema.string(description = "Release year"),
                    "genre" to Schema.string(description = "Musical genre"),
                    "bpmOrKey" to Schema.string(description = "Estimated tempo and key"),
                    "confidence" to Schema.enumeration(
                        values = listOf("High", "Medium", "Low"),
                        description = "Confidence in the top melodic match"
                    ),
                    "clipSummary" to Schema.string(
                        description = "Why this song matches the hummed/sung hook, beat, or lyrics."
                    )
                ),
                optionalProperties = listOf("album", "releaseYear", "bpmOrKey")
            ),
            "humAlternatives" to Schema.array(
                items = humCandidateSchema,
                description = "Up to 3 other plausible song matches that share a similar vocal melody, beat, or hook."
            ),
            "sampledFrom" to Schema.array(items = sampleRelationSchema),
            "usedInTracks" to Schema.array(items = sampleRelationSchema),
            "externalAppearances" to Schema.array(items = externalAppearanceSchema),
            "searchableKeywords" to Schema.array(items = Schema.string())
        )
    )

    private val expandAppearancesSchema = Schema.obj(
        properties = mapOf(
            "additionalTracks" to Schema.array(
                items = sampleRelationSchema,
                description = "More songs, DJ mixes, remixes, covers, and albums using this audio or sample."
            ),
            "additionalExternalAppearances" to Schema.array(
                items = externalAppearanceSchema,
                description = "More films, trailers, TV shows, commercials, video games, DJ live sets, podcasts, and viral audio placements."
            )
        )
    )

    private val deepScanMatchSchema = Schema.obj(
        properties = mapOf(
            "containsSample" to Schema.boolean(
                description = "True if this local audio file contains the target song, instrumental, vocal sample, drum break, or sound bite."
            ),
            "matchedElement" to Schema.enumeration(
                values = elementEnumValues,
                description = "Which audio element matches the target clip"
            ),
            "confidence" to Schema.enumeration(
                values = listOf("High", "Medium", "Low"),
                description = "Confidence in the audio match"
            ),
            "reason" to Schema.string(
                description = "Short explanation of where/how the sample or sound bite appears in this audio file."
            )
        )
    )

    private val tagCorrectionSchema = Schema.obj(
        properties = mapOf(
            "identified" to Schema.boolean(
                description = "True if the audio track was reliably identified."
            ),
            "title" to Schema.string(description = "Standardized official song title"),
            "artist" to Schema.string(description = "Standardized primary artist name(s)"),
            "album" to Schema.string(description = "Standardized album or Single release name")
        )
    )

    private val analysisSystemInstruction = content {
        text(
            """
            You are an expert musicologist, DJ crate-digger, film/TV music supervisor, and audio sample archivist.
            Listen carefully to the provided audio clip (which may be a short sound bite, instrumental loop, vocal snippet, DJ transition, or full song).
            1. Identify the exact song title, original artist, album, release year, genre, and approximate BPM/key.
            2. If the audio clip itself samples an earlier track, populate `sampledFrom` with those underlying original source tracks.
            3. Populate `usedInTracks` comprehensively with songs, DJ tracks, remixes, covers, interpolations, and albums that sample or reuse it (specifying accurately whether they used Instrumentals, Vocals, Drums & Percussion, Bassline, Melody / Synth, Full Track, or Sound Bite / Spoken).
            4. Populate `externalAppearances` with ALL other places and audio contexts where this song, instrumental, vocal, or sound bite is used outside standard album tracks: movies, film trailers, TV shows, commercials, video games, live DJ sets/radio broadcasts, podcasts, and viral social/meme audio.
            5. If the audio is silent, static, or unrecognizable noise, set `recognized` to false and explain briefly in `clipSummary`.
            Never fabricate obscure appearances when unsure—report lower confidence honestly when audio is noisy or ambiguous.
            """.trimIndent()
        )
    }

    private fun createAnalysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createHumAnalysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = humAnalysisSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryHumModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createHumAnalysisConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackHumModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createHumAnalysisConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun createExpandConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = expandAppearancesSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createDeepScanConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = deepScanMatchSchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createAnalysisConfig(ThinkingLevel.LOW),
            systemInstruction = analysisSystemInstruction
        )
    }

    private val fallbackAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createAnalysisConfig(ThinkingLevel.MINIMAL),
            systemInstruction = analysisSystemInstruction
        )
    }

    private val primaryExpandModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createExpandConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackExpandModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createExpandConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryDeepScanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createDeepScanConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackDeepScanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createDeepScanConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun createTagConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = tagCorrectionSchema
        maxOutputTokens = 1024
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryTagModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createTagConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackTagModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createTagConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun identifyAndTraceAudio(
        audioBytes: ByteArray,
        mimeType: String,
        sourceType: AudioSourceType,
        sourceLabel: String,
        sourceUriString: String?,
        metadataHint: String? = null
    ): SampleAnalysisResult {
        val promptContent = content {
            inlineData(audioBytes, mimeType)
            text(
                buildString {
                    append("Listen to this audio clip and identify the original artist, song, and album. ")
                    append("Trace any earlier source samples it uses (`sampledFrom`), ALL songs, DJ mixes, remixes, and albums that sample or reuse its instrumentals, vocals, drums, or full track (`usedInTracks`), ")
                    append("AND all other audio/media places it appears (`externalAppearances`: movies, trailers, TV shows, commercials, video games, live DJ sets/radio, podcasts, and viral social/meme audio).")
                    if (!metadataHint.isNullOrBlank()) {
                        append(" Local file hint: $metadataHint.")
                    }
                }
            )
        }

        val jsonString = runWithFallback(
            primary = primaryAnalysisModel,
            fallback = fallbackAnalysisModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Audio analysis returned an empty response.")
        }

        return parseAnalysisResponse(
            jsonString = jsonString,
            sourceType = sourceType,
            sourceLabel = sourceLabel,
            sourceUriString = sourceUriString
        )
    }

    suspend fun identifyHummedMelody(
        audioBytes: ByteArray,
        mimeType: String,
        optionalClue: String,
        sourceLabel: String,
        sourceUriString: String?
    ): SampleAnalysisResult {
        val clueLine = if (optionalClue.isNotBlank()) {
            "The user also gave this clue: \"$optionalClue\"."
        } else {
            "No text clue was given; rely on the hummed/sung melody, rhythm, tempo, phrasing, and any words or vocalizations."
        }

        val promptContent = content {
            inlineData(audioBytes, mimeType)
            text(
                """
                The user is humming, singing, whistling, or beatboxing a song or beat stuck in their head ("It Goes Like This!!").
                $clueLine
                1. Analyze the pitch contour, melodic intervals, rhythmic cadence, tempo, and any sung syllables/lyrics in `melodyNotes`.
                2. Identify the best matching real song in `originalTrack` and explain why it matches in `clipSummary`.
                3. Provide up to 3 plausible alternative song matches in `humAlternatives` in case the melody could belong to another track.
                4. For the top match, also populate `sampledFrom`, `usedInTracks`, `externalAppearances` (films, TV, commercials, games, DJ sets, social/TikTok), and `searchableKeywords`.
                5. If the audio is silent or has no discernible hum/melody/beat, set `recognized` to false.
                """.trimIndent()
            )
        }

        val jsonString = runWithFallback(
            primary = primaryHumModel,
            fallback = fallbackHumModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Melody recognition returned an empty response.")
        }

        return parseAnalysisResponse(
            jsonString = jsonString,
            sourceType = AudioSourceType.HUM_SING,
            sourceLabel = sourceLabel,
            sourceUriString = sourceUriString
        )
    }

    suspend fun traceNamedCandidate(
        candidate: HumCandidate,
        sourceUriString: String?
    ): SampleAnalysisResult {
        val promptText = """
            Provide a complete sample & appearance breakdown for the song:
            "${candidate.title}" by "${candidate.artist}" (${candidate.album}, ${candidate.releaseYear}).
            Populate `originalTrack`, any earlier source tracks it samples (`sampledFrom`), all songs/DJs/albums that sample it (`usedInTracks`), all external media placements (`externalAppearances`: films, TV, commercials, games, DJ sets, podcasts, viral social audio), and `searchableKeywords`.
        """.trimIndent()

        val jsonString = runWithFallback(
            primary = primaryAnalysisModel,
            fallback = fallbackAnalysisModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Unable to load details for ${candidate.title}.")
        }

        return parseAnalysisResponse(
            jsonString = jsonString,
            sourceType = AudioSourceType.HUM_SING,
            sourceLabel = "It Goes Like This!! — ${candidate.title}",
            sourceUriString = sourceUriString
        )
    }

    suspend fun findMoreAppearances(
        existing: SampleAnalysisResult
    ): Pair<List<SampleRelation>, List<ExternalUsagePlace>> {
        val orig = existing.originalTrack
        val knownTracks = existing.usedInTracks.joinToString(", ") { "${it.artist} - ${it.title}" }
        val knownExternal = existing.externalAppearances.joinToString(", ") { it.mediaTitle }

        val promptText = """
            For the song/sound bite "${orig.title}" by "${orig.artist}" (${orig.album}, ${orig.releaseYear}):
            Summary: ${orig.clipSummary}.
            We already listed these songs: [$knownTracks].
            We already listed these external appearances: [$knownExternal].
            Provide ADDITIONAL places and audio where this track, its instrumentals, vocals, drum break, or sound bite is used that are NOT already listed above:
            - More sampling songs, DJ remixes, mashups, covers, interpolations, and compilation albums (`additionalTracks`)
            - More movies, film trailers, TV episodes, commercials, video game soundtracks/radio, live DJ/radio mixes, podcasts, and viral social/TikTok/meme audio (`additionalExternalAppearances`).
            Only include real, accurate appearances.
        """.trimIndent()

        val jsonString = runWithFallback(
            primary = primaryExpandModel,
            fallback = fallbackExpandModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) return emptyList<SampleRelation>() to emptyList()
        val root = JSONObject(jsonString)
        val moreTracks = parseRelationsArray(root.optJSONArray("additionalTracks"))
        val moreExternal = parseExternalArray(root.optJSONArray("additionalExternalAppearances"))
        return moreTracks to moreExternal
    }

    suspend fun deepScanTrackForSample(
        track: LibraryTrackEntity,
        audioBytes: ByteArray,
        mimeType: String,
        targetAnalysis: SampleAnalysisResult
    ): LibraryTrackMatch? {
        val orig = targetAnalysis.originalTrack
        val knownSamplingArtists = targetAnalysis.usedInTracks.take(8)
            .joinToString("; ") { "${it.artist} - ${it.title} (${it.elementSampled.displayLabel})" }

        val promptContent = content {
            inlineData(audioBytes, mimeType)
            text(
                """
                Listen to this local music library track ("${track.title}" by "${track.artist}", file "${track.displayName}").
                Determine if this track IS or SAMPLES the target audio:
                Target song: "${orig.title}" by "${orig.artist}" (${orig.album}).
                Clip description: ${orig.clipSummary}.
                Known sampling tracks: $knownSamplingArtists.
                Only mark `containsSample` as true if you hear matching vocals, instrumentals, drum break, melody, or full audio from the target song/sample.
                """.trimIndent()
            )
        }

        val jsonString = runWithFallback(
            primary = primaryDeepScanModel,
            fallback = fallbackDeepScanModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) return null

        val obj = JSONObject(jsonString)
        val contains = obj.optBoolean("containsSample", false)
        if (!contains) return null

        val element = SampleElementType.fromString(obj.optString("matchedElement"))
        val confidence = obj.optString("confidence", "Medium")
        val reason = obj.optString("reason", "Audio analysis detected matching sample elements.")

        return LibraryTrackMatch(
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            contentUriString = track.uriString,
            durationMs = track.durationMs,
            matchType = LibraryMatchType.AUDIO_AI_DETECTED,
            matchedElement = element,
            matchReason = reason,
            confidence = confidence
        )
    }

    suspend fun identifyTrackTags(
        track: LibraryTrackEntity,
        audioBytes: ByteArray,
        mimeType: String
    ): Triple<String, String, String>? {
        val promptContent = content {
            inlineData(audioBytes, mimeType)
            text(
                """
                Listen to this audio track and return its clean, general-standard music tags:
                Current filename: "${track.displayName}". Current title: "${track.title}". Current artist: "${track.artist}". Current album: "${track.album}".
                Return properly capitalized Title, Artist (with `feat.` notation if featured), and Album (or "Single" if a standalone single) without file extensions or bitrate junk.
                If unrecognizable, set `identified` to false.
                """.trimIndent()
            )
        }

        val jsonString = runWithFallback(
            primary = primaryTagModel,
            fallback = fallbackTagModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) return null
        val obj = JSONObject(jsonString)
        if (!obj.optBoolean("identified", false)) return null
        val title = obj.optString("title").trim()
        val artist = obj.optString("artist").trim()
        val album = obj.optString("album").trim()
        if (title.isBlank() || artist.isBlank()) return null
        return Triple(title, artist, album.ifBlank { "Single" })
    }

    private fun parseAnalysisResponse(
        jsonString: String,
        sourceType: AudioSourceType,
        sourceLabel: String,
        sourceUriString: String?
    ): SampleAnalysisResult {
        val root = JSONObject(jsonString)
        val recognized = root.optBoolean("recognized", true)
        val orig = root.optJSONObject("originalTrack") ?: JSONObject()

        val originalInfo = OriginalTrackInfo(
            title = orig.optString("title", "Unidentified Audio"),
            artist = orig.optString("artist", "Unknown Artist"),
            album = orig.optString("album", "Unknown Release"),
            releaseYear = orig.optString("releaseYear", ""),
            genre = orig.optString("genre", "Music"),
            bpmOrKey = orig.optString("bpmOrKey", ""),
            confidence = orig.optString("confidence", "Medium"),
            clipSummary = orig.optString("clipSummary", "")
        )

        val sampledFrom = parseRelationsArray(root.optJSONArray("sampledFrom"))
        val usedInTracks = parseRelationsArray(root.optJSONArray("usedInTracks"))
        val externalAppearances = parseExternalArray(root.optJSONArray("externalAppearances"))
        val melodyNotes = root.optString("melodyNotes", "")
        val humAltArr = root.optJSONArray("humAlternatives") ?: JSONArray()
        val humAlternatives = (0 until humAltArr.length()).mapNotNull { idx ->
            val obj = humAltArr.optJSONObject(idx) ?: return@mapNotNull null
            HumCandidate(
                title = obj.optString("title", "Unknown Song"),
                artist = obj.optString("artist", "Unknown Artist"),
                album = obj.optString("album", ""),
                releaseYear = obj.optString("releaseYear", ""),
                whyItMatches = obj.optString("whyItMatches", ""),
                confidence = obj.optString("confidence", "Medium")
            )
        }
        val keywordsArr = root.optJSONArray("searchableKeywords") ?: JSONArray()
        val keywords = (0 until keywordsArr.length())
            .mapNotNull { keywordsArr.optString(it).takeIf { s -> s.isNotBlank() } }

        return SampleAnalysisResult(
            scanId = UUID.randomUUID().toString(),
            timestampMs = System.currentTimeMillis(),
            sourceType = sourceType,
            sourceLabel = sourceLabel,
            sourceUriString = sourceUriString,
            recognized = recognized,
            originalTrack = originalInfo,
            sampledFrom = sampledFrom,
            usedInTracks = usedInTracks,
            externalAppearances = externalAppearances,
            melodyNotes = melodyNotes,
            humAlternatives = humAlternatives,
            searchableKeywords = keywords
        )
    }

    private fun parseRelationsArray(arr: JSONArray?): List<SampleRelation> {
        if (arr == null) return emptyList()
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

    private fun parseExternalArray(arr: JSONArray?): List<ExternalUsagePlace> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { idx ->
            val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
            ExternalUsagePlace(
                mediaTitle = obj.optString("mediaTitle", "Media Appearance"),
                category = ExternalUsageCategory.fromString(obj.optString("category")),
                creatorOrNetwork = obj.optString("creatorOrNetwork", ""),
                yearOrEra = obj.optString("yearOrEra", ""),
                elementUsed = SampleElementType.fromString(obj.optString("elementUsed")),
                usageDetails = obj.optString("usageDetails", "")
            )
        }
    }
}
