package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "library_tracks")
data class LibraryTrackEntity(
    @PrimaryKey val id: String,
    val uriString: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val mimeType: String,
    val sizeBytes: Long,
    val displayName: String,
    val indexedAtMs: Long,
    val isSafAdded: Boolean = false
)

@Entity(tableName = "scan_history")
data class ScanHistoryEntity(
    @PrimaryKey val id: String,
    val createdAtMs: Long,
    val sourceType: String,
    val sourceLabel: String,
    val sourceUriString: String?,
    val recognized: Boolean,
    val originalTitle: String,
    val originalArtist: String,
    val originalAlbum: String,
    val analysisJson: String,
    val libraryMatchCount: Int
)
