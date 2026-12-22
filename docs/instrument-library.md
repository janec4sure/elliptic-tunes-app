# Instrument library

Playground sound selection and custom Evolution sets share a searchable browser
with family filters, previews, favorites and pack download controls. Evolution
uses installed instruments appropriate to the selected role. Custom sets can
still select sounds outside the default role suggestions.

The old mono piano and vibraphone map to Steinway B and stereo vibraphone.
The simple drawbar synth is retired from selection and migrates to Steinway.
Preset validation applies these replacements while retaining track gain and pan.
The original identifiers remain as metadata for migration. Their audio files
are no longer bundled. Bass synths remain available.

The Steinway uses three recorded velocity layers at six roots. It retains
stereo channels. SF2 imports can retain key and velocity ranges and recorded
loop points. The importer does not reproduce SoundFont modulators, envelopes,
filters, effects or proprietary extensions. Review converted sound and tuning
before use. SoundFont zones with nonzero pitch correction or tuning require
manual review. A deterministic frame-based choice handles equivalent sample
zones at playback.

## RKhive workflow

The [candidate inventory](rkhive-candidates.json) records 242 archive links
listed by RKhive. Links are candidates, including banks and non-instrument
material. They do not establish rights to underlying recordings. RKhive's
[legal page](https://rkhive.com/legal.html) describes CC0. Record the specific
archive notice and original recording provenance. Experimental releases may
include unverified sources under the policy below.

Download a candidate to a local directory and inspect it with
`python3 tools/import_soundfont.py SOURCE.zip`. Convert a preset with
`python3 tools/import_soundfont.py SOURCE.zip --preset 0 --id unique-id --output /tmp/conversions`.
Conversion produces a local pack and JSON with source hashes, notices and
zone mappings. Keep unapproved conversions outside the repository. The
converter supports one SF2 per ZIP and reports unsupported tuning or stereo
pairs. Large banks may require splitting or manual work.

After listening and recording source details, prepare a JSON array with `conversion`
(path to conversion JSON), `family` (Keys, Bass, Strings, Winds, Synths,
Percussion or Voices), `uses` (Melody, Bass, Harmony, Texture), `source`,
`license` (CC0-1.0 or CC-BY-4.0), `credit` and `rightsEvidence`.
Run `python3 tools/register_soundfonts.py REVIEW.json --release-tag vVERSION`.
It writes category packs, the catalog and credits for review. Include credits
and modification notices in release documentation. The existing release
workflow uploads registered packs separately from the APK. Set the release tag
to the version that actually hosts those packs.

The J-Rhodes archive is reduced to a roughly 5.7 MB mobile pack using
`tools/compact_soundfont.py`, with representative roots and three velocity layers. Its archive
contains a general RKhive CC0 notice, and original recording provenance remains
unverified. It is included in experimental releases and marked for review
before App Store submission.

The optional Pipe organ pack adds quiet and full pipe-organ recordings from
VCSL under CC0. It is available from the browser and eligible for melody and
harmony Evolution after installation. Rebuild it with
`python3 tools/import_pipe_organ.py`.

## Experimental releases

Unverified sources may be registered with `--allow-unverified` and
`license: "Unverified"`. They remain marked for review in
`docs/imported-soundfont-credits.json`. The J-Rhodes Clean pack is experimental
and its original recording rights remain unverified. It is downloadable from
GitHub Releases. Before App Store submission, review source ownership and
redistribution rights for every marked sound. Replace or remove anything that
cannot be cleared. See the repository's App Store submission rule.

## Mobile memory

Pack verification streams from disk. Playback loads the instruments used by
queued scenes and releases unused sample banks. The compact Rhodes pack uses
representative roots and three velocity layers. Devices with the earlier
72 MB Rhodes pack must download the replacement when selecting a Rhodes
preset. The original version remains available to older app releases.
