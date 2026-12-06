#!/usr/bin/env python3
"""Generate the Bedrock-format models of the Bubble Gun model system and their Blockbench sources.

Each model is described once here (bones, cubes in the file's space: y up, the ground at 0, pixels) and written as

* ``assets/bubblegun/geo/<name>.geo.json``: the model the game loads (Bedrock Model, format 1.12.0);
* ``assets/bubblegun/geo/<name>.layers.json``: which bones are drawn translucent or glowing;
* ``assets/bubblegun/animations/<name>.animation.json``: its animations;
* ``blockbench/<name>.bbmodel``: the same model as a Blockbench project (texture embedded), to open and edit.

Editing in Blockbench and exporting "Bedrock Model" / "Animations" over the files above works as well: the game
reads whatever is there. Re-running this script overwrites them with the definitions below.

Usage: tools/generate_geo_models.py [resources root] (default: src/main/resources)
"""
from __future__ import annotations

import base64
import json
import sys
import uuid
from dataclasses import dataclass, field
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent


@dataclass(frozen=True)
class Cube:
    """A box: its lowest corner and size in the file's space, and the top-left of its box UV."""

    origin: tuple[float, float, float]
    size: tuple[float, float, float]
    uv: tuple[int, int]


@dataclass(frozen=True)
class Bone:
    """A bone: name, parent, pivot (file space) and cubes."""

    name: str
    parent: str | None
    pivot: tuple[float, float, float]
    cubes: tuple[Cube, ...] = field(default_factory=tuple)


@dataclass(frozen=True)
class Model:
    """A model with its texture size, the texture shown in its Blockbench project and its layers."""

    name: str
    texture_width: int
    texture_height: int
    texture: str
    bones: tuple[Bone, ...]
    layers: dict[str, str]
    animations: dict


# The summoner helmet's bubble hat. The head bone hangs on the wearer's head (its pivot is the game's head pivot,
# 24 pixels up); the top of the head is 8 pixels higher, where the band sits and the bubble rests. The boxes are
# those of the old ModelPart hat (HatMotion.SPEC), so the textures painted for it fit unchanged.
BUBBLE_HAT = Model(
    name="bubble_hat",
    texture_width=128,
    texture_height=64,
    texture="textures/models/armor/bubble_king_bubble_hat.png",
    bones=(
        Bone("head", None, (0, 24, 0)),
        Bone("band", "head", (0, 32, 0), (Cube((-4.5, 31, -4.5), (9, 2, 9), (0, 0)),)),
        Bone("bubble", "head", (0, 32, 0), (
            Cube((-5, 33, -5), (10, 10, 10), (0, 11)),
            Cube((-6, 34, -4), (12, 8, 8), (0, 31)),
            Cube((-4, 34, -6), (8, 8, 12), (40, 11)),
            Cube((-4, 43, -4), (8, 1, 8), (40, 0)),
        )),
        Bone("crown", "bubble", (0, 32, 0), (
            Cube((-3, 43.5, -3), (6, 2, 6), (80, 0)),
            Cube((-3, 45, -0.5), (1, 2, 1), (80, 8)),
            Cube((2, 45, -0.5), (1, 2, 1), (80, 8)),
            Cube((-0.5, 45.5, -3), (1, 2, 1), (80, 8)),
            Cube((-0.5, 45.5, 2), (1, 2, 1), (80, 8)),
        )),
    ),
    # The bubble is see-through film (sorted, drawn after the solid parts); its crown is gold.
    layers={"bubble": "translucent", "crown": "cutout"},
    animations={
        # A slow breath at rest: a little taller and narrower, and back; and a gentle sway.
        "animation.bubble_hat.idle": {
            "loop": True,
            "animation_length": 2.4,
            "bones": {
                "bubble": {
                    "scale": {
                        "0.0": {"post": [1, 1, 1], "lerp_mode": "catmullrom"},
                        "1.08": {"post": [0.9875, 1.025, 0.9875], "lerp_mode": "catmullrom"},
                        "2.4": {"post": [1, 1, 1], "lerp_mode": "catmullrom"},
                    },
                    "rotation": {
                        "0.0": {"post": [0, 0, 0], "lerp_mode": "catmullrom"},
                        "0.6": {"post": [1.2, 0, 1.6], "lerp_mode": "catmullrom"},
                        "1.8": {"post": [-1.2, 0, -1.6], "lerp_mode": "catmullrom"},
                        "2.4": {"post": [0, 0, 0], "lerp_mode": "catmullrom"},
                    },
                },
            },
        },
        # Added on top while walking, stronger the faster: the bubble bobs with the steps.
        "animation.bubble_hat.walk": {
            "loop": True,
            "animation_length": 0.6,
            "bones": {
                "bubble": {
                    "position": {
                        "0.0": {"post": [0, 0, 0], "lerp_mode": "catmullrom"},
                        "0.15": {"post": [0, 0.4, 0], "lerp_mode": "catmullrom"},
                        "0.3": {"post": [0, 0, 0], "lerp_mode": "catmullrom"},
                        "0.45": {"post": [0, 0.4, 0], "lerp_mode": "catmullrom"},
                        "0.6": {"post": [0, 0, 0], "lerp_mode": "catmullrom"},
                    },
                    "rotation": {
                        "0.0": {"post": [0, 0, 3], "lerp_mode": "catmullrom"},
                        "0.3": {"post": [0, 0, -3], "lerp_mode": "catmullrom"},
                        "0.6": {"post": [0, 0, 3], "lerp_mode": "catmullrom"},
                    },
                },
            },
        },
        # Added on top for a summoner with minions out, stronger the more: the bubble shimmers, swelling a little.
        "animation.bubble_hat.minions": {
            "loop": True,
            "animation_length": 1.2,
            "bones": {
                "bubble": {
                    "scale": {
                        "0.0": {"post": [1, 1, 1], "lerp_mode": "catmullrom"},
                        "0.6": {"post": [1.04, 1.04, 1.04], "lerp_mode": "catmullrom"},
                        "1.2": {"post": [1, 1, 1], "lerp_mode": "catmullrom"},
                    },
                },
            },
        },
    },
)

MODELS = (BUBBLE_HAT,)


def geo_json(model: Model) -> dict:
    """The model as a Bedrock Model file."""
    bones = []
    for bone in model.bones:
        entry: dict = {"name": bone.name, "pivot": list(bone.pivot)}
        if bone.parent:
            entry["parent"] = bone.parent
        if bone.cubes:
            entry["cubes"] = [{"origin": list(c.origin), "size": list(c.size), "uv": list(c.uv)}
                              for c in bone.cubes]
        bones.append(entry)
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": f"geometry.{model.name}",
                "texture_width": model.texture_width,
                "texture_height": model.texture_height,
                "visible_bounds_width": 2,
                "visible_bounds_height": 3,
                "visible_bounds_offset": [0, 1.5, 0],
            },
            "bones": bones,
        }],
    }


def box_faces(cube: Cube) -> dict[str, list[float]]:
    """Blockbench's box UV of a cube, face by face ([u1, v1, u2, v2], its own face names)."""
    u, v = cube.uv
    sx, sy, sz = cube.size
    return {
        "north": [u + sz, v + sz, u + sz + sx, v + sz + sy],
        "east": [u, v + sz, u + sz, v + sz + sy],
        "south": [u + sz + sx + sz, v + sz, u + sz + sx + sz + sx, v + sz + sy],
        "west": [u + sz + sx, v + sz, u + sz + sx + sz, v + sz + sy],
        "up": [u + sz + sx, v + sz, u + sz, v],
        "down": [u + sz + sx + sx, v, u + sz + sx, v + sz],
    }


def bbmodel(model: Model, resources: Path) -> dict:
    """The model as a Blockbench project (Bedrock format, box UV). Blockbench keeps x mirrored against the file."""
    namespace = uuid.uuid5(uuid.NAMESPACE_URL, f"bubblegun:{model.name}")
    elements = []
    cube_ids: dict[str, list[str]] = {}
    for bone in model.bones:
        ids = []
        for index, cube in enumerate(bone.cubes):
            cube_id = str(uuid.uuid5(namespace, f"{bone.name}/{index}"))
            ox, oy, oz = cube.origin
            sx, sy, sz = cube.size
            elements.append({
                "name": f"{bone.name}_{index}",
                "box_uv": True,
                "rescale": False,
                "locked": False,
                "from": [-(ox + sx), oy, oz],
                "to": [-ox, oy + sy, oz + sz],
                "autouv": 0,
                "color": index % 8,
                "origin": [-bone.pivot[0], bone.pivot[1], bone.pivot[2]],
                "uv_offset": list(cube.uv),
                "faces": {name: {"uv": uv, "texture": 0} for name, uv in box_faces(cube).items()},
                "type": "cube",
                "uuid": cube_id,
            })
            ids.append(cube_id)
        cube_ids[bone.name] = ids

    def group(bone: Bone) -> dict:
        children: list = list(cube_ids[bone.name])
        children += [group(child) for child in model.bones if child.parent == bone.name]
        return {
            "name": bone.name,
            "origin": [-bone.pivot[0], bone.pivot[1], bone.pivot[2]],
            "color": 0,
            "uuid": str(uuid.uuid5(namespace, f"group/{bone.name}")),
            "export": True,
            "isOpen": True,
            "locked": False,
            "visibility": True,
            "autouv": 0,
            "children": children,
        }

    texture_file = resources / "assets" / "bubblegun" / model.texture
    source = "data:image/png;base64," + base64.b64encode(texture_file.read_bytes()).decode("ascii")
    return {
        "meta": {"format_version": "4.10", "model_format": "bedrock", "box_uv": True},
        "name": model.name,
        "model_identifier": model.name,
        "visible_box": [2, 3, 1.5],
        "variable_placeholders": "",
        "variable_placeholder_buttons": [],
        "timeline_setups": [],
        "unhandled_root_fields": {},
        "resolution": {"width": model.texture_width, "height": model.texture_height},
        "elements": elements,
        "outliner": [group(bone) for bone in model.bones if bone.parent is None],
        "textures": [{
            "path": "",
            "name": texture_file.name,
            "folder": "",
            "namespace": "",
            "id": "0",
            "particle": False,
            "render_mode": "default",
            "render_sides": "auto",
            "frame_time": 1,
            "frame_order_type": "loop",
            "frame_order": "",
            "frame_interpolate": False,
            "visible": True,
            "internal": True,
            "saved": False,
            "uuid": str(uuid.uuid5(namespace, "texture")),
            "relative_path": f"../src/main/resources/assets/bubblegun/{model.texture}",
            "source": source,
        }],
    }


def write_json(path: Path, value: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + "\n", encoding="utf-8")


def main() -> None:
    resources = Path(sys.argv[1]) if len(sys.argv) > 1 else REPO / "src" / "main" / "resources"
    assets = resources / "assets" / "bubblegun"
    for model in MODELS:
        write_json(assets / "geo" / f"{model.name}.geo.json", geo_json(model))
        write_json(assets / "geo" / f"{model.name}.layers.json", {"bones": model.layers})
        write_json(assets / "animations" / f"{model.name}.animation.json",
                   {"format_version": "1.8.0", "animations": model.animations})
        write_json(REPO / "blockbench" / f"{model.name}.bbmodel", bbmodel(model, resources))
        print(f"wrote {model.name}")


if __name__ == "__main__":
    main()
