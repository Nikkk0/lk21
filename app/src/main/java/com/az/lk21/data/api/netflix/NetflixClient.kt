package com.az.lk21.data.api.netflix

import com.az.lk21.data.api.ApiService
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit

object NetflixClient {

    const val GRAPHQL_URL = "https://android13.prod.ftl.netflix.com/graphql"
    val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun buildRequest(
        operationName: String,
        appView: String,
        requestBodyJson: String
    ): Request {
        val config = ApiService.current()
        val cookies = config.netflixCookies.ifBlank { ApiService.DEFAULT_NETFLIX_COOKIES }
        val session = config.netflixSession.ifBlank { "82e82469-6aa6-4d4d-8c4d-5d264e741bb5" }
        val esn = config.netflixEsn.ifBlank { "NFANDROID1-PXA-P-SAMSUSM-M526BR-23562-0202DKVU42ELGM78E397NLHDV3EKSCK41VSG8O8J0TVTVU0G35PFJ010FF0HD4OLA84C1EC6O2M6JF1P7JO3NBS75V9IOPQG470GA403" }
        val profileGuid = config.netflixProfileGuid.ifBlank { "XTYVASR3LNG2LCJZMWSGJ2BWLM" }

        val body = requestBodyJson.toRequestBody(JSON_MEDIA_TYPE)

        return Request.Builder()
            .url(GRAPHQL_URL)
            .header("User-Agent", "com.netflix.mediaclient/74836 (Linux; U; Android 13; in_ID; SM-M526BR; Build/TP1A.220624.014; Cronet/155.0.8059.16)")
            .header("Accept", "multipart/mixed;deferSpec=20220824, application/graphql-response+json, application/json")
            .header("Content-Type", "application/json")
            .header("x-netflix.clienttype", "samurai")
            .header("x-netflix.appver", "9.95.0")
            .header("x-netflix.context.os-version", "33")
            .header("x-netflix.devicememorylevel", "HIGH")
            .header("x-netflix.session.id", "1767530172")
            .header("x-netflix.zuul.brotli.allowed", "true")
            .header("x-netflix.client.appversion", "33")
            .header("x-netflix.context.operation-name", operationName)
            .header("x-netflix.context.app-version", "9.95.0")
            .header("x-netflix.context.feature-capabilities", "supportsStudioBranding")
            .header("x-netflix.context.locales", "id-ID")
            .header("x-netflix.context.ui-flavor", "android")
            .header("x-netflix.request.client.supportsgames", "true")
            .header("x-netflix.client.request.name", operationName)
            .header("x-netflix.client.type", "samurai")
            .header("x-netflix.esnprefix", "NFANDROID1-PRV-P-")
            .header("x-netflix-internal-volley-priority", "null")
            .header("x-netflix.androidapi", "33")
            .header("x-netflix.esn", esn)
            .header("x-netflix.deviceformfactor", "PHONE")
            .header("x-netflix.request.attempt", "1")
            .header("x-netflix.request.id", UUID.randomUUID().toString())
            .header("x-netflix.context.android.installer-source", "com.android.vending")
            .header("x-netflix.request.client.timezoneid", "Asia/Jakarta")
            .header("x-netflix.request.client.context", "{\"appState\":\"foreground\",\"appView\":\"$appView\"}")
            .header("x-netflix.context.form-factor", "phone")
            .header("x-netflix.request.client.supportskidstop10", "true")
            .header("x-session", session)
            .header("x-netflix.client.current-profile-guid", profileGuid)
            .header("x-netflix.request.client.languages", "id-ID")
            .header("priority", "u=1, i")
            .header("Cookie", cookies)
            .post(body)
            .build()
    }
}
