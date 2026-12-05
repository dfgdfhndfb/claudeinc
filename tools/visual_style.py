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


def hex_rgb(colour: RGB) -> str:
    """``#RRGGBB`` of a colour, for the docs."""
    return "#{:02X}{:02X}{:02X}".format(*colour)
