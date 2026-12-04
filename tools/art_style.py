"""Hand-painted fantasy RPG texture style, shared by all texture generators.

Textures are painted at ``HD_SCALE`` texels per model pixel, so shading can be smooth and painterly instead of
stepping pixel by pixel. Minecraft samples model textures by their UV coordinates, so a texture ``HD_SCALE``
times bigger fits the same models and UV layouts unchanged.

The look (stylized RPG, still blocky Minecraft):

* rich but balanced colours; light is warm and shadows are cool (every face is lit warm from above and falls
  into a bluish-violet shadow below), with soft ambient occlusion along the edges of each face;
* visible brushwork: low-frequency, slightly streaky value noise, as if painted by hand;
* materials painted the RPG way: enamel and leather with broad soft highlights, metal with strong contrast,
  a soft specular band and bright worn edges, glass with an inner glow and bright rims, wood with painted
  grain, gems with facets, an inner glow and a sparkle, cloth with a fine weave;
* a thin dark edge and a warm rim of light along the top of each face, for clean readable silhouettes;
* item icons upscaled with rounded edges, a dark outline, painted shading lit from the top left, a warm rim
  light, brushwork and a small soft highlight.

Entry points: :func:`paint_face` (one box face of a model texture), :func:`paint_bubble_face`,
:func:`paint_foam`, :func:`hd_icon` (a finished pixel-art icon, repainted at ``HD_SCALE``),
:func:`shade_shape` and :func:`gloss_spot`.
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

FINISHES = ("plastic", "metal", "glass", "wood", "gem", "rubber", "pearl", "soap")
"""Materials: "plastic" is painted enamel or leather, "rubber" is cloth or a soft wrap, "pearl" is nacre with a
pastel shimmer, "soap" is see-through soap film with rainbow swirls."""
DETAILS = ("seam", "rivets", "ridges", "vent", "stripes", "bubbles")

SATURATION_BOOST = 1.12
WHITE: RGBA = (255, 255, 255, 255)
WARM_LIGHT: RGBA = (255, 236, 196, 255)
"""Light is tinted warm..."""
COOL_SHADOW: RGBA = (46, 36, 92, 255)
"""...and shadows cool."""
GLASS_ALPHA_LIMIT = 230
"""Palettes whose base is more see-through than this are painted as glass."""

BRUSH_STRENGTH = 0.07
EDGE_SHADOW = 0.32
ICON_OUTLINE_TEXELS = 2
ICON_BEVEL_TEXELS = 5
ICON_BEVEL_STRENGTH = 0.3
ICON_GRADIENT = 0.14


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
    """A palette pushed to the style: warm bright lights, rich bases, deep cool shadows and dark outlines."""
    light, base, dark, outline = palette
    return (
        mix(saturate(light, 1.05, 0.04), with_alpha(WARM_LIGHT, light[3]), 0.12),
        saturate(base, SATURATION_BOOST),
        mix(saturate(dark, SATURATION_BOOST, -0.04), with_alpha(COOL_SHADOW, dark[3]), 0.18),
        mix(saturate(outline, 1.1, -0.18), with_alpha(COOL_SHADOW, outline[3]), 0.3),
    )


def lit(color: RGBA, amount: float) -> RGBA:
    """The colour brightened towards warm light."""
    return mix(color, with_alpha(WARM_LIGHT, color[3]), amount)


def shaded(color: RGBA, amount: float) -> RGBA:
    """The colour darkened towards cool shadow."""
    return mix(color, with_alpha(COOL_SHADOW, color[3]), amount)


def rainbow(hue: float, saturation: float = 0.5, value: float = 1.0) -> RGBA:
    """An opaque colour of the soap-film rainbow at ``hue`` (0..1, wrapping)."""
    r, g, b = colorsys.hsv_to_rgb(hue % 1.0, max(0.0, min(1.0, saturation)), max(0.0, min(1.0, value)))
    return (_clamp(r * 255), _clamp(g * 255), _clamp(b * 255), 255)


def finish_for(palette: Palette) -> str:
    """The finish a palette implies when none is given: glass if see-through, else painted enamel."""
    return "glass" if palette[1][3] < GLASS_ALPHA_LIMIT else "plastic"


def _smoothstep(edge0: float, edge1: float, x: float) -> float:
    if edge0 == edge1:
        return 0.0 if x < edge0 else 1.0
    t = max(0.0, min(1.0, (x - edge0) / (edge1 - edge0)))
    return t * t * (3.0 - 2.0 * t)


def _band(x: float, centre: float, width: float) -> float:
    """A soft bump 1 at ``centre`` fading over ``width`` either side."""
    return math.exp(-((x - centre) / width) ** 2)


def _hash(x: int, y: int, seed: int) -> float:
    """A repeatable pseudo-random number in -1..1 for a lattice point."""
    n = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 32767.5 - 1.0


def noise(x: float, y: float, seed: int = 0) -> float:
    """Smooth value noise in -1..1 (one lattice cell per unit)."""
    x0, y0 = math.floor(x), math.floor(y)
    tx, ty = x - x0, y - y0
    sx, sy = tx * tx * (3.0 - 2.0 * tx), ty * ty * (3.0 - 2.0 * ty)
    top = _hash(x0, y0, seed) + (_hash(x0 + 1, y0, seed) - _hash(x0, y0, seed)) * sx
    bottom = _hash(x0, y0 + 1, seed) + (_hash(x0 + 1, y0 + 1, seed) - _hash(x0, y0 + 1, seed)) * sx
    return top + (bottom - top) * sy


def brush(px: float, py: float, scale: int, seed: int) -> float:
    """Painted brushwork at a texel, -1..1: broad strokes, a little streaky sideways, plus fine grain."""
    cell = max(1.0, float(scale))
    broad = noise(px / (cell * 2.6), py / (cell * 1.3), seed)
    fine = noise(px / (cell * 0.8), py / (cell * 0.55), seed + 17)
    return 0.7 * broad + 0.3 * fine


def paint_face(canvas: Paintable, left: int, top: int, width: int, height: int, palette: Palette,
               finish: str | None = None, details: tuple[str, ...] = (), seed: int = 0,
               scale: int = HD_SCALE) -> None:
    """Paint one box face in the style. Coordinates and sizes are in texels (already scaled).

    Args:
        finish: "plastic" (painted enamel or leather, default for opaque palettes), "metal", "glass" (default
            for see-through ones), "wood", "gem" or "rubber" (cloth or a soft wrap).
        details: painted details on top: "seam", "rivets", "ridges", "vent", "stripes", "bubbles".
        seed: varies brushwork, grain and bubbles between faces.
        scale: texels per model pixel, for the size of details and brush strokes.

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
    # Faces thinner than about one and a half model pixels would be nothing but edge: they keep their colour.
    framed = min(width, height) >= max(4, round(scale * 1.5))
    unit = max(1.0, float(scale))

    for py in range(height):
        for px in range(width):
            u = (px + 0.5) / width
            v = (py + 0.5) / height
            # Warm light from above, cool shadow below.
            color = lit(mix(base, light, 0.5 * (1.0 - _smoothstep(0.0, 0.6, v))), 0.1 * (1.0 - v))
            color = mix(color, shaded(dark, 0.15), 0.6 * _smoothstep(0.4, 1.05, v))
            # Soft ambient occlusion along the edges, stronger at the bottom and the right.
            edge_distance = min(px + 0.5, width - px - 0.5, py + 0.5, height - py - 0.5) / unit
            occlusion = 1.0 - _smoothstep(0.0, 1.1, edge_distance)
            bias = 0.6 + 0.4 * max(u, v)
            if framed:
                color = shaded(color, EDGE_SHADOW * occlusion * bias)
            color = _finish(color, finish, u, v, px, py, width, height, light, dark, seed, unit, framed)
            color = _brushed(color, brush(left + px, top + py, scale, seed), finish)
            canvas.set_texel(left + px, top + py, color)

    for detail in details:
        _detail(canvas, detail, left, top, width, height, light, dark, outline, seed, scale)

    if framed:
        # A warm rim of light along the top, a thin dark edge all round.
        for px in range(1, width - 1):
            rim = lit(light, 0.35) if finish != "glass" else with_alpha(WHITE, 190)
            canvas.set_texel(left + px, top + 1, rim)
        edge = mix(outline, dark, 0.35)
        for px in range(width):
            canvas.set_texel(left + px, top, with_alpha(edge, max(edge[3], 200)))
            canvas.set_texel(left + px, top + height - 1, with_alpha(edge, max(edge[3], 200)))
        for py in range(height):
            canvas.set_texel(left, top + py, with_alpha(edge, max(edge[3], 200)))
            canvas.set_texel(left + width - 1, top + py, with_alpha(edge, max(edge[3], 200)))


def _brushed(color: RGBA, stroke: float, finish: str) -> RGBA:
    """Brushwork over a painted colour: lighter and darker dabs (softer on glass and gems)."""
    strength = BRUSH_STRENGTH * (0.5 if finish in ("glass", "gem", "soap", "pearl") else 1.0)
    if stroke >= 0.0:
        return lit(color, strength * stroke)
    return shaded(color, strength * -stroke * 1.2)


def _finish(color: RGBA, finish: str, u: float, v: float, px: int, py: int, width: int, height: int,
            light: RGBA, dark: RGBA, seed: int, unit: float, framed: bool) -> RGBA:
    """The material's look at one point of a face (u, v in 0..1, px, py in texels)."""
    diagonal = u * 0.6 + v
    edge_distance = min(px + 0.5, width - px - 0.5, py + 0.5, height - py - 0.5) / unit
    if finish == "plastic":
        sheen = _band(u, 0.3, 0.22) * _band(v, 0.25, 0.16)
        return lit(color, 0.32 * sheen)
    if finish == "rubber":
        weave = 0.5 + 0.5 * math.sin(px * 1.9) * math.sin(py * 1.9)
        return shaded(color, 0.08 * weave + 0.12 * _smoothstep(0.4, 1.0, v))
    if finish == "metal":
        color = lit(color, 0.55 * _band(diagonal, 0.45, 0.12))
        color = mix(color, with_alpha(WHITE, color[3]), 0.35 * _band(diagonal, 0.4, 0.035))
        color = shaded(color, 0.35 * _band(diagonal, 1.05, 0.14))
        if framed and edge_distance < 0.9:
            # Bright worn edges: the signature of painted fantasy metal.
            color = lit(mix(color, light, 0.6), 0.25 * (1.0 - edge_distance / 0.9))
        return color
    if finish == "glass":
        glow = _band(u, 0.5, 0.35) * _band(v, 0.55, 0.35)
        color = lit(color, 0.18 * glow)
        if framed:
            rim = 1.0 - _smoothstep(0.0, 0.7, edge_distance)
            color = mix(color, with_alpha(lit(light, 0.3), max(color[3], 170)), 0.45 * rim)
        stroke = max(_band(diagonal, 0.36, 0.045), 0.6 * _band(diagonal, 0.5, 0.02))
        if stroke > 0.3 and u < 0.75:
            color = mix(color, with_alpha(WHITE, 230), stroke * 0.85)
        return color
    if finish == "wood":
        along = noise(u * 2.0 + seed, v * height / unit * 0.35, seed)
        grain = _smoothstep(0.25, 0.8, abs(math.sin((v * height / unit) * 0.9 + along * 2.4)))
        color = shaded(color, 0.28 * (1.0 - grain))
        knot = _band(u, 0.3 + 0.4 * ((seed * 13) % 7) / 7.0, 0.08) * _band(v, 0.6, 0.08)
        return shaded(color, 0.4 * knot)
    if finish == "pearl":
        hue = (u * 0.6 + v * 0.9 + 0.15 * noise(u * 3.0, v * 3.0, seed)) % 1.0
        shimmer = rainbow(hue, 0.25, 1.0)
        color = mix(color, with_alpha(shimmer, color[3]), 0.3 + 0.15 * _band(diagonal, 0.5, 0.3))
        return lit(color, 0.3 * _band(u, 0.32, 0.2) * _band(v, 0.28, 0.18))
    if finish == "soap":
        hue = (u * 0.8 + v * 0.5 + 0.35 * noise(u * 2.5 + seed, v * 2.5, seed)) % 1.0
        color = mix(color, with_alpha(rainbow(hue, 0.45, 1.0), color[3]), 0.28)
        if framed:
            rim = 1.0 - _smoothstep(0.0, 0.8, edge_distance)
            color = mix(color, with_alpha(lit(light, 0.4), max(color[3], 190)), 0.4 * rim)
        stroke = _band(diagonal, 0.34, 0.04)
        if stroke > 0.3 and u < 0.7:
            color = mix(color, with_alpha(WHITE, 235), stroke * 0.9)
        return color
    if finish == "gem":
        if u + v < 0.75:
            facet = lit(mix(light, WHITE, 0.15), 0.1)
        elif u + v > 1.35:
            facet = dark
        elif u > v:
            facet = mix(color, light, 0.35)
        else:
            facet = color
        facet = lit(facet, 0.3 * _band(u, 0.5, 0.25) * _band(v, 0.5, 0.25))
        if _band(u, 0.27, 0.07) * _band(v, 0.27, 0.07) > 0.5:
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
    """Repaint a finished pixel-art icon at ``scale`` in the painted RPG item style: the same silhouette with
    rounded edges, a dark cool outline, painted shading lit warm from the top left and falling into cool shadow,
    brushwork, and a small soft highlight.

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
                result[hy][hx] = with_alpha(shaded(saturate(color, 1.1, -0.35), 0.45), 255)
                continue
            # Bevel: the slope of the distance field tells which way the edge faces.
            gx = _distance_at(distance, hx + 1, hy) - _distance_at(distance, hx - 1, hy)
            gy = _distance_at(distance, hx, hy + 1) - _distance_at(distance, hx, hy - 1)
            length = math.hypot(gx, gy)
            if d < ICON_BEVEL_TEXELS and length > 0:
                facing = -(gx * light_x + gy * light_y) / length
                strength = ICON_BEVEL_STRENGTH * (1.0 - (d - ICON_OUTLINE_TEXELS) / ICON_BEVEL_TEXELS)
                if facing > 0:
                    color = lit(color, strength * facing * 1.2)
                else:
                    color = shaded(color, strength * -facing)
            v = hy / max(1, big_h - 1)
            color = lit(color, ICON_GRADIENT * (1.0 - v))
            color = shaded(color, ICON_GRADIENT * 1.3 * v)
            color = _brushed(color, brush(hx, hy, scale, 7), "plastic")
            result[hy][hx] = color
    _icon_gloss(result, inside, distance, scale)
    return result


def _icon_gloss(result: Pixels, inside: list[list[bool]], distance: list[list[float]], scale: int) -> None:
    """A small soft highlight at the upper left of the biggest inner area."""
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
                result[hy][hx] = mix(pixel, with_alpha(lit(WHITE, 0.3), max(pixel[3], 220)), min(0.6, glow * 0.8))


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
    """Paint a finished HD shape (anything with alpha) in the style, in place, and return it: an outline and a
    painted bevel lit warm from the top left, shaded cool towards the bottom right.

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
                pixels[y][x] = lit(color, strength * facing * 1.2)
            else:
                pixels[y][x] = shaded(color, strength * -facing * 0.9)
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
