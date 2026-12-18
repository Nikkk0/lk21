package com.az.lk21.data

import android.R
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.az.lk21.model.Movie
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DownloadService : Service() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("WakelockTimeout")
    override fun onCreate() {
        super.onCreate()
        try {
            val powerManager = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LayarKita:DownloadWakeLock")
            wakeLock?.acquire(4 * 60 * 60 * 1000L)

            val wifiManager = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            wifiLock = wifiManager.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "LayarKita:DownloadWifiLock")
            wifiLock?.acquire()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val movieId = intent?.getStringExtra("movieId") ?: ""
        val movieTitle = intent?.getStringExtra("movieTitle") ?: "Film LK21"
        val downloadUrl = intent?.getStringExtra("downloadUrl") ?: ""

        if (downloadUrl.isNotBlank()) {
            val taskId = movieId.ifBlank { downloadUrl }
            val notificationId = taskId.hashCode()
            val notification = createNotification(this, movieTitle, 0)
            startForeground(notificationId, notification)

            serviceScope.launch {
                val movie = Movie(
                    id = movieId,
                    title = movieTitle,
                    description = "",
                    posterUrl = "",
                    bannerUrl = "",
                    videoUrl = "",
                    rating = 8.5,
                    releaseYear = 2026,
                    duration = "2j 00m",
                    genres = listOf("Film")
                )
                InAppDownloader.startDownload(this@DownloadService, movie, downloadUrl)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(true)
                }
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
            if (wifiLock?.isHeld == true) wifiLock?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        serviceJob.cancel()
    }

    companion object {
        private const val CHANNEL_ID = "LK21_SERVICE_DOWNLOAD_CHANNEL"

        fun start(context: Context, movieId: String, movieTitle: String, downloadUrl: String) {
            val intent = Intent(context, DownloadService::class.java).apply {
                putExtra("movieId", movieId)
                putExtra("movieTitle", movieTitle)
                putExtra("downloadUrl", downloadUrl)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        private fun createNotification(context: Context, title: String, progress: Int): Notification {
            val notificationManager = context.getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "LayarKita Downloader Service",
                    NotificationManager.IMPORTANCE_LOW
                )
                notificationManager.createNotificationChannel(channel)
            }

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.stat_sys_download)
                .setContentTitle("LayarKita: $title")
                .setContentText("Mengunduh film di latar belakang...")
                .setOngoing(true)
                .setProgress(100, progress, false)
                .build()
        }
    }
}
