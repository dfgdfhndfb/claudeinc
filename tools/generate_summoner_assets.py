#!/usr/bin/env python3
"""Generate the assets of the summoner expansion: crafting materials, summoner weapons, their minions, the wild
bubble creatures and the summoner accessories.

Item icons are drawn as 16x16 pixel art and repainted in the shared hand-painted RPG style (``art_style``);
item models are plain ``item/generated`` models. Entity textures are painted on the box layouts of the
creatures' rigs (``client/anim/motion`` in the mod).

Usage:
    python3 tools/generate_summoner_assets.py [--resources DIR]
"""

from __future__ import annotations

import argparse
import math
import sys
from pathlib import Path
from typing import Callable

import art_style
from generate_armor_assets import MOD_ID, write_json, write_png
from generate_textures import OUTLINE, RGBA, WHITE, Canvas, Pixels

DEFAULT_RESOURCES = Path("src/main/resources")
TRANSPARENT: RGBA = (0, 0, 0, 0)


# ---------------------------------------------------------------------------------------------------------------
# Pixel-art helpers
# ---------------------------------------------------------------------------------------------------------------

def shade(color: RGBA, amount: float) -> RGBA:
    """Darker (positive amount) or lighter (negative amount) version of a colour, alpha kept."""
    if amount >= 0.0:
        return art_style.shaded(color, amount)
    return art_style.lit(color, -amount)


def ball(canvas: Canvas, cx: float, cy: float, radius: float, color: RGBA, squash: float = 1.0) -> None:
    """A filled ball lit from the top left: light rim at the upper left, shadow at the lower right."""
    for y in range(canvas.size):
        for x in range(canvas.size):
            dx = x + 0.5 - cx
            dy = (y + 0.5 - cy) / squash
            distance = math.hypot(dx, dy)
            if distance > radius:
                continue
            facing = -(dx + dy) / max(radius, 1e-6)
            canvas.set(x, y, shade(color, -0.35 * facing) if facing > 0 else shade(color, 0.3 * -facing))


def line(canvas: Canvas, points: list[tuple[int, int]], color: RGBA) -> None:
    """Set a list of pixels."""
    for x, y in points:
        canvas.set(x, y, color)


def shard(canvas: Canvas, x: int, bottom: int, height: int, width: int, light: RGBA, dark: RGBA) -> None:
    """An upright crystal shard with a pointed top: lit left half, darker right half."""
    for row in range(height):
        y = bottom - row
        taper = width if row < height - width // 2 - 1 else max(1, width - 2 * (row - (height - width // 2 - 1)))
        start = x + (width - taper) // 2
        for column in range(taper):
            canvas.set(start + column, y, light if column < taper / 2 else dark)


# ---------------------------------------------------------------------------------------------------------------
# Crafting materials
# ---------------------------------------------------------------------------------------------------------------

def build_bubble_crystal() -> Pixels:
    """Bubble Crystal: a cluster of three cyan shards with a bubble caught in the biggest."""
    canvas = Canvas()
    shard(canvas, 2, 13, 6, 3, (150, 240, 250, 255), (60, 170, 210, 255))
    shard(canvas, 10, 13, 7, 3, (130, 225, 245, 255), (50, 150, 200, 255))
    shard(canvas, 5, 14, 12, 5, (190, 250, 255, 255), (70, 190, 225, 255))
    canvas.draw_soap_bubble(7.6, 8.0, 1.6, 0.8, 255, 90)
    canvas.rect(3, 14, 12, 14, (90, 110, 140, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(6, 5, WHITE)
    return canvas.pixels


def build_dense_foam() -> Pixels:
    """Dense Foam: a heavy lump of packed white foam, bluish in its folds."""
    canvas = Canvas()
    foam = (236, 244, 252, 255)
    for cx, cy, r in ((5.5, 9.5, 3.6), (10.5, 9.0, 3.4), (8.0, 6.0, 3.6), (8.5, 11.5, 3.2), (4.0, 12.0, 2.2),
                      (12.0, 12.2, 2.4)):
        ball(canvas, cx, cy, r, foam)
    line(canvas, [(7, 9), (8, 10), (10, 7), (5, 11)], (170, 196, 226, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(6, 4, WHITE)
    return canvas.pixels


def build_amber_essence() -> Pixels:
    """Amber Essence: a small round flask of fizzing amber liquid with a cork."""
    canvas = Canvas()
    ball(canvas, 8.0, 10.0, 4.6, (255, 170, 50, 255))
    for y in range(6, 15):
        for x in range(3, 13):
            if canvas.pixels[y][x][3] and y < 8:
                canvas.set(x, y, (255, 236, 200, 150))
    canvas.rect(7, 3, 8, 5, (220, 236, 244, 200))
    canvas.rect(6, 1, 9, 2, (150, 104, 60, 255))
    line(canvas, [(6, 11), (9, 12), (8, 9), (10, 10)], (255, 236, 150, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(5, 8, WHITE)
    return canvas.pixels


def build_rainbow_dust() -> Pixels:
    """Rainbow Dust: a little heap of glittering dust in every film colour."""
    canvas = Canvas()
    for y in range(9, 15):
        half = (y - 8) + 1
        for x in range(8 - half, 8 + half):
            if 0 <= x < 16:
                hue = ((x * 0.07 + y * 0.11) % 1.0)
                canvas.set(x, y, art_style.rainbow(hue, 0.42, 1.0))
    for x, y in ((3, 6), (12, 5), (8, 4), (5, 3), (11, 8)):
        canvas.set(x, y, art_style.rainbow((x + y) * 0.13, 0.4, 1.0))
    canvas.add_outline(OUTLINE)
    canvas.set(8, 9, WHITE)
    return canvas.pixels


def build_pearl_fragment() -> Pixels:
    """Pearl Fragment: a broken piece of a big pearl, glimmering mother-of-pearl."""
    canvas = Canvas()
    for y in range(3, 14):
        for x in range(3, 14):
            dx, dy = x + 0.5 - 8.0, y + 0.5 - 8.5
            if math.hypot(dx, dy) <= 5.2 and x + y <= 21 - (1 if x > 10 else 0) and not (x > 9 and y < 6):
                hue = (dx * 0.05 + dy * 0.04 + 0.55) % 1.0
                base = art_style.mix((246, 242, 250, 255), art_style.rainbow(hue, 0.25, 1.0), 0.35)
                canvas.set(x, y, shade(base, 0.25 * (dx + dy) / 6.0))
    line(canvas, [(10, 6), (11, 7), (11, 8), (12, 9)], (190, 180, 210, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(5, 5, WHITE)
    return canvas.pixels


def build_abyssal_gel() -> Pixels:
    """Abyssal Gel: a wobbling dark blue blob with glowing teal specks deep inside."""
    canvas = Canvas()
    ball(canvas, 8.0, 9.5, 5.2, (36, 52, 120, 255), squash=0.85)
    ball(canvas, 6.0, 6.0, 2.0, (52, 74, 150, 255))
    for x, y in ((6, 10), (10, 8), (9, 12), (7, 8)):
        canvas.set(x, y, (100, 240, 230, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(5, 7, (180, 200, 255, 255))
    return canvas.pixels


def build_celestial_droplet() -> Pixels:
    """Celestial Droplet: a glowing drop of starlight, gold at the core, sky blue at the rim."""
    canvas = Canvas()
    for y in range(2, 15):
        for x in range(3, 13):
            dx, dy = x + 0.5 - 8.0, y + 0.5 - 10.0
            top = y < 10 and abs(dx) <= (y - 2) * 0.55
            if math.hypot(dx, dy) <= 4.3 or top:
                distance = math.hypot(dx, dy * 0.9)
                core = max(0.0, 1.0 - distance / 4.3)
                canvas.set(x, y, art_style.mix((120, 190, 255, 255), (255, 230, 140, 255), core))
    line(canvas, [(8, 9), (7, 10), (9, 10), (8, 11), (8, 8)], (255, 252, 230, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(6, 8, WHITE)
    return canvas.pixels


MATERIALS: dict[str, Callable[[], Pixels]] = {
    "bubble_crystal": build_bubble_crystal,
    "dense_foam": build_dense_foam,
    "amber_essence": build_amber_essence,
    "rainbow_dust": build_rainbow_dust,
    "pearl_fragment": build_pearl_fragment,
    "abyssal_gel": build_abyssal_gel,
    "celestial_droplet": build_celestial_droplet,
}


# ---------------------------------------------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------------------------------------------

def item_icons() -> dict[str, Callable[[], Pixels]]:
    """Every flat item icon of the expansion, by item id."""
    return dict(MATERIALS)


def generated_model(name: str) -> dict[str, object]:
    """A flat item model showing ``textures/item/<name>.png``."""
    return {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD_ID}:item/{name}"}}


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate the summoner expansion assets.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    assets = args.resources / "assets" / MOD_ID
    written = 0
    try:
        for name, build in item_icons().items():
            write_png(assets / "textures" / "item" / f"{name}.png", art_style.hd_icon(build()))
            write_json(assets / "models" / "item" / f"{name}.json", generated_model(name))
            written += 2
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {written} files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
