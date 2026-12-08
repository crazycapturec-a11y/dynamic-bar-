# Lidox Island for Windows — first slice

The Mac island is Swift + AppKit. **None of that runs on Windows**, so this is a
new codebase in C# / WPF that reimplements the same idea: a small black capsule
that sits over the middle of the taskbar, shows what is playing, and opens into
a card.

## Status — read this first

This is a **first vertical slice, written but never compiled**: the machine that
produced it has no Windows toolchain. Treat it as a starting point that a
Windows machine turns into a real app, not as a finished product. Expect to fix
build errors on the first `dotnet build`; the structure and the Win32/WinRT
choices are the part that matters.

## What it does

| Piece | State |
| --- | --- |
| Borderless, always-on-top, transparent window, top centre of the screen | done |
| Resting capsule that grows into a card on hover | done |
| Now playing (title / artist / play state) via System Media Transport Controls | done |
| Play / pause / next / previous through SMTC | done |
| Clock + "not playing" resting state | done |
| Notifications, timers, battery, charging, calendar | **not yet** |
| Tray icon, start with Windows, settings window | **not yet** |
| Multi-monitor and DPI changes | **not yet** (primary screen only) |

## Build

```powershell
winget install Microsoft.DotNet.SDK.8
cd windows\LidoxIsland
dotnet build -c Release
dotnet run -c Release
```

Windows 10 build 19041 (2004) or newer, because the now-playing API comes from
the Windows SDK (`Windows.Media.Control`) through CsWinRT.

## How it works

- `IslandWindow.xaml` — the capsule. `WindowStyle=None`, `AllowsTransparency`,
  `Topmost`, `ShowInTaskbar=false`, positioned by hand at the top centre.
- `IslandWindow.xaml.cs` — hover expands (width/height animate, corner radius
  follows height), a `DispatcherTimer` keeps the clock honest, and the window is
  repositioned on every resize so it stays centred.
- `NowPlaying.cs` — wraps
  `GlobalSystemMediaTransportControlsSessionManager.RequestAsync()`; exposes
  `Changed`, `Title`, `Artist`, `IsPlaying` and the four transport commands.

## Next steps, in order

1. **Make it click-through when resting.** Add `WS_EX_TRANSPARENT` to the window
   via `SetWindowLong`, so the capsule does not swallow clicks when it is small,
   and remove it while the card is open. This is the Windows equivalent of the
   Android `FLAG_NOT_TOUCHABLE` work.
2. **Notification listener.** `UserNotificationListener` for toasts, with the
   same two-line card the phone app uses.
3. **Timers and charging** — `DispatcherTimer` plus
   `System.Windows.Forms.SystemInformation.PowerStatus` (or WMI).
4. **Tray icon + start with Windows** — `NotifyIcon` and a Run-key entry.
5. **DPI / multi-monitor** — listen for `DisplaySettingsChanged`, re-centre.

## Design rules (kept from the phone app)

- The capsule is **pure black**; the rim is a 1 px inner stroke at 8.5 % plus a
  1 px top highlight at 16 %, so it reads as a hole in the screen.
- Radius follows height: 20 px at rest, 44 px open.
- Springs, not linear easing: `ElasticEase` or a hand-rolled spring, never
  `QuadraticEase`.
- Type: Segoe UI Variable at 16 / 13 with −0.3 px tracking until a bundled
  Inter is added.
