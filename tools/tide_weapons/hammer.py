"""The Tidal Breaker (``docs/TIDE_WEAPONS.md``): a warhammer as if a massive piece of ocean was frozen into one.

Built with the ranger weapons' parts (``tools/ranger_weapons/parts.py``), so its water is see-through, its foam and
crystals catch the light, its veins glow and flow, and its bubbles are real soap spheres; painted in the
``tidal_breaker`` palette (deep ocean blue, dark indigo, turquoise, cyan, pearl white, silver, rainbow film).

File space: pixels, y up, the main grip at the origin and the shaft along -z (the warrior weapons' space, see
``generate_warrior_assets.py``; the renderer draws it with ``RangerModels.toWeaponSpace``). The head strikes along
y: **+y** is the tide face (a massive rounded face of dense ocean energy in layered water, a rainbow rim, a frozen
wave cresting over it), **-y** the crest (crystallised water in sharp spikes over a frozen wave curling back, for
the piercing blow). Its flat flanks face ±x.

Bones that move (``animation.warrior.tidal_breaker.<name>``):

* ``core`` (the Abyssal Tide Core at ``CORE``): the shell sphere ``orb_tide_shell`` round the heart
  ``orb_core_tide``; inside, ``whirl`` (a whirlpool of three spiral arms in the flanks' plane, turning about x) and
  ``line_0`` / ``line_1`` (rings of light turning on the core);
* three small fish and trapped bubbles inside the translucent head chamber;
* ``tide`` and ``crest`` (the two sections, each pivoting where it leaves the core) with their water layers
  ``liquid_tide`` / ``liquid_crest``, the face ``face`` and the spikes ``crystal_crest_<n>``;
* ``pressure_0..4``: the Ocean Pressure gauge, five rings of water round the neck of the shaft (see ``pressure``);
* ``vein`` bones: the turquoise veins' layers ``channel_*``.
"""

from __future__ import annotations

import math

from tools.summoner_armor.geometry import Model, Vec3

from tools.ranger_weapons.clips import IDLE_LENGTH, ONE, ZERO, Clip, axis_value, kick, pulse, spin, uniform, wave
from tools.ranger_weapons.kit import Built, chamber
from tools.ranger_weapons.palette import WeaponPalette
from tools.ranger_weapons.parts import Part, Rig
from tools.ranger_weapons.tidal import frames, offset_curve, smooth_curve

NAME = "tidal_breaker"
#: The Abyssal Tide Core's centre.
CORE: Vec3 = (0.0, 0.0, -36.5)
#: Where the shaft ends at the butt and meets the head's collar.
BUTT_Z = 8.0
NECK_Z = -29.0
#: Where the second hand holds the shaft (two-handed), and the stack of the pressure rings.
SUPPORT_Z = 5.0
PRESSURE_Z = (-18.5, -20.0, -21.5, -23.0, -24.5)
#: The striking faces: the tide face's centre (+y) and the crest's point (-y).
FACE_Y = 5.25
CREST_TIP = (0.0, -13.6, -36.5)
#: How many Ocean Pressure stacks the gauge shows.
PRESSURE_STACKS = 5


def _spiral(part: Part, centre: Vec3, outer: float, inner: float, sweep: float, start: float, material: str,
            *, segments: int = 6, thickness: tuple[float, float] = (0.36, 0.16)) -> None:
    """One arm of a whirlpool in the y-z plane round ``centre`` (angle 0 is +z, 90 is +y), closing from ``outer``
    to ``inner`` over ``sweep`` degrees and sinking towards the core along x as it closes."""
    points = []
    for index in range(segments + 1):
        share = index / segments
        radius = outer * (inner / outer) ** share
        angle = math.radians(start + sweep * share)
        points.append((centre[0] + 0.5 * (1.0 - share), centre[1] + radius * math.sin(angle),
                       centre[2] + radius * math.cos(angle)))
    for index, (first, second) in enumerate(zip(points, points[1:])):
        share = index / max(1, segments - 1)
        size = thickness[0] + (thickness[1] - thickness[0]) * share
        part.rod(first, second, size, size, material, seed=index)


def _shaft(root: Part) -> None:
    """The shaft: dark ocean-blue metal in a silver frame, silver bindings, a wrapped grip, water channels on its
    edges, a window of bubbles below the head, a pommel with a crystal tip; the collar and langets at the neck."""
    shaft = root.sub("shaft", (0.0, 0.0, 0.0))
    length = BUTT_Z - NECK_Z
    shaft.prism((0.0, 0.0, (BUTT_Z + NECK_Z) / 2.0), 1.15, length, "wood", sides=8, engrave=2)
    for side in (-1, 1):
        shaft.span((side * 1.08, 0.0, BUTT_Z - 1.0), (side * 1.08, 0.0, NECK_Z + 0.5), 0.3, 0.7, "trim",
                   seed=side + 2)
        shaft.span((0.0, side * 1.1, -4.0), (0.0, side * 1.1, NECK_Z + 1.0), 0.32, 0.22, "channel", seed=side + 4)
    shaft.prism((0.0, 0.0, 1.0), 1.35, 7.4, "grip", sides=8)
    for index, z in enumerate((6.6, -3.2, -9.0, -16.8, -26.4)):
        shaft.prism((0.0, 0.0, z), 1.55, 0.7, "trim", sides=8, seed=index)
    chamber(shaft, (0.0, 0.0, -12.9), 1.45, 6.0, axis="z", liquid="liquid", cap="trim", fill=0.72, caps=False)
    for index, (z, radius) in enumerate(((-10.8, 0.5), (-12.6, 0.4), (-14.4, 0.55))):
        shaft.orb(f"orb_shaft_{index}", (0.25 * (-1) ** index, 0.2, z), radius)
    # The pommel and its crystal tip (pointing back along +z: a turn of -90 about x carries +y to +z).
    shaft.prism((0.0, 0.0, BUTT_Z - 0.5), 1.7, 1.0, "trim", sides=8, seed=7)
    shaft.prism((0.0, 0.0, BUTT_Z + 0.25), 1.25, 0.5, "pearl", sides=8)
    shaft.crystal("crystal_pommel", (0.0, 0.0, BUTT_Z + 0.4), 2.6, 1.0, (-90.0, 0.0, 0.0))
    # The collar the head sits in, and silver langets running down the shaft from it.
    shaft.prism((0.0, 0.0, NECK_Z - 0.9), 2.05, 2.0, "trim", sides=8, seed=9)
    shaft.prism((0.0, 0.0, NECK_Z - 2.1), 2.6, 0.8, "trim", sides=8, seed=10)
    for side in (-1, 1):
        shaft.box((0.0, side * 1.35, NECK_Z + 2.4), (0.9, 0.45, 5.6), "trim", seed=side + 11)
    for index, z in enumerate(PRESSURE_Z):
        gauge = shaft.sub(f"pressure_{index}", (0.0, 0.0, z))
        gauge.ring((0.0, 0.0, z), 1.6, 0.32, 0.55, "channel" if index % 2 == 0 else "channel:1", axis="z",
                   count=10, seed=index * 10)


def _core(root: Part) -> Part:
    """The head is a free mass of clear water, not a glass tank: flowing surface ribbons frame a small reef,
    independently swimming fish and an exposed tidal core."""
    cx, cy, cz = CORE
    head = root.sub("head", CORE)

    # The water itself is the silhouette. No opaque ice block, silver cage or corner studs around it.
    head.box(CORE, (18.8, 9.8, 11.8), "clear_water", inflate=0.0)

    # Long, uneven currents run over both broad faces. They break the rectangular silhouette without forming
    # another rigid frame; the thin luminous seam makes the water readable against a dark background.
    for side in (-1, 1):
        z = cz + side * 5.72
        current = [
            (cx - 8.3, cy - 1.9, z),
            (cx - 6.0, cy - 0.5, z),
            (cx - 3.2, cy + 1.55, z),
            (cx + 0.2, cy + 1.0, z),
            (cx + 3.4, cy + 2.15, z),
            (cx + 6.3, cy + 0.5, z),
            (cx + 8.0, cy + 1.25, z),
        ]
        head.sweep(current, [1.15, 1.55, 1.35, 1.5, 1.3, 0.95], [0.18] * 6, "clear_water",
                   overlap=0.28, seed=80 + side)
        head.sweep([(x, y + 0.12, z - side * 0.05) for x, y, z in current],
                   [0.16, 0.20, 0.18, 0.20, 0.18, 0.13], [0.12] * 6, "channel",
                   overlap=0.22, seed=90 + side)

    # On the narrow sides the flow curls upward and falls back, like water held by its own surface tension.
    for side in (-1, 1):
        x = cx + side * 9.0
        curl = [
            (x, cy - 3.8, cz - 4.3),
            (x, cy - 1.6, cz - 5.1),
            (x, cy + 1.0, cz - 4.4),
            (x, cy + 3.6, cz - 2.4),
            (x, cy + 3.0, cz + 0.1),
            (x, cy + 1.1, cz + 2.5),
        ]
        head.sweep(curl, [0.55, 0.72, 0.82, 0.72, 0.5], [0.55, 0.62, 0.7, 0.58, 0.4],
                   "clear_water", overlap=0.24, seed=100 + side)

    # The Abyssal Tide Core remains visible, but no longer fills the whole viewing window.
    head.orb("orb_tide_shell", CORE, 2.55)
    core = head.sub("core", CORE)
    core.orb("orb_core_tide", CORE, 1.55)
    core.box(CORE, (0.55, 0.55, 0.55), "glow", rotation=(45.0, 45.0, 0.0))
    whirl = core.sub("whirl", CORE)
    for index, material in enumerate(("jelly", "channel", "channel:1")):
        _spiral(whirl, CORE, 2.9, 0.45, 300.0, index * 120.0, material,
                segments=8, thickness=(0.38, 0.15))
    for index, (axis, radius) in enumerate((("y", 2.7), ("z", 2.95))):
        line = core.sub(f"line_{index}", CORE)
        line.ring(CORE, radius, 0.12, 0.18, "channel:1" if index else "channel", axis=axis, count=16,
                  start=0.0, end=300.0)

    # Three large, readable fish. Each body is a rounded octagonal prism; its tail is a separate animated bone.
    fish_specs = (
        ((cx - 5.8, cy + 1.45, cz - 1.8), 2.05, 1),
        ((cx + 5.4, cy - 0.65, cz + 1.7), 1.95, -1),
        ((cx - 0.5, cy + 3.0, cz + 3.45), 1.78, 1),
    )
    for index, (point, scale, direction) in enumerate(fish_specs):
        fx, fy, fz = point
        fish = head.sub(f"fish_{index}", point)
        fish.prism(point, 0.58 * scale, 3.3 * scale, "pearl", axis="x", sides=8, spin=22.5 + index * 7.5)

        # A visible tail fan sits beyond the body's end instead of being buried inside it.
        tail_base = (fx + direction * 1.52 * scale, fy, fz)
        tail = fish.sub(f"fish_tail_{index}", tail_base)
        tail.box((fx + direction * 1.88 * scale, fy, fz),
                 (0.92 * scale, 0.22 * scale, 0.16 * scale), "channel")
        tail.rod(tail_base, (fx + direction * 2.42 * scale, fy + 0.72 * scale, fz),
                 0.72 * scale, 0.22 * scale, "channel", seed=index * 5)
        tail.rod(tail_base, (fx + direction * 2.42 * scale, fy - 0.72 * scale, fz),
                 0.72 * scale, 0.22 * scale, "channel", seed=index * 5 + 1)
        tail.rod(tail_base, (fx + direction * 2.32 * scale, fy, fz + 0.62 * scale),
                 0.54 * scale, 0.18 * scale, "crystal", seed=index * 5 + 2)

        # Dorsal and pectoral fins give the fish a recognisable profile from both sides of the water.
        fish.crystal(f"crystal_fish_dorsal_{index}",
                     (fx - direction * 0.05 * scale, fy + 0.30 * scale, fz),
                     0.92 * scale, 0.40 * scale, (0.0, 0.0, -8.0 * direction), material="channel")
        fish.rod((fx - direction * 0.2 * scale, fy - 0.05 * scale, fz + 0.15 * scale),
                 (fx - direction * 0.55 * scale, fy - 0.62 * scale, fz + 0.42 * scale),
                 0.45 * scale, 0.16 * scale, "channel", seed=index * 5 + 3)

        # Small bright eyes are placed on both visible flanks.
        eye_x = fx - direction * 1.18 * scale
        for eye_side in (-1, 1):
            fish.box((eye_x, fy + 0.12 * scale, fz + eye_side * 0.52 * scale),
                     (0.24 * scale, 0.22 * scale, 0.12 * scale), "eye", seed=index * 2 + eye_side)

    # A low reef gives the aquarium scale: rounded stones, branching coral and ribbon-like sea grass.
    reef = head.sub("reef", (cx, cy, cz))
    stones = (
        (-7.0, -4.15, -3.2, 0.9),
        (-4.2, -4.25, 2.8, 0.72),
        (4.8, -4.10, -2.6, 0.82),
        (7.0, -4.2, 3.1, 0.68),
        (0.5, -4.35, 4.4, 0.62),
    )
    for index, (x, y, z, radius) in enumerate(stones):
        reef.prism((cx + x, cy + y, cz + z), radius, 0.9 + radius * 0.45, "dark_silver",
                   axis="y", sides=8, spin=index * 11.0, seed=120 + index)

    # Branching coral grows from the stones, with organic bends rather than a row of identical spikes.
    coral = [
        [(cx - 6.9, cy - 3.75, cz - 3.0), (cx - 7.1, cy - 2.2, cz - 3.2),
         (cx - 6.3, cy - 1.1, cz - 3.0), (cx - 5.8, cy - 0.45, cz - 2.9)],
        [(cx + 4.6, cy - 3.7, cz - 2.4), (cx + 4.2, cy - 2.4, cz - 2.2),
         (cx + 4.9, cy - 1.5, cz - 2.1), (cx + 5.5, cy - 0.65, cz - 2.0)],
        [(cx + 6.8, cy - 3.8, cz + 3.0), (cx + 6.1, cy - 2.5, cz + 3.2),
         (cx + 6.2, cy - 1.4, cz + 3.0), (cx + 7.0, cy - 0.9, cz + 2.8)],
    ]
    for index, branch in enumerate(coral):
        reef.sweep(branch, [0.62, 0.48, 0.32], [0.55, 0.42, 0.30], "flesh",
                   overlap=0.22, seed=140 + index)
        reef.sweep([(x + 0.22, y + 0.05, z + 0.10) for x, y, z in branch[1:]],
                   [0.16, 0.13], [0.14, 0.11], "channel", overlap=0.18, seed=150 + index)

    # Sea grass bends with the current at the two ends of the reef.
    for index, x in enumerate((-2.8, -1.9, 2.1, 2.9)):
        z = cz + (2.7 if index % 2 == 0 else -3.8)
        grass = [
            (cx + x, cy - 4.0, z),
            (cx + x + 0.35 * (-1 if index % 2 else 1), cy - 2.6, z + 0.25),
            (cx + x - 0.35 * (-1 if index % 2 else 1), cy - 1.1, z + 0.35),
            (cx + x + 0.45, cy - 0.15, z + 0.55),
        ]
        reef.sweep(grass, [0.34, 0.27, 0.17], [0.22, 0.18, 0.12], "channel",
                   overlap=0.16, seed=160 + index)

    # A small broken ruin sits near the shaft connection, partly buried in the reef.
    ruin = reef.sub("ruin", (cx, cy, cz))
    ruin.prism((cx - 1.45, cy - 3.45, cz + 4.1), 0.38, 1.9, "dark_silver", axis="y", sides=8)
    ruin.prism((cx + 1.25, cy - 3.75, cz + 4.0), 0.36, 1.35, "dark_silver", axis="y", sides=8, spin=22.5)
    ruin.rod((cx - 1.4, cy - 2.5, cz + 4.1), (cx + 0.75, cy - 2.6, cz + 4.0),
             0.48, 0.42, "trim", seed=175)
    ruin.box((cx - 0.95, cy - 2.26, cz + 4.15), (0.34, 0.08, 0.16), "rune")

    # Bubbles float between the fish and reef, not outside the weapon.
    for index, (point, radius) in enumerate((
        ((cx - 6.2, cy - 1.9, cz - 1.7), 0.34),
        ((cx + 5.9, cy + 2.0, cz + 2.4), 0.30),
        ((cx + 0.6, cy - 2.3, cz - 4.0), 0.28),
    )):
        head.orb(f"orb_chamber_bubble_{index}", point, radius)

    return head




def _tide(head: Part) -> None:
    """The forward striking side: a translucent water lip with one clear, sculpted ice crest."""
    cx, cy, cz = CORE
    tide = head.sub("tide", (cx, cy + 2.8, cz))

    # The impact lip is thinner and smaller than the water mass; it no longer reads as a second rectangular box.
    tide.box((cx, cy + 4.72, cz), (14.8, 0.42, 9.3), "clear_water", inflate=0.0)
    tide.ring((cx, cy + 4.98, cz), 4.25, 0.16, 0.12, "rainbow", axis="y", count=16, seed=7)
    face = tide.sub("face", (cx, FACE_Y - 1.0, cz))
    face.box((cx, FACE_Y + 0.08, cz), (13.2, 0.24, 8.3), "clear_water")

    # A flowing ice crest crosses the visible flank instead of a flat plate or a metal border.
    wave_points = [(cx - 7.0, cy + 1.25, cz - 5.62), (cx - 4.6, cy + 2.35, cz - 5.62),
                   (cx - 2.1, cy + 1.7, cz - 5.62), (cx + 0.1, cy + 1.0, cz - 5.62),
                   (cx + 2.25, cy + 1.45, cz - 5.62), (cx + 4.55, cy + 2.55, cz - 5.62),
                   (cx + 7.0, cy + 1.45, cz - 5.62)]
    face.sweep(wave_points, [0.82, 1.05, 0.92, 0.86, 1.02, 0.78],
               [0.42, 0.48, 0.42, 0.4, 0.46, 0.38], "crystal", overlap=0.22, seed=40)
    face.sweep([(x, y - 0.22, z + 0.05) for x, y, z in wave_points],
               [0.14, 0.17, 0.16, 0.14, 0.16, 0.13], [0.14] * 6, "channel",
               overlap=0.20, seed=50)

    # The striking face has a curved ridge and a small exposed core, not a solid pearl-coloured panel.
    impact_wave = [(cx - 5.4, FACE_Y + 0.38, cz - 1.25), (cx - 3.6, FACE_Y + 0.55, cz + 0.0),
                   (cx - 1.55, FACE_Y + 0.72, cz + 1.0), (cx + 0.45, FACE_Y + 0.64, cz + 0.9),
                   (cx + 2.5, FACE_Y + 0.48, cz - 0.05), (cx + 5.15, FACE_Y + 0.36, cz - 1.2)]
    for index, (a, b) in enumerate(zip(impact_wave, impact_wave[1:])):
        face.rod(a, b, 0.46, 0.25, "crystal", seed=60 + index)
        face.rod((a[0], a[1] + 0.08, a[2]), (b[0], b[1] + 0.08, b[2]),
                 0.13, 0.10, "channel", seed=70 + index)

    # A few ice branches break the outline at the two shoulders of the impact face.
    for index, (x, z, length, width, tilt) in enumerate(((-6.7, -2.6, 3.0, 0.82, -28.0),
                                                          (-5.0, 1.5, 2.2, 0.66, 18.0),
                                                          (6.6, -1.9, 2.8, 0.78, 24.0),
                                                          (4.8, 2.3, 2.0, 0.62, -18.0))):
        face.crystal(f"crystal_tide_coral_{index}", (cx + x, FACE_Y + 0.10, cz + z),
                     length, width, (0.0, 0.0, tilt), material="ice")

    face.ring((cx, FACE_Y + 0.48, cz), 2.35, 0.12, 0.10, "channel", axis="y", count=12)
    face.orb("orb_face", (cx + 0.85, FACE_Y + 0.5, cz + 1.7), 0.34)

    # Animated veins lead from the core into the impact lip.
    for side in (-1, 1):
        tide.rod((cx + side * 4.4, cy + 3.1, cz - 3.6), (cx + side * 4.7, cy + 4.8, cz - 1.0),
                 0.15, 0.24, "channel", seed=side + 30)




def _crest(head: Part) -> None:
    """The reverse impact side: a curling ice wave and a small fan of asymmetric frozen spray."""
    cx, cy, cz = CORE
    crest = head.sub("crest", (cx, cy - 2.6, cz))

    # Keep a translucent striking lip for the rear side, but remove the matching opaque rectangular shell.
    crest.box((cx, cy - 4.72, cz), (14.8, 0.42, 9.3), "clear_water")
    crest.ring((cx, cy - 4.98, cz), 4.2, 0.16, 0.12, "rainbow", axis="y", count=16)

    # The large crest grows from the lower reverse lip and curls back over itself.
    curl = [(cx - 4.0, cy - 3.65, cz - 4.9), (cx - 2.8, cy - 3.0, cz - 4.9),
            (cx - 1.3, cy - 2.85, cz - 4.9), (cx + 0.15, cy - 3.5, cz - 4.9),
            (cx + 1.65, cy - 3.9, cz - 4.9), (cx + 3.1, cy - 3.05, cz - 4.9),
            (cx + 4.1, cy - 2.75, cz - 4.9)]
    crest.sweep(curl, [0.92, 1.08, 1.0, 0.88, 0.98, 0.82],
                [0.48, 0.54, 0.50, 0.46, 0.5, 0.42], "crystal", overlap=0.26, seed=42)
    crest.sweep([(x, y - 0.18, z + 0.08) for x, y, z in curl],
                [0.16, 0.18, 0.17, 0.15, 0.16, 0.14], [0.14] * 6, "channel",
                overlap=0.20, seed=52)

    # Uneven spear-like ice crests on both ends define the second strike face without a full metal frame.
    spikes = ((-1.7, -0.8, 6.6, 1.8, 154.0, -14.0), (0.1, -2.0, 7.8, 2.2, 178.0, 0.0),
              (1.9, 0.8, 5.8, 1.55, 205.0, 16.0), (-3.1, 1.1, 4.8, 1.35, 142.0, -22.0),
              (3.0, -1.3, 5.1, 1.4, 218.0, 22.0))
    for index, (dx, dz, length, width, tilt, roll) in enumerate(spikes):
        crest.crystal(f"crystal_crest_{index}", (cx + dx, cy - 5.15, cz + dz), length, width,
                      (tilt, 0.0, roll), material="ice")

    # A few foam pearls catch the light at the roots of the wave, not a ring of square studs.
    for index, (x, z, radius) in enumerate(((-3.1, -3.0, 0.22), (2.5, -3.2, 0.20), (3.6, -1.8, 0.16))):
        crest.orb(f"orb_crest_foam_{index}", (cx + x, cy - 3.8, cz + z), radius)

    return



def _enlarge_head(model: Model, root_name: str = "head", factor: float = 1.28) -> None:
    """Scale the complete water-head rig around CORE without changing the shaft or its animations.

    The transform is applied to absolute Bedrock-space pivots and cube bounds, so fish, reef,
    water layers and both impact ends keep their relative placement and move as one assembly.
    """
    if not math.isfinite(factor) or factor <= 1.0:
        raise ValueError("the head enlargement factor must be finite and greater than one")
    descendants = {root_name}
    changed = True
    while changed:
        changed = False
        for bone in model.bones:
            if bone.parent in descendants and bone.name not in descendants:
                descendants.add(bone.name)
                changed = True

    def point(value: Vec3) -> Vec3:
        return tuple(round(origin + (coordinate - origin) * factor, 4)
                     for coordinate, origin in zip(value, CORE))

    for bone in model.bones:
        if bone.name not in descendants:
            continue
        bone.pivot = point(bone.pivot)
        for cube in bone.cubes:
            cube.origin = point(cube.origin)
            cube.size = tuple(round(value * factor, 4) for value in cube.size)
            if cube.pivot is not None:
                cube.pivot = point(cube.pivot)
            cube.inflate = round(cube.inflate * factor, 4)


def tidal_breaker(palette: WeaponPalette) -> Built:
    """The Tidal Breaker (see the module notes)."""
    model = Model(NAME)
    root = Part(model, "weapon", None, (0.0, 0.0, 0.0))
    _shaft(root)
    head = _core(root)
    _tide(head)
    _crest(head)
    # The accepted aquarium concept calls for a genuinely oversized, shoulder-filling water head.
    # Scale the complete head assembly only; keep the plain shaft, collar and hand positions intact.
    _enlarge_head(model, factor=1.28)
    return Built(model, Rig({}))


# ---------------------------------------------------------------------------------------------------------------
# Animations
# ---------------------------------------------------------------------------------------------------------------

#: The head's animations and their lengths, seconds. ``idle`` and ``sprint`` loop; ``charge`` (one second) is
#: scrubbed by the charge reached and ``pressure`` (five seconds) by the Ocean Pressure stacks (0..5); the rest are
#: played from the moment their move starts and hold their last frame.
#: The one-shots run as long as their moves (``WarriorSpecs.TIDAL_BREAKER``: equip 22 ticks, the first two light
#: swings 16 and the third, ``finisher``, 18, the overhead 28, the air slam 22, the charged slam 24, Tidal Impact 32
#: with its slam at tick 18) and World Tidebreaker as long as its raise, slam and recovery (``TideRules``: 40 + 16).
LENGTHS = {"idle": IDLE_LENGTH, "equip": 1.1, "sprint": 1.0, "swing": 0.8, "finisher": 0.9, "heavy": 1.4,
           "charge": 1.0, "charged": 1.2, "crit": 0.5, "landing": 1.1, "special": 1.6, "ultimate": 2.8,
           "pressure": float(PRESSURE_STACKS)}
#: When Tidal Impact and World Tidebreaker slam down, seconds into their animations.
SPECIAL_SLAM = 0.9
WORLD_SLAM = 2.0
LOOPS = ("idle", "sprint")
HOLD = "hold_on_last_frame"
X_TURN = 0


def _idle() -> Clip:
    clip = Clip(IDLE_LENGTH, True)
    clip.rot("whirl", spin(IDLE_LENGTH, -3.0, X_TURN))
    clip.rot("line_0", spin(IDLE_LENGTH, 1.0, 1))
    clip.rot("line_1", spin(IDLE_LENGTH, -2.0, 2))
    # The chamber's bubbles are embedded in the water volume, not orbiting outside the hammer.
    for index in range(3):
        clip.pos(f"fish_{index}", wave(IDLE_LENGTH, 3.0, (0.0, 0.22, 0.0), phase=index * 1.7))
        clip.rot(f"fish_{index}", wave(IDLE_LENGTH, 3.0, axis_value(1, 5.0 if index % 2 == 0 else -5.0), phase=index * 1.7))
        clip.rot(f"fish_tail_{index}", wave(IDLE_LENGTH, 2.5, axis_value(1, 18.0), phase=index * 1.25))
    clip.scale("orb_core_tide", wave(IDLE_LENGTH, 2.0, (0.08, 0.08, 0.08), rest=ONE))
    clip.scale("orb_tide_shell", wave(IDLE_LENGTH, 3.0, (0.025, 0.025, 0.025), phase=1.0, rest=ONE))
    clip.scale("liquid_tide", wave(IDLE_LENGTH, 3.0, (0.03, 0.0, 0.03), rest=ONE))
    clip.scale("liquid_crest", wave(IDLE_LENGTH, 2.0, (0.03, 0.0, 0.03), phase=2.0, rest=ONE))
    # The veins flash in turn: a short swell every few seconds, each at its own moment.
    for index, (bone, at) in enumerate((("channel_tide", 1.1), ("channel_crest", 3.2), ("channel_shaft", 4.6))):
        clip.scale(bone, [(0.0, ONE), (at, ONE), (at + 0.12, (1.35, 1.0, 1.35)), (at + 0.4, ONE),
                          (IDLE_LENGTH, ONE)])
    return clip


def _equip() -> Clip:
    length = LENGTHS["equip"]
    clip = Clip(length, HOLD)
    # Lifted (the swing lands at tick 11), the core lights and the whirl spins up.
    clip.scale("orb_core_tide", [(0.0, uniform(0.3)), (0.55, uniform(1.4)), (length, ONE)])
    clip.scale("orb_tide_shell", [(0.0, uniform(0.6)), (0.6, uniform(1.08)), (length, ONE)])
    clip.rot("whirl", [(0.0, ZERO), (length, axis_value(X_TURN, -720.0))])
    for bone in ("liquid_tide", "liquid_crest"):
        clip.scale(bone, [(0.0, (0.6, 0.6, 0.6)), (0.6, (1.06, 1.06, 1.06)), (length, ONE)])
    return clip


def _sprint() -> Clip:
    clip = Clip(1.0, True)
    clip.scale("liquid_tide", wave(1.0, 0.5, (0.0, 0.0, 0.06), rest=ONE))
    clip.scale("liquid_crest", wave(1.0, 0.5, (0.0, 0.0, 0.06), phase=1.0, rest=ONE))
    return clip


def _flare(length: float, peak: float, size: float, spins: float) -> Clip:
    """A strike's light: the core swells and the whirl races through the blow, the veins flare, it settles."""
    clip = Clip(length, HOLD)
    clip.scale("orb_core_tide", [(0.0, ONE), (peak * 0.6, uniform(1.0 + (size - 1.0) * 0.4)),
                                 (peak, uniform(size), "linear"), (min(length, peak + 0.25), uniform(1.1)),
                                 (length, ONE)])
    clip.rot("whirl", [(0.0, ZERO), (peak, axis_value(X_TURN, -180.0 * spins)), (length, axis_value(X_TURN,
                                                                                                 -360.0 * spins))])
    for bone in ("channel_tide", "channel_crest"):
        clip.scale(bone, [(0.0, ONE), (peak, (1.5, 1.0, 1.5)), (length, ONE)])
    clip.scale("orb_tide_shell", pulse(max(0.0, peak - 0.05), peak + 0.04, min(length, peak + 0.35),
                                       1.0 + (size - 1.0) * 0.3))
    return clip


def _charge() -> Clip:
    """Scrubbed by the charge: a whirlpool forms round the head (the whirl races ever faster, the shell swells), and
    at full charge the shell pulses."""
    clip = Clip(1.0)
    clip.rot("whirl", [(share / 10.0, axis_value(X_TURN, -900.0 * (share / 10.0) ** 2)) for share in range(11)])
    clip.scale("orb_tide_shell", [(0.0, ONE), (0.6, uniform(1.12)), (0.9, uniform(1.22)), (0.95, uniform(1.3)),
                                  (1.0, uniform(1.24))])
    clip.scale("orb_core_tide", [(0.0, ONE), (0.5, uniform(1.2)), (1.0, uniform(1.5))])
    return clip


def _special() -> Clip:
    """Tidal Impact: raised, the core spins faster and faster, the sections open, the shell swells; the slam (at
    0.9 s, the move's tick 18) flashes everything, and it settles."""
    length = LENGTHS["special"]
    slam = SPECIAL_SLAM
    clip = Clip(length, HOLD)
    clip.rot("whirl", [(0.0, ZERO), (0.45, axis_value(X_TURN, -360.0)), (slam, axis_value(X_TURN, -1260.0)),
                       (length, axis_value(X_TURN, -1800.0))])
    clip.scale("orb_tide_shell", [(0.0, ONE), (slam - 0.1, uniform(1.3)), (slam, uniform(1.55), "linear"),
                                  (slam + 0.2, uniform(0.95)), (length, ONE)])
    clip.scale("orb_core_tide", [(0.0, ONE), (slam - 0.1, uniform(1.6)), (slam + 0.02, uniform(1.75), "linear"),
                                 (slam + 0.3, ONE), (length, ONE)])
    for bone, sign in (("tide", 1.0), ("crest", -1.0)):
        clip.pos(bone, [(0.0, ZERO), (slam - 0.1, (0.0, sign * 0.9, 0.0)), (slam, (0.0, sign * 1.2, 0.0), "linear"),
                        (slam + 0.1, ZERO, "linear"), (length, ZERO)])
    return clip


def _ultimate() -> Clip:
    """World Tidebreaker: the hammer raised for a long gathering (the shell grows huge, the whirl a blur, every
    pressure ring spinning), then the slam at 2 s (``TideRules.WORLD_RAISE_TICKS``), and the core sinks back."""
    length = LENGTHS["ultimate"]
    clip = Clip(length, HOLD)
    slam = WORLD_SLAM
    clip.rot("whirl", [(step * 0.4, axis_value(X_TURN, -720.0 * (step * 0.4) ** 1.6)) for step in range(8)])
    clip.scale("orb_tide_shell", [(0.0, ONE), (1.0, uniform(1.25)), (slam - 0.15, uniform(1.5)),
                                  (slam, uniform(1.7), "linear"), (slam + 0.2, uniform(0.95)), (length, ONE)])
    clip.scale("orb_core_tide", [(0.0, ONE), (slam - 0.15, uniform(1.7)), (slam + 0.02, uniform(1.78), "linear"),
                                 (slam + 0.3, ONE), (length, ONE)])
    for index in range(PRESSURE_STACKS):
        bone = f"pressure_{index}"
        clip.rot(bone, spin(length, 4.0 * (1 if index % 2 == 0 else -1), 2))
    for bone in ("channel_tide", "channel_crest", "channel_shaft"):
        clip.scale(bone, [(0.0, ONE), (slam - 0.1, (1.6, 1.0, 1.6)), (slam + 0.3, ONE), (length, ONE)])
    return clip


def _pressure() -> Clip:
    """Scrubbed by Ocean Pressure, 0..5: each stack lights its ring of the gauge (it swells into being and turns),
    and the core glows brighter with every one."""
    length = float(PRESSURE_STACKS)
    clip = Clip(length)
    hidden = uniform(0.0)
    for index in range(PRESSURE_STACKS):
        lit = index + 1.0
        # Shown at exactly ``lit`` once the stack is there; on the way (the shown pressure follows the real one)
        # the ring swells in past its size and settles.
        keys = [(0.0, hidden), (lit - 0.6, hidden), (lit - 0.2, uniform(1.25)), (lit, ONE)]
        clip.scale(f"pressure_{index}", keys + ([(length, ONE)] if lit < length else []))
        clip.rot(f"pressure_{index}", [(0.0, ZERO), (length, axis_value(2, 90.0 * (index + 1) * (-1) ** index))])
    clip.scale("orb_core_tide", [(0.0, uniform(0.9)), (length, uniform(1.35))])
    clip.scale("orb_tide_shell", [(0.0, ONE), (length, uniform(1.1))])
    return clip


BUILDERS = {
    "idle": _idle,
    "equip": _equip,
    "sprint": _sprint,
    "swing": lambda: _flare(LENGTHS["swing"], 0.35, 1.25, 1.0),
    # The third light swing ends the light chain: a tick longer, landing a tick later, a little brighter.
    "finisher": lambda: _flare(LENGTHS["finisher"], 0.4, 1.3, 1.0),
    "heavy": lambda: _flare(LENGTHS["heavy"], 0.7, 1.5, 1.5),
    "charge": _charge,
    "charged": lambda: _flare(LENGTHS["charged"], 0.45, 1.65, 2.0),
    "crit": lambda: _flare(LENGTHS["crit"], 0.1, 1.7, 1.0),
    "landing": lambda: _flare(LENGTHS["landing"], 0.5, 1.4, 0.5),
    "special": _special,
    "ultimate": _ultimate,
    "pressure": _pressure,
}
"""Every animation of the head, by its short name."""


def animations(built: Built) -> dict:
    """The hammer's animation file (``animation.warrior.tidal_breaker.<name>``).

    :raises ValueError: if an animation has the wrong length or loop, or moves a bone the model lacks
    """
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
            raise ValueError(f"{name} moves bones the hammer lacks: {missing}")
        entries[f"animation.warrior.{NAME}.{name}"] = clip.json()
    return {"format_version": "1.8.0", "animations": entries}
