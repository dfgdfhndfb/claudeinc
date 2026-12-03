#!/usr/bin/env python3
"""Generate the 3D item models of the Bubble Gun.

The pistol is a chunky cartoon toy built from cubes, Blockbench style: a rounded mint body,
a glass dome tank with soap inside, a stubby barrel ending in a bubble-wand ring with a soap film,
a fat grip, a trigger guard and a tail fin.

Variants (all combinations, 2 x 3 x 5 = 30 models):

* ring:  the normal wand ring, or the wide one of the big bubble mode (predicate ``bubblegun:big_nozzle``);
* fill:  full, half or low soap in the tank; the tank empties as the gun wears out (``bubblegun:used``);
* slosh: the soap leaning hard left, a bit left, level, a bit right or hard right, driven by the
  client-side sway simulation while the gun is moved (``bubblegun:slosh``, 0..1 with 0.5 = level).

All variants inherit textures and hand positions from ``bubble_gun_display.json``.

Usage:
    python3 tools/generate_gun_models.py [--out DIR]

``DIR`` is the ``models/item`` directory of the mod assets. Stale ``bubble_gun*.json`` files that are
no longer generated are removed from it.
"""

from __future__ import annotations

import argparse
import json
import sys
from dataclasses import dataclass
from pathlib import Path

from generate_textures import GUN_ATLAS_PATCHES, GUN_PATCH_SIZE

DEFAULT_OUT_DIR = Path("src/main/resources/assets/bubblegun/models/item")
MOD_ID = "bubblegun"
BASE_MODEL = "bubble_gun"
DISPLAY_PARENT = "bubble_gun_display"
FACES = ("north", "south", "east", "west", "up", "down")
# Element rotations allowed by the game.
ALLOWED_ANGLES = (-45.0, -22.5, 0.0, 22.5, 45.0)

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
        if self.material not in GUN_ATLAS_PATCHES:
            raise ValueError(f"unknown material {self.material!r}")
        if self.angle not in ALLOWED_ANGLES:
            raise ValueError(f"rotation angle must be one of {ALLOWED_ANGLES}, got {self.angle}")
        if self.axis not in ("x", "y", "z"):
            raise ValueError(f"rotation axis must be x, y or z, got {self.axis!r}")

    def to_json(self) -> dict[str, object]:
        """Serialize as a model element; every face shows the whole patch of the material."""
        uv = patch_uv(self.material)
        element: dict[str, object] = {
            "from": list(self.start),
            "to": list(self.end),
            "faces": {face: {"uv": uv, "texture": "#gun"} for face in FACES},
        }
        if self.angle != 0.0:
            element["rotation"] = {"angle": self.angle, "axis": self.axis, "origin": list(self.origin)}
        return element


def patch_uv(material: str) -> list[int]:
    """UV rectangle (in atlas pixels) of a material patch."""
    left, top = GUN_ATLAS_PATCHES[material]
    return [left, top, left + GUN_PATCH_SIZE, top + GUN_PATCH_SIZE]


def tilted(start: tuple[float, float, float], end: tuple[float, float, float], material: str) -> Cube:
    """A part of the grip: tilted back together with the grip."""
    return Cube(start, end, material, GRIP_TILT_DEGREES, "x", GRIP_ROTATION_ORIGIN)


def wand_ring(big: bool) -> list[Cube]:
    """The bubble-wand ring at the muzzle: a square frame with a soap film inside."""
    half, top_y, z0, z1 = (3.5, 12.0, 0.5, 2.0) if big else (2.5, 11.0, 0.5, 2.0)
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
    top = TANK_FLOOR_Y + height
    # A tilted block turns around its own middle, so the amount of soap stays the same.
    origin = ((x0 + x1) / 2, TANK_FLOOR_Y + height / 2, (z0 + z1) / 2)
    return [Cube((x0, TANK_FLOOR_Y, z0), (x1, top, z1), "liquid", slosh.tilt, "z", origin)]


def gun_cubes(big_ring: bool, fill: Fill, slosh: Slosh) -> list[Cube]:
    """All cubes of one variant of the gun."""
    return [
        # Chunky body with rounded top and bottom, a pink tail bulb and a tail fin.
        Cube((6.0, 6.5, 5.0), (10.0, 10.5, 12.0), "body"),
        Cube((6.5, 10.5, 5.5), (9.5, 11.0, 11.5), "body"),
        Cube((6.5, 6.0, 5.5), (9.5, 6.5, 11.5), "body"),
        Cube((6.5, 7.0, 12.0), (9.5, 10.0, 13.5), "accent"),
        Cube((7.5, 10.5, 11.5), (8.5, 12.5, 13.5), "accent"),
        # Yellow dials on both sides.
        Cube((5.75, 8.0, 8.0), (6.0, 9.0, 9.0), "trim"),
        Cube((10.0, 8.0, 8.0), (10.25, 9.0, 9.0), "trim"),
        # Stubby barrel with a pink band.
        Cube((7.0, 7.5, 2.0), (9.0, 9.5, 5.0), "trim"),
        Cube((6.75, 7.25, 3.25), (9.25, 9.75, 4.0), "accent"),
        *wand_ring(big_ring),
        # Glass dome tank with a yellow knob, and the soap inside.
        Cube((6.0, 10.5, 6.0), (10.0, 13.5, 11.0), "glass"),
        Cube((6.5, 13.5, 6.5), (9.5, 14.5, 10.5), "glass"),
        Cube((7.25, 14.5, 7.75), (8.75, 15.5, 9.25), "trim"),
        *soap(fill.height, slosh),
        # Fat grip with a pink butt cap.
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
    texture = f"{MOD_ID}:item/bubble_gun"
    return {
        "textures": {"gun": texture, "particle": texture},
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


def variant_name(ring: str, fill: Fill, slosh: Slosh) -> str:
    """File name (without extension) of a variant."""
    return f"{BASE_MODEL}_{ring}_{fill.name}_{slosh.name}"


def variant_model(ring: str, fill: Fill, slosh: Slosh) -> dict[str, object]:
    """A variant: the shared parent plus its cubes."""
    return {
        "parent": f"{MOD_ID}:item/{DISPLAY_PARENT}",
        "elements": [cube.to_json() for cube in gun_cubes(ring == "big", fill, slosh)],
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


def build_models() -> dict[str, dict[str, object]]:
    """All model files, keyed by file name without extension."""
    models: dict[str, dict[str, object]] = {DISPLAY_PARENT: display_model()}
    for ring in RINGS:
        for fill in FILLS:
            for slosh in SLOSHES:
                models[variant_name(ring, fill, slosh)] = variant_model(ring, fill, slosh)
    # The base model looks like the calm, full, normal-ring gun when no predicate applies (e.g. while loading).
    base = variant_model(RINGS[0], FILLS[0], LEVEL)
    base["overrides"] = overrides()
    models[BASE_MODEL] = base
    return models


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate the Bubble Gun 3D item models.")
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT_DIR,
                        help="models/item directory (default: %(default)s)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    out_dir: Path = args.out
    try:
        models = build_models()
        out_dir.mkdir(parents=True, exist_ok=True)
        for stale in out_dir.glob(f"{BASE_MODEL}*.json"):
            if stale.stem not in models:
                stale.unlink()
                print(f"removed {stale}")
        for name, model in models.items():
            target = out_dir / f"{name}.json"
            target.write_text(json.dumps(model, indent=2) + "\n", encoding="utf-8")
        print(f"wrote {len(models)} models to {out_dir}")
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
