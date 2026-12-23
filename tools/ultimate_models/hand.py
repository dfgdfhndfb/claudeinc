"""The abyss hand (``docs/ULTIMATES_EXPANSION.md``, "The abyss hand entity"): a giant hand of the deep rising
wrist-first from the ground, about five blocks tall at scale 1.

Not a hand of plain water: a translucent shell of dense ocean water (``jelly``) with a rainbow soap skin at its
edges (``film``) over a dark skeleton of the abyss (``dark`` bones, ``rune`` vertebrae and knuckles) that glows
with magenta and cyan veins (``channel:1``, ``channel:2``); cuffs of churning foam at the wrist and where the arm
leaves the ground; bubbles caught inside; long water fingers ending in crystal claws; a violet abyssal eye in the
palm. Built with the ranger weapons' parts (``tools/ranger_weapons/parts.py``), painted in the ``abyss_hand``
palette.

File space: pixels, y up, the ground at 0; the palm faces -z (towards what the hand reaches for, which the
renderer turns to the entity's facing) and the thumb is on +x: a right hand. The renderer mirrors x for the left
roles. The forearm runs 40 pixels under the ground, so a hand lifted out of it still has an arm.

Bones (pivots where they turn): ``root`` (0, 0, 0) on the ground, the whole limb sways and bends about it; ``core``
(the abyssal spine of the forearm) and ``shell`` (its water) under it; ``splash`` (the foam ring at the ground);
``wrist`` (0, 20, 0.5) with its foam ``cuff``; ``palm`` (0, 22, 0.5) with the ``eye``; ``thumb_0..2``,
``index_0..2``, ``middle_0..2``, ``ring_0..2``, ``pinky_0..2``, each pivoting at its joint; bubbles ``orb_*``.

Animations (``animation.ultimate.abyss_hand.<name>``, lengths from the contract): ``emerge`` 0.6 s, ``idle`` (loop),
``grab`` 0.35 s, ``hold`` (loop), ``lift`` 0.8 s, ``slam`` 0.5 s, ``throw`` 0.6 s, ``clash`` 0.5 s,
``clutch_raise`` 0.8 s, ``clutch_close`` 0.4 s, ``sink`` 1.0 s, ``break`` 0.8 s. The one-shots hold their last
frame until the next action starts; each starts from the pose the action before it usually ends in, and the
renderer blends the rest.
"""

from __future__ import annotations

import math
import random
from dataclasses import dataclass

from tools.summoner_armor.geometry import Model, Vec3

import numpy as np

from tools.ranger_weapons.clips import IDLE_LENGTH, ONE, ZERO, Clip, Value, uniform, wave
from tools.ranger_weapons.display import file_rotation
from tools.ranger_weapons.kit import Built
from tools.ranger_weapons.palette import WeaponPalette
from tools.ranger_weapons.parts import Part, Rig

#: The model's name: ``geo/ultimate/abyss_hand.geo.json``, ``animation.ultimate.abyss_hand.<name>``.
NAME = "abyss_hand"
#: Where the forearm meets the hand, where the palm turns and where it ends.
WRIST_Y = 20.0
PALM_Y = 22.0
PALM_TOP = 46.0
#: How far the forearm reaches under the ground.
ARM_BOTTOM = -40.0
#: How far down a hand starts (and ends) to be wholly under the ground.
BURIED = -88.0


@dataclass(frozen=True)
class Finger:
    """One finger: its knuckle (pivot of its first joint), the lengths of its three bones, its shell's width, how it
    fans out at rest (degrees about z, +x outwards) and how its joints curl at rest (degrees about x)."""

    name: str
    knuckle: Vec3
    lengths: tuple[float, float, float]
    width: float
    spread: float
    curl: tuple[float, float, float]
    #: How much of the hand's spread it takes (index +1 out towards the thumb, pinky -1 the other way).
    fan: float


FINGERS = (
    Finger("index", (7.8, 45.6, 0.3), (11.0, 8.5, 7.0), 5.2, 6.0, (14.0, 16.0, 14.0), 1.0),
    Finger("middle", (2.6, 46.6, 0.5), (12.0, 9.0, 7.5), 5.4, 1.5, (12.0, 16.0, 14.0), 0.35),
    Finger("ring", (-2.6, 46.0, 0.4), (11.0, 8.5, 7.0), 5.0, -3.0, (14.0, 17.0, 15.0), -0.35),
    Finger("pinky", (-7.6, 44.2, 0.1), (8.5, 6.5, 5.5), 4.4, -9.0, (16.0, 18.0, 16.0), -1.0),
)
#: The thumb, rising from the heel of the palm on +x, out and forwards.
THUMB = Finger("thumb", (8.8, 26.5, -1.0), (9.5, 7.5, 6.5), 5.6, 46.0, (24.0, 12.0, 14.0), 0.0)
ALL_FINGERS = (THUMB, *FINGERS)


# ---------------------------------------------------------------------------------------------------------------
# The model
# ---------------------------------------------------------------------------------------------------------------

def _foam(part: Part, y: float, radius: float, count: int, seed: int, *, size: tuple[float, float] = (2.0, 3.2),
          rise: float = 1.2) -> None:
    """A collar of churning foam round the limb: ``count`` overlapping lumps at about ``radius`` round its axis,
    jostled in height, size and turn (``seed`` makes each collar its own)."""
    jostle = random.Random(seed)
    for index in range(count):
        angle = math.tau * (index + jostle.uniform(-0.3, 0.3)) / count
        reach = radius + jostle.uniform(-0.7, 0.9)
        edge = jostle.uniform(*size)
        centre = (reach * math.cos(angle), y + jostle.uniform(-rise, rise), 0.5 + reach * math.sin(angle))
        part.box(centre, (edge, edge * jostle.uniform(0.7, 1.0), edge), "foam",
                 rotation=(jostle.uniform(-25.0, 25.0), jostle.uniform(0.0, 90.0), jostle.uniform(-25.0, 25.0)),
                 seed=seed + index)


def _forearm(root: Part) -> None:
    """The forearm: the abyssal spine (``core``) of rune vertebrae round a dark column with lit nodes, inside the
    water (``shell``) swelling out of the ground and tapering to the wrist, banded with soap film, with rivulets
    running down it and magenta and cyan veins meandering up its surface; the foam where it breaks out of the
    ground (``splash``)."""
    core = root.sub("core", (0.0, 0.0, 0.0))
    core.span((0.0, ARM_BOTTOM, 0.8), (0.0, -1.0, 0.8), 4.6, 4.0, "dark")
    core.span((0.0, -1.2, 0.8), (0.0, WRIST_Y + 1.0, 0.8), 4.5, 3.9, "dark", seed=1)
    for index, y in enumerate(range(int(ARM_BOTTOM) + 4, int(WRIST_Y), 5)):
        core.box((0.0, float(y), 0.8), (7.2, 1.5, 6.0), "rune", rotation=(0.0, 45.0, 0.0), seed=index)
        if y > -6:
            core.box((0.0, y + 1.1, -1.6), (1.1, 0.7, 0.6), "glow", seed=index)
    shell = root.sub("shell", (0.0, 0.0, 0.0))
    segments = ((ARM_BOTTOM, -1.0, 9.0), (-2.0, 7.0, 8.6), (6.0, 14.0, 8.0), (13.0, WRIST_Y + 1.5, 7.4))
    for index, (low, high, radius) in enumerate(segments):
        shell.prism((0.0, (low + high) / 2.0, 0.5), radius, high - low, "jelly", axis="y", sides=8,
                    spin=11.25 * (index % 2), seed=index)
    shell.prism((0.0, 0.6, 0.5), 11.2, 2.4, "jelly", axis="y", sides=8, spin=11.25, seed=9)
    for index, (y, radius) in enumerate(((5.0, 8.75), (14.0, 7.95))):
        shell.prism((0.0, y, 0.5), radius, 1.3, "film", axis="y", sides=8, spin=11.25 * (index % 2), seed=index)
    for index, angle in enumerate((25.0, 140.0, 215.0, 310.0)):
        rad = math.radians(angle)
        top = (7.0 * math.cos(rad), WRIST_Y - 1.0, 0.5 + 7.0 * math.sin(rad))
        bottom = (8.9 * math.cos(rad + 0.12), 1.0, 0.5 + 8.9 * math.sin(rad + 0.12))
        shell.rod(top, bottom, 1.2, 0.5, "jelly", seed=index + 10)
    for vein in range(5):
        material = "channel:1" if vein % 2 == 0 else "channel:2"
        points = []
        for step in range(6):
            y = 1.5 + step * (WRIST_Y - 2.5) / 5.0
            angle = math.radians(vein * 72.0 + 12.0) + 0.22 * math.sin(y * 0.32 + vein * 1.7)
            radius = 8.35 - 1.2 * y / WRIST_Y
            points.append((radius * math.cos(angle), y, 0.5 + radius * math.sin(angle)))
        for index, (first, second) in enumerate(zip(points, points[1:])):
            shell.rod(first, second, 0.45, 0.4, material, seed=index)
    splash = root.sub("splash", (0.0, 0.5, 0.5))
    splash.ring((0.0, 0.8, 0.5), 9.0, 3.4, 2.6, "foam", axis="y", count=12, seed=60)
    _foam(splash, 1.6, 10.8, 14, 70, size=(3.0, 4.4), rise=0.8)
    _foam(splash, 0.4, 13.2, 11, 90, size=(2.2, 3.2), rise=0.4)
    for index, (point, radius) in enumerate((((-3.5, 4.0, -5.4), 1.3), ((4.2, 9.5, -3.6), 0.9),
                                             ((-1.5, 14.0, 5.0), 1.1), ((2.5, 18.0, -4.6), 0.7))):
        bubble = shell.sub(f"bubble_{index}", point)
        bubble.orb(f"orb_arm_{index}", point, radius)


def _wrist(root: Part) -> Part:
    """The wrist: a rune knot of the spine ringed with cyan light, inside a cuff of churning foam (``cuff``)."""
    wrist = root.sub("wrist", (0.0, WRIST_Y, 0.5))
    wrist.box((0.0, WRIST_Y + 0.5, 0.8), (8.0, 4.2, 5.4), "rune", seed=3)
    wrist.ring((0.0, WRIST_Y + 0.4, 0.5), 7.3, 0.35, 0.6, "channel:2", axis="y", count=12)
    cuff = wrist.sub("cuff", (0.0, WRIST_Y, 0.5))
    cuff.ring((0.0, WRIST_Y - 0.8, 0.5), 7.0, 2.4, 2.8, "foam", axis="y", count=12, seed=100)
    _foam(cuff, WRIST_Y - 0.4, 8.4, 12, 110, size=(2.8, 3.8), rise=0.9)
    return wrist


def _palm(wrist: Part) -> Part:
    """The palm: dense water with a heel, a thumb mound, the edge's mound and a row of knuckles, its rainbow skin,
    the dark carpal knot and metacarpals fanning to the knuckles with magenta and cyan veins over the back, a few
    bubbles caught inside, and the abyssal eye (``eye``) in its front: a violet core ringed with cyan light and
    dark rune."""
    palm = wrist.sub("palm", (0.0, PALM_Y, 0.5))
    palm.box((-2.4, 34.5, 0.5), (16.0, 22.0, 7.0), "jelly", rotation=(0.0, 0.0, -5.0), seed=1)
    palm.box((2.4, 34.5, 0.5), (16.0, 22.0, 6.9), "jelly", rotation=(0.0, 0.0, 5.0), seed=11)
    palm.box((0.0, 24.6, 0.6), (17.0, 6.0, 8.0), "jelly", seed=2)
    palm.box((7.4, 29.0, -0.6), (8.0, 12.0, 8.0), "jelly", rotation=(0.0, 0.0, -16.0), seed=3)
    palm.box((-8.2, 31.5, 0.4), (6.0, 14.0, 7.6), "jelly", rotation=(0.0, 0.0, 6.0), seed=4)
    for index, finger in enumerate(FINGERS):
        x, y, z = finger.knuckle
        palm.box((x, y - 1.6, z + 0.2), (finger.width + 0.4, 3.0, 8.0), "jelly", rotation=(0.0, 45.0, 0.0),
                 seed=5 + index)
    palm.box((0.0, 34.0, 0.5), (22.6, 25.0, 8.8), "film", seed=9)
    palm.box((0.0, 24.4, 1.0), (10.0, 3.6, 3.6), "rune", seed=10)
    for index, finger in enumerate(FINGERS):
        x, y, z = finger.knuckle
        start = (x * 0.3, 25.0, 1.2)
        palm.rod(start, (x, y - 0.6, z + 0.6), 2.2, 1.9, "dark", seed=index)
        palm.rod((start[0], 26.0, 4.15), (x, y - 1.8, 4.15), 0.5, 0.3,
                 "channel:1" if index % 2 == 0 else "channel:2", seed=index)
    for index, (point, radius) in enumerate((((-5.6, 30.0, 0.6), 1.3), ((4.0, 40.0, 1.4), 0.9),
                                             ((-2.4, 26.0, -0.8), 1.0))):
        palm.orb(f"orb_palm_{index}", point, radius)
    eye = palm.sub("eye", (0.0, 34.0, -3.8))
    eye.orb("orb_core_abyss", (0.0, 34.0, -4.0), 2.0)
    eye.box((0.0, 34.0, -4.0), (1.0, 1.0, 1.0), "glow", rotation=(45.0, 45.0, 0.0))
    eye.ring((0.0, 34.0, -3.6), 2.35, 0.45, 0.5, "channel:2", axis="z", count=12)
    eye.ring((0.0, 34.0, -3.5), 2.95, 0.55, 0.4, "rune", axis="z", count=12, seed=50)
    return palm


def _finger(palm: Part, finger: Finger) -> None:
    """A finger of three bones, each pivoting at its joint and turned to rest by its curl (and the first by its
    spread): a dark bone inside dense water swelling at the knuckle, a rainbow skin, a vein down its back and a
    rune knuckle; the last ends in a crystal claw hooked forwards."""
    parent = palm
    joint = finger.knuckle
    for index, length in enumerate(finger.lengths):
        rest = (finger.curl[index], 0.0, finger.spread if index == 0 else 0.0)
        bone = parent.sub(f"{finger.name}_{index}", joint, rest)
        x, y, z = joint
        width = finger.width * (1.0 - 0.1 * index)
        depth = width * 0.9
        reach = length if index < 2 else length * 0.72
        water = "jelly:2" if index == 2 else "jelly"
        bone.box((x, y + (reach - 0.6) / 2.0, z), (width, reach + 1.4, depth), water, seed=index)
        bone.box((x, y + 0.4, z + 0.1), (width + 0.7, 2.4, depth + 0.7), water, rotation=(0.0, 45.0, 0.0),
                 seed=index + 3)
        bone.box((x, y + (reach - 0.4) / 2.0, z), (width + 0.35, reach + 0.9, depth + 0.35), "film", seed=index)
        bone.box((x, y + length / 2.0, z + 0.3), (width * 0.36, length + 0.5, depth * 0.34), "dark", seed=index)
        bone.box((x, y + length * 0.45, z + depth / 2.0 + 0.08), (0.55, length * 0.7, 0.2),
                 "channel:1" if index < 2 else "channel:2", seed=index)
        bone.box((x, y + 0.3, z + 0.2), (width * 0.6, 1.5, depth * 0.6), "rune", rotation=(0.0, 45.0, 0.0),
                 seed=index + 7)
        if index == 2:
            # The tip narrows into a crystal claw hooked forwards (-z).
            tip = y + reach
            bone.box((x, tip + 0.3, z - 0.2), (width * 0.74, 2.0, depth * 0.74), "jelly:2", seed=9)
            bone.rod((x, tip - 0.4, z), (x, tip + length * 0.5, z - 1.6), width * 0.58, width * 0.52, "crystal")
            bone.rod((x, tip + length * 0.46, z - 1.5), (x, tip + length * 0.9, z - 3.8), width * 0.32,
                     width * 0.3, "crystal", seed=1)
        joint = (x, y + length, z)
        parent = bone


def abyss_hand(palette: WeaponPalette) -> Built:
    """The abyss hand (see the module notes)."""
    model = Model(NAME)
    root = Part(model, "root", None, (0.0, 0.0, 0.0))
    _forearm(root)
    wrist = _wrist(root)
    palm = _palm(wrist)
    for finger in ALL_FINGERS:
        _finger(palm, finger)
    return Built(model, Rig({}))


# ---------------------------------------------------------------------------------------------------------------
# Poses
# ---------------------------------------------------------------------------------------------------------------

Pose = dict[tuple[str, str], Value]
"""A pose: rotations (degrees), positions (pixels) and scales by (bone, channel), relative to the rest."""

#: How far each joint of a finger turns in a full fist and in a raking claw (degrees about x, curling the finger
#: towards the palm side, -z).
FIST = (68.0, 92.0, 62.0)
CLAW = (8.0, 48.0, 58.0)
#: The thumb's turns as it wraps across the palm: its first bone in towards the palm (z) and forwards (x).
THUMB_WRAP = ((30.0, 0.0, -34.0), (40.0, 0.0, 0.0), (42.0, 0.0, 0.0))


def hand(*, curl: float = 0.0, claw: float = 0.0, spread: float = 0.0, thumb: float | None = None,
         palm: float = 0.0, lean: float = 0.0, tilt: float = 0.0, rise: float = 0.0, forward: float = 0.0,
         wrist: float = 0.0) -> Pose:
    """A whole pose: the fingers ``curl`` into a fist (1; below 0 they bend back) or hook into a ``claw`` (1) and
    fan out by ``spread`` degrees; the thumb wraps by ``thumb`` (default: with the curl); the palm bends ``palm``
    degrees forwards at the wrist joint (``wrist`` bends the cuff); the limb leans ``lean`` degrees forwards
    (towards -z) and ``tilt`` sideways about its base and rises ``rise`` pixels and moves ``forward`` (-z)."""
    wrap = curl if thumb is None else thumb
    pose: Pose = {
        ("root", "rotation"): (lean, 0.0, tilt),
        ("root", "position"): (0.0, rise, -forward),
        ("wrist", "rotation"): (wrist, 0.0, 0.0),
        ("palm", "rotation"): (palm, 0.0, 0.0),
    }
    for finger in FINGERS:
        for index in range(3):
            bend = FIST[index] * curl + CLAW[index] * claw
            fan = spread * finger.fan if index == 0 else 0.0
            pose[(f"{finger.name}_{index}", "rotation")] = (bend, 0.0, fan)
    for index in range(3):
        x, y, z = THUMB_WRAP[index]
        out = spread * 0.6 if index == 0 else 0.0
        pose[(f"thumb_{index}", "rotation")] = (x * wrap + CLAW[index] * claw * 0.4, y, z * wrap + out)
    return pose


def merged(*poses: Pose) -> Pose:
    """Poses added together (rotations and positions summed; for scales the later wins)."""
    result: Pose = {}
    for pose in poses:
        for key, value in pose.items():
            if key in result and key[1] != "scale":
                result[key] = tuple(a + b for a, b in zip(result[key], value))
            else:
                result[key] = value
    return result


def keyed(clip: Clip, timeline: list[tuple[float, Pose, str]]) -> None:
    """Writes whole poses at their times as keys, bone by bone and channel by channel (a channel a pose leaves out
    is at rest there)."""
    channels = sorted({key for _, pose, _ in timeline for key in pose})
    for bone, channel in channels:
        rest = ONE if channel == "scale" else ZERO
        keys = [(time, pose.get((bone, channel), rest), mode) for time, pose, mode in timeline]
        clip.set(bone, channel, keys)


def shudder(start: float, end: float, amount: float, seed: int, *, base: Pose, bone: str = "root",
            steps: int = 6) -> list[tuple[float, Pose, str]]:
    """Keys of a short hard shake of ``bone`` about ``base`` (a strike landing), dying away; sharp corners."""
    shaker = random.Random(seed)
    keys = []
    for step in range(1, steps):
        share = step / steps
        strength = amount * (1.0 - share)
        sign = 1.0 if step % 2 else -1.0
        jolt = {(bone, "rotation"): (sign * strength * shaker.uniform(0.5, 1.0), 0.0,
                                     -sign * strength * shaker.uniform(0.3, 0.8))}
        keys.append((start + (end - start) * share, merged(base, jolt), "linear"))
    return keys


#: The poses the actions meet in: open at rest; holding something with the fist closed round the point the server
#: holds it at (``AbyssHandEntity.palm()``: 0.8 of the hand's 80-pixel height, over its base), the hand risen a
#: block to bring it there; presenting it once lifted (the server lifts the whole hand); clawing over the clutch
#: and closed on it (the server raises and gathers the hands itself).
REST = hand()
HELD = hand(curl=0.86, lean=4.0, palm=-18.0, rise=16.0)
LIFTED = hand(curl=0.9, lean=0.0, palm=-24.0, rise=16.0)
RAISED = hand(claw=1.0, spread=16.0, lean=-4.0, palm=-24.0, rise=4.0)
CLUTCHED = hand(curl=1.0, thumb=1.0, lean=12.0, palm=10.0, rise=4.0)
#: Where the server holds a creature, file pixels: over the hand's base at 0.8 of its height.
HOLD_POINT = (0.0, 64.0, 0.0)


def _scales(**bones: Value) -> Pose:
    return {(bone, "scale"): value for bone, value in bones.items()}


# ---------------------------------------------------------------------------------------------------------------
# Animations
# ---------------------------------------------------------------------------------------------------------------

#: Every animation's length, seconds (``idle`` and ``hold`` loop).
LENGTHS = {"emerge": 0.6, "idle": IDLE_LENGTH, "grab": 0.35, "hold": 1.0, "lift": 0.8, "slam": 0.5, "throw": 0.6,
           "clash": 0.5, "clutch_raise": 0.8, "clutch_close": 0.4, "sink": 1.0, "break": 0.8}
LOOPS = ("idle", "hold")
HOLD = "hold_on_last_frame"


def _emerge() -> Clip:
    clip = Clip(LENGTHS["emerge"], HOLD)
    keyed(clip, [
        (0.0, merged(hand(curl=0.6, lean=-10.0, rise=BURIED), _scales(splash=uniform(0.4), cuff=uniform(0.6))),
         "linear"),
        (0.2, merged(hand(curl=0.55, lean=-8.0, rise=-34.0), _scales(splash=uniform(1.35), cuff=uniform(1.2))),
         "catmullrom"),
        (0.4, merged(hand(curl=-0.12, spread=14.0, lean=6.0, rise=2.5, palm=-6.0), _scales(splash=uniform(1.1))),
         "catmullrom"),
        (0.6, REST, "catmullrom"),
    ])
    clip.scale("shell", [(0.0, (0.9, 1.06, 0.9)), (0.3, (1.06, 0.96, 1.06)), (0.6, ONE)])
    return clip


def _idle() -> Clip:
    clip = Clip(IDLE_LENGTH, True)
    clip.rot("root", wave(IDLE_LENGTH, IDLE_LENGTH, (2.0, 0.0, 1.6)))
    clip.rot("wrist", wave(IDLE_LENGTH, IDLE_LENGTH / 2.0, (2.5, 0.0, 0.0), phase=0.8))
    clip.rot("palm", wave(IDLE_LENGTH, IDLE_LENGTH / 3.0, (2.0, 0.0, 0.0), phase=1.6))
    for order, finger in enumerate(ALL_FINGERS):
        for index in range(3):
            amplitude = (5.0 - index, 0.0, 1.5 if index == 0 else 0.0)
            clip.rot(f"{finger.name}_{index}", wave(IDLE_LENGTH, IDLE_LENGTH / 3.0, amplitude,
                                                    phase=order * 0.9 + index * 0.6))
    clip.scale("shell", wave(IDLE_LENGTH, IDLE_LENGTH / 3.0, (0.015, 0.0, 0.015), rest=ONE))
    clip.scale("cuff", wave(IDLE_LENGTH, IDLE_LENGTH / 6.0, (0.04, 0.06, 0.04), rest=ONE))
    clip.scale("splash", wave(IDLE_LENGTH, IDLE_LENGTH / 4.0, (0.05, 0.08, 0.05), phase=1.0, rest=ONE))
    clip.scale("eye", wave(IDLE_LENGTH, IDLE_LENGTH / 6.0, (0.08, 0.08, 0.08), rest=ONE))
    for index in range(4):
        clip.pos(f"bubble_{index}", wave(IDLE_LENGTH, IDLE_LENGTH / 2.0, (0.4, 1.4, 0.0), phase=index * 1.7))
    return clip


def _grab() -> Clip:
    clip = Clip(LENGTHS["grab"], HOLD)
    keyed(clip, [
        (0.0, REST, "catmullrom"),
        (0.12, hand(curl=-0.15, spread=14.0, lean=12.0, palm=0.0, rise=6.0), "linear"),
        (0.24, hand(curl=0.95, lean=6.0, palm=-14.0, rise=15.0), "linear"),
        (0.35, HELD, "catmullrom"),
    ])
    return clip


def _hold() -> Clip:
    clip = Clip(LENGTHS["hold"], True)
    tight = hand(curl=0.96, lean=4.5, palm=-17.0, rise=16.0)
    keyed(clip, [(0.0, HELD, "catmullrom"), (0.25, tight, "catmullrom"), (0.5, HELD, "catmullrom"),
                 (0.75, tight, "catmullrom"), (1.0, HELD, "catmullrom")])
    clip.scale("shell", wave(1.0, 0.5, (0.035, -0.01, 0.035), rest=ONE))
    clip.scale("eye", wave(1.0, 0.5, (0.15, 0.15, 0.15), rest=ONE))
    clip.scale("cuff", wave(1.0, 0.5, (0.06, 0.04, 0.06), phase=1.2, rest=ONE))
    return clip


def _lift() -> Clip:
    """The server lifts the whole hand; the hand draws its fist back and up as if hoisting a weight."""
    clip = Clip(LENGTHS["lift"], HOLD)
    keyed(clip, [
        (0.0, HELD, "catmullrom"),
        (0.2, hand(curl=0.88, lean=8.0, palm=-10.0, rise=15.0), "catmullrom"),
        (0.6, hand(curl=0.92, lean=-2.0, palm=-26.0, rise=17.0), "catmullrom"),
        (0.8, LIFTED, "catmullrom"),
    ])
    clip.scale("splash", [(0.0, ONE), (0.25, uniform(1.3)), (0.8, ONE)])
    return clip


def _slam() -> Clip:
    """The server drives the hand down until the fist meets the ground; the hand winds back and hammers forwards
    with it, and the blow shakes it."""
    clip = Clip(LENGTHS["slam"], HOLD)
    landed = hand(curl=0.92, lean=10.0, palm=4.0, rise=16.0)
    keyed(clip, [
        (0.0, LIFTED, "catmullrom"),
        (0.08, hand(curl=0.9, lean=-8.0, palm=-32.0, rise=17.0), "linear"),
        (0.2, hand(curl=0.94, lean=16.0, palm=12.0, rise=15.0), "linear"),
        *shudder(0.2, 0.34, 4.0, 5, base=landed),
        (0.5, landed, "catmullrom"),
    ])
    clip.scale("shell", [(0.0, ONE, "linear"), (0.2, ONE, "linear"), (0.24, (1.12, 0.9, 1.12), "linear"),
                         (0.5, ONE)])
    return clip


def _throw() -> Clip:
    clip = Clip(LENGTHS["throw"], HOLD)
    keyed(clip, [
        (0.0, LIFTED, "catmullrom"),
        (0.22, hand(curl=0.92, lean=-20.0, palm=-30.0, rise=16.0), "linear"),
        (0.36, hand(curl=0.6, lean=26.0, palm=16.0, rise=15.0), "linear"),
        (0.42, hand(curl=-0.14, spread=18.0, lean=32.0, palm=14.0, rise=14.0), "catmullrom"),
        (0.6, hand(curl=0.05, spread=6.0, lean=14.0, palm=4.0, rise=10.0), "catmullrom"),
    ])
    return clip


def _clash() -> Clip:
    """The server swings the two hands into each other; each jolts forwards with its fist on the blow and shakes."""
    clip = Clip(LENGTHS["clash"], HOLD)
    struck = hand(curl=0.9, lean=14.0, palm=-6.0, rise=16.0)
    keyed(clip, [
        (0.0, HELD, "catmullrom"),
        (0.12, hand(curl=0.88, lean=-4.0, palm=-26.0, rise=16.0), "linear"),
        (0.22, hand(curl=0.95, lean=18.0, palm=-4.0, rise=16.0), "linear"),
        *shudder(0.22, 0.36, 5.0, 9, base=struck),
        (0.5, HELD, "catmullrom"),
    ])
    clip.scale("shell", [(0.0, ONE, "linear"), (0.22, ONE, "linear"), (0.26, (0.9, 1.08, 1.14), "linear"),
                         (0.5, ONE)])
    return clip


def _clutch_raise() -> Clip:
    clip = Clip(LENGTHS["clutch_raise"], HOLD)
    keyed(clip, [
        (0.0, REST, "catmullrom"),
        (0.3, hand(claw=0.4, spread=8.0, lean=6.0, palm=-6.0, rise=2.0), "catmullrom"),
        (0.62, hand(claw=1.05, spread=18.0, lean=-6.0, palm=-26.0, rise=5.0), "catmullrom"),
        (0.8, RAISED, "catmullrom"),
    ])
    clip.scale("eye", [(0.0, ONE), (0.6, uniform(1.3)), (0.8, uniform(1.2))])
    return clip


def _clutch_close() -> Clip:
    clip = Clip(LENGTHS["clutch_close"], HOLD)
    keyed(clip, [
        (0.0, RAISED, "linear"),
        (0.14, hand(curl=1.05, thumb=1.0, lean=14.0, palm=12.0, rise=5.0), "linear"),
        *shudder(0.14, 0.3, 3.0, 13, base=CLUTCHED),
        (0.4, CLUTCHED, "catmullrom"),
    ])
    clip.scale("eye", [(0.0, uniform(1.2), "linear"), (0.14, uniform(1.5), "linear"), (0.4, ONE)])
    clip.scale("shell", [(0.0, ONE, "linear"), (0.14, (1.06, 0.95, 1.06), "linear"), (0.4, ONE)])
    return clip


def _sink() -> Clip:
    clip = Clip(LENGTHS["sink"], HOLD)
    keyed(clip, [
        (0.0, REST, "catmullrom"),
        (0.3, merged(hand(curl=0.3, lean=6.0, rise=-8.0), _scales(splash=uniform(1.35))), "catmullrom"),
        (0.65, merged(hand(curl=0.55, lean=8.0, rise=-38.0), _scales(splash=uniform(1.2))), "linear"),
        (1.0, merged(hand(curl=0.7, lean=8.0, rise=BURIED), _scales(splash=uniform(0.5))), "linear"),
    ])
    return clip


def _break() -> Clip:
    """The hand loses its hold on itself: it shudders, the core flares, the fingers come apart joint by joint into
    falling blobs of water that run away to nothing, the palm and arm slump into the ground."""
    clip = Clip(LENGTHS["break"], HOLD)
    length = clip.length
    keyed(clip, [
        (0.0, REST, "catmullrom"),
        *shudder(0.0, 0.16, 4.0, 17, base=hand(curl=0.3, spread=10.0)),
        (0.16, hand(curl=-0.1, spread=16.0, palm=-8.0), "catmullrom"),
        (0.5, hand(curl=0.2, spread=10.0, lean=10.0, palm=12.0, rise=-6.0), "catmullrom"),
        (length, hand(curl=0.4, lean=16.0, palm=20.0, rise=-26.0), "catmullrom"),
    ])
    drift = random.Random(23)
    for order, finger in enumerate(ALL_FINGERS):
        side = 1.0 if finger.knuckle[0] >= 0.0 else -1.0
        for index in range(3):
            bone = f"{finger.name}_{index}"
            start = 0.16 + 0.05 * (2 - index) + 0.02 * order
            fall = (side * drift.uniform(1.5, 3.5), -drift.uniform(6.0, 12.0), -drift.uniform(0.0, 2.5))
            clip.pos(bone, [(0.0, ZERO), (start, ZERO), (start + 0.25, (fall[0] * 0.5, fall[1] * 0.35, fall[2] * 0.5)),
                            (length, fall)])
            clip.scale(bone, [(0.0, ONE), (start, ONE), (start + 0.12, (1.25, 0.65, 1.25)),
                              (start + 0.3, (0.8, 0.5, 0.8)), (length, uniform(0.0))])
    clip.scale("core", [(0.0, ONE), (0.12, uniform(1.15)), (0.4, uniform(0.95)), (length, uniform(0.0))])
    clip.scale("shell", [(0.0, ONE), (0.16, (1.1, 1.0, 1.1)), (0.5, (0.85, 0.8, 0.85)), (length, uniform(0.0))])
    clip.scale("eye", [(0.0, ONE), (0.12, uniform(1.6)), (0.35, uniform(0.6)), (length, uniform(0.0))])
    clip.scale("palm", [(0.0, ONE), (0.4, ONE), (0.65, (0.8, 0.55, 0.8)), (length, uniform(0.0))])
    clip.scale("cuff", [(0.0, ONE), (0.3, uniform(1.25)), (length, uniform(0.0))])
    clip.scale("splash", [(0.0, ONE), (0.2, uniform(1.3)), (length, uniform(0.0))])
    return clip


BUILDERS = {"emerge": _emerge, "idle": _idle, "grab": _grab, "hold": _hold, "lift": _lift, "slam": _slam,
            "throw": _throw, "clash": _clash, "clutch_raise": _clutch_raise, "clutch_close": _clutch_close,
            "sink": _sink, "break": _break}
"""Every animation, in the order of the entity's actions (``AbyssHandEntity.ACTION`` 0..11)."""


def fist_centre(model: Model, pose: Pose) -> np.ndarray:
    """Where a pose puts the middle of the fist, file pixels: the mean of the fingers' middle joints and the palm's
    middle, each bone turned (rest turn plus the pose's) about its pivot and moved by the pose, down the chain."""
    matrices: dict[str, np.ndarray] = {}
    for bone in model.bones:
        turn = np.eye(4)
        turn[:3, :3] = file_rotation(tuple(a + b for a, b in zip(bone.rotation, pose.get((bone.name, "rotation"),
                                                                                         ZERO))))
        to_pivot, back = np.eye(4), np.eye(4)
        to_pivot[:3, 3] = np.array(bone.pivot) + np.array(pose.get((bone.name, "position"), ZERO))
        back[:3, 3] = -np.array(bone.pivot)
        local = to_pivot @ turn @ back
        matrices[bone.name] = matrices[bone.parent] @ local if bone.parent is not None else local
    points = [matrices[f"{finger.name}_1"] @ np.array([*model.get(f"{finger.name}_1").pivot, 1.0])
              for finger in FINGERS]
    points.append(matrices["palm"] @ np.array([0.0, (PALM_Y + PALM_TOP) / 2.0, 0.5, 1.0]))
    return np.mean(points, axis=0)[:3]


#: How far the held fist may lie from the point the server holds a creature at, pixels.
HOLD_TOLERANCE = 4.0


def animations(built: Built) -> dict:
    """The hand's animation file.

    :raises ValueError: if an animation is not the length the contract gives, or moves a bone the model lacks, or
        the fist does not close round the point the server holds creatures at
    """
    fist = fist_centre(built.model, HELD)
    if np.linalg.norm(fist - np.array(HOLD_POINT)) > HOLD_TOLERANCE:
        raise ValueError(f"the held fist is at {fist.round(1)}, not round {HOLD_POINT} where the server holds")
    bones = {bone.name for bone in built.model.bones}
    entries = {}
    for name, build in BUILDERS.items():
        clip = build()
        if abs(clip.length - LENGTHS[name]) > 1e-6:
            raise ValueError(f"{name} is {clip.length} s long, not {LENGTHS[name]}")
        if (name in LOOPS) != (clip.loop is True):
            raise ValueError(f"{name} {'should' if name in LOOPS else 'should not'} loop")
        missing = sorted(set(clip.bones) - bones)
        if missing:
            raise ValueError(f"{name} moves bones the hand lacks: {missing}")
        entries[f"animation.ultimate.{NAME}.{name}"] = clip.json()
    return {"format_version": "1.8.0", "animations": entries}
