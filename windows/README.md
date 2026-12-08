# Lidox Island for Windows

The Mac island is Swift + AppKit. **None of that runs on Windows**, so this is a
native C# / WPF implementation of the same Dynamic Island: a pure-black capsule
at the top centre of the screen that reacts to live system events and opens into
a tabbed card (`Home` · `Timer` · `Shelf`).

## Install

Download `LidoxIsland-Setup-win.exe` from the newest `win-v*` release
([Releases](https://github.com/crazycapturec-a11y/dynamic-bar-/releases)) and
run it. It installs per-user (no admin prompt), adds a Start Menu shortcut,
and can add a desktop shortcut and Start with Windows. A portable
`LidoxIsland-win.zip` is published alongside it — unzip and run
`LidoxIsland.exe`, no install needed.

Windows 10 build 19041 (2004) or newer (x64). The installer is unsigned, so
Windows SmartScreen may show "More info → Run anyway" on first launch.

## Feature parity

| Feature | State |
| --- | --- |
| Borderless, topmost, transparent capsule at top centre (multi-DPI aware) | done |
| Click-through when resting (`WS_EX_TRANSPARENT`), pointer-tracked hover/click open | done |
| Configurable spring motion (`Smooth`, `iOS`, `Bouncy`) and speed (`Slow`, `Normal`, `Fast`) | done |
| Now playing via SMTC: artwork, adaptive bars, title, artist, transport, output picker | done |
| Interactive seek progress bar (live interpolated + drag-to-seek) | done |
| Volume & mute slider + hardware-key HUD pill (Core Audio COM) | done |
| Display brightness slider + hotkey HUD pill (WMI on built-in displays) | done |
| Timer tab (1–60 min presets), compact countdown + pause/cancel, sound + glowing notice | done |
| Drag-and-drop File Shelf (`Home` · `Timer` · `Shelf`), persisted across launches | done |
| Battery: green charging flash pill on plug-in, low-battery pill, card battery meter | done |
| Camera (green) & microphone (orange) privacy dots (`CapabilityAccessManager` Registry) | done |
| Headphones / Bluetooth audio output connect pop-up | done |
| Focus / Quiet Time flash pill (`SHQueryUserNotificationState`) | done |
| Glass / Black open look + blurred Album Artwork or custom image backdrop | done |
| System tray icon + tabbed Settings (`General`, `Motion`, `Background`) + Start with Windows | done |
| GitHub `win-v*` update checker ("Install x.y" badge + notice) | done |
| Inno Setup installer + portable ZIP + SHA-256 built by GitHub Actions | done |
| Toast notifications | **not yet** — Windows restricts `UserNotificationListener` to packaged MSIX apps. |
| Per-app native Acrylic blur | **not yet** — uses translucent dark glass (`#CC0A0D13` + specular rim) so rounded corners animate cleanly without DWM artefacts; true Acrylic/notifications need MSIX. |

## Build

```powershell
winget install Microsoft.DotNet.SDK.8
cd windows\LidoxIsland
dotnet build -c Release
dotnet run -c Release
```

CI (`.github/workflows/build-windows.yml`) runs on every change under
`windows/`: it builds, publishes a self-contained single-file `win-x64` exe,
builds the Inno Setup installer (`LidoxIsland-Setup-win.exe`), and on `main`
publishes `win-v<version>` (`windows/VERSION`) with the installer, portable
ZIP and SHA-256 checksums. Windows releases are never marked Latest, so
Android stays the Latest release.

**To cut a release:** bump `windows/VERSION`, add a matching `## <version>`
section to `windows/CHANGELOG.md`, and push to `main`.

## Layout

- `IslandWindow.xaml` / `IslandWindow.xaml.cs` — capsule, 30 Hz pointer/hover tracker, animations, Home/Timer/Shelf card, custom sliders.
- `NowPlaying.cs` — SMTC session manager, artwork/accent extraction, live timeline, `TryChangePlaybackPositionAsync` seek.
- `AudioService.cs` — Core Audio COM master volume/mute + WinMM device/headphone detection.
- `BrightnessService.cs` — WMI brightness polling and setter (`System.Management`).
- `BatteryService.cs` — Win32 `GetSystemPowerStatus` + charging-flash trigger.
- `PrivacyService.cs` — HKCU `CapabilityAccessManager` webcam & mic indicators.
- `FocusService.cs` — `SHQueryUserNotificationState` + notification toast setting watcher.
- `TimerService.cs` — countdown timer, formatting and chime.
- `ShelfService.cs` — persisted drag-and-drop file shelf + shell icon extraction.
- `Prefs.cs` — JSON prefs in `%LocalAppData%\LidoxIsland\prefs.json` + Run key.
- `UpdateChecker.cs` — GitHub `win-v*` version checker.
- `TrayIcon.cs` — WinForms system tray menu.
- `SettingsWindow.xaml` / `SettingsWindow.xaml.cs` — tabbed Settings UI.
- `LidoxIsland.iss` — Inno Setup installer script.
