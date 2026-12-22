"""Import CC0 wordless vowels from the pinned SFZ vocal tutorial."""
import hashlib
import json
import pathlib
import subprocess
import tempfile
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]
REV = "fac6461ee4c7f498b23246eced644616fa58d2ec"
BASE = f"https://raw.githubusercontent.com/sfzinstruments/legato_vocal_tutorial/{REV}"
OUT = ROOT / "shared/src/commonMain/composeResources/files/samples"
manifest = ROOT / "SAMPLE_LICENSES.json"
entries = json.loads(manifest.read_text())
with tempfile.TemporaryDirectory() as tmp:
    for patch, articulation in [("vocal-ah", "sustain"), ("vocal-cut", "short")]:
        for note in ["A3", "C4", "A4"]:
            suffix = "_short_rr1" if articulation == "short" else ""
            path = f"Samples/vowel_{articulation}/a/vowel_a_{note.lower()}{suffix}.wav"
            url = f"{BASE}/{path}"
            src = pathlib.Path(tmp) / "source.wav"
            urllib.request.urlretrieve(url, src)
            filename = f"{patch}-{note}.wav"
            dest = OUT / filename
            subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", str(src),
                            "-ac", "1", "-ar", "22050", "-t", "3", "-c:a", "pcm_s16le", str(dest)], check=True)
            entries = [e for e in entries if e["file"] != filename]
            entries.append({"file": filename, "source": url, "license": "CC0-1.0",
                            "sha256": hashlib.sha256(dest.read_bytes()).hexdigest(),
                            "modifications": "Converted to mono 22050 Hz PCM16, truncated to 3 seconds.",
                            "credit": "Karoryfer Samples, Legato Vocal Tutorial (Hadzi-Fia vowel)"})
manifest.write_text(json.dumps(entries, indent=2, ensure_ascii=False) + "\n")
