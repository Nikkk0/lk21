package com.az.lk21.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.ui.draw.alpha
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import com.az.lk21.ui.theme.CardBackground
import com.az.lk21.ui.theme.SurfaceDark
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.az.lk21.data.api.ApiService
import com.az.lk21.data.api.StreamSnifferUtils
import com.az.lk21.data.WatchedHistoryManager
import com.az.lk21.model.Movie
import com.az.lk21.model.PlayerServer
import com.az.lk21.ui.components.LK21LoadingIndicator
import com.az.lk21.ui.components.NativeExoPlayerView
import com.az.lk21.ui.components.tvFocusable
import com.az.lk21.ui.theme.NetflixRed
import com.az.lk21.ui.theme.PureBlack
import com.az.lk21.ui.theme.TextWhite
import kotlinx.coroutines.delay
import java.io.ByteArrayInputStream

private const val TAG = "LK21_STREAMING"

private fun simulateCenterClick(view: WebView?) {
    if (view == null) return
    val width = view.width
    val height = view.height
    if (width > 0 && height > 0) {
        val centerX = width / 2f
        val centerY = height / 2f
        val downTime = SystemClock.uptimeMillis()
        val eventTime = SystemClock.uptimeMillis()

        val downEvent = MotionEvent.obtain(downTime, eventTime, MotionEvent.ACTION_DOWN, centerX, centerY, 0)
        val upEvent = MotionEvent.obtain(downTime, eventTime + 80, MotionEvent.ACTION_UP, centerX, centerY, 0)

        view.dispatchTouchEvent(downEvent)
        view.dispatchTouchEvent(upEvent)

        downEvent.recycle()
        upEvent.recycle()
        Log.d(TAG, "👆 [NATIVE TOUCH SIMULATED] Auto-clicked center ($centerX, $centerY) on WebView")
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PlayerScreen(
    movie: Movie,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val config by ApiService.config.collectAsState()
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf("") }
    var isPlayerReady by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var detectedStreamUrl by remember { mutableStateOf<String?>(null) }
    var useNativePlayer by remember { mutableStateOf(false) }

    fun handleStreamDetected(url: String) {
        if (StreamSnifferUtils.isValidDirectStreamUrl(url)) {
            StreamSnifferUtils.logTokenInfo(TAG, url)

            (context as? Activity)?.runOnUiThread {
                if (detectedStreamUrl == null || (!detectedStreamUrl!!.contains("master.m3u8") && url.contains("master.m3u8"))) {
                    Log.d(TAG, "🚀 AUTO-SWITCHING TO EXOPLAYER NATIVE: $url")
                    detectedStreamUrl = url
                    useNativePlayer = true
                    isPlayerReady = true
                }
            }
        }
    }

    LaunchedEffect(isPlayerReady) {
        if (isPlayerReady) {
            delay(4000L)
            showControls = false
        }
    }

    LaunchedEffect(movie.id, movie.title) {
        WatchedHistoryManager.addWatchedMovie(movie)
        if (movie.title.isNotBlank()) {
            val slugFromTitle = movie.title.lowercase()
                .replace(":", " ")
                .replace("-", " ")
                .replace("[^a-z0-9\\s]".toRegex(), "")
                .replace("\\s+".toRegex(), "-")
                .trim('-')
            WatchedHistoryManager.markAsWatched(slugFromTitle)
        }
    }

    val movieSlug = remember(movie.title) {
        movie.title.lowercase()
            .replace(":", " ")
            .replace("-", " ")
            .replace("[^a-z0-9\\s]".toRegex(), "")
            .replace("\\s+".toRegex(), "-")
            .trim('-')
    }

    val isLocalFile = remember(movie.id, movie.videoUrl) {
        movie.videoUrl.startsWith("/storage/") || movie.videoUrl.startsWith("file://") ||
                movie.id.startsWith("/storage/") || movie.id.startsWith("file://")
    }

    val initialMamamasUrl = remember(movie.id, movie.videoUrl, movie.downloadId, movie.title, config) {
        val baseUrl = config.lk21BaseUrl
        val videonodeHost = config.videonodeHost

        val cleanVideoUrl = when {
            movie.videoUrl.contains("BigBuckBunny") || movie.videoUrl.contains("gtv-videos") || movie.videoUrl.contains("sample") -> ""
            movie.videoUrl.startsWith("//") -> "https:${movie.videoUrl}"
            movie.videoUrl.startsWith("http") -> movie.videoUrl
            movie.videoUrl.isNotBlank() && !movie.videoUrl.startsWith("http") && !movie.videoUrl.startsWith("/") -> "https://${movie.videoUrl}"
            else -> ""
        }

        when {
            isLocalFile -> {
                val cleanPath = movie.videoUrl.ifBlank { movie.id }
                if (cleanPath.startsWith("file://")) cleanPath else "file://$cleanPath"
            }
            cleanVideoUrl.isNotBlank() -> cleanVideoUrl
            movie.downloadId.isNotBlank() -> "https://$videonodeHost/mobile/cast/${movie.downloadId}"
            movie.id.startsWith("http") -> movie.id
            movie.id.startsWith("//") -> "https:${movie.id}"
            movie.id.startsWith("/") && !movie.id.startsWith("/storage/") -> "$baseUrl${movie.id}"
            !movie.id.contains("lk21_") && !movie.id.contains("search_") && movie.id.toIntOrNull() == null -> "$baseUrl/${movie.id.removePrefix("/")}"
            else -> {
                val cleanSlug = movie.title.lowercase()
                    .replace(":", " ")
                    .replace("-", " ")
                    .replace("[^a-z0-9\\s]".toRegex(), "")
                    .replace("\\s+".toRegex(), "-")
                    .trim('-')
                "$baseUrl/?s=${cleanSlug.replace("-", "+")}"
            }
        }
    }

    LaunchedEffect(movie.id, initialMamamasUrl) {
        Log.d(TAG, "🎬 [NEW MOVIE LOADED IN PLAYER]: ID=${movie.id} | Title=${movie.title} | URL=$initialMamamasUrl")

        if (movie.videoUrl.startsWith("http") && StreamSnifferUtils.isValidDirectStreamUrl(movie.videoUrl)) {
            Log.d(TAG, "🚀 [DIRECT STREAM DETECTED] Opening ExoPlayer: ${movie.videoUrl}")
            detectedStreamUrl = movie.videoUrl
            useNativePlayer = true
            isPlayerReady = true
        } else {
            detectedStreamUrl = null
            useNativePlayer = false
            isPlayerReady = false
        }

        webViewRef?.let { webView ->
            if (isLocalFile) {
                val cleanFilePath = if (movie.videoUrl.startsWith("file://")) movie.videoUrl else "file://${movie.videoUrl.ifBlank { movie.id }}"
                val htmlVideoPlayer = """
                    <!DOCTYPE html>
                    <html>
                    <head>
                        <meta name="viewport" content="width=device-width, initial-scale=1.0">
                        <style>
                            body, html { margin:0; padding:0; background-color:#000; width:100%; height:100%; display:flex; justify-content:center; align-items:center; }
                            video { width:100%; height:100%; object-fit:contain; }
                        </style>
                    </head>
                    <body>
                        <video src="$cleanFilePath" controls autoplay webkit-playsinline playsinline></video>
                    </body>
                    </html>
                """.trimIndent()
                webView.loadDataWithBaseURL(null, htmlVideoPlayer, "text/html", "UTF-8", null)
            } else {
                webView.loadUrl(initialMamamasUrl)
            }
        }
    }

    val activity = context as? Activity

    val isDownloadPage = remember(movie.id, initialMamamasUrl, config.downloadHost) {
        initialMamamasUrl.contains(config.downloadHost) || initialMamamasUrl.contains("/dwn/") || movie.title.startsWith("Unduh")
    }

    DisposableEffect(movie.id, isDownloadPage) {
        activity?.requestedOrientation = if (isDownloadPage) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        activity?.window?.let { window ->
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            if (!isDownloadPage) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.let { window ->
                WindowCompat.setDecorFitsSystemWindows(window, true)
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            webViewRef?.stopLoading()
            webViewRef?.loadUrl("about:blank")
        }
    }

    BackHandler {
        onBackClick()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        // 1. Single Persistent WebView (Card Mode for Downloads, Fullscreen for Video Player)
        val webViewContent: @Composable () -> Unit = {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewRef = this
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setLayerType(View.LAYER_TYPE_HARDWARE, null)
                        isFocusable = true
                        isFocusableInTouchMode = true
                        requestFocus()
                        addJavascriptInterface(object {
                            @JavascriptInterface
                            fun onVideoClicked() {
                                (context as? Activity)?.runOnUiThread {
                                    showControls = !showControls
                                }
                            }

                            @JavascriptInterface
                            fun onStreamDetected(streamUrl: String, sourceType: String) {
                                if (streamUrl.isNotBlank()) {
                                    Log.d(TAG, "🎯 [STREAM DETECTED - $sourceType] 🎬 Link Stream MP4/M3U8: $streamUrl")
                                    Log.d("LK21_STREAM_SNIFFER", "🎯 BERHASIL MENEMUKAN LINK STREAMING ($sourceType): $streamUrl")
                                    handleStreamDetected(streamUrl)
                                }
                            }

                            @JavascriptInterface
                            fun onHtml5VideoDetected(srcUrl: String, isBlob: Boolean) {
                                if (srcUrl.isNotBlank()) {
                                    Log.d(TAG, "📹 [HTML5 VIDEO ELEMENT DETECTED] Src: $srcUrl (Is Blob: $isBlob)")
                                    (context as? Activity)?.runOnUiThread {
                                        isPlayerReady = true
                                    }
                                    if (!isBlob && StreamSnifferUtils.isValidDirectStreamUrl(srcUrl)) {
                                        Log.d(TAG, "🎯 BERHASIL MENEMUKAN LINK STREAMING DARI HTML5 VIDEO: $srcUrl")
                                        handleStreamDetected(srcUrl)
                                    }
                                }
                            }

                            @JavascriptInterface
                            fun onJsPayloadIntercepted(url: String, payloadJson: String) {
                                if (payloadJson.isNotBlank()) {
                                    val endpoint = url.substringAfter("/api/videos/").substringAfter("/")
                                    Log.d(TAG, "🔑 [JS ENGINE REQ PAYLOAD] Endpoint: $endpoint")
                                    Log.d(TAG, "   ├─ API URL: $url")
                                    Log.d(TAG, "   └─ JS Body: $payloadJson")
                                }
                            }

                            @JavascriptInterface
                            fun onApiResponseIntercepted(url: String, statusCode: Int, responseBody: String) {
                                if (responseBody.isNotBlank()) {
                                    val endpoint = url.substringAfter("/api/videos/").substringAfter("/")
                                    Log.d(TAG, "📥 [JS API RESPONSE RECEIVED] Endpoint: $endpoint (Code $statusCode)")
                                    Log.d(TAG, "   ├─ API URL: $url")
                                    Log.d(TAG, "   └─ Response JSON: ${responseBody.take(1000)}")
                                }
                            }
                        }, "AndroidBridge")
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            allowFileAccess = true
                            mediaPlaybackRequiresUserGesture = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            setSupportMultipleWindows(false)
                            javaScriptCanOpenWindowsAutomatically = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            setSupportZoom(false)
                            builtInZoomControls = false
                            displayZoomControls = false
                            cacheMode = WebSettings.LOAD_DEFAULT
                            userAgentString = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.6261.119 Mobile Safari/537.36"
                        }

                        setOnKeyListener { _, keyCode, event ->
                            if (event.action == KeyEvent.ACTION_DOWN) {
                                val tvJsControl = when (keyCode) {
                                    KeyEvent.KEYCODE_DPAD_CENTER,
                                    KeyEvent.KEYCODE_ENTER,
                                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> """
                                        (function() {
                                            try {
                                                var v = document.querySelector('video');
                                                if (v) { v.paused ? v.play() : v.pause(); }
                                                if (typeof jwplayer !== 'undefined') {
                                                    var state = jwplayer().getState();
                                                    if (state === 'playing') jwplayer().pause(); else jwplayer().play();
                                                }
                                            } catch(e) {}
                                        })();
                                    """.trimIndent()

                                    KeyEvent.KEYCODE_DPAD_LEFT,
                                    KeyEvent.KEYCODE_MEDIA_REWIND -> """
                                        (function() {
                                            try {
                                                var v = document.querySelector('video');
                                                if (v) { v.currentTime = Math.max(0, v.currentTime - 10); }
                                                if (typeof jwplayer !== 'undefined') {
                                                    jwplayer().seek(Math.max(0, jwplayer().getPosition() - 10));
                                                }
                                            } catch(e) {}
                                        })();
                                    """.trimIndent()

                                    KeyEvent.KEYCODE_DPAD_RIGHT,
                                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> """
                                        (function() {
                                            try {
                                                var v = document.querySelector('video');
                                                if (v) { v.currentTime = Math.min(v.duration || 99999, v.currentTime + 10); }
                                                if (typeof jwplayer !== 'undefined') {
                                                    jwplayer().seek(jwplayer().getPosition() + 10);
                                                }
                                            } catch(e) {}
                                        })();
                                    """.trimIndent()

                                    KeyEvent.KEYCODE_MEDIA_PLAY -> """
                                        (function() {
                                            try {
                                                var v = document.querySelector('video');
                                                if (v) v.play();
                                                if (typeof jwplayer !== 'undefined') jwplayer().play();
                                            } catch(e) {}
                                        })();
                                    """.trimIndent()

                                    KeyEvent.KEYCODE_MEDIA_PAUSE -> """
                                        (function() {
                                            try {
                                                var v = document.querySelector('video');
                                                if (v) v.pause();
                                                if (typeof jwplayer !== 'undefined') jwplayer().pause();
                                            } catch(e) {}
                                        })();
                                    """.trimIndent()

                                    else -> null
                                }

                                if (tvJsControl != null) {
                                    evaluateJavascript(tvJsControl, null)
                                    true
                                } else {
                                    false
                                }
                            } else {
                                false
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean {
                                Log.w(TAG, "🚫 BLOCKED window.open() POPUP TAB")
                                return false
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                currentUrl = url ?: ""
                                Log.d(TAG, "🌐 WEBVIEW LOADING: $url")
                                Log.d("LK21_DWN_RECORDER", "🌐 [PAGE STARTED] $url")
                                if (url != null && (url.contains(config.videonodeHost) || url.contains("abyssplayer.com") || url.contains(config.downloadHost) || url.contains("dwn"))) {
                                    isPlayerReady = true
                                }

                                val preseedJs = """
                                    (function() {
                                        try {
                                            localStorage.setItem('adLastClicked', String(Date.now() + 315360000000));
                                        } catch(e) {}
                                        try {
                                            var s = document.createElement('style');
                                            s.id = 'bypass-ad-css';
                                            s.textContent = '#ad-link, .ad-overlay, #overlay, .message-box { display: none !important; opacity: 0 !important; visibility: hidden !important; pointer-events: none !important; }';
                                            (document.head || document.documentElement).appendChild(s);
                                        } catch(e) {}
                                        try {
                                            var kill = function() {
                                                var el = document.getElementById('ad-link');
                                                if (el) el.remove();
                                                var overlays = document.querySelectorAll('a#ad-link, #overlay, .ad-overlay');
                                                overlays.forEach(function(o) { o.remove(); });
                                            };
                                            kill();
                                            if (window.MutationObserver) {
                                                new MutationObserver(kill).observe(document.documentElement, { childList: true, subtree: true });
                                            }
                                        } catch(e) {}
                                    })();
                                """.trimIndent()
                                view?.evaluateJavascript(preseedJs, null)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                currentUrl = url ?: ""
                                Log.d(TAG, "✅ WEBVIEW LOADED: $url")
                                Log.d("LK21_DWN_RECORDER", "✅ [PAGE FINISHED] $url")

                                val clickBridgeScript = """
                                    (function() {
                                        if (window.hasClickBridge) return;
                                        window.hasClickBridge = true;
                                        document.addEventListener('click', function(e) {
                                            if (window.AndroidBridge && typeof window.AndroidBridge.onVideoClicked === 'function') {
                                                window.AndroidBridge.onVideoClicked();
                                            }
                                        }, true);
                                    })();
                                """.trimIndent()
                                view?.evaluateJavascript(clickBridgeScript, null)

                                val tvKeyHandlerJs = """
                                    (function() {
                                        if (window.hasTvKeyHandler) return;
                                        window.hasTvKeyHandler = true;

                                        document.addEventListener('keydown', function(e) {
                                            var key = e.key || e.keyCode;
                                            var video = document.querySelector('video');
                                            var hasJw = typeof jwplayer !== 'undefined';

                                            if (key === 'Enter' || key === ' ' || key === 13 || key === 32) {
                                                if (video) { video.paused ? video.play() : video.pause(); }
                                                if (hasJw) { var s = jwplayer().getState(); if (s === 'playing') jwplayer().pause(); else jwplayer().play(); }
                                            } else if (key === 'ArrowLeft' || key === 37) {
                                                if (video) { video.currentTime = Math.max(0, video.currentTime - 10); }
                                                if (hasJw) { jwplayer().seek(Math.max(0, jwplayer().getPosition() - 10)); }
                                            } else if (key === 'ArrowRight' || key === 39) {
                                                if (video) { video.currentTime = Math.min(video.duration || 99999, video.currentTime + 10); }
                                                if (hasJw) { jwplayer().seek(jwplayer().getPosition() + 10); }
                                            }
                                        }, true);
                                    })();
                                """.trimIndent()
                                view?.evaluateJavascript(tvKeyHandlerJs, null)

                                if (url != null && url.contains("?s=")) {
                                    val searchKey = movieSlug.take(12)
                                    val autoClickJs = """
                                        (function() {
                                            var exactMatch = document.querySelector("#content article a[href*='" + '$searchKey' + "'], .grid-archive article a[href*='" + '$searchKey' + "'], #main article a[href*='" + '$searchKey' + "'], a[href*='" + '$searchKey' + "']");
                                            if (exactMatch) { exactMatch.click(); }
                                            else {
                                                var first = document.querySelector('#content article a, .grid-archive article a, #main article a');
                                                if (first) { first.click(); }
                                            }
                                        })();
                                    """.trimIndent()
                                    view?.evaluateJavascript(autoClickJs, null)
                                } else if (url != null && url.contains(try { Uri.parse(config.lk21BaseUrl).host ?: "mamamas.xyz" } catch (e: Exception) { "mamamas.xyz" }) && !url.contains("?s=")) {
                                    if (movie.isSeries) {
                                        val selectEpisodeJs = """
                                            (function() {
                                                var targetSeason = ${movie.targetSeason};
                                                var targetEpisode = ${movie.targetEpisode};
                                                console.log('🎬 AUTO-SELECTING Season ' + targetSeason + ' Episode ' + targetEpisode);
                                                
                                                var seasonTabs = document.querySelectorAll('.season-toggle, .seasons-list li, .season-item, [data-season]');
                                                seasonTabs.forEach(function(tab) {
                                                    if (tab.innerText && tab.innerText.includes(targetSeason)) {
                                                        tab.click();
                                                    }
                                                });

                                                setTimeout(function() {
                                                    var epLinks = document.querySelectorAll('.episodelist a, .episode-item, .episodelist li, .list-eps a, a[href*="episode"]');
                                                    epLinks.forEach(function(el) {
                                                        var text = el.innerText.trim();
                                                        if (text === String(targetEpisode) || text.includes('E' + targetEpisode) || text.includes('Episode ' + targetEpisode)) {
                                                            el.click();
                                                        }
                                                    });
                                                }, 400);
                                            })();
                                        """.trimIndent()
                                        view?.evaluateJavascript(selectEpisodeJs, null)
                                    }

                                    val iframePollingJs = """
                                        (function() {
                                            if (window.navigatedToPlayer) return;
                                            var interval = setInterval(function() {
                                                var iframes = document.querySelectorAll('iframe[src]');
                                                var foundSrc = '';
                                                for (var i = 0; i < iframes.length; i++) {
                                                    var src = iframes[i].src || '';
                                                    if (src && !src.includes('ads') && !src.includes('youtube') && !src.includes('youtu.be') && !src.includes('facebook')) {
                                                        foundSrc = src;
                                                        break;
                                                    }
                                                }
                                                var activeBtn = document.querySelector('#player-list a.active, #player-list a');
                                                var chosen = foundSrc || (activeBtn ? activeBtn.href : '');
                                                if (chosen && chosen.startsWith('http')) {
                                                    window.navigatedToPlayer = true;
                                                    clearInterval(interval);
                                                    console.log('🔥 FOUND PLAYER IFRAME: ' + chosen);
                                                    window.location.href = chosen;
                                                }
                                            }, 300);
                                            setTimeout(function() { clearInterval(interval); }, 8000);
                                        })();
                                    """.trimIndent()
                                    view?.evaluateJavascript(iframePollingJs, null)
                                } else if (url != null && (url.contains(config.videonodeHost) || url.contains("abyssplayer.com"))) {
                                    isPlayerReady = true
                                    view?.postDelayed({ simulateCenterClick(view) }, 800L)
                                    view?.postDelayed({ simulateCenterClick(view) }, 1600L)

                                    val removeVideonodeAdLinkJs = """
                                        (function() {
                                            var clickAndRemove = function(selector) {
                                                var els = document.querySelectorAll(selector);
                                                els.forEach(function(el) {
                                                    try { if (typeof el.click === 'function') el.click(); } catch(e) {}
                                                    try { el.remove(); } catch(e) {}
                                                });
                                            };

                                            clickAndRemove('a#ad-link, #ad-link, .ad-overlay, #overlay, .message-box, a[href*="forward"]');

                                            var bodyText = document.body ? document.body.innerText.toLowerCase() : '';
                                            if (bodyText.includes('404') || bodyText.includes('not found') || bodyText.includes('could not be found')) {
                                                console.log('🔥 404 NOT FOUND DETECTED IN DOM!');
                                                if (window.location.href.includes('/cast/')) {
                                                    window.location.href = window.location.href.replace('/cast/', '/hydrax/');
                                                    return;
                                                }
                                            }

                                            var autoPlayInterval = setInterval(function() {
                                                try {
                                                    clickAndRemove('a#ad-link, #ad-link, .ad-overlay, #overlay, .message-box');

                                                    var playBtns = document.querySelectorAll('.jw-display-icon-container, .vjs-big-play-button, #play, .play-button, .play-btn, .playicon, .jw-icon-display, svg, div[class*="play"], button[class*="play"]');
                                                    playBtns.forEach(function(btn) {
                                                        try { if (typeof btn.click === 'function') btn.click(); } catch(e) {}
                                                    });

                                                    var video = document.querySelector('video');
                                                    if (video && video.paused) {
                                                        video.muted = false;
                                                        var p = video.play();
                                                        if (p !== undefined) {
                                                            p.catch(function() {
                                                                video.muted = true;
                                                                video.play();
                                                            });
                                                        }
                                                    }

                                                    if (typeof jwplayer !== 'undefined') {
                                                        var jState = jwplayer().getState();
                                                        if (jState !== 'playing' && jState !== 'buffering') {
                                                            jwplayer().play();
                                                        }
                                                    }
                                                } catch(e) {}
                                            }, 300);

                                            setTimeout(function() { clearInterval(autoPlayInterval); }, 10000);

                                            if (!window.jwErrorHandled) {
                                                var interval = setInterval(function() {
                                                    if (typeof jwplayer !== 'undefined' && typeof jwplayer().onError === 'function') {
                                                        window.jwErrorHandled = true;
                                                        clearInterval(interval);
                                                        jwplayer().onError(function(e) {
                                                            console.log('🔥 JW PLAYER ERROR DETECTED: ' + JSON.stringify(e));
                                                            if (e && (e.code === 102630 || e.code === 224003 || e.code === 232011)) {
                                                                if (window.location.href.includes('/cast/')) {
                                                                    window.location.href = window.location.href.replace('/cast/', '/hydrax/');
                                                                }
                                                            }
                                                        });
                                                    }
                                                }, 400);
                                                setTimeout(function() { clearInterval(interval); }, 8000);
                                            }
                                        })();
                                    """.trimIndent()
                                    view?.evaluateJavascript(removeVideonodeAdLinkJs, null)
                                } else if (url != null && url.contains("abyssplayer.com")) {
                                    isPlayerReady = true
                                    val removeAbyssAdsJs = """
                                        (function() {
                                            var adLink = document.getElementById('ad-link');
                                            if (adLink) { adLink.remove(); }
                                            var overlays = document.querySelectorAll('a#ad-link, #overlay, .ad-overlay');
                                            overlays.forEach(function(el) { el.remove(); });
                                        })();
                                    """.trimIndent()
                                    view?.evaluateJavascript(removeAbyssAdsJs, null)
                                } else if (url != null && (url.contains(config.downloadHost) || url.contains("dwn"))) {
                                    isPlayerReady = true
                                    val cleanDwnPageJs = """
                                        (function() {
                                            var style = document.createElement('style');
                                            style.innerHTML = 'header, footer, nav, .logo, .footer, .header, .side-widget { display: none !important; } body, html { background-color: #000000 !important; display: flex !important; justify-content: center !important; align-items: center !important; min-height: 100vh !important; margin: 0 !important; padding: 16px !important; }';
                                            document.head.appendChild(style);
                                        })();
                                    """.trimIndent()
                                    view?.evaluateJavascript(cleanDwnPageJs, null)
                                }

                                val streamSnifferScript = """
                                    (function() {
                                        if (window.hasStreamSniffer) return;
                                        window.hasStreamSniffer = true;

                                        var loggedUrls = new Set();
                                        function notifyStream(url, type) {
                                            if (!url || typeof url !== 'string') return;
                                            if (url.startsWith('blob:') || url.startsWith('data:')) return;
                                            var lower = url.toLowerCase();
                                            var isStream = lower.includes('.mp4') || lower.includes('.m3u8') || lower.includes('.mpd') ||
                                                           lower.includes('.webm') || lower.includes('.m4s') || lower.includes('googlevideo.com') ||
                                                           lower.includes('sprintcdn') || lower.includes('iamcdn.net');
                                            if (isStream && !loggedUrls.has(url)) {
                                                loggedUrls.add(url);
                                                console.log('🎯 JS SNIFFER FOUND STREAM (' + type + '): ' + url);
                                                if (window.AndroidBridge && typeof window.AndroidBridge.onStreamDetected === 'function') {
                                                    window.AndroidBridge.onStreamDetected(url, type);
                                                }
                                            }
                                        }

                                        function notifyPayload(url, body) {
                                            if (!url || typeof url !== 'string') return;
                                            if (url.includes('/api/videos/')) {
                                                if (window.AndroidBridge && typeof window.AndroidBridge.onJsPayloadIntercepted === 'function') {
                                                    window.AndroidBridge.onJsPayloadIntercepted(url, typeof body === 'string' ? body : JSON.stringify(body || {}));
                                                }
                                            }
                                        }

                                        function notifyApiResponse(url, status, text) {
                                            if (!url || typeof url !== 'string') return;
                                            if (url.includes('/api/videos/')) {
                                                if (window.AndroidBridge && typeof window.AndroidBridge.onApiResponseIntercepted === 'function') {
                                                    window.AndroidBridge.onApiResponseIntercepted(url, status || 200, text || '');
                                                }
                                            }
                                        }

                                        try {
                                            var origOpen = XMLHttpRequest.prototype.open;
                                            var origSend = XMLHttpRequest.prototype.send;

                                            XMLHttpRequest.prototype.open = function(method, url) {
                                                this._sniffUrl = url;
                                                notifyStream(url, 'XHR');
                                                return origOpen.apply(this, arguments);
                                            };

                                            XMLHttpRequest.prototype.send = function(body) {
                                                var self = this;
                                                var url = self._sniffUrl || '';
                                                if (url) {
                                                    notifyPayload(url, body);
                                                    self.addEventListener('load', function() {
                                                        try {
                                                            notifyApiResponse(url, self.status, self.responseText);
                                                        } catch(e) {}
                                                    });
                                                }
                                                return origSend.apply(this, arguments);
                                            };
                                        } catch(e) {}

                                        try {
                                            var origFetch = window.fetch;
                                            window.fetch = function(input, init) {
                                                var url = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
                                                notifyStream(url, 'FETCH');
                                                if (init && init.body) {
                                                    notifyPayload(url, init.body);
                                                }
                                                var resPromise = origFetch.apply(this, arguments);
                                                resPromise.then(function(res) {
                                                    try {
                                                        var clone = res.clone();
                                                        clone.text().then(function(text) {
                                                            notifyApiResponse(url, res.status, text);
                                                        }).catch(function(){});
                                                    } catch(e) {}
                                                }).catch(function(){});
                                                return resPromise;
                                            };
                                        } catch(e) {}

                                        function inspectVideoElements() {
                                            try {
                                                var videos = document.querySelectorAll('video');
                                                videos.forEach(function(v) {
                                                    var src = v.currentSrc || v.src;
                                                    if (src) {
                                                        var isBlob = src.startsWith('blob:') || src.startsWith('data:');
                                                        if (window.AndroidBridge && typeof window.AndroidBridge.onHtml5VideoDetected === 'function') {
                                                            window.AndroidBridge.onHtml5VideoDetected(src, isBlob);
                                                        }
                                                        if (!isBlob) notifyStream(src, 'HTML5-VIDEO-ELEMENT');
                                                    }
                                                    var sources = v.querySelectorAll('source');
                                                    sources.forEach(function(s) {
                                                        if (s.src) {
                                                            var isBlob = s.src.startsWith('blob:') || s.src.startsWith('data:');
                                                            if (window.AndroidBridge && typeof window.AndroidBridge.onHtml5VideoDetected === 'function') {
                                                                window.AndroidBridge.onHtml5VideoDetected(s.src, isBlob);
                                                            }
                                                            if (!isBlob) notifyStream(s.src, 'HTML5-SOURCE-TAG');
                                                        }
                                                    });
                                                });

                                                if (typeof jwplayer !== 'undefined') {
                                                    try {
                                                        var item = jwplayer().getPlaylistItem();
                                                        if (item && item.file) {
                                                            var isBlob = item.file.startsWith('blob:');
                                                            if (window.AndroidBridge && typeof window.AndroidBridge.onHtml5VideoDetected === 'function') {
                                                                window.AndroidBridge.onHtml5VideoDetected(item.file, isBlob);
                                                            }
                                                            if (!isBlob) notifyStream(item.file, 'JWPLAYER-FILE');
                                                        }
                                                        if (item && item.sources) {
                                                            item.sources.forEach(function(srcObj) {
                                                                if (srcObj.file) {
                                                                    var isBlob = srcObj.file.startsWith('blob:');
                                                                    if (window.AndroidBridge && typeof window.AndroidBridge.onHtml5VideoDetected === 'function') {
                                                                        window.AndroidBridge.onHtml5VideoDetected(srcObj.file, isBlob);
                                                                    }
                                                                    if (!isBlob) notifyStream(srcObj.file, 'JWPLAYER-SOURCE');
                                                                }
                                                            });
                                                        }
                                                    } catch(e) {}
                                                }
                                            } catch(e) {}
                                        }

                                        document.addEventListener('play', inspectVideoElements, true);
                                        document.addEventListener('playing', inspectVideoElements, true);
                                        document.addEventListener('loadedmetadata', inspectVideoElements, true);
                                        document.addEventListener('canplay', inspectVideoElements, true);

                                        setInterval(inspectVideoElements, 1000);
                                    })();
                                """.trimIndent()
                                view?.evaluateJavascript(streamSnifferScript, null)
                            }

                            override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                                super.onReceivedHttpError(view, request, errorResponse)
                                val statusCode = errorResponse?.statusCode ?: 0
                                val failingUrl = request?.url?.toString() ?: ""
                                if (request?.isForMainFrame == true && (statusCode == 404 || statusCode >= 500)) {
                                    Log.w(TAG, "⚠️ HTTP Error $statusCode on $failingUrl. Triggering automatic player fallback...")
                                    when {
                                        failingUrl.contains("/cast/") -> {
                                            val downloadId = failingUrl.substringAfter("/cast/").substringBefore("?").substringBefore("/")
                                            val fallbackUrl = "https://${config.videonodeHost}/mobile/hydrax/$downloadId"
                                            Log.d(TAG, "🔄 Fallback to HYDRAX server: $fallbackUrl")
                                            view?.loadUrl(fallbackUrl)
                                        }
                                        failingUrl.contains("/hydrax/") -> {
                                            val fallbackUrl = "${config.lk21BaseUrl}/${movie.id.removePrefix("/")}"
                                            Log.d(TAG, "🔄 Fallback to main detail page: $fallbackUrl")
                                            view?.loadUrl(fallbackUrl)
                                        }
                                    }
                                }
                            }

                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val destUrl = request?.url?.toString()?.lowercase() ?: ""
                                val lk21Host = try { Uri.parse(config.lk21BaseUrl).host ?: "mamamas.xyz" } catch (e: Exception) { "mamamas.xyz" }
                                val isAllowed = destUrl.contains(lk21Host) ||
                                        destUrl.contains(config.videonodeHost) ||
                                        destUrl.contains("mfw09.org") ||
                                        destUrl.contains("abyssplayer.com") ||
                                        destUrl.contains("owphbf24.com") ||
                                        destUrl.contains("r66nv9ed.com") ||
                                        destUrl.contains("sprintcdn") ||
                                        destUrl.contains("iamcdn.net") ||
                                        destUrl.contains("hydrax.net") ||
                                        destUrl.contains("nflxvideo.net") ||
                                        destUrl.contains("4.200.86.146") ||
                                        destUrl.contains(config.downloadHost)

                                if (!isAllowed) {
                                    Log.w(TAG, "🚫 BLOCKED EXTERNAL REDIRECT / POPUP TAB: $destUrl")
                                    return true
                                }
                                return false
                            }

                            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                                val originalUrl = request?.url?.toString() ?: ""
                                val lower = originalUrl.lowercase()

                                if (lower.contains("/api/videos/") && (lower.contains("/details") || lower.contains("/settings") || lower.contains("/challenge") || lower.contains("/attest") || lower.contains("/captcha") || lower.contains("/playback"))) {
                                    val stepName = originalUrl.substringAfter("/api/videos/").substringAfter("/")
                                    Log.d(TAG, "🔑 [TOKEN GENERATION STEP] API Step Called: $stepName")
                                }

                                if (StreamSnifferUtils.isVideoStreamUrl(originalUrl)) {
                                    Log.d(TAG, "🎯 [INTERCEPTED MEDIA STREAM] 🎬 Link Stream MP4/M3U8: $originalUrl")
                                    Log.d("LK21_STREAM_SNIFFER", "🎯 BERHASIL MENEMUKAN LINK STREAMING (Intercept): $originalUrl")
                                    handleStreamDetected(originalUrl)
                                }

                                val url = originalUrl.lowercase()
                                val lk21Host = try { Uri.parse(config.lk21BaseUrl).host ?: "mamamas.xyz" } catch (e: Exception) { "mamamas.xyz" }
                                val isTrusted = url.contains(lk21Host) ||
                                        url.contains(config.videonodeHost) ||
                                        url.contains(config.downloadHost) ||
                                        url.contains("iamcdn.net") ||
                                        url.contains("hydrax.net") ||
                                        url.contains("nflxvideo.net") ||
                                        url.contains("4.200.86.146") ||
                                        url.contains("google") ||
                                        url.contains("jsdelivr") ||
                                        url.contains("cloudflare") ||
                                        url.contains("assetsy.de") ||
                                        url.contains("wp-content") ||
                                        url.contains("wp-uploads") ||
                                        url.contains("fonts.gstatic.com") ||
                                        url.contains("fonts.googleapis.com") ||
                                        url.endsWith(".jpg") ||
                                        url.endsWith(".jpeg") ||
                                        url.endsWith(".png") ||
                                        url.endsWith(".webp") ||
                                        url.endsWith(".gif") ||
                                        url.endsWith(".svg") ||
                                        url.endsWith(".css") ||
                                        url.endsWith(".woff2") ||
                                        url.endsWith(".woff") ||
                                        url.endsWith(".ttf") ||
                                        StreamSnifferUtils.isVideoStreamUrl(originalUrl)

                                if (!isTrusted && (url.contains("ad") || url.contains("pop") || url.contains("tracker") || url.contains("analytic") || url.contains("banner") || url.contains("stat"))) {
                                    Log.d(TAG, "🚫 BLOCKED AD/TRACKER REQUEST: $url")
                                    return WebResourceResponse("text/plain", "UTF-8",
                                        ByteArrayInputStream(byteArrayOf())
                                    )
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun onLoadResource(view: WebView?, url: String?) {
                                super.onLoadResource(view, url)
                                if (url != null) {
                                    if (StreamSnifferUtils.isVideoStreamUrl(url)) {
                                        Log.d(TAG, "🎯 [RESOURCE STREAM LOADED] 🎬 Link Stream MP4/M3U8: $url")
                                        Log.d("LK21_STREAM_SNIFFER", "🎯 BERHASIL MENEMUKAN LINK STREAMING (Resource): $url")
                                        handleStreamDetected(url)
                                    }
                                    Log.d("LK21_DWN_RECORDER", "📹 [DWN RESOURCE RECORDED] $url")
                                }
                            }
                        }

                        if (isLocalFile) {
                            isPlayerReady = true
                            val cleanFilePath = if (movie.videoUrl.startsWith("file://")) movie.videoUrl else "file://${movie.videoUrl.ifBlank { movie.id }}"
                            val htmlVideoPlayer = """
                                <!DOCTYPE html>
                                <html>
                                <head>
                                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                                    <style>
                                        body, html { margin:0; padding:0; background-color:#000; width:100%; height:100%; display:flex; justify-content:center; align-items:center; }
                                        video { width:100%; height:100%; object-fit:contain; }
                                    </style>
                                </head>
                                <body>
                                    <video src="$cleanFilePath" controls autoplay webkit-playsinline playsinline></video>
                                </body>
                                </html>
                            """.trimIndent()
                            loadDataWithBaseURL(null, htmlVideoPlayer, "text/html", "UTF-8", null)
                        } else {
                            loadUrl(initialMamamasUrl)
                        }
                    }
                },
                update = { webView ->
                    webViewRef = webView
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isDownloadPage) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 60.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CardBackground),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(480.dp)
                ) {
                    webViewContent()
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(if (useNativePlayer && detectedStreamUrl != null) 0f else 1f)
                ) {
                    webViewContent()
                }

                if (useNativePlayer && detectedStreamUrl != null) {
                    NativeExoPlayerView(
                        streamUrl = detectedStreamUrl!!,
                        modifier = Modifier.fillMaxSize(),
                        onVideoClick = { showControls = !showControls },
                        onPlayerError = {
                            Log.w(TAG, "⚠️ ExoPlayer encountered playback error. Falling back to WebView player...")
                            useNativePlayer = false
                        }
                    )
                }
            }
        }

        // 2. Loading Overlay (Shown until player page is ready)
        if (!isPlayerReady) {
            LK21LoadingIndicator(
                message = "Menyiapkan pemutar untuk \"${movie.title}\"..."
            )
        }
    }
}
