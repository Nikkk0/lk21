package com.az.lk21.data.repository

import android.util.Log
import com.az.lk21.data.api.ApiService
import com.az.lk21.data.WatchedHistoryManager
import com.az.lk21.data.api.Lk21Scraper
import com.az.lk21.model.Episode
import com.az.lk21.model.Movie
import com.az.lk21.model.MovieCategory
import com.az.lk21.model.PlayerServer
import com.az.lk21.model.Season
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.util.concurrent.ConcurrentHashMap

class MovieRepository {

    companion object {
        private val movieCache = ConcurrentHashMap<String, Movie>()
        private val urlToMovieMap = ConcurrentHashMap<String, Movie>()
    }

    fun saveMovieToCache(movie: Movie) {
        if (movie.id.isNotBlank()) {
            val cleanId = movie.id.removePrefix("/").removePrefix("http://").removePrefix("https://").substringBefore("?")
            movieCache[movie.id] = movie
            movieCache[cleanId] = movie
            movieCache["/$cleanId"] = movie
        }
        if (movie.videoUrl.isNotBlank()) {
            movieCache[movie.videoUrl] = movie
            urlToMovieMap[movie.videoUrl] = movie
        }
        if (movie.downloadId.isNotBlank()) {
            val videonodeHost = ApiService.current().videonodeHost
            val castUrl = "https://$videonodeHost/mobile/cast/${movie.downloadId}"
            val hydraxUrl = "https://$videonodeHost/mobile/hydrax/${movie.downloadId}"
            movieCache[castUrl] = movie
            movieCache[hydraxUrl] = movie
            urlToMovieMap[castUrl] = movie
            urlToMovieMap[hydraxUrl] = movie
        }
    }

    fun getHomeCategories(): Flow<List<MovieCategory>> = flow {
        try {
            Log.d("LK21_REPO", "🌐 Fetching Home categories from LK21 Scraper...")
            val scrapedCategories = try {
                Lk21Scraper.getHomeCategories()
            } catch (e: Exception) {
                emptyList()
            }

            val categories = scrapedCategories.filter { it.movies.isNotEmpty() }

            categories.forEach { cat ->
                cat.movies.forEach { m -> movieCache[m.id] = m }
            }
            emit(categories)
        } catch (e: Exception) {
            e.printStackTrace()
            emit(emptyList())
        }
    }

    fun searchMovies(query: String): Flow<List<Movie>> = flow {
        Log.d("LK21_SEARCH", "🔍 Starting LK21 search for query: '$query'")
        if (query.isBlank()) {
            emit(movieCache.values.toList().take(20))
            return@flow
        }

        try {
            val lk21Results = Lk21Scraper.searchMovies(query)
            Log.d("LK21_SEARCH", "✅ LK21 Scraper returned ${lk21Results.size} results for query: '$query'")
            lk21Results.forEach { movie -> movieCache[movie.id] = movie }
            emit(lk21Results)
        } catch (e: Exception) {
            Log.e("LK21_SEARCH", "❌ Error during search: ${e.localizedMessage}", e)
            emit(emptyList())
        }
    }

    fun getMovieById(id: String): Movie {
        val cached = movieCache[id]
        if (cached != null) return cached

        if (id.startsWith("http")) {
            val original = urlToMovieMap[id] ?: movieCache.values.firstOrNull {
                it.videoUrl.equals(id, ignoreCase = true) ||
                (it.downloadId.isNotBlank() && id.contains(it.downloadId, ignoreCase = true))
            }
            if (original != null) {
                return original
            }
        }

        val match = movieCache.values.firstOrNull {
            it.id == id ||
            it.videoUrl.equals(id, ignoreCase = true) ||
            (it.downloadId.isNotBlank() && id.contains(it.downloadId, ignoreCase = true))
        }
        if (match != null) {
            return if (id.startsWith("http")) match.copy(videoUrl = id) else match
        }

        if (id.startsWith("http")) {
            return Movie(
                id = id,
                title = "Streaming Player",
                description = "Pemutar video LK21.",
                posterUrl = "",
                bannerUrl = "",
                videoUrl = id,
                rating = 8.5,
                releaseYear = 2026,
                duration = "2j 00m",
                genres = listOf("Film")
            )
        }

        val cleanSlug = id.removePrefix("/").removePrefix("http://").removePrefix("https://").substringBefore("?")
        val formattedTitle = cleanSlug
            .replace("-", " ")
            .replace("_", " ")
            .split(" ")
            .filter { it.isNotBlank() && !it.contains("videonode", ignoreCase = true) && !it.contains("mobile", ignoreCase = true) && !it.contains("cast", ignoreCase = true) && !it.contains("hydrax", ignoreCase = true) }
            .joinToString(" ") { word -> word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() } }

        return Movie(
            id = id,
            title = formattedTitle.ifBlank { "LayarKita Movie" },
            description = "Streaming film pilihan kualitas HD.",
            posterUrl = "",
            bannerUrl = "",
            videoUrl = if (id.startsWith("http")) id else "",
            rating = 8.5,
            releaseYear = 2026,
            duration = "2j 00m",
            genres = listOf("Film")
        )
    }

    fun getSimilarMovies(currentMovieId: String): List<Movie> {
        return movieCache.values.filter { it.id != currentMovieId }.take(10)
    }

    suspend fun getMovieDetails(movieId: String): Movie = withContext(Dispatchers.IO) {
        val cleanId = movieId.removePrefix("/").removePrefix("http://").removePrefix("https://").substringBefore("?")
        val baseSlug = cleanId.replace(Regex("-season-\\d+-episode-\\d+"), "").replace(Regex("-\\d{4}$"), "")

        val cached = movieCache[movieId] ?: movieCache[cleanId] ?: movieCache.values.firstOrNull {
            it.id.removePrefix("/").substringBefore("?").equals(cleanId, ignoreCase = true) ||
            cleanId.contains(it.id.removePrefix("/").substringBefore("?"), ignoreCase = true) ||
            it.id.removePrefix("/").substringBefore("?").contains(baseSlug, ignoreCase = true)
        }

        // Scraping LK21 detail page for exact season-data JSON, player servers, and download ID
        try {
            val baseUrl = ApiService.current().lk21BaseUrl
            val detailUrl = when {
                movieId.startsWith("http") -> movieId
                else -> "$baseUrl/$cleanId"
            }
            Log.d("LK21_DETAIL_DEBUG", "🔍 [FETCH MOVIE DETAIL START] ID: $movieId | URL: $detailUrl")
            val doc = Jsoup.connect(detailUrl).userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36").get()
            val seasonScript = doc.select("script#season-data").html()

            val seasonsList = mutableListOf<Season>()
            if (seasonScript.isNotBlank()) {
                try {
                    val jsonObject = JsonParser.parseString(seasonScript).asJsonObject
                    jsonObject.entrySet().forEach { entry ->
                        val seasonNum = entry.key.toIntOrNull() ?: 1
                        if (entry.value.isJsonArray) {
                            val episodesArray = entry.value.asJsonArray
                            val episodesList = mutableListOf<Episode>()

                            episodesArray.forEach { epElem ->
                                if (epElem.isJsonObject) {
                                    val epObj = epElem.asJsonObject
                                    val epNo = epObj.get("episode_no")?.asInt ?: 1
                                    val epTitle = epObj.get("title")?.asString ?: "Episode $epNo"
                                    val epSlug = epObj.get("slug")?.asString ?: ""
                                    episodesList.add(Episode(number = epNo, title = epTitle, episodeUrl = "/$epSlug"))
                                }
                            }
                            if (episodesList.isNotEmpty()) {
                                seasonsList.add(Season(seasonNumber = seasonNum, seasonName = "Season $seasonNum", episodes = episodesList))
                            }
                        }
                    }
                } catch (ex: Exception) {
                    ex.printStackTrace()
                }
            }

            val htmlText = doc.html()
            val regexVideonodeHost = ApiService.current().videonodeHost
            val videonodeRegex = Regex("https?://[^\\s\"'<>]*${Regex.escape(regexVideonodeHost)}[^\\s\"'<>]*(?:/cast/|/hydrax/|/mobile/)[^\\s\"'<]+")
            val regexPlayerUrl = videonodeRegex.find(htmlText)?.value ?: Regex("https?://[^\\s\"'<>]*${Regex.escape(regexVideonodeHost)}[^\\s\"'<>]+").find(htmlText)?.value ?: ""

            val validIframeUrl = doc.select("iframe[src]").map { it.attr("abs:src") }.firstOrNull {
                it.isNotBlank() &&
                !it.contains("youtube", ignoreCase = true) &&
                !it.contains("youtu.be", ignoreCase = true) &&
                !it.contains("facebook", ignoreCase = true) &&
                !it.contains("ads", ignoreCase = true)
            } ?: ""

            val mainPlayerIframe = doc.select("#main-player, iframe#main-player, iframe[src*=videonode], iframe[src*=hydrax], iframe[src*=cast]").attr("abs:src").ifBlank {
                doc.select("#main-player, iframe#main-player, iframe[src*=videonode], iframe[src*=hydrax], iframe[src*=cast]").attr("src")
            }.ifBlank { null }

            val activePlayerLink = doc.select("#player-list a.active, #player-list a[data-server], #player-list a").attr("abs:href").ifBlank {
                doc.select("#player-list a.active, #player-list a[data-server], #player-list a").attr("href")
            }.ifBlank { null }

            val p2pLink = doc.select("#player-list a[data-server=p2p], #player-list a[href*=/p2p/], #player-list a:contains(P2P)").firstOrNull()?.attr("abs:href")?.ifBlank {
                doc.select("#player-list a[data-server=p2p], #player-list a[href*=/p2p/], #player-list a:contains(P2P)").firstOrNull()?.attr("href")
            }?.ifBlank { null }

            val castLink = doc.select("#player-list a[data-server=cast], #player-list a[href*=/cast/], #player-list a:contains(CAST)").firstOrNull()?.attr("abs:href")?.ifBlank {
                doc.select("#player-list a[data-server=cast], #player-list a[href*=/cast/], #player-list a:contains(CAST)").firstOrNull()?.attr("href")
            }?.ifBlank { null }

            val hydraxLink = doc.select("#player-list a[data-server=hydrax], #player-list a[href*=/hydrax/], #player-list a:contains(HYDRAX)").firstOrNull()?.attr("abs:href")?.ifBlank {
                doc.select("#player-list a[data-server=hydrax], #player-list a[href*=/hydrax/], #player-list a:contains(HYDRAX)").firstOrNull()?.attr("href")
            }?.ifBlank { null }

            val domPlayerUrl = mainPlayerIframe ?: activePlayerLink ?: p2pLink ?: castLink ?: hydraxLink ?: validIframeUrl
            val rawPlayerUrl = if (domPlayerUrl.isNotBlank()) domPlayerUrl else regexPlayerUrl

            val playerUrl = if (rawPlayerUrl.contains("youtube", ignoreCase = true) || rawPlayerUrl.contains("youtu.be", ignoreCase = true)) "" else rawPlayerUrl

            val downloadId = when {
                playerUrl.contains("/p2p/") -> playerUrl.substringAfter("/p2p/").substringBefore("?").substringBefore("/")
                playerUrl.contains("/cast/") -> playerUrl.substringAfter("/cast/").substringBefore("?").substringBefore("/")
                playerUrl.contains("/hydrax/") -> playerUrl.substringAfter("/hydrax/").substringBefore("?").substringBefore("/")
                playerUrl.contains("/api/videos/") -> playerUrl.substringAfter("/api/videos/").substringBefore("/").substringBefore("?")
                else -> {
                    val segments = playerUrl.split("/")
                    segments.lastOrNull { it.isNotBlank() && !it.contains("?") } ?: ""
                }
            }

            val currentVideonodeHost = ApiService.current().videonodeHost
            var directPlayerUrl = when {
                playerUrl.contains("youtube", ignoreCase = true) || playerUrl.contains("youtu.be", ignoreCase = true) -> ""
                playerUrl.contains("/p2p/") && downloadId.isNotBlank() -> "https://$currentVideonodeHost/mobile/p2p/$downloadId"
                playerUrl.contains("/cast/") && downloadId.isNotBlank() -> "https://$currentVideonodeHost/mobile/cast/$downloadId"
                playerUrl.contains("/hydrax/") && downloadId.isNotBlank() -> "https://$currentVideonodeHost/mobile/hydrax/$downloadId"
                downloadId.isNotBlank() -> "https://$currentVideonodeHost/mobile/hydrax/$downloadId"
                playerUrl.startsWith("http") -> playerUrl
                playerUrl.startsWith("//") -> "https:$playerUrl"
                playerUrl.isNotBlank() -> if (playerUrl.startsWith("//")) "https:$playerUrl" else if (!playerUrl.startsWith("http")) "https://$playerUrl" else playerUrl
                else -> ""
            }
            directPlayerUrl = directPlayerUrl.replace(Regex("videonode\\.de[a-zA-Z]*"), currentVideonodeHost)

            val relatedElements = doc.select(
                ".mob-related-series article, " +
                ".video-list li, " +
                ".related-video-heading + .video-list article, " +
                ".mob-related-series li.slider, " +
                ".video-list article, " +
                ".related-movies article, " +
                "#related-posts article, " +
                "#you-may-also-like article, " +
                ".widget:has(.header:contains(Terkait)) article, " +
                ".widget:has(.header:contains(Serupa)) article, " +
                ".widget:has(.header:contains(Like)) article, " +
                ".content-left .widget article"
            )
            val similarList = mutableListOf<Movie>()
            var relCount = 1

            for (element in relatedElements) {
                val aTag = element.select("a[href]").first()
                val href = aTag?.attr("href") ?: ""
                val title = element.select("h3.poster-title, .poster-title, h3").text().ifBlank { Lk21Scraper.cleanTitle(aTag?.attr("title") ?: "") }
                val yearText = element.select("span.year, [itemprop=datePublished]").text()
                val year = yearText.toIntOrNull() ?: 2026
                val ratingText = element.select("[itemprop=ratingValue], .rating").text().replace("[^0-9.]".toRegex(), "")
                val rating = ratingText.toDoubleOrNull() ?: 8.0
                val imgEl = element.select("img").first()
                var posterUrl = imgEl?.attr("abs:src")?.ifBlank { null } ?: imgEl?.attr("abs:data-src") ?: imgEl?.attr("data-src") ?: ""
                if (posterUrl.startsWith("//")) posterUrl = "https:$posterUrl"

                if (title.isNotBlank() && posterUrl.isNotBlank() && href.isNotBlank()) {
                    val relMovie = Movie(
                        id = href.removePrefix("/").ifBlank { "rel_$relCount" },
                        title = title,
                        description = "Saksikan $title di LK21.",
                        posterUrl = posterUrl,
                        bannerUrl = posterUrl,
                        videoUrl = "",
                        rating = rating,
                        releaseYear = year,
                        duration = "2j 00m",
                        genres = listOf("Terkait")
                    )
                    similarList.add(relMovie)
                    movieCache[relMovie.id] = relMovie
                    relCount++
                }
            }

            val finalSimilar = similarList
                .distinctBy { it.id }
                .filter { it.id != movieId && it.id != cleanId }
                .ifEmpty { cached?.similarMovies ?: emptyList() }
                .ifEmpty { getSimilarMovies(movieId) }
                .distinctBy { it.id }
                .filter { it.id != movieId && it.id != cleanId }

            val ogImage = doc.select("meta[property=og:image]").attr("content")
            val scrapedPoster = doc.select("img[itemprop=image], .content-left img, img.lazyload").attr("abs:src").ifBlank {
                doc.select("img[itemprop=image], .content-left img, img.lazyload").attr("data-src")
            }
            val finalPoster = ogImage.ifBlank { scrapedPoster }.ifBlank { cached?.posterUrl ?: "" }
            val finalBanner = ogImage.ifBlank { cached?.bannerUrl ?: finalPoster }

            if (finalPoster.isNotBlank()) {
                WatchedHistoryManager.updateMoviePoster(movieId, finalPoster, finalBanner)
                if (cached != null && cached.title.isNotBlank()) {
                    WatchedHistoryManager.updateMoviePoster(cached.title, finalPoster, finalBanner)
                }
            }

            val isSeriesMovie = seasonsList.isNotEmpty() || (cached?.isSeries == true)

            val extractedServers = mutableListOf<PlayerServer>()
            fun resolveServerName(url: String, defaultName: String): String {
                val cleanDefault = defaultName
                    .replace("GANTI PLAYER", "", ignoreCase = true)
                    .replace("SERVER", "", ignoreCase = true)
                    .trim()
                    .uppercase()

                return when {
                    url.contains("/p2p/", ignoreCase = true) -> "P2P"
                    url.contains("/cast/", ignoreCase = true) -> "CAST"
                    url.contains("/hydrax/", ignoreCase = true) -> "HYDRAX"
                    cleanDefault.isNotBlank() -> cleanDefault
                    else -> defaultName.uppercase().ifBlank { "SERVER" }
                }
            }

            val serverVideonodeHost = ApiService.current().videonodeHost
            val serverElements = doc.select("#player-list a, .player-options a, #player-select option, .player-servers a, .server-list a")
            for (el in serverElements) {
                var rawUrl = el.attr("data-url")
                    .ifBlank { el.attr("data-src") }
                    .ifBlank { el.attr("data-link") }
                    .ifBlank { el.attr("value") }
                    .ifBlank {
                        val href = el.attr("abs:href").ifBlank { el.attr("href") }
                        if (href.endsWith("#") || href.contains("javascript:")) "" else href
                    }

                if (rawUrl.startsWith("//")) rawUrl = "https:$rawUrl"
                if (rawUrl.isNotBlank() && !rawUrl.endsWith("#") && !rawUrl.contains("javascript:") && !rawUrl.contains("youtube", ignoreCase = true) && !rawUrl.contains("facebook", ignoreCase = true)) {
                    rawUrl = rawUrl.replace(Regex("videonode\\.de[a-zA-Z]*"), serverVideonodeHost)
                    val rawName = el.text().ifBlank { el.attr("data-server") }.ifBlank { "SERVER" }.trim()
                    val sName = resolveServerName(rawUrl, rawName)
                    Log.d("LK21_DETAIL_DEBUG", "📌 [SERVER FOUND] Name: '$sName' | RawText: '${el.text()}' | DataServer: '${el.attr("data-server")}' | URL: '$rawUrl'")
                    extractedServers.add(PlayerServer(name = sName, url = rawUrl))
                }
            }
            if (directPlayerUrl.isNotBlank() && extractedServers.none { it.url == directPlayerUrl }) {
                val sName = resolveServerName(directPlayerUrl, "MAIN PLAYER")
                extractedServers.add(0, PlayerServer(name = sName, url = directPlayerUrl))
            }
            val finalPlayerServers = extractedServers
                .filter { !it.url.contains("/api/videos/") && !it.url.endsWith("#") && !it.url.contains("javascript:") }
                .distinctBy { it.url }
                .filter { it.url.isNotBlank() }
                .sortedByDescending { server ->
                    when {
                        server.url.contains("/p2p/", ignoreCase = true) || server.name.equals("P2P", ignoreCase = true) -> 100
                        server.url.contains("/cast/", ignoreCase = true) || server.name.equals("CAST", ignoreCase = true) -> 90
                        server.url.contains("/hydrax/", ignoreCase = true) || server.name.equals("HYDRAX", ignoreCase = true) -> 80
                        else -> 10
                    }
                }

            Log.d("LK21_DETAIL_DEBUG", "🎬 [FINAL PLAYER SERVERS COUNT]: ${finalPlayerServers.size}")
            finalPlayerServers.forEachIndexed { idx, s ->
                Log.d("LK21_DETAIL_DEBUG", "   ├─ [$idx] Name: '${s.name}' | URL: '${s.url}'")
            }

            if (cached != null) {
                val scrapedTitle = doc.select("h1, .movie-info h1").text().ifBlank { cached.title }
                val realDesc = doc.select(".synopsis").text().ifBlank { cached.description }
                val updated = cached.copy(
                    title = scrapedTitle,
                    description = realDesc,
                    posterUrl = finalPoster.ifBlank { cached.posterUrl },
                    bannerUrl = finalBanner.ifBlank { cached.bannerUrl },
                    videoUrl = directPlayerUrl.ifBlank { cached.videoUrl },
                    isSeries = isSeriesMovie,
                    seasons = seasonsList.ifEmpty { cached.seasons },
                    downloadId = downloadId.ifBlank { cached.downloadId },
                    similarMovies = finalSimilar,
                    playerServers = finalPlayerServers.ifEmpty { cached.playerServers }
                )
                movieCache[movieId] = updated
                return@withContext updated
            } else {
                val title = doc.select("h1, .movie-info h1").text().ifBlank { "Film LK21" }
                val desc = doc.select(".synopsis").text().ifBlank { "Sinopsis film LK21." }
                val movie = Movie(
                    id = movieId,
                    title = title,
                    description = desc,
                    posterUrl = finalPoster,
                    bannerUrl = finalBanner,
                    videoUrl = directPlayerUrl,
                    rating = 8.5,
                    releaseYear = 2026,
                    duration = "1j 50m",
                    genres = if (isSeriesMovie) listOf("Series") else listOf("Film"),
                    isSeries = isSeriesMovie,
                    seasons = seasonsList,
                    downloadId = downloadId,
                    similarMovies = finalSimilar,
                    playerServers = finalPlayerServers
                )
                movieCache[movieId] = movie
                return@withContext movie
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return@withContext cached ?: Movie(
            id = movieId,
            title = "Film LK21",
            description = "Streaming film pilihan kualitas HD.",
            posterUrl = "",
            bannerUrl = "",
            videoUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            rating = 8.0,
            releaseYear = 2024,
            duration = "1j 50m",
            genres = listOf("Film")
        )
    }
}
