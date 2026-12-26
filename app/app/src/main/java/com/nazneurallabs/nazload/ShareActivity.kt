package com.nazneurallabs.nazload

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazneurallabs.nazload.data.Urls
import com.nazneurallabs.nazload.engine.DownloadManager
import com.nazneurallabs.nazload.ui.QualitySheet

/**
 * Receives "Share" from TikTok/YouTube/Facebook etc. and shows the
 * download quality popup directly over the other app, like
 * SnapTube — no need to open NazLoad first. After starting, asks
 * View (open NazLoad) or Background download (stay here).
 */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sharedText = intent?.getStringExtra(Intent.EXTRA_TEXT)
        val url = Urls.extractFirstUrl(sharedText)
        if (url == null) {
            Toast.makeText(
                this, "No link found in the shared text", Toast.LENGTH_LONG
            ).show()
            finish()
            return
        }
        // Start fetching immediately, before UI composes, so the
        // panel opens as fast as possible.
        com.nazneurallabs.nazload.engine.InfoStore
            .prefetch(this, url)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                var started by remember { mutableStateOf(false) }
                if (!started) {
                    QualitySheet(
                        url = url,
                        onDismiss = { finish() },
                        onStartDownload = { title, thumb, option, dur, info ->
                            DownloadManager.enqueue(
                                url, title, thumb, option, dur, info
                            )
                            started = true
                        }
                    )
                } else {
                    // Dark card like the reference, own colours.
                    androidx.compose.material3.Surface(
                        color = Color(0xFF1C1C1E),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    ) {
                        androidx.compose.foundation.layout.Column(
                            horizontalAlignment =
                                androidx.compose.ui.Alignment.CenterHorizontally,
                            modifier = Modifier.padding(22.dp)
                        ) {
                            androidx.compose.foundation.layout.Box(
                                contentAlignment =
                                    androidx.compose.ui.Alignment.Center,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(
                                        androidx.compose.foundation.shape
                                            .CircleShape
                                    )
                                    .background(Color(0xFFF4511E))
                            ) {
                                Text(
                                    "↓",
                                    color = Color.White,
                                    fontSize = 30.sp,
                                    fontWeight =
                                        androidx.compose.ui.text.font
                                            .FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                "Download started!",
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight =
                                    androidx.compose.ui.text.font
                                        .FontWeight.Bold
                            )
                            Spacer(Modifier.height(18.dp))
                            androidx.compose.foundation.layout.Row(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { finish() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF2C2C2E),
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(24.dp),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Not now", fontSize = 15.sp) }
                                Spacer(Modifier.width(12.dp))
                                Button(
                                    onClick = {
                                        startActivity(
                                            Intent(
                                                this@ShareActivity,
                                                MainActivity::class.java
                                            ).putExtra(
                                                MainActivity.EXTRA_OPEN_PLAY,
                                                true
                                            )
                                        )
                                        finish()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFF4511E),
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(24.dp),
                                    modifier = Modifier.weight(1f)
                                ) { Text("View", fontSize = 15.sp) }
                            }
                        }
                    }
                }
            }
        }
    }
}
