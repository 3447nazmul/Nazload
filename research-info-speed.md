# NazLoad — making the quality panel appear fast (research, 2026-12-18)

Problem: tapping Download waits 10–30s for yt-dlp `--dump-single-json`
extraction before the resolution panel shows. SnapTube feels instant.

## Why SnapTube is instant (and we can't fully copy it)
SnapTube is a native app (~29 MB) with its own extraction scripts and
caching; it does not boot a Python interpreter per request, and popular
videos are likely cached server-side / in-app. No public source documents
its internals precisely — treat "server-side extraction" as unverified.
What is documented: search-first flow, per-result quality popup, caching
of recent searches. Sources: kitedownloader.app comparison (Aug 2026
listing data), slideserve internals guide (low authority).
Our floor: youtubedl-android spawns CPython + yt-dlp per execute() call;
process start + extractor import alone is seconds on a mid phone, before
any network. So the win is (a) fewer network requests, (b) starting
extraction BEFORE the tap, (c) showing the panel instantly with
skeleton/cached data.

## Ranked, proven levers

### 1. Prefetch on video-page detection (biggest perceived win)
When the built-in browser lands on a watch page (URL matches
youtube.com/watch, youtu.be, shorts), start info extraction in the
background immediately and cache by video ID. By the time the user taps
Download (usually seconds later), panel opens from cache instantly.
Trade-offs: wasted extraction if user never downloads (data + battery);
rapid extraction without downloads is exactly the pattern YouTube bot
checks flag — prefetch only the current video page, debounce URL
changes, one at a time, cancel on navigation away.
Source: ytdlp.org metadata guide (bot-check warning on rapid-fire
extraction).

### 2. Optimistic panel + cache
Open the sheet immediately with title/thumbnail/duration taken from the
WebView page (og:title / document.title) and a loading shimmer on the
format rows; fill formats when extraction returns. Cache info JSON per
video ID in memory (already partly done) + disk with short TTL
(media URLs expire within hours — cache formats/sizes for display,
re-extract or reuse within ~1h for download).
Source: ytdlp.org (signed URLs expire after a few hours).

### 3. Fewer extractor requests (extractor-args)
- `--extractor-args "youtube:skip=dash,hls,translated_subs"` — skips
  DASH/HLS manifest downloads and auto-translated subtitle lists.
  Trade-off: loses HLS-only formats (live streams, some 1080p HLS from
  web_safari) — acceptable for VOD panel; keep full extraction as
  fallback if format list looks empty.
- `player_skip=webpage,configs,initial_data` — skips initial webpage,
  client configs, next/initial-data requests. Docs warn: missing
  formats/metadata possible. `player_skip=js` is NOT safe now: since
  yt-dlp 2025.11.12 the JS runtime (bundled QuickJS) solves signature/
  n-challenge; skipping js drops formats needing decryption.
- Single player client instead of default multi-client
  (`android_vr,web,web_safari` default per recent docs): e.g.
  `player_client=android_vr` cuts parallel client requests.
  Trade-offs: android_vr formats can hit SABR/403 and missing-PO-token
  skips; web-only needs JS solving; pinning a client breaks when
  YouTube changes it (our earlier no-pin rule). Safer: try fast
  single-client first with short timeout, fall back to default clients
  on failure/empty formats.
Sources: yt-dlp extractor-arguments docs (player_client, player_skip,
skip), PR #860 (player_skip examples + known issues).

### 4. Cheaper info call
- `--flat-playlist` does NOT help single videos (no formats in flat
  entries) — only for playlist listing. Already using `--no-playlist`.
- `--print` with selected fields doesn't reduce extraction work; the
  extractor still runs fully. `--dump-single-json` cost is extraction,
  not printing. No shortcut there.
- Lower `--socket-timeout` (e.g. 10) and `--retries 1` /
  `--extractor-retries 1` for the panel fetch so a hung request fails
  fast into the fallback instead of eating 30s.
- Ensure no comments/subtitles work: don't pass get-comments/write-subs
  (default off); `max_comments=0` equivalent not needed.
Source: yt-dlp man page (--flat-playlist, --print), ytdlp.org guide.

### 5. Warm the engine
First execute() after install/app-start pays Python extraction of
stdlib + yt-dlp import. Warm up at app start (already: version call).
Keep engine updated nightly (done) — newer yt-dlp often trims requests.
Seal/YTDLnis do the same: first-open initialization wait, in-app yt-dlp
updates; no documented fast-format trick — they accept extraction
delay and hide it behind share-sheet flow / quick-download defaults.
Sources: videospull Seal review; YTDLnis reviews (2026).

## Recommended combo for NazLoad
1. Prefetch info JSON when a YouTube watch page is detected in the
   browser (debounced, single-flight, cached by video ID).
2. Panel opens instantly: cached formats if prefetched, else skeleton
   with page title/thumbnail while extraction runs.
3. Fast extractor args for panel fetch:
   `youtube:skip=dash,hls,translated_subs;player_skip=webpage,configs,initial_data`
   + `--socket-timeout 10 --extractor-retries 1`; on failure/empty,
   retry once with default args (robustness, 403 safety).
4. Keep download using the same info JSON (`--load-info-json`, done).
Expected: panel instant on prefetched videos; uncached fetch maybe
30–50% faster (estimate, unverified — measure on device).

## Sources
- yt-dlp extractor arguments docs: https://github.com/jaainil/yt-dlp-doc/blob/HEAD/docs/advanced-features/extractor-arguments.md
- yt-dlp PR #860 player_skip: https://github.com/yt-dlp/yt-dlp/pull/860
- yt-dlp man page: https://man.archlinux.org/man/yt-dlp.1
- Metadata guide: https://ytdlp.org/guides/get-video-metadata
- Seal review: https://videospull.com/seal-video-downloader.html
- SnapTube comparison: https://kitedownloader.app/blog/snaptube-vs-kite
