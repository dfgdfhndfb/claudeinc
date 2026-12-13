#!/usr/bin/env python3
"""Generate the ranger class's interface textures: rarity frames, sniper scope reticles and the HUD.

Everything is pixel art drawn with crisp masks tested at pixel centres (no smooth airbrushed gradients): light
comes in flat steps, and every reticle line carries a one pixel dark outline so it reads against a bright sky as
well as a dark cave. Written under ``assets/bubblegun/textures/gui/ranger/``:

* ``rarity_<id>.png`` - the frame behind an item of each ``RangerRarity``: 72 by 72 texels for an 18 by 18 GUI
  slot (four texels per GUI pixel, like the mod's other GUI sheets); ``rarity_supreme.png`` is 16 frames one under
  another with a ``.mcmeta`` (a rainbow running round the frame);
* ``scope_<type>.png`` - ten 256 by 256 reticles, transparent around their lines, one per optic type of
  DESIGN.md section 2, and ``scope_vignette.png`` - the dark lens surround they are drawn under;
* ``hud_*.png`` - the ammo panel and round pips, eight fire mode marks, the charge and energy bars and a reload
  ring of 16 frames (layouts in each builder's docstring, in GUI pixels; texels are four times that).

Usage:
    python3 tools/generate_ranger_gui.py [--resources DIR] [--sheet FILE]
"""

from __future__ import annotations

import argparse
import colorsys
import math
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Callable, Sequence

import numpy as np
from PIL import Image

from generate_armor_assets import MOD_ID
from ranger_pixel_art import (WHITE, Icon, Pixels, ball, bubble, darker, disc, family, finish, lighter, line,
                              polygon, polyline, rgba, ring, rotated_rect, star, write_mcmeta)
from visual_style import RANGER_FAMILIES, RANGER_RARITY, RANGER_RARITY_GLOW

DEFAULT_RESOURCES = Path("src/main/resources")
GUI_SCALE = 4
"""Texels per GUI pixel of the frames and HUD sheets."""
SCOPE_SIZE = 256
LENS_RADIUS = 118.0
"""Radius of the clear lens in a scope texture, texels from its centre."""
SUPREME_FRAMES = 16
SUPREME_FRAMETIME = 2
RELOAD_FRAMES = 16

Colour = tuple[float, float, float, float]
"""RGBA, 0..1."""
Image4 = np.ndarray
"""An RGBA float image, shape (height, width, 4), 0..1."""

OUTLINE: Colour = (0.04, 0.05, 0.1, 0.78)
"""The dark edge round every reticle line."""
PANEL_FILL: Colour = (14 / 255, 16 / 255, 40 / 255, 0.82)
"""The glassy navy of the mod's panels (``BubbleGui``)."""
PANEL_EDGE: Colour = (230 / 255, 221 / 255, 245 / 255, 0.85)
DARK_EDGE: Colour = (7 / 255, 8 / 255, 24 / 255, 1.0)


def colour(rgb: Sequence[int], alpha: float = 1.0) -> Colour:
    """An 8-bit RGB colour as an RGBA float colour."""
    return rgb[0] / 255.0, rgb[1] / 255.0, rgb[2] / 255.0, alpha


def mix(a: Colour, b: Colour, t: float) -> Colour:
    """``a`` towards ``b`` by ``t`` (0..1)."""
    return tuple(x + (y - x) * t for x, y in zip(a, b))  # type: ignore[return-value]


def hue(h: float, saturation: float = 0.55, value: float = 1.0, alpha: float = 1.0) -> Colour:
    """A rainbow colour at hue ``h`` (0..1, wrapping)."""
    r, g, b = colorsys.hsv_to_rgb(h % 1.0, saturation, value)
    return r, g, b, alpha


# ---------------------------------------------------------------------------------------------------------------
# Masks
# ---------------------------------------------------------------------------------------------------------------

@dataclass(frozen=True)
class Grid:
    """Pixel centres of a ``width`` by ``height`` texture: ``x`` across, ``y`` down."""

    x: np.ndarray
    y: np.ndarray

    @property
    def shape(self) -> tuple[int, int]:
        """(height, width)."""
        return self.x.shape  # type: ignore[return-value]


def grid(width: int, height: int) -> Grid:
    """The pixel centres of a texture."""
    y, x = np.mgrid[0:height, 0:width].astype(np.float32) + 0.5
    return Grid(x, y)


def seg(g: Grid, start: tuple[float, float], end: tuple[float, float], width: float) -> np.ndarray:
    """Pixels within ``width / 2`` of the segment ``start``-``end``."""
    (x0, y0), (x1, y1) = start, end
    dx, dy = x1 - x0, y1 - y0
    length_sq = dx * dx + dy * dy
    if length_sq == 0:
        t = np.zeros_like(g.x)
    else:
        t = np.clip(((g.x - x0) * dx + (g.y - y0) * dy) / length_sq, 0.0, 1.0)
    return np.hypot(g.x - (x0 + dx * t), g.y - (y0 + dy * t)) <= width / 2.0


def path(g: Grid, points: Sequence[tuple[float, float]], width: float) -> np.ndarray:
    """Segments joined end to end."""
    mask = np.zeros(g.shape, dtype=bool)
    for start, end in zip(points, points[1:]):
        mask |= seg(g, start, end, width)
    return mask


def circle(g: Grid, centre: tuple[float, float], radius: float, ry: float | None = None) -> np.ndarray:
    """A filled circle or ellipse."""
    ry = radius if ry is None else ry
    return ((g.x - centre[0]) / radius) ** 2 + ((g.y - centre[1]) / ry) ** 2 <= 1.0


def angle_of(g: Grid, centre: tuple[float, float]) -> np.ndarray:
    """Angle of every pixel round ``centre``, radians -pi..pi (0 to the right, pi/2 down)."""
    return np.arctan2(g.y - centre[1], g.x - centre[0])


def in_arc(angles: np.ndarray, start: float, end: float) -> np.ndarray:
    """Angles within the arc from ``start`` to ``end`` (radians, going clockwise on screen, may wrap)."""
    span = (end - start) % math.tau
    return np.mod(angles - start, math.tau) <= span


def ring_mask(g: Grid, centre: tuple[float, float], radius: float, width: float,
              arc: tuple[float, float] | None = None) -> np.ndarray:
    """A ring ``width`` texels thick; ``arc`` (start, end radians) keeps part of it."""
    mask = np.abs(np.hypot(g.x - centre[0], g.y - centre[1]) - radius) <= width / 2.0
    if arc is not None:
        mask &= in_arc(angle_of(g, centre), *arc)
    return mask


def poly(g: Grid, points: Sequence[tuple[float, float]]) -> np.ndarray:
    """A filled polygon (even-odd rule)."""
    inside = np.zeros(g.shape, dtype=bool)
    for (ax, ay), (bx, by) in zip(points, list(points[1:]) + [points[0]]):
        if ay == by:
            continue
        crosses = (ay > g.y) != (by > g.y)
        x_at = ax + (g.y - ay) * (bx - ax) / (by - ay)
        inside ^= crosses & (g.x < x_at)
    return inside


def dilate(mask: np.ndarray, steps: int = 1, diagonal: bool = True) -> np.ndarray:
    """The mask grown by ``steps`` pixels (eight-connected with ``diagonal``, else four)."""
    grown = mask.copy()
    offsets = [(1, 0), (-1, 0), (0, 1), (0, -1)]
    if diagonal:
        offsets += [(1, 1), (1, -1), (-1, 1), (-1, -1)]
    for _ in range(steps):
        padded = np.pad(grown, 1)
        result = grown.copy()
        for dx, dy in offsets:
            result |= padded[1 + dy:1 + dy + grown.shape[0], 1 + dx:1 + dx + grown.shape[1]]
        grown = result
    return grown


def ticks(g: Grid, centre: tuple[float, float], count: int, inner: float, outer: float, width: float,
          start: float = -math.pi / 2, span: float = math.tau) -> np.ndarray:
    """``count`` radial ticks from ``inner`` to ``outer`` radius, evenly spread over ``span`` from ``start``."""
    mask = np.zeros(g.shape, dtype=bool)
    full_turn = abs(span - math.tau) < 1e-6
    for index in range(count):
        theta = start + span * index / (count if full_turn else max(1, count - 1))
        ux, uy = math.cos(theta), math.sin(theta)
        mask |= seg(g, (centre[0] + ux * inner, centre[1] + uy * inner),
                    (centre[0] + ux * outer, centre[1] + uy * outer), width)
    return mask


# ---------------------------------------------------------------------------------------------------------------
# Composition
# ---------------------------------------------------------------------------------------------------------------

def blank(width: int, height: int) -> Image4:
    """A transparent image."""
    return np.zeros((height, width, 4), dtype=np.float32)


def put(image: Image4, mask: np.ndarray, paint: Colour | np.ndarray) -> None:
    """Lays a colour (or a per-pixel RGBA array) over the masked pixels by its alpha (in place)."""
    source = np.broadcast_to(np.asarray(paint, dtype=np.float32), image.shape)
    alpha = source[..., 3] * mask
    out_alpha = alpha + image[..., 3] * (1.0 - alpha)
    safe = np.where(out_alpha > 0, out_alpha, 1.0)
    for channel in range(3):
        image[..., channel] = (source[..., channel] * alpha + image[..., channel] * image[..., 3] * (1.0 - alpha)) / safe
    image[..., 3] = out_alpha


def reticle(layers: Sequence[tuple[np.ndarray, Colour | np.ndarray]], size: int = SCOPE_SIZE) -> Image4:
    """A scope reticle: every layer's mask in its colour, in order, over a one pixel dark outline round them all."""
    image = blank(size, size)
    union = np.zeros((size, size), dtype=bool)
    for mask, _ in layers:
        union |= mask
    put(image, dilate(union) & ~union, OUTLINE)
    for mask, paint in layers:
        put(image, mask, paint)
    return image


def to_uint8(image: Image4) -> np.ndarray:
    """An RGBA float image as 8-bit."""
    return np.round(np.clip(image, 0.0, 1.0) * 255.0).astype(np.uint8)


def from_pixels(pixels: Pixels) -> Image4:
    """A pixel grid of ``ranger_pixel_art`` as an RGBA float image."""
    return np.array(pixels, dtype=np.float32) / 255.0


def save(image: Image4, path: Path) -> None:
    """Writes an RGBA float image as PNG.

    Raises:
        OSError: if the file cannot be written.
    """
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(to_uint8(image), "RGBA").save(path)


def fam(name: str, alpha: float = 1.0) -> tuple[Colour, Colour, Colour, Colour]:
    """A ranger element family's four tones (deep, body, light, glow) as float colours."""
    return tuple(colour(rgb, alpha) for rgb in RANGER_FAMILIES[name])  # type: ignore[return-value]


# ---------------------------------------------------------------------------------------------------------------
# Rarity frames
# ---------------------------------------------------------------------------------------------------------------

FRAME_GUI = 18
FRAME = FRAME_GUI * GUI_SCALE


def _rounded_square(g: Grid, inset: float, radius: float) -> np.ndarray:
    """A rounded square inset from the frame's edges by ``inset`` texels."""
    lo, hi = inset, FRAME - inset
    cx = np.clip(g.x, lo + radius, hi - radius)
    cy = np.clip(g.y, lo + radius, hi - radius)
    return (g.x >= lo) & (g.x <= hi) & (g.y >= lo) & (g.y <= hi) & (np.hypot(g.x - cx, g.y - cy) <= radius)


def _chamfered_square(g: Grid, inset: float, cut: float) -> np.ndarray:
    """A square inset by ``inset`` texels with its corners cut off ``cut`` texels deep."""
    lo, hi = inset, FRAME - inset
    inside = (g.x >= lo) & (g.x <= hi) & (g.y >= lo) & (g.y <= hi)
    corner = np.minimum(g.x - lo, hi - g.x) + np.minimum(g.y - lo, hi - g.y)
    return inside & (corner >= cut)


def rarity_frame(rarity: str, phase: float = 0.0) -> Image4:
    """The frame behind an item of one rarity, 72 by 72 texels (an 18 by 18 GUI slot; the item sits at 1, 1).

    Every frame has a glassy navy plate and a border in the rarity colour, lit at the top left and shaded at the
    bottom right; richer rarities add ornament and an inner glow whose strength follows ``RangerRarity.glow()``:
    common plain; uncommon corner beads; rare a soft inner glow and two bubbles; epic cut corners and rune notches;
    legendary gold filigree brackets and a gem; mythic a pearl inner line, film shimmer and four gems; supreme
    (``phase`` 0..1 animates it) a white-gold frame with a rainbow running round it and star corners.
    """
    if rarity not in RANGER_RARITY:
        raise ValueError(f"unknown rarity {rarity!r}")
    rank = list(RANGER_RARITY).index(rarity)
    g = grid(FRAME, FRAME)
    image = blank(FRAME, FRAME)
    base = colour(RANGER_RARITY[rarity])
    glow_strength = RANGER_RARITY_GLOW[rarity]
    centre = (FRAME / 2.0, FRAME / 2.0)
    angle = angle_of(g, centre)

    if rank >= 3:
        outer = _chamfered_square(g, 0.0, 10.0)
        inner = _chamfered_square(g, 4.0, 10.0)
    else:
        outer = _rounded_square(g, 0.0, 7.0)
        inner = _rounded_square(g, 4.0, 4.0)
    plate = _rounded_square(g, 4.0, 4.0)
    border = outer & ~inner
    edge = outer & dilate(~outer, 2)

    put(image, plate, PANEL_FILL)
    if glow_strength > 0:
        # The inner glow: two flat steps inwards from the border, never over the middle of the item.
        band1 = inner & dilate(~inner, 3)
        band2 = inner & dilate(~inner, 7) & ~band1
        if rarity == "supreme":
            glow1 = np.stack([*_rainbow_rgb(angle, phase, 0.5), np.full(g.shape, 0.55 * glow_strength)], axis=-1)
            put(image, band1, glow1)
            put(image, band2, mix(base, (1, 1, 1, 1), 0.3)[:3] + (0.22 * glow_strength,))
        else:
            put(image, band1, base[:3] + (0.5 * glow_strength,))
            put(image, band2, base[:3] + (0.22 * glow_strength,))
        if rarity == "mythic":
            put(image, band1, np.stack([*_rainbow_rgb(angle, 0.0, 0.35), np.full(g.shape, 0.25)], axis=-1))

    # The border: lit along the top and left, shaded along the bottom and right.
    lit_side = (g.x + g.y) < FRAME * 0.85
    shade_side = (g.x + g.y) > FRAME * 1.15
    if rarity == "supreme":
        rainbow = np.stack([*_rainbow_rgb(angle, phase, 0.45), np.ones(g.shape)], axis=-1)
        put(image, border, rainbow)
        put(image, border & ((g.x + g.y) < FRAME * 0.7), (1.0, 1.0, 1.0, 0.45))
    else:
        put(image, border, base)
        put(image, border & lit_side, mix(base, (1, 1, 1, 1), 0.35))
        put(image, border & shade_side, mix(base, (0.1, 0.08, 0.25, 1), 0.35))
    put(image, edge, DARK_EDGE)

    if rank >= 1:
        for cx, cy in ((7, 7), (FRAME - 7, 7), (7, FRAME - 7), (FRAME - 7, FRAME - 7)):
            bead = circle(g, (cx, cy), 3.2)
            put(image, dilate(bead) & ~bead, DARK_EDGE)
            put(image, bead, mix(base, (1, 1, 1, 1), 0.25) if rank < 4 else colour((255, 212, 90)))
            put(image, circle(g, (cx - 1, cy - 1), 1.0), (1.0, 1.0, 1.0, 0.9))
    if rank == 2:
        for cx, cy, r in ((14, 13, 3.0), (FRAME - 13, FRAME - 14, 2.4)):
            put(image, ring_mask(g, (cx, cy), r, 1.2), (0.85, 0.97, 1.0, 0.85))
    if rank >= 3:
        for cx, cy, horizontal in ((FRAME / 2, 2, True), (FRAME / 2, FRAME - 2, True), (2, FRAME / 2, False),
                                   (FRAME - 2, FRAME / 2, False)):
            notch = seg(g, (cx - (4 if horizontal else 0), cy - (0 if horizontal else 4)),
                        (cx + (4 if horizontal else 0), cy + (0 if horizontal else 4)), 2.2)
            put(image, notch, mix(base, (1, 1, 1, 1), 0.6))
    if rank >= 4:
        gold = colour((255, 212, 90))
        gold_dark = colour((176, 122, 32))
        for sx, sy in ((1, 1), (-1, 1), (1, -1), (-1, -1)):
            ox = 6.0 if sx > 0 else FRAME - 6.0
            oy = 6.0 if sy > 0 else FRAME - 6.0
            bracket = (path(g, [(ox, oy + sy * 18), (ox, oy), (ox + sx * 18, oy)], 2.2)
                       | ring_mask(g, (ox + sx * 21, oy + sy * 2.5), 2.5, 1.4)
                       | ring_mask(g, (ox + sx * 2.5, oy + sy * 21), 2.5, 1.4))
            put(image, dilate(bracket) & ~bracket & ~border, DARK_EDGE[:3] + (0.7,))
            put(image, bracket, gold if rank != 6 else (1.0, 1.0, 1.0, 1.0))
            put(image, bracket & ((g.x + g.y) > FRAME), gold_dark if rank != 6 else (0.85, 0.85, 0.95, 1.0))
        gem = poly(g, [(FRAME / 2, 0.5), (FRAME / 2 + 4.5, 5.0), (FRAME / 2, 9.5), (FRAME / 2 - 4.5, 5.0)])
        put(image, dilate(gem) & ~gem, DARK_EDGE)
        put(image, gem, base if rank != 6 else hue(phase))
        put(image, gem & (g.x < FRAME / 2) & (g.y < 5.0), (1.0, 1.0, 1.0, 0.7))
    if rank == 5:
        put(image, inner & dilate(~inner, 1), colour((242, 230, 250), 0.9))
    if rank == 6:
        for cx, cy in ((7, 7), (FRAME - 7, 7), (7, FRAME - 7), (FRAME - 7, FRAME - 7)):
            shimmer = 0.5 + 0.5 * math.sin((phase + (cx + cy) / FRAME * 0.25) * math.tau)
            tips = 4.0 + 2.5 * shimmer
            sparkle = (seg(g, (cx - tips, cy), (cx + tips, cy), 1.6) | seg(g, (cx, cy - tips), (cx, cy + tips), 1.6))
            put(image, sparkle, (1.0, 1.0, 1.0, 0.95))
    return image


def _rainbow_rgb(angle: np.ndarray, phase: float, saturation: float) -> tuple[np.ndarray, np.ndarray, np.ndarray]:
    """Rainbow channels by angle round a centre, turned by ``phase`` (0..1). Hue is stepped into twelve flat
    bands, the way pixel art would paint it."""
    h = np.floor(np.mod(angle / math.tau + phase, 1.0) * 12.0) / 12.0
    i = np.floor(h * 6.0)
    f = h * 6.0 - i
    v, s = 1.0, saturation
    p, q, t = v * (1 - s), v * (1 - s * f), v * (1 - s * (1 - f))
    i = np.mod(i, 6)
    r = np.select([i == 0, i == 1, i == 2, i == 3, i == 4, i == 5], [v, q, p, p, t, v])
    gch = np.select([i == 0, i == 1, i == 2, i == 3, i == 4, i == 5], [t, v, v, q, p, p])
    b = np.select([i == 0, i == 1, i == 2, i == 3, i == 4, i == 5], [p, p, t, v, v, q])
    return r.astype(np.float32), gch.astype(np.float32), b.astype(np.float32)


# ---------------------------------------------------------------------------------------------------------------
# Scopes
# ---------------------------------------------------------------------------------------------------------------

C = SCOPE_SIZE / 2.0
CENTRE = (C, C)


def _scope_grid() -> Grid:
    return grid(SCOPE_SIZE, SCOPE_SIZE)


def _cross(g: Grid, gap: float, reach: float, width: float, diagonal: bool = False) -> np.ndarray:
    """Four arms from ``gap`` to ``reach`` texels off centre (along the axes, or the diagonals)."""
    mask = np.zeros(g.shape, dtype=bool)
    for k in range(4):
        theta = k * math.pi / 2 + (math.pi / 4 if diagonal else 0.0)
        ux, uy = math.cos(theta), math.sin(theta)
        mask |= seg(g, (C + ux * gap, C + uy * gap), (C + ux * reach, C + uy * reach), width)
    return mask


def scope_simple() -> Image4:
    """Simple (Pearlshot): a classic duplex cross - heavy posts thinning to fine hairs - with mil dots and a pearl
    centre dot."""
    g = _scope_grid()
    pearl = fam("pearl")
    posts = _cross(g, 46, LENS_RADIUS, 5)
    hairs = _cross(g, 7, 46, 2)
    dots = np.zeros(g.shape, dtype=bool)
    for k in range(4):
        theta = k * math.pi / 2
        for step in (16, 26, 36):
            dots |= circle(g, (C + math.cos(theta) * step, C + math.sin(theta) * step), 2.2)
    return reticle([(posts, pearl[2]), (hairs, pearl[3]), (dots, pearl[3]), (circle(g, CENTRE, 2.0), pearl[3])])


def scope_crystal() -> Image4:
    """Crystal (Frostbite Sniper): six ice shards pointing in at a hexagon, a chevron below the centre and a tiny
    diamond at its heart."""
    g = _scope_grid()
    deep, body, light, glow = fam("frost")
    shards = np.zeros(g.shape, dtype=bool)
    shard_light = np.zeros(g.shape, dtype=bool)
    for k in range(6):
        theta = k * math.pi / 3 - math.pi / 2
        ux, uy = math.cos(theta), math.sin(theta)
        vx, vy = -uy, ux
        tip = (C + ux * 50, C + uy * 50)
        root = (C + ux * 104, C + uy * 104)
        mid = (C + ux * 86, C + uy * 86)
        left = (mid[0] + vx * 7, mid[1] + vy * 7)
        right = (mid[0] - vx * 7, mid[1] - vy * 7)
        shards |= poly(g, [tip, left, root, right])
        shard_light |= poly(g, [tip, left, root, (mid[0], mid[1])])
    hexagon = [(C + math.cos(k * math.pi / 3) * 34, C + math.sin(k * math.pi / 3) * 34) for k in range(7)]
    hex_mask = path(g, hexagon, 2)
    chevron = path(g, [(C - 12, C + 22), (C, C + 12), (C + 12, C + 22)], 2)
    diamond = poly(g, [(C, C - 4), (C + 4, C), (C, C + 4), (C - 4, C)])
    return reticle([(shards, body), (shard_light, light), (hex_mask, glow), (chevron, glow), (diamond, glow)])


def scope_organic() -> Image4:
    """Organic (Venom Longshot): three vines curling in from the rim, dripping, round a slit-pupil eye."""
    g = _scope_grid()
    deep, violet, green, glow = fam("venom")
    vines = np.zeros(g.shape, dtype=bool)
    drops = np.zeros(g.shape, dtype=bool)
    for k in range(3):
        base_angle = k * math.tau / 3 - math.pi / 2
        points = []
        for step in range(28):
            t = step / 27
            radius = 112 - t * 74
            theta = base_angle + t * 1.1 + math.sin(t * 9.0) * 0.08
            points.append((C + math.cos(theta) * radius, C + math.sin(theta) * radius))
        vines |= path(g, points, 3 - 1 * (k == 1))
        for t in (0.35, 0.7):
            x, y = points[int(t * 27)]
            drops |= circle(g, (x, y + 7), 2.6, 3.4)
    lids = (path(g, [(C - 32, C), (C - 16, C - 14), (C, C - 18), (C + 16, C - 14), (C + 32, C)], 2)
            | path(g, [(C - 32, C), (C - 16, C + 14), (C, C + 18), (C + 16, C + 14), (C + 32, C)], 2))
    pupil = circle(g, CENTRE, 3.5, 12.0) & ~circle(g, CENTRE, 1.5, 9.5)
    return reticle([(vines, violet), (drops, green), (lids, green), (pupil, glow),
                    (circle(g, CENTRE, 1.2), glow)])


def scope_energy() -> Image4:
    """Energy (Bubble Rail): a dashed ring of twelve segments, rail lines from the sides, a charge scale of
    fifteen ticks under the centre (the scope code can light them as the rail charges) and a centre ring."""
    g = _scope_grid()
    deep, body, light, glow = fam("bubble")
    angle = angle_of(g, CENTRE)
    dashes = ring_mask(g, CENTRE, 66, 3) & (np.mod(angle + math.pi / 12, math.pi / 6) > math.pi / 24)
    rails = (seg(g, (C - 112, C), (C - 30, C), 2) | seg(g, (C + 30, C), (C + 112, C), 2)
             | seg(g, (C - 112, C - 6), (C - 80, C - 6), 2) | seg(g, (C + 80, C - 6), (C + 112, C - 6), 2)
             | seg(g, (C - 112, C + 6), (C - 80, C + 6), 2) | seg(g, (C + 80, C + 6), (C + 112, C + 6), 2))
    charge = ticks(g, CENTRE, 15, 86, 96, 2, start=math.radians(150), span=math.radians(-120))
    centre_ring = ring_mask(g, CENTRE, 6, 2)
    return reticle([(dashes, body), (rails, light), (charge, deep[:3] + (1.0,)), (centre_ring, glow),
                    (circle(g, CENTRE, 1.3), glow)])


def scope_double() -> Image4:
    """Double (Portal Piercer): two portal rings - blue and violet - overlapping at the centre, a fine cross where
    they meet, and a small second lens up at the right showing the exit portal's own cross."""
    g = _scope_grid()
    deep, blue, violet, glow = fam("portal")
    left = ring_mask(g, (C - 22, C), 48, 3)
    right = ring_mask(g, (C + 22, C), 48, 3)
    cross = _cross(g, 5, 18, 2)
    inset_centre = (C + 70, C - 70)
    inset = ring_mask(g, inset_centre, 24, 3)
    inset_cross = (seg(g, (inset_centre[0] - 14, inset_centre[1]), (inset_centre[0] + 14, inset_centre[1]), 2)
                   | seg(g, (inset_centre[0], inset_centre[1] - 14), (inset_centre[0], inset_centre[1] + 14), 2))
    return reticle([(left, blue), (right, violet), (cross, glow), (inset, violet), (inset_cross, blue),
                    (circle(g, CENTRE, 1.5), glow)])


def scope_star() -> Image4:
    """Star (Celestial Longbow Rifle): a four-pointed gold star outline at the centre, long fine rays, two bow
    limbs arcing left and right, and a constellation of dots strung along the rim."""
    g = _scope_grid()
    deep, gold, pale, white = fam("celestial")
    star_points = []
    for k in range(9):
        radius = 26 if k % 2 == 0 else 7
        theta = -math.pi / 2 + k * math.pi / 4
        star_points.append((C + math.cos(theta) * radius, C + math.sin(theta) * radius))
    star_outline = path(g, star_points, 2)
    rays = _cross(g, 32, 112, 2)
    limbs = (ring_mask(g, (C - 30, C), 84, 3, arc=(math.radians(-50), math.radians(50)))
             | ring_mask(g, (C + 30, C), 84, 3, arc=(math.radians(130), math.radians(230))))
    stars = np.zeros(g.shape, dtype=bool)
    constellation = []
    for k in range(7):
        theta = math.radians(200 + k * 20)
        radius = 100 + (6 if k % 2 else -4)
        constellation.append((C + math.cos(theta) * radius, C + math.sin(theta) * radius))
    for point in constellation:
        stars |= circle(g, point, 2.6)
    strings = path(g, constellation, 1)
    return reticle([(limbs, deep[:3] + (1.0,)), (rays, pale), (strings, gold[:3] + (0.8,)), (stars, white),
                    (star_outline, gold), (circle(g, CENTRE, 1.5), white)])


def scope_abyss() -> Image4:
    """Abyss (Abyssal Executioner): a cross broken into jagged, offset shards around a thin turquoise rift, with
    splinters drifting off into the dark."""
    g = _scope_grid()
    deep, body, violet, turquoise = fam("abyss")
    shards = np.zeros(g.shape, dtype=bool)
    rng = np.random.default_rng(7)
    for k in range(4):
        theta = k * math.pi / 2
        ux, uy = math.cos(theta), math.sin(theta)
        vx, vy = -uy, ux
        distance = 14.0
        while distance < 110:
            length = rng.uniform(10, 22)
            offset = rng.uniform(-3.0, 3.0)
            start = (C + ux * distance + vx * offset, C + uy * distance + vy * offset)
            end = (C + ux * (distance + length) + vx * (offset + rng.uniform(-2, 2)),
                   C + uy * (distance + length) + vy * (offset + rng.uniform(-2, 2)))
            shards |= seg(g, start, end, 3 if distance > 50 else 2)
            distance += length + rng.uniform(3, 6)
    splinters = np.zeros(g.shape, dtype=bool)
    for _ in range(10):
        theta = rng.uniform(0, math.tau)
        radius = rng.uniform(40, 100)
        x, y = C + math.cos(theta) * radius, C + math.sin(theta) * radius
        splinters |= seg(g, (x, y), (x + rng.uniform(-5, 5), y + rng.uniform(-5, 5)), 2)
    rift = poly(g, [(C, C - 20), (C + 4, C), (C, C + 20), (C - 4, C)])
    rift_core = seg(g, (C, C - 14), (C, C + 14), 1)
    return reticle([(shards, violet), (splinters, body[:3] + (1.0,)), (rift, turquoise), (rift_core, (1, 1, 1, 1))])


def scope_dragon() -> Image4:
    """Dragon (Draconic Obliterator): a slit dragon's pupil framed by two curved fangs above and below, flame-tipped
    side posts and stepped range bars under the centre."""
    g = _scope_grid()
    deep, red, gold, hot = fam("draconic")
    # The pupil's lens outline: the inner sides of two overlapping rings.
    pupil_outline = ((ring_mask(g, (C - 22, C), 26, 2) & (g.x > C - 4))
                     | (ring_mask(g, (C + 22, C), 26, 2) & (g.x < C + 4))) & (np.abs(g.y - C) < 22)
    slit = circle(g, CENTRE, 1.6, 12)
    fangs = np.zeros(g.shape, dtype=bool)
    for sy in (-1, 1):
        for sx in (-1, 1):
            root_x = C + sx * 34
            fangs |= poly(g, [(root_x - 6, C + sy * 62), (root_x + 6, C + sy * 62), (C + sx * 12, C + sy * 30)])
    posts = np.zeros(g.shape, dtype=bool)
    for sx in (-1, 1):
        posts |= poly(g, [(C + sx * 112, C - 4), (C + sx * 50, C - 1.5), (C + sx * 42, C), (C + sx * 50, C + 1.5),
                          (C + sx * 112, C + 4)])
    bars = np.zeros(g.shape, dtype=bool)
    for index, width in enumerate((22, 16, 10)):
        y = C + 72 + index * 9
        bars |= seg(g, (C - width, y), (C + width, y), 2)
    return reticle([(posts, red), (fangs, gold), (bars, gold), (pupil_outline, red), (slit, hot)])


def scope_clock() -> Image4:
    """Clock (Timebreaker): a gold dial with twelve hour marks and sixty minute dots, two hands making a V that
    leaves the centre clear, and a small centre ring."""
    g = _scope_grid()
    _, navy, magic, gold = fam("singularity")
    dial = ring_mask(g, CENTRE, 100, 2)
    hour_marks = ticks(g, CENTRE, 12, 86, 98, 3)
    major = ticks(g, CENTRE, 4, 76, 98, 4)
    minute = np.zeros(g.shape, dtype=bool)
    for k in range(60):
        if k % 5:
            theta = k * math.tau / 60
            minute |= circle(g, (C + math.cos(theta) * 93, C + math.sin(theta) * 93), 1.2)
    hands = (seg(g, (C + math.cos(math.radians(-150)) * 12, C + math.sin(math.radians(-150)) * 12),
                 (C + math.cos(math.radians(-150)) * 52, C + math.sin(math.radians(-150)) * 52), 3)
             | seg(g, (C + math.cos(math.radians(-30)) * 12, C + math.sin(math.radians(-30)) * 12),
                   (C + math.cos(math.radians(-30)) * 74, C + math.sin(math.radians(-30)) * 74), 2))
    centre_ring = ring_mask(g, CENTRE, 6, 2)
    return reticle([(dial, magic[:3] + (1.0,)), (minute, magic[:3] + (1.0,)), (hour_marks, gold), (major, gold),
                    (hands, colour((255, 244, 200))), (centre_ring, gold), (circle(g, CENTRE, 1.3), (1, 1, 1, 1))])


def scope_singularity() -> Image4:
    """Singularity (Bubble Singularity Cannon): four spiral arms winding into the centre, a stepped rainbow ring,
    eight gold ticks and a gold centre ring round a white point."""
    g = _scope_grid()
    _, navy, magic, gold = fam("singularity")
    angle = angle_of(g, CENTRE)
    arms = np.zeros(g.shape, dtype=bool)
    for k in range(4):
        points = []
        for step in range(40):
            t = step / 39
            radius = 96 * (1 - t) + 14 * t
            theta = k * math.pi / 2 + t * 2.4
            points.append((C + math.cos(theta) * radius, C + math.sin(theta) * radius))
        arms |= path(g, points, 2.5)
    rainbow_ring = ring_mask(g, CENTRE, 106, 4)
    rainbow = np.stack([*_rainbow_rgb(angle, 0.0, 0.6), np.ones(g.shape)], axis=-1)
    gold_ticks = ticks(g, CENTRE, 8, 110, 118, 3, start=-math.pi / 2 + math.pi / 8)
    centre_ring = ring_mask(g, CENTRE, 8, 2)
    return reticle([(arms, magic[:3] + (1.0,)), (rainbow_ring, rainbow), (gold_ticks, gold), (centre_ring, gold),
                    (circle(g, CENTRE, 1.5), (1, 1, 1, 1))])


def scope_vignette() -> Image4:
    """The lens surround drawn under every reticle: black outside the lens, a dark navy metal rim lit at the top
    left, two flat steps of shade inside the rim and a faint soap-film glint at the upper left. Stretch it to a
    square the height of the screen and fill the rest of the screen black."""
    g = _scope_grid()
    image = blank(SCOPE_SIZE, SCOPE_SIZE)
    distance = np.hypot(g.x - C, g.y - C)
    angle = angle_of(g, CENTRE)
    put(image, distance > LENS_RADIUS + 4, (0.0, 0.0, 0.0, 1.0))
    rim = (distance > LENS_RADIUS - 4) & (distance <= LENS_RADIUS + 4)
    lit = np.cos(angle - math.radians(-135)) > 0.3
    put(image, rim, colour((22, 26, 58)))
    put(image, rim & lit, colour((70, 78, 130)))
    put(image, ring_mask(g, CENTRE, LENS_RADIUS - 4, 1), colour((140, 150, 200), 0.8))
    put(image, (distance > LENS_RADIUS - 12) & (distance <= LENS_RADIUS - 4), (0.0, 0.0, 0.02, 0.3))
    put(image, (distance > LENS_RADIUS - 20) & (distance <= LENS_RADIUS - 12), (0.0, 0.0, 0.02, 0.12))
    glint = ring_mask(g, CENTRE, LENS_RADIUS - 22, 3, arc=(math.radians(-160), math.radians(-115)))
    film = np.stack([*_rainbow_rgb(angle * 3.0, 0.0, 0.35), np.full(g.shape, 0.35)], axis=-1)
    put(image, glint, film)
    return image


SCOPES: dict[str, Callable[[], Image4]] = {
    "simple": scope_simple,
    "crystal": scope_crystal,
    "organic": scope_organic,
    "energy": scope_energy,
    "double": scope_double,
    "star": scope_star,
    "abyss": scope_abyss,
    "dragon": scope_dragon,
    "clock": scope_clock,
    "singularity": scope_singularity,
}
"""Every reticle by optic type (DESIGN.md section 2), in sniper rifle order."""


# ---------------------------------------------------------------------------------------------------------------
# HUD
# ---------------------------------------------------------------------------------------------------------------

def hud_ammo_panel() -> Image4:
    """The ammo panel, 80 by 22 GUI pixels: a round slot for the ammo icon (centre 11, 11; 18 across), then the
    space for the count. It stretches: columns 0..23 are the left cap, 24..71 repeat any column, 72..79 are the
    right cap (every column of the middle is the same)."""
    width, height = 80 * GUI_SCALE, 22 * GUI_SCALE
    g = grid(width, height)
    image = blank(width, height)
    radius = 9.0 * GUI_SCALE
    # A stadium: a straight band with round ends, so every column between the caps is the same.
    end = height / 2.0 - 2.5
    shape = np.hypot(g.x - np.clip(g.x, end + 2, width - end - 2), g.y - height / 2.0) <= end
    put(image, shape, PANEL_FILL)
    top_band = shape & (g.y < height * 0.38)
    put(image, top_band, (0.35, 0.4, 0.7, 0.18))
    edge = shape & dilate(~shape, 4)
    put(image, edge, PANEL_EDGE)
    put(image, shape & dilate(~shape, 2), DARK_EDGE)
    sheen = shape & (np.abs(g.y - 3.5 * GUI_SCALE) < 2) & (g.x > 24 * GUI_SCALE) & (g.x < 72 * GUI_SCALE)
    put(image, sheen, (1.0, 1.0, 1.0, 0.35))
    slot_centre = (11.0 * GUI_SCALE, 11.0 * GUI_SCALE)
    slot = circle(g, slot_centre, 9.0 * GUI_SCALE)
    put(image, slot, (0.03, 0.04, 0.1, 0.75))
    put(image, ring_mask(g, slot_centre, 9.0 * GUI_SCALE - 2, 4),
        np.stack([*_rainbow_rgb(angle_of(g, slot_centre), 0.6, 0.35), np.full(g.shape, 0.95)], axis=-1))
    put(image, ring_mask(g, slot_centre, 6.0 * GUI_SCALE, 2, arc=(math.radians(-160), math.radians(-110))),
        (1.0, 1.0, 1.0, 0.7))
    return image


PIP_W, PIP_H = 8, 12
"""Size of one magazine pip, GUI pixels."""


def _pip(kind: str, state: str) -> Image4:
    """One magazine pip, 8 by 12 GUI pixels: a tiny round of the family (arrow, bolt, bubble, pearl) loaded, spent
    (a faint ghost of it) or special (lit in the special charge's gold)."""
    icon = Icon(12)
    cx = 4.0
    _, wood, _, _ = family("wood")
    steel = rgba((196, 206, 222))
    if kind == "arrow":
        line(icon, (cx, 10.0), (cx, 4.0), wood, 1.2)
        polygon(icon, [(cx, 1.2), (cx + 2.2, 4.2), (cx - 2.2, 4.2)], steel)
        line(icon, (cx - 1.5, 10.6), (cx, 8.8), WHITE, 1.0)
        line(icon, (cx + 1.5, 10.6), (cx, 8.8), WHITE, 1.0)
    elif kind == "bolt":
        polygon(icon, rotated_rect(cx, 7.0, 2.0, 5.0, 0.0), rgba((120, 92, 70)))
        polygon(icon, [(cx, 1.2), (cx + 2.4, 3.8), (cx, 4.8), (cx - 2.4, 3.8)], steel)
        polygon(icon, rotated_rect(cx, 9.8, 4.4, 1.4, 0.0), steel)
    elif kind == "bubble":
        polygon(icon, rotated_rect(cx, 8.0, 4.2, 5.0, 0.0), rgba((216, 172, 80)))
        disc(icon, cx, 3.8, 2.4, rgba((90, 220, 235)))
        icon.put(int(cx - 1), 3, WHITE)
    elif kind == "pearl":
        polygon(icon, rotated_rect(cx, 7.2, 3.4, 7.0, 0.0), rgba((150, 158, 176)))
        disc(icon, cx, 2.8, 1.9, rgba((237, 230, 247)))
    else:
        raise ValueError(f"unknown pip kind {kind!r}")
    image = from_pixels(finish(icon, GUI_SCALE))[:PIP_H * GUI_SCALE, :PIP_W * GUI_SCALE].copy()
    if state == "spent":
        image[..., :3] = image[..., :3] * 0.35 + 0.2
        image[..., 3] *= 0.45
    elif state == "special":
        glow = np.array(colour((255, 212, 90))[:3], dtype=np.float32)
        image[..., :3] = image[..., :3] * 0.55 + glow * 0.45
    elif state != "loaded":
        raise ValueError(f"unknown pip state {state!r}")
    return image


def hud_ammo_pips() -> Image4:
    """The magazine pips, 24 by 48 GUI pixels: rows of 12 for arrow, bolt, bubble and pearl rounds (top to
    bottom); columns of 8 for loaded, spent and special-loaded."""
    sheet = blank(3 * PIP_W * GUI_SCALE, 4 * PIP_H * GUI_SCALE)
    for row, kind in enumerate(("arrow", "bolt", "bubble", "pearl")):
        for column, state in enumerate(("loaded", "spent", "special")):
            y, x = row * PIP_H * GUI_SCALE, column * PIP_W * GUI_SCALE
            sheet[y:y + PIP_H * GUI_SCALE, x:x + PIP_W * GUI_SCALE] = _pip(kind, state)
    return sheet


def _mode_icon(mode: str) -> Icon:
    """A 16 by 16 fire mode mark."""
    icon = Icon(16)
    _, bubble_body, bubble_light, bubble_glow = family("bubble")
    _, ember, ember_light, ember_glow = family("ember")
    _, _, gold, _ = family("celestial")

    def round_(x: float, y: float, r: float = 2.4, tint: tuple[int, int, int, int] = bubble_body) -> None:
        ball(icon, x, y, r, tint)

    if mode == "single":
        round_(8.0, 8.0, 4.4)
    elif mode == "burst":
        for x, y in ((3.5, 12.5), (8.0, 8.0), (12.5, 3.5)):
            round_(x, y, 2.6)
    elif mode == "auto":
        for x in (4.0, 9.0, 14.0):
            round_(x, 6.5, 2.0)
        line(icon, (1.5, 12.0), (14.5, 12.0), bubble_light, 1.0)
        line(icon, (3.5, 14.5), (12.5, 14.5), bubble_light, 1.0)
    elif mode == "charged":
        ring(icon, 8.0, 8.0, 6.2, 1.4, gold, arc=(-math.pi, math.pi * 0.5))
        round_(8.0, 8.0, 3.4, rgba(gold))
        star(icon, 8.0, 8.0, 2.6, 0.9, rgba(WHITE))
    elif mode == "spread":
        for theta in (-150, -90, -30):
            rad = math.radians(theta)
            round_(8.0 + math.cos(rad) * 6.0, 12.5 + math.sin(rad) * 7.5, 2.2)
        round_(8.0, 13.5, 1.5, bubble_glow)
    elif mode == "ricochet":
        line(icon, (13.5, 1.0), (13.5, 15.0), rgba((150, 158, 176)), 2.0)
        polyline(icon, [(1.5, 3.0), (12.0, 8.0), (2.5, 13.5)], bubble_light, 1.0)
        round_(3.0, 13.0, 2.0)
    elif mode == "homing":
        ring(icon, 11.0, 5.0, 3.6, 1.2, ember)
        disc(icon, 11.0, 5.0, 1.0, ember_light)
        polyline(icon, [(2.0, 14.0), (3.0, 9.5), (5.5, 7.0)], bubble_light, 1.0)
        round_(3.0, 13.0, 2.2)
    elif mode == "explosive":
        star(icon, 8.0, 8.5, 7.2, 3.4, rgba(ember), points=8)
        star(icon, 8.0, 8.5, 4.4, 2.0, rgba(ember_light), points=8)
        disc(icon, 8.0, 8.5, 1.6, ember_glow)
    else:
        raise ValueError(f"unknown fire mode {mode!r}")
    return icon


MODES = ("single", "burst", "auto", "charged", "spread", "ricochet", "homing", "explosive")
"""Fire modes with a HUD mark, by their ``RangerWeaponSpec`` names."""


def _bar(fill: Callable[[Grid, np.ndarray], np.ndarray], full: Callable[[Grid, np.ndarray], np.ndarray]) -> Image4:
    """A bar sheet, 64 by 24 GUI pixels: row 0..7 the empty track with its frame, 8..15 the fill, 16..23 the fill
    when full. Draw the track, then the fill (or full row) cropped from the left to the progress."""
    width, height = 64 * GUI_SCALE, 8 * GUI_SCALE
    g = grid(width, height)
    radius = height / 2.0 - 1
    shape = np.hypot(g.x - np.clip(g.x, radius + 1, width - radius - 1), g.y - height / 2.0) <= radius
    inner = np.hypot(g.x - np.clip(g.x, radius + 1, width - radius - 1), g.y - height / 2.0) <= radius - 4
    track = blank(width, height)
    put(track, shape, DARK_EDGE)
    put(track, inner, PANEL_FILL)
    put(track, shape & ~inner & (g.y < height / 2), PANEL_EDGE[:3] + (0.55,))
    put(track, inner & (g.y < height * 0.35), (0.4, 0.45, 0.8, 0.15))
    fill_row = blank(width, height)
    put(fill_row, inner, fill(g, inner))
    full_row = blank(width, height)
    put(full_row, inner, full(g, inner))
    return np.concatenate([track, fill_row, full_row], axis=0)


def _stepped_bands(g: Grid, colours: Sequence[Colour], height: float) -> np.ndarray:
    """Horizontal flat bands of colour, top to bottom (the light steps of a pixel-art bar)."""
    result = np.zeros(g.shape + (4,), dtype=np.float32)
    band = np.clip((g.y / height * len(colours)).astype(int), 0, len(colours) - 1)
    for index, band_colour in enumerate(colours):
        result[band == index] = band_colour
    return result


def hud_charge_bar() -> Image4:
    """The charge bar (bows, charged shots, rails): bubble cyan stepping to white, with bubble rings in it; full,
    it turns gold with white sparkles. Layout as :func:`_bar`."""
    deep, body, light, glow = fam("bubble")
    height = 8 * GUI_SCALE

    def fill(g: Grid, inner: np.ndarray) -> np.ndarray:
        bands = _stepped_bands(g, [glow, light, body, body, mix(body, deep, 0.5)], height)
        bubbles = np.zeros(g.shape, dtype=bool)
        for x in range(10, 64 * GUI_SCALE, 22):
            bubbles |= ring_mask(g, (x + 0.5, height / 2 + (3 if (x // 22) % 2 else -2)), 2.2, 1.2)
        bands[bubbles] = (1.0, 1.0, 1.0, 0.9)
        return bands

    def full(g: Grid, inner: np.ndarray) -> np.ndarray:
        _, gold, pale, white = fam("celestial")
        bands = _stepped_bands(g, [white, pale, gold, gold, mix(gold, (0.6, 0.35, 0.1, 1), 0.4)], height)
        sparkles = np.zeros(g.shape, dtype=bool)
        for x in range(14, 64 * GUI_SCALE, 30):
            sparkles |= seg(g, (x - 3, height / 2), (x + 3, height / 2), 1.2)
            sparkles |= seg(g, (x, height / 2 - 3), (x, height / 2 + 3), 1.2)
        bands[sparkles] = (1.0, 1.0, 1.0, 1.0)
        return bands

    return _bar(fill, full)


def hud_energy_bar() -> Image4:
    """The energy bar (Draconic Assault's overdrive and other energy weapons): red-gold scales of energy; full,
    it burns white-gold. Layout as :func:`_bar`."""
    deep, red, gold, hot = fam("draconic")
    height = 8 * GUI_SCALE

    def scales(g: Grid) -> np.ndarray:
        cell = 10.0
        local = np.mod(g.x + np.where(np.mod(np.floor(g.y / 5), 2) == 0, 0.0, cell / 2), cell) - cell / 2
        return np.abs(np.hypot(local, np.mod(g.y, 5.0) - 5.0) - 5.0) < 0.8

    def fill(g: Grid, inner: np.ndarray) -> np.ndarray:
        bands = _stepped_bands(g, [gold, red, red, mix(red, deep, 0.5)], height)
        bands[scales(g)] = mix(red, deep, 0.6)
        return bands

    def full(g: Grid, inner: np.ndarray) -> np.ndarray:
        bands = _stepped_bands(g, [hot, hot, gold, mix(gold, red, 0.5)], height)
        bands[scales(g)] = gold
        return bands

    return _bar(fill, full)


def hud_reload() -> Image4:
    """The reload ring, 24 by 24 GUI pixels a frame, 16 frames one under another (frame ``k`` shows ``k / 15`` of
    the reload done, the last one the ready flash): a dark track, the done part in bubble cyan with a bubble at
    its head, sweeping clockwise from the top. Pick the frame by progress; it is not a looping animation."""
    size = 24 * GUI_SCALE
    deep, body, light, glow = fam("bubble")
    frames = []
    centre = (size / 2.0, size / 2.0)
    g = grid(size, size)
    angle = angle_of(g, centre)
    from_top = np.mod(angle + math.pi / 2, math.tau)
    radius = size / 2.0 - 10
    for index in range(RELOAD_FRAMES):
        progress = index / (RELOAD_FRAMES - 1)
        frame = blank(size, size)
        track = ring_mask(g, centre, radius, 10)
        put(frame, dilate(track, 2) & ~track, DARK_EDGE)
        put(frame, track, PANEL_FILL)
        done = track & (from_top <= progress * math.tau + 1e-6)
        if index == RELOAD_FRAMES - 1:
            put(frame, track, glow)
            put(frame, ring_mask(g, centre, radius, 4), (1.0, 1.0, 1.0, 1.0))
        elif progress > 0:
            put(frame, done, body)
            put(frame, done & (np.hypot(g.x - centre[0], g.y - centre[1]) < radius), light)
            head = progress * math.tau - math.pi / 2
            hx, hy = centre[0] + math.cos(head) * radius, centre[1] + math.sin(head) * radius
            put(frame, circle(g, (hx, hy), 7.5), glow)
            put(frame, ring_mask(g, (hx, hy), 6.5, 2), (1.0, 1.0, 1.0, 1.0))
        frames.append(frame)
    return np.concatenate(frames, axis=0)


# ---------------------------------------------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------------------------------------------

def build_all() -> dict[str, Image4]:
    """Every texture, by file name under ``textures/gui/ranger/``."""
    textures: dict[str, Image4] = {}
    for rarity in RANGER_RARITY:
        if rarity == "supreme":
            frames = [rarity_frame(rarity, index / SUPREME_FRAMES) for index in range(SUPREME_FRAMES)]
            textures[f"rarity_{rarity}.png"] = np.concatenate(frames, axis=0)
        else:
            textures[f"rarity_{rarity}.png"] = rarity_frame(rarity)
    for name, build in SCOPES.items():
        textures[f"scope_{name}.png"] = build()
    textures["scope_vignette.png"] = scope_vignette()
    textures["hud_ammo_panel.png"] = hud_ammo_panel()
    textures["hud_ammo_pips.png"] = hud_ammo_pips()
    for mode in MODES:
        textures[f"hud_mode_{mode}.png"] = from_pixels(finish(_mode_icon(mode), GUI_SCALE))
    textures["hud_charge_bar.png"] = hud_charge_bar()
    textures["hud_energy_bar.png"] = hud_energy_bar()
    textures["hud_reload.png"] = hud_reload()
    return textures


def contact_sheet(textures: dict[str, Image4], path: Path) -> None:
    """Writes a labelled preview: the scopes over a sky-and-grass test scene with the vignette, the rarity frames
    with a sample icon in them (and the Supreme frames in a row), and the HUD pieces.

    Raises:
        OSError: if the file cannot be written.
    """
    from PIL import ImageDraw

    width = 1360
    scene = np.zeros((SCOPE_SIZE, SCOPE_SIZE, 4), dtype=np.float32)
    rows = np.arange(SCOPE_SIZE)[:, None]
    scene[..., 0] = np.where(rows < 150, 0.55, 0.3)
    scene[..., 1] = np.where(rows < 150, 0.75, 0.55)
    scene[..., 2] = np.where(rows < 150, 0.95, 0.25)
    scene[..., 3] = 1.0
    scene[60:110, 150:200] = (0.95, 0.97, 1.0, 1.0)
    scene[150:256, :, :3] *= 0.85 + 0.15 * (np.indices((106, SCOPE_SIZE)).sum(axis=0) % 2)[..., None]
    scope_names = [name for name in textures if name.startswith("scope_") and name != "scope_vignette.png"]
    columns = 5
    scope_rows = math.ceil(len(scope_names) / columns)
    height = scope_rows * (SCOPE_SIZE + 24) + 400
    sheet = Image.new("RGBA", (width, height), (40, 40, 52, 255))
    draw = ImageDraw.Draw(sheet)
    vignette = textures["scope_vignette.png"]
    for index, name in enumerate(scope_names):
        composite = scene.copy()
        for layer in (vignette, textures[name]):
            alpha = layer[..., 3:]
            composite[..., :3] = layer[..., :3] * alpha + composite[..., :3] * (1 - alpha)
        x = (index % columns) * (SCOPE_SIZE + 16) + 8
        y = (index // columns) * (SCOPE_SIZE + 24) + 20
        sheet.paste(Image.fromarray(to_uint8(composite), "RGBA"), (x, y))
        draw.text((x, y - 14), name, fill=(235, 235, 245, 255))
    top = scope_rows * (SCOPE_SIZE + 24) + 20
    draw.text((8, top - 14), "rarity frames (x2, sample icon inside) and supreme frames:", fill=(235, 235, 245, 255))
    sample_path = Path(__file__).resolve().parents[1] / "src/main/resources/assets/bubblegun/textures/item/soapshot.png"
    sample = None
    if sample_path.exists():
        sample = Image.open(sample_path).convert("RGBA").resize((128, 128), Image.NEAREST)
    for index, rarity in enumerate(RANGER_RARITY):
        frame = textures[f"rarity_{rarity}.png"][:FRAME]
        x = 8 + index * 160
        tile = Image.new("RGBA", (144, 144), (139, 139, 139, 255))
        tile.alpha_composite(Image.fromarray(to_uint8(frame), "RGBA").resize((144, 144), Image.NEAREST))
        if sample is not None:
            tile.alpha_composite(sample, (8, 8))
        sheet.paste(tile, (x, top))
        draw.text((x, top + 146), rarity, fill=(235, 235, 245, 255))
    supreme = textures["rarity_supreme.png"]
    for index in range(SUPREME_FRAMES):
        frame = Image.fromarray(to_uint8(supreme[index * FRAME:(index + 1) * FRAME]), "RGBA")
        sheet.alpha_composite(frame, (8 + index * 80, top + 168))
    hud_top = top + 260
    x = 8
    for name in ("hud_ammo_panel.png", "hud_ammo_pips.png", "hud_charge_bar.png", "hud_energy_bar.png"):
        image = Image.fromarray(to_uint8(textures[name]), "RGBA")
        sheet.alpha_composite(image, (x, hud_top))
        draw.text((x, hud_top - 14), name, fill=(235, 235, 245, 255))
        x += image.width + 16
    for index, mode in enumerate(MODES):
        image = Image.fromarray(to_uint8(textures[f"hud_mode_{mode}.png"]), "RGBA")
        sheet.alpha_composite(image, (8 + index * 72, hud_top + 100))
    reload_sheet = textures["hud_reload.png"]
    size = 24 * GUI_SCALE
    for index in range(0, RELOAD_FRAMES, 3):
        image = Image.fromarray(to_uint8(reload_sheet[index * size:(index + 1) * size]), "RGBA")
        sheet.alpha_composite(image.resize((64, 64), Image.BOX), (600 + index // 3 * 70, hud_top + 100))
    path.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(path)


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate the ranger interface textures.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    parser.add_argument("--sheet", type=Path, help="also write a labelled preview PNG here")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    folder = args.resources / "assets" / MOD_ID / "textures" / "gui" / "ranger"
    try:
        textures = build_all()
        for name, image in textures.items():
            save(image, folder / name)
        write_mcmeta(folder / "rarity_supreme.png.mcmeta", SUPREME_FRAMETIME)
        if args.sheet is not None:
            contact_sheet(textures, args.sheet)
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {len(textures) + 1} files to {folder}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
