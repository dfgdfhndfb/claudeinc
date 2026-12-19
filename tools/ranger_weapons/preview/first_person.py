"""First person previews of the ranger's weapons: what the player sees holding each one at the hip and aimed, with
their arms, drawn from the game's own placement code.

``FirstPersonPose.java`` runs the mod's ``WeaponShape``, ``WeaponPoseSolver`` and ``ArmRig`` (the code the game
places the weapon and arms with every frame), the model is baked by ``WeaponDump.java`` (bows drawn) and everything is
drawn by the preview's WebGL harness from the camera with the hand pass's fixed 70 degree field of view. Breathing,
walking, sway and recoil are left out; arms are plain boxes in a skin colour (the sleeve layer is not drawn).

    python3 -m tools.ranger_weapons.preview.first_person [--only id ...] [--aim 0 1] [--draw 1] [--out DIR]

Writes ``<out>/<id>.png`` (one tile per aim amount, a crosshair at the centre) and ``<out>/first_person.png``,
a contact sheet of every weapon previewed.
"""

from __future__ import annotations

import argparse
import json
import os
import tempfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

from tools.ranger_weapons.preview import preview
from tools.ranger_weapons.roster import REPO, WEAPONS, Weapon

HERE = Path(__file__).resolve().parent
JAVA = REPO / "src/main/java/com/example/bubblegun"
#: The hand pass's field of view (the game draws held items at 70 degrees whatever the setting).
HAND_FOV = 70.0
TILE = (640, 360)
PIXEL = 1.0 / 16.0
#: The game's arm parts in their own space (pixels, y down the arm, front at -z): wide arms are 4 pixels across.
RIGHT_ARM = ((-3.0, -2.0, -2.0), (4.0, 12.0, 4.0))
LEFT_ARM = ((-1.0, -2.0, -2.0), (4.0, 12.0, 4.0))
SKIN = (196, 150, 120, 255)


def compile_pose(harness: preview.Harness) -> None:
    """Compiles the placement code (ranger core, client logic and the easing it uses) and the pose tool next to the dumper."""
    sources = [str(path) for path in (JAVA / "client/ranger/logic").glob("*.java")]
    sources += [str(path) for path in (JAVA / "client/anim").glob("*.java")]
    sources += [str(path) for path in (JAVA / "ranger/core").glob("*.java")]
    sources += [str(REPO / "src/preview/stubs/org/jetbrains/annotations/Nullable.java"),
                str(HERE / "FirstPersonPose.java")]
    classpath = f"{harness.classes}{os.pathsep}{harness.gson}"
    preview._run(["javac", "-proc:none", "-nowarn", "-d", str(harness.classes), "-cp", classpath, *sources])


def _rotation(quaternion: list[float]) -> np.ndarray:
    """The rotation matrix of a unit quaternion (x, y, z, w)."""
    x, y, z, w = quaternion
    return np.array([
        [1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
        [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
        [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)],
    ])


#: The baked item space (x and y as in the file, z turned over) seen as weapon space (x mirrored, as Blockbench
#: shows it, muzzle along -z): a half turn about y.
TO_WEAPON = np.diag([-1.0, 1.0, -1.0])


def _anchors(data: dict) -> dict[str, np.ndarray]:
    return {anchor["name"]: TO_WEAPON @ np.array(anchor["p"]) for anchor in data["anchors"]}


def _point(anchor: np.ndarray | None) -> str:
    return "-" if anchor is None else ",".join(f"{value:.6f}" for value in anchor)


def pose(harness: preview.Harness, weapon: Weapon, anchors: dict[str, np.ndarray], aim: float) -> dict:
    """Where the game places the weapon and the arms for this much aim (the off hand on the drawn ``grip_l``)."""
    output = preview._run(["java", "-cp", f"{harness.classes}{os.pathsep}{harness.gson}", "FirstPersonPose",
                           str(preview.RESOURCES), weapon.id, f"{aim:.4f}", _point(anchors.get("grip_l"))])
    lines = output.strip().splitlines()
    warnings = [line for line in lines if line.startswith("WARN")]
    if warnings:
        raise RuntimeError("the mod's parsers warned:\n" + "\n".join(warnings))
    return json.loads(lines[-1])


def _placed_weapon(data: dict, placement: dict) -> list[dict]:
    rotation = _rotation(placement["q"]) @ TO_WEAPON
    translation = np.array(placement["t"])
    scale = placement["s"]
    quads = []
    for quad in data["quads"]:
        points = np.array(quad["p"]).reshape(-1, 3) * scale @ rotation.T + translation
        normals = np.array(quad["n"]).reshape(-1, 3) @ rotation.T
        quads.append(dict(quad, p=points.reshape(-1).tolist(), n=normals.reshape(-1).tolist()))
    return quads


def _box_quads(low: np.ndarray, size: np.ndarray, transform) -> list[dict]:
    """A box's six faces, each corner moved by ``transform`` (pixels in, view space blocks out)."""
    x0, y0, z0 = low
    x1, y1, z1 = low + size
    faces = [((x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)),
             ((x1, y0, z1), (x0, y0, z1), (x0, y1, z1), (x1, y1, z1)),
             ((x0, y0, z1), (x0, y0, z0), (x0, y1, z0), (x0, y1, z1)),
             ((x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)),
             ((x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)),
             ((x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1))]
    quads = []
    for face in faces:
        corners = np.array([transform(np.array(corner, dtype=np.float64)) for corner in face])
        normal = np.cross(corners[1] - corners[0], corners[3] - corners[0])
        length = np.linalg.norm(normal)
        if length < 1e-9:
            continue
        normal = -normal / length
        quads.append({"layer": "CUTOUT", "tex": "__skin", "p": corners.reshape(-1).tolist(), "uv": [0.5, 0.5] * 4,
                      "n": normal.tolist() * 4, "ph": [0, 0, 0, 0]})
    return quads


def _arm_quads(arm: dict) -> list[dict]:
    rotation = _rotation(arm["q"])
    origin = np.array(arm["origin"])
    stretch = np.array([arm["width"], arm["length"], arm["width"]]) * PIXEL
    low, size = RIGHT_ARM if arm["right"] else LEFT_ARM
    return _box_quads(np.array(low), np.array(size), lambda p: origin + rotation @ (p * stretch))


def _crosshair(image: Image.Image) -> Image.Image:
    draw = ImageDraw.Draw(image)
    cx, cy = image.width // 2, image.height // 2
    draw.line((cx - 7, cy, cx + 7, cy), fill=(255, 255, 255), width=1)
    draw.line((cx, cy - 7, cx, cy + 7), fill=(255, 255, 255), width=1)
    return image


def tiles(harness: preview.Harness, weapon: Weapon, aims: list[float], skin: Path, draw: float) -> list[Image.Image]:
    """The weapon seen from the player's eye at each aim amount, a bow drawn this far (0..1)."""
    animation = "-"
    if weapon.category == "BOW" and draw > 0.0:
        animation = f"animation.ranger.{weapon.id}.draw@{draw * _length(weapon.id, 'draw'):.4f}"
    data = harness.dump([f"{weapon.id}|{animation}|0,0,0"], f"fp_{weapon.id}")
    anchors = _anchors(data)
    view = {"eye": [0.0, 0.0, 0.0], "center": [0.0, 0.0, -1.0], "fov": HAND_FOV}
    images = []
    for aim in aims:
        placed = pose(harness, weapon, anchors, aim)
        scene = {"quads": _placed_weapon(data, placed["placement"]), "spheres": [], "anchors": []}
        rotation = _rotation(placed["placement"]["q"]) @ TO_WEAPON
        translation = np.array(placed["placement"]["t"])
        for sphere in data["spheres"]:
            centre = np.array(sphere["c"]) * placed["placement"]["s"] @ rotation.T + translation
            scene["spheres"].append(dict(sphere, c=centre.tolist(), r=sphere["r"] * placed["placement"]["s"]))
        for arm in placed["arms"]:
            scene["quads"] += _arm_quads(arm)
        textures = {weapon.id: preview.texture_of(weapon.id), "__skin": skin}
        image = harness.render(scene, textures, [view], size=TILE, dark=0.55, bloom=0.8)[0]
        images.append(_crosshair(image))
    return images


def _length(weapon_id: str, name: str) -> float:
    """An animation's length in seconds, from its file."""
    path = preview.RESOURCES / "assets/bubblegun/animations/ranger" / f"{weapon_id}.animation.json"
    animation = json.loads(path.read_text())["animations"].get(f"animation.ranger.{weapon_id}.{name}")
    if animation is None:
        raise RuntimeError(f"{weapon_id} has no {name} animation")
    return float(animation.get("animation_length", 0.0))


def main() -> None:
    """Command line entry point."""
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--only", nargs="*", help="weapon ids (default: all)")
    parser.add_argument("--aim", nargs="*", type=float, default=[0.0, 1.0], help="aim amounts, 0 (hip) .. 1")
    parser.add_argument("--out", type=Path, default=REPO / "build/ranger_preview/first_person")
    parser.add_argument("--columns", type=int, default=2)
    parser.add_argument("--draw", type=float, default=1.0, help="how far bows are drawn, 0..1")
    parser.add_argument("--gson", default=preview.DEFAULT_GSON)
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    chosen = [w for w in WEAPONS if not args.only or w.id in args.only]
    if not chosen:
        raise SystemExit("no such weapon")
    with tempfile.TemporaryDirectory() as temporary:
        work = Path(temporary)
        harness = preview.Harness.make(work, args.gson)
        compile_pose(harness)
        skin = work / "skin.png"
        Image.new("RGBA", (16, 16), SKIN).save(skin)
        entries = []
        for weapon in chosen:
            images = tiles(harness, weapon, args.aim, skin, args.draw)
            entry = preview.labelled(images, f"{weapon.id} ({weapon.category.lower()})  "
                                             + "  ".join(f"aim {a:g}" for a in args.aim))
            entry.save(args.out / f"{weapon.id}.png")
            entries.append(entry)
            print(f"{weapon.id}: done")
        columns = max(1, min(args.columns, len(entries)))
        preview.sheet(entries, columns, "First person").save(args.out / "first_person.png")


if __name__ == "__main__":
    main()
