# Island (Liquid Glass Suite)

A native Android app (Kotlin + Jetpack Compose) that gives any phone the iPhone
treatment: a Dynamic Island overlay and an iOS-style home screen.

## Download

Releases → [`latest`](https://github.com/crazycapturec-a11y/dynamic-bar-/releases/latest)
→ `LiquidGlass.apk`. Every push to `main` rebuilds it.

## What is in v1.2

### Dynamic island

- Pure black capsule that sits in the camera / status band, spring morph on tap.
- Real sources: `MediaSession` playback (artwork, title, progress, play/pause/skip),
  calls, charging, notification previews, built-in timer.
- Priority order: call → playing music → charging → timer → notice.

### iOS-style home screen

Set **Island** as your default home app (the app offers it, or Settings → Home
screen → Set as default).

- Paged 4×6 grid with page dots, drawn over your real wallpaper.
- Glass dock with four apps — long-press any app to add or remove it.
- Folders: long-press → “New folder with this app”, then move more apps in.
- **App Library** on the last page, grouped A–Z.
- **Search** pill above the dock for instant app search.
- Icon styles: **Glass**, **Original** or **Tinted** (Settings → Home screen).
- Long-press menu: Open, dock toggle, new folder, move to folder, App info.

## Permissions

| Permission | Used for |
| --- | --- |
| Display over other apps | The island overlay |
| Notification access | Music metadata and notification previews |
| Phone state / answer calls | Call card and answer / decline |
| Default home app | Only if you choose the iOS home screen |

## How it works

| Path | What it does |
| --- | --- |
| `HomeActivity.kt` | HOME intent filter; the launcher entry point |
| `launcher/HomeScreen.kt` | Pager, 4×6 grid, dock, library, search, menus |
| `launcher/HomeModel.kt` | Installed apps, folders, dock and icon style persistence |
| `launcher/Icons.kt` | Squircle icons with glass / original / tinted treatments |
| `dynamicbar/IslandService.kt` | Overlay window in the cutout band |
| `dynamicbar/IslandUi.kt` | Island rendering, gestures and layouts |
| `dynamicbar/sources/*` | Media, notification, call and battery sources |
| `ui/Settings.kt` | Permissions, sources, fit sliders, home screen setup |

## What a third-party app cannot do

Replacing the real lock screen, or the real system status bar over other apps,
needs root or OEM privileges. Owl Island and similar apps simulate those inside
their own screens; this app does not claim otherwise.

## Build

Requires JDK 17 and Android SDK 35.

```bash
gradle wrapper            # once — regenerates ./gradlew (Gradle 8.9)
./gradlew assembleDebug
```

Android 8.0 (API 26) or newer.
