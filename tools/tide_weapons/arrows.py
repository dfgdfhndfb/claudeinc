"""The Divine Tidebreaker's arrows by the stage of the draw they are loosed at (``docs/TIDE_WEAPONS.md``; visuals
``TIDE_ARROW``, ``PRISMATIC_TIDE``, ``ABYSSAL_PIERCE``): ranger projectile models ``geo/ranger/projectile/<name>``,
flying towards -z with their middle at the origin, each with a ``fly`` loop (one second).

* **tide arrow** (up to 40 %): a long arrow of water, a dense shaft round a thread of light in a sheath of bubbles,
  a crystal head, a short ribbon of rainbow film behind;
* **prismatic tide** (40-80 %): the same arrow inside a rainbow shell, a soap sphere round its head with rings of
  colour turning in it, prism vanes at the back;
* **abyssal pierce** (80-99 %): a dense dark-blue piercer, narrow and long, a needle of dark metal in a sleeve of
  deep water round a hard cyan light, swept fins, rings of pressure along it.
"""

from __future__ import annotations

import math
from collections.abc import Callable

from tools.summoner_armor.geometry import Model

from tools.ranger_weapons.clips import ONE, Clip, spin, wave
from tools.ranger_weapons.kit import Built
from tools.ranger_weapons.palette import WeaponPalette
from tools.ranger_weapons.parts import Part, Rig

FLY = 1.0


def _start(name: str) -> tuple[Model, Part]:
    model = Model(f"ranger_projectile_{name}")
    return model, Part(model, "root", None, (0.0, 0.0, 0.0))


def _water_arrow(body: Part, length: float, *, radius: float = 0.55) -> None:
    """The shared arrow of water: a dense shaft with a thread of light, a crystal head in two tiers, a silver
    collar."""
    front, back = -length / 2.0, length / 2.0
    body.prism((0.0, 0.0, (back + front + 2.6) / 2.0), radius, back - front - 2.6, "jelly", sides=8)
    body.span((0.0, 0.0, back - 0.2), (0.0, 0.0, front + 2.2), 0.2, 0.2, "channel")
    body.box((0.0, 0.0, front + 1.6), (1.3, 1.3, 1.6), "crystal", rotation=(0.0, 0.0, 45.0))
    body.box((0.0, 0.0, front + 0.5), (0.65, 0.65, 1.0), "crystal", rotation=(0.0, 0.0, 22.5), seed=2)
    body.prism((0.0, 0.0, front + 2.6), 0.75, 0.4, "trim", sides=8)


def tide_arrow(palette: WeaponPalette) -> Built:
    """The tide arrow: 14 pixels of water, its sheath of bubbles turning about it, a rainbow ribbon behind."""
    model, root = _start("tide_arrow")
    body = root.sub("body", (0.0, 0.0, 0.0))
    _water_arrow(body, 14.0)
    sheath = root.sub("sheath", (0.0, 0.0, 0.0))
    for index in range(6):
        angle = math.tau * index / 6.0
        z = -3.0 + 1.1 * index
        sheath.orb(f"orb_sheath_{index}", (0.75 * math.cos(angle), 0.75 * math.sin(angle), z),
                   0.32 + 0.05 * (index % 2))
    sheath.prism((0.0, 0.0, 0.0), 0.9, 6.0, "film", sides=8, spin=22.5)
    ribbon = root.sub("ribbon", (0.0, 0.0, 6.6))
    ribbon.span((0.0, 0.0, 6.6), (0.0, 0.0, 10.0), 0.9, 0.06, "film")
    ribbon.span((0.0, 0.0, 6.6), (0.0, 0.0, 9.0), 0.25, 0.08, "channel:1")
    return Built(model, Rig({}))


def prismatic_tide(palette: WeaponPalette) -> Built:
    """The prismatic tide: the water arrow with a rainbow soap shell round its head, rings of colour turning inside
    it and prism vanes at the back."""
    model, root = _start("prismatic_tide")
    body = root.sub("body", (0.0, 0.0, 0.0))
    _water_arrow(body, 14.0)
    shell = root.sub("shell", (0.0, 0.0, -4.4))
    shell.orb("orb_prismatic", (0.0, 0.0, -4.4), 2.3)
    for index, axis in enumerate(("z", "x", "y")):
        ring = root.sub(f"ring_{index}", (0.0, 0.0, -4.4))
        ring.ring((0.0, 0.0, -4.4), 1.5 + 0.25 * index, 0.14, 0.2, f"channel:{index}", axis=axis, count=12)
    vanes = root.sub("vanes", (0.0, 0.0, 5.0))
    for index in range(3):
        angle = 90.0 + 120.0 * index
        rad = math.radians(angle)
        vanes.box((0.7 * math.cos(rad), 0.7 * math.sin(rad), 5.0), (1.2, 0.1, 2.6), "crystal",
                  rotation=(0.0, 0.0, angle), seed=index)
        vanes.box((0.7 * math.cos(rad), 0.7 * math.sin(rad), 5.0), (1.0, 0.06, 2.2), "rainbow",
                  rotation=(0.0, 0.0, angle), seed=index + 3)
    return Built(model, Rig({}))


def abyssal_pierce(palette: WeaponPalette) -> Built:
    """The abyssal pierce: 16 pixels, a dark needle in deep water round a hard cyan light, swept fins, pressure
    rings racing along it."""
    model, root = _start("abyssal_pierce")
    body = root.sub("body", (0.0, 0.0, 0.0))
    front, back = -8.0, 8.0
    body.prism((0.0, 0.0, 0.8), 0.5, 13.0, "dark_silver", sides=8, engrave=2)
    body.prism((0.0, 0.0, 0.4), 0.85, 11.0, "jelly", sides=8, spin=22.5)
    body.span((0.0, 0.0, back - 0.4), (0.0, 0.0, front + 0.8), 0.24, 0.24, "glow")
    for index, (width, length, z) in enumerate(((1.0, 1.6, front + 2.5), (0.7, 1.6, front + 1.2),
                                                (0.35, 1.2, front + 0.3))):
        body.box((0.0, 0.0, z), (width, width, length), "dark_silver", rotation=(0.0, 0.0, 45.0), seed=index)
    for index in range(4):
        angle = 45.0 + 90.0 * index
        rad = math.radians(angle)
        body.rod((0.6 * math.cos(rad), 0.6 * math.sin(rad), back - 3.0),
                 (1.5 * math.cos(rad), 1.5 * math.sin(rad), back), 0.08, 0.7, "channel", seed=index)
    for index, z in enumerate((-3.0, 0.0, 3.0)):
        ring = root.sub(f"ring_{index}", (0.0, 0.0, z))
        ring.ring((0.0, 0.0, z), 1.0, 0.16, 0.3, "channel" if index % 2 else "channel:1", axis="z", count=10)
    return Built(model, Rig({}))


BUILDERS: dict[str, Callable[[WeaponPalette], Built]] = {
    "tide_arrow": tide_arrow, "prismatic_tide": prismatic_tide, "abyssal_pierce": abyssal_pierce,
}
"""Every tide arrow's builder, by model name."""


def fly(name: str, built: Built) -> Clip:
    """A tide arrow's ``fly`` loop (one second, seamless).

    :raises KeyError: for a model that is not a tide arrow
    """
    clip = Clip(FLY, True)
    if name == "tide_arrow":
        clip.rot("body", spin(FLY, 1.0, 2))
        clip.rot("sheath", spin(FLY, -2.0, 2))
        clip.rot("ribbon", wave(FLY, 0.5, (10.0, 14.0, 0.0)))
    elif name == "prismatic_tide":
        clip.rot("body", spin(FLY, 1.0, 2))
        for index, axis in enumerate((2, 0, 1)):
            clip.rot(f"ring_{index}", spin(FLY, 1.0 + index, axis))
        clip.scale("orb_prismatic", wave(FLY, 0.5, (0.05, 0.05, 0.05), rest=ONE))
        clip.rot("vanes", spin(FLY, -1.0, 2))
    elif name == "abyssal_pierce":
        clip.rot("body", spin(FLY, 2.0, 2))
        for index in range(3):
            # The pressure rings throb one after another down the needle, turning against it.
            clip.rot(f"ring_{index}", spin(FLY, -2.0, 2))
            clip.scale(f"ring_{index}", wave(FLY, 0.25, (0.2, 0.2, 0.0), phase=index * 2.1, rest=ONE))
    else:
        raise KeyError(f"{name} is not a tide arrow")
    missing = sorted(set(clip.bones) - {bone.name for bone in built.model.bones})
    if missing:
        raise ValueError(f"{name} fly moves bones it lacks: {missing}")
    return clip
