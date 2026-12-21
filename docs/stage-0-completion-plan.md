# Complete Stage 0

Close the gaps in [the spatial audio roadmap](spatial-audio-roadmap.md) before starting stereo work in Stage 1. The outcome is a reliable track foundation for richer arrangements on mobile.

## In scope

- Complete role routing and shared effect returns.
- Add explicit transitions for track participation, including drums.
- Support independently controlled drum parts from a shared groove.
- Complete track evolution permissions and automatic participation behavior.
- Version preset migration and verify compatibility.
- Upgrade Liquid DnB with separate sub, mid bass, atmosphere and drum parts.
- Verify audio continuity, persistence and mobile resource limits.

## Routing

**Role buses and shared sends.** Tracks route automatically to their role bus. The proposed shared effects are reverb and delay with per-track send levels. Keep routing controls under the existing Playground hierarchy.

## Drum tracks

**Shared groove with selectable parts.** Kick, snare, hats and percussion inherit shared groove timing. Each part can have its own sound settings, effects and participation.

## Transitions

**Musical fades by role.** Drums and bass use short ramps to preserve punch. Sustained harmony and atmosphere fade over longer musical intervals.

## Evolution

**Role defaults with track overrides.** Tracks inherit the permissions of their role and can override individual parameters. Keep the existing rule that inactive values require explicit permission.

## Preset migration

**Automatically adopt new routing.** Migrate existing presets to role buses and shared sends with updated mix defaults. Document the sound changes and verify factory and user presets load.

## Liquid DnB

**Upgrade Liquid DnB.** Expand the existing factory preset with separate sub, mid bass, atmosphere and drum parts. Keep the sub and core break recognizable through drops and breakdowns.

## Original findings

Before implementation, the renderer routed track effects directly to the output. Drum grooves produce whole kits, while drum part controls operate globally. Saved settings still use version 1 with a lazy adapter for legacy tracks. Existing tests cover initial events and finite output, with device listening and long playback still outstanding.

## Proposed technical design

A track feeds its role bus and can send a portion of its signal to shared reverb and delay. Role buses feed the master output. Use bounded routing without feedback paths. Keep per-track effects available and apply sends after track gain and pan.

Generate the groove once per phrase and distribute events by part so timing and variations stay coordinated. Schedule gain ramps on the beat clock when section participation changes. Preserve effect tails within the resource budget and avoid interrupting core drums and sub during ordinary transitions.

Role permissions supply defaults for track evolution. Resolve individual overrides before planning changes. Limit simultaneous changes and keep manual On, Off and section overrides authoritative.

Version the saved model and migrate factory and user presets to the new routing with updated mix defaults. Keep a reader for older settings and imported presets. Validate IDs, routing and permissions on load.

## Verification

- Compare groove timing across separated drum tracks and confirm each part can be muted without affecting others.
- Render section transitions and check gain ramps, tail decay, silence, clipping and reproducibility.
- Test routing and send isolation with known signals, including resource exhaustion and rapid track removal.
- Test old and new preset files, round trips, missing fields and invalid references.
- Run Android and iOS tests and builds. Measure CPU and memory during extended playback and listen on a physical phone with headphones.

## Implementation steps

1. **Version the track model.** Add drum part selection, role routing and sends, and inherited evolution rules with track overrides. Migrate version 1 settings and imported presets to the new version once, applying documented mix defaults. Verify old fixtures, new round trips and repeat loading without repeated changes.
2. **Build role routing and shared returns.** Route each track through its role bus and shared reverb and delay sends. Bound buses and tails, and define how to handle exhausted resources. Verify routing with known signals, independent send levels and no feedback loops.
3. **Separate drum parts.** Generate each groove once and distribute its events to selected parts. Retain the timing and variation of the shared groove. Verify that muting a hat leaves kick and snare events unchanged.
4. **Schedule track transitions.** Ramp track gain at section boundaries using role defaults, including drum tracks. Fade removed tracks and retire tails safely. Verify rendered envelopes, transient clarity, bounded tails and rapid edits.
5. **Complete evolution and Playground controls.** Resolve role defaults and track overrides before planning changes. Respect manual participation, fixed settings and inactive values. Show routing and overrides under their parent controls. Verify deterministic multi cycle playback and settings persistence.
6. **Upgrade Liquid DnB.** Configure separate sub, mid bass, atmosphere and drum tracks. Verify the drop retains the core groove and the breakdown changes gradually.
7. **Validate the foundation.** Run Android and iOS tests and builds. Stress track and effect limits, inspect CPU and memory during extended playback, and listen on a physical phone with headphones before starting Stage 1.

## Completion criteria

Stage 0 is complete when the automated checks pass, the upgraded preset demonstrates the intended transitions, and the mobile listening and performance checks have recorded results. Record any device checks that remain outstanding.

## Implementation and verification

Version 0.7.30 adds role bus gains and shared reverb and delay returns under
Playground → Tracks. Each track has post-instrument sends. Role defaults and
individual evolution overrides are available in the track editor, with track
overrides taking precedence. Section changes use shorter ramps for drums and
bass and longer ramps for sustained parts.

Version 1 settings and preset files adopt the shared mix defaults on migration.
Existing tracks retain their IDs and settings. Melody receives a small delay
send, melody and harmony receive reverb sends, and drums receive a small room
send. Bass stays dry. Version 2 files preserve explicitly configured sends.

The renderer allows 16 current tracks and up to 32 routing nodes during
replacement. It allocates up to 16 per-track effect processors. If that budget
is exhausted, additional tracks remain dry until a processor becomes available.
Removed nodes and disabled processors are retired after up to eight seconds.
Shared returns remain independent of track lifetime.

Liquid DnB now has separate sub, mid bass, atmosphere, kick, snare, hats and
percussion tracks. The drum tracks share groove timing. The mid bass doubles
the sub an octave higher.

Android unit tests and release assembly, iOS simulator tests, and the Xcode
simulator build passed. Automated coverage includes shared drum timing,
permission precedence, serialization, wet returns, role fade durations and
track removal. The user has since reported verifying the remaining changes on device. Quantitative
physical-device CPU and memory measurements have not been provided.

## Stage 0 audit

The implementation covers dynamic roles and tracks, grouped Player lanes,
Playground editing, shared groove drum parts, role buses and sends, role-based
section fades, inherited evolution rules and overrides, versioned migration,
and the expanded factory arrangements.

The user reported completing the remaining device verification. Automated
regressions cover old/new preset imports, track limits and invalid references,
role bus send isolation, sustained-note muting, rapid track replacement,
effect evolution and inactive-value opt-in. Android and iOS simulator tests
and builds passed.

Stage 0 is ready for Stage 1. Quantitative CPU and memory profiling on a
physical device remains unrecorded and should be captured during subsequent
audio performance work.
