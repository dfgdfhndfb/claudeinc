"""Pixel-art drawing for the ranger class's flat textures (ammo and material icons, HUD mode icons).

Icons are drawn on a small grid (32 by 32 for ammo, 16 by 16 for HUD marks) with stepped shading (three or four
flat tones per shape, lit from the top left, as ``docs/visual_style.md`` asks of pixel art: no airbrushed
gradients), outlined, then repainted by :func:`art_style.hd_icon` into the mod's painted item style at 64 by 64.

Everything here works on :class:`Icon`, a grid of RGBA pixels with clipped drawing: shapes are tested at pixel
centres, so a disc of radius 3.5 at (16, 16) covers the same pixels every time.
"""

from __future__ import annotations

import json
import math
from pathlib import Path
from typing import Callable, Sequence

import art_style
from visual_style import RANGER_FAMILIES

RGB = tuple[int, int, int]
RGBA = tuple[int, int, int, int]
Pixels = list[list[RGBA]]
Point = tuple[float, float]

TRANSPARENT: RGBA = (0, 0, 0, 0)
WHITE: RGBA = (252, 253, 255, 255)
OUTLINE: RGBA = (28, 30, 42, 255)
"""The outline every icon gets (``art_style.hd_icon`` recolours it to a dark shade of what it borders)."""


# ---------------------------------------------------------------------------------------------------------------
# Colours
# ---------------------------------------------------------------------------------------------------------------

def rgba(colour: RGB | RGBA, alpha: int | None = None) -> RGBA:
    """An RGB or RGBA colour as RGBA, with its alpha replaced if ``alpha`` is given."""
    if len(colour) == 4:
        r, g, b, a = colour  # type: ignore[misc]
    else:
        r, g, b = colour  # type: ignore[misc]
        a = 255
    return (r, g, b, a if alpha is None else max(0, min(255, alpha)))


def lighter(colour: RGBA, amount: float) -> RGBA:
    """The colour lifted towards the style's warm light."""
    return art_style.lit(colour, amount)


def darker(colour: RGBA, amount: float) -> RGBA:
    """The colour pushed towards the style's cool shadow."""
    return art_style.shaded(colour, amount)


def family(name: str) -> tuple[RGBA, RGBA, RGBA, RGBA]:
    """A ranger element family's four tones (deep, body, light, glow) as RGBA.

    Raises:
        KeyError: for an unknown family.
    """
    deep, body, light, glow = RANGER_FAMILIES[name]
    return rgba(deep), rgba(body), rgba(light), rgba(glow)


def tones(base: RGBA, spread: float = 0.35) -> tuple[RGBA, RGBA, RGBA, RGBA]:
    """Four flat tones of one colour for stepped shading: highlight, light, base, shadow."""
    return lighter(base, spread * 1.4), lighter(base, spread * 0.5), base, darker(base, spread)


def film_colour(angle: float, saturation: float = 0.5) -> RGBA:
    """The soap-film rainbow at an angle round a bubble (radians)."""
    return art_style.rainbow(angle / math.tau, saturation, 1.0)


# ---------------------------------------------------------------------------------------------------------------
# The canvas
# ---------------------------------------------------------------------------------------------------------------

class Icon:
    """A square grid of RGBA pixels with clipped drawing (anything outside the grid is ignored)."""

    def __init__(self, size: int) -> None:
        if size <= 0:
            raise ValueError(f"icon size must be positive, got {size}")
        self.size = size
        self.pixels: Pixels = [[TRANSPARENT] * size for _ in range(size)]

    def inside(self, x: int, y: int) -> bool:
        """Whether a pixel lies on the grid."""
        return 0 <= x < self.size and 0 <= y < self.size

    def get(self, x: int, y: int) -> RGBA:
        """A pixel's colour; transparent off the grid."""
        return self.pixels[y][x] if self.inside(x, y) else TRANSPARENT

    def put(self, x: int, y: int, colour: RGBA) -> None:
        """Sets a pixel (ignored off the grid)."""
        if self.inside(x, y):
            self.pixels[y][x] = colour

    def over(self, x: int, y: int, colour: RGBA) -> None:
        """Lays a colour over a pixel by its alpha (a translucent colour tints what is below)."""
        if not self.inside(x, y) or colour[3] == 0:
            return
        below = self.pixels[y][x]
        alpha = colour[3] / 255.0
        if below[3] == 0 or alpha >= 1.0:
            self.pixels[y][x] = colour
            return
        out_alpha = alpha + below[3] / 255.0 * (1.0 - alpha)
        mixed = tuple(round((c * alpha + b * (below[3] / 255.0) * (1.0 - alpha)) / out_alpha)
                      for c, b in zip(colour[:3], below[:3]))
        self.pixels[y][x] = (mixed[0], mixed[1], mixed[2], round(out_alpha * 255))

    def paint(self, shader: Callable[[float, float], RGBA | None], blend: bool = False) -> None:
        """Calls ``shader`` with every pixel centre; a colour it returns is set (or laid over, with ``blend``)."""
        for y in range(self.size):
            for x in range(self.size):
                colour = shader(x + 0.5, y + 0.5)
                if colour is not None:
                    if blend:
                        self.over(x, y, colour)
                    else:
                        self.put(x, y, colour)

    def outline(self, colour: RGBA = OUTLINE) -> None:
        """Surrounds everything drawn with a one pixel outline (four-connected)."""
        border = [(x, y) for y in range(self.size) for x in range(self.size)
                  if self.pixels[y][x][3] == 0 and any(self.get(x + dx, y + dy)[3] > 0
                                                      for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))]
        for x, y in border:
            self.pixels[y][x] = colour

    def shift(self, dx: int, dy: int) -> None:
        """Moves the whole drawing by whole pixels (what leaves the grid is lost)."""
        moved: Pixels = [[TRANSPARENT] * self.size for _ in range(self.size)]
        for y in range(self.size):
            for x in range(self.size):
                if self.inside(x + dx, y + dy):
                    moved[y + dy][x + dx] = self.pixels[y][x]
        self.pixels = moved


# ---------------------------------------------------------------------------------------------------------------
# Shapes
# ---------------------------------------------------------------------------------------------------------------

def disc(icon: Icon, cx: float, cy: float, radius: float, colour: RGBA, blend: bool = False) -> None:
    """A flat filled circle."""
    icon.paint(lambda x, y: colour if math.hypot(x - cx, y - cy) <= radius else None, blend)


def ellipse(icon: Icon, cx: float, cy: float, rx: float, ry: float, colour: RGBA, angle: float = 0.0,
            blend: bool = False) -> None:
    """A flat filled ellipse, its x axis turned by ``angle`` radians."""
    cos_a, sin_a = math.cos(angle), math.sin(angle)

    def shader(x: float, y: float) -> RGBA | None:
        dx, dy = x - cx, y - cy
        u = (dx * cos_a + dy * sin_a) / rx
        v = (-dx * sin_a + dy * cos_a) / ry
        return colour if u * u + v * v <= 1.0 else None

    icon.paint(shader, blend)


def ring(icon: Icon, cx: float, cy: float, radius: float, width: float, colour: RGBA | Callable[[float], RGBA],
         blend: bool = False, ry: float | None = None, angle: float = 0.0,
         arc: tuple[float, float] | None = None) -> None:
    """A ring (or elliptical ring with ``ry``, turned by ``angle``) of ``width`` pixels; ``colour`` may be a function
    of the angle round the ring. ``arc`` keeps only angles between its two bounds (radians, -pi..pi)."""
    ry = radius if ry is None else ry
    cos_a, sin_a = math.cos(angle), math.sin(angle)

    def shader(x: float, y: float) -> RGBA | None:
        dx, dy = x - cx, y - cy
        u = dx * cos_a + dy * sin_a
        v = -dx * sin_a + dy * cos_a
        scaled = math.hypot(u, v * radius / ry)
        if abs(scaled - radius) > width / 2.0:
            return None
        theta = math.atan2(v, u)
        if arc is not None and not arc[0] <= theta <= arc[1]:
            return None
        return colour(theta) if callable(colour) else colour

    icon.paint(shader, blend)


def line(icon: Icon, start: Point, end: Point, colour: RGBA, width: float = 1.0, blend: bool = False) -> None:
    """A straight stroke ``width`` pixels thick with round ends."""
    (x0, y0), (x1, y1) = start, end
    length_sq = (x1 - x0) ** 2 + (y1 - y0) ** 2
    reach = max(0.5, width / 2.0)

    def shader(x: float, y: float) -> RGBA | None:
        t = 0.0 if length_sq == 0 else max(0.0, min(1.0, ((x - x0) * (x1 - x0) + (y - y0) * (y1 - y0)) / length_sq))
        return colour if math.hypot(x - (x0 + (x1 - x0) * t), y - (y0 + (y1 - y0) * t)) <= reach else None

    icon.paint(shader, blend)


def polyline(icon: Icon, points: Sequence[Point], colour: RGBA, width: float = 1.0) -> None:
    """Strokes joined end to end."""
    for start, end in zip(points, points[1:]):
        line(icon, start, end, colour, width)


def polygon(icon: Icon, points: Sequence[Point], colour: RGBA | Callable[[float, float], RGBA],
            blend: bool = False) -> None:
    """A filled polygon (even-odd rule); ``colour`` may be a function of the pixel centre."""

    def contains(x: float, y: float) -> bool:
        inside = False
        for (ax, ay), (bx, by) in zip(points, list(points[1:]) + [points[0]]):
            if (ay > y) != (by > y) and x < ax + (y - ay) * (bx - ax) / (by - ay):
                inside = not inside
        return inside

    icon.paint(lambda x, y: (colour(x, y) if callable(colour) else colour) if contains(x, y) else None, blend)


def ball(icon: Icon, cx: float, cy: float, radius: float, base: RGBA, ry: float | None = None,
         spec: bool = True) -> None:
    """A shaded ball (or ellipsoid with ``ry``) in four flat tones lit from the top left, with a one pixel
    specular dot."""
    highlight, light, body, shadow = tones(base)
    ry = radius if ry is None else ry

    def shader(x: float, y: float) -> RGBA | None:
        dx, dy = (x - cx) / radius, (y - cy) / ry
        distance = math.hypot(dx, dy)
        if distance > 1.0:
            return None
        facing = -(dx + dy) / math.sqrt(2.0)
        if facing > 0.42 and distance < 0.8:
            return highlight
        if facing > 0.0:
            return light
        if facing > -0.5 or distance < 0.55:
            return body
        return shadow

    icon.paint(shader)
    if spec:
        icon.put(int(cx - radius * 0.45), int(cy - ry * 0.45), rgba(WHITE, base[3]))


def bubble(icon: Icon, cx: float, cy: float, radius: float, tint: RGBA, rim: Callable[[float], RGBA] | None = None,
           fill_alpha: int = 80, rim_width: float = 1.6, glint: bool = True) -> None:
    """A soap bubble: a bright rim (``rim`` colours it by angle; default: the tint lit at the top left and darker
    at the bottom right), an almost clear tinted inside, and a white glint arc at the top left."""
    light_tint, _, _, dark_tint = tones(rgba(tint, 255))

    def default_rim(theta: float) -> RGBA:
        facing = -math.cos(theta - math.radians(-135))
        return light_tint if facing < -0.2 else (tint if facing < 0.5 else dark_tint)

    rim_colour = rim or default_rim
    disc(icon, cx, cy, radius - rim_width * 0.5, rgba(tint, fill_alpha), blend=True)
    ring(icon, cx, cy, radius - rim_width / 2.0, rim_width, lambda theta: rgba(rim_colour(theta), 255))
    if glint and radius >= 3.0:
        ring(icon, cx, cy, radius * 0.62, 1.0, rgba(WHITE, 230), arc=(math.radians(-165), math.radians(-105)))
        icon.put(int(cx - radius * 0.32), int(cy - radius * 0.52), rgba(WHITE, 240))


def star(icon: Icon, cx: float, cy: float, outer: float, inner: float, colour: RGBA | Callable[[float, float], RGBA],
         points: int = 4, angle: float = -math.pi / 2) -> None:
    """A filled star with ``points`` tips."""
    vertices = []
    for index in range(points * 2):
        radius = outer if index % 2 == 0 else inner
        theta = angle + index * math.pi / points
        vertices.append((cx + math.cos(theta) * radius, cy + math.sin(theta) * radius))
    polygon(icon, vertices, colour)


def rotated_rect(cx: float, cy: float, length: float, width: float, angle: float) -> list[Point]:
    """The corners of a rectangle centred at (cx, cy), ``length`` along ``angle`` (radians) and ``width`` across."""
    ux, uy = math.cos(angle), math.sin(angle)
    vx, vy = -uy, ux
    hl, hw = length / 2.0, width / 2.0
    return [(cx + ux * hl + vx * hw, cy + uy * hl + vy * hw), (cx - ux * hl + vx * hw, cy - uy * hl + vy * hw),
            (cx - ux * hl - vx * hw, cy - uy * hl - vy * hw), (cx + ux * hl - vx * hw, cy + uy * hl - vy * hw)]


def banded(start: Point, end: Point, bands: Sequence[tuple[float, RGBA]], width: float) -> Callable[[float, float],
                                                                                                  RGBA]:
    """A shader colouring a long shape by where along ``start``-``end`` a pixel lies and which side of the axis it
    is on: ``bands`` are (until fraction, colour) in order; the upper-left side is lit, the lower-right shaded."""
    (x0, y0), (x1, y1) = start, end
    length = math.hypot(x1 - x0, y1 - y0)
    ux, uy = (x1 - x0) / length, (y1 - y0) / length

    def shader(x: float, y: float) -> RGBA:
        t = ((x - x0) * ux + (y - y0) * uy) / length
        side = (x - x0) * -uy + (y - y0) * ux
        colour = bands[-1][1]
        for until, band_colour in bands:
            if t <= until:
                colour = band_colour
                break
        if side < -width * 0.18:
            return lighter(colour, 0.25)
        if side > width * 0.22:
            return darker(colour, 0.25)
        return colour

    return shader


def sparkle(icon: Icon, x: int, y: int, colour: RGBA, big: bool = False) -> None:
    """A tiny plus-shaped sparkle (a single pixel, or a plus of five with ``big``)."""
    icon.put(x, y, colour)
    if big:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            icon.put(x + dx, y + dy, rgba(colour, max(120, colour[3] - 60)))


# ---------------------------------------------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------------------------------------------

def finish(icon: Icon, scale: int) -> Pixels:
    """Outlines the icon and repaints it in the mod's painted item style at ``scale`` texels per pixel."""
    icon.outline()
    return art_style.hd_icon(icon.pixels, scale)


def stack_frames(frames: Sequence[Pixels]) -> Pixels:
    """Animation frames one under another, first on top (the layout of a Minecraft animated texture).

    Raises:
        ValueError: if there are no frames or they differ in size.
    """
    if not frames:
        raise ValueError("an animation needs at least one frame")
    width, height = len(frames[0][0]), len(frames[0])
    if any(len(frame) != height or len(frame[0]) != width for frame in frames):
        raise ValueError("animation frames differ in size")
    return [row for frame in frames for row in frame]


def write_mcmeta(path: Path, frametime: int, interpolate: bool = False) -> None:
    """Writes the ``.png.mcmeta`` of an animated texture.

    Raises:
        ValueError: if ``frametime`` is below 1 tick.
        OSError: if the file cannot be written.
    """
    if frametime < 1:
        raise ValueError(f"frametime must be at least one tick, got {frametime}")
    animation: dict[str, object] = {"frametime": frametime}
    if interpolate:
        animation["interpolate"] = True
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps({"animation": animation}, indent=2) + "\n", encoding="utf-8")
