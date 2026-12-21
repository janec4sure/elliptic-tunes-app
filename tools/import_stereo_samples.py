"""Import the selected CC0 VCSL stereo recordings. Requires ffmpeg and network access."""
import hashlib
import json
import pathlib
import subprocess
import tempfile
import urllib.parse
import urllib.request
import wave

REVISION = "c1ea7bcc3c7309650ab0da9d15c9cd1fbc4a4c7e"
BASE = f"https://raw.githubusercontent.com/sgossner/VCSL/{REVISION}/"
SOURCES = {
    **{f"stereo-piano-C{n}.wav": f"Chordophones/Zithers/Grand Piano, Kawai/Sustains/GPiano_sus_C{n}_v2_rr1_Player.wav" for n in (3, 4, 5)},
    **{f"stereo-vibraphone-C{n}.wav": f"Idiophones/Struck Idiophones/Vibraphone/Soft Mallets/Vibes_soft_C{n}_v2_rr1_Main.wav" for n in (3, 5)},
}
ROOT = pathlib.Path("shared/src/commonMain/composeResources/files/samples")
MANIFEST = pathlib.Path("SAMPLE_LICENSES.json")


def main():
    entries = [e for e in json.loads(MANIFEST.read_text()) if e["file"] not in SOURCES]
    with tempfile.TemporaryDirectory() as temp:
        for name, path in SOURCES.items():
            url = BASE + urllib.parse.quote(path)
            source = urllib.request.urlopen(url, timeout=30).read()
            raw = pathlib.Path(temp) / "source.wav"
            raw.write_bytes(source)
            with wave.open(str(raw)) as recording:
                if recording.getnchannels() != 2:
                    raise ValueError(f"{name} is not stereo")
            output = ROOT / name
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(raw), "-t", "4",
                            "-ar", "22050", "-c:a", "pcm_s16le", str(output)], check=True)
            entries.append({"file": name, "source": url, "source_sha256": hashlib.sha256(source).hexdigest(),
                            "license": "CC0-1.0", "credit": "Versilian Studios, VCSL",
                            "sha256": hashlib.sha256(output.read_bytes()).hexdigest(),
                            "modifications": "Resampled to stereo 22050 Hz PCM16 and trimmed to 4 seconds."})
    MANIFEST.write_text(json.dumps(entries, indent=2) + "\n")


if __name__ == "__main__":
    main()
