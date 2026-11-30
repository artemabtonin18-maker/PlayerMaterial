package com.example.myplayer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("player_settings", Context.MODE_PRIVATE)

    private var _themeMode by mutableStateOf(prefs.getInt(KEY_THEME, 0))
    private var _dynamicColor by mutableStateOf(prefs.getBoolean(KEY_DYNAMIC, true))
    private var _glassEnabled by mutableStateOf(prefs.getBoolean(KEY_GLASS, true))
    private var _glassAlpha by mutableStateOf(prefs.getFloat(KEY_GLASS_ALPHA, 1f))
    private var _devUnlocked by mutableStateOf(prefs.getBoolean(KEY_DEV, false))

    // 0 = системная, 1 = светлая, 2 = тёмная
    val themeMode: Int
        get() = _themeMode

    val dynamicColor: Boolean
        get() = _dynamicColor

    val glassEnabled: Boolean
        get() = _glassEnabled

    // 0.0 = полностью прозрачное стекло, 1.0 = обычная плотность
    val glassAlpha: Float
        get() = _glassAlpha

    val devUnlocked: Boolean
        get() = _devUnlocked

    val eqEnabled: Boolean
        get() = prefs.getBoolean(KEY_EQ_ENABLED, false)

    val bandLevels: List<Int>
        get() = (prefs.getString(KEY_EQ_BANDS, "") ?: "")
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }

    fun setThemeMode(mode: Int) {
        _themeMode = mode
        prefs.edit().putInt(KEY_THEME, mode).apply()
    }

    fun setDynamicColor(on: Boolean) {
        _dynamicColor = on
        prefs.edit().putBoolean(KEY_DYNAMIC, on).apply()
    }

    fun setGlass(on: Boolean) {
        _glassEnabled = on
        prefs.edit().putBoolean(KEY_GLASS, on).apply()
    }

    fun setGlassAlpha(value: Float) {
        _glassAlpha = value.coerceIn(0f, 1f)
        prefs.edit().putFloat(KEY_GLASS_ALPHA, _glassAlpha).apply()
    }

    fun setDevUnlocked(on: Boolean) {
        _devUnlocked = on
        prefs.edit().putBoolean(KEY_DEV, on).apply()
    }

    fun saveEqEnabled(on: Boolean) {
        prefs.edit().putBoolean(KEY_EQ_ENABLED, on).apply()
    }

    fun saveBandLevels(levels: List<Int>) {
        prefs.edit().putString(KEY_EQ_BANDS, levels.joinToString(",")).apply()
    }

    // Сбрасывает настройки к значениям по умолчанию, панель разработчика остаётся открытой
    fun reset() {
        val dev = _devUnlocked
        prefs.edit().clear().putBoolean(KEY_DEV, dev).apply()
        _themeMode = 0
        _dynamicColor = true
        _glassEnabled = true
        _glassAlpha = 1f
    }

    companion object {
        private const val KEY_THEME = "theme_mode"
        private const val KEY_DYNAMIC = "dynamic_color"
        private const val KEY_GLASS = "glass"
        private const val KEY_GLASS_ALPHA = "glass_alpha"
        private const val KEY_DEV = "dev_unlocked"
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_BANDS = "eq_bands"
    }
}
