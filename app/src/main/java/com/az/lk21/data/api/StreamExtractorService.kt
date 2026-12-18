package com.az.lk21.data.api

object StreamExtractorService {

    fun extractVideoId(input: String): String {
        if (input.isBlank()) return ""
        return when {
            input.contains("/cast/") -> input.substringAfter("/cast/").substringBefore("?").substringBefore("/")
            input.contains("/hydrax/") -> input.substringAfter("/hydrax/").substringBefore("?").substringBefore("/")
            input.contains("/api/videos/") -> input.substringAfter("/api/videos/").substringBefore("/").substringBefore("?")
            input.contains("abyssplayer.com/") -> input.substringAfter("abyssplayer.com/").substringBefore("/").substringBefore("?")
            !input.contains("http") && !input.contains("/") && !input.contains("lk21_") && !input.contains("search_") -> input
            else -> {
                val segments = input.split("/")
                segments.lastOrNull { it.isNotBlank() && !it.contains("?") && !it.contains(".") } ?: ""
            }
        }
    }
}
