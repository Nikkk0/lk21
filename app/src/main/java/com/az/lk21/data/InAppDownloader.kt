package com.az.lk21.data

import android.R
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.util.Log
import androidx.core.app.NotificationCompat
import com.az.lk21.model.Movie
import com.az.lk21.data.api.ApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class InAppStatus {
    DOWNLOADING,
    COMPLETED,
    CANCELLED,
    FAILED
}

data class InAppTask(
    val id: String,
    val title: String,
    val file: File,
    val downloadUrl: String = "",
    var progress: Int = 0,
    var downloadedBytes: Long = 0L,
    var totalBytes: Long = 0L,
    var status: InAppStatus = InAppStatus.DOWNLOADING
)

object InAppDownloader {

    private const val TAG = "LK21_INAPP_DWN"
    private const val CHANNEL_ID = "LK21_INAPP_DOWNLOAD_CHANNEL"
    private val activeTasks = ConcurrentHashMap<String, InAppTask>()

    private val _tasksFlow = MutableStateFlow<List<InAppTask>>(emptyList())
    val tasksFlow: StateFlow<List<InAppTask>> = _tasksFlow.asStateFlow()

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(0, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .build()

    suspend fun startDownload(context: Context, movie: Movie, downloadUrl: String) = withContext(Dispatchers.IO) {
        val cleanTitle = movie.title.replace("[^a-zA-Z0-9\\s]".toRegex(), "").trim()
        val fileName = if (cleanTitle.isNotBlank()) "$cleanTitle.mp4" else "Movie_${System.currentTimeMillis()}.mp4"
        val publicMoviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        val destDir = File(publicMoviesDir, "LayarKita").apply { if (!exists()) mkdirs() }
        val destFile = File(destDir, fileName)

        val taskId = movie.id.ifBlank { fileName }

        val task = InAppTask(
            id = taskId,
            title = movie.title,
            file = destFile,
            downloadUrl = downloadUrl,
            progress = 0,
            status = InAppStatus.DOWNLOADING
        )

        activeTasks[taskId] = task
        updateFlow()
        updateNotification(context, task)

        var retryCount = 0
        val maxRetries = 10

        while (retryCount < maxRetries && task.status == InAppStatus.DOWNLOADING) {
            val existingBytes = if (destFile.exists()) destFile.length() else 0L

            Log.d(TAG, "=========================================================")
            Log.d(TAG, "🚀 IN-APP DOWNLOAD [Attempt ${retryCount + 1}/$maxRetries] FOR: '${movie.title}'")
            Log.d(TAG, "📁 FILE: ${destFile.absolutePath} (Existing: $existingBytes bytes)")
            Log.d(TAG, "=========================================================")

            try {
                val requestBuilder = Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 8) Chrome/122.0.0.0 Mobile Safari/537.36")
                    .header("Referer", "https://${ApiService.current().downloadHost}/")
                    .header("Connection", "keep-alive")

                if (existingBytes > 0) {
                    requestBuilder.header("Range", "bytes=$existingBytes-")
                    Log.d(TAG, "🔄 RESUMING FROM BYTE: $existingBytes")
                }

                val response = client.newCall(requestBuilder.build()).execute()

                Log.d(TAG, "📡 HTTP RESPONSE CODE: ${response.code} ${response.message}")
                Log.d(TAG, "📋 CONTENT-TYPE     : ${response.body?.contentType()}")
                Log.d(TAG, "📏 CONTENT-LENGTH   : ${response.body?.contentLength()} bytes")

                if (!response.isSuccessful && response.code != 206) {
                    Log.e(TAG, "❌ HTTP DOWNLOAD FAILED WITH CODE ${response.code}: ${response.message}")
                    if (response.code == 404 || response.code == 416) {
                        if (existingBytes > 0) {
                            task.status = InAppStatus.COMPLETED
                            task.progress = 100
                            updateFlow()
                            updateNotification(context, task)
                            return@withContext
                        }
                    }
                    retryCount++
                    delay(2000)
                    continue
                }

                val body = response.body
                if (body == null) {
                    retryCount++
                    delay(2000)
                    continue
                }

                val contentLength = body.contentLength()
                val totalBytes = if (response.code == 206) contentLength + existingBytes else if (contentLength > 0) contentLength else 0L
                if (totalBytes > 0) task.totalBytes = totalBytes

                val inputStream: InputStream = body.byteStream()
                val appendMode = (response.code == 206 && existingBytes > 0)
                val outputStream = FileOutputStream(destFile, appendMode)

                val buffer = ByteArray(32 * 1024)
                var bytesRead: Int
                var totalDownloaded = if (appendMode) existingBytes else 0L
                var lastNotifyTime = 0L
                var lastLogTime = 0L

                try {
                    while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                        if (task.status == InAppStatus.CANCELLED) {
                            Log.w(TAG, "⚠️ DOWNLOAD CANCELLED BY USER: '${movie.title}'")
                            outputStream.close()
                            inputStream.close()
                            activeTasks.remove(taskId)
                            updateFlow()
                            cancelNotification(context, taskId)
                            return@withContext
                        }

                        outputStream.write(buffer, 0, bytesRead)
                        totalDownloaded += bytesRead
                        task.downloadedBytes = totalDownloaded
                        task.progress = if (task.totalBytes > 0) ((totalDownloaded * 100) / task.totalBytes).toInt() else 0
                        updateFlow()

                        val now = System.currentTimeMillis()
                        if (now - lastLogTime > 2000) {
                            lastLogTime = now
                            Log.d(TAG, "📊 PROGRESS [${task.progress}%]: $totalDownloaded / ${task.totalBytes} bytes")
                        }

                        if (now - lastNotifyTime > 1000) {
                            lastNotifyTime = now
                            updateNotification(context, task)
                        }
                    }

                    outputStream.flush()
                    outputStream.close()
                    inputStream.close()

                    task.status = InAppStatus.COMPLETED
                    task.progress = 100
                    updateFlow()
                    updateNotification(context, task)
                    Log.d(TAG, "=========================================================")
                    Log.d(TAG, "✅ DOWNLOAD COMPLETED SUCCESSFULLY FOR '${movie.title}'")
                    Log.d(TAG, "📁 SAVED AT: ${destFile.absolutePath} (${destFile.length()} bytes)")
                    Log.d(TAG, "=========================================================")
                    return@withContext

                } catch (e: Exception) {
                    try { outputStream.flush(); outputStream.close() } catch (ex: Exception) {}
                    try { inputStream.close() } catch (ex: Exception) {}
                    Log.w(TAG, "⚠️ STREAM READ INTERRUPTED: ${e.javaClass.simpleName} - ${e.localizedMessage}. Will retry with Range...")
                    retryCount++
                    delay(1500)
                }

            } catch (e: Exception) {
                Log.w(TAG, "⚠️ CONNECTION EXCEPTION: ${e.javaClass.simpleName} - ${e.localizedMessage}. Retrying...")
                retryCount++
                delay(2000)
            }
        }

        if (task.status != InAppStatus.COMPLETED) {
            task.status = InAppStatus.FAILED
            updateFlow()
            updateNotification(context, task)
        }
    }

    fun cancelDownload(taskId: String) {
        val task = activeTasks[taskId]
        if (task != null) {
            task.status = InAppStatus.CANCELLED
            activeTasks.remove(taskId)
            updateFlow()
        }
    }

    fun scanSavedFiles(context: Context): List<InAppTask> {
        val publicMoviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        val layarkitaDir = File(publicMoviesDir, "LayarKita")
        if (!layarkitaDir.exists() || !layarkitaDir.isDirectory) return emptyList()

        val files = layarkitaDir.listFiles { file -> file.isFile && file.extension.equals("mp4", ignoreCase = true) } ?: return emptyList()

        return files.map { file ->
            val cleanTitle = file.nameWithoutExtension.replace("_", " ")
            InAppTask(
                id = file.absolutePath,
                title = cleanTitle,
                file = file,
                progress = 100,
                downloadedBytes = file.length(),
                totalBytes = file.length(),
                status = InAppStatus.COMPLETED
            )
        }
    }

    fun retryDownload(context: Context, taskId: String) {
        val task = activeTasks[taskId]
        if (task != null && task.downloadUrl.isNotBlank()) {
            DownloadService.start(context, task.id, task.title, task.downloadUrl)
        }
    }

    private fun updateFlow() {
        _tasksFlow.value = activeTasks.values.toList()
    }

    @SuppressLint("MissingPermission")
    private fun updateNotification(context: Context, task: InAppTask) {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Unduhan LayarKita",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Notifikasi progres pengunduhan film LayarKita"
                }
                notificationManager.createNotificationChannel(channel)
            }

            val isCompleted = task.status == InAppStatus.COMPLETED
            val isFailed = task.status == InAppStatus.FAILED

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(if (isCompleted) R.drawable.stat_sys_download_done else R.drawable.stat_sys_download)
                .setContentTitle("LayarKita: ${task.title}")
                .setOngoing(!isCompleted && !isFailed)
                .setAutoCancel(true)

            when {
                isCompleted -> {
                    builder.setContentText("Unduhan Selesai • Siap Ditonton Offline")
                        .setProgress(0, 0, false)
                }
                isFailed -> {
                    builder.setContentText("Pengunduhan gagal • Coba lagi")
                        .setProgress(0, 0, false)
                }
                else -> {
                    builder.setContentText("Mengunduh... ${task.progress}%")
                        .setProgress(100, task.progress, false)
                }
            }

            notificationManager.notify(task.id.hashCode(), builder.build())
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun cancelNotification(context: Context, taskId: String) {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(taskId.hashCode())
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
