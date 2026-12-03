#!/usr/bin/env python3
"""Generate the 16x16 textures (items and particle) of the Bubble Gun mod.

Uses only the standard library (a minimal PNG encoder), so no Pillow is needed.

Usage:
    python3 tools/generate_textures.py [--out DIR]

``DIR`` is the ``textures`` root of the mod assets; files are written into its
``item``, ``particle``, ``mob_effect`` and ``block`` subdirectories.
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
EFFECT_ICON_SIZE = 18

TRANSPARENT: RGBA = (0, 0, 0, 0)
WHITE: RGBA = (252, 253, 255, 255)
OUTLINE: RGBA = (28, 30, 42, 255)

STEEL_LIGHT: RGBA = (214, 221, 232, 255)
STEEL: RGBA = (158, 166, 182, 255)
STEEL_DARK: RGBA = (104, 112, 130, 255)
BRASS: RGBA = (238, 190, 84, 255)
BRASS_DARK: RGBA = (172, 124, 42, 255)
LIQUID_LIGHT: RGBA = (156, 222, 255, 255)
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


# Layout of the 3D gun texture atlas: every material is a 4x4 patch, top-left corner in pixels.
# tools/generate_gun_models.py maps the faces of the model onto these patches.
GUN_PATCH_SIZE = 4
GUN_ATLAS_PATCHES: dict[str, tuple[int, int]] = {
    "body": (0, 0),
    "accent": (4, 0),
    "trim": (8, 0),
    "grip": (12, 0),
    "glass": (0, 4),
    "liquid": (4, 4),
    "film": (8, 4),
}

# Cartoon toy palette: (lit edge, face, shaded edge). Saturated colours with a strong dark edge,
# so the cubes read as chunky toy parts with an outline.
TOY_MINT: tuple[RGBA, RGBA, RGBA] = ((200, 255, 238, 255), (96, 222, 196, 255), (30, 128, 128, 255))
TOY_PINK: tuple[RGBA, RGBA, RGBA] = ((255, 200, 228, 255), (255, 112, 182, 255), (168, 40, 112, 255))
TOY_YELLOW: tuple[RGBA, RGBA, RGBA] = ((255, 248, 184, 255), (255, 212, 64, 255), (190, 124, 20, 255))
TOY_PURPLE: tuple[RGBA, RGBA, RGBA] = ((214, 180, 255, 255), (152, 100, 236, 255), (80, 44, 150, 255))
TOY_GLASS: tuple[RGBA, RGBA, RGBA] = ((245, 252, 255, 200), (205, 238, 255, 70), (140, 200, 235, 190))
TOY_LIQUID: tuple[RGBA, RGBA, RGBA] = ((190, 250, 255, 235), (90, 210, 250, 215), (50, 130, 220, 235))
FILM_ALPHA = 190


def draw_bevel_patch(canvas: Canvas, left: int, top: int, light: RGBA, base: RGBA, dark: RGBA) -> None:
    """Fill a gun atlas patch: lit top and left edges, shaded bottom and right edges, so cubes look bevelled."""
    last = GUN_PATCH_SIZE - 1
    for dy in range(GUN_PATCH_SIZE):
        for dx in range(GUN_PATCH_SIZE):
            if dy == 0 or dx == 0:
                color = light
            elif dy == last or dx == last:
                color = dark
            else:
                color = base
            canvas.set(left + dx, top + dy, color)


def build_gun_atlas() -> Pixels:
    """Build the texture atlas of the cartoon 3D pistol: one bevelled 4x4 patch per material."""
    canvas = Canvas()
    patches = GUN_ATLAS_PATCHES
    for material, palette in (
        ("body", TOY_MINT),
        ("accent", TOY_PINK),
        ("trim", TOY_YELLOW),
        ("grip", TOY_PURPLE),
        ("glass", TOY_GLASS),
        ("liquid", TOY_LIQUID),
    ):
        draw_bevel_patch(canvas, *patches[material], *palette)

    # The soap film stretched across the bubble ring: the same rainbow as the bubble rims.
    film_left, film_top = patches["film"]
    for dy in range(GUN_PATCH_SIZE):
        for dx in range(GUN_PATCH_SIZE):
            canvas.set(film_left + dx, film_top + dy, (*film_tint((dx + dy) / (2 * GUN_PATCH_SIZE)), FILM_ALPHA))
    canvas.set(film_left + 1, film_top + 1, WHITE)
    return canvas.pixels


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


def build_grenade() -> Pixels:
    """Build the soap grenade: a round tank of soap liquid with a belt, a pin, a lever and a bubble."""
    canvas = Canvas()
    centre_x, centre_y, radius = 8.0, 9.6, 5.4

    for y in range(SIZE):
        for x in range(SIZE):
            dx, dy = x + 0.5 - centre_x, y + 0.5 - centre_y
            if math.hypot(dx, dy) > radius:
                continue
            if abs(dy) <= 1.0:
                canvas.set(x, y, STEEL_LIGHT if dy < 0 else STEEL_DARK)
                continue
            # Light comes from the upper left: pale in that corner, dark in the opposite one.
            shade = (dx + dy) / (2 * radius) * 0.5 + 0.5
            canvas.set(x, y, lerp_color(LIQUID_LIGHT, LIQUID_DARK, shade))

    canvas.rect(6, 1, 9, 1, BRASS)
    canvas.rect(6, 2, 9, 4, STEEL)
    canvas.rect(10, 2, 12, 2, STEEL_DARK)
    canvas.rect(12, 3, 12, 6, STEEL_DARK)
    for x, y in ((2, 2), (3, 2), (4, 2), (2, 3), (4, 3), (2, 4), (3, 4), (4, 4)):
        canvas.set(x, y, BRASS)
    canvas.set(5, 3, BRASS_DARK)
    for x, y in ((5, 7), (5, 8), (6, 6)):
        canvas.set(x, y, WHITE)

    canvas.add_outline(OUTLINE)

    # The bubble is drawn after the outline: it is translucent and has no dark edge.
    canvas.draw_soap_bubble(cx=12.8, cy=12.6, radius=2.6, ring_width=1.2, ring_alpha=255, fill_alpha=130)
    canvas.set(11, 11, WHITE)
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


# Opacity of the puddle film and how much it is lightened where the ripples catch the light.
PUDDLE_ALPHA = 150
PUDDLE_SHEEN_ALPHA = 185
PUDDLE_SHEEN_STRENGTH = 0.5
PUDDLE_BUBBLES: tuple[tuple[float, float, float], ...] = ((4.5, 4.5, 2.4), (11.5, 9.5, 1.9), (6.0, 12.0, 1.4))


def blend_over(base: RGBA, top: RGBA) -> RGBA:
    """Alpha-composite ``top`` over ``base`` (straight alpha); fully transparent results are (0, 0, 0, 0)."""
    top_alpha = top[3] / 255
    base_alpha = base[3] / 255
    out_alpha = top_alpha + base_alpha * (1 - top_alpha)
    if out_alpha <= 0:
        return TRANSPARENT
    channels = tuple(
        round((t * top_alpha + b * base_alpha * (1 - top_alpha)) / out_alpha)
        for t, b in zip(top[:3], base[:3])
    )
    return (*channels, round(out_alpha * 255))


def film_tint(phase: float) -> RGB:
    """Rainbow soap-film colour at ``phase`` (any real number; one full cycle per 1.0), as on the bubble rims."""
    position = (phase % 1.0) * len(SOAP_TINTS)
    index = int(position) % len(SOAP_TINTS)
    fraction = position - int(position)
    current, following = SOAP_TINTS[index], SOAP_TINTS[(index + 1) % len(SOAP_TINTS)]
    red, green, blue = (round(a + (b - a) * fraction) for a, b in zip(current, following))
    return (red, green, blue)


def build_puddle() -> Pixels:
    """Build the soap puddle: a see-through, seamlessly tiling rainbow film like the bubble rims, with a few bubbles."""
    canvas = Canvas()
    for y in range(SIZE):
        for x in range(SIZE):
            # Sums of sines with whole periods over the tile, so neighbouring puddle blocks join without seams.
            u, v = 2 * math.pi * x / SIZE, 2 * math.pi * y / SIZE
            phase = 0.5 + 0.3 * math.sin(u + 2 * v) + 0.2 * math.sin(3 * u - v + 1.3)
            sheen = max(0.0, math.sin(2 * u + v + 0.7)) ** 3
            red, green, blue = film_tint(phase)
            lift = PUDDLE_SHEEN_STRENGTH * sheen
            color = tuple(round(channel + (255 - channel) * lift) for channel in (red, green, blue))
            alpha = round(PUDDLE_ALPHA + (PUDDLE_SHEEN_ALPHA - PUDDLE_ALPHA) * sheen)
            canvas.set(x, y, (*color, alpha))

    for cx, cy, radius in PUDDLE_BUBBLES:
        for y in range(SIZE):
            for x in range(SIZE):
                film = soap_pixel(x + 0.5 - cx, y + 0.5 - cy, radius, ring_width=1.0, ring_alpha=210, fill_alpha=30)
                if film[3] > 0:
                    canvas.set(x, y, blend_over(canvas.pixels[y][x], film))
        glare_x, glare_y = int(cx - radius * 0.45), int(cy - radius * 0.45)
        canvas.set(glare_x, glare_y, WHITE)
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
            Path("item") / "bubble_gun.png": build_gun_atlas(),
            Path("item") / "bubble_shot.png": build_bubble(),
            Path("item") / "soap_grenade.png": build_grenade(),
            Path("particle") / "soap_bubble.png": build_soap_particle(),
            Path("mob_effect") / "soaked.png": build_soaked_icon(),
            Path("block") / "soap_puddle.png": build_puddle(),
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
