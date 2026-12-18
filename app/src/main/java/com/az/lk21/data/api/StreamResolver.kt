package com.az.lk21.data.api

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

object StreamResolver {

    private const val TAG = "LK21_STREAM_RESOLVER"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /**
     * Resolves working streaming embeds / m3u8 URLs for a movie or TV show.
     * Provides multi-server fallback: VidSrc, AutoEmbed, EmbedSu, SmashyStream.
     */
    suspend fun resolveStreamProviders(title: String, videoId: String = ""): List<String> = withContext(Dispatchers.IO) {
        val providers = mutableListOf<String>()

        val cleanId = videoId.filter { it.isDigit() }.ifBlank { videoId }

        if (cleanId.isNotBlank()) {
            providers.add("https://vidsrc.to/embed/movie/$cleanId")
            providers.add("https://vidsrc.me/embed/movie/$cleanId")
            providers.add("https://embed.su/embed/movie/$cleanId")
            providers.add("https://autoembed.cc/embed/player.php?id=$cleanId")
            providers.add("https://player.smashy.stream/movie/$cleanId")
        }

        val cleanTitle = title.lowercase()
            .replace(":", " ")
            .replace("-", " ")
            .replace("[^a-z0-9\\s]".toRegex(), "")
            .replace("\\s+".toRegex(), "+")

        providers.add("https://vidsrc.to/embed/movie/$cleanTitle")

        Log.d(TAG, "🔍 Resolved ${providers.size} stream providers for '$title' (ID: $cleanId)")
        return@withContext providers
    }
}
