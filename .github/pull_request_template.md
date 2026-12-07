## What this changes

<!-- One or two sentences. This becomes the PR title, and the title becomes the
     squash commit — write it as a changelog line if the change is user-facing. -->

## Checklist

- [ ] `./gradlew testDebugUnitTest` passes (and new pure logic has a test)
- [ ] `./gradlew lintDebug` passes
- [ ] Tried on a device (say which phone and Android version)
- [ ] Tested with the accessibility helpers **on and off**, if the change touches the island, the panels or the lock screen
- [ ] No new permission without a manifest comment, a README row and a fallback
- [ ] New private data (message text, location, images) excluded from both backup rule files
- [ ] `versionCode`/`versionName` bumped and `CHANGELOG.md` written for users, if this is a release

## Screenshots or a screen recording

<!-- For anything visual. Overlay bugs are usually obvious in a still. -->
