# Lidox for Mac (Island.app)

A small macOS menu-bar app that puts the same island over the Mac's camera
notch: now playing, a timer, the volume/brightness HUD, AirPods and their
battery, camera/mic dots, Focus state and a Touch ID indicator, all from public
macOS APIs.

- Requires macOS 12 or newer.
- Runs as a menu-bar app (`LSUIElement`), so it has no Dock icon.
- Universal binary (Apple Silicon + Intel), built by
  `.github/workflows/build-mac.yml` on every change under `mac/`.

## Install

```bash
curl -fsSL https://raw.githubusercontent.com/crazycapturec-a11y/dynamic-bar-/main/mac/install.sh | bash
```

That downloads the newest `mac-v*` release, verifies its published SHA-256,
installs `Island.app` into `/Applications` and opens it.

If macOS blocks the first launch ("Apple could not verify…"), open **System
Settings → Privacy & Security** and choose **Open Anyway**. Island is ad-hoc
signed, not notarised, because notarising needs a paid Apple Developer account.
Building it yourself avoids the prompt entirely.

## Build it yourself

```bash
swift build -c release            # debug run
mac/scripts/bundle.sh             # Island.app + Island-mac.zip in mac/dist/
```

`bundle.sh` ad-hoc signs the app, writes the icon, and records the zip's
SHA-256 next to it (`Island-mac.zip.sha256`), which is what `install.sh` and the
in-app updater verify before installing.

## Updates

The app checks for a newer `mac-v*` release eight seconds after launch and every
six hours, downloads it quietly and shows "Island x.y is ready" in the island.
One click swaps the app and reopens it. Prereleases and the Android releases
(`v1.57`) are ignored. Turn it off in **Settings → General → Auto update**.

## Layout

| File | Role |
| --- | --- |
| `Sources/Island/main.swift`, `AppDelegate.swift` | app lifecycle, menu bar item |
| `Sources/Island/IslandPanel.swift`, `IslandView.swift`, `LiveViews.swift` | the island window and its content |
| `Sources/Island/NowPlaying.swift`, `LiveWatchers.swift`, `HUDWatcher.swift`, `NotificationWatcher.swift`, `PowerWatcher.swift`, `AudioOutputs.swift` | the system sources |
| `Sources/Island/Updater.swift` | release check, checksum-verified download, in-place update |
| `Sources/Island/Prefs.swift`, `SettingsView.swift`, `Shelf.swift` | settings, saved state |
| `scripts/bundle.sh`, `Support/Info.plist` | packaging |

There is no automated test target yet; the workflow at least builds the app,
checks the bundle with `lipo`/`plutil`/`codesign` and verifies it starts.
