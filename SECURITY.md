# Security policy

## Reporting a vulnerability

Please **do not** open a public issue for a security problem. Use GitHub's
private reporting instead:

1. Open the [Security tab](https://github.com/crazycapturec-a11y/dynamic-bar-/security)
   of this repository.
2. Choose **Report a vulnerability**.
3. Describe the problem, the version (`Settings → About` shows it), the Android
   version and, if you can, the steps to reproduce.

You will get an answer as soon as possible; if the report is valid, the fix goes
out in the next release and you are credited in `CHANGELOG.md` unless you ask
not to be.

## Supported versions

Only the newest release gets fixes. The app updates itself from Releases, so
being on the latest version is the expected state.

## What is in scope

- Anything that lets another app on the phone read notification text, history,
  the clipboard, the wallpaper copies, the last location, or the helper log.
- Anything that makes the in-app updater install an APK that is not this app's
  own signed build (the checks live in `update/AppUpdater.kt`).
- Anything that lets a web page, an intent or a broadcast reach an activity or
  service it should not (`MainActivity`, `HomeActivity` and the two
  accessibility services are the exported components).
- Bypassing the lock screen's rules about secret or private notifications
  (`lockscreen/LockPrivacy.kt`).

## Known and accepted limitations

- **The release key is public.** It is committed on purpose so that every build
  installs over the previous one without setup. Anyone can therefore sign an APK
  that Android accepts as an update *if they get the user to install it
  manually*. The in-app updater defends against this (checked hosts, checked
  signature), and the README says to install only from this repository's
  Releases page. Moving to a private key is documented in `README.md → Signing`.
- **Accessibility helpers can see what Android lets them see.** Both services are
  declared with the minimum they need (`canRetrieveWindowContent="false"` for the
  depth helper; `packageNames="com.android.systemui"` for the switches helper).
  Users who do not want that can leave both off; the app degrades by design.
- **WRITE_SECURE_SETTINGS** is granted over adb on purpose, and it is the app's
  own helpers, plus the user's other helpers copied across untouched, that it
  writes in `Settings.Secure`.

## Good to know for researchers

- The app has exactly two outbound hosts: `api.github.com` and
  `api.open-meteo.com`. Weather coordinates are rounded to two decimals.
- Notification history, held summaries, wallpapers, the last location and crash
  notes are excluded from cloud backup and device transfer.
- Release builds are minified; line numbers in a stack trace will not match the
  source. Use a debug build when reproducing.
