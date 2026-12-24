#!/usr/bin/env python3
"""Resources of the soapy blocks and the soap solution fluid (Java: ``block/SoapyBlocks``, ``fluid/ModFluids``).

Soapy blocks are drawn as the vanilla block with a translucent soap film over it: the model
``bubblegun:block/soapy_block`` holds two cubes, the vanilla texture and, a hair larger so that it is sorted in
front and never fights it, the film (``bubblegun:block/soapy_overlay_<material>`` on the sides and bottom,
``..._top`` on top; drawn by ``tools/soapy_art.py``). The fluid needs only a particle texture in its block model;
the fluid renderer draws it from ``soap_solution_still`` / ``_flow`` / ``_overlay``.

Writes blockstates, block and item models, loot tables, the mining tags, the ultimates' terrain tag (so that they
may turn soapy blocks too), ``minecraft:water`` for the fluid (it swims, puts out fire and the like as water), and
merges the names into the language files (other keys untouched).

Usage:
    python3 tools/generate_soap_blocks.py [--resources DIR] [--check]
"""

from __future__ import annotations

import argparse
import json
import sys
from dataclasses import dataclass
from pathlib import Path

MOD_ID = "bubblegun"
DEFAULT_RESOURCES = Path("src/main/resources")
TEMPLATE = "soapy_block"
#: How far the film's cube sticks out past the block, in model pixels (1/16 block).
FILM_INFLATE = 0.04


@dataclass(frozen=True)
class Material:
    """A soapy block's material: the vanilla textures under the film, its tool and its names."""

    name: str
    side: str
    top: str
    bottom: str
    rock: bool
    english: str
    russian: str

    @property
    def block_id(self) -> str:
        """The block's id, ``soapy_<name>``."""
        return f"soapy_{self.name}"


MATERIALS: tuple[Material, ...] = (
    Material("dirt", "dirt", "dirt", "dirt", False, "Soapy Dirt", "Мыльная земля"),
    Material("sand", "sand", "sand", "sand", False, "Soapy Sand", "Мыльный песок"),
    Material("red_sand", "red_sand", "red_sand", "red_sand", False, "Soapy Red Sand", "Мыльный красный песок"),
    Material("gravel", "gravel", "gravel", "gravel", False, "Soapy Gravel", "Мыльный гравий"),
    Material("clay", "clay", "clay", "clay", False, "Soapy Clay", "Мыльная глина"),
    Material("stone", "stone", "stone", "stone", True, "Soapy Stone", "Мыльный камень"),
    Material("cobblestone", "cobblestone", "cobblestone", "cobblestone", True, "Soapy Cobblestone",
             "Мыльный булыжник"),
    Material("deepslate", "deepslate", "deepslate_top", "deepslate_top", True, "Soapy Deepslate",
             "Мыльный глубинный сланец"),
    Material("sandstone", "sandstone", "sandstone_top", "sandstone_bottom", True, "Soapy Sandstone",
             "Мыльный песчаник"),
)

FLUID = "soap_solution"
FLUID_NAMES = {
    "en_us": {
        f"block.{MOD_ID}.{FLUID}": "Soap Solution",
        f"item.{MOD_ID}.{FLUID}_bucket": "Soap Solution Bucket",
        f"tooltip.{MOD_ID}.soap_blob.dissolve": "Use on still water to dissolve it into soap solution",
    },
    "ru_ru": {
        f"block.{MOD_ID}.{FLUID}": "Мыльный раствор",
        f"item.{MOD_ID}.{FLUID}_bucket": "Ведро мыльного раствора",
        f"tooltip.{MOD_ID}.soap_blob.dissolve": "Используй на стоячей воде, чтобы растворить в ней мыло",
    },
}

FACES = ("north", "east", "south", "west", "up", "down")


def template() -> dict:
    """The two-cube model every soapy block uses: the vanilla block and the soap film over it."""
    def cube(low: float, high: float, side: str, top: str, bottom: str | None) -> dict:
        faces = {}
        for face in FACES:
            texture = top if face == "up" else bottom if face == "down" else side
            if texture is None:
                continue
            faces[face] = {"uv": [0, 0, 16, 16], "texture": texture, "cullface": face}
        return {"from": [low, low, low], "to": [high, high, high], "faces": faces}

    return {
        "parent": "minecraft:block/block",
        "textures": {"particle": "#side"},
        "elements": [
            cube(0, 16, "#side", "#top", "#bottom"),
            # No film underneath: the side film's drip strip would show along one edge of the bottom face.
            cube(-FILM_INFLATE, 16 + FILM_INFLATE, "#film", "#film_top", None),
        ],
    }


def block_model(material: Material) -> dict:
    """A soapy block's model: the template with its vanilla textures and its film."""
    return {
        "parent": f"{MOD_ID}:block/{TEMPLATE}",
        "textures": {
            "side": f"minecraft:block/{material.side}",
            "top": f"minecraft:block/{material.top}",
            "bottom": f"minecraft:block/{material.bottom}",
            "film": f"{MOD_ID}:block/soapy_overlay_{material.name}",
            "film_top": f"{MOD_ID}:block/soapy_overlay_{material.name}_top",
        },
    }


def loot_table(block_id: str) -> dict:
    """Drops the block itself unless an explosion destroyed it."""
    return {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1,
            "bonus_rolls": 0,
            "entries": [{"type": "minecraft:item", "name": f"{MOD_ID}:{block_id}"}],
            "conditions": [{"condition": "minecraft:survives_explosion"}],
        }],
        "random_sequence": f"{MOD_ID}:blocks/{block_id}",
    }


def files() -> dict[str, dict]:
    """Every whole file this script owns, by path relative to the resources folder."""
    assets = f"assets/{MOD_ID}"
    data = f"data/{MOD_ID}"
    out: dict[str, dict] = {f"{assets}/models/block/{TEMPLATE}.json": template()}
    for material in MATERIALS:
        block_id = material.block_id
        out[f"{assets}/blockstates/{block_id}.json"] = {"variants": {"": {"model": f"{MOD_ID}:block/{block_id}"}}}
        out[f"{assets}/models/block/{block_id}.json"] = block_model(material)
        out[f"{assets}/models/item/{block_id}.json"] = {"parent": f"{MOD_ID}:block/{block_id}"}
        out[f"{data}/loot_table/blocks/{block_id}.json"] = loot_table(block_id)
    out[f"{assets}/blockstates/{FLUID}.json"] = {"variants": {"": {"model": f"{MOD_ID}:block/{FLUID}"}}}
    out[f"{assets}/models/block/{FLUID}.json"] = {"textures": {"particle": f"{MOD_ID}:block/{FLUID}_still"}}
    out[f"{assets}/models/item/{FLUID}_bucket.json"] = {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": f"{MOD_ID}:item/{FLUID}_bucket"},
    }
    out["data/minecraft/tags/fluid/water.json"] = {
        "replace": False,
        "values": [f"{MOD_ID}:{FLUID}", f"{MOD_ID}:flowing_{FLUID}"],
    }
    return out


def tag_additions() -> dict[str, list[str]]:
    """Values this script adds to tags that hold other entries too (the rest is kept)."""
    rock = [f"{MOD_ID}:{m.block_id}" for m in MATERIALS if m.rock]
    loose = [f"{MOD_ID}:{m.block_id}" for m in MATERIALS if not m.rock]
    return {
        "data/minecraft/tags/block/mineable/pickaxe.json": rock,
        "data/minecraft/tags/block/mineable/shovel.json": loose,
        f"data/{MOD_ID}/tags/block/ultimate_terrain.json": rock + loose,
    }


def translations() -> dict[str, dict[str, str]]:
    """The names, by language file."""
    out = {language: dict(names) for language, names in FLUID_NAMES.items()}
    for material in MATERIALS:
        out["en_us"][f"block.{MOD_ID}.{material.block_id}"] = material.english
        out["ru_ru"][f"block.{MOD_ID}.{material.block_id}"] = material.russian
    return out


def dump(value: dict) -> str:
    """JSON as the mod's resources are written: two-space indents, UTF-8 text, a final newline."""
    return json.dumps(value, indent=2, ensure_ascii=False) + "\n"


def load(path: Path) -> dict:
    """Reads a JSON file, failing with the file's name if it is broken."""
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as error:
        raise SystemExit(f"cannot read {path}: {error}") from error


def planned(resources: Path) -> dict[Path, str]:
    """Every file's wanted contents, merged files included."""
    out = {resources / path: dump(value) for path, value in files().items()}
    for path, values in tag_additions().items():
        target = resources / path
        tag = load(target) if target.exists() else {"replace": False, "values": []}
        tag["values"] = tag.get("values", []) + [value for value in values if value not in tag.get("values", [])]
        out[target] = dump(tag)
    for language, names in translations().items():
        target = resources / f"assets/{MOD_ID}/lang/{language}.json"
        lang = load(target)
        lang.update(names)
        out[target] = dump(lang)
    return out


def main() -> int:
    """Writes the resources, or with ``--check`` reports any that are out of date."""
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES)
    parser.add_argument("--check", action="store_true", help="only check that the files are up to date")
    args = parser.parse_args()
    stale = []
    for path, text in planned(args.resources).items():
        current = path.read_text(encoding="utf-8") if path.exists() else None
        if current == text:
            continue
        stale.append(path)
        if not args.check:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
    if args.check and stale:
        for path in stale:
            print(f"out of date: {path}")
        return 1
    print(f"{'checked' if args.check else 'wrote'} soap block resources ({len(stale)} changed)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
