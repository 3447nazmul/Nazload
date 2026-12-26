# NazLoad — PROGRESS

## 2026-12-17
- Completed: full research report (sourced); name NazLoad approved + verified; project structure created; UI v2 approved ("এমন হবে"); built-in browser added by user decision (open site, play video, download from there).
- Build 1 (22:26 Dhaka): scaffold + engine init + Home/Browser/Downloads/Files/Settings screens. BUILD SUCCESSFUL, unit tests green. Debug APK 126,255,288 bytes.
- Build 2 (22:30 Dhaka): quality popup with real format data, download manager (queue/pause/resume/cancel, foreground notification), MediaStore publish to Downloads/NazLoad, live Downloads screen. BUILD SUCCESSFUL, tests green (Urls + FormatOptions + ProgressParser).
- Delivered: test APK `~/workspace/your_files/NazLoad-0.1.0-test.apk` (126,388,468 bytes) for his phone test. Ads and update system not yet in this test build; ~120 MB because both ABI engine payloads are bundled — release will split per ABI.
- Issues: first build PKIX failure (stale JDK cacerts after VM refresh); JKS trust store rebuilt (121 certs), backup `cacerts.bak-20261217`. Known risks in DECISIONS.md (ads acceptance, extractor breakage, GPL).
- Next: await his phone-test result (browser play + download, MP3, pause/resume, Share → NazLoad, file in Downloads/NazLoad); fix from his screenshots, then ads account + update system.
- Phone tests 1–4 (2026-12-17 22:37–23:28 Dhaka): test4 download WORKED, then app crashed and would not reopen (root cause unknown); browser page lost after tab trip; UI poorly adjusted at his large font. Fixes in test3/test4: engine version gate (force update if yt-dlp < 2025.12.01, STABLE channel), 3-attempt download fallback chain, full tap-to-copy error, browser kept alive under tabs, status-bar padding, bottom bar on all screens.
- Test5 (2026-12-17 23:41 Dhaka): crash logger (filesDir/last-crash.txt, Settings copy row), FGS try/catch, SnapTube-shaped home (own branding; Search/YouTube/Music/More tabs, pill search), bottom nav Download/Play/Settings, Play = active + downloaded list, size estimates for all resolutions. Build+unit tests+lint green; APK 127,096,201 bytes.
- Robo test PASSED 2026-12-17 23:48 Dhaka (Firebase nazscan-test, virtual Medium Phone API 36, 49 screens, no crash/ANR; matrix 8587808048570458181). Robo cannot verify real downloads.
- Delivered test5 APK 2026-12-17 23:58 Dhaka. Next: his phone test (install over, download, Play page, reopen after download); if crash recurs, get crash report via Settings copy row. Then ads account + update system + release signing. Ads/update not in test builds yet.

## 2026-12-18
- Phone test5 (00:06): download failed "Requested format is not available", Settings no scroll, quality-sheet style rejected. Test6: scroll fix, reference-shaped quality sheet, engine auto-prepare on first launch, 4th no-selector attempt. Robo PASSED (48 screens), delivered ~00:24.
- Phone test6 (07:00): video 403 Forbidden; front rows must be 1080/720/480; names cut at large font; no engine banner. Test7: engine NIGHTLY channel, auto-update+retry on failure, shorter 2-line names, banner removed, Settings engine version.
- Orders 07:12: no silent delay, percent from click, Converting %. Test8: Starting…/Updating engine…/Converting… % phases, percent parsing, cached engine version. Build+tests+lint green 07:22, APK 126,393,416 bytes. Robo PASSED (106 actions/49 screens, no crash; matrix 5210300786980197565) — Robo cannot verify real download/403.
- Delivered test8 07:39 Dhaka. Awaiting his phone test. Ads/update/release signing not yet built; crash root cause from test4 still unknown.
