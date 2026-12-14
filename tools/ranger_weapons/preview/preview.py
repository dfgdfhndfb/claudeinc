"""Previews of the ranger's weapons, drawn with the mod's own parsers and shaders.

``WeaponDump.java`` bakes each model with ``GeoModelParser``, ``GeoLayerConfig`` and ``GeoAnimationParser`` (any
warning fails the preview), and the summoner armour's WebGL harness (``tools/summoner_armor/preview/render.js``
with ``armor.html``) draws it with the BubbleFX surface shaders, spheres and bloom. Needs a JDK, Node with
Playwright (``npm i -g playwright``) and Gson.

    python3 -m tools.ranger_weapons.preview.preview [--only id ...] [--pose animation@seconds ...]
        [--sheets] [--hands] [--out DIR]

Writes ``<out>/<id>.png`` (a side view of the weapon's right and a three-quarter view from its front left),
with ``--sheets`` the contact sheets ``docs/ranger/previews/<category>.png``, and with ``--hands`` a check of each
weapon's display transforms (inventory slot, item frame, on the ground, held in third person).
"""

from __future__ import annotations

import argparse
import base64
import io
import json
import math
import os
import subprocess
import tempfile
from dataclasses import dataclass
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from tools.ranger_weapons import display
from tools.ranger_weapons.roster import CATEGORIES, REPO, WEAPONS, Weapon

HERE = Path(__file__).resolve().parent
HARNESS = REPO / "tools/summoner_armor/preview"
RESOURCES = REPO / "src/main/resources"
SHADERS = RESOURCES / "assets/bubblegun/shaders/core"
GEO_SOURCES = REPO / "src/main/java/com/example/bubblegun/client/geo"
#: Geo classes that need Minecraft to compile; the rest is plain Java.
GAME_ONLY = ("GeoArmorRenderer", "GeoItemRenderer", "GeoRenderer.java", "GeoResources", "GeoStates",
             "VanillaArmorLayer")
DEFAULT_GSON = os.environ.get("GSON_JAR", "/opt/gradle-8.14.3/lib/gson-2.10.jar")
TILE = (520, 340)
FONT_PATHS = ("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
              "/usr/share/fonts/truetype/google-fonts/ofl/opensans/OpenSans[wdth,wght].ttf")


def _run(command: list[str], env: dict[str, str] | None = None) -> str:
    result = subprocess.run(command, capture_output=True, text=True, env=env)
    output = "\n".join(line for line in (result.stdout + result.stderr).splitlines() if "Picked up" not in line)
    if result.returncode != 0:
        raise RuntimeError(f"{' '.join(command[:3])} failed:\n{output}")
    return output


@dataclass
class Harness:
    """The compiled dumper and where to work."""

    work: Path
    classes: Path
    gson: str
    node_path: str

    @staticmethod
    def make(work: Path, gson: str) -> "Harness":
        """Compiles the mod's geo code and the dumper into ``work``."""
        classes = work / "classes"
        classes.mkdir(parents=True, exist_ok=True)
        sources = [str(path) for path in GEO_SOURCES.glob("*.java") if not any(n in path.name for n in GAME_ONLY)]
        sources += [str(REPO / "src/preview/stubs/org/jetbrains/annotations/Nullable.java"),
                    str(HERE / "WeaponDump.java")]
        _run(["javac", "-proc:none", "-nowarn", "-d", str(classes), "-cp", gson, *sources])
        node_path = _run(["npm", "root", "-g"]).strip()
        return Harness(work, classes, gson, node_path)

    def dump(self, specs: list[str], name: str) -> dict:
        """Bakes model specs (``model|animation@time,...|dx,dy,dz``) into quads, spheres and anchors.

        :raises RuntimeError: if a parser warns about anything
        """
        out = self.work / f"{name}.json"
        log = _run(["java", "-cp", f"{self.classes}{os.pathsep}{self.gson}", "WeaponDump", str(RESOURCES),
                    str(out), *specs])
        warnings = [line for line in log.splitlines() if line.startswith("WARN")]
        if warnings:
            raise RuntimeError("the mod's parsers warned:\n" + "\n".join(warnings))
        return json.loads(out.read_text())

    def render(self, data: dict, textures: dict[str, Path], views: list[dict], *, size: tuple[int, int] = TILE,
               dark: float = 0.85, bloom: float = 1.3, time: float = 1.5, icon: bool = False) -> list[Image.Image]:
        """Draws baked data from each view (``eye``, ``center``, ``fov``) with the mod's shaders."""
        data_path = self.work / "render_data.json"
        data_path.write_text(json.dumps(data))
        config = {
            "width": size[0], "height": size[1], "textures": {k: str(v) for k, v in textures.items()},
            "dataPath": str(data_path), "mannequin": {"f": [], "i": [], "count": 0}, "showMannequin": False,
            "time": time, "dark": dark, "bloom": bloom, "icon": icon, "views": views,
        }
        config_path = self.work / "render_config.json"
        config_path.write_text(json.dumps(config))
        out = self.work / "render_out"
        log = _run(["node", str(HARNESS / "render.js"), str(SHADERS), str(config_path), str(out)],
                   env={**os.environ, "NODE_PATH": self.node_path})
        if log.strip():
            raise RuntimeError(f"the shaders reported:\n{log}")
        images = json.loads(Path(str(out) + ".json").read_text())
        return [Image.open(io.BytesIO(base64.b64decode(url.split(",")[1]))).convert("RGB") for url in images]


def texture_of(model: str) -> Path:
    """A weapon's or projectile's texture."""
    if model.startswith("projectile/"):
        return RESOURCES / "assets/bubblegun/textures/entity/ranger" / f"{model.split('/', 1)[1]}.png"
    return RESOURCES / "assets/bubblegun/textures/item/ranger" / f"{model}.png"


def bounds(data: dict) -> tuple[np.ndarray, np.ndarray]:
    """The lowest and highest corner of everything baked."""
    points = [np.array(quad["p"], dtype=np.float64).reshape(-1, 3) for quad in data["quads"]]
    for sphere in data["spheres"]:
        centre = np.array(sphere["c"], dtype=np.float64)
        points.append(np.array([centre - sphere["r"], centre + sphere["r"]]))
    if not points:
        raise RuntimeError("nothing was baked")
    stacked = np.vstack(points)
    return stacked.min(axis=0), stacked.max(axis=0)


def framed(data: dict, direction: tuple[float, float, float], fov: float = 24.0, fill: float = 0.82,
           aspect: float = TILE[0] / TILE[1]) -> dict:
    """A view from ``direction`` (towards the camera) that fits everything baked."""
    low, high = bounds(data)
    centre = (low + high) / 2.0
    unit = np.array(direction, dtype=np.float64)
    unit /= np.linalg.norm(unit)
    up = np.array([0.0, 1.0, 0.0])
    right = np.cross(up, unit)
    right /= np.linalg.norm(right)
    true_up = np.cross(unit, right)
    corners = np.array([[x, y, z] for x in (low[0], high[0]) for y in (low[1], high[1]) for z in (low[2], high[2])])
    relative = corners - centre
    tangent = math.tan(math.radians(fov) / 2.0) * fill
    # Each corner needs the camera far enough that it lands inside the frame: its offset across the view over the
    # frame's half-size, plus how far it stands out towards the camera.
    across = np.abs(relative @ right) / (tangent * aspect)
    upward = np.abs(relative @ true_up) / tangent
    distance = float(np.max(np.maximum(across, upward) + relative @ unit))
    eye = centre + unit * distance
    return {"eye": eye.tolist(), "center": centre.tolist(), "fov": fov}


#: The two views of every weapon: its right side (barrel to the right), and three-quarters from its front left.
#: Crossbows are seen from higher up first, so the prod across the front reads.
SIDE = (-1.0, 0.08, 0.0)
HIGH_SIDE = (-0.75, 0.9, 0.15)
THREE_QUARTER = (0.8, 0.55, 0.95)
#: Bows are thin: their second view looks at their left side from in front, not along them.
BOW_THREE_QUARTER = (0.85, 0.3, -0.55)


def weapon_tiles(harness: Harness, model: str, pose: str = "-", category: str = "") -> list[Image.Image]:
    """The two views of one model (see ``SIDE``, ``HIGH_SIDE`` and ``THREE_QUARTER``)."""
    data = harness.dump([f"{model}|{pose}|0,0,0"], model.replace("/", "_"))
    first = HIGH_SIDE if category == "CROSSBOW" else SIDE
    second = BOW_THREE_QUARTER if category == "BOW" else THREE_QUARTER
    views = [framed(data, first), framed(data, second)]
    return harness.render(data, {model: texture_of(model)}, views)


SHOT_TILE = (260, 190)
#: Shots are seen from above, a little ahead and to the left, so their heads and rings read.
SHOT_VIEW = (-0.75, 0.55, -0.6)


def shot_tiles(harness: Harness, weapon: Weapon, pose: str = "") -> list[Image.Image]:
    """One view of a weapon's own shot, posed a quarter of the way through its flight loop (rings and floats
    turned, as they are seen in flight)."""
    model = f"projectile/shot/{weapon.id}"
    spec = pose or f"animation.ranger.shot.{weapon.id}.fly@0.25"
    data = harness.dump([f"{model}|{spec}|0,0,0"], f"shot_{weapon.id}")
    view = framed(data, SHOT_VIEW, fov=26, fill=0.8, aspect=SHOT_TILE[0] / SHOT_TILE[1])
    return harness.render(data, {model: RESOURCES / "assets/bubblegun/textures/entity/ranger/shot"
                                 / f"{weapon.id}.png"}, [view], size=SHOT_TILE)


def _font(size: int) -> ImageFont.ImageFont:
    for path in FONT_PATHS:
        if Path(path).exists():
            return ImageFont.truetype(path, size)
    return ImageFont.load_default()


def labelled(tiles: list[Image.Image], label: str) -> Image.Image:
    """Tiles side by side under a caption."""
    caption = 30
    width = sum(tile.width for tile in tiles)
    height = max(tile.height for tile in tiles) + caption
    image = Image.new("RGB", (width, height), (18, 19, 24))
    x = 0
    for tile in tiles:
        image.paste(tile, (x, caption))
        x += tile.width
    ImageDraw.Draw(image).text((10, 5), label, fill=(230, 232, 240), font=_font(18))
    return image


def sheet(entries: list[Image.Image], columns: int, title: str) -> Image.Image:
    """A contact sheet of captioned entries."""
    header = 44
    cell_w = max(entry.width for entry in entries)
    cell_h = max(entry.height for entry in entries)
    rows = math.ceil(len(entries) / columns)
    image = Image.new("RGB", (cell_w * columns, cell_h * rows + header), (12, 13, 17))
    ImageDraw.Draw(image).text((12, 8), title, fill=(255, 255, 255), font=_font(26))
    for index, entry in enumerate(entries):
        image.paste(entry, ((index % columns) * cell_w, header + (index // columns) * cell_h))
    return image


# ---------------------------------------------------------------------------------------------------------------
# Display transforms
# ---------------------------------------------------------------------------------------------------------------

def _transformed(data: dict, entry: dict, extra: np.ndarray | None = None, offset: np.ndarray | None = None) -> dict:
    """Baked data (block space, relative to the block's bottom middle) moved by a display entry the way vanilla
    does (``T + R S (p - 0.5)``), then by an optional extra frame (rotation) and offset."""
    centre = np.array([0.0, 0.5, 0.0])
    angles = entry["rotation"]
    rotation = display.euler_matrix(tuple(angles))
    if extra is not None:
        rotation = extra @ rotation
    translation = np.array(entry["translation"]) / 16.0
    scale = np.array(entry["scale"])
    moved = {"quads": [], "spheres": [], "anchors": []}
    shift = offset if offset is not None else np.zeros(3)
    base = extra @ translation if extra is not None else translation
    for quad in data["quads"]:
        points = np.array(quad["p"]).reshape(-1, 3) - centre
        normals = np.array(quad["n"]).reshape(-1, 3)
        new = dict(quad)
        new["p"] = ((points * scale) @ rotation.T + base + shift).reshape(-1).tolist()
        new["n"] = (normals @ rotation.T).reshape(-1).tolist()
        moved["quads"].append(new)
    for sphere in data["spheres"]:
        new = dict(sphere)
        new["c"] = ((np.array(sphere["c"]) - centre) * scale @ rotation.T + base + shift).tolist()
        new["r"] = sphere["r"] * float(scale[0])
        moved["spheres"].append(new)
    return moved


def _arm_quads(length: float = 0.75, width: float = 0.25) -> list[dict]:
    """A player's right arm raised to aim, as untextured quads: from the shoulder (origin) along -z."""
    quads = []
    x0, x1, y0, y1, z0, z1 = -width / 2, width / 2, -width / 2, width / 2, -length, 0.0
    faces = [((x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (0, 0, -1)),
             ((x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1), (0, 0, 1)),
             ((x0, y0, z0), (x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (-1, 0, 0)),
             ((x1, y0, z0), (x1, y1, z0), (x1, y1, z1), (x1, y0, z1), (1, 0, 0)),
             ((x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1), (0, 1, 0)),
             ((x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1), (0, -1, 0))]
    for a, b, c, d, normal in faces:
        quads.append({"layer": "CUTOUT", "tex": "__skin", "p": [*a, *b, *c, *d], "uv": [0.2, 0.2] * 4,
                      "n": list(normal) * 4, "ph": [0, 0, 0, 0]})
    return quads


def hands_tiles(harness: Harness, weapon: Weapon, skin: Path) -> list[Image.Image]:
    """The weapon as the game shows it by its item model: in an inventory slot (with the slot's square), in an
    item frame, on the ground and held in a raised right arm (third person), each from the viewer's side."""
    model_json = json.loads((RESOURCES / f"assets/bubblegun/models/item/{weapon.id}.json").read_text())
    entries = model_json["display"]
    data = harness.dump([f"{weapon.id}|-|0,0,0"], weapon.id)
    textures = {weapon.id: texture_of(weapon.id), "__skin": skin}
    tiles = []
    gui = _transformed(data, entries["gui"])
    frame_quads = [{"layer": "CUTOUT", "tex": "__skin", "p": [-0.5, -0.5, -0.4, 0.5, -0.5, -0.4, 0.5, 0.5, -0.4,
                                                            -0.5, 0.5, -0.4],
                    "uv": [0.8, 0.8] * 4, "n": [0, 0, 1] * 4, "ph": [0] * 4}]
    gui["quads"] += frame_quads
    tiles += harness.render(gui, textures, [{"eye": [0, 0, 30], "center": [0, 0, 0], "fov": 2.3}], size=(220, 220),
                            dark=0.2, bloom=0.4)
    fixed = _transformed(data, entries["fixed"])
    tiles += harness.render(fixed, textures, [{"eye": [0, 0, -30], "center": [0, 0, 0], "fov": 2.3}], size=(220, 220),
                            dark=0.5, bloom=0.6)
    ground = _transformed(data, entries["ground"])
    tiles += harness.render(ground, textures, [{"eye": [1.2, 1.0, 1.6], "center": [0, 0, 0], "fov": 30}],
                            size=(220, 220), dark=0.5, bloom=0.6)
    # Third person: the arm raised to aim along -z from a shoulder at the origin; vanilla's hand point sits
    # 10 pixels down the arm, 2 above its axis and 1 out, and the item frame there has +y up and -z along the arm.
    hand = np.array([1.0 / 16.0, 0.125, -0.625])
    held = _transformed(data, entries["thirdperson_righthand"], offset=hand)
    held["quads"] += [dict(q, p=(np.array(q["p"]).reshape(-1, 3) + [0, 0, 0]).reshape(-1).tolist())
                      for q in _arm_quads()]
    view = framed(held, (-1.0, 0.45, 0.25), fov=30, aspect=1.0)
    tiles += harness.render(held, textures, [view], size=(300, 220), dark=0.5, bloom=0.6)
    return tiles


def _skin(path: Path) -> Path:
    """Writes a plain texture for the arm (skin colour) and the slot backdrop (slot grey); returns its path."""
    image = Image.new("RGBA", (16, 16), (196, 150, 120, 255))
    for x in range(8, 16):
        for y in range(8, 16):
            image.putpixel((x, y), (139, 139, 139, 255))
    image.save(path)
    return path


def main() -> None:
    """Command line entry point."""
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--only", nargs="*", help="weapon ids (default: all)")
    parser.add_argument("--projectiles", nargs="*", help="projectile names to preview instead of weapons")
    parser.add_argument("--pose", default="-", help="animations to pose, as name@seconds[,name@seconds]; "
                                                     "short names expand to the weapon's own")
    parser.add_argument("--sheets", action="store_true", help="also write the category contact sheets")
    parser.add_argument("--hands", action="store_true", help="check the display transforms instead")
    parser.add_argument("--shots", action="store_true", help="preview every weapon's own shot instead "
                                                              "(docs/ranger/previews/shots.png with --sheets)")
    parser.add_argument("--out", type=Path, default=REPO / "build/ranger_preview")
    parser.add_argument("--gson", default=DEFAULT_GSON)
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as temporary:
        harness = Harness.make(Path(temporary), args.gson)
        if args.projectiles is not None:
            from tools.ranger_weapons.projectiles import BUILDERS
            names = args.projectiles or list(BUILDERS)
            entries = []
            for name in names:
                tiles = weapon_tiles(harness, f"projectile/{name}", _expand(args.pose, f"projectile.{name}"))
                entry = labelled(tiles, name)
                entry.save(args.out / f"projectile_{name}.png")
                entries.append(entry)
            if args.sheets:
                sheet(entries, 3, "Ranger projectiles and creatures").save(
                    REPO / "docs/ranger/previews/projectiles.png", optimize=True)
            return
        weapons = [weapon for weapon in WEAPONS if not args.only or weapon.id in args.only]
        if args.shots:
            entries = [labelled(shot_tiles(harness, weapon), f"{weapon.order}. {weapon.id}") for weapon in weapons]
            for weapon, entry in zip(weapons, entries):
                entry.save(args.out / f"shot_{weapon.id}.png")
            if args.sheets:
                sheet(entries, 10, "Ranger shots: each weapon's own, by category (rows) and rarity (columns)").save(
                    REPO / "docs/ranger/previews/shots.png", optimize=True)
            return
        if args.hands:
            skin = _skin(Path(temporary) / "skin.png")
            entries = [labelled(hands_tiles(harness, weapon, skin), f"{weapon.id}: slot, frame, ground, third person")
                       for weapon in weapons]
            for weapon, entry in zip(weapons, entries):
                entry.save(args.out / f"{weapon.id}_hands.png")
            if args.sheets:
                board = sheet(entries, 2, "Ranger weapons as items: inventory slot, item frame, ground, third person")
                board.resize((board.width * 3 // 5, board.height * 3 // 5), Image.LANCZOS).save(
                    REPO / "docs/ranger/previews/display.png", optimize=True)
            return
        by_category: dict[str, list[Image.Image]] = {}
        for weapon in weapons:
            tiles = weapon_tiles(harness, weapon.id, _expand(args.pose, weapon.id), weapon.category)
            entry = labelled(tiles, f"{weapon.order}. {weapon.id}  ({weapon.rarity.lower()})")
            entry.save(args.out / f"{weapon.id}.png")
            by_category.setdefault(weapon.category, []).append(entry)
        if args.sheets:
            target = REPO / "docs/ranger/previews"
            target.mkdir(parents=True, exist_ok=True)
            for category in CATEGORIES:
                if category in by_category:
                    sheet(by_category[category], 2, f"Ranger: {category.lower()}s").save(
                        target / f"{category.lower()}s.png", optimize=True)


def _expand(pose: str, model: str) -> str:
    """Pose names without a dot are the model's own (``draw@0.5`` becomes ``animation.ranger.<id>.draw@0.5``)."""
    if pose == "-":
        return pose
    parts = []
    for one in pose.split(","):
        name, _, time = one.partition("@")
        full = name if "." in name else f"animation.ranger.{model}.{name}"
        parts.append(f"{full}@{time or '0'}")
    return ",".join(parts)


if __name__ == "__main__":
    main()
