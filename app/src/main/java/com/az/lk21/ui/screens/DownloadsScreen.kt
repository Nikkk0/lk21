package com.az.lk21.ui.screens

import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.az.lk21.data.AppDownloadManager
import com.az.lk21.data.DownloadStatus
import com.az.lk21.data.DownloadedItem
import com.az.lk21.data.InAppDownloader
import com.az.lk21.data.InAppStatus
import com.az.lk21.data.InAppTask
import com.az.lk21.model.Movie
import com.az.lk21.ui.theme.CardBackground
import com.az.lk21.ui.theme.NetflixRed
import com.az.lk21.ui.theme.PureBlack
import com.az.lk21.ui.theme.TextGray
import com.az.lk21.ui.theme.TextWhite

@Composable
fun DownloadsScreen(
    onPlayOffline: (Movie) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val inAppTasks by InAppDownloader.tasksFlow.collectAsState()
    val downloadsFlow = remember(context) { AppDownloadManager.observeDownloads(context) }
    val downloads by downloadsFlow.collectAsState(initial = emptyList())

    val scannedSavedFiles = remember(downloads, inAppTasks) { InAppDownloader.scanSavedFiles(context) }

    val activeInApp = inAppTasks.filter { it.status == InAppStatus.DOWNLOADING }
    val activeDownloads = downloads.filter { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.PAUSED }
    val completedInApp = (inAppTasks.filter { it.status == InAppStatus.COMPLETED } + scannedSavedFiles).distinctBy { it.file.absolutePath }
    val completedDownloads = downloads.filter { it.status == DownloadStatus.COMPLETED }
    val hasDownloads = activeInApp.isNotEmpty() || activeDownloads.isNotEmpty() || completedInApp.isNotEmpty() || completedDownloads.isNotEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PureBlack)
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        Text(
            text = "Daftar Unduhan",
            color = TextWhite,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        if (!hasDownloads) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.FileDownload,
                        contentDescription = "Empty",
                        tint = TextGray,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Belum Ada Film yang Diunduh",
                        color = TextWhite,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Film yang Anda unduh untuk ditonton offline akan muncul di sini.",
                        color = TextGray,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (activeInApp.isNotEmpty() || activeDownloads.isNotEmpty()) {
                    item {
                        Text(
                            text = "Sedang Mengunduh (${activeInApp.size + activeDownloads.size})",
                            color = NetflixRed,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    items(
                        items = activeInApp,
                        key = { "inapp_${it.id}" }
                    ) { task ->
                        InAppActiveCard(
                            task = task,
                            onCancel = { InAppDownloader.cancelDownload(task.id) }
                        )
                    }

                    items(
                        items = activeDownloads,
                        key = { it.downloadId }
                    ) { item ->
                        ActiveDownloadCard(
                            item = item,
                            onCancel = { AppDownloadManager.cancelDownload(context, item.downloadId) }
                        )
                    }
                }

                if (completedInApp.isNotEmpty() || completedDownloads.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Film Tersimpan / Offline (${completedInApp.size + completedDownloads.size})",
                            color = TextWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    items(
                        items = completedInApp,
                        key = { "inapp_comp_${it.id}" }
                    ) { task ->
                        CompletedDownloadCard(
                            item = DownloadedItem(
                                downloadId = task.id.hashCode().toLong(),
                                title = task.title,
                                fileName = task.file.name,
                                progress = 100,
                                bytesDownloaded = task.totalBytes,
                                totalBytes = task.totalBytes,
                                status = DownloadStatus.COMPLETED,
                                localUri = Uri.fromFile(task.file)
                            ),
                            onPlay = {
                                val offlineMovie = Movie(
                                    id = task.file.absolutePath,
                                    title = task.title,
                                    description = "Film tersimpan offline di HP.",
                                    posterUrl = "",
                                    bannerUrl = "",
                                    videoUrl = task.file.absolutePath,
                                    rating = 9.0,
                                    releaseYear = 2026,
                                    duration = "Offline",
                                    genres = listOf("Offline")
                                )
                                onPlayOffline(offlineMovie)
                            },
                            onDelete = { InAppDownloader.cancelDownload(task.id) }
                        )
                    }

                    items(
                        items = completedDownloads,
                        key = { it.downloadId }
                    ) { item ->
                        CompletedDownloadCard(
                            item = item,
                            onPlay = {
                                val offlineMovie = Movie(
                                    id = item.localUri?.toString() ?: "",
                                    title = item.title,
                                    description = "Film tersimpan offline di HP.",
                                    posterUrl = "",
                                    bannerUrl = "",
                                    videoUrl = item.localUri?.toString() ?: "",
                                    rating = 9.0,
                                    releaseYear = 2026,
                                    duration = "Offline",
                                    genres = listOf("Offline")
                                )
                                onPlayOffline(offlineMovie)
                            },
                            onDelete = { AppDownloadManager.cancelDownload(context, item.downloadId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InAppActiveCard(
    task: InAppTask,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val formattedDownloaded = Formatter.formatFileSize(context, task.downloadedBytes)
    val formattedTotal = if (task.totalBytes > 0) Formatter.formatFileSize(context, task.totalBytes) else "..."
    val isFailed = task.status == InAppStatus.FAILED

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        color = TextWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isFailed) "Gagal di ${task.progress}% • $formattedDownloaded" else "$formattedDownloaded / $formattedTotal • In-App ${task.progress}%",
                        color = if (isFailed) NetflixRed else TextGray,
                        fontSize = 12.sp
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isFailed) {
                        IconButton(onClick = { InAppDownloader.retryDownload(context, task.id) }) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Coba Lagi / Lanjut",
                                tint = NetflixRed
                            )
                        }
                    }
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Batal",
                            tint = TextGray
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LinearProgressIndicator(
                progress = { task.progress / 100f },
                color = if (isFailed) TextGray else NetflixRed,
                trackColor = TextGray.copy(alpha = 0.3f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
        }
    }
}

@Composable
fun ActiveDownloadCard(
    item: DownloadedItem,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val formattedDownloaded = Formatter.formatFileSize(context, item.bytesDownloaded)
    val formattedTotal = if (item.totalBytes > 0) Formatter.formatFileSize(context, item.totalBytes) else "..."

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        color = TextWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$formattedDownloaded / $formattedTotal • ${item.progress}%",
                        color = TextGray,
                        fontSize = 12.sp
                    )
                }

                IconButton(onClick = onCancel) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Batal",
                        tint = TextGray
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LinearProgressIndicator(
                progress = { item.progress / 100f },
                color = NetflixRed,
                trackColor = TextGray.copy(alpha = 0.3f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
        }
    }
}

@Composable
fun CompletedDownloadCard(
    item: DownloadedItem,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val formattedSize = if (item.totalBytes > 0) Formatter.formatFileSize(context, item.totalBytes) else "Offline"

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    color = TextWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Tersimpan Offline • $formattedSize",
                    color = TextGray,
                    fontSize = 12.sp
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(containerColor = NetflixRed),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Putar",
                        tint = TextWhite,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Putar",
                        color = TextWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Hapus",
                        tint = TextGray,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
