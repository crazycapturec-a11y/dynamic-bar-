# Lidox (Liquid Glass Suite)

A native Android app (Kotlin + Jetpack Compose) that gives any phone the iPhone
treatment: a Dynamic Island overlay, an iOS-style home screen, lock screen,
StandBy, Control Centre and Notification Centre. It shows up as **Lidox Hub**
in your launcher.

Android 8.0 (API 26) or newer. No root.

## Download

Releases → [`latest`](https://github.com/crazycapturec-a11y/dynamic-bar-/releases/latest)
→ `LiquidGlass.apk`. Every push to `main` rebuilds it; each `versionName` gets
its own release, with notes from [`CHANGELOG.md`](CHANGELOG.md).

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
- Extras: security-code pill (a one-time code in a message, with a Copy
  button), camera/microphone privacy dots, Siri-like glow while an assistant is
  open, a Face ID square while an app asks for biometrics, and optional
  screenshots that leave the island out.

### Home screen

Set **Lidox** as your default home app (Settings → Home screen → Set as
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

An iOS-style clock, widgets and notifications drawn **over** the system keyguard.
Swipe up and your normal PIN / fingerprint screen is right there; the system
keyguard still decides access.

- Respects *Notifications on lock screen*, *Sensitive content* and each
  notification's visibility: secret ones are hidden, private ones redacted.
- Opening a notification asks you to unlock first; the camera button opens the
  lock-screen camera.
- Depth effect (clock behind the person in your wallpaper) uses on-device ML Kit.
  It needs to read the wallpaper: photo access on Android 8.1–12. On Android
  13+ apps can no longer read it, so the lock screen shows your normal wallpaper
  without depth — unless the accessibility helper takes one screenshot of the
  bare wallpaper (see below).
- Lock-screen gallery: pick a wallpaper for Lidox without changing the phone's.

### StandBy

Plug in while the phone is locked and the screen becomes a big clock with
battery, alarm and now-playing widgets. Pull the cable or tap to leave.

> The lock screen and StandBy are started by the island service, so they work
> while the island is switched on.

### Notifications, quiet and focus

- **Notification Centre** over any app, with iOS 16 style stacks, swipe actions
  and a big preview on hold.
- **Notification History** keeps the last 300 notifications on the phone so a
  dismissed message can be read again. Off in Settings.
- **Scheduled Summary** holds notifications from chosen apps and delivers them
  at the times you pick.
- **Filter and rules** per app: show, hide, summarise or replace with a counter;
  keyword filters for ads, screenshots and system chatter.
- **Mute** an app for an hour or a day; **Read aloud** while headphones are
  connected; **edge lighting** on arrival.

### Game Mode

While a game is in front, Lidox's two accessibility helpers get out of the way
and come back 5 seconds after you leave the game. With the secure-settings
permission (granted once over USB) and Usage access they are really switched
off, so games that look for accessibility apps do not see them; otherwise they
pause instead.

## Permissions

Lidox needs a lot of them, because it draws over other apps and reads Android's
notification stream. Nothing is uploaded: the app's only network calls are the
two below.

| Permission | Used for |
| --- | --- |
| Display over other apps | The island overlay; opening the lock screen and StandBy over the keyguard |
| Notification access | Music metadata, notification previews, history, lock screen and Notification Centre |
| Phone state / answer calls | Call card, answer / decline |
| Notifications (Android 13+) | The ongoing "Lidox is on" notification of the foreground service |
| Foreground service (special use) | Keeps the overlay alive |
| Run at startup | Restores the island after a reboot or update if it was on |
| Vibrate | Timer finished |
| Photos / storage (Android 8.1–12 only) | Reading the wallpaper for the depth effect |
| Query all packages | The launcher lists every app; notification icons and labels come from the posting app. The APK is distributed here, not on Google Play |
| Calendar (optional) | The Up Next widget |
| Location (optional, coarse) | The weather widget. Only two decimals of latitude and longitude are sent to Open-Meteo, never to us |
| Do Not Disturb access (optional) | The Control Centre silence tile |
| Default home app (optional) | Only if you choose the iOS home screen |

### The two accessibility helpers (optional, off by default)

Some things a normal app cannot do. Lidox ships two accessibility services that
you switch on yourself, each with its own on/off switch in Android's
Accessibility settings, and each of which can be left off:

| Helper | What it does | What it never does |
| --- | --- | --- |
| **Lidox lock screen depth** | Takes one screenshot of the bare lock wallpaper for the depth effect (Android 13+ only). Blurs a snapshot for the glass look on phones without live blur. Opens the power menu and Quick Settings from Control Centre. Notices which app is in front (package name only) for the assistant glow, the Face ID square and the green call bar. Takes a screenshot when you ask for one. | Read window content (it is switched off in its config), read keystrokes, or keep screenshots — the wallpaper copy stays in app-private storage and is replaced when your wallpaper changes. |
| **Lidox Control Centre switches** | Presses the same switch in the phone's own quick panel when you tap Wi-Fi, Bluetooth, mobile data, aeroplane mode, hotspot, location, dark mode, low power, rotation or Do Not Disturb in Lidox's Control Centre. | Touch anything outside `com.android.systemui`, or read window content at any other time. |

**Hidden-heads-up notifications** additionally need a one-time permission over
USB:

```bash
adb shell pm grant com.liquidglass.suite android.permission.WRITE_SECURE_SETTINGS
```

The same permission lets Lidox put a helper back when Android leaves it switched
on but stopped (which otherwise needs a trip to Accessibility settings). Game
Mode's *real* off/on also uses it.

## Network calls

Only two, both https, both without an account or a key:

| Call | What is sent | Why |
| --- | --- | --- |
| `api.github.com` | Nothing but a user agent; the IP is visible to GitHub | Checking whether a newer release exists |
| `api.open-meteo.com` | Two decimals of latitude and longitude (about a kilometre), no identifier | The weather widget |

Everything else — notification text, history, wallpapers, crash notes and the
last location — stays in app-private storage and is **excluded from cloud
backup and phone-to-phone transfer** (`res/xml/backup_rules.xml`,
`res/xml/data_extraction_rules.xml`).

## What a third-party app cannot do

Replacing the real lock screen or the real status bar needs root or OEM
privileges. This app draws its lock screen **on top of** the system keyguard
(which stays in charge of security) and draws its own status bar only inside
its own screens. The island is a normal app overlay window, so on some phones
the system status bar sits above it and may take taps in that strip — the
optional accessibility helper is what lets Lidox put its strips above it.

## How it works

| Path | What it does |
| --- | --- |
| [`docs/architecture.md`](docs/architecture.md) | The island state machine, windows, services and helpers, start here |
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

Requires JDK 17 and Android SDK 35. The Gradle wrapper is committed, and every
dependency version lives in [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

```bash
./gradlew assembleDebug          # debug APK (CrashShield off, no R8)
./gradlew testDebugUnitTest      # unit tests (JVM, no device needed)
./gradlew lintDebug              # Android lint
./gradlew assembleRelease        # release APK signed with the release key
```

CI (`.github/workflows/build-apk.yml`) runs tests, lint and a release build on
every pull request and push. Pushes to `main` publish the APK to the release
named after `versionName` in `app/build.gradle.kts`.

**To cut a release:** bump `versionCode` and `versionName`, add a matching
`## <version>` section to `CHANGELOG.md`, and push. The publish job refuses to
run if `v<versionName>` already points at a different commit, so a forgotten
bump fails the build instead of silently replacing an APK that phones already
run. (Escape hatch: repository variable `ALLOW_RELEASE_OVERWRITE=true`.)

Release builds are minified by R8; the keep rules for ML Kit and for the enums
that store their names live in `app/proguard-rules.pro`. If a release misbehaves
in a way a debug build does not, that file is the place to look.

Pull requests from this repository also publish a **test** APK as the
prerelease `v<versionName>-test-pr<number>`; the in-app update banner ignores
prereleases.

## Signing

Android only installs an update when it is signed with the same key as the
installed app. Every build, local or CI, is signed with the release key
committed at [`signing/release.p12`](signing/release.p12) (alias `island`; the
password is in `app/build.gradle.kts`). That means no setup at all: each APK
installs over the previous one.

> ⚠️ **The key is public.** This repository is public, so anyone can sign an
> APK that Android accepts as an update of this app. Only install builds from
> this repository's Releases page. The in-app updater narrows this: it only
> accepts an APK from GitHub's own hosts, with the same package name, a higher
> version code and the same signing certificate.

### Switching to a private key (optional)

Set these four repository secrets (Settings → Secrets and variables → Actions)
and CI uses them instead of the committed key:

| Secret | Value |
| --- | --- |
| `SIGNING_KEYSTORE_BASE64` | The keystore file, base64 encoded |
| `SIGNING_STORE_PASSWORD` | Keystore password |
| `SIGNING_KEY_ALIAS` | Key alias |
| `SIGNING_KEY_PASSWORD` | Key password |

`scripts/create-signing-key.sh` creates a new key and sets all four (needs a
JDK and the GitHub CLI logged in as a repo admin). A **new** key means users
must uninstall once to update. To keep updates working instead, put the
committed key in the secrets (`base64 -w0 signing/release.p12`) and then
delete it from the repository. Its old copies stay in Git history, so this
hides the key but does not make it private again.

Locally, the same values can go in `~/.gradle/gradle.properties`
(`SIGNING_KEYSTORE_PATH=/path/to/key.p12` plus the three others).

## Contributing, security, licence

- [`CONTRIBUTING.md`](CONTRIBUTING.md) — the build, the release checklist and
  the code style.
- [`SECURITY.md`](SECURITY.md) — how to report a vulnerability privately.
- [`docs/architecture.md`](docs/architecture.md) — how the pieces fit together.
- Licence: [MIT](LICENSE). Bundled fonts and icons keep their own licences
  ([`licenses/README.md`](licenses/README.md)).
- Also in this repository: [`mac/`](mac/README.md), the macOS menu-bar island.
