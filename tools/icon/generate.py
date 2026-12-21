"""Generate the Elliptic Tunes vector mark and iOS icon on macOS."""
from pathlib import Path
import math, json, subprocess, tempfile

root = Path(__file__).resolve().parents[2]
def point(t):
    x, y = 27 * math.cos(t), 15 * math.sin(t)
    a = -0.42
    return (54 + x*math.cos(a)-y*math.sin(a), 54 + x*math.sin(a)+y*math.cos(a))
orbit = [point(2*math.pi*i/160) for i in range(161)]
wave = [(33+42*i/120, 54+8*math.sin(4*math.pi*i/120)*math.sin(math.pi*i/120)**0.7) for i in range(121)]
colors = json.loads((root / "design/colors.json").read_text())
background = "#" + colors["iconBackground"]
shapes = [(orbit, "#" + colors["iconOrbit"], 2.8), (wave, "#" + colors["evolutionLarge"], 3.2)]
def path(points):
    return "M" + " L".join(f"{x:.3f},{y:.3f}" for x,y in points)
paths = "\n".join(f'    <path android:fillColor="@android:color/transparent" android:strokeColor="{ "@color/token_icon_orbit" if color == "#" + colors["iconOrbit"] else "@color/token_evolution_large" }" android:strokeWidth="{width}" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="{path(points)}"/>' for points,color,width in shapes)
(root/"androidApp/src/main/res/drawable/icon_foreground.xml").write_text(f'''<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
{paths}
</vector>
''')
svg = "\n".join(f'<path d="{path(p)}" fill="none" stroke="{c}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"/>' for p,c,w in shapes)
(root/"tools/icon/mark.svg").write_text(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108"><rect width="108" height="108" fill="{background}"/>\n{svg}\n</svg>\n')
with tempfile.NamedTemporaryFile(mode="w",suffix=".json") as data:
    json.dump({"shapes": shapes, "background": background},data)
    data.flush()
    subprocess.run(["swift",str(root/"tools/icon/render.swift"),data.name,
        str(root/"iosApp/Assets.xcassets/AppIcon.appiconset/icon.png")],check=True)
