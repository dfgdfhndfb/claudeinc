#!/usr/bin/env python3
"""Generate the sprites and particle definitions of the mod's styled particles (``BubbleParticles``).

Every sprite is drawn analytically at four times its size and averaged down, so edges are smooth. Sprites meant
to be tinted by the game (magic sparks, runes, rings, shards, smoke, glowing bubbles) are white or grey; the rest
carry their own colours. Writes ``textures/particle/<sprite>.png`` and ``particles/<type>.json``, and with
``--sheet`` a labelled contact sheet of every sprite for review.
"""

from __future__ import annotations

import argparse
import colorsys
import json
import math
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Callable

import numpy as np

from generate_armor_assets import encode_png
import visual_style

MOD_ID = "bubblegun"
DEFAULT_RESOURCES = Path("src/main/resources")
SUPERSAMPLE = 4

Image = np.ndarray
"""Float RGBA image, shape (size, size, 4), values 0..1, colour not premultiplied."""


# ---------------------------------------------------------------------------------------------------------------
# Drawing helpers: fields over a supersampled grid of points in -1..1
# ---------------------------------------------------------------------------------------------------------------

@dataclass(frozen=True)
class Grid:
    """The sample points of a sprite: x to the right, y down, both -1..1 across the sprite."""

    x: np.ndarray
    y: np.ndarray

    @property
    def r(self) -> np.ndarray:
        return np.hypot(self.x, self.y)

    @property
    def angle(self) -> np.ndarray:
        return np.arctan2(self.y, self.x)


def grid(size: int) -> Grid:
    """Sample points for a sprite of ``size`` pixels, supersampled."""
    n = size * SUPERSAMPLE
    coords = (np.arange(n) + 0.5) / n * 2.0 - 1.0
    y, x = np.meshgrid(coords, coords, indexing="ij")
    return Grid(x, y)


def smooth(edge0: float, edge1: float, value: np.ndarray) -> np.ndarray:
    """Smoothstep of ``value`` from ``edge0`` to ``edge1`` (either order)."""
    t = np.clip((value - edge0) / (edge1 - edge0), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def band(value: np.ndarray, center: float, half_width: float, softness: float) -> np.ndarray:
    """1 within ``half_width`` of ``center``, fading to 0 over ``softness`` beyond it."""
    distance = np.abs(value - center)
    return 1.0 - smooth(half_width, half_width + softness, distance)


def segment_distance(g: Grid, ax: float, ay: float, bx: float, by: float) -> np.ndarray:
    """Distance of every point from the segment a-b."""
    dx, dy = bx - ax, by - ay
    length2 = dx * dx + dy * dy
    t = np.clip(((g.x - ax) * dx + (g.y - ay) * dy) / max(length2, 1e-9), 0.0, 1.0)
    return np.hypot(g.x - (ax + t * dx), g.y - (ay + t * dy))


def polygon_inside(g: Grid, points: list[tuple[float, float]]) -> np.ndarray:
    """1 inside a convex polygon (its corners in either winding order), 0 outside."""
    left = np.ones_like(g.x, dtype=bool)
    right = np.ones_like(g.x, dtype=bool)
    for (ax, ay), (bx, by) in zip(points, points[1:] + points[:1]):
        side = (bx - ax) * (g.y - ay) - (by - ay) * (g.x - ax)
        left &= side >= 0.0
        right &= side <= 0.0
    return (left | right).astype(float)


def rgba(colour: tuple[float, float, float], alpha: np.ndarray) -> Image:
    """A flat colour (0..1 components) with a per-point alpha."""
    image = np.zeros(alpha.shape + (4,))
    image[..., 0], image[..., 1], image[..., 2] = colour
    image[..., 3] = np.clip(alpha, 0.0, 1.0)
    return image


def over(top: Image, bottom: Image) -> Image:
    """``top`` composited over ``bottom``."""
    a_top, a_bottom = top[..., 3:4], bottom[..., 3:4]
    alpha = a_top + a_bottom * (1.0 - a_top)
    colour = np.where(alpha > 1e-6, (top[..., :3] * a_top + bottom[..., :3] * a_bottom * (1.0 - a_top))
                      / np.maximum(alpha, 1e-6), 0.0)
    return np.concatenate([colour, alpha], axis=-1)


def unit(colour: tuple[int, int, int]) -> tuple[float, float, float]:
    """A 0..255 colour as 0..1 components."""
    return colour[0] / 255.0, colour[1] / 255.0, colour[2] / 255.0


def hue_colour(hue: np.ndarray, saturation: float, value: float) -> np.ndarray:
    """Rainbow colours for an array of hues (0..1, wrapping), shape (..., 3)."""
    h = (hue % 1.0) * 6.0
    c = value * saturation
    x = c * (1.0 - np.abs(h % 2.0 - 1.0))
    zeros = np.zeros_like(h)
    sector = np.floor(h).astype(int) % 6
    r = np.choose(sector, [c, x, zeros, zeros, x, c])
    gr = np.choose(sector, [x, c, c, x, zeros, zeros])
    b = np.choose(sector, [zeros, zeros, x, c, c, x])
    m = value - c
    return np.stack([r + m, gr + m, b + m], axis=-1)


PIXEL_ART = frozenset({"magic_spark", "energy_mote", "light_ring", "energy_shard", "crystal_shard", "smoke_wisp",
                       "spark_streak", "slash", "impact_flash", "metal_spark", "rune"})
"""The combat particles, drawn as pixel art in the game's style: their coverage cut into flat steps."""

PIXEL_LEVELS = 4
PIXEL_FLOOR = 0.2
PIXEL_DITHER = 0.5
BAYER = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]], dtype=float) / 16.0


def stepped(alpha: np.ndarray) -> np.ndarray:
    """A 0..1 coverage cut into ``PIXEL_LEVELS`` flat steps, dithered in a fixed pattern only where two steps
    meet, and empty below a floor so the sprite ends in a clean pixel edge."""
    n = alpha.shape[0]
    threshold = np.tile(BAYER, (n // 4 + 1, n // 4 + 1))[:n, :n]
    lifted = np.clip(alpha, 0.0, 1.0) ** 0.8
    steps = np.floor(lifted * PIXEL_LEVELS + (threshold - 0.5) * PIXEL_DITHER + 0.5) / PIXEL_LEVELS
    steps = np.where(lifted < PIXEL_FLOOR, 0.0, np.maximum(steps, 1.0 / PIXEL_LEVELS))
    return np.clip(steps, 0.0, 1.0)


def finish(image: Image, pixel_art: bool = False) -> list[list[tuple[int, int, int, int]]]:
    """Average a supersampled image down to its size (alpha-weighted colour) and convert to pixel rows; a
    pixel-art sprite also has its coverage cut into flat steps (see ``stepped``)."""
    n = image.shape[0] // SUPERSAMPLE
    blocks = image.reshape(n, SUPERSAMPLE, n, SUPERSAMPLE, 4)
    alpha = blocks[..., 3].mean(axis=(1, 3))
    if pixel_art:
        alpha = stepped(alpha)
    weighted = (blocks[..., :3] * blocks[..., 3:4]).sum(axis=(1, 3)) / np.maximum(
        blocks[..., 3:4].sum(axis=(1, 3)), 1e-6)
    out = np.concatenate([weighted, alpha[..., None]], axis=-1)
    out = np.clip(np.round(out * 255.0), 0, 255).astype(int)
    return [[tuple(int(v) for v in out[row, column]) for column in range(n)] for row in range(n)]


def glint(g: Grid, cx: float, cy: float, rx: float, ry: float, tilt: float = -0.6) -> np.ndarray:
    """A soft elliptical highlight."""
    cos, sin = math.cos(tilt), math.sin(tilt)
    u = ((g.x - cx) * cos + (g.y - cy) * sin) / rx
    v = (-(g.x - cx) * sin + (g.y - cy) * cos) / ry
    return 1.0 - smooth(0.6, 1.0, np.hypot(u, v))


# ---------------------------------------------------------------------------------------------------------------
# Sprites
# ---------------------------------------------------------------------------------------------------------------

def bubble(size: int, rim_tint: tuple[int, int, int]) -> Image:
    """A small clear bubble: a thin bright rim taking a hint of colour, an almost empty inside, a highlight top
    left and a small reflection bottom right."""
    g = grid(size)
    rim = band(g.r, 0.82, 0.05, 0.08)
    inside = (1.0 - smooth(0.8, 0.9, g.r)) * 0.12
    shade = np.clip(0.55 + 0.45 * (-(g.x + g.y) * 0.5 + 0.5), 0.0, 1.0)
    rim_colour = np.array(unit(rim_tint))[None, None, :] * (1.0 - shade[..., None] * 0.4) + shade[..., None] * 0.4
    image = np.zeros(g.x.shape + (4,))
    image[..., :3] = rim_colour
    image[..., 3] = np.clip(rim * 0.9 + inside, 0.0, 1.0)
    image = over(rgba((1.0, 1.0, 1.0), glint(g, -0.34, -0.36, 0.26, 0.13) * 0.95), image)
    return over(rgba((1.0, 1.0, 1.0), glint(g, 0.42, 0.4, 0.1, 0.06) * 0.6), image)


def iridescent_bubble(size: int, phase: float) -> Image:
    """A large soap bubble with the film's rainbow swirling over it (frames differ in ``phase``): colour bands
    strongest near the rim, a clear middle, and a bright highlight."""
    g = grid(size)
    disc = 1.0 - smooth(0.88, 0.95, g.r)
    swirl = g.angle / (2.0 * math.pi) + g.r * 1.4 + phase + 0.15 * np.sin(g.angle * 3.0 + phase * 6.0)
    film = hue_colour(swirl, 0.55, 1.0)
    alpha = disc * (0.1 + 0.55 * smooth(0.45, 0.9, g.r))
    image = np.concatenate([film, alpha[..., None]], axis=-1)
    rim = band(g.r, 0.9, 0.025, 0.05)
    image = over(rgba((0.95, 0.98, 1.0), rim * 0.85), image)
    image = over(rgba((1.0, 1.0, 1.0), glint(g, -0.38, -0.4, 0.3, 0.14) * 0.95), image)
    return over(rgba((1.0, 1.0, 1.0), glint(g, 0.45, 0.44, 0.12, 0.07) * 0.55), image)


def glowing_bubble(size: int) -> Image:
    """A bubble of energy (white, tinted by the game): a soft halo, a bright rim and a highlight."""
    g = grid(size)
    halo = np.exp(-((g.r - 0.62) / 0.28) ** 2) * 0.45 * (1.0 - smooth(0.9, 1.0, g.r))
    rim = band(g.r, 0.62, 0.05, 0.07)
    inside = (1.0 - smooth(0.6, 0.68, g.r)) * 0.22
    image = rgba((1.0, 1.0, 1.0), np.maximum(np.maximum(halo, rim), inside))
    return over(rgba((1.0, 1.0, 1.0), glint(g, -0.25, -0.27, 0.18, 0.09)), image)


def bubble_pop(size: int, frame: int) -> Image:
    """A bubble popping: the rim breaking into arcs flying apart with droplets, fading (frames 0-3)."""
    g = grid(size)
    progress = frame / 3.0
    radius = 0.45 + 0.4 * progress
    gaps = 0.5 + 0.5 * np.cos(g.angle * 6.0 + 0.4)
    arcs = band(g.r, radius, 0.035 * (1.0 - progress * 0.5), 0.05) * smooth(0.25 + progress * 0.5, 0.6, gaps)
    droplets = np.zeros_like(g.x)
    for index in range(8):
        a = index * math.pi / 4.0 + 0.2
        d = radius + 0.12 + 0.1 * progress
        droplets = np.maximum(droplets, 1.0 - smooth(0.035, 0.06, np.hypot(g.x - math.cos(a) * d,
                                                                         g.y - math.sin(a) * d)))
    alpha = np.maximum(arcs, droplets * (0.3 + 0.7 * progress)) * (1.0 - progress * 0.55)
    return rgba((0.92, 0.98, 1.0), alpha)


def foam_flake(size: int, seed: int) -> Image:
    """A flake of foam: a few soft round lumps, lit from the top left, white with cool shadows."""
    g = grid(size)
    rng = np.random.default_rng(seed)
    density = np.zeros_like(g.x)
    for _ in range(4):
        cx, cy = rng.uniform(-0.35, 0.35, 2)
        radius = rng.uniform(0.28, 0.45)
        density = np.maximum(density, 1.0 - np.hypot(g.x - cx, g.y - cy) / radius)
    alpha = smooth(0.0, 0.25, density)
    light = np.clip(0.75 + 0.25 * (-(g.x + g.y)) + density * 0.2, 0.0, 1.0)
    colour = np.stack([0.86 + 0.14 * light, 0.9 + 0.1 * light, 0.95 + 0.05 * light], axis=-1)
    return np.concatenate([colour, alpha[..., None]], axis=-1)


def foam_puff(size: int) -> Image:
    """A soft rounded cloud of foam, brighter on top, its edge feathered."""
    g = grid(size)
    lumps = [(0.0, 0.12, 0.62), (-0.38, -0.02, 0.42), (0.36, -0.05, 0.45), (0.0, -0.3, 0.42)]
    density = np.max([1.0 - np.hypot(g.x - cx, g.y - cy) / r for cx, cy, r in lumps], axis=0)
    alpha = smooth(0.0, 0.45, density) * 0.85
    light = np.clip(0.8 - g.y * 0.25, 0.0, 1.0)
    colour = np.stack([0.9 + 0.1 * light, 0.93 + 0.07 * light, 0.97 + 0.03 * light], axis=-1)
    return np.concatenate([colour, alpha[..., None]], axis=-1)


def soap_droplet(size: int) -> Image:
    """A falling droplet of soapy water: a teardrop, clear blue with a white highlight."""
    g = grid(size)
    body = 1.0 - smooth(0.4, 0.48, np.hypot(g.x, (g.y - 0.2) * 1.0))
    tip = polygon_inside(g, [(0.0, -0.75), (0.36, 0.05), (-0.36, 0.05)]) * (g.y < 0.2)
    shape = np.clip(np.maximum(body, tip), 0.0, 1.0)
    image = rgba(unit((150, 220, 245)), shape * 0.8)
    return over(rgba((1.0, 1.0, 1.0), glint(g, -0.12, 0.12, 0.1, 0.16, 0.3) * shape), image)


def magic_spark(size: int) -> Image:
    """A twinkling four-pointed star (white, tinted by the game) with a soft round glow."""
    g = grid(size)
    ax, ay = np.abs(g.x), np.abs(g.y)
    star = np.exp(-ax * 9.0) * np.exp(-ay * 1.6) + np.exp(-ay * 9.0) * np.exp(-ax * 1.6)
    glow = np.exp(-(g.r / 0.3) ** 2) * 0.6
    return rgba((1.0, 1.0, 1.0), np.clip(np.maximum(star, glow) * (1.0 - smooth(0.85, 1.0, g.r)), 0.0, 1.0))


def energy_mote(size: int) -> Image:
    """A soft dot of light (white, tinted by the game)."""
    g = grid(size)
    return rgba((1.0, 1.0, 1.0), np.exp(-(g.r / 0.42) ** 2) * (1.0 - smooth(0.9, 1.0, g.r))
                + (1.0 - smooth(0.12, 0.22, g.r)) * 0.4)


RUNES: list[list[tuple[float, float, float, float]]] = [
    [(-0.5, -0.6, 0.0, 0.6), (0.0, 0.6, 0.5, -0.6), (-0.3, 0.0, 0.3, 0.0)],
    [(0.0, -0.65, 0.0, 0.65), (0.0, -0.3, 0.45, -0.6), (0.0, 0.1, -0.45, -0.2)],
    [(-0.5, -0.5, 0.5, -0.5), (0.5, -0.5, -0.5, 0.5), (-0.5, 0.5, 0.5, 0.5)],
    [(-0.45, -0.6, -0.45, 0.6), (0.45, -0.6, 0.45, 0.6), (-0.45, 0.0, 0.45, 0.0), (0.0, -0.6, 0.0, -0.2)],
    [(0.0, -0.65, 0.5, 0.0), (0.5, 0.0, 0.0, 0.65), (0.0, 0.65, -0.5, 0.0), (-0.5, 0.0, 0.0, -0.65)],
    [(-0.5, 0.6, 0.0, -0.6), (0.0, -0.6, 0.5, 0.6), (-0.6, 0.15, 0.6, 0.15), (0.0, -0.6, 0.0, -0.2)],
]


def rune(size: int, index: int) -> Image:
    """A small glowing glyph (white, tinted by the game): thin strokes inside a faint circle."""
    g = grid(size)
    strokes = np.full_like(g.x, 10.0)
    for ax, ay, bx, by in RUNES[index]:
        strokes = np.minimum(strokes, segment_distance(g, ax * 0.8, ay * 0.8, bx * 0.8, by * 0.8))
    line = 1.0 - smooth(0.045, 0.09, strokes)
    glow = np.exp(-(strokes / 0.16) ** 2) * 0.45
    circle = band(g.r, 0.88, 0.02, 0.04) * 0.5
    return rgba((1.0, 1.0, 1.0), np.clip(np.maximum(np.maximum(line, glow), circle), 0.0, 1.0))


def light_ring(size: int) -> Image:
    """A thin ring of light with a soft glow either side (white, tinted by the game)."""
    g = grid(size)
    return rgba((1.0, 1.0, 1.0), np.clip(band(g.r, 0.8, 0.025, 0.05) + np.exp(-((g.r - 0.8) / 0.1) ** 2) * 0.5,
                                         0.0, 1.0))


def energy_shard(size: int, slim: float) -> Image:
    """A diamond-shaped fragment of energy (white, tinted by the game), its two halves shaded differently."""
    g = grid(size)
    shape = polygon_inside(g, [(0.0, -0.85), (slim, 0.0), (0.0, 0.85), (-slim, 0.0)])
    facet = np.where(g.x < 0.0, 1.0, 0.72)
    image = np.zeros(g.x.shape + (4,))
    image[..., 0] = image[..., 1] = image[..., 2] = facet
    image[..., 3] = shape
    glow = rgba((1.0, 1.0, 1.0), np.exp(-(np.hypot(g.x / max(slim, 0.1), g.y / 0.85) / 0.9) ** 2) * 0.35)
    return over(image, glow)


def metal_spark(size: int) -> Image:
    """A hot spark of struck metal: a white core in an orange glow."""
    g = grid(size)
    core = 1.0 - smooth(0.12, 0.25, g.r)
    glow = np.exp(-(g.r / 0.45) ** 2)
    image = rgba(unit((255, 150, 50)), glow * 0.85)
    return over(rgba(unit((255, 245, 200)), core), image)


def crystal_shard(size: int, points: list[tuple[float, float]]) -> Image:
    """A splinter of crystal (pale, tinted by the game): a faceted triangle with a bright edge."""
    g = grid(size)
    shape = polygon_inside(g, points)
    (ax, ay), (bx, by), (cx, cy) = points
    mx, my = (ax + bx + cx) / 3.0, (ay + by + cy) / 3.0
    facet = np.where((g.x - mx) * (by - ay) - (g.y - my) * (bx - ax) > 0.0, 0.95, 0.7)
    image = np.zeros(g.x.shape + (4,))
    image[..., 0] = image[..., 1] = image[..., 2] = facet
    image[..., 3] = shape * 0.9
    edge = np.full_like(g.x, 10.0)
    for (px, py), (qx, qy) in zip(points, points[1:] + points[:1]):
        edge = np.minimum(edge, segment_distance(g, px, py, qx, qy))
    return over(rgba((1.0, 1.0, 1.0), (1.0 - smooth(0.02, 0.06, edge)) * shape), image)


def dust_mote(size: int, seed: int) -> Image:
    """A speck of dust: an irregular grey grain."""
    g = grid(size)
    rng = np.random.default_rng(seed)
    density = np.zeros_like(g.x)
    for _ in range(3):
        cx, cy = rng.uniform(-0.25, 0.25, 2)
        density = np.maximum(density, 1.0 - np.hypot(g.x - cx, g.y - cy) / rng.uniform(0.25, 0.4))
    return rgba(unit((168, 160, 150)), smooth(0.0, 0.3, density) * 0.85)


def smoke_wisp(size: int, seed: int) -> Image:
    """A soft curl of smoke (grey, tinted by the game), thinner at the edges."""
    g = grid(size)
    rng = np.random.default_rng(seed)
    density = np.zeros_like(g.x)
    for _ in range(6):
        cx, cy = rng.uniform(-0.4, 0.4, 2)
        density += np.exp(-(np.hypot(g.x - cx, g.y - cy) / rng.uniform(0.25, 0.45)) ** 2)
    density = np.clip(density / 2.0, 0.0, 1.0) * (1.0 - smooth(0.75, 1.0, g.r))
    return rgba((0.85, 0.85, 0.88), smooth(0.05, 0.8, density) * 0.75)


# ---------------------------------------------------------------------------------------------------------------
# The particle types and their sprites
# ---------------------------------------------------------------------------------------------------------------

@dataclass(frozen=True)
class Sprite:
    name: str
    size: int
    draw: Callable[[], Image]


def spark_streak(size: int) -> Image:
    """A streak of a flying spark (white, tinted by the game): a bright line along x, thickest in the middle and
    tapering to both ends, in a soft glow. The game turns it along the spark's flight."""
    g = grid(size)
    along = np.clip(1.0 - np.abs(g.x) / 0.95, 0.0, 1.0)
    width = 0.06 + 0.1 * along
    core = (1.0 - smooth(width * 0.6, width, np.abs(g.y))) * np.clip(along * 2.5, 0.0, 1.0)
    glow = np.exp(-(g.y / (width * 2.0)) ** 2) * along * 0.35
    return rgba((1.0, 1.0, 1.0), np.clip(np.maximum(core, glow), 0.0, 1.0))


def slash(size: int) -> Image:
    """A crescent of a blade's cut (white, tinted by the game): a bright arc over the top of the sprite, thick in
    the middle and sharp at both ends, with a soft glow under it. The game turns it along the cut."""
    g = grid(size)
    cy = 0.95
    radius = 1.25
    distance = np.hypot(g.x, g.y - cy)
    angle = np.arctan2(g.x, cy - g.y)
    span = 1.0 - np.clip(np.abs(angle) / 0.95, 0.0, 1.0)
    thickness = 0.05 + 0.26 * span ** 0.7
    arc = (1.0 - smooth(thickness * 0.6, thickness, np.abs(distance - radius))) * (span > 0.0)
    edge = (1.0 - smooth(0.0, thickness * 0.5, np.abs(distance - (radius - thickness * 0.4)))) * span
    glow = np.exp(-((distance - radius + 0.1) / (thickness * 2.5 + 0.02)) ** 2) * span * 0.4
    alpha = np.clip(np.maximum(np.maximum(arc * 0.85, edge), glow), 0.0, 1.0) * (1.0 - smooth(0.92, 1.0, g.r))
    return rgba((1.0, 1.0, 1.0), alpha)


def impact_flash(size: int, frame: int) -> Image:
    """A flash of a blow landing (white, tinted by the game), four frames: a burning core throwing out eight
    sharp rays that grow, thin and fade, with a ring of light running out round them."""
    g = grid(size)
    progress = frame / 3.0
    rays = np.zeros_like(g.x)
    for index in range(8):
        ray_angle = index * math.pi / 4.0 + (0.18 if index % 2 else 0.0)
        reach = (0.55 if index % 2 else 0.95) * (0.55 + 0.45 * progress)
        u = g.x * math.cos(ray_angle) + g.y * math.sin(ray_angle)
        v = -g.x * math.sin(ray_angle) + g.y * math.cos(ray_angle)
        taper = np.clip(1.0 - u / reach, 0.0, 1.0) * (u > 0.0)
        rays = np.maximum(rays, (1.0 - smooth(0.02 * taper, 0.13 * taper + 0.01, np.abs(v))) * taper ** 0.5)
    core = np.exp(-(g.r / (0.26 - 0.1 * progress)) ** 2)
    ring = band(g.r, 0.35 + 0.5 * progress, 0.02, 0.05) * (0.8 - 0.5 * progress)
    alpha = np.maximum(np.maximum(rays * (1.0 - 0.45 * progress), core), ring)
    return rgba((1.0, 1.0, 1.0), np.clip(alpha * (1.0 - smooth(0.92, 1.0, g.r)), 0.0, 1.0))


def pastel(index: int) -> tuple[int, int, int]:
    """One of the style's pastels, for the rims of plain bubbles."""
    return visual_style.PASTELS[index % len(visual_style.PASTELS)]


PARTICLES: dict[str, list[Sprite]] = {
    "tiny_bubble": [Sprite(f"tiny_bubble_{i}", 16, lambda i=i: bubble(16, pastel(i))) for i in range(3)],
    "iridescent_bubble": [Sprite(f"iridescent_bubble_{i}", 32, lambda i=i: iridescent_bubble(32, i / 4.0))
                          for i in range(4)],
    "glowing_bubble": [Sprite("glowing_bubble", 32, lambda: glowing_bubble(32))],
    "bubble_pop": [Sprite(f"bubble_pop_{i}", 16, lambda i=i: bubble_pop(16, i)) for i in range(4)],
    "foam_flake": [Sprite(f"foam_flake_{i}", 16, lambda i=i: foam_flake(16, 11 + i)) for i in range(3)],
    "foam_puff": [Sprite("foam_puff", 32, lambda: foam_puff(32))],
    "soap_droplet": [Sprite("soap_droplet", 16, lambda: soap_droplet(16))],
    "magic_spark": [Sprite("magic_spark", 16, lambda: magic_spark(16))],
    "energy_mote": [Sprite("energy_mote", 16, lambda: energy_mote(16))],
    "rune": [Sprite(f"rune_{i}", 32, lambda i=i: rune(32, i)) for i in range(len(RUNES))],
    "light_ring": [Sprite("light_ring", 32, lambda: light_ring(32))],
    "energy_shard": [Sprite(f"energy_shard_{i}", 16, lambda i=i: energy_shard(16, 0.32 + 0.14 * i))
                     for i in range(2)],
    "metal_spark": [Sprite("metal_spark", 8, lambda: metal_spark(8))],
    "crystal_shard": [
        Sprite("crystal_shard_0", 16, lambda: crystal_shard(16, [(-0.2, -0.8), (0.6, 0.5), (-0.5, 0.6)])),
        Sprite("crystal_shard_1", 16, lambda: crystal_shard(16, [(0.1, -0.85), (0.45, 0.7), (-0.4, 0.3)])),
        Sprite("crystal_shard_2", 16, lambda: crystal_shard(16, [(-0.6, -0.5), (0.7, -0.2), (-0.1, 0.75)])),
    ],
    "dust_mote": [Sprite(f"dust_mote_{i}", 8, lambda i=i: dust_mote(8, 30 + i)) for i in range(2)],
    "smoke_wisp": [Sprite(f"smoke_wisp_{i}", 32, lambda i=i: smoke_wisp(32, 50 + i)) for i in range(2)],
    "spark_streak": [Sprite("spark_streak", 16, lambda: spark_streak(16))],
    "slash": [Sprite("slash", 32, lambda: slash(32))],
    "impact_flash": [Sprite(f"impact_flash_{i}", 32, lambda i=i: impact_flash(32, i)) for i in range(4)],
}


def contact_sheet(images: dict[str, list[list[tuple[int, int, int, int]]]], path: Path) -> None:
    """A labelled sheet of every sprite, enlarged, on a dark and a light background (for review only)."""
    from PIL import Image as PilImage, ImageDraw

    cell = 96
    names = list(images)
    columns = 8
    rows = math.ceil(len(names) / columns)
    sheet = PilImage.new("RGBA", (columns * cell, rows * (cell + 14) * 2), (0, 0, 0, 255))
    draw = ImageDraw.Draw(sheet)
    for half, background in enumerate(((34, 40, 56, 255), (200, 206, 214, 255))):
        top = half * rows * (cell + 14)
        draw.rectangle([0, top, columns * cell, top + rows * (cell + 14)], fill=background)
        for index, name in enumerate(names):
            pixels = images[name]
            size = len(pixels)
            sprite = PilImage.new("RGBA", (size, size))
            sprite.putdata([pixel for row in pixels for pixel in row])
            scale = (cell - 16) // size
            sprite = sprite.resize((size * scale, size * scale), PilImage.NEAREST)
            x = (index % columns) * cell + (cell - sprite.width) // 2
            y = top + (index // columns) * (cell + 14) + 4
            sheet.alpha_composite(sprite, (x, y))
            draw.text(((index % columns) * cell + 4, y + cell - 8), name,
                      fill=(230, 230, 230, 255) if half == 0 else (20, 20, 30, 255))
    sheet.save(path)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    parser = argparse.ArgumentParser(description="Generate the styled particle sprites and definitions.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES)
    parser.add_argument("--sheet", type=Path, help="also write a contact sheet of every sprite here")
    args = parser.parse_args(argv)
    assets = args.resources / "assets" / MOD_ID
    drawn: dict[str, list[list[tuple[int, int, int, int]]]] = {}
    try:
        for particle, sprites in PARTICLES.items():
            for sprite in sprites:
                pixels = finish(sprite.draw(), particle in PIXEL_ART)
                drawn[sprite.name] = pixels
                path = assets / "textures" / "particle" / f"{sprite.name}.png"
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(encode_png(pixels))
            definition = {"textures": [f"{MOD_ID}:{sprite.name}" for sprite in sprites]}
            out = assets / "particles" / f"{particle}.json"
            out.write_text(json.dumps(definition, indent=2) + "\n", encoding="utf-8")
        if args.sheet:
            contact_sheet(drawn, args.sheet)
    except OSError as error:
        print(f"error: {error}", file=sys.stderr)
        return 1
    print(f"wrote {len(drawn)} sprites for {len(PARTICLES)} particles")
    return 0


if __name__ == "__main__":
    sys.exit(main())
