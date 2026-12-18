package com.az.lk21.ui.components

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.PlayerView
import com.az.lk21.data.api.ApiService
import okhttp3.OkHttpClient
import java.util.Locale

private const val TAG = "LK21_STREAMING"

@OptIn(UnstableApi::class)
@Composable
fun NativeExoPlayerView(
    streamUrl: String,
    modifier: Modifier = Modifier,
    onVideoClick: () -> Unit = {},
    onPlayerError: () -> Unit = {}
) {
    val context = LocalContext.current
    val config by ApiService.config.collectAsState()

    val focusRequester = remember { FocusRequester() }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var isPlayerBuffering by remember { mutableStateOf(false) }
    var downloadSpeedText by remember { mutableStateOf("") }
    val bandwidthMeter = remember { DefaultBandwidthMeter.Builder(context).build() }

    val exoPlayer = remember(streamUrl) {
        val videonodeHost = config.videonodeHost
        val headers = if (streamUrl.contains("nflxvideo.net")) {
            val netflixCookies = config.netflixCookies.ifBlank { ApiService.DEFAULT_NETFLIX_COOKIES }
            val netflixEsn = config.netflixEsn.ifBlank { "NFANDROID1-PXA-P-SAMSUSM-M526BR-23562-0202DKVU42ELGM78E397NLHDV3EKSCK41VSG8O8J0TVTVU0G35PFJ010FF0HD4OLA84C1EC6O2M6JF1P7JO3NBS75V9IOPQG470GA403" }

            mapOf(
                "User-Agent" to "com.netflix.mediaclient/74836 (Linux; U; Android 13; in_ID; SM-M526BR; Build/TP1A.220624.014; Cronet/155.0.8059.16)",
                "Accept-Encoding" to "identity",
                "x-nflx-sc" to "BClu%01%7B",
                "Range" to "bytes=0-",
                "Cookie" to netflixCookies,
                "x-netflix.esn" to netflixEsn,
                "x-netflix.clienttype" to "samurai",
                "x-netflix.appver" to "9.95.0"
            )
        } else {
            val referer = when {
                streamUrl.contains("owphbf24.com") || streamUrl.contains("sprintcdn") ||
                        streamUrl.contains("mfw09.org") -> "https://mfw09.org/"
                streamUrl.contains("abyssplayer") -> "https://abyssplayer.com/"
                else -> "https://$videonodeHost/"
            }
            val origin = referer.removeSuffix("/")

            mapOf(
                "Referer" to referer,
                "Origin" to origin,
                "Accept" to "*/*",
                "Sec-Fetch-Dest" to "empty",
                "Sec-Fetch-Mode" to "cors",
                "Sec-Fetch-Site" to "cross-site",
                "User-Agent" to "Mozilla/5.0 (Linux; Android 16; SM-S901E Build/BP2A.250605.031.A3; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/155.0.8059.43 Mobile Safari/537.36"
            )
        }

        val okHttpClient = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val originalRequest = chain.request()
                if (originalRequest.url.host.contains("nflxvideo.net")) {
                    val currentConfig = ApiService.current()
                    val netflixCookies = currentConfig.netflixCookies.ifBlank { ApiService.DEFAULT_NETFLIX_COOKIES }
                    val netflixEsn = currentConfig.netflixEsn.ifBlank { "NFANDROID1-PXA-P-SAMSUSM-M526BR-23562-0202DKVU42ELGM78E397NLHDV3EKSCK41VSG8O8J0TVTVU0G35PFJ010FF0HD4OLA84C1EC6O2M6JF1P7JO3NBS75V9IOPQG470GA403" }

                    val builder = originalRequest.newBuilder()
                        .header("User-Agent", "com.netflix.mediaclient/74836 (Linux; U; Android 13; in_ID; SM-M526BR; Build/TP1A.220624.014; Cronet/155.0.8059.16)")
                        .header("Accept-Encoding", "identity")
                        .header("x-nflx-sc", "BClu%01%7B")
                        .header("Cookie", netflixCookies)
                        .header("x-netflix.esn", netflixEsn)
                        .header("x-netflix.clienttype", "samurai")
                        .header("x-netflix.appver", "9.95.0")

                    if (originalRequest.header("Range") == null) {
                        builder.header("Range", "bytes=0-")
                    }

                    chain.proceed(builder.build())
                } else {
                    chain.proceed(originalRequest)
                }
            }
            .build()

        val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent("Mozilla/5.0 (Linux; Android 16; SM-S901E Build/BP2A.250605.031.A3; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/155.0.8059.43 Mobile Safari/537.36")
            .setDefaultRequestProperties(headers)

        val mediaSource = if (streamUrl.contains(".m3u8")) {
            HlsMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(Uri.parse(streamUrl)))
        } else {
            ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(Uri.parse(streamUrl)))
        }

        bandwidthMeter.addEventListener(
            Handler(Looper.getMainLooper())
        ) { elapsedMs, bytesTransferred, bitrateEstimate ->
            val bytesPerSec = if (elapsedMs > 0) (bytesTransferred * 1000L) / elapsedMs else bitrateEstimate / 8
            if (bytesPerSec > 0) {
                downloadSpeedText = when {
                    bytesPerSec >= 1_000_000 -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / 1_000_000.0)
                    bytesPerSec >= 1_000 -> String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1_000.0)
                    else -> "$bytesPerSec B/s"
                }
            }
        }

        ExoPlayer.Builder(context)
            .setBandwidthMeter(bandwidthMeter)
            .build().apply {
            trackSelectionParameters = trackSelectionParameters
                .buildUpon()
                .setPreferredAudioLanguage("id")
                .setPreferredTextLanguage("id")
                .build()

            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        isPlayerBuffering = false
                        try {
                            focusRequester.requestFocus()
                            playerViewRef?.requestFocus()
                        } catch (e: Exception) {}
                    } else if (playbackState == Player.STATE_BUFFERING) {
                        isPlayerBuffering = true
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) {
                        try {
                            focusRequester.requestFocus()
                            playerViewRef?.requestFocus()
                        } catch (e: Exception) {}
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    Log.e(TAG, "❌ EXOPLAYER PLAYBACK ERROR: ${error.message} (${error.errorCodeName})", error)
                    onPlayerError()
                }
            })
            setMediaSource(mediaSource)
            prepare()
            playWhenReady = true
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(isPlayerBuffering) {
        if (!isPlayerBuffering) {
            try {
                focusRequester.requestFocus()
                playerViewRef?.requestFocus()
            } catch (e: Exception) {}
        }
    }

    DisposableEffect(streamUrl) {
        onDispose {
            exoPlayer.release()
        }
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    playerViewRef = this
                    player = exoPlayer
                    keepScreenOn = true
                    useController = true
                    setShowSubtitleButton(true)
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                    controllerShowTimeoutMs = 4000
                    isFocusable = true
                    isFocusableInTouchMode = true
                    requestFocus()
                    setOnClickListener { onVideoClick() }
                }
            },
            update = { view ->
                playerViewRef = view
                try {
                    focusRequester.requestFocus()
                } catch (e: Exception) {}
            },
            modifier = Modifier
                .focusRequester(focusRequester)
                .focusable()
                .onKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        when (event.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER,
                            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                playerViewRef?.showController()
                                onVideoClick()
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_LEFT,
                            KeyEvent.KEYCODE_MEDIA_REWIND -> {
                                val newPos = (exoPlayer.currentPosition - 10000L).coerceAtLeast(0L)
                                exoPlayer.seekTo(newPos)
                                playerViewRef?.showController()
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT,
                            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                                val dur = if (exoPlayer.duration > 0) exoPlayer.duration else Long.MAX_VALUE
                                val newPos = (exoPlayer.currentPosition + 10000L).coerceAtMost(dur)
                                exoPlayer.seekTo(newPos)
                                playerViewRef?.showController()
                                true
                            }
                            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                                exoPlayer.play()
                                playerViewRef?.showController()
                                true
                            }
                            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                                exoPlayer.pause()
                                playerViewRef?.showController()
                                true
                            }
                            else -> false
                        }
                    } else false
                }
        )

        if (isPlayerBuffering) {
            LK21LoadingIndicator(
                message = if (downloadSpeedText.isNotBlank()) "Memuat... $downloadSpeedText" else "Memuat..."
            )
        }
    }
}
