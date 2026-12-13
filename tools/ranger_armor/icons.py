"""Item icons of the ranger armour, rendered from the pieces' own models with the mod's own shaders (the summoner
armour's icon pipeline: ``ArmorDump`` with the arms and legs held apart, the WebGL harness, a downsample to 32 by
32 with a dark outline). From the third set on (rank 2) icons shimmer: eight frames of their light moving, played
by the game as an animated texture (``.png.mcmeta``).

Writes ``textures/item/ranger/armor/<set>_<piece>.png``. Needs a JDK, Node with Playwright and Gson; run after
``build``::

    python3 -m tools.ranger_armor.icons [--gson PATH]
"""

from __future__ import annotations

import argparse
import base64
import io
import json
import os
import tempfile
from pathlib import Path

from PIL import Image

from tools.summoner_armor import icons as armour_icons

from .palette import SETS
from .pieces import PIECES

REPO = Path(__file__).resolve().parents[2]
RESOURCES = REPO / "src/main/resources"
ICONS = RESOURCES / "assets/bubblegun/textures/item/ranger/armor"
SHIMMER_RANK = 2
#: Floating parts round the chest spread so far the piece itself would shrink: left out of its icon.
HIDDEN = {"chestplate": "ring_,float_"}


def render_icons(gson: str) -> list[str]:
    """Renders every piece's icon; returns a line per icon."""
    report = []
    ICONS.mkdir(parents=True, exist_ok=True)
    node_path = armour_icons._run(["npm", "root", "-g"]).strip()
    with tempfile.TemporaryDirectory() as temporary:
        work = Path(temporary)
        classes = armour_icons._compile(work, gson)
        for armour in SETS:
            for piece, _ in PIECES:
                name = f"{armour.id}_{piece}"
                data_path = work / f"{name}.json"
                armour_icons._run(["java", "-Dpose=spread", f"-Dhide={HIDDEN.get(piece, '')}", "-cp",
                                   f"{classes}{os.pathsep}{gson}", "ArmorDump", str(RESOURCES), str(data_path), "0",
                                   "-", f"ranger_armor/{name}"])
                data = json.loads(data_path.read_text())
                centre, size = armour_icons._bounds(data)
                direction = armour_icons.VIEW_DIRECTIONS[piece]
                distance = size * 3.4
                eye = [centre[axis] + distance * direction[axis] for axis in range(3)]
                frames = armour_icons.FRAMES if armour.rank >= SHIMMER_RANK else 1
                config = {
                    "width": armour_icons.RENDER, "height": armour_icons.RENDER, "icon": True, "dark": 1, "bloom": 0,
                    "textures": {f"ranger_armor/{name}": str(RESOURCES / "assets/bubblegun/textures/models/armor"
                                                                          / "ranger" / f"{name}.png")},
                    "dataPath": str(data_path), "mannequin": {"f": [], "i": [], "count": 0}, "showMannequin": False,
                    "views": [{"eye": eye, "center": centre, "fov": 20, "time": 0.6 + frame * 0.45}
                              for frame in range(frames)],
                }
                config_path = work / "config.json"
                config_path.write_text(json.dumps(config))
                out = work / "out"
                armour_icons._run(["node", str(REPO / "tools/summoner_armor/preview/render.js"),
                                   str(RESOURCES / "assets/bubblegun/shaders/core"), str(config_path), str(out)],
                                  env={**os.environ, "NODE_PATH": node_path})
                tiles = [Image.open(io.BytesIO(base64.b64decode(url.split(",")[1]))).convert("RGBA")
                         for url in json.loads(Path(str(out) + ".json").read_text())]
                icons = [armour_icons._icon(tile) for tile in tiles]
                strip = Image.new("RGBA", (armour_icons.ICON, armour_icons.ICON * len(icons)))
                for index, icon in enumerate(icons):
                    strip.paste(icon, (0, index * armour_icons.ICON))
                target = ICONS / f"{name}.png"
                strip.save(target)
                meta = target.with_name(target.name + ".mcmeta")
                if len(icons) > 1:
                    meta.write_text(json.dumps({"animation": {"frametime": 4, "interpolate": True}}, indent=2) + "\n")
                elif meta.exists():
                    meta.unlink()
                report.append(f"{target.name}: {len(icons)} frame(s)")
    return report


def main() -> None:
    """Command line entry point."""
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--gson", default=os.environ.get("GSON_JAR", "/opt/gradle-8.14.3/lib/gson-2.10.jar"),
                        help="path of a Gson jar")
    args = parser.parse_args()
    for line in render_icons(args.gson):
        print(line)


if __name__ == "__main__":
    main()
