# Lidox Island for Windows

Each `## <version>` section becomes the GitHub release notes when that
version in `windows/VERSION` reaches `main`.

## 0.1

**First Windows release.** The same Dynamic Island as Mac and Android, now
built for Windows 10 (2004) and newer: a pure-black capsule at the top
centre of the screen that opens into an interactive card.

- **Now playing** via Windows SMTC: album artwork with adaptive accent
  bars, title, artist, live progress bar you can drag to seek,
  play / pause / next / previous, and an audio output picker.
- **Volume & brightness HUD + sliders**: Core Audio master volume/mute
  control and WMI display brightness (where supported), plus a compact
  pill HUD when hardware keys change them.
- **Timer**: Home · Timer · Shelf tabs in the open card. Pick 1–60
  minutes; the orange countdown stays in the resting pill with pause and
  cancel buttons, plays a chime and shows a glowing notice when done.
- **Drag-and-drop File Shelf**: drop files onto the island (or drag
  towards the top edge) to park them, drag them back out to any app,
  double-click to open, or right-click to reveal in Explorer.
- **Live activities**: charging flash pill, low-battery indicator,
  camera (green) and microphone (orange) privacy dots, Focus / Quiet Time
  pill, and Bluetooth headphone connect banner.
- **Click-through when resting**: transparent mouse pass-through when the
  pointer is away; hover or click opens smoothly with configurable iOS
  spring motion and optional Glass / Black / Artwork / Image backdrop.
- **Tray icon & Settings**: Start with Windows, Glass/Black look, motion
  style & speed, custom island background, and GitHub `win-v*` update checks.
- **Installer**: `LidoxIsland-Setup-win.exe` (Inno Setup, per-user, no
  admin needed) plus a portable `LidoxIsland-win.zip` with SHA-256 sums.

Not yet: Windows toast notifications (Windows restricts
`UserNotificationListener` to packaged MSIX apps). See `windows/README.md`.
