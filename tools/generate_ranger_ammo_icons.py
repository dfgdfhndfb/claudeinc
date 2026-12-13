#!/usr/bin/env python3
"""Generate the item icons of the ranger's ammunition (31 kinds) and its new crafting materials.

Every icon is 32 by 32 pixel art (``ranger_pixel_art``) repainted at 64 by 64 in the mod's painted item style
(``art_style.hd_icon``), with a plain ``item/generated`` model. The look follows ``docs/ranger/LOOK.md``:

* the four base rounds have the shape of their family: a foam-fletched arrow (bows), a steel-headed bolt with a
  brass collar (crossbows), a brass case with a soap-bubble bullet (pistols and rifles), a long silver round with
  a pearl tip (sniper rifles);
* the element charges are soap bubbles with a small brass clasp (they clip onto any round) and the element inside:
  a snowflake, a flame, a venom drop, a lightning bolt, an abyssal rift eye, a gold star;
* the special charges each have their own shape (a rubber ball, a lance, a cracking bubble, a target, a bomb, a
  goo blob, an orbit, a ghost, a lightning chain), the creature charges show their creature (a bee in a bubble,
  a jellyfish, a foam hound, three hydra heads), and the experimental charges move (animated textures, eight
  frames each): a bubble within a bubble, bubbles shot from a bubble, a crawling soap worm, a bubble splitting
  three generations deep, a swirling barrage, a chomping mimic, three mini guns orbiting a core.

Usage:
    python3 tools/generate_ranger_ammo_icons.py [--resources DIR] [--sheet FILE]
"""

from __future__ import annotations

import argparse
import math
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Callable

from generate_armor_assets import MOD_ID, write_json, write_png
from ranger_pixel_art import (WHITE, Icon, Pixels, Point, ball, banded, bubble, darker, disc, ellipse, family,
                              film_colour, finish, lighter, line, polygon, polyline, rgba, ring, rotated_rect,
                              sparkle, stack_frames, star, tones, write_mcmeta)
from visual_style import DIVINE_GOLD, FOAM_WHITE, SILVER

DEFAULT_RESOURCES = Path("src/main/resources")
GRID = 32
SCALE = 2
FRAMES = 8
FRAMETIME = 3
"""Ticks per animation frame: eight frames loop in 1.2 seconds."""

AXIS = -math.pi / 4.0
"""Rounds fly towards the top right, like the game's own arrows."""
UX, UY = math.cos(AXIS), math.sin(AXIS)
VX, VY = -UY, UX

BRASS = rgba(darker(rgba(DIVINE_GOLD), 0.28))
STEEL = rgba(SILVER)
FOAM = rgba(FOAM_WHITE)
BUBBLE_DEEP, BUBBLE, BUBBLE_LIGHT, BUBBLE_GLOW = family("bubble")

Builder = Callable[[float], Icon]


@dataclass(frozen=True)
class IconSpec:
    """How to draw one icon: ``build(phase)`` for ``phase`` in 0..1, and how many frames it animates over."""

    build: Builder
    frames: int = 1


def along(start: Point, distance: float, side: float = 0.0) -> Point:
    """The point ``distance`` pixels along the flight axis from ``start``, ``side`` pixels across it."""
    return start[0] + UX * distance + VX * side, start[1] + UY * distance + VY * side


# ---------------------------------------------------------------------------------------------------------------
# Base rounds
# ---------------------------------------------------------------------------------------------------------------

def foam_arrow(_: float) -> Icon:
    """Foam Arrow: a wooden shaft, a silver head and fletching of white foam puffs, a bubble at the neck."""
    icon = Icon(GRID)
    _, wood, wood_light, _ = family("wood")
    tail = (6.0, 26.0)
    tip = along(tail, 28.0)
    line(icon, along(tail, 2.0), along(tail, 21.0), darker(wood, 0.1), 2.6)
    line(icon, along(tail, 2.0, -0.6), along(tail, 21.0, -0.6), wood_light, 1.0)
    head_base = along(tail, 20.0)
    highlight, light, body, shadow = tones(STEEL)
    polygon(icon, [tip, along(head_base, 0.0, -3.6), along(head_base, 1.5), along(head_base, 0.0, 3.6)],
            lambda x, y: light if (x - tip[0]) * -UY + (y - tip[1]) * UX < 0 else shadow)
    line(icon, along(head_base, 1.6), tip, highlight, 1.0)
    for distance, side in ((1.5, 2.3), (1.5, -2.3), (4.0, 2.0), (4.0, -2.0), (6.3, 1.4), (6.3, -1.4)):
        x, y = along(tail, distance, side)
        ball(icon, x, y, 1.9, FOAM, spec=False)
    bubble(icon, *along(tail, 17.0, 3.2), 2.4, BUBBLE, fill_alpha=90, rim_width=1.0, glint=False)
    return icon


def reinforced_bolt(_: float) -> Icon:
    """Reinforced Bolt: short and thick, a broad steel head, a brass collar and stubby metal vanes."""
    icon = Icon(GRID)
    tail = (7.0, 25.0)
    for side in (2.8, -2.8):
        polygon(icon, [along(tail, 0.0, side * 0.4), along(tail, 1.0, side * 1.25), along(tail, 6.0, side * 0.5)],
                darker(STEEL, 0.15))
    line(icon, along(tail, 1.0), along(tail, 17.0), rgba((92, 70, 54)), 3.4)
    line(icon, along(tail, 1.0, -0.9), along(tail, 17.0, -0.9), rgba((140, 108, 80)), 1.0)
    head_base = along(tail, 16.0)
    tip = along(tail, 25.5)
    polygon(icon, [tip, along(head_base, 3.0, -4.2), head_base, along(head_base, 3.0, 4.2)],
            banded(head_base, tip, [(1.0, STEEL)], 8.0))
    line(icon, along(head_base, 0.5), tip, lighter(STEEL, 0.5), 1.0)
    polygon(icon, rotated_rect(*along(tail, 14.6), 2.4, 5.0, AXIS), banded(along(tail, 13.0), along(tail, 16.0),
                                                                             [(1.0, BRASS)], 5.0))
    return icon


def standard_bubble_ammo(_: float) -> Icon:
    """Standard Bubble Ammo: a brass case with a cyan band and a soap bubble for a bullet."""
    icon = Icon(GRID)
    base = (7.5, 24.5)
    polygon(icon, rotated_rect(*along(base, 5.5), 11.0, 8.4, AXIS),
            banded(base, along(base, 11.0), [(0.16, darker(BRASS, 0.2)), (0.62, BRASS), (0.8, BUBBLE),
                                             (1.0, BRASS)], 8.4))
    polygon(icon, rotated_rect(*along(base, 0.6), 1.6, 9.6, AXIS), darker(BRASS, 0.3))
    ball(icon, *along(base, 15.0), 5.6, rgba(BUBBLE, 255))
    bubble(icon, *along(base, 15.0), 5.8, BUBBLE_LIGHT, fill_alpha=120, rim_width=1.4)
    line(icon, along(base, 3.0, -3.0), along(base, 8.5, -3.0), lighter(BRASS, 0.45), 1.0)
    return icon


def dense_pearl_round(_: float) -> Icon:
    """Dense Pearl Round: a long gunmetal case with silver bands, necked down to a big nacre pearl tip."""
    icon = Icon(GRID)
    _, pearl_body, pearl_light, _ = family("pearl")
    gunmetal = darker(STEEL, 0.42)
    base = (4.5, 27.5)
    polygon(icon, rotated_rect(*along(base, 7.0), 14.0, 7.0, AXIS),
            banded(base, along(base, 14.0), [(0.1, darker(gunmetal, 0.25)), (0.18, STEEL), (0.7, gunmetal),
                                             (0.84, pearl_body), (1.0, gunmetal)], 7.0))
    polygon(icon, [along(base, 14.0, -3.5), along(base, 18.5, -2.0), along(base, 18.5, 2.0), along(base, 14.0, 3.5)],
            banded(along(base, 14.0), along(base, 18.5), [(1.0, STEEL)], 7.0))
    polygon(icon, rotated_rect(*along(base, 0.6), 1.4, 8.2, AXIS), darker(gunmetal, 0.3))
    x, y = along(base, 22.5)
    ball(icon, x, y, 4.6, pearl_light)
    for angle, (dx, dy) in ((0.3, (2, 0)), (2.4, (0, 2)), (4.2, (1, 2)), (5.4, (2, -1))):
        icon.put(int(x + dx), int(y + dy), rgba(film_colour(angle, 0.4)))
    line(icon, along(base, 4.0, -2.4), along(base, 9.5, -2.4), lighter(gunmetal, 0.4), 1.0)
    return icon


# ---------------------------------------------------------------------------------------------------------------
# Element charges: a bubble with a brass clasp and the element inside
# ---------------------------------------------------------------------------------------------------------------

CHARGE_CENTRE = (16.5, 15.0)
CHARGE_RADIUS = 10.5


def charge_shell(icon: Icon, tint: tuple[int, int, int, int], fill_alpha: int = 80) -> None:
    """The shell every element charge shares: a brass clasp at the lower left and the bubble."""
    cx, cy = CHARGE_CENTRE
    clasp = (cx - CHARGE_RADIUS * 0.72, cy + CHARGE_RADIUS * 0.72)
    polygon(icon, rotated_rect(clasp[0] - 0.6, clasp[1] + 0.6, 5.0, 4.4, AXIS),
            banded(along(clasp, -2.5), along(clasp, 2.5), [(1.0, BRASS)], 4.4))
    line(icon, along(clasp, -1.2, -1.6), along(clasp, -1.2, 1.6), darker(BRASS, 0.35), 1.0)
    bubble(icon, cx, cy, CHARGE_RADIUS, tint, fill_alpha=fill_alpha, rim_width=1.8)


def frost_bubble_ammo(_: float) -> Icon:
    """Frost charge: an ice-blue bubble around a white snowflake, with ice shards on its rim."""
    icon = Icon(GRID)
    deep, body, light, glow = family("frost")
    cx, cy = CHARGE_CENTRE
    for angle in (-70.0, 20.0, 60.0):
        theta = math.radians(angle)
        root = (cx + math.cos(theta) * (CHARGE_RADIUS - 1.0), cy + math.sin(theta) * (CHARGE_RADIUS - 1.0))
        tip = (cx + math.cos(theta) * (CHARGE_RADIUS + 3.2), cy + math.sin(theta) * (CHARGE_RADIUS + 3.2))
        side = (-math.sin(theta) * 1.6, math.cos(theta) * 1.6)
        polygon(icon, [tip, (root[0] + side[0], root[1] + side[1]), (root[0] - side[0], root[1] - side[1])], light)
    charge_shell(icon, body, fill_alpha=95)
    for arm in range(6):
        theta = math.radians(arm * 60 - 90)
        end = (cx + math.cos(theta) * 6.2, cy + math.sin(theta) * 6.2)
        line(icon, (cx, cy), end, glow, 1.3)
        mid = (cx + math.cos(theta) * 3.8, cy + math.sin(theta) * 3.8)
        for turn in (0.75, -0.75):
            line(icon, mid, (mid[0] + math.cos(theta + turn) * 2.0, mid[1] + math.sin(theta + turn) * 2.0), glow)
    disc(icon, cx, cy, 1.6, WHITE)
    icon.put(int(cx), int(cy), rgba(deep))
    return icon


def _flame(icon: Icon, cx: float, bottom: float, height: float, width: float,
           colours: tuple[tuple[int, int, int, int], ...]) -> None:
    """A flame: nested teardrops, outermost first, each smaller and lighter."""
    for index, colour in enumerate(colours):
        scale = 1.0 - index * 0.28
        h, w = height * scale, width * scale
        base_y = bottom - index * 0.6
        points = [(cx + 0.8 * scale, base_y - h)]
        for step in range(13):
            theta = math.pi * step / 12
            points.append((cx + math.cos(theta) * w / 2, base_y - w / 2 + math.sin(theta) * w / 2))
        polygon(icon, points, colour)


def ember_bubble_ammo(_: float) -> Icon:
    """Ember charge: an orange bubble with a flame inside and sparks rising from it."""
    icon = Icon(GRID)
    deep, body, light, glow = family("ember")
    charge_shell(icon, light, fill_alpha=85)
    cx, cy = CHARGE_CENTRE
    _flame(icon, cx, cy + 7.0, 13.0, 9.5, (rgba(body), rgba(light), rgba(glow)))
    disc(icon, cx, cy + 3.5, 1.2, WHITE)
    for x, y in ((23, 3), (27, 7), (20, 1)):
        sparkle(icon, x, y, glow, big=(x == 27))
    del deep
    return icon


def venom_bubble_ammo(_: float) -> Icon:
    """Venom charge: a green bubble around a violet venom drop, dripping from the bottom."""
    icon = Icon(GRID)
    deep, violet, green, glow = family("venom")
    cx, cy = CHARGE_CENTRE
    for x, length in ((cx + 3.0, 4.0), (cx + 6.5, 2.5)):
        line(icon, (x, cy + CHARGE_RADIUS - 1.5), (x, cy + CHARGE_RADIUS + length), green, 1.8)
        disc(icon, x, cy + CHARGE_RADIUS + length, 1.3, green)
    charge_shell(icon, green, fill_alpha=100)
    drop = [(cx, cy - 7.0)]
    for step in range(13):
        theta = math.pi * step / 12
        drop.append((cx + math.cos(theta) * 4.6, cy + 1.6 + math.sin(theta) * 4.6))
    polygon(icon, drop, lambda x, y: lighter(violet, 0.35) if x < cx - 0.5 and y < cy + 2 else violet)
    disc(icon, cx - 1.5, cy + 0.5, 1.1, glow)
    for x, y in ((cx + 2.5, cy + 3.0), (cx - 6.0, cy - 3.0)):
        ring(icon, x, y, 1.0, 0.9, glow)
    del deep
    return icon


def electric_bubble_ammo(_: float) -> Icon:
    """Electric charge: a pale cyan bubble with a white-hot lightning bolt and little arcs outside."""
    icon = Icon(GRID)
    deep, body, light, glow = family("storm")
    charge_shell(icon, body, fill_alpha=85)
    cx, cy = CHARGE_CENTRE
    bolt = [(cx + 2.5, cy - 8.0), (cx - 4.0, cy + 1.0), (cx - 0.3, cy + 1.0), (cx - 2.5, cy + 8.0),
            (cx + 4.5, cy - 1.5), (cx + 0.8, cy - 1.5)]
    polygon(icon, bolt, lambda x, y: glow if x < cx else light)
    polyline(icon, [(cx + 1.6, cy - 6.0), (cx - 2.2, cy + 0.2)], WHITE)
    polyline(icon, [(26.0, 4.0), (28.0, 6.5), (26.5, 7.5), (29.0, 10.0)], light)
    polyline(icon, [(4.0, 6.0), (3.0, 8.5), (4.5, 9.0), (3.5, 11.5)], light)
    del deep
    return icon


def abyssal_ammo(_: float) -> Icon:
    """Abyssal charge: a near-black violet orb split by a glowing turquoise rift, wisps curling off it."""
    icon = Icon(GRID)
    deep, body, violet, turquoise = family("abyss")
    cx, cy = CHARGE_CENTRE
    for start, end in (((cx + 8.0, cy - 6.0), (cx + 12.5, cy - 11.5)), ((cx - 9.0, cy - 4.0), (cx - 13.0, cy - 7.5))):
        line(icon, start, end, violet, 1.4)
    charge_shell(icon, violet, fill_alpha=60)
    ball(icon, cx, cy, CHARGE_RADIUS - 1.8, body, spec=False)
    ring(icon, cx, cy, 6.0, 1.0, lambda theta: violet if math.sin(theta * 3.0) > 0 else deep)
    ellipse(icon, cx, cy, 1.9, 6.6, turquoise)
    ellipse(icon, cx, cy, 0.8, 4.6, WHITE)
    icon.put(int(cx - 6), int(cy - 5), rgba(lighter(violet, 0.5)))
    return icon


def celestial_ammo(_: float) -> Icon:
    """Celestial charge: a white-gold bubble with a four-pointed gold star and a tilted halo."""
    icon = Icon(GRID)
    deep, gold, pale, white = family("celestial")
    cx, cy = CHARGE_CENTRE
    ring(icon, cx, cy + 0.5, 13.5, 1.4, lambda theta: gold if math.sin(theta) > 0 else pale, ry=3.4,
         angle=math.radians(-18))
    charge_shell(icon, pale, fill_alpha=60)
    star(icon, cx, cy, 8.0, 2.4, lambda x, y: gold if x + y < cx + cy else lighter(deep, 0.15))
    star(icon, cx, cy, 4.0, 1.2, lambda x, y: white if x + y < cx + cy else pale)
    for x, y, big in ((27, 4, True), (5, 5, False), (26, 25, False)):
        sparkle(icon, x, y, white if big else gold, big)
    return icon


# ---------------------------------------------------------------------------------------------------------------
# Special charges
# ---------------------------------------------------------------------------------------------------------------

def bouncing_bubble_ammo(_: float) -> Icon:
    """Bouncing charge: a striped rubber bubble-ball springing off the ground, its dotted path arcing behind it
    and little impact dashes below."""
    icon = Icon(GRID)
    _, pink, _, _ = family("living")
    for index, (x, y) in enumerate(((2.5, 12.0), (4.5, 8.0), (7.5, 5.5), (11.0, 5.0), (14.0, 7.0))):
        disc(icon, x, y, 0.9 if index % 2 else 1.2, BUBBLE_LIGHT)
    cx, cy, radius = 19.0, 18.0, 8.5
    ball(icon, cx, cy, radius, rgba(BUBBLE), spec=False)
    band_highlight, band_light, band_body, band_shadow = tones(pink)
    stripe = math.radians(35)

    def stripes(x: float, y: float) -> tuple[int, int, int, int] | None:
        dx, dy = x - cx, y - cy
        if math.hypot(dx, dy) > radius - 0.4:
            return None
        across = dx * math.sin(stripe) - dy * math.cos(stripe)
        if abs(across) > 2.2 and abs(abs(across) - 6.2) > 1.0:
            return None
        facing = -(dx + dy) / (radius * math.sqrt(2.0))
        return band_light if facing > 0.2 else (band_body if facing > -0.45 else band_shadow)

    icon.paint(stripes)
    ellipse(icon, cx - 3.2, cy - 3.6, 2.4, 1.4, lighter(BUBBLE, 0.6), angle=math.radians(-40))
    icon.put(int(cx - 4), int(cy - 5), WHITE)
    for x0, x1, y in ((10.0, 13.0, 29.0), (17.0, 22.0, 30.0), (26.0, 29.0, 29.0)):
        line(icon, (x0, y), (x1, y), BUBBLE_LIGHT, 1.0)
    del band_highlight
    return icon


def piercing_bubble_ammo(_: float) -> Icon:
    """Piercing charge: a stretched lance of a bubble on a steel needle, punching through two shock rings."""
    icon = Icon(GRID)
    tail = (3.5, 28.5)
    for side in (-2.0, 0.0, 2.0):
        line(icon, along(tail, 0.0, side), along(tail, 3.5 - abs(side), side), rgba(BUBBLE_LIGHT, 200))
    ellipse(icon, *along(tail, 10.5), 7.5, 3.8, rgba(BUBBLE, 130), angle=AXIS, blend=True)
    ring(icon, *along(tail, 10.5), 7.0, 1.2, lambda theta: BUBBLE_LIGHT if math.sin(theta) < 0 else BUBBLE,
         ry=3.3, angle=AXIS)
    icon.put(*map(int, along(tail, 8.0, -1.6)), WHITE)
    tip = along(tail, 34.0)
    for distance, size in ((19.5, 6.4), (25.0, 5.0)):
        ring(icon, *along(tail, distance), size, 1.3, lambda theta: BUBBLE_LIGHT if math.cos(theta) < 0 else BUBBLE,
             ry=2.4, angle=AXIS + math.pi / 2, arc=(-math.pi, 0.0))
    polygon(icon, [tip, along(tail, 17.0, -2.2), along(tail, 16.0), along(tail, 17.0, 2.2)],
            banded(along(tail, 17.0), tip, [(1.0, STEEL)], 4.4))
    for distance, size in ((19.5, 6.4), (25.0, 5.0)):
        ring(icon, *along(tail, distance), size, 1.3, rgba(BUBBLE_GLOW), ry=2.4, angle=AXIS + math.pi / 2,
             arc=(0.0, math.pi))
    return icon


def splitter_bubble_ammo(_: float) -> Icon:
    """Splitter charge: a bubble cracking open and three small bubbles flying out of it in a fan."""
    icon = Icon(GRID)
    cx, cy = 11.0, 20.0
    bubble(icon, cx, cy, 8.5, BUBBLE, fill_alpha=90)
    polyline(icon, [(cx + 2.0, cy - 8.0), (cx + 0.5, cy - 4.5), (cx + 3.0, cy - 2.0), (cx + 1.0, cy + 1.5),
                    (cx + 4.0, cy + 3.5), (cx + 8.0, cy + 2.0)], WHITE)
    for theta, distance in ((-80.0, 15.5), (-45.0, 16.0), (-10.0, 15.5)):
        rad = math.radians(theta)
        x, y = cx + math.cos(rad) * distance, cy + math.sin(rad) * distance
        line(icon, (cx + math.cos(rad) * 9.5, cy + math.sin(rad) * 9.5),
             (x - math.cos(rad) * 4.0, y - math.sin(rad) * 4.0), rgba(BUBBLE_LIGHT, 200))
        bubble(icon, x, y, 3.6, BUBBLE_LIGHT, fill_alpha=110, rim_width=1.2, glint=False)
        icon.put(int(x - 1), int(y - 1), WHITE)
    return icon


def homing_bubble_ammo(_: float) -> Icon:
    """Homing charge: a bubble with little fins curving along a dotted path into a target reticle."""
    icon = Icon(GRID)
    _, ember, ember_light, _ = family("ember")
    tx, ty = 23.0, 9.0
    ring(icon, tx, ty, 6.2, 1.6, ember)
    for dx, dy in ((0, -1), (0, 1), (-1, 0), (1, 0)):
        line(icon, (tx + dx * 4.0, ty + dy * 4.0), (tx + dx * 8.3, ty + dy * 8.3), ember_light, 1.4)
    disc(icon, tx, ty, 1.3, ember_light)
    for index, t in enumerate((0.15, 0.32, 0.5, 0.68)):
        x = 9.0 + (tx - 9.0) * t
        y = 22.0 - math.sin(t * math.pi) * 9.0 + (ty - 22.0) * t * 0.4
        disc(icon, x, y, 0.9 if index % 2 else 1.1, BUBBLE_LIGHT)
    for side in (1.0, -1.0):
        polygon(icon, [(6.0, 25.0), (2.5 + side * 0.5, 23.5 + side * 3.0), (5.0 + side * 2.5, 28.5 - side * 1.5)],
                darker(STEEL, 0.1))
    bubble(icon, 8.0, 24.0, 5.4, BUBBLE, fill_alpha=110, rim_width=1.4)
    return icon


def explosive_bubble_ammo(_: float) -> Icon:
    """Explosive charge: a round orange bubble-bomb with a glowing core, a brass cap and a sparking fuse."""
    icon = Icon(GRID)
    deep, body, light, glow = family("ember")
    cx, cy = 14.5, 18.0
    polyline(icon, [(cx + 6.0, cy - 7.0), (cx + 8.5, cy - 10.5), (cx + 11.0, cy - 11.0)], rgba((120, 92, 70)), 1.4)
    star(icon, cx + 12.0, cy - 12.0, 4.2, 1.5, lambda x, y: rgba(glow), points=6)
    disc(icon, cx + 12.0, cy - 12.0, 1.0, WHITE)
    ball(icon, cx, cy, 10.0, body)
    disc(icon, cx + 0.5, cy + 0.5, 4.0, light)
    disc(icon, cx + 0.5, cy + 0.5, 2.0, glow)
    polygon(icon, rotated_rect(cx + 6.2, cy - 6.2, 3.6, 4.6, AXIS), banded((cx + 4.5, cy - 4.5), (cx + 8.0, cy - 8.0),
                                                                           [(1.0, BRASS)], 4.6))
    ring(icon, cx, cy, 6.5, 1.0, rgba(lighter(body, 0.3)), arc=(math.radians(-170), math.radians(-110)))
    del deep
    return icon


def sticky_bubble_ammo(_: float) -> Icon:
    """Sticky charge: a bubblegum bubble splatted onto a surface, stretched strings of goo holding it down."""
    icon = Icon(GRID)
    deep, pink, light, glow = family("living")
    splat = [(3.0, 27.0), (5.0, 23.5), (9.0, 24.5), (11.0, 21.5), (16.0, 22.5), (21.0, 21.0), (23.0, 24.0),
             (27.5, 23.0), (29.0, 27.0), (25.0, 29.0), (19.0, 28.0), (14.0, 29.5), (8.0, 28.5)]
    polygon(icon, splat, lambda x, y: lighter(pink, 0.15) if y < 25.5 else darker(pink, 0.2))
    cx, cy = 16.0, 13.0
    for start, end, width in (((10.0, 16.0), (6.5, 24.5), 1.6), ((22.0, 16.0), (25.5, 24.0), 1.6),
                              ((16.0, 20.0), (16.0, 24.0), 2.6)):
        line(icon, start, end, pink, width)
    ball(icon, cx, cy, 8.6, pink, ry=8.0)
    ellipse(icon, cx - 3.0, cy - 3.6, 2.8, 1.6, light, angle=math.radians(-30))
    icon.put(int(cx - 4), int(cy - 5), WHITE)
    for x, y in ((cx + 3.5, cy + 1.5), (cx - 1.0, cy + 3.5), (20.0, 25.5)):
        ring(icon, x, y, 1.2, 0.9, glow)
    for x, y in ((5, 9), (27, 7)):
        sparkle(icon, x, y, light)
    del deep
    return icon


def gravity_bubble_ammo(_: float) -> Icon:
    """Gravity charge: a deep blue well of a bubble with a tilted orbit ring and motes spiralling in."""
    icon = Icon(GRID)
    _, navy, magic, gold = family("singularity")
    cx, cy = 16.0, 16.0
    ring(icon, cx, cy, 14.0, 1.4, lambda theta: rgba(lighter(magic, 0.3)), ry=4.2, angle=math.radians(-20),
         arc=(-math.pi, 0.0))
    ball(icon, cx, cy, 9.0, magic, spec=False)
    disc(icon, cx + 0.5, cy + 0.5, 5.6, navy)
    ring(icon, cx + 0.5, cy + 0.5, 3.4, 1.0, lambda theta: magic if math.sin(theta * 2.0) > 0 else navy)
    disc(icon, cx + 0.5, cy + 0.5, 1.2, WHITE)
    ring(icon, cx, cy, 14.0, 1.4, lambda theta: rgba(lighter(magic, 0.5)), ry=4.2, angle=math.radians(-20),
         arc=(0.0, math.pi))
    for x, y in ((4, 9), (27, 23), (25, 6)):
        sparkle(icon, x, y, gold)
    return icon


def rainbow_ammo(phase: float) -> Icon:
    """Rainbow charge (animated): a bubble whose rainbow rim turns, its core cycling ice, fire, venom, storm."""
    icon = Icon(GRID)
    elements = ("frost", "ember", "venom", "storm")
    _, core_body, core_light, core_glow = family(elements[int(phase * len(elements)) % len(elements)])
    turn = phase * math.tau
    charge_shell(icon, rgba(film_colour(turn, 0.3)), fill_alpha=70)
    ring(icon, *CHARGE_CENTRE, CHARGE_RADIUS - 0.9, 1.8, lambda theta: film_colour(theta + turn, 0.7))
    cx, cy = CHARGE_CENTRE
    ball(icon, cx, cy, 5.0, core_light, spec=False)
    disc(icon, cx, cy, 2.6, core_glow)
    disc(icon, cx - 0.5, cy - 0.5, 1.0, WHITE)
    for index in range(3):
        theta = turn + index * math.tau / 3
        x, y = cx + math.cos(theta) * 7.0, cy + math.sin(theta) * 7.0
        disc(icon, x, y, 1.0, film_colour(theta, 0.6))
    del core_body
    return icon


def phantom_ammo(_: float) -> Icon:
    """Phantom charge: a translucent ghost of a bubble with dark eyes and a wispy tail trailing behind."""
    icon = Icon(GRID)
    _, body, light, glow = family("storm")
    ghost = rgba(lighter(light, 0.2), 170)
    cx, cy = 18.0, 13.0
    tail = [(cx - 7.5, cy), (cx - 9.0, cy + 6.0), (cx - 12.0, cy + 10.0), (cx - 14.0, cy + 16.0), (cx - 9.0, cy + 13.0),
            (cx - 6.0, cy + 15.5), (cx - 3.0, cy + 11.5), (cx + 1.0, cy + 13.0), (cx + 4.0, cy + 9.0), (cx + 7.5, cy + 4.0)]
    polygon(icon, tail, ghost)
    disc(icon, cx, cy, 8.0, ghost)
    ring(icon, cx, cy, 7.4, 1.4, rgba(glow, 230), arc=(-math.pi, -0.2))
    for dx in (-2.8, 2.2):
        ellipse(icon, cx + dx, cy, 1.2, 1.9, rgba((40, 52, 92)))
    for x, y in ((26, 22), (28, 17), (6, 4)):
        sparkle(icon, x, y, rgba(glow, 220))
    del body
    return icon


def chain_lightning_ammo(_: float) -> Icon:
    """Chain lightning charge: three bubbles linked into a triangle by crackling bolts."""
    icon = Icon(GRID)
    _, body, light, glow = family("storm")
    nodes = ((8.0, 23.0), (24.0, 22.0), (16.0, 8.0))
    for (ax, ay), (bx, by) in ((nodes[0], nodes[1]), (nodes[1], nodes[2]), (nodes[2], nodes[0])):
        points = [(ax, ay)]
        for step in range(1, 5):
            t = step / 5
            jag = 1.6 if step % 2 else -1.6
            nx, ny = -(by - ay), bx - ax
            length = math.hypot(nx, ny)
            points.append((ax + (bx - ax) * t + nx / length * jag, ay + (by - ay) * t + ny / length * jag))
        points.append((bx, by))
        polyline(icon, points, light, 1.6)
        polyline(icon, points, glow, 0.8)
    for x, y in nodes:
        bubble(icon, x, y, 4.8, body, fill_alpha=120, rim_width=1.3)
        disc(icon, x, y, 1.3, glow)
    return icon


def bubble_bee_ammo(_: float) -> Icon:
    """Bubble Bee charge: a striped soap bee curled up inside a bubble, wings folded against the film."""
    icon = Icon(GRID)
    _, honey, gold, cream = family("hive")
    cx, cy = 16.0, 16.0
    bubble(icon, cx, cy, 13.5, BUBBLE_LIGHT, fill_alpha=55, rim_width=1.6)
    ellipse(icon, cx - 1.5, cy - 5.5, 4.4, 2.6, rgba(WHITE, 200), angle=math.radians(-25))
    ellipse(icon, cx + 3.0, cy - 5.0, 4.0, 2.3, rgba(WHITE, 170), angle=math.radians(20))
    ball(icon, cx + 1.0, cy + 1.5, 6.4, gold, ry=4.8)
    for dx in (-1.0, 2.6):
        line(icon, (cx + dx, cy - 2.6), (cx + dx + 0.6, cy + 5.6), rgba((40, 32, 30)), 1.5)
    polygon(icon, [(cx + 7.0, cy + 1.0), (cx + 10.0, cy + 2.5), (cx + 6.6, cy + 3.4)], rgba((40, 32, 30)))
    ball(icon, cx - 6.0, cy + 0.5, 3.2, rgba((56, 44, 40)), spec=False)
    icon.put(int(cx - 7), int(cy - 0), WHITE)
    line(icon, (cx - 7.0, cy - 2.5), (cx - 9.0, cy - 5.5), rgba((56, 44, 40)))
    del honey, cream
    return icon


def jellyfish_ammo(_: float) -> Icon:
    """Jellyfish charge: a little translucent jellyfish, glowing dots in its bell, four wavy tentacles."""
    icon = Icon(GRID)
    _, violet, lilac, glow = family("portal")
    _, cyan, cyan_light, _ = family("storm")
    cx, top = 16.0, 4.0
    for index, x in enumerate((9.5, 13.5, 18.5, 22.5)):
        points = [(x + math.sin((y + index * 3) * 0.7) * 1.4, y) for y in range(15, 30, 2)]
        polyline(icon, points, cyan if index % 2 else cyan_light, 1.4)
    bell = [(cx - 10.0, top + 11.0)]
    for step in range(15):
        theta = math.pi + math.pi * step / 14
        bell.append((cx + math.cos(theta) * 10.0, top + 11.0 + math.sin(theta) * 10.0))
    for step in range(5):
        bell.append((cx + 10.0 - step * 5.0, top + 11.0 + (1.6 if step % 2 == 0 else 3.0)))
    polygon(icon, bell, lambda x, y: rgba(lilac, 200) if y < top + 6 else rgba(violet, 210))
    ring(icon, cx, top + 11.0, 9.3, 1.4, rgba(lighter(lilac, 0.4)), arc=(-math.pi, -1.9))
    for x, y in ((cx - 3.0, top + 8.0), (cx + 2.5, top + 6.5), (cx + 0.0, top + 11.0), (cx + 5.0, top + 10.5)):
        disc(icon, x, y, 1.0, glow)
    del cyan
    return icon


def foam_hound_ammo(phase: float) -> Icon:
    """Foam Hound charge (animated): a pup of white foam puffs bounding forward, ears flapping, tail up."""
    icon = Icon(GRID)
    hop = -round(3.0 * abs(math.sin(phase * math.tau)))
    stride = math.sin(phase * math.tau * 2.0)
    shadow = darker(FOAM, 0.25)
    ellipse(icon, 15.0, 29.5, 8.0, 1.4, rgba((40, 50, 80), 120))
    base_y = 20.0 + hop
    for x, swing in ((10.0, stride), (13.0, -stride), (19.0, -stride), (22.0, stride)):
        line(icon, (x, base_y + 2.0), (x + swing * 1.5, base_y + 7.0), shadow, 2.2)
    for x, y, r in ((9.0, base_y - 1.0, 3.6), (13.0, base_y, 4.2), (18.0, base_y - 0.5, 4.2)):
        ball(icon, x, y, r, FOAM, spec=False)
    ball(icon, 4.5, base_y - 5.0 + stride, 2.4, FOAM, spec=False)
    ball(icon, 23.0, base_y - 6.0, 5.0, FOAM, spec=False)
    ball(icon, 27.5, base_y - 4.6, 2.4, FOAM, spec=False)
    disc(icon, 29.0, base_y - 5.2, 1.0, rgba((60, 54, 70)))
    ear_tip = 21.0 - stride * 1.5
    polygon(icon, [(20.0, base_y - 9.0), (ear_tip - 2.0, base_y - 13.5), (23.5, base_y - 10.0)], shadow)
    disc(icon, 24.5, base_y - 7.0, 1.0, rgba((40, 52, 92)))
    icon.put(24, math.floor(base_y - 8.0), WHITE)
    for x, y in ((6.0, base_y + 4.0), (3.0, base_y - 1.0)):
        ring(icon, x, y, 1.1, 0.9, BUBBLE_LIGHT)
    return icon


def hydra_burst_ammo(_: float) -> Icon:
    """Hydra Burst charge: three serpent heads rearing from one bubble, each with glowing eyes."""
    icon = Icon(GRID)
    deep, scale, light, glow = family("serpent")
    base = (16.0, 25.0)
    necks = (((16.0, 21.0), (16.0, 14.0), (16.5, 7.0)), ((14.0, 22.0), (8.0, 17.0), (6.0, 11.0)),
             ((18.0, 22.0), (24.0, 17.5), (26.0, 12.0)))
    for points in necks:
        polyline(icon, [base, *points], scale, 3.2)
        polyline(icon, [base, *points], light, 1.0)
    for (_, _, (hx, hy)), facing in zip(necks, (0.0, -0.5, 0.5)):
        ellipse(icon, hx, hy - 1.0, 3.4, 2.6, scale, angle=facing)
        ellipse(icon, hx - 0.8, hy - 2.0, 1.6, 0.9, light, angle=facing)
        disc(icon, hx + 1.0, hy - 1.4, 0.8, glow)
    bubble(icon, *base, 6.0, scale, fill_alpha=140, rim_width=1.5)
    disc(icon, base[0], base[1], 2.2, glow)
    del deep
    return icon


# ---------------------------------------------------------------------------------------------------------------
# Experimental charges (animated)
# ---------------------------------------------------------------------------------------------------------------

def _mini_round(icon: Icon, cx: float, cy: float, length: float) -> None:
    """A tiny brass round with a bubble bullet, for icons that show a shot inside something."""
    base = along((cx, cy), -length / 2)
    polygon(icon, rotated_rect(*along(base, length * 0.3), length * 0.6, length * 0.45, AXIS), BRASS)
    disc(icon, *along(base, length * 0.75), length * 0.25, BUBBLE)


def bubbleception_ammo(phase: float) -> Icon:
    """Bubbleception charge (animated): a bubble holding a bubble holding a round; the inner one drifts and turns."""
    icon = Icon(GRID)
    turn = phase * math.tau
    bubble(icon, 16.0, 16.0, 13.5, BUBBLE_LIGHT, fill_alpha=50,
           rim=lambda theta: film_colour(theta + turn * 0.5, 0.45))
    ix, iy = 16.0 + math.cos(turn) * 2.0, 16.5 + math.sin(turn) * 1.5
    bubble(icon, ix, iy, 7.5, BUBBLE, fill_alpha=80, rim=lambda theta: film_colour(theta - turn, 0.6))
    _mini_round(icon, ix, iy, 6.5)
    return icon


def gunshot_bubble_ammo(phase: float) -> Icon:
    """Gunshot Bubble charge (animated): a bubble firing four mini bubbles that fly out and fade, over and over."""
    icon = Icon(GRID)
    cx, cy = 16.0, 16.0
    for index in range(4):
        theta = math.radians(-45 + index * 90)
        travel = (phase + index * 0.25) % 1.0
        distance = 7.5 + travel * 7.0
        x, y = cx + math.cos(theta) * distance, cy + math.sin(theta) * distance
        alpha = round(255 * (1.0 - travel * 0.6))
        line(icon, (cx + math.cos(theta) * 6.5, cy + math.sin(theta) * 6.5),
             (x - math.cos(theta) * 2.6, y - math.sin(theta) * 2.6), rgba(BUBBLE_LIGHT, alpha // 2), blend=True)
        bubble(icon, x, y, 2.6 - travel * 0.6, rgba(BUBBLE_LIGHT, alpha), fill_alpha=alpha // 2, rim_width=1.1,
               glint=False)
    pulse = 1.0 - abs(math.sin(phase * math.tau * 2.0)) * 0.6
    bubble(icon, cx, cy, 6.6 + pulse * 0.6, BUBBLE, fill_alpha=110, rim_width=1.5)
    star(icon, cx, cy, 2.6 + pulse, 1.0, rgba(BUBBLE_GLOW), points=4, angle=math.pi / 4)
    return icon


def soapworm_ammo(phase: float) -> Icon:
    """Soapworm charge (animated): a worm of soap bubbles crawling in a wave, a cheeky head with eyes."""
    icon = Icon(GRID)
    turn = phase * math.tau
    segments = 6
    for index in reversed(range(segments)):
        t = index / (segments - 1)
        x = 25.0 - t * 19.0
        y = 17.0 + math.sin(turn - t * 4.5) * 3.0 + t * 3.0
        radius = 5.0 - t * 2.3
        tint = rgba(film_colour(index * 0.9 + turn, 0.35)) if index else BUBBLE
        bubble(icon, x, y, radius, tint, fill_alpha=150, rim_width=1.2, glint=index == 0)
        if index == 0:
            for dx in (-1.6, 1.4):
                disc(icon, x + dx, y - 1.6, 0.9, rgba((40, 52, 92)))
            ring(icon, x + 0.3, y + 0.8, 1.8, 0.8, rgba((40, 52, 92)), arc=(0.4, 2.7))
            for dx in (-1.5, 1.5):
                line(icon, (x + dx, y - radius + 0.5), (x + dx * 1.8, y - radius - 2.5), BUBBLE_DEEP)
                disc(icon, x + dx * 1.8, y - radius - 2.5, 0.9, BUBBLE_GLOW)
    return icon


def recursive_bubble_ammo(phase: float) -> Icon:
    """Recursive charge (animated): one bubble, two, four - a fractal split; a glow runs from generation to
    generation."""
    icon = Icon(GRID)
    lit_generation = int(phase * 3.0) % 3
    big = (9.0, 22.0)
    medium = ((17.0, 18.5), (13.0, 12.0))
    small = ((24.0, 19.0), (22.5, 12.5), (17.5, 6.0), (10.5, 4.5))
    for index, (x, y) in enumerate(small):
        parent = medium[index // 2]
        line(icon, parent, (x, y), rgba(BUBBLE_LIGHT, 160), blend=True)
    for x, y in medium:
        line(icon, big, (x, y), rgba(BUBBLE_LIGHT, 160), blend=True)
    for generation, (points, radius) in enumerate(((((big),), 6.5), (medium, 4.2), (small, 2.7))):
        for x, y in points:
            tint = BUBBLE_GLOW if generation == lit_generation else BUBBLE
            bubble(icon, x, y, radius, tint, fill_alpha=140 if generation == lit_generation else 90,
                   rim_width=1.4 if radius > 3 else 1.1, glint=radius > 3)
    return icon


def bubble_barrage_ammo(phase: float) -> Icon:
    """Bubble Barrage charge (animated): a volley of eight film bubbles fanning out in a swirling cone."""
    icon = Icon(GRID)
    turn = phase * math.tau
    origin = (5.0, 27.0)
    for index in range(8):
        t = ((index / 8.0) + phase) % 1.0
        distance = 3.0 + t * 21.0
        swirl = math.sin(turn + index * 2.4) * (1.0 + t * 7.0)
        x, y = along(origin, distance, swirl)
        radius = 1.8 + t * 2.2
        bubble(icon, x, y, radius, rgba(film_colour(index * 0.8, 0.5)), fill_alpha=130, rim_width=1.1,
               glint=False)
        icon.put(int(x - radius * 0.4), int(y - radius * 0.4), WHITE)
    disc(icon, *origin, 2.4, rgba(BUBBLE_GLOW))
    return icon


def mimic_projectile_ammo(phase: float) -> Icon:
    """Mimic charge (animated): a round bubble mimic with eyes on top, chomping its toothy mouth."""
    icon = Icon(GRID)
    deep, pink, light, glow = family("living")
    gape = 0.5 + 0.5 * math.sin(phase * math.tau)
    cx, cy = 16.0, 17.0
    ball(icon, cx, cy, 11.5, pink, ry=10.5)
    mouth = 1.5 + gape * 5.0
    ellipse(icon, cx + 1.0, cy + 2.0, 8.5, mouth, rgba((70, 18, 40)))
    if mouth > 2.5:
        ellipse(icon, cx + 2.0, cy + 2.0 + mouth * 0.5, 4.0, max(1.0, mouth * 0.35), rgba((230, 80, 110)))
    for index in range(5):
        x = cx - 5.5 + index * 3.2
        polygon(icon, [(x - 1.2, cy + 2.0 - mouth), (x + 1.2, cy + 2.0 - mouth), (x, cy + 2.0 - mouth + 2.4)],
                rgba((250, 244, 230)))
        polygon(icon, [(x + 0.4, cy + 2.0 + mouth), (x + 2.6, cy + 2.0 + mouth), (x + 1.5, cy + 2.0 + mouth - 2.2)],
                rgba((250, 244, 230)))
    for dx in (-5.0, 3.0):
        ball(icon, cx + dx, cy - 8.5 - gape, 3.0, rgba(WHITE), spec=False)
        disc(icon, cx + dx + 0.8, cy - 8.2 - gape, 1.3, rgba((40, 30, 60)))
    ring(icon, cx, cy, 10.0, 1.0, rgba(light), arc=(math.radians(-170), math.radians(-120)))
    del deep, glow
    return icon


def _mini_gun(icon: Icon, cx: float, cy: float, facing: int, colour: tuple[int, int, int, int]) -> None:
    """A tiny side-view pistol of light centred at (cx, cy): barrel towards ``facing`` (+1 right, -1 left), a grip
    under its back end, a glowing bubble at the muzzle."""
    highlight, light, body, shadow = tones(colour)
    polygon(icon, rotated_rect(cx, cy - 1.0, 7.0, 2.6, 0.0), lambda x, y: light if y < cy - 1.0 else body)
    polygon(icon, [(cx - facing * 3.8, cy + 0.5), (cx - facing * 1.0, cy + 0.5), (cx - facing * 1.8, cy + 4.5),
                   (cx - facing * 4.6, cy + 4.5)], shadow)
    line(icon, (cx - 3.0, cy - 2.0), (cx + 3.0, cy - 2.0), highlight, 1.0)
    disc(icon, cx + facing * 5.3, cy - 1.0, 1.4, BUBBLE_GLOW)


def bubble_arsenal_ammo(phase: float) -> Icon:
    """Bubble Arsenal charge (animated): three mini pistols of light circling a golden core like a carousel,
    each aiming outwards."""
    icon = Icon(GRID)
    _, _, magic, gold = family("singularity")
    cx, cy = 16.0, 16.0
    turn = phase * math.tau / 3.0
    guns = [(turn + index * math.tau / 3.0 - math.pi / 2) for index in range(3)]
    positions = [(theta, cx + math.cos(theta) * 9.5, cy + math.sin(theta) * 8.0) for theta in guns]
    # Guns behind the core (upper half of the carousel) first, so the core hides them a little.
    positions.sort(key=lambda item: item[2])
    ring(icon, cx, cy, 9.5, 1.0, rgba(magic, 140), ry=8.0, blend=True)
    behind = [p for p in positions if p[2] < cy]
    front = [p for p in positions if p[2] >= cy]
    for _, x, y in behind:
        _mini_gun(icon, x, y, 1 if x >= cx else -1, rgba(BUBBLE))
    ball(icon, cx, cy, 4.8, gold)
    disc(icon, cx, cy, 1.8, rgba(lighter(gold, 0.6)))
    for _, x, y in front:
        _mini_gun(icon, x, y, 1 if x >= cx else -1, rgba(BUBBLE))
    return icon


# ---------------------------------------------------------------------------------------------------------------
# Crafting materials
# ---------------------------------------------------------------------------------------------------------------

def frost_core(_: float) -> Icon:
    """Frost Core: a hexagonal ice gem cut in six facets around a glowing blue heart, rimed with frost."""
    icon = Icon(GRID)
    deep, body, light, glow = family("frost")
    cx, cy, radius = 16.0, 16.0, 12.5
    corners = [(cx + math.cos(math.radians(60 * k - 90)) * radius, cy + math.sin(math.radians(60 * k - 90)) * radius)
               for k in range(6)]
    facet_tones = (light, glow, body, darker(body, 0.15), deep, body)
    for index in range(6):
        polygon(icon, [(cx, cy), corners[index], corners[(index + 1) % 6]], rgba(facet_tones[index]))
    inner = [(cx + (x - cx) * 0.45, cy + (y - cy) * 0.45) for x, y in corners]
    polygon(icon, inner, rgba(lighter(body, 0.2)))
    disc(icon, cx, cy, 3.2, glow)
    disc(icon, cx, cy, 1.6, WHITE)
    for x, y in corners:
        line(icon, (cx, cy), (x, y), rgba(lighter(glow, 0.2), 140), blend=True)
    for x, y, big in ((27, 4, True), (4, 26, False), (28, 25, False)):
        sparkle(icon, x, y, rgba(WHITE), big)
    return icon


def serpent_fang(_: float) -> Icon:
    """Serpent Fang: a long curved ivory fang growing from a turquoise scaled root, venom beading at its tip."""
    icon = Icon(GRID)
    deep, scale, light, glow = family("serpent")
    ivory = rgba((246, 236, 214))
    root, control, tip = (21.0, 7.0), (24.0, 22.0), (7.5, 27.0)

    def curve(t: float) -> Point:
        return ((1 - t) ** 2 * root[0] + 2 * (1 - t) * t * control[0] + t * t * tip[0],
                (1 - t) ** 2 * root[1] + 2 * (1 - t) * t * control[1] + t * t * tip[1])

    left, right = [], []
    steps = 14
    for step in range(steps + 1):
        t = step / steps
        x, y = curve(t)
        ax, ay = curve(min(1.0, t + 0.01))
        bx, by = curve(max(0.0, t - 0.01))
        dx, dy = ax - bx, ay - by
        length = math.hypot(dx, dy) or 1.0
        half = 4.2 * (1.0 - t) ** 0.85 + 0.2
        left.append((x - dy / length * half, y + dx / length * half))
        right.append((x + dy / length * half, y - dx / length * half))
    outline_points = right + list(reversed(left))
    polygon(icon, outline_points, ivory)
    polyline(icon, right[1:-2], darker(ivory, 0.22), 1.6)
    polyline(icon, [curve(t / 10) for t in range(1, 8)], lighter(ivory, 0.35), 1.0)
    ellipse(icon, root[0] - 0.5, root[1] - 1.0, 7.0, 4.2, scale, angle=math.radians(-20))
    for dx, dy, colour in ((-3.5, -1.0, light), (-0.5, -2.0, deep), (2.5, -2.5, light), (0.5, 1.0, light)):
        disc(icon, root[0] + dx, root[1] + dy, 1.1, colour)
    disc(icon, tip[0] - 1.0, tip[1] + 1.5, 1.8, glow)
    icon.put(int(tip[0] - 2), int(tip[1] + 1), WHITE)
    return icon


def phantom_essence(_: float) -> Icon:
    """Phantom Essence: a round glass flask with a ghostly cyan wisp flickering inside, stoppered with silver."""
    icon = Icon(GRID)
    _, body, light, glow = family("storm")
    cx, cy = 16.0, 19.0
    polygon(icon, rotated_rect(cx, 7.0, 6.0, 5.0, 0.0), rgba(lighter(BUBBLE_LIGHT, 0.2), 180))
    polygon(icon, rotated_rect(cx, 3.5, 3.0, 8.0, 0.0), STEEL)
    disc(icon, cx, cy, 10.0, rgba((210, 236, 255), 90))
    _flame(icon, cx, cy + 7.0, 14.0, 9.0, (rgba(body, 200), rgba(light, 230), rgba(glow)))
    for dx in (-2.0, 1.6):
        disc(icon, cx + dx, cy + 1.0, 0.8, rgba((40, 52, 92)))
    ring(icon, cx, cy, 9.3, 1.4, rgba(lighter(BUBBLE_LIGHT, 0.4), 230), arc=(-math.pi, -1.7))
    ring(icon, cx, cy, 9.4, 1.2, rgba(BUBBLE_LIGHT, 200), arc=(-1.7, math.pi))
    return icon


def bubble_singularity_core(phase: float) -> Icon:
    """Bubble Singularity Core (animated): a navy sphere ringed in gold, a rainbow vortex turning at its heart."""
    icon = Icon(GRID)
    _, navy, magic, gold = family("singularity")
    cx, cy = 16.0, 16.0
    turn = phase * math.tau
    ring(icon, cx, cy, 14.5, 1.6, lambda theta: gold if math.cos(theta) < 0.3 else darker(gold, 0.25), ry=4.0,
         angle=math.radians(-25), arc=(-math.pi, 0.0))
    ball(icon, cx, cy, 10.0, navy, spec=False)
    icon.paint(lambda x, y: film_colour(math.atan2(y - cy, x - cx) * 2.0 - turn + math.hypot(x - cx, y - cy) * 0.6,
                                        0.75) if math.hypot(x - cx, y - cy) < 5.6 else None)
    disc(icon, cx, cy, 1.6, WHITE)
    ring(icon, cx, cy, 7.8, 1.0, rgba(magic), arc=(math.radians(-170), math.radians(-100)))
    ring(icon, cx, cy, 14.5, 1.6, lambda theta: lighter(gold, 0.2), ry=4.0, angle=math.radians(-25),
         arc=(0.0, math.pi))
    sparkle(icon, 27, 5, rgba(gold), big=True)
    return icon


# ---------------------------------------------------------------------------------------------------------------
# Registry and output
# ---------------------------------------------------------------------------------------------------------------

AMMO: dict[str, IconSpec] = {
    "foam_arrow": IconSpec(foam_arrow),
    "reinforced_bolt": IconSpec(reinforced_bolt),
    "standard_bubble_ammo": IconSpec(standard_bubble_ammo),
    "dense_pearl_round": IconSpec(dense_pearl_round),
    "frost_bubble_ammo": IconSpec(frost_bubble_ammo),
    "ember_bubble_ammo": IconSpec(ember_bubble_ammo),
    "venom_bubble_ammo": IconSpec(venom_bubble_ammo),
    "electric_bubble_ammo": IconSpec(electric_bubble_ammo),
    "abyssal_ammo": IconSpec(abyssal_ammo),
    "celestial_ammo": IconSpec(celestial_ammo),
    "bouncing_bubble_ammo": IconSpec(bouncing_bubble_ammo),
    "piercing_bubble_ammo": IconSpec(piercing_bubble_ammo),
    "splitter_bubble_ammo": IconSpec(splitter_bubble_ammo),
    "homing_bubble_ammo": IconSpec(homing_bubble_ammo),
    "explosive_bubble_ammo": IconSpec(explosive_bubble_ammo),
    "sticky_bubble_ammo": IconSpec(sticky_bubble_ammo),
    "gravity_bubble_ammo": IconSpec(gravity_bubble_ammo),
    "rainbow_ammo": IconSpec(rainbow_ammo, FRAMES),
    "phantom_ammo": IconSpec(phantom_ammo),
    "chain_lightning_ammo": IconSpec(chain_lightning_ammo),
    "bubble_bee_ammo": IconSpec(bubble_bee_ammo),
    "jellyfish_ammo": IconSpec(jellyfish_ammo),
    "foam_hound_ammo": IconSpec(foam_hound_ammo, FRAMES),
    "hydra_burst_ammo": IconSpec(hydra_burst_ammo),
    "bubbleception_ammo": IconSpec(bubbleception_ammo, FRAMES),
    "gunshot_bubble_ammo": IconSpec(gunshot_bubble_ammo, FRAMES),
    "soapworm_ammo": IconSpec(soapworm_ammo, FRAMES),
    "recursive_bubble_ammo": IconSpec(recursive_bubble_ammo, FRAMES),
    "bubble_barrage_ammo": IconSpec(bubble_barrage_ammo, FRAMES),
    "mimic_projectile_ammo": IconSpec(mimic_projectile_ammo, FRAMES),
    "bubble_arsenal_ammo": IconSpec(bubble_arsenal_ammo, FRAMES),
}
"""Every ammunition icon, by item id (DESIGN.md section 3), base rounds first."""

MATERIALS: dict[str, IconSpec] = {
    "frost_core": IconSpec(frost_core),
    "serpent_fang": IconSpec(serpent_fang),
    "phantom_essence": IconSpec(phantom_essence),
    "bubble_singularity_core": IconSpec(bubble_singularity_core, FRAMES),
}
"""The ranger's new crafting materials, by item id."""


def render(spec: IconSpec) -> list[Pixels]:
    """Every frame of an icon, finished at 64 by 64."""
    return [finish(spec.build(frame / spec.frames), SCALE) for frame in range(spec.frames)]


def generated_model(name: str) -> dict[str, object]:
    """A flat item model showing ``textures/item/<name>.png``."""
    return {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD_ID}:item/{name}"}}


def contact_sheet(rendered: dict[str, list[Pixels]], path: Path) -> None:
    """Writes a labelled sheet: every icon at its size and at 32 and 16 pixels (as in a slot at GUI scale 2 and
    1) on a slot-grey and a dark backdrop, and the frames of every animated icon in a row.

    Raises:
        OSError: if the file cannot be written.
    """
    from PIL import Image, ImageDraw

    columns = 6
    cell_w, cell_h = 200, 112
    animated = {name: frames for name, frames in rendered.items() if len(frames) > 1}
    rows = math.ceil(len(rendered) / columns)
    strip_h = 84
    sheet = Image.new("RGBA", (columns * cell_w, rows * cell_h + len(animated) * strip_h + 30), (40, 40, 52, 255))
    draw = ImageDraw.Draw(sheet)

    def image(pixels: Pixels) -> Image.Image:
        flat = bytes(channel for row in pixels for pixel in row for channel in pixel)
        return Image.frombytes("RGBA", (len(pixels[0]), len(pixels)), flat)

    for index, (name, frames) in enumerate(rendered.items()):
        x, y = (index % columns) * cell_w, (index // columns) * cell_h
        icon = image(frames[0])
        draw.rectangle((x + 4, y + 4, x + 72, y + 72), fill=(139, 139, 139, 255))
        sheet.alpha_composite(icon, (x + 6, y + 6))
        draw.rectangle((x + 80, y + 4, x + 116, y + 40), fill=(139, 139, 139, 255))
        sheet.alpha_composite(icon.resize((32, 32), Image.BOX), (x + 82, y + 6))
        draw.rectangle((x + 124, y + 4, x + 144, y + 24), fill=(139, 139, 139, 255))
        sheet.alpha_composite(icon.resize((16, 16), Image.BOX), (x + 126, y + 6))
        draw.rectangle((x + 80, y + 46, x + 116, y + 82), fill=(22, 22, 30, 255))
        sheet.alpha_composite(icon.resize((32, 32), Image.BOX), (x + 82, y + 48))
        draw.text((x + 6, y + 80), name, fill=(235, 235, 245, 255))
    top = rows * cell_h + 20
    draw.text((6, top - 16), "animated (frames left to right):", fill=(235, 235, 245, 255))
    for row, (name, frames) in enumerate(animated.items()):
        y = top + row * strip_h
        draw.text((6, y + 30), name, fill=(235, 235, 245, 255))
        for frame_index, frame in enumerate(frames):
            sheet.alpha_composite(image(frame), (180 + frame_index * 70, y + 4))
    path.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(path)


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate the ranger ammunition and material icons.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    parser.add_argument("--sheet", type=Path, help="also write a labelled contact sheet PNG here")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    assets = args.resources / "assets" / MOD_ID
    written = 0
    rendered: dict[str, list[Pixels]] = {}
    try:
        for name, spec in {**AMMO, **MATERIALS}.items():
            frames = render(spec)
            rendered[name] = frames
            texture = assets / "textures" / "item" / f"{name}.png"
            write_png(texture, stack_frames(frames))
            mcmeta = texture.with_name(texture.name + ".mcmeta")
            if spec.frames > 1:
                write_mcmeta(mcmeta, FRAMETIME)
                written += 1
            elif mcmeta.exists():
                mcmeta.unlink()
            write_json(assets / "models" / "item" / f"{name}.json", generated_model(name))
            written += 2
        if args.sheet is not None:
            contact_sheet(rendered, args.sheet)
            written += 1
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {written} files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
