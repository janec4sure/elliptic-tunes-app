"""Build the Atmospheric Voices pack from pinned CC BY 4.0 VocalSet recordings.

Requires ffmpeg and ffprobe. The measured MIDI pitches below were estimated
from the middle of each source vowel. Each is tuned to its nearest semitone.
"""
import hashlib
import json
import math
import pathlib
import struct
import subprocess
import tempfile
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]
REVISION = "c48ab544e94e9788fec11be52b365026bb4a017c"
BASE = f"https://raw.githubusercontent.com/mblackman/vocalset-vowel-voicebanks/{REVISION}/source/vocalset"
PACK = "atmospheric-voices"
# patch, output note, singer, vowel, measured MIDI, duration
VOICES = [
    ("voice-glint", "C5", "f1", "o", 72.11, 0.45),
    ("voice-bloom", "Db5", "f3", "a", 72.69, 3.0),
    ("voice-velvet", "C4", "m4", "u", 60.06, 3.0),
    ("voice-echo", "C4", "m2", "e", 59.66, 0.55),
]
def sha(data):
    return hashlib.sha256(data).hexdigest()

def main():
    entries = json.loads((ROOT / "SAMPLE_LICENSES.json").read_text())
    entries = [e for e in entries if e.get("pack") != PACK]
    files = {}
    with tempfile.TemporaryDirectory() as tmp:
        src, out = pathlib.Path(tmp)/"source.wav", pathlib.Path(tmp)/"out.wav"
        for patch, note, singer, vowel, midi, seconds in VOICES:
            url = f"{BASE}/{singer}_long_straight_{vowel}.wav"
            data = urllib.request.urlopen(url, timeout=60).read()
            src.write_bytes(data)
            duration = float(subprocess.check_output(["ffprobe", "-v", "error", "-show_entries",
                "format=duration", "-of", "default=nw=1:nk=1", str(src)]))
            start = max(0.0, duration/2 - seconds/2)
            rate = round(44100 * 2 ** ((round(midi)-midi)/12))
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", str(start), "-i", str(src),
                "-af", f"aresample=44100,asetrate={rate},aresample=22050",
                "-t", str(seconds), "-ac", "1", "-c:a", "pcm_s16le", str(out)], check=True)
            wav = out.read_bytes()
            filename = f"{patch}-{note}.wav"
            files[filename] = wav
            entries.append({"file": filename, "pack": PACK, "source": url, "source_sha256": sha(data),
                "license": "CC-BY-4.0", "sha256": sha(wav),
                "credit": "Wilkins, Seetharaman, Wahl and Pardo, VocalSet (ISMIR 2018)",
                "modifications": f"Selected {singer} vowel {vowel}; trimmed, tuned to {note}, converted to mono 22050 Hz PCM16."})
    data = bytearray(b"ETPACK1\n" + struct.pack(">I", len(files)))
    for name, wav in sorted(files.items()):
        encoded = name.encode()
        data += struct.pack(">I", len(encoded)) + encoded + struct.pack(">I", len(wav)) + wav
    (ROOT/"sound-packs"/f"{PACK}.etpack").write_bytes(data)
    manifest = ROOT/"sound-packs/manifest.json"
    packs = json.loads(manifest.read_text())
    packs[PACK] = {"bytes": len(data), "sha256": sha(data)}
    manifest.write_text(json.dumps(packs, indent=2)+"\n")
    (ROOT/"SAMPLE_LICENSES.json").write_text(json.dumps(entries, indent=2, ensure_ascii=False)+"\n")

if __name__ == "__main__":
    main()
