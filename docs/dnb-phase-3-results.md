# DnB Phase 3 — Bass foundation

Slice C is implemented for Neuro DnB. Listening approval remains open.

## Changes

- The Sub track uses a centered sine. Mid bass and Growl answer use independent synthesized stereo voices with band-limited oscillators, a two-stage high-pass, and a moving low-pass.
- Tracks → Sound → Mid bass · Synth exposes character and movement. Advanced bass movement controls include detune, high-pass frequency, tempo sync, and a choice of beat divisions or free rate. Width and cutoff remain in the track sound controls.
- The Phase 2 phrase planner remains in charge of note timing. Evolution preserves the selected bass design when changing sounds.
- The old stereo growl is a short, heavily modulated FX recording with an approximate root. Its WAV checksum and stereo format were valid. It is excluded from pitched sound selection and remains loadable for saved presets.

## Offline verification

Three full Neuro cycles were rendered at 44.1 kHz with seeds 101, 202 and 303. The offline renderer does not capture device latency or live transitions.

| Seed | Mix LUFS | Peak dBFS | Correlation | Mono fold change | Clipped samples |
|---|---:|---:|---:|---:|---:|
| 101 | -13.80 | -1.00 | 0.9973 | -0.01 dB | 0 |
| 202 | -13.86 | -1.00 | 0.9972 | -0.01 dB | 0 |
| 303 | -13.78 | -1.00 | 0.9973 | -0.01 dB | 0 |

Isolated D2 sub is identical in both channels. The moving mid has a side-to-mid ratio of -7.66 dB and about -29 dB of its spectral energy below 80 Hz. The full mix remains strongly correlated, so perceived width needs listening review.

The static, zero-detune reference has non-harmonic residuals of -43.4, -42.9 and -36.5 dB at MIDI 62, 74 and 86. These are diagnostic estimates including window leakage, not direct alias measurements. The diagnostics also record peak, RMS, maximum adjacent-sample step and host render time across pitches and movement settings. Host timing does not establish phone CPU or underrun behavior.

Run the diagnostics with Java 17, the Android SDK and NumPy.

```sh
export BASS_FOUNDATION_DIR=/tmp/elliptic-bass-diagnostics
./gradlew :shared:testDebugUnitTest --tests 'elliptic.BassFoundationExportTest' --rerun
python3 tools/analyze_bass_foundation.py "$BASS_FOUNDATION_DIR"
unset BASS_FOUNDATION_DIR
```

Android unit tests, release assembly, iOS simulator tests and the iOS simulator app build passed.

## Listening review

Select Neuro DnB and turn off factory seed randomization. Listen through full cycles for seeds 101, 202 and 303 on headphones and the phone speaker. Check that the sub stays centered, mid-bass answers are distinct, note attacks are clean, and movement avoids laser-like sweeps. Compare with the Sub or Mid bass track temporarily muted. Try the character and movement controls, then restore the preset.

Record any weak bass notes, clicks, excessive movement or playback dropouts before signing off. Physical-device profiling and listening approval remain open.
