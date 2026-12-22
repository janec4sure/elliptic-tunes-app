"""Make a mobile-sized keyboard from an imported SF2 pack.

Keep a representative root and three velocity layers, downsample to 22.05 kHz,
and trim one-shots to 2.5 seconds. This intentionally changes the source mapping.
Requires ffmpeg. Usage: compact_soundfont.py INPUT.json OUTPUT_DIRECTORY
"""
import argparse
import hashlib
import io
import json
import pathlib
import struct
import subprocess
import wave

from register_soundfonts import read_pack


def sha(data):
    return hashlib.sha256(data).hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("metadata",type=pathlib.Path)
    parser.add_argument("output",type=pathlib.Path)
    args = parser.parse_args()
    meta = json.loads(args.metadata.read_text())
    source = read_pack(args.metadata.with_suffix(".etpack").read_bytes())
    zones = meta["zones"]
    roots = sorted({z["root"] for z in zones if 36 <= z["root"] <= 88})
    if not roots:
        raise ValueError("No keyboard roots")
    chosen = []
    for i,root in enumerate(roots):
        candidates = [z for z in zones if z["root"] == root]
        for low,high in [(0,49),(50,94),(95,127)]:
            target = (low+high)//2
            z = min(candidates,key=lambda x: abs(sum(x["velocityRange"])/2-target))
            label = f"N{root}_v{low}"
            raw = source[f'{meta["id"]}-{z["label"]}.wav']
            wav = subprocess.run(["ffmpeg","-v","error","-i","pipe:0","-t","2.5",
                "-ar","22050","-c:a","pcm_s16le","-f","wav","pipe:1"],
                input=raw,stdout=subprocess.PIPE,check=True).stdout
            # Rewrite the streaming WAV header with a finite data length.
            with wave.open(io.BytesIO(wav),"rb") as inp:
                params = inp.getparams()
                pcm = inp.readframes(22050*3)
            out = io.BytesIO()
            with wave.open(out,"wb") as w:
                w.setparams((params.nchannels,params.sampwidth,params.framerate,0,"NONE","not compressed"))
                w.writeframes(pcm)
            left = 0 if i == 0 else (roots[i-1]+root)//2+1
            right = 127 if i == len(roots)-1 else (root+roots[i+1])//2
            chosen.append(({"label":label,"root":root,"keyRange":[left,right],
                            "velocityRange":[low,high],"loop":None},out.getvalue()))
    pack = bytearray(b"ETPACK1\n"+struct.pack(">I",len(chosen)))
    for zone,wav in sorted(chosen,key=lambda pair: pair[0]["label"]):
        key = f'{meta["id"]}-{zone["label"]}.wav'.encode()
        pack += struct.pack(">I",len(key))+key+struct.pack(">I",len(wav))+wav
    args.output.mkdir(parents=True,exist_ok=True)
    (args.output/(meta["id"]+".etpack")).write_bytes(pack)
    meta.update(zones=[z for z,_ in chosen],bytes=len(pack),sha256=sha(pack),
                conversion="Selected keyboard roots and three velocity layers; resampled to 22050 Hz and trimmed to 2.5 seconds.")
    (args.output/(meta["id"]+".json")).write_text(json.dumps(meta,indent=2)+"\n")
    print(len(pack),sha(pack))


if __name__ == "__main__":
    main()
