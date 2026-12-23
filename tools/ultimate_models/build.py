"""Writes the ultimates expansion's own model (``docs/ULTIMATES_EXPANSION.md``):

the abyss hand: ``geo/ultimate/abyss_hand.geo.json`` and ``.layers.json``, ``textures/entity/ultimate/
abyss_hand.png``, ``animations/ultimate/abyss_hand.animation.json`` and ``blockbench/ultimate/abyss_hand.bbmodel``.

The six gate projectiles are ranger projectile models (``python3 -m tools.ranger_weapons.build --only gate_lance
...``); the four sigils' icons are ``tools/generate_ultimate_sigils.py``'s.

Usage: ``python3 -m tools.ultimate_models.build [--check]``; ``--check`` builds into a scratch folder and fails if
anything shipped differs from what the generator makes.
"""

from __future__ import annotations

import argparse
import filecmp
import sys
import tempfile
from pathlib import Path

from tools.ranger_weapons.build import write_model
from tools.ranger_weapons.palette import any_palette
from tools.ranger_weapons.roster import REPO
from tools.summoner_armor import build as armor_build

from . import hand


def build_hand(assets: Path, blockbench: Path) -> list[Path]:
    """Writes the abyss hand's model, layers, texture, animations and Blockbench project; returns the files."""
    colours = any_palette(hand.NAME)
    built = hand.abyss_hand(colours)
    write_model(built, hand.NAME, colours, assets, blockbench, geo_folder="ultimate",
                texture_folder="entity/ultimate", identifier=f"geometry.ultimate.{hand.NAME}")
    animation = assets / "animations" / "ultimate" / f"{hand.NAME}.animation.json"
    armor_build.write_json(animation, hand.animations(built), compact=True)
    return [assets / "geo" / "ultimate" / f"{hand.NAME}.geo.json",
            assets / "geo" / "ultimate" / f"{hand.NAME}.layers.json",
            assets / "textures" / "entity" / "ultimate" / f"{hand.NAME}.png", animation,
            blockbench / "ultimate" / f"{hand.NAME}.bbmodel"]


def build(resources: Path, blockbench: Path) -> list[Path]:
    """Writes everything; returns the files written."""
    assets = resources / "assets" / "bubblegun"
    return build_hand(assets, blockbench)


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
