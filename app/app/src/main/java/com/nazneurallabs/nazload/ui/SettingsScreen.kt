package com.nazneurallabs.nazload.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazneurallabs.nazload.BuildConfig
import com.nazneurallabs.nazload.EngineUpdater
import com.nazneurallabs.nazload.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    settings: Settings,
    nightMode: Boolean,
    onNightModeChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var wifiOnly by remember { mutableStateOf(settings.wifiOnly) }
    var concurrent by remember { mutableStateOf(settings.concurrentDownloads) }
    var engineStatus by remember { mutableStateOf("Tap to check for engine updates") }
    var engineVersion by remember { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        engineVersion = withContext(Dispatchers.IO) {
            runCatching {
                com.yausername.youtubedl_android.YoutubeDL.getInstance()
                    .versionName(context)
            }.getOrNull().orEmpty()
        }
    }
    var engineBusy by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Settings", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
        }

        SettingRow(
            title = "Download folder",
            subtitle = "Downloads/NazLoad"
        )
        SettingRow(
            title = "Wi-Fi only",
            subtitle = "Save mobile data; downloads wait for Wi-Fi",
            trailing = {
                Switch(
                    checked = wifiOnly,
                    onCheckedChange = {
                        wifiOnly = it
                        settings.wifiOnly = it
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = NazOrange)
                )
            }
        )
        SettingRow(
            title = "Concurrent downloads",
            subtitle = "Downloads running at the same time",
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "−",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable {
                                concurrent = (concurrent - 1).coerceIn(1, 5)
                                settings.concurrentDownloads = concurrent
                                com.nazneurallabs.nazload.engine.DownloadManager.pump()
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                    Text("$concurrent", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "+",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable {
                                concurrent = (concurrent + 1).coerceIn(1, 5)
                                settings.concurrentDownloads = concurrent
                                com.nazneurallabs.nazload.engine.DownloadManager.pump()
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        )
        var location by remember {
            mutableStateOf(settings.downloadLocation)
        }
        val hasSd = remember {
            androidx.compose.runtime.mutableStateOf(
                android.os.Environment.getExternalStorageState() ==
                    android.os.Environment.MEDIA_MOUNTED &&
                    (context.getExternalFilesDirs(null).size > 1)
            )
        }.value
        SettingRow(
            title = "Download location",
            subtitle = if (!hasSd)
                "Phone storage · Download/NazLoad (default)"
            else if (location == "sdcard")
                "Memory card (SD) / NazLoad"
            else "Phone storage · Download/NazLoad (default)",
            trailing = {
                Text(
                    if (!hasSd) "Phone"
                    else if (location == "sdcard") "SD card"
                    else "Phone",
                    fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    color = NazOrange,
                    modifier = Modifier.clickable(enabled = hasSd) {
                        location = if (location == "sdcard")
                            "internal" else "sdcard"
                        settings.downloadLocation = location
                    }.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        )
        SettingRow(
            title = "Night mode",
            subtitle = null,
            trailing = {
                Switch(
                    checked = nightMode,
                    onCheckedChange = {
                        settings.nightMode = it
                        onNightModeChange(it)
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = NazOrange)
                )
            }
        )
        SettingRow(
            title = "Download engine",
            subtitle = if (engineBusy) "Checking…"
            else "$engineStatus" +
                (if (engineVersion.isNotEmpty()) " • engine $engineVersion" else "") +
                " • updates itself from the yt-dlp project",
            onClick = {
                if (!engineBusy) {
                    engineBusy = true
                    scope.launch {
                        engineStatus = withContext(Dispatchers.IO) {
                            EngineUpdater.updateNow(context)
                        }
                        engineBusy = false
                    }
                }
            }
        )
        var browserCleared by remember { mutableStateOf(false) }
        SettingRow(
            title = "Clear browser data",
            subtitle = if (browserCleared) "Cleared ✓"
            else "Cookies, history and site data from the built-in browser",
            onClick = {
                android.webkit.CookieManager.getInstance().removeAllCookies(null)
                android.webkit.WebStorage.getInstance().deleteAllData()
                runCatching {
                    android.webkit.WebView(context).apply {
                        clearHistory()
                        clearCache(true)
                        destroy()
                    }
                }
                browserCleared = true
            }
        )
        var showVault by remember { mutableStateOf(false) }
        SettingRow(
            title = "Vault",
            subtitle = "PIN + fingerprint locked downloads",
            onClick = { showVault = true }
        )
        if (showVault) VaultDialog(onDismiss = { showVault = false })
        SettingRow(
            title = "Privacy Policy",
            subtitle = "Read online",
            onClick = onOpenPrivacyPolicy
        )
        val crashFile = remember {
            java.io.File(context.filesDir, com.nazneurallabs.nazload.NazLoadApp.CRASH_LOG)
        }
        if (crashFile.exists()) {
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            var crashCopied by remember { mutableStateOf(false) }
            SettingRow(
                title = "Copy last crash report",
                subtitle = if (crashCopied) "Copied ✓ — send it to the developer"
                else "The app crashed once; tap to copy the report",
                onClick = {
                    runCatching {
                        clipboard.setText(
                            androidx.compose.ui.text.AnnotatedString(
                                crashFile.readText().take(8000)
                            )
                        )
                        crashCopied = true
                    }
                }
            )
        }
        SettingRow(
            title = "About",
            subtitle = "NazLoad v${BuildConfig.VERSION_NAME} • Naz Neural Labs",
            onClick = {
                context.startActivity(
                    android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse(
                            "https://nazneurallab.blogspot.com/p/nazload.html"
                        )
                    )
                )
            }
        )
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String?,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            trailing?.invoke()
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.padding(start = 16.dp)
        )
    }
}
