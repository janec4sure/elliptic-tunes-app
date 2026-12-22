# Spatial audio and mix roadmap

Work through these stages in order, starting with the track foundation. Each stage should ship with automated tests and a headphone listening check before starting the next. Stage 1 is implemented from v0.7.33 with selectable stereo piano and vibraphone. Broader sample replacement remains in Stage 4. Stage 0 implementation is recorded in [the completion plan](stage-0-completion-plan.md). The user reported device verification complete. Quantitative device profiling remains unrecorded. Stage 2 is implemented in v0.7.35. Stage 3 is implemented in v0.7.39. Stage 4 is planned.

## Current signal path

- Android AudioTrack and iOS AVAudioEngine already receive stereo PCM.
- `decodeWave` in `Renderer.kt` preserves stereo channels. Stereo samples use balance and width. Synth voices support optional spread.
- `LayerEffects` provides cross-feedback delay and stereo comb reverb with a mono reverb send. It has limited spatial controls.
- The drum bus has tone filtering, optional per-part effects and compression. Kick hits trigger bass ducking.
- The mixed output passes through a stereo-linked 5 ms lookahead limiter. A momentary loudness and correlation meter follows the limiter.

These findings come from code inspection. The sound of the app has not yet been measured against a commercial reference.

## 0. Dynamic track foundation

The current Melody, Harmony, Bass and Drums lanes are useful musical roles. Production arrangements often need several independently controlled tracks per role, plus atmosphere and transition effects. Keep the roles as groups and allow a bounded, configurable list of tracks within them.

- Give each track a stable ID, name, role, instrument, generation behavior, gain, pan, effects, evolution permissions and section participation. Support independent motifs and rhythms alongside optional doubling of another track.
- Add Atmosphere and FX roles. Treat audio effects and shared returns as routing resources, separate from generated musical tracks.
- Allow the arranger to activate, retain, fade and restore tracks at phrase or section boundaries. Preserve motifs on return and limit simultaneous changes. Keep sub and kick stable when appropriate.
- Route tracks into role buses and shared effect returns. Make drum parts individually addressable while retaining the drum group.
- Migrate existing presets into tracks with stable IDs and conservative shared mix defaults. Preserve older saved presets and evolution permissions. Version the persisted model and test round trips.
- Bound active tracks, voices, effect instances and transition overlap for mobile devices. Reuse resources, retire tails safely and define graceful behavior when budgets are exhausted.
- In the Player, keep grouped lanes with expandable tracks. In Playground, allow adding, duplicating, removing and editing tracks, including section participation and evolution permissions.

**Done when** existing presets migrate with documented mix changes, a DnB preset can independently introduce mid-bass and atmosphere over a continuous sub and drum groove, and tests cover deterministic generation, track removal during playback, crossfades, persistence and mobile resource limits.

## 1. Stereo foundation

- Preserve mono and stereo WAV channels through decoding, normalization, resampling and loop crossfades. Keep existing mono patches compatible.
- Add optional stereo synth spread using independently panned, detuned oscillators. Preserve a stable center and avoid excessive low-frequency spread.
- Define pan versus balance for stereo sources and add a width control with a predictable mono setting. Keep existing presets sounding unchanged by default.
- Test channel isolation, mono compatibility, loop continuity, deterministic output and real-time CPU/memory limits on both platforms.

**Done when** a stereo test sample retains distinct channels, mono sources remain centered by default, and width changes survive a mono fold-down without unexpected cancellation.

## 2. Spatial effects

- Add stereo chorus/ensemble and configurable stereo or ping-pong delay with smooth parameter changes.
- Extend reverb with early reflections, pre-delay, damping and wet width. Provide shared sends for a coherent room while retaining per-layer controls.
- Bound effect state and preserve tails across scenes and preset changes. Use tempo-synced delay where appropriate.
- Test impulse responses, feedback stability, tail decay and live parameter changes.

**Done when** dry, near and distant sources can be distinguished in headphones and effects remain stable through scene changes.

## 3. Mixing and mastering

- Add adjustable kick-triggered bass ducking with attack, release and depth. Keep the sub centered and allow upper bass texture to spread independently.
- Add drum-bus compression, per-layer EQ and stereo-linked master limiting with bounded latency.
- Add peak, loudness and stereo correlation metering. Measure mono fold-down and test transient preservation and clipping.
- Smooth live controls and account for playback latency when aligning visual position and transitions.

**Done when** kick and bass remain intelligible together, loudness is measurable, and linked limiting preserves stereo balance.

## 4. Musical sound design

- Revise Liquid DnB with a centered kick, snare and sub; subtly spread hats; short snare room; wide chords and atmosphere; and rhythmic lead delay.
- Add mid-bass harmonic layers and transition effects where supported. Keep the groove recognizable through evolution.
- Create comparable mix profiles for other genres. Listen at matched loudness on headphones, speakers and mono output.
- Record listening notes and compare against legally available reference tracks without bundling them.

**Done when** the preset passes a sustained listening session and the spatial choices remain clear across arrangement changes.

## UI and persistence

Introduce a Playground **Mix** section with Space, Width, Punch, Depth and Master controls. Reveal per-layer routing and processing under advanced controls. Keep the Player compact. Store mix profiles with presets using backward-compatible defaults, and let evolution vary enabled controls within configured limits.

## Research

- [iZotope: stereo imaging and mono compatibility](https://www.izotope.com/en/learn/6-tips-for-widening-the-stereo-image-of-a-mix)
- [Sound On Sound: stereo mixing, reflections and low-end placement](https://www.soundonsound.com/techniques/improving-your-stereo-mixing)
- [Universal Audio: stereo width and depth](https://www.uaudio.com/blogs/ua/studio-basics-mixing-stereo)
- [DnB Academy: drum and bass mixdown](https://app.dnbacademy.net/learn/how-to-mix-drum-and-bass)

## Stage 1 verification

Stereo grand piano and stereo vibraphone are available in each track’s sound
selector. In advanced sound shaping, Width folds stereo samples to mono at 0%
and preserves the source at 100%. Pan balances stereo sources. Synth spread is
a separate control and defaults to zero. Synth spread fades in above 80 Hz and
reaches its configured amount at 250 Hz.

Existing presets retain their original instruments and defaults. To audition,
select Stereo grand piano or Stereo vibraphone on a track. See
`SAMPLE_LICENSES.json` and `CREDITS.md` for source and license details.

Automated checks cover stereo decoding, linked normalization, channel
isolation, looping, balance, mono fold down, deterministic spread, live
updates and preset defaults. The user reported successful headphone and
playback checks on the phone.

An optimized iOS simulator stress run rendered 250 ms of audio with 48 spread
Supersaw voices at 44.1 kHz in approximately 20 ms on the development host.
This is a single synthetic run, not a physical device measurement. The
unoptimized simulator run took approximately 396 ms. The renderer uses one
additional oscillator per side for Supersaw and CloudPad spread.

Android JVM and iOS simulator tests and builds passed. Physical device CPU and
memory measurements remain unrecorded and should be captured during Stage 2
performance checks. Stage 1 is ready for Stage 2.

## Stage 2 verification

Playground **Mix** provides Space, Width and Depth controls. Moving one applies
a combination of track sends, width, chorus or room settings. Expand shared
room and delay for early reflections, pre delay, damping, wet width, delay
routing, tempo sync and feedback. Track settings expose chorus and sends.

Factory presets use curated spatial settings. Saved custom presets retain their
sound and explicit Evolution choices. Inherited Evolution settings protect
grooves, bass sound and pan, and tempo by default. Active settings can vary
within their limits. Zero or disabled effects require permission to activate.

Automated checks cover delay routing, room timing and mono width, deterministic
chorus, preset round trips and factory permissions. Android and iOS simulator
builds and tests cover the shared implementation. The user reported successful
listening verification. Physical device CPU and
memory profiling remains a follow-up. Delay time changes now crossfade fixed
read positions to avoid pitch sweeps. Spatial edits release their temporary
playback override when the next newly planned scene begins.

## Deferred physical device profiling

Parked at the user's request. Revisit during Stage 3 performance work or
before declaring mobile performance measured.

- On Android, connect a physical phone with USB debugging and use Android
  Studio's release based profileable build and CPU system trace. Use a debug
  build for Java/Kotlin allocations or a heap dump. Capture process memory
  with `adb shell dumpsys meminfo elliptic.android`.
- On iPhone, select the device in Xcode and use Product → Profile. Record
  Time Profiler and Allocations, with Leaks or Energy Log as needed.
- Record about five minutes each of Liquid DnB, Deep House with wide effects,
  maximum Evolution, repeated preset changes and background playback.
- Note CPU spikes, steady memory and growth, audio dropouts, battery and heat.
  Save traces with device model, OS, app version and scenario. Check audible
  glitches against the trace timestamps.

References: [Android profiling](https://developer.android.com/studio/profile/index.html)
and [Apple profiling](https://developer.apple.com/documentation/xcode/improving-your-app-s-performance).

## Stage 3 verification

Playground **Mix** adds Punch and Master controls. Expand ducking, compression
and EQ for detailed settings. Track editing provides EQ overrides and bass
ducking depth overrides. The Player volume slider displays left and right peaks.
Mix displays peak levels, momentary K-weighted loudness and stereo correlation.

Factory presets have genre-specific dynamics. Evolution can vary duck depth,
drum compression and track EQ within permissions. Master protection stays fixed.
The limiter adds 5 ms of lookahead, and its gain is linked across channels.
Drum makeup gain is manual and defaults to 0 dB.

Automated tests cover linked peak protection, channel balance, EQ, duck envelope,
compression and preset persistence. For listening checks, compare Liquid DnB
with ducking on and off, adjust the drum compressor, and check the stereo
meter and master ceiling. Listen for clean kicks, stable sub bass and preserved
stereo balance. Physical device CPU and memory profiling remains deferred.

### Output-synchronized metering

From v0.7.40, meter snapshots are indexed by output PCM frame and selected
using the device presentation clock and the configured Bluetooth visual delay.
The musical playhead separately accounts for limiter lookahead. Player and Mix
show a −60 to 0 dBFS scale. The stereo peak markers hold for one second and
decay at 12 dB/s.

## Stage 4 verification

Stage 4 adds genre drum blends using bundled CC0 one-shots, clavisynth and
glockenspiel accents, and curated role EQ. Liquid DnB, Deep House and Japanese
Chill Hop are the featured profiles. Other factory presets retain their
individual arrangements and receive sound profiles.

Playground → Sound library manages the Digital Keys and Bells and Mallets
and Organic Colors packs. Bundled sounds work offline. Optional packs use versioned GitHub release
assets or a configurable HTTPS mirror and are verified against bundled hashes.
The app asks before playing a preset requiring a missing pack. Evolution uses
installed sounds only.

Automated checks cover sample decoding, pack integrity, factory offline
availability, mono fold-down, transient timing and clipping. See the
[listening guide](stage-4-listening.md) for reference tracks and device checks.
Listening on physical devices remains to be verified. Quantitative profiling
remains deferred.
