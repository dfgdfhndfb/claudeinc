#!/usr/bin/env python3
"""The block and interface textures of the ultimate abilities.

Blocks (16 x 16, every one tiling without a seam; ``textures/block``):

* ``bubble_stone`` - stone washed with a soap film, bubbles caught in it;
* ``foamy_ground`` and ``foamy_ground_top`` - earth under a cap of foam that drips over the edge, and the foam;
* ``hardened_bubble`` - a set rainbow shell of fused bubble cells, partly transparent;
* ``rainbow_foam`` - foam whose colours run round the rainbow (an animated strip of ``RAINBOW_FRAMES`` frames);
* ``wet_soap`` - wet soap with streaks of light and a few bubbles, partly transparent.

The selection screen (``textures/gui/ultimate``): the six abilities' pictures (128 x 80: the bubble meteor over the
marked ground, the dark singularity in its rings, the Ocean God's held wave, the Thousand Gate's portals, Heaven's
Drop's dome and falling water-meteors, the Hands of the Abyss), a bubble, a soft glow, a thin ring, a spark (white,
for tinting) and a 9-slice frame (32 x 32, 8-pixel corners, a soap-rainbow rim round a dark see-through middle).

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
from visual_style import BUBBLE_ENERGY, DIVINE_GOLD, FOAM_WHITE, SILVER, TURQUOISE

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


# ---------------------------------------------------------------------------------------------------------------
# The expansion ultimates' pictures
#
# The selection screen animates sprites over each picture at fixed places (``UltimateSelectScreen.expansionArt``),
# so the compositions are laid out round them: Ocean God's glyph ring at (0.5, 0.88) of the picture, the Thousand
# Gate's five large portals at x 0.12..0.88 and y 0.25 / 0.37 loosing sparks at (0.5, 0.8), Heaven's Drop's dome
# arc at the top with sparks falling down and to the left, and the three dark circles of the Hands of the Abyss at
# x 0.22, 0.5 and 0.78, y 0.86.
# ---------------------------------------------------------------------------------------------------------------

Bone = tuple[float, float, float, float, float, float]
"""A tapering capsule: from (ax, ay) with radius ra to (bx, by) with radius rb."""


def _oval(image: Image.Image, cx: float, cy: float, rx: float, ry: float,
          paint: Callable[[int, int, float], RGBA | None]) -> None:
    """Paints every pixel inside an ellipse with what ``paint`` gives for it (its arguments: the pixel and how far
    out it lies, 0 at the centre and 1 on the edge; None leaves the pixel)."""
    if rx <= 0.0 or ry <= 0.0:
        return
    for y in range(max(0, int(cy - ry - 1)), min(image.height, int(cy + ry + 2))):
        for x in range(max(0, int(cx - rx - 1)), min(image.width, int(cx + rx + 2))):
            reach = math.hypot((x + 0.5 - cx) / rx, (y + 0.5 - cy) / ry)
            if reach <= 1.0:
                chosen = paint(x, y, reach)
                if chosen is not None:
                    blend(image, x, y, chosen)


def _halo(image: Image.Image, cx: float, cy: float, rx: float, ry: float, colour: RGB, alpha: int) -> None:
    """A glow drawn as an ordered dither: dense in the middle, thinning to nothing at the edge."""
    _oval(image, cx, cy, rx, ry, lambda x, y, reach: rgba(colour, alpha) if dither(x, y, 1.0 - reach) else None)


def _line(image: Image.Image, x0: float, y0: float, x1: float, y1: float, colour: RGBA) -> None:
    """A one-pixel line between two points, each pixel laid on once."""
    steps = max(1, int(math.ceil(max(abs(x1 - x0), abs(y1 - y0)))))
    seen: set[tuple[int, int]] = set()
    for step in range(steps + 1):
        t = step / steps
        point = (int(math.floor(x0 + (x1 - x0) * t)), int(math.floor(y0 + (y1 - y0) * t)))
        if point not in seen:
            seen.add(point)
            blend(image, point[0], point[1], colour)


def _ring(image: Image.Image, cx: float, cy: float, rx: float, ry: float,
          colour: Callable[[float], RGBA | None], start: float = -180.0, end: float = 180.0) -> None:
    """A one-pixel elliptical ring, or the arc of it from ``start`` to ``end`` degrees (0 is to the right, angles
    grow clockwise because y runs down), each pixel coloured by ``colour`` of its angle in radians (None skips)."""
    steps = max(16, int(4 * math.pi * max(rx, ry) * abs(end - start) / 360.0))
    seen: set[tuple[int, int]] = set()
    for step in range(steps + 1):
        angle = math.radians(start + (end - start) * step / steps)
        point = (int(math.floor(cx + rx * math.cos(angle))), int(math.floor(cy + ry * math.sin(angle))))
        if point in seen:
            continue
        seen.add(point)
        chosen = colour(angle)
        if chosen is not None:
            blend(image, point[0], point[1], chosen)


def _stars(image: Image.Image, rng: random.Random, count: int, bottom: int, colour: RGB = (230, 236, 255)) -> None:
    """Scattered single-pixel stars of a few brightnesses above row ``bottom``."""
    for _ in range(count):
        x, y = rng.randrange(image.width), rng.randrange(max(1, bottom))
        blend(image, x, y, rgba(colour, rng.choice((110, 170, 240))))


def _silhouette(image: Image.Image, left: int, top: int, rows: tuple[str, ...], body: RGBA, rim: RGBA) -> None:
    """A small figure drawn from rows of ``#`` (body) and anything else (clear), with a one-pixel rim of light round
    it so it reads against whatever is behind."""
    filled = {(left + column, top + row) for row, line in enumerate(rows) for column, key in enumerate(line)
              if key == "#"}
    edge = {(x + dx, y + dy) for x, y in filled for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))} - filled
    for x, y in sorted(edge):
        blend(image, x, y, rim)
    for x, y in sorted(filled):
        blend(image, x, y, body)


def _inside_distance(mask: list[list[bool]]) -> list[list[float]]:
    """How far each pixel of a mask lies from the nearest pixel outside it (a two-pass chamfer estimate, in
    pixels; 0 outside). The picture's border does not count as outside, so shapes simply run off the edge."""
    height = len(mask)
    width = len(mask[0]) if height else 0
    far = float(width + height)
    distance = [[far if mask[y][x] else 0.0 for x in range(width)] for y in range(height)]
    diagonal = math.sqrt(2.0)
    passes = (
        (range(height), range(width), ((-1, 0, 1.0), (0, -1, 1.0), (-1, -1, diagonal), (1, -1, diagonal))),
        (range(height - 1, -1, -1), range(width - 1, -1, -1),
         ((1, 0, 1.0), (0, 1, 1.0), (1, 1, diagonal), (-1, 1, diagonal))),
    )
    for rows, columns, neighbours in passes:
        for y in rows:
            for x in columns:
                if distance[y][x] == 0.0:
                    continue
                best = distance[y][x]
                for dx, dy, cost in neighbours:
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < width and 0 <= ny < height:
                        best = min(best, distance[ny][nx] + cost)
                distance[y][x] = best
    return distance


def _bone_distance(x: float, y: float, bone: Bone) -> float:
    """Signed distance from a point to a tapering capsule (negative inside)."""
    ax, ay, bx, by, ra, rb = bone
    dx, dy = bx - ax, by - ay
    length_squared = dx * dx + dy * dy
    t = 0.0 if length_squared == 0.0 else max(0.0, min(1.0, ((x - ax) * dx + (y - ay) * dy) / length_squared))
    return math.hypot(x - ax - dx * t, y - ay - dy * t) - (ra + (rb - ra) * t)


def _bones_distance(x: float, y: float, bones: tuple[Bone, ...], smooth: float) -> float:
    """Signed distance to a set of capsules joined with a smooth union (``smooth`` pixels of web at the joints)."""
    result = math.inf
    for bone in bones:
        distance = _bone_distance(x, y, bone)
        if result == math.inf or smooth <= 0.0:
            result = min(result, distance)
            continue
        h = max(0.0, min(1.0, 0.5 + 0.5 * (distance - result) / smooth))
        result = distance + (result - distance) * h - smooth * h * (1.0 - h)
    return result


def _place(bones: tuple[Bone, ...], base_x: float, base_y: float, scale: float, tilt: float,
           mirror: bool = False) -> tuple[Bone, ...]:
    """Capsules drawn about a local origin (y up is negative), scaled, turned ``tilt`` degrees (positive leans the
    top to the right), mirrored if asked and moved to a base point."""
    turn = math.radians(tilt)
    cos, sin = math.cos(turn), math.sin(turn)
    flip = -1.0 if mirror else 1.0

    def point(lx: float, ly: float) -> tuple[float, float]:
        lx *= flip
        return base_x + (lx * cos - ly * sin) * scale, base_y + (lx * sin + ly * cos) * scale

    placed = []
    for ax, ay, bx, by, ra, rb in bones:
        start, end = point(ax, ay), point(bx, by)
        placed.append((start[0], start[1], end[0], end[1], ra * scale, rb * scale))
    return tuple(placed)


def _water_drop(image: Image.Image, cx: float, cy: float, radius: float, tones: tuple[RGB, ...]) -> None:
    """A ball of water lit from the upper left: a dark soap outline, stepped body tones, a film rim and a glint."""
    def paint(x: int, y: int, distance: float) -> RGBA:
        if distance > radius - 0.8:
            return rgba(PUDDLE_OUTLINE, 240)
        light = 0.5 - ((x + 0.5 - cx) + (y + 0.5 - cy)) / (radius * 2.4) + 0.25 * (1.0 - distance / radius)
        colour = stepped(light, tones, x, y)
        if radius >= 4.0 and distance > radius - 1.8:
            colour = mix(colour, film_tint(math.atan2(y + 0.5 - cy, x + 0.5 - cx) / (2 * math.pi)), 0.45)
        return rgba(colour)
    _disc(image, cx, cy, radius, paint)
    _disc(image, cx - radius * 0.4, cy - radius * 0.4, max(0.75, radius * 0.2), lambda x, y, d: (255, 255, 255, 250))


def _tinted_bubble(image: Image.Image, cx: float, cy: float, radius: float, rim: RGB, glint: bool = True) -> None:
    """A small bubble with a glowing coloured rim, a faint middle and a glint (the abyss's bubbles)."""
    def paint(x: int, y: int, distance: float) -> RGBA:
        if distance > radius - 1.0:
            return rgba(rim, 235)
        return rgba(mix(rim, (255, 255, 255), 0.3), 70)
    _disc(image, cx, cy, radius, paint)
    if glint and radius >= 1.5:
        blend(image, int(math.floor(cx - radius * 0.45)), int(math.floor(cy - radius * 0.45)), (255, 255, 255, 240))


# --- Ocean God -------------------------------------------------------------------------------------------------

OCEAN_TONES: tuple[RGB, ...] = ((12, 26, 70), (18, 46, 110), (24, 80, 150), (34, 122, 184), (50, 170, 212),
                                BUBBLE_ENERGY, (172, 246, 242))
"""The held ocean, deep to lit: deep blue, ocean blue, turquoise, cyan and the pale light in its thin crest."""
OCEAN_HOLLOW_TONES: tuple[RGB, ...] = ((26, 74, 126), (40, 128, 178), (80, 194, 222), (150, 234, 242),
                                       (222, 250, 252))
"""The light inside the curl, its rim to the bright middle behind the god."""
OCEAN_ROCK_TONES: tuple[RGB, ...] = ((8, 14, 30), (14, 24, 46), (22, 38, 66), (34, 56, 90))
OCEAN_WAVE = (58.0, 50.0, 58.0, 46.0)
"""Centre and radii of the wave's outer surface (before it leans)."""
OCEAN_HOLLOW = (68.0, 53.0, 37.0, 29.0)
"""Centre and radii of the hollow under the curling wave (before it leans)."""
OCEAN_LEAN = (0.34, 0.22)
"""How far the wave's outer surface and its hollow lean forward, pixels right per pixel up: the crest pitches
over to the right like a breaking wave."""
OCEAN_LIP = math.radians(-4.0)
"""Where the curl ends: the hollow is open to the right of this angle (seen from the hollow's centre)."""
OCEAN_HORIZON = 61
OCEAN_GOD = (64, 69)
"""The god's feet and the middle of the glyph ring (the screen's own ring pulses there)."""
OCEAN_FIGURE: tuple[str, ...] = (
    "......#.",
    "......#.",
    "...##.#.",
    "...##.#.",
    "..#####.",
    ".#.###..",
    "#..###..",
    "...###..",
    "..####..",
    "..#####.",
    "..##.##.",
    "..#...#.",
    ".##...##",
)
"""A cloaked figure, one arm raised to the wave."""
WATER_GLYPHS: tuple[tuple[str, ...], ...] = (("#.#", ".#."), (".#", "##"), ("##", "#."), ("#", "#"),
                                             ("###",), ("#.", ".#"))
"""Little water runes set round the god's ring."""


def _whirlpool(image: Image.Image, cx: float, cy: float, radius: float, light: RGB, dark: RGB) -> None:
    """A whirlpool seen in the water: a dark eye and two light arms winding in, thinning as they go."""
    _oval(image, cx, cy, radius * 0.7, radius * 0.5, lambda x, y, r: rgba(dark, 170) if dither(x, y, 1.3 - r)
          else None)
    for arm in range(2):
        for step in range(70):
            t = step / 69
            angle = arm * math.pi + t * 2.3 * math.pi
            reach = radius * (1.0 - 0.85 * t)
            x = cx + reach * math.cos(angle)
            y = cy + reach * math.sin(angle) * 0.7
            colour = rgba(mix(light, (255, 255, 255), t * 0.5), 230 - int(60 * t))
            blend(image, int(math.floor(x)), int(math.floor(y)), colour)
            if t < 0.45:
                blend(image, int(math.floor(x)), int(math.floor(y)) + 1, rgba(light, 120))
    blend(image, int(cx), int(cy), rgba(dark))


def ocean_god_art() -> Image.Image:
    """Ocean God, Wrath of the Endless Tide: a colossal wave held curling over the land, its crest white foam
    ending in claws, whirlpools and big bubbles inside it, a rainbow soap film across the lit hollow, and the god
    small beneath it on a rock, one arm raised, a ring of water glyphs glowing at its feet."""
    width, height = ART_SIZE
    image = Image.new("RGBA", ART_SIZE)
    _band_fill(image, ((0.0, (6, 10, 30)), (0.55, (14, 32, 70)), (1.0, (24, 64, 106))), 0, height)
    rng = random.Random(97)
    _stars(image, rng, 26, 44)
    wave_x, wave_y, wave_rx, wave_ry = OCEAN_WAVE
    hollow_x, hollow_y, hollow_rx, hollow_ry = OCEAN_HOLLOW
    wave_lean, hollow_lean = OCEAN_LEAN

    def outer_offset(x: float, y: float) -> tuple[float, float]:
        """A point relative to the outer surface's centre, the lean undone."""
        return x - wave_lean * (wave_y - y) - wave_x, y - wave_y

    def hollow_reach(x: int, y: int) -> float:
        u = x + 0.5 - hollow_lean * (hollow_y - y - 0.5) - hollow_x
        return math.hypot(u / hollow_rx, (y + 0.5 - hollow_y) / hollow_ry)

    def hollow_angle(x: int, y: int) -> float:
        u = x + 0.5 - hollow_lean * (hollow_y - y - 0.5) - hollow_x
        return math.atan2((y + 0.5 - hollow_y) / hollow_ry, u / hollow_rx)

    def crest(angle: float) -> float:
        return 1.0 + 0.035 * math.sin(angle * 11.0) + 0.02 * math.sin(angle * 23.0 + 1.0)

    # The light behind the god, filling the hollow and spilling into the sky round the curl.
    for y in range(height):
        for x in range(width):
            reach = math.hypot((x + 0.5 - 68.0) / 48.0, (y + 0.5 - 54.0) / 38.0)
            value = 1.0 - reach
            if hollow_reach(x, y) < 1.0:
                value = max(value, 0.2)
            if value > 0.0 and (value > 0.18 or dither(x, y, value / 0.18)):
                image.putpixel((x, y), rgba(stepped(value * 1.15, OCEAN_HOLLOW_TONES, x, y)))
    water = [[False] * width for _ in range(height)]
    body = [[False] * width for _ in range(height)]
    for y in range(height):
        for x in range(width):
            u, v = outer_offset(x + 0.5, y + 0.5)
            outer = math.hypot(u / wave_rx, v / wave_ry)
            open_side = OCEAN_LIP < hollow_angle(x, y) < math.pi / 2
            water[y][x] = outer < crest(math.atan2(v, u)) and hollow_reach(x, y) >= 1.0 and not open_side
            body[y][x] = water[y][x] or hollow_reach(x, y) < 1.0
    to_sky = _inside_distance(body)
    # The soap film across the hollow, in swirls of rainbow, its rim bright.
    for y in range(OCEAN_HORIZON):
        for x in range(width):
            reach = hollow_reach(x, y)
            if reach >= 1.0:
                continue
            angle = hollow_angle(x, y)
            film = film_tint(angle / (2 * math.pi) + reach * 0.7)
            if reach > 0.95:
                blend(image, x, y, rgba(mix(film, (255, 255, 255), 0.25), 170))
            else:
                swirl = math.sin(reach * 9.0 - angle * 2.0 + 1.0)
                if swirl > 0.55 and dither(x, y, (swirl - 0.4) * 1.6):
                    blend(image, x, y, rgba(film, 80 if swirl < 0.85 else 120))
    # The wave: light comes through the thin water by the hollow and under the crest, deep blue in its bulk and
    # at its foot, flow lines running along the curl.
    for y in range(height):
        for x in range(width):
            if not water[y][x]:
                continue
            reach, angle = hollow_reach(x, y), hollow_angle(x, y)
            depth = (reach - 1.0) * 32.0
            value = 0.7 - 0.055 * depth
            value = max(value, 0.4 + 0.28 * max(0.0, 1.0 - to_sky[y][x] / 5.0))
            value -= 0.3 * max(0.0, (y - 22.0) / 58.0)
            band = (reach * 7.0 + 0.3 * math.sin(angle * 4.0)) % 1.0
            if band < 0.12 and math.sin(angle * 22.0 + reach * 5.0) > -0.3:
                value += 0.2
            colour = stepped(value, OCEAN_TONES, x, y)
            if reach < 1.045:
                colour = mix(TURQUOISE, (255, 255, 255), 0.2)
            image.putpixel((x, y), rgba(colour))
    _whirlpool(image, 18.0, 44.0, 9.0, BUBBLE_ENERGY, OCEAN_TONES[0])
    _whirlpool(image, 60.0, 15.0, 6.0, OCEAN_TONES[5], OCEAN_TONES[1])
    for bx, by, size in ((30.0, 56.0, 3.2), (37.0, 26.0, 3.8), (88.0, 15.0, 3.0), (105.0, 27.0, 2.4),
                         (7.0, 60.0, 2.2), (78.0, 8.0, 1.8), (26.0, 33.0, 1.6), (44.0, 44.0, 1.6)):
        _bubble_icon(image, bx, by, size, fill_alpha=60)
    # Foam along the crest, from the back of the wave to the lip: a lit band and lumps of every size over it.
    for y in range(height):
        for x in range(width):
            u, v = outer_offset(x + 0.5, y + 0.5)
            if water[y][x] and to_sky[y][x] <= 2.4 and -2.9 < math.atan2(v, u) < 0.05:
                value = 0.95 - 0.22 * to_sky[y][x] + 0.15 * math.sin(x * 0.8 + y * 1.3)
                image.putpixel((x, y), rgba(stepped(value, FOAM_TONES, x, y)))
    for step in range(34):
        angle = math.radians(-164.0 + step * 4.9 + 1.5 * math.sin(step * 2.3))
        size = 1.2 + 1.5 * (((step * 7) % 5) / 4.0) * (0.4 + 0.6 * step / 33)
        lump_v = wave_ry * crest(angle) * math.sin(angle)
        lump_x = wave_x + wave_rx * crest(angle) * math.cos(angle) + wave_lean * (-lump_v)
        lump_y = wave_y + lump_v
        _disc(image, lump_x, lump_y, size, lambda x, y, d, ly=lump_y, r=size: rgba(
            FOAM_TONES[3] if y + 0.5 < ly else FOAM_TONES[2] if d < r - 0.8 else FOAM_TONES[1]))
    # The lip: foam claws hooking down into the hollow from the end of the curl.
    lip_u = hollow_x + hollow_rx * math.cos(OCEAN_LIP)
    lip_y = hollow_y + hollow_ry * math.sin(OCEAN_LIP)
    lip_x = lip_u + hollow_lean * (hollow_y - lip_y)
    claws: tuple[Bone, ...] = (
        (lip_x + 4.0, lip_y - 3.0, lip_x + 2.0, lip_y + 3.0, 2.6, 1.6),
        (lip_x + 2.0, lip_y + 3.0, lip_x - 2.0, lip_y + 5.0, 1.6, 0.5),
        (lip_x + 0.5, lip_y - 2.0, lip_x - 2.5, lip_y + 1.0, 1.7, 0.9),
        (lip_x - 2.5, lip_y + 1.0, lip_x - 5.0, lip_y + 0.5, 0.9, 0.3),
        (lip_x + 7.0, lip_y - 2.0, lip_x + 7.5, lip_y + 3.5, 1.6, 0.7),
        (lip_x + 7.5, lip_y + 3.5, lip_x + 5.5, lip_y + 6.0, 0.7, 0.3),
    )
    for y in range(int(lip_y) - 8, int(lip_y) + 10):
        for x in range(int(lip_x) - 9, min(width, int(lip_x) + 12)):
            distance = _bones_distance(x + 0.5, y + 0.5, claws, 0.6)
            if distance < 0.0:
                lit = distance < -0.7 and y + 0.5 < lip_y + 1.5
                image.putpixel((x, y), rgba(FOAM_TONES[3] if lit else FOAM_TONES[1] if distance < -0.3
                                            else FOAM_TONES[0]))
    for _ in range(30):
        sx, sy = rng.uniform(lip_x - 16.0, 127.0), rng.uniform(2.0, lip_y + 2.0)
        if not body[int(sy)][int(sx)]:
            blend(image, int(sx), int(sy), rgba(FOAM_WHITE, rng.choice((150, 220, 255))))
    # The sea under the wave and the god's rock.
    for y in range(OCEAN_HORIZON, height):
        for x in range(width):
            depth = (y - OCEAN_HORIZON) / (height - OCEAN_HORIZON)
            colour = stepped(0.55 - depth * 0.55, OCEAN_TONES[:4], x, y)
            if abs(x - 66) < 34 - (y - OCEAN_HORIZON) and y % 2 == 0 and math.sin(x * 0.9 + y * 2.1) > 0.45:
                colour = mix(colour, BUBBLE_ENERGY, 0.55)
            image.putpixel((x, y), rgba(colour))
        if y == OCEAN_HORIZON:
            for x in range(width):
                if not water[y - 1][x]:
                    image.putpixel((x, y), rgba(OCEAN_TONES[4]))
    god_x, god_y = OCEAN_GOD
    for x in range(width):
        offset = abs(x + 0.5 - god_x)
        top = god_y - 1 if offset < 19 else god_y - 1 + int(round((offset - 19) * 0.17 + math.sin(x / 3.7)))
        for y in range(top, height):
            if y == top:
                colour = mix(OCEAN_ROCK_TONES[3], BUBBLE_ENERGY, 0.35 if offset < 24 else 0.0)
            else:
                colour = stepped(0.65 - (y - top) * 0.07 + 0.12 * math.sin(x * 1.3 + y * 0.7), OCEAN_ROCK_TONES, x, y)
            image.putpixel((x, y), rgba(colour))

    def glyph_ring(back: bool) -> None:
        _ring(image, god_x, god_y, 17.0, 4.0, lambda a: rgba(TURQUOISE, 245) if (math.sin(a) < 0) == back else None)
        _ring(image, god_x, god_y, 11.0, 2.5,
              lambda a: rgba((200, 252, 250), 220) if (math.sin(a) < 0) == back and int(a * 5) % 2 == 0 else None)
        for index in range(10):
            angle = index * 2 * math.pi / 10 + 0.3
            if (math.sin(angle) < 0) != back:
                continue
            gx = int(math.floor(god_x + 17.0 * math.cos(angle))) - 1
            gy = int(math.floor(god_y + 4.0 * math.sin(angle))) - 2
            glyph = WATER_GLYPHS[index % len(WATER_GLYPHS)]
            for row, line in enumerate(glyph):
                for column, key in enumerate(line):
                    if key == "#":
                        blend(image, gx + column, gy + row, rgba((214, 255, 252), 240))

    _oval(image, god_x, god_y, 17.0, 4.0, lambda x, y, r: rgba(BUBBLE_ENERGY, 110) if dither(x, y, 1.1 - r)
          else None)
    glyph_ring(back=True)
    _silhouette(image, god_x - 4, god_y - 14, OCEAN_FIGURE, (4, 10, 26, 255), rgba(TURQUOISE, 120))
    glyph_ring(back=False)
    for index in range(9):
        t = index / 8
        angle = t * 2.6 * math.pi
        dx, dy = god_x + 9.0 * (1.0 - 0.6 * t) * math.cos(angle), god_y - 2.0 - t * 18.0
        blend(image, int(dx), int(dy), rgba(mix(BUBBLE_ENERGY, (255, 255, 255), t), 230))
    return image


# --- Gate of a Thousand Bubbles ---------------------------------------------------------------------------------

GATE_TARGET = (64.0, 63.0)
"""Where every stream meets (the screen's sparks fly to (0.5, 0.8) of the picture)."""
GATE_LARGE: tuple[tuple[float, float, float], ...] = ((15.0, 20.0, 7.5), (40.0, 30.0, 6.5), (64.0, 19.0, 9.5),
                                                      (88.0, 30.0, 6.5), (113.0, 20.0, 7.5))
"""The five great portals (centre and radius), where the screen pulses its rings."""
GATE_SMALL: tuple[tuple[float, float, float], ...] = (
    (4.0, 44.0, 2.5), (7.0, 33.0, 3.0), (28.0, 11.0, 3.5), (27.0, 28.0, 2.0), (51.0, 7.0, 3.0), (77.0, 7.0, 3.0),
    (100.0, 11.0, 3.5), (101.0, 28.0, 2.0), (121.0, 33.0, 3.0), (124.0, 44.0, 2.5), (52.0, 34.0, 2.0),
    (76.0, 34.0, 2.0), (5.0, 7.0, 2.0), (123.0, 7.0, 2.0), (39.0, 5.0, 2.0), (89.0, 5.0, 2.0), (17.0, 37.0, 2.0),
    (111.0, 37.0, 2.0), (64.0, 3.0, 1.6), (28.0, 41.0, 1.6), (100.0, 41.0, 1.6),
)
"""The many small portals strung along the arc."""
GATE_SILVER: tuple[RGB, ...] = ((92, 100, 132), (140, 150, 176), SILVER, (232, 238, 248))
"""The portals' metal rims, shade to light."""
GATE_MAGENTA: RGB = (255, 122, 208)
"""The magenta accent (the screen's second colour for this card)."""
GATE_CYAN: RGB = (143, 232, 255)


def _portal(image: Image.Image, cx: float, cy: float, radius: float, accent: RGB, phase: float) -> None:
    """A ringed portal: a soft halo of its accent, a silver rim lit from the upper left round a rainbow soap
    membrane that brightens to its middle, gems at the quarters of a large rim and a glint."""
    _halo(image, cx, cy, radius + 3.0, radius + 3.0, accent, 100)
    large = radius >= 5.0

    def paint(x: int, y: int, distance: float) -> RGBA:
        angle = math.atan2(y + 0.5 - cy, x + 0.5 - cx)
        if large and distance > radius - 1.0:
            return rgba(GATE_SILVER[0])
        if distance > radius - (2.8 if large else 1.0):
            light = 0.5 + 0.5 * math.cos(angle + math.radians(135.0))
            return rgba(stepped(light, GATE_SILVER, x, y))
        if large and distance > radius - 3.4:
            return rgba((28, 26, 60))
        core = max(0.0, 1.0 - distance / (radius * 0.4))
        film = film_tint(phase + angle / (2 * math.pi) + distance / radius * 0.8)
        swirl = math.sin(angle * 2.0 + distance * 1.3 + phase * 6.0)
        colour = mix(film, (255, 255, 255), 0.05 + 0.8 * core)
        if swirl > 0.5 and core == 0.0:
            colour = mix(colour, (40, 34, 90), 0.35)
        return rgba(colour, 200 + int(55 * core))
    _disc(image, cx, cy, radius, paint)
    if large:
        _ring(image, cx, cy, radius + 0.8, radius + 0.8, lambda a: rgba(accent, 210))
        for quarter in range(4):
            angle = quarter * math.pi / 2 + math.pi / 4
            gx = int(math.floor(cx + (radius - 1.6) * math.cos(angle)))
            gy = int(math.floor(cy + (radius - 1.6) * math.sin(angle)))
            blend(image, gx, gy, rgba(accent))
    if radius >= 2.5:
        blend(image, int(math.floor(cx - radius * 0.45)), int(math.floor(cy - radius * 0.5)), (255, 255, 255, 250))


def thousand_gate_art() -> Image.Image:
    """Gate of a Thousand Bubbles, the Celestial Barrage: ringed portals with rainbow membranes hung in an arc
    across a night sky, a few great and many small, loosing lances of light, rainbow orbs and dark spheres that all
    converge on one blazing point on the ground below."""
    width, height = ART_SIZE
    image = Image.new("RGBA", ART_SIZE)
    _band_fill(image, ((0.0, (8, 10, 32)), (0.5, (26, 32, 80)), (0.8, (58, 62, 120)), (1.0, (92, 80, 140))),
               0, height)
    rng = random.Random(113)
    _stars(image, rng, 40, 56)
    target_x, target_y = GATE_TARGET
    # A pale celestial arc that ties the portals together.
    _ring(image, 64.0, 66.0, 62.0, 54.0, lambda a: rgba(SILVER, 60))
    _ring(image, 64.0, 66.0, 60.0, 52.0, lambda a: rgba(film_tint(a / math.pi), 45))
    # A low bank of cloud: billows lit silver from above, shaded violet below, over the dark land.
    ground = int(target_y)
    cloud_tones: tuple[RGB, ...] = ((34, 34, 78), (52, 52, 104), (78, 78, 136), (120, 122, 176), (176, 182, 220))
    billows = [(x, 52.0 + 2.5 * math.sin(x * 0.9) + 1.5 * math.sin(x * 0.37), 4.0 + 2.0 * ((x * 5) % 3) / 2.0)
               for x in range(-4, width + 8, 7)]
    for x in range(width):
        for y in range(44, ground):
            light = -1.0
            for bx, by, radius in billows:
                distance = math.hypot(x + 0.5 - bx, (y + 0.5 - by) * 1.3)
                if distance <= radius:
                    light = max(light, 0.85 - (y + 0.5 - (by - radius)) / (radius * 2.6))
            if y >= 55:
                light = max(light, 0.3 - (y - 55) * 0.04)
            if light >= 0.0:
                image.putpixel((x, y), rgba(stepped(light, cloud_tones, x, y)))
    for x in range(width):
        top = ground + int(round(0.8 * math.sin(x / 6.0)))
        for y in range(top, height):
            image.putpixel((x, y), rgba(mix((26, 20, 52), (10, 8, 22), (y - top) / max(1, height - top))))
        image.putpixel((x, top), rgba((70, 60, 120)))
    portals = GATE_LARGE + GATE_SMALL
    # The streams' paths, brightening as they near the target.
    for index, (px, py, radius) in enumerate(portals):
        accent = GATE_MAGENTA if index % 3 == 1 else GATE_CYAN
        length = math.hypot(target_x - px, target_y - py)
        steps = int(length)
        for step in range(steps):
            t = step / max(1, steps)
            if t * length < radius + 1.0 or (step % 2 and t < 0.6):
                continue
            blend(image, int(px + (target_x - px) * t), int(py + (target_y - py) * t),
                  rgba(accent, int(50 + 90 * t)))
    for index, (px, py, radius) in enumerate(GATE_SMALL):
        _portal(image, px, py, radius, GATE_MAGENTA if index % 3 == 1 else GATE_CYAN, index * 0.13)
    for index, (px, py, radius) in enumerate(GATE_LARGE):
        _portal(image, px, py, radius, GATE_MAGENTA if index % 2 else GATE_CYAN, index * 0.21)
    # Projectiles in flight: lances of light, rainbow orbs and dark spheres; the great portals loose three each.
    for index, (px, py, radius) in enumerate(portals):
        dx, dy = target_x - px, target_y - py
        length = math.hypot(dx, dy)
        ux, uy = dx / length, dy / length
        shots = (0.3, 0.55, 0.8) if index < len(GATE_LARGE) else (0.35 + 0.4 * ((index * 0.37) % 1.0),)
        for shot, t in enumerate(shots):
            kind = (index + shot) % 3
            hx, hy = px + dx * t, py + dy * t
            if kind == 0:
                tail = 5.0 + radius * 0.5
                _line(image, hx - ux * tail, hy - uy * tail, hx, hy, rgba(GATE_CYAN, 170))
                _line(image, hx - ux * tail * 0.5, hy - uy * tail * 0.5, hx, hy, (255, 255, 255, 245))
                _disc(image, hx, hy, 1.2, lambda x, y, d: (255, 255, 255, 255))
            elif kind == 1:
                _bubble_icon(image, hx, hy, 2.3, fill_alpha=120)
            else:
                _halo(image, hx, hy, 3.5, 3.5, GATE_MAGENTA, 90)
                _disc(image, hx, hy, 2.2, lambda x, y, d: rgba(GATE_MAGENTA, 235) if d > 1.3 else rgba((20, 6, 36)))
                blend(image, int(hx - 1), int(hy - 1), (255, 210, 245, 230))
    # The point where it all lands.
    _halo(image, target_x, target_y, 26.0, 9.0, GATE_MAGENTA, 120)
    _halo(image, target_x, target_y, 14.0, 6.0, GATE_CYAN, 170)
    _ring(image, target_x, target_y + 1.0, 21.0, 3.5, lambda a: rgba(GATE_MAGENTA, 220))
    _ring(image, target_x, target_y + 1.0, 12.0, 2.0, lambda a: rgba(GATE_CYAN, 230))
    _line(image, target_x - 13.0, target_y, target_x + 13.0, target_y, (255, 255, 255, 200))
    _line(image, target_x, target_y - 9.0, target_x, target_y + 3.0, (255, 255, 255, 200))
    _disc(image, target_x, target_y, 2.6, lambda x, y, d: (255, 255, 255, 255))
    for _ in range(14):
        angle = rng.uniform(math.pi, 2 * math.pi)
        reach = rng.uniform(4.0, 14.0)
        blend(image, int(target_x + reach * math.cos(angle) * 1.4), int(target_y + reach * math.sin(angle) * 0.7),
              rgba(rng.choice((GATE_CYAN, GATE_MAGENTA, FOAM_WHITE)), 230))
    return image


# --- Heaven's Drop ------------------------------------------------------------------------------------------------

HEAVEN_DOME = (64.0, 4.0, 70.0, 26.0)
"""Centre and radii of the dome of water (only its underside is in the picture)."""
HEAVEN_CORE = (64.0, 9.0)
HEAVEN_METEOR = (64.0, 39.0, 8.5)
"""The great meteor forming under the core."""
HEAVEN_FALL = (-0.4, 1.0)
"""Which way the water-meteors fall (the screen's sparks drift down and to the left)."""
HEAVEN_METEORS: tuple[tuple[float, float, float, float], ...] = (
    (20.0, 50.0, 2.6, 30.0), (43.0, 66.0, 2.0, 22.0), (95.0, 53.0, 3.0, 32.0), (115.0, 33.0, 1.8, 20.0),
    (83.0, 70.0, 1.6, 16.0), (10.0, 30.0, 1.6, 16.0), (120.0, 62.0, 2.2, 22.0), (33.0, 36.0, 1.4, 13.0),
    (104.0, 44.0, 1.2, 10.0),
)
"""Falling water-meteors: head position, head radius and trail length."""
WATER_TONES: tuple[RGB, ...] = ((44, 112, 182), (78, 168, 220), (142, 222, 246), (214, 246, 252))
"""Water lit from the upper left, shade to light."""
PALE_GOLD: RGB = mix(DIVINE_GOLD, FOAM_WHITE, 0.55)
"""The core's pale gold (the screen's second colour for this card)."""


def _foam_trail(image: Image.Image, head_x: float, head_y: float, radius: float, length: float,
                direction: tuple[float, float]) -> None:
    """A meteor's long foamy trail behind its head: lumps of foam that taper away, white along the middle and
    cooling to cyan at the sides and the far end, breaking up into a dither as they thin; each pixel is laid on
    once."""
    norm = math.hypot(*direction)
    back_x, back_y = -direction[0] / norm, -direction[1] / norm
    nearest: dict[tuple[int, int], tuple[float, float]] = {}
    samples = int(length * 2)
    for step in range(samples):
        t = step / samples
        cx, cy = head_x + back_x * t * length, head_y + back_y * t * length
        puff = radius * (1.1 - 0.85 * t) * (1.0 + 0.35 * math.sin(step * 0.55 + radius))
        for y in range(int(cy - puff - 1), int(cy + puff + 2)):
            for x in range(int(cx - puff - 1), int(cx + puff + 2)):
                side = math.hypot(x + 0.5 - cx, y + 0.5 - cy) / max(0.5, puff)
                if side <= 1.0:
                    best = nearest.get((x, y))
                    if best is None or t + side * 0.2 < best[0] + best[1] * 0.2:
                        nearest[(x, y)] = (t, side)
    for (x, y), (t, side) in sorted(nearest.items()):
        if t > 0.3 and not dither(x, y, 1.25 - t * 1.1):
            continue
        if side < 0.5 and t < 0.4:
            colour = FOAM_TONES[3]
        elif side < 0.8 and t < 0.65:
            colour = FOAM_TONES[2] if (x + y) % 5 else FOAM_TONES[1]
        else:
            colour = mix(FOAM_TONES[1], BUBBLE_ENERGY, 0.6)
        blend(image, x, y, rgba(colour, 240 if t < 0.5 else 170))


def _splash(image: Image.Image, cx: float, cy: float, size: float) -> None:
    """Where a water-meteor struck: a ripple ring on the ground and a crown of water thrown up round it, its
    spikes tallest at the middle, each tipped with a flying drop."""
    _ring(image, cx, cy, 11.0 * size, 2.4 * size, lambda a: rgba(BUBBLE_ENERGY, 180))
    _ring(image, cx, cy, 7.0 * size, 1.5 * size, lambda a: rgba(FOAM_WHITE, 120))
    spikes = 7
    for spike in range(spikes):
        offset = (spike - (spikes - 1) / 2) / ((spikes - 1) / 2)
        base_x = cx + offset * 6.0 * size
        base_y = cy + 0.6 * (1.0 - offset * offset) * size
        tall = (3.0 + 5.0 * (1.0 - abs(offset))) * size + 1.0
        lean = offset * 0.35
        for step in range(int(tall)):
            x = int(math.floor(base_x + lean * step))
            y = int(math.floor(base_y - step))
            blend(image, x, y, rgba(FOAM_TONES[3] if step > 0 else FOAM_TONES[1]))
            if step < tall * 0.4 and abs(offset) < 0.9:
                blend(image, x + (1 if offset >= 0 else -1), y, rgba(FOAM_TONES[1], 220))
        blend(image, int(math.floor(base_x + lean * (tall + 1.5))), int(math.floor(base_y - tall - 1.5)),
              rgba(BUBBLE_ENERGY, 230))


def heavens_drop_art() -> Image.Image:
    """Heaven's Drop, the Fall of a Thousand Heavens: the underside of a vast dome of water high in a deep blue
    sky, ringed in concentric rainbows round a blazing pale-gold core, a great meteor of water swelling beneath it,
    and water-meteors with long foam trails slanting down onto the land, where their splashes rise."""
    width, height = ART_SIZE
    image = Image.new("RGBA", ART_SIZE)
    _band_fill(image, ((0.0, (14, 30, 84)), (0.45, (30, 70, 146)), (0.8, (68, 124, 190)), (1.0, (150, 180, 210))),
               0, height)
    for y in range(55, 71):
        level = 1.0 - abs(y - 63) / 8.0
        for x in range(width):
            if level > 0.55:
                blend(image, x, y, rgba(PALE_GOLD, 80))
            elif level > 0.25 or dither(x, y, level / 0.25):
                blend(image, x, y, rgba(PALE_GOLD, 45))
    dome_x, dome_y, dome_rx, dome_ry = HEAVEN_DOME
    core_x, core_y = HEAVEN_CORE
    # The dome: a translucent water lens, its rim pearl-white, rainbows ringed round the core.
    _oval(image, dome_x, dome_y, dome_rx, dome_ry, lambda x, y, r: rgba(
        (196, 236, 252) if r > 0.86 or (r > 0.78 and dither(x, y, (r - 0.78) / 0.08)) else (120, 196, 240),
        110 if r > 0.78 else 70))
    for ring_index, scale in enumerate((0.82, 0.66, 0.5, 0.35)):
        _ring(image, dome_x, dome_y, dome_rx * scale, dome_ry * scale, lambda a, i=ring_index: rgba(
            film_tint(i * 0.19 + a / (2 * math.pi)), 220 if int(math.degrees(a) / 9) % 4 else 110), 0.0, 180.0)
    _ring(image, dome_x, dome_y, dome_rx * 0.94, dome_ry * 0.94,
          lambda a: rgba(film_tint(a / math.pi + 0.3), 200), 0.0, 180.0)
    _ring(image, dome_x, dome_y, dome_rx, dome_ry, lambda a: rgba(FOAM_WHITE, 250), 0.0, 180.0)
    _ring(image, dome_x, dome_y + 1.0, dome_rx, dome_ry, lambda a: rgba(WATER_TONES[0], 200), 0.0, 180.0)
    for angle in (25.0, 48.0, 70.0, 112.0, 133.0, 156.0):
        drip_x = dome_x + dome_rx * math.cos(math.radians(angle))
        drip_y = dome_y + dome_ry * math.sin(math.radians(angle)) + 1.0
        drop = 2 + int(angle) % 3
        for step in range(drop):
            blend(image, int(drip_x), int(drip_y) + step, rgba(WATER_TONES[2], 230 - step * 40))
        blend(image, int(drip_x), int(drip_y) + drop + 2, rgba(WATER_TONES[3], 220))
    # The core and its light.
    _halo(image, core_x, core_y, 22.0, 9.0, PALE_GOLD, 110)
    _oval(image, core_x, core_y, 9.0, 5.0, lambda x, y, r: rgba(FOAM_WHITE, 150 if r < 0.6 else 90))
    for ray in range(-4, 5):
        for step in range(5, 16):
            if (step + ray) % 3:
                blend(image, int(core_x + ray * step * 0.55), int(core_y + step * 0.45), rgba(PALE_GOLD, 70))
    _disc(image, core_x, core_y, 3.6, lambda x, y, d: rgba(DIVINE_GOLD, 255) if d > 2.6 else (255, 255, 255, 255))
    # The great meteor swelling under the core, fed by a neck of water.
    meteor_x, meteor_y, meteor_r = HEAVEN_METEOR
    for y in range(int(core_y + 3), int(meteor_y)):
        t = (y - core_y) / (meteor_y - core_y)
        half = 1.0 + 2.5 * t * t
        for x in range(int(meteor_x - half - 1), int(meteor_x + half + 2)):
            offset = abs(x + 0.5 - meteor_x)
            if offset <= half:
                colour = WATER_TONES[3] if offset < half * 0.4 else WATER_TONES[2]
                blend(image, x, y, rgba(colour, 200 if offset < half - 0.6 else 140))
    _halo(image, meteor_x, meteor_y, meteor_r + 4.5, meteor_r + 4.5, BUBBLE_ENERGY, 120)
    _water_drop(image, meteor_x, meteor_y, meteor_r, WATER_TONES)
    _disc(image, meteor_x + 1.0, meteor_y + 1.0, 2.0, lambda x, y, d: rgba(PALE_GOLD, 220))
    _disc(image, meteor_x + 1.0, meteor_y + 1.0, 1.0, lambda x, y, d: (255, 255, 255, 255))
    for step in range(16):
        angle = math.radians(150.0 + step * 5.0)
        blend(image, int(meteor_x + (meteor_r - 2.2) * math.cos(angle)),
              int(meteor_y - (meteor_r - 2.2) * math.sin(angle)), (255, 255, 255, 200))
    # The land, far and near, and the splashes of meteors already fallen.
    for x in range(width):
        far_top = 64 + int(round(2.5 * math.sin(x / 9.0 + 1.0) + 1.5 * math.sin(x / 4.0)))
        near_top = 71 + int(round(1.5 * math.sin(x / 6.0 + 2.0) + math.sin(x / 2.7)))
        for y in range(far_top, height):
            image.putpixel((x, y), rgba((62, 96, 146) if y < near_top else mix((34, 52, 96), (18, 26, 56),
                                                                                  (y - near_top) / 9.0)))
        image.putpixel((x, far_top), rgba((110, 150, 196)))
        if near_top < height:
            image.putpixel((x, near_top), rgba((76, 110, 160)))
    for splash_x, splash_y, size in ((28.0, 73.0, 1.0), (101.0, 74.0, 0.85)):
        _splash(image, splash_x, splash_y, size)
    for head_x, head_y, radius, length in HEAVEN_METEORS:
        _foam_trail(image, head_x, head_y, radius, length, HEAVEN_FALL)
        _water_drop(image, head_x, head_y, radius + 0.4, WATER_TONES)
    return image


# --- Hands of the Abyss ---------------------------------------------------------------------------------------------

ABYSS_SURFACE = 64
"""The top of the dark liquid."""
ABYSS_POOLS: tuple[tuple[float, float, float], ...] = ((28.0, 69.0, 12.0), (64.0, 69.0, 15.0), (100.0, 69.0, 12.0))
"""The dark liquid circles the hands rise from (centre and half-width), where the screen pulses its rings."""
ABYSS_TONES: tuple[RGB, ...] = ((12, 6, 30), (24, 14, 58), (40, 26, 96), (70, 52, 166), (118, 100, 240))
"""The hands' dark water, deep to the lit edge."""
INDIGO: RGB = (106, 75, 255)
MAGENTA: RGB = (255, 79, 216)
ABYSS_CYAN: RGB = (70, 240, 224)
ABYSS_FOAM: tuple[RGB, ...] = ((150, 136, 210), (204, 196, 244), (236, 232, 255))
OPEN_HAND: tuple[Bone, ...] = (
    (0.0, 3.0, 0.0, -12.0, 5.0, 4.2), (0.0, -12.0, 0.0, -22.0, 4.2, 4.2), (0.0, -23.0, 0.0, -29.0, 5.4, 5.6),
    (-4.5, -25.0, -9.5, -29.0, 2.0, 1.7), (-9.5, -29.0, -12.5, -34.0, 1.7, 0.6),
    (-3.8, -32.0, -7.0, -40.0, 1.7, 1.5), (-7.0, -40.0, -8.5, -46.0, 1.5, 0.5),
    (-1.2, -33.0, -2.2, -42.0, 1.8, 1.6), (-2.2, -42.0, -2.4, -49.0, 1.6, 0.5),
    (1.8, -32.5, 3.6, -41.0, 1.7, 1.5), (3.6, -41.0, 5.2, -47.0, 1.5, 0.5),
    (4.4, -31.0, 8.0, -37.0, 1.5, 1.3), (8.0, -37.0, 10.0, -41.5, 1.3, 0.4),
)
"""An open hand reaching up, fingers spread and hooked like claws (wrist at the origin, up is negative y)."""
FIST_BACK: tuple[Bone, ...] = ((0.0, 3.0, 0.0, -14.0, 5.8, 4.9), (0.0, -14.0, 0.0, -23.0, 4.9, 4.8),
                               (0.0, -26.0, 0.0, -33.0, 7.0, 7.0))
"""The forearm and the back of the clutching fist."""
FIST_FINGERS: tuple[Bone, ...] = ((5.5, -40.0, -6.5, -39.5, 1.9, 1.5), (6.0, -36.3, -7.0, -36.0, 1.9, 1.6),
                                  (6.0, -32.6, -6.8, -32.4, 1.9, 1.6), (5.5, -29.0, -5.8, -29.0, 1.7, 1.4))
"""The fingers wrapped round the captive, each its own roll."""
FIST_THUMB: tuple[Bone, ...] = ((7.0, -27.0, 5.0, -37.0, 2.3, 1.8), (5.0, -37.0, 1.0, -42.0, 1.8, 0.8))
CAPTIVE: tuple[str, ...] = (
    "....##....",
    "#...##...#",
    ".#......#.",
    "..#.##.#..",
    "...####...",
    "...####...",
    "...####...",
    "...####...",
    "...####...",
    "...####...",
    "...####...",
    "...####...",
)
"""The small figure caught in the fist, arms thrown up (its legs are inside the fingers)."""


def _abyss_body(image: Image.Image, bones: tuple[Bone, ...], smooth: float, glow_y: float) -> None:
    """Paints dark translucent water in the shape of a set of capsules: stepped indigo, lit along its upper left
    edge, a magenta rim from the pool glowing at row ``glow_y`` that fades as the hand rises from it, lighter
    swirls of water inside."""
    left = int(min(min(b[0], b[2]) - max(b[4], b[5]) for b in bones)) - 2
    right = int(max(max(b[0], b[2]) + max(b[4], b[5]) for b in bones)) + 2
    top = int(min(min(b[1], b[3]) - max(b[4], b[5]) for b in bones)) - 2
    bottom = int(max(max(b[1], b[3]) + max(b[4], b[5]) for b in bones)) + 2
    for y in range(max(0, top), min(image.height, bottom)):
        for x in range(max(0, left), min(image.width, right)):
            px, py = x + 0.5, y + 0.5
            distance = _bones_distance(px, py, bones, smooth)
            if distance >= 0.0:
                continue
            nx = _bones_distance(px + 0.5, py, bones, smooth) - _bones_distance(px - 0.5, py, bones, smooth)
            ny = _bones_distance(px, py + 0.5, bones, smooth) - _bones_distance(px, py - 0.5, bones, smooth)
            norm = math.hypot(nx, ny) or 1.0
            nx, ny = nx / norm, ny / norm
            depth = -distance
            edge = max(0.0, 1.0 - depth / 2.2)
            lit = max(0.0, -0.6 * nx - 0.8 * ny)
            value = 0.18 + 0.75 * lit * edge
            if math.sin(px * 0.55 + py * 0.9 + 2.0 * math.sin(py * 0.3)) > 0.82:
                value += 0.14
            colour = stepped(value, ABYSS_TONES, x, y)
            below = max(0.0, 1.0 - (glow_y - py) / 24.0)
            if depth < 1.0 and below > 0.0 and 0.6 * abs(nx) + 0.8 * ny > 0.2 and dither(x, y, below * 1.4):
                colour = mix(colour, MAGENTA, 0.7)
            elif depth < 1.0 and lit < 0.3:
                colour = mix(colour, ABYSS_TONES[3], 0.45)
            blend(image, x, y, rgba(colour, 238))


def _abyss_vein(image: Image.Image, points: tuple[tuple[float, float], ...], bones: tuple[Bone, ...],
                colour: RGB, phase: float, glow: int = 45) -> None:
    """A glowing vein through the points, wavering a little, kept inside the hand's water (``glow`` is the alpha
    of the light round it)."""
    for index in range(len(points) - 1):
        (ax, ay), (bx, by) = points[index], points[index + 1]
        length = math.hypot(bx - ax, by - ay)
        if length == 0.0:
            continue
        side_x, side_y = -(by - ay) / length, (bx - ax) / length
        for step in range(int(length * 2) + 1):
            t = step / (length * 2)
            wobble = 0.7 * math.sin(phase + (index + t) * 3.1)
            x, y = ax + (bx - ax) * t + side_x * wobble, ay + (by - ay) * t + side_y * wobble
            if _bones_distance(x, y, bones, 1.2) > -0.7:
                continue
            if glow:
                for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    blend(image, int(x) + ox, int(y) + oy, rgba(colour, glow))
            blend(image, int(x), int(y), rgba(mix(colour, (255, 255, 255), 0.25), 245))


def _foam_cap(image: Image.Image, cx: float, cy: float, radius: float) -> None:
    """A lump of pale foam lit from above."""
    _disc(image, cx, cy, radius, lambda x, y, d: rgba(ABYSS_FOAM[2] if y + 0.5 < cy - 0.3 else ABYSS_FOAM[1]
                                                      if d < radius - 0.7 else ABYSS_FOAM[0]))


def _open_hand(image: Image.Image, base_x: float, base_y: float, scale: float, tilt: float, mirror: bool,
               rng: random.Random) -> None:
    """One of the open hands: its water, a magenta vein up the forearm branching thin indigo veins along the
    fingers, foam on the fingertips and bubbles rising off them."""
    bones = _place(OPEN_HAND, base_x, base_y, scale, tilt, mirror)
    _abyss_body(image, bones, 1.2, base_y)
    wrist = ((bones[0][0], bones[0][1]), (bones[1][0], bones[1][1]), (bones[2][0], bones[2][1]))
    _abyss_vein(image, wrist, bones, MAGENTA, 0.5)
    for finger in range(5):
        first, second = bones[3 + finger * 2], bones[4 + finger * 2]
        tip = (second[0] + (second[2] - second[0]) * 0.7, second[1] + (second[3] - second[1]) * 0.7)
        _abyss_vein(image, ((bones[2][2], bones[2][3]), (first[2], first[3]), tip), bones,
                    MAGENTA if finger == 2 else INDIGO, finger * 1.7, glow=0)
        _foam_cap(image, second[2], second[3] + 0.6, 1.3 * scale)
        for rise in range(1 + (finger + int(mirror)) % 2):
            _tinted_bubble(image, second[2] + rng.uniform(-1.5, 1.5), second[3] - 4.5 - rise * 6.0 - rng.uniform(0, 2),
                           rng.choice((1.6, 2.0, 2.4)), ABYSS_CYAN if (finger + rise) % 2 else MAGENTA)


def _pool(image: Image.Image, cx: float, cy: float, half_width: float, back: bool) -> None:
    """A dark liquid circle on the surface: the back half (or the front half drawn over the hand rising from it)
    of its magenta rim and dashed indigo inner ring, its black middle and glow drawn with the back."""
    ry = half_width * 0.32
    if back:
        _halo(image, cx, cy, half_width + 7.0, ry + 3.0, MAGENTA, 110)
        _oval(image, cx, cy, half_width, ry, lambda x, y, r: rgba((4, 2, 10)) if r < 0.85 else None)
    _ring(image, cx, cy, half_width, ry, lambda a: rgba(MAGENTA) if (math.sin(a) < 0) == back else None)
    _ring(image, cx, cy, half_width * 0.68, ry * 0.68,
          lambda a: rgba(INDIGO, 230) if (math.sin(a) < 0) == back and int(math.degrees(a) / 20) % 2 else None)


def abyss_hands_art() -> Image.Image:
    """Hands of the Abyss, the Grasp of the Deep: three giant hands of dark water and foam rising out of glowing
    circles in a black sea, veins of indigo and magenta light inside them, bubbles streaming off their fingers, the
    middle one clutching a small struggling figure."""
    width, height = ART_SIZE
    image = Image.new("RGBA", ART_SIZE)
    _band_fill(image, ((0.0, (6, 4, 16)), (0.55, (18, 10, 40)), (1.0, (30, 14, 58))), 0, height)
    rng = random.Random(131)
    for y in range(ABYSS_SURFACE):
        for x in range(width):
            shaft = (x + y * 0.4) % 42.0
            fade = (1.0 - y / ABYSS_SURFACE) * (1.0 - abs(shaft - 4.5) / 4.5)
            if shaft < 9.0 and (fade > 0.45 or dither(x, y, fade / 0.45)):
                blend(image, x, y, rgba(INDIGO, 34 if fade > 0.45 else 22))
    for _ in range(36):
        blend(image, rng.randrange(width), rng.randrange(ABYSS_SURFACE),
              rgba(rng.choice((INDIGO, MAGENTA, ABYSS_CYAN, (180, 160, 255))), rng.choice((90, 150, 220))))
    for x in range(width):
        top = ABYSS_SURFACE + int(round(0.7 * math.sin(x / 4.0)))
        for y in range(top, height):
            image.putpixel((x, y), rgba(mix((14, 6, 28), (4, 2, 10), (y - top) / max(1, height - top))))
        image.putpixel((x, top), rgba((70, 44, 130)))
    for y in range(ABYSS_SURFACE + 2, height, 3):
        for x in range(width):
            if math.sin(x * 0.45 + y * 1.7) > 0.8:
                blend(image, x, y, rgba(INDIGO, 110))
    for cx, cy, half_width in ABYSS_POOLS:
        _pool(image, cx, cy, half_width, back=True)
    left_x, left_y, _ = ABYSS_POOLS[0]
    right_x, right_y, _ = ABYSS_POOLS[2]
    _open_hand(image, left_x, left_y, 0.86, -13.0, False, rng)
    _open_hand(image, right_x, right_y, 0.92, 12.0, True, rng)
    # The middle hand: forearm and fist, the captive, the fingers round it and the thumb across it.
    mid_x, mid_y, _ = ABYSS_POOLS[1]
    back = _place(FIST_BACK, mid_x, mid_y, 1.0, 0.0)
    fingers = _place(FIST_FINGERS, mid_x, mid_y, 1.0, 0.0)
    thumb = _place(FIST_THUMB, mid_x, mid_y, 1.0, 0.0)
    _abyss_body(image, back, 1.5, mid_y)
    _abyss_vein(image, ((mid_x + 1.0, mid_y + 1.0), (mid_x - 1.0, mid_y - 12.0), (mid_x + 1.0, mid_y - 24.0),
                        (mid_x - 3.0, mid_y - 30.0)), back, MAGENTA, 0.2)
    _abyss_vein(image, ((mid_x - 1.0, mid_y - 12.0), (mid_x - 3.5, mid_y - 20.0)), back, INDIGO, 2.0)
    _silhouette(image, int(mid_x) - 5, int(mid_y) - 54, CAPTIVE, rgba((214, 250, 246)), (8, 4, 18, 255))
    for bone in fingers:
        _abyss_body(image, (bone,), 0.0, mid_y)
        _abyss_vein(image, ((bone[0] - 1.0, bone[1]), (bone[2] + 1.5, bone[3])), (bone,), INDIGO, bone[1], glow=0)
        _foam_cap(image, bone[2] + 0.5, bone[3] - 0.4, 1.1)
    _abyss_body(image, thumb, 0.8, mid_y)
    _abyss_vein(image, ((thumb[0][0], thumb[0][1]), (thumb[0][2], thumb[0][3]), (thumb[1][2], thumb[1][3])),
                thumb, MAGENTA, 1.0)
    for index in range(6):
        t = index / 5
        _tinted_bubble(image, mid_x + 10.0 + 3.0 * math.sin(index * 1.9), mid_y - 28.0 - t * 32.0,
                       1.6 + 1.2 * (1.0 - t), ABYSS_CYAN if index % 2 else MAGENTA)
    for cx, cy, half_width in ABYSS_POOLS:
        for lump in range(6):
            offset = (lump - 2.5) / 2.5
            _foam_cap(image, cx + offset * half_width * 0.45 + rng.uniform(-0.8, 0.8),
                      cy - 1.2 + abs(offset) * 0.8 - rng.uniform(0.0, 1.0), rng.choice((1.2, 1.6, 2.0)))
        _pool(image, cx, cy, half_width, back=False)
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
    "ocean_god_art": ocean_god_art,
    "thousand_gate_art": thousand_gate_art,
    "heavens_drop_art": heavens_drop_art,
    "abyss_hands_art": abyss_hands_art,
    "bubble": gui_bubble,
    "glow": gui_glow,
    "ring": gui_ring,
    "spark": gui_spark,
    "frame": gui_frame,
}
"""Selection screen textures by name (``textures/gui/ultimate/<name>.png``)."""
ART_NAMES = ("apocalypse_art", "singularity_art", "ocean_god_art", "thousand_gate_art", "heavens_drop_art",
             "abyss_hands_art")
"""The abilities' pictures, in the selection screen's order."""
OPAQUE_ART = ("singularity_art", "ocean_god_art", "thousand_gate_art", "heavens_drop_art", "abyss_hands_art")
"""Pictures checked to have no see-through pixel (``apocalypse_art`` ships with a few half-transparent stars, which
the card's dark backing shows through unnoticed)."""
SIZES = {**{name: ART_SIZE for name in ART_NAMES}, "bubble": (16, 16), "glow": (64, 64), "ring": (64, 64),
         "spark": (16, 16), "frame": (FRAME_SIZE, FRAME_SIZE), "rainbow_foam": (BLOCK, BLOCK * RAINBOW_FRAMES)}
"""Each texture's size where it is not a plain 16 x 16 block."""
RAINBOW_MCMETA = {"animation": {"frametime": RAINBOW_FRAME_TICKS, "interpolate": True}}
TRANSLUCENT_BLOCKS = ("hardened_bubble", "wet_soap")
"""Blocks drawn with partly transparent pixels (they need the translucent render layer)."""


def outputs(resources: Path) -> tuple[dict[Path, Image.Image], dict[Path, str]]:
    """Every image and text file this generator writes.

    Raises:
        ArtError: if a texture comes out at the wrong size, a translucent block has no see-through pixel or an
            opaque picture has one.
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
    for name in OPAQUE_ART:
        if any(pixel[3] != 255 for pixel in _pixels(images[textures / "gui" / "ultimate" / f"{name}.png"])):
            raise ArtError(f"{name} should be opaque")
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
