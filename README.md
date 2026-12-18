# DataPulse

Android live network speed, mobile/Wi-Fi data usage monitor, and plan budget tracker built with Kotlin and Jetpack Compose.

## Features

- **Live Status Bar Speed Indicator:** Real-time `KBps` / `MBps` (or `kbps` / `Mbps`) readout rendered directly in the status bar via `DataMonitorService`.
- **Usage Overview & App Breakdown:** Tracks Mobile and Wi-Fi usage across timeframes (`Today`, `This week`, `This month`, `This year`, `All time`) and per-app data consumption (`AppUsageScreen`).
- **Data Plan & Alerts:** Configure daily or monthly data caps, smart daily quota allocation, excluded apps, and threshold warning notifications.
- **Speed Diagnostics:** Live RX/TX speed tracker and built-in speed test engine (`SpeedDiagnosticsScreen`).
- **Home Screen Widget & Quick Settings Tile:** `DataPulseWidgetProvider` for home-screen usage summaries and `SpeedMeterTileService` to toggle monitoring from Quick Settings.
- **Customizable Notifications:** Switch between `Speed`, `Data Bars`, and `Ring / Pulse` icon styles and `Compact`, `Detailed`, `Minimal`, or `Plan Progress` notification layouts.

## Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose, Material 3
- **SDK:** `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`
- **APIs:** `TrafficStats`, `NetworkStatsManager`, `ConnectivityManager`, `TileService`, `AppWidgetProvider`

## Building

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

Release builds sign using environment variables (`KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) in GitHub Actions (`.github/workflows/android.yml`), which publishes signed APKs to GitHub Releases.
