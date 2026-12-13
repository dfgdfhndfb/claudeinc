"""Writes the warrior armour's assets from ``pieces.py``: per set and piece a Bedrock model, its layer config and
its texture, plus the sets' animations and Blockbench projects. Run ``python3 -m tools.warrior_armor.build``."""

from __future__ import annotations

import argparse
import base64
import json
import uuid
from pathlib import Path

from PIL import Image

from . import animations, effects, pieces
from tools.summoner_armor.atlas import layout, paint
from tools.summoner_armor.geometry import FACES, Model
from .palette import TIERS, Tier

REPO = Path(__file__).resolve().parents[2]
PIECES = (("helmet", pieces.helmet), ("chestplate", pieces.chestplate), ("leggings", pieces.leggings),
          ("boots", pieces.boots))


def geo_json(model: Model, tier: Tier, width: int, height: int) -> dict:
    """The model as a Bedrock geometry file with per-face UVs."""
    bones = []
    for bone in model.bones:
        entry: dict = {"name": bone.name, "pivot": [round(v, 4) for v in bone.pivot]}
        if bone.parent is not None:
            entry["parent"] = bone.parent
        if bone.rotation != (0.0, 0.0, 0.0):
            entry["rotation"] = [round(v, 3) for v in bone.rotation]
        cubes = []
        for cube in bone.cubes:
            data: dict = {"origin": list(cube.origin), "size": list(cube.size)}
            if cube.inflate:
                data["inflate"] = cube.inflate
            if cube.rotation is not None:
                data["pivot"] = list(cube.pivot)
                data["rotation"] = [round(v, 3) for v in cube.rotation]
            data["uv"] = {face: {"uv": [u, v], "uv_size": [w, h]} for face, (u, v, w, h) in cube.uv.items()}
            cubes.append(data)
        if cubes:
            entry["cubes"] = cubes
        bones.append(entry)
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": f"geometry.warrior_{model.name}",
                "texture_width": width,
                "texture_height": height,
                "visible_bounds_width": 4,
                "visible_bounds_height": 4,
                "visible_bounds_offset": [0, 1.5, 0],
            },
            "bones": bones,
        }],
    }


def layer_config(tier: Tier, piece: str) -> dict:
    """How the set's bones are drawn: channels, crystals, angle-shifting plates, soap films, glowing eyes and
    membranes; which bones are energy orbs (drawn as spheres in the set's orb colour); detail that drops away
    with distance. Only the helmet has the ``bubble`` (its brow orb)."""
    orb_style = {"tint": f"#{tier.orb_tint & 0xFFFFFFFF:08X}", "film": tier.film}
    return {
        "bones": {
            "channel_*": "channel",
            "tendril_*": "channel",
            "crystal_*": "iridescent",
            "pearl_*": "pearl",
            "film_*": "iridescent",
            "barrier_*": "iridescent",
            "glow_*": "emissive",
            "eye_*": "emissive",
            "membrane_*": "emissive",
            "inclusion_*": "emissive" if tier.glowing_inclusions else "iridescent",
        },
        "lod": {"inclusion_*": 24, "channel_arc_*": 32, "orb_core_*": 32, "orb_wing_*": 48, "pearl_*": 32,
                "claw_*": 24, "crystal_orbit_*": 48},
        "spheres": {"orb_*": orb_style, **({"bubble": orb_style} if piece == "helmet" else {})},
    }


def bbmodel(model: Model, tier: Tier, width: int, height: int, texture: Path) -> dict:
    """The model as a Blockbench project (Bedrock format, per-face UVs, texture embedded). Blockbench keeps x
    mirrored against the file and turns x and y the other way."""
    namespace = uuid.uuid5(uuid.NAMESPACE_URL, f"bubblegun:warrior/{model.name}")
    elements = []
    cube_ids: dict[str, list[str]] = {}
    for bone in model.bones:
        ids = []
        for index, cube in enumerate(bone.cubes):
            cube_id = str(uuid.uuid5(namespace, f"{bone.name}/{index}"))
            ox, oy, oz = cube.origin
            sx, sy, sz = cube.size
            pivot = cube.pivot if cube.pivot is not None else bone.pivot
            rotation = cube.rotation or (0.0, 0.0, 0.0)
            faces = {}
            for face in FACES:
                if face in cube.uv:
                    u, v, w, h = cube.uv[face]
                    faces[face] = {"uv": [u, v, u + w, v + h], "texture": 0}
                else:
                    faces[face] = {"uv": [0, 0, 0, 0], "texture": None}
            elements.append({
                "name": f"{bone.name}_{index}", "box_uv": False, "rescale": False, "locked": False,
                "from": [-(ox + sx), oy, oz], "to": [-ox, oy + sy, oz + sz], "autouv": 0, "color": index % 8,
                "inflate": cube.inflate, "origin": [-pivot[0], pivot[1], pivot[2]],
                "rotation": [-rotation[0], -rotation[1], rotation[2]], "faces": faces, "type": "cube",
                "uuid": cube_id,
            })
            ids.append(cube_id)
        cube_ids[bone.name] = ids

    def group(name: str) -> dict:
        bone = model.get(name)
        children: list = list(cube_ids[name])
        children += [group(child.name) for child in model.bones if child.parent == name]
        return {"name": name, "origin": [-bone.pivot[0], bone.pivot[1], bone.pivot[2]],
                "rotation": [-bone.rotation[0], -bone.rotation[1], bone.rotation[2]], "color": 0,
                "uuid": str(uuid.uuid5(namespace, f"group/{name}")), "export": True, "isOpen": False,
                "locked": False, "visibility": True, "autouv": 0, "children": children}

    source = "data:image/png;base64," + base64.b64encode(texture.read_bytes()).decode("ascii")
    return {
        "meta": {"format_version": "4.10", "model_format": "bedrock", "box_uv": False},
        "name": f"warrior_{model.name}", "model_identifier": f"warrior_{model.name}",
        "visible_box": [4, 4, 1.5], "variable_placeholders": "", "variable_placeholder_buttons": [],
        "timeline_setups": [], "unhandled_root_fields": {},
        "resolution": {"width": width, "height": height},
        "elements": elements,
        "outliner": [group(bone.name) for bone in model.bones if bone.parent is None],
        "textures": [{
            "path": "", "name": texture.name, "folder": "", "namespace": "", "id": "0", "particle": False,
            "render_mode": "default", "render_sides": "auto", "frame_time": 1, "frame_order_type": "loop",
            "frame_order": "", "frame_interpolate": False, "visible": True, "internal": True, "saved": False,
            "uuid": str(uuid.uuid5(namespace, "texture")),
            "relative_path": f"../../src/main/resources/assets/bubblegun/textures/models/armor/warrior/"
                             f"{texture.name}",
            "source": source,
        }],
    }


def write_json(path: Path, value: dict, compact: bool = False) -> None:
    """Writes JSON (indented unless ``compact``) with a final newline."""
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(value, separators=(",", ":")) if compact else json.dumps(value, indent=2)
    path.write_text(text + "\n", encoding="utf-8")


def build(resources: Path, blockbench: Path, only: set[str] | None = None) -> list[str]:
    """Writes every set's assets; returns a line per model (cubes, texture size)."""
    assets = resources / "assets" / "bubblegun"
    report = []
    for tier in TIERS:
        if only and tier.id not in only:
            continue
        models = []
        for piece, builder in PIECES:
            model = builder(tier)
            width, height, density = layout(model)
            pixels = paint(model, tier, width, height)
            texture = assets / "textures" / "models" / "armor" / "warrior" / f"{tier.id}_{piece}.png"
            texture.parent.mkdir(parents=True, exist_ok=True)
            Image.fromarray(pixels, "RGBA").save(texture, optimize=True)
            write_json(assets / "geo" / "warrior" / f"{tier.id}_{piece}.geo.json",
                       geo_json(model, tier, width, height), compact=True)
            write_json(assets / "geo" / "warrior" / f"{tier.id}_{piece}.layers.json", layer_config(tier, piece))
            write_json(blockbench / "warrior" / f"{tier.id}_{piece}.bbmodel",
                       bbmodel(model, tier, width, height, texture), compact=True)
            models.append(model)
            report.append(f"{tier.id}_{piece}: {model.cube_count()} cubes, {len(model.bones)} bones, "
                          f"{width}x{height} at {density} texels a pixel")
        write_json(assets / "animations" / "warrior" / f"{tier.id}.animation.json",
                   animations.for_tier(tier, models), compact=True)
    if not only:
        for name, effect in effects.all_effects(TIERS).items():
            write_json(assets / "fx" / "warrior" / f"{name}.json", effect)
    return report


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
