"""Previews of the ranger sets on a standing player, drawn with the mod's own parsers and shaders: the summoner
armour's ``ArmorDump`` bakes the four pieces onto the player's parts (with an animation posed, if asked) and its
WebGL harness draws them over a plain mannequin. Needs a JDK, Node with Playwright and Gson.

    python3 -m tools.ranger_armor.preview [--only set ...] [--pose aim@1.0] [--out DIR] [--sheet]

Writes ``<out>/<set>.png`` (front three-quarters, back three-quarters, the left side) and with ``--sheet`` the
contact sheet ``docs/ranger/previews/armor.png``.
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

from tools.ranger_weapons.preview.preview import labelled, sheet
from tools.summoner_armor import icons as armour_icons

from .palette import SETS
from .pieces import PIECES

REPO = Path(__file__).resolve().parents[2]
RESOURCES = REPO / "src/main/resources"
HARNESS = REPO / "tools/summoner_armor/preview"
SHADERS = RESOURCES / "assets/bubblegun/shaders/core"
DEFAULT_GSON = os.environ.get("GSON_JAR", "/opt/gradle-8.14.3/lib/gson-2.10.jar")
TILE = (420, 560)
#: Where the camera stands (world space of ArmorDump: the player faces -z, ground at 0).
VIEWS = {
    "front": {"eye": [-1.9, 1.75, -4.3], "center": [0.0, 1.15, 0.0], "fov": 34},
    "back": {"eye": [2.1, 1.8, 4.2], "center": [0.0, 1.15, 0.0], "fov": 34},
    "side": {"eye": [4.6, 1.5, -0.8], "center": [0.0, 1.15, 0.0], "fov": 34},
}


def mannequin() -> dict:
    """The player's boxes as untextured quads (head, body, arms, legs) in ArmorDump's world space."""
    boxes = [((-4, 24, -4), (8, 8, 8), 0), ((-4, 12, -2), (8, 12, 4), 1), ((-8, 12, -2), (4, 12, 4), 1),
             ((4, 12, -2), (4, 12, 4), 1), ((-3.9, 0, -2), (4, 12, 4), 2), ((-0.1, 0, -2), (4, 12, 4), 2)]
    floats: list[float] = []
    ints: list[int] = []
    count = 0
    for (ox, oy, oz), (sx, sy, sz), colour in boxes:
        u = (colour + 0.5) / 4.0
        x0, y0, z0 = -(ox + sx) / 16, oy / 16, oz / 16
        x1, y1, z1 = -ox / 16, (oy + sy) / 16, (oz + sz) / 16
        faces = [((x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (0, 0, -1)),
                 ((x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1), (0, 0, 1)),
                 ((x0, y0, z0), (x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (-1, 0, 0)),
                 ((x1, y0, z0), (x1, y1, z0), (x1, y1, z1), (x1, y0, z1), (1, 0, 0)),
                 ((x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1), (0, 1, 0)),
                 ((x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1), (0, -1, 0))]
        for a, b, c, d, normal in faces:
            for point in (a, b, c, a, c, d):
                floats += [*point, 1, 1, 1, 1, u, 0.5, *normal]
                ints += [0, 10, 240, 240]
                count += 1
    return {"f": floats, "i": ints, "count": count}


def _skin(path: Path) -> Path:
    """A 4 by 4 texture of the mannequin's colours: skin, shirt, trousers."""
    image = Image.new("RGBA", (4, 4))
    for x, colour in enumerate(((196, 150, 120), (52, 56, 66), (40, 42, 52), (0, 0, 0))):
        for y in range(4):
            image.putpixel((x, y), (*colour, 255))
    image.save(path)
    return path


def render_set(work: Path, classes: Path, gson: str, node_path: str, set_id: str, pose: str = "-",
               views: tuple[str, ...] = ("front", "back", "side")) -> list[Image.Image]:
    """The views of one set worn by the mannequin."""
    models = [f"ranger_armor/{set_id}_{piece}" for piece, _ in PIECES]
    data_path = work / f"{set_id}.json"
    time, animation = "2.0", "-"
    if pose != "-":
        name, _, at = pose.partition("@")
        animation = name if "." in name else f"animation.ranger_armor.{set_id}.{name}"
        time = at or "0"
    armour_icons._run(["java", "-cp", f"{classes}{os.pathsep}{gson}", "ArmorDump", str(RESOURCES), str(data_path),
                       time, animation, *models])
    textures = {"__skin": str(_skin(work / "skin.png"))}
    for model in models:
        textures[model] = str(RESOURCES / "assets/bubblegun/textures/models/armor/ranger"
                              / f"{model.split('/', 1)[1]}.png")
    config = {"width": TILE[0], "height": TILE[1], "textures": textures, "dataPath": str(data_path),
              "mannequin": mannequin(), "showMannequin": True, "time": 2.0, "dark": 0.85, "bloom": 1.3,
              "icon": False, "views": [VIEWS[view] for view in views]}
    config_path = work / "config.json"
    config_path.write_text(json.dumps(config))
    out = work / "out"
    log = armour_icons._run(["node", str(HARNESS / "render.js"), str(SHADERS), str(config_path), str(out)],
                            env={**os.environ, "NODE_PATH": node_path})
    if log.strip():
        raise RuntimeError(f"the shaders reported:\n{log}")
    return [Image.open(io.BytesIO(base64.b64decode(url.split(",")[1]))).convert("RGB")
            for url in json.loads(Path(str(out) + ".json").read_text())]


def main() -> None:
    """Command line entry point."""
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--only", nargs="*", help="set ids (default: all)")
    parser.add_argument("--pose", default="-", help="an animation to pose, name@seconds (aim@1.0)")
    parser.add_argument("--out", type=Path, default=REPO / "build/ranger_armor_preview")
    parser.add_argument("--sheet", action="store_true", help="also write docs/ranger/previews/armor.png")
    parser.add_argument("--gson", default=DEFAULT_GSON)
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as temporary:
        work = Path(temporary)
        classes = armour_icons._compile(work, args.gson)
        node_path = armour_icons._run(["npm", "root", "-g"]).strip()
        entries = []
        for armour in SETS:
            if args.only and armour.id not in args.only:
                continue
            tiles = render_set(work, classes, args.gson, node_path, armour.id, args.pose)
            entry = labelled(tiles, f"{armour.rank + 1}. {armour.title}  ({armour.id})")
            entry.save(args.out / f"{armour.id}.png")
            entries.append(entry)
        if args.sheet:
            target = REPO / "docs/ranger/previews/armor.png"
            target.parent.mkdir(parents=True, exist_ok=True)
            sheet(entries, 2, "Ranger armour: front, back, left side").save(target, optimize=True)


if __name__ == "__main__":
    main()
