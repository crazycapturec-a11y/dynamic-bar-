# Island (Liquid Glass Suite)

A native Android app (Kotlin + Jetpack Compose) that gives any phone the iPhone
treatment: a Dynamic Island overlay, an iOS-style home screen, lock screen,
StandBy, Control Centre and Notification Centre. The app shows up as
**Liquid Glass** in your launcher.

Android 8.0 (API 26) or newer. No root. Nothing leaves the device.

## Download

Releases → [`latest`](https://github.com/crazycapturec-a11y/dynamic-bar-/releases/latest)
→ `LiquidGlass.apk`. Every push to `main` rebuilds it; each `versionName` gets
its own release, with notes from [`CHANGELOG.md`](CHANGELOG.md). Releases are
only published from builds signed with the release key (see [Signing](#signing)).

> Coming from 1.5 or earlier? Uninstall once before installing 1.6: older
> builds were signed with a throwaway key, so Android refuses to update them.

## Features

### Dynamic island

- Pure black capsule that sits on the camera hole (found from the real display
  cutout), with a spring morph on tap. Tap outside it to close it again.
- Real sources: `MediaSession` playback (artwork, title, live progress you can
  drag to seek, play/pause/skip), calls (answer / decline), charging,
  notification previews, a built-in timer, and live pills for low battery,
  ringer mode, torch, VPN and headphones.
- **Priority order:** call → playing music → charging → short pill (ringer,
  headphones, VPN, timer done) → notification → timer → long-lasting pill
  (low battery, torch) → paused music.

### Home screen

Set **Island** as your default home app (Settings → Home screen → Set as
default).

- Paged 4×6 grid with page dots, drawn over your real wallpaper; updates as you
  install or remove apps.
- Glass dock with four apps; long-press any app to add or remove it.
- Folders: long-press → “New folder with this app”, then move more apps in.
- **App Library** on the last page, grouped A–Z, and a **Search** pill.
- Icon styles: **Glass**, **Original** or **Tinted**.
- Swipe down on the right for **Control Centre** (brightness, volume, Wi-Fi,
  Bluetooth, Do Not Disturb, torch, camera, timer, player); anywhere else for
  **Notification Centre**.

### Lock screen

An iOS-style clock, widgets and notifications drawn **over** the system
keyguard. Swipe up and your normal PIN / fingerprint screen is right there; the
system keyguard still decides access.

- Respects *Notifications on lock screen*, *Sensitive content* and each
  notification's visibility: secret ones are hidden, private ones redacted.
- Opening a notification asks you to unlock first; the camera button opens the
  lock-screen camera.
- Depth effect (clock behind the person in your wallpaper) uses on-device ML
  Kit. It needs to read the wallpaper: photo access on Android 8.1–12. On
  Android 13+ apps can no longer read it, so the lock screen shows your normal
  wallpaper without depth.

### StandBy

Plug in while the phone is locked and the screen becomes a big clock with
battery, alarm and now-playing widgets. Pull the cable or tap to leave.

> The lock screen and StandBy are started by the island service, so they work
> while the island is switched on.

## Permissions

| Permission | Used for |
| --- | --- |
| Display over other apps | The island overlay; opening the lock screen and StandBy over the keyguard |
| Notification access | Music metadata, notification previews, lock screen and Notification Centre |
| Phone state / answer calls | Call card, answer / decline |
| Notifications (Android 13+) | The ongoing "Island is on" notification of the foreground service |
| Foreground service (special use) | Keeps the overlay alive |
| Run at startup | Restores the island after a reboot or update if it was on |
| Vibrate | Timer finished |
| Photos / storage (Android 8.1–12 only) | Reading the wallpaper for the depth effect |
| Query all packages | The launcher lists every app; notification icons and labels come from the posting app. The APK is distributed here, not on Google Play |
| Do Not Disturb access (optional) | The Control Centre silence tile |
| Default home app (optional) | Only if you choose the iOS home screen |

## What a third-party app cannot do

Replacing the real lock screen or the real status bar needs root or OEM
privileges. This app draws its lock screen **on top of** the system keyguard
(which stays in charge of security) and draws its own status bar only inside
its own screens. The island is a normal app overlay window, so on some phones
the system status bar sits above it and may take taps in that strip.

## How it works

| Path | What it does |
| --- | --- |
| `HomeActivity.kt` | HOME intent filter; the launcher entry point |
| `BootReceiver.kt` | Restarts the island after reboot / update |
| `launcher/HomeScreen.kt` | Pager, 4×6 grid, dock, library, search, menus |
| `launcher/HomeModel.kt` | Installed apps (live), folders, dock and icon style persistence |
| `launcher/Icons.kt` | Squircle icons with glass / original / tinted treatments |
| `dynamicbar/IslandService.kt` | Overlay window in the cutout band; starts all sources and triggers |
| `dynamicbar/IslandContent.kt` | Island state and priority order (`pickContent`) |
| `dynamicbar/IslandUi.kt`, `IslandPieces.kt` | Island layouts, gestures and drawing |
| `dynamicbar/sources/*` | Media, notification, call, battery and status-pill sources |
| `lockscreen/*` | Lock screen activity, privacy rules, wallpaper depth |
| `standby/*` | StandBy activity and its charger trigger |
| `ui/Settings.kt` | Permissions, sources, fit sliders, home / lock / StandBy setup |
| `prefs/BooleanPref.kt` | Shared persisted-switch helper used by every settings object |

## Build

Requires JDK 17 and Android SDK 35. The Gradle wrapper is committed.

```bash
./gradlew assembleDebug          # debug APK
./gradlew testDebugUnitTest      # unit tests (JVM, no device needed)
./gradlew lintDebug              # Android lint
./gradlew assembleRelease        # release APK (debug-signed without a release key)
```

CI (`.github/workflows/build-apk.yml`) runs tests, lint and a release build on
every pull request and push. Pushes to `main` publish the APK to the release
named after `versionName` in `app/build.gradle.kts`. To cut a new release, bump
`versionCode` / `versionName` and add a matching section to `CHANGELOG.md`.

## Signing

Android only installs an update when it is signed with the same key as the
installed app. CI signs release builds with a key stored in repository secrets:

| Secret | Value |
| --- | --- |
| `SIGNING_KEYSTORE_BASE64` | The keystore file, base64 encoded |
| `SIGNING_STORE_PASSWORD` | Keystore password |
| `SIGNING_KEY_ALIAS` | Key alias |
| `SIGNING_KEY_PASSWORD` | Key password |

Create the key and set all four secrets in one go (needs a JDK and the GitHub
CLI logged in as a repo admin):

```bash
scripts/create-signing-key.sh
```

Back up the generated `.jks` and its password: if the key is lost, users have
to uninstall to update. Until the secrets exist, CI signs with the runner's
throwaway debug key, shows an "Unsigned release" warning, keeps the APK only as
a build artifact for testing and **publishes no release**. Re-run the workflow
on `main` (Actions → Build APK → Run workflow) after adding the secrets to
publish.

Locally, the same values can go in `~/.gradle/gradle.properties`
(`SIGNING_KEYSTORE_PATH=/path/to/island-release.jks` plus the three others).
