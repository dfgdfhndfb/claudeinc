"""The six weapons the Gate of a Thousand Bubbles fires (``docs/ULTIMATES_EXPANSION.md``): models
``geo/ranger/projectile/gate_<name>`` the client finds through ``ProjectileModels`` (visuals ``BUBBLE_LANCE``,
``PRISMATIC_ORB``, ``ABYSSAL_SPHERE``, ``FOAM_BOMB``, ``HOMING_BUBBLE``, ``CLUSTER_BUBBLE``), each with a ``fly`` loop.

Each has its own silhouette, so the barrage reads at a distance:

* **lance**: long and thin; dense blue water drawn out in a soap-film sleeve, a long crystal point, silver
  collars;
* **prism orb**: the largest; a clear rainbow sphere with three rings of light turning inside it round a prism;
* **abyss sphere**: a dark blue sphere with a whirlpool of cyan, violet and magenta light turning inside it,
  broken arcs of dark silver round it;
* **foam bomb**: a lumpy ball of dense white foam with a warm glow in its cracks and small bubbles clinging on;
* **homing bubble**: a sleek bubble with a lit seeker eye, three swept fins of rainbow light and a waving tail;
* **cluster bubble**: seven bubbles bundled by two silver straps, glowing seams between them, straining apart.

They fly towards -z with their middle at the origin, painted in the expansion's palettes
(``palette.EXPANSION_PALETTES``).
"""

from __future__ import annotations

import math
from collections.abc import Callable

from tools.summoner_armor.geometry import Model

from .clips import ONE, Clip, spin, wave
from .kit import Built
from .palette import WeaponPalette
from .parts import Part, Rig
from .tidal import spiral_arm

#: Length of every gate projectile's fly loop, seconds.
FLY = 1.0


def _start(name: str) -> tuple[Model, Part]:
    model = Model(f"ranger_projectile_{name}")
    return model, Part(model, "root", None, (0.0, 0.0, 0.0))


def gate_lance(palette: WeaponPalette) -> Built:
    """The lance: 17 pixels from point to tail, dense blue water drawn out into a lance, a long crystal point,
    a soap film stretched over it like a bubble pulled long."""
    model, root = _start("gate_lance")
    body = root.sub("body", (0.0, 0.0, 0.0))
    # The dense core, swelling in the middle like a stretched drop, and its lit heart.
    for index, (radius, length) in enumerate(((0.95, 5.0), (0.8, 8.0), (0.6, 11.0))):
        body.prism((0.0, 0.0, 1.2), radius, length, "jelly", sides=8, spin=22.5 * index, seed=index)
    body.span((0.0, 0.0, 6.8), (0.0, 0.0, -5.0), 0.28, 0.28, "channel")
    # The point: crystal in narrowing tiers, longer than the collar is wide.
    tiers = ((1.6, 1.4, -4.9), (1.2, 1.4, -6.2), (0.8, 1.3, -7.4), (0.4, 1.0, -8.4))
    for index, (width, length, z) in enumerate(tiers):
        turn = 45.0 if index % 2 == 0 else 0.0
        body.box((0.0, 0.0, z), (width, width, length), "crystal", rotation=(0.0, 0.0, turn), seed=index)
    # Silver collars behind the point and at the tail.
    body.prism((0.0, 0.0, -4.1), 1.2, 0.5, "trim", sides=8)
    body.prism((0.0, 0.0, 7.0), 0.85, 0.6, "trim", sides=8, seed=3)
    # The sleeve: one layer of film, tapering at both ends.
    sleeve = root.sub("sleeve", (0.0, 0.0, 1.2))
    sleeve.prism((0.0, 0.0, 1.2), 1.25, 7.5, "film", sides=8, spin=11.25)
    sleeve.prism((0.0, 0.0, 1.2), 1.05, 10.0, "film", sides=8, spin=33.75, seed=1)
    # Two small bubbles shed behind it.
    for index, (z, radius) in enumerate(((8.3, 0.45), (9.4, 0.3))):
        tail = root.sub(f"bead_{index}", (0.0, 0.0, z))
        tail.orb(f"orb_bead_{index}", (0.0, 0.0, z), radius)
    return Built(model, Rig({}))


def gate_prism_orb(palette: WeaponPalette) -> Built:
    """The prism orb: a rainbow sphere 7.4 pixels across, three rings of light turning inside round a prism."""
    model, root = _start("gate_prism_orb")
    shell = root.sub("shell", (0.0, 0.0, 0.0))
    shell.orb("orb_prism", (0.0, 0.0, 0.0), 3.7)
    prism = root.sub("prism", (0.0, 0.0, 0.0))
    prism.crystal("crystal_prism_up", (0.0, 0.0, 0.0), 1.9, 0.9)
    prism.crystal("crystal_prism_down", (0.0, 0.0, 0.0), 1.9, 0.9, (180.0, 0.0, 0.0))
    prism.box((0.0, 0.0, 0.0), (0.5, 0.5, 0.5), "glow", rotation=(45.0, 45.0, 0.0))
    for index, (axis, radius) in enumerate((("z", 2.3), ("x", 2.0), ("y", 1.7))):
        ring = root.sub(f"ring_{index}", (0.0, 0.0, 0.0))
        ring.ring((0.0, 0.0, 0.0), radius, 0.2, 0.26, f"channel:{index}", axis=axis, count=14)
    # An outer halo ring, a thin band of silver just outside the sphere, tilted.
    halo = root.sub("halo", (0.0, 0.0, 0.0), (20.0, 0.0, 15.0))
    halo.ring((0.0, 0.0, 0.0), 4.0, 0.18, 0.22, "trim", axis="z", count=20)
    return Built(model, Rig({}))


def gate_abyss_sphere(palette: WeaponPalette) -> Built:
    """The abyss sphere: a dark blue bubble 6.4 pixels across with a whirlpool turning inside it."""
    model, root = _start("gate_abyss_sphere")
    shell = root.sub("shell", (0.0, 0.0, 0.0))
    shell.orb("orb_abyss", (0.0, 0.0, 0.0), 3.2)
    vortex = root.sub("vortex", (0.0, 0.0, 0.0))
    for index, material in enumerate(("channel", "channel:1", "channel:2")):
        spiral_arm(vortex, (0.0, 0.0, -0.5), 2.6, 0.35, 330.0, index * 120.0, 1.0, material,
                   thickness=(0.3, 0.14))
    vortex.orb("orb_core_abyss", (0.0, 0.0, 0.3), 0.8)
    # Broken arcs of dark silver round the sphere, across the flight, so it reads as a sphere edge-on too.
    arcs = root.sub("arcs", (0.0, 0.0, 0.0))
    for index, (start, end) in enumerate(((20.0, 150.0), (200.0, 330.0))):
        arcs.ring((0.0, 0.0, 0.0), 3.4, 0.28, 0.4, "dark_silver", axis="z", count=7, start=start, end=end,
                  seed=index * 10)
    arcs.ring((0.0, 0.0, 0.0), 3.45, 0.2, 0.3, "channel", axis="x", count=7, start=60.0, end=120.0)
    arcs.ring((0.0, 0.0, 0.0), 3.45, 0.2, 0.3, "channel:1", axis="x", count=7, start=240.0, end=300.0)
    return Built(model, Rig({}))


#: The foam bomb's lumps round its ball: (direction, distance, radius).
FOAM_LUMPS = (
    ((1.0, 0.3, 0.2), 2.4, 1.5), ((-1.0, 0.4, -0.3), 2.3, 1.6), ((0.2, 1.0, 0.3), 2.4, 1.4),
    ((-0.3, -1.0, 0.2), 2.3, 1.5), ((0.3, 0.1, 1.0), 2.4, 1.3), ((-0.2, -0.3, -1.0), 2.4, 1.5),
    ((0.7, 0.7, -0.6), 2.5, 1.1), ((-0.6, -0.7, 0.7), 2.4, 1.1),
)
#: Bubbles clinging to the foam: (direction, radius).
FOAM_BUBBLES = (((0.8, 0.9, -0.3), 0.7), ((-1.0, 0.2, 0.6), 0.55), ((0.2, -1.0, -0.8), 0.6),
                ((0.9, -0.4, 0.9), 0.45), ((-0.5, 1.0, -0.7), 0.4), ((-0.4, -0.6, 1.0), 0.5))


def _unit(vector: tuple[float, float, float]) -> tuple[float, float, float]:
    length = math.sqrt(sum(c * c for c in vector))
    return (vector[0] / length, vector[1] / length, vector[2] / length)


def _blob(part: Part, centre: tuple[float, float, float], radius: float, material: str, seed: int, *,
          axes: str = "xyz", sides: int = 8) -> None:
    """A rounded lump: regular prisms crossing at the centre, one along each of ``axes``."""
    for index, axis in enumerate(axes):
        part.prism(centre, radius, radius * 1.55, material, axis=axis, sides=sides, spin=90.0 / sides * (seed % 2),
                   seed=seed * 3 + index)


def gate_foam_bomb(palette: WeaponPalette) -> Built:
    """The foam bomb: about 7.5 pixels across, a lumpy ball of dense foam round a warm glow that shows in the
    cracks between its lumps, small bubbles clinging on."""
    model, root = _start("gate_foam_bomb")
    body = root.sub("body", (0.0, 0.0, 0.0))
    heart = body.sub("heart", (0.0, 0.0, 0.0))
    heart.box((0.0, 0.0, 0.0), (3.4, 3.4, 3.4), "glow", rotation=(45.0, 0.0, 45.0))
    lumps = body.sub("lumps", (0.0, 0.0, 0.0))
    _blob(lumps, (0.0, 0.0, 0.0), 2.35, "foam", 0)
    for index, (direction, distance, radius) in enumerate(FOAM_LUMPS):
        x, y, z = _unit(direction)
        # Small lumps need only two prisms, set across the way they stick out.
        axes = "yz" if abs(x) >= max(abs(y), abs(z)) else "xz" if abs(y) >= abs(z) else "xy"
        _blob(lumps, (x * distance, y * distance, z * distance), radius, "foam", index + 1, axes=axes, sides=6)
    for index, (direction, radius) in enumerate(FOAM_BUBBLES):
        x, y, z = _unit(direction)
        reach = 3.4 + radius * 0.4
        body.orb(f"orb_foam_{index}", (x * reach, y * reach, z * reach), radius)
    return Built(model, Rig({}))


def gate_homing_bubble(palette: WeaponPalette) -> Built:
    """The homing bubble: a bubble 3.8 pixels across with a lit seeker eye, three swept fins of rainbow light and
    a waving tail; about 11 pixels from its nose to the tail's tip."""
    model, root = _start("gate_homing_bubble")
    body = root.sub("body", (0.0, 0.0, 0.0))
    body.orb("orb_homing", (0.0, 0.0, -2.4), 1.9)
    eye = body.sub("eye", (0.0, 0.0, -3.0))
    eye.box((0.0, 0.0, -3.0), (0.55, 0.55, 0.55), "glow", rotation=(45.0, 45.0, 0.0))
    body.prism((0.0, 0.0, -0.35), 0.8, 0.5, "trim", sides=8)
    for index in range(3):
        # Each fin is a swept plate standing out along its bone's +y, the bone turned round the flight axis.
        fin = body.sub(f"fin_{index}", (0.0, 0.0, -0.2), (0.0, 0.0, 120.0 * index))
        fin.box((0.0, 1.05, 1.4), (0.1, 0.8, 2.4), f"channel:{index}", rotation=(-34.0, 0.0, 0.0))
        fin.box((0.0, 1.45, 2.2), (0.08, 0.5, 1.4), f"channel:{index}", rotation=(-34.0, 0.0, 0.0), seed=index)
    parent, z = body, 0.0
    for index, (length, width) in enumerate(((2.4, 0.6), (2.2, 0.45), (2.0, 0.3))):
        tail = parent.sub(f"tail_{index}", (0.0, 0.0, z))
        tail.span((0.0, 0.0, z), (0.0, 0.0, z + length + 0.15), width, width, "jelly")
        tail.span((0.0, 0.0, z), (0.0, 0.0, z + length + 0.15), width * 0.45, width * 0.45, f"channel:{index}")
        parent, z = tail, z + length
    return Built(model, Rig({}))


#: The cluster's outer bubbles round its middle one: (direction, radius).
CLUSTER_BUDS = (((1.0, 0.0, 0.0), 1.2), ((-1.0, 0.1, 0.0), 1.15), ((0.0, 1.0, 0.1), 1.1), ((0.1, -1.0, 0.0), 1.2),
                ((0.0, 0.1, 1.0), 1.05), ((0.0, -0.1, -1.0), 1.15))


def gate_cluster_bubble(palette: WeaponPalette) -> Built:
    """The cluster bubble: seven bubbles about 6.5 pixels across, bound by two silver straps, glowing at the
    seams where they will split."""
    model, root = _start("gate_cluster_bubble")
    middle = root.sub("middle", (0.0, 0.0, 0.0))
    middle.orb("orb_cluster_middle", (0.0, 0.0, 0.0), 1.45)
    for index, (direction, radius) in enumerate(CLUSTER_BUDS):
        x, y, z = _unit(direction)
        reach = 1.45 + radius * 0.75
        centre = (x * reach, y * reach, z * reach)
        bud = root.sub(f"bud_{index}", centre)
        bud.orb(f"orb_bud_{index}", centre, radius)
        # A glowing seam between the bud and the middle bubble.
        seam = (x * 1.5, y * 1.5, z * 1.5)
        across = tuple(0.9 if abs(component) < 0.5 else 0.14 for component in (x, y, z))
        bud.box(seam, across, "channel" if index % 2 == 0 else "channel:1", seed=index)
    straps = root.sub("straps", (0.0, 0.0, 0.0))
    straps.ring((0.0, 0.0, 0.0), 2.95, 0.22, 0.34, "trim", axis="x", count=16)
    straps.ring((0.0, 0.0, 0.0), 3.0, 0.22, 0.34, "trim", axis="y", count=16, seed=20)
    return Built(model, Rig({}))


BUILDERS: dict[str, Callable[[WeaponPalette], Built]] = {
    "gate_lance": gate_lance, "gate_prism_orb": gate_prism_orb, "gate_abyss_sphere": gate_abyss_sphere,
    "gate_foam_bomb": gate_foam_bomb, "gate_homing_bubble": gate_homing_bubble,
    "gate_cluster_bubble": gate_cluster_bubble,
}
"""Every gate projectile's builder, by model name."""


def fly(name: str, built: Built) -> Clip:
    """A gate projectile's ``fly`` loop (one second, seamless).

    :raises KeyError: for a model that is not a gate projectile
    """
    clip = Clip(FLY, True)
    if name == "gate_lance":
        clip.rot("body", spin(FLY, 1.0, 2))
        clip.scale("sleeve", wave(FLY, 0.25, (0.06, 0.06, -0.03), rest=ONE))
        for index in range(2):
            clip.pos(f"bead_{index}", wave(FLY, 0.5, (0.0, 0.0, 0.5), phase=index * 1.6))
    elif name == "gate_prism_orb":
        for index, (axis, turns) in enumerate(((2, 1.0), (0, -1.0), (1, 2.0))):
            clip.rot(f"ring_{index}", spin(FLY, turns, axis))
        clip.rot("prism", spin(FLY, 0.5, 1))
        clip.rot("halo", spin(FLY, -0.25, 2))
        clip.scale("orb_prism", wave(FLY, 0.5, (0.04, 0.04, 0.04), rest=ONE))
    elif name == "gate_abyss_sphere":
        clip.rot("vortex", spin(FLY, -2.0, 2))
        clip.rot("arcs", spin(FLY, 0.5, 2))
        clip.scale("orb_core_abyss", wave(FLY, 0.25, (0.18, 0.18, 0.18), rest=ONE))
    elif name == "gate_foam_bomb":
        clip.rot("body", [(0.0, (0.0, 0.0, 0.0), "linear"), (0.5, (180.0, 90.0, 0.0), "linear"),
                          (FLY, (360.0, 180.0, 0.0), "linear")])
        clip.scale("lumps", wave(FLY, 0.5, (0.05, -0.04, 0.05), rest=ONE))
        clip.scale("heart", wave(FLY, 0.25, (0.08, 0.08, 0.08), rest=ONE))
        for index in range(len(FOAM_BUBBLES)):
            clip.scale(f"orb_foam_{index}", wave(FLY, 0.5, (0.1, 0.1, 0.1), phase=index * 1.1, rest=ONE))
    elif name == "gate_homing_bubble":
        clip.rot("body", spin(FLY, 1.0, 2))
        for index in range(3):
            clip.rot(f"tail_{index}", wave(FLY, 0.5, (8.0 + index * 4.0, 10.0 + index * 5.0, 0.0),
                                           phase=-index * 0.9))
            clip.rot(f"fin_{index}", wave(FLY, 0.25, (5.0, 0.0, 0.0), phase=index * 2.1))
        clip.scale("eye", wave(FLY, 0.25, (0.25, 0.25, 0.25), rest=ONE))
    elif name == "gate_cluster_bubble":
        clip.rot("straps", spin(FLY, 0.5, 2))
        clip.scale("middle", wave(FLY, 0.5, (0.05, 0.05, 0.05), rest=ONE))
        for index, (direction, _) in enumerate(CLUSTER_BUDS):
            x, y, z = _unit(direction)
            # Each bud strains outwards and is pulled back, out of step with the others: it is about to split.
            clip.pos(f"bud_{index}", wave(FLY, 0.5, (x * 0.35, y * 0.35, z * 0.35), phase=index * 1.05))
    else:
        raise KeyError(f"{name} is not a gate projectile")
    bones = {bone.name for bone in built.model.bones}
    missing = sorted(set(clip.bones) - bones)
    if missing:
        raise ValueError(f"{name} fly moves bones it lacks: {missing}")
    return clip
