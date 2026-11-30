package com.example.myplayer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.os.Bundle
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    private val playerListener = object : Player.Listener {
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            updateLayout()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            updateLayout()
        }
    }

    private val callback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(ACTION_SHUFFLE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_REPEAT, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            val player = session.player
            when (customCommand.customAction) {
                ACTION_SHUFFLE -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                ACTION_REPEAT -> player.repeatMode =
                    if (player.repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF
                    else Player.REPEAT_MODE_ONE
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    override fun onCreate() {
        super.onCreate()
        PlayerHolder.init(this)
        createChannel()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CHANNEL_ID)
                .build()
        )
        mediaSession = MediaSession.Builder(this, PlayerHolder.player)
            .setCallback(callback)
            .build()
        PlayerHolder.player.addListener(playerListener)
        updateLayout()
    }

    private fun buildLayout(): List<CommandButton> {
        val player = PlayerHolder.player
        val shuffleOn = player.shuffleModeEnabled
        val repeatOn = player.repeatMode == Player.REPEAT_MODE_ONE
        return listOf(
            CommandButton.Builder()
                .setDisplayName(if (shuffleOn) "Перемешивание: вкл" else "Перемешивание: выкл")
                .setIconResId(R.drawable.ic_shuffle)
                .setSessionCommand(SessionCommand(ACTION_SHUFFLE, Bundle.EMPTY))
                .build(),
            CommandButton.Builder()
                .setDisplayName(if (repeatOn) "Повтор трека: вкл" else "Повтор трека: выкл")
                .setIconResId(R.drawable.ic_repeat)
                .setSessionCommand(SessionCommand(ACTION_REPEAT, Bundle.EMPTY))
                .build()
        )
    }

    private fun updateLayout() {
        mediaSession?.setCustomLayout(buildLayout())
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Воспроизведение",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            manager.createNotificationChannel(channel)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        PlayerHolder.player.removeListener(playerListener)
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "player_channel_v2"
        const val ACTION_SHUFFLE = "com.example.myplayer.SHUFFLE"
        const val ACTION_REPEAT = "com.example.myplayer.REPEAT"
    }
}
