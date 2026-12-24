"""The shared visual vocabulary of Bubble Mod for the asset generators: the palette by meaning, the rarity colours
and the material principles, so new textures fit in without copying numbers around. Mirrors
``com.example.bubblegun.visual.VisualPalette`` on the Java side; ``docs/visual_style.md`` explains the rules.
"""

from __future__ import annotations

RGB = tuple[int, int, int]

# Colours by meaning (see docs/visual_style.md).
BUBBLE_ENERGY: RGB = (90, 220, 235)
"""Blue-turquoise: bubble energy, the mod's signature."""
TURQUOISE: RGB = (64, 232, 216)
FOAM_WHITE: RGB = (244, 248, 252)
"""White and silver: purity, foam, light."""
SILVER: RGB = (196, 206, 222)
DEEP_MAGIC: RGB = (58, 90, 232)
"""Deep blue: magic and rare effects."""
UNSTABLE_VIOLET: RGB = (154, 75, 224)
"""Violet: dark and unstable energy."""
DIVINE_GOLD: RGB = (255, 212, 90)
"""Gold: divine power and the highest rarities."""
PASTELS: tuple[RGB, ...] = ((255, 196, 214), (190, 236, 214), (200, 214, 255), (255, 232, 186))
"""Soft pastels: ordinary creatures and decoration."""

# Rarity colours: the accent each rarity is drawn with (accessories, tooltips, dropped items, pickups).
RARITY: dict[str, RGB] = {
    "common": (167, 163, 154),
    "uncommon": (95, 203, 106),
    "rare": (62, 142, 240),
    "epic": (160, 96, 232),
    "legendary": (240, 176, 64),
    "mythic": (242, 230, 250),
}


EMBER: RGB = (255, 150, 50)
"""Hot metal and fire: sparks of steel, ember weapons."""

# Ranger class colours (docs/ranger/LOOK.md). Each element family of the ranger arsenal is four steps of one
# hue, darkest first: deep shadow, body, light, glow (the colour its energy shines with). The ranger generators
# (ammo icons, scopes, HUD, weapon palettes) draw from these; the Java side only needs them where code tints
# particles, so they are mirrored in VisualPalette only when a ranger effect needs one.
RANGER_FAMILIES: dict[str, tuple[RGB, RGB, RGB, RGB]] = {
    "bubble": ((36, 96, 122), (90, 220, 235), (196, 244, 250), (224, 250, 255)),
    "wood": ((74, 44, 24), (138, 90, 50), (192, 136, 80), (232, 196, 140)),
    "serpent": ((11, 59, 63), (30, 140, 126), (64, 232, 216), (216, 255, 246)),
    "frost": ((44, 111, 176), (127, 219, 255), (189, 244, 255), (242, 253, 255)),
    "ember": ((138, 36, 20), (255, 106, 42), (255, 150, 50), (255, 226, 160)),
    "venom": ((42, 82, 20), (106, 45, 140), (124, 224, 74), (228, 255, 176)),
    "abyss": ((22, 18, 31), (74, 36, 112), (154, 75, 224), (64, 232, 216)),
    "celestial": ((176, 122, 32), (255, 212, 90), (255, 244, 200), (255, 255, 255)),
    "draconic": ((90, 14, 20), (200, 40, 46), (255, 177, 59), (255, 230, 160)),
    "singularity": ((10, 14, 36), (18, 26, 58), (58, 90, 232), (255, 212, 90)),
    "storm": ((42, 74, 154), (122, 230, 255), (200, 244, 255), (240, 255, 255)),
    "portal": ((42, 26, 122), (74, 140, 255), (160, 96, 255), (232, 228, 255)),
    "hive": ((138, 80, 16), (255, 176, 42), (255, 212, 90), (255, 242, 184)),
    "pearl": ((106, 98, 144), (216, 208, 240), (237, 230, 247), (255, 255, 255)),
    "living": ((122, 26, 74), (255, 106, 154), (255, 196, 214), (255, 236, 244)),
}
"""Ranger element families: (deep, body, light, glow), see docs/ranger/LOOK.md."""

RANGER_RARITY: dict[str, RGB] = {
    "common": (216, 216, 216),
    "uncommon": (111, 224, 122),
    "rare": (79, 168, 255),
    "epic": (180, 108, 255),
    "legendary": (255, 177, 59),
    "mythic": (255, 79, 122),
    "supreme": (255, 255, 255),
}
"""Ranger rarity colours, mirroring ``ranger.core.RangerRarity`` (Supreme is drawn as a moving rainbow)."""

RANGER_RARITY_GLOW: dict[str, float] = {
    "common": 0.0, "uncommon": 0.1, "rare": 0.25, "epic": 0.45, "legendary": 0.65, "mythic": 0.85, "supreme": 1.0,
}
"""How strongly each ranger rarity glows, 0..1, mirroring ``RangerRarity.glow()``."""


def hex_rgb(colour: RGB) -> str:
    """``#RRGGBB`` of a colour, for the docs."""
    return "#{:02X}{:02X}{:02X}".format(*colour)
