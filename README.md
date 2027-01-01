# NotifyLog

An Android notification logger and media vault built with **Kotlin** and **Jetpack Compose (Material 3)**. It captures notifications, preserves deleted messages, archives media from trusted contacts and supports local Wi-Fi updates.

- **Package:** `com.example.notifylog`
- **Current Version:** `2.8` (`versionCode = 19`)
- **SDK:** `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36`

## Features

- **Deep Notification Tracking:** Captures standard, `MessagingStyle` and `InboxStyle` notifications via `NotificationListenerService` (`NotificationCollectorService`) and stores them in SQLite (`AppDbHelper`) with no automatic deletion.
- **Deleted Message Detection:** Flags and highlights recalled or deleted messages in the feed and detail views.
- **Safe Media Capture & Media Vault:** Extracts and previews photos, videos, stickers and documents (`MediaExtractor`, `MediaStorageUtils`, `MediaVaultScreen`) with a Contacts-only safeguard (`ContactTrustUtils`) and blocking for risky executable or APK URIs.
- **Message Classification & Filtering:**
  - Color-coded **Reactions**, **Replies** (highlighting *Replied to You* and tagging the replied message context) and **Messages**.
  - **Links** filter chip, clickable URLs and a direct **Open Link** card action.
  - Collapsible **Search** button in the top bar and **Date Range** filtering and deletion (`DateRangeDialog`).
  - **Remove Duplicates** action with WhatsApp 1:1 deduplication.
- **Biometric Protection:** Requires fingerprint/biometric authentication (`BiometricAuthUtils`) before deleting notifications.
- **AES-256-GCM Encrypted Backup & Restore:** Stores encrypted backups (`EncryptedBackupManager`) with 24-hour recovery retention and automatic restore support.
- **Per-App Tracking:** Keeps tracked apps prioritized at the top (`AppSelectionScreen`), supports per-app views and deletion (`AppDetailScreen`) and preserves logs even if an app is uninstalled.
- **Wi-Fi OTA Updates:** Built-in updater (`AppUpdateManager`) paired with a local Python update server (`wifi_server/server.py`) using UDP discovery (`8086`) and HTTP serving (`8085`).

## Project Structure

```text
notify/
├── app/
│   ├── build.gradle.kts
│   └── src/main/kotlin/com/example/notifylog/
│       ├── data/          # SQLite DB helper, models, preferences, repository
│       ├── service/       # NotificationCollectorService & BootReceiver
│       ├── theme/         # Material 3 colors, typography, theme
│       ├── ui/            # Feed, Media Vault, Tracked Apps, App Detail, Settings, components
│       └── util/          # Media extraction, biometric auth, encrypted backup, Wi-Fi updater, icon cache
└── wifi_server/
    ├── server.py          # Local HTTP (8085) and UDP beacon (8086) OTA update server
    └── update.json        # Generated update manifest
```

## Building & Running Tests

Build the release APK (signed with the debug keystore for local updates) and run unit tests:

```powershell
.\gradlew.bat clean assembleRelease testDebugUnitTest --no-daemon
```

The Gradle tasks `copyReleaseApkToDesktop` and `copyReleaseApkToRoot` copy the built APK to your Desktop (`NotifyLog.apk`), the repository root (`NotifyLog_new.apk`) and `wifi_server/NotifyLog.apk`.

## Wi-Fi Update Server

Start the local OTA update server on your PC (on the same Wi-Fi network as your phone):

```powershell
python wifi_server/server.py
```

- **HTTP Server:** `http://<LAN-IP>:8085/update.json` and `/NotifyLog.apk`
- **UDP Discovery Beacon:** Port `8086`
- Open **Settings > Wi-Fi App Updates** inside NotifyLog to auto-discover the server and pull updates.
