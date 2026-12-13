"""Lays out every visible cube face of a model on one texture and paints it by its material.

Every face gets its own rectangle (no sharing), at a fixed density of texels per model pixel, packed in shelves
with a one-texel gutter (filled with the face's edge) so nothing bleeds. Painting works on whole faces with numpy:
the light baked in is gentle (the game lights the faces itself) and goes to what a hand painter would add: bevels
catching light on top edges, polish bands, engraved borders and scrolls, scratches, worn edges, nacre bands,
crystal depth and glowing channel cores.
"""

from __future__ import annotations

import math
import random

import numpy as np

from .geometry import FACES, Cube, Model
from .palette import Tier

MAX_SIZE = 1024
DENSITIES = (8, 6, 5, 4)
GUTTER = 1


def face_extent(cube: Cube, face: str) -> tuple[float, float]:
    """A face's width and height, model pixels."""
    across, down = FACES[face]
    return cube.size[across], cube.size[down]


def layout(model: Model) -> tuple[int, int, int]:
    """Gives every visible face a rectangle; returns (width, height, density). Picks the highest density that
    fits in ``MAX_SIZE`` squared."""
    for density in DENSITIES:
        result = _try_layout(model, density)
        if result is not None:
            return result[0], result[1], density
    raise ValueError(f"{model.name} does not fit on a {MAX_SIZE} texture even at {DENSITIES[-1]} texels a pixel")


def _try_layout(model: Model, density: int) -> tuple[int, int] | None:
    faces = []
    for bone in model.bones:
        for cube in bone.cubes:
            cube.uv = {}
            for face in FACES:
                if face in cube.hide:
                    continue
                width, height = face_extent(cube, face)
                faces.append((cube, face, max(1, round(width * density)), max(1, round(height * density))))
    area = sum((w + 2 * GUTTER) * (h + 2 * GUTTER) for _, _, w, h in faces)
    width = 64
    while width * width < area * 1.25 and width < MAX_SIZE:
        width *= 2
    faces.sort(key=lambda item: (-item[3], -item[2]))
    x = y = shelf = 0
    for cube, face, w, h in faces:
        if w + 2 * GUTTER > width:
            return None
        if x + w + 2 * GUTTER > width:
            x = 0
            y += shelf
            shelf = 0
        cube.uv[face] = (x + GUTTER, y + GUTTER, w, h)
        x += w + 2 * GUTTER
        shelf = max(shelf, h + 2 * GUTTER)
    height = 64
    while height < y + shelf:
        height *= 2
    if height > MAX_SIZE:
        return None
    return width, height


# ---------------------------------------------------------------------------------------------------------------
# Painting
# ---------------------------------------------------------------------------------------------------------------

def _rgb(colour: tuple[int, int, int]) -> np.ndarray:
    return np.array(colour, dtype=np.float32) / 255.0


def _grid(width: int, height: int) -> tuple[np.ndarray, np.ndarray]:
    """Texel centres across a face, 0..1 (x across, y down)."""
    xs = (np.arange(width, dtype=np.float32) + 0.5) / width
    ys = (np.arange(height, dtype=np.float32) + 0.5) / height
    return np.meshgrid(xs, ys)


def _edge_distance(width: int, height: int) -> tuple[np.ndarray, ...]:
    """Texels from the left, top, right and bottom edges."""
    ix, iy = np.meshgrid(np.arange(width), np.arange(height))
    return ix, iy, width - 1 - ix, height - 1 - iy


def _light(face: str, ys: np.ndarray) -> np.ndarray:
    """The baked light of a face: a little brighter at the top of side faces, tops bright, bottoms dark."""
    if face == "up":
        return np.full_like(ys, 1.1)
    if face == "down":
        return np.full_like(ys, 0.72)
    return 1.07 - 0.2 * ys


def _bevel(width: int, height: int, strength: float) -> np.ndarray:
    """Edge light: top and left edges catch light, bottom and right fall into shade."""
    left, top, right, bottom = _edge_distance(width, height)
    shade = np.zeros((height, width), dtype=np.float32)
    shade += np.where((top == 0) | (left == 0), strength, 0.0)
    shade -= np.where((bottom == 0) | (right == 0), strength * 1.1, 0.0)
    if width > 4 and height > 4:
        shade += np.where(((top == 1) | (left == 1)) & (bottom > 0) & (right > 0), strength * 0.35, 0.0)
        shade -= np.where(((bottom == 1) | (right == 1)) & (top > 0) & (left > 0), strength * 0.35, 0.0)
    return shade


def _engraving(width: int, height: int, level: int, rng: random.Random, style: str = "scrolls") -> np.ndarray:
    """Engraved grooves (negative) with their lit lips (positive): a border, then inside it either flowing scrolls
    with dots between them (``style`` "scrolls", the summoner sets) or dragon scales with runes among them
    ("scales", the warrior sets)."""
    if style not in ("scrolls", "scales"):
        raise ValueError(f"unknown engraving style {style!r}")
    result = np.zeros((height, width), dtype=np.float32)
    if level <= 0 or min(width, height) < 6:
        return result
    left, top, right, bottom = _edge_distance(width, height)
    edge = np.minimum(np.minimum(left, right), np.minimum(top, bottom))
    inset = max(2, min(width, height) // 7)
    result += np.where(edge == inset, -0.32, 0.0)
    result += np.where((edge == inset - 1) & ((top == inset - 1) | (left == inset - 1)), 0.1, 0.0)
    inner = edge > inset + 1
    if style == "scales":
        if level >= 2 and min(width, height) >= 10:
            result += np.where(inner, _scales(width, height, rng), 0.0)
        if level >= 3 and min(width, height) >= 14:
            result += np.where(inner, _runes(width, height, rng), 0.0)
        return result
    if level >= 2 and min(width, height) >= 12:
        xs, ys = _grid(width, height)
        along, across = (xs, ys) if width >= height else (ys, xs)
        long_side = max(width, height)
        short_side = min(width, height)
        waves = max(1, round(long_side / (short_side * 1.1)))
        phase = rng.uniform(0, math.tau)
        for shift in ((0.0,) if level == 2 else (0.0, math.pi)):
            curve = 0.5 + 0.2 * np.sin(along * waves * math.tau + phase + shift)
            distance = np.abs(across - curve) * short_side
            result += np.where(inner & (distance < 0.6), -0.26, 0.0)
            result += np.where(inner & (distance >= 0.6) & (distance < 1.4) & (across > curve), 0.07, 0.0)
            for knot in range(waves * 2):
                centre_along = (knot + 0.25) / (waves * 2)
                centre_across = 0.5 + 0.2 * math.sin(centre_along * waves * math.tau + phase + shift) + (
                    0.16 if knot % 2 == 0 else -0.16)
                ring = np.hypot((along - centre_along) * long_side, (across - centre_across) * short_side)
                curl = short_side * 0.12
                result += np.where(inner & (np.abs(ring - curl) < 0.55), -0.22, 0.0)
        if level >= 3:
            dots = (np.mod(np.floor(along * long_side), 5) == 2) & (np.mod(np.floor(across * short_side), 5) == 2)
            result += np.where(inner & dots, 0.12, 0.0)
    return result


def _scales(width: int, height: int, rng: random.Random) -> np.ndarray:
    """Overlapping dragon scales in rows, each row shifted half a scale: a groove along each scale's lower edge,
    its body lit towards the top and shaded towards the groove."""
    size = max(4.0, min(7.0, min(width, height) / 3.0))
    ix, iy = np.meshgrid(np.arange(width, dtype=np.float32), np.arange(height, dtype=np.float32))
    row_height = size * 0.62
    row = np.floor(iy / row_height)
    shifted = ix + np.mod(row, 2.0) * size / 2.0 + rng.uniform(0.0, size)
    centre_x = (np.floor(shifted / size) + 0.5) * size
    centre_y = row * row_height
    distance = np.hypot(shifted - centre_x, (iy - centre_y) * 1.1)
    radius = size * 0.62
    result = np.where(np.abs(distance - radius) < 0.6, -0.22, 0.0)
    body = distance < radius - 0.6
    result += np.where(body, 0.08 - 0.12 * (distance / radius), 0.0)
    return result.astype(np.float32)


def _runes(width: int, height: int, rng: random.Random) -> np.ndarray:
    """A few angular rune marks cut deeper than the scales."""
    result = np.zeros((height, width), dtype=np.float32)
    for _ in range(max(1, width * height // 900)):
        x0, y0 = rng.randrange(3, max(4, width - 6)), rng.randrange(3, max(4, height - 6))
        strokes = [(0, 0, 0, 4), (0, 0, 3, 1), (0, 2, 3, 3), (3, 1, 3, 4)]
        for ax, ay, bx, by in rng.sample(strokes, 3):
            steps = max(abs(bx - ax), abs(by - ay)) * 2
            for step in range(steps + 1):
                px = int(round(x0 + ax + (bx - ax) * step / steps))
                py = int(round(y0 + ay + (by - ay) * step / steps))
                if 0 <= px < width and 0 <= py < height:
                    result[py, px] = -0.3
    return result


def _scratches(width: int, height: int, rng: random.Random, amount: float) -> np.ndarray:
    """Fine light scratches and a few nicks."""
    result = np.zeros((height, width), dtype=np.float32)
    for _ in range(int(width * height / 260 * amount)):
        x, y = rng.uniform(0, width), rng.uniform(0, height)
        angle = rng.uniform(0, math.pi)
        length = rng.uniform(2, 7)
        for step in range(int(length * 2)):
            px = int(x + math.cos(angle) * step * 0.5)
            py = int(y + math.sin(angle) * step * 0.5)
            if 0 <= px < width and 0 <= py < height:
                result[py, px] += 0.09
    return result


def paint_face(material: str, tier: Tier, face: str, width: int, height: int, engrave: int,
               seed: int) -> np.ndarray:
    """The texels of one face, RGBA 0..1, shape (height, width, 4)."""
    rng = random.Random(seed * 7919 + width * 31 + height + list(FACES).index(face) * 104729)
    xs, ys = _grid(width, height)
    light = _light(face, ys)
    alpha = np.ones((height, width), dtype=np.float32)
    if material in ("metal", "dark", "trim"):
        base = _rgb(tier.trim if material == "trim" else tier.metal)
        bright = _rgb(tier.metal_light if material != "trim" else tuple(min(255, c + 40) for c in tier.trim))
        if material == "dark":
            base = base * 0.45
            bright = bright * 0.5
        streaks = np.array([rng.gauss(0.0, 0.03) for _ in range(height)], dtype=np.float32)[:, None]
        polish_at = rng.uniform(0.25, 0.75)
        polish = np.exp(-((xs * 0.55 + ys * 0.85 - polish_at) ** 2) / 0.018) * (0.42 if material == "trim" else 0.2)
        tone = light * (1.0 + streaks)
        colour = base[None, None, :] * tone[..., None]
        colour = colour + (bright - base)[None, None, :] * polish[..., None]
        shade = _bevel(width, height, 0.34 if material == "trim" else 0.24)
        shade += _engraving(width, height, engrave if material == "metal" else 0, rng,
                            getattr(tier, "engraving", "scrolls"))
        shade += _scratches(width, height, rng, 1.0 if material == "metal" else 0.4)
        if material == "trim" and height <= 6 and width >= 8:
            shade += np.where(np.mod(np.arange(width), 3) == 0, -0.12, 0.0)[None, :]
        colour = colour * (1.0 + shade[..., None]) + np.clip(shade, 0, None)[..., None] * 0.15
    elif material == "pearl":
        base = _rgb(tier.pearl) * 0.82
        warm = base * np.array([1.06, 0.97, 0.98], dtype=np.float32)
        cool = base * np.array([0.9, 1.0, 1.08], dtype=np.float32)
        wobble = np.sin((xs * 3.1 + ys * 5.3) * math.tau * 0.6 + rng.uniform(0, math.tau)) * 0.5 + 0.5
        wobble = 0.65 * wobble + 0.35 * (np.sin((xs * 7.7 - ys * 2.9) * math.tau * 0.5) * 0.5 + 0.5)
        colour = warm[None, None, :] * wobble[..., None] + cool[None, None, :] * (1.0 - wobble[..., None])
        colour *= (0.92 + 0.1 * light)[..., None]
        shade = _bevel(width, height, 0.2)
        colour = colour * (1.0 + shade[..., None])
    elif material == "suit":
        base = _rgb(tier.suit)
        ix, iy = np.meshgrid(np.arange(width), np.arange(height))
        quilt = (np.mod(ix + iy, 7) == 0) | (np.mod(ix - iy, 7) == 0)
        colour = base[None, None, :] * (light * np.where(quilt, 0.72, 1.0))[..., None]
        colour += _rgb(tier.accent_deep)[None, None, :] * 0.06
    elif material == "crystal":
        deep = _rgb(tier.accent_deep)
        edge_colour = _rgb(tier.accent)
        hot = _rgb(tier.accent_hot)
        distance = np.clip(np.hypot((xs - 0.5) * 2.0, (ys - 0.5) * 2.0) / math.sqrt(2.0), 0.0, 1.0)
        colour = deep[None, None, :] * (1.0 - distance[..., None] ** 1.4) + edge_colour[None, None, :] * (
            distance[..., None] ** 1.4)
        facets = np.mod((xs + ys) * 2.6 + rng.uniform(0, 1), 1.0) < 0.07
        colour = np.where(facets[..., None], colour * 0.6 + hot * 0.4, colour)
        alpha = 0.5 + 0.38 * (1.0 - distance)
        left, top, right, bottom = _edge_distance(width, height)
        rim = (left == 0) | (top == 0) | (right == 0) | (bottom == 0)
        colour = np.where(rim[..., None], colour * 0.4 + hot * 0.6, colour)
        alpha = np.where(rim, 0.92, alpha)
        if width >= 4 and height >= 4:
            sx, sy = max(1, width // 4), max(1, height // 5)
            colour[sy, sx] = hot
            alpha[sy, sx] = 1.0
    elif material == "channel":
        across = xs if width <= height else ys
        core = np.exp(-((across - 0.5) / 0.24) ** 2)
        accent = _rgb(tier.accent)
        hot = _rgb(tier.accent_hot)
        colour = accent[None, None, :] * (0.75 + 0.25 * core[..., None]) + (hot - accent)[None, None, :] * (
            core[..., None] * 0.85)
    elif material == "film":
        # A soap-film shield: almost clear, a faint tint of the set's energy, brighter towards its rim.
        left, top, right, bottom = _edge_distance(width, height)
        edge = np.minimum(np.minimum(left, right), np.minimum(top, bottom)).astype(np.float32)
        rim = np.exp(-edge / 1.2)
        colour = (np.ones((height, width, 3), dtype=np.float32) * 0.86
                  + _rgb(tier.accent)[None, None, :] * 0.14)
        alpha = 0.07 + 0.45 * rim
    elif material == "membrane":
        # An energy wing membrane: a thin glow, brighter along its edges (the fan's veins) and its far end.
        along = ys if height >= width else xs
        across = xs if height >= width else ys
        ripple = 0.5 + 0.5 * np.sin(along * math.tau * 2.0 + rng.uniform(0, math.tau))
        edge = np.minimum(across, 1.0 - across) * min(width, height)
        vein = np.exp(-edge / 0.9)
        colour = _rgb(tier.accent)[None, None, :] * (0.75 + 0.25 * ripple[..., None])
        colour = colour * (1.0 - vein[..., None] * 0.5) + _rgb(tier.accent_hot)[None, None, :] * (vein[..., None] * 0.5)
        alpha = 0.14 + 0.08 * ripple + 0.42 * vein
    elif material == "eye":
        distance = np.clip(np.hypot((xs - 0.5) * 2.0, (ys - 0.5) * 2.0), 0.0, 1.0)
        colour = _rgb(tier.accent_hot)[None, None, :] * (1.0 - distance[..., None]) + _rgb(tier.accent)[
            None, None, :] * distance[..., None]
    elif material == "bubble":
        distance = np.clip(np.hypot((xs - 0.5) * 2.0, (ys - 0.5) * 2.0), 0.0, 1.0)
        colour = np.ones((height, width, 3), dtype=np.float32) * np.array([0.86, 0.93, 1.0], dtype=np.float32)
        alpha = 0.12 + 0.4 * distance ** 3
    else:
        raise ValueError(f"unknown material {material}")
    rgba = np.concatenate([np.clip(colour, 0.0, 1.0), alpha[..., None]], axis=-1)
    return rgba.astype(np.float32)


def paint(model: Model, tier: Tier, width: int, height: int) -> np.ndarray:
    """The whole texture of a laid-out model, RGBA 0..255 uint8."""
    canvas = np.zeros((height, width, 4), dtype=np.float32)
    for bone_index, bone in enumerate(model.bones):
        for cube_index, cube in enumerate(bone.cubes):
            for face, (u, v, w, h) in cube.uv.items():
                seed = cube.seed * 131 + bone_index * 17 + cube_index
                texels = paint_face(cube.material, tier, face, w, h, cube.engrave, seed)
                canvas[v:v + h, u:u + w] = texels
                # Gutter: repeat the edge texels outwards.
                canvas[v - GUTTER:v, u:u + w] = texels[0:1]
                canvas[v + h:v + h + GUTTER, u:u + w] = texels[-1:]
                canvas[v - GUTTER:v + h + GUTTER, u - GUTTER:u] = canvas[v - GUTTER:v + h + GUTTER, u:u + 1]
                canvas[v - GUTTER:v + h + GUTTER, u + w:u + w + GUTTER] = canvas[
                    v - GUTTER:v + h + GUTTER, u + w - 1:u + w]
    return np.round(np.clip(canvas, 0.0, 1.0) * 255.0).astype(np.uint8)
