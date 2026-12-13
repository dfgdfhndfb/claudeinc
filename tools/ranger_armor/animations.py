"""The ranger sets' animations, one file per set (``animations/ranger_armor/<set>.animation.json``), shared by its
four pieces (each piece's model uses the tracks of the bones it has):

* ``idle`` (loop, 6 s): the hood and cape breathe, straps and pouches settle, the quiver sways, lenses and eyes
  glint and blink, orbs and cores breathe, rings turn, floating crystals drift;
* ``move`` (loop, 1 s, weighted by speed): the quiver swings and its arrows rattle, pouches and the cape trail,
  straps bounce, floating parts lag behind;
* ``aim`` (loop, 2 s, layered while aiming): the visor's lens flares and holds bright, eyes widen, the hood draws
  in, the straps pull tight, rings speed up, floating parts gather close;
* ``fire`` (once, 0.5 s): a kick through the straps, quiver and pauldron, the lens flashes, the core pulses,
  floating parts are thrown out and drift back;
* ``hurt`` (loop, 0.6 s, weighted by how hurt the wearer is): a tremor through plates, hood, quiver and cape.
"""

from __future__ import annotations

import re

from tools.ranger_weapons.clips import ONE, Clip, kick, pulse, spin, uniform, wave
from tools.summoner_armor.geometry import Model

from .palette import ArmourSet

IDLE = 6.0
MOVE = 1.0
AIM = 2.0
FIRE = 0.5
HURT = 0.6

CAPE = re.compile(r"^cape_(\d+)$")
POUCH = re.compile(r"^pouch_(\d+)$")
RING = re.compile(r"^ring_(\d+)$")
FLOAT = re.compile(r"^float_")
EYE = re.compile(r"^eye_\d+$")
PAULDRON = re.compile(r"^plate_pauldron_l_(\d+)$")


def for_set(armour: ArmourSet, models: list[Model]) -> dict:
    """The set's animation file, built from the bones its four models have."""
    names = [bone.name for model in models for bone in model.bones]
    idle, move, aim, fire, hurt = (Clip(IDLE, True), Clip(MOVE, True), Clip(AIM, True), Clip(FIRE),
                                   Clip(HURT, True))
    for index, name in enumerate(names):
        phase = index * 0.9
        if name == "hood":
            idle.rot(name, wave(IDLE, 3.0, (0.8, 0.0, 0.0), phase=phase))
            move.rot(name, wave(MOVE, 0.5, (1.5, 0.0, 0.8), phase=phase))
            aim.scale(name, [(0.0, (0.97, 0.99, 0.97)), (AIM, (0.97, 0.99, 0.97))])
            aim.rot(name, [(0.0, (-3.0, 0.0, 0.0)), (AIM, (-3.0, 0.0, 0.0))])
            hurt.rot(name, wave(HURT, 0.15, (2.0, 0.0, 1.5), phase=phase, steps=4))
        elif name == "lens":
            idle.scale(name, wave(IDLE, 3.0, (0.03, 0.03, 0.03), rest=ONE))
            aim.scale(name, wave(AIM, 1.0, (0.04, 0.04, 0.04), rest=uniform(1.18)))
            fire.scale(name, pulse(0.0, 0.05, 0.4, 1.35))
        elif EYE.match(name):
            blink = 1.4 + (index * 1.3) % 3.0
            idle.scale(name, [(0.0, ONE), (blink, ONE), (blink + 0.08, (1.0, 0.15, 1.0)), (blink + 0.18, ONE),
                              (IDLE, ONE)])
            aim.scale(name, [(0.0, uniform(1.25)), (AIM, uniform(1.25))])
            fire.scale(name, pulse(0.0, 0.05, 0.4, 1.4))
        elif name in ("strap_front", "strap_back"):
            idle.rot(name, wave(IDLE, 3.0, (0.0, 0.0, 0.4), phase=phase))
            move.rot(name, wave(MOVE, 0.5, (1.2, 0.0, 1.0), phase=phase))
            aim.scale(name, [(0.0, (0.98, 0.98, 1.0)), (AIM, (0.98, 0.98, 1.0))])
            fire.rot(name, kick((0.0, 0.04, FIRE), (0.0, 0.0, -3.0), settle=(0.0, 0.0, 0.8)))
            hurt.rot(name, wave(HURT, 0.15, (1.0, 0.0, 1.0), phase=phase, steps=4))
        elif name == "quiver":
            idle.rot(name, wave(IDLE, 3.0, (0.8, 0.0, 1.2), phase=phase))
            move.rot(name, wave(MOVE, 0.5, (4.0, 0.0, 6.0), phase=phase))
            aim.rot(name, [(0.0, (-2.0, 0.0, 0.0)), (AIM, (-2.0, 0.0, 0.0))])
            fire.rot(name, kick((0.0, 0.05, FIRE), (6.0, 0.0, -4.0), settle=(-1.5, 0.0, 1.0)))
            hurt.rot(name, wave(HURT, 0.15, (3.0, 0.0, 2.0), phase=phase, steps=4))
        elif name == "quiver_arrows":
            move.pos(name, wave(MOVE, 0.25, (0.0, 0.25, 0.0), phase=phase))
            fire.pos(name, kick((0.0, 0.04, FIRE), (0.0, 0.5, 0.0)))
        elif match := CAPE.match(name):
            lag = int(match.group(1)) * 0.8
            idle.rot(name, wave(IDLE, 3.0, (2.0 + lag, 0.0, 0.6), phase=-lag))
            move.rot(name, wave(MOVE, 0.5, (8.0 + 3.0 * lag, 0.0, 2.0), phase=-lag, rest=(10.0, 0.0, 0.0)))
            fire.rot(name, kick((0.0, 0.06 + 0.03 * lag, FIRE), (6.0, 0.0, 0.0)))
            hurt.rot(name, wave(HURT, 0.15, (3.0, 0.0, 1.0), phase=-lag, steps=4))
        elif match := POUCH.match(name):
            idle.rot(name, wave(IDLE, 3.0, (1.0, 0.0, 0.0), phase=phase))
            move.rot(name, wave(MOVE, 0.5, (9.0, 0.0, 3.0), phase=phase))
            hurt.rot(name, wave(HURT, 0.15, (3.0, 0.0, 0.0), phase=phase, steps=4))
        elif name == "holster":
            move.rot(name, wave(MOVE, 0.5, (5.0, 0.0, 0.0), phase=phase))
        elif match := PAULDRON.match(name):
            layer = int(match.group(1))
            idle.rot(name, wave(IDLE, 3.0, (0.0, 0.0, 0.5 + 0.2 * layer), phase=phase))
            move.rot(name, wave(MOVE, 0.5, (0.0, 0.0, 2.0 + layer), phase=phase))
            fire.rot(name, kick((0.0, 0.05, FIRE), (0.0, 0.0, 4.0 + layer)))
            hurt.rot(name, wave(HURT, 0.1, (1.5, 0.0, 2.0), phase=phase, steps=4))
        elif name.startswith(("plate_knee_", "plate_thigh_", "plate_ab_", "plate_skull", "mask")):
            hurt.rot(name, wave(HURT, 0.15, (1.5, 1.0, 1.0), phase=phase, steps=4))
            if name.startswith("plate_ab_"):
                idle.pos(name, wave(IDLE, 3.0, (0.0, 0.0, -0.1), phase=phase * 0.3))
        elif match := RING.match(name):
            turns = (1.0, -1.0, 2.0)[int(match.group(1)) % 3]
            idle.rot(name, spin(IDLE, turns, 1))
            aim.rot(name, spin(AIM, turns, 1))
            fire.scale(name, pulse(0.0, 0.06, FIRE, 1.15))
        elif FLOAT.match(name):
            idle.pos(name, wave(IDLE, 3.0, (0.0, 0.4, 0.0), phase=phase))
            idle.rot(name, wave(IDLE, 6.0, (4.0, 12.0, 6.0), phase=phase))
            move.pos(name, wave(MOVE, 0.5, (0.0, 0.2, 0.3), phase=phase, rest=(0.0, 0.0, 0.6)))
            aim.pos(name, [(0.0, (0.0, -0.3, -0.8)), (AIM, (0.0, -0.3, -0.8))])
            fire.pos(name, kick((0.0, 0.06, FIRE), (0.0, 0.8, 1.2)))
            hurt.pos(name, wave(HURT, 0.1, (0.2, 0.2, 0.2), phase=phase, steps=4))
        elif name == "core":
            idle.scale(name, wave(IDLE, 1.5, (0.06, 0.06, 0.06), phase=phase, rest=ONE))
            aim.scale(name, wave(AIM, 0.5, (0.05, 0.05, 0.05), rest=uniform(1.08)))
            fire.scale(name, pulse(0.0, 0.05, FIRE, 1.25))
        elif name.startswith("orb_"):
            idle.scale(name, wave(IDLE, 3.0, (0.05, 0.05, 0.05), phase=phase, rest=ONE))
            fire.scale(name, pulse(0.0, 0.06, FIRE, 1.15))
        elif name.startswith("crystal_") and armour.channels:
            idle.scale(name, wave(IDLE, 3.0, (0.03, 0.06, 0.03), phase=phase, rest=ONE))
        elif name.startswith("horn_") and name.endswith("_0") and armour.cores:
            hurt.rot(name, wave(HURT, 0.15, (1.0, 0.0, 0.0), phase=phase, steps=4))
    if not aim.bones:
        raise ValueError(f"{armour.id}: nothing lights or tightens when aiming")
    prefix = f"animation.ranger_armor.{armour.id}"
    clips = {"idle": idle, "move": move, "aim": aim, "fire": fire, "hurt": hurt}
    return {"format_version": "1.8.0", "animations": {f"{prefix}.{name}": clip.json() for name, clip in clips.items()}}
