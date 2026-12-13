"""The four pieces of a summoner set, built for its rank: every rank keeps what the one below has and adds more
plates, trim, crystals, channels and moving parts. Coordinates are Bedrock file space (pixels, y up, ground 0,
facing -z); the root bones carry the player's part names so the armour hangs on the wearer's body.

Bone names say what a bone is, so materials, springs and effects find it by pattern:
``plate_*`` (moving plates), ``channel_*`` (glowing energy channels), ``crystal_*`` (crystal), ``pearl_*``
(mother-of-pearl inlays), ``glow_*`` (glowing gems), ``inclusion_*`` (small crystals growing from the plates),
``mount_*`` (what holds a turning crystal), ``bubble`` (the hat's bubble), ``shield_anchor`` and ``chest_vent``
(where effects start).
"""

from __future__ import annotations

import math
import random

from .geometry import Model, arc_y, arc_z, box, crystal, strip
from .palette import Tier

#: How many inclusion crystals each rank grows on each piece.
INCLUSIONS = (0, 2, 3, 5, 6)
SIDES = ((-1, "r"), (1, "l"))


def _inclusions(model: Model, tier: Tier, piece: str, sites: list[tuple[str, tuple[float, float, float],
                                                                        tuple[float, float, float]]]) -> None:
    """Grows the rank's inclusion crystals at random among ``sites`` (parent bone, point, outward tilt)."""
    rng = random.Random(f"{tier.id}/{piece}/inclusions")
    count = min(INCLUSIONS[tier.rank], len(sites))
    for index, (parent, point, tilt) in enumerate(rng.sample(sites, count)):
        jitter = (tilt[0] + rng.uniform(-22, 22), rng.uniform(0, 90), tilt[2] + rng.uniform(-22, 22))
        length = rng.uniform(0.9, 1.4) + 0.1 * tier.rank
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


# ---------------------------------------------------------------------------------------------------------------
# Helmet
# ---------------------------------------------------------------------------------------------------------------

def bubble_radius(tier: Tier) -> float:
    """The hat bubble's radius, model pixels: big from the start, bigger with every set."""
    return 5.4 + 0.45 * tier.rank


def helmet(tier: Tier) -> Model:
    """The helm: an open-faced cap with brow band, cheek guards and neck plates, and on top the great bubble in a
    frame of prongs (a halo ring from the fourth set, a crown on the fifth)."""
    r = tier.rank
    model = Model(f"{tier.id}_helmet")
    head = model.bone("head", None, (0.0, 24.0, 0.0))
    engrave = 1 + (r >= 2) + (r >= 4)
    # The cap: top, sides, back and a brow plate; the face stays open.
    box(head, (0.0, 32.45, 0.0), (9.2, 0.9, 9.2), "metal", hide=frozenset({"down"}), engrave=engrave)
    for side, _ in SIDES:
        box(head, (side * 4.62, 29.6, 0.3), (0.85, 6.0, 8.8), "metal", engrave=engrave, seed=3 + side)
    box(head, (0.0, 28.9, 4.62), (9.2, 7.4, 0.85), "metal", engrave=engrave, seed=7)
    box(head, (0.0, 31.0, -4.62), (9.2, 2.1, 0.85), "metal", engrave=engrave, seed=9)
    box(head, (0.0, 29.95, -5.08), (9.6, 0.55, 0.35), "trim")
    box(head, (0.0, 32.95, 0.0), (9.6, 0.3, 9.6), "trim", hide=frozenset({"down"}))
    if r >= 1:
        for side, tag in SIDES:
            guard = model.bone(f"plate_cheek_{tag}", "head", (side * 4.6, 29.6, -1.0), (0.0, -side * 10.0, 0.0))
            box(guard, (side * 4.95, 27.4, -2.3), (0.7, 3.6, 3.8), "metal", engrave=engrave, seed=11 + side)
            box(guard, (side * 5.25, 27.4, -2.3), (0.2, 3.2, 3.4), "trim")
            channel = model.bone(f"channel_cheek_{tag}", f"plate_cheek_{tag}", (side * 5.3, 27.4, -2.3))
            box(channel, (side * 5.38, 27.4, -2.3), (0.12, 2.4, 0.35), "channel")
        for index in range(1 + (r >= 3)):
            plate = model.bone(f"plate_neck_{index}", "head", (0.0, 25.4 - index * 1.15, 4.9))
            box(plate, (0.0, 24.9 - index * 1.15, 5.05 + index * 0.25), (8.6 - index * 0.6, 1.3, 0.7), "metal",
                rotation=(-14.0, 0.0, 0.0), engrave=1, seed=21 + index)
    crystal(model, "crystal_brow", "head", (0.0, 30.9, -5.15), 1.2 + 0.15 * r, 1.0 + 0.1 * r, (90.0, 0.0, 0.0))
    if r >= 2:
        box(head, (0.0, 33.25, 0.0), (0.7, 0.5, 9.8), "trim")
        for side, _ in SIDES:
            box(head, (side * 2.6, 32.35, -5.05), (2.4, 0.5, 0.35), "trim", rotation=(0.0, 0.0, side * -18.0))
    # The bubble's seat, the bubble, its prongs.
    radius = bubble_radius(tier)
    centre_y = 33.4 + radius * 0.82
    seat = model.bone("frame_seat", "head", (0.0, 33.2, 0.0))
    arc_y(seat, (0.0, 33.5, 0.0), 3.4, 0.0, 360.0, 14, 1.0, 0.8, "trim", engrave=1)
    arc_y(seat, (0.0, 34.1, 0.0), 3.9 + 0.1 * r, 0.0, 360.0, 16, 0.35, 0.45, "metal")
    bubble = model.bone("bubble", "head", (0.0, centre_y, 0.0))
    box(bubble, (0.0, centre_y, 0.0), (radius * 2.0, radius * 2.0, radius * 2.0), "bubble")
    prongs = (2, 3, 3, 4, 4)[r]
    for index in range(prongs):
        angle = 360.0 * index / prongs + (45.0 if prongs == 2 else 0.0) + 90.0 / prongs
        prong = model.bone(f"frame_prong_{index}", "frame_seat", (0.0, centre_y, 0.0), (0.0, angle, 0.0))
        tip = 4.0 + 5.0 * r
        arc_z(prong, (0.0, centre_y, 0.0), radius + 0.15, -64.0, tip, 4 + r, 0.75, 0.55, "trim",
              hide_inner=False)
        rad = math.radians(tip)
        base = ((radius + 0.5) * math.cos(rad), centre_y + (radius + 0.5) * math.sin(rad), 0.0)
        crystal(model, f"crystal_prong_{index}", f"frame_prong_{index}", base, 1.4 + 0.25 * r, 0.75 + 0.06 * r,
                (0.0, 0.0, 90.0 - tip))
    if r >= 3:
        halo_y = centre_y - radius * 0.35
        halo_radius = radius * 0.94 + 0.55
        halo = model.bone("frame_halo", "head", (0.0, halo_y, 0.0))
        arc_y(halo, (0.0, halo_y, 0.0), halo_radius, 0.0, 360.0, 28, 0.4, 0.35, "trim")
        channel = model.bone("channel_halo", "frame_halo", (0.0, halo_y, 0.0))
        arc_y(channel, (0.0, halo_y + 0.26, 0.0), halo_radius + 0.02, 0.0, 360.0, 28, 0.1, 0.28, "channel")
    if r >= 4:
        # The crown: a circlet of spires round the bubble's seat, the bubble rising out of it.
        crown_y = 33.9
        crown = model.bone("frame_crown", "head", (0.0, crown_y, 0.0))
        arc_y(crown, (0.0, crown_y, 0.0), 4.7, 0.0, 360.0, 20, 1.0, 0.6, "trim", engrave=1)
        for index in range(8):
            angle = 360.0 * index / 8 + 22.5
            rad = math.radians(angle)
            point = (5.05 * math.cos(rad), crown_y + 0.4, 5.05 * math.sin(rad))
            tall = 2.2 if index % 2 == 0 else 1.3
            spire = model.bone(f"frame_spire_{index}", "frame_crown", point, (0.0, 0.0, 0.0))
            outward = (math.cos(rad) * 28.0, math.sin(rad) * 28.0)
            spire.rotation = (-outward[1], 0.0, outward[0])
            box(spire, (point[0], point[1] + tall / 2.0, point[2]), (0.55, tall, 0.55), "trim",
                rotation=(0.0, 45.0, 0.0))
            if index % 2 == 0:
                crystal(model, f"crystal_spire_{index}", f"frame_spire_{index}",
                        (point[0], point[1] + tall, point[2]), 1.2, 0.7)
    sites = []
    for side, _ in SIDES:
        for height in (27.0, 29.0, 31.0):
            sites.append(("head", (side * 5.05, height, 1.5), (0.0, 0.0, -side * 70.0)))
    for x in (-3.0, 0.0, 3.0):
        sites.append(("head", (x, 27.5, 5.05), (-70.0, 0.0, 0.0)))
    _inclusions(model, tier, "helmet", sites)
    return model


# ---------------------------------------------------------------------------------------------------------------
# Chestplate
# ---------------------------------------------------------------------------------------------------------------

def chestplate(tier: Tier) -> Model:
    """Cuirass with angled pectoral plates over a quilted under-suit, segmented belly bands that breathe, a collar,
    a crystal core with the shield anchor behind it, a back plate with a spine channel and turning crystals, and
    on each arm a stack of curved pauldron plates, an arm band, an elbow cop and a vambrace."""
    r = tier.rank
    model = Model(f"{tier.id}_chestplate")
    engrave = 1 + (r >= 2) + (r >= 4)
    body = model.bone("body", None, (0.0, 24.0, 0.0))
    box(body, (0.0, 18.0, 0.0), (8.0, 12.0, 4.0), "suit", inflate=0.45, hide=frozenset({"up", "down"}))
    # Pectoral plates meeting at the sternum.
    for side, tag in SIDES:
        plate = model.bone(f"plate_chest_{tag}", "body", (side * 0.2, 23.5, -2.6))
        box(plate, (side * 2.35, 20.3, -2.72), (4.7, 7.2, 0.85), "metal", rotation=(0.0, side * 12.0, 0.0),
            engrave=engrave, seed=31 + side)
        box(plate, (side * 2.4, 23.95, -2.85), (4.8, 0.45, 0.95), "trim", rotation=(0.0, side * 12.0, 0.0))
        box(plate, (side * 4.55, 20.2, -2.0), (0.4, 7.0, 0.9), "trim", rotation=(0.0, side * 12.0, 0.0))
        channel = model.bone(f"channel_chest_{tag}", f"plate_chest_{tag}", (side * 1.0, 20.5, -3.25))
        strip(channel, (side * 1.15, 19.6, -3.2), (side * 3.55, 16.9, -3.2), 0.32, 0.3, "channel")
        if r >= 2:
            strip(channel, (side * 1.0, 22.3, -3.2), (side * 3.7, 23.2, -3.2), 0.26, 0.3, "channel")
        if r >= 2:
            pearl = model.bone(f"pearl_chest_{tag}", f"plate_chest_{tag}", (side * 2.6, 21.8, -3.2))
            box(pearl, (side * 2.7, 21.6, -3.17), (2.2, 2.2, 0.2), "pearl", rotation=(0.0, side * 12.0, 45.0))
    box(body, (0.0, 19.6, -3.3), (0.85, 8.2, 0.6), "trim")
    # Belly bands.
    bands = 2 + (r >= 2)
    for index in range(bands):
        y = 15.6 - index * 1.45
        plate = model.bone(f"plate_ab_{index}", "body", (0.0, y + 0.7, -2.4))
        width = 8.6 - index * 0.25
        box(plate, (0.0, y, -2.55), (width, 1.5, 0.7), "metal", rotation=(-7.0, 0.0, 0.0), engrave=1,
            seed=41 + index)
        for side, _ in SIDES:
            box(plate, (side * (width / 2.0 + 0.2), y, -0.3), (0.6, 1.4, 4.2), "metal", seed=45 + index)
        box(plate, (0.0, y - 0.72, -2.95), (width - 0.6, 0.18, 0.25), "trim")
        if r >= 1:
            channel = model.bone(f"channel_ab_{index}", f"plate_ab_{index}", (0.0, y + 0.45, -2.95))
            box(channel, (0.0, y + 0.45, -2.93), (width * 0.62, 0.16, 0.22), "channel")
    box(body, (0.0, 12.35, 0.0), (8.9, 0.7, 4.9), "trim", hide=frozenset({"up", "down"}))
    # Back plate with the spine channel.
    box(body, (0.0, 19.6, 2.62), (8.6, 9.0, 0.85), "metal", engrave=engrave, seed=51)
    for side, _ in SIDES:
        box(body, (side * 4.62, 19.3, 0.2), (0.85, 9.0, 4.6), "metal", engrave=1, seed=53 + side)
    box(body, (0.0, 24.0, 2.85), (8.8, 0.45, 0.95), "trim")
    spine = model.bone("channel_spine", "body", (0.0, 19.0, 3.1))
    box(spine, (0.0, 18.5, 3.1), (0.42, 9.6, 0.25), "channel")
    if r >= 3:
        for side, _ in SIDES:
            strip(spine, (side * 0.3, 21.0, 3.1), (side * 3.4, 23.2, 3.1), 0.26, 0.24, "channel")
            strip(spine, (side * 0.3, 16.0, 3.1), (side * 3.0, 14.4, 3.1), 0.22, 0.24, "channel")
    # Collar.
    collar = model.bone("plate_collar", "body", (0.0, 24.0, 0.0))
    arc_y(collar, (0.0, 24.7, 0.0), 3.35, -60.0, 240.0, 12, 1.4 + 0.25 * r, 0.6, "metal", engrave=1)
    arc_y(collar, (0.0, 25.5 + 0.25 * r, 0.0), 3.6, -60.0, 240.0, 12, 0.3, 0.35, "trim")
    if r >= 2:
        upper = model.bone("plate_collar_upper", "plate_collar", (0.0, 25.5, 0.0))
        arc_y(upper, (0.0, 26.0 + 0.2 * r, 0.25), 3.85, -40.0, 220.0, 12, 1.0, 0.45, "metal", engrave=1)
    # The core: a crystal set in a diamond frame, the vent for summoning bubbles, the shield's anchor.
    core = model.bone("core", "body", (0.0, 20.6, -3.4))
    # A diamond frame of four bars round the core crystal.
    for corner in range(4):
        angle = 45.0 + 90.0 * corner
        rad = math.radians(angle)
        box(core, (0.85 * math.cos(rad), 20.6 + 0.85 * math.sin(rad), -3.42), (0.35, 2.4, 0.5), "trim",
            rotation=(0.0, 0.0, -angle))
    crystal(model, "crystal_core", "core", (0.0, 20.6, -3.55), 1.5 + 0.2 * r, 1.4 + 0.12 * r, (90.0, 0.0, 0.0))
    model.bone("chest_vent", "core", (0.0, 20.6, -4.6))
    model.bone("shield_anchor", "body", (0.0, 18.0, 0.0))
    # Turning crystals on the back.
    backs = (0, 0, 2, 3, 5)[r]
    layout = [(-2.3, 21.6, -28.0), (2.3, 21.6, 28.0), (0.0, 22.4, 0.0), (-3.6, 19.6, -52.0), (3.6, 19.6, 52.0)]
    order = [2, 0, 1, 3, 4] if backs in (3, 5) else [0, 1]
    for index in order[:backs]:
        x, y, roll = layout[index]
        mount = model.bone(f"mount_back_{index}", "body", (x, y, 3.2), (-22.0, 0.0, roll))
        box(mount, (x, y + 0.25, 3.25), (1.6, 0.5, 1.6), "trim", rotation=(0.0, 45.0, 0.0))
        crystal(model, f"crystal_back_{index}", f"mount_back_{index}", (x, y + 0.5, 3.25),
                3.2 + 0.4 * r + (1.0 if index == 2 else 0.0), 1.0 + 0.1 * r)
    for side, tag in SIDES:
        _arm(model, tier, side, tag, engrave)
    sites = []
    for side, _ in SIDES:
        sites += [("body", (side * 3.4, 22.6, -3.1), (75.0, 0.0, side * -20.0)),
                  ("body", (side * 4.9, 17.0, -1.0), (0.0, 0.0, -side * 75.0)),
                  ("body", (side * 2.5, 16.0, 3.0), (-70.0, 0.0, 0.0)),
                  (f"plate_pauldron_{'l' if side > 0 else 'r'}_0", (side * 7.6, 24.6, 1.2), (0.0, 0.0, -side * 25.0)),
                  (f"plate_pauldron_{'l' if side > 0 else 'r'}_0", (side * 6.6, 25.0, -1.4), (0.0, 0.0, -side * 10.0))]
    _inclusions(model, tier, "chest", sites)
    return model


def _arm(model: Model, tier: Tier, side: int, tag: str, engrave: int) -> None:
    """One arm: the pauldron stack, the arm band, the elbow cop and the vambrace."""
    r = tier.rank
    root = "right_arm" if side < 0 else "left_arm"
    arm = model.bone(root, None, (side * 5.0, 22.0, 0.0))
    layers = 2 + min(r, 3)
    for index in range(layers):
        name = f"plate_pauldron_{tag}_{index}"
        hinge = (side * 4.2, 24.0 - index * 0.95, 0.0)
        plate = model.bone(name, root, hinge)
        # The top shell covers the shoulder; each lame below hangs lower and further out, overlapping the next.
        centre = (side * 5.7, 21.9 - index * 0.95, 0.0)
        radius = 2.7 + index * 0.22
        if index == 0:
            start, end = (35.0, 200.0) if side < 0 else (-20.0, 145.0)
        else:
            start, end = (115.0, 205.0) if side < 0 else (-25.0, 65.0)
        depth = 6.4 - index * 0.35
        arc_z(plate, centre, radius, start, end, 6 if index == 0 else 3, depth, 1.0, "metal",
              engrave=engrave if index == 0 else 1, seed=61 + index * 7 + side)
        lip = math.radians(end if side < 0 else start)
        lip_point = (centre[0] + (radius + 0.4) * math.cos(lip), centre[1] + (radius + 0.4) * math.sin(lip), 0.0)
        box(plate, lip_point, (0.55, 0.55, depth + 0.2), "trim",
            rotation=(0.0, 0.0, 90.0 - math.degrees(lip)))
        if index == 0:
            for edge in (-1.0, 1.0):
                arc_z(plate, (centre[0], centre[1], edge * (depth / 2.0 + 0.02)), radius + 0.1, start, end, 6,
                      0.3, 0.9, "metal", hide_inner=False, seed=67)
                arc_z(plate, (centre[0], centre[1], edge * (depth / 2.0 + 0.12)), radius + 0.62, start + 4.0,
                      end - 4.0, 6, 0.12, 0.22, "trim", hide_inner=False)
        if index == 0 and r >= 1:
            channel = model.bone(f"channel_pauldron_{tag}", name, centre)
            arc_z(channel, centre, radius + 0.78, start + 12.0, end - 12.0, 6, 0.4, 0.12, "channel")
        if index == 0 and r >= 2:
            pearl = model.bone(f"pearl_pauldron_{tag}", name, centre)
            for edge in (-1.0, 1.0):
                arc_z(pearl, (centre[0], centre[1], edge * 1.5), radius + 0.78, start + 18.0, end - 18.0, 5, 1.7,
                      0.12, "pearl")
    if r >= 2:
        top = (side * 6.0, 25.0 + 0.2 * r, 0.0)
        count = r - 1
        for index in range(count):
            z = (index - (count - 1) / 2.0) * 1.9
            crystal(model, f"crystal_pauldron_{tag}_{index}", f"plate_pauldron_{tag}_0", (top[0], top[1], z),
                    1.8 + 0.35 * r - 0.4 * abs(z), 0.85, (0.0, 0.0, -side * (25.0 + 10.0 * abs(z))))
    # Arm band, elbow, vambrace.
    x = side * 6.0
    for face_z in (-1.0, 1.0):
        box(arm, (x, 18.0, face_z * 2.55), (4.6, 1.5, 0.6), "metal", engrave=1, seed=71)
    box(arm, (side * 8.55, 18.0, 0.0), (0.6, 1.5, 4.6), "metal", seed=72)
    box(arm, (x, 18.0, -2.9), (4.4, 0.25, 0.22), "trim")
    if r >= 1:
        elbow = model.bone(f"plate_elbow_{tag}", root, (x, 16.8, 2.5))
        box(elbow, (x, 16.3, 2.75), (3.6, 2.0, 0.8), "metal", rotation=(18.0, 0.0, 0.0), engrave=1, seed=73)
        box(elbow, (x, 16.3, 3.2), (0.5, 1.6, 0.4), "trim", rotation=(18.0, 0.0, 0.0))
    brace = model.bone(f"plate_vambrace_{tag}", root, (x, 16.0, 0.0))
    box(brace, (x, 13.9, -2.55), (4.5, 3.9, 0.7), "metal", engrave=engrave, seed=75 + side)
    box(brace, (side * 8.55, 13.9, 0.0), (0.7, 3.9, 4.5), "metal", engrave=1, seed=77 + side)
    box(brace, (x, 13.9, 2.55), (4.5, 3.9, 0.7), "metal", seed=79)
    box(brace, (side * 3.45, 13.9, 0.0), (0.5, 3.9, 4.5), "metal", seed=81)
    box(brace, (x, 12.25, 0.0), (5.4, 0.55, 5.4), "trim", hide=frozenset({"up"}))
    box(brace, (x, 15.85, 0.0), (5.1, 0.3, 5.1), "trim", hide=frozenset({"down"}))
    channel = model.bone(f"channel_vambrace_{tag}", f"plate_vambrace_{tag}", (side * 8.95, 14.0, 0.0))
    box(channel, (side * 8.95, 14.0, 0.0), (0.16, 2.8, 0.34), "channel")
    if r >= 3:
        box(channel, (x, 14.0, -2.95), (0.3, 2.6, 0.16), "channel")


# ---------------------------------------------------------------------------------------------------------------
# Leggings
# ---------------------------------------------------------------------------------------------------------------

def leggings(tier: Tier) -> Model:
    """A belt with a crystal buckle and tassets that swing as the wearer walks, thigh plates with channels and
    knee guards (with crystals from the third set)."""
    r = tier.rank
    model = Model(f"{tier.id}_leggings")
    engrave = 1 + (r >= 2) + (r >= 4)
    body = model.bone("body", None, (0.0, 24.0, 0.0))
    box(body, (0.0, 12.35, -2.6), (8.8, 1.7, 0.8), "metal", engrave=1, seed=91)
    box(body, (0.0, 12.35, 2.6), (8.8, 1.7, 0.8), "metal", seed=92)
    for side, _ in SIDES:
        box(body, (side * 4.6, 12.35, 0.0), (0.8, 1.7, 5.9), "metal", seed=93)
    for y in (13.25, 11.45):
        box(body, (0.0, y, 0.0), (9.3, 0.22, 6.3), "trim", hide=frozenset({"up", "down"}))
    buckle = model.bone("buckle", "body", (0.0, 12.35, -3.1))
    box(buckle, (0.0, 12.35, -3.1), (2.6, 2.3, 0.4), "trim", rotation=(0.0, 0.0, 45.0))
    crystal(model, "crystal_buckle", "buckle", (0.0, 12.35, -3.25), 1.0 + 0.15 * r, 1.1 + 0.1 * r, (90.0, 0.0, 0.0))
    if r >= 2:
        for index in range(-2, 3):
            if index == 0:
                continue
            stud = model.bone(f"stud_{index + 2}", "body", (index * 1.6, 12.35, -3.05))
            box(stud, (index * 1.6, 12.35, -3.05), (0.45, 0.45, 0.3), "trim", rotation=(0.0, 0.0, 45.0))
    # Tassets.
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
        box(plate, (x, 11.4 - length + 0.15, z - 0.45), (3.4, 0.35, 0.5), "trim", rotation=(-9.0, 0.0, 0.0))
        if r >= 2:
            box(plate, (x, 11.3 - length * 0.3, z - 0.45), (2.6, length * 0.45, 0.25), "metal",
                rotation=(-9.0, 0.0, 0.0), seed=111)
            channel = model.bone(f"channel_tasset_{tag}", f"plate_tasset_{tag}", (x, 11.0, z - 0.6))
            box(channel, (x, 11.4 - length * 0.55, z - 0.62), (0.22, length * 0.65, 0.16), "channel",
                rotation=(-9.0, 0.0, 0.0))
    for side, tag in SIDES:
        root = "right_leg" if side < 0 else "left_leg"
        leg = model.bone(root, None, (side * 1.9, 12.0, 0.0))
        x = side * 1.9
        box(leg, (x, 6.0, 0.0), (4.0, 12.0, 4.0), "suit", inflate=0.3, hide=frozenset({"up", "down"}))
        thigh = model.bone(f"plate_cuisse_{tag}", root, (x, 11.0, -2.4))
        box(thigh, (x, 8.6, -2.55), (4.4, 5.8, 0.7), "metal", engrave=engrave, seed=121 + side)
        box(thigh, (side * 4.33, 8.6, 0.0), (0.7, 5.8, 4.4), "metal", engrave=1, seed=123 + side)
        box(thigh, (x, 11.4, -2.85), (4.6, 0.35, 0.45), "trim")
        box(thigh, (x, 5.85, -2.75), (4.2, 0.3, 0.45), "trim")
        channel = model.bone(f"channel_thigh_{tag}", f"plate_cuisse_{tag}", (x, 8.6, -2.95))
        box(channel, (x + side * 0.9, 8.6, -2.95), (0.28, 4.6, 0.2), "channel")
        if r >= 2:
            box(channel, (side * 4.73, 8.6, -0.6), (0.18, 4.2, 0.26), "channel")
        knee = model.bone(f"plate_knee_{tag}", root, (x, 6.4, -2.6))
        box(knee, (x, 5.4, -2.85), (3.8, 2.6, 0.9), "metal", engrave=1, seed=131)
        box(knee, (x, 5.4, -3.35), (2.6, 1.8, 0.5), "metal", rotation=(0.0, 0.0, 45.0), seed=133)
        box(knee, (x, 5.4, -3.62), (1.4, 1.4, 0.3), "trim", rotation=(0.0, 0.0, 45.0))
        if r >= 1:
            box(knee, (side * 3.95, 5.6, -1.4), (0.5, 2.2, 2.6), "metal", rotation=(0.0, side * 20.0, 0.0),
                seed=135)
        if r >= 2:
            crystal(model, f"crystal_knee_{tag}", f"plate_knee_{tag}", (x, 5.4, -3.7), 0.9 + 0.15 * r, 0.95,
                    (90.0, 0.0, 0.0))
    sites = []
    for side, tag in SIDES:
        sites += [(f"plate_cuisse_{tag}", (side * 4.7, 9.6, 0.8), (0.0, 0.0, -side * 75.0)),
                  (f"plate_cuisse_{tag}", (side * 2.6, 10.6, -2.95), (75.0, 0.0, side * -15.0)),
                  ("body", (side * 3.2, 12.6, 3.05), (-70.0, 0.0, 0.0)),
                  (f"plate_knee_{tag}", (side * 3.3, 6.4, -2.9), (70.0, 0.0, -side * 30.0))]
    _inclusions(model, tier, "legs", sites)
    return model


# ---------------------------------------------------------------------------------------------------------------
# Boots
# ---------------------------------------------------------------------------------------------------------------

def boots(tier: Tier) -> Model:
    """Greaves and sabatons: shin plates, an ankle ring (with a crystal from the second set), a toe of overlapping
    plates, a heel spur from the fourth set and ankle fins on the fifth."""
    r = tier.rank
    model = Model(f"{tier.id}_boots")
    engrave = 1 + (r >= 2) + (r >= 4)
    for side, tag in SIDES:
        root = "right_leg" if side < 0 else "left_leg"
        leg = model.bone(root, None, (side * 1.9, 12.0, 0.0))
        x = side * 1.9
        box(leg, (x, 2.4, 0.0), (4.0, 4.8, 4.0), "suit", inflate=0.55, hide=frozenset({"up", "down"}))
        greave = model.bone(f"plate_greave_{tag}", root, (x, 5.0, -2.5))
        box(greave, (x, 3.3, -2.6), (4.4, 4.0, 0.75), "metal", engrave=engrave, seed=141 + side)
        box(greave, (side * 4.35, 3.1, 0.0), (0.75, 3.8, 4.4), "metal", engrave=1, seed=143 + side)
        box(greave, (x, 3.1, 2.6), (4.4, 3.8, 0.75), "metal", seed=145)
        box(greave, (-side * 0.55, 3.1, 0.0), (0.6, 3.8, 4.2), "metal", seed=147)
        box(greave, (x, 5.35, 0.0), (4.9, 0.35, 5.6), "trim", hide=frozenset({"down"}))
        channel = model.bone(f"channel_shin_{tag}", f"plate_greave_{tag}", (x, 3.4, -3.0))
        box(channel, (x, 3.6, -3.02), (0.28, 2.8, 0.18), "channel")
        ring = model.bone(f"ankle_{tag}", root, (x, 1.6, 0.0))
        box(ring, (x, 1.55, 0.0), (5.0, 0.55, 5.0), "trim", hide=frozenset({"up", "down"}))
        if r >= 1:
            crystal(model, f"crystal_ankle_{tag}", f"ankle_{tag}", (side * 4.5, 1.6, 0.0), 0.9 + 0.15 * r, 0.8,
                    (0.0, 0.0, -side * 90.0))
        foot = model.bone(f"sabaton_{tag}", root, (x, 1.0, -1.0))
        box(foot, (x, 0.75, -0.2), (4.6, 1.5, 4.9), "metal", engrave=1, seed=151)
        for index in range(2 + (r >= 2)):
            depth = 1.35
            z = -2.55 - index * 0.75
            box(foot, (x, 1.15 - index * 0.28, z), (4.4 - index * 0.5, 1.2 - index * 0.25, depth), "metal",
                rotation=(-12.0 - index * 6.0, 0.0, 0.0), seed=153 + index)
            box(foot, (x, 1.75 - index * 0.32, z - 0.15), (4.5 - index * 0.5, 0.18, 0.5), "trim",
                rotation=(-12.0 - index * 6.0, 0.0, 0.0))
        box(foot, (x, 0.15, -0.9), (4.7, 0.3, 6.3), "dark", hide=frozenset({"down"}))
        if r >= 3:
            spur = model.bone(f"spur_{tag}", f"sabaton_{tag}", (x, 1.0, 2.5), (-30.0, 0.0, 0.0))
            box(spur, (x, 1.0, 3.3), (0.5, 0.5, 1.8), "trim", rotation=(0.0, 0.0, 45.0))
        if r >= 4:
            fin = model.bone(f"plate_fin_{tag}", f"ankle_{tag}", (side * 2.4, 1.8, 1.0), (0.0, 0.0, -side * 35.0))
            box(fin, (side * 4.2, 3.0, 1.3), (0.4, 2.6, 2.4), "trim", rotation=(25.0, 0.0, 0.0))
            box(fin, (side * 4.25, 2.6, 0.6), (0.3, 1.8, 1.4), "metal", rotation=(25.0, 0.0, 0.0), seed=161)
    sites = []
    for side, tag in SIDES:
        sites += [(f"plate_greave_{tag}", (side * 4.75, 3.6, 1.2), (0.0, 0.0, -side * 75.0)),
                  (f"plate_greave_{tag}", (side * 2.8, 4.6, -3.0), (75.0, 0.0, -side * 20.0)),
                  (f"sabaton_{tag}", (side * 2.6, 1.6, -0.5), (20.0, 0.0, -side * 40.0))]
    _inclusions(model, tier, "boots", sites)
    return model
