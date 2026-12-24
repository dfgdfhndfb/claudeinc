#!/usr/bin/env python3
"""The particles, stage profiles and sprites of the two ultimate abilities.

Bubble Apocalypse - The Cascade of Doom: a giant soap-bubble meteor is formed in the sky, falls on the target and
bursts, and its fragments burst again in a cascade of four levels. Abyssal Singularity - The World Devourer: a dark
bubble grows into an unstable sphere, pulls everything in, collapses and erupts. The server sends the stages; the
client's ``UltimateVfx`` draws the geometry in code (the meteor's and the singularity's shells, rings, shock waves,
cracks, lenses) and plays, for every stage, the cues of the profiles written here.

Writes, from one description, so that profiles, effects and sprites always agree:

* ``vfx/projectile/ultimate/bubble_apocalypse.json`` and ``abyssal_singularity.json`` - the stages (``stages``) and
  the palettes the code colours its geometry with (``shell``, ``core``, ``accent``, ``glow``, ``rim``, ``dark``);
* ``vfx/projectile/ultimate/cascade_large*.json`` and ``cascade_small.json`` - the trails of the cascade's flying
  bubbles (three looks of the large ones, one of the small ones);
* ``fx/ultimate/**.json`` - the BubbleFX effects the cues play and the ones the code spawns along trajectories
  (``CODE_SPAWNED``);
* ``textures/fx/ultimate/*.png`` - the pixel sprites those effects draw, white and grey so the colours of the
  effects (and any tint) colour them.

The sounds the cues name are synthesized by ``tools/ultimate_sounds.py``; the block and interface textures by
``tools/ultimate_art.py``. Particle counts are as designed for High: the engine thins them for lower settings and
distance, and the profiles leave the decorative layers out below Medium, High or Ultra (``min_quality``).

Effects are authored for the default stage values (strike radius 14, meteor radius 8, eruption radius 12, the
cascade's hit sizes 1.6 / 0.8 / 0.35): the cues do not use ``scale_by``, because the director turns a stage's value
into a size factor that only suits values near 1.

Usage:
    python3 tools/ultimate_vfx.py [--resources DIR] [--check] [--sheet PNG]
"""

from __future__ import annotations

import argparse
import copy
import functools
import json
import math
import random
import sys
from pathlib import Path
from typing import Callable

from PIL import Image, ImageChops, ImageDraw

import ranger_fx
import ranger_vfx
from ranger_fx import RAINBOW, WHITE_HOT, EffectError, argb, bubbles, flash, shell, sparks
from ranger_vfx import (BAYER4, LEVELS, VfxError, _check_keys, _check_number, _check_phase, _check_tint,
                        _check_width, ahead, distortion, inward, render, sprite, sphere)
from ultimate_sounds import SOUNDS as SOUND_CATALOGUE

MOD_ID = "bubblegun"
DEFAULT_RESOURCES = Path("src/main/resources")
FX_FOLDER = "ultimate"
"""Effects live in ``fx/ultimate`` and are named ``ultimate/<group>/<name>`` in profiles."""
SPRITE_FOLDER = "ultimate"
"""Sprites live in ``textures/fx/ultimate`` and are named ``ultimate/<name>`` in effects."""
PROFILE_FOLDER = "ultimate"
"""Profiles live in ``vfx/projectile/ultimate``."""
SOUND_PREFIX = "ultimate"

Json = dict
Cue = dict
Emitter = dict
Effect = dict


# ===============================================================================================================
# Timeline of the abilities (seconds), as the server runs them; the profiles' repeats span these.
# ===============================================================================================================

PREPARE_SECONDS = 2.0
"""Bubble Apocalypse's preparation round the caster."""
FORM_SECONDS = 2.0
"""The meteor forming in the sky."""
FALL_SECONDS = 2.5
"""The meteor's fall."""
APPROACH_SECONDS = 0.8
"""From the ``approach`` stage to the impact."""
MARK_SECONDS = 6.0
"""How long the target mark shows, from its stage (sent with the preparation) to just before the impact."""
SETTLE_SECONDS = 5.0
"""Foam settling after the cascade."""
SEED_SECONDS = 0.8
"""Abyssal Singularity's seed, before it grows."""
GROW_SECONDS = 1.2
"""The singularity growing to its full size."""
PULL_SECONDS = 2.5
"""The singularity pulling everything in."""
RESIDUE_SECONDS = 4.0
"""The residual zone after the eruption."""


# ===============================================================================================================
# Colours
# ===============================================================================================================

CYAN = "#5ADCEB"
TEAL = "#40E8D8"
SKY = "#9AF4FF"
VIOLET = "#9A4BE0"
LILAC = "#C89BFF"
PINK = "#FF9FE0"
GOLD = "#FFD45A"
DEEP = "#3A5AE8"
FOAM_WHITE = "#F4F8FC"
FOAM_SHADE = "#C4CEDE"
DUST = "#C8C0B4"
STONE = "#9A928A"

FILM = [[0, SKY], [0.25, TEAL], [0.5, LILAC], [0.75, PINK], [1, GOLD]]
"""The soap film's run of colour over a particle's life: sky blue and turquoise to violet, pink and gold."""
FILM_HOT = [[0, "#FFFFFF"], [0.15, SKY], [0.4, TEAL], [0.65, LILAC], [0.85, PINK], [1, GOLD]]
LIQUID = [[0, "#FFFFFF"], [0.3, SKY], [1, "#40B8E8"]]
"""Bubble liquid: white where it is thin, soap blue where it is deep."""

ABYSS_DARK = "#14062E"
ABYSS_VIOLET = "#5A1E9A"
ABYSS_PURPLE = "#9A4BE0"
ABYSS_PINK = "#FF5AC8"
ABYSS_TEAL = "#3DF0E0"
ABYSS_LIGHT = "#F4E8FF"
ABYSS_FILM = [[0, ABYSS_TEAL], [0.35, "#B48CFF"], [0.7, ABYSS_PINK], [1, ABYSS_VIOLET]]
"""The singularity's film: turquoise to violet, pink and deep purple."""
VOID = [[0, "#2A0E4A"], [1, "#08020F"]]
"""Darkness drawn translucent (it darkens what is behind it)."""
LAVENDER_FOAM = [[0, ABYSS_LIGHT], [1, "#B8A0D8"]]

APOCALYPSE_PALETTE = {"shell": "#7FE7FF", "core": "#FFFFFF", "accent": "#FF7AE0", "glow": SKY, "rim": LILAC,
                      "dark": "#1A2A6A", "gold": GOLD, "teal": TEAL}
"""Bubble Apocalypse: the meteor's film (``shell``), its white core, pink accents, sky-blue glow, violet rim, a deep
blue for shadows and the gold of the film's warm end."""
SINGULARITY_PALETTE = {"shell": ABYSS_VIOLET, "core": ABYSS_LIGHT, "accent": ABYSS_PINK, "glow": ABYSS_TEAL,
                       "rim": "#B48CFF", "dark": ABYSS_DARK}
"""Abyssal Singularity: dark violet film, a pale core, pink accents, turquoise glow, lilac rim and its void."""


class Tone:
    """The colours one ability gives the cascade's explosions (they share their shapes, not their colours).

    film:      the film's colour curve (shards, rings, sparks)
    hot:       the hottest colour (flashes)
    main:      the body colour (waves)
    deep:      the colour flashes fade to
    foam:      foam's colour curve
    liquid:    the bubble liquid's tint
    thickness: the soap film's thickness, nanometres (its rainbow)
    """

    def __init__(self, film: list, hot: str, main: str, deep: str, foam: list, liquid: str, thickness: int) -> None:
        self.film = film
        self.hot = hot
        self.main = main
        self.deep = deep
        self.foam = foam
        self.liquid = liquid
        self.thickness = thickness


APOCALYPSE_TONE = Tone(FILM, "#FFFFFF", CYAN, DEEP, [[0, "#FFFFFF"], [1, FOAM_SHADE]], "#BFF4FF", 520)
SINGULARITY_TONE = Tone(ABYSS_FILM, ABYSS_LIGHT, ABYSS_PURPLE, ABYSS_DARK, LAVENDER_FOAM, "#B48CFF", 640)


# ===============================================================================================================
# Pixel sprites (textures/fx/ultimate): white and grey in a few stepped levels (ranger_vfx.LEVELS), hard pixel edges,
# dithering only at soft edges.
# ===============================================================================================================

RANK = {"1": 1, "2": 2, "5": 3, "3": 4, "4": 5}
"""Which level wins where shapes overlap: white over lit grey over shade over soft over faint."""


class Pixels:
    """A square grid of pixel levels; where shapes overlap the brighter level stays."""

    def __init__(self, size: int) -> None:
        if size <= 0:
            raise VfxError(f"a sprite needs a positive size, got {size}")
        self.size = size
        self.grid: list[list[str | None]] = [[None] * size for _ in range(size)]

    def put(self, x: int, y: int, level: str) -> None:
        """Set a pixel unless it already holds a brighter level (outside the grid nothing happens)."""
        if level not in RANK:
            raise VfxError(f"unknown pixel level {level!r}")
        if not (0 <= x < self.size and 0 <= y < self.size):
            return
        current = self.grid[y][x]
        if current is None or RANK[level] >= RANK[current]:
            self.grid[y][x] = level

    def line(self, x0: float, y0: float, x1: float, y1: float, level: str) -> None:
        """A one-pixel line between two points."""
        steps = max(1, int(math.ceil(max(abs(x1 - x0), abs(y1 - y0)))))
        for step in range(steps + 1):
            t = step / steps
            self.put(int(math.floor(x0 + (x1 - x0) * t)), int(math.floor(y0 + (y1 - y0) * t)), level)

    def image(self) -> Image.Image:
        """The grid as an RGBA image."""
        image = Image.new("RGBA", (self.size, self.size), (0, 0, 0, 0))
        for y, row in enumerate(self.grid):
            for x, level in enumerate(row):
                if level is not None:
                    colour = LEVELS[level]
                    if colour is not None:
                        image.putpixel((x, y), colour)
        return image


def _centre_distance(x: int, y: int, size: int) -> tuple[float, float]:
    """A pixel's distance from the grid's centre and its angle in degrees (0 to the right, 90 up)."""
    px, py = x + 0.5 - size / 2, size / 2 - (y + 0.5)
    return math.hypot(px, py), math.degrees(math.atan2(py, px)) % 360.0


def _sigil(variant: int) -> Image.Image:
    """A soap rune for the ground: a ring with four outward ticks round a bubble glyph (a bubble over a wave, or
    three linked bubbles)."""
    grid = Pixels(16)
    for y in range(16):
        for x in range(16):
            reach, _angle = _centre_distance(x, y, 16)
            if abs(reach - 6.6) < 0.55:
                grid.put(x, y, "3")
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        grid.put(x, y, "2")
    if variant == 0:
        for y in range(16):
            for x in range(16):
                if abs(math.hypot(x + 0.5 - 8.0, y + 0.5 - 6.8) - 2.4) < 0.5:
                    grid.put(x, y, "4")
        grid.put(6, 5, "4")
        for x in range(4, 12):
            wave = 10.8 + 0.9 * math.sin((x - 4) * math.pi / 2.0)
            grid.put(x, int(round(wave)), "4")
        grid.put(4, 4, "2")
        grid.put(11, 4, "2")
    else:
        centres = ((8.0, 5.0), (5.2, 10.0), (10.8, 10.0))
        for index, (cx, cy) in enumerate(centres):
            nx, ny = centres[(index + 1) % 3]
            grid.line(cx, cy, nx, ny, "2")
        for cx, cy in centres:
            for y in range(16):
                for x in range(16):
                    reach = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
                    if abs(reach - 1.5) < 0.5:
                        grid.put(x, y, "4")
        grid.put(7, 8, "4")
    return grid.image()


def _film_shard() -> Image.Image:
    """A torn piece of a giant bubble's shell: a curved plate with a bright outer rim, a lit inner rim, two broken
    ends cut in steps, faint film bands across it and a glint."""
    grid = Pixels(32)
    cx, cy = -4.0, 36.0
    for y in range(32):
        for x in range(32):
            dx, dy = x + 0.5 - cx, cy - (y + 0.5)
            reach = math.hypot(dx, dy)
            angle = math.degrees(math.atan2(dy, dx))
            depth = (reach - 21.0) / 10.0
            tooth = 3.0 * abs(((reach * 0.5) % 2.0) - 1.0)
            low = 20.0 + 7.0 * depth + tooth
            high = 70.0 - 5.0 * depth - (4.0 if 0.35 < depth < 0.6 else 0.0)
            if not (21.0 <= reach <= 31.0 and low <= angle <= high):
                continue
            edge = min(angle - low, high - angle) * math.radians(1.0) * reach
            if 31.0 - reach < 1.3:
                level = "4"
            elif reach - 21.0 < 1.0 or edge < 1.1:
                level = "3"
            elif math.sin(reach * 0.9 + angle * 0.15) > 0.55:
                level = "2"
            else:
                level = "1"
            grid.put(x, y, level)
    for x, y in ((14, 9), (15, 9), (13, 10), (16, 8)):
        grid.put(x, y, "4")
    return grid.image()


def _distance_field(grid: Pixels, core: set[tuple[int, int]], halo: float, dither_halo: float) -> None:
    """Draws a set of core pixels white, the pixels next to them soft, and a dithered faint halo further out."""
    for y in range(grid.size):
        for x in range(grid.size):
            nearest = min((math.hypot(x - cx, y - cy) for cx, cy in core), default=99.0)
            if nearest < 0.5:
                grid.put(x, y, "4")
            elif nearest <= halo:
                grid.put(x, y, "2")
            elif nearest <= dither_halo and (x + y) % 2 == 0:
                grid.put(x, y, "1")


def _walk(rng: random.Random, x: float, y: float, angle: float, length: int, wiggle: float,
          core: set[tuple[int, int]]) -> list[tuple[float, float, float]]:
    """A jagged path from a point (degrees, y down), adding its pixels to ``core``; returns its points."""
    points = []
    for step in range(length):
        if step % 3 == 0:
            angle += rng.uniform(-wiggle, wiggle)
        x += math.cos(math.radians(angle))
        y -= math.sin(math.radians(angle))
        core.add((int(math.floor(x)), int(math.floor(y))))
        points.append((x, y, angle))
    return points


def _crack() -> Image.Image:
    """An energy crack: three jagged branches from a hot centre, each forking once, with a soft rim and a
    dithered halo."""
    rng = random.Random(7)
    grid = Pixels(32)
    core: set[tuple[int, int]] = set()
    for base in (25.0, 145.0, 265.0):
        points = _walk(rng, 16.0, 16.0, base + rng.uniform(-15.0, 15.0), 14, 38.0, core)
        fork_x, fork_y, fork_angle = points[len(points) // 2]
        _walk(rng, fork_x, fork_y, fork_angle + rng.choice((-1, 1)) * 50.0, 5, 30.0, core)
    _distance_field(grid, core, 1.01, 2.1)
    for x in (15, 16):
        for y in (15, 16):
            grid.put(x, y, "4")
    return grid.image()


def _arc() -> Image.Image:
    """A discharge running over a surface: a zig-zag bow of light with a short fork and sparks at its ends."""
    rng = random.Random(11)
    grid = Pixels(32)
    core: set[tuple[int, int]] = set()
    previous = None
    steps = 36
    for index in range(steps + 1):
        t = index / steps
        angle = math.radians(200.0 + 140.0 * t)
        jitter = (1.6 if index % 2 == 0 else -1.6) * rng.uniform(0.4, 1.0) * math.sin(math.pi * t)
        x = 16.0 + (11.0 + jitter) * math.cos(angle)
        y = 10.0 - (11.0 + jitter) * math.sin(angle)
        if previous is not None:
            steps_between = max(1, int(math.ceil(max(abs(x - previous[0]), abs(y - previous[1])))))
            for step in range(steps_between + 1):
                u = step / steps_between
                core.add((int(previous[0] + (x - previous[0]) * u), int(previous[1] + (y - previous[1]) * u)))
        previous = (x, y)
    _walk(rng, 16.0, 21.0, 270.0, 6, 35.0, core)
    _distance_field(grid, core, 1.01, 1.9)
    for x, y in ((5, 13), (26, 13)):
        grid.put(x, y, "4")
        grid.put(x - 1, y, "3")
        grid.put(x + 1, y, "3")
        grid.put(x, y - 1, "3")
        grid.put(x, y + 1, "3")
    return grid.image()


def _mark() -> Image.Image:
    """The target mark: a dashed outer ring, a thin inner ring, four chevrons pointing in and a bubble at the
    centre."""
    grid = Pixels(32)
    for y in range(32):
        for x in range(32):
            reach, angle = _centre_distance(x, y, 32)
            if abs(reach - 14.2) < 0.75 and (angle + 15.0) % 45.0 < 30.0:
                grid.put(x, y, "3")
            elif abs(reach - 9.5) < 0.5:
                grid.put(x, y, "4")
            elif abs(reach - 3.0) < 0.55:
                grid.put(x, y, "4")
            elif reach < 2.5:
                grid.put(x, y, "1")
    for turn in range(4):
        angle = math.radians(90.0 * turn)
        ux, uy = math.cos(angle), -math.sin(angle)
        vx, vy = -uy, ux
        tip = 10.8
        for side in (-1, 1):
            for step in range(4):
                along = tip + step * 0.9
                across = side * step * 0.9
                grid.put(int(math.floor(16.0 + ux * along + vx * across)),
                         int(math.floor(16.0 + uy * along + vy * across)), "4")
    grid.put(14, 14, "4")
    return grid.image()


def _ripple() -> Image.Image:
    """A pressure wave: a bright front with a lit line behind it and a fading dithered wake."""
    grid = Pixels(32)
    for y in range(32):
        for x in range(32):
            reach, _angle = _centre_distance(x, y, 32)
            if abs(reach - 13.6) < 0.95:
                grid.put(x, y, "4")
            elif abs(reach - 11.6) < 0.5:
                grid.put(x, y, "3")
            elif abs(reach - 9.8) < 0.5 and (x + y) % 2 == 0:
                grid.put(x, y, "2")
            elif abs(reach - 8.0) < 0.5 and x % 2 == 0 and y % 2 == 0:
                grid.put(x, y, "1")
    return grid.image()


def _splash() -> Image.Image:
    """A crown of bubble liquid seen from the side: a pool, tongues rising from its rim with drops above them, and
    a central jet."""
    grid = Pixels(32)
    for y in range(32):
        for x in range(32):
            ex = (x + 0.5 - 16.0) / 11.0
            ey = (y + 0.5 - 25.0) / 3.0
            value = ex * ex + ey * ey
            if value <= 1.0:
                grid.put(x, y, "3" if value > 0.6 else "1")
    tongues = ((-9.5, 8.0, -2.0), (-6.0, 11.0, -1.0), (-2.5, 7.0, -0.5), (2.5, 7.5, 0.5), (6.0, 11.5, 1.0),
               (9.5, 8.5, 2.0))
    for base, height, lean in tongues:
        for step in range(int(height)):
            t = step / height
            x = 16.0 + base + lean * t * 2.0
            y = 24.0 - step
            width = 1.6 * (1.0 - t) + 0.4
            for offset in range(-1, 2):
                if abs(offset) <= width:
                    grid.put(int(math.floor(x + offset)), int(y), "4" if offset < 0 else "3")
        tip_x = 16.0 + base + lean * 2.6
        tip_y = 24.0 - height - 2.5
        for y in range(32):
            for x in range(32):
                if math.hypot(x + 0.5 - tip_x, y + 0.5 - tip_y) <= 1.25:
                    grid.put(x, y, "4")
    grid.line(16.0, 23.0, 16.0, 9.0, "4")
    grid.line(15.0, 22.0, 15.0, 12.0, "3")
    for y in range(32):
        for x in range(32):
            if math.hypot(x + 0.5 - 16.0, y + 0.5 - 5.5) <= 1.5:
                grid.put(x, y, "4")
    return grid.image()


def _foam_puff() -> Image.Image:
    """A big clump of foam: overlapping rounded lumps lit from the top left with cool shaded undersides and a few
    bubble holes."""
    grid = Pixels(32)
    blobs = ((10.0, 19.0, 6.5), (19.0, 17.0, 7.5), (15.0, 10.5, 6.0), (24.5, 22.0, 5.0), (8.0, 24.5, 4.5),
             (20.5, 25.0, 5.0))
    for y in range(32):
        for x in range(32):
            for cx, cy, radius in blobs:
                dx, dy = x + 0.5 - cx, y + 0.5 - cy
                if dx * dx + dy * dy <= radius * radius:
                    slope = (dx + dy) / radius
                    grid.put(x, y, "4" if slope < -0.35 else "5" if slope > 0.75 else "3")
    for cx, cy, radius in ((17.0, 15.0, 1.5), (11.0, 20.5, 1.2), (22.5, 21.0, 1.3), (14.0, 25.0, 1.0)):
        for y in range(32):
            for x in range(32):
                if abs(math.hypot(x + 0.5 - cx, y + 0.5 - cy) - radius) < 0.5:
                    grid.grid[y][x] = "5"
    return grid.image()


def _orb() -> Image.Image:
    """A glowing mote: a tiny bubble with a bright rim, a soft middle, a glint and a dithered halo."""
    grid = Pixels(16)
    for y in range(16):
        for x in range(16):
            reach, _angle = _centre_distance(x, y, 16)
            if abs(reach - 3.2) < 0.6:
                grid.put(x, y, "4")
            elif reach < 2.6:
                grid.put(x, y, "2")
            elif abs(reach - 5.0) < 0.6 and (x + y) % 2 == 0:
                grid.put(x, y, "1")
    grid.put(6, 6, "4")
    return grid.image()


def _void() -> Image.Image:
    """A wisp of darkness: a dense heart thinning to an ordered dither, its edge torn into three lobes."""
    grid = Pixels(32)
    for y in range(32):
        for x in range(32):
            reach, angle = _centre_distance(x, y, 32)
            ratio = reach / 14.0
            density = 1.0 - ratio + 0.25 * math.sin(math.radians(3.0 * angle) + reach * 0.5) * ratio
            if density <= 0.0:
                continue
            threshold = (BAYER4[y % 4][x % 4] + 0.5) / 16.0
            if density * 1.5 > threshold:
                grid.put(x, y, "3" if density > 0.6 else "2" if density > 0.35 else "1")
    return grid.image()


def _spiral() -> Image.Image:
    """Two arms of bubbles wound round a bright centre, the bubbles growing outwards along a dotted thread."""
    grid = Pixels(32)
    turn = 1.4 * math.pi
    for arm in range(2):
        start = arm * math.pi
        for index in range(48):
            t = index / 47
            if index % 2 == 0:
                angle = start + t * turn
                reach = 2.0 + t * 12.0
                grid.put(int(math.floor(16.0 + reach * math.cos(angle))),
                         int(math.floor(16.0 - reach * math.sin(angle))), "1")
        for bead in range(1, 7):
            t = bead / 6
            angle = start + t * turn
            reach = 2.0 + t * 12.0
            bx, by = 16.0 + reach * math.cos(angle), 16.0 - reach * math.sin(angle)
            radius = 0.6 + t * 1.8
            for y in range(32):
                for x in range(32):
                    distance = math.hypot(x + 0.5 - bx, y + 0.5 - by)
                    if radius < 1.1 and distance <= radius + 0.3:
                        grid.put(x, y, "4")
                    elif abs(distance - radius) < 0.5:
                        grid.put(x, y, "4" if t < 0.6 else "3")
    for y in range(32):
        for x in range(32):
            reach, _angle = _centre_distance(x, y, 32)
            if reach < 1.2:
                grid.put(x, y, "4")
            elif abs(reach - 2.2) < 0.45:
                grid.put(x, y, "2")
    return grid.image()


def _pop_ring() -> Image.Image:
    """A bubble's pop: a ring broken in four places with short rays flying out between the breaks."""
    grid = Pixels(16)
    for y in range(16):
        for x in range(16):
            reach, angle = _centre_distance(x, y, 16)
            gap = min(angle % 90.0, 90.0 - angle % 90.0) < 12.0
            if abs(reach - 4.6) < 0.6 and not gap:
                grid.put(x, y, "4")
    for turn in range(4):
        ray = math.radians(45.0 + 90.0 * turn)
        grid.line(8.0 + 5.9 * math.cos(ray), 8.0 - 5.9 * math.sin(ray), 8.0 + 7.4 * math.cos(ray),
                  8.0 - 7.4 * math.sin(ray), "3")
        dot = math.radians(90.0 * turn)
        grid.put(int(math.floor(8.0 + 6.6 * math.cos(dot))), int(math.floor(8.0 - 6.6 * math.sin(dot))), "2")
    return grid.image()


def _bubble_cluster() -> Image.Image:
    """Three tiny bubbles stuck together, each with its rim, a faint fill and a glint."""
    grid = Pixels(16)
    for cx, cy, radius in ((5.5, 9.5, 3.2), (11.0, 5.5, 2.3), (11.5, 12.0, 1.6)):
        for y in range(16):
            for x in range(16):
                distance = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
                if abs(distance - radius) < 0.5:
                    grid.put(x, y, "4")
                elif distance < radius - 0.5:
                    grid.put(x, y, "1")
        grid.put(int(cx - radius * 0.45), int(cy - radius * 0.45), "4")
    return grid.image()


SPRITES: dict[str, Callable[[], Image.Image]] = {
    "sigil": lambda: _sigil(0),
    "sigil_b": lambda: _sigil(1),
    "film_shard": _film_shard,
    "crack": _crack,
    "arc": _arc,
    "mark": _mark,
    "ripple": _ripple,
    "splash": _splash,
    "foam_puff": _foam_puff,
    "orb": _orb,
    "void": _void,
    "spiral": _spiral,
    "pop_ring": _pop_ring,
    "bubbles3": _bubble_cluster,
}
"""Every sprite by name (``textures/fx/ultimate/<name>.png``)."""

SPRITE_MCMETA = {"texture": {"blur": False, "clamp": True}}
"""Pixel sprites are sampled without blur, as the other BubbleFX textures."""


def tex(name: str) -> str:
    """One of this file's sprites as an effect names it."""
    if name not in SPRITES:
        raise VfxError(f"no ultimate sprite {name}")
    return f"{SPRITE_FOLDER}/{name}"


def vtex(name: str) -> str:
    """One of the ranger VFX sprites (``ranger_vfx.SPRITES``) as an effect names it."""
    if name not in ranger_vfx.SPRITES:
        raise VfxError(f"no ranger VFX sprite {name}")
    return f"{ranger_vfx.SPRITE_FOLDER}/{name}"


# ===============================================================================================================
# Building blocks (on top of ranger_fx's and ranger_vfx's)
# ===============================================================================================================

POP = "ranger/pop"
"""The splash a soap bubble ends with (``fx/ranger/pop``)."""


def area(radius: float, angle: float = 12.0) -> dict:
    """A level disc filled evenly (a cone's base): particles are born anywhere on it and go out upwards within
    ``angle`` degrees (``direction: outward``)."""
    return {"type": "cone", "radius": radius, "angle": angle, "axis": [0, 1, 0]}


def ring_shape(radius: float) -> dict:
    """A level circle: particles are born on its edge and go out away from its centre (``direction: outward``)."""
    return {"type": "ring", "radius": radius, "axis": [0, 1, 0]}


def fade(peak: float = 1.0, *, hold: float = 0.7) -> list:
    """An alpha curve: full from the start, holding until ``hold`` of the life, then fading out."""
    return [[0, peak], [hold, peak * 0.8], [1, 0]]


def swell(peak: float = 1.0, rise: float = 0.2, hold: float = 0.75) -> list:
    """An alpha curve fading in over ``rise`` of the life, holding, and fading out after ``hold``."""
    return [[0, 0], [rise, peak], [hold, peak], [1, 0]]


def streak(count: int, speed: tuple[float, float], colour, *, life, width: float, length: int,
           direction="outward", spread: float = 0.0, gravity: float = 0.0, drag: float = 0.0,
           shape: dict | None = None, speed_over_life=None, alpha: float = 0.85, glow_power: float = 1.8,
           delay: float = 0.0, rate: float = 0.0, duration: float = 0.0) -> Emitter:
    """Ribbons that trace their own flight: liquid streams, energy drawn in, lines along the ground. Each records
    where it has been and draws a tapering band through those points."""
    if not 2 <= length <= ranger_fx.MAX_RIBBON:
        raise VfxError(f"a streak's length must be 2..{ranger_fx.MAX_RIBBON}, is {length}")
    particle: dict = {"type": "ribbon", "lifetime": list(life) if isinstance(life, tuple) else life,
                      "texture": "trail", "material": "emissive", "glow": glow_power,
                      "ribbon": {"length": length, "width": width}, "color": colour, "alpha": fade(alpha),
                      "speed": list(speed), "direction": direction}
    if spread:
        particle["spread"] = spread
    if gravity:
        particle["gravity"] = gravity
    if drag:
        particle["drag"] = drag
    if speed_over_life is not None:
        particle["speed_over_life"] = speed_over_life
    emitter: Emitter = {"particle": particle}
    if shape is not None:
        emitter["shape"] = shape
    if rate:
        emitter.update({"mode": "stream", "rate": rate, "duration": duration})
    else:
        emitter["count"] = count
    if delay:
        emitter["delay"] = delay
    return emitter


INWARD = [[0, -1], [1, -1]]
"""``speed_over_life`` that turns an outward launch round: born on a sphere, flying in to its centre."""
BACKWARD = [[0, -1], [1, -1]]
"""``speed_over_life`` for ``direction: aim`` that sends a particle against the aim."""


def inward_streaks(count: int, radius: float, life: float, colour, *, width: float, length: int,
                   delay: float = 0.0, alpha: float = 0.85) -> Emitter:
    """Ribbons born on a sphere's surface and drawn in to its centre over their life."""
    return streak(count, (radius / life * 0.85, radius / life * 0.95), colour, life=life, width=width,
                  length=length, shape=sphere(radius, True), speed_over_life=INWARD, delay=delay, alpha=alpha)


def with_pop(emitter: Emitter) -> Emitter:
    """The emitter's bubbles end in the soap splash (``ranger/pop``)."""
    emitter["particle"]["on_death"] = POP
    return emitter


def droplet_spray(count: int, speed: tuple[float, float], colour, *, size: float, life: tuple[float, float],
                  direction="aim", spread: float = 45.0, gravity: float = 9.0, shape: dict | None = None,
                  delay: float = 0.0, bounce: float = 0.3) -> Emitter:
    """Bubble liquid flung out in drops that fall, hit the ground and bounce."""
    return sprite("droplet", life, [[0, size], [1, size * 0.5]], colour, count=count, material="translucent",
                  alpha=[[0, 0.95], [0.8, 0.8], [1, 0]], speed=speed, direction=direction, spread=spread,
                  gravity=gravity, drag=1.0, collide=True, bounce=bounce, shape=shape, delay=delay)


def foam_clouds(count: int, colour, *, size: float, life: tuple[float, float], speed: tuple[float, float],
                direction="outward", spread: float = 0.0, shape: dict | None = None, gravity: float = -0.2,
                drag: float = 1.5, alpha: float = 0.85, delay: float = 0.0, rate: float = 0.0,
                duration: float = 0.0) -> Emitter:
    """Foam lumps (``foam_puff``): they swell quickly, drift and thin out; drawn translucent so they cover rather
    than glow."""
    return sprite(tex("foam_puff"), life, [[0, size * 0.35], [0.25, size * 0.8], [1, size]], colour, count=count,
                  material="translucent", alpha=[[0, alpha], [0.65, alpha * 0.7], [1, 0]], speed=speed,
                  direction=direction, spread=spread, shape=shape, gravity=gravity, drag=drag, spin=(-35, 35),
                  delay=delay, rate=rate, duration=duration)


def bloom_flash(colour_from: str, colour_mid: str, colour_to: str, size_from: float, size_to: float,
                duration: float, glow_power: float) -> dict:
    """A flash fading from one colour through a second to nothing."""
    return flash([[0, argb(colour_from, 240)], [0.35, argb(colour_mid, 170)], [1, argb(colour_to, 0)]],
                 [[0, size_from], [1, size_to]], duration=duration, glow_power=glow_power)


# ===============================================================================================================
# The cascade's explosions and flights, in each ability's colours (cascade/* for the apocalypse, singularity/* for
# the singularity's own secondary bubbles). Every level bursts its own way:
#   shatter (tier 1)  - a hard blast: its own shock ring and air wave, film shards, foam lumps, bubbles and spray;
#   multiply (tier 2) - a compact splat: a broken pop ring, a splash crown, a level ring of foam rolling out;
#   bloom (tier 3)    - a tiny cheap pop (at most four emitters): a coloured ring, a few sparks, two bubbles rising,
#                       a puff of foam.
# ===============================================================================================================

def shatter_hit(tone: Tone) -> Effect:
    """A tier 1 bubble bursting against what it hit (aim: the surface's normal)."""
    return {"emitters": [
        sprite(vtex("flare"), 0.18, [[0, 0.6], [0.3, 3.2], [1, 2.0]], tone.hot, alpha=[[0, 1], [1, 0]],
               glow_power=3.0),
        sprite(vtex("shock"), 0.45, [[0, 0.4], [1, 6.5]], tone.film, alpha=[[0, 1], [1, 0]], glow_power=2.2),
        sprite(tex("ripple"), 0.55, [[0, 0.3], [1, 5.0]], tone.main, alpha=[[0, 0.8], [1, 0]], delay=0.05,
               glow_power=1.8),
        sprite(tex("film_shard"), (0.6, 1.0), [[0, 0.55], [1, 0.25]], tone.film, count=8, speed=(5.0, 10.0),
               direction="aim", spread=75, gravity=9.0, drag=1.2, spin=(-540, 540), alpha=fade(0.95),
               glow_power=1.8),
        bubbles(14, (2.0, 6.0), size=0.16, life=(0.8, 1.6), direction="aim", spread=85, colour=tone.liquid,
                film=tone.thickness),
        foam_clouds(5, tone.foam, size=1.6, life=(0.9, 1.5), speed=(1.0, 3.0), direction="aim", spread=70,
                    drag=2.5, gravity=-0.3),
        droplet_spray(12, (4.0, 8.0), tone.liquid, size=0.09, life=(0.5, 0.9), spread=55, gravity=12.0),
        sparks(10, (6.0, 12.0), tone.film, size=0.12, life=(0.2, 0.4), spread=80, drag=4.0),
    ], "flash": bloom_flash(tone.hot, tone.main, tone.deep, 1.2, 4.0, 0.22, 2.8),
        "distortions": [distortion("ring_wave", [[0, 0.4], [1, 6.5]], [[0, 0.3], [1, 0]], 0.45, width=1.0)],
        "shake": {"strength": 0.22, "radius": 14, "duration": 0.35}}


def multiply_hit(tone: Tone) -> Effect:
    """A tier 2 bubble bursting (aim: the surface's normal): compact, wet, foamy - no shards, no flash."""
    return {"emitters": [
        sprite(tex("pop_ring"), 0.22, [[0, 0.5], [1, 2.4]], tone.film, alpha=[[0, 1], [1, 0]], spin=(-180, 180),
               glow_power=2.4),
        sprite(tex("ripple"), 0.3, [[0, 0.3], [1, 3.0]], tone.main, alpha=[[0, 0.85], [1, 0]], glow_power=1.8),
        sprite(tex("splash"), 0.35, [[0, 0.6], [0.4, 1.4], [1, 1.6]], [[0, "#FFFFFF"], [1, tone.liquid]],
               material="translucent", alpha=[[0, 0.95], [1, 0]]),
        sprite(vtex("foam"), (0.6, 0.9), [[0, 0.25], [1, 0.45]], tone.foam, count=8, material="translucent",
               alpha=fade(0.9), speed=(2.5, 3.5), direction="outward", drag=3.0, shape=ring_shape(0.3),
               spin=(-60, 60)),
        bubbles(6, (1.0, 3.0), size=0.1, life=(0.5, 1.0), direction="aim", spread=70, colour=tone.liquid,
                film=tone.thickness, pop=False),
        droplet_spray(6, (3.0, 6.0), tone.liquid, size=0.07, life=(0.4, 0.7), spread=60, gravity=10.0),
    ], "distortions": [distortion("ring_wave", [[0, 0.3], [1, 3.0]], [[0, 0.22], [1, 0]], 0.3, width=0.6)]}


def bloom_hit(tone: Tone) -> Effect:
    """A tier 3 bubble popping: there are many, so it is cheap - four emitters, about ten particles."""
    return {"emitters": [
        sprite(tex("pop_ring"), 0.2, [[0, 0.2], [1, 0.9]], tone.film, alpha=[[0, 1], [1, 0]], glow_power=2.4),
        sparks(3, (1.5, 3.0), RAINBOW, size=0.07, life=(0.15, 0.3), direction="random", spread=0, drag=3.0),
        bubbles(2, (0.2, 0.6), size=0.07, life=(1.2, 2.0), direction=[0, 1, 0], spread=40, colour=tone.liquid,
                drag=1.5, gravity=-0.5, film=tone.thickness, pop=False),
        sprite(vtex("foam"), 0.5, [[0, 0.1], [1, 0.18]], tone.foam, count=3, material="translucent",
               alpha=fade(0.8), speed=(0.8, 1.2), direction="outward", drag=2.5, shape=ring_shape(0.15)),
    ]}


def shatter_launch(tone: Tone) -> Effect:
    """The tier 1 bubbles flung out of the epicentre: a shock ring, streaks and sparks rising, a spray of
    bubbles."""
    return {"emitters": [
        sprite(vtex("shock"), 0.4, [[0, 0.5], [1, 5.0]], tone.main, alpha=[[0, 0.9], [1, 0]], glow_power=2.2),
        sparks(30, (8.0, 16.0), tone.film, size=0.14, life=(0.4, 0.7), direction=[0, 1, 0], spread=60, drag=2.0),
        streak(10, (12.0, 18.0), tone.film, life=0.6, width=0.12, length=10, direction=[0, 1, 0], spread=50,
               gravity=6.0),
        bubbles(16, (3.0, 7.0), size=0.18, life=(0.8, 1.4), direction=[0, 1, 0], spread=60, colour=tone.liquid,
                film=tone.thickness),
    ], "flash": bloom_flash(tone.hot, tone.main, tone.deep, 1.0, 3.0, 0.18, 2.4)}


def multiply_launch(tone: Tone) -> Effect:
    """A tier 1 bubble splitting into tier 2 ones: a small pop ring, its film shell flying apart, short streaks."""
    return {"emitters": [
        sprite(tex("pop_ring"), 0.18, [[0, 0.3], [1, 1.4]], tone.film, alpha=[[0, 1], [1, 0]], glow_power=2.2),
        sparks(8, (2.0, 5.0), tone.film, size=0.08, life=(0.15, 0.3), direction="random", spread=0),
        shell(0.9, tone.liquid, life=0.18, alpha=0.5, film=tone.thickness),
        streak(3, (6.0, 9.0), tone.film, life=0.35, width=0.06, length=6, direction="random"),
    ]}


def spill(tone: Tone) -> Effect:
    """Bubble liquid spilling over the ground: drops spreading and bouncing, a wet sheen, foam rolling out, the
    pool gurgling and glinting for two seconds."""
    return {"emitters": [
        droplet_spray(24, (3.0, 6.0), tone.liquid, size=0.1, life=(0.6, 1.0), direction="outward", spread=0,
                      shape=ring_shape(0.6), gravity=9.0, bounce=0.4),
        sprite(tex("splash"), 0.6, [[0, 1.2], [1, 2.0]], [[0, "#FFFFFF"], [1, tone.liquid]], count=3,
               material="translucent", alpha=[[0, 0.8], [1, 0]], shape=area(1.5)),
        foam_clouds(10, tone.foam, size=1.3, life=(1.6, 2.6), speed=(1.5, 3.0), shape=ring_shape(1.0),
                    gravity=0.0, alpha=0.75),
        with_pop(sprite("bubble", (0.8, 1.4), [[0, 0.05], [0.3, 0.12], [1, 0.1]], tone.liquid, kind="bubble",
                        rate=10, duration=2.0, speed=(0.3, 0.8), direction="outward", shape=area(3.5, 20.0),
                        gravity=-0.3, drag=1.0, film=tone.thickness)),
        sprite("spark", (0.3, 0.6), [[0, 0.08], [1, 0]], tone.film, rate=6, duration=2.0, speed=(0.1, 0.3),
               direction="outward", shape=area(4.0), glow_power=2.2),
    ]}


def large_flight(film: list, liquid: str, thickness: int) -> Effect:
    """Left behind a flying tier 1 bubble every few ticks: a bubble, a coloured spark and a falling drop."""
    return {"emitters": [
        sprite("bubble", (0.6, 1.0), [[0, 0.08], [0.3, 0.16], [1, 0.12]], liquid, kind="bubble",
               speed=(0.2, 0.6), direction="random", drag=1.5, gravity=-0.3, shape=sphere(0.6, True),
               film=thickness),
        sprite("spark", (0.3, 0.5), [[0, 0.1], [1, 0]], film, speed=(0.3, 0.8), direction="random",
               shape=sphere(0.5, True), glow_power=2.2),
        droplet_spray(1, (0.0, 0.5), liquid, size=0.07, life=(0.4, 0.6), direction="random", spread=0,
                      gravity=8.0, shape=sphere(0.5, True)),
    ]}


def cascade_effects(tone: Tone, group: str) -> dict[str, Effect]:
    """The cascade's explosions in one ability's colours, by name under ``fx/ultimate``."""
    effects = {
        f"{group}/shatter_hit": shatter_hit(tone),
        f"{group}/multiply_hit": multiply_hit(tone),
        f"{group}/bloom_hit": bloom_hit(tone),
        f"{group}/spill": spill(tone),
    }
    if group == "cascade":
        effects[f"{group}/shatter_launch"] = shatter_launch(tone)
        effects[f"{group}/multiply_launch"] = multiply_launch(tone)
    return effects


LARGE_LOOKS = {
    "": (FILM, "#BFF4FF", 520),
    "_prism": ([[0, "#FFFFFF"], [0.3, GOLD], [0.65, PINK], [1, LILAC]], "#FFE0F4", 600),
    "_tide": ([[0, "#FFFFFF"], [0.3, SKY], [0.7, TEAL], [1, DEEP]], "#9AF4FF", 420),
}
"""The tier 1 bubbles' three looks by suffix: rainbow film, gold-pink prism, turquoise tide (flight effect
``cascade/large_flight<suffix>``, trail profile ``ultimate/cascade_large<suffix>``)."""


def flight_effects() -> dict[str, Effect]:
    """What the code spawns round the cascade's flying bubbles."""
    effects = {f"cascade/large_flight{suffix}": large_flight(*look) for suffix, look in LARGE_LOOKS.items()}
    effects["cascade/small_flight"] = {"emitters": [
        sprite("spark", (0.25, 0.4), [[0, 0.07], [1, 0]], RAINBOW, speed=(0.2, 0.5), direction="random",
               shape=sphere(0.3, True), glow_power=2.2),
        sprite("bubble", (0.4, 0.7), [[0, 0.04], [0.3, 0.08], [1, 0.06]], "#BFF4FF", count=1, kind="bubble",
               speed=(0.1, 0.3), direction="random", gravity=-0.3, shape=sphere(0.3, True), film=520),
    ]}
    effects["cascade/bloom_flight"] = {"emitters": [
        sprite("spark", 0.3, [[0, 0.06], [1, 0]], RAINBOW, glow_power=2.4),
    ]}
    return effects


# ===============================================================================================================
# Bubble Apocalypse (fx/ultimate/apocalypse)
# ===============================================================================================================

def _apocalypse_prepare() -> dict[str, Effect]:
    return {
        "cast": {"emitters": [
            ahead("ring", 1, 1.3, 0.45, [[0, 0.3], [0.45, 1.0], [1, 1.5]], CYAN, spread=0, alpha=0.8),
            ahead(vtex("runering"), 1, 1.3, 0.6, [[0, 0.4], [0.45, 0.9], [1, 1.1]], FILM, spread=0, alpha=0.9,
                  spin=(240, 240)),
            ahead("spark", 16, 1.3, 0.55, [[0, 0.03], [0.5, 0.08], [1, 0]], FILM, spread=22, orbit=(0.5, 540)),
            sprite(tex("orb"), (0.5, 0.8), [[0, 0.1], [0.4, 0.22], [1, 0]], FILM, count=12,
                   shape=sphere(1.4, True), speed=(0.5, 1.2), direction="outward", glow_power=2.0),
            bubbles(10, (0.8, 2.0), size=0.12, life=(0.6, 1.0), direction="random", spread=0, film=520),
        ], "pulse": {"aberration": 0.25, "vignette": 0.2, "radius": 6, "duration": 0.5},
            "fov": {"amount": -4, "radius": 4, "duration": 0.5}},
        "prepare_orbit": {"emitters": [
            with_pop(sprite("bubble", (1.6, 2.0), [[0, 0.06], [0.2, 0.18], [1, 0.15]], "#BFF4FF", count=10,
                            kind="bubble", orbit=(1.8, 70), speed=(0.4, 0.7), direction=[0, 1, 0], spread=5,
                            drag=0.5, film=520)),
            sprite(tex("orb"), 2.0, [[0, 0.1], [0.3, 0.2], [1, 0.12]], FILM, count=8, orbit=(2.4, -50),
                   speed=(0.3, 0.6), direction=[0, 1, 0], spread=5, alpha=swell(0.9), glow_power=1.8),
        ]},
        "prepare_glyphs": {"emitters": [
            sprite(tex("sigil"), (1.0, 1.4), [[0, 0], [0.25, 0.45], [0.8, 0.45], [1, 0]],
                   [[0, "#FFFFFF"], [0.3, CYAN], [1, VIOLET]], count=5, shape=ring_shape(2.6), speed=(0.15, 0.35),
                   direction=[0, 1, 0], spin=(-60, 60), glow_power=2.2),
            sprite(tex("sigil_b"), (1.0, 1.4), [[0, 0], [0.25, 0.4], [0.8, 0.4], [1, 0]],
                   [[0, "#FFFFFF"], [0.3, PINK], [1, GOLD]], count=3, shape=ring_shape(1.6), speed=(0.15, 0.35),
                   direction=[0, 1, 0], spin=(-60, 60), glow_power=2.2),
        ]},
        "prepare_gather": {"emitters": [
            inward(tex("orb"), 0, 7.0, 0.7, 0.14, FILM, rate=40, duration=0.25),
            inward("spark", 0, 5.0, 0.5, 0.09, WHITE_HOT, rate=50, duration=0.25),
            inward_streaks(3, 6.0, 0.6, FILM, width=0.06, length=10),
        ]},
        "prepare_pulse": {"emitters": [
            sprite("soft", 0.6, [[0, 1.0], [0.3, 3.2], [1, 3.8]], CYAN, alpha=[[0, 0.55], [1, 0]], glow_power=2.0),
            sprite("ring", 0.6, [[0, 0.5], [1, 5.0]], FILM, alpha=[[0, 0.8], [1, 0]], glow_power=1.8),
        ], "distortions": [distortion("ring_wave", [[0, 0.5], [1, 4.0]], [[0, 0.12], [1, 0]], 0.6, width=0.6)]},
    }


def _apocalypse_mark() -> dict[str, Effect]:
    reticle_life = 1.5
    rise_share = 0.3
    hover_height = 3.0
    return {
        "mark_beacon": {"emitters": [
            sprite(tex("orb"), (1.2, 1.6), [[0, 0.3], [1, 0.12]], FILM, rate=24, duration=0.5, speed=(10.0, 14.0),
                   direction=[0, 1, 0], spread=1.5, glow_power=2.4),
            sprite("spark", (1.0, 1.4), [[0, 0.12], [1, 0]], WHITE_HOT, rate=30, duration=0.5, speed=(8.0, 12.0),
                   direction=[0, 1, 0], spread=2.5, glow_power=2.4),
            sprite("soft", 0.55, [[0, 2.4], [1, 3.2]], CYAN, alpha=[[0, 0.4], [1, 0]], glow_power=2.0),
        ]},
        "mark_ring": {"emitters": [
            sprite(tex("sigil"), (1.2, 1.8), [[0, 0], [0.2, 0.8], [0.8, 0.8], [1, 0]], FILM_HOT, count=14,
                   shape=ring_shape(14.0), speed=(0.6, 1.2), direction=[0, 1, 0], spin=(-45, 45), glow_power=2.2),
            sprite("spark", (0.6, 1.0), [[0, 0.12], [1, 0]], FILM, count=24, shape=ring_shape(14.0),
                   speed=(1.5, 3.0), direction=[0, 1, 0], spread=10, glow_power=2.2),
        ]},
        "mark_reticle": {"emitters": [
            sprite(tex("mark"), reticle_life, [[0, 2.0], [rise_share, 4.2], [1, 4.2]], FILM_HOT,
                   speed=(hover_height / (reticle_life * rise_share),) * 2, direction=[0, 1, 0],
                   speed_over_life=[[0, 1], [rise_share, 1], [rise_share + 0.02, 0], [1, 0]],
                   alpha=[[0, 0], [rise_share, 0.9], [0.8, 0.9], [1, 0]], spin=(60, 60), glow_power=2.2),
            sprite(tex("ripple"), reticle_life, [[0, 1.0], [rise_share, 2.6], [1, 3.4]], CYAN,
                   speed=(hover_height / (reticle_life * rise_share),) * 2, direction=[0, 1, 0],
                   speed_over_life=[[0, 1], [rise_share, 1], [rise_share + 0.02, 0], [1, 0]],
                   alpha=[[0, 0], [rise_share, 0.7], [1, 0]], glow_power=1.8),
        ]},
    }


def _apocalypse_sky() -> dict[str, Effect]:
    meteor = 8.0
    return {
        "form_streams": {"emitters": [
            inward_streaks(6, 26.0, 0.9, FILM, width=0.35, length=16),
            inward(tex("orb"), 14, 22.0, 0.9, 0.5, FILM),
            sprite("bubble", 0.9, [[0, 0.2], [0.6, 0.5], [1, 0.2]], "#BFF4FF", count=8, kind="bubble",
                   speed=(18.0 / 0.9 * 0.9, 18.0 / 0.9), direction="outward", speed_over_life=INWARD,
                   shape=sphere(18.0, True), film=520),
        ]},
        "form_sparks": {"emitters": [
            sprite(tex("crack"), 0.18, [[0, 1.5], [1, 2.5]], [[0, "#FFFFFF"], [1, PINK]], count=4,
                   shape=sphere(meteor, True), alpha=[[0, 1], [1, 0]], glow_power=3.0, spin=(-30, 30)),
            sprite("spark", (0.3, 0.6), [[0, 0.25], [1, 0]], FILM, count=30, shape=sphere(meteor + 0.2, True),
                   speed=(1.0, 3.0), direction="outward", glow_power=2.4),
            sprite(tex("arc"), 0.15, [[0, 2.0], [1, 2.6]], [[0, "#FFFFFF"], [1, SKY]], count=2,
                   shape=sphere(meteor, True), alpha=[[0, 1], [1, 0]], glow_power=3.0, spin=(-90, 90)),
        ]},
        "form_complete": {"emitters": [
            sprite("bubble", 0.6, [[0, 14.0], [1, 19.0]], FOAM_WHITE, kind="shell", alpha=[[0, 0.4], [1, 0]],
                   film=520),
        ] + [
            sprite("ring", 0.6, [[0, 4.0], [1, 20.0 + 4.0 * index]], FILM, alpha=[[0, 0.9], [1, 0]],
                   delay=0.08 * index, glow_power=2.0) for index in range(3)
        ] + [
            with_pop(sprite("bubble", (1.0, 1.6), [[0, 0.2], [0.3, 0.5], [1, 0.4]], "#BFF4FF", count=30,
                            kind="bubble", shape=sphere(meteor, True), speed=(2.0, 5.0), direction="outward",
                            drag=1.5, film=520)),
        ], "flash": bloom_flash("#FFFFFF", SKY, LILAC, 6.0, 16.0, 0.5, 3.2),
            "distortions": [distortion("ring_wave", [[0, meteor], [1, 24.0]], [[0, 0.3], [1, 0]], 0.6, width=2.0)],
            "shake": {"strength": 0.25, "radius": 64, "duration": 0.5}},
        "meteor_shed": {"emitters": [
            with_pop(sprite("bubble", (0.8, 1.4), [[0, 0.15], [0.3, 0.45], [1, 0.35]], "#BFF4FF", count=3,
                            kind="bubble", shape=sphere(meteor, True), speed=(0.5, 2.0), direction="outward",
                            drag=0.8, gravity=-0.2, film=520)),
            droplet_spray(2, (1.0, 3.0), LIQUID, size=0.2, life=(0.8, 1.2), direction="outward", spread=20,
                          gravity=6.0, shape=sphere(meteor, True)),
            sprite("spark", (0.4, 0.7), [[0, 0.2], [1, 0]], FILM, shape=sphere(meteor, True), speed=(0.5, 1.5),
                   direction="outward", glow_power=2.4),
        ]},
        "meteor_wake": {"emitters": [
            foam_clouds(2, [[0, "#FFFFFF"], [1, "#DCEFFF"]], size=5.0, life=(1.2, 1.8), speed=(0.5, 1.5),
                        direction="random", shape=sphere(5.0), gravity=0.0, alpha=0.5),
            sprite("bubble", (1.0, 1.5), [[0, 0.2], [0.3, 0.6], [1, 0.5]], "#BFF4FF", count=2, kind="bubble",
                   shape=sphere(4.0), speed=(0.2, 0.8), direction="random", film=520),
            sprite("soft", 0.8, [[0, 4.0], [1, 7.0]], CYAN, alpha=[[0, 0.25], [1, 0]], glow_power=1.6),
        ]},
        "fall_launch": {"emitters": [
            sprite(vtex("shock"), 0.6, [[0, 8.0], [1, 22.0]], FILM, alpha=[[0, 0.9], [1, 0]], glow_power=2.2),
            sprite(tex("ripple"), 0.5, [[0, 6.0], [1, 18.0]], SKY, alpha=[[0, 0.8], [1, 0]], delay=0.12,
                   glow_power=1.8),
            sprite("spark", (0.4, 0.8), [[0, 0.3], [1, 0]], FILM, count=40, shape=sphere(meteor, True),
                   speed=(6.0, 12.0), direction="outward", drag=2.0, glow_power=2.4),
            streak(10, (14.0, 20.0), FILM, life=0.7, width=0.25, length=14, direction="aim",
                   speed_over_life=BACKWARD, shape=sphere(meteor + 1.0, True)),
        ], "distortions": [distortion("ring_wave", [[0, meteor], [1, 26.0]], [[0, 0.3], [1, 0]], 0.6, width=2.0)]},
    }


def _apocalypse_approach() -> dict[str, Effect]:
    return {
        "approach_glow": {"emitters": [
            sprite("soft", 0.8, [[0, 2.0], [1, 4.0]], [[0, CYAN], [1, PINK]], count=10, shape=area(7.0),
                   alpha=swell(0.35, 0.3, 0.7), glow_power=1.8),
            sprite("spark", (0.5, 0.8), [[0, 0.12], [1, 0]], FILM, rate=60, duration=APPROACH_SECONDS,
                   shape=area(12.0), speed=(1.0, 3.0), direction="outward", glow_power=2.2),
            sprite(vtex("smoke"), (0.8, 1.2), [[0, 0.5], [1, 1.2]], DUST, count=12, material="translucent",
                   shape=area(10.0, 25.0), speed=(0.5, 1.5), direction="outward", alpha=[[0, 0.45], [1, 0]]),
        ]},
        "approach_prewave": {"emitters": [
            sprite(tex("ripple"), 0.4, [[0, 1.0], [1, 10.0]], SKY, alpha=[[0, 0.8], [1, 0]], glow_power=1.8),
            sprite(vtex("shock"), 0.4, [[0, 1.0], [1, 12.0]], FILM, alpha=[[0, 0.6], [1, 0]], glow_power=2.0),
        ], "distortions": [distortion("ring_wave", [[0, 1.0], [1, 12.0]], [[0, 0.15], [1, 0]], 0.4, width=1.0)],
            "shake": {"strength": 0.12, "radius": 32, "duration": 0.3}},
        "approach_hop": {"emitters": [
            with_pop(sprite("bubble", (0.8, 1.2), [[0, 0.05], [0.2, 0.14], [1, 0.12]], "#BFF4FF", count=20,
                            kind="bubble", shape=area(9.0, 30.0), speed=(3.0, 6.0), direction="outward",
                            gravity=9.0, collide=True, bounce=0.6, film=520)),
        ]},
    }


def _apocalypse_impact() -> dict[str, Effect]:
    radius = 14.0
    meteor = 8.0
    return {
        "impact_flash": {"emitters": [
            sprite(vtex("flare"), 0.4, [[0, 4.0], [0.25, 16.0], [1, 10.0]], WHITE_HOT, alpha=[[0, 1], [1, 0]],
                   glow_power=4.0),
            sprite("soft", 0.7, [[0, 6.0], [1, 24.0]], [[0, "#FFFFFF"], [0.3, SKY], [1, LILAC]],
                   alpha=[[0, 0.9], [1, 0]], glow_power=3.5),
            sprite(tex("crack"), 0.22, [[0, 3.0], [1, 5.0]], [[0, "#FFFFFF"], [1, PINK]], count=10,
                   shape=sphere(meteor - 1.0, True), alpha=[[0, 1], [1, 0]], glow_power=3.4, spin=(-20, 20)),
        ], "flash": bloom_flash("#FFFFFF", SKY, LILAC, 6.0, 26.0, 0.6, 4.0),
            "distortions": [distortion("sphere", [[0, 4.0], [1, radius]], [[0, 0.35], [1, 0]], 0.5, noise=0.6)],
            "shake": {"strength": 0.85, "radius": 56, "duration": 1.4},
            "pulse": {"aberration": 0.55, "vignette": 0.3, "radius": 56, "duration": 0.9},
            "fov": {"amount": -7, "radius": 40, "duration": 0.6}},
        "impact_rupture": {"emitters": [
            sprite(tex("film_shard"), (1.4, 2.2), [[0, 3.0], [1, 1.6]], FILM, count=14,
                   shape=sphere(meteor - 1.0, True), speed=(10.0, 18.0), direction="outward", spread=20,
                   gravity=10.0, drag=0.8, spin=(-240, 240), collide=True, bounce=0.3, alpha=fade(1.0, hold=0.75),
                   glow_power=2.0),
            sprite(tex("film_shard"), (1.0, 1.8), [[0, 1.2], [1, 0.6]], FILM_HOT, count=30,
                   shape=sphere(meteor - 1.0, True), speed=(12.0, 22.0), direction="outward", spread=25,
                   gravity=10.0, drag=0.8, spin=(-480, 480), collide=True, bounce=0.3, alpha=fade(1.0, hold=0.75),
                   glow_power=2.0),
            sprite("bubble", 0.3, [[0, 16.0], [1, 22.0]], FOAM_WHITE, kind="shell", alpha=[[0, 0.5], [1, 0]],
                   film=560),
        ]},
        "impact_wave": {"emitters": [
            sprite("bubble", (0.9, 1.4), [[0, 0.2], [0.2, 0.5], [1, 0.4]], "#BFF4FF", count=70, kind="bubble",
                   shape=ring_shape(3.0), speed=(18.0, 26.0), direction="outward", drag=1.6, film=520),
            sprite(tex("orb"), (0.8, 1.2), [[0, 0.35], [1, 0.1]], FILM, count=60, shape=ring_shape(2.0),
                   speed=(22.0, 30.0), direction="outward", drag=1.4, glow_power=2.4),
            sprite(vtex("shock"), 0.9, [[0, 2.0], [1, 34.0]], FILM, alpha=[[0, 1], [1, 0]], glow_power=2.4),
        ], "distortions": [distortion("ring_wave", [[0, 2.0], [1, 30.0]], [[0, 0.45], [1, 0]], 0.9, width=2.0)]},
        "impact_rings": {"emitters": [
            sprite("ring", 0.7, [[0, 1.0], [1, 30.0 - 6.0 * index]], [SKY, PINK, GOLD][index],
                   alpha=[[0, 0.9], [1, 0]], delay=0.15 * index, glow_power=2.0) for index in range(3)
        ] + [
            sprite(tex("ripple"), 0.8, [[0, 2.0], [1, 26.0]], TEAL, alpha=[[0, 0.7], [1, 0]], delay=0.1,
                   glow_power=1.8),
        ]},
        "impact_ground": {"emitters": [
            sprite(vtex("shard"), (1.2, 2.0), [[0, 0.35], [1, 0.25]], [[0, STONE], [1, "#6A625A"]], count=40,
                   material="translucent", speed=(8.0, 16.0), direction=[0, 1, 0], spread=55, gravity=18.0,
                   collide=True, bounce=0.35, spin=(-360, 360), shape=area(4.0), alpha=fade(1.0)),
            sprite(vtex("smoke"), (1.2, 2.0), [[0, 1.5], [1, 4.0]], DUST, count=20, material="translucent",
                   shape=ring_shape(4.0), speed=(6.0, 10.0), direction="outward", drag=2.0,
                   alpha=[[0, 0.6], [1, 0]], spin=(-40, 40)),
        ]},
        "impact_geysers": {"emitters": [
            streak(14, (14.0, 22.0), LIQUID, life=(1.4, 1.9), width=0.4, length=24, direction="outward",
                   gravity=14.0, shape=area(3.0, 40.0)),
            droplet_spray(50, (8.0, 16.0), LIQUID, size=0.18, life=(1.2, 1.8), direction=[0, 1, 0], spread=50,
                          gravity=12.0, shape=area(3.0)),
        ]},
        "impact_bubbles": {"emitters": [
            bubbles(60, (4.0, 12.0), size=0.45, life=(2.0, 3.5), direction="random", spread=0, drag=1.8,
                    gravity=-0.8, film=520),
            sprite("bubble", (2.5, 3.5), [[0, 0.4], [0.2, 1.2], [1, 1.0]], "#BFF4FF", count=10, kind="bubble",
                   speed=(2.0, 5.0), direction="random", drag=1.2, gravity=-0.4, film=560),
        ]},
        "impact_foam": {"emitters": [
            foam_clouds(28, [[0, "#FFFFFF"], [1, FOAM_SHADE]], size=6.0, life=(3.0, 4.5), speed=(2.0, 6.0),
                        shape=sphere(5.0), drag=1.2, gravity=-0.15, alpha=0.9),
            sprite(vtex("foam"), (2.0, 3.0), [[0, 0.3], [1, 0.5]], [[0, "#FFFFFF"], [1, FOAM_SHADE]], count=40,
                   material="translucent", shape=sphere(6.0), speed=(1.0, 4.0), direction=[0, 1, 0], spread=60,
                   gravity=-0.3, drag=1.0, alpha=fade(0.9), spin=(-60, 60)),
        ]},
        "impact_rain": {"emitters": [
            droplet_spray(60, (8.0, 14.0), LIQUID, size=0.16, life=(1.4, 2.0), direction="outward", spread=0,
                          gravity=14.0, shape=area(12.0, 25.0)),
            sprite(vtex("foam"), (2.5, 3.5), [[0, 0.3], [1, 0.4]], [[0, "#FFFFFF"], [1, FOAM_SHADE]], count=30,
                   material="translucent", shape=sphere(10.0), speed=(0.2, 0.6), direction="random", gravity=0.6,
                   drag=1.0, alpha=fade(0.85), spin=(-40, 40)),
        ]},
    }


def _apocalypse_after() -> dict[str, Effect]:
    return {
        "settle_foam": {"emitters": [
            foam_clouds(12, [[0, "#FFFFFF"], [1, FOAM_SHADE]], size=2.4, life=(3.0, 4.0), speed=(0.2, 0.5),
                        shape=area(10.0, 30.0), gravity=0.2, alpha=0.6),
            sprite(vtex("foam"), (2.5, 3.5), [[0, 0.25], [1, 0.35]], FOAM_WHITE, count=30, material="translucent",
                   shape=sphere(8.0), speed=(0.1, 0.4), direction="random", gravity=0.5, drag=1.5, alpha=fade(0.8),
                   spin=(-30, 30)),
        ]},
        "settle_bubbles": {"emitters": [
            with_pop(sprite("bubble", (2.0, 3.0), [[0, 0.06], [0.3, 0.2], [1, 0.16]], "#BFF4FF", kind="bubble",
                            rate=14, duration=3.0, shape=area(10.0, 15.0), speed=(0.4, 1.0), direction="outward",
                            gravity=-0.4, drag=0.8, film=520)),
            sprite("spark", (0.4, 0.8), [[0, 0.1], [1, 0]], FILM, rate=10, duration=3.0, shape=area(10.0),
                   speed=(0.2, 0.6), direction="outward", glow_power=2.2),
        ]},
        "end_glow": {"emitters": [
            sprite("soft", 1.5, [[0, 5.0], [1, 6.0]], CYAN, alpha=[[0, 0.4], [1, 0]], glow_power=1.8),
            sprite(tex("orb"), (1.2, 1.8), [[0, 0.2], [1, 0]], FILM, count=12, shape=area(5.0, 20.0),
                   speed=(0.5, 1.2), direction="outward", glow_power=2.0),
        ]},
    }


def apocalypse_effects() -> dict[str, Effect]:
    """Bubble Apocalypse's own effects by name under ``fx/ultimate``."""
    effects: dict[str, Effect] = {}
    for part in (_apocalypse_prepare, _apocalypse_mark, _apocalypse_sky, _apocalypse_approach, _apocalypse_impact,
                 _apocalypse_after):
        for name, effect in part().items():
            effects[f"apocalypse/{name}"] = effect
    return effects


# ===============================================================================================================
# Abyssal Singularity (fx/ultimate/singularity)
# ===============================================================================================================

def _singularity_rise() -> dict[str, Effect]:
    return {
        "cast": {"emitters": [
            ahead(tex("void"), 1, 1.3, 0.5, [[0, 0.3], [0.45, 0.8], [1, 0.5]], VOID, spread=0, alpha=0.8,
                  material="translucent", spin=(-180, -180)),
            ahead("ring", 1, 1.3, 0.5, [[0, 1.2], [0.45, 0.9], [1, 0.3]], ABYSS_TEAL, spread=0, alpha=0.8),
            ahead("spark", 14, 1.3, 0.5, [[0, 0.03], [0.5, 0.08], [1, 0]], ABYSS_FILM, spread=24,
                  orbit=(0.45, -600)),
        ], "pulse": {"aberration": 0.3, "vignette": 0.25, "radius": 6, "duration": 0.5}},
        "seed_core": {"emitters": [
            sprite(tex("void"), 0.45, [[0, 0.2], [0.5, 1.4], [1, 1.2]], VOID, material="translucent",
                   alpha=[[0, 0.9], [1, 0.4]], spin=(-200, -200)),
            sprite("ring", 0.4, [[0, 3.0], [1, 0.4]], ABYSS_TEAL, alpha=swell(0.9, 0.3, 0.8), glow_power=2.0),
            sprite(vtex("runering"), 0.45, [[0, 2.2], [1, 1.4]], ABYSS_PINK, alpha=swell(0.8), spin=(300, 300),
                   glow_power=2.0),
            sprite(tex("crack"), 0.2, [[0, 0.6], [1, 1.0]], RAINBOW, count=3, shape=sphere(0.8, True),
                   alpha=[[0, 1], [1, 0]], glow_power=3.0),
            inward(tex("orb"), 0, 4.5, 0.45, 0.12, ABYSS_FILM, rate=40, duration=0.4),
        ], "distortions": [distortion("sphere", [[0, 0.5], [1, 1.6]], [[0, 0.25], [1, 0.1]], 0.45, noise=0.3)]},
        "seed_spiral": {"emitters": [
            sprite("bubble", 1.0, [[0, 0.05], [0.3, 0.15], [1, 0.1]], "#B48CFF", count=8, kind="bubble",
                   orbit=(1.4, 240), speed=(0.6, 1.0), direction=[0, 1, 0], film=640),
            sprite(tex("spiral"), 0.5, [[0, 1.5], [1, 2.6]], ABYSS_PURPLE, alpha=swell(0.6), spin=(-400, -400),
                   glow_power=2.0),
        ]},
        "grow_surface": {"emitters": [
            sprite(tex("void"), 0.6, [[0, 2.5], [1, 4.0]], VOID, count=6, material="translucent",
                   shape=sphere(4.5), alpha=swell(0.7, 0.3, 0.7), spin=(-90, 90)),
            sprite(tex("arc"), 0.15, [[0, 1.6], [1, 2.4]], [[0, "#FFFFFF"], [0.5, ABYSS_TEAL], [1, ABYSS_PINK]],
                   count=4, shape=sphere(6.0, True), alpha=[[0, 1], [1, 0]], spin=(-90, 90), glow_power=3.0),
            sprite("spark", (0.3, 0.6), [[0, 0.16], [1, 0]], ABYSS_FILM, count=20, shape=sphere(6.0, True),
                   speed=(1.0, 3.0), direction="outward", glow_power=2.4),
            sprite(tex("crack"), 0.25, [[0, 2.0], [1, 2.4]], RAINBOW, count=3, shape=sphere(6.0, True),
                   alpha=[[0, 1], [1, 0]], glow_power=3.0),
        ], "distortions": [distortion("sphere", [[0, 3.0], [1, 6.0]], [[0, 0.2], [1, 0.12]], 0.6, noise=0.4)]},
        "grow_spiral": {"emitters": [
            sprite("bubble", (1.0, 1.4), [[0, 0.1], [0.3, 0.3], [1, 0.2]], "#B48CFF", count=10, kind="bubble",
                   orbit=(7.0, 150), speed=(0.5, 1.2), direction="random", film=640),
            sprite(tex("orb"), (1.0, 1.4), [[0, 0.2], [1, 0.1]], ABYSS_FILM, count=10, orbit=(8.0, -110),
                   speed=(0.3, 0.8), direction="random", alpha=swell(1.0), glow_power=2.2),
            sprite(vtex("runering"), 0.5, [[0, 9.0], [1, 10.0]], ABYSS_TEAL, alpha=swell(0.5), spin=(120, 120),
                   glow_power=1.8),
        ]},
    }


def _singularity_pull() -> dict[str, Effect]:
    pull = 18.0
    return {
        "pull_inflow": {"emitters": [
            inward(tex("orb"), 0, pull, 1.1, 0.25, ABYSS_FILM, rate=50, duration=0.5),
            inward("spark", 0, 14.0, 0.9, 0.12, ABYSS_TEAL, rate=40, duration=0.5),
            sprite(vtex("shard"), 1.0, [[0, 0.3], [1, 0.1]], [[0, STONE], [1, "#4A3A5A"]], material="translucent",
                   rate=10, duration=0.5, speed=(16.0 / 1.0 * 0.85, 16.0 / 1.0 * 0.95), direction="outward",
                   speed_over_life=INWARD, shape=sphere(16.0, True), spin=(-360, 360)),
            inward_streaks(5, 16.0, 0.9, [[0, ABYSS_TEAL], [1, ABYSS_PINK]], width=0.15, length=14),
        ]},
        "pull_flashes": {"emitters": [
            sprite(vtex("flare"), 0.15, [[0, 0.5], [0.4, 2.2], [1, 1.0]], [[0, "#FFFFFF"], [1, ABYSS_PINK]], count=3,
                   shape=sphere(10.0, True), alpha=[[0, 1], [1, 0]], glow_power=3.0),
            sprite("spark", (0.3, 0.5), [[0, 0.12], [1, 0]], ABYSS_FILM, count=12, shape=sphere(10.0, True),
                   speed=(2.0, 5.0), direction="random", glow_power=2.4),
        ]},
        "pull_lens": {"emitters": [
            sprite(tex("void"), 0.5, [[0, 2.5], [1, 2.0]], VOID, count=4, material="translucent", orbit=(6.0, 200),
                   alpha=swell(0.6), spin=(-120, -120)),
        ], "distortions": [distortion("sphere", 7.0, [[0, 0.1], [0.5, 0.25], [1, 0.1]], 0.5, noise=0.4)]},
        "collapse_rings": {"emitters": [
            sprite("ring", 0.45 - 0.08 * index, [[0, 12.0 - 2.0 * index], [1, 0.2]],
                   [ABYSS_TEAL, ABYSS_PINK, "#B48CFF", "#FFFFFF"][index], alpha=swell(0.9, 0.15, 0.85),
                   delay=0.08 * index, glow_power=2.2) for index in range(4)
        ] + [
            sprite(vtex("runering"), 0.5, [[0, 10.0], [1, 0.3]], ABYSS_TEAL, alpha=swell(0.8, 0.1, 0.85),
                   spin=(900, 900), glow_power=2.0),
        ]},
        "collapse_implode": {"emitters": [
            inward(tex("orb"), 40, 12.0, 0.35, 0.3, ABYSS_FILM),
            inward_streaks(10, 12.0, 0.35, [[0, ABYSS_TEAL], [1, "#FFFFFF"]], width=0.2, length=10),
            sprite(tex("void"), 0.5, [[0, 6.0], [1, 0.3]], VOID, material="translucent", alpha=[[0, 0.8], [1, 1]],
                   spin=(-360, -360)),
        ], "distortions": [distortion("sphere", [[0, 8.0], [1, 0.5]], [[0, 0.2], [1, 0.45]], 0.5, noise=0.3)],
            "fov": {"amount": -9, "radius": 24, "duration": 0.6},
            "pulse": {"aberration": 0.4, "vignette": 0.35, "radius": 24, "duration": 0.6},
            "shake": {"strength": 0.3, "radius": 24, "duration": 0.4}},
    }


def _singularity_eruption() -> dict[str, Effect]:
    radius = 12.0
    return {
        "eruption_flash": {"emitters": [
            sprite(vtex("flare"), 0.4, [[0, 3.0], [0.25, 14.0], [1, 9.0]], WHITE_HOT, alpha=[[0, 1], [1, 0]],
                   glow_power=4.0),
            sprite("soft", 0.7, [[0, 5.0], [1, 20.0]], [[0, "#FFFFFF"], [0.3, "#B48CFF"], [1, ABYSS_TEAL]],
                   alpha=[[0, 0.9], [1, 0]], glow_power=3.5),
        ], "flash": bloom_flash("#FFFFFF", "#B48CFF", ABYSS_TEAL, 6.0, 24.0, 0.6, 4.0),
            "distortions": [distortion("sphere", [[0, 3.0], [1, radius + 4.0]], [[0, 0.4], [1, 0]], 0.5, noise=0.5)],
            "shake": {"strength": 0.8, "radius": 48, "duration": 1.2},
            "pulse": {"aberration": 0.6, "vignette": 0.3, "radius": 48, "duration": 0.8},
            "fov": {"amount": 6, "radius": 32, "duration": 0.6}},
        "eruption_wave": {"emitters": [
            sprite("bubble", 0.8, [[0, 2.0], [1, radius * 2.2]], ABYSS_LIGHT, kind="shell",
                   alpha=[[0, 0.55], [1, 0]], film=640),
        ] + [
            sprite(vtex("shock"), 0.8, [[0, 1.0], [1, 28.0 - 4.0 * index]], colour, alpha=[[0, 1], [1, 0]],
                   delay=0.1 * index, glow_power=2.4)
            for index, colour in enumerate((ABYSS_TEAL, ABYSS_PINK, ABYSS_PURPLE))
        ] + [
            sprite("bubble", (0.9, 1.4), [[0, 0.15], [0.2, 0.4], [1, 0.3]], "#B48CFF", count=60, kind="bubble",
                   speed=(14.0, 24.0), direction="random", drag=1.5, film=640),
        ], "distortions": [distortion("ring_wave", [[0, 1.0], [1, 26.0]], [[0, 0.45], [1, 0]], 0.8, width=2.0)]},
        "eruption_rifts": {"emitters": [
            sprite(tex("crack"), (0.5, 0.8), [[0, 3.0], [1, 5.0]], RAINBOW, count=12, shape=sphere(5.0, True),
                   alpha=[[0, 1], [1, 0]], glow_power=3.4),
            sprite(tex("arc"), 0.2, [[0, 2.6], [1, 3.2]], [[0, ABYSS_TEAL], [1, ABYSS_PINK]], count=8,
                   shape=sphere(9.0, True), alpha=[[0, 1], [1, 0]], spin=(-120, 120), glow_power=3.0),
        ]},
        "eruption_fragments": {"emitters": [
            sprite(tex("film_shard"), (1.4, 2.2), [[0, 2.6], [1, 1.2]], ABYSS_FILM, count=30,
                   shape=sphere(5.0, True), speed=(12.0, 22.0), direction="outward", gravity=6.0, drag=0.8,
                   spin=(-360, 360), collide=True, bounce=0.3, alpha=fade(1.0, hold=0.75), glow_power=2.0),
            sprite(tex("film_shard"), (1.6, 2.4), [[0, 3.6], [1, 2.0]], [[0, "#B48CFF"], [1, "#3A1070"]], count=14,
                   material="translucent", shape=sphere(5.0, True), speed=(10.0, 16.0), direction="outward",
                   gravity=6.0, drag=0.8, spin=(-200, 200), collide=True, bounce=0.3, alpha=fade(0.9, hold=0.75)),
        ]},
        "eruption_streams": {"emitters": [
            streak(16, (16.0, 24.0), [[0, ABYSS_TEAL], [0.5, ABYSS_PINK], [1, ABYSS_PURPLE]], life=(0.8, 1.2),
                   width=0.3, length=20, direction="random", drag=1.2),
            sprite(tex("orb"), (0.8, 1.2), [[0, 0.3], [1, 0.1]], ABYSS_FILM, count=50, speed=(14.0, 22.0),
                   direction="random", drag=1.4, glow_power=2.4),
        ]},
        "eruption_foam": {"emitters": [
            foam_clouds(24, LAVENDER_FOAM, size=4.0, life=(2.0, 3.0), speed=(10.0, 14.0), shape=ring_shape(2.0),
                        drag=1.8, gravity=0.0),
            sprite(vtex("foam"), (1.5, 2.5), [[0, 0.3], [1, 0.45]], LAVENDER_FOAM, count=30,
                   material="translucent", speed=(4.0, 9.0), direction="random", drag=1.5, gravity=0.4,
                   alpha=fade(0.85), spin=(-60, 60)),
        ]},
    }


def _singularity_after() -> dict[str, Effect]:
    rim = 12.0
    return {
        "residue_glow": {"emitters": [
            sprite("soft", 1.0, [[0, 5.0], [1, 6.5]], ABYSS_PURPLE, alpha=swell(0.45, 0.3, 0.6), glow_power=2.0),
            sprite(tex("void"), 1.0, [[0, 2.6], [1, 3.0]], VOID, material="translucent", alpha=swell(0.4, 0.3, 0.6),
                   spin=(-60, -60)),
            sprite(tex("orb"), (1.0, 1.4), [[0, 0.16], [1, 0]], ABYSS_FILM, count=6, shape=sphere(1.5),
                   speed=(0.4, 0.9), direction=[0, 1, 0], spread=30, glow_power=2.0),
        ]},
        "residue_orbit": {"emitters": [
            sprite("bubble", (2.0, 2.6), [[0, 0.08], [0.2, 0.25], [1, 0.2]], "#B48CFF", count=8, kind="bubble",
                   orbit=(4.0, 40), speed=(0.1, 0.3), direction=[0, 1, 0], film=640),
            sprite(tex("orb"), (2.0, 2.6), [[0, 0.15], [1, 0.08]], ABYSS_TEAL, count=8, orbit=(6.0, -30),
                   speed=(0.1, 0.2), direction="random", alpha=swell(0.9), glow_power=2.0),
        ]},
        "residue_edge": {"emitters": [
            sprite(vtex("star"), 0.25, [[0, 0], [0.4, 0.8], [1, 0]], [[0, ABYSS_PINK], [1, ABYSS_TEAL]], count=4,
                   shape=ring_shape(rim), glow_power=3.0),
            sprite("spark", (0.4, 0.7), [[0, 0.1], [1, 0]], ABYSS_FILM, count=10, shape=ring_shape(rim),
                   speed=(1.0, 2.0), direction=[0, 1, 0], spread=20, glow_power=2.2),
            foam_clouds(6, LAVENDER_FOAM, size=1.8, life=(2.0, 3.0), speed=(0.1, 0.3), shape=ring_shape(rim - 2.0),
                        gravity=0.3, alpha=0.6),
        ]},
        "end_glow": {"emitters": [
            sprite("soft", 1.5, [[0, 4.0], [1, 5.0]], ABYSS_PURPLE, alpha=[[0, 0.35], [1, 0]], glow_power=1.8),
            sprite(tex("orb"), (1.2, 1.8), [[0, 0.16], [1, 0]], ABYSS_FILM, count=10, shape=area(4.0, 20.0),
                   speed=(0.4, 1.0), direction="outward", glow_power=2.0),
        ]},
        "inflow": {"emitters": [
            streak(1, (10.0, 12.0), [[0, ABYSS_TEAL], [1, ABYSS_PINK]], life=0.8, width=0.12, length=10,
                   direction="aim", speed_over_life=[[0, 0.5], [1, 1.5]]),
            sprite(tex("orb"), 0.8, [[0, 0.12], [0.5, 0.22], [1, 0.1]], ABYSS_FILM, speed=(10.0, 12.0),
                   direction="aim", speed_over_life=[[0, 0.5], [1, 1.5]], glow_power=2.4),
        ]},
        "ground_line": {"emitters": [
            streak(1, (14.0, 14.0), [[0, "#FFFFFF"], [0.4, ABYSS_TEAL], [1, ABYSS_PURPLE]], life=0.5, width=0.2,
                   length=14, direction="aim", glow_power=2.4),
            sprite("spark", (0.3, 0.5), [[0, 0.1], [1, 0]], ABYSS_FILM, count=4, speed=(10.0, 14.0),
                   direction="aim", spread=6, glow_power=2.4),
            sprite(tex("orb"), 0.4, [[0, 0.3], [1, 0]], ABYSS_TEAL, count=2, glow_power=2.4),
        ]},
    }


def singularity_effects() -> dict[str, Effect]:
    """Abyssal Singularity's own effects by name under ``fx/ultimate``."""
    effects: dict[str, Effect] = {}
    for part in (_singularity_rise, _singularity_pull, _singularity_eruption, _singularity_after):
        for name, effect in part().items():
            effects[f"singularity/{name}"] = effect
    return effects


def all_effects() -> dict[str, Effect]:
    """Every effect this generator writes, by name under ``fx/ultimate``."""
    effects = apocalypse_effects()
    effects.update(singularity_effects())
    effects.update(cascade_effects(APOCALYPSE_TONE, "cascade"))
    effects.update(cascade_effects(SINGULARITY_TONE, "singularity"))
    effects.update(flight_effects())
    effects.update(_expansion().expansion_effects())
    return effects


def _expansion():
    """The expansion's four abilities (``tools/ultimate_expansion_vfx.py``). Imported when needed: that module
    builds on this one's helpers."""
    import ultimate_expansion_vfx  # noqa: PLC0415 - it imports this module, so not at the top
    return ultimate_expansion_vfx


def code_spawned() -> dict[str, int]:
    """Every effect the client's code spawns itself, with the most particles each may make."""
    return {**CODE_SPAWNED, **_expansion().CODE_SPAWNED}


@functools.lru_cache(maxsize=1)
def effect_names() -> frozenset[str]:
    """The names of every effect this generator writes (built once; cues check theirs against it)."""
    return frozenset(all_effects())


CODE_SPAWNED = {
    "apocalypse/meteor_shed": 6, "apocalypse/meteor_wake": 5,
    "cascade/large_flight": 3, "cascade/large_flight_prism": 3, "cascade/large_flight_tide": 3,
    "cascade/small_flight": 2, "cascade/bloom_flight": 1,
    "singularity/inflow": 2, "singularity/ground_line": 7,
}
"""Effects ``UltimateVfx`` spawns along trajectories itself, with the most particles each may make (they are spawned
every few ticks for every flying bubble, so they must stay small)."""
BLOOM_MAX_EMITTERS = 4
"""The tier 3 pop plays for every one of the swarm: at most this many emitters."""
BLOOM_MAX_PARTICLES = 12


def particle_count(effect: Effect) -> float:
    """The most particles an effect makes at full density (bursts at their largest count, streams over their
    duration)."""
    total = 0.0
    for emitter in effect.get("emitters", []):
        if emitter.get("mode") == "stream":
            total += emitter["rate"] * emitter.get("duration", 0.0)
        else:
            count = emitter.get("count", 1)
            total += max(count) if isinstance(count, list) else count
    return total


# ===============================================================================================================
# Profiles (vfx/projectile/ultimate)
# ===============================================================================================================

def fxc(at: float, name: str, *, tint: str | None = None, repeat: tuple[float, int] | None = None,
        quality: str = "low", strength: float | None = None, scale: float | None = None) -> Cue:
    """A cue playing one of this generator's effects (``ultimate/<name>``)."""
    if name not in effect_names():
        raise VfxError(f"no ultimate effect {name}")
    return _cue(at, fx=f"{FX_FOLDER}/{name}", tint=tint, repeat=repeat, quality=quality, strength=strength,
                scale=scale)


def snd(at: float, name: str, *, volume: float = 1.0, pitch: float = 1.0, repeat: tuple[float, int] | None = None,
        quality: str = "low") -> Cue:
    """A cue playing one of the ultimate sounds (``ultimate.<name>``). The game plays nothing louder than volume 1;
    above it a sound only carries further (its reach in ``sounds.json`` times the volume), so volumes stay near 1
    and rising tension is written as volumes climbing towards it."""
    if name not in SOUND_CATALOGUE:
        raise VfxError(f"no ultimate sound {name}")
    return _cue(at, sound=f"{SOUND_PREFIX}.{name}", volume=volume, pitch=pitch, repeat=repeat, quality=quality)


def _cue(at: float, *, fx: str | None = None, sound: str | None = None, tint: str | None = None,
         repeat: tuple[float, int] | None = None, quality: str = "low", strength: float | None = None,
         scale: float | None = None, volume: float | None = None, pitch: float | None = None) -> Cue:
    result: Cue = {"at": ranger_vfx.r3(at)}
    if fx is not None:
        result["fx"] = fx
    if sound is not None:
        result["sound"] = sound
    if volume is not None:
        result["volume"] = ranger_vfx.r3(volume)
    if pitch is not None and ranger_vfx.r3(pitch) != 1:
        result["pitch"] = ranger_vfx.r3(pitch)
    if scale is not None and ranger_vfx.r3(scale) != 1:
        result["scale"] = ranger_vfx.r3(scale)
    if strength is not None:
        result["strength"] = ranger_vfx.r3(strength)
    if tint is not None:
        result["tint"] = tint
    if repeat is not None and repeat[1] > 1:
        result["repeat"] = {"every": ranger_vfx.r3(repeat[0]), "times": int(repeat[1])}
    if quality != "low":
        result["min_quality"] = quality
    return result


def spanning(seconds: float, every: float) -> tuple[float, int]:
    """A repeat that plays every ``every`` seconds for ``seconds`` (at least once)."""
    return every, max(1, int(round(seconds / every)))


def cascade_stages(group: str, pitch: float) -> dict[str, list[Cue]]:
    """The cascade's hit stages in one ability's colours and voice (``pitch`` lowers the singularity's)."""
    return {
        "shatter_hit": [
            fxc(0.0, f"{group}/shatter_hit"),
            snd(0.0, "shatter_explode", volume=1.0, pitch=pitch),
        ],
        "multiply_hit": [
            fxc(0.0, f"{group}/multiply_hit"),
            snd(0.0, "multiply_pop", volume=0.8, pitch=pitch),
        ],
        "bloom_hit": [
            fxc(0.0, f"{group}/bloom_hit"),
            snd(0.0, "bloom_pop", volume=0.35, pitch=pitch),
        ],
        "spill": [
            fxc(0.0, f"{group}/spill"),
            snd(0.0, "spill", volume=1.0, pitch=pitch),
        ],
    }


def bubble_apocalypse() -> Json:
    """Bubble Apocalypse - The Cascade of Doom, stage by stage."""
    stages = {
        "cast": [
            fxc(0.0, "apocalypse/cast"),
            snd(0.0, "cast", volume=1.0),
        ],
        "prepare": [
            snd(0.0, "world_hush", volume=0.9),
            snd(0.0, "power_rise", volume=0.9),
            snd(1.0, "energy_form", volume=0.6, pitch=0.8),
            fxc(0.0, "apocalypse/prepare_orbit", repeat=spanning(PREPARE_SECONDS, 0.5)),
            fxc(0.0, "apocalypse/prepare_glyphs", repeat=spanning(PREPARE_SECONDS, 0.4)),
            fxc(0.1, "apocalypse/prepare_gather", repeat=spanning(PREPARE_SECONDS - 0.2, 0.25),
                quality="medium"),
            fxc(0.9, "apocalypse/prepare_pulse", repeat=(0.9, 2), quality="high"),
        ],
        "mark": [
            fxc(0.0, "apocalypse/mark_reticle", repeat=spanning(MARK_SECONDS, 1.0)),
            fxc(0.0, "apocalypse/mark_beacon", repeat=spanning(MARK_SECONDS, 0.5), quality="medium"),
            fxc(0.2, "apocalypse/mark_ring", repeat=spanning(MARK_SECONDS - 0.4, 0.6), quality="high"),
        ],
        "form": [
            snd(0.0, "meteor_appear", volume=1.2),
            snd(0.0, "energy_form", volume=1.0, pitch=0.7),
            snd(0.8, "power_rise", volume=1.0, pitch=0.8),
            fxc(0.0, "apocalypse/form_streams", repeat=spanning(FORM_SECONDS, 0.25)),
            fxc(0.1, "apocalypse/form_sparks", repeat=spanning(FORM_SECONDS - 0.2, 0.3), quality="medium"),
            fxc(FORM_SECONDS - 0.1, "apocalypse/form_complete"),
        ],
        "fall": [
            snd(0.0, "meteor_whistle", volume=0.55),
            snd(0.0, "meteor_fall", volume=0.6),
            snd(FALL_SECONDS * 0.45, "meteor_fall", volume=0.85, pitch=1.1),
            snd(FALL_SECONDS * 0.6, "meteor_whistle", volume=0.8, pitch=1.25),
            snd(FALL_SECONDS * 0.85, "meteor_whistle", volume=1.0, pitch=1.5),
            fxc(0.0, "apocalypse/fall_launch"),
        ],
        "approach": [
            snd(0.0, "power_rise", volume=1.0, pitch=1.6),
            fxc(0.0, "apocalypse/approach_glow"),
            fxc(0.0, "apocalypse/approach_prewave", strength=0.6),
            fxc(0.3, "apocalypse/approach_prewave", strength=0.8, quality="medium"),
            fxc(0.55, "apocalypse/approach_prewave", strength=1.0),
            fxc(0.1, "apocalypse/approach_hop", repeat=(0.3, 2), quality="medium"),
        ],
        "impact": [
            snd(0.0, "main_explosion", volume=1.5),
            snd(0.02, "shell_rupture", volume=1.2),
            fxc(0.0, "apocalypse/impact_flash"),
            fxc(0.03, "apocalypse/impact_rupture"),
            fxc(0.05, "apocalypse/impact_wave"),
            fxc(0.05, "apocalypse/impact_ground", quality="medium"),
            fxc(0.1, "apocalypse/impact_rings", quality="medium"),
            fxc(0.1, "apocalypse/impact_geysers"),
            fxc(0.12, "apocalypse/impact_bubbles", quality="medium"),
            fxc(0.15, "apocalypse/impact_foam"),
            fxc(1.2, "apocalypse/impact_rain", quality="high"),
        ],
        "shatter_launch": [
            fxc(0.0, "cascade/shatter_launch"),
            snd(0.0, "shatter_launch", volume=1.0),
        ],
        "multiply_launch": [
            fxc(0.0, "cascade/multiply_launch"),
            snd(0.0, "multiply_launch", volume=0.8),
        ],
        "settle": [
            fxc(0.0, "apocalypse/settle_foam", repeat=spanning(SETTLE_SECONDS - 1.0, 1.0)),
            fxc(0.3, "apocalypse/settle_bubbles", repeat=(2.0, 2), quality="medium"),
            snd(0.0, "foam_settle", volume=1.0),
            snd(0.6, "fade", volume=1.0),
        ],
        "end": [
            fxc(0.0, "apocalypse/end_glow"),
        ],
    }
    for name, cues in cascade_stages("cascade", 1.0).items():
        stages.setdefault(name, []).extend(cues)
    return {"archetype": "ultimate", "palette": dict(APOCALYPSE_PALETTE), "stages": stages}


def abyssal_singularity() -> Json:
    """Abyssal Singularity - The World Devourer, stage by stage."""
    stages = {
        "cast": [
            fxc(0.0, "singularity/cast"),
            snd(0.0, "cast", volume=1.0, pitch=0.75),
        ],
        "seed": [
            snd(0.0, "singularity_seed", volume=1.0),
            fxc(0.0, "singularity/seed_core", repeat=spanning(SEED_SECONDS, 0.4)),
            fxc(0.1, "singularity/seed_spiral", repeat=spanning(SEED_SECONDS, 0.4), quality="medium"),
        ],
        "grow": [
            snd(0.0, "singularity_hum", volume=1.0),
            snd(0.2, "energy_form", volume=0.8, pitch=0.6),
            fxc(0.0, "singularity/grow_surface", repeat=spanning(GROW_SECONDS, 0.3)),
            fxc(0.1, "singularity/grow_spiral", repeat=spanning(GROW_SECONDS, 0.4), quality="medium"),
        ],
        "pull": [
            snd(0.0, "singularity_pull", volume=1.2),
            snd(0.0, "singularity_hum", volume=0.8, pitch=0.9, repeat=(1.25, 2)),
            fxc(0.0, "singularity/pull_inflow", repeat=spanning(PULL_SECONDS, 0.5)),
            fxc(0.15, "singularity/pull_flashes", repeat=spanning(PULL_SECONDS - 0.2, 0.35), quality="medium"),
            fxc(0.0, "singularity/pull_lens", repeat=spanning(PULL_SECONDS, 0.5), quality="high"),
        ],
        "collapse": [
            snd(0.0, "singularity_collapse", volume=1.2),
            fxc(0.0, "singularity/collapse_implode"),
            fxc(0.0, "singularity/collapse_rings", quality="medium"),
        ],
        "eruption": [
            snd(0.0, "singularity_release", volume=1.5),
            snd(0.03, "shell_rupture", volume=1.0, pitch=0.7),
            fxc(0.0, "singularity/eruption_flash"),
            fxc(0.02, "singularity/eruption_wave"),
            fxc(0.04, "singularity/eruption_fragments"),
            fxc(0.04, "singularity/eruption_rifts", quality="medium"),
            fxc(0.06, "singularity/eruption_streams", quality="medium"),
            fxc(0.15, "singularity/eruption_foam", quality="high"),
        ],
        "residue": [
            snd(0.0, "foam_settle", volume=0.9, pitch=0.8),
            snd(0.8, "fade", volume=1.0, pitch=0.85),
            fxc(0.0, "singularity/residue_glow", repeat=spanning(RESIDUE_SECONDS, 0.8)),
            fxc(0.2, "singularity/residue_orbit", repeat=spanning(RESIDUE_SECONDS, 1.0), quality="medium"),
            fxc(0.3, "singularity/residue_edge", repeat=spanning(RESIDUE_SECONDS - 0.4, 0.6), quality="high"),
        ],
        "end": [
            fxc(0.0, "singularity/end_glow"),
        ],
    }
    stages.update(cascade_stages("singularity", 0.85))
    return {"archetype": "ultimate", "palette": dict(SINGULARITY_PALETTE), "stages": stages}


def cascade_large(suffix: str) -> Json:
    """The trail of a flying tier 1 bubble: a wide soft film sheath with two slow coloured bands, a white core
    and afterimages - heavy and liquid."""
    film, liquid, _thickness = LARGE_LOOKS[suffix]
    shell_colour = film[2][1] if len(film) > 2 else film[-1][1]
    palette = {"shell": shell_colour, "core": "#FFFFFF", "accent": film[-2][1], "glow": liquid,
               "rim": film[-1][1]}
    return {"archetype": "ultimate_bubble", "palette": palette, "trail": {"length": 0.9, "layers": [
        ranger_vfx.layer("sheath", width=ranger_vfx.taper(0.9, 0.05, 0.6), colour="rainbow" if not suffix else "shell",
                         alpha=0.55, fade=0.6, material="additive"),
        ranger_vfx.layer("core", width=ranger_vfx.taper(0.16, 0.02), colour="core", fade=0.35, material="emissive"),
        ranger_vfx.layer("bands", width=0.06, colour="accent", alpha=0.9, fade=0.5, count=2, radius=0.45,
                         twist=360),
        ranger_vfx.layer("bands", width=0.04, colour="glow", alpha=0.7, fade=0.4, count=1, radius=0.6, twist=-240,
                         quality="medium"),
        ranger_vfx.layer("afterimage", colour="rim", alpha=0.35, fade=0.3, every=0.06, quality="high"),
    ]}}


def cascade_small() -> Json:
    """The trail of a flying tier 2 bubble: thin and quick - a bright core, a tight fast rainbow spiral and a short
    sheath."""
    return {"archetype": "ultimate_bubble", "palette": {"shell": SKY, "core": "#FFFFFF", "accent": PINK,
                                                         "glow": TEAL, "rim": GOLD},
            "trail": {"length": 0.5, "layers": [
                ranger_vfx.layer("core", width=ranger_vfx.taper(0.08, 0.01), colour="core", fade=0.25,
                                 material="emissive"),
                ranger_vfx.layer("bands", width=0.035, colour="rainbow", alpha=0.95, fade=0.35, count=1, radius=0.18,
                                 twist=1440),
                ranger_vfx.layer("sheath", width=ranger_vfx.taper(0.3, 0.0), colour="shell", alpha=0.45, fade=0.3,
                                 material="additive", quality="medium"),
            ]}}


APOCALYPSE_STAGES = ("cast", "prepare", "mark", "form", "fall", "approach", "impact", "shatter_launch", "shatter_hit",
                     "multiply_launch", "multiply_hit", "bloom_hit", "spill", "settle", "end")
"""The stages the server sends for Bubble Apocalypse (the profile must dress every one but ``end`` and ``mark`` with
sound; all at Low)."""
SINGULARITY_STAGES = ("cast", "seed", "grow", "pull", "collapse", "eruption", "residue", "end", "shatter_hit",
                      "multiply_hit", "bloom_hit", "spill")
"""The stages the server sends for Abyssal Singularity."""
SILENT_STAGES = {"mark", "end"}
"""Stages heard through the ones around them."""
PALETTE_KEYS = ("shell", "core", "accent", "glow", "rim", "dark")
"""The palette keys ``UltimateVfx`` colours its geometry with."""


def all_profiles() -> dict[str, Json]:
    """Every profile by its id under ``vfx/projectile``."""
    profiles = {
        f"{PROFILE_FOLDER}/bubble_apocalypse": bubble_apocalypse(),
        f"{PROFILE_FOLDER}/abyssal_singularity": abyssal_singularity(),
        f"{PROFILE_FOLDER}/cascade_small": cascade_small(),
    }
    for suffix in LARGE_LOOKS:
        profiles[f"{PROFILE_FOLDER}/cascade_large{suffix}"] = cascade_large(suffix)
    for ability, profile in _expansion().expansion_profiles().items():
        profiles[f"{PROFILE_FOLDER}/{ability}"] = profile
    return profiles


# ===============================================================================================================
# Validation
# ===============================================================================================================

def validate_effects(effects: dict[str, Effect], known: set[str]) -> None:
    """Check effects against the BubbleFX format, the sprites that exist, the rule that nothing loops or streams
    forever (every effect is played once) and the particle limits of the code-spawned ones.

    Raises:
        VfxError: naming the effect and the place of the mistake.
    """
    spawned = code_spawned()
    for name, effect in effects.items():
        stand_in = copy.deepcopy(effect)
        for index, emitter in enumerate(stand_in.get("emitters", [])):
            particle = emitter["particle"]
            texture = particle.get("texture", "soft")
            for folder, sprites in ((SPRITE_FOLDER, SPRITES), (ranger_vfx.SPRITE_FOLDER, ranger_vfx.SPRITES)):
                if texture.startswith(folder + "/"):
                    if texture[len(folder) + 1:] not in sprites:
                        raise VfxError(f"{name}.emitters[{index}]: no sprite {texture}")
                    particle["texture"] = "soft"
            if emitter.get("mode") == "stream" and not emitter.get("duration"):
                raise VfxError(f"{name}.emitters[{index}]: a stream needs a duration (effects play once)")
        if effect.get("flash", {}).get("loop") or any(bend.get("loop") for bend in effect.get("distortions", [])):
            raise VfxError(f"{name}: an ultimate effect must not loop")
        if name in spawned and particle_count(effect) > spawned[name] + 1e-6:
            raise VfxError(f"{name}: makes {particle_count(effect)} particles, more than {spawned[name]}")
        if name.endswith("/bloom_hit"):
            if len(effect["emitters"]) > BLOOM_MAX_EMITTERS or particle_count(effect) > BLOOM_MAX_PARTICLES:
                raise VfxError(f"{name}: the swarm's pop must stay within {BLOOM_MAX_EMITTERS} emitters and "
                               f"{BLOOM_MAX_PARTICLES} particles")
            if any(key in effect for key in ("flash", "distortions", "shake", "pulse", "fov")):
                raise VfxError(f"{name}: the swarm's pop has no screen effects")
        try:
            ranger_fx.validate(f"{FX_FOLDER}/{name}", stand_in, known)
        except EffectError as exc:
            raise VfxError(str(exc)) from exc
    missing = set(spawned) - set(effects)
    if missing:
        raise VfxError(f"the code spawns effects that are not written: {sorted(missing)}")


def validate_profile(profile_id: str, profile: Json, stages: tuple[str, ...] | None, effects: set[str],
                     sounds: set[str], silent: set[str] | frozenset[str] = frozenset(SILENT_STAGES)) -> None:
    """Check a profile against ``VfxProfileParser``'s rules, the effects and sounds that exist and, for an ability,
    the stages its server sends (each shows something at Low quality, and all but the ``silent`` ones are heard).

    Raises:
        VfxError: naming the profile and the place of the mistake.
    """
    _check_keys(profile_id, profile, ranger_vfx.PROFILE_KEYS - {"extends"})
    palette = profile.get("palette", {})
    for key, colour in palette.items():
        _check_tint(f"{profile_id}.palette.{key}", colour, {})
    trail = profile.get("trail", {})
    _check_keys(profile_id + ".trail", trail, ranger_vfx.TRAIL_KEYS)
    for index, layer in enumerate(trail.get("layers", [])):
        place = f"{profile_id}.trail.layers[{index}]"
        _check_keys(place, layer, ranger_vfx.LAYER_KEYS)
        if layer.get("kind") not in ranger_vfx.LAYER_KINDS:
            raise VfxError(f"{place}: kind must be one of {sorted(ranger_vfx.LAYER_KINDS)}")
        for key, value in layer.items():
            if key == "kind":
                continue
            if key == "material":
                if value not in ranger_vfx.MATERIALS:
                    raise VfxError(f"{place}: unknown material {value}")
            elif key == "color":
                _check_tint(place + ".color", value, palette)
            elif key == "min_quality":
                if value not in ranger_vfx.QUALITIES:
                    raise VfxError(f"{place}: min_quality {value}")
            elif key == "width":
                _check_width(place + ".width", value)
            else:
                _check_number(f"{place}.{key}", value, *ranger_vfx.RANGES["layer"][key])
    if trail and not any(layer.get("min_quality", "low") == "low" for layer in trail.get("layers", [])):
        raise VfxError(f"{profile_id}: its trail draws nothing at Low quality")
    for stage, cues in profile.get("stages", {}).items():
        if stages is not None and stage not in stages:
            raise VfxError(f"{profile_id}: unknown stage {stage}")
        _check_phase(f"{profile_id}.stage {stage}", cues, palette, effects, sounds)
    if stages is None:
        return
    for key in PALETTE_KEYS:
        if key not in palette:
            raise VfxError(f"{profile_id}: the palette lacks {key}")
    for stage in stages:
        cues = profile.get("stages", {}).get(stage, [])
        if not any("fx" in cue and cue.get("min_quality", "low") == "low" for cue in cues):
            raise VfxError(f"{profile_id}: stage {stage} shows nothing at Low quality")
        if stage not in silent and not any("sound" in cue for cue in cues):
            raise VfxError(f"{profile_id}: stage {stage} is not heard")


def existing_effects(resources: Path) -> set[str]:
    """The ids of the effect files already shipped by other generators (``ranger/pop`` ...)."""
    folder = resources / "assets" / MOD_ID / "fx"
    if not folder.exists():
        return set()
    return {path.relative_to(folder).with_suffix("").as_posix() for path in folder.rglob("*.json")
            if not path.relative_to(folder).as_posix().startswith(FX_FOLDER + "/")}


# ===============================================================================================================
# Output
# ===============================================================================================================

def outputs(resources: Path) -> tuple[dict[Path, str], dict[Path, Image.Image]]:
    """Every file this generator writes: texts (effects, profiles, sprite metadata) and sprite images.

    Raises:
        VfxError: if anything would not read as intended in the game.
    """
    assets = resources / "assets" / MOD_ID
    effects = all_effects()
    effect_ids = existing_effects(resources) | {f"{FX_FOLDER}/{name}" for name in effects}
    validate_effects(effects, effect_ids)
    sound_ids = {f"{SOUND_PREFIX}.{name}" for name in SOUND_CATALOGUE}
    profiles = all_profiles()
    stages_of = {f"{PROFILE_FOLDER}/bubble_apocalypse": APOCALYPSE_STAGES,
                 f"{PROFILE_FOLDER}/abyssal_singularity": SINGULARITY_STAGES}
    expansion = _expansion()
    silent_of = {}
    for ability, stages in expansion.STAGES.items():
        stages_of[f"{PROFILE_FOLDER}/{ability}"] = stages
        silent_of[f"{PROFILE_FOLDER}/{ability}"] = expansion.SILENT
    for profile_id, profile in profiles.items():
        validate_profile(profile_id, profile, stages_of.get(profile_id), effect_ids, sound_ids,
                         silent_of.get(profile_id, SILENT_STAGES))
    texts: dict[Path, str] = {}
    for name, effect in effects.items():
        texts[assets / "fx" / FX_FOLDER / f"{name}.json"] = render(effect) + "\n"
    for profile_id, profile in profiles.items():
        texts[assets / "vfx" / "projectile" / f"{profile_id}.json"] = render(profile) + "\n"
    images: dict[Path, Image.Image] = {}
    sprite_folder = assets / "textures" / "fx" / SPRITE_FOLDER
    for name, draw in SPRITES.items():
        images[sprite_folder / f"{name}.png"] = draw()
        texts[sprite_folder / f"{name}.png.mcmeta"] = json.dumps(SPRITE_MCMETA, indent=2) + "\n"
    return texts, images


def stale(texts: dict[Path, str], images: dict[Path, Image.Image], resources: Path) -> list[str]:
    """What on disk differs from what would be written, and what in this generator's folders it did not write."""
    problems = []
    for path, text in texts.items():
        if not path.exists() or path.read_text(encoding="utf-8") != text:
            problems.append(f"out of date: {path}")
    for path, image in images.items():
        if not path.exists():
            problems.append(f"missing: {path}")
            continue
        with Image.open(path) as shipped:
            if shipped.size != image.size or shipped.convert("RGBA").tobytes() != image.tobytes():
                problems.append(f"out of date: {path}")
    assets = resources / "assets" / MOD_ID
    expected = set(texts) | set(images)
    for folder in (assets / "fx" / FX_FOLDER, assets / "vfx" / "projectile" / PROFILE_FOLDER,
                   assets / "textures" / "fx" / SPRITE_FOLDER):
        if folder.exists():
            for path in folder.rglob("*"):
                if path.is_file() and path not in expected:
                    problems.append(f"not generated: {path}")
    return problems


SHEET_SCALE = 8
"""How much the preview sheet enlarges each sprite."""
SHEET_TINTS = ((255, 255, 255), (154, 244, 255), (255, 159, 224), (180, 140, 255))
"""The colours each sprite is shown in on the sheet (white as shipped, then as the effects tint them)."""


def contact_sheet(images: dict[str, Image.Image]) -> Image.Image:
    """The sprites enlarged on a dark background, one row each, in white and in three tints, with their names."""
    cell = 32 * SHEET_SCALE // 2 + 16
    label = 120
    sheet = Image.new("RGBA", (label + cell * len(SHEET_TINTS), cell * len(images)), (18, 16, 30, 255))
    draw = ImageDraw.Draw(sheet)
    for row, (name, image) in enumerate(images.items()):
        draw.text((8, row * cell + cell // 2 - 6), name, fill=(220, 220, 235, 255))
        scale = (cell - 16) // image.width
        big = image.resize((image.width * scale, image.height * scale), Image.NEAREST)
        for column, tint in enumerate(SHEET_TINTS):
            tinted = ImageChops.multiply(big, Image.new("RGBA", big.size, (*tint, 255)))
            sheet.alpha_composite(tinted, (label + column * cell + 8, row * cell + 8))
    return sheet


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Write the ultimate abilities' stage profiles, effects and "
                                                 "sprites.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    parser.add_argument("--check", action="store_true",
                        help="only check that the files on disk are up to date (writes nothing)")
    parser.add_argument("--sheet", type=Path, help="also write a preview sheet of the sprites to this PNG")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    try:
        texts, images = outputs(args.resources)
    except VfxError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    if args.sheet is not None:
        try:
            args.sheet.parent.mkdir(parents=True, exist_ok=True)
            contact_sheet({name: draw() for name, draw in SPRITES.items()}).save(args.sheet)
        except OSError as exc:
            print(f"error: cannot write the sheet: {exc}", file=sys.stderr)
            return 1
    if args.check:
        problems = stale(texts, images, args.resources)
        for problem in problems:
            print(problem, file=sys.stderr)
        return 1 if problems else 0
    try:
        for path, text in texts.items():
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
        for path, image in images.items():
            path.parent.mkdir(parents=True, exist_ok=True)
            image.save(path)
    except OSError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    profiles = sum(1 for path in texts if "/vfx/projectile/" in path.as_posix())
    effects = sum(1 for path in texts if f"/fx/{FX_FOLDER}/" in path.as_posix())
    print(f"wrote {profiles} profiles, {effects} effects, {len(images)} sprites")
    return 0


if __name__ == "__main__":
    sys.exit(main())
