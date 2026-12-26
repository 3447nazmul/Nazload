package com.nazneurallabs.nazload.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

const val MORE_SITES_URL = "nazload://more-sites"

data class PopularSite(val name: String, val glyph: String, val color: Color, val url: String)

val PopularSites = listOf(
    PopularSite("YouTube", "▶", Color(0xFFFF0000), "https://m.youtube.com"),
    PopularSite("TikTok", "♪", Color(0xFF111111), "https://www.tiktok.com"),
    PopularSite("Instagram", "◎", Color(0xFFD62976), "https://www.instagram.com"),
    PopularSite("Facebook", "f", Color(0xFF1877F2), "https://m.facebook.com"),
    PopularSite("X (Twitter)", "𝕏", Color(0xFF111111), "https://x.com"),
    PopularSite("Vimeo", "v", Color(0xFF1AB7EA), "https://vimeo.com"),
    PopularSite("Soundcloud", "☁", Color(0xFFFF5500), "https://soundcloud.com")
)

/**
 * Home in the shape the user asked for: top tabs, big logo, one pill
 * search bar, popular sites below. NazLoad's own name and colours.
 */
@Composable
fun HomeScreen(
    activeDownloads: Int,
    onOpenSite: (String) -> Unit,
    onDownloadUrl: (String) -> Unit,
    onOpenDownloads: () -> Unit
) {
    var linkText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        // Top tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            TopTab("Search", selected = true) { }
            TopTab("YouTube", selected = false) { onOpenSite("https://m.youtube.com") }
            TopTab("Music", selected = false) { onOpenSite("https://soundcloud.com") }
            TopTab("More", selected = false) { onOpenSite(MORE_SITES_URL) }
        }

        Spacer(Modifier.height(44.dp))

        // Logo
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(
                    com.nazneurallabs.nazload.R.drawable.logo_orbit
                ),
                contentDescription = "NazLoad logo",
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "NazLoad",
                fontSize = 38.sp,
                fontWeight = FontWeight.ExtraBold,
                color = NazOrange,
                maxLines = 1
            )
            Text(
                "Download video & music from anywhere",
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(30.dp))

        // Pill search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .height(58.dp)
                .clip(RoundedCornerShape(29.dp))
                .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(29.dp))
                .padding(start = 18.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFFFF0000))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    "YouTube", color = Color.White, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (linkText.isEmpty()) {
                    Text(
                        "Search videos or paste link",
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = linkText,
                    onValueChange = { linkText = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            if (linkText.isNotBlank()) onDownloadUrl(linkText.trim())
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(NazOrange)
                    .clickable {
                        if (linkText.isNotBlank()) onDownloadUrl(linkText.trim())
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = "Search or download",
                    tint = Color.White,
                    modifier = Modifier.size(23.dp)
                )
            }
        }

        if (activeDownloads > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(top = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(NazOrangeSoft)
                    .clickable { onOpenDownloads() }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Download,
                    contentDescription = null,
                    tint = NazOrange,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    "$activeDownloads downloading — tap to see progress",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF7A2405),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(30.dp))

        Text(
            "Popular Sites",
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(start = 18.dp, bottom = 12.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val context = androidx.compose.ui.platform.LocalContext.current
            (PopularSites.indices.toList() + listOf(-1)).chunked(4).forEach { rowIndexes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    rowIndexes.forEach { index ->
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            if (index >= 0) {
                                val site = PopularSites[index]
                                SiteCell(site.name, site.glyph, site.color) {
                                    if (site.name == "TikTok") {
                                        val pm = context.packageManager
                                        val intent = pm.getLaunchIntentForPackage(
                                            "com.zhiliaoapp.musically"
                                        ) ?: pm.getLaunchIntentForPackage(
                                            "com.ss.android.ugc.trill"
                                        )
                                        if (intent != null) context.startActivity(intent)
                                        else onOpenSite(site.url)
                                    } else onOpenSite(site.url)
                                }
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.clickable { onOpenSite(MORE_SITES_URL) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Add,
                                            contentDescription = "More sites",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text("Add", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                    }
                    repeat(4 - rowIndexes.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        Spacer(Modifier.height(28.dp))
        PopularVideos(onOpenSite)
        Spacer(Modifier.height(20.dp))
        // Channel card (home only, shadow)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .shadow(6.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .clickable {
                    onOpenSite("https://youtube.com/@koutuholi-bd")
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(
                    com.nazneurallabs.nazload.R.drawable.koutuholi_logo
                ),
                contentDescription = "Koutuholi BD",
                modifier = Modifier.size(40.dp).clip(CircleShape)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "Koutuholi BD — new videos weekly",
                fontSize = 14.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun MutedPlayer(videoId: String, modifier: Modifier) {
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { ctx ->
            android.webkit.WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.domStorageEnabled = true
                loadDataWithBaseURL(
                    "https://www.youtube.com",
                    "<html><body style='margin:0;background:#000'>" +
                        "<iframe width='100%' height='100%' " +
                        "src='https://www.youtube-nocookie.com/embed/" +
                        videoId +
                        "?autoplay=1&mute=1&playsinline=1&rel=0" +
                        "&enablejsapi=1&origin=https://www.youtube.com' " +
                        "frameborder='0' allow='autoplay; " +
                        "encrypted-media' allowfullscreen>" +
                        "</iframe></body></html>",
                    "text/html", "utf-8", null
                )
            }
        },
        modifier = modifier.clip(RoundedCornerShape(14.dp))
    )
}

@Composable
private fun PopularVideos(onOpenSite: (String) -> Unit) {
    var videos by remember {
        mutableStateOf<List<Pair<String, String>>>(emptyList())
    }
    LaunchedEffect(Unit) {
        videos = withContext(Dispatchers.IO) {
            runCatching {
                val rss = java.net.URL(
                    "https://www.youtube.com/feeds/videos.xml" +
                        "?channel_id=UCSXkv7CsrF8p8nze50mAAtQ"
                ).openConnection().apply {
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                    connectTimeout = 10000; readTimeout = 10000
                }.inputStream.bufferedReader().use { it.readText() }
                Regex(
                    "<yt:videoId>([^<]+)</yt:videoId>.*?" +
                        "<title>([^<]+)</title>",
                    RegexOption.DOT_MATCHES_ALL
                ).findAll(rss).take(6).map {
                    it.groupValues[1] to it.groupValues[2]
                }.toList()
            }.getOrDefault(emptyList())
        }
    }
    Text(
        "Popular Videos",
        fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(start = 18.dp, bottom = 2.dp)
    )
    Text(
        "Koutuholi BD · latest",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 18.dp, bottom = 12.dp)
    )
    if (videos.isEmpty()) {
        Text(
            "Loading latest videos…",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 18.dp)
        )
    }
    if (videos.isNotEmpty()) {
        val firstId = videos.first().first
        MutedPlayer(
            firstId,
            Modifier.fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .height(200.dp)
        )
        Text(
            videos.first().second,
            fontSize = 13.sp, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 18.dp)
        )
        Spacer(Modifier.height(8.dp))
        if (videos.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MutedPlayer(
                    videos[1].first,
                    Modifier.weight(1f).height(110.dp)
                )
                MutedPlayer(
                    "qgQTcCaZMj8",
                    Modifier.weight(1f).height(110.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
    videos.chunked(3).forEach { row ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            row.forEach { (id, title) ->
                Column(
                    modifier = Modifier.weight(1f).clickable {
                        onOpenSite(
                            "https://www.youtube.com/watch?v=" + id
                        )
                    }
                ) {
                    ThumbImage(
                        "https://i.ytimg.com/vi/" + id +
                            "/hqdefault.jpg",
                        false
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        title, fontSize = 11.sp, maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Koutuholi BD", fontSize = 10.sp,
                        color = MaterialTheme.colorScheme
                            .onSurfaceVariant, maxLines = 1
                    )
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun TopTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
        )
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected) NazOrange else Color.Transparent)
        )
    }
}

@Composable
private fun SiteCell(name: String, glyph: String, color: Color, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            val logoRes = when (name) {
                "YouTube" -> com.nazneurallabs.nazload.R.drawable.logo_youtube
                "Facebook" -> com.nazneurallabs.nazload.R.drawable.logo_facebook
                "TikTok" -> com.nazneurallabs.nazload.R.drawable.logo_tiktok
                "Instagram" -> com.nazneurallabs.nazload.R.drawable.logo_instagram
                else -> null
            }
            if (logoRes != null) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(logoRes),
                    contentDescription = name,
                    modifier = Modifier.size(34.dp)
                )
            } else {
                Text(glyph, color = color, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            name,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
