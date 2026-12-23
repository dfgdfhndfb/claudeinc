"""The ranger's fifty weapons as the mod lists them: read from ``RangerRoster.java`` (the single source of weapon ids),
with the firing modes the design gives each weapon (``docs/ranger/DESIGN.md`` section 2), which decide what
animations a weapon needs."""

from __future__ import annotations

import re
from dataclasses import dataclass
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
ROSTER_JAVA = REPO / "src/main/java/com/example/bubblegun/ranger/core/RangerRoster.java"

CATEGORIES = ("BOW", "CROSSBOW", "PISTOL", "RIFLE", "SNIPER")
RARITIES = ("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "SUPREME")

#: Firing modes per weapon, after the design's tables (``single`` where a table lists only the plain shot).
MODES: dict[str, tuple[str, ...]] = {
    "bubblewood_bow": ("charged",), "serpent_longbow": ("charged",), "rainbow_recurve": ("charged",),
    "frostfoam_bow": ("charged",), "ember_bubble_bow": ("charged",), "hydra_splitter": ("charged",),
    "abyssal_eclipse_bow": ("charged",), "celestial_starbow": ("charged",),
    "draconic_annihilator": ("charged", "special"), "bubble_singularity_bow": ("charged", "special"),
    "divine_tidebreaker": ("charged", "special"),
    "foam_repeater": ("single", "burst"), "twinshot_crossbow": ("single", "burst"),
    "hydra_crossbow": ("single", "spread"), "bubble_harpoon": ("single",), "frostbite_launcher": ("single",),
    "explosive_foam_crossbow": ("single", "explosive"), "chain_reaper": ("single",), "phantom_bolt": ("single",),
    "bubble_beast_launcher": ("single",), "draconic_cataclysm": ("single", "charged", "special"),
    "soapshot": ("single",), "bubble_revolver": ("single",), "double_trouble": ("single",),
    "foamstorm": ("burst", "auto"), "venom_popper": ("single",), "magma_pop": ("single",),
    "portal_pistol": ("single",), "jellyfish_blaster": ("single", "auto"), "mimic_maw": ("single",),
    "sovereign_handcannon": ("single", "charged", "special"),
    "bubble_carbine": ("single", "auto"), "foamstorm_ar": ("burst", "auto"),
    "serpent_assault_rifle": ("single", "burst", "auto"), "frostline": ("auto",), "emberstorm": ("burst", "auto"),
    "tri_bubble_rifle": ("single", "burst", "spread"), "arc_jelly_rifle": ("auto",),
    "hivebreaker": ("single", "auto"), "draconic_assault": ("burst", "auto", "special"),
    "chaotic_bubble_rifle": ("auto", "special"),
    "pearlshot": ("single",), "frostbite_sniper": ("single",), "venom_longshot": ("single",),
    "bubble_rail": ("charged",), "portal_piercer": ("single",), "celestial_longbow_rifle": ("charged",),
    "abyssal_executioner": ("single", "charged"), "draconic_obliterator": ("single", "charged", "special"),
    "timebreaker": ("single",), "bubble_singularity_cannon": ("charged", "special"),
}


@dataclass(frozen=True)
class Weapon:
    """One weapon of the roster: ``order`` is its place in its category (1 first found, 10 the final one)."""

    id: str
    category: str
    rarity: str
    stage: int
    order: int
    modes: tuple[str, ...]

    @property
    def rank(self) -> int:
        """Its rarity as a number, 0 (common) to 6 (supreme): how richly it is decorated."""
        return RARITIES.index(self.rarity)

    @property
    def charged(self) -> bool:
        """Whether it has a charged shot (bows always do: their draw is the charge)."""
        return "charged" in self.modes

    @property
    def special(self) -> bool:
        """Whether it has a special attack."""
        return "special" in self.modes

    @property
    def switches_modes(self) -> bool:
        """Whether it has more than one firing mode to switch between."""
        return len(self.modes) > 1


_ENTRY = re.compile(r'new Entry\("([a-z_]+)",\s*WeaponCategory\.([A-Z]+),\s*RangerRarity\.([A-Z]+),\s*(\d+),'
                    r'\s*(\d+)\)')


def load(path: Path = ROSTER_JAVA) -> tuple[Weapon, ...]:
    """Every weapon in the roster's order.

    :raises ValueError: if the Java file lists no weapons, an unknown category or rarity, or a weapon the design
        gives no modes
    """
    try:
        text = path.read_text(encoding="utf-8")
    except OSError as error:
        raise ValueError(f"cannot read the roster at {path}: {error}") from error
    weapons = []
    for match in _ENTRY.finditer(text):
        weapon_id, category, rarity, stage, order = match.groups()
        if category not in CATEGORIES or rarity not in RARITIES:
            raise ValueError(f"{weapon_id}: unknown category {category} or rarity {rarity}")
        if weapon_id not in MODES:
            raise ValueError(f"{weapon_id} is in the roster but the design gives it no firing modes")
        weapons.append(Weapon(weapon_id, category, rarity, int(stage), int(order), MODES[weapon_id]))
    if len(weapons) != len(MODES):
        listed = {weapon.id for weapon in weapons}
        raise ValueError(f"the roster and the design disagree: {sorted(set(MODES) ^ listed)}")
    return tuple(weapons)


WEAPONS: tuple[Weapon, ...] = load()
BY_ID: dict[str, Weapon] = {weapon.id: weapon for weapon in WEAPONS}
