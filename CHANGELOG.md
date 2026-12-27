# Changelog

Each `## <version>` section becomes the GitHub release notes when that
`versionName` reaches `main`.

## 1.80

- **iOS-like island motion:** Fixed Simple UI skipping the island's spring animations; essential island motion now runs independently of launcher simplification.
- **Fluid island gestures:** Swipes and pulls follow the finger directly, lock to one axis, recognize flings, and settle with a spring.
- Added gesture regression tests.

## 1.79

- **Simpler Lidox Hub:** Simple UI now uses a plain app grid and a flat searchable App Library, with fewer decorative animations.
- **Accessibility:** Added TalkBack labels and actions, 48dp touch targets, and an Accessibility settings shortcut.
- **Island notifications:** Notification cards now measure their content height so long text, reply fields, and action buttons are not clipped.
- Removed **Edge Lighting** and **Hide island in screenshots**; the explicit Screenshot action remains.
- Fixed simple-UI state updates and slider semantics.

## 1.78

- **Fix: Lock Screen depth effect over the clock and date**:
  - Added **Choose lock photo with depth** directly in **Settings → Lock Screen → Depth** and **Clock & Widgets → Clock**, cutting out the subject from the uncropped photo with matched screen-aspect cropping on all Android versions.
  - Added live **Depth status** (`Ready ✓`, `Downloading…`, `No subject`, `Retry`) and automatic preloading of the on-device AI segmentation model so depth doesn't fail silently on first wake.
  - Fixed **Clock & Widgets** preview and **Preview lock screen** so the depth subject renders in front of the clock and date without poisoning the real lock wallpaper cache, and guarded capture against dark frames, mid-capture unlocks, and one-off empty detections.
- **Play Store flavor & compliance updates**: Separated `direct` and `play` build flavors, added prominent Accessibility disclosure and in-app Privacy Policy, and updated Android 14+ foreground service compatibility in `IslandService`.

## 1.77

- Fix: on the Home screen, long-press an app and tap **Delete App**. It did nothing, because Android 9 and newer refuse the uninstall request without a permission that was missing. The permission is added. If Android still refuses, the app's own info page opens, where Uninstall works.
- The accessibility warning that Android shows is explained in the guide and in Settings, so it is clear what the helper does and that nothing leaves the phone.

## 1.76

- The screen behind **Control Centre** and **Notification Centre** now blurs more as you pull further down, not just fade in at one strength. Two copies of the screenshot are kept: a light blur at the start of the pull and the full blur when the panel is open.
- The dark layer behind the panel also deepens with the pull.

## 1.75

- Fix: **Control Centre and Notification Centre now follow your finger from the first pixel** when you pull down. Before, the first 8 dp did nothing.
- Fix: **the panel no longer waits for the blur.** It used to stay invisible for up to 320 ms while the screen screenshot was ready, so the pull looked like a jump. The panel moves at once and the blur fades in when it is ready.

## 1.74

- Fix: **Hide status bar** did nothing on some phones. The hide request was sent before the Home screen window was ready, so Android dropped it. It is now sent again when the window is ready and when the Home screen gets focus.
- If the bar still stays, turn the switch off and on again after this update.

## 1.73

- New switch: **Settings → Launcher → Hide status bar**. The phone's clock, battery and icons go away on the Home screen, so only the island shows at the top. Swipe down from the top to see them for a moment.
- Other apps keep their status bar, and the switch is off until you turn it on. If your phone still shows the bar on the Home screen, turn it back off.

## 1.72

- Lidox is free, so after each update the app opens with one small card asking you to follow on Instagram, TikTok or Facebook. One tap opens the app. Tap **Skip** and it stays away until the next update.
- Nothing is locked behind a follow: every feature works the same with or without it.
- Fix: island unresponsive to touch after update / helper bind.
- Fix: top-edge strips no longer overlap the island.

## 1.71

- **Fix: island unresponsive to touch after update / helper bind**: Fixed the startup race where `IslandService` could stay attached as an app overlay underneath the status bar and top-edge pull strips even after the Depth helper connected, and ensured the island always re-attaches on top if strips are re-added.
- **Fix: top-edge strips no longer overlap the island**: The left and right top-edge pull strips now leave a clear gap around the Dynamic Island so they can never swallow taps meant for the pill.
- **Hardened touch window & diagnostics**: Added host context + explicit layout positioning/title for `TouchProxy`, guarded `ensureReachable` against hidden/landscape states, prevented Face Unlock from triggering camera auto-hide on the lock screen, synced lock badge state when unlocked inside apps, and added touch-layer & tap-count telemetry to the Helper report.

## 1.70

- Notification cards now stack: the newest notice shows, the ones before it wait behind, and swiping the card up brings the next one instead of losing it.
- Swipe the notice card up to close it and clear that notification from the phone too. Swipe it down to open the app it came from (other cards keep Control Centre / Search on a pull down).
- One app that posts several notifications gets one card: app name with a count ("WhatsApp · 3 messages") and up to three message lines, newest first. A faint "+N more" says other apps are waiting behind it.
- A notification dismissed in the shade now drops only its own line from a grouped card; the rest stay.

## 1.69

- **Volume & brightness HUD pill**: Adjusting media volume or brightness now shows an animated level bar and percentage right inside the island (Settings → Dynamic Island → Live Pills → Volume & brightness).
- **Quick utility drawer & built-in Stopwatch**: Tap the resting island for Stopwatch, 5m Timer, Torch, and Screenshot. Starting the stopwatch keeps a live timer in the pill and expands to Start/Pause, Lap, and Reset controls.
- **Inline Reply & notification actions**: Expanded notification cards now surface up to two notification actions, including an inline Reply field that sends straight from the island without opening the app.
- **Auto-hide in Camera & fullscreen apps**: Automatically hides the island (and side pill) when the camera opens or when inside chosen apps (Settings → Dynamic Island → Hide in apps).
- **Charging speed & time-to-full + headset battery %**: The charging card now reports wattage and remaining charge time when Android provides them, and the expanded music player displays connected Bluetooth headset battery beside the audio route.
- **StandBy Photo Frame**: Swipe between Widgets, Clock, Photos, and Now Playing in StandBy, with your chosen photo slideshow (Settings → Lock Screen → StandBy photos) and corner clock over Night Mode.

## 1.68

- Test: SteadyHidden (5 tests) locks the 2.6 s idle-hide delay so the media-session blink cannot come back.
- Fix: a switch that Samsung answers with a confirmation dialog ("Turn on Bluetooth?") now has that dialog's confirm button pressed, so the switch actually moves. DialogConfirm (4 tests) covers the button choice, including "Turn on" over "Turn on again tomorrow".

## 1.67

- Fix: the island no longer blinks away and back while music plays. On some phones the media session drops for a second or two mid-song, and "hide when idle" took that as "nothing to show": the pill vanished and came back every couple of seconds. The island now waits 2.6 s of real quiet before hiding (it still returns instantly when something happens).
- Fix: the Helper report says why the island's window is not steady, instead of only "fallback" - the one line that explains a dancing island.
- The island now tries to rebuild its steady, screen-wide window when the depth helper is bound but the steady window never took (for example when the second window was refused at start-up). Bounded to two tries, so a phone that always refuses it is not rebuilt in a loop.

## 1.66

- Fix: the island stops dancing sideways again. On a phone without the depth helper the island's window was still resized to its exact width, so every small change - the privacy dot, the Siri glow, a compact pill coming and going - re-laid the window out, and Android paints a resized overlay at its old left edge for a frame. The window now starts, and stays, at one resting width that has room for all of those, and only a card that really needs the room widens it (in whole steps), returning to the same width afterwards. A flip between two small sizes now asks for the same width twice, so nothing moves.

## 1.65

- Fix: Control Centre switches now work on a phone that is not in English. The helper looked for English words ("Wi-Fi", "Bluetooth") in the phone's panel, so on a Tamil, Hindi or any translated panel it found nothing and every switch failed. It now matches the tile's resource id, which is never translated, and keeps the words only as a fallback.
- Fix: a hotspot tile is no longer mistaken for Wi-Fi when both are matched by id.
- The release check no longer turns the build red: a push that does not bump the version still builds and tests, and only skips publishing (with a warning) so the v1.64 download is never overwritten.
- The download page now has a real share picture, so a Lidox link shows an image in WhatsApp, Telegram and X instead of a bare text card.

## 1.64

- Fix: the Control Centre switches do switch now. The helper clicked the tile, waited 320 ms, did not yet see the new state (Wi-Fi and Bluetooth take a second or two to report it) and tapped the tile again - which turned it straight back off. Every switch that shows on/off appeared to do nothing. A tile is now pressed exactly once, and the press counts as done while the phone catches up.
- Fix: Control Centre no longer closes itself while a switch is being pressed. Opening the phone's panel to press the tile used to look like you had left the app, so the panel finished and vanished mid-press.

## 1.63

- The island no longer stays dead after a burst of failures. It still stops hammering after five stops in a minute, but now tries once more a minute later instead of giving up until the phone is restarted.

## 1.62

- If the island ever stops drawing, the Helper report now records why: the exception, its message and the first frames, plus a line when it gives up restarting. Before this the reason only went to logcat, which needs a cable — so a crash could only be guessed at. Settings → Control Centre → Helper report → Copy, then send the "Last problem" lines.
- The download page (`site/index.html`) lists the phone and Mac builds with a version picker, sizes, dates and release notes.
- Windows: a first slice of Lidox Island for Windows lives in `windows/` — a capsule over the taskbar with now playing and the four transport buttons. It is written but not compiled (there is no Windows toolchain on the build machine), and `windows/README.md` says exactly what works and what does not.

## 1.61

- Fix: the last of the island's sideways wobble on phones without the depth helper. Every frame of the opening and closing animation asked for a new window width, and each of those resizes made the system lay the window out at the new width a frame before it moved it, so the pill stepped sideways and back for the whole animation. The window now grows in a few coarse steps, so an opening card is never clipped, and shrinks once, 650 ms after the island has settled.

## 1.60

- Fix: the island answers to taps again. 1.58 moved the island's taps into a separate invisible window on every phone, but that window only works when the depth helper is connected, so phones without it got an island that drew and opened by itself yet ignored every tap. Those phones are back to the directly touchable window they have always used, and Lidox now checks before every move that the island can still be touched, so no fallback can leave it deaf again.

## 1.59

- Type now has iOS tracking: every size is set slightly tighter, and the tightening grows with the text, the way SF Pro is set on an iPhone. It applies everywhere at once - the island, Control Centre, banners, lock screen, launcher and Settings - and it is the change you notice at a glance.
- New: Settings → Blur & Liquid Glass → Text -> "iOS font". Lidox has always shipped Inter (the closest free relative of SF Pro); the switch turns it off for anyone who prefers their phone's own font. The tracking stays either way.
- Haptics on the island now have a separate feel per action - opening, folding back, a second activity splitting off, picking something, a long press, an alert arriving - instead of one generic buzz for all of them.

## 1.58

- Fix: the island no longer steps left and right when something happens. The app only stopped resizing the island's window on phones where the depth helper was connected; everywhere else every notification, song change or charge opened a window resize, and Samsung paints a resized overlay window's old frame at its new left edge for a few frames. The screen-wide, never-resized window is now used with or without the helper (with the old behaviour kept as a fallback if the touch window cannot be added), so the island stays where it is on every phone.
- The island also stays put when the phone reports its camera hole slightly differently after a keyboard, edge panel or multi-window change (see 1.57); both causes of the "dancing" island are now gone.

## 1.57

- Fix: the island no longer drifts left and right on its own on Samsung phones. Some configuration changes make Android describe the same camera hole slightly differently, and the island followed every description; now only a rotation or a display-size change may move it, and it re-centres itself if the window is ever moved.
- Smaller APK: release builds are now shrunk and optimised.
- Security codes are no longer copied to the clipboard by themselves. The island shows the code with a Copy button, and Settings → Smart → Security codes has the old automatic copy as an opt-in. Copying in the background leaked one-time codes to clipboard history, and to whatever app was in front on older Android.
- Privacy: notification history, notifications held for the Scheduled Summary, the last weather location, wallpapers kept by Lidox and the crash notes are no longer included in Android's cloud backup or in a phone-to-phone transfer.
- Privacy: the weather request now sends a position rounded to about a kilometre instead of the exact one.
- Fix: the microphone dot no longer lights up for "Hey Google" on Android 8 and 9.
- Fix: messages that tell you to turn on the depth helper now name the switch you actually see in Accessibility ("Lidox lock screen depth").
- Fix: the updater now accepts an APK only from GitHub's own hosts, with the same signing certificate as the installed app and the size GitHub reports.
- Battery: Game Mode checks which app is in front every 5 seconds instead of every second while no game is open.
- The app, its settings and its update banner now call themselves Lidox everywhere (a few screens still said "Liquid Glass").

## 1.56

- Fix: the setup guide now shows the first time you open Lidox after installing it. On newer Android a fresh install looked like an update, so the guide was skipped. Updating from an older Lidox still skips it.

## 1.55

- Notifications now move like iOS 16, on the lock screen and in Notification Centre: swipe up on the cards to open the full list (it scrolls), swipe down to fold it into a Stack and then into a count.
- Swipe a card left for Options and Clear (a stack says Clear All); Options now opens the iOS menu: Mute for 1 Hour, Mute for Today, View Settings. Swipe right to open.
- Hold a card for the big preview in Notification Centre too (it was lock screen only), with a haptic tick. "N more" is now tappable.
- Fix: the island no longer "dances" (grows and shrinks again and again on its own). If something keeps switching on and off, the island now holds still at one size until it calms down. The camera/microphone dot sits inside the pill instead of widening it, and needs a real use of a second before it shows. The island also keeps its place when Android briefly forgets where the camera is. Each time it calms itself, the Helper report says what was flipping.

## 1.54
- New: hold the Control Centre connectivity block (or tap between its buttons) and it grows into the big iOS card: Aeroplane Mode, Quick Share, Mobile Data, Personal Hotspot, Wi-Fi and Bluetooth, each with its name and status. Hold Wi-Fi for nearby networks or Bluetooth for your paired devices.
- Fix: Notification Centre no longer drops down by itself right after you unlock.
- New: notification cards look like iOS 16+: light grey frosted glass with dark text (lock screen and Notification Centre). Your old colour is still in Lock Screen → Cards.
- New: Display As (Lock Screen → Notifications): Stack (default; newest on top, "6 more from Slack, Yelp and LinkedIn"), List (grouped by app), or Count ("8 Notifications"). Tap to see them all, "Show less" to fold them back.
- New: red number badges on home screen icons and folders, from your notifications (switch in home screen Customise).
- New: green call bar while you're in a call away from the call screen: a green pill with the call time (default) or a full "Tap to return to call" bar. Tap to go back to the call. Settings → Dynamic Island → Calls.
- New: a one-time, step-by-step welcome guide on first open (like a login). Each permission step waits and moves on by itself when you switch it on; Skip on every step. It never shows again, even after updates. Uninstall and reinstall shows it again. People updating from an older Lidox do not see it.

Installs over 1.53. **Test build first** — this one goes out only after you try it.

**New: Game Mode** (Settings → Game Mode, on by default)
- When a game comes to the front, Lidox's helpers get out of the way. **5 seconds after you leave the game** they come back by themselves. The island keeps working.
- Games are found automatically (every app marked "Game" on the Play Store). You can add any app or remove one in the list.
- **Real OFF / ON** when you have given the one-time PC permission (the same one used for hiding system icons) and **Usage access**. The helpers are then really switched off in Android's list, so games that look for Accessibility apps don't see them.
- Without those it **pauses** instead. The helpers stay on in Android's settings but do nothing in games (no strips, no swipes).
- A short "Helper off" / "back on" message (can be turned off). If Lidox or the phone stops during a game, the helpers are put back the next time it starts.

**Island motion log:** the Helper report (Settings → Control Center → Helper report → Copy) now has the island's window mode (steady or not), how often the window changed in the last minute, and the last 60 things the island did, with times. Send it if the island still dances.

**Test 5 fixes**
- **The island no longer bumps sideways when it opens, closes or changes.** With the helper on, the window was already screen-wide, but the island's own view inside it still changed width and was put back in the centre one frame late, so it bumped a little on every change. Now that view is screen-wide too and never moves; the island is centred inside it in the same frame it is drawn.
- Watches and other Bluetooth accessories no longer pop the island again and again: a watch that drops and re-makes its link stays quiet. Only a change that lasts (2.5 s for connected, 15 s for disconnected) shows, and nothing shows for devices already connected when the island starts.
- Plugging in no longer shows "Charging On Hold" by mistake: Samsung says "not charging" for a moment after the cable goes in, so that is ignored for the first 15 seconds.
- Live activity buttons: "Send" or "Extend" no longer get an X symbol (only whole words like End, Stop, Exit count).

**The Dynamic Island now covers the iPhone's events.**

*Charging*
- Plugging in, wireless pads ("Wireless Charging" with the pad symbol), **Charging On Hold** in orange when the phone stops charging to protect the battery, green at 100%, low battery, and "Unplugged" with no card left behind.

*Music*
- The open player shows **where the sound plays** (Phone, or your buds / speaker name) under the artist; AirPlay changes it.
- Buds connecting still show the AirPods-style battery ring.

*Calls*
- The open call card has **Mute, Speaker, Hold and End**, like the iPhone. Mute and Speaker light up white when on.
- The small pill shows the call time with your voice waveform; muted shows a red slashed mic; on hold turns orange.
- Lidox uses the phone app's own buttons when it has them, otherwise Android's mute / loudspeaker. If the phone doesn't allow it, the call screen opens.

*Timers, stopwatch, recordings*
- The Clock app's timer and stopwatch open like the iPhone timer: the round **Pause / Resume** and **X** buttons, and the big orange time.
- **Screen recorder and Voice Recorder**: a red dot that breathes, the running time, and Stop.

*Navigation, rides, deliveries, flights (automatic per app)*
- Navigation: the big turn arrow and distance, the street, the arrival time, and the app's **Exit** button.
- Rides: a **car driving along a bar** to you.
- Deliveries: **four steps** (Ordered, Preparing, On the way, Delivered) with the current one glowing.
- Flights: the **dotted arc between the airports** with the plane on it.
- Other Live Updates with progress: **segment bars**.
- Every live activity shows the app's own buttons (Pause, Cancel, Exit, Stop, Call driver …).

*System (the Android versions of iPhone-only things)*
- **Quick Share / Nearby / Bluetooth** sending or receiving files: the AirDrop-style ring filling up, then a tick.
- **Google / Samsung Wallet** tap-to-pay: "Done" with a tick that draws itself (like Apple Pay).
- **Find Hub / Find My Device**: phone ringing or an unknown tracker.
- **Watches and Bluetooth accessories** connecting / disconnecting.
- **Personal Hotspot** on / off.
- **Flashlight**: the open card now has a **brightness bar** you drag (on phones that can dim the torch).
- Silent, Focus, VPN and the unlock tick work as before.

*Switching between activities*
- **Swipe the island left or right** to bring the next activity in (music ↔ timer ↔ ride …).
- **Tap a bubble** beside the island and that activity takes the island.
- A notification, a short pill or a ringing call always stays in front until it's done.
- Push the open island up to fold it back to the small pill.

*New look for the open island:* **Glow** (Settings → Position & Camera → Open island look) is the new default. It's black like the iPhone, with a soft light round the edge in your App style colours that slowly turns. Glass and Black are still there.

**A new futuristic look for the Lidox app.** Every page and every option is still there, they just look new:
- A living background: deep space with slowly drifting colour light and twinkling stars linked by thin lines.
- Dark glass cards with a glowing edge. A light follows your finger across any card you touch.
- Pages zoom in out of the glass, and their rows float up one after another.
- The main page has a living orb that breathes while the island is on, a status chip, a glowing "Turn everything on" button with colour flowing through it, live numbers (features on, live now, permissions) and big glass tiles.
- Glowing icons, neon switches, sliding glowing tabs, glowing sliders, and titles with light running through the letters.
- **New: App style** on the main page: **Neon** (blue and purple, like the icon), **Aurora** (green, pink and teal) or **HUD** (sci-fi grid, scan line, cut corners and a terminal font).

**The island stops jumping.** When the island opened, closed, or a notification or song came in, it jumped to the left and slid back to the camera. The cause: every time the island changed size, its window changed size too, and the phone drew the old picture at the new window's left edge for a moment. Now (with the helper on) the island's window is always as wide as the screen and never changes width, and lets every touch through to the app below. A separate invisible window, exactly over the island, takes the island's taps.

**Taps are back the way you like them.**
- **Tap** the island: opens the card (player, Answer / Decline, timer). Tap again to close. Closing a notification's card clears that notification.
- **Long-press** the island: opens the app behind it (Music, the call, the chat, the trip).
- Timer, charging and status pills are the phone itself, so a long press does nothing on them.

**New: Notification time** (Settings → Dynamic Island, under the notification style): **3 s, 5 s (default), 8 s, 10 s or Until tap.**
- A new notification stays in the island for that long, then shows as a small pill for 2 seconds and goes.
- Banners over apps and on the home screen stay for the same time.
- System pills (Silent, headphones, low battery, VPN, Focus, charger unplugged) stay that long too. With "Until tap" they stay 10 seconds, because they go away by themselves.
- Charging keeps its own "Charging animation stays" setting.

Also in this build: the resting pill is the iPhone's 126 x 37 shape, and the island opens and closes with iOS springs.

## 1.53

Installs over 1.52 (or tap Install on the Software Update banner).

**Control Centre switches change the moment you tap them, like iPhone.** Your helper report showed Bluetooth pressed 14 times in 25 seconds, and every press worked. The helper needs a second or two to press Samsung's switch, and Bluetooth or Wi-Fi need a moment more to really turn on. During that time our button didn't change, so it got tapped again, and every extra tap switched it straight back.
- The button now turns on (or off) as soon as you tap it, and stays that way while the phone catches up.
- Extra taps on a switch the helper is still pressing are ignored, so it can't flip back and forth any more.
- If the switch really didn't move after 6 seconds, the button goes back to the real state.

Versions 1.48 to 1.52 already made the helper check that each switch really moved, and it no longer taps a switch that isn't on screen.

## 1.52

Installs over 1.51 (or tap Install on the Software Update banner).

**Why this one is for you:** the island flickered. It was showing and hiding itself again and again, so it looked like it was blinking.

**The island no longer blinks.** If something appears for a split second (a notification that an app replaces at once, a status pill that comes back, the camera or microphone dot), the island now waits until the screen has been quiet for about two thirds of a second before it folds away. Anything real still opens it instantly.
- **No more pinching on every notification update.** The island used to pinch back to a pill and reopen whenever a notification was replaced by a new one, even from the same app. It now only does that when the kind of thing changes (music to a call).
- **The camera and microphone dot no longer strobes.** A camera that opens and closes in a flash (face unlock retrying, a scanner starting) has to stay on for a quarter of a second before the green dot shows, and the dot clears half a second after the camera is free.
- **The island is not rebuilt when the helper reconnects.** Android reconnects the accessibility helper fairly often; every reconnect used to throw the island away and draw it again from scratch. That was a blink of its own. It now only rebuilds when the island actually has to change window type.
- **The helper report can now show a blinking island.** Settings → Control Center → Helper report has a new line: how many times the island appeared or disappeared in the last minute. A number we can fix; "it flickers" is hard to pin down.

**The app is now called Lidox Hub.** The name under the icon and in the Settings header, nothing else: the package, your settings and the install-over-the-old-version path are unchanged.

## 1.47

Installs over 1.46 (or tap Install on the Software Update banner).

**Control Centre sideways, like iPhone.** When you pull down Control Centre in a sideways app (YouTube full screen, games), it no longer squeezes into a thin column that gets cut off at the bottom. Like iOS in landscape, it spreads over two halves:
- Left: Wi-Fi / Bluetooth / Flight mode / Mobile data and music, with brightness, Focus, rotation lock and volume under them.
- Right: your round controls (torch, timer, calculator, camera, screen recording…).
- Everything fits the screen at once, sized to your phone. The Now Playing and Connectivity pages are sized for sideways too.

## 1.46

Installs over 1.45 (or tap Install on the Software Update banner).

**New Lidox icon:** the blue glass L.

**StandBy, redone like iOS 27.3** (charging and locked; or Settings → Lock Screen → Preview StandBy):
- **Swipe sideways** between three views: Widgets, Clock and Now Playing (when music plays).
- **Clock faces:** swipe up or down for Digital, Analog (with a seconds hand), Solar (the sun moving across the sky through the day) or Floating (big bubbly numbers).
- **Colours:** long press a clock to change its colour. Each face remembers its own colour, and StandBy opens on the view and face you used last.
- **Smart Stacks:** two widget stacks; swipe each up or down. The left stack has a clock, the calendar (today's date) and the weather. The right stack has music (play, pause, skip), battery and your next alarm.
- **Now Playing:** the song fills the screen, with big artwork and controls.
- **Night Mode:** in a dark room everything turns dim red so it doesn't light up the bedroom. It uses the light sensor; turn it off in Settings → Lock Screen → StandBy → Night Mode.
- It also works with the phone upright (the widgets stack top and bottom).

## 1.45

Installs over 1.44 (or tap Install on the Software Update banner).

**New name and icon: Lidox.** The app is now called Lidox and uses your gold L icon.

**Island when the phone is sideways.** The island now moves to the camera at the side, as an upright pill, like iPhone. It hides while a video or game fills the screen. With "Hide when idle" on, it only shows while something is live (music, a call, a timer).

**Home screen stays upright.** The home screen no longer turns sideways and gets squashed. Apps still rotate.

**iPhone-style icons.** Phone, Messages, Camera, Photos, Settings, Clock, Calculator, Browser, Music, Mail, Calendar (shows today's date), Maps, Weather, Notes, Contacts, Files, Play Store, Voice Memos, Health, Wallet and Reminders get iPhone-style icons, drawn for this app. Samsung's built-in apps also get their iPhone names (Messages, Photos, Clock…). Every other app fills the full iOS rounded square. The look switches to "Default" once so you see the colours; pick another look or turn off "iPhone icons" in Home screen → Customise.

## 1.44

Installs over 1.43 (or tap Install on the Software Update banner).

**Fix: Control Centre switches were seen but not pressed.** Your helper report showed "Flight mode" right there in Samsung's panel, but the press didn't happen.
- The helper now also takes switches that Android calls "not visible" (our panel covering Samsung's can cause that).
- If Samsung ignores the normal press, the helper does a real tap on the switch, letting the tap through our panel for a split second.
- Turns Samsung's tile pages to find switches on page 2 (Power saving, Auto rotate…).
- The Helper report now says how each switch was pressed (or why not), and includes the Last problem.

## 1.43

Installs over 1.42 (or tap Install on the Software Update banner).

**Control Centre buttons no longer jump to Settings.**
- The switches now have their own small helper: **Liquid Glass Control Centre switches**. Turn it on once: Settings → Control Centre → Control Centre switches → Turn on. The old lock screen depth helper is back exactly as in 1.41.
- Without that helper, a button shows a short message at the top of Control Centre with **Set up**, instead of opening Settings.
- **It turns off by itself?** Settings → Control Centre shows the fix: App info → ⋮ → Allow restricted settings, then turn it on and tap Allow; Samsung: Battery → Unrestricted.
- **Helper report** (Settings → Control Centre → Copy): when the helpers start and stop, which switch could not be found and what Samsung's panel showed, plus Android's own reason if the app was stopped. Send it if something still fails.

**Notification Centre, iOS 26 style.**
- Clear Liquid Glass cards over your blurred lock screen wallpaper; the glass now bends the same blurred picture, so cards sit in it naturally.
- Rounder cards, a bigger app icon, title and time on one line and up to four lines of text.
- **Swipe left** a little for glass **Options** and **Clear** buttons, all the way to clear; **swipe right** to open.
- Opened stacks get the app name with glass **Show less** and **×** (clear the group); closed stacks show two thinner cards underneath.
- Bigger iOS player: larger artwork, title and artist, the time bar with times, big controls.

## 1.42

Installs over 1.41 (or tap Install on the Software Update banner).

**Important, once:** phone Settings → Accessibility → Installed apps → Liquid Glass lock screen depth → turn it OFF, then ON, and allow it. It now needs to see Samsung's quick panel so it can press switches there.

- **Control Centre buttons really switch now** and the panel stays open, like iPhone: Wi-Fi, Bluetooth, Mobile data, Aeroplane mode, Hotspot, Location, Dark mode, Low Power, Rotation lock and Do Not Disturb. The helper quietly presses the same switch in Samsung's panel, hidden behind ours. If it can't, you get a short message and the old settings screen opens.
- **Closing like iPhone:** swipe up anywhere, tap an empty space, or press Back, in both Control Centre and Notification Centre. Control Centre pages now change only with the dots on the right.
- **Notification Centre background is your lock screen wallpaper, blurred**, like iPhone. It is saved the next time the lock screen depth effect runs; until then your home wallpaper is used.

## 1.41

**Fix: Samsung's panel opened instead of ours.** The real reason: after an error, Android quietly stops the accessibility helper but still shows its switch as ON. Without the helper nothing can sit above the status bar, so Samsung's panel won, the island pull opened Samsung's panel and "Try it now" opened the old page.
- **Crash shield:** one error no longer takes the app (and the helper) down. The last error is shown in Settings → Control Centre → Last problem, with a Copy button.
- **Real helper status** in Settings → Control Centre: Running ✓, or a red **"Helper has stopped" → Fix** that opens Accessibility. The island's notification says so too.
- **Fix once:** Settings → Accessibility → Installed apps → Liquid Glass lock screen depth → turn it OFF, then ON.
- The top-edge strips now belong to the helper itself, so they are there whenever it runs (left half = Notification Centre, right half = Control Centre), and only switch off on the lock screen.
- **Always replace Samsung's panel** (on by default): if Samsung's panel still opens somehow, it closes at once and ours opens. Buttons that open Samsung's panel on purpose still work.
- **Show touch strips (test):** paints the strips red (Control Centre) and blue (Notifications) so you can see they are there.

## 1.40

Installs over 1.39 (or tap Install on the Software Update banner).

- **Control Centre and Notification Centre now really open over other apps (TikTok too).** They are now a layer floating above every app, drawn the same way as the island, instead of a separate screen. Samsung often blocked that screen from opening inside other apps, so nothing happened. The layer also sits above Samsung's own panel.
- **iOS pull-down:** the panel follows your finger. Control Centre grows down from the top-right and the screen behind blurs and darkens more as you pull. Notification Centre slides down with your finger. Let go after about a third and it opens; otherwise it slides back. A quick flick opens it too.
- **Bigger pull areas:** left half of the top edge = Notification Centre, right half = Control Centre, in every app.
- **Pulling the island down opens Control Centre** (you can switch back to Search or Ask in Settings → Dynamic Island → General → Pull down on the island).
- **If Samsung's panel still grabs the swipe** (some full-screen apps), it is closed at once and ours opens.
- The panels animate at normal speed even with Samsung power saving on.

## 1.39

Installs over 1.38 (or tap Install on the Software Update banner).

- **Our iOS 27 Notification Centre and Control Centre in every app (TikTok too).** Pull down on the left of the status bar for Notification Centre, on the right for Control Centre, in any app, not only on our home screen. Before, the left side opened Samsung's panel in other apps.
- **Control Centre opens faster.** The frosted picture behind it now starts the moment your finger touches the corner, and the panel opens at the same time instead of waiting for it.
- **One Liquid Glass slider (iOS 27):** Settings → Blur & Liquid Glass → Ultra-Clear ↔ Fully Tinted. It changes the open island, Control Centre, Notification Centre, lock screen, dock, folders and widgets together. Ultra-Clear shows almost only the glass edges with bright highlights; Fully Tinted is frosted and easy to read.
- **Light and Dark icons:** Settings → Launcher → Icon style (or Edit Home Screen → Customize) now has Default, Glass, Clear, Tinted, Light and Dark. With Clear, Tinted, Light or Dark, folders turn into matching frosted-glass panes.
- **Focus Home Screen:** Settings → Launcher → Focus Home Screen. A second Home Screen with its own apps, widgets, folders, dock, icon style and glass level. Choose Always to set it up, then DND (Do Not Disturb, or a Samsung Mode that turns it on) or Schedule (for example 09:00–17:00). Your normal Home Screen comes back by itself.

## 1.38

Installs over 1.37 (or tap Install on the Software Update banner). Fixes the open island being cut off.

- **The open island is no longer cut off at the sides.** Android was limiting the island's window to about 320 dp, so the artwork, the times, the timer buttons and "Timer 4:34" were chopped off. The window now grows to fit the whole card.
- **Glass is easier to read:** the open island lets less of the screen behind show through, so text under it no longer mixes with the song name. Settings → Position & Camera → Open island look → Glass slider still goes from Clear to Tinted.
- **The timer's grey button is now an ✕**, like iPhone (it showed a phone hang-up icon).

## 1.37

Installs over 1.36 (or tap Install on the Software Update banner). The island looks like your iOS 27 pictures.

- **Glass island:** when the island opens, the card turns see-through Liquid Glass, like the iOS 27 concept, with a bright glass edge. The small island stays black over the camera. Settings → Position & Camera → Open island look: Glass or Black, and a Clear ↔ Tinted slider.
- **Music card:** ☆ on the left presses your player's own Like / Favourite button (Spotify Liked Songs, YouTube Music thumbs up …) and fills in when the song is liked. Then ⏪ ⏸ ⏩, and AirPlay on the right. If the player has no Like button, ☆ opens the player.
- **Timer card like iPhone:** an orange pause button and a grey X on the left, "Timer 1:23" on the right. Pause, then tap again to carry on.
- **Face ID in 3 steps, in green:** scanning → processing (a turning ring) → unlocked (a tick in a circle), for unlocking and for apps.
- **Notifications slide in from the left (iOS 27):** banners, the Lock Screen and Notification Centre. Turn off in Settings → Dynamic Island → Notifications.
- **"Search or Ask" (iOS 27):** pull the island down and a search bar grows out of it, with your most used apps, app results, Ask rows for your AI apps (Gemini, ChatGPT, Claude …), the web and the Play Store. Control Centre still opens from the top-right corner. To get Control Centre back on the island: Settings → Dynamic Island → General → Pull down on the island.

## 1.36

Installs over 1.35 (or tap Install on the Software Update banner). The open island now looks like the iPhone.

- **Compact iPhone card when the island opens:** it sits just inside the screen edges, with the camera inside it at the top. The island width setting no longer stretches it over the clock and battery.
- **Every card is redone iPhone-style:** music, calls, timers, charging, notifications, navigation, rides and deliveries, buds, Silent Mode, torch, low battery and codes.
- **Music card like the iPhone picture:** small rounded artwork, song and artist, a coloured waveform top right, a scrub bar with elapsed and remaining time ("2:10 … -2:35"), iPhone ⏪ ⏸ ⏩ buttons and AirPlay on the right.
- **New: Open island size** (Settings → Position & Camera): Smaller, iPhone or Bigger, with a preview of the card at its real size on your phone.
- **Island size is now automatic:** it is worked out from your real screen, like each iPhone size. Choose "By hand" to get the Width slider back.
- **Island animations moved to Settings → Launcher → Motion:** style, speed and motion blur, with a live preview (a song starts, the island opens into the music card and folds back). Tap the preview to replay.
- The rainbow beat ring still runs round the island while music plays (Settings → Dynamic Island → General to turn it off).

## 1.35

Installs over 1.34 (or tap Install on the Software Update banner). Face ID in the island, like iPhone.

- **Face ID in apps:** when an app asks for your fingerprint or face (banking, Google Pay, password managers), the island opens into the iPhone Face ID square. The face (or fingerprint) icon scans, then turns into a tick with a light buzz. If you tap Cancel or Use PIN, it just closes. Needs the Liquid Glass helper in Accessibility.
- **Unlock as the Face ID square:** unlocking now shows the same square with the scan and tick. Prefer the small ring round the camera? Settings → Dynamic Island → General → Face ID unlock animation → Small ring.
- **Face or fingerprint icon is picked by itself** from what your phone uses.
- **SMS codes are copied automatically:** a small "🔑 482913 · Copied" pill shows for a moment, ready to paste. Turn off "Copy automatically" in Smart Features to get the old card with a Copy button.
- Android doesn't tell other apps whether the fingerprint worked, so the tick is a best guess: it shows when the box closes without Cancel.

## 1.34

Installs over 1.33 (or tap Install on the Software Update banner). The Dynamic Island, closer to iOS 27.

- **Siri orb (iOS 27):** when Gemini, ChatGPT, Claude, Bixby or another assistant is open, the island swells into a bigger pill with a swirling glass orb and a voice wave inside it, in place of the old rainbow glow.
- **Notifications drop down as banners under the island**, like a real iPhone, instead of coming out of it. (Settings → Dynamic Island → Notifications → "In island" brings the old way back.)
- **Up to 3 live activities at once (iOS 27):** for example a call in the island, music in a bubble on the right and a timer in a bubble on the left.
- **New iOS-style Now Playing card:** bigger artwork, song and artist, a coloured waveform, a white scrub bar with elapsed / remaining time, plain white back / play / forward buttons, and an AirPlay button that opens the phone's cast and audio output screen.
- **Call card like iPhone:** one row with the photo, "mobile" and the name, and big red / green buttons on the right.
- **Timer card like iPhone:** grey × on the left, big orange countdown on the right.
- **The open island runs almost edge to edge**, like on iPhone.

## 1.33

Installs over 1.32 (or tap Install on the Software Update banner).

- **Charging animation goes away by itself, like iPhone:** plug in and it shows for 2 seconds, then the island goes back to normal. It no longer stays until you unplug.
- **Choose how long:** Settings → Dynamic Island → General → Charging animation stays: 2 sec, 3 sec, 5 sec, or Always (the old way, until unplugged).
- **Fully charged:** when the battery reaches 100% while plugged in, a short "Fully charged" pops up for 2 seconds.
- "Charger unplugged" works the same as before.

## 1.32

Installs over 1.31. Screenshots without the island, and updates right inside the app.

- **Software Update (like the Mac app):** every time you open Liquid Glass it checks for a new version and downloads it in the background. A blue banner appears at the top of Settings: tap **Install**, then Install on Android's popup. There is also a **Check** button under Settings → General → Software Update. The first time, Android asks you to allow "Install unknown apps" for Liquid Glass.
- **Hide island in screenshots** (on by default): the island is left out of screenshots and screen recordings. Some phones show a black patch instead; turn it off in Settings → Dynamic Island → General → Screenshots.
- **Double-tap the island** to take a screenshot: the island steps aside, the screenshot is taken, and it comes back.
- **Screenshot button in Control Centre** that does the same. It is in the default layout; if you changed your controls, add it in Settings → Control Center.

## 1.31

Installs over 1.30. Notification Centre rebuilt again, this time like **iOS 26 / 27** (Liquid Glass).

- **The Lock Screen slides down:** your wallpaper stays sharp (not frosted), with the date and the big **Liquid Glass clock** in your lock screen's own font and glass at the top.
- **Compact clock (iOS 27):** turn it on to get a small time next to the date, so the wallpaper gets the whole screen.
- **Clear Liquid Glass cards:** the wallpaper bends through each notification like real glass. Notifications rest at the **bottom** of the screen, one stack per app. Tap a stack to open it, swipe sideways to clear, scroll up for older ones ("Earlier").
- **Liquid Glass slider (iOS 27):** Settings → Lock Screen → Notifications → Notification Centre. Drag left for Transparent, right for More Tinted (easier to read).
- **Now Playing card** with the song, scrub bar and controls; swipe it away (iOS 27) and the music keeps playing.
- **Glass × button** that stretches into "Clear", and glass torch / camera lenses in the bottom corners that swell when pressed.

## 1.30

Installs over 1.29. Seven fixes for the phone, all in one update.

**Dynamic Island**

- **Answer works.** The green Answer button now presses the phone app's own Answer button first, checks a moment later that the call really picked up, and if not tries Android's answer, then shows the phone's call screen. It never just does nothing.
- **No more frozen island.** After a call the island folds back to the small call pill by itself, the hidden helper screen used for answering can no longer stay stuck over the screen, and if the island ever stops responding it rebuilds itself.
- **Tap and long press swapped.** A tap opens the island (music controls, call buttons, the message); tap again to close it. A long press opens the app it is showing (Music, the call, the chat, the ride).
- **Calls and messages while music plays.** Like iPhone, the call or message takes the island and the music moves into the small bubble beside it, then comes back when they are done. Before, messages never showed while a song was playing.
- **Charger unplugged.** Plugging in shows the charging animation once. Pulling the cable out now shows a short "Unplugged" pill with the battery left, never the charging animation again, and a charging card coming back after a message stays quiet.

**Control Centre**

- **Ours, not Samsung's.** The top-right corner strip is a little wider and taller and reacts to a shorter pull, so it catches the swipe before Samsung's panel. If Samsung's panel opens anyway, it is closed at once and ours opens.
- **Swipe down on the island** to open Control Centre from anywhere.

**Notification Centre (Liquid Glass home screen)**

- **Rebuilt in the iOS 17 / 18 style:** your wallpaper blurred behind it, the date and a big clock at the top, notifications grouped in one stack per app (tap a stack to open it, swipe sideways to clear), an iOS "×" then "Clear" button, and torch and camera buttons in the bottom corners. Swipe up to close.
- **Swipe from the very top-left edge** of the home screen now opens it too, instead of Samsung's panel.

## 1.24

Installs over 1.23. New Dynamic Island settings page with tabs, like other island apps: **General / Animations / Notifications** (Settings → Dynamic Island).

**Notifications tab**

- **Notification style: In island / Banner.** In island: new notifications come out of the Dynamic Island. Banner: iOS banners slide down over apps and the home screen instead. A live preview shows each.
- **Notification outline: Glow / Glass.** Glow: a soft ring around the island in the app's own colour (green for WhatsApp, pink for Instagram, blue for Messenger, taken from the app icon). Glass: a thin frosted rim, bright along the top. The preview shows the real island with your choice.

**Animations tab**

- **Animation style: Smooth / iOS / Bouncy.** Smooth glides with no bounce, iOS is the iPhone feel (default), Bouncy stretches and wobbles more.
- **Speed: Slow / Normal / Fast.**
- **Motion blur** on or off (the iOS blur from 1.23: island, cards, banners, folders, Control Centre, opening apps).
- A live preview island with a Play button to try each setting.

**General tab**

- Everything from the old Behavior page (music, calls, charging, Live Activities, hide when idle, Face ID animation), with Live Pills below.

## 1.23

Installs over 1.22.3. iOS motion blur everywhere: things are soft while they move and come into focus as they land, like on iPhone.

**Dynamic Island**

- Everything inside the island (the notification, music, call, timer, Face ID ring, the pills either side of the camera) melts in from a blur as it slides out of the camera, and blurs away as it goes back in.
- Each line of an opened card (the notification text, buttons, artwork) sharpens one after another.

**Notification cards and banners**

- Lock-screen cards rise in out of focus and sharpen as they settle; swiping one away softens it as it slides off.
- Banners over apps and on the home screen drop in from a blur and blur away when flicked up or when they leave.

**Home screen**

- Opening an app: the home screen zooms in and blurs as the app grows out of its icon. Coming back, it settles in from a blurred zoom.
- Folders open out of a blur. Control Centre and Notification Centre come into focus as they're pulled down (on the home screen and over apps).

Needs Android 12 or newer for the blur; older phones get the same motion without it.

## 1.22.3

Installs over 1.22.2. Fix: app notifications didn't show in the island.

- New notifications from apps (WhatsApp, messages, email, …) now come out of the Dynamic Island everywhere: over any app and on the home screen. Tap one to open that chat.
- Before, while the phone was unlocked, "Banners over every app" and "Banners on the home screen" (both on by default) showed them as banners at the top instead, so the island only got them on the lock screen. Both are now off by default.
- If you prefer iOS banners, turn them back on in Settings → Notifications.

## 1.22.2

Installs over 1.22.1. Fix: Answer in the island still didn't pick up phone calls.

- Android only lets an app answer a phone call if you allow it to "make and manage phone calls". The first time you press Answer without that, the island now shows Android's Allow popup right there, and **the call is answered as soon as you tap Allow**. After that, Answer works straight away every time.
- With the permission, the island uses Android's own answer first, which works on every phone (Samsung's call notification button didn't always answer).
- If you choose Don't allow, the phone's own incoming-call screen opens so you can still answer.
- Decline / hang up also use Android's own end call first when allowed.
- WhatsApp, Telegram and other app calls still use that app's own Answer button.

## 1.22.1

Installs over 1.22. Fix: tapping a notification in the island didn't open anything.

- Tapping a message in the island now opens it exactly as tapping it in the notification shade would: straight into that chat, email or post, not just the app's home screen. The notification is then cleared, if the app asked for that.
- Android blocks apps from opening other apps from the background, and that silently stopped the tap. The island now opens apps through its accessibility service (when that's on) and passes Android the permission to start them, so the tap goes through. Music, calls, Live Activities and the "Open" button use the same path.
- Answer / Decline from WhatsApp-style call notifications use the same fix.

## 1.22

Installs over 1.21. Calls in the island: answer works, the caller's name shows, and long press does something.

**Answering calls**

- Answer in the island now presses the phone app's own Answer button (from its call notification), which works on Samsung without any extra permission. If that isn't there, it uses Android's answer call, and failing both it opens the incoming-call screen, never the dial pad as before.
- Decline and hang up work the same way.

**Caller name and photo**

- Android only tells apps that the phone is ringing, not who is calling, so the island used to say "Incoming call". It now reads the caller's name (or number) and contact photo from the phone app's call notification.
- Calls from WhatsApp, Telegram, Meet and other calling apps show in the island the same way, with their own Answer / Decline.
- Tapping a call opens the call screen (or the calling app).

**Tap and long press, like iOS**

- **Long press** the island to open it into its card: music controls, Answer / Decline, timer, ride details. Long press again to close it.
- **Tap** music, a call, a notification or a Live Activity to open its app, as on iPhone. Status pills (ringer, torch, …) still open their card on a tap.
- Long press the resting island (when it is set to always show) to open the island settings.

This needs Notification access (Settings → Permissions), which the island already uses for music and notifications.

## 1.21

Installs over 1.20. The island only shows while something runs, a Bluetooth fix, and iOS motion for notification cards and the island.

**Island only when something is running**

- With nothing live, the island now shrinks into the camera and disappears; taps there go straight to the app underneath. Music, calls, timers, notifications, Live Activities, the unlock animation and the camera/mic dots bring it back, growing out of the camera like iOS.
- On by default. Settings → Island → **Only when something is running** brings back the always-on pill.

**Bluetooth in Control Centre no longer jumps to Settings**

- The tile read Bluetooth's state from a setting Samsung fills differently, so it sometimes thought Bluetooth was on when it was off. Tapping it then asked Android to turn Bluetooth *off*, which Samsung refuses, and the app fell back to Bluetooth settings. It now asks the Bluetooth adapter itself.
- Turning on uses Android's one-tap "Allow" popup. Where something can't be done from an app (Android doesn't let apps turn Bluetooth off, or Nearby devices permission is refused), Control Centre pulls down the phone's own quick panel with a short note instead of opening the Settings app.

**iOS motion**

- **Island notification card:** the app icon pops in, then the app name (with "now"), title and message rise in one after another, and the Open button lands last. Cards unfold downward from the camera and fold back up into it.
- **Switching activities:** going from one live activity to another, the island pinches back to the plain pill for a beat and then opens out with the new one, like iOS.
- **Live Activity cards** get the same staggered entrance.
- **Lock screen and Notification Centre cards:** new notifications rise into place one after another; tapping a stack fans its cards out of it; cards sink a little under your finger instead of showing a ripple; **swipe a card or stack sideways to clear it**.

## 1.20

Installs over 1.19. Live Activities in the island, earbud battery, and the last two home screen gaps.

**Live Activities from other apps**

The island now picks up what other apps keep running in the notification shade and shows it like an iPhone Live Activity:

- **Navigation** (Google Maps, Waze, OsmAnd and others): the turn arrow on the left of the camera and the distance to the turn on the right. It takes priority over music; the music moves into the small bubble.
- **Rides** (Uber, PickMe, Bolt, inDrive, Grab and others) and **deliveries** (Uber Eats, Daraz, foodpanda, Domino's and others): the app icon and the minutes to arrival, with a progress ring when the app reports one. The island opens into a card for a moment when the trip or order starts.
- **Clock timers and stopwatches** from the Clock app: a live countdown or count-up.
- **Android 16 Live Updates and Samsung Now Bar** notifications from any app.
- Tap the island for the card (title, details, the big number, progress) and **Open** to go straight to the trip, route or timer.
- When two things are live at once, the second one splits off into the bubble on the right.
- Switch it off in Settings → Island → **Live Activities**.

**Earbud battery**

- When Bluetooth earbuds or headphones connect, the pill now shows their name and charge with a battery ring, like AirPods, as soon as they report it (green, red at 20% or less). Phones that hide the earbud battery still show the plain "connected" pill.

**Home Screen**

- The dock now slides away on Today View and App Library and comes back on the Home Screen pages, following your finger, like iOS.
- **Move apps between App Library folders:** open a folder, tap **Move Apps**, tap an app and pick the folder it belongs in. **Sort Automatically** puts it back.

## 1.19

Installs over 1.18.1. A new unlock animation and an iPhone-style Home Screen built from scratch.

**Unlock: a small Face ID circle in the island**

- The big Face ID on the lock screen is gone. When you unlock, the island grows just a little: a small lock on the left and a small circle on the right that scans and turns into a green tick ring, then the lock opens and the island shrinks back.
- A gentle iOS-style tap (a click with a soft tick after it) plays when the unlock completes, on phones that support it.

**Home Screen, like an iPhone**

- **Fresh iOS layout.** On the first start after this update the Home Screen is reset once to the iPhone default: Phone, Browser, Messages and Music in the dock; Calendar and Weather widgets on page one with the usual iPhone apps under them (FaceTime, Calendar, Photos, Camera, Mail, Notes, Reminders, Clock, News, TV, Podcasts, Store, Maps, Health, Wallet, Settings, or the closest apps on your phone); everything else after, A to Z. Settings → Launcher → **Reset Home Screen** does it again any time.
- **Liquid Glass Clear icons** are now the default. Original, Glass and Tinted are still in Settings and Customise.
- **Today View.** Swipe right from the first page for a column of widgets with search on top: Weather, Up Next, Clock, Batteries and Music. Tap Edit (or long-press) to jiggle them, remove them with −, or add more with Add Widget.
- **App Library**, the last page, now looks like iOS: a search field, then folders in pairs (Suggestions, Recently Added, Social, Entertainment, Productivity & Finance, Creativity, Utilities, Information & Reading, Travel, Shopping & Food, Health & Fitness, Games). Tap a big icon to open the app, or the small cluster to open the whole folder. Search shows an A–Z list of every app.
- **iOS 26 Search pill** above the dock, in Liquid Glass. It turns into page dots while you swipe between pages and in jiggle mode.
- Pressing Home on the home screen goes back to page one.
- Pages, dock, folders, jiggle editing, Spotlight (swipe down), long-press menus and the app open zoom all stay.

## 1.18.1

Installs over 1.18. Fix: getting stuck in Control Centre.

- **A close bar at the bottom of Control Centre.** Tap the line at the bottom, or swipe it up, to close. While you are editing controls it means Done.
- **Swiping up always closes.** Before, when the controls filled the screen (especially while editing), the list ate the swipe, and taps between controls were ignored, so there was no way out. Now, once the list reaches its end, the rest of the swipe closes it.
- **Home closes it.** Pressing Home, or the home swipe, now closes Control Centre on the Liquid Glass home screen. Before it did nothing there. Home also closes folders, search and edit mode, as on iOS.
- Control Centre over other apps closes right away when you press Home.

## 1.18

Installs over 1.17. The first batch of the 365-feature plan: smart notification features, privacy dots and native clock digits. Everything is in Settings → **Smart Features**.

**Security codes in the island**

- A one-time code in a message (OTP, verification code, PIN) pops out of the island as a card with a **Copy** button.
- It works with English, Tamil, Sinhala and Hindi wording. It skips amounts, dates and phone numbers.
- Turn on **Copy automatically** and the code goes straight to the clipboard. The clipboard marks it as sensitive, so Android hides the preview.
- Codes are found on the phone only. They are never stored or sent anywhere.
- The card only appears while the phone is unlocked.

**Edge lighting**

- The screen edges glow when a notification arrives. Pick Rainbow, App colour or White.
- Updates to the same notification (download progress and so on) don't light up again. Nothing lights up during Do Not Disturb or for silent notifications.
- It needs the accessibility helper or "Display over other apps".

**Announce notifications**

- New notifications are read aloud (app, sender, message) while headphones or buds are connected. Never on the speaker.
- Off by default. It only reads while the phone is unlocked.

**Notification history**

- The last 300 notifications are kept on this phone, grouped by day.
- Search by app, sender or text. Tap one to open the app. **Clear History** wipes it.
- They are stored in the app's private storage. Turn the switch off to stop keeping new ones.

**Mute an app for 1 hour or for today**

- Long-press a notification. Under the actions there are now **Mute 1 Hour** and **Mute Today**.
- A muted app gets no island, banner, edge light or voice. Its notifications still go to the Android shade.
- Muted apps are listed in Smart Features with an **Unmute** button.

**Camera and microphone dots**

- A green dot on the island while any app uses the camera, orange while one records with the microphone, as on iOS.
- When the island is idle it grows slightly to hold the dot. With an activity showing, the dot sits beside the island.
- The torch doesn't count as the camera. "Hey Google" / Bixby wake-word listening doesn't count as the microphone.

**Focus pill**

- Turning Do Not Disturb on or off shows a pill in the island: Do Not Disturb, Priority only, Alarms only, or Focus Off.

**Clock digits in your language**

- The lock screen clock can use Tamil (௧௨:௪௫), Sinhala, Hindi or Arabic digits. Settings → Smart Features → Lock screen clock digits.
- Only the clock changes. The rest of the phone stays as it is.
- The Sinhala digits are the traditional Sinhala numerals. Some fonts draw them in a fallback style.

**Limits**

- Announce uses your phone's text-to-speech voice and language.
- The camera/mic dots use Android's public callbacks. A few system apps may not report through them.

## 1.17

Installs over 1.16. Fixes from your 1.16 feedback, plus one new effect.

**New: rainbow beat ring**

- While music plays, a rainbow sweeps round the island and pulses to the beat: a glow outside the island, a thin rim inside it. Each song gets its own tempo.
- It works in the small pill and in the big player. It fades out when you pause.
- Settings → Island → Behavior → Rainbow beat ring.

**Island no longer freezes**

- The waveform, progress bar and time used to stop while music kept playing. This happened when Samsung power saving set Android's animation speed to 0.
- The island now runs on its own frame clock at normal speed, whatever the system animation setting is.
- When the screen comes back on, the island re-reads the player.

**Unlock animation now plays**

- The Face ID unlock (scan → ring → tick) now plays in the island every time you unlock. That includes fingerprint on Samsung's own lock screen.
- Before, a quick fingerprint unlock turned the screen on already unlocked, so the animation was skipped.
- It waits for Samsung's lock screen to fade out, then plays.
- Settings → Island → Behavior → Face ID unlock animation.

**Our Control Centre, not Samsung's panel**

- Pull down from the top-right corner of any screen and Liquid Glass Control Centre opens. Pulling from the left still opens Android's notifications.
- This needs the accessibility helper. Only the helper can sit above the status bar.
- On the lock screen the corner is left to Samsung.
- Settings → Control Center → Open from any app (and "Try it now").

**Control Centre fixes**

- The big music player no longer shows the controls through it. The panel fades and sinks behind it, and the player is more solid.
- **+ now edits controls** instead of opening the app:
  - the round controls jiggle;
  - tap one with – to remove it;
  - pick from Add a Control: Low Power Mode, Personal Hotspot, Location, Dark Mode, Silent Mode, Do Not Disturb (1 hour), Voice Memos, Code Scanner, Screen Recording, Alarm, Torch, Timer, Calculator and Camera.
- You can also hide Now Playing, or reset the controls. Long-press a control to start editing. Your layout is saved.

**Battery**

- Paused music and closed panels no longer redraw the island 60 times a second. Every animation stops while the screen is off.
- Lock screen widgets only refresh while they are on screen.
- Banners over apps disappear when you dismiss their notification elsewhere.

## 1.16

Installs over 1.15. Fixes from your 1.15 feedback.

**Island you can touch**

- On Samsung the status bar sat above the island, so taps never reached it.
  With the accessibility helper on, the island now lives in an accessibility
  window above the status bar and answers every tap and long-press. Settings →
  Behavior shows a "Touch the island" row while the helper is off.

**Face ID unlock**

- Swipe up on the lock screen: the island grows into a square and scans with
  the Face ID glyph while Android checks your face or fingerprint. Then it
  ticks green and opens. It also plays after any unlock, even with music on.
- The padlock above the clock springs open.
- After unlock the lock screen waits a moment so the hidden previews open up
  before it slides away. Turn on "Stay on lock screen after unlock" to keep it
  until you swipe, like iPhone.

**Notifications**

- Smaller iOS-size cards that scale to your screen.
- Show Previews (Always / When Unlocked / Never). With When Unlocked, locked
  cards show only the app and "Notification" until you unlock.
- Long-press a card for the iOS preview. The background blurs and you get the
  full message, the picture and the app's buttons (Reply, Mark as read…).
  Reply types right in the card.
- Banners over every app: new notifications slide down as glass banners on
  top of any app. Tap to open, flick up to dismiss, pull down to expand and
  reply.

**Music when buds connect**

- When buds, headphones or a Bluetooth speaker connect, the island offers your
  last song with its artwork and a Play button, like iPhone. Tap to play. It
  doesn't start by itself. Switch: Behavior → Live Pills → Play suggestion.

**Blur you can customise**

- Blur & Liquid Glass is now on the main Settings page.
- New "Blur in each place" sliders, from Clear to Heavy:
  - lock screen notifications
  - lock screen widgets and player
  - dock
  - folders
  - home screen widgets
- The dock, folders and home widgets are now real Liquid Glass.

**Home screen smoothness**

- Control Centre and Notification Centre follow your finger. The home screen
  blurs and sinks back as you pull, and they spring open or closed when you
  let go.
- You can start the pull anywhere in the top fifth of the screen, below
  Samsung's own status bar panel.
- Folders zoom open over the blurred home screen.
- Coming back from an app, the home screen settles in from a zoom.
- Page swipes settle with a soft spring.

**Depth after changing wallpaper**

- Picking a wallpaper in the lock screen gallery now builds the depth cut-out
  straight from that photo, so the clock goes behind the subject again at
  once.

## 1.15

Installs over 1.14. Changes from your feedback on the Samsung (One UI,
Android 17) phone.

**Blur on Samsung**

- One UI switches off Android's live window blur, so 1.14's blur did nothing
  there. Home screen panels (Control Centre, Notification Centre, the app menu
  and Search) now get blur another way: the accessibility helper takes one
  picture of the home screen just before a panel opens, and the app blurs it.
  - To use it, turn on the helper in Settings → Blur & Liquid Glass →
    "Turn on home screen blur".
  - That row now tells you which kind of blur your phone gets.

**Lock screen**

- The music player card is smaller and scales to your screen. Album art,
  text and buttons shrink on shorter phones, and there's a time-left counter
  and an AirPlay-style output button.
- Missing notification cards: Samsung's "Hide content" or "Notifications on
  lock screen" setting was hiding them.
  - New switch: Lock Screen → Notifications → **Always show on this lock
    screen**. Secret notifications still show as "Contents hidden".
  - When Android holds cards back, a pill says how many.
- With big album art on, the newest notification card still shows under it.

**Home screen**

- **Search, like iOS:** pull down anywhere on the home screen, or tap Search.
  - Siri Suggestions show the apps you open most.
  - Results appear as you type.
  - "Ask ChatGPT / Gemini / Claude …" rows for the AI apps you have.
  - Search Web and Play Store rows, and Recent Searches with Clear.
- **Gestures:** pull down from the top-left for Notification Centre, or from
  the top-right corner for Control Centre.
- **Notification banners:** new notifications slide down as glass cards.
  Tap to open, flick up to dismiss, or they leave after a few seconds.
  - The island doesn't show the same notification twice.
  - Switch: Lock Screen → Notifications → **Banners on the home screen**.
- Icons are back to the apps' own icons by default.
- Lighter shading over the wallpaper.
- The Weather widget is painted with the sky, like iOS.

**Dynamic Island**

- The music waveform works with every player, not just Spotify. YouTube,
  browsers and radio apps that pause to buffer no longer freeze it, and the
  bars take the album art's colour.
- Players that don't fill in the title field (some browsers and video apps)
  now show too.
- The bars move like iOS's live waveform, each one at its own rhythm.
- **AI glow:** the island swells into a lens with a moving rainbow, like Siri
  in iOS 27, whenever Gemini, ChatGPT, Claude, Copilot, Perplexity, Bixby,
  Google Assistant or another AI app is open.
  - Switch: Behaviour → Live Pills → AI glow.
  - It needs the accessibility helper, which now also tells the island which
    app is in front. It sees only the app's name, never what's on screen.
- **Face ID-style unlock:** when you unlock, the island plays the scan, ring
  and green tick before the open lock.

## 1.14

Installs over 1.13. Fixes from your device feedback: blur, notification cards,
Control Centre switches, the island's position and animation, a more iOS-like
home screen, and lock screen wallpaper switching.

**Blur**

- Blur strength (Blur & Liquid Glass) now really blurs the wallpaper behind
  Control Centre, Notification Centre and the app menu on the home screen.
  This needs Android 12 or newer with cross-window blur on.
  - Battery saver can turn cross-window blur off.
  - Older phones get a darker tint instead.

**Notifications**

- Notification Centre uses the same cards as the lock screen, so card colour,
  brightness, Hide text, Group by app and Messengers first all apply there too.
- Changing a Filter & Summary option re-sorts the notifications you already
  have straight away.

**Control Centre**

- **Bluetooth:** tapping it shows Android's "Allow to turn Bluetooth on/off?"
  popup, so one tap switches it for real.
- **Wi-Fi:** opens the small system Wi-Fi panel.
- **New Mobile Data tile:** opens the system internet panel.
- Torch, Timer, Calculator and Camera are now round iOS buttons.
- **Expandable player:** tap the music card to open the big iOS player with
  artwork, scrub bar, controls, volume and audio output.

**Island**

- The island sits on the camera hole, at the very top of the screen.
- **Settings → Position:**
  - Choose **On camera** or **Centre**.
  - Move the island by hand with Up/Down, Left/Right and Width sliders. It moves
    live while you drag.
  - Offsets are now saved in dp, so a position you set before resets once.
- **Smoother animation:** the overlay window no longer resizes on every frame,
  which removes the stutter. The springs and the content cross-fade have been
  retuned to feel like iOS.

**Home screen**

- **App menu:** long-press an app and a menu opens right beside the icon while
  the screen blurs, like iOS. It offers Edit Home Screen, Add to Dock,
  New Folder, App Info and Remove App.
- **Remove App:** choose Delete App (uninstalls it) or Remove from Home Screen
  (the app stays in the App Library).
- **Edit mode:** every app gets a **–** badge.
  - **Edit** (top left) offers Add Widget, Customise and Liquid Glass Settings.
  - **Customise** lets you pick Small or Large icons and the Default, Glass,
    Clear or Tinted icon look.
- **Layout:**
  - Apps open with a zoom from their icon.
  - The dock holds up to 4 apps, and apps in the dock leave the pages.
  - A fresh dock is filled with Phone, Messages, browser and camera.
  - Bigger icons with iOS corner rounding, and no top bar.
- **Weather:** the widget shows the iOS layout with dashes while the first
  forecast loads.

**Lock screen**

- **Lock screen gallery:** long-press the lock screen (away from the clock) to
  swipe through your saved lock screens.
  - Tap one to switch the phone's lock wallpaper, and optionally the home
    wallpaper too.
  - Use **+** to add a photo, **Remove** to delete one, and **Customise** to
    open Font & Colour.
  - Long-pressing the clock still opens Customise directly.

## 1.13

Installs over 1.12. Home screen widgets, Clear icons, lock screen Customise,
big album art and the iOS 26 Control Centre.

**Home screen widgets** (our own iOS-style widgets)

- **Weather:** city, temperature, conditions, high/low, and the next 6 hours.
  The large size adds a list of later hours.
- **Music:** artwork, title and a Play/Pause pill. Medium and large add controls
  and progress.
- **Batteries:** charge rings for the phone and Bluetooth devices.
- **Clock:** analog clock, with the date in the medium size.
- **Calendar:** date and next event. Medium adds a mini month.
- **Up Next:** your next event and how soon it starts.
- **Edit like iOS:** long-press an empty spot (or tap "Edit Home Screen" on an
  app) and the icons start to jiggle.
  - **+** opens the widget gallery. Pick a widget, choose Small, Medium or
    Large in a live preview, then tap Add Widget.
  - Drag icons and widgets to move them. Apps flow around the widgets.
  - Tap a widget to resize it. Tap **–** to remove a widget or folder.
  - Tap Done or Back to finish.
- On first launch you get Weather, Music and Calendar on page one.

**Clear icons**

- New **Clear** icon style (Settings → Launcher): see-through frosted glass
  tiles with white glyphs, like iOS 26. Glyphs come from Android 13 themed
  icons, otherwise the adaptive icon foreground. Widgets turn clear too.

**Lock screen**

- **Customise:** long-press the clock to open the iOS "Font & Colour" panel.
  The clock gets a selection outline, and the phone asks for your PIN or
  fingerprint first, as on iOS.
  - Four "12" font tiles.
  - Weight slider.
  - Glass | Solid.
  - Eight colour dots plus a hue slider for any colour.
- **Big album art:** while music plays, the artwork sits large in the middle and
  the player card shows a scrub bar, times, controls, a waveform and an
  audio-output button.
  - Tap the art to switch to the compact player. Your widgets and
    notifications come back.
  - Tap the small art to go back to big art.
  - Toggle: Lock Screen → Notifications → Big album art.

**Control Centre (iOS 26)**

- **Top:** + and power buttons.
- **Status row:** signal, carrier, Wi-Fi, VPN badge, rotation lock and
  battery.
- **Wide now-playing card:** artwork, AirPlay-style output button, ⏮ ▶ ⏭ and
  a scrub bar with times.
- **Glass pills:**
  - Bluetooth shows the connected device and Wi-Fi shows the network name
    (when Android allows it). Both turn white when on.
  - VPN, a 5-minute timer, torch and calculator.
- **Bottom row:** tall brightness slider, Focus (Do Not Disturb), rotation
  lock, aeroplane mode and a tall volume slider.

## 1.12

Installs over 1.11. The big lock screen update, modelled on Owl Island.

**Clock & Widgets** (Settings → Lock Screen → General)

- **iOS-style clock** with a live preview pinned at the top. Four fonts
  (Classic, Rounded, Serif, Condensed), Weight and Size sliders, and eight colours.
- **Spider-Man style:** each digit hangs to its own length. Set it with the
  Hour/Minute sliders, the default preset, or by dragging the digits in the preview.
- **Material:** Solid, Glass or Clear. Glass shows your wallpaper blurred inside
  the digits once you pick it under "Wallpaper for glass". Depth effect toggle.
- **Widgets:** battery ring, weather, date, alarm, Bluetooth devices,
  sunrise/sunset, world clock, plus the wide Up Next, Forecast and Batteries.
  Four slots, with "Weather next to date" on top of those. Move each widget
  with arrows or by dragging it, and reset with "Put all back in a row".

**Hide System Clutter**

- A guided "Hide everything": opens each Android setting (lock clock,
  shortcuts, lock screen notifications, status bar icons, Now bar music) with
  a hint, and marks each one Hidden or Check. Android doesn't let apps switch
  these off themselves.
- "Hide heads-up notifications" works after a one-time adb permission.

**Notifications**

- **iOS-style stacks:** grouped by app, messengers first, tap a stack to expand
  it. Options: hide text (sender only), lock screen player, Live Activities
  (navigation, rides, timers) on the lock screen.
- **Filter & Summary:** filters for ads, screenshots, system noise ("running in
  background"), counters and duplicates, plus quiet ones (Center only), keyword
  filters and per-app rules. Optional "Remove from shade".
- **Scheduled Summary:** chosen apps wait and arrive together at your times
  (08:00 and 18:00 by default). People, calls, alarms and reminders still
  come straight through.
- **Cards:** eight colours, Hue/Saturation/Brightness/Opacity, and "Raise
  notifications" to keep them clear of the fingerprint sensor.
- **Blur & Liquid Glass:** blur strength, plus a refraction lens on Android 13+
  with Refraction, Edge, Highlight, Rainbow and Clarity controls.

**New permissions**, each asked for only when you switch on the widget that needs it:

- **Internet and approximate location** for weather. It comes from the free
  Open-Meteo service and sends only your rough location.
- **Nearby devices (Bluetooth)** for the Devices and Batteries widgets.
- **Calendar** for Up Next.

New bundled fonts (digits only): Nunito and Noto Serif Display, both SIL OFL 1.1.
The licences are in `licenses/`.

## 1.11

Installs over 1.10.

- **Home screen no longer shows up as a running app.** The launcher and the
  Liquid Glass settings shared one Android task, so after opening settings from
  the home screen the launcher appeared in Recents like an app left running in
  the background. The home screen now has its own task, is hidden from Recents
  (like every launcher), and settings open separately.
- **Back on the home screen does nothing** instead of pushing the home screen
  behind the last app, which brought old apps back to the front.
- The home screen starts fresh when Android recreates it (`stateNotNeeded`)
  and resumes faster when you press Home from an app.

## 1.10

Installs over 1.9.

New island animations, modelled on the iOS Dynamic Island:

- **Liquid springs everywhere:** the island stretches open with a soft bounce
  (width slightly ahead of height) and settles back firmly. Corners follow the
  height, so the capsule morphs into the card without a jump.
- **Content blooms in and out:** every change blurs, scales and fades, and the
  small icons slide out of the camera to each side and back into it.
- **Split layout like iOS:** live things sit either side of the camera instead
  of under it: artwork + waveform for music, phone + timer for calls, an
  orange countdown ring + time for timers, bolt + percent for charging.
- **Pops open for events:** silent switch (the bell rings, then a slash draws
  across it for Silent; it buzzes for Vibrate), charging (battery fills up),
  low battery (shakes), headphones / VPN / torch, new notifications, and a
  finished timer (opens and shakes). Then it shrinks back.
- **Incoming calls open the island by themselves**; the Decline / Accept
  buttons pop in one after the other. Music controls land the same way.
- **Two activities at once:** the second one splits off into a bubble with a
  gooey neck, and merges back when the island opens.
- **Lock screen padlock springs open** with a bounce when you unlock.
- **Touch:** the island swells under your finger, stretches like rubber when you
  pull it down (pull to open, push up to close), with a haptic tick.
- Waveform bars each move on their own rhythm; the timer is iOS orange.

## 1.9

Installs over 1.8.

- **New settings app design**, like the reference screenshots: graphite
  background, a big "Settings" title, one frosted pill per row with a round
  colored icon, grey section headers (Island / System / General), values and
  chevrons on the right, and white iOS-style switches.
- Settings are split into pages with a round back button and segmented tabs:
  Behavior (General / Live Pills), Notifications, Position & Camera (live
  preview, Auto / Manual, width and height sliders), Lock Screen (General /
  Depth, with StandBy), Control Center, Launcher, Permissions and Tips.
- "Turn everything on" switches every feature on in one tap and takes you to
  the permissions that are still missing.
- Permissions page shows every permission with "Allowed" or an "Allow" button.
- Step-by-step help for Android's "App was denied access" message on the
  Lock Screen → Depth tab, with a button that opens the phone's Settings.

## 1.8

Installs over 1.7.

- **Lock screen clock looks like the Samsung / iOS one:** taller, narrow glass
  digits that start right under the date, with a bright bevelled rim and a
  see-through body (the old one was short and almost invisible).
- **Widgets moved under the clock**, on top of the person in the wallpaper,
  with a brighter frosted glass.
- **Date and charging text use the app's iPhone-style font** (they were showing
  the phone's handwriting font).
- **Island on the lock screen:** a lock icon next to the camera while locked,
  turning into an open lock for a moment when you unlock.
- Clearer help for Android's "App was denied access" / "Restricted setting"
  message when turning on the accessibility helper.

## 1.7

Installs over 1.6, no uninstall needed.

### New look
- **Lock screen like iOS:** tall "glass" clock you can see the wallpaper
  through, the person in your wallpaper in front of the clock, a glass battery
  ring widget (plus your next alarm), notifications stacked in dark glass cards
  (tap to fan out), "⚡ 44% · 45 m until full" while charging, and round torch /
  camera buttons.
- **Control Centre like iOS:** connectivity block (aeroplane, mobile data,
  Wi-Fi, Bluetooth), now-playing block, tall brightness and volume sliders,
  rotation lock, screen mirroring, torch, timer, battery saver, Focus,
  calculator, camera, screen recording and silent mode, over a blurred home
  screen (Android 12+). Power and settings buttons at the top.
- **iPhone-style font everywhere** (Inter, bundled), whatever font the phone uses.

### Depth effect on Android 11+
- Android no longer lets apps read the wallpaper, so the depth effect now uses
  an optional accessibility helper: it screenshots the bare lock wallpaper once,
  cuts out the person on the phone, and only does it again when the wallpaper
  changes. Turn it on in Settings → Lock screen.

### Fixed
- Two status bars / two clocks on top of each other on the home screen,
  Control Centre and lock screen. The phone's own status bar is used now.
- Control Centre was see-through, so home screen icons showed through the
  buttons.
- Brightness now changes for the whole phone (after allowing "Modify system
  settings"), not just inside the app.
- Focus / Do Not Disturb could never be granted: the permission was missing.

## 1.6

**One-time reinstall:** builds are now always signed with the same release
key. If 1.5 or earlier is installed, uninstall it once before installing 1.6.
After that, updates install over each other.

### Fixed
- **StandBy now opens when you plug in.** Android 8+ never delivered the
  charger broadcast to the old manifest receiver; the trigger now runs inside
  the island service.
- **Lock screen respects notification privacy.** Hidden ("secret")
  notifications are not shown, and private ones are redacted unless the system
  allows sensitive content on the lock screen. Tapping a notification asks you
  to unlock first, and the camera button opens the lock-screen camera.
- **Music progress no longer jumps back every second.** The bar now
  extrapolates from the player's last reported position and speed, and the
  one-second polling loop is gone (sessions are followed through callbacks).
- **The island no longer blocks taps beside it.** The overlay window is only
  as wide as the island, and tapping outside an open island closes it.
- **Calls switch works live.** Turning Calls off stops the call card; granting
  phone access applies without restarting the island; Decline no longer hides a
  call that is still ringing.
- Ongoing, progress and "alert once" notifications no longer flood the island,
  and Do Not Disturb is respected.
- Newly installed or removed apps show up on the home screen right away.
- The torch and low-battery pills no longer hide notifications and the timer.
- The timer finishes with sound and vibration even while music covers it, and
  is unaffected by clock changes. The call timer keeps counting.
- The lock screen shows your real wallpaper when the app cannot read it
  (Android 13+), and asks for photo access on Android 8.1–12 for the depth
  effect.
- The lock screen and StandBy no longer drop you into this app when they close.
- The island comes back after a reboot or update if it was on.
- Android 13+ asks for notification permission so the "Island is on"
  notification is visible.

### Developer
- Gradle wrapper committed; CI builds pull requests, runs unit tests and lint,
  and publishes a release APK per `versionName`, signed with the committed
  release key in `signing/` (public; see README → Signing).
- Unit tests for the island priority order, battery rules, notification
  filter, lock-screen privacy, launcher layout and cutout geometry.

## 1.5

Live pills: the charging card stays while the cable is in and turns into Full
at 100%, a low-battery warning appears under 15%, and short pills slide out
when the ringer goes silent or vibrates, the torch comes on, a VPN connects or
headphones go in. You can drag the progress bar on the music card to scrub.
