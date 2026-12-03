#!/usr/bin/env python3
"""Generate the block models and the blockstate of the soap puddle.

Every texture variant drawn by tools/generate_textures.py (full and thin, see ``PUDDLE_VARIANTS``)
gets a floor model and a wall model. The blockstate picks a random variant for every block, and on
the floor also a random quarter turn, so a puddle looks like an irregular spill instead of a tiled carpet.
Thin variants are used where ``thin=true``: at the ragged edge of a puddle.

Usage:
    python3 tools/generate_puddle_models.py [--assets DIR]

``DIR`` is the ``assets/bubblegun`` directory of the mod.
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
# Quarter turns of the y axis that point the wall model (built against the north side) at each wall.
WALL_TURNS = {"north": 0, "east": 90, "south": 180, "west": 270}
FLOOR_TURNS = (0, 90, 180, 270)


def texture_names(thin: bool) -> list[str]:
    """Texture file names (without extension) of the full or thin variants."""
    prefix = f"{BLOCK}_thin_" if thin else f"{BLOCK}_"
    return [f"{prefix}{variant}" for variant in range(PUDDLE_VARIANTS)]


def film_model(texture: str, wall: bool) -> dict[str, object]:
    """A flat film: lying on the floor, or standing against the north side of the block for walls."""
    if wall:
        element = {"from": [0, 0, 0], "to": [16, 16, FILM_THICKNESS], "shade": False,
                   "faces": {"south": {"uv": [0, 0, 16, 16], "texture": "#film"}}}
    else:
        element = {"from": [0, 0, 0], "to": [16, FILM_THICKNESS, 16], "shade": False,
                   "faces": {"up": {"uv": [0, 0, 16, 16], "texture": "#film"}}}
    texture_id = f"{MOD_ID}:block/{texture}"
    return {"ambientocclusion": False, "textures": {"particle": texture_id, "film": texture_id}, "elements": [element]}


def model_name(texture: str, wall: bool) -> str:
    """Model file name (without extension) for a texture on the floor or on a wall."""
    return texture.replace(BLOCK, f"{BLOCK}_{'wall' if wall else 'floor'}", 1)


def build_models() -> dict[str, dict[str, object]]:
    """All puddle block models, keyed by file name without extension."""
    models: dict[str, dict[str, object]] = {}
    for thin in (False, True):
        for texture in texture_names(thin):
            for wall in (False, True):
                models[model_name(texture, wall)] = film_model(texture, wall)
    return models


def build_blockstate() -> dict[str, object]:
    """Random variant (and on the floor a random turn) for every support side and thinness."""
    variants: dict[str, object] = {}
    for thin in (False, True):
        textures = texture_names(thin)
        key_thin = "true" if thin else "false"
        variants[f"support=down,thin={key_thin}"] = [
            {"model": f"{MOD_ID}:block/{model_name(texture, False)}", "y": turn}
            for texture in textures
            for turn in FLOOR_TURNS
        ]
        for side, turn in WALL_TURNS.items():
            variants[f"support={side},thin={key_thin}"] = [
                {"model": f"{MOD_ID}:block/{model_name(texture, True)}", "y": turn} for texture in textures
            ]
    return {"variants": variants}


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
                print(f"removed {stale}")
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
