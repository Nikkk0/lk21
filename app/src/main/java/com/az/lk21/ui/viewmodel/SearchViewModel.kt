package com.az.lk21.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.az.lk21.data.repository.MovieRepository
import com.az.lk21.model.Movie
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SearchViewModel(
    private val repository: MovieRepository = MovieRepository()
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<Movie>>(emptyList())
    val searchResults: StateFlow<List<Movie>> = _searchResults.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private var searchJob: Job? = null

    init {
        onQueryChanged("")
    }

    fun onQueryChanged(newQuery: String) {
        _searchQuery.value = newQuery
        searchJob?.cancel()

        searchJob = viewModelScope.launch {
            _isLoading.value = true
            delay(300) // Debounce user input
            repository.searchMovies(newQuery).collect { movies ->
                _searchResults.value = movies
                _isLoading.value = false
            }
        }
    }
}
