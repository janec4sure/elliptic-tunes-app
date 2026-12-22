"""Build the optional CC0 VCSL pipe organ pack. Requires ffmpeg and network."""
import hashlib
import json
import pathlib
import struct
import subprocess
import tempfile
import urllib.parse
import urllib.request

REV = "c1ea7bcc3c7309650ab0da9d15c9cd1fbc4a4c7e"
BASE = f"https://raw.githubusercontent.com/sgossner/VCSL/{REV}/"
PACK = "organ-keys"
ROOT = "Aerophones/Edge-blown Aerophones/Pipe Organ/"


def sha(data):
    return hashlib.sha256(data).hexdigest()


def main():
    manifest = pathlib.Path("SAMPLE_LICENSES.json")
    entries = [e for e in json.loads(manifest.read_text()) if not e.get("file","").startswith("pipe-organ-")]
    files = {}
    with tempfile.TemporaryDirectory() as temp:
        raw, wav = pathlib.Path(temp)/"raw.wav", pathlib.Path(temp)/"out.wav"
        for patch,folder,prefix in [("pipe-organ-quiet","Quiet","NT5_Man3Quiet_"),
                                    ("pipe-organ-full","Loud","Rode_Man3Open_")]:
            for label,note in [("C3","C3"),("Fs3","F#3"),("C4","C4"),("Fs4","F#4"),("C5","C5")]:
                suffix = "_rr1" if folder == "Quiet" else ""
                path = ROOT + folder + "/" + prefix + note + suffix + ".wav"
                url = BASE + urllib.parse.quote(path)
                source = urllib.request.urlopen(url,timeout=60).read()
                raw.write_bytes(source)
                subprocess.run(["ffmpeg","-v","error","-y","-i",str(raw),"-t","3",
                                "-ar","22050","-c:a","pcm_s16le",str(wav)],check=True)
                data = wav.read_bytes()
                name = f"{patch}-{label}.wav"
                files[name] = data
                entries.append({"file":name,"pack":PACK,"source":url,"source_sha256":sha(source),
                    "license":"CC0-1.0","credit":"Versilian Studios, VCSL Pipe Organ",
                    "sha256":sha(data),"modifications":"Resampled to 22050 Hz PCM16 and trimmed to 3 seconds."})
    data = bytearray(b"ETPACK1\n"+struct.pack(">I",len(files)))
    for name, wav in sorted(files.items()):
        key = name.encode()
        data += struct.pack(">I",len(key))+key+struct.pack(">I",len(wav))+wav
    pathlib.Path("sound-packs",PACK+".etpack").write_bytes(data)
    manifest.write_text(json.dumps(entries,indent=2,ensure_ascii=False)+"\n")
    print(len(data),sha(data))


if __name__ == "__main__":
    main()
