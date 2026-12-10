# Privacy Policy — Lidox Hub

_Last updated: December 8, 2026_

Lidox Hub (`com.liquidglass.suite`) is designed to work locally on your device. We do not sell, rent, share, or monetize your personal data, and the app contains no third-party advertising or analytics SDKs.

## 1. Data We Collect or Transmit

- **No user accounts, tracking, or analytics:** Lidox Hub does not require an account and does not collect device identifiers, usage analytics, crash telemetry, or behavioral profiles.
- **Weather widget (optional):** If you enable a Weather widget and grant location permission, Lidox Hub rounds your latitude and longitude to 2 decimal places (approximately 1 km precision) and sends only those rounded coordinates over HTTPS to the public [Open-Meteo](https://open-meteo.com/) weather API (`https://api.open-meteo.com`). No device ID, name, or precise GPS coordinates are sent or stored on any server controlled by us.
- **On-device AI wallpaper segmentation (optional):** Custom Lock Screen gallery depth uses Google Play Services ML Kit Subject Segmentation locally on your device. Photos you choose remain stored privately on your device inside app storage.

## 2. Permissions & Sensitive APIs

Every permission in Lidox Hub is optional and used strictly to power the specific feature you enable:

- **Accessibility Service (`DepthCaptureService` / "Lidox Dynamic Bar helper"):**
  - Keeps the Dynamic Bar and top-edge gesture handles interactive above the status bar.
  - Reads **only the active foreground app package name** (never window text, passwords, messages, or screen content) to automatically hide the Dynamic Bar in excluded apps/games and trigger assistant or biometric animations.
  - Triggers system navigation actions you explicitly tap (such as opening Quick Settings or the Power Menu).
  - **In the Google Play Store release**, this service has `canRetrieveWindowContent="false"` and `canTakeScreenshot="false"` — it never reads screen content and never captures screenshots.
  - **No data accessed via the Accessibility Service is ever stored off-device, logged remotely, or shared.**
- **Notification Access (`NotificationListenerService`):** Reads active notifications and media playback metadata locally so you can preview, reply, control playback, or group notifications on your device. Notification history is kept solely in private app storage (excluded from Android cloud backup) and never leaves your phone.
- **Display Over Other Apps (`SYSTEM_ALERT_WINDOW`):** Draws the Dynamic Bar, banners, Control Centre, and lock screen overlays.
- **Phone / Call State (`READ_PHONE_STATE`, `ANSWER_PHONE_CALLS`):** Optional; shows active/incoming calls in the Dynamic Bar and enables Answer/Decline controls.
- **Location (`ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`):** Optional, foreground-only (never background). Used only when you view the Wi-Fi list in Control Centre (Android requires location permission to scan nearby SSIDs) or enable the Weather widget (rounded to 2 decimal places for Open-Meteo).
- **Bluetooth (`BLUETOOTH_CONNECT`):** Optional; displays battery levels and connection pills for paired audio devices and wearables.
- **Calendar (`READ_CALENDAR`):** Optional; displays your next upcoming event in the Lock Screen / Launcher "Up Next" widget locally on your device.
- **Modify System Settings (`WRITE_SETTINGS`) & Do Not Disturb (`ACCESS_NOTIFICATION_POLICY`):** Optional; lets Control Centre adjust screen brightness, rotation lock, and silent/DND mode.

## 3. Data Storage, Backups, and Deletion

- Preferences, local notification history, chosen wallpapers, and diagnostic helper logs are stored only in private device storage (`SharedPreferences` and app `filesDir`).
- Sensitive local data (notification history, weather cache, lock wallpapers, crash/helper logs) is explicitly excluded from Android Auto Backup (`backup_rules.xml` and `data_extraction_rules.xml`).
- You can clear notification history or helper logs inside the app at any time, or delete all local app data by uninstalling Lidox Hub or clearing app storage in Android Settings.

## 4. Independence & Trademarks

Lidox Hub is an independent Android application and is not affiliated with, sponsored by, or endorsed by Apple Inc. or Google LLC.

## 5. Contact

Questions or privacy inquiries can be opened via the project repository:
https://github.com/crazycapturec-a11y/dynamic-bar-/issues
