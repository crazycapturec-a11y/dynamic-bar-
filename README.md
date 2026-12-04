# Island (Liquid Glass Suite)

A native Android app (Kotlin + Jetpack Compose) that puts an iPhone-style
Dynamic Island on any phone with a punch-hole or notch.

**v1.1 rebuild:** the island is no longer a demo. It is a pure-black capsule
that sits on the camera band and shows what the system is actually doing —
media, calls, charging, notifications — with a spring morph when you tap it.

## Download

Releases → [`v1.1`](https://github.com/crazycapturec-a11y/dynamic-bar-/releases/latest)
→ `LiquidGlass.apk`. Every push to `main` rebuilds it.

## Setup

1. Install the APK (allow "install unknown apps" when asked).
2. Open **Island** and switch on **Show over other apps** → allow the overlay.
3. Optional but needed for music and notifications: **Notification access**.
4. Optional for calls: **Phone access** (READ_PHONE_STATE, ANSWER_PHONE_CALLS).
5. Use the **Fit** sliders to line the pill up with your camera hole.

Tap the pill to open it, tap again or swipe up to close it.

## What is live

| Source | Behaviour |
| --- | --- |
| Music | Artwork, title, artist, live progress and working play / pause / next / previous through the active `MediaSession` |
| Calls | Ringing and active calls, with answer / decline when `ANSWER_PHONE_CALLS` is granted, dialer otherwise |
| Charging | Card with the real battery percentage when you plug in |
| Notifications | Every notification previews in the island, tap to open the app |
| Timer | Built-in timer with a live countdown |

## How it works

| Path | What it does |
| --- | --- |
| `dynamicbar/IslandService.kt` | Overlay window (`TYPE_APPLICATION_OVERLAY`) positioned in the cutout band, plus the foreground service |
| `dynamicbar/IslandUi.kt` | The island itself: pure black capsule, spring sizing, per-content layouts, swipe gestures |
| `dynamicbar/IslandContent.kt` | Priority-ordered live content model (call > playing music > charging > timer > notice) |
| `dynamicbar/sources/NotificationRelay.kt` | `NotificationListenerService` that reads media sessions and notification previews |
| `dynamicbar/sources/PhoneWatcher.kt` | Telephony call state |
| `dynamicbar/sources/BatteryWatcher.kt` | Charger events |
| `ui/Settings.kt` | Permission flow, source toggles and the fit sliders |

## What a third-party app cannot do

Replacing the real lock screen, and replacing the real system status bar over
other apps, need root or OEM privileges. Owl Island and similar apps simulate
those inside their own screens; this app does not claim otherwise.

## Build

Requires JDK 17 and Android SDK 35.

```bash
gradle wrapper            # once — regenerates ./gradlew (Gradle 8.9)
./gradlew assembleDebug
# APK → app/build/outputs/apk/debug/app-debug.apk
```

Android 8.0 (API 26) or newer.
