"""Turns the Phosphor icons listed in icons.txt into Android drawables.
Run from the project folder: python tools/icons.py"""
import re, urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

HERE = Path(__file__).parent
OUT = HERE.parent / "app/src/main/res/drawable"
SOURCE = "https://raw.githubusercontent.com/phosphor-icons/core/2b75f3ad12b420c9504ef05df8d2564a28f8500e/assets/regular/{}.svg"


def make(name):
    svg = urllib.request.urlopen(SOURCE.format(name), timeout=40).read().decode()
    paths = re.findall(r'<path d="([^"]+)"\s*/>', svg)
    if not paths or svg.count("<path") != len(paths) or re.search("<(rect|circle|line|poly)", svg):
        raise ValueError(f"{name}: not made of plain paths")
    body = "".join(f'\n    <path android:fillColor="#FFFFFFFF" android:pathData="{p}" />' for p in paths)
    (OUT / f"ph_{name.replace('-', '_')}.xml").write_text(
        '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" '
        f'android:height="24dp" android:viewportWidth="256" android:viewportHeight="256">{body}\n</vector>\n', newline="\n")


def attempt(name):
    for _ in range(4):
        try:
            return make(name)
        except Exception as error:
            last = error
    return f"{name}: {last}"


names = (HERE / "icons.txt").read_text().split()
with ThreadPoolExecutor(8) as pool:
    problems = [p for p in pool.map(attempt, names) if p]
print(len(names) - len(problems), "icons made", *problems, sep="\n")
