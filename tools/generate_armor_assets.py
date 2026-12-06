#!/usr/bin/env python3
"""Generate the assets of the summoner armour: worn textures, bubble hats, item icons, item models and recipes.

Five sets (``TIERS``, the same ids as SummonerArmorTier.java), each in the cartoon style of the mod:
every face gets a gradient, a bevel and a dark outline. The helmet is a bubble hat drawn by
BubbleHatGeo (the model geo/bubble_hat.geo.json, see tools/generate_geo_models.py), so its worn texture only
paints the band.

Files written below the resources root:

* ``assets/bubblegun/textures/models/armor/<tier>_layer_1.png`` / ``_layer_2.png``: armour on the body (64x32);
* ``assets/bubblegun/textures/models/armor/<tier>_bubble_hat.png``: the bubble hat (128x64, laid out for geo/bubble_hat.geo.json);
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


def build_inlay(tier: Tier) -> Pixels:
    """Shading of the 3D inlays (see ArmorInlayModel): every gem box reads the top-left corner, so the texture is
    a smooth painted gradient from the bright lit top faces to the deep shaded sides, with sparkles; it works
    for boxes of any small size."""
    canvas = TextureCanvas(INLAY_TEXTURE_WIDTH, INLAY_TEXTURE_HEIGHT)
    light, base, dark, outline = art_style.vivid(tier.gem)
    total = INLAY_TEXTURE_HEIGHT * canvas.scale
    for ty in range(total):
        v = ty / canvas.scale
        if v < 1.0:
            colour = art_style.mix(art_style.WHITE, light, v)
        elif v < 3.0:
            colour = art_style.mix(light, base, (v - 1.0) / 2.0)
        elif v < 6.0:
            colour = art_style.mix(base, dark, (v - 3.0) / 3.0)
        else:
            colour = art_style.mix(dark, outline, min(1.0, (v - 6.0) / 4.0))
        for tx in range(INLAY_TEXTURE_WIDTH * canvas.scale):
            sparkle = (tx // canvas.scale * 7 + ty // canvas.scale * 3) % 11 == 0 and v < 4.0
            canvas.set_texel(tx, ty, art_style.mix(colour, art_style.WHITE, 0.8) if sparkle else colour)
    return canvas.pixels


def paint_bubble_face(canvas: TextureCanvas, left: int, top: int, width: int, height: int, tint: tuple[int, int, int],
                      seed: int) -> None:
    """A cartoon bubble face (model pixels): see-through tinted film, a band of toy colours inside a teal
    outline and a soft glint, painted smoothly at the canvas scale."""
    scale = canvas.scale
    art_style.paint_bubble_face(canvas, left * scale, top * scale, width * scale, height * scale, tint,
                                 toy_rim_tint, TOY_BUBBLE_OUTLINE[:3], HAT_FILM_ALPHA, seed)


def build_bubble_hat(tier: Tier) -> Pixels:
    """The bubble hat texture; box positions match geo/bubble_hat.geo.json (and HatMotion.SPEC)."""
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
    return art_style.hd_icon(canvas.pixels)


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
