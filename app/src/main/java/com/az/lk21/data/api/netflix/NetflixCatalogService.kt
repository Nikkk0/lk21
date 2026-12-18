package com.az.lk21.data.api.netflix

import android.util.Base64
import android.util.Log
import com.az.lk21.model.Movie
import com.az.lk21.model.MovieCategory
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

object NetflixCatalogService {

    private const val TAG = "LK21_NETFLIX_CATALOG"

    suspend fun fetchHomeCategories(): List<MovieCategory> = withContext(Dispatchers.IO) {
        try {
            val initialBodyJson = buildGraphQLRequestBody(useDynamicActionId = false)
            val request = NetflixClient.buildRequest(
                operationName = "PinotUpdatePage",
                appView = "clcsInitialInterstitialView",
                requestBodyJson = initialBodyJson
            )

            Log.d(TAG, "🚀 Executing Netflix Catalog GraphQL Request (PinotUpdatePage)...")
            val response = NetflixClient.client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            Log.d(TAG, "📡 PinotUpdatePage Response Code: ${response.code} (Length: ${responseBody.length})")

            val activePageId = extractFreshPageId(responseBody) ?: "PS_2f85db1d-9aec-4fe5-944f-0bf3c1f8bd6c_L2_N3"
            Log.d(TAG, "🔑 [ACTIVE PAGE ID EXTRACTED FROM PINOT]: $activePageId")

            var categories = parseNetflixGraphQLResponse(responseBody)

            if (categories.isEmpty() || responseBody.contains("PinotPageNotModifiedResponse")) {
                Log.w(TAG, "⚠️ Received PinotPageNotModifiedResponse or empty result. Retrying with dynamic fresh actionId...")
                val retryBodyJson = buildGraphQLRequestBody(useDynamicActionId = true)
                val retryRequest = NetflixClient.buildRequest(
                    operationName = "PinotUpdatePage",
                    appView = "clcsInitialInterstitialView",
                    requestBodyJson = retryBodyJson
                )

                val retryResponse = NetflixClient.client.newCall(retryRequest).execute()
                val retryResponseBody = retryResponse.body?.string() ?: ""
                Log.d(TAG, "📡 Retry Response Code: ${retryResponse.code} (Length: ${retryResponseBody.length})")

                if (retryResponse.isSuccessful && retryResponseBody.isNotBlank()) {
                    val freshFromRetry = extractFreshPageId(retryResponseBody)
                    val effectivePageId = freshFromRetry ?: activePageId
                    categories = parseNetflixGraphQLResponse(retryResponseBody)

                    // Execute pinotPageById requests with active dynamic pageId and rowCursors (idx: 0, 10, 25)
                    val cursorIndices = listOf(0, 10, 25)
                    for (idx in cursorIndices) {
                        try {
                            Log.d(TAG, "📜 Executing pinotPageById (pageId: $effectivePageId, rowCursor idx $idx, rows 30, cols 20)...")
                            val pageByIdReqJson = buildPinotPageByIdRequestBody(pageId = effectivePageId, cursorIdx = idx)
                            val pageByIdRequest = NetflixClient.buildRequest(
                                operationName = "pinotPageById",
                                appView = "browseTitles",
                                requestBodyJson = pageByIdReqJson
                            )

                            val pageByIdResp = NetflixClient.client.newCall(pageByIdRequest).execute()
                            val pageByIdBody = pageByIdResp.body?.string() ?: ""
                            Log.d(TAG, "📡 PinotPageById (idx $idx) Response Code: ${pageByIdResp.code} (Length: ${pageByIdBody.length})")

                            if (pageByIdResp.isSuccessful && pageByIdBody.isNotBlank()) {
                                val extraCategories = parseNetflixGraphQLResponse(pageByIdBody)
                                if (extraCategories.isNotEmpty()) {
                                    Log.d(TAG, "✅ Parsed ${extraCategories.size} categories from pinotPageById idx $idx!")
                                    categories = (categories + extraCategories).distinctBy { it.title }
                                }
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "⚠️ Exception during pinotPageById idx $idx request: ${e.localizedMessage}")
                        }
                    }
                }
            } else {
                // Execute pinotPageById requests with active dynamic pageId and rowCursors (idx: 0, 10, 25)
                val cursorIndices = listOf(0, 10, 25)
                for (idx in cursorIndices) {
                    try {
                        Log.d(TAG, "📜 Executing pinotPageById (pageId: $activePageId, rowCursor idx $idx, rows 30, cols 20)...")
                        val pageByIdReqJson = buildPinotPageByIdRequestBody(pageId = activePageId, cursorIdx = idx)
                        val pageByIdRequest = NetflixClient.buildRequest(
                            operationName = "pinotPageById",
                            appView = "browseTitles",
                            requestBodyJson = pageByIdReqJson
                        )

                        val pageByIdResp = NetflixClient.client.newCall(pageByIdRequest).execute()
                        val pageByIdBody = pageByIdResp.body?.string() ?: ""
                        Log.d(TAG, "📡 PinotPageById (idx $idx) Response Code: ${pageByIdResp.code} (Length: ${pageByIdBody.length})")

                        if (pageByIdResp.isSuccessful && pageByIdBody.isNotBlank()) {
                            val extraCategories = parseNetflixGraphQLResponse(pageByIdBody)
                            if (extraCategories.isNotEmpty()) {
                                Log.d(TAG, "✅ Parsed ${extraCategories.size} categories from pinotPageById idx $idx!")
                                categories = (categories + extraCategories).distinctBy { it.title }
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "⚠️ Exception during pinotPageById idx $idx request: ${e.localizedMessage}")
                    }
                }
            }

            Log.d(TAG, "✅ Total Parsed Categories from Netflix Catalog: ${categories.size}")
            return@withContext categories
        } catch (e: Exception) {
            Log.e(TAG, "❌ Exception during Netflix Catalog fetch: ${e.localizedMessage}", e)
        }

        return@withContext emptyList()
    }

    private fun parseNetflixGraphQLResponse(jsonStr: String): List<MovieCategory> {
        val categories = mutableListOf<MovieCategory>()
        try {
            val rootObj = JsonParser.parseString(jsonStr).asJsonObject

            // 1. Traverse pageModifications -> refreshedSectionEdge -> node (PinotCarouselSection)
            if (rootObj.has("data") && !rootObj.get("data").isJsonNull && rootObj.getAsJsonObject("data").has("updatePinotPage")) {
                val updatePinotPage = rootObj.getAsJsonObject("data").getAsJsonObject("updatePinotPage")
                if (updatePinotPage.has("pageModifications") && !updatePinotPage.get("pageModifications").isJsonNull) {
                    val pageMods = updatePinotPage.getAsJsonArray("pageModifications")
                    for (modElement in pageMods) {
                        val modObj = modElement.asJsonObject
                        if (modObj.has("refreshedSectionEdge") && !modObj.get("refreshedSectionEdge").isJsonNull) {
                            val refEdge = modObj.getAsJsonObject("refreshedSectionEdge")
                            if (refEdge.has("node") && !refEdge.get("node").isJsonNull) {
                                val sectionNode = refEdge.getAsJsonObject("node")
                                val category = parseSectionNode(sectionNode)
                                if (category != null && category.movies.isNotEmpty()) {
                                    categories.add(category)
                                }
                            }
                        }
                    }
                }

                // 2. Check modifiedPage -> sections -> edges -> node
                if (updatePinotPage.has("modifiedPage") && !updatePinotPage.get("modifiedPage").isJsonNull) {
                    val modifiedPage = updatePinotPage.getAsJsonObject("modifiedPage")
                    if (modifiedPage.has("sections") && !modifiedPage.get("sections").isJsonNull && modifiedPage.getAsJsonObject("sections").has("edges")) {
                        val edges = modifiedPage.getAsJsonObject("sections").getAsJsonArray("edges")
                        for (edgeElem in edges) {
                            val edgeObj = edgeElem.asJsonObject
                            if (edgeObj.has("node") && !edgeObj.get("node").isJsonNull) {
                                val sectionNode = edgeObj.getAsJsonObject("node")
                                val category = parseSectionNode(sectionNode)
                                if (category != null && category.movies.isNotEmpty()) {
                                    categories.add(category)
                                }
                            }
                        }
                    }
                }
            }

            // 2b. Check pinotPageById / pinotPage -> sections -> edges -> node
            if (rootObj.has("data") && !rootObj.get("data").isJsonNull) {
                val dataObj = rootObj.getAsJsonObject("data")
                val pageObj = when {
                    dataObj.has("pinotPageById") && !dataObj.get("pinotPageById").isJsonNull -> dataObj.getAsJsonObject("pinotPageById")
                    dataObj.has("pinotPage") && !dataObj.get("pinotPage").isJsonNull -> dataObj.getAsJsonObject("pinotPage")
                    else -> null
                }
                if (pageObj != null && pageObj.has("sections") && !pageObj.get("sections").isJsonNull && pageObj.getAsJsonObject("sections").has("edges")) {
                    val edges = pageObj.getAsJsonObject("sections").getAsJsonArray("edges")
                    for (edgeElem in edges) {
                        val edgeObj = edgeElem.asJsonObject
                        if (edgeObj.has("node") && !edgeObj.get("node").isJsonNull) {
                            val sectionNode = edgeObj.getAsJsonObject("node")
                            val category = parseSectionNode(sectionNode)
                            if (category != null && category.movies.isNotEmpty()) {
                                categories.add(category)
                            }
                        }
                    }
                }
            }

            // 3. Perform comprehensive recursive search
            val allDiscoveredMovies = mutableListOf<Movie>()
            recursiveSearchEntities(rootObj, allDiscoveredMovies)

            val existingMovieIds = categories.flatMap { it.movies }.map { it.id }.toSet()
            val extraMovies = allDiscoveredMovies.distinctBy { it.id }.filter { !existingMovieIds.contains(it.id) }

            val finalCategories = mutableListOf<MovieCategory>()
            finalCategories.addAll(categories)

            val combinedMovies = (categories.flatMap { it.movies } + extraMovies).distinctBy { it.id }

            if (combinedMovies.isNotEmpty()) {
                val moviesOnly = combinedMovies.filter { !it.isSeries }
                val seriesOnly = combinedMovies.filter { it.isSeries }

                if (finalCategories.isEmpty()) {
                    finalCategories.add(
                        MovieCategory(
                            title = "Populer di Netflix",
                            movies = combinedMovies
                        )
                    )
                }

                if (moviesOnly.isNotEmpty()) {
                    finalCategories.add(
                        MovieCategory(
                            title = "Film Layar Lebar Netflix",
                            movies = moviesOnly
                        )
                    )
                }

                if (seriesOnly.isNotEmpty()) {
                    finalCategories.add(
                        MovieCategory(
                            title = "Serial TV & Anime Netflix",
                            movies = seriesOnly
                        )
                    )
                }

                finalCategories.add(
                    MovieCategory(
                        title = "Rekomendasi Terbaik Netflix",
                        movies = combinedMovies.shuffled()
                    )
                )
            }

            return finalCategories.distinctBy { it.title }

        } catch (e: Exception) {
            Log.e(TAG, "❌ Error parsing Netflix GraphQL JSON: ${e.localizedMessage}", e)
        }
        return categories
    }

    private fun parseSectionNode(sectionNode: JsonObject): MovieCategory? {
        try {
            val categoryTitle = when {
                sectionNode.has("displayString") && !sectionNode.get("displayString").isJsonNull -> sectionNode.get("displayString").asString
                else -> "Netflix Recommendation"
            }

            val movies = mutableListOf<Movie>()
            if (sectionNode.has("entities") && !sectionNode.get("entities").isJsonNull && sectionNode.getAsJsonObject("entities").has("edges")) {
                val edges = sectionNode.getAsJsonObject("entities").getAsJsonArray("edges")
                for (edgeElem in edges) {
                    val edgeObj = edgeElem.asJsonObject
                    if (edgeObj.has("node") && !edgeObj.get("node").isJsonNull) {
                        val entityNode = edgeObj.getAsJsonObject("node")
                        val movie = parseMovieFromEntityNode(entityNode)
                        if (movie != null) {
                            movies.add(movie)
                        }
                    }
                }
            }

            if (movies.isNotEmpty()) {
                return MovieCategory(
                    title = categoryTitle,
                    movies = movies.distinctBy { it.id }
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error parsing section node: ${e.localizedMessage}")
        }
        return null
    }

    private fun parseMovieFromEntityNode(nodeObj: JsonObject): Movie? {
        try {
            val displayString = if (nodeObj.has("displayString") && !nodeObj.get("displayString").isJsonNull) {
                nodeObj.get("displayString").asString
            } else ""

            var title = displayString
            var videoId = ""
            var posterUrl = ""
            var isSeries = false

            if (nodeObj.has("unifiedEntity") && !nodeObj.get("unifiedEntity").isJsonNull) {
                val unified = nodeObj.getAsJsonObject("unifiedEntity")
                val typeName = if (unified.has("__typename") && !unified.get("__typename").isJsonNull) unified.get("__typename").asString else ""
                isSeries = typeName.equals("Show", ignoreCase = true) || typeName.equals("Series", ignoreCase = true)

                if (unified.has("title") && !unified.get("title").isJsonNull) {
                    title = unified.get("title").asString
                }
                if (unified.has("videoId") && !unified.get("videoId").isJsonNull) {
                    videoId = unified.get("videoId").asString
                }
                if (unified.has("boxArt") && !unified.get("boxArt").isJsonNull) {
                    val boxArt = unified.getAsJsonObject("boxArt")
                    if (boxArt.has("url") && !boxArt.get("url").isJsonNull) {
                        posterUrl = boxArt.get("url").asString
                    }
                }
            }

            if (posterUrl.isBlank() && nodeObj.has("contextualArtwork") && !nodeObj.get("contextualArtwork").isJsonNull) {
                val artwork = nodeObj.getAsJsonObject("contextualArtwork")
                if (artwork.has("verticalArtwork") && !artwork.get("verticalArtwork").isJsonNull) {
                    val vert = artwork.getAsJsonObject("verticalArtwork")
                    if (vert.has("url") && !vert.get("url").isJsonNull) {
                        posterUrl = vert.get("url").asString
                    }
                } else if (artwork.has("fallbackArtwork") && !artwork.get("fallbackArtwork").isJsonNull) {
                    val fallback = artwork.getAsJsonObject("fallbackArtwork")
                    if (fallback.has("url") && !fallback.get("url").isJsonNull) {
                        posterUrl = fallback.get("url").asString
                    }
                }
            }

            if (title.isBlank()) return null
            val finalId = if (videoId.isNotBlank()) videoId else title.lowercase().replace("\\s+".toRegex(), "-")

            return Movie(
                id = finalId,
                title = title,
                description = "Film populer dari Netflix.",
                posterUrl = posterUrl,
                bannerUrl = posterUrl,
                videoUrl = "",
                rating = 8.5,
                releaseYear = 2026,
                duration = "Netflix",
                isSeries = isSeries,
                genres = listOf("Netflix", if (isSeries) "Series" else "Movie")
            )
        } catch (e: Exception) {
            return null
        }
    }

    private fun recursiveSearchEntities(element: JsonElement, outMovies: MutableList<Movie>) {
        when {
            element.isJsonObject -> {
                val jsonObj = element.asJsonObject
                if (jsonObj.has("unifiedEntity") || (jsonObj.has("displayString") && jsonObj.has("__typename") && jsonObj.get("__typename").asString.contains("EntityTreatment"))) {
                    val movie = parseMovieFromEntityNode(jsonObj)
                    if (movie != null) {
                        outMovies.add(movie)
                    }
                }
                for ((_, child) in jsonObj.entrySet()) {
                    recursiveSearchEntities(child, outMovies)
                }
            }
            element.isJsonArray -> {
                for (item in element.asJsonArray) {
                    recursiveSearchEntities(item, outMovies)
                }
            }
        }
    }

    private fun buildGraphQLRequestBody(useDynamicActionId: Boolean = false): String {
        val actionIdStr = if (useDynamicActionId) {
            val now = System.currentTimeMillis()
            "EiQ" + UUID.randomUUID().toString().replace("-", "") + "aNwo1ChEKDwoNC" + now + "FEgJKABIgeyJjb250aW51ZVdhdGNoaW5nR3JvdXBJbmZvIjp7fX0="
        } else {
            "EiQ3YzJmMGE1Yy1hMTIxLTQxMmItOTRhYi02YmVmOTFiN2FkOTkaNwo1ChEKDwoNCNO5+PyA1rQFEgJKABIgeyJjb250aW51ZVdhdGNoaW5nR3JvdXBJbmZvIjp7fX0="
        }

        return """
        {
          "operationName": "PinotUpdatePage",
          "variables": {
            "pageId": null,
            "pageVersion": "0",
            "actionData": [
              {
                "actionId": "$actionIdStr"
              }
            ],
            "debugData": {
              "notificationIds": []
            },
            "cols": 6,
            "entityCursor": null,
            "sectionVersion": null,
            "isTablet": false,
            "isPhoneSupported": true,
            "unifiedEntityPlayableEnabled": false,
            "legacyEventDrivenDiscoveryCapabilities": {
              "canHandleLiveEventState": true,
              "canHandleLiveOnChannelEventState": true
            },
            "liveEventBillboardV2Enabled": true,
            "showAVEOnBillboardEnabled": true,
            "veppBillboardThemeEnabled": false,
            "legacyEventDrivenDiscoveryEnabled": true,
            "eventDrivenDiscoveryOnDepp": false,
            "episodicThematicTitleArtEnabled": true,
            "rollingReleasesEnabled": false,
            "episodicCharacterCount": 17,
            "gameTagsRecipe": "GAME_PRIMARY_FIRST",
            "imageParamsForAB86240PinotTitleWithBackgroundImageSectionTreatmentBackground": {
              "artworkType": "MLP_ENTRY_POINT_MOBILE_BACKGROUND",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 2560, "height": 1440 },
              "features": {}
            },
            "imageParamsForAB86240PinotTitleWithBackgroundImageSectionTreatmentTitle": {
              "artworkType": "CREATOR_CARD_LOGO",
              "formats": ["WEBP", "JPG"],
              "features": {}
            },
            "imageParamsForAppIcon": {
              "artworkType": "APP_ICON",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {}
            },
            "imageParamsForAppIconTopTenRow": {
              "artworkType": "APP_ICON",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": { "suppressTop10Badge": true }
            },
            "imageParamsForAwardsBillboardLogo": {
              "artworkType": "LOGO_UNBRANDED_STACKED_AWARDS_BOTTOM",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 456, "height": 456 },
              "features": {
                "tone": "LIGHT",
                "brandSizeBoost": "MEDIUM",
                "brandPadGravity": "SOUTH",
                "brandLogoAlign": "CENTER"
              }
            },
            "imageParamsForBillboardContentBadge": {
              "artworkType": "BADGE_TOP_CORNER_MEGA_RIGHT",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 144 }
            },
            "imageParamsForBillboardFallbackBackground": {
              "artworkType": "BOXSHOT",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1280 },
              "features": { "suppressTop10Badge": true }
            },
            "imageParamsForBillboardHorizontalBackground": {
              "artworkType": "BILLBOARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1000 },
              "features": { "fallbackStrategy": "STORY_ART" }
            },
            "imageParamsForBillboardHorizontalBackgroundAsset": {
              "artworkType": "BILLBOARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1000 },
              "features": { "fallbackStrategy": "STORY_ART" }
            },
            "imageParamsForBillboardHorizontalLogo": {
              "artworkType": "LOGO_UNBRANDED_STACKED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1140, "height": 456 },
              "features": {
                "tone": "LIGHT",
                "brandSizeBoost": "MEDIUM",
                "brandPadGravity": "SOUTHWEST",
                "brandLogoAlign": "LEFT"
              }
            },
            "imageParamsForBillboardLogo": {
              "artworkType": "LOGO_UNBRANDED_HORIZONTAL",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 637, "height": 255 },
              "features": {
                "tone": "LIGHT",
                "brandSizeBoost": "MEDIUM",
                "brandPadGravity": "SOUTH",
                "brandLogoAlign": "CENTER"
              }
            },
            "imageParamsForBillboardPodcastBadge": {
              "artworkType": "BADGE_TOP_CORNER_CROPPED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 144 }
            },
            "imageParamsForBillboardStoryArt": {
              "artworkType": "VERTICAL_STORY_ART",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1280 },
              "features": {
                "suppressTop10Badge": true,
                "disableBottomBadgeLive": true
              }
            },
            "imageParamsForBillboardVertical": {
              "artworkType": "VERTICAL_BILLBOARD_MAIN",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 820 },
              "features": {}
            },
            "imageParamsForBoxart": {
              "artworkType": "BOXSHOT",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForBoxshotDestination": {
              "artworkType": "COLLECTION_BOXSHOT_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 220 }
            },
            "imageParamsForBrandImage": {
              "artworkType": "BRAND_LOGO_SMALL_FLEX",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 72 }
            },
            "imageParamsForCaptionedStandardBoxshotRowBoxart": {
              "artworkType": "BOXSHOT",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForChannelBroadcastArtwork": {
              "artworkType": "CHANNEL_BROADCAST_4_3",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForChannelLogoColorCropped": {
              "artworkType": "CHANNEL_LOGO_COLOR_CROPPED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 240 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForChannelLogoCropped": {
              "artworkType": "CHANNEL_LOGO_CROPPED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 80 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForChannelScheduleEntryArtwork": {
              "artworkType": "BROADCAST_4_3",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForChannelTileBackground": {
              "artworkType": "CHANNEL_TILE_BACKGROUND",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 750 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForChannelVerticalCombo": {
              "artworkType": "CHANNEL_VERTICAL_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForCharacterCompact": {
              "artworkType": "CHARACTER_COMPACT",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {}
            },
            "imageParamsForCollectionHubHeader": {
              "artworkType": "COLLECTION_HUB_HEADER",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1110 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForCommonArtworkEpisodic": {
              "artworkType": "STILL_HORIZONTAL_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 456 }
            },
            "imageParamsForCreatorAvatar": {
              "artworkType": "COLLECTION_AVATAR_CIRCLE",
              "formats": ["WEBP", "JPG"],
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForCreatorHome": {
              "artworkType": "CREATOR_CARD_SHORT_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1000 }
            },
            "imageParamsForDoubleWideComboBoxart": {
              "artworkType": "COLLECTION_DOUBLEWIDE_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 700 }
            },
            "imageParamsForEmphasizedDestinationBackground": {
              "artworkType": "MLP_ENTRY_POINT_MOBILE_BACKGROUND",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1000 },
              "features": {}
            },
            "imageParamsForEpisodicThematic": {
              "artworkType": "SEGMENT_STILL",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 456 }
            },
            "imageParamsForEpisodicThematicTitleArt": {
              "artworkType": "LOGO_HORIZONTAL_CROPPED",
              "dimension": { "height": 50 }
            },
            "imageParamsForGameAB85303PinotStandardCrossContentEntityTreatment": {
              "artworkType": "GAME_ICON_POPOUT",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 },
              "features": { "disablePersonalization": true }
            },
            "imageParamsForGamesBillboardBackground": {
              "artworkType": "GAME_BILLBOARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 450 }
            },
            "imageParamsForGamesTrailerStillImage": {
              "artworkType": "SDP",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 }
            },
            "imageParamsForHubHeaderBackgroundArtwork": {
              "artworkType": "MLP_MOBILE_BILLBOARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1110 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForHubHeaderHorizontalBackgroundArtwork": {
              "artworkType": "COLLECTION_HUB_HEADER",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1110 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForHubHeaderLogoArtwork": {
              "artworkType": "LOGO_STACKED_CROPPED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 120 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForMlpBillboard": {
              "artworkType": "MLP_MOBILE_BILLBOARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1000 },
              "features": { "fallbackStrategy": "STORY_ART" }
            },
            "imageParamsForMlpLogo": {
              "artworkType": "LOGO_STACKED_CROPPED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 120 }
            },
            "imageParamsForOriginalTreatment": {
              "artworkType": "BRAND_LOGO_SMALL_CROPPED",
              "formats": ["WEBP", "JPG"],
              "dimension": {
                "height": 80,
                "matchStrategy": "CLOSEST",
                "scaleStrategy": "DEFAULT"
              }
            },
            "imageParamsForPQS": {
              "artworkType": "SDP",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 380 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForPinotEntrypointInHeaderSectionTreatmentBackground": {
              "artworkType": "MLP_BACKGROUND_SHARED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1000 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForPinotEntrypointInHeaderSectionTreatmentBrandMark": {
              "artworkType": "BRAND_MARK",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 96 },
              "features": {}
            },
            "imageParamsForPinotSmallGameUpdateEntityTreatment": {
              "artworkType": "GAME_CONTENT_UPDATE_CARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 },
              "features": { "performNewContentCheck": false }
            },
            "imageParamsForPinotTitleFocusedSubheadlineSectionTreatment": {
              "artworkType": "APP_ICON",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {
                "suppressTop10Badge": true,
                "disableBottomBadgeLive": true,
                "boxartForceUnbranded": false,
                "performNewContentCheck": false
              }
            },
            "imageParamsForPinotTitleFocusedSubheadlineSectionTreatmentBackground": {
              "artworkType": "GAME_MERCH_ROW_BACKGROUND_MOBILE",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1080, "height": 960 },
              "features": {}
            },
            "imageParamsForPostPlayActionEntity": {
              "artworkType": "LOGO_BRANDED_HORIZONTAL",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600, "height": 300 },
              "features": {
                "tone": "LIGHT",
                "brandPadGravity": "SOUTHEAST"
              }
            },
            "imageParamsForPostPlayBackground": {
              "artworkType": "STORY_ART",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1536, "height": 864 }
            },
            "imageParamsForPostPlayPreview3Item": {
              "artworkType": "LOGO_BRANDED_STACKED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600, "height": 300 }
            },
            "imageParamsForPostPlayStandardEntity": {
              "artworkType": "SDP",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 660, "height": 371 }
            },
            "imageParamsForPostPlayStandardTitleArtEntity": {
              "artworkType": "LOGO_UNBRANDED_STACKED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 660, "height": 371 },
              "features": {
                "tone": "LIGHT",
                "brandPadGravity": "SOUTH",
                "brandLogoAlign": "CENTER"
              }
            },
            "imageParamsForRecentlyWatchedRowBoxart": {
              "artworkType": "MERCH_STILL",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 660 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForRecentlyWatchedRowTitleTreatment": {
              "artworkType": "LOGO_UNBRANDED_STACKED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 240 },
              "features": {
                "tone": "LIGHT",
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForRecordingsHorizontal": {
              "artworkType": "RECORDINGS_HORIZONTAL",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 660 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForSVODAB85303PinotStandardCrossContentEntityTreatment": {
              "artworkType": "SDP",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 },
              "features": { "disablePersonalization": true }
            },
            "imageParamsForSingleModuleFirstFrameStillSquare": {
              "artworkType": "STILL_FIRST_FRAME_SQUARE",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 800 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForSquareDestinationArtwork": {
              "artworkType": "COLLECTION_AVATAR_BUTTON",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 450 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForStandardDestination": {
              "artworkType": "COLLECTION_VERTICAL_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 220 }
            },
            "imageParamsForStandardEpisodic": {
              "artworkType": "LIVE_HORIZONTAL_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 456 }
            },
            "imageParamsForTallPanelArt": {
              "artworkType": "TALL_PANEL_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 460 },
              "features": { "enableLockBadgeChecks": true }
            },
            "imageParamsForTitleTreatment": {
              "artworkType": "LOGO_STACKED_CROPPED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 200 }
            },
            "imageParamsForTopTenBoxart": {
              "artworkType": "BOXSHOT",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {
                "suppressTop10Badge": true,
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForTrailersStoryArt": {
              "artworkType": "STORY_ART",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 800 },
              "features": {
                "suppressTop10Badge": true,
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true,
                "boxartForceUnbranded": true
              }
            },
            "imageParamsForVerticalPreviewStill": {
              "artworkType": "MERCH_STILL_9_16",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 360 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForWideBoxshot": {
              "artworkType": "SDP",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 328 }
            },
            "imageParamsGameContentUpdateBillboard": {
              "artworkType": "GAME_CONTENT_UPDATE_CARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 },
              "features": { "performNewContentCheck": false }
            },
            "imageParamsGameContentUpdateGameIcon": {
              "artworkType": "APP_ICON",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {
                "suppressTop10Badge": true,
                "disableBottomBadgeLive": true,
                "boxartForceUnbranded": false,
                "performNewContentCheck": false
              }
            },
            "imageParamsMiniGameContentUpdateBillboard": {
              "artworkType": "GAME_CONTENT_UPDATE_CARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 },
              "features": { "performNewContentCheck": true }
            }
          },
          "extensions": {
            "persistedQuery": {
              "version": 102,
              "id": "4cfa6221-9030-4e8b-a3c0-229618541e1c"
            }
          }
        }
        """.trimIndent()
    }

    private fun extractFreshPageId(jsonStr: String): String? {
        return try {
            val regex = Regex("\"(?:pageId|id)\":\"(PS_[^\"]+)\"")
            val match = regex.find(jsonStr)
            match?.groupValues?.get(1)
        } catch (e: Exception) {
            null
        }
    }

    private fun buildRowCursor(pageId: String, idx: Int): String {
        val json = "{\"pageId\":\"$pageId\",\"sectionId\":\"4a79ace5-706c-439c-a55b-d77fbc08dd85\",\"idx\":$idx}"
        return Base64.encodeToString(json.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    private fun buildPinotPageByIdRequestBody(pageId: String, cursorIdx: Int = 0): String {
        val rowCursorStr = buildRowCursor(pageId, cursorIdx)

        return """
        {
          "operationName": "pinotPageById",
          "variables": {
            "pageId": "$pageId",
            "rows": 30,
            "cols": 20,
            "rowCursor": "$rowCursorStr",
            "entityCursor": null,
            "pageVersion": null,
            "sectionVersion": null,
            "isPhoneSupported": true,
            "isTablet": false,
            "unifiedEntityPlayableEnabled": false,
            "legacyEventDrivenDiscoveryCapabilities": {
              "canHandleLiveEventState": true,
              "canHandleLiveOnChannelEventState": true
            },
            "liveEventBillboardV2Enabled": true,
            "showAVEOnBillboardEnabled": true,
            "veppBillboardThemeEnabled": false,
            "legacyEventDrivenDiscoveryEnabled": true,
            "eventDrivenDiscoveryOnDepp": false,
            "episodicThematicTitleArtEnabled": true,
            "rollingReleasesEnabled": false,
            "episodicCharacterCount": 17,
            "gameTagsRecipe": "GAME_PRIMARY_FIRST",
            "imageParamsForAB86240PinotTitleWithBackgroundImageSectionTreatmentBackground": {
              "artworkType": "MLP_ENTRY_POINT_MOBILE_BACKGROUND",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 2560, "height": 1440 },
              "features": {}
            },
            "imageParamsForAB86240PinotTitleWithBackgroundImageSectionTreatmentTitle": {
              "artworkType": "CREATOR_CARD_LOGO",
              "formats": ["WEBP", "JPG"],
              "features": {}
            },
            "imageParamsForAppIcon": {
              "artworkType": "APP_ICON",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {}
            },
            "imageParamsForAppIconTopTenRow": {
              "artworkType": "APP_ICON",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": { "suppressTop10Badge": true }
            },
            "imageParamsForAwardsBillboardLogo": {
              "artworkType": "LOGO_UNBRANDED_STACKED_AWARDS_BOTTOM",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 456, "height": 456 },
              "features": {
                "tone": "LIGHT",
                "brandSizeBoost": "MEDIUM",
                "brandPadGravity": "SOUTH",
                "brandLogoAlign": "CENTER"
              }
            },
            "imageParamsForBillboardContentBadge": {
              "artworkType": "BADGE_TOP_CORNER_MEGA_RIGHT",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 144 }
            },
            "imageParamsForBillboardFallbackBackground": {
              "artworkType": "BOXSHOT",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1280 },
              "features": { "suppressTop10Badge": true }
            },
            "imageParamsForBillboardHorizontalBackground": {
              "artworkType": "BILLBOARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1000 },
              "features": { "fallbackStrategy": "STORY_ART" }
            },
            "imageParamsForBillboardHorizontalBackgroundAsset": {
              "artworkType": "BILLBOARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1000 },
              "features": { "fallbackStrategy": "STORY_ART" }
            },
            "imageParamsForBillboardHorizontalLogo": {
              "artworkType": "LOGO_UNBRANDED_STACKED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1140, "height": 456 },
              "features": {
                "tone": "LIGHT",
                "brandSizeBoost": "MEDIUM",
                "brandPadGravity": "SOUTHWEST",
                "brandLogoAlign": "LEFT"
              }
            },
            "imageParamsForBillboardLogo": {
              "artworkType": "LOGO_UNBRANDED_HORIZONTAL",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 637, "height": 255 },
              "features": {
                "tone": "LIGHT",
                "brandSizeBoost": "MEDIUM",
                "brandPadGravity": "SOUTH",
                "brandLogoAlign": "CENTER"
              }
            },
            "imageParamsForBillboardPodcastBadge": {
              "artworkType": "BADGE_TOP_CORNER_CROPPED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 144 }
            },
            "imageParamsForBillboardStoryArt": {
              "artworkType": "VERTICAL_STORY_ART",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1280 },
              "features": {
                "suppressTop10Badge": true,
                "disableBottomBadgeLive": true
              }
            },
            "imageParamsForBillboardVertical": {
              "artworkType": "VERTICAL_BILLBOARD_MAIN",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 820 },
              "features": {}
            },
            "imageParamsForBoxart": {
              "artworkType": "BOXSHOT",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForBoxshotDestination": {
              "artworkType": "COLLECTION_BOXSHOT_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 220 }
            },
            "imageParamsForBrandImage": {
              "artworkType": "BRAND_LOGO_SMALL_FLEX",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 72 }
            },
            "imageParamsForCaptionedStandardBoxshotRowBoxart": {
              "artworkType": "BOXSHOT",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForChannelBroadcastArtwork": {
              "artworkType": "CHANNEL_BROADCAST_4_3",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForChannelLogoColorCropped": {
              "artworkType": "CHANNEL_LOGO_COLOR_CROPPED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 240 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForChannelLogoCropped": {
              "artworkType": "CHANNEL_LOGO_CROPPED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 80 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForChannelScheduleEntryArtwork": {
              "artworkType": "BROADCAST_4_3",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForChannelTileBackground": {
              "artworkType": "CHANNEL_TILE_BACKGROUND",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 750 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForChannelVerticalCombo": {
              "artworkType": "CHANNEL_VERTICAL_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForCharacterCompact": {
              "artworkType": "CHARACTER_COMPACT",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {}
            },
            "imageParamsForCollectionHubHeader": {
              "artworkType": "COLLECTION_HUB_HEADER",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1110 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForCommonArtworkEpisodic": {
              "artworkType": "STILL_HORIZONTAL_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 456 }
            },
            "imageParamsForCreatorAvatar": {
              "artworkType": "COLLECTION_AVATAR_CIRCLE",
              "formats": ["WEBP", "JPG"],
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForCreatorHome": {
              "artworkType": "CREATOR_CARD_SHORT_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1000 }
            },
            "imageParamsForDoubleWideComboBoxart": {
              "artworkType": "COLLECTION_DOUBLEWIDE_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 700 }
            },
            "imageParamsForEmphasizedDestinationBackground": {
              "artworkType": "MLP_ENTRY_POINT_MOBILE_BACKGROUND",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1000 },
              "features": {}
            },
            "imageParamsForEpisodicThematic": {
              "artworkType": "SEGMENT_STILL",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 456 }
            },
            "imageParamsForEpisodicThematicTitleArt": {
              "artworkType": "LOGO_HORIZONTAL_CROPPED",
              "dimension": { "height": 50 }
            },
            "imageParamsForGameAB85303PinotStandardCrossContentEntityTreatment": {
              "artworkType": "GAME_ICON_POPOUT",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 },
              "features": { "disablePersonalization": true }
            },
            "imageParamsForGamesBillboardBackground": {
              "artworkType": "GAME_BILLBOARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 450 }
            },
            "imageParamsForGamesTrailerStillImage": {
              "artworkType": "SDP",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 }
            },
            "imageParamsForHubHeaderBackgroundArtwork": {
              "artworkType": "MLP_MOBILE_BILLBOARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1110 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForHubHeaderHorizontalBackgroundArtwork": {
              "artworkType": "COLLECTION_HUB_HEADER",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1110 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForHubHeaderLogoArtwork": {
              "artworkType": "LOGO_STACKED_CROPPED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 120 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForMlpBillboard": {
              "artworkType": "MLP_MOBILE_BILLBOARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1000 },
              "features": { "fallbackStrategy": "STORY_ART" }
            },
            "imageParamsForMlpLogo": {
              "artworkType": "LOGO_STACKED_CROPPED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 120 }
            },
            "imageParamsForOriginalTreatment": {
              "artworkType": "BRAND_LOGO_SMALL_CROPPED",
              "formats": ["WEBP", "JPG"],
              "dimension": {
                "height": 80,
                "matchStrategy": "CLOSEST",
                "scaleStrategy": "DEFAULT"
              }
            },
            "imageParamsForPQS": {
              "artworkType": "SDP",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 380 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForPinotEntrypointInHeaderSectionTreatmentBackground": {
              "artworkType": "MLP_BACKGROUND_SHARED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1000 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForPinotEntrypointInHeaderSectionTreatmentBrandMark": {
              "artworkType": "BRAND_MARK",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 96 },
              "features": {}
            },
            "imageParamsForPinotSmallGameUpdateEntityTreatment": {
              "artworkType": "GAME_CONTENT_UPDATE_CARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 },
              "features": { "performNewContentCheck": false }
            },
            "imageParamsForPinotTitleFocusedSubheadlineSectionTreatment": {
              "artworkType": "APP_ICON",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {
                "suppressTop10Badge": true,
                "disableBottomBadgeLive": true,
                "boxartForceUnbranded": false,
                "performNewContentCheck": false
              }
            },
            "imageParamsForPinotTitleFocusedSubheadlineSectionTreatmentBackground": {
              "artworkType": "GAME_MERCH_ROW_BACKGROUND_MOBILE",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1080, "height": 960 },
              "features": {}
            },
            "imageParamsForPostPlayActionEntity": {
              "artworkType": "LOGO_BRANDED_HORIZONTAL",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600, "height": 300 },
              "features": {
                "tone": "LIGHT",
                "brandPadGravity": "SOUTHEAST"
              }
            },
            "imageParamsForPostPlayBackground": {
              "artworkType": "STORY_ART",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 1536, "height": 864 }
            },
            "imageParamsForPostPlayPreview3Item": {
              "artworkType": "LOGO_BRANDED_STACKED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600, "height": 300 }
            },
            "imageParamsForPostPlayStandardEntity": {
              "artworkType": "SDP",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 660, "height": 371 }
            },
            "imageParamsForPostPlayStandardTitleArtEntity": {
              "artworkType": "LOGO_UNBRANDED_STACKED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 660, "height": 371 },
              "features": {
                "tone": "LIGHT",
                "brandPadGravity": "SOUTH",
                "brandLogoAlign": "CENTER"
              }
            },
            "imageParamsForRecentlyWatchedRowBoxart": {
              "artworkType": "MERCH_STILL",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 660 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForRecentlyWatchedRowTitleTreatment": {
              "artworkType": "LOGO_UNBRANDED_STACKED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 240 },
              "features": {
                "tone": "LIGHT",
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForRecordingsHorizontal": {
              "artworkType": "RECORDINGS_HORIZONTAL",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 660 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForSVODAB85303PinotStandardCrossContentEntityTreatment": {
              "artworkType": "SDP",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 },
              "features": { "disablePersonalization": true }
            },
            "imageParamsForSingleModuleFirstFrameStillSquare": {
              "artworkType": "STILL_FIRST_FRAME_SQUARE",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 800 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForSquareDestinationArtwork": {
              "artworkType": "COLLECTION_AVATAR_BUTTON",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 450 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForStandardDestination": {
              "artworkType": "COLLECTION_VERTICAL_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 220 }
            },
            "imageParamsForStandardEpisodic": {
              "artworkType": "LIVE_HORIZONTAL_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 456 }
            },
            "imageParamsForTallPanelArt": {
              "artworkType": "TALL_PANEL_COMBO",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 460 },
              "features": { "enableLockBadgeChecks": true }
            },
            "imageParamsForTitleTreatment": {
              "artworkType": "LOGO_STACKED_CROPPED",
              "formats": ["WEBP", "JPG"],
              "dimension": { "height": 200 }
            },
            "imageParamsForTopTenBoxart": {
              "artworkType": "BOXSHOT",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {
                "suppressTop10Badge": true,
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForTrailersStoryArt": {
              "artworkType": "STORY_ART",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 800 },
              "features": {
                "suppressTop10Badge": true,
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true,
                "boxartForceUnbranded": true
              }
            },
            "imageParamsForVerticalPreviewStill": {
              "artworkType": "MERCH_STILL_9_16",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 360 },
              "features": {
                "fallbackStrategy": "STILL",
                "enableLockBadgeChecks": true
              }
            },
            "imageParamsForWideBoxshot": {
              "artworkType": "SDP",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 328 }
            },
            "imageParamsGameContentUpdateBillboard": {
              "artworkType": "GAME_CONTENT_UPDATE_CARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 },
              "features": { "performNewContentCheck": false }
            },
            "imageParamsGameContentUpdateGameIcon": {
              "artworkType": "APP_ICON",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 300 },
              "features": {
                "suppressTop10Badge": true,
                "disableBottomBadgeLive": true,
                "boxartForceUnbranded": false,
                "performNewContentCheck": false
              }
            },
            "imageParamsMiniGameContentUpdateBillboard": {
              "artworkType": "GAME_CONTENT_UPDATE_CARD",
              "formats": ["WEBP", "JPG"],
              "dimension": { "width": 600 },
              "features": { "performNewContentCheck": true }
            }
          },
          "extensions": {
            "persistedQuery": {
              "version": 102,
              "id": "1f95b5ff-ac3b-48f6-8dc2-663f2cf3833d"
            }
          }
        }
        """.trimIndent()
    }
}
