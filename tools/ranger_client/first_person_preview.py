#!/usr/bin/env python3
"""First person check of the ranger weapons: are the player's hands on the grips?

``FirstPersonDump.java`` builds a first person frame with the mod's own pure code (model parser, animation
controller, ``WeaponPoseSolver``, ``ArmReach``) under a simulated hand pass (the game starts the hand's matrix stack
with the inverse camera rotation), once reading the grip anchors back into the drawing's space (the fix) and once
taking them as they are (the old reading). This script compiles and runs it and draws both frames side by side:
the weapon, the arms (skin colour), green markers where the grips are drawn and red ones where the hands end, which
must coincide.

Needs a JDK, numpy, Pillow and Gson (``GSON_JAR``, default the one shipped with Gradle).

Usage:
    python3 tools/ranger_client/first_person_preview.py [--out DIR] [--look YAW PITCH] [CASE ...]

A case is ``weapon:aim:draw[:left]``, for example ``soapshot:0:0`` or ``bubblewood_bow:1:1``. Without cases a
pistol, a rifle, a bow at full draw and a crossbow are drawn, at the hip and aimed.
"""

from __future__ import annotations

import argparse
import json
import math
import os
import subprocess
import sys
import tempfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

REPO = Path(__file__).resolve().parents[2]
SOURCES = REPO / "src/main/java/com/example/bubblegun"
RESOURCES = REPO / "src/main/resources"
GSON = os.environ.get("GSON_JAR", "/opt/gradle-8.14.3/lib/gson-2.10.jar")
NULLABLE = REPO / "src/preview/stubs/org/jetbrains/annotations/Nullable.java"
#: Geo classes that need the game to compile.
GAME_ONLY = ("GeoArmorRenderer", "GeoItemRenderer", "GeoRenderer.java", "GeoResources", "GeoStates",
             "VanillaArmorLayer")
SIZE = (480, 270)
FOV_DEGREES = 70.0
NEAR = 0.05
COLOURS = {
    "cutout": (150, 160, 178), "pearl": (220, 214, 236), "translucent": (150, 210, 235),
    "iridescent": (190, 170, 235), "emissive": (255, 200, 120), "channel": (120, 230, 240),
    "arm": (226, 176, 140), "arm_off": (206, 156, 124), "grip": (40, 230, 70), "hand": (240, 40, 40),
}
DEFAULT_CASES = ["soapshot:0:0", "soapshot:1:0", "bubble_carbine:0:0", "bubble_carbine:1:0",
                 "bubblewood_bow:0:0", "bubblewood_bow:0:1", "foam_repeater:0:0", "foam_repeater:1:0"]


def compile_dump(folder: Path) -> None:
    """Compile the dumper with the pure parts of the mod.

    Raises:
        RuntimeError: if javac fails.
    """
    sources = [str(path) for path in (SOURCES / "client/geo").glob("*.java")
               if not any(name in path.name for name in GAME_ONLY)]
    sources += [str(path) for path in (SOURCES / "client/anim").glob("*.java")]
    sources += [str(path) for path in (SOURCES / "client/ranger/logic").glob("*.java")]
    sources += [str(path) for path in (SOURCES / "ranger/core").glob("*.java")]
    sources += [str(NULLABLE), str(Path(__file__).with_name("FirstPersonDump.java"))]
    result = subprocess.run(["javac", "-proc:none", "-nowarn", "-d", str(folder), "-cp", GSON, *sources],
                            capture_output=True, text=True)
    if result.returncode != 0:
        raise RuntimeError("javac failed:\n" + result.stdout + result.stderr)


def dump(folder: Path, case: str, look: tuple[float, float], old: bool) -> dict:
    """One frame as quads in view space."""
    parts = case.split(":")
    weapon, aim, draw = parts[0], parts[1], parts[2]
    left = "1" if len(parts) > 3 and parts[3] == "left" else "0"
    out = folder / "frame.json"
    command = ["java", "-cp", f"{folder}{os.pathsep}{GSON}", "FirstPersonDump", str(RESOURCES), str(out), weapon,
               aim, draw, str(look[0]), str(look[1]), left, "1" if old else "0"]
    result = subprocess.run(command, capture_output=True, text=True)
    if result.returncode != 0:
        raise RuntimeError(f"dump of {case} failed:\n" + result.stdout + result.stderr)
    return json.loads(out.read_text(encoding="utf-8"))


def clip(polygon: list[list[float]]) -> list[list[float]]:
    """The part of a polygon in front of the near plane (z <= -NEAR)."""
    out: list[list[float]] = []
    for index, current in enumerate(polygon):
        previous = polygon[index - 1]
        inside_now = current[2] <= -NEAR
        inside_before = previous[2] <= -NEAR
        if inside_now != inside_before:
            t = (-NEAR - previous[2]) / (current[2] - previous[2])
            out.append([previous[i] + (current[i] - previous[i]) * t for i in range(3)])
        if inside_now:
            out.append(current)
    return out


def draw_frame(frame: dict) -> Image.Image:
    """Rasterises a frame with a depth buffer, flat shading and the hand pass's projection; the grip and hand
    markers go on top."""
    width, height = SIZE
    colour = np.zeros((height, width, 3), dtype=np.uint8)
    colour[:, :] = (34, 40, 58)
    depth = np.full((height, width), np.inf)
    focal = (height / 2) / math.tan(math.radians(FOV_DEGREES) / 2)
    light = np.array((0.3, 0.8, 0.5))
    markers = []
    ys, xs = np.mgrid[0:height, 0:width]
    for quad in frame["quads"]:
        points = clip(quad["p"])
        if len(points) < 3:
            continue
        kind = quad["kind"]
        if kind in ("grip", "hand"):
            markers.append((kind, points))
            continue
        world = np.array(points)
        normal = np.cross(world[1] - world[0], world[2] - world[0])
        length = np.linalg.norm(normal) or 1.0
        shade = 0.45 + 0.55 * abs(float(normal @ light) / length)
        fill = np.array(COLOURS.get(kind, (200, 200, 200))) * shade
        screen = np.stack([width / 2 + focal * world[:, 0] / -world[:, 2],
                           height / 2 - focal * world[:, 1] / -world[:, 2], -world[:, 2]], axis=1)
        for index in range(1, len(screen) - 1):
            _triangle(screen[0], screen[index], screen[index + 1], fill, colour, depth, xs, ys)
    image = Image.fromarray(colour)
    canvas = ImageDraw.Draw(image)
    for kind, points in markers:
        screen = [(width / 2 + focal * p[0] / -p[2], height / 2 - focal * p[1] / -p[2]) for p in points]
        canvas.polygon(screen, outline=COLOURS[kind], width=2 if kind == "grip" else 1)
    canvas.text((6, 4), frame["title"], fill=(255, 255, 255), font=ImageFont.load_default())
    return image


def _triangle(a, b, c, fill, colour, depth, xs, ys) -> None:
    """Fills one triangle (screen x, y and view depth per corner), nearer pixels winning."""
    left = max(0, int(math.floor(min(a[0], b[0], c[0]))))
    right = min(colour.shape[1] - 1, int(math.ceil(max(a[0], b[0], c[0]))))
    top = max(0, int(math.floor(min(a[1], b[1], c[1]))))
    bottom = min(colour.shape[0] - 1, int(math.ceil(max(a[1], b[1], c[1]))))
    if left > right or top > bottom:
        return
    area = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
    if abs(area) < 1e-9:
        return
    px = xs[top:bottom + 1, left:right + 1] + 0.5
    py = ys[top:bottom + 1, left:right + 1] + 0.5
    w0 = ((b[0] - px) * (c[1] - py) - (b[1] - py) * (c[0] - px)) / area
    w1 = ((c[0] - px) * (a[1] - py) - (c[1] - py) * (a[0] - px)) / area
    w2 = 1.0 - w0 - w1
    inside = (w0 >= 0) & (w1 >= 0) & (w2 >= 0)
    # Depth interpolated in 1/z so it is right under perspective.
    inverse = w0 / a[2] + w1 / b[2] + w2 / c[2]
    z = np.where(inside, 1.0 / np.where(inverse > 0, inverse, np.inf), np.inf)
    region = depth[top:bottom + 1, left:right + 1]
    nearer = inside & (z < region)
    region[nearer] = z[nearer]
    colour[top:bottom + 1, left:right + 1][nearer] = fill.astype(np.uint8)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    parser = argparse.ArgumentParser(description="Draw first person frames of ranger weapons with their hands.")
    parser.add_argument("cases", nargs="*", default=DEFAULT_CASES)
    parser.add_argument("--out", type=Path, default=Path("build/first-person"))
    parser.add_argument("--look", nargs=2, type=float, default=(35.0, -40.0), metavar=("YAW", "PITCH"),
                        help="camera turn under the hand pass, degrees (default: 35 -40)")
    args = parser.parse_args(argv)
    try:
        with tempfile.TemporaryDirectory() as temporary:
            folder = Path(temporary)
            compile_dump(folder)
            rows = []
            for case in args.cases:
                fixed = draw_frame(dump(folder, case, tuple(args.look), old=False))
                broken = draw_frame(dump(folder, case, tuple(args.look), old=True))
                row = Image.new("RGB", (SIZE[0] * 2 + 4, SIZE[1]), (0, 0, 0))
                row.paste(fixed, (0, 0))
                row.paste(broken, (SIZE[0] + 4, 0))
                rows.append(row)
    except (RuntimeError, OSError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    sheet = Image.new("RGB", (rows[0].width, sum(row.height + 4 for row in rows)), (0, 0, 0))
    y = 0
    for row in rows:
        sheet.paste(row, (0, y))
        y += row.height + 4
    args.out.mkdir(parents=True, exist_ok=True)
    target = args.out / "first_person.png"
    sheet.save(target)
    print(f"wrote {target}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
