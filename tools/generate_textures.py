#!/usr/bin/env python3
"""Generate the 2D textures (bubbles, soap blob, particle, effect icon, puddle) of the Bubble Gun mod.

The texture of the 3D pistol and grenade is painted by tools/generate_toy_models.py together with their models,
because its layout follows the cubes of the models.

Uses only the standard library (a minimal PNG encoder), so no Pillow is needed.

Usage:
    python3 tools/generate_textures.py [--out DIR]

``DIR`` is the ``textures`` root of the mod assets; files are written into its
``item``, ``particle``, ``entity``, ``gui``, ``mob_effect`` and ``block`` subdirectories.
"""

from __future__ import annotations

import argparse
import math
import random
import struct
import sys
import zlib
from pathlib import Path

import art_style

RGB = tuple[int, int, int]
RGBA = tuple[int, int, int, int]
Pixels = list[list[RGBA]]
Palette = tuple[RGBA, RGBA, RGBA, RGBA]

FX_SCALE = art_style.HD_SCALE
"""Texels per pixel of the particles, soap blots, puddles and fog."""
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
    """Build the flying bubble sprite (item model of the shot), painted at the HD scale."""
    canvas = Canvas(BUBBLE_TEXTURE_SIZE * FX_SCALE)
    draw_toy_bubble(canvas, radius=15.5 * FX_SCALE, outline=1.2 * FX_SCALE, rim=2.6 * FX_SCALE)
    return canvas.pixels


def build_soap_particle() -> Pixels:
    """Build the particle sprite: the same cartoon bubble, small, painted at the HD scale."""
    canvas = Canvas(SIZE * FX_SCALE)
    draw_toy_bubble(canvas, radius=7.8 * FX_SCALE, outline=1.0 * FX_SCALE, rim=1.6 * FX_SCALE)
    return canvas.pixels


# Soap fog puff: a soft white cloud made of overlapping round lumps; the game tints every puff.
FOG_TEXTURE_SIZE = 32
FOG_LUMPS: tuple[tuple[float, float, float], ...] = (
    (16.0, 17.5, 10.0),
    (10.5, 14.0, 7.0),
    (21.5, 13.0, 7.5),
    (15.5, 10.0, 7.0),
)
FOG_MAX_ALPHA = 200
FOG_HIGHLIGHT = 0.35


def build_soap_fog() -> Pixels:
    """Build the fog puff: a cartoon cloud of round lumps, each shaded like a soft ball lit from the top left,
    with soft see-through edges; the game tints every puff. Painted at the HD scale."""
    canvas = Canvas(FOG_TEXTURE_SIZE * FX_SCALE)
    for y in range(canvas.size):
        for x in range(canvas.size):
            px, py = (x + 0.5) / FX_SCALE, (y + 0.5) / FX_SCALE
            # The lump the point is deepest in decides the shading, like overlapping balls of cotton.
            best = max(((1.0 - math.hypot(px - cx, py - cy) / r, cx, cy, r) for cx, cy, r in FOG_LUMPS))
            density, cx, cy, r = best
            if density <= 0.0:
                continue
            alpha = round(FOG_MAX_ALPHA * smoothstep(min(1.0, density * 2.2)))
            nx, ny = (px - cx) / r, (py - cy) / r
            facing = max(0.0, -(nx + ny) * 0.7071 + 0.35)
            shade = round(205 + 50 * min(1.0, facing))
            canvas.set(x, y, (shade, shade, min(255, shade + 4), alpha))
    pixels = canvas.pixels
    art_style.gloss_spot(pixels, 11.0 * FX_SCALE, 9.5 * FX_SCALE, 2.2 * FX_SCALE, 1.4 * FX_SCALE, 0.5)
    return pixels


# Soap blots over soaped creatures. The game draws them with each creature's own texture layout and only on
# faces looking up, so the pattern is many small puddle-style blots spread evenly: wherever the top of a
# head or a back lands in the texture, a few blots and droplets land on it.
COAT_TEXTURE_SIZE = 64
# Blots are placed on a jittered grid of this many cells per side.
COAT_GRID = 4
COAT_BLOT_MIN_RADIUS = 3.0
COAT_BLOT_RADIUS_JITTER = 3.0
COAT_DROPS_PER_BLOT = 3
COAT_DROP_MIN_RADIUS = 0.8
COAT_DROP_RADIUS_JITTER = 0.9
COAT_SEED = 5
# The sheen slides across the creature (drawn additively), so it repeats seamlessly: soft rainbow stripes.
SHEEN_STRIPES = 3
SHEEN_SHARPNESS = 3


def build_soap_coat() -> Pixels:
    """Soap blots for soaped creatures: wavy cartoon blots with droplets, a bevel, a dark outline and glossy
    glints, painted at the HD scale."""
    rng = random.Random(COAT_SEED)
    size = COAT_TEXTURE_SIZE
    blots: list[tuple[float, float, float, list[tuple[float, float]]]] = []
    drops: list[tuple[float, float, float]] = []
    # One blot per cell of an even grid, jittered inside its cell, so no part of the texture stays bare.
    cell = size / COAT_GRID
    for index in range(COAT_GRID * COAT_GRID):
        radius = COAT_BLOT_MIN_RADIUS + rng.random() * COAT_BLOT_RADIUS_JITTER
        cx = (index % COAT_GRID + rng.uniform(0.3, 0.7)) * cell
        cy = (index // COAT_GRID + rng.uniform(0.3, 0.7)) * cell
        waves = [(rng.uniform(-BLOT_WAVE_STRENGTH, BLOT_WAVE_STRENGTH), rng.uniform(0, 2 * math.pi)) for _ in BLOT_WAVES]
        blots.append((cx, cy, radius, waves))
        for _ in range(COAT_DROPS_PER_BLOT):
            angle = rng.uniform(0, 2 * math.pi)
            distance = radius * rng.uniform(1.4, 2.0)
            drops.append((cx + math.cos(angle) * distance, cy + math.sin(angle) * distance,
                          COAT_DROP_MIN_RADIUS + rng.random() * COAT_DROP_RADIUS_JITTER))

    def inside(px: float, py: float) -> bool:
        for cx, cy, radius, waves in blots:
            dx, dy = px - cx, py - cy
            angle = math.atan2(dy, dx)
            edge = radius * (1 + sum(a * math.sin(k * angle + phase) for k, (a, phase) in zip(BLOT_WAVES, waves)))
            if math.hypot(dx, dy) <= edge:
                return True
        return any(math.hypot(px - x, py - y) <= r for x, y, r in drops)

    canvas = Canvas(size * FX_SCALE)
    sheen = rng.random()
    for y in range(canvas.size):
        for x in range(canvas.size):
            px, py = (x + 0.5) / FX_SCALE, (y + 0.5) / FX_SCALE
            if inside(px, py):
                canvas.set(x, y, (*soap_colour(sheen + (px + py) / (2 * size), 0.15), PUDDLE_ALPHA))
    pixels = art_style.shade_shape(canvas.pixels, PUDDLE_OUTLINE, outline_texels=1.2 * FX_SCALE / 2,
                                    bevel_texels=1.5 * FX_SCALE)
    for cx, cy, radius, _ in blots:
        art_style.gloss_spot(pixels, (cx - radius * 0.35) * FX_SCALE, (cy - radius * 0.4) * FX_SCALE,
                              radius * 0.3 * FX_SCALE, radius * 0.18 * FX_SCALE)
    return pixels


def build_soap_sheen() -> Pixels:
    """The sliding sheen: black (adds nothing) with soft diagonal rainbow stripes that repeat seamlessly."""
    canvas = Canvas(COAT_TEXTURE_SIZE * FX_SCALE)
    size = canvas.size
    for y in range(size):
        for x in range(size):
            # Whole numbers of stripes across the tile on both axes, so the pattern wraps without a seam.
            phase = (x + y) / size * SHEEN_STRIPES
            brightness = max(0.0, math.cos(2 * math.pi * phase)) ** SHEEN_SHARPNESS
            # The hue changes along each stripe (one full rainbow per tile, so it wraps too).
            red, green, blue = film_tint(x / size)
            canvas.set(x, y, (round(red * brightness), round(green * brightness), round(blue * brightness), 255))
    return canvas.pixels


# Summoner minions. Entity textures follow the vanilla box layout: a box of width w, height h and depth d
# at (u, v) has its top and bottom faces in the first d rows and its four sides in the h rows below.
# The boxes match the models in client/summon; every face is painted like a toy part: gradient, bevel, outline.
MINION_TEXTURE_WIDTH = 64
MINION_TEXTURE_HEIGHT = 32
JELLYFISH_TEXTURE_HEIGHT = 64

# Jellyfish (RPG): a glass dome shading from sky blue through violet to a pink cap around a glowing cyan core,
# violet-to-pink tentacles with glowing tips. The kamikaze is amber and orange with brass bands, a bomb belt and a
# lit fuse.
JELLY_DOME: Palette = ((210, 235, 255, 195), (110, 150, 250, 140), (120, 80, 220, 170), (55, 40, 150, 220))
JELLY_MIDDLE: Palette = ((225, 215, 255, 195), (150, 120, 245, 140), (120, 70, 210, 170), (60, 30, 140, 220))
JELLY_CAP: Palette = ((255, 215, 240, 205), (235, 140, 220, 155), (170, 80, 190, 180), (90, 30, 120, 225))
JELLY_CORE: Palette = ((235, 255, 255, 245), (140, 235, 255, 235), (70, 170, 240, 235), (30, 90, 170, 240))
JELLY_SKIRT: Palette = ((215, 235, 255, 215), (160, 170, 255, 185), (140, 100, 230, 200), (70, 40, 160, 230))
JELLY_FLAP: Palette = ((240, 220, 255, 210), (200, 150, 250, 175), (150, 90, 220, 195), (80, 40, 150, 225))
JELLY_TENTACLE: Palette = ((215, 210, 255, 210), (150, 130, 250, 180), (140, 90, 230, 200), (70, 40, 160, 225))
JELLY_TENTACLE_LOW: Palette = ((240, 210, 255, 210), (200, 130, 240, 180), (160, 80, 210, 200), (90, 30, 140, 225))
JELLY_TIP: Palette = ((255, 235, 250, 240), (255, 170, 230, 225), (220, 100, 190, 225), (130, 40, 120, 235))
JELLY_ARM: Palette = ((250, 225, 255, 205), (225, 160, 245, 170), (170, 100, 220, 190), (90, 40, 150, 225))
JELLY_EYE: RGBA = (230, 200, 90, 255)
# The glow layer is added on top of the lit model, so glow colours are kept dark: a soft light, not a blaze.
JELLY_TIP_GLOW: RGBA = (130, 50, 110, 255)
KAMIKAZE_DOME: Palette = ((255, 236, 170, 225), (255, 165, 60, 205), (225, 95, 35, 215), (130, 45, 15, 235))
KAMIKAZE_MIDDLE: Palette = ((255, 225, 150, 225), (255, 140, 50, 205), (215, 75, 30, 215), (120, 35, 10, 235))
KAMIKAZE_CAP: Palette = ((255, 210, 140, 230), (245, 110, 45, 210), (200, 60, 25, 220), (110, 30, 10, 240))
KAMIKAZE_CORE: Palette = ((255, 255, 225, 250), (255, 225, 110, 240), (250, 150, 40, 240), (160, 70, 10, 245))
KAMIKAZE_SKIRT: Palette = ((255, 232, 170, 220), (255, 175, 70, 195), (225, 100, 35, 210), (140, 40, 10, 235))
KAMIKAZE_TENTACLE: Palette = ((255, 236, 170, 215), (255, 170, 60, 190), (230, 100, 30, 205), (140, 50, 10, 230))
KAMIKAZE_TIP: Palette = ((255, 250, 210, 240), (255, 215, 90, 225), (240, 150, 40, 230), (150, 70, 10, 240))
KAMIKAZE_EYE: RGBA = (240, 60, 25, 255)
KAMIKAZE_TIP_GLOW: RGBA = (140, 80, 20, 255)
SPARK_GLOW: RGBA = (230, 190, 90, 255)
BRASS: Palette = ((255, 236, 160, 255), (214, 160, 64, 255), (150, 96, 32, 255), (70, 40, 14, 255))
BELT: Palette = ((120, 90, 70, 255), (78, 54, 40, 255), (48, 32, 24, 255), (20, 12, 8, 255))
BOMB: Palette = ((120, 120, 140, 255), (56, 56, 70, 255), (30, 30, 40, 255), (10, 10, 16, 255))
BOMB_BAND: Palette = ((255, 130, 115, 255), (210, 45, 40, 255), (140, 20, 20, 255), (70, 10, 10, 255))
FUSE: Palette = ((210, 180, 130, 255), (150, 110, 70, 255), (100, 70, 40, 255), (50, 30, 15, 255))
SPARK: Palette = ((255, 255, 235, 255), (255, 230, 120, 255), (255, 160, 40, 255), (200, 90, 10, 255))
ORBIT_BUBBLE: Palette = ((240, 255, 255, 170), (190, 230, 255, 90), (150, 170, 255, 130), (90, 120, 200, 200))
FACE_DARK: RGBA = (20, 18, 52, 235)
TEETH: RGBA = (250, 245, 230, 255)
BLUSH: RGBA = (255, 140, 190, 170)
# Soap slime (RPG): see-through soap in blues and turquoise with rainbow swirls, around a softly glowing core.
SLIME_BASE: Palette = ((200, 250, 255, 195), (80, 200, 230, 145), (60, 120, 210, 170), (25, 70, 140, 220))
SLIME_MAIN: Palette = ((205, 245, 255, 190), (90, 180, 250, 140), (80, 110, 230, 165), (30, 60, 150, 220))
SLIME_TOP: Palette = ((215, 255, 250, 195), (110, 225, 235, 145), (70, 150, 220, 170), (30, 80, 150, 220))
SLIME_KNOT: Palette = ((225, 255, 255, 215), (120, 235, 240, 175), (70, 160, 225, 195), (30, 90, 160, 225))
SLIME_CORE: Palette = ((210, 255, 250, 235), (110, 230, 230, 215), (50, 160, 200, 225), (20, 90, 130, 235))
SLIME_EYE_GLOW: RGBA = (120, 170, 190, 255)


class TextureCanvas:
    """A non-square RGBA canvas for model textures, painted at ``scale`` texels per model pixel.

    Coordinates of :meth:`set`, :meth:`dot` and :meth:`tint` are model pixels (the UV layout); :meth:`set_texel`
    works on single texels. Everything is bounds-checked.
    """

    def __init__(self, width: int, height: int, scale: int = art_style.HD_SCALE) -> None:
        if width <= 0 or height <= 0 or scale <= 0:
            raise ValueError(f"texture size must be positive, got {width}x{height} at scale {scale}")
        self.width = width
        self.height = height
        self.scale = scale
        self.pixels: Pixels = [[TRANSPARENT] * (width * scale) for _ in range(height * scale)]

    def require_inside(self, x: int, y: int) -> None:
        """Raise ValueError unless the model pixel is inside the texture."""
        if not (0 <= x < self.width and 0 <= y < self.height):
            raise ValueError(f"pixel ({x}, {y}) is outside the {self.width}x{self.height} texture")

    def set(self, x: int, y: int, color: RGBA) -> None:
        """Fill one model pixel; anything outside the texture is a bug in the layout, so it raises.

        Raises:
            ValueError: if the pixel is outside the texture.
        """
        self.require_inside(x, y)
        for ty in range(y * self.scale, (y + 1) * self.scale):
            for tx in range(x * self.scale, (x + 1) * self.scale):
                self.pixels[ty][tx] = color

    def set_texel(self, x: int, y: int, color: RGBA) -> None:
        """Set one texel.

        Raises:
            ValueError: if the texel is outside the texture.
        """
        if not (0 <= x < self.width * self.scale and 0 <= y < self.height * self.scale):
            raise ValueError(f"texel ({x}, {y}) is outside the {self.width}x{self.height}@{self.scale} texture")
        self.pixels[y][x] = color

    def dot(self, x: int, y: int, color: RGBA) -> None:
        """A soft round dot filling one model pixel (spots, glints, rivets)."""
        self.require_inside(x, y)
        radius = self.scale / 2.0
        for ty in range(self.scale):
            for tx in range(self.scale):
                distance = math.hypot(tx + 0.5 - radius, ty + 0.5 - radius)
                if distance <= radius:
                    under = self.pixels[y * self.scale + ty][x * self.scale + tx]
                    amount = 1.0 if distance < radius - 1.0 else 0.5
                    self.pixels[y * self.scale + ty][x * self.scale + tx] = lerp_color(under, color, amount)

    def tint(self, left: int, top: int, width: int, height: int, color: RGBA, amount: float) -> None:
        """Mix every texel of a rectangle of model pixels towards a colour."""
        self.require_inside(left, top)
        self.require_inside(left + width - 1, top + height - 1)
        for ty in range(top * self.scale, (top + height) * self.scale):
            for tx in range(left * self.scale, (left + width) * self.scale):
                self.pixels[ty][tx] = lerp_color(self.pixels[ty][tx], color, amount)


def paint_face_rect(canvas: TextureCanvas, left: int, top: int, width: int, height: int, palette: Palette,
                    finish: str | None = None, details: tuple[str, ...] = (), seed: int = 0) -> None:
    """Paint one box face (given in model pixels) in the shared painted style (see ``art_style.paint_face``)."""
    canvas.require_inside(left, top)
    canvas.require_inside(left + width - 1, top + height - 1)
    s = canvas.scale
    art_style.paint_face(canvas, left * s, top * s, width * s, height * s, palette, finish, details, seed, s)


def paint_box(canvas: TextureCanvas, u: int, v: int, size: tuple[int, int, int], palette: Palette,
              finish: str | None = None, details: tuple[str, ...] = ()) -> None:
    """Paint all six faces of a model box of size (width, height, depth) whose texture starts at (u, v)."""
    width, height, depth = size
    faces = (
        (u + depth, v, width, depth),                      # top
        (u + depth + width, v, width, depth),              # bottom
        (u, v + depth, depth, height),                     # one side
        (u + depth, v + depth, width, height),             # front
        (u + depth + width, v + depth, depth, height),     # other side
        (u + 2 * depth + width, v + depth, width, height), # back
    )
    for left, top, face_width, face_height in faces:
        if face_width > 0 and face_height > 0:
            paint_face_rect(canvas, left, top, face_width, face_height, palette, finish, details, left + top)


def front_face(u: int, v: int, size: tuple[int, int, int]) -> tuple[int, int]:
    """Top-left model pixel of the front face of a box."""
    return u + size[2], v + size[2]


def soap_box(canvas: TextureCanvas, u: int, v: int, size: tuple[int, int, int], palette: Palette) -> None:
    """A see-through soap-film box: glassy, with rainbow swirls and bright rims."""
    paint_box(canvas, u, v, size, palette, "soap")


# Box layouts (u, v, size) matching JellyfishMotion and SlimeMotion.
JELLY_DOME_BOX = (0, 0, (10, 4, 10))
JELLY_MIDDLE_BOX = (0, 14, (8, 3, 8))
JELLY_CAP_BOX = (32, 14, (6, 2, 6))
JELLY_CORE_BOX = (40, 0, (4, 3, 4))
JELLY_SKIRT_BOX = (0, 25, (12, 1, 12))
JELLY_BELT_BOX = (0, 38, (12, 2, 12))
JELLY_BOMB_BOX = (48, 38, (4, 4, 2))
JELLY_FLAP_BOX = (0, 52, (4, 2, 1))
JELLY_BUBBLE_BOX = (10, 52, (2, 2, 2))
JELLY_FUSE_BOX = (18, 52, (1, 3, 1))
JELLY_SPARK_BOX = (22, 52, (2, 2, 2))
JELLY_TIP_BOX = (56, 10, (2, 2, 2))
JELLY_SEGMENT_BOXES = ((56, 0, (1, 4, 1)), (60, 0, (1, 4, 1)), (56, 5, (1, 4, 1)))
JELLY_ARM_BOXES = ((48, 44, (2, 5, 2)), (56, 44, (2, 5, 2)))
SLIME_BODY_BOX = (0, 0, (8, 7, 8))
SLIME_BULGE_X_BOX = (0, 15, (10, 5, 6))
SLIME_BULGE_Z_BOX = (32, 16, (6, 5, 10))
SLIME_TOP_BOX = (32, 0, (6, 2, 6))
SLIME_CORE_BOX = (32, 8, (4, 4, 4))
SLIME_KNOT_BOX = (48, 8, (2, 2, 2))
SLIME_KNOT_TIP_BOX = (56, 8, (1, 1, 1))
SLIME_BUBBLE_BOX = (56, 10, (1, 1, 1))


def box_faces(u: int, v: int, size: tuple[int, int, int]) -> tuple[tuple[int, int, int, int], ...]:
    """The four side faces (left, top, width, height) of a box, in model pixels."""
    width, height, depth = size
    return ((u, v + depth, depth, height), (u + depth, v + depth, width, height),
            (u + depth + width, v + depth, depth, height), (u + 2 * depth + width, v + depth, width, height))


def _brass_band(canvas: TextureCanvas, box: tuple[int, int, tuple[int, int, int]]) -> None:
    """A riveted brass band round the bottom row of a box's sides (the kamikaze's bomb casing)."""
    u, v, size = box
    for left, top, width, height in box_faces(u, v, size):
        if width < 2:
            continue
        paint_face_rect(canvas, left, top + height - 1, width, 1, BRASS, "metal")
        for x in range(left + 1, left + width - 1, 3):
            canvas.dot(x, top + height - 1, BRASS[0])


def _jellyfish(kamikaze: bool) -> Pixels:
    """Texture of a jellyfish minion (see JellyfishMotion): the tiered glass dome around a glowing core, the
    skirt and its flaps, tentacles with glowing tips, ribbon oral arms, orbiting bubbles and the face; the kamikaze
    adds brass bands, the bomb belt and the lit fuse."""
    canvas = TextureCanvas(MINION_TEXTURE_WIDTH, JELLYFISH_TEXTURE_HEIGHT)
    dome, middle, cap, core, skirt = ((KAMIKAZE_DOME, KAMIKAZE_MIDDLE, KAMIKAZE_CAP, KAMIKAZE_CORE, KAMIKAZE_SKIRT)
                                      if kamikaze else (JELLY_DOME, JELLY_MIDDLE, JELLY_CAP, JELLY_CORE, JELLY_SKIRT))
    tentacle = KAMIKAZE_TENTACLE if kamikaze else JELLY_TENTACLE
    tentacle_low = KAMIKAZE_TENTACLE if kamikaze else JELLY_TENTACLE_LOW
    tip = KAMIKAZE_TIP if kamikaze else JELLY_TIP
    arm = KAMIKAZE_SKIRT if kamikaze else JELLY_ARM
    flap = KAMIKAZE_SKIRT if kamikaze else JELLY_FLAP
    for box, palette in ((JELLY_DOME_BOX, dome), (JELLY_MIDDLE_BOX, middle), (JELLY_CAP_BOX, cap),
                         (JELLY_SKIRT_BOX, skirt), (JELLY_FLAP_BOX, flap)):
        soap_box(canvas, box[0], box[1], box[2], palette)
    paint_box(canvas, *JELLY_CORE_BOX[:2], JELLY_CORE_BOX[2], core, "gem")
    for index, (u, v, size) in enumerate(JELLY_SEGMENT_BOXES):
        soap_box(canvas, u, v, size, tentacle_low if index == 2 else tentacle)
    paint_box(canvas, *JELLY_TIP_BOX[:2], JELLY_TIP_BOX[2], tip, "gem")
    for u, v, size in JELLY_ARM_BOXES:
        paint_box(canvas, u, v, size, arm, "soap", ("stripes",))
    soap_box(canvas, *JELLY_BUBBLE_BOX[:2], JELLY_BUBBLE_BOX[2], ORBIT_BUBBLE)
    left, top = front_face(*JELLY_DOME_BOX[:2], JELLY_DOME_BOX[2])
    if kamikaze:
        _brass_band(canvas, JELLY_DOME_BOX)
        # Angry slanted brows, and a jagged grin with teeth.
        for x, y in ((1, 0), (2, 0), (7, 0), (8, 0)):
            canvas.set(left + x, top + y, FACE_DARK)
        for x in range(3, 7):
            canvas.set(left + x, top + 3, FACE_DARK)
        canvas.set(left + 4, top + 3, TEETH)
        canvas.set(left + 6, top + 3, TEETH)
        paint_box(canvas, *JELLY_BELT_BOX[:2], JELLY_BELT_BOX[2], BELT, "rubber")
        belt_left, belt_top = front_face(*JELLY_BELT_BOX[:2], JELLY_BELT_BOX[2])
        for x in (1, 5, 10):
            paint_face_rect(canvas, belt_left + x, belt_top, 1, 2, BRASS, "metal")
        paint_box(canvas, *JELLY_BOMB_BOX[:2], JELLY_BOMB_BOX[2], BOMB, "metal")
        bomb_left, bomb_top = front_face(*JELLY_BOMB_BOX[:2], JELLY_BOMB_BOX[2])
        paint_face_rect(canvas, bomb_left, bomb_top + 3, 4, 1, BOMB_BAND, "plastic")
        _cross(canvas, bomb_left, bomb_top, 4, 3)
        paint_box(canvas, *JELLY_FUSE_BOX[:2], JELLY_FUSE_BOX[2], FUSE, "rubber")
        paint_box(canvas, *JELLY_SPARK_BOX[:2], JELLY_SPARK_BOX[2], SPARK, "gem")
    else:
        # A small smile and rosy cheeks.
        for x, y in ((4, 3), (5, 3)):
            canvas.set(left + x, top + y, FACE_DARK)
        canvas.dot(left + 1, top + 3, BLUSH)
        canvas.dot(left + 8, top + 3, BLUSH)
    for x, y in _eye_pixels(left, top):
        canvas.set(x, y, FACE_DARK)
    return canvas.pixels


def _eye_pixels(left: int, top: int) -> tuple[tuple[int, int], ...]:
    """The two 2x2 eyes on a jellyfish dome front."""
    return tuple((left + x, top + y) for x in (2, 3, 6, 7) for y in (1, 2))


def _cross(canvas: TextureCanvas, left: int, top: int, width: int, height: int) -> None:
    """A white X label on a face (model pixels), drawn on texels so its strokes stay crisp: two diagonals,
    two texels thick."""
    scale = canvas.scale
    inset = scale // 2
    span = min(width, height) * scale
    offset = (width * scale - span) // 2
    for t in range(inset, span - inset):
        for dx in (0, 1):
            x = left * scale + offset + t + dx
            canvas.set_texel(x, top * scale + t, (250, 250, 250, 255))
            canvas.set_texel(x, top * scale + span - 1 - t, (250, 250, 250, 255))


def _glow_box(canvas: TextureCanvas, box: tuple[int, int, tuple[int, int, int]], colour: RGBA) -> None:
    """Make every face of a box glow in one colour (on the glow layer, drawn at full brightness)."""
    u, v, (width, height, depth) = box
    scale = canvas.scale
    for ty in range(v * scale, (v + depth + height) * scale):
        for tx in range(u * scale, (u + 2 * (width + depth)) * scale):
            canvas.set_texel(tx, ty, colour)


def build_jellyfish() -> Pixels:
    """Texture of the bubble jellyfish: a blue-violet-pink glass jellyfish with a cute face."""
    return _jellyfish(kamikaze=False)


def build_kamikaze_jellyfish() -> Pixels:
    """Texture of the kamikaze jellyfish: an amber jellyfish with an angry face, brass bands, bomb and fuse."""
    return _jellyfish(kamikaze=True)


def build_jellyfish_eyes(kamikaze: bool) -> Pixels:
    """The glow layer of a jellyfish (drawn at full brightness, added on top): the eyes, the tentacle tips and,
    for the kamikaze, the fuse spark. The core inside the dome is painted bright instead: the see-through dome
    in front of it would hide a glow layer."""
    canvas = TextureCanvas(MINION_TEXTURE_WIDTH, JELLYFISH_TEXTURE_HEIGHT)
    if kamikaze:
        _glow_box(canvas, JELLY_SPARK_BOX, SPARK_GLOW)
        _glow_box(canvas, JELLY_TIP_BOX, KAMIKAZE_TIP_GLOW)
    else:
        _glow_box(canvas, JELLY_TIP_BOX, JELLY_TIP_GLOW)
    left, top = front_face(*JELLY_DOME_BOX[:2], JELLY_DOME_BOX[2])
    for x, y in _eye_pixels(left, top):
        canvas.dot(x, y, KAMIKAZE_EYE if kamikaze else JELLY_EYE)
    return canvas.pixels


def _slime_eyes(left: int, top: int) -> tuple[tuple[int, int], ...]:
    """The two tall eyes of the slime on its front bulge."""
    return tuple((left + x, top + y) for x in (1, 4) for y in (1, 2))


def build_slug() -> Pixels:
    """Texture of the soap slime (see SlimeMotion): a rounded soap-film mound in blue and turquoise, a curled
    droplet, a bright core with inner bubbles, and a cute face with sparkling eyes and rosy cheeks."""
    canvas = TextureCanvas(MINION_TEXTURE_WIDTH, MINION_TEXTURE_HEIGHT)
    for box, palette in ((SLIME_BODY_BOX, SLIME_MAIN), (SLIME_BULGE_X_BOX, SLIME_BASE),
                         (SLIME_BULGE_Z_BOX, SLIME_BASE), (SLIME_TOP_BOX, SLIME_TOP),
                         (SLIME_KNOT_BOX, SLIME_KNOT), (SLIME_KNOT_TIP_BOX, SLIME_KNOT)):
        soap_box(canvas, box[0], box[1], box[2], palette)
    paint_box(canvas, *SLIME_CORE_BOX[:2], SLIME_CORE_BOX[2], SLIME_CORE, "gem")
    soap_box(canvas, *SLIME_BUBBLE_BOX[:2], SLIME_BUBBLE_BOX[2], ORBIT_BUBBLE)
    left, top = front_face(*SLIME_BULGE_Z_BOX[:2], SLIME_BULGE_Z_BOX[2])
    for x, y in _slime_eyes(left, top):
        canvas.set(x, y, FACE_DARK)
    canvas.set(left + 2, top + 3, FACE_DARK)
    canvas.set(left + 3, top + 3, FACE_DARK)
    canvas.dot(left, top + 3, BLUSH)
    canvas.dot(left + 5, top + 3, BLUSH)
    return canvas.pixels


def build_slug_eyes() -> Pixels:
    """The slime's glow layer: a soft sparkle in each eye."""
    canvas = TextureCanvas(MINION_TEXTURE_WIDTH, MINION_TEXTURE_HEIGHT)
    left, top = front_face(*SLIME_BULGE_Z_BOX[:2], SLIME_BULGE_Z_BOX[2])
    for x, y in ((left + 1, top + 1), (left + 4, top + 1)):
        canvas.dot(x, y, SLIME_EYE_GLOW)
    return canvas.pixels


# Summoner weapon icons (32x32).
WAND_STICK: RGBA = (128, 84, 50, 255)
WAND_RING: RGBA = (222, 172, 70, 255)
WAND_FLASK: RGBA = (90, 210, 250, 230)
WAND_CRYSTAL: RGBA = (120, 230, 240, 255)
BELL_GOLD: RGBA = (226, 176, 72, 255)
BELL_SHADE: RGBA = (160, 106, 36, 255)
BELL_BAND: RGBA = (70, 170, 176, 255)
BELL_HANDLE: RGBA = (118, 78, 46, 255)
ICON_OUTLINE: RGBA = (40, 26, 60, 255)


def build_jellyfish_staff() -> Pixels:
    """Icon of the jellyfish staff: a wooden staff with brass ferrules ending in a brass ring with a soap film,
    a crystal set on top of the ring, and a soap flask."""
    canvas = Canvas(BUBBLE_TEXTURE_SIZE)
    for step in range(18):
        x, y = 5 + step, 26 - step
        canvas.rect(x, y, x + 1, y + 1, WAND_STICK)
    ring_cx, ring_cy, ring_r = 23.5, 8.5, 6.0
    for y in range(canvas.size):
        for x in range(canvas.size):
            distance = math.hypot(x + 0.5 - ring_cx, y + 0.5 - ring_cy)
            if ring_r - 1.6 <= distance <= ring_r:
                canvas.set(x, y, WAND_RING)
            elif distance < ring_r - 1.6:
                canvas.set(x, y, (*film_tint((x + y) / 24), 150))
    for x, y in ((9, 22), (10, 21), (14, 17), (15, 16)):
        canvas.set(x, y, WAND_RING)
    canvas.rect(8, 18, 11, 22, WAND_FLASK)
    canvas.rect(9, 16, 10, 17, BELL_GOLD)
    canvas.rect(23, 1, 24, 2, WAND_CRYSTAL)
    canvas.add_outline(ICON_OUTLINE)
    canvas.set(20, 5, WHITE)
    return canvas.pixels


def build_slug_bell() -> Pixels:
    """Icon of the slug bell: a brass bell with a teal enamel band, a wooden handle and a crystal clapper."""
    canvas = Canvas(BUBBLE_TEXTURE_SIZE)
    for y in range(8, 25):
        half = 4 + (y - 8) * 0.45
        for x in range(round(16 - half), round(16 + half)):
            canvas.set(x, y, BELL_SHADE if x > 16 + half / 3 else BELL_GOLD)
    canvas.rect(8, 22, 23, 24, BELL_GOLD)
    canvas.rect(9, 18, 22, 19, BELL_BAND)
    canvas.rect(14, 4, 17, 7, BELL_HANDLE)
    canvas.rect(14, 25, 17, 27, WAND_CRYSTAL)
    canvas.add_outline(ICON_OUTLINE)
    canvas.set(13, 11, WHITE)
    canvas.set(13, 12, WHITE)
    return canvas.pixels


# Minion HUD sheet (128x64): a soap-bubble panel drawn in three slices (left cap, a stretchable middle whose
# columns are all the same, right cap), a jellyfish icon, and full and empty slot bubbles.
# The layout constants are mirrored in client/summon/MinionHud.java.
HUD_SHEET_WIDTH = 128
HUD_SHEET_HEIGHT = 64
HUD_PANEL_WIDTH = 64
HUD_PANEL_HEIGHT = 20
HUD_CAP_WIDTH = 8
HUD_CORNER_RADIUS = 5.0
HUD_ICON = (0, 24, 16)
HUD_SLOT_FULL = (16, 24, 9)
HUD_SLOT_EMPTY = (25, 24, 9)
HUD_TOP: RGBA = (48, 46, 96, 235)
HUD_BOTTOM: RGBA = (24, 22, 58, 235)
HUD_OUTLINE: RGBA = (226, 218, 240, 255)
HUD_SHEEN_ALPHA = 30
HUD_EMPTY_SLOT: RGBA = (255, 255, 255, 120)
HUD_DECOR_BUBBLE: RGBA = (90, 170, 205, 210)


def inside_rounded_rect(px: float, py: float, width: float, height: float, radius: float) -> bool:
    """Whether the point lies inside a rounded rectangle anchored at the origin."""
    cx = min(max(px, radius), width - radius)
    cy = min(max(py, radius), height - radius)
    return math.hypot(px - cx, py - cy) <= radius


def build_minion_hud() -> Pixels:
    """The minion HUD sheet: soap panel with rainbow sheen and corner bubbles, jellyfish icon, slot bubbles."""
    canvas = TextureCanvas(HUD_SHEET_WIDTH, HUD_SHEET_HEIGHT)
    width, height = HUD_PANEL_WIDTH, HUD_PANEL_HEIGHT

    def in_panel(x: int, y: int) -> bool:
        return 0 <= x < width and 0 <= y < height and inside_rounded_rect(x + 0.5, y + 0.5, width, height,
                                                                          HUD_CORNER_RADIUS)

    for y in range(height):
        # Colour depends on the row only, so every column of the middle slice is the same and can be stretched.
        row = lerp_color(HUD_TOP, HUD_BOTTOM, y / (height - 1))
        if 3 <= y <= 5:
            sheen = film_tint(y / 6)
            row = lerp_color(row, (*sheen, 255), HUD_SHEEN_ALPHA / 255)
        for x in range(width):
            if in_panel(x, y):
                edge = any(not in_panel(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                canvas.set(x, y, HUD_OUTLINE if edge else row)
    # A few tiny bubbles in the caps only, so the stretched middle stays clean.
    for cx, cy, r in ((3.5, 14.0, 1.6), (5.5, 9.5, 1.0), (width - 4.0, 13.5, 1.8), (width - 5.5, 7.5, 1.0)):
        for y in range(height):
            for x in range(width):
                if in_panel(x, y) and abs(math.hypot(x + 0.5 - cx, y + 0.5 - cy) - r) <= 0.45:
                    canvas.set(x, y, HUD_DECOR_BUBBLE)

    # Jellyfish icon: a pink dome with spots and wavy tentacles.
    ix, iy, isize = HUD_ICON
    for y in range(isize):
        for x in range(isize):
            px, py = x + 0.5, y + 0.5
            if py <= 9 and math.hypot((px - 8) / 6.5, (py - 9) / 6.5) <= 1.0:
                outline = math.hypot((px - 8) / 6.5, (py - 9) / 6.5) > 0.82 or py > 8
                canvas.set(ix + x, iy + y, JELLY_DOME[3] if outline else lerp_color(JELLY_DOME[0], JELLY_DOME[1], py / 9))
    for tentacle_x in (4, 7, 10, 12):
        for y in range(10, 15):
            wiggle = 1 if (y + tentacle_x) % 4 < 2 else 0
            canvas.set(ix + tentacle_x + wiggle - 1, iy + y, JELLY_TENTACLE[2])
    canvas.set(ix + 5, iy + 4, WHITE)
    canvas.set(ix + 9, iy + 6, JELLY_DOME[0])

    # Slot bubbles: a toy bubble for a taken slot, a faint ring for a free one.
    for (sx, sy, size), full in ((HUD_SLOT_FULL, True), (HUD_SLOT_EMPTY, False)):
        centre, radius = size / 2, size / 2 - 0.3
        for y in range(size):
            for x in range(size):
                dx, dy = x + 0.5 - centre, y + 0.5 - centre
                distance = math.hypot(dx, dy)
                if distance > radius:
                    continue
                if full:
                    if distance > radius - 1.0:
                        colour = TOY_BUBBLE_OUTLINE
                    elif distance > radius - 2.2:
                        colour = (*toy_rim_tint(math.atan2(dy, dx)), TOY_RIM_ALPHA)
                    else:
                        colour = (220, 248, 255, 150)
                    canvas.set(sx + x, sy + y, colour)
                elif distance > radius - 1.0:
                    canvas.set(sx + x, sy + y, HUD_EMPTY_SLOT)
        if full:
            canvas.set(sx + 3, sy + 3, WHITE)
    return canvas.pixels


def build_soap_blob() -> Pixels:
    """Build the flying soap blob: a glossy drop of mint soap goo with tiny bubbles inside, painted at the HD scale."""
    canvas = Canvas(BUBBLE_TEXTURE_SIZE * FX_SCALE)
    centre_x, centre_y, radius = 16.0, 19.5, 9.5
    tip_y = 4.0
    for y in range(canvas.size):
        for x in range(canvas.size):
            px, py = (x + 0.5) / FX_SCALE, (y + 0.5) / FX_SCALE
            in_ball = math.hypot(px - centre_x, py - centre_y) <= radius
            # The drop narrows into a point at the top.
            in_tip = tip_y <= py <= centre_y and abs(px - centre_x) <= (py - tip_y) * radius / (centre_y - tip_y)
            if not (in_ball or in_tip):
                continue
            shade = ((px - centre_x) + (py - centre_y)) / (2 * radius) * 0.5 + 0.5
            canvas.set(x, y, lerp_color(GOO_LIGHT, GOO_DARK, shade))
    for cx, cy, r in ((19.5, 22.5, 2.2), (15.0, 24.5, 1.4)):
        for y in range(canvas.size):
            for x in range(canvas.size):
                distance = math.hypot((x + 0.5) / FX_SCALE - cx, (y + 0.5) / FX_SCALE - cy)
                if abs(distance - r) <= 0.35:
                    canvas.set(x, y, lerp_color(GOO_LIGHT, WHITE, 0.5))
    pixels = art_style.shade_shape(canvas.pixels, GOO_OUTLINE, outline_texels=FX_SCALE,
                                    bevel_texels=2.5 * FX_SCALE)
    art_style.gloss_spot(pixels, 12.5 * FX_SCALE, 14.0 * FX_SCALE, 1.8 * FX_SCALE, 1.2 * FX_SCALE)
    return pixels


# Soap puddles look like a cartoon spill, not like a carpet. Connected puddle blocks are solid soap with soft
# lighter swirls (the swirl noise repeats every tile, so neighbouring blocks join without a seam) and wavy
# rounded edges where the puddle ends (see the pieces below); blocks at the ragged edge ("thin") are separate blots: a wavy-edged splat with splash rays and droplets around it, with a
# dark outline and a bright rim like the bubbles. There are several variants of each.
PUDDLE_TEXTURE_SIZE = 32
PUDDLE_FILL_SEED = 1
PUDDLE_VARIANTS = 3
PUDDLE_ALPHA = 200
PUDDLE_SOAP: RGB = (96, 206, 236)
PUDDLE_SOAP_LIGHT: RGB = (186, 242, 255)
PUDDLE_OUTLINE: RGBA = (34, 120, 176, 230)
PUDDLE_RIM: RGBA = (226, 250, 255, 230)
# Share of the rainbow film mixed into the soap colour.
PUDDLE_SHEEN_SHARE = 0.25
# Swirl noise above this level is drawn lighter, above the glint level white.
PUDDLE_SWIRL_LEVEL = 0.62
PUDDLE_GLINT_LEVEL = 0.8
# Blot shape: base radius in texels, waviness of the edge, splash rays and droplets.
BLOT_MIN_RADIUS = 7.5
BLOT_RADIUS_JITTER = 3.0
BLOT_WAVES: tuple[int, ...] = (3, 5, 7)
BLOT_WAVE_STRENGTH = 0.12
BLOT_MIN_RAYS = 3
BLOT_EXTRA_RAYS = 3
BLOT_RAY_LENGTH = 0.55
BLOT_RAY_WIDTH = 0.22
BLOT_MIN_DROPS = 3
BLOT_EXTRA_DROPS = 4
BLOT_DROP_MIN_RADIUS = 1.2
BLOT_DROP_RADIUS_JITTER = 1.4
# Texels kept free along the tile border, so a blot never gets cut off by the edge of the block.
BLOT_MARGIN = 1.5

# Connected puddles: a block is cut into a 3x3 grid of pieces (texel bounds below). The centre is always
# soap; a side piece is solid soap towards a connected neighbour or a wavy rounded edge otherwise; a corner
# is solid, a rounded quarter, or a band continuing the edge, depending on its two sides. The edge pieces are
# taken from textures of whole canonical shapes, so outlines and rims are right where pieces meet.
PIECE_INNER = 8
PIECE_OUTER = 24
# Height of a wavy edge, in texels out from the centre square: it is exactly this at both ends of a side,
# so neighbouring pieces always meet, and bulges out in between.
EDGE_END_HEIGHT = 3.0
EDGE_MIN_BULGE = 1.0
EDGE_BULGE_JITTER = 1.8
EDGE_RIPPLE = 0.35
SIDES = ("north", "east", "south", "west")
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


def film_tint(phase: float) -> RGB:
    """Rainbow soap-film colour at ``phase`` (any real number; one full cycle per 1.0), as on the bubble rims."""
    position = (phase % 1.0) * len(SOAP_TINTS)
    index = int(position) % len(SOAP_TINTS)
    fraction = position - int(position)
    current, following = SOAP_TINTS[index], SOAP_TINTS[(index + 1) % len(SOAP_TINTS)]
    red, green, blue = (round(a + (b - a) * fraction) for a, b in zip(current, following))
    return (red, green, blue)


def soap_colour(sheen: float, light: float) -> RGB:
    """Puddle soap colour: soap blue with a touch of rainbow film (``sheen`` picks the hue), lightened by ``light``."""
    tint = film_tint(sheen)
    base = tuple(round(b + (t - b) * PUDDLE_SHEEN_SHARE) for b, t in zip(PUDDLE_SOAP, tint))
    red, green, blue = (round(b + (l - b) * light) for b, l in zip(base, PUDDLE_SOAP_LIGHT))
    return (red, green, blue)


def edge_height(bulge: float, ripple_phase: float, t: float) -> float:
    """Height of a wavy puddle edge at position ``t`` (0..1 along the side): the end height at both ends."""
    envelope = math.sin(math.pi * t)
    return EDGE_END_HEIGHT + bulge * envelope * (1 + EDGE_RIPPLE * math.sin(3 * math.pi * t + ripple_phase))


def puddle_mask(connected: frozenset[str], seed: int) -> list[list[bool]]:
    """Which texels of a connected-puddle block are soap, for the given set of connected sides.

    Raises:
        ValueError: for an unknown side name.
    """
    unknown = connected - set(SIDES)
    if unknown:
        raise ValueError(f"unknown puddle sides {sorted(unknown)}")
    rng = random.Random(seed)
    shape = {side: (EDGE_MIN_BULGE + rng.random() * EDGE_BULGE_JITTER, rng.uniform(0, 2 * math.pi)) for side in SIDES}
    inner, outer, span = PIECE_INNER, PIECE_OUTER, PIECE_OUTER - PIECE_INNER

    def reach(side: str, along: float) -> float:
        return edge_height(*shape[side], (along - inner) / span)

    def soap(px: float, py: float) -> bool:
        column = 0 if px < inner else (1 if px < outer else 2)
        row = 0 if py < inner else (1 if py < outer else 2)
        north, south = "north" in connected, "south" in connected
        west, east = "west" in connected, "east" in connected
        if (column, row) == (1, 1):
            return True
        if (column, row) == (1, 0):
            return north or py >= inner - reach("north", px)
        if (column, row) == (1, 2):
            return south or py <= outer + reach("south", px)
        if (column, row) == (0, 1):
            return west or px >= inner - reach("west", py)
        if (column, row) == (2, 1):
            return east or px <= outer + reach("east", py)
        # Corners: (vertical side connected, horizontal side connected, inner corner point).
        vertical = north if row == 0 else south
        horizontal = west if column == 0 else east
        corner_x = inner if column == 0 else outer
        corner_y = inner if row == 0 else outer
        if vertical and horizontal:
            return True
        # One side connected: a band of edge height continues the rounded edge of the other side.
        if vertical:
            return abs(px - corner_x) <= EDGE_END_HEIGHT
        if horizontal:
            return abs(py - corner_y) <= EDGE_END_HEIGHT
        return math.hypot(px - corner_x, py - corner_y) <= EDGE_END_HEIGHT

    size = PUDDLE_TEXTURE_SIZE * FX_SCALE
    return [[soap((x + 0.5) / FX_SCALE, (y + 0.5) / FX_SCALE) for x in range(size)] for y in range(size)]


def build_puddle_piece(fill: Pixels, mask: list[list[bool]]) -> Pixels:
    """Cut a puddle shape out of the fill texture, with a bevel inside its edge and a dark outline.

    The tile border does not count as an edge, so nothing is drawn along it where the puddle continues into
    the next block.
    """
    size = len(mask)
    pixels: Pixels = [[fill[y][x] if mask[y][x] else TRANSPARENT for x in range(size)] for y in range(size)]
    return art_style.shade_shape(pixels, PUDDLE_OUTLINE, outline_texels=FX_SCALE * 0.75,
                                  bevel_texels=FX_SCALE * 1.5, border_is_outside=False)


def build_puddle_inside(seed: int) -> Pixels:
    """A block inside a puddle: solid soap with soft lighter swirls and a few glints; tiles seamlessly."""
    rng = random.Random(seed)
    swirl = [(PeriodicNoise(rng, cells), weight) for cells, weight in NOISE_OCTAVES]
    hue = [(PeriodicNoise(rng, cells), weight) for cells, weight in NOISE_OCTAVES]
    canvas = Canvas(PUDDLE_TEXTURE_SIZE * FX_SCALE)
    size = canvas.size
    for y in range(size):
        for x in range(size):
            u, v = (x + 0.5) / size, (y + 0.5) / size
            level = fractal_noise(swirl, u, v)
            if level > PUDDLE_GLINT_LEVEL:
                canvas.set(x, y, (250, 254, 255, 240))
                continue
            # Painted swirls: a soft rise into the lighter soap instead of a hard step.
            light = 0.15 * level + 0.45 * smoothstep(min(1.0, max(0.0, (level - PUDDLE_SWIRL_LEVEL + 0.04) / 0.08)))
            canvas.set(x, y, (*soap_colour(fractal_noise(hue, u, v) * 2.0, light), PUDDLE_ALPHA))
    return canvas.pixels


def build_puddle_blot(seed: int) -> Pixels:
    """A block at the edge of a puddle: one cartoon blot with a wavy edge, splash rays and droplets.

    The shape is a polar outline (base radius plus a few sine waves and narrow rays) centred in the tile,
    and small round droplets scattered around it, all kept inside the tile.
    """
    rng = random.Random(seed)
    size = PUDDLE_TEXTURE_SIZE
    centre = size / 2
    limit = centre - BLOT_MARGIN
    radius = BLOT_MIN_RADIUS + rng.random() * BLOT_RADIUS_JITTER
    waves = [(k, rng.uniform(-BLOT_WAVE_STRENGTH, BLOT_WAVE_STRENGTH), rng.uniform(0, 2 * math.pi)) for k in BLOT_WAVES]
    rays = [rng.uniform(0, 2 * math.pi) for _ in range(BLOT_MIN_RAYS + rng.randrange(BLOT_EXTRA_RAYS + 1))]

    def edge(angle: float) -> float:
        """Distance of the blot edge from the centre in the given direction, never past the tile margin."""
        r = radius * (1 + sum(a * math.sin(k * angle + phase) for k, a, phase in waves))
        for ray in rays:
            gap = abs(math.atan2(math.sin(angle - ray), math.cos(angle - ray)))
            if gap < BLOT_RAY_WIDTH:
                r += radius * BLOT_RAY_LENGTH * (1 - gap / BLOT_RAY_WIDTH)
        return min(r, limit)

    drops: list[tuple[float, float, float]] = []
    for _ in range(BLOT_MIN_DROPS + rng.randrange(BLOT_EXTRA_DROPS + 1)):
        angle = rng.uniform(0, 2 * math.pi)
        drop_radius = BLOT_DROP_MIN_RADIUS + rng.random() * BLOT_DROP_RADIUS_JITTER
        distance = rng.uniform(edge(angle) + drop_radius + 1.0, limit - drop_radius)
        if distance + drop_radius <= limit:
            drops.append((centre + math.cos(angle) * distance, centre + math.sin(angle) * distance, drop_radius))

    def inside(px: float, py: float) -> bool:
        dx, dy = px - centre, py - centre
        if math.hypot(dx, dy) <= edge(math.atan2(dy, dx)):
            return True
        return any(math.hypot(px - x, py - y) <= r for x, y, r in drops)

    canvas = Canvas(size * FX_SCALE)
    sheen = rng.random()
    for y in range(canvas.size):
        for x in range(canvas.size):
            px, py = (x + 0.5) / FX_SCALE, (y + 0.5) / FX_SCALE
            if not inside(px, py):
                continue
            # Lighter towards the upper left, like the bubbles.
            light = max(0.0, 0.35 - ((px - centre) + (py - centre)) / (4 * radius))
            canvas.set(x, y, (*soap_colour(sheen + (px + py) / (4 * size), light), PUDDLE_ALPHA))
    pixels = art_style.shade_shape(canvas.pixels, PUDDLE_OUTLINE, outline_texels=FX_SCALE * 0.75,
                                    bevel_texels=FX_SCALE * 1.5)
    art_style.gloss_spot(pixels, (centre - radius * 0.4) * FX_SCALE, (centre - radius * 0.45) * FX_SCALE,
                          radius * 0.28 * FX_SCALE, radius * 0.16 * FX_SCALE)
    return pixels


# Accessory bag icons: a cartoon soap pouch tied with a pink string that swells over FILL_STAGES + 1 stages,
# with accessories peeking out and sparkles once it is full. Mirrors AccessoryBagItem.FILL_STAGES.
BAG_FILL_STAGES = 5
BAG_DARK: RGB = (70, 44, 30)
BAG_LIGHT: RGB = (176, 124, 84)
BAG_RIM: RGB = (226, 218, 240)
BAG_OUTLINE: RGBA = (20, 36, 58, 255)
BAG_STRING: RGBA = (150, 90, 210, 255)
BAG_STRING_DARK: RGBA = (96, 50, 150, 255)
BAG_RUFFLE: RGBA = (226, 218, 240, 255)
BAG_GOLD: RGBA = (255, 206, 74, 255)
BAG_GOLD_DARK: RGBA = (196, 140, 30, 255)
BAG_GEM: RGBA = (188, 168, 255, 255)
BAG_CRYSTAL: RGBA = (113, 229, 232, 255)


def build_accessory_bag(stage: int) -> Pixels:
    """Icon of the accessory bag at fill ``stage`` (0 = empty and flat .. BAG_FILL_STAGES = stuffed).

    Raises:
        ValueError: if the stage is out of range.
    """
    if not 0 <= stage <= BAG_FILL_STAGES:
        raise ValueError(f"bag stage must be within 0..{BAG_FILL_STAGES}, got {stage}")
    canvas = Canvas(BUBBLE_TEXTURE_SIZE)
    fill = stage / BAG_FILL_STAGES
    center_x = 16.0
    half_width = 8.0 + 6.0 * fill
    half_height = 5.5 + 5.0 * fill
    bottom = 29.5
    center_y = bottom - half_height
    body_top = center_y - half_height

    # Body: a squashed ball, shaded towards the lower right, with a rainbow-pink film along its rim.
    for y in range(BUBBLE_TEXTURE_SIZE):
        for x in range(BUBBLE_TEXTURE_SIZE):
            nx = (x + 0.5 - center_x) / half_width
            ny = (y + 0.5 - center_y) / half_height
            # The bottom is a little flatter than the top: it sits on the ground.
            if ny > 0:
                ny *= 1.15
            distance = nx * nx + ny * ny
            if distance > 1.0:
                continue
            light = 0.55 - 0.45 * nx - 0.4 * ny
            shade = lerp_color((*BAG_DARK, 255), (*BAG_LIGHT, 255), light)
            if distance > 0.72:
                shade = lerp_color(shade, (*BAG_RIM, 255), (distance - 0.72) * 1.4)
            canvas.set(x, y, shade)
    # Gathers running up to the neck.
    for offset in (-3, 0, 3):
        for y in range(round(body_top) + 1, round(body_top + half_height * 0.6)):
            x = round(center_x + offset * (1.0 + (y - body_top) / 6.0))
            if canvas.is_opaque(x, y):
                canvas.set(x, y, lerp_color(canvas.pixels[y][x], (*BAG_DARK, 255), 0.45))

    # Neck, string band with a bow, and the ruffled opening above it.
    neck_half = 2 + round(fill)
    neck_top = max(8, round(body_top) - 4)
    canvas.rect(round(center_x) - neck_half, neck_top, round(center_x) + neck_half - 1, round(body_top) + 1,
                (*BAG_DARK, 255))
    ruffle_half = neck_half + 2
    canvas.rect(round(center_x) - ruffle_half, neck_top - 2, round(center_x) + ruffle_half - 1, neck_top - 1,
                BAG_RUFFLE)
    band_y = neck_top + 1
    canvas.rect(round(center_x) - neck_half - 1, band_y, round(center_x) + neck_half, band_y + 1, BAG_STRING)
    knot_x = round(center_x) + neck_half + 1
    canvas.rect(knot_x, band_y - 1, knot_x + 1, band_y, BAG_STRING)
    canvas.rect(knot_x + 1, band_y + 1, knot_x + 2, band_y + 2, BAG_STRING_DARK)
    canvas.set(knot_x + 2, band_y + 3, BAG_STRING)

    # Accessories peeking out of the opening as it fills.
    top = neck_top - 3
    if stage >= 2:
        for x, y in ((11, top), (12, top - 1), (13, top - 1), (14, top), (11, top + 1), (14, top + 1)):
            canvas.set(x, y, BAG_GOLD)
        canvas.set(12, top - 2, BAG_GEM)
    if stage >= 3:
        canvas.rect(18, top - 1, 19, top + 1, BAG_GEM)
        canvas.set(19, top - 2, WHITE)
    if stage >= 4:
        canvas.rect(15, top - 3, 16, top + 1, BAG_CRYSTAL)
        canvas.set(15, top - 4, BAG_CRYSTAL)

    # A bubble clasp on the front.
    canvas.draw_soap_bubble(center_x + 0.5, center_y + 1.0, 2.0 + 1.5 * fill, 1.2, 255, 255)
    canvas.add_outline(BAG_OUTLINE)
    # Glare on the body, drawn after the outline so it stays inside.
    glare_x = round(center_x - half_width * 0.5)
    glare_y = round(center_y - half_height * 0.45)
    canvas.set(glare_x, glare_y, WHITE)
    canvas.set(glare_x + 1, glare_y, WHITE)
    canvas.set(glare_x, glare_y + 1, WHITE)

    if stage >= 4:
        for x, y in ((3, 8), (28, 12), (26, 4)):
            for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
                canvas.set(x + dx, y + dy, WHITE if (dx, dy) == (0, 0) else (*BAG_LIGHT, 200))
    if stage >= BAG_FILL_STAGES:
        canvas.draw_soap_bubble(5.5, 3.5, 2.5, 1.0, 230, 60)
        canvas.draw_soap_bubble(27.5, 23.5, 2.0, 1.0, 230, 60)
    return canvas.pixels


# Empty-slot icons of the eight accessory equipment slots: pale outlines in the slot's 16x16 square,
# like the vanilla empty armour slot icons. Names match AccessorySlotType ids.
SLOT_ICON_COLOR: RGBA = (168, 243, 255, 150)
SLOT_ICON_ACCENT: RGBA = (244, 181, 232, 170)


def _ring(canvas: Canvas, cx: float, cy: float, rx: float, ry: float, color: RGBA) -> None:
    """A one pixel ellipse outline."""
    for y in range(canvas.size):
        for x in range(canvas.size):
            nx = (x + 0.5 - cx) / rx
            ny = (y + 0.5 - cy) / ry
            if abs(math.hypot(nx, ny) - 1.0) < 0.5 / min(rx, ry) + 0.08:
                canvas.set(x, y, color)


def build_slot_icon(slot: str) -> Pixels:
    """Pale icon shown in an empty accessory equipment slot.

    Raises:
        ValueError: for an unknown slot name.
    """
    canvas = Canvas(SIZE)
    c, a = SLOT_ICON_COLOR, SLOT_ICON_ACCENT
    if slot == "head":
        # A crystal tiara.
        canvas.rect(3, 10, 12, 11, c)
        for x, height in ((4, 2), (7, 4), (8, 5), (11, 2)):
            canvas.rect(x, 10 - height, x, 9, c)
        canvas.rect(7, 4, 8, 4, a)
    elif slot == "neck":
        # A chain with an amulet.
        for i in range(6):
            canvas.set(2 + i, 2 + i, c)
            canvas.set(13 - i, 2 + i, c)
        _ring(canvas, 8.0, 11.0, 3.0, 3.0, c)
        canvas.rect(7, 10, 8, 11, a)
    elif slot == "chest":
        # A drop-shaped pendant on a short string.
        canvas.rect(7, 1, 8, 4, c)
        for y in range(5, 14):
            half = min(y - 5, 13 - y) * 0.7 + 0.5
            canvas.set(round(7.5 - half), y, c)
            canvas.set(round(7.5 + half), y, c)
        canvas.rect(7, 9, 8, 10, a)
    elif slot == "back":
        # A pair of bubble wings.
        _ring(canvas, 4.5, 7.0, 3.5, 5.0, c)
        _ring(canvas, 11.5, 7.0, 3.5, 5.0, c)
        canvas.rect(7, 5, 8, 11, a)
    elif slot in ("left_hand", "right_hand"):
        # A bracelet with its gem on the side of that hand.
        _ring(canvas, 8.0, 8.0, 6.0, 3.5, c)
        gem_x = 2 if slot == "left_hand" else 12
        canvas.rect(gem_x, 7, gem_x + 1, 8, a)
    elif slot == "finger":
        # A ring with a gem.
        _ring(canvas, 8.0, 10.0, 4.0, 4.0, c)
        canvas.rect(7, 3, 8, 5, a)
        canvas.set(6, 4, a)
        canvas.set(9, 4, a)
    elif slot == "special":
        # A four-pointed sparkle inside a bubble.
        _ring(canvas, 8.0, 8.0, 6.5, 6.5, c)
        canvas.rect(7, 4, 8, 11, a)
        canvas.rect(4, 7, 11, 8, a)
        canvas.rect(6, 6, 9, 9, a)
    else:
        raise ValueError(f"unknown accessory slot {slot!r}")
    return canvas.pixels


ACCESSORY_SLOTS = ("head", "neck", "chest", "back", "left_hand", "right_hand", "finger", "special")


# Amulets (16x16): RPG jewellery. The chain and setting show the rarity (silver with green, blue or violet
# studs for uncommon, rare and epic; gold and amber for legendary; mother-of-pearl for mythic); the cut gem in the
# middle shows what the amulet does.
SILVER_LIGHT: RGBA = (236, 240, 248, 255)
SILVER_DARK: RGBA = (140, 150, 170, 255)
GOLD_LIGHT: RGBA = (255, 222, 120, 255)
GOLD_DARK: RGBA = (184, 124, 36, 255)
PEARL_LIGHT: RGBA = (255, 250, 246, 255)
PEARL_DARK: RGBA = (196, 184, 214, 255)
RARITY_STUDS: dict[str, RGBA] = {
    "uncommon": (90, 210, 110, 255), "rare": (70, 140, 240, 255), "epic": (170, 100, 240, 255),
    "legendary": (255, 170, 50, 255), "mythic": (255, 150, 220, 255),
}
AMULET_RARITY = {"swiftness": "uncommon", "endurance": "rare", "strength": "rare", "growth": "epic",
                 "wind": "legendary", "rainbow": "mythic"}


def _metal(rarity: str) -> tuple[RGBA, RGBA]:
    """Light and dark tones of the chain and setting metal of a rarity."""
    if rarity == "legendary":
        return GOLD_LIGHT, GOLD_DARK
    if rarity == "mythic":
        return PEARL_LIGHT, PEARL_DARK
    return SILVER_LIGHT, SILVER_DARK


def _amulet_chain(canvas: Canvas, rarity: str) -> None:
    """The chain: two strands of alternating links from the top corners down to the pendant's bail."""
    light, dark = _metal(rarity)
    for i in range(6):
        color = light if i % 2 == 0 else dark
        canvas.set(2 + i, 1 + i, color)
        canvas.set(13 - i, 1 + i, color)
    canvas.set(7, 6, light)
    canvas.set(8, 6, light)


def _setting(canvas: Canvas, rarity: str, cx: float, cy: float, radius: float) -> None:
    """A round metal bezel (lit at the top left) with four rarity-coloured studs."""
    light, dark = _metal(rarity)
    for y in range(canvas.size):
        for x in range(canvas.size):
            distance = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
            if radius - 1.1 <= distance <= radius:
                lit = (x + 0.5 - cx) + (y + 0.5 - cy) < 0
                canvas.set(x, y, light if lit else dark)
    stud = RARITY_STUDS[rarity]
    for dx, dy in ((0, -1), (1, 0), (0, 1), (-1, 0)):
        canvas.set(round(cx - 0.5 + dx * (radius - 0.5)), round(cy - 0.5 + dy * (radius - 0.5)), stud)


def _gem(canvas: Canvas, cx: float, cy: float, radius: float, light: RGBA, base: RGBA, dark: RGBA) -> None:
    """A cut gem: lit facet at the top left, deep facet at the bottom right, a white glint."""
    for y in range(canvas.size):
        for x in range(canvas.size):
            dx, dy = x + 0.5 - cx, y + 0.5 - cy
            if math.hypot(dx, dy) <= radius:
                facet = dx + dy
                canvas.set(x, y, light if facet < -radius * 0.6 else dark if facet > radius * 0.7 else base)
    canvas.set(round(cx - radius * 0.55 - 0.5), round(cy - radius * 0.55 - 0.5), WHITE)


def build_amulet(kind: str) -> Pixels:
    """Icon of an amulet: ``growth``, ``endurance``, ``rainbow``, ``wind``, ``strength`` or ``swiftness``.

    Raises:
        ValueError: for an unknown kind.
    """
    if kind not in AMULET_RARITY:
        raise ValueError(f"unknown amulet kind {kind!r}")
    rarity = AMULET_RARITY[kind]
    canvas = Canvas(SIZE)
    _amulet_chain(canvas, rarity)
    cx, cy = 8.0, 11.0
    if kind == "endurance":
        # A silver kite shield with a sapphire heart.
        light, dark = _metal(rarity)
        for y in range(7, 15):
            half = 4 if y < 11 else 4 - (y - 10)
            for x in range(8 - half, 8 + half):
                edge = x in (8 - half, 8 + half - 1) or y == 7
                canvas.set(x, y, dark if edge else light)
        _gem(canvas, 8.0, 10.0, 1.8, (180, 220, 255, 255), (60, 120, 230, 255), (24, 50, 140, 255))
        canvas.set(5, 8, RARITY_STUDS[rarity])
        canvas.set(10, 8, RARITY_STUDS[rarity])
    elif kind == "growth":
        # An amethyst holding a soap bubble, with a little bubble beside the setting.
        _setting(canvas, rarity, cx, cy, 4.2)
        _gem(canvas, cx, cy, 3.1, (220, 190, 255, 255), (150, 90, 230, 255), (80, 40, 150, 255))
        canvas.draw_soap_bubble(13.2, 7.8, 1.5, 1.0, 255, 80)
    elif kind == "rainbow":
        # A mother-of-pearl setting round a rainbow soap opal.
        _setting(canvas, rarity, cx, cy, 4.5)
        canvas.draw_soap_bubble(cx, cy, 3.4, 1.6, 255, 200)
        canvas.set(6, 9, WHITE)
    elif kind == "strength":
        # A ruby with a golden flame inside.
        _setting(canvas, rarity, cx, cy, 4.2)
        _gem(canvas, cx, cy, 3.1, (255, 170, 150, 255), (220, 60, 50, 255), (130, 20, 30, 255))
        for x, y in ((8, 10), (7, 11), (8, 11), (8, 12)):
            canvas.set(x, y, (255, 206, 74, 255))
    elif kind == "swiftness":
        # A peridot with a lightning streak.
        _setting(canvas, rarity, cx, cy, 4.2)
        _gem(canvas, cx, cy, 3.1, (220, 255, 190, 255), (150, 220, 90, 255), (70, 140, 40, 255))
        for x, y in ((9, 9), (8, 10), (7, 11), (8, 11), (7, 12)):
            canvas.set(x, y, (255, 246, 170, 255))
    else:
        # Wind: a golden setting round a turquoise disc with a white swirl.
        _setting(canvas, rarity, cx, cy, 4.5)
        _gem(canvas, cx, cy, 3.4, (190, 250, 250, 255), (90, 210, 220, 255), (30, 130, 150, 255))
        for x, y in ((8, 9), (9, 10), (9, 11), (8, 12), (7, 11), (7, 10)):
            canvas.set(x, y, WHITE)
    canvas.add_outline(OUTLINE)
    return canvas.pixels


AMULETS = {
    "amulet_of_growth": "growth",
    "amulet_of_endurance": "endurance",
    "rainbow_amulet": "rainbow",
    "wind_amulet": "wind",
    "amulet_of_strength": "strength",
    "amulet_of_swiftness": "swiftness",
}


def build_bubble_film() -> Pixels:
    """Plain white texture of the blown bubbles: their colours come from the vertices."""
    canvas = Canvas(SIZE)
    canvas.rect(0, 0, SIZE - 1, SIZE - 1, WHITE)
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
        puddle_fill = build_puddle_inside(PUDDLE_FILL_SEED)
        textures = {
            Path("item") / "bubble_shot.png": build_bubble(),
            Path("item") / "soap_blob.png": build_soap_blob(),
            Path("particle") / "soap_bubble.png": build_soap_particle(),
            Path("particle") / "soap_fog.png": build_soap_fog(),
            Path("entity") / "soap_coat.png": build_soap_coat(),
            Path("entity") / "soap_sheen.png": build_soap_sheen(),
            Path("entity") / "bubble_jellyfish.png": build_jellyfish(),
            Path("entity") / "soap_slug.png": build_slug(),
            Path("entity") / "kamikaze_jellyfish.png": build_kamikaze_jellyfish(),
            Path("entity") / "bubble_jellyfish_eyes.png": build_jellyfish_eyes(kamikaze=False),
            Path("entity") / "kamikaze_jellyfish_eyes.png": build_jellyfish_eyes(kamikaze=True),
            Path("entity") / "soap_slug_eyes.png": build_slug_eyes(),
            Path("item") / "jellyfish_staff.png": art_style.hd_icon(build_jellyfish_staff()),
            Path("item") / "slug_bell.png": art_style.hd_icon(build_slug_bell()),
            Path("gui") / "minion_hud.png": build_minion_hud(),
            Path("mob_effect") / "soaked.png": build_soaked_icon(),
            Path("block") / "soap_puddle_fill.png": puddle_fill,
            **{Path("block") / f"soap_puddle_edge_{variant}.png":
               build_puddle_piece(puddle_fill, puddle_mask(frozenset(), variant * 7 + 3))
               for variant in range(PUDDLE_VARIANTS)},
            Path("block") / "soap_puddle_corridor_ns.png":
                build_puddle_piece(puddle_fill, puddle_mask(frozenset({"north", "south"}), 0)),
            Path("block") / "soap_puddle_corridor_we.png":
                build_puddle_piece(puddle_fill, puddle_mask(frozenset({"west", "east"}), 0)),
            **{Path("block") / f"soap_puddle_thin_{variant}.png": build_puddle_blot(variant * 7 + 2)
               for variant in range(PUDDLE_VARIANTS)},
            **{Path("item") / f"accessory_bag_{stage}.png": art_style.hd_icon(build_accessory_bag(stage))
               for stage in range(BAG_FILL_STAGES + 1)},
            **{Path("item") / f"empty_accessory_slot_{slot}.png": build_slot_icon(slot)
               for slot in ACCESSORY_SLOTS},
            **{Path("item") / f"{name}.png": art_style.hd_icon(build_amulet(kind)) for name, kind in AMULETS.items()},
            Path("entity") / "bubble_film.png": build_bubble_film(),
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
