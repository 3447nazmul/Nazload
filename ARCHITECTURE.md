# NazLoad — ARCHITECTURE (planned, pre-build)

- **Stack:** Kotlin + Jetpack Compose (same proven toolchain as NazScan: AGP 8.12.3, Kotlin 2.2.20, Gradle 8.14.3, Temurin JDK 17, SDK 36; minSdk 26, targetSdk 36).
- **Engine:** youtubedl-android 0.18.1 (`io.github.junkfood02.youtubedl-android` library + ffmpeg + aria2c modules). Bundles CPython 3.11, yt-dlp, QuickJS. Runtime yt-dlp update via `YoutubeDL.updateYoutubeDL(context, UpdateChannel.NIGHTLY)` on launch (throttled).
- **Entry points:** MainActivity (paste/clipboard/popular sites), share intent `ACTION_SEND` text/plain + `ACTION_VIEW` for http(s) URLs → quality bottom sheet activity/dialog.
- **Downloads:** foreground service + notification (progress, pause/resume/cancel); aria2c external downloader for speed/resume; queue with configurable concurrency; files to `Downloads/NazLoad/` (scoped storage safe).
- **Library:** local index of completed downloads (title, thumbnail, size, path, date); play via system player intent; share/delete/rename.
- **Ads:** alternative network SDK (TBD at signup: InMobi/Start.io/AppLovin MAX). Banner on Home/Downloads; interstitial after a download completes, frequency-capped; never blocking a download. Consent screen where required.
- **Self-update:** version JSON hosted with website/GitHub release; check on launch; popup → download APK (DownloadManager or own downloader) → install intent via FileProvider; `REQUEST_INSTALL_PACKAGES` permission flow. Same signing key required for updates.
- **Signing:** own release keystore outside source tree, passwords via env vars only (NazScan pattern); keystore ZIP delivered to user; never committed.
- **Privacy:** no account, no analytics in v1; links processed on-device; ads SDK data disclosed in privacy policy page before launch.
- **Known limits:** curl_cffi unavailable on Android (some sites may fail intermittently); extractor breakage windows possible; age-restricted/private content needs cookies (out of v1 scope unless decided).
