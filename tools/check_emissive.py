"""Check the three glowing cosmetics in the smoke driver's 9-night.png.

The smoke driver fixes its camera and pose. Relative regions tolerate different
window sizes; bright cyan/gold pixels must remain visible against the night.
Requires Pillow, also used by tools/samples.py.
"""

import argparse
import json
from PIL import Image


def check(path):
    image = Image.open(path).convert("RGB")
    width, height = image.size
    regions = {
        "crown": (0.47, 0.32, 0.54, 0.46),
        "wings": (0.41, 0.52, 0.59, 0.76),
        "wisp": (0.30, 0.32, 0.45, 0.56),
    }
    counts = {}
    for name, (x0, y0, x1, y1) in regions.items():
        pixels = image.crop((int(x0 * width), int(y0 * height), int(x1 * width), int(y1 * height))).get_flattened_data()
        if name == "wings":
            count = sum(r > 110 and g > 90 and b < g * 0.85 for r, g, b in pixels)
        else:
            count = sum(g > 110 and b > 100 and g > r * 1.15 and b > r * 1.15 for r, g, b in pixels)
        counts[name] = count
    # Scale the threshold with the screenshot area, not a particular resolution.
    # A presence-only threshold misses directional shading: the old vanilla
    # emissive shader left just ~250 bright crown pixels instead of ~680.
    # Require the known sample's glowing faces, not a few surviving highlights.
    scale = width * height / (854 * 480)
    minimum = {"crown": max(5, int(450 * scale)), "wings": max(5, int(600 * scale)), "wisp": max(5, int(900 * scale))}
    if any(counts[name] < minimum[name] for name in counts):
        raise AssertionError(f"Missing or shaded nighttime emission: {counts}; minimum={minimum}; {path}")
    return counts


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("screenshots", nargs="+")
    for path in parser.parse_args().screenshots:
        print(json.dumps({"path": path, "bright_pixels": check(path)}))
