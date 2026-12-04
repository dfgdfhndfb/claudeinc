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
from generate_textures import (BLUSH, FACE_DARK, OUTLINE, RGBA, WHITE, Canvas, Palette, Pixels, TextureCanvas,
                               front_face, paint_box, paint_face_rect, soap_box)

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
# Summoner weapons
# ---------------------------------------------------------------------------------------------------------------

def build_bubble_wand() -> Pixels:
    """Bubble Wand: a slim pink-and-cream wand, diagonal, with a blowing ring and a fresh bubble at its tip."""
    canvas = Canvas()
    for i in range(8):
        canvas.set(2 + i, 13 - i, (250, 160, 200, 255) if i % 3 else (255, 236, 210, 255))
        canvas.set(3 + i, 13 - i, (210, 110, 160, 255))
    for x, y in ((10, 2), (11, 2), (12, 3), (13, 4), (13, 5), (12, 6), (11, 6), (10, 5), (9, 4), (9, 3)):
        canvas.set(x, y, (255, 210, 120, 255))
    canvas.draw_soap_bubble(11.5, 4.5, 2.2, 0.9, 255, 70)
    canvas.add_outline(OUTLINE)
    canvas.set(10, 3, WHITE)
    return canvas.pixels


def build_foam_bell() -> Pixels:
    """Foam Bell: a round bell of packed white foam on a golden handle, with a little clapper bubble."""
    canvas = Canvas()
    foam = (236, 244, 252, 255)
    for y in range(4, 13):
        half = 2 + (y - 4) * 0.55
        for x in range(16):
            if abs(x + 0.5 - 8.0) <= half:
                canvas.set(x, y, shade(foam, 0.25 * (x + 0.5 - 8.0) / 6.0 + 0.1 * (y - 4) / 8.0))
    canvas.rect(3, 12, 12, 12, (200, 220, 245, 255))
    canvas.rect(7, 1, 8, 3, (240, 190, 70, 255))
    canvas.set(7, 1, (255, 230, 140, 255))
    ball(canvas, 8.0, 14.0, 1.4, (150, 210, 250, 255))
    for x, y in ((6, 7), (9, 9), (7, 10)):
        canvas.set(x, y, (180, 205, 236, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(6, 5, WHITE)
    return canvas.pixels


def build_jellyfish_lantern() -> Pixels:
    """Jellyfish Lantern: a brass lantern with a glass belly; a small glowing teal jellyfish floats inside."""
    canvas = Canvas()
    brass, brass_dark = (240, 196, 90, 255), (170, 120, 50, 255)
    canvas.rect(6, 0, 9, 1, brass)
    canvas.rect(4, 2, 11, 3, brass)
    canvas.rect(4, 13, 11, 14, brass_dark)
    for y in range(4, 13):
        for x in range(4, 12):
            canvas.set(x, y, (150, 220, 230, 150))
        canvas.set(4, y, brass)
        canvas.set(11, y, brass_dark)
    ball(canvas, 8.0, 7.0, 2.3, (90, 240, 200, 255), squash=0.8)
    for x in (6, 8, 10):
        canvas.set(x - (1 if x == 10 else 0), 9, (120, 250, 220, 255))
        canvas.set(x - (1 if x == 10 else 0), 10 + (x // 2) % 2, (90, 210, 200, 255))
    canvas.set(7, 6, (250, 255, 200, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(5, 5, WHITE)
    return canvas.pixels


def build_bubble_hive() -> Pixels:
    """Bubble Hive: a round amber hive banded with soap film, a dark doorway and a bee peeking out."""
    canvas = Canvas()
    for index, (cy, half) in enumerate(((3.5, 2.6), (6.0, 4.6), (8.5, 5.4), (11.0, 5.0), (13.3, 3.6))):
        for y in (int(cy - 1), int(cy)):
            for x in range(16):
                dx = x + 0.5 - 8.0
                if abs(dx) <= half and 0 <= y < 16:
                    base = (255, 190, 80, 255) if index % 2 == 0 else (250, 225, 150, 255)
                    canvas.set(x, y, shade(base, 0.3 * dx / 6.0))
    canvas.rect(7, 10, 8, 12, (70, 40, 30, 255))
    canvas.set(12, 6, (255, 235, 90, 255))
    canvas.set(13, 6, (60, 40, 40, 255))
    canvas.set(12, 5, (220, 240, 255, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(5, 4, WHITE)
    return canvas.pixels


def build_crystal_soap_orb() -> Pixels:
    """Crystal Soap Orb: a violet crystal sphere with a bright core, on a small silver stand."""
    canvas = Canvas()
    ball(canvas, 8.0, 6.5, 5.2, (150, 110, 240, 255))
    ball(canvas, 8.5, 7.0, 2.0, (230, 210, 255, 255))
    for x, y in ((5, 4), (11, 9), (6, 9)):
        canvas.set(x, y, (200, 180, 255, 255))
    canvas.rect(5, 12, 10, 12, (200, 210, 225, 255))
    canvas.rect(4, 13, 11, 14, (150, 160, 185, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(5, 3, WHITE)
    canvas.set(6, 3, WHITE)
    return canvas.pixels


def build_foam_cauldron() -> Pixels:
    """Foam Cauldron: a round dark iron pot on little feet, foam boiling over its rim, bubbles rising."""
    canvas = Canvas()
    for y in range(7, 14):
        for x in range(16):
            dx = x + 0.5 - 8.0
            if abs(dx) <= 6.0 - max(0, y - 11) * 1.2:
                canvas.set(x, y, shade((70, 90, 110, 255), 0.3 * dx / 6.0 - 0.15 * (13 - y) / 6.0))
    canvas.rect(1, 6, 14, 6, (120, 140, 160, 255))
    for cx, cy, r in ((5.0, 5.0, 2.2), (8.5, 4.2, 2.6), (11.5, 5.2, 2.0), (3.0, 7.0, 1.2), (13.0, 7.3, 1.1)):
        ball(canvas, cx, cy, r, (240, 246, 252, 255))
    canvas.rect(3, 14, 4, 14, (50, 60, 80, 255))
    canvas.rect(11, 14, 12, 14, (50, 60, 80, 255))
    canvas.draw_soap_bubble(10.5, 1.5, 1.4, 0.6, 255, 80)
    canvas.set(6, 10, (255, 170, 90, 255))
    canvas.set(9, 10, (255, 170, 90, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(7, 3, WHITE)
    return canvas.pixels


def build_rainbow_marionette() -> Pixels:
    """Rainbow Marionette: a wooden control cross with strings down to a little rainbow jester."""
    canvas = Canvas()
    wood, wood_dark = (200, 150, 100, 255), (140, 95, 60, 255)
    canvas.rect(2, 2, 13, 2, wood)
    canvas.rect(7, 0, 8, 5, wood_dark)
    for x in (3, 12):
        for y in range(3, 10):
            canvas.set(x, y, (240, 240, 250, 200))
    for x in range(5, 11):
        for y in range(8, 14):
            canvas.set(x, y, art_style.rainbow(((x - 5) * 0.16 + (y - 8) * 0.08) % 1.0, 0.55, 1.0))
    ball(canvas, 8.0, 7.0, 1.8, (250, 240, 230, 255))
    canvas.rect(4, 10, 4, 11, art_style.rainbow(0.6, 0.5, 1.0))
    canvas.rect(11, 10, 11, 11, art_style.rainbow(0.1, 0.5, 1.0))
    canvas.rect(6, 14, 6, 15, (90, 80, 140, 255))
    canvas.rect(9, 14, 9, 15, (90, 80, 140, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(7, 6, WHITE)
    return canvas.pixels


def build_storm_bubble_staff() -> Pixels:
    """Storm Bubble Staff: a dark staff crowned with a bubble holding a thundercloud and a lightning bolt."""
    canvas = Canvas()
    for i in range(8):
        canvas.set(1 + i, 14 - i, (90, 80, 120, 255))
        canvas.set(2 + i, 14 - i, (60, 52, 90, 255))
    canvas.draw_soap_bubble(10.5, 5.0, 4.6, 1.0, 255, 110)
    for cx, cy, r in ((9.5, 5.0, 1.6), (11.5, 4.6, 1.8), (10.6, 6.2, 1.5)):
        ball(canvas, cx, cy, r, (110, 115, 150, 255))
    line(canvas, [(11, 6), (10, 7), (11, 7), (10, 8)], (255, 240, 110, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(8, 2, WHITE)
    return canvas.pixels


def build_abyssal_bubble_egg() -> Pixels:
    """Abyssal Bubble Egg: a dark blue egg speckled with glowing teal, wrapped in a thin bubble."""
    canvas = Canvas()
    canvas.draw_soap_bubble(8.0, 8.5, 7.4, 1.0, 230, 40)
    ball(canvas, 8.0, 9.0, 4.6, (40, 56, 120, 255), squash=1.3)
    for x, y in ((6, 7), (9, 9), (7, 11), (10, 6), (8, 13)):
        canvas.set(x, y, (100, 240, 220, 255))
    canvas.set(6, 6, (150, 170, 230, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(4, 4, WHITE)
    return canvas.pixels


def build_celestial_soap_core() -> Pixels:
    """Celestial Soap Core: a radiant golden star orb inside a tilted silver ring."""
    canvas = Canvas()
    ball(canvas, 8.0, 8.0, 4.6, (255, 210, 90, 255))
    ball(canvas, 7.6, 7.6, 2.0, (255, 250, 220, 255))
    for x, y in ((8, 1), (8, 2), (8, 14), (8, 13), (1, 8), (2, 8), (14, 8), (13, 8)):
        canvas.set(x, y, (255, 240, 170, 255))
    for x in range(1, 15):
        y = round(10.5 - (x - 8) * 0.45)
        if not (5 <= x <= 11 and y < 10):
            canvas.set(x, y, (200, 225, 255, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(6, 6, WHITE)
    return canvas.pixels


WEAPONS: dict[str, Callable[[], Pixels]] = {
    "bubble_wand": build_bubble_wand,
    "foam_bell": build_foam_bell,
    "jellyfish_lantern": build_jellyfish_lantern,
    "bubble_hive": build_bubble_hive,
    "crystal_soap_orb": build_crystal_soap_orb,
    "foam_cauldron": build_foam_cauldron,
    "rainbow_marionette": build_rainbow_marionette,
    "storm_bubble_staff": build_storm_bubble_staff,
    "abyssal_bubble_egg": build_abyssal_bubble_egg,
    "celestial_soap_core": build_celestial_soap_core,
}


# ---------------------------------------------------------------------------------------------------------------
# Minion shots (drawn as flying items)
# ---------------------------------------------------------------------------------------------------------------

def build_minion_bubble() -> Pixels:
    """The Bubbleling's shot: a small soap bubble."""
    canvas = Canvas()
    canvas.draw_soap_bubble(8.0, 8.0, 4.5, 1.3, 240, 90)
    canvas.set(6, 6, WHITE)
    return canvas.pixels


def build_spark_bubble() -> Pixels:
    """The Glow Jellyfish's shot: a teal bubble with a yellow electric zigzag inside."""
    canvas = Canvas()
    ball(canvas, 8.0, 8.0, 5.0, (110, 240, 220, 200))
    line(canvas, [(6, 4), (7, 5), (8, 6), (7, 7), (8, 8), (9, 9), (8, 10), (9, 11)], (255, 250, 140, 255))
    canvas.set(6, 6, WHITE)
    return canvas.pixels


def build_crystal_bolt() -> Pixels:
    """The Crystal Guardian's shot: a heavy violet energy bubble with a white-hot heart."""
    canvas = Canvas()
    ball(canvas, 8.0, 8.0, 6.0, (160, 110, 250, 230))
    ball(canvas, 8.0, 8.0, 2.8, (235, 225, 255, 255))
    for x, y in ((3, 8), (13, 8), (8, 2), (8, 13)):
        canvas.set(x, y, (210, 190, 255, 255))
    return canvas.pixels



def build_star_bolt() -> Pixels:
    """The Celestial Spirit's shot: a four-pointed golden star with a white core."""
    canvas = Canvas()
    for y in range(16):
        for x in range(16):
            dx, dy = abs(x + 0.5 - 8.0), abs(y + 0.5 - 8.0)
            if dx * dy <= 3.2 and dx + dy <= 7.5:
                canvas.set(x, y, art_style.mix((255, 200, 80, 255), (255, 255, 235, 255),
                                               max(0.0, 1.0 - (dx + dy) / 5.0)))
    return canvas.pixels


SHOTS: dict[str, Callable[[], Pixels]] = {
    "minion_bubble": build_minion_bubble,
    "spark_bubble": build_spark_bubble,
    "crystal_bolt": build_crystal_bolt,
    "star_bolt": build_star_bolt,
}


def build_shocked_icon() -> Pixels:
    """Status icon of Shocked (18x18): a yellow lightning bolt inside a teal bubble ring."""
    canvas = Canvas(18)
    canvas.draw_soap_bubble(9.0, 9.0, 8.0, 1.5, 255, 40)
    bolt = [(10, 2), (9, 3), (9, 4), (8, 5), (8, 6), (7, 7), (7, 8), (8, 8), (9, 8), (10, 8), (10, 9), (9, 10),
            (9, 11), (8, 12), (8, 13), (7, 14), (11, 8), (6, 8)]
    for x, y in bolt:
        canvas.set(x, y, (255, 236, 90, 255))
    for x, y in ((10, 3), (9, 5), (8, 7), (10, 10), (9, 12)):
        canvas.set(x, y, (255, 255, 220, 255))
    return canvas.pixels


# ---------------------------------------------------------------------------------------------------------------
# Minion entity textures (box layouts of client/anim/motion/*Motion.java)
# ---------------------------------------------------------------------------------------------------------------

Box = tuple[int, int, tuple[int, int, int]]


def glow_box(canvas: TextureCanvas, box: Box, colour: RGBA) -> None:
    """Make every face of a box glow in one colour (for a glow layer drawn at full brightness)."""
    u, v, (width, height, depth) = box
    scale = canvas.scale
    for ty in range(v * scale, (v + depth + height) * scale):
        for tx in range(u * scale, (u + 2 * (width + depth)) * scale):
            canvas.set_texel(tx, ty, colour)


class ClippedCanvas:
    """A view of a texture canvas that drops texels outside a rectangle (in texels), so painters whose little
    flourishes (foam rings) reach past a face's edge cannot spill onto other faces or off the texture."""

    def __init__(self, canvas: TextureCanvas, left: int, top: int, width: int, height: int) -> None:
        self.canvas = canvas
        self.left, self.top, self.right, self.bottom = left, top, left + width, top + height

    def set_texel(self, x: int, y: int, color: RGBA) -> None:
        """Set one texel if it lies inside the rectangle."""
        if self.left <= x < self.right and self.top <= y < self.bottom:
            self.canvas.set_texel(x, y, color)


def foam(canvas: TextureCanvas, left: int, top: int, width: int, height: int, colour: RGBA, seed: int) -> None:
    """Thick foam over a rectangle of model pixels (see ``art_style.paint_foam``), kept inside it."""
    scale = canvas.scale
    area = (left * scale, top * scale, width * scale, height * scale)
    art_style.paint_foam(ClippedCanvas(canvas, *area), *area, colour[:3], colour[3], seed)


def box(canvas: TextureCanvas, layout: Box, palette: Palette, finish: str | None = None,
        details: tuple[str, ...] = ()) -> None:
    """Paint all faces of a box layout."""
    paint_box(canvas, layout[0], layout[1], layout[2], palette, finish, details)


def face(layout: Box) -> tuple[int, int]:
    """Top-left model pixel of a box layout's front face."""
    return front_face(layout[0], layout[1], layout[2])


# Bubbleling (BubblelingMotion, 64x32): a ball of light blue film.
BUBBLELING_BODY: Box = (0, 0, (6, 6, 6))
BUBBLELING_BULGE_X: Box = (0, 12, (8, 4, 4))
BUBBLELING_BULGE_Y: Box = (24, 0, (4, 8, 4))
BUBBLELING_BULGE_Z: Box = (24, 12, (4, 4, 8))
BUBBLELING_TAIL: tuple[Box, ...] = ((48, 0, (2, 2, 2)), (56, 0, (1, 1, 1)), (56, 2, (1, 1, 1)))
BUBBLELING_FILM: Palette = ((225, 250, 255, 215), (140, 205, 250, 190), (90, 140, 230, 200), (40, 70, 160, 230))
BUBBLELING_BULGE: Palette = ((235, 252, 255, 220), (160, 220, 252, 195), (100, 160, 235, 205), (40, 80, 170, 230))
BUBBLELING_TAIL_FOAM: Palette = ((255, 255, 255, 240), (230, 240, 252, 230), (180, 200, 236, 230), (90, 110, 170, 235))
BUBBLELING_EYE_GLOW: RGBA = (70, 110, 140, 255)


def _bubbleling_eyes(left: int, top: int) -> tuple[tuple[int, int], ...]:
    return (left, top + 1), (left + 3, top + 1)


def build_bubbleling() -> Pixels:
    """The Bubbleling: a rounded ball of light blue soap film with a foam tail and a happy face."""
    canvas = TextureCanvas(64, 32)
    soap_box(canvas, *BUBBLELING_BODY[:2], BUBBLELING_BODY[2], BUBBLELING_FILM)
    for layout in (BUBBLELING_BULGE_X, BUBBLELING_BULGE_Y, BUBBLELING_BULGE_Z):
        soap_box(canvas, *layout[:2], layout[2], BUBBLELING_BULGE)
    for layout in BUBBLELING_TAIL:
        box(canvas, layout, BUBBLELING_TAIL_FOAM, "pearl")
    left, top = face(BUBBLELING_BULGE_Z)
    for x, y in _bubbleling_eyes(left, top):
        canvas.set(x, y, FACE_DARK)
    canvas.set(left + 1, top + 2, FACE_DARK)
    canvas.set(left + 2, top + 2, FACE_DARK)
    canvas.dot(left, top + 2, BLUSH)
    canvas.dot(left + 3, top + 2, BLUSH)
    return canvas.pixels


def build_bubbleling_glow() -> Pixels:
    """The Bubbleling's glow layer: a sparkle in each eye."""
    canvas = TextureCanvas(64, 32)
    left, top = face(BUBBLELING_BULGE_Z)
    for x, y in _bubbleling_eyes(left, top):
        canvas.dot(x, y, BUBBLELING_EYE_GLOW)
    return canvas.pixels


# Foam Ram (FoamRamMotion, 64x64): dense white foam, a blue-grey face and pearly curled horns.
RAM_BODY: Box = (0, 0, (8, 7, 10))
RAM_FLUFF: Box = (0, 17, (6, 1, 8))
RAM_HEAD: Box = (36, 0, (6, 6, 5))
RAM_HORN: Box = (36, 11, (2, 2, 3))
RAM_HORN_TIP: Box = (46, 11, (1, 2, 1))
RAM_TAIL: Box = (50, 11, (2, 2, 2))
RAM_LEG: Box = (0, 26, (2, 6, 2))
RAM_FOAM: Palette = ((255, 255, 255, 255), (238, 244, 252, 255), (190, 205, 232, 255), (90, 100, 150, 255))
RAM_FACE: Palette = ((215, 225, 240, 255), (170, 185, 215, 255), (120, 130, 175, 255), (50, 55, 95, 255))
RAM_HORN_PEARL: Palette = ((255, 245, 225, 255), (240, 215, 180, 255), (200, 160, 130, 255), (110, 80, 60, 255))
RAM_LEGS: Palette = ((200, 210, 230, 255), (150, 165, 200, 255), (110, 120, 165, 255), (45, 50, 90, 255))


def build_foam_ram() -> Pixels:
    """The Foam Ram: a fluffy body of dense foam, a blue-grey face with a determined look, pearly horns."""
    canvas = TextureCanvas(64, 64)
    for layout in (RAM_BODY, RAM_FLUFF, RAM_TAIL):
        u, v, (w, h, d) = layout
        foam(canvas, u, v, 2 * (w + d), h + d, RAM_FOAM[1], u + v)
    box(canvas, RAM_HEAD, RAM_FACE, "plastic")
    box(canvas, RAM_HORN, RAM_HORN_PEARL, "pearl", ("ridges",))
    box(canvas, RAM_HORN_TIP, RAM_HORN_PEARL, "pearl")
    box(canvas, RAM_LEG, RAM_LEGS, "plastic")
    leg_left, leg_top = RAM_LEG[0], RAM_LEG[1] + RAM_LEG[2][2]
    paint_face_rect(canvas, leg_left, leg_top + 5, 8, 1, ((90, 90, 120, 255),) * 3 + ((30, 30, 50, 255),),
                    "rubber")
    left, top = face(RAM_HEAD)
    # A cap of foam over the brow, eyes under it, a little nose.
    foam(canvas, left, top, 6, 1, RAM_FOAM[1], 3)
    for x in (1, 4):
        canvas.set(left + x, top + 2, FACE_DARK)
        canvas.dot(left + x, top + 3, (250, 250, 255, 255))
        canvas.set(left + x, top + 3, FACE_DARK)
    canvas.set(left + 2, top + 4, (230, 150, 170, 255))
    canvas.set(left + 3, top + 4, (230, 150, 170, 255))
    return canvas.pixels


# Glow Jellyfish (GlowJellyfishMotion, 64x32): a slender teal jellyfish with a hanging lantern core.
GLOW_BELL: Box = (0, 0, (6, 3, 6))
GLOW_CAP: Box = (24, 0, (4, 2, 4))
GLOW_RIM: Box = (0, 9, (7, 1, 7))
GLOW_CORE: Box = (40, 0, (2, 2, 2))
GLOW_SEGMENTS: tuple[Box, ...] = tuple((48 + 4 * k, 0, (1, 3, 1)) for k in range(4))
GLOW_BELL_FILM: Palette = ((210, 255, 245, 200), (100, 225, 210, 150), (60, 160, 190, 175), (20, 80, 120, 225))
GLOW_CAP_FILM: Palette = ((230, 255, 240, 210), (140, 245, 215, 165), (70, 190, 190, 185), (20, 90, 120, 225))
GLOW_RIM_FILM: Palette = ((200, 250, 255, 215), (110, 210, 240, 185), (70, 150, 220, 200), (30, 70, 150, 230))
GLOW_CORE_GEM: Palette = ((255, 255, 220, 255), (240, 255, 140, 250), (150, 230, 90, 250), (60, 120, 40, 255))
GLOW_TENTACLE: Palette = ((210, 255, 245, 205), (120, 230, 220, 175), (70, 170, 200, 195), (30, 90, 140, 225))
GLOW_CORE_LIGHT: RGBA = (90, 140, 50, 255)
GLOW_TIP_LIGHT: RGBA = (35, 100, 90, 255)
GLOW_EYE_LIGHT: RGBA = (60, 120, 110, 255)


def _glow_jelly_eyes(left: int, top: int) -> tuple[tuple[int, int], ...]:
    return (left + 1, top + 1), (left + 4, top + 1)


def build_glow_jellyfish() -> Pixels:
    """The Glow Jellyfish: a teal see-through bell, a lime lantern core and long tentacles fading out."""
    canvas = TextureCanvas(64, 32)
    soap_box(canvas, *GLOW_BELL[:2], GLOW_BELL[2], GLOW_BELL_FILM)
    soap_box(canvas, *GLOW_CAP[:2], GLOW_CAP[2], GLOW_CAP_FILM)
    soap_box(canvas, *GLOW_RIM[:2], GLOW_RIM[2], GLOW_RIM_FILM)
    box(canvas, GLOW_CORE, GLOW_CORE_GEM, "gem")
    for index, layout in enumerate(GLOW_SEGMENTS):
        fade = index / (len(GLOW_SEGMENTS) - 1)
        palette = tuple(art_style.with_alpha(colour, round(colour[3] * (1.0 - 0.3 * fade)))
                        for colour in GLOW_TENTACLE)
        soap_box(canvas, *layout[:2], layout[2], palette)  # type: ignore[arg-type]
    left, top = face(GLOW_BELL)
    for x, y in _glow_jelly_eyes(left, top):
        canvas.set(x, y, FACE_DARK)
    return canvas.pixels


def build_glow_jellyfish_glow() -> Pixels:
    """The Glow Jellyfish's glow layer: the lantern core, the last tentacle beads and the eyes."""
    canvas = TextureCanvas(64, 32)
    glow_box(canvas, GLOW_CORE, GLOW_CORE_LIGHT)
    glow_box(canvas, GLOW_SEGMENTS[-1], GLOW_TIP_LIGHT)
    left, top = face(GLOW_BELL)
    for x, y in _glow_jelly_eyes(left, top):
        canvas.dot(x, y, GLOW_EYE_LIGHT)
    return canvas.pixels


# Soap Bee (SoapBeeMotion, 32x32): an amber bee with cream soap stripes and film wings.
BEE_BODY: Box = (0, 0, (3, 3, 4))
BEE_THORAX: Box = (0, 7, (2, 2, 2))
BEE_HEAD: Box = (8, 7, (2, 2, 2))
BEE_STINGER: Box = (16, 7, (1, 1, 1))
BEE_WINGS: tuple[Box, ...] = ((0, 11, (4, 1, 3)), (0, 15, (4, 1, 3)))
BEE_AMBER: Palette = ((255, 230, 140, 255), (250, 180, 60, 255), (200, 120, 40, 255), (100, 50, 20, 255))
BEE_STRIPE: RGBA = (255, 250, 235, 255)
BEE_DARK: Palette = ((110, 90, 120, 255), (70, 55, 80, 255), (45, 35, 55, 255), (20, 15, 25, 255))
BEE_STING: Palette = ((240, 250, 255, 255), (200, 225, 250, 255), (140, 170, 220, 255), (60, 80, 130, 255))
BEE_WING: Palette = ((240, 255, 255, 170), (200, 235, 255, 110), (150, 190, 250, 140), (90, 120, 200, 190))


def build_soap_bee() -> Pixels:
    """The Soap Bee: amber body with cream stripes, a dark head with shiny eyes, film wings and a soap sting."""
    canvas = TextureCanvas(32, 32)
    box(canvas, BEE_BODY, BEE_AMBER, "plastic")
    u, v, (w, h, d) = BEE_BODY
    # Stripes run round the body: a column on the top and on both sides at a third and two thirds of its length.
    for z in (1, 3):
        canvas.tint(u + d + 0, v + z, w, 1, BEE_STRIPE, 0.75)
        canvas.tint(u + z, v + d, 1, h, BEE_STRIPE, 0.75)
        canvas.tint(u + d + w + (d - 1 - z), v + d, 1, h, BEE_STRIPE, 0.75)
    box(canvas, BEE_THORAX, BEE_AMBER, "plastic")
    box(canvas, BEE_HEAD, BEE_DARK, "plastic")
    left, top = face(BEE_HEAD)
    canvas.dot(left, top, (200, 240, 255, 255))
    canvas.dot(left + 1, top, (200, 240, 255, 255))
    box(canvas, BEE_STINGER, BEE_STING, "metal")
    for layout in BEE_WINGS:
        soap_box(canvas, *layout[:2], layout[2], BEE_WING)
    return canvas.pixels


# Crystal Guardian (CrystalGuardianMotion, 64x64): a violet crystal core inside a clear shell.
GUARDIAN_BODY: Box = (0, 0, (8, 8, 8))
GUARDIAN_SHELL: Box = (0, 16, (10, 10, 10))
GUARDIAN_SPIKE_TOP: Box = (44, 0, (2, 4, 2))
GUARDIAN_SPIKE_SIDE: Box = (52, 0, (2, 3, 2))
GUARDIAN_HAND: Box = (40, 16, (3, 3, 3))
GUARDIAN_FRAGMENT: Box = (52, 16, (1, 2, 1))
GUARDIAN_CORE: Palette = ((235, 220, 255, 255), (160, 120, 245, 255), (100, 60, 200, 255), (40, 20, 100, 255))
GUARDIAN_GLASS: Palette = ((235, 250, 255, 120), (190, 225, 255, 60), (140, 170, 240, 90), (80, 100, 190, 170))
GUARDIAN_SPIKE: Palette = ((240, 250, 255, 255), (170, 220, 255, 255), (100, 150, 230, 255), (40, 60, 140, 255))
GUARDIAN_HAND_GEM: Palette = ((230, 215, 255, 255), (180, 140, 250, 255), (120, 80, 210, 255), (50, 25, 110, 255))
GUARDIAN_EYE: RGBA = (240, 255, 255, 255)
GUARDIAN_FRAGMENT_LIGHT: RGBA = (90, 70, 140, 255)
GUARDIAN_SPIKE_LIGHT: RGBA = (50, 90, 130, 255)


def build_crystal_guardian() -> Pixels:
    """The Crystal Guardian: a faceted violet core with bright eyes (painted bright: the shell in front would
    hide a glow layer), a clear glass shell, ice-blue spikes, gem hands and orbiting fragments."""
    canvas = TextureCanvas(64, 64)
    box(canvas, GUARDIAN_BODY, GUARDIAN_CORE, "gem")
    soap_box(canvas, *GUARDIAN_SHELL[:2], GUARDIAN_SHELL[2], GUARDIAN_GLASS)
    box(canvas, GUARDIAN_SPIKE_TOP, GUARDIAN_SPIKE, "gem")
    box(canvas, GUARDIAN_SPIKE_SIDE, GUARDIAN_SPIKE, "gem")
    box(canvas, GUARDIAN_HAND, GUARDIAN_HAND_GEM, "gem")
    box(canvas, GUARDIAN_FRAGMENT, GUARDIAN_SPIKE, "gem")
    left, top = face(GUARDIAN_BODY)
    for x in (2, 5):
        canvas.set(left + x, top + 3, GUARDIAN_EYE)
        canvas.set(left + x, top + 4, (170, 230, 255, 255))
    for x in range(3, 5):
        canvas.set(left + x, top + 6, (60, 30, 120, 255))
    return canvas.pixels


def build_crystal_guardian_glow() -> Pixels:
    """The Crystal Guardian's glow layer: the orbiting fragments and the top spike."""
    canvas = TextureCanvas(64, 64)
    glow_box(canvas, GUARDIAN_FRAGMENT, GUARDIAN_FRAGMENT_LIGHT)
    glow_box(canvas, GUARDIAN_SPIKE_TOP, GUARDIAN_SPIKE_LIGHT)
    return canvas.pixels



def texel_dot(canvas: TextureCanvas, cx: float, cy: float, radius: float, colour: RGBA) -> None:
    """A round dot centred on a point given in texels (finer than one model pixel), for small faces."""
    for ty in range(int(cy - radius) - 1, int(cy + radius) + 2):
        for tx in range(int(cx - radius) - 1, int(cx + radius) + 2):
            if math.hypot(tx + 0.5 - cx, ty + 0.5 - cy) <= radius:
                canvas.set_texel(tx, ty, colour)


def rainbow_patches(canvas: TextureCanvas, layout: Box, saturation: float = 0.55) -> None:
    """Harlequin patches: every model pixel of a box layout's faces tinted a hue running diagonally."""
    u, v, (width, height, depth) = layout
    for y in range(v, v + depth + height):
        for x in range(u, u + 2 * (width + depth)):
            if y < v + depth and not (u + depth <= x < u + depth + 2 * width):
                continue
            hue = ((x + y) // 2 * 0.13) % 1.0
            canvas.tint(x, y, 1, 1, art_style.rainbow(hue, saturation, 1.0), 0.55)


# Foam Bubbler (FoamBubblerMotion, 64x64): a dark iron pot boiling over with foam.
BUBBLER_POT: Box = (0, 0, (8, 7, 8))
BUBBLER_RIM: Box = (0, 15, (10, 2, 10))
BUBBLER_FOAM: Box = (32, 0, (7, 3, 7))
BUBBLER_BUBBLE: Box = (40, 15, (2, 2, 2))
BUBBLER_HANDLE: Box = (48, 15, (2, 2, 2))
BUBBLER_LEG: Box = (0, 27, (2, 4, 2))
BUBBLER_IRON: Palette = ((130, 150, 175, 255), (75, 92, 115, 255), (45, 55, 75, 255), (18, 22, 34, 255))
BUBBLER_RIM_METAL: Palette = ((175, 190, 210, 255), (110, 125, 150, 255), (70, 80, 105, 255), (25, 30, 45, 255))
BUBBLER_BRASS: Palette = ((255, 230, 150, 255), (220, 165, 70, 255), (150, 100, 40, 255), (70, 40, 15, 255))
BUBBLER_LEGS: Palette = ((90, 95, 120, 255), (60, 62, 85, 255), (40, 40, 58, 255), (15, 15, 25, 255))
BUBBLER_FROTH: RGBA = (240, 246, 252, 255)
BUBBLER_EYE: RGBA = (255, 190, 90, 255)
BUBBLER_EYE_GLOW: RGBA = (150, 90, 30, 255)


def build_foam_bubbler() -> Pixels:
    """The Foam Bubbler: dark iron pot, a bright rim, brass handles, frothing foam and glowing ember eyes."""
    canvas = TextureCanvas(64, 64)
    box(canvas, BUBBLER_POT, BUBBLER_IRON, "metal", ("rivets",))
    box(canvas, BUBBLER_RIM, BUBBLER_RIM_METAL, "metal")
    u, v, (w, h, d) = BUBBLER_FOAM
    foam(canvas, u, v, 2 * (w + d), h + d, BUBBLER_FROTH, 11)
    soap_box(canvas, *BUBBLER_BUBBLE[:2], BUBBLER_BUBBLE[2],
             ((245, 255, 255, 200), (200, 235, 255, 130), (150, 190, 240, 160), (80, 110, 180, 210)))
    box(canvas, BUBBLER_HANDLE, BUBBLER_BRASS, "metal")
    box(canvas, BUBBLER_LEG, BUBBLER_LEGS, "rubber")
    left, top = face(BUBBLER_POT)
    scale = canvas.scale
    for x in (2.5, 5.5):
        texel_dot(canvas, (left + x) * scale, (top + 2.5) * scale, 0.45 * scale, BUBBLER_EYE)
    for x in range(3, 5):
        canvas.set(left + x, top + 4, (25, 20, 30, 255))
    return canvas.pixels


def build_foam_bubbler_glow() -> Pixels:
    """The Foam Bubbler's glow layer: its ember eyes."""
    canvas = TextureCanvas(64, 64)
    left, top = face(BUBBLER_POT)
    scale = canvas.scale
    for x in (2.5, 5.5):
        texel_dot(canvas, (left + x) * scale, (top + 2.5) * scale, 0.45 * scale, BUBBLER_EYE_GLOW)
    return canvas.pixels


# Rainbow Puppet (RainbowPuppetMotion, 64x32): a jester marionette in rainbow patches.
PUPPET_BAR: Box = (0, 0, (10, 1, 1))
PUPPET_STRING: Box = (0, 4, (1, 16, 1))
PUPPET_BODY: Box = (8, 4, (4, 5, 2))
PUPPET_HEAD: Box = (20, 4, (4, 4, 4))
PUPPET_HAT: Box = (36, 4, (3, 2, 3))
PUPPET_POMPOM: Box = (48, 4, (1, 1, 1))
PUPPET_RUFF: Box = (16, 22, (5, 1, 3))
PUPPET_LIMBS: tuple[Box, ...] = ((0, 22, (1, 4, 1)), (4, 22, (1, 4, 1)), (8, 22, (1, 4, 1)), (12, 22, (1, 4, 1)))
PUPPET_WOOD: Palette = ((235, 195, 145, 255), (190, 140, 95, 255), (130, 90, 60, 255), (60, 38, 24, 255))
PUPPET_THREAD: Palette = ((255, 255, 255, 230), (240, 240, 250, 210), (200, 200, 230, 210), (150, 150, 190, 220))
PUPPET_CLOTH: Palette = ((255, 255, 255, 255), (235, 235, 245, 255), (190, 190, 215, 255), (90, 90, 130, 255))
PUPPET_PORCELAIN: Palette = ((255, 252, 245, 255), (245, 235, 225, 255), (205, 190, 190, 255), (110, 90, 110, 255))
PUPPET_GOLD: Palette = ((255, 245, 170, 255), (250, 210, 80, 255), (200, 150, 40, 255), (100, 70, 15, 255))


def build_rainbow_puppet() -> Pixels:
    """The Rainbow Puppet: a wooden bar, white threads, a porcelain face and a jester suit of rainbow patches."""
    canvas = TextureCanvas(64, 32)
    box(canvas, PUPPET_BAR, PUPPET_WOOD, "wood")
    box(canvas, PUPPET_STRING, PUPPET_THREAD, "plastic")
    box(canvas, PUPPET_BODY, PUPPET_CLOTH, "rubber")
    rainbow_patches(canvas, PUPPET_BODY)
    box(canvas, PUPPET_HEAD, PUPPET_PORCELAIN, "pearl")
    box(canvas, PUPPET_HAT, PUPPET_CLOTH, "rubber")
    rainbow_patches(canvas, PUPPET_HAT, 0.7)
    box(canvas, PUPPET_POMPOM, PUPPET_GOLD, "metal")
    box(canvas, PUPPET_RUFF, PUPPET_CLOTH, "rubber", ("ridges",))
    for index, layout in enumerate(PUPPET_LIMBS):
        box(canvas, layout, PUPPET_CLOTH, "rubber")
        rainbow_patches(canvas, layout)
        u, v, (w, h, d) = layout
        canvas.tint(u, v + d + h - 1, 2 * (w + d), 1, (60, 50, 80, 255), 0.7)
    left, top = face(PUPPET_HEAD)
    scale = canvas.scale
    for x in (1.0, 3.0):
        texel_dot(canvas, (left + x) * scale, (top + 1.6) * scale, 0.32 * scale, FACE_DARK)
        texel_dot(canvas, (left + x) * scale, (top + 2.6) * scale, 0.3 * scale, BLUSH)
    for tx in range(int((left + 1.4) * scale), int((left + 2.6) * scale)):
        canvas.set_texel(tx, int((top + 3.0) * scale), (200, 60, 90, 255))
    return canvas.pixels


# Storm Bubble (StormBubbleMotion, 64x64): a soap bubble with a thundercloud and lightning prongs.
STORM_SHELL: Box = (0, 0, (10, 10, 10))
STORM_CLOUD: Box = (0, 20, (6, 3, 6))
STORM_PUFF: Box = (24, 20, (4, 2, 4))
STORM_BOLT: Box = (40, 20, (1, 4, 1))
STORM_BOLT_TIP: Box = (44, 20, (1, 3, 1))
STORM_FILM: Palette = ((230, 240, 255, 150), (170, 185, 230, 70), (120, 130, 200, 110), (60, 60, 140, 200))
STORM_CLOUD_GREY: Palette = ((190, 195, 225, 255), (120, 120, 160, 255), (80, 75, 115, 255), (35, 30, 55, 255))
STORM_BOLT_YELLOW: Palette = ((255, 255, 220, 255), (255, 235, 100, 255), (230, 170, 40, 255), (120, 80, 10, 255))
STORM_EYE: RGBA = (255, 245, 160, 255)
STORM_EYE_GLOW: RGBA = (130, 120, 50, 255)
STORM_BOLT_GLOW: RGBA = (150, 135, 50, 255)


def _storm_eyes(canvas: TextureCanvas, colour: RGBA) -> None:
    left, top = face(STORM_SHELL)
    scale = canvas.scale
    for x in (3.3, 6.7):
        texel_dot(canvas, (left + x) * scale, (top + 4.0) * scale, 0.5 * scale, colour)


def build_storm_bubble() -> Pixels:
    """The Storm Bubble: a clear violet-tinted film, a churning grey cloud, yellow prongs and stormy eyes."""
    canvas = TextureCanvas(64, 64)
    soap_box(canvas, *STORM_SHELL[:2], STORM_SHELL[2], STORM_FILM)
    box(canvas, STORM_CLOUD, STORM_CLOUD_GREY, "rubber")
    box(canvas, STORM_PUFF, STORM_CLOUD_GREY, "rubber")
    box(canvas, STORM_BOLT, STORM_BOLT_YELLOW, "gem")
    box(canvas, STORM_BOLT_TIP, STORM_BOLT_YELLOW, "gem")
    _storm_eyes(canvas, STORM_EYE)
    left, top = face(STORM_SHELL)
    scale = canvas.scale
    for side, x0 in ((1, 2.2), (-1, 7.8)):
        for step in range(int(1.6 * scale)):
            tx = int((left + x0) * scale) + side * step
            ty = int((top + 2.8) * scale + step * 0.45)
            canvas.set_texel(tx, ty, (60, 50, 110, 230))
    return canvas.pixels


def build_storm_bubble_glow() -> Pixels:
    """The Storm Bubble's glow layer: the lightning prongs and its eyes."""
    canvas = TextureCanvas(64, 64)
    glow_box(canvas, STORM_BOLT, STORM_BOLT_GLOW)
    glow_box(canvas, STORM_BOLT_TIP, STORM_BOLT_GLOW)
    _storm_eyes(canvas, STORM_EYE_GLOW)
    return canvas.pixels


# Abyssal Angler (AbyssalAnglerMotion, 64x64): a dark gel anglerfish with a glowing lure.
ANGLER_BODY: Box = (0, 0, (7, 7, 8))
ANGLER_JAW: Box = (0, 15, (6, 2, 5))
ANGLER_TEETH: Box = (22, 15, (5, 1, 1))
ANGLER_STALK: Box = (30, 0, (1, 4, 1))
ANGLER_ARM: Box = (34, 0, (1, 1, 3))
ANGLER_LURE: Box = (42, 0, (2, 2, 2))
ANGLER_TAIL: Box = (0, 22, (3, 4, 4))
ANGLER_TAIL_FIN: Box = (14, 22, (1, 6, 3))
ANGLER_FIN: Box = (22, 22, (3, 1, 3))
ANGLER_GEL: Palette = ((95, 115, 190, 255), (45, 60, 130, 255), (28, 36, 90, 255), (10, 12, 40, 255))
ANGLER_JAW_GEL: Palette = ((120, 140, 200, 255), (65, 80, 150, 255), (38, 45, 105, 255), (12, 15, 45, 255))
ANGLER_BONE: Palette = ((255, 255, 250, 255), (235, 235, 230, 255), (190, 190, 200, 255), (90, 90, 110, 255))
ANGLER_STALK_GEL: Palette = ((80, 95, 160, 255), (45, 55, 115, 255), (28, 34, 80, 255), (10, 12, 35, 255))
ANGLER_LURE_GEM: Palette = ((230, 255, 250, 255), (120, 250, 225, 255), (40, 190, 180, 255), (10, 90, 90, 255))
ANGLER_FIN_FILM: Palette = ((150, 180, 255, 200), (80, 110, 210, 160), (50, 70, 160, 180), (20, 30, 90, 220))
ANGLER_SPECK: RGBA = (110, 240, 220, 255)
ANGLER_EYE: RGBA = (210, 255, 250, 255)
ANGLER_LURE_GLOW: RGBA = (60, 160, 145, 255)
ANGLER_SPECK_GLOW: RGBA = (35, 100, 90, 255)
#: Bioluminescent specks on the body's sides, in model pixels of the layout.
ANGLER_SPECKS: tuple[tuple[int, int], ...] = ((2, 10), (5, 12), (3, 13), (24, 10), (26, 12), (23, 13), (10, 3),
                                                 (12, 5))


def _angler_eyes(canvas: TextureCanvas, colour: RGBA) -> None:
    left, top = face(ANGLER_BODY)
    scale = canvas.scale
    for x in (1.5, 5.5):
        texel_dot(canvas, (left + x) * scale, (top + 1.8) * scale, 0.42 * scale, colour)


def build_abyssal_angler() -> Pixels:
    """The Abyssal Angler: deep navy gel with glowing specks, pale eyes, white needle teeth and a teal lure."""
    canvas = TextureCanvas(64, 64)
    box(canvas, ANGLER_BODY, ANGLER_GEL, "glass")
    box(canvas, ANGLER_JAW, ANGLER_JAW_GEL, "glass")
    box(canvas, ANGLER_TEETH, ANGLER_BONE, "pearl")
    box(canvas, ANGLER_STALK, ANGLER_STALK_GEL, "rubber")
    box(canvas, ANGLER_ARM, ANGLER_STALK_GEL, "rubber")
    box(canvas, ANGLER_LURE, ANGLER_LURE_GEM, "gem")
    box(canvas, ANGLER_TAIL, ANGLER_GEL, "glass")
    soap_box(canvas, *ANGLER_TAIL_FIN[:2], ANGLER_TAIL_FIN[2], ANGLER_FIN_FILM)
    soap_box(canvas, *ANGLER_FIN[:2], ANGLER_FIN[2], ANGLER_FIN_FILM)
    for x, y in ANGLER_SPECKS:
        canvas.dot(x, y, ANGLER_SPECK)
    _angler_eyes(canvas, ANGLER_EYE)
    return canvas.pixels


def build_abyssal_angler_glow() -> Pixels:
    """The Abyssal Angler's glow layer: the lure, the eyes and the specks."""
    canvas = TextureCanvas(64, 64)
    glow_box(canvas, ANGLER_LURE, ANGLER_LURE_GLOW)
    for x, y in ANGLER_SPECKS:
        canvas.dot(x, y, ANGLER_SPECK_GLOW)
    _angler_eyes(canvas, ANGLER_LURE_GLOW)
    return canvas.pixels


# Celestial Spirit (CelestialSpiritMotion, 64x64): a radiant star core with rings, stars and film wings.
SPIRIT_CORE: Box = (0, 0, (5, 5, 5))
SPIRIT_RAY_V: Box = (20, 0, (1, 3, 1))
SPIRIT_RAY_H: Box = (24, 0, (3, 1, 1))
SPIRIT_RING_LONG: Box = (0, 10, (12, 1, 1))
SPIRIT_RING_SIDE: Box = (0, 12, (1, 1, 10))
SPIRIT_STAR: Box = (32, 0, (2, 2, 2))
SPIRIT_WING: Box = (40, 0, (5, 6, 1))
SPIRIT_GOLD: Palette = ((255, 255, 230, 255), (255, 220, 110, 255), (235, 160, 50, 255), (130, 70, 20, 255))
SPIRIT_RAY: Palette = ((255, 255, 240, 255), (255, 240, 170, 255), (240, 200, 100, 255), (150, 100, 30, 255))
SPIRIT_SILVER: Palette = ((245, 250, 255, 255), (200, 220, 250, 255), (140, 160, 210, 255), (60, 70, 120, 255))
SPIRIT_WING_FILM: Palette = ((255, 250, 255, 170), (235, 215, 255, 100), (190, 170, 240, 140), (120, 100, 190, 200))
SPIRIT_CORE_GLOW: RGBA = (150, 120, 50, 255)
SPIRIT_RAY_GLOW: RGBA = (130, 115, 60, 255)
SPIRIT_RING_GLOW: RGBA = (60, 75, 110, 255)


def build_celestial_spirit() -> Pixels:
    """The Celestial Spirit: a golden star core with a serene sleeping face, pale rays, silver rings, little
    stars and pastel film wings."""
    canvas = TextureCanvas(64, 64)
    box(canvas, SPIRIT_CORE, SPIRIT_GOLD, "gem")
    box(canvas, SPIRIT_RAY_V, SPIRIT_RAY, "gem")
    box(canvas, SPIRIT_RAY_H, SPIRIT_RAY, "gem")
    box(canvas, SPIRIT_RING_LONG, SPIRIT_SILVER, "metal")
    box(canvas, SPIRIT_RING_SIDE, SPIRIT_SILVER, "metal")
    box(canvas, SPIRIT_STAR, SPIRIT_RAY, "gem")
    soap_box(canvas, *SPIRIT_WING[:2], SPIRIT_WING[2], SPIRIT_WING_FILM)
    left, top = face(SPIRIT_CORE)
    scale = canvas.scale
    for x0 in (1.0, 3.0):
        for step in range(int(1.0 * scale)):
            tx = int((left + x0) * scale) + step
            ty = int((top + 2.0) * scale + 0.25 * scale * math.sin(math.pi * step / scale))
            canvas.set_texel(tx, ty, (130, 70, 30, 255))
    texel_dot(canvas, (left + 2.5) * scale, (top + 3.5) * scale, 0.25 * scale, (200, 90, 60, 255))
    return canvas.pixels


def build_celestial_spirit_glow() -> Pixels:
    """The Celestial Spirit's glow layer: the core, rays, stars and a faint shine on the rings."""
    canvas = TextureCanvas(64, 64)
    glow_box(canvas, SPIRIT_CORE, SPIRIT_CORE_GLOW)
    for layout in (SPIRIT_RAY_V, SPIRIT_RAY_H, SPIRIT_STAR):
        glow_box(canvas, layout, SPIRIT_RAY_GLOW)
    for layout in (SPIRIT_RING_LONG, SPIRIT_RING_SIDE):
        glow_box(canvas, layout, SPIRIT_RING_GLOW)
    return canvas.pixels



# ---------------------------------------------------------------------------------------------------------------
# Wild bubble creatures
# ---------------------------------------------------------------------------------------------------------------

# Bubble Crab (BubbleCrabMotion, 64x32): a coral-red crab with a soap bubble full of crystals on its back.
CRAB_BODY: Box = (0, 0, (8, 4, 6))
CRAB_BUBBLE: Box = (28, 0, (6, 5, 5))
CRAB_EYE: Box = (50, 0, (1, 3, 1))
CRAB_CLAW: Box = (0, 10, (3, 2, 3))
CRAB_PINCER: Box = (12, 10, (2, 1, 2))
CRAB_LEG: Box = (20, 10, (4, 1, 1))
CRAB_SHELL: Palette = ((255, 190, 160, 255), (235, 120, 95, 255), (180, 70, 65, 255), (80, 25, 30, 255))
CRAB_CLAW_SHELL: Palette = ((255, 205, 175, 255), (245, 140, 105, 255), (190, 80, 70, 255), (85, 28, 30, 255))
CRAB_LEGS: Palette = ((250, 170, 140, 255), (215, 105, 85, 255), (160, 60, 55, 255), (70, 22, 25, 255))
CRAB_FILM: Palette = ((235, 252, 255, 190), (160, 225, 250, 110), (110, 170, 235, 150), (50, 90, 170, 210))
CRAB_CRYSTAL: RGBA = (150, 240, 250, 255)


def build_bubble_crab() -> Pixels:
    """The Bubble Crab: coral-red shell, pale claws, a clear bubble with cyan crystals inside, beady eyes."""
    canvas = TextureCanvas(64, 32)
    box(canvas, CRAB_BODY, CRAB_SHELL, "plastic", ("seam",))
    soap_box(canvas, *CRAB_BUBBLE[:2], CRAB_BUBBLE[2], CRAB_FILM)
    u, v, (w, _, d) = CRAB_BUBBLE
    # Crystals seen through the bubble's sides.
    for x, y in ((u + 1, v + d + 3), (u + d + 2, v + d + 2), (u + d + 3, v + d + 3), (u + d + w + 2, v + d + 3),
                 (u + 2 * d + w + 3, v + d + 2), (u + d + 2, v + 2)):
        canvas.dot(x, y, CRAB_CRYSTAL)
    box(canvas, CRAB_EYE, CRAB_LEGS, "plastic")
    eu, ev, (ew, _, ed) = CRAB_EYE
    canvas.tint(eu, ev, 2 * (ew + ed), ed + 1, (20, 18, 30, 255), 0.85)
    box(canvas, CRAB_CLAW, CRAB_CLAW_SHELL, "plastic")
    box(canvas, CRAB_PINCER, CRAB_CLAW_SHELL, "plastic")
    box(canvas, CRAB_LEG, CRAB_LEGS, "plastic")
    left, top = face(CRAB_BODY)
    scale = canvas.scale
    for x in range(int((left + 3.0) * scale), int((left + 5.0) * scale)):
        canvas.set_texel(x, int((top + 2.6) * scale), (90, 25, 35, 255))
    return canvas.pixels


# Foam Golem (FoamGolemMotion, 64x64): packed blue-white foam with a dense glowing core.
GOLEM_TORSO: Box = (0, 0, (12, 10, 8))
GOLEM_CORE: Box = (32, 34, (3, 3, 1))
GOLEM_FROTH: Box = (0, 34, (10, 3, 6))
GOLEM_HEAD: Box = (40, 0, (6, 5, 6))
GOLEM_ARMS: tuple[Box, ...] = ((0, 18, (4, 12, 4)), (16, 18, (4, 12, 4)))
GOLEM_LEGS: tuple[Box, ...] = ((32, 18, (4, 10, 4)), (48, 18, (4, 10, 4)))
GOLEM_FOAM: RGBA = (215, 228, 245, 255)
GOLEM_FOAM_DARK: RGBA = (170, 190, 222, 255)
GOLEM_FRESH: RGBA = (250, 252, 255, 255)
GOLEM_CORE_GEM: Palette = ((230, 250, 255, 255), (120, 210, 250, 255), (50, 130, 210, 255), (15, 50, 110, 255))
GOLEM_EYE: RGBA = (40, 60, 110, 255)
GOLEM_CORE_GLOW: RGBA = (40, 90, 130, 255)
GOLEM_EYE_GLOW: RGBA = (50, 80, 120, 255)


def _box_foam(canvas: TextureCanvas, layout: Box, colour: RGBA, seed: int) -> None:
    u, v, (w, h, d) = layout
    foam(canvas, u, v, 2 * (w + d), h + d, colour, seed)


def _golem_eyes(canvas: TextureCanvas, colour: RGBA) -> None:
    left, top = face(GOLEM_HEAD)
    scale = canvas.scale
    for x in (1.6, 4.4):
        texel_dot(canvas, (left + x) * scale, (top + 2.3) * scale, 0.5 * scale, colour)


def build_foam_golem() -> Pixels:
    """The Foam Golem: heavy blue-white foam, darker on the limbs, fresh froth on its shoulders, a blue core."""
    canvas = TextureCanvas(64, 64)
    _box_foam(canvas, GOLEM_TORSO, GOLEM_FOAM, 1)
    _box_foam(canvas, GOLEM_HEAD, GOLEM_FOAM, 2)
    _box_foam(canvas, GOLEM_FROTH, GOLEM_FRESH, 3)
    for index, layout in enumerate(GOLEM_ARMS + GOLEM_LEGS):
        _box_foam(canvas, layout, GOLEM_FOAM_DARK, 4 + index)
    box(canvas, GOLEM_CORE, GOLEM_CORE_GEM, "gem")
    _golem_eyes(canvas, GOLEM_EYE)
    return canvas.pixels


def build_foam_golem_glow() -> Pixels:
    """The Foam Golem's glow layer: its core and its eyes."""
    canvas = TextureCanvas(64, 64)
    glow_box(canvas, GOLEM_CORE, GOLEM_CORE_GLOW)
    _golem_eyes(canvas, GOLEM_EYE_GLOW)
    return canvas.pixels


# Amber Hopper (AmberHopperMotion, 64x32): see-through amber jelly around a bright fizzing core.
HOPPER_CORE: Box = (36, 0, (4, 3, 4))
HOPPER_BODY: Box = (0, 0, (7, 5, 7))
HOPPER_EYE: Box = (28, 0, (2, 2, 2))
HOPPER_BACK_LEG: Box = (0, 12, (2, 4, 3))
HOPPER_FRONT_LEG: Box = (10, 12, (1, 4, 1))
HOPPER_JELLY: Palette = ((255, 225, 150, 200), (250, 165, 50, 160), (215, 105, 25, 185), (110, 45, 10, 225))
HOPPER_CORE_GEM: Palette = ((255, 255, 220, 255), (255, 220, 110, 255), (245, 160, 40, 255), (130, 70, 10, 255))
HOPPER_LIMB: Palette = ((255, 210, 120, 235), (240, 150, 45, 225), (200, 95, 25, 230), (100, 40, 10, 240))
HOPPER_EYE_BALL: Palette = ((255, 250, 230, 255), (250, 235, 200, 255), (215, 190, 150, 255), (100, 70, 40, 255))
HOPPER_CORE_GLOW: RGBA = (130, 90, 30, 255)


def build_amber_hopper() -> Pixels:
    """The Amber Hopper: translucent amber jelly with a glowing core, cream eyes with slit pupils, a wide mouth."""
    canvas = TextureCanvas(64, 32)
    box(canvas, HOPPER_CORE, HOPPER_CORE_GEM, "gem")
    soap_box(canvas, *HOPPER_BODY[:2], HOPPER_BODY[2], HOPPER_JELLY)
    box(canvas, HOPPER_EYE, HOPPER_EYE_BALL, "pearl")
    left, top = face(HOPPER_EYE)
    scale = canvas.scale
    for ty in range(int((top + 0.3) * scale), int((top + 1.7) * scale)):
        canvas.set_texel(int((left + 1.0) * scale), ty, (30, 15, 10, 255))
        canvas.set_texel(int((left + 1.0) * scale) - 1, ty, (30, 15, 10, 255))
    box(canvas, HOPPER_BACK_LEG, HOPPER_LIMB, "glass")
    box(canvas, HOPPER_FRONT_LEG, HOPPER_LIMB, "glass")
    left, top = face(HOPPER_BODY)
    for tx in range(int((left + 1.0) * scale), int((left + 6.0) * scale)):
        canvas.set_texel(tx, int((top + 3.4) * scale), (110, 40, 15, 240))
    return canvas.pixels


def build_amber_hopper_glow() -> Pixels:
    """The Amber Hopper's glow layer: its fizzing core."""
    canvas = TextureCanvas(64, 32)
    glow_box(canvas, HOPPER_CORE, HOPPER_CORE_GLOW)
    return canvas.pixels


# Soap Moth (SoapMothMotion, 64x32): a fluffy white body with iridescent soap-film wings.
MOTH_BODY: Box = (0, 0, (2, 2, 6))
MOTH_HEAD: Box = (16, 0, (2, 2, 2))
MOTH_ANTENNA: Box = (24, 0, (1, 3, 1))
MOTH_WINGS: tuple[Box, ...] = ((0, 8, (8, 1, 6)), (0, 15, (8, 1, 6)))
MOTH_HIND_WINGS: tuple[Box, ...] = ((28, 8, (5, 1, 4)), (28, 13, (5, 1, 4)))
MOTH_FLUFF: RGBA = (248, 246, 252, 255)
MOTH_FUR: Palette = ((255, 255, 255, 255), (240, 236, 248, 255), (200, 192, 225, 255), (110, 100, 150, 255))
MOTH_FEELER: Palette = ((255, 245, 220, 255), (235, 215, 180, 255), (190, 165, 130, 255), (90, 70, 50, 255))
MOTH_WING_GLOW: RGBA = (40, 30, 60, 255)


def _moth_wing(canvas: TextureCanvas, layout: Box, seed: float) -> None:
    """A soap-film wing: rainbow swirls fading into pale edges, with an eye spot on top and bottom."""
    u, v, (w, h, d) = layout
    scale = canvas.scale
    for ty in range(v * scale, (v + d + h) * scale):
        for tx in range(u * scale, (u + 2 * (w + d)) * scale):
            local_x, local_y = tx / scale - u, ty / scale - v
            hue = (seed + local_x * 0.06 + local_y * 0.09 + 0.08 * math.sin(local_x * 1.3)) % 1.0
            canvas.set_texel(tx, ty, art_style.with_alpha(art_style.rainbow(hue, 0.35, 1.0), 165))
    for cx, cy in ((u + d + w * 0.6, v + d * 0.5), (u + d + w + w * 0.4, v + d * 0.5)):
        texel_dot(canvas, cx * scale, cy * scale, 0.9 * scale, (90, 70, 150, 220))
        texel_dot(canvas, cx * scale, cy * scale, 0.45 * scale, (250, 250, 255, 240))


def build_soap_moth() -> Pixels:
    """The Soap Moth: a white furry body and head, cream feelers, dark eyes, rainbow soap-film wings."""
    canvas = TextureCanvas(64, 32)
    box(canvas, MOTH_BODY, MOTH_FUR, "rubber")
    box(canvas, MOTH_HEAD, MOTH_FUR, "rubber")
    box(canvas, MOTH_ANTENNA, MOTH_FEELER, "rubber")
    for index, layout in enumerate(MOTH_WINGS + MOTH_HIND_WINGS):
        _moth_wing(canvas, layout, index * 0.23)
    left, top = face(MOTH_HEAD)
    canvas.set(left, top, (30, 25, 50, 255))
    canvas.set(left + 1, top, (30, 25, 50, 255))
    return canvas.pixels


def build_soap_moth_glow() -> Pixels:
    """The Soap Moth's glow layer: a faint shimmer of its wings in the dark."""
    canvas = TextureCanvas(64, 32)
    for layout in MOTH_WINGS + MOTH_HIND_WINGS:
        glow_box(canvas, layout, MOTH_WING_GLOW)
    return canvas.pixels


# Pearl Turtle (PearlTurtleMotion, 64x64): a mother-of-pearl shell with a big pearl, sea-green skin.
TURTLE_BELLY: Box = (0, 28, (9, 2, 11))
TURTLE_SHELL: Box = (0, 0, (10, 4, 12))
TURTLE_DOME: Box = (0, 16, (8, 2, 10))
TURTLE_PEARL: Box = (44, 0, (3, 3, 3))
TURTLE_HEAD: Box = (44, 6, (4, 3, 4))
TURTLE_TAIL: Box = (48, 16, (1, 1, 2))
TURTLE_LEG: Box = (36, 16, (3, 5, 3))
TURTLE_NACRE: Palette = ((250, 245, 255, 255), (220, 210, 235, 255), (170, 160, 200, 255), (80, 70, 110, 255))
TURTLE_PLATE: Palette = ((255, 245, 215, 255), (235, 215, 170, 255), (190, 165, 120, 255), (95, 75, 50, 255))
TURTLE_SKIN: Palette = ((170, 230, 200, 255), (95, 180, 150, 255), (55, 125, 105, 255), (20, 60, 50, 255))
TURTLE_PEARL_GEM: Palette = ((255, 255, 255, 255), (245, 240, 250, 255), (210, 200, 225, 255), (120, 110, 140, 255))
TURTLE_PEARL_GLOW: RGBA = (70, 65, 80, 255)


def build_pearl_turtle() -> Pixels:
    """The Pearl Turtle: a nacre shell with plate lines, a cream belly, sea-green skin and a big white pearl."""
    canvas = TextureCanvas(64, 64)
    box(canvas, TURTLE_BELLY, TURTLE_PLATE, "plastic", ("seam",))
    box(canvas, TURTLE_SHELL, TURTLE_NACRE, "pearl", ("ridges",))
    box(canvas, TURTLE_DOME, TURTLE_NACRE, "pearl", ("seam",))
    box(canvas, TURTLE_PEARL, TURTLE_PEARL_GEM, "pearl")
    box(canvas, TURTLE_HEAD, TURTLE_SKIN, "plastic")
    box(canvas, TURTLE_TAIL, TURTLE_SKIN, "plastic")
    box(canvas, TURTLE_LEG, TURTLE_SKIN, "plastic")
    left, top = face(TURTLE_HEAD)
    scale = canvas.scale
    for x in (0.9, 3.1):
        texel_dot(canvas, (left + x) * scale, (top + 1.2) * scale, 0.35 * scale, (15, 25, 25, 255))
    for tx in range(int((left + 1.5) * scale), int((left + 2.5) * scale)):
        canvas.set_texel(tx, int((top + 2.2) * scale), (20, 55, 45, 255))
    return canvas.pixels


def build_pearl_turtle_glow() -> Pixels:
    """The Pearl Turtle's glow layer: a soft shine of its pearl."""
    canvas = TextureCanvas(64, 64)
    glow_box(canvas, TURTLE_PEARL, TURTLE_PEARL_GLOW)
    return canvas.pixels


# Bubble Mimic (BubbleMimicMotion, 64x64): a big soap bubble outside, a dark maw with teeth inside.
MIMIC_LOWER: Box = (0, 0, (12, 6, 12))
MIMIC_UPPER: Box = (0, 18, (12, 6, 12))
MIMIC_TEETH: tuple[Box, ...] = ((0, 36, (10, 2, 1)), (0, 39, (10, 2, 1)))
MIMIC_TONGUE: Box = (24, 36, (4, 1, 6))
MIMIC_EYE: Box = (48, 0, (3, 3, 3))
MIMIC_FILM: Palette = ((240, 252, 255, 205), (170, 220, 250, 150), (110, 160, 230, 175), (50, 80, 160, 220))
MIMIC_MAW: RGBA = (40, 18, 50, 255)
MIMIC_BONE: Palette = ((255, 255, 245, 255), (240, 235, 220, 255), (200, 190, 175, 255), (100, 90, 80, 255))
MIMIC_FLESH: Palette = ((255, 150, 190, 255), (225, 85, 140, 255), (170, 50, 100, 255), (80, 15, 45, 255))
MIMIC_EYE_BALL: Palette = ((255, 255, 240, 255), (250, 245, 210, 255), (220, 205, 160, 255), (110, 95, 60, 255))
MIMIC_PUPIL: RGBA = (200, 30, 60, 255)
MIMIC_PUPIL_GLOW: RGBA = (130, 20, 40, 255)
MIMIC_BAIT: RGBA = (150, 240, 250, 255)


def _mimic_pupils(canvas: TextureCanvas, colour: RGBA) -> None:
    left, top = face(MIMIC_EYE)
    scale = canvas.scale
    texel_dot(canvas, (left + 1.5) * scale, (top + 1.5) * scale, 0.6 * scale, colour)


def build_bubble_mimic() -> Pixels:
    """The Bubble Mimic: both halves are shimmering bubble film outside with a bubble crystal painted as if seen
    inside (the bait); the faces that show when it opens are a dark maw; bone teeth, a pink tongue, red eyes."""
    canvas = TextureCanvas(64, 64)
    soap_box(canvas, *MIMIC_LOWER[:2], MIMIC_LOWER[2], MIMIC_FILM)
    soap_box(canvas, *MIMIC_UPPER[:2], MIMIC_UPPER[2], MIMIC_FILM)
    # Inside faces: the lower half's top and the upper half's bottom, seen only once it opens.
    lu, lv, (lw, _, ld) = MIMIC_LOWER
    canvas.tint(lu + ld, lv, lw, ld, MIMIC_MAW, 0.95)
    uu, uv, (uw, _, ud) = MIMIC_UPPER
    canvas.tint(uu + ud + uw, uv, uw, ud, MIMIC_MAW, 0.95)
    # The bait: a bubble crystal seemingly floating inside, painted on the front faces.
    for layout, rows in ((MIMIC_UPPER, (4, 5)), (MIMIC_LOWER, (0, 1, 2))):
        left, top = face(layout)
        for row in rows:
            half = 1 if row in (0, 5) else 2
            for x in range(6 - half, 6 + half):
                canvas.tint(left + x, top + row, 1, 1, MIMIC_BAIT, 0.6)
    for layout in MIMIC_TEETH:
        box(canvas, layout, MIMIC_BONE, "pearl")
    box(canvas, MIMIC_TONGUE, MIMIC_FLESH, "rubber")
    box(canvas, MIMIC_EYE, MIMIC_EYE_BALL, "pearl")
    _mimic_pupils(canvas, MIMIC_PUPIL)
    return canvas.pixels


def build_bubble_mimic_glow() -> Pixels:
    """The Bubble Mimic's glow layer: its red pupils."""
    canvas = TextureCanvas(64, 64)
    _mimic_pupils(canvas, MIMIC_PUPIL_GLOW)
    return canvas.pixels


ENTITIES: dict[str, Callable[[], Pixels]] = {
    "bubbleling": build_bubbleling,
    "bubbleling_glow": build_bubbleling_glow,
    "foam_ram": build_foam_ram,
    "glow_jellyfish": build_glow_jellyfish,
    "glow_jellyfish_glow": build_glow_jellyfish_glow,
    "soap_bee": build_soap_bee,
    "crystal_guardian": build_crystal_guardian,
    "crystal_guardian_glow": build_crystal_guardian_glow,
    "foam_bubbler": build_foam_bubbler,
    "foam_bubbler_glow": build_foam_bubbler_glow,
    "rainbow_puppet": build_rainbow_puppet,
    "storm_bubble": build_storm_bubble,
    "storm_bubble_glow": build_storm_bubble_glow,
    "abyssal_angler": build_abyssal_angler,
    "abyssal_angler_glow": build_abyssal_angler_glow,
    "celestial_spirit": build_celestial_spirit,
    "celestial_spirit_glow": build_celestial_spirit_glow,
    "bubble_crab": build_bubble_crab,
    "foam_golem": build_foam_golem,
    "foam_golem_glow": build_foam_golem_glow,
    "amber_hopper": build_amber_hopper,
    "amber_hopper_glow": build_amber_hopper_glow,
    "soap_moth": build_soap_moth,
    "soap_moth_glow": build_soap_moth_glow,
    "pearl_turtle": build_pearl_turtle,
    "pearl_turtle_glow": build_pearl_turtle_glow,
    "bubble_mimic": build_bubble_mimic,
    "bubble_mimic_glow": build_bubble_mimic_glow,
}

#: Wild creatures with a spawn egg (its model is the vanilla spawn egg template).
SPAWN_EGGS = ("bubble_crab", "foam_golem", "amber_hopper", "soap_moth", "pearl_turtle", "bubble_mimic")



# ---------------------------------------------------------------------------------------------------------------
# Summoner accessories
# ---------------------------------------------------------------------------------------------------------------

GOLD: RGBA = (250, 200, 70, 255)
GOLD_DARK: RGBA = (190, 130, 40, 255)
SILVER: RGBA = (215, 225, 240, 255)
SILVER_DARK: RGBA = (140, 155, 185, 255)


def build_bubble_crown() -> Pixels:
    """Bubble Crown: a golden crown with a cyan bubble crystal on each of its three points."""
    canvas = Canvas()
    canvas.rect(2, 10, 13, 13, GOLD)
    canvas.rect(2, 13, 13, 13, GOLD_DARK)
    for x in (2, 7, 12):
        canvas.rect(x, 6, x + 1, 9, GOLD)
    for x in (4, 10):
        canvas.rect(x, 8, x + 1, 9, GOLD)
    for cx in (2.5, 7.5, 12.5):
        ball(canvas, cx + 0.5, 4.5, 1.6, (140, 235, 250, 255))
    for x in (4, 8, 11):
        canvas.set(x, 11, (255, 120, 160, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(7, 4, WHITE)
    return canvas.pixels


def build_heavy_foam_pendant() -> Pixels:
    """Heavy Foam Pendant: a lump of dense foam in a silver setting on a cord."""
    canvas = Canvas()
    for i in range(6):
        canvas.set(3 + i, 1 + i // 2, (120, 100, 80, 255))
        canvas.set(12 - i, 1 + i // 2, (120, 100, 80, 255))
    canvas.rect(6, 4, 9, 5, SILVER_DARK)
    for cx, cy, r in ((8.0, 10.0, 4.2), (6.0, 9.0, 2.4), (10.0, 11.5, 2.4)):
        ball(canvas, cx, cy, r, (232, 240, 252, 255))
    line(canvas, [(7, 9), (9, 11), (6, 11)], (175, 195, 228, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(6, 7, WHITE)
    return canvas.pixels


def build_swift_soap_ring() -> Pixels:
    """Swift Soap Ring: a golden band with an amber gem and little speed streaks."""
    canvas = Canvas()
    for y in range(16):
        for x in range(16):
            distance = math.hypot(x + 0.5 - 8.0, (y + 0.5 - 9.5) * 1.2)
            if 3.4 <= distance <= 5.2:
                canvas.set(x, y, GOLD if y < 10 else GOLD_DARK)
    ball(canvas, 8.0, 4.0, 2.4, (255, 170, 50, 255))
    for x, y in ((1, 5), (2, 5), (1, 8), (2, 8), (3, 8)):
        canvas.set(x, y, (200, 240, 255, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(7, 3, WHITE)
    return canvas.pixels


def build_volatile_bubble_core() -> Pixels:
    """Volatile Bubble Core: a dark violet sphere glowing hot inside, cracks of light and a fizzing spark."""
    canvas = Canvas()
    ball(canvas, 8.0, 9.0, 5.6, (90, 50, 140, 255))
    ball(canvas, 8.5, 9.5, 2.6, (255, 140, 90, 255))
    line(canvas, [(5, 7), (6, 8), (10, 6), (11, 7), (6, 12), (7, 11), (11, 12)], (255, 200, 120, 255))
    canvas.rect(8, 2, 8, 3, (90, 80, 70, 255))
    canvas.set(9, 1, (255, 230, 120, 255))
    canvas.set(7, 1, (255, 160, 60, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(5, 6, (200, 170, 255, 255))
    return canvas.pixels


def build_pearl_of_loyalty() -> Pixels:
    """Pearl of Loyalty: a big shining pearl on a cord, a pink heart glint on it."""
    canvas = Canvas()
    for i in range(5):
        canvas.set(4 + i, 1 + i // 2, (200, 120, 140, 255))
        canvas.set(11 - i, 1 + i // 2, (200, 120, 140, 255))
    canvas.rect(7, 4, 8, 4, GOLD)
    ball(canvas, 8.0, 10.0, 4.6, (245, 240, 250, 255))
    for x, y in ((6, 8), (8, 8), (5, 9), (6, 9), (7, 9), (8, 9), (9, 9), (6, 10), (7, 10), (8, 10), (7, 11)):
        canvas.set(x, y, (255, 170, 200, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(6, 7, WHITE)
    return canvas.pixels


def build_conductors_whistle() -> Pixels:
    """Conductor's Whistle: a silver whistle with a rainbow ribbon."""
    canvas = Canvas()
    for y in range(6, 12):
        for x in range(4, 14):
            if x < 9 or math.hypot(x + 0.5 - 10.5, y + 0.5 - 9.0) <= 3.2:
                canvas.set(x, y, SILVER if y < 9 else SILVER_DARK)
    canvas.rect(10, 7, 11, 8, (60, 70, 100, 255))
    canvas.rect(2, 7, 3, 9, SILVER_DARK)
    for i in range(6):
        canvas.set(2 - i // 3, 10 + i, art_style.rainbow(i / 6.0, 0.45, 1.0))
        canvas.set(3 - i // 3, 10 + i, art_style.rainbow(i / 6.0 + 0.1, 0.45, 1.0))
    canvas.add_outline(OUTLINE)
    canvas.set(5, 7, WHITE)
    return canvas.pixels


def build_sacrificial_bubble() -> Pixels:
    """Sacrificial Bubble: a soap bubble cradling a tiny glowing heart."""
    canvas = Canvas()
    canvas.draw_soap_bubble(8.0, 8.0, 7.0, 1.4, 255, 70)
    heart = [(6, 6), (7, 6), (9, 6), (10, 6), (5, 7), (6, 7), (7, 7), (8, 7), (9, 7), (10, 7), (11, 7),
             (5, 8), (6, 8), (7, 8), (8, 8), (9, 8), (10, 8), (11, 8), (6, 9), (7, 9), (8, 9), (9, 9), (10, 9),
             (7, 10), (8, 10), (9, 10), (8, 11)]
    for x, y in heart:
        canvas.set(x, y, (255, 110, 150, 255))
    canvas.set(6, 7, (255, 220, 230, 255))
    canvas.set(4, 4, WHITE)
    return canvas.pixels


def build_overloaded_soap_battery() -> Pixels:
    """Overloaded Soap Battery: a copper battery with a glass window of glowing soap and sparks flying off."""
    canvas = Canvas()
    copper, copper_dark = (230, 140, 90, 255), (160, 85, 55, 255)
    canvas.rect(4, 3, 11, 14, copper)
    canvas.rect(10, 3, 11, 14, copper_dark)
    canvas.rect(6, 1, 9, 2, SILVER)
    canvas.rect(5, 5, 10, 11, (120, 240, 230, 255))
    canvas.rect(5, 9, 10, 11, (80, 200, 220, 255))
    canvas.draw_soap_bubble(7.0, 7.0, 1.2, 0.5, 255, 90)
    for x, y in ((13, 3), (14, 2), (1, 6), (2, 5), (13, 10)):
        canvas.set(x, y, (255, 240, 110, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(5, 5, WHITE)
    return canvas.pixels


ACCESSORIES: dict[str, Callable[[], Pixels]] = {
    "bubble_crown": build_bubble_crown,
    "heavy_foam_pendant": build_heavy_foam_pendant,
    "swift_soap_ring": build_swift_soap_ring,
    "volatile_bubble_core": build_volatile_bubble_core,
    "pearl_of_loyalty": build_pearl_of_loyalty,
    "conductors_whistle": build_conductors_whistle,
    "sacrificial_bubble": build_sacrificial_bubble,
    "overloaded_soap_battery": build_overloaded_soap_battery,
}


# ---------------------------------------------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------------------------------------------

def item_icons() -> dict[str, Callable[[], Pixels]]:
    """Every flat item icon of the expansion, by item id."""
    return {**MATERIALS, **WEAPONS, **SHOTS, **ACCESSORIES}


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
        for name, build in ENTITIES.items():
            write_png(assets / "textures" / "entity" / f"{name}.png", build())
            written += 1
        write_png(assets / "textures" / "mob_effect" / "shocked.png", build_shocked_icon())
        written += 1
        for creature in SPAWN_EGGS:
            write_json(assets / "models" / "item" / f"{creature}_spawn_egg.json",
                       {"parent": "minecraft:item/template_spawn_egg"})
            written += 1
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {written} files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
