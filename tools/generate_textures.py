#!/usr/bin/env python3
"""Generate the 2D textures (bubbles, soap blob, particle, effect icon, puddle) of the Bubble Gun mod.

The texture of the 3D pistol and grenade is painted by tools/generate_toy_models.py together with their models,
because its layout follows the cubes of the models.

Uses only the standard library (a minimal PNG encoder), so no Pillow is needed.

Usage:
    python3 tools/generate_textures.py [--out DIR]

``DIR`` is the ``textures`` root of the mod assets; files are written into its
``item``, ``particle``, ``mob_effect`` and ``block`` subdirectories.
"""

from __future__ import annotations

import argparse
import math
import random
import struct
import sys
import zlib
from pathlib import Path

RGB = tuple[int, int, int]
RGBA = tuple[int, int, int, int]
Pixels = list[list[RGBA]]

DEFAULT_OUT_DIR = Path("src/main/resources/assets/bubblegun/textures")
SIZE = 16
# Bubbles and blobs fly close to the camera, so they get twice the detail.
BUBBLE_TEXTURE_SIZE = 32
EFFECT_ICON_SIZE = 18

TRANSPARENT: RGBA = (0, 0, 0, 0)
WHITE: RGBA = (252, 253, 255, 255)
OUTLINE: RGBA = (28, 30, 42, 255)

LIQUID_LIGHT: RGBA = (156, 222, 255, 255)
LIQUID_DARK: RGBA = (44, 124, 200, 255)

SOAP_FILL: RGB = (220, 245, 255)
# Rainbow-film tints of every soap bubble, going around the ring.
SOAP_TINTS: tuple[RGB, ...] = (
    (255, 170, 220),
    (160, 235, 255),
    (190, 255, 190),
    (255, 240, 170),
)
# Direction (screen angle, y grows downwards) the light comes from: the upper left.
LIGHT_ANGLE = math.radians(225)
GLARE_STRENGTH = 0.55


class Canvas:
    """A square RGBA drawing surface (16x16 unless told otherwise) with bounds-checked pixel access."""

    def __init__(self, size: int = SIZE) -> None:
        if size <= 0:
            raise ValueError(f"canvas size must be positive, got {size}")
        self.size = size
        self.pixels: Pixels = [[TRANSPARENT for _ in range(size)] for _ in range(size)]

    def set(self, x: int, y: int, color: RGBA) -> None:
        """Set one pixel.

        Raises:
            ValueError: if the pixel lies outside the canvas.
        """
        if not (0 <= x < self.size and 0 <= y < self.size):
            raise ValueError(f"pixel ({x}, {y}) is outside the {self.size}x{self.size} canvas")
        self.pixels[y][x] = color

    def rect(self, x0: int, y0: int, x1: int, y1: int, color: RGBA) -> None:
        """Fill the rectangle with both corners inclusive."""
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.set(x, y, color)

    def is_opaque(self, x: int, y: int) -> bool:
        """Return True if the pixel is inside the canvas and not fully transparent."""
        return 0 <= x < self.size and 0 <= y < self.size and self.pixels[y][x][3] > 0

    def add_outline(self, color: RGBA) -> None:
        """Surround everything drawn so far with a one pixel outline."""
        neighbours = ((1, 0), (-1, 0), (0, 1), (0, -1))
        border = [
            (x, y)
            for y in range(self.size)
            for x in range(self.size)
            if not self.is_opaque(x, y) and any(self.is_opaque(x + dx, y + dy) for dx, dy in neighbours)
        ]
        for x, y in border:
            self.set(x, y, color)

    def draw_soap_bubble(self, cx: float, cy: float, radius: float, ring_width: float,
                         ring_alpha: int, fill_alpha: int) -> None:
        """Draw a soap bubble centred on (cx, cy), measured from the canvas corner in pixels."""
        for y in range(self.size):
            for x in range(self.size):
                color = soap_pixel(x + 0.5 - cx, y + 0.5 - cy, radius, ring_width, ring_alpha, fill_alpha)
                if color[3] > 0:
                    self.set(x, y, color)


def soap_pixel(dx: float, dy: float, radius: float, ring_width: float,
               ring_alpha: int, fill_alpha: int) -> RGBA:
    """Colour of a soap bubble at offset (dx, dy) from its centre; transparent outside of it."""
    distance = math.hypot(dx, dy)
    if distance > radius:
        return TRANSPARENT
    if distance < radius - ring_width:
        return (*SOAP_FILL, fill_alpha)

    angle = math.atan2(dy, dx)
    # Blend smoothly between neighbouring tints so the film shimmers instead of having hard sectors.
    position = (angle + math.pi) / (2 * math.pi) * len(SOAP_TINTS)
    index = int(position) % len(SOAP_TINTS)
    fraction = position - int(position)
    current, following = SOAP_TINTS[index], SOAP_TINTS[(index + 1) % len(SOAP_TINTS)]
    tint = tuple(round(a + (b - a) * fraction) for a, b in zip(current, following))
    # The film is paler where the light hits it.
    glare = GLARE_STRENGTH * max(0.0, math.cos(angle - LIGHT_ANGLE))
    red, green, blue = (round(channel + (255 - channel) * glare) for channel in tint)
    return (red, green, blue, ring_alpha)


def lerp_color(start: RGBA, end: RGBA, fraction: float) -> RGBA:
    """Linear blend of two colours; ``fraction`` is clamped to 0..1."""
    t = min(1.0, max(0.0, fraction))
    red, green, blue, alpha = (round(a + (b - a) * t) for a, b in zip(start, end))
    return (red, green, blue, alpha)


def build_soaked_icon() -> Pixels:
    """Build the 18x18 status effect icon: a drop of soapy water with a small bubble."""
    canvas = Canvas(EFFECT_ICON_SIZE)
    bulb_x, bulb_y, bulb_radius = 8.5, 11.5, 5.5
    tip_y, tip_slope = 2.5, 0.62
    bottom_y = bulb_y + bulb_radius

    for y in range(EFFECT_ICON_SIZE):
        for x in range(EFFECT_ICON_SIZE):
            px, py = x + 0.5, y + 0.5
            in_bulb = math.hypot(px - bulb_x, py - bulb_y) <= bulb_radius
            in_tip = tip_y <= py <= bulb_y and abs(px - bulb_x) <= (py - tip_y) * tip_slope
            if in_bulb or in_tip:
                canvas.set(x, y, lerp_color(LIQUID_LIGHT, LIQUID_DARK, (py - tip_y) / (bottom_y - tip_y)))

    for x, y in ((6, 11), (6, 12), (7, 10)):
        canvas.set(x, y, WHITE)
    canvas.add_outline(OUTLINE)

    # The bubble is drawn after the outline: it is translucent and has no dark edge.
    canvas.draw_soap_bubble(cx=14.0, cy=4.5, radius=3.0, ring_width=1.2, ring_alpha=255, fill_alpha=140)
    return canvas.pixels


# Cartoon bubbles: a dark outline, a thick shimmering rim in the toy palette and a big glint.
TOY_BUBBLE_OUTLINE: RGBA = (22, 92, 112, 215)
TOY_BUBBLE_INSIDE: RGBA = (228, 250, 255, 48)
TOY_RIM_TINTS: tuple[RGB, ...] = (
    (96, 222, 196),
    (120, 200, 255),
    (255, 112, 182),
    (255, 212, 64),
)
TOY_RIM_ALPHA = 235
GLINT: RGBA = (255, 255, 255, 235)
SOFT_GLINT: RGBA = (255, 255, 255, 150)

# Soap goo of the flying blobs.
GOO_LIGHT: RGBA = (205, 255, 240, 255)
GOO_DARK: RGBA = (40, 150, 140, 255)
GOO_OUTLINE: RGBA = (20, 84, 90, 255)


def toy_rim_tint(angle: float) -> RGB:
    """Colour of a cartoon bubble rim at ``angle`` (radians): a smooth loop through the toy palette."""
    position = (angle + math.pi) / (2 * math.pi) * len(TOY_RIM_TINTS)
    index = int(position) % len(TOY_RIM_TINTS)
    fraction = position - int(position)
    current, following = TOY_RIM_TINTS[index], TOY_RIM_TINTS[(index + 1) % len(TOY_RIM_TINTS)]
    red, green, blue = (round(a + (b - a) * fraction) for a, b in zip(current, following))
    return (red, green, blue)


def draw_toy_bubble(canvas: Canvas, radius: float, outline: float, rim: float) -> None:
    """Draw a cartoon bubble filling the canvas: outline, toy-coloured rim, see-through inside, glints.

    Raises:
        ValueError: if the bubble does not fit or the rim leaves no inside.
    """
    centre = canvas.size / 2
    if radius > centre or outline + rim >= radius:
        raise ValueError(f"bubble radius {radius} with outline {outline} and rim {rim} does not fit")
    for y in range(canvas.size):
        for x in range(canvas.size):
            dx, dy = x + 0.5 - centre, y + 0.5 - centre
            distance = math.hypot(dx, dy)
            if distance > radius:
                continue
            if distance > radius - outline:
                canvas.set(x, y, TOY_BUBBLE_OUTLINE)
                continue
            if distance > radius - outline - rim:
                canvas.set(x, y, (*toy_rim_tint(math.atan2(dy, dx)), TOY_RIM_ALPHA))
                continue
            canvas.set(x, y, TOY_BUBBLE_INSIDE)
            # A crescent glint in the upper left of the inside, and a soft dot lower right.
            angle = math.degrees(math.atan2(dy, dx))
            inner = radius - outline - rim
            if -165 <= angle <= -105 and inner * 0.55 <= distance <= inner * 0.85:
                canvas.set(x, y, GLINT)
            elif 20 <= angle <= 55 and inner * 0.6 <= distance <= inner * 0.78:
                canvas.set(x, y, SOFT_GLINT)


def build_bubble() -> Pixels:
    """Build the flying bubble (32x32, also used for the big bubble): a cartoon bubble with a thick rim."""
    canvas = Canvas(BUBBLE_TEXTURE_SIZE)
    draw_toy_bubble(canvas, radius=15.5, outline=1.6, rim=3.0)
    return canvas.pixels


def build_soap_particle() -> Pixels:
    """Build the particle sprite: the same cartoon bubble, small."""
    canvas = Canvas()
    draw_toy_bubble(canvas, radius=7.8, outline=1.0, rim=1.6)
    return canvas.pixels


def build_soap_blob() -> Pixels:
    """Build the flying soap blob (32x32): a drop of mint soap goo with a glint and tiny bubbles inside."""
    canvas = Canvas(BUBBLE_TEXTURE_SIZE)
    centre_x, centre_y, radius = 16.0, 19.5, 9.5
    tip_y = 4.0
    for y in range(canvas.size):
        for x in range(canvas.size):
            px, py = x + 0.5, y + 0.5
            in_ball = math.hypot(px - centre_x, py - centre_y) <= radius
            # The drop narrows into a point at the top.
            in_tip = tip_y <= py <= centre_y and abs(px - centre_x) <= (py - tip_y) * radius / (centre_y - tip_y)
            if not (in_ball or in_tip):
                continue
            # Lit from the upper left.
            shade = ((px - centre_x) + (py - centre_y)) / (2 * radius) * 0.5 + 0.5
            canvas.set(x, y, lerp_color(GOO_LIGHT, GOO_DARK, shade))
    canvas.add_outline(GOO_OUTLINE)
    for x, y in ((11, 14), (11, 15), (12, 13), (13, 13), (12, 14)):
        canvas.set(x, y, WHITE)
    for cx, cy, r in ((19.5, 22.5, 2.2), (15.0, 24.5, 1.4)):
        for y in range(canvas.size):
            for x in range(canvas.size):
                if abs(math.hypot(x + 0.5 - cx, y + 0.5 - cy) - r) <= 0.5:
                    canvas.set(x, y, lerp_color(GOO_LIGHT, WHITE, 0.5))
    return canvas.pixels


# Soap puddles look like spilled liquid, not like a carpet: a noise mask leaves holes and ragged blobs,
# the liquid has a bright rim where it ends, and there are several variants. Full variants cover most of
# a block; thin ones, used at the edges of a puddle, are scattered droplets. The noise repeats exactly
# every tile, so neighbouring blocks of the same variant join without a seam.
PUDDLE_TEXTURE_SIZE = 32
PUDDLE_VARIANTS = 3
PUDDLE_FULL_THRESHOLD = 0.33
PUDDLE_THIN_THRESHOLD = 0.60
PUDDLE_RIM_WIDTH = 0.06
PUDDLE_SOAP_BLUE: RGB = (120, 210, 250)
PUDDLE_TINT_SHARE = 0.7
PUDDLE_MIN_ALPHA = 130
PUDDLE_DEPTH_ALPHA = 60
PUDDLE_RIM: RGBA = (240, 252, 255, 215)
PUDDLE_GLINT_LEVEL = 0.9
# Coarse and fine noise lattice cells per tile, and their weights.
NOISE_OCTAVES: tuple[tuple[int, float], ...] = ((4, 0.65), (8, 0.35))


class PeriodicNoise:
    """Smooth value noise that repeats every tile: a random lattice, interpolated with smoothstep, wrapping around."""

    def __init__(self, rng: random.Random, cells: int) -> None:
        if cells <= 0:
            raise ValueError(f"noise needs at least one cell, got {cells}")
        self.cells = cells
        self.lattice = [[rng.random() for _ in range(cells)] for _ in range(cells)]

    def sample(self, u: float, v: float) -> float:
        """Value in 0..1 at (u, v), where 0..1 spans one tile on each axis."""
        x, y = u * self.cells, v * self.cells
        x0, y0 = math.floor(x), math.floor(y)
        fx, fy = smoothstep(x - x0), smoothstep(y - y0)
        x0, y0 = x0 % self.cells, y0 % self.cells
        x1, y1 = (x0 + 1) % self.cells, (y0 + 1) % self.cells
        top = self.lattice[y0][x0] + (self.lattice[y0][x1] - self.lattice[y0][x0]) * fx
        bottom = self.lattice[y1][x0] + (self.lattice[y1][x1] - self.lattice[y1][x0]) * fx
        return top + (bottom - top) * fy


def smoothstep(t: float) -> float:
    """Smooth 0..1 easing used to interpolate the noise lattice."""
    return t * t * (3 - 2 * t)


def fractal_noise(octaves: list[tuple[PeriodicNoise, float]], u: float, v: float) -> float:
    """Weighted sum of noise octaves; weights add up to 1, so the result stays in 0..1."""
    return sum(noise.sample(u, v) * weight for noise, weight in octaves)


def build_puddle(seed: int, thin: bool) -> Pixels:
    """Build one variant of the soap puddle: ragged spilled blobs of rainbow-tinted soap with a bright rim and glints.

    Args:
        seed: picks the shape and colours of this variant.
        thin: scattered droplets (for the edge of a puddle) instead of a mostly covered block.
    """
    rng = random.Random(seed)
    shape = [(PeriodicNoise(rng, cells), weight) for cells, weight in NOISE_OCTAVES]
    colour = [(PeriodicNoise(rng, cells), weight) for cells, weight in NOISE_OCTAVES]
    threshold = PUDDLE_THIN_THRESHOLD if thin else PUDDLE_FULL_THRESHOLD
    canvas = Canvas(PUDDLE_TEXTURE_SIZE)
    size = canvas.size

    for y in range(size):
        for x in range(size):
            u, v = (x + 0.5) / size, (y + 0.5) / size
            level = fractal_noise(shape, u, v)
            if level < threshold:
                continue
            if level < threshold + PUDDLE_RIM_WIDTH:
                canvas.set(x, y, PUDDLE_RIM)
                continue
            tint = film_tint(fractal_noise(colour, u, v) * 2.0)
            red, green, blue = (round(t + (b - t) * (1 - PUDDLE_TINT_SHARE)) for t, b in zip(tint, PUDDLE_SOAP_BLUE))
            depth = min(1.0, (level - threshold) / (1.0 - threshold))
            alpha = round(PUDDLE_MIN_ALPHA + PUDDLE_DEPTH_ALPHA * depth)
            canvas.set(x, y, WHITE if level > PUDDLE_GLINT_LEVEL else (red, green, blue, alpha))
    return canvas.pixels


def film_tint(phase: float) -> RGB:
    """Rainbow soap-film colour at ``phase`` (any real number; one full cycle per 1.0), as on the bubble rims."""
    position = (phase % 1.0) * len(SOAP_TINTS)
    index = int(position) % len(SOAP_TINTS)
    fraction = position - int(position)
    current, following = SOAP_TINTS[index], SOAP_TINTS[(index + 1) % len(SOAP_TINTS)]
    red, green, blue = (round(a + (b - a) * fraction) for a, b in zip(current, following))
    return (red, green, blue)


def _chunk(tag: bytes, data: bytes) -> bytes:
    """Encode a single PNG chunk (length, tag, data, CRC)."""
    return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)


def encode_png(pixels: Pixels) -> bytes:
    """Encode an RGBA pixel grid as PNG bytes.

    Raises:
        ValueError: if the grid is empty or not rectangular.
    """
    if not pixels or not pixels[0]:
        raise ValueError("pixel grid must not be empty")
    height, width = len(pixels), len(pixels[0])
    if any(len(row) != width for row in pixels):
        raise ValueError("pixel grid must be rectangular")

    # Each scanline is prefixed with filter type 0 (None).
    raw = b"".join(b"\x00" + bytes(channel for pixel in row for channel in pixel) for row in pixels)
    header = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)  # 8-bit RGBA
    return b"\x89PNG\r\n\x1a\n" + _chunk(b"IHDR", header) + _chunk(b"IDAT", zlib.compress(raw, 9)) + _chunk(b"IEND", b"")


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate Bubble Gun textures.")
    parser.add_argument(
        "--out",
        type=Path,
        default=DEFAULT_OUT_DIR,
        help="textures root directory (default: %(default)s)",
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    out_dir: Path = args.out

    try:
        textures = {
            Path("item") / "bubble_shot.png": build_bubble(),
            Path("item") / "soap_blob.png": build_soap_blob(),
            Path("particle") / "soap_bubble.png": build_soap_particle(),
            Path("mob_effect") / "soaked.png": build_soaked_icon(),
            **{
                Path("block") / f"soap_puddle_{'thin_' if thin else ''}{variant}.png": build_puddle(variant * 7 + 1, thin)
                for variant in range(PUDDLE_VARIANTS)
                for thin in (False, True)
            },
        }
        for relative, pixels in textures.items():
            target = out_dir / relative
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(encode_png(pixels))
            print(f"wrote {target}")
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
