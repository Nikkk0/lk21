package com.az.lk21.data

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.util.Log
import com.az.lk21.model.Movie
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

enum class DownloadStatus {
    DOWNLOADING,
    COMPLETED,
    PAUSED,
    FAILED,
    UNKNOWN
}

data class DownloadedItem(
    val downloadId: Long,
    val title: String,
    val fileName: String,
    val progress: Int,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val status: DownloadStatus,
    val localUri: Uri?
)

object AppDownloadManager {

    private const val TAG = "LK21_APP_DWN"

    fun startDownload(context: Context, movie: Movie, downloadUrl: String): Long {
        val cleanTitle = movie.title.replace("[^a-zA-Z0-9\\s]".toRegex(), "").trim()
        val fileName = if (cleanTitle.isNotBlank()) "$cleanTitle.mp4" else "Movie_${System.currentTimeMillis()}.mp4"

        val request = DownloadManager.Request(Uri.parse(downloadUrl)).apply {
            setTitle(movie.title)
            setDescription("Mengunduh ke dalam penyimpanan aplikasi...")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            // Save to Public Movies/LayarKita Directory
            setDestinationInExternalPublicDir(Environment.DIRECTORY_MOVIES, "LayarKita/$fileName")
            addRequestHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 8) Chrome/122.0.0.0 Mobile Safari/537.36")
        }

        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = dm.enqueue(request)
        Log.d(TAG, "🚀 Enqueued download for '${movie.title}' with ID $id into app directory")
        return id
    }

    fun observeDownloads(context: Context): Flow<List<DownloadedItem>> = flow {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

        while (true) {
            val query = DownloadManager.Query()
            val cursor: Cursor? = dm.query(query)
            val items = mutableListOf<DownloadedItem>()

            if (cursor != null) {
                val idIdx = cursor.getColumnIndex(DownloadManager.COLUMN_ID)
                val titleIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TITLE)
                val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val bytesSoFarIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val totalBytesIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                val localUriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)

                while (cursor.moveToNext()) {
                    val id = if (idIdx != -1) cursor.getLong(idIdx) else -1L
                    val title = if (titleIdx != -1) cursor.getString(titleIdx) ?: "Film LK21" else "Film LK21"
                    val rawStatus = if (statusIdx != -1) cursor.getInt(statusIdx) else -1
                    val bytesSoFar = if (bytesSoFarIdx != -1) cursor.getLong(bytesSoFarIdx) else 0L
                    val totalBytes = if (totalBytesIdx != -1) cursor.getLong(totalBytesIdx) else 0L
                    val localUriStr = if (localUriIdx != -1) cursor.getString(localUriIdx) else null

                    val status = when (rawStatus) {
                        DownloadManager.STATUS_RUNNING -> DownloadStatus.DOWNLOADING
                        DownloadManager.STATUS_SUCCESSFUL -> DownloadStatus.COMPLETED
                        DownloadManager.STATUS_PAUSED -> DownloadStatus.PAUSED
                        DownloadManager.STATUS_FAILED -> DownloadStatus.FAILED
                        else -> DownloadStatus.UNKNOWN
                    }

                    val progress = if (totalBytes > 0) ((bytesSoFar * 100) / totalBytes).toInt() else 0
                    val localUri = if (!localUriStr.isNullOrBlank()) Uri.parse(localUriStr) else null

                    items.add(
                        DownloadedItem(
                            downloadId = id,
                            title = title,
                            fileName = "$title.mp4",
                            progress = progress,
                            bytesDownloaded = bytesSoFar,
                            totalBytes = totalBytes,
                            status = status,
                            localUri = localUri
                        )
                    )
                }
                cursor.close()
            }

            emit(items)
            delay(1000) // Refresh progress every 1 second
        }
    }

    fun cancelDownload(context: Context, downloadId: Long) {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.remove(downloadId)
        Log.d(TAG, "🗑️ Removed download ID $downloadId")
    }
}
