# Project JM89 "One-Last-Run"

**100% Offline, Open-Source Android Couch-to-5K (C25K) & GPS Run Tracker** — inspired by **Jorge Martín (#89)** and **Aprilia Racing RS-GP**.

---

## Visual Identity & Official JM89 Branding

- **Pitch-Black AMOLED + Jorge Martín & Aprilia Racing Palette**
  - **AMOLED Background:** `#000000` (pure pitch-black for battery savings on OLED displays)
  - **JM89 Electric Purple:** `#B347FF` (primary accent, runner emblem, route glow)
  - **Aprilia Racing Red:** `#E10600` (secondary motorsport accent, badge borders, active telemetry)
  - **Telemetry Cyan:** `#00E5FF` (walk/recovery intervals & Pocket Lock controls)
  - **Carbon Surface:** `#0A0A0E` / `#14121C`
- **Official JM89 Runner Emblem (`image.png` → `res/drawable/jm89_logo.png`)**
  - **Adaptive Launcher Icon (`ic_launcher.xml` / `ic_launcher_round.xml`):** Pitch-black `#000000` background with the electric purple (`#B347FF`) running man silhouette, bold `JM89` emblem centered above, and an Aprilia Red speed arc.
  - **In-App Branding (`Jm89LogoBadge.kt`):** Displayed in the Live Run top header, Pocket Lock overlay, Training Log & Trends dashboard, Session Details screen, and Foreground Service notification (`TrackingService.kt`).
  - **Transparent Strava-Style Story Sticker (`RunExporters.kt`):** Stamps the JM89 runner emblem onto the top-left of every `1080×1350` transparent PNG sticker alongside your color-coded run/walk route, distance/moving-time/pace callouts, C25K badge, and Light/Dark text toggle.

---

## Core Offline Features

1. **Zero-Account 100% Offline Storage (`StrideDatabase`)**
   - Local Room SQLite database (`stridepulse_offline.db`) using `applicationContext`. No login, no cloud sync, no telemetry tracking.
2. **9-Week (27-Session) Couch-to-5K Engine (`C25kProgram`)**
   - Structured Warmup, Run, Walk, and Cooldown intervals from `W1D1` through `W9D3`.
3. **Voice Coach with Audio Ducking (`VoiceCoachManager`)**
   - Uses `AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` to lower Spotify/YouTube Music during interval cues and cleanly abandons audio focus in `UtteranceProgressListener.onDone()` / `onError()`.
4. **Accuracy-Weighted GPS & Sensor Telemetry (`RunMathEngine` & `TrackingService`)**
   - Balanced 3-second GPS polling rejecting points with `accuracy > 20m`, displacement `< 2.5m` (jitter), or implied speed `> 12 m/s` (teleport spikes).
   - Tracks **Moving Time** vs. **Elapsed Time**, hardware step-sensor **Cadence (spm)**, elevation gain, and MET-based **Calories**.
   - **Pocket Lock** overlay prevents accidental touches while running.
5. **Auto-Cached OpenStreetMap Tiles (`osmdroid`)**
   - Automatically caches map tiles into internal `cacheDir/osmdroid/tiles` with zero API keys required.
6. **Multi-Format Offline Exports (`RunExporters`)**
   - Share **1080×1350 Transparent PNG Story Stickers**, **GPX**, **TCX**, **CSV**, and **JSON** via Android `FileProvider`.

---

## Project Structure

```text
app/src/main/
├── AndroidManifest.xml                  # Label: "JM89 Run", adaptive icons, FileProvider
├── java/com/stridepulse/tracker/
│   ├── StridePulseApp.kt                # Offline osmdroid tile cache setup
│   ├── MainActivity.kt                  # Compose UI (Live Run, Pocket Lock, History, Details)
│   ├── data/RunEntities.kt              # Room entities, DAO, StrideDatabase
│   ├── domain/
│   │   ├── C25kProgram.kt               # 27-session 9-week C25K interval definitions
│   │   └── RunMathEngine.kt             # Haversine, GPS filter, splits, phase breakdown, METs
│   ├── export/RunExporters.kt           # 1080x1350 PNG sticker + GPX/TCX/CSV/JSON exporters
│   ├── service/
│   │   ├── TrackingService.kt           # Foreground GPS/sensor service + WakeLock + Notification
│   │   └── VoiceCoachManager.kt         # TTS + transient audio ducking
│   └── ui/
│       ├── components/Jm89LogoBadge.kt  # Official JM89 · Aprilia emblem badge
│       └── theme/Theme.kt               # Pitch-black AMOLED + JM89 Purple + Aprilia Red
└── res/
    ├── drawable/
    │   ├── jm89_logo.png                # Official JM89 runner emblem (from image.png)
    │   ├── ic_launcher_background.xml   # Pure pitch-black (#000000)
    │   ├── ic_launcher_foreground.xml   # Purple (#B347FF) runner + JM89 + Aprilia Red arc
    │   └── ic_jm89_notification.xml     # Monochrome status bar notification icon
    └── mipmap-anydpi-v26/
        ├── ic_launcher.xml
        └── ic_launcher_round.xml
```

---

## Testing & Building the `.apk`

### 1. GitHub Releases & Actions (Zero Local Setup)
- **GitHub Releases (`v1.0.1`+):** Download `JM89-OneLastRun-v1.0.1-release.apk`, `JM89-OneLastRun-v1.0.1-debug.apk`, or `JM89-OneLastRun-v1.0.1-package.zip` directly from the repository's **Releases** page.
- **GitHub Actions:** Every push to `main`/`master` or `v*` tag triggers [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml), which automatically runs:
  1. `gradle testDebugUnitTest --no-daemon --stacktrace` (runs `RunMathEngineTest` & `Jm89VerificationSuiteTest`)
  2. `gradle lintDebug --no-daemon`
  3. `gradle assembleDebug assembleRelease --no-daemon`
  4. Packages versioned APKs + `SHA256SUMS.txt` + `.zip` bundle into **Actions → Artifacts → `JM89-OneLastRun-APKs`** and publishes a GitHub Release on `v*` tags.

### 2. Local Build (macOS / Linux with JDK 17+ & Gradle 8.7+)
```bash
chmod +x build_apk_local.sh
./build_apk_local.sh
```

### 3. Install via ADB
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
