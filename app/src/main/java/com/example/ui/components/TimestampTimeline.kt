package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ExternalUsageCategory
import com.example.data.model.SampleAnalysisResult
import com.example.data.model.SampleElementType
import com.example.ui.theme.CrateCyan
import com.example.ui.theme.CrateViolet
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.StudioAmber

enum class StemLane(val label: String, val accent: Color) {
    VOCALS("Vocals", ElectricCoral),
    INSTRUMENTALS("Instrumentals", StudioAmber),
    DRUMS_BASS("Drums & Bass", CrateViolet),
    FULL_MIX("Full / Mix", CrateCyan);

    companion object {
        fun fromElement(element: SampleElementType): StemLane = when (element) {
            SampleElementType.VOCALS,
            SampleElementType.SOUND_BITE -> VOCALS
            SampleElementType.INSTRUMENTALS,
            SampleElementType.MELODY -> INSTRUMENTALS
            SampleElementType.DRUMS,
            SampleElementType.BASSLINE -> DRUMS_BASS
            SampleElementType.FULL_TRACK -> FULL_MIX
        }
    }
}

enum class CueOrigin(val badge: String) {
    ORIGINAL_SOURCE("ORIGINAL SOURCE"),
    DJ_SAMPLE("DJ / USED IN"),
    DJ_SET("DJ SET / RADIO"),
    LOCAL_LIBRARY("IN LIBRARY")
}

data class TimestampCue(
    val id: String,
    val title: String,
    val artist: String,
    val originalArtistLabel: String,
    val releaseYear: String,
    val album: String,
    val element: SampleElementType,
    val lane: StemLane,
    val origin: CueOrigin,
    val details: String,
    val timestampLabel: String,
    val startFraction: Float,
    val endFraction: Float,
    val sortSeconds: Int,
    val playableUri: String? = null
)

private val TIME_RANGE_REGEX = Regex("""(\d{1,2}):(\d{2})\s*[-–—to]+\s*(\d{1,2}):(\d{2})""", RegexOption.IGNORE_CASE)
private val SINGLE_TIME_REGEX = Regex("""(\d{1,2}):(\d{2})""")

object TimestampCueBuilder {

    fun buildCues(scan: SampleAnalysisResult): Pair<Int, List<TimestampCue>> {
        val libraryDurationSec = scan.libraryMatches
            .mapNotNull { it.durationMs.takeIf { d -> d > 0L } }
            .maxOrNull()
            ?.div(1000L)
            ?.toInt()
            ?: 0

        val parsedRawSeconds = buildList {
            scan.sampledFrom.forEach { extractMaxSeconds(it.timestampHint)?.let(::add) }
            scan.usedInTracks.forEach { extractMaxSeconds(it.timestampHint)?.let(::add) }
        }
        val estimatedDurationSec = maxOf(
            libraryDurationSec,
            (parsedRawSeconds.maxOrNull() ?: 0) + 25,
            180
        )

        val cues = mutableListOf<TimestampCue>()
        var idx = 0

        scan.sampledFrom.forEach { rel ->
            val (start, end, sortSec, label) = parseTimestampWindow(
                rawHint = rel.timestampHint,
                fallbackIndex = idx,
                totalDurationSec = estimatedDurationSec
            )
            cues += TimestampCue(
                id = "src_${idx++}_${rel.title.hashCode()}",
                title = rel.title,
                artist = rel.artist,
                originalArtistLabel = rel.artist,
                releaseYear = rel.releaseYear,
                album = rel.album,
                element = rel.elementSampled,
                lane = StemLane.fromElement(rel.elementSampled),
                origin = CueOrigin.ORIGINAL_SOURCE,
                details = rel.sampleDetails,
                timestampLabel = label,
                startFraction = start,
                endFraction = end,
                sortSeconds = sortSec
            )
        }

        scan.usedInTracks.forEach { rel ->
            val (start, end, sortSec, label) = parseTimestampWindow(
                rawHint = rel.timestampHint,
                fallbackIndex = idx,
                totalDurationSec = estimatedDurationSec
            )
            cues += TimestampCue(
                id = "use_${idx++}_${rel.title.hashCode()}",
                title = rel.title,
                artist = rel.artist,
                originalArtistLabel = scan.originalTrack.artist,
                releaseYear = rel.releaseYear,
                album = rel.album,
                element = rel.elementSampled,
                lane = StemLane.fromElement(rel.elementSampled),
                origin = CueOrigin.DJ_SAMPLE,
                details = rel.sampleDetails,
                timestampLabel = label,
                startFraction = start,
                endFraction = end,
                sortSeconds = sortSec
            )
        }

        scan.externalAppearances
            .filter { it.category == ExternalUsageCategory.DJ_MIX_RADIO }
            .forEach { place ->
                val (start, end, sortSec, label) = parseTimestampWindow(
                    rawHint = place.usageDetails,
                    fallbackIndex = idx,
                    totalDurationSec = estimatedDurationSec
                )
                cues += TimestampCue(
                    id = "dj_${idx++}_${place.mediaTitle.hashCode()}",
                    title = place.mediaTitle,
                    artist = place.creatorOrNetwork.ifBlank { "DJ Mix / Radio" },
                    originalArtistLabel = scan.originalTrack.artist,
                    releaseYear = place.yearOrEra,
                    album = place.category.displayLabel,
                    element = place.elementUsed,
                    lane = StemLane.fromElement(place.elementUsed),
                    origin = CueOrigin.DJ_SET,
                    details = place.usageDetails,
                    timestampLabel = label,
                    startFraction = start,
                    endFraction = end,
                    sortSeconds = sortSec
                )
            }

        scan.libraryMatches.forEach { match ->
            val (start, end, sortSec, label) = parseTimestampWindow(
                rawHint = match.matchReason,
                fallbackIndex = idx,
                totalDurationSec = estimatedDurationSec
            )
            cues += TimestampCue(
                id = "lib_${idx++}_${match.trackId}",
                title = match.title,
                artist = match.artist,
                originalArtistLabel = scan.originalTrack.artist,
                releaseYear = "",
                album = match.album,
                element = match.matchedElement,
                lane = StemLane.fromElement(match.matchedElement),
                origin = CueOrigin.LOCAL_LIBRARY,
                details = match.matchReason,
                timestampLabel = label,
                startFraction = start,
                endFraction = end,
                sortSeconds = sortSec,
                playableUri = match.contentUriString
            )
        }

        return estimatedDurationSec to cues.sortedWith(
            compareBy<TimestampCue>({ it.sortSeconds }, { it.lane.ordinal })
        )
    }

    private fun extractMaxSeconds(raw: String): Int? {
        if (raw.isBlank()) return null
        val rangeMatch = TIME_RANGE_REGEX.find(raw)
        if (rangeMatch != null) {
            val endMin = rangeMatch.groupValues[3].toIntOrNull() ?: 0
            val endSec = rangeMatch.groupValues[4].toIntOrNull() ?: 0
            return endMin * 60 + endSec
        }
        val singleMatch = SINGLE_TIME_REGEX.find(raw)
        if (singleMatch != null) {
            val min = singleMatch.groupValues[1].toIntOrNull() ?: 0
            val sec = singleMatch.groupValues[2].toIntOrNull() ?: 0
            return min * 60 + sec
        }
        return null
    }

    private data class ParsedWindow(
        val startFraction: Float,
        val endFraction: Float,
        val sortSeconds: Int,
        val displayLabel: String
    )

    private fun parseTimestampWindow(
        rawHint: String,
        fallbackIndex: Int,
        totalDurationSec: Int
    ): ParsedWindow {
        val dur = totalDurationSec.coerceAtLeast(60).toFloat()
        val hint = rawHint.trim()

        val rangeMatch = TIME_RANGE_REGEX.find(hint)
        if (rangeMatch != null) {
            val sMin = rangeMatch.groupValues[1].toIntOrNull() ?: 0
            val sSec = rangeMatch.groupValues[2].toIntOrNull() ?: 0
            val eMin = rangeMatch.groupValues[3].toIntOrNull() ?: 0
            val eSec = rangeMatch.groupValues[4].toIntOrNull() ?: 0
            val startS = (sMin * 60 + sSec).coerceAtLeast(0)
            val endS = (eMin * 60 + eSec).coerceAtLeast(startS + 10)
            val label = "${formatClock(startS)}–${formatClock(endS)}"
            return ParsedWindow(
                startFraction = (startS / dur).coerceIn(0f, 0.90f),
                endFraction = (endS / dur).coerceIn((startS / dur) + 0.08f, 1f),
                sortSeconds = startS,
                displayLabel = label
            )
        }

        val singleMatch = SINGLE_TIME_REGEX.find(hint)
        if (singleMatch != null) {
            val min = singleMatch.groupValues[1].toIntOrNull() ?: 0
            val sec = singleMatch.groupValues[2].toIntOrNull() ?: 0
            val startS = (min * 60 + sec).coerceAtLeast(0)
            val endS = startS + (totalDurationSec * 0.14f).toInt().coerceAtLeast(16)
            val shortSection = hint.replace(singleMatch.value, "").trim(' ', '-', '•', '(', ')')
            val label = if (shortSection.isNotBlank() && shortSection.length <= 14) {
                "${formatClock(startS)} $shortSection"
            } else {
                formatClock(startS)
            }
            return ParsedWindow(
                startFraction = (startS / dur).coerceIn(0f, 0.88f),
                endFraction = (endS / dur).coerceIn((startS / dur) + 0.10f, 1f),
                sortSeconds = startS,
                displayLabel = label
            )
        }

        val lower = hint.lowercase()
        val (sF, eF, label) = when {
            "intro" in lower || "opening" in lower -> Triple(0.00f, 0.18f, "Intro")
            "verse 1" in lower || "first verse" in lower -> Triple(0.14f, 0.34f, "Verse 1")
            "pre-chorus" in lower || "buildup" in lower -> Triple(0.28f, 0.42f, "Pre-Chorus")
            "chorus" in lower || "hook" in lower -> Triple(0.36f, 0.56f, "Chorus / Hook")
            "drop" in lower -> Triple(0.42f, 0.62f, "Drop")
            "verse 2" in lower || "second verse" in lower -> Triple(0.52f, 0.72f, "Verse 2")
            "bridge" in lower || "break" in lower -> Triple(0.66f, 0.82f, "Bridge / Break")
            "outro" in lower || "ending" in lower -> Triple(0.82f, 1.00f, "Outro")
            "loop" in lower || "throughout" in lower || "main" in lower || "full" in lower ->
                Triple(0.04f, 0.96f, "Throughout")
            else -> {
                val slotStart = ((fallbackIndex * 0.17f) % 0.76f)
                val slotEnd = (slotStart + 0.20f).coerceAtMost(1f)
                val estStart = (slotStart * dur).toInt()
                Triple(
                    slotStart,
                    slotEnd,
                    if (hint.isNotBlank() && hint.length <= 18) hint else "~${formatClock(estStart)}"
                )
            }
        }
        return ParsedWindow(
            startFraction = sF,
            endFraction = eF.coerceAtLeast(sF + 0.08f).coerceAtMost(1f),
            sortSeconds = (sF * dur).toInt(),
            displayLabel = label
        )
    }

    fun formatClock(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val m = safe / 60
        val s = safe % 60
        return "%d:%02d".format(java.util.Locale.US, m, s)
    }
}

@Composable
fun MultiStemTimelineChart(
    cues: List<TimestampCue>,
    totalDurationSeconds: Int,
    selectedCueId: String?,
    onSelectCue: (TimestampCue) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeLanes = listOf(StemLane.VOCALS, StemLane.INSTRUMENTALS, StemLane.DRUMS_BASS, StemLane.FULL_MIX)
    val trackBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val gridLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val outlineHighlight = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                RoundedCornerShape(16.dp)
            )
            .padding(14.dp)
    ) {
        // Time Ruler Row
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 94.dp, bottom = 6.dp)
        ) {
            val marks = listOf(0, totalDurationSeconds / 4, totalDurationSeconds / 2, (totalDurationSeconds * 3) / 4, totalDurationSeconds)
            marks.forEach { sec ->
                Text(
                    text = TimestampCueBuilder.formatClock(sec),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Stem Lanes
        activeLanes.forEach { lane ->
            val laneCues = cues.filter { it.lane == lane }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.width(94.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(lane.accent)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = lane.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (laneCues.isNotEmpty()) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(trackBg)
                ) {
                    // Subtle quarter-beat vertical guides
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                    listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                        val x = size.width * frac
                        drawLine(
                            color = gridLineColor,
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    }

                    // Render each timestamp block
                    laneCues.forEach { cue ->
                        val left = size.width * cue.startFraction
                        val width = ((cue.endFraction - cue.startFraction) * size.width)
                            .coerceAtLeast(10.dp.toPx())
                            .coerceAtMost(size.width - left)
                        val isSelected = cue.id == selectedCueId
                        drawRoundRect(
                            color = if (isSelected) lane.accent else lane.accent.copy(alpha = 0.72f),
                            topLeft = Offset(left, 3.dp.toPx()),
                            size = Size(width, size.height - 6.dp.toPx()),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                        )
                        if (isSelected) {
                            drawRoundRect(
                                color = outlineHighlight,
                                topLeft = Offset(left, 3.dp.toPx()),
                                size = Size(width, size.height - 6.dp.toPx()),
                                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
                            )
                        }
                    }
                }
            }
        }

        // Selected Cue Quick Readout Strip (interactive chips when cues exist)
        val activeCue = cues.firstOrNull { it.id == selectedCueId } ?: cues.firstOrNull()
        if (activeCue != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(activeCue.lane.accent.copy(alpha = 0.14f))
                    .border(
                        1.dp,
                        activeCue.lane.accent.copy(alpha = 0.45f),
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelectCue(activeCue) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("timeline_selected_cue_banner")
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${activeCue.timestampLabel} • ${activeCue.element.displayLabel.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = activeCue.lane.accent
                    )
                    Text(
                        text = "${activeCue.title} — ${activeCue.artist}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = activeCue.lane.accent.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = activeCue.origin.badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = activeCue.lane.accent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
