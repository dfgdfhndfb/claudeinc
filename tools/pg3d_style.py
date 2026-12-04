"""Hand-painted, glossy texture style in the spirit of Pixel Gun 3D, shared by all texture generators.

Textures are painted at ``HD_SCALE`` texels per model pixel, so shading can be smooth like the painted textures
of toy shooters instead of stepping pixel by pixel. Minecraft samples model textures by their UV coordinates,
so a texture ``HD_SCALE`` times bigger fits the same models and UV layouts unchanged.

The look:

* rich saturated colours; a smooth light-to-shadow gradient down every face and a soft glossy highlight, the
  "painted plastic" look;
* chrome-like specular stripes and a dark reflection band on metal; clear glass with white streaks; soft wood
  grain; faceted gems with sparkles;
* a thin coloured outline and a bevel (lit top-left, shaded bottom-right) around every face;
* item icons upscaled with rounded edges, a coloured outline, a puffy bevel and a glossy highlight.

Entry points: :func:`paint_face` (one box face of a model texture), :func:`paint_bubble_face`,
:func:`paint_foam` and :func:`hd_icon` (a finished pixel-art icon, repainted at ``HD_SCALE``).
"""

from __future__ import annotations

import colorsys
import math
from collections import deque
from typing import Callable, Protocol

RGB = tuple[int, int, int]
RGBA = tuple[int, int, int, int]
Palette = tuple[RGBA, RGBA, RGBA, RGBA]
Pixels = list[list[RGBA]]

HD_SCALE = 4
"""Texels per model pixel of every HD texture."""

FINISHES = ("plastic", "metal", "glass", "wood", "gem", "rubber")
DETAILS = ("seam", "rivets", "ridges", "vent", "stripes", "bubbles")

SATURATION_BOOST = 1.3
WHITE: RGBA = (255, 255, 255, 255)
GLASS_ALPHA_LIMIT = 230
"""Palettes whose base is more see-through than this are painted as glass."""

ICON_OUTLINE_TEXELS = 2
ICON_BEVEL_TEXELS = 6
ICON_BEVEL_STRENGTH = 0.38
ICON_GRADIENT = 0.12


class Paintable(Protocol):
    """A canvas that can set one texel."""

    def set_texel(self, x: int, y: int, color: RGBA) -> None:
        """Set one texel (in HD coordinates)."""


def _clamp(value: float) -> int:
    return max(0, min(255, round(value)))


def mix(start: RGBA, end: RGBA, amount: float) -> RGBA:
    """Linear mix of two colours, alpha included; ``amount`` is clamped to 0..1."""
    t = max(0.0, min(1.0, amount))
    return tuple(_clamp(a + (b - a) * t) for a, b in zip(start, end))  # type: ignore[return-value]


def with_alpha(color: RGBA, alpha: int) -> RGBA:
    """The colour with another alpha."""
    return (color[0], color[1], color[2], alpha)


def saturate(color: RGBA, factor: float = SATURATION_BOOST, value_shift: float = 0.0) -> RGBA:
    """The colour with its saturation multiplied and its brightness shifted (HSV), alpha kept."""
    r, g, b, a = color
    h, s, v = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)
    s = min(1.0, s * factor)
    v = max(0.0, min(1.0, v + value_shift))
    nr, ng, nb = colorsys.hsv_to_rgb(h, s, v)
    return (_clamp(nr * 255), _clamp(ng * 255), _clamp(nb * 255), a)


def vivid(palette: Palette) -> Palette:
    """A palette pushed to the style: brighter lights, saturated bases, deeper coloured shadows and outlines."""
    light, base, dark, outline = palette
    return (
        saturate(light, 1.15, 0.05),
        saturate(base, SATURATION_BOOST),
        saturate(dark, SATURATION_BOOST + 0.1, -0.05),
        saturate(outline, SATURATION_BOOST + 0.2, -0.1),
    )


def finish_for(palette: Palette) -> str:
    """The finish a palette implies when none is given: glass if see-through, else plastic."""
    return "glass" if palette[1][3] < GLASS_ALPHA_LIMIT else "plastic"


def _smoothstep(edge0: float, edge1: float, x: float) -> float:
    if edge0 == edge1:
        return 0.0 if x < edge0 else 1.0
    t = max(0.0, min(1.0, (x - edge0) / (edge1 - edge0)))
    return t * t * (3.0 - 2.0 * t)


def _band(x: float, centre: float, width: float) -> float:
    """A soft bump 1 at ``centre`` fading over ``width`` either side."""
    return math.exp(-((x - centre) / width) ** 2)


def paint_face(canvas: Paintable, left: int, top: int, width: int, height: int, palette: Palette,
               finish: str | None = None, details: tuple[str, ...] = (), seed: int = 0,
               scale: int = HD_SCALE) -> None:
    """Paint one box face in the style. Coordinates and sizes are in texels (already scaled).

    Args:
        finish: "plastic" (default for opaque palettes), "metal", "glass" (default for see-through ones),
            "wood", "gem" or "rubber".
        details: painted details on top: "seam", "rivets", "ridges", "vent", "stripes", "bubbles".
        seed: varies wood grain and bubbles between faces.
        scale: texels per model pixel, for the size of details.

    Raises:
        ValueError: for an unknown finish or detail, or a negative size.
    """
    if width < 0 or height < 0:
        raise ValueError(f"face size must not be negative, got {width}x{height}")
    if width == 0 or height == 0:
        return
    finish = finish or finish_for(palette)
    if finish not in FINISHES:
        raise ValueError(f"unknown finish {finish!r}")
    for detail in details:
        if detail not in DETAILS:
            raise ValueError(f"unknown detail {detail!r}")
    light, base, dark, outline = vivid(palette)
    top_tone = mix(base, light, 0.55)
    bottom_tone = mix(base, dark, 0.7)
    # Faces thinner than about one and a half model pixels would be nothing but frame: they keep their colour.
    framed = min(width, height) >= max(4, round(scale * 1.5))

    for py in range(height):
        for px in range(width):
            u = (px + 0.5) / width
            v = (py + 0.5) / height
            color = mix(top_tone, base, v * 2.0) if v < 0.5 else mix(base, bottom_tone, (v - 0.5) * 2.0)
            color = mix(color, dark, 0.22 * _smoothstep(0.7, 1.0, u))
            color = mix(color, light, 0.15 * _smoothstep(0.3, 0.0, u))
            color = _finish(color, finish, u, v, width, height, light, dark, seed)
            canvas.set_texel(left + px, top + py, color)

    for detail in details:
        _detail(canvas, detail, left, top, width, height, light, dark, outline, seed, scale)

    if framed:
        # Bevel: a lit line along the top and left, a shaded one along the bottom and right.
        for px in range(1, width - 1):
            canvas.set_texel(left + px, top + 1, mix(light, WHITE, 0.25) if finish != "glass"
                             else with_alpha(WHITE, 200))
            canvas.set_texel(left + px, top + height - 2, dark)
        for py in range(1, height - 1):
            canvas.set_texel(left + 1, top + py, light if finish != "glass" else with_alpha(WHITE, 150))
            canvas.set_texel(left + width - 2, top + py, dark)
        for px in range(width):
            canvas.set_texel(left + px, top, outline)
            canvas.set_texel(left + px, top + height - 1, outline)
        for py in range(height):
            canvas.set_texel(left, top + py, outline)
            canvas.set_texel(left + width - 1, top + py, outline)


def _finish(color: RGBA, finish: str, u: float, v: float, width: int, height: int, light: RGBA, dark: RGBA,
            seed: int) -> RGBA:
    """The material's look at one point of a face (u, v in 0..1)."""
    diagonal = u * 0.7 + v
    if finish == "plastic":
        gloss = _band(u, 0.28, 0.16) * _band(v, 0.22, 0.12)
        return mix(color, with_alpha(WHITE, color[3]), 0.55 * gloss)
    if finish == "rubber":
        return mix(color, dark, 0.15 * _smoothstep(0.4, 1.0, v))
    if finish == "metal":
        color = mix(color, with_alpha(WHITE, color[3]), 0.85 * _band(diagonal, 0.42, 0.07))
        color = mix(color, with_alpha(WHITE, color[3]), 0.55 * _band(diagonal, 0.62, 0.025))
        return mix(color, dark, 0.45 * _band(diagonal, 0.95, 0.1))
    if finish == "glass":
        streak = max(_band(diagonal, 0.35, 0.05), 0.7 * _band(diagonal, 0.52, 0.02))
        if streak > 0.25:
            return mix(color, with_alpha(WHITE, 235), streak)
        return color
    if finish == "wood":
        wave = math.sin((v * height * 0.55 + 1.6 * math.sin(u * 5.0 + seed)) * 1.1)
        grain = _smoothstep(0.6, 0.95, wave)
        return mix(color, dark, 0.35 * grain)
    if finish == "gem":
        if u + v < 0.75:
            facet = mix(light, WHITE, 0.2)
        elif u + v > 1.35:
            facet = dark
        elif u > v:
            facet = mix(color, light, 0.35)
        else:
            facet = color
        if _band(u, 0.25, 0.08) * _band(v, 0.25, 0.08) > 0.5:
            facet = WHITE
        return with_alpha(facet, color[3])
    raise ValueError(f"unknown finish {finish!r}")


def _detail(canvas: Paintable, detail: str, left: int, top: int, width: int, height: int, light: RGBA,
            dark: RGBA, outline: RGBA, seed: int, scale: int) -> None:
    """Painted details over a face."""
    if detail == "seam" and height >= 4 * scale:
        seam = top + height // 2
        for px in range(2, width - 2):
            canvas.set_texel(left + px, seam, outline)
            canvas.set_texel(left + px, seam + 1, light)
    elif detail == "rivets" and width >= 3 * scale and height >= 3 * scale:
        radius = max(1.2, scale * 0.45)
        inset = scale
        for cx, cy in ((inset, inset), (width - inset, inset), (inset, height - inset),
                       (width - inset, height - inset)):
            _disc(canvas, left + cx, top + cy, radius, lambda dx, dy: light if dx + dy < 0 else dark)
    elif detail == "ridges":
        for py in range(2, height - 2):
            if (py // max(1, scale)) % 2 == 0 and py % max(1, scale) < max(1, scale // 2):
                for px in range(2, width - 2):
                    canvas.set_texel(left + px, top + py, dark)
    elif detail == "vent":
        for py in range(scale, height - scale):
            if (py // max(1, scale)) % 2 == 1 and py % max(1, scale) < max(1, scale // 2):
                for px in range(scale, width - scale):
                    canvas.set_texel(left + px, top + py, outline)
    elif detail == "stripes":
        for py in range(2, height - 2):
            for px in range(2, width - 2):
                if (px + py) // max(1, scale) % 4 == 0:
                    canvas.set_texel(left + px, top + py, mix(light, WHITE, 0.2))
    elif detail == "bubbles":
        for index in range(3):
            fx = 0.25 + 0.5 * ((seed * 37 + index * 53) % 100) / 100.0
            fy = 0.3 + 0.5 * ((seed * 11 + index * 29) % 100) / 100.0
            _ring(canvas, left + fx * width, top + fy * height, max(1.5, scale * 0.6), with_alpha(WHITE, 230))


def _disc(canvas: Paintable, cx: float, cy: float, radius: float, color: Callable[[float, float], RGBA]) -> None:
    for py in range(math.floor(cy - radius), math.ceil(cy + radius) + 1):
        for px in range(math.floor(cx - radius), math.ceil(cx + radius) + 1):
            dx, dy = px + 0.5 - cx, py + 0.5 - cy
            if dx * dx + dy * dy <= radius * radius:
                canvas.set_texel(px, py, color(dx, dy))


def _ring(canvas: Paintable, cx: float, cy: float, radius: float, color: RGBA) -> None:
    for py in range(math.floor(cy - radius - 1), math.ceil(cy + radius + 1) + 1):
        for px in range(math.floor(cx - radius - 1), math.ceil(cx + radius + 1) + 1):
            distance = math.hypot(px + 0.5 - cx, py + 0.5 - cy)
            if abs(distance - radius) < 0.6:
                canvas.set_texel(px, py, color)


def paint_bubble_face(canvas: Paintable, left: int, top: int, width: int, height: int, tint: RGB,
                      rim: Callable[[float], RGB], outline: RGB, film_alpha: int, seed: int) -> None:
    """A cartoon bubble face: a smooth see-through tinted film, a rounded band of toy colours inside a teal
    outline, and a soft white glint crescent. Sizes in texels."""
    band = max(2.0, min(width, height) * 0.16)
    for py in range(height):
        for px in range(width):
            edge = min(px + 0.5, py + 0.5, width - px - 0.5, height - py - 0.5)
            angle = math.atan2(py - height / 2, px - width / 2) + seed
            if edge < 1.2:
                color: RGBA = (*outline, 240)
            elif edge < band:
                fade = (edge - 1.2) / max(0.1, band - 1.2)
                color = mix((*rim(angle), 240), (*tint, film_alpha), _smoothstep(0.55, 1.0, fade))
            else:
                color = (*tint, film_alpha)
            u = (px + 0.5) / width
            v = (py + 0.5) / height
            glint = _band(u, 0.3, 0.09) * _band(v, 0.28, 0.12)
            if glint > 0.15 and edge >= band:
                color = mix(color, with_alpha(WHITE, 235), min(1.0, glint * 1.6))
            canvas.set_texel(left + px, top + py, color)


def paint_foam(canvas: Paintable, left: int, top: int, width: int, height: int, colour: RGB, alpha: int,
               seed: int) -> None:
    """Thick foam: bright, softly shaded from top to bottom, with little bubble rings. Sizes in texels."""
    shadow = (max(0, colour[0] - 55), max(0, colour[1] - 35), min(255, colour[2] + 5), alpha)
    for py in range(height):
        for px in range(width):
            v = (py + 0.5) / height
            canvas.set_texel(left + px, top + py, mix((*colour, alpha), shadow, v * 0.8))
    count = max(1, width * height // 40)
    for index in range(count):
        fx = ((seed * 31 + index * 67) % 97) / 97.0
        fy = ((seed * 17 + index * 41) % 89) / 89.0
        _ring(canvas, left + 1 + fx * (width - 2), top + 1 + fy * (height - 2), 1.3, shadow)


def hd_icon(pixels: Pixels, scale: int = HD_SCALE) -> Pixels:
    """Repaint a finished pixel-art icon at ``scale``: the same silhouette with rounded edges, a coloured outline,
    a puffy bevel lit from the top left, a gentle top-to-bottom gradient and a glossy highlight.

    The icon's own outline pixels (opaque pixels touching transparency) only shape the silhouette; their colour
    is replaced by a darker shade of the colour inside. See-through pixels keep their alpha.
    """
    height = len(pixels)
    width = len(pixels[0]) if height else 0
    if width == 0:
        return []

    def opaque(x: int, y: int) -> bool:
        return 0 <= x < width and 0 <= y < height and pixels[y][x][3] > 0

    def edge(x: int, y: int) -> bool:
        return opaque(x, y) and not all(opaque(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))

    big_w, big_h = width * scale, height * scale

    def coverage(hx: int, hy: int) -> float:
        # Bilinear coverage of the silhouette: rounds stair-stepped edges.
        fx = (hx + 0.5) / scale - 0.5
        fy = (hy + 0.5) / scale - 0.5
        x0, y0 = math.floor(fx), math.floor(fy)
        tx, ty = fx - x0, fy - y0
        total = 0.0
        for dx, wx in ((0, 1 - tx), (1, tx)):
            for dy, wy in ((0, 1 - ty), (1, ty)):
                total += wx * wy * (1.0 if opaque(x0 + dx, y0 + dy) else 0.0)
        return total

    def inner_color(x: int, y: int) -> RGBA:
        # The colour of the nearest non-outline pixel; outline pixels only shape the silhouette.
        if opaque(x, y) and not edge(x, y):
            return pixels[y][x]
        best: RGBA | None = None
        best_distance = 99
        for dy in range(-2, 3):
            for dx in range(-2, 3):
                nx, ny = x + dx, y + dy
                if opaque(nx, ny) and not edge(nx, ny) and abs(dx) + abs(dy) < best_distance:
                    best, best_distance = pixels[ny][nx], abs(dx) + abs(dy)
        if best is not None:
            return best
        return pixels[y][x] if opaque(x, y) else pixels[min(height - 1, max(0, y))][min(width - 1, max(0, x))]

    inside = [[coverage(hx, hy) >= 0.5 for hx in range(big_w)] for hy in range(big_h)]
    distance = _distance_to_outside(inside)
    result: Pixels = [[(0, 0, 0, 0)] * big_w for _ in range(big_h)]
    light_x, light_y = -0.70710678, -0.70710678
    for hy in range(big_h):
        for hx in range(big_w):
            if not inside[hy][hx]:
                continue
            base = inner_color(min(width - 1, hx // scale), min(height - 1, hy // scale))
            if base[3] == 0:
                continue
            color = saturate(base)
            d = distance[hy][hx]
            if d <= ICON_OUTLINE_TEXELS:
                result[hy][hx] = with_alpha(saturate(color, 1.2, -0.42), 255)
                continue
            # Bevel: the slope of the distance field tells which way the edge faces.
            gx = _distance_at(distance, hx + 1, hy) - _distance_at(distance, hx - 1, hy)
            gy = _distance_at(distance, hx, hy + 1) - _distance_at(distance, hx, hy - 1)
            length = math.hypot(gx, gy)
            if d < ICON_BEVEL_TEXELS and length > 0:
                facing = -(gx * light_x + gy * light_y) / length
                strength = ICON_BEVEL_STRENGTH * (1.0 - (d - ICON_OUTLINE_TEXELS) / ICON_BEVEL_TEXELS)
                if facing > 0:
                    color = mix(color, with_alpha(WHITE, color[3]), strength * facing)
                else:
                    color = mix(color, (0, 0, 0, color[3]), strength * -facing * 0.8)
            v = hy / max(1, big_h - 1)
            color = mix(color, with_alpha(WHITE, color[3]), ICON_GRADIENT * (1.0 - v))
            color = mix(color, (0, 0, 0, color[3]), ICON_GRADIENT * v)
            result[hy][hx] = color
    _icon_gloss(result, inside, distance, scale)
    return result


def _icon_gloss(result: Pixels, inside: list[list[bool]], distance: list[list[float]], scale: int) -> None:
    """A soft white gloss spot at the upper left of the biggest inner area."""
    big_h = len(result)
    big_w = len(result[0])
    best = None
    for hy in range(big_h):
        for hx in range(big_w):
            if inside[hy][hx] and distance[hy][hx] >= ICON_BEVEL_TEXELS:
                best = (hx, hy)
                break
        if best:
            break
    if best is None:
        return
    cx, cy = best[0] + scale * 0.8, best[1] + scale * 0.8
    for hy in range(big_h):
        for hx in range(big_w):
            if not inside[hy][hx] or distance[hy][hx] <= ICON_OUTLINE_TEXELS + 1:
                continue
            glow = _band(hx + 0.5, cx, scale * 0.9) * _band(hy + 0.5, cy, scale * 0.6)
            if glow > 0.05:
                pixel = result[hy][hx]
                result[hy][hx] = mix(pixel, with_alpha(WHITE, max(pixel[3], 220)), min(0.85, glow))


def _distance_at(distance: list[list[float]], x: int, y: int) -> float:
    if 0 <= y < len(distance) and 0 <= x < len(distance[0]):
        return distance[y][x]
    return 0.0


def _distance_to_outside(inside: list[list[bool]], border_is_outside: bool = True) -> list[list[float]]:
    """Chamfer distance (in texels) from every inside texel to the nearest outside one; with
    ``border_is_outside`` the picture border counts as outside too."""
    height = len(inside)
    width = len(inside[0]) if height else 0
    infinity = float(width + height)
    distance = [[0.0 if not inside[y][x] else infinity for x in range(width)] for y in range(height)]
    queue: deque[tuple[int, int]] = deque((x, y) for y in range(height) for x in range(width) if not inside[y][x])
    # Texels at the border of the picture count as next to the outside, unless the picture tiles.
    for y in range(height):
        for x in range(width):
            if border_is_outside and inside[y][x] and (x in (0, width - 1) or y in (0, height - 1)):
                distance[y][x] = 1.0
                queue.append((x, y))
    steps = ((1, 0, 1.0), (-1, 0, 1.0), (0, 1, 1.0), (0, -1, 1.0),
             (1, 1, 1.414), (-1, 1, 1.414), (1, -1, 1.414), (-1, -1, 1.414))
    while queue:
        x, y = queue.popleft()
        for dx, dy, cost in steps:
            nx, ny = x + dx, y + dy
            if 0 <= nx < width and 0 <= ny < height and distance[y][x] + cost < distance[ny][nx]:
                distance[ny][nx] = distance[y][x] + cost
                queue.append((nx, ny))
    return distance


def shade_shape(pixels: Pixels, outline: RGBA, outline_texels: float = 2.0, bevel_texels: float = 6.0,
                border_is_outside: bool = True, bevel_strength: float = ICON_BEVEL_STRENGTH) -> Pixels:
    """Paint a finished HD shape (anything with alpha) in the style, in place, and return it.

    Texels within ``outline_texels`` of the outside become the outline colour (keeping the shape's alpha if it
    is lower); texels within ``bevel_texels`` get a bevel lit from the top left and shaded towards the bottom
    right. With ``border_is_outside`` false, the picture border does not count as outside, so tiling textures
    get no outline or bevel where they continue into the next tile.
    """
    height = len(pixels)
    width = len(pixels[0]) if height else 0
    inside = [[pixels[y][x][3] > 0 for x in range(width)] for y in range(height)]
    distance = _distance_to_outside(inside, border_is_outside)
    light_x, light_y = -0.70710678, -0.70710678
    for y in range(height):
        for x in range(width):
            if not inside[y][x]:
                continue
            color = pixels[y][x]
            d = distance[y][x]
            if d <= outline_texels:
                pixels[y][x] = with_alpha(outline, max(color[3], outline[3]))
                continue
            if d >= outline_texels + bevel_texels:
                continue
            gx = _distance_at(distance, x + 1, y) - _distance_at(distance, x - 1, y)
            gy = _distance_at(distance, x, y + 1) - _distance_at(distance, x, y - 1)
            length = math.hypot(gx, gy)
            if length == 0:
                continue
            facing = -(gx * light_x + gy * light_y) / length
            strength = bevel_strength * (1.0 - (d - outline_texels) / bevel_texels)
            if facing > 0:
                pixels[y][x] = mix(color, with_alpha(WHITE, max(color[3], 220)), strength * facing)
            else:
                pixels[y][x] = mix(color, (0, 0, 0, color[3]), strength * -facing * 0.7)
    return pixels


def gloss_spot(pixels: Pixels, cx: float, cy: float, rx: float, ry: float, strength: float = 0.9) -> None:
    """A soft white gloss ellipse on the opaque part of a picture (texel coordinates)."""
    for y in range(max(0, math.floor(cy - ry * 2)), min(len(pixels), math.ceil(cy + ry * 2))):
        row = pixels[y]
        for x in range(max(0, math.floor(cx - rx * 2)), min(len(row), math.ceil(cx + rx * 2))):
            if row[x][3] == 0:
                continue
            glow = _band(x + 0.5, cx, rx) * _band(y + 0.5, cy, ry)
            if glow > 0.05:
                row[x] = mix(row[x], with_alpha(WHITE, max(row[x][3], 230)), min(1.0, glow * strength * 1.4))
