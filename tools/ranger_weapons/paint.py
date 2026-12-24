"""Paints the faces of the ranger weapons' cubes by material, in the weapon's palette (``palette.py``).

One call paints one face: :func:`paint_face` returns its texels as RGBA floats 0..1, shape (height, width, 4).
The light baked in is gentle (the game lights faces itself) and goes where a hand painter would put it: bevels
catching light on the top and left edges, polish bands on metal, grain in wood, grooves between scales, cracks in
ice and magma, bubbles in glass. Translucent materials (string, film, bubble, crystal, ice, venom glass, lens,
jelly, membrane) come out with alpha below 1; the model's layer config decides how they are drawn.

Materials (a cube's material name may carry a suffix: ``crystal_left`` paints as ``crystal``, the longest known
prefix wins, so ``venom_glass_tank`` is ``venom_glass``):

* shared with the summoner armour atlas: ``metal``, ``trim``, ``dark``, ``pearl``, ``suit``, ``crystal``,
  ``channel``, ``bubble``, ``film``, ``membrane``, ``eye``;
* the ranger's own: ``wood`` (warm wood with grain and knots), ``string`` (a translucent twisted bowstring),
  ``scale`` (overlapping scales), ``filigree`` (gold wire scrolls over dark metal), ``gold`` (polished gold),
  ``dark_silver`` (blackened brushed silver), ``ice`` (cracked translucent ice with frozen bubbles), ``magma``
  (black crust over glowing cracks), ``venom_glass`` (toxic glass with rising bubbles), ``rune`` (dark metal cut
  with glowing runes), ``glow`` (pure energy), ``grip`` (a leather wrap), ``lens`` (scope glass), ``foam``,
  ``jelly``, ``rainbow`` (an iridescent shell), ``tooth`` and ``flesh`` (the living weapons), ``orb`` and
  ``inclusion`` (as ``bubble`` and ``crystal``, for the bones the geo system draws as spheres or lit crystals).

Run ``python3 -m tools.ranger_weapons.paint --preview FILE`` for a sheet of every material in every palette.
"""

from __future__ import annotations

import argparse
import colorsys
import math
import sys
from pathlib import Path
from typing import Callable

import numpy as np

from .palette import PALETTES, RGB, WeaponPalette

FACES = ("north", "south", "east", "west", "up", "down")
"""Bedrock face names; ``up`` faces are painted brighter and ``down`` faces darker."""

Painter = Callable[["_Face"], tuple[np.ndarray, np.ndarray]]


# ---------------------------------------------------------------------------------------------------------------
# Face geometry and shared helpers
# ---------------------------------------------------------------------------------------------------------------

class _Face:
    """Everything a material painter needs about one face: its size, texel grids, edges, light and randomness."""

    def __init__(self, palette: WeaponPalette, width: int, height: int, seed: int, face: str, engrave: int) -> None:
        self.palette = palette
        self.width = width
        self.height = height
        self.seed = seed
        self.face = face
        self.engrave = engrave
        self.rng = np.random.default_rng(abs(seed) * 7919 + width * 31 + height + FACES.index(face) * 104729)
        xs = (np.arange(width, dtype=np.float32) + 0.5) / width
        ys = (np.arange(height, dtype=np.float32) + 0.5) / height
        self.u, self.v = np.meshgrid(xs, ys)
        self.ix, self.iy = np.meshgrid(np.arange(width, dtype=np.float32), np.arange(height, dtype=np.float32))
        self.left = self.ix
        self.top = self.iy
        self.right = width - 1 - self.ix
        self.bottom = height - 1 - self.iy
        self.edge = np.minimum(np.minimum(self.left, self.right), np.minimum(self.top, self.bottom))
        # "along" runs down the face's long side, "across" over its short side (grain, strands, channels).
        self.long_is_x = width > height
        self.along = self.u if self.long_is_x else self.v
        self.across = self.v if self.long_is_x else self.u
        self.along_texels = self.ix if self.long_is_x else self.iy
        self.across_texels = self.iy if self.long_is_x else self.ix
        self.short = min(width, height)

    def light(self) -> np.ndarray:
        """Baked light: tops bright, bottoms dark, sides a little brighter at the top."""
        if self.face == "up":
            return np.full_like(self.v, 1.1)
        if self.face == "down":
            return np.full_like(self.v, 0.72)
        return 1.07 - 0.2 * self.v

    def bevel(self, strength: float) -> np.ndarray:
        """Edge light: top and left edges catch light, bottom and right edges fall into shade."""
        shade = np.zeros_like(self.u)
        shade += np.where((self.top == 0) | (self.left == 0), strength, 0.0)
        shade -= np.where((self.bottom == 0) | (self.right == 0), strength * 1.1, 0.0)
        if self.width > 4 and self.height > 4:
            inner = (self.bottom > 0) & (self.right > 0) & (self.top > 0) & (self.left > 0)
            shade += np.where(((self.top == 1) | (self.left == 1)) & inner, strength * 0.35, 0.0)
            shade -= np.where(((self.bottom == 1) | (self.right == 1)) & inner, strength * 0.35, 0.0)
        return shade

    def noise(self, cells_x: float, cells_y: float, salt: int = 0) -> np.ndarray:
        """Smooth value noise in -1..1 with about ``cells_x`` by ``cells_y`` lattice cells over the face."""
        gx, gy = int(math.ceil(cells_x)) + 2, int(math.ceil(cells_y)) + 2
        lattice = np.random.default_rng(abs(self.seed) * 31 + salt * 977 + 11).uniform(-1.0, 1.0, (gy, gx))
        fx, fy = self.u * cells_x, self.v * cells_y
        x0, y0 = np.floor(fx).astype(int), np.floor(fy).astype(int)
        tx, ty = fx - x0, fy - y0
        sx, sy = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
        top = lattice[y0, x0] + (lattice[y0, x0 + 1] - lattice[y0, x0]) * sx
        bottom = lattice[y0 + 1, x0] + (lattice[y0 + 1, x0 + 1] - lattice[y0 + 1, x0]) * sx
        return (top + (bottom - top) * sy).astype(np.float32)

    def scratches(self, amount: float) -> np.ndarray:
        """Fine light scratches and nicks, the wear of a weapon that has been used."""
        result = np.zeros_like(self.u)
        for _ in range(int(self.width * self.height / 260 * amount)):
            x, y = self.rng.uniform(0, self.width), self.rng.uniform(0, self.height)
            angle = self.rng.uniform(0, math.pi)
            length = self.rng.uniform(2, 7)
            for step in range(int(length * 2)):
                px, py = int(x + math.cos(angle) * step * 0.5), int(y + math.sin(angle) * step * 0.5)
                if 0 <= px < self.width and 0 <= py < self.height:
                    result[py, px] += 0.09
        return result

    def rim(self) -> np.ndarray:
        """True on the face's outermost texels."""
        return self.edge == 0

    def strokes(self, mask: np.ndarray, glyphs: int, size: int, salt: int) -> None:
        """Cuts ``glyphs`` angular rune marks ``size`` texels tall into ``mask`` (in place)."""
        rng = np.random.default_rng(abs(self.seed) * 13 + salt)
        segments = ((0, 0, 0, 1), (0, 0, 1, 0), (1, 0, 1, 1), (0, 1, 1, 1), (0, 0, 1, 1), (1, 0, 0, 1),
                    (0, 0.5, 1, 0.5), (0.5, 0, 0.5, 1))
        for _ in range(glyphs):
            if self.width <= size + 2 or self.height <= size + 2:
                return
            x0 = rng.integers(1, self.width - size - 1)
            y0 = rng.integers(1, self.height - size - 1)
            for index in rng.choice(len(segments), size=3, replace=False):
                ax, ay, bx, by = segments[index]
                steps = size * 2
                for step in range(steps + 1):
                    t = step / steps
                    px = int(round(x0 + (ax + (bx - ax) * t) * (size - 1)))
                    py = int(round(y0 + (ay + (by - ay) * t) * (size - 1)))
                    mask[py, px] = True


def _colour(rgb: RGB) -> np.ndarray:
    return np.array(rgb, dtype=np.float32) / 255.0


def _blend(a: np.ndarray, b: np.ndarray, amount: np.ndarray | float) -> np.ndarray:
    """``a`` towards ``b`` by ``amount`` (per texel or one number); colours broadcast over the face."""
    weight = np.asarray(amount, dtype=np.float32)
    if weight.ndim == 2:
        weight = weight[..., None]
    return a + (b - a) * weight


def _flat(face: _Face, rgb: RGB) -> np.ndarray:
    return np.broadcast_to(_colour(rgb), (face.height, face.width, 3)).astype(np.float32)


def _opaque(face: _Face) -> np.ndarray:
    return np.ones((face.height, face.width), dtype=np.float32)


def _shade(colour: np.ndarray, shade: np.ndarray) -> np.ndarray:
    """Applies a bevel/engraving shade field: positive lifts towards light, negative darkens."""
    return colour * (1.0 + shade[..., None]) + np.clip(shade, 0.0, None)[..., None] * 0.15


def _scale_cells(face: _Face, size: float, salt: int) -> tuple[np.ndarray, np.ndarray, np.ndarray]:
    """Overlapping scales in rows shifted half a scale: per texel the distance to its scale's centre (in scale
    radii), its row-relative height (0 top .. 1 bottom) and a per-scale random value 0..1."""
    rng = np.random.default_rng(abs(face.seed) + salt)
    row_height = size * 0.62
    row = np.floor(face.iy / row_height)
    shifted = face.ix + np.mod(row, 2.0) * size / 2.0 + rng.uniform(0.0, size)
    column = np.floor(shifted / size)
    centre_x = (column + 0.5) * size
    centre_y = row * row_height
    radius = size * 0.62
    distance = np.hypot(shifted - centre_x, (face.iy - centre_y) * 1.1) / radius
    within = np.clip((face.iy - centre_y) / (row_height + 1e-6), 0.0, 1.0)
    cell_random = np.mod(np.sin(column * 12.9898 + row * 78.233 + face.seed) * 43758.5453, 1.0)
    return distance.astype(np.float32), within.astype(np.float32), cell_random.astype(np.float32)


def _voronoi(face: _Face, spacing: float, salt: int) -> tuple[np.ndarray, np.ndarray]:
    """Distances to the nearest and second nearest of scattered points about ``spacing`` texels apart."""
    nearest, second, _ = _voronoi_cells(face, spacing, salt)
    return nearest, second


def _voronoi_cells(face: _Face, spacing: float, salt: int) -> tuple[np.ndarray, np.ndarray, np.ndarray]:
    """As :func:`_voronoi`, plus a random value 0..1 per cell (the same for every texel of one cell)."""
    rng = np.random.default_rng(abs(face.seed) * 3 + salt)
    count = max(3, int((face.width + 2 * spacing) * (face.height + 2 * spacing) / (spacing * spacing)))
    points = rng.uniform((-spacing, -spacing), (face.width + spacing, face.height + spacing), (count, 2))
    values = rng.uniform(0.0, 1.0, count).astype(np.float32)
    dx = face.ix[..., None] - points[:, 0]
    dy = face.iy[..., None] - points[:, 1]
    distances = np.hypot(dx, dy)
    order = np.argsort(distances, axis=-1)
    nearest = np.take_along_axis(distances, order[..., :1], axis=-1)[..., 0]
    second = np.take_along_axis(distances, order[..., 1:2], axis=-1)[..., 0]
    return nearest.astype(np.float32), second.astype(np.float32), values[order[..., 0]]


def _film_hue(face: _Face, film: float, swirl: float) -> np.ndarray:
    """Thin-film interference colours over the face: the hue drifts with the film thickness and a swirl of noise."""
    phase = film / 650.0 + face.u * 0.55 + face.v * 0.8 + swirl * face.noise(2.5, 2.5, salt=41)
    hues = np.mod(phase, 1.0)
    rgb = np.zeros((face.height, face.width, 3), dtype=np.float32)
    for y in range(face.height):
        for x in range(face.width):
            rgb[y, x] = colorsys.hsv_to_rgb(float(hues[y, x]), 0.42, 1.0)
    return rgb


# ---------------------------------------------------------------------------------------------------------------
# Materials shared with the summoner armour atlas
# ---------------------------------------------------------------------------------------------------------------

def _metal_like(face: _Face, base_rgb: RGB, bright_rgb: RGB, bevel: float, polish_strength: float,
                engrave: int, scratch: float) -> np.ndarray:
    base, bright = _colour(base_rgb), _colour(bright_rgb)
    streaks = face.rng.normal(0.0, 0.03, face.height).astype(np.float32)[:, None]
    polish_at = face.rng.uniform(0.25, 0.75)
    polish = np.exp(-((face.u * 0.55 + face.v * 0.85 - polish_at) ** 2) / 0.018) * polish_strength
    colour = base * (face.light() * (1.0 + streaks))[..., None]
    colour = colour + (bright - base) * polish[..., None]
    shade = face.bevel(bevel) + _engraving(face, engrave) + face.scratches(scratch)
    return _shade(colour, shade)


def _engraving(face: _Face, level: int) -> np.ndarray:
    """Engraved border (level 1), with scales inside (2) and rune marks among them (3)."""
    result = np.zeros_like(face.u)
    if level <= 0 or face.short < 6:
        return result
    inset = max(2, face.short // 7)
    result += np.where(face.edge == inset, -0.32, 0.0)
    result += np.where((face.edge == inset - 1) & ((face.top == inset - 1) | (face.left == inset - 1)), 0.1, 0.0)
    inner = face.edge > inset + 1
    if level >= 2 and face.short >= 10:
        distance, _, _ = _scale_cells(face, max(4.0, min(7.0, face.short / 3.0)), salt=5)
        scales = np.where(np.abs(distance - 1.0) < 0.12, -0.22, 0.0) + np.where(distance < 0.9,
                                                                                0.08 - 0.12 * distance, 0.0)
        result += np.where(inner, scales, 0.0)
    if level >= 3 and face.short >= 14:
        runes = np.zeros(face.u.shape, dtype=bool)
        face.strokes(runes, max(1, face.width * face.height // 900), 4, salt=9)
        result += np.where(inner & runes, -0.3, 0.0)
    return result


def _metal(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    return _metal_like(face, p.metal, p.metal_light, 0.24, 0.2, face.engrave, 1.0), _opaque(face)


def _trim(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    bright = tuple(min(255, c + 40) for c in p.trim)
    colour = _metal_like(face, p.trim, bright, 0.34, 0.42, 0, 0.4)  # type: ignore[arg-type]
    if face.height <= 6 and face.width >= 8:
        colour = _shade(colour, np.where(np.mod(face.ix, 3) == 0, -0.12, 0.0))
    return colour, _opaque(face)


def _dark(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    base = tuple(round(c * 0.45) for c in p.metal)
    bright = tuple(round(c * 0.5) for c in p.metal_light)
    return _metal_like(face, base, bright, 0.24, 0.2, 0, 0.6), _opaque(face)  # type: ignore[arg-type]


def _pearl(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    base = _colour(face.palette.pearl) * 0.86
    warm = base * np.array([1.06, 0.97, 0.98], dtype=np.float32)
    cool = base * np.array([0.9, 1.0, 1.08], dtype=np.float32)
    phase = face.rng.uniform(0, math.tau)
    wobble = np.sin((face.u * 3.1 + face.v * 5.3) * math.tau * 0.6 + phase) * 0.5 + 0.5
    wobble = 0.65 * wobble + 0.35 * (np.sin((face.u * 7.7 - face.v * 2.9) * math.tau * 0.5) * 0.5 + 0.5)
    colour = _blend(cool, warm, wobble)
    colour = colour * (0.92 + 0.1 * face.light())[..., None]
    return _shade(colour, face.bevel(0.2)), _opaque(face)


def _suit(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    base = _colour(face.palette.suit)
    quilt = (np.mod(face.ix + face.iy, 7) == 0) | (np.mod(face.ix - face.iy, 7) == 0)
    colour = base * (face.light() * np.where(quilt, 0.72, 1.0))[..., None]
    colour = colour + _colour(face.palette.accent_deep) * 0.06
    return colour, _opaque(face)


def _crystal_with(face: _Face, deep_rgb: RGB, body_rgb: RGB, hot_rgb: RGB, glow: float) -> tuple[np.ndarray,
                                                                                                    np.ndarray]:
    deep, body, hot = _colour(deep_rgb), _colour(body_rgb), _colour(hot_rgb)
    distance = np.clip(np.hypot((face.u - 0.5) * 2.0, (face.v - 0.5) * 2.0) / math.sqrt(2.0), 0.0, 1.0)
    colour = _blend(deep, body, distance ** 1.4)
    colour = _blend(colour, hot, glow * (1.0 - distance) ** 2)
    facets = np.mod((face.u + face.v) * 2.6 + face.rng.uniform(0, 1), 1.0) < 0.07
    facets |= np.mod((face.u - face.v) * 1.9 + face.rng.uniform(0, 1), 1.0) < 0.05
    colour = np.where(facets[..., None], colour * 0.6 + hot * 0.4, colour)
    alpha = 0.5 + 0.38 * (1.0 - distance)
    rim = face.rim()
    colour = np.where(rim[..., None], colour * 0.4 + hot * 0.6, colour)
    alpha = np.where(rim, 0.92, alpha)
    if face.width >= 4 and face.height >= 4:
        sx, sy = max(1, face.width // 4), max(1, face.height // 5)
        colour[sy, sx] = hot
        alpha[sy, sx] = 1.0
    return colour, alpha.astype(np.float32)


def _crystal(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    deep = tuple(round(a * 0.5 + b * 0.5) for a, b in zip(p.accent_deep, p.crystal))
    return _crystal_with(face, deep, p.crystal, p.accent_hot, 0.15)  # type: ignore[arg-type]


def _inclusion(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    return _crystal_with(face, p.crystal, p.energy, p.accent_hot, 0.55)


def _channel(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    core = np.exp(-((face.across - 0.5) / 0.24) ** 2)
    accent, hot = _colour(face.palette.accent), _colour(face.palette.accent_hot)
    pulse = 0.95 + 0.05 * np.sin(face.along_texels * 0.45 + face.seed)
    colour = accent * (0.75 + 0.25 * core)[..., None] * pulse[..., None] + (hot - accent) * (core * 0.85)[..., None]
    return colour, _opaque(face)


def _film(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    rim = np.exp(-face.edge / 1.2)
    sheen = _film_hue(face, face.palette.film, 0.35 if face.palette.rainbow else 0.15)
    tint = _colour(face.palette.accent)
    colour = np.ones((face.height, face.width, 3), dtype=np.float32) * 0.86 + tint * 0.14
    colour = _blend(colour, sheen, 0.35 if face.palette.rainbow else 0.15)
    alpha = 0.07 + 0.45 * rim
    return colour, alpha.astype(np.float32)


def _membrane(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    ripple = 0.5 + 0.5 * np.sin(face.along * math.tau * 2.0 + face.rng.uniform(0, math.tau))
    vein = np.exp(-np.minimum(face.across, 1.0 - face.across) * face.short / 0.9)
    colour = _colour(face.palette.accent) * (0.75 + 0.25 * ripple)[..., None]
    colour = _blend(colour, _colour(face.palette.accent_hot), vein * 0.5)
    alpha = 0.14 + 0.08 * ripple + 0.42 * vein
    return colour, alpha.astype(np.float32)


def _eye(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    distance = np.clip(np.hypot((face.u - 0.5) * 2.0, (face.v - 0.5) * 2.0), 0.0, 1.0)
    colour = _blend(_colour(face.palette.accent_hot), _colour(face.palette.accent), distance)
    if face.width >= 3 and face.height >= 3:
        # A slit pupil down the middle, like the eyes of the serpents and dragons.
        pupil = (np.abs(face.u - 0.5) < max(0.5 / face.width, 0.05)) & (np.abs(face.v - 0.5) < 0.36)
        colour = np.where(pupil[..., None], _colour(face.palette.accent_deep) * 0.6, colour)
    return colour, _opaque(face)


def _bubble(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    distance = np.clip(np.hypot((face.u - 0.5) * 2.0, (face.v - 0.5) * 2.0), 0.0, 1.0)
    tint = np.array([(face.palette.orb_tint >> 16) & 0xFF, (face.palette.orb_tint >> 8) & 0xFF,
                     face.palette.orb_tint & 0xFF], dtype=np.float32) / 255.0
    colour = np.ones((face.height, face.width, 3), dtype=np.float32) * np.array([0.86, 0.93, 1.0], np.float32)
    colour = _blend(colour, tint, 0.25)
    alpha = 0.12 + 0.4 * distance ** 3
    return colour, alpha.astype(np.float32)


# ---------------------------------------------------------------------------------------------------------------
# The ranger's own materials
# ---------------------------------------------------------------------------------------------------------------

def _wood(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    wood = _colour(face.palette.wood)
    dark = wood * np.array([0.62, 0.55, 0.52], dtype=np.float32)
    light = np.minimum(1.0, wood * 1.22 + np.array([0.04, 0.03, 0.0], dtype=np.float32))
    # Grain runs along the long side; noise bends it and a sine gives the year lines.
    bend = face.noise(1.5 if face.long_is_x else 3.0, 3.0 if face.long_is_x else 1.5, salt=3)
    # A knot pushes the grain aside: the year lines bulge around it.
    knot_distance = np.full(face.u.shape, 99.0, dtype=np.float32)
    if face.short >= 8:
        knot_along = face.rng.uniform(0.2, 0.8) * (face.width if face.long_is_x else face.height)
        knot_across = face.rng.uniform(0.3, 0.7) * face.short
        knot_distance = np.hypot((face.along_texels - knot_along) / 1.8, face.across_texels - knot_across)
    bulge = 2.5 * np.exp(-knot_distance / 2.0)
    lines = np.abs(np.sin(face.across_texels * 0.95 + bend * 3.2 + face.along_texels * 0.04 + bulge))
    grain = np.clip((lines - 0.5) / 0.5, 0.0, 1.0)
    streak = np.clip(1.0 - lines * 3.0, 0.0, 1.0)
    fine = np.where(np.mod(face.across_texels + np.floor(face.along_texels / 5.0), 3) == 0, 0.08, 0.0)
    colour = _blend(wood, dark, grain * 0.75 + fine)
    colour = _blend(colour, light, streak * 0.35 + np.clip(face.noise(1.2, 1.2, salt=4), 0.0, 1.0) * 0.2)
    colour = np.where((knot_distance < 1.0)[..., None], dark * 0.7, colour)
    knot_ring = (knot_distance >= 1.0) & (knot_distance < 1.7)
    colour = np.where(knot_ring[..., None], _blend(light, wood, 0.4), colour)
    colour = colour * face.light()[..., None]
    return _shade(colour, face.bevel(0.2) + face.scratches(0.3) * 0.5), _opaque(face)


def _string(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    energy = _colour(face.palette.energy)
    white = np.array([0.94, 0.97, 1.0], dtype=np.float32)
    # Twisted strands: diagonal light and dark bands along the string.
    twist = np.mod(face.along_texels + face.across_texels * 1.5, 3.0) < 1.0
    colour = _blend(white, energy, 0.35)
    colour = np.where(twist[..., None], colour * 0.8, colour)
    core = np.exp(-((face.across - 0.5) / 0.35) ** 2)
    colour = _blend(colour, _colour(face.palette.accent_hot), core * 0.3)
    alpha = 0.45 + 0.3 * core - np.where(twist, 0.08, 0.0)
    return colour, alpha.astype(np.float32)


def _fish_scales(face: _Face, size: float, salt: int) -> tuple[np.ndarray, np.ndarray, np.ndarray, np.ndarray]:
    """Fish scales with their rounded edge down, each row covering the top of the row below and shifted half a
    scale. Per texel: the distance to its scale's centre (in radii), how far below that centre it lies (-1..1),
    a per-scale random value 0..1, and how close it is under the edge of the scale above (1 right under it)."""
    offset = np.random.default_rng(abs(face.seed) + salt).uniform(0.0, size)
    radius = size * 0.6
    row_height = size * 0.5
    distance = np.full(face.u.shape, 9.0, dtype=np.float32)
    below = np.zeros_like(distance)
    random_value = np.zeros_like(distance)
    shadow = np.zeros_like(distance)
    first_row = int(math.floor(-radius / row_height)) - 1
    last_row = int(math.ceil((face.height + radius) / row_height)) + 1
    covered = np.zeros(face.u.shape, dtype=bool)
    # The uppermost row lies on top, so rows are visited top first and a texel keeps the first scale it is in.
    for row in range(first_row, last_row + 1):
        centre_y = row * row_height
        shifted = face.ix + 0.5 + offset + (row % 2) * size / 2.0
        column = np.floor(shifted / size)
        dx = shifted - (column + 0.5) * size
        dy = face.iy + 0.5 - centre_y
        d = np.hypot(dx, dy) / radius
        inside = (d < 1.0) & (dy > -radius * 0.2) & ~covered
        distance = np.where(inside, d, distance)
        below = np.where(inside, dy / radius, below)
        random_value = np.where(inside, np.mod(np.sin(column * 12.9898 + row * 78.233) * 43758.5453, 1.0),
                                random_value)
        # Texels just past this scale's rim and not yet covered sit in its shadow.
        near = (~covered) & ~inside & (d >= 1.0) & (d < 1.0 + 1.6 / radius) & (dy > 0)
        shadow = np.where(near, 1.0 - (d - 1.0) * radius / 1.6, shadow)
        covered |= inside
    return distance, below, random_value.astype(np.float32), np.clip(shadow, 0.0, 1.0)


def _scale(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    size = max(4.0, min(8.0, face.short / 2.0))
    distance, below, random_value, shadow = _fish_scales(face, size, salt=17)
    body = _blend(_colour(p.accent_deep), _colour(p.accent), 0.5 + 0.4 * random_value)
    # Each scale is lit in its middle, falls into shade towards its rim, and its rim is a dark groove.
    colour = _blend(body, _colour(p.accent_hot), np.clip(0.6 - distance, 0.0, 0.6) * 0.45)
    colour = colour * (1.08 - 0.4 * np.clip(distance, 0.0, 1.0) ** 2)[..., None]
    colour = _blend(colour, _colour(p.accent_deep) * 0.55, shadow * 0.6)
    groove = (distance > 0.84) & (below > 0.1)
    colour = np.where(groove[..., None], _colour(p.metal) * 0.6 + _colour(p.accent_deep) * 0.2, colour)
    ridge = (np.abs(below) < 0.75) & (distance < 0.72) & (np.abs(distance * np.sign(below) - below) < 0.12)
    colour = np.where(ridge[..., None], _blend(colour, _colour(p.accent_hot), 0.35), colour)
    colour = colour * face.light()[..., None]
    return _shade(colour, face.bevel(0.22)), _opaque(face)


def _filigree(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    background = _metal_like(face, tuple(round(c * 0.7) for c in p.metal), p.metal_light, 0.2, 0.15, 0, 0.3)  # type: ignore[arg-type]
    gold = _colour(p.trim)
    gold_light = np.minimum(1.0, gold * 1.25 + 0.08)
    gold_dark = gold * 0.55
    # A vine of gold wire: a wavy stem along the long side, at every crest a curl rolling inwards with a bead at
    # its end. Faces too narrow for the vine get a single straight wire.
    t = face.along_texels + 0.5
    c = face.across_texels + 0.5
    mid = face.short / 2.0
    if face.short < 7:
        wire = np.abs(c - mid) < 0.6
    else:
        amplitude = face.short * 0.24
        period = max(10.0, face.short * 1.6)
        phase = face.rng.uniform(0.0, period)
        stem = np.abs(c - (mid + amplitude * np.sin((t + phase) / period * math.tau))) < 0.62
        curl_radius = max(1.4, face.short * 0.16)
        k = np.round((t + phase - period / 4.0) / (period / 2.0))
        crest_t = k * period / 2.0 + period / 4.0 - phase
        side = np.where(np.mod(k, 2) == 0, 1.0, -1.0)
        centre_c = mid + side * (amplitude - curl_radius * 0.2)
        centre_t = crest_t + curl_radius * 1.1
        dt, dc = t - centre_t, (c - centre_c) * side
        ring = np.abs(np.hypot(dt, dc) - curl_radius) < 0.55
        angle = np.arctan2(dc, dt)
        curl = ring & ~((angle > 0.3) & (angle < 1.9))
        bead = np.hypot(dt - curl_radius * 0.2, dc - curl_radius * 0.15) < 0.75
        wire = stem | curl | bead
    upper = np.roll(wire, 1, axis=0)
    colour = np.where(wire[..., None], gold, background)
    colour = np.where((wire & ~upper)[..., None], gold_light, colour)
    colour = np.where((~wire & upper)[..., None], background * 0.6, colour)
    colour = np.where(face.rim()[..., None], gold_dark, colour)
    return colour, _opaque(face)


def _gold(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    bright = tuple(min(255, round(c * 1.15 + 30)) for c in p.trim)
    return _metal_like(face, p.trim, bright, 0.3, 0.55, 0, 0.25), _opaque(face)  # type: ignore[arg-type]


def _dark_silver(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    base = np.array([0.30, 0.29, 0.36], dtype=np.float32) * 0.7 + _colour(p.metal) * 0.3
    bright = np.array([0.78, 0.77, 0.86], dtype=np.float32) * 0.8 + _colour(p.metal_light) * 0.2
    brushed = face.rng.normal(0.0, 0.05, face.height if face.long_is_x else face.width).astype(np.float32)
    lines = brushed[:, None] if face.long_is_x else brushed[None, :]
    colour = base * (face.light() * (1.0 + lines))[..., None]
    sheen = np.exp(-((face.along - 0.35) ** 2) / 0.03) * 0.35
    colour = _blend(colour, bright, sheen)
    worn = face.edge < 1
    colour = np.where(worn[..., None], _blend(colour, bright, 0.55), colour)
    return _shade(colour, face.bevel(0.2) * 0.6 + face.scratches(0.7) + _engraving(face, face.engrave)), \
        _opaque(face)


def _ice(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    deep, body, white = _colour(p.accent_deep), _colour(p.crystal), np.array([0.96, 0.99, 1.0], np.float32)
    depth = np.clip(0.5 + 0.5 * face.noise(2.0, 2.0, salt=21), 0.0, 1.0)
    nearest, second, facet = _voronoi_cells(face, max(4.0, face.short * 0.55), salt=23)
    # Every shard of ice catches the light at its own angle: flat facets of different brightness.
    colour = _blend(body, deep, depth * 0.3 + face.v * 0.15 + (facet - 0.5) * 0.35)
    colour = _blend(colour, white, np.clip(facet - 0.75, 0.0, 1.0) * 1.2)
    crack = (second - nearest) < 0.7
    colour = np.where(crack[..., None], _blend(white, body, 0.15), colour)
    shaded_side = ((second - nearest) >= 0.7) & ((second - nearest) < 1.5) & (facet < 0.5)
    colour = np.where(shaded_side[..., None], colour * 0.82, colour)
    alpha = 0.6 + 0.2 * depth + np.where(crack, 0.25, 0.0)
    # Frozen bubbles: tiny bright rings.
    for _ in range(max(1, face.width * face.height // 240)):
        bx, by = face.rng.uniform(1, face.width - 1), face.rng.uniform(1, face.height - 1)
        r = face.rng.uniform(0.8, 1.4)
        ring = np.abs(np.hypot(face.ix + 0.5 - bx, face.iy + 0.5 - by) - r) < 0.5
        colour = np.where(ring[..., None], white, colour)
        alpha = np.where(ring, 0.95, alpha)
    rim = face.rim()
    colour = np.where(rim[..., None], _blend(colour, white, 0.7), colour)
    alpha = np.where(rim, 0.95, alpha)
    return colour * (0.95 + 0.08 * face.light())[..., None], np.clip(alpha, 0.0, 1.0).astype(np.float32)


def _magma(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    crust = _colour(p.metal) * 0.55 + np.array([0.04, 0.02, 0.02], dtype=np.float32)
    crust_light = _colour(p.metal_light) * 0.6
    spacing = max(3.5, face.short * 0.38)
    nearest, second = _voronoi(face, spacing, salt=29)
    gap = second - nearest
    plate_light = np.clip(1.0 - nearest / spacing, 0.0, 1.0)
    colour = _blend(crust, crust_light, plate_light * 0.4)
    # Cracks glow white-hot in the middle; the crust next to them is warmed by the heat below.
    colour = _blend(colour, _colour(p.accent_deep), np.clip(1.0 - gap / 3.5, 0.0, 1.0) * 0.6)
    heat = np.clip(1.0 - gap / 1.8, 0.0, 1.0) ** 1.2
    glow = _blend(_colour(p.accent_deep), _colour(p.accent), np.clip(heat * 1.4, 0.0, 1.0))
    glow = _blend(glow, _colour(p.accent_hot), np.clip(heat * 2.0 - 1.0, 0.0, 1.0))
    colour = _blend(colour * face.light()[..., None], glow, np.clip(heat * 1.3, 0.0, 1.0))
    return colour, _opaque(face)


def _venom_glass(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    top, bottom = _colour(p.accent), _colour(p.metal_light) * 0.6 + _colour(p.accent_deep) * 0.4
    colour = _blend(top, bottom, face.v ** 1.3)
    swirl = face.noise(2.0, 3.0, salt=31)
    colour = _blend(colour, _colour(p.accent_hot), np.clip(swirl, 0.0, 1.0) * 0.25)
    alpha = 0.55 + 0.15 * face.v
    for _ in range(max(2, face.width * face.height // 70)):
        bx, by = face.rng.uniform(1, face.width - 1), face.rng.uniform(1, face.height - 1)
        r = face.rng.uniform(0.6, 1.8)
        d = np.hypot(face.ix + 0.5 - bx, face.iy + 0.5 - by)
        ring = np.abs(d - r) < 0.5
        colour = np.where(ring[..., None], _colour(p.accent_hot), colour)
        alpha = np.where(ring, 0.9, alpha)
    stroke = np.abs(face.u * 0.6 + face.v - 0.38) < 0.04
    colour = np.where((stroke & (face.u < 0.7))[..., None], np.ones(3, np.float32), colour)
    alpha = np.where(stroke & (face.u < 0.7), 0.85, alpha)
    rim = face.rim()
    colour = np.where(rim[..., None], _blend(colour, _colour(p.accent_hot), 0.5), colour)
    alpha = np.where(rim, 0.9, alpha)
    return colour, alpha.astype(np.float32)


def _rune(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    base = tuple(round(c * 0.6) for c in p.metal)
    colour = _metal_like(face, base, p.metal_light, 0.22, 0.12, 0, 0.4)  # type: ignore[arg-type]
    glyphs = np.zeros(face.u.shape, dtype=bool)
    size = 4 if face.short < 12 else 5
    face.strokes(glyphs, max(1, face.width * face.height // 110), size, salt=37)
    halo = np.zeros_like(glyphs)
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        halo |= np.roll(np.roll(glyphs, dy, axis=0), dx, axis=1)
    halo &= ~glyphs
    colour = np.where(halo[..., None], _blend(colour, _colour(p.energy), 0.35), colour)
    colour = np.where(glyphs[..., None], _blend(_colour(p.energy), _colour(p.accent_hot), 0.35), colour)
    return colour, _opaque(face)


def _glow(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    core = np.exp(-(((face.u - 0.5) / 0.45) ** 2 + ((face.v - 0.5) / 0.45) ** 2))
    colour = _blend(_colour(p.energy), _colour(p.accent_hot), core * 0.6)
    if p.rainbow and face.short >= 3:
        colour = _blend(colour, _film_hue(face, p.film, 0.5), 0.35)
    return colour, _opaque(face)


def _grip(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    leather = _colour(p.grip)
    band = np.mod(face.along_texels + face.across_texels * 0.7, 4.0)
    groove = band < 0.9
    colour = leather * (1.0 + 0.18 * (band / 4.0 - 0.5))[..., None]
    colour = np.where(groove[..., None], leather * 0.55, colour)
    stitch = (np.mod(face.along_texels, 4) == 2) & (np.abs(face.across - 0.5) < 0.5 / max(1, face.short) + 0.01)
    colour = np.where(stitch[..., None], _colour(p.trim) * 0.8, colour)
    colour = colour * face.light()[..., None]
    return _shade(colour, face.bevel(0.16)), _opaque(face)


def _lens(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    distance = np.clip(np.hypot((face.u - 0.5) * 2.0, (face.v - 0.5) * 2.0), 0.0, 1.0)
    colour = _blend(_colour(p.accent_deep) * 0.5, _colour(p.crystal), distance ** 2 * 0.8)
    arc = np.abs(np.hypot(face.u - 0.62, face.v - 0.62) - 0.42) < 0.06
    colour = np.where((arc & (face.u < 0.5) & (face.v < 0.55))[..., None], np.ones(3, np.float32) * 0.95, colour)
    glint = np.hypot(face.u - 0.3, face.v - 0.3) < 0.09
    colour = np.where(glint[..., None], np.ones(3, np.float32), colour)
    alpha = 0.78 + 0.15 * distance
    return colour, alpha.astype(np.float32)


def _foam(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    white = np.array([0.96, 0.97, 0.99], dtype=np.float32)
    shadow = np.array([0.74, 0.82, 0.93], dtype=np.float32)
    lumps = face.noise(face.width / 3.0, face.height / 3.0, salt=43)
    colour = _blend(white, shadow, np.clip(face.v * 0.6 - lumps * 0.3, 0.0, 1.0))
    for _ in range(max(1, face.width * face.height // 40)):
        bx, by = face.rng.uniform(0, face.width), face.rng.uniform(0, face.height)
        ring = np.abs(np.hypot(face.ix + 0.5 - bx, face.iy + 0.5 - by) - 1.3) < 0.45
        colour = np.where(ring[..., None], shadow, colour)
    return colour * (0.94 + 0.06 * face.light())[..., None], _opaque(face)


def _jelly(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    distance = np.clip(np.hypot((face.u - 0.5) * 2.0, (face.v - 0.5) * 2.0), 0.0, 1.0)
    colour = _blend(_colour(p.accent_hot), _colour(p.accent), 0.5 + 0.5 * distance)
    alpha = 0.5 + 0.25 * distance
    for _ in range(max(1, face.width * face.height // 90)):
        bx = face.rng.uniform(1, face.width - 1) if face.width > 2 else face.width / 2.0
        by = face.rng.uniform(1, face.height - 1) if face.height > 2 else face.height / 2.0
        dot = np.hypot(face.ix + 0.5 - bx, face.iy + 0.5 - by) < face.rng.uniform(0.6, 1.2)
        colour = np.where(dot[..., None], _colour(p.accent_hot), colour)
    return colour, alpha.astype(np.float32)


def _clear_water(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    """Bright, readable water: translucent cyan body, broad pale caustics and a soft luminous surface edge."""
    p = face.palette
    light = np.array([0.80, 0.96, 1.0], dtype=np.float32)
    cyan = _colour(p.accent_hot)
    ripple = face.noise(2.4, 3.2, salt=67)
    colour = _blend(light, cyan, 0.08 + 0.09 * ripple)
    caustic = np.exp(-((ripple - 0.68) / 0.16) ** 2)
    colour = _blend(colour, np.array([1.0, 1.0, 1.0], dtype=np.float32), caustic * 0.34)
    # A slightly stronger alpha makes the water mass visible in dim scenes without hiding its inhabitants.
    alpha = 0.26 + 0.12 * np.clip(ripple, 0.0, 1.0)
    alpha = np.where(face.rim(), 0.44, alpha)
    return colour * (0.99 + 0.02 * face.light())[..., None], alpha.astype(np.float32)


def _rainbow(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    base = _colour(face.palette.pearl)
    sheen = _film_hue(face, face.palette.film, 0.45)
    colour = _blend(base, sheen, 0.55) * face.light()[..., None]
    return _shade(colour, face.bevel(0.2)), _opaque(face)


def _tooth(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    ivory = np.array([0.95, 0.91, 0.82], dtype=np.float32)
    root = np.array([0.72, 0.62, 0.55], dtype=np.float32)
    colour = _blend(ivory, root, face.v ** 1.5 * 0.7) * face.light()[..., None]
    return _shade(colour, face.bevel(0.25)), _opaque(face)


def _flesh(face: _Face) -> tuple[np.ndarray, np.ndarray]:
    p = face.palette
    base = _blend(_colour(p.accent_deep), _colour(p.accent), 0.55)
    mottling = face.noise(face.width / 4.0, face.height / 4.0, salt=47)
    colour = _blend(base, _colour(p.accent_hot), np.clip(mottling, 0.0, 1.0) * 0.3)
    nearest, second = _voronoi(face, max(6.0, face.short * 0.8), salt=53)
    vein = (second - nearest) < 0.5
    colour = np.where(vein[..., None], _blend(colour, _colour(p.accent_deep), 0.55), colour)
    colour = _blend(colour, _colour(p.accent_hot), np.exp(-face.edge / 1.5) * 0.25)
    return colour * face.light()[..., None], _opaque(face)


PAINTERS: dict[str, Painter] = {
    "metal": _metal, "trim": _trim, "dark": _dark, "pearl": _pearl, "suit": _suit, "crystal": _crystal,
    "channel": _channel, "bubble": _bubble, "film": _film, "membrane": _membrane, "eye": _eye,
    "wood": _wood, "string": _string, "scale": _scale, "filigree": _filigree, "gold": _gold,
    "dark_silver": _dark_silver, "ice": _ice, "magma": _magma, "venom_glass": _venom_glass, "rune": _rune,
    "glow": _glow, "grip": _grip, "lens": _lens, "foam": _foam, "jelly": _jelly, "clear_water": _clear_water, "rainbow": _rainbow,
    "tooth": _tooth, "flesh": _flesh, "orb": _bubble, "inclusion": _inclusion,
}
"""Every material, by name."""

MATERIALS: tuple[str, ...] = tuple(PAINTERS)
TRANSLUCENT: frozenset[str] = frozenset({"crystal", "bubble", "film", "membrane", "string", "ice", "venom_glass",
                                         "lens", "jelly", "clear_water", "orb", "inclusion"})
"""Materials painted with alpha below 1: their cubes belong in a translucent layer."""
EMISSIVE: frozenset[str] = frozenset({"channel", "eye", "glow", "membrane", "magma", "inclusion"})
"""Materials painted as light: their cubes look right in an emissive layer."""


def material_of(name: str) -> str:
    """The material a cube's material name paints as: the name itself or its longest known ``_``-prefix.

    Raises:
        ValueError: if neither the name nor any prefix of it is a known material.
    """
    parts = name.split("_")
    for end in range(len(parts), 0, -1):
        candidate = "_".join(parts[:end])
        if candidate in PAINTERS:
            return candidate
    raise ValueError(f"unknown material {name!r} (known: {', '.join(MATERIALS)})")


def paint_face(palette: WeaponPalette, material: str, width: int, height: int, seed: int, *,
               face: str = "north", engrave: int = 0) -> np.ndarray:
    """The texels of one cube face: RGBA floats 0..1, shape ``(height, width, 4)``.

    Args:
        palette: the weapon's colours.
        material: a material name (see the module docstring), optionally with a ``_suffix``.
        width: face width in texels (at least 1).
        height: face height in texels (at least 1).
        seed: varies grain, scratches, cracks and bubbles between faces; the same seed paints the same face.
        face: Bedrock face name; ``up`` faces come out brighter, ``down`` faces darker.
        engrave: engraving on metal and dark silver: 0 none, 1 border, 2 border and scales, 3 plus runes.

    Raises:
        ValueError: for an unknown material or face, or a size below 1.
    """
    if width < 1 or height < 1:
        raise ValueError(f"face size must be at least 1x1, got {width}x{height}")
    if face not in FACES:
        raise ValueError(f"unknown face {face!r}")
    painter = PAINTERS[material_of(material)]
    colour, alpha = painter(_Face(palette, width, height, seed, face, engrave))
    rgba = np.concatenate([np.clip(colour, 0.0, 1.0), np.clip(alpha, 0.0, 1.0)[..., None]], axis=-1)
    return rgba.astype(np.float32)


# ---------------------------------------------------------------------------------------------------------------
# Preview sheet
# ---------------------------------------------------------------------------------------------------------------

def preview(path: Path, swatch: int = 20, zoom: int = 2) -> None:
    """Writes a sheet with every material (columns) painted in every palette (rows), over a checkerboard so
    translucency shows, each swatch ``swatch`` texels square drawn ``zoom`` times bigger.

    Raises:
        OSError: if the file cannot be written.
    """
    from PIL import Image, ImageDraw

    label_width = 170
    header = 60
    cell = swatch * zoom + 4
    sheet = Image.new("RGBA", (label_width + cell * len(MATERIALS), header + cell * len(PALETTES)),
                      (34, 34, 44, 255))
    draw = ImageDraw.Draw(sheet)
    checker = np.indices((swatch, swatch)).sum(axis=0) % 2
    backdrop = np.where(checker[..., None] == 0, 0.32, 0.22).astype(np.float32)
    for column, material in enumerate(MATERIALS):
        x = label_width + column * cell
        draw.text((x + 2, 4 + (column % 3) * 16), material, fill=(230, 230, 240, 255))
    for row, palette in enumerate(PALETTES.values()):
        y = header + row * cell
        draw.text((4, y + cell // 3), palette.id, fill=(230, 230, 240, 255))
        for column, material in enumerate(MATERIALS):
            rgba = paint_face(palette, material, swatch, swatch, seed=row * 31 + column)
            rgb = rgba[..., :3] * rgba[..., 3:] + backdrop * (1.0 - rgba[..., 3:])
            tile = Image.fromarray(np.round(rgb * 255).astype(np.uint8), "RGB").resize(
                (swatch * zoom, swatch * zoom), Image.NEAREST)
            sheet.paste(tile, (label_width + column * cell + 2, y + 2))
    path.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(path)


def main(argv: list[str] | None = None) -> int:
    """Entry point: ``--preview FILE`` writes the material sheet. Returns the process exit code."""
    parser = argparse.ArgumentParser(description="Ranger weapon materials.")
    parser.add_argument("--preview", type=Path, required=True, help="PNG to write the material sheet to")
    args = parser.parse_args(argv)
    try:
        preview(args.preview)
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {args.preview}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
