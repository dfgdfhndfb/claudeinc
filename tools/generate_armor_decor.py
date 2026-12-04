#!/usr/bin/env python3
"""Generate the big 3D parts sticking out of the armour ("decor") for both armour classes.

The geometry lives here only: every box is written to ``assets/bubblegun/armor_decor/<style>.json``, which
ArmorDecorModel.java reads to build the model, so the Java side and the textures can never disagree.

* ``summoner``: soft and bubbly: bubble pauldrons with floating orbs, a frilly soap collar, a brooch, a cape
  that sways as you move, soap flasks on the belt, bubble knee guards, boot cuffs with bubble pompoms, heel fins.
* ``warrior``: a heavy foam knight: a crest of foam on the helm with a visor, cheek guards and horns, layered
  pauldrons with spikes, vambraces, a gorget, a raised chest emblem, a pressurised foam tank on the back with
  a gauge and pipes, belt plates and tassets, knee cops, and pointed sabatons with heel spurs.

Boxes may only appear from some set on (``min_tier``), so better sets look grander. Each set gets its own
texture ``assets/bubblegun/textures/models/armor/<tier>_decor.png`` with the same layout, painted in its colours.

Coordinates are model pixels in the frame of the body part a group hangs on (vanilla biped model: y points
down, the front is -z). Groups: ``head``, ``chest_body``, ``chest_right_arm``, ``chest_left_arm``,
``legs_body``, ``legs_right_leg``, ``legs_left_leg``, ``feet_right_leg``, ``feet_left_leg``.

Usage:
    python3 tools/generate_armor_decor.py [--resources DIR]
"""

from __future__ import annotations

import argparse
import json
import math
import sys
from dataclasses import dataclass, replace
from pathlib import Path

import art_style
from generate_armor_assets import MOD_ID, TIERS, paint_bubble_face, write_json, write_png
from generate_textures import Palette, Pixels, TextureCanvas, lerp_color, paint_face_rect
from generate_warrior_armor import WARRIOR_TIERS

DEFAULT_RESOURCES = Path("src/main/resources")
ATLAS_WIDTH = 128
ATLAS_HEIGHT = 128
MATERIALS = ("main", "trim", "gem", "dark", "film", "foam", "pearl", "brass")
# Shared decorative materials of every set: mother-of-pearl inlays and brass fittings.
PEARL: Palette = ((255, 252, 246, 255), (232, 226, 240, 255), (176, 166, 200, 255), (92, 82, 124, 255))
BRASS: Palette = ((255, 238, 170, 255), (214, 162, 66, 255), (146, 96, 32, 255), (66, 38, 12, 255))
FOAM_ALPHA = 235
# How each decor material is painted, per class: the summoner's cloth is glossy, the warrior's plates metal.
DECOR_FINISHES = {
    "summoner": {"main": "plastic", "trim": "metal", "gem": "gem", "dark": "rubber", "pearl": "pearl",
                 "brass": "metal"},
    "warrior": {"main": "metal", "trim": "metal", "gem": "gem", "dark": "rubber", "pearl": "pearl",
                "brass": "metal"},
}


@dataclass(frozen=True)
class Box:
    """One decor box.

    ``origin`` is its corner with the smallest coordinates and ``size`` its whole-pixel size; it turns by
    ``rotation`` (degrees, x/y/z) around ``pivot`` (absolute, in the body part frame). ``inflate`` grows (or with
    a negative value shrinks) it on every side without changing its texture. ``cape`` boxes swing with movement.
    """

    group: str
    material: str
    origin: tuple[float, float, float]
    size: tuple[int, int, int]
    pivot: tuple[float, float, float] = (0.0, 0.0, 0.0)
    rotation: tuple[float, float, float] = (0.0, 0.0, 0.0)
    inflate: float = 0.0
    min_tier: int = 0
    cape: bool = False

    def __post_init__(self) -> None:
        if self.material not in MATERIALS:
            raise ValueError(f"unknown decor material {self.material!r}")
        if any(side <= 0 for side in self.size):
            raise ValueError(f"box size must be positive, got {self.size}")

    def mirrored(self) -> "Box":
        """The same box on the other side of the body: x flipped, right groups swapped for left ones."""
        x, y, z = self.origin
        px, py, pz = self.pivot
        rx, ry, rz = self.rotation
        return replace(self,
                       group=self.group.replace("right", "left"),
                       origin=(-(x + self.size[0]), y, z),
                       pivot=(-px, py, pz),
                       rotation=(rx, -ry, -rz))


def both_sides(*boxes: Box) -> list[Box]:
    """Right-side boxes plus their mirror images on the left (for body and head groups: across the middle)."""
    return [*boxes, *(box.mirrored() for box in boxes)]


def summoner_boxes() -> list[Box]:
    """Decor of the summoner armour."""
    arm = "chest_right_arm"
    leg = "legs_right_leg"
    foot = "feet_right_leg"
    return [
        # Bubble pauldrons: a rounded plate, a film dome, a trim rim, a gem, and orbs floating above.
        *both_sides(
            Box(arm, "main", (-5.0, -4.5, -3.5), (7, 2, 7)),
            Box(arm, "trim", (-5.5, -2.8, -4.0), (8, 1, 8)),
            Box(arm, "film", (-4.5, -5.5, -3.0), (6, 1, 6)),
            Box(arm, "film", (-3.5, -7.6, -1.0), (2, 2, 2), inflate=-0.1),
            Box(arm, "film", (-0.5, -6.8, 0.5), (2, 2, 2), inflate=-0.35),
            Box(arm, "gem", (-5.6, -4.4, -1.0), (1, 2, 2)),
            Box(arm, "trim", (-4.5, 7.5, -3.5), (7, 2, 7), inflate=-0.25),
            Box(arm, "film", (-5.6, -2.4, -3.2), (1, 1, 1), min_tier=2),
            Box(arm, "film", (-5.6, -2.4, 2.2), (1, 1, 1), min_tier=2),
            Box(arm, "gem", (-2.0, -9.4, -0.5), (1, 1, 1), min_tier=4),
        ),
        # Frilly soap collar, tilted outwards, and a brooch on the chest.
        Box("chest_body", "film", (-5.0, -3.0, -4.0), (10, 2, 1), (0.0, -1.0, -3.5), (-25.0, 0.0, 0.0)),
        Box("chest_body", "film", (-5.0, -3.0, 3.0), (10, 2, 1), (0.0, -1.0, 3.5), (25.0, 0.0, 0.0)),
        *both_sides(Box("chest_body", "film", (-6.0, -3.0, -3.0), (1, 2, 6), (-5.5, -1.0, 0.0), (0.0, 0.0, 25.0))),
        Box("chest_body", "trim", (-2.0, 1.5, -4.0), (4, 4, 1)),
        Box("chest_body", "gem", (-1.0, 2.5, -4.6), (2, 2, 1)),
        Box("chest_body", "film", (-0.5, 6.0, -4.3), (1, 2, 1), min_tier=1),
        # The cape hangs from the shoulders and swings; better sets get a trimmed hem and a longer cape.
        Box("chest_body", "main", (-4.0, -0.5, 3.1), (8, 14, 1), (0.0, -0.5, 3.5), inflate=-0.25, cape=True),
        Box("chest_body", "trim", (-4.0, 13.2, 3.1), (8, 1, 1), (0.0, -0.5, 3.5), inflate=-0.1, min_tier=2,
            cape=True),
        Box("chest_body", "gem", (-1.0, 2.0, 3.8), (2, 2, 1), (0.0, -0.5, 3.5), min_tier=3, cape=True),
        # Mother-of-pearl clasps holding the cape at the shoulders.
        *both_sides(Box("chest_body", "pearl", (-4.4, -0.6, 3.6), (2, 2, 1), (0.0, -0.5, 3.5), inflate=-0.2,
                        cape=True)),
        # Soap flasks on the belt and a buckle.
        *both_sides(
            Box("legs_body", "film", (-6.4, 9.3, -1.0), (2, 3, 2)),
            Box("legs_body", "gem", (-6.2, 10.6, -0.8), (2, 2, 2), inflate=-0.35),
            Box("legs_body", "trim", (-5.9, 8.4, -0.5), (1, 1, 1)),
            Box("legs_body", "film", (-4.0, 9.3, 2.7), (2, 3, 2), min_tier=1),
        ),
        Box("legs_body", "brass", (-1.5, 9.5, -3.3), (3, 2, 1)),
        Box("legs_body", "pearl", (-0.5, 9.8, -3.7), (1, 1, 1), inflate=0.1),
        # Bubble knee guards.
        *both_sides(
            Box(leg, "film", (-1.5, 4.0, -3.4), (3, 3, 1)),
            Box(leg, "trim", (-2.0, 7.0, -3.4), (4, 1, 1)),
            # Boot cuffs, bubble pompoms on the toes and heel fins.
            Box(foot, "trim", (-3.5, 7.5, -3.5), (7, 1, 7)),
            Box(foot, "film", (-1.0, 10.5, -4.6), (2, 2, 2)),
            Box(foot, "gem", (-0.5, 10.0, -4.9), (1, 1, 1), min_tier=1),
            Box(foot, "film", (-3.7, 8.5, 0.5), (1, 3, 2), (-3.2, 8.5, 1.5), (0.0, 0.0, 20.0), min_tier=3),
        ),
    ]


def warrior_boxes() -> list[Box]:
    """Decor of the warrior armour."""
    arm = "chest_right_arm"
    leg = "legs_right_leg"
    foot = "feet_right_leg"
    crest = [Box("head", "trim", (-1.0, -10.0, -4.5), (2, 1, 9))]
    for i, (z, height) in enumerate(((-4.0, 2), (-2.0, 3), (0.0, 4), (2.0, 3))):
        crest.append(Box("head", "foam", (-0.75, -10.0 - height, z), (1, height, 2), inflate=0.25,
                         min_tier=0 if i else 1))
    return [
        # Helm: foam crest, visor bars, nose guard, cheek guards, horns from the second set, a big crown later.
        *crest,
        Box("head", "dark", (-4.0, -5.0, -5.4), (8, 1, 1)),
        Box("head", "dark", (-4.0, -3.0, -5.4), (8, 1, 1)),
        Box("head", "trim", (-0.5, -7.0, -5.7), (1, 5, 1)),
        *both_sides(
            Box("head", "main", (-5.7, -4.5, -4.5), (1, 4, 5)),
            Box("head", "trim", (-6.5, -6.5, -1.0), (2, 2, 2), min_tier=1),
            Box("head", "trim", (-7.8, -8.2, -0.9), (2, 2, 2), inflate=-0.15, min_tier=1),
            Box("head", "trim", (-8.6, -10.0, -0.5), (1, 2, 1), min_tier=1),
            Box("head", "gem", (-9.0, -11.8, -0.5), (1, 2, 1), inflate=-0.1, min_tier=3),
        ),
        # Layered pauldrons that splay outwards, a ridge, rivets, spikes on better sets; vambraces.
        *both_sides(
            Box(arm, "main", (-6.0, -5.0, -4.0), (8, 3, 8)),
            Box(arm, "trim", (-6.5, -5.6, -0.5), (9, 1, 1)),
            Box(arm, "main", (-6.5, -2.4, -3.5), (5, 2, 7), (-2.0, -2.4, 0.0), (0.0, 0.0, 15.0)),
            Box(arm, "main", (-7.0, -0.6, -3.0), (4, 2, 6), (-2.0, -0.6, 0.0), (0.0, 0.0, 25.0)),
            Box(arm, "trim", (-6.4, -4.4, -4.4), (1, 1, 1), inflate=-0.2),
            Box(arm, "trim", (-6.4, -4.4, 3.4), (1, 1, 1), inflate=-0.2),
            Box(arm, "trim", (-4.5, -8.0, -0.5), (1, 3, 1), min_tier=2),
            Box(arm, "trim", (-2.0, -7.5, -2.5), (1, 2, 1), min_tier=3),
            Box(arm, "trim", (-2.0, -7.5, 1.5), (1, 2, 1), min_tier=3),
            Box(arm, "gem", (-6.6, -4.0, -1.0), (1, 2, 2), min_tier=4),
            Box(arm, "pearl", (-6.3, -4.6, -2.5), (1, 1, 5), inflate=-0.15, min_tier=1),
            Box(arm, "main", (-4.0, 5.0, -3.0), (6, 4, 6), inflate=0.25),
            Box(arm, "trim", (-4.5, 4.6, -3.5), (7, 1, 7)),
            Box(arm, "dark", (-4.5, 7.6, -3.5), (7, 1, 7), inflate=-0.1),
            Box(arm, "trim", (-0.5, 5.0, 3.0), (1, 1, 2), min_tier=3),
        ),
        # Gorget, raised chest emblem with a soap gem.
        Box("chest_body", "main", (-5.0, -2.0, -3.5), (10, 2, 7)),
        Box("chest_body", "trim", (-3.0, 1.5, -4.0), (6, 5, 1)),
        Box("chest_body", "pearl", (-2.0, 2.0, -4.3), (4, 4, 1), inflate=-0.15),
        Box("chest_body", "gem", (-1.0, 3.0, -4.6), (2, 2, 1)),
        # Pressurised foam tank on the back: body, caps, foam window, gauge with a needle, pipes to the shoulders.
        Box("chest_body", "main", (-3.0, 0.0, 3.2), (6, 9, 3)),
        Box("chest_body", "trim", (-2.5, -1.0, 3.2), (5, 1, 3)),
        Box("chest_body", "trim", (-2.5, 9.0, 3.2), (5, 1, 3)),
        Box("chest_body", "foam", (-1.0, 2.0, 5.9), (2, 5, 1)),
        Box("chest_body", "trim", (1.4, 1.0, 5.9), (2, 2, 1)),
        Box("chest_body", "dark", (1.9, 1.5, 6.6), (1, 1, 1), inflate=-0.3),
        *both_sides(Box("chest_body", "dark", (-6.0, -1.6, 1.0), (4, 1, 1))),
        Box("chest_body", "trim", (-0.5, -3.0, 4.2), (1, 2, 1), min_tier=2),
        # Belt plate, buckle, tassets.
        Box("legs_body", "main", (-5.5, 9.0, -3.5), (11, 2, 7), inflate=-0.1),
        Box("legs_body", "brass", (-1.5, 8.5, -4.3), (3, 3, 1)),
        *both_sides(
            Box("legs_body", "main", (-4.5, 11.0, -3.9), (4, 5, 1), (-2.5, 11.0, -3.5), (12.0, 0.0, 0.0)),
            Box("legs_body", "trim", (-4.5, 15.5, -3.9), (4, 1, 1), (-2.5, 11.0, -3.5), (12.0, 0.0, 0.0)),
            # Knee cops with spikes, side thigh plates.
            Box(leg, "main", (-2.5, 4.0, -3.6), (5, 3, 2)),
            Box(leg, "trim", (-0.5, 5.0, -5.0), (1, 1, 2), min_tier=2),
            Box(leg, "main", (-3.3, 0.5, -2.0), (1, 5, 4)),
            # Pointed sabatons, ankle plates, heel spurs.
            Box(foot, "main", (-2.5, 11.0, -5.5), (5, 2, 3)),
            Box(foot, "trim", (-1.5, 11.0, -6.6), (3, 2, 1), inflate=-0.2),
            Box(foot, "main", (-3.5, 8.0, -3.5), (7, 2, 7)),
            Box(foot, "trim", (-0.5, 11.5, 3.0), (1, 1, 2), min_tier=1),
        ),
    ]


STYLES = {"summoner": summoner_boxes, "warrior": warrior_boxes}


@dataclass(frozen=True)
class Placed:
    """A box with the texture corner (u, v) of its faces in the atlas."""

    box: Box
    u: int
    v: int


def pack(boxes: list[Box]) -> list[Placed]:
    """Place every box's texture in shelves from the top left of the atlas.

    Raises:
        ValueError: if the atlas is full.
    """
    placed: list[Placed] = []
    x = y = shelf = 0
    for box in boxes:
        width, height, depth = box.size
        needed_w = 2 * (width + depth)
        needed_h = depth + height
        if x + needed_w > ATLAS_WIDTH:
            x, y, shelf = 0, y + shelf, 0
        if needed_w > ATLAS_WIDTH or y + needed_h > ATLAS_HEIGHT:
            raise ValueError(f"the {ATLAS_WIDTH}x{ATLAS_HEIGHT} decor atlas is full")
        placed.append(Placed(box, x, y))
        x += needed_w
        shelf = max(shelf, needed_h)
    return placed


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


def paint_foam(canvas: TextureCanvas, left: int, top: int, width: int, height: int,
               colour: tuple[int, int, int], seed: int) -> None:
    """Thick foam (model pixels), painted smoothly with little bubble rings."""
    scale = canvas.scale
    art_style.paint_foam(canvas, left * scale, top * scale, width * scale, height * scale, colour, FOAM_ALPHA, seed)


def palettes_for(style: str, tier: object) -> dict[str, Palette]:
    """The colours of every decor material for one set.

    Raises:
        ValueError: for an unknown style.
    """
    if style == "summoner":
        main = tier.main
        dark = (lerp_color(main[1], main[3], 0.4), main[2], main[3], main[3])
        return {"main": main, "trim": tier.trim, "gem": tier.gem, "dark": dark, "pearl": PEARL, "brass": BRASS}
    if style == "warrior":
        return {"main": tier.plate, "trim": tier.trim, "gem": tier.accent, "dark": tier.dark, "pearl": PEARL,
                "brass": BRASS}
    raise ValueError(f"unknown decor style {style!r}")


def build_texture(style: str, tier: object, placed: list[Placed]) -> Pixels:
    """The decor texture of one set: every box's faces painted in its material."""
    canvas = TextureCanvas(ATLAS_WIDTH, ATLAS_HEIGHT)
    palettes = palettes_for(style, tier)
    film_tint = getattr(tier, "bubble", (235, 248, 255))
    foam = getattr(tier, "foam", (245, 252, 255))
    for index, item in enumerate(placed):
        for left, top, width, height in faces(item.u, item.v, item.box.size):
            if item.box.material == "film":
                paint_bubble_face(canvas, left, top, width, height, film_tint, index)
            elif item.box.material == "foam":
                paint_foam(canvas, left, top, width, height, foam, index)
            else:
                paint_face_rect(canvas, left, top, width, height, palettes[item.box.material],
                                DECOR_FINISHES[style][item.box.material])
    return canvas.pixels


def model_json(placed: list[Placed]) -> dict[str, object]:
    """The geometry for ArmorDecorModel.java: boxes by group, positions relative to their pivot."""
    groups: dict[str, list[dict[str, object]]] = {}
    for item in placed:
        box = item.box
        relative = [round(o - p, 4) for o, p in zip(box.origin, box.pivot)]
        groups.setdefault(box.group, []).append({
            "uv": [item.u, item.v],
            "pivot": list(box.pivot),
            "rotation": [math.radians(angle) for angle in box.rotation],
            "from": relative,
            "size": list(box.size),
            "inflate": box.inflate,
            "min_tier": box.min_tier,
            "cape": box.cape,
        })
    return {"texture_width": ATLAS_WIDTH, "texture_height": ATLAS_HEIGHT, "groups": groups}


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate the 3D armour decor of both armour classes.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    assets = args.resources / "assets" / MOD_ID
    tiers_by_style = {"summoner": TIERS, "warrior": WARRIOR_TIERS}
    try:
        written = 0
        for style, build_boxes in STYLES.items():
            placed = pack(build_boxes())
            write_json(assets / "armor_decor" / f"{style}.json", model_json(placed))
            written += 1
            for tier in tiers_by_style[style]:
                write_png(assets / "textures" / "models" / "armor" / f"{tier.id}_decor.png",
                          build_texture(style, tier, placed))
                written += 1
        print(f"wrote {written} files")
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
