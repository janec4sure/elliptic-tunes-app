"""Import selected FluidR3 GM notes from MIDI.js Soundfonts. Requires ffmpeg.

Run from the repository root. Attribution is recorded in SAMPLE_LICENSES.json.
"""
import base64
import hashlib
import json
import pathlib
import re
import subprocess
import urllib.request

ROOT = pathlib.Path("shared/src/commonMain/composeResources/files/samples")
BASE = "https://raw.githubusercontent.com/gleitz/midi-js-soundfonts/gh-pages/FluidR3_GM"
PATCHES = {
    "koto": "koto", "shamisen": "shamisen", "shakuhachi": "shakuhachi",
    "taiko": "taiko_drum", "cello": "cello", "flute": "flute",
    "harp": "orchestral_harp", "vibraphone": "vibraphone",
    "electric-piano": "electric_piano_1",
}

def main():
    manifest_path = pathlib.Path("SAMPLE_LICENSES.json")
    manifest = json.loads(manifest_path.read_text())
    for patch, source in PATCHES.items():
        url = f"{BASE}/{source}-mp3.js"
        js = urllib.request.urlopen(url).read().decode()
        payload = js.split(" = ", 1)[1].split(" = ", 1)[1].split(" = ", 1)[1]
        notes, _ = json.JSONDecoder().raw_decode(re.sub(r",\s*}", "}", payload))
        for note in ("C3", "C4", "C5"):
            encoded = base64.b64decode(notes[note].split(",", 1)[1])
            target = ROOT / f"{patch}-{note}.wav"
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", "pipe:0", "-t", "3",
                            "-ac", "1", "-ar", "22050", "-c:a", "pcm_s16le", str(target)],
                           input=encoded, check=True)
            manifest = [entry for entry in manifest if entry["file"] != target.name]
            manifest.append({"file": target.name, "source": url, "note": note,
                "license": "CC-BY-3.0", "credit": "FluidR3 GM by Frank Wen; MIDI.js Soundfonts by Benjamin Gleitzman and contributors",
                "sha256": hashlib.sha256(target.read_bytes()).hexdigest(),
                "modifications": "Decoded from MIDI.js MP3, converted to mono 22050 Hz PCM16, truncated to 3 seconds."})
    manifest_path.write_text(json.dumps(manifest, indent=2) + "\n")

if __name__ == "__main__":
    main()
