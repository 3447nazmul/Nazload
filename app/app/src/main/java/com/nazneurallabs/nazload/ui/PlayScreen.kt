package com.nazneurallabs.nazload.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazneurallabs.nazload.data.LibraryItem
import com.nazneurallabs.nazload.data.formatSize
import com.nazneurallabs.nazload.engine.DownloadManager
import com.nazneurallabs.nazload.engine.DownloadTask
import com.nazneurallabs.nazload.engine.TaskState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private enum class PlayFilter { ALL, VIDEO, AUDIO, IMAGE }
private enum class PlayTab { ALL, PROCESSING, DOWNLOADED }

/**
 * Play tab: active downloads on top, then the downloaded library
 * with thumbnails, duration and size — the shape the user asked for.
 */
@Composable
fun PlayScreen(
    completed: List<LibraryItem>,
    onPlayItem: (LibraryItem) -> Unit,
    onShareItem: (LibraryItem) -> Unit,
    onDeleteItem: (LibraryItem) -> Unit,
    onClearHistory: () -> Unit
) {
    val tasks by DownloadManager.tasks.collectAsState()
    val active = tasks.filter { it.state != TaskState.COMPLETED }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(PlayFilter.ALL) }
    var playTab by remember { mutableStateOf(PlayTab.ALL) }
    val openPlay by com.nazneurallabs.nazload.MainActivity
        .openPlayFlow.collectAsState()
    androidx.compose.runtime.LaunchedEffect(openPlay) {
        if (openPlay) {
            playTab = PlayTab.PROCESSING
            com.nazneurallabs.nazload.MainActivity
                .openPlayFlow.value = false
        }
    }
    var confirmClear by remember { mutableStateOf(false) }

    val visible = completed.filter { !it.inVault }.filter { item ->
        val isAudio = item.qualityLabel.startsWith("MP3", true) ||
            item.filePath.contains(".mp3", true)
        val isImage = item.qualityLabel.startsWith("Image", true)
        val filterOk = when (filter) {
            PlayFilter.ALL -> true
            PlayFilter.VIDEO -> !isAudio && !isImage
            PlayFilter.AUDIO -> isAudio
            PlayFilter.IMAGE -> isImage
        }
        filterOk && (query.isBlank() || item.title.contains(query, true))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Downloaded",
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = {
                filter = when (filter) {
                    PlayFilter.ALL -> PlayFilter.VIDEO
                    PlayFilter.VIDEO -> PlayFilter.AUDIO
                    PlayFilter.AUDIO -> PlayFilter.IMAGE
                    PlayFilter.IMAGE -> PlayFilter.ALL
                }
            }) {
                Icon(
                    Icons.Filled.FilterList,
                    contentDescription = "Filter: ${filter.name}",
                    tint = if (filter == PlayFilter.ALL)
                        MaterialTheme.colorScheme.onSurface else NazOrange
                )
            }
            IconButton(onClick = { if (completed.isNotEmpty()) confirmClear = true }) {
                Icon(Icons.Filled.Delete, contentDescription = "Clear history")
            }
            IconButton(onClick = { searchOpen = !searchOpen }) {
                Icon(Icons.Filled.Search, contentDescription = "Search downloads")
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            listOf(
                PlayTab.ALL to "All",
                PlayTab.PROCESSING to "Processing",
                PlayTab.DOWNLOADED to "Downloaded"
            ).forEach { (t, label) ->
                val selected = playTab == t
                Text(
                    label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) androidx.compose.ui.graphics.Color.White
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (selected) NazOrange
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .clickable { playTab = t }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
        }
        if (playTab == PlayTab.DOWNLOADED) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp)
            ) {
                listOf(
                    PlayFilter.ALL to "All",
                    PlayFilter.VIDEO to "Video",
                    PlayFilter.AUDIO to "Audio",
                    PlayFilter.IMAGE to "Images"
                ).forEach { (f, label) ->
                    val selected = filter == f
                    Text(
                        label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) NazOrange
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { filter = f }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
        if (filter != PlayFilter.ALL && playTab != PlayTab.DOWNLOADED) {
            Text(
                "Showing: ${filter.name.lowercase()} only",
                fontSize = 11.5.sp,
                color = NazOrange,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp)
            )
        }
        if (searchOpen) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search downloads", fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }

        if (active.isEmpty() && visible.isEmpty()) {
            Text(
                "Nothing downloaded yet. Search or paste a link on the " +
                    "Download tab, or play a video and press Download.",
                fontSize = 13.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp)
            )
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            if (active.isNotEmpty() && playTab != PlayTab.DOWNLOADED) {
                item {
                    val totalSpeed = active
                        .filter { it.state == TaskState.DOWNLOADING }
                        .sumOf { it.speedBytesPerSec ?: 0L }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Downloading (${active.size}) • ${formatSize(totalSpeed)}/s",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = NazOrange,
                            modifier = Modifier.weight(1f)
                        )
                        if (active.any {
                                it.state == TaskState.DOWNLOADING ||
                                    it.state == TaskState.QUEUED
                            }
                        ) {
                            Text(
                                "Pause All",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .border(
                                        1.5.dp,
                                        MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .clickable { DownloadManager.pauseAll() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                items(active, key = { it.id }) { task -> TaskRow(task) }
            }
            if (playTab != PlayTab.PROCESSING) items(visible, key = { it.id }) { item ->
                DownloadedRow(
                    item = item,
                    onPlay = { onPlayItem(item) },
                    onShare = { onShareItem(item) },
                    onDelete = { onDeleteItem(item) }
                )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear download history?") },
            text = {
                Text(
                    "This removes the list and deletes the downloaded files " +
                        "from Downloads/NazLoad. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearHistory()
                }) { Text("Delete all", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DownloadedRow(
    item: LibraryItem,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val isAudio = item.qualityLabel.startsWith("MP3", true) ||
        item.filePath.contains(".mp3", true)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPlay() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ThumbImage(item.thumbnailUrl, isAudio)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (isAudio) Icons.Filled.MusicNote else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    buildString {
                        if (item.durationSec > 0) {
                            append(formatDuration(item.durationSec))
                            append("  |  ")
                        }
                        append(formatSize(item.sizeBytes))
                        append("  |  ")
                        append(item.qualityLabel)
                    },
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "More options")
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Play") },
                    onClick = { menuOpen = false; onPlay() }
                )
                DropdownMenuItem(
                    text = { Text("Share") },
                    onClick = { menuOpen = false; onShare() }
                )
                DropdownMenuItem(
                    text = { Text("Move to Vault") },
                    onClick = {
                        menuOpen = false
                        val ctx = context
                        com.nazneurallabs.nazload.data.Library.add(
                            ctx, item.copy(inVault = true)
                        )
                        android.widget.Toast.makeText(
                            ctx, "Moved to Vault", android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Delete") },
                    onClick = { menuOpen = false; onDelete() }
                )
            }
        }
    }
}

@Composable
internal fun ThumbImage(url: String?, isAudio: Boolean) {
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) {
        if (!url.isNullOrBlank() && url.startsWith("https://", true)) {
            bitmap = withContext(Dispatchers.IO) { loadThumb(url) }
        }
    }
    Box(
        modifier = Modifier
            .width(84.dp)
            .aspectRatio(4f / 3f)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        } else {
            Icon(
                if (isAudio) Icons.Filled.MusicNote else Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = NazOrange,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

private fun loadThumb(url: String): Bitmap? = try {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 8000
    connection.readTimeout = 8000
    val bytes = connection.inputStream.use { input ->
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(chunk)
            if (read < 0) break
            total += read
            if (total > 2 * 1024 * 1024) return null
            buffer.write(chunk, 0, read)
        }
        buffer.toByteArray()
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > 420 || bounds.outHeight / sample > 420) sample *= 2
    BitmapFactory.decodeByteArray(
        bytes, 0, bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample }
    )
} catch (e: Exception) {
    null
}

@Composable
private fun TaskRow(task: DownloadTask) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ThumbImage(task.thumbnailUrl, task.option.isAudio)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                task.title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                taskMetaLine(task),
                fontSize = 11.5.sp,
                color = if (task.state == TaskState.FAILED)
                    MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (task.state == TaskState.FAILED) 5 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = if (task.state == TaskState.FAILED) {
                    Modifier.clickable {
                        clipboard.setText(AnnotatedString(task.error ?: ""))
                        android.widget.Toast.makeText(
                            context, "Error copied", android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                } else Modifier
            )
            if (task.state == TaskState.DOWNLOADING ||
                task.state == TaskState.PAUSED ||
                task.state == TaskState.QUEUED
            ) {
                if (task.phase != null && task.progress <= 0f ||
                    task.phase == "Converting…"
                ) {
                    LinearProgressIndicator(
                        color = NazOrange,
                        trackColor = NazOrangeSoft,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                } else LinearProgressIndicator(
                    progress = { (task.progress / 100f).coerceIn(0f, 1f) },
                    color = if (task.state == TaskState.PAUSED)
                        MaterialTheme.colorScheme.onSurfaceVariant else NazOrange,
                    trackColor = NazOrangeSoft,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        when (task.state) {
            TaskState.DOWNLOADING, TaskState.QUEUED -> RoundButton(
                icon = {
                    Icon(
                        Icons.Filled.Pause,
                        contentDescription = "Pause",
                        modifier = Modifier.size(16.dp)
                    )
                }
            ) { DownloadManager.pause(task.id) }
            TaskState.PAUSED, TaskState.FAILED -> RoundButton(
                icon = {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = "Resume",
                        modifier = Modifier.size(16.dp)
                    )
                }
            ) { DownloadManager.resume(task.id) }
            TaskState.COMPLETED -> Unit
        }
        IconButton(
            onClick = { DownloadManager.cancel(task.id) },
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Cancel download",
                modifier = Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RoundButton(icon: @Composable () -> Unit, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { icon() }
}

private fun taskMetaLine(task: DownloadTask): String {
    val quality = task.option.label.substringBefore(" •")
    return when (task.state) {
        TaskState.QUEUED -> "$quality • Waiting in queue"
        TaskState.PAUSED -> buildString {
            append("$quality • Paused")
            task.downloadedBytes?.let { append(" • ${formatSize(it)}") }
            task.totalBytes?.let { append(" / ${formatSize(it)}") }
            task.error?.let { append(" • $it") }
        }
        TaskState.FAILED -> task.error ?: "Download failed. Tap play to retry."
        TaskState.DOWNLOADING -> buildString {
            append(quality)
            task.phase?.let { append(" • $it") }
            task.speedBytesPerSec?.let { append(" • ${formatSize(it)}/s") }
            task.downloadedBytes?.let { append(" • ${formatSize(it)}") }
            task.totalBytes?.let { append(" / ${formatSize(it)}") }
            task.etaSeconds?.let { append(" • ${it}s remaining") }
            if (task.phase == null) append(" • ${task.progress.toInt()}%")
        }
        TaskState.COMPLETED -> quality
    }
}

private fun formatDuration(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
    else String.format("%02d:%02d", m, s)
}
