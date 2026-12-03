#!/usr/bin/env python3
"""Generate the block models and the multipart blockstate of the soap puddle.

A floor puddle block connects to its solid floor-puddle neighbours like a fence does (properties
``north``, ``east``, ``south``, ``west``) and is put together from a 3x3 grid of flat pieces:

* centre: always soap;
* side: solid soap towards a connected neighbour, otherwise a wavy rounded edge (random variant);
* corner: solid if both of its sides are connected, a rounded quarter if neither is, and a band that
  continues the rounded edge if only one is.

All solid pieces use the same seamless fill texture, so a big puddle is one smooth spill with
rounded edges. ``thin`` floor blocks at the ragged edge of a puddle, and all wall splotches, are
separate blots (random variant, and on the floor a random quarter turn).

The textures are drawn by tools/generate_textures.py.

Usage:
    python3 tools/generate_puddle_models.py [--assets DIR]

``DIR`` is the ``assets/bubblegun`` directory of the mod. Stale ``soap_puddle*.json`` block models are removed.
"""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

from generate_textures import PUDDLE_VARIANTS

DEFAULT_ASSETS_DIR = Path("src/main/resources/assets/bubblegun")
MOD_ID = "bubblegun"
BLOCK = "soap_puddle"
# Thickness of the film in model pixels.
FILM_THICKNESS = 0.25
# Piece bounds in model pixels; the textures use the same grid at two texels per pixel.
INNER = 4
OUTER = 12
FULL = 16
# Quarter turns of the y axis that point the wall model (built against the north side) at each wall.
WALL_TURNS = {"north": 0, "east": 90, "south": 180, "west": 270}
FLOOR_TURNS = (0, 90, 180, 270)

# Area of each piece as (x0, z0, x1, z1).
SIDE_AREAS = {
    "north": (INNER, 0, OUTER, INNER),
    "south": (INNER, OUTER, OUTER, FULL),
    "west": (0, INNER, INNER, OUTER),
    "east": (OUTER, INNER, FULL, OUTER),
}
# Corner name -> (the side towards north or south, the side towards west or east, area).
CORNERS = {
    "north_west": ("north", "west", (0, 0, INNER, INNER)),
    "north_east": ("north", "east", (OUTER, 0, FULL, INNER)),
    "south_west": ("south", "west", (0, OUTER, INNER, FULL)),
    "south_east": ("south", "east", (OUTER, OUTER, FULL, FULL)),
}
CENTRE_AREA = (INNER, INNER, OUTER, OUTER)

FILL = f"{BLOCK}_fill"
EDGE_TEXTURES = [f"{BLOCK}_edge_{variant}" for variant in range(PUDDLE_VARIANTS)]
BLOT_TEXTURES = [f"{BLOCK}_thin_{variant}" for variant in range(PUDDLE_VARIANTS)]
# A corner whose north/south side is connected continues the west/east rounded edge as a band,
# which is what the north-south corridor shape has in its corners; and the other way round.
BAND_ALONG_X = f"{BLOCK}_corridor_ns"
BAND_ALONG_Z = f"{BLOCK}_corridor_we"


def texture_id(texture: str) -> str:
    """Full id of a puddle block texture."""
    return f"{MOD_ID}:block/{texture}"


def model_id(model: str) -> str:
    """Full id of a puddle block model."""
    return f"{MOD_ID}:block/{model}"


def piece_model(texture: str, area: tuple[int, int, int, int]) -> dict[str, object]:
    """A flat floor piece covering ``area`` of the block, showing the same area of ``texture``."""
    x0, z0, x1, z1 = area
    element = {
        "from": [x0, 0, z0],
        "to": [x1, FILM_THICKNESS, z1],
        "shade": False,
        "faces": {"up": {"uv": [x0, z0, x1, z1], "texture": "#film"}},
    }
    return {"ambientocclusion": False, "textures": {"particle": texture_id(texture), "film": texture_id(texture)},
            "elements": [element]}


def blot_model(texture: str, wall: bool) -> dict[str, object]:
    """A whole-block blot: lying on the floor, or standing against the north side of the block for walls."""
    if wall:
        element = {"from": [0, 0, 0], "to": [FULL, FULL, FILM_THICKNESS], "shade": False,
                   "faces": {"south": {"uv": [0, 0, FULL, FULL], "texture": "#film"}}}
    else:
        element = {"from": [0, 0, 0], "to": [FULL, FILM_THICKNESS, FULL], "shade": False,
                   "faces": {"up": {"uv": [0, 0, FULL, FULL], "texture": "#film"}}}
    return {"ambientocclusion": False, "textures": {"particle": texture_id(texture), "film": texture_id(texture)},
            "elements": [element]}


def build_models() -> dict[str, dict[str, object]]:
    """All puddle block models, keyed by file name without extension."""
    models: dict[str, dict[str, object]] = {f"{BLOCK}_centre": piece_model(FILL, CENTRE_AREA)}
    for side, area in SIDE_AREAS.items():
        models[f"{BLOCK}_{side}_full"] = piece_model(FILL, area)
        for variant, texture in enumerate(EDGE_TEXTURES):
            models[f"{BLOCK}_{side}_edge_{variant}"] = piece_model(texture, area)
    for corner, (_, _, area) in CORNERS.items():
        models[f"{BLOCK}_{corner}_full"] = piece_model(FILL, area)
        models[f"{BLOCK}_{corner}_round"] = piece_model(EDGE_TEXTURES[0], area)
        models[f"{BLOCK}_{corner}_band_x"] = piece_model(BAND_ALONG_X, area)
        models[f"{BLOCK}_{corner}_band_z"] = piece_model(BAND_ALONG_Z, area)
    for variant, texture in enumerate(BLOT_TEXTURES):
        models[f"{BLOCK}_blot_floor_{variant}"] = blot_model(texture, wall=False)
        models[f"{BLOCK}_blot_wall_{variant}"] = blot_model(texture, wall=True)
    return models


def solid_floor(**sides: str) -> dict[str, str]:
    """Multipart condition: a connected-style floor puddle with the given side states."""
    return {"support": "down", "thin": "false", **sides}


def build_blockstate() -> dict[str, object]:
    """The multipart blockstate: pieces for solid floor puddles, blots for thin ones and for walls."""
    parts: list[dict[str, object]] = [{"when": solid_floor(), "apply": {"model": model_id(f"{BLOCK}_centre")}}]
    for side in SIDE_AREAS:
        parts.append({"when": solid_floor(**{side: "true"}), "apply": {"model": model_id(f"{BLOCK}_{side}_full")}})
        parts.append({
            "when": solid_floor(**{side: "false"}),
            "apply": [{"model": model_id(f"{BLOCK}_{side}_edge_{variant}")} for variant in range(PUDDLE_VARIANTS)],
        })
    for corner, (vertical, horizontal, _) in CORNERS.items():
        for vertical_state, horizontal_state, shape in (
            ("true", "true", "full"),
            ("false", "false", "round"),
            ("true", "false", "band_x"),
            ("false", "true", "band_z"),
        ):
            parts.append({
                "when": solid_floor(**{vertical: vertical_state, horizontal: horizontal_state}),
                "apply": {"model": model_id(f"{BLOCK}_{corner}_{shape}")},
            })
    parts.append({
        "when": {"support": "down", "thin": "true"},
        "apply": [{"model": model_id(f"{BLOCK}_blot_floor_{variant}"), "y": turn}
                  for variant in range(PUDDLE_VARIANTS) for turn in FLOOR_TURNS],
    })
    for side, turn in WALL_TURNS.items():
        parts.append({
            "when": {"support": side},
            "apply": [{"model": model_id(f"{BLOCK}_blot_wall_{variant}"), "y": turn} for variant in range(PUDDLE_VARIANTS)],
        })
    return {"multipart": parts}


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate the soap puddle block models and blockstate.")
    parser.add_argument("--assets", type=Path, default=DEFAULT_ASSETS_DIR,
                        help="assets/bubblegun directory (default: %(default)s)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    assets: Path = args.assets
    models_dir = assets / "models" / "block"
    try:
        models = build_models()
        models_dir.mkdir(parents=True, exist_ok=True)
        for stale in models_dir.glob(f"{BLOCK}*.json"):
            if stale.stem not in models:
                stale.unlink()
        for name, model in models.items():
            (models_dir / f"{name}.json").write_text(json.dumps(model, indent=2) + "\n", encoding="utf-8")
        blockstate = assets / "blockstates" / f"{BLOCK}.json"
        blockstate.parent.mkdir(parents=True, exist_ok=True)
        blockstate.write_text(json.dumps(build_blockstate(), indent=2) + "\n", encoding="utf-8")
        print(f"wrote {len(models)} models and {blockstate}")
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
