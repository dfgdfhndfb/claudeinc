"""Paints the faces of a weapon's atlas by material.

The armour's painting (``tools/summoner_armor/atlas.py``) serves the shared materials: ``metal``, ``dark``,
``trim``, ``pearl``, ``crystal``, ``channel``, ``film``, ``membrane``, ``eye`` and ``bubble``. The weapons add their
own: ``gold``, ``wood``, ``grip`` (wrapped handles), ``string`` (a see-through cord), ``beam`` (a glowing cord),
``scale``, ``ice``, ``magma``, ``liquid``, ``glow`` (a lit gem or lamp), ``bone``, ``flesh``, ``ghost`` (a
see-through phantom body), ``lens`` and ``foam``.

A material may name an energy of the palette after a colon (``channel:1``, ``glow:2``): twin and triple weapons light
each chamber in its own colour. Every face is painted whole with numpy; the light baked in is gentle, since the game
lights faces itself.
"""

from __future__ import annotations

import math
import random
from dataclasses import replace

import numpy as np

from tools.summoner_armor import atlas
from tools.summoner_armor.geometry import FACES, Model

from .palette import GOLD, WeaponPalette, mix

#: Materials the armour's painting already knows.
SHARED = frozenset({"metal", "dark", "trim", "pearl", "crystal", "channel", "film", "membrane", "eye", "bubble"})
#: Materials painted here.
OWN = frozenset({"gold", "wood", "grip", "string", "beam", "scale", "ice", "magma", "liquid", "glow", "bone",
                 "flesh", "ghost", "lens", "foam"})
MATERIALS = SHARED | OWN


def split(material: str) -> tuple[str, int]:
    """A material's base name and its energy number (``glow:2`` is ``("glow", 2)``; no number is energy 0).

    :raises ValueError: for an unknown material or a malformed energy number
    """
    base, _, index = material.partition(":")
    if base not in MATERIALS:
        raise ValueError(f"unknown material {material!r} (known: {', '.join(sorted(MATERIALS))})")
    if not index:
        return base, 0
    if not index.isdigit():
        raise ValueError(f"material {material!r}: the energy after the colon must be a number")
    return base, int(index)


def _rgb(colour: tuple[int, ...]) -> np.ndarray:
    return np.array(colour[:3], dtype=np.float32) / 255.0


def _noise(width: int, height: int, cell: float, rng: random.Random) -> np.ndarray:
    """Smooth value noise in 0..1 with features about ``cell`` texels across."""
    grid_w = max(2, int(math.ceil(width / cell)) + 2)
    grid_h = max(2, int(math.ceil(height / cell)) + 2)
    grid = np.array([[rng.random() for _ in range(grid_w)] for _ in range(grid_h)], dtype=np.float32)
    xs = np.arange(width, dtype=np.float32) / cell
    ys = np.arange(height, dtype=np.float32) / cell
    x0 = np.floor(xs).astype(int)
    y0 = np.floor(ys).astype(int)
    fx = xs - x0
    fy = ys - y0
    fx = fx * fx * (3 - 2 * fx)
    fy = fy * fy * (3 - 2 * fy)
    top = grid[y0][:, x0] * (1 - fx) + grid[y0][:, x0 + 1] * fx
    bottom = grid[y0 + 1][:, x0] * (1 - fx) + grid[y0 + 1][:, x0 + 1] * fx
    return (top * (1 - fy[:, None]) + bottom * fy[:, None]).astype(np.float32)


def _edges(width: int, height: int) -> np.ndarray:
    """Texels from the nearest edge."""
    ix, iy = np.meshgrid(np.arange(width), np.arange(height))
    return np.minimum(np.minimum(ix, width - 1 - ix), np.minimum(iy, height - 1 - iy)).astype(np.float32)


def _bevel(width: int, height: int, strength: float) -> np.ndarray:
    """Top and left edges lit, bottom and right shaded (as the armour's plates)."""
    ix, iy = np.meshgrid(np.arange(width), np.arange(height))
    shade = np.zeros((height, width), dtype=np.float32)
    shade += np.where((iy == 0) | (ix == 0), strength, 0.0)
    shade -= np.where((iy == height - 1) | (ix == width - 1), strength * 1.1, 0.0)
    return shade


def _light(face: str, ys: np.ndarray) -> np.ndarray:
    if face == "up":
        return np.full_like(ys, 1.08)
    if face == "down":
        return np.full_like(ys, 0.74)
    return 1.06 - 0.18 * ys


def _along(width: int, height: int) -> tuple[np.ndarray, np.ndarray, int, int]:
    """Coordinates along and across a face's long axis (texels), and its long and short lengths."""
    ix, iy = np.meshgrid(np.arange(width, dtype=np.float32), np.arange(height, dtype=np.float32))
    if width >= height:
        return ix, iy, width, height
    return iy, ix, height, width


def _paint_own(base: str, energy: int, palette: WeaponPalette, face: str, width: int, height: int,
               rng: random.Random) -> tuple[np.ndarray, np.ndarray]:
    """Colour (h, w, 3) and alpha (h, w) of one face of a material painted here."""
    xs = (np.arange(width, dtype=np.float32) + 0.5) / width
    ys = (np.arange(height, dtype=np.float32) + 0.5) / height
    gx, gy = np.meshgrid(xs, ys)
    light = _light(face, gy)
    alpha = np.ones((height, width), dtype=np.float32)
    glow = palette.energy(energy)
    if base == "wood":
        along, across, _, _ = _along(width, height)
        warp = _noise(width, height, 6.0, rng) * 3.0
        grain = np.sin((across + warp) * 1.7 + rng.uniform(0, math.tau)) * 0.5 + 0.5
        streak = _noise(width, height, 2.5, rng)
        tone = 0.78 + 0.16 * grain + 0.12 * (streak - 0.5)
        colour = _rgb(palette.wood)[None, None, :] * (tone * light)[..., None]
        colour = colour * (1.0 + _bevel(width, height, 0.22)[..., None])
    elif base == "grip":
        ix, iy = np.meshgrid(np.arange(width), np.arange(height))
        wrap = np.mod(ix + iy, 4) == 0
        base_colour = mix(palette.metal, (34, 26, 22), 0.6)
        colour = _rgb(base_colour)[None, None, :] * (light * np.where(wrap, 0.66, 1.0))[..., None]
        colour += _rgb(palette.trim)[None, None, :] * np.where(wrap, 0.0, 0.05)[..., None]
        colour = colour * (1.0 + _bevel(width, height, 0.18)[..., None])
    elif base in ("string", "beam"):
        along, across, _, short = _along(width, height)
        twist = np.mod(along + across, 3) == 0
        if base == "string":
            colour = _rgb(palette.string)[None, None, :] * np.where(twist, 0.8, 1.0)[..., None]
            alpha = np.full((height, width), 0.72, dtype=np.float32)
        else:
            centre = np.exp(-((across - (short - 1) / 2.0) / max(0.8, short * 0.35)) ** 2)
            colour = (_rgb(glow.body)[None, None, :] * (1.0 - centre[..., None])
                      + _rgb(glow.hot)[None, None, :] * centre[..., None])
            colour = colour * np.where(twist, 0.88, 1.0)[..., None]
    elif base == "scale":
        size = 5.0
        ix, iy = np.meshgrid(np.arange(width, dtype=np.float32), np.arange(height, dtype=np.float32))
        row = np.floor(iy / (size * 0.7))
        shifted = ix + np.mod(row, 2.0) * size / 2.0 + rng.uniform(0, size)
        centre_x = (np.floor(shifted / size) + 0.5) * size
        distance = np.hypot(shifted - centre_x, (iy - row * size * 0.7) * 1.15) / (size * 0.62)
        body = np.clip(1.0 - distance, 0.0, 1.0)
        rim = (distance > 0.82) & (distance < 1.08)
        base_colour = _rgb(palette.scale)
        colour = base_colour[None, None, :] * (0.7 + 0.45 * body[..., None]) * light[..., None]
        colour = np.where(rim[..., None], base_colour * 0.42, colour)
        sheen = np.clip(1.0 - np.abs(distance - 0.35) * 4.0, 0.0, 1.0) * 0.25
        colour = colour + (_rgb(glow.body) * sheen[..., None] * 0.5)
        colour = colour * (1.0 + _bevel(width, height, 0.2)[..., None])
    elif base == "magma":
        cracks = _noise(width, height, 3.0, rng)
        vein = np.exp(-((cracks - 0.5) / 0.07) ** 2)
        crust = _rgb(mix(palette.metal, (20, 12, 10), 0.5))[None, None, :] * (0.8 + 0.3 * _noise(width, height, 2.0,
                                                                                                    rng))[..., None]
        hot = _rgb(glow.body)[None, None, :] * (1.0 - vein[..., None] * 0.4) + _rgb(glow.hot)[None, None, :] * (
            vein[..., None] * 0.4)
        colour = crust * (1.0 - vein[..., None]) + hot * vein[..., None]
    elif base == "liquid":
        liquid = palette.liquid
        rise = np.mod(gy * 3.0 - _noise(width, height, 3.0, rng) * 0.6, 1.0)
        colour = _rgb(liquid)[None, None, :] * (0.85 + 0.25 * (1.0 - gy))[..., None]
        bubbles = _noise(width, height, 1.6, rng) > 0.8
        colour = np.where(bubbles[..., None], colour * 0.6 + 0.4, colour)
        colour = colour * (0.95 + 0.08 * rise[..., None])
        alpha = np.full((height, width), liquid[3] / 255.0, dtype=np.float32)
        alpha = np.where(bubbles, np.minimum(1.0, alpha + 0.2), alpha)
    elif base == "glow":
        distance = np.clip(np.hypot((gx - 0.5) * 2.0, (gy - 0.5) * 2.0), 0.0, 1.0)
        colour = (_rgb(glow.hot)[None, None, :] * (1.0 - distance[..., None] ** 1.5)
                  + _rgb(glow.body)[None, None, :] * distance[..., None] ** 1.5)
    elif base == "bone":
        streak = _noise(width, height, 3.0, rng)
        colour = _rgb((232, 222, 198))[None, None, :] * (0.86 + 0.16 * streak * light)[..., None]
        colour = colour * (1.0 + _bevel(width, height, 0.18)[..., None])
    elif base == "flesh":
        mottle = _noise(width, height, 3.0, rng)
        spots = _noise(width, height, 1.5, rng) > 0.78
        colour = _rgb(palette.flesh)[None, None, :] * (0.78 + 0.32 * mottle * light)[..., None]
        colour = np.where(spots[..., None], colour * 0.75 + _rgb(glow.body) * 0.18, colour)
        colour = colour * (1.0 + _bevel(width, height, 0.12)[..., None])
    elif base == "ghost":
        edge = _edges(width, height)
        rim = np.exp(-edge / 1.5)
        swirl = _noise(width, height, 4.0, rng)
        colour = (_rgb(palette.metal)[None, None, :] * 0.55 + _rgb(glow.body)[None, None, :] * 0.45)
        colour = colour * (0.85 + 0.3 * swirl[..., None]) + _rgb(glow.hot) * rim[..., None] * 0.4
        alpha = 0.32 + 0.12 * swirl + 0.45 * rim
    elif base == "lens":
        distance = np.clip(np.hypot((gx - 0.5) * 2.0, (gy - 0.5) * 2.0), 0.0, 1.0)
        crystal = palette.crystal
        colour = (_rgb(crystal.deep)[None, None, :] * (1.0 - distance[..., None])
                  + _rgb(crystal.body)[None, None, :] * distance[..., None])
        shine = np.exp(-(((gx - 0.32) ** 2 + (gy - 0.3) ** 2) / 0.012))
        colour = colour + shine[..., None] * 0.8
        alpha = 0.55 + 0.4 * distance + 0.4 * shine
    elif base == "foam":
        blobs = _noise(width, height, 2.2, rng)
        colour = np.array([0.93, 0.96, 1.0], dtype=np.float32)[None, None, :] * (0.78 + 0.25 * blobs * light)[
            ..., None]
        colour = np.where((blobs < 0.32)[..., None], colour * 0.82 + _rgb(glow.body) * 0.08, colour)
    elif base == "gold":
        raise AssertionError("gold is painted as the armour's trim")
    else:
        raise ValueError(f"no painter for {base}")
    return colour, np.clip(alpha, 0.0, 1.0)


def paint_face(material: str, palette: WeaponPalette, face: str, width: int, height: int, engrave: int,
               seed: int) -> np.ndarray:
    """The texels of one face, RGBA 0..1, shape (height, width, 4).

    :param material: a material name, optionally with an energy number (``channel:1``)
    :param palette: the model's palette
    :param face: the file face name (``north``, ``up``...)
    :param width: face width, texels
    :param height: face height, texels
    :param engrave: how richly metal is engraved (0 plain .. 3 scales and runes)
    :param seed: varies scratches, grain and noise between faces
    :raises ValueError: for an unknown material
    """
    base, energy = split(material)
    if base == "crystal" or base == "ice":
        rgba = atlas.paint_face("crystal", palette.crystal_tier(), face, width, height, engrave, seed)
        if base == "ice":
            rng = random.Random(seed * 31 + 7)
            frost = _noise(width, height, 1.8, rng)
            streaks = frost > 0.72
            rgba[..., :3] = np.where(streaks[..., None], rgba[..., :3] * 0.4 + 0.6, rgba[..., :3])
            rgba[..., 3] = np.where(streaks, np.maximum(rgba[..., 3], 0.85), np.maximum(rgba[..., 3], 0.55))
        return rgba
    if base == "gold":
        tier = replace(palette.tier(energy), trim=GOLD)
        return atlas.paint_face("trim", tier, face, width, height, engrave, seed)
    if base in SHARED:
        return atlas.paint_face(base, palette.tier(energy), face, width, height,
                                min(engrave, 3), seed)
    rng = random.Random(seed * 7919 + width * 31 + height + list(FACES).index(face) * 104729)
    colour, alpha = _paint_own(base, energy, palette, face, width, height, rng)
    return np.concatenate([np.clip(colour, 0.0, 1.0), alpha[..., None]], axis=-1).astype(np.float32)


def paint(model: Model, palette: WeaponPalette, width: int, height: int) -> np.ndarray:
    """The whole texture of a model laid out by ``atlas.layout``, RGBA 0..255 uint8, every face's rectangle
    ringed by a gutter of its own edge texels so nothing bleeds."""
    gutter = atlas.GUTTER
    canvas = np.zeros((height, width, 4), dtype=np.float32)
    for bone_index, bone in enumerate(model.bones):
        for cube_index, cube in enumerate(bone.cubes):
            for face, (u, v, w, h) in cube.uv.items():
                seed = cube.seed * 131 + bone_index * 17 + cube_index
                texels = paint_face(cube.material, palette, face, w, h, cube.engrave, seed)
                canvas[v:v + h, u:u + w] = texels
                canvas[v - gutter:v, u:u + w] = texels[0:1]
                canvas[v + h:v + h + gutter, u:u + w] = texels[-1:]
                canvas[v - gutter:v + h + gutter, u - gutter:u] = canvas[v - gutter:v + h + gutter, u:u + 1]
                canvas[v - gutter:v + h + gutter, u + w:u + w + gutter] = canvas[
                    v - gutter:v + h + gutter, u + w - 1:u + w]
    return np.round(np.clip(canvas, 0.0, 1.0) * 255.0).astype(np.uint8)
