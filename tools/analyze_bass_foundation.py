#!/usr/bin/env python3
"""Analyze opt-in BassFoundationExportTest WAVs. Requires NumPy."""
import argparse
import json
import math
from pathlib import Path
import wave
import numpy as np


def db(value):
    return round(20 * math.log10(max(float(value), 1e-12)), 2)


def analyze(path):
    with wave.open(str(path), "rb") as wav:
        rate = wav.getframerate()
        samples = np.frombuffer(wav.readframes(wav.getnframes()), dtype="<i2").astype(float)
    stereo = samples.reshape(-1, 2) / 32768
    mono = stereo.mean(axis=1)
    side = (stereo[:, 0] - stereo[:, 1]) / 2
    # Exclude attack and release from the spectral measurement.
    steady = mono[rate // 5:rate * 7 // 10]
    spectrum = abs(np.fft.rfft(steady * np.hanning(len(steady)))) ** 2
    freq = np.fft.rfftfreq(len(steady), 1 / rate)
    pitch = int(path.stem.rsplit("-", 1)[1])
    fundamental = 440 * 2 ** ((pitch - 69) / 12)
    total = max(float(spectrum.sum()), 1e-24)
    peak_hz = float(freq[np.argmax(spectrum)])
    result = {
        "peakDbfs": db(abs(stereo).max()),
        "rmsDbfs": db(np.sqrt(np.mean(stereo ** 2))),
        "sideToMidDb": db(np.sqrt(np.mean(side ** 2) / max(np.mean(mono ** 2), 1e-24))),
        "maxAdjacentStep": round(float(abs(np.diff(stereo, axis=0)).max()), 6),
        "dominantFrequencyHz": round(peak_hz, 2),
        "energyBelow80HzDb": round(10 * math.log10(max(float(spectrum[freq < 80].sum()) / total, 1e-12)), 2),
    }
    if path.stem.startswith("reference-"):
        # Non-harmonic energy is a diagnostic proxy for aliasing, including window leakage.
        harmonic = np.maximum(1, np.round(freq / fundamental))
        on_harmonic = abs(freq - harmonic * fundamental) <= 8
        result["nonHarmonicResidualDb"] = round(10 * math.log10(max(float(spectrum[~on_harmonic].sum()) / total, 1e-12)), 2)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path)
    args = parser.parse_args()
    results = {p.name: analyze(p) for p in sorted(args.directory.glob("*.wav"))}
    if not results:
        parser.error("No WAV files found")
    (args.directory / "spectral.json").write_text(json.dumps(results, indent=2) + "\n")


if __name__ == "__main__":
    main()
