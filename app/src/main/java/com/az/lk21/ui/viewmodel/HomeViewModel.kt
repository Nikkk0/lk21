package com.az.lk21.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.az.lk21.data.api.ApiService
import com.az.lk21.data.api.Lk21Scraper
import com.az.lk21.data.repository.MovieRepository
import com.az.lk21.model.Movie
import com.az.lk21.model.MovieCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class HomeUiState {
    object Loading : HomeUiState()
    data class Success(
        val featuredMovie: Movie,
        val categories: List<MovieCategory>
    ) : HomeUiState()
    data class Error(val message: String) : HomeUiState()
}

class HomeViewModel(
    private val repository: MovieRepository = MovieRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var lastLoadedBaseUrl: String = ""

    init {
        viewModelScope.launch {
            ApiService.config.collect { config ->
                Log.d("LK21_HOME_VM", "🔄 [CONFIG COLLECTED] lk21BaseUrl = ${config.lk21BaseUrl} (lastLoadedBaseUrl = $lastLoadedBaseUrl)")
                if (config.lk21BaseUrl != lastLoadedBaseUrl) {
                    lastLoadedBaseUrl = config.lk21BaseUrl
                    Log.d("LK21_HOME_VM", "🚀 [RELOADING HOME] Triggering loadHomeData() with base URL: ${config.lk21BaseUrl}")
                    loadHomeData()
                }
            }
        }
    }

    private val loadingCategories = mutableSetOf<String>()

    fun loadHomeData() {
        viewModelScope.launch {
            repository.getHomeCategories().collect { categories ->
                if (categories.isNotEmpty()) {
                    val featured = categories.firstOrNull()?.movies?.firstOrNull() ?: Movie(
                        id = "default",
                        title = "LK21 Movie",
                        description = "Streaming film terbaru",
                        posterUrl = "",
                        bannerUrl = "",
                        videoUrl = "",
                        rating = 8.0,
                        releaseYear = 2024,
                        duration = "2j 00m",
                        genres = listOf("Film")
                    )
                    _uiState.value = HomeUiState.Success(
                        featuredMovie = featured,
                        categories = categories
                    )
                }
            }
        }
    }

    fun loadMoreForCategory(categoryTitle: String) {
        val currentState = _uiState.value
        if (currentState is HomeUiState.Success) {
            val targetCategory = currentState.categories.find { it.title == categoryTitle } ?: return
            if (targetCategory.categoryUrl.isBlank() || loadingCategories.contains(categoryTitle)) return

            loadingCategories.add(categoryTitle)
            val nextPage = targetCategory.currentPage + 1

            viewModelScope.launch {
                try {
                    val newMovies = Lk21Scraper.scrapeCategoryPage(targetCategory.categoryUrl, nextPage)
                    if (newMovies.isNotEmpty()) {
                        val updatedCategories = currentState.categories.map { cat ->
                            if (cat.title == categoryTitle) {
                                val combined = (cat.movies + newMovies).distinctBy { it.id }
                                cat.copy(movies = combined, currentPage = nextPage)
                            } else {
                                cat
                            }
                        }
                        _uiState.value = currentState.copy(categories = updatedCategories)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    loadingCategories.remove(categoryTitle)
                }
            }
        }
    }

    fun loadGenreCategory(genreName: String) {
        if (genreName.isBlank()) return
        val slug = genreName.lowercase().replace(" ", "-")
        val categoryUrl = "/genre/$slug"
        viewModelScope.launch {
            try {
                val movies = Lk21Scraper.scrapeCategoryPage(categoryUrl, page = 1)
                if (movies.isNotEmpty()) {
                    val currentState = _uiState.value
                    if (currentState is HomeUiState.Success) {
                        val genreCategory = MovieCategory(
                            title = "Genre: $genreName",
                            movies = movies,
                            categoryUrl = categoryUrl
                        )
                        val updated = listOf(genreCategory) + currentState.categories.filterNot { it.title.startsWith("Genre:") }
                        _uiState.value = currentState.copy(categories = updated)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
