# Color tokens

Edit `colors.json` to change the app palette. Run
`python3 tools/colors/generate.py` to regenerate Compose and Android tokens.
Run `python3 tools/icon/generate.py` on macOS to regenerate the app icon
artwork and iOS icon after changing its colors. Commit the generated files.

The dark surfaces and coral controls follow the three ascending waveform
mark. Melody uses coral, bass uses teal, harmony uses peach, and drums use
amber. Arrangement sections use separate muted colors so their white labels
remain readable. Evolution moves from dark neutral colors through teal as
the amount of change increases.

The icon geometry lives in `tools/icon/generate.py`. The generated artwork
is shared by the player header and the platform icons.
