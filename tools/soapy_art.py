#!/usr/bin/env python3
"""Soapy natural blocks and the soap solution fluid.

Soapy blocks (``textures/block``) are drawn by the game as the vanilla block with a second, translucent quad on
top, so these are *overlays*: mostly see-through RGBA that makes the vanilla texture read as "the same block,
soaked in soap" without hiding it. For every material in ``MATERIALS``:

* ``soapy_overlay_<material>`` - sides and bottom: a soaked, darker blue cast in patches, film spilling over the
  top edge and dripping down, film streaks running down the face, bubbles stuck to it (16 x 16, tiles
  horizontally);
* ``soapy_overlay_<material>_top`` - the top: puddled film whose rainbow slowly turns (``TOP_FRAMES`` frames,
  interpolated), more bubbles, foam (16 x 16, tiles both ways).

Each material has its own character: sand and red sand carry grainy foam clumps, gravel catches film between its
pebbles, dirt and clay wear muddy foam, stone, deepslate and sandstone take glossy film along cracks and layers,
cobblestone along the gaps between its stones.

The soap solution fluid carries its colour and alpha itself (the renderer tints it white):

* ``soap_solution_still`` - pale soap-blue water, milky clouds, rainbow film lines and small bubbles drifting,
  growing and popping (``STILL_FRAMES`` frames of 16 x 16);
* ``soap_solution_flow`` - the same water streaming toward +y with foam streaks and bubbles carried along
  (``FLOW_FRAMES`` frames of 32 x 32, sampled by the game at half scale);
* ``soap_solution_overlay`` - the face seen through glass or leaves next to the fluid (static);

and ``textures/item/soap_solution_bucket`` - an iron bucket full of the solution, bubbles over its rim.

Pixel art in the mod's soap palette (the puddle's blues, the bubbles' film tints): stepped shading, dithering only
at soft edges, every animation loops and every tile repeats without a seam. Fully transparent pixels keep the
soap colour, so mipmaps do not fringe dark. Everything is deterministic.

Usage:
    python3 tools/soapy_art.py [--resources DIR] [--check] [--sheet PNG]
"""

from __future__ import annotations

import argparse
import json
import math
import random
import sys
from dataclasses import dataclass
from enum import Enum
from pathlib import Path
from typing import Mapping

from PIL import Image, ImageDraw

from generate_textures import PUDDLE_OUTLINE, PUDDLE_SOAP, PUDDLE_SOAP_LIGHT, PeriodicNoise, film_tint, smoothstep
from ultimate_art import DIRT_TONES, FOAM_TONES, dither, mix, noise_field
from visual_style import DEEP_MAGIC, FOAM_WHITE, SILVER

MOD_ID = "bubblegun"
DEFAULT_RESOURCES = Path("src/main/resources")

RGB = tuple[int, int, int]
RGBA = tuple[int, int, int, int]

BLOCK = 16
"""Block textures (and frames of the still fluid) are 16 x 16."""
FLOW = 32
"""Frames of the flowing fluid are 32 x 32 (the game samples half of it per block face)."""
TOP_FRAMES = 16
"""Frames of the slowly turning rainbow on the soapy tops."""
TOP_FRAME_TICKS = 5
"""Game ticks per top frame (interpolated, so the colours flow: one turn of the rainbow every 4 seconds)."""
STILL_FRAMES = 32
FLOW_FRAMES = 32
FLUID_FRAME_TICKS = 2
"""Frames and ticks per frame of the fluid's animations (like vanilla water: a loop every 3.2 seconds)."""

WET_SHADE: RGB = mix(DEEP_MAGIC, (6, 8, 20), 0.65)
"""The cold dark blue a soaked surface takes: laid thinly over a block it reads as wet."""
FILM_LIGHT: RGB = PUDDLE_SOAP_LIGHT
GLINT: RGB = (255, 255, 255)
DRIP_BODY: RGB = mix(PUDDLE_SOAP, FILM_LIGHT, 0.35)
"""The body of a soap drip and of the film spilling over a block's edge."""
DRIP_EDGE: RGB = PUDDLE_OUTLINE[:3]
"""The shaded edge of soap: under drips, round the lower right of bubbles and puddles."""
HIDDEN: RGB = PUDDLE_SOAP
"""The colour fully transparent pixels keep, so the game's mipmaps blend toward soap, not black."""
OVERLAY_MAX_MEAN_ALPHA = 104
"""The most an overlay may cover its block on average (0..255): beyond it the vanilla texture stops reading."""
OVERLAY_CLEAR_ALPHA = 72
OVERLAY_MIN_CLEAR_SHARE = 0.4
"""At least this part of an overlay's pixels stay nearly clear (alpha under ``OVERLAY_CLEAR_ALPHA``)."""
FLUID_MEAN_ALPHA = (140, 192)
"""The range the fluid's mean alpha must keep (0.55 to 0.75, like water: the bottom shows through)."""
MUD_FOAM_TONES: tuple[RGB, ...] = tuple(mix(tone, DIRT_TONES[2], 0.3) for tone in FOAM_TONES)
"""Foam stained with mud, cool shadow to light."""


class ArtError(ValueError):
    """A texture that could not be drawn as described."""


# ---------------------------------------------------------------------------------------------------------------
# Canvas
# ---------------------------------------------------------------------------------------------------------------

class Layer:
    """An RGBA canvas that lays colours *over* what is already there (proper alpha compositing, so translucent
    strokes on an empty canvas stay translucent), optionally wrapping round its edges so shapes cross them without
    a seam."""

    def __init__(self, width: int, height: int, wrap_x: bool = True, wrap_y: bool = True) -> None:
        if width <= 0 or height <= 0:
            raise ArtError(f"a layer needs a positive size, got {width} x {height}")
        self.width, self.height = width, height
        self.wrap_x, self.wrap_y = wrap_x, wrap_y
        self._premultiplied = [[(0.0, 0.0, 0.0, 0.0)] * width for _ in range(height)]

    def _place(self, x: int, y: int) -> tuple[int, int] | None:
        """Where a pixel lands after wrapping, or None if it falls off a non-wrapping edge."""
        if self.wrap_x:
            x %= self.width
        elif not 0 <= x < self.width:
            return None
        if self.wrap_y:
            y %= self.height
        elif not 0 <= y < self.height:
            return None
        return x, y

    def over(self, x: int, y: int, colour: RGB, alpha: int) -> None:
        """Lays ``colour`` at ``alpha`` (0..255) over the pixel at (x, y)."""
        place = self._place(x, y)
        if place is None or alpha <= 0:
            return
        px, py = place
        source = min(255, alpha) / 255.0
        red, green, blue, below = self._premultiplied[py][px]
        keep = 1.0 - source
        self._premultiplied[py][px] = (colour[0] * source + red * keep, colour[1] * source + green * keep,
                                       colour[2] * source + blue * keep, source + below * keep)

    def put(self, x: int, y: int, colour: RGB, alpha: int) -> None:
        """Replaces the pixel at (x, y) with ``colour`` at ``alpha``."""
        place = self._place(x, y)
        if place is None:
            return
        px, py = place
        share = max(0, min(255, alpha)) / 255.0
        self._premultiplied[py][px] = (colour[0] * share, colour[1] * share, colour[2] * share, share)

    def alpha(self, x: int, y: int) -> int:
        """The alpha (0..255) of a pixel, 0 off a non-wrapping edge."""
        place = self._place(x, y)
        if place is None:
            return 0
        return round(self._premultiplied[place[1]][place[0]][3] * 255)

    def image(self) -> Image.Image:
        """The layer as an RGBA image; fully transparent pixels carry ``HIDDEN``."""
        image = Image.new("RGBA", (self.width, self.height))
        for y in range(self.height):
            for x in range(self.width):
                red, green, blue, share = self._premultiplied[y][x]
                alpha = round(share * 255)
                if alpha == 0:
                    image.putpixel((x, y), (*HIDDEN, 0))
                    continue
                image.putpixel((x, y), (min(255, round(red / share)), min(255, round(green / share)),
                                        min(255, round(blue / share)), alpha))
        return image


class StretchedNoise:
    """Smooth value noise repeating every tile, with its own number of lattice cells across and down (few cells
    down make streaks that run down the tile)."""

    def __init__(self, rng: random.Random, cells_x: int, cells_y: int) -> None:
        if cells_x <= 0 or cells_y <= 0:
            raise ArtError(f"noise needs at least one cell each way, got {cells_x} x {cells_y}")
        self.cells_x, self.cells_y = cells_x, cells_y
        self.lattice = [[rng.random() for _ in range(cells_x)] for _ in range(cells_y)]

    def sample(self, u: float, v: float) -> float:
        """Value in 0..1 at (u, v), where 0..1 spans one tile on each axis."""
        x, y = u * self.cells_x, v * self.cells_y
        x0, y0 = math.floor(x), math.floor(y)
        fx, fy = smoothstep(x - x0), smoothstep(y - y0)
        x0, y0 = x0 % self.cells_x, y0 % self.cells_y
        x1, y1 = (x0 + 1) % self.cells_x, (y0 + 1) % self.cells_y
        top = self.lattice[y0][x0] + (self.lattice[y0][x1] - self.lattice[y0][x0]) * fx
        bottom = self.lattice[y1][x0] + (self.lattice[y1][x1] - self.lattice[y1][x0]) * fx
        return top + (bottom - top) * fy


def wrapped_delta(a: float, b: float, size: int) -> float:
    """The signed shortest step from ``b`` to ``a`` on an axis that wraps round every ``size``."""
    delta = (a - b) % size
    return delta - size if delta > size / 2 else delta


def stepped_phase(value: float, steps: int, x: int, y: int) -> float:
    """``value`` snapped to one of ``steps`` bands per unit, neighbouring bands dithered where it falls between,
    so a hue sweep is drawn as flat bands of colour."""
    position = value * steps
    band = math.floor(position)
    if dither(x, y, (position - band - 0.35) / 0.3):
        band += 1
    return band / steps


def film_colour(phase: float, light: float) -> RGB:
    """A soap-film colour: the rainbow tint at ``phase`` washed toward the light soap blue by ``light``."""
    return mix(film_tint(phase), FILM_LIGHT, light)


# ---------------------------------------------------------------------------------------------------------------
# Shared marks: bubbles and foam
# ---------------------------------------------------------------------------------------------------------------

@dataclass(frozen=True)
class Bubble:
    """A bubble: centre in pixels and size (a key of ``BUBBLE_SPRITES``: 0 a speck, 1 a bead, 2 and 3 rings)."""

    x: float
    y: float
    size: int


BUBBLE_SPRITES: dict[int, tuple[str, ...]] = {
    0: ("w.",
        ".d"),
    1: ("wr",
        "rd"),
    2: (".rr.",
        "rwfr",
        "rffd",
        ".dd."),
    3: (".rrr.",
        "rwffr",
        "rfffr",
        "rfffd",
        ".ddd."),
}
"""Bubbles by size as pixel sprites: ``w`` the glint, ``r`` the film rim (its hue runs round the bubble), ``d``
the rim in shadow, ``f`` the see-through middle, ``.`` nothing."""
BUBBLE_ALPHAS: dict[str, int] = {"w": 250, "r": 220, "d": 190, "f": 64}
"""Alpha of each mark of a bubble sprite."""


def paint_bubble(layer: Layer, bubble: Bubble, hue: float) -> None:
    """A small soap bubble as the mod draws them: a film rim running round the rainbow from ``hue``, darker at
    the lower right, a faint see-through middle and a white glint at the upper left.

    Raises:
        ArtError: if there is no sprite for the bubble's size.
    """
    sprite = BUBBLE_SPRITES.get(bubble.size)
    if sprite is None:
        raise ArtError(f"no bubble sprite of size {bubble.size}")
    height, width = len(sprite), len(sprite[0])
    left, top = math.floor(bubble.x - width / 2 + 0.5), math.floor(bubble.y - height / 2 + 0.5)
    middle_x, middle_y = (width - 1) / 2, (height - 1) / 2
    for row, line in enumerate(sprite):
        for column, mark in enumerate(line):
            if mark == ".":
                continue
            angle = math.atan2(row - middle_y, column - middle_x) / (2 * math.pi)
            if mark == "w":
                colour = GLINT
            elif mark == "r":
                colour = film_colour(hue + angle, 0.45)
            elif mark == "d":
                colour = mix(DRIP_EDGE, film_tint(hue + angle), 0.3)
            else:
                colour = PUDDLE_SOAP_LIGHT
            layer.over(left + column, top + row, colour, BUBBLE_ALPHAS[mark])


FOAM_CLUMPS: tuple[tuple[str, ...], ...] = (
    (".##.",
     "#o##",
     ".##."),
    (".##",
     "###",
     "##."),
    ("##",
     "##"),
    (".#.",
     "###"),
)
"""Shapes of small foam clumps: ``#`` foam, ``o`` a little bubble hole in it, ``.`` nothing."""


def paint_foam_clump(layer: Layer, x: int, y: int, shape: tuple[str, ...], tones: tuple[RGB, ...],
                     alpha: int) -> None:
    """A clump of foam: lit where it faces the upper left, cool shade along its bottom, bubble holes in the
    shade tone and a wet shadow under it."""
    cells = {(column, row) for row, line in enumerate(shape) for column, mark in enumerate(line) if mark != "."}
    for column, row in cells:
        if (column, row + 1) not in cells:
            layer.over(x + column, y + row + 1, WET_SHADE, 75)
    for row, line in enumerate(shape):
        for column, mark in enumerate(line):
            if mark == ".":
                continue
            lit = (column - 1, row) not in cells or (column, row - 1) not in cells
            shaded = (column, row + 1) not in cells
            if mark == "o":
                tone = tones[0]
            elif shaded:
                tone = tones[1]
            else:
                tone = tones[3] if lit else tones[2]
            layer.over(x + column, y + row, tone, alpha)


def spread_points(rng: random.Random, count: int, spacing: float, area: tuple[float, float, float, float],
                  taken: list[tuple[float, float, float]], wrap: int = BLOCK) -> list[tuple[float, float]]:
    """Up to ``count`` points in ``area`` (left, top, right, bottom), each at least ``spacing`` (plus the radius
    of whatever is in ``taken``) from the others on a tile wrapping round every ``wrap`` pixels. Points are added
    to ``taken`` with radius ``spacing / 2``."""
    left, top, right, bottom = area
    chosen: list[tuple[float, float]] = []
    for _ in range(count * 40):
        if len(chosen) == count:
            break
        x, y = rng.uniform(left, right), rng.uniform(top, bottom)
        if all(math.hypot(wrapped_delta(x, ox, wrap), wrapped_delta(y, oy, wrap)) >= spacing / 2 + radius
               for ox, oy, radius in taken):
            chosen.append((x, y))
            taken.append((x, y, spacing / 2))
    return chosen


# ---------------------------------------------------------------------------------------------------------------
# Soapy block overlays
# ---------------------------------------------------------------------------------------------------------------

class Surface(Enum):
    """How a material takes the soap."""

    GRAINS = "grains"
    """Loose grains (sand): grainy foam clumps and glinting wet grains."""
    PEBBLES = "pebbles"
    """Pebbles (gravel): film caught in the gaps, wet shine on each pebble, a little foam."""
    MUD = "mud"
    """Earth (dirt, clay): muddy foam, and slick smears on top."""
    CRACKS = "cracks"
    """Solid rock (stone): glossy film along cracks."""
    COBBLES = "cobbles"
    """Set stones (cobblestone): film in the gaps between stones."""
    LAYERS = "layers"
    """Layered rock (deepslate, sandstone): glossy film along the layers."""


@dataclass(frozen=True)
class SoapyMaterial:
    """A natural block that has a soapy variant, and how the soap sits on it."""

    name: str
    surface: Surface
    seed: int
    soak: tuple[int, int, int]
    """Alpha of the wet shade: everywhere, in damp patches, in soaked patches."""
    film_alpha: int
    """Alpha of the film lines (cracks, streaks, layers)."""
    stand_in: tuple[RGB, ...]
    """Tones of a stand-in for the vanilla texture, dark to light, for the preview sheet only."""


MATERIALS: tuple[SoapyMaterial, ...] = (
    SoapyMaterial("dirt", Surface.MUD, 101, (30, 46, 62), 120,
                  ((89, 61, 41), (121, 85, 58), (150, 108, 74), (185, 133, 92))),
    SoapyMaterial("sand", Surface.GRAINS, 102, (32, 48, 64), 120,
                  ((196, 180, 128), (214, 200, 153), (226, 214, 170), (239, 229, 191))),
    SoapyMaterial("red_sand", Surface.GRAINS, 103, (30, 46, 62), 120,
                  ((158, 80, 26), (186, 98, 32), (202, 112, 44), (219, 128, 58))),
    SoapyMaterial("gravel", Surface.PEBBLES, 104, (26, 40, 56), 120,
                  ((92, 88, 88), (120, 116, 115), (148, 144, 143), (176, 170, 168))),
    SoapyMaterial("clay", Surface.MUD, 105, (28, 44, 60), 120,
                  ((138, 143, 156), (155, 161, 174), (168, 174, 187), (182, 188, 200))),
    SoapyMaterial("stone", Surface.CRACKS, 106, (26, 42, 58), 135,
                  ((102, 102, 102), (116, 116, 116), (128, 128, 128), (144, 144, 144))),
    SoapyMaterial("cobblestone", Surface.COBBLES, 107, (26, 42, 58), 135,
                  ((72, 72, 72), (104, 104, 104), (128, 128, 128), (160, 160, 160))),
    SoapyMaterial("deepslate", Surface.LAYERS, 108, (20, 30, 42), 150,
                  ((52, 52, 58), (68, 68, 74), (84, 84, 90), (100, 100, 106))),
    SoapyMaterial("sandstone", Surface.LAYERS, 109, (32, 48, 64), 115,
                  ((190, 175, 120), (210, 196, 145), (222, 210, 162), (232, 223, 182))),
)
"""Every soapy material (``soapy_overlay_<name>`` and ``soapy_overlay_<name>_top``)."""


def quantile(values: list[float], share: float) -> float:
    """The value below which ``share`` (0..1) of ``values`` lie, so a noise threshold covers a known part of a
    tile whatever the seed.

    Raises:
        ArtError: if there are no values.
    """
    if not values:
        raise ArtError("a quantile needs values")
    ordered = sorted(values)
    return ordered[min(len(ordered) - 1, max(0, round(share * (len(ordered) - 1))))]


SOAK_SHARES = (0.5, 0.82)
"""Parts of a face below the damp and the soaked level (so about a third is damp and a sixth soaked)."""
DITHER_BAND = 0.05
"""Width (in noise units) of the dithered edge of a patch."""


def _soak(layer: Layer, material: SoapyMaterial, seed: int, wetter_at_top: bool) -> None:
    """The wet shade: a thin cast everywhere, darker in damp patches and darkest where it is soaked through, the
    patches' edges dithered. On a side the top (under the spilling film) is wetter."""
    coarse, fine = noise_field(seed, 3), noise_field(seed + 1, 6)
    base, damp, soaked = material.soak
    wetness = [[coarse.sample(x / layer.width, y / layer.height) * 0.75
                + fine.sample(x / layer.width, y / layer.height) * 0.25
                + (0.3 * (1.0 - y / layer.height) if wetter_at_top else 0.0)
                for x in range(layer.width)] for y in range(layer.height)]
    flat = [value for row in wetness for value in row]
    damp_level, soaked_level = (quantile(flat, share) for share in SOAK_SHARES)
    for y in range(layer.height):
        for x in range(layer.width):
            wet = wetness[y][x]
            if wet > soaked_level or (wet > soaked_level - DITHER_BAND
                                      and dither(x, y, (wet - soaked_level + DITHER_BAND) / DITHER_BAND)):
                alpha = soaked
            elif wet > damp_level or (wet > damp_level - DITHER_BAND
                                      and dither(x, y, (wet - damp_level + DITHER_BAND) / DITHER_BAND)):
                alpha = damp
            else:
                alpha = base
            layer.over(x, y, WET_SHADE, alpha)


def _film_line(layer: Layer, points: list[tuple[int, int]], hue: float, alpha: int, shadow: bool = True) -> None:
    """A thin line of soap film along ``points``: its colour steps round the rainbow in runs of three pixels, a
    wet shadow under it and a glint at its head make it read as glossy."""
    if shadow:
        for x, y in points:
            if (x, y + 1) not in points:
                layer.over(x, y + 1, WET_SHADE, 55)
    for index, (x, y) in enumerate(points):
        layer.over(x, y, film_colour(hue + (index // 3) / 5.0, 0.4), alpha)
    if points:
        layer.over(points[0][0], points[0][1], GLINT, 150)


def _walk(rng: random.Random, start: tuple[int, int], length: int, downward: bool) -> list[tuple[int, int]]:
    """A crack-like path of ``length`` connected pixels: down a face (drifting sideways now and then), or along a
    top in a heading that bends gently."""
    x, y = start
    points = [(x, y)]
    heading = rng.choice(((1, 0), (1, 1), (0, 1), (-1, 1)))
    for _ in range(length - 1):
        if downward:
            x += rng.choice((-1, 0, 0, 0, 1))
            y += 1
        else:
            if rng.random() < 0.3:
                heading = rng.choice(((1, 0), (1, 1), (0, 1), (-1, 1), (1, -1)))
            x += heading[0]
            y += heading[1]
        points.append((x, y))
    return points


def _cracks(layer: Layer, rng: random.Random, material: SoapyMaterial, top: bool) -> None:
    """Glossy film run into a few cracks."""
    for _ in range(3 if top else 2):
        start = (rng.randrange(BLOCK), rng.randrange(BLOCK) if top else rng.randrange(4, 8))
        path = _walk(rng, start, rng.randrange(5, 9), downward=not top)
        _film_line(layer, [(x, y) for x, y in path if top or y < BLOCK - 1], rng.random(), material.film_alpha)


def _layers(layer: Layer, rng: random.Random, material: SoapyMaterial, top: bool) -> None:
    """Glossy film along the rock's layers: broken horizontal runs that sag a pixel here and there (on a top
    they bend more, like the rings of a deepslate top)."""
    for row in ((6, 12) if not top else (3, 8, 13)):
        start = rng.randrange(BLOCK)
        points = []
        y = row
        for step in range(rng.randrange(6, 10)):
            if step and rng.random() < (0.2 if not top else 0.4):
                y += rng.choice((-1, 1))
            points.append((start + step, y))
        _film_line(layer, points, rng.random(), material.film_alpha)


def _cells(layer: Layer, rng: random.Random, material: SoapyMaterial, count: int, gap_share: float,
           seed: int, shine: bool) -> None:
    """Stones or pebbles: film collected in some of the gaps between cells (a broken network, so it never fights
    the real block's pattern too hard) and, with ``shine``, a faint wet shine along each cell's upper left."""
    centres = [(rng.uniform(0, BLOCK), rng.uniform(0, BLOCK)) for _ in range(count)]
    broken = noise_field(seed, 3)
    for y in range(BLOCK):
        for x in range(BLOCK):
            px, py = x + 0.5, y + 0.5
            ranked = sorted((math.hypot(wrapped_delta(px, cx, BLOCK), wrapped_delta(py, cy, BLOCK)), index)
                            for index, (cx, cy) in enumerate(centres))
            (first, nearest), (second, _) = ranked[0], ranked[1]
            wall = second - first
            cx, cy = centres[nearest]
            towards_light = -wrapped_delta(px, cx, BLOCK) - wrapped_delta(py, cy, BLOCK)
            if wall < 0.9 and broken.sample(x / BLOCK, y / BLOCK) < gap_share:
                layer.over(x, y, film_colour(nearest * 0.27 + ((x + y) // 6) / 5.0, 0.45), material.film_alpha)
                layer.over(x, y + 1, WET_SHADE, 45)
            elif shine and wall < 1.1 and towards_light > 2.5:
                layer.over(x, y, GLINT, 45)


def _grain_glints(layer: Layer, rng: random.Random, count: int, area: tuple[int, int]) -> None:
    """Single wet grains catching the light (rows ``area[0]`` up to ``area[1]``)."""
    for _ in range(count):
        layer.over(rng.randrange(BLOCK), rng.randrange(*area), GLINT, 130)


def _foam(layer: Layer, rng: random.Random, tones: tuple[RGB, ...], count: int, area: tuple[int, int],
          alpha: int, taken: list[tuple[float, float, float]]) -> None:
    """``count`` foam clumps in rows ``area[0]`` up to ``area[1]``, kept clear of what is ``taken``."""
    for x, y in spread_points(rng, count, 4.0, (0, area[0], BLOCK, area[1]), taken):
        paint_foam_clump(layer, math.floor(x), math.floor(y), rng.choice(FOAM_CLUMPS), tones, alpha)


def _mud_smears(layer: Layer, rng: random.Random, count: int) -> None:
    """Slick smears on a top of earth: short runs of glossy soap light with a wet line under them."""
    for _ in range(count):
        x, y = rng.randrange(BLOCK), rng.randrange(BLOCK)
        length = rng.randrange(3, 6)
        for step in range(length):
            sx, sy = x + step, y + step // 3
            layer.over(sx, sy + 1, WET_SHADE, 55)
            layer.over(sx, sy, GLINT if step == 0 else FILM_LIGHT, 170 if step == 0 else 115)


def _structure(layer: Layer, rng: random.Random, material: SoapyMaterial, top: bool,
               taken: list[tuple[float, float, float]]) -> None:
    """How the soap sits in this material's surface."""
    rows = (0, BLOCK - 2) if top else (4, BLOCK - 3)
    if material.surface is Surface.GRAINS:
        _grain_glints(layer, rng, 2 if top else 1, rows)
        _foam(layer, rng, FOAM_TONES, 3 if top else 2, rows, 225, taken)
    elif material.surface is Surface.PEBBLES:
        _cells(layer, rng, material, 11, 0.3, material.seed + 20, shine=True)
        _foam(layer, rng, FOAM_TONES, 2 if top else 1, rows, 215, taken)
    elif material.surface is Surface.MUD:
        if top:
            _mud_smears(layer, rng, 2)
        _foam(layer, rng, MUD_FOAM_TONES, 3 if top else 2, rows, 210, taken)
    elif material.surface is Surface.CRACKS:
        _cracks(layer, rng, material, top)
    elif material.surface is Surface.COBBLES:
        _cells(layer, rng, material, 6, 0.3, material.seed + 20, shine=False)
    elif material.surface is Surface.LAYERS:
        _layers(layer, rng, material, top)


def _side_streaks(layer: Layer, rng: random.Random, material: SoapyMaterial, drips: list[tuple[int, int, int]]
                  ) -> None:
    """Film running down the face between the drips: two thin lines, a little wavy, their colours turning."""
    used = {(x + offset) % BLOCK for x, _, width in drips for offset in range(width)}
    for _ in range(2):
        column = next((x for x in rng.sample(range(BLOCK), BLOCK)
                       if not {(x - 1) % BLOCK, x, (x + 1) % BLOCK} & used), rng.randrange(BLOCK))
        used.add(column)
        points = _walk(rng, (column, 3), rng.randrange(4, 8), downward=True)
        _film_line(layer, [(px, py) for px, py in points if py < BLOCK - 1], rng.random(),
                   round(material.film_alpha * 0.85), shadow=False)


def _side_drips(layer: Layer, rng: random.Random) -> list[tuple[int, int, int]]:
    """Film spilling over the top edge in a wavy band and running down in drips that end in fat, lit tips.
    Returns the drips (column, length, width)."""
    phase = rng.uniform(0, 2 * math.pi)
    band = [1 + round(0.5 + 0.5 * math.sin(2 * math.pi * x / BLOCK * 2 + phase)) for x in range(BLOCK)]
    for x in range(BLOCK):
        for y in range(band[x]):
            layer.over(x, y, FILM_LIGHT if y == 0 else DRIP_BODY, 185 if y == 0 else 150)
        layer.over(x, band[x], WET_SHADE, 65)
    drips: list[tuple[int, int, int]] = []
    for column in rng.sample(range(BLOCK), BLOCK):
        if len(drips) == 4:
            break
        if any(min((column - x) % BLOCK, (x - column) % BLOCK) < 3 + width for x, _, width in drips):
            continue
        length = (3, 6, 2, 9)[len(drips)] + rng.randrange(2)
        width = 2 if len(drips) == 1 else 1
        drips.append((column, length, width))
    for column, length, width in drips:
        top = band[column % BLOCK]
        bottom = top + length
        for y in range(top, bottom):
            for offset in range(width):
                tip = y == bottom - 1
                layer.over(column + offset, y, FILM_LIGHT if tip else DRIP_BODY, 225 if tip else 160)
            layer.over(column + width, y, WET_SHADE, 60)
        layer.over(column, bottom - 1, GLINT, 240)
        bulb = width == 1 and length >= 5
        if bulb:
            layer.over(column - 1, bottom - 1, DRIP_BODY, 150)
            layer.over(column + 1, bottom - 1, DRIP_BODY, 150)
        left, right = (column - 1, column + 2) if bulb else (column, column + width)
        for x in range(left, right):
            layer.over(x, bottom, DRIP_EDGE, 130)
    return drips


def soapy_side(material: SoapyMaterial) -> Image.Image:
    """The side (and bottom) overlay of a soapy block: soaked patches, film spilling over the top edge and
    dripping, film streaks, the material's own soap marks and a few bubbles stuck to it."""
    rng = random.Random(material.seed)
    layer = Layer(BLOCK, BLOCK, wrap_x=True, wrap_y=False)
    _soak(layer, material, material.seed, wetter_at_top=True)
    taken: list[tuple[float, float, float]] = []
    drips = _side_drips(layer, rng)
    for x, length, width in drips:
        for y in range(0, length + 2, 2):
            taken.append((x + width / 2, y + 1.0, 1.5))
    _structure(layer, rng, material, top=False, taken=taken)
    _side_streaks(layer, rng, material, drips)
    sizes = (2, 1, 0)
    spots = spread_points(rng, len(sizes), 3.5, (1.5, 5.0, BLOCK - 1.5, BLOCK - 2.5), taken)
    for (bubble_x, bubble_y), size in zip(spots, sizes):
        paint_bubble(layer, Bubble(bubble_x, bubble_y, size), rng.random())
    return layer.image()


@dataclass(frozen=True)
class TopLayout:
    """What stays put on a soapy top while its rainbow turns."""

    bubbles: tuple[tuple[Bubble, float], ...]
    glints: tuple[tuple[int, int], ...]


POOL_SHARE = 0.26
"""The part of a top covered by puddles of film."""


def pool_cells(material: SoapyMaterial) -> frozenset[tuple[int, int]]:
    """The pixels of a soapy top under puddled film: where a smooth noise is highest, ``POOL_SHARE`` of them."""
    pools = noise_field(material.seed + 30, 3)
    depth = {(x, y): pools.sample(x / BLOCK, y / BLOCK) for y in range(BLOCK) for x in range(BLOCK)}
    level = quantile(list(depth.values()), 1.0 - POOL_SHARE)
    return frozenset(cell for cell, value in depth.items() if value > level)


def _top_pools(layer: Layer, material: SoapyMaterial, cells: frozenset[tuple[int, int]], phase: float) -> None:
    """Puddled film over ``cells``: a light meniscus on the pools' upper-left rims and a darker one on the lower
    right, inside the rainbow in flat dithered bands that turn with ``phase``."""
    hues = noise_field(material.seed + 31, 2)

    def inside(x: int, y: int) -> bool:
        return (x % BLOCK, y % BLOCK) in cells

    for y in range(BLOCK):
        for x in range(BLOCK):
            if not inside(x, y):
                continue
            hue = hues.sample(x / BLOCK, y / BLOCK) * 1.4 + (x + y) / 48.0 + phase
            colour = film_colour(stepped_phase(hue, 4, x, y), 0.2)
            if not inside(x - 1, y) or not inside(x, y - 1):
                layer.over(x, y, mix(FILM_LIGHT, GLINT, 0.3), 150)
            elif not inside(x + 1, y) or not inside(x, y + 1):
                layer.over(x, y, mix(DRIP_EDGE, colour, 0.3), 125)
            else:
                layer.over(x, y, colour, 90)


def _top_layout(rng: random.Random, pools: frozenset[tuple[int, int]], taken: list[tuple[float, float, float]]
                ) -> TopLayout:
    """The top's bubbles (a cluster of foam bubbles plus strays) and glints on the pools' film."""
    bubbles: list[tuple[Bubble, float]] = []
    for cx, cy in spread_points(rng, 1, 7.0, (2.0, 2.0, BLOCK - 2.0, BLOCK - 2.0), taken):
        for ox, oy, size in ((0.0, 0.0, 2), (2.7, 1.0, 1), (0.4, 2.9, 1), (-2.3, 1.7, 0)):
            bubbles.append((Bubble(cx + ox, cy + oy, size), rng.random()))
    for (x, y), size in zip(spread_points(rng, 3, 3.5, (0, 0, BLOCK, BLOCK), taken), (1, 0, 0)):
        bubbles.append((Bubble(x, y, size), rng.random()))
    inner = sorted((x, y) for x, y in pools
                   if all(((x + ox) % BLOCK, (y + oy) % BLOCK) in pools for ox, oy in ((-1, 0), (0, -1), (1, 0),
                                                                                       (0, 1))))
    glints = tuple(rng.sample(inner, min(1, len(inner))))
    return TopLayout(tuple(bubbles), glints)


def soapy_top_frame(material: SoapyMaterial, frame: int) -> Image.Image:
    """One frame of a soapy top: the soaking, puddled film whose rainbow has turned ``frame / TOP_FRAMES`` of
    the way round, the material's soap marks, foam bubbles and glints."""
    rng = random.Random(material.seed * 7 + 1)
    layer = Layer(BLOCK, BLOCK)
    _soak(layer, material, material.seed + 10, wetter_at_top=False)
    pools = pool_cells(material)
    _top_pools(layer, material, pools, frame / TOP_FRAMES)
    taken: list[tuple[float, float, float]] = []
    _structure(layer, rng, material, top=True, taken=taken)
    layout = _top_layout(rng, pools, taken)
    for bubble, hue in layout.bubbles:
        paint_bubble(layer, bubble, hue + frame / TOP_FRAMES)
    for x, y in layout.glints:
        layer.over(x, y, GLINT, 200)
    return layer.image()


def soapy_top(material: SoapyMaterial) -> Image.Image:
    """The soapy top's frames stacked top to bottom (a Minecraft animation strip)."""
    return strip([soapy_top_frame(material, frame) for frame in range(TOP_FRAMES)])


def strip(frames: list[Image.Image]) -> Image.Image:
    """Frames stacked top to bottom (a Minecraft animation strip).

    Raises:
        ArtError: if there are no frames or they differ in size.
    """
    if not frames:
        raise ArtError("an animation needs at least one frame")
    width, height = frames[0].size
    if any(frame.size != (width, height) for frame in frames):
        raise ArtError("animation frames differ in size")
    result = Image.new("RGBA", (width, height * len(frames)))
    for index, frame in enumerate(frames):
        result.paste(frame, (0, index * height))
    return result


# ---------------------------------------------------------------------------------------------------------------
# Soap solution fluid
# ---------------------------------------------------------------------------------------------------------------

SOLUTION_TONES: tuple[RGB, ...] = (
    mix(PUDDLE_OUTLINE, PUDDLE_SOAP, 0.3),
    mix(PUDDLE_OUTLINE, PUDDLE_SOAP, 0.65),
    PUDDLE_SOAP,
    mix(PUDDLE_SOAP, PUDDLE_SOAP_LIGHT, 0.5),
)
"""The solution's water, deep to light: soap blue to pale aqua."""
SOLUTION_ALPHAS: tuple[int, ...] = (182, 172, 164, 160)
"""Alpha of each tone (0.63 to 0.71: the bottom shows through, deeper water hides a little more)."""
MILKY: RGB = mix(FOAM_WHITE, PUDDLE_SOAP_LIGHT, 0.4)
MILKY_ALPHA = 190
"""Clouds of dissolved soap: whiter and a little thicker (0.75)."""
MILK_LEVEL = 0.68
"""Where the milk noise rises over this, the water clouds with soap."""
FILM_LINE_ALPHA = 200
FOAM_STREAK: tuple[RGB, ...] = (mix(PUDDLE_SOAP, FOAM_WHITE, 0.45), mix(PUDDLE_SOAP_LIGHT, FOAM_WHITE, 0.5),
                                FOAM_WHITE)
"""Foam carried by the flow, tail to head."""


@dataclass(frozen=True)
class WaterField:
    """The fields a frame of the solution is drawn from, each sampled once per pixel: ``depth`` (0 deep .. 1
    light), ``milk`` (soap clouds over ``MILK_LEVEL``), ``film`` (a rainbow line where it crosses one half),
    ``hue`` (the film's colour there) and ``swirl`` (where the line shows: breaking it up keeps the film to a few
    swirls instead of a net)."""

    depth: list[list[float]]
    milk: list[list[float]]
    film: list[list[float]]
    hue: list[list[float]]
    swirl: list[list[bool]]

    def on_film(self, x: int, y: int) -> bool:
        """Whether the film's contour passes this pixel: its value crosses one half toward the right or the
        bottom neighbour (wrapping), so the line comes out one pixel wide and unbroken."""
        if not self.swirl[y][x]:
            return False
        height, width = len(self.film), len(self.film[0])
        here = self.film[y][x] > 0.5
        return here != (self.film[y][(x + 1) % width] > 0.5) or here != (self.film[(y + 1) % height][x] > 0.5)


def paint_water(layer: Layer, field: WaterField) -> None:
    """The solution's water over a whole layer from its fields."""
    for y in range(layer.height):
        for x in range(layer.width):
            _water_pixel(layer, x, y, field.depth[y][x], field.milk[y][x],
                         field.hue[y][x] if field.on_film(x, y) else None)


def _water_pixel(layer: Layer, x: int, y: int, depth: float, milk: float, film_hue: float | None) -> None:
    """One pixel of the solution: a stepped tone for ``depth`` (0 deep .. 1 light), milky where ``milk`` rises
    over ``MILK_LEVEL``, a rainbow film pixel of ``film_hue`` where a film line passes."""
    position = max(0.0, min(0.999, depth)) * (len(SOLUTION_TONES) - 1)
    index = int(position)
    if index + 1 < len(SOLUTION_TONES) and dither(x, y, (position - index - 0.4) / 0.2):
        index += 1
    colour, alpha = SOLUTION_TONES[index], SOLUTION_ALPHAS[index]
    if milk > MILK_LEVEL or (milk > MILK_LEVEL - 0.04 and dither(x, y, (milk - MILK_LEVEL + 0.04) / 0.04)):
        colour, alpha = mix(colour, MILKY, 0.65), MILKY_ALPHA
    if film_hue is not None:
        colour, alpha = film_colour(math.floor(film_hue * 5) / 5, 0.2), FILM_LINE_ALPHA
    layer.put(x, y, colour, alpha)


@dataclass(frozen=True)
class DriftingBubble:
    """A bubble on the still solution: where it is born, when in the loop (frame), how long it lives (frames),
    how far it drifts each frame across and down, and how big it grows."""

    x: float
    y: float
    born: int
    life: int
    drift_x: float
    drift_y: float
    size: int


STILL_BUBBLES: tuple[DriftingBubble, ...] = (
    DriftingBubble(3.0, 3.0, 0, 26, 0.12, 0.1, 2),
    DriftingBubble(11.0, 2.5, 8, 24, -0.1, 0.12, 2),
    DriftingBubble(7.0, 8.0, 16, 28, 0.1, -0.1, 3),
    DriftingBubble(13.0, 10.0, 4, 22, -0.12, -0.08, 1),
    DriftingBubble(2.5, 12.0, 20, 26, 0.15, -0.05, 2),
    DriftingBubble(9.0, 13.5, 12, 20, 0.08, -0.15, 1),
    DriftingBubble(14.0, 5.5, 26, 18, -0.1, 0.1, 0),
    DriftingBubble(5.0, 6.0, 6, 14, 0.0, -0.2, 0),
)
"""The bubbles of the still loop (pixels and frames; each comes back every ``STILL_FRAMES``)."""


def _drifting(layer: Layer, bubble: DriftingBubble, frame: int, frames: int) -> None:
    """A bubble at ``frame`` of the loop: it grows a size every two frames, drifts, and pops in a ring of
    specks on its last frame."""
    age = (frame - bubble.born) % frames
    if age >= bubble.life:
        return
    x = bubble.x + bubble.drift_x * age
    y = bubble.y + bubble.drift_y * age
    if age == bubble.life - 1:
        cx, cy = math.floor(x), math.floor(y)
        for ox, oy in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
            layer.over(cx + ox, cy + oy, GLINT, 170)
        return
    paint_bubble(layer, Bubble(x, y, min(bubble.size, age // 2)), age / bubble.life)


def solution_still_frame(frame: int) -> Image.Image:
    """One frame of the still solution: two noise fields drifting against each other (a tile each per loop)
    make the water's tones, a third its milky clouds and a fourth a rainbow film line; bubbles drift and pop."""
    rng = random.Random(201)
    depth_a, depth_b = PeriodicNoise(rng, 3), PeriodicNoise(rng, 4)
    milk, film, hue = PeriodicNoise(rng, 3), PeriodicNoise(rng, 3), PeriodicNoise(rng, 2)
    swirl = PeriodicNoise(rng, 2)
    t = frame / STILL_FRAMES
    layer = Layer(BLOCK, BLOCK)
    cells = [[(x / BLOCK, y / BLOCK) for x in range(BLOCK)] for y in range(BLOCK)]
    paint_water(layer, WaterField(
        depth=[[0.5 + (depth_a.sample(u + t, v) * 0.55 + depth_b.sample(u, v - t) * 0.45 - 0.5) * 1.6
                for u, v in row] for row in cells],
        milk=[[milk.sample(u - t, v + t) for u, v in row] for row in cells],
        film=[[film.sample(u + t, v) for u, v in row] for row in cells],
        hue=[[hue.sample(u, v) * 1.5 + t for u, v in row] for row in cells],
        swirl=[[swirl.sample(u - t, v - t) > 0.45 for u, v in row] for row in cells]))
    for bubble in STILL_BUBBLES:
        _drifting(layer, bubble, frame, STILL_FRAMES)
    return layer.image()


def solution_still() -> Image.Image:
    """The still solution's animation strip."""
    return strip([solution_still_frame(frame) for frame in range(STILL_FRAMES)])


@dataclass(frozen=True)
class Streak:
    """A foam streak carried by the flow: column, where its head starts, length, and pixels moved per frame."""

    x: int
    y: int
    length: int
    speed: int


FLOW_STREAKS: tuple[Streak, ...] = (
    Streak(3, 2, 9, 2), Streak(10, 20, 6, 1), Streak(15, 11, 12, 2), Streak(21, 27, 7, 2),
    Streak(26, 6, 10, 1), Streak(30, 17, 5, 2), Streak(7, 25, 5, 1), Streak(18, 3, 4, 1),
    Streak(12, 30, 8, 2), Streak(24, 18, 4, 1),
)
"""Foam streaks of the flow (32-pixel tile; a speed of 1 or 2 pixels per frame loops in 32 frames)."""
FLOW_BUBBLES: tuple[tuple[float, float, int, int], ...] = (
    (5.0, 4.0, 2, 1), (12.5, 14.0, 1, 2), (19.0, 30.0, 0, 2), (24.0, 9.0, 1, 1),
    (28.5, 22.0, 2, 2), (1.5, 18.0, 0, 1), (9.0, 26.0, 0, 2), (16.5, 21.0, 1, 1),
    (30.0, 2.0, 0, 2), (22.0, 15.0, 0, 1),
)
"""Bubbles carried by the flow: x, y at the first frame, size, pixels per frame."""


def _streak(layer: Layer, streak: Streak, frame: int) -> None:
    """A foam streak: a white head, foam behind it and a tail of film that turns round the rainbow and breaks up
    in a dither, swaying a little as it goes."""
    head = streak.y + streak.speed * frame
    for step in range(streak.length):
        y = head - step
        x = streak.x + round(0.6 * math.sin(2 * math.pi * (y % FLOW) / FLOW * 2))
        share = step / streak.length
        if share < 0.5:
            layer.over(x + 1, y, WET_SHADE, 45)
        if share < 0.2:
            layer.over(x, y, FOAM_STREAK[2], 240)
        elif share < 0.5:
            layer.over(x, y, FOAM_STREAK[1], 220)
        elif not dither(x, y, (share - 0.5) / 0.5):
            layer.over(x, y, film_colour(streak.x / 13.0 + share, 0.3), 200)


def solution_flow_frame(frame: int) -> Image.Image:
    """One frame of the flowing solution (32 x 32): water streaked along the flow and scrolling toward +y (one
    tile per loop, its fine detail two), long film swirls, foam streaks and bubbles carried along."""
    rng = random.Random(301)
    depth, depth_fine = StretchedNoise(rng, 6, 2), StretchedNoise(rng, 12, 4)
    milk, film, hue = StretchedNoise(rng, 6, 3), StretchedNoise(rng, 5, 2), PeriodicNoise(rng, 2)
    t = frame / FLOW_FRAMES
    layer = Layer(FLOW, FLOW)
    cells = [[(x / FLOW, y / FLOW) for x in range(FLOW)] for y in range(FLOW)]
    paint_water(layer, WaterField(
        depth=[[0.5 + (depth.sample(u, v - t) * 0.6 + depth_fine.sample(u, v - 2 * t) * 0.4 - 0.5) * 1.7
                for u, v in row] for row in cells],
        milk=[[milk.sample(u, v - t) for u, v in row] for row in cells],
        film=[[film.sample(u, v - t) for u, v in row] for row in cells],
        hue=[[hue.sample(u, v - t) * 1.5 + 2 * t for u, v in row] for row in cells],
        swirl=[[True] * FLOW for _ in range(FLOW)]))
    for streak in FLOW_STREAKS:
        _streak(layer, streak, frame)
    for x0, y0, size, speed in FLOW_BUBBLES:
        y = y0 + speed * frame
        x = x0 + 0.7 * math.sin(2 * math.pi * frame / FLOW_FRAMES * 2 + y0)
        paint_bubble(layer, Bubble(x, y % FLOW, size), (x0 + y0) / 20.0 + t)
    return layer.image()


def solution_flow() -> Image.Image:
    """The flowing solution's animation strip."""
    return strip([solution_flow_frame(frame) for frame in range(FLOW_FRAMES)])


def solution_overlay() -> Image.Image:
    """The face seen through glass or leaves beside the solution: its water without the motion, calmer, a film
    line and a few resting bubbles."""
    rng = random.Random(401)
    depth, milk, film, hue = (PeriodicNoise(rng, 3), PeriodicNoise(rng, 3), PeriodicNoise(rng, 3),
                              PeriodicNoise(rng, 2))
    swirl = PeriodicNoise(rng, 2)
    layer = Layer(BLOCK, BLOCK)
    cells = [[(x / BLOCK, y / BLOCK) for x in range(BLOCK)] for y in range(BLOCK)]
    paint_water(layer, WaterField(
        depth=[[0.55 + (depth.sample(u, v) - 0.5) * 1.3 for u, v in row] for row in cells],
        milk=[[milk.sample(u, v) for u, v in row] for row in cells],
        film=[[film.sample(u, v) for u, v in row] for row in cells],
        hue=[[hue.sample(u, v) * 1.5 for u, v in row] for row in cells],
        swirl=[[swirl.sample(u, v) > 0.45 for u, v in row] for row in cells]))
    for bubble in (Bubble(4.5, 4.5, 2), Bubble(11.0, 10.0, 1), Bubble(13.0, 3.0, 0), Bubble(6.0, 13.0, 0)):
        paint_bubble(layer, bubble, (bubble.x + bubble.y) / 16.0)
    return layer.image()


# ---------------------------------------------------------------------------------------------------------------
# Bucket
# ---------------------------------------------------------------------------------------------------------------

BUCKET_OUTLINE: RGB = mix(SILVER, (20, 22, 32), 0.82)
BUCKET_METAL: tuple[RGB, ...] = (mix(SILVER, (20, 22, 32), 0.62), mix(SILVER, (20, 22, 32), 0.42),
                                 mix(SILVER, (20, 22, 32), 0.2), SILVER, mix(SILVER, (255, 255, 255), 0.55))
"""Iron, dark to light (the mod's cool silver)."""
RIM_CENTRE = (7.5, 5.5)
RIM_RADII = (6.4, 2.2)
BODY_BOTTOM = 15.3
BODY_BOTTOM_HALF = 4.4
"""The bucket's shape (pixels): the rim ellipse, how low the body reaches and how narrow it gets there."""
BAND_ROW = 10
"""The row of the riveted iron band round the body."""
SURFACE_GLINT = ((9, 5), (10, 5))
"""Where light glints on the solution in the bucket."""


def _in_rim(x: float, y: float, shrink: float = 0.0) -> bool:
    """Whether a point is inside the bucket's rim ellipse (made smaller by ``shrink`` pixels)."""
    rx, ry = RIM_RADII[0] - shrink, RIM_RADII[1] - shrink
    return ((x - RIM_CENTRE[0]) / rx) ** 2 + ((y - RIM_CENTRE[1]) / ry) ** 2 <= 1.0


def _body_half(y: float) -> float:
    """Half the width of the bucket's body at a height (it narrows toward the bottom)."""
    share = (y - RIM_CENTRE[1]) / (BODY_BOTTOM - RIM_CENTRE[1])
    return RIM_RADII[0] + (BODY_BOTTOM_HALF - RIM_RADII[0]) * share


def _in_body(x: float, y: float) -> bool:
    """Whether a point is on the body: below the rim's middle, inside the taper, above the rounded bottom."""
    if y < RIM_CENTRE[1] or y > BODY_BOTTOM:
        return False
    half = _body_half(y)
    if abs(x - RIM_CENTRE[0]) > half:
        return False
    bottom = BODY_BOTTOM - 1.5 + 0.8 * math.sqrt(max(0.0, 1.0 - ((x - RIM_CENTRE[0]) / half) ** 2))
    return y <= bottom


def soap_solution_bucket() -> Image.Image:
    """An iron bucket full of the soap solution: a tapered body lit from the left with a riveted band, the rim
    seen from a little above, the solution inside with a film swirl and a glint, two bubbles rising over the
    rim. Outlined like the game's items."""
    layer = Layer(BLOCK, BLOCK, wrap_x=False, wrap_y=False)
    shape: set[tuple[int, int]] = set()
    for y in range(BLOCK):
        for x in range(BLOCK):
            px, py = x + 0.5, y + 0.5
            if _in_rim(px, py) or _in_body(px, py):
                shape.add((x, y))
    for y in range(BLOCK):
        for x in range(BLOCK):
            if (x, y) not in shape:
                continue
            px, py = x + 0.5, y + 0.5
            if _in_rim(px, py, 1.0):
                depth = (py - (RIM_CENTRE[1] - RIM_RADII[1])) / (2 * RIM_RADII[1])
                tone = SOLUTION_TONES[3] if depth < 0.45 else SOLUTION_TONES[2]
                if abs(px - RIM_CENTRE[0] - 1.5) < 1.0 and depth >= 0.45:
                    tone = film_colour(px / 24.0 - 0.1, 0.2)
                layer.put(x, y, tone, 255)
            elif _in_rim(px, py):
                front = py > RIM_CENTRE[1]
                lean = (px - RIM_CENTRE[0]) / RIM_RADII[0]
                if front:
                    tone = BUCKET_METAL[4] if lean < -0.2 else BUCKET_METAL[3] if lean < 0.5 else BUCKET_METAL[2]
                else:
                    tone = BUCKET_METAL[1] if lean < 0.3 else BUCKET_METAL[0]
                layer.put(x, y, tone, 255)
            else:
                lean = (px - RIM_CENTRE[0]) / _body_half(py)
                tone = (BUCKET_METAL[4] if -0.75 < lean < -0.45 else BUCKET_METAL[3] if lean < -0.1
                        else BUCKET_METAL[2] if lean < 0.45 else BUCKET_METAL[1])
                if y == BAND_ROW:
                    tone = mix(tone, BUCKET_METAL[0], 0.5)
                layer.put(x, y, tone, 255)
    for x, y in ((3, BAND_ROW), (12, BAND_ROW)):
        if (x, y) in shape:
            layer.put(x, y, BUCKET_METAL[4] if x < 8 else BUCKET_METAL[3], 255)
    for x, y in SURFACE_GLINT:
        layer.put(x, y, GLINT, 255)
    for bubble, hue in ((Bubble(5.0, 3.0, 3), 0.1), (Bubble(11.0, 2.0, 1), 0.6)):
        _bucket_bubble(layer, shape, bubble, hue)
    _outline(layer, shape)
    return layer.image()


def _bucket_bubble(layer: Layer, shape: set[tuple[int, int]], bubble: Bubble, hue: float) -> None:
    """A bubble rising out of the bucket, solid where it stands against the background (so the icon keeps an
    opaque silhouette); its pixels join the silhouette."""
    sprite = Layer(BLOCK, BLOCK, wrap_x=False, wrap_y=False)
    paint_bubble(sprite, bubble, hue)
    image = sprite.image()
    for y in range(BLOCK):
        for x in range(BLOCK):
            red, green, blue, alpha = rgba_at(image, x, y)
            if alpha == 0:
                continue
            if (x, y) not in shape:
                layer.put(x, y, FILM_LIGHT, 255)
                shape.add((x, y))
            layer.over(x, y, (red, green, blue), alpha)


def rgba_at(image: Image.Image, x: int, y: int) -> RGBA:
    """The RGBA pixel of an RGBA image.

    Raises:
        ArtError: if the image is not RGBA.
    """
    pixel = image.getpixel((x, y))
    if not isinstance(pixel, tuple) or len(pixel) != 4:
        raise ArtError(f"expected an RGBA pixel, got {pixel!r}")
    red, green, blue, alpha = pixel
    return int(red), int(green), int(blue), int(alpha)


def _outline(layer: Layer, shape: set[tuple[int, int]]) -> None:
    """A one-pixel dark outline round a silhouette (sides and corners)."""
    ring = {(x + ox, y + oy) for x, y in shape for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1))} - shape
    for x, y in ring:
        if 0 <= x < BLOCK and 0 <= y < BLOCK:
            layer.put(x, y, BUCKET_OUTLINE, 255)


# ---------------------------------------------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------------------------------------------

TOP_MCMETA = {"animation": {"frametime": TOP_FRAME_TICKS, "interpolate": True}}
FLUID_MCMETA = {"animation": {"frametime": FLUID_FRAME_TICKS}}


def _mcmeta(data: Mapping[str, object]) -> str:
    """An animation's .mcmeta text."""
    return json.dumps(data, indent=2) + "\n"


def outputs(resources: Path) -> tuple[dict[Path, Image.Image], dict[Path, str]]:
    """Every image and text file this generator writes.

    Raises:
        ArtError: if a texture comes out at the wrong size, an overlay hides its block, or the fluid is not
            see-through.
    """
    textures = resources / "assets" / MOD_ID / "textures"
    block = textures / "block"
    images: dict[Path, Image.Image] = {}
    texts: dict[Path, str] = {}
    for material in MATERIALS:
        images[block / f"soapy_overlay_{material.name}.png"] = soapy_side(material)
        top = block / f"soapy_overlay_{material.name}_top.png"
        images[top] = soapy_top(material)
        texts[top.with_name(top.name + ".mcmeta")] = _mcmeta(TOP_MCMETA)
    still, flow = block / "soap_solution_still.png", block / "soap_solution_flow.png"
    images[still] = solution_still()
    images[flow] = solution_flow()
    texts[still.with_name(still.name + ".mcmeta")] = _mcmeta(FLUID_MCMETA)
    texts[flow.with_name(flow.name + ".mcmeta")] = _mcmeta(FLUID_MCMETA)
    images[block / "soap_solution_overlay.png"] = solution_overlay()
    images[textures / "item" / "soap_solution_bucket.png"] = soap_solution_bucket()
    _validate(images)
    return images, texts


def expected_size(path: Path) -> tuple[int, int]:
    """The size a texture must have, by its name."""
    if path.stem.startswith("soapy_overlay_") and path.stem.endswith("_top"):
        return BLOCK, BLOCK * TOP_FRAMES
    if path.stem == "soap_solution_still":
        return BLOCK, BLOCK * STILL_FRAMES
    if path.stem == "soap_solution_flow":
        return FLOW, FLOW * FLOW_FRAMES
    return BLOCK, BLOCK


def _validate(images: dict[Path, Image.Image]) -> None:
    """Checks sizes, that overlays leave their block visible and that the fluid is translucent.

    Raises:
        ArtError: describing the first problem found.
    """
    for path, image in images.items():
        wanted = expected_size(path)
        if image.size != wanted:
            raise ArtError(f"{path.name} is {image.size}, should be {wanted}")
        alphas = image.getchannel("A").tobytes()
        mean = sum(alphas) / len(alphas)
        clear = sum(1 for alpha in alphas if alpha < OVERLAY_CLEAR_ALPHA) / len(alphas)
        if path.stem.startswith("soapy_overlay_") and (mean > OVERLAY_MAX_MEAN_ALPHA
                                                       or clear < OVERLAY_MIN_CLEAR_SHARE):
            raise ArtError(f"{path.name} covers its block too much (mean alpha {mean:.0f}, "
                           f"{clear:.0%} nearly clear)")
        if path.parent.name == "block" and path.stem.startswith("soap_solution_"):
            lowest, highest = FLUID_MEAN_ALPHA
            if not lowest <= mean <= highest:
                raise ArtError(f"{path.name} should be see-through like water (mean alpha {mean:.0f})")


def _stand_in(material: SoapyMaterial) -> Image.Image:
    """A stand-in for the vanilla texture of a material (preview only): stepped noise in its tones, with
    cells for cobbles and pebbles and bands for layered rock."""
    image = Image.new("RGBA", (BLOCK, BLOCK))
    coarse, fine = noise_field(material.seed + 500, 4), noise_field(material.seed + 501, 8)
    rng = random.Random(material.seed + 502)
    centres = [(rng.uniform(0, BLOCK), rng.uniform(0, BLOCK)) for _ in range(5 if material.name == "cobblestone"
                                                                              else 14)]
    tones = material.stand_in
    for y in range(BLOCK):
        for x in range(BLOCK):
            u, v = x / BLOCK, y / BLOCK
            value = coarse.sample(u, v) * 0.5 + fine.sample(u, v) * 0.5
            if material.surface is Surface.LAYERS:
                value = value * 0.6 + 0.4 * (0.5 + 0.5 * math.sin(2 * math.pi * v * 4))
            index = min(len(tones) - 1, int(value * len(tones)))
            if material.surface in (Surface.COBBLES, Surface.PEBBLES):
                ranked = sorted(math.hypot(wrapped_delta(x + 0.5, cx, BLOCK), wrapped_delta(y + 0.5, cy, BLOCK))
                                for cx, cy in centres)
                if ranked[1] - ranked[0] < 0.9:
                    index = 0
            if material.surface is Surface.GRAINS and (x * 7 + y * 13) % 11 == 0:
                index = max(0, index - 1)
            image.putpixel((x, y), (*tones[index], 255))
    return image


def _frame(image: Image.Image, index: int, size: int) -> Image.Image:
    """Frame ``index`` of an animation strip of square ``size`` frames."""
    return image.crop((0, index * size, size, (index + 1) * size))


def _tiled(image: Image.Image, across: int, down: int) -> Image.Image:
    """An image repeated ``across`` x ``down`` times."""
    result = Image.new("RGBA", (image.width * across, image.height * down))
    for ty in range(down):
        for tx in range(across):
            result.paste(image, (tx * image.width, ty * image.height))
    return result


def _checker(size: tuple[int, int], cell: int) -> Image.Image:
    """A grey checkerboard, to judge transparency."""
    image = Image.new("RGBA", size)
    draw = ImageDraw.Draw(image)
    for y in range(0, size[1], cell):
        for x in range(0, size[0], cell):
            shade = 92 if (x // cell + y // cell) % 2 else 140
            draw.rectangle((x, y, x + cell - 1, y + cell - 1), fill=(shade, shade, shade, 255))
    return image


def _over(base: Image.Image, top: Image.Image) -> Image.Image:
    """``top`` composited over ``base``."""
    result = base.copy()
    result.alpha_composite(top)
    return result


def _big(image: Image.Image, scale: int) -> Image.Image:
    """An image enlarged with hard pixels."""
    return image.resize((image.width * scale, image.height * scale), Image.Resampling.NEAREST)


def contact_sheet(images: dict[Path, Image.Image]) -> Image.Image:
    """A preview: for each material its stand-in plain, with the side and top overlays at 8x, both tiled 2 x 2 to
    show seams and the overlays alone on a checkerboard; then the fluid's frames over a sand stand-in and a
    checkerboard, its overlay, and the bucket."""
    by_stem = {path.stem: image for path, image in images.items()}
    cell, gap, label_width = 128, 8, 120
    background = (30, 30, 36, 255)
    rows: list[Image.Image] = []

    def row_of(label: str, pictures: list[Image.Image]) -> Image.Image:
        width = label_width + sum(picture.width + gap for picture in pictures)
        height = max(picture.height for picture in pictures) + gap * 2
        row = Image.new("RGBA", (width, height), background)
        left = label_width
        for picture in pictures:
            row.paste(picture, (left, gap))
            left += picture.width + gap
        ImageDraw.Draw(row).text((6, height // 2 - 6), label, fill=(230, 230, 240, 255))
        return row

    header = Image.new("RGBA", (label_width + 7 * (cell + gap), 20), background)
    for index, title in enumerate(("stand-in", "side", "top (frame 0)", "side 2x2", "top 2x2", "side overlay",
                                   "top overlay")):
        ImageDraw.Draw(header).text((label_width + index * (cell + gap) + 4, 4), title, fill=(200, 200, 210, 255))
    rows.append(header)
    for material in MATERIALS:
        plain = _stand_in(material)
        side = by_stem[f"soapy_overlay_{material.name}"]
        top = _frame(by_stem[f"soapy_overlay_{material.name}_top"], 0, BLOCK)
        rows.append(row_of(material.name, [
            _big(plain, 8), _big(_over(plain, side), 8), _big(_over(plain, top), 8),
            _big(_tiled(_over(plain, side), 2, 2), 4), _big(_tiled(_over(plain, top), 2, 2), 4),
            _over(_checker((cell, cell), 16), _big(side, 8)), _over(_checker((cell, cell), 16), _big(top, 8)),
        ]))
    sand = _stand_in(MATERIALS[1])
    still = by_stem["soap_solution_still"]
    rows.append(row_of("still on sand", [_big(_over(sand, _frame(still, index, BLOCK)), 4)
                                         for index in range(0, STILL_FRAMES, 4)]))
    rows.append(row_of("still checker", [_over(_checker((64, 64), 16), _big(_frame(still, index, BLOCK), 4))
                                         for index in range(0, STILL_FRAMES, 4)]))
    flow = by_stem["soap_solution_flow"]
    rows.append(row_of("flow on sand", [_big(_over(_tiled(sand, 2, 2), _frame(flow, index, FLOW)), 4)
                                        for index in range(0, FLOW_FRAMES, 8)]
                       + [_big(_over(_tiled(sand, 4, 4), _tiled(_frame(flow, 0, FLOW), 2, 2)), 2)]))
    overlay = by_stem["soap_solution_overlay"]
    bucket = by_stem["soap_solution_bucket"]
    rows.append(row_of("overlay, bucket", [
        _big(_over(sand, overlay), 8), _over(_checker((cell, cell), 16), _big(overlay, 8)),
        _over(Image.new("RGBA", (cell, cell), (139, 139, 139, 255)), _big(bucket, 8)),
        _over(Image.new("RGBA", (cell, cell), (198, 198, 198, 255)), _big(bucket, 8)),
        _over(Image.new("RGBA", (32, 32), (139, 139, 139, 255)), _big(bucket, 2)),
        _over(Image.new("RGBA", (16, 16), (139, 139, 139, 255)), bucket),
    ]))
    sheet = Image.new("RGBA", (max(row.width for row in rows), sum(row.height for row in rows)), background)
    top_edge = 0
    for row in rows:
        sheet.paste(row, (0, top_edge))
        top_edge += row.height
    return sheet


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Draw the soapy block overlays and the soap solution fluid.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    parser.add_argument("--check", action="store_true", help="only check that the files on disk are up to date")
    parser.add_argument("--sheet", type=Path, help="also write a preview sheet to this PNG")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    try:
        images, texts = outputs(args.resources)
    except ArtError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    try:
        if args.sheet is not None:
            args.sheet.parent.mkdir(parents=True, exist_ok=True)
            contact_sheet(images).save(args.sheet)
        if args.check:
            problems = []
            for path, image in images.items():
                if not path.exists():
                    problems.append(f"missing: {path}")
                    continue
                with Image.open(path) as shipped:
                    if shipped.size != image.size or shipped.convert("RGBA").tobytes() != image.tobytes():
                        problems.append(f"out of date: {path}")
            for path, text in texts.items():
                if not path.exists() or path.read_text(encoding="utf-8") != text:
                    problems.append(f"out of date: {path}")
            for problem in problems:
                print(problem, file=sys.stderr)
            return 1 if problems else 0
        for path, image in images.items():
            path.parent.mkdir(parents=True, exist_ok=True)
            image.save(path)
        for path, text in texts.items():
            path.write_text(text, encoding="utf-8")
    except OSError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {len(images)} textures")
    return 0


if __name__ == "__main__":
    sys.exit(main())
