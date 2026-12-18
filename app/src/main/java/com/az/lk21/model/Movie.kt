package com.az.lk21.model

data class Episode(
    val number: Int,
    val title: String,
    val episodeUrl: String = ""
)

data class Season(
    val seasonNumber: Int,
    val seasonName: String,
    val episodes: List<Episode>
)

data class PlayerServer(
    val name: String,
    val url: String
)

data class Movie(
    val id: String,
    val title: String,
    val description: String,
    val posterUrl: String,
    val bannerUrl: String,
    val videoUrl: String,
    val rating: Double,
    val releaseYear: Int,
    val duration: String,
    val ageRating: String = "13+",
    val genres: List<String>,
    val cast: List<String> = emptyList(),
    val isFeatured: Boolean = false,
    val isTrending: Boolean = false,
    val isSeries: Boolean = false,
    val seasons: List<Season> = emptyList(),
    val downloadId: String = "",
    val similarMovies: List<Movie> = emptyList(),
    val playerServers: List<PlayerServer> = emptyList(),
    val targetSeason: Int = 1,
    val targetEpisode: Int = 1
)

data class MovieCategory(
    val title: String,
    val movies: List<Movie>,
    val categoryUrl: String = "",
    val currentPage: Int = 1
)
