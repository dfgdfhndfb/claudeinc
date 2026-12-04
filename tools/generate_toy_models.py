#!/usr/bin/env python3
"""Generate the 3D item models of the Bubble Gun mod (the pistol, the soap grenade and the bubble blower) and paint
their texture.

Both are chunky cartoon toys built from cubes, Blockbench style, detailed the way voxel shooter
weapons are: every face of every cube gets its own pixel-art in one shared 128x128 atlas, with a dark
outline, a lit bevel, panel seams, rivets, grip ridges, vents and glints. Faces of the same material
and size share one painted region.

The grenade is a single model (``soap_grenade.json``), also drawn for the flying grenade entity.
The pistol comes in variants:

all combinations, 2 x 3 x 5 = 30 models:

* ring:  the normal wand ring, or the wide one of the big bubble mode (predicate ``bubblegun:big_nozzle``);
* fill:  full, half or low soap in the tank; the tank empties as the gun wears out (``bubblegun:used``);
* slosh: the soap leaning hard left, a bit left, level, a bit right or hard right, driven by the
  client-side sway simulation while the gun is moved (``bubblegun:slosh``, 0..1 with 0.5 = level).

All variants inherit the texture and hand positions from ``bubble_gun_display.json``.

Usage:
    python3 tools/generate_toy_models.py [--models DIR] [--texture FILE]

Stale ``bubble_gun*.json`` files that are no longer generated are removed from the models directory.
"""

from __future__ import annotations

import argparse
import json
import math
import sys
from dataclasses import dataclass
from pathlib import Path

import pg3d_style
from generate_textures import RGBA, WHITE, Canvas, encode_png, film_tint, lerp_color

DEFAULT_MODELS_DIR = Path("src/main/resources/assets/bubblegun/models/item")
DEFAULT_TEXTURE = Path("src/main/resources/assets/bubblegun/textures/item/toy_parts.png")
TEXTURE_ID = "bubblegun:item/toy_parts"
MOD_ID = "bubblegun"
BASE_MODEL = "bubble_gun"
GRENADE_MODEL = "soap_grenade"
BLOWER_MODEL = "bubble_blower"
DISPLAY_PARENT = "bubble_gun_display"
SIDE_FACES = ("north", "south", "east", "west")
CAP_FACES = ("up", "down")
# Element rotations allowed by the game.
ALLOWED_ANGLES = (-45.0, -22.5, 0.0, 22.5, 45.0)

# Texture layout: model UVs always span 0..16 whatever the texture size, so with a 128 texel atlas
# one UV unit is 8 texels. Every model pixel gets 2 texels of detail.
ATLAS_SIZE = 128
TEXELS_PER_PIXEL = 2
UV_UNITS = 16
TEXELS_PER_UV = ATLAS_SIZE // UV_UNITS
MIN_FACE_TEXELS = 2
# Faces narrower than this get no dark outline.
OUTLINE_MIN_TEXELS = 4
# All soap faces share one small region: the soap changes size between variants.
SHARED_PATCH_TEXELS = 8

# The gun points to north (-z), its top is +y. Units are model pixels (1/16 block).
GRIP_ROTATION_ORIGIN = (8.0, 6.5, 11.0)
GRIP_TILT_DEGREES = -22.5

# Inside of the glass tank: the soap fills this box from the floor up.
TANK_X = (6.5, 9.5)
TANK_Z = (6.5, 10.5)
TANK_FLOOR_Y = 10.5
TANK_MAX_SOAP = 3.0
TANK_MIN_SOAP = 0.3


@dataclass(frozen=True)
class Style:
    """How a material is painted: colours of the lit edge, the face, the shaded edge and the outline, and a pattern."""

    light: RGBA
    base: RGBA
    dark: RGBA
    outline: RGBA
    pattern: str


STYLES: dict[str, Style] = {
    "body": Style((205, 255, 240, 255), (96, 222, 196, 255), (40, 150, 140, 255), (20, 84, 90, 255), "plate"),
    "accent": Style((255, 205, 230, 255), (255, 112, 182, 255), (190, 50, 125, 255), (110, 24, 70, 255), "stripes"),
    "trim": Style((255, 250, 200, 255), (255, 210, 64, 255), (205, 135, 25, 255), (120, 70, 10, 255), "shiny"),
    "grip": Style((214, 182, 255, 255), (150, 100, 236, 255), (95, 58, 175, 255), (48, 26, 96, 255), "ridges"),
    "vent": Style((255, 205, 230, 255), (255, 112, 182, 255), (190, 50, 125, 255), (110, 24, 70, 255), "vent"),
    "glass": Style((250, 254, 255, 210), (205, 238, 255, 60), (150, 205, 235, 150), (120, 180, 220, 200), "glass"),
    "liquid": Style((190, 250, 255, 235), (90, 210, 250, 215), (50, 140, 225, 230), (40, 110, 200, 235), "liquid"),
    "film": Style(WHITE, WHITE, WHITE, WHITE, "film"),
    "violet_glass": Style((245, 235, 255, 215), (200, 185, 255, 80), (160, 140, 235, 160), (130, 110, 210, 210),
                          "glass"),
}
SHARED_MATERIALS = frozenset({"liquid", "film"})
FILM_ALPHA = 185


@dataclass(frozen=True)
class Fill:
    """A soap level: file name part, soap height in pixels, and the wear from which it is shown."""

    name: str
    height: float
    from_wear: float


@dataclass(frozen=True)
class Slosh:
    """A slosh frame: file name part, how the soap leans, and the predicate value from which it is shown.

    ``step`` raises the right half of the soap and lowers the left half by that many pixels
    (negative leans the other way); ``tilt`` turns the whole soap block around z instead.
    """

    name: str
    step: float
    tilt: float
    from_value: float


FILLS = (Fill("full", 2.6, 0.0), Fill("half", 1.6, 0.34), Fill("low", 0.7, 0.67))
SLOSHES = (
    Slosh("l2", 0.0, -22.5, 0.0),
    Slosh("l1", -0.5, 0.0, 0.15),
    Slosh("0", 0.0, 0.0, 0.38),
    Slosh("r1", 0.5, 0.0, 0.62),
    Slosh("r2", 0.0, 22.5, 0.85),
)
LEVEL = SLOSHES[2]
RINGS = ("small", "big")


@dataclass(frozen=True)
class Cube:
    """One cube of the model: two opposite corners, a material and an optional rotation."""

    start: tuple[float, float, float]
    end: tuple[float, float, float]
    material: str
    angle: float = 0.0
    axis: str = "x"
    origin: tuple[float, float, float] = (8.0, 8.0, 8.0)

    def __post_init__(self) -> None:
        if any(a >= b for a, b in zip(self.start, self.end)):
            raise ValueError(f"cube {self.start} -> {self.end} must have a positive size on every axis")
        if self.material not in STYLES:
            raise ValueError(f"unknown material {self.material!r}")
        if self.angle not in ALLOWED_ANGLES:
            raise ValueError(f"rotation angle must be one of {ALLOWED_ANGLES}, got {self.angle}")
        if self.axis not in ("x", "y", "z"):
            raise ValueError(f"rotation axis must be x, y or z, got {self.axis!r}")

    def face_size(self, face: str) -> tuple[float, float]:
        """Width and height of a face in model pixels, as it lies in the texture."""
        dx, dy, dz = (b - a for a, b in zip(self.start, self.end))
        if face in ("north", "south"):
            return dx, dy
        if face in ("east", "west"):
            return dz, dy
        return dx, dz

    def to_json(self, atlas: "Atlas") -> dict[str, object]:
        """Serialize as a model element, painting (or reusing) a texture region for every face."""
        faces = {}
        for face in SIDE_FACES + CAP_FACES:
            width, height = self.face_size(face)
            faces[face] = {"uv": atlas.region(self.material, width, height, face in CAP_FACES), "texture": "#gun"}
        element: dict[str, object] = {"from": list(self.start), "to": list(self.end), "faces": faces}
        if self.angle != 0.0:
            element["rotation"] = {"angle": self.angle, "axis": self.axis, "origin": list(self.origin)}
        return element


class Atlas:
    """The gun texture: hands out painted regions, packing them in rows (shelves) from the top left."""

    def __init__(self) -> None:
        self.canvas = Canvas(ATLAS_SIZE)
        self._regions: dict[tuple[str, int, int, bool], list[float]] = {}
        self._cursor_x = 0
        self._shelf_y = 0
        self._shelf_height = 0

    def region(self, material: str, width: float, height: float, cap: bool) -> list[float]:
        """UV rectangle of a painted region for a face of the given size in model pixels.

        Raises:
            ValueError: if the atlas is full.
        """
        if material in SHARED_MATERIALS:
            texels_w = texels_h = SHARED_PATCH_TEXELS
            key = (material, texels_w, texels_h, False)
        else:
            texels_w = max(MIN_FACE_TEXELS, math.ceil(width * TEXELS_PER_PIXEL))
            texels_h = max(MIN_FACE_TEXELS, math.ceil(height * TEXELS_PER_PIXEL))
            key = (material, texels_w, texels_h, cap)
        if key not in self._regions:
            left, top = self._allocate(texels_w, texels_h)
            paint_face(self.canvas, left, top, texels_w, texels_h, STYLES[material], cap)
            self._regions[key] = [left / TEXELS_PER_UV, top / TEXELS_PER_UV,
                                  (left + texels_w) / TEXELS_PER_UV, (top + texels_h) / TEXELS_PER_UV]
        return self._regions[key]

    def _allocate(self, width: int, height: int) -> tuple[int, int]:
        if width > ATLAS_SIZE or height > ATLAS_SIZE:
            raise ValueError(f"a {width}x{height} face does not fit into the {ATLAS_SIZE} texel atlas")
        if self._cursor_x + width > ATLAS_SIZE:
            self._shelf_y += self._shelf_height
            self._cursor_x = 0
            self._shelf_height = 0
        if self._shelf_y + height > ATLAS_SIZE:
            raise ValueError("the gun texture atlas is full")
        position = (self._cursor_x, self._shelf_y)
        self._cursor_x += width
        self._shelf_height = max(self._shelf_height, height)
        return position


def paint_face(canvas: Canvas, left: int, top: int, width: int, height: int, style: Style, cap: bool) -> None:
    """Paint one face region in the toy-shooter look: painted tone bands, the material's pattern, a rim light
    and shadow, a coloured outline and glints (see ``pg3d_style``)."""
    if style.pattern == "film":
        _paint_film(canvas, left, top, width, height)
        return
    style = vivid_style(style)
    lit = lerp_color(style.base, style.light, 0.55)
    shaded = lerp_color(style.base, style.dark, 0.6)
    lit_rows = max(1, round(height * 0.3))
    shaded_rows = max(1, round(height * 0.25))
    for y in range(height):
        shade = lit if y < lit_rows else shaded if y >= height - shaded_rows else style.base
        for x in range(width):
            canvas.set(left + x, top + y, shade)

    _paint_pattern(canvas, left, top, width, height, style, cap)

    # Rim inside the outline: lit top-left, shaded bottom-right.
    if width >= 4 and height >= 4:
        for x in range(1, width - 1):
            canvas.set(left + x, top + 1, style.light)
            canvas.set(left + x, top + height - 2, style.dark)
        for y in range(1, height - 1):
            canvas.set(left + 1, top + y, style.light)
            canvas.set(left + width - 2, top + y, style.dark)
    # Faces only a few texels across would be nothing but outline: they just get a lit top and shaded bottom.
    if width < OUTLINE_MIN_TEXELS or height < OUTLINE_MIN_TEXELS:
        for x in range(width):
            canvas.set(left + x, top, style.light)
            canvas.set(left + x, top + height - 1, style.dark)
        return
    # One texel coloured outline: the cartoon edge of every part.
    for x in range(width):
        canvas.set(left + x, top, style.outline)
        canvas.set(left + x, top + height - 1, style.outline)
    for y in range(height):
        canvas.set(left, top + y, style.outline)
        canvas.set(left + width - 1, top + y, style.outline)
    # Bright corner glints on bigger faces.
    if width >= 6 and height >= 6:
        canvas.set(left + 2, top + 2, WHITE)
        canvas.set(left + 3, top + 2, lerp_color(style.light, WHITE, 0.6))


def vivid_style(style: Style) -> Style:
    """The style with its colours pushed to the shared saturated, high-contrast palette."""
    light, base, dark, outline = pg3d_style.vivid((style.light, style.base, style.dark, style.outline))
    return Style(light, base, dark, outline, style.pattern)


def _paint_pattern(canvas: Canvas, left: int, top: int, width: int, height: int, style: Style, cap: bool) -> None:
    """The detail that tells materials apart; drawn before the bevel and outline."""
    inner_x = range(2, width - 2)
    inner_y = range(2, height - 2)
    if style.pattern == "plate":
        # A panel seam across long side faces, and rivets in the corners of big faces.
        if not cap and height >= 8:
            seam = height // 2
            for x in inner_x:
                canvas.set(left + x, top + seam, style.outline)
                canvas.set(left + x, top + seam + 1, style.light)
        if width >= 10 and height >= 8:
            for x, y in ((3, 3), (width - 4, 3), (3, height - 4), (width - 4, height - 4)):
                canvas.set(left + x, top + y, style.light)
                canvas.set(left + x + 1, top + y + 1, style.outline)
    elif style.pattern == "stripes":
        for y in inner_y:
            for x in inner_x:
                if (x + y) % 4 == 0:
                    canvas.set(left + x, top + y, lerp_color(style.base, style.light, 0.45))
    elif style.pattern == "shiny":
        # A broad diagonal specular streak near the top left and a thin one beside it.
        for y in inner_y:
            for x in inner_x:
                if x + y in (4, 5, 6):
                    canvas.set(left + x, top + y, lerp_color(style.light, WHITE, 0.6))
                elif x + y == 8:
                    canvas.set(left + x, top + y, style.light)
    elif style.pattern == "ridges":
        for y in inner_y:
            if y % 2 == 0:
                for x in inner_x:
                    canvas.set(left + x, top + y, style.dark)
    elif style.pattern == "vent":
        for y in inner_y:
            if y % 2 == 1 and y < height - 2:
                for x in range(3, width - 3):
                    canvas.set(left + x, top + y, style.outline)
    elif style.pattern == "glass":
        # Two parallel diagonal glints, the classic look of a glass pane.
        for y in range(height):
            for x in range(width):
                if x + y in (3, 4, 7):
                    canvas.set(left + x, top + y, (255, 255, 255, 235))
    elif style.pattern == "liquid":
        # Bubbles rising through the soap.
        for x, y in ((2, 5), (5, 3), (4, 6)):
            if x < width - 1 and y < height - 1:
                canvas.set(left + x, top + y, style.light)
    else:
        raise ValueError(f"unknown pattern {style.pattern!r}")


def _paint_film(canvas: Canvas, left: int, top: int, width: int, height: int) -> None:
    """The soap film: the same rainbow as the bubble rims, with one glint."""
    for y in range(height):
        for x in range(width):
            canvas.set(left + x, top + y, (*film_tint((x + y) / (width + height)), FILM_ALPHA))
    canvas.set(left + 1, top + 1, WHITE)


def tilted(start: tuple[float, float, float], end: tuple[float, float, float], material: str) -> Cube:
    """A part of the grip: tilted back together with the grip."""
    return Cube(start, end, material, GRIP_TILT_DEGREES, "x", GRIP_ROTATION_ORIGIN)


def wand_ring(big: bool) -> list[Cube]:
    """The bubble-wand ring at the muzzle: a square frame with a soap film inside."""
    half, top_y = (3.5, 12.0) if big else (2.5, 11.0)
    z0, z1 = 0.5, 2.0
    left, right, bottom = 8.0 - half, 8.0 + half, top_y - 2 * half
    return [
        Cube((left, top_y - 1.0, z0), (right, top_y, z1), "accent"),
        Cube((left, bottom, z0), (right, bottom + 1.0, z1), "accent"),
        Cube((left, bottom + 1.0, z0), (left + 1.0, top_y - 1.0, z1), "accent"),
        Cube((right - 1.0, bottom + 1.0, z0), (right, top_y - 1.0, z1), "accent"),
        Cube((left + 1.0, bottom + 1.0, z0 + 0.6), (right - 1.0, top_y - 1.0, z0 + 0.9), "film"),
    ]


def soap(height: float, slosh: Slosh) -> list[Cube]:
    """The soap in the tank for one fill level and slosh frame.

    Raises:
        ValueError: if the soap height is out of the tank.
    """
    if not TANK_MIN_SOAP <= height <= TANK_MAX_SOAP:
        raise ValueError(f"soap height must be in [{TANK_MIN_SOAP}, {TANK_MAX_SOAP}], got {height}")
    x0, x1 = TANK_X
    z0, z1 = TANK_Z
    if slosh.step != 0.0:
        middle = (x0 + x1) / 2
        left = min(TANK_MAX_SOAP, max(TANK_MIN_SOAP, height - slosh.step))
        right = min(TANK_MAX_SOAP, max(TANK_MIN_SOAP, height + slosh.step))
        return [
            Cube((x0, TANK_FLOOR_Y, z0), (middle, TANK_FLOOR_Y + left, z1), "liquid"),
            Cube((middle, TANK_FLOOR_Y, z0), (x1, TANK_FLOOR_Y + right, z1), "liquid"),
        ]
    # A tilted block turns around its own middle, so the amount of soap stays the same.
    origin = ((x0 + x1) / 2, TANK_FLOOR_Y + height / 2, (z0 + z1) / 2)
    return [Cube((x0, TANK_FLOOR_Y, z0), (x1, TANK_FLOOR_Y + height, z1), "liquid", slosh.tilt, "z", origin)]


def gun_cubes(big_ring: bool, fill: Fill, slosh: Slosh) -> list[Cube]:
    """All cubes of one variant of the gun."""
    return [
        # Chunky body with rounded top and bottom, a pink tail bulb and a tail fin.
        Cube((6.0, 6.5, 5.0), (10.0, 10.5, 12.0), "body"),
        Cube((6.5, 10.5, 5.5), (9.5, 11.0, 11.5), "body"),
        Cube((6.5, 6.0, 5.5), (9.5, 6.5, 11.5), "body"),
        Cube((6.5, 7.0, 12.0), (9.5, 10.0, 13.5), "accent"),
        Cube((7.5, 10.5, 11.5), (8.5, 12.5, 13.5), "accent"),
        # Vented side plates with yellow dials.
        Cube((5.75, 7.5, 9.0), (6.0, 9.5, 11.5), "vent"),
        Cube((10.0, 7.5, 9.0), (10.25, 9.5, 11.5), "vent"),
        Cube((5.75, 8.0, 6.5), (6.0, 9.0, 7.5), "trim"),
        Cube((10.0, 8.0, 6.5), (10.25, 9.0, 7.5), "trim"),
        # Stubby barrel with a pink band, a front sight and an emitter underneath.
        Cube((7.0, 7.5, 2.0), (9.0, 9.5, 5.0), "trim"),
        Cube((6.75, 7.25, 3.25), (9.25, 9.75, 4.0), "accent"),
        Cube((7.6, 9.5, 2.25), (8.4, 10.25, 3.0), "accent"),
        Cube((7.25, 6.5, 2.5), (8.75, 7.5, 4.5), "trim"),
        *wand_ring(big_ring),
        # Glass dome tank on a yellow collar, with a yellow knob, and the soap inside.
        Cube((5.75, 10.5, 5.75), (10.25, 11.0, 11.25), "trim"),
        Cube((6.0, 10.5, 6.0), (10.0, 13.5, 11.0), "glass"),
        Cube((6.5, 13.5, 6.5), (9.5, 14.5, 10.5), "glass"),
        Cube((7.25, 14.5, 7.75), (8.75, 15.5, 9.25), "trim"),
        *soap(fill.height, slosh),
        # Fat ridged grip with a pink butt cap.
        tilted((6.75, 2.0, 9.5), (9.25, 6.5, 12.5), "grip"),
        tilted((6.5, 1.25, 9.75), (9.5, 2.25, 12.75), "accent"),
        # Trigger guard and trigger.
        Cube((7.5, 4.5, 7.0), (8.5, 6.5, 7.75), "trim"),
        Cube((7.5, 4.0, 7.0), (8.5, 4.75, 10.0), "trim"),
        Cube((7.6, 5.0, 8.5), (8.4, 6.5, 9.25), "accent"),
    ]


def display_model() -> dict[str, object]:
    """The shared parent: texture and the position of the gun in hands, in the inventory, on the ground and in frames.

    First person draws the model in camera space, so the north-pointing gun needs no turn.
    Third person draws it in the frame of the arm, where a quarter turn around x stands it upright with
    the barrel forward; translation y then moves it forward and z up, so the grip lands in the fist
    (checked in game: an extra quarter turn around y points the barrel sideways, out of the right hand).
    For the left hand the game mirrors y and z rotations, so they are negated here.
    """
    return {
        "textures": {"gun": TEXTURE_ID, "particle": TEXTURE_ID},
        "gui_light": "side",
        "display": {
            "thirdperson_righthand": {"rotation": [90, 0, 0], "translation": [0, 1.35, 1.6], "scale": [0.45] * 3},
            "thirdperson_lefthand": {"rotation": [90, 0, 0], "translation": [0, 1.35, 1.6], "scale": [0.45] * 3},
            "firstperson_righthand": {"rotation": [0, 4, 0], "translation": [1.5, 1.0, -3.0], "scale": [0.45] * 3},
            "firstperson_lefthand": {"rotation": [0, -4, 0], "translation": [1.5, 1.0, -3.0], "scale": [0.45] * 3},
            "gui": {"rotation": [20, -110, 0], "translation": [0, -0.5, 0], "scale": [0.8] * 3},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5] * 3},
            "fixed": {"rotation": [0, 90, 0], "translation": [0, 0, 0], "scale": [0.85] * 3},
        },
    }


def grenade_cubes() -> list[Cube]:
    """The soap grenade: a round mint bomb with a pink belt, a soap window, a yellow fuse cap, a lever and a pin ring."""
    return [
        # A rounded body: a core cube plus slabs sticking out on every axis.
        Cube((5.0, 4.5, 5.0), (11.0, 10.5, 11.0), "body"),
        Cube((4.5, 5.5, 5.5), (11.5, 9.5, 10.5), "body"),
        Cube((5.5, 5.5, 4.5), (10.5, 9.5, 11.5), "body"),
        Cube((5.5, 4.0, 5.5), (10.5, 4.5, 10.5), "body"),
        Cube((5.5, 10.5, 5.5), (10.5, 11.0, 10.5), "body"),
        # Pink belt all the way round.
        Cube((4.25, 6.75, 5.25), (11.75, 7.75, 10.75), "accent"),
        Cube((5.25, 6.75, 4.25), (10.75, 7.75, 11.75), "accent"),
        # Windows with soap behind glass on two sides.
        Cube((6.5, 8.0, 4.3), (9.5, 9.25, 4.5), "liquid"),
        Cube((6.5, 8.0, 11.5), (9.5, 9.25, 11.7), "liquid"),
        # Yellow fuse cap with a pink tip.
        Cube((6.75, 11.0, 6.75), (9.25, 12.0, 9.25), "trim"),
        Cube((7.5, 12.0, 7.5), (8.5, 12.5, 8.5), "accent"),
        # Safety lever over the top and down the back.
        Cube((7.5, 11.75, 9.25), (8.5, 12.25, 11.75), "trim"),
        Cube((7.5, 8.5, 11.75), (8.5, 12.25, 12.25), "trim"),
        # Pin ring on the side of the cap.
        Cube((4.75, 12.75, 7.75), (6.75, 13.25, 8.25), "accent"),
        Cube((4.75, 11.25, 7.75), (5.25, 12.75, 8.25), "accent"),
        Cube((4.75, 11.0, 7.75), (6.75, 11.5, 8.25), "accent"),
        # Yellow bubble nozzles at the bottom.
        Cube((5.5, 4.75, 7.5), (6.0, 5.5, 8.5), "trim"),
        Cube((10.0, 4.75, 7.5), (10.5, 5.5, 8.5), "trim"),
    ]


def grenade_model(atlas: Atlas) -> dict[str, object]:
    """The grenade model with its own hand, inventory, ground and frame positions."""
    return {
        "textures": {"gun": TEXTURE_ID, "particle": TEXTURE_ID},
        "gui_light": "side",
        "display": {
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.0, 0.5], "scale": [0.5] * 3},
            "thirdperson_lefthand": {"rotation": [75, -45, 0], "translation": [0, 2.0, 0.5], "scale": [0.5] * 3},
            "firstperson_righthand": {"rotation": [0, 30, 0], "translation": [1.5, 2.5, -1.0], "scale": [0.55] * 3},
            "firstperson_lefthand": {"rotation": [0, -30, 0], "translation": [1.5, 2.5, -1.0], "scale": [0.55] * 3},
            "gui": {"rotation": [25, 35, 0], "translation": [0, 0, 0], "scale": [1.3] * 3},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.6] * 3},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.2] * 3},
        },
        "elements": [cube.to_json(atlas) for cube in grenade_cubes()],
    }


def blower_cubes() -> list[Cube]:
    """The bubble blower, pointing north like the gun with its handle where the gun's grip is.

    A violet glass tube ends in a round-cornered golden ring with a soap film; behind it a glass reservoir of
    soap with rising bubbles, a ridged violet handle with a pink gem, and a golden mouthpiece.
    """
    return [
        # Ring with cut corners, and the film inside it.
        Cube((6.0, 7.0, 0.25), (10.0, 8.0, 1.0), "trim"),
        Cube((6.0, 2.0, 0.25), (10.0, 3.0, 1.0), "trim"),
        Cube((5.0, 3.0, 0.25), (6.0, 7.0, 1.0), "trim"),
        Cube((10.0, 3.0, 0.25), (11.0, 7.0, 1.0), "trim"),
        Cube((6.0, 3.0, 0.5), (10.0, 7.0, 0.7), "film"),
        # Collar and glass tube.
        Cube((7.25, 4.25, 1.0), (8.75, 5.75, 1.5), "trim"),
        Cube((7.5, 4.5, 1.5), (8.5, 5.5, 5.0), "violet_glass"),
        # Reservoir: a golden cap, the glass bulb and the soap in it.
        Cube((6.5, 3.5, 5.0), (9.5, 6.5, 5.5), "trim"),
        Cube((6.25, 3.25, 5.5), (9.75, 6.75, 8.5), "violet_glass"),
        Cube((6.75, 3.5, 6.0), (9.25, 5.25, 8.0), "liquid"),
        # Golden band, ridged handle with a pink gem, and the mouthpiece with its pink rim.
        Cube((6.5, 3.5, 8.5), (9.5, 6.5, 9.0), "trim"),
        Cube((6.75, 3.75, 9.0), (9.25, 6.25, 13.0), "grip"),
        Cube((7.5, 6.25, 10.5), (8.5, 6.75, 11.5), "accent"),
        Cube((7.0, 4.0, 13.0), (9.0, 6.0, 13.5), "accent"),
        Cube((7.25, 4.25, 13.5), (8.75, 5.75, 15.5), "trim"),
    ]


def blower_model(atlas: Atlas) -> dict[str, object]:
    """The blower model; held, shown and framed exactly like the gun (same parent)."""
    return {
        "parent": f"{MOD_ID}:item/{DISPLAY_PARENT}",
        "elements": [cube.to_json(atlas) for cube in blower_cubes()],
    }


def variant_name(ring: str, fill: Fill, slosh: Slosh) -> str:
    """File name (without extension) of a variant."""
    return f"{BASE_MODEL}_{ring}_{fill.name}_{slosh.name}"


def variant_model(atlas: Atlas, ring: str, fill: Fill, slosh: Slosh) -> dict[str, object]:
    """A variant: the shared parent plus its cubes."""
    return {
        "parent": f"{MOD_ID}:item/{DISPLAY_PARENT}",
        "elements": [cube.to_json(atlas) for cube in gun_cubes(ring == "big", fill, slosh)],
    }


def overrides() -> list[dict[str, object]]:
    """Variant switches of the base model.

    The game uses the last override whose every predicate is at or above its threshold. Listing the
    combinations with ring outermost and slosh innermost, each in ascending order, makes that last match
    exactly the variant whose thresholds are the highest ones still reached.
    """
    entries: list[dict[str, object]] = []
    for ring in RINGS:
        for fill in FILLS:
            for slosh in SLOSHES:
                predicate = {
                    f"{MOD_ID}:big_nozzle": 1.0 if ring == "big" else 0.0,
                    f"{MOD_ID}:used": fill.from_wear,
                    f"{MOD_ID}:slosh": slosh.from_value,
                }
                entries.append({"predicate": predicate, "model": f"{MOD_ID}:item/{variant_name(ring, fill, slosh)}"})
    return entries


def build(atlas: Atlas) -> dict[str, dict[str, object]]:
    """All model files, keyed by file name without extension; paints the atlas on the way."""
    models: dict[str, dict[str, object]] = {DISPLAY_PARENT: display_model()}
    for ring in RINGS:
        for fill in FILLS:
            for slosh in SLOSHES:
                models[variant_name(ring, fill, slosh)] = variant_model(atlas, ring, fill, slosh)
    # The base model looks like the calm, full, normal-ring gun when no predicate applies (e.g. while loading).
    base = variant_model(atlas, RINGS[0], FILLS[0], LEVEL)
    base["overrides"] = overrides()
    models[BASE_MODEL] = base
    models[GRENADE_MODEL] = grenade_model(atlas)
    models[BLOWER_MODEL] = blower_model(atlas)
    return models


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate the 3D pistol and grenade models and their texture.")
    parser.add_argument("--models", type=Path, default=DEFAULT_MODELS_DIR,
                        help="models/item directory (default: %(default)s)")
    parser.add_argument("--texture", type=Path, default=DEFAULT_TEXTURE,
                        help="shared toy texture file (default: %(default)s)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    models_dir: Path = args.models
    texture: Path = args.texture
    try:
        atlas = Atlas()
        models = build(atlas)
        models_dir.mkdir(parents=True, exist_ok=True)
        for stale in models_dir.glob(f"{BASE_MODEL}*.json"):
            if stale.stem not in models:
                stale.unlink()
                print(f"removed {stale}")
        for name, model in models.items():
            (models_dir / f"{name}.json").write_text(json.dumps(model, indent=2) + "\n", encoding="utf-8")
        texture.parent.mkdir(parents=True, exist_ok=True)
        texture.write_bytes(encode_png(atlas.canvas.pixels))
        print(f"wrote {len(models)} models to {models_dir} and the texture to {texture}")
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
