#!/usr/bin/env python3
"""Generate the 16x16 textures (items and particle) of the Bubble Gun mod.

Uses only the standard library (a minimal PNG encoder), so no Pillow is needed.

Usage:
    python3 tools/generate_textures.py [--out DIR]

``DIR`` is the ``textures`` root of the mod assets; files are written into its
``item`` and ``particle`` subdirectories.
"""

from __future__ import annotations

import argparse
import math
import struct
import sys
import zlib
from pathlib import Path

RGB = tuple[int, int, int]
RGBA = tuple[int, int, int, int]
Pixels = list[list[RGBA]]

DEFAULT_OUT_DIR = Path("src/main/resources/assets/bubblegun/textures")
SIZE = 16

TRANSPARENT: RGBA = (0, 0, 0, 0)
WHITE: RGBA = (252, 253, 255, 255)
OUTLINE: RGBA = (28, 30, 42, 255)

STEEL_LIGHT: RGBA = (214, 221, 232, 255)
STEEL: RGBA = (158, 166, 182, 255)
STEEL_DARK: RGBA = (104, 112, 130, 255)
BRASS: RGBA = (238, 190, 84, 255)
BRASS_DARK: RGBA = (172, 124, 42, 255)
GLASS: RGBA = (214, 238, 252, 255)
LIQUID_LIGHT: RGBA = (156, 222, 255, 255)
LIQUID: RGBA = (84, 182, 240, 255)
LIQUID_DARK: RGBA = (44, 124, 200, 255)
GRIP_LIGHT: RGBA = (186, 120, 62, 255)
GRIP: RGBA = (140, 84, 40, 255)
GRIP_DARK: RGBA = (92, 54, 24, 255)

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
    """A 16x16 RGBA drawing surface with bounds-checked pixel access."""

    def __init__(self) -> None:
        self.pixels: Pixels = [[TRANSPARENT for _ in range(SIZE)] for _ in range(SIZE)]

    def set(self, x: int, y: int, color: RGBA) -> None:
        """Set one pixel.

        Raises:
            ValueError: if the pixel lies outside the canvas.
        """
        if not (0 <= x < SIZE and 0 <= y < SIZE):
            raise ValueError(f"pixel ({x}, {y}) is outside the {SIZE}x{SIZE} canvas")
        self.pixels[y][x] = color

    def rect(self, x0: int, y0: int, x1: int, y1: int, color: RGBA) -> None:
        """Fill the rectangle with both corners inclusive."""
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.set(x, y, color)

    def is_opaque(self, x: int, y: int) -> bool:
        """Return True if the pixel is inside the canvas and not fully transparent."""
        return 0 <= x < SIZE and 0 <= y < SIZE and self.pixels[y][x][3] > 0

    def add_outline(self, color: RGBA) -> None:
        """Surround everything drawn so far with a one pixel outline."""
        neighbours = ((1, 0), (-1, 0), (0, 1), (0, -1))
        border = [
            (x, y)
            for y in range(SIZE)
            for x in range(SIZE)
            if not self.is_opaque(x, y) and any(self.is_opaque(x + dx, y + dy) for dx, dy in neighbours)
        ]
        for x, y in border:
            self.set(x, y, color)

    def draw_soap_bubble(self, cx: float, cy: float, radius: float, ring_width: float,
                         ring_alpha: int, fill_alpha: int) -> None:
        """Draw a soap bubble centred on (cx, cy), measured from the canvas corner in pixels."""
        for y in range(SIZE):
            for x in range(SIZE):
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


def build_gun() -> Pixels:
    """Build the pistol: steel body, glass tank with soap liquid and a bubble at the muzzle."""
    canvas = Canvas()

    # Grip with a brass rivet.
    canvas.rect(2, 9, 4, 13, GRIP)
    canvas.rect(2, 9, 2, 12, GRIP_LIGHT)
    canvas.rect(4, 9, 4, 13, GRIP_DARK)
    canvas.rect(2, 13, 4, 13, GRIP_DARK)
    canvas.set(3, 11, BRASS_DARK)

    # Trigger guard and trigger.
    for x, y in ((5, 9), (5, 10), (6, 10), (7, 10), (7, 9)):
        canvas.set(x, y, STEEL_DARK)
    canvas.set(6, 9, BRASS)

    # Body with a lit top edge, a brass collar, a rear sight and the nozzle.
    canvas.rect(1, 6, 9, 6, STEEL_LIGHT)
    canvas.rect(1, 7, 9, 7, STEEL)
    canvas.rect(1, 8, 9, 8, STEEL_DARK)
    canvas.rect(2, 6, 3, 6, WHITE)
    canvas.rect(7, 6, 8, 7, BRASS)
    canvas.rect(7, 8, 8, 8, BRASS_DARK)
    canvas.set(1, 5, STEEL_DARK)
    canvas.rect(10, 6, 10, 7, STEEL)
    canvas.rect(11, 6, 11, 7, BRASS)

    # Glass tank with a brass cap, filled with soap liquid.
    canvas.rect(3, 2, 7, 2, BRASS)
    canvas.set(3, 2, BRASS_DARK)
    canvas.rect(3, 3, 7, 3, GLASS)
    canvas.set(3, 3, WHITE)
    canvas.rect(4, 4, 6, 4, LIQUID)
    canvas.set(3, 4, LIQUID_LIGHT)
    canvas.set(7, 4, LIQUID_DARK)
    canvas.rect(3, 5, 7, 5, LIQUID_DARK)
    canvas.set(3, 5, LIQUID)

    canvas.add_outline(OUTLINE)

    # The bubble is drawn after the outline: it is translucent and has no dark edge.
    canvas.draw_soap_bubble(cx=13.4, cy=6.5, radius=2.6, ring_width=1.2, ring_alpha=255, fill_alpha=130)
    canvas.set(13, 5, WHITE)
    return canvas.pixels


def build_bubble() -> Pixels:
    """Build the flying bubble: the same soap film as the burst particles, only bigger."""
    canvas = Canvas()
    canvas.draw_soap_bubble(cx=8.0, cy=8.0, radius=7.4, ring_width=1.6, ring_alpha=235, fill_alpha=60)

    for x, y in ((3, 6), (3, 5), (4, 4), (5, 3)):
        canvas.set(x, y, WHITE)
    canvas.set(6, 3, (255, 255, 255, 190))
    canvas.set(11, 11, (255, 255, 255, 170))
    canvas.set(10, 12, (255, 255, 255, 110))
    return canvas.pixels


def build_soap_particle() -> Pixels:
    """Build the particle sprite: a thin bubble with the same rainbow film."""
    canvas = Canvas()
    canvas.draw_soap_bubble(cx=8.0, cy=8.0, radius=7.0, ring_width=1.4, ring_alpha=225, fill_alpha=45)
    for x, y in ((4, 4), (5, 4), (4, 5)):
        canvas.set(x, y, WHITE)
    return canvas.pixels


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
            Path("item") / "bubble_gun.png": build_gun(),
            Path("item") / "bubble_shot.png": build_bubble(),
            Path("particle") / "soap_bubble.png": build_soap_particle(),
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
