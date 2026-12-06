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
# Shared pieces of the later whips
# ---------------------------------------------------------------------------------------------------------------

def scales(canvas: warrior.TextureCanvas, left: int, top: int, width: int, height: int) -> None:
    """Overlapping scales: a light rim along the lower edge of every scale in a staggered grid."""
    scale = canvas.scale
    size = 2 * scale
    for ty in range(top * scale, (top + height) * scale):
        for tx in range(left * scale, (left + width) * scale):
            row = (ty - top * scale) // size
            shift = (row % 2) * (size // 2)
            local_x = (tx - left * scale + shift) % size
            local_y = (ty - top * scale) % size
            base = canvas.pixels[ty][tx]
            if not base[3]:
                continue
            if local_y == size - 1 or (local_x == 0 and local_y > size // 2):
                canvas.set_texel(tx, ty, warrior.art_style.shaded(base, 0.35))
            elif local_y == 0:
                canvas.set_texel(tx, ty, warrior.art_style.lit(base, 0.3))


def veins(canvas: warrior.TextureCanvas, left: int, top: int, width: int, height: int) -> None:
    """Thin bright veins wandering over a face."""
    scale = canvas.scale
    for ty in range(top * scale, (top + height) * scale):
        for tx in range(left * scale, (left + width) * scale):
            wave = math.sin(tx * 0.45 + math.sin(ty * 0.3) * 2.0)
            base = canvas.pixels[ty][tx]
            if base[3] and abs(wave) < 0.12:
                canvas.set_texel(tx, ty, warrior.art_style.lit(base, 0.5))


def icon_with_coil(weapon_id: str, handle: list[warrior.Box], root_z: float, lash_material: str,
                   tip: Callable[[warrior.Point], list[warrior.Box]], materials: dict[str, warrior.Material],
                   loops: float = 1.6, radius: float = 5.0) -> warrior.Weapon:
    """A whip for the inventory: its handle, the lash coiled beside it from the handle's tip, and a small copy
    of its tip at the coil's end (``tip`` builds it at a point)."""
    lash, end = coil((0.0, 0.0, -root_z), lash_material, loops=loops, radius=radius)
    return warrior.Weapon(weapon_id, handle + lash + tip(end), materials, atlas=(64, 64), is_item=False)


def lash_pixels(fill: Callable[[int, int, int], RGBA]) -> Pixels:
    """A lash texture from ``fill(face, across, along)``: which of the four faces, the pixel across it (0..3) and
    along the lash (0..63)."""
    return strip(lambda x, y: fill(x // 4, x % 4, y))


# ---------------------------------------------------------------------------------------------------------------
# Serpent Lash
# ---------------------------------------------------------------------------------------------------------------

SERPENT_SCALE: Palette = ((90, 210, 190, 255), (40, 150, 140, 255), (22, 98, 96, 255), (10, 50, 52, 255))
SERPENT_GOLD: Palette = ((255, 238, 160, 255), (232, 192, 80, 255), (160, 118, 34, 255), (80, 52, 14, 255))
SERPENT_EYE: Palette = ((240, 255, 200, 255), (190, 255, 120, 255), (120, 230, 70, 255), (60, 160, 40, 255))
SERPENT_FANG: Palette = ((255, 255, 245, 255), (235, 230, 215, 255), (190, 182, 165, 255), (120, 110, 96, 255))


def serpent_materials() -> dict[str, warrior.Material]:
    return {
        "scale": warrior.Material(SERPENT_SCALE, "metal", scales),
        "gold": warrior.Material(SERPENT_GOLD, "metal"),
        "eye": warrior.Material(SERPENT_EYE, "gem"),
        "fang": warrior.Material(SERPENT_FANG, "pearl"),
    }


def serpent_handle_boxes() -> list[warrior.Box]:
    """A scaled grip in gold bands, a gold pommel holding a venom-green eye, a collar with two curled fangs."""
    return [
        warrior.Box("body", "scale", (-1.0, -1.0, -10.0), (2, 2, 11), inflate=0.1),
        warrior.ring("body", "gold", -2.0),
        warrior.ring("body", "gold", -6.0),
        warrior.Box("body", "gold", (-1.5, -1.5, 1.0), (3, 3, 2)),
        warrior.Box("glow", "eye", (-0.5, -0.5, 3.0), (1, 1, 1), inflate=0.2),
        warrior.Box("body", "gold", (-1.5, -1.5, -12.0), (3, 3, 2)),
        *warrior.segment_chain("body", "fang", (1.5, 0.0, -11.0), [2, 2], [-30.0, -75.0], [1, 1]),
        *warrior.segment_chain("body", "fang", (-1.5, 0.0, -11.0), [2, 2], [-30.0, -75.0], [1, 1]),
        warrior.Box("body", "scale", (-0.5, -0.5, -13.0), (1, 1, 1), inflate=0.15),
    ]


def serpent_lash_whip() -> warrior.Weapon:
    """Serpent Lash: a grip in dark turquoise scales and gold bands, gold fangs curling over its collar."""
    return warrior.Weapon("serpent_lash", serpent_handle_boxes(), serpent_materials(), atlas=(64, 64))


def serpent_head(at: warrior.Point, small: bool = False) -> list[warrior.Box]:
    """A snake's head pointing along -z from ``at``: scaled, a gold crest, glowing eyes and two fangs."""
    x, y, z = at
    if small:
        return [warrior.Box("body", "scale", (x - 1.0, y - 1.0, z - 2.0), (2, 2, 2)),
                warrior.Box("glow", "eye", (x - 0.5, y - 1.2, z - 1.5), (1, 1, 1), inflate=0.05)]
    return [
        warrior.Box("body", "scale", (x - 1.5, y - 1.0, z - 4.0), (3, 2, 4)),
        warrior.Box("body", "scale", (x - 1.0, y - 1.0, z - 5.0), (2, 2, 1)),
        warrior.Box("body", "gold", (x - 0.5, y - 1.8, z - 3.0), (1, 1, 3), inflate=0.05),
        warrior.Box("glow", "eye", (x - 1.9, y - 0.9, z - 3.5), (1, 1, 1), inflate=-0.1),
        warrior.Box("glow", "eye", (x + 0.9, y - 0.9, z - 3.5), (1, 1, 1), inflate=-0.1),
        warrior.Box("body", "fang", (x - 1.0, y + 1.0, z - 4.5), (1, 1, 1), inflate=-0.15),
        warrior.Box("body", "fang", (x, y + 1.0, z - 4.5), (1, 1, 1), inflate=-0.15),
    ]


def serpent_lash_tip() -> warrior.Weapon:
    """The Serpent Lash's tip: a snake's head with glowing eyes."""
    return warrior.Weapon("serpent_lash_tip", serpent_head((0.0, 0.0, 0.0)), serpent_materials(), atlas=(32, 32),
                          is_item=False)


def serpent_lash_icon() -> warrior.Weapon:
    return icon_with_coil("serpent_lash_icon", serpent_handle_boxes(), 13.0, "scale",
                          lambda end: serpent_head(end, small=True), serpent_materials())


def serpent_lash() -> Pixels:
    """Dark turquoise scales in staggered rows, a gold band every 16 pixels, a paler belly face."""
    def fill(face: int, across: int, along: int) -> RGBA:
        if along % 16 in (0, 1):
            return (232, 192, 80, 255) if along % 16 == 0 else (160, 118, 34, 255)
        if face == 2:
            return (150, 220, 190, 255) if along % 4 else (110, 190, 165, 255)
        row = along // 3
        local = (across + (row % 2) * 2) % 4
        if along % 3 == 2:
            return (14, 70, 70, 255)
        return (60, 175, 160, 255) if local in (1, 2) else (30, 125, 118, 255)

    return lash_pixels(fill)


def serpent_lash_glow() -> Pixels:
    """What glows: a venom-green seam down the belly and a spark in every gold band."""
    def fill(face: int, across: int, along: int) -> RGBA:
        if face == 2 and across in (1, 2) and along % 8 < 5:
            return (60, 200, 70, 255)
        if along % 16 == 0 and across == 1:
            return (180, 140, 40, 255)
        return CLEAR

    return lash_pixels(fill)


# ---------------------------------------------------------------------------------------------------------------
# Jellyfish Tendril
# ---------------------------------------------------------------------------------------------------------------

JELLY_BELL: Palette = ((235, 220, 255, 170), (200, 170, 255, 120), (150, 120, 235, 150), (100, 70, 200, 210))
JELLY_CORE: Palette = ((240, 250, 255, 255), (170, 235, 255, 255), (110, 180, 255, 255), (130, 100, 250, 255))
JELLY_PEARL: Palette = ((250, 245, 255, 255), (220, 210, 240, 255), (175, 160, 210, 255), (110, 95, 150, 255))
JELLY_BAND: Palette = ((180, 160, 255, 255), (120, 100, 220, 255), (76, 60, 160, 255), (36, 26, 90, 255))


def jelly_materials() -> dict[str, warrior.Material]:
    return {
        "bell": warrior.Material(JELLY_BELL, "glass"),
        "core": warrior.Material(JELLY_CORE, "gem"),
        "pearl": warrior.Material(JELLY_PEARL, "pearl", warrior.nacre),
        "band": warrior.Material(JELLY_BAND, "metal"),
        "tendril": warrior.Material(JELLY_BELL, "glass", veins),
    }


def jelly_handle_boxes() -> list[warrior.Box]:
    """A pearly grip in violet bands under a see-through jelly bell pommel with a glowing heart."""
    return [
        warrior.Box("body", "pearl", (-1.0, -1.0, -10.0), (2, 2, 10), inflate=0.05),
        warrior.ring("body", "band", -3.0),
        warrior.ring("body", "band", -7.0),
        warrior.Box("body", "band", (-1.5, -1.5, 0.0), (3, 3, 1)),
        warrior.Box("glow", "core", (-1.0, -1.0, 1.0), (2, 2, 2)),
        warrior.Box("glass", "bell", (-2.0, -2.0, 0.5), (4, 4, 3), inflate=0.2),
        warrior.Box("body", "band", (-1.5, -1.5, -12.0), (3, 3, 2)),
        warrior.Box("glass", "tendril", (-0.5, -0.5, -13.0), (1, 1, 1), inflate=0.15),
    ]


def jellyfish_tendril_whip() -> warrior.Weapon:
    """Jellyfish Tendril: a pearl grip in violet bands crowned with a little glowing jelly bell."""
    return warrior.Weapon("jellyfish_tendril", jelly_handle_boxes(), jelly_materials(), atlas=(64, 64))


def jelly_bell(at: warrior.Point, small: bool = False) -> list[warrior.Box]:
    """A small jellyfish swimming along -z from ``at``: a see-through bell, a glowing heart, trailing threads."""
    x, y, z = at
    if small:
        return [warrior.Box("glow", "core", (x - 0.5, y - 0.5, z - 1.5), (1, 1, 1)),
                warrior.Box("glass", "bell", (x - 1.0, y - 1.0, z - 2.0), (2, 2, 2), inflate=0.2)]
    return [
        warrior.Box("glow", "core", (x - 0.5, y - 0.5, z - 2.5), (1, 1, 1), inflate=0.2),
        warrior.Box("glass", "bell", (x - 1.5, y - 1.5, z - 3.5), (3, 3, 3), inflate=0.3),
        warrior.Box("glass", "tendril", (x - 1.5, y - 0.5, z - 0.5), (1, 1, 2), inflate=-0.2),
        warrior.Box("glass", "tendril", (x + 0.5, y - 0.5, z - 0.5), (1, 1, 2), inflate=-0.2),
        warrior.Box("glass", "tendril", (x - 0.5, y + 0.5, z - 0.5), (1, 1, 2), inflate=-0.2),
    ]


def jellyfish_tendril_tip() -> warrior.Weapon:
    return warrior.Weapon("jellyfish_tendril_tip", jelly_bell((0.0, 0.0, 0.0)), jelly_materials(), atlas=(32, 32),
                          is_item=False)


def jellyfish_tendril_icon() -> warrior.Weapon:
    return icon_with_coil("jellyfish_tendril_icon", jelly_handle_boxes(), 13.0, "tendril",
                          lambda end: jelly_bell(end, small=True), jelly_materials())


def jelly_lash() -> Pixels:
    """See-through violet flesh, paler towards the faces' edges, with darker pulse rings every 12 pixels."""
    def fill(face: int, across: int, along: int) -> RGBA:
        if along % 12 in (0, 1):
            return (150, 110, 240, 205)
        if across in (0, 3):
            return (220, 200, 255, 170)
        return (175, 145, 250, 130)

    return lash_pixels(fill)


def jelly_lash_glow() -> Pixels:
    """Blue and violet veins wandering down the lash, glowing spots in the pulse rings, sparks here and there."""
    rng = random.Random(77)
    sparks = {(rng.randrange(16), rng.randrange(64)) for _ in range(10)}

    def fill(x: int, y: int) -> RGBA:
        if (x, y) in sparks:
            return (230, 250, 255, 255)
        vein = int(1.5 + 1.4 * math.sin(y * 0.35 + (x // 4) * 1.7))
        if x % 4 == vein:
            return (80, 150, 255, 255) if (x // 4) % 2 == 0 else (150, 90, 255, 255)
        if y % 12 == 0 and x % 4 in (1, 2):
            return (120, 110, 255, 255)
        return CLEAR

    return strip(fill)


# ---------------------------------------------------------------------------------------------------------------
# Rainbow Catastrophe
# ---------------------------------------------------------------------------------------------------------------

RAINBOW_PEARL: Palette = ((255, 252, 255, 255), (232, 226, 246, 255), (190, 180, 215, 255), (120, 110, 150, 255))
RAINBOW_PRISM: Palette = ((255, 255, 255, 230), (220, 240, 255, 170), (200, 190, 255, 190), (150, 130, 230, 220))
RAINBOW_HEART: Palette = ((255, 255, 255, 255), (255, 220, 250, 255), (255, 160, 230, 255), (200, 110, 220, 255))
RAINBOW_BAND: Palette = ((255, 200, 240, 255), (240, 140, 210, 255), (180, 90, 170, 255), (100, 40, 100, 255))


def rainbow_materials() -> dict[str, warrior.Material]:
    return {
        "pearl": warrior.Material(RAINBOW_PEARL, "pearl", warrior.nacre),
        "prism": warrior.Material(RAINBOW_PRISM, "glass", warrior.rainbow_edge),
        "heart": warrior.Material(RAINBOW_HEART, "gem"),
        "band": warrior.Material(RAINBOW_BAND, "metal", warrior.rainbow_edge),
        "streak": warrior.Material(RAINBOW_PRISM, "soap"),
    }


def rainbow_handle_boxes() -> list[warrior.Box]:
    """A white pearl grip in rainbow bands, a prism pommel with a glowing heart, a prism collar."""
    return [
        warrior.Box("body", "pearl", (-1.0, -1.0, -10.0), (2, 2, 11), inflate=0.05),
        warrior.ring("body", "band", -2.5),
        warrior.ring("body", "band", -5.5),
        warrior.ring("body", "band", -8.5),
        warrior.Box("glow", "heart", (-0.5, -0.5, 1.5), (1, 1, 1), inflate=0.3),
        warrior.Box("glass", "prism", (-1.5, -1.5, 0.5), (3, 3, 3), pivot=(0.0, 0.0, 2.0), rotation=(0.0, 0.0, 45.0),
                    inflate=0.1),
        warrior.Box("glass", "prism", (-1.5, -1.5, -12.0), (3, 3, 2), pivot=(0.0, 0.0, -11.0),
                    rotation=(0.0, 0.0, 45.0)),
        warrior.Box("body", "pearl", (-0.5, -0.5, -13.0), (1, 1, 1), inflate=0.15),
    ]


def rainbow_catastrophe_whip() -> warrior.Weapon:
    """Rainbow Catastrophe: a white pearl grip in rainbow bands between two turned prisms."""
    return warrior.Weapon("rainbow_catastrophe", rainbow_handle_boxes(), rainbow_materials(), atlas=(64, 64))


def rainbow_star(at: warrior.Point, small: bool = False) -> list[warrior.Box]:
    """A prism star at the end of the lash: a turned glass cube round a glowing heart, rays out of it."""
    x, y, z = at
    if small:
        return [warrior.Box("glow", "heart", (x - 1.0, y - 1.0, z - 2.0), (2, 2, 2), pivot=(x, y, z - 1.0),
                            rotation=(0.0, 0.0, 45.0))]
    return [
        warrior.Box("glow", "heart", (x - 0.5, y - 0.5, z - 2.5), (1, 1, 1), inflate=0.3),
        warrior.Box("glass", "prism", (x - 1.5, y - 1.5, z - 3.5), (3, 3, 3), pivot=(x, y, z - 2.0),
                    rotation=(45.0, 0.0, 45.0), inflate=0.1),
        warrior.Box("glass", "streak", (x - 0.5, y - 2.5, z - 2.5), (1, 5, 1), inflate=-0.1),
        warrior.Box("glass", "streak", (x - 2.5, y - 0.5, z - 2.5), (5, 1, 1), inflate=-0.1),
    ]


def rainbow_catastrophe_tip() -> warrior.Weapon:
    return warrior.Weapon("rainbow_catastrophe_tip", rainbow_star((0.0, 0.0, 0.0)), rainbow_materials(),
                          atlas=(32, 32), is_item=False)


def rainbow_catastrophe_icon() -> warrior.Weapon:
    return icon_with_coil("rainbow_catastrophe_icon", rainbow_handle_boxes(), 13.0, "streak",
                          lambda end: rainbow_star(end, small=True), rainbow_materials())


def rainbow_lash() -> Pixels:
    """Layers of colour: the rainbow's hues running along the lash, each face a little ahead of the last, with
    pale glittering fragments."""
    rng = random.Random(5)
    glitter = {(rng.randrange(16), rng.randrange(64)) for _ in range(20)}

    def fill(x: int, y: int) -> RGBA:
        if (x, y) in glitter:
            return (255, 255, 255, 235)
        hue = ((y / 64.0) + (x // 4) * 0.08) % 1.0
        color = warrior.art_style.rainbow(hue, 0.55, 1.0)
        edge = x % 4 in (0, 3)
        return (*(warrior.art_style.lit(color, 0.2) if edge else color)[:3], 215)

    return strip(fill)


def rainbow_lash_glow() -> Pixels:
    """What glows: a bright thread of every colour down each face and the glittering fragments."""
    rng = random.Random(5)
    glitter = {(rng.randrange(16), rng.randrange(64)) for _ in range(20)}

    def fill(x: int, y: int) -> RGBA:
        if (x, y) in glitter:
            return (255, 255, 255, 255)
        if x % 4 in (1, 2):
            hue = ((y / 64.0) + (x // 4) * 0.08) % 1.0
            return warrior.art_style.rainbow(hue, 0.7, 0.75)
        return CLEAR

    return strip(fill)


# ---------------------------------------------------------------------------------------------------------------
# Abyssal Chainwhip
# ---------------------------------------------------------------------------------------------------------------

ABYSS_SILVER: Palette = ((176, 180, 196, 255), (112, 116, 134, 255), (66, 68, 84, 255), (28, 28, 38, 255))
ABYSS_DARK: Palette = ((92, 88, 110, 255), (54, 50, 70, 255), (32, 28, 46, 255), (14, 12, 22, 255))
ABYSS_VEIN: Palette = ((240, 200, 255, 255), (200, 130, 255, 255), (160, 90, 235, 255), (100, 40, 180, 255))
ABYSS_WRAP: Palette = ((110, 80, 140, 255), (72, 48, 98, 255), (44, 28, 64, 255), (20, 12, 30, 255))


def abyss_materials() -> dict[str, warrior.Material]:
    return {
        "silver": warrior.Material(ABYSS_SILVER, "metal", warrior.scratches),
        "dark": warrior.Material(ABYSS_DARK, "metal", warrior.scratches),
        "vein": warrior.Material(ABYSS_VEIN, "gem"),
        "wrap": warrior.Material(ABYSS_WRAP, "rubber"),
    }


def abyss_handle_boxes() -> list[warrior.Box]:
    """A heavy grip wrapped in violet cloth between dark silver collars, a spiked pommel with a violet core,
    the ring the chain hangs from."""
    return [
        warrior.Box("body", "wrap", (-1.5, -1.5, -9.0), (3, 3, 9), inflate=0.05),
        warrior.ring("body", "silver", -3.0, size=3, inflate=0.2),
        warrior.ring("body", "silver", -6.0, size=3, inflate=0.2),
        warrior.Box("body", "dark", (-2.0, -2.0, 0.0), (4, 4, 2)),
        warrior.Box("glow", "vein", (-1.0, -1.0, 2.0), (2, 2, 1), inflate=0.1),
        warrior.Box("body", "silver", (-0.5, -0.5, 2.5), (1, 1, 2), inflate=0.1),
        warrior.Box("body", "silver", (-2.5, -0.5, 0.5), (1, 1, 1), inflate=0.05),
        warrior.Box("body", "silver", (1.5, -0.5, 0.5), (1, 1, 1), inflate=0.05),
        warrior.Box("body", "dark", (-2.0, -2.0, -11.0), (4, 4, 2)),
        warrior.Box("glow", "vein", (-2.1, -0.5, -10.5), (1, 1, 1), inflate=-0.2),
        warrior.Box("glow", "vein", (1.1, -0.5, -10.5), (1, 1, 1), inflate=-0.2),
        warrior.Box("body", "silver", (-0.5, -1.5, -14.0), (1, 3, 3)),
    ]


def abyssal_chainwhip_whip() -> warrior.Weapon:
    """Abyssal Chainwhip: a heavy violet-wrapped grip in dark silver, a spiked pommel with a glowing core."""
    return warrior.Weapon("abyssal_chainwhip", abyss_handle_boxes(), abyss_materials(), atlas=(64, 64))


def abyss_blade(at: warrior.Point, small: bool = False) -> list[warrior.Box]:
    """The big sharp head of the chain: a dark silver spearhead with violet veins and two barbs."""
    x, y, z = at
    if small:
        return [warrior.Box("body", "silver", (x - 1.0, y - 0.5, z - 3.0), (2, 1, 3)),
                warrior.Box("glow", "vein", (x - 0.5, y - 0.6, z - 2.0), (1, 1, 1), inflate=-0.1)]
    return [
        warrior.Box("body", "dark", (x - 1.0, y - 1.0, z - 1.5), (2, 2, 2)),
        warrior.Box("body", "silver", (x - 2.0, y - 0.5, z - 5.0), (4, 1, 4)),
        warrior.Box("body", "silver", (x - 1.0, y - 0.5, z - 7.0), (2, 1, 2)),
        warrior.Box("body", "silver", (x - 0.5, y - 0.5, z - 8.0), (1, 1, 1), inflate=-0.1),
        warrior.Box("glow", "vein", (x - 0.5, y - 0.6, z - 6.5), (1, 1, 5), inflate=0.05),
        warrior.Box("body", "dark", (x - 3.0, y - 0.5, z - 3.0), (1, 1, 2), pivot=(x - 2.0, y, z - 2.0),
                    rotation=(0.0, -35.0, 0.0)),
        warrior.Box("body", "dark", (x + 2.0, y - 0.5, z - 3.0), (1, 1, 2), pivot=(x + 2.0, y, z - 2.0),
                    rotation=(0.0, 35.0, 0.0)),
    ]


def abyssal_chainwhip_tip() -> warrior.Weapon:
    return warrior.Weapon("abyssal_chainwhip_tip", abyss_blade((0.0, 0.0, 0.0)), abyss_materials(), atlas=(32, 32),
                          is_item=False)


def abyssal_chainwhip_icon() -> warrior.Weapon:
    return icon_with_coil("abyssal_chainwhip_icon", abyss_handle_boxes(), 14.0, "silver",
                          lambda end: abyss_blade(end, small=True), abyss_materials(), loops=1.4, radius=5.5)


def abyss_lash() -> Pixels:
    """Chain links: dark silver links 8 pixels long, every other one seen edge on, a dark joint between."""
    def fill(face: int, across: int, along: int) -> RGBA:
        link = along // 8
        local = along % 8
        if local == 7:
            return (20, 18, 28, 255)
        edge_on = (link + face) % 2 == 1
        if edge_on:
            return (130, 134, 152, 255) if across in (1, 2) else (40, 40, 52, 255)
        hole = across in (1, 2) and 2 <= local <= 4
        if hole:
            return (24, 20, 34, 255)
        return (170, 174, 190, 255) if local in (0, 1) else (100, 104, 122, 255)

    return lash_pixels(fill)


def abyss_lash_glow() -> Pixels:
    """Violet energy in the links' holes and a vein glowing at every joint."""
    def fill(face: int, across: int, along: int) -> RGBA:
        link = along // 8
        local = along % 8
        if (link + face) % 2 == 0 and across in (1, 2) and 2 <= local <= 4:
            return (170, 90, 255, 255)
        if local == 7 and across in (1, 2):
            return (110, 50, 200, 255)
        return CLEAR

    return lash_pixels(fill)


# ---------------------------------------------------------------------------------------------------------------
# Dragonheart Whip
# ---------------------------------------------------------------------------------------------------------------

DRAGON_SCALE: Palette = ((240, 110, 80, 255), (190, 50, 36, 255), (120, 24, 22, 255), (56, 10, 12, 255))
DRAGON_GOLD: Palette = ((255, 240, 170, 255), (240, 196, 80, 255), (176, 122, 30, 255), (90, 56, 12, 255))
DRAGON_EMBER: Palette = ((255, 250, 220, 255), (255, 220, 120, 255), (255, 150, 50, 255), (230, 80, 20, 255))
DRAGON_HORN: Palette = ((250, 240, 220, 255), (220, 200, 170, 255), (170, 146, 112, 255), (100, 80, 56, 255))


def dragon_materials() -> dict[str, warrior.Material]:
    return {
        "scale": warrior.Material(DRAGON_SCALE, "metal", scales),
        "gold": warrior.Material(DRAGON_GOLD, "metal"),
        "ember": warrior.Material(DRAGON_EMBER, "gem"),
        "horn": warrior.Material(DRAGON_HORN, "pearl"),
    }


def dragon_handle_boxes() -> list[warrior.Box]:
    """A red-scaled grip in gold, a gold claw gripping a glowing ember heart at the pommel, a collar of gold
    claws."""
    return [
        warrior.Box("body", "scale", (-1.0, -1.0, -10.0), (2, 2, 10), inflate=0.1),
        warrior.ring("body", "gold", -2.0),
        warrior.ring("body", "gold", -5.0),
        warrior.ring("body", "gold", -8.0),
        warrior.Box("body", "gold", (-1.5, -1.5, 0.0), (3, 3, 1)),
        warrior.Box("glow", "ember", (-1.0, -1.0, 1.0), (2, 2, 2), inflate=0.1),
        *warrior.segment_chain("body", "gold", (1.2, 1.2, 1.0), [2, 2], [-40.0, -110.0], [1, 1]),
        *warrior.segment_chain("body", "gold", (-1.2, 1.2, 1.0), [2, 2], [-40.0, -110.0], [1, 1]),
        warrior.Box("body", "gold", (-1.5, -1.5, -12.0), (3, 3, 2)),
        *warrior.segment_chain("body", "horn", (1.5, -1.0, -11.0), [2, 2], [-35.0, -80.0], [1, 1]),
        *warrior.segment_chain("body", "horn", (-1.5, -1.0, -11.0), [2, 2], [-35.0, -80.0], [1, 1]),
        warrior.Box("body", "scale", (-0.5, -0.5, -13.0), (1, 1, 1), inflate=0.15),
    ]


def dragonheart_whip_whip() -> warrior.Weapon:
    """Dragonheart Whip: a red-scaled grip in gold bands, a gold claw holding a glowing ember heart at its pommel,
    horns curving over its collar."""
    return warrior.Weapon("dragonheart_whip", dragon_handle_boxes(), dragon_materials(), atlas=(64, 64))


def dragon_head(at: warrior.Point, small: bool = False) -> list[warrior.Box]:
    """A dragon's head pointing along -z from ``at``: red scales, gold horns sweeping back, glowing eyes and a
    glowing maw."""
    x, y, z = at
    if small:
        return [warrior.Box("body", "scale", (x - 1.0, y - 1.0, z - 3.0), (2, 2, 3)),
                warrior.Box("glow", "ember", (x - 0.5, y - 0.2, z - 3.0), (1, 1, 1), inflate=-0.1)]
    return [
        warrior.Box("body", "scale", (x - 1.5, y - 1.5, z - 3.0), (3, 3, 3)),
        warrior.Box("body", "scale", (x - 1.0, y - 1.5, z - 6.0), (2, 1, 3)),
        warrior.Box("body", "scale", (x - 1.0, y + 0.5, z - 5.5), (2, 1, 3)),
        warrior.Box("glow", "ember", (x - 0.5, y - 0.5, z - 5.5), (1, 1, 3), inflate=-0.05),
        warrior.Box("glow", "ember", (x - 1.7, y - 1.2, z - 2.5), (1, 1, 1), inflate=-0.2),
        warrior.Box("glow", "ember", (x + 0.7, y - 1.2, z - 2.5), (1, 1, 1), inflate=-0.2),
        *warrior.segment_chain("body", "gold", (x - 1.0, y - 1.5, z - 1.0), [2, 2], [-150.0, -170.0], [1, 1]),
        *warrior.segment_chain("body", "gold", (x + 1.0, y - 1.5, z - 1.0), [2, 2], [-150.0, -170.0], [1, 1]),
        warrior.Box("body", "horn", (x - 0.5, y - 2.0, z - 4.0), (1, 1, 2), inflate=-0.1),
    ]


def dragonheart_whip_tip() -> warrior.Weapon:
    return warrior.Weapon("dragonheart_whip_tip", dragon_head((0.0, 0.0, 0.0)), dragon_materials(), atlas=(32, 32),
                          is_item=False)


def dragonheart_whip_icon() -> warrior.Weapon:
    return icon_with_coil("dragonheart_whip_icon", dragon_handle_boxes(), 13.0, "scale",
                          lambda end: dragon_head(end, small=True), dragon_materials())


def dragon_lash() -> Pixels:
    """Red scales in rows with a gold ridge down the back face and a darker seam on the belly where the heat
    shows through."""
    def fill(face: int, across: int, along: int) -> RGBA:
        if face == 0 and across in (1, 2):
            return (240, 196, 80, 255) if along % 4 < 2 else (176, 122, 30, 255)
        if face == 2 and across in (1, 2):
            return (90, 16, 12, 255)
        row = along // 3
        local = (across + (row % 2) * 2) % 4
        if along % 3 == 2:
            return (80, 14, 14, 255)
        return (210, 64, 44, 255) if local in (1, 2) else (150, 34, 28, 255)

    return lash_pixels(fill)


def dragon_lash_glow() -> Pixels:
    """What glows: the molten seam on the belly, flickering embers between the scales."""
    rng = random.Random(23)
    embers = {(rng.randrange(16), rng.randrange(64)) for _ in range(14)}

    def fill(x: int, y: int) -> RGBA:
        if x // 4 == 2 and x % 4 in (1, 2):
            return (255, 150, 40, 255) if y % 6 < 4 else (255, 210, 110, 255)
        if (x, y) in embers:
            return (255, 120, 30, 255)
        return CLEAR

    return strip(fill)


# ---------------------------------------------------------------------------------------------------------------
# Celestial Ribbon
# ---------------------------------------------------------------------------------------------------------------

SKY_PEARL: Palette = ((255, 255, 255, 255), (230, 240, 255, 255), (186, 206, 240, 255), (120, 140, 190, 255))
SKY_GOLD: Palette = ((255, 246, 200, 255), (255, 228, 150, 255), (210, 170, 80, 255), (120, 90, 30, 255))
SKY_STAR: Palette = ((255, 255, 255, 255), (220, 246, 255, 255), (168, 228, 255, 255), (110, 180, 255, 255))
SKY_VEIL: Palette = ((240, 250, 255, 150), (200, 230, 255, 110), (160, 210, 255, 130), (120, 170, 240, 170))


def celestial_materials() -> dict[str, warrior.Material]:
    return {
        "pearl": warrior.Material(SKY_PEARL, "pearl", warrior.nacre),
        "gold": warrior.Material(SKY_GOLD, "metal"),
        "star": warrior.Material(SKY_STAR, "gem"),
        "veil": warrior.Material(SKY_VEIL, "glass"),
    }


def celestial_handle_boxes() -> list[warrior.Box]:
    """A white pearl grip in gold rings, a gold crescent at the collar, a star of light in a glass veil for its
    pommel."""
    return [
        warrior.Box("body", "pearl", (-1.0, -1.0, -10.0), (2, 2, 11), inflate=0.05),
        warrior.ring("body", "gold", -2.5),
        warrior.ring("body", "gold", -7.5),
        warrior.Box("body", "gold", (-1.5, -1.5, 1.0), (3, 3, 1)),
        warrior.Box("glow", "star", (-0.5, -0.5, 2.0), (1, 1, 1), inflate=0.35),
        warrior.Box("glass", "veil", (-1.5, -1.5, 1.5), (3, 3, 3), pivot=(0.0, 0.0, 3.0), rotation=(0.0, 0.0, 45.0)),
        *warrior.segment_chain("body", "gold", (1.0, 0.0, -11.0), [2, 2, 1], [60.0, 20.0, -30.0], [1, 1, 1]),
        *warrior.segment_chain("body", "gold", (-1.0, 0.0, -11.0), [2, 2, 1], [60.0, 20.0, -30.0], [1, 1, 1]),
        warrior.Box("body", "gold", (-1.5, -1.5, -12.0), (3, 3, 1)),
        warrior.Box("glass", "veil", (-0.5, -0.5, -13.0), (1, 1, 1), inflate=0.2),
    ]


def celestial_star(at: warrior.Point, small: bool = False) -> list[warrior.Box]:
    """A star of light: a turned glowing cube with four rays and a veil round it."""
    x, y, z = at
    if small:
        return [warrior.Box("glow", "star", (x - 1.0, y - 1.0, z - 2.0), (2, 2, 2), pivot=(x, y, z - 1.0),
                            rotation=(0.0, 0.0, 45.0))]
    return [
        warrior.Box("glow", "star", (x - 1.0, y - 1.0, z - 3.0), (2, 2, 2), pivot=(x, y, z - 2.0),
                    rotation=(45.0, 0.0, 45.0)),
        warrior.Box("glow", "star", (x - 0.5, y - 3.0, z - 2.5), (1, 6, 1), inflate=-0.2),
        warrior.Box("glow", "star", (x - 3.0, y - 0.5, z - 2.5), (6, 1, 1), inflate=-0.2),
        warrior.Box("glass", "veil", (x - 1.5, y - 1.5, z - 3.5), (3, 3, 3), inflate=0.2),
        warrior.Box("body", "gold", (x - 0.5, y - 0.5, z - 1.0), (1, 1, 1)),
    ]


def celestial_ribbon_whip() -> warrior.Weapon:
    """Celestial Ribbon: a white pearl grip in gold, a crescent collar, a star in a glass veil at its pommel."""
    return warrior.Weapon("celestial_ribbon", celestial_handle_boxes(), celestial_materials(), atlas=(64, 64))


def celestial_ribbon_tip() -> warrior.Weapon:
    return warrior.Weapon("celestial_ribbon_tip", celestial_star((0.0, 0.0, 0.0)), celestial_materials(),
                          atlas=(32, 32), is_item=False)


def celestial_ribbon_icon() -> warrior.Weapon:
    return icon_with_coil("celestial_ribbon_icon", celestial_handle_boxes(), 13.0, "veil",
                          lambda end: celestial_star(end, small=True), celestial_materials())


def celestial_lash() -> Pixels:
    """A see-through white and sky-blue ribbon with gold edges and little stars."""
    rng = random.Random(11)
    stars = {(rng.randrange(16), rng.randrange(64)) for _ in range(18)}

    def fill(x: int, y: int) -> RGBA:
        if (x, y) in stars:
            return (255, 255, 255, 240)
        if x % 4 in (0, 3):
            return (255, 228, 150, 220)
        return (205, 232, 255, 150) if (y // 4) % 2 else (235, 246, 255, 140)

    return strip(fill)


def celestial_lash_glow() -> Pixels:
    """What glows: a sky-blue thread down every face, the stars and a gold glint every 8 pixels on the edges."""
    rng = random.Random(11)
    stars = {(rng.randrange(16), rng.randrange(64)) for _ in range(18)}

    def fill(x: int, y: int) -> RGBA:
        if (x, y) in stars:
            return (255, 255, 255, 255)
        if x % 4 in (1, 2):
            return (120, 200, 255, 255) if y % 3 else (200, 236, 255, 255)
        if y % 8 == 0:
            return (255, 220, 120, 255)
        return CLEAR

    return strip(fill)


# ---------------------------------------------------------------------------------------------------------------
# Bubble Hydra
# ---------------------------------------------------------------------------------------------------------------

HYDRA_SCALE: Palette = ((120, 240, 190, 255), (60, 190, 140, 255), (30, 120, 96, 255), (12, 60, 50, 255))
HYDRA_BELLY: Palette = ((230, 255, 230, 255), (190, 240, 200, 255), (140, 200, 160, 255), (80, 130, 100, 255))
HYDRA_EYE: Palette = ((255, 255, 220, 255), (255, 240, 120, 255), (255, 190, 60, 255), (200, 120, 30, 255))
HYDRA_BUBBLE: Palette = ((240, 255, 255, 160), (190, 240, 255, 110), (130, 220, 240, 130), (80, 180, 220, 180))
HYDRA_CORE: Palette = ((240, 255, 250, 255), (150, 255, 210, 255), (70, 235, 160, 255), (30, 180, 120, 255))


def hydra_materials() -> dict[str, warrior.Material]:
    return {
        "scale": warrior.Material(HYDRA_SCALE, "metal", scales),
        "belly": warrior.Material(HYDRA_BELLY, "pearl"),
        "eye": warrior.Material(HYDRA_EYE, "gem"),
        "bubble": warrior.Material(HYDRA_BUBBLE, "soap"),
        "core": warrior.Material(HYDRA_CORE, "gem"),
        "fang": warrior.Material(SERPENT_FANG, "pearl"),
    }


def hydra_handle_boxes() -> list[warrior.Box]:
    """A green-scaled grip with a pale belly band, three fangs round the collar, a bubble with a glowing heart for
    its pommel."""
    return [
        warrior.Box("body", "scale", (-1.0, -1.0, -10.0), (2, 2, 10), inflate=0.1),
        warrior.ring("body", "belly", -3.0),
        warrior.ring("body", "belly", -6.5),
        warrior.Box("body", "scale", (-1.5, -1.5, 0.0), (3, 3, 1)),
        warrior.Box("glow", "core", (-0.5, -0.5, 1.5), (1, 1, 1), inflate=0.3),
        warrior.Box("glass", "bubble", (-1.5, -1.5, 1.0), (3, 3, 3), inflate=0.3),
        warrior.Box("body", "scale", (-1.5, -1.5, -12.0), (3, 3, 2)),
        *warrior.segment_chain("body", "fang", (0.0, -1.5, -11.0), [2, 1], [-40.0, -80.0], [1, 1]),
        *warrior.segment_chain("body", "fang", (1.3, 0.8, -11.0), [2, 1], [-40.0, -80.0], [1, 1]),
        *warrior.segment_chain("body", "fang", (-1.3, 0.8, -11.0), [2, 1], [-40.0, -80.0], [1, 1]),
        warrior.Box("glass", "bubble", (-0.5, -0.5, -13.0), (1, 1, 1), inflate=0.2),
    ]


def hydra_head(at: warrior.Point, small: bool = False) -> list[warrior.Box]:
    """One hydra head on a short neck, pointing along -z: scales, a pale jaw hanging open, glowing eyes, fangs."""
    x, y, z = at
    if small:
        return [warrior.Box("body", "scale", (x - 1.0, y - 1.0, z - 2.5), (2, 2, 2)),
                warrior.Box("glow", "eye", (x - 0.5, y - 1.1, z - 2.0), (1, 1, 1), inflate=-0.15)]
    return [
        warrior.Box("body", "scale", (x - 0.5, y - 0.5, z - 2.0), (1, 1, 2), inflate=0.1),
        warrior.Box("body", "scale", (x - 1.0, y - 1.5, z - 5.0), (2, 2, 3)),
        warrior.Box("body", "belly", (x - 1.0, y + 0.5, z - 4.5), (2, 1, 2), pivot=(x, y + 0.5, z - 2.5),
                    rotation=(-20.0, 0.0, 0.0)),
        warrior.Box("glow", "eye", (x - 1.3, y - 1.2, z - 3.5), (1, 1, 1), inflate=-0.25),
        warrior.Box("glow", "eye", (x + 0.3, y - 1.2, z - 3.5), (1, 1, 1), inflate=-0.25),
        warrior.Box("glow", "eye", (x - 0.5, y - 1.7, z - 3.0), (1, 1, 1), inflate=-0.3),
        warrior.Box("body", "fang", (x - 1.0, y + 0.3, z - 5.0), (1, 1, 1), inflate=-0.3),
        warrior.Box("body", "fang", (x, y + 0.3, z - 5.0), (1, 1, 1), inflate=-0.3),
        warrior.Box("body", "scale", (x - 0.5, y - 2.3, z - 3.5), (1, 1, 2), inflate=-0.1),
    ]


def bubble_hydra_whip() -> warrior.Weapon:
    """Bubble Hydra: a green-scaled grip, three fangs round its collar, a bubble with a glowing heart at its
    pommel."""
    return warrior.Weapon("bubble_hydra", hydra_handle_boxes(), hydra_materials(), atlas=(64, 64))


def bubble_hydra_tip() -> warrior.Weapon:
    """One head: the client draws it three times, fanned out."""
    return warrior.Weapon("bubble_hydra_tip", hydra_head((0.0, 0.0, 0.0)), hydra_materials(), atlas=(32, 32),
                          is_item=False)


def bubble_hydra_icon() -> warrior.Weapon:
    def heads(end: warrior.Point) -> list[warrior.Box]:
        x, y, z = end
        return (hydra_head((x - 1.5, y, z), small=True) + hydra_head((x + 1.5, y, z), small=True)
                + hydra_head((x, y, z - 1.5), small=True))

    return icon_with_coil("bubble_hydra_icon", hydra_handle_boxes(), 13.0, "scale", heads, hydra_materials())


def hydra_lash() -> Pixels:
    """Green scales with a pale belly face and little soap bubbles caught between them."""
    rng = random.Random(31)
    bubbles = {(rng.randrange(16), rng.randrange(64)) for _ in range(16)}

    def fill(x: int, y: int) -> RGBA:
        face, across = x // 4, x % 4
        if (x, y) in bubbles:
            return (210, 250, 255, 220)
        if face == 2:
            return (200, 240, 205, 255) if y % 3 else (160, 210, 170, 255)
        row = y // 3
        local = (across + (row % 2) * 2) % 4
        if y % 3 == 2:
            return (16, 70, 56, 255)
        return (80, 200, 150, 255) if local in (1, 2) else (40, 140, 105, 255)

    return strip(fill)


def hydra_lash_glow() -> Pixels:
    """What glows: the bubbles and a green pulse down the belly."""
    rng = random.Random(31)
    bubbles = {(rng.randrange(16), rng.randrange(64)) for _ in range(16)}

    def fill(x: int, y: int) -> RGBA:
        if (x, y) in bubbles:
            return (120, 255, 220, 255)
        if x // 4 == 2 and x % 4 in (1, 2) and y % 10 < 4:
            return (70, 235, 160, 255)
        return CLEAR

    return strip(fill)


# ---------------------------------------------------------------------------------------------------------------
# World Eater Tendril
# ---------------------------------------------------------------------------------------------------------------

EATER_FLESH: Palette = ((110, 70, 120, 255), (70, 40, 84, 255), (44, 24, 56, 255), (20, 10, 28, 255))
EATER_BONE: Palette = ((236, 228, 210, 255), (200, 188, 164, 255), (150, 136, 112, 255), (90, 78, 60, 255))
EATER_GLOW: Palette = ((220, 255, 250, 255), (120, 240, 230, 255), (46, 196, 196, 255), (20, 130, 140, 255))


def eater_materials() -> dict[str, warrior.Material]:
    return {
        "flesh": warrior.Material(EATER_FLESH, "rubber", veins),
        "bone": warrior.Material(EATER_BONE, "pearl"),
        "glow": warrior.Material(EATER_GLOW, "gem"),
    }


def eater_handle_boxes() -> list[warrior.Box]:
    """A thick grip of dark living flesh with turquoise light in its veins, bone ridges along it, an eye glowing in
    its pommel."""
    return [
        warrior.Box("body", "flesh", (-1.5, -1.5, -11.0), (3, 3, 12), inflate=0.1),
        warrior.Box("body", "bone", (-0.5, -2.2, -9.0), (1, 1, 2), inflate=-0.1),
        warrior.Box("body", "bone", (-0.5, -2.2, -5.0), (1, 1, 2), inflate=-0.1),
        warrior.Box("body", "bone", (-0.5, -2.2, -1.0), (1, 1, 2), inflate=-0.1),
        warrior.Box("body", "flesh", (-2.0, -2.0, 1.0), (4, 4, 2)),
        warrior.Box("glow", "glow", (-1.0, -1.0, 2.5), (2, 2, 1), inflate=0.1),
        warrior.Box("glow", "glow", (-1.7, -0.5, -7.0), (1, 1, 1), inflate=-0.2),
        warrior.Box("glow", "glow", (0.7, 0.5, -3.5), (1, 1, 1), inflate=-0.2),
        warrior.Box("body", "flesh", (-2.0, -2.0, -13.0), (4, 4, 2)),
        warrior.Box("body", "flesh", (-1.0, -1.0, -14.0), (2, 2, 1)),
    ]


def eater_maw(at: warrior.Point, small: bool = False) -> list[warrior.Box]:
    """The tendril's end: thinning flesh opening into a glowing maw ringed with bone teeth and small eyes."""
    x, y, z = at
    if small:
        return [warrior.Box("body", "flesh", (x - 1.0, y - 1.0, z - 2.0), (2, 2, 2)),
                warrior.Box("glow", "glow", (x - 0.5, y - 0.5, z - 2.2), (1, 1, 1))]
    return [
        warrior.Box("body", "flesh", (x - 1.0, y - 1.0, z - 2.0), (2, 2, 2)),
        warrior.Box("body", "flesh", (x - 1.5, y - 1.5, z - 4.0), (3, 3, 2)),
        warrior.Box("glow", "glow", (x - 1.0, y - 1.0, z - 4.2), (2, 2, 1)),
        warrior.Box("body", "bone", (x - 1.5, y - 1.5, z - 5.0), (1, 1, 1), inflate=-0.2),
        warrior.Box("body", "bone", (x + 0.5, y - 1.5, z - 5.0), (1, 1, 1), inflate=-0.2),
        warrior.Box("body", "bone", (x - 1.5, y + 0.5, z - 5.0), (1, 1, 1), inflate=-0.2),
        warrior.Box("body", "bone", (x + 0.5, y + 0.5, z - 5.0), (1, 1, 1), inflate=-0.2),
        warrior.Box("glow", "glow", (x - 1.8, y - 0.5, z - 3.0), (1, 1, 1), inflate=-0.3),
        warrior.Box("glow", "glow", (x + 0.8, y - 0.5, z - 3.0), (1, 1, 1), inflate=-0.3),
    ]


def world_eater_tendril_whip() -> warrior.Weapon:
    """World Eater Tendril: a thick grip of dark living flesh, light in its veins, bone ridges, an eye for a
    pommel."""
    return warrior.Weapon("world_eater_tendril", eater_handle_boxes(), eater_materials(), atlas=(64, 64))


def world_eater_tendril_tip() -> warrior.Weapon:
    return warrior.Weapon("world_eater_tendril_tip", eater_maw((0.0, 0.0, 0.0)), eater_materials(), atlas=(32, 32),
                          is_item=False)


def world_eater_tendril_icon() -> warrior.Weapon:
    return icon_with_coil("world_eater_tendril_icon", eater_handle_boxes(), 14.0, "flesh",
                          lambda end: eater_maw(end, small=True), eater_materials(), loops=1.4, radius=5.5)


def eater_lash() -> Pixels:
    """Dark purple living flesh, ridged across every 6 pixels, with a few pale eyes."""
    rng = random.Random(47)
    eyes = {(rng.randrange(16), rng.randrange(64)) for _ in range(6)}

    def fill(x: int, y: int) -> RGBA:
        if (x, y) in eyes:
            return (236, 228, 210, 255)
        if y % 6 == 0:
            return (30, 14, 38, 255)
        shade = 0.5 + 0.5 * math.sin(x * 0.9 + y * 0.4)
        return (int(60 + 30 * shade), int(30 + 16 * shade), int(72 + 30 * shade), 255)

    return strip(fill)


def eater_lash_glow() -> Pixels:
    """Turquoise light moving in the veins and in the eyes."""
    rng = random.Random(47)
    eyes = {(rng.randrange(16), rng.randrange(64)) for _ in range(6)}

    def fill(x: int, y: int) -> RGBA:
        if (x, y) in eyes:
            return (120, 255, 240, 255)
        vein = int(1.5 + 1.4 * math.sin(y * 0.28 + (x // 4) * 2.1))
        if x % 4 == vein and y % 6:
            return (46, 196, 196, 255)
        return CLEAR

    return strip(fill)


# ---------------------------------------------------------------------------------------------------------------
# Divine Soapwhip
# ---------------------------------------------------------------------------------------------------------------

DIVINE_WHITE: Palette = ((255, 255, 255, 255), (246, 242, 232, 255), (214, 206, 186, 255), (150, 140, 120, 255))
DIVINE_GOLD: Palette = ((255, 248, 200, 255), (255, 222, 120, 255), (214, 168, 60, 255), (130, 94, 24, 255))
DIVINE_HEART: Palette = ((255, 255, 255, 255), (255, 252, 230, 255), (255, 236, 170, 255), (255, 210, 110, 255))
DIVINE_SOAP: Palette = ((255, 255, 255, 140), (240, 236, 255, 100), (220, 230, 255, 120), (190, 200, 240, 160))


def divine_materials() -> dict[str, warrior.Material]:
    return {
        "white": warrior.Material(DIVINE_WHITE, "pearl", warrior.nacre),
        "gold": warrior.Material(DIVINE_GOLD, "metal"),
        "heart": warrior.Material(DIVINE_HEART, "gem"),
        "soap": warrior.Material(DIVINE_SOAP, "soap"),
    }


def divine_handle_boxes() -> list[warrior.Box]:
    """A white grip in three gold rings with rainbow rims, a gold halo standing over a glowing heart at its
    pommel."""
    return [
        warrior.Box("body", "white", (-1.0, -1.0, -10.0), (2, 2, 11), inflate=0.05),
        warrior.ring("body", "gold", -2.0),
        warrior.ring("body", "gold", -5.0),
        warrior.ring("body", "gold", -8.0),
        warrior.Box("body", "gold", (-1.5, -1.5, 1.0), (3, 3, 1)),
        warrior.Box("glow", "heart", (-0.5, -0.5, 2.0), (1, 1, 1), inflate=0.35),
        warrior.Box("body", "gold", (-2.5, -0.5, 3.0), (5, 1, 1)),
        warrior.Box("body", "gold", (-2.5, -0.5, 1.0), (1, 1, 2)),
        warrior.Box("body", "gold", (1.5, -0.5, 1.0), (1, 1, 2)),
        warrior.Box("glass", "soap", (-1.5, -1.5, 1.5), (3, 3, 3), inflate=0.2),
        warrior.Box("body", "gold", (-1.5, -1.5, -12.0), (3, 3, 2)),
        warrior.Box("glass", "soap", (-0.5, -0.5, -13.0), (1, 1, 1), inflate=0.2),
    ]


def divine_orb(at: warrior.Point, small: bool = False) -> list[warrior.Box]:
    """A soap orb of light with a gold halo round it."""
    x, y, z = at
    if small:
        return [warrior.Box("glow", "heart", (x - 1.0, y - 1.0, z - 2.0), (2, 2, 2))]
    return [
        warrior.Box("glow", "heart", (x - 1.0, y - 1.0, z - 3.0), (2, 2, 2)),
        warrior.Box("glass", "soap", (x - 1.5, y - 1.5, z - 3.5), (3, 3, 3), inflate=0.4),
        warrior.Box("body", "gold", (x - 2.5, y - 2.5, z - 2.5), (5, 1, 1), inflate=-0.1),
        warrior.Box("body", "gold", (x - 2.5, y + 1.5, z - 2.5), (5, 1, 1), inflate=-0.1),
        warrior.Box("body", "gold", (x - 2.5, y - 1.5, z - 2.5), (1, 3, 1), inflate=-0.1),
        warrior.Box("body", "gold", (x + 1.5, y - 1.5, z - 2.5), (1, 3, 1), inflate=-0.1),
        warrior.Box("body", "gold", (x - 0.5, y - 0.5, z - 1.0), (1, 1, 1)),
    ]


def divine_soapwhip_whip() -> warrior.Weapon:
    """Divine Soapwhip: a white grip in gold rings, a halo over its glowing pommel."""
    return warrior.Weapon("divine_soapwhip", divine_handle_boxes(), divine_materials(), atlas=(64, 64))


def divine_soapwhip_tip() -> warrior.Weapon:
    return warrior.Weapon("divine_soapwhip_tip", divine_orb((0.0, 0.0, 0.0)), divine_materials(), atlas=(32, 32),
                          is_item=False)


def divine_soapwhip_icon() -> warrior.Weapon:
    return icon_with_coil("divine_soapwhip_icon", divine_handle_boxes(), 13.0, "white",
                          lambda end: divine_orb(end, small=True), divine_materials())


def divine_lash() -> Pixels:
    """White soap light in gold segments, each with a rainbow sheen across it."""
    def fill(x: int, y: int) -> RGBA:
        if y % 8 in (0, 1):
            return (255, 222, 120, 255) if y % 8 == 0 else (214, 168, 60, 255)
        hue = ((y % 8) / 8.0 + (x // 4) * 0.25) % 1.0
        sheen = warrior.art_style.rainbow(hue, 0.25, 1.0)
        return (*sheen[:3], 220)

    return strip(fill)


def divine_lash_glow() -> Pixels:
    """What glows: the gold segment lines and a white heart down every face."""
    def fill(x: int, y: int) -> RGBA:
        if y % 8 == 0:
            return (255, 222, 120, 255)
        if x % 4 in (1, 2) and y % 8 in (3, 4, 5):
            return (255, 250, 230, 255)
        return CLEAR

    return strip(fill)


# ---------------------------------------------------------------------------------------------------------------
# Chrono Lash
# ---------------------------------------------------------------------------------------------------------------

CHRONO_NAVY: Palette = ((80, 100, 190, 255), (40, 56, 130, 255), (24, 32, 84, 255), (10, 14, 40, 255))
CHRONO_GOLD: Palette = ((255, 240, 180, 255), (240, 192, 96, 255), (180, 130, 40, 255), (96, 64, 16, 255))
CHRONO_DIAL: Palette = ((255, 252, 236, 255), (250, 236, 200, 255), (220, 200, 150, 255), (160, 140, 96, 255))
CHRONO_SAND: Palette = ((255, 250, 220, 255), (255, 230, 150, 255), (250, 200, 90, 255), (220, 160, 50, 255))
CHRONO_GLASS: Palette = ((240, 248, 255, 150), (210, 226, 255, 100), (180, 200, 240, 120), (140, 160, 220, 170))


def chrono_materials() -> dict[str, warrior.Material]:
    return {
        "navy": warrior.Material(CHRONO_NAVY, "metal", warrior.scratches),
        "gold": warrior.Material(CHRONO_GOLD, "metal"),
        "dial": warrior.Material(CHRONO_DIAL, "pearl"),
        "sand": warrior.Material(CHRONO_SAND, "gem"),
        "glass": warrior.Material(CHRONO_GLASS, "glass"),
    }


def chrono_handle_boxes() -> list[warrior.Box]:
    """A dark blue grip in gold rings, a gear for a guard, a clock face for a pommel with its hands glowing."""
    return [
        warrior.Box("body", "navy", (-1.0, -1.0, -10.0), (2, 2, 11), inflate=0.05),
        warrior.ring("body", "gold", -3.0),
        warrior.ring("body", "gold", -7.0),
        warrior.Box("body", "gold", (-2.5, -2.5, 1.0), (5, 5, 1)),
        warrior.Box("body", "dial", (-2.0, -2.0, 1.6), (4, 4, 1)),
        warrior.Box("glow", "sand", (-0.5, -1.8, 2.1), (1, 2, 1), inflate=-0.1),
        warrior.Box("glow", "sand", (-0.5, -0.5, 2.1), (2, 1, 1), inflate=-0.15),
        warrior.Box("body", "gold", (-2.0, -2.0, -12.0), (4, 4, 1)),
        warrior.Box("body", "gold", (-0.5, -2.8, -12.0), (1, 1, 1)),
        warrior.Box("body", "gold", (-0.5, 1.8, -12.0), (1, 1, 1)),
        warrior.Box("body", "gold", (-2.8, -0.5, -12.0), (1, 1, 1)),
        warrior.Box("body", "gold", (1.8, -0.5, -12.0), (1, 1, 1)),
        warrior.Box("body", "navy", (-0.5, -0.5, -13.0), (1, 1, 1), inflate=0.2),
    ]


def chrono_hourglass(at: warrior.Point, small: bool = False) -> list[warrior.Box]:
    """An hourglass of gold and glass with glowing sand running through it."""
    x, y, z = at
    if small:
        return [warrior.Box("body", "gold", (x - 1.0, y - 1.0, z - 1.0), (2, 2, 1)),
                warrior.Box("glow", "sand", (x - 0.5, y - 0.5, z - 2.5), (1, 1, 1))]
    return [
        warrior.Box("body", "gold", (x - 1.5, y - 1.5, z - 1.0), (3, 3, 1)),
        warrior.Box("glass", "glass", (x - 1.0, y - 1.0, z - 3.0), (2, 2, 2), inflate=0.1),
        warrior.Box("glow", "sand", (x - 0.5, y - 0.5, z - 2.5), (1, 1, 1)),
        warrior.Box("glow", "sand", (x - 0.5, y - 0.5, z - 4.0), (1, 1, 1), inflate=-0.3),
        warrior.Box("glass", "glass", (x - 1.0, y - 1.0, z - 5.0), (2, 2, 2), inflate=0.1),
        warrior.Box("glow", "sand", (x - 0.5, y - 0.5, z - 5.0), (1, 1, 1)),
        warrior.Box("body", "gold", (x - 1.5, y - 1.5, z - 6.0), (3, 3, 1)),
    ]


def chrono_lash_whip() -> warrior.Weapon:
    """Chrono Lash: a dark blue grip in gold, a gear guard, a clock face with glowing hands for a pommel."""
    return warrior.Weapon("chrono_lash", chrono_handle_boxes(), chrono_materials(), atlas=(64, 64))


def chrono_lash_tip() -> warrior.Weapon:
    return warrior.Weapon("chrono_lash_tip", chrono_hourglass((0.0, 0.0, 0.0)), chrono_materials(), atlas=(32, 32),
                          is_item=False)


def chrono_lash_icon() -> warrior.Weapon:
    return icon_with_coil("chrono_lash_icon", chrono_handle_boxes(), 13.0, "navy",
                          lambda end: chrono_hourglass(end, small=True), chrono_materials())


def chrono_lash() -> Pixels:
    """Dark blue, ringed in gold every 8 pixels, with dial ticks between the rings."""
    def fill(x: int, y: int) -> RGBA:
        if y % 8 == 0:
            return (240, 192, 96, 255)
        if y % 8 == 4 and x % 4 in (1, 2):
            return (250, 236, 200, 255)
        return (40, 56, 130, 255) if x % 4 in (1, 2) else (24, 32, 84, 255)

    return strip(fill)


def chrono_lash_glow() -> Pixels:
    """What glows: the gold rings and the dial ticks."""
    def fill(x: int, y: int) -> RGBA:
        if y % 8 == 0:
            return (240, 192, 96, 255)
        if y % 8 == 4 and x % 4 in (1, 2):
            return (120, 160, 255, 255)
        return CLEAR

    return strip(fill)


# ---------------------------------------------------------------------------------------------------------------
# Bubble Sovereign
# ---------------------------------------------------------------------------------------------------------------

ROYAL_NAVY: Palette = ((70, 90, 190, 255), (34, 48, 122, 255), (20, 28, 80, 255), (8, 12, 40, 255))
ROYAL_GOLD: Palette = ((255, 246, 190, 255), (255, 212, 90, 255), (200, 150, 40, 255), (110, 76, 14, 255))
ROYAL_GEM: Palette = ((255, 255, 255, 230), (240, 220, 255, 170), (210, 190, 255, 190), (170, 140, 240, 220))
ROYAL_HEART: Palette = ((255, 255, 255, 255), (255, 236, 250, 255), (255, 180, 230, 255), (220, 120, 220, 255))
ROYAL_VELVET: Palette = ((90, 60, 160, 255), (60, 36, 120, 255), (38, 20, 80, 255), (18, 8, 40, 255))


def sovereign_materials() -> dict[str, warrior.Material]:
    return {
        "navy": warrior.Material(ROYAL_NAVY, "metal", warrior.scratches),
        "gold": warrior.Material(ROYAL_GOLD, "metal"),
        "gem": warrior.Material(ROYAL_GEM, "glass", warrior.rainbow_edge),
        "heart": warrior.Material(ROYAL_HEART, "gem"),
        "velvet": warrior.Material(ROYAL_VELVET, "rubber"),
    }


def sovereign_handle_boxes() -> list[warrior.Box]:
    """A great royal handle: a velvet grip in gold bands, a gold crossguard with crown prongs, a deep blue collar,
    a big rainbow gem with a glowing heart for a pommel, crowned with gold spikes."""
    boxes = [
        warrior.Box("body", "velvet", (-1.5, -1.5, -10.0), (3, 3, 11), inflate=0.05),
        warrior.ring("body", "gold", -2.0, size=3, inflate=0.25),
        warrior.ring("body", "gold", -5.0, size=3, inflate=0.25),
        warrior.ring("body", "gold", -8.0, size=3, inflate=0.25),
        warrior.Box("body", "navy", (-2.0, -2.0, 1.0), (4, 4, 1)),
        warrior.Box("glow", "heart", (-1.0, -1.0, 2.5), (2, 2, 2), inflate=0.1),
        warrior.Box("glass", "gem", (-2.0, -2.0, 2.0), (4, 4, 4), pivot=(0.0, 0.0, 4.0), rotation=(0.0, 0.0, 45.0)),
        warrior.Box("body", "gold", (-5.0, -1.0, -12.0), (10, 2, 1)),
        warrior.Box("body", "navy", (-2.0, -2.0, -14.0), (4, 4, 2)),
        warrior.Box("body", "gold", (-2.5, -2.5, -15.0), (5, 5, 1)),
    ]
    for side in (-1.0, 1.0):
        boxes.append(warrior.Box("body", "gold", (side * 4.5 - 0.5, -0.5, -14.0), (1, 1, 2)))
        boxes.append(warrior.Box("glow", "heart", (side * 4.5 - 0.5, -0.5, -14.6), (1, 1, 1), inflate=-0.15))
    for index in range(4):
        angle = index * 90.0 + 45.0
        boxes.append(warrior.Box("body", "gold", (-0.5, -0.5, 5.5), (1, 1, 2), pivot=(0.0, 0.0, 5.0),
                                 rotation=(25.0, 0.0, angle)))
    return boxes


def sovereign_crown(at: warrior.Point, small: bool = False) -> list[warrior.Box]:
    """A crown of energy at the end of the lash: a gold ring of five spikes round a glowing heart."""
    x, y, z = at
    if small:
        return [warrior.Box("body", "gold", (x - 1.5, y - 1.5, z - 1.0), (3, 3, 1)),
                warrior.Box("glow", "heart", (x - 0.5, y - 0.5, z - 2.0), (1, 1, 1), inflate=0.2)]
    boxes = [
        warrior.Box("body", "gold", (x - 2.0, y - 2.0, z - 1.5), (4, 4, 1)),
        warrior.Box("glow", "heart", (x - 1.0, y - 1.0, z - 3.0), (2, 2, 2), inflate=0.1),
        warrior.Box("glass", "gem", (x - 1.5, y - 1.5, z - 3.5), (3, 3, 3), inflate=0.15),
    ]
    for index in range(5):
        angle = math.radians(index * 72.0)
        px, py = x + math.cos(angle) * 1.8, y + math.sin(angle) * 1.8
        boxes.append(warrior.Box("body", "gold", (px - 0.5, py - 0.5, z - 4.5), (1, 1, 3), inflate=-0.1))
        boxes.append(warrior.Box("glow", "heart", (px - 0.5, py - 0.5, z - 5.0), (1, 1, 1), inflate=-0.2))
    return boxes


def bubble_sovereign_whip() -> warrior.Weapon:
    """Bubble Sovereign: a great royal handle of velvet, gold and deep blue, a crossguard with glowing prongs and a
    crowned rainbow gem for a pommel."""
    return warrior.Weapon("bubble_sovereign", sovereign_handle_boxes(), sovereign_materials(), atlas=(64, 64))


def bubble_sovereign_tip() -> warrior.Weapon:
    return warrior.Weapon("bubble_sovereign_tip", sovereign_crown((0.0, 0.0, 0.0)), sovereign_materials(),
                          atlas=(32, 32), is_item=False)


def bubble_sovereign_crystal() -> warrior.Weapon:
    """One of the bubble crystals floating round the Sovereign's handle: a turned gem round a glowing heart."""
    boxes = [
        warrior.Box("glow", "heart", (-0.5, -0.5, -0.5), (1, 1, 1), inflate=0.1),
        warrior.Box("glass", "gem", (-1.0, -1.0, -1.5), (2, 2, 3), pivot=(0.0, 0.0, 0.0), rotation=(0.0, 0.0, 45.0)),
    ]
    return warrior.Weapon("bubble_sovereign_crystal", boxes, sovereign_materials(), atlas=(32, 32), is_item=False)


def bubble_sovereign_icon() -> warrior.Weapon:
    return icon_with_coil("bubble_sovereign_icon", sovereign_handle_boxes(), 15.0, "gold",
                          lambda end: sovereign_crown(end, small=True), sovereign_materials(), loops=1.4,
                          radius=5.5)


def sovereign_lash() -> Pixels:
    """A braid of gold and deep blue strands with a rainbow sheen on the gold."""
    def fill(x: int, y: int) -> RGBA:
        strand = (x % 4 + y // 2) % 4
        if strand in (0, 1):
            hue = (y / 64.0 + (x // 4) * 0.25) % 1.0
            tint = warrior.art_style.rainbow(hue, 0.25, 1.0)
            return (min(255, (255 + tint[0]) // 2), min(255, (212 + tint[1]) // 2), min(255, (90 + tint[2]) // 2),
                    255)
        return (34, 48, 122, 255) if strand == 2 else (20, 28, 80, 255)

    return strip(fill)


def sovereign_lash_glow() -> Pixels:
    """What glows: a rainbow thread along the gold strands."""
    def fill(x: int, y: int) -> RGBA:
        strand = (x % 4 + y // 2) % 4
        if strand == 0:
            return warrior.art_style.rainbow((y / 64.0 + (x // 4) * 0.25) % 1.0, 0.6, 0.8)
        return CLEAR

    return strip(fill)


# ---------------------------------------------------------------------------------------------------------------
# Artefacts: held models only (no lash), drawn in hand and, the same model, in the inventory
# ---------------------------------------------------------------------------------------------------------------

PUPPET_WOOD: Palette = ((236, 200, 150, 255), (196, 150, 100, 255), (140, 98, 60, 255), (80, 52, 30, 255))
PUPPET_PAINT: Palette = ((255, 210, 236, 255), (255, 154, 200, 255), (210, 96, 150, 255), (130, 50, 90, 255))
PUPPET_STRING: Palette = ((255, 245, 252, 255), (255, 210, 236, 255), (255, 170, 214, 255), (240, 130, 190, 255))


def frame_square(group: str, material: str, z: float, half: int, thick: int = 1,
                 inflate: float = 0.0) -> list[warrior.Box]:
    """A square frame round the weapon's line at depth z (a ring for a blocky model), ``half`` out from it."""
    side = 2 * half
    inner = side - 2 * thick
    return [
        warrior.Box(group, material, (-half, -half, z - 0.5), (side, thick, 1), inflate=inflate),
        warrior.Box(group, material, (-half, half - thick, z - 0.5), (side, thick, 1), inflate=inflate),
        warrior.Box(group, material, (-half, -half + thick, z - 0.5), (thick, inner, 1), inflate=inflate),
        warrior.Box(group, material, (half - thick, -half + thick, z - 0.5), (thick, inner, 1), inflate=inflate),
    ]


def marionette_strings() -> warrior.Weapon:
    """Marionette Strings: a painted wooden control cross, a pink heart at its middle, glowing strings hanging from
    the ends of its bars."""
    materials = {
        "wood": warrior.Material(PUPPET_WOOD, "wood"),
        "paint": warrior.Material(PUPPET_PAINT, "plastic"),
        "string": warrior.Material(PUPPET_STRING, "gem"),
    }
    boxes = [
        warrior.Box("body", "wood", (-0.5, -0.5, -9.0), (1, 1, 11)),
        warrior.Box("body", "paint", (-1.0, -1.0, 1.0), (2, 2, 1)),
        warrior.Box("body", "wood", (-5.0, -0.5, -7.0), (10, 1, 1)),
        warrior.Box("body", "wood", (-0.5, -3.5, -3.0), (1, 7, 1)),
        warrior.Box("body", "paint", (-5.5, -1.0, -7.5), (1, 2, 2)),
        warrior.Box("body", "paint", (4.5, -1.0, -7.5), (1, 2, 2)),
        warrior.Box("glow", "string", (-1.0, -1.0, -7.5), (2, 2, 2), inflate=-0.1),
    ]
    for x, y, z in ((-5.0, 0.5, -7.0), (5.0, 0.5, -7.0), (0.0, 3.5, -3.0), (0.0, -3.5, -3.0), (0.0, 0.5, -9.0)):
        boxes.append(warrior.Box("glow", "string", (x - 0.5, y, z - 0.5), (1, 6, 1), inflate=-0.35))
    return warrior.Weapon("marionette_strings", boxes, materials, atlas=(64, 64))


BELL_GOLD: Palette = ((255, 244, 190, 255), (255, 210, 90, 255), (200, 150, 40, 255), (110, 76, 14, 255))
BELL_SOAP: Palette = ((240, 252, 255, 150), (200, 236, 255, 110), (150, 216, 255, 130), (100, 180, 240, 180))
BELL_CORE: Palette = ((255, 255, 255, 255), (210, 246, 255, 255), (130, 220, 255, 255), (80, 170, 240, 255))


def bubble_bell() -> warrior.Weapon:
    """Bubble Bell: a gold hand bell on a short handle, a film of soap swelling out of its mouth and a glowing
    clapper inside."""
    materials = {
        "gold": warrior.Material(BELL_GOLD, "metal"),
        "wood": warrior.Material(PUPPET_WOOD, "wood"),
        "soap": warrior.Material(BELL_SOAP, "soap"),
        "core": warrior.Material(BELL_CORE, "gem"),
    }
    boxes = [
        warrior.Box("body", "wood", (-0.5, -0.5, -3.0), (1, 1, 5)),
        warrior.Box("body", "gold", (-1.0, -1.0, 2.0), (2, 2, 1)),
        warrior.Box("body", "gold", (-1.5, -1.5, -4.0), (3, 3, 1)),
        warrior.Box("body", "gold", (-2.5, -2.5, -6.0), (5, 5, 2)),
        warrior.Box("body", "gold", (-3.0, -3.0, -8.0), (6, 6, 2)),
        warrior.Box("body", "gold", (-3.5, -3.5, -9.0), (7, 7, 1)),
        warrior.Box("glow", "core", (-0.5, -0.5, -10.0), (1, 1, 1), inflate=0.3),
        warrior.Box("glass", "soap", (-2.5, -2.5, -11.0), (5, 5, 2), inflate=0.2),
    ]
    return warrior.Weapon("bubble_bell", boxes, materials, atlas=(64, 64))


CONDUCTOR_SILVER: Palette = ((200, 204, 220, 255), (140, 144, 164, 255), (84, 86, 104, 255), (36, 36, 50, 255))
CONDUCTOR_ORB: Palette = ((250, 230, 255, 255), (210, 150, 255, 255), (160, 96, 232, 255), (100, 40, 180, 255))
CONDUCTOR_WRAP: Palette = ((110, 80, 140, 255), (72, 48, 98, 255), (44, 28, 64, 255), (20, 12, 30, 255))


def conductor_materials() -> dict[str, warrior.Material]:
    return {
        "silver": warrior.Material(CONDUCTOR_SILVER, "metal", warrior.scratches),
        "orb": warrior.Material(CONDUCTOR_ORB, "gem"),
        "wrap": warrior.Material(CONDUCTOR_WRAP, "rubber"),
    }


def abyssal_conductor() -> warrior.Weapon:
    """Abyssal Conductor: a long dark silver staff wrapped in violet at the grip, a glowing abyssal orb held in four
    prongs at its head (rings float round it, drawn by the client)."""
    boxes = [
        warrior.Box("body", "wrap", (-1.0, -1.0, -4.0), (2, 2, 7)),
        warrior.Box("body", "silver", (-1.0, -1.0, 3.0), (2, 2, 1)),
        warrior.Box("body", "silver", (-0.5, -0.5, -17.0), (1, 1, 13)),
        warrior.ring("body", "silver", -8.0, size=1, inflate=0.3),
        warrior.ring("body", "silver", -13.0, size=1, inflate=0.3),
        warrior.Box("body", "silver", (-1.5, -1.5, -18.0), (3, 3, 1)),
        warrior.Box("glow", "orb", (-1.0, -1.0, -21.0), (2, 2, 2), inflate=0.3),
    ]
    for x, y in ((-1.5, -1.5), (0.5, -1.5), (-1.5, 0.5), (0.5, 0.5)):
        boxes.append(warrior.Box("body", "silver", (x, y, -21.5), (1, 1, 3), inflate=-0.15))
    return warrior.Weapon("abyssal_conductor", boxes, conductor_materials(), atlas=(64, 64))


def abyssal_conductor_ring() -> warrior.Weapon:
    """One of the rings floating round the Conductor's head: a thin glowing square loop."""
    boxes = frame_square("glow", "orb", 0.0, 3, inflate=-0.2)
    return warrior.Weapon("abyssal_conductor_ring", boxes, conductor_materials(), atlas=(32, 32), is_item=False)


CROWN_GOLD: Palette = ((255, 246, 200, 255), (255, 214, 96, 255), (204, 152, 44, 255), (112, 78, 16, 255))
CROWN_GEM: Palette = ((255, 255, 255, 230), (255, 220, 246, 170), (255, 160, 226, 190), (220, 100, 200, 220))
CROWN_HEART: Palette = ((255, 255, 255, 255), (255, 236, 250, 255), (255, 170, 230, 255), (230, 110, 210, 255))


def crown_materials() -> dict[str, warrior.Material]:
    return {
        "gold": warrior.Material(CROWN_GOLD, "metal"),
        "gem": warrior.Material(CROWN_GEM, "glass", warrior.rainbow_edge),
        "heart": warrior.Material(CROWN_HEART, "gem"),
    }


def eternal_bubble_crown() -> warrior.Weapon:
    """Eternal Bubble Crown: a small crown of gold standing on a glowing gem heart, eight points round it, a pink
    bubble crystal on every other one (it floats over the hand, its points to the sky)."""
    boxes = [
        warrior.Box("glow", "heart", (-1.0, -1.0, -3.0), (2, 2, 2), inflate=0.2),
        warrior.Box("glass", "gem", (-1.5, -1.5, -3.5), (3, 3, 3), pivot=(0.0, 0.0, -2.0), rotation=(0.0, 0.0, 45.0)),
        *frame_square("body", "gold", -4.0, 4),
        *frame_square("body", "gold", -5.0, 4, inflate=-0.1),
    ]
    for index in range(8):
        angle = math.radians(index * 45.0)
        x, y = math.cos(angle) * 3.0, math.sin(angle) * 3.0
        tall = 4 if index % 2 == 0 else 2
        boxes.append(warrior.Box("body", "gold", (x - 0.5, y - 0.5, -5.5 - tall), (1, 1, tall)))
        if index % 2 == 0:
            boxes.append(warrior.Box("glass", "gem", (x - 1.0, y - 1.0, -11.0), (2, 2, 2), inflate=-0.2))
            boxes.append(warrior.Box("glow", "heart", (x - 0.5, y - 0.5, -10.5), (1, 1, 1), inflate=-0.25))
    return warrior.Weapon("eternal_bubble_crown", boxes, crown_materials(), atlas=(64, 64))


def eternal_bubble_crown_crystal() -> warrior.Weapon:
    """One of the crystals circling the crown's holder: a turned pink gem round a glowing heart."""
    boxes = [
        warrior.Box("glow", "heart", (-0.5, -0.5, -0.5), (1, 1, 1), inflate=0.1),
        warrior.Box("glass", "gem", (-1.0, -1.0, -1.5), (2, 2, 3), pivot=(0.0, 0.0, 0.0), rotation=(0.0, 0.0, 45.0)),
        warrior.Box("body", "gold", (-0.5, -0.5, 1.5), (1, 1, 1), inflate=-0.1),
    ]
    return warrior.Weapon("eternal_bubble_crown_crystal", boxes, crown_materials(), atlas=(32, 32), is_item=False)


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
    Whip("serpent_lash", serpent_lash_whip, serpent_lash_tip, serpent_lash_icon, serpent_lash, serpent_lash_glow),
    Whip("jellyfish_tendril", jellyfish_tendril_whip, jellyfish_tendril_tip, jellyfish_tendril_icon, jelly_lash,
         jelly_lash_glow),
    Whip("rainbow_catastrophe", rainbow_catastrophe_whip, rainbow_catastrophe_tip, rainbow_catastrophe_icon,
         rainbow_lash, rainbow_lash_glow),
    Whip("abyssal_chainwhip", abyssal_chainwhip_whip, abyssal_chainwhip_tip, abyssal_chainwhip_icon, abyss_lash,
         abyss_lash_glow),
    Whip("dragonheart_whip", dragonheart_whip_whip, dragonheart_whip_tip, dragonheart_whip_icon, dragon_lash,
         dragon_lash_glow),
    Whip("celestial_ribbon", celestial_ribbon_whip, celestial_ribbon_tip, celestial_ribbon_icon, celestial_lash,
         celestial_lash_glow),
    Whip("bubble_hydra", bubble_hydra_whip, bubble_hydra_tip, bubble_hydra_icon, hydra_lash, hydra_lash_glow),
    Whip("world_eater_tendril", world_eater_tendril_whip, world_eater_tendril_tip, world_eater_tendril_icon,
         eater_lash, eater_lash_glow),
    Whip("divine_soapwhip", divine_soapwhip_whip, divine_soapwhip_tip, divine_soapwhip_icon, divine_lash,
         divine_lash_glow),
    Whip("chrono_lash", chrono_lash_whip, chrono_lash_tip, chrono_lash_icon, chrono_lash, chrono_lash_glow),
    Whip("bubble_sovereign", bubble_sovereign_whip, bubble_sovereign_tip, bubble_sovereign_icon, sovereign_lash,
         sovereign_lash_glow),
]

#: Further models drawn by the client beside a whip (the Sovereign's floating crystals).
EXTRA_MODELS: list[Callable[[], warrior.Weapon]] = [bubble_sovereign_crystal]

#: The artefacts' models, and what floats round them.
ARTIFACT_MODELS: list[Callable[[], warrior.Weapon]] = [marionette_strings, bubble_bell, abyssal_conductor,
                                                       abyssal_conductor_ring, eternal_bubble_crown,
                                                       eternal_bubble_crown_crystal]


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
        for extra in EXTRA_MODELS + ARTIFACT_MODELS:
            written += write_model(assets, extra())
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
