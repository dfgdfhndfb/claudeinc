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


WEAPONS: dict[str, Callable[[], Pixels]] = {
    "bubble_wand": build_bubble_wand,
    "foam_bell": build_foam_bell,
    "jellyfish_lantern": build_jellyfish_lantern,
    "bubble_hive": build_bubble_hive,
    "crystal_soap_orb": build_crystal_soap_orb,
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


SHOTS: dict[str, Callable[[], Pixels]] = {
    "minion_bubble": build_minion_bubble,
    "spark_bubble": build_spark_bubble,
    "crystal_bolt": build_crystal_bolt,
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


ENTITIES: dict[str, Callable[[], Pixels]] = {
    "bubbleling": build_bubbleling,
    "bubbleling_glow": build_bubbleling_glow,
    "foam_ram": build_foam_ram,
    "glow_jellyfish": build_glow_jellyfish,
    "glow_jellyfish_glow": build_glow_jellyfish_glow,
    "soap_bee": build_soap_bee,
    "crystal_guardian": build_crystal_guardian,
    "crystal_guardian_glow": build_crystal_guardian_glow,
}


# ---------------------------------------------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------------------------------------------

def item_icons() -> dict[str, Callable[[], Pixels]]:
    """Every flat item icon of the expansion, by item id."""
    return {**MATERIALS, **WEAPONS, **SHOTS}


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
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {written} files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
