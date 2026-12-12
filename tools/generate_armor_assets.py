#!/usr/bin/env python3
"""Generate the plain assets of the summoner armour: flat armour layers, item models and recipes.

The armour as worn (models, textures, animations, effects) and its item icons are made by ``tools/summoner_armor``
(``python3 -m tools.summoner_armor.build`` and ``.icons``); this script keeps what the game still needs besides:

* ``assets/bubblegun/textures/models/armor/<tier>_layer_1.png`` / ``_layer_2.png``: the armour material's flat
  layers (64x32), which the game falls back to if the models are missing;
* ``assets/bubblegun/models/item/<tier>_<piece>.json``: item models using the icons;
* ``data/bubblegun/recipe/<tier>_<piece>.json``: crafting recipes in the usual armour shapes.

Usage:
    python3 tools/generate_armor_assets.py [--resources DIR]
"""

from __future__ import annotations

import argparse
import json
import math
import sys
from dataclasses import dataclass
from pathlib import Path

import art_style
from generate_textures import (
    WHITE,
    Canvas,
    Palette,
    Pixels,
    TOY_BUBBLE_OUTLINE,
    TextureCanvas,
    encode_png,
    lerp_color,
    paint_box,
    paint_face_rect,
    toy_rim_tint,
)

DEFAULT_RESOURCES = Path("src/main/resources")
MOD_ID = "bubblegun"
PIECES = ("helmet", "chestplate", "leggings", "boots")
ARMOR_TEXTURE_WIDTH = 64
ARMOR_TEXTURE_HEIGHT = 32


@dataclass(frozen=True)
class Tier:
    """One armour set: its id, crafting material and colours (main parts, trim, bubble tint, gems)."""

    id: str
    material: str
    main: Palette
    trim: Palette
    bubble: tuple[int, int, int]
    gem: Palette


# Rarity colours run through the sets, from the first to the top one: common (natural linen and steel),
# uncommon (green), rare (sapphire blue), epic (violet) and legendary (midnight with gold and amber).
GOLD: Palette = ((255, 240, 170, 255), (226, 170, 60, 255), (160, 104, 28, 255), (76, 42, 10, 255))
SILVER: Palette = ((240, 244, 250, 255), (186, 196, 212, 255), (122, 132, 152, 255), (52, 58, 74, 255))
STEEL_TRIM: Palette = ((230, 236, 242, 255), (166, 176, 190, 255), (108, 118, 134, 255), (48, 54, 68, 255))
BRASS_TRIM: Palette = ((255, 236, 170, 255), (210, 160, 70, 255), (142, 94, 34, 255), (66, 38, 12, 255))
TIERS = (
    Tier("foam", "minecraft:slime_ball",
         ((246, 240, 226, 255), (214, 204, 184, 255), (160, 148, 128, 255), (80, 72, 60, 255)),
         STEEL_TRIM,
         (240, 248, 255),
         ((240, 246, 250, 235), (200, 214, 226, 215), (140, 156, 176, 220), (70, 84, 104, 230))),
    Tier("jelly", "minecraft:amethyst_shard",
         ((176, 222, 170, 255), (84, 150, 96, 255), (44, 96, 60, 255), (20, 48, 30, 255)),
         BRASS_TRIM,
         (210, 255, 225),
         ((200, 255, 210, 235), (70, 210, 120, 215), (30, 140, 80, 220), (10, 70, 40, 230))),
    Tier("pearl", "minecraft:prismarine_shard",
         ((170, 206, 255, 255), (56, 110, 200, 255), (30, 62, 140, 255), (12, 28, 72, 255)),
         SILVER,
         (225, 235, 255),
         ((210, 250, 255, 240), (110, 200, 240, 220), (50, 130, 200, 225), (20, 60, 120, 235))),
    Tier("rainbow", "minecraft:diamond",
         ((214, 180, 250, 255), (124, 72, 196, 255), (74, 38, 130, 255), (34, 14, 66, 255)),
         SILVER,
         (235, 220, 255),
         ((255, 220, 250, 240), (220, 120, 230, 220), (150, 60, 170, 225), (70, 20, 90, 235))),
    Tier("bubble_king", "minecraft:echo_shard",
         ((150, 150, 220, 255), (52, 48, 120, 255), (30, 26, 76, 255), (12, 10, 36, 255)),
         GOLD,
         (255, 235, 170),
         ((255, 240, 180, 245), (255, 180, 60, 230), (200, 110, 20, 235), (110, 50, 8, 240))),
)

BOOT_LEATHER: Palette = ((170, 124, 90, 255), (116, 78, 52, 255), (76, 48, 30, 255), (36, 20, 12, 255))

# Box texture positions of the vanilla biped armour model (64x32).
HEAD_BOX = (0, 0, (8, 8, 8))
BODY_BOX = (16, 16, (8, 12, 4))
ARM_BOX = (40, 16, (4, 12, 4))
LEG_BOX = (0, 16, (4, 12, 4))

RECIPE_PATTERNS = {
    "helmet": ["XXX", "X X"],
    "chestplate": ["X X", "XXX", "XXX"],
    "leggings": ["XXX", "X X", "X X"],
    "boots": ["X X", "X X"],
}


def box_faces(u: int, v: int, size: tuple[int, int, int]) -> dict[str, tuple[int, int, int, int]]:
    """Texture rectangles (left, top, width, height) of the six faces of a model box."""
    width, height, depth = size
    return {
        "top": (u + depth, v, width, depth),
        "bottom": (u + depth + width, v, width, depth),
        "side_a": (u, v + depth, depth, height),
        "front": (u + depth, v + depth, width, height),
        "side_b": (u + depth + width, v + depth, depth, height),
        "back": (u + 2 * depth + width, v + depth, width, height),
    }


def paint_side_rows(canvas: TextureCanvas, box: tuple[int, int, tuple[int, int, int]], first_row: int,
                    last_row: int, palette: Palette, finish: str | None = None) -> None:
    """Paint rows first..last (inclusive, from the top) of the four side faces of a box, like a band around it."""
    u, v, size = box
    for name, (left, top, width, height) in box_faces(u, v, size).items():
        if name in ("top", "bottom"):
            continue
        rows = min(last_row, height - 1) - first_row + 1
        if rows > 0:
            paint_face_rect(canvas, left, top + first_row, width, rows, palette, finish)


def build_layer_1(tier: Tier) -> Pixels:
    """Robe (chestplate) and leather boots (the helmet slot stays empty: the bubble hat is drawn separately)."""
    canvas = TextureCanvas(ARMOR_TEXTURE_WIDTH, ARMOR_TEXTURE_HEIGHT)
    u, v, size = BODY_BOX
    # A mage's robe: woven cloth with metal-trimmed shoulders and cuffs and an embroidered front opening.
    paint_box(canvas, u, v, size, tier.main, "rubber")
    paint_box(canvas, *ARM_BOX[:2], ARM_BOX[2], tier.main, "rubber")
    paint_side_rows(canvas, ARM_BOX, 0, 2, tier.trim, "metal")
    paint_side_rows(canvas, ARM_BOX, 10, 11, tier.trim, "metal")
    left, top, width, height = box_faces(u, v, size)["front"]
    paint_face_rect(canvas, left + width // 2 - 1, top + 7, 2, height - 7, tier.trim, "plastic")
    scale = canvas.scale
    cx, cy, radius = (left + width / 2) * scale, (top + 4.5) * scale, 2.6 * scale
    for ty in range(top * scale, (top + height) * scale):
        for tx in range(left * scale, (left + width) * scale):
            distance = math.hypot(tx + 0.5 - cx, ty + 0.5 - cy)
            angle = math.atan2(ty + 0.5 - cy, tx + 0.5 - cx)
            if radius - 0.6 * scale < distance <= radius:
                rim = art_style.mix(tier.trim[0], tier.trim[2], 0.5 + 0.5 * math.sin(angle))
                canvas.set_texel(tx, ty, tier.trim[3] if distance > radius - 0.25 * scale else rim)
            elif distance <= radius - 0.6 * scale:
                inside = canvas.pixels[ty][tx]
                glint = math.hypot(tx + 0.5 - (cx - radius * 0.35), ty + 0.5 - (cy - radius * 0.35)) < scale * 0.6
                canvas.set_texel(tx, ty, WHITE if glint else lerp_color(inside, (230, 250, 255, 255), 0.35))
    # Boots: the lower rows of the legs with a trim cuff, and the soles.
    paint_side_rows(canvas, LEG_BOX, 8, 11, BOOT_LEATHER, "rubber")
    paint_side_rows(canvas, LEG_BOX, 8, 8, tier.trim, "metal")
    lu, lv, lsize = LEG_BOX
    sole = box_faces(lu, lv, lsize)["bottom"]
    paint_face_rect(canvas, *sole, tier.trim, "metal")
    return canvas.pixels


def build_layer_2(tier: Tier) -> Pixels:
    """Leggings: cloth legs down to the boots, and a leather belt with a metal band and a gem buckle."""
    canvas = TextureCanvas(ARMOR_TEXTURE_WIDTH, ARMOR_TEXTURE_HEIGHT)
    paint_side_rows(canvas, LEG_BOX, 0, 8, tier.main, "rubber")
    paint_side_rows(canvas, BODY_BOX, 9, 11, BOOT_LEATHER, "rubber")
    paint_side_rows(canvas, BODY_BOX, 10, 10, tier.trim, "metal")
    # A gem set in the belt buckle.
    left, top, width, _height = box_faces(*BODY_BOX[:2], BODY_BOX[2])["front"]
    paint_face_rect(canvas, left + width // 2 - 1, top + 9, 2, 3, tier.trim, "metal")
    canvas.dot(left + width // 2 - 1, top + 10, tier.gem[1])
    canvas.dot(left + width // 2, top + 10, tier.gem[0])
    return canvas.pixels


# Gem pixels on the item icons, per piece: where the set's material shows on the icon.
ICON_GEMS: dict[str, tuple[tuple[int, int], ...]] = {
    "helmet": ((4, 11), (8, 12), (11, 11), (6, 11)),
    "chestplate": ((3, 3), (12, 3), (7, 8), (9, 11), (5, 6), (10, 7)),
    "leggings": ((4, 5), (11, 7), (5, 9), (10, 3), (4, 11)),
    "boots": ((3, 7), (11, 9), (2, 10), (12, 11)),
}


def item_model(tier: Tier, piece: str) -> dict[str, object]:
    """Flat item model using the icon."""
    return {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD_ID}:item/{tier.id}_{piece}"}}


def recipe(tier: Tier, piece: str) -> dict[str, object]:
    """Shaped recipe in the usual armour shape, made of the set's material."""
    return {
        "type": "minecraft:crafting_shaped",
        "category": "equipment",
        "pattern": RECIPE_PATTERNS[piece],
        "key": {"X": {"item": tier.material}},
        "result": {"id": f"{MOD_ID}:{tier.id}_{piece}", "count": 1},
    }


def write_png(path: Path, pixels: Pixels) -> None:
    """Write pixels as a PNG, creating folders as needed."""
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(encode_png(pixels))


def write_json(path: Path, data: dict[str, object]) -> None:
    """Write pretty JSON, creating folders as needed."""
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate the summoner armour assets.")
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
        for tier in TIERS:
            armor = assets / "textures" / "models" / "armor"
            write_png(armor / f"{tier.id}_layer_1.png", build_layer_1(tier))
            write_png(armor / f"{tier.id}_layer_2.png", build_layer_2(tier))
            written += 2
            for piece in PIECES:
                write_json(assets / "models" / "item" / f"{tier.id}_{piece}.json", item_model(tier, piece))
                write_json(data / "recipe" / f"{tier.id}_{piece}.json", recipe(tier, piece))
                written += 2
        print(f"wrote {written} files")
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
