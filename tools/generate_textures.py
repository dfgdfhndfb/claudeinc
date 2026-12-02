#!/usr/bin/env python3
"""Generate the 16x16 item textures of the Bubble Gun mod.

Uses only the standard library (a minimal PNG encoder), so no Pillow is needed.

Usage:
    python3 tools/generate_textures.py [--out DIR]
"""

from __future__ import annotations

import argparse
import struct
import sys
import zlib
from pathlib import Path

RGBA = tuple[int, int, int, int]
Pixels = list[list[RGBA]]

DEFAULT_OUT_DIR = Path("src/main/resources/assets/bubblegun/textures/item")
SIZE = 16

TRANSPARENT: RGBA = (0, 0, 0, 0)

# Palette for the pistol sprite.
GUN_PALETTE: dict[str, RGBA] = {
    ".": TRANSPARENT,
    "k": (34, 34, 40, 255),     # outline
    "l": (197, 202, 211, 255),  # light metal
    "w": (245, 248, 252, 255),  # highlight
    "g": (138, 143, 152, 255),  # shaded metal
    "b": (63, 167, 232, 255),   # blue tank
    "c": (155, 231, 255, 255),  # bubble body
    "r": (122, 74, 33, 255),    # grip
    "d": (90, 53, 21, 255),     # grip shadow
}

# 16x16 pistol facing right, with a bubble blowing out of the nozzle.
GUN_ROWS: tuple[str, ...] = (
    "................",
    "................",
    "............kkk.",
    "..kkkkkkkkkkcwck",
    ".kwwllllllkkccck",
    ".kllllbbllkkccck",
    ".kggggggggk.kkk.",
    ".kkkkkkkkkk.....",
    "..kdrrk.........",
    "..kdrrk.........",
    "..kdrrk.........",
    "..kddrk.........",
    "..kkkkk.........",
    "................",
    "................",
    "................",
)


def build_gun() -> Pixels:
    """Build the pistol sprite from :data:`GUN_ROWS`.

    Raises:
        ValueError: if a row has the wrong length or uses an unknown palette symbol.
    """
    if len(GUN_ROWS) != SIZE:
        raise ValueError(f"expected {SIZE} rows, got {len(GUN_ROWS)}")

    pixels: Pixels = []
    for y, row in enumerate(GUN_ROWS):
        if len(row) != SIZE:
            raise ValueError(f"row {y} has length {len(row)}, expected {SIZE}")
        try:
            pixels.append([GUN_PALETTE[symbol] for symbol in row])
        except KeyError as exc:
            raise ValueError(f"row {y} uses unknown palette symbol {exc}") from exc
    return pixels


def build_bubble() -> Pixels:
    """Build a translucent soap bubble: ring, faint fill and two highlights."""
    center = (SIZE - 1) / 2
    outer_radius = 6.5
    ring_width = 1.2
    ring: RGBA = (155, 231, 255, 230)
    fill: RGBA = (200, 240, 255, 70)
    highlight: RGBA = (255, 255, 255, 255)

    pixels: Pixels = []
    for y in range(SIZE):
        row: list[RGBA] = []
        for x in range(SIZE):
            distance = ((x - center) ** 2 + (y - center) ** 2) ** 0.5
            if outer_radius - ring_width <= distance <= outer_radius:
                row.append(ring)
            elif distance < outer_radius - ring_width:
                row.append(fill)
            else:
                row.append(TRANSPARENT)
        pixels.append(row)

    for x, y in ((4, 4), (5, 4), (4, 5), (10, 11)):
        pixels[y][x] = highlight
    return pixels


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
    parser = argparse.ArgumentParser(description="Generate Bubble Gun item textures.")
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT_DIR, help="output directory (default: %(default)s)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    out_dir: Path = args.out

    try:
        out_dir.mkdir(parents=True, exist_ok=True)
        textures = {"bubble_gun.png": build_gun(), "bubble_shot.png": build_bubble()}
        for name, pixels in textures.items():
            target = out_dir / name
            target.write_bytes(encode_png(pixels))
            print(f"wrote {target}")
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
