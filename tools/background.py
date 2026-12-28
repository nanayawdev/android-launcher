"""Draws our wallpapers: dark above, light below. They are grey, and the launcher gives some of them a tint.
Needs numpy and pillow. Run from the project folder: python tools/background.py"""
from pathlib import Path

import numpy as np
from PIL import Image

W, H = 540, 1200
OUT = Path(__file__).parent.parent / "app/src/main/res/drawable-nodpi"

y, x = np.mgrid[0:H, 0:W]
x = x / (W - 1)
y = y / (H - 1)


def smooth(low, high, v):
    t = np.clip((v - low) / (high - low), 0, 1)
    return t * t * t * (t * (t * 6 - 15) + 10)


def save(name, shade):
    # Rounding each dot up or down at random stops the slow greys from showing as stripes.
    levels = np.clip(shade, 0, 1) * 255 + np.random.default_rng(7).random(shade.shape) - 0.5
    file = OUT / f"{name}.webp"
    Image.fromarray(levels.round().clip(0, 255).astype("uint8")).convert("RGB").save(file, lossless=True, quality=100, method=6)
    print(f"{file.name} {file.stat().st_size / 1024:.0f} KB")


OUT.mkdir(exist_ok=True)

# The default, with one soft fold. Bend the picture a little, so no edge is a plain curve.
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

save("background", shade)

# Dunes: soft ridges, each one lighter and nearer than the last.
shade = np.full((H, W), 0.115)
for middle, rise, turns, start, soft, tone in (
    (0.560, 0.045, 1.15, 2.6, 0.050, 0.27),
    (0.630, 0.040, 1.35, 0.3, 0.030, 0.47),
    (0.705, 0.034, 1.05, 3.4, 0.018, 0.76),
):
    ridge = middle + rise * np.sin(np.pi * turns * x + start) + 0.4 * bend
    body = tone + 0.05 * np.exp(-np.clip(y - ridge, 0, 1) / 0.03) - 0.05 * smooth(0.0, 0.20, y - ridge)
    shade += (body - shade) * smooth(-soft, soft * 0.4, y - ridge)
save("dunes", shade)

# Moonrise: the top of a great pale disc, with a glow above its edge.
down = y * (H / W)
far = np.hypot(x - 0.62, down - 2.62) - 1.28
inside = smooth(-0.05, 0.012, -far)
glow = 0.115 + 0.30 * np.exp(-np.clip(far, 0, 9) / 0.16)
disc = 0.72 + 0.10 * np.exp(-np.clip(-far, 0, 9) / 0.07) - 0.04 * smooth(0.80, 1.0, y)
save("moonrise", glow + (disc - glow) * inside)

# Summit: a hill standing out of drifting cloud. Drawn like the others, so it's the light colours that show it by day.
chance = np.random.default_rng(21)


def rough(across, down, layers=5):
    """Cloudy noise from 0 to 1: a few layers of random dots, each finer and weaker than the last."""
    total = np.zeros((H, W))
    for layer in range(layers):
        size = (int(across * 2**layer) + 2, int(down * 2**layer) + 2)
        dots = Image.fromarray(chance.random(size[::-1]).astype("float32"))
        total += np.asarray(dots.resize((W, H), Image.Resampling.BICUBIC)) / 2**layer
    return (total - total.min()) / (total.max() - total.min())


jagged = np.interp(x[0], np.linspace(0, 1, 90), np.convolve(chance.random(94), np.ones(5) / 5, "valid"))
peak = 0.60 - 0.085 * np.exp(-(((x - 0.70) / 0.17) ** 2)) - 0.045 * np.exp(-(((x - 0.36) / 0.20) ** 2)) + 0.018 * (jagged - 0.5)
rock = 0.74 + 0.16 * (rough(5, 16) - 0.5)
shade = 0.115 + (rock - 0.115) * smooth(-0.0015, 0.0015, y - peak)
cloud = rough(3, 7, 6)
bank = smooth(0.0, 0.10, y - 0.545 - 0.09 * (cloud - 0.3) - 0.02 * np.sin(5 * x))
shade += (0.13 + 0.20 * cloud - shade) * bank
floor = smooth(0.0, 0.085, y - 0.645 - 0.13 * (rough(4, 8, 6) - 0.5))
shade += (0.80 - shade) * floor
save("summit", shade)

# The calabash: flat colours on plain paper, once for light colours and once for dark. Drawn big and made small, for clean edges.
from PIL import ImageDraw, ImageFilter

BIG = 3


def curve(*points, steps=40):
    """A smooth closed line through the points."""
    p = np.array(points, float)
    out = []
    for i in range(len(p)):
        a, b, c, d = p[i - 1], p[i], p[(i + 1) % len(p)], p[(i + 2) % len(p)]
        for t in np.linspace(0, 1, steps, endpoint=False):
            out.append(tuple(BIG * 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t**2 + (3 * b - a - 3 * c + d) * t**3)))
    return out


def leaf(draw, at, angle, length, colour):
    t = np.linspace(0, 1, 40)
    side = 0.17 * length * np.sin(np.pi * t**0.8)
    along = np.concatenate([t, t[::-1]]) * length
    across = np.concatenate([side, -side[::-1]])
    turn = np.radians(angle)
    draw.polygon([(BIG * (at[0] + a * np.sin(turn) + b * np.cos(turn)), BIG * (at[1] - a * np.cos(turn) + b * np.sin(turn))) for a, b in zip(along, across)], fill=colour)


def calabash(name, paper, top, corner, sun, body, dark_side, band, green, shadow):
    picture = Image.new("RGB", (W * BIG, H * BIG), paper)
    draw = ImageDraw.Draw(picture)
    draw.polygon(curve((330, -60), (350, 70), (440, 130), (452, 220), (560, 300), (640, 100), (600, -80)), fill=top)
    draw.polygon(curve((-60, 850), (40, 905), (62, 1000), (150, 1075), (190, 1260), (60, 1300), (-90, 1250)), fill=corner)
    draw.ellipse([BIG * v for v in (120, 215, 330, 425)], fill=sun)
    draw.ellipse([BIG * v for v in (150, 604, 400, 622)], fill=shadow)
    draw.line([(BIG * 272, BIG * 440), (BIG * 280, BIG * 330), (BIG * 300, BIG * 235)], fill=green, width=BIG * 4, joint="curve")
    for at, angle, length in (((300, 238), 14, 74), ((288, 292), 62, 80), ((286, 300), -48, 76), ((278, 350), 70, 84), ((277, 356), -62, 82)):
        leaf(draw, at, angle, length, green)
    shape = curve((248, 432), (300, 432), (296, 472), (352, 520), (346, 590), (276, 614), (206, 590), (200, 520), (254, 472))
    draw.polygon(shape, fill=body)
    # The far side and the carved band stay inside the calabash.
    inside = Image.new("L", picture.size)
    ImageDraw.Draw(inside).polygon(shape, fill=255)
    marks = picture.copy()
    pen = ImageDraw.Draw(marks)
    pen.polygon(curve((290, 420), (292, 480), (318, 540), (290, 620), (380, 630), (380, 420)), fill=dark_side)
    pen.rectangle([BIG * v for v in (190, 540, 370, 572)], fill=band)
    for left in range(190, 370, 20):
        pen.polygon([(BIG * left, BIG * 570), (BIG * (left + 10), BIG * 543), (BIG * (left + 20), BIG * 570)], fill=body)
    picture.paste(marks, mask=inside)
    file = OUT / f"{name}.webp"
    picture.resize((W, H), Image.Resampling.LANCZOS).save(file, quality=92, method=6)
    print(f"{file.name} {file.stat().st_size / 1024:.0f} KB")


calabash("calabash", "#FBF4EA", "#D58FA6", "#F6BE5B", "#F7DDB4", "#D98A4E", "#B9683A", "#7A3F28", "#2F8A73", "#E9DFD1")
calabash("calabash_dark", "#1D1D1D", "#5B3545", "#6B4E1E", "#33291C", "#C27A45", "#94532F", "#5E301F", "#2A7864", "#151515")
