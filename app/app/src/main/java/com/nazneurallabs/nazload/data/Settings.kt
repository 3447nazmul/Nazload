package com.nazneurallabs.nazload.data

import android.content.Context
import android.content.SharedPreferences

/** User settings, stored locally. Every value here changes real behavior. */
class Settings(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("nazload_settings", Context.MODE_PRIVATE)

    var wifiOnly: Boolean
        get() = prefs.getBoolean(KEY_WIFI_ONLY, false)
        set(value) = prefs.edit().putBoolean(KEY_WIFI_ONLY, value).apply()

    /** How many downloads may run at the same time (1..5). */
    var concurrentDownloads: Int
        get() = prefs.getInt(KEY_CONCURRENT, 3).coerceIn(1, 5)
        set(value) = prefs.edit()
            .putInt(KEY_CONCURRENT, value.coerceIn(1, 5)).apply()

    var nightMode: Boolean
        get() = prefs.getBoolean(KEY_NIGHT, false)
        set(value) = prefs.edit().putBoolean(KEY_NIGHT, value).apply()

    /** "internal" (default Downloads/NazLoad) or "sdcard". */
    var downloadLocation: String
        get() = prefs.getString(KEY_LOCATION, "internal") ?: "internal"
        set(value) = prefs.edit().putString(KEY_LOCATION, value).apply()

    companion object {
        private const val KEY_WIFI_ONLY = "wifi_only"
        private const val KEY_CONCURRENT = "concurrent_downloads"
        private const val KEY_NIGHT = "night_mode"
        private const val KEY_LOCATION = "download_location"
    }
}
