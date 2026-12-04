#!/usr/bin/env python3
"""Generate the data files of the summoner expansion: crafting recipes of the summoner weapons and the
advancements that unlock each recipe in the recipe book once the player picks up its key material.

Usage:
    python3 tools/generate_summoner_data.py [--resources DIR]
"""

from __future__ import annotations

import argparse
import sys
from dataclasses import dataclass
from pathlib import Path

from generate_armor_assets import MOD_ID, write_json

DEFAULT_RESOURCES = Path("src/main/resources")


@dataclass(frozen=True)
class Recipe:
    """A shaped recipe of one expansion item.

    Attributes:
        result: item id (without the namespace).
        pattern: the crafting grid rows.
        key: pattern symbol -> item id (with the namespace).
        unlock: item id (with the namespace) whose pickup unlocks the recipe.
        category: recipe book category.
    """

    result: str
    pattern: tuple[str, ...]
    key: dict[str, str]
    unlock: str
    category: str = "equipment"

    def validate(self) -> None:
        """Raise ValueError if the pattern and the key do not match each other."""
        if not 1 <= len(self.pattern) <= 3 or any(not 1 <= len(row) <= 3 for row in self.pattern):
            raise ValueError(f"{self.result}: the pattern must fit a 3x3 grid")
        if len({len(row) for row in self.pattern}) != 1:
            raise ValueError(f"{self.result}: all pattern rows must have the same width")
        used = {symbol for row in self.pattern for symbol in row if symbol != " "}
        if used != set(self.key):
            raise ValueError(f"{self.result}: pattern symbols {sorted(used)} do not match key {sorted(self.key)}")


def mod(name: str) -> str:
    """A namespaced id of this mod."""
    return f"{MOD_ID}:{name}"


RECIPES: tuple[Recipe, ...] = (
    Recipe("bubble_wand", ("  C", " S ", "S  "),
           {"C": mod("bubble_crystal"), "S": "minecraft:stick"}, mod("bubble_crystal")),
    Recipe("foam_bell", (" G ", "FFF", "F F"),
           {"G": "minecraft:gold_nugget", "F": mod("dense_foam")}, mod("dense_foam")),
    Recipe("jellyfish_lantern", (" P ", "GLG", " C "),
           {"P": mod("pearl_fragment"), "G": "minecraft:glow_ink_sac", "L": "minecraft:lantern",
            "C": mod("bubble_crystal")}, mod("pearl_fragment")),
    Recipe("bubble_hive", (" A ", "HCH", " A "),
           {"A": mod("amber_essence"), "H": "minecraft:honeycomb", "C": mod("bubble_crystal")},
           mod("amber_essence")),
    Recipe("crystal_soap_orb", ("CRC", "CDC", "PIP"),
           {"C": mod("bubble_crystal"), "R": mod("rainbow_dust"), "D": "minecraft:diamond",
            "P": mod("pearl_fragment"), "I": "minecraft:iron_ingot"}, mod("rainbow_dust")),
)


def recipe_json(recipe: Recipe) -> dict[str, object]:
    """The recipe file."""
    return {
        "type": "minecraft:crafting_shaped",
        "category": recipe.category,
        "pattern": list(recipe.pattern),
        "key": {symbol: {"item": item} for symbol, item in recipe.key.items()},
        "result": {"id": mod(recipe.result), "count": 1},
    }


def advancement_json(recipe: Recipe) -> dict[str, object]:
    """The hidden advancement that unlocks the recipe when the player gets its key material or already has it."""
    recipe_id = mod(recipe.result)
    return {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_material": {
                "trigger": "minecraft:inventory_changed",
                "conditions": {"items": [{"items": recipe.unlock}]},
            },
            "has_the_recipe": {
                "trigger": "minecraft:recipe_unlocked",
                "conditions": {"recipe": recipe_id},
            },
        },
        "requirements": [["has_material", "has_the_recipe"]],
        "rewards": {"recipes": [recipe_id]},
    }


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate the summoner expansion data files.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    data = args.resources / "data" / MOD_ID
    try:
        for recipe in RECIPES:
            recipe.validate()
            write_json(data / "recipe" / f"{recipe.result}.json", recipe_json(recipe))
            write_json(data / "advancement" / "recipes" / "combat" / f"{recipe.result}.json",
                       advancement_json(recipe))
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {2 * len(RECIPES)} files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
