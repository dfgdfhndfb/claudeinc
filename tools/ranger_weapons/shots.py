"""Every weapon's own shot (``geo/ranger/projectile/shot/<weapon_id>``), painted in its weapon's palette, so the
shot tells which weapon fired it and how far up the progression it is (``docs/ranger/LOOK.md`` section 3):

* Common: a plain silhouette, nothing lit;
* Uncommon and Rare: glowing inserts (``glow`` bits);
* Epic: a soap-film sphere (``orb_*``) and crystals;
* Legendary and Mythic: turning rings, floating parts, ``channel`` and ``glow``;
* Supreme: rings in several layers, an energy core sphere (``orb_core_*``), floating crystals.

Shots fly towards -z with their middle at the origin. Arrows are 8-12 pixels long, bolts a little thicker, bullets
2-5, sniper rounds 5-9; the Supreme ones may be larger. Anchors: ``tail`` (where the trail streams from) and
``core`` (the middle). Moving bones: ``body`` (spins about the flight axis), ``ring_<n>``, ``orbit`` with
``float_<n>`` (circling and bobbing), ``wing_<n>``, ``jaw``, ``tentacle_<n>_<k>``, ``heart`` and ``orb_*``
(pulsing), ``flare`` (flickering). One animation each: ``animation.ranger.shot.<weapon_id>.fly`` (a 1 s loop).
"""

from __future__ import annotations

import math
from collections.abc import Callable

from tools.summoner_armor.geometry import Model, Vec3

from .clips import ONE, Clip, spin, uniform, wave
from .kit import Built
from .palette import WeaponPalette
from .parts import Part, Rig, anchor, bezier
from .roster import BY_ID, WEAPONS
from .tidal import SpearParts, spear, spear_flight

FLY = 1.0


class Shot:
    """A shot under construction: the root ``shot``, the spinning ``body`` and the anchors."""

    def __init__(self, weapon_id: str, length: float, *, spin_turns: float = 1.0) -> None:
        self.weapon_id = weapon_id
        self.model = Model(f"ranger_shot_{weapon_id}")
        self.root = Part(self.model, "shot", None, (0.0, 0.0, 0.0))
        self.body = self.root.sub("body", (0.0, 0.0, 0.0))
        self.rig = Rig({"spin": spin_turns, "rings": {}})
        anchor(self.model, "core", "shot", (0.0, 0.0, 0.0))
        anchor(self.model, "tail", "shot", (0.0, 0.0, length / 2.0))
        self.length = length

    @property
    def rank(self) -> int:
        """The weapon's rarity, 0 (common) to 6 (supreme)."""
        return BY_ID[self.weapon_id].rank

    def ring(self, index: int, centre: Vec3, radius: float, material: str, *, axis: str = "z",
             thickness: float = 0.25, depth: float = 0.3, turns: float = 1.0) -> Part:
        """A ring that turns about its axis in flight."""
        part = self.root.sub(f"ring_{index}", centre)
        part.ring(centre, radius, thickness, depth, material, axis=axis, count=max(10, int(radius * 6)))
        self.rig["rings"][f"ring_{index}"] = ("xyz".index(axis), turns)
        return part

    def floats(self, count: int, radius: float, z: float, build: Callable[[Part, Vec3, int], None]) -> None:
        """``count`` parts circling the flight axis at ``radius`` (an ``orbit`` turning, each ``float_<n>``
        bobbing)."""
        orbit = self.root.sub("orbit", (0.0, 0.0, z))
        for index in range(count):
            angle = math.tau * index / count
            point = (radius * math.cos(angle), radius * math.sin(angle), z)
            build(orbit.sub(f"float_{index}", point), point, index)

    def heart(self, centre: Vec3, radius: float, material: str = "glow") -> Part:
        """A lit heart inside the shot that pulses."""
        part = self.root.sub("heart", centre)
        part.prism(centre, radius, radius * 2.0, material, sides=8)
        part.prism(centre, radius, radius * 2.0, material, sides=8, axis="x")
        return part

    def flare(self, centre: Vec3, size: Vec3, material: str = "glow") -> Part:
        """A lit insert that flickers."""
        part = self.root.sub("flare", centre)
        part.box(centre, size, material)
        return part

    def built(self) -> Built:
        """The finished shot."""
        return Built(self.model, self.rig)


# ---------------------------------------------------------------------------------------------------------------
# Shared pieces
# ---------------------------------------------------------------------------------------------------------------

def _shaft(part: Part, back: float, front: float, thickness: float, material: str) -> None:
    part.span((0.0, 0.0, back), (0.0, 0.0, front), thickness, thickness, material)


def _fletching(part: Part, z: float, length: float, material: str, *, vanes: int = 3, size: float = 0.6) -> None:
    for index in range(vanes):
        angle = 360.0 * index / vanes + 90.0
        rad = math.radians(angle)
        part.box((size * 0.6 * math.cos(rad), size * 0.6 * math.sin(rad), z), (size * 1.2, 0.08, length), material,
                 rotation=(0.0, 0.0, angle))


def _point(part: Part, z: float, width: float, length: float, material: str) -> None:
    """A diamond arrowhead: a broad tier and a narrow tip."""
    part.box((0.0, 0.0, z), (width, width, length * 0.6), material, rotation=(0.0, 0.0, 45.0))
    part.box((0.0, 0.0, z - length * 0.45), (width * 0.55, width * 0.55, length * 0.45), material,
             rotation=(0.0, 0.0, 45.0))


def _crystal_float(part: Part, point: Vec3, index: int) -> None:
    part.crystal(f"crystal_float_{index}", (point[0], point[1] - 0.5, point[2]), 1.0, 0.45)


def _bubble_float(part: Part, point: Vec3, index: int) -> None:
    part.orb(f"orb_float_{index}", point, 0.35)


# ---------------------------------------------------------------------------------------------------------------
# Bows: arrows
# ---------------------------------------------------------------------------------------------------------------

def bubblewood_bow(palette: WeaponPalette) -> Built:
    shot = Shot("bubblewood_bow", 9.0, spin_turns=1.0)
    _shaft(shot.body, 4.5, -3.0, 0.4, "wood")
    _point(shot.body, -3.3, 0.8, 1.2, "trim")
    shot.body.orb("orb_tip", (0.0, 0.0, -4.3), 0.6)
    _fletching(shot.body, 3.4, 2.0, "film")
    shot.body.box((0.0, 0.0, 4.4), (0.5, 0.5, 0.3), "trim")
    return shot.built()


def serpent_longbow(palette: WeaponPalette) -> Built:
    shot = Shot("serpent_longbow", 10.0)
    _shaft(shot.body, 4.8, -3.0, 0.45, "scale")
    fang = bezier([(0.0, 0.0, -3.0), (0.0, 0.5, -4.2), (0.0, -0.1, -5.2)], 3)
    shot.body.sweep(fang, [0.6, 0.45, 0.3], [0.7, 0.5, 0.35], "tooth", overlap=0.15)
    shot.flare((0.0, -0.1, -5.1), (0.25, 0.25, 0.3))
    _fletching(shot.body, 3.8, 2.2, "scale")
    shot.body.box((0.0, 0.0, -2.6), (0.7, 0.7, 0.3), "glow")
    return shot.built()


def rainbow_recurve(palette: WeaponPalette) -> Built:
    shot = Shot("rainbow_recurve", 9.5)
    _shaft(shot.body, 4.6, -3.0, 0.38, "pearl")
    shot.body.box((0.0, 0.0, -3.6), (1.1, 1.1, 1.4), "rainbow", rotation=(0.0, 0.0, 45.0))
    shot.body.box((0.0, 0.0, -4.6), (0.6, 0.6, 0.9), "rainbow", rotation=(0.0, 0.0, 45.0))
    for index in range(3):
        angle = 90.0 + index * 120.0
        rad = math.radians(angle)
        shot.body.box((0.4 * math.cos(rad), 0.4 * math.sin(rad), 3.5), (0.8, 0.08, 2.0), f"glow:{index}",
                      rotation=(0.0, 0.0, angle))
    return shot.built()


def frostfoam_bow(palette: WeaponPalette) -> Built:
    shot = Shot("frostfoam_bow", 10.0)
    _shaft(shot.body, 4.8, -2.8, 0.42, "metal")
    shot.body.crystal("crystal_head", (0.0, 0.0, -2.8), 2.4, 1.0, (90.0, 0.0, 0.0), material="ice")
    for index, z in enumerate((-1.0, 0.8, 2.4)):
        shot.body.box((0.0, 0.0, z), (0.9, 0.25, 0.25), "ice", rotation=(0.0, 0.0, 45.0 + index * 30.0))
    shot.flare((0.0, 0.0, -3.6), (0.3, 0.3, 0.6))
    _fletching(shot.body, 3.8, 2.0, "ice")
    return shot.built()


def ember_bubble_bow(palette: WeaponPalette) -> Built:
    shot = Shot("ember_bubble_bow", 10.0)
    _shaft(shot.body, 4.8, -2.4, 0.45, "dark")
    shot.body.prism((0.0, 0.0, -3.4), 0.7, 2.0, "film", sides=8)
    shot.body.prism((0.0, 0.0, -3.4), 0.5, 1.8, "magma", sides=8, spin=22.5)
    shot.body.prism((0.0, 0.0, -4.6), 0.5, 0.5, "trim", sides=8)
    shot.body.prism((0.0, 0.0, -2.3), 0.8, 0.3, "trim", sides=8)
    shot.flare((0.0, 0.0, -5.0), (0.3, 0.3, 0.5))
    _fletching(shot.body, 3.8, 2.0, "glow")
    return shot.built()


def hydra_splitter(palette: WeaponPalette) -> Built:
    shot = Shot("hydra_splitter", 11.0)
    _shaft(shot.body, 5.2, -1.6, 0.45, "scale")
    shot.body.orb("orb_split", (0.0, 0.0, -1.8), 0.7)
    for index, (dx, dy) in enumerate(((0.0, 1.2), (-1.0, -0.6), (1.0, -0.6))):
        neck = bezier([(0.0, 0.0, -2.0), (dx * 0.6, dy * 0.6, -3.2), (dx, dy, -4.4)], 2)
        shot.body.sweep(neck, 0.3, 0.3, "scale", overlap=0.1)
        shot.body.box((dx, dy, -4.9), (0.6, 0.6, 1.0), "scale", rotation=(0.0, 0.0, 45.0), seed=index)
        shot.body.box((dx, dy, -5.5), (0.25, 0.25, 0.4), "glow")
    shot.body.crystal("crystal_fletch", (0.0, 0.0, 4.4), 1.4, 0.5, (-90.0, 0.0, 0.0))
    _fletching(shot.body, 4.2, 1.8, "scale")
    return shot.built()


def abyssal_eclipse_bow(palette: WeaponPalette) -> Built:
    shot = Shot("abyssal_eclipse_bow", 11.0)
    _shaft(shot.body, 5.0, -2.8, 0.4, "dark")
    shot.body.box((0.0, 0.0, -3.8), (0.2, 1.6, 2.2), "dark_silver")
    shot.body.box((0.0, 0.0, -5.0), (0.15, 0.8, 0.9), "dark_silver", rotation=(45.0, 0.0, 0.0))
    shot.ring(0, (0.0, 0.0, -1.4), 0.9, "channel", turns=2.0)
    shot.body.orb("orb_eclipse", (0.0, 0.0, 1.0), 0.55)
    shot.body.crystal("crystal_fin", (0.0, 0.3, 3.6), 1.4, 0.5, (-70.0, 0.0, 0.0))
    _fletching(shot.body, 4.0, 2.0, "dark")
    return shot.built()


def celestial_starbow(palette: WeaponPalette) -> Built:
    shot = Shot("celestial_starbow", 12.0)
    _shaft(shot.body, 4.2, -2.6, 0.4, "gold")
    star = shot.root.sub("heart", (0.0, 0.0, -3.6))
    for index in range(5):
        star.crystal(f"crystal_ray_{index}", (0.0, 0.0, -3.6), 1.6, 0.6, (0.0, 0.0, index * 72.0))
    shot.ring(0, (0.0, 0.0, -3.6), 1.7, "channel", turns=1.0)
    shot.body.span((0.0, 0.3, 2.0), (0.0, 0.3, -2.0), 0.12, 0.12, "channel")
    # A tail of little stars streaming behind.
    trail = shot.root.sub("orbit", (0.0, 0.0, 5.0))
    for index, (x, y, z) in enumerate(((0.4, 0.3, 4.4), (-0.5, -0.2, 5.4), (0.2, -0.5, 6.2))):
        floater = trail.sub(f"float_{index}", (x, y, z))
        floater.crystal(f"crystal_float_{index}", (x, y - 0.4, z), 0.8 - index * 0.15, 0.4)
    return shot.built()


def draconic_annihilator(palette: WeaponPalette) -> Built:
    shot = Shot("draconic_annihilator", 12.0, spin_turns=0.0)
    _shaft(shot.body, 4.4, -2.4, 0.5, "gold")
    head = shot.root.sub("head", (0.0, 0.0, -3.0))
    head.box((0.0, 0.3, -3.8), (1.6, 1.0, 2.2), "scale")
    head.box((0.0, 0.8, -3.4), (1.1, 0.4, 1.4), "scale", seed=2)
    for sign in (-1, 1):
        head.box((sign * 0.82, 0.45, -4.2), (0.1, 0.3, 0.4), "eye")
        head.rod((sign * 0.5, 0.8, -2.8), (sign * 0.9, 1.6, -1.8), 0.3, 0.3, "gold")
    jaw = shot.root.sub("jaw", (0.0, -0.2, -2.8))
    jaw.box((0.0, -0.4, -3.9), (1.3, 0.4, 2.0), "scale")
    for index in range(4):
        angle = math.radians(60.0 + index * 20.0)
        shot.body.box((0.0, 0.8 * math.sin(angle), -1.6 + index * 1.2), (0.3, 1.3, 0.9), "magma",
                      rotation=(-30.0, 0.0, 0.0))
    shot.ring(0, (0.0, 0.0, 0.6), 1.0, "channel", turns=2.0)
    shot.floats(2, 1.3, 2.8, lambda part, point, index: part.box(point, (0.4, 0.4, 0.4), "magma"))
    return shot.built()


def bubble_singularity_bow(palette: WeaponPalette) -> Built:
    shot = Shot("bubble_singularity_bow", 13.0, spin_turns=0.5)
    _shaft(shot.body, 5.0, -2.6, 0.45, "gold")
    shot.body.orb("orb_core_singularity", (0.0, 0.0, -4.0), 1.4)
    shot.heart((0.0, 0.0, -4.0), 0.5)
    shot.ring(0, (0.0, 0.0, -4.0), 1.8, "gold", axis="z", turns=1.0)
    shot.ring(1, (0.0, 0.0, -4.0), 2.1, "channel:1", axis="x", turns=-2.0)
    shot.ring(2, (0.0, 0.0, -4.0), 2.4, "channel:2", axis="y", turns=1.5)
    for index, z in enumerate((-0.6, 1.4)):
        shot.ring(3 + index, (0.0, 0.0, z), 0.8, "channel", turns=3.0 - index)
    shot.floats(3, 1.6, 3.6, _crystal_float)
    _fletching(shot.body, 4.4, 1.8, "film")
    return shot.built()


def divine_tidebreaker(palette: WeaponPalette) -> Built:
    """A javelin of compressed water, the Tidebreaker Spear's own shape (``tidal.spear``) without its extras: a
    full draw looses it twice as large."""
    shot = Shot("divine_tidebreaker", 12.0, spin_turns=0.5)
    shot.rig["spear"] = spear(shot.root, 12.0, rich=False)
    return shot.built()


# ---------------------------------------------------------------------------------------------------------------
# Crossbows: bolts
# ---------------------------------------------------------------------------------------------------------------

def foam_repeater(palette: WeaponPalette) -> Built:
    shot = Shot("foam_repeater", 8.0)
    _shaft(shot.body, 3.8, -2.4, 0.5, "wood")
    shot.body.box((0.0, 0.0, -3.0), (1.2, 1.2, 1.4), "foam")
    shot.body.box((0.0, 0.0, -3.7), (0.8, 0.8, 0.6), "foam", seed=2)
    shot.body.box((0.0, 0.0, -2.2), (0.7, 0.7, 0.3), "trim")
    _fletching(shot.body, 3.0, 1.6, "foam", vanes=4)
    return shot.built()


def twinshot_crossbow(palette: WeaponPalette) -> Built:
    shot = Shot("twinshot_crossbow", 8.0)
    for x in (-0.45, 0.45):
        shot.body.span((x, 0.0, 3.8), (x, 0.0, -2.6), 0.4, 0.4, "metal")
        shot.body.box((x, 0.0, -3.1), (0.6, 0.6, 1.0), "trim", rotation=(0.0, 0.0, 45.0))
        shot.body.box((x, 0.0, -3.7), (0.25, 0.25, 0.3), "glow")
    for z in (-1.4, 1.6):
        shot.body.box((0.0, 0.0, z), (1.4, 0.35, 0.35), "trim")
    _fletching(shot.body, 3.0, 1.4, "wood", vanes=2, size=0.9)
    return shot.built()


def hydra_crossbow(palette: WeaponPalette) -> Built:
    shot = Shot("hydra_crossbow", 8.5)
    _shaft(shot.body, 4.0, -2.2, 0.5, "metal")
    for index, angle in enumerate((90.0, 210.0, 330.0)):
        rad = math.radians(angle)
        tip = (0.7 * math.cos(rad), 0.7 * math.sin(rad), -4.0)
        shot.body.rod((0.0, 0.0, -2.2), tip, 0.3, 0.3, "scale")
        shot.body.box(tip, (0.45, 0.45, 0.6), "scale", seed=index)
        shot.body.box((tip[0], tip[1], tip[2] - 0.35), (0.2, 0.2, 0.2), "glow")
    _fletching(shot.body, 3.2, 1.6, "scale")
    return shot.built()


def bubble_harpoon(palette: WeaponPalette) -> Built:
    shot = Shot("bubble_harpoon", 9.0, spin_turns=0.5)
    _shaft(shot.body, 4.4, -2.2, 0.55, "metal")
    _point(shot.body, -2.9, 1.0, 1.6, "trim")
    for angle in (45.0, 135.0, 225.0, 315.0):
        rad = math.radians(angle)
        shot.body.box((0.6 * math.cos(rad), 0.6 * math.sin(rad), -1.8), (0.25, 0.25, 1.2), "trim",
                      rotation=(0.0, 0.0, angle))
    shot.body.prism((0.0, 0.0, 4.6), 0.45, 0.5, "trim")
    shot.flare((0.0, 0.0, 5.2), (0.25, 0.25, 0.8))
    shot.body.box((0.0, 0.0, -0.6), (0.7, 0.7, 0.3), "glow")
    return shot.built()


def frostbite_launcher(palette: WeaponPalette) -> Built:
    shot = Shot("frostbite_launcher", 8.5)
    _shaft(shot.body, 4.0, -2.0, 0.5, "metal")
    shot.body.box((0.0, 0.0, -2.8), (1.2, 1.2, 1.6), "ice", rotation=(0.0, 0.0, 45.0))
    shot.body.box((0.0, 0.0, -3.9), (0.6, 0.6, 1.0), "ice", rotation=(0.0, 0.0, 45.0))
    shot.flare((0.0, 0.0, -2.8), (0.4, 0.4, 0.8))
    _fletching(shot.body, 3.2, 1.6, "ice", vanes=4)
    return shot.built()


def explosive_foam_crossbow(palette: WeaponPalette) -> Built:
    shot = Shot("explosive_foam_crossbow", 9.0, spin_turns=0.5)
    _shaft(shot.body, 4.2, -1.4, 0.5, "metal")
    shot.body.orb("orb_bomb", (0.0, 0.0, -2.8), 1.3)
    shot.body.prism((0.0, 0.0, -2.8), 0.8, 1.2, "foam", sides=8)
    shot.body.prism((0.0, 0.0, -1.4), 0.7, 0.4, "trim", sides=8)
    shot.flare((0.0, 0.0, -4.3), (0.3, 0.3, 0.5))
    shot.body.crystal("crystal_fin", (0.0, 0.4, 3.0), 1.2, 0.5, (-60.0, 0.0, 0.0))
    _fletching(shot.body, 3.4, 1.6, "trim")
    return shot.built()


def chain_reaper(palette: WeaponPalette) -> Built:
    shot = Shot("chain_reaper", 10.0, spin_turns=0.5)
    _shaft(shot.body, 3.0, -2.2, 0.5, "dark_silver")
    shot.body.crystal("crystal_head", (0.0, 0.0, -2.2), 2.0, 0.9, (90.0, 0.0, 0.0))
    shot.body.orb("orb_link", (0.0, 0.0, -0.8), 0.5)
    # Chain links trailing behind, each a float bobbing on its own.
    trail = shot.root.sub("orbit", (0.0, 0.0, 3.0))
    for index in range(3):
        z = 3.4 + index * 0.9
        link = trail.sub(f"float_{index}", (0.0, 0.0, z))
        link.box((0.0, 0.0, z), (0.15 if index % 2 else 0.7, 0.7 if index % 2 else 0.15, 0.9), "dark_silver")
        link.box((0.0, 0.0, z), (0.1, 0.1, 0.6), "channel")
    return shot.built()


def phantom_bolt(palette: WeaponPalette) -> Built:
    shot = Shot("phantom_bolt", 9.5, spin_turns=0.5)
    _shaft(shot.body, 4.2, -2.2, 0.55, "ghost")
    shot.body.span((0.0, 0.0, 3.6), (0.0, 0.0, -2.0), 0.2, 0.2, "channel")
    shot.body.box((0.0, 0.0, -3.0), (1.0, 1.0, 1.6), "ghost", rotation=(0.0, 0.0, 45.0))
    shot.heart((0.0, 0.0, -3.0), 0.3)
    shot.ring(0, (0.0, 0.0, -1.0), 0.8, "channel", turns=2.0)
    shot.floats(3, 1.0, 2.0, _bubble_float)
    _fletching(shot.body, 3.6, 1.6, "ghost")
    return shot.built()


def bubble_beast_launcher(palette: WeaponPalette) -> Built:
    shot = Shot("bubble_beast_launcher", 6.0, spin_turns=0.0)
    shot.body.orb("orb_beast", (0.0, 0.0, 0.0), 1.8)
    shot.body.prism((0.0, 0.0, 0.0), 1.0, 1.4, "jelly", sides=8)
    for index, (x, y) in enumerate(((0.6, 0.6), (-0.6, 0.6), (0.0, 1.1))):
        eye = shot.body.sub(f"eye_{index}", (x, y, -1.6))
        eye.box((x, y, -1.6), (0.4, 0.4, 0.3), "eye")
    jaw = shot.root.sub("jaw", (0.0, -0.5, -1.2))
    jaw.box((0.0, -0.7, -1.6), (1.2, 0.3, 0.6), "flesh")
    for index, sign in enumerate((1, -1)):
        parent = shot.root.sub(f"tentacle_{index}", (sign * 1.2, -0.6, 1.0))
        x = sign * 1.2
        for segment in range(3):
            node = parent.sub(f"tentacle_{index}_{segment}", (x, -0.6, 1.0 + segment * 0.7))
            node.box((x, -0.6, 1.35 + segment * 0.7), (0.3, 0.3, 0.8), "flesh")
            parent = node
    shot.ring(0, (0.0, 0.0, 0.0), 2.1, "channel", axis="y", turns=1.0)
    return shot.built()


def draconic_cataclysm(palette: WeaponPalette) -> Built:
    shot = Shot("draconic_cataclysm", 13.0, spin_turns=0.0)
    _shaft(shot.body, 5.2, -2.0, 0.8, "gold")
    shot.body.span((0.0, 0.5, 4.6), (0.0, 0.5, -1.6), 0.3, 0.3, "channel")
    skull = shot.root.sub("head", (0.0, 0.0, -2.4))
    skull.box((0.0, 0.4, -3.6), (2.2, 1.4, 2.6), "scale")
    skull.box((0.0, 1.2, -3.0), (1.6, 0.5, 1.6), "scale", seed=2)
    for sign in (-1, 1):
        skull.box((sign * 1.12, 0.6, -4.0), (0.1, 0.4, 0.6), "eye")
        skull.rod((sign * 0.7, 1.1, -2.4), (sign * 1.3, 2.3, -1.0), 0.4, 0.4, "gold")
    jaw = shot.root.sub("jaw", (0.0, -0.3, -2.4))
    jaw.box((0.0, -0.6, -3.7), (1.8, 0.5, 2.4), "scale")
    shot.body.orb("orb_core_cataclysm", (0.0, 0.0, -0.6), 1.2)
    shot.heart((0.0, 0.0, -0.6), 0.45, "magma")
    shot.ring(0, (0.0, 0.0, -0.6), 1.6, "gold", turns=1.0)
    shot.ring(1, (0.0, 0.0, -0.6), 1.9, "channel", axis="x", turns=-2.0)
    shot.ring(2, (0.0, 0.0, 2.6), 1.0, "channel:1", turns=2.0)
    shot.floats(4, 1.8, 4.2, lambda part, point, index: part.box(point, (0.4, 0.8, 0.4), "gold",
                                                                  rotation=(0.0, 45.0, 0.0)))
    return shot.built()


# ---------------------------------------------------------------------------------------------------------------
# Pistols: bubble bullets
# ---------------------------------------------------------------------------------------------------------------

def soapshot(palette: WeaponPalette) -> Built:
    shot = Shot("soapshot", 3.4, spin_turns=0.0)
    shot.body.prism((0.0, 0.0, -0.2), 1.0, 1.6, "jelly", sides=8)
    shot.body.prism((0.0, 0.0, -0.2), 0.8, 2.0, "jelly", sides=8, axis="y")
    shot.body.prism((0.0, 0.0, 1.1), 0.55, 1.0, "jelly", sides=8)
    shot.body.prism((0.0, 0.0, 1.8), 0.25, 0.6, "jelly", sides=8)
    return shot.built()


def bubble_revolver(palette: WeaponPalette) -> Built:
    shot = Shot("bubble_revolver", 3.6, spin_turns=2.0)
    shot.body.prism((0.0, 0.0, 0.0), 0.75, 2.4, "trim", sides=8)
    shot.body.prism((0.0, 0.0, -1.4), 0.55, 0.5, "trim", sides=8, spin=22.5)
    shot.body.prism((0.0, 0.0, 1.4), 0.55, 0.5, "trim", sides=8, spin=22.5)
    shot.body.prism((0.0, 0.0, 0.0), 0.82, 0.5, "glow", sides=8)
    return shot.built()


def double_trouble(palette: WeaponPalette) -> Built:
    shot = Shot("double_trouble", 3.8, spin_turns=1.0)
    shot.body.prism((0.0, 0.0, 0.0), 1.2, 2.2, "jelly", sides=8)
    shot.heart((0.0, 0.0, 0.0), 0.45)
    shot.body.box((0.0, 0.0, 0.0), (0.4, 0.4, 2.6), "glow:1")
    return shot.built()


def foamstorm(palette: WeaponPalette) -> Built:
    shot = Shot("foamstorm", 3.5, spin_turns=1.5)
    # Round foam puffs (each an octagon turned on two axes), the lead one lit from inside.
    for index, (x, y, z, radius) in enumerate(((0.0, 0.0, -0.6, 0.75), (0.6, 0.4, 0.6, 0.55),
                                               (-0.6, -0.3, 0.7, 0.5))):
        shot.body.prism((x, y, z), radius, radius * 1.5, "foam", sides=8, seed=index)
        shot.body.prism((x, y, z), radius * 0.95, radius * 1.6, "foam", sides=8, axis="y", seed=index + 3)
    shot.flare((0.0, 0.0, -0.6), (0.5, 0.5, 1.3))
    return shot.built()


def venom_popper(palette: WeaponPalette) -> Built:
    shot = Shot("venom_popper", 3.6, spin_turns=1.0)
    shot.body.prism((0.0, 0.0, 0.0), 1.1, 2.0, "venom_glass", sides=8)
    shot.body.prism((0.0, 0.0, 0.0), 0.9, 2.2, "venom_glass", sides=8, axis="y")
    for angle in (0.0, 90.0, 180.0, 270.0):
        rad = math.radians(angle)
        shot.body.box((1.1 * math.cos(rad), 1.1 * math.sin(rad), 0.0), (0.3, 0.3, 0.6), "dark",
                      rotation=(0.0, 0.0, angle))
    shot.heart((0.0, 0.0, 0.0), 0.35)
    return shot.built()


def magma_pop(palette: WeaponPalette) -> Built:
    shot = Shot("magma_pop", 4.4, spin_turns=2.0)
    shot.body.prism((0.0, 0.0, 0.2), 0.8, 2.6, "magma", sides=8)
    shot.body.prism((0.0, 0.0, -1.3), 0.55, 0.6, "magma", sides=8, spin=22.5)
    shot.body.prism((0.0, 0.0, 1.6), 0.9, 0.4, "trim", sides=8)
    shot.body.orb("orb_heat", (0.0, 0.0, -0.2), 1.25)
    for angle in (0.0, 120.0, 240.0):
        rad = math.radians(angle)
        shot.body.crystal(f"crystal_fin_{int(angle)}", (0.8 * math.cos(rad), 0.8 * math.sin(rad), 1.4), 1.0, 0.35,
                          (0.0, 0.0, angle - 90.0))
    return shot.built()


def portal_pistol(palette: WeaponPalette) -> Built:
    shot = Shot("portal_pistol", 3.0, spin_turns=0.0)
    shot.body.orb("orb_portal", (0.0, 0.0, 0.0), 0.8)
    shot.ring(0, (0.0, 0.0, 0.0), 1.3, "channel", turns=2.0)
    shot.ring(1, (0.0, 0.0, 0.0), 1.0, "channel:1", axis="x", turns=-3.0)
    shot.body.crystal("crystal_spark", (0.0, 0.0, -0.4), 0.9, 0.4, (90.0, 0.0, 0.0))
    return shot.built()


def jellyfish_blaster(palette: WeaponPalette) -> Built:
    shot = Shot("jellyfish_blaster", 4.6, spin_turns=0.0)
    bell = shot.root.sub("heart", (0.0, 0.0, -0.6))
    for index, (z, radius) in enumerate(((-0.2, 1.4), (-0.8, 1.2), (-1.3, 0.8))):
        bell.ring((0.0, 0.0, z), radius - 0.25, 0.25, 0.6, "jelly", axis="z", count=10, seed=index)
    bell.prism((0.0, 0.0, -1.6), 0.5, 0.3, "jelly")
    bell.orb("orb_core_jelly", (0.0, 0.0, -0.7), 0.5)
    shot.ring(0, (0.0, 0.0, 0.0), 1.3, "channel", turns=1.0)
    for index in range(4):
        angle = math.tau * index / 4 + 0.6
        x, y = 0.8 * math.cos(angle), 0.8 * math.sin(angle)
        parent = shot.root.sub(f"tentacle_{index}", (x, y, 0.3))
        z = 0.3
        for segment in range(2):
            node = parent.sub(f"tentacle_{index}_{segment}", (x, y, z))
            node.box((x, y, z + 0.55), (0.18, 0.18, 1.1), "membrane")
            parent = node
            z += 1.0
    return shot.built()


def mimic_maw(palette: WeaponPalette) -> Built:
    shot = Shot("mimic_maw", 4.4, spin_turns=0.0)
    shot.body.box((0.0, 0.4, 0.2), (2.4, 1.1, 2.6), "wood")
    shot.body.box((0.0, 0.4, -1.12), (0.4, 0.4, 0.1), "gold")
    for index in range(4):
        shot.body.box((-0.8 + index * 0.55, -0.25, -1.0), (0.22, 0.4, 0.22), "tooth")
    for index, x in enumerate((-0.55, 0.55)):
        eye = shot.body.sub(f"eye_{index}", (x, 1.1, -0.6))
        eye.box((x, 1.1, -0.6), (0.4, 0.35, 0.4), "eye")
    jaw = shot.root.sub("jaw", (0.0, -0.2, 1.4))
    jaw.box((0.0, -0.6, 0.2), (2.3, 0.8, 2.5), "wood")
    for index in range(4):
        jaw.box((-0.8 + index * 0.55, -0.1, -0.9), (0.22, 0.35, 0.22), "tooth")
    shot.body.orb("orb_core_mimic", (0.0, -0.1, 0.0), 0.6)
    shot.ring(0, (0.0, 0.0, 0.2), 1.9, "channel", axis="y", turns=1.0)
    shot.floats(2, 1.6, 0.8, _bubble_float)
    return shot.built()


def sovereign_handcannon(palette: WeaponPalette) -> Built:
    shot = Shot("sovereign_handcannon", 6.0, spin_turns=0.25)
    shot.body.orb("orb_core_royal", (0.0, 0.0, 0.0), 1.6)
    shot.heart((0.0, 0.0, 0.0), 0.5)
    crown = shot.root.sub("crown", (0.0, 1.5, 0.0))
    crown.ring((0.0, 1.5, 0.0), 0.9, 0.25, 0.4, "gold", axis="y", count=10)
    for index in range(5):
        angle = math.tau * index / 5
        crown.box((1.0 * math.cos(angle), 2.0, 1.0 * math.sin(angle)), (0.25, 0.8, 0.25), "gold",
                  rotation=(0.0, 45.0, 0.0))
    shot.ring(0, (0.0, 0.0, 0.0), 2.0, "gold", turns=1.0)
    shot.ring(1, (0.0, 0.0, 0.0), 2.3, "channel:1", axis="x", turns=-1.5)
    shot.ring(2, (0.0, 0.0, 0.0), 2.6, "channel:2", axis="y", turns=2.0)
    shot.floats(4, 2.6, 0.6, _crystal_float)
    return shot.built()


# ---------------------------------------------------------------------------------------------------------------
# Rifles: tracers
# ---------------------------------------------------------------------------------------------------------------

def bubble_carbine(palette: WeaponPalette) -> Built:
    shot = Shot("bubble_carbine", 3.2, spin_turns=2.0)
    shot.body.prism((0.0, 0.0, 0.3), 0.6, 2.0, "metal", sides=8)
    shot.body.prism((0.0, 0.0, -1.0), 0.4, 0.6, "metal", sides=8, spin=22.5)
    shot.body.prism((0.0, 0.0, -0.2), 0.7, 0.4, "jelly", sides=8)
    return shot.built()


def foamstorm_ar(palette: WeaponPalette) -> Built:
    shot = Shot("foamstorm_ar", 4.2, spin_turns=2.0)
    shot.body.prism((0.0, 0.0, -0.4), 0.55, 2.0, "foam", sides=8)
    shot.body.prism((0.0, 0.0, -1.6), 0.35, 0.5, "foam", sides=8)
    shot.flare((0.0, 0.0, 1.4), (0.35, 0.35, 1.6))
    return shot.built()


def serpent_assault_rifle(palette: WeaponPalette) -> Built:
    shot = Shot("serpent_assault_rifle", 4.4, spin_turns=2.0)
    shot.body.prism((0.0, 0.0, 0.4), 0.55, 2.4, "scale", sides=8)
    shot.body.sweep(bezier([(0.0, 0.0, -0.8), (0.0, 0.3, -1.6), (0.0, -0.1, -2.2)], 2), [0.45, 0.3], [0.5, 0.3],
                    "tooth", overlap=0.1)
    shot.flare((0.0, 0.0, 1.8), (0.3, 0.3, 0.6))
    return shot.built()


def frostline(palette: WeaponPalette) -> Built:
    shot = Shot("frostline", 4.6, spin_turns=2.0)
    shot.body.box((0.0, 0.0, -0.2), (0.8, 0.8, 2.6), "ice", rotation=(0.0, 0.0, 45.0))
    shot.body.box((0.0, 0.0, -1.7), (0.4, 0.4, 0.8), "ice", rotation=(0.0, 0.0, 45.0))
    shot.flare((0.0, 0.0, 1.6), (0.3, 0.3, 1.2))
    return shot.built()


def emberstorm(palette: WeaponPalette) -> Built:
    shot = Shot("emberstorm", 4.6, spin_turns=2.0)
    shot.body.prism((0.0, 0.0, -0.4), 0.6, 1.8, "magma", sides=8)
    shot.body.prism((0.0, 0.0, -1.5), 0.4, 0.5, "gold", sides=8)
    shot.flare((0.0, 0.0, 1.2), (0.45, 0.45, 1.6))
    return shot.built()


def tri_bubble_rifle(palette: WeaponPalette) -> Built:
    shot = Shot("tri_bubble_rifle", 3.6, spin_turns=1.0)
    for index in range(3):
        angle = math.radians(90.0 + index * 120.0)
        point = (0.7 * math.cos(angle), 0.7 * math.sin(angle), (index - 1) * 0.7)
        shot.body.orb(f"orb_bubble_{index}", point, 0.65)
        shot.body.box(point, (0.35, 0.35, 0.35), f"glow:{index}")
    shot.body.crystal("crystal_spark", (0.0, 0.0, -0.3), 1.0, 0.35, (90.0, 0.0, 0.0))
    return shot.built()


def arc_jelly_rifle(palette: WeaponPalette) -> Built:
    shot = Shot("arc_jelly_rifle", 4.0, spin_turns=1.0)
    shot.body.orb("orb_jelly", (0.0, 0.0, 0.0), 1.0)
    shot.body.prism((0.0, 0.0, 0.0), 0.6, 1.0, "jelly", sides=8)
    for index in range(3):
        angle = 90.0 + index * 120.0
        shot.body.crystal(f"crystal_arc_{index}", (0.0, 0.0, 0.0), 1.6, 0.3, (0.0, 0.0, angle))
    shot.heart((0.0, 0.0, 0.0), 0.25)
    return shot.built()


def hivebreaker(palette: WeaponPalette) -> Built:
    shot = Shot("hivebreaker", 4.0, spin_turns=0.0)
    for index, z in enumerate((-0.9, 0.0, 0.9)):
        shot.body.box((0.0, 0.0, z), (1.1 - 0.1 * index, 1.0 - 0.1 * index, 0.9), "dark" if index % 2 else "gold")
    shot.body.box((0.0, 0.1, -1.6), (0.8, 0.7, 0.6), "dark")
    for sign in (-1, 1):
        shot.body.box((sign * 0.35, 0.2, -1.9), (0.2, 0.25, 0.1), "eye")
    for index, sign in enumerate((1, -1)):
        wing = shot.root.sub(f"wing_{index}", (sign * 0.3, 0.5, -0.4))
        wing.box((sign * 1.1, 0.7, -0.2), (1.6, 0.06, 1.0), "membrane")
    stinger = shot.body.sub("flare", (0.0, -0.1, 1.6))
    stinger.box((0.0, -0.1, 1.7), (0.2, 0.2, 0.7), "glow")
    shot.ring(0, (0.0, 0.0, 0.0), 1.2, "channel", turns=1.0)
    return shot.built()


def draconic_assault(palette: WeaponPalette) -> Built:
    shot = Shot("draconic_assault", 5.0, spin_turns=1.0)
    shot.body.prism((0.0, 0.0, 0.0), 0.7, 2.4, "scale", sides=8)
    shot.body.prism((0.0, 0.0, -1.5), 0.45, 0.7, "gold", sides=8)
    for sign in (-1, 1):
        shot.body.rod((sign * 0.4, 0.5, -0.6), (sign * 0.8, 1.1, 0.4), 0.25, 0.25, "gold")
    shot.flare((0.0, 0.0, 1.8), (0.5, 0.5, 1.4), "magma")
    shot.ring(0, (0.0, 0.0, 0.2), 1.0, "channel", turns=2.0)
    shot.floats(2, 1.2, 1.6, lambda part, point, index: part.box(point, (0.3, 0.3, 0.3), "magma"))
    return shot.built()


def chaotic_bubble_rifle(palette: WeaponPalette) -> Built:
    shot = Shot("chaotic_bubble_rifle", 5.0, spin_turns=1.0)
    shot.body.orb("orb_core_chaos", (0.0, 0.0, 0.0), 1.2)
    shot.heart((0.0, 0.0, 0.0), 0.4)
    shot.ring(0, (0.0, 0.0, 0.0), 1.5, "channel", turns=1.0)
    shot.ring(1, (0.0, 0.0, 0.0), 1.8, "channel:1", axis="x", turns=-2.0)
    shot.ring(2, (0.0, 0.0, 0.0), 2.1, "channel:2", axis="y", turns=1.5)
    shot.floats(5, 2.2, 0.4, lambda part, point, index: part.box(point, (0.25, 0.6, 0.5), "dark",
                                                                  rotation=(index * 30.0, 0.0, 20.0)))
    return shot.built()


# ---------------------------------------------------------------------------------------------------------------
# Sniper rifles: long rounds
# ---------------------------------------------------------------------------------------------------------------

def pearlshot(palette: WeaponPalette) -> Built:
    shot = Shot("pearlshot", 6.0, spin_turns=3.0)
    shot.body.prism((0.0, 0.0, 0.8), 0.6, 3.6, "metal", sides=8)
    shot.body.prism((0.0, 0.0, -1.6), 0.7, 1.4, "pearl", sides=8)
    shot.body.prism((0.0, 0.0, -2.5), 0.4, 0.6, "pearl", sides=8, spin=22.5)
    return shot.built()


def frostbite_sniper(palette: WeaponPalette) -> Built:
    shot = Shot("frostbite_sniper", 7.0, spin_turns=3.0)
    shot.body.box((0.0, 0.0, 0.2), (0.5, 0.5, 5.0), "ice", rotation=(0.0, 0.0, 45.0))
    shot.body.box((0.0, 0.0, -2.8), (0.25, 0.25, 1.2), "ice", rotation=(0.0, 0.0, 45.0))
    shot.flare((0.0, 0.0, -1.0), (0.25, 0.25, 2.0))
    return shot.built()


def venom_longshot(palette: WeaponPalette) -> Built:
    shot = Shot("venom_longshot", 7.0, spin_turns=3.0)
    shot.body.prism((0.0, 0.0, 0.4), 0.35, 4.8, "venom_glass", sides=6)
    shot.body.prism((0.0, 0.0, -2.4), 0.15, 1.2, "tooth", sides=6)
    shot.flare((0.0, 0.0, 0.6), (0.3, 0.3, 1.0))
    shot.body.prism((0.0, 0.0, 3.0), 0.5, 0.6, "dark", sides=6)
    return shot.built()


def bubble_rail(palette: WeaponPalette) -> Built:
    shot = Shot("bubble_rail", 8.0, spin_turns=0.5)
    shot.body.prism((0.0, 0.0, 0.0), 0.7, 5.0, "jelly", sides=8)
    shot.body.span((0.0, 0.0, 2.6), (0.0, 0.0, -2.6), 0.3, 0.3, "glow")
    for index, z in enumerate((-1.6, 0.0, 1.6)):
        shot.body.prism((0.0, 0.0, z), 1.0, 0.3, "trim", sides=8)
    shot.body.prism((0.0, 0.0, -2.8), 0.4, 0.6, "jelly", sides=8)
    return shot.built()


def portal_piercer(palette: WeaponPalette) -> Built:
    shot = Shot("portal_piercer", 7.0, spin_turns=2.0)
    shot.body.prism((0.0, 0.0, 0.0), 0.45, 4.6, "dark", sides=8)
    shot.body.prism((0.0, 0.0, -2.6), 0.3, 0.8, "trim", sides=8)
    shot.body.prism((0.0, 0.0, 2.4), 0.9, 0.3, "glow", sides=8)
    shot.body.prism((0.0, 0.0, 2.4), 0.6, 0.35, "dark", sides=8)
    return shot.built()


def celestial_longbow_rifle(palette: WeaponPalette) -> Built:
    shot = Shot("celestial_longbow_rifle", 8.0, spin_turns=1.0)
    shot.body.span((0.0, 0.0, 3.6), (0.0, 0.0, -1.8), 0.35, 0.35, "gold")
    shot.body.crystal("crystal_spear", (0.0, 0.0, -1.8), 2.6, 0.8, (90.0, 0.0, 0.0))
    shot.body.orb("orb_star", (0.0, 0.0, 1.0), 0.6)
    for index in range(4):
        shot.body.crystal(f"crystal_ray_{index}", (0.0, 0.0, 1.0), 0.9, 0.3, (0.0, 0.0, 45.0 + index * 90.0))
    return shot.built()


def abyssal_executioner(palette: WeaponPalette) -> Built:
    shot = Shot("abyssal_executioner", 8.0, spin_turns=0.5)
    shot.body.box((0.0, 0.0, -0.6), (0.2, 1.4, 4.4), "dark_silver")
    shot.body.box((0.0, 0.0, -3.0), (0.18, 0.8, 1.0), "dark_silver", rotation=(45.0, 0.0, 0.0))
    shot.body.box((0.0, 0.0, -0.6), (0.24, 0.3, 4.0), "rune")
    shot.body.orb("orb_abyss", (0.0, 0.0, 2.2), 0.7)
    shot.body.crystal("crystal_rift", (0.0, 0.5, 2.8), 1.2, 0.4, (-60.0, 0.0, 0.0))
    return shot.built()


def draconic_obliterator(palette: WeaponPalette) -> Built:
    shot = Shot("draconic_obliterator", 9.0, spin_turns=0.0)
    shot.body.span((0.0, 0.0, 4.2), (0.0, 0.0, -1.6), 0.5, 0.5, "gold")
    shot.body.span((0.0, 0.35, 3.6), (0.0, 0.35, -1.2), 0.2, 0.2, "channel")
    head = shot.root.sub("head", (0.0, 0.0, -2.0))
    head.box((0.0, 0.2, -2.8), (1.2, 0.8, 1.8), "scale")
    for sign in (-1, 1):
        head.box((sign * 0.62, 0.35, -3.2), (0.1, 0.25, 0.35), "eye")
        head.rod((sign * 0.4, 0.6, -2.0), (sign * 0.7, 1.2, -1.2), 0.25, 0.25, "gold")
    jaw = shot.root.sub("jaw", (0.0, -0.2, -2.0))
    jaw.box((0.0, -0.35, -2.9), (1.0, 0.3, 1.6), "scale")
    shot.ring(0, (0.0, 0.0, 0.6), 0.9, "channel", turns=2.0)
    shot.floats(3, 1.1, 2.8, lambda part, point, index: part.box(point, (0.3, 0.3, 0.3), "magma"))
    return shot.built()


def timebreaker(palette: WeaponPalette) -> Built:
    shot = Shot("timebreaker", 7.0, spin_turns=0.25)
    shot.body.prism((0.0, 0.0, 0.6), 0.45, 4.0, "dark", sides=8)
    shot.body.prism((0.0, 0.0, -1.8), 0.3, 1.0, "gold", sides=8)
    gear = shot.root.sub("ring_0", (0.0, 0.0, -0.4))
    gear.hexagon((0.0, 0.0, -0.4), 1.2, 0.3, "gold")
    gear.hexagon((0.0, 0.0, -0.4), 1.2, 0.3, "gold", spin=30.0)
    gear.prism((0.0, 0.0, -0.4), 0.5, 0.35, "glow", sides=8)
    shot.rig["rings"]["ring_0"] = (2, 1.0)
    shot.ring(1, (0.0, 0.0, 1.4), 1.0, "channel:1", turns=-2.0)
    shot.floats(3, 1.5, 2.4, lambda part, point, index: part.box(point, (0.3, 0.5, 0.3), "gold"))
    return shot.built()


def bubble_singularity_cannon(palette: WeaponPalette) -> Built:
    shot = Shot("bubble_singularity_cannon", 9.0, spin_turns=0.25)
    shot.body.orb("orb_core_singularity", (0.0, 0.0, 0.0), 2.2)
    shot.heart((0.0, 0.0, 0.0), 0.8)
    shot.ring(0, (0.0, 0.0, 0.0), 2.6, "gold", turns=1.0)
    shot.ring(1, (0.0, 0.0, 0.0), 3.0, "channel", axis="x", turns=-1.5)
    shot.ring(2, (0.0, 0.0, 0.0), 3.4, "channel:1", axis="y", turns=2.0)
    shot.ring(3, (0.0, 0.0, 0.0), 3.9, "channel:2", turns=-0.5, thickness=0.18)
    shot.floats(6, 3.4, 1.4, _crystal_float)
    shot.body.span((0.0, 0.0, 4.6), (0.0, 0.0, 2.4), 0.3, 0.3, "glow")
    return shot.built()


#: Each weapon's shot builder: the function of this module named after the weapon.
BUILDERS: dict[str, Callable[[WeaponPalette], Built]] = {weapon.id: globals()[weapon.id] for weapon in WEAPONS}


# ---------------------------------------------------------------------------------------------------------------
# Animation
# ---------------------------------------------------------------------------------------------------------------

def animations_for(weapon_id: str, built: Built) -> dict:
    """The shot's animation file: ``animation.ranger.shot.<weapon_id>.fly``, a one-second loop: the body spins
    about the flight axis, rings turn, floating parts circle and bob, orbs and the heart pulse, wings beat, jaws
    snap, tentacles trail, flares flicker.

    :raises ValueError: if the loop moves a bone the model lacks
    """
    rig = built.rig
    names = {bone.name for bone in built.model.bones}
    fly = Clip(FLY, True)
    turns = rig.number("spin", 1.0)
    spear_parts = rig.get("spear")
    if isinstance(spear_parts, SpearParts):
        spear_flight(fly, spear_parts, spin_turns=turns)
    elif turns:
        fly.rot("body", spin(FLY, turns, 2))
    rings: dict[str, tuple[int, float]] = rig["rings"]  # type: ignore[assignment]
    for index, name in enumerate(sorted(names)):
        phase = index * 0.9
        if name in rings:
            axis, ring_turns = rings[name]
            fly.rot(name, spin(FLY, ring_turns, axis))
        elif name == "orbit":
            fly.rot(name, spin(FLY, -1.0, 2))
        elif name.startswith("float_"):
            fly.pos(name, wave(FLY, 0.5, (0.0, 0.0, 0.25), phase=phase))
            fly.rot(name, spin(FLY, 1.0, 1))
        elif name.startswith("orb_"):
            fly.scale(name, wave(FLY, 0.5, (0.06, 0.06, 0.06), phase=phase, rest=ONE))
        elif name == "heart":
            fly.scale(name, wave(FLY, 0.25, (0.15, 0.15, 0.15), rest=ONE))
        elif name == "flare":
            fly.scale(name, [(0.0, ONE), (0.12, uniform(1.3)), (0.25, uniform(0.85)), (0.4, uniform(1.2)),
                             (0.6, uniform(0.9)), (0.8, uniform(1.25)), (FLY, ONE)])
        elif name.startswith("wing_"):
            side = 1.0 if name.endswith("0") else -1.0
            fly.rot(name, wave(FLY, 0.1, (0.0, 0.0, side * 35.0), steps=4))
        elif name == "jaw":
            fly.rot(name, wave(FLY, 0.5, (12.0, 0.0, 0.0), rest=(10.0, 0.0, 0.0)))
        elif name.startswith("tentacle_") and name.count("_") == 2:
            segment = int(name.rsplit("_", 1)[1])
            fly.rot(name, wave(FLY, 0.5, (12.0 + segment * 6.0, 0.0, 6.0), phase=phase - segment * 0.8))
        elif name.startswith("eye_"):
            fly.scale(name, [(0.0, ONE), (0.7, ONE), (0.76, (1.0, 0.2, 1.0)), (0.84, ONE), (FLY, ONE)])
        elif name in ("head", "crown"):
            fly.rot(name, wave(FLY, 0.5, (3.0, 0.0, 2.0)))
    for bone in fly.bones:
        if bone not in names:
            raise ValueError(f"shot {weapon_id} moves a bone it lacks: {bone}")
    return {"format_version": "1.8.0", "animations": {f"animation.ranger.shot.{weapon_id}.fly": fly.json()}}
