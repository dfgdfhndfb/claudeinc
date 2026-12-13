"""The weapons' animations (``animations/ranger/<id>.animation.json``, named ``animation.ranger.<id>.<name>``).

Every weapon has ``idle``, ``equip``, ``unequip``, ``fire``, ``reload``, ``inspect`` and ``critical``; by its
mechanics also ``draw`` (bows), ``charge`` and ``fire_charged`` (charged shots), ``cock`` (crossbows),
``reload_empty``, ``empty``, ``jam``, ``mode_switch`` and ``special`` (see ``docs/ranger/DESIGN.md`` section 6).
They move only mechanisms and ``grip_l``; where the weapon sits in the hand, its recoil and aim are the code's.

Three passes build them:

1. the category's mechanics (``mechanics_*``): strings and limbs, slides, bolts, magazines, cylinders, cranks,
   worked out from the rig the model's frame recorded, so they fit each weapon's proportions;
2. decoration (:func:`decorate`): rings turning, fragments floating, orbs and cores pulsing, eyes blinking,
   tentacles swaying, charge lights filling, in every clip where it makes sense;
3. the weapon's signature (``signatures.py``): what only it does (the revolver's cylinder, the double-barrel's
   break, the sniper's bolt going round, the living weapons' jaws and tentacles...).

Bow ``draw`` is one second long and is scrolled by the draw (0..1): at 0 the string is at rest and the arrow hidden
(scale 0), so the code keeps it bound to the draw for as long as a bow is held. ``fire`` and ``fire_charged`` of
bows start from the drawn pose (part drawn and full) the moment the draw drops to 0.
"""

from __future__ import annotations

import math
import re

from .clips import IDLE_LENGTH, ONE, ZERO, Clip, axis_value, kick, pulse, spin, uniform, wave
from .kit import Built
from .parts import Rig
from .roster import Weapon

RING = re.compile(r"^ring_\d+$")
FLOAT = re.compile(r"^float_\d+$")
EYE = re.compile(r"^eye_\d+$")
TENTACLE = re.compile(r"^tentacle_(\d+)_(\d+)$")
CHARGE = re.compile(r"^charge_(\d+)$")
MODE_LIGHT = re.compile(r"^mode_light_(\d+)$")


# ---------------------------------------------------------------------------------------------------------------
# Bows
# ---------------------------------------------------------------------------------------------------------------

def _wrap(angle: float) -> float:
    """An angle in radians brought into (-pi, pi]."""
    while angle <= -math.pi:
        angle += math.tau
    while angle > math.pi:
        angle -= math.tau
    return angle


def bow_pose(rig: Rig, bend: float, pull: float, *, suffix: str = "") -> dict[str, dict[str, tuple]]:
    """The pose of a bow's limbs and string: limbs bent ``bend`` degrees towards the archer (negative folds them
    forwards) and the nock pulled ``pull`` pixels back. Each string segment hangs from its limb's tip (it is the
    limb's child), so it is turned and stretched to reach the nock exactly.

    Bedrock turns about x carry +y towards -z; the standard turn in the y-z plane (from +y towards +z) by ``t``
    is a bone rotation of ``-t``.
    """
    base_y, base_z = rig["limb_base"]
    tip_y, tip_z = rig["tip"]
    nock_y = rig.number("nock_y")
    pose: dict[str, dict[str, tuple]] = {f"string{suffix}": {"position": (0.0, 0.0, pull)}}
    for name, sign in (("top", 1.0), ("bottom", -1.0)):
        standard = math.radians(sign * bend)
        rel_y, rel_z = sign * (tip_y - base_y), tip_z - base_z
        moved_y = sign * base_y + rel_y * math.cos(standard) - rel_z * math.sin(standard)
        moved_z = base_z + rel_y * math.sin(standard) + rel_z * math.cos(standard)
        rest = (nock_y - sign * tip_y, 0.0)
        now = (nock_y - moved_y, tip_z + pull - moved_z)
        total = _wrap(math.atan2(now[1], now[0]) - math.atan2(rest[1], rest[0]))
        stretch = math.hypot(*now) / math.hypot(*rest)
        pose[f"limb_{name}{suffix}"] = {"rotation": (-math.degrees(standard), 0.0, 0.0)}
        pose[f"string_{name}{suffix}"] = {"rotation": (-math.degrees(total - standard), 0.0, 0.0),
                                          "scale": (1.0, stretch, 1.0)}
    return pose


def _apply_poses(clip: Clip, timeline: list[tuple[float, dict[str, dict[str, tuple]], str]]) -> None:
    """Writes a timeline of whole poses (time, pose, lerp mode) as keys, bone by bone and channel by channel."""
    channels: dict[tuple[str, str], list] = {}
    for time, pose, mode in timeline:
        for bone, values in pose.items():
            for channel, value in values.items():
                channels.setdefault((bone, channel), []).append((time, value, mode))
    for (bone, channel), keys in channels.items():
        clip.set(bone, channel, keys)


def _bow_suffixes(rig: Rig) -> list[str]:
    return [""] + [f"_{index}" for index in range(1, int(rig.number("bows", 1)))]


def mechanics_bow(weapon: Weapon, built: Built) -> dict[str, Clip]:
    """A bow: the draw bends the limbs and pulls the string (the drawing hand ``grip_l`` and the arrow ride the
    nock), the release snaps it forward past rest and lets it ring out; the limbs fold away on unequip and spring
    open on equip; a reload nocks a new arrow; the inspection plucks the string."""
    rig = built.rig
    draw = rig.number("draw")
    bend = rig.number("bend")
    names = _names(built)
    clips: dict[str, Clip] = {}
    suffixes = _bow_suffixes(rig)

    def poses(points: list[tuple[float, float, float, str]]) -> list:
        timeline = []
        for time, bend_now, pull, mode in points:
            merged: dict[str, dict[str, tuple]] = {}
            for suffix in suffixes:
                merged.update(bow_pose(rig, bend_now, pull, suffix=suffix))
            timeline.append((time, merged, mode))
        return timeline

    clip = Clip(1.0)
    samples = [index / 10.0 for index in range(11)]
    # The limbs give little at first and more as the string comes back (a bow stacks towards full draw).
    _apply_poses(clip, poses([(p, bend * p ** 1.25, draw * p, "catmullrom") for p in samples]))
    clip.scale("arrow", [(0.0, uniform(0.0), "linear"), (0.06, uniform(0.0), "linear"), (0.14, ONE), (1.0, ONE)])
    clip.pos("arrow", [(0.0, (0.0, 0.0, 1.2)), (0.14, ZERO), (1.0, ZERO)])
    for part in ("string_top", "string_bottom"):
        glow = f"glow_{part}"
        if glow in names and rig.get("string_glow"):
            clip.scale(glow, [(0.0, (0.2, 1.0, 0.2)), (0.5, (0.7, 1.0, 0.7)), (0.95, (1.25, 1.0, 1.25)),
                              (1.0, (1.3, 1.0, 1.3))])
    clips["draw"] = clip

    def release(length: float, start: float, strength: float) -> Clip:
        out = Clip(length)
        shot = [(0.0, bend * start ** 1.25, draw * start, "linear"),
                (0.05, -bend * 0.22 * strength, -0.9 * strength, "linear"),
                (0.12, bend * 0.12 * strength, 0.45 * strength, "catmullrom"),
                (0.2, -bend * 0.06 * strength, -0.22 * strength, "catmullrom"),
                (0.3, bend * 0.025 * strength, 0.08 * strength, "catmullrom"),
                (length, 0.0, 0.0, "catmullrom")]
        _apply_poses(out, poses(shot))
        out.scale("arrow", [(0.0, uniform(0.0), "linear"), (length, uniform(0.0), "linear")])
        return out

    clips["fire"] = release(0.5, 0.65, 0.75)
    clips["fire_charged"] = release(0.65, 1.0, 1.25)

    reload = Clip(0.8)
    _apply_poses(reload, poses([(0.0, 0.0, 0.0, "catmullrom"), (0.45, 0.0, 0.0, "catmullrom"),
                                (0.6, bend * 0.08, draw * 0.12, "catmullrom"), (0.8, 0.0, 0.0, "catmullrom")]))
    reload.pos("arrow", [(0.0, (0.0, 2.5, 6.0)), (0.18, (0.0, 2.5, 6.0)), (0.42, (0.0, 0.2, 0.8)),
                         (0.55, ZERO), (0.8, ZERO)])
    reload.pos("grip_l", [(0.0, ZERO), (0.15, (1.5, 4.0, 5.0)), (0.3, (1.0, 3.0, 4.0)), (0.5, (0.0, 0.3, 0.6)),
                          (0.8, ZERO)])
    # The new arrow stays hidden at the end: the draw shows it when the string comes back.
    reload.scale("arrow", [(0.0, uniform(0.0), "linear"), (0.18, uniform(0.0), "linear"), (0.3, ONE), (0.7, ONE),
                           (0.8, uniform(0.0))])
    clips["reload"] = reload

    equip = Clip(0.7)
    _apply_poses(equip, poses([(0.0, -38.0, 0.0, "catmullrom"), (0.3, -10.0, 0.0, "catmullrom"),
                               (0.42, bend * 0.25, 0.4, "catmullrom"), (0.55, -bend * 0.08, -0.15, "catmullrom"),
                               (0.7, 0.0, 0.0, "catmullrom")]))
    clips["equip"] = equip
    unequip = Clip(0.45)
    _apply_poses(unequip, poses([(0.0, 0.0, 0.0, "catmullrom"), (0.12, bend * 0.15, 0.2, "catmullrom"),
                                 (0.45, -38.0, 0.0, "catmullrom")]))
    clips["unequip"] = unequip

    inspect = Clip(2.6)
    _apply_poses(inspect, poses([(0.0, 0.0, 0.0, "catmullrom"), (0.5, 0.0, 0.0, "catmullrom"),
                                 (0.9, bend * 0.45, draw * 0.45, "catmullrom"),
                                 (1.05, bend * 0.45, draw * 0.45, "linear"),
                                 (1.1, -bend * 0.15, -0.6, "linear"), (1.2, bend * 0.08, 0.3, "catmullrom"),
                                 (1.32, -bend * 0.04, -0.12, "catmullrom"), (1.5, 0.0, 0.0, "catmullrom"),
                                 (2.6, 0.0, 0.0, "catmullrom")]))
    inspect.pos("grip_l", [(0.0, ZERO), (0.5, ZERO), (0.9, ZERO), (1.05, ZERO), (1.25, (1.2, -1.0, 1.0)),
                           (1.8, (0.6, -0.4, 0.4)), (2.6, ZERO)])
    clips["inspect"] = inspect

    critical = Clip(0.5)
    _apply_poses(critical, poses([(0.0, 0.0, 0.0, "linear"), (0.06, -bend * 0.18, -0.6, "linear"),
                                  (0.16, bend * 0.1, 0.3, "catmullrom"), (0.5, 0.0, 0.0, "catmullrom")]))
    clips["critical"] = critical

    if weapon.switches_modes:
        switch = Clip(0.45)
        _apply_poses(switch, poses([(0.0, 0.0, 0.0, "catmullrom"), (0.12, bend * 0.15, draw * 0.12, "linear"),
                                    (0.16, -bend * 0.06, -0.25, "linear"), (0.26, bend * 0.03, 0.1, "catmullrom"),
                                    (0.45, 0.0, 0.0, "catmullrom")]))
        clips["mode_switch"] = switch
    if weapon.special:
        # The special is drawn and held at the full, shaking with power, then loosed.
        special = Clip(1.2)
        held = [(0.0, 0.0, 0.0, "catmullrom"), (0.3, bend, draw, "catmullrom"), (0.5, bend * 1.05, draw * 1.02,
                                                                                  "catmullrom"),
                (0.7, bend, draw, "catmullrom"), (0.85, bend * 1.05, draw * 1.02, "linear"),
                (0.9, -bend * 0.22, -0.9, "linear"), (1.0, bend * 0.1, 0.4, "catmullrom"),
                (1.2, 0.0, 0.0, "catmullrom")]
        _apply_poses(special, poses(held))
        special.scale("arrow", [(0.0, uniform(0.0), "linear"), (0.06, uniform(0.0), "linear"), (0.2, ONE),
                                (0.86, ONE, "linear"), (0.88, uniform(0.0), "linear"), (1.2, uniform(0.0))])
        clips["special"] = special
    return clips


# ---------------------------------------------------------------------------------------------------------------
# Crossbows
# ---------------------------------------------------------------------------------------------------------------

#: How far a crossbow's prod relaxes forwards when the string is loosed, degrees.
PROD_RELAX = 9.0


def _ang(x: float, z: float) -> float:
    """The angle of an x-z vector that a Bedrock turn of +t about y lowers by t."""
    return math.atan2(-z, x)


def crossbow_pose(rig: Rig, index: int, relax: float, pull: float) -> dict[str, dict[str, tuple]]:
    """The pose of crossbow bank ``index``: its prod arms relaxed ``relax`` degrees forwards (negative bends
    them back past spanned) and its nock moved ``pull`` pixels along z from the latch (negative is forwards).
    Each string half hangs from its arm's tip, laid along its own x, so it is turned and stretched along x to
    reach the nock exactly."""
    suffix = "" if index == 0 else f"_{index}"
    dy, dx = rig["bank_offsets"][index]
    prod_z, span, sweep, latch_z = (rig.number("prod_z"), rig.number("half_span"), rig.number("sweep"),
                                    rig.number("latch_z"))
    pose: dict[str, dict[str, tuple]] = {f"string{suffix}": {"position": (0.0, 0.0, pull)}}
    for side, sign in (("l", 1.0), ("r", -1.0)):
        pivot = (dx + sign * 0.6, prod_z)
        tip = (dx + sign * span, prod_z + sweep)
        turn = math.radians(sign * relax)
        radius = math.hypot(tip[0] - pivot[0], tip[1] - pivot[1])
        angle = _ang(tip[0] - pivot[0], tip[1] - pivot[1]) - turn
        moved = (pivot[0] + radius * math.cos(angle), pivot[1] - radius * math.sin(angle))
        rest = (dx - tip[0], latch_z - tip[1])
        now = (dx - moved[0], latch_z + pull - moved[1])
        string_turn = _wrap(_ang(*rest) - _ang(*now) - turn)
        pose[f"limb_{side}{suffix}"] = {"rotation": (0.0, math.degrees(turn), 0.0)}
        pose[f"string_{side}{suffix}"] = {"rotation": (0.0, math.degrees(string_turn), 0.0),
                                          "scale": (math.hypot(*now) / math.hypot(*rest), 1.0, 1.0)}
    return pose


def released_pull(rig: Rig) -> float:
    """Where the nock sits (from the latch, pixels along z) once the string is loosed: straight between the
    relaxed tips."""
    pivot = 0.6
    span, sweep = rig.number("half_span"), rig.number("sweep")
    turn = math.radians(PROD_RELAX)
    radius = math.hypot(span - pivot, sweep)
    angle = _ang(span - pivot, sweep) - turn
    tip_z = rig.number("prod_z") - radius * math.sin(angle)
    return tip_z - rig.number("latch_z")


def mechanics_crossbow(weapon: Weapon, built: Built) -> dict[str, Clip]:
    """A crossbow, spanned and loaded at rest. ``fire`` looses the string (it snaps forwards, the prod flexes and
    rings, the bolt is gone) and holds that pose; ``cock`` spans it again (the crank or lever works, the string is
    drawn back to the latch, the feeder lays a bolt in the groove); ``reload`` is the whole cycle by hand: the
    cover opens, a bolt is laid in, the string is drawn, the cover closes. The prod folds away on unequip."""
    rig = built.rig
    names = set(_names(built))
    banks = int(rig.number("banks", 1))
    loosed = released_pull(rig)
    clips: dict[str, Clip] = {}

    def timeline(points: list[tuple[float, float, float, str]], only: int | None = None) -> list:
        result = []
        for time, relax, pull, mode in points:
            merged: dict[str, dict[str, tuple]] = {}
            for index in range(banks):
                if only is not None and index != only:
                    continue
                merged.update(crossbow_pose(rig, index, relax, pull))
            result.append((time, merged, mode))
        return result

    def arrows(clip: Clip, keys: list, only: int | None = None) -> None:
        for index in range(banks):
            if only is None or index == only:
                clip.scale("arrow" if index == 0 else f"arrow_{index}", keys)

    def snap(length: float, strength: float) -> list:
        return [(0.0, 0.0, 0.0, "linear"), (0.04, PROD_RELAX * (1.0 + 0.35 * strength), loosed - 0.6 * strength,
                                            "linear"),
                (0.1, PROD_RELAX * 0.8, loosed + 0.25 * strength, "catmullrom"),
                (0.18, PROD_RELAX * 1.1, loosed - 0.1, "catmullrom"), (length, PROD_RELAX, loosed, "catmullrom")]

    def trigger(clip: Clip, at: float = 0.0) -> None:
        if "trigger" in names:
            clip.rot("trigger", [(0.0, ZERO), (at, ZERO, "linear"), (at + 0.04, (-20.0, 0.0, 0.0), "linear"),
                                 (at + 0.25, (-8.0, 0.0, 0.0)), (min(clip.length, at + 0.45), ZERO), (clip.length, ZERO)])
        if "latch" in names:
            clip.rot("latch", [(0.0, ZERO), (at, ZERO, "linear"), (at + 0.03, (-25.0, 0.0, 0.0), "linear"),
                               (clip.length, (-25.0, 0.0, 0.0))])

    fire = Clip(0.45, "hold_on_last_frame")
    _apply_poses(fire, timeline(snap(0.45, 1.0)))
    arrows(fire, [(0.0, uniform(0.0), "linear"), (0.45, uniform(0.0), "linear")])
    trigger(fire)
    clips["fire"] = fire
    if weapon.charged:
        charge = Clip(1.0)
        _apply_poses(charge, timeline([(0.0, 0.0, 0.0, "catmullrom"), (1.0, -6.0, 1.2, "catmullrom")]))
        if "crank" in names:
            charge.rot("crank", [(0.0, ZERO), (1.0, axis_value(0, -540.0))])
        clips["charge"] = charge
        fire_charged = Clip(0.6, "hold_on_last_frame")
        _apply_poses(fire_charged, timeline([(0.0, -6.0, 1.2, "linear")] + snap(0.6, 1.6)[1:]))
        arrows(fire_charged, [(0.0, uniform(0.0), "linear"), (0.6, uniform(0.0), "linear")])
        trigger(fire_charged)
        clips["fire_charged"] = fire_charged

    quick = bool(rig.get("repeater"))
    cock = Clip(0.4 if quick else 0.95)
    length = cock.length
    _apply_poses(cock, timeline([(0.0, PROD_RELAX, loosed, "catmullrom"), (length * 0.15, PROD_RELAX, loosed,
                                                                           "catmullrom"),
                                 (length * 0.7, -1.5, 0.3, "linear"), (length * 0.76, 0.0, 0.0, "catmullrom"),
                                 (length, 0.0, 0.0, "catmullrom")]))
    arrows(cock, [(0.0, uniform(0.0), "linear"), (length * 0.7, uniform(0.0), "linear"), (length * 0.85, ONE),
                  (length, ONE)])
    for index in range(banks):
        bone = "arrow" if index == 0 else f"arrow_{index}"
        cock.pos(bone, [(0.0, (0.0, 1.2, 1.0)), (length * 0.7, (0.0, 1.2, 1.0)), (length * 0.9, ZERO),
                        (length, ZERO)])
    if "crank" in names:
        turns = -360.0 if quick else -720.0
        cock.rot("crank", [(0.0, ZERO), (length * 0.12, ZERO, "linear"), (length * 0.72, axis_value(0, turns),
                                                                          "linear"),
                           (length, axis_value(0, turns))])
    if "feeder" in names:
        cock.pos("feeder", [(0.0, ZERO), (length * 0.55, ZERO), (length * 0.75, (0.0, -0.6, 0.0), "linear"),
                            (length * 0.9, ZERO), (length, ZERO)])
    if "latch" in names:
        cock.rot("latch", [(0.0, (-25.0, 0.0, 0.0)), (length * 0.68, (-25.0, 0.0, 0.0), "linear"),
                           (length * 0.74, ZERO, "linear"), (length, ZERO)])
    clips["cock"] = cock

    reload = Clip(1.6 if quick else 2.2)
    length = reload.length
    if "magazine" in names:
        _magazine_swap(reload, built, 0.1, length * 0.6)
        _apply_poses(reload, timeline([(0.0, PROD_RELAX, loosed, "catmullrom"), (length * 0.65, PROD_RELAX, loosed,
                                                                                 "catmullrom"),
                                       (length * 0.88, -1.0, 0.2, "linear"), (length * 0.92, 0.0, 0.0, "catmullrom"),
                                       (length, 0.0, 0.0, "catmullrom")]))
        arrows(reload, [(0.0, uniform(0.0), "linear"), (length * 0.88, uniform(0.0), "linear"),
                        (length * 0.95, ONE), (length, ONE)])
        if "crank" in names:
            reload.rot("crank", [(0.0, ZERO), (length * 0.66, ZERO, "linear"), (length * 0.88, axis_value(0, -360.0),
                                                                                "linear"),
                                 (length, axis_value(0, -360.0))])
    else:
        # Open, lay the bolt in, draw, close.
        _apply_poses(reload, timeline([(0.0, PROD_RELAX, loosed, "catmullrom"), (length * 0.5, PROD_RELAX, loosed,
                                                                                 "catmullrom"),
                                       (length * 0.78, -1.5, 0.3, "linear"), (length * 0.82, 0.0, 0.0,
                                                                               "catmullrom"),
                                       (length, 0.0, 0.0, "catmullrom")]))
        arrows(reload, [(0.0, uniform(0.0), "linear"), (length * 0.22, uniform(0.0), "linear"),
                        (length * 0.3, ONE), (length, ONE)])
        for index in range(banks):
            bone = "arrow" if index == 0 else f"arrow_{index}"
            reload.pos(bone, [(0.0, (0.0, 3.0, 2.0)), (length * 0.22, (0.0, 3.0, 2.0)),
                              (length * 0.38, (0.0, 0.6, loosed * 0.2)), (length * 0.45, (0.0, 0.0, loosed)),
                              (length * 0.5, (0.0, 0.0, loosed)), (length * 0.78, (0.0, 0.0, 0.3), "linear"),
                              (length * 0.82, ZERO), (length, ZERO)])
        if "crank" in names:
            reload.rot("crank", [(0.0, ZERO), (length * 0.5, ZERO, "linear"), (length * 0.78, axis_value(0, -900.0),
                                                                               "linear"),
                                 (length, axis_value(0, -900.0))])
        hand = _pivot(built, "grip_l")
        nock = _pivot(built, "string")
        reach = tuple(n - h for n, h in zip(nock, hand))
        reload.pos("grip_l", [(0.0, ZERO), (length * 0.12, (0.0, 3.0, 2.0)), (length * 0.3, (reach[0], reach[1] + 1.0,
                                                                                              reach[2] + loosed)),
                              (length * 0.45, (reach[0], reach[1] + 0.5, reach[2] + loosed * 0.5)),
                              (length * 0.6, ZERO), (length, ZERO)])
    if "cover" in names:
        reload.rot("cover", [(0.0, ZERO), (length * 0.08, ZERO, "linear"), (length * 0.2, (-70.0, 0.0, 0.0)),
                             (length * 0.84, (-70.0, 0.0, 0.0), "linear"), (length * 0.9, (3.0, 0.0, 0.0), "linear"),
                             (length * 0.95, ZERO), (length, ZERO)])
    if "latch" in names:
        reload.rot("latch", [(0.0, (-25.0, 0.0, 0.0)), (length * 0.8, (-25.0, 0.0, 0.0), "linear"),
                             (length * 0.84, ZERO, "linear"), (length, ZERO)])
    clips["reload"] = reload

    empty = Clip(0.3)
    if "trigger" in names:
        empty.rot("trigger", [(0.0, ZERO, "linear"), (0.05, (-20.0, 0.0, 0.0), "linear"), (0.3, ZERO)])
    _apply_poses(empty, timeline([(0.0, PROD_RELAX, loosed, "linear"), (0.05, PROD_RELAX * 1.15, loosed - 0.2,
                                                                         "linear"),
                                  (0.3, PROD_RELAX, loosed, "catmullrom")]))
    arrows(empty, [(0.0, uniform(0.0), "linear"), (0.3, uniform(0.0), "linear")])
    clips["empty"] = empty

    equip = Clip(0.7)
    _apply_poses(equip, timeline([(0.0, 55.0, loosed, "catmullrom"), (0.3, 20.0, loosed * 0.6, "catmullrom"),
                                  (0.45, -2.0, 0.2, "catmullrom"), (0.55, 0.8, -0.1, "catmullrom"),
                                  (0.7, 0.0, 0.0, "catmullrom")]))
    clips["equip"] = equip
    unequip = Clip(0.45)
    _apply_poses(unequip, timeline([(0.0, 0.0, 0.0, "catmullrom"), (0.45, 55.0, loosed, "catmullrom")]))
    clips["unequip"] = unequip

    inspect = Clip(2.8)
    _apply_poses(inspect, timeline([(0.0, 0.0, 0.0, "catmullrom"), (0.6, 0.0, 0.0, "catmullrom"),
                                    (0.9, -2.5, 0.8, "catmullrom"), (1.5, -2.5, 0.8, "linear"),
                                    (1.56, 1.5, -0.3, "linear"), (1.66, -0.8, 0.15, "catmullrom"),
                                    (1.8, 0.0, 0.0, "catmullrom"), (2.8, 0.0, 0.0, "catmullrom")]))
    if "cover" in names:
        inspect.rot("cover", [(0.0, ZERO), (1.9, ZERO), (2.1, (-35.0, 0.0, 0.0)), (2.5, (-35.0, 0.0, 0.0)),
                              (2.65, ZERO, "linear"), (2.8, ZERO)])
    if "crank" in names:
        inspect.rot("crank", [(0.0, ZERO), (0.6, ZERO), (0.9, axis_value(0, -180.0)), (2.8, axis_value(0, -180.0))])
    clips["inspect"] = inspect

    critical = Clip(0.5, "hold_on_last_frame")
    _apply_poses(critical, timeline(snap(0.5, 1.5)))
    arrows(critical, [(0.0, uniform(0.0), "linear"), (0.5, uniform(0.0), "linear")])
    trigger(critical)
    clips["critical"] = critical

    if weapon.switches_modes:
        switch = Clip(0.45)
        if "selector" in names:
            switch.rot("selector", [(0.0, ZERO, "linear"), (0.08, (40.0, 0.0, 0.0), "linear"),
                                    (0.18, (32.0, 0.0, 0.0)), (0.3, (36.0, 0.0, 0.0)), (0.45, ZERO)])
        _apply_poses(switch, timeline([(0.0, 0.0, 0.0, "catmullrom"), (0.15, -1.2, 0.2, "catmullrom"),
                                       (0.45, 0.0, 0.0, "catmullrom")]))
        clips["mode_switch"] = switch
    if weapon.special:
        special = Clip(1.2)
        _apply_poses(special, timeline([(0.0, 0.0, 0.0, "catmullrom"), (0.3, -6.0, 1.0, "catmullrom"),
                                        (0.8, -6.0, 1.0, "catmullrom"), (1.2, 0.0, 0.0, "catmullrom")]))
        clips["special"] = special
    return clips


# ---------------------------------------------------------------------------------------------------------------
# Firearms
# ---------------------------------------------------------------------------------------------------------------

#: Lengths (seconds) per category: fire, reload, reload_empty, equip, unequip, inspect.
GUN_TIMES = {
    "PISTOL": {"fire": 0.3, "reload": 1.4, "reload_empty": 1.7, "equip": 0.55, "unequip": 0.4, "inspect": 2.6},
    "RIFLE": {"fire": 0.16, "reload": 2.0, "reload_empty": 2.4, "equip": 0.8, "unequip": 0.45, "inspect": 3.0},
    "SNIPER": {"fire": 1.1, "reload": 2.4, "reload_empty": 2.9, "equip": 1.1, "unequip": 0.6, "inspect": 3.2},
}


def _pivot(built: Built, name: str) -> tuple[float, float, float]:
    return built.model.get(name).pivot


def _scaled(vector: tuple, factor: float) -> tuple[float, float, float]:
    return tuple(v * factor for v in vector)


def _magazine_swap(clip: Clip, built: Built, start: float, end: float) -> None:
    """The magazine leaves along its drop and a fresh one rises in between ``start`` and ``end``; the support
    hand follows it down and brings the new one up."""
    rig = built.rig
    drop = rig["mag_drop"]
    span = end - start

    def at(share: float) -> float:
        return start + span * share

    clip.pos("magazine", [(0.0, ZERO), (at(0.0), ZERO, "linear"), (at(0.06), _scaled(drop, 0.08), "linear"),
                          (at(0.3), drop), (at(0.42), drop), (at(0.7), _scaled(drop, 0.22)),
                          (at(0.86), _scaled(drop, 0.05), "linear"), (at(0.9), ZERO, "linear"),
                          (at(0.95), _scaled(drop, -0.02)), (end, ZERO), (clip.length, ZERO)])
    clip.scale("magazine", [(0.0, ONE), (at(0.3), ONE, "linear"), (at(0.32), uniform(0.0), "linear"),
                            (at(0.44), uniform(0.0), "linear"), (at(0.46), ONE), (clip.length, ONE)])
    hand = _pivot(built, "grip_l")
    seat = _pivot(built, "magazine")
    reach = tuple(s + d * 0.9 - h for s, d, h in zip(seat, drop, hand))
    clip.pos("grip_l", [(0.0, ZERO), (at(0.08), ZERO), (at(0.3), _scaled(reach, 0.6)), (at(0.45), reach),
                        (at(0.7), _scaled(reach, 0.3)), (at(0.92), ZERO), (clip.length, ZERO)])


def _slide_lock(clip: Clip, travel: float, release: float, *, bone: str = "slide") -> None:
    """The slide (or bolt) held open from the start and slammed home at ``release``."""
    clip.pos(bone, [(0.0, (0.0, 0.0, travel)), (release, (0.0, 0.0, travel), "linear"),
                    (release + 0.06, (0.0, 0.0, -0.15), "linear"), (release + 0.16, ZERO), (clip.length, ZERO)])


def _bolt_cycle(clip: Clip, rig: Rig, start: float, end: float) -> None:
    """A bolt action worked by hand between ``start`` and ``end``: the handle turns up, the bolt runs back and
    forward, the handle turns down (the handle's knob goes round a loop)."""
    travel = rig.number("bolt_travel")
    lift = rig.number("handle_lift")
    span = end - start
    lifted = (0.0, 0.0, lift)
    back = (0.0, 0.0, travel)
    clip.rot("bolt_handle", [(0.0, ZERO), (start, ZERO, "linear"), (start + span * 0.18, lifted),
                             (start + span * 0.78, lifted), (end, ZERO, "linear"),
                             (min(clip.length, end + 0.05), axis_value(2, -4.0)), (clip.length, ZERO)])
    clip.pos("bolt", [(0.0, ZERO), (start + span * 0.18, ZERO), (start + span * 0.45, back, "linear"),
                      (start + span * 0.5, _scaled(back, 0.97)), (start + span * 0.78, ZERO, "linear"),
                      (clip.length, ZERO)])


def _bolt_open_close(clip: Clip, rig: Rig, opening: tuple[float, float], closing: tuple[float, float]) -> None:
    """A bolt opened (handle up, bolt back) during ``opening`` and closed again during ``closing``, held open in
    between (a bolt-action reload)."""
    travel = rig.number("bolt_travel")
    lifted = (0.0, 0.0, rig.number("handle_lift"))
    back = (0.0, 0.0, travel)
    (o0, o1), (c0, c1) = opening, closing
    middle_open = o0 + (o1 - o0) * 0.35
    middle_close = c0 + (c1 - c0) * 0.6
    clip.rot("bolt_handle", [(0.0, ZERO), (o0, ZERO, "linear"), (middle_open, lifted), (middle_close, lifted),
                             (c1, ZERO, "linear"), (min(clip.length, c1 + 0.05), axis_value(2, -4.0)),
                             (clip.length, ZERO)])
    clip.pos("bolt", [(0.0, ZERO), (middle_open, ZERO), (o1, back, "linear"), (c0, back),
                      (middle_close, ZERO, "linear"), (clip.length, ZERO)])


def mechanics_gun(weapon: Weapon, built: Built) -> dict[str, Clip]:
    """A pistol, rifle or sniper rifle: on each shot the trigger breaks, the hammer falls, the slide or bolt kicks
    back and returns, the next round rises in the magazine and the chambers flare; a bolt action is worked round
    by hand after every shot. Reloads drop the magazine and seat a new one (and on an empty one, release the
    locked slide or work the bolt); a jam sticks the slide half open until it is racked clear; the inspection
    checks the chamber and the magazine."""
    rig = built.rig
    names = set(_names(built))
    times = GUN_TIMES[weapon.category]
    travel = rig.number("slide_travel")
    bolt_travel = rig.number("bolt_travel")
    hand_bolt = rig.number("handle_lift") > 0.0 and weapon.category == "SNIPER"
    clips: dict[str, Clip] = {}
    chambers = sorted(name for name in names if re.fullmatch(r"chamber_\d+", name))
    barrels = sorted(name for name in names if re.fullmatch(r"barrel_\d+", name))
    hammers = [name for name in ("hammer", "hammer_1") if name in names]
    rounds = int(rig.number("rounds"))
    step = rig.get("round_step", ZERO)

    def shot(clip: Clip, strength: float, length: float) -> None:
        fast = min(0.05, length * 0.25)
        if "trigger" in names:
            clip.rot("trigger", [(0.0, ZERO, "linear"), (fast * 0.6, (-18.0, 0.0, 0.0), "linear"),
                                 (length * 0.6, (-6.0, 0.0, 0.0)), (length, ZERO)])
        for hammer in hammers:
            clip.rot(hammer, kick((0.0, fast * 0.7, length * 0.9), (38.0, 0.0, 0.0), settle=(12.0, 0.0, 0.0)))
        if "slide" in names:
            clip.pos("slide", kick((0.0, fast, min(length, 0.3) * 0.9), (0.0, 0.0, travel * strength)))
        if "bolt" in names and not hand_bolt:
            clip.pos("bolt", kick((0.0, fast, min(length, 0.25) * 0.85), (0.0, 0.0, bolt_travel * strength)))
        for chamber in chambers:
            clip.scale(chamber, pulse(0.0, fast, length * 0.8, 1.0 + 0.12 * strength))
        for barrel in barrels:
            clip.pos(barrel, kick((0.0, fast, length * 0.8), (0.0, 0.0, 0.35 * strength)))
        if rounds:
            clip.scale("mag_round_0", [(0.0, ONE, "linear"), (fast, uniform(0.0), "linear"),
                                       (length * 0.7, uniform(0.0), "linear"), (length, ONE)])
            for index in range(1, rounds):
                clip.pos(f"mag_round_{index}", [(0.0, ZERO), (length * 0.6, step), (length * 0.98, step, "linear"),
                                                (length, ZERO, "linear")])
        if "magazine" in names and weapon.category != "SNIPER":
            clip.pos("magazine", kick((0.0, fast, length), (0.0, -0.08 * strength, 0.0)))

    fire = Clip(times["fire"])
    shot(fire, 1.0, fire.length)
    if hand_bolt:
        _bolt_cycle(fire, rig, 0.35, 0.95)
    clips["fire"] = fire

    critical = Clip(0.45 if not hand_bolt else 1.1)
    shot(critical, 1.35, min(0.45, critical.length))
    if hand_bolt:
        _bolt_cycle(critical, rig, 0.35, 0.95)
    clips["critical"] = critical

    if weapon.charged:
        charge = Clip(1.0)
        for chamber in chambers:
            charge.scale(chamber, [(0.0, ONE), (0.5, uniform(1.1)), (1.0, uniform(1.25))])
        if "slide" in names:
            charge.pos("slide", [(0.0, ZERO), (1.0, (0.0, 0.0, travel * 0.3))])
        if "trigger" in names:
            charge.rot("trigger", [(0.0, ZERO), (0.2, (-10.0, 0.0, 0.0)), (1.0, (-10.0, 0.0, 0.0))])
        for barrel in barrels:
            charge.pos(barrel, [(0.0, ZERO), (1.0, (0.0, 0.0, 0.25))])
        clips["charge"] = charge
        fire_charged = Clip(max(0.7, times["fire"]))
        shot(fire_charged, 1.6, 0.7)
        if hand_bolt:
            _bolt_cycle(fire_charged, rig, 0.35, 0.68)
        clips["fire_charged"] = fire_charged

    reload = Clip(times["reload"])
    if "magazine" in names:
        _magazine_swap(reload, built, 0.12 if not hand_bolt else 0.55, reload.length * (0.8 if not hand_bolt else 0.72))
    if hand_bolt:
        _bolt_open_close(reload, rig, (0.05, 0.5), (reload.length * 0.74, reload.length * 0.95))
    clips["reload"] = reload

    empty_reload = Clip(times["reload_empty"])
    if "magazine" in names:
        _magazine_swap(empty_reload, built, 0.1 if not hand_bolt else 0.55,
                       empty_reload.length * (0.66 if not hand_bolt else 0.66))
    if "slide" in names:
        _slide_lock(empty_reload, travel, empty_reload.length * 0.78)
    elif "bolt" in names and not hand_bolt:
        _slide_lock(empty_reload, bolt_travel, empty_reload.length * 0.8, bone="bolt")
    if hand_bolt:
        _bolt_open_close(empty_reload, rig, (0.05, 0.5), (empty_reload.length * 0.72, empty_reload.length * 0.94))
    clips["reload_empty"] = empty_reload

    empty = Clip(0.3)
    if "trigger" in names:
        empty.rot("trigger", [(0.0, ZERO, "linear"), (0.05, (-18.0, 0.0, 0.0), "linear"), (0.3, ZERO)])
    for hammer in hammers:
        empty.rot(hammer, kick((0.0, 0.04, 0.3), (30.0, 0.0, 0.0), settle=(10.0, 0.0, 0.0)))
    for chamber in chambers:
        empty.scale(chamber, pulse(0.0, 0.05, 0.3, 0.92))
    if not empty.bones:
        empty.pos("grip_l", kick((0.0, 0.05, 0.3), (0.0, -0.2, 0.0)))
    clips["empty"] = empty

    jam = Clip(1.3)
    mover, distance = ("slide", travel) if "slide" in names else ("bolt", bolt_travel) if "bolt" in names else (None, 0.0)
    if mover is not None and distance > 0.0:
        stuck = (0.0, 0.0, distance * 0.45)
        jam.pos(mover, [(0.0, ZERO, "linear"), (0.05, stuck, "linear"), (0.35, stuck), (0.42, _scaled(stuck, 0.8)),
                        (0.5, stuck), (0.58, _scaled(stuck, 0.85)), (0.7, stuck, "linear"),
                        (0.82, (0.0, 0.0, distance * 1.1), "linear"), (0.92, ZERO, "linear"),
                        (1.0, (0.0, 0.0, -0.1)), (1.3, ZERO)])
        jam.pos("grip_l", [(0.0, ZERO), (0.6, ZERO), (0.75, (-0.6, 1.4, 1.5)), (0.9, (-0.4, 1.0, 2.2)),
                           (1.3, ZERO)])
    for chamber in chambers:
        jam.scale(chamber, [(0.0, ONE), (0.1, uniform(0.85)), (0.9, uniform(0.85)), (1.05, uniform(1.1)),
                            (1.3, ONE)])
    for hammer in hammers:
        # A misfire: the hammer falls short and is thumbed back.
        jam.rot(hammer, [(0.0, ZERO, "linear"), (0.05, (16.0, 0.0, 0.0), "linear"), (0.6, (16.0, 0.0, 0.0)),
                         (0.85, (-6.0, 0.0, 0.0)), (1.0, ZERO), (1.3, ZERO)])
    if "trigger" in names:
        jam.rot("trigger", [(0.0, ZERO, "linear"), (0.05, (-18.0, 0.0, 0.0), "linear"), (0.3, (-18.0, 0.0, 0.0)),
                            (0.34, (-12.0, 0.0, 0.0)), (0.4, (-18.0, 0.0, 0.0)), (0.6, ZERO), (1.3, ZERO)])
    clips["jam"] = jam

    equip = Clip(times["equip"])
    length = equip.length
    if "slide" in names:
        equip.pos("slide", [(0.0, ZERO), (length * 0.3, ZERO), (length * 0.5, (0.0, 0.0, travel), "linear"),
                            (length * 0.62, (0.0, 0.0, travel), "linear"), (length * 0.72, ZERO, "linear"),
                            (length * 0.8, (0.0, 0.0, -0.1)), (length, ZERO)])
    if "bolt" in names:
        if hand_bolt:
            _bolt_cycle(equip, rig, length * 0.3, length * 0.92)
        else:
            equip.pos("bolt", [(0.0, ZERO), (length * 0.35, ZERO), (length * 0.55, (0.0, 0.0, bolt_travel), "linear"),
                               (length * 0.65, (0.0, 0.0, bolt_travel), "linear"), (length * 0.75, ZERO, "linear"),
                               (length, ZERO)])
    for chamber in chambers:
        equip.scale(chamber, [(0.0, uniform(0.7)), (length * 0.75, uniform(1.08)), (length, ONE)])
    for hammer in hammers:
        equip.rot(hammer, [(0.0, (34.0, 0.0, 0.0)), (length * 0.4, (34.0, 0.0, 0.0)),
                           (length * 0.65, (-6.0, 0.0, 0.0), "linear"), (length * 0.75, ZERO), (length, ZERO)])
    for barrel in barrels:
        equip.pos(barrel, [(0.0, (0.0, 0.0, 0.6)), (length * 0.7, (0.0, 0.0, -0.05)), (length, ZERO)])
    if "lens" in names:
        equip.rot("lens", [(0.0, (0.0, -100.0, 0.0)), (length * 0.5, (0.0, -100.0, 0.0)), (length * 0.8, ZERO),
                           (length, ZERO)])
    clips["equip"] = equip

    unequip = Clip(times["unequip"])
    for chamber in chambers:
        unequip.scale(chamber, [(0.0, ONE), (unequip.length, uniform(0.75))])
    for hammer in hammers:
        unequip.rot(hammer, [(0.0, ZERO), (unequip.length, (26.0, 0.0, 0.0))])
    if "slide" in names:
        unequip.pos("slide", kick((0.0, 0.06, unequip.length), (0.0, 0.0, travel * 0.25)))
    elif "bolt" in names:
        unequip.pos("bolt", kick((0.0, 0.06, unequip.length), (0.0, 0.0, bolt_travel * 0.2)))
    clips["unequip"] = unequip

    inspect = Clip(times["inspect"])
    length = inspect.length
    if "slide" in names:
        inspect.pos("slide", [(0.0, ZERO), (0.4, ZERO), (0.65, (0.0, 0.0, travel * 0.55)),
                              (1.1, (0.0, 0.0, travel * 0.55)), (1.25, ZERO, "linear"), (1.32, (0.0, 0.0, -0.08)),
                              (1.45, ZERO), (length, ZERO)])
    elif "bolt" in names and hand_bolt:
        _bolt_cycle(inspect, rig, 0.3, 1.5)
    elif "bolt" in names:
        inspect.pos("bolt", [(0.0, ZERO), (0.4, ZERO), (0.65, (0.0, 0.0, bolt_travel * 0.6)),
                             (1.1, (0.0, 0.0, bolt_travel * 0.6)), (1.22, ZERO, "linear"), (1.4, ZERO), (length, ZERO)])
    if "magazine" in names:
        drop = rig["mag_drop"]
        inspect.pos("magazine", [(0.0, ZERO), (1.5, ZERO), (1.75, _scaled(drop, 0.3)), (2.05, _scaled(drop, 0.3)),
                                 (2.2, ZERO, "linear"), (2.3, _scaled(drop, -0.02)), (length, ZERO)])
    if "lens" in names:
        inspect.rot("lens", [(0.0, ZERO), (0.3, ZERO), (0.5, (0.0, -100.0, 0.0)), (length - 0.5, (0.0, -100.0, 0.0)),
                             (length - 0.25, ZERO), (length, ZERO)])
    for chamber in chambers:
        inspect.scale(chamber, [(0.0, ONE), (length * 0.5, uniform(1.12)), (length, ONE)])
    clips["inspect"] = inspect

    if weapon.switches_modes:
        switch = Clip(0.45)
        if "selector" in names:
            switch.rot("selector", [(0.0, ZERO, "linear"), (0.08, (40.0, 0.0, 0.0), "linear"),
                                    (0.18, (32.0, 0.0, 0.0)), (0.3, (36.0, 0.0, 0.0)), (0.45, ZERO)])
        for chamber in chambers:
            switch.scale(chamber, pulse(0.0, 0.12, 0.45, 1.1))
        clips["mode_switch"] = switch

    if weapon.special:
        special = Clip(1.2)
        for chamber in chambers:
            special.scale(chamber, [(0.0, ONE), (0.25, uniform(1.3)), (0.8, uniform(1.25)), (1.2, ONE)])
        if "slide" in names:
            special.pos("slide", [(0.0, ZERO), (0.2, (0.0, 0.0, travel * 0.4)), (0.8, (0.0, 0.0, travel * 0.4)),
                                  (0.86, (0.0, 0.0, travel), "linear"), (1.2, ZERO)])
        clips["special"] = special
    return clips


# ---------------------------------------------------------------------------------------------------------------
# Decoration
# ---------------------------------------------------------------------------------------------------------------

def _names(built: Built) -> list[str]:
    return [bone.name for bone in built.model.bones]


def decorate(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Adds the weapon's living details to its clips (without touching a channel a mechanic already keys):
    rings turn, floating fragments drift, orbs and cores breathe, eyes blink, tentacles sway in ``idle``; they
    gather on ``equip``, scatter on ``unequip``, flare on ``critical``, ``special`` and ``fire_charged``, show off
    on ``inspect``, and charge lights fill one by one through ``charge`` (or ``draw``)."""
    rig = built.rig
    names = _names(built)
    rings: dict[str, tuple[int, float]] = rig.get("rings", {})  # type: ignore[assignment]
    idle = clips.setdefault("idle", Clip(IDLE_LENGTH, True))
    charge_name = "charge" if "charge" in clips else "draw" if "draw" in clips else None
    charge_clip = clips[charge_name] if charge_name is not None else None
    charges = sorted((int(match.group(1)), name) for name in names if (match := CHARGE.match(name)))

    def add(clip_name: str, bone: str, channel: str, keys: list) -> None:
        clip = clips.get(clip_name)
        if clip is None or clip.has(bone, channel):
            return
        last = max(key[0] for key in keys)
        if last > clip.length:
            # Flourishes are written for a typical length: squeeze them into a shorter clip.
            keys = [(key[0] * clip.length / last, *key[1:]) for key in keys]
        clip.set(bone, channel, keys)

    for index, name in enumerate(names):
        phase = index * 0.9
        if RING.match(name):
            axis, turns = rings.get(name, (2, 1.0))
            add("idle", name, "rotation", spin(IDLE_LENGTH, turns, axis))
            add("equip", name, "rotation", [(0.0, axis_value(axis, -180.0 * math.copysign(1, turns))),
                                            (clips["equip"].length, ZERO)])
            add("inspect", name, "rotation", [(0.0, ZERO), (clips["inspect"].length, axis_value(axis, 360.0 * math.copysign(1, turns)))])
            add("critical", name, "scale", pulse(0.0, 0.08, 0.5, 1.18))
            add("special", name, "scale", [(0.0, ONE), (0.2, uniform(1.3)), (0.7, uniform(1.25)), (1.2, ONE)])
            add("fire_charged", name, "scale", pulse(0.0, 0.06, 0.5, 1.22))
            if charge_name is not None:
                add(charge_name, name, "rotation", [(0.0, ZERO), (1.0, axis_value(axis, 270.0 * math.copysign(1, turns)))])
        elif FLOAT.match(name):
            add("idle", name, "position", wave(IDLE_LENGTH, 3.0, (0.0, 0.35, 0.0), phase=phase))
            add("idle", name, "rotation", wave(IDLE_LENGTH, 6.0, (4.0, 10.0, 6.0), phase=phase))
            add("equip", name, "scale", [(0.0, uniform(0.6)), (clips["equip"].length, ONE)])
            add("equip", name, "position", [(0.0, (0.0, -1.2, 0.8)), (clips["equip"].length, ZERO)])
            add("unequip", name, "scale", [(0.0, ONE), (clips["unequip"].length, uniform(0.6))])
            add("unequip", name, "position", [(0.0, ZERO), (clips["unequip"].length, (0.0, -1.2, 0.8))])
            add("inspect", name, "position", wave(clips["inspect"].length, clips["inspect"].length / 2,
                                                  (0.0, 0.9, 0.0), phase=phase))
            add("critical", name, "position", kick((0.0, 0.06, 0.5), (0.0, 0.8, 0.0)))
            add("special", name, "position", [(0.0, ZERO), (0.25, (0.0, 1.4, 0.0)), (0.8, (0.0, 1.2, 0.0)),
                                              (1.2, ZERO)])
            add("fire_charged", name, "position", kick((0.0, 0.05, 0.5), (0.0, 0.6, 0.8)))
            if charge_name is not None:
                add(charge_name, name, "position", [(0.0, ZERO), (1.0, (0.0, -0.4, 0.0))])
        elif name.startswith("orb_core") or name == "core":
            add("idle", name, "scale", wave(IDLE_LENGTH, 1.5, (0.08, 0.08, 0.08), phase=phase, rest=ONE))
            add("critical", name, "scale", pulse(0.0, 0.07, 0.45, 1.35))
            add("special", name, "scale", [(0.0, ONE), (0.3, uniform(1.4)), (0.8, uniform(1.3)), (1.2, ONE)])
            add("fire_charged", name, "scale", [(0.0, uniform(1.3), "linear"), (0.06, uniform(0.7), "linear"),
                                                (0.4, ONE)])
            add("fire", name, "scale", pulse(0.0, 0.04, 0.25, 1.15))
            add("equip", name, "scale", [(0.0, uniform(0.55)), (clips["equip"].length * 0.7, uniform(1.1)),
                                         (clips["equip"].length, ONE)])
            add("unequip", name, "scale", [(0.0, ONE), (clips["unequip"].length, uniform(0.55))])
            if charge_name is not None:
                add(charge_name, name, "scale", [(0.0, ONE), (0.5, uniform(1.12)), (1.0, uniform(1.3))])
        elif name.startswith("orb_"):
            add("idle", name, "scale", wave(IDLE_LENGTH, 3.0, (0.05, 0.05, 0.05), phase=phase, rest=ONE))
            add("critical", name, "scale", pulse(0.0, 0.08, 0.45, 1.2))
            add("equip", name, "scale", [(0.0, uniform(0.6)), (clips["equip"].length, ONE)])
        elif EYE.match(name):
            blink_at = 1.2 + (index * 1.7) % 3.6
            add("idle", name, "scale", [(0.0, ONE), (blink_at, ONE), (blink_at + 0.08, (1.0, 0.12, 1.0)),
                                        (blink_at + 0.18, ONE), (IDLE_LENGTH, ONE)])
            add("critical", name, "scale", pulse(0.0, 0.06, 0.4, 1.3))
            add("equip", name, "scale", [(0.0, (1.0, 0.1, 1.0)), (clips["equip"].length * 0.6, (1.0, 0.1, 1.0)),
                                         (clips["equip"].length, ONE)])
            add("unequip", name, "scale", [(0.0, ONE), (clips["unequip"].length, (1.0, 0.1, 1.0))])
        elif match := TENTACLE.match(name):
            group, segment = int(match.group(1)), int(match.group(2))
            lag = phase * 0.2 + group * 1.3 - segment * 0.7
            add("idle", name, "rotation", wave(IDLE_LENGTH, 2.0, (6.0 + segment * 2.0, 0.0, 4.0 + segment),
                                               phase=lag))
            add("fire", name, "rotation", kick((0.0, 0.05, 0.4), (-14.0 - segment * 3.0, 0.0, 0.0)))
            add("inspect", name, "rotation", wave(clips["inspect"].length, clips["inspect"].length / 3,
                                                  (16.0 + segment * 3.0, 0.0, 10.0), phase=lag))
            add("critical", name, "rotation", kick((0.0, 0.05, 0.45), (-20.0, 0.0, 8.0)))
            add("equip", name, "rotation", [(0.0, (30.0, 0.0, 0.0)), (clips["equip"].length, ZERO)])
            add("unequip", name, "rotation", [(0.0, ZERO), (clips["unequip"].length, (30.0, 0.0, 0.0))])
        elif MODE_LIGHT.match(name):
            add("mode_switch", name, "scale", pulse(0.05 * int(MODE_LIGHT.match(name).group(1)), 0.15, 0.4, 1.5))
    if charge_clip is not None and charges:
        for order, (_, name) in enumerate(charges):
            threshold = (order + 1) / (len(charges) + 1)
            if not charge_clip.has(name, "scale"):
                charge_clip.set(name, "scale", [(0.0, uniform(0.0), "linear"), (max(0.0, threshold - 0.08),
                                                                                  uniform(0.0), "linear"),
                                                (threshold, uniform(1.15)), (min(1.0, threshold + 0.1), ONE),
                                                (1.0, ONE)])
    if not idle.bones:
        # A weapon with nothing alive still needs a valid idle: it holds its rest pose.
        idle.set("weapon", "rotation", [(0.0, ZERO), (IDLE_LENGTH, ZERO)])


# ---------------------------------------------------------------------------------------------------------------
# Assembly
# ---------------------------------------------------------------------------------------------------------------

MECHANICS = {
    "BOW": mechanics_bow,
    "CROSSBOW": mechanics_crossbow,
    "PISTOL": mechanics_gun,
    "RIFLE": mechanics_gun,
    "SNIPER": mechanics_gun,
}


def required(weapon: Weapon) -> tuple[str, ...]:
    """The animations a weapon must have, by its category and modes."""
    names = ["idle", "equip", "unequip", "fire", "reload", "inspect", "critical"]
    if weapon.category == "BOW":
        names += ["draw", "fire_charged"]
    else:
        if weapon.charged:
            names += ["charge", "fire_charged"]
        names += ["empty"]
        if weapon.category == "CROSSBOW":
            names += ["cock"]
        else:
            names += ["reload_empty", "jam"]
    if weapon.special:
        names.append("special")
    if weapon.switches_modes:
        names.append("mode_switch")
    return tuple(names)


def for_weapon(weapon: Weapon, built: Built) -> dict:
    """The weapon's animation file.

    :raises ValueError: if a clip moves a bone the model lacks or a required clip is missing
    """
    from .signatures import signature

    clips = MECHANICS[weapon.category](weapon, built)
    for name in required(weapon):
        clips.setdefault(name, Clip(_DEFAULT_LENGTHS.get(name, 0.6), name == "idle"))
    signature(weapon.id)(weapon, built, clips)
    decorate(weapon, built, clips)
    names = set(_names(built))
    for clip_name, clip in clips.items():
        for bone in clip.bones:
            if bone not in names:
                raise ValueError(f"{weapon.id} {clip_name} moves a bone the model lacks: {bone}")
    missing = [name for name in required(weapon) if not clips[name].bones]
    if missing:
        raise ValueError(f"{weapon.id}: these animations move nothing: {missing}")
    prefix = f"animation.ranger.{weapon.id}"
    return {"format_version": "1.8.0",
            "animations": {f"{prefix}.{name}": clip.json() for name, clip in clips.items()}}


_DEFAULT_LENGTHS = {"idle": IDLE_LENGTH, "equip": 0.6, "unequip": 0.4, "inspect": 2.6, "critical": 0.5,
                    "special": 1.2, "mode_switch": 0.45, "charge": 1.0, "fire_charged": 0.7, "empty": 0.3,
                    "jam": 1.3}
