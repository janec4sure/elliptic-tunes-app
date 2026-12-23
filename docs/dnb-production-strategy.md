# Drum & Bass production strategy

## Purpose and status

This is a strategy for improving the quality and range of generated drum and
bass. It defines capabilities, style coverage, dependencies and delivery
boundaries. Each delivery slice needs its own implementation plan and
acceptance review before work begins. The order can change as listening and
performance results come in.

The first reference style is Neuro / techstep. It exercises moving bass,
rhythmic dialogue and detailed mixing early. The long-term goal includes all
the styles below, with individual musical identities and reusable components.

## Research and baseline

The [DnB Academy bass guide](https://app.dnbacademy.net/learn/drum-and-bass-bass-guide)
describes a clean mono sub and a separate mid bass, with detuning, FM,
filter movement and distortion used for different characters. Its audio
examples are useful listening references. The
[drum patterns guide](https://app.dnbacademy.net/learn/drum-and-bass-drum-patterns)
describes stable backbeats, velocity, ghost notes, subtle timing and break
layers. The [mixing guide](https://app.dnbacademy.net/learn/how-to-mix-drum-and-bass)
covers low-end separation, ducking, stereo placement and level matching.
The [subgenre guide](https://app.dnbacademy.net/learn/drum-and-bass-subgenres)
and [EDMProd guide](https://www.edmprod.com/how-to-make-drum-and-bass/)
describe differences in groove, musical mood, structure and production.
Listening comparisons remain a deliverable of the first slice.

The app already has independent tracks, followers, DnB drum and bass patterns,
Reese and Growl voices, phrase melody generation, arrangement sections,
Evolution, stereo effects, EQ, ducking, compression and loudness protection.
The current DnB patterns are largely fixed bar tables. The synth voices provide
limited timbral movement, and octave followers alone cannot express a dialogue
between independently phrased bass voices. The current filter and mix path
needs measurement before deciding which additional processors are necessary.

The [earlier preset delivery plan](liquid-dnb-delivery-plan.md) records the
existing factory work and remaining listening and vocal gaps. Existing presets
are the baseline for comparison.

## Coverage

| Style | Musical target | Main capability to validate |
|---|---|---|
| Neurofunk | Moving, contrasting bass calls and answers over tight drums | Independent bass articulations, FM and filter movement |
| Techstep | Rigid drums, dark detuned bass and industrial space | Controlled distortion, detuning and dry groove |
| Liquid | Warm bass, soulful chords and expressive hooks | Harmonic phrasing, gentle bass and spacious mixing |
| Atmospheric / intelligent | Long harmonic textures over light breaks | Slow automation, airy stereo layers and clean lows |
| Dancefloor | Memorable hooks, builds and large drops | Strong motif returns and purposeful section contrast |
| Jump-up | Playful, bouncy bass riff | Pitch bends, formant movement and rhythmic gaps |
| Rollers | Persistent groove with gradual changes | Long repetition with modulation inside the sound |
| Techy rollers | Rolling groove with metallic motion | Rhythmic filter and notch movement |
| Deep / minimal | Sparse drums and sustained dark bass | Subtle texture, space and low-frequency control |
| Jungle | Chopped, swung breaks and dub bass | Slice sequencing, pitch variation and break timing |
| Drumfunk | Detailed, live-feeling break edits | Ghost velocities, microtiming and varied slices |
| Halftime | Slow-feeling backbeat at DnB tempo | Snare on beat three and transitions between feels |
| Crossbreed | Hard distorted kicks and DnB breaks | Controlled clipping and kick/bass separation |
| Dancehall / ragga | Syncopated bass and MC-led phrasing | Cleared vocal performances and rhythmic placement |

These labels overlap. A style can be a full profile or a variation of a related
profile when it retains its own audible identity. Include the existing Dance
DnB direction in the dancefloor and jump-up listening review.

## Architecture direction

Keep the shared clock, renderer, track editor and general arranger. Introduce
an optional DnB planner that produces score events and bounded sound automation
for the existing playback path. Separate style rules, phrase plans, sound
patches and mix settings so each can be tested independently.

Use deterministic seeds and retain motifs across cycles. Coordinate kick,
sub, mid bass, hooks and transitions through a common phrase plan. Preserve
manual track participation and Evolution permissions. Evolution should make
slow changes within a style, while the planner handles musical phrasing.

Start within the current 16-track limit. Measure voice count, memory and CPU
before increasing it. Keep existing saved presets compatible and retain
replaced factory presets as Legacy. Use the shared beat clock for blends and
tempo ramps.

## Delivery slices

Each slice is a separate planning and review unit. The listed exit evidence
determines readiness for the next dependent slice.

Slice A has an [offline baseline](dnb-phase-1-results.md) and a
[listening review plan](dnb-phase-1-baseline-plan.md). The user approved Phase 1.
Slice B is implemented for Neuro. See the [Phase 2 results](dnb-phase-2-results.md)
for measurements and the remaining listening review.
Slice C is implemented. See the [Phase 3 results](dnb-phase-3-results.md)
for bass diagnostics and the listening checklist.
Slice D is implemented. See the [Phase 4 results](dnb-phase-4-results.md) for
articulation diagnostics and the listening checklist.
Slice E is implemented. See the [Phase 5 results](dnb-phase-5-results.md).
Slice F is implemented. See the [Phase 6 results](dnb-phase-6-results.md) for
break playback and listening verification.

| Slice | Deliverable | Dependency and exit evidence |
|---|---|---|
| A. Baseline | Record current seeds, rendered examples, style references and device measurements. Map audio and generation constraints. | First. Listening checklist and reproducible baselines for Neuro and Liquid. |
| B. Phrase planner | Add the optional DnB planner with a Neuro groove, stable backbeat, bass calls and answers, fills and 4–32 bar development. | A. Deterministic phrases, working mute overrides and coherent full cycles. |
| C. Bass foundation | Separate clean mono sub from mid voices. Add band-limited detuning and smoothed filter and pitch modulation. | B. Compare isolated and combined bass, check aliasing, clicks and mobile cost. |
| D. Bass articulation | Add FM and bounded drive where needed for Neuro, stabs, foghorn, jump-up and rollers. Offer reusable patch controls. | C. Distinct audible articulations at matched levels, with stable low end. |
| E. Drum detail | Add velocity layers, ghost notes, selective swing, microtiming and phrase-end fills. Audition existing kits and original programmed breaks. | B. Backbeats remain tight and variations preserve the groove. |
| F. Break playback | Add transient markers, slice offsets, pitch changes and short fades for cleared breaks and vocal phrases. | E and evidence that programmed hits fall short. Test timing, retriggers, tails and memory. |
| G. Mixing | Evaluate high-pass filters and bass separation, drum bus processing, kick and optional snare ducking. Tune stereo effects. | C and E. Verify mono fold-down, transients, headroom and phone translation. |
| H. Style packs | Curate Neuro and techstep first, then Liquid and atmospheric, rollers and minimal, dancefloor and jump-up. | B–E and G. Each profile passes listening across multiple seeds. |
| I. Break and hybrid styles | Curate jungle and drumfunk, halftime, crossbreed, then dancehall and ragga. Obtain suitable vocal and break rights. | F and G where needed. Each style has a distinct groove and sound identity. |
| J. Playground | Expose profile, groove, intensity and bass movement controls. Add dependent controls with SubControls and show phrase roles in Player. | B–D. Manual edits, saved settings and accessible controls work. |
| K. Playback and release | Review continuous blends, Evolution, mobile performance and the complete style catalog. | All relevant slices. Android and iOS checks, listening sign-off and release verification. |

Slices can proceed independently where dependencies allow. Split a slice again
if its listening review or renderer changes reveal substantial work.

## Sound sourcing

Prefer original synthesis and programmed hits for sounds that can be produced
convincingly in the app. Evaluate the existing library before adding recordings.
The [Versilian Community Sample Library](https://github.com/sgossner/VCSL) is a
candidate for acoustic layers. Check each recording's provenance and terms.
For jungle, drumfunk and vocal-led styles, seek original performances or samples
with explicit redistribution rights. Reference tracks guide listening only.

Keep essential sounds bundled and distribute larger recordings as optional
packs. Record source, author, license, modifications and checksums. Preserve
the existing pack verification and download flow. A free download or a license
for use in finished music alone does not establish permission to redistribute
sample files. Follow the repository's app store sound review process.

## Listening and acceptance

For each profile, compare multiple seeds and complete cycles with licensed
references at matched loudness. Review isolated drums, sub and mid bass before
the full mix. Check headphones, phone speakers and bass-capable playback.
Record which qualities improved and which remain open.

Measure deterministic output, timing, pitch, peak levels, mono fold-down,
transient preservation, aliasing, CPU and memory. Exercise manual mutes,
Evolution, rapid edits and continuous transitions. Keep the existing Android
and iOS checks for application changes. Listening approval remains separate
from automated checks.
