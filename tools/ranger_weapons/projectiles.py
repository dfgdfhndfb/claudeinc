"""Models and animations of the ranger's projectiles and creatures (``geo/ranger/projectile/<name>``).

Projectiles fly towards -z with their centre at the origin; creatures stand on the ground (y 0) facing -z. Each
borrows the palette of the weapon it comes from. Animations (``animation.ranger.projectile.<name>.<anim>``):

* every projectile ``fly`` (a loop: spin, wobble, glow);
* ``foam_hound`` and ``bubble_beast``: ``run`` and ``jump`` (and ``burst`` before they pop);
* ``bubble_bee``: ``fly`` (wings buzzing) and ``sting``; ``jellyfish``: ``fly`` (swimming) and ``sting``;
* ``soapworm_head`` and ``soapworm_segment``: ``crawl`` (the head also ``bite``);
* ``mimic``: ``hop`` and ``bite``; ``hydra_head``: ``fly`` and ``bite``;
* ``arsenal_gun``: ``fly`` (turning on its carousel) and ``fire``;
* ``singularity_core``: ``fly`` and ``collapse``; ``portal_ring``: ``open`` and ``fly`` (its turning);
* ``tidebreaker_spear``: ``fly`` (its whirl and spiral jets turning, its rod beating, its tail ribbons swaying);
* the Gate of a Thousand Bubbles' six weapons ``gate_*`` (``gate.py``): ``fly``;
* the Divine Tidebreaker's arrows ``tide_arrow``, ``prismatic_tide``, ``abyssal_pierce``
  (``tools/tide_weapons/arrows.py``): ``fly``; the Leviathan's ``leviathan_head``, ``leviathan_segment`` and
  ``leviathan_tail`` (``tools/tide_weapons/leviathan.py``): ``swim``, ``break``, and the head ``form`` and ``jaws``.
"""

from __future__ import annotations

import math
from collections.abc import Callable

from tools.summoner_armor.geometry import Model

from .clips import IDLE_LENGTH, ONE, ZERO, Clip, kick, pulse, spin, uniform, wave
from .kit import Built
from tools.tide_weapons import arrows as tide_arrows, leviathan

from . import gate
from .palette import WeaponPalette, any_palette
from .parts import Part, Rig
from .tidal import SpearParts, spear, spear_flight

#: Which weapon's palette each model borrows.
PALETTE_OF = {
    "foam_arrow": "bubblewood_bow", "bolt": "foam_repeater", "bubble_round": "soapshot",
    "pearl_round": "pearlshot", "harpoon": "bubble_harpoon", "dragon_bolt": "draconic_annihilator",
    "star": "celestial_starbow", "bubble_bee": "hivebreaker", "foam_hound": "foamstorm",
    "jellyfish": "jellyfish_blaster", "soapworm_head": "venom_popper", "soapworm_segment": "venom_popper",
    "mimic": "mimic_maw", "hydra_head": "hydra_crossbow", "bubble_beast": "bubble_beast_launcher",
    "arsenal_gun": "tri_bubble_rifle", "singularity_core": "bubble_singularity_cannon",
    "portal_ring": "portal_pistol", "tidebreaker_spear": "divine_tidebreaker",
    **{name: name for name in gate.BUILDERS}, **{name: name for name in tide_arrows.BUILDERS},
    **{name: "leviathan" for name in leviathan.BUILDERS},
}

FLY_LENGTH = 1.0


def palette_of(name: str) -> WeaponPalette:
    """The palette a projectile or creature is painted in.

    :raises KeyError: for an unknown model
    """
    try:
        return any_palette(PALETTE_OF[name])
    except KeyError:
        raise KeyError(f"no palette for projectile {name}") from None


def _start(name: str, pivot: tuple[float, float, float] = (0.0, 0.0, 0.0)) -> tuple[Model, Part]:
    model = Model(f"ranger_projectile_{name}")
    return model, Part(model, "root", None, pivot)


def foam_arrow(palette: WeaponPalette) -> Built:
    model, root = _start("foam_arrow")
    body = root.sub("body", (0.0, 0.0, 0.0))
    body.span((0.0, 0.0, 6.5), (0.0, 0.0, -5.0), 0.4, 0.4, "wood")
    body.box((0.0, 0.0, -5.6), (0.8, 0.8, 1.2), "trim", rotation=(0.0, 0.0, 45.0))
    body.orb("orb_head", (0.0, 0.0, -6.6), 0.7)
    for angle in (0.0, 120.0, 240.0):
        rad = math.radians(angle)
        body.box((0.45 * math.cos(rad), 0.45 * math.sin(rad), 5.2), (0.6, 0.08, 2.2), "foam",
                 rotation=(0.0, 0.0, angle))
    return Built(model, Rig({"spin": 2}))


def bolt(palette: WeaponPalette) -> Built:
    model, root = _start("bolt")
    body = root.sub("body", (0.0, 0.0, 0.0))
    body.span((0.0, 0.0, 4.0), (0.0, 0.0, -3.5), 0.55, 0.55, "metal")
    body.box((0.0, 0.0, -4.2), (1.2, 1.2, 1.6), "trim", rotation=(0.0, 0.0, 45.0))
    body.box((0.0, 0.0, -1.0), (0.75, 0.75, 0.5), "trim")
    for angle in (0.0, 90.0):
        body.box((0.0, 0.0, 3.0), (1.8, 0.1, 1.8), "wood", rotation=(0.0, 0.0, angle + 45.0))
    return Built(model, Rig({"spin": 1}))


def bubble_round(palette: WeaponPalette) -> Built:
    model, root = _start("bubble_round")
    body = root.sub("body", (0.0, 0.0, 0.0))
    body.orb("orb_round", (0.0, 0.0, 0.0), 1.4)
    core = body.sub("core", (0.0, 0.0, 0.0))
    core.prism((0.0, 0.0, 0.0), 0.5, 0.9, "glow", sides=8)
    body.ring((0.0, 0.0, 1.0), 0.9, 0.2, 0.3, "trim", axis="z", count=10)
    return Built(model, Rig({"spin": 1}))


def pearl_round(palette: WeaponPalette) -> Built:
    model, root = _start("pearl_round")
    body = root.sub("body", (0.0, 0.0, 0.0))
    body.prism((0.0, 0.0, 0.6), 0.7, 3.0, "dark", sides=8)
    body.prism((0.0, 0.0, -1.3), 0.8, 1.2, "pearl", sides=8)
    body.prism((0.0, 0.0, -2.1), 0.5, 0.6, "pearl", sides=8)
    body.orb("orb_trail", (0.0, 0.0, 2.6), 0.6)
    return Built(model, Rig({"spin": 3}))


def harpoon(palette: WeaponPalette) -> Built:
    model, root = _start("harpoon")
    body = root.sub("body", (0.0, 0.0, 0.0))
    body.span((0.0, 0.0, 6.0), (0.0, 0.0, -4.0), 0.6, 0.6, "metal")
    body.orb("orb_head", (0.0, 0.0, -5.4), 1.6)
    for angle in (45.0, 135.0, 225.0, 315.0):
        rad = math.radians(angle)
        body.box((1.0 * math.cos(rad), 1.0 * math.sin(rad), -3.6), (0.3, 0.3, 1.8), "trim",
                 rotation=(0.0, 0.0, angle))
    body.prism((0.0, 0.0, 6.2), 0.5, 0.6, "trim")
    body.span((0.0, 0.0, 6.5), (0.0, 0.0, 9.0), 0.25, 0.25, "channel")
    return Built(model, Rig({"spin": 1}))


def dragon_bolt(palette: WeaponPalette) -> Built:
    model, root = _start("dragon_bolt")
    body = root.sub("body", (0.0, 0.0, 0.0))
    body.box((0.0, 0.0, -2.0), (2.4, 2.0, 3.4), "scale")
    body.box((0.0, 0.8, -1.4), (1.8, 0.6, 2.2), "scale", seed=2)
    for sign in (-1, 1):
        body.box((sign * 1.22, 0.4, -2.6), (0.1, 0.4, 0.6), "eye")
        body.sweep([(sign * 0.9, 0.9, -0.6), (sign * 1.5, 1.8, 1.0)], 0.5, 0.5, "gold")
    jaw = root.sub("jaw", (0.0, -0.6, -0.6))
    jaw.box((0.0, -0.9, -2.2), (2.0, 0.6, 3.0), "scale")
    body.orb("orb_core", (0.0, -0.2, -3.6), 0.9)
    tail = root.sub("tail", (0.0, 0.0, 0.0))
    for index in range(4):
        tail.prism((0.0, 0.0, 0.8 + index * 1.5), 1.0 - index * 0.2, 1.6, "magma" if index % 2 else "scale")
    return Built(model, Rig({"spin": 0}))


def star(palette: WeaponPalette) -> Built:
    model, root = _start("star")
    body = root.sub("core", (0.0, 0.0, 0.0))
    for index in range(5):
        body.crystal(f"crystal_ray_{index}", (0.0, 0.0, 0.0), 2.6, 1.0, (0.0, 0.0, index * 72.0))
    body.orb("orb_core_star", (0.0, 0.0, 0.0), 1.0)
    return Built(model, Rig({"spin": 2}))


def bubble_bee(palette: WeaponPalette) -> Built:
    model, root = _start("bubble_bee")
    body = root.sub("body", (0.0, 0.0, 0.0))
    for index, z in enumerate((-1.2, 0.0, 1.2, 2.2)):
        body.box((0.0, 0.0, z), (1.8 - index * 0.25, 1.7 - index * 0.25, 1.2), "dark" if index % 2 else "gold")
    head = body.sub("head", (0.0, 0.2, -2.0))
    head.box((0.0, 0.2, -2.3), (1.4, 1.3, 1.0), "dark")
    for sign in (-1, 1):
        head.box((sign * 0.6, 0.4, -2.6), (0.35, 0.5, 0.4), "eye")
        head.rod((sign * 0.3, 0.8, -2.6), (sign * 0.7, 1.8, -3.4), 0.12, 0.12, "dark")
        wing = root.sub(f"wing_{0 if sign > 0 else 1}", (sign * 0.5, 0.9, -0.6))
        wing.box((sign * 1.6, 1.2, 0.0), (2.4, 0.08, 1.6), "membrane")
    body.orb("orb_bubble", (0.0, 0.0, 0.0), 2.4)
    stinger = root.sub("stinger", (0.0, -0.2, 2.8))
    stinger.box((0.0, -0.3, 3.3), (0.3, 0.3, 1.1), "tooth")
    return Built(model, Rig({}))


def foam_hound(palette: WeaponPalette) -> Built:
    model, root = _start("foam_hound")
    body = root.sub("body", (0.0, 4.0, 0.0))
    body.box((0.0, 4.0, 0.2), (2.8, 2.6, 5.0), "foam")
    for index, z in enumerate((-1.2, 0.6, 2.2)):
        body.orb(f"orb_puff_{index}", (0.0, 5.3, z), 0.9)
    head = body.sub("head", (0.0, 4.8, -2.4))
    head.box((0.0, 5.2, -3.2), (2.2, 2.0, 2.0), "foam")
    head.box((0.0, 4.6, -4.6), (1.2, 1.0, 1.4), "foam", seed=3)
    for sign in (-1, 1):
        head.box((sign * 0.7, 5.6, -4.25), (0.35, 0.35, 0.1), "eye")
        head.box((sign * 0.8, 6.6, -2.8), (0.6, 1.0, 0.4), "foam", rotation=(20.0, 0.0, sign * 20.0))
    jaw = head.sub("jaw", (0.0, 4.3, -3.6))
    jaw.box((0.0, 4.0, -4.4), (1.1, 0.4, 1.4), "foam")
    for index, (x, z) in enumerate(((0.9, -1.6), (-0.9, -1.6), (0.9, 2.0), (-0.9, 2.0))):
        leg = root.sub(f"leg_{index}", (x, 3.0, z))
        leg.box((x, 1.6, z), (0.8, 3.0, 0.8), "foam")
        leg.box((x, 0.2, z - 0.2), (0.9, 0.4, 1.1), "trim")
    tail = body.sub("tail", (0.0, 4.6, 2.7))
    tail.rod((0.0, 4.6, 2.7), (0.0, 6.2, 4.4), 0.6, 0.6, "foam")
    tail.orb("orb_tail", (0.0, 6.4, 4.6), 0.6)
    return Built(model, Rig({}))


def jellyfish(palette: WeaponPalette) -> Built:
    model, root = _start("jellyfish")
    bell = root.sub("bell", (0.0, 0.0, 0.0))
    for index, (y, radius) in enumerate(((0.0, 2.4), (0.8, 2.2), (1.5, 1.8), (2.1, 1.2), (2.5, 0.6))):
        bell.ring((0.0, y, 0.0), radius - 0.3, 0.3, 0.8, "jelly", axis="y", count=12, seed=index)
    bell.prism((0.0, 2.7, 0.0), 0.6, 0.3, "jelly", axis="y")
    bell.ring((0.0, -0.1, 0.0), 2.3, 0.15, 0.3, "glow", axis="y", count=14)
    bell.orb("orb_core_jelly", (0.0, 1.0, 0.0), 0.9)
    for index in range(6):
        angle = math.radians(index * 60.0)
        x, z = 1.5 * math.cos(angle), 1.5 * math.sin(angle)
        parent = bell
        y = -0.2
        for segment in range(3):
            name = f"tentacle_{index}_{segment}"
            node = parent.sub(name, (x, y, z))
            node.box((x, y - 0.75, z), (0.3 - segment * 0.06, 1.6, 0.3 - segment * 0.06), "membrane")
            parent = node
            y -= 1.5
    return Built(model, Rig({}))


def soapworm_head(palette: WeaponPalette) -> Built:
    model, root = _start("soapworm_head")
    head = root.sub("head", (0.0, 1.4, 0.0))
    head.prism((0.0, 1.4, 0.0), 1.4, 2.4, "flesh", sides=8)
    head.prism((0.0, 1.4, -1.4), 1.1, 0.6, "jelly", sides=8)
    for sign in (-1, 1):
        head.box((sign * 0.8, 2.3, -1.1), (0.4, 0.4, 0.3), "eye")
    jaw = root.sub("jaw", (0.0, 1.0, -0.8))
    for index in range(4):
        angle = 45.0 + index * 90.0
        rad = math.radians(angle)
        fang = jaw.sub(f"fang_{index}", (0.9 * math.cos(rad), 1.4 + 0.9 * math.sin(rad), -1.6))
        fang.box((0.9 * math.cos(rad), 1.4 + 0.9 * math.sin(rad), -2.1), (0.3, 0.3, 1.0), "tooth",
                 rotation=(0.0, 0.0, angle))
    head.orb("orb_bubble", (0.0, 2.6, 0.6), 0.6)
    return Built(model, Rig({}))


def soapworm_segment(palette: WeaponPalette) -> Built:
    model, root = _start("soapworm_segment")
    segment = root.sub("segment", (0.0, 1.2, 0.0))
    segment.prism((0.0, 1.2, 0.0), 1.2, 2.0, "flesh", sides=8)
    segment.prism((0.0, 1.2, 0.0), 1.3, 0.4, "jelly", sides=8)
    segment.orb("orb_bubble", (0.0, 2.3, 0.0), 0.45)
    return Built(model, Rig({}))


def mimic(palette: WeaponPalette) -> Built:
    model, root = _start("mimic")
    body = root.sub("body", (0.0, 1.6, 1.4))
    body.box((0.0, 1.4, 0.0), (3.4, 2.4, 3.0), "wood")
    for sign in (-1, 1):
        body.box((sign * 1.72, 1.4, 0.0), (0.1, 2.4, 0.4), "gold")
    for index in range(4):
        body.box((-1.2 + index * 0.8, 2.75, -1.3), (0.3, 0.5, 0.3), "tooth", rotation=(0.0, 45.0, 0.0))
    lid = root.sub("jaw", (0.0, 2.6, 1.4))
    lid.box((0.0, 3.3, 0.0), (3.5, 1.2, 3.1), "wood")
    lid.box((0.0, 3.3, -1.56), (0.6, 0.6, 0.1), "gold")
    for index in range(4):
        lid.box((-1.2 + index * 0.8, 2.6, -1.3), (0.3, 0.5, 0.3), "tooth", rotation=(0.0, 45.0, 0.0))
    for index, x in enumerate((-0.8, 0.8)):
        eye = lid.sub(f"eye_{index}", (x, 3.9, -1.0))
        eye.box((x, 3.95, -1.0), (0.6, 0.6, 0.6), "eye")
    body.orb("orb_core_mimic", (0.0, 1.8, 0.0), 0.9)
    tongue = body.sub("tongue", (0.0, 1.9, 0.4))
    tongue.box((0.0, 1.9, -1.4), (0.8, 0.2, 2.6), "flesh")
    for index, (x, z) in enumerate(((1.2, -1.0), (-1.2, -1.0), (1.2, 1.0), (-1.2, 1.0))):
        leg = root.sub(f"leg_{index}", (x, 0.3, z))
        leg.box((x, 0.15, z), (0.6, 0.4, 0.6), "flesh")
    return Built(model, Rig({}))


def hydra_head(palette: WeaponPalette) -> Built:
    model, root = _start("hydra_head")
    head = root.sub("head", (0.0, 0.0, 0.0))
    head.box((0.0, 0.3, -0.8), (2.2, 1.6, 3.0), "scale")
    head.box((0.0, 0.9, -0.2), (1.6, 0.6, 2.0), "scale", seed=2)
    for sign in (-1, 1):
        head.box((sign * 1.12, 0.6, -1.4), (0.1, 0.4, 0.6), "eye")
        head.rod((sign * 0.7, 1.0, 0.4), (sign * 1.2, 1.6, 1.6), 0.4, 0.4, "trim")
    jaw = root.sub("jaw", (0.0, -0.4, 0.4))
    jaw.box((0.0, -0.7, -1.0), (1.8, 0.5, 2.6), "scale")
    for sign in (-1, 1):
        jaw.box((sign * 0.6, -0.3, -2.0), (0.2, 0.5, 0.2), "tooth")
    neck = root.sub("neck", (0.0, 0.0, 0.8))
    for index in range(3):
        neck.prism((0.0, 0.0, 1.4 + index * 1.4), 0.8 - index * 0.15, 1.5, "scale" if index % 2 else "channel")
    return Built(model, Rig({}))


def bubble_beast(palette: WeaponPalette) -> Built:
    model, root = _start("bubble_beast")
    body = root.sub("body", (0.0, 3.0, 0.0))
    body.orb("orb_body", (0.0, 3.2, 0.0), 2.4)
    body.prism((0.0, 3.2, 0.0), 1.6, 1.6, "jelly", sides=8)
    for index, (x, y) in enumerate(((0.8, 4.2), (-0.8, 4.2), (0.0, 4.9))):
        eye = body.sub(f"eye_{index}", (x, y, -2.1))
        eye.box((x, y, -2.1), (0.6, 0.6, 0.4), "eye")
    jaw = body.sub("jaw", (0.0, 2.4, -1.8))
    jaw.box((0.0, 2.2, -2.2), (1.8, 0.5, 0.8), "flesh")
    for index in range(3):
        jaw.box((-0.6 + index * 0.6, 2.55, -2.4), (0.2, 0.3, 0.2), "tooth")
    for index, (x, z) in enumerate(((1.2, -1.0), (-1.2, -1.0), (1.2, 1.2), (-1.2, 1.2))):
        leg = root.sub(f"leg_{index}", (x, 1.4, z))
        leg.box((x, 0.75, z), (0.6, 1.5, 0.6), "flesh")
    for index, sign in enumerate((1, -1)):
        parent = body.sub(f"tentacle_{index}", (sign * 1.6, 4.2, 0.5))
        x = sign * 1.6
        for segment in range(3):
            node = parent.sub(f"tentacle_{index}_{segment}", (x, 4.2 + segment * 0.6, 0.5))
            node.box((x + sign * 0.3, 4.5 + segment * 0.6, 0.5), (0.4, 0.8, 0.4), "flesh")
            parent = node
            x += sign * 0.4
    return Built(model, Rig({}))


def arsenal_gun(palette: WeaponPalette) -> Built:
    model, root = _start("arsenal_gun")
    body = root.sub("body", (0.0, 0.0, 0.0))
    body.box((0.0, 0.0, 0.4), (1.2, 1.4, 3.4), "metal")
    body.prism((0.0, 0.2, -2.2), 0.4, 2.2, "metal")
    body.prism((0.0, 0.2, -3.3), 0.5, 0.3, "glow")
    body.box((0.0, -1.2, 1.2), (0.9, 1.6, 1.0), "grip", rotation=(14.0, 0.0, 0.0))
    body.orb("orb_chamber", (0.0, 1.2, 0.2), 0.8)
    slide = root.sub("slide", (0.0, 0.5, 2.0))
    slide.box((0.0, 0.6, 0.6), (1.0, 0.4, 2.6), "trim")
    return Built(model, Rig({}))


def singularity_core(palette: WeaponPalette) -> Built:
    model, root = _start("singularity_core")
    core = root.sub("core", (0.0, 0.0, 0.0))
    core.orb("orb_core_singularity", (0.0, 0.0, 0.0), 2.0)
    core.prism((0.0, 0.0, 0.0), 0.9, 1.6, "glow", sides=8)
    for index, axis in enumerate(("z", "y", "x")):
        ring = root.sub(f"ring_{index}", (0.0, 0.0, 0.0))
        ring.ring((0.0, 0.0, 0.0), 2.8 + index * 0.6, 0.3, 0.35, "gold" if index == 0 else f"channel:{index}",
                  axis=axis, count=18)
    return Built(model, Rig({}))


def portal_ring(palette: WeaponPalette) -> Built:
    model, root = _start("portal_ring")
    ring = root.sub("ring_0", (0.0, 0.0, 0.0))
    ring.ring((0.0, 0.0, 0.0), 5.0, 0.6, 0.6, "channel", axis="z", count=24)
    ring.ring((0.0, 0.0, 0.0), 4.4, 0.3, 0.4, "channel:1", axis="z", count=24)
    for index in range(8):
        angle = math.radians(index * 45.0)
        ring.box((5.9 * math.cos(angle), 5.9 * math.sin(angle), 0.0), (0.6, 0.6, 0.8), "trim",
                 rotation=(0.0, 0.0, index * 45.0 + 45.0))
    film = root.sub("film_portal", (0.0, 0.0, 0.0))
    film.prism((0.0, 0.0, 0.0), 4.4, 0.1, "film", sides=16)
    return Built(model, Rig({}))


def tidebreaker_spear(palette: WeaponPalette) -> Built:
    """The Divine Tidebreaker's full-draw spear (``tidal.spear``) with all its extras; 12 pixels long, drawn at the
    spear's scale of 2 (and a full charge's bonus) it is well over twice an arrow's length."""
    model, root = _start("tidebreaker_spear")
    return Built(model, Rig({"spear": spear(root, 12.0, rich=True)}))


BUILDERS: dict[str, Callable[[WeaponPalette], Built]] = {
    "foam_arrow": foam_arrow, "bolt": bolt, "bubble_round": bubble_round, "pearl_round": pearl_round,
    "harpoon": harpoon, "dragon_bolt": dragon_bolt, "star": star, "bubble_bee": bubble_bee,
    "foam_hound": foam_hound, "jellyfish": jellyfish, "soapworm_head": soapworm_head,
    "soapworm_segment": soapworm_segment, "mimic": mimic, "hydra_head": hydra_head,
    "bubble_beast": bubble_beast, "arsenal_gun": arsenal_gun, "singularity_core": singularity_core,
    "portal_ring": portal_ring, "tidebreaker_spear": tidebreaker_spear, **gate.BUILDERS, **tide_arrows.BUILDERS,
    **leviathan.BUILDERS,
}


# ---------------------------------------------------------------------------------------------------------------
# Animations
# ---------------------------------------------------------------------------------------------------------------

def _clips(name: str, built: Built) -> dict[str, Clip]:
    """The model's clips, by its kind."""
    # In the model's order, so the files come out the same on every run.
    bones = [bone.name for bone in built.model.bones]
    clips: dict[str, Clip] = {}
    fly = Clip(FLY_LENGTH, True)
    spin_axis = 2
    if name in ("foam_arrow", "bolt", "bubble_round", "pearl_round", "harpoon"):
        fly.rot("body", spin(FLY_LENGTH, float(built.rig.number("spin", 1)), spin_axis))
        for bone in bones:
            if bone.startswith("orb_"):
                fly.scale(bone, wave(FLY_LENGTH, 0.5, (0.06, 0.06, 0.06), rest=ONE))
        if "core" in bones:
            fly.scale("core", wave(FLY_LENGTH, 0.25, (0.15, 0.15, 0.15), rest=ONE))
    elif name == "dragon_bolt":
        fly.rot("jaw", wave(FLY_LENGTH, 0.5, (14.0, 0.0, 0.0), rest=(10.0, 0.0, 0.0)))
        fly.rot("tail", wave(FLY_LENGTH, 0.5, (0.0, 12.0, 0.0)))
        fly.scale("orb_core", wave(FLY_LENGTH, 0.25, (0.12, 0.12, 0.12), rest=ONE))
    elif name == "star":
        fly.rot("core", spin(FLY_LENGTH, 1.0, 2))
        fly.scale("orb_core_star", wave(FLY_LENGTH, 0.5, (0.15, 0.15, 0.15), rest=ONE))
    elif name == "bubble_bee":
        for index, sign in enumerate((1, -1)):
            fly.rot(f"wing_{index}", wave(FLY_LENGTH, 0.1, (0.0, 0.0, sign * 35.0), steps=4))
        fly.pos("body", wave(FLY_LENGTH, 0.5, (0.0, 0.3, 0.0)))
        sting = Clip(0.4)
        sting.rot("stinger", kick((0.0, 0.08, 0.4), (-50.0, 0.0, 0.0)))
        sting.rot("body", kick((0.0, 0.08, 0.4), (-25.0, 0.0, 0.0)))
        clips["sting"] = sting
    elif name == "jellyfish":
        fly.scale("bell", wave(FLY_LENGTH, 1.0, (0.12, -0.15, 0.12), rest=ONE))
        sting = Clip(0.5)
        sting.scale("bell", [(0.0, ONE, "linear"), (0.08, (0.8, 1.2, 0.8), "linear"), (0.5, ONE)])
        for bone in bones:
            if bone.startswith("tentacle_"):
                index, segment = (int(part) for part in bone.split("_")[1:3])
                fly.rot(bone, wave(FLY_LENGTH, 1.0, (10.0 + segment * 4.0, 0.0, 6.0),
                                   phase=index * 1.0 - segment * 0.8))
                sting.rot(bone, kick((0.0, 0.1, 0.5), (-30.0 - segment * 10.0, 0.0, 0.0)))
        clips["sting"] = sting
    elif name in ("foam_hound", "bubble_beast"):
        run = Clip(0.5, True)
        for index in range(4):
            phase = 0.0 if index in (0, 3) else math.pi
            run.rot(f"leg_{index}", wave(0.5, 0.5, (40.0, 0.0, 0.0), phase=phase))
        run.pos("body", wave(0.5, 0.25, (0.0, 0.3, 0.0)))
        if "head" in bones:
            run.rot("head", wave(0.5, 0.5, (6.0, 0.0, 0.0)))
        if "tail" in bones:
            run.rot("tail", wave(0.5, 0.25, (0.0, 20.0, 0.0)))
        jump = Clip(0.6)
        jump.pos("body", [(0.0, ZERO), (0.1, (0.0, -0.6, 0.0)), (0.3, (0.0, 1.5, 0.0)), (0.6, ZERO)])
        for index in range(4):
            jump.rot(f"leg_{index}", [(0.0, ZERO), (0.1, (20.0, 0.0, 0.0)), (0.3, (-50.0, 0.0, 0.0)), (0.6, ZERO)])
        burst = Clip(0.4)
        burst.scale("body", [(0.0, ONE), (0.3, uniform(1.4)), (0.4, uniform(1.6))])
        clips.update({"run": run, "jump": jump, "burst": burst})
        fly = Clip(IDLE_LENGTH, True)
        fly.scale("body", wave(IDLE_LENGTH, 2.0, (0.03, 0.05, 0.03), rest=ONE))
        for bone in bones:
            if bone.startswith("tentacle_") and bone.count("_") == 2:
                fly.rot(bone, wave(IDLE_LENGTH, 2.0, (8.0, 0.0, 6.0), phase=int(bone[-1]) * 0.8))
        clips["idle"] = fly
        fly = None
    elif name in ("soapworm_head", "soapworm_segment"):
        crawl = Clip(1.0, True)
        bone = "head" if name == "soapworm_head" else "segment"
        crawl.scale(bone, wave(1.0, 1.0, (0.1, -0.12, -0.15), rest=ONE))
        crawl.pos(bone, wave(1.0, 1.0, (0.0, 0.3, 0.0), phase=math.pi / 2))
        clips["crawl"] = crawl
        if name == "soapworm_head":
            bite = Clip(0.4)
            for index in range(4):
                angle = math.radians(45.0 + index * 90.0)
                bite.rot(f"fang_{index}", kick((0.0, 0.1, 0.4), (30.0 * math.sin(angle), -30.0 * math.cos(angle),
                                                                 0.0)))
            clips["bite"] = bite
        fly = None
    elif name == "mimic":
        hop = Clip(0.6, True)
        hop.pos("body", [(0.0, ZERO), (0.15, (0.0, -0.3, 0.0)), (0.35, (0.0, 1.4, 0.0)), (0.6, ZERO)])
        hop.pos("jaw", [(0.0, ZERO), (0.15, (0.0, -0.3, 0.0)), (0.35, (0.0, 1.4, 0.0)), (0.6, ZERO)])
        hop.rot("jaw", [(0.0, ZERO), (0.35, (-20.0, 0.0, 0.0)), (0.5, ZERO), (0.6, ZERO)])
        bite = Clip(0.35)
        bite.rot("jaw", kick((0.0, 0.08, 0.35), (-45.0, 0.0, 0.0)))
        bite.pos("tongue", kick((0.0, 0.1, 0.35), (0.0, 0.0, -1.2)))
        clips.update({"hop": hop, "bite": bite})
        fly = None
    elif name == "hydra_head":
        fly.rot("jaw", wave(FLY_LENGTH, 0.5, (10.0, 0.0, 0.0), rest=(8.0, 0.0, 0.0)))
        fly.rot("neck", wave(FLY_LENGTH, 0.5, (0.0, 14.0, 0.0)))
        bite = Clip(0.35)
        bite.rot("jaw", kick((0.0, 0.06, 0.35), (35.0, 0.0, 0.0)))
        bite.rot("head", kick((0.0, 0.06, 0.35), (-15.0, 0.0, 0.0)))
        clips["bite"] = bite
    elif name == "arsenal_gun":
        fly.rot("body", wave(FLY_LENGTH, 1.0, (0.0, 10.0, 4.0)))
        fire = Clip(0.25)
        fire.pos("slide", kick((0.0, 0.03, 0.22), (0.0, 0.0, 0.9)))
        fire.scale("orb_chamber", pulse(0.0, 0.04, 0.25, 1.3))
        clips["fire"] = fire
    elif name == "singularity_core":
        fly.rot("ring_0", spin(FLY_LENGTH, 1.0, 2))
        fly.rot("ring_1", spin(FLY_LENGTH, -1.0, 1))
        fly.rot("ring_2", spin(FLY_LENGTH, 2.0, 0))
        fly.scale("core", wave(FLY_LENGTH, 0.5, (0.1, 0.1, 0.1), rest=ONE))
        collapse = Clip(1.0)
        collapse.scale("core", [(0.0, ONE), (0.7, uniform(0.6)), (0.85, uniform(0.5), "linear"),
                                (1.0, uniform(1.6), "linear")])
        for index in range(3):
            collapse.scale(f"ring_{index}", [(0.0, ONE), (0.8, uniform(0.6)), (1.0, uniform(1.5))])
        clips["collapse"] = collapse
    elif name == "tidebreaker_spear":
        parts = built.rig["spear"]
        if not isinstance(parts, SpearParts):
            raise TypeError("the tidebreaker spear's rig lacks its parts")
        spear_flight(fly, parts)
        fly.rot("vortex_1", spin(FLY_LENGTH, 1.5, 2))
        for bone in sorted(bones):
            if bone.startswith("orb_"):
                fly.scale(bone, wave(FLY_LENGTH, 0.5, (0.08, 0.08, 0.08), rest=ONE))
    elif name in gate.BUILDERS:
        fly = gate.fly(name, built)
    elif name in tide_arrows.BUILDERS:
        fly = tide_arrows.fly(name, built)
    elif name in leviathan.BUILDERS:
        clips.update(leviathan.clips(name, built))
        fly = None
    elif name == "portal_ring":
        fly.rot("ring_0", spin(FLY_LENGTH, 0.5, 2))
        fly.scale("film_portal", wave(FLY_LENGTH, 0.5, (0.03, 0.03, 0.0), rest=ONE))
        opening = Clip(0.5)
        opening.scale("ring_0", [(0.0, uniform(0.05)), (0.3, uniform(1.15)), (0.5, ONE)])
        opening.scale("film_portal", [(0.0, uniform(0.05)), (0.35, uniform(1.1)), (0.5, ONE)])
        clips["open"] = opening
    else:
        raise KeyError(f"no animations for projectile {name}")
    if fly is not None:
        clips["fly"] = fly
    return clips


def animations_for(name: str, built: Built) -> dict:
    """The animation file of a projectile or creature.

    :raises ValueError: if a clip moves a bone the model lacks
    """
    clips = _clips(name, built)
    bones = {bone.name for bone in built.model.bones}
    for clip_name, clip in clips.items():
        for bone in clip.bones:
            if bone not in bones:
                raise ValueError(f"projectile {name} {clip_name} moves a bone the model lacks: {bone}")
    prefix = f"animation.ranger.projectile.{name}"
    return {"format_version": "1.8.0",
            "animations": {f"{prefix}.{clip_name}": clip.json() for clip_name, clip in clips.items()}}
