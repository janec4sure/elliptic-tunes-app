# DnB Phase 2 results

The phrase planner is enabled for the Neuro factory preset and can be enabled
under Playground → Structure for other presets. It applies to DnB drum and bass
patterns in 4/4. Other patterns and meters keep their existing generation path.
Older saved configurations retain the original behavior until enabled.

## Verification

Android unit tests and release assembly, iOS simulator tests and the simulator
app build passed. Tests cover seed reproducibility, the 16 bar arc, section
boundaries, stable backbeats, independent bass responses, manual participation,
followers, Evolution and saved settings.

The three Neuro cycles were rendered with the [baseline exporter](dnb-phase-1-baseline-plan.md).
The output is local at `/tmp/elliptic-dnb-phase2` on the development machine.
Use `DNB_BASELINE_PRESET="Neuro DnB"` to select Neuro when exporting.

| Seed | Phase 1 LUFS | Phase 2 LUFS | Phase 2 peak dBFS | Phase 2 correlation | Clipped samples |
|---|---:|---:|---:|---:|---:|
| 101 | -13.79 | -13.80 | -1.00 | 0.9992 | 0 |
| 202 | -13.85 | -13.88 | -1.00 | 0.9992 | 0 |
| 303 | -13.79 | -13.79 | -1.01 | 0.9993 | 0 |

Phase 1 values are in the [baseline results](dnb-phase-1-results.md).
The offline renderer omits live transition fades and device latency. Stereo
correlation remains high, so perceived width still needs a listening check.

## Listening review

On the phone, select Neuro DnB and disable factory seed randomization. Try seeds
101, 202 and 303. Listen through a full cycle with the planner on, then off.
Check the snare backbeat, kick and sub alignment, mid bass responses, fills at
phrase endings and transitions into quieter sections. Check headphones and
the phone speaker. Compare at similar loudness.

Listening approval is pending.
