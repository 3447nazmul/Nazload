# Review — browser page lost on tab switch + smoothness

Read-only review, 2026-12-18. Files: `MainActivity.kt`, `ui/BrowserScreen.kt`,
plus grep checks in `ui/PlayScreen.kt`, `ui/QualitySheet.kt`, `ui/HomeScreen.kt`.
No code edited.

## Root cause (exact)

The WebView itself is NOT destroyed — the keep-alive overlay works
(`MainActivity.kt:286-294`: `BrowserScreen` stays composed while
`browserStarted`, hidden under an opaque `Box` at :295-300, paused via
`visible` → `BrowserScreen.kt:166-168`). The page is lost purely by
navigation state:

- `MainActivity.kt:255` — Download tab `onClick = { screen = Screen.Main; tab = Tab.DOWNLOAD }`.
  It **always** goes to Home, even when a browser session is alive.
- User flow: YouTube in browser (`screen = Browser`) → Download starts,
  stays on page with toast (`MainActivity.kt:358-365`, correct) → taps
  Play (`:261` sets `screen = Main, tab = PLAY`) → taps Download tab →
  `:255` sets `screen = Main, tab = DOWNLOAD` = Home. The browser is
  still composed underneath with the YouTube page intact, but there is
  no navigation path back to it except tapping the YouTube site chip on
  Home again (which reopens the same page thanks to the
  `loadedStartUrl` guard, `BrowserScreen.kt:172-183`).

Secondary issues in the same area:

- `MainActivity.kt:254,260,266` — tab `selected` requires
  `screen == Screen.Main`, so while browsing no tab looks selected;
  Download tab should appear selected in the browser (it is the
  Download tab's content).
- `BrowserScreen.kt:192` Close (X) → `onClose = { screen = Screen.Main }`
  (`MainActivity.kt:290`) leaves `tab` unchanged — if the user arrived
  from Play tab, Close lands back on Play, not Home. Minor surprise.
- Back handling is fine: `BrowserScreen.kt:185-191` (fullscreen →
  WebView history → close), gated on `visible`.

## Fix proposal (navigation)

1. Track whether the browser is the Download tab's current content:
   add `var browserActive by remember { mutableStateOf(false) }`.
   `openBrowser()` (:114-118) sets `browserActive = true`;
   BrowserScreen `onClose` sets `browserActive = false; screen = Main; tab = DOWNLOAD`.
2. Download tab onClick:
   `if (browserActive) screen = Screen.Browser(browserStartUrl) else { screen = Screen.Main; tab = Tab.DOWNLOAD }`
   (the `Screen.Browser` url value is unused for loading — `startUrl`
   comes from `browserStartUrl` — so this never reloads the page).
   Play/Settings onClick unchanged (`screen = Main`, tab set) —
   `browserActive` stays true, so Download returns to the page.
3. `selected` for Download item: `tab == Tab.DOWNLOAD && (screen == Screen.Main || screen is Screen.Browser)`
   — simpler: `screen is Screen.Browser || (screen == Screen.Main && tab == Tab.DOWNLOAD)`.
4. Optional SnapTube-like touch: long-press / re-tap Download while in
   browser goes Home (`browserActive = false`). Only if user wants it;
   default re-tap should do nothing (page stays).

This preserves the exact page, scroll position, and playback state
(WebView never recomposed away; `onPause`/`onResume` already handled).

## Smoothness / recomposition hot spots

1. **Root-level tasks collection** — `MainActivity.kt:121`
   `val tasks by DownloadManager.tasks.collectAsState()` recomposes the
   whole root (Scaffold, nav bar, BrowserScreen, Home/Play) on every
   progress update (~4×/s during a download). Fix: collect tasks only
   where needed — PlayScreen already collects its own
   (`PlayScreen.kt:86`); Home needs only the active count, so pass a
   `StateFlow<Int>`/derived count, or move `collectAsState` into a
   small composable. `completedCount` (:122) can be a `map`+`distinctUntilChanged` flow.
2. **Browser progress state** — `BrowserScreen.kt:78,154-156`:
   `onProgressChanged` writes `progress` state, recomposing the whole
   BrowserScreen (toolbar, address field, AndroidView) many times per
   page load. Fix: isolate the progress bar in its own composable
   reading the state, or throttle updates (only when value changes by
   ≥5 or reaches 100). Same for `addressText` writes in
   `onPageStarted/doUpdateVisitedHistory` (:124-143) — fires often on
   YouTube SPA navigation; guard with `if (addressText != new)`.
3. **QualitySheet elapsed timer** — `QualitySheet.kt:107-115`:
   `elapsedSec++` every second recomposes the whole sheet while
   loading. Acceptable, but isolate the loading text composable so the
   option list doesn't recompose once Ready (timer keeps running —
   cancel it when state is Ready/Error).
4. **Sheet scroll shake** — already mitigated (`sheetGesturesEnabled = false`,
   max height) per test9; remaining risk is `verticalScroll` inside
   `ModalBottomSheet` with `skipPartiallyExpanded = false` — if shake
   persists, set `skipPartiallyExpanded = true` + fixed max height, or
   move options into a `LazyColumn` with `nestedScroll` connection.
   PlayScreen list already uses keys (`PlayScreen.kt:212,214`) — good.
5. **WebView under opaque overlay** — hidden WebView still composed
   and laid out full-size under Home/Play (`MainActivity.kt:286-300`);
   paused, so cost is mostly layout. Could set `Modifier.size(1.dp)`
   when hidden, but that can reset viewport/scroll on some sites —
   keep as is; correctness first.
6. **HomeScreen** — `verticalScroll` column (`HomeScreen.kt:78`) is
   fine for its size; no lazy needed.

## Priority order

1. Navigation fix above (the reported bug) — small, low risk.
2. Tasks collection scoping (biggest jank win during downloads).
3. Browser progress/address state isolation + write guards.
4. QualitySheet timer isolation/cancel.
