# NazLoad — Security Review (2026-12-17)

Read-only audit. No code was changed.

**Scope:** all Kotlin sources under
`app/app/src/main/java/com/nazneurallabs/nazload/` (17 files),
`app/app/src/main/AndroidManifest.xml`, `app/app/src/main/res/xml/file_paths.xml`,
and `app/app/build.gradle.kts`. Line references below are per-file.
The youtubedl-android library internals were not audited; its AAR manifests
were checked and add no permissions (only `minSdkVersion 24`).

**Overall:** the codebase is small, has no analytics/accounts/trackers, no
JavaScript bridge, no overlay/accessibility/SMS permissions, and generally
follows least-privilege. The serious risks are not classic code bugs; they
are (1) a premature install-packages permission, (2) the engine
self-update channel executing downloaded code, (3) over-broad FileProvider
roots, (4) exported entry points that auto-fetch attacker-chosen URLs, and
(5) category-level malware/PUP flagging risk that must be managed before
public distribution. No Critical finding in the current code.

---

## High

### H1. `REQUEST_INSTALL_PACKAGES` declared before the update feature exists
- **Where:** `AndroidManifest.xml:13`. No code uses it yet (no updater,
  no install intent anywhere in the sources).
- **Risk:** This is one of the strongest malware/PUP heuristics used by
  Play Protect and third-party AVs, especially combined with a downloader
  category, a foreground service, and runtime-extracted native binaries.
  APKPure review will also ask why it is there. It buys nothing today.
- **Fix:** Remove the permission until the in-app updater actually ships.
  When it ships, request it only at the moment the user taps
  "Download update" (send them to the per-app "Install unknown apps"
  settings screen), never at first launch. See §Update mechanism for the
  full requirements that must land in the same release.

### H2. Engine auto-update downloads and executes code, silently, daily
- **Where:** `EngineUpdater.kt:21-24` (`updateYoutubeDL(..., NIGHTLY)`),
  called automatically from `NazLoadApp.kt:24` at most once per 24 h
  (`EngineUpdater.kt:37-43`), plus a manual button in Settings.
- **Risk:** This is a remote-code-execution channel by design: yt-dlp is
  Python code downloaded from the internet and then run with the app's
  full permissions (network, storage, foreground service). The app code
  does no pinning and no signature/hash verification of its own; it
  trusts TLS plus whatever the library/upstream does. A compromised
  yt-dlp nightly build or a MITM on a hostile network (TLS is the only
  barrier) compromises every install within a day, with no user consent
  and no visible sign. This is the standard architecture for yt-dlp
  apps (Seal does the same), so it is not a reason to abandon it — but
  it must be treated as the app's biggest trust decision.
- **Fix:**
  - Use `UpdateChannel.STABLE` instead of `NIGHTLY` unless nightly is
    proven necessary; stable releases are rarer and better reviewed.
  - Verify what integrity checking `updateYoutubeDL` actually performs
    (checksum/signature against the GitHub release) and record the
    answer in the project docs; do not assume.
  - Disclose it plainly in the privacy policy and in Settings
    ("the download engine updates itself from the yt-dlp project").
  - Add a user-visible on/off setting for automatic engine updates.
  - Never let the engine update change app behavior beyond extraction
    (no new permissions can come from it — keep it that way).

### H3. FileProvider exposes the entire private storage roots
- **Where:** `res/xml/file_paths.xml:3-5` — `files-path path="."`,
  `cache-path path="."`, `external-files-path path="."`.
- **Risk:** Any file under internal files, cache, or app-specific
  external storage can be minted a `content://` URI: `library.json`
  (full download history), engine files, partial downloads, future
  update APKs, anything later stored there. Grants are per-URI, but the
  provider root being "everything" means one leaked or over-shared URI
  pattern, or one future feature that shares a directory listing, exposes
  far more than intended. `external-files-path` is additionally readable
  by other apps holding storage permission on older Android versions.
- **Fix:** Narrow to the exact subdirectories that need sharing, e.g.
  `files/updates/`, `cache/shared/`, `external-files/downloads/` only.
  Remove roots that nothing uses yet (cache/internal are currently only
  anticipating the updater).

### H4. Exported entry points auto-fetch attacker-chosen URLs
- **Where:** `ShareActivity` exported (`AndroidManifest.xml:43-54`,
  `ShareActivity.kt:16-26`); `MainActivity` exported as launcher and
  reads `EXTRA_SHARED_URL` from any caller's intent
  (`MainActivity.kt:62`, auto-opens the quality sheet at
  `MainActivity.kt:114-116`), which immediately runs
  `YoutubeDL.getInfo(url)` (`ui/QualitySheet.kt:127-130`).
- **Risk:** Any installed app (or a web page via share) can make NazLoad
  issue network requests to an arbitrary URL from the user's IP address,
  with the user's network position — including LAN addresses
  (`https://192.168.x.x/...`) — without the user tapping anything inside
  NazLoad. That is a mild SSRF/tracking primitive and a surprise-data-use
  issue. The shared text length is also unbounded before regex scanning
  (`data/Urls.kt:12-17`).
- **Fix:** For externally supplied URLs, show the link and require one
  explicit tap ("Get video info") before any fetch, or at minimum skip
  auto-fetch when the launch did not come through the share sheet.
  Cap shared-text length (e.g. 4 KB) before regex. Consider blocking
  private/loopback hosts for auto-fetched URLs.

---

## Medium

### M1. WebView hardening is implicit, not explicit
- **Where:** `ui/BrowserScreen.kt:84-90` — JavaScript and DOM storage on
  (needed for video sites), media autoplay allowed. Good: **no**
  `addJavascriptInterface` anywhere, no `onReceivedSslError` override
  (default = cancel, correct), no download listener (web pages cannot
  trigger drive-by file downloads), no file-chooser/geolocation/
  camera/mic permission handlers (all default-deny), multiple windows
  not enabled.
- **Risk:** File/content access and mixed-content behavior are left to
  platform defaults, which vary by API level and have changed before.
  `shouldOverrideUrlLoading` (`BrowserScreen.kt:92-101`) allows `http://`
  navigations (cleartext is then blocked by
  `usesCleartextTraffic="false"`, `AndroidManifest.xml:28`, which is the
  safe outcome but makes http sites fail confusingly). Non-http(s)
  schemes are swallowed silently — safe, but `intent://` deep links from
  sites simply die.
- **Fix:** Set explicitly: `allowFileAccess = false`,
  `allowContentAccess = false`, `allowFileAccessFromFileURLs = false`,
  `allowUniversalAccessFromFileURLs = false`,
  `mixedContentMode = MIXED_CONTENT_NEVER_ALLOW`, and
  `setSafeBrowsingEnabled(true)` on API 26+. Keep the scheme allowlist;
  optionally upgrade `http://` address-bar input to `https://`.

### M2. Browser sessions persist with no way to clear them
- **Where:** `ui/BrowserScreen.kt:84-85` (DOM storage; cookies persist
  by default). Users will log in to Facebook/Instagram/YouTube inside
  the app browser (the screenshots already show YouTube use).
- **Risk:** Persistent logged-in sessions inside a downloader app are a
  credential-phishing and session-theft surface, and users reasonably
  expect a "clear browsing data" control. The privacy policy must also
  disclose that browsing happens in-app and cookies are stored.
- **Fix:** Add "Clear browser data" in Settings (cookies, DOM storage,
  cache, history). Disclose in the privacy policy. Never read or export
  WebView cookies to the download engine without explicit user action
  and disclosure (cookie export for age-restricted content would be a
  major privacy escalation — treat as a separate decision if ever
  proposed).

### M3. Downloaded-file type and name handling trusts the extractor
- **Where:** output template `%(title).80s.%(ext)s`
  (`engine/DownloadManager.kt:182`); finished file picked as "largest
  non-.part file in task dir" (`DownloadManager.kt:212-216`); published
  to `Downloads/NazLoad` with MIME guessed from extension, fallback
  `application/octet-stream` (`DownloadManager.kt:224-261`); pre-Android-10
  path uses `copyTo(dest, overwrite = true)` (`DownloadManager.kt:249`).
- **Risk:**
  - Path traversal via title is mostly mitigated upstream (yt-dlp
    sanitizes separators in filenames) and by MediaStore, and
    `file.name` cannot contain separators — residual risk is low, but
    the app itself does no validation, so it inherits upstream behavior
    blindly.
  - No extension allowlist: the "Best quality" selector
    (`engine/FormatOptions.kt:51-59`) has no merge format, so the
    resulting extension is whatever the site provides. A crafted source
    could land an `.html`/`.svg`/`.apk`-named file in the public
    Downloads folder under NazLoad's name; opening it later (the app
    grants read access to a chosen player, `MainActivity.kt:161-164`)
    could hand active content to a browser/other app.
  - `overwrite = true` on API ≤ 28 silently overwrites an existing file
    with the same title in `Downloads/NazLoad` (data loss; also lets a
    crafted title replace a user's earlier download).
  - Task temp dirs live in app-specific **external** storage
    (`DownloadManager.kt:263-267`); on older Android, other apps with
    storage permission can read/plant files there, and
    `cancel()`'s `deleteRecursively()` (`DownloadManager.kt:100`) on a
    planted symlink tree could delete outside the task dir.
- **Fix:** Allowlist final extensions (`mp4, webm, mkv, mp3, m4a`);
  rename or refuse anything else before publishing. Never overwrite:
  de-duplicate the display name (`name (1).mp4`). Prefer internal
  storage for temp dirs, or verify canonical paths before recursive
  delete. Sanitize the final display name in app code as defense in
  depth (strip separators/control chars, cap length).

### M4. Thumbnail fetch: unbounded download, arbitrary URL
- **Where:** `ui/QualitySheet.kt:399-407` (`loadBitmap`): opens any URL
  from extractor metadata, no response-size cap, no decode bounds,
  follows redirects by default.
- **Risk:** A malicious/compromised extractor response can point the
  thumbnail at a huge image (OOM crash), a LAN address (request from
  the user's network position), or a tracking endpoint. Cleartext is
  blocked app-wide, which limits this to https.
- **Fix:** Cap bytes read (e.g. 2 MB), decode with `inSampleSize` bounds,
  and skip non-https thumbnail URLs.

### M5. No download size / disk-space guard
- **Where:** `engine/DownloadManager.kt` (enqueue/execute paths).
- **Risk:** A very large or endless stream fills device storage
  (denial of service against the user's own phone, failed system
  updates, other apps breaking). aria2c multi-connection makes this
  fast. There is also no handling that distinguishes "disk full" in the
  error shown.
- **Fix:** Check free space against estimated size before starting;
  warn above a threshold (e.g. 2 GB); surface a clear disk-full error.

### M6. `getInfo` timeout does not stop the engine process
- **Where:** `ui/QualitySheet.kt:127-130` — `withTimeout(120_000)`
  around `YoutubeDL.getInfo(url)`.
- **Risk:** Coroutine timeout abandons the wait but the underlying
  Python process keeps running (no process ID is registered for
  `getInfo(url)`), consuming CPU/network and possibly stacking up on
  retries.
- **Fix:** Use a request variant that registers a process ID and call
  `destroyProcessById` on timeout/dismiss, or document the limitation
  and rate-limit retries.

### M7. Privacy-policy link currently points to a page that does not exist
- **Where:** `MainActivity.kt:277-278`
  (`https://nazneurallab.blogspot.com/p/nazload-privacy-policy.html`),
  linked from Settings (`ui/SettingsScreen.kt:144-146`).
- **Risk:** Shipping with a dead privacy link is a trust and
  store-review (APKPure) problem, and the policy is where engine
  auto-update, in-app browsing/cookies, ads SDK data collection, and
  download-history storage must be disclosed.
- **Fix:** Publish the policy page before any public APK; keep the
  in-app link and website page in sync; update it **before** the ads
  SDK ships, not after.

---

## Low

- **L1. Release build not minified** — `app/build.gradle.kts:53`
  (`isMinifyEnabled = false`). Not a vulnerability, but larger APK and
  trivially readable code/strings. Enable R8 for release with tested
  keep rules (Jackson-mapped yt-dlp models use reflection — verify
  `getInfo` still parses after shrinking; a broken shrink is worse than
  none).
- **L2. No `.gitignore`, no `LICENSE`/`NOTICE` in the project yet.**
  Before the first GitHub push, ignore keystore (`*.keystore`, `*.jks`),
  APK/AAB, `local.properties`, build dirs. Signing passwords via
  environment variables and keystore outside the tree
  (`app/build.gradle.kts:45-48`) are already correct — keep them that
  way; never commit the keystore (same rule as NazScan).
- **L3. URL argument-injection surface is small but should stay closed.**
  URLs reaching yt-dlp always carry an `http(s)://` prefix and no
  whitespace (`data/Urls.kt:6-17`, address bar prefixes https), and
  format selectors are built only from integer heights
  (`engine/FormatOptions.kt:76-77`) — good. Keep it that way: never
  pass user text as a yt-dlp option, and consider adding
  `--no-config` equivalents if the library supports them so a planted
  config file cannot inject options (verify where the library reads
  `config.txt` from; it must be app-private).
- **L4. yt-dlp media fetch ignores Android cleartext policy.** Python
  does not obey `usesCleartextTraffic`; extractors can return `http://`
  media URLs, so downloaded bytes can traverse cleartext and be
  substituted by a network attacker. Integrity risk is limited to the
  media file itself. Mitigation is limited; note in docs, prefer
  https sources where the extractor offers a choice.
- **L5. Notification shows the video title** (`engine/DownloadService.kt:99`),
  visible on the lock screen. Set notification visibility to private or
  use generic text ("Downloading…") with details only after unlock.
- **L6. Raw engine error text shown to users**
  (`engine/DownloadManager.kt:285-293`, `ui/QualitySheet.kt` error path)
  can include URLs/paths. Minor information disclosure to the device
  owner only; keep truncation, consider mapping common errors to plain
  language.
- **L7. Clipboard read is tap-only** (`ui/HomeScreen.kt:181`) — correct
  pattern; keep it. Do not add auto-detect-on-open clipboard reading
  without weighing the privacy optics (it was in the original feature
  proposal; foreground clipboard reads are exactly what Vidmate was
  accused of abusing in the background).
- **L8. `allowBackup="false"`** (`AndroidManifest.xml:21`) — good for
  download-history privacy; keep. `library.json` is plaintext in
  app-private storage (`data/Library.kt:25-26,75`), standard for this
  app class; writes are not atomic, corruption degrades to empty list
  (handled, `data/Library.kt:46-48`).
- **L9. minSdk 24** (`app/build.gradle.kts:14`) means old, unpatched
  WebViews on Android 7 devices. Inherent to reach; the WebView
  hardening in M1 matters most there.
- **L10. `extractNativeLibs="true"` + legacy packaging**
  (`AndroidManifest.xml:22`, `app/build.gradle.kts:57-62`) is required
  by the engine but is also an AV heuristic input and prevents some
  platform protections. Keep, document why, revisit if the library
  ever supports non-legacy packaging.

---

## Update mechanism (planned, not yet implemented)

No updater code exists yet — only the permission (H1) and a FileProvider
comment anticipating it. When built, all of the following are required
in the same release; partial implementation is worse than none:

1. **Transport:** HTTPS only, from a domain/account the project controls
   (website or GitHub releases). No cleartext, no URL taken from
   untrusted input.
2. **Integrity:** the version manifest (JSON) must carry the APK's
   SHA-256, and the app must verify the downloaded file's hash before
   offering install. Stronger: sign the manifest with an offline key
   and verify the signature in-app, so a compromised web host alone
   cannot push a malicious update. Publish the same SHA-256 on the
   website (already planned) for manual verification against clones.
3. **Authenticity:** before firing the install intent, verify the
   downloaded APK's package name equals `com.nazneurallabs.nazload`
   and its signing certificate matches the installed app's certificate.
   Android enforces same-signature for updates, but the system prompt
   does not show the signer — without the in-app check, a user can be
   social-engineered into installing a look-alike under a different
   package. Never offer install for a mismatched package.
4. **No downgrade:** only offer versions with `versionCode` greater
   than the installed one; reject equal/lower even if the manifest says
   otherwise (downgrade to a known-vulnerable build is a classic
   update-channel attack).
5. **User consent:** popup with "Later" (already designed), download
   only after tap, install only via the system prompt. No silent
   install, no forced update, no dark patterns — forced-update behavior
   is both a PUP signal and the top SnapTube complaint.
6. **Permission timing:** `REQUEST_INSTALL_PACKAGES` appears only with
   this feature (H1), requested in context.
7. **Key custody:** the release keystore is the update channel's root
   of trust. Same rules as NazScan: local-only, ZIP to the owner,
   password never in chat/files/repo, never committed. Losing it means
   no updates for existing installs, ever.

---

## GPL-3.0 obligations (youtubedl-android)

- `library`, `ffmpeg`, `aria2c` 0.18.1 are GPL-3.0
  (`app/build.gradle.kts:89-91`); ffmpeg/aria2c also carry their own
  upstream licenses. yt-dlp itself is Unlicense; Python is PSF;
  QuickJS is MIT.
- **Corresponding source:** distributing the APK obligates offering the
  complete corresponding source of the whole app (GPLv3 §6), including
  build scripts. The planned public GitHub repo satisfies this only if
  it is actually published at or before first public distribution and
  kept in sync with shipped versions (tag releases).
- **License texts and notices:** include the GPL-3.0 text and copyright
  notices in the repo (`LICENSE`) and in the app (an "Open source
  licenses" screen under About). Neither exists yet.
- **No additional restrictions:** ads SDK terms must not impose
  restrictions on recipients' GPL rights. Linking a proprietary ads SDK
  into a GPL-3.0 app is legally grey territory (GPLv3 §7); many apps do
  it, but it should be a conscious, recorded decision when the ad
  network is chosen — prefer networks whose SDK terms are least
  restrictive, and keep the SDK integration isolated and replaceable.
- **Modified engine:** if the bundled yt-dlp/engine is ever patched,
  mark changes and date them (GPLv3 §5). Unmodified library use still
  triggers the source-offer duty for the combined work.
- Trademark/branding is separate: GPL does not grant rights to the
  NazLoad name/logo, and the app must not imply endorsement by yt-dlp,
  YouTube, or the sites it downloads from.

---

## Malware / PUP flagging risk

This app category starts under suspicion. Current risk inputs:

| Signal | Present? | Note |
|---|---|---|
| Video downloader for YouTube etc. | Yes | Category itself; Play Store impossible, Play Protect warnings likely |
| `REQUEST_INSTALL_PACKAGES` | Yes, unused | Remove now (H1) — biggest avoidable signal |
| Self-updating executable code (engine) | Yes | Standard for yt-dlp apps; disclose, use stable channel (H2) |
| Runtime-extracted native binaries (Python/ffmpeg/aria2c) | Yes | Required by engine; legacy packaging (L10) |
| Foreground service `dataSync` | Yes | Justified, visible notification, exported=false — keep |
| Built-in browser + JS | Yes | Normal for category; hardening in M1/M2 |
| Overlay / accessibility / SMS / contacts | No | Keep it that way permanently |
| Silent/background clipboard reading | No | Keep tap-only (L7) |
| Obfuscation-looking behavior | No | R8 minify (L1) is normal; avoid packers/protectors |
| Ads SDK (future) | Not yet | Choose network carefully; frequency-cap interstitials; never block downloads; disclose data collection before shipping |

Mitigations that actually move the needle: remove the install
permission until needed, consistent release signing key, public source
repo, live privacy policy, APKPure verified-developer listing, website
SHA-256 publication, and honest in-app disclosure of engine updates.
Expect some AV false positives regardless; budget for submitting false-
positive reports with the source link.

---

## What is already done well

- No analytics, accounts, trackers, or third-party SDKs beyond the
  engine; no data leaves the device except to the sites the user opens.
- Least-privilege permissions overall; storage write capped at
  `maxSdkVersion 28`; no broad storage/media access.
- `usesCleartextTraffic="false"`, `allowBackup="false"`, service and
  provider `exported="false"`, `PendingIntent` immutable
  (`engine/DownloadService.kt:44-49`).
- No JavaScript bridge, no SSL-error bypass, no WebView download
  listener, scheme allowlist in the browser.
- Clipboard only on explicit Paste tap.
- Signing keystore outside the source tree, passwords from environment
  only (`app/build.gradle.kts:45-48`).
- Format selectors and audio parameters built from typed values, not
  user strings; error messages truncated before display.

## Pre-release checklist (security items only)

1. Remove `REQUEST_INSTALL_PACKAGES` (H1) — or ship the full updater
   requirements with it.
2. Engine update: stable channel decision, integrity behavior verified
   and documented, disclosure + user toggle (H2).
3. Narrow FileProvider roots (H3).
4. External-URL auto-fetch requires a tap; cap shared text (H4).
5. Explicit WebView hardening + clear-browsing-data setting (M1, M2).
6. Extension allowlist + no-overwrite publish + name sanitization (M3).
7. Thumbnail size/bounds caps (M4); disk-space guard (M5).
8. Privacy policy page live and accurate, incl. engine updates,
   in-app browsing, download history, future ads (M7).
9. `LICENSE` + notices in repo and in-app; source repo public and
   tagged per release; `.gitignore` before first commit (GPL, L2).
10. R8 release build tested end-to-end, or consciously deferred (L1).
