"""Item icons of the warrior armour, rendered from the pieces' own models with the mod's own shaders, so the icon
is the armour: a three-quarter view, shaded, its channels and crystals lit, downsampled to 32 by 32 with a dark
outline so it reads in a slot. From the third set on icons shimmer: eight frames of the crystals' and channels'
light moving, played by the game as an animated texture.

Needs a JDK, Node with Playwright (``npm i -g playwright``) and Gson. Run after ``build``::

    python3 -m tools.warrior_armor.icons [--gson PATH]
"""

from __future__ import annotations

import argparse
import base64
import io
import json
import os
import subprocess
import tempfile
from pathlib import Path

from PIL import Image, ImageEnhance, ImageFilter

from .build import PIECES, REPO
from .palette import TIERS

#: The renderer shared with the summoner armour (ArmorDump and the WebGL page).
PREVIEW = REPO / "tools" / "summoner_armor" / "preview"
ICON = 32
RENDER = 320
FRAMES = 8
SHIMMER_RANK = 2
#: Where the camera looks from, per piece (unit-ish, world space; the wearer faces -z).
VIEW_DIRECTIONS = {
    "helmet": (-0.72, 0.16, -0.67),
    "chestplate": (-0.42, 0.12, -0.9),
    "leggings": (-0.42, 0.1, -0.9),
    "boots": (-0.5, 0.24, -0.83),
}
#: What is left out of a piece's icon, by bone name prefix: wings, orbits and barriers spread so far round the
#: body that the piece itself would shrink to a few pixels.
HIDDEN = {"chestplate": "wing_,orbit_,tilt_orbit_,barrier_"}
#: Icons sit on a light grey slot: lift the render's dark metal so the shapes read.
BRIGHTNESS = 1.35
CONTRAST = 1.12


def _run(command: list[str], env: dict[str, str] | None = None) -> str:
    result = subprocess.run(command, capture_output=True, text=True, env=env)
    if result.returncode != 0:
        raise RuntimeError(f"{' '.join(command[:2])} failed:\n{result.stdout}\n{result.stderr}")
    return result.stdout


def _compile(work: Path, gson: str) -> Path:
    """Compiles the geo parser and ArmorDump into ``work``."""
    classes = work / "classes"
    classes.mkdir(exist_ok=True)
    geo = REPO / "src/main/java/com/example/bubblegun/client/geo"
    skip = ("GeoArmorRenderer", "GeoItemRenderer", "GeoRenderer.java", "GeoResources", "GeoStates",
            "VanillaArmorLayer")
    sources = [str(path) for path in geo.glob("*.java") if not any(name in path.name for name in skip)]
    sources += [str(REPO / "src/preview/stubs/org/jetbrains/annotations/Nullable.java"),
                str(PREVIEW / "ArmorDump.java")]
    _run(["javac", "-proc:none", "-nowarn", "-d", str(classes), "-cp", gson, *sources])
    return classes


def _bounds(data: dict) -> tuple[list[float], float]:
    """Centre and size of everything in a baked piece."""
    xs, ys, zs = [], [], []
    for quad in data["quads"]:
        xs += quad["p"][0::3]
        ys += quad["p"][1::3]
        zs += quad["p"][2::3]
    for sphere in data["spheres"]:
        for axis, values in enumerate((xs, ys, zs)):
            values += [sphere["c"][axis] - sphere["r"], sphere["c"][axis] + sphere["r"]]
    centre = [(min(v) + max(v)) / 2.0 for v in (xs, ys, zs)]
    size = max(max(v) - min(v) for v in (xs, ys, zs))
    return centre, size


def _icon(tile: Image.Image) -> Image.Image:
    """Downsamples a render to an icon and outlines its silhouette."""
    box = tile.getbbox()
    if box is None:
        raise RuntimeError("an icon rendered empty")
    cropped = tile.crop(box)
    side = max(cropped.size)
    square = Image.new("RGBA", (side, side))
    square.paste(cropped, ((side - cropped.width) // 2, (side - cropped.height) // 2))
    small = square.resize((ICON - 2, ICON - 2), Image.LANCZOS)
    rgb = ImageEnhance.Contrast(ImageEnhance.Brightness(small.convert("RGB")).enhance(BRIGHTNESS)).enhance(CONTRAST)
    rgb.putalpha(small.getchannel("A"))
    small = rgb
    canvas = Image.new("RGBA", (ICON, ICON))
    canvas.paste(small, (1, 1))
    alpha = canvas.getchannel("A").point(lambda value: 255 if value > 96 else 0)
    canvas.putalpha(canvas.getchannel("A").point(lambda value: 0 if value < 40 else min(255, value * 2)))
    grown = alpha.filter(ImageFilter.MaxFilter(3))
    outline = Image.new("RGBA", (ICON, ICON), (16, 14, 22, 255))
    result = Image.new("RGBA", (ICON, ICON))
    result.paste(outline, (0, 0), grown)
    result.alpha_composite(canvas)
    return result


def render_icons(gson: str) -> list[str]:
    """Renders every piece's icon into the item textures; returns a line per icon."""
    report = []
    resources = REPO / "src/main/resources"
    items = resources / "assets/bubblegun/textures/item"
    node_path = _run(["npm", "root", "-g"]).strip()
    with tempfile.TemporaryDirectory() as temporary:
        work = Path(temporary)
        classes = _compile(work, gson)
        for tier in TIERS:
            for piece, _ in PIECES:
                model = f"warrior/{tier.id}_{piece}"
                data_path = work / f"{tier.id}_{piece}.json"
                _run(["java", "-Dpose=spread", f"-Dhide={HIDDEN.get(piece, '')}", "-cp",
                      f"{classes}{os.pathsep}{gson}", "ArmorDump", str(resources), str(data_path), "0", "-", model])
                data = json.loads(data_path.read_text())
                centre, size = _bounds(data)
                distance = size * 3.4
                direction = VIEW_DIRECTIONS[piece]
                eye = [centre[0] + distance * direction[0], centre[1] + distance * direction[1],
                       centre[2] + distance * direction[2]]
                frames = FRAMES if tier.rank >= SHIMMER_RANK else 1
                views = [{"eye": eye, "center": centre, "fov": 20, "time": 0.6 + frame * 0.45}
                         for frame in range(frames)]
                config = {
                    "width": RENDER, "height": RENDER, "icon": True, "dark": 1, "bloom": 0,
                    "textures": {model: str(resources / "assets/bubblegun/textures/models/armor" / f"{model}.png")},
                    "dataPath": str(data_path), "mannequin": {"f": [], "i": [], "count": 0},
                    "showMannequin": False, "views": views,
                }
                config_path = work / "config.json"
                config_path.write_text(json.dumps(config))
                out = work / "out"
                _run(["node", str(PREVIEW / "render.js"),
                      str(REPO / "src/main/resources/assets/bubblegun/shaders/core"), str(config_path), str(out)],
                     env={**os.environ, "NODE_PATH": node_path})
                tiles = [Image.open(io.BytesIO(base64.b64decode(url.split(",")[1]))).convert("RGBA")
                         for url in json.loads(Path(str(out) + ".json").read_text())]
                icons = [_icon(tile) for tile in tiles]
                strip = Image.new("RGBA", (ICON, ICON * len(icons)))
                for index, icon in enumerate(icons):
                    strip.paste(icon, (0, index * ICON))
                target = items / f"{tier.id}_{piece}.png"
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
