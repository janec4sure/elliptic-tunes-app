# DnB Phase 4 — Bass articulation

## Goal

Extend the Phase 3 bass foundation with reusable mid-bass articulations for
Neuro, stabs, foghorn, jump-up and rollers. Keep the sub clean and centered.
Phase 4 corresponds to Slice D of the [DnB strategy](dnb-production-strategy.md).
Full style packs remain in Slice H.

## Evidence

- [Phase 3 results](dnb-phase-3-results.md) describe the existing band-limited
  oscillators, moving filters, independent sub and mid voices, and diagnostics.
- The [DnB Academy bass guide](https://app.dnbacademy.net/learn/drum-and-bass-bass-guide)
  describes FM, filtering and distortion on the mid bass, with a separate sub.
  The guide also distinguishes repeated rollers from hook driven jump-up.
- The current bass design has character, movement, detune and filter controls.
  FM and drive need explicit controls and sound selection support.

## Proposed approach

- Add bounded FM and drive to the mid voice with neutral defaults for existing
  sounds. Smooth live changes and keep the sub independent.
- Create reusable articulations with matched levels and meaningful attack,
  movement and tone differences. Preserve track mix settings on selection.
- Expose simple patch selection and dependent advanced controls in Playground.
  Allow automatic articulation changes during bass calls and answers, with
  manual selection, locks and Evolution permissions taking precedence. Preserve
  settings through saves and Evolution.
- Check deterministic renders, aliasing, peaks, mono fold, clicks, transitions
  and mobile cost. Compare at matched loudness and listen on headphones and phone.

## Decisions

- Curate all five families, starting with Neuro. Provide reusable patches for
  stabs, foghorn, jump-up and rollers as well. Full style packs remain in Slice H.
- Allow automatic articulation changes during playback, with manual selection,
  locks and Evolution permissions taking precedence.
- Switch patches at phrase boundaries. Keep modulation within a phrase for
  movement, and smooth sound transitions.
- Restrict automatic selection to the chosen bass family by default. Allow
  users to opt additional families in.
- Enhance all built-in DnB presets with suitable articulations and automatic
  selection. Preserve manual locks and explicit permissions.

## Delivery and verification

1. Extend the bass design with bounded FM and drive. Keep neutral defaults for
   older sounds, the sub independent, and changes smooth. Test finite output,
   peaks, clicks, aliasing and mono fold across notes and sample rates.
2. Build and level-match patches for Neuro, stabs, foghorn, jump-up and rollers,
   prioritizing Neuro. Compare isolated and mixed renders and listen for distinct
   attacks and movement without destabilizing the low end.
3. Connect deterministic phrase-boundary selection to track sound permissions.
   Default to the selected family, allow extra families, respect locks, and
   preserve mix settings. Test repeatability, opt-outs and transitions.
4. Expose patch choice and dependent advanced controls in Playground, and
   persist them. Enhance all built-in DnB presets with suitable choices. Test
   save/load, preset selection and manual edits.
5. Run Android and iOS tests and builds, compare matched loudness across
   several seeds, and review full cycles on headphones and a phone. Record
   device performance and listening findings separately from offline results.

## Open questions

None currently recorded.

## Deferred

- Revamp Evolution soon. The current experience is falling short of its
  original intent. Review its goals, behavior and controls in a separate plan.
  Phase 4 should keep articulation selection compatible with that work.

## Status

Implemented. See the [Phase 4 results](dnb-phase-4-results.md) for verification
and outstanding listening review.
