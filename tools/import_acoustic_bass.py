"""Build the optional CC0 VSCO 2 CE pizzicato bass pack."""
import hashlib
import json
import pathlib
import struct
import subprocess
import tempfile
import urllib.parse
import urllib.request

REV = "440300901dfe9275fd84e0b7763af1f8443ae62e"
BASE = f"https://raw.githubusercontent.com/sgossner/VSCO-2-CE/{REV}/"
PACK = "acoustic-bass"
ROOTS = ("E1", "A1", "C#2", "E2", "G#2", "B2")


def sha(data):
    return hashlib.sha256(data).hexdigest()


def main():
    licenses = pathlib.Path("SAMPLE_LICENSES.json")
    entries = [e for e in json.loads(licenses.read_text()) if not e.get("file", "").startswith("pizzicato-bass-")]
    files = {}
    with tempfile.TemporaryDirectory() as tmp:
        raw, out = pathlib.Path(tmp)/"source.wav", pathlib.Path(tmp)/"out.wav"
        for note in ROOTS:
            path = f"Strings/Solo Contrabass/Pizz/BKCtbss_Pizz_{note}_v1_rr1.wav"
            url = BASE + urllib.parse.quote(path)
            source = urllib.request.urlopen(url, timeout=60).read()
            raw.write_bytes(source)
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(raw), "-t", "3",
                            "-ar", "22050", "-c:a", "pcm_s16le", str(out)], check=True)
            data = out.read_bytes()
            name = "pizzicato-bass-" + note.replace("#", "s") + ".wav"
            files[name] = data
            entries.append(dict(file=name, pack=PACK, source=url, source_sha256=sha(source),
                                license="CC0-1.0", credit="Versilian Studios, VSCO 2 Community Edition",
                                sha256=sha(data), modifications="Resampled to 22050 Hz PCM16 and trimmed to 3 seconds."))
    pack = bytearray(b"ETPACK1\n" + struct.pack(">I", len(files)))
    for name, data in sorted(files.items()):
        key = name.encode()
        pack += struct.pack(">I", len(key)) + key + struct.pack(">I", len(data)) + data
    pathlib.Path("sound-packs", PACK + ".etpack").write_bytes(pack)
    manifest = pathlib.Path("sound-packs/manifest.json")
    specs = json.loads(manifest.read_text())
    specs[PACK] = dict(bytes=len(pack), sha256=sha(pack))
    manifest.write_text(json.dumps(specs, indent=2) + "\n")
    licenses.write_text(json.dumps(entries, indent=2, ensure_ascii=False) + "\n")
    print(len(pack), sha(pack))


if __name__ == "__main__":
    main()
