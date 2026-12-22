package com.worldtv.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("worldtv", Context.MODE_PRIVATE)

    private val _favorites = MutableStateFlow(readList(KEY_FAVORITES))
    val favorites: StateFlow<List<String>> = _favorites

    private val _recents = MutableStateFlow(readList(KEY_RECENTS))
    val recents: StateFlow<List<String>> = _recents

    private val _hideNsfw = MutableStateFlow(sp.getBoolean(KEY_HIDE_NSFW, true))
    val hideNsfw: StateFlow<Boolean> = _hideNsfw

    fun isFavorite(id: String): Boolean = id in _favorites.value

    /** Returns the new favorite state. */
    fun toggleFavorite(id: String): Boolean {
        val current = _favorites.value
        val next = if (id in current) current - id else listOf(id) + current
        _favorites.value = next
        sp.edit().putString(KEY_FAVORITES, next.joinToString("\n")).apply()
        return id in next
    }

    fun addRecent(id: String) {
        val current = _recents.value
        val next = (listOf(id) + current.filter { it != id }).take(MAX_RECENTS)
        if (next != current) {
            _recents.value = next
            sp.edit().putString(KEY_RECENTS, next.joinToString("\n")).apply()
        }
    }

    fun clearRecents() {
        _recents.value = emptyList()
        sp.edit().remove(KEY_RECENTS).apply()
    }

    fun setHideNsfw(hide: Boolean) {
        _hideNsfw.value = hide
        sp.edit().putBoolean(KEY_HIDE_NSFW, hide).apply()
    }

    private fun readList(key: String): List<String> =
        sp.getString(key, null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()

    companion object {
        const val MAX_RECENTS = 24
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_RECENTS = "recents"
        private const val KEY_HIDE_NSFW = "hide_nsfw"
    }
}
