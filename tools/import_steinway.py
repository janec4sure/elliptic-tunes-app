"""Import stereo CC0 VCSL Steinway B samples. Requires ffmpeg and network."""
import hashlib
import json
import pathlib
import subprocess
import tempfile
import urllib.parse
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]
REV = "c1ea7bcc3c7309650ab0da9d15c9cd1fbc4a4c7e"
BASE = f"https://raw.githubusercontent.com/sgossner/VCSL/{REV}/"
OUT = ROOT / "shared/src/commonMain/composeResources/files/samples"
MANIFEST = ROOT / "SAMPLE_LICENSES.json"

def sha(data):
    return hashlib.sha256(data).hexdigest()

def main():
    entries = [e for e in json.loads(MANIFEST.read_text()) if not e["file"].startswith("steinway-grand-")]
    with tempfile.TemporaryDirectory() as temp:
        raw = pathlib.Path(temp)/"source.wav"
        for note, source_note in [(f"{key}{octave}", f"{source}{octave}")
                                  for octave in (3,4,5) for key,source in (("C","C"),("Fs","F#"))]:
            for velocity in (2,3,4):
                path = f"Chordophones/Zithers/Grand Piano, Steinway B/Sus/JHPiano_Sus_Close_{source_note}_vl{velocity}_rr1.wav"
                url = BASE + urllib.parse.quote(path)
                data = urllib.request.urlopen(url, timeout=60).read()
                raw.write_bytes(data)
                name = f"steinway-grand-{note}_v{velocity}.wav"
                subprocess.run(["ffmpeg","-v","error","-y","-i",str(raw),"-t","6",
                    "-ar","22050","-c:a","pcm_s16le",str(OUT/name)],check=True)
                entries.append({"file": name, "source": url, "source_sha256": sha(data),
                    "license": "CC0-1.0", "credit": "Versilian Studios, VCSL, Grand Piano Steinway B",
                    "sha256": sha((OUT/name).read_bytes()),
                    "modifications": "Resampled to 22050 Hz PCM16 and trimmed to 6 seconds; stereo retained."})
    MANIFEST.write_text(json.dumps(entries,indent=2,ensure_ascii=False)+"\n")

if __name__ == "__main__":
    main()
