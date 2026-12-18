package com.az.lk21.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.az.lk21.data.repository.MovieRepository
import com.az.lk21.model.Movie
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class DetailUiState {
    object Loading : DetailUiState()
    data class Success(
        val movie: Movie,
        val similarMovies: List<Movie> = emptyList()
    ) : DetailUiState()
    data class Error(val message: String) : DetailUiState()
}

class DetailViewModel(
    private val repository: MovieRepository = MovieRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    var selectedSeasonIndex: Int = 0
    var selectedEpisodeNumber: Int = 1

    fun loadMovieDetails(movieId: String) {
        val currentState = _uiState.value
        if (currentState is DetailUiState.Success && currentState.movie.id == movieId) {
            return
        }
        viewModelScope.launch {
            _uiState.value = DetailUiState.Loading
            try {
                val movie = repository.getMovieDetails(movieId)
                val similar = repository.getSimilarMovies(movieId)
                _uiState.value = DetailUiState.Success(movie, similar)
            } catch (e: Exception) {
                _uiState.value = DetailUiState.Error("Gagal memuat detail film: ${e.localizedMessage}")
            }
        }
    }

    suspend fun prepareEpisode(movieId: String, parentMovie: Movie? = null): Movie {
        return try {
            val res = repository.getMovieDetails(movieId)
            val dId = res.downloadId.ifBlank {
                val pUrl = res.videoUrl
                when {
                    pUrl.contains("/cast/") -> pUrl.substringAfter("/cast/").substringBefore("?").substringBefore("/")
                    pUrl.contains("/hydrax/") -> pUrl.substringAfter("/hydrax/").substringBefore("?").substringBefore("/")
                    else -> ""
                }
            }
            res.copy(
                posterUrl = res.posterUrl.ifBlank { parentMovie?.posterUrl ?: "" },
                bannerUrl = res.bannerUrl.ifBlank { parentMovie?.bannerUrl ?: "" },
                downloadId = dId,
                playerServers = res.playerServers.ifEmpty { parentMovie?.playerServers ?: emptyList() }
            )
        } catch (e: Exception) {
            parentMovie?.copy(
                id = movieId,
                title = parentMovie.title,
                videoUrl = "",
                downloadId = parentMovie.downloadId,
                playerServers = parentMovie.playerServers
            ) ?: Movie(
                id = movieId,
                title = "Episode LK21",
                description = "",
                posterUrl = "",
                bannerUrl = "",
                videoUrl = "",
                rating = 8.5,
                releaseYear = 2026,
                duration = "Series",
                genres = listOf("Series")
            )
        }
    }
}
