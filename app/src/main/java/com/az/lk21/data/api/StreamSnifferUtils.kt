package com.az.lk21.data.api

import android.net.Uri
import android.util.Log

object StreamSnifferUtils {

    fun isVideoStreamUrl(url: String): Boolean {
        if (url.isBlank()) return false
        val lower = url.lowercase()
        if (lower.contains(".js") || lower.contains(".css") || lower.contains(".png") ||
            lower.contains(".jpg") || lower.contains(".jpeg") || lower.contains(".gif") ||
            lower.contains(".svg") || lower.contains(".woff") || lower.contains(".ttf") ||
            lower.contains("googletagmanager") || lower.contains("google-analytics") ||
            lower.contains("jwpsrv") || lower.contains("favicon") || lower.contains("/details") ||
            lower.contains("/settings") || lower.contains("/challenge") || lower.contains("/attest") ||
            lower.contains("/captcha")) {
            return false
        }

        val hasExtension = lower.contains(".mp4") || lower.contains(".m3u8") ||
                lower.contains(".mpd") || lower.contains(".webm") ||
                lower.contains(".m4s") || lower.contains(".ts") || lower.contains(".mkv")

        val hasStreamKeyword = lower.contains("googlevideo.com") || lower.contains("/get_file") ||
                lower.contains("/stream/") || lower.contains("owphbf24.com") || lower.contains("r66nv9ed.com") ||
                lower.contains("sprintcdn") || lower.contains("abyssplayer") || lower.contains("mfw09.org") ||
                lower.contains("iamcdn.net") || lower.contains("hydrax.net") || lower.contains("nflxvideo.net") ||
                lower.contains("vidsrc") || lower.contains("autoembed") || lower.contains("embed.su") ||
                (lower.contains("hydrax") && (lower.contains("file") || lower.contains("key") || lower.contains("stream") || lower.contains("t=") || lower.contains("master")))

        return hasExtension || hasStreamKeyword
    }

    fun isValidDirectStreamUrl(url: String): Boolean {
        if (url.isBlank()) return false
        val lower = url.lowercase()
        if (lower.contains(".js") || lower.contains(".css") || lower.contains(".png") ||
            lower.contains(".jpg") || lower.contains(".jpeg") || lower.contains(".gif") ||
            lower.contains(".svg") || lower.contains(".ts") || lower.contains("jwpsrv") ||
            lower.contains("googletagmanager") || lower.contains("/details") ||
            lower.contains("/settings") || lower.contains("/challenge") || lower.contains("/attest") ||
            lower.contains("/captcha")) {
            return false
        }
        return lower.contains(".m3u8") || lower.contains(".mp4") || lower.contains(".mpd") || lower.contains(".webm") ||
               lower.contains("owphbf24.com") || lower.contains("r66nv9ed.com") || lower.contains("sprintcdn") ||
               lower.contains("googlevideo.com") || lower.contains("iamcdn.net") || lower.contains("nflxvideo.net")
    }

    fun logTokenInfo(tag: String, url: String) {
        if (url.contains("?t=") || url.contains("&t=")) {
            val tokenValue = url.substringAfter("t=").substringBefore("&")
            val serverHost = try { Uri.parse(url).host ?: "" } catch (e: Exception) { "" }
            Log.d(tag, "🔑 [TOKEN EXTRACTED SUCCESSFULLY]!")
            Log.d(tag, "   ├─ CDN Server Host: $serverHost")
            Log.d(tag, "   ├─ Token Parameter (t): $tokenValue")
            Log.d(tag, "   └─ Full Stream Manifest URL: $url")
        }
    }
}
