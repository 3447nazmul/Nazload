package com.nazneurallabs.nazload.engine

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.nazneurallabs.nazload.BuildConfig
import java.io.File
import java.net.URL
import org.json.JSONObject

/** In-app update: checks update.json on GitHub, downloads APK, installs. */
object Updater {
    private const val UPDATE_URL =
        "https://raw.githubusercontent.com/3447nazmul/Nazload/main/update.json"

    data class Update(val versionCode: Int, val apkUrl: String, val notes: String)

    fun check(): Update? = runCatching {
        val text = URL(UPDATE_URL).openConnection().apply {
            connectTimeout = 8000; readTimeout = 8000
        }.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(text)
        val code = json.getInt("versionCode")
        if (code <= BuildConfig.VERSION_CODE) return null
        Update(code, json.getString("apkUrl"), json.optString("notes"))
    }.getOrNull()

    fun downloadAndInstall(context: Context, update: Update) {
        val dir = File(context.filesDir, "updates").apply { mkdirs() }
        val apk = File(dir, "NazLoad-update.apk")
        URL(update.apkUrl).openStream().use { input ->
            apk.outputStream().use { input.copyTo(it) }
        }
        val uri = FileProvider.getUriForFile(
            context, context.packageName + ".fileprovider", apk
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
