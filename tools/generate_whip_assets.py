#!/usr/bin/env python3
"""Generate the models and textures of the summoner's whips, and the icons of the marks they leave.

A whip is drawn in code from three box models (the format of ``JsonBoxModels``, built with the warrior weapons'
building blocks from ``generate_warrior_assets``) and a lash texture:

* ``<id>``: the handle, held in the fist, lying along -z from the grip at the origin; the lash starts at its tip;
* ``<id>_tip``: what flies at the end of the lash (a glowing bubble, a head...), pointing along -z;
* ``<id>_icon``: the handle with the lash coiled beside it, for the inventory and the ground;
* ``textures/item/whip/<id>_lash.png``: the lash, a strip 16 pixels round (four faces of 4) and 64 long that
  repeats along it; ``<id>_lash_glow.png`` holds what of it glows (drawn full bright, added).

``textures/effect/marks.png`` holds the icons of the marks (``MarkType``), 16 x 16 each, in a row, in pixel art
the game tints with each mark's colour: white and greys with a dark outline.

Usage:
    python3 tools/generate_whip_assets.py [--resources DIR]
"""

from __future__ import annotations

import argparse
import math
import random
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Callable

import generate_warrior_assets as warrior
from generate_armor_assets import MOD_ID, write_json, write_png
from generate_textures import Palette, Pixels

DEFAULT_RESOURCES = Path("src/main/resources")
LASH_ROUND = 16
LASH_LENGTH = 64
RGBA = tuple[int, int, int, int]
CLEAR: RGBA = (0, 0, 0, 0)


@dataclass(frozen=True)
class Whip:
    """One whip's assets: its handle, its tip, its inventory icon and its lash (painted, and what glows)."""

    id: str
    handle: Callable[[], warrior.Weapon]
    tip: Callable[[], warrior.Weapon]
    icon: Callable[[], warrior.Weapon]
    lash: Callable[[], Pixels]
    lash_glow: Callable[[], Pixels]


# ---------------------------------------------------------------------------------------------------------------
# Building blocks
# ---------------------------------------------------------------------------------------------------------------

def strip(fill: Callable[[int, int], RGBA]) -> Pixels:
    """A lash texture: ``fill(x, y)`` for every pixel, x round the lash (0..15), y along it (0..63)."""
    return [[fill(x, y) for x in range(LASH_ROUND)] for y in range(LASH_LENGTH)]


def coil(start: warrior.Point, material: str, loops: float = 1.6, count: int = 16, radius: float = 5.0,
         group: str = "body") -> tuple[list[warrior.Box], warrior.Point]:
    """A lash coiled in loops beside a handle (for the icon): short segments turning steadily round in the
    handle's flat (x/z) plane, the plane the inventory shows face on.

    Returns:
        The boxes, and where the coil ends (for the lash's tip).
    """
    circumference = 2.0 * math.pi * radius
    length = max(1, round(circumference * loops / count))
    turn = 360.0 * loops / count
    boxes: list[warrior.Box] = []
    x, y, z = start
    for index in range(count):
        angle = 90.0 + turn * index
        boxes.append(warrior.Box(group, material, (x - 0.5, y - 0.5, z - length), (1, 1, length), pivot=(x, y, z),
                                 rotation=(0.0, angle, 0.0)))
        radians = math.radians(angle)
        # A turn about y takes -z towards -x.
        x -= length * math.sin(radians)
        z -= length * math.cos(radians)
    return boxes, (x, y, z)


def mark_icon(pattern: list[str]) -> Pixels:
    """A 16 x 16 mark icon from rows of characters: ``#`` white, ``+`` light grey, ``-`` grey, ``.`` empty;
    every drawn pixel gets a dark outline round it."""
    shades = {"#": (255, 255, 255, 255), "+": (215, 215, 220, 255), "-": (160, 160, 170, 255)}
    if len(pattern) != 16 or any(len(row) != 16 for row in pattern):
        raise ValueError("a mark icon is 16 rows of 16 characters")
    pixels: Pixels = [[CLEAR] * 16 for _ in range(16)]
    for y, row in enumerate(pattern):
        for x, char in enumerate(row):
            if char in shades:
                pixels[y][x] = shades[char]
    outlined = [list(row) for row in pixels]
    for y in range(16):
        for x in range(16):
            if pixels[y][x][3]:
                continue
            near = any(0 <= x + dx < 16 and 0 <= y + dy < 16 and pixels[y + dy][x + dx][3]
                       for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            if near:
                outlined[y][x] = (24, 20, 36, 230)
    return outlined


# ---------------------------------------------------------------------------------------------------------------
# Bubble Tamer
# ---------------------------------------------------------------------------------------------------------------

TAMER_BRAID: Palette = ((150, 120, 96, 255), (112, 84, 64, 255), (78, 56, 42, 255), (44, 30, 22, 255))
TAMER_BLUE: Palette = ((200, 240, 255, 255), (110, 200, 245, 255), (52, 140, 210, 255), (24, 74, 140, 255))
TAMER_GLOW: Palette = ((240, 255, 255, 255), (170, 240, 255, 255), (100, 210, 250, 255), (50, 150, 220, 255))
TAMER_SHELL: Palette = ((240, 250, 255, 170), (200, 235, 255, 110), (150, 210, 245, 150), (90, 160, 220, 210))
TAMER_LASH: Palette = ((190, 235, 255, 210), (130, 205, 245, 180), (80, 160, 225, 190), (40, 100, 180, 220))


def braid(canvas: warrior.TextureCanvas, left: int, top: int, width: int, height: int) -> None:
    """Crossing light strands of a plaited leather grip."""
    scale = canvas.scale
    for ty in range(top * scale, (top + height) * scale):
        for tx in range(left * scale, (left + width) * scale):
            strand = ((tx + ty) // 3) % 4 == 0 or ((tx - ty) // 3) % 4 == 0
            if strand and canvas.pixels[ty][tx][3]:
                canvas.set_texel(tx, ty, warrior.art_style.lit(canvas.pixels[ty][tx], 0.25))


def tamer_handle_boxes() -> list[warrior.Box]:
    return [
        warrior.Box("body", "braid", (-1.0, -1.0, -9.0), (2, 2, 10), inflate=0.1),
        warrior.Box("body", "blue", (-1.5, -1.5, 1.0), (3, 3, 2)),
        warrior.Box("glow", "glow", (-0.5, -0.5, 3.0), (1, 1, 1), inflate=0.2),
        warrior.ring("body", "blue", -3.0),
        warrior.ring("body", "blue", -7.0),
        warrior.Box("body", "blue", (-1.5, -1.5, -11.0), (3, 3, 2)),
        warrior.Box("body", "braid", (-0.5, -0.5, -13.0), (1, 1, 2), inflate=0.15),
    ]


def tamer_materials() -> dict[str, warrior.Material]:
    return {
        "braid": warrior.Material(TAMER_BRAID, "wood", braid),
        "blue": warrior.Material(TAMER_BLUE, "metal"),
        "glow": warrior.Material(TAMER_GLOW, "gem"),
        "shell": warrior.Material(TAMER_SHELL, "glass"),
        "lash": warrior.Material(TAMER_LASH, "glass"),
    }


def bubble_tamer() -> warrior.Weapon:
    """Bubble Tamer: a plaited leather grip with blue fittings and a little glowing bead at its pommel."""
    return warrior.Weapon("bubble_tamer", tamer_handle_boxes(), tamer_materials(), atlas=(64, 64))


def bubble_tamer_tip() -> warrior.Weapon:
    """The Bubble Tamer's tip: a glowing bubble in a glass shell."""
    boxes = [
        warrior.Box("glow", "glow", (-1.0, -1.0, -3.0), (2, 2, 2), inflate=0.1),
        warrior.Box("glass", "shell", (-1.5, -1.5, -3.5), (3, 3, 3), inflate=0.3),
    ]
    return warrior.Weapon("bubble_tamer_tip", boxes, tamer_materials(), atlas=(32, 32), is_item=False)


def bubble_tamer_icon() -> warrior.Weapon:
    """The Bubble Tamer for the inventory: its handle with the soapy lash coiled beside it."""
    lash, (x, y, z) = coil((0.0, 0.0, -13.0), "lash")
    boxes = tamer_handle_boxes() + lash + [
        warrior.Box("glow", "glow", (x - 1.0, y - 1.0, z - 1.0), (2, 2, 2), inflate=0.1),
    ]
    return warrior.Weapon("bubble_tamer_icon", boxes, tamer_materials(), atlas=(64, 64), is_item=False)


def tamer_lash() -> Pixels:
    """A see-through soapy lash: pale blue, lighter at the edges of every face, with little bubbles inside."""
    rng = random.Random(41)
    bubbles = {(rng.randrange(16), rng.randrange(64)) for _ in range(18)}

    def fill(x: int, y: int) -> RGBA:
        face_x = x % 4
        base = (110, 200, 245, 150) if face_x in (1, 2) else (170, 228, 255, 185)
        for bx, by in bubbles:
            ring = abs(x - bx) + abs(y - by)
            if ring == 1 and (x - bx) * (y - by) == 0:
                return (235, 250, 255, 220)
        if (y // 8) % 2 == 0 and face_x == 1:
            return (150, 220, 250, 165)
        return base

    return strip(fill)


def tamer_lash_glow() -> Pixels:
    """What glows in the Bubble Tamer's lash: the rims of its bubbles and a faint thread down its middle."""
    rng = random.Random(41)
    bubbles = {(rng.randrange(16), rng.randrange(64)) for _ in range(18)}

    def fill(x: int, y: int) -> RGBA:
        for bx, by in bubbles:
            if abs(x - bx) + abs(y - by) == 1 and (x - bx) * (y - by) == 0:
                return (120, 200, 255, 255)
        if x % 4 == 2 and y % 6 < 3:
            return (40, 110, 170, 255)
        return CLEAR

    return strip(fill)


# ---------------------------------------------------------------------------------------------------------------
# Mark icons (MarkType order)
# ---------------------------------------------------------------------------------------------------------------

MARK_ICONS: list[list[str]] = [
    [  # BUBBLE: a bubble with a highlight
        "................", "......####......", "....##----##....", "...#--------#...", "..#---++-----#..",
        "..#--+##-----#..", ".#---+#-------#.", ".#------------#.", ".#------------#.", ".#------------#.",
        "..#----------#..", "..#---------+#..", "...#-------+#...", "....##----##....", "......####......",
        "................"],
    [  # SERPENT: an S of a snake with an eye
        "................", ".....######.....", "....##++++##....", "...##+#.........", "...##+..........",
        "....##+.........", ".....###++......", ".......###++....", ".........##+....", "..........##+...",
        "..........##+...", "....#....##+....", "....##++###.....", ".....######.....", "................",
        "................"],
    [  # JELLY: a jellyfish dome with tentacles
        "................", "......####......", "....##++++##....", "...#++----++#...", "..#+--------+#..",
        "..#----------#..", "..############..", "...#.#.##.#.#...", "...#.#.##.#.#...", "....#.#..#.#....",
        "....#.#..#.#....", "...#..#..#..#...", "...#...##...#...", "....#..##..#....", "................",
        "................"],
    [  # RAINBOW: three arcs
        "................", "................", ".....######.....", "...##++++++##...", "..#++------++#..",
        ".#+--######--+#.", ".#+-#......#-+#.", "#+-#........#-+#", "#+-#........#-+#", "#+-#........#-+#",
        "#+-#........#-+#", "................", "................", "................", "................",
        "................"],
    [  # ABYSSAL: a chain link and a hook
        "................", ".....####.......", "....#----#......", "....#-..-#......", "....#-..-#......",
        "....#----#......", ".....####.......", "......##........", ".....#++#.......", "....#+..+#......",
        "....#+..+#..#...", "....#+..+#.##...", ".....#++#.##....", "......#####.....", "................",
        "................"],
    [  # DRAGON: a flame
        "................", ".......#........", "......##........", "......#+#.......", ".....#++#..#....",
        ".....#+-+#.##...", "....#+--+##+#...", "...#+----++-#...", "...#+--##---#...", "..#+--#++#--+#..",
        "..#+-#++++#-+#..", "..#+-#+##+#-+#..", "...#+-####-+#...", "....##----##....", "......####......",
        "................"],
    [  # CELESTIAL: a four-pointed star
        "................", ".......##.......", ".......##.......", "......#++#......", "......#++#......",
        ".....#+--+#.....", "..####----####..", "##++--------++##", "##++--------++##", "..####----####..",
        ".....#+--+#.....", "......#++#......", "......#++#......", ".......##.......", ".......##.......",
        "................"],
    [  # HYDRA: three heads on necks
        "................", ".##.....##....##", "#++#...#++#..#+#", "#+-#...#+-#..#-#", ".#-#....#-#..#-.",
        "..#-#...#-#.#-#.", "...#-#..#-##-#..", "....#-#.#-#-#...", ".....#-##-#-#...", "......#----#....",
        "......#----#....", ".....#------#...", ".....#------#...", "......######....", "................",
        "................"],
    [  # WORLD_EATER: an eye in a maw
        "................", "...#.#.#..#.#...", "..#+#+#+##+#+#..", ".#++++++++++++#.", "#+---######---+#",
        "#+--#++++++#--+#", "#+-#++####++#-+#", "#+-#++#..#++#-+#", "#+-#++####++#-+#", "#+--#++++++#--+#",
        "#+---######---+#", ".#++++++++++++#.", "..#+#+#+##+#+#..", "...#.#.#..#.#...", "................",
        "................"],
    [  # DIVINE: a sun with a cross
        "................", ".......##.......", "..#....##....#..", "...#..####..#...", "....##++++##....",
        "...#++####++#...", "...#+#....#+#...", "####+#.##.#+####", "####+#.##.#+####", "...#+#....#+#...",
        "...#++####++#...", "....##++++##....", "...#..####..#...", "..#....##....#..", ".......##.......",
        "................"],
    [  # CHRONO: a clock face
        "................", ".....######.....", "...##++++++##...", "..#++---#---+#..", ".#+----#-----+#.",
        ".#+----#-----+#.", "#+-----#------+#", "#+-----####---+#", "#+------------+#", "#+------------+#",
        ".#+----------+#.", ".#+----------+#.", "..#++------++#..", "...##++++++##...", ".....######.....",
        "................"],
    [  # SOVEREIGN: a crown
        "................", "................", "..#....##....#..", ".#+#..#++#..#+#.", ".#+#..#++#..#+#.",
        ".#++##+--+##++#.", ".#+-++----++-+#.", ".#+----------+#.", ".#+--#-##-#--+#.", ".#+----------+#.",
        ".##############.", ".#++++++++++++#.", ".##############.", "................", "................",
        "................"],
    [  # PUPPET: a cross bar with strings
        "................", "..############..", "..#++++++++++#..", "..############..", "...#...##...#...",
        "...#...##...#...", "...#...##...#...", "...#...##...#...", "...#...##...#...", "..###.####.###..",
        "..#+#.#++#.#+#..", "..###.#++#.###..", "......####......", "................", "................",
        "................"],
]


# After the marks, the pieces drawn round them: a stack pip, a solid cell (time bars) and the focus reticle.
MARK_EXTRAS: list[list[str]] = [
    [  # PIP: a stack
        "................", "................", "................", "................", ".......##.......",
        "......####......", ".....######.....", "....########....", "....########....", ".....######.....",
        "......####......", ".......##.......", "................", "................", "................",
        "................"],
    ["################"] * 16,  # SOLID: bars
    [  # FOCUS: a reticle
        "................", ".###........###.", ".#............#.", ".#.....##.....#.", ".......##.......",
        ".......##.......", "................", ".##...####...##.", ".##...####...##.", "................",
        ".......##.......", ".......##.......", ".#.....##.....#.", ".#............#.", ".###........###.",
        "................"],
]


def marks_atlas() -> Pixels:
    """Every mark icon in a row (in MarkType order), then the extras."""
    icons = [mark_icon(pattern) for pattern in MARK_ICONS + MARK_EXTRAS]
    return [[pixel for icon in icons for pixel in icon[row]] for row in range(16)]


WHIPS: list[Whip] = [
    Whip("bubble_tamer", bubble_tamer, bubble_tamer_tip, bubble_tamer_icon, tamer_lash, tamer_lash_glow),
]


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES, help="resources folder to write into")
    return parser.parse_args(argv)


def write_model(assets: Path, weapon: warrior.Weapon) -> int:
    """Write one box model, its texture and (for an item) its item model. Returns how many files."""
    weapon.validate()
    warrior.pack(weapon)
    write_json(assets / "item_models" / f"{weapon.id}.json", warrior.geometry(weapon))
    write_png(assets / "textures" / "item" / f"{weapon.id}_model.png", warrior.texture(weapon))
    if weapon.is_item:
        write_json(assets / "models" / "item" / f"{weapon.id}.json", warrior.item_model(weapon))
        return 3
    return 2


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    assets = args.resources / "assets" / MOD_ID
    written = 0
    try:
        for whip in WHIPS:
            for build in (whip.handle, whip.tip, whip.icon):
                written += write_model(assets, build())
            write_png(assets / "textures" / "item" / "whip" / f"{whip.id}_lash.png", whip.lash())
            write_png(assets / "textures" / "item" / "whip" / f"{whip.id}_lash_glow.png", whip.lash_glow())
            written += 2
        if len(MARK_ICONS) != 13:
            raise ValueError(f"MarkType has 13 marks, got {len(MARK_ICONS)} icons")
        write_png(assets / "textures" / "effect" / "marks.png", marks_atlas())
        written += 1
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {written} files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
