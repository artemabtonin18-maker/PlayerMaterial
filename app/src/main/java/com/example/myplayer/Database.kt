package com.example.myplayer

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String
)

@Entity(tableName = "playlist_tracks", primaryKeys = ["playlistId", "trackId"])
data class PlaylistTrackEntity(
    val playlistId: Long,
    val trackId: Long,
    val addedAt: Long
)

@Entity(tableName = "play_events")
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackId: Long,
    val artist: String,
    val playedAt: Long
)

data class TrackPlayCount(val trackId: Long, val cnt: Int)

data class ArtistPlayCount(val artist: String, val cnt: Int)

@Dao
interface AppDao {

    @Query("SELECT * FROM playlists ORDER BY id DESC")
    fun playlists(): Flow<List<PlaylistEntity>>

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: Long)

    @Query("SELECT trackId FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY addedAt")
    fun trackIdsFor(playlistId: Long): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTrackToPlaylist(item: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long)

    @Insert
    suspend fun insertPlayEvent(event: PlayEventEntity)

    @Query("SELECT COUNT(*) FROM play_events WHERE playedAt >= :since")
    suspend fun playsSince(since: Long): Int

    @Query(
        "SELECT trackId, COUNT(*) AS cnt FROM play_events " +
            "WHERE playedAt >= :since GROUP BY trackId ORDER BY cnt DESC LIMIT 10"
    )
    suspend fun topTracksSince(since: Long): List<TrackPlayCount>

    @Query(
        "SELECT artist, COUNT(*) AS cnt FROM play_events " +
            "WHERE playedAt >= :since GROUP BY artist ORDER BY cnt DESC LIMIT 10"
    )
    suspend fun topArtistsSince(since: Long): List<ArtistPlayCount>

    @Query("DELETE FROM play_events")
    suspend fun clearStats()
}

@Database(
    entities = [PlaylistEntity::class, PlaylistTrackEntity::class, PlayEventEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun dao(): AppDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "player.db"
                ).build().also { instance = it }
            }
    }
}
