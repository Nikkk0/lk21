package com.az.lk21.data.api

import android.util.Log
// import com.az.lk21.data.DomainConfigManager
import com.az.lk21.model.Movie
import com.az.lk21.model.MovieCategory
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

object Lk21Scraper {

    private val BASE_URL get() = ApiService.current().lk21BaseUrl
    private val FALLBACK_URL get() = ApiService.current().lk21FallbackUrl
    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun cleanTitle(raw: String): String {
        return raw
            .replace("Nonton series|Nonton movie|streaming gratis|di LK21".toRegex(), "")
            .replace("^[0-9.]+\\s+[0-9]{4}\\w*\\s*[0-9:]+\\s*".toRegex(), "")
            .replace("^[0-9.]+\\s+".toRegex(), "")
            .trim()
    }

    suspend fun getHomeCategories(): List<MovieCategory> = withContext(Dispatchers.IO) {
        getHomeCategoriesFromHtml()
    }

    private suspend fun getHomeCategoriesFromHtml(): List<MovieCategory> = withContext(Dispatchers.IO) {
        val urlsToTry = listOf(BASE_URL, FALLBACK_URL)
        Log.d("LK21_SCRAPER", "🌐 [HOME SCRAPE] Trying base URLs: $urlsToTry (Current BASE_URL: $BASE_URL)")
        val categories = mutableListOf<MovieCategory>()

        for (baseUrl in urlsToTry) {
            try {
                val request = Request.Builder()
                    .url(baseUrl)
                    .header("User-Agent", USER_AGENT)
                    .build()

                val response = client.newCall(request).execute()
                if (!response.isSuccessful) continue

                val html = response.body?.string() ?: continue
                val doc = Jsoup.parse(html)

                val widgetElements = doc.select(".widget")
                var count = 1

                for (widget in widgetElements) {
                    val headerTitle = widget.select(".header h2").text().trim()
                    if (headerTitle.isBlank()) continue

                    val articleElements = widget.select("article")
                    if (articleElements.isEmpty()) continue

                    val widgetMovies = mutableListOf<Movie>()

                    for (element in articleElements) {
                        val aTag = element.select("a[href]").first()
                        val href = aTag?.attr("href") ?: ""
                        val title = element.select("h3.poster-title, .poster-title").text().ifBlank {
                            cleanTitle(aTag?.attr("title") ?: "")
                        }

                        val yearText = element.select("span.year, [itemprop=datePublished]").text()
                        val year = yearText.toIntOrNull() ?: 2026

                        val ratingText = element.select("[itemprop=ratingValue], .rating").text().replace("[^0-9.]".toRegex(), "")
                        val rating = ratingText.toDoubleOrNull() ?: 8.0

                        val genreText = element.select("meta[itemprop=genre], .genre").text()
                        val genres = if (genreText.isNotBlank()) {
                            genreText.split(",").map { it.trim() }
                        } else {
                            listOf("Film")
                        }

                        val episodeText = element.select(".episode").text()
                        val seasonText = element.select("span.duration").text()
                        val isSeries = episodeText.isNotBlank() || seasonText.startsWith("S.", ignoreCase = true) || widget.attr("data-type").contains("series", ignoreCase = true)
                        val duration = if (!isSeries && seasonText.isNotBlank()) seasonText else "2j 00m"

                        val imgEl = element.select("img").first()
                        var posterUrl = imgEl?.attr("abs:src")?.ifBlank { null }
                            ?: imgEl?.attr("abs:data-src")
                            ?: imgEl?.attr("data-src")
                            ?: ""

                        if (posterUrl.startsWith("//")) {
                            posterUrl = "https:$posterUrl"
                        }

                        if (title.isNotBlank() && posterUrl.isNotBlank()) {
                            widgetMovies.add(
                                Movie(
                                    id = href.removePrefix("/").ifBlank { "lk21_$count" },
                                    title = title,
                                    description = "Saksikan $title di LK21 dengan kualitas HD dan subtitle Indonesia.",
                                    posterUrl = posterUrl,
                                    bannerUrl = posterUrl,
                                    videoUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                                    rating = rating,
                                    releaseYear = year,
                                    duration = duration,
                                    genres = genres,
                                    isSeries = isSeries
                                )
                            )
                            count++
                        }
                    }

                    if (widgetMovies.isNotEmpty()) {
                        val headerLink = widget.select(".header a[href]").first()?.attr("href") ?: ""
                        categories.add(MovieCategory(title = headerTitle, movies = widgetMovies, categoryUrl = headerLink))
                    }
                }

                if (categories.isNotEmpty()) break
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        categories
    }

    suspend fun scrapeCategoryPage(categoryUrl: String, page: Int = 2): List<Movie> = withContext(Dispatchers.IO) {
        if (categoryUrl.isBlank()) return@withContext emptyList()

        val cleanUrl = categoryUrl.removeSuffix("/")
        val targetUrl = if (cleanUrl.startsWith("http")) "$cleanUrl/page/$page" else "$BASE_URL/${cleanUrl.removePrefix("/")}/page/$page"
        Log.d("LK21_SCRAPER", "🔍 Fetching category page $page: $targetUrl")

        try {
            val request = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", USER_AGENT)
                .build()

            val response = client.newCall(request).execute()
            if (!response.isSuccessful) return@withContext emptyList()

            val html = response.body?.string() ?: return@withContext emptyList()
            val doc = Jsoup.parse(html)
            val elements = doc.select("article, .film-item, .grid-archive article")

            val pageMovies = mutableListOf<Movie>()
            var count = page * 100

            for (element in elements) {
                val aTag = element.select("a[href]").first()
                val href = aTag?.attr("href") ?: ""
                val title = element.select("h3.poster-title, .poster-title").text().ifBlank { cleanTitle(aTag?.attr("title") ?: "") }

                val yearText = element.select("span.year, [itemprop=datePublished]").text()
                val year = yearText.toIntOrNull() ?: 2026

                val ratingText = element.select("[itemprop=ratingValue], .rating").text().replace("[^0-9.]".toRegex(), "")
                val rating = ratingText.toDoubleOrNull() ?: 8.0

                val genreText = element.select("meta[itemprop=genre], .genre").text()
                val genres = if (genreText.isNotBlank()) genreText.split(",").map { it.trim() } else listOf("Film")

                val episodeText = element.select(".episode").text()
                val seasonText = element.select("span.duration").text()
                val isSeries = episodeText.isNotBlank() || seasonText.startsWith("S.", ignoreCase = true)
                val duration = if (!isSeries && seasonText.isNotBlank()) seasonText else "2j 00m"

                val imgEl = element.select("img").first()
                var posterUrl = imgEl?.attr("abs:src")?.ifBlank { null } ?: imgEl?.attr("abs:data-src") ?: imgEl?.attr("data-src") ?: ""
                if (posterUrl.startsWith("//")) posterUrl = "https:$posterUrl"

                if (title.isNotBlank() && posterUrl.isNotBlank()) {
                    pageMovies.add(
                        Movie(
                            id = href.removePrefix("/").ifBlank { "page_$count" },
                            title = title,
                            description = "Saksikan $title di LK21.",
                            posterUrl = posterUrl,
                            bannerUrl = posterUrl,
                            videoUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                            rating = rating,
                            releaseYear = year,
                            duration = duration,
                            genres = genres,
                            isSeries = isSeries
                        )
                    )
                    count++
                }
            }
            Log.d("LK21_SCRAPER", "✅ Scraped ${pageMovies.size} movies from $targetUrl")
            pageMovies
        } catch (e: Exception) {
            Log.e("LK21_SCRAPER", "❌ Error scraping category page: ${e.localizedMessage}")
            emptyList()
        }
    }

    suspend fun searchMovies(query: String): List<Movie> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()

        val config = ApiService.current()
        val searchApiUrl = "${config.searchApiUrl}?s=${query.replace(" ", "+")}&page=1"
        Log.d("LK21_SCRAPER", "🔍 Fetching search JSON API: $searchApiUrl")

        try {
            val request = Request.Builder()
                .url(searchApiUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", "${config.lk21BaseUrl}/")
                .build()

            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                Log.w("LK21_SCRAPER", "⚠️ Search API failed with code: ${response.code}")
                return@withContext emptyList()
            }

            val jsonString = response.body?.string() ?: return@withContext emptyList()
            val jsonObject = JsonParser.parseString(jsonString).asJsonObject
            val dataArray = jsonObject.getAsJsonArray("data") ?: return@withContext emptyList()

            val searchResults = mutableListOf<Movie>()
            val thumbnailBase = config.thumbnailBaseUrl

            dataArray.forEach { elem ->
                val obj = elem.asJsonObject
                val title = obj.get("title")?.asString ?: "Film LK21"
                val slug = obj.get("slug")?.asString ?: ""
                val posterPath = obj.get("poster")?.asString ?: ""
                val posterUrl = if (posterPath.startsWith("http")) posterPath else "$thumbnailBase$posterPath"
                val year = obj.get("year")?.asInt ?: 2026
                val rating = obj.get("rating")?.asDouble ?: 8.0
                val runtime = obj.get("runtime")?.asString ?: "2j 00m"
                val type = obj.get("type")?.asString ?: "movie"
                val isSeries = type.equals("series", ignoreCase = true)

                if (title.isNotBlank() && slug.isNotBlank()) {
                    searchResults.add(
                        Movie(
                            id = slug,
                            title = title,
                            description = "Nonton $title subtitle Indonesia kualitas HD di LK21.",
                            posterUrl = posterUrl,
                            bannerUrl = posterUrl,
                            videoUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                            rating = rating,
                            releaseYear = year,
                            duration = runtime,
                            genres = if (isSeries) listOf("Series") else listOf("Film", "Action"),
                            isSeries = isSeries
                        )
                    )
                }
            }

            Log.d("LK21_SCRAPER", "✅ Successfully parsed ${searchResults.size} movies from search JSON API")
            return@withContext searchResults

        } catch (e: Exception) {
            Log.e("LK21_SCRAPER", "❌ Exception parsing search JSON API: ${e.localizedMessage}", e)
        }

        return@withContext emptyList()
    }
}
