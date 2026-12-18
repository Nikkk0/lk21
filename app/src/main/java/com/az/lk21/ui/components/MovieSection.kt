package com.az.lk21.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.az.lk21.data.WatchedHistoryManager
import com.az.lk21.model.Movie
import com.az.lk21.ui.theme.TextWhite

@Composable
fun MovieSection(
    title: String,
    movies: List<Movie>,
    onMovieClick: (Movie) -> Unit,
    onLoadMore: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (movies.isEmpty()) return

    val listState = rememberLazyListState()
    val watchedSet by WatchedHistoryManager.watchedSet.collectAsState()

    LaunchedEffect(listState, movies.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { lastIndex ->
                if (lastIndex != null && lastIndex >= movies.size - 2) {
                    onLoadMore()
                }
            }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
    ) {
        Text(
            text = title,
            color = TextWhite,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(
                items = movies,
                key = { index, movie -> movie.id.ifBlank { "movie_$index" } }
            ) { _, movie ->
                val isWatched = remember(watchedSet, movie.id, movie.title) {
                    WatchedHistoryManager.isWatched(movie.id) || WatchedHistoryManager.isWatched(movie.title)
                }
                MovieCard(
                    movie = movie,
                    isWatched = isWatched,
                    onMovieClick = onMovieClick
                )
            }
        }
    }
}
