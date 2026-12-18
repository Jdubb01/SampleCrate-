package com.example.data.local

import java.util.Locale

enum class TagIssueType(val label: String) {
    MISSING_ARTIST("Missing Artist"),
    MISSING_ALBUM("Missing Album"),
    FILENAME_NOISE("Filename Artifacts"),
    CASE_FORMAT("Casing Normalized"),
    ARTIST_IN_TITLE("Artist Split from Title"),
    FEAT_FORMAT("Standardized feat."),
    GENERIC_TITLE("Generic Title (AI Recommended)")
}

data class TrackTagAudit(
    val track: LibraryTrackEntity,
    val issues: List<TagIssueType>,
    val proposedTitle: String,
    val proposedArtist: String,
    val proposedAlbum: String,
    val needsAiLookup: Boolean
) {
    val hasFixableChanges: Boolean
        get() = proposedTitle != track.title ||
            proposedArtist != track.artist ||
            proposedAlbum != track.album

    val isClean: Boolean
        get() = issues.isEmpty() && !hasFixableChanges
}

object TagStandardizer {

    private val unknownPlaceholders = setOf(
        "", "<unknown>", "unknown", "unknown artist", "unknown album",
        "various", "va", "artist", "none", "null", "n/a", "untitled"
    )

    private val fileExtRegex = Regex("""\.(mp3|wav|flac|m4a|aac|ogg|oga|opus|wma)$""", RegexOption.IGNORE_CASE)
    private val bitrateTagRegex = Regex("""[\(\[]\s*\d{2,4}\s*kbps\s*[\)\]]""", RegexOption.IGNORE_CASE)
    private val releaseJunkRegex = Regex(
        """[\(\[]\s*(official\s*(music\s*)?(video|audio|lyric\s*video|visualizer)|lyrics?|hq|hd|audio\s*only|mastered|remaster(ed)?|rip|www\.[^\)\]]+)\s*[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val leadingTrackNumRegex = Regex("""^\d{1,3}[\s._\-]+(?=[A-Za-z])""")
    private val featRegex = Regex("""\b(ft\.?|featuring|feat|f/)\s+""", RegexOption.IGNORE_CASE)
    private val genericTitleRegex = Regex(
        """^(track|audio|song|recording|voice|memo|aud|vid|clip|file|sound)[\s_\-#]*\d*$""",
        RegexOption.IGNORE_CASE
    )
    private val upperAcronyms = setOf("DJ", "MC", "LP", "EP", "HD", "TV", "UK", "US", "USA", "NYC", "LA", "II", "III", "IV", "OG")
    private val lowerConnectors = setOf("a", "an", "and", "at", "but", "by", "for", "from", "in", "into", "of", "on", "or", "the", "to", "with")

    fun auditTrack(track: LibraryTrackEntity): TrackTagAudit {
        val issues = mutableListOf<TagIssueType>()

        var workingTitle = track.title.ifBlank { track.displayName }.trim()
        var workingArtist = track.artist.trim()
        var workingAlbum = track.album.trim()

        val rawTitle = workingTitle
        val artistMissing = workingArtist.lowercase(Locale.US) in unknownPlaceholders
        val albumMissing = workingAlbum.lowercase(Locale.US) in unknownPlaceholders

        // 1. Strip audio file extensions & web/bitrate noise from title
        val strippedExt = fileExtRegex.replace(workingTitle, "")
            .let { bitrateTagRegex.replace(it, "") }
            .let { releaseJunkRegex.replace(it, "") }
            .replace('_', ' ')
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        if (strippedExt != workingTitle) {
            issues.add(TagIssueType.FILENAME_NOISE)
            workingTitle = strippedExt
        }

        // 2. Strip leading track numbers like "01 - " or "04. "
        val noTrackNum = leadingTrackNumRegex.replace(workingTitle, "").trim()
        if (noTrackNum != workingTitle && noTrackNum.isNotBlank()) {
            issues.add(TagIssueType.FILENAME_NOISE)
            workingTitle = noTrackNum
        }

        // 3. Split "Artist - Title" if artist is missing and title contains separator
        if (artistMissing && " - " in workingTitle) {
            val parts = workingTitle.split(" - ", limit = 2)
            val candidateArtist = parts[0].trim()
            val candidateTitle = parts[1].trim()
            if (candidateArtist.isNotBlank() && candidateTitle.isNotBlank()) {
                workingArtist = candidateArtist
                workingTitle = candidateTitle
                issues.add(TagIssueType.ARTIST_IN_TITLE)
            }
        }

        // 4. Clean artist & album strings of noise
        workingArtist = cleanFieldNoise(workingArtist)
        workingAlbum = cleanFieldNoise(workingAlbum)

        if (workingArtist.lowercase(Locale.US) in unknownPlaceholders) {
            issues.add(TagIssueType.MISSING_ARTIST)
            workingArtist = "Unknown Artist"
        }
        if (workingAlbum.lowercase(Locale.US) in unknownPlaceholders) {
            issues.add(TagIssueType.MISSING_ALBUM)
            workingAlbum = "Single"
        }

        // 5. Standardize featuring notation -> feat.
        val standardizedFeatTitle = normalizeFeaturing(workingTitle)
        if (standardizedFeatTitle != workingTitle) {
            issues.add(TagIssueType.FEAT_FORMAT)
            workingTitle = standardizedFeatTitle
        }
        workingArtist = normalizeFeaturing(workingArtist)

        // 6. Standardize Title Case if ALL CAPS or all lowercase
        val casedTitle = toStandardTitleCaseIfMessy(workingTitle)
        val casedArtist = toStandardTitleCaseIfMessy(workingArtist)
        val casedAlbum = toStandardTitleCaseIfMessy(workingAlbum)
        if (casedTitle != workingTitle || casedArtist != workingArtist || casedAlbum != workingAlbum) {
            issues.add(TagIssueType.CASE_FORMAT)
            workingTitle = casedTitle
            workingArtist = casedArtist
            workingAlbum = casedAlbum
        }

        val isGenericTitle = genericTitleRegex.matches(workingTitle.trim()) ||
            workingTitle.lowercase(Locale.US) in unknownPlaceholders
        if (isGenericTitle) {
            issues.add(TagIssueType.GENERIC_TITLE)
        }

        val needsAi = (workingArtist == "Unknown Artist" || isGenericTitle) &&
            rawTitle.isNotBlank()

        return TrackTagAudit(
            track = track,
            issues = issues.distinct(),
            proposedTitle = workingTitle.ifBlank { track.displayName },
            proposedArtist = workingArtist.ifBlank { "Unknown Artist" },
            proposedAlbum = workingAlbum.ifBlank { "Single" },
            needsAiLookup = needsAi
        )
    }

    fun auditLibrary(tracks: List<LibraryTrackEntity>): List<TrackTagAudit> =
        tracks.map { auditTrack(it) }

    fun applyStandardization(track: LibraryTrackEntity): LibraryTrackEntity {
        val audit = auditTrack(track)
        return track.copy(
            title = audit.proposedTitle,
            artist = audit.proposedArtist,
            album = audit.proposedAlbum
        )
    }

    private fun cleanFieldNoise(input: String): String {
        return fileExtRegex.replace(input, "")
            .let { bitrateTagRegex.replace(it, "") }
            .replace('_', ' ')
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    private fun normalizeFeaturing(text: String): String {
        return featRegex.replace(text) { matchResult ->
            val raw = matchResult.value.trim().lowercase(Locale.US)
            if (raw.startsWith("feat.")) "feat. " else "feat. "
        }
    }

    private fun toStandardTitleCaseIfMessy(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return trimmed
        val letters = trimmed.filter { it.isLetter() }
        if (letters.isEmpty()) return trimmed

        val allUpper = letters.all { it.isUpperCase() }
        val allLower = letters.all { it.isLowerCase() }
        if (!allUpper && !allLower) return trimmed

        val words = trimmed.split(Regex("""\s+"""))
        return words.mapIndexed { idx, word ->
            val cleanUpper = word.uppercase(Locale.US)
            when {
                cleanUpper == "FEAT." || cleanUpper == "FT." -> "feat."
                cleanUpper in upperAcronyms -> cleanUpper
                idx > 0 && idx < words.lastIndex && word.lowercase(Locale.US) in lowerConnectors ->
                    word.lowercase(Locale.US)
                else -> word.lowercase(Locale.US).replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                }
            }
        }.joinToString(" ")
    }
}
