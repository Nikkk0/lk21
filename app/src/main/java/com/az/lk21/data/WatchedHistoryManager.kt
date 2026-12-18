package com.az.lk21.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.az.lk21.model.Movie
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object WatchedHistoryManager {

    private const val TAG = "LK21_WATCHED"
    private const val PREF_NAME = "lk21_watched_history"
    private const val KEY_WATCHED_SET = "watched_ids"
    private const val KEY_WATCHED_MOVIES = "watched_movies"
    private var prefs: SharedPreferences? = null
    private val gson = Gson()

    private val _watchedSet = MutableStateFlow<Set<String>>(emptySet())
    val watchedSet: StateFlow<Set<String>> = _watchedSet.asStateFlow()

    private val _watchedMovies = MutableStateFlow<List<Movie>>(emptyList())
    val watchedMovies: StateFlow<List<Movie>> = _watchedMovies.asStateFlow()

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val saved = prefs?.getStringSet(KEY_WATCHED_SET, emptySet()) ?: emptySet()
            _watchedSet.value = saved.toSet()

            val json = prefs?.getString(KEY_WATCHED_MOVIES, null)
            if (!json.isNullOrBlank()) {
                try {
                    val type = object : TypeToken<List<Movie>>() {}.type
                    val list: List<Movie> = gson.fromJson(json, type) ?: emptyList()
                    // Filter out generic "Streaming Player" entries
                    _watchedMovies.value = list.filter { !it.title.equals("Streaming Player", ignoreCase = true) && it.title.isNotBlank() }
                } catch (e: Exception) {
                    Log.e(TAG, "❌ Error parsing watched movies JSON from prefs", e)
                }
            }
            Log.d(TAG, "📂 [INIT] Loaded ${saved.size} watched IDs and ${_watchedMovies.value.size} watched movies from SharedPreferences")
        }
    }

    fun isWatched(movieIdOrTitle: String): Boolean {
        if (movieIdOrTitle.isBlank()) return false
        val cleanId = movieIdOrTitle.removePrefix("/").removePrefix("http://").removePrefix("https://").substringBefore("?")
        val withSlash = "/$cleanId"
        val titleSlug = cleanId.lowercase()
            .replace(":", " ")
            .replace("-", " ")
            .replace("[^a-z0-9\\s]".toRegex(), "")
            .replace("\\s+".toRegex(), "-")
            .trim('-')

        val set = _watchedSet.value

        val matched = set.contains(cleanId) || set.contains(withSlash) || set.contains(titleSlug) || set.contains("/$titleSlug") ||
                set.any { saved ->
                    saved.equals(cleanId, ignoreCase = true) ||
                            saved.equals(withSlash, ignoreCase = true) ||
                            saved.equals(titleSlug, ignoreCase = true) ||
                            saved.equals("/$titleSlug", ignoreCase = true)
                }
        Log.d(TAG, "🔍 [IS_WATCHED] query='$movieIdOrTitle' (clean='$cleanId', slug='$titleSlug') -> matched=$matched")
        return matched
    }

    fun markAsWatched(movieIdOrTitle: String) {
        if (movieIdOrTitle.isBlank()) return
        val current = _watchedSet.value.toMutableSet()
        current.add(movieIdOrTitle)

        val cleanId = movieIdOrTitle.removePrefix("/").removePrefix("http://").removePrefix("https://").substringBefore("?")
        current.add(cleanId)
        current.add("/$cleanId")

        val titleSlug = cleanId.lowercase()
            .replace(":", " ")
            .replace("-", " ")
            .replace("[^a-z0-9\\s]".toRegex(), "")
            .replace("\\s+".toRegex(), "-")
            .trim('-')
        current.add(titleSlug)
        current.add("/$titleSlug")

        _watchedSet.value = current
        prefs?.edit()?.putStringSet(KEY_WATCHED_SET, current)?.apply()
        Log.d(TAG, "➕ [MARK_WATCHED] Added '$movieIdOrTitle' (clean='$cleanId', slug='$titleSlug'). Total watched IDs: ${current.size}")
    }

    fun addWatchedMovie(movie: Movie) {
        if (movie.id.isBlank() && movie.title.isBlank()) return
        Log.d(TAG, "📥 [ADD_WATCHED_MOVIE] Request to add movie: title='${movie.title}', id='${movie.id}', poster='${movie.posterUrl}'")
        markAsWatched(movie.id)
        if (movie.title.isNotBlank()) {
            markAsWatched(movie.title)
        }

        // Do not add generic/fallback "Streaming Player" to the watched movies list
        if (movie.title.isBlank() || movie.title.equals("Streaming Player", ignoreCase = true)) {
            Log.d(TAG, "⚠️ [ADD_WATCHED_MOVIE] Skipped adding to watchedMovies because title is blank or generic 'Streaming Player'")
            return
        }

        val current = _watchedMovies.value.toMutableList()

        val newCleanId = movie.id.removePrefix("/").removePrefix("http://").removePrefix("https://").substringBefore("?")

        val existingIndex = current.indexOfFirst {
            val existingCleanId = it.id.removePrefix("/").removePrefix("http://").removePrefix("https://").substringBefore("?")
            it.id == movie.id ||
                    (newCleanId.isNotBlank() && existingCleanId.equals(newCleanId, ignoreCase = true)) ||
                    (movie.title.isNotBlank() && it.title.isNotBlank() && it.title.equals(movie.title, ignoreCase = true))
        }

        val updatedMovie = if (existingIndex != -1) {
            val existing = current[existingIndex]
            Log.d(TAG, "🔄 [ADD_WATCHED_MOVIE] Updating existing watched movie at index $existingIndex: '${existing.title}'")
            movie.copy(
                id = if (movie.id.isNotBlank() && !movie.id.startsWith("http")) movie.id else existing.id,
                title = if (movie.title.isNotBlank() && !movie.title.equals("Streaming Player", ignoreCase = true)) movie.title else existing.title,
                posterUrl = movie.posterUrl.ifBlank { existing.posterUrl },
                bannerUrl = movie.bannerUrl.ifBlank { existing.bannerUrl },
                description = movie.description.ifBlank { existing.description },
                rating = if (movie.rating > 0) movie.rating else existing.rating,
                releaseYear = if (movie.releaseYear > 0) movie.releaseYear else existing.releaseYear,
                duration = movie.duration.ifBlank { existing.duration },
                genres = if (movie.genres.isNotEmpty()) movie.genres else existing.genres
            )
        } else {
            Log.d(TAG, "✨ [ADD_WATCHED_MOVIE] Adding new watched movie: '${movie.title}'")
            movie
        }

        current.removeAll {
            val clean = it.id.removePrefix("/").removePrefix("http://").removePrefix("https://").substringBefore("?")
            it.title.equals("Streaming Player", ignoreCase = true) ||
                    it.id == updatedMovie.id ||
                    (newCleanId.isNotBlank() && clean.equals(newCleanId, ignoreCase = true)) ||
                    (updatedMovie.title.isNotBlank() && it.title.isNotBlank() && it.title.equals(updatedMovie.title, ignoreCase = true))
        }

        current.add(0, updatedMovie)
        _watchedMovies.value = current
        saveMoviesToPrefs(current)
        Log.d(TAG, "✅ [ADD_WATCHED_MOVIE] Success. Total watched movies list size: ${current.size}")
    }

    fun updateMoviePoster(movieIdOrTitle: String, posterUrl: String, bannerUrl: String = "") {
        if (movieIdOrTitle.isBlank() || posterUrl.isBlank()) return
        Log.d(TAG, "🖼️ [UPDATE_POSTER] Request for '$movieIdOrTitle' with poster='$posterUrl'")
        val current = _watchedMovies.value.toMutableList()
        val cleanTarget = movieIdOrTitle.removePrefix("/").removePrefix("http://").removePrefix("https://").substringBefore("?")

        var changed = false
        for (i in current.indices) {
            val item = current[i]
            val itemClean = item.id.removePrefix("/").removePrefix("http://").removePrefix("https://").substringBefore("?")
            val isMatch = item.id == movieIdOrTitle ||
                    (cleanTarget.isNotBlank() && itemClean.equals(cleanTarget, ignoreCase = true)) ||
                    (item.title.isNotBlank() && item.title.equals(movieIdOrTitle, ignoreCase = true))

            if (isMatch) {
                Log.d(TAG, "🖼️ [UPDATE_POSTER] Matched movie at index $i: '${item.title}' (old poster='${item.posterUrl}' -> new poster='$posterUrl')")
                current[i] = item.copy(
                    posterUrl = posterUrl.ifBlank { item.posterUrl },
                    bannerUrl = bannerUrl.ifBlank { item.bannerUrl }
                )
                changed = true
            }
        }
        if (changed) {
            _watchedMovies.value = current
            saveMoviesToPrefs(current)
            Log.d(TAG, "✅ [UPDATE_POSTER] Successfully updated poster for '$movieIdOrTitle'")
        } else {
            Log.d(TAG, "⚠️ [UPDATE_POSTER] No matching movie found in watched list for '$movieIdOrTitle'")
        }
    }

    private fun saveMoviesToPrefs(list: List<Movie>) {
        try {
            val json = gson.toJson(list)
            prefs?.edit()?.putString(KEY_WATCHED_MOVIES, json)?.apply()
            Log.d(TAG, "💾 [SAVE_PREFS] Successfully saved ${list.size} watched movies to SharedPreferences")
        } catch (e: Exception) {
            Log.e(TAG, "❌ [SAVE_PREFS] Error saving watched movies to SharedPreferences", e)
        }
    }

    fun clearHistory() {
        _watchedSet.value = emptySet()
        _watchedMovies.value = emptyList()
        prefs?.edit()?.clear()?.apply()
        Log.d(TAG, "🗑️ [CLEAR_HISTORY] Cleared all watched history and SharedPreferences")
    }

    fun toggleWatched(movieIdOrTitle: String): Boolean {
        if (movieIdOrTitle.isBlank()) return false
        val cleanId = movieIdOrTitle.removePrefix("/").removePrefix("http://").removePrefix("https://").substringBefore("?")
        val withSlash = "/$cleanId"
        val current = _watchedSet.value.toMutableSet()
        val exists = current.contains(cleanId) || current.contains(withSlash)
        if (exists) {
            current.remove(cleanId)
            current.remove(withSlash)
            Log.d(TAG, "🔓 [TOGGLE_WATCHED] Removed '$movieIdOrTitle' from watched set")
        } else {
            current.add(cleanId)
            current.add(withSlash)
            Log.d(TAG, "🔒 [TOGGLE_WATCHED] Moved/Added '$movieIdOrTitle' to watched set")
        }
        _watchedSet.value = current
        prefs?.edit()?.putStringSet(KEY_WATCHED_SET, current)?.apply()
        return !exists
    }
}
