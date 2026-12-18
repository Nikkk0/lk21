package com.az.lk21.data.api

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

// ==========================================
// 1. Domain Configuration Data Class
// ==========================================
data class DomainConfig(
    val lk21BaseUrl: String = "",
    val lk21FallbackUrl: String = "",
    val searchApiUrl: String = "",
    val thumbnailBaseUrl: String = "",
    val videonodeHost: String = "",
    val downloadHost: String = "",
    val netflixCookies: String = "",
    val netflixSession: String = "",
    val netflixEsn: String = "",
    val netflixProfileGuid: String = ""
)

// ==========================================
// 2. TMDB API Interface
// ==========================================
interface TmdbApi {

    @GET("movie/popular")
    suspend fun getPopularMovies(
        @Query("api_key") apiKey: String = API_KEY,
        @Query("language") language: String = "id-ID",
        @Query("page") page: Int = 1
    ): Response<TmdbMovieResponse>

    @GET("trending/movie/day")
    suspend fun getTrendingMovies(
        @Query("api_key") apiKey: String = API_KEY,
        @Query("language") language: String = "id-ID"
    ): Response<TmdbMovieResponse>

    @GET("movie/top_rated")
    suspend fun getTopRatedMovies(
        @Query("api_key") apiKey: String = API_KEY,
        @Query("language") language: String = "id-ID"
    ): Response<TmdbMovieResponse>

    @GET("movie/now_playing")
    suspend fun getNowPlayingMovies(
        @Query("api_key") apiKey: String = API_KEY,
        @Query("language") language: String = "id-ID"
    ): Response<TmdbMovieResponse>

    @GET("search/movie")
    suspend fun searchMovies(
        @Query("query") query: String,
        @Query("api_key") apiKey: String = API_KEY,
        @Query("language") language: String = "id-ID"
    ): Response<TmdbMovieResponse>

    @GET("movie/{movie_id}")
    suspend fun getMovieDetails(
        @Path("movie_id") movieId: Int,
        @Query("api_key") apiKey: String = API_KEY,
        @Query("language") language: String = "id-ID",
        @Query("append_to_response") appendToResponse: String = "credits"
    ): Response<TmdbMovieDetailResponse>

    companion object {
        const val BASE_URL = "https://api.themoviedb.org/3/"
        const val IMAGE_BASE_URL = "https://image.tmdb.org/t/p/w500"
        const val BACKDROP_BASE_URL = "https://image.tmdb.org/t/p/w1280"
        const val API_KEY = "3fd2be6f0c70a2a598f084dd27022b54"
    }
}

// ==========================================
// 3. Centralized ApiService Singleton
// ==========================================
object ApiService {

    private const val TAG = "LK21_API_SERVICE"
    private const val COLLECTION_NAME = "app_config"
    private const val DOCUMENT_NAME = "domains"

    private const val PREF_NAME = "lk21_domain_prefs"
    private const val KEY_LK21_BASE = "lk21_base_url"
    private const val KEY_LK21_FALLBACK = "lk21_fallback_url"
    private const val KEY_SEARCH_API = "search_api_url"
    private const val KEY_THUMB_BASE = "thumbnail_base_url"
    private const val KEY_VIDEONODE_HOST = "videonode_host"
    private const val KEY_DOWNLOAD_HOST = "download_host"
    private const val KEY_NETFLIX_COOKIES = "netflix_cookies"
    private const val KEY_NETFLIX_SESSION = "netflix_session"
    private const val KEY_NETFLIX_ESN = "netflix_esn"
    private const val KEY_NETFLIX_PROFILE_GUID = "netflix_profile_guid"

    const val DEFAULT_NETFLIX_COOKIES = "nfvdid=BQFmAAEBEIkw0hGg3DMY4e14edUBduVgIF4kO9jpRsKcaYzGHhZMuLS238dWDd5kSWVqetw2-Fyy_ylGIJxK0_t3KnTtnQjULkwtvInDWRaDpp1nSIkaKs4wnIitHOd4PuCQMZYqU77Ye_xW_pUWw4z_I_x4wri_; flwssn=e53e5e6c-8500-46a7-bb7a-8f7cd9eb2857; NetflixId=v%3D3%26ct%3DBgjHlOvcAxLwA6b9IhOKnlFtDadoumzRij3GUTAfmtUaHF1NfAnsUpRqfbHYKYgku4dH3E7aGBpPYauuBCcfMATme9Ono-CTUEwZVwoY4Jf6B48CUNLex9M5UjyNIZTBC1xMxyR4qzmxbKcBKjff76olX7XKLIdJ5Rr4t8SW-Xx9ESDp4JzPHekyAwP8NqmDlMKdIBTMM0S4KSfpMwNefQ-5SRDHua41hvUCg4A0s3GLc7u_xBKi1UH11Ea8ddepcjK6YkZ1nD5FZvZkCz2W369UmUeWS6ktcmJx8NCIjO_v8yYDxsMg8kqxZxHRSj2v96XfcEg3sx2CH6jUk3DAz3lAhB-GZZOpTF66V-8s0-769GzYGeP4KU1wmYt7kKqGisKw8WBLEs82ibR2NNGKVmtoCFfSoEJn_vSjKdcsdaQzdg-0S6WcqXeDik7egve1WRf_e8DtlUnmzctR-4Kh522Hn-hFy9aU-Jv461mgP6JYp2hXcSiWOpejTvcjGVD8BpC6Q7qs7toKwfpKPpTRODH3yjoyeE1U-KtiIqRHwHwcetGCOOOQM7H28te0aW7-3MQ6ihlnq_RtKHcHEI39SEgzQIC6-m1rtSm50aLgGoILmISG4QFRwrjYNMjVWmRXQrXndB9eyDePEIFCWatpfwwN5dMLFxGN9eEYBiIOCgytOQOdt0Kke_qcvxY.%26pg%3DXTYVASR3LNG2LCJZMWSGJ2BWLM%26ch%3DAQEAEAABABRavRD0zztkhfAaDCgdaMYvMFzUiWtD-8U.; SecureNetflixId=v%3D3%26mac%3DAQEAEQABABTHp0rqV2GQtd9egfcstkkwDVQhhqCF5gM.%26dt%3D1796650600270"

    private var prefs: SharedPreferences? = null

    private val _config = MutableStateFlow(DomainConfig())
    val config: StateFlow<DomainConfig> = _config.asStateFlow()

    fun current(): DomainConfig = _config.value

    fun init(context: Context) {
        try {
            prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val savedConfig = DomainConfig(
                lk21BaseUrl = prefs?.getString(KEY_LK21_BASE, "") ?: "",
                lk21FallbackUrl = prefs?.getString(KEY_LK21_FALLBACK, "") ?: "",
                searchApiUrl = prefs?.getString(KEY_SEARCH_API, "") ?: "",
                thumbnailBaseUrl = prefs?.getString(KEY_THUMB_BASE, "") ?: "",
                videonodeHost = prefs?.getString(KEY_VIDEONODE_HOST, "") ?: "",
                downloadHost = prefs?.getString(KEY_DOWNLOAD_HOST, "") ?: "",
                netflixCookies = prefs?.getString(KEY_NETFLIX_COOKIES, "") ?: "",
                netflixSession = prefs?.getString(KEY_NETFLIX_SESSION, "") ?: "",
                netflixEsn = prefs?.getString(KEY_NETFLIX_ESN, "") ?: "",
                netflixProfileGuid = prefs?.getString(KEY_NETFLIX_PROFILE_GUID, "") ?: ""
            )
            _config.value = savedConfig
            Log.d(TAG, "📂 Loaded domain config from local SharedPreferences cache: $savedConfig")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Exception initializing SharedPreferences: ${e.localizedMessage}")
        }
    }

    private fun saveConfigToLocal(config: DomainConfig) {
        try {
            prefs?.edit()?.apply {
                putString(KEY_LK21_BASE, config.lk21BaseUrl)
                putString(KEY_LK21_FALLBACK, config.lk21FallbackUrl)
                putString(KEY_SEARCH_API, config.searchApiUrl)
                putString(KEY_THUMB_BASE, config.thumbnailBaseUrl)
                putString(KEY_VIDEONODE_HOST, config.videonodeHost)
                putString(KEY_DOWNLOAD_HOST, config.downloadHost)
                putString(KEY_NETFLIX_COOKIES, config.netflixCookies)
                putString(KEY_NETFLIX_SESSION, config.netflixSession)
                putString(KEY_NETFLIX_ESN, config.netflixEsn)
                putString(KEY_NETFLIX_PROFILE_GUID, config.netflixProfileGuid)
                apply()
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Exception saving config to local cache: ${e.localizedMessage}")
        }
    }

    val tmdbApi: TmdbApi by lazy {
        Retrofit.Builder()
            .baseUrl(TmdbApi.BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TmdbApi::class.java)
    }

    fun fetchAndListenConfig() {
        try {
            val firestore = FirebaseFirestore.getInstance()
            firestore.collection(COLLECTION_NAME)
                .document(DOCUMENT_NAME)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.e(TAG, "❌ Error listening to Firestore domain config: code=${error.code}, message=${error.localizedMessage}, details=${error.message}", error)
                        return@addSnapshotListener
                    }

                    if (snapshot != null && snapshot.exists()) {
                        val baseUrl = snapshot.getString("lk21_base_url")?.ifBlank { null } ?: _config.value.lk21BaseUrl
                        val fallbackUrl = snapshot.getString("lk21_fallback_url")?.ifBlank { null } ?: _config.value.lk21FallbackUrl
                        val searchUrl = snapshot.getString("search_api_url")?.ifBlank { null } ?: _config.value.searchApiUrl
                        val thumbBaseUrl = snapshot.getString("thumbnail_base_url")?.ifBlank { null } ?: _config.value.thumbnailBaseUrl
                        val videonode = snapshot.getString("videonode_host")?.ifBlank { null } ?: _config.value.videonodeHost
                        val dwnHost = snapshot.getString("download_host")?.ifBlank { null } ?: _config.value.downloadHost
                        val netflixCookies = snapshot.getString("netflix_cookies")?.ifBlank { null } ?: DEFAULT_NETFLIX_COOKIES
                        val netflixSession = snapshot.getString("netflix_session")?.ifBlank { null } ?: "8d0c1877-da43-4ba5-ab9f-20e92d8133f4"
                        val netflixEsn = snapshot.getString("netflix_esn")?.ifBlank { null } ?: "NFANDROID1-PXA-P-SAMSUSM-M526BR-23562-0202DKVU42ELGM78E397NLHDV3EKSCK41VSG8O8J0TVTVU0G35PFJ010FF0HD4OLA84C1EC6O2M6JF1P7JO3NBS75V9IOPQG470GA403"
                        val netflixProfileGuid = snapshot.getString("netflix_profile_guid")?.ifBlank { null } ?: "XTYVASR3LNG2LCJZMWSGJ2BWLM"

                        val updated = DomainConfig(
                            lk21BaseUrl = baseUrl.removeSuffix("/"),
                            lk21FallbackUrl = fallbackUrl.removeSuffix("/"),
                            searchApiUrl = searchUrl,
                            thumbnailBaseUrl = thumbBaseUrl,
                            videonodeHost = videonode,
                            downloadHost = dwnHost,
                            netflixCookies = netflixCookies,
                            netflixSession = netflixSession,
                            netflixEsn = netflixEsn,
                            netflixProfileGuid = netflixProfileGuid
                        )
                        _config.value = updated
                        saveConfigToLocal(updated)
                        Log.d(TAG, "✅ Domain config updated from Firestore & saved locally: $updated")

                        if (snapshot.getString("netflix_cookies").isNullOrBlank()) {
                            Log.d(TAG, "🔄 Uploading/Merging missing Netflix fields to Firestore 'app_config/domains'...")
                            seedInitialConfigToFirestore()
                        }
                    } else {
                        Log.w(TAG, "⚠️ Firestore document 'app_config/domains' not found. Seeding initial configuration...")
                        seedInitialConfigToFirestore()
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Exception initializing Firestore: ${e.localizedMessage}")
        }
    }

    fun seedInitialConfigToFirestore() {
        try {
            val firestore = FirebaseFirestore.getInstance()
            val initialData = mapOf(
                "lk21_base_url" to "https://mamamas.xyz",
                "lk21_fallback_url" to "https://mamamas.xyz",
                "videonode_host" to "ipv4-c004-hlp001-telkom-isp.1.oca.nflxvideo.net",
                "download_host" to "download.mamamas.xyz",
                "netflix_cookies" to "nfvdid=BQFmAAEBEIkw0hGg3DMY4e14edUBduVgIF4kO9jpRsKcaYzGHhZMuLS238dWDd5kSWVqetw2-Fyy_ylGIJxK0_t3KnTtnQjULkwtvInDWRaDpp1nSIkaKs4wnIitHOd4PuCQMZYqU77Ye_xW_pUWw4z_I_x4wri_; flwssn=e53e5e6c-8500-46a7-bb7a-8f7cd9eb2857; NetflixId=v%3D3%26ct%3DBgjHlOvcAxLwA6b9IhOKnlFtDadoumzRij3GUTAfmtUaHF1NfAnsUpRqfbHYKYgku4dH3E7aGBpPYauuBCcfMATme9Ono-CTUEwZVwoY4Jf6B48CUNLex9M5UjyNIZTBC1xMxyR4qzmxbKcBKjff76olX7XKLIdJ5Rr4t8SW-Xx9ESDp4JzPHekyAwP8NqmDlMKdIBTMM0S4KSfpMwNefQ-5SRDHua41hvUCg4A0s3GLc7u_xBKi1UH11Ea8ddepcjK6YkZ1nD5FZvZkCz2W369UmUeWS6ktcmJx8NCIjO_v8yYDxsMg8kqxZxHRSj2v96XfcEg3sx2CH6jUk3DAz3lAhB-GZZOpTF66V-8s0-769GzYGeP4KU1wmYt7kKqGisKw8WBLEs82ibR2NNGKVmtoCFfSoEJn_vSjKdcsdaQzdg-0S6WcqXeDik7egve1WRf_e8DtlUnmzctR-4Kh522Hn-hFy9aU-Jv461mgP6JYp2hXcSiWOpejTvcjGVD8BpC6Q7qs7toKwfpKPpTRODH3yjoyeE1U-KtiIqRHwHwcetGCOOOQM7H28te0aW7-3MQ6ihlnq_RtKHcHEI39SEgzQIC6-m1rtSm50aLgGoILmISG4QFRwrjYNMjVWmRXQrXndB9eyDePEIFCWatpfwwN5dMLFxGN9eEYBiIOCgytOQOdt0Kke_qcvxY.%26pg%3DXTYVASR3LNG2LCJZMWSGJ2BWLM%26ch%3DAQEAEAABABRavRD0zztkhfAaDCgdaMYvMFzUiWtD-8U.; SecureNetflixId=v%3D3%26mac%3DAQEAEQABABTHp0rqV2GQtd9egfcstkkwDVQhhqCF5gM.%26dt%3D1796650600270",
                "netflix_session" to "8d0c1877-da43-4ba5-ab9f-20e92d8133f4",
                "netflix_esn" to "NFANDROID1-PXA-P-SAMSUSM-M526BR-23562-0202DKVU42ELGM78E397NLHDV3EKSCK41VSG8O8J0TVTVU0G35PFJ010FF0HD4OLA84C1EC6O2M6JF1P7JO3NBS75V9IOPQG470GA403",
                "netflix_profile_guid" to "XTYVASR3LNG2LCJZMWSGJ2BWLM"
            )

            firestore.collection(COLLECTION_NAME)
                .document(DOCUMENT_NAME)
                .set(initialData, SetOptions.merge())
                .addOnSuccessListener {
                    Log.d(TAG, "✅ Initial configuration successfully seeded to Firestore ('app_config/domains')!")
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "❌ Failed to seed initial config to Firestore: ${e.localizedMessage}")
                }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Exception seeding config to Firestore: ${e.localizedMessage}")
        }
    }
}
