#!/usr/bin/env python3
"""Generate the textures of the warrior weapons' swing and impact effects (``SlashTextures``).

The swing trails are meshes swept by the blade (``SlashRenderer``): a texture's ``u`` runs along the trail's age
(0 at the blade, 1 at the trail's end) and its ``v`` along the blade line (0 at its inner end, 1 past its outer
end), so the textures shape the trail: a crisp bright cut where the edge passed, a soft glow fading behind it,
breaking up into wisps as it dissolves. Impact textures are drawn around a centre (rings) or along a line (cuts).

Two kinds:

* glowing textures (drawn added to what is behind): white scaled by brightness, the alpha equal to it;
* soft textures (drawn blended over it): white, the alpha is the coverage. Both are tinted by the game.

The effects are pixel art in the game's own style: every texture is drawn at four times its (small) size,
averaged down, then its brightness is cut into a few flat steps with an ordered dither where two steps meet, so
the game draws them as crisp pixels (unfiltered) like its own textures. Textures wrap seamlessly along ``u``
where they are drawn around a circle. Animated textures hold their frames one under another, top first; the game
plays them in a loop. Writes ``textures/effect/<name>.png``; ``--sheet`` also writes a labelled contact sheet.

Usage:
    python3 tools/generate_slash_textures.py [--resources DIR] [--sheet FILE]
"""

from __future__ import annotations

import argparse
import math
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Callable

import numpy as np

from generate_armor_assets import encode_png

MOD_ID = "bubblegun"
DEFAULT_RESOURCES = Path("src/main/resources")
SUPERSAMPLE = 4


LEVELS = 4
"""Flat brightness steps of the pixel art (besides nothing)."""

FLOOR = 0.1
"""Brightness below which a pixel is left empty, so faint edges end cleanly instead of in scattered dots."""

DITHER = 0.55
"""How far the dither reaches into a step: only a band where two steps meet is dithered."""

BAYER = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]], dtype=float) / 16.0
"""The ordered dither where two brightness steps meet."""


@dataclass(frozen=True)
class Field:
    """The sample points of a texture: ``u`` across (columns) and ``v`` down (rows), both 0..1, and the phase of
    the animation frame being drawn (0 for a still texture; frame / frames for an animated one)."""

    u: np.ndarray
    v: np.ndarray
    phase: float = 0.0


def field(width: int, height: int, phase: float = 0.0) -> Field:
    """Supersampled sample points of a ``width`` x ``height`` texture."""
    us = (np.arange(width * SUPERSAMPLE) + 0.5) / (width * SUPERSAMPLE)
    vs = (np.arange(height * SUPERSAMPLE) + 0.5) / (height * SUPERSAMPLE)
    v, u = np.meshgrid(vs, us, indexing="ij")
    return Field(u, v, phase)


def smooth(edge0: float, edge1: float, value: np.ndarray) -> np.ndarray:
    """Smoothstep of ``value`` from ``edge0`` to ``edge1`` (either order)."""
    t = np.clip((value - edge0) / (edge1 - edge0), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def gauss(value: np.ndarray, center: float | np.ndarray, sigma: float | np.ndarray) -> np.ndarray:
    """A bell of height 1 around ``center``."""
    return np.exp(-0.5 * ((value - center) / sigma) ** 2)


def value_noise(u: np.ndarray, v: np.ndarray, cells_u: int, cells_v: int, seed: int,
                wrap_u: bool = False) -> np.ndarray:
    """Smooth value noise 0..1 on a ``cells_u`` x ``cells_v`` lattice (wrapping along ``u`` if asked)."""
    random = np.random.default_rng(seed)
    lattice = random.random((cells_v + 1, cells_u + 1))
    if wrap_u:
        lattice[:, -1] = lattice[:, 0]
    x = u * cells_u
    y = v * cells_v
    x0 = np.clip(np.floor(x).astype(int), 0, cells_u - 1)
    y0 = np.clip(np.floor(y).astype(int), 0, cells_v - 1)
    fx = x - x0
    fy = y - y0
    sx = fx * fx * (3.0 - 2.0 * fx)
    sy = fy * fy * (3.0 - 2.0 * fy)
    top = lattice[y0, x0] * (1.0 - sx) + lattice[y0, x0 + 1] * sx
    bottom = lattice[y0 + 1, x0] * (1.0 - sx) + lattice[y0 + 1, x0 + 1] * sx
    return top * (1.0 - sy) + bottom * sy


def fbm(u: np.ndarray, v: np.ndarray, cells_u: int, cells_v: int, seed: int, octaves: int = 3,
        wrap_u: bool = False) -> np.ndarray:
    """Layered value noise 0..1: each octave twice as fine and half as strong."""
    total = np.zeros_like(u)
    weight = 0.0
    for octave in range(octaves):
        scale = 2 ** octave
        strength = 0.5 ** octave
        total += strength * value_noise(u, v, cells_u * scale, cells_v * scale, seed + octave * 7919, wrap_u)
        weight += strength
    return total / weight


def streaks(v: np.ndarray, count: int, seed: int, depth: float) -> np.ndarray:
    """Speed lines along ``u``: brightness varying across ``v`` only, 1 - depth .. 1."""
    return 1.0 - depth + depth * value_noise(np.zeros_like(v), v, 1, count, seed)


def sparkles(f: Field, count: int, seed: int, v_from: float, v_to: float, strength: float,
             u_to: float = 0.8) -> np.ndarray:
    """Little crosses of light scattered over the texture (pixel stars): each frame of an animation lights a
    different share of them, so they twinkle."""
    random = np.random.default_rng(seed)
    light = np.zeros_like(f.u)
    for index in range(count):
        cu = random.random() * u_to
        cv = v_from + random.random() * (v_to - v_from)
        size = 0.6 + 0.4 * random.random()
        phase = random.random()
        twinkle = 0.5 + 0.5 * math.cos((f.phase - phase) * 2.0 * math.pi)
        arm_u = 0.02 * size
        arm_v = 0.045 * size
        cross = np.maximum(gauss(f.u, cu, arm_u * 0.35) * gauss(f.v, cv, arm_v),
                           gauss(f.u, cu, arm_u) * gauss(f.v, cv, arm_v * 0.35))
        light += cross * strength * twinkle * (1.0 - cu)
        del index
    return light


def dissolve(f: Field, start: float, seed: int) -> np.ndarray:
    """1 before ``start`` along ``u``; past it the texture breaks into wisps that thin out to nothing at u = 1."""
    progress = np.clip((f.u - start) / (1.0 - start), 0.0, 1.0)
    noise = fbm(f.u, f.v, 10, 5, seed)
    threshold = progress * 1.1 - 0.05
    return smooth(threshold - 0.08, threshold + 0.12, noise)


def appear(f: Field, width: float = 0.03) -> np.ndarray:
    """A soft start at u = 0, so the trail grows out of the blade instead of starting with a hard line."""
    return smooth(0.0, width, f.u)


def glowing(brightness: np.ndarray) -> np.ndarray:
    """A glowing texture: white scaled by brightness, alpha equal to it."""
    value = np.clip(brightness, 0.0, 1.0)
    return np.stack([value, value, value, value], axis=-1)


def soft(coverage: np.ndarray) -> np.ndarray:
    """A soft texture: white, alpha the coverage."""
    alpha = np.clip(coverage, 0.0, 1.0)
    ones = np.ones_like(alpha)
    return np.stack([ones, ones, ones, alpha], axis=-1)


# ---------------------------------------------------------------------------------------------------------------
# Swing trails: u = age (0 at the blade), v = along the blade line (0 inner end .. 1 past the outer end)
# ---------------------------------------------------------------------------------------------------------------

TIP_V = 0.8
"""Where the blade's outer end (its tip) lies across a tip trail; past it is the glow beyond the tip."""


def slash_core(f: Field) -> np.ndarray:
    """The inner part of a cut: a crisp line along the tip's path thinning with age, a faint fill inside it."""
    width = 0.022 * (1.0 - 0.6 * f.u) + 0.004
    line = gauss(f.v, TIP_V, width) + 0.45 * gauss(f.v, TIP_V - 0.02, width * 3.5)
    fill = 0.22 * smooth(0.15, TIP_V, f.v) * smooth(TIP_V + 0.05, TIP_V - 0.02, f.v)
    fade = (1.0 - f.u) ** 2.2
    flicker = streaks(f.v, 40, 11 + int(f.phase * 97), 0.3)
    return glowing((line + fill) * fade * appear(f) * flicker + sparkles(f, 18, 13, TIP_V - 0.12, TIP_V + 0.04, 0.7))


def slash_glow(f: Field) -> np.ndarray:
    """The outer part of a cut: a broad glow on both sides of the tip's path, dissolving into wisps."""
    body = gauss(f.v, TIP_V, 0.13) + 0.4 * smooth(0.1, TIP_V, f.v) * smooth(TIP_V + 0.1, TIP_V, f.v)
    fade = (1.0 - f.u) ** 1.3
    return glowing(body * fade * appear(f, 0.05) * dissolve(f, 0.35, 23) * streaks(f.v, 24, 29, 0.35))


def slash_wide(f: Field) -> np.ndarray:
    """A heavy blade's trail: a wide, dense band of light with pressure ripples running along it."""
    body = gauss(f.v, TIP_V - 0.04, 0.2) + 0.55 * smooth(0.05, 0.6, f.v) * smooth(0.95, TIP_V, f.v)
    ripples = 0.85 + 0.15 * np.cos((f.v * 9.0 - f.u * 3.0) * math.pi)
    fade = (1.0 - f.u) ** 1.1
    return glowing(0.8 * body * ripples * fade * appear(f, 0.06) * dissolve(f, 0.5, 31))


def slash_magic(f: Field) -> np.ndarray:
    """A magic trail: wavering streaks of energy with sparkles caught in them."""
    turn = f.phase * 2.0 * math.pi
    wave = gauss(f.v, TIP_V - 0.06 + 0.05 * np.sin(f.u * 14.0 + f.v * 6.0 - turn), 0.06)
    wave += 0.6 * gauss(f.v, TIP_V - 0.25 + 0.06 * np.sin(f.u * 9.0 + 1.3 - turn), 0.05)
    fade = (1.0 - f.u) ** 1.6
    sparkle = sparkles(f, 60, 41, 0.45, 0.9, 0.8)
    return glowing((0.75 * wave + sparkle) * fade * appear(f) * dissolve(f, 0.4, 43))


def slash_dark(f: Field) -> np.ndarray:
    """A dark, smoky band behind a cut (blended over the world, tinted dark): the shadow of an eclipse."""
    body = gauss(f.v, TIP_V - 0.1, 0.2) * (0.55 + 0.45 * fbm(f.u, f.v, 6, 4, 53))
    fade = (1.0 - f.u) ** 1.2
    return soft(0.85 * body * fade * appear(f, 0.08) * dissolve(f, 0.3, 59))


def edge_core(f: Field) -> np.ndarray:
    """The inner part of a broad edge's cut (an axe's bit, a fist): a bright band right behind the edge,
    even along it with soft ends."""
    along = smooth(0.0, 0.2, f.v) * smooth(1.0, 0.8, f.v)
    behind = np.exp(-f.u / 0.09) + 0.25 * np.exp(-f.u / 0.35)
    return glowing(along * behind * appear(f, 0.02) * streaks(f.v, 16, 61 + int(f.phase * 89), 0.25)
                   + sparkles(f, 12, 63, 0.15, 0.85, 0.6, 0.3))


def edge_glow(f: Field) -> np.ndarray:
    """The outer part of a broad edge's cut: a soft glow over the whole swept band, dissolving with age."""
    along = smooth(0.0, 0.3, f.v) * smooth(1.0, 0.7, f.v)
    fade = (1.0 - f.u) ** 1.4
    return glowing(0.75 * along * fade * appear(f, 0.05) * dissolve(f, 0.35, 67) * streaks(f.v, 10, 71, 0.3))


def air_wave(f: Field) -> np.ndarray:
    """Air pushed aside by a heavy or fast blade (blended, pale): soft ripples spreading away from the cut."""
    ripples = 0.5 + 0.5 * np.cos((f.v * 4.5 - f.u * 1.5) * 2.0 * math.pi)
    envelope = smooth(0.0, 0.25, f.v) * smooth(1.0, 0.55, f.v)
    fade = (1.0 - f.u) ** 1.5
    wobble = 0.75 + 0.25 * fbm(f.u, f.v, 8, 3, 73)
    return soft(0.55 * ripples * envelope * fade * wobble * appear(f, 0.1))


# ---------------------------------------------------------------------------------------------------------------
# Impacts
# ---------------------------------------------------------------------------------------------------------------

def wave_ring(f: Field) -> np.ndarray:
    """A shock ring (u around it, wrapping; v from its inside to its outside): a crisp bright front with a soft
    wake inside it."""
    front = gauss(f.v, 0.82, 0.035)
    wake = 0.45 * smooth(0.1, 0.8, f.v) * smooth(0.9, 0.8, f.v)
    variation = 0.75 + 0.25 * fbm((f.u + f.phase) % 1.0, f.v, 16, 2, 79, wrap_u=True)
    return glowing((front + wake) * variation)


def chakram_ring(f: Field) -> np.ndarray:
    """The glow around a spinning chakram (u around it, wrapping; v across the rim): three bright arcs chasing each
    other, so the spin shows."""
    across = gauss(f.v, 0.5, 0.16)
    arcs = 0.35 + 0.65 * (0.5 + 0.5 * np.cos(f.u * 3.0 * 2.0 * math.pi)) ** 3
    return glowing(across * arcs)


def energy_cut(f: Field) -> np.ndarray:
    """A cut of light (u along it, v across): a thin line, widest in the middle and tapering to points, in a glow."""
    taper = np.sqrt(np.clip(1.0 - (2.0 * f.u - 1.0) ** 2, 0.0, 1.0))
    pulse = 1.0 + 0.25 * math.sin(f.phase * 2.0 * math.pi)
    line = gauss(f.v, 0.5, 0.05 * taper * pulse + 1e-3) + 0.4 * gauss(f.v, 0.5, 0.16 * taper + 1e-3)
    return glowing(line * taper + sparkles(f, 10, 87, 0.3, 0.7, 0.7) * taper)


def ground_crack(f: Field) -> np.ndarray:
    """Cracks of energy running out over the ground from a blow (a flat square, the blow at its centre)."""
    x = f.u * 2.0 - 1.0
    y = f.v * 2.0 - 1.0
    radius = np.hypot(x, y)
    angle = np.arctan2(y, x)
    random = np.random.default_rng(83)
    brightness = np.zeros_like(x)
    for index in range(7):
        base = index / 7.0 * 2.0 * math.pi + random.random() * 0.5
        # Each crack zigzags outwards: its angle wanders with the distance.
        wander = 0.0
        points = []
        for step in range(8):
            wander += (random.random() - 0.5) * 0.45
            points.append((base + wander, (step + 1) / 8.0 * (0.75 + 0.2 * random.random())))
        for (a0, r0), (a1, r1) in zip([(base, 0.0)] + points, points):
            ax, ay = math.cos(a0) * r0, math.sin(a0) * r0
            bx, by = math.cos(a1) * r1, math.sin(a1) * r1
            dx, dy = bx - ax, by - ay
            t = np.clip(((x - ax) * dx + (y - ay) * dy) / max(dx * dx + dy * dy, 1e-9), 0.0, 1.0)
            distance = np.hypot(x - (ax + t * dx), y - (ay + t * dy))
            width = 0.012 * (1.0 - r1) + 0.004
            brightness = np.maximum(brightness, gauss(distance, 0.0, width) + 0.35 * gauss(distance, 0.0, width * 4))
    del angle
    return glowing(brightness * smooth(1.0, 0.7, radius) + 0.4 * gauss(radius, 0.0, 0.12))


def impact_star(f: Field) -> np.ndarray:
    """Steel striking steel: a starburst of sharp rays around a hot centre."""
    x = f.u * 2.0 - 1.0
    y = f.v * 2.0 - 1.0
    radius = np.hypot(x, y)
    angle = np.arctan2(y, x)
    random = np.random.default_rng(89)
    rays = np.zeros_like(x)
    for _ in range(9):
        direction = random.random() * 2.0 * math.pi
        length = 0.55 + 0.4 * random.random()
        spread = np.abs(np.angle(np.exp(1j * (angle - direction))))
        rays = np.maximum(rays, gauss(spread, 0.0, 0.09 * (1.0 - radius / length).clip(0.1, 1.0))
                          * smooth(length, 0.0, radius))
    return glowing(rays + gauss(radius, 0.0, 0.14) + 0.12 * gauss(radius, 0.0, 0.35))


# ---------------------------------------------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------------------------------------------

@dataclass(frozen=True)
class Texture:
    """One texture: its name, size (of one frame), how it is drawn and how many animation frames it has (must
    match ``SlashTextures`` in the game)."""

    name: str
    width: int
    height: int
    draw: Callable[[Field], np.ndarray]
    frames: int = 1


TEXTURES: list[Texture] = [
    Texture("slash_core", 64, 32, slash_core, 4),
    Texture("slash_glow", 64, 32, slash_glow),
    Texture("slash_wide", 64, 32, slash_wide),
    Texture("slash_magic", 64, 32, slash_magic, 4),
    Texture("slash_dark", 64, 32, slash_dark),
    Texture("edge_core", 64, 32, edge_core, 4),
    Texture("edge_glow", 64, 32, edge_glow),
    Texture("air_wave", 64, 32, air_wave),
    Texture("wave_ring", 64, 16, wave_ring, 4),
    Texture("chakram_ring", 64, 16, chakram_ring),
    Texture("energy_cut", 32, 16, energy_cut, 4),
    Texture("ground_crack", 64, 64, ground_crack),
    Texture("impact_star", 48, 48, impact_star),
]


def pixelize(value: np.ndarray) -> np.ndarray:
    """Cuts a 0..1 brightness (or coverage) into ``LEVELS`` flat steps, dithered in a fixed pattern where two
    steps meet: the pixel-art look of the game's own textures."""
    h, w = value.shape
    threshold = np.tile(BAYER, (h // 4 + 1, w // 4 + 1))[:h, :w]
    lifted = np.clip(value, 0.0, 1.0) ** 0.75
    stepped = np.floor(lifted * LEVELS + (threshold - 0.5) * DITHER + 0.5) / LEVELS
    stepped = np.where(lifted < FLOOR, 0.0, np.maximum(stepped, 1.0 / LEVELS))
    return np.clip(stepped, 0.0, 1.0)


def render(texture: Texture) -> list[list[tuple[int, int, int, int]]]:
    """Draw a texture's frames supersampled, average each down to pixels and cut them into pixel-art steps;
    the frames are stacked one under another."""
    h, w = texture.height, texture.width
    rows: list[list[tuple[int, int, int, int]]] = []
    for frame in range(texture.frames):
        image = texture.draw(field(w, h, frame / texture.frames))
        blocks = image.reshape(h, SUPERSAMPLE, w, SUPERSAMPLE, 4)
        alpha = pixelize(blocks[..., 3].mean(axis=(1, 3)))
        colour = (blocks[..., :3] * blocks[..., 3:4]).sum(axis=(1, 3)) / np.maximum(
            blocks[..., 3:4].sum(axis=(1, 3)), 1e-6)
        if np.allclose(colour, colour.max(axis=-1, keepdims=True)):
            # A glowing texture is grey: its brightness steps with its alpha.
            glowing_texture = np.allclose(image[..., 0], image[..., 3])
            if glowing_texture:
                colour = np.repeat(alpha[..., None], 3, axis=-1)
        out = np.clip(np.round(np.concatenate([colour, alpha[..., None]], axis=-1) * 255.0), 0, 255).astype(int)
        rows.extend([tuple(int(value) for value in out[row, column]) for column in range(w)] for row in range(h))
    return rows


def contact_sheet(drawn: dict[str, list[list[tuple[int, int, int, int]]]], path: Path) -> None:
    """A sheet of every texture over a dark background, each labelled, for review (needs Pillow)."""
    from PIL import Image, ImageDraw

    rows = [(name, np.array(pixels, dtype=float)) for name, pixels in drawn.items()]
    width = max(pixels.shape[1] for _, pixels in rows) * 2 + 20
    height = sum(pixels.shape[0] * 2 + 24 for _, pixels in rows)
    sheet = Image.new("RGB", (width, height), (18, 20, 34))
    draw = ImageDraw.Draw(sheet)
    top = 0
    for name, pixels in rows:
        alpha = pixels[..., 3:4] / 255.0
        background = np.array([18.0, 20.0, 34.0])
        tile = (pixels[..., :3] * alpha + background * (1.0 - alpha)).clip(0, 255).astype(np.uint8)
        image = Image.fromarray(tile, "RGB").resize((tile.shape[1] * 2, tile.shape[0] * 2), Image.NEAREST)
        draw.text((10, top + 4), name, fill=(230, 230, 240))
        sheet.paste(image, (10, top + 20))
        top += tile.shape[0] * 2 + 24
    path.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(path)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    parser = argparse.ArgumentParser(description="Generate the swing and impact effect textures.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES)
    parser.add_argument("--sheet", type=Path, help="also write a contact sheet of every texture here")
    args = parser.parse_args(argv)
    folder = args.resources / "assets" / MOD_ID / "textures" / "effect"
    drawn: dict[str, list[list[tuple[int, int, int, int]]]] = {}
    try:
        folder.mkdir(parents=True, exist_ok=True)
        for texture in TEXTURES:
            pixels = render(texture)
            drawn[texture.name] = pixels
            (folder / f"{texture.name}.png").write_bytes(encode_png(pixels))
        if args.sheet:
            contact_sheet(drawn, args.sheet)
    except OSError as error:
        print(f"error: {error}", file=sys.stderr)
        return 1
    print(f"wrote {len(drawn)} textures")
    return 0


if __name__ == "__main__":
    sys.exit(main())
