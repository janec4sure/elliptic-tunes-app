# DnB Phase 1 measured baseline

Offline baseline captured from source revision `a4d6ec315dafb96b710e9e2281a033c757c00659`. See the [run instructions](dnb-phase-1-baseline-plan.md). Full WAVs and manifests are generated locally and kept outside Git.

| Preset | Seed | Seconds | LUFS | Peak dBFS | Correlation | Mono change dB | Host render s |
|---|---:|---:|---:|---:|---:|---:|---:|
| Atmospheric Liquid DnB | 101 | 154.48 | -13.94 | -1.90 | 0.9833 | -0.04 | 11.21 |
| Atmospheric Liquid DnB | 202 | 154.48 | -13.92 | -1.17 | 0.9854 | -0.03 | 11.03 |
| Atmospheric Liquid DnB | 303 | 154.48 | -14.04 | -1.72 | 0.9858 | -0.03 | 10.95 |
| Neuro DnB | 101 | 156.28 | -13.79 | -1.00 | 0.9994 | -0.00 | 11.54 |
| Neuro DnB | 202 | 156.28 | -13.85 | -1.00 | 0.9994 | -0.00 | 9.23 |
| Neuro DnB | 303 | 156.28 | -13.79 | -1.00 | 0.9994 | -0.00 | 10.59 |

## Findings and limits

- All six mixes had zero clipped PCM samples. Neuro showed very high channel correlation in these renders. Check perceived width during listening before deciding whether to change it.
- Host render wall times include WAV writing and concurrent build activity. They are not mobile CPU measurements. The manifest records the JVM heap limit, not peak usage.
- The analyzer also records crest factor and first-difference energy for each stem and mix. These are transient indicators. Compare attacks by ear to assess preservation.
- The offline render follows the phrase clock and Evolution scenes. It omits live transition fades and device latency.
- Physical CPU, peak memory and underrun profiling remain deferred. Phone listening and level-matched reference review remain open.

## Review record

| Preset | Seeds | Headphones | Phone speaker | Notes |
|---|---|---|---|---|
| Neuro DnB | 101, 202, 303 | Pending | Pending | Compare with Mefjus, *Sientelo*. |
| Atmospheric Liquid DnB | 101, 202, 303 | Pending | Pending | High Contrast, *Return of Forever* is a candidate. Confirm access and suitability. |
