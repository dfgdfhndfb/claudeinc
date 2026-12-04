#!/usr/bin/env python3
"""Generate the assets of the warrior armour: worn textures, item icons, item models and recipes.

Five sets (``WARRIOR_TIERS``, the same ids as WarriorArmorTier.java). Unlike the soft, bubbly summoner armour,
the warrior is a heavy foam knight: riveted metal plates with seams, a closed great helm with a visor slit, and
soap-coloured accents. The big 3D parts (pauldrons, crest, horns, foam tank, sabatons...) are made by
``tools/generate_armor_decor.py``.

Files written below the resources root:

* ``assets/bubblegun/textures/models/armor/<tier>_layer_1.png`` / ``_layer_2.png``: armour on the body (64x32);
* ``assets/bubblegun/textures/item/<tier>_<piece>.png`` and ``models/item/<tier>_<piece>.json``: item icons;
* ``data/bubblegun/recipe/<tier>_<piece>.json``: crafting recipes in the usual armour shapes.

Usage:
    python3 tools/generate_warrior_armor.py [--resources DIR]
"""

from __future__ import annotations

import argparse
import sys
from dataclasses import dataclass
from pathlib import Path

from generate_armor_assets import (
    ARM_BOX,
    ARMOR_TEXTURE_HEIGHT,
    ARMOR_TEXTURE_WIDTH,
    BODY_BOX,
    HEAD_BOX,
    ICON_SIZE,
    LEG_BOX,
    MOD_ID,
    PIECES,
    RECIPE_PATTERNS,
    box_faces,
    item_model,
    write_json,
    write_png,
)
import art_style
from generate_textures import Canvas, Palette, Pixels, TextureCanvas, lerp_color, paint_face_rect

DEFAULT_RESOURCES = Path("src/main/resources")


@dataclass(frozen=True)
class WarriorTier:
    """One warrior set: id, crafting material and colours (plates, trim metal, soap accent, dark straps, foam)."""

    id: str
    material: str
    plate: Palette
    trim: Palette
    accent: Palette
    dark: Palette
    foam: tuple[int, int, int]


# Rarity colours run through the sets, from the first to the top one: common (plain steel and leather),
# uncommon (bronze with green verdigris), rare (blued steel), epic (violet steel) and legendary (blackened steel
# with gold and amber).
STEEL: Palette = ((236, 242, 248, 255), (176, 188, 202, 255), (116, 128, 146, 255), (52, 58, 72, 255))
IRON: Palette = ((210, 214, 220, 255), (138, 144, 156, 255), (88, 94, 108, 255), (40, 44, 54, 255))
LEATHER: Palette = ((170, 120, 90, 255), (120, 80, 56, 255), (84, 54, 38, 255), (44, 26, 18, 255))
GOLD: Palette = ((255, 240, 170, 255), (226, 170, 60, 255), (160, 104, 28, 255), (76, 42, 10, 255))

WARRIOR_TIERS = (
    WarriorTier("foam_squire", "minecraft:iron_ingot",
                STEEL,
                IRON,
                ((236, 244, 248, 255), (196, 214, 224, 255), (136, 160, 178, 255), (66, 86, 104, 255)),
                LEATHER,
                (245, 252, 255)),
    WarriorTier("brass_froth", "minecraft:copper_ingot",
                ((240, 204, 160, 255), (180, 124, 72, 255), (118, 74, 40, 255), (56, 30, 14, 255)),
                ((196, 240, 214, 255), (96, 170, 140, 255), (50, 110, 90, 255), (20, 56, 44, 255)),
                ((200, 255, 210, 255), (70, 210, 120, 255), (30, 140, 80, 255), (10, 70, 40, 255)),
                LEATHER,
                (250, 248, 236)),
    WarriorTier("geyser_guard", "minecraft:gold_ingot",
                ((206, 224, 250, 255), (96, 136, 204, 255), (52, 78, 142, 255), (20, 32, 70, 255)),
                STEEL,
                ((214, 250, 255, 255), (110, 210, 250, 255), (50, 140, 210, 255), (20, 70, 130, 255)),
                ((96, 104, 136, 255), (56, 62, 92, 255), (34, 38, 62, 255), (16, 18, 32, 255)),
                (240, 250, 255)),
    WarriorTier("diamond_surge", "minecraft:diamond",
                ((222, 204, 250, 255), (134, 98, 204, 255), (82, 56, 142, 255), (36, 22, 72, 255)),
                STEEL,
                ((240, 255, 255, 255), (130, 236, 240, 255), (60, 170, 200, 255), (20, 80, 110, 255)),
                ((96, 84, 130, 255), (60, 50, 90, 255), (38, 30, 60, 255), (18, 12, 32, 255)),
                (236, 240, 255)),
    WarriorTier("tsunami_lord", "minecraft:netherite_ingot",
                ((140, 130, 150, 255), (84, 76, 94, 255), (54, 48, 62, 255), (24, 20, 30, 255)),
                GOLD,
                ((255, 240, 180, 255), (255, 180, 60, 255), (200, 110, 20, 255), (110, 50, 8, 255)),
                ((70, 60, 80, 255), (44, 36, 52, 255), (28, 22, 34, 255), (12, 10, 16, 255)),
                (255, 244, 220)),
)

# Item icon silhouettes: '#' plates, '+' trim, '*' soap accent, '-' dark, '.' empty.
ICONS: dict[str, tuple[str, ...]] = {
    "helmet": (
        "................",
        ".......**.......",
        "......****......",
        "....+######+....",
        "...+########+...",
        "..+##########+..",
        "..###########...",
        "..##--------##..",
        "..###########...",
        "..####+#+####...",
        "..####+#+####...",
        "...##########...",
        "....########....",
        "................",
        "................",
        "................",
    ),
    "chestplate": (
        "................",
        ".++++......++++.",
        "+####+....+####+",
        "+#####----#####+",
        ".+####----####+.",
        "..+##########+..",
        "....##+**+##....",
        "....##+**+##....",
        "....##++++##....",
        "....########....",
        "....--------....",
        "....########....",
        "....##.##.##....",
        "................",
        "................",
        "................",
    ),
    "leggings": (
        "................",
        "..++++++++++++..",
        "..------------..",
        "..###++++++###..",
        "..####....####..",
        "..####....####..",
        "..#**#....#**#..",
        "..####....####..",
        "..####....####..",
        "..####....####..",
        "..####....####..",
        "..++++....++++..",
        "................",
        "................",
        "................",
        "................",
    ),
    "boots": (
        "................",
        "................",
        "................",
        "................",
        "..++++.....++++.",
        "..####.....####.",
        "..####.....####.",
        "..#**#.....#**#.",
        "..####.....####.",
        ".#####....#####.",
        "######...######.",
        "++++++...++++++.",
        "................",
        "................",
        "................",
        "................",
    ),
}


def paint_plates(canvas: TextureCanvas, left: int, top: int, width: int, height: int, tier: WarriorTier) -> None:
    """A plated face: painted metal with a seam across it and rivets in the corners."""
    paint_face_rect(canvas, left, top, width, height, tier.plate, "metal", ("seam", "rivets"), left + top)


def paint_box_plates(canvas: TextureCanvas, box: tuple[int, int, tuple[int, int, int]], tier: WarriorTier) -> None:
    """Every face of a box as riveted plates."""
    u, v, size = box
    for left, top, width, height in box_faces(u, v, size).values():
        if width > 0 and height > 0:
            paint_plates(canvas, left, top, width, height, tier)


def band(canvas: TextureCanvas, box: tuple[int, int, tuple[int, int, int]], first_row: int, last_row: int,
         palette: Palette, finish: str | None = None) -> None:
    """Rows first..last (inclusive) of the four side faces of a box, painted as a band around it."""
    u, v, size = box
    for name, (left, top, width, height) in box_faces(u, v, size).items():
        if name in ("top", "bottom"):
            continue
        rows = min(last_row, height - 1) - first_row + 1
        if rows > 0:
            paint_face_rect(canvas, left, top + first_row, width, rows, palette, finish)


def build_layer_1(tier: WarriorTier) -> Pixels:
    """Great helm, chestplate with arms, and boots."""
    canvas = TextureCanvas(ARMOR_TEXTURE_WIDTH, ARMOR_TEXTURE_HEIGHT)
    # Great helm: plates all round, a dark visor slit and breathing holes on the front, a trim brow band.
    paint_box_plates(canvas, HEAD_BOX, tier)
    band(canvas, HEAD_BOX, 0, 1, tier.trim, "metal")
    front = box_faces(*HEAD_BOX[:2], HEAD_BOX[2])["front"]
    left, top, width, _height = front
    for x in range(1, width - 1):
        canvas.set(left + x, top + 3, tier.dark[3])
    for x, y in ((2, 5), (5, 5), (2, 6), (5, 6)):
        canvas.dot(left + x, top + y, tier.dark[3])
    canvas.set(left + width // 2 - 1, top + 2, tier.accent[1])
    canvas.set(left + width // 2, top + 2, tier.accent[1])
    # Chest and arms: plates, a dark strap across the chest, trim shoulders, a soap emblem.
    paint_box_plates(canvas, BODY_BOX, tier)
    paint_box_plates(canvas, ARM_BOX, tier)
    band(canvas, ARM_BOX, 0, 2, tier.trim, "metal")
    band(canvas, ARM_BOX, 9, 10, tier.dark)
    body_front = box_faces(*BODY_BOX[:2], BODY_BOX[2])["front"]
    left, top, width, height = body_front
    for i in range(min(width, height)):
        canvas.set(left + i, top + i, tier.dark[1])
    canvas.set(left + width // 2 - 1, top + 5, tier.accent[0])
    canvas.set(left + width // 2, top + 5, tier.accent[1])
    canvas.set(left + width // 2 - 1, top + 6, tier.accent[1])
    canvas.set(left + width // 2, top + 6, tier.accent[2])
    # Boots: plated lower legs with a trim top and dark soles.
    band(canvas, LEG_BOX, 7, 11, tier.plate, "metal")
    band(canvas, LEG_BOX, 7, 7, tier.trim, "metal")
    band(canvas, LEG_BOX, 11, 11, tier.dark)
    sole = box_faces(*LEG_BOX[:2], LEG_BOX[2])["bottom"]
    paint_face_rect(canvas, *sole, tier.dark)
    return canvas.pixels


def build_layer_2(tier: WarriorTier) -> Pixels:
    """Leggings: plated legs down to the boots, a dark belt with a trim buckle row."""
    canvas = TextureCanvas(ARMOR_TEXTURE_WIDTH, ARMOR_TEXTURE_HEIGHT)
    band(canvas, LEG_BOX, 0, 7, tier.plate, "metal")
    band(canvas, LEG_BOX, 3, 3, tier.trim, "metal")
    band(canvas, BODY_BOX, 9, 11, tier.dark)
    band(canvas, BODY_BOX, 10, 10, tier.trim, "metal")
    return canvas.pixels


def build_icon(tier: WarriorTier, piece: str) -> Pixels:
    """Item icon: the piece's silhouette in the set's colours, shaded from the top left, with an outline."""
    canvas = Canvas(ICON_SIZE)
    palettes = {"#": tier.plate, "+": tier.trim, "*": tier.accent, "-": tier.dark}
    for y, row in enumerate(ICONS[piece]):
        for x, cell in enumerate(row):
            if cell == ".":
                continue
            palette = palettes[cell]
            canvas.set(x, y, lerp_color(palette[0], palette[2], (x + y) / (2 * ICON_SIZE)))
    canvas.add_outline(tier.plate[3])
    return art_style.hd_icon(canvas.pixels)


def recipe(tier: WarriorTier, piece: str) -> dict[str, object]:
    """Shaped recipe in the usual armour shape, made of the set's material."""
    return {
        "type": "minecraft:crafting_shaped",
        "category": "equipment",
        "pattern": RECIPE_PATTERNS[piece],
        "key": {"X": {"item": tier.material}},
        "result": {"id": f"{MOD_ID}:{tier.id}_{piece}", "count": 1},
    }


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate the warrior armour assets.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    assets = args.resources / "assets" / MOD_ID
    data = args.resources / "data" / MOD_ID
    try:
        written = 0
        for tier in WARRIOR_TIERS:
            armor = assets / "textures" / "models" / "armor"
            write_png(armor / f"{tier.id}_layer_1.png", build_layer_1(tier))
            write_png(armor / f"{tier.id}_layer_2.png", build_layer_2(tier))
            written += 2
            for piece in PIECES:
                write_png(assets / "textures" / "item" / f"{tier.id}_{piece}.png", build_icon(tier, piece))
                write_json(assets / "models" / "item" / f"{tier.id}_{piece}.json", item_model(tier, piece))
                write_json(data / "recipe" / f"{tier.id}_{piece}.json", recipe(tier, piece))
                written += 3
        print(f"wrote {written} files")
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
