# TestRadar v1.4.0 — Pixel OS Widget Variations & Security Hardening Design

**Date:** 2026-12-31  
**Target Module:** `test-radar-android/` (`com.testradar.app`, `versionCode = 7`, `versionName = "1.4.0"`)

## 1. Intent & Why

Students using TestRadar want two instant glanceable signals right on their Android home screen—**how many tests/items they've completed** and **just the single closest upcoming test**—alongside the full 3-test list, styled in authentic **Pixel OS / Material 3 Expressive** with automatic Light & Dark Material You wallpaper colors. At the same time, a security and silent-bug audit uncovered hidden issues (plaintext API key exposure in cloud backups, ghost reminders that never cancel, unvalidated shared URIs, and rotation re-scans) that must be hardened before daily use.

## 2. Approach

**Approaches Considered:**
1. **Native Android `RemoteViews` + Material You Dynamic Colors (`values-v31` / `values-night-v31`) & Expressive Vector Shapes** *(Chosen)* — Zero APK bloat, instant rendering on Android 8–16 launchers, crisp scalloped Material 3 Expressive vector shapes, and full Light/Dark system wallpaper adaptation.
2. **Jetpack Glance (Compose-for-Widgets)** — Adds library weight and OEM launcher layout quirks while still compiling to `RemoteViews` underneath.

## 3. Widget Variations (All Light/Dark Material You + EN/PL Localized)

All three widgets share a unified `WidgetDataLoader` helper and update automatically whenever tests or language change, and support a direct **Scan** tap action (`MainActivity.ACTION_QUICK_SCAN`) that opens the multi-screenshot photo picker immediately.

1. **"Next Up" Hero Widget (`NextUpWidgetProvider`, 2×2 resizable)**
   - Focused on **just the single closest upcoming unstudied test**.
   - Features a large scalloped Material 3 Expressive vector emblem (`widget_shape_cookie.xml` in urgency color: error / amber / accent) holding the bold countdown numeral (`TODAY`/`DZIŚ`, `1d`, `3d`), paired with a compact completion badge (`3/5 ✓`), subject title, test type, and date.
   - Clean "All clear" celebratory state when no upcoming tests remain.
2. **"Study Progress" Widget (`StudyProgressWidgetProvider`, 4×2 / 4×1 resizable)**
   - Focused on **how many tests & checklist items are completed**.
   - Displays bold completed fraction (`4 / 6 ✓` + percentage), a Material You rounded progress bar (`ProgressBar` styled with dynamic accent fill & tonal track), a glanceable bottom pill showing the single closest upcoming test (`Next: Matematyka • 1d`), and a compact Scan icon button.
3. **"Upcoming List" Widget (`TestRadarWidgetProvider`, 4×2 resizable — upgraded)**
   - Upgraded to full **Light & Dark Material You** adaptation (`values/widget_colors.xml`, `values-night/widget_colors.xml`, `values-v31/widget_colors.xml`, `values-night-v31/widget_colors.xml`), completion counter pill (`3/5 ✓`), quick **Scan** icon button in the header, and up to 3 upcoming test rows.

## 4. Security & Silent-Bug Hardening

1. **Hardware-Backed API Key Encryption + Backup Exclusion (High)**
   - Create `ApiKeyCipher` using **Android Keystore (`AES/GCM/NoPadding`, 256-bit key)** to encrypt `gemini_api_key` before persisting in DataStore (with transparent auto-migration for existing plaintext keys and clean prefix `enc:v1:` so unit tests and fallback behavior are explicit).
   - Add `res/xml/data_extraction_rules.xml` (Android 12+) and `res/xml/backup_rules.xml` (Android 8–11) excluding DataStore preferences from cloud backups and device-to-device transfers.
   - Add `res/xml/network_security_config.xml` + `android:usesCleartextTraffic="false"` enforcing **HTTPS-only** traffic.
2. **Fix Ghost Alarm Cancellation Bug in `ReminderScheduler` (High)**
   - Match `action = ReminderReceiver.ACTION_FIRE_REMINDER` on both cancel and schedule `Intent`s (centralized in `ReminderScheduler.buildReminderIntent(...)`) so deleting, editing, or marking a test studied reliably cancels all stale `PendingIntent` alarms.
3. **Share Intent Hardening & Rotation Duplicate-Scan Fix (Medium)**
   - Create pure-Kotlin `ShareIntentValidator` (unit-tested) allowing only `content://` URIs, rejecting `file://` / `http://`, capping shared batches to 8 images, and verifying `image/*` MIME type + positive bitmap dimensions before decoding.
   - In `MainActivity.onCreate`, only process launch share intents when `savedInstanceState == null` and clear `intent.action` afterward so screen rotation never re-scans the same screenshot.
4. **Gemini Parser & `.ics` Export Hardening (Medium)**
   - Validate Gemini model IDs against strict `^[a-zA-Z0-9._-]+$` before interpolating into the API URL and cap response body reads to 1 MB to prevent OOM.
   - In `IcsExporter`, strip ASCII control characters (`\u0000`–`\u001F` except `\n`/`\r`) to prevent RFC 5545 property injection, and purge stale `.ics` files in `cacheDir/exports/` before writing a new export.

## 5. Additional UX Polish

- **Pixel Launcher App Shortcuts (`res/xml/shortcuts.xml`):** Long-press the TestRadar app icon for one-tap **Scan Vulcan Screenshot** (`ACTION_QUICK_SCAN`) or **Add Test** (`ACTION_QUICK_ADD`).
- **One-Tap "Test Notification" in Settings:** Lets users fire an immediate sample notification to confirm Android permissions and notification channel behavior.
- **One-Tap Offline OCR Fallback on Gemini Errors:** If a Gemini scan fails due to network/rate-limit while screenshots are queued, offer a Snackbar action to retry with Offline OCR immediately.

## 6. Verification Plan

- Unit tests covering: `ShareIntentValidator` (URI scheme/cap/MIME checks), `ReminderScheduler` cancel/schedule intent equality, `IcsExporter` control-char stripping, `GeminiVisionParser` model-ID validation, `WidgetStatsCalculator` (completed count, progress %, next-up selection across EN/PL).
- Full `./gradlew :app:testDebugUnitTest :app:assembleDebug` + `aapt2 dump badging` verifying all 3 widget receivers, backup rules, network security config, and shortcuts.
