"""Vanilla armour layers of the ranger sets: ``textures/models/armor/<set>_layer_1.png`` (helmet, chestplate,
boots) and ``_layer_2.png`` (leggings), 64 by 32 in the vanilla armour layout. The sets' armour material points at
them; the game draws them while the sets' geo models are not bound to the renderer, and under shader packs.

Each box face is painted with the set's own materials (``tools/ranger_weapons/paint.py``), then the set's
signature is drawn over it: the hood's face opening, mask and lens (or a helm's eye slits), the bandolier across
the chest, the bracers, the belt and knee plates, the boots' cuffs and toes. Run
``python3 -m tools.ranger_armor.vanilla``.
"""

from __future__ import annotations

import argparse
from dataclasses import dataclass
from pathlib import Path

import numpy as np
from PIL import Image

from tools.ranger_weapons import paint as designer

from .palette import SETS, ArmourSet

REPO = Path(__file__).resolve().parents[2]
TARGET = REPO / "src/main/resources/assets/bubblegun/textures/models/armor"


@dataclass(frozen=True)
class Look:
    """The materials of one set's vanilla layers and whether its helmet is a hood (an open face) or a helm."""

    helm: str
    hood: bool
    mask: str
    lens: str
    chest: str
    strap: str
    plate: str
    arm: str
    bracer: str
    legs: str
    belt: str
    knee: str
    boot: str
    toe: str


LOOKS = {
    "bubble_ranger": Look("suit", True, "suit", "film", "suit", "grip", "metal", "suit", "grip", "grip", "grip",
                          "metal", "grip", "trim"),
    "serpent_marksman": Look("scale", False, "scale", "eye", "scale", "grip", "scale", "scale", "trim", "scale",
                             "grip", "trim", "scale", "trim"),
    "frostfoam_ranger": Look("pearl", True, "ice", "glow", "pearl", "grip", "metal", "pearl", "metal", "pearl",
                             "metal", "ice", "pearl", "metal"),
    "abyssal_sniper": Look("suit", True, "dark_silver", "glow", "dark", "grip", "dark_silver", "dark",
                           "dark_silver", "suit", "dark_silver", "dark_silver", "dark_silver", "dark"),
    "draconic_ranger": Look("scale", False, "metal", "eye", "scale", "gold", "scale", "scale", "gold", "suit",
                            "gold", "gold", "scale", "gold"),
    "chaotic_sovereign": Look("dark", False, "gold", "glow", "dark", "filigree", "gold", "dark", "gold", "suit",
                              "gold", "gold", "dark", "gold"),
}


def _face(armour: ArmourSet, material: str, width: int, height: int, seed: int, face: str = "north") -> np.ndarray:
    """A face's texels from the designer's painter, opaque (vanilla armour is cut-out)."""
    texels = designer.paint_face(armour.palette, material, width, height, seed, face=face,
                                 engrave=min(armour.engrave, 1))
    texels[..., 3] = 1.0
    return texels


def _box(canvas: np.ndarray, armour: ArmourSet, origin: tuple[int, int], size: tuple[int, int, int],
         materials: dict[str, str], seed: int) -> None:
    """Paints a box's six faces in the vanilla box layout at texture ``origin`` (width, height, depth)."""
    u, v = origin
    w, h, d = size
    faces = {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "east": (u, v + d, d, h),
             "north": (u + d, v + d, w, h), "west": (u + d + w, v + d, d, h), "south": (u + 2 * d + w, v + d, w, h)}
    for index, (face, (x, y, fw, fh)) in enumerate(faces.items()):
        material = materials.get(face, materials["side"])
        canvas[y:y + fh, x:x + fw] = _face(armour, material, fw, fh, seed + index, face)


def _fill(canvas: np.ndarray, armour: ArmourSet, rect: tuple[int, int, int, int], material: str, seed: int) -> None:
    x, y, w, h = rect
    canvas[y:y + h, x:x + w] = _face(armour, material, w, h, seed)


def layer_1(armour: ArmourSet) -> np.ndarray:
    """Helmet (head at 0,0), chestplate (body at 16,16, arms at 40,16) and boots (legs at 0,16)."""
    look = LOOKS[armour.id]
    canvas = np.zeros((32, 64, 4), dtype=np.float32)
    _box(canvas, armour, (0, 0), (8, 8, 8), {"side": look.helm}, 1)
    if look.hood:
        # The face opening: the hood frames it, the mask covers the lower half, the lens sits on the brow.
        canvas[9:13, 9:15, 3] = 0.0
        _fill(canvas, armour, (9, 13, 6, 3), look.mask, 3)
        _fill(canvas, armour, (11, 9, 2, 1), look.lens, 5)
    else:
        _fill(canvas, armour, (9, 11, 2, 1), look.lens, 5)
        _fill(canvas, armour, (13, 11, 2, 1), look.lens, 6)
        _fill(canvas, armour, (9, 13, 6, 3), look.mask, 7)
    _box(canvas, armour, (16, 16), (8, 12, 4), {"side": look.chest}, 11)
    _fill(canvas, armour, (24, 20, 3, 3), look.plate, 13)
    for row in range(10):
        column = 26 - (row * 6) // 10
        _fill(canvas, armour, (max(20, column - 1), 20 + row, 2, 1), look.strap, 15 + row)
    _fill(canvas, armour, (20, 30, 8, 1), look.strap, 27)
    _box(canvas, armour, (40, 16), (4, 12, 4), {"side": look.arm}, 31)
    _fill(canvas, armour, (40, 27, 16, 4), look.bracer, 33)
    _fill(canvas, armour, (40, 20, 16, 1), look.plate, 35)
    _box(canvas, armour, (0, 16), (4, 12, 4), {"side": look.boot, "up": look.boot}, 41)
    canvas[20:26, 0:16, 3] = 0.0
    _fill(canvas, armour, (0, 26, 16, 1), look.toe, 43)
    _fill(canvas, armour, (4, 30, 4, 2), look.toe, 45)
    return canvas


def layer_2(armour: ArmourSet) -> np.ndarray:
    """Leggings: the hips (body at 16,16, lower rows) and legs (0,16, upper rows), belt and knee plates."""
    look = LOOKS[armour.id]
    canvas = np.zeros((32, 64, 4), dtype=np.float32)
    _box(canvas, armour, (16, 16), (8, 12, 4), {"side": look.legs}, 51)
    canvas[16:27, 16:40, 3] = 0.0
    _fill(canvas, armour, (16, 27, 24, 2), look.belt, 53)
    _box(canvas, armour, (0, 16), (4, 12, 4), {"side": look.legs}, 61)
    canvas[29:32, 0:16, 3] = 0.0
    canvas[16:20, 8:12, 3] = 0.0
    _fill(canvas, armour, (4, 25, 4, 2), look.knee, 63)
    _fill(canvas, armour, (0, 22, 16, 1), look.belt, 65)
    return canvas


def write(target: Path = TARGET) -> list[str]:
    """Writes both layers of every set; returns a line per file."""
    target.mkdir(parents=True, exist_ok=True)
    report = []
    for armour in SETS:
        for index, layer in ((1, layer_1(armour)), (2, layer_2(armour))):
            path = target / f"{armour.id}_layer_{index}.png"
            pixels = np.round(np.clip(layer, 0.0, 1.0) * 255.0).astype(np.uint8)
            Image.fromarray(pixels, "RGBA").save(path, optimize=True)
            report.append(path.name)
    return report


def main() -> None:
    """Command line entry point."""
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--target", type=Path, default=TARGET)
    args = parser.parse_args()
    for line in write(args.target):
        print(line)


if __name__ == "__main__":
    main()
