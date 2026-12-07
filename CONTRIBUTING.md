# Contributing

Thanks for taking a look. This is a single-maintainer project distributed as an
APK through GitHub Releases, so a few things differ from a Play Store app.

## Getting set up

```bash
# JDK 17 and Android SDK 35 are required.
./gradlew testDebugUnitTest      # JVM unit tests, no device
./gradlew lintDebug              # Android lint (abortOnError is on)
./gradlew assembleDebug          # installable debug APK
./gradlew assembleRelease        # what CI publishes (R8 on)
```

The APK is signed with the key in `signing/`, so a local release build installs
over a published one.

## What a good pull request looks like

- **One thing per PR.** The changelog is the release notes, so a mixed PR makes
  for a bad release note.
- **Pure logic gets a unit test.** Anything that can be expressed as a function
  of its inputs — priority order, filtering, layout maths, parsing, version
  comparison — belongs in a `companion object`/`object` with a test under
  `app/src/test`. Most of the app's decisions already live that way; follow the
  neighbours.
- **No new permission without three things:** the manifest comment saying why,
  a row in the README's permission table, and a fallback when the user says no.
- **Nothing private in logs.** Notification text, tokens and locations must not
  reach `Log.*` or the helper report.
- **Exclude new private data from backups.** If you store message text, a
  location or an image, add it to both `res/xml/backup_rules.xml` and
  `res/xml/data_extraction_rules.xml`.
- **Enums that are persisted must keep their names.** `app/proguard-rules.pro`
  keeps enum members for that reason; do not "optimise" it away.

## Release checklist

1. Bump `versionCode` **and** `versionName` in `app/build.gradle.kts`.
2. Add a `## <versionName>` section at the top of `CHANGELOG.md`, written for
   users: what changed, in plain language. It becomes the GitHub release notes
   word for word, and the app's update banner shows the first few lines.
3. Push to `main` (or merge the PR). CI runs tests, lint and a release build,
   then publishes `LiquidGlass.apk` to `v<versionName>`.
   - The publish job **fails** if `v<versionName>` already points at a different
     commit, so a forgotten bump cannot silently replace an APK phones already
     run. Override deliberately with the repository variable
     `ALLOW_RELEASE_OVERWRITE=true`.
4. Pull requests from this repository also publish `v<versionName>-test-pr<N>`
   as a prerelease for device testing. Bump the version in the PR if you want a
   distinct test APK from the previous one.

## Code style

- Kotlin official style, 4-space indent, 120-column soft limit.
- Prefer small composables and one job per file; several files are still very
  large (`IslandUi.kt`, `ControlCenter.kt`, `HomeScreen.kt`, `Settings.kt`) and
  splitting them is welcome as its own PR.
- Comments explain *why* (a workaround, a device quirk), not *what*.
- Compose state: prefer `collectAsStateWithLifecycle()` inside activities, and
  keep `collectAsState()` for the overlay windows (they have no lifecycle).

## Testing on a device

The overlay, the helpers and the lock screen cannot be tested on the JVM. Before
a release, on a real phone:

1. Island: tap to open, tap outside to close, notification preview, music card,
   charging card, timer.
2. Helpers off **and** on (the window type changes between the two).
3. Lock screen: secret and private notifications, unlock via PIN/fingerprint.
4. StandBy: plug in while locked, pull the cable.
5. Settings → Software Update: the banner appears for a newer release.

`Settings → Control Centre → Helper report → Copy` collects what those steps
actually did, which is the most useful thing to attach to a bug report.

## Licence

Contributions are accepted under the [MIT licence](LICENSE).
