# Melody generation roadmap

## Goal

Introduce a controllable, offline melody engine in the shared Kotlin code. Each
melodic track produces one monophonic sequence for one instrument. A preset can
still contain several tracks, with drums, bass and harmony remaining independent.
Start with Deep House and Liquid DnB, then migrate the other factory presets in
small groups. The Phrase engine is available in Playground and is enabled for the Deep House
and Liquid DnB factory presets. Other presets and older saved settings retain
Legacy behavior. Listening acceptance and expansion remain follow-up work.

## Starting point

- `Music.kt` contains `CompositionEngine`, `generatePhrase` and the seeded
  random selection. It already plans durations and rests, creates a motif,
  weights scale pitches by step size, chord membership, contour and tonic
  resolution, and supports variation, swing, ties and ornaments.
- The motif currently influences pitch-class selection strongly. A pitch-class
  match can move the note to another octave, so the realized interval pattern
  can differ from the motif. Local weights also do not guarantee a reachable
  phrase ending.
- `generateTracks` generates a canonical harmony and separately invokes the
  generator for customized tracks using per-track state. It supports a single
  `follows` source. Track roles currently map to legacy voices, including
  atmosphere to harmony. Any new melody path must respect track IDs and avoid
  changing bass, harmony, drum or follow behavior accidentally.
- `ModernDeepHouse.kt` defines the current Deep House factory arrangement,
  including a Drawbar Organ hook and a vocal answer. `Playback.kt` defines
  Liquid DnB and `liquidTracks` adds mid bass following sub, atmosphere and
  separate drums. The latter's lead can be shaped independently of the break.
- Existing saved presets carry `GenerationConfig` and optional `MusicTrack`
  data. Keep legacy behavior when a new setting is absent.

## Proposed engine

### 1. Plan a phrase

Use scale-degree indices with octave displacement for motifs, integer ticks for
time and MIDI pitches only at the output boundary. Define a phrase plan with
length, a contour, intended ending, and a sequence of motif operations. Start
with two- or four-bar phrases and a small set of forms such as A–A′–B–A″.
Section-aware plans can reuse a hook in a drop and leave space in a breakdown.
Treat these as adjustable defaults.

For normalized phrase time `x` in [0, 1] and pitch bounds `L`, `H`:

- Ascending target: `L + (H-L)x`
- Descending target: `H - (H-L)x`
- Arch target: `L + (H-L)sin(πx)`
- Valley target: `H - (H-L)sin(πx)`

Plan a final scale degree and a time window for it before choosing preceding
notes. Make tonic or another stable degree a preference by default. Reserve
hard requirements for modes that explicitly request them. A standalone melody
can use scale-degree stability without requiring accompaniment. When harmony is
available, use chord tones as optional contextual preferences.

### 2. Generate rhythm and motif

Represent a motif as ordered events with onset, duration, scale degree and
velocity. Use weighted durations and rests as the first rhythm source, then
evaluate Euclidean onset patterns and recursive subdivisions as optional
sources. Fill exact phrase lengths on the existing tick grid. Keep rests and
held notes distinct. Apply swing after planning and check for overlap.

Develop the realized motif with explicit transformations.

| Operation | Behavior |
| --- | --- |
| Repeat | Preserve pitches and onset pattern where valid |
| Transpose | Shift all scale degrees by the same amount |
| Invert | Reflect degrees around a chosen pivot |
| Fragment | Reuse a contiguous portion and compose a continuation |
| Rhythm variation | Split, merge or shift events while preserving phrase length |
| Ending variation | Preserve the opening and replace the final events |

Check range and leap constraints after each operation. Prefer shifting an
entire motif by an octave where possible. If an operation cannot fit, try
another operation or retain the original. Avoid independently folding every
note into range, which can destroy intervals.

### 3. Choose pitches

Generate a finite set of allowed pitches and score each candidate using
stepwise motion, contour distance, motif agreement, optional chord membership,
leap recovery and ending stability. One possible formulation is

`S(p) = w_s S_step + w_c S_contour + w_m S_motif + w_h S_harmony + w_r S_resolution`

and sample using

`P(p) = exp((S(p)-max(S))/T) / Σ exp((S(q)-max(S))/T)`.

Use positive temperature `T` and seeded randomness. For contour, a possible
score is `-(p-target)^2 / (2σ²)`. Penalize continuing in the same direction
after a large leap. The weights and thresholds are hypotheses for listening
tests. Preserve scale and range as hard constraints. Define explicitly whether
chromatic passing notes are permitted and ensure they obey range and timing.

For a first version, generate a small bounded number of phrase candidates,
score motif similarity, contour, ending, interval balance and repetition, then
sample among good candidates. If no candidate satisfies hard constraints,
use a deterministic valid fallback or produce a rest. Cap work per phrase and
measure on mobile. Later, consider dynamic programming or beam search for
endings that must be reached. Constrained Markov methods provide a research
basis for combining learned probabilities with requirements.

### 4. Integrate safely

Proposed shared types include `MelodySettings`, `MelodyPlan`, `MelodyEvent`
and `MelodyState`. Names are illustrative. Keep the engine independent of
audio rendering and return note events plus next state. Store motif history and
random state per stable track ID. Derive independent random streams from the
preset seed and stable IDs using a specified deterministic hash. Muting or
reordering an unrelated track should not change the melody.

Generate against the canonical chord timeline and section position. A follower
continues to copy the source events according to existing semantics. Generate
source events even when muted if a follower needs them. Distinguish independent
answers from followers. Decide how state is reset on seek, regenerate, config
changes and crossfades. Preserve continuity over segment boundaries and avoid
recursing through `generate` for each melody track when the new engine is
active.

The adapter emits existing `ScoreEvent` values with track IDs. Verify that
each generated melody track has at most one active note at a time, including
ornaments, ties, transposition and segment boundaries. Audio effect tails can
continue naturally. Chord tracks remain polyphonic. Initially keep the legacy
generator available and make the new engine opt-in for factory presets.
Version serialized settings with defaults that retain old saved behavior.
Factory updates apply on selecting the factory preset; never overwrite user
copies.

## First rollout

### Deep House

- Keep the kick, offbeat bass, piano stabs and pad settings initially unchanged.
- Give the organ hook a short syncopated motif, space between statements and a
  recognizable return. Try two-bar rhythmic cells with a four-bar answer.
- Give the vocal answer its own sparse response plan, restricted to gaps in
  the hook and existing build/return participation. Share selected motif
  fragments when useful. Avoid simultaneous competing lead attacks by checking
  the hook's event windows.
- Use Dorian scale degrees and optional chord-tone preferences on accents.
  Compare restrained variation with a more active version. Keep the existing
  section entrances and test intro, main, build, drop, breakdown and return.

### Liquid DnB

- Retain the break, sub and following mid bass. Introduce a distinct lead
  phrase with longer notes and selective quicker pickups at 174 BPM.
- Use a wider contour and an answering phrase as candidates. Leave space
  around busy break passages. Keep atmosphere and harmony independent of the
  lead and avoid changing their generator paths in this phase.
- Test a stable hook through the drop and a thinner or fragmented version
  during breakdowns. Compare against the current preset at equal loudness.

These are proposed musical directions. Audition them before treating them as
factory defaults.

## Controls and migration

Expose a simple Melody engine choice in Playground, with Legacy and Phrase
options. Under Phrase, use the existing `SubControls` component for motif
variation, contour and resolution. Show advanced temperature and leap recovery
only when relevant. Keep range, seed and independent rhythm settings at their
appropriate parent level. Reuse existing settings where their meanings match.
Explain that higher variation changes recurring material and higher temperature
widens note choices. Keep the chosen option visible.

Start with shared defaults and preset-specific overrides. Add per-track melody
settings only where independent hook/answer behavior requires them. Preserve
unknown or missing settings through normal serialization defaults and test
export/import and old saved presets. Avoid automatically migrating personal
presets to a different sound.

## Delivery and validation

1. **Baseline** — capture current seeded note sequences for both presets, record
   representative sections and identify existing overlaps or state issues.
2. **Core** — implement pure phrase planning, transformations, pitch selection
   and validation behind the legacy-compatible switch. Add unit tests for
   deterministic output, bounds, exact timing, monophony and reachable endings.
3. **Integration** — connect track state and chord context. Test follows,
   mute/reorder independence, section changes, ties, ornaments, seeking,
   serialization and playback transitions.
4. **Preset tuning** — audition Deep House and Liquid DnB against the baseline
   with matched tempo, sound and level. Compare motif recurrence, interval
   distribution, contour error, phrase endings, overlap and listener preference.
   Keep notes on seeds and subjective results.
5. **Platform checks** — run shared tests and Android release assembly with
   `./gradlew :shared:testDebugUnitTest :androidApp:assembleRelease`. Run iOS
   simulator tests and build on macOS for shared changes. Measure generation
   latency and allocation on representative mobile devices.
6. **Expand** — after listening acceptance, try Japanese Chill Hop, then other
   rhythmic presets, then sparse ambient and cinematic presets. Set distinct
   rhythm, contour and repetition defaults. Retain legacy behavior for presets
   awaiting review.

Acceptance requires no overlapping note events per melody track, deterministic
results for identical inputs, no regressions in unaffected tracks or saved
presets, and acceptable playback performance. Listening approval is a separate
requirement for changing factory defaults.

## Later experiments

- Variable-order Markov models can learn interval and rhythm transitions from
  appropriately licensed or user-provided examples. Back off to shorter
  contexts when data is sparse and limit verbatim reuse.
- Euclidean rhythms can distribute onsets over subdivisions; rotations and rests
  provide variations. Test alongside existing rhythm planning.
- Genetic search, L-systems, cellular automata and pink-noise modulation are
  useful experiments for unusual material. Evaluate them against the simpler
  baseline before adding controls.
- Neural symbolic models can generate or complete melodies, with additional
  licensing, model size and inference requirements. Consider them after the
  offline procedural engine has a listening baseline.

## Research references

- [Computational Creativity and Music Generation Systems](https://pmc.ncbi.nlm.nih.gov/articles/PMC7861321/)
  surveys rule-based, statistical, evolutionary and other approaches.
- [Pachet and Roy, Markov Constraints](https://www.francoispachet.fr/markov-constraints-steerable-generation-of-markov-sequences/)
  describes steerable generation with additional constraints.
- [Conklin, Multiple Viewpoint Systems](https://www.ehu.eus/cs-ikerbasque/conklin/papers/private/jnmr13a.pdf)
  discusses representations such as interval and timing.
- [Demaine et al., The Distance Geometry of Music](https://arxiv.org/abs/0705.4085)
  studies Euclidean rhythms and scales.
- [Theme Transformer](https://arxiv.org/abs/2111.04093) explores thematic
  recurrence in symbolic generation.
- [Voss and Clarke, 1/f Noise in Music](https://mate.dm.uba.ar/~umolter/materias/geo-fractal-2-11/papers%20fractales%20y%20musica/voss-clarke.pdf)
  investigates correlated noise for stochastic composition.
- [Prusinkiewicz, Score Generation with L-systems](https://algorithmicbotany.org/papers/score.icmc86.html)
  demonstrates symbolic rewriting for scores.

## Implementation status

The first milestone adds the shared Phrase engine, per-track Hook, Answer and
Flow parts, and Playground controls. Answer parts use gaps in the other active
melody parts. Legacy-only controls are hidden while Phrase is selected.
Existing saved presets default to Legacy when the engine field is absent.

The engine compares three short motif candidates, develops recurring material
in a four-phrase cycle and uses the existing rhythm and chord planners. Phrase
settings reset motif memory when edited during playback. Remaining factory
presets and removal of the legacy implementation are deferred until listening
and compatibility work is complete.
