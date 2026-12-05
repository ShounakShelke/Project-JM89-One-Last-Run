# StridePulse — 100% Offline Open-Source C25K & GPS Run Tracker

Built specifically for Android phone-only tracking with:
- **Pitch-Black AMOLED Dark UI** with Electric Lime (`#C6FF00`) & Electric Cyan (`#00E5FF`) accents + **Pocket Lock** overlay.
- **Built-in 9-Week Couch-to-5K (C25K) Coach** with **Audio Ducking** (lowers Spotify/YouTube Music volume during cues and restores cleanly).
- **Auto-Cached OpenStreetMap Tiles** (no Google Maps API key required).
- **Accuracy-Weighted GPS Jitter Filter** + separate **Moving Time vs. Elapsed Time** + **Phone Step-Sensor Cadence & Calories**.
- **Strava-Style Transparent Story Sticker Generator** (`1080x1350` PNG with color-coded run/walk route trace, stats callouts, C25K badge, and light/dark text toggle).
- **Multi-Format Offline Exports**: GPX, TCX, CSV, and JSON.

## How to Generate Your `.apk`
1. **GitHub Actions (Zero Local Setup):** Push this folder to a GitHub repository. The included `.github/workflows/build-apk.yml` workflow automatically runs unit tests and compiles `app-debug.apk` & `app-release.apk` under **Actions → Artifacts**.
2. **Local Build (macOS / Linux):** Run `chmod +x build_apk_local.sh && ./build_apk_local.sh` in Terminal to execute JUnit tests and generate `app/build/outputs/apk/debug/app-debug.apk`.
