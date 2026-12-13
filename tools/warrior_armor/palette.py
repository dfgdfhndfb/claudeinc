"""The five warrior sets' palettes, after the draconic concept: obsidian and deep indigo metal engraved with dragon
scales, amethyst crystals, violet surfaces that shift with the angle, and energy glowing cyan, violet and magenta.
Every set shares that family; its accent (what runs in its channels, eyes and membranes) is its own:

* Wyvern (``foam_squire``): sleek midnight indigo, cyan energy, magenta orbs;
* Ascension (``brass_froth``): obsidian and dark purple, violet energy, cyan reactors;
* Overload (``geyser_guard``): black-purple, hot magenta plasma, violet singularities;
* Sentinel (``diamond_surge``): indigo-violet dragon scale, electric blue energy, violet barriers;
* Primordial (``tsunami_lord``): obsidian and iridescent crystal, orchid-white energy, cyan cores.
"""

from __future__ import annotations

from dataclasses import dataclass

RGB = tuple[int, int, int]


@dataclass(frozen=True)
class Tier:
    """One set's look; ``rank`` 0 (first set) to 4 (best) decides how rich and how big its models are.

    ``orb_tint`` is the liquid colour of the set's energy orbs (``#AARRGGBB`` as an int) and ``film`` the
    thickness of their soap film, nanometres.
    """

    id: str
    title: str
    rank: int
    metal: RGB
    metal_light: RGB
    trim: RGB
    pearl: RGB
    suit: RGB
    accent: RGB
    accent_hot: RGB
    accent_deep: RGB
    orb_tint: int
    film: float
    #: How the plates are engraved (``tools.summoner_armor.atlas``): dragon scales and runes.
    engraving: str = "scales"

    @property
    def glowing_inclusions(self) -> bool:
        """Whether the crystals growing from its plates glow (the two best sets)."""
        return self.rank >= 3


TIERS: tuple[Tier, ...] = (
    Tier("foam_squire", "Wyvern", 0, metal=(34, 28, 62), metal_light=(118, 104, 186), trim=(150, 136, 206),
         pearl=(118, 96, 196), suit=(14, 12, 26), accent=(70, 214, 255), accent_hot=(222, 250, 255),
         accent_deep=(18, 72, 140), orb_tint=0x50E048F0, film=380.0),
    Tier("brass_froth", "Ascension", 1, metal=(22, 18, 32), metal_light=(112, 84, 168), trim=(126, 88, 190),
         pearl=(132, 92, 210), suit=(12, 10, 20), accent=(166, 104, 255), accent_hot=(240, 226, 255),
         accent_deep=(62, 30, 142), orb_tint=0x5040D8FF, film=420.0),
    Tier("geyser_guard", "Overload", 2, metal=(26, 16, 32), metal_light=(122, 72, 142), trim=(150, 92, 172),
         pearl=(170, 80, 170), suit=(14, 8, 18), accent=(255, 72, 190), accent_hot=(255, 226, 246),
         accent_deep=(112, 18, 92), orb_tint=0x589040FF, film=460.0),
    Tier("diamond_surge", "Sentinel", 3, metal=(36, 30, 74), metal_light=(132, 122, 212), trim=(172, 162, 232),
         pearl=(140, 122, 232), suit=(16, 14, 34), accent=(110, 142, 255), accent_hot=(232, 238, 255),
         accent_deep=(34, 40, 142), orb_tint=0x50A070FF, film=480.0),
    Tier("tsunami_lord", "Primordial", 4, metal=(16, 12, 22), metal_light=(140, 112, 182), trim=(212, 192, 242),
         pearl=(196, 150, 236), suit=(10, 8, 16), accent=(236, 112, 255), accent_hot=(255, 242, 255),
         accent_deep=(92, 22, 132), orb_tint=0x5840E0FF, film=520.0),
)
