# Architecture

A map of how Lidox is put together, for anyone changing it. It is one Android
app module (`:app`) with a small macOS app beside it in `mac/`.

## The island

`dynamicbar/IslandService.kt` is a foreground service (`specialUse`) that owns
the overlay. Everything else is driven from it.

```
                     ┌──────────────────────────────────────────┐
   IslandPrefs ─────►│ IslandService                            │
   (settings)        │  • overlay window(s)                     │
                     │  • own Recomposer (always normal speed)  │
                     │  • starts the sources and triggers       │
                     └───────┬───────────────────┬──────────────┘
                             │                   │
        ┌────────────────────┴─────┐   ┌─────────┴───────────────────────────┐
        │ dynamicbar/sources/*     │   │ island state                        │
        │ NotificationRelay        │──►│ IslandController (StateFlows)       │
        │  ├ MediaSession          │   │  ├ content  (IslandContent.pick)    │
        │  ├ notifications         │   │  ├ secondary / tertiary (banners)   │
        │  ├ calls                 │   │  ├ auth, aiActive, camera/mic       │
        │  └ live activities       │   │  └ collapse requests                │
        │ BatteryWatcher           │   └─────────────┬───────────────────────┘
        │ PhoneWatcher             │                 │
        │ StatusPills              │                 ▼
        │ PrivacyWatch             │        ComposeView (IslandUi.kt)
        │ SystemEvents / CallNotices│        inside the overlay window
        └──────────────────────────┘
```

### Windows

The island lives in a window that starts at the very top of the display and is
laid out inside the camera cutout band (`CutoutAnchor` reads the real cutout).

Two window types are possible, and the service switches between them when the
helper connects or goes away:

| Helper | Window type | Behaviour |
| --- | --- | --- |
| off | `TYPE_APPLICATION_OVERLAY` | window is only as wide as the island and takes its own taps (`FLAG_WATCH_OUTSIDE_TOUCH` catches taps outside it) |
| on | `TYPE_ACCESSIBILITY_OVERLAY` (via `DepthCaptureService.overlayContext()`) | window is screen-wide and never resizes (`fixedWidth`), passes touches through, and a small invisible `TouchProxy` window takes the island's taps; also sits above the status bar |

The screen-wide window exists because resizing an overlay window made Android
paint the old frame at the new window's left edge for a few frames, which looked
like the island jumping sideways. With it, the island is centred inside a
full-width view and never moves.

Only the accessibility overlay uses the steady window, because that is the only
place the touch window is proven to deliver touches: v1.58 tried it for app
overlays too and left those phones with a pill that drew and animated but
ignored every tap, which is why 1.60 put the app-overlay case back on the
directly touchable window. `ensureReachable()` is the invariant that keeps this
honest: before any geometry or touchability write, if there is no touch window
in place the drawing window is made touchable again.

The remaining known gap is the app-overlay case: its wrap-content window is
resized on each content change, which is what makes the island step sideways on
One UI. Fixing that without the touch window needs the expanded card in its own
window.

Because the window is screen-wide and horizontally centred, the pill's whole
horizontal position is the window's `x` offset, and only `applyGeometry()` sets
it. That matters for two reasons: a width mismatch cannot move the pill (the
gravity centres it), and any sideways drift must come from a change of `x`.
`x` is derived from the cutout, and the cutout is re-read on every
configuration change — which Samsung sends constantly (keyboard, edge panel,
multi-window, dark mode). Some of those readings describe the same camera hole a
little differently, so following them unconditionally made the island step left
and right and return to the centre when a later reading was normal again.
`AnchorRules` now decides: only a rotation or a display-size change may move the
anchor, a reading that repeats is believed, and a reading that would shift the
pill without either is ignored and noted in the Helper report. `placeTouch()`
also re-centres the window if it ever disagrees with the anchor.

A separate, transient banner window (`BannerQueue` / `OverlayBanners`) shows
heads-up cards and takes focus only while an inline reply is open.

### Composition

Each overlay gets its own `Recomposer` (`islandRecomposer()`) rather than the
app-wide one, so it always animates at normal speed even when the phone's
animation scale is 0. If that composition dies (an error in an effect or a tap
handler), `rebuildSoon()` detaches and re-attaches the overlay, at most five
times a minute.

### Island state and priority

`IslandContent.pickContent()` decides what the island shows when several things
are true at once, in this order:

```
call → playing music → charging → short pill (ringer / headphones / VPN / timer done)
     → notification → timer → long pill (low battery / torch) → paused music → idle
```

Sources only publish facts; the ordering lives in one pure function, which is
why `IslandPriorityTest` can test it without a device.

## The two accessibility helpers

Both are optional and independently switchable.

| Service | Role |
| --- | --- |
| `lockscreen/DepthCaptureService.kt` | Takes one screenshot of the bare wallpaper for the depth effect, blurs snapshots for the glass look, opens the power menu / Quick Settings, reports which package is in front, exposes `takeScreenshot()` for the screenshot button. Its window context is what lets the island use `TYPE_ACCESSIBILITY_OVERLAY`. |
| `ui/SwitchService.kt` | Presses the matching switch inside `com.android.systemui` when a Control Centre toggle cannot be set directly. |

`ui/EdgeStrips.kt` attaches the two invisible top-edge strips to the *helper*
(not the island), because only an accessibility window sits above the status
bar. A pull on the right opens Lidox's Control Centre, on the left its
Notification Centre (`ui/PanelOverlay.kt`, `launcher/NotificationShade.kt`).

`ui/HelperRepair.kt` watches for the state Android leaves behind after a crash
or an update — switch shows on, service not running — and puts the helper back
when the app holds `WRITE_SECURE_SETTINGS` (granted once over adb). Without it,
the notification and the Helper report tell the user what to do.

## Trigger-driven screens

| Trigger | Starts | Watches |
| --- | --- | --- |
| `lockscreen/LockTrigger.kt` | `LockActivity` on `SCREEN_ON` while the keyguard is up | screen on/off, user present |
| `standby/StandByTrigger.kt` | `StandByActivity` on `POWER_CONNECTED` while locked | power connected/disconnected |
| `dynamicbar/GameMode.kt` | — (disables the helpers) | `UsageStatsManager` events, or the helper's window events |

All three are registered *by the island service* at runtime: since Android 8 a
manifest receiver never receives `POWER_CONNECTED`, and starting an activity
from the background relies on the "display over other apps" grant that the
island already needs.

## Data and persistence

Everything is `SharedPreferences` plus a few files in `filesDir`; there is no
database and no server.

| Store | Contents | In cloud backup? |
| --- | --- | --- |
| `island_prefs`, `lock_prefs`, `standby_prefs`, `notify_prefs`, `glass_prefs`, `home_prefs`, `home_layout` | settings and layout | yes (settings only) |
| `smart` | keyword filters, mute list | no |
| `summary_store` | notifications held for the Scheduled Summary | no |
| `weather` | last snapshot and last coordinates | no |
| `notice_history.json` | up to 300 notification titles/bodies | no |
| `depth/`, `glass/`, `lock_walls/` | wallpaper copies | no |
| `crash_shield`, `helper_log` | the last error, the helper diary | no |

The "no" column is enforced by `res/xml/backup_rules.xml` and
`res/xml/data_extraction_rules.xml`. If you add a store that holds message text,
a location or a photo, exclude it there in both files.

## Updating

`update/AppUpdater.kt` asks `api.github.com` for the newest phone release on
every app start, downloads the APK when it is newer, and shows a banner in
Settings. Downloaded APKs are checked before the install button appears: https
on GitHub's own hosts only (redirects are followed by hand, one hop at a time),
the package name, a higher `versionCode`, the reported asset size, and the
**signing certificate digest** compared with the installed app.

`update/UpdateLogic.kt` holds the pure parts (version comparison, release
selection, notes trimming, URL allow-list) so they can be unit tested.

The macOS app has its own equivalent in `mac/Sources/Island/Updater.swift`.

## Testing

| Layer | Where | What it covers |
| --- | --- | --- |
| JVM unit tests (268 tests, `./gradlew testDebugUnitTest`) | `app/src/test/java/...` | every pure decision: priority order, notice filtering, OTP parsing, layout maths, gesture rules, privacy redaction, version comparison |
| Android lint (`./gradlew lintDebug`) | — | permission/manifest/API-level mistakes; `abortOnError = true` |
| Release build (`assembleRelease`) | CI | R8 + resource shrinking + signing |

There is no `androidTest` yet. Adding a smoke test that starts `IslandService`,
opens and closes the island, and opens the lock screen would be the highest
value addition — see `CONTRIBUTING.md`.

## Resilience

`CrashShield` exists because a crash in this process makes Android mark the
accessibility helpers as crashed, and it then refuses to restart them while the
switch still shows on. In release builds it records the last error (shown in
Settings) and keeps the main loop alive; background threads are still allowed to
die normally, and debug builds keep Android's normal crash behaviour so bugs
stay visible while developing.
