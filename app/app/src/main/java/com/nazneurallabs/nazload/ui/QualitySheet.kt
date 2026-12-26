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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazneurallabs.nazload.NazLoadApp
import com.nazneurallabs.nazload.data.Urls
import com.nazneurallabs.nazload.data.formatSize
import com.nazneurallabs.nazload.engine.FormatOptions
import com.nazneurallabs.nazload.engine.QualityOption
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.mapper.VideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private sealed interface SheetState {
    data object Loading : SheetState
    data class Error(val message: String) : SheetState
    data class Ready(val title: String, val thumbnail: String?, val duration: Int, val options: List<QualityOption>, val infoJson: String) : SheetState
    data class Images(val images: List<String>) : SheetState
}

/** Small in-memory cache so reopening the same video is instant. */
private object InfoCache {
    private val cache = LinkedHashMap<String, String>()
    fun get(url: String): String? = synchronized(cache) { cache[url] }
    fun put(url: String, info: String) {
        synchronized(cache) {
            cache[url] = info
            while (cache.size > 20) cache.remove(cache.keys.first())
        }
    }
}

/**
 * The quality popup: fetches real format data for the link, then
 * lets the user pick audio/video quality and start the download.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QualitySheet(
    url: String,
    onDismiss: () -> Unit,
    onStartDownload: (title: String, thumbnailUrl: String?, option: QualityOption, durationSec: Int, infoJson: String?) -> Unit
) {
    val sheetContext = androidx.compose.ui.platform.LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    var state by remember(url) { mutableStateOf<SheetState>(SheetState.Loading) }
    var selectedIndex by remember(url) { mutableIntStateOf(-1) }
    var retryKey by remember(url) { mutableIntStateOf(0) }
    var showMore by remember(url) { mutableStateOf(false) }
    var elapsedSec by remember(url, retryKey) { mutableIntStateOf(0) }

    LaunchedEffect(url, retryKey) {
        elapsedSec = 0
        while (true) {
            delay(1000)
            elapsedSec++
        }
    }

    LaunchedEffect(url, retryKey) {
        state = SheetState.Loading
        state = withContext(Dispatchers.IO) {
            try {
                // Engine init (+ first-launch update) runs at app start.
                var waited = 0
                while (!NazLoadApp.engineReady && NazLoadApp.engineError == null && waited < 180) {
                    delay(500)
                    waited++
                }
                if (!NazLoadApp.engineReady) {
                    SheetState.Error(
                        "Download engine could not start. " +
                            (NazLoadApp.engineError ?: "Please restart the app.")
                    )
                } else if (url.contains("tiktok", true) &&
                    (com.nazneurallabs.nazload.engine.TikTokPhoto
                        .isPhotoUrl(url) ||
                        com.nazneurallabs.nazload.engine.TikTokPhoto
                            .isPhotoUrl(
                                com.nazneurallabs.nazload.engine
                                    .InfoStore.resolveRedirect(url)
                            ))
                ) {
                    val target = com.nazneurallabs.nazload.engine
                        .InfoStore.resolveRedirect(url)
                    val images = com.nazneurallabs.nazload.engine
                        .TikTokPhoto.fetchImages(target)
                    if (images.isEmpty()) {
                        SheetState.Error(
                            "Could not find the photos in this post. " +
                                "Try again in a moment."
                        )
                    } else SheetState.Images(images)
                } else if (Urls.isPrivateHost(url)) {
                    SheetState.Error("This link points to a private address and cannot be downloaded.")
                } else {
                    val cleanUrl = Urls.stripPlaylistParams(url)
                    // Prefetched by the browser when possible, so the
                    // panel opens instantly; download reuses this JSON.
                    val infoJson = kotlinx.coroutines.withTimeout(60_000) {
                        com.nazneurallabs.nazload.engine.InfoStore
                            .fetch(sheetContext, cleanUrl)
                    }
                    val json = org.json.JSONObject(infoJson)
                    val options = FormatOptions.buildFromJson(json)
                    val videoIndexes = options.withIndex().filter { !it.value.isAudio }
                    selectedIndex = (
                        videoIndexes.firstOrNull {
                            (it.value.label.substringBefore('p').toIntOrNull() ?: 0) <= 1080
                        } ?: videoIndexes.firstOrNull()
                        )?.index ?: 0
                    SheetState.Ready(
                        title = json.optString("title").ifBlank { "Video" },
                        thumbnail = json.optString("thumbnail").ifBlank { null },
                        duration = json.optInt("duration", 0),
                        options = options,
                        infoJson = infoJson
                    )
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                SheetState.Error(
                    "This is taking too long. Check your connection and try again."
                )
            } catch (e: Exception) {
                SheetState.Error(friendlyFetchError(e))
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showMore) {
                    IconButton(onClick = { showMore = false }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
                Text(
                    if (showMore) "More formats" else "Download video as",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }

            when (val current = state) {
                SheetState.Loading -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp)
                ) {
                    CircularProgressIndicator(color = NazOrange)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        if (!NazLoadApp.engineReady) {
                            "Preparing download engine… ${elapsedSec}s"
                        } else {
                            "Getting video info from ${Urls.siteLabel(url)}… ${elapsedSec}s"
                        },
                        fontSize = 13.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (elapsedSec >= 8) {
                        Text(
                            if (!NazLoadApp.engineReady) {
                                "First time only — the engine is updating itself."
                            } else {
                                "First time can take a little longer while the engine wakes up."
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }

                is SheetState.Error -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp)
                ) {
                    Text(
                        current.message,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(10.dp))
                    Row {
                        Button(
                            onClick = { retryKey++ },
                            colors = ButtonDefaults.buttonColors(containerColor = NazOrange),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Try again", fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(10.dp))
                        TextButton(onClick = onDismiss) { Text("Close") }
                    }
                }

                is SheetState.Images -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                ) {
                    Text(
                        "This is a photo post — ${current.images.size} " +
                            "image(s) found.",
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    var downloading by remember { mutableStateOf(false) }
                    var done by remember { mutableStateOf(false) }
                    Button(
                        onClick = {
                            downloading = true
                            kotlinx.coroutines.CoroutineScope(
                                Dispatchers.IO
                            ).launch {
                                var ok = 0
                                current.images.forEach { img ->
                                    if (com.nazneurallabs.nazload.engine
                                            .TikTokPhoto.downloadImage(
                                                sheetContext, img,
                                                "TikTok photo"
                                            )
                                    ) ok++
                                }
                                withContext(Dispatchers.Main) {
                                    downloading = false
                                    done = true
                                    android.widget.Toast.makeText(
                                        sheetContext,
                                        "$ok image(s) saved to " +
                                            "Pictures/NazLoad",
                                        android.widget.Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        },
                        enabled = !downloading && !done,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NazOrange
                        ),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            when {
                                done -> "Saved ✓"
                                downloading -> "Downloading…"
                                else -> "Download images"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }

                is SheetState.Ready -> {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ThumbnailImage(current.thumbnail)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                current.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                listOfNotNull(
                                    Urls.siteLabel(url),
                                    formatDuration(current.duration).takeIf { it.isNotEmpty() }
                                ).joinToString(" • "),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val audioOptions = current.options.withIndex().filter { it.value.isAudio }
                    val videoOptions = current.options.withIndex().filter { !it.value.isAudio }

                    if (!showMore) {
                        if (audioOptions.isNotEmpty()) {
                            SectionLabel("Music")
                            audioOptions.forEach { (index, option) ->
                                OptionRow(
                                    option = option,
                                    selected = index == selectedIndex,
                                    detailed = false,
                                    onClick = { selectedIndex = index }
                                )
                            }
                        }
                        if (videoOptions.isNotEmpty()) {
                            SectionLabel("Video")
                            // Front rows the user asked for: 1080/720/480.
                            val front = listOf(1080, 720, 480).mapNotNull { target ->
                                videoOptions.firstOrNull { heightOf(it.value) == target }
                            }.ifEmpty {
                                listOfNotNull(
                                    videoOptions.firstOrNull { heightOf(it.value) <= 1080 }
                                        ?: videoOptions.firstOrNull()
                                )
                            }
                            front.distinctBy { it.index }.forEach { (index, option) ->
                                OptionRow(
                                    option = option,
                                    selected = index == selectedIndex,
                                    detailed = false,
                                    onClick = { selectedIndex = index }
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showMore = true }
                                    .padding(vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "More formats",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "All",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "More formats",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        if (audioOptions.isNotEmpty()) {
                            SectionLabel("Music")
                            audioOptions.forEach { (index, option) ->
                                OptionRow(
                                    option = option,
                                    selected = index == selectedIndex,
                                    detailed = true,
                                    onClick = { selectedIndex = index }
                                )
                            }
                        }
                        if (videoOptions.isNotEmpty()) {
                            SectionLabel("Video")
                            videoOptions.forEach { (index, option) ->
                                OptionRow(
                                    option = option,
                                    selected = index == selectedIndex,
                                    detailed = true,
                                    onClick = { selectedIndex = index }
                                )
                            }
                        }
                    }

                    val selected = current.options.getOrNull(selectedIndex)
                    Button(
                        onClick = {
                            if (selected != null) {
                                onStartDownload(current.title, current.thumbnail, selected, current.duration, current.infoJson)
                            }
                        },
                        enabled = selected != null,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = NazOrange),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp)
                            .height(54.dp)
                    ) {
                        Text(
                            "Download",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Text(
                        "Save path: Downloads/NazLoad",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 9.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
    )
}

private fun heightOf(option: QualityOption): Int =
    option.label.substringBefore('p').toIntOrNull() ?: 0

private fun displayName(option: QualityOption): String = when {
    option.isAudio && (option.audioKbps ?: 0) >= 320 -> "Classic MP3 (320K)"
    option.isAudio -> "Fast"
    heightOf(option) <= 480 -> "Fast ${heightOf(option)}p"
    else -> "High quality ${heightOf(option)}p"
}

private fun displayDesc(option: QualityOption): String = when {
    option.isAudio && (option.audioKbps ?: 0) >= 320 ->
        "Best sound for speakers, headphones and car audio"
    option.isAudio -> "Small size, quick download"
    heightOf(option) <= 144 -> "Poor video quality"
    heightOf(option) <= 240 -> "Low quality for quick play"
    heightOf(option) <= 480 -> "Normal quality for quick play"
    heightOf(option) <= 720 -> "Clear view and quick play"
    heightOf(option) <= 1080 -> "High details for full screen"
    else -> "Ultra details for big screens"
}

@Composable
private fun OptionRow(
    option: QualityOption,
    selected: Boolean,
    detailed: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (option.isAudio) Icons.Filled.MusicNote
            else Icons.Filled.PlayCircleOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                displayName(option),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (detailed) {
                Text(
                    displayDesc(option),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            option.sizeBytes?.let { "~${formatSize(it)}" } ?: "—",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (selected) NazOrange else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = if (selected) NazOrange
                    else MaterialTheme.colorScheme.outline,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun ThumbnailImage(url: String?) {
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) {
        if (!url.isNullOrBlank()) {
            bitmap = withContext(Dispatchers.IO) { loadBitmap(url) }
        }
    }
    Box(
        modifier = Modifier
            .width(92.dp)
            .aspectRatio(16f / 9f)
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
        }
    }
}

private fun loadBitmap(url: String): Bitmap? {
    if (!url.startsWith("https://", true)) return null
    return try {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        // Cap the download at 2 MB and decode bounds-first so a huge
        // or hostile thumbnail cannot OOM the app.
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
        while (bounds.outWidth / sample > 640 || bounds.outHeight / sample > 640) {
            sample *= 2
        }
        BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    } catch (e: Exception) {
        null
    }
}

private fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return ""
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
    else String.format("%d:%02d", m, s)
}

private fun friendlyFetchError(e: Exception): String {
    val msg = e.message ?: return "Could not get video info. Check the link and try again."
    val lines = msg.lineSequence().map { it.trim() }.filter { it.isNotBlank() }
    val line = lines.firstOrNull { it.startsWith("ERROR") }
        ?: lines.firstOrNull { !it.startsWith("WARNING") }
        ?: "Could not get video info. Check the link and try again."
    val clean = line.removePrefix("ERROR: ").trim()
    if (clean.contains("/photo/", true) ||
        clean.contains("Unsupported URL", true) && clean.contains("tiktok", true)
    ) {
        return "This is a TikTok photo post, not a video. " +
            "Photo posts cannot be downloaded as video yet."
    }
    if (clean.contains("status code 10240") ||
        clean.contains("status code 0")
    ) {
        return "TikTok did not allow this one (it may be an ad, " +
            "or TikTok is rate-limiting this connection). " +
            "Try another video, or try again in a few minutes."
    }
    if (clean.contains("login", true) || clean.contains("Sign in", true) ||
        clean.contains("cookies", true)
    ) {
        return "This site needs login. Open it in the browser tab, " +
            "sign in there, then try again."
    }
    return clean.take(220)
}
