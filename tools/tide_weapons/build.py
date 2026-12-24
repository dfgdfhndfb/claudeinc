"""Writes the tide weapons' models (``docs/TIDE_WEAPONS.md``):

* the Tidal Breaker: ``geo/warrior/tidal_breaker.geo.json`` and ``.layers.json``, its texture
  ``textures/entity/warrior/tidal_breaker.png``, ``animations/warrior/tidal_breaker.animation.json``, its item model
  ``models/item/tidal_breaker.json`` (drawn by code, like every warrior weapon; its break particle is the box
  silhouette's texture) and ``blockbench/warrior/tidal_breaker.bbmodel``;
* the Leviathan of the Leviathan Tide: ``geo/ranger/projectile/leviathan_*`` with its texture and animations (built
  by ``tools.ranger_weapons.build`` as ranger projectile models).

The hammer's box silhouette (``item_models/tidal_breaker.json``, for its swing ghosts) and its swing anchors
(``item_models/blade_anchors.json``) are written by ``generate_warrior_assets.py``.

Usage: ``python3 -m tools.tide_weapons.build [--check]``; ``--check`` builds into a scratch folder and fails if
anything shipped differs from what the generator makes.
"""

from __future__ import annotations

import argparse
import filecmp
import sys
import tempfile
from pathlib import Path

from PIL import Image

from tools.ranger_weapons.build import bbmodel, geo_json, layer_config
from tools.ranger_weapons.materials import paint
from tools.ranger_weapons.palette import any_palette
from tools.ranger_weapons.roster import REPO
from tools.summoner_armor import build as armor_build
from tools.summoner_armor.atlas import layout

from . import hammer

MOD_ID = "bubblegun"


def item_model(texture: str) -> dict:
    """A warrior weapon's item model: drawn by code (``builtin/entity``) with the warrior weapons' hand positions,
    its texture as the break particle."""
    plain = {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}
    hand = {"rotation": [90, 0, 0], "translation": [0, 1.35, 1.6], "scale": [1, 1, 1]}
    return {
        "parent": "minecraft:builtin/entity",
        "gui_light": "front",
        "textures": {"particle": f"{MOD_ID}:item/{texture}"},
        "display": {
            "thirdperson_righthand": hand, "thirdperson_lefthand": hand,
            "firstperson_righthand": plain, "firstperson_lefthand": plain,
            "gui": plain, "ground": plain, "fixed": plain, "head": plain,
        },
    }


def build_hammer(resources: Path, blockbench: Path) -> list[Path]:
    """Writes the Tidal Breaker's files; returns them."""
    assets = resources / "assets" / MOD_ID
    colours = any_palette(hammer.NAME)
    built = hammer.tidal_breaker(colours)
    model = built.model
    width, height, _ = layout(model)
    texture = assets / "textures" / "entity" / "warrior" / f"{hammer.NAME}.png"
    texture.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(paint(model, colours, width, height), "RGBA").save(texture, optimize=True)
    geo = assets / "geo" / "warrior" / f"{hammer.NAME}.geo.json"
    layers = assets / "geo" / "warrior" / f"{hammer.NAME}.layers.json"
    animation = assets / "animations" / "warrior" / f"{hammer.NAME}.animation.json"
    item = assets / "models" / "item" / f"{hammer.NAME}.json"
    project = blockbench / "warrior" / f"{hammer.NAME}.bbmodel"
    geometry = geo_json(model, f"geometry.warrior.{hammer.NAME}", width, height)
    description = geometry["minecraft:geometry"][0]["description"]
    description["visible_bounds_width"] = 4.5
    description["visible_bounds_height"] = 4.5
    armor_build.write_json(geo, geometry, compact=True)
    armor_build.write_json(layers, layer_config(colours))
    armor_build.write_json(animation, hammer.animations(built), compact=True)
    armor_build.write_json(item, item_model(f"{hammer.NAME}_model"))
    relative = "../../src/main/resources/assets/bubblegun/textures/entity/warrior"
    armor_build.write_json(project, bbmodel(model, hammer.NAME, width, height, texture, relative), compact=True)
    return [geo, layers, texture, animation, item, project]


def build(resources: Path, blockbench: Path) -> list[Path]:
    """Writes everything; returns the files written."""
    return build_hammer(resources, blockbench)


def check(resources: Path, blockbench: Path) -> list[str]:
    """Builds into a scratch folder and lists the shipped files that differ from it or are missing."""
    with tempfile.TemporaryDirectory() as scratch:
        scratch_resources = Path(scratch) / "resources"
        scratch_blockbench = Path(scratch) / "blockbench"
        problems = []
        for made in build(scratch_resources, scratch_blockbench):
            if made.is_relative_to(scratch_resources):
                shipped = resources / made.relative_to(scratch_resources)
            else:
                shipped = blockbench / made.relative_to(scratch_blockbench)
            if not shipped.is_file():
                problems.append(f"missing: {shipped}")
            elif not filecmp.cmp(made, shipped, shallow=False):
                problems.append(f"out of date: {shipped}")
        return problems


def main() -> int:
    """Command line entry point; returns the exit code."""
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--resources", type=Path, default=REPO / "src" / "main" / "resources")
    parser.add_argument("--blockbench", type=Path, default=REPO / "blockbench")
    parser.add_argument("--check", action="store_true", help="fail if the shipped files are out of date")
    args = parser.parse_args()
    if args.check:
        problems = check(args.resources, args.blockbench)
        for problem in problems:
            print(problem, file=sys.stderr)
        return 1 if problems else 0
    for path in build(args.resources, args.blockbench):
        print(path)
    return 0


if __name__ == "__main__":
    sys.exit(main())
