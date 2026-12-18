package com.az.lk21

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.az.lk21.data.AuthManager
import com.az.lk21.data.WatchedHistoryManager
import com.az.lk21.data.WatchlistManager
import com.az.lk21.data.api.ApiService
import com.az.lk21.navigation.AppNavigation
import com.az.lk21.ui.theme.Lk21Theme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 🧹 Clear WebView cache & storage on cold start
        clearWebViewData()

        // Initialize Managers
        WatchedHistoryManager.init(applicationContext)
        WatchlistManager.init(applicationContext)
        ApiService.init(applicationContext)
        ApiService.fetchAndListenConfig()
        AuthManager.init(applicationContext)

        // Request Notification Permission for Android 13+ (API 33+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        setContent {
            Lk21Theme {
                AppNavigation(modifier = Modifier.fillMaxSize())
            }
        }
    }

    private fun clearWebViewData() {
        try {
            val dummyWebView = WebView(applicationContext)
            dummyWebView.clearCache(true)
            dummyWebView.destroy()
            WebStorage.getInstance().deleteAllData()
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
