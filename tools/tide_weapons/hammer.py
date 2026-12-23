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
* ``orbit`` (turning about y round the core) with ``float_0..3`` (small bubbles);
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
FACE_Y = 10.0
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
    shaft.prism((0.0, 0.0, (BUTT_Z + NECK_Z) / 2.0), 1.15, length, "dark", sides=8, engrave=2)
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
    """The Abyssal Tide Core: a soap-film shell round dense water with a whirlpool and a lit heart inside, rings of
    light turning on it, clasped in silver on the shaft's side and the crown's, a bubble chamber and a crystal on
    the crown; bubbles orbiting it (``orbit``)."""
    cx, cy, cz = CORE
    head = root.sub("head", CORE)
    head.orb("orb_tide_shell", CORE, 3.8)
    core = head.sub("core", CORE)
    core.orb("orb_core_tide", CORE, 1.9)
    core.box(CORE, (0.55, 0.55, 0.55), "glow", rotation=(45.0, 45.0, 0.0))
    whirl = core.sub("whirl", CORE)
    for index, material in enumerate(("jelly", "channel", "channel:1")):
        _spiral(whirl, CORE, 3.1, 0.5, 300.0, index * 120.0, material)
    for index, (axis, radius) in enumerate((("y", 3.1), ("z", 3.35))):
        line = core.sub(f"line_{index}", CORE)
        line.ring(CORE, radius, 0.14, 0.22, "channel:1" if index else "channel", axis=axis, count=14,
                  start=0.0, end=300.0)
    # Silver clasps round the shell towards the shaft and the crown, leaving the sides to the two sections.
    for start, end in ((-48.0, 48.0), (132.0, 228.0)):
        head.ring(CORE, 3.9, 0.55, 6.4, "trim", axis="x", count=7, start=start, end=end, seed=int(start))
    for z in (cz + 4.3, cz - 4.3):
        head.box((cx, cy, z), (7.2, 1.8, 0.7), "trim", seed=int(z))
    for side in (-1, 1):
        # Bubble chambers in the flanks, either side of the core.
        chamber(head, (cx + side * 3.4, cy, cz), 0.9, 1.0, axis="x", liquid="liquid", cap="trim", caps=False)
    # The crown: a chamber of bubbles and a crystal pointing on along the shaft (-z).
    chamber(head, (cx, cy, cz - 6.2), 1.45, 2.6, axis="z", liquid="liquid", cap="trim")
    head.orb("orb_crown", (cx, cy + 0.2, cz - 6.2), 0.7)
    head.crystal("crystal_crown", (cx, cy, cz - 7.7), 2.6, 1.1, (90.0, 0.0, 0.0))
    orbit = head.sub("orbit", CORE)
    for index in range(4):
        angle = math.radians(45.0 + 90.0 * index)
        point = (cx + 5.6 * math.cos(angle), cy + 0.6 * (-1) ** index, cz + 5.6 * math.sin(angle))
        bubble = orbit.sub(f"float_{index}", point)
        bubble.orb(f"orb_float_{index}", point, 0.62 - 0.06 * (index % 2))
    return head


def _section_veins(part: Part, curve: list[Vec3], depths: list[float], width: float, material: str) -> None:
    """Turquoise veins along both flanks of a wave section, a little inside its outline."""
    framed = frames(curve)
    inner = offset_curve(framed, [-d * 0.15 for d in depths])
    for side in (-1, 1):
        part.sweep([(side * (width / 2.0 + 0.04), y, z) for _, y, z in inner[1:]], 0.08, 0.3, material,
                   overlap=0.1, seed=side + 3)


def _tide(head: Part) -> None:
    """The tide face (+y): dense water swelling from the core to a massive rounded face built up in layers (a rim of
    rainbow film, a lit eye of energy in its middle), banded in silver where it leaves the core and behind the face;
    on the crown's side a frozen wave rises along it and curls over, capped with crystallised foam."""
    cx, cy, cz = CORE
    tide = head.sub("tide", (cx, cy + 2.8, cz))
    tide.prism((cx, cy + 6.1, cz), 4.85, 6.6, "jelly", axis="y", sides=12, seed=0)
    tide.prism((cx, cy + 6.0, cz), 3.0, 6.8, "dark", axis="y", sides=8, spin=22.5, seed=1)
    for index, y in enumerate((5.2, 7.4)):
        # Layers of water in the swell, their edges catching a soap film's colours.
        tide.ring((cx, cy + y, cz), 4.55, 0.42, 0.22, "film", axis="y", count=14, seed=2 + index * 20)
    tide.prism((cx, cy + 3.3, cz), 5.05, 0.7, "trim", axis="y", sides=12, seed=6)
    tide.prism((cx, cy + 9.0, cz), 5.12, 0.45, "trim", axis="y", sides=12, seed=7)
    face = tide.sub("face", (cx, FACE_Y - 1.0, cz))
    face.prism((cx, FACE_Y - 0.6, cz), 5.15, 1.1, "jelly", axis="y", sides=12, seed=8)
    face.prism((cx, FACE_Y - 0.55, cz), 5.4, 0.35, "rainbow", axis="y", sides=12, spin=7.5, seed=9)
    face.prism((cx, FACE_Y + 0.15, cz), 4.4, 0.6, "jelly:1", axis="y", sides=12, spin=15.0, seed=10)
    face.prism((cx, FACE_Y + 0.6, cz), 3.3, 0.5, "jelly:1", axis="y", sides=12, spin=7.5, seed=11)
    face.prism((cx, FACE_Y + 0.9, cz), 1.6, 0.2, "channel", axis="y", sides=8, seed=12)
    face.ring((cx, FACE_Y + 0.92, cz), 2.4, 0.24, 0.16, "channel:1", axis="y", count=12, seed=13)
    face.orb("orb_face", (cx + 1.2, FACE_Y - 0.6, cz + 2.2), 0.85)
    # The wave on the crown's side: a body of water hugging the swell, rising past the face and curling over
    # its edge, towards -z.
    wave_line = smooth_curve([(3.6, -41.8), (7.0, -43.6), (10.4, -44.2), (12.3, -42.9), (12.5, -41.0),
                              (11.6, -39.9)], 8)
    depths = [2.8 - 2.0 * index / 8 for index in range(9)]
    widths = [8.2 - 3.6 * index / 8 for index in range(9)]
    tide.sweep(wave_line, widths[:-1], depths[:-1], "jelly", overlap=0.18, seed=14)
    framed = frames(wave_line)
    foam = offset_curve(framed[2:], [d * 0.5 + 0.06 for d in depths[2:]])
    tide.sweep(foam, [w * 0.86 for w in widths[2:-1]], 0.6, "foam", overlap=0.12, seed=16)
    for index, at in enumerate((4, 6)):
        root = framed[at].offset(depths[at] * 0.5 + 0.3)
        end = (0.0, root[1] + framed[at].normal[0] * 0.9, root[2] + framed[at].normal[1] * 0.9)
        tide.rod(root, end, 0.6, 0.6, "foam", seed=20 + index)
    _section_veins(tide, wave_line, depths, 8.2 - 1.6, "channel")
    for side in (-1, 1):
        # Veins running up the flanks of the swell to the face.
        tide.rod((side * 4.86, cy + 3.8, cz + 1.2), (side * 4.86, cy + 8.6, cz + 2.4), 0.16, 0.34, "channel",
                 seed=side + 30)


def _crest(head: Part) -> None:
    """The crest (-y): dense water leaving the core, banded in silver, opening into a fan of crystallised water
    spikes (the piercing point) set in crystallised foam; on the shaft's side a frozen wave curls back under it."""
    cx, cy, cz = CORE
    crest = head.sub("crest", (cx, cy - 2.6, cz))
    crest.prism((cx, cy - 4.0, cz), 3.2, 3.0, "jelly", axis="y", sides=12, seed=1)
    crest.prism((cx, cy - 4.0, cz), 2.0, 3.2, "dark", axis="y", sides=8, spin=22.5, seed=2)
    crest.prism((cx, cy - 3.3, cz), 3.5, 0.6, "trim", axis="y", sides=12, seed=3)
    crest.prism((cx, cy - 5.5, cz), 3.0, 0.6, "trim", axis="y", sides=12, seed=4)
    # Spikes: a turn of 180 about x points a crystal down (-y); off that, they fan along z and x.
    spikes = ((0.0, 0.0, 8.0, 3.0, 180.0, 0.0), (0.0, -2.6, 6.0, 2.1, 148.0, 0.0), (0.0, 2.6, 5.4, 2.0, 214.0, 0.0),
              (1.7, -0.4, 4.2, 1.5, 180.0, -26.0), (-1.7, 0.6, 4.4, 1.5, 180.0, 26.0))
    for index, (dx, dz, length, width, tilt, roll) in enumerate(spikes):
        crest.crystal(f"crystal_crest_{index}", (cx + dx, cy - 5.6, cz + dz), length, width, (tilt, 0.0, roll),
                      material="jelly:1" if index < 3 else "jelly")
    for index in range(6):
        angle = math.tau * index / 6.0 + 0.3
        crest.box((cx + 2.6 * math.cos(angle), cy - 6.0, cz + 2.6 * math.sin(angle)), (1.7, 1.2, 1.7), "foam",
                  rotation=(15.0 * index, 37.0 * index, 0.0), seed=30 + index)
    # The frozen wave on the shaft's side, curling back under the spikes.
    curl = smooth_curve([(-3.0, -33.0), (-6.2, -31.6), (-9.0, -31.8), (-10.2, -33.6), (-9.4, -35.0)], 7)
    depths = [2.2 - 1.4 * index / 7 for index in range(8)]
    widths = [6.0 - 3.0 * index / 7 for index in range(8)]
    crest.sweep(curl, widths[:-1], depths[:-1], "jelly", overlap=0.14, seed=40)
    framed = frames(curl)
    rim = offset_curve(framed[1:], [d * 0.5 + 0.05 for d in depths[1:]])
    crest.sweep(rim, [w * 0.8 for w in widths[1:-1]], 0.4, "foam", overlap=0.1, seed=42)
    _section_veins(crest, curl, depths, 6.0 - 1.6, "channel:1")


def tidal_breaker(palette: WeaponPalette) -> Built:
    """The Tidal Breaker (see the module notes)."""
    model = Model(NAME)
    root = Part(model, "weapon", None, (0.0, 0.0, 0.0))
    _shaft(root)
    head = _core(root)
    _tide(head)
    _crest(head)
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
    clip.rot("orbit", spin(IDLE_LENGTH, 1.0, 1))
    for index in range(4):
        clip.pos(f"float_{index}", wave(IDLE_LENGTH, 3.0, (0.0, 0.6, 0.0), phase=index * 1.6))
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
    # Lifted (the swing lands at tick 11), the core lights and the whirl spins up; bubbles appear one by one.
    clip.scale("orb_core_tide", [(0.0, uniform(0.3)), (0.55, uniform(1.4)), (length, ONE)])
    clip.scale("orb_tide_shell", [(0.0, uniform(0.6)), (0.6, uniform(1.08)), (length, ONE)])
    clip.rot("whirl", [(0.0, ZERO), (length, axis_value(X_TURN, -720.0))])
    for index in range(4):
        start = 0.3 + 0.12 * index
        clip.scale(f"float_{index}", [(0.0, uniform(0.0)), (start, uniform(0.0)), (start + 0.2, uniform(1.2)),
                                      (start + 0.35, ONE), (length, ONE)])
    for bone in ("liquid_tide", "liquid_crest"):
        clip.scale(bone, [(0.0, (0.6, 0.6, 0.6)), (0.6, (1.06, 1.06, 1.06)), (length, ONE)])
    return clip


def _sprint() -> Clip:
    clip = Clip(1.0, True)
    clip.rot("orbit", spin(1.0, 1.0, 1))
    for index in range(4):
        # The bubbles stream back off the head, stretched, as it is carried at a run.
        clip.pos(f"float_{index}", wave(1.0, 0.5, (0.0, 0.0, 1.2), phase=index * 1.5))
        clip.scale(f"float_{index}", wave(1.0, 0.5, (-0.1, -0.1, 0.25), phase=index * 1.5, rest=ONE))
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
    clip.rot("orbit", [(0.0, ZERO), (1.0, axis_value(1, 540.0))])
    clip.scale("orb_tide_shell", [(0.0, ONE), (0.6, uniform(1.12)), (0.9, uniform(1.22)), (0.95, uniform(1.3)),
                                  (1.0, uniform(1.24))])
    clip.scale("orb_core_tide", [(0.0, ONE), (0.5, uniform(1.2)), (1.0, uniform(1.5))])
    for index in range(4):
        # The bubbles are drawn in towards the core as the whirlpool tightens.
        angle = math.radians(45.0 + 90.0 * index)
        inwards = (-1.8 * math.cos(angle), 0.0, -1.8 * math.sin(angle))
        clip.pos(f"float_{index}", [(0.0, ZERO), (1.0, inwards)])
    return clip


def _special() -> Clip:
    """Tidal Impact: raised, the core spins faster and faster, the sections open, the shell swells; the slam (at
    0.9 s, the move's tick 18) flashes everything, and it settles."""
    length = LENGTHS["special"]
    slam = SPECIAL_SLAM
    clip = Clip(length, HOLD)
    clip.rot("whirl", [(0.0, ZERO), (0.45, axis_value(X_TURN, -360.0)), (slam, axis_value(X_TURN, -1260.0)),
                       (length, axis_value(X_TURN, -1800.0))])
    clip.rot("orbit", [(0.0, ZERO), (slam, axis_value(1, 900.0)), (length, axis_value(1, 1080.0))])
    clip.scale("orb_tide_shell", [(0.0, ONE), (slam - 0.1, uniform(1.3)), (slam, uniform(1.55), "linear"),
                                  (slam + 0.2, uniform(0.95)), (length, ONE)])
    clip.scale("orb_core_tide", [(0.0, ONE), (slam - 0.1, uniform(1.6)), (slam + 0.02, uniform(1.75), "linear"),
                                 (slam + 0.3, ONE), (length, ONE)])
    for bone, sign in (("tide", 1.0), ("crest", -1.0)):
        clip.pos(bone, [(0.0, ZERO), (slam - 0.1, (0.0, sign * 0.9, 0.0)), (slam, (0.0, sign * 1.2, 0.0), "linear"),
                        (slam + 0.1, ZERO, "linear"), (length, ZERO)])
    for index in range(4):
        angle = math.radians(45.0 + 90.0 * index)
        out = (2.5 * math.cos(angle), 0.0, 2.5 * math.sin(angle))
        clip.pos(f"float_{index}", kick((0.0, slam, length), out))
    return clip


def _ultimate() -> Clip:
    """World Tidebreaker: the hammer raised for a long gathering (the shell grows huge, the whirl a blur, every
    pressure ring spinning), then the slam at 2 s (``TideRules.WORLD_RAISE_TICKS``), and the core sinks back."""
    length = LENGTHS["ultimate"]
    clip = Clip(length, HOLD)
    slam = WORLD_SLAM
    clip.rot("whirl", [(step * 0.4, axis_value(X_TURN, -720.0 * (step * 0.4) ** 1.6)) for step in range(8)])
    clip.rot("orbit", spin(length, 6.0, 1))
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
