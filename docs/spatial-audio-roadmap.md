# Spatial audio and mix roadmap

Work through these stages in order. Each stage should ship with automated tests and a headphone listening check before starting the next. This is a design roadmap; the features below are not yet implemented.

## Current signal path

- Android AudioTrack and iOS AVAudioEngine already receive stereo PCM.
- `decodeWave` in `Renderer.kt` averages sample channels to mono. Synth voices produce a mono signal and use equal-power pan.
- `LayerEffects` provides cross-feedback delay and stereo comb reverb with a mono reverb send. It has limited spatial controls.
- The drum bus has tone filtering and optional per-part effects. There is no dedicated kick-to-bass ducking or drum bus compressor.
- The output uses per-channel tanh saturation. There is no linked look-ahead limiter or loudness/correlation meter.

These findings come from code inspection. The sound of the app has not yet been measured against a commercial reference.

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
