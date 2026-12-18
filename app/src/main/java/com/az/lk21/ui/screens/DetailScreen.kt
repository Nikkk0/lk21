package com.az.lk21.ui.screens

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import com.az.lk21.ui.components.LK21LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.az.lk21.data.WatchlistManager
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.az.lk21.data.DownloadService
import com.az.lk21.data.InAppDownloader
import com.az.lk21.data.WatchedHistoryManager
import com.az.lk21.data.api.ApiService
import com.az.lk21.model.Episode
import com.az.lk21.model.Movie
import com.az.lk21.model.PlayerServer
import com.az.lk21.model.Season
import com.az.lk21.ui.components.MovieSection
import com.az.lk21.ui.components.tvFocusable
import com.az.lk21.ui.theme.CardBackground
import com.az.lk21.ui.theme.GoldRating
import com.az.lk21.ui.theme.NetflixRed
import com.az.lk21.ui.theme.PureBlack
import com.az.lk21.ui.theme.SurfaceDark
import com.az.lk21.ui.theme.TextGray
import com.az.lk21.ui.theme.TextWhite
import com.az.lk21.ui.viewmodel.DetailUiState
import com.az.lk21.ui.viewmodel.DetailViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    movieId: String,
    onBackClick: () -> Unit,
    onPlayClick: (Movie) -> Unit,
    onMovieClick: (Movie) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DetailViewModel = viewModel()
) {
    LaunchedEffect(movieId) {
        viewModel.loadMovieDetails(movieId)
    }

    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        when (val state = uiState) {
            is DetailUiState.Loading -> {
                LK21LoadingIndicator(message = "Memuat Detail Film...")
            }

            is DetailUiState.Success -> {
                val movie = state.movie
                val scrollState = rememberScrollState()
                val watchedSet by WatchedHistoryManager.watchedSet.collectAsState()

                LaunchedEffect(movie.id, movie.posterUrl) {
                    if (movie.posterUrl.isNotBlank()) {
                        WatchedHistoryManager.updateMoviePoster(movie.id, movie.posterUrl, movie.bannerUrl)
                        if (movie.title.isNotBlank()) {
                            WatchedHistoryManager.updateMoviePoster(movie.title, movie.posterUrl, movie.bannerUrl)
                        }
                    }
                }

                var selectedSeasonIndex by remember(movie.id) { mutableStateOf(viewModel.selectedSeasonIndex) }
                var selectedEpisodeNumber by remember(movie.id) { mutableStateOf(viewModel.selectedEpisodeNumber) }
                var activeEpisodeMovie by remember(movie.id) { mutableStateOf<Movie?>(null) }

                LaunchedEffect(movie.id, selectedSeasonIndex, selectedEpisodeNumber) {
                    if (movie.isSeries && movie.seasons.isNotEmpty()) {
                        val season = movie.seasons.getOrElse(selectedSeasonIndex) { movie.seasons.first() }
                        val ep = season.episodes.find { it.number == selectedEpisodeNumber } ?: season.episodes.firstOrNull()
                        if (ep != null) {
                            val cleanBaseSlug = movie.id.removePrefix("/").replace(Regex("-\\d{4}$"), "").removePrefix("https://").removePrefix("mamamas.xyz/")
                            val episodeSlug = if (ep.episodeUrl.isNotBlank()) {
                                ep.episodeUrl
                            } else {
                                "/${cleanBaseSlug}-season-${season.seasonNumber}-episode-${ep.number}-${movie.releaseYear}"
                            }
                            val prepared = viewModel.prepareEpisode(episodeSlug, movie)
                            activeEpisodeMovie = prepared.copy(
                                id = episodeSlug,
                                title = "${movie.title} ${season.seasonName} Episode ${ep.number}",
                                downloadId = prepared.downloadId.ifBlank { movie.downloadId },
                                targetSeason = season.seasonNumber,
                                targetEpisode = ep.number
                            )
                        }
                    } else {
                        activeEpisodeMovie = null
                    }
                }

                val currentTargetMovie = activeEpisodeMovie ?: movie
                
                val availableServers = remember(currentTargetMovie.id, currentTargetMovie.videoUrl, currentTargetMovie.downloadId, currentTargetMovie.playerServers) {
                    val list = currentTargetMovie.playerServers.filter { !it.url.contains("/api/videos/") && !it.url.endsWith("#") }.toMutableList()
                    if (list.isEmpty() && currentTargetMovie.videoUrl.isNotBlank() && !currentTargetMovie.videoUrl.contains("/api/videos/")) {
                        val name = when {
                            currentTargetMovie.videoUrl.contains("/p2p/", ignoreCase = true) -> "P2P"
                            currentTargetMovie.videoUrl.contains("/cast/", ignoreCase = true) -> "CAST"
                            currentTargetMovie.videoUrl.contains("/hydrax/", ignoreCase = true) -> "HYDRAX"
                            else -> "MAIN PLAYER"
                        }
                        list.add(PlayerServer(name = name, url = currentTargetMovie.videoUrl))
                    }
                    list.distinctBy { it.url }
                        .filter { !it.url.contains("/api/videos/") && !it.url.endsWith("#") }
                        .sortedByDescending { server ->
                            when {
                                server.url.contains("/p2p/", ignoreCase = true) || server.name.equals("P2P", ignoreCase = true) -> 100
                                server.url.contains("/cast/", ignoreCase = true) || server.name.equals("CAST", ignoreCase = true) -> 90
                                server.url.contains("/hydrax/", ignoreCase = true) || server.name.equals("HYDRAX", ignoreCase = true) -> 80
                                else -> 10
                            }
                        }
                }

                val castServerForCode = availableServers.find { it.url.contains("/cast/", ignoreCase = true) }?.url 
                    ?: availableServers.firstOrNull()?.url 
                    ?: currentTargetMovie.videoUrl

                val effectivePlayerCode = when {
                    castServerForCode.contains("/cast/") -> castServerForCode.substringAfter("/cast/").substringBefore("?").substringBefore("/")
                    castServerForCode.contains("/hydrax/") -> castServerForCode.substringAfter("/hydrax/").substringBefore("?").substringBefore("/")
                    castServerForCode.contains("/api/videos/") -> castServerForCode.substringAfter("/api/videos/").substringBefore("/").substringBefore("?")
                    currentTargetMovie.downloadId.isNotBlank() -> currentTargetMovie.downloadId
                    else -> "HD"
                }

                val isDownloadAvailable = effectivePlayerCode.isNotBlank() && effectivePlayerCode != "HD"
                val downloadBtnColor = if (isDownloadAvailable) Color(0xFF22C55E) else CardBackground
                val downloadText = if (movie.isSeries) {
                    "Unduh S${movie.seasons.getOrNull(selectedSeasonIndex)?.seasonNumber ?: 1} E$selectedEpisodeNumber "
                } else {
                    "Unduh Film "
                }
                var selectedServerUrl by remember(currentTargetMovie.id) { mutableStateOf("") }
                var showDownloadDialog by remember { mutableStateOf(false) }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                ) {
                    // Top Banner Container with Overlay Back Button
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                    ) {
                        AsyncImage(
                            model = movie.bannerUrl.ifBlank { movie.posterUrl },
                            contentDescription = movie.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Gradient Overlay
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.6f),
                                            Color.Transparent,
                                            PureBlack
                                        )
                                    )
                                )
                        )

                        // Top Back Button
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier
                                .padding(top = 40.dp, start = 12.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f))
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali",
                                tint = TextWhite
                            )
                        }
                    }

                    // Movie Details Info
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        // Title & Watched Badge Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = movie.title,
                                color = TextWhite,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )

                            val isWatched = WatchedHistoryManager.isWatched(movie.id)
                            if (isWatched) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF22C55E).copy(alpha = 0.2f))
                                        .border(1.dp, Color(0xFF22C55E), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "✓ Ditonton",
                                        color = Color(0xFF22C55E),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Metadata Row (Year, Age Rating, Duration, Star Rating)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Year
                            Text(
                                text = "${movie.releaseYear}",
                                color = TextGray,
                                fontSize = 13.sp
                            )

                            // Age Rating Badge
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(SurfaceDark)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = movie.ageRating,
                                    color = TextWhite,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Duration
                            Text(
                                text = movie.duration,
                                color = TextGray,
                                fontSize = 13.sp
                            )

                            // Rating Badge
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = "Rating",
                                    tint = GoldRating,
                                    modifier = Modifier
                                        .width(14.dp)
                                        .aspectRatio(1f)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "%.1f".format(movie.rating),
                                    color = TextWhite,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Server Selection Row
                        if (availableServers.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Pilih Server Pemutar:",
                                color = TextWhite,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(availableServers) { server ->
                                    val isSelected = (selectedServerUrl.isNotBlank() && selectedServerUrl == server.url) || (selectedServerUrl.isBlank() && server == availableServers.first())
                                    Box(
                                        modifier = Modifier
                                            .tvFocusable(shape = RoundedCornerShape(8.dp))
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) NetflixRed else SurfaceDark)
                                            .clickable { selectedServerUrl = server.url }
                                            .padding(horizontal = 14.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = server.name,
                                            color = TextWhite,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Play Button (Instant Play - Zero Re-fetch)
                        val activeServerName = availableServers.find { it.url == selectedServerUrl }?.name ?: availableServers.firstOrNull()?.name ?: "MAIN"
                        val targetUrl = if (selectedServerUrl.isNotBlank()) selectedServerUrl else availableServers.firstOrNull()?.url ?: currentTargetMovie.videoUrl
                        val playPlayerCode = when {
                            targetUrl.contains("/cast/") -> targetUrl.substringAfter("/cast/").substringBefore("?").substringBefore("/")
                            targetUrl.contains("/hydrax/") -> targetUrl.substringAfter("/hydrax/").substringBefore("?").substringBefore("/")
                            targetUrl.contains("/api/videos/") -> targetUrl.substringAfter("/api/videos/").substringBefore("/").substringBefore("?")
                            currentTargetMovie.downloadId.isNotBlank() -> currentTargetMovie.downloadId
                            else -> "HD"
                        }
                        val playText = if (movie.isSeries) {
                            "Putar S${movie.seasons.getOrNull(selectedSeasonIndex)?.seasonNumber ?: 1} E$selectedEpisodeNumber"
                        } else {
                            "Putar"
                        }

                        Button(
                            onClick = {
                                val targetServer = if (selectedServerUrl.isNotBlank()) selectedServerUrl else availableServers.firstOrNull()?.url ?: ""
                                val targetMovie = currentTargetMovie.copy(
                                    videoUrl = targetServer.ifBlank { currentTargetMovie.videoUrl },
                                    playerServers = availableServers.ifEmpty { currentTargetMovie.playerServers }
                                )
                                onPlayClick(targetMovie)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TextWhite,
                                contentColor = PureBlack
                            ),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .tvFocusable(shape = RoundedCornerShape(4.dp))
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Putar",
                                    tint = PureBlack,
                                    modifier = Modifier.height(28.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = playText,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PureBlack
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Download Button
                        Button(
                            onClick = {
                                if (isDownloadAvailable) {
                                    val dwnUrl = "https://${ApiService.current().downloadHost}/dwn/$effectivePlayerCode"
                                    Log.d("LK21_DOWNLOAD", "🚀 LAUNCHING INLINE DOWNLOAD DIALOG FOR: $dwnUrl")
                                    showDownloadDialog = true
                                } else {
                                    Toast.makeText(
                                        context,
                                        "Memproses link unduh untuk \"${currentTargetMovie.title}\"...",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = downloadBtnColor,
                                contentColor = TextWhite
                            ),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .tvFocusable(shape = RoundedCornerShape(4.dp))
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.FileDownload,
                                    contentDescription = "Unduh",
                                    tint = TextWhite,
                                    modifier = Modifier.height(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = downloadText,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextWhite
                                )
                            }
                        }

                        // Inline Native Dialog for Download Page inside DetailScreen
                        if (showDownloadDialog && isDownloadAvailable) {
                            val dwnUrl = "https://${ApiService.current().downloadHost}/dwn/$effectivePlayerCode"
                            Dialog(onDismissRequest = { showDownloadDialog = false }) {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = PureBlack),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(540.dp)
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        AndroidView(
                                            factory = { ctx ->
                                                WebView(ctx).apply {
                                                    layoutParams = FrameLayout.LayoutParams(
                                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                                        ViewGroup.LayoutParams.MATCH_PARENT
                                                    )
                                                    settings.apply {
                                                        javaScriptEnabled = true
                                                        domStorageEnabled = true
                                                        allowFileAccess = true
                                                        mediaPlaybackRequiresUserGesture = false
                                                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                                        userAgentString = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.6261.119 Mobile Safari/537.36"
                                                    }

                                                    setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
                                                        Log.d("LK21_DOWNLOAD", "🚀 FOREGROUND SERVICE DOWNLOAD TRIGGERED: $url")
                                                        DownloadService.start(ctx, currentTargetMovie.id, currentTargetMovie.title, url)
                                                        Toast.makeText(ctx, "Memulai pengunduhan ${currentTargetMovie.title} di latar belakang...", Toast.LENGTH_LONG).show()
                                                    }
                                                    webViewClient = object : WebViewClient() {
                                                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                                            super.onPageStarted(view, url, favicon)
                                                            Log.d("LK21_DWN_RECORDER", "🌐 [PAGE STARTED IN DIALOG] $url")
                                                        }

                                                        override fun onPageFinished(view: WebView?, url: String?) {
                                                            super.onPageFinished(view, url)
                                                            Log.d("LK21_DWN_RECORDER", "✅ [PAGE FINISHED IN DIALOG] $url")
                                                            val cleanDwnPageJs = """
                                                                (function() {
                                                                    var style = document.createElement('style');
                                                                    style.innerHTML = 'header, footer, nav, .logo, .footer, .header, .side-widget { display: none !important; } html, body { background-color: #000000 !important; margin: 0 !important; padding: 12px !important; width: 100% !important; overflow-y: auto !important; overflow-x: hidden !important; box-sizing: border-box !important; } .message-box, .download-card, .container, main, #app, #app > div { width: 100% !important; max-width: 100% !important; margin: 0 auto !important; padding: 8px !important; box-sizing: border-box !important; }';
                                                                    document.head.appendChild(style);
                                                                })();
                                                            """.trimIndent()
                                                            view?.evaluateJavascript(cleanDwnPageJs, null)
                                                        }

                                                        override fun onLoadResource(view: WebView?, url: String?) {
                                                            super.onLoadResource(view, url)
                                                            if (url != null) {
                                                                Log.d("LK21_DWN_RECORDER", "📹 [DWN RESOURCE RECORDED] $url")
                                                            }
                                                        }

                                                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                                            val destUrl = request?.url?.toString()?.lowercase() ?: ""
                                                            if (destUrl.contains("shopee") || destUrl.contains("tokopedia") || destUrl.contains("forward.php")) {
                                                                return true
                                                            }
                                                            return false
                                                        }
                                                    }
                                                    loadUrl(dwnUrl)
                                                }
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        )

                                        // Close Button X
                                        IconButton(
                                            onClick = { showDownloadDialog = false },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(8.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.7f))
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Tutup",
                                                tint = TextWhite
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Synopsis / Description
                        Text(
                            text = movie.description,
                            color = TextWhite,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Genre Chips
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            movie.genres.forEach { genre ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .border(1.dp, NetflixRed, RoundedCornerShape(16.dp))
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = genre,
                                        color = TextWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Cast
                        if (movie.cast.isNotEmpty()) {
                            Text(
                                text = "Pemeran: ${movie.cast.joinToString(", ")}",
                                color = TextGray,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }

                        // If Series, show Season Selector and Episode List
                        if (movie.isSeries && movie.seasons.isNotEmpty()) {
                            val seasons = movie.seasons
                            val currentSeason = seasons.getOrElse(selectedSeasonIndex) { seasons.first() }

                            Spacer(modifier = Modifier.height(20.dp))
                            Text(
                                text = "Pilih Episode",
                                color = TextWhite,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            // Season Tabs (Scrollable Horizontal for multiple seasons)
                            LazyRow(
                                contentPadding = PaddingValues(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                itemsIndexed(seasons) { index, season ->
                                    val isSelected = index == selectedSeasonIndex
                                    Box(
                                        modifier = Modifier
                                            .tvFocusable(shape = RoundedCornerShape(8.dp))
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) NetflixRed else SurfaceDark)
                                            .clickable {
                                                selectedSeasonIndex = index
                                                viewModel.selectedSeasonIndex = index
                                                selectedEpisodeNumber = 1
                                                viewModel.selectedEpisodeNumber = 1
                                            }
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = season.seasonName,
                                            color = TextWhite,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Episode Grid (Adaptive E1, E2, E3 buttons)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                currentSeason.episodes.forEach { episode ->
                                    val cleanBaseSlug = movie.id.removePrefix("/").replace(Regex("-\\d{4}$"), "")
                                    val episodeSlug = if (episode.episodeUrl.isNotBlank()) {
                                        episode.episodeUrl
                                    } else {
                                        "/${cleanBaseSlug}-season-${currentSeason.seasonNumber}-episode-${episode.number}-${movie.releaseYear}"
                                    }
                                    val cleanEpSlug = episodeSlug.removePrefix("/")
                                    val isEpWatched = watchedSet.contains(cleanEpSlug) ||
                                                      watchedSet.contains(episodeSlug) ||
                                                      watchedSet.any { cleanEpSlug.contains(it, ignoreCase = true) || it.contains(cleanEpSlug, ignoreCase = true) }
                                    val isEpSelected = episode.number == selectedEpisodeNumber

                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 54.dp, minHeight = 44.dp)
                                            .tvFocusable(shape = RoundedCornerShape(8.dp))
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isEpSelected) NetflixRed else SurfaceDark)
                                            .border(1.dp, if (isEpSelected) NetflixRed else if (isEpWatched) Color(0xFF22C55E) else Color.DarkGray, RoundedCornerShape(8.dp))
                                            .clickable {
                                                selectedEpisodeNumber = episode.number
                                                viewModel.selectedEpisodeNumber = episode.number

                                                val season = currentSeason
                                                val cleanBaseSlug = movie.id.removePrefix("/").replace(Regex("-\\d{4}$"), "").removePrefix("https://").removePrefix("mamamas.xyz/")
                                                val episodeSlug = if (episode.episodeUrl.isNotBlank()) {
                                                    episode.episodeUrl
                                                } else {
                                                    "/${cleanBaseSlug}-season-${season.seasonNumber}-episode-${episode.number}-${movie.releaseYear}"
                                                }

                                                scope.launch {
                                                    val targetServer = if (selectedServerUrl.isNotBlank()) selectedServerUrl else availableServers.firstOrNull()?.url ?: ""
                                                    val prepared = viewModel.prepareEpisode(episodeSlug, movie)
                                                    activeEpisodeMovie = prepared.copy(
                                                        id = episodeSlug,
                                                        title = "${movie.title} ${season.seasonName} Episode ${episode.number}",
                                                        videoUrl = targetServer.ifBlank { prepared.videoUrl },
                                                        downloadId = prepared.downloadId.ifBlank { movie.downloadId },
                                                        playerServers = prepared.playerServers.ifEmpty { movie.playerServers },
                                                        targetSeason = season.seasonNumber,
                                                        targetEpisode = episode.number
                                                    )
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (isEpWatched) "✓ E${episode.number}" else "E${episode.number}",
                                            color = if (isEpWatched && !isEpSelected) Color(0xFF22C55E) else TextWhite,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // Action Quick Links
                        val context = LocalContext.current
    val scope = rememberCoroutineScope()
                        var isSaved by remember(movie.id) { mutableStateOf(WatchlistManager.isSaved(movie.id)) }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val saved = WatchlistManager.toggleMovie(movie)
                                        isSaved = saved
                                        Toast.makeText(
                                            context,
                                            if (saved) "Ditambahkan ke Daftar Saya" else "Dihapus dari Daftar Saya",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Default.Check else Icons.Default.Add,
                                    contentDescription = "Daftar Saya",
                                    tint = TextWhite,
                                    modifier = Modifier.height(24.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isSaved) "Ditambahkan" else "Daftar Saya",
                                    color = if (isSaved) NetflixRed else TextGray,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSaved) FontWeight.Bold else FontWeight.Normal
                                )
                            }

                            Spacer(modifier = Modifier.width(24.dp))

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Bagikan",
                                    tint = TextWhite,
                                    modifier = Modifier.height(24.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Bagikan",
                                    color = TextGray,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Similar Movies Section
                    val similarMoviesList = movie.similarMovies.ifEmpty { state.similarMovies }
                    if (similarMoviesList.isNotEmpty()) {
                        MovieSection(
                            title = if (movie.isSeries) "Series Terkait" else "Film Terkait",
                            movies = similarMoviesList,
                            onMovieClick = onMovieClick
                        )
                    }

                    Spacer(modifier = Modifier.height(32.dp))
                }
            }

            is DetailUiState.Error -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = state.message,
                        color = TextWhite,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}
