"""The ranger's six armour sets: their order, rank and colours (``docs/ranger/LOOK.md`` section 4).

Each set is painted with the ranger weapons' materials (``tools/ranger_weapons/paint.py``), so its colours are a
:class:`~tools.ranger_weapons.palette.WeaponPalette`: ``metal`` and ``metal_light`` its plates, ``trim`` rings and
buckles, ``accent`` its signature light (eyes, channels, lenses), ``energy`` what burns in cores, ``crystal``
crystals and ice, ``wood`` bows and quivers, ``grip`` its leather and cloth (``suit``, the quilted under-layer, is
the cloth pushed into shadow).

``rank`` (0..5) sets how far the set's light goes: ranks 0-1 light only eyes and inserts, 2-3 add channels and
crystals, 4-5 add cores, rings and floating parts.
"""

from __future__ import annotations

from dataclasses import dataclass

from tools.ranger_weapons.palette import RGB, WeaponPalette


def _rgb(code: str) -> RGB:
    """``#RRGGBB`` as an (r, g, b) tuple.

    :raises ValueError: if the code is not six hex digits after ``#``
    """
    if len(code) != 7 or code[0] != "#":
        raise ValueError(f"not a #RRGGBB colour: {code!r}")
    return int(code[1:3], 16), int(code[3:5], 16), int(code[5:7], 16)


@dataclass(frozen=True)
class ArmourSet:
    """One set: its id (the prefix of its items), title, rank (0 first .. 5 supreme) and colours."""

    id: str
    title: str
    rank: int
    palette: WeaponPalette

    @property
    def channels(self) -> bool:
        """Whether its plates carry glowing channels and crystals (from the third set)."""
        return self.rank >= 2

    @property
    def cores(self) -> bool:
        """Whether it has energy cores, rings and floating parts (the two best sets)."""
        return self.rank >= 4

    @property
    def engrave(self) -> int:
        """How richly its plates are engraved: plain, a border, scales, runes."""
        return (0, 0, 1, 1, 2, 3)[self.rank]


def _set(set_id: str, title: str, rank: int, family: str, metal: str, metal_light: str, trim: str, accent: str,
         accent_hot: str, accent_deep: str, energy: str, crystal: str, wood: str, cloth: str, orb_tint: int,
         film: float, rainbow: bool = False) -> ArmourSet:
    colours = WeaponPalette(set_id, family, _rgb(metal), _rgb(metal_light), _rgb(trim), _rgb(accent),
                            _rgb(accent_hot), _rgb(accent_deep), _rgb(energy), _rgb(crystal), _rgb(wood),
                            _rgb(cloth), orb_tint, film, rainbow)
    return ArmourSet(set_id, title, rank, colours)


SETS: tuple[ArmourSet, ...] = (
    _set("bubble_ranger", "Bubble Ranger", 0, "bubble_tech", "#6E7684", "#C4CEDE", "#C4CEDE", "#5ADCEB",
         "#E0FAFF", "#1F6E86", "#8CEBF5", "#A8EEF8", "#8A5A32", "#8C98AC", 0x405ADCEB, 380.0),
    _set("serpent_marksman", "Serpent Marksman", 1, "serpent", "#0B4A48", "#1E8C7E", "#D9B45A", "#40E8D8",
         "#D8FFF6", "#0B4A48", "#5CFFE0", "#7FF5E4", "#3E5A3A", "#2E4A40", 0x4840E8D8, 410.0),
    _set("frostfoam_ranger", "Frostfoam Ranger", 2, "frost", "#AFC0D4", "#E6F0FA", "#E6F0FA", "#7FDBFF",
         "#F2FDFF", "#2C6FB0", "#BDF4FF", "#BDF4FF", "#9EB4C8", "#DCE6F2", 0x48BDF4FF, 340.0),
    _set("abyssal_sniper", "Abyssal Sniper", 3, "abyss", "#16121F", "#8E8AA6", "#8E8AA6", "#40E8D8", "#D6FFFA",
         "#4A2470", "#40E8D8", "#9A4BE0", "#2A1E3A", "#3A2C4E", 0x5040E8D8, 300.0),
    _set("draconic_ranger", "Draconic Ranger", 4, "draconic", "#241418", "#6A3A3A", "#FFB13B", "#C8282E",
         "#FFE6A0", "#5A0E14", "#FF6A2A", "#FF8A5A", "#3A1A1A", "#4A2224", 0x58FF6A2A, 540.0),
    _set("chaotic_sovereign", "Chaotic Bubble Sovereign", 5, "chaos", "#1E1030", "#6A4A9A", "#FFD45A", "#B46CFF",
         "#FFFFFF", "#2A0A4A", "#FF6AD0", "#E0C8FF", "#121A3A", "#2E2050", 0x60FFFFFF, 620.0, rainbow=True),
)

BY_ID: dict[str, ArmourSet] = {armour.id: armour for armour in SETS}
