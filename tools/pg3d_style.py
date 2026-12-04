"""Hand-painted, high-contrast texture style shared by all texture generators (minions, weapons, armour).

The look follows the textures of toy shooters like Pixel Gun 3D: rich saturated colours; shading painted in
clear steps instead of smooth gradients; a bright rim light along the top and left edges and a shadow along
the bottom and right; a coloured dark outline around every part; stylised specular streaks and sparkles on
metal, glass and gems; clean surfaces without noise.

Two entry points:

* :func:`paint_face` paints one box face of a model texture in place (UV layout untouched);
* :func:`restyle_icon` repaints a finished item icon: same silhouette and colours, re-shaded in this style.
"""

from __future__ import annotations

import colorsys
from typing import Protocol

RGBA = tuple[int, int, int, int]
Palette = tuple[RGBA, RGBA, RGBA, RGBA]
Pixels = list[list[RGBA]]

FINISHES = ("matte", "metal", "glass", "wood", "gem")

SATURATION_BOOST = 1.35
HIGHLIGHT: RGBA = (255, 255, 255, 255)
GLASS_ALPHA_LIMIT = 230
"""Palettes whose base is more see-through than this are painted as glass."""

ICON_LEVELS = 5
"""Brightness steps an icon is posterised to."""
ICON_RIM_LIGHT = 0.32
ICON_RIM_SHADE = 0.3
ICON_OUTLINE_DARKEN = 0.1


class Paintable(Protocol):
    """A canvas that can set one pixel."""

    def set(self, x: int, y: int, color: RGBA) -> None:
        """Set one pixel."""


def _clamp(value: float) -> int:
    return max(0, min(255, round(value)))


def mix(start: RGBA, end: RGBA, amount: float) -> RGBA:
    """Linear mix of two colours, alpha included; ``amount`` is clamped to 0..1."""
    t = max(0.0, min(1.0, amount))
    return tuple(_clamp(a + (b - a) * t) for a, b in zip(start, end))  # type: ignore[return-value]


def saturate(color: RGBA, factor: float = SATURATION_BOOST, value_shift: float = 0.0) -> RGBA:
    """The colour with its saturation multiplied and its brightness shifted (HSV), alpha kept."""
    r, g, b, a = color
    h, s, v = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)
    s = min(1.0, s * factor)
    v = max(0.0, min(1.0, v + value_shift))
    nr, ng, nb = colorsys.hsv_to_rgb(h, s, v)
    return (_clamp(nr * 255), _clamp(ng * 255), _clamp(nb * 255), a)


def vivid(palette: Palette) -> Palette:
    """A palette pushed to the style: brighter lights, more saturated bases, deeper coloured shadows/outlines."""
    light, base, dark, outline = palette
    return (
        saturate(light, 1.15, 0.04),
        saturate(base, SATURATION_BOOST),
        saturate(dark, SATURATION_BOOST + 0.1, -0.06),
        saturate(outline, SATURATION_BOOST + 0.2, -0.12),
    )


def finish_for(palette: Palette) -> str:
    """The finish a palette implies when none is given: glass if see-through, else matte."""
    return "glass" if palette[1][3] < GLASS_ALPHA_LIMIT else "matte"


def paint_face(canvas: Paintable, left: int, top: int, width: int, height: int, palette: Palette,
               finish: str | None = None) -> None:
    """Paint one face of a model box in the style.

    The face gets three clear tone bands (lit top, base, shaded bottom), a bright rim along its top and left,
    a shadow rim along its bottom and right, a coloured outline, and the finish's details: specular streaks on
    metal, reflections on glass, grain on wood, facets on gems. Faces too small for all that get a lit top half
    and a shaded bottom half.

    Raises:
        ValueError: for an unknown finish or a negative size.
    """
    if width < 0 or height < 0:
        raise ValueError(f"face size must not be negative, got {width}x{height}")
    if width == 0 or height == 0:
        return
    finish = finish or finish_for(palette)
    if finish not in FINISHES:
        raise ValueError(f"unknown finish {finish!r}")
    light, base, dark, outline = vivid(palette)
    lit = mix(base, light, 0.55)
    shaded = mix(base, dark, 0.6)

    if width < 3 or height < 3:
        for y in range(height):
            for x in range(width):
                canvas.set(left + x, top + y, lit if y < (height + 1) // 2 else shaded)
        return

    lit_rows = max(1, round(height * 0.3))
    shaded_rows = max(1, round(height * 0.25))
    for y in range(height):
        tone = lit if y < lit_rows else shaded if y >= height - shaded_rows else base
        for x in range(width):
            canvas.set(left + x, top + y, tone)

    if finish == "gem":
        _paint_gem(canvas, left, top, width, height, light, base, dark)
    elif finish == "wood":
        _paint_wood(canvas, left, top, width, height, dark, lit_rows)

    # Rim light on the top and left inside the outline, shadow rim on the bottom and right.
    for x in range(1, width - 1):
        canvas.set(left + x, top + 1, light)
        canvas.set(left + x, top + height - 2, dark)
    for y in range(1, height - 1):
        canvas.set(left + 1, top + y, mix(light, lit, 0.3))
        canvas.set(left + width - 2, top + y, dark)

    if finish in ("metal", "glass"):
        _paint_streaks(canvas, left, top, width, height, light, glass=finish == "glass")

    for x in range(width):
        canvas.set(left + x, top, outline)
        canvas.set(left + x, top + height - 1, outline)
    for y in range(height):
        canvas.set(left, top + y, outline)
        canvas.set(left + width - 1, top + y, outline)

    if width >= 5 and height >= 5:
        canvas.set(left + 2, top + 2, HIGHLIGHT if finish != "glass" else (255, 255, 255, 235))


def _paint_streaks(canvas: Paintable, left: int, top: int, width: int, height: int, light: RGBA,
                   glass: bool) -> None:
    """Stylised specular streaks: a broad diagonal one near the top left and a thin one beside it."""
    streak = (255, 255, 255, 235) if glass else mix(light, HIGHLIGHT, 0.6)
    offset = max(2, min(width, height) // 3)
    for y in range(2, height - 2):
        for x in range(2, width - 2):
            diagonal = x + y
            if diagonal in (offset + 1, offset + 2) or (glass and diagonal == offset + 5):
                canvas.set(left + x, top + y, streak)
            elif not glass and diagonal == offset + 4 and width >= 8:
                canvas.set(left + x, top + y, mix(light, HIGHLIGHT, 0.3))


def _paint_wood(canvas: Paintable, left: int, top: int, width: int, height: int, dark: RGBA, lit_rows: int) -> None:
    """Clean horizontal grain lines every few rows, broken now and then."""
    grain = mix(dark, (0, 0, 0, dark[3]), 0.1)
    for y in range(lit_rows + 1, height - 2, 3):
        for x in range(2, width - 2):
            if (x + y * 3) % 7 != 0:
                canvas.set(left + x, top + y, grain)


def _paint_gem(canvas: Paintable, left: int, top: int, width: int, height: int, light: RGBA, base: RGBA,
               dark: RGBA) -> None:
    """Facets: a lit upper-left triangle, a dark lower-right one, the base between."""
    for y in range(height):
        for x in range(width):
            along = x / max(1, width - 1) + y / max(1, height - 1)
            if along < 0.7:
                canvas.set(left + x, top + y, light)
            elif along > 1.35:
                canvas.set(left + x, top + y, dark)
            else:
                canvas.set(left + x, top + y, base)


def _luminance(color: RGBA) -> float:
    r, g, b, _ = color
    return (0.299 * r + 0.587 * g + 0.114 * b) / 255.0


def restyle_icon(pixels: Pixels) -> Pixels:
    """Repaint a finished item icon in the style, keeping its silhouette and colours.

    Colours are saturated and their brightness posterised into a few clear steps (no smooth gradients); the
    edge pixels (touching transparency) become a deeper coloured outline; pixels just inside the outline get a
    rim light on the top and left and a shadow on the bottom and right; the first lit pixel from the top left
    gets a white sparkle. See-through pixels (films, glass) keep their alpha.
    """
    height = len(pixels)
    width = len(pixels[0]) if height else 0

    def opaque(x: int, y: int) -> bool:
        return 0 <= x < width and 0 <= y < height and pixels[y][x][3] > 0

    edge = [[opaque(x, y) and not all(opaque(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
             for x in range(width)] for y in range(height)]

    result: Pixels = [list(row) for row in pixels]
    sparkle_done = False
    for y in range(height):
        for x in range(width):
            color = pixels[y][x]
            if color[3] == 0:
                continue
            if edge[y][x]:
                result[y][x] = saturate(color, SATURATION_BOOST, -ICON_OUTLINE_DARKEN)
                continue
            painted = _posterise(saturate(color))
            lit_side = edge[y - 1][x] if y > 0 else True
            lit_side = lit_side or (edge[y][x - 1] if x > 0 else True)
            shaded_side = edge[y + 1][x] if y + 1 < height else True
            shaded_side = shaded_side or (edge[y][x + 1] if x + 1 < width else True)
            if lit_side and not shaded_side:
                painted = mix(painted, HIGHLIGHT[:3] + (painted[3],), ICON_RIM_LIGHT)
                if not sparkle_done and color[3] == 255:
                    painted = HIGHLIGHT
                    sparkle_done = True
            elif shaded_side and not lit_side:
                painted = mix(painted, (0, 0, 0, painted[3]), ICON_RIM_SHADE)
            result[y][x] = painted
    return result


def _posterise(color: RGBA) -> RGBA:
    """Snap the brightness of a colour to one of a few steps, keeping its hue and saturation."""
    r, g, b, a = color
    h, s, v = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)
    stepped = round(v * (ICON_LEVELS - 1)) / (ICON_LEVELS - 1)
    v = max(0.12, min(1.0, 0.5 * v + 0.5 * stepped))
    nr, ng, nb = colorsys.hsv_to_rgb(h, s, v)
    return (_clamp(nr * 255), _clamp(ng * 255), _clamp(nb * 255), a)
