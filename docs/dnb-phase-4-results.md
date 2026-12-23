# DnB Phase 4 — Bass articulation results

Phase 4 adds ten synthesized mid-bass patches in five families. The clean sub
remains independent. Factory DnB tracks with a separate mid layer use a suitable
patch; existing saved instruments retain neutral FM and drive defaults.

In Playground → Tracks → Sound, select a mid-bass articulation. Advanced bass
controls expose FM depth and drive. Additional families can be allowed under
the articulation controls. Track Evolution permissions can lock articulation
changes. With Evolution enabled, eligible tracks may change at phrase
boundaries, with at most one articulation change per phrase.

## Verification

Tests cover patch persistence, mix preservation, family restrictions, locks,
repeatability, phrase scheduling, bounded output at several pitches and sample
rates, and patch attack levels. Trim values were calibrated against the first
46 ms at MIDI 43. Slow attacks remain deliberately softer.

The optional [export test](../shared/src/androidUnitTest/kotlin/elliptic/BassArticulationExportTest.kt)
rendered 80 isolated examples at 44.1 kHz across MIDI 28, 43, 62 and 86.
The highest raw peak was 0.0622 and the largest adjacent sample step was
0.0197. Static reference non-harmonic residuals ranged from -67.25 to
-33.92 dB. These values include FFT window leakage and serve as a diagnostic
proxy for aliasing. Phone performance requires device measurements.

Run the export with Java 17, the Android SDK and NumPy.

```sh
export BASS_ARTICULATION_DIR=/tmp/elliptic-phase4-audio
./gradlew :shared:testDebugUnitTest --tests 'elliptic.BassArticulationExportTest' --rerun
python3 tools/analyze_bass_foundation.py "$BASS_ARTICULATION_DIR"
unset BASS_ARTICULATION_DIR
```

## Listening review

In Neuro DnB, compare Neuro vowel and Neuro metal at similar volume. Check
that the sub remains steady and phrase changes sound musical. Try a short
stab, a foghorn, a jump patch and a roller on a mid-bass track. Check attacks,
sustains and transitions on headphones and the phone speaker. Lock the track
and confirm it stays fixed, then allow another family and confirm it can
appear. Record clicks, harshness, weak low notes or dropouts.

Physical-device listening and profiling remain open. A broader Evolution
revamp is recorded as a separate upcoming task.
