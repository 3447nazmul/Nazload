# Review: TikTok download button + login-walled sites (2026-12-18)

Read-only review of `ui/BrowserScreen.kt` and `data/Urls.kt`. No code changed.

## 1. Why TikTok shows no Download button

- The floating Download button only renders when `Urls.isLikelyVideoPage(currentUrl)`
  is true (`ui/BrowserScreen.kt:261-282`).
- For TikTok the rule is `path.contains("/video/")` or host `vt.`/`vm.`
  (`data/Urls.kt:105`). The Popular Sites entry opens `https://www.tiktok.com`
  (`ui/HomeScreen.kt:54`) — the For You feed. TikTok's mobile web feed is a
  single-page app: scrolling/swiping videos does **not** change the URL to
  `/@user/video/<id>`; it stays on `/` (or `/foryou`). So the rule never fires
  while the user watches feed videos, and no button appears. It would only
  appear after tapping through to a canonical video page — which the
  "install the app" interstitial actively prevents.
- Same class of miss elsewhere: Facebook watch/feed SPA URLs, Instagram feed
  (only `/reel/`, `/p/`, `/tv/` match, `data/Urls.kt:106-107`), X timeline
  (only `/status/` matches, `data/Urls.kt:111`).

### Fix proposals (in order of value)

1. **Always show the Download button on known video-site hosts** (tiktok,
   instagram, facebook, x, youtube), not only on canonical video URLs. On a
   feed page, tapping it can try the current URL; yt-dlp will fail cleanly if
   there is no single video, and the sheet already shows a friendly error.
   Better UX than a missing button. Keep the stricter rule for unknown hosts.
2. **Detect the current TikTok video from the page**: inject JS on
   `onPageFinished`/periodically to read the canonical link
   (`document.querySelector('link[rel=canonical]')`) or the active video's
   anchor href (`a[href*="/video/"]` nearest the playing `<video>`), and use
   that as the download URL. This is what makes feed downloads actually work.
   Moderate effort, needs care to not fight the page.
3. Widen patterns as a cheap partial fix: TikTok `/@…` profile pages and
   `/foryou`, `/following`, `/live` paths count as "video site" for proposal 1.

## 2. "Install app" popups

- Non-http(s) schemes are already swallowed: `shouldOverrideUrlLoading`
  returns true for `intent://`, `market://`, `tel:` etc.
  (`ui/BrowserScreen.kt:118-127`), so tapping "Open in app" does nothing
  instead of leaving NazLoad. Good.
- But the visible popup/banner itself is page DOM (TikTok/Instagram/Facebook
  web interstitials), not a navigation. Blocking options:
  1. **JS injection to hide known banners**: after `onPageFinished`, inject a
     small script that removes elements matching common app-banner selectors /
     text ("Open in app", "Use the app", smart-app-banner meta). Fragile,
     per-site maintenance, but effective for TikTok/Instagram.
  2. **Desktop UA for TikTok only**: TikTok serves a fuller web player and
     fewer app walls to desktop UAs. Trade-off: layout may be less
     phone-friendly; test before shipping. Current UA is mobile Chrome 131
     (`ui/BrowserScreen.kt:109-111`).
  3. Do nothing about the banner but make the Download button visible anyway
     (proposal 1 above) — the user can ignore the popup. Cheapest, honest.

## 3. Login-walled sites (Instagram/Facebook/X) — what can work

Current state: **no cookie plumbing at all**. CookieManager is only used for
third-party-cookie acceptance (`ui/BrowserScreen.kt:114-115`) and clearing
(`ui/SettingsScreen.kt:165`). yt-dlp requests carry no `--cookies`, so:

- Public TikTok/X/Facebook videos: yt-dlp usually works logged-out.
- Instagram: anonymous requests now mostly hit a login wall (yt-dlp issues
  #14241/#11151; extractor needs a `sessionid` cookie for its reliable path).
  Paste/share of a public reel may still work sometimes; in-browser browsing
  will demand login. This matches the user's report.
- Private/age-gated anything: impossible without cookies.

### Realistic fix: WebView cookies → yt-dlp (proven pattern)

This is exactly what YTDLnis does (built-in cookie browser: sign in inside
the app, it generates the cookie file) and Seal supports (Use Cookies for
private YouTube/Facebook/Instagram). Reusing the installed Instagram/Facebook
app's session is **not possible** on non-rooted Android (per-app sandbox;
WebView cookie store is separate from Chrome and native apps).

Concrete NazLoad implementation:

1. User logs in inside the existing built-in browser (already possible).
2. On download/info-fetch for a known host, read
   `CookieManager.getInstance().getCookie(url)` after `flush()`, write a
   Netscape-format `cookies.txt` in app-private storage (domain, TRUE, /,
   secure flag, expiry far future, name, value per cookie), pass
   `--cookies <file>` to both the `--dump-single-json` fetch and the
   download request. Also pass the same UA via `--add-header "User-Agent:…"`
   so the session matches the browser that minted it.
3. Only attach cookies for the matching site's domains; never send one
   site's cookies to another. Keep the file app-private, delete with
   "Clear browser data", disclose in privacy policy (cookies stay on device,
   used only to fetch the video the user asked for).
4. UX: if info fetch fails with a login-wall error on Instagram/Facebook,
   show "Log in to Instagram in the browser tab, then try again" instead of
   the raw yt-dlp error. That answers the user's "কাজ করে নাকি বুঝতে পারছি না"
   directly in-app.

Caveats: cookie sessions expire and can be checkpoint-challenged; Instagram
may flag the account if abused — normal personal use is the established
pattern (YTDLnis/Seal ship it), but never promise it always works.

## Priority order

1. Always-visible Download button on known video hosts (small change,
   `ui/BrowserScreen.kt:261` + host list in `data/Urls.kt`).
2. Cookie plumbing WebView → yt-dlp + login-wall friendly error (medium;
   unlocks Instagram/Facebook).
3. TikTok feed canonical-URL JS extraction (medium; makes feed downloads
   target the right video).
4. App-banner hiding JS / per-site UA (small-medium, fragile; optional).
