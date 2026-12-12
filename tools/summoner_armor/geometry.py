"""Model building blocks in Bedrock geometry file space: pixels, y up, the ground at 0, the player facing -z.

A ``Model`` is a tree of ``Bone``s holding ``Cube``s. Builders here make the shapes armour is made of: curved
plates from many slim slabs, rings, crystals with faceted tips, channel strips. Every cube carries a material name
and painting hints; ``atlas.py`` lays out and paints its faces.
"""

from __future__ import annotations

import math
from dataclasses import dataclass, field

Vec3 = tuple[float, float, float]

#: File face names, and the cube dimensions (by axis index) each face spans: (across, down).
FACES: dict[str, tuple[int, int]] = {
    "north": (0, 1), "south": (0, 1), "east": (2, 1), "west": (2, 1), "up": (0, 2), "down": (0, 2),
}


@dataclass
class Cube:
    """One box. ``hide`` lists file faces left out (hidden against the body or other plates)."""

    origin: Vec3
    size: Vec3
    material: str
    inflate: float = 0.0
    rotation: Vec3 | None = None
    pivot: Vec3 | None = None
    hide: frozenset[str] = frozenset()
    engrave: int = 0
    seed: int = 0
    uv: dict[str, tuple[int, int, int, int]] = field(default_factory=dict)


@dataclass
class Bone:
    """One bone: a name (its material is picked by name patterns in the layer config), a pivot and cubes."""

    name: str
    parent: str | None
    pivot: Vec3
    rotation: Vec3 = (0.0, 0.0, 0.0)
    cubes: list[Cube] = field(default_factory=list)


class Model:
    """A model under construction; bone names are unique."""

    def __init__(self, name: str) -> None:
        self.name = name
        self.bones: list[Bone] = []
        self._by_name: dict[str, Bone] = {}

    def bone(self, name: str, parent: str | None, pivot: Vec3, rotation: Vec3 = (0.0, 0.0, 0.0)) -> Bone:
        """Adds a bone (or returns it if it exists with the same parent)."""
        if name in self._by_name:
            existing = self._by_name[name]
            if existing.parent != parent:
                raise ValueError(f"bone {name} already exists under {existing.parent}")
            return existing
        if parent is not None and parent not in self._by_name:
            raise ValueError(f"bone {name} names a missing parent {parent}")
        bone = Bone(name, parent, pivot, rotation)
        self.bones.append(bone)
        self._by_name[name] = bone
        return bone

    def get(self, name: str) -> Bone:
        """The bone named ``name``."""
        return self._by_name[name]

    def has(self, name: str) -> bool:
        """Whether a bone is named ``name``."""
        return name in self._by_name

    def cube_count(self) -> int:
        """How many cubes the model has."""
        return sum(len(bone.cubes) for bone in self.bones)


def box(bone: Bone, center: Vec3, size: Vec3, material: str, *, rotation: Vec3 | None = None,
        inflate: float = 0.0, hide: frozenset[str] = frozenset(), engrave: int = 0, seed: int = 0) -> Cube:
    """A cube centred on ``center`` (turning about its own centre when rotated)."""
    origin = (center[0] - size[0] / 2.0, center[1] - size[1] / 2.0, center[2] - size[2] / 2.0)
    cube = Cube(origin=tuple(round(v, 4) for v in origin), size=tuple(round(v, 4) for v in size),
                material=material, inflate=inflate,
                rotation=None if rotation is None or rotation == (0.0, 0.0, 0.0) else rotation,
                pivot=None if rotation is None else tuple(round(v, 4) for v in center),
                hide=hide, engrave=engrave, seed=seed)
    bone.cubes.append(cube)
    return cube


def arc_z(bone: Bone, center: Vec3, radius: float, start: float, end: float, count: int, depth: float,
          thickness: float, material: str, *, engrave: int = 0, hide_inner: bool = True, seed: int = 0,
          overlap: float = 1.08) -> list[Cube]:
    """
    A curved plate bent round the z axis (seen from the front): ``count`` slabs from angle ``start`` to ``end``
    (degrees, 0 = +x, 90 = +y) at ``radius`` round ``center``, each ``depth`` deep along z and ``thickness`` thick.
    """
    cubes = []
    step = (end - start) / count
    chord = 2.0 * radius * math.sin(math.radians(abs(step)) / 2.0) * overlap + 0.05
    for index in range(count):
        angle = start + step * (index + 0.5)
        rad = math.radians(angle)
        mid = (center[0] + (radius + thickness / 2.0) * math.cos(rad),
               center[1] + (radius + thickness / 2.0) * math.sin(rad), center[2])
        # In file space a turn about z of +t carries +y towards +x, so the slab's width lies along the tangent
        # when turned by 90 - angle.
        cubes.append(box(bone, mid, (chord, thickness, depth), material, rotation=(0.0, 0.0, 90.0 - angle),
                         hide=frozenset({"down"}) if hide_inner else frozenset(), engrave=engrave,
                         seed=seed + index))
    return cubes


def arc_y(bone: Bone, center: Vec3, radius: float, start: float, end: float, count: int, height: float,
          thickness: float, material: str, *, engrave: int = 0, hide_inner: bool = True, seed: int = 0,
          overlap: float = 1.08, squash: float = 1.0) -> list[Cube]:
    """
    A curved band round the y axis (seen from above): slabs from angle ``start`` to ``end`` (degrees, 0 = +x,
    90 = +z) at ``radius`` (times ``squash`` along z) round ``center``, each ``height`` tall.
    """
    cubes = []
    step = (end - start) / count
    for index in range(count):
        angle = start + step * (index + 0.5)
        rad = math.radians(angle)
        rx = radius + thickness / 2.0
        rz = (radius * squash) + thickness / 2.0
        mid = (center[0] + rx * math.cos(rad), center[1], center[2] + rz * math.sin(rad))
        # Chord of this slab on the (possibly squashed) ellipse.
        a0, a1 = math.radians(angle - step / 2.0), math.radians(angle + step / 2.0)
        p0 = (radius * math.cos(a0), radius * squash * math.sin(a0))
        p1 = (radius * math.cos(a1), radius * squash * math.sin(a1))
        chord = math.hypot(p1[0] - p0[0], p1[1] - p0[1]) * overlap + 0.05
        tangent = math.degrees(math.atan2(p1[1] - p0[1], p1[0] - p0[0]))
        # A turn about y of +t carries +x towards -z, so -tangent lays the slab along the band.
        cubes.append(box(bone, mid, (chord, height, thickness), material, rotation=(0.0, -tangent, 0.0),
                         engrave=engrave, seed=seed + index))
    return cubes


def crystal(model: Model, name: str, parent: str, base: Vec3, length: float, width: float,
            tilt: Vec3 = (0.0, 0.0, 0.0), material_tip: str = "crystal") -> Bone:
    """
    A crystal growing from ``base`` along +y of its own bone (turned by ``tilt``, degrees): a square shaft turned
    45 degrees (a diamond section, so its faces catch light differently) with two narrowing tips.
    """
    bone = model.bone(name, parent, base, tilt)
    shaft = length * 0.62
    box(bone, (base[0], base[1] + shaft / 2.0, base[2]), (width, shaft, width), material_tip,
        rotation=(0.0, 45.0, 0.0))
    box(bone, (base[0], base[1] + shaft + length * 0.14, base[2]), (width * 0.68, length * 0.28, width * 0.68),
        material_tip, rotation=(0.0, 45.0, 0.0))
    box(bone, (base[0], base[1] + shaft + length * 0.31, base[2]), (width * 0.34, length * 0.14, width * 0.34),
        material_tip, rotation=(0.0, 45.0, 0.0))
    return bone


def horn(model: Model, name: str, parent: str, base: Vec3, tilt: Vec3, length: float, width: float,
         curl: Vec3, segments: int = 5, material: str = "trim", taper: float = 0.18, diamond: bool = True) -> str:
    """
    A horn (or claw, tendril, spike) grown from ``base``: ``segments`` bones chained one into the next, each a
    narrowing block along its own +y, the first turned by ``tilt`` and every next one by ``curl`` more (degrees),
    so the horn bends evenly. ``taper`` is the width left at the tip, as a share of ``width``. Bones are named
    ``<name>_0`` (the root) to ``<name>_<segments-1>``; returns the tip bone's name.
    """
    if segments < 1:
        raise ValueError("a horn needs at least one segment")
    step = length / segments
    parent_name = parent
    y = base[1]
    tip_name = parent
    for index in range(segments):
        share = index / segments
        next_share = (index + 1) / segments
        size = width * (1.0 - (1.0 - taper) * (share + next_share) / 2.0)
        bone_name = f"{name}_{index}"
        bone = model.bone(bone_name, parent_name, (base[0], y, base[2]), tilt if index == 0 else curl)
        box(bone, (base[0], y + step * 0.6, base[2]), (size, step * 1.25, size), material,
            rotation=(0.0, 45.0, 0.0) if diamond else None, hide=frozenset({"down"}) if index else frozenset())
        parent_name = bone_name
        tip_name = bone_name
        y += step
    return tip_name


def orb(model: Model, name: str, parent: str, center: Vec3, radius: float) -> Bone:
    """An energy orb: a bone of one cube ``2 * radius`` across, drawn as a sphere of the bubble material when the
    layer config names it among the spheres (the pivot is its centre)."""
    bone = model.bone(name, parent, center)
    box(bone, center, (radius * 2.0, radius * 2.0, radius * 2.0), "bubble")
    return bone


def hexagon(bone: Bone, center: Vec3, radius: float, thickness: float, material: str, *,
            facing: str = "z", spin: float = 0.0) -> list[Cube]:
    """
    A flat regular hexagon of circumradius ``radius``: three slabs ``radius`` wide and ``radius * sqrt(3)`` tall,
    turned 0, 60 and 120 degrees about the hexagon's normal (``facing``: the z or x axis), plus ``spin``.
    """
    cubes = []
    tall = radius * math.sqrt(3.0)
    for index in range(3):
        angle = spin + 60.0 * index
        if facing == "z":
            cubes.append(box(bone, center, (radius, tall, thickness), material, rotation=(0.0, 0.0, angle)))
        elif facing == "x":
            cubes.append(box(bone, center, (thickness, tall, radius), material, rotation=(angle, 0.0, 0.0)))
        else:
            raise ValueError(f"a hexagon faces the z or the x axis, not {facing}")
    return cubes


def strip(bone: Bone, start: Vec3, end: Vec3, width: float, depth: float, material: str, *,
          seed: int = 0) -> Cube:
    """A straight strip (a channel line, a rib) from ``start`` to ``end``, ``width`` wide and ``depth`` deep."""
    dx, dy, dz = end[0] - start[0], end[1] - start[1], end[2] - start[2]
    length = math.sqrt(dx * dx + dy * dy + dz * dz)
    center = ((start[0] + end[0]) / 2.0, (start[1] + end[1]) / 2.0, (start[2] + end[2]) / 2.0)
    if abs(dx) > 1e-6 and abs(dz) > 1e-6:
        raise ValueError("strips run in the x-y or the y-z plane")
    # Laid along y, then tipped over: in file space a turn about z of +t carries +y towards +x, and a turn about
    # x of +t carries +y towards -z.
    roll = math.degrees(math.atan2(dx, dy)) if abs(dz) < 1e-6 else 0.0
    pitch = -math.degrees(math.atan2(dz, dy)) if abs(dx) < 1e-6 and abs(dz) >= 1e-6 else 0.0
    return box(bone, center, (width, length, depth), material, rotation=(pitch, 0.0, roll), seed=seed)
