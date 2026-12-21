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
