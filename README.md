# Elliptic Tunes

An offline-first generative instrumental player and live music theory playground for Android and iOS. Built with Kotlin Multiplatform and Compose Multiplatform.

## Current development phase

Development and device testing currently target Android only. GitHub Actions runs Android builds and shared tests on Linux. iOS simulator tests and builds are disabled in CI until a later iOS testing phase. The iOS source and manual build instructions remain available.

## Features

- Continuous seeded composition with selectable keys, scales, chord progressions, meter, rhythm, melody contours and phrase structure.
- Independent melody, bass and accompaniment voices with synth and sampled instruments.
- Live controls, local presets, instrument previews and a melody roll.
- Independent echo and room reverb for melody, bass and harmony, with live mix, delay time, feedback and room size controls.
- Deep House preset with seventh chords, syncopated stabs, offbeat bass and synthesized drums. The drum groove, bass pattern and accompaniment texture are independently configurable.
- Japanese Lo-Fi Hip-Hop preset with koto melodies, electric piano, warm bass, synthesized swung drums and occasional shakuhachi responses.
- Ninth chords, electric piano and warm bass synthesis, independent drum ambience, and adjustable master warmth, noise and flutter.
- Meter-aware rhythm planning with independent note and rest lengths, beat accents, density, syncopation and optional melody ties across bars within phrases. Metered bass and accompaniment modes have separate rhythm settings.
- Android media session and foreground playback service, and iOS background audio and remote controls.

## Build

Install JDK 17 and Android SDK 36. From the repository root:

```sh
./gradlew :shared:testDebugUnitTest :androidApp:assembleDebug
```

Install Xcode on macOS to build iOS. Open `iosApp/EllipticTunes.xcodeproj`, select the EllipticTunes scheme and an iOS simulator. The build phase invokes Gradle to build the shared framework. Set your signing team for a physical device.

```sh
./gradlew :shared:iosSimulatorArm64Test
xcodebuild -project iosApp/EllipticTunes.xcodeproj -scheme EllipticTunes -sdk iphonesimulator CODE_SIGNING_ALLOWED=NO build
```

## Design

The [spatial audio and mix roadmap](docs/spatial-audio-roadmap.md) tracks the staged audio-engine upgrades.

The shared module contains the theory model, deterministic composition engine, PCM renderer, playback controller and Compose UI. Android streams PCM through AudioTrack. The iOS host streams the same PCM through AVAudioEngine.

Musical time uses 960 ticks per quarter note. Playground edits replace upcoming notes on the next render block, with a short crossfade for sounding voices. Slider edits are coalesced to at most 20 updates per second. Volume is smoothed immediately. Playback maintains a bounded lookahead. Stop resets the composition position.

The bundled piano, marimba and bowed psaltery recordings come from the CC0 [Versilian Community Sample Library](https://versilian-studios.com/vcsl/). See `SAMPLE_LICENSES.json` for sources, modifications and checksums.

## Verification

CI runs shared tests and builds the Android app. Android device testing should additionally cover audio focus, interruptions, headphone removal, lock-screen controls and extended listening. iOS verification will resume in the iOS testing phase.

## Release builds

Android release-mode outputs can be built with

```sh
./gradlew :androidApp:assembleRelease
./gradlew :androidApp:bundleRelease
```

Local outputs are unsigned until configured with a release keystore. GitHub releases use the persistent Android release key stored in Actions secrets.

For a future iOS release, use Xcode with the generic iOS destination. Configure an Apple development team and provisioning profile, then archive and export in Xcode for device or App Store distribution. CI currently publishes Android releases only.

Additional sampled GM patches include electric piano, koto, shamisen, shakuhachi,
taiko, cello, flute, harp and vibraphone. See [CREDITS.md](CREDITS.md) for attribution.
Hirajoshi, In Sen and Yo are equal-tempered scale presets. Koto Dawn and Bamboo Night
provide starting configurations inspired by these sounds.

## Android releases

Pushes to `main` publish a versioned GitHub release with a universal APK named
`EllipticTunes-vVERSION.apk` and a checksum. Bump the version before each release.
The workflow uses `ANDROID_KEYSTORE_BASE64` and `ANDROID_KEYSTORE_PASSWORD`
with the `elliptic-release` alias. Keep a secure backup of the keystore and
password. The local encrypted keystore is in the ignored `.signing` directory
and its password is in macOS Keychain under `elliptic-tunes-android-signing`.
Older APKs signed with temporary keys need one uninstall before switching.

## App updates

The app checks the project's latest stable GitHub release on launch. An available
update appears at the top of the app. You can also use **Playlist → ⋮ → Check for
updates**.

On Android, **Get update** downloads the release APK and checks its SHA-256,
package name, version code and signing certificate before opening the system
installer. Android may ask you to allow installs from Elliptic Tunes. Installation
requires your confirmation. Builds signed with a different key cannot update
in place.

On iOS, **Get update** opens the GitHub release page. iOS installation requires
an Apple-supported distribution channel.

The app icon source and macOS generation script live in `tools/icon/`.
