# Repository workflow

For sound sourcing, the owner has signed in to Freesound in Chrome. See
`docs/sound-library-policy.md` for use and licensing checks.

## Changes and commits

- Inspect `git status` before editing and before committing. Preserve unrelated
  working-tree changes and stage only files or hunks belonging to the task.
- Run `./gradlew :shared:testDebugUnitTest :androidApp:assembleRelease` for
  application changes. Run the iOS simulator tests and build on macOS when
  shared code or iOS behavior changes.
- By default, commit completed changes, push to `main` and publish a release
  after each task unless the user explicitly requests otherwise. Never
  force-push or include unrelated edits.
- Keep `.codex-attachments/`, local build outputs, and signing material out of Git.

## Versions and releases

- Bump the patch version for each published change unless a larger bump is
  appropriate. Update Android `versionName` and increment `versionCode` in
  `androidApp/build.gradle.kts`. Match `CFBundleShortVersionString` in
  `iosApp/Info.plist`.
- A push to `main` triggers the Android release workflow. It publishes one
  universal APK named `EllipticTunes-vVERSION.apk`, a checksum, and a GitHub
  release tagged `vVERSION`. Avoid `[skip release]` for requested releases.
- Use the persistent signing key supplied by the GitHub Actions secrets
  `ANDROID_KEYSTORE_BASE64` and `ANDROID_KEYSTORE_PASSWORD`. Never generate a
  replacement key for routine releases, print secrets, or commit keystores.
  Android updates require the same signing certificate and a higher version code.
- After pushing, verify the remote commit and the release workflow result.
  Confirm the release contains the versioned APK and checksum. Report any
  failures or pending publication accurately.

## UI control hierarchy

- Indent controls that depend on a parent setting using the existing `SubControls`
  component and its connecting guide. Nest it again for further dependencies.
- Show dependent controls only when their parent mode makes them relevant.
  Keep independent controls aligned at the parent level.
- Use explicit choice labels and a short explanation when a selection changes
  behavior. For section participation, distinguish following the arrangement,
  forcing playback and muting. Keep the selected state visible.
- Apply this convention to new and revised Playground controls, including
  advanced controls when expanded.

## App Store submission sound review

Before submitting to either app store, review every sound in
`docs/imported-soundfont-credits.json` marked `reviewBeforeAppStore`. Verify
the original recording's ownership and redistribution license, record evidence
and required attribution, and replace or remove sounds that cannot be cleared.
This review includes downloadable GitHub packs and bundled resources.
