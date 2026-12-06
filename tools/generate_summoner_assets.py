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


def build_abyssal_chain() -> Pixels:
    """Abyssal Chain: three dark silver links hanging diagonally, violet light glowing in their holes."""
    canvas = Canvas()
    silver = (150, 154, 172, 255)
    dark = (70, 72, 90, 255)
    glow = (190, 120, 255, 255)
    for index, (cx, cy) in enumerate(((4, 4), (8, 8), (12, 12))):
        if index % 2 == 0:
            for x in range(cx - 2, cx + 3):
                for y in range(cy - 3, cy + 4):
                    edge = x in (cx - 2, cx + 2) or y in (cy - 3, cy + 3)
                    if edge and 0 <= x < 16 and 0 <= y < 16 and not (x in (cx - 2, cx + 2) and y in (cy - 3, cy + 3)):
                        canvas.set(x, y, silver if x < cx or y < cy else dark)
            for y in range(cy - 2, cy + 3):
                if 0 <= y < 16:
                    canvas.set(cx, y, glow)
        else:
            for y in range(cy - 1, cy + 2):
                for x in range(cx - 2, cx + 3):
                    if 0 <= x < 16 and 0 <= y < 16:
                        canvas.set(x, y, silver if y == cy - 1 else dark)
    canvas.add_outline(OUTLINE)
    canvas.set(3, 2, WHITE)
    return canvas.pixels


def build_dragon_scale() -> Pixels:
    """Dragon Scale: a broad red scale, darker at its rim, a gold ridge down its middle and an ember glow at its
    root."""
    canvas = Canvas()
    for y in range(2, 15):
        half = 6.0 - abs(y - 7.0) * 0.55 if y <= 7 else 6.0 - (y - 7.0) * 0.8
        for x in range(16):
            dx = x + 0.5 - 8.0
            if abs(dx) <= half:
                rim = abs(dx) > half - 1.2 or y == 2
                canvas.set(x, y, (120, 24, 22, 255) if rim else shade((210, 60, 40, 255), 0.25 * dx / 6.0))
    for y in range(3, 13):
        canvas.set(8, y, (240, 196, 80, 255) if y % 2 else (176, 122, 30, 255))
    for x, y in ((7, 3), (9, 3), (8, 2)):
        canvas.set(x, y, (255, 170, 60, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(5, 5, (255, 200, 170, 255))
    return canvas.pixels


def build_celestial_thread() -> Pixels:
    """Celestial Thread: a small spool wound with glowing sky-blue thread, a gold strand among it, a loose end
    curling off with a star on it."""
    canvas = Canvas()
    for y in range(4, 13):
        for x in range(4, 11):
            if y in (4, 12):
                canvas.set(x, y, (210, 170, 80, 255))
            else:
                band = (x + y) % 3
                canvas.set(x, y, (255, 228, 150, 255) if band == 0 else
                           ((170, 228, 255, 255) if band == 1 else (120, 190, 250, 255)))
    for index, (x, y) in enumerate(((11, 8), (12, 7), (13, 6), (13, 5), (12, 4), (11, 3))):
        canvas.set(x, y, (200, 236, 255, 255) if index % 2 else (150, 210, 255, 255))
    for x, y in ((10, 2), (11, 1), (12, 2), (11, 3)):
        canvas.set(x, y, (255, 255, 230, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(5, 6, WHITE)
    return canvas.pixels


def build_hydra_essence() -> Pixels:
    """Hydra Essence: a round flask of green-teal essence with three bubbles rising in it, a stopper of scale."""
    canvas = Canvas()
    for y in range(5, 15):
        for x in range(2, 14):
            dx, dy = x + 0.5 - 8.0, y + 0.5 - 10.0
            distance = math.hypot(dx, dy)
            if distance <= 4.8:
                inside = distance <= 3.9
                canvas.set(x, y, art_style.mix((40, 170, 120, 255), (120, 250, 200, 255),
                                               max(0.0, 1.0 - distance / 4.0)) if inside else (190, 230, 220, 220))
    for y in range(2, 5):
        for x in range(6, 10):
            canvas.set(x, y, (40, 120, 96, 255) if y > 2 else (60, 190, 140, 255))
    for x, y in ((7, 8), (9, 10), (6, 12)):
        canvas.set(x, y, (230, 255, 245, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(5, 8, WHITE)
    return canvas.pixels


def build_chrono_fragment() -> Pixels:
    """Chrono Fragment: a broken shard of a clock face, gold-rimmed on its round side, two hands and a glowing
    tick mark on it."""
    canvas = Canvas()
    for y in range(2, 15):
        for x in range(2, 15):
            dx, dy = x + 0.5 - 4.0, y + 0.5 - 4.0
            distance = math.hypot(dx, dy)
            if distance <= 10.5 and x + y <= 21 and y >= x - 6:
                rim = distance > 9.3
                canvas.set(x, y, (240, 192, 96, 255) if rim else (40, 56, 130, 255))
    for step in range(5):
        canvas.set(4 + step, 4 + step, (250, 236, 200, 255))
    for step in range(4):
        canvas.set(4 + step, 4, (250, 236, 200, 255))
    for x, y in ((12, 6), (6, 12), (10, 10)):
        canvas.set(x, y, (255, 230, 150, 255))
    canvas.add_outline(OUTLINE)
    return canvas.pixels


def build_sovereign_core() -> Pixels:
    """Sovereign Core: a rainbow gem heart held in a small gold crown, light pouring out of it."""
    canvas = Canvas()
    for y in range(5, 15):
        for x in range(3, 13):
            dx, dy = x + 0.5 - 8.0, y + 0.5 - 10.0
            if abs(dx) + abs(dy) <= 4.6:
                hue = ((x + y) / 16.0) % 1.0
                canvas.set(x, y, art_style.rainbow(hue, 0.55, 1.0) if abs(dx) + abs(dy) > 1.5 else WHITE)
    for x in range(3, 13):
        canvas.set(x, 6, (255, 212, 90, 255))
    for x in (3, 6, 9, 12):
        for y in range(3, 6):
            canvas.set(x, y, (255, 212, 90, 255) if y > 3 else (255, 246, 190, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(7, 8, WHITE)
    return canvas.pixels


MATERIALS: dict[str, Callable[[], Pixels]] = {
    "bubble_crystal": build_bubble_crystal,
    "dense_foam": build_dense_foam,
    "amber_essence": build_amber_essence,
    "rainbow_dust": build_rainbow_dust,
    "pearl_fragment": build_pearl_fragment,
    "abyssal_gel": build_abyssal_gel,
    "abyssal_chain": build_abyssal_chain,
    "dragon_scale": build_dragon_scale,
    "celestial_droplet": build_celestial_droplet,
    "celestial_thread": build_celestial_thread,
    "hydra_essence": build_hydra_essence,
    "chrono_fragment": build_chrono_fragment,
    "sovereign_core": build_sovereign_core,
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
    """Foam Cauldron: a small alchemist's cauldron with glowing runes, turquoise foam spilling over its rim and
    bubbles rising from it."""
    canvas = Canvas()
    for y in range(7, 14):
        for x in range(16):
            dx = x + 0.5 - 8.0
            if abs(dx) <= 6.0 - max(0, y - 11) * 1.2:
                canvas.set(x, y, shade((70, 80, 110, 255), 0.3 * dx / 6.0 - 0.15 * (13 - y) / 6.0))
    canvas.rect(1, 6, 14, 6, (140, 150, 175, 255))
    for cx, cy, r in ((5.0, 5.0, 2.2), (8.5, 4.2, 2.6), (11.5, 5.2, 2.0), (2.6, 7.4, 1.3), (13.2, 8.0, 1.2)):
        ball(canvas, cx, cy, r, (110, 235, 215, 255))
    canvas.rect(3, 14, 4, 14, (50, 55, 80, 255))
    canvas.rect(11, 14, 12, 14, (50, 55, 80, 255))
    canvas.draw_soap_bubble(10.5, 1.5, 1.4, 0.6, 255, 80)
    canvas.draw_soap_bubble(5.5, 1.0, 0.9, 0.5, 255, 80)
    line(canvas, [(5, 10), (6, 9), (7, 10), (9, 9), (10, 10), (11, 9)], (140, 255, 230, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(7, 3, WHITE)
    return canvas.pixels


def build_rainbow_marionette() -> Pixels:
    """Rainbow Marionette: an elegant puppet of rainbow glass hanging by glowing foam threads from a small cross,
    its face hidden behind a little pearl mask."""
    canvas = Canvas()
    canvas.rect(3, 1, 12, 1, (220, 225, 240, 255))
    canvas.rect(7, 0, 8, 2, (180, 190, 215, 255))
    for x, top, bottom in ((4, 2, 9), (11, 2, 9), (8, 3, 4)):
        for y in range(top, bottom + 1):
            canvas.set(x, y, (200, 255, 245, 210))
    ball(canvas, 8.0, 6.2, 1.9, (245, 240, 250, 255))
    canvas.set(7, 6, (60, 50, 90, 255))
    canvas.set(9, 6, (60, 50, 90, 255))
    for y in range(8, 13):
        for x in range(6, 11):
            canvas.set(x, y, art_style.rainbow(((x - 6) * 0.15 + (y - 8) * 0.1) % 1.0, 0.45, 1.0))
    line(canvas, [(5, 9), (4, 9), (11, 9), (12, 9)], art_style.rainbow(0.55, 0.45, 1.0))
    line(canvas, [(6, 13), (6, 14), (10, 13), (10, 14)], (170, 150, 230, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(7, 5, WHITE)
    return canvas.pixels


def build_storm_bubble_staff() -> Pixels:
    """Storm Bubble Staff: a long staff crowned with a big blue sphere crossed by glowing electric lines, little
    bubbles circling it."""
    canvas = Canvas()
    for i in range(9):
        canvas.set(1 + i, 15 - i, (110, 100, 150, 255))
        canvas.set(2 + i, 15 - i, (70, 62, 105, 255))
    ball(canvas, 10.5, 5.0, 3.8, (80, 140, 245, 255))
    line(canvas, [(9, 3), (10, 4), (9, 5), (10, 6), (11, 7), (12, 4), (11, 5)], (220, 245, 255, 255))
    for cx, cy in ((5.5, 2.0), (15.0, 8.5), (14.0, 1.5)):
        canvas.draw_soap_bubble(cx, cy, 1.0, 0.5, 255, 80)
    canvas.add_outline(OUTLINE)
    canvas.set(9, 2, WHITE)
    return canvas.pixels


def build_abyssal_bubble_egg() -> Pixels:
    """Abyssal Bubble Egg: a big oval egg of dark blue and turquoise glass with the silhouette of a little kraken
    curled up inside."""
    canvas = Canvas()
    for y in range(1, 16):
        for x in range(16):
            dx, dy = (x + 0.5 - 8.0) / 5.2, (y + 0.5 - 8.8) / 7.0
            if dx * dx + dy * dy <= 1.0:
                glass = art_style.mix((30, 60, 140, 235), (70, 210, 200, 235), max(0.0, min(1.0, 0.5 - dy * 0.6)))
                canvas.set(x, y, shade(glass, 0.25 * (dx + dy)))
    ball(canvas, 8.0, 8.0, 2.4, (20, 25, 60, 255))
    line(canvas, [(6, 10), (6, 11), (7, 11), (9, 11), (10, 11), (10, 10), (8, 11), (8, 12)], (20, 25, 60, 255))
    canvas.set(7, 8, (120, 250, 240, 255))
    canvas.set(9, 8, (120, 250, 240, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(5, 4, WHITE)
    canvas.set(6, 3, WHITE)
    return canvas.pixels


def build_celestial_soap_core() -> Pixels:
    """Celestial Soap Core: a layered pearl core in a gold ring and a blue ring, with bubbles circling it and a
    soft warm light inside."""
    canvas = Canvas()
    ball(canvas, 8.0, 8.0, 4.4, (240, 232, 250, 255))
    ball(canvas, 8.0, 8.0, 2.8, (220, 205, 245, 255))
    ball(canvas, 8.0, 8.0, 1.3, (255, 240, 180, 255))
    for x in range(1, 15):
        y_gold = round(9.5 - (x - 7.5) * 0.35)
        y_blue = round(6.5 + (x - 7.5) * 0.35)
        if not (5 <= x <= 10 and y_gold < 9):
            canvas.set(x, y_gold, (250, 200, 80, 255))
        if not (5 <= x <= 10 and y_blue > 7):
            canvas.set(x, y_blue, (110, 180, 255, 255))
    for cx, cy in ((2.5, 2.5), (13.5, 13.0), (13.0, 2.5)):
        canvas.draw_soap_bubble(cx, cy, 1.1, 0.5, 255, 80)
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



def build_foam_glob() -> Pixels:
    """The Foam Slime Bomber's shot: a wobbly glob of white-blue foam."""
    canvas = Canvas()
    for cx, cy, r in ((8.0, 8.5, 4.6), (5.5, 6.5, 2.4), (10.5, 6.0, 2.2), (9.0, 11.5, 2.4)):
        ball(canvas, cx, cy, r, (225, 240, 252, 255))
    line(canvas, [(7, 9), (9, 7), (8, 11)], (150, 210, 240, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(6, 6, WHITE)
    return canvas.pixels


def build_rainbow_bolt() -> Pixels:
    """The Astral Guardian's shot: a glowing orb ringed in rainbow colours with a white heart."""
    canvas = Canvas()
    for y in range(16):
        for x in range(16):
            dx, dy = x + 0.5 - 8.0, y + 0.5 - 8.0
            distance = math.hypot(dx, dy)
            if distance <= 6.0:
                hue = (math.atan2(dy, dx) / (2 * math.pi)) % 1.0
                canvas.set(x, y, art_style.mix(art_style.rainbow(hue, 0.6, 1.0), (255, 255, 250, 255),
                                               max(0.0, 1.0 - distance / 3.5)))
    return canvas.pixels


SHOTS: dict[str, Callable[[], Pixels]] = {
    "minion_bubble": build_minion_bubble,
    "spark_bubble": build_spark_bubble,
    "crystal_bolt": build_crystal_bolt,
    "foam_glob": build_foam_glob,
    "rainbow_bolt": build_rainbow_bolt,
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


def build_soap_venom_icon() -> Pixels:
    """Status icon of Soap Venom (18x18): a green venom drop with a fang's notch, fizzing, in a bubble ring."""
    canvas = Canvas(18)
    canvas.draw_soap_bubble(9.0, 9.0, 8.0, 1.5, 255, 40)
    for y in range(3, 15):
        for x in range(18):
            dx, dy = x + 0.5 - 9.0, y + 0.5 - 10.5
            top = y < 10 and abs(dx) <= (y - 3) * 0.6
            if math.hypot(dx, dy) <= 3.6 or top:
                core = max(0.0, 1.0 - math.hypot(dx, dy) / 3.6)
                canvas.set(x, y, art_style.mix((40, 150, 90, 255), (150, 255, 160, 255), core))
    for x, y in ((8, 9), (7, 11), (10, 12)):
        canvas.set(x, y, (230, 255, 230, 255))
    for x, y in ((13, 5), (14, 7), (4, 6)):
        canvas.set(x, y, (120, 240, 150, 255))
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


# Foam Slime Bomber (FoamSlimeBomberMotion, 64x64): a white-blue jelly slime with bubbles inside and foam lumps.
BOMBER_INNER: Box = (48, 0, (4, 4, 4))
BOMBER_SHELL: Box = (0, 0, (12, 10, 12))
BOMBER_CAP: Box = (0, 22, (10, 2, 10))
BOMBER_GROWTH: Box = (40, 22, (3, 2, 3))
BOMBER_JELLY: Palette = ((240, 250, 255, 200), (190, 225, 250, 150), (130, 180, 235, 175), (60, 100, 170, 220))
BOMBER_INNER_FOAM: Palette = ((255, 255, 255, 170), (230, 245, 255, 110), (190, 225, 250, 140), (120, 170, 220, 190))
BOMBER_FOAM: RGBA = (245, 250, 255, 255)
BOMBER_BUBBLE_RING: RGBA = (215, 240, 255, 230)


def build_foam_slime_bomber() -> Pixels:
    """The Foam Slime Bomber: see-through white-blue jelly with little bubbles drifting in it, dense foam lumps
    and a round-eyed face."""
    canvas = TextureCanvas(64, 64)
    soap_box(canvas, *BOMBER_INNER[:2], BOMBER_INNER[2], BOMBER_INNER_FOAM)
    soap_box(canvas, *BOMBER_SHELL[:2], BOMBER_SHELL[2], BOMBER_JELLY)
    soap_box(canvas, *BOMBER_CAP[:2], BOMBER_CAP[2], BOMBER_JELLY)
    u, v, (w, _, d) = BOMBER_SHELL
    scale = canvas.scale
    for x, y, r in ((u + 3, v + d + 7, 0.6), (u + d + 10, v + d + 8, 0.5), (u + d + w + 4, v + d + 6, 0.7),
                    (u + 2 * d + w + 8, v + d + 3, 0.5), (u + d + 2, v + d + 2, 0.4), (u + d + 6, v + 5, 0.6)):
        texel_dot(canvas, x * scale, y * scale, r * scale, BOMBER_BUBBLE_RING)
        texel_dot(canvas, x * scale, y * scale, r * scale * 0.55, art_style.with_alpha(BOMBER_JELLY[1], 160))
    gu, gv, (gw, gh, gd) = BOMBER_GROWTH
    foam(canvas, gu, gv, 2 * (gw + gd), gh + gd, BOMBER_FOAM, 7)
    left, top = face(BOMBER_SHELL)
    for x in (3.5, 8.5):
        texel_dot(canvas, (left + x) * scale, (top + 4.0) * scale, 0.75 * scale, FACE_DARK)
        texel_dot(canvas, (left + x - 0.25) * scale, (top + 3.75) * scale, 0.22 * scale, WHITE)
    for tx in range(int((left + 5.2) * scale), int((left + 6.8) * scale)):
        canvas.set_texel(tx, int((top + 6.0) * scale), FACE_DARK)
    canvas.dot(left + 2, top + 5, BLUSH)
    canvas.dot(left + 9, top + 5, BLUSH)
    return canvas.pixels


# Soap Dancer (SoapDancerMotion, 64x64): a pearly soap-film figure with a bubble head and a pearl mask.
DANCER_BODY: Box = (0, 0, (4, 6, 3))
DANCER_HEAD: Box = (14, 0, (5, 5, 5))
DANCER_MASK: Box = (34, 0, (4, 3, 1))
DANCER_LIMBS: tuple[Box, ...] = ((0, 9, (1, 7, 1)), (4, 9, (1, 6, 1)), (8, 9, (1, 7, 1)), (12, 9, (1, 6, 1)),
                                 (16, 10, (1, 7, 1)), (20, 10, (1, 5, 1)), (24, 10, (1, 7, 1)), (28, 10, (1, 5, 1)))
DANCER_FILM: Palette = ((250, 245, 255, 220), (220, 205, 250, 180), (170, 150, 230, 200), (90, 70, 160, 230))
DANCER_HEAD_FILM: Palette = ((245, 252, 255, 190), (200, 230, 255, 110), (150, 180, 240, 150), (70, 90, 170, 210))
DANCER_PEARL: Palette = ((255, 255, 255, 255), (245, 238, 250, 255), (210, 195, 225, 255), (110, 95, 130, 255))
DANCER_EYE_GLOW: RGBA = (60, 110, 120, 255)


def _dancer_eye_slits(canvas: TextureCanvas, colour: RGBA) -> None:
    left, top = face(DANCER_MASK)
    scale = canvas.scale
    for x0 in (0.6, 2.4):
        for step in range(int(1.0 * scale)):
            tx = int((left + x0) * scale) + step
            ty = int((top + 1.4) * scale - 0.3 * scale * math.sin(math.pi * step / scale))
            canvas.set_texel(tx, ty, colour)
            canvas.set_texel(tx, ty + 1, colour)


def build_soap_dancer() -> Pixels:
    """The Soap Dancer: a lilac soap-film body and limbs with a rainbow sheen, a clear bubble head and a white
    pearl mask with curved eye slits."""
    canvas = TextureCanvas(64, 64)
    soap_box(canvas, *DANCER_BODY[:2], DANCER_BODY[2], DANCER_FILM)
    soap_box(canvas, *DANCER_HEAD[:2], DANCER_HEAD[2], DANCER_HEAD_FILM)
    box(canvas, DANCER_MASK, DANCER_PEARL, "pearl")
    for layout in DANCER_LIMBS:
        soap_box(canvas, *layout[:2], layout[2], DANCER_FILM)
    _dancer_eye_slits(canvas, (40, 30, 70, 255))
    return canvas.pixels


def build_soap_dancer_glow() -> Pixels:
    """The Soap Dancer's glow layer: a faint light in its mask's eyes."""
    canvas = TextureCanvas(64, 64)
    _dancer_eye_slits(canvas, DANCER_EYE_GLOW)
    return canvas.pixels


# Storm Jellyfish (StormJellyfishMotion, 64x32): a dark blue dome with a bright blue core and short tentacles.
STORM_CORE: Box = (40, 0, (3, 3, 3))
STORM_DOME: Box = (0, 0, (8, 5, 8))
STORM_RIM: Box = (0, 13, (9, 1, 9))
STORM_TENTACLE: Box = (52, 0, (2, 4, 2))
STORM_TIP: Box = (36, 13, (1, 3, 1))
STORM_SPARK: Box = (40, 13, (1, 1, 1))
STORM_DOME_FILM: Palette = ((120, 150, 230, 210), (45, 65, 150, 180), (25, 35, 100, 200), (8, 12, 50, 235))
STORM_RIM_FILM: Palette = ((100, 130, 220, 220), (40, 55, 135, 200), (22, 30, 90, 215), (8, 10, 45, 235))
STORM_CORE_GEM: Palette = ((235, 255, 255, 255), (130, 220, 255, 255), (50, 150, 240, 255), (15, 60, 140, 255))
STORM_FLESH: Palette = ((90, 120, 210, 240), (45, 60, 140, 230), (25, 35, 95, 235), (8, 12, 45, 245))
STORM_TIP_LIGHT: Palette = ((230, 250, 255, 255), (150, 220, 255, 255), (80, 170, 240, 255), (20, 70, 150, 255))
STORM_SPARK_GEM: Palette = ((255, 255, 240, 255), (255, 245, 150, 255), (230, 200, 60, 255), (120, 90, 10, 255))
STORM_JELLY_EYE: RGBA = (170, 235, 255, 255)
STORM_JELLY_EYE_GLOW: RGBA = (40, 90, 120, 255)
STORM_GLOW_TIP: RGBA = (40, 80, 120, 255)
STORM_GLOW_SPARK: RGBA = (140, 130, 60, 255)


def _storm_jelly_eyes(canvas: TextureCanvas, colour: RGBA) -> None:
    left, top = face(STORM_DOME)
    scale = canvas.scale
    for x in (2.5, 5.5):
        texel_dot(canvas, (left + x) * scale, (top + 2.8) * scale, 0.45 * scale, colour)


def build_storm_jellyfish() -> Pixels:
    """The Storm Jellyfish: a dark blue see-through dome with lighter veins, a bright blue core, thick dark
    tentacles with glowing tips, yellow sparks and pale stormy eyes."""
    canvas = TextureCanvas(64, 32)
    box(canvas, STORM_CORE, STORM_CORE_GEM, "gem")
    soap_box(canvas, *STORM_DOME[:2], STORM_DOME[2], STORM_DOME_FILM)
    u, v, (w, h, d) = STORM_DOME
    for x in range(u, u + 2 * (w + d), 3):
        for y in range(v + d, v + d + h):
            canvas.tint(x + (y % 2), y, 1, 1, (110, 170, 255, 255), 0.35)
    soap_box(canvas, *STORM_RIM[:2], STORM_RIM[2], STORM_RIM_FILM)
    box(canvas, STORM_TENTACLE, STORM_FLESH, "glass")
    box(canvas, STORM_TIP, STORM_TIP_LIGHT, "gem")
    box(canvas, STORM_SPARK, STORM_SPARK_GEM, "gem")
    _storm_jelly_eyes(canvas, STORM_JELLY_EYE)
    return canvas.pixels


def build_storm_jellyfish_glow() -> Pixels:
    """The Storm Jellyfish's glow layer: tentacle tips, sparks and eyes (the core shows bright through the dome)."""
    canvas = TextureCanvas(64, 32)
    glow_box(canvas, STORM_TIP, STORM_GLOW_TIP)
    glow_box(canvas, STORM_SPARK, STORM_GLOW_SPARK)
    _storm_jelly_eyes(canvas, STORM_JELLY_EYE_GLOW)
    return canvas.pixels


# Bubble Kraken (BubbleKrakenMotion, 64x64): a dark pearl kraken with big glowing eyes.
KRAKEN_MANTLE: Box = (0, 0, (8, 8, 8))
KRAKEN_CAP: Box = (32, 0, (6, 2, 6))
KRAKEN_EYE: Box = (56, 0, (3, 3, 1))
KRAKEN_SEGMENTS: tuple[Box, ...] = ((0, 16, (2, 3, 2)), (8, 16, (2, 3, 2)), (16, 16, (1, 3, 1)))
KRAKEN_ARM: tuple[Box, ...] = ((20, 16, (2, 4, 2)), (28, 16, (1, 4, 1)))
KRAKEN_NACRE: Palette = ((150, 140, 210, 255), (75, 65, 140, 255), (42, 36, 95, 255), (14, 12, 40, 255))
KRAKEN_LIMB: Palette = ((140, 125, 200, 255), (80, 65, 145, 255), (48, 38, 100, 255), (16, 12, 42, 255))
KRAKEN_EYE_BALL: Palette = ((240, 255, 255, 255), (170, 245, 250, 255), (90, 200, 220, 255), (20, 80, 100, 255))
KRAKEN_SUCKER: RGBA = (230, 200, 240, 255)
KRAKEN_PUPIL: RGBA = (15, 20, 40, 255)
KRAKEN_EYE_GLOW: RGBA = (50, 110, 120, 255)


def _kraken_eye_glow(canvas: TextureCanvas) -> None:
    u, v, (w, h, d) = KRAKEN_EYE
    canvas.tint(u, v, 2 * (w + d), h + d, KRAKEN_EYE_GLOW, 1.0)


def build_bubble_kraken() -> Pixels:
    """The Bubble Kraken: a dark violet nacre mantle with a soft sheen, big glowing cyan eyes with dark pupils,
    and tentacles with pale suckers on their undersides."""
    canvas = TextureCanvas(64, 64)
    box(canvas, KRAKEN_MANTLE, KRAKEN_NACRE, "pearl", ("seam",))
    box(canvas, KRAKEN_CAP, KRAKEN_NACRE, "pearl")
    box(canvas, KRAKEN_EYE, KRAKEN_EYE_BALL, "gem")
    left, top = face(KRAKEN_EYE)
    scale = canvas.scale
    texel_dot(canvas, (left + 1.5) * scale, (top + 1.6) * scale, 0.55 * scale, KRAKEN_PUPIL)
    texel_dot(canvas, (left + 1.1) * scale, (top + 1.1) * scale, 0.2 * scale, WHITE)
    for layout in KRAKEN_SEGMENTS + KRAKEN_ARM:
        box(canvas, layout, KRAKEN_LIMB, "pearl")
        u, v, (w, h, d) = layout
        # Suckers on the inner (north) face, one per model pixel row.
        for y in range(v + d, v + d + h):
            texel_dot(canvas, (u + d + w / 2.0) * scale, (y + 0.5) * scale, 0.28 * scale, KRAKEN_SUCKER)
    return canvas.pixels


def build_bubble_kraken_glow() -> Pixels:
    """The Bubble Kraken's glow layer: its big eyes."""
    canvas = TextureCanvas(64, 64)
    _kraken_eye_glow(canvas)
    return canvas.pixels


# Astral Guardian (AstralGuardianMotion, 64x64): a round pearl-film guardian with a gold core and fragments.
GUARDIAN_CORE_BOX: Box = (48, 0, (3, 3, 3))
GUARDIAN_SHELL_BOXES: tuple[Box, ...] = ((0, 0, (8, 8, 8)), (0, 16, (10, 6, 6)), (32, 16, (6, 10, 6)),
                                        (0, 28, (6, 6, 10)))
GUARDIAN_FACE_BOX: Box = (0, 28, (6, 6, 10))
GUARDIAN_FRAGMENT_BOX: Box = (32, 0, (2, 3, 2))
GUARDIAN_PEARL_FILM: Palette = ((255, 252, 255, 175), (235, 225, 250, 115), (200, 190, 235, 150), (120, 110, 170, 210))
GUARDIAN_GOLD_CORE: Palette = ((255, 255, 235, 255), (255, 225, 120, 255), (240, 170, 50, 255), (130, 80, 20, 255))
GUARDIAN_SHARD: Palette = ((245, 250, 255, 255), (190, 220, 255, 255), (130, 160, 235, 255), (50, 60, 140, 255))
GUARDIAN_SHARD_GLOW: RGBA = (60, 80, 130, 255)
GUARDIAN_FACE_GLOW: RGBA = (110, 90, 40, 255)


def _guardian_eyes(canvas: TextureCanvas, colour: RGBA) -> None:
    left, top = face(GUARDIAN_FACE_BOX)
    scale = canvas.scale
    for x0 in (1.0, 3.6):
        for step in range(int(1.4 * scale)):
            tx = int((left + x0) * scale) + step
            ty = int((top + 2.6) * scale + 0.3 * scale * math.sin(math.pi * step / (1.4 * scale)))
            canvas.set_texel(tx, ty, colour)


def build_astral_guardian() -> Pixels:
    """The Astral Guardian: a soft pearl film around a gold core, pale blue crystal fragments and a serene face."""
    canvas = TextureCanvas(64, 64)
    box(canvas, GUARDIAN_CORE_BOX, GUARDIAN_GOLD_CORE, "gem")
    for layout in GUARDIAN_SHELL_BOXES:
        soap_box(canvas, *layout[:2], layout[2], GUARDIAN_PEARL_FILM)
    box(canvas, GUARDIAN_FRAGMENT_BOX, GUARDIAN_SHARD, "gem")
    _guardian_eyes(canvas, (110, 70, 40, 255))
    return canvas.pixels


def build_astral_guardian_glow() -> Pixels:
    """The Astral Guardian's glow layer: its fragments and a warm light in its closed eyes."""
    canvas = TextureCanvas(64, 64)
    glow_box(canvas, GUARDIAN_FRAGMENT_BOX, GUARDIAN_SHARD_GLOW)
    _guardian_eyes(canvas, GUARDIAN_FACE_GLOW)
    return canvas.pixels


# ---------------------------------------------------------------------------------------------------------------
# Wild bubble creatures
# ---------------------------------------------------------------------------------------------------------------

# Bubble Crab (BubbleCrabMotion, 64x32): a blue crab whose shell is a cluster of soap bubbles.
CRAB_BODY: Box = (0, 0, (8, 4, 6))
CRAB_BUBBLE: Box = (28, 0, (6, 5, 5))
CRAB_SMALL_BUBBLE: Box = (32, 12, (3, 3, 3))
CRAB_EYE: Box = (50, 0, (1, 3, 1))
CRAB_CLAW: Box = (0, 10, (3, 2, 3))
CRAB_PINCER: Box = (12, 10, (2, 1, 2))
CRAB_LEG: Box = (20, 10, (4, 1, 1))
CRAB_SHELL: Palette = ((180, 225, 255, 255), (90, 160, 235, 255), (50, 105, 190, 255), (18, 40, 95, 255))
CRAB_CLAW_SHELL: Palette = ((195, 235, 255, 255), (110, 180, 245, 255), (60, 120, 205, 255), (20, 45, 100, 255))
CRAB_LEGS: Palette = ((170, 215, 250, 255), (85, 150, 225, 255), (45, 95, 175, 255), (15, 35, 85, 255))
CRAB_FILM: Palette = ((235, 252, 255, 190), (160, 225, 250, 110), (110, 170, 235, 150), (50, 90, 170, 210))
CRAB_CRYSTAL: RGBA = (150, 240, 250, 255)


def build_bubble_crab() -> Pixels:
    """The Bubble Crab: a blue body and claws, a shell of clear bubbles (cyan crystals in the big one), beady
    eyes."""
    canvas = TextureCanvas(64, 32)
    box(canvas, CRAB_BODY, CRAB_SHELL, "plastic", ("seam",))
    soap_box(canvas, *CRAB_BUBBLE[:2], CRAB_BUBBLE[2], CRAB_FILM)
    soap_box(canvas, *CRAB_SMALL_BUBBLE[:2], CRAB_SMALL_BUBBLE[2], CRAB_FILM)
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
        canvas.set_texel(x, int((top + 2.6) * scale), (15, 30, 70, 255))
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
TURTLE_BUBBLE: Box = (0, 41, (12, 8, 14))
TURTLE_BUBBLE_FILM: Palette = ((245, 252, 255, 170), (200, 230, 255, 70), (150, 180, 240, 110), (80, 100, 180, 180))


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
    soap_box(canvas, *TURTLE_BUBBLE[:2], TURTLE_BUBBLE[2], TURTLE_BUBBLE_FILM)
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
    "foam_slime_bomber": build_foam_slime_bomber,
    "soap_dancer": build_soap_dancer,
    "soap_dancer_glow": build_soap_dancer_glow,
    "storm_jellyfish": build_storm_jellyfish,
    "storm_jellyfish_glow": build_storm_jellyfish_glow,
    "bubble_kraken": build_bubble_kraken,
    "bubble_kraken_glow": build_bubble_kraken_glow,
    "astral_guardian": build_astral_guardian,
    "astral_guardian_glow": build_astral_guardian_glow,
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
    """Bubble Crown: a small blue crown with thin gold trim and three pearly bubbles on its points."""
    canvas = Canvas()
    blue, blue_dark = (110, 170, 245, 255), (60, 110, 200, 255)
    canvas.rect(2, 10, 13, 13, blue)
    canvas.rect(2, 13, 13, 13, blue_dark)
    canvas.rect(2, 10, 13, 10, GOLD)
    for x in (2, 7, 12):
        canvas.rect(x, 6, x + 1, 9, blue)
    for x in (4, 10):
        canvas.rect(x, 8, x + 1, 9, blue)
    for cx in (2.5, 7.5, 12.5):
        ball(canvas, cx + 0.5, 4.5, 1.6, (245, 238, 252, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(7, 4, WHITE)
    return canvas.pixels


def build_heavy_foam_pendant() -> Pixels:
    """Heavy Foam Pendant: a heavy blue amulet of thick glass full of foam, in dark blue metal mounts."""
    canvas = Canvas()
    for i in range(6):
        canvas.set(3 + i, 1 + i // 2, (60, 70, 120, 255))
        canvas.set(12 - i, 1 + i // 2, (60, 70, 120, 255))
    canvas.rect(6, 4, 9, 5, (40, 55, 110, 255))
    ball(canvas, 8.0, 10.0, 4.6, (40, 60, 125, 255))
    ball(canvas, 8.0, 10.0, 3.5, (120, 175, 245, 255))
    for cx, cy, r in ((7.0, 10.5, 1.4), (9.2, 9.4, 1.2), (8.5, 11.8, 1.0)):
        ball(canvas, cx, cy, r, (235, 245, 255, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(6, 8, WHITE)
    return canvas.pixels


def build_swift_soap_ring() -> Pixels:
    """Swift Soap Ring: a silver band with a bubble pattern and a small turquoise stone."""
    canvas = Canvas()
    for y in range(16):
        for x in range(16):
            distance = math.hypot(x + 0.5 - 8.0, (y + 0.5 - 9.5) * 1.2)
            if 3.4 <= distance <= 5.2:
                canvas.set(x, y, SILVER if y < 10 else SILVER_DARK)
    for x, y in ((4, 10), (11, 11), (8, 14)):
        canvas.set(x, y, (180, 235, 255, 255))
    ball(canvas, 8.0, 4.0, 2.2, (70, 220, 200, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(7, 3, WHITE)
    return canvas.pixels


def build_volatile_bubble_core() -> Pixels:
    """Volatile Bubble Core: a glowing orange core with thin cracks and fizzing sparks inside."""
    canvas = Canvas()
    ball(canvas, 8.0, 8.5, 5.6, (240, 120, 40, 255))
    ball(canvas, 8.5, 9.0, 2.8, (255, 220, 120, 255))
    line(canvas, [(4, 7), (5, 8), (6, 8), (10, 5), (11, 6), (11, 11), (12, 12), (6, 12)], (120, 40, 20, 255))
    for x, y in ((6, 6), (10, 10), (8, 12), (12, 8)):
        canvas.set(x, y, (255, 250, 200, 255))
    canvas.add_outline(OUTLINE)
    canvas.set(5, 5, WHITE)
    return canvas.pixels


def build_pearl_of_loyalty() -> Pixels:
    """Pearl of Loyalty: a large white-blue pearl with a nacre sheen in a small metal setting."""
    canvas = Canvas()
    ball(canvas, 8.0, 9.0, 5.2, (235, 242, 255, 255))
    for y in range(4, 15):
        for x in range(3, 14):
            if canvas.pixels[y][x][3]:
                hue = (x * 0.05 + y * 0.04 + 0.5) % 1.0
                canvas.set(x, y, art_style.mix(canvas.pixels[y][x], art_style.rainbow(hue, 0.25, 1.0), 0.2))
    canvas.rect(6, 2, 9, 3, SILVER_DARK)
    canvas.rect(7, 1, 8, 1, SILVER)
    canvas.add_outline(OUTLINE)
    canvas.set(6, 6, WHITE)
    canvas.set(5, 7, WHITE)
    return canvas.pixels


def build_conductors_whistle() -> Pixels:
    """Conductor's Whistle: a golden whistle with turquoise inlays on a small chain."""
    canvas = Canvas()
    for y in range(6, 12):
        for x in range(4, 14):
            if x < 9 or math.hypot(x + 0.5 - 10.5, y + 0.5 - 9.0) <= 3.2:
                canvas.set(x, y, GOLD if y < 9 else GOLD_DARK)
    canvas.rect(10, 7, 11, 8, (50, 40, 30, 255))
    canvas.rect(5, 8, 7, 8, (70, 220, 200, 255))
    canvas.set(12, 10, (70, 220, 200, 255))
    for i in range(5):
        canvas.set(3 - i // 2, 6 - i, SILVER if i % 2 == 0 else SILVER_DARK)
    canvas.add_outline(OUTLINE)
    canvas.set(5, 7, WHITE)
    return canvas.pixels


def build_sacrificial_bubble() -> Pixels:
    """Sacrificial Bubble: a see-through blue-violet sphere with a small glowing bubble floating inside."""
    canvas = Canvas()
    for y in range(16):
        for x in range(16):
            dx, dy = x + 0.5 - 8.0, y + 0.5 - 8.0
            distance = math.hypot(dx, dy)
            if distance <= 7.0:
                edge = max(0.0, (distance - 4.5) / 2.5)
                tint = art_style.mix((120, 140, 240, 255), (180, 120, 240, 255), (dx + 7.0) / 14.0)
                canvas.set(x, y, art_style.with_alpha(tint, round(70 + 170 * edge)))
    ball(canvas, 8.5, 8.5, 2.0, (230, 245, 255, 255))
    canvas.set(8, 8, WHITE)
    canvas.set(4, 4, WHITE)
    canvas.set(5, 3, WHITE)
    return canvas.pixels


def build_overloaded_soap_battery() -> Pixels:
    """Overloaded Soap Battery: a small device in a glass casing with a bright turquoise-and-orange core, metal
    caps and sparks."""
    canvas = Canvas()
    canvas.rect(4, 3, 11, 14, (200, 235, 245, 150))
    canvas.rect(4, 3, 11, 4, SILVER)
    canvas.rect(4, 13, 11, 14, SILVER_DARK)
    canvas.rect(6, 1, 9, 2, SILVER)
    ball(canvas, 8.0, 7.5, 2.4, (90, 230, 210, 255))
    ball(canvas, 8.0, 10.5, 2.2, (255, 150, 60, 255))
    canvas.set(7, 9, (255, 240, 200, 255))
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
        write_png(assets / "textures" / "mob_effect" / "soap_venom.png", build_soap_venom_icon())
        written += 2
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
