# Island for Mac

## 1.6

**Liquid Glass look (iOS 27).** The open island and its pop-ups are now see-through frosted glass with a bright edge. The small island over the camera stays black. Settings → General → Look: Glass or Black, plus an Ultra-Clear ↔ Fully Tinted slider.

**Better music card.**
- ☆ **Favourite** the song (Apple Music; Spotify doesn't let other apps do this, so the star is hidden there).
- **AirPlay button**: pick which speaker plays the sound (Mac speakers, AirPods, AirPlay, …).
- **Drag the progress bar to skip** to any part of the song. Both times (0:15 … -3:04) are shown.
- When a song has no cover, the player's **app icon** shows instead.

**Live activities.**
- ⏱ **Timer**: open the island → timer tab → pick 1–60 min (or menu bar icon → Start a 5-Minute Timer). The countdown sits in the island with an orange ⏸ and a grey ✕. A sound plays when it ends.
- 🎧 **AirPods pop-up** when they connect, with the left, right and case battery.
- 🟢🟠 **Camera / mic dots** next to the island while an app uses them.
- 🌙 **Focus On / Off** pill when you turn a Focus on or off.
- **Touch ID in the island**: when the Mac asks for Touch ID or your password, the island shows scanning → checking → a green unlocked lock. Nothing shows if you cancel.

**Auto update, like the phone app.** Island checks for a new version when it opens (and every 6 hours), downloads it quietly and shows **"Island 1.x is ready"** in the island. Click it (or the green Install button in the open island) and Island updates and reopens by itself. You can turn this off in Settings → General.

## 1.5

**Easier to quit and update.**
- **Right-click the island** for Settings…, Update to the Newest Version and Quit Island, so you don't need the menu bar icon (it can hide behind other icons).
- **Update to the Newest Version**, also in the menu bar icon and Settings → General: Island closes itself, downloads the newest version and opens again by itself.
- Settings → General shows the version you're running and has a **Quit Island** button.

**Install or update from Terminal** (works even when an old Island is stuck open, because it closes it first):

`curl -fsSL https://raw.githubusercontent.com/crazycapturec-a11y/dynamic-bar-/main/mac/install.sh | bash`

## 1.4

**Brightness and volume in the island, instead of the calendar.** Open the island and the right side now has:
- ☀️ **Brightness**: drag or click along the bar. Works on the Mac's own screen (external monitors can't be dimmed this way, so the bar is greyed out there).
- 🔊 **Volume**: drag or click along the bar. Click the speaker to mute or unmute.

The bars follow the keyboard keys too, and while the island is open the separate volume/brightness pop-up stays away.

The calendar is gone, and Island no longer asks for Calendar access.

**Update:** capsule icon in the menu bar → Quit Island, then in Terminal:

`curl -L -o /tmp/Island.zip https://github.com/crazycapturec-a11y/dynamic-bar-/releases/download/mac-v1.4/Island-mac.zip && rm -rf /Applications/Island.app && ditto -x -k /tmp/Island.zip /Applications && open /Applications/Island.app`

## 1.3

**Island backgrounds:** put a picture, GIF or video inside the island, behind the song and buttons.

Settings → **Background**:
- **None**: plain black, like before.
- **Song artwork**: a blurred, colourful copy of the playing song's cover.
- **Image or video**: choose any picture, GIF or video (MP4, MOV). Videos play muted on a loop, and only while the island shows them, so they don't waste battery.
- **Show**: "When open" (only the big island) or "Always" (the small pills too).
- **Dim**: darkens the background so the text stays easy to read.
- A live preview shows how it looks.

The file is copied into Island's own folder, so moving or deleting the original won't break it.

**Update:** capsule icon in the menu bar → Quit Island, then in Terminal:

`curl -L -o /tmp/Island.zip https://github.com/crazycapturec-a11y/dynamic-bar-/releases/download/mac-v1.3/Island-mac.zip && rm -rf /Applications/Island.app && ditto -x -k /tmp/Island.zip /Applications && open /Applications/Island.app`

## 1.2

- **Opens only when you click it.** Moving the pointer over the island no longer opens it; it stays small until you click. (Want the old way? Settings → General → "Also open when the pointer is over it".) It closes when the pointer leaves.
- **Paused music stays.** When you pause, the island keeps the song's artwork with a ⏸ sign instead of disappearing, so play is one click away. It goes away 30 minutes after nothing is reported, or when Spotify/Music quits.
- **Quicker to notice changes:** play, pause and new songs show up within a second.

**Update:** capsule icon in the menu bar → Quit Island, then in Terminal:

`curl -L -o /tmp/Island.zip https://github.com/crazycapturec-a11y/dynamic-bar-/releases/download/mac-v1.2/Island-mac.zip && rm -rf /Applications/Island.app && ditto -x -k /tmp/Island.zip /Applications && open /Applications/Island.app`

## 1.1

**Fixed: the island's buttons now work.** Play/pause, next, previous, the Home and Shelf tabs and the shelf buttons didn't respond to clicks (most visible on macOS 12). The island now catches every click itself.

- Click the island to open it (moving the pointer over it still opens it too).
- New ⚙︎ button in the open island opens Settings.
- Right-click a file on the shelf to open it, show it in Finder, AirDrop it or remove it.
- Watching for notifications no longer runs on the main thread, so the island can't lag because of it.

**Update:** quit Island (capsule icon in the menu bar → Quit Island), then install the new version the same way as before. The Terminal line is easiest:

`curl -L -o /tmp/Island.zip https://github.com/crazycapturec-a11y/dynamic-bar-/releases/download/mac-v1.1/Island-mac.zip && rm -rf /Applications/Island.app && ditto -x -k /tmp/Island.zip /Applications && open /Applications/Island.app`

## 1.0

The Dynamic Island, now on your Mac.

**Download:** `Island-mac.zip` below. Unzip it and drag **Island.app** into Applications.

**First open:** the app isn't from the App Store, so macOS blocks a normal double-click the first time. Right-click Island.app → **Open** → **Open**. On macOS 15 or newer, if there's no Open button: try to open it once, then go to System Settings → Privacy & Security, scroll down and click **Open Anyway**. (Or in Terminal: `xattr -cr /Applications/Island.app`.)

**Works on:** macOS 12 Monterey or newer, Apple Silicon and Intel.
- MacBooks with a notch: the island grows out of the notch around the camera.
- Macs without a notch and external screens: a black island floats at the top centre and hides when nothing is happening (you can keep it showing in Settings).

**What it shows:**
- **Now playing:** artwork, song, artist, a moving waveform, a progress bar, and previous / play-pause / next. Works with Spotify and Apple Music on every macOS version, and with browsers and other apps up to macOS 15.3 (newer macOS only shares that with Apple's own apps).
- **Charging:** a green pill with your battery level when you plug in.
- **Volume and brightness:** a slim bar in the island when you change them.
- **Calendar:** your next event (hover over the island to open it).
- **File shelf:** drag files onto the notch to keep them there; drag them back out, AirDrop them, or right-click for more.
- **Notifications:** new banners also appear in the island, with a Glow (app colour) or Glass outline. Click to open.

**Settings** (the capsule icon in the menu bar → Settings): General, Animations (Smooth / iOS / Bouncy, Slow / Normal / Fast, motion blur, Play preview) and Notifications, same as the phone.

**Permissions macOS will ask for:**
- **Automation** (Spotify / Music), to read the song and control it.
- **Accessibility**, for notifications in the island: Settings → Notifications → Allow, then switch Island on.
