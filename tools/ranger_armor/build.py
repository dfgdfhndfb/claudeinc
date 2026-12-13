"""Writes the ranger armour's assets from ``pieces.py``: per set and piece a Bedrock model, its layer config and its
texture, plus each set's animations and Blockbench projects. Run ``python3 -m tools.ranger_armor.build``.

Outputs (under ``src/main/resources/assets/bubblegun/``): ``geo/ranger_armor/<set>_<piece>.geo.json`` and
``.layers.json``, ``textures/models/armor/ranger/<set>_<piece>.png``, ``animations/ranger_armor/<set>.animation.json``;
and ``blockbench/ranger_armor/<set>_<piece>.bbmodel`` at the repository root. Icons: ``tools.ranger_armor.icons``.
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

from tools.ranger_weapons.build import write_model
from tools.ranger_weapons.kit import Built
from tools.ranger_weapons.parts import Rig
from tools.summoner_armor import build as armor_build

from . import animations
from .palette import SETS
from .pieces import PIECES

REPO = Path(__file__).resolve().parents[2]


def build(resources: Path, blockbench: Path, only: set[str] | None = None) -> list[str]:
    """Writes every set's assets (or only the sets named); returns a line per model.

    :raises ValueError: if ``only`` names an unknown set
    """
    known = {armour.id for armour in SETS}
    if only and not only <= known:
        raise ValueError(f"unknown sets: {sorted(only - known)}")
    assets = resources / "assets" / "bubblegun"
    report = []
    for armour in SETS:
        if only and armour.id not in only:
            continue
        models = []
        for piece, builder in PIECES:
            model = builder(armour)
            name = f"{armour.id}_{piece}"
            width, height, density = write_model(Built(model, Rig()), name, armour.palette, assets, blockbench,
                                                 geo_folder="ranger_armor", texture_folder="models/armor/ranger",
                                                 identifier=f"geometry.ranger_armor.{name}")
            _armour_bounds(assets / "geo" / "ranger_armor" / f"{name}.geo.json")
            models.append(model)
            report.append(f"{name}: {model.cube_count()} cubes, {len(model.bones)} bones, {width}x{height} at "
                          f"{density} texels a pixel")
        armor_build.write_json(assets / "animations" / "ranger_armor" / f"{armour.id}.animation.json",
                               animations.for_set(armour, models), compact=True)
    return report


def _armour_bounds(path: Path) -> None:
    """Gives a worn piece the visible bounds of a player (the weapons' writer sizes them for a held item)."""
    data = json.loads(path.read_text(encoding="utf-8"))
    description = data["minecraft:geometry"][0]["description"]
    description["visible_bounds_width"] = 4
    description["visible_bounds_height"] = 4
    description["visible_bounds_offset"] = [0, 1.5, 0]
    armor_build.write_json(path, data, compact=True)


def main() -> None:
    """Command line entry point."""
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--resources", type=Path, default=REPO / "src" / "main" / "resources")
    parser.add_argument("--blockbench", type=Path, default=REPO / "blockbench")
    parser.add_argument("--only", nargs="*", help="set ids to build (default: all)")
    args = parser.parse_args()
    for line in build(args.resources, args.blockbench, set(args.only) if args.only else None):
        print(line)


if __name__ == "__main__":
    main()
