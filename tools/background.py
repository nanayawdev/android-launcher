"""Draws the home screen's background: dark above, light below, with one soft fold.
Needs numpy and pillow. Run from the project folder: python tools/background.py"""
from pathlib import Path

import numpy as np
from PIL import Image

W, H = 540, 1200
OUT = Path(__file__).parent.parent / "app/src/main/res/drawable-nodpi/background.webp"

y, x = np.mgrid[0:H, 0:W]
x = x / (W - 1)
y = y / (H - 1)


def smooth(low, high, v):
    t = np.clip((v - low) / (high - low), 0, 1)
    return t * t * t * (t * (t * 6 - 15) + 10)


# Bend the picture a little, so no edge is a plain curve.
bend = 0.010 * np.sin(7 * x + 5 * y) + 0.006 * np.sin(15 * x - 9 * y + 1.3)
edge = 0.665 - 0.105 * smooth(0.15, 1.0, x) + 0.018 * np.sin(np.pi * 2.1 * x + 0.4) + bend
soft = 0.075 + 0.055 * x
light = smooth(-0.55, 1.0, (y - edge) / soft)
shade = 0.115 + 0.68 * light

# The fold: dark right on its line, fading downwards slowly and upwards fast.
fold = 0.655 + 0.125 * np.sin(np.pi * (0.10 + 0.72 * x)) - 0.03 * x + bend * 0.6
gap = y - fold
strength = smooth(0.0, 0.25, x) * (1 - smooth(0.62, 0.98, x))
shade -= 0.20 * strength * np.where(gap > 0, np.exp(-gap / 0.010), np.exp(gap / 0.050)) * light
# A sheen above it, and a slow fall-off towards the bottom.
shade += 0.09 * np.exp(-(((x - 0.55) / 0.30) ** 2 + ((y - fold + 0.055) / 0.030) ** 2)) * light
shade -= 0.05 * smooth(0.80, 1.0, y)

# Rounding each dot up or down at random stops the slow greys from showing as stripes.
levels = np.clip(shade, 0, 1) * 255 + np.random.default_rng(7).random(shade.shape) - 0.5
OUT.parent.mkdir(exist_ok=True)
Image.fromarray(levels.round().clip(0, 255).astype("uint8")).convert("RGB").save(OUT, lossless=True, quality=100, method=6)
print(f"{OUT.stat().st_size / 1024:.0f} KB")
