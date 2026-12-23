# DnB Phase 2 phrase planner

The optional DnB phrase planner in Slice B of the
[production strategy](dnb-production-strategy.md). The first profile is Neuro,
with coherent bass calls and answers over a stable backbeat across 4–32 bars.
The implementation is complete. Listening sign-off remains open.

## In scope

- Coordinate drum, sub and mid bass phrasing using a shared phrase plan.
- Preserve deterministic seeds, manual track participation and Evolution permissions.
- Reuse the existing clock, renderer and track editor. Keep new bass synthesis and detailed drum processing for later slices.
- Compare full cycles against the [Phase 1 baseline](dnb-phase-1-results.md).

## Decisions

- Use a driving two-step groove with variations for the first Neuro profile.
- Use a 16 bar main development arc, with smaller changes every 4 bars.
- Enable the planner for Neuro and provide a Playground toggle for other presets.
- Anchor the sub and give the mid bass independent responses in its gaps.

## Design

Store the toggle with the preset and default it off for older saved
configurations. Place it under Structure near the melody engine. Other presets
keep their existing behavior until the user opts in.

The current DnB tables mostly repeat by bar parity. A shared plan would give
drums, sub and mid bass the same phrase positions and leave the existing
harmony, clock and track participation in charge of their respective behavior.

The existing follower copies its source notes, including when the source is
muted. Ordinary followers retain that behavior. Neuro uses a separate mid bass
pattern for independent responses. Other meters retain the existing path.
The arc restarts at section boundaries. The planner applies to DnB drum and
bass patterns when enabled.

### Example phrase

| Bars | Drums | Sub | Mid bass |
|---|---|---|---|
| 1–4 | Two-step backbeat | Establish root and kick anchors | Short responses |
| 5–8 | Same backbeat, small variation | Retain anchors | Vary the response |
| 9–12 | Syncopated kicks | Develop selected pickups | Longer answer |
| 13–16 | Return and a brief end fill | Return to the anchor | Recall the first response |

This is an example of the intended shape. Seeded choices vary the details.
Section boundaries and manual track participation take priority. Preserve
explicit follower relationships when users edit tracks.

## Delivery and verification

1. Add a persisted planner setting and deterministic phrase plan indexed by
   absolute bar. Test 4, 8, 16 and 32 bar positions and seed reproducibility.
2. Connect the plan to eligible DnB drum and bass tracks in the shared
   generator. Keep the backbeat stable, anchor sub notes to selected kicks and
   place independent mid responses in gaps. Preserve track IDs, harmony,
   participation and explicit followers. Keep the existing path for unsupported
   meters and nonparticipating tracks.
3. Enable the planner on the Neuro factory preset. Add the Structure toggle
   with a short explanation of its effect and preserve other preset defaults.
   Verify saving, loading and switching it during playback.
4. Test section boundaries, muted and forced tracks, followers, Evolution,
   repeated seeds and legacy configurations. Check clock alignment and run
   Android and iOS checks.
5. Render the three Neuro baseline seeds again. Compare full cycles and stems
   for groove continuity, responses and fills. Review listening results before
   proceeding to bass synthesis in Phase 3.

To export Neuro alone, set `DNB_BASELINE_PRESET="Neuro DnB"` alongside
`DNB_BASELINE_DIR` in the [baseline instructions](dnb-phase-1-baseline-plan.md).
Unset both variables after the export.

## Acceptance

- Identical settings and seeds generate identical score events.
- Neuro retains a clear backbeat and recognizable 16 bar development.
- Sub and mid bass can trade space while honoring manual track settings.
- The toggle persists and other presets retain their existing behavior until
  enabled. Unsupported meters retain the existing generator.
- Full cycle listening and platform checks pass.
