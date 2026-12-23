#!/usr/bin/env python3
"""Generate the original Phase 6 break and package the credited CC0 recording."""
import argparse, hashlib, json, math, random, struct, wave
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'shared/src/commonMain/composeResources/files/breaks'
RATE = 22050

def write_wave(path, channels, rate):
    with wave.open(str(path), 'wb') as f:
        f.setnchannels(2); f.setsampwidth(2); f.setframerate(rate)
        f.writeframes(b''.join(struct.pack('<hh', *(int(max(-1,min(1,v))*32767) for v in pair))
                               for pair in zip(*channels)))

def original():
    rng = random.Random(618)
    beat = 60/174
    n = round(8*beat*RATE)
    l, r = [0.0]*(n+RATE//2), [0.0]*(n+RATE//2)
    # Two bars of original synthesized break material, with independent room reflections.
    patterns = [
        ('kick', [0, 6, 10, 16, 22, 26], .84),
        ('snare', [4, 12, 20, 28], .68),
        ('ghost', [7, 15, 23, 30, 31], .22),
        ('hat', list(range(0,32,2)), .22)]
    for kind, steps, gain in patterns:
        for step in steps:
            start = round(step*beat/4*RATE)
            dur = {'kick':.24,'snare':.19,'ghost':.11,'hat':.09}[kind]
            phase, low = 0.0, 0.0
            amp = gain*(.84+.16*rng.random())
            for j in range(round(dur*RATE)):
                t = j/RATE
                noise = rng.uniform(-1,1)
                low += .12*(noise-low)
                bright = noise-low
                if kind == 'kick':
                    phase += 2*math.pi*(49+105*math.exp(-t*38))/RATE
                    v = math.sin(phase)*math.exp(-t*19)+.08*bright*math.exp(-t*90)
                elif kind in ('snare','ghost'):
                    phase += 2*math.pi*(178+30*math.exp(-t*45))/RATE
                    v = .32*math.sin(phase)*math.exp(-t*28)+.70*bright*math.exp(-t*25)
                else:
                    v = .55*bright*math.exp(-t*43)
                v *= amp*min(1,t*2500)
                idx = start+j
                l[idx] += v*.92; r[idx] += v*.92
                for delay, a, b in ((.013,.13,.07),(.027,.05,.15),(.041,.07,.05)):
                    k = idx+round(delay*RATE)
                    if k < len(l): l[k] += v*a; r[k] += v*b
    # Trim to a musical boundary; a short fade avoids a cut at the loop edge.
    for j in range(80):
        k = n-1-j
        l[k] *= j/80; r[k] *= j/80
    write_wave(OUT/'original-174.wav', (l[:n],r[:n]), RATE)

def main():
    OUT.mkdir(parents=True,exist_ok=True)
    original()
    parser = argparse.ArgumentParser()
    parser.add_argument('--recorded-wav', type=Path)
    args = parser.parse_args()
    if args.recorded_wav:
        raw = args.recorded_wav.read_bytes()
        name = b'eatme-108.wav'
        pack = b'ETPACK1\n'+struct.pack('>II',1,len(name))+name+struct.pack('>I',len(raw))+raw
        path = ROOT/'sound-packs/break-recordings.etpack'
        path.write_bytes(pack)
        print(len(pack), hashlib.sha256(pack).hexdigest())

if __name__ == '__main__': main()
