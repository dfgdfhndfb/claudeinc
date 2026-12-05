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
from generate_textures import Palette, Pixels, TextureCanvas, paint_face_rect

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


@dataclass
class Weapon:
    """One weapon: its id, its boxes and its materials, and the size of its texture atlas (model pixels)."""

    id: str
    boxes: list[Box]
    materials: dict[str, Material]
    atlas: tuple[int, int] = (128, 128)
    placed: list[tuple[Box, int, int]] = field(default_factory=list)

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
    return Weapon("abyssal_glaive", boxes, materials)


WEAPONS: list[Callable[[], Weapon]] = [glaive]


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
            write_json(assets / "models" / "item" / f"{weapon.id}.json", item_model(weapon))
            written += 3
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {written} files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
