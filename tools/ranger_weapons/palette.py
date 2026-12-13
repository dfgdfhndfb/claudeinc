"""Palettes of the ranger's weapons and projectiles: one per model, after the looks in ``docs/ranger/DESIGN.md``
section 2 and the mod's visual style (dark metal with light bevels, energy as an accent, soap film, gold only for
the highest rarities).

A palette gives the body metal and its trim, up to three energies (the first is the weapon's own colour; twin and
triple weapons light their chambers each in its own), crystal, wood, pearl, scales, living flesh, the liquid in its
chambers, its bowstring, and the look of its energy orbs (drawn as soap-film spheres by the game). The model
designer owns the colours; ``paint.py`` turns materials into texels with them.
"""

from __future__ import annotations

from dataclasses import dataclass, replace

from tools.summoner_armor.palette import Tier

RGB = tuple[int, int, int]
RGBA = tuple[int, int, int, int]

WHITE: RGB = (255, 255, 255)
BLACK: RGB = (0, 0, 0)


def mix(first: RGB, second: RGB, share: float) -> RGB:
    """``first`` moved ``share`` (0..1) of the way to ``second``."""
    return tuple(round(a + (b - a) * share) for a, b in zip(first, second))


@dataclass(frozen=True)
class Energy:
    """One energy colour: its body, its white-hot core and its deep shade."""

    body: RGB
    hot: RGB
    deep: RGB

    @staticmethod
    def of(body: RGB, hot: RGB | None = None, deep: RGB | None = None) -> "Energy":
        """An energy from its body colour; the core and the shade are derived unless given."""
        return Energy(body, hot if hot is not None else mix(body, WHITE, 0.72),
                      deep if deep is not None else mix(body, BLACK, 0.58))


@dataclass(frozen=True)
class WeaponPalette:
    """The colours of one model. ``rank`` (0 common .. 6 supreme) sets how richly its metal is engraved.

    ``orb_tint`` and ``core_tint`` are the liquid colours of its bubble orbs and of its energy cores
    (``0xAARRGGBB``); ``film`` the thickness of their soap film, nanometres (thicker films show more colour).
    """

    id: str
    rank: int
    metal: RGB
    metal_light: RGB
    trim: RGB
    energies: tuple[Energy, ...]
    crystal: Energy
    wood: RGB = (118, 74, 44)
    pearl: RGB = (214, 206, 236)
    scale: RGB = (40, 150, 140)
    flesh: RGB = (150, 70, 120)
    liquid: RGBA = (120, 220, 255, 150)
    string: RGB = (226, 240, 250)
    orb_tint: int = 0x4060D0FF
    core_tint: int = 0x90FFFFFF
    film: float = 420.0

    @property
    def accent(self) -> Energy:
        """Its own energy (the first)."""
        return self.energies[0]

    def energy(self, index: int) -> Energy:
        """Energy number ``index``; weapons with fewer energies reuse their last one."""
        return self.energies[min(index, len(self.energies) - 1)]

    def tier(self, energy: int = 0) -> Tier:
        """The palette as a summoner armour tier, so the armour's painting of metal, trim, pearl, channels,
        films, membranes and eyes serves the weapons too (lit by energy number ``energy``)."""
        light = self.energy(energy)
        return Tier(self.id, self.id, min(4, self.rank), metal=self.metal, metal_light=self.metal_light,
                    trim=self.trim, pearl=self.pearl, suit=mix(self.metal, BLACK, 0.5), accent=light.body,
                    accent_hot=light.hot, accent_deep=light.deep, orb_tint=self.orb_tint, film=self.film)

    def crystal_tier(self) -> Tier:
        """The palette as a tier whose energy is its crystal colour (for crystals and ice)."""
        return replace(self.tier(), accent=self.crystal.body, accent_hot=self.crystal.hot,
                       accent_deep=self.crystal.deep)


def _palette(weapon_id: str, rank: int, metal: RGB, trim: RGB, energies: tuple[RGB, ...], *,
             crystal: RGB | None = None, metal_light: RGB | None = None, **extra) -> WeaponPalette:
    """A palette from its main colours: the metal's light, the energies' cores and shades and the crystal are
    derived unless given."""
    lights = tuple(Energy.of(colour) for colour in energies)
    return WeaponPalette(weapon_id, rank, metal=metal,
                         metal_light=metal_light if metal_light is not None else mix(metal, WHITE, 0.42),
                         trim=trim, energies=lights,
                         crystal=Energy.of(crystal) if crystal is not None else lights[0], **extra)


GOLD: RGB = (232, 184, 74)
SILVER: RGB = (196, 206, 222)
BRASS: RGB = (196, 150, 84)
STEEL: RGB = (66, 74, 88)
CYAN: RGB = (90, 220, 235)
TURQUOISE: RGB = (64, 232, 216)
VIOLET: RGB = (154, 75, 224)
BLUE: RGB = (58, 90, 232)
ORANGE: RGB = (255, 150, 50)

PALETTES: dict[str, WeaponPalette] = {p.id: p for p in (
    # Bows.
    _palette("bubblewood_bow", 0, (96, 70, 52), BRASS, (CYAN,), wood=(132, 86, 50), liquid=(150, 225, 255, 120),
             string=(220, 238, 250), orb_tint=0x2870D8FF, film=360.0),
    _palette("serpent_longbow", 1, (26, 58, 60), (176, 150, 82), (TURQUOISE,), scale=(34, 168, 150),
             string=(180, 255, 236), orb_tint=0x4030E8C8, core_tint=0xA040FFE0, film=420.0),
    _palette("rainbow_recurve", 1, (210, 206, 228), (226, 230, 244), ((236, 112, 220), (90, 220, 235),
                                                                       (255, 214, 90)),
             pearl=(236, 226, 250), crystal=(200, 160, 255), string=(255, 236, 252), orb_tint=0x30FFC0F0,
             film=560.0),
    _palette("frostfoam_bow", 2, (150, 168, 190), (226, 236, 248), ((120, 200, 255),), crystal=(150, 216, 255),
             string=(220, 244, 255), liquid=(190, 235, 255, 140), orb_tint=0x40A8E0FF, film=380.0),
    _palette("ember_bubble_bow", 2, (44, 32, 30), (204, 112, 56), (ORANGE, (255, 70, 40)), crystal=(255, 140, 60),
             liquid=(255, 120, 40, 200), string=(255, 200, 120), orb_tint=0x70FF7830, core_tint=0xB0FFA040,
             film=320.0),
    _palette("hydra_splitter", 3, (30, 56, 50), (190, 170, 96), ((90, 240, 170), (60, 210, 255)),
             scale=(52, 150, 110), crystal=(110, 255, 190), string=(190, 255, 220), orb_tint=0x5040F0A0,
             core_tint=0xB070FFC0, film=440.0),
    _palette("abyssal_eclipse_bow", 3, (34, 22, 52), (24, 22, 30), (TURQUOISE, VIOLET), crystal=(150, 90, 230),
             string=(170, 255, 240), orb_tint=0x606020C0, core_tint=0xB040F0E0, film=500.0),
    _palette("celestial_starbow", 4, (226, 226, 236), GOLD, ((255, 226, 140), (190, 220, 255)),
             crystal=(255, 236, 170), pearl=(246, 240, 228), string=(255, 246, 210), orb_tint=0x30FFF0C0,
             core_tint=0xB0FFF4D0, film=520.0),
    _palette("draconic_annihilator", 5, (40, 16, 18), GOLD, ((255, 84, 40), (255, 190, 60)),
             scale=(120, 26, 30), crystal=(255, 110, 60), string=(255, 190, 120), orb_tint=0x70FF5020,
             core_tint=0xC0FFB040, film=360.0),
    _palette("bubble_singularity_bow", 6, (22, 26, 58), GOLD, ((150, 120, 255), (90, 230, 255), (255, 120, 210)),
             crystal=(190, 170, 255), pearl=(200, 196, 246), string=(236, 230, 255), orb_tint=0x403050E0,
             core_tint=0xC0F0E0FF, film=600.0),
    # Crossbows.
    _palette("foam_repeater", 0, (80, 88, 100), (170, 178, 190), (CYAN,), wood=(120, 80, 52),
             liquid=(230, 245, 255, 170), orb_tint=0x30E0F4FF, film=380.0),
    _palette("twinshot_crossbow", 1, (50, 54, 66), BRASS, ((90, 220, 255), (255, 160, 70)), wood=(104, 66, 44),
             orb_tint=0x3060D0FF, film=400.0),
    _palette("hydra_crossbow", 1, (28, 52, 46), (178, 160, 92), ((110, 240, 160),), scale=(48, 140, 100),
             orb_tint=0x4040F0A0, film=430.0),
    _palette("bubble_harpoon", 2, (36, 60, 78), BRASS, ((80, 230, 255),), wood=(96, 64, 44),
             liquid=(140, 230, 255, 130), orb_tint=0x3060E8FF, core_tint=0xA080F0FF, film=400.0),
    _palette("frostbite_launcher", 2, (170, 184, 204), (232, 240, 250), ((70, 150, 255),), crystal=(150, 210, 255),
             liquid=(170, 220, 255, 150), orb_tint=0x4090C8FF, film=380.0),
    _palette("explosive_foam_crossbow", 3, (48, 46, 50), (230, 190, 70), (ORANGE, (255, 220, 90)),
             liquid=(255, 170, 90, 190), orb_tint=0x60FF9040, core_tint=0xB0FFC060, film=340.0),
    _palette("chain_reaper", 3, (30, 28, 36), (90, 86, 104), ((170, 90, 255),), crystal=(170, 110, 255),
             orb_tint=0x608040FF, core_tint=0xB0C090FF, film=480.0),
    _palette("phantom_bolt", 4, (170, 210, 220), (236, 250, 255), ((150, 255, 230), (200, 220, 255)),
             liquid=(190, 245, 240, 110), crystal=(170, 255, 236), orb_tint=0x2090FFE0, core_tint=0x90E0FFF8,
             film=460.0),
    _palette("bubble_beast_launcher", 5, (60, 34, 70), (210, 170, 90), ((255, 110, 200), (255, 230, 90)),
             flesh=(176, 84, 160), liquid=(255, 150, 220, 150), orb_tint=0x50FF70D0, core_tint=0xA0FFB0E8,
             film=500.0),
    _palette("draconic_cataclysm", 6, (34, 14, 16), GOLD, ((255, 80, 36), (255, 200, 70)), scale=(130, 28, 30),
             crystal=(255, 120, 60), orb_tint=0x80FF5020, core_tint=0xD0FFB040, film=360.0),
    # Pistols.
    _palette("soapshot", 0, (150, 160, 176), (210, 218, 228), ((80, 170, 255),), liquid=(130, 200, 255, 150),
             orb_tint=0x3070C0FF, film=380.0),
    _palette("bubble_revolver", 1, (70, 76, 88), BRASS, (CYAN,), wood=(110, 62, 40), orb_tint=0x3060E0FF,
             film=400.0),
    _palette("double_trouble", 1, (44, 46, 56), (186, 190, 200), ((255, 140, 50), (70, 180, 255)),
             liquid=(255, 160, 80, 170), orb_tint=0x40FF9040, film=380.0),
    _palette("foamstorm", 2, (200, 206, 214), (90, 100, 116), ((90, 255, 210),), liquid=(200, 255, 240, 140),
             orb_tint=0x3080FFE0, film=400.0),
    _palette("venom_popper", 2, (52, 30, 64), (120, 200, 90), ((120, 255, 90), (190, 90, 255)),
             liquid=(120, 240, 80, 170), crystal=(160, 255, 110), orb_tint=0x6060E040, core_tint=0xB0A0FF70,
             film=460.0),
    _palette("magma_pop", 3, (40, 30, 28), (210, 120, 60), ((255, 110, 30), (255, 200, 60)),
             liquid=(255, 100, 30, 210), orb_tint=0x80FF6020, core_tint=0xD0FFA030, film=320.0),
    _palette("portal_pistol", 3, (40, 44, 100), (170, 160, 230), ((80, 140, 255), (200, 90, 255)),
             crystal=(150, 130, 255), orb_tint=0x504070FF, core_tint=0xB0C0A0FF, film=520.0),
    _palette("jellyfish_blaster", 4, (90, 70, 140), (210, 220, 250), ((90, 200, 255), (230, 140, 255)),
             liquid=(220, 160, 255, 110), flesh=(200, 140, 230), orb_tint=0x40C080FF, core_tint=0xA0A0E0FF,
             film=480.0),
    _palette("mimic_maw", 5, (70, 32, 60), (226, 210, 180), ((255, 90, 170), (220, 255, 90)), flesh=(150, 56, 110),
             liquid=(255, 120, 190, 150), orb_tint=0x60FF60B0, core_tint=0xB0FFA0D0, film=500.0),
    _palette("sovereign_handcannon", 6, (24, 28, 64), GOLD, ((200, 140, 255), (90, 230, 255), (255, 160, 220)),
             pearl=(220, 210, 250), crystal=(220, 200, 255), orb_tint=0x40F0D0FF, core_tint=0xC0FFFFFF,
             film=620.0),
    # Rifles.
    _palette("bubble_carbine", 0, (70, 82, 98), (160, 172, 186), (CYAN,), orb_tint=0x3060E0FF, film=380.0),
    _palette("foamstorm_ar", 1, (56, 60, 66), (150, 156, 166), ((90, 255, 200),), liquid=(200, 255, 236, 120),
             orb_tint=0x3080FFE0, film=400.0),
    _palette("serpent_assault_rifle", 1, (24, 52, 54), (170, 150, 80), (TURQUOISE, (140, 255, 120)),
             scale=(30, 160, 140), orb_tint=0x4030E8C8, core_tint=0xA040FFE0, film=420.0),
    _palette("frostline", 2, (214, 224, 236), (150, 170, 200), ((90, 180, 255),), crystal=(160, 220, 255),
             liquid=(180, 230, 255, 140), orb_tint=0x40A0D8FF, film=380.0),
    _palette("emberstorm", 2, (110, 30, 26), GOLD, ((255, 120, 30), (255, 210, 80)), liquid=(255, 120, 40, 200),
             orb_tint=0x70FF7020, core_tint=0xC0FFB040, film=320.0),
    _palette("tri_bubble_rifle", 3, (46, 48, 58), (170, 176, 190), ((80, 220, 255), (255, 90, 200), (255, 220, 70)),
             orb_tint=0x40C0A0FF, film=480.0),
    _palette("arc_jelly_rifle", 3, (60, 40, 96), (150, 160, 220), ((120, 170, 255), (210, 110, 255)),
             liquid=(170, 140, 255, 140), flesh=(170, 120, 230), orb_tint=0x508060FF, core_tint=0xB0B0C0FF,
             film=480.0),
    _palette("hivebreaker", 4, (30, 26, 22), (230, 170, 50), ((255, 190, 40), (255, 240, 150)),
             liquid=(255, 200, 70, 170), flesh=(60, 46, 30), orb_tint=0x60FFC040, core_tint=0xB0FFE080,
             film=440.0),
    _palette("draconic_assault", 5, (30, 26, 30), (190, 150, 80), ((255, 90, 40), (255, 180, 60)),
             scale=(110, 28, 30), crystal=(255, 120, 70), orb_tint=0x70FF5020, core_tint=0xC0FFA040, film=360.0),
    _palette("chaotic_bubble_rifle", 6, (36, 20, 54), (210, 190, 240),
             ((220, 90, 255), (90, 230, 255), (255, 200, 80)), crystal=(210, 150, 255), orb_tint=0x50A040FF,
             core_tint=0xC0F0D0FF, film=620.0),
    # Sniper rifles.
    _palette("pearlshot", 0, (180, 186, 200), (226, 230, 240), ((150, 200, 255),), pearl=(236, 230, 246),
             orb_tint=0x30C0D8FF, film=440.0),
    _palette("frostbite_sniper", 1, (150, 176, 204), (224, 236, 250), ((80, 170, 255),), crystal=(160, 220, 255),
             liquid=(180, 230, 255, 140), orb_tint=0x4090D0FF, film=380.0),
    _palette("venom_longshot", 1, (48, 30, 60), (110, 190, 80), ((130, 255, 90), (190, 100, 255)),
             liquid=(120, 240, 80, 170), flesh=(90, 60, 100), orb_tint=0x6060E040, core_tint=0xB0A0FF70,
             film=460.0),
    _palette("bubble_rail", 2, (40, 46, 58), (150, 160, 178), ((80, 230, 255),), orb_tint=0x4050E0FF,
             core_tint=0xC0A0F8FF, film=420.0),
    _palette("portal_piercer", 2, (44, 36, 92), (170, 160, 230), ((170, 90, 255), (80, 150, 255)),
             crystal=(160, 130, 255), orb_tint=0x508050FF, core_tint=0xB0C0A0FF, film=520.0),
    _palette("celestial_longbow_rifle", 3, (228, 228, 236), GOLD, ((255, 226, 140), (190, 220, 255)),
             crystal=(255, 236, 170), pearl=(246, 240, 228), string=(255, 246, 210), orb_tint=0x30FFF0C0,
             core_tint=0xB0FFF4D0, film=520.0),
    _palette("abyssal_executioner", 3, (88, 92, 108), (34, 30, 44), ((170, 80, 255),), crystal=(160, 90, 240),
             orb_tint=0x606020C0, core_tint=0xB0C080FF, film=500.0),
    _palette("draconic_obliterator", 4, (36, 16, 18), GOLD, ((255, 80, 36), (255, 200, 70)), scale=(124, 28, 30),
             crystal=(255, 120, 60), orb_tint=0x80FF5020, core_tint=0xD0FFB040, film=360.0),
    _palette("timebreaker", 5, (22, 30, 70), GOLD, ((255, 214, 110), (110, 200, 255)), crystal=(170, 210, 255),
             orb_tint=0x4070A0FF, core_tint=0xC0FFE8A0, film=540.0),
    _palette("bubble_singularity_cannon", 6, (20, 24, 56), GOLD, ((150, 120, 255), (90, 230, 255), (255, 120, 210)),
             crystal=(190, 170, 255), pearl=(200, 196, 246), orb_tint=0x403050E0, core_tint=0xC0F0E0FF,
             film=640.0),
    # Projectiles and creatures.
    _palette("foam_arrow", 0, (120, 82, 54), (196, 206, 220), (CYAN,), wood=(150, 104, 64), orb_tint=0x3080E0FF),
    _palette("bolt", 1, (70, 76, 90), (180, 188, 200), (CYAN,), wood=(110, 72, 46), orb_tint=0x3060D0FF),
    _palette("bubble_round", 0, (150, 160, 176), (210, 218, 228), ((110, 200, 255),), orb_tint=0x3080D0FF),
    _palette("pearl_round", 1, (190, 194, 210), (236, 236, 246), ((170, 210, 255),), pearl=(240, 234, 250),
             orb_tint=0x30D0E0FF, film=480.0),
    _palette("harpoon", 2, (36, 60, 78), BRASS, ((80, 230, 255),), orb_tint=0x3060E8FF),
    _palette("dragon_bolt", 5, (40, 16, 18), GOLD, ((255, 90, 40), (255, 200, 70)), scale=(130, 30, 30),
             orb_tint=0x80FF5020, core_tint=0xD0FFB040, film=360.0),
    _palette("star", 4, (240, 236, 220), GOLD, ((255, 230, 140),), crystal=(255, 240, 180), orb_tint=0x40FFF0C0,
             core_tint=0xC0FFF8E0),
    _palette("bubble_bee", 4, (34, 28, 22), (240, 180, 50), ((255, 200, 50),), flesh=(250, 190, 50),
             liquid=(220, 240, 255, 90), orb_tint=0x40FFD060),
    _palette("foam_hound", 3, (200, 214, 228), (150, 170, 196), (CYAN,), flesh=(236, 244, 252),
             orb_tint=0x30C0F0FF),
    _palette("jellyfish", 4, (90, 70, 140), (210, 220, 250), ((90, 200, 255), (230, 140, 255)),
             liquid=(220, 160, 255, 110), flesh=(200, 140, 230), orb_tint=0x40C080FF),
    _palette("soapworm", 3, (190, 140, 200), (240, 220, 250), ((255, 150, 220),), flesh=(230, 170, 220),
             orb_tint=0x40FFA0E0, film=480.0),
    _palette("mimic", 5, (70, 32, 60), (226, 210, 180), ((255, 90, 170), (220, 255, 90)), flesh=(150, 56, 110),
             orb_tint=0x60FF60B0, core_tint=0xB0FFA0D0),
    _palette("hydra_head", 3, (28, 52, 46), (178, 160, 92), ((110, 240, 160),), scale=(48, 150, 104),
             orb_tint=0x4040F0A0),
    _palette("bubble_beast", 5, (60, 34, 70), (210, 170, 90), ((255, 110, 200), (255, 230, 90)),
             flesh=(176, 84, 160), orb_tint=0x50FF70D0, core_tint=0xA0FFB0E8, film=500.0),
    _palette("arsenal_gun", 3, (60, 66, 84), (200, 206, 220), (CYAN,), orb_tint=0x3060E0FF),
    _palette("singularity_core", 6, (20, 24, 56), GOLD, ((150, 120, 255), (90, 230, 255), (255, 120, 210)),
             crystal=(190, 170, 255), orb_tint=0x503050E0, core_tint=0xD0F0E0FF, film=640.0),
    _palette("portal_ring", 3, (40, 44, 100), (170, 160, 230), ((80, 140, 255), (200, 90, 255)),
             orb_tint=0x504070FF),
)}


def palette(model_id: str) -> WeaponPalette:
    """The palette of a weapon or projectile.

    :raises KeyError: if the model has none
    """
    try:
        return PALETTES[model_id]
    except KeyError:
        raise KeyError(f"no palette for {model_id}; add one to tools/ranger_weapons/palette.py") from None
