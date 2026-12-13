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

from .clips import ONE, ZERO, Clip, axis_value, kick, pulse, spin, uniform, wave
from .kit import Built
from .parts import Rig
from .roster import Weapon

IDLE_LENGTH = 6.0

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
        if clip is not None and not clip.has(bone, channel):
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
