#!/usr/bin/env python3
"""Generate the assets of the summoner armour: worn textures, bubble hats, item icons, item models and recipes.

Five sets (``TIERS``, the same ids as SummonerArmorTier.java), each in the cartoon style of the mod:
every face gets a gradient, a bevel and a dark outline. The helmet is a bubble hat drawn by
BubbleHatFeatureRenderer, so its worn texture only paints the band.

Files written below the resources root:

* ``assets/bubblegun/textures/models/armor/<tier>_layer_1.png`` / ``_layer_2.png``: armour on the body (64x32);
* ``assets/bubblegun/textures/models/armor/<tier>_bubble_hat.png``: the bubble hat (128x64, see BubbleHatModel);
* ``assets/bubblegun/textures/models/armor/<tier>_inlay.png``: shading of the 3D inlays (see ArmorInlayModel);
* ``assets/bubblegun/textures/item/<tier>_<piece>.png`` and ``models/item/<tier>_<piece>.json``: item icons;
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

import pg3d_style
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
HAT_TEXTURE_WIDTH = 128
HAT_TEXTURE_HEIGHT = 64
ICON_SIZE = 16
HAT_FILM_ALPHA = 70
HAT_RIM_ALPHA = 225
INLAY_TEXTURE_WIDTH = 32
INLAY_TEXTURE_HEIGHT = 16


@dataclass(frozen=True)
class Tier:
    """One armour set: its id, crafting material and colours (main parts, trim, bubble tint, gems)."""

    id: str
    material: str
    main: Palette
    trim: Palette
    bubble: tuple[int, int, int]
    gem: Palette


GOLD: Palette = ((255, 248, 184, 255), (255, 212, 64, 255), (205, 135, 25, 255), (120, 70, 10, 255))
TIERS = (
    Tier("foam", "minecraft:slime_ball",
         ((255, 255, 255, 255), (236, 244, 250, 255), (190, 210, 228, 255), (90, 120, 150, 255)),
         ((210, 245, 255, 255), (140, 210, 245, 255), (80, 150, 205, 255), (40, 90, 140, 255)),
         (240, 250, 255),
         ((200, 255, 180, 230), (130, 220, 110, 205), (70, 160, 60, 215), (35, 95, 30, 230))),
    Tier("jelly", "minecraft:amethyst_shard",
         ((255, 214, 236, 255), (255, 150, 205, 255), (215, 90, 160, 255), (150, 40, 110, 255)),
         ((205, 255, 240, 255), (120, 230, 205, 255), (60, 170, 150, 255), (30, 110, 100, 255)),
         (255, 190, 225),
         ((230, 200, 255, 255), (170, 110, 230, 255), (110, 60, 170, 255), (60, 30, 100, 255))),
    Tier("pearl", "minecraft:prismarine_shard",
         ((255, 255, 250, 255), (238, 236, 246, 255), (196, 190, 220, 255), (110, 100, 150, 255)),
         ((255, 220, 240, 255), (240, 170, 215, 255), (190, 120, 175, 255), (120, 60, 110, 255)),
         (235, 230, 255),
         ((190, 255, 240, 255), (90, 190, 170, 255), (45, 120, 110, 255), (20, 70, 65, 255))),
    Tier("rainbow", "minecraft:diamond",
         ((200, 255, 245, 255), (110, 220, 230, 255), (60, 150, 190, 255), (30, 80, 120, 255)),
         ((255, 240, 180, 255), (255, 190, 90, 255), (220, 120, 60, 255), (130, 60, 30, 255)),
         (200, 240, 255),
         ((230, 255, 255, 255), (110, 235, 230, 255), (50, 170, 180, 255), (20, 90, 110, 255))),
    Tier("bubble_king", "minecraft:echo_shard",
         ((214, 180, 255, 255), (150, 100, 236, 255), (95, 58, 175, 255), (48, 26, 96, 255)),
         GOLD,
         (255, 235, 170),
         ((120, 255, 250, 255), (40, 150, 160, 255), (15, 60, 70, 255), (5, 25, 35, 255))),
)

# Box texture positions of the vanilla biped armour model (64x32).
HEAD_BOX = (0, 0, (8, 8, 8))
BODY_BOX = (16, 16, (8, 12, 4))
ARM_BOX = (40, 16, (4, 12, 4))
LEG_BOX = (0, 16, (4, 12, 4))

# Item icon silhouettes: '#' main colour, '+' trim, '.' empty. The helmet is the bubble hat.
ICONS: dict[str, tuple[str, ...]] = {
    "helmet": (
        "................",
        ".....######.....",
        "...##########...",
        "..############..",
        "..############..",
        ".##############.",
        ".##############.",
        ".##############.",
        "..############..",
        "..############..",
        "...##########...",
        "..++++++++++++..",
        "..++++++++++++..",
        "................",
        "................",
        "................",
    ),
    "chestplate": (
        "................",
        "..###......###..",
        ".#####....#####.",
        ".##############.",
        ".##############.",
        "..####++++####..",
        "....##+##+##....",
        "....########....",
        "....########....",
        "....########....",
        "....##++++##....",
        "....########....",
        "....########....",
        "................",
        "................",
        "................",
    ),
    "leggings": (
        "................",
        "...++++++++++...",
        "...##########...",
        "...##########...",
        "...####..####...",
        "...####..####...",
        "...####..####...",
        "...####..####...",
        "...####..####...",
        "...####..####...",
        "...####..####...",
        "...####..####...",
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
        "................",
        "..+++.....+++...",
        "..###.....###...",
        "..###.....###...",
        "..###.....###...",
        "..####....####..",
        ".#####...#####..",
        ".#####...#####..",
        "................",
        "................",
        "................",
        "................",
    ),
}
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
    """Chestplate and boots (and the helmet slot, left empty: the bubble hat is drawn separately)."""
    canvas = TextureCanvas(ARMOR_TEXTURE_WIDTH, ARMOR_TEXTURE_HEIGHT)
    u, v, size = BODY_BOX
    paint_box(canvas, u, v, size, tier.main)
    paint_box(canvas, *ARM_BOX[:2], ARM_BOX[2], tier.main)
    # A trim band at the shoulders of the arms, and a big bubble emblem on the chest front.
    paint_side_rows(canvas, ARM_BOX, 0, 2, tier.trim, "metal")
    left, top, width, height = box_faces(u, v, size)["front"]
    scale = canvas.scale
    cx, cy, radius = (left + width / 2) * scale, (top + 4.5) * scale, 2.6 * scale
    for ty in range(top * scale, (top + height) * scale):
        for tx in range(left * scale, (left + width) * scale):
            distance = math.hypot(tx + 0.5 - cx, ty + 0.5 - cy)
            angle = math.atan2(ty + 0.5 - cy, tx + 0.5 - cx)
            if radius - 0.6 * scale < distance <= radius:
                canvas.set_texel(tx, ty, (*TOY_BUBBLE_OUTLINE[:3], 255) if distance > radius - 0.25 * scale
                                 else pg3d_style.saturate((*toy_rim_tint(angle), 255)))
            elif distance <= radius - 0.6 * scale:
                inside = canvas.pixels[ty][tx]
                glint = math.hypot(tx + 0.5 - (cx - radius * 0.35), ty + 0.5 - (cy - radius * 0.35)) < scale * 0.6
                canvas.set_texel(tx, ty, WHITE if glint else lerp_color(inside, (230, 250, 255, 255), 0.35))
    # Boots: the lower rows of the legs with a trim cuff, and the soles.
    paint_side_rows(canvas, LEG_BOX, 8, 11, tier.main)
    paint_side_rows(canvas, LEG_BOX, 8, 8, tier.trim, "metal")
    lu, lv, lsize = LEG_BOX
    sole = box_faces(lu, lv, lsize)["bottom"]
    paint_face_rect(canvas, *sole, tier.trim, "metal")
    return canvas.pixels


def build_layer_2(tier: Tier) -> Pixels:
    """Leggings: the legs down to the boots, and a trim belt around the waist."""
    canvas = TextureCanvas(ARMOR_TEXTURE_WIDTH, ARMOR_TEXTURE_HEIGHT)
    paint_side_rows(canvas, LEG_BOX, 0, 8, tier.main)
    paint_side_rows(canvas, BODY_BOX, 9, 11, tier.trim, "metal")
    return canvas.pixels


# Gem pixels on the item icons, per piece: where the set's material shows on the icon.
ICON_GEMS: dict[str, tuple[tuple[int, int], ...]] = {
    "helmet": ((4, 11), (8, 12), (11, 11), (6, 11)),
    "chestplate": ((3, 3), (12, 3), (7, 8), (9, 11), (5, 6), (10, 7)),
    "leggings": ((4, 5), (11, 7), (5, 9), (10, 3), (4, 11)),
    "boots": ((3, 7), (11, 9), (2, 10), (12, 11)),
}


def build_inlay(tier: Tier) -> Pixels:
    """Shading of the 3D inlays (see ArmorInlayModel): every gem box reads the top-left corner, so the texture is
    a smooth painted gradient from the bright lit top faces to the deep shaded sides, with sparkles; it works
    for boxes of any small size."""
    canvas = TextureCanvas(INLAY_TEXTURE_WIDTH, INLAY_TEXTURE_HEIGHT)
    light, base, dark, outline = pg3d_style.vivid(tier.gem)
    total = INLAY_TEXTURE_HEIGHT * canvas.scale
    for ty in range(total):
        v = ty / canvas.scale
        if v < 1.0:
            colour = pg3d_style.mix(pg3d_style.WHITE, light, v)
        elif v < 3.0:
            colour = pg3d_style.mix(light, base, (v - 1.0) / 2.0)
        elif v < 6.0:
            colour = pg3d_style.mix(base, dark, (v - 3.0) / 3.0)
        else:
            colour = pg3d_style.mix(dark, outline, min(1.0, (v - 6.0) / 4.0))
        for tx in range(INLAY_TEXTURE_WIDTH * canvas.scale):
            sparkle = (tx // canvas.scale * 7 + ty // canvas.scale * 3) % 11 == 0 and v < 4.0
            canvas.set_texel(tx, ty, pg3d_style.mix(colour, pg3d_style.WHITE, 0.8) if sparkle else colour)
    return canvas.pixels


def paint_bubble_face(canvas: TextureCanvas, left: int, top: int, width: int, height: int, tint: tuple[int, int, int],
                      seed: int) -> None:
    """A cartoon bubble face (model pixels): see-through tinted film, a band of toy colours inside a teal
    outline and a soft glint, painted smoothly at the canvas scale."""
    scale = canvas.scale
    pg3d_style.paint_bubble_face(canvas, left * scale, top * scale, width * scale, height * scale, tint,
                                 toy_rim_tint, TOY_BUBBLE_OUTLINE[:3], HAT_FILM_ALPHA, seed)


def build_bubble_hat(tier: Tier) -> Pixels:
    """The bubble hat texture; box positions match BubbleHatModel."""
    canvas = TextureCanvas(HAT_TEXTURE_WIDTH, HAT_TEXTURE_HEIGHT)
    paint_box(canvas, 0, 0, (9, 2, 9), tier.trim, "metal")
    bubble_boxes = ((0, 11, (10, 10, 10)), (0, 31, (12, 8, 8)), (40, 11, (8, 8, 12)), (40, 0, (8, 1, 8)))
    for seed, (u, v, size) in enumerate(bubble_boxes):
        for left, top, width, height in box_faces(u, v, size).values():
            if width > 0 and height > 0:
                paint_bubble_face(canvas, left, top, width, height, tier.bubble, seed)
    paint_box(canvas, 80, 0, (6, 2, 6), GOLD, "metal")
    paint_box(canvas, 80, 8, (1, 2, 1), GOLD, "metal")
    return canvas.pixels


def build_icon(tier: Tier, piece: str) -> Pixels:
    """Item icon: the piece's silhouette in the set's colours, shaded from the top left, with an outline."""
    canvas = Canvas(ICON_SIZE)
    rows = ICONS[piece]
    for y, row in enumerate(rows):
        for x, cell in enumerate(row):
            if cell == ".":
                continue
            palette = tier.trim if cell == "+" else tier.main
            if piece == "helmet" and cell == "#":
                # The bubble: see-through film with a rainbow rim (drawn below) instead of solid armour.
                canvas.set(x, y, (*tier.bubble, 170))
                continue
            shade = (x + y) / (2 * ICON_SIZE)
            canvas.set(x, y, lerp_color(palette[0], palette[2], shade))
    if piece == "helmet":
        for y, row in enumerate(rows):
            for x, cell in enumerate(row):
                if cell == "#" and any(
                    not (0 <= x + dx < ICON_SIZE and 0 <= y + dy < ICON_SIZE) or rows[y + dy][x + dx] != "#"
                    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))
                ):
                    canvas.set(x, y, (*toy_rim_tint(math.atan2(y - 6.0, x - 7.5)), 255))
        canvas.set(5, 3, WHITE)
        canvas.set(4, 4, WHITE)
    for x, y in ICON_GEMS[piece]:
        canvas.set(x, y, tier.gem[1])
        if canvas.is_opaque(x - 1, y - 1):
            canvas.set(x - 1, y - 1, tier.gem[0])
    canvas.add_outline(tier.main[3])
    return pg3d_style.hd_icon(canvas.pixels)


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
            write_png(armor / f"{tier.id}_bubble_hat.png", build_bubble_hat(tier))
            write_png(armor / f"{tier.id}_inlay.png", build_inlay(tier))
            written += 4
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
