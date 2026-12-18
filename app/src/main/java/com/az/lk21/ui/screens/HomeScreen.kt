package com.az.lk21.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.az.lk21.data.WatchedHistoryManager
import com.az.lk21.model.Movie
import com.az.lk21.ui.components.AVAILABLE_GENRES
import com.az.lk21.ui.components.HeroBanner
import com.az.lk21.ui.components.LK21LoadingIndicator
import com.az.lk21.ui.components.LK21TopBar
import com.az.lk21.ui.components.MovieSection
import com.az.lk21.ui.components.tvFocusable
import com.az.lk21.ui.theme.NetflixRed
import com.az.lk21.ui.theme.PureBlack
import com.az.lk21.ui.theme.TextWhite
import com.az.lk21.ui.viewmodel.HomeUiState
import com.az.lk21.ui.viewmodel.HomeViewModel

@Composable
fun HomeScreen(
    onMovieClick: (Movie) -> Unit,
    onPlayClick: (Movie) -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val watchedMovies by WatchedHistoryManager.watchedMovies.collectAsState()

    var selectedFilter by remember { mutableStateOf("Semua") }
    val filterOptions = remember { listOf("Semua", "Film", "Series", "Terpopuler", "Terbaru") }

    val bgBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF382318), // Warm Netflix ambient glow at top
                Color(0xFF1F120A),
                PureBlack,
                PureBlack
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush)
    ) {
        when (val state = uiState) {
            is HomeUiState.Loading -> {
                LK21LoadingIndicator(message = "Memuat Beranda...")
            }

            is HomeUiState.Success -> {
                val filteredCategories = remember(state.categories, selectedFilter) {
                    when (selectedFilter) {
                        "Film" -> state.categories.map { cat ->
                            cat.copy(movies = cat.movies.filter { !it.isSeries })
                        }.filter { it.movies.isNotEmpty() }

                        "Series" -> state.categories.map { cat ->
                            cat.copy(movies = cat.movies.filter { it.isSeries })
                        }.filter { it.movies.isNotEmpty() }

                        "Terpopuler" -> state.categories.filter { cat ->
                            cat.title.contains("Populer", ignoreCase = true) ||
                            cat.title.contains("Top", ignoreCase = true) ||
                            cat.title.contains("Unggulan", ignoreCase = true)
                        }.ifEmpty { state.categories }

                        "Terbaru" -> state.categories.filter { cat ->
                            cat.title.contains("Terbaru", ignoreCase = true) ||
                            cat.title.contains("Update", ignoreCase = true) ||
                            cat.title.contains("Latest", ignoreCase = true)
                        }.ifEmpty { state.categories }

                        else -> {
                            if (selectedFilter in AVAILABLE_GENRES) {
                                state.categories.map { cat ->
                                    cat.copy(movies = cat.movies.filter { m ->
                                        m.genres.any { g -> g.contains(selectedFilter, ignoreCase = true) } ||
                                        cat.title.contains(selectedFilter, ignoreCase = true)
                                    })
                                }.filter { it.movies.isNotEmpty() }
                            } else {
                                state.categories
                            }
                        }
                    }
                }

                val currentFeaturedMovie = remember(state.featuredMovie, filteredCategories, selectedFilter) {
                    if (selectedFilter in AVAILABLE_GENRES) {
                        filteredCategories.firstOrNull()?.movies?.firstOrNull() ?: state.featuredMovie
                    } else {
                        state.featuredMovie
                    }
                }

                val continueWatchingMovies = remember(watchedMovies) { watchedMovies.take(10) }

                // 1. Scrollable Content Layer (Performance Optimized)
                LazyColumn(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Spacer for Sticky Top Bar Header
                    item(key = "top_spacer") {
                        Spacer(modifier = Modifier.statusBarsPadding().height(48.dp))
                    }

                    // Quick Filter Chips (Pill Buttons: Shows, Movies, Games, etc.)
                    item(key = "filter_chips") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filterOptions, key = { it }) { filter ->
                                val isSelected = selectedFilter == filter
                                Box(
                                    modifier = Modifier
                                        .tvFocusable(shape = RoundedCornerShape(20.dp), focusedBackgroundColor = NetflixRed)
                                        .clip(RoundedCornerShape(20.dp))
                                        .border(1.dp, if (isSelected) NetflixRed else Color(0xFF424242), RoundedCornerShape(20.dp))
                                        .background(if (isSelected) NetflixRed else Color(0xFF262626))
                                        .clickable { selectedFilter = filter }
                                        .padding(horizontal = 16.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = filter,
                                        color = TextWhite,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    // Main Hero Banner Card
                    item(key = "hero_banner") {
                        HeroBanner(
                            movie = currentFeaturedMovie,
                            onPlayClick = onPlayClick,
                            onInfoClick = onMovieClick
                        )
                    }

                    // Continue Watching Section (Seksi Lanjutkan Menonton)
                    if (continueWatchingMovies.isNotEmpty() && (selectedFilter == "Semua" || selectedFilter == "Terbaru")) {
                        item(key = "continue_watching") {
                            MovieSection(
                                title = "Lanjutkan Menonton",
                                movies = continueWatchingMovies,
                                onMovieClick = onMovieClick
                            )
                        }
                    }

                    // Movie Categories Sections
                    itemsIndexed(
                        items = filteredCategories,
                        key = { index, category -> "${category.title}_$index" }
                    ) { _, category ->
                        MovieSection(
                            title = category.title,
                            movies = category.movies,
                            onMovieClick = onMovieClick,
                            onLoadMore = { viewModel.loadMoreForCategory(category.title) }
                        )
                    }
                }

                // 2. Sticky Top Bar Header Layer (Fixed & Anchored at TopCenter)
                LK21TopBar(
                    onSearchClick = onSearchClick,
                    onCategoryClick = { genre -> selectedFilter = genre },
                    selectedGenre = if (selectedFilter in AVAILABLE_GENRES) selectedFilter else "",
                    onClearGenre = { selectedFilter = "Semua" },
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }

            is HomeUiState.Error -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = state.message, color = TextWhite)
                }
            }
        }
    }
}
