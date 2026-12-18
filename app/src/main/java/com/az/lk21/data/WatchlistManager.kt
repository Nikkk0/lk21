package com.az.lk21.data

import android.content.Context
import android.content.SharedPreferences
import com.az.lk21.model.Movie
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object WatchlistManager {
    private const val PREF_NAME = "lk21_watchlist"
    private const val KEY_WATCHLIST = "watchlist_movies"
    private var prefs: SharedPreferences? = null
    private val gson = Gson()

    private val _watchlist = MutableStateFlow<List<Movie>>(emptyList())
    val watchlist: StateFlow<List<Movie>> = _watchlist.asStateFlow()

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val json = prefs?.getString(KEY_WATCHLIST, null)
            if (!json.isNullOrBlank()) {
                try {
                    val type = object : TypeToken<List<Movie>>() {}.type
                    val list: List<Movie> = gson.fromJson(json, type) ?: emptyList()
                    _watchlist.value = list
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    fun isSaved(movieId: String): Boolean {
        return _watchlist.value.any { it.id == movieId }
    }

    fun toggleMovie(movie: Movie): Boolean {
        val current = _watchlist.value.toMutableList()
        val exists = current.any { it.id == movie.id }
        if (exists) {
            current.removeAll { it.id == movie.id }
        } else {
            current.add(movie)
        }
        _watchlist.value = current
        saveToPrefs(current)
        return !exists
    }

    private fun saveToPrefs(list: List<Movie>) {
        try {
            val json = gson.toJson(list)
            prefs?.edit()?.putString(KEY_WATCHLIST, json)?.apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
