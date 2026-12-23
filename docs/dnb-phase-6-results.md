# DnB Phase 6 — Break playback

Play Jungle DnB or Drumfunk DnB to hear breaks over the programmed groove.
In Playground → Tracks, use Break playback and Allow breaks in Evolution.
Choose Original 174 for the bundled source or EatMe acoustic 108 for the
optional recording pack. Selecting the latter requires the pack before playback.
The Break slices track has independent level and participation controls.

Intensity, variation, slice length, pitch and fades are saved in the preset.
The planner schedules slices on the beat clock. Playback repitches with tempo,
preserves the source channels and fades each slice at its boundaries. Evolution
can introduce or remove breaks at its configured scene cadence when permitted.
Neuro keeps its programmed drum foundation.

The original break is bundled. The recorded break is distributed in the
optional pack, with credits in CREDITS.md and SAMPLE_LICENSES.json.

## Rebuilding the sounds

Run `python3 tools/generate_breaks.py` to regenerate the original.
For the recording, check out
[Phazite Sounds](https://github.com/august-byrne/phazite-sounds/tree/fc8450d7f43b1bebccc4c37e674318c20ae4bc19)
at the pinned revision. Resample `pack/Loops/Breakbeat 108 BPM.flac`
with `ffmpeg -i INPUT -ar 22050 -c:a pcm_s16le /tmp/eatme-108.wav`, then run
`python3 tools/generate_breaks.py --recorded-wav /tmp/eatme-108.wav`.
Check the resulting pack hash against the catalog and manifest.

## Offline comparison

The baseline exporter accepts `DNB_BASELINE_PRESET='Jungle DnB'`,
`DNB_BASELINE_BREAKS=on|off`, `DNB_BASELINE_BREAK_SOURCE=original|eatme`,
`DNB_BASELINE_MIX_ONLY=1` and an output directory in `DNB_BASELINE_DIR`.
Run `./gradlew :shared:testDebugUnitTest --tests 'elliptic.DnbBaselineExportTest' --rerun`
for each setting, then use `tools/analyze_dnb_baseline.py` on each directory.
The exporter renders seeds 101, 202 and 303 through a full cycle.

Jungle DnB results at 44.1 kHz are shown below. All nine renders peaked at
−1.00 dBFS with zero clipped samples. Mono fold change was −0.01 dB.

| Seed | Programmed LUFS | Original LUFS | Recorded LUFS |
|---|---:|---:|---:|
| 101 | −13.78 | −13.80 | −13.79 |
| 202 | −13.87 | −13.88 | −13.87 |
| 303 | −13.79 | −13.81 | −13.79 |

Mix correlation ranged from 0.9968 to 0.9969. These measurements establish
headroom and mono compatibility for the test cycles. Listening and device
performance remain to be verified on a phone.

## Listening checks

Compare both sources at matched volume, then mute Break slices to hear the
programmed groove. Check snare placement, natural tails, stereo image and
retrigger clicks on headphones and the phone speaker. Try pitch and fade
controls, section changes, Evolution and continuous mixing. Check the pack
prompt and cancel and download paths.
