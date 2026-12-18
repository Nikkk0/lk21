package com.az.lk21.data.api.netflix

import android.util.Log
import com.az.lk21.data.api.ApiService
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

object NetflixWebSocketService {

    private const val TAG = "LK21_NETFLIX_WSS"
    private const val WSS_URL = "wss://android13.ws.prod.cloud.netflix.com/playexchange"

    /**
     * Uji koneksi WebSocket PlayExchange ke Netflix (wss://android13.ws.prod.cloud.netflix.com/playexchange)
     * setelah detail film didapatkan, sebelum tombol Play ditekan.
     */
    fun testWssConnection(
        videoId: String,
        aleToken: String = "",
        onResult: (isSuccess: Boolean, responseText: String) -> Unit
    ) {
        val config = ApiService.current()
        val cookies = config.netflixCookies.ifBlank { ApiService.DEFAULT_NETFLIX_COOKIES }
        val esn = config.netflixEsn.ifBlank { "NFANDROID1-PXA-P-SAMSUSM-M526BR-23562-0202DKVU42ELGM78E397NLHDV3EKSCK41VSG8O8J0TVTVU0G35PFJ010FF0HD4OLA84C1EC6O2M6JF1P7JO3NBS75V9IOPQG470GA403" }

        val request = Request.Builder()
            .url(WSS_URL)
            .header("Origin", "http://www.netflix.com")
            .header("X-Netflix-ProxyEsn", esn)
            .header("User-Agent", "com.netflix.mediaclient/74836 (Linux; U; Android 13; id; SM-M526BR; Build/TP1A.220624.014)")
            .header("x-netflix.playexchange.schema.version", "2")
            .header("x-netflix.playexchange.group.name", "Test89761.Cell1|Test51411.Cell2")
            .header("x-netflix-wss-version", "json-v1")
            .header("x-netflix-wss-auth", "ale-v2")
            .header("x-netflix.appver", "9.95.0")
            .header("x-netflix.clienttype", "samurai")
            .header("x-netflix.androidapi", "33")
            .header("x-netflix.deviceformfactor", "PHONE")
            .header("x-netflix.devicememorylevel", "HIGH")
            .header("Cookie", cookies)
            .build()

        val client = OkHttpClient.Builder()
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()

        Log.d(TAG, "🔌 [TESTING WSS CONNECTION START] Video ID: $videoId | Connecting to $WSS_URL...")

        client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "🟢 [WSS HANDSHAKE SUCCESS] Connected: 101 Switching Protocols")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                Log.d(TAG, "📩 [WSS RESPONSE RECEIVED]: ${text.take(300)}")

                if (text.contains("\"requestType\":\"nonce\"")) {
                    val activeAleToken = aleToken.ifBlank { "eyJhbGciOiJBMTI4R0NNS1ciLCJlbmMiOiJBMTI4R0NNIiwia2lkIjoiRkRVdXVTOU0iLCJ2ZXIiOjEsInNraWQiOiJKbXRWSG1VZl9zNCIsImNraWQiOiJjOjEwMDAwMDYwNzQiLCJpdiI6InRBMUlWcEFueWtwTGtoRmkiLCJ0YWciOiI2T2xjZUVwVkQ1bmtYRmVLdkVueGpnIn0.cEbzYxfP36Nmx1fbP4OhwQ.5eXjJLYhC9l-y2Zw.242ygIvX7kcFFyzf6uBfYlL1ItCMQrGuHv-O1Mc2ivi8AW_qzWIY_oc7AIO7sktkBNPRvmKtq6_W3rmYuVqKgzdbNDmHillEpgEEVEOGHsJgm9j6qdsqHW4LKIrzDKM-j6h2vJnT5xx09Ko0U8tspLTPQ9fsotkkrVxDaDhiAm6NbUtFfH4MVkZQBZiXmbGHYFnzYGCosWwK7Z110baH4xM4lYAryuWJNbmdNIN54T0i7ZnAxjUnAJAQe1UgUkIaZqGSJWqfJ5giR8z0U9So-E3z-sJxr_ezPicBdjTd1EA_WaA-CCLWhuvV6YE855HdAYqr.TgBVdywGBfHxN9WOvDjJ4g" }
                    val authPayload = """
                    {
                      "metadata": {
                        "id": "63",
                        "requestType": "authentication",
                        "requestName": "authentication",
                        "clientContext": { "appState": "foreground" },
                        "attempt": 1
                      },
                      "payload": {
                        "encryptedNonce": "eyJlbmMiOiJBMTI4R0NNIiwia2lkIjoiSm10VkhtVWZfczQiLCJhbGciOiJkaXIifQ..icLmSPStcfjR1CyG.fBnk98EngT1OfWwYWiZ6sDdrl7DcptUg.WSNUsrMxgdhoypW7H61TfA",
                        "aleToken": "$activeAleToken"
                      },
                      "extensions": {
                        "clientInfo": {
                          "build": "9.95.0",
                          "applicationVersion": "9.95.0 build 3",
                          "uiVersion": "9.95.0 build 3",
                          "player": "ExoPlayer",
                          "networkType": "WIFI",
                          "version": "1",
                          "platform": "ANDROID",
                          "hardware": "qcom",
                          "osVersion": "33",
                          "operatingSystem": "ANDROID",
                          "uiPlatform": "ANDROID"
                        }
                      }
                    }
                    """.trimIndent()
                    webSocket.send(authPayload)
                    Log.d(TAG, "📤 [WSS AUTH SENT] Authentication payload dispatched with ALE Token!")
                }

                if (text.contains("AUTHENTICATED")) {
                    Log.d(TAG, "✅ [WSS TEST SUCCESS] Session Authenticated!")
                    onResult(true, "WSS Authenticated Successfully")
                    webSocket.close(1000, "Success")
                } else if (text.contains("REJECTED") || text.contains("EXPIRED_SESSION")) {
                    Log.w(TAG, "❌ [WSS TEST REJECTED] Session Expired/Rejected by Netflix")
                    onResult(false, "WSS Authentication Rejected (EXPIRED_SESSION)")
                    webSocket.close(1000, "Rejected")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e(TAG, "❌ [WSS TEST FAILED]: ${t.localizedMessage}")
                onResult(false, "WSS Connection Error: ${t.localizedMessage}")
            }
        })
    }
}
