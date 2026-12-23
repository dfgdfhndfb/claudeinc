"""The fifty ranger weapons' palettes, after ``docs/ranger/LOOK.md``.

Every weapon belongs to an element family (wood and bubble, serpent turquoise, rainbow, frost, ember, venom,
abyss, celestial white-gold, draconic red-gold, singularity navy-gold-rainbow, and the smaller ones: bubble tech,
hydra, blast foam, phantom, living, portal, storm jelly, hive, chaos, chrono, pearl, and the Divine Tidebreaker's
tidal ocean blue, turquoise and violet). The family sets the mood;
each weapon still gets its own pair of colours so two weapons of one family never look alike.

What each colour paints (see ``paint.py``):

* ``metal`` / ``metal_light`` - the body: base and the light caught on bevels and polish bands;
* ``trim`` - rings, bands, filigree and rivets laid over the body;
* ``accent`` / ``accent_hot`` / ``accent_deep`` - the weapon's signature colour: channels, scales, eyes and
  membranes, from their brightest core to their deepest shade;
* ``energy`` - what glows (runes, ``glow_*`` parts, the drawn bowstring, muzzle light);
* ``crystal`` - crystals, ice and lenses (the third chamber colour of the tri-bubble rifle);
* ``wood`` - wooden stocks and bow limbs; ``grip`` - leather wraps and handles;
* ``orb_tint`` - the liquid colour of the weapon's energy orbs, ``0xAARRGGBB``; ``film`` - the thickness of their
  soap film in nanometres (thicker film shifts the rainbow towards green and magenta);
* ``rainbow`` - whether the weapon's films and shells shimmer in the full rainbow (only Supreme weapons and the
  Rainbow Recurve: the rainbow is kept for what is rare).
"""

from __future__ import annotations

import re
from dataclasses import dataclass
from pathlib import Path

RGB = tuple[int, int, int]

REPO = Path(__file__).resolve().parents[2]
ROSTER_JAVA = REPO / "src/main/java/com/example/bubblegun/ranger/core/RangerRoster.java"

FAMILIES = ("bubble_tech", "wood_bubble", "serpent", "hydra", "rainbow", "frost", "ember", "venom", "abyss",
            "celestial", "draconic", "singularity", "blast", "phantom", "living", "portal", "storm", "hive",
            "chaos", "chrono", "pearl", "tidal")
"""Every element family a weapon can belong to."""


def _rgb(code: str) -> RGB:
    """``#RRGGBB`` as an (r, g, b) tuple.

    Raises:
        ValueError: if the code is not six hex digits after ``#``.
    """
    if not re.fullmatch(r"#[0-9A-Fa-f]{6}", code):
        raise ValueError(f"not a #RRGGBB colour: {code!r}")
    return int(code[1:3], 16), int(code[3:5], 16), int(code[5:7], 16)


@dataclass(frozen=True)
class WeaponPalette:
    """One weapon's colours (RGB tuples 0..255, ``orb_tint`` as ``0xAARRGGBB``, ``film`` in nanometres)."""

    id: str
    family: str
    metal: RGB
    metal_light: RGB
    trim: RGB
    accent: RGB
    accent_hot: RGB
    accent_deep: RGB
    energy: RGB
    crystal: RGB
    wood: RGB
    grip: RGB
    orb_tint: int
    film: float
    rainbow: bool = False

    def __post_init__(self) -> None:
        if self.family not in FAMILIES:
            raise ValueError(f"{self.id}: unknown family {self.family!r}")
        if not 0 <= self.orb_tint <= 0xFFFFFFFF:
            raise ValueError(f"{self.id}: orb_tint must be a 32-bit ARGB value")
        if not 100.0 <= self.film <= 1000.0:
            raise ValueError(f"{self.id}: film thickness {self.film} nm is outside 100..1000")

    @property
    def pearl(self) -> RGB:
        """The nacre colour (the summoner atlas's ``pearl``): the light metal lifted towards white."""
        return tuple(round(c + (255 - c) * 0.45) for c in self.metal_light)  # type: ignore[return-value]

    @property
    def suit(self) -> RGB:
        """The quilted under-layer colour (the summoner atlas's ``suit``): the grip pushed into shadow."""
        return tuple(round(c * 0.55) for c in self.grip)  # type: ignore[return-value]


def _palette(weapon_id: str, family: str, metal: str, metal_light: str, trim: str, accent: str, accent_hot: str,
             accent_deep: str, energy: str, crystal: str, wood: str, grip: str, orb_tint: int, film: float,
             rainbow: bool = False) -> WeaponPalette:
    return WeaponPalette(weapon_id, family, _rgb(metal), _rgb(metal_light), _rgb(trim), _rgb(accent),
                         _rgb(accent_hot), _rgb(accent_deep), _rgb(energy), _rgb(crystal), _rgb(wood), _rgb(grip),
                         orb_tint, film, rainbow)


_ALL: tuple[WeaponPalette, ...] = (
    # Arguments: id, family, metal, metal_light, trim, accent, accent_hot, accent_deep, energy, crystal, wood,
    # grip, orb_tint, film.
    # Bows ---------------------------------------------------------------------------------------------------
    _palette("bubblewood_bow", "wood_bubble", "#6E7684", "#C4CEDE", "#B8C4D2", "#5ADCEB", "#DDFBFF", "#1F6E86",
             "#8CEBF5", "#9FE8F2", "#8A5A32", "#5A3A26", 0x405ADCEB, 360.0),
    _palette("serpent_longbow", "serpent", "#20453F", "#5FA89A", "#D9B45A", "#40E8D8", "#D8FFF6", "#0B4A48",
             "#5CFFE0", "#7FF5E4", "#3E5A3A", "#2A3A30", 0x4840E8D8, 400.0),
    _palette("rainbow_recurve", "rainbow", "#CFC8DC", "#F4F0FA", "#E6E9F2", "#C8A8FF", "#FFFFFF", "#6A5AB8",
             "#FFE8BA", "#E8DCFF", "#D8CCE6", "#8C7AA8", 0x50FFFFFF, 480.0, rainbow=True),
    _palette("frostfoam_bow", "frost", "#8C9CB4", "#E6F0FA", "#C4CEDE", "#A8F3FF", "#F2FDFF", "#2C6FB0",
             "#7FDBFF", "#BDF4FF", "#9EB4C8", "#3A4E6A", 0x48A8F3FF, 340.0),
    _palette("ember_bubble_bow", "ember", "#3A2420", "#9A6A4A", "#C88A3A", "#FF9632", "#FFE2A0", "#8A2414",
             "#FF7A2A", "#FFB070", "#5A2E1C", "#2E1A16", 0x58FF7A2A, 520.0),
    _palette("hydra_splitter", "hydra", "#1C2E2A", "#4E8A74", "#B88A4A", "#5BF0A0", "#E6FFE8", "#0E4A30",
             "#7CFFB8", "#9AF5C8", "#2A3A2C", "#1E2A24", 0x505BF0A0, 420.0),
    _palette("abyssal_eclipse_bow", "abyss", "#16121F", "#5C4E7A", "#8E8AA6", "#40E8D8", "#D6FFFA", "#4A2470",
             "#40E8D8", "#9A4BE0", "#2A1E3A", "#120E18", 0x5040E8D8, 300.0),
    _palette("celestial_starbow", "celestial", "#E8E4D8", "#FFFFFF", "#FFD45A", "#FFE8A0", "#FFFFFF", "#B07A20",
             "#FFF4C8", "#C8E0FF", "#F0E8D8", "#2E3A6A", 0x50FFF4C8, 560.0),
    _palette("draconic_annihilator", "draconic", "#241418", "#6A3A3A", "#FFB13B", "#E0302E", "#FFE6A0",
             "#5A0E14", "#FF6A2A", "#FF8A5A", "#3A1A1A", "#1A0E10", 0x58FF5A2A, 540.0),
    _palette("bubble_singularity_bow", "singularity", "#121A3A", "#4A5A9A", "#FFD45A", "#3A5AE8", "#FFFFFF",
             "#0A0E24", "#8AB4FF", "#C8D6FF", "#1A2246", "#0C1028", 0x60FFFFFF, 600.0, rainbow=True),
    # The Ocean's Wrath: silver-blue fittings, pearl, dense turquoise water over a deep ocean blue, crystal-clear
    # water, and a violet abyssal energy in its core.
    _palette("divine_tidebreaker", "tidal", "#3C6488", "#CFE8F4", "#D2EAF6", "#1C9ED2", "#E6FFFF", "#0C3578",
             "#8A5CFF", "#C4F6FF", "#2A5A7A", "#2A5C86", 0x46BFF6FF, 520.0, rainbow=True),
    # Crossbows ----------------------------------------------------------------------------------------------
    _palette("foam_repeater", "bubble_tech", "#5E6878", "#B8C4D4", "#A8B4C4", "#5ADCEB", "#E0FAFF", "#24607A",
             "#7AE6F2", "#A8ECF5", "#7A5636", "#3A3030", 0x405ADCEB, 380.0),
    _palette("twinshot_crossbow", "bubble_tech", "#4A5260", "#A0AABA", "#C8A050", "#6FE07A", "#E8FFE0",
             "#2A6A30", "#8CF08A", "#B0F5B0", "#6A4A30", "#2E2A26", 0x406FE07A, 400.0),
    _palette("hydra_crossbow", "hydra", "#2A3A36", "#6A9A8A", "#B8925A", "#3ED8B0", "#D8FFF0", "#10483C",
             "#50F0C0", "#8AF0D8", "#3A3A2A", "#22201C", 0x483ED8B0, 410.0),
    _palette("bubble_harpoon", "bubble_tech", "#3E4A5A", "#9AAEC4", "#D0A050", "#4FA8FF", "#E0F2FF", "#1A3A7A",
             "#6AC8FF", "#A8DCFF", "#5A4030", "#2A2420", 0x504FA8FF, 440.0),
    _palette("frostbite_launcher", "frost", "#A8B4C8", "#F0F6FC", "#D8E2EE", "#4A9CFF", "#E6F4FF", "#1C3E8A",
             "#6AB8FF", "#B8EEFF", "#8A9AB0", "#34405A", 0x48A8F3FF, 330.0),
    _palette("explosive_foam_crossbow", "blast", "#3A3634", "#8A8076", "#C88A3A", "#FF8A2A", "#FFE6B0",
             "#8A3A10", "#FFA040", "#FFC080", "#4A3424", "#2A2220", 0x58FFF0E0, 500.0),
    _palette("chain_reaper", "abyss", "#1E1C24", "#5A566A", "#7A7690", "#A050FF", "#F0E0FF", "#3A1470",
             "#B46CFF", "#C8A0FF", "#26202E", "#141218", 0x50A050FF, 360.0),
    _palette("phantom_bolt", "phantom", "#B8C8D8", "#F4F8FC", "#E8D8A0", "#9AF0FF", "#FFFFFF", "#3A6A9A",
             "#B8F8FF", "#DFFBFF", "#C8D4E0", "#3A4660", 0x40DFFBFF, 320.0),
    _palette("bubble_beast_launcher", "living", "#3A2A4A", "#8A6AA8", "#E8C8F0", "#FF6A9A", "#FFE0EC", "#7A1A4A",
             "#FF8AB8", "#FFC4D6", "#5A3A4A", "#2A1A2A", 0x50FFC4D6, 450.0),
    _palette("draconic_cataclysm", "draconic", "#1E1014", "#6A3434", "#FFD45A", "#FF3A2A", "#FFF0C0", "#4A0A10",
             "#FF8A2A", "#FFB070", "#2E1416", "#140A0C", 0x60FFB13B, 580.0, rainbow=True),
    # Pistols ------------------------------------------------------------------------------------------------
    _palette("soapshot", "bubble_tech", "#6A7484", "#C4CEDE", "#B4C0D0", "#5ADCEB", "#E4FBFF", "#2A6A86",
             "#8CEBF5", "#A8EEF8", "#7A5838", "#3A3234", 0x485ADCEB, 380.0),
    _palette("bubble_revolver", "bubble_tech", "#4A4E58", "#A6ACBA", "#D8B060", "#FFC86A", "#FFF4D0", "#7A5020",
             "#5ADCEB", "#A8EEF8", "#6A3A24", "#4A2A1C", 0x485ADCEB, 400.0),
    _palette("double_trouble", "blast", "#3A3E48", "#9098A8", "#C4CEDE", "#FF9632", "#FFE6C0", "#8A3A10",
             "#5AB4FF", "#A8DCFF", "#5A4030", "#2A2A30", 0x50FF9632, 420.0),
    _palette("foamstorm", "bubble_tech", "#D8E0EA", "#FFFFFF", "#8A9AB4", "#4FA8FF", "#E8F6FF", "#1E4A9A",
             "#6AD0FF", "#C0E8FF", "#A8B8C8", "#2E3A54", 0x40F4F8FC, 360.0),
    _palette("venom_popper", "venom", "#3A2048", "#8A5AA8", "#B8A0C8", "#7CE04A", "#E4FFB0", "#2A5A14",
             "#9AFF5A", "#B8FF90", "#2E2236", "#1E1626", 0x507CE04A, 440.0),
    _palette("magma_pop", "ember", "#2A1A18", "#7A4A3A", "#A86A3A", "#FF5A1E", "#FFE08A", "#6A140A",
             "#FF7A1E", "#FFA060", "#3A1E16", "#1E1210", 0x58FF5A1E, 520.0),
    _palette("portal_pistol", "portal", "#1E2448", "#5A64A8", "#A8B0D8", "#4A8CFF", "#E4EEFF", "#1A2A7A",
             "#A060FF", "#B8C0FF", "#2A2A4A", "#14182E", 0x506A5AFF, 470.0),
    _palette("jellyfish_blaster", "storm", "#2A3A5A", "#7A9AC8", "#FFD45A", "#7AE6FF", "#F0FFFF", "#2A4A9A",
             "#A8F0FF", "#C8F4FF", "#3A4A6A", "#1A2238", 0x58C8A8FF, 460.0),
    _palette("mimic_maw", "living", "#4A2A3A", "#A86A7A", "#FFC04A", "#FF4F7A", "#FFE0E8", "#6A1030",
             "#8AF0FF", "#FFC4D6", "#6A3A22", "#3A1E1A", 0x5040E8D8, 450.0),
    _palette("sovereign_handcannon", "singularity", "#141C40", "#4A5AA0", "#FFD45A", "#3A5AE8", "#FFFFFF",
             "#0A0E26", "#9AC0FF", "#E0E8FF", "#1C2448", "#0E1230", 0x60FFFFFF, 600.0, rainbow=True),
    # Rifles -------------------------------------------------------------------------------------------------
    _palette("bubble_carbine", "bubble_tech", "#5A6474", "#B0BCCC", "#A4B0C0", "#5ADCEB", "#E0FAFF", "#24607A",
             "#7AE6F2", "#A8ECF5", "#6A4C32", "#2E2C30", 0x445ADCEB, 390.0),
    _palette("foamstorm_ar", "bubble_tech", "#48505E", "#A2ACBC", "#D8E0EA", "#6FE07A", "#EAFFE6", "#2A6A34",
             "#8CF0A0", "#D8F8E0", "#5A5A5A", "#262A30", 0x40F4F8FC, 370.0),
    _palette("serpent_assault_rifle", "serpent", "#1A3A36", "#58A090", "#D0AA54", "#40E8D8", "#D8FFF8",
             "#0A403C", "#6AFFE4", "#8AF8E8", "#304A34", "#1E2C26", 0x4840E8D8, 410.0),
    _palette("frostline", "frost", "#E4ECF6", "#FFFFFF", "#9AB0C8", "#5AC8FF", "#F0FCFF", "#2A5A9A", "#8ADCFF",
             "#C8F4FF", "#B0C0D0", "#2E3E58", 0x48C8F4FF, 330.0),
    _palette("emberstorm", "ember", "#4A1E1A", "#A85A40", "#FFC04A", "#FF6A2A", "#FFF0B0", "#7A1A10", "#FF9A3A",
             "#FFC080", "#4A2A1E", "#261412", 0x58FF9A3A, 510.0),
    _palette("tri_bubble_rifle", "bubble_tech", "#2E3040", "#7A7EA0", "#C0C6DA", "#5ADCEB", "#FFFFFF",
             "#3A2A7A", "#FF6AD0", "#FFD45A", "#3A3A4A", "#1C1E2A", 0x50B46CFF, 480.0),
    _palette("arc_jelly_rifle", "storm", "#2A2048", "#7A64B0", "#B8A8E0", "#8A6AFF", "#F0ECFF", "#3A1A8A",
             "#7AE6FF", "#C8B8FF", "#2E2A44", "#18142A", 0x58A070FF, 460.0),
    _palette("hivebreaker", "hive", "#2A2218", "#7A6440", "#FFC43A", "#FFB02A", "#FFF2B8", "#8A5010", "#FFD45A",
             "#FFE08A", "#6A4420", "#1E1810", 0x58FFC43A, 500.0),
    _palette("draconic_assault", "draconic", "#1C1418", "#5A4248", "#E8A040", "#D8282E", "#FFE0A0", "#4A0A10",
             "#FF5A1E", "#FF8A5A", "#2A1616", "#120C0E", 0x58FF5A1E, 540.0),
    _palette("chaotic_bubble_rifle", "chaos", "#1E1030", "#6A4A9A", "#FFD45A", "#B46CFF", "#FFFFFF", "#2A0A4A",
             "#FF6AD0", "#E0C8FF", "#2A1A3A", "#120A1E", 0x60FFFFFF, 620.0, rainbow=True),
    # Sniper rifles ------------------------------------------------------------------------------------------
    _palette("pearlshot", "pearl", "#5E6470", "#C0C6D2", "#E8E2EE", "#D8D0F0", "#FFFFFF", "#6A6290", "#C8E8FF",
             "#EDE6F7", "#7A5A3E", "#34303A", 0x40EDE6F7, 420.0),
    _palette("frostbite_sniper", "frost", "#7A8AA4", "#DCE8F6", "#C4CEDE", "#6ADCFF", "#F0FCFF", "#1E5A9A",
             "#7FDBFF", "#BDF4FF", "#8EA4BA", "#2E3A50", 0x48BDF4FF, 340.0),
    _palette("venom_longshot", "venom", "#2E1A3E", "#7A4E9A", "#A890B8", "#8AE85A", "#EAFFC0", "#2A5214",
             "#A8FF6A", "#C0FF9A", "#2A2032", "#1A1222", 0x508AE85A, 450.0),
    _palette("bubble_rail", "bubble_tech", "#2A3446", "#7A8CA8", "#C4CEDE", "#4FA8FF", "#F0FAFF", "#14306A",
             "#5ADCEB", "#B0E4FF", "#3A4250", "#1A202C", 0x505ADCEB, 400.0),
    _palette("portal_piercer", "portal", "#24204A", "#6A60B0", "#B0A8D8", "#9A4BE0", "#F0E4FF", "#2E1470",
             "#4A8CFF", "#C0B0FF", "#2C2846", "#16142A", 0x509A4BE0, 470.0),
    _palette("celestial_longbow_rifle", "celestial", "#ECE6DA", "#FFFFFF", "#FFD45A", "#FFE8A0", "#FFFFFF",
             "#A87420", "#FFF4C8", "#FFF0C0", "#E8DCC8", "#34406E", 0x50FFF4C8, 560.0),
    _palette("abyssal_executioner", "abyss", "#2A2634", "#8E8AA6", "#B8B4CC", "#9A4BE0", "#F0E0FF", "#3A1460",
             "#B46CFF", "#C8A0FF", "#221E2A", "#121016", 0x509A4BE0, 320.0),
    _palette("draconic_obliterator", "draconic", "#2A1618", "#7A4040", "#FFB13B", "#E8402E", "#FFEAA8",
             "#5A1014", "#FF7A2A", "#FFA070", "#3A1C1C", "#1A0E10", 0x58FFB13B, 540.0),
    _palette("timebreaker", "chrono", "#141E44", "#4A5C9A", "#FFD45A", "#FFC84A", "#FFF6D0", "#7A5410",
             "#8AB4FF", "#C8D6FF", "#1E2850", "#0E1430", 0x58C8D6FF, 500.0),
    _palette("bubble_singularity_cannon", "singularity", "#10163A", "#4656A0", "#FFD45A", "#3A5AE8", "#FFFFFF",
             "#080C22", "#A0C4FF", "#D0DCFF", "#182044", "#0A0E26", 0x66FFFFFF, 620.0, rainbow=True),
)

PALETTES: dict[str, WeaponPalette] = {palette.id: palette for palette in _ALL}
"""Every weapon's palette, by weapon id, in roster order."""

_EXPANSION: tuple[WeaponPalette, ...] = (
    # The ultimates expansion (docs/ULTIMATES_EXPANSION.md): the six weapons the Gate of a Thousand Bubbles fires
    # and the hands of the abyss. Same arguments as the weapons'.
    _palette("gate_lance", "bubble_tech", "#22406E", "#6A9AD8", "#C8D8F0", "#1E6CFF", "#62B8FF", "#0A2A70",
             "#9AE4FF", "#7FC8FF", "#3A4A6A", "#1A2440", 0x7A2A70FF, 380.0),
    _palette("gate_prism_orb", "rainbow", "#CFC8DC", "#F4F0FA", "#E6E9F2", "#C8A8FF", "#FFFFFF", "#6A5AB8",
             "#FF7AD8", "#7AF0FF", "#D8CCE6", "#8C7AA8", 0x40FFFFFF, 520.0, rainbow=True),
    _palette("gate_abyss_sphere", "abyss", "#120E24", "#4A3C7A", "#8E8AA6", "#40E8D8", "#E0FFFA", "#2A0C50",
             "#B04CFF", "#FF4FD0", "#221A3A", "#0E0A1A", 0xB01C3AB0, 300.0),
    _palette("gate_foam_bomb", "blast", "#3A4458", "#A8B8CC", "#DDE6F0", "#5ADCEB", "#F4FDFF", "#1E5A7A",
             "#FFC870", "#CFF4FF", "#4A4A5A", "#22262E", 0x40F4FBFF, 420.0),
    _palette("gate_homing_bubble", "rainbow", "#2A3A5A", "#8AB0E0", "#D8E6F4", "#5AF0E0", "#F0FFFF", "#1A5070",
             "#FF6AD0", "#FFD45A", "#3A4660", "#1A2236", 0x405AF0E0, 460.0, rainbow=True),
    _palette("gate_cluster_bubble", "bubble_tech", "#2E3A60", "#8A9ED8", "#C8D2EE", "#6AA8FF", "#EEF6FF",
             "#1A2C7A", "#A0FFF0", "#C8B4FF", "#3A4466", "#1A2038", 0x488AB8FF, 440.0, rainbow=True),
    # The Tidal Breaker (docs/TIDE_WEAPONS.md): a shaft of dark ocean blue in silver, dense turquoise water over a
    # deep blue, cyan light, crystal water, rainbow film.
    _palette("tidal_breaker", "tidal", "#1A2C66", "#5C7EC4", "#D8E6F4", "#145CC0", "#58D8F2", "#0A1F5C",
             "#4FE8FF", "#B8F2FF", "#1C2650", "#22305E", 0x4A6FE0FF, 500.0, rainbow=True),
    # The Leviathan of the Leviathan Tide: dense ocean water, turquoise eyes and veins, pearl foam, bubble fins.
    _palette("leviathan", "tidal", "#123064", "#4A86C8", "#DCEAF6", "#1C9CD8", "#C8FFFF", "#07205A",
             "#3FF0E0", "#B4F4FF", "#1A3460", "#14244A", 0x5A3CA8FF, 460.0, rainbow=True),
    # The Divine Tidebreaker's arrows by charge stage: a water arrow, a rainbow-shelled one, a dark-blue piercer.
    _palette("tide_arrow", "tidal", "#2A4C88", "#8AB8E8", "#D8EAF6", "#26B4E0", "#D8FFFF", "#0C3A7A",
             "#6AF0FF", "#BFF4FF", "#2A4466", "#1A2C4A", 0x4A5AC8FF, 420.0, rainbow=True),
    _palette("prismatic_tide", "rainbow", "#CFC8DC", "#F4F0FA", "#E6E9F2", "#9AD8FF", "#FFFFFF", "#4A6AB8",
             "#FF8AE0", "#8AF8FF", "#D8CCE6", "#8C7AA8", 0x40FFFFFF, 560.0, rainbow=True),
    _palette("abyssal_pierce", "abyss", "#0C1436", "#2E4A8C", "#9AA8C8", "#1A6CE0", "#9AE8FF", "#040A2A",
             "#3AD8FF", "#7AB8FF", "#141C3A", "#0A1024", 0xB0102A80, 320.0),
    # The abyss hand: a deep indigo spine, an ocean-blue shell with turquoise depths, magenta and cyan veins.
    _palette("abyss_hand", "abyss", "#1C1640", "#5A48A0", "#B4C2E0", "#1A5CC8", "#3FD6EC", "#0A2366",
             "#E048FF", "#2CC8E8", "#2A2050", "#140F30", 0x4A7FE8FF, 480.0, rainbow=True),
)

EXPANSION_PALETTES: dict[str, WeaponPalette] = {palette.id: palette for palette in _EXPANSION}
"""Palettes of the ultimates expansion's models (not weapons, so not in the roster), by model name."""


def any_palette(name: str) -> WeaponPalette:
    """A weapon's palette or an expansion model's.

    Raises:
        KeyError: if neither has one of that name.
    """
    if name in PALETTES:
        return PALETTES[name]
    try:
        return EXPANSION_PALETTES[name]
    except KeyError:
        raise KeyError(f"no palette named {name!r}") from None


def palette_for(weapon_id: str) -> WeaponPalette:
    """The palette of one weapon.

    Raises:
        KeyError: if the weapon has no palette (it is not in the roster).
    """
    try:
        return PALETTES[weapon_id]
    except KeyError:
        raise KeyError(f"no palette for ranger weapon {weapon_id!r}") from None


def roster_ids(roster: Path = ROSTER_JAVA) -> list[str]:
    """The weapon ids of ``RangerRoster.java``, in its order (the contract every asset follows).

    Raises:
        OSError: if the roster file cannot be read.
        ValueError: if it lists no weapons.
    """
    ids = re.findall(r'new Entry\("([a-z0-9_]+)"', roster.read_text(encoding="utf-8"))
    if not ids:
        raise ValueError(f"no weapons found in {roster}")
    return ids


def check_against_roster(roster: Path = ROSTER_JAVA) -> None:
    """Checks that the palettes cover exactly the roster's weapons, in its order.

    Raises:
        ValueError: listing the weapons missing a palette, palettes with no weapon, or a different order.
    """
    expected = roster_ids(roster)
    missing = [weapon for weapon in expected if weapon not in PALETTES]
    extra = [weapon for weapon in PALETTES if weapon not in expected]
    if missing or extra:
        raise ValueError(f"palettes out of step with the roster: missing {missing}, extra {extra}")
    if list(PALETTES) != expected:
        raise ValueError("palettes are not in roster order")


if len(PALETTES) != len(_ALL) or len(EXPANSION_PALETTES) != len(_EXPANSION):
    raise ValueError("two palettes share one id")
if set(PALETTES) & set(EXPANSION_PALETTES):
    raise ValueError("an expansion palette shares a weapon's id")
