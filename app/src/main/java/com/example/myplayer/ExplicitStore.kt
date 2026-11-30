package com.example.myplayer

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Треки, которые пользователь отметил как нецензурные (метка E).
// Файлы на телефоне не меняются, метка хранится только в настройках приложения.
object ExplicitStore {

    private const val PREFS = "explicit"
    private const val KEY = "ids"

    private var prefs: SharedPreferences? = null

    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        _ids.value = p.getStringSet(KEY, emptySet())?.toSet() ?: emptySet()
    }

    fun toggle(trackId: Long) {
        val key = trackId.toString()
        val newSet = _ids.value.toMutableSet()
        val nowExplicit = if (newSet.add(key)) true else { newSet.remove(key); false }
        _ids.value = newSet
        prefs?.edit()?.putStringSet(KEY, newSet)?.apply()
        DevLog.add(if (nowExplicit) "Отмечено E: $trackId" else "Снята метка E: $trackId")
    }
}
