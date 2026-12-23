#!/usr/bin/env python3
"""Generate the 3D models, textures and item models of the warrior weapons.

Every weapon is drawn in code (``WarriorWeaponRenderer.java``) from a box model written here to
``assets/bubblegun/item_models/<id>.json`` (the format of ``JsonBoxModels``) with its texture
``textures/item/<id>_model.png``. The weapon lies along -z from the grip at the origin; units are model pixels.
Boxes may be turned around a pivot, so curved blades are built from short turned segments. Groups:

* ``body``: the solid parts (metal, wood, leather, the blade);
* ``glass``: see-through parts (glass beads, crystal shells);
* ``glow``: full-bright parts (magic cores, glowing edges and lines).

The textures are painted in the shared hand-painted style (``art_style``) per material.

Usage:
    python3 tools/generate_warrior_assets.py [--resources DIR]
"""

from __future__ import annotations

import argparse
import math
import sys
from dataclasses import dataclass, field
from pathlib import Path
from typing import Callable

import art_style
from generate_armor_assets import MOD_ID, write_json, write_png
from generate_textures import Canvas, Palette, Pixels, TextureCanvas, paint_face_rect

DEFAULT_RESOURCES = Path("src/main/resources")
GROUPS = ("body", "glass", "glow")


@dataclass(frozen=True)
class Box:
    """One box of a weapon model.

    ``origin`` is its corner with the smallest coordinates (before turning) and ``size`` its whole-pixel size; it
    turns by ``rotation`` (degrees, x/y/z) around ``pivot``. ``inflate`` grows it on every side without changing
    its texture. ``material`` names an entry of the weapon's materials.
    """

    group: str
    material: str
    origin: tuple[float, float, float]
    size: tuple[int, int, int]
    pivot: tuple[float, float, float] = (0.0, 0.0, 0.0)
    rotation: tuple[float, float, float] = (0.0, 0.0, 0.0)
    inflate: float = 0.0

    def __post_init__(self) -> None:
        if self.group not in GROUPS:
            raise ValueError(f"unknown group {self.group!r}")
        if any(side <= 0 for side in self.size):
            raise ValueError(f"box size must be positive, got {self.size}")


@dataclass(frozen=True)
class Material:
    """How one material is painted: a palette, a finish and an optional extra painter run on every face."""

    palette: Palette
    finish: str | None = None
    extra: Callable[[TextureCanvas, int, int, int, int], None] | None = None


Point = tuple[float, float, float]


@dataclass(frozen=True)
class Edge:
    """A cutting edge (or striking face): points along it from root to tip, and at every point the unit direction
    it cuts towards (out of the edge, in the blade's plane)."""

    points: list[Point]
    normals: list[Point]

    def __post_init__(self) -> None:
        if len(self.points) < 2 or len(self.points) != len(self.normals):
            raise ValueError("an edge needs two or more points, each with a normal")


@dataclass(frozen=True)
class Blade:
    """One striking part of a weapon: the line its trail sweeps (from the inner end to the outer end, which leads
    the trail's brightest side) and its cutting edges. ``mode`` says how the trail is lit along the line:
    ``tip`` (brightest at the outer end, a blade or a point) or ``edge`` (evenly, a broad edge or a fist)."""

    trail: list[Point]
    edges: list[Edge]
    mode: str = "tip"

    def __post_init__(self) -> None:
        if len(self.trail) < 2:
            raise ValueError("a trail line needs two or more points")
        if self.mode not in ("tip", "edge"):
            raise ValueError(f"unknown trail mode {self.mode!r}")


@dataclass(frozen=True)
class Anchors:
    """Where a weapon is held and where it cuts, in model pixels (grip at the origin, the weapon along -z):

    * ``pivot``: its balance point, which spinning moves turn it around;
    * ``support``: where the second hand holds a two-handed weapon (``None`` for one hand);
    * ``forward``: the way the weapon points;
    * ``blades``: its striking parts; the first one's root and tip are the weapon's blade root and tip.
    """

    pivot: Point
    support: Point | None
    blades: list[Blade]
    forward: Point = (0.0, 0.0, -1.0)

    def to_json(self) -> dict[str, object]:
        """The anchors as JSON for ``BladeAnchors`` (rounded to 1/1000 of a pixel)."""
        def rounded(point: Point) -> list[float]:
            return [round(value, 3) + 0.0 for value in point]

        first = self.blades[0].trail
        return {
            "pivot": rounded(self.pivot),
            "grip": [0.0, 0.0, 0.0],
            "support": rounded(self.support) if self.support is not None else None,
            "blade_root": rounded(first[0]),
            "blade_tip": rounded(first[-1]),
            "forward": rounded(self.forward),
            "blades": [{
                "mode": blade.mode,
                "trail": [rounded(point) for point in blade.trail],
                "edges": [{"points": [rounded(point) for point in edge.points],
                           "normals": [rounded(normal) for normal in edge.normals]} for edge in blade.edges],
            } for blade in self.blades],
        }


@dataclass
class Weapon:
    """One weapon: its id, its boxes and its materials, and the size of its texture atlas (model pixels).
    ``is_item`` is false for the second half of a pair, which is drawn by its weapon's renderer but is no item of
    its own (so it gets no item model). ``anchors`` says where it is held and where it cuts."""

    id: str
    boxes: list[Box]
    materials: dict[str, Material]
    atlas: tuple[int, int] = (128, 128)
    is_item: bool = True
    placed: list[tuple[Box, int, int]] = field(default_factory=list)
    anchors: Anchors | None = None

    def validate(self) -> None:
        """Raise ValueError if a box names a material the weapon does not have."""
        for box in self.boxes:
            if box.material not in self.materials:
                raise ValueError(f"{self.id}: unknown material {box.material!r}")


# ---------------------------------------------------------------------------------------------------------------
# Building blocks
# ---------------------------------------------------------------------------------------------------------------

def segment_chain(group: str, material: str, start: tuple[float, float, float], lengths: list[int],
                  angles: list[float], heights: list[int], thickness: int = 1, below: float = 0.5,
                  inflate: float = 0.0) -> list[Box]:
    """A curved strip along -z made of turned segments (a blade, a hook): segment i starts where the previous
    ends, is ``lengths[i]`` long and turned ``angles[i]`` degrees around x (negative curves up, towards -y).
    ``below`` is the share of each segment's height under its spine line (0 = all above, 1 = all below)."""
    if not len(lengths) == len(angles) == len(heights):
        raise ValueError("segment lists must be the same length")
    boxes: list[Box] = []
    x, y, z = start
    for length, angle, height in zip(lengths, angles, heights):
        top = y - height * (1.0 - below)
        boxes.append(Box(group, material, (x - thickness / 2.0, top, z - length), (thickness, height, length),
                         pivot=(x, y, z), rotation=(angle, 0.0, 0.0), inflate=inflate))
        radians = math.radians(angle)
        # The segment's end: from (y, z) along -z turned by the angle (positive angle turns -z towards +y).
        y += length * math.sin(radians)
        z -= length * math.cos(radians)
    return boxes


def chain_edge(start: Point, lengths: list[float], angles: list[float], offset: float = 0.0,
               side: float = 1.0) -> Edge:
    """The line along a ``segment_chain`` (same start, lengths and angles), moved ``offset`` pixels to each
    segment's local +y side, with normals pointing to its ``side`` (+1: local +y, -1: local -y). At a joint the
    two segments' offsets and normals are averaged, so the line stays continuous.

    Raises:
        ValueError: if the lists differ in length or are empty.
    """
    if not lengths or len(lengths) != len(angles):
        raise ValueError("an edge chain needs matching, non-empty lengths and angles")
    sides = [(0.0, math.cos(math.radians(angle)), math.sin(math.radians(angle))) for angle in angles]
    spine: list[Point] = [start]
    x, y, z = start
    for length, angle in zip(lengths, angles):
        radians = math.radians(angle)
        y += length * math.sin(radians)
        z -= length * math.cos(radians)
        spine.append((x, y, z))
    points: list[Point] = []
    normals: list[Point] = []
    for index, (px, py, pz) in enumerate(spine):
        before = sides[max(0, index - 1)]
        after = sides[min(len(sides) - 1, index)]
        normal = normalized((0.0, before[1] + after[1], before[2] + after[2]))
        points.append((px, py + normal[1] * offset, pz + normal[2] * offset))
        normals.append((0.0, normal[1] * side, normal[2] * side))
    return Edge(points, normals)


def straight_edge(start: Point, end: Point, normal: Point, count: int = 4) -> Edge:
    """A straight edge from ``start`` to ``end`` in ``count`` points, all cutting towards ``normal``."""
    if count < 2:
        raise ValueError("a straight edge needs two or more points")
    points = [tuple(a + (b - a) * index / (count - 1) for a, b in zip(start, end)) for index in range(count)]
    return Edge(points, [normalized(normal)] * count)


def normalized(vector: Point) -> Point:
    """The vector scaled to length 1.

    Raises:
        ValueError: for a zero vector.
    """
    length = math.sqrt(sum(value * value for value in vector))
    if length < 1e-9:
        raise ValueError("cannot normalise a zero vector")
    return (vector[0] / length, vector[1] / length, vector[2] / length)


def ring(group: str, material: str, z: float, size: int = 2, inflate: float = 0.25) -> Box:
    """A band around a square shaft at depth z."""
    half = size / 2.0
    return Box(group, material, (-half, -half, z - 0.5), (size, size, 1), inflate=inflate)


# ---------------------------------------------------------------------------------------------------------------
# Painters
# ---------------------------------------------------------------------------------------------------------------

def nacre(canvas: TextureCanvas, left: int, top: int, width: int, height: int) -> None:
    """A soft mother-of-pearl sheen swirling over a face."""
    scale = canvas.scale
    for ty in range(top * scale, (top + height) * scale):
        for tx in range(left * scale, (left + width) * scale):
            hue = (tx * 0.011 + ty * 0.017 + 0.1 * math.sin(tx * 0.05)) % 1.0
            base = canvas.pixels[ty][tx]
            if base[3]:
                canvas.set_texel(tx, ty, art_style.mix(base, art_style.rainbow(hue, 0.35, 1.0), 0.18))


def rainbow_edge(canvas: TextureCanvas, left: int, top: int, width: int, height: int) -> None:
    """A bright rainbow running along a face."""
    scale = canvas.scale
    for ty in range(top * scale, (top + height) * scale):
        for tx in range(left * scale, (left + width) * scale):
            canvas.set_texel(tx, ty, art_style.rainbow(((tx + ty) * 0.013) % 1.0, 0.5, 1.0))


def scratches(canvas: TextureCanvas, left: int, top: int, width: int, height: int) -> None:
    """A few light scratches across dark metal."""
    scale = canvas.scale
    seed = left * 31 + top * 17
    for index in range(max(1, width * height // 24)):
        x0 = left * scale + (seed * (index + 3) * 7) % max(1, width * scale)
        y0 = top * scale + (seed * (index + 5) * 13) % max(1, height * scale)
        for step in range(scale * 2):
            tx, ty = x0 + step, y0 + step // 2
            if left * scale <= tx < (left + width) * scale and top * scale <= ty < (top + height) * scale:
                canvas.set_texel(tx, ty, art_style.lit(canvas.pixels[ty][tx], 0.35))


# ---------------------------------------------------------------------------------------------------------------
# Abyssal Glaive
# ---------------------------------------------------------------------------------------------------------------

GLAIVE_SHAFT: Palette = ((90, 100, 150, 255), (52, 58, 98, 255), (32, 34, 66, 255), (14, 14, 32, 255))
GLAIVE_WRAP: Palette = ((90, 170, 170, 255), (44, 110, 120, 255), (24, 66, 80, 255), (10, 30, 40, 255))
GLAIVE_GOLD: Palette = ((255, 236, 170, 255), (220, 170, 72, 255), (150, 104, 36, 255), (70, 42, 14, 255))
GLAIVE_BLADE: Palette = ((150, 160, 210, 255), (78, 82, 140, 255), (44, 44, 92, 255), (18, 16, 44, 255))
GLAIVE_CORE: Palette = ((220, 255, 250, 255), (110, 250, 235, 255), (40, 210, 205, 255), (20, 150, 160, 255))
GLAIVE_BEAD: Palette = ((235, 250, 255, 200), (170, 225, 250, 120), (120, 180, 235, 160), (70, 110, 190, 210))


def glaive() -> Weapon:
    """Abyssal Glaive: a long dark pole with brass rings and dangling glass beads, a leather grip, a gold socket,
    and a great upward-curving blade of dark mother-of-pearl with a rainbow edge and a turquoise core."""
    boxes = [
        Box("body", "shaft", (-1.0, -1.0, -28.0), (2, 2, 34), inflate=-0.1),
        Box("body", "wrap", (-1.0, -1.0, -4.0), (2, 2, 8), inflate=0.12),
        ring("body", "gold", -4.5), ring("body", "gold", 4.5),
        ring("body", "gold", -14.0), ring("body", "gold", -24.0),
        Box("body", "gold", (-1.0, -1.0, 6.0), (2, 2, 2), inflate=0.2),
        Box("body", "shaft", (-0.5, -0.5, 8.0), (1, 1, 2)),
        # Socket and the blade's guard.
        Box("body", "gold", (-1.5, -1.5, -32.0), (3, 3, 4), inflate=0.1),
        Box("body", "gold", (-1.0, -3.5, -31.0), (2, 7, 1), inflate=0.05),
        # A small back hook under the socket.
        *segment_chain("body", "blade", (0.0, 1.5, -30.0), [2, 2], [35.0, 70.0], [2, 1]),
        # The great blade: a chain of segments curving up (towards -y), widest near the base.
        *segment_chain("body", "blade", (0.0, 0.0, -32.0), [4, 4, 4, 4, 3],
                       [-4.0, -10.0, -18.0, -28.0, -40.0], [6, 6, 5, 4, 2], below=0.35),
        # Its rainbow edge along the top (outer) curve.
        *segment_chain("glow", "edge", (0.0, -3.6, -32.0), [4, 4, 4, 4, 3],
                       [-4.0, -10.0, -18.0, -28.0, -40.0], [1, 1, 1, 1, 1], inflate=0.08),
        # The turquoise core set in the blade near its base, in a glass setting.
        Box("glow", "core", (-1.5, -2.5, -35.5), (3, 3, 3), pivot=(0.0, -1.0, -34.0), rotation=(0.0, 0.0, 45.0)),
        Box("glass", "bead", (-1.0, -3.0, -36.0), (2, 4, 4), inflate=0.3),
        # Beads hanging from the rings.
        Box("body", "gold", (-0.5, 1.0, -14.5), (1, 2, 1)),
        Box("glass", "bead", (-0.5, 3.0, -14.5), (1, 1, 1), inflate=0.25),
        Box("body", "gold", (-0.5, 1.0, -24.5), (1, 3, 1)),
        Box("glass", "bead", (-0.5, 4.0, -24.5), (1, 1, 1), inflate=0.3),
    ]
    materials = {
        "shaft": Material(GLAIVE_SHAFT, "metal", scratches),
        "wrap": Material(GLAIVE_WRAP, "rubber"),
        "gold": Material(GLAIVE_GOLD, "metal"),
        "blade": Material(GLAIVE_BLADE, "metal", nacre),
        "edge": Material(GLAIVE_CORE, "glass", rainbow_edge),
        "core": Material(GLAIVE_CORE, "gem"),
        "bead": Material(GLAIVE_BEAD, "glass"),
    }
    edge = chain_edge((0.0, -3.6, -32.0), [4, 4, 4, 4, 3], [-4.0, -10.0, -18.0, -28.0, -40.0], side=-1.0)
    # The trail runs up the pole and out along the rainbow edge, so it shows the whole reach of the weapon.
    trail = [(0.0, 0.0, -12.0), (0.0, 0.0, -22.0), (0.0, -1.8, -31.0), *edge.points]
    anchors = Anchors(pivot=(0.0, 0.0, -16.0), support=(0.0, 0.0, 6.0), blades=[Blade(trail, [edge])])
    return Weapon("abyssal_glaive", boxes, materials, anchors=anchors)


# ---------------------------------------------------------------------------------------------------------------
# Shared pieces of the heavy weapons
# ---------------------------------------------------------------------------------------------------------------

def embers(canvas: TextureCanvas, left: int, top: int, width: int, height: int) -> None:
    """Hot flecks scattered over dark metal, as if it had just left the forge."""
    scale = canvas.scale
    for ty in range(top * scale, (top + height) * scale):
        for tx in range(left * scale, (left + width) * scale):
            if (tx * 73 + ty * 151) % 97 == 0 and canvas.pixels[ty][tx][3]:
                canvas.set_texel(tx, ty, (255, 150, 60, 255))


def crack(group: str, material: str, start: tuple[float, float, float], lengths: list[int], angles: list[float],
          thickness: int = 2) -> list[Box]:
    """A thin glowing crack running over both faces of a blade ``thickness`` pixels thick (a zigzag strip one pixel
    high, standing a hair proud of the faces)."""
    return segment_chain(group, material, start, lengths, angles, [1] * len(lengths), thickness=thickness,
                         inflate=0.06)


# ---------------------------------------------------------------------------------------------------------------
# Dragon Slayer
# ---------------------------------------------------------------------------------------------------------------

SLAYER_STEEL: Palette = ((150, 158, 176, 255), (92, 98, 116, 255), (56, 60, 76, 255), (26, 28, 38, 255))
SLAYER_EDGE: Palette = ((205, 212, 226, 255), (150, 158, 178, 255), (98, 104, 124, 255), (48, 52, 66, 255))
SLAYER_GUARD: Palette = ((120, 128, 150, 255), (70, 76, 98, 255), (40, 44, 62, 255), (18, 20, 30, 255))
SLAYER_WRAP: Palette = ((150, 108, 78, 255), (104, 70, 48, 255), (66, 42, 28, 255), (32, 20, 14, 255))
SLAYER_CRACK: Palette = ((225, 245, 255, 255), (130, 205, 255, 255), (60, 150, 240, 255), (30, 90, 200, 255))
SLAYER_PEARL: Palette = ((255, 252, 245, 230), (235, 230, 238, 200), (200, 205, 230, 190), (150, 160, 205, 220))


def dragon_slayer() -> Weapon:
    """Dragon Slayer: a slab of a sword, far too big to be a sword: a blade 44 pixels long and 9 wide with a
    chipped, uneven edge, glowing blue cracks running through the steel, a massive cross guard hung with pearl
    drops, and a long leather-wrapped grip with a heavy pommel."""
    boxes = [
        # Grip, pommel and guard.
        Box("body", "wrap", (-1.0, -1.0, -5.0), (2, 2, 11), inflate=0.1),
        ring("body", "guard", 0.0, inflate=0.2),
        Box("body", "guard", (-1.5, -1.5, 6.0), (3, 3, 2), inflate=0.1),
        Box("glass", "pearl", (-1.0, -1.0, 8.0), (2, 2, 1), inflate=0.15),
        Box("body", "guard", (-2.0, -7.0, -7.0), (4, 14, 2), inflate=0.05),
        Box("body", "guard", (-1.5, -8.5, -6.5), (3, 2, 1)),
        Box("body", "guard", (-1.5, 6.5, -6.5), (3, 2, 1)),
        # Pearl drops hanging from the guard's ends.
        Box("body", "guard", (-0.5, -9.5, -6.5), (1, 1, 1)),
        Box("glass", "pearl", (-0.5, -11.0, -6.5), (1, 2, 1), inflate=0.2),
        Box("body", "guard", (-0.5, 8.5, -6.5), (1, 1, 1)),
        Box("glass", "pearl", (-0.5, 9.5, -6.5), (1, 2, 1), inflate=0.2),
        # The blade: one broad slab, a blunt taper at the end.
        Box("body", "steel", (-1.0, -4.5, -47.0), (2, 9, 40)),
        Box("body", "steel", (-1.0, -3.5, -50.0), (2, 7, 3)),
        Box("body", "steel", (-0.5, -2.0, -52.0), (1, 4, 2)),
        # Its edges, chipped: a lighter strip on each side with notches knocked out of it.
        Box("body", "edge", (-0.5, -5.0, -26.0), (1, 1, 18)),
        Box("body", "edge", (-0.5, -5.0, -40.0), (1, 1, 12)),
        Box("body", "edge", (-0.5, -5.0, -47.0), (1, 1, 5)),
        Box("body", "edge", (-0.5, 4.0, -21.0), (1, 1, 13)),
        Box("body", "edge", (-0.5, 4.0, -36.0), (1, 1, 13)),
        Box("body", "edge", (-0.5, 4.0, -47.0), (1, 1, 9)),
        # A fuller down the middle of the first third.
        Box("body", "guard", (-1.0, -1.0, -20.0), (2, 2, 12), inflate=0.04),
        # Glowing cracks through the steel.
        *crack("glow", "crack", (0.0, -2.0, -22.0), [5, 4, 6, 3], [25.0, -30.0, 15.0, -40.0]),
        *crack("glow", "crack", (0.0, 2.0, -33.0), [4, 5, 4], [-20.0, 30.0, -10.0]),
        *crack("glow", "crack", (0.0, -1.0, -41.0), [3, 4], [35.0, -25.0]),
        # The dragon's heart: a glowing stone set where blade meets guard.
        Box("glow", "crack", (-1.5, -1.5, -10.0), (3, 3, 3), inflate=0.05),
        Box("glass", "pearl", (-1.5, -2.0, -10.5), (3, 4, 4), inflate=0.15),
    ]
    materials = {
        "wrap": Material(SLAYER_WRAP, "rubber"),
        "guard": Material(SLAYER_GUARD, "metal", scratches),
        "steel": Material(SLAYER_STEEL, "metal", scratches),
        "edge": Material(SLAYER_EDGE, "metal"),
        "crack": Material(SLAYER_CRACK, "glass"),
        "pearl": Material(SLAYER_PEARL, "glass", nacre),
    }
    blade = Blade([(0.0, 0.0, -8.0), (0.0, 0.0, -22.0), (0.0, 0.0, -36.0), (0.0, 0.0, -47.0), (0.0, 0.0, -52.0)],
                  [straight_edge((0.0, -5.0, -8.0), (0.0, -5.0, -47.0), (0.0, -1.0, 0.0)),
                   straight_edge((0.0, 4.5, -8.0), (0.0, 4.5, -47.0), (0.0, 1.0, 0.0))])
    anchors = Anchors(pivot=(0.0, 0.0, -14.0), support=(0.0, 0.0, 4.0), blades=[blade])
    return Weapon("dragon_slayer", boxes, materials, atlas=(128, 256), anchors=anchors)


# ---------------------------------------------------------------------------------------------------------------
# Cataclysm Maul
# ---------------------------------------------------------------------------------------------------------------

MAUL_HAFT: Palette = ((128, 104, 88, 255), (88, 66, 54, 255), (56, 40, 34, 255), (26, 18, 16, 255))
MAUL_STONE: Palette = ((136, 140, 160, 255), (88, 92, 114, 255), (56, 58, 78, 255), (26, 26, 40, 255))
MAUL_BRONZE: Palette = ((240, 196, 140, 255), (196, 136, 76, 255), (128, 80, 40, 255), (60, 34, 16, 255))
MAUL_CORE: Palette = ((255, 245, 255, 255), (230, 160, 255, 255), (170, 90, 240, 255), (100, 40, 190, 255))
MAUL_CRYSTAL: Palette = ((245, 225, 255, 200), (210, 170, 255, 140), (160, 110, 235, 170), (100, 60, 190, 220))


def cataclysm_maul() -> Weapon:
    """Cataclysm Maul: a stone head the size of an anvil, faced with bronze on both striking sides, a violet core
    glowing through a slot in its flanks and violet crystals growing from its crown, on a thick banded haft."""
    boxes = [
        Box("body", "haft", (-1.0, -1.0, -26.0), (2, 2, 33), inflate=0.15),
        Box("body", "bronze", (-1.5, -1.5, 7.0), (3, 3, 2), inflate=0.05),
        ring("body", "bronze", -4.0, inflate=0.35), ring("body", "bronze", 4.0, inflate=0.35),
        ring("body", "bronze", -12.0, inflate=0.35), ring("body", "bronze", -20.0, inflate=0.35),
        # Langets holding the head on.
        Box("body", "bronze", (-1.5, -1.5, -27.0), (3, 3, 3), inflate=0.1),
        # The head: a stone block, bronze faces on both striking sides (along y), bands around it.
        Box("body", "stone", (-3.5, -5.0, -34.0), (7, 10, 7)),
        Box("body", "bronze", (-4.0, -6.0, -34.5), (8, 1, 8)),
        Box("body", "bronze", (-4.0, 5.0, -34.5), (8, 1, 8)),
        Box("body", "bronze", (-3.5, -3.0, -34.0), (7, 1, 7), inflate=0.2),
        Box("body", "bronze", (-3.5, 2.0, -34.0), (7, 1, 7), inflate=0.2),
        # The core glows through slots in both flanks.
        Box("glow", "core", (-3.5, -1.5, -32.0), (7, 3, 3), inflate=0.08),
        # Crystals growing from the crown.
        Box("glass", "crystal", (-1.0, -1.0, -38.0), (2, 2, 4), pivot=(0.0, 0.0, -34.0), rotation=(0.0, 0.0, 45.0)),
        Box("glass", "crystal", (-1.0, -3.0, -37.0), (2, 2, 3), pivot=(0.0, -2.0, -34.0),
            rotation=(-25.0, 0.0, 0.0)),
        Box("glass", "crystal", (-1.0, 1.0, -37.0), (2, 2, 3), pivot=(0.0, 2.0, -34.0), rotation=(25.0, 0.0, 0.0)),
        Box("glow", "core", (-0.5, -0.5, -37.0), (1, 1, 3)),
    ]
    materials = {
        "haft": Material(MAUL_HAFT, "wood"),
        "stone": Material(MAUL_STONE, "metal", scratches),
        "bronze": Material(MAUL_BRONZE, "metal"),
        "core": Material(MAUL_CORE, "gem"),
        "crystal": Material(MAUL_CRYSTAL, "glass"),
    }
    # The head strikes with its bronze faces (along y); the trail sweeps the haft's end and the head.
    head = Blade([(0.0, 0.0, -18.0), (0.0, 0.0, -27.0), (0.0, 0.0, -34.0), (0.0, 0.0, -38.0)],
                 [straight_edge((0.0, -6.0, -27.5), (0.0, -6.0, -34.5), (0.0, -1.0, 0.0), 3),
                  straight_edge((0.0, 6.0, -27.5), (0.0, 6.0, -34.5), (0.0, 1.0, 0.0), 3)])
    anchors = Anchors(pivot=(0.0, 0.0, -20.0), support=(0.0, 0.0, 5.0), blades=[head])
    return Weapon("cataclysm_maul", boxes, materials, anchors=anchors)



# ---------------------------------------------------------------------------------------------------------------
# Tidal Breaker
# ---------------------------------------------------------------------------------------------------------------

TIDAL_HAFT: Palette = ((92, 126, 148, 255), (48, 82, 112, 255), (24, 48, 76, 255), (10, 24, 44, 255))
TIDAL_STEEL: Palette = ((126, 208, 220, 255), (54, 146, 174, 255), (24, 82, 120, 255), (8, 38, 72, 255))
TIDAL_SILVER: Palette = ((242, 252, 255, 255), (176, 220, 232, 255), (104, 156, 184, 255), (42, 82, 116, 255))
TIDAL_CORE: Palette = ((240, 255, 255, 255), (116, 248, 248, 255), (24, 190, 210, 255), (4, 86, 132, 255))
TIDAL_GLASS: Palette = ((226, 255, 255, 170), (142, 240, 250, 120), (70, 190, 220, 150), (20, 100, 160, 210))
TIDAL_PEARL: Palette = ((255, 255, 246, 255), (212, 244, 242, 255), (136, 202, 212, 255), (56, 112, 142, 255))


def tidal_breaker() -> Weapon:
    """Tidal Breaker: a long, dark ocean-steel haft with pearl grip rings and an enormous sculpted head.
    Two silver-blue striking cheeks frame a visible turquoise abyssal core; translucent wave fins and
    pearl ridges wrap the core without obscuring the hammer's readable silhouette."""
    boxes = [
        # Long two-handed haft and the separated grip zones.
        Box("body", "haft", (-1.5, -1.5, -26.0), (3, 3, 38), inflate=0.12),
        Box("body", "silver", (-2.0, -2.0, 8.0), (4, 4, 2), inflate=0.08),
        Box("body", "silver", (-2.0, -2.0, -5.0), (4, 4, 2), inflate=0.08),
        *[ring("body", "silver", z, inflate=0.18) for z in (-20.0, -15.0, -9.0, -3.0, 3.0)],
        Box("body", "pearl", (-1.5, -1.5, -24.0), (3, 3, 7), inflate=0.08),
        Box("body", "pearl", (-1.5, -1.5, -12.0), (3, 3, 7), inflate=0.08),
        # A flared neck joins the haft to the head.
        Box("body", "silver", (-2.5, -2.5, -29.0), (5, 5, 4), inflate=0.12),
        Box("body", "steel", (-3.0, -3.0, -32.0), (6, 6, 4), inflate=0.12),
        # Main hammer head: broad along x, deep along y, tall along z.
        Box("body", "steel", (-7.0, -5.0, -39.0), (14, 10, 11), inflate=0.12),
        Box("body", "silver", (-8.0, -6.0, -40.0), (16, 2, 13), inflate=0.08),
        Box("body", "silver", (-8.0, 4.0, -40.0), (16, 2, 13), inflate=0.08),
        # Raised striking rims and layered cheek plates.
        Box("body", "pearl", (-7.0, -6.5, -38.0), (14, 1, 9), inflate=0.1),
        Box("body", "pearl", (-7.0, 5.5, -38.0), (14, 1, 9), inflate=0.1),
        Box("body", "steel", (-8.0, -5.0, -41.0), (2, 10, 15), inflate=0.1),
        Box("body", "steel", (6.0, -5.0, -41.0), (2, 10, 15), inflate=0.1),
        # The Abyssal Tide Core: bright inner lens, dark outer socket and clear membrane.
        Box("glow", "core", (-3.0, -1.0, -36.0), (6, 2, 6), inflate=0.18),
        Box("glow", "core", (-1.0, -3.0, -34.0), (2, 6, 2), inflate=0.14),
        Box("glass", "glass", (-4.0, -2.0, -37.0), (8, 4, 8), inflate=0.28),
        # Floating pearl and glass fins make the head read like a cresting wave.
        Box("glass", "glass", (-4.0, -8.0, -36.0), (8, 2, 6), pivot=(0.0, -5.0, -34.0),
            rotation=(18.0, 0.0, -18.0), inflate=0.1),
        Box("glass", "glass", (-4.0, 6.0, -36.0), (8, 2, 6), pivot=(0.0, 5.0, -34.0),
            rotation=(-18.0, 0.0, 18.0), inflate=0.1),
        Box("glass", "pearl", (-8.0, -2.0, -43.0), (3, 4, 4), pivot=(-6.0, 0.0, -39.0),
            rotation=(0.0, 0.0, 24.0), inflate=0.1),
        Box("glass", "pearl", (5.0, -2.0, -43.0), (3, 4, 4), pivot=(6.0, 0.0, -39.0),
            rotation=(0.0, 0.0, -24.0), inflate=0.1),
        Box("glow", "core", (-0.5, -0.5, -44.0), (1, 1, 3), inflate=0.12),
        Box("body", "silver", (-1.5, -1.5, -44.0), (3, 3, 2), inflate=0.08),
    ]
    materials = {
        "haft": Material(TIDAL_HAFT, "wood"),
        "steel": Material(TIDAL_STEEL, "metal", scratches),
        "silver": Material(TIDAL_SILVER, "metal"),
        "core": Material(TIDAL_CORE, "gem"),
        "glass": Material(TIDAL_GLASS, "glass", nacre),
        "pearl": Material(TIDAL_PEARL, "glass", nacre),
    }
    head = Blade([(0.0, 0.0, -25.0), (0.0, 0.0, -33.0), (0.0, 0.0, -39.0), (0.0, 0.0, -44.0)],
                 [straight_edge((0.0, -6.5, -39.0), (0.0, -6.5, -29.0), (0.0, -1.0, 0.0), 4),
                  straight_edge((0.0, 6.5, -39.0), (0.0, 6.5, -29.0), (0.0, 1.0, 0.0), 4)])
    anchors = Anchors(pivot=(0.0, 0.0, -19.0), support=(0.0, 0.0, 5.0), blades=[head])
    return Weapon("tidal_breaker", boxes, materials, atlas=(128, 128), anchors=anchors)


# ---------------------------------------------------------------------------------------------------------------
# Titanbreaker Axe
# ---------------------------------------------------------------------------------------------------------------

AXE_HAFT: Palette = ((110, 90, 84, 255), (72, 56, 54, 255), (44, 32, 32, 255), (20, 14, 14, 255))
AXE_STEEL: Palette = ((120, 116, 120, 255), (74, 70, 76, 255), (46, 42, 48, 255), (22, 18, 22, 255))
AXE_GOLD: Palette = ((255, 232, 150, 255), (226, 170, 60, 255), (156, 100, 28, 255), (76, 44, 12, 255))
AXE_EMBER: Palette = ((255, 245, 200, 255), (255, 190, 90, 255), (250, 110, 40, 255), (190, 50, 20, 255))
AXE_CRYSTAL: Palette = ((255, 220, 190, 210), (255, 150, 100, 150), (230, 80, 50, 180), (150, 30, 20, 220))


def titanbreaker_axe() -> Weapon:
    """Titanbreaker Axe: a broad bearded blade of blackened steel with ember-hot cracks and a glowing edge on one
    side of the head, a red-orange crystal spike on the other, gold fittings and a long dark haft."""
    boxes = [
        Box("body", "haft", (-1.0, -1.0, -29.0), (2, 2, 36), inflate=0.1),
        Box("body", "gold", (-1.5, -1.5, 7.0), (3, 3, 2)),
        ring("body", "gold", -4.0), ring("body", "gold", 4.0), ring("body", "gold", -16.0),
        # The eye of the head, gold-capped.
        Box("body", "steel", (-1.5, -2.0, -30.0), (3, 4, 7)),
        Box("body", "gold", (-1.5, -2.0, -31.0), (3, 4, 1), inflate=0.1),
        Box("body", "gold", (-1.5, -2.0, -23.0), (3, 4, 1), inflate=0.1),
        # The broad blade towards -y: a neck, then the bit flaring out with a beard reaching down the haft.
        Box("body", "steel", (-0.5, -5.0, -29.0), (1, 3, 5)),
        Box("body", "steel", (-0.5, -9.0, -31.0), (1, 4, 9)),
        Box("body", "steel", (-0.5, -11.0, -33.0), (1, 2, 13)),
        Box("glow", "ember", (-0.5, -12.0, -33.5), (1, 1, 14), inflate=0.05),
        *crack("glow", "ember", (0.0, -6.0, -24.0), [3, 3, 2], [-40.0, 20.0, -50.0], thickness=1),
        *crack("glow", "ember", (0.0, -9.0, -30.0), [3, 2], [30.0, -20.0], thickness=1),
        # The crystal spike towards +y.
        Box("body", "gold", (-1.0, 2.0, -28.5), (2, 1, 4), inflate=0.1),
        Box("glass", "crystal", (-1.0, 3.0, -28.0), (2, 4, 3)),
        Box("glass", "crystal", (-0.5, 7.0, -27.5), (1, 3, 2)),
        Box("glow", "ember", (-0.5, 3.5, -27.0), (1, 4, 1)),
    ]
    materials = {
        "haft": Material(AXE_HAFT, "wood"),
        "steel": Material(AXE_STEEL, "metal", embers),
        "gold": Material(AXE_GOLD, "metal"),
        "ember": Material(AXE_EMBER, "gem"),
        "crystal": Material(AXE_CRYSTAL, "glass"),
    }
    # The bit's edge runs along z at y -12, from the top of the blade down the beard; it cuts towards -y.
    edge = straight_edge((0.0, -12.0, -33.5), (0.0, -12.0, -19.5), (0.0, -1.0, 0.0), 5)
    anchors = Anchors(pivot=(0.0, 0.0, -18.0), support=(0.0, 0.0, 4.0),
                      blades=[Blade(edge.points, [edge], mode="edge")])
    return Weapon("titanbreaker_axe", boxes, materials, anchors=anchors)


# ---------------------------------------------------------------------------------------------------------------
# Paired weapons
# ---------------------------------------------------------------------------------------------------------------

def mirrored(weapon: Weapon, weapon_id: str) -> Weapon:
    """A left-hand copy of a weapon: every box mirrored across x (origin, pivot and turns around y and z)."""
    boxes = [Box(box.group, box.material, (-(box.origin[0] + box.size[0]), box.origin[1], box.origin[2]), box.size,
                 pivot=(-box.pivot[0], box.pivot[1], box.pivot[2]),
                 rotation=(box.rotation[0], -box.rotation[1], -box.rotation[2]), inflate=box.inflate)
             for box in weapon.boxes]
    anchors = None if weapon.anchors is None else mirror_anchors(weapon.anchors)
    return Weapon(weapon_id, boxes, weapon.materials, weapon.atlas, is_item=False, anchors=anchors)


def mirror_anchors(anchors: Anchors) -> Anchors:
    """The anchors of a weapon mirrored across x, like ``mirrored`` mirrors its boxes."""
    def flip(point: Point) -> Point:
        return (-point[0] + 0.0, point[1], point[2])

    blades = [Blade([flip(point) for point in blade.trail],
                    [Edge([flip(point) for point in edge.points], [flip(normal) for normal in edge.normals])
                     for edge in blade.edges], blade.mode)
              for blade in anchors.blades]
    return Anchors(flip(anchors.pivot), None if anchors.support is None else flip(anchors.support), blades,
                   flip(anchors.forward))


TWIN_STEEL: Palette = ((96, 120, 200, 255), (52, 70, 146, 255), (30, 40, 98, 255), (12, 16, 48, 255))
TWIN_DEEP: Palette = ((80, 96, 180, 255), (44, 54, 128, 255), (24, 30, 84, 255), (10, 12, 40, 255))
TWIN_INLAY: Palette = ((225, 255, 250, 255), (120, 250, 235, 255), (50, 215, 210, 255), (20, 150, 165, 255))
TWIN_PEARL: Palette = ((250, 248, 244, 255), (218, 214, 226, 255), (170, 172, 200, 255), (110, 114, 150, 255))
TWIN_RING: Palette = ((235, 255, 255, 190), (170, 235, 245, 120), (110, 200, 225, 160), (60, 140, 190, 210))


def twin_blade(weapon_id: str, lengths: list[int], angles: list[float], heights: list[int], steel: Palette,
               guard_offset: float, is_item: bool) -> Weapon:
    """One of the Twin Abyss Blades: a curved blade of deep blue metal with a turquoise inlay glowing along it,
    a small glass ring at its base, an off-centre guard, and a pearl-wrapped grip with a glass bead pommel."""
    inlay_lengths = lengths[:-1]
    boxes = [
        Box("body", "pearl", (-1.0, -1.0, -3.0), (2, 2, 7), inflate=0.05),
        Box("body", "steel", (-1.0, -1.0, 4.0), (2, 2, 2), inflate=0.15),
        Box("glass", "ring", (-0.5, -0.5, 6.0), (1, 1, 1), inflate=0.25),
        ring("body", "steel", -1.0, inflate=0.2),
        ring("body", "steel", 2.0, inflate=0.2),
        # The guard sits off centre, longer on the side the blade curves away from.
        Box("body", "steel", (-1.5, -3.0 + guard_offset, -4.5), (3, 6, 1), inflate=0.05),
        Box("glass", "ring", (-1.5, -1.5, -6.0), (3, 3, 1), inflate=0.3),
        *segment_chain("body", "blade", (0.0, 0.0, -4.5), lengths, angles, heights),
        *segment_chain("glow", "inlay", (0.0, 0.0, -6.0), inlay_lengths, angles[:len(inlay_lengths)],
                       [1] * len(inlay_lengths), inflate=0.06),
    ]
    materials = {
        "pearl": Material(TWIN_PEARL, "pearl", nacre),
        "steel": Material(TWIN_DEEP, "metal", scratches),
        "blade": Material(steel, "metal", nacre),
        "inlay": Material(TWIN_INLAY, "gem"),
        "ring": Material(TWIN_RING, "glass"),
    }
    # A curved blade cuts with its outer (convex) side: +y for a blade curving up (towards -y), -y for one curving
    # down.
    side = 1.0 if angles[-1] < 0.0 else -1.0
    spine = chain_edge((0.0, 0.0, -4.5), lengths, angles)
    edge = chain_edge((0.0, 0.0, -4.5), lengths, angles, offset=1.5 * side, side=side)
    anchors = Anchors(pivot=(0.0, 0.0, -8.0), support=None, blades=[Blade(spine.points, [edge])])
    return Weapon(weapon_id, boxes, materials, is_item=is_item, anchors=anchors)


def twin_abyss_blades() -> Weapon:
    """The right-hand blade: the longer one, curving up."""
    return twin_blade("twin_abyss_blades", [5, 5, 5, 4, 3], [-2.0, -6.0, -12.0, -20.0, -32.0], [4, 4, 3, 3, 2],
                      TWIN_STEEL, 0.5, True)


def twin_abyss_blades_off() -> Weapon:
    """The left-hand blade: shorter, curving down, darker."""
    return twin_blade("twin_abyss_blades_off", [4, 4, 4, 4, 2], [2.0, 6.0, 12.0, 20.0, 32.0], [4, 3, 3, 2, 2],
                      TWIN_DEEP, -0.5, False)


GAUNTLET_PLATE: Palette = ((170, 178, 196, 255), (112, 120, 142, 255), (68, 74, 96, 255), (30, 32, 46, 255))
GAUNTLET_STEEL: Palette = ((210, 216, 230, 255), (150, 158, 180, 255), (96, 102, 124, 255), (44, 48, 64, 255))
GAUNTLET_BRASS: Palette = ((255, 226, 160, 255), (222, 168, 84, 255), (150, 100, 40, 255), (70, 44, 16, 255))
GAUNTLET_LINE: Palette = ((255, 240, 255, 255), (235, 160, 255, 255), (190, 100, 245, 255), (120, 50, 200, 255))
GAUNTLET_BUBBLE: Palette = ((240, 255, 255, 180), (190, 240, 255, 110), (140, 210, 245, 150), (80, 150, 220, 200))
GAUNTLET_CORE: Palette = ((240, 255, 255, 255), (160, 240, 255, 255), (90, 200, 245, 255), (40, 140, 220, 255))


def bubblebreaker_gauntlets() -> Weapon:
    """The right Bubblebreaker Gauntlet. Worn with its length along the forearm (``GauntletsMotion``): the knuckles
    lead along -z past the fist, the cuff runs back along +z to the elbow; the arm itself fills x -2..2, y -4..0,
    z 0..10, and +y is the back of the hand, +x its outer side. Massive plates, reinforced knuckles with studs,
    plated fingers, a glass bubble core on the back of the hand, and glowing lines along the forearm."""
    boxes = [
        # The hand, its knuckle plate and studs.
        Box("body", "plate", (-2.5, -4.5, -0.5), (5, 5, 4)),
        Box("body", "steel", (-2.5, -4.5, -1.5), (5, 5, 1), inflate=0.1),
        *[Box("body", "steel", (x, -3.0, -2.3), (1, 2, 1), inflate=-0.05) for x in (-2.25, -0.75, 0.75)],
        Box("body", "steel", (1.75, -3.0, -2.3), (1, 2, 1), inflate=-0.15),
        # Finger plates over the back of the fingers.
        *[Box("body", "steel", (x, 0.5, -1.5), (1, 1, 2), inflate=-0.05) for x in (-2.0, -0.5, 1.0)],
        # The bubble core on the back of the hand.
        Box("glass", "bubble", (-1.0, 0.5, 1.0), (2, 2, 2), inflate=0.2),
        Box("glow", "core", (-0.5, 1.0, 1.5), (1, 1, 1), inflate=0.1),
        # Wrist band, forearm cuff and its rim.
        Box("body", "brass", (-2.5, -4.5, 3.0), (5, 5, 1), inflate=0.3),
        Box("body", "plate", (-2.5, -4.5, 3.5), (5, 5, 5), inflate=0.2),
        Box("body", "brass", (-3.0, -5.0, 8.5), (6, 6, 1)),
        # Glowing lines along the forearm: over the back and down the outer side.
        Box("glow", "line", (-0.5, 0.4, 4.0), (1, 1, 4), inflate=-0.3),
        Box("glow", "line", (2.4, -3.0, 4.0), (1, 1, 4), inflate=-0.3),
        Box("glow", "line", (2.4, -1.5, 4.5), (1, 1, 3), inflate=-0.3),
    ]
    materials = {
        "plate": Material(GAUNTLET_PLATE, "metal", scratches),
        "steel": Material(GAUNTLET_STEEL, "metal"),
        "brass": Material(GAUNTLET_BRASS, "metal"),
        "line": Material(GAUNTLET_LINE, "gem"),
        "bubble": Material(GAUNTLET_BUBBLE, "soap"),
        "core": Material(GAUNTLET_CORE, "gem"),
    }
    # The knuckles strike: a line across them, punching along -z.
    knuckles = straight_edge((-2.5, -2.0, -2.3), (2.5, -2.0, -2.3), (0.0, 0.0, -1.0), 3)
    anchors = Anchors(pivot=(0.0, -2.0, 2.0), support=None, blades=[Blade(knuckles.points, [knuckles], mode="edge")])
    return Weapon("bubblebreaker_gauntlets", boxes, materials, anchors=anchors)


def bubblebreaker_gauntlets_off() -> Weapon:
    """The left gauntlet: the right one mirrored, so its core and lines face out on the left arm too."""
    return mirrored(bubblebreaker_gauntlets(), "bubblebreaker_gauntlets_off")


# ---------------------------------------------------------------------------------------------------------------
# Royal Chakrams
# ---------------------------------------------------------------------------------------------------------------

CHAKRAM_CENTER = -4.5


def disc_ring(group: str, material: str, radius: float, band: int, chord: int, thickness: int, segments: int,
              center_z: float = CHAKRAM_CENTER, inflate: float = 0.0, offset: float = 0.0) -> list[Box]:
    """A flat ring in the x-z plane around (0, 0, ``center_z``): ``segments`` boxes ``chord`` wide, ``band`` deep
    and ``thickness`` thick, each turned round the centre to its place, its middle ``radius`` from the centre.
    ``offset`` turns the whole ring by that many degrees."""
    boxes = []
    for index in range(segments):
        angle = offset + 360.0 * index / segments
        boxes.append(Box(group, material, (-chord / 2.0, -thickness / 2.0, center_z - radius - band / 2.0),
                         (chord, thickness, band), pivot=(0.0, 0.0, center_z), rotation=(0.0, angle, 0.0),
                         inflate=inflate))
    return boxes


def disc_teeth(group: str, material: str, radius: float, count: int, lean: float) -> list[Box]:
    """Sharp teeth standing out from a disc's rim, each leaning ``lean`` degrees the same way round."""
    boxes = []
    for index in range(count):
        angle = 360.0 * index / count
        radians = math.radians(angle)
        base = (-math.sin(radians) * radius, 0.0, CHAKRAM_CENTER - math.cos(radians) * radius)
        boxes.append(Box(group, material, (base[0] - 0.5, -0.5, base[2] - 2.0), (1, 1, 2), pivot=base,
                         rotation=(0.0, angle + lean, 0.0), inflate=-0.05))
    return boxes


CHAKRAM_EDGE: Palette = ((215, 250, 248, 255), (140, 220, 225, 255), (80, 160, 180, 255), (36, 90, 110, 255))
CHAKRAM_PLATE: Palette = ((90, 200, 200, 255), (44, 140, 150, 255), (24, 90, 104, 255), (10, 48, 60, 255))
CHAKRAM_GOLD: Palette = ((255, 236, 160, 255), (236, 182, 70, 255), (164, 110, 30, 255), (80, 48, 12, 255))
CHAKRAM_PEARL: Palette = ((255, 252, 246, 255), (232, 226, 236, 255), (190, 190, 214, 255), (130, 132, 170, 255))
CHAKRAM_GLOW: Palette = ((240, 255, 250, 255), (150, 255, 240, 255), (70, 230, 220, 255), (30, 170, 180, 255))
CHAKRAM_WRAP: Palette = ((120, 70, 160, 255), (84, 46, 120, 255), (54, 28, 82, 255), (26, 12, 40, 255))


def royal_chakrams() -> Weapon:
    """A Royal Chakram, lying flat (x-z plane) around a centre 4.5 pixels ahead of the grip: a sharp
    turquoise-silver outer blade with leaning teeth, a teal plate inside it with a glowing circle and four pearl
    inlays, and a thick gold inner ring wrapped where the hand holds it."""
    boxes = [
        *disc_ring("body", "edge", 6.0, 2, 3, 1, 16),
        *disc_teeth("body", "edge", 7.0, 8, 25.0),
        *disc_ring("body", "plate", 4.6, 1, 2, 1, 14, inflate=0.05),
        *disc_ring("glow", "glow", 5.3, 1, 3, 1, 16, inflate=-0.3, offset=11.25),
        *disc_ring("body", "gold", 3.75, 1, 2, 2, 12, inflate=0.05),
        # Pearl inlays on the plate, between the spokes of the circle.
        *[Box("glass", "pearl", (-0.5, -0.5, CHAKRAM_CENTER - 4.6 - 0.5), (1, 1, 1),
              pivot=(0.0, 0.0, CHAKRAM_CENTER), rotation=(0.0, angle, 0.0), inflate=0.2)
          for angle in (45.0, 135.0, 225.0, 315.0)],
        # The wrapped grip across the near side of the gold ring.
        Box("body", "wrap", (-1.5, -1.0, -1.5), (3, 2, 2), inflate=0.1),
    ]
    materials = {
        "edge": Material(CHAKRAM_EDGE, "metal"),
        "plate": Material(CHAKRAM_PLATE, "metal", nacre),
        "gold": Material(CHAKRAM_GOLD, "metal"),
        "pearl": Material(CHAKRAM_PEARL, "pearl", nacre),
        "glow": Material(CHAKRAM_GLOW, "gem"),
        "wrap": Material(CHAKRAM_WRAP, "rubber"),
    }
    # Swung in hand, the far side of the disc leads; its whole rim is sharp, cutting outwards all round.
    rim_points: list[Point] = []
    rim_normals: list[Point] = []
    for index in range(17):
        radians = math.radians(360.0 * index / 16)
        out = (-math.sin(radians), 0.0, -math.cos(radians))
        rim_points.append((out[0] * 7.0, 0.0, CHAKRAM_CENTER + out[2] * 7.0))
        rim_normals.append(out)
    trail = [(0.0, 0.0, CHAKRAM_CENTER), (0.0, 0.0, CHAKRAM_CENTER - 3.5), (0.0, 0.0, CHAKRAM_CENTER - 7.0)]
    anchors = Anchors(pivot=(0.0, 0.0, CHAKRAM_CENTER), support=None,
                      blades=[Blade(trail, [Edge(rim_points, rim_normals)])])
    return Weapon("royal_chakrams", boxes, materials, anchors=anchors)


def royal_chakrams_off() -> Weapon:
    """The off hand's chakram: the same, mirrored (its teeth lean the other way)."""
    return mirrored(royal_chakrams(), "royal_chakrams_off")


# ---------------------------------------------------------------------------------------------------------------
# Serpent Chainblade
# ---------------------------------------------------------------------------------------------------------------

SERPENT_HANDLE: Palette = ((96, 84, 110, 255), (62, 52, 76, 255), (38, 30, 50, 255), (18, 12, 26, 255))
SERPENT_STEEL: Palette = ((176, 170, 196, 255), (120, 112, 144, 255), (74, 68, 96, 255), (34, 30, 48, 255))
SERPENT_BLADE: Palette = ((130, 80, 180, 255), (88, 46, 136, 255), (54, 24, 92, 255), (26, 8, 48, 255))
SERPENT_VEIN: Palette = ((225, 255, 250, 255), (120, 250, 235, 255), (50, 215, 210, 255), (20, 150, 165, 255))
SERPENT_EDGE: Palette = ((236, 226, 255, 255), (190, 172, 230, 255), (140, 118, 190, 255), (80, 60, 130, 255))


def serpent_handle() -> list[Box]:
    """The short heavy handle: leather-bound grip, a heavy pommel with a turquoise eye, a collar and the ring the
    chain hangs from."""
    return [
        Box("body", "handle", (-1.5, -1.5, -4.0), (3, 3, 8), inflate=0.05),
        ring("body", "steel", -2.0, size=3, inflate=0.2),
        ring("body", "steel", 2.0, size=3, inflate=0.2),
        Box("body", "steel", (-2.0, -2.0, 4.0), (4, 4, 2)),
        Box("glow", "vein", (-1.0, -1.0, 5.5), (2, 2, 1), inflate=0.1),
        Box("body", "steel", (-2.0, -2.0, -5.0), (4, 4, 1)),
        Box("body", "steel", (-0.5, -1.5, -7.0), (1, 3, 2)),
    ]


def serpent_links(start_z: float, count: int) -> list[Box]:
    """A short hanging chain along -z: links three pixels long, every other one turned a quarter round, with a
    small glowing insert at each joint."""
    boxes: list[Box] = []
    z = start_z
    for index in range(count):
        if index % 2 == 0:
            rails = [(-0.5, -1.5), (-0.5, 0.5)]
        else:
            rails = [(-1.5, -0.5), (0.5, -0.5)]
        for x, y in rails:
            boxes.append(Box("body", "steel", (x, y, z - 3.0), (1, 1, 3), inflate=-0.1))
        boxes.append(Box("glow", "vein", (-0.5, -0.5, z - 3.25), (1, 1, 1), inflate=-0.25))
        z -= 3.0
    return boxes


def sickle_blade(start_z: float) -> Blade:
    """The sickle's striking part for ``sickle(start_z)``: its trail runs along the blade, and it cuts with the
    pale edge on the inside of its curve."""
    spine = chain_edge((0.0, 0.0, start_z - 2.0), [3, 3, 3, 3, 2], [5.0, 30.0, 60.0, 95.0, 130.0])
    edge = chain_edge((0.0, 0.6, start_z - 2.0), [3, 3, 3, 2], [5.0, 30.0, 60.0, 95.0], offset=0.5)
    return Blade(spine.points, [edge])


def sickle(start_z: float) -> list[Box]:
    """The curved sickle blade from a collar at ``start_z`` along -z: dark violet, a pale edge along its inside,
    turquoise veins glowing through it."""
    return [
        Box("body", "steel", (-1.0, -1.0, start_z - 2.0), (2, 2, 2), inflate=0.1),
        *segment_chain("body", "blade", (0.0, 0.0, start_z - 2.0), [3, 3, 3, 3, 2], [5.0, 30.0, 60.0, 95.0, 130.0],
                       [3, 3, 3, 2, 2], below=0.2),
        *segment_chain("body", "edge", (0.0, 0.6, start_z - 2.0), [3, 3, 3, 2], [5.0, 30.0, 60.0, 95.0],
                       [1, 1, 1, 1], inflate=0.04, below=0.0),
        *segment_chain("glow", "vein", (0.0, -1.2, start_z - 3.0), [3, 3, 2], [10.0, 40.0, 75.0], [1, 1, 1],
                       inflate=0.06),
    ]


SERPENT_MATERIALS = {
    "handle": Material(SERPENT_HANDLE, "rubber"),
    "steel": Material(SERPENT_STEEL, "metal", scratches),
    "blade": Material(SERPENT_BLADE, "metal", nacre),
    "edge": Material(SERPENT_EDGE, "metal"),
    "vein": Material(SERPENT_VEIN, "gem"),
}


def serpent_chainblade() -> Weapon:
    """The Serpent Chainblade at rest: the handle, five links of its chain and the sickle blade at the end."""
    anchors = Anchors(pivot=(0.0, 0.0, -12.0), support=None, blades=[sickle_blade(-22.0)])
    return Weapon("serpent_chainblade", [*serpent_handle(), *serpent_links(-7.0, 5), *sickle(-22.0)],
                  SERPENT_MATERIALS, anchors=anchors)


def serpent_chainblade_handle() -> Weapon:
    """The handle with the first link of the chain, shown in hand while the blade is out on its chain."""
    return Weapon("serpent_chainblade_handle", [*serpent_handle(), *serpent_links(-7.0, 1)], SERPENT_MATERIALS,
                  is_item=False)


def serpent_chainblade_head() -> Weapon:
    """The sickle blade alone, its collar at the origin, for the blade out on its chain."""
    anchors = Anchors(pivot=(0.0, 0.0, -4.0), support=None, blades=[sickle_blade(2.0)])
    return Weapon("serpent_chainblade_head", sickle(2.0), SERPENT_MATERIALS, is_item=False, anchors=anchors)


# The chainblade at rest: the handle with the sickle docked on it, its collar 12 pixels up the handle (the
# renderer draws the head there); named apart from the models, as no single model shows it.
SERPENT_DOCKED_ANCHORS = Anchors(pivot=(0.0, 0.0, -6.0), support=None, blades=[sickle_blade(-10.0)])


# ---------------------------------------------------------------------------------------------------------------
# Eclipse Scythe
# ---------------------------------------------------------------------------------------------------------------

SCYTHE_HAFT: Palette = ((90, 76, 104, 255), (60, 48, 72, 255), (36, 28, 46, 255), (16, 12, 22, 255))
SCYTHE_SILVER: Palette = ((214, 214, 232, 255), (156, 156, 184, 255), (100, 100, 130, 255), (48, 48, 70, 255))
SCYTHE_BLADE: Palette = ((84, 76, 104, 255), (52, 44, 70, 255), (32, 26, 46, 255), (14, 10, 22, 255))
SCYTHE_EDGE: Palette = ((230, 222, 250, 255), (176, 164, 214, 255), (120, 106, 166, 255), (64, 54, 100, 255))
SCYTHE_VIOLET: Palette = ((250, 230, 255, 255), (210, 150, 255, 255), (160, 80, 235, 255), (100, 40, 180, 255))
SCYTHE_TEAL: Palette = ((225, 255, 250, 255), (120, 250, 235, 255), (50, 215, 210, 255), (20, 150, 165, 255))
SCYTHE_SHELL: Palette = ((245, 235, 255, 170), (210, 190, 250, 110), (170, 140, 230, 150), (110, 80, 190, 210))


def eclipse_scythe() -> Weapon:
    """Eclipse Scythe: a long dark haft with silver rings, a collar at the top, and a huge curved blade sweeping
    out to the side (+y) and back down along the haft, dark metal with a pale edge and violet and turquoise veins
    glowing through it; a small core floats beside the joint of blade and haft, in a glass shell."""
    angles = [80.0, 96.0, 114.0, 134.0, 156.0]
    boxes = [
        Box("body", "haft", (-1.0, -1.0, -34.0), (2, 2, 44), inflate=0.05),
        Box("body", "silver", (-1.5, -1.5, 10.0), (3, 3, 2)),
        *[ring("body", "silver", z) for z in (-6.0, 3.0, -16.0, -24.0, -30.0)],
        Box("body", "silver", (-1.5, -1.5, -37.0), (3, 3, 3), inflate=0.1),
        Box("body", "silver", (-0.5, -0.5, -39.0), (1, 1, 2), inflate=0.1),
        *segment_chain("body", "blade", (0.0, 0.5, -35.5), [6, 6, 5, 5, 4], angles, [5, 5, 4, 3, 2], below=0.3),
        # The pale cutting edge along the inside of the curve (towards the haft).
        *segment_chain("body", "edge", (0.0, 0.5, -35.5), [6, 6, 5, 5, 3], angles, [1, 1, 1, 1, 1], below=1.6,
                       inflate=0.04),
        *segment_chain("glow", "violet", (0.0, 0.5, -35.5), [6, 6, 4], angles[:3], [1, 1, 1], inflate=0.06),
        *segment_chain("glow", "teal", (0.0, 0.5, -35.5), [6, 5, 4], angles[:3], [1, 1, 1], below=-1.5,
                       inflate=0.06),
        # The floating core, a pixel clear of the haft.
        Box("glow", "violet", (-0.5, -3.5, -33.5), (1, 1, 1), inflate=0.15),
        Box("glass", "shell", (-1.0, -4.0, -34.0), (2, 2, 2), inflate=0.2),
    ]
    materials = {
        "haft": Material(SCYTHE_HAFT, "wood"),
        "silver": Material(SCYTHE_SILVER, "metal"),
        "blade": Material(SCYTHE_BLADE, "metal", scratches),
        "edge": Material(SCYTHE_EDGE, "metal"),
        "violet": Material(SCYTHE_VIOLET, "gem"),
        "teal": Material(SCYTHE_TEAL, "gem"),
        "shell": Material(SCYTHE_SHELL, "glass"),
    }
    # The pale edge runs along the inside of the curve, a pixel clear of the blade's spine, and cuts inwards:
    # towards the haft and the hands.
    edge = chain_edge((0.0, 0.5, -35.5), [6, 6, 5, 5, 3], angles, offset=1.1)
    anchors = Anchors(pivot=(0.0, 0.0, -14.0), support=(0.0, 0.0, 7.0), blades=[Blade(edge.points, [edge])])
    return Weapon("eclipse_scythe", boxes, materials, atlas=(128, 128), anchors=anchors)


# ---------------------------------------------------------------------------------------------------------------
# Quadruple Reaper
# ---------------------------------------------------------------------------------------------------------------

REAPER_HAFT: Palette = ((70, 62, 78, 255), (44, 38, 52, 255), (26, 22, 32, 255), (10, 8, 14, 255))
REAPER_GOLD: Palette = ((255, 228, 160, 255), (226, 170, 80, 255), (150, 98, 36, 255), (70, 42, 14, 255))
REAPER_BLADE: Palette = ((96, 82, 98, 255), (62, 50, 66, 255), (38, 30, 42, 255), (16, 12, 20, 255))
REAPER_EDGE: Palette = ((250, 232, 236, 255), (214, 180, 194, 255), (160, 118, 140, 255), (92, 62, 84, 255))
REAPER_CRIMSON: Palette = ((255, 226, 232, 255), (255, 120, 150, 255), (220, 40, 90, 255), (140, 16, 60, 255))
REAPER_SHELL: Palette = ((255, 236, 244, 170), (250, 196, 214, 110), (230, 150, 180, 150), (170, 80, 120, 210))

REAPER_END = 28.0
"""How far each end's collar is from the grip in the middle, pixels."""
REAPER_LENGTHS = [5, 5, 4, 4, 3]
REAPER_HEIGHTS = [4, 4, 3, 3, 2]
REAPER_UPPER_ANGLES = [80.0, 96.0, 114.0, 134.0, 156.0]
REAPER_LOWER_ANGLES = [100.0, 84.0, 66.0, 46.0, 24.0]


def reaper_blade(z: float, angles: list[float], side: float) -> tuple[list[Box], Blade]:
    """One of the four hooked blades: from the collar at depth ``z`` out to one side (``side`` +1: +y, -1: -y),
    curving back along the haft, its pale edge and crimson vein on the inside of the curve, towards the haft.
    Returns its boxes and its blade (trail along the edge, cutting inwards)."""
    turned = [angle * side for angle in angles]
    start = (0.0, 0.5 * side, z)
    # Which local side of the strip is the inside of its curve: +y for a blade curving back down the haft from
    # the upper end on the +y side, and mirrored for the others.
    upper = angles[0] < 90.0
    inside = (1.0 if upper else -1.0) * side
    boxes = [
        *segment_chain("body", "blade", start, REAPER_LENGTHS, turned, REAPER_HEIGHTS,
                       below=0.3 if inside > 0 else 0.7),
        *segment_chain("body", "edge", start, REAPER_LENGTHS[:4] + [2], turned, [1] * 5,
                       below=1.6 if inside > 0 else -0.6, inflate=0.04),
        *segment_chain("glow", "crimson", start, REAPER_LENGTHS[:3], turned[:3], [1] * 3,
                       below=-0.4 if inside > 0 else 1.4, inflate=0.06),
    ]
    edge = chain_edge(start, [float(length) for length in REAPER_LENGTHS[:4]] + [2.0], turned,
                      offset=1.1 * inside, side=inside)
    return boxes, Blade(edge.points, [edge])


def quadruple_reaper() -> Weapon:
    """Quadruple Reaper: a long black haft held in the middle (the grip at the origin, a gold-wrapped grip either
    side of it), a gold collar at each end and two hooked scythe blades out of each collar, one to either side,
    curving back along the haft: four blades of dark metal with pale edges and crimson veins, a crimson core in a
    glass shell floating beside each collar."""
    boxes = [
        Box("body", "haft", (-1.0, -1.0, -REAPER_END), (2, 2, int(REAPER_END * 2)), inflate=0.05),
        Box("body", "gold", (-1.5, -1.5, -3.0), (3, 3, 2)),
        Box("body", "gold", (-1.5, -1.5, 9.0), (3, 3, 2)),
        *[ring("body", "gold", z) for z in (-10.0, -18.0, 16.0, 22.0)],
        Box("body", "gold", (-1.5, -1.5, -REAPER_END - 2.0), (3, 3, 3), inflate=0.1),
        Box("body", "gold", (-1.5, -1.5, REAPER_END - 1.0), (3, 3, 3), inflate=0.1),
        Box("body", "gold", (-0.5, -0.5, -REAPER_END - 4.0), (1, 1, 2), inflate=0.1),
        Box("body", "gold", (-0.5, -0.5, REAPER_END + 2.0), (1, 1, 2), inflate=0.1),
        # The two floating cores, a pixel clear of the haft below each collar.
        Box("glow", "crimson", (-0.5, -0.5, -REAPER_END + 3.5), (1, 1, 1), pivot=(0.0, 0.0, -REAPER_END + 4.0),
            rotation=(0.0, 0.0, 45.0), inflate=0.15),
        Box("glass", "shell", (2.0, -1.0, -REAPER_END + 3.0), (2, 2, 2), inflate=0.2),
        Box("glass", "shell", (-4.0, -1.0, REAPER_END - 5.0), (2, 2, 2), inflate=0.2),
        Box("glow", "crimson", (-3.5, -0.5, REAPER_END - 4.5), (1, 1, 1), inflate=0.15),
    ]
    blades = []
    for z, angles in ((-REAPER_END - 0.5, REAPER_UPPER_ANGLES), (REAPER_END + 0.5, REAPER_LOWER_ANGLES)):
        for side in (1.0, -1.0):
            parts, blade = reaper_blade(z, angles, side)
            boxes.extend(parts)
            blades.append(blade)
    materials = {
        "haft": Material(REAPER_HAFT, "wood"),
        "gold": Material(REAPER_GOLD, "metal"),
        "blade": Material(REAPER_BLADE, "metal", scratches),
        "edge": Material(REAPER_EDGE, "metal"),
        "crimson": Material(REAPER_CRIMSON, "gem"),
        "shell": Material(REAPER_SHELL, "glass"),
    }
    # The second hand holds the haft towards the upper end, the main hand in the middle.
    anchors = Anchors(pivot=(0.0, 0.0, -4.0), support=(0.0, 0.0, -10.0), blades=blades)
    return Weapon("quadruple_reaper", boxes, materials, atlas=(128, 128), anchors=anchors)


# ---------------------------------------------------------------------------------------------------------------
# Worldsplitter Greatblade
# ---------------------------------------------------------------------------------------------------------------

SPLITTER_STEEL: Palette = ((200, 204, 224, 255), (140, 144, 170, 255), (88, 92, 120, 255), (40, 42, 62, 255))
SPLITTER_PEARL: Palette = ((255, 252, 255, 220), (236, 230, 246, 190), (204, 200, 230, 180), (160, 160, 206, 210))
SPLITTER_GOLD: Palette = ((255, 238, 170, 255), (240, 190, 80, 255), (170, 116, 34, 255), (84, 52, 14, 255))
SPLITTER_DARK: Palette = ((84, 80, 100, 255), (54, 50, 68, 255), (32, 30, 44, 255), (14, 12, 20, 255))
SPLITTER_RIFT: Palette = ((255, 255, 255, 255), (250, 240, 255, 255), (220, 210, 250, 255), (180, 170, 240, 255))
SPLITTER_RUNE: Palette = ((255, 250, 220, 255), (255, 225, 140, 255), (245, 190, 80, 255), (200, 140, 40, 255))
SPLITTER_SHARD: Palette = ((240, 250, 255, 190), (200, 230, 250, 130), (160, 200, 240, 160), (110, 150, 220, 210))


def worldsplitter_greatblade() -> Weapon:
    """Worldsplitter Greatblade: a vast blade of pale steel, 44 pixels long and 10 wide, layered with pearl on both
    faces and split down its length by a glowing rainbow crack; small golden runes along its edge bands; a wide
    gold guard over dark metal, a dark grip and a gold pommel holding a rainbow gem; and shards of pearl and glass
    floating clear of both edges."""
    boxes = [
        # Hilt.
        Box("body", "dark", (-1.0, -1.0, -4.0), (2, 2, 10), inflate=0.1),
        ring("body", "gold", -1.0, inflate=0.2), ring("body", "gold", 3.0, inflate=0.2),
        Box("body", "gold", (-1.5, -1.5, 6.0), (3, 3, 2), inflate=0.1),
        Box("glow", "rift", (-1.0, -1.0, 8.0), (2, 2, 1), inflate=0.1),
        Box("body", "dark", (-1.5, -6.0, -6.0), (3, 12, 2), inflate=0.05),
        Box("body", "gold", (-2.0, -8.0, -5.5), (4, 16, 1), inflate=0.05),
        Box("body", "gold", (-1.5, -9.0, -6.0), (3, 2, 2)),
        Box("body", "gold", (-1.5, 7.0, -6.0), (3, 2, 2)),
        # The blade, its tapering point, and its pearl layers.
        Box("body", "steel", (-1.0, -5.0, -48.0), (2, 10, 42)),
        Box("body", "steel", (-1.0, -3.5, -51.0), (2, 7, 3)),
        Box("body", "steel", (-0.5, -2.0, -53.0), (1, 4, 2)),
        Box("glass", "pearl", (-1.0, -3.5, -46.0), (2, 7, 38), inflate=0.15),
        # The rainbow crack down the middle, standing proud of the pearl.
        *segment_chain("glow", "rift", (0.0, 0.0, -8.0), [5, 6, 5, 6, 5, 6, 5],
                       [8.0, -10.0, 6.0, -8.0, 10.0, -6.0, 4.0], [1] * 7, thickness=2, inflate=0.22),
        # Runes along the edge bands.
        *[Box("glow", "rune", (-1.0, y, z), (2, 1, 1), inflate=0.08)
          for z in (-12.0, -15.0, -18.0, -36.0, -39.0) for y in (-4.6, 3.6)],
        # Floating shards, clear of the edges.
        Box("glass", "shard", (-0.5, 7.0, -22.0), (1, 2, 3), pivot=(0.0, 8.0, -20.5), rotation=(30.0, 0.0, 0.0)),
        Box("glass", "shard", (-0.5, -9.0, -30.0), (1, 2, 2), pivot=(0.0, -8.0, -29.0), rotation=(-40.0, 0.0, 0.0)),
        Box("glass", "shard", (-0.5, 7.0, -40.0), (1, 1, 2), pivot=(0.0, 7.5, -39.0), rotation=(55.0, 0.0, 0.0)),
        Box("body", "gold", (-0.5, -8.5, -44.0), (1, 1, 1), inflate=-0.1),
    ]
    materials = {
        "dark": Material(SPLITTER_DARK, "rubber"),
        "gold": Material(SPLITTER_GOLD, "metal"),
        "steel": Material(SPLITTER_STEEL, "metal", scratches),
        "pearl": Material(SPLITTER_PEARL, "glass", nacre),
        "rift": Material(SPLITTER_RIFT, "gem", rainbow_edge),
        "rune": Material(SPLITTER_RUNE, "gem"),
        "shard": Material(SPLITTER_SHARD, "glass", nacre),
    }
    blade = Blade([(0.0, 0.0, -7.0), (0.0, 0.0, -21.0), (0.0, 0.0, -35.0), (0.0, 0.0, -48.0), (0.0, 0.0, -53.0)],
                  [straight_edge((0.0, -5.0, -7.0), (0.0, -5.0, -48.0), (0.0, -1.0, 0.0)),
                   straight_edge((0.0, 5.0, -7.0), (0.0, 5.0, -48.0), (0.0, 1.0, 0.0))])
    anchors = Anchors(pivot=(0.0, 0.0, -14.0), support=(0.0, 0.0, 4.0), blades=[blade])
    return Weapon("worldsplitter_greatblade", boxes, materials, atlas=(128, 256), anchors=anchors)


# ---------------------------------------------------------------------------------------------------------------
# Status effect icons
# ---------------------------------------------------------------------------------------------------------------

def build_stunned_icon() -> Pixels:
    """Status icon of Stunned (18x18): three yellow stars circling over a dazed bubble."""
    canvas = Canvas(18)
    canvas.draw_soap_bubble(9.0, 11.0, 5.5, 1.2, 230, 40)
    for cx, cy in ((4, 4), (9, 2), (14, 4)):
        for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
            canvas.set(cx + dx, cy + dy, (255, 226, 80, 255))
        canvas.set(cx, cy, (255, 255, 220, 255))
    return canvas.pixels


def build_sundered_icon() -> Pixels:
    """Status icon of Sundered (18x18): a grey breastplate split by an orange crack."""
    canvas = Canvas(18)
    plate = (120, 124, 140, 255)
    shade = (70, 72, 88, 255)
    for y in range(3, 16):
        half = 6 if y < 11 else 6 - (y - 10)
        for x in range(9 - half, 9 + half):
            canvas.set(x, y, shade if x in (9 - half, 9 + half - 1) or y in (3, 15) else plate)
    for x, y in ((9, 3), (8, 4), (9, 5), (10, 6), (9, 7), (8, 8), (8, 9), (9, 10), (10, 11), (9, 12), (8, 13),
                 (9, 14)):
        canvas.set(x, y, (255, 140, 50, 255))
    canvas.set(9, 7, (255, 230, 160, 255))
    return canvas.pixels


WEAPONS: list[Callable[[], Weapon]] = [glaive, dragon_slayer, cataclysm_maul, titanbreaker_axe,
                                       twin_abyss_blades, twin_abyss_blades_off, bubblebreaker_gauntlets,
                                       bubblebreaker_gauntlets_off, royal_chakrams, royal_chakrams_off,
                                       serpent_chainblade, serpent_chainblade_handle, serpent_chainblade_head,
                                       eclipse_scythe, quadruple_reaper, worldsplitter_greatblade, tidal_breaker]


# ---------------------------------------------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------------------------------------------

def pack(weapon: Weapon) -> None:
    """Place every box's texture in shelves from the top left of the atlas.

    Raises:
        ValueError: if the atlas is full.
    """
    atlas_w, atlas_h = weapon.atlas
    x = y = shelf = 0
    weapon.placed = []
    for box in weapon.boxes:
        width, height, depth = box.size
        needed_w = 2 * (width + depth)
        needed_h = depth + height
        if x + needed_w > atlas_w:
            x, y, shelf = 0, y + shelf, 0
        if needed_w > atlas_w or y + needed_h > atlas_h:
            raise ValueError(f"{weapon.id}: the {atlas_w}x{atlas_h} atlas is full")
        weapon.placed.append((box, x, y))
        x += needed_w
        shelf = max(shelf, needed_h)


def faces(u: int, v: int, size: tuple[int, int, int]) -> list[tuple[int, int, int, int]]:
    """Texture rectangles (left, top, width, height) of the six faces of a box at (u, v)."""
    width, height, depth = size
    return [
        (u + depth, v, width, depth),
        (u + depth + width, v, width, depth),
        (u, v + depth, depth, height),
        (u + depth, v + depth, width, height),
        (u + depth + width, v + depth, depth, height),
        (u + 2 * depth + width, v + depth, width, height),
    ]


def texture(weapon: Weapon) -> Pixels:
    """The weapon's texture: every face of every box painted in its material."""
    canvas = TextureCanvas(*weapon.atlas)
    for box, u, v in weapon.placed:
        material = weapon.materials[box.material]
        for left, top, width, height in faces(u, v, box.size):
            paint_face_rect(canvas, left, top, width, height, material.palette, material.finish)
            if material.extra is not None:
                material.extra(canvas, left, top, width, height)
    return canvas.pixels


def geometry(weapon: Weapon) -> dict[str, object]:
    """The box model for JsonBoxModels: boxes by group, positions relative to their pivot."""
    groups: dict[str, list[dict[str, object]]] = {group: [] for group in GROUPS}
    for box, u, v in weapon.placed:
        groups[box.group].append({
            "uv": [u, v],
            "pivot": list(box.pivot),
            "rotation": [math.radians(angle) for angle in box.rotation],
            "from": [round(o - p, 4) for o, p in zip(box.origin, box.pivot)],
            "size": list(box.size),
            "inflate": box.inflate,
            "min_tier": 0,
            "cape": False,
        })
    return {"texture_width": weapon.atlas[0], "texture_height": weapon.atlas[1], "groups": groups}


def item_model(weapon: Weapon) -> dict[str, object]:
    """The item model: drawn by code (builtin), with the mop's hand positions so the grip sits in the fist."""
    plain = {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}
    hand = {"rotation": [90, 0, 0], "translation": [0, 1.35, 1.6], "scale": [1, 1, 1]}
    return {
        "parent": "minecraft:builtin/entity",
        "gui_light": "front",
        "textures": {"particle": f"{MOD_ID}:item/{weapon.id}_model"},
        "display": {
            "thirdperson_righthand": hand, "thirdperson_lefthand": hand,
            "firstperson_righthand": plain, "firstperson_lefthand": plain,
            "gui": plain, "ground": plain, "fixed": plain, "head": plain,
        },
    }


def blade_anchors() -> dict[str, object]:
    """Every weapon's anchors (``BladeAnchors``), by model id.

    Raises:
        ValueError: if a weapon has no anchors.
    """
    anchors: dict[str, object] = {}
    for build in WEAPONS:
        weapon = build()
        if weapon.anchors is None:
            if weapon.id == "serpent_chainblade_handle":
                continue
            raise ValueError(f"{weapon.id}: no anchors")
        anchors[weapon.id] = weapon.anchors.to_json()
    anchors["serpent_chainblade_docked"] = SERPENT_DOCKED_ANCHORS.to_json()
    return anchors


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate the warrior weapons' models and textures.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    assets = args.resources / "assets" / MOD_ID
    written = 0
    try:
        for build in WEAPONS:
            weapon = build()
            weapon.validate()
            pack(weapon)
            write_json(assets / "item_models" / f"{weapon.id}.json", geometry(weapon))
            write_png(assets / "textures" / "item" / f"{weapon.id}_model.png", texture(weapon))
            written += 2
            if weapon.is_item:
                write_json(assets / "models" / "item" / f"{weapon.id}.json", item_model(weapon))
                written += 1
        write_json(assets / "item_models" / "blade_anchors.json", blade_anchors())
        written += 1
        write_png(assets / "textures" / "mob_effect" / "stunned.png", build_stunned_icon())
        write_png(assets / "textures" / "mob_effect" / "sundered.png", build_sundered_icon())
        written += 2
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {written} files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
