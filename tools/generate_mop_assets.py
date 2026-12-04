#!/usr/bin/env python3
"""Generate the handle model of the Bubble Mop Spear and its textures.

The mop is drawn in code (MopItemRenderer.java): the handle is a box model built from
``assets/bubblegun/item_models/bubble_mop.json`` written here, and the mop head is made of simulated fibers.
The handle lies along -z (towards the mop head) with the hand's grip at the origin; units are model pixels.

* group ``handle``: a wooden polearm shaft with a leather grip between brass rings, steel clamps, a butt cap
  with a spike, a steel head socket with side lugs and a brass ring, turquoise inlays and rune plates;
* group ``glass``: small glass reservoirs of soap in the pole and the crystal by the ring (drawn see-through);
* group ``glow``: thin glowing lines along the pole (drawn full bright).

Textures: ``textures/item/bubble_mop_model.png`` and the worn look ``bubble_mop_model_worn.png`` (scratched,
cracked, dull); the inventory icon is drawn by the same code.

Usage:
    python3 tools/generate_mop_assets.py [--resources DIR]
"""

from __future__ import annotations

import argparse
import random
import sys
from pathlib import Path

from generate_armor_assets import MOD_ID, write_json, write_png
from generate_armor_decor import Box, faces, model_json, pack
from generate_textures import Palette, Pixels, TextureCanvas, lerp_color, paint_face_rect

DEFAULT_RESOURCES = Path("src/main/resources")

WOOD: Palette = ((214, 168, 112, 255), (168, 118, 70, 255), (120, 80, 44, 255), (70, 44, 22, 255))
WRAP: Palette = ((176, 128, 90, 255), (112, 72, 46, 255), (70, 42, 26, 255), (32, 18, 10, 255))
METAL: Palette = ((236, 242, 250, 255), (160, 176, 198, 255), (96, 110, 136, 255), (40, 46, 64, 255))
BRASS: Palette = ((255, 238, 170, 255), (214, 162, 66, 255), (146, 96, 32, 255), (66, 38, 12, 255))
INLAY: Palette = ((205, 255, 250, 255), (113, 229, 232, 255), (50, 160, 170, 255), (20, 84, 96, 255))
RUNE: Palette = ((236, 230, 255, 255), (188, 168, 255, 255), (120, 100, 210, 255), (60, 44, 120, 255))
GLASS: Palette = ((240, 250, 255, 200), (200, 236, 255, 90), (150, 205, 235, 150), (120, 180, 220, 200))
LIQUID: Palette = ((190, 250, 255, 235), (90, 210, 250, 215), (50, 140, 225, 230), (40, 110, 200, 235))
CRYSTAL: Palette = ((235, 255, 255, 230), (150, 245, 250, 200), (80, 200, 220, 210), (40, 120, 150, 230))
GLOW: Palette = ((220, 255, 255, 255), (140, 245, 255, 255), (90, 220, 245, 255), (60, 190, 230, 255))

PALETTES = {"main": WOOD, "dark": WRAP, "trim": METAL, "gem": INLAY, "film": GLASS, "foam": LIQUID,
            "brass": BRASS}
# The decor Box type only knows the decor materials, so the mop reuses them:
# main = wood, dark = leather grip wrap, trim = steel, brass = brass fittings, gem = turquoise inlay / glow /
# crystal (by group), film = glass, foam = soap inside the glass.


def mop_boxes() -> list[Box]:
    """The handle, from the butt (+z) to the mop head socket (-z)."""
    return [
        # Pole, leather grip wrap with brass rings, butt cap and a steel butt spike.
        Box("handle", "main", (-1.0, -1.0, -32.0), (2, 2, 39), inflate=-0.2),
        Box("handle", "dark", (-1.0, -1.0, -3.0), (2, 2, 6)),
        Box("handle", "brass", (-1.0, -1.0, -3.5), (2, 2, 1), inflate=0.12),
        Box("handle", "brass", (-1.0, -1.0, 2.5), (2, 2, 1), inflate=0.12),
        Box("handle", "trim", (-1.0, -1.0, 6.5), (2, 2, 2), inflate=0.15),
        Box("handle", "trim", (-0.5, -0.5, 8.5), (1, 1, 2), inflate=0.05),
        # Blue clamps with turquoise inlays between them, and rune plates.
        Box("handle", "trim", (-1.0, -1.0, -10.0), (2, 2, 1), inflate=0.2),
        Box("handle", "trim", (-1.0, -1.0, -21.0), (2, 2, 1), inflate=0.2),
        Box("handle", "trim", (-1.0, -1.0, -28.0), (2, 2, 1), inflate=0.2),
        # Inlays stand a little proud of the pole (never in its surface, which would flicker).
        Box("handle", "gem", (-0.5, -1.2, -20.0), (1, 1, 9), inflate=-0.2),
        Box("handle", "gem", (-0.5, 0.2, -20.0), (1, 1, 9), inflate=-0.2),
        Box("handle", "gem", (-1.2, -0.5, -27.0), (1, 1, 5), inflate=-0.2),
        # Head socket, the brass ring holding the fibers, and the side lugs of a winged spear.
        Box("handle", "trim", (-2.0, -2.0, -33.0), (4, 4, 2), inflate=-0.1),
        Box("handle", "brass", (-2.0, -2.0, -35.0), (4, 4, 2), inflate=0.15),
        Box("handle", "trim", (-4.0, -0.5, -32.5), (2, 1, 1), (0.0, 0.0, -32.0), (0.0, 0.0, 0.0)),
        Box("handle", "trim", (2.0, -0.5, -32.5), (2, 1, 1), (0.0, 0.0, -32.0), (0.0, 0.0, 0.0)),
        # Glass reservoirs of soap in the pole, and the crystal on the ring.
        Box("glass", "film", (-1.0, -1.0, -16.5), (2, 2, 4), inflate=0.35),
        Box("glass", "foam", (-1.0, -1.0, -16.0), (2, 2, 3), inflate=-0.1),
        Box("glass", "film", (-1.0, -1.0, -6.5), (2, 2, 2), inflate=0.3),
        Box("glass", "foam", (-1.0, -1.0, -6.2), (2, 2, 1), inflate=0.0),
        Box("glass", "gem", (-0.7, -3.5, -34.7), (1, 2, 1), (0.0, -2.5, -34.2), (0.0, 0.0, 45.0), inflate=0.15),
        # Thin glowing lines along the pole.
        Box("glow", "gem", (-0.5, 0.25, -26.0), (1, 1, 14), inflate=-0.35),
        Box("glow", "gem", (0.25, -0.5, -9.0), (1, 1, 8), inflate=-0.35),
    ]


def paint_wood(canvas: TextureCanvas, left: int, top: int, width: int, height: int, worn: bool,
               rng: random.Random) -> None:
    """Painted wood with clean grain and a few scratches; the worn look adds cracks and greys it."""
    paint_face_rect(canvas, left, top, width, height, WOOD, "wood")
    scratches = 6 if worn else 2
    for _ in range(scratches * max(1, (width * height) // 60)):
        x = rng.randrange(width)
        y = rng.randrange(height)
        canvas.dot(left + x, top + y, WOOD[0])
    if worn:
        for _ in range(max(1, (width * height) // 40)):
            x = rng.randrange(width)
            y = rng.randrange(max(1, height - 3))
            for step in range(3):
                if y + step < height:
                    canvas.dot(left + x, top + y + step, WOOD[3])
        canvas.tint(left, top, width, height, (120, 112, 100, 255), 0.3)


def paint_runes(canvas: TextureCanvas, left: int, top: int, width: int, height: int) -> None:
    """Turquoise inlay with little violet rune marks along it."""
    paint_face_rect(canvas, left, top, width, height, INLAY, "gem")
    for y in range(1, height - 1, 3):
        for x in range(width):
            if (x + y) % 2 == 0:
                canvas.dot(left + x, top + y, RUNE[1])


def build_texture(placed: list, worn: bool) -> Pixels:
    """The handle texture (normal or worn), every box painted in its material."""
    canvas = TextureCanvas(128, 128)
    rng = random.Random(7 if worn else 3)
    for item in placed:
        for left, top, width, height in faces(item.u, item.v, item.box.size):
            material = item.box.material
            if material == "main":
                paint_wood(canvas, left, top, width, height, worn, rng)
            elif material == "gem" and item.box.group == "handle":
                paint_runes(canvas, left, top, width, height)
            elif material == "gem" and item.box.group == "glow":
                paint_face_rect(canvas, left, top, width, height, GLOW, "glass")
            elif material == "gem":
                paint_face_rect(canvas, left, top, width, height, CRYSTAL, "gem")
            else:
                palette = PALETTES[material]
                if worn and material == "trim":
                    palette = tuple(lerp_color(c, (120, 130, 140, 255), 0.35) for c in palette)
                finish = {"trim": "metal", "brass": "metal", "film": "glass", "foam": "glass",
                          "dark": "rubber"}.get(material, "plastic")
                paint_face_rect(canvas, left, top, width, height, palette, finish)
    return canvas.pixels


def item_model() -> dict[str, object]:
    """The item model: drawn by code (builtin), with the hand positions of the gun so the grip sits in the fist."""
    return {
        "parent": "minecraft:builtin/entity",
        "gui_light": "front",
        "textures": {"particle": f"{MOD_ID}:item/bubble_mop_model"},
        "display": {
            "thirdperson_righthand": {"rotation": [90, 0, 0], "translation": [0, 1.35, 1.6], "scale": [1, 1, 1]},
            "thirdperson_lefthand": {"rotation": [90, 0, 0], "translation": [0, 1.35, 1.6], "scale": [1, 1, 1]},
            "firstperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
            "firstperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
            "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
            "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
        },
    }


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate the Bubble Mop Spear handle model and textures.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    assets = args.resources / "assets" / MOD_ID
    try:
        placed = pack(mop_boxes())
        geometry = model_json(placed)
        geometry["texture_width"] = 128
        geometry["texture_height"] = 128
        write_json(assets / "item_models" / "bubble_mop.json", geometry)
        write_png(assets / "textures" / "item" / "bubble_mop_model.png", build_texture(placed, worn=False))
        write_png(assets / "textures" / "item" / "bubble_mop_model_worn.png", build_texture(placed, worn=True))
        write_json(assets / "models" / "item" / "bubble_mop.json", item_model())
        print("wrote 4 files")
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
