"""Animation clips under construction and the key shapes weapons are animated with.

A :class:`Clip` gathers keyframes per bone and channel (``rotation`` degrees, ``position`` pixels with y up,
``scale`` absolute factors) and writes Bedrock animation JSON (format 1.8.0) the mod's parser reads. Keys are
Catmull-Rom by default; a key marked ``"linear"`` makes the stretches either side of it straight (both ends must
be linear for a straight stretch), which is how snaps are written: a sharp start, a soft return.
"""

from __future__ import annotations

import math
from dataclasses import dataclass, field

Value = tuple[float, float, float]
#: A key: (time, value) or (time, value, lerp mode).
Key = tuple

ZERO: Value = (0.0, 0.0, 0.0)
ONE: Value = (1.0, 1.0, 1.0)
#: Length of every weapon's idle loop, seconds.
IDLE_LENGTH = 6.0
CHANNELS = ("rotation", "position", "scale")


@dataclass
class Clip:
    """One animation: its length, whether it loops, and its keys per bone and channel."""

    length: float
    loop: bool | str = False
    bones: dict[str, dict[str, list[Key]]] = field(default_factory=dict)

    def set(self, bone: str, channel: str, keys: list[Key]) -> None:
        """Sets (replacing) one channel of one bone.

        :raises ValueError: for an unknown channel, no keys, or a key outside the clip
        """
        if channel not in CHANNELS:
            raise ValueError(f"unknown channel {channel}")
        if not keys:
            raise ValueError(f"{bone} {channel}: no keys")
        for key in keys:
            if key[0] < -1e-9 or key[0] > self.length + 1e-6:
                raise ValueError(f"{bone} {channel}: a key at {key[0]} lies outside 0..{self.length}")
        if channel == "scale" and any(min(key[1]) <= 0.01 for key in keys):
            # A part shown and hidden by its scale: straight stretches, so a curve never dips below nothing.
            keys = [(key[0], key[1], "linear") for key in keys]
        self.bones.setdefault(bone, {})[channel] = list(keys)

    def rot(self, bone: str, keys: list[Key]) -> None:
        """Sets a bone's rotation keys (degrees)."""
        self.set(bone, "rotation", keys)

    def pos(self, bone: str, keys: list[Key]) -> None:
        """Sets a bone's position keys (pixels, y up)."""
        self.set(bone, "position", keys)

    def scale(self, bone: str, keys: list[Key]) -> None:
        """Sets a bone's scale keys (absolute: 1 is its own size)."""
        self.set(bone, "scale", keys)

    def has(self, bone: str, channel: str | None = None) -> bool:
        """Whether the clip moves a bone (on a channel, if named)."""
        if bone not in self.bones:
            return False
        return channel is None or channel in self.bones[bone]

    def json(self) -> dict:
        """The clip as an animation entry."""
        bones = {}
        for bone, channels in self.bones.items():
            bones[bone] = {channel: _keys(keys) for channel, keys in channels.items()}
        entry: dict = {"animation_length": round(self.length, 4), "bones": bones}
        if self.loop:
            entry["loop"] = self.loop
        return entry


def _keys(keys: list[Key]) -> dict:
    result = {}
    for key in sorted(keys, key=lambda item: item[0]):
        time, value = key[0], key[1]
        mode = key[2] if len(key) > 2 else "catmullrom"
        result[f"{round(time, 4):.4g}"] = {"post": [round(v, 3) + 0.0 for v in value], "lerp_mode": mode}
    return result


def wave(length: float, period: float, amplitude: Value, *, phase: float = 0.0, rest: Value = ZERO,
         steps: int = 6) -> list[Key]:
    """A smooth swing round ``rest`` by ``amplitude`` every ``period`` seconds over a loop of ``length``
    (``period`` must divide it so the loop is seamless; the first and last keys match).

    :raises ValueError: if the period does not divide the length
    """
    cycles = round(length / period)
    if cycles < 1 or abs(cycles * period - length) > 1e-6:
        raise ValueError(f"a period of {period} does not divide {length}")
    keys = []
    for step in range(cycles * steps + 1):
        factor = math.sin(math.tau * step / steps + phase)
        keys.append((period * step / steps, tuple(r + a * factor for r, a in zip(rest, amplitude))))
    return keys


def spin(length: float, turns: float, axis: int, *, start: float = 0.0) -> list[Key]:
    """A steady turn about one axis: ``turns`` circles over ``length`` (linear keys every quarter turn)."""
    steps = max(1, int(math.ceil(abs(turns) * 4)))
    keys = []
    for step in range(steps + 1):
        angle = [0.0, 0.0, 0.0]
        angle[axis] = start + 360.0 * turns * step / steps
        keys.append((length * step / steps, tuple(angle), "linear"))
    return keys


def axis_value(axis: int, amount: float) -> Value:
    """A value with ``amount`` on one axis."""
    value = [0.0, 0.0, 0.0]
    value[axis] = amount
    return tuple(value)


def uniform(factor: float) -> Value:
    """A uniform scale."""
    return (factor, factor, factor)


def pulse(start: float, peak: float, end: float, size: float, *, rest: float = 1.0) -> list[Key]:
    """A scale pulse: rest until ``start``, up to ``size`` at ``peak``, back to rest at ``end``."""
    keys = [(start, uniform(rest)), (peak, uniform(size)), (end, uniform(rest))]
    return keys if start <= 1e-9 else [(0.0, uniform(rest))] + keys


def kick(times: tuple[float, float, float], amount: Value, *, settle: Value = ZERO,
         rest: Value = ZERO) -> list[Key]:
    """A snap and a soft return: rest at ``times[0]``, straight to ``amount`` by ``times[1]``, eased back to
    ``settle`` then rest by ``times[2]``."""
    t0, t1, t2 = times
    middle = t1 + (t2 - t1) * 0.45
    keys = [(t0, rest, "linear"), (t1, amount, "linear"), (middle, settle), (t2, rest)]
    return keys if t0 <= 1e-9 else [(0.0, rest)] + keys


def hold(points: list[tuple[float, Value]], *, snap: set[int] | None = None) -> list[Key]:
    """Keys through ``points``; those whose index is in ``snap`` are linear (sharp corners)."""
    snaps = snap or set()
    return [(time, value, "linear") if index in snaps else (time, value)
            for index, (time, value) in enumerate(points)]
