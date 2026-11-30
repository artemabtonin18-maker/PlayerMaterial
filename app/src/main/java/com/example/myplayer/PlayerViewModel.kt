package com.example.myplayer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    val player: Player = PlayerHolder.player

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

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            _currentIndex.value = player.currentMediaItemIndex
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

    // Индекс следующего трека с учётом перемешивания, или -1 если его нет
    fun nextIndex(): Int = player.nextMediaItemIndex

    fun jumpTo(index: Int) {
        player.seekTo(index, 0L)
        player.play()
    }

    override fun onCleared() {
        player.removeListener(listener)
        super.onCleared()
    }
}
