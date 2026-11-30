package com.example.myplayer

import android.content.Context
import android.media.audiofx.Equalizer
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EqInfo(
    val enabled: Boolean,
    val minLevel: Int,
    val maxLevel: Int,
    val centersHz: List<Int>,
    val levels: List<Int>,
    val presetNames: List<String>
)

object PlayerHolder {

    lateinit var player: ExoPlayer
        private set

    lateinit var settings: SettingsStore
        private set

    private var equalizer: Equalizer? = null

    private val _eqState = MutableStateFlow<EqInfo?>(null)
    val eqState: StateFlow<EqInfo?> = _eqState.asStateFlow()

    private val handler = Handler(Looper.getMainLooper())

    // Время, когда таймер сна остановит плеер (мс), или null, если таймер выключен
    private val _sleepEnd = MutableStateFlow<Long?>(null)
    val sleepEnd: StateFlow<Long?> = _sleepEnd.asStateFlow()

    private val sleepRunnable = Runnable {
        player.pause()
        _sleepEnd.value = null
    }

    @Synchronized
    fun init(context: Context) {
        if (::player.isInitialized) return
        val app = context.applicationContext
        settings = SettingsStore(app)
        FavoritesStore.init(app)
        ExplicitStore.init(app)
        player = ExoPlayer.Builder(app).build()
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                attachEqualizer(audioSessionId)
            }
        })
        attachEqualizer(player.audioSessionId)
    }

    fun startSleepTimer(minutes: Int) {
        handler.removeCallbacks(sleepRunnable)
        val delayMs = minutes * 60_000L
        handler.postDelayed(sleepRunnable, delayMs)
        _sleepEnd.value = System.currentTimeMillis() + delayMs
    }

    fun cancelSleepTimer() {
        handler.removeCallbacks(sleepRunnable)
        _sleepEnd.value = null
    }

    private fun attachEqualizer(sessionId: Int) {
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return
        equalizer?.release()
        equalizer = try {
            Equalizer(0, sessionId).also { applySaved(it) }
        } catch (e: Exception) {
            null
        }
        publish()
    }

    private fun applySaved(eq: Equalizer) {
        eq.enabled = settings.eqEnabled
        val range = eq.bandLevelRange
        val saved = settings.bandLevels
        val count = eq.numberOfBands.toInt()
        for (band in 0 until count) {
            val level = saved.getOrNull(band) ?: continue
            val clamped = level.coerceIn(range[0].toInt(), range[1].toInt())
            eq.setBandLevel(band.toShort(), clamped.toShort())
        }
    }

    private fun currentLevels(eq: Equalizer): List<Int> {
        val count = eq.numberOfBands.toInt()
        return (0 until count).map { eq.getBandLevel(it.toShort()).toInt() }
    }

    private fun publish() {
        val eq = equalizer
        if (eq == null) {
            _eqState.value = null
            return
        }
        val range = eq.bandLevelRange
        val count = eq.numberOfBands.toInt()
        val presetCount = eq.numberOfPresets.toInt()
        _eqState.value = EqInfo(
            enabled = eq.enabled,
            minLevel = range[0].toInt(),
            maxLevel = range[1].toInt(),
            centersHz = (0 until count).map { eq.getCenterFreq(it.toShort()) / 1000 },
            levels = currentLevels(eq),
            presetNames = (0 until presetCount).map { eq.getPresetName(it.toShort()) }
        )
    }

    fun setEnabled(on: Boolean) {
        val eq = equalizer ?: return
        eq.enabled = on
        settings.saveEqEnabled(on)
        publish()
    }

    fun setBand(index: Int, levelMb: Int) {
        val eq = equalizer ?: return
        eq.setBandLevel(index.toShort(), levelMb.toShort())
        settings.saveBandLevels(currentLevels(eq))
        publish()
    }

    fun usePreset(index: Int) {
        val eq = equalizer ?: return
        eq.usePreset(index.toShort())
        settings.saveBandLevels(currentLevels(eq))
        publish()
    }
}
