# Liquid Glass Suite

A native Android app (Kotlin + Jetpack Compose) that adds two things stock Android does not have:

1. **Dynamic bar** — a Dynamic Island style pill that floats above every app in a system overlay.
2. **Liquid glass** — a hand-built glass material (translucent fill, refracting rim, specular highlight, ambient shadow) used across the UI.

## Download the APK

Open **Releases** → [`v1.0`](https://github.com/crazycapturec-a11y/dynamic-bar-/releases/latest) → download `LiquidGlass.apk`.

1. Open the APK on the phone and allow "install unknown apps" when asked.
2. Launch **Liquid Glass**.
3. Tap **Grant overlay permission** → enable "Display over other apps".
4. Tap **Launch dynamic bar**.

The pill appears under the camera cutout. Tap it to expand, tap again to collapse. The state chips (Idle / Music / Timer / Call / Charge) switch what it shows — the overlay updates live.

Every push to `main` rebuilds the APK with GitHub Actions and re-attaches it to the `v1.0` release, so the download link always points at the newest build. You can also grab it per-run from the **Actions** tab (`LiquidGlass-apk` artifact).

## Build from source

Requires JDK 17 and Android SDK 35 (`compileSdk` / `targetSdk` are 35, `minSdk` is 26).

```bash
gradle wrapper            # once — regenerates ./gradlew (Gradle 8.9)
./gradlew assembleDebug
# APK → app/build/outputs/apk/debug/app-debug.apk
```

The `gradle-wrapper.jar` is intentionally not committed; `gradle wrapper` recreates it.

## How the pieces work

| Path | What it does |
| --- | --- |
| `dynamicbar/DynamicBarService.kt` | Foreground service hosting a Compose overlay window (`TYPE_APPLICATION_OVERLAY`). On Android 12+ it enables `FLAG_BLUR_BEHIND`, so the pill really blurs whatever is behind it. |
| `dynamicbar/DynamicIsland.kt` | Pill ↔ squircle spring animation, one layout per state: music, timer, call, charging, idle. |
| `dynamicbar/BarState.kt` | Shared `StateFlow` so the control center and the overlay stay in sync. |
| `ui/Glass.kt` | The liquid glass modifier, animated aurora backdrop, glass buttons, chips, switch and slider. |
| `ui/ControlCenter.kt` | The in-app control center screen. |
| `.github/workflows/build-apk.yml` | Builds the debug APK on every push and uploads it to the `v1.0` release. |

Requirements: Android 8.0 (API 26) or newer. Window blur needs Android 12+; everything else works below that.
