package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SampleCrateDao {

    @Query("SELECT * FROM library_tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeLibraryTracks(): Flow<List<LibraryTrackEntity>>

    @Query("SELECT * FROM library_tracks ORDER BY title COLLATE NOCASE ASC")
    suspend fun getAllLibraryTracks(): List<LibraryTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLibraryTracks(tracks: List<LibraryTrackEntity>)

    @Query("DELETE FROM library_tracks WHERE isSafAdded = 0")
    suspend fun clearMediaStoreTracks()

    @Query("DELETE FROM library_tracks")
    suspend fun clearAllLibraryTracks()

    @Query("DELETE FROM library_tracks WHERE id = :trackId")
    suspend fun deleteLibraryTrack(trackId: String)

    @Query("SELECT * FROM scan_history ORDER BY createdAtMs DESC")
    fun observeScanHistory(): Flow<List<ScanHistoryEntity>>

    @Query("SELECT * FROM scan_history WHERE id = :scanId LIMIT 1")
    suspend fun getScanById(scanId: String): ScanHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScan(scan: ScanHistoryEntity)

    @Query("DELETE FROM scan_history WHERE id = :scanId")
    suspend fun deleteScanById(scanId: String)

    @Query("DELETE FROM scan_history")
    suspend fun clearAllScans()
}
