# Sound library quality review

## Findings

The current library combines recorded samples, short synthesized timbres and
hybrid drums. The instrument name alone does not guarantee an acoustic
recording. [Measured sample inventory](sound-library-measurements.md) lists
actual root counts, channels, duration, peak, RMS and licenses for every
sample patch. Rebuild it with `python3 tools/audit_sound_library.py`.

The sampler chooses the nearest root and changes playback speed. It has no
velocity layers, round robins or release samples. Dynamics primarily change
level. A single root therefore changes both pitch and timbre across the
keyboard. Stereo samples retain both channels, while mono samples can be
positioned in stereo. Sustained patches loop a fixed portion of the recording.

The former hook used a simple additive drawbar synth. The new hook uses the
CC0 [VCSL](https://github.com/sgossner/VCSL) Steinway B, with six stereo roots
and natural recorded attacks. The separate Stereo grand piano is a Kawai.
Both remain available. The Steinway uses one recorded intensity and has no
separate pedal or release samples.

## Decisions by sample

| Sounds | Decision | Work |
|---|---|---|
| Steinway B | Keep and prioritize | Six stereo roots. Add velocity layers and more roots in an optional pack after listening. |
| Stereo grand piano | Keep as alternate | Kawai character and stereo image. Compare at matched loudness with Steinway. |
| Piano | Retire from automatic selection after review | Mono Kawai overlaps Stereo grand. Preserve old preset playback. |
| Stereo vibraphone | Keep | Stereo soft mallets. Add more roots and dynamics if featured. |
| Vibraphone | Retire from automatic selection after review | Mono GM alternative overlaps stereo mallets. Compare before removing. |
| Hard mallet vibes | Keep | Distinct attack. Two roots limit range. Add intermediate notes if used prominently. |
| Electric piano, FM piano, Digital piano | Improve | Three mono roots each. Compare timbres and add velocity layers or stereo recordings to the most useful variants. |
| Upright piano | Keep as alternate | Different body from the grands. Check stereo image and add more roots if retained. |
| Clavisynth | Keep for rhythmic accents | Three quiet roots; level normalization is important. Check transients in context. |
| Glockenspiel, Xylophone, Marimba, Tubular bells | Keep as accents | Distinct mallets and bells. Check extreme transpositions and normalize their relative levels. |
| Harpsichord | Keep for specific styles | Distinct attack. Add roots if used as a lead. |
| Koto, Shamisen, Shakuhachi | Improve | GM mono samples have limited articulation and stereo detail. Prioritize authentic recordings with additional articulations. |
| Flute, Cello, Harp | Improve | GM mono sustains and plucks. Replace prominent uses with multisampled recordings, including natural attacks and releases. |
| Bowed psaltery | Keep as texture | Recorded long bow; test loops for audible seams. |
| Tenor sax | Improve | Stereo roots with one articulation. Add phrases and breath variation before prominent solo use. |
| Taiko | Keep as percussion | GM mono; add alternate strikes and velocity layers when improving drums. |
| Wordless Ah, Vocal cut | Retire from automatic lead selection | Same singer and vowel, with two articulations. Keep for old presets and occasional texture. |
| Voice Glint, Echo | Restrict to texture or short accents | One root per singer. Avoid using as pitched hooks across octaves. |
| Voice Bloom, Velvet | Keep as atmosphere | Distinct singers with one root each. Limit range and add vowels and roots before featured use. |
| Kit kick, snare, hat, shaker | Improve | Stereo one-shots with a single strike each. Add dynamics and alternate hits for repeated patterns. |

## Decisions by synth

| Voice | Decision | Work |
|---|---|---|
| Basic sine, WarmBass | Keep | Useful centered sub and simple bass harmonics. Keep bass mono and test translation. |
| Basic triangle, saw, square, Supersaw, Reese | Keep for synthetic bass and leads | Distinct electronic roles. Test aliasing, detune and mono fold at high pitches. |
| CloudPad | Improve | Simple detuned sine bed. Add richer slow modulation and test stereo correlation. |
| Pluck, ElectricPiano | Replace as featured acoustic or electric keys | Few partials and simple decay. Use sampled keys for exposed hooks. Retain as deliberate synth colors. |
| DrawbarOrgan | Retire from featured acoustic organ use | Few static partials. Use a better organ recording or model percussion and rotary movement. |
| MutedGuitar | Improve | Harmonic approximation lacks string articulation. Source a playable guitar if needed. |
| VocalFormant | Restrict to effects | Static formants do not convey a natural singer. Use recordings for featured vocals. |
| Growl | Keep for designed bass | Bounded harmonic modulation. Verify aliasing and low-frequency balance. |

## Priorities

1. Audition Steinway and Kawai at matched loudness across registers and in the mix. Check the new hook on headphones and speakers.
2. Add a listening set with repeated notes, soft and hard attacks, slow sustains, fast runs and mono fold-down. Compare each patch at its intended register.
3. Add velocity layers, round robins and release samples to the sampler. Deliver larger multisample instruments in optional packs. Start with featured keys, bass and drums.
4. After listening, remove redundant patches from automatic Evolution and new selections. Retain legacy playback identifiers until saved presets can be migrated safely.
5. Replace low-quality GM solo instruments with licensed recordings. Verify redistribution rights for the actual sample files and include credits.

The decisions above are engineering recommendations based on source and
renderer inspection. Final retirement decisions require listening comparisons.
Current saved presets continue to resolve their original instrument IDs.
