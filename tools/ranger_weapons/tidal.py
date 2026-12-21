"""Shapes of the Divine Tidebreaker and its spear: curves in the bow's plane with their normals, currents wound
round them, and the spear of compressed water the bow's full draw looses (shared by its own shot in ``shots.py``
and the stand-in projectile ``tidebreaker_spear`` in ``projectiles.py``).

Coordinates are Bedrock file space (pixels, y up). Curves of the bow lie in the y-z plane; the spear flies towards
-z with its middle at the origin.
"""

from __future__ import annotations

import math
from collections.abc import Callable, Sequence
from dataclasses import dataclass

from tools.summoner_armor.geometry import Vec3

from .clips import ONE, Clip, spin, wave
from .parts import Part


@dataclass(frozen=True)
class CurvePoint:
    """A point of a curve in the y-z plane, its unit tangent and its unit normal (the tangent turned a quarter
    from +y towards +z: on a limb rising from the riser it points to the archer, the belly)."""

    point: Vec3
    tangent: tuple[float, float]
    normal: tuple[float, float]

    def offset(self, along_normal: float, x: float = 0.0) -> Vec3:
        """The point moved ``along_normal`` pixels along the normal and ``x`` pixels along x."""
        return (self.point[0] + x, self.point[1] + self.normal[0] * along_normal,
                self.point[2] + self.normal[1] * along_normal)


def frames(points: Sequence[Vec3]) -> list[CurvePoint]:
    """Every point of a polyline in the y-z plane with its tangent (central differences) and normal.

    :raises ValueError: for fewer than two points or two equal neighbours
    """
    if len(points) < 2:
        raise ValueError("a curve needs at least two points")
    result = []
    for index, point in enumerate(points):
        before = points[max(0, index - 1)]
        after = points[min(len(points) - 1, index + 1)]
        dy, dz = after[1] - before[1], after[2] - before[2]
        length = math.hypot(dy, dz)
        if length < 1e-9:
            raise ValueError(f"the curve doubles back on itself at point {index}")
        tangent = (dy / length, dz / length)
        result.append(CurvePoint(point, tangent, (-tangent[1], tangent[0])))
    return result


def smooth_curve(controls: Sequence[tuple[float, float]], segments: int, *, x: float = 0.0) -> list[Vec3]:
    """``segments + 1`` points evenly spaced along the Catmull-Rom curve through ``controls`` ((y, z) pairs in the
    bow's plane): unlike a Bézier curve it passes through every control, so a wave's curl comes out as drawn.

    :raises ValueError: for fewer than two controls or no segments
    """
    if len(controls) < 2 or segments < 1:
        raise ValueError("a curve needs at least two controls and one segment")
    padded = [controls[0], *controls, controls[-1]]
    dense: list[tuple[float, float]] = []
    steps = 24
    for index in range(1, len(padded) - 2):
        p0, p1, p2, p3 = padded[index - 1:index + 3]
        for step in range(steps):
            t = step / steps
            dense.append(tuple(0.5 * (2.0 * b + (c - a) * t + (2.0 * a - 5.0 * b + 4.0 * c - d) * t * t
                                      + (3.0 * b - a - 3.0 * c + d) * t ** 3)
                               for a, b, c, d in zip(p0, p1, p2, p3)))
    dense.append(tuple(controls[-1]))
    lengths = [0.0]
    for first, second in zip(dense, dense[1:]):
        lengths.append(lengths[-1] + math.hypot(second[0] - first[0], second[1] - first[1]))
    total = lengths[-1]
    if total < 1e-9:
        raise ValueError("a curve needs controls that are not all the same point")
    result = []
    cursor = 0
    for index in range(segments + 1):
        target = total * index / segments
        while cursor < len(lengths) - 2 and lengths[cursor + 1] < target:
            cursor += 1
        span = lengths[cursor + 1] - lengths[cursor]
        share = 0.0 if span < 1e-12 else min(1.0, max(0.0, (target - lengths[cursor]) / span))
        first, second = dense[cursor], dense[cursor + 1]
        result.append((x, first[0] + (second[0] - first[0]) * share, first[1] + (second[1] - first[1]) * share))
    return result


Placement = Callable[[Vec3], Vec3]
"""Where a point worked out on the top limb goes: itself, or mirrored onto the bottom limb."""


def unchanged(point: Vec3) -> Vec3:
    """A point of the top limb, left where it is."""
    return point


def mirrored(point: Vec3) -> Vec3:
    """A point of the top limb carried to the bottom one (mirrored in y)."""
    return (point[0], -point[1], point[2])


def offset_curve(curve: Sequence[CurvePoint], along_normal: float | Sequence[float],
                 x: float = 0.0) -> list[Vec3]:
    """The curve's points moved along their normals (one distance, or one per point) and along x."""
    distances = [along_normal] * len(curve) if isinstance(along_normal, (int, float)) else list(along_normal)
    if len(distances) != len(curve):
        raise ValueError("an offset curve needs one distance per point")
    return [frame.offset(distance, x) for frame, distance in zip(curve, distances)]


def band(part: Part, frame: CurvePoint, width: float, depth: float, length: float, material: str,
         place: Placement = unchanged) -> None:
    """A band round a limb at one of its points: a short slab along the tangent, ``width`` across x and ``depth``
    across the limb in the bow's plane (worked out on the top limb and put where ``place`` says)."""
    y, z = frame.point[1], frame.point[2]
    half = length / 2.0
    start = (frame.point[0], y - frame.tangent[0] * half, z - frame.tangent[1] * half)
    end = (frame.point[0], y + frame.tangent[0] * half, z + frame.tangent[1] * half)
    part.sweep([place(start), place(end)], width, depth, material, overlap=0.0)


def helix(part: Part, curve: Sequence[CurvePoint], radius_normal: Sequence[float], radius_x: Sequence[float],
          turns: float, material: str, *, phase: float = 0.0, thickness: float = 0.26,
          place: Placement = unchanged) -> None:
    """A current wound round a curve: rods from point to point of a helix ``turns`` times round it, its radius in
    the bow's plane and along x given per point (an ellipse hugging a limb that tapers); worked out on the top
    limb and put where ``place`` says.

    :raises ValueError: if the radii do not give one value per point
    """
    if len(radius_normal) != len(curve) or len(radius_x) != len(curve):
        raise ValueError("a helix needs one radius of each kind per point")
    steps = len(curve) - 1
    points = []
    for index, frame in enumerate(curve):
        angle = phase + math.tau * turns * index / steps
        points.append(place(frame.offset(radius_normal[index] * math.cos(angle), radius_x[index] * math.sin(angle))))
    for first, second in zip(points, points[1:]):
        delta = [b - a for a, b in zip(first, second)]
        length = math.sqrt(sum(d * d for d in delta))
        if length < 1e-6:
            continue
        unit = [d / length for d in delta]
        part.rod(tuple(a - u * 0.08 for a, u in zip(first, unit)), tuple(b + u * 0.08 for b, u in zip(second, unit)),
                 thickness, thickness, material)


def spiral_arm(part: Part, centre: Vec3, outer: float, inner: float, sweep_degrees: float, start_degrees: float,
               depth: float, material: str, *, segments: int = 5,
               thickness: tuple[float, float] = (0.24, 0.12)) -> None:
    """One arm of a whirlpool round ``centre``: rods along a spiral in the x-y plane from radius ``outer`` to
    ``inner`` over ``sweep_degrees``, sinking ``depth`` pixels along z as it closes in (a funnel)."""
    points = []
    for index in range(segments + 1):
        share = index / segments
        radius = outer * (inner / outer) ** share
        angle = math.radians(start_degrees + sweep_degrees * share)
        points.append((centre[0] + radius * math.cos(angle), centre[1] + radius * math.sin(angle),
                       centre[2] + depth * share))
    for index, (first, second) in enumerate(zip(points, points[1:])):
        share = index / max(1, segments - 1)
        size = thickness[0] + (thickness[1] - thickness[0]) * share
        part.rod(first, second, size, size, material)


# ---------------------------------------------------------------------------------------------------------------
# The Tidebreaker Spear
# ---------------------------------------------------------------------------------------------------------------

@dataclass(frozen=True)
class SpearParts:
    """The moving bones of a spear (as named in its model) and its length, for its animation."""

    vortex: str
    currents: tuple[str, ...]
    rod: str
    ribbons: tuple[str, ...]
    length: float


def spear(root: Part, length: float, *, rich: bool = True) -> SpearParts:
    """The Tidebreaker Spear on ``root``, ``length`` pixels from point to tail, flying towards -z with its middle at
    the origin.

    Front to back: a long head of crystal in five faceted tiers narrowing to a point round dense water and a lit
    core, with swept-back crystal barbs and a silver and pearl collar; a thick body of dense water round a
    glowing rod (``rod``) in sleeves of compressed soap film; two spiral jets wound along it (``current_<n>``,
    turning about the flight axis); a ring of whirling water round the body (``vortex``); short water ribbons at
    the tail (``ribbon_<n>``, swaying). ``rich`` adds a second whirl, foam at the collar and bubbles in the body,
    and draws the jets and the whirl rounder (the stand-in projectile, seen large); the weapon's own shot, fired
    often, leaves that out.
    """
    unit = length / 14.0
    front, back = -length / 2.0, length / 2.0
    head_base = front + 5.6 * unit
    body = root.sub("body", (0.0, 0.0, 0.0))

    head = body.sub("head", (0.0, 0.0, head_base))
    # Five faceted tiers, each narrower than the last and turned half a facet, so the point reads sharp.
    tiers = ((3.0, 1.3), (2.4, 1.2), (1.8, 1.1), (1.2, 1.0), (0.6, 1.0))
    z = head_base
    for index, (width, tier_length) in enumerate(tiers):
        centre = z - tier_length * unit / 2.0
        head.box((0.0, 0.0, centre), (width * unit, width * unit, (tier_length + 0.12) * unit), "crystal",
                 rotation=(0.0, 0.0, 45.0 if index % 2 == 0 else 22.5), seed=index)
        z -= tier_length * unit
    head.box((0.0, 0.0, head_base - 1.7 * unit), (1.7 * unit, 1.7 * unit, 3.2 * unit), "jelly",
             rotation=(0.0, 0.0, 45.0))
    head.span((0.0, 0.0, head_base - 0.2 * unit), (0.0, 0.0, head_base - 4.4 * unit), 0.3 * unit, 0.3 * unit,
              "channel")
    for index in range(4):
        angle = math.tau * index / 4.0
        out = (math.cos(angle), math.sin(angle))
        head.rod((out[0] * 1.1 * unit, out[1] * 1.1 * unit, head_base - 2.0 * unit),
                 (out[0] * 2.1 * unit, out[1] * 2.1 * unit, head_base + 0.5 * unit), 0.14 * unit, 0.14 * unit,
                 "crystal", seed=index + 6)
    head.prism((0.0, 0.0, head_base + 0.25 * unit), 1.15 * unit, 0.5 * unit, "trim", sides=8)
    head.prism((0.0, 0.0, head_base + 0.7 * unit), 0.85 * unit, 0.4 * unit, "pearl", sides=8)

    shaft_front, shaft_back = head_base + 0.9 * unit, back - 1.2 * unit
    body.prism((0.0, 0.0, (shaft_front + shaft_back) / 2.0), 0.85 * unit, shaft_back - shaft_front, "jelly",
               sides=8)
    rod = body.sub("rod", (0.0, 0.0, 0.0))
    rod.span((0.0, 0.0, shaft_front - 0.4 * unit), (0.0, 0.0, back - 0.2 * unit), 0.26 * unit, 0.26 * unit,
             "channel")
    for index, z in enumerate((shaft_front + 1.2 * unit, shaft_front + 3.3 * unit)):
        body.ring((0.0, 0.0, z), 1.02 * unit, 0.06 * unit, 1.1 * unit, "film", axis="z", count=8, seed=index)
    body.prism((0.0, 0.0, shaft_back + 0.3 * unit), 0.65 * unit, 0.6 * unit, "trim", sides=8, seed=5)

    currents = []
    steps = 16 if rich else 10
    for index in range(2):
        name = f"current_{index}"
        current = root.sub(name, (0.0, 0.0, 0.0))
        points = []
        for step in range(steps + 1):
            share = step / steps
            angle = math.pi * index + math.tau * 1.25 * share
            radius = (1.2 + 0.2 * math.sin(math.pi * share)) * unit
            z = shaft_front - 0.4 * unit + (shaft_back - shaft_front + 1.0 * unit) * share
            points.append((radius * math.cos(angle), radius * math.sin(angle), z))
        for step, (first, second) in enumerate(zip(points, points[1:])):
            reach = [(b - a) * 0.12 for a, b in zip(first, second)]
            current.rod(tuple(a - r for a, r in zip(first, reach)), tuple(b + r for b, r in zip(second, reach)),
                        0.2 * unit, 0.2 * unit, "jelly" if index == 0 else "channel", seed=step)
        currents.append(name)

    whirl_z = shaft_front + 2.2 * unit
    vortex = root.sub("vortex", (0.0, 0.0, whirl_z))
    vortex.ring((0.0, 0.0, whirl_z), 1.75 * unit, 0.26 * unit, 0.45 * unit, "crystal", axis="z",
                count=12 if rich else 9)
    vortex.ring((0.0, 0.0, whirl_z), 2.15 * unit, 0.13 * unit, 0.22 * unit, "channel:1", axis="z",
                count=10 if rich else 7,
                start=30.0, end=300.0)

    ribbons = []
    for index in range(3):
        angle = math.tau * index / 3.0 + math.pi / 6.0
        name = f"ribbon_{index}"
        start = (0.55 * unit * math.cos(angle), 0.55 * unit * math.sin(angle), back - 1.0 * unit)
        tail = (1.3 * unit * math.cos(angle), 1.3 * unit * math.sin(angle), back + 0.8 * unit)
        ribbon = root.sub(name, start)
        ribbon.rod(start, tail, 0.8 * unit, 0.1 * unit, "jelly")
        ribbon.rod(start, tail, 0.3 * unit, 0.14 * unit, "membrane")
        ribbons.append(name)

    if rich:
        outer_z = shaft_back - 1.0 * unit
        outer = root.sub("vortex_1", (0.0, 0.0, outer_z))
        outer.ring((0.0, 0.0, outer_z), 1.5 * unit, 0.2 * unit, 0.4 * unit, "crystal", axis="z", count=9,
                   start=0.0, end=270.0)
        for index in range(4):
            angle = math.tau * index / 4.0 + math.pi / 4.0
            head.box((1.05 * unit * math.cos(angle), 1.05 * unit * math.sin(angle), head_base + 0.45 * unit),
                     (0.45 * unit, 0.45 * unit, 0.5 * unit), "foam", rotation=(0.0, 0.0, math.degrees(angle)))
        for index, (x, y, z) in enumerate(((0.3, 0.2, 0.5), (-0.25, -0.25, 2.6))):
            body.orb(f"orb_spear_{index}", (x * unit, y * unit, shaft_front + z * unit), 0.32 * unit)
    return SpearParts("vortex", tuple(currents), "rod", tuple(ribbons), length)


def spear_flight(clip: Clip, parts: SpearParts, *, spin_turns: float = 0.5) -> None:
    """Keys a spear's flight loop on ``clip`` (a seamless loop of the clip's length): the body turns slowly about
    the flight, the whirl races the other way, the spiral jets run along it, the rod's light
    beats and the tail ribbons sway, each one a little out of step."""
    length = clip.length
    clip.rot("body", spin(length, spin_turns, 2))
    clip.rot(parts.vortex, spin(length, -2.0, 2))
    for index, name in enumerate(parts.currents):
        clip.rot(name, spin(length, 1.0 + 0.5 * index, 2, start=180.0 * index))
    clip.scale(parts.rod, wave(length, length / 4.0, (0.22, 0.22, 0.0), rest=ONE))
    for index, name in enumerate(parts.ribbons):
        clip.rot(name, wave(length, length / 2.0, (14.0, 10.0, 0.0), phase=index * 2.1))
