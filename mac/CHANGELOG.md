# Island for Mac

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
- **Calendar**, for your next event.
- **Automation** (Spotify / Music), to read the song and control it.
- **Accessibility**, for notifications in the island: Settings → Notifications → Allow, then switch Island on.
