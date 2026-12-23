# DnB Phase 5 — Drum detail

Neuro DnB enables drum detail by default. Other DnB presets can opt in under
Playground → Tracks → DnB drum detail. Intensity and fill frequency are the
primary controls. Advanced drum timing exposes swing, timing variation and
ghost notes. These settings are saved with the preset.

The planner keeps kicks and main snares on the grid. It adds seeded ghost notes,
varying hat accents and small timing offsets to other hits. Fills occur at
phrase boundaries, with stronger fills before drops and returns. Drum tracks
retain independent participation and mute controls. Velocity also shapes
attack and brightness in the existing kit renderer. No new recordings are
required for this phase.

## Verification

Shared tests cover deterministic output, tight anchors, fills, mutes, defaults
and serialization. Android and iOS checks are run with the standard build
commands. Device listening and CPU profiling remain manual checks.

Three full Neuro cycles were rendered at 44.1 kHz with detail off and on.

| Seed | Off LUFS | On LUFS | On peak dBFS | On correlation | On clipped samples |
|---|---:|---:|---:|---:|---:|
| 101 | -13.81 | -13.80 | -1.00 | 0.9875 | 0 |
| 202 | -13.86 | -13.86 | -1.00 | 0.9895 | 0 |
| 303 | -13.82 | -13.82 | -1.00 | 0.9897 | 0 |

The enabled mixes changed by less than 0.02 dB in integrated loudness.
These measurements do not establish subjective drum quality.

For an offline comparison, export Neuro cycles with the baseline exporter:

```sh
export DNB_BASELINE_PRESET='Neuro DnB' DNB_BASELINE_MIX_ONLY=1
export DNB_BASELINE_DIR=/tmp/dnb-dry DNB_BASELINE_DRUM_DETAIL=off
./gradlew :shared:testDebugUnitTest --tests 'elliptic.DnbBaselineExportTest' --rerun
export DNB_BASELINE_DIR=/tmp/dnb-detail DNB_BASELINE_DRUM_DETAIL=on
./gradlew :shared:testDebugUnitTest --tests 'elliptic.DnbBaselineExportTest' --rerun
unset DNB_BASELINE_PRESET DNB_BASELINE_MIX_ONLY DNB_BASELINE_DIR DNB_BASELINE_DRUM_DETAIL
```

The exporter renders seeds 101, 202 and 303 through a full arrangement cycle.
Compare at matched loudness on headphones and phone speakers. Listen for stable
kick and snare placement, audible but quiet ghost notes, occasional fills
leading into transitions, and no clicks or dropouts. Toggle the detail switch
and individual drum tracks to isolate differences. The export cannot establish
device latency or real-time performance.

Phase 6 break slicing remains separate. A future kit audition can evaluate
whether additional velocity-layer recordings are worthwhile.
