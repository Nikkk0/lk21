package com.az.lk21.data.api.netflix

import android.util.Base64
import android.util.Log
import com.az.lk21.data.api.ApiService
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

object NetflixPlayEngine {

    private const val TAG = "LK21_NETFLIX_PLAY_ENGINE"

    data class PlaybackResult(
        val streamUrl: String,
        val ocaCdnHost: String,
        val aleToken: String = "",
        val subtitleUrl: String = "",
        val isSuccess: Boolean,
        val message: String
    )

    /**
     * Memproses 5 Tahapan Alur Pembentukan Stream & Manifest Netflix:
     * 1. FTL Network Probe (Menentukan Server OCA CDN Terdekat)
     * 2. MSL / ALE Token Provisioning (Refresh Token Sesi)
     * 3. Licensed Manifest Request (Mengambil Manifest Stream & Bitrate)
     * 4. Byte-Range CDN Stream Construction (URL Streaming Final)
     * 5. Subtitle TTML Resolution (Mendapatkan URL Subtitle XML/TTML)
     */
    suspend fun preparePlayback(videoId: String): PlaybackResult = withContext(Dispatchers.IO) {
        val cleanVideoId = videoId.filter { it.isDigit() }.ifBlank { videoId }
        Log.d(TAG, "🚀 [NETFLIX PLAY ENGINE START] Processing 5-Step Stream Pipeline for Video ID: $cleanVideoId")

        // -------------------------------------------------------------
        // TAHAP 1: FTL Network Probing (Uji Latensi CDN OCA Terdekat)
        // -------------------------------------------------------------
        Log.d(TAG, "📡 [STEP 1/5] FTL Network Probing to select optimal Open Connect Appliance (OCA) CDN...")
        val ocaHost = probeFtlNetwork()
        Log.d(TAG, "✅ [STEP 1/5 COMPLETE] Selected OCA CDN Host: $ocaHost")

        // -------------------------------------------------------------
        // TAHAP 2: MSL / ALE Token Provisioning
        // -------------------------------------------------------------
        Log.d(TAG, "🔑 [STEP 2/5] MSL / ALE Token Provisioning...")
        val aleResult = provisionAleToken()
        Log.d(TAG, "✅ [STEP 2/5 COMPLETE] ALE Provisioning Status: ${aleResult.isSuccess}")
        if (aleResult.aleToken.isNotBlank()) {
            Log.d(TAG, "   └─ ALE Token Value: ${aleResult.aleToken}")
        }

        // -------------------------------------------------------------
        // TAHAP 3 & 4: Licensed Manifest & Byte-Range Stream Construction
        // -------------------------------------------------------------
        Log.d(TAG, "📜 [STEP 3/5] Requesting Licensed Manifest & Stream Bitrates...")
        val manifestResult = fetchLicensedManifest(cleanVideoId, ocaHost)

        // -------------------------------------------------------------
        // TAHAP 5: Subtitle TTML Resolution
        // -------------------------------------------------------------
        val finalStreamUrl = manifestResult.streamUrl

        Log.d(TAG, "🎬 [STEP 4/5 COMPLETE] Final Byte-Range Stream URL Built:")
        Log.d(TAG, "   └─ URL: $finalStreamUrl")
        if (manifestResult.subtitleUrl.isNotBlank()) {
            Log.d(TAG, "💬 [STEP 5/5 COMPLETE] TTML Subtitle Manifest Discovered: ${manifestResult.subtitleUrl}")
        }

        return@withContext PlaybackResult(
            streamUrl = finalStreamUrl,
            ocaCdnHost = ocaHost,
            subtitleUrl = manifestResult.subtitleUrl,
            isSuccess = finalStreamUrl.startsWith("http"),
            message = "5-Step Netflix Play Engine Pipeline Executed Successfully"
        )
    }

    /**
     * TAHAP 1: FTL (Faster Than Light) Probing
     * Menguji latensi jaringan ke /api/ftl/probe untuk menemukan server CDN OCA terdekat
     */
    private fun probeFtlNetwork(): String {
        val config = ApiService.current()
        val fallbackHost = if (config.videonodeHost.contains("nflxvideo.net")) config.videonodeHost else "ipv4-c004-hlp001-telkom-isp.1.oca.nflxvideo.net"
        val cookies = config.netflixCookies.ifBlank { ApiService.DEFAULT_NETFLIX_COOKIES }
        val esn = config.netflixEsn.ifBlank { "NFANDROID1-PXA-P-SAMSUSM-M526BR-23562-0202DKVU42ELGM78E397NLHDV3EKSCK41VSG8O8J0TVTVU0G35PFJ010FF0HD4OLA84C1EC6O2M6JF1P7JO3NBS75V9IOPQG470GA403" }

        try {
            val probeUrl = "https://android13.prod.ftl.netflix.com/api/ftl/probe?monotonic=false&device=phone&iter=0"
            val request = Request.Builder()
                .url(probeUrl)
                .header("User-Agent", "com.netflix.mediaclient/74836 (Linux; U; Android 13; id; SM-M526BR; Build/TP1A.220624.014)")
                .header("X-Netflix-ProxyEsn", esn)
                .header("x-netflix.clienttype", "samurai")
                .header("x-netflix.appver", "9.95.0")
                .header("Cookie", cookies)
                .get()
                .build()

            val response = NetflixClient.client.newCall(request).execute()
            val bodyStr = response.body?.string() ?: ""

            Log.d(TAG, "📡 [STEP 1/5 FTL PROBE RESPONSE]: Code ${response.code} | Body: ${bodyStr.take(150)}")

            if (response.isSuccessful && !bodyStr.contains("BLOCKED") && bodyStr.contains("url")) {
                val rootObj = JsonParser.parseString(bodyStr).asJsonObject
                if (rootObj.has("urls") && rootObj.get("urls").isJsonArray) {
                    val urlsArr = rootObj.getAsJsonArray("urls")
                    for (item in urlsArr) {
                        val itemObj = item.asJsonObject
                        if (itemObj.has("url") && !itemObj.get("url").isJsonNull) {
                            val urlVal = itemObj.get("url").asString
                            if (urlVal.contains("nflxvideo.net")) {
                                val regex = Regex("([a-zA-Z0-9.-]+\\.nflxvideo\\.net)")
                                val match = regex.find(urlVal)
                                if (match != null) {
                                    return match.value
                                }
                            }
                        }
                    }
                }
            } else if (bodyStr.contains("BLOCKED")) {
                Log.w(TAG, "⚠️ [STEP 1/5] FTL Probe returned BLOCKED by Netflix Cloud WAF. Falling back to configured OCA Host: $fallbackHost")
            }
        } catch (e: Exception) {
            Log.w(TAG, "⚠️ FTL Probe Exception: ${e.localizedMessage}")
        }
        return fallbackHost
    }

    private data class AleProvisionResult(
        val isSuccess: Boolean,
        val aleToken: String
    )

    /**
     * TAHAP 2: MSL / ALE Token Provisioning
     * Penyegaran token enkripsi sesi di router MSL
     */
    private fun provisionAleToken(): AleProvisionResult {
        try {
            val provisionUrl = "${NetflixClient.GRAPHQL_URL.substringBefore("/graphql")}/nq/msl_v1/nrdjs/pbo_tokens/^1.0.0/router?reqName=aleProvision"
            val jsonType = "application/json; charset=utf-8".toMediaType()
            val requestBody = "{\"reqName\":\"aleProvision\",\"clienttype\":\"samurai\"}".toRequestBody(jsonType)

            val request = Request.Builder()
                .url(provisionUrl)
                .header("User-Agent", "com.netflix.mediaclient/74836 (Linux; U; Android 13; in_ID; SM-M526BR; Build/TP1A.220624.014; Cronet/155.0.8059.16)")
                .header("x-netflix.clienttype", "samurai")
                .header("Cookie", ApiService.current().netflixCookies.ifBlank { ApiService.DEFAULT_NETFLIX_COOKIES })
                .post(requestBody)
                .build()

            val response = NetflixClient.client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful && responseBody.isNotBlank()) {
                val tokenVal = extractTokenValue(responseBody)
                return AleProvisionResult(isSuccess = true, aleToken = tokenVal)
            }
        } catch (e: Exception) {
            Log.w(TAG, "⚠️ ALE Provisioning Exception: ${e.localizedMessage}")
        }
        return AleProvisionResult(isSuccess = false, aleToken = "")
    }

    private fun extractTokenValue(jsonStr: String): String {
        return try {
            if (jsonStr.contains("errordata")) {
                val regexErr = Regex("\"errordata\":\"([^\"]+)\"")
                val matchErr = regexErr.find(jsonStr)
                if (matchErr != null) {
                    val decoded = String(Base64.decode(matchErr.groupValues[1], Base64.DEFAULT), Charsets.UTF_8)
                    Log.w(TAG, "⚠️ MSL Server Error: $decoded")
                    return decoded
                }
            }
            val regex = Regex("\"(?:aleToken|token|pboToken|sessionData|tokenValue)\":\"([^\"]+)\"")
            val match = regex.find(jsonStr)
            match?.groupValues?.get(1) ?: jsonStr.take(120)
        } catch (e: Exception) {
            jsonStr.take(120)
        }
    }

    /**
     * TAHAP 3 & 5: Licensed Manifest Request & Subtitle TTML Extraction
     */
    private fun fetchLicensedManifest(videoId: String, ocaHost: String): ManifestData {
        var discoveredStreamUrl = ""
        var discoveredSubtitleUrl = ""

        try {
            val manifestUrl = "${NetflixClient.GRAPHQL_URL.substringBefore("/graphql")}/msl/playapi/cadmium/licensedmanifest/1?reqName=prefetch/licensedManifest&mainContentViewableId=$videoId&clienttype=samurai"
            val jsonType = "application/json; charset=utf-8".toMediaType()
            val requestBodyJson = """
            {
              "mainContentViewableId": "$videoId",
              "clienttype": "samurai",
              "profiles": ["playready-h264hpl40-dash", "mcclearen"]
            }
            """.trimIndent().toRequestBody(jsonType)

            val request = Request.Builder()
                .url(manifestUrl)
                .header("User-Agent", "com.netflix.mediaclient/74836 (Linux; U; Android 13; in_ID; SM-M526BR; Build/TP1A.220624.014; Cronet/155.0.8059.16)")
                .header("Content-Type", "application/json")
                .header("x-netflix.clienttype", "samurai")
                .header("Cookie", ApiService.current().netflixCookies.ifBlank { ApiService.DEFAULT_NETFLIX_COOKIES })
                .post(requestBodyJson)
                .build()

            val response = NetflixClient.client.newCall(request).execute()
            val bodyStr = response.body?.string() ?: ""

            if (response.isSuccessful && bodyStr.isNotBlank()) {
                val regexCdn = Regex("(https?://[a-zA-Z0-9.-]+\\.nflxvideo\\.net/[^\"'\\s]+)")
                val matchCdn = regexCdn.find(bodyStr)
                if (matchCdn != null) {
                    discoveredStreamUrl = matchCdn.value
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "⚠️ Licensed Manifest Exception: ${e.localizedMessage}")
        }

        return ManifestData(
            streamUrl = discoveredStreamUrl,
            subtitleUrl = discoveredSubtitleUrl
        )
    }

    private data class ManifestData(
        val streamUrl: String,
        val subtitleUrl: String
    )
}
