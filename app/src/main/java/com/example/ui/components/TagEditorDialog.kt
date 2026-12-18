package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.LibraryTrackEntity
import com.example.data.local.TrackTagAudit
import com.example.ui.theme.CrateCyan
import com.example.ui.theme.CrateCyanContainer
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberContainer
import com.example.ui.theme.StudioObsidian
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagEditorDialog(
    audit: TrackTagAudit,
    onDismiss: () -> Unit,
    onSaveTags: (title: String, artist: String, album: String) -> Unit,
    onAiIdentifyTrack: suspend (LibraryTrackEntity) -> LibraryTrackEntity?
) {
    val track = audit.track
    val scope = rememberCoroutineScope()

    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var isIdentifying by remember { mutableStateOf(false) }
    var aiStatus by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isIdentifying) onDismiss() },
        title = {
            Text(
                text = "Tag Standard Editor",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (audit.issues.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        audit.issues.forEach { issue ->
                            Surface(
                                color = StudioAmberContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = issue.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioAmber,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        color = CrateCyanContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = CrateCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Meets clean SampleCrate metadata standard",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrateCyan
                            )
                        }
                    }
                }

                if (audit.hasFixableChanges) {
                    OutlinedButton(
                        onClick = {
                            title = audit.proposedTitle
                            artist = audit.proposedArtist
                            album = audit.proposedAlbum
                            aiStatus = "Applied standardized formatting."
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tag_editor_apply_standard")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            tint = StudioAmber,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Apply Suggested Standard")
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Track Title") },
                    singleLine = true,
                    enabled = !isIdentifying,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tag_editor_title_input")
                )

                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("Artist") },
                    singleLine = true,
                    enabled = !isIdentifying,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tag_editor_artist_input")
                )

                OutlinedTextField(
                    value = album,
                    onValueChange = { album = it },
                    label = { Text("Album / Release") },
                    singleLine = true,
                    enabled = !isIdentifying,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tag_editor_album_input")
                )

                Button(
                    onClick = {
                        if (isIdentifying) return@Button
                        isIdentifying = true
                        aiStatus = "Listening to track audio to identify accurate tags…"
                        scope.launch {
                            val identified = runCatching { onAiIdentifyTrack(track) }.getOrNull()
                            isIdentifying = false
                            if (identified != null) {
                                title = identified.title
                                artist = identified.artist
                                album = identified.album
                                aiStatus = "Audio identified & saved clean standard tags."
                            } else {
                                aiStatus = "Could not confidently fingerprint track audio."
                            }
                        }
                    },
                    enabled = !isIdentifying,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrateCyan,
                        contentColor = StudioObsidian
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tag_editor_ai_identify")
                ) {
                    if (isIdentifying) {
                        CircularProgressIndicator(
                            color = StudioObsidian,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isIdentifying) "Identifying Audio…" else "AI Identify Audio Tags")
                }

                if (!aiStatus.isNullOrBlank()) {
                    Text(
                        text = aiStatus ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = CrateCyan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(8.dp)
                            )
                            .border(
                                1.dp,
                                CrateCyan.copy(alpha = 0.35f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveTags(title, artist, album)
                    onDismiss()
                },
                enabled = !isIdentifying && title.isNotBlank(),
                modifier = Modifier.testTag("tag_editor_save_button")
            ) {
                Text("Save Tags")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isIdentifying,
                modifier = Modifier.testTag("tag_editor_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
