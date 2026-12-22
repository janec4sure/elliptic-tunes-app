# DnB preset delivery plan

For the broader production engine strategy and future delivery slices, see
[Drum & Bass production strategy](dnb-production-strategy.md).

## Goal

Create four original, independently curated factory presets. Preserve the existing Liquid DnB configuration as **Liquid DnB (Legacy)**. Each new preset should have its own groove, sound palette, arrangement, mix and Evolution choices. Track count follows musical need. The current limit is 16 tracks per composition.

The names below are working names. References guide listening and production analysis. No commercial recordings, melodies or signature patches will be copied.

## Reference directions

| Working preset | Reference | Character and priorities |
|---|---|---|
| Dancefloor DnB | [Sub Focus – Solar System](https://www.musicradar.com/news/producer-masterclass-sub-focus-working-with-vsts-seemed-quite-natural-for-me-but-for-a-lot-of-hardware-producers-it-was-a-difficult-transition) | Driving straight eighth-note motion, a memorable synth hook, tight drums and a large melodic drop. Sub Focus describes the march-like groove in the interview. |
| Neuro DnB | [Mefjus & Camo & Krooked – Sientelo](https://ukf.com/read/in-conversation-with-mefjus-camo-krooked/) | Detailed moving bass timbres, percussive interplay, deliberate gaps and contrasting sound-design phrases. The artists describe exploring influences outside DnB. |
| Dance DnB | [Luude & 1991 – All We Do Is Dance](https://www.qobuz.com/us-en/album/all-we-do-is-dance-luude-1991/shddyqrhvwyny) | Accessible rhythmic hook, compact phrases, bouncing bass and immediate dancefloor momentum. Validate the specific groove and hook character through listening. |
| Dancehall DnB | [Chase & Status – Baddadan](https://www.officialcharts.com/songs/chase-statusbouflowdan-baddadan/) | Vocal-led rhythmic phrasing, heavy sparse bass and a hard backbeat. Original or explicitly cleared vocal material is central to this direction. |

These are four separate presets. Do not combine them into one general-purpose preset or make their identities depend on random Evolution choices.

## Palette and arrangement

The following are candidate roles, not mandatory tracks. Reuse existing sounds when they meet the target and audition each role in context. Reserve headroom and track slots for variations.

### Dancefloor DnB

- Tight kick and snare, rolling hats, occasional ghost snare and fills.
- Stable mono sub, detuned harmonic bass, syncopated bass answer.
- Bright synth hook, rhythmic chord stabs, wide sustained support and sparse counterphrase.
- Noise sweeps and impacts at selected transitions.
- Introduce the hook early, build into a full drop, retain the hook in a spacious break, and vary the second drop.

### Neuro DnB

- Punchy core kit, ghost notes, hats and distinctive percussion.
- Separate sub and several complementary mid-bass articulations, with independent rhythmic phrases and rests.
- Controlled filter or oscillator movement, short resampled-style gestures and a restrained tonal motif.
- Structure bass questions and answers over stable drums. Alternate timbres across phrases, with short fills and purposeful space.
- Prioritize bass articulation and mono translation over a dense chord bed.

### Dance DnB

- Immediate backbeat, bouncing kick pattern, bright hats and hand percussion.
- Simple sub and rounded mid bass with rhythmic gaps.
- Short synth or cleared vocal hook, contrasting answer and sparse chord accents.
- Use short memorable phrases, quick builds and clear drops. Repeat the hook enough to establish identity.

### Dancehall DnB

- Heavy kick and snare, syncopated percussion and a persistent DnB pulse.
- Deep sub, sparse bass stabs and a contrasting response voice.
- Original or explicitly redistributable MC-style vocal phrases, with rests and call/response. Wordless vocals can support the texture but cannot replace intelligible rhythmic delivery.
- Build around vocal phrasing, with drop variations and short drum or bass breaks. Avoid constant fills or competing leads.

## Existing capabilities and gaps

The current Liquid preset uses Phrase Flow, a sub, octave-following WarmBass, keys, atmosphere, accents and separate drum tracks. Its fixed kick and snare pattern has limited ghost-note variation. The mid bass has little timbral movement.

The app supports independent tracks, followers, Hook/Answer/Flow phrases, per-track EQ and low-pass filtering, chorus, shared delay and room, kick ducking, drum compression and peak protection. Audit actual rendered behavior before adding capabilities.

- Phrase-aware drum variations, ghost velocities, accents and short fills with a stable backbeat.
- Independent syncopated bass phrases, rests and call/response.
- Band-limited detuned bass and bounded, smoothed modulation for audible mid-bass movement. Evaluate additional FM or waveshaping only if needed for Neuro.
- Optional high-pass filtering for tonal and mid-bass layers. Test existing EQ first.
- Original or licensed vocal phrases with rhythmic triggering. Assess sample duration, pitch behavior and retriggering.
- Sample slicing only if programmed breaks or vocal triggers fall short. Use bounded offsets and short fades.
- Per-preset Evolution sets and section participation that retain each preset's identity.

## Sound sourcing

1. Audition bundled drums, synths, vocal textures and effects. Generate original bass patches and transitions where synthesis suffices.
2. Program original breaks from cleared hits with varied velocity and timing. Evaluate redistributable recordings if texture is lacking. The [Versilian Community Sample Library](https://github.com/sgossner/VCSL) is a candidate for acoustic layers. Check each asset's license.
3. For vocal-led presets, commission or record original performances with explicit redistribution rights, or source verified redistributable recordings. Do not sample the reference tracks. If no suitable vocal is available, keep Dancehall DnB in development until its defining material is cleared.
4. Record author, source URL, license, modifications and checksum in the sample manifest. Keep reproducible generation and import scripts. Bundle essentials for offline use and retain optional-pack handling.

## Delivery stages

### 1. Baseline and listening research

Capture the existing preset and fixed seeds. Map generation, rendering, mixing and Evolution paths. Listen through authorized services. Measure CPU, peak levels, mono fold-down and memory. Establish separate listening criteria for each preset.

### 2. Drums and groove

Implement deterministic phrase-aware variations with stable backbeats, ghost velocities, hat accents and brief fills. Keep pattern choice separate from sound selection. Add slice playback only when original programmed breaks or vocal triggering require it.

Test timing, repeated triggers, tails and section changes. Audition each groove with sub before proceeding.

### 3. Bass and sound design

Implement a band-limited detuned bass voice with smoothed, bounded modulation. Support independent rhythmic bass phrases and rests where generation falls short. Add further synthesis or bypassed-by-default high-pass filtering when listening comparisons justify them. Nest dependent Playground controls using SubControls.

Test low notes, aliasing, finite output, mono fold-down, ramps and sustained CPU. Compare sub and mid bass individually and together.

### 4. Compose and curate each preset

Preserve the current factory configuration as Liquid DnB (Legacy). Create each new preset independently around 174 BPM, adjusting by ear. Build an intro, first drop, contrasting break and evolved second drop with distinct musical roles. Keep most transitions moving.

Tune EQ, stereo placement, sends, ducking, drum dynamics and headroom separately. Add selectable Evolution instrument sets while retaining All instruments as the general default. Protect sub and groove identity. Check factory selection and saved-preset compatibility.

Review each preset independently before moving on. Remove redundant tracks and add missing roles based on listening.

### 5. Verify and release

Test deterministic seeds, track order, followers, muted tracks, serialization, Legacy loading, rapid edits and continuous blends. Verify licenses and checksums. Listen across multiple seeds and full cycles at matched loudness. Check punch, bass translation, vocal clarity, stereo depth and mono compatibility.

Run shared tests and Android release assembly, plus iOS simulator tests and build on macOS. Measure mobile performance. Follow the repository release workflow after implementation approval and verify the published APK and checksum.

## Risks

The references span distinct styles, so a shared engine must support independent musical choices. Vocal rights and quality are critical for Dancehall DnB. Additional synthesis, slicing and filtering increase renderer complexity. Listening comparisons should justify each addition. The 16-track limit and shared drum kit constrain the arrangements. Any expansion needs a measured reason.

## Implementation status

The four factory presets now use separate drum and bass patterns, track palettes,
section layouts and mix settings. The previous Liquid DnB is available as
Liquid DnB (Legacy). Reese and Growl are synthesized locally and require no
additional sample downloads. Existing bundled drum and wordless vocal sounds
provide the offline palette.

Dancehall DnB currently uses wordless vocal chops and a formant reply. A cleared
MC performance remains necessary to meet the vocal-led target. No commercial
vocals were bundled. The new presets still need listening review across full
cycles on headphones and speakers. Dedicated sample slicing and high-pass
filtering remain conditional on that review.
