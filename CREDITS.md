# Sound credits

The piano, stereo grand piano, stereo vibraphone, marimba and bowed psaltery recordings are from the
[Versilian Community Sample Library](https://versilian-studios.com/vcsl/), under CC0 1.0.

The additional GM samples are derived from FluidR3 GM by Frank Wen and contributors,
distributed as [MIDI.js Soundfonts](https://github.com/gleitz/midi-js-soundfonts)
by Benjamin Gleitzman and contributors under
[CC BY 3.0](https://creativecommons.org/licenses/by/3.0/).
Selected MP3 notes were decoded, converted to mono PCM and trimmed. Playback applies
level normalization and, for sustained patches, looping.

See [SAMPLE_LICENSES.json](SAMPLE_LICENSES.json) for individual sources and checksums.

The stereo grand piano and vibraphone retain the original left and right channels.
They are resampled to 22050 Hz and trimmed to four seconds. Reimport with
`python3 tools/import_stereo_samples.py` and ffmpeg.

Stage 4 adds Clavisynth, glockenspiel and drum one-shots from the Versilian
Community Sample Library under CC0. The optional Digital Keys and Bells and
Mallets packs contain FM piano, digital piano, hard mallet vibraphone and
tubular bells. Organic Colors adds upright piano, tenor sax, harpsichord and
xylophone from the same source. See `SAMPLE_LICENSES.json` for pinned
source links, hashes and modifications.

Rebuild the Stage 4 assets with `python3 tools/import_stage4_sounds.py`
and ffmpeg. If the pack bytes change, update the hashes and sizes in
`PackCatalog.kt` and publish the packs with the corresponding release.

Atmospheric Voices contains selected vowels from **VocalSet: A Singing Voice
Dataset**, Julia Wilkins, Prem Seetharaman, Alison Wahl and Bryan Pardo,
[ISMIR 2018](https://zenodo.org/records/1442513), under
[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
The recordings were selected, trimmed, tuned and converted to mono 22.05 kHz
PCM. Source files are pinned through the
[VocalSet voicebank mirror](https://github.com/mblackman/vocalset-vowel-voicebanks).
Individual source URLs and checksums are in `SAMPLE_LICENSES.json`.
Rebuild with `python3 tools/import_atmospheric_voices.py` and ffmpeg.

The Steinway B grand uses stereo VCSL close recordings under CC0 1.0.
The bundled C and F-sharp samples in octaves 3–5 are resampled to 22.05 kHz and trimmed
to six seconds. Rebuild with `python3 tools/import_steinway.py` and ffmpeg.
The separate Stereo grand piano patch uses a Kawai grand.

The optional Pipe organ pack uses Versilian Studios VCSL recordings under
CC0 1.0. The recordings were resampled and trimmed. Source URLs and hashes
are recorded in `SAMPLE_LICENSES.json`.

The optional J-Rhodes Clean experimental pack comes from RKhive. The archive
includes a CC0 notice, but original recording ownership remains unverified.
See `docs/imported-soundfont-credits.json` for provenance and review status.

The optional Acoustic Bass pack uses pizzicato contrabass recordings from
[Versilian Studios VSCO 2 Community Edition](https://versilian-studios.com/vsco-community/)
under CC0 1.0. The recordings were resampled and trimmed. Source URLs and
hashes are in `SAMPLE_LICENSES.json`. Rebuild with
`python3 tools/import_acoustic_bass.py` and ffmpeg.

## DnB breaks

The bundled Original 174 break is synthesized by `tools/generate_breaks.py`.
The optional Acoustic break recordings pack contains **108 bpm breakbeat**
by [EatMe](https://archive.org/details/108_bpm_breakbeat_to_use), dedicated
to the public domain under [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/).
The source was obtained through [Phazite Sounds](https://github.com/august-byrne/phazite-sounds),
whose source manifest records the original file and license. It was trimmed,
normalized and resampled to 22050 Hz PCM16. Playback slices and repitches it.
See SAMPLE_LICENSES.json for provenance and checksums.
