#!/usr/bin/env python3
"""Measure exported baseline WAVs using only the Python standard library."""
import argparse
import array
import json
import math
import sys
import wave
from pathlib import Path

try:
    import numpy as np
except ImportError:
    np = None


def db(value):
    return round(20 * math.log10(value), 2) if value > 0 else None


def measure(path):
    peak = energy = mono = cross = left = right = diff = 0.0
    count = clipped = 0
    previous = (0.0, 0.0)
    with wave.open(str(path), "rb") as wav:
        if wav.getnchannels() != 2 or wav.getsampwidth() != 2 or wav.getcomptype() != "NONE":
            raise ValueError("Expected stereo 16-bit PCM")
        rate = wav.getframerate()
        while data := wav.readframes(8192):
            if np is not None:
                samples = np.frombuffer(data, dtype="<i2").reshape(-1, 2)
                clipped += int(np.count_nonzero(np.abs(samples.astype(np.int32)) >= 32767))
                values = samples.astype(np.float64) / 32768
                l, r = values[:, 0], values[:, 1]
                peak = max(peak, float(np.max(np.abs(values))))
                left += float(np.sum(l*l))
                right += float(np.sum(r*r))
                cross += float(np.sum(l*r))
                mono += float(np.sum(((l+r)/2)**2))
                delta = np.diff(values, axis=0, prepend=np.array([previous]))
                diff += float(np.sum(delta*delta))
                previous = tuple(values[-1])
                count += len(values)
                continue
            samples = array.array("h", data)
            if sys.byteorder != "little":
                samples.byteswap()
            for i in range(0, len(samples), 2):
                l, r = samples[i] / 32768, samples[i + 1] / 32768
                peak = max(peak, abs(l), abs(r))
                clipped += int(abs(samples[i]) >= 32767) + int(abs(samples[i + 1]) >= 32767)
                left += l*l
                right += r*r
                cross += l*r
                mono += ((l+r)/2)**2
                diff += (l-previous[0])**2 + (r-previous[1])**2
                previous = l, r
                count += 1
    if not count:
        raise ValueError("Empty WAV")
    energy = (left+right)/2
    rms = math.sqrt(energy/count)
    return {
        "frames": count, "sampleRate": rate, "seconds": round(count/rate, 3),
        "samplePeakDbfs": db(peak), "rmsDbfs": db(rms), "clippedSamples": clipped,
        "correlation": round(cross/math.sqrt(left*right), 4) if left*right else None,
        "monoFoldChangeDb": round(10*math.log10(mono/energy), 2) if mono and energy else None,
        "crestDb": db(peak/rms) if rms else None,
        "firstDifferenceRmsDbfs": db(math.sqrt(diff/(2*count))),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path)
    args = parser.parse_args()
    folders = sorted(p.parent for p in args.directory.glob("*/manifest.json"))
    if not folders:
        parser.error("No baseline manifests found")
    for folder in folders:
        results = {p.stem: measure(p) for p in sorted(folder.glob("*.wav"))}
        (folder / "measurements.json").write_text(json.dumps(results, indent=2) + "\n")


if __name__ == "__main__":
    main()
