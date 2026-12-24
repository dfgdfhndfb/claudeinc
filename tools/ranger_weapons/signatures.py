"""Each weapon's animation signature: what only it does, on top of its category's mechanics."""

from __future__ import annotations

from collections.abc import Callable

import math
import random
import re

from .clips import IDLE_LENGTH, ONE, ZERO, Clip, axis_value, kick, pulse, spin, uniform, wave
from .kit import Built
from .roster import Weapon

Signature = Callable[[Weapon, Built, dict[str, Clip]], None]

SIGNATURES: dict[str, Signature] = {}


def signature(weapon_id: str) -> Signature:
    """The signature of a weapon.

    :raises KeyError: if the weapon has none
    """
    try:
        return SIGNATURES[weapon_id]
    except KeyError:
        raise KeyError(f"no animation signature for {weapon_id}") from None




def _register(weapon_id: str) -> Callable[[Signature], Signature]:
    def wrap(function: Signature) -> Signature:
        SIGNATURES[weapon_id] = function
        return function
    return wrap


def _names(built: Built) -> set[str]:
    return {bone.name for bone in built.model.bones}


def _idle(clips: dict[str, Clip]) -> Clip:
    return clips.setdefault("idle", Clip(IDLE_LENGTH, True))


# ---------------------------------------------------------------------------------------------------------------
# Bows
# ---------------------------------------------------------------------------------------------------------------

@_register("bubblewood_bow")
def _bubblewood_bow(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Bubbles rise through the grip's window; the tip bubbles shiver as the string is loosed."""
    for index in range(3):
        _idle(clips).pos(f"orb_grip_{index}", wave(IDLE_LENGTH, 2.0, (0.0, 0.35, 0.0), phase=index * 2.1))
    for tip in ("orb_tip_top", "orb_tip_bottom"):
        clips["fire_charged"].scale(tip, pulse(0.0, 0.06, 0.4, 1.35))
        clips["fire"].scale(tip, pulse(0.0, 0.06, 0.35, 1.18))


# ---------------------------------------------------------------------------------------------------------------
# Pistols
# ---------------------------------------------------------------------------------------------------------------

@_register("soapshot")
def _soapshot(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The soap solution sloshes in its chamber; rounds bob behind the grip window."""
    _idle(clips).scale("chamber_0", wave(IDLE_LENGTH, 3.0, (0.0, 0.04, 0.0), rest=ONE))
    for index in range(4):
        _idle(clips).pos(f"mag_round_{index}", wave(IDLE_LENGTH, 2.0, (0.0, 0.08, 0.0), phase=index * 1.4))


@_register("bubble_revolver")
def _bubble_revolver(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The cylinder turns a chamber on every shot as the hammer is cocked; a reload swings it out on its crane,
    spins it and closes it with a flick; the inspection spins it like a roulette wheel."""
    clips["fire"].rot("cylinder", [(0.0, ZERO), (0.12, ZERO, "linear"), (0.24, axis_value(2, -60.0), "linear"),
                                   (0.3, axis_value(2, -60.0))])
    clips["critical"].rot("cylinder", [(0.0, ZERO), (0.1, ZERO, "linear"), (0.3, axis_value(2, -60.0), "linear"),
                                       (0.45, axis_value(2, -60.0))])
    clips["empty"].rot("cylinder", [(0.0, ZERO), (0.08, ZERO, "linear"), (0.2, axis_value(2, -60.0), "linear"),
                                    (0.3, axis_value(2, -60.0))])
    for name in ("reload", "reload_empty"):
        clip = clips[name]
        length = clip.length
        clip.rot("crane", [(0.0, ZERO), (0.12, ZERO, "linear"), (0.3, axis_value(2, 72.0)),
                           (length * 0.75, axis_value(2, 72.0), "linear"), (length * 0.82, axis_value(2, -3.0),
                                                                             "linear"), (length * 0.9, ZERO),
                           (length, ZERO)])
        clip.rot("cylinder", [(0.0, ZERO), (0.3, ZERO), (length * 0.45, axis_value(2, 0.0)),
                              (length * 0.7, axis_value(2, -540.0)), (length * 0.85, axis_value(2, -720.0)),
                              (length, axis_value(2, -720.0))])
        clip.pos("grip_l", [(0.0, ZERO), (0.3, (0.4, 2.6, -1.8)), (length * 0.6, (0.8, 3.2, -2.0)),
                            (length * 0.8, (0.2, 2.0, -1.5)), (length, ZERO)])
    inspect = clips["inspect"]
    inspect.rot("crane", [(0.0, ZERO), (0.3, ZERO, "linear"), (0.5, axis_value(2, 72.0)), (1.9, axis_value(2, 72.0),
                                                                                         "linear"),
                          (2.0, ZERO, "linear"), (2.1, axis_value(2, -3.0)), (2.6, ZERO)])
    inspect.rot("cylinder", [(0.0, ZERO), (0.5, ZERO), (0.6, axis_value(2, -120.0), "linear"),
                             (1.6, axis_value(2, -1080.0)), (1.9, axis_value(2, -1140.0)), (2.6, axis_value(2, -1140.0))])
    clips["equip"].rot("cylinder", [(0.0, axis_value(2, 180.0)), (0.4, axis_value(2, -10.0)), (0.55, ZERO)])
    clips["unequip"].rot("cylinder", [(0.0, ZERO), (clips["unequip"].length, axis_value(2, -120.0))])
    clips["unequip"].rot("hammer", [(0.0, ZERO), (clips["unequip"].length, (20.0, 0.0, 0.0))])
    # A jam: the cylinder binds half-way, the hammer stops at half-cock, the crane is knocked and it frees.
    jam = clips["jam"]
    jam.rot("cylinder", [(0.0, ZERO), (0.1, axis_value(2, -25.0), "linear"), (0.3, axis_value(2, -25.0)),
                         (0.36, axis_value(2, -21.0)), (0.42, axis_value(2, -26.0)), (0.7, axis_value(2, -25.0),
                                                                                    "linear"),
                         (0.85, axis_value(2, -60.0), "linear"), (1.3, axis_value(2, -60.0))])
    jam.rot("hammer", [(0.0, ZERO), (0.1, (14.0, 0.0, 0.0)), (0.75, (14.0, 0.0, 0.0)), (0.9, ZERO), (1.3, ZERO)])
    jam.rot("crane", [(0.0, ZERO), (0.62, ZERO, "linear"), (0.68, axis_value(2, 8.0), "linear"), (0.8, ZERO),
                      (1.3, ZERO)])
    jam.pos("grip_l", [(0.0, ZERO), (0.45, (0.8, 2.6, -1.0)), (0.66, (0.9, 2.8, -1.0)), (0.9, ZERO), (1.3, ZERO)])


@_register("double_trouble")
def _double_trouble(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Two shots, one barrel each (the top one on a plain shot, both on a critical); a reload breaks it open on
    its hinge with the top lever, the hammers re-cock as it opens, and it is snapped shut."""
    clips["fire"].pos("barrel_1", [(0.0, ZERO), (0.3, ZERO)])
    for name in ("reload", "reload_empty"):
        clip = clips[name]
        length = clip.length
        clip.rot("latch", [(0.0, ZERO), (0.08, ZERO, "linear"), (0.18, axis_value(1, -40.0)),
                           (length * 0.82, axis_value(1, -40.0), "linear"), (length * 0.86, ZERO, "linear"),
                           (length, ZERO)])
        clip.rot("breech", [(0.0, ZERO), (0.15, ZERO, "linear"), (0.32, (36.0, 0.0, 0.0)),
                            (0.38, (33.0, 0.0, 0.0)), (length * 0.78, (34.0, 0.0, 0.0), "linear"),
                            (length * 0.84, (-1.5, 0.0, 0.0), "linear"), (length * 0.9, ZERO), (length, ZERO)])
        for hammer in ("hammer", "hammer_1"):
            clip.rot(hammer, [(0.0, (30.0, 0.0, 0.0)), (0.2, (30.0, 0.0, 0.0)), (0.4, (-8.0, 0.0, 0.0)),
                              (0.5, ZERO), (length, ZERO)])
        if "magazine" in clip.bones:
            del clip.bones["magazine"]
        clip.pos("grip_l", [(0.0, ZERO), (0.35, (0.0, 2.0, -3.5)), (length * 0.5, (0.6, 1.0, -4.5)),
                            (length * 0.75, (0.0, 2.6, -5.0)), (length * 0.85, (0.0, 3.4, -5.0)), (length, ZERO)])
    for name, strength in (("critical", 1.0), ("special", 1.0)):
        if name in clips:
            clips[name].pos("barrel_1", kick((0.0, 0.05, 0.4), (0.0, 0.0, 0.5 * strength)))
            clips[name].rot("hammer_1", kick((0.0, 0.04, 0.4), (38.0, 0.0, 0.0), settle=(12.0, 0.0, 0.0)))
    inspect = clips["inspect"]
    inspect.rot("breech", [(0.0, ZERO), (0.5, ZERO, "linear"), (0.75, (30.0, 0.0, 0.0)), (1.7, (30.0, 0.0, 0.0),
                                                                                         "linear"),
                           (1.8, ZERO, "linear"), (2.6, ZERO)])
    inspect.rot("latch", [(0.0, ZERO), (0.4, ZERO, "linear"), (0.5, axis_value(1, -40.0)),
                          (1.75, axis_value(1, -40.0), "linear"), (1.82, ZERO, "linear"), (2.6, ZERO)])


@_register("foamstorm")
def _foamstorm(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Foam swirls in the big chamber (its core turns); every shot squeezes the chamber and the lamps chase."""
    _idle(clips).rot("core", spin(IDLE_LENGTH, 3.0, 1))
    clips["fire"].scale("orb_chamber", [(0.0, ONE, "linear"), (0.04, (1.06, 0.9, 1.06), "linear"),
                                        (0.18, (0.98, 1.04, 0.98)), (0.3, ONE)])
    clips["fire"].rot("core", [(0.0, ZERO), (0.3, axis_value(1, 120.0))])
    for index in range(3):
        clips["fire"].scale(f"mode_light_{index}", pulse(0.03 + index * 0.05, 0.08 + index * 0.05,
                                                         0.2 + index * 0.03, 1.4))
    clips["reload"].scale("orb_chamber", [(0.0, ONE), (0.4, uniform(0.9)), (1.1, uniform(1.05)), (1.4, ONE)])


@_register("venom_popper")
def _venom_popper(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The petals of the tip flare open on each shot and close; the sac's bubbles rise and burst."""
    for index in range(4):
        petal = f"petal_{index}"
        angle = math.radians(45.0 + index * 90.0)
        # Each petal opens outwards: a turn about the axis along its base (perpendicular to its direction).
        # The petal's tip (towards -z) tips outwards along its radius: about x for the y part, about y for x.
        opening = (-24.0 * math.sin(angle), -24.0 * math.cos(angle), 0.0)
        clips["fire"].rot(petal, kick((0.0, 0.04, 0.3), opening))
        clips["critical"].rot(petal, kick((0.0, 0.04, 0.45), tuple(v * 1.5 for v in opening)))
        _idle(clips).rot(petal, wave(IDLE_LENGTH, 3.0, tuple(v * 0.15 for v in opening), phase=index * 0.5))
        clips["equip"].rot(petal, [(0.0, tuple(v * -0.6 for v in opening)), (clips["equip"].length, ZERO)])
    for index, name in enumerate(("orb_sac_0", "orb_sac_1")):
        _idle(clips).pos(name, wave(IDLE_LENGTH, 2.0, (0.0, 0.3, 0.0), phase=index * 2.5))


@_register("magma_pop")
def _magma_pop(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The magma churns in its cage; a reload vents heat (the chamber cools and flares back)."""
    _idle(clips).scale("chamber_0", wave(IDLE_LENGTH, 1.5, (0.03, 0.05, 0.02), rest=ONE))
    for name in ("reload", "reload_empty"):
        clips[name].scale("chamber_0", [(0.0, ONE), (0.3, uniform(0.85)), (clips[name].length * 0.85,
                                                                           uniform(1.08)),
                                        (clips[name].length, ONE)])


@_register("portal_pistol")
def _portal_pistol(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The rings whip a quarter turn round the centre on every shot and spin down on a reload."""
    clips["fire"].rot("ring_0", [(0.0, ZERO), (0.3, axis_value(2, 90.0))])
    clips["fire"].rot("ring_1", [(0.0, ZERO), (0.3, axis_value(0, -120.0))])
    for name in ("reload", "reload_empty"):
        clips[name].rot("ring_0", [(0.0, ZERO), (clips[name].length, axis_value(2, 360.0))])
        clips[name].scale("orb_core_portal", [(0.0, ONE), (0.4, uniform(0.5)), (clips[name].length * 0.85,
                                                                                uniform(1.15)),
                                              (clips[name].length, ONE)])


@_register("jellyfish_blaster")
def _jellyfish_blaster(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The bell breathes like a swimming jellyfish and contracts hard on every shot; the core crackles."""
    _idle(clips).scale("chamber_0", wave(IDLE_LENGTH, 2.0, (0.04, -0.06, 0.04), rest=ONE))
    clips["fire"].scale("chamber_0", [(0.0, ONE, "linear"), (0.05, (0.9, 1.12, 0.9), "linear"),
                                      (0.18, (1.06, 0.94, 1.06)), (0.3, ONE)])
    clips["critical"].scale("chamber_0", [(0.0, ONE, "linear"), (0.05, (0.85, 1.2, 0.85), "linear"),
                                          (0.25, (1.08, 0.92, 1.08)), (0.45, ONE)])


@_register("mimic_maw")
def _mimic_maw(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The jaw snaps open on every shot, chews idly, gapes to swallow a new magazine; its eyes look about."""
    _idle(clips).rot("jaw", [(0.0, ZERO), (1.6, ZERO), (1.9, (9.0, 0.0, 0.0)), (2.1, (3.0, 0.0, 0.0)),
                             (2.3, (8.0, 0.0, 0.0)), (2.6, ZERO), (IDLE_LENGTH, ZERO)])
    clips["fire"].rot("jaw", kick((0.0, 0.04, 0.3), (28.0, 0.0, 0.0), settle=(6.0, 0.0, 0.0)))
    clips["critical"].rot("jaw", kick((0.0, 0.05, 0.45), (40.0, 0.0, 0.0), settle=(10.0, 0.0, 0.0)))
    clips["empty"].rot("jaw", kick((0.0, 0.05, 0.3), (10.0, 0.0, 0.0)))
    for name in ("reload", "reload_empty"):
        length = clips[name].length
        clips[name].rot("jaw", [(0.0, ZERO), (length * 0.5, ZERO), (length * 0.62, (42.0, 0.0, 0.0)),
                                (length * 0.8, (40.0, 0.0, 0.0), "linear"), (length * 0.85, (-2.0, 0.0, 0.0), "linear"),
                                (length * 0.92, (4.0, 0.0, 0.0)), (length, ZERO)])
    inspect = clips["inspect"]
    inspect.rot("jaw", [(0.0, ZERO), (0.8, ZERO), (1.3, (34.0, 0.0, 0.0)), (1.8, (30.0, 0.0, 0.0)),
                        (2.0, (6.0, 0.0, 0.0)), (2.6, ZERO)])
    for index in range(4):
        eye = f"eye_{index}"
        look = wave(IDLE_LENGTH, 3.0, (6.0, 18.0, 0.0), phase=index * 1.1)
        _idle(clips).rot(eye, look)
        inspect.rot(eye, [(0.0, ZERO), (0.6, (0.0, 30.0, 0.0)), (1.2, (-10.0, -30.0, 0.0)), (2.0, (5.0, 10.0, 0.0)),
                          (2.6, ZERO)])


@_register("sovereign_handcannon")
def _sovereign_handcannon(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The gold shards draw in to the barrel as it charges and burst out on the charged shot; the special sets
    them circling the muzzle while the core blazes."""
    centre = (0.0, 4.0, -8.0)
    for index in range(4):
        bone = f"float_{index}"
        pivot = built.model.get(bone).pivot
        inward = tuple((c - p) * 0.35 for c, p in zip(centre, pivot))
        clips["charge"].pos(bone, [(0.0, ZERO), (1.0, inward)])
        clips["fire_charged"].pos(bone, [(0.0, inward, "linear"), (0.08, tuple(-v * 1.2 for v in inward), "linear"),
                                         (0.7, ZERO)])
        clips["special"].rot(bone, [(0.0, ZERO), (1.2, axis_value(1, 360.0 if index % 2 else -360.0))])
    clips["special"].scale("orb_core_sovereign", [(0.0, ONE), (0.3, uniform(1.45)), (0.9, uniform(1.3)), (1.2, ONE)])


# ---------------------------------------------------------------------------------------------------------------
# Rifles
# ---------------------------------------------------------------------------------------------------------------

@_register("bubble_carbine")
def _bubble_carbine(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Bubbles drift in the see-through magazine; each shot sends the top one up the feed."""
    for index in range(int(built.rig.number("rounds"))):
        _idle(clips).pos(f"orb_round_{index}", wave(IDLE_LENGTH, 2.0, (0.0, 0.12, 0.05), phase=index * 1.2))


@_register("foamstorm_ar")
def _foamstorm_ar(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The vents glow hotter with every shot and cool in idle; a reload vents them."""
    _idle(clips).scale("chamber_0", wave(IDLE_LENGTH, 3.0, (0.0, 0.06, 0.0), rest=ONE))
    for name in ("reload", "reload_empty"):
        length = clips[name].length
        clips[name].scale("chamber_0", [(0.0, ONE), (length * 0.2, (1.0, 0.6, 1.0)), (length * 0.8, (1.0, 0.7, 1.0)),
                                        (length, ONE)])


@_register("serpent_assault_rifle")
def _serpent_assault_rifle(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The serpent's jaw at the muzzle hisses open on every shot and the core beats."""
    clips["fire"].rot("jaw", kick((0.0, 0.03, 0.16), (16.0, 0.0, 0.0)))
    clips["critical"].rot("jaw", kick((0.0, 0.05, 0.45), (30.0, 0.0, 0.0), settle=(8.0, 0.0, 0.0)))
    _idle(clips).rot("jaw", [(0.0, ZERO), (3.0, ZERO), (3.3, (10.0, 0.0, 0.0)), (3.6, ZERO), (IDLE_LENGTH, ZERO)])
    clips["inspect"].rot("jaw", [(0.0, ZERO), (1.6, ZERO), (1.9, (24.0, 0.0, 0.0)), (2.4, (20.0, 0.0, 0.0)),
                                 (3.0, ZERO)])


@_register("frostline")
def _frostline(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The crystals on top shiver with cold; the frost tubes breathe in turn; the coolant drum turns as it
    feeds."""
    for index in range(4):
        _idle(clips).scale(f"crystal_top_{index}", wave(IDLE_LENGTH, 3.0, (0.03, 0.08, 0.03), phase=index * 1.6,
                                                        rest=ONE))
        clips["critical"].scale(f"crystal_top_{index}", pulse(0.0, 0.06, 0.4, 1.25))
    for index in range(2):
        _idle(clips).scale(f"chamber_{index}", wave(IDLE_LENGTH, 2.0, (0.04, 0.04, 0.0), phase=index * 3.1,
                                                    rest=ONE))


@_register("emberstorm")
def _emberstorm(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The heat chamber smoulders in idle and flares hard on a critical."""
    _idle(clips).scale("chamber_0", wave(IDLE_LENGTH, 1.5, (0.02, 0.05, 0.02), rest=ONE))
    clips["critical"].scale("chamber_0", pulse(0.0, 0.05, 0.45, 1.25))


@_register("tri_bubble_rifle")
def _tri_bubble_rifle(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Switching mode turns the triple barrel a third of a circle while the three chambers flare in turn."""
    switch = clips["mode_switch"]
    switch.rot("barrel_0", [(0.0, ZERO, "linear"), (0.3, axis_value(2, -120.0), "linear"),
                            (0.36, axis_value(2, -115.0)), (0.45, axis_value(2, -120.0))])
    for index in range(3):
        switch.scale(f"chamber_{index}", pulse(index * 0.08, index * 0.08 + 0.08, index * 0.08 + 0.25, 1.25))
        _idle(clips).scale(f"orb_chamber_{index}", wave(IDLE_LENGTH, 3.0, (0.04, 0.04, 0.04), phase=index * 2.0,
                                                        rest=ONE))
    clips["inspect"].rot("barrel_0", [(0.0, ZERO), (1.5, ZERO), (2.4, axis_value(2, -360.0)),
                                      (3.0, axis_value(2, -360.0))])


@_register("arc_jelly_rifle")
def _arc_jelly_rifle(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The arc prongs at the muzzle spread as it fires and snap back; the jelly pulses like a heart."""
    for index in range(3):
        angle = math.radians(90.0 + index * 120.0)
        spread = (-14.0 * math.sin(angle), -14.0 * math.cos(angle), 0.0)
        clips["fire"].rot(f"prong_{index}", kick((0.0, 0.03, 0.16), spread))
        clips["critical"].rot(f"prong_{index}", kick((0.0, 0.05, 0.45), tuple(v * 1.6 for v in spread)))
        _idle(clips).rot(f"prong_{index}", wave(IDLE_LENGTH, 1.0, tuple(v * 0.2 for v in spread),
                                                phase=index * 2.0))
    _idle(clips).scale("chamber_0", [(0.0, ONE), (0.15, uniform(1.06)), (0.3, ONE), (0.45, uniform(1.03)),
                                     (1.0, ONE), (1.15, uniform(1.06)), (1.3, ONE), (1.45, uniform(1.03)),
                                     (2.0, ONE), (IDLE_LENGTH, ONE)])


@_register("hivebreaker")
def _hivebreaker(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The wings buzz (faster as it fires), the mandibles snap on every shot, the honey chamber sloshes."""
    for index, sign in enumerate((-1, 1)):
        _idle(clips).rot(f"wing_{index}", wave(IDLE_LENGTH, 0.5, (0.0, 0.0, sign * 6.0), phase=index))
        clips["fire"].rot(f"wing_{index}", wave(0.16, 0.08, (0.0, 0.0, sign * 10.0), steps=4))
        clips["fire"].rot(f"mandible_{index}", kick((0.0, 0.03, 0.15), (0.0, sign * 18.0, 0.0)))
        clips["critical"].rot(f"mandible_{index}", kick((0.0, 0.05, 0.4), (0.0, sign * 28.0, 0.0)))
        clips["inspect"].rot(f"wing_{index}", wave(3.0, 0.25, (0.0, 0.0, sign * 14.0), phase=index))
    _idle(clips).scale("chamber_0", wave(IDLE_LENGTH, 3.0, (0.0, 0.05, 0.0), rest=ONE))


@_register("draconic_assault")
def _draconic_assault(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The core in the receiver gathers fire through the special: it swells and the energy lamps fill one by
    one, then it blazes for the empowered burst."""
    special = clips["special"]
    special.scale("core", [(0.0, ONE), (0.3, uniform(1.3)), (0.9, uniform(1.25)), (1.2, ONE)])
    for index in range(4):
        start = 0.1 + index * 0.12
        special.scale(f"charge_{index}", [(0.0, uniform(0.2)), (start, uniform(0.2), "linear"),
                                          (start + 0.08, uniform(1.4)), (start + 0.2, ONE), (1.2, ONE)])
    clips["fire"].scale("core", pulse(0.0, 0.03, 0.15, 1.12))


@_register("chaotic_bubble_rifle")
def _chaotic_bubble_rifle(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The heart turns on every axis at once; every shot jolts the floating plates each its own way; the
    special throws them wide and draws them back."""
    _idle(clips).rot("core", [(0.0, ZERO, "linear"), (IDLE_LENGTH, (360.0, 720.0, 360.0), "linear")])
    for index in range(5):
        jolt = ((index * 37) % 7 - 3) * 0.25, ((index * 53) % 5 - 2) * 0.3, ((index * 71) % 7 - 3) * 0.2
        clips["fire"].pos(f"float_{index}", kick((0.0, 0.03, 0.16), jolt))
        clips["fire"].rot(f"float_{index}", kick((0.0, 0.03, 0.16), (jolt[1] * 20.0, jolt[0] * 30.0, 0.0)))


# ---------------------------------------------------------------------------------------------------------------
# Sniper rifles
# ---------------------------------------------------------------------------------------------------------------

@_register("pearlshot")
def _pearlshot(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """A marksman's inspection: the bolt is opened and held while the chamber is checked, then run home."""
    inspect = clips["inspect"]
    inspect.rot("bolt_handle", [(0.0, ZERO), (0.3, ZERO, "linear"), (0.5, axis_value(2, 65.0)),
                                (1.9, axis_value(2, 65.0)), (2.2, ZERO, "linear"), (2.3, axis_value(2, -4.0)),
                                (3.2, ZERO)])
    inspect.pos("bolt", [(0.0, ZERO), (0.5, ZERO), (0.8, (0.0, 0.0, 2.0)), (1.7, (0.0, 0.0, 2.0)),
                         (2.0, ZERO, "linear"), (3.2, ZERO)])


@_register("frostbite_sniper")
def _frostbite_sniper(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Frost creeps: the ice along the barrel grows and shrinks in idle and bristles on a hit."""
    for index in range(5):
        _idle(clips).scale(f"crystal_frost_{index}", wave(IDLE_LENGTH, 3.0, (0.04, 0.1, 0.04), phase=index * 1.3,
                                                          rest=ONE))
        clips["critical"].scale(f"crystal_frost_{index}", pulse(0.0, 0.05, 0.5, 1.3))
    clips["fire"].scale("crystal_scope_tip", pulse(0.0, 0.05, 0.4, 1.2))


@_register("venom_longshot")
def _venom_longshot(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The scope is a living eye: it looks about, blinks its lid (the lens cap) and squints at the shot; the
    flask sloshes."""
    _idle(clips).rot("eye_0", wave(IDLE_LENGTH, 3.0, (5.0, 10.0, 0.0)))
    for name in ("equip", "inspect"):
        clips[name].bones.pop("lens", None)
    lid = [(0.0, ZERO), (2.0, ZERO), (2.08, (-70.0, 0.0, 0.0)), (2.2, ZERO), (IDLE_LENGTH, ZERO)]
    _idle(clips).rot("lens", lid)
    clips["fire"].rot("lens", kick((0.0, 0.04, 0.4), (-40.0, 0.0, 0.0)))
    clips["equip"].rot("lens", [(0.0, (-80.0, 0.0, 0.0)), (clips["equip"].length * 0.7, (-80.0, 0.0, 0.0)),
                                (clips["equip"].length, ZERO)])
    clips["inspect"].rot("eye_0", [(0.0, ZERO), (0.8, (0.0, 25.0, 0.0)), (1.6, (10.0, -25.0, 0.0)), (3.2, ZERO)])
    _idle(clips).scale("chamber_0", wave(IDLE_LENGTH, 2.0, (0.0, 0.05, 0.0), rest=ONE))


@_register("bubble_rail")
def _bubble_rail(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The rings run up the channel as it charges and are flung to the muzzle by the shot."""
    for index in range(4):
        advance = (0.0, 0.0, -1.2 - index * 0.2)
        clips["charge"].pos(f"ring_{index}", [(0.0, ZERO), (1.0, advance)])
        clips["fire_charged"].pos(f"ring_{index}", [(0.0, advance, "linear"),
                                                    (0.06 + index * 0.03, (0.0, 0.0, -3.0), "linear"),
                                                    (0.7, ZERO)])
        clips["fire"].pos(f"ring_{index}", kick((0.0, 0.04 + index * 0.02, 0.8), (0.0, 0.0, -1.0)))


@_register("portal_piercer")
def _portal_piercer(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The portal ring flares open as the shot goes through it and spins down; the upper scope's cap flips."""
    clips["fire"].scale("ring_0", [(0.0, ONE, "linear"), (0.05, uniform(1.3), "linear"), (0.5, ONE)])
    clips["fire"].scale("orb_core_portal", [(0.0, ONE, "linear"), (0.05, uniform(1.4), "linear"),
                                            (0.6, ONE)])
    clips["inspect"].rot("scope_upper", [(0.0, ZERO), (1.0, ZERO), (1.3, axis_value(2, 25.0)),
                                         (2.0, axis_value(2, 25.0)), (2.3, ZERO), (3.2, ZERO)])


@_register("celestial_longbow_rifle")
def _celestial_longbow_rifle(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Its bow limbs bend back and the string comes back as it charges, and spring forward on the charged
    shot."""
    for name, sign in (("l", 1.0), ("r", -1.0)):
        limb = f"limb_{name}"
        string = f"string_{name}"
        bend = axis_value(1, sign * 14.0)
        clips["charge"].rot(limb, [(0.0, ZERO), (1.0, bend)])
        clips["charge"].rot(string, [(0.0, ZERO), (1.0, axis_value(1, -sign * 22.0))])
        clips["charge"].scale(string, [(0.0, ONE), (1.0, (1.12, 1.0, 1.0))])
        clips["fire_charged"].rot(limb, [(0.0, bend, "linear"), (0.05, axis_value(1, -sign * 5.0), "linear"),
                                         (0.15, axis_value(1, sign * 2.0)), (0.4, ZERO)])
        clips["fire_charged"].rot(string, [(0.0, axis_value(1, -sign * 22.0), "linear"),
                                           (0.05, axis_value(1, sign * 6.0), "linear"),
                                           (0.15, axis_value(1, -sign * 2.0)), (0.4, ZERO)])
        clips["fire_charged"].scale(string, [(0.0, (1.12, 1.0, 1.0), "linear"), (0.05, ONE, "linear"),
                                             (0.4, ONE)])
        clips["fire"].rot(limb, kick((0.0, 0.04, 0.5), axis_value(1, -sign * 3.0)))
        clips["equip"].rot(limb, [(0.0, axis_value(1, -sign * 70.0)), (0.7, axis_value(1, sign * 4.0)),
                                  (clips["equip"].length, ZERO)])
        clips["unequip"].rot(limb, [(0.0, ZERO), (clips["unequip"].length, axis_value(1, -sign * 70.0))])


@_register("abyssal_executioner")
def _abyssal_executioner(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The blade under the barrel thrusts out on the charged shot and on inspection, and slides home."""
    thrust = (0.0, 0.0, -1.8)
    clips["fire_charged"].pos("blade", kick((0.0, 0.05, 0.7), thrust))
    clips["inspect"].pos("blade", [(0.0, ZERO), (2.2, ZERO), (2.35, thrust, "linear"), (2.8, thrust),
                                   (3.1, ZERO)])
    clips["equip"].pos("blade", [(0.0, (0.0, 0.0, 3.0)), (clips["equip"].length * 0.8, (0.0, 0.0, -0.2)),
                                 (clips["equip"].length, ZERO)])


@_register("draconic_obliterator")
def _draconic_obliterator(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The dragon's jaw opens wider the more it charges and roars on the shot; the special holds it agape while
    the core blazes."""
    clips["fire"].rot("jaw", kick((0.0, 0.05, 0.6), (22.0, 0.0, 0.0), settle=(6.0, 0.0, 0.0)))
    clips["charge"].rot("jaw", [(0.0, ZERO), (1.0, (26.0, 0.0, 0.0))])
    clips["fire_charged"].rot("jaw", [(0.0, (26.0, 0.0, 0.0), "linear"), (0.05, (36.0, 0.0, 0.0), "linear"),
                                      (0.7, ZERO)])
    clips["special"].rot("jaw", [(0.0, ZERO), (0.25, (38.0, 0.0, 0.0)), (0.9, (34.0, 0.0, 0.0)), (1.2, ZERO)])
    clips["special"].scale("core", [(0.0, ONE), (0.3, uniform(1.4)), (0.9, uniform(1.3)), (1.2, ONE)])
    _idle(clips).rot("jaw", [(0.0, ZERO), (4.0, ZERO), (4.3, (8.0, 0.0, 0.0)), (4.7, ZERO), (IDLE_LENGTH, ZERO)])


@_register("timebreaker")
def _timebreaker(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Every shot ticks the clock rings a mark on, each its own way; the gear turns in its window."""
    _idle(clips).rot("gear", spin(IDLE_LENGTH, 2.0, 0))
    for index, step in enumerate((-30.0, 30.0, -60.0)):
        clips["fire"].rot(f"ring_{index}", [(0.0, ZERO), (0.1 + index * 0.08, ZERO, "linear"),
                                            (0.16 + index * 0.08, axis_value(2, step * 1.1), "linear"),
                                            (0.24 + index * 0.08, axis_value(2, step))])
        clips["fire"].scale(f"ring_{index}", pulse(0.1 + index * 0.08, 0.16 + index * 0.08, 0.5 + index * 0.08,
                                                   1.08))
    clips["inspect"].rot("gear", spin(clips["inspect"].length, 3.0, 0))


@_register("bubble_singularity_cannon")
def _bubble_singularity_cannon(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The three cores circle the barrel in idle, are drawn in to the bore as it charges and are hurled out by
    the shot; the special sets them spinning round the muzzle while the chambers burn."""
    bore = (0.0, 3.0, -16.0)
    for index in range(3):
        bone = f"float_{index}"
        pivot = built.model.get(bone).pivot
        inward = tuple((b - p) * 0.45 for b, p in zip(bore, pivot))
        clips["charge"].pos(bone, [(0.0, ZERO), (1.0, inward)])
        clips["fire_charged"].pos(bone, [(0.0, inward, "linear"), (0.06, tuple(-v * 0.8 for v in inward),
                                                                   "linear"), (0.7, ZERO)])
        clips["special"].rot(bone, [(0.0, ZERO), (1.2, axis_value(2, 360.0)), ])
        clips["special"].pos(bone, [(0.0, ZERO), (0.3, (0.0, 0.0, -4.0)), (0.9, (0.0, 0.0, -4.0)), (1.2, ZERO)])


# ---------------------------------------------------------------------------------------------------------------
# Crossbows
# ---------------------------------------------------------------------------------------------------------------

def _copy_channel(clips: dict[str, Clip], source: str, target: str, channel: str) -> None:
    """Gives ``target`` the same keys as ``source`` in every clip that moves ``source`` on ``channel``."""
    for clip in clips.values():
        if clip.has(source, channel):
            clip.set(target, channel, list(clip.bones[source][channel]))


@_register("foam_repeater")
def _foam_repeater(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The lever on top is thrown forward and back to span it (a repeater's stroke), and the bolts in the
    magazine drop one place as the feeder takes the lowest."""
    stroke = [(0.0, ZERO), (0.05, ZERO, "linear"), (0.18, (-55.0, 0.0, 0.0)), (0.3, (-50.0, 0.0, 0.0)),
              (0.38, ZERO, "linear"), (0.4, ZERO)]
    clips["cock"].rot("crank", stroke)
    reload = clips["reload"]
    length = reload.length
    reload.rot("crank", [(0.0, ZERO), (length * 0.66, ZERO, "linear"), (length * 0.76, (-55.0, 0.0, 0.0)),
                         (length * 0.86, ZERO, "linear"), (length, ZERO)])
    clips["inspect"].rot("crank", [(0.0, ZERO), (0.6, ZERO), (0.9, (-30.0, 0.0, 0.0)), (1.4, (-30.0, 0.0, 0.0)),
                                   (1.6, ZERO), (2.8, ZERO)])
    clips["cock"].scale("mag_round_0", [(0.0, ONE, "linear"), (0.15, uniform(0.0), "linear"),
                                        (0.35, uniform(0.0), "linear"), (0.4, ONE)])
    for index in (1, 2):
        clips["cock"].pos(f"mag_round_{index}", [(0.0, ZERO), (0.3, (0.0, -0.5, 0.0)), (0.39, (0.0, -0.5, 0.0),
                                                                                         "linear"),
                                                 (0.4, ZERO, "linear")])


@_register("twinshot_crossbow")
def _twinshot_crossbow(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Each prod has its lamp: they go dark as their bolts fly and light again, one after the other, as they are
    spanned; switching mode blinks them together."""
    for index in range(2):
        lamp = f"charge_{index}"
        clips["fire"].scale(lamp, [(0.0, ONE, "linear"), (0.04 + index * 0.05, uniform(0.3), "linear"),
                                   (0.45, uniform(0.3))])
        start = clips["cock"].length * (0.55 + index * 0.2)
        clips["cock"].scale(lamp, [(0.0, uniform(0.3)), (start, uniform(0.3), "linear"),
                                   (start + 0.08, uniform(1.4)), (min(clips["cock"].length, start + 0.2), ONE)])
        clips["mode_switch"].scale(lamp, pulse(0.0, 0.1, 0.45, 1.5))
        _idle(clips).scale(lamp, wave(IDLE_LENGTH, 2.0, (0.1, 0.1, 0.1), phase=index * math.pi, rest=ONE))


@_register("hydra_crossbow")
def _hydra_crossbow(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The three heads snap their jaws as the bolts leave, one after another; they hiss in idle."""
    for index in range(3):
        delay = index * 0.04
        clips["fire"].rot(f"jaw_{index}", [(0.0, ZERO), (delay, ZERO, "linear"), (delay + 0.05, (28.0, 0.0, 0.0),
                                                                                    "linear"),
                                           (delay + 0.25, (6.0, 0.0, 0.0)), (0.45, ZERO)])
        clips["critical"].rot(f"jaw_{index}", kick((0.0, 0.05, 0.45), (36.0, 0.0, 0.0)))
        hiss = 1.5 + index * 1.4
        _idle(clips).rot(f"jaw_{index}", [(0.0, ZERO), (hiss, ZERO), (hiss + 0.2, (18.0, 0.0, 0.0)),
                                          (hiss + 0.5, ZERO), (IDLE_LENGTH, ZERO)])


@_register("bubble_harpoon")
def _bubble_harpoon(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The reel pays out rope as the harpoon flies and winds it back on a reload; the bubble head wobbles."""
    clips["fire"].rot("crank", [(0.0, ZERO, "linear"), (0.45, axis_value(0, 900.0))])
    clips["reload"].rot("crank", [(0.0, ZERO), (clips["reload"].length * 0.5, axis_value(0, -1080.0)),
                                  (clips["reload"].length, axis_value(0, -1440.0))])
    _idle(clips).scale("orb_harpoon", wave(IDLE_LENGTH, 2.0, (0.05, -0.04, 0.05), rest=ONE))
    clips["cock"].bones.pop("crank", None)
    clips["cock"].rot("crank", [(0.0, ZERO), (clips["cock"].length, axis_value(0, -360.0))])


@_register("frostbite_launcher")
def _frostbite_launcher(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Frost crystals at the prod's tips grow as it is spanned and crack off a little as it fires."""
    for side in ("l", "r"):
        crystal_bone = f"crystal_tip_{side}"
        clips["fire"].scale(crystal_bone, kick((0.0, 0.04, 0.45), uniform(0.75), settle=uniform(1.05), rest=ONE))
        clips["cock"].scale(crystal_bone, [(0.0, uniform(0.75)), (clips["cock"].length, ONE)])
        _idle(clips).scale(crystal_bone, wave(IDLE_LENGTH, 3.0, (0.03, 0.08, 0.03), rest=ONE))


@_register("explosive_foam_crossbow")
def _explosive_foam_crossbow(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The foam seethes in its barrel; the lamps count down in turn on every shot."""
    _idle(clips).scale("chamber_0", [(0.0, ONE), (0.4, (1.03, 1.05, 1.0)), (0.7, (0.99, 0.98, 1.0)),
                                     (1.2, (1.04, 1.03, 1.0)), (1.5, ONE), (IDLE_LENGTH, ONE)])
    clips["fire"].scale("chamber_0", pulse(0.0, 0.06, 0.4, 1.1))
    for index in range(3):
        _idle(clips).scale(f"mode_light_{index}", [(0.0, ONE), (1.0 + index * 0.3, ONE),
                                                   (1.1 + index * 0.3, uniform(1.4)), (1.3 + index * 0.3, ONE),
                                                   (IDLE_LENGTH, ONE)])
        clips["fire"].scale(f"mode_light_{index}", pulse(0.05 + index * 0.08, 0.1 + index * 0.08,
                                                         0.25 + index * 0.06, 1.6))


@_register("chain_reaper")
def _chain_reaper(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The chains hanging from the arms sway, whip out as it fires and rattle on a reload."""
    for side, sign in (("l", 1.0), ("r", -1.0)):
        for link in range(4):
            bone = f"chain_{side}_{link}"
            lag = link * 0.7
            _idle(clips).rot(bone, wave(IDLE_LENGTH, 2.0, (8.0 + link * 2.0, 0.0, sign * 4.0), phase=-lag))
            clips["fire"].rot(bone, kick((0.0, 0.05 + link * 0.02, 0.45), (-30.0 - link * 6.0, 0.0, sign * 10.0)))
            clips["critical"].rot(bone, kick((0.0, 0.05 + link * 0.02, 0.5), (-45.0, 0.0, sign * 20.0)))
            clips["reload"].rot(bone, wave(clips["reload"].length, clips["reload"].length / 4,
                                           (14.0, 0.0, sign * 6.0), phase=-lag))


@_register("phantom_bolt")
def _phantom_bolt(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The feed core inside the see-through frame breathes and runs a bolt of light forward as it spans."""
    _idle(clips).scale("feeder", wave(IDLE_LENGTH, 2.0, (0.1, 0.1, 0.0), rest=ONE))
    clips["cock"].bones.pop("feeder", None)
    clips["cock"].pos("feeder", [(0.0, (0.0, 0.0, 2.0)), (clips["cock"].length * 0.7, (0.0, 0.0, -0.4)),
                                 (clips["cock"].length, ZERO)])
    clips["fire"].scale("orb_core_feed", pulse(0.0, 0.04, 0.4, 1.5))


@_register("bubble_beast_launcher")
def _bubble_beast_launcher(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The belly breathes and heaves as the creature is spat out; the creature on the rail wriggles."""
    _idle(clips).scale("chamber_0", wave(IDLE_LENGTH, 2.0, (0.05, 0.06, 0.0), rest=ONE))
    clips["fire"].scale("chamber_0", [(0.0, ONE, "linear"), (0.06, (0.88, 0.85, 1.05), "linear"),
                                      (0.25, (1.06, 1.08, 1.0)), (0.45, ONE)])
    clips["cock"].scale("chamber_0", [(0.0, ONE), (clips["cock"].length * 0.5, (1.1, 1.12, 1.0)),
                                      (clips["cock"].length, ONE)])
    _idle(clips).rot("orb_beast_bolt", wave(IDLE_LENGTH, 1.0, (0.0, 8.0, 6.0)))


@_register("draconic_cataclysm")
def _draconic_cataclysm(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Both cranks wind together; the skull's jaw opens as it charges and roars on the shot; the three chambers
    burn brighter one after another as it is spanned."""
    _copy_channel(clips, "crank", "crank_1", "rotation")
    clips["fire"].rot("jaw", kick((0.0, 0.05, 0.45), (24.0, 0.0, 0.0), settle=(6.0, 0.0, 0.0)))
    clips["charge"].rot("jaw", [(0.0, ZERO), (1.0, (22.0, 0.0, 0.0))])
    clips["fire_charged"].rot("jaw", [(0.0, (22.0, 0.0, 0.0), "linear"), (0.05, (34.0, 0.0, 0.0), "linear"),
                                      (0.6, (4.0, 0.0, 0.0))])
    clips["special"].rot("jaw", [(0.0, ZERO), (0.3, (36.0, 0.0, 0.0)), (0.9, (32.0, 0.0, 0.0)), (1.2, ZERO)])
    for index in range(3):
        start = clips["cock"].length * (0.2 + index * 0.2)
        clips["cock"].scale(f"chamber_{index}", pulse(start, start + 0.1, start + 0.3, 1.25))
        clips["charge"].scale(f"chamber_{index}", [(0.0, ONE), ((index + 1) / 3.0, uniform(1.25)), (1.0, uniform(1.2))])
        _idle(clips).scale(f"chamber_{index}", wave(IDLE_LENGTH, 1.5, (0.04, 0.04, 0.04), phase=index * 2.0,
                                                    rest=ONE))


@_register("serpent_longbow")
def _serpent_longbow(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The energy arc between head and tail springs out only at full draw and snaps away on the release; the
    serpent's coils tighten round the grip as it draws."""
    hidden = uniform(0.0)
    clips["draw"].scale("arc", [(0.0, hidden, "linear"), (0.86, hidden, "linear"), (0.95, uniform(1.1), "linear"),
                                (1.0, ONE, "linear")])
    for name in ("fire", "fire_charged"):
        start = ONE if name == "fire_charged" else hidden
        clips[name].scale("arc", [(0.0, start, "linear"), (0.08, hidden, "linear"),
                                  (clips[name].length, hidden, "linear")])
    _idle(clips).scale("arc", [(0.0, hidden), (IDLE_LENGTH, hidden)])
    for name in ("equip", "unequip", "reload", "inspect", "critical"):
        clips[name].scale("arc", [(0.0, hidden), (clips[name].length, hidden)])
    _idle(clips).rot("head", wave(IDLE_LENGTH, 3.0, (4.0, 8.0, 0.0)))
    clips["inspect"].rot("head", [(0.0, ZERO), (1.8, ZERO), (2.0, (-12.0, 20.0, 0.0)), (2.4, (-8.0, -16.0, 0.0)),
                                  (2.6, ZERO)])


@_register("rainbow_recurve")
def _rainbow_recurve(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The bubbles at the tips swell as it is drawn and pop out of step as it is loosed."""
    for tag in ("top", "bottom"):
        for index in range(3):
            bone = f"orb_tip_{tag}_{index}"
            clips["draw"].scale(bone, [(0.0, ONE), (1.0, uniform(1.25 + index * 0.05))])
            clips["fire_charged"].scale(bone, [(0.0, uniform(1.3), "linear"), (0.05 + index * 0.04, uniform(0.6),
                                                                                 "linear"),
                                               (0.5, ONE)])


@_register("frostfoam_bow")
def _frostfoam_bow(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Frost grows on the limbs as it is drawn; the frozen bubbles shiver on the release."""
    for tag in ("top", "bottom"):
        for index in range(3):
            bone = f"crystal_{tag}_{index}"
            clips["draw"].scale(bone, [(0.0, uniform(0.85)), (1.0, uniform(1.15))])
            clips["fire_charged"].scale(bone, kick((0.0, 0.05, 0.5), uniform(1.2), settle=uniform(0.95), rest=ONE))
    for index in range(2):
        clips["fire"].scale(f"orb_frozen_{index}", pulse(0.0, 0.05, 0.3, 1.15))


@_register("ember_bubble_bow")
def _ember_bubble_bow(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Embers churn in the limb chambers; the chambers flare as the string comes to full draw."""
    for bone in ("glow_limb_top", "glow_limb_bottom"):
        clips["draw"].scale(bone, [(0.0, ONE), (0.8, ONE), (1.0, (1.08, 1.0, 1.08))])
    for bone in ("liquid_limb_top", "liquid_limb_bottom"):
        if built.model.has(bone):
            _idle(clips).scale(bone, wave(IDLE_LENGTH, 2.0, (0.02, 0.0, 0.02), rest=ONE))


@_register("hydra_splitter")
def _hydra_splitter(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The three heads rear back as it draws and strike forwards on the release; the core beats."""
    for bone, sign in (("head_top", 1.0), ("head_bottom", -1.0), ("head_middle", 0.0)):
        rear = (-14.0 * sign, 0.0, 0.0) if sign else (0.0, 0.0, 0.0)
        strike = (10.0 * sign, 0.0, 0.0) if sign else (0.0, 0.0, 0.0)
        if bone == "head_middle":
            clips["draw"].pos(bone, [(0.0, ZERO), (1.0, (0.0, 0.0, 0.8))])
            clips["fire_charged"].pos(bone, kick((0.0, 0.05, 0.5), (0.0, 0.0, -1.0)))
            continue
        clips["draw"].rot(bone, [(0.0, ZERO), (1.0, rear)])
        clips["fire_charged"].rot(bone, [(0.0, rear, "linear"), (0.06, strike, "linear"), (0.5, ZERO)])
        _idle(clips).rot(bone, wave(IDLE_LENGTH, 3.0, (3.0, 6.0, 0.0), phase=sign))


@_register("abyssal_eclipse_bow")
def _abyssal_eclipse_bow(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The eclipse disc spins faster as it draws and flares on the release."""
    clips["draw"].rot("ring_0", [(0.0, ZERO), (1.0, axis_value(0, 540.0))])
    clips["fire_charged"].scale("ring_0", pulse(0.0, 0.05, 0.5, 1.3))
    clips["fire"].scale("ring_0", pulse(0.0, 0.05, 0.4, 1.12))


@_register("celestial_starbow")
def _celestial_starbow(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The star at the riser turns as it draws and the floating stars gather at the tips; on the release they
    scatter and drift back."""
    clips["draw"].rot("core", [(0.0, ZERO), (1.0, axis_value(0, 180.0))])
    clips["fire_charged"].rot("core", [(0.0, axis_value(0, 180.0), "linear"), (0.65, axis_value(0, 360.0))])
    _idle(clips).rot("core", spin(IDLE_LENGTH, 0.5, 0))


@_register("draconic_annihilator")
def _draconic_annihilator(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The dragon's jaw opens as the string is drawn and roars the arrow out; the special holds it open with
    the core blazing."""
    open_jaw = (20.0, 0.0, 0.0)
    clips["draw"].rot("jaw", [(0.0, ZERO), (0.6, (6.0, 0.0, 0.0)), (1.0, open_jaw)])
    clips["fire_charged"].rot("jaw", [(0.0, open_jaw, "linear"), (0.06, (32.0, 0.0, 0.0), "linear"),
                                      (0.65, ZERO)])
    clips["fire"].rot("jaw", kick((0.0, 0.05, 0.5), (14.0, 0.0, 0.0)))
    clips["special"].rot("jaw", [(0.0, ZERO), (0.3, (34.0, 0.0, 0.0)), (0.9, (30.0, 0.0, 0.0)), (1.2, ZERO)])
    clips["special"].rot("head", [(0.0, ZERO), (0.3, (-8.0, 0.0, 0.0)), (0.9, (-6.0, 0.0, 0.0)), (1.2, ZERO)])
    _idle(clips).rot("jaw", [(0.0, ZERO), (3.5, ZERO), (3.8, (8.0, 0.0, 0.0)), (4.2, ZERO), (IDLE_LENGTH, ZERO)])


@_register("bubble_singularity_bow")
def _bubble_singularity_bow(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The rings close in on the core as it draws, the core swells; the special flings them wide."""
    for index in range(3):
        clips["draw"].scale(f"ring_{index}", [(0.0, ONE), (1.0, uniform(0.8 - index * 0.05))])
        clips["fire_charged"].scale(f"ring_{index}", [(0.0, uniform(0.8), "linear"), (0.06, uniform(1.3),
                                                                                       "linear"),
                                                      (0.65, ONE)])


#: The Divine Tidebreaker's loop at full draw (``draw_hold``, played over the draw and faded in as it nears full):
#: its length and how often the bow shudders in it, seconds.
TIDE_HOLD_LENGTH = 0.5
TIDE_TREMOR_STEP = 0.025


def _tremor(start: float, end: float, step: float, degrees: float, pixels: float, seed: int, *,
            grow: bool) -> tuple[list, list]:
    """Rotation and position keys of a fine, fast shudder from ``start`` to ``end``, at rest at both ends: a new
    lean every ``step`` seconds, alternating in sign so it shakes rather than drifts, up to ``degrees`` and
    ``pixels``, swelling from nothing if ``grow``. Straight stretches between the keys: a shudder has no ease."""
    shaker = random.Random(seed)
    count = max(2, round((end - start) / step))
    rotations = [(0.0, ZERO, "linear")] if start > 0.0 else []
    positions = list(rotations)
    rotations.append((start, ZERO, "linear"))
    positions.append((start, ZERO, "linear"))
    for index in range(1, count):
        time = start + (end - start) * index / count
        strength = index / count if grow else 1.0
        sign = 1.0 if index % 2 else -1.0
        rotations.append((time, (sign * degrees * strength * shaker.uniform(0.5, 1.0),
                                 degrees * 0.5 * strength * shaker.uniform(-1.0, 1.0),
                                 -sign * degrees * 0.6 * strength * shaker.uniform(0.4, 1.0)), "linear"))
        positions.append((time, (pixels * strength * shaker.uniform(-1.0, 1.0),
                                 sign * pixels * strength * shaker.uniform(0.5, 1.0),
                                 pixels * 0.6 * strength * shaker.uniform(-1.0, 1.0)), "linear"))
    rotations.append((end, ZERO, "linear"))
    positions.append((end, ZERO, "linear"))
    return rotations, positions


@_register("divine_tidebreaker")
def _divine_tidebreaker(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """The Ocean Awakens. At rest the Abyssal Core's whirlpool turns slowly, its films breathe and the crests sway;
    as the string comes back the crests rear, the whirlpool spins faster and faster, the rings close in, the string
    lights and the arrow gathers from water (its shaft grows from the nock, its fletching, head and current
    appear in turn), and near full draw the whole bow shudders; held there (``draw_hold``) the whirlpool races and
    the shudder goes on. Loosed, the crests crash forwards and the core is thrown forwards and spins out; on equip
    the crests unfurl round a core spinning up; the inspection shows the core off, spinning and swelling, while the
    films ripple."""
    idle = _idle(clips)
    draw, fire, charged = clips["draw"], clips["fire"], clips["fire_charged"]
    equip, unequip, inspect = clips["equip"], clips["unequip"], clips["inspect"]
    critical, reload = clips["critical"], clips["reload"]
    hold = clips.setdefault("draw_hold", Clip(TIDE_HOLD_LENGTH, True))

    # The whirlpool: slow at rest, faster and faster as it is drawn (its turn grows with the square of the draw),
    # racing at full draw; the three arms make any third of a turn look the same, so every clip ends on one.
    idle.rot("core", spin(IDLE_LENGTH, 1.5, 2))
    draw.rot("core", [(share / 10.0, axis_value(2, 720.0 * (share / 10.0) ** 2)) for share in range(11)])
    hold.rot("core", spin(TIDE_HOLD_LENGTH, 1.0, 2))
    charged.rot("core", [(0.0, ZERO), (0.2, axis_value(2, 190.0)), (0.45, axis_value(2, 320.0)),
                         (0.65, axis_value(2, 360.0))])
    charged.pos("core", kick((0.0, 0.05, 0.6), (0.0, 0.0, -1.1)))
    charged.pos("orb_abyss_shell", kick((0.0, 0.05, 0.6), (0.0, 0.0, -0.6)))
    fire.pos("core", kick((0.0, 0.04, 0.4), (0.0, 0.0, -0.5)))
    equip.rot("core", [(0.0, axis_value(2, -240.0)), (0.7, ZERO)])
    unequip.rot("core", [(0.0, ZERO), (unequip.length, axis_value(2, 240.0))])
    critical.rot("core", [(0.0, ZERO), (0.15, axis_value(2, 200.0)), (0.5, axis_value(2, 360.0))])
    reload.rot("core", [(0.0, ZERO), (reload.length, axis_value(2, 120.0))])
    inspect.rot("core", [(0.0, ZERO), (0.4, ZERO), (1.4, axis_value(2, 540.0)), (2.2, axis_value(2, 960.0)),
                         (2.6, axis_value(2, 1080.0))])
    inspect.scale("orb_core_abyss", [(0.0, ONE), (0.5, ONE), (1.0, uniform(1.3)), (1.5, uniform(1.12)),
                                     (2.0, uniform(1.35)), (2.6, ONE)])
    inspect.scale("orb_abyss_shell", [(0.0, ONE), (0.8, uniform(1.12)), (1.8, uniform(1.08)), (2.6, ONE)])
    draw.scale("orb_abyss_shell", [(0.0, ONE), (0.7, uniform(1.06)), (1.0, uniform(1.14))])
    hold.scale("orb_core_abyss", [(0.0, ONE), (0.06, uniform(1.12)), (0.14, uniform(0.95)), (0.22, uniform(1.15)),
                                  (0.31, uniform(0.97)), (0.4, uniform(1.1)), (TIDE_HOLD_LENGTH, ONE)])
    for ring, closed, turns in (("ring_0", 0.86, 1.0), ("ring_1", 0.8, -1.0)):
        draw.scale(ring, [(0.0, ONE), (1.0, uniform(closed))])
        hold.rot(ring, spin(TIDE_HOLD_LENGTH, turns, 2))

    # The crests: a turn about x of -t rears the top one back towards the archer, of +t the bottom one.
    for index, (tag, rear) in enumerate((("top", -1.0), ("bottom", 1.0))):
        crest, veil = f"wave_{tag}", f"veil_{tag}"
        reared = (rear * 9.0, 0.0, 0.0)
        idle.rot(crest, wave(IDLE_LENGTH, 3.0 if index == 0 else 2.0, (1.6, 0.0, 0.0), phase=index * 1.7))
        idle.scale(veil, wave(IDLE_LENGTH, 2.0 if index == 0 else 3.0, (0.0, 0.06, 0.06), phase=index,
                              rest=ONE))
        draw.rot(crest, [(0.0, ZERO), (0.6, (rear * 3.0, 0.0, 0.0)), (1.0, reared)])
        draw.scale(veil, [(0.0, ONE), (1.0, (1.0, 1.12, 1.12))])
        hold.scale(veil, wave(TIDE_HOLD_LENGTH, TIDE_HOLD_LENGTH / 4.0, (0.0, 0.05, 0.05), phase=index, rest=ONE))
        charged.rot(crest, [(0.0, reared, "linear"), (0.06, (-rear * 16.0, 0.0, 0.0), "linear"),
                            (0.22, (rear * 4.0, 0.0, 0.0)), (0.4, (-rear * 1.5, 0.0, 0.0)), (0.65, ZERO)])
        charged.scale(veil, [(0.0, (1.0, 1.12, 1.12), "linear"), (0.05, (1.0, 1.4, 1.4), "linear"),
                             (0.2, (1.0, 0.85, 0.85)), (0.4, (1.0, 1.06, 1.06)), (0.65, ONE)])
        fire.rot(crest, kick((0.0, 0.05, 0.45), (-rear * 7.0, 0.0, 0.0)))
        equip.rot(crest, [(0.0, (rear * 30.0, 0.0, 0.0)), (0.42, (-rear * 6.0, 0.0, 0.0)),
                          (0.58, (rear * 2.0, 0.0, 0.0)), (0.7, ZERO)])
        equip.scale(veil, [(0.0, (1.0, 0.35, 0.35)), (0.5, (1.0, 1.08, 1.08)), (0.7, ONE)])
        unequip.rot(crest, [(0.0, ZERO), (unequip.length, (rear * 28.0, 0.0, 0.0))])
        unequip.scale(veil, [(0.0, ONE), (unequip.length, (1.0, 0.4, 0.4))])
        inspect.rot(crest, [(0.0, ZERO), (0.5, ZERO), (0.9, (rear * 5.0, 0.0, 0.0)), (1.1, (-rear * 8.0, 0.0, 0.0)),
                            (1.4, (rear * 2.0, 0.0, 0.0)), (1.8, ZERO), (2.6, ZERO)])
        inspect.scale(veil, wave(inspect.length, inspect.length / 4.0, (0.0, 0.12, 0.12), phase=index, rest=ONE))
        critical.scale(veil, [(0.0, ONE), (0.06, (1.0, 1.3, 1.3)), (0.45, ONE)])
    # The crystals of foam on the crests and tips breathe (not the crests' clear linings, their layer bones).
    grown = re.compile(r"^crystal_(wave_(top|bottom)_\d+|tip_\w+)$")
    for index, name in enumerate(sorted(n for n in _names(built) if grown.match(n))):
        idle.scale(name, wave(IDLE_LENGTH, 3.0, (0.05, 0.05, 0.05), phase=index * 1.3, rest=ONE))

    # The arrow gathers from water: the shaft grows forwards from the nock, then the fletching, the head (with a
    # swell as it forms) and last the current winding out round the shaft.
    hidden = uniform(0.0)
    draw.scale("arrow_shaft", [(0.0, (1.0, 1.0, 0.0)), (0.08, (1.0, 1.0, 0.0)), (0.42, ONE), (1.0, ONE)])
    draw.scale("arrow_fletch", [(0.0, hidden), (0.2, hidden), (0.36, uniform(1.15)), (0.45, ONE), (1.0, ONE)])
    draw.scale("arrow_head", [(0.0, hidden), (0.4, hidden), (0.6, uniform(1.3)), (0.72, ONE), (1.0, ONE)])
    draw.scale("arrow_spiral", [(0.0, (0.0, 0.0, 1.0)), (0.62, (0.0, 0.0, 1.0)), (0.9, ONE), (1.0, ONE)])
    draw.rot("arrow_spiral", [(0.0, ZERO), (1.0, axis_value(2, 360.0))])
    hold.rot("arrow_spiral", spin(TIDE_HOLD_LENGTH, 1.0, 2))

    # The string: a thread of light that is all but gone at rest and blazes at full draw.
    for part in ("glow_string_top", "glow_string_bottom"):
        draw.scale(part, [(0.0, (0.12, 1.0, 0.12)), (0.35, (0.45, 1.0, 0.45)), (0.8, (1.1, 1.0, 1.1)),
                          (1.0, (1.6, 1.0, 1.6))])
        hold.scale(part, wave(TIDE_HOLD_LENGTH, TIDE_HOLD_LENGTH / 4.0, (0.12, 0.0, 0.12), rest=ONE))
        charged.scale(part, [(0.0, (1.7, 1.0, 1.7), "linear"), (0.12, ONE), (charged.length, ONE)])

    # The whole bow shudders under the strain: swelling over the last fifth of the draw, then on while it is held.
    rotations, positions = _tremor(0.78, 1.0, 0.022, 0.7, 0.07, 11, grow=True)
    draw.rot("weapon", rotations)
    draw.pos("weapon", positions)
    rotations, positions = _tremor(0.0, TIDE_HOLD_LENGTH, TIDE_TREMOR_STEP, 0.8, 0.08, 23, grow=False)
    hold.rot("weapon", rotations)
    hold.pos("weapon", positions)

    _tide_stages(clips)
    _tide_equip(clips)
    _leviathan_special(clips)


def _appear(start: float, full: float, *, overshoot: float = 1.2, end: float = 1.0) -> list:
    """Scale keys of a part hidden until ``start`` of the draw, swelling in past its size and settled by ``full``."""
    hidden = uniform(0.0)
    middle = start + (full - start) * 0.6
    return [(0.0, hidden), (start, hidden), (middle, uniform(overshoot)), (full, ONE), (end, ONE)]


def _tide_stages(clips: dict[str, Clip]) -> None:
    """The draw's five stages (``bows.TIDE_STAGES``), each bringing out its part as the real hold time reaches it
    (``draw`` is scrubbed by the draw, which follows the hold): drops round the core gather into it (Condensation),
    bubbles bead on the string (Bubble Formation), threads of light run along it (Tidal Compression), rings of light
    close round the core (Abyssal Pressure), and at the last (Divine Awakening) the arcs open extra blades of water
    and the string fills with a membrane; held at full draw they pulse with the shudder."""
    draw, hold = clips["draw"], clips["draw_hold"]
    hidden = uniform(0.0)
    # Condensation: the drops appear round the core and are drawn into it (the whole ring shrinks onto it).
    draw.scale("stage_drops", [(0.0, hidden), (0.02, hidden), (0.08, uniform(1.1)), (0.14, ONE),
                               (0.32, uniform(0.35)), (0.4, hidden), (1.0, hidden)])
    draw.rot("stage_drops", [(0.0, ZERO), (0.4, axis_value(0, 240.0))])
    for tag in ("top", "bottom"):
        draw.scale(f"stage_bubbles_{tag}", _appear(0.2, 0.3))
        # The threads run out along the string from its tip.
        draw.scale(f"stage_threads_{tag}", [(0.0, hidden), (0.4, hidden), (0.47, (1.0, 1.15, 1.0)), (0.55, ONE),
                                             (1.0, ONE)])
        draw.scale(f"stage_segments_{tag}", _appear(0.8, 0.94, overshoot=1.15))
        draw.scale(f"stage_membrane_{tag}", [(0.0, hidden), (0.85, hidden), (0.95, (1.2, 1.0, 1.0)), (1.0, ONE)])
        hold.scale(f"stage_segments_{tag}", wave(TIDE_HOLD_LENGTH, TIDE_HOLD_LENGTH / 2.0, (0.08, 0.08, 0.08),
                                                 rest=ONE))
        hold.scale(f"stage_membrane_{tag}", wave(TIDE_HOLD_LENGTH, TIDE_HOLD_LENGTH / 4.0, (0.25, 0.0, 0.0),
                                                 phase=1.0, rest=ONE))
        hold.scale(f"stage_bubbles_{tag}", wave(TIDE_HOLD_LENGTH, TIDE_HOLD_LENGTH / 2.0, (0.12, 0.12, 0.12),
                                                phase=2.0, rest=ONE))
    draw.scale("stage_rings", _appear(0.6, 0.7, overshoot=1.25))
    draw.rot("stage_rings", [(0.0, ZERO), (0.6, ZERO), (1.0, axis_value(0, 300.0))])
    hold.rot("stage_rings", spin(TIDE_HOLD_LENGTH, 1.0, 0))
    hold.scale("stage_rings", wave(TIDE_HOLD_LENGTH, TIDE_HOLD_LENGTH / 2.0, (0.1, 0.1, 0.1), rest=ONE))


def _tide_equip(clips: dict[str, Clip]) -> None:
    """The bow appears in a splash: it swells out of nothing into shape, the core's shell bursts open and settles,
    and the string forms from drops at its tips (its water grows down from them and its light kindles)."""
    equip = clips["equip"]
    length = equip.length
    equip.scale("weapon", [(0.0, uniform(0.7)), (length * 0.45, uniform(1.06)), (length * 0.7, uniform(0.98)),
                           (length, ONE)])
    equip.scale("orb_abyss_shell", [(0.0, uniform(0.4)), (length * 0.5, uniform(1.2)), (length, ONE)])
    for tag in ("top", "bottom"):
        # One rise from the drops to the full string (a held start would make the spline dip below it).
        equip.scale(f"liquid_string_{tag}", [(0.0, (1.0, 0.35, 1.0)), (length * 0.8, (1.0, 1.05, 1.0)),
                                             (length, ONE)])
        equip.scale(f"glow_string_{tag}", [(0.0, uniform(0.0)), (length * 0.6, uniform(0.0)),
                                           (length * 0.85, (1.8, 1.0, 1.8)), (length, ONE)])


def _leviathan_special(clips: dict[str, Clip]) -> None:
    """Leviathan Tide: drawn and held at the full (the bow's special clip), the core opens (its shell swells, the
    whirlpool races), petals of water unfold round it and two jaws of water form in front of it and gape; loosed,
    they lunge forwards with the shot and the structure falls back into the core."""
    special = clips["special"]
    length = special.length
    loose = length * 0.72
    hidden = uniform(0.0)
    special.scale("unfold_petals", [(0.0, hidden), (0.15, hidden), (0.35, uniform(1.15)), (0.45, ONE),
                                    (loose, ONE), (loose + 0.06, uniform(1.25)), (length, hidden)])
    special.rot("unfold_petals", [(0.0, ZERO), (length, axis_value(0, -540.0))])
    for tag, sign in (("top", 1.0), ("bottom", -1.0)):
        jaw = f"unfold_jaw_{tag}"
        special.scale(jaw, [(0.0, hidden), (0.2, hidden), (0.42, uniform(1.1)), (0.5, ONE), (loose, ONE),
                            (length, hidden)])
        # A turn about x of -t lifts the top jaw's tip (+y); the bottom one opens the other way.
        gape = (-24.0 * sign, 0.0, 0.0)
        special.rot(jaw, [(0.0, ZERO), (0.45, ZERO), (0.6, gape), (loose - 0.05, (-30.0 * sign, 0.0, 0.0)),
                          (loose, ZERO, "linear"), (length, ZERO)])
        special.pos(jaw, [(0.0, ZERO), (loose, ZERO, "linear"), (loose + 0.05, (0.0, 0.0, -2.2), "linear"),
                          (length, ZERO)])
    special.scale("orb_abyss_shell", [(0.0, ONE), (0.35, uniform(1.4)), (loose, uniform(1.45)),
                                      (loose + 0.05, uniform(1.6), "linear"), (length, ONE)])
    special.rot("core", [(0.0, ZERO), (loose, axis_value(2, 1080.0)), (length, axis_value(2, 1440.0))])
