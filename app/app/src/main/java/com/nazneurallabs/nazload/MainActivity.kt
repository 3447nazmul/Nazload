package com.nazneurallabs.nazload

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.nazneurallabs.nazload.data.Library
import com.nazneurallabs.nazload.data.LibraryItem
import com.nazneurallabs.nazload.data.Settings
import com.nazneurallabs.nazload.data.Urls
import com.nazneurallabs.nazload.engine.DownloadManager
import com.nazneurallabs.nazload.engine.TaskState
import com.nazneurallabs.nazload.ui.BrowserScreen
import com.nazneurallabs.nazload.ui.EngineSetupDialog
import com.nazneurallabs.nazload.ui.TikTokGuideDialog
import com.nazneurallabs.nazload.ui.PlayScreen
import com.nazneurallabs.nazload.ui.HomeScreen
import com.nazneurallabs.nazload.ui.NazLoadTheme
import com.nazneurallabs.nazload.ui.NazOrange
import com.nazneurallabs.nazload.ui.NazOrangeSoft
import com.nazneurallabs.nazload.ui.QualitySheet
import com.nazneurallabs.nazload.ui.SettingsScreen
import java.io.File
import java.net.URLEncoder

class MainActivity : androidx.fragment.app.FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DownloadManager.init(this)
        if (intent?.getBooleanExtra(EXTRA_OPEN_PLAY, false) == true) {
            openPlayFlow.value = true
        }
        intent?.getStringExtra(EXTRA_SHARED_URL)?.let {
            if (it.isNotBlank()) sharedUrlFlow.value = it
        }
        setContent {
            val settings = remember { Settings(this) }
            var nightMode by remember { mutableStateOf(settings.nightMode) }
            NazLoadTheme(nightMode = nightMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var update by remember {
                        mutableStateOf<com.nazneurallabs.nazload.engine.Updater.Update?>(null)
                    }
                    var updating by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        update = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.nazneurallabs.nazload.engine.Updater.check()
                        }
                    }
                    update?.let { u ->
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { update = null },
                            title = { Text("Update available") },
                            text = {
                                Text(
                                    if (updating) "Downloading update…"
                                    else u.notes.ifBlank {
                                        "A new version of NazLoad is ready."
                                    }
                                )
                            },
                            confirmButton = {
                                androidx.compose.material3.TextButton(
                                    enabled = !updating,
                                    onClick = {
                                        updating = true
                                        Thread {
                                            runCatching {
                                                com.nazneurallabs.nazload.engine
                                                    .Updater.downloadAndInstall(
                                                        this@MainActivity, u
                                                    )
                                            }
                                        }.start()
                                    }
                                ) { Text("Download & install") }
                            },
                            dismissButton = {
                                androidx.compose.material3.TextButton(
                                    onClick = { update = null }
                                ) { Text("Later") }
                            }
                        )
                    }
                    NazLoadRoot(
                        settings = settings,
                        nightMode = nightMode,
                        onNightModeChange = { nightMode = it }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_PLAY, false)) {
            openPlayFlow.value = true
        }
        intent.getStringExtra(EXTRA_SHARED_URL)?.let {
            if (it.isNotBlank()) sharedUrlFlow.value = it
        }
    }

    companion object {
        const val EXTRA_SHARED_URL = "shared_url"
        const val EXTRA_OPEN_PLAY = "open_play"
        val openPlayFlow =
            kotlinx.coroutines.flow.MutableStateFlow(false)
        val sharedUrlFlow =
            kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    }
}

private enum class Tab { DOWNLOAD, PLAY, SETTINGS }
private sealed interface Screen {
    data object Main : Screen
    data class Browser(val url: String) : Screen
}

@Composable
private fun NazLoadRoot(
    settings: Settings,
    nightMode: Boolean,
    onNightModeChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(Tab.DOWNLOAD) }
    var screen by remember { mutableStateOf<Screen>(Screen.Main) }
    var qualityUrl by remember { mutableStateOf<String?>(null) }
    var browserStarted by remember { mutableStateOf(false) }
    var browserActive by remember { mutableStateOf(false) }
    var browserStartUrl by remember { mutableStateOf("") }

    var showTikTokGuide by remember { mutableStateOf(false) }
    var showEngineSetup by remember {
        mutableStateOf(
            !context.getSharedPreferences("nazload_engine", 0)
                .getBoolean("setup_done", false)
        )
    }
    fun openBrowser(url: String) {
        // TikTok downloads work through Share, not the browser:
        // show the how-to guide instead of opening the site.
        if (url.contains("tiktok.com")) {
            showTikTokGuide = true
            return
        }
        browserStartUrl = url
        browserStarted = true
        browserActive = true
        screen = Screen.Browser(url)
    }
    var library by remember { mutableStateOf(Library.load(context)) }
    val tasks by DownloadManager.tasks.collectAsState()
    val completedCount = tasks.count { it.state == TaskState.COMPLETED }

    // Refresh the library whenever a download finishes.
    LaunchedEffect(tab) { if (tab == Tab.PLAY) library = Library.load(context) }
    LaunchedEffect(completedCount) {
        if (completedCount > 0) library = Library.load(context)
    }
    // A link shared into the app opens the quality popup straight away.
    val openPlay by MainActivity.openPlayFlow.collectAsState()
    LaunchedEffect(openPlay) {
        if (openPlay) {
            screen = Screen.Main
            tab = Tab.PLAY
        }
    }
    val sharedUrl by MainActivity.sharedUrlFlow.collectAsState()
    LaunchedEffect(sharedUrl) {
        val url = sharedUrl
        if (!url.isNullOrBlank()) {
            qualityUrl = url
            MainActivity.sharedUrlFlow.value = null
        }
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* download proceeds either way */ }
    val storagePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* download proceeds either way */ }

    fun ensurePermissions() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT <= 28 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    fun playItem(item: LibraryItem) {
        val uri: Uri = if (item.filePath.startsWith("content://")) {
            Uri.parse(item.filePath)
        } else {
            val file = File(item.filePath)
            if (!file.exists()) {
                Toast.makeText(
                    context,
                    "File not found — it may have been moved or deleted",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            androidx.core.content.FileProvider.getUriForFile(
                context, "${context.packageName}.fileprovider", file
            )
        }
        val isAudio = item.filePath.contains(".mp3", true) ||
            item.qualityLabel.startsWith("MP3", true)
        val isImage = item.qualityLabel.startsWith("Image", true)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(
                uri,
                when {
                    isImage -> "image/*"
                    isAudio -> "audio/*"
                    else -> "video/*"
                }
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(intent) }
            .onFailure {
                Toast.makeText(context, "No player app found on this phone", Toast.LENGTH_LONG).show()
            }
    }


    fun itemUri(item: LibraryItem): Uri? {
        if (item.filePath.startsWith("content://")) return Uri.parse(item.filePath)
        val file = File(item.filePath)
        if (!file.exists()) return null
        return androidx.core.content.FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
    }

    fun shareItem(item: LibraryItem) {
        val uri = itemUri(item)
        if (uri == null) {
            Toast.makeText(context, "File not found", Toast.LENGTH_LONG).show()
            return
        }
        val isAudio = item.filePath.contains(".mp3", true) ||
            item.qualityLabel.startsWith("MP3", true)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (isAudio) "audio/*" else "video/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share"))
        }
    }

    fun deleteItem(item: LibraryItem) {
        runCatching {
            if (item.filePath.startsWith("content://")) {
                context.contentResolver.delete(Uri.parse(item.filePath), null, null)
            } else {
                File(item.filePath).delete()
            }
        }
        Library.remove(context, item.id)
        library = Library.load(context)
    }

    fun clearHistory() {
        library.forEach { item ->
            runCatching {
                if (item.filePath.startsWith("content://")) {
                    context.contentResolver.delete(Uri.parse(item.filePath), null, null)
                } else {
                    File(item.filePath).delete()
                }
            }
        }
        library.forEach { Library.remove(context, it.id) }
        library = Library.load(context)
    }

    fun startDownload(rawInput: String) {
        val url = Urls.extractFirstUrl(rawInput)
        if (url == null) {
            // Not a link: treat it as a search inside the browser.
            openBrowser(
                "https://www.google.com/search?q=" +
                    URLEncoder.encode(rawInput.trim(), "UTF-8")
            )
        } else {
            qualityUrl = url
        }
    }

    // The bottom bar stays visible on every screen (browser and
    // settings included); status-bar padding keeps the browser
    // address bar from being clipped at the top.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Scaffold(
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    NavigationBarItem(
                        selected = screen is Screen.Browser ||
                            (screen == Screen.Main && tab == Tab.DOWNLOAD),
                        onClick = {
                            if (browserActive) {
                                screen = Screen.Browser(browserStartUrl)
                            } else {
                                screen = Screen.Main; tab = Tab.DOWNLOAD
                            }
                        },
                        icon = { Icon(Icons.Filled.Search, contentDescription = "Download") },
                        label = { Text("Download", fontSize = 11.sp) },
                        colors = navColors()
                    )
                    NavigationBarItem(
                        selected = screen == Screen.Main && tab == Tab.PLAY,
                        onClick = { screen = Screen.Main; tab = Tab.PLAY },
                        icon = { Icon(Icons.Filled.PlayArrow, contentDescription = "Play") },
                        label = { Text("Play", fontSize = 11.sp) },
                        colors = navColors()
                    )
                    NavigationBarItem(
                        selected = screen == Screen.Main && tab == Tab.SETTINGS,
                        onClick = { screen = Screen.Main; tab = Tab.SETTINGS },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = "Settings") },
                        label = { Text("Settings", fontSize = 11.sp) },
                        colors = navColors()
                    )
                }
            }
        ) { padding ->
            Box(modifier = Modifier.padding(padding)) {
                // Browser stays composed under other tabs so the page
                // being watched survives a trip to Home/Downloads.
                if (browserStarted) {
                    BrowserScreen(
                        startUrl = browserStartUrl,
                        visible = screen is Screen.Browser,
                        onClose = { browserActive = false; screen = Screen.Main; tab = Tab.DOWNLOAD },
                        onDownloadUrl = { startDownload(it) }
                    )
                }
                if (screen !is Screen.Browser) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                when (tab) {
                    Tab.DOWNLOAD -> HomeScreen(
                        activeDownloads = tasks.count {
                            it.state == TaskState.DOWNLOADING ||
                                it.state == TaskState.QUEUED
                        },
                        onOpenSite = { openBrowser(it) },
                        onDownloadUrl = { startDownload(it) },
                        onOpenDownloads = { tab = Tab.PLAY }
                    )
                    Tab.PLAY -> PlayScreen(
                        completed = library,
                        onPlayItem = { playItem(it) },
                        onShareItem = { shareItem(it) },
                        onDeleteItem = { deleteItem(it) },
                        onClearHistory = { clearHistory() }
                    )
                    Tab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        nightMode = nightMode,
                        onNightModeChange = onNightModeChange,
                        onBack = { tab = Tab.DOWNLOAD },
                        onOpenPrivacyPolicy = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL))
                            runCatching { context.startActivity(intent) }
                        }
                    )
                }
                    }
                }
            }
        }

        if (showTikTokGuide) {
            TikTokGuideDialog(
                onDismiss = { showTikTokGuide = false },
                onOpenTikTok = {
                    showTikTokGuide = false
                    val launch = context.packageManager
                        .getLaunchIntentForPackage("com.zhiliaoapp.musically")
                        ?: context.packageManager
                            .getLaunchIntentForPackage("com.ss.android.ugc.trill")
                    if (launch != null) {
                        context.startActivity(launch)
                    } else {
                        Toast.makeText(
                            context, "TikTok app is not installed",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            )
        }
        if (showEngineSetup) {
            EngineSetupDialog(
                onDone = {
                    context.getSharedPreferences("nazload_engine", 0)
                        .edit().putBoolean("setup_done", true).apply()
                    showEngineSetup = false
                }
            )
        }
        qualityUrl?.let { url ->
            QualitySheet(
                url = url,
                onDismiss = { qualityUrl = null },
                onStartDownload = { title, thumbnailUrl, option, durationSec, infoJson ->
                    ensurePermissions()
                    DownloadManager.enqueue(url, title, thumbnailUrl, option, durationSec, infoJson)
                    qualityUrl = null
                    if (screen is Screen.Browser) {
                        // Stay on the page being watched, like SnapTube.
                        Toast.makeText(
                            context,
                            "Download started — see Downloads tab",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        screen = Screen.Main
                        tab = Tab.PLAY
                    }
                }
            )
        }
    }
}

@Composable
private fun navColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = NazOrange,
    selectedTextColor = NazOrange,
    indicatorColor = NazOrangeSoft,
    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
)

private const val PRIVACY_POLICY_URL =
    "https://nazneurallab.blogspot.com/p/nazload-privacy-policy.html"
