"""Build the Stage 4 CC0 sounds and packs from pinned VCSL recordings."""
import hashlib
import wave
import array
import json
import pathlib
import struct
import subprocess
import tempfile
import urllib.parse
import urllib.request

REVISION = "c1ea7bcc3c7309650ab0da9d15c9cd1fbc4a4c7e"
BASE = f"https://raw.githubusercontent.com/sgossner/VCSL/{REVISION}/"
ROOT = pathlib.Path("shared/src/commonMain/composeResources/files/samples")
PACKS = pathlib.Path("sound-packs")
SOURCES = {
    "upright-piano": ("organic-colors", {f"C{n}": f"Chordophones/Zithers/Upright Piano, Yamaha/Sustains/Upright1_Sus_C{n}_vl2_rr1.wav" for n in (3,4,5)}),
    "tenor-sax": ("organic-colors", {f"C{n}": f"Aerophones/Reed Aerophones/Tenor Saxophone/Non-Vibrato/BrettTenor_NV_Main_C{n}_vl2_rr1.wav" for n in (3,4,5)}),
    "harpsichord": ("organic-colors", {f"C{n}": f"Chordophones/Zithers/Harpsichord, Flemish/Sustains/Low/HarpsiRH_Low_Far_C{n}_rr1.wav" for n in (3,4,5)}),
    "xylophone": ("organic-colors", {f"C{n}": f"Idiophones/Struck Idiophones/Xylophone/Medium Mallets/Xylo_Medium_C{n}_pp_01_far.wav" for n in (4,5)}),
    "kit-kick": (None, {"C4": "Membranophones/Struck Membranophones/Bass Drum 1/BDrumNew_hit_v5_rr1_Sum.wav"}),
    "kit-snare": (None, {"C4": "Membranophones/Struck Membranophones/Snare Drum, Modern 1/Snare2_HitNS_v4_rr1_Mid.wav"}),
    "kit-hat": (None, {"C4": "Idiophones/Struck Idiophones/Hi-Hat Cymbal/HiHat_Close_rr1_Mid.wav"}),
    "kit-shaker": (None, {"C4": "Idiophones/Struck Idiophones/Shaker, Large/LShaker_Hit_rr1_Mid.wav"}),
    "clavisynth": (None, {f"C{n}": f"Electrophones/TX81Z/Clavisynth/Clavisynth_C{n}_vl2.wav" for n in (3,4,5)}),
    "glockenspiel": (None, {f"G{n}": f"Idiophones/Struck Idiophones/Glockenspiel/glock_medium_G{n}_01.wav" for n in (4,5)}),
    "fm-piano": ("digital-keys", {f"C{n}": f"Electrophones/TX81Z/FM Piano/FMPiano_C{n}_vl2.wav" for n in (3,4,5)}),
    "digital-piano": ("digital-keys", {f"C{n}": f"Electrophones/TX81Z/Piano 1/Piano 1_C{n}_vl2.wav" for n in (3,4,5)}),
    "hard-vibes": ("bells-and-mallets", {f"C{n}": f"Idiophones/Struck Idiophones/Vibraphone/Hard Mallets/Vibes_hard_C{n}_v2_rr1_Main.wav" for n in (3,5)}),
    "tubular-bells": ("bells-and-mallets", {"C3": "Idiophones/Struck Idiophones/Tubular Bells 1/chimes_C3_f_rr1.wav",
        "C4": "Idiophones/Struck Idiophones/Tubular Bells 1/chimes_C4_ff_rr2.wav"}),
}

def sha(data):
    return hashlib.sha256(data).hexdigest()

def main():
    entries = json.loads(pathlib.Path("SAMPLE_LICENSES.json").read_text())
    entries = [e for e in entries if not any(e.get("file", "").startswith(p+"-") for p in SOURCES)]
    packs = {}
    ROOT.mkdir(parents=True, exist_ok=True)
    PACKS.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory() as temp:
        for patch, (pack, roots) in SOURCES.items():
            for note, path in roots.items():
                url = BASE + urllib.parse.quote(path)
                data = urllib.request.urlopen(url, timeout=60).read()
                raw = pathlib.Path(temp)/"source.wav"
                out = pathlib.Path(temp)/"output.wav"
                raw.write_bytes(data)
                subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(raw), "-t", "3",
                                "-ar", "22050", "-c:a", "pcm_s16le", str(out)], check=True)
                if patch.startswith("kit-"):
                    with wave.open(str(out), "rb") as wav_in:
                        params = wav_in.getparams()
                        pcm = array.array("h", wav_in.readframes(wav_in.getnframes()))
                    channels = params.nchannels
                    first = next((i//channels for i, v in enumerate(pcm) if abs(v) > 160), 0)
                    first = max(0, first-12)
                    with wave.open(str(out), "wb") as wav_out:
                        wav_out.setparams(params)
                        wav_out.writeframes(pcm[first*channels:].tobytes())
                name = f"{patch}-{note}.wav"
                wav = out.read_bytes()
                if pack:
                    packs.setdefault(pack, {})[name] = wav
                else:
                    (ROOT/name).write_bytes(wav)
                entries.append({"file": name, "pack": pack, "source": url, "source_sha256": sha(data),
                                "license": "CC0-1.0", "credit": "Versilian Studios, VCSL",
                                "sha256": sha(wav), "modifications": "Resampled to 22050 Hz PCM16 and trimmed to 3 seconds." +
                                (" Removed leading silence." if patch.startswith("kit-") else "")})
    manifest = {}
    for pack, files in packs.items():
        data = bytearray(b"ETPACK1\n" + struct.pack(">I", len(files)))
        for name, wav in sorted(files.items()):
            encoded = name.encode()
            data += struct.pack(">I", len(encoded)) + encoded + struct.pack(">I", len(wav)) + wav
        (PACKS/(pack+".etpack")).write_bytes(data)
        manifest[pack] = {"bytes": len(data), "sha256": sha(data)}
    (PACKS/"manifest.json").write_text(json.dumps(manifest, indent=2)+"\n")
    pathlib.Path("SAMPLE_LICENSES.json").write_text(json.dumps(entries, indent=2)+"\n")

if __name__ == "__main__":
    main()
