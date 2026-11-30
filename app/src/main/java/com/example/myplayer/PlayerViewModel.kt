package com.example.myplayer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class StatsState(
    val totalPlays: Int,
    val weekPlays: Int,
    val topTracks: List<Pair<String, Int>>,
    val topArtists: List<Pair<String, Int>>
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    val player: Player = PlayerHolder.player

    private val dao = AppDatabase.get(application).dao()

    val playlists: Flow<List<PlaylistEntity>> = dao.playlists()

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _currentIndex = MutableStateFlow(
        if (player.mediaItemCount > 0) player.currentMediaItemIndex else -1
    )
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _isPlaying = MutableStateFlow(player.isPlaying)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _shuffle = MutableStateFlow(player.shuffleModeEnabled)
    val shuffle: StateFlow<Boolean> = _shuffle.asStateFlow()

    private val _repeatOne = MutableStateFlow(player.repeatMode == Player.REPEAT_MODE_ONE)
    val repeatOne: StateFlow<Boolean> = _repeatOne.asStateFlow()

    private val _speed = MutableStateFlow(player.playbackParameters.speed)
    val speed: StateFlow<Float> = _speed.asStateFlow()

    private val _stats = MutableStateFlow<StatsState?>(null)
    val stats: StateFlow<StatsState?> = _stats.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            _currentIndex.value = player.currentMediaItemIndex
            val id = mediaItem?.mediaId?.toLongOrNull() ?: return
            val artist = _tracks.value.firstOrNull { it.id == id }?.artist ?: "Неизвестный исполнитель"
            recordPlay(id, artist)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _shuffle.value = shuffleModeEnabled
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _repeatOne.value = repeatMode == Player.REPEAT_MODE_ONE
        }
    }

    init {
        player.addListener(listener)
    }

    fun loadTracks() {
        viewModelScope.launch(Dispatchers.IO) {
            val list = TrackRepository.load(getApplication())
            _tracks.value = list
        }
    }

    fun playAt(index: Int) {
        val list = _tracks.value
        if (index !in list.indices) return

        val items = list.map { track ->
            MediaItem.Builder()
                .setMediaId(track.id.toString())
                .setUri(track.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .build()
                )
                .build()
        }

        player.setMediaItems(items, index, 0L)
        player.prepare()
        player.play()
    }

    fun togglePlayPause() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun next() {
        player.seekToNextMediaItem()
    }

    fun previous() {
        player.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs)
    }

    fun toggleShuffle() {
        player.shuffleModeEnabled = !player.shuffleModeEnabled
    }

    fun toggleRepeat() {
        player.repeatMode =
            if (player.repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF
            else Player.REPEAT_MODE_ONE
    }

    // Скорость от 0.5x до 2x, тон не меняется
    fun setSpeed(value: Float) {
        val s = value.coerceIn(0.5f, 2f)
        player.setPlaybackParameters(PlaybackParameters(s))
        _speed.value = s
    }

    fun nextIndex(): Int = player.nextMediaItemIndex

    fun jumpTo(index: Int) {
        player.seekTo(index, 0L)
        player.play()
    }

    // Плейлисты

    fun createPlaylist(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            dao.insertPlaylist(PlaylistEntity(name = clean))
        }
    }

    fun createPlaylistAndAdd(name: String, trackId: Long) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val id = dao.insertPlaylist(PlaylistEntity(name = clean))
            dao.addTrackToPlaylist(
                PlaylistTrackEntity(playlistId = id, trackId = trackId, addedAt = System.currentTimeMillis())
            )
        }
    }

    fun addToPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.addTrackToPlaylist(
                PlaylistTrackEntity(playlistId = playlistId, trackId = trackId, addedAt = System.currentTimeMillis())
            )
        }
    }

    fun removeFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.clearPlaylistTracks(playlistId)
            dao.deletePlaylist(playlistId)
        }
    }

    fun playlistTrackIds(playlistId: Long): Flow<List<Long>> = dao.trackIdsFor(playlistId)

    // Статистика

    private fun recordPlay(trackId: Long, artist: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.insertPlayEvent(
                PlayEventEntity(trackId = trackId, artist = artist, playedAt = System.currentTimeMillis())
            )
        }
    }

    fun loadStats() {
        viewModelScope.launch(Dispatchers.IO) {
            val since = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
            val total = dao.playsSince(0L)
            val week = dao.playsSince(since)
            val byTrack = dao.topTracksSince(since)
            val byArtist = dao.topArtistsSince(since)
            val list = _tracks.value

            _stats.value = StatsState(
                totalPlays = total,
                weekPlays = week,
                topTracks = byTrack.map { row ->
                    val title = list.firstOrNull { it.id == row.trackId }?.title
                        ?: "Трек #${row.trackId}"
                    title to row.cnt
                },
                topArtists = byArtist.map { it.artist to it.cnt }
            )
        }
    }

    fun clearStats() {
        viewModelScope.launch(Dispatchers.IO) {
            dao.clearStats()
            _stats.value = null
            loadStats()
        }
    }

    override fun onCleared() {
        player.removeListener(listener)
        super.onCleared()
    }
}
