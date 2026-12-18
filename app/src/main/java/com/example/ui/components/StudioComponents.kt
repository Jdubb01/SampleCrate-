package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ExternalUsageCategory
import com.example.data.model.ExternalUsagePlace
import com.example.data.model.HumCandidate
import com.example.data.model.LibraryMatchType
import com.example.data.model.LibraryTrackMatch
import com.example.data.model.SampleElementType
import com.example.data.model.SampleRelation
import com.example.ui.theme.CrateCyan
import com.example.ui.theme.CrateCyanContainer
import com.example.ui.theme.CrateViolet
import com.example.ui.theme.CrateVioletContainer
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.ElectricCoralContainer
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberContainer
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import java.util.Locale

@Composable
fun VinylPulseOrb(
    isListening: Boolean,
    isAnalyzing: Boolean,
    isHumMode: Boolean = false,
    amplitudes: List<Float>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "vinyl_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening || isAnalyzing) 1.18f else 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isListening) 900 else 2200,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val rotationPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    val activeAccent = when {
        isListening -> if (isHumMode) CrateViolet else ElectricCoral
        isAnalyzing -> CrateCyan
        isHumMode -> CrateViolet
        else -> StudioAmber
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(230.dp)
            .testTag(if (isListening) "stop_listening_orb" else "start_listening_orb")
    ) {
        Canvas(modifier = Modifier.size(230.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.36f

            // Ambient radial halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeAccent.copy(alpha = if (isListening) 0.34f else 0.22f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * 1.45f * pulseScale
                ),
                radius = baseRadius * 1.45f * pulseScale,
                center = center
            )

            // Outer pulsing ring
            drawCircle(
                color = activeAccent.copy(alpha = if (isListening) 0.65f else 0.28f),
                radius = baseRadius * 1.16f * pulseScale,
                center = center,
                style = Stroke(width = if (isListening) 3.dp.toPx() else 1.5.dp.toPx())
            )

            // Vinyl grooves
            val grooveRadii = listOf(1.0f, 0.88f, 0.76f)
            grooveRadii.forEachIndexed { idx, factor ->
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f + idx * 0.02f),
                    radius = baseRadius * factor,
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            // Live audio amplitude radial ticks around the vinyl perimeter
            if (isListening && amplitudes.isNotEmpty()) {
                val barCount = amplitudes.size
                amplitudes.forEachIndexed { index, amp ->
                    val angleDeg = (index.toFloat() / barCount) * 360f + rotationPhase * 0.25f
                    val rad = Math.toRadians(angleDeg.toDouble())
                    val innerR = baseRadius * 1.03f
                    val barLen = (8.dp.toPx() + amp * 22.dp.toPx())
                    val start = Offset(
                        x = center.x + (innerR * kotlin.math.cos(rad)).toFloat(),
                        y = center.y + (innerR * kotlin.math.sin(rad)).toFloat()
                    )
                    val end = Offset(
                        x = center.x + ((innerR + barLen) * kotlin.math.cos(rad)).toFloat(),
                        y = center.y + ((innerR + barLen) * kotlin.math.sin(rad)).toFloat()
                    )
                    drawLine(
                        color = activeAccent.copy(alpha = 0.55f + amp * 0.45f),
                        start = start,
                        end = end,
                        strokeWidth = 3.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                }
            }
        }

        // Interactive center spindle button (> 48dp touch target)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(132.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            activeAccent,
                            when {
                                isListening && isHumMode -> Color(0xFF7C3AED)
                                isListening -> Color(0xFFD93838)
                                isHumMode -> Color(0xFF7C3AED)
                                else -> Color(0xFFD97706)
                            }
                        )
                    )
                )
                .border(3.dp, StudioObsidian, CircleShape)
                .clickable(enabled = !isAnalyzing, onClick = onClick)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = when {
                        isListening -> Icons.Rounded.Stop
                        isAnalyzing -> Icons.Rounded.GraphicEq
                        isHumMode -> Icons.Rounded.RecordVoiceOver
                        else -> Icons.Rounded.Mic
                    },
                    contentDescription = when {
                        isListening -> stringResource(R.string.tap_to_stop)
                        isAnalyzing -> stringResource(R.string.analyzing_audio)
                        isHumMode -> stringResource(R.string.hum_mode_title)
                        else -> stringResource(R.string.tap_to_listen)
                    },
                    tint = StudioObsidian,
                    modifier = Modifier.size(38.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = when {
                        isListening -> "STOP"
                        isAnalyzing -> "SCANNING"
                        isHumMode -> "HUM / SING"
                        else -> "LISTEN"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = StudioObsidian
                )
            }
        }
    }
}

@Composable
fun LiveWaveformStrip(
    amplitudes: List<Float>,
    accentColor: Color = ElectricCoral,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
    ) {
        val count = amplitudes.size.coerceAtLeast(1)
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2.dp.toPx())
        val centerY = size.height / 2f

        amplitudes.forEachIndexed { idx, amp ->
            val barH = (size.height * amp.coerceIn(0.1f, 1f)).coerceAtLeast(4.dp.toPx())
            val x = idx * (barWidth + gap)
            drawRoundRect(
                color = accentColor.copy(alpha = 0.45f + amp * 0.55f),
                topLeft = Offset(x, centerY - barH / 2f),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun ElementBadgeChip(
    element: SampleElementType,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (element) {
        SampleElementType.VOCALS, SampleElementType.SOUND_BITE -> ElectricCoralContainer to ElectricCoral
        SampleElementType.DRUMS -> CrateVioletContainer to CrateViolet
        SampleElementType.FULL_TRACK, SampleElementType.BASSLINE -> CrateCyanContainer to CrateCyan
        SampleElementType.INSTRUMENTALS, SampleElementType.MELODY -> StudioAmberContainer to StudioAmber
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Text(
            text = element.displayLabel.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SampleRelationCard(
    relation: SampleRelation,
    isSourceSample: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, StudioOutline.copy(alpha = 0.65f), MaterialTheme.shapes.medium)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                ElementBadgeChip(element = relation.elementSampled)
                if (relation.releaseYear.isNotBlank() || relation.timestampHint.isNotBlank()) {
                    val metaText = listOf(relation.releaseYear, relation.timestampHint)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = relation.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = buildString {
                    append(relation.artist)
                    if (relation.album.isNotBlank()) {
                        append(" — ")
                        append(relation.album)
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isSourceSample) StudioAmber else MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (relation.sampleDetails.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = relation.sampleDetails,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                )
            }
        }
    }
}

@Composable
fun ExternalUsageCard(
    place: ExternalUsagePlace,
    modifier: Modifier = Modifier
) {
    val (categoryIcon, accentColor, containerColor) = when (place.category) {
        ExternalUsageCategory.FILM_TRAILER -> Triple(Icons.Rounded.Movie, StudioAmber, StudioAmberContainer)
        ExternalUsageCategory.TV_COMMERCIAL -> Triple(Icons.Rounded.Tv, ElectricCoral, ElectricCoralContainer)
        ExternalUsageCategory.VIDEO_GAME -> Triple(Icons.Rounded.SportsEsports, CrateCyan, CrateCyanContainer)
        ExternalUsageCategory.DJ_MIX_RADIO -> Triple(Icons.Rounded.Headphones, CrateViolet, CrateVioletContainer)
        ExternalUsageCategory.VIRAL_MEME_PODCAST -> Triple(Icons.Rounded.Podcasts, ElectricCoral, ElectricCoralContainer)
        ExternalUsageCategory.OTHER_AUDIO -> Triple(Icons.Rounded.Public, StudioAmber, StudioAmberContainer)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, accentColor.copy(alpha = 0.4f), MaterialTheme.shapes.medium)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = containerColor,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = categoryIcon,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = place.category.displayLabel.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor
                            )
                        }
                    }
                    ElementBadgeChip(element = place.elementUsed)
                }

                if (place.yearOrEra.isNotBlank()) {
                    Text(
                        text = place.yearOrEra,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = place.mediaTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )

            if (place.creatorOrNetwork.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = place.creatorOrNetwork,
                    style = MaterialTheme.typography.bodyMedium,
                    color = accentColor
                )
            }

            if (place.usageDetails.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = place.usageDetails,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                )
            }
        }
    }
}

@Composable
fun HumCandidateCard(
    candidate: HumCandidate,
    onTraceCandidate: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CrateViolet.copy(alpha = 0.45f), MaterialTheme.shapes.medium)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = CrateVioletContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${candidate.confidence.uppercase()} MATCH",
                        style = MaterialTheme.typography.labelSmall,
                        color = CrateViolet,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (candidate.releaseYear.isNotBlank()) {
                    Text(
                        text = candidate.releaseYear,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = candidate.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = buildString {
                    append(candidate.artist)
                    if (candidate.album.isNotBlank()) {
                        append(" — ")
                        append(candidate.album)
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = CrateViolet
            )

            if (candidate.whyItMatches.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = candidate.whyItMatches,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = onTraceCandidate,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = CrateViolet,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Trace Samples & Places", color = CrateViolet)
            }
        }
    }
}

@Composable
fun LibraryMatchCard(
    match: LibraryTrackMatch,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CrateCyanContainer.copy(alpha = 0.35f)),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CrateCyan.copy(alpha = 0.45f), MaterialTheme.shapes.medium)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CrateCyan.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.LibraryMusic,
                    contentDescription = null,
                    tint = CrateCyan,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = CrateCyan.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = when (match.matchType) {
                                LibraryMatchType.METADATA_EXACT -> "EXACT MATCH"
                                LibraryMatchType.METADATA_SAMPLE_LINEAGE -> "SAMPLE MATCH"
                                LibraryMatchType.AUDIO_AI_DETECTED -> "AI AUDIO MATCH"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = CrateCyan,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    ElementBadgeChip(element = match.matchedElement)
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = match.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "${match.artist} • ${formatDurationMs(match.durationMs)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (match.matchReason.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = match.matchReason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                    )
                }
            }

            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.testTag("play_match_${match.trackId}")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause track" else "Play track",
                    tint = CrateCyan,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
fun SectionHeaderLabel(
    title: String,
    count: Int? = null,
    accentColor: Color = StudioAmber,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = Icons.Rounded.Album,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = accentColor,
            fontWeight = FontWeight.Bold
        )
        if (count != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = StudioSurfaceHigh,
                shape = CircleShape
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

fun formatDurationMs(durationMs: Long): String {
    if (durationMs <= 0L) return "0:00"
    val totalSecs = durationMs / 1000L
    val mins = totalSecs / 60L
    val secs = totalSecs % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}
