"""Writes the ranger weapons' assets: per weapon a Bedrock model with its layer config, its texture atlas, its
animations, its item model and a Blockbench project; and the models and animations of the ranger's projectiles and
creatures. Run ``python3 -m tools.ranger_weapons.build`` (``--only id ...`` for some of them).

Outputs (under ``src/main/resources/assets/bubblegun/``):

* ``geo/ranger/<id>.geo.json`` and ``.layers.json``, ``textures/item/ranger/<id>.png``,
  ``animations/ranger/<id>.animation.json``, ``models/item/<id>.json``;
* ``geo/ranger/projectile/<name>.geo.json`` (and layers), ``textures/entity/ranger/<name>.png``,
  ``animations/ranger/projectile/<name>.animation.json``;
* every weapon's own shot: ``geo/ranger/projectile/shot/<id>.geo.json`` (and layers),
  ``textures/entity/ranger/shot/<id>.png``, ``animations/ranger/projectile/shot/<id>.animation.json``
  (``animation.ranger.shot.<id>.fly``);
* ``blockbench/ranger/<id>.bbmodel`` and ``blockbench/ranger/projectile/<name>.bbmodel`` at the repository root.
"""

from __future__ import annotations

import argparse
from pathlib import Path

from PIL import Image

from tools.summoner_armor import build as armor_build
from tools.summoner_armor.atlas import layout
from tools.summoner_armor.geometry import Model

from . import animations, display, projectiles, shots
from .kit import Built
from .materials import paint
from .palette import WeaponPalette, palette_for
from .roster import REPO, WEAPONS, Weapon
from .weapons import builder

#: Distance (blocks) beyond which small detail bones are left out.
FINE_DETAIL_LOD = 20.0


def geo_json(model: Model, identifier: str, width: int, height: int) -> dict:
    """The model as a Bedrock geometry file with per-face UVs (the armour's writer, renamed)."""
    data = armor_build.geo_json(model, None, width, height)
    description = data["minecraft:geometry"][0]["description"]
    description["identifier"] = identifier
    description["visible_bounds_width"] = 3
    description["visible_bounds_height"] = 3
    description["visible_bounds_offset"] = [0, 0.5, 0]
    return data


def layer_config(colours: WeaponPalette) -> dict:
    """How a weapon's bones are drawn, by the layer prefixes ``parts.Part`` gives them: plain parts cut-out, then
    pearl, crystal and soap film (iridescent), channels, glowing lamps, eyes and membranes (emissive), liquids and
    phantom bodies (translucent); ``orb_*`` bones are soap-film spheres in the palette's bubble colour and
    ``orb_core_*`` ones energy cores in its energy colour; ``fine_*`` detail drops out with distance."""
    bubble = {"tint": f"#{colours.orb_tint & 0xFFFFFFFF:08X}", "film": colours.film}
    red, green, blue = colours.energy
    core = {"tint": f"#C0{red:02X}{green:02X}{blue:02X}", "film": round(colours.film * 0.8, 1)}
    return {
        "bones": {
            "*": "cutout",
            "pearl_*": "pearl",
            "crystal_*": "iridescent",
            "film_*": "iridescent",
            "channel_*": "channel",
            "glow_*": "emissive",
            "eye_*": "emissive",
            "membrane_*": "emissive",
            "liquid_*": "translucent",
        },
        "lod": {"fine_*": FINE_DETAIL_LOD},
        "spheres": {"orb_*": bubble, "orb_core_*": core},
    }


def bbmodel(model: Model, name: str, width: int, height: int, texture: Path, texture_folder: str) -> dict:
    """The model as a Blockbench project (the armour's writer, renamed and pointed at the weapon's texture)."""
    project = armor_build.bbmodel(model, None, width, height, texture)
    project["name"] = name
    project["model_identifier"] = name
    project["visible_box"] = [3, 3, 0.5]
    project["textures"][0]["relative_path"] = f"{texture_folder}/{texture.name}"
    return project


def write_model(built: Built, name: str, colours: WeaponPalette, assets: Path, blockbench: Path, *,
                geo_folder: str, texture_folder: str, identifier: str) -> tuple[int, int, int]:
    """Lays out, paints and writes one model's geometry, layers, texture and Blockbench project; returns the
    texture's width, height and density."""
    model = built.model
    width, height, density = layout(model)
    pixels = paint(model, colours, width, height)
    texture = assets / "textures" / texture_folder / f"{name}.png"
    texture.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(pixels, "RGBA").save(texture, optimize=True)
    armor_build.write_json(assets / "geo" / geo_folder / f"{name}.geo.json",
                           geo_json(model, identifier, width, height), compact=True)
    armor_build.write_json(assets / "geo" / geo_folder / f"{name}.layers.json", layer_config(colours))
    depth = geo_folder.count("/") + 1
    relative = "../" * (depth + 1) + "src/main/resources/assets/bubblegun/textures/" + texture_folder
    armor_build.write_json(blockbench / geo_folder / f"{name}.bbmodel",
                           bbmodel(model, name, width, height, texture, relative), compact=True)
    return width, height, density


def build_weapon(weapon: Weapon, assets: Path, blockbench: Path) -> str:
    """Writes one weapon's assets; returns a report line."""
    colours = palette_for(weapon.id)
    built = builder(weapon.id)(colours)
    width, height, density = write_model(built, weapon.id, colours, assets, blockbench, geo_folder="ranger",
                                         texture_folder="item/ranger", identifier=f"geometry.ranger.{weapon.id}")
    armor_build.write_json(assets / "animations" / "ranger" / f"{weapon.id}.animation.json",
                           animations.for_weapon(weapon, built), compact=True)
    armor_build.write_json(assets / "models" / "item" / f"{weapon.id}.json",
                           display.item_model(weapon.id, built.model, weapon.category))
    return (f"{weapon.id}: {built.model.cube_count()} cubes, {len(built.model.bones)} bones, "
            f"{width}x{height} at {density} texels a pixel")


def build_projectile(name: str, assets: Path, blockbench: Path) -> str:
    """Writes one projectile's or creature's assets; returns a report line."""
    colours = projectiles.palette_of(name)
    built = projectiles.BUILDERS[name](colours)
    width, height, density = write_model(built, name, colours, assets, blockbench, geo_folder="ranger/projectile",
                                         texture_folder="entity/ranger",
                                         identifier=f"geometry.ranger.projectile.{name}")
    armor_build.write_json(assets / "animations" / "ranger" / "projectile" / f"{name}.animation.json",
                           projectiles.animations_for(name, built), compact=True)
    return (f"projectile/{name}: {built.model.cube_count()} cubes, {len(built.model.bones)} bones, "
            f"{width}x{height} at {density} texels a pixel")


def build_shot(weapon: Weapon, assets: Path, blockbench: Path) -> str:
    """Writes one weapon's own shot (``geo/ranger/projectile/shot/<id>``); returns a report line."""
    colours = palette_for(weapon.id)
    built = shots.BUILDERS[weapon.id](colours)
    width, height, density = write_model(built, weapon.id, colours, assets, blockbench,
                                         geo_folder="ranger/projectile/shot", texture_folder="entity/ranger/shot",
                                         identifier=f"geometry.ranger.shot.{weapon.id}")
    armor_build.write_json(assets / "animations" / "ranger" / "projectile" / "shot" / f"{weapon.id}.animation.json",
                           shots.animations_for(weapon.id, built), compact=True)
    return (f"shot/{weapon.id}: {built.model.cube_count()} cubes, {len(built.model.bones)} bones, "
            f"{width}x{height} at {density} texels a pixel")


def build(resources: Path, blockbench: Path, only: set[str] | None = None) -> list[str]:
    """Writes every weapon's and projectile's assets (or only those named); returns a line per model.

    :raises ValueError: if ``only`` names something that is neither a weapon nor a projectile
    """
    assets = resources / "assets" / "bubblegun"
    known = {weapon.id for weapon in WEAPONS} | set(projectiles.BUILDERS)
    if only and not only <= known:
        raise ValueError(f"unknown models: {sorted(only - known)}")
    report = []
    for weapon in WEAPONS:
        if not only or weapon.id in only:
            report.append(build_weapon(weapon, assets, blockbench))
            report.append(build_shot(weapon, assets, blockbench))
    for name in projectiles.BUILDERS:
        if not only or name in only:
            report.append(build_projectile(name, assets, blockbench))
    return report


def main() -> None:
    """Command line entry point."""
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--resources", type=Path, default=REPO / "src" / "main" / "resources")
    parser.add_argument("--blockbench", type=Path, default=REPO / "blockbench")
    parser.add_argument("--only", nargs="*", help="weapon or projectile ids to build (default: all)")
    args = parser.parse_args()
    for line in build(args.resources, args.blockbench, set(args.only) if args.only else None):
        print(line)


if __name__ == "__main__":
    main()
