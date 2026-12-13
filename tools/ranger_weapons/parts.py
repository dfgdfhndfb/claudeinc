"""Building blocks of the ranger's weapons, on top of the summoner armour's geometry (``box``, ``arc_z``, ``arc_y``,
``crystal``, ``horn``, ``orb``, ``hexagon``, ``strip``).

A :class:`Part` is a bone that sorts its cubes by material: plain materials (metal, wood, scales...) stay in the
part's own bone, drawn cut-out; the others go to a child bone named after their layer, so the layer config draws
them right and they still move with the part: ``pearl_<part>``, ``crystal_<part>`` (crystal, ice, lenses),
``film_<part>`` (soap film), ``channel_<part>``, ``glow_<part>`` (lamps, magma, glowing strings),
``eye_<part>``, ``membrane_<part>`` and ``liquid_<part>`` (see-through liquid, phantom bodies, translucent strings).

Shapes here add what weapons need: regular prisms (round barrels and chambers from a few boxes), rings round any
axis, swept strips along a curve (bow limbs, tentacles, serpent bodies), and anchors (empty bones the code reads).
Coordinates are Bedrock file space: pixels, y up, the barrel towards -z, the main grip at the origin.
"""

from __future__ import annotations

import math
from dataclasses import dataclass, field

from tools.summoner_armor import geometry
from tools.summoner_armor.geometry import Bone, Cube, Model, Vec3

from .materials import group_of

AXES = {"x": 0, "y": 1, "z": 2}


@dataclass
class Rig:
    """What a built weapon tells its animations: rest positions and travels of its mechanisms (pixels), keyed by
    name, plus free-form flags (``"draw": 6.0``, ``"slide_travel": 2.5``, ``"banks": 2``...)."""

    values: dict[str, object] = field(default_factory=dict)

    def __getitem__(self, key: str) -> object:
        return self.values[key]

    def __setitem__(self, key: str, value: object) -> None:
        self.values[key] = value

    def get(self, key: str, default: object = None) -> object:
        """The value of ``key``, or ``default``."""
        return self.values.get(key, default)

    def number(self, key: str, default: float = 0.0) -> float:
        """A numeric value of ``key``, or ``default``."""
        value = self.values.get(key, default)
        if not isinstance(value, (int, float)):
            raise TypeError(f"rig value {key} is not a number: {value!r}")
        return float(value)


class Part:
    """A bone of the model that routes each cube to its material's layer (see the module notes)."""

    def __init__(self, model: Model, name: str, parent: str | None, pivot: Vec3,
                 rotation: Vec3 = (0.0, 0.0, 0.0)) -> None:
        self.model = model
        self.name = name
        self.bone = model.bone(name, parent, pivot, rotation)

    @property
    def pivot(self) -> Vec3:
        """The part's pivot."""
        return self.bone.pivot

    def sub(self, name: str, pivot: Vec3, rotation: Vec3 = (0.0, 0.0, 0.0)) -> "Part":
        """A child part (moving with this one)."""
        return Part(self.model, name, self.name, pivot, rotation)

    def target(self, material: str) -> Bone:
        """The bone a cube of ``material`` goes to: the part itself, or its layer child."""
        group = group_of(material)
        if group is None or self.name.startswith(group + "_"):
            return self.bone
        return self.model.bone(f"{group}_{self.name}", self.name, self.bone.pivot)

    def box(self, center: Vec3, size: Vec3, material: str, *, rotation: Vec3 | None = None,
            inflate: float = 0.0, hide: frozenset[str] = frozenset(), engrave: int = 0, seed: int = 0) -> Cube:
        """A box centred on ``center`` (see ``geometry.box``)."""
        return geometry.box(self.target(material), center, size, material, rotation=rotation, inflate=inflate,
                            hide=hide, engrave=engrave, seed=seed)

    def span(self, start: Vec3, end: Vec3, size_a: float, size_b: float, material: str, **kwargs) -> Cube:
        """An axis-aligned box from ``start`` to ``end`` along one axis (the two points differ in one coordinate
        only), ``size_a`` by ``size_b`` across it (the first is the lower axis of the other two)."""
        diffs = [abs(e - s) for s, e in zip(start, end)]
        axis = max(range(3), key=lambda index: diffs[index])
        if sum(1 for d in diffs if d > 1e-6) != 1:
            raise ValueError(f"span from {start} to {end} does not run along one axis")
        center = tuple((s + e) / 2.0 for s, e in zip(start, end))
        others = [index for index in range(3) if index != axis]
        size = [0.0, 0.0, 0.0]
        size[axis] = diffs[axis]
        size[others[0]] = size_a
        size[others[1]] = size_b
        return self.box(center, tuple(size), material, **kwargs)

    def prism(self, center: Vec3, radius: float, length: float, material: str, *, axis: str = "z",
              sides: int = 8, spin: float = 0.0, engrave: int = 0, seed: int = 0) -> list[Cube]:
        """A regular prism of ``sides`` (an even number) along ``axis``: a round barrel, chamber or handle.

        Built as the union of ``sides / 2`` boxes, each spanning between two opposite edges (edge length by the
        across-flats width), which is exactly the polygon. Each box is a hair shorter than the last, so their end
        caps never share a plane.
        """
        if sides < 4 or sides % 2:
            raise ValueError("a prism needs an even number of sides, at least 4")
        flats = 2.0 * radius * math.cos(math.pi / sides)
        edge = 2.0 * radius * math.sin(math.pi / sides)
        cubes = []
        for index in range(sides // 2):
            angle = spin + 180.0 / (sides // 2) * index
            trim = 0.012 * index
            if axis == "z":
                size, rotation = (edge, flats, length - trim), (0.0, 0.0, angle)
            elif axis == "x":
                size, rotation = (length - trim, flats, edge), (angle, 0.0, 0.0)
            elif axis == "y":
                size, rotation = (edge, length - trim, flats), (0.0, angle, 0.0)
            else:
                raise ValueError(f"unknown axis {axis}")
            cubes.append(self.box(center, size, material, rotation=rotation if angle else None, engrave=engrave,
                                  seed=seed + index))
        return cubes

    def ring(self, center: Vec3, radius: float, thickness: float, depth: float, material: str, *,
             axis: str = "z", count: int = 12, start: float = 0.0, end: float = 360.0, seed: int = 0) -> list[Cube]:
        """A ring (or an arc of one, from ``start`` to ``end`` degrees) of ``count`` slabs round ``axis``:
        ``radius`` inside, ``thickness`` radially, ``depth`` along the axis.

        Angles: about z, 0 is +x and 90 is +y; about y, 0 is +x and 90 is +z; about x, 0 is +z and 90 is +y.
        """
        bone = self.target(material)
        if axis == "z":
            return geometry.arc_z(bone, center, radius, start, end, count, depth, thickness, material,
                                  hide_inner=False, seed=seed)
        if axis == "y":
            return geometry.arc_y(bone, center, radius, start, end, count, depth, thickness, material,
                                  hide_inner=False, seed=seed)
        if axis != "x":
            raise ValueError(f"unknown axis {axis}")
        cubes = []
        step = (end - start) / count
        chord = 2.0 * radius * math.sin(math.radians(abs(step)) / 2.0) * 1.08 + 0.05
        for index in range(count):
            angle = math.radians(start + step * (index + 0.5))
            mid = (center[0], center[1] + (radius + thickness / 2.0) * math.sin(angle),
                   center[2] + (radius + thickness / 2.0) * math.cos(angle))
            # A turn about x of +t carries +z towards +y: the slab's length lies along the ring's tangent.
            cubes.append(geometry.box(bone, mid, (depth, thickness, chord), material,
                                      rotation=(90.0 + math.degrees(angle), 0.0, 0.0), seed=seed + index))
        return cubes

    def sweep(self, points: list[Vec3], width: float | list[float], depth: float | list[float], material: str, *,
              overlap: float = 0.35, seed: int = 0, engrave: int = 0) -> list[Cube]:
        """Slabs along a polyline in one x-y or y-z plane (bow limbs, tentacles, serpent bodies), each joint
        overlapped so the curve reads as one piece. ``width`` and ``depth`` may taper (a value per segment):
        in the y-z plane ``width`` runs along x; in the x-y plane ``depth`` runs along z."""
        segments = len(points) - 1
        if segments < 1:
            raise ValueError("a sweep needs at least two points")
        widths = width if isinstance(width, list) else [width] * segments
        depths = depth if isinstance(depth, list) else [depth] * segments
        if len(widths) != segments or len(depths) != segments:
            raise ValueError("a sweep needs one width and one depth per segment")
        cubes = []
        bone = self.target(material)
        for index, (first, second) in enumerate(zip(points, points[1:])):
            delta = [b - a for a, b in zip(first, second)]
            length = math.sqrt(sum(d * d for d in delta))
            if length < 1e-6:
                continue
            unit = [d / length for d in delta]
            start = tuple(a - u * overlap for a, u in zip(first, unit))
            end = tuple(b + u * overlap for b, u in zip(second, unit))
            planar = abs(end[0] - start[0]) < 1e-6 or abs(end[2] - start[2]) < 1e-6
            if planar:
                cube = geometry.strip(bone, start, end, widths[index], depths[index], material, seed=seed + index)
            else:
                cube = self.rod(start, end, widths[index], depths[index], material, seed=seed + index)
            cube.engrave = engrave
            cubes.append(cube)
        return cubes

    def rod(self, start: Vec3, end: Vec3, width: float, height: float, material: str, *, seed: int = 0,
            engrave: int = 0) -> Cube:
        """A box from ``start`` to ``end`` in any direction, ``width`` by ``height`` across.

        Laid along z and turned: a Bedrock turn of x then y (applied x first) carries +z to
        ``(-cos x sin y, sin x, cos x cos y)``, so ``x = asin(dy)`` and ``y = atan2(-dx, dz)``.
        """
        delta = [b - a for a, b in zip(start, end)]
        length = math.sqrt(sum(d * d for d in delta))
        if length < 1e-6:
            raise ValueError("a rod needs two different points")
        dx, dy, dz = (d / length for d in delta)
        pitch = math.degrees(math.asin(max(-1.0, min(1.0, dy))))
        yaw = math.degrees(math.atan2(-dx, dz))
        centre = tuple((a + b) / 2.0 for a, b in zip(start, end))
        return self.box(centre, (width, height, length), material, rotation=(pitch, yaw, 0.0), seed=seed,
                        engrave=engrave)

    def hexagon(self, center: Vec3, radius: float, thickness: float, material: str, *, facing: str = "z",
                spin: float = 0.0) -> list[Cube]:
        """A flat hexagon (see ``geometry.hexagon``)."""
        return geometry.hexagon(self.target(material), center, radius, thickness, material, facing=facing,
                                spin=spin)

    def orb(self, name: str, center: Vec3, radius: float) -> Bone:
        """An energy orb drawn as a soap-film sphere (its name must start with ``orb_``)."""
        if not name.startswith("orb_"):
            raise ValueError(f"orb bones are named orb_*, not {name}")
        return geometry.orb(self.model, name, self.name, center, radius)

    def crystal(self, name: str, base: Vec3, length: float, width: float, tilt: Vec3 = (0.0, 0.0, 0.0),
                material: str = "crystal") -> Bone:
        """A faceted crystal growing from ``base`` (its name must start with ``crystal_``)."""
        if not name.startswith("crystal_"):
            raise ValueError(f"crystal bones are named crystal_*, not {name}")
        return geometry.crystal(self.model, name, self.name, base, length, width, tilt, material)


def anchor(model: Model, name: str, parent: str, point: Vec3) -> Bone:
    """An empty bone the code reads (``grip_r``, ``grip_l``, ``muzzle``, ``eject``, ``scope_eye``)."""
    return model.bone(name, parent, point)


def arc_points(center: Vec3, radius: float, start: float, end: float, count: int, plane: str = "yz",
               squash: float = 1.0) -> list[Vec3]:
    """Points along an arc in the y-z plane (angle 0 = +z, 90 = +y) or the x-y plane (0 = +x, 90 = +y);
    ``squash`` scales the second in-plane axis (z or x)."""
    points = []
    for index in range(count + 1):
        angle = math.radians(start + (end - start) * index / count)
        if plane == "yz":
            points.append((center[0], center[1] + radius * math.sin(angle),
                           center[2] + radius * math.cos(angle) * squash))
        elif plane == "xy":
            points.append((center[0] + radius * math.cos(angle) * squash, center[1] + radius * math.sin(angle),
                           center[2]))
        else:
            raise ValueError(f"unknown plane {plane}")
    return points


def bezier(points: list[Vec3], count: int) -> list[Vec3]:
    """``count + 1`` points along the Bézier curve of control ``points``."""
    result = []
    for index in range(count + 1):
        t = index / count
        layer = list(points)
        while len(layer) > 1:
            layer = [tuple(a + (b - a) * t for a, b in zip(p, q)) for p, q in zip(layer, layer[1:])]
        result.append(layer[0])
    return result


def taper(start: float, end: float, count: int) -> list[float]:
    """``count`` values from ``start`` to ``end`` (one per segment of a sweep)."""
    if count == 1:
        return [start]
    return [start + (end - start) * index / (count - 1) for index in range(count)]
