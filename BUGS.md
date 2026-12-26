# NazLoad — BUGS

Record every bug with cause + fix + no-regression check.

## 2026-12-17 phone tests
- Download failed (tests 2–3): bundled yt-dlp 2025.11.12 too old, YouTube HTTP-errored; install-over kept the update stamp so engine never updated. Fix (test4): version gate forces update when engine < 2025.12.01 (STABLE channel) + 3-attempt download fallback chain. Verified: test4 download worked on his phone.
- Error display showed only the WARNING line. Fix: show ERROR lines, full text, tap-to-copy.
- Browser page lost after Home/Downloads trip. Fix (test4): browser kept composed under tabs. Not yet re-verified on his phone (test4 crash may have masked it); check in test5 result.
- Address bar clipped under status bar; bottom nav missing in browser. Fix (test3): statusBarsPadding + bottom bar on all screens.
- Home paste box broke at large font scale. Fix: fixed-height field, later replaced by pill search bar (test5).
- OPEN: app crashed after successful test4 download and would not reopen (2026-12-17 23:28). Root cause unknown (suspects: FGS race, WebView keep-alive, OOM). Test5 adds crash logger (Settings → copy last crash report) + FGS try/catch; Robo passed with no crash but cannot reproduce a real download. Awaiting test5 phone result / crash log.
