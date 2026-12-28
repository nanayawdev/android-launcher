"""Turns the free Hugeicons listed in icons.txt into Android drawables.
Each line there is our name, then theirs. Run from the project folder: python tools/icons.py"""
import re, urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

HERE = Path(__file__).parent
OUT = HERE.parent / "app/src/main/res/drawable"
SOURCE = "https://unpkg.com/@hugeicons/core-free-icons@4.5.2/dist/esm/{}Icon.js"
PART = re.compile(r'\["(\w+)", \{(.*?)\}\]', re.S)
VALUE = re.compile(r'(\w+): "([^"]*)"')

NUMBER = re.compile(r"[\s,]*([-+]?(?:\d+\.?\d*|\.\d+)(?:e[-+]?\d+)?)", re.I)
FLAG = re.compile(r"[\s,]*([01])")
COUNT = dict(M=2, L=2, H=1, V=1, C=6, S=4, Q=4, T=2, A=7, Z=0)


def absolute(path):
    """Writes every point as an exact position. Android drew some of the
    relative ones that follow a closed shape a little out of place."""
    out, at, x, y, start = [], 0, 0.0, 0.0, (0.0, 0.0)
    while at < len(path):
        if path[at] in " ,\n":
            at += 1
            continue
        command = path[at]
        at += 1
        kind = command.upper()
        if kind == "Z":
            out.append("Z")
            x, y = start
            continue
        while True:
            values = []
            for i in range(COUNT[kind]):
                match = (FLAG if kind == "A" and i in (3, 4) else NUMBER).match(path, at)
                values.append(float(match[1]))
                at = match.end()
            if command.islower():
                if kind == "H":
                    values[0] += x
                elif kind == "V":
                    values[0] += y
                elif kind == "A":
                    values[5] += x
                    values[6] += y
                else:
                    values = [v + (y if i % 2 else x) for i, v in enumerate(values)]
            if kind == "H":
                x = values[0]
            elif kind == "V":
                y = values[0]
            else:
                x, y = values[-2:]
            if kind == "M":
                start = x, y
            out.append(kind + ",".join(f"{v:.3f}".rstrip("0").rstrip(".") for v in values))
            if not NUMBER.match(path, at):
                break
            if kind == "M":
                kind, command = "L", "l" if command == "m" else "L"
    return "".join(out)


def outline(kind, v):
    """The shape as a path."""
    n = lambda key: float(v.get(key, 0))
    if kind == "path":
        return v["d"]
    if kind == "line":
        return f"M{n('x1')} {n('y1')}L{n('x2')} {n('y2')}"
    if kind in ("circle", "ellipse"):
        rx, ry = (n("r"), n("r")) if kind == "circle" else (n("rx"), n("ry"))
        return f"M{n('cx') - rx} {n('cy')}a{rx} {ry} 0 1 0 {2 * rx} 0a{rx} {ry} 0 1 0 {-2 * rx} 0Z"
    if kind == "rect":
        x, y, w, h = n("x"), n("y"), n("width"), n("height")
        r = min(n("rx") or n("ry"), w / 2, h / 2)
        if not r:
            return f"M{x} {y}h{w}v{h}h{-w}Z"
        return (f"M{x + r} {y}h{w - 2 * r}a{r} {r} 0 0 1 {r} {r}v{h - 2 * r}a{r} {r} 0 0 1 {-r} {r}"
                f"h{2 * r - w}a{r} {r} 0 0 1 {-r} {-r}v{2 * r - h}a{r} {r} 0 0 1 {r} {-r}Z")
    raise ValueError(f"can't draw a {kind}")


def make(line):
    ours, theirs = line.split()
    script = urllib.request.urlopen(SOURCE.format(theirs), timeout=40).read().decode()
    parts = PART.findall(script)
    if not parts or script.count("key:") != len(parts):
        raise ValueError("couldn't read every part")
    body = ""
    for kind, text in parts:
        v = dict(VALUE.findall(text))
        look = ""
        if v.get("fill", "none") != "none":
            look += ' android:fillColor="#FFFFFFFF"'
            if v.get("fillRule") == "evenodd":
                look += ' android:fillType="evenOdd"'
        if v.get("stroke", "none") != "none":
            look += f' android:strokeColor="#FFFFFFFF" android:strokeWidth="{v.get("strokeWidth", "1")}"'
            look += f' android:strokeLineCap="{v.get("strokeLinecap", "round")}" android:strokeLineJoin="{v.get("strokeLinejoin", "round")}"'
        if not look:
            raise ValueError("a part with no ink")
        body += f'\n    <path android:pathData="{absolute(outline(kind, v))}"{look} />'
    (OUT / f"ic_{ours}.xml").write_text(
        '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" '
        f'android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">{body}\n</vector>\n', newline="\n")


def attempt(line):
    for _ in range(4):
        try:
            return make(line)
        except Exception as error:
            last = error
    return f"{line}: {last}"


lines = (HERE / "icons.txt").read_text().splitlines()
with ThreadPoolExecutor(8) as pool:
    problems = [p for p in pool.map(attempt, lines) if p]
print(len(lines) - len(problems), "icons made", *problems, sep="\n")
