# Google Play Store Launch Checklist — Lidox Hub

Everything required in code for Google Play Store compliance lives in the **`play`** distribution flavor (`app/src/play/` + `BuildConfig.PLAY_STORE = true`), while **`direct`** keeps the full GitHub sideload experience (`AppUpdater`, `SwitchService`, ADB helpers, etc.) unchanged.

Because `defaultConfig.versionName` (`1.73`) stays unchanged and `.github/workflows/build-play.yml` never creates a GitHub Release, **existing sideloaded users will not receive any Play Store compliance update**.

---

## 1. Upload Keystore & Play App Signing (Required Before Upload)

The repository includes a public test key at `signing/release.p12`. **Never upload a Play Store build signed with that public key** — Google Play requires a private upload key with Play App Signing.

1. Generate a private upload keystore locally (keep it safe and backed up offline):
   ```bash
   keytool -genkeypair -v -keystore play-upload.jks -alias lidox-play-upload \
     -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Base64-encode it and add these four **GitHub Repository Secrets** (Settings -> Secrets and variables -> Actions):
   - `PLAY_SIGNING_KEYSTORE_BASE64`: `base64 -w0 play-upload.jks`
   - `PLAY_SIGNING_STORE_PASSWORD`: keystore password
   - `PLAY_SIGNING_KEY_ALIAS`: `lidox-play-upload`
   - `PLAY_SIGNING_KEY_PASSWORD`: key password
3. Run the **Build Play AAB** workflow (`.github/workflows/build-play.yml`) and download **`LiquidGlass-play-release.aab`** from workflow artifacts.
4. Enroll in **Play App Signing** when creating the release in Google Play Console.

> **Version Bump Tip:** For future Play-only updates, bump `versionCode` inside `productFlavors.play` (or bump both `versionCode` and `versionName` only when also shipping a new `direct` GitHub release).

---

## 2. Privacy Policy URL

- **Play Console -> App content -> Privacy policy:**
  - Use `https://lidox-hub-download-c7eqx6.freebuff.site/privacy.html` (deploy `site/` first so `/privacy.html` is live on that domain) or your hosted copy of `PRIVACY.md`.
- **In-app link:** `Settings -> Privacy Policy` and the Accessibility Disclosure dialog both display the policy and open the URL.

---

## 3. AccessibilityService API Declaration (Mandatory)

`DepthCaptureService` ("Lidox Dynamic Bar helper") has `canRetrieveWindowContent="false"` and `canTakeScreenshot="false"` in the `play` build and shows `AccessibilityDisclosureActivity` before opening Android Settings.

In **Play Console -> App content -> Sensitive permissions and APIs -> Accessibility API**:

- **Is your app an accessibility tool?**: **No** (unless positioning exclusively as an assistive tool — choose the accurate option describing your core assistive/status-bar navigation utility; explain clearly why `SYSTEM_ALERT_WINDOW` alone cannot sit above the status bar or detect foreground package changes without reading content).
- **Suggested Justification / Use Case:**
  > Lidox Hub provides a customizable Dynamic Bar and top-edge Quick Panel overlay above the system status bar. Android restricts standard `SYSTEM_ALERT_WINDOW` overlays from intercepting touches above the status bar and does not expose lightweight foreground-app switching events without invasive Usage Stats permission.
  >
  > Our optional Accessibility Service (`DepthCaptureService`) uses `TYPE_ACCESSIBILITY_OVERLAY` solely to keep the Dynamic Bar and top-edge gesture handles interactive above the status bar, reads `TYPE_WINDOW_STATE_CHANGED` package names (with `canRetrieveWindowContent="false"` and `canTakeScreenshot="false"`) so users can auto-hide the bar in fullscreen apps/games or trigger assistant/biometric animations, and runs user-initiated `GLOBAL_ACTION_QUICK_SETTINGS`, `GLOBAL_ACTION_POWER_DIALOG`, or `GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE` actions. It never reads screen text/content, never captures screenshots, and never transmits data off-device.
- **Demo Video (Required by Google Play):**
  Record a short (< 60s) screen recording on a test phone showing:
  1. Opening Lidox Hub -> tapping **Turn on** for the Accessibility helper.
  2. The **in-app Prominent Disclosure screen** (`Accessibility Service Disclosure`) appearing clearly before Settings opens.
  3. Tapping **Agree & Continue** -> enabling **Lidox Dynamic Bar helper** in Android Accessibility Settings.
  4. Demonstrating tapping the Dynamic Bar above the status bar and swiping from the top corner to open Control/Notification Centre.
  Upload the unlisted video to YouTube and paste its link into the Play Console form.

---

## 4. Foreground Service (`specialUse`) Declaration

- **Foreground service type:** `specialUse` (`IslandService`)
- **Play Console -> App content -> Foreground service permissions:**
  - **Use case:** Persistent user-enabled status-bar overlay (`Dynamic Bar`) that stays live across apps to show ongoing media controls, calls, timers, charging status, and notifications with an ongoing low-importance status notification.
  - Include the video clip showing the persistent Dynamic Bar overlay and its notification.

---

## 5. Data Safety Form

- **Does your app collect or share any of the required user data types?**: **Yes** (only if you count Weather's optional approximate location lookup sent to Open-Meteo) — or clarify accurately:
  - **Approximate Location** (collected: Yes *only optionally* / ephemerally processed by Open-Meteo `api.open-meteo.com` when the user enables Weather; coordinates rounded to 2 decimal places / ~1 km; encrypted in transit over HTTPS; **Not stored**, **Not shared** with third parties for ads/analytics, **User-optional**).
  - **All other data types (Messages, Installed Apps, Contacts, Photos, Audio, Device IDs, Crash logs):** **Not collected** and **Not shared** (processed strictly locally on-device; notification history and wallpapers are excluded from Android backups).
- **Account deletion / Data deletion:** No account creation required; users can clear local data anytime via app storage or uninstall.

---

## 6. Store Listing & Intellectual Property

- **App Title:** `Lidox Hub` (do NOT put `"iPhone"`, `"iOS"`, `"Dynamic Island for iPhone"`, `"Face ID"`, or `"Siri"` in the Play Store title, short description, full description, or screenshots).
- **Recommended framing:** *"Dynamic Bar, Glass Control Panel, Custom Lock Screen & Launcher for Android"* + add in the footer of the Play Store full description:
  > *Lidox Hub is an independent Android customization app and is not affiliated with or endorsed by Apple Inc. or Google LLC.*
- **Ads declaration:** Select **No, my app does not contain ads**.
- **Target audience & content rating:** Complete the IARC questionnaire (no user-generated public content; standard rating).
