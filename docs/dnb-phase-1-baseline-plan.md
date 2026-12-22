# DnB Phase 1 baseline

Offline export and analysis are implemented. See the
[measured baseline](dnb-phase-1-results.md). Phone listening approval is pending.

Establish reproducible listening and measurement baselines for Neuro and Liquid before changing the DnB planner. This plan covers Slice A of the [production strategy](dnb-production-strategy.md).

## Scope

- Record existing presets, seeds, settings and complete arrangement cycles for Neuro and Liquid comparisons.
- Use three fixed seeds per style, for six full cycles, with isolated stems for review.
- Prepare a listening checklist for groove, bass articulation, space and mix translation, using level-matched reference listening.
- Map generation and audio constraints and collect timing, peak, mono fold-down, transient, CPU and memory evidence where available.

## Verification approach

Use reproducible offline measurements and manual phone listening for Phase 1 sign-off. Physical-device profiling can follow later. Label offline timings as host measurements.

Existing `CompositionEngine`, `PcmRenderer`, `SessionMixer` and master meters provide a starting point. A full composition export workflow remains to be scoped. Capture the actual sample banks and pack versions alongside fixed seeds, with seed randomization disabled for comparisons.

## Listening references

- Neuro — Mefjus, *Sientelo*, as selected in chat.
- Liquid — *Return of Forever* by High Contrast is a candidate for comparison. Confirm the recording and listening access before recording it in the review sheet. The reference lookup was unavailable during planning.
- Listen through authorized services. Keep references out of the app and repository audio assets.

## Proposed delivery steps

1. Freeze the current Neuro and Atmospheric Liquid presets, three explicit seeds each, settings, sample pack IDs and checksums. Record the source revision. Verify repeated generation produces identical events.
2. Add a repeatable offline render path using the existing engine, sample bank and mixer. Export full cycles and isolated stems with a manifest. Check duration, timing and sample availability.
3. Measure peaks, loudness, mono fold-down, transients and host render time and memory. Record methods and limitations, including any measures requiring new analysis code. Verify the analysis with known test signals.
4. Prepare a level-matched listening sheet for groove, bass articulation, space and mix translation. Review on headphones and phone speakers, record findings for all six cycles, and identify gaps for the phrase planner.
5. Review the evidence and update the strategy with measured constraints and unresolved issues. Keep physical device profiling as a follow-up.

## Acceptance

- Another run can reproduce the six cycles and identify the exact inputs.
- Measurements and listening notes are recorded, with host performance clearly labeled.
- Phone listening is reviewed by the user before Phase 1 sign-off.

## Running the baseline

From the repository root with Java 17 and the Android SDK configured, choose an
output directory outside the repository. The opt-in Android JVM test uses the
shared generator and mixer with the real sample banks. It does not run during
ordinary tests.

```sh
export DNB_BASELINE_DIR=/tmp/elliptic-dnb-baseline
export DNB_SOURCE_REVISION="$(git rev-parse HEAD)"
./gradlew :shared:testDebugUnitTest --tests 'elliptic.DnbBaselineExportTest' --rerun
python3 tools/analyze_dnb_baseline.py "$DNB_BASELINE_DIR"
python3 tools/test_analyze_dnb_baseline.py
unset DNB_BASELINE_DIR DNB_SOURCE_REVISION
```

Each folder contains a stereo mix, six role stems, a manifest and measured
levels. Stems are rendered independently through the mixer, so they need not
sum to the mastered mix. The manifest records the base configuration, seed,
sample IDs, pack hashes, event hash and host render time. The host heap figure
is the JVM limit, and does not measure peak memory. Use device profiling later
for actual mobile CPU, memory and underruns.

The analyzer reports sample peaks, RMS, channel correlation, mono fold-down
level, crest factor and first-difference energy. The last two are transient
indicators. Audition attacks to assess preservation. The mixer supplies its
gated loudness estimate in the manifest. NumPy is optional for faster analysis.
The offline renderer follows the phrase clock and Evolution scenes. It does
not reproduce live transition fades or device output latency.

## Phone listening sheet

For each style, use seeds 101, 202 and 303 with factory seed randomization
disabled. Listen to the full cycle on headphones and phone speakers. Compare
at similar perceived loudness with the reference and note the following.

| Check | Listen for |
|---|---|
| Groove | Stable backbeat, continuous momentum and useful fills |
| Bass | Clean sub, distinct mid bass and clear kick separation |
| Space | Width without hollow mono sound or blurred attacks |
| Form | Recognizable motifs, transitions and returns |
| Translation | Audible bass character on the phone speaker |

Record the seed, device, output route and observations for each cycle.
Listening approval remains open until the user completes this review.
