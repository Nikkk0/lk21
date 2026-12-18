package com.az.lk21.data.api.netflix

import android.util.Log
import com.az.lk21.model.Episode
import com.az.lk21.model.Movie
import com.az.lk21.model.Season
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object NetflixDetailService {

    private const val TAG = "LK21_NETFLIX_DETAIL"

    suspend fun fetchMovieDetails(videoId: String): Movie? = withContext(Dispatchers.IO) {
        val cleanVideoId = videoId.filter { it.isDigit() }.ifBlank { videoId }

        try {
            val requestBodyJson = buildFullDpVideoDetailsRequestBody(cleanVideoId)
            val request = NetflixClient.buildRequest(
                operationName = "FullDpVideoDetails",
                appView = "movieDetails",
                requestBodyJson = requestBodyJson
            )

            Log.d(TAG, "🚀 Executing FullDpVideoDetails GraphQL Request for Video ID: $cleanVideoId")
            val response = NetflixClient.client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            Log.d(TAG, "📡 FullDpVideoDetails Response Code: ${response.code} (Length: ${responseBody.length})")

            if (response.isSuccessful && responseBody.isNotBlank()) {
                val movieDetails = parseFullDpVideoDetailsResponse(responseBody, cleanVideoId)
                if (movieDetails != null) {
                    Log.d(TAG, "✅ Parsed FullDpVideoDetails for '${movieDetails.title}'!")
                    return@withContext movieDetails
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Exception during FullDpVideoDetails request: ${e.localizedMessage}", e)
        }

        return@withContext null
    }

    private fun parseFullDpVideoDetailsResponse(jsonStr: String, videoId: String): Movie? {
        try {
            val rootObj = JsonParser.parseString(jsonStr).asJsonObject
            if (!rootObj.has("data") || rootObj.get("data").isJsonNull) return null
            val dataObj = rootObj.getAsJsonObject("data")
            if (!dataObj.has("videos") || dataObj.get("videos").isJsonNull) return null
            val videosArr = dataObj.getAsJsonArray("videos")
            if (videosArr.size() == 0) return null

            val videoObj = videosArr.get(0).asJsonObject

            val typeName = if (videoObj.has("__typename") && !videoObj.get("__typename").isJsonNull) videoObj.get("__typename").asString else ""
            val isSeries = typeName.equals("Show", ignoreCase = true) || typeName.equals("Series", ignoreCase = true)

            val title = if (videoObj.has("title") && !videoObj.get("title").isJsonNull) videoObj.get("title").asString else "Netflix Video"
            val releaseYear = if (videoObj.has("latestYear") && !videoObj.get("latestYear").isJsonNull) videoObj.get("latestYear").asInt else 2026

            var synopsis = ""
            if (videoObj.has("contextualSynopsis") && !videoObj.get("contextualSynopsis").isJsonNull) {
                val ctxSyn = videoObj.getAsJsonObject("contextualSynopsis")
                if (ctxSyn.has("text") && !ctxSyn.get("text").isJsonNull) {
                    synopsis = ctxSyn.get("text").asString
                }
            }

            var posterUrl = ""
            if (videoObj.has("boxshot") && !videoObj.get("boxshot").isJsonNull) {
                val box = videoObj.getAsJsonObject("boxshot")
                if (box.has("url") && !box.get("url").isJsonNull) {
                    posterUrl = box.get("url").asString
                }
            }

            var bannerUrl = ""
            if (videoObj.has("storyArt") && !videoObj.get("storyArt").isJsonNull) {
                val story = videoObj.getAsJsonObject("storyArt")
                if (story.has("url") && !story.get("url").isJsonNull) {
                    bannerUrl = story.get("url").asString
                }
            }

            var ageRating = "18+"
            if (videoObj.has("contentAdvisory") && !videoObj.get("contentAdvisory").isJsonNull) {
                val advisory = videoObj.getAsJsonObject("contentAdvisory")
                if (advisory.has("certificationValue") && !advisory.get("certificationValue").isJsonNull) {
                    ageRating = advisory.get("certificationValue").asString
                }
            }

            // Parse Cast List
            val castList = mutableListOf<String>()
            if (videoObj.has("actors") && !videoObj.get("actors").isJsonNull) {
                val actorsObj = videoObj.getAsJsonObject("actors")
                if (actorsObj.has("edges") && !actorsObj.get("edges").isJsonNull) {
                    val edges = actorsObj.getAsJsonArray("edges")
                    for (edgeElem in edges) {
                        val edgeObj = edgeElem.asJsonObject
                        if (edgeObj.has("node") && !edgeObj.get("node").isJsonNull) {
                            val node = edgeObj.getAsJsonObject("node")
                            if (node.has("name") && !node.get("name").isJsonNull) {
                                castList.add(node.get("name").asString)
                            }
                        }
                    }
                }
            }

            // Parse Similar Movies
            val similarMoviesList = mutableListOf<Movie>()
            if (videoObj.has("similarVideos") && !videoObj.get("similarVideos").isJsonNull) {
                val simArr = videoObj.getAsJsonArray("similarVideos")
                for (simElem in simArr) {
                    val simObj = simElem.asJsonObject
                    val simTitle = if (simObj.has("title") && !simObj.get("title").isJsonNull) simObj.get("title").asString else ""
                    val simVideoId = if (simObj.has("videoId") && !simObj.get("videoId").isJsonNull) simObj.get("videoId").asString else ""
                    var simPoster = ""
                    if (simObj.has("boxshot") && !simObj.get("boxshot").isJsonNull) {
                        val box = simObj.getAsJsonObject("boxshot")
                        if (box.has("url") && !box.get("url").isJsonNull) simPoster = box.get("url").asString
                    }
                    if (simTitle.isNotBlank()) {
                        val simId = if (simVideoId.isNotBlank()) simVideoId else simTitle.lowercase().replace("\\s+".toRegex(), "-")
                        similarMoviesList.add(
                            Movie(
                                id = simId,
                                title = simTitle,
                                description = "Rekomendasi serupa dari Netflix.",
                                posterUrl = simPoster,
                                bannerUrl = simPoster,
                                videoUrl = "",
                                rating = 8.5,
                                releaseYear = 2026,
                                duration = "Netflix",
                                genres = listOf("Netflix", "Similar")
                            )
                        )
                    }
                }
            }

            // Parse Seasons & Episodes
            val seasonsList = mutableListOf<Season>()
            if (videoObj.has("seasons") && !videoObj.get("seasons").isJsonNull) {
                val seasonsObj = videoObj.getAsJsonObject("seasons")
                if (seasonsObj.has("edges") && !seasonsObj.get("edges").isJsonNull) {
                    val seasonEdges = seasonsObj.getAsJsonArray("edges")
                    for (sEdge in seasonEdges) {
                        val sEdgeObj = sEdge.asJsonObject
                        if (sEdgeObj.has("node") && !sEdgeObj.get("node").isJsonNull) {
                            val sNode = sEdgeObj.getAsJsonObject("node")
                            val sNumber = if (sNode.has("number") && !sNode.get("number").isJsonNull) sNode.get("number").asInt else 1
                            val sTitle = if (sNode.has("title") && !sNode.get("title").isJsonNull) sNode.get("title").asString else "Season $sNumber"

                            val episodeList = mutableListOf<Episode>()
                            if (sNode.has("episodes") && !sNode.get("episodes").isJsonNull) {
                                val epObj = sNode.getAsJsonObject("episodes")
                                if (epObj.has("edges") && !epObj.get("edges").isJsonNull) {
                                    val epEdges = epObj.getAsJsonArray("edges")
                                    for (eEdge in epEdges) {
                                        val eEdgeObj = eEdge.asJsonObject
                                        if (eEdgeObj.has("node") && !eEdgeObj.get("node").isJsonNull) {
                                            val eNode = eEdgeObj.getAsJsonObject("node")
                                            val eNo = if (eNode.has("number") && !eNode.get("number").isJsonNull) eNode.get("number").asInt else 1
                                            val eTitle = if (eNode.has("title") && !eNode.get("title").isJsonNull) eNode.get("title").asString else "Episode $eNo"
                                            val eVideoId = if (eNode.has("videoId") && !eNode.get("videoId").isJsonNull) eNode.get("videoId").asString else ""

                                            episodeList.add(
                                                Episode(
                                                    number = eNo,
                                                    title = eTitle,
                                                    episodeUrl = eVideoId
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            seasonsList.add(
                                Season(
                                    seasonNumber = sNumber,
                                    seasonName = sTitle,
                                    episodes = episodeList
                                )
                            )
                        }
                    }
                }
            }

            return Movie(
                id = videoId,
                title = title,
                description = synopsis.ifBlank { "Detail film pilihan dari Netflix." },
                posterUrl = posterUrl,
                bannerUrl = bannerUrl.ifBlank { posterUrl },
                videoUrl = "",
                rating = 8.8,
                releaseYear = releaseYear,
                duration = if (isSeries) "${seasonsList.size} Season" else "120 min",
                ageRating = ageRating,
                isSeries = isSeries,
                cast = castList,
                seasons = seasonsList,
                similarMovies = similarMoviesList,
                genres = listOf("Netflix", if (isSeries) "Series" else "Movie")
            )

        } catch (e: Exception) {
            Log.e(TAG, "❌ Error parsing FullDpVideoDetails: ${e.localizedMessage}", e)
        }
        return null
    }

    private fun buildFullDpVideoDetailsRequestBody(videoId: String): String {
        val numericId = videoId.toLongOrNull() ?: 80223989L
        return """
        {
          "operationName": "FullDpVideoDetails",
          "variables": {
            "videoIds": [$numericId],
            "videoId": "$numericId",
            "widthForStoryArt": 600,
            "widthForEpisode": 342,
            "widthForBoxshot": 200,
            "widthForTrailer": 912,
            "heightForBrandAndGenreBadge": 50,
            "numberOfEpisodesToFetch": 20,
            "episodeDeeplinkVideoId": 0,
            "isEpisodeDeeplink": false,
            "legacyEventDrivenDiscoveryCapabilities": {
              "canHandleLiveEventState": true,
              "canHandleLiveOnChannelEventState": true
            },
            "legacyEventDrivenDiscoveryEnabled": true,
            "querySimilarVideosAloneEnabled": false,
            "querySpecialShareAssetsEnabled": false,
            "brandArtworkType": "BRAND_LOGO_CROPPED",
            "recordButtonEnabled": false,
            "piscesDuplicateTitlesEnabled": false,
            "piscesUnlockButtonEnabled": false
          },
          "extensions": {
            "persistedQuery": {
              "version": 102,
              "id": "28a9f3a1-cedc-4dac-92b1-34b4f5bac7b0"
            }
          }
        }
        """.trimIndent()
    }
}
