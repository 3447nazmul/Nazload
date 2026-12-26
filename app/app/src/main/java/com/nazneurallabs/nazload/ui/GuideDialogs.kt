package com.nazneurallabs.nazload.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazneurallabs.nazload.EngineUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val GuideOrange = Color(0xFFF4511E)

/** How TikTok downloading works: Share from the TikTok app. */
@Composable
fun TikTokGuideDialog(onDismiss: () -> Unit, onOpenTikTok: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How to download from TikTok", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("1. Open TikTok and find the video", fontSize = 15.sp)
                Spacer(Modifier.height(10.dp))
                Text("2. Tap Share, then tap More", fontSize = 15.sp)
                Spacer(Modifier.height(10.dp))
                Text(
                    "3. Choose NazLoad — the download popup will appear",
                    fontSize = 15.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenTikTok,
                colors = ButtonDefaults.buttonColors(containerColor = GuideOrange),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Open TikTok", fontSize = 16.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

/**
 * First-launch setup: the user taps once, the engine is prepared
 * (updated + verified) and only then the app opens, ready to use.
 */
@Composable
fun EngineSetupDialog(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { /* must tap to continue */ },
        title = { Text("Download engine", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "NazLoad needs its download engine ready before " +
                        "first use. Tap below — everything is prepared " +
                        "automatically.",
                    fontSize = 15.sp
                )
                if (working) {
                    Spacer(Modifier.height(16.dp))
                    CircularProgressIndicator(color = GuideOrange)
                    Spacer(Modifier.height(10.dp))
                    Text(status, fontSize = 14.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !working,
                onClick = {
                    working = true
                    status = "Preparing engine…"
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            runCatching { EngineUpdater.cacheVersion(context) }
                            EngineUpdater.cacheVersion(context)
                        }
                        status = "Ready ✓"
                        onDone()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = GuideOrange),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    if (working) "Preparing…" else "Download engine",
                    fontSize = 16.sp
                )
            }
        },
        dismissButton = {}
    )
}
