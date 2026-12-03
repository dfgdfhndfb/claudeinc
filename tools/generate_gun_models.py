#!/usr/bin/env python3
"""Generate the 3D item models of the Bubble Gun.

The pistol is built from cubes, Blockbench style, and comes in six variants: two nozzles
(normal, and the wide bell of the big bubble mode) times three soap levels in the tank
(full, half, low; the tank empties as the gun wears out). The base model picks the variant
through the ``bubblegun:big_nozzle`` and ``bubblegun:used`` item predicates registered by the client.

All variants inherit textures and hand positions from ``bubble_gun_display.json``.

Usage:
    python3 tools/generate_gun_models.py [--out DIR]

``DIR`` is the ``models/item`` directory of the mod assets.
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
DISPLAY_PARENT = "bubble_gun_display"
FACES = ("north", "south", "east", "west", "up", "down")

# The gun points to north (-z), its top is +y. Units are model pixels (1/16 block).
# Grip: the model is moved in the hand so that this point sits in the fist.
GRIP_ROTATION_ORIGIN = (8.0, 7.0, 10.75)
GRIP_TILT_DEGREES = -22.5

# Height of the soap in the tank, in pixels above the tank floor, per fill level.
TANK_FLOOR_Y = 10.0
FILL_LEVELS: dict[str, float] = {"": 2.5, "_half": 1.5, "_low": 0.6}
# Wear (damage / max damage) from which each fill level is shown.
FILL_THRESHOLDS: dict[str, float] = {"": 0.0, "_half": 0.34, "_low": 0.67}


@dataclass(frozen=True)
class Cube:
    """One cube of the model: two opposite corners, a material and an optional tilt of the grip."""

    start: tuple[float, float, float]
    end: tuple[float, float, float]
    material: str
    tilted: bool = False
    nozzle_film: bool = False

    def __post_init__(self) -> None:
        if any(a >= b for a, b in zip(self.start, self.end)):
            raise ValueError(f"cube {self.start} -> {self.end} must have a positive size on every axis")
        if self.material not in GUN_ATLAS_PATCHES:
            raise ValueError(f"unknown material {self.material!r}")

    def to_json(self) -> dict[str, object]:
        """Serialize as a model element; every face shows the whole patch of the material."""
        faces = {face: {"uv": patch_uv(self.material), "texture": "#gun"} for face in FACES}
        if self.nozzle_film:
            faces["north"] = {"uv": patch_uv("film"), "texture": "#gun"}
        element: dict[str, object] = {"from": list(self.start), "to": list(self.end), "faces": faces}
        if self.tilted:
            element["rotation"] = {"angle": GRIP_TILT_DEGREES, "axis": "x", "origin": list(GRIP_ROTATION_ORIGIN)}
        return element


def patch_uv(material: str) -> list[int]:
    """UV rectangle (in atlas pixels) of a material patch."""
    left, top = GUN_ATLAS_PATCHES[material]
    return [left, top, left + GUN_PATCH_SIZE, top + GUN_PATCH_SIZE]


def gun_cubes(big_nozzle: bool, soap_height: float) -> list[Cube]:
    """All cubes of one variant of the gun.

    Raises:
        ValueError: if the soap would not fit into the tank.
    """
    if not 0.0 < soap_height <= 2.5:
        raise ValueError(f"soap height must be in (0, 2.5], got {soap_height}")

    if big_nozzle:
        nozzle = Cube((5.5, 6.0, -1.0), (10.5, 11.0, 1.5), "brass", nozzle_film=True)
    else:
        nozzle = Cube((6.5, 7.0, 0.0), (9.5, 10.0, 1.5), "brass", nozzle_film=True)

    return [
        # Body, back block and barrel with a brass band and a front sight.
        Cube((6.5, 7.0, 5.0), (9.5, 10.0, 12.0), "steel_light"),
        Cube((7.0, 9.0, 12.0), (9.0, 10.5, 13.5), "steel_dark"),
        Cube((7.0, 7.5, 1.5), (9.0, 9.5, 5.0), "steel"),
        Cube((6.75, 7.25, 3.0), (9.25, 9.75, 3.75), "brass"),
        Cube((7.75, 9.5, 2.0), (8.25, 10.25, 2.75), "steel_dark"),
        nozzle,
        # Glass tank with the soap inside, a cap, and a pipe down to the barrel.
        Cube((6.5, TANK_FLOOR_Y, 6.0), (9.5, 13.0, 11.0), "glass"),
        Cube((7.0, TANK_FLOOR_Y, 6.5), (9.0, TANK_FLOOR_Y + soap_height, 10.5), "liquid"),
        Cube((7.5, 13.0, 8.0), (8.5, 13.75, 9.0), "brass"),
        Cube((7.75, 9.5, 5.0), (8.25, 11.5, 6.0), "brass"),
        # Grip, tilted back, with a dark butt cap.
        Cube((7.0, 2.0, 9.5), (9.0, 7.0, 12.0), "wood", tilted=True),
        Cube((6.75, 1.5, 10.0), (9.25, 2.5, 12.5), "wood_dark", tilted=True),
        # Trigger guard and trigger.
        Cube((7.5, 5.0, 7.5), (8.5, 7.0, 8.0), "steel_dark"),
        Cube((7.5, 4.5, 7.5), (8.5, 5.0, 10.0), "steel_dark"),
        Cube((7.75, 5.5, 8.75), (8.25, 7.0, 9.25), "brass"),
    ]


def display_model() -> dict[str, object]:
    """The shared parent: texture and the position of the gun in hands, in the inventory, on the ground and in frames.

    First person draws the model in camera space, so the north-pointing gun needs no turn.
    Third person: a quarter turn around x stands the gun upright, and a quarter turn around y points the
    barrel forward (checked in game: without the y turn the barrel pointed across the body to the left).
    In that frame translation x moves the gun forward and z up, so the grip lands in the fist.
    For the left hand the game negates y and z rotations and x translation, so they are pre-negated here.
    """
    texture = f"{MOD_ID}:item/bubble_gun"
    return {
        "textures": {"gun": texture, "particle": texture},
        "gui_light": "side",
        "display": {
            "thirdperson_righthand": {"rotation": [90, -90, 0], "translation": [1.75, 0, 2.0], "scale": [0.55] * 3},
            "thirdperson_lefthand": {"rotation": [90, 90, 0], "translation": [-1.75, 0, 2.0], "scale": [0.55] * 3},
            "firstperson_righthand": {"rotation": [0, 4, 0], "translation": [1.0, 2.5, -0.5], "scale": [0.7] * 3},
            "firstperson_lefthand": {"rotation": [0, -4, 0], "translation": [1.0, 2.5, -0.5], "scale": [0.7] * 3},
            "gui": {"rotation": [20, -110, 0], "translation": [0, 0, 0], "scale": [0.85] * 3},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5] * 3},
            "fixed": {"rotation": [0, 90, 0], "translation": [0, 0, 0], "scale": [0.9] * 3},
        },
    }


def variant_name(big_nozzle: bool, fill_suffix: str) -> str:
    """File name (without extension) of a variant; the full, normal-nozzle one is the base model."""
    return "bubble_gun" + ("_big" if big_nozzle else "") + fill_suffix


def variant_model(big_nozzle: bool, fill_suffix: str) -> dict[str, object]:
    """A variant: the shared parent plus its cubes."""
    return {
        "parent": f"{MOD_ID}:item/{DISPLAY_PARENT}",
        "elements": [cube.to_json() for cube in gun_cubes(big_nozzle, FILL_LEVELS[fill_suffix])],
    }


def overrides() -> list[dict[str, object]]:
    """Variant switches of the base model, least specific first: the game uses the last one that matches."""
    entries: list[dict[str, object]] = []
    for big_nozzle in (False, True):
        for fill_suffix, threshold in FILL_THRESHOLDS.items():
            if not big_nozzle and fill_suffix == "":
                continue  # The base model itself.
            predicate: dict[str, float] = {}
            if big_nozzle:
                predicate[f"{MOD_ID}:big_nozzle"] = 1.0
            if threshold > 0.0:
                predicate[f"{MOD_ID}:used"] = threshold
            entries.append({"predicate": predicate, "model": f"{MOD_ID}:item/{variant_name(big_nozzle, fill_suffix)}"})
    return entries


def build_models() -> dict[str, dict[str, object]]:
    """All model files, keyed by file name without extension."""
    models: dict[str, dict[str, object]] = {DISPLAY_PARENT: display_model()}
    for big_nozzle in (False, True):
        for fill_suffix in FILL_LEVELS:
            models[variant_name(big_nozzle, fill_suffix)] = variant_model(big_nozzle, fill_suffix)
    models["bubble_gun"]["overrides"] = overrides()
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
        out_dir.mkdir(parents=True, exist_ok=True)
        for name, model in build_models().items():
            target = out_dir / f"{name}.json"
            target.write_text(json.dumps(model, indent=2) + "\n", encoding="utf-8")
            print(f"wrote {target}")
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
