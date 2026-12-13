"""The four pieces of a warrior set, after the draconic concept: legendary armour that is ancient, draconic and
arcane at once, built of chunky bevelled plates engraved with dragon scales, with energy built into it: glowing
channels, soap-bubble reactor orbs with plasma swirling inside, crystals growing from the plates. Each set is a
different design, bigger and stranger than the one before:

* **Wyvern** (rank 0): light and sleek; a dragon helm with long swept-back horns and an orb on the brow, small
  orbs set in the plates, thin soap-film shields over the joints, a small reactor in the chest, thin streams;
* **Ascension** (rank 1): heavier, with jagged crystal ridges; twin long energy horns, reactors in the chest and
  shoulders with turning rings, crystal shards orbiting the shoulders, ethereal energy wings on the back;
* **Overload** (rank 2): unstable and lopsided; a multi-eyed dragon helm, plates cracked apart and floating,
  lightning arcs between them, singularities in the chest and shoulder, plasma vents on the back;
* **Sentinel** (rank 3): a massive guardian; an enclosed dragon helm with a slit visor and a floating crown,
  towering shoulders with reactors, a great core, heavy gauntlets, hexagonal barriers circling the body;
* **Primordial** (rank 4): godlike; a dragon-skull helm with many eyes, great horns and energy tendrils,
  shoulders fanned like dragon wings and crowned with crystals, layered reactors, armour fragments in tilted
  orbits, and wings made of linked orbs.

Coordinates are Bedrock file space (pixels, y up, ground 0, facing -z); the root bones carry the player's part
names so the armour hangs on the wearer's body.

Bone names say what a bone is, so materials, springs, animations and effects find it by pattern:
``plate_*`` (moving plates), ``channel_*`` (glowing energy), ``crystal_*`` (crystal), ``pearl_*`` (plates whose
colour shifts with the angle), ``film_*`` and ``barrier_*`` (soap-film shields), ``eye_*`` and ``glow_*`` (glowing
eyes and gems), ``membrane_*`` (energy wing membranes), ``orb_*`` and ``bubble`` (energy orbs, drawn as spheres),
``inclusion_*`` (small crystals growing from the plates), ``float_*`` (fragments floating loose), ``orbit_*``
(rings of things circling), ``wing_*`` (wings), ``tendril_*`` (energy tendrils), ``ring_*`` (turning rings),
``crown`` (the floating crown), ``shield_anchor``, ``chest_vent`` and ``vent_*`` (where effects start).
"""

from __future__ import annotations

import math
import random

from tools.summoner_armor.geometry import Model, arc_y, arc_z, box, crystal, hexagon, horn, orb, strip
from .palette import Tier

#: How many inclusion crystals each rank grows on each piece.
INCLUSIONS = (0, 2, 3, 4, 5)
SIDES = ((-1, "r"), (1, "l"))

Point = tuple[float, float, float]


def _engrave(tier: Tier) -> int:
    """How richly the set's main plates are engraved: 1 a border, 2 dragon scales, 3 scales and runes."""
    return 1 + (tier.rank >= 1) + (tier.rank >= 3)


def _inclusions(model: Model, tier: Tier, piece: str, sites: list[tuple[str, Point, Point]]) -> None:
    """Grows the rank's inclusion crystals at random among ``sites`` (parent bone, point, outward tilt)."""
    rng = random.Random(f"{tier.id}/{piece}/inclusions")
    count = min(INCLUSIONS[tier.rank], len(sites))
    for index, (parent, point, tilt) in enumerate(rng.sample(sites, count)):
        jitter = (tilt[0] + rng.uniform(-22, 22), rng.uniform(0, 90), tilt[2] + rng.uniform(-22, 22))
        length = rng.uniform(0.9, 1.4) + 0.12 * tier.rank
        name = f"inclusion_{piece}_{index}"
        crystal(model, name, parent, point, length, rng.uniform(0.45, 0.65), jitter)
        if rng.random() < 0.6:
            twin = (jitter[0] + rng.uniform(-30, 30), jitter[1] + 40.0, jitter[2] + rng.uniform(-30, 30))
            crystal(model, f"{name}_twin", name, point, length * 0.6, 0.38, twin)
        if tier.glowing_inclusions:
            # A glowing seed deep in the crystal: it shines through the film.
            core = model.bone(f"glow_{name}", name, point)
            box(core, (point[0], point[1] + length * 0.32, point[2]), (0.22, length * 0.45, 0.22), "channel",
                rotation=(0.0, 45.0, 0.0))


def _spikes(model: Model, name: str, parent: str, points: list[tuple[Point, Point, float]],
            width: float = 0.8) -> None:
    """A row of jagged crystal spikes: (base, tilt, length) each."""
    for index, (base, tilt, length) in enumerate(points):
        crystal(model, f"crystal_{name}_{index}", parent, base, length, width, tilt)


def _arc_bolt(model: Model, name: str, parent: str, start: Point, end: Point, kinks: int, seed: str) -> None:
    """A lightning arc: a zigzag of channel strips from ``start`` to ``end`` (in one x-y or y-z plane)."""
    rng = random.Random(seed)
    bone = model.bone(name, parent, start)
    points = [start]
    for index in range(1, kinks + 1):
        share = index / (kinks + 1)
        base = tuple(s + (e - s) * share for s, e in zip(start, end))
        jolt = rng.uniform(-0.9, 0.9)
        if abs(end[2] - start[2]) < 1e-6:
            points.append((base[0] + jolt * 0.5, base[1] + jolt, base[2]))
        else:
            points.append((base[0], base[1] + jolt, base[2] + jolt * 0.5))
    points.append(end)
    for first, second in zip(points, points[1:]):
        strip(bone, first, second, 0.16, 0.16, "channel")


# ---------------------------------------------------------------------------------------------------------------
# Helmet
# ---------------------------------------------------------------------------------------------------------------

def orb_radius(tier: Tier) -> float:
    """The radius of the helm's orb (the ``bubble`` bone), model pixels."""
    return 0.85 + 0.12 * tier.rank


def helmet(tier: Tier) -> Model:
    """The dragon helm. Every set has the skull cap, cheek guards like a dragon's jaw, neck plates and an energy
    orb (the ``bubble``); what makes the dragon differs by set (see the module's notes)."""
    r = tier.rank
    model = Model(f"{tier.id}_helmet")
    head = model.bone("head", None, (0.0, 24.0, 0.0))
    engrave = _engrave(tier)
    # The cap: top, sides, back and a brow band.
    box(head, (0.0, 32.45, 0.0), (9.2, 0.9, 9.2), "metal", hide=frozenset({"down"}), engrave=engrave)
    for side, _ in SIDES:
        box(head, (side * 4.62, 29.8, 0.3), (0.85, 5.6, 8.8), "metal", engrave=engrave, seed=3 + side)
    box(head, (0.0, 28.9, 4.62), (9.2, 7.4, 0.85), "metal", engrave=engrave, seed=7)
    box(head, (0.0, 31.2, -4.62), (9.2, 2.0, 0.85), "metal", engrave=engrave, seed=9)
    box(head, (0.0, 32.95, 0.0), (9.6, 0.3, 9.6), "trim", hide=frozenset({"down"}))
    # A ridge of scales down the middle of the skull.
    for index in range(3 + r):
        z = -3.6 + index * (8.0 / (3 + r))
        box(head, (0.0, 33.25 + 0.12 * (index % 2), z), (0.9, 0.55, 1.4), "trim", rotation=(0.0, 45.0, 0.0))
    # Jaw guards and neck plates.
    for side, tag in SIDES:
        guard = model.bone(f"plate_cheek_{tag}", "head", (side * 4.6, 29.6, -1.0), (0.0, -side * 10.0, 0.0))
        box(guard, (side * 4.95, 27.2, -2.0), (0.7, 3.8, 4.4), "metal", engrave=1, seed=11 + side)
        box(guard, (side * 5.0, 25.6, -4.1), (0.6, 0.6, 1.6), "trim", rotation=(-35.0, 0.0, 0.0))
        channel = model.bone(f"channel_cheek_{tag}", f"plate_cheek_{tag}", (side * 5.3, 27.4, -2.3))
        box(channel, (side * 5.33, 27.6, -2.0), (0.1, 2.6, 0.3), "channel")
    for index in range(1 + (r >= 3)):
        plate = model.bone(f"plate_neck_{index}", "head", (0.0, 25.4 - index * 1.15, 4.9))
        box(plate, (0.0, 24.9 - index * 1.15, 5.05 + index * 0.25), (8.6 - index * 0.6, 1.3, 0.7), "metal",
            rotation=(-14.0, 0.0, 0.0), engrave=1, seed=21 + index)
    if r == 3:
        _sentinel_helm(model, tier)
    elif r == 4:
        _primordial_helm(model, tier)
        _jaw(model, 1.25)
    else:
        _snout(model, tier)
        _jaw(model, 1.0)
        (_wyvern_helm, _ascension_helm, _overload_helm)[r](model, tier)
    sites = []
    for side, _ in SIDES:
        for height in (27.0, 29.0, 31.0):
            sites.append(("head", (side * 5.05, height, 1.5), (0.0, 0.0, side * 70.0)))
    for x in (-3.0, 0.0, 3.0):
        sites.append(("head", (x, 27.5, 5.05), (-70.0, 0.0, 0.0)))
    _inclusions(model, tier, "helmet", sites)
    return model


def _jaw(model: Model, size: float) -> None:
    """The dragon's lower jaw along the wearer's jawline, fangs turned up, so the face shows inside an open
    dragon's mouth (it drops open when the warrior roars)."""
    jaw = model.bone("plate_jaw", "head", (0.0, 25.2, 1.0))
    for side, _ in SIDES:
        box(jaw, (side * 3.75, 24.75, -3.6), (0.9 * size, 0.9 * size, 5.2), "metal",
            rotation=(0.0, side * 14.0, 0.0), engrave=1, seed=29 + side)
        for index in range(3):
            z = -2.6 - index * 1.35
            box(jaw, (side * (3.85 - index * 0.32), 25.45 + 0.1 * size, z), (0.35, 0.8 * size, 0.35), "trim",
                rotation=(0.0, 45.0, 0.0))
    box(jaw, (0.0, 24.5, -6.15), (4.4, 0.8 * size, 1.0), "metal", engrave=1, seed=33)
    box(jaw, (0.0, 24.1, -6.0), (2.0, 0.4, 0.8), "trim")


def _snout(model: Model, tier: Tier) -> None:
    """The dragon's upper jaw over the brow, with angry brow ridges and two fangs; the orb sits on its bridge."""
    snout = model.bone("plate_snout", "head", (0.0, 31.5, -5.0))
    box(snout, (0.0, 31.65, -5.9), (4.4, 1.3, 2.4), "metal", rotation=(8.0, 0.0, 0.0), engrave=1, seed=13)
    box(snout, (0.0, 31.25, -7.9), (3.0, 1.0, 2.2), "metal", rotation=(12.0, 0.0, 0.0), seed=15)
    box(snout, (0.0, 31.0, -9.2), (2.2, 0.8, 0.9), "trim", rotation=(14.0, 0.0, 0.0))
    box(snout, (0.0, 32.25, -6.4), (1.0, 0.4, 4.2), "trim", rotation=(8.0, 0.0, 0.0))
    for side, tag in SIDES:
        for index, z in enumerate((-9.0, -7.7, -6.4)):
            box(snout, (side * (0.9 + 0.35 * index), 30.4 + 0.15 * index, z), (0.38, 1.0, 0.38), "trim",
                rotation=(0.0, 45.0, 0.0))
        brow = model.bone(f"plate_brow_{tag}", "head", (side * 1.0, 30.7, -5.0))
        box(brow, (side * 2.6, 30.55, -5.15), (3.4, 0.8, 1.0), "trim", rotation=(0.0, 0.0, -side * 14.0))
    orb(model, "bubble", "plate_snout", (0.0, 32.75, -5.9), orb_radius(tier))


def _swept_horns(model: Model, name: str, length: float, width: float, base_y: float, base_z: float,
                 spread: float, segments: int = 5, curl: float = 8.0, material: str = "trim") -> None:
    """A pair of horns swept back from the temples, curling up towards their tips."""
    for side, tag in SIDES:
        horn(model, f"{name}_{tag}", "head", (side * 4.4, base_y, base_z), (-80.0, 0.0, side * spread), length,
             width, (curl, 0.0, -side * 2.0), segments, material)


def _wyvern_helm(model: Model, tier: Tier) -> None:
    """Long swept-back horns and two small spikes under them; a thin stream along each temple."""
    _swept_horns(model, "horn", 10.5, 1.6, 31.4, 1.0, 16.0, segments=6, curl=5.0)
    for side, tag in SIDES:
        horn(model, f"horn_low_{tag}", "head", (side * 4.7, 28.8, 2.4), (-80.0, 0.0, side * 30.0), 3.0, 0.8,
             (10.0, 0.0, 0.0), 2)
        stream = model.bone(f"channel_temple_{tag}", "head", (side * 5.06, 31.0, 0.0))
        strip(stream, (side * 5.06, 31.3, -3.6), (side * 5.06, 30.4, 3.6), 0.18, 0.14, "channel")


def _ascension_helm(model: Model, tier: Tier) -> None:
    """A regal crest, twin long energy horns rising from the brow in metal sheaths, swept horns behind them and
    crystal shards at the temples."""
    for side, tag in SIDES:
        sheath = model.bone(f"sheath_{tag}", "head", (side * 1.7, 32.8, -3.4))
        box(sheath, (side * 1.7, 33.3, -3.3), (1.5, 1.2, 1.5), "trim", rotation=(-30.0, 45.0, 0.0))
        horn(model, f"channel_horn_{tag}", f"sheath_{tag}", (side * 1.7, 33.5, -3.2),
             (-38.0, 0.0, side * 14.0), 11.0, 0.9, (-4.0, 0.0, side * 1.5), 6, "channel", taper=0.1)
    _swept_horns(model, "horn", 6.0, 1.2, 31.2, 1.8, 26.0, segments=4, curl=10.0)
    crest = model.bone("plate_crest", "head", (0.0, 33.2, 0.0))
    for index in range(4):
        z = -2.6 + index * 1.9
        tall = 1.6 - 0.25 * index
        box(crest, (0.0, 33.4 + tall / 2.0, z), (0.5, tall, 1.6), "trim", rotation=(-20.0, 0.0, 0.0))
    _spikes(model, "temple", "head", [((side * 5.0, 30.8, 0.4), (0.0, 0.0, side * 70.0), 1.6) for side, _ in SIDES])


def _overload_helm(model: Model, tier: Tier) -> None:
    """Many glowing eyes along the snout; lopsided horns (a long jagged one, a broken one overgrown with crystal);
    jagged crystals breaking out of the skull; lightning arcing between horn and crown."""
    eyes = model.bone("eye_cluster", "plate_snout", (0.0, 31.4, -5.6))
    for side, _ in SIDES:
        box(eyes, (side * 1.75, 31.4, -6.75), (0.8, 0.6, 0.3), "eye", rotation=(8.0, 0.0, 0.0))
        box(eyes, (side * 1.2, 31.25, -7.95), (0.55, 0.45, 0.25), "eye", rotation=(12.0, 0.0, 0.0))
        box(eyes, (side * 2.4, 31.65, -5.15), (0.7, 0.55, 0.25), "eye")
        box(eyes, (side * 3.5, 30.9, -5.12), (0.8, 0.6, 0.25), "eye")
        box(eyes, (side * 3.0, 29.9, -5.12), (0.5, 0.42, 0.25), "eye")
    # The long jagged horn on the left, a stump overgrown with crystal on the right.
    horn(model, "horn_l", "head", (4.4, 31.6, 1.0), (-66.0, 0.0, 22.0), 10.5, 1.4, (9.0, 0.0, -3.0), 6)
    for index in (1, 3, 4):
        crystal(model, f"crystal_horn_l_{index}", f"horn_l_{index}", (4.4, 31.6 + 10.5 / 6 * (index + 0.5), 1.0),
                1.0 + 0.2 * index, 0.5, (0.0, 0.0, 70.0 if index % 2 else -70.0))
    horn(model, "horn_r", "head", (-4.4, 31.6, 1.0), (-66.0, 0.0, -22.0), 3.2, 1.5, (6.0, 0.0, 2.0), 2)
    _spikes(model, "horn_r", "horn_r_1", [((-4.4, 33.2, 1.0), (-20.0, 0.0, -25.0), 2.6),
                                          ((-4.4, 33.0, 1.0), (30.0, 0.0, 10.0), 1.9),
                                          ((-4.4, 32.8, 1.0), (-60.0, 0.0, 20.0), 1.5)], width=0.75)
    _spikes(model, "skull", "head", [((2.6, 33.0, -1.0), (-15.0, 0.0, 30.0), 2.2),
                                     ((-1.8, 33.0, 2.6), (-40.0, 0.0, -20.0), 1.7),
                                     ((3.4, 32.6, 3.2), (-55.0, 0.0, 35.0), 1.4)], width=0.7)
    _arc_bolt(model, "channel_arc_helmet", "head", (4.2, 33.6, 2.6), (4.2, 34.0, -0.8), 2, f"{tier.id}/arc/helm")


def _sentinel_helm(model: Model, tier: Tier) -> None:
    """Closed: a faceplate with a keel and a burning slit visor, a jaw guard, short heavy horns, the orb on the
    brow and a crown of energy spikes floating over the head."""
    engrave = _engrave(tier)
    face = model.bone("plate_face", "head", (0.0, 27.5, -4.7))
    for side, _ in SIDES:
        box(face, (side * 2.4, 29.45, -4.78), (3.9, 1.5, 0.9), "metal", engrave=1, seed=17 + side)
        box(face, (side * 2.4, 26.45, -4.78), (3.9, 3.6, 0.9), "metal", engrave=engrave, seed=19 + side)
        box(face, (side * 2.3, 24.85, -5.0), (3.6, 0.7, 1.0), "trim", rotation=(0.0, side * 8.0, 0.0))
    # The keel: a dragon's snout ridge down the faceplate, ending in a fanged chin.
    box(face, (0.0, 28.0, -5.55), (1.4, 5.2, 1.6), "metal", rotation=(10.0, 0.0, 0.0), engrave=1, seed=27)
    box(face, (0.0, 30.2, -5.9), (2.2, 1.0, 1.8), "trim", rotation=(14.0, 0.0, 0.0))
    box(face, (0.0, 24.7, -5.45), (1.8, 1.0, 1.3), "metal", rotation=(-20.0, 0.0, 0.0), seed=23)
    for side, tag in SIDES:
        box(face, (side * 0.8, 24.2, -5.9), (0.35, 0.8, 0.35), "trim", rotation=(0.0, 45.0, 0.0))
        brow = model.bone(f"plate_brow_{tag}", "plate_face", (side * 1.0, 29.8, -5.0))
        box(brow, (side * 2.6, 29.75, -5.3), (3.6, 0.8, 1.0), "trim", rotation=(0.0, 0.0, -side * 16.0))
    visor = model.bone("channel_visor", "plate_face", (0.0, 28.35, -5.25))
    for side, _ in SIDES:
        box(visor, (side * 2.4, 28.35, -5.0), (3.7, 0.42, 0.6), "channel")
    seat = model.bone("mount_brow", "plate_face", (0.0, 31.6, -5.2))
    arc_z(seat, (0.0, 31.6, -5.2), orb_radius(tier) + 0.1, 0.0, 360.0, 10, 0.6, 0.4, "trim", hide_inner=False)
    orb(model, "bubble", "plate_face", (0.0, 31.6, -5.45), orb_radius(tier))
    _swept_horns(model, "horn", 8.0, 2.0, 31.6, 1.2, 28.0, segments=4, curl=11.0)
    crown = model.bone("crown", "head", (0.0, 35.6, 0.0))
    arc_y(crown, (0.0, 35.6, 0.0), 4.3, 0.0, 360.0, 18, 0.4, 0.35, "trim")
    for index in range(8):
        angle = 360.0 * index / 8
        rad = math.radians(angle)
        point = (4.45 * math.cos(rad), 35.75, 4.45 * math.sin(rad))
        tall = 2.2 if index % 2 == 0 else 1.3
        spike = model.bone(f"channel_crown_{index}", "crown", point)
        box(spike, (point[0], point[1] + tall / 2.0, point[2]), (0.45, tall, 0.45), "channel",
            rotation=(0.0, 45.0, 0.0))


def _primordial_helm(model: Model, tier: Tier) -> None:
    """A dragon's skull worn as a helm: a long snout with fangs, deep sockets with burning eyes and more eyes
    along the snout, the third-eye orb, great horns sweeping back, a row of crest spikes and energy tendrils
    trailing from the back of the skull."""
    engrave = _engrave(tier)
    skull = model.bone("plate_skull", "head", (0.0, 31.0, -4.8))
    box(skull, (0.0, 31.6, -6.6), (5.6, 2.0, 4.0), "metal", rotation=(6.0, 0.0, 0.0), engrave=engrave, seed=13)
    box(skull, (0.0, 31.0, -9.6), (4.0, 1.6, 2.4), "metal", rotation=(10.0, 0.0, 0.0), engrave=1, seed=15)
    box(skull, (0.0, 30.7, -11.0), (2.8, 1.2, 1.0), "trim", rotation=(14.0, 0.0, 0.0))
    box(skull, (0.0, 32.75, -7.2), (1.2, 0.5, 5.4), "trim", rotation=(6.0, 0.0, 0.0))
    for side, tag in SIDES:
        # Nostril slits, fangs along the jaw line and the brow socket with its eye.
        box(skull, (side * 0.9, 31.3, -10.9), (0.45, 0.3, 0.3), "dark")
        for index in range(4):
            z = -5.2 - index * 1.45
            box(skull, (side * (2.55 - index * 0.25), 30.35 - index * 0.15, z), (0.38, 1.0 - index * 0.1, 0.38),
                "trim", rotation=(0.0, 45.0, 0.0))
        socket = model.bone(f"plate_socket_{tag}", "head", (side * 3.0, 31.0, -5.0))
        box(socket, (side * 3.05, 31.4, -5.25), (2.4, 2.2, 1.2), "metal", engrave=1, seed=25 + side)
        box(socket, (side * 3.05, 31.35, -5.9), (1.5, 1.2, 0.2), "dark")
        box(socket, (side * 3.3, 32.6, -5.4), (3.0, 0.6, 1.3), "trim", rotation=(0.0, 0.0, -side * 18.0))
    eyes = model.bone("eye_skull", "plate_skull", (0.0, 31.4, -6.0))
    for side, _ in SIDES:
        box(eyes, (side * 3.05, 31.35, -6.05), (1.0, 0.7, 0.2), "eye")
        for index in range(3):
            z = -7.0 - index * 1.25
            box(eyes, (side * (2.85 - index * 0.3), 31.65 - index * 0.12, z), (0.25, 0.4 - 0.05 * index,
                                                                                0.5 - 0.06 * index), "eye")
    orb(model, "bubble", "plate_skull", (0.0, 33.3, -5.6), orb_radius(tier))
    for side, tag in SIDES:
        horn(model, f"horn_{tag}", "head", (side * 3.8, 32.6, 2.0), (-62.0, 0.0, side * 26.0), 14.0, 2.1,
             (9.0, 0.0, -side * 3.0), 7)
        horn(model, f"horn_cheek_{tag}", "head", (side * 4.9, 28.6, 0.8), (-110.0, 0.0, side * 40.0), 5.0, 1.0,
             (-12.0, 0.0, 0.0), 3)
    for index in range(5):
        z = -3.2 + index * 1.9
        crystal(model, f"crystal_crest_{index}", "head", (0.0, 33.1, z), 2.4 - 0.3 * abs(index - 1.5), 0.8,
                (-25.0, 0.0, 0.0))
    for index, (x, yaw) in enumerate(((-2.4, -14.0), (0.0, 0.0), (2.4, 14.0))):
        horn(model, f"tendril_{index}", "head", (x, 27.0, 5.0), (-150.0 + abs(x) * 4.0, 0.0, yaw), 9.0 - abs(x),
             0.55, (-8.0 if index % 2 else 8.0, 0.0, yaw * 0.2), 6, "channel", taper=0.25, diamond=False)


# ---------------------------------------------------------------------------------------------------------------
# Chestplate
# ---------------------------------------------------------------------------------------------------------------

def core_radius(tier: Tier) -> float:
    """The chest reactor's orb radius, model pixels."""
    return 1.25 + 0.3 * tier.rank


def chestplate(tier: Tier) -> Model:
    """Cuirass of angular pectorals over a quilted under-suit, belly bands that breathe, a collar, the reactor in
    a ring frame with energy streams running from it, a back plate with the spine channel, and the arms; what
    grows round them differs by set (see the module's notes)."""
    r = tier.rank
    model = Model(f"{tier.id}_chestplate")
    engrave = _engrave(tier)
    body = model.bone("body", None, (0.0, 24.0, 0.0))
    box(body, (0.0, 18.0, 0.0), (8.0, 12.0, 4.0), "suit", inflate=0.45, hide=frozenset({"up", "down"}))
    heavy = 0.35 if r >= 3 else 0.0
    for side, tag in SIDES:
        plate = model.bone(f"plate_chest_{tag}", "body", (side * 0.2, 23.5, -2.6))
        box(plate, (side * 2.35, 20.3, -2.72 - heavy), (4.7, 7.2, 0.85 + heavy), "metal",
            rotation=(0.0, side * 12.0, 0.0), engrave=engrave, seed=31 + side)
        box(plate, (side * 2.4, 23.95, -2.85 - heavy), (4.8, 0.45, 0.95), "trim", rotation=(0.0, side * 12.0, 0.0))
        box(plate, (side * 4.55, 20.2, -2.0 - heavy), (0.4, 7.0, 0.9), "trim", rotation=(0.0, side * 12.0, 0.0))
        streams = model.bone(f"channel_chest_{tag}", f"plate_chest_{tag}", (side * 1.0, 20.5, -3.25))
        z = -3.2 - heavy
        strip(streams, (side * 1.9, 19.2, z), (side * 3.7, 16.9, z), 0.3, 0.3, "channel")
        if r >= 1:
            strip(streams, (side * 1.9, 22.0, z), (side * 3.8, 23.3, z), 0.24, 0.3, "channel")
        if r >= 3:
            strip(streams, (side * 2.4, 20.6, z), (side * 4.1, 20.6, z), 0.22, 0.3, "channel")
        if r in (1, 3, 4):
            pearl = model.bone(f"pearl_chest_{tag}", f"plate_chest_{tag}", (side * 2.9, 21.8, -3.2))
            box(pearl, (side * 3.0, 22.4, -3.17 - heavy), (1.6, 1.6, 0.2), "pearl",
                rotation=(0.0, side * 12.0, 45.0))
    box(body, (0.0, 19.6, -3.3 - heavy), (0.85, 8.2, 0.6), "trim")
    bands = 2 + (r >= 1) + (r >= 3)
    for index in range(bands):
        y = 15.8 - index * (4.2 / bands)
        plate = model.bone(f"plate_ab_{index}", "body", (0.0, y + 0.7, -2.4))
        width = 8.6 - index * 0.25
        box(plate, (0.0, y, -2.55), (width, 4.2 / bands + 0.1, 0.7), "metal", rotation=(-7.0, 0.0, 0.0),
            engrave=1, seed=41 + index)
        for side, _ in SIDES:
            box(plate, (side * (width / 2.0 + 0.2), y, -0.3), (0.6, 4.2 / bands, 4.2), "metal", seed=45 + index)
        box(plate, (0.0, y - 2.1 / bands, -2.95), (width - 0.6, 0.18, 0.25), "trim")
    box(body, (0.0, 12.35, 0.0), (8.9, 0.7, 4.9), "trim", hide=frozenset({"up", "down"}))
    # Back plate with the spine channel and a ridge of dorsal spikes.
    box(body, (0.0, 19.6, 2.62), (8.6, 9.0, 0.85), "metal", engrave=engrave, seed=51)
    for side, _ in SIDES:
        box(body, (side * 4.62, 19.3, 0.2), (0.85, 9.0, 4.6), "metal", engrave=1, seed=53 + side)
    box(body, (0.0, 24.0, 2.85), (8.8, 0.45, 0.95), "trim")
    spine = model.bone("channel_spine", "body", (0.0, 19.0, 3.1))
    box(spine, (0.0, 18.5, 3.1), (0.42, 9.6, 0.25), "channel")
    for index in range(3):
        y = 22.0 - index * 2.6
        box(body, (0.0, y, 3.35), (0.7, 1.3 - 0.2 * index, 0.9), "trim", rotation=(-30.0, 45.0, 0.0))
    collar = model.bone("plate_collar", "body", (0.0, 24.0, 0.0))
    arc_y(collar, (0.0, 24.7, 0.0), 3.35, -60.0, 240.0, 12, 1.4 + 0.25 * r, 0.6, "metal", engrave=1)
    arc_y(collar, (0.0, 25.5 + 0.25 * r, 0.0), 3.6, -60.0, 240.0, 12, 0.3, 0.35, "trim")
    _reactor(model, tier, heavy)
    model.bone("shield_anchor", "body", (0.0, 18.0, 0.0))
    if r == 2:
        _overload_front(model, tier)
    for side, tag in SIDES:
        _arm(model, tier, side, tag, engrave)
    (_wyvern_back, _ascension_back, _overload_back, _sentinel_back, _primordial_back)[r](model, tier)
    sites = []
    for side, tag in SIDES:
        sites += [("body", (side * 3.4, 22.6, -3.1), (75.0, 0.0, side * -20.0)),
                  ("body", (side * 4.9, 17.0, -1.0), (0.0, 0.0, side * 75.0)),
                  ("body", (side * 2.5, 16.0, 3.0), (-70.0, 0.0, 0.0)),
                  (f"plate_pauldron_{tag}_0", (side * 7.6, 24.6, 1.2), (0.0, 0.0, side * 25.0))]
    _inclusions(model, tier, "chest", sites)
    return model


def _reactor(model: Model, tier: Tier, heavy: float) -> None:
    """The chest's reactor: an orb in a ring frame, the vent the war-cry bursts from, turning rings and satellite
    orbs on the better sets."""
    r = tier.rank
    centre = (0.0, 20.4, -3.45 - heavy)
    radius = core_radius(tier)
    core = model.bone("core", "body", centre)
    arc_z(core, centre, radius + 0.15, 0.0, 360.0, 10 + 2 * r, 0.9, 0.55, "trim", hide_inner=False, seed=57)
    for corner in range(4):
        angle = 45.0 + 90.0 * corner
        rad = math.radians(angle)
        point = (centre[0] + (radius + 0.9) * math.cos(rad), centre[1] + (radius + 0.9) * math.sin(rad),
                 centre[2] - 0.1)
        box(core, point, (0.5, 1.2, 0.6), "trim", rotation=(0.0, 0.0, 90.0 - angle))
    orb(model, "orb_core", "core", (centre[0], centre[1], centre[2] - 0.35), radius)
    model.bone("chest_vent", "core", (centre[0], centre[1], centre[2] - radius - 0.8))
    if r >= 1:
        ring = model.bone("ring_core", "core", centre)
        arc_z(ring, (centre[0], centre[1], centre[2] - 0.6), radius + 0.95, 0.0, 300.0, 10 + 2 * r, 0.18, 0.16,
              "channel", hide_inner=False)
    if r >= 3:
        ring = model.bone("ring_core_outer", "core", centre)
        arc_z(ring, (centre[0], centre[1], centre[2] - 0.75), radius + 1.5, 20.0, 160.0, 7, 0.15, 0.14, "channel",
              hide_inner=False)
        arc_z(ring, (centre[0], centre[1], centre[2] - 0.75), radius + 1.5, 200.0, 340.0, 7, 0.15, 0.14,
              "channel", hide_inner=False)
    if r >= 4:
        for index in range(4):
            angle = math.radians(90.0 * index)
            point = (centre[0] + (radius + 2.4) * math.cos(angle), centre[1] + (radius + 2.4) * math.sin(angle),
                     centre[2] - 0.4)
            orb(model, f"orb_core_{index}", "core", point, 0.45)


def _wing(model: Model, tier: Tier, side: int, tag: str, *, orbs: bool) -> None:
    """A dragon wing on the back: a spar to the wrist, three fingers fanning out, membranes between them glowing
    in the set's energy. With ``orbs`` the spars are chains of linked orbs and the wing floats off the back with
    crystal shards at the finger tips; otherwise the spars are energy lines."""
    r = tier.rank
    scale = 1.0 + 0.25 * (r >= 4)
    root = (side * 1.4, 22.6, 3.6 + (1.6 if orbs else 0.0))
    wing = model.bone(f"wing_{tag}", "body", root, (-8.0, -side * 30.0, side * 6.0))

    def at(dx: float, dy: float) -> Point:
        return (root[0] + side * dx * scale, root[1] + dy * scale, root[2])

    wrist = at(7.5, 6.5)
    tips = [at(17.0, 5.0), at(15.5, -2.5), at(11.0, -7.5), at(3.0, -7.0)]
    spars = model.bone(f"channel_wing_{tag}", f"wing_{tag}", root)
    width = 0.18 if orbs else 0.5
    strip(spars, root, wrist, width + 0.15, 0.3, "channel")
    for tip in tips[:3]:
        strip(spars, wrist, tip, width, 0.25, "channel")
    membrane = model.bone(f"membrane_wing_{tag}", f"wing_{tag}", root)
    fans = 3 if orbs else 6
    for first, second in zip(tips, tips[1:]):
        span = math.hypot(first[0] - second[0], first[1] - second[1])
        for step in range(fans):
            share = (step + 0.5) / fans
            far = (first[0] + (second[0] - first[0]) * share, first[1] + (second[1] - first[1]) * share,
                   root[2] + 0.05)
            near = (wrist[0], wrist[1], root[2] + 0.05)
            width = 0.35 if orbs else span / fans * 1.15
            strip(membrane, near, far, width, 0.1, "membrane")
    if orbs:
        index = 0
        for start, end, count in [(root, wrist, 4)] + [(wrist, tip, 5) for tip in tips[:3]]:
            for step in range(1, count + 1):
                share = step / count
                point = (start[0] + (end[0] - start[0]) * share, start[1] + (end[1] - start[1]) * share,
                         root[2] + 0.1)
                orb(model, f"orb_wing_{tag}_{index}", f"wing_{tag}", point, 0.85 - 0.08 * step)
                index += 1
        for finger, tip in enumerate(tips[:3]):
            angle = math.degrees(math.atan2(tip[0] - wrist[0], tip[1] - wrist[1]))
            crystal(model, f"crystal_wing_{tag}_{finger}", f"wing_{tag}", tip, 2.6 - 0.4 * finger, 0.7,
                    (0.0, 0.0, angle))


def _wyvern_back(model: Model, tier: Tier) -> None:
    """Two small swept fins either side of the spine."""
    for side, tag in SIDES:
        fin = model.bone(f"plate_fin_{tag}", "body", (side * 1.6, 22.4, 3.2), (-25.0, 0.0, side * 30.0))
        box(fin, (side * 1.6, 23.6, 3.3), (0.4, 2.6, 1.8), "trim")
        box(fin, (side * 1.6, 23.2, 3.45), (0.2, 1.6, 0.2), "channel")


def _ascension_back(model: Model, tier: Tier) -> None:
    """Ethereal energy wings over two reactor mounts."""
    for side, tag in SIDES:
        mount = model.bone(f"mount_back_{tag}", "body", (side * 1.6, 22.3, 3.2))
        box(mount, (side * 1.6, 22.3, 3.3), (1.8, 1.8, 0.8), "trim", rotation=(0.0, 0.0, 45.0))
        _wing(model, tier, side, tag, orbs=False)


def _overload_back(model: Model, tier: Tier) -> None:
    """Plasma vents either side of the spine with jagged crystal spikes breaking out round them."""
    for side, tag in SIDES:
        vent = model.bone(f"plate_vent_{tag}", "body", (side * 2.4, 21.0, 3.1))
        box(vent, (side * 2.4, 21.0, 3.35), (2.0, 2.6, 0.9), "trim", rotation=(-15.0, 0.0, side * 10.0))
        box(vent, (side * 2.4, 21.0, 3.7), (1.2, 1.8, 0.3), "dark", rotation=(-15.0, 0.0, side * 10.0))
        glow = model.bone(f"channel_vent_{tag}", f"plate_vent_{tag}", (side * 2.4, 21.0, 3.8))
        for row in range(3):
            box(glow, (side * 2.4, 20.4 + row * 0.6, 3.86), (1.0, 0.16, 0.1), "channel",
                rotation=(-15.0, 0.0, side * 10.0))
        model.bone(f"vent_{tag}", f"plate_vent_{tag}", (side * 2.6, 21.6, 4.2))
    _spikes(model, "back", "body", [((-3.2, 23.0, 3.0), (-40.0, 0.0, -35.0), 3.4),
                                    ((-1.0, 23.6, 3.0), (-30.0, 0.0, -5.0), 2.6),
                                    ((2.8, 17.6, 3.0), (-55.0, 0.0, 40.0), 2.2),
                                    ((3.6, 23.4, 3.0), (-35.0, 0.0, 30.0), 1.6),
                                    ((-2.6, 16.0, 3.0), (-60.0, 0.0, -30.0), 1.8)], width=0.95)


def _overload_front(model: Model, tier: Tier) -> None:
    """Pieces of the breastplate cracked off and floating in front of it, lightning arcing across the gaps."""
    pieces = (((-3.1, 22.4, -4.5), (2.4, 1.8), 18.0), ((3.3, 17.6, -4.4), (2.0, 2.4), -24.0),
              ((-3.5, 16.4, -4.4), (1.8, 1.6), 40.0), ((3.0, 22.9, -4.6), (1.7, 1.4), -12.0))
    for index, (point, (width, height), roll) in enumerate(pieces):
        piece = model.bone(f"float_chest_{index}", "body", point, (0.0, 0.0, roll))
        box(piece, point, (width, height, 0.6), "metal", engrave=1, seed=211 + index)
        glow = model.bone(f"channel_crack_{index}", piece.name, point)
        # Plasma shows round the piece's edges, through the crack it left in the plate.
        box(glow, (point[0], point[1], point[2] + 0.4), (width + 0.5, height + 0.5, 0.1), "channel")
    _arc_bolt(model, "channel_arc_chest_0", "body", (-3.0, 21.8, -3.9), (-3.4, 17.3, -3.9), 3,
              f"{tier.id}/arc/chest0")
    _arc_bolt(model, "channel_arc_chest_1", "body", (1.8, 22.4, -3.9), (3.2, 18.9, -3.9), 2, f"{tier.id}/arc/chest1")


def _sentinel_back(model: Model, tier: Tier) -> None:
    """A great reactor on the back between two rising plates, and hexagonal barriers circling the body."""
    for side, tag in SIDES:
        plate = model.bone(f"plate_backrise_{tag}", "body", (side * 2.6, 23.0, 3.2), (-12.0, 0.0, side * 8.0))
        box(plate, (side * 2.8, 24.6, 3.45), (2.0, 4.2, 0.8), "metal", engrave=1, seed=171 + side)
        box(plate, (side * 3.85, 24.6, 3.45), (0.3, 4.0, 1.0), "trim")
    frame = model.bone("mount_back", "body", (0.0, 19.8, 3.3))
    arc_z(frame, (0.0, 19.8, 3.5), 2.0, 0.0, 360.0, 12, 0.9, 0.5, "trim", hide_inner=False)
    orb(model, "orb_back", "mount_back", (0.0, 19.8, 3.7), 1.8)
    orbit = model.bone("orbit_barriers", "body", (0.0, 18.0, 0.0))
    for index in range(6):
        angle = 60.0 * index + 30.0
        rad = math.radians(angle)
        point = (10.5 * math.sin(rad), 18.0 + (1.6 if index % 2 else -1.6), -10.5 * math.cos(rad))
        barrier = model.bone(f"barrier_{index}", orbit.name, point, (0.0, -angle, 0.0))
        hexagon(barrier, point, 2.2, 0.1, "film", spin=30.0)
        rim = model.bone(f"channel_barrier_{index}", f"barrier_{index}", point)
        corners = [(point[0] + 2.3 * math.sin(math.radians(60.0 * k)), point[1] + 2.3 * math.cos(math.radians(
            60.0 * k)), point[2] - 0.08) for k in range(7)]
        for first, second in zip(corners, corners[1:]):
            strip(rim, first, second, 0.16, 0.12, "channel")


def _primordial_back(model: Model, tier: Tier) -> None:
    """A layered reactor on the back, wings of linked orbs floating off it, and armour fragments and crystals in
    two tilted orbits round the body."""
    frame = model.bone("mount_back", "body", (0.0, 20.2, 3.3))
    arc_z(frame, (0.0, 20.2, 3.5), 2.2, 0.0, 360.0, 12, 0.9, 0.55, "trim", hide_inner=False)
    orb(model, "orb_back", "mount_back", (0.0, 20.2, 3.8), 1.9)
    ring = model.bone("ring_back", "mount_back", (0.0, 20.2, 3.5))
    arc_z(ring, (0.0, 20.2, 4.2), 3.1, 0.0, 360.0, 14, 0.15, 0.14, "channel", hide_inner=False)
    for side, tag in SIDES:
        _wing(model, tier, side, tag, orbs=True)
    for name, tilt, radius, height, count in (("a", (20.0, 0.0, 10.0), 11.0, 18.5, 5), ("b", (-16.0, 0.0, -14.0),
                                                                                     12.5, 20.5, 4)):
        model.bone(f"tilt_orbit_{name}", "body", (0.0, height, 0.0), tilt)
        model.bone(f"orbit_{name}", f"tilt_orbit_{name}", (0.0, height, 0.0))
        for index in range(count):
            angle = 360.0 * index / count + (0.0 if name == "a" else 45.0)
            rad = math.radians(angle)
            point = (radius * math.sin(rad), height, -radius * math.cos(rad))
            if index % 2 == 0:
                crystal(model, f"crystal_orbit_{name}_{index}", f"orbit_{name}", point, 2.2, 0.9,
                        (25.0, -angle, 35.0))
            else:
                shard = model.bone(f"shard_orbit_{name}_{index}", f"orbit_{name}", point, (0.0, -angle, 0.0))
                box(shard, point, (1.8, 2.6, 0.5), "metal", rotation=(0.0, 0.0, 30.0), engrave=1, seed=181 + index)
                box(shard, (point[0], point[1], point[2] - 0.3), (0.25, 1.8, 0.15), "channel",
                    rotation=(0.0, 0.0, 30.0))


def _pauldron_stack(model: Model, side: int, tag: str, root: str, layers: int, engrave: int,
                    size: float = 1.0) -> None:
    """The curved plates over a shoulder: the top shell, then lames each hanging lower and further out."""
    for index in range(layers):
        name = f"plate_pauldron_{tag}_{index}"
        plate = model.bone(name, root, (side * 4.2, 24.0 - index * 0.95, 0.0))
        centre = (side * 5.7, 21.9 - index * 0.95, 0.0)
        radius = (2.7 + index * 0.22) * size
        if index == 0:
            start, end = (35.0, 200.0) if side < 0 else (-20.0, 145.0)
        else:
            start, end = (115.0, 205.0) if side < 0 else (-25.0, 65.0)
        depth = (6.4 - index * 0.35) * min(size, 1.15)
        arc_z(plate, centre, radius, start, end, 6 if index == 0 else 3, depth, 1.0, "metal",
              engrave=engrave if index == 0 else 1, seed=61 + index * 7 + side)
        lip = math.radians(end if side < 0 else start)
        lip_point = (centre[0] + (radius + 0.4) * math.cos(lip), centre[1] + (radius + 0.4) * math.sin(lip), 0.0)
        box(plate, lip_point, (0.55, 0.55, depth + 0.2), "trim", rotation=(0.0, 0.0, 90.0 - math.degrees(lip)))
        if index == 0:
            for edge in (-1.0, 1.0):
                arc_z(plate, (centre[0], centre[1], edge * (depth / 2.0 + 0.12)), radius + 0.62, start + 4.0,
                      end - 4.0, 6, 0.12, 0.22, "trim", hide_inner=False)
            channel = model.bone(f"channel_pauldron_{tag}", name, centre)
            arc_z(channel, centre, radius + 0.78, start + 12.0, end - 12.0, 6, 0.4, 0.12, "channel")


def _arm(model: Model, tier: Tier, side: int, tag: str, engrave: int) -> None:
    """One arm: the pauldron as the set has it, the elbow, the vambrace (a gauntlet on the Sentinel)."""
    r = tier.rank
    root = "right_arm" if side < 0 else "left_arm"
    model.bone(root, None, (side * 5.0, 22.0, 0.0))
    if r == 0:
        _pauldron_stack(model, side, tag, root, 2, engrave, 0.86)
        orb(model, f"orb_pauldron_{tag}", f"plate_pauldron_{tag}_0", (side * 6.2, 24.4, -2.4), 0.6)
        horn(model, f"fin_pauldron_{tag}", f"plate_pauldron_{tag}_0", (side * 6.6, 24.2, 1.2),
             (-60.0, 0.0, side * 30.0), 3.6, 0.9, (8.0, 0.0, 0.0), 3)
    elif r == 1:
        _pauldron_stack(model, side, tag, root, 3, engrave, 1.08)
        _shoulder_reactor(model, tag, (side * 6.3, 25.3, 0.0), 1.15)
        _spikes(model, f"pauldron_{tag}", f"plate_pauldron_{tag}_0",
                [((side * 7.9, 23.9, z), (0.0, 0.0, side * (55.0 + 8 * abs(z))), 2.0) for z in (-2.2, 0.0, 2.2)],
                width=0.85)
        orbit = model.bone(f"orbit_pauldron_{tag}", root, (side * 6.3, 25.3, 0.0))
        for index in range(3):
            rad = math.radians(120.0 * index + 20.0)
            point = (side * 6.3 + 4.3 * math.cos(rad), 25.6 + 0.6 * (index - 1), 4.3 * math.sin(rad))
            crystal(model, f"crystal_orbit_{tag}_{index}", orbit.name, point, 1.5, 0.6,
                    (-30.0 * math.sin(rad), 0.0, 30.0 * math.cos(rad)))
    elif r == 2:
        if side < 0:
            # The right shoulder: a huge stack bristling with crystal.
            _pauldron_stack(model, side, tag, root, 4, engrave, 1.2)
            _spikes(model, f"pauldron_{tag}", f"plate_pauldron_{tag}_0",
                    [((-7.4, 25.6, -1.8), (20.0, 0.0, -30.0), 4.6), ((-8.0, 25.0, 0.6), (-10.0, 0.0, -55.0), 3.8),
                     ((-6.2, 26.1, 1.6), (-25.0, 0.0, -15.0), 3.2), ((-8.6, 23.4, -0.8), (0.0, 0.0, -80.0), 2.6),
                     ((-5.6, 26.0, -0.4), (5.0, 0.0, -5.0), 2.4)],
                    width=1.25)
        else:
            # The left shoulder: cracked apart, its pieces held floating round a singularity.
            _pauldron_stack(model, side, tag, root, 1, engrave)
            orb(model, f"orb_pauldron_{tag}", root, (6.4, 25.1, 0.0), 1.1)
            for index, (dx, dy, dz, roll) in enumerate(((0.4, 2.4, -2.2, -20.0), (2.6, 1.4, 0.2, -55.0),
                                                        (0.2, 2.8, 2.0, -10.0))):
                point = (6.4 + dx, 25.1 + dy, dz)
                piece = model.bone(f"float_pauldron_{tag}_{index}", root, point, (0.0, 0.0, roll))
                box(piece, point, (3.0, 1.0, 2.4), "metal", engrave=1, seed=191 + index)
                glow = model.bone(f"channel_crack_pauldron_{index}", piece.name, point)
                box(glow, (point[0], point[1] - 0.55, point[2]), (2.2, 0.12, 1.5), "channel")
            _arc_bolt(model, "channel_arc_pauldron", root, (6.0, 26.6, -1.6), (8.6, 26.0, -1.6), 2,
                      f"{tier.id}/arc/pauldron")
    elif r == 3:
        _pauldron_stack(model, side, tag, root, 4, engrave, 1.18)
        tower = model.bone(f"plate_tower_{tag}", f"plate_pauldron_{tag}_0", (side * 7.6, 25.2, 0.0),
                           (0.0, 0.0, side * 8.0))
        for z in (-2.3, 0.0, 2.3):
            tall = 5.2 if z == 0.0 else 3.8
            box(tower, (side * 8.0, 24.8 + tall / 2.0, z), (0.9, tall, 2.1), "metal", engrave=1, seed=201)
            box(tower, (side * 8.0, 24.8 + tall + 0.2, z), (1.1, 0.4, 2.3), "trim")
            box(tower, (side * 7.5, 24.8 + tall * 0.5, z), (0.12, tall * 0.7, 0.3), "channel")
        _shoulder_reactor(model, tag, (side * 8.2, 23.6, 0.0), 1.3)
    else:
        _pauldron_stack(model, side, tag, root, 3, engrave, 1.15)
        _shoulder_reactor(model, tag, (side * 6.5, 25.4, -2.3), 0.95)
        # Shoulders like dragon wings: spikes fanning up and out, crowned with crystals.
        for index, (lean, length) in enumerate(((20.0, 6.0), (42.0, 7.5), (64.0, 6.2))):
            horn(model, f"spike_pauldron_{tag}_{index}", f"plate_pauldron_{tag}_0", (side * 6.8, 25.0, 1.0 - index),
                 (-15.0, 0.0, side * lean), length, 1.0, (0.0, 0.0, -side * 6.0), 4)
        for index in range(5):
            rad = math.radians(20.0 + 35.0 * index)
            point = (side * (6.2 + 2.0 * math.cos(rad)), 25.6, 2.0 * math.sin(rad) - 0.4)
            crystal(model, f"crystal_crown_{tag}_{index}", f"plate_pauldron_{tag}_0", point,
                    1.6 + 0.5 * (index % 2), 0.6, (0.0, 0.0, side * 15.0))
    x = side * 6.0
    for face_z in (-1.0, 1.0):
        box(model.get(root), (x, 18.0, face_z * 2.55), (4.6, 1.5, 0.6), "metal", engrave=1, seed=71)
    box(model.get(root), (side * 8.55, 18.0, 0.0), (0.6, 1.5, 4.6), "metal", seed=72)
    box(model.get(root), (x, 18.0, -2.9), (4.4, 0.25, 0.22), "trim")
    if r == 0:
        # A soap bubble shielding the elbow.
        orb(model, f"orb_elbow_{tag}", root, (x, 16.6, 2.9), 1.05)
    else:
        elbow = model.bone(f"plate_elbow_{tag}", root, (x, 16.8, 2.5))
        box(elbow, (x, 16.3, 2.75), (3.6, 2.0, 0.8), "metal", rotation=(18.0, 0.0, 0.0), engrave=1, seed=73)
        box(elbow, (x, 16.0, 3.35), (0.5, 2.2, 0.6), "trim", rotation=(28.0, 0.0, 0.0))
    gauntlet = 0.45 if r >= 3 else 0.0
    brace = model.bone(f"plate_vambrace_{tag}", root, (x, 16.0, 0.0))
    box(brace, (x, 13.9, -2.55 - gauntlet / 2), (4.5 + gauntlet, 3.9, 0.7 + gauntlet), "metal", engrave=engrave,
        seed=75 + side)
    box(brace, (side * (8.55 + gauntlet / 2), 13.9, 0.0), (0.7 + gauntlet, 3.9, 4.5 + gauntlet), "metal",
        engrave=1, seed=77 + side)
    box(brace, (x, 13.9, 2.55 + gauntlet / 2), (4.5 + gauntlet, 3.9, 0.7 + gauntlet), "metal", seed=79)
    box(brace, (side * 3.45, 13.9, 0.0), (0.5, 3.9, 4.5), "metal", seed=81)
    box(brace, (x, 12.25, 0.0), (5.4 + gauntlet, 0.55, 5.4 + gauntlet), "trim", hide=frozenset({"up"}))
    box(brace, (x, 15.85, 0.0), (5.1 + gauntlet, 0.3, 5.1 + gauntlet), "trim", hide=frozenset({"down"}))
    # A row of scale-spikes down the outside of the forearm.
    for index in range(2 + (r >= 2)):
        y = 15.2 - index * 1.2
        box(brace, (side * (9.0 + gauntlet), y, 0.0), (0.6, 0.9, 0.6), "trim", rotation=(0.0, 45.0, side * -20.0))
    channel = model.bone(f"channel_vambrace_{tag}", f"plate_vambrace_{tag}", (x, 14.0, -2.95))
    box(channel, (x, 14.0, -2.93 - gauntlet), (0.3, 2.8, 0.16), "channel")
    if r >= 3:
        knuckles = model.bone(f"plate_knuckle_{tag}", root, (x, 12.0, -2.4))
        box(knuckles, (x, 11.6, -2.75), (4.8, 1.2, 0.9), "metal", engrave=1, seed=83)
        for finger in range(3):
            box(knuckles, (x + side * (finger - 1) * 1.4, 11.6, -3.3), (0.5, 0.5, 0.6), "trim",
                rotation=(0.0, 45.0, 0.0))


def _shoulder_reactor(model: Model, tag: str, centre: Point, radius: float) -> None:
    """An orb reactor seated on the shoulder in a ring of trim."""
    seat = model.bone(f"mount_pauldron_{tag}", f"plate_pauldron_{tag}_0", centre)
    arc_y(seat, (centre[0], centre[1] - radius * 0.7, centre[2]), radius * 0.9, 0.0, 360.0, 10, 0.5, 0.4, "trim")
    orb(model, f"orb_pauldron_{tag}", f"mount_pauldron_{tag}", centre, radius)


# ---------------------------------------------------------------------------------------------------------------
# Leggings
# ---------------------------------------------------------------------------------------------------------------

def leggings(tier: Tier) -> Model:
    """A belt with an orb buckle and tassets that swing as the wearer walks, thigh plates with channels and knee
    guards: soap-film shields on the Wyvern, crystal on the Ascension, cracked and floating on the Overload, with
    reactors on the Sentinel and the Primordial."""
    r = tier.rank
    model = Model(f"{tier.id}_leggings")
    engrave = _engrave(tier)
    body = model.bone("body", None, (0.0, 24.0, 0.0))
    box(body, (0.0, 12.35, -2.6), (8.8, 1.7, 0.8), "metal", engrave=1, seed=91)
    box(body, (0.0, 12.35, 2.6), (8.8, 1.7, 0.8), "metal", seed=92)
    for side, _ in SIDES:
        box(body, (side * 4.6, 12.35, 0.0), (0.8, 1.7, 5.9), "metal", seed=93)
    for y in (13.25, 11.45):
        box(body, (0.0, y, 0.0), (9.3, 0.22, 6.3), "trim", hide=frozenset({"up", "down"}))
    buckle = model.bone("buckle", "body", (0.0, 12.35, -3.1))
    arc_z(buckle, (0.0, 12.35, -3.1), 1.0 + 0.1 * r, 0.0, 360.0, 8, 0.5, 0.4, "trim", hide_inner=False)
    orb(model, "orb_buckle", "buckle", (0.0, 12.35, -3.35), 0.8 + 0.1 * r)
    tassets = [("fr", -2.3, -3.0, 0.0), ("fl", 2.3, -3.0, 0.0)]
    if r >= 1:
        tassets += [("sr", -4.8, -0.2, 90.0), ("sl", 4.8, -0.2, -90.0)]
    if r >= 3:
        tassets += [("br", -2.2, 3.05, 180.0), ("bl", 2.2, 3.05, 180.0)]
    for tag, x, z, yaw in tassets:
        plate = model.bone(f"plate_tasset_{tag}", "body", (x, 11.4, z), (0.0, yaw, 0.0))
        length = 4.0 + 0.35 * r
        box(plate, (x, 11.4 - length / 2.0, z - 0.1), (3.2, length, 0.6), "metal", rotation=(-9.0, 0.0, 0.0),
            engrave=engrave, seed=101 + int(x * 10))
        # A notched dragon-scale hem.
        for notch in (-1.0, 0.0, 1.0):
            box(plate, (x + notch, 11.4 - length - 0.1 + 0.25 * abs(notch), z - 0.42), (0.75, 0.75, 0.45), "trim",
                rotation=(-9.0, 0.0, 45.0))
        if r >= 1:
            channel = model.bone(f"channel_tasset_{tag}", f"plate_tasset_{tag}", (x, 11.0, z - 0.6))
            box(channel, (x, 11.4 - length * 0.5, z - 0.5), (0.22, length * 0.6, 0.16), "channel",
                rotation=(-9.0, 0.0, 0.0))
        if r == 4 and tag in ("fr", "fl"):
            crystal(model, f"crystal_tasset_{tag}", f"plate_tasset_{tag}", (x + (1.4 if x > 0 else -1.4), 9.0,
                                                                           z - 0.3), 1.6, 0.6,
                    (0.0, 0.0, 70.0 if x > 0 else -70.0))
    for side, tag in SIDES:
        _leg(model, tier, side, tag, engrave)
    sites = []
    for side, tag in SIDES:
        sites += [(f"plate_cuisse_{tag}", (side * 4.7, 9.6, 0.8), (0.0, 0.0, side * 75.0)),
                  (f"plate_cuisse_{tag}", (side * 2.6, 10.6, -2.95), (75.0, 0.0, side * -15.0)),
                  ("body", (side * 3.2, 12.6, 3.05), (-70.0, 0.0, 0.0)),
                  (f"plate_knee_{tag}", (side * 3.3, 6.4, -2.9), (70.0, 0.0, side * 30.0))]
    _inclusions(model, tier, "legs", sites)
    return model


def _leg(model: Model, tier: Tier, side: int, tag: str, engrave: int) -> None:
    """One leg of the leggings: suit, thigh plate with its channel, knee guard."""
    r = tier.rank
    root = "right_leg" if side < 0 else "left_leg"
    leg = model.bone(root, None, (side * 1.9, 12.0, 0.0))
    x = side * 1.9
    box(leg, (x, 6.0, 0.0), (4.0, 12.0, 4.0), "suit", inflate=0.3, hide=frozenset({"up", "down"}))
    thigh = model.bone(f"plate_cuisse_{tag}", root, (x, 11.0, -2.4))
    box(thigh, (x, 8.6, -2.55), (4.4, 5.8, 0.7), "metal", engrave=engrave, seed=121 + side)
    box(thigh, (side * 4.33, 8.6, 0.0), (0.7, 5.8, 4.4), "metal", engrave=1, seed=123 + side)
    box(thigh, (x, 11.4, -2.85), (4.6, 0.35, 0.45), "trim")
    box(thigh, (x, 5.85, -2.75), (4.2, 0.3, 0.45), "trim")
    if r >= 3:
        box(thigh, (x, 9.4, -3.1), (3.6, 3.0, 0.5), "metal", rotation=(-6.0, 0.0, 0.0), engrave=1, seed=125)
    channel = model.bone(f"channel_thigh_{tag}", f"plate_cuisse_{tag}", (x, 8.6, -2.95))
    box(channel, (x + side * 0.9, 8.6, -2.95 - (0.5 if r >= 3 else 0.0)), (0.28, 4.6, 0.2), "channel")
    if r >= 1:
        box(channel, (side * 4.73, 8.6, -0.6), (0.18, 4.2, 0.26), "channel")
    if r == 2 and side > 0:
        # The left knee is broken loose: its pieces float round a spark of plasma.
        knee = model.bone(f"plate_knee_{tag}", root, (x, 6.4, -2.6))
        box(knee, (x, 5.0, -2.75), (3.6, 1.2, 0.8), "metal", engrave=1, seed=131)
        for index, (dx, dy, roll) in enumerate(((-1.1, 6.6, 15.0), (1.2, 6.3, -20.0))):
            point = (x + dx, dy, -3.5)
            piece = model.bone(f"float_knee_{tag}_{index}", root, point, (0.0, 0.0, roll))
            box(piece, point, (1.8, 1.4, 0.7), "metal", engrave=1, seed=133 + index)
        _arc_bolt(model, "channel_arc_knee", root, (x - 1.1, 6.0, -3.7), (x + 1.2, 5.7, -3.7), 2,
                  f"{tier.id}/arc/knee")
        return
    knee = model.bone(f"plate_knee_{tag}", root, (x, 6.4, -2.6))
    box(knee, (x, 5.4, -2.85), (3.8, 2.6, 0.9), "metal", engrave=1, seed=131)
    box(knee, (x, 5.4, -3.35), (2.6, 1.8, 0.5), "metal", rotation=(0.0, 0.0, 45.0), seed=133)
    if r >= 1:
        box(knee, (side * 3.95, 5.6, -1.4), (0.5, 2.2, 2.6), "metal", rotation=(0.0, side * 20.0, 0.0), seed=135)
    if r == 0:
        # A soap bubble shielding the knee.
        orb(model, f"orb_knee_{tag}", f"plate_knee_{tag}", (x, 5.4, -3.75), 1.0)
    elif r in (1, 2):
        crystal(model, f"crystal_knee_{tag}", f"plate_knee_{tag}", (x, 5.4, -3.7), 1.1 + 0.2 * r, 0.95,
                (90.0, 0.0, 0.0))
        if r == 2:
            _spikes(model, f"thigh_{tag}", f"plate_cuisse_{tag}",
                    [((side * 4.5, 10.0, -1.0), (0.0, 0.0, side * 70.0), 3.0),
                     ((side * 4.5, 8.4, 0.6), (20.0, 0.0, side * 85.0), 2.2)], width=1.0)
    else:
        orb(model, f"orb_knee_{tag}", f"plate_knee_{tag}", (x, 5.4, -3.85), 0.75 + 0.1 * (r - 3))


# ---------------------------------------------------------------------------------------------------------------
# Boots
# ---------------------------------------------------------------------------------------------------------------

def boots(tier: Tier) -> Model:
    """Greaves and clawed sabatons: shin plates, an ankle ring with an orb, a toe of overlapping plates ending in
    three talons, a heel spur from the Ascension on, jagged crystals on the Overload, a heavy guard on the
    Sentinel and fins like folded wings on the Primordial."""
    r = tier.rank
    model = Model(f"{tier.id}_boots")
    engrave = _engrave(tier)
    for side, tag in SIDES:
        root = "right_leg" if side < 0 else "left_leg"
        leg = model.bone(root, None, (side * 1.9, 12.0, 0.0))
        x = side * 1.9
        box(leg, (x, 2.4, 0.0), (4.0, 4.8, 4.0), "suit", inflate=0.55, hide=frozenset({"up", "down"}))
        greave = model.bone(f"plate_greave_{tag}", root, (x, 5.0, -2.5))
        tall = 4.0 + (1.2 if r >= 3 else 0.0)
        box(greave, (x, 1.3 + tall / 2.0, -2.6), (4.4, tall, 0.75), "metal", engrave=engrave, seed=141 + side)
        box(greave, (side * 4.35, 3.1, 0.0), (0.75, 3.8, 4.4), "metal", engrave=1, seed=143 + side)
        box(greave, (x, 3.1, 2.6), (4.4, 3.8, 0.75), "metal", seed=145)
        box(greave, (-side * 0.55, 3.1, 0.0), (0.6, 3.8, 4.2), "metal", seed=147)
        box(greave, (x, 1.3 + tall + 0.15, 0.0), (4.9, 0.35, 5.6), "trim", hide=frozenset({"down"}))
        if r >= 3:
            box(greave, (x, 3.4, -3.15), (3.0, 3.0, 0.5), "metal", rotation=(0.0, 0.0, 45.0), engrave=1, seed=149)
        channel = model.bone(f"channel_shin_{tag}", f"plate_greave_{tag}", (x, 3.4, -3.0))
        box(channel, (x, 3.6, -3.02 - (0.5 if r >= 3 else 0.0)), (0.28, 2.8, 0.18), "channel")
        ring = model.bone(f"ankle_{tag}", root, (x, 1.6, 0.0))
        box(ring, (x, 1.55, 0.0), (5.0, 0.55, 5.0), "trim", hide=frozenset({"up", "down"}))
        orb(model, f"orb_ankle_{tag}", f"ankle_{tag}", (side * 4.55, 1.9, 0.0), 0.55 + 0.06 * r)
        foot = model.bone(f"sabaton_{tag}", root, (x, 1.0, -1.0))
        box(foot, (x, 0.75, -0.2), (4.6, 1.5, 4.9), "metal", engrave=1, seed=151)
        for index in range(2 + (r >= 2)):
            z = -2.55 - index * 0.75
            box(foot, (x, 1.15 - index * 0.28, z), (4.4 - index * 0.5, 1.2 - index * 0.25, 1.35), "metal",
                rotation=(-12.0 - index * 6.0, 0.0, 0.0), seed=153 + index)
            box(foot, (x, 1.75 - index * 0.32, z - 0.15), (4.5 - index * 0.5, 0.18, 0.5), "trim",
                rotation=(-12.0 - index * 6.0, 0.0, 0.0))
        box(foot, (x, 0.15, -0.9), (4.7, 0.3, 6.3), "dark", hide=frozenset({"down"}))
        toe = -3.3 - 0.75 * (r >= 2)
        for claw, offset in enumerate((-1.3, 0.0, 1.3)):
            horn(model, f"claw_{tag}_{claw}", f"sabaton_{tag}", (x + offset, 1.1, toe), (82.0, 0.0, 0.0),
                 2.0 + 0.2 * r - 0.25 * abs(offset), 0.75, (32.0, 0.0, 0.0), 3, taper=0.2)
        if r >= 1:
            spur = model.bone(f"spur_{tag}", f"sabaton_{tag}", (x, 1.0, 2.5), (-30.0, 0.0, 0.0))
            box(spur, (x, 1.0, 3.3), (0.5, 0.5, 1.8 + 0.3 * r), "trim", rotation=(0.0, 0.0, 45.0))
        if r == 2 and side < 0:
            _spikes(model, f"greave_{tag}", f"plate_greave_{tag}",
                    [((-4.6, 4.2, -0.6), (0.0, 0.0, -75.0), 2.8), ((-4.6, 2.6, 1.2), (-25.0, 0.0, -80.0), 2.0),
                     ((-2.8, 5.2, -2.9), (60.0, 0.0, -20.0), 2.0)], width=0.95)
        if r == 2 and side > 0:
            point = (x + 0.8, 6.4, -3.4)
            piece = model.bone(f"float_shin_{tag}", root, point, (0.0, 0.0, -25.0))
            box(piece, point, (2.0, 1.2, 0.7), "metal", engrave=1, seed=163)
        if r >= 4:
            fin = model.bone(f"plate_fin_{tag}", f"ankle_{tag}", (side * 2.4, 1.8, 1.0), (0.0, 0.0, side * 10.0))
            for index, (lean, length) in enumerate(((25.0, 4.2), (45.0, 3.4), (65.0, 2.6))):
                horn(model, f"fin_{tag}_{index}", fin.name, (side * 4.4, 2.4, 1.6 - index * 0.6),
                     (-lean, 0.0, side * 20.0), length, 0.7, (-6.0, 0.0, 0.0), 3)
            crystal(model, f"crystal_ankle_{tag}", f"ankle_{tag}", (side * 4.5, 1.2, -1.8), 1.4, 0.7,
                    (0.0, 0.0, side * 80.0))
    sites = []
    for side, tag in SIDES:
        sites += [(f"plate_greave_{tag}", (side * 4.75, 3.6, 1.2), (0.0, 0.0, side * 75.0)),
                  (f"plate_greave_{tag}", (side * 2.8, 4.6, -3.0), (75.0, 0.0, side * 20.0)),
                  (f"sabaton_{tag}", (side * 2.6, 1.6, -0.5), (20.0, 0.0, side * 40.0))]
    _inclusions(model, tier, "boots", sites)
    return model
