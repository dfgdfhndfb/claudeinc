#!/usr/bin/env python3
"""The block and interface textures of the ultimate abilities.

Blocks (16 x 16, every one tiling without a seam; ``textures/block``):

* ``bubble_stone`` - stone washed with a soap film, bubbles caught in it;
* ``foamy_ground`` and ``foamy_ground_top`` - earth under a cap of foam that drips over the edge, and the foam;
* ``hardened_bubble`` - a set rainbow shell of fused bubble cells, partly transparent;
* ``rainbow_foam`` - foam whose colours run round the rainbow (an animated strip of ``RAINBOW_FRAMES`` frames);
* ``wet_soap`` - wet soap with streaks of light and a few bubbles, partly transparent.

The selection screen (``textures/gui/ultimate``): the two abilities' pictures (128 x 80: the bubble meteor over the
marked ground, the dark singularity in its rings), a bubble, a soft glow, a thin ring, a spark (white, for tinting)
and a 9-slice frame (32 x 32, 8-pixel corners, a soap-rainbow rim round a dark see-through middle).

Pixel art in the mod's soap palette (the puddle's blues and the bubbles' film tints of ``generate_textures``):
stepped shading, dithering only at soft edges, no airbrushed gradients except in the glow, which is meant soft.
Everything is deterministic.

Usage:
    python3 tools/ultimate_art.py [--resources DIR] [--check] [--sheet PNG]
"""

from __future__ import annotations

import argparse
import json
import math
import random
import sys
from pathlib import Path
from typing import Callable

from PIL import Image, ImageDraw

from generate_textures import PUDDLE_OUTLINE, PUDDLE_SOAP, PUDDLE_SOAP_LIGHT, PeriodicNoise, film_tint

MOD_ID = "bubblegun"
DEFAULT_RESOURCES = Path("src/main/resources")

RGB = tuple[int, int, int]
RGBA = tuple[int, int, int, int]

BLOCK = 16
"""Block textures are 16 x 16."""
RAINBOW_FRAMES = 12
"""Frames of the rainbow foam's colour cycle."""
RAINBOW_FRAME_TICKS = 3
"""Game ticks each rainbow foam frame shows (interpolated, so the colours flow)."""
ART_SIZE = (128, 80)
"""The abilities' pictures on the selection screen."""
FRAME_SIZE = 32
FRAME_CORNER = 8
"""The 9-slice frame and the size of its corners (the code stretches what is between them)."""

BAYER4 = ((0, 8, 2, 10), (12, 4, 14, 6), (3, 11, 1, 9), (15, 7, 13, 5))
"""Ordered dither: soft transitions drawn as patterns of whole pixels."""


class ArtError(ValueError):
    """A texture that could not be drawn as described."""


# ---------------------------------------------------------------------------------------------------------------
# Colour helpers
# ---------------------------------------------------------------------------------------------------------------

def mix(start: RGB | RGBA, end: RGB | RGBA, amount: float) -> RGB:
    """A colour between two (``amount`` 0 is the first, 1 the second)."""
    amount = max(0.0, min(1.0, amount))
    return tuple(round(a + (b - a) * amount) for a, b in zip(start[:3], end[:3]))  # type: ignore[return-value]


def rgba(colour: RGB | RGBA, alpha: int = 255) -> RGBA:
    """An RGB colour with an alpha."""
    return (colour[0], colour[1], colour[2], max(0, min(255, alpha)))


def dither(x: int, y: int, amount: float) -> bool:
    """Whether a pixel takes the second of two colours at ``amount`` (0..1) of an ordered dither."""
    return amount > (BAYER4[y % 4][x % 4] + 0.5) / 16.0


def wrap_distance(ax: float, ay: float, bx: float, by: float, size: int = BLOCK) -> float:
    """Distance between two points on a tile that wraps round (so shapes cross its edges without a seam)."""
    dx = abs(ax - bx) % size
    dy = abs(ay - by) % size
    return math.hypot(min(dx, size - dx), min(dy, size - dy))


def noise_field(seed: int, cells: int) -> PeriodicNoise:
    """Smooth value noise repeating every tile."""
    return PeriodicNoise(random.Random(seed), cells)


def stepped(value: float, tones: tuple[RGB, ...], x: int, y: int) -> RGB:
    """One of a few flat tones for a value in 0..1, neighbouring tones dithered where the value falls between."""
    position = max(0.0, min(0.999, value)) * (len(tones) - 1)
    index = int(position)
    fraction = position - index
    if index + 1 < len(tones) and dither(x, y, (fraction - 0.35) / 0.3):
        return tones[index + 1]
    return tones[index]


# ---------------------------------------------------------------------------------------------------------------
# Blocks
# ---------------------------------------------------------------------------------------------------------------

STONE_TONES: tuple[RGB, ...] = ((88, 94, 108), (110, 116, 130), (128, 134, 148), (148, 154, 168), (166, 172, 186))
"""Stone with a cool soap-blue cast, dark to light."""
SOAP_RIM: RGB = PUDDLE_SOAP_LIGHT
SOAP_DEEP: RGB = (52, 138, 184)
FOAM_TONES: tuple[RGB, ...] = ((158, 176, 204), (192, 206, 226), (222, 232, 244), (246, 250, 255))
"""Foam: cool shadow to white."""
DIRT_TONES: tuple[RGB, ...] = ((86, 60, 42), (106, 76, 52), (124, 90, 62), (146, 106, 74))
"""Earth, dark to light (close to the game's dirt)."""


def _embedded_bubble(image: Image.Image, cx: float, cy: float, radius: float) -> None:
    """A bubble caught in stone: a dark rim of stone round it, its soap-film ring and dark inside, a glint."""
    for y in range(BLOCK):
        for x in range(BLOCK):
            distance = wrap_distance(x + 0.5, y + 0.5, cx, cy)
            if distance <= radius - 0.9:
                colour = mix(SOAP_DEEP, PUDDLE_SOAP, 0.3 if (y + 0.5) < cy else 0.0)
                image.putpixel((x, y), rgba(colour))
            elif distance <= radius:
                image.putpixel((x, y), rgba(mix(SOAP_RIM, film_tint((x + y) / 12.0), 0.35)))
            elif distance <= radius + 0.8 and (x + 0.5 - cx) + (y + 0.5 - cy) > 0:
                image.putpixel((x, y), rgba(STONE_TONES[0]))
    if radius >= 2.0:
        glint_x = int(math.floor(cx - radius * 0.35)) % BLOCK
        glint_y = int(math.floor(cy - radius * 0.35)) % BLOCK
        image.putpixel((glint_x, glint_y), (255, 255, 255, 255))


def bubble_stone() -> Image.Image:
    """Stone with a soap film running over it in streaks of rainbow and bubbles caught inside."""
    image = Image.new("RGBA", (BLOCK, BLOCK))
    coarse, fine, film = noise_field(31, 4), noise_field(32, 8), noise_field(33, 3)
    for y in range(BLOCK):
        for x in range(BLOCK):
            u, v = x / BLOCK, y / BLOCK
            value = coarse.sample(u, v) * 0.65 + fine.sample(u, v) * 0.35
            colour = stepped(value, STONE_TONES, x, y)
            sheen = film.sample(u, v)
            if sheen > 0.62:
                tint = mix(film_tint(u * 0.7 + v * 0.5), PUDDLE_SOAP_LIGHT, 0.3)
                colour = mix(colour, tint, 0.45 if sheen > 0.7 else 0.25)
            image.putpixel((x, y), rgba(colour))
    for cx, cy, radius in ((5.0, 5.0, 3.0), (12.0, 11.0, 2.3), (3.5, 13.0, 1.5)):
        _embedded_bubble(image, cx, cy, radius)
    return image


def _foam(x: int, y: int, lumps: PeriodicNoise, detail: PeriodicNoise) -> float:
    """How lit the foam is at a pixel, 0..1: lumps lit from the top left, shaded below and right."""
    u, v = x / BLOCK, y / BLOCK
    here = lumps.sample(u, v)
    below = lumps.sample(u + 1.0 / BLOCK, v + 1.0 / BLOCK)
    return max(0.0, min(1.0, 0.55 + (here - below) * 4.0 + (detail.sample(u, v) - 0.5) * 0.5))


FOAM_HOLES = ((3.5, 6.5, 1.1), (10.5, 3.5, 0.9), (12.5, 12.5, 1.2), (6.5, 12.0, 0.8))
"""Bubble holes in the foam (centre and radius, pixels)."""


def foam_pixel(x: int, y: int, lumps: PeriodicNoise, detail: PeriodicNoise) -> RGB:
    """Foam's colour at a pixel of a tile: stepped lit lumps with bubble holes."""
    for cx, cy, radius in FOAM_HOLES:
        distance = wrap_distance(x + 0.5, y + 0.5, cx, cy)
        if distance <= radius:
            return FOAM_TONES[0] if (y + 0.5) > cy else FOAM_TONES[1]
        if distance <= radius + 0.7 and (y + 0.5) < cy:
            return FOAM_TONES[3]
    return stepped(_foam(x, y, lumps, detail), FOAM_TONES, x, y)


def foamy_ground_top() -> Image.Image:
    """The cap of foam: lumps lit from the top left, cool shadows, bubble holes and a few specks of film."""
    image = Image.new("RGBA", (BLOCK, BLOCK))
    lumps, detail = noise_field(41, 4), noise_field(42, 8)
    for y in range(BLOCK):
        for x in range(BLOCK):
            image.putpixel((x, y), rgba(foam_pixel(x, y, lumps, detail)))
    for x, y in ((8, 8), (1, 14), (14, 6)):
        image.putpixel((x, y), rgba(mix(film_tint((x + y) / 10.0), (255, 255, 255), 0.25)))
    return image


DRIPS = ((3, 3), (4, 4), (9, 2), (12, 5), (13, 4))
"""Foam drips over the side: column and how far below the cap they hang, pixels (two columns make a wide
drip)."""
WET_TIP: RGB = (196, 236, 250)
"""The wet, soapy end of a drip."""


def foamy_ground() -> Image.Image:
    """The side: earth under a cap of foam whose wavy lower edge drips down the block."""
    image = Image.new("RGBA", (BLOCK, BLOCK))
    lumps, detail = noise_field(41, 4), noise_field(42, 8)
    earth, grain = noise_field(43, 4), noise_field(44, 8)
    for y in range(BLOCK):
        for x in range(BLOCK):
            u, v = x / BLOCK, y / BLOCK
            value = earth.sample(u, v) * 0.6 + grain.sample(u, v) * 0.4
            image.putpixel((x, y), rgba(stepped(value, DIRT_TONES, x, y)))
    for x in range(BLOCK):
        edge = 4.0 + 0.9 * math.sin(2 * math.pi * x / BLOCK * 2.0) + 0.6 * math.sin(2 * math.pi * x / BLOCK * 3.0 + 1)
        drip = dict(DRIPS).get(x, 0)
        bottom = int(round(edge)) + drip
        for y in range(bottom):
            colour = foam_pixel(x, y, lumps, detail)
            if drip and y == bottom - 1:
                colour = WET_TIP
            elif drip and y >= int(round(edge)):
                colour = FOAM_TONES[2] if (x, y) != (x, bottom - 2) else FOAM_TONES[1]
            elif y == bottom - 1:
                colour = FOAM_TONES[0]
            image.putpixel((x, y), rgba(colour))
        if bottom < BLOCK:
            shadow = image.getpixel((x, bottom))
            image.putpixel((x, bottom), rgba(mix(shadow, DIRT_TONES[0], 0.6)))
    return image


def _cells(points: tuple[tuple[float, float], ...], x: float, y: float) -> tuple[float, float, int]:
    """The nearest and second-nearest wrapped distances to a set of cell centres, and the nearest's index."""
    ranked = sorted((wrap_distance(x, y, px, py), index) for index, (px, py) in enumerate(points))
    return ranked[0][0], ranked[1][0], ranked[0][1]


HARDENED_CELLS = ((3.0, 3.5), (10.5, 2.0), (7.0, 9.0), (14.0, 9.5), (2.5, 13.0), (11.0, 14.5))
"""Centres of the fused bubble cells of the hardened shell (pixels; the tile wraps)."""


def hardened_bubble() -> Image.Image:
    """A set rainbow shell: fused bubble cells, their walls bright and nearly opaque, their middles a faint film
    you can see through, each with a glint at its upper left."""
    image = Image.new("RGBA", (BLOCK, BLOCK))
    for y in range(BLOCK):
        for x in range(BLOCK):
            first, second, cell = _cells(HARDENED_CELLS, x + 0.5, y + 0.5)
            wall = second - first
            tint = film_tint(cell * 0.23 + (x + y) / 40.0)
            if wall < 1.0:
                image.putpixel((x, y), rgba(mix(SOAP_RIM, tint, 0.35), 225))
            elif wall < 2.0:
                image.putpixel((x, y), rgba(mix(PUDDLE_SOAP, tint, 0.5), 160))
            else:
                image.putpixel((x, y), rgba(mix(PUDDLE_SOAP, tint, 0.8), 95 if not dither(x, y, 0.25) else 120))
    for cx, cy in HARDENED_CELLS:
        for dx, dy in ((-1.6, -1.6), (-0.6, -2.0)):
            gx, gy = int(math.floor(cx + dx)) % BLOCK, int(math.floor(cy + dy)) % BLOCK
            image.putpixel((gx, gy), (255, 255, 255, 235))
    return image


def rainbow_foam_frame(frame: int) -> Image.Image:
    """One frame of the rainbow foam: the foam's light and shade, its colour running round the rainbow."""
    image = Image.new("RGBA", (BLOCK, BLOCK))
    lumps, detail = noise_field(51, 4), noise_field(52, 8)
    hues = noise_field(53, 2)
    phase = frame / RAINBOW_FRAMES
    for y in range(BLOCK):
        for x in range(BLOCK):
            shade = foam_pixel(x, y, lumps, detail)
            light = FOAM_TONES.index(shade) / (len(FOAM_TONES) - 1) if shade in FOAM_TONES else 0.5
            tint = film_tint(hues.sample(x / BLOCK, y / BLOCK) * 1.5 + phase)
            colour = mix(mix(tint, (255, 255, 255), 0.1 + 0.45 * light), (96, 104, 160), (1.0 - light) * 0.55)
            image.putpixel((x, y), rgba(colour))
    return image


def rainbow_foam() -> Image.Image:
    """The rainbow foam's frames stacked top to bottom (a Minecraft animation strip)."""
    strip = Image.new("RGBA", (BLOCK, BLOCK * RAINBOW_FRAMES))
    for frame in range(RAINBOW_FRAMES):
        strip.paste(rainbow_foam_frame(frame), (0, frame * BLOCK))
    return strip


def wet_soap() -> Image.Image:
    """Wet soap: a pale translucent bar surface, streaks of light where water runs over it, soft pockets of film
    and a few tiny bubbles."""
    image = Image.new("RGBA", (BLOCK, BLOCK))
    body, film = noise_field(61, 4), noise_field(62, 3)
    tones: tuple[RGB, ...] = ((150, 190, 222), (178, 214, 238), (204, 230, 246), (226, 242, 252))
    for y in range(BLOCK):
        for x in range(BLOCK):
            u, v = x / BLOCK, y / BLOCK
            colour = stepped(body.sample(u, v), tones, x, y)
            if film.sample(u, v) > 0.64:
                colour = mix(colour, film_tint(u * 0.6 + v * 0.4 + 0.3), 0.35)
            alpha = 205 if dither(x, y, 0.3) else 220
            image.putpixel((x, y), rgba(colour, alpha))
    for start_x, start_y, length in ((2, 1, 5), (9, 4, 6), (13, 10, 4), (5, 9, 4)):
        for step in range(length):
            x = (start_x + step // 2) % BLOCK
            y = (start_y + step) % BLOCK
            image.putpixel((x, y), (255, 255, 255, 240 if step < length - 1 else 200))
    for x, y in ((11, 1), (3, 13), (14, 7)):
        for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            image.putpixel(((x + ox) % BLOCK, (y + oy) % BLOCK), rgba(SOAP_RIM, 235))
        image.putpixel((x, y), rgba(PUDDLE_SOAP, 150))
        image.putpixel(((x - 1) % BLOCK, (y - 1) % BLOCK), (255, 255, 255, 245))
    return image


# ---------------------------------------------------------------------------------------------------------------
# Interface
# ---------------------------------------------------------------------------------------------------------------

def _band_fill(image: Image.Image, stops: tuple[tuple[float, RGB], ...], top: int, bottom: int) -> None:
    """Fills rows ``top``..``bottom`` with colour bands between ``stops`` (position 0..1, colour), dithered at
    each band's edge."""
    height = max(1, bottom - top)
    for y in range(top, bottom):
        t = (y - top) / height
        for index in range(len(stops) - 1):
            start, end = stops[index], stops[index + 1]
            if start[0] <= t <= end[0]:
                local = (t - start[0]) / max(1e-6, end[0] - start[0])
                steps = 4
                level = int(local * steps)
                fraction = local * steps - level
                for x in range(image.width):
                    chosen = level + (1 if dither(x, y, fraction) else 0)
                    image.putpixel((x, y), rgba(mix(start[1], end[1], min(1.0, chosen / steps))))
                break


def _disc(image: Image.Image, cx: float, cy: float, radius: float, colour: Callable[[int, int, float], RGBA | None]
          ) -> None:
    """Paints every pixel within ``radius`` of a centre with what ``colour`` gives for it (None leaves it)."""
    for y in range(max(0, int(cy - radius - 1)), min(image.height, int(cy + radius + 2))):
        for x in range(max(0, int(cx - radius - 1)), min(image.width, int(cx + radius + 2))):
            distance = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
            if distance <= radius:
                chosen = colour(x, y, distance)
                if chosen is not None:
                    blend(image, x, y, chosen)


def blend(image: Image.Image, x: int, y: int, colour: RGBA) -> None:
    """Lays a colour over a pixel by its alpha."""
    if not (0 <= x < image.width and 0 <= y < image.height):
        return
    under = image.getpixel((x, y))
    alpha = colour[3] / 255.0
    mixed = mix(under, colour, alpha)
    image.putpixel((x, y), rgba(mixed, max(under[3], colour[3])))


def _jagged(image: Image.Image, rng: random.Random, x: float, y: float, angle: float, length: int,
            colour: RGBA, glow: RGBA) -> None:
    """A jagged crack of light from a point (degrees, y down)."""
    for step in range(length):
        if step % 3 == 0:
            angle += rng.uniform(-40.0, 40.0)
        x += math.cos(math.radians(angle))
        y -= math.sin(math.radians(angle))
        for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            blend(image, int(x) + ox, int(y) + oy, glow)
        blend(image, int(x), int(y), colour)


def _bubble_icon(image: Image.Image, cx: float, cy: float, radius: float, fill_alpha: int = 60) -> None:
    """A soap bubble as the mod draws them: a dark outline, a film rim running round the rainbow, a faint middle
    and a glint at the upper left."""
    def paint(x: int, y: int, distance: float) -> RGBA | None:
        angle = math.atan2(y + 0.5 - cy, x + 0.5 - cx)
        if distance > radius - 1.0:
            return rgba(PUDDLE_OUTLINE, 230)
        if distance > radius - 2.0:
            return rgba(mix(film_tint(angle / (2 * math.pi)), (255, 255, 255), 0.2), 235)
        return rgba(mix(PUDDLE_SOAP_LIGHT, film_tint(angle / (2 * math.pi) + 0.5), 0.3), fill_alpha)
    _disc(image, cx, cy, radius, paint)
    gx, gy = cx - radius * 0.45, cy - radius * 0.45
    _disc(image, gx, gy, max(0.8, radius * 0.18), lambda x, y, d: (255, 255, 255, 240))


def apocalypse_art() -> Image.Image:
    """Bubble Apocalypse on the selection screen: a dusk sky, the rainbow bubble meteor with its trail and swarm
    falling on a glowing mark on dark ground."""
    width, height = ART_SIZE
    image = Image.new("RGBA", (width, height))
    _band_fill(image, ((0.0, (20, 16, 52)), (0.45, (56, 38, 112)), (0.8, (124, 74, 150)), (1.0, (214, 128, 170))),
               0, height)
    rng = random.Random(71)
    for _ in range(26):
        x, y = rng.randrange(width), rng.randrange(int(height * 0.55))
        image.putpixel((x, y), rgba((230, 236, 255), rng.choice((150, 200, 255))))
    cx, cy, radius = 76.0, 27.0, 16.5
    for step in range(40):
        t = step / 39
        tx, ty = cx + 6.0 + t * 44.0, cy - 6.0 - t * 26.0
        trail_radius = radius * (0.75 - 0.6 * t)
        _disc(image, tx, ty, trail_radius, lambda x, y, d, t=t: rgba(mix((154, 244, 255), (200, 155, 255), t),
                                                                       int(46 * (1.0 - t))))
    for index in range(12):
        t = index / 11
        bx = min(width - 4.0, cx + 14.0 + t * 34.0 + rng.uniform(-5.0, 5.0))
        by = max(4.0, cy - 10.0 - t * 18.0 + rng.uniform(-5.0, 5.0))
        _bubble_icon(image, bx, by, 2.6 - 1.2 * t, fill_alpha=50)
    for _ in range(16):
        t = rng.random()
        image.putpixel((min(width - 1, int(cx + 10.0 + t * 40.0 + rng.uniform(-5.0, 5.0))),
                        max(0, int(cy - 8.0 - t * 24.0 + rng.uniform(-5.0, 5.0)))), (255, 255, 255, 230))
    ground = height - 14
    for x in range(width):
        top = ground + int(round(2.0 * math.sin(x / 9.0) + 1.5 * math.sin(x / 4.3 + 1.0)))
        for y in range(top, height):
            depth = (y - top) / max(1, height - top)
            image.putpixel((x, y), rgba(mix((52, 40, 80), (24, 18, 40), depth)))
        image.putpixel((x, top), rgba((90, 74, 130)))
    mark_x, mark_y = 56.0, ground + 6.0
    for y in range(ground - 3, height):
        for x in range(width):
            ellipse = math.hypot((x + 0.5 - mark_x) / 26.0, (y + 0.5 - mark_y) / 4.5)
            if abs(ellipse - 1.0) < 0.12:
                blend(image, x, y, (154, 244, 255, 230))
            elif abs(ellipse - 0.62) < 0.12:
                blend(image, x, y, (255, 159, 224, 200))
            elif ellipse < 1.3 and dither(x, y, 1.3 - ellipse):
                blend(image, x, y, (154, 244, 255, 70))
    for ray in range(-3, 4):
        for y in range(int(mark_y) - 22, int(mark_y)):
            x = int(mark_x + ray * 3 + (mark_y - y) * ray * 0.15)
            if (y + ray) % 3 != 0:
                blend(image, x, y, (200, 250, 255, 40))

    def meteor(x: int, y: int, distance: float) -> RGBA:
        angle = math.atan2(y + 0.5 - cy, x + 0.5 - cx)
        film = film_tint(angle / (2 * math.pi) + distance / 30.0)
        if distance > radius - 1.0:
            return rgba(PUDDLE_OUTLINE, 235)
        if distance > radius - 3.0:
            return rgba(mix(film, (255, 255, 255), 0.15), 240)
        swirl = math.sin(distance * 0.8 + angle * 3.0)
        return rgba(mix((120, 200, 240), film, 0.4 + 0.2 * swirl), 120 if swirl < 0.4 else 150)
    _disc(image, cx, cy, radius + 4.0,
          lambda x, y, d: (154, 244, 255, 110) if d > radius and dither(x, y, (radius + 4.0 - d) / 5.0) else None)
    for bx, by, size in ((cx - 21.0, cy + 6.0, 2.2), (cx - 15.0, cy + 17.0, 1.6), (cx + 4.0, cy + 21.0, 1.8),
                         (cx - 24.0, cy - 8.0, 1.4), (cx + 21.0, cy + 9.0, 1.5)):
        _bubble_icon(image, bx, by, size, fill_alpha=50)
    _disc(image, cx, cy, radius, meteor)
    for ring_radius, colour in ((6.5, (255, 212, 90)), (4.0, (255, 159, 224))):
        _disc(image, cx + 1.0, cy + 1.0, ring_radius,
              lambda x, y, d, r=ring_radius, c=colour: rgba(c, 220) if d > r - 1.0 else None)
    _disc(image, cx + 1.0, cy + 1.0, 2.0, lambda x, y, d: (255, 255, 255, 255))
    for angle, length in ((200.0, 9), (300.0, 8), (60.0, 7)):
        _jagged(image, rng, cx + 1.0, cy + 1.0, angle, length, (255, 255, 255, 255), (255, 159, 224, 110))
    for step in range(18):
        angle = math.radians(140 + step * 4.5)
        x = int(cx + (radius - 4.0) * math.cos(angle))
        y = int(cy - (radius - 4.0) * math.sin(angle))
        blend(image, x, y, (255, 255, 255, 230))
    return image


def singularity_art() -> Image.Image:
    """Abyssal Singularity on the selection screen: a black sphere rimmed in turquoise and pink inside tilted
    rings, bubbles spiralling in, rainbow rifts, light and rock being pulled from the ground."""
    width, height = ART_SIZE
    image = Image.new("RGBA", (width, height))
    cx, cy, radius = 64.0, 36.0, 13.0
    for y in range(height):
        for x in range(width):
            distance = math.hypot((x + 0.5 - cx) / 1.4, y + 0.5 - cy) / 46.0
            level = min(1.0, distance)
            steps = 5
            band = int(level * steps)
            chosen = band + (1 if dither(x, y, level * steps - band) else 0)
            image.putpixel((x, y), rgba(mix((58, 20, 96), (8, 4, 18), min(1.0, chosen / steps))))
    rng = random.Random(83)
    for _ in range(34):
        angle = rng.uniform(0.0, 2 * math.pi)
        reach = rng.uniform(radius + 8.0, 70.0)
        length = rng.uniform(3.0, 8.0)
        for step in range(int(length)):
            r = reach - step
            x, y = int(cx + r * math.cos(angle) * 1.3), int(cy + r * math.sin(angle) * 0.8)
            blend(image, x, y, rgba(mix((61, 240, 224), (255, 90, 200), rng.random()), 200 - step * 20))
    ground = height - 10
    for x in range(width):
        bite = max(0.0, 7.0 - abs(x - cx) * 0.25)
        top = ground + int(round(bite + 1.2 * math.sin(x / 5.0)))
        for y in range(top, height):
            image.putpixel((x, y), rgba(mix((40, 26, 60), (14, 8, 24), (y - top) / max(1, height - top))))
        image.putpixel((x, top), rgba((96, 60, 140)))
    for _ in range(9):
        x, y = rng.uniform(30.0, 98.0), rng.uniform(ground - 18.0, ground - 2.0)
        size = rng.choice((1, 2, 2, 3))
        for oy in range(size):
            for ox in range(size):
                image.putpixel((int(x) + ox, int(y) + oy), rgba((60, 42, 84)))
        image.putpixel((int(x), int(y)), rgba((130, 96, 170)))

    def ring(back: bool) -> None:
        for rx, ry, colour in ((36.0, 7.0, (61, 240, 224)), (28.0, 5.5, (255, 90, 200)), (44.0, 9.0, (180, 140, 255))):
            for step in range(720):
                angle = step / 720 * 2 * math.pi
                if (math.sin(angle) < 0) != back:
                    continue
                x = cx + rx * math.cos(angle)
                y = cy + ry * math.sin(angle) - 0.18 * rx * math.cos(angle)
                alpha = 235 if int(step / 30) % 3 else 120
                blend(image, int(x), int(y), rgba(colour, alpha))

    ring(True)

    def sphere(x: int, y: int, distance: float) -> RGBA:
        angle = math.atan2(y + 0.5 - cy, x + 0.5 - cx)
        rim = mix((61, 240, 224), (255, 90, 200), 0.5 + 0.5 * math.sin(angle))
        if distance > radius - 1.0:
            return rgba(rim)
        if distance > radius - 2.2:
            return rgba(mix(rim, (20, 6, 40), 0.55))
        return rgba((6, 2, 12))
    _disc(image, cx, cy, radius + 4.0,
          lambda x, y, d: (180, 140, 255, 90) if d > radius and dither(x, y, (radius + 4.0 - d) / 4.0) else None)
    _disc(image, cx, cy, radius, sphere)
    ring(False)
    for angle, length in ((150.0, 12), (20.0, 14), (260.0, 10)):
        start_x = cx + (radius + 1.0) * math.cos(math.radians(angle))
        start_y = cy - (radius + 1.0) * math.sin(math.radians(angle))
        _jagged(image, rng, start_x, start_y, angle, length, rgba(film_tint(angle / 360.0)),
                (255, 255, 255, 70))
    for index in range(10):
        t = index / 9
        angle = t * 2.4 * math.pi + 0.6
        reach = radius + 4.0 + t * 26.0
        _bubble_icon(image, cx + reach * math.cos(angle) * 1.3, cy + reach * math.sin(angle) * 0.7,
                     1.4 + 1.6 * t, fill_alpha=40)
    return image


def gui_bubble() -> Image.Image:
    """A soap bubble for the screen's decoration (16 x 16)."""
    image = Image.new("RGBA", (16, 16))
    _bubble_icon(image, 8.0, 8.0, 7.2, fill_alpha=70)
    return image


def gui_glow() -> Image.Image:
    """A soft radial glow, white, its alpha falling smoothly to nothing at the edge (64 x 64)."""
    image = Image.new("RGBA", (64, 64))
    for y in range(64):
        for x in range(64):
            distance = math.hypot(x + 0.5 - 32.0, y + 0.5 - 32.0) / 32.0
            alpha = max(0.0, 1.0 - distance) ** 2
            image.putpixel((x, y), (255, 255, 255, round(alpha * 255)))
    return image


def gui_ring() -> Image.Image:
    """A thin white ring with soft edges (64 x 64, radius 28)."""
    image = Image.new("RGBA", (64, 64))
    for y in range(64):
        for x in range(64):
            distance = abs(math.hypot(x + 0.5 - 32.0, y + 0.5 - 32.0) - 28.0)
            alpha = max(0.0, min(1.0, 1.6 - distance))
            image.putpixel((x, y), (255, 255, 255, round(alpha * 255)))
    return image


def gui_spark() -> Image.Image:
    """A four-pointed white spark (16 x 16): long stepped rays, short diagonals, a hot centre."""
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            dx, dy = abs(x - 7.5), abs(y - 7.5)
            alpha = 0
            if (dx < 1 and dy < 7.5) or (dy < 1 and dx < 7.5):
                reach = max(dx, dy)
                alpha = 255 if reach < 3 else 200 if reach < 5 else 110
            if abs(dx - dy) < 0.6 and max(dx, dy) < 3.6:
                alpha = max(alpha, 150)
            if dx + dy < 2.5:
                alpha = 255
            if alpha:
                image.putpixel((x, y), (255, 255, 255, alpha))
    return image


FRAME_SIDES: dict[str, RGB] = {"top": (154, 244, 255), "right": (255, 159, 224), "bottom": (255, 212, 90),
                               "left": (200, 155, 255)}
"""The rim's colour on each side of the frame (it runs round the rainbow through the corners)."""
FRAME_FILL: RGBA = (16, 12, 32, 200)
FRAME_OUTLINE: RGBA = (22, 14, 44, 255)


def gui_frame() -> Image.Image:
    """A 9-slice frame (32 x 32, 8-pixel corners): a dark outline, a two-pixel soap rim whose colour turns round
    the rainbow at the corners and is even along each side (so stretched sides stay true), a lit inner line at the
    top and left, small bubbles set in the corners and a dark see-through middle."""
    size, corner = FRAME_SIZE, FRAME_CORNER
    image = Image.new("RGBA", (size, size))
    for y in range(size):
        for x in range(size):
            image.putpixel((x, y), FRAME_FILL)

    def side_colour(x: int, y: int) -> RGB:
        if corner <= x < size - corner:
            return FRAME_SIDES["top"] if y < size // 2 else FRAME_SIDES["bottom"]
        if corner <= y < size - corner:
            return FRAME_SIDES["left"] if x < size // 2 else FRAME_SIDES["right"]
        horizontal = FRAME_SIDES["top"] if y < size // 2 else FRAME_SIDES["bottom"]
        vertical = FRAME_SIDES["left"] if x < size // 2 else FRAME_SIDES["right"]
        along_x = min(x, size - 1 - x) / corner
        along_y = min(y, size - 1 - y) / corner
        return mix(vertical, horizontal, 0.5 + 0.5 * (along_x - along_y))

    for y in range(size):
        for x in range(size):
            edge = min(x, y, size - 1 - x, size - 1 - y)
            if edge == 0:
                image.putpixel((x, y), FRAME_OUTLINE)
            elif edge in (1, 2):
                colour = side_colour(x, y)
                image.putpixel((x, y), rgba(colour if edge == 1 else mix(colour, (40, 30, 70), 0.35)))
            elif edge == 3 and (x == 3 or y == 3):
                image.putpixel((x, y), (255, 255, 255, 110))
    for x, y in ((0, 0), (size - 1, 0), (0, size - 1), (size - 1, size - 1)):
        image.putpixel((x, y), (0, 0, 0, 0))
    for cx, cy in ((5.5, 5.5), (size - 5.5, 5.5), (5.5, size - 5.5), (size - 5.5, size - 5.5)):
        _bubble_icon(image, cx, cy, 2.2, fill_alpha=90)
    return image


# ---------------------------------------------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------------------------------------------

BLOCKS: dict[str, Callable[[], Image.Image]] = {
    "bubble_stone": bubble_stone,
    "foamy_ground": foamy_ground,
    "foamy_ground_top": foamy_ground_top,
    "hardened_bubble": hardened_bubble,
    "rainbow_foam": rainbow_foam,
    "wet_soap": wet_soap,
}
"""Block textures by name (``textures/block/<name>.png``)."""
GUI: dict[str, Callable[[], Image.Image]] = {
    "apocalypse_art": apocalypse_art,
    "singularity_art": singularity_art,
    "bubble": gui_bubble,
    "glow": gui_glow,
    "ring": gui_ring,
    "spark": gui_spark,
    "frame": gui_frame,
}
"""Selection screen textures by name (``textures/gui/ultimate/<name>.png``)."""
SIZES = {"apocalypse_art": ART_SIZE, "singularity_art": ART_SIZE, "bubble": (16, 16), "glow": (64, 64),
         "ring": (64, 64), "spark": (16, 16), "frame": (FRAME_SIZE, FRAME_SIZE),
         "rainbow_foam": (BLOCK, BLOCK * RAINBOW_FRAMES)}
"""Each texture's size where it is not a plain 16 x 16 block."""
RAINBOW_MCMETA = {"animation": {"frametime": RAINBOW_FRAME_TICKS, "interpolate": True}}
TRANSLUCENT_BLOCKS = ("hardened_bubble", "wet_soap")
"""Blocks drawn with partly transparent pixels (they need the translucent render layer)."""


def outputs(resources: Path) -> tuple[dict[Path, Image.Image], dict[Path, str]]:
    """Every image and text file this generator writes.

    Raises:
        ArtError: if a texture comes out at the wrong size or a translucent block has no see-through pixel.
    """
    textures = resources / "assets" / MOD_ID / "textures"
    images: dict[Path, Image.Image] = {}
    for name, draw in BLOCKS.items():
        images[textures / "block" / f"{name}.png"] = draw()
    for name, draw in GUI.items():
        images[textures / "gui" / "ultimate" / f"{name}.png"] = draw()
    for path, image in images.items():
        wanted = SIZES.get(path.stem, (BLOCK, BLOCK))
        if image.size != wanted:
            raise ArtError(f"{path.name} is {image.size}, should be {wanted}")
    for name in TRANSLUCENT_BLOCKS:
        alphas = {pixel[3] for pixel in _pixels(images[textures / "block" / f"{name}.png"])}
        if not any(0 < alpha < 255 for alpha in alphas):
            raise ArtError(f"{name} should be partly transparent")
    texts = {textures / "block" / "rainbow_foam.png.mcmeta": json.dumps(RAINBOW_MCMETA, indent=2) + "\n"}
    return images, texts


def _pixels(image: Image.Image) -> list[RGBA]:
    """Every pixel of an image, row by row."""
    return [image.getpixel((x, y)) for y in range(image.height) for x in range(image.width)]


def contact_sheet(images: dict[Path, Image.Image]) -> Image.Image:
    """The textures enlarged on two backgrounds (dark and light, to judge transparency), blocks also tiled 3 x 3
    to show their seams, with their names."""
    scale = 4
    rows = []
    for path, image in images.items():
        shown = image if path.stem != "rainbow_foam" else image.crop((0, 0, BLOCK * 1, BLOCK * 1))
        tiles = path.parent.name == "block"
        source = shown
        if tiles:
            source = Image.new("RGBA", (shown.width * 3, shown.height * 3))
            for ty in range(3):
                for tx in range(3):
                    source.paste(shown, (tx * shown.width, ty * shown.height))
        big = source.resize((source.width * scale, source.height * scale), Image.NEAREST)
        row = Image.new("RGBA", (140 + big.width * 2 + 24, big.height + 16), (30, 30, 36, 255))
        light = Image.new("RGBA", big.size, (200, 200, 190, 255))
        dark = Image.new("RGBA", big.size, (40, 34, 30, 255))
        dark.alpha_composite(big)
        light.alpha_composite(big)
        row.paste(dark, (140, 8))
        row.paste(light, (140 + big.width + 16, 8))
        ImageDraw.Draw(row).text((6, row.height // 2 - 6), path.stem, fill=(230, 230, 240, 255))
        rows.append(row)
    if any(path.stem == "rainbow_foam" for path in images):
        strip = next(image for path, image in images.items() if path.stem == "rainbow_foam")
        frames = Image.new("RGBA", (BLOCK * RAINBOW_FRAMES, BLOCK))
        for frame in range(RAINBOW_FRAMES):
            frames.paste(strip.crop((0, frame * BLOCK, BLOCK, (frame + 1) * BLOCK)), (frame * BLOCK, 0))
        big = frames.resize((frames.width * scale, frames.height * scale), Image.NEAREST)
        row = Image.new("RGBA", (140 + big.width + 8, big.height + 16), (30, 30, 36, 255))
        row.paste(big, (140, 8))
        ImageDraw.Draw(row).text((6, row.height // 2 - 6), "rainbow frames", fill=(230, 230, 240, 255))
        rows.append(row)
    sheet = Image.new("RGBA", (max(row.width for row in rows), sum(row.height for row in rows)), (30, 30, 36, 255))
    top = 0
    for row in rows:
        sheet.paste(row, (0, top))
        top += row.height
    return sheet


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Draw the ultimate abilities' block and interface textures.")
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
