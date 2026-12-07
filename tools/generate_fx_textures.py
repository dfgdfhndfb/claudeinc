#!/usr/bin/env python3
"""Generate the textures of the BubbleFX effects engine (``assets/bubblegun/textures/fx``).

All are white (or near white) so effect files tint them with ``color``; alpha is the coverage or the light.

* ``soft``: a smooth round glow for flashes, halos and soft light. Light has no edges, so it is the one texture
  drawn smooth (``blur`` in its ``.mcmeta``).
* ``spark``, ``droplet``, ``ring``, ``trail``, ``bubble``: pixel art in the game's own style, their brightness cut
  into a few flat steps with an ordered dither where two steps meet, drawn crisp like the game's particles.
* ``bubble`` is also the stand-in for the iridescent bubble shader under shader packs: a thin soap film with
  the same colours the shader computes (three wavelengths interfering), a bright rim and a highlight.

Usage:
    python3 tools/generate_fx_textures.py [--resources DIR]
"""

from __future__ import annotations

import argparse
import json
import math
from pathlib import Path

from PIL import Image

BAYER = ((0, 8, 2, 10), (12, 4, 14, 6), (3, 11, 1, 9), (15, 7, 13, 5))
STEPS = 5


def smoothstep(edge0: float, edge1: float, x: float) -> float:
    """0 below ``edge0``, 1 above ``edge1``, an S-curve between (edges may run either way)."""
    if edge0 == edge1:
        return 0.0 if x < edge0 else 1.0
    t = max(0.0, min(1.0, (x - edge0) / (edge1 - edge0)))
    return t * t * (3.0 - 2.0 * t)


def stepped(value: float, x: int, y: int) -> float:
    """``value`` (0..1) cut into ``STEPS`` flat levels, dithered where two levels meet."""
    scaled = max(0.0, min(1.0, value)) * STEPS
    low = math.floor(scaled)
    threshold = (BAYER[y % 4][x % 4] + 0.5) / 16.0
    level = low + (1 if scaled - low > threshold else 0)
    return min(STEPS, level) / STEPS


def render(size: tuple[int, int], shade, pixel_art: bool, supersample: int = 4) -> Image.Image:
    """Draws ``shade(u, v) -> (r, g, b, a)`` (0..1, u and v 0..1 across the texture), averaged over subpixels."""
    width, height = size
    image = Image.new("RGBA", size)
    for y in range(height):
        for x in range(width):
            total = [0.0, 0.0, 0.0, 0.0]
            for sy in range(supersample):
                for sx in range(supersample):
                    u = (x + (sx + 0.5) / supersample) / width
                    v = (y + (sy + 0.5) / supersample) / height
                    for index, channel in enumerate(shade(u, v)):
                        total[index] += channel
            count = supersample * supersample
            r, g, b, a = (channel / count for channel in total)
            if pixel_art:
                a = stepped(a, x, y)
            image.putpixel((x, y), tuple(round(max(0.0, min(1.0, c)) * 255) for c in (r, g, b, a)))
    return image


def soft(u: float, v: float):
    d = math.hypot(u - 0.5, v - 0.5) * 2.0
    return 1.0, 1.0, 1.0, math.exp(-d * d * 4.0) * smoothstep(1.0, 0.85, d)


def spark(u: float, v: float):
    dx, dy = abs(u - 0.5) * 2.0, abs(v - 0.5) * 2.0
    core = smoothstep(0.45, 0.0, math.hypot(dx, dy))
    rays = max(smoothstep(0.16, 0.0, dx) * smoothstep(1.0, 0.1, dy), smoothstep(0.16, 0.0, dy) * smoothstep(1.0, 0.1, dx))
    return 1.0, 1.0, 1.0, min(1.0, core + rays * 0.8)


def droplet(u: float, v: float):
    d = math.hypot(u - 0.5, v - 0.5) * 2.0
    body = smoothstep(1.0, 0.8, d)
    glint = smoothstep(0.3, 0.0, math.hypot(u - 0.38, v - 0.36) * 2.0)
    shade = 0.78 + 0.22 * glint
    # Flat levels (0.6 body, 0.8 rim, 1 glint) so the pixel steps fall on them without dithering.
    level = 1.0 if glint > 0.5 else (0.8 if d > 0.62 else 0.6)
    return shade, shade, 1.0, body * level


def ring(u: float, v: float):
    d = math.hypot(u - 0.5, v - 0.5) * 2.0
    band = max(0.0, 1.0 - abs(d - 0.82) / 0.12)
    return 1.0, 1.0, 1.0, band * band * (3.0 - 2.0 * band)


def trail(u: float, v: float):
    across = abs(u - 0.5) * 2.0
    return 1.0, 1.0, 1.0, smoothstep(1.0, 0.0, across) ** 1.5


def thin_film(thickness: float, cos_view: float) -> tuple[float, float, float]:
    """The reflected colour of a soap film, as the bubble shader computes it."""
    index = 1.33
    sin_inside = (1.0 - cos_view * cos_view) / (index * index)
    cos_inside = math.sqrt(max(0.0, 1.0 - sin_inside))
    path = 2.0 * index * thickness * cos_inside
    return tuple(0.5 - 0.5 * math.cos(2.0 * math.pi * path / wavelength) for wavelength in (650.0, 532.0, 450.0))


def bubble(u: float, v: float):
    px, py = u * 2.0 - 1.0, v * 2.0 - 1.0
    r2 = px * px + py * py
    if r2 > 1.0:
        return 0.0, 0.0, 0.0, 0.0
    radius = math.sqrt(r2)
    cos_view = math.sqrt(1.0 - r2)
    fresnel = 0.04 + 0.96 * (1.0 - cos_view) ** 5
    swirl = 0.5 + 0.5 * math.sin(px * 3.1 + py * 2.3) * math.cos(py * 2.7 - px)
    thickness = 380.0 * (0.62 + 0.36 * swirl) * (1.0 + 0.32 * py)
    film = thin_film(thickness, cos_view)
    highlight = smoothstep(0.22, 0.0, math.hypot(px + 0.38, py + 0.42)) \
        + 0.45 * smoothstep(0.12, 0.0, math.hypot(px - 0.42, py - 0.5))
    rim = smoothstep(0.7, 1.0, radius)
    colour = [min(1.0, c * (0.45 + 1.1 * fresnel + 0.5 * rim) + highlight) for c in film]
    alpha = min(1.0, 0.08 + 0.8 * fresnel + 0.35 * rim + highlight) * smoothstep(1.0, 0.94, radius)
    return colour[0], colour[1], colour[2], alpha


TEXTURES = {
    "soft": ((32, 32), soft, False),
    "spark": ((16, 16), spark, True),
    "droplet": ((16, 16), droplet, True),
    "ring": ((32, 32), ring, True),
    "trail": ((8, 32), trail, True),
    "bubble": ((32, 32), bubble, True),
}


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--resources", type=Path,
                        default=Path(__file__).resolve().parent.parent / "src/main/resources")
    args = parser.parse_args()
    folder = args.resources / "assets/bubblegun/textures/fx"
    folder.mkdir(parents=True, exist_ok=True)
    for name, (size, shade, pixel_art) in TEXTURES.items():
        render(size, shade, pixel_art).save(folder / f"{name}.png")
        meta = {"texture": {"blur": not pixel_art, "clamp": True}}
        (folder / f"{name}.png.mcmeta").write_text(json.dumps(meta, indent=2) + "\n")
        print("wrote", folder / f"{name}.png")


if __name__ == "__main__":
    main()
