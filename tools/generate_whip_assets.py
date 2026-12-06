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
