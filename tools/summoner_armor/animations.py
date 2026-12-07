"""The summoner sets' animations, one file per set (``animations/summoner/<set>.animation.json``), shared by its
four pieces (each piece's model uses the tracks of the bones it has):

* ``idle``: plates breathe slowly, back crystals turn, the bubble swells and settles;
* ``move``: plates and tassets swing open with the stride (its weight follows the speed);
* ``summon``: plates flare open, channels swell, everything closes again (played once on a summon);
* ``hurt``: a quick tremor through the plates (weighted by how hurt the wearer is, on top of everything).
"""

from __future__ import annotations

import math

from .geometry import Model
from .palette import Tier


def _keys(values: list[tuple[float, tuple[float, float, float]]]) -> dict:
    return {f"{time:.4g}": {"post": [round(v, 3) for v in value], "lerp_mode": "catmullrom"}
            for time, value in values}


IDLE_LENGTH = 24.0
MOVE_LENGTH = 1.5
HURT_LENGTH = 0.6


def _wave(total: float, period: float, amplitude: tuple[float, float, float], phase: float = 0.0,
          steps: int = 6, rest: tuple[float, float, float] = (0.0, 0.0, 0.0)) -> dict:
    """A smooth swing by ``amplitude`` (degrees, pixels or scale) each way round ``rest``, every ``period``
    seconds, repeated for the animation's ``total`` length (``period`` must divide it, so the loop is seamless).
    Scale keys are absolute (1 is the model's own size), so scale waves swing round a rest of (1, 1, 1)."""
    cycles = round(total / period)
    if abs(cycles * period - total) > 1e-6:
        raise ValueError(f"a period of {period} does not divide {total}")
    values = []
    for step in range(cycles * steps + 1):
        time = period * step / steps
        factor = math.sin(math.tau * step / steps + phase)
        values.append((time, tuple(r + a * factor for r, a in zip(rest, amplitude))))
    return _keys(values)


#: Scale keys are absolute: waves of scale swing round the model's own size.
UNIT = (1.0, 1.0, 1.0)


def _spin(total: float, turns: int, axis: int, direction: float) -> dict:
    """A steady turn about one axis, ``turns`` full circles over the animation's ``total`` length."""
    values = []
    steps = turns * 4
    for step in range(steps + 1):
        angle = [0.0, 0.0, 0.0]
        angle[axis] = direction * 90.0 * step
        values.append((total * step / steps, tuple(angle)))
    return {f"{time:.4g}": [round(v, 3) for v in value] for time, value in values}


def for_tier(tier: Tier, models: list[Model]) -> dict:
    """The set's four animations, built from the bones its models have."""
    names = [bone.name for model in models for bone in model.bones]
    prefix = f"animation.summoner_{tier.id}"
    calm = 1.0 - 0.08 * tier.rank
    idle: dict = {}
    move: dict = {}
    summon: dict = {}
    hurt: dict = {}
    for index, name in enumerate(names):
        phase = index * 0.7
        side = -1.0 if name.endswith("_r") or "_r_" in name else 1.0
        if name.startswith("plate_pauldron_"):
            layer = int(name.rsplit("_", 1)[1])
            idle[name] = {"rotation": _wave(IDLE_LENGTH, 4.0, (0.0, 0.0, side * (0.6 + 0.3 * layer) * calm), phase)}
            move[name] = {"rotation": _wave(MOVE_LENGTH, 0.75, (0.0, 0.0, side * (2.0 + layer)), phase)}
            summon[name] = {"rotation": _keys([(0.0, (0.0, 0.0, 0.0)), (0.18, (0.0, 0.0, side * (9.0 + 3 * layer))),
                                               (0.55, (0.0, 0.0, side * (11.0 + 3 * layer))), (1.1, (0.0, 0.0, 0.0))])}
            hurt[name] = {"rotation": _wave(HURT_LENGTH, 0.1, (1.5, 0.0, side * 2.0), phase, 4)}
        elif name.startswith("plate_tasset_"):
            idle[name] = {"rotation": _wave(IDLE_LENGTH, 6.0, (1.2 * calm, 0.0, 0.0), phase)}
            move[name] = {"rotation": _wave(MOVE_LENGTH, 0.75, (7.0, 0.0, 2.0), phase)}
            summon[name] = {"rotation": _keys([(0.0, (0.0, 0.0, 0.0)), (0.2, (-12.0, 0.0, 0.0)),
                                               (0.6, (-10.0, 0.0, 0.0)), (1.1, (0.0, 0.0, 0.0))])}
            hurt[name] = {"rotation": _wave(HURT_LENGTH, 0.1, (3.0, 0.0, 1.0), phase, 4)}
        elif name.startswith("plate_ab_") or name.startswith("plate_chest_"):
            idle[name] = {"position": _wave(IDLE_LENGTH, 4.0, (0.0, 0.0, -0.12 * calm), phase * 0.3)}
            summon[name] = {"position": _keys([(0.0, (0.0, 0.0, 0.0)), (0.18, (0.0, 0.0, -0.6)),
                                               (0.6, (0.0, 0.0, -0.5)), (1.1, (0.0, 0.0, 0.0))])}
            hurt[name] = {"position": _wave(HURT_LENGTH, 0.1, (0.0, 0.08, -0.15), phase, 4)}
        elif name.startswith("plate_collar"):
            summon[name] = {"scale": _keys([(0.0, (1.0, 1.0, 1.0)), (0.2, (1.08, 1.12, 1.08)),
                                            (1.1, (1.0, 1.0, 1.0))])}
        elif name.startswith("plate_"):
            idle[name] = {"rotation": _wave(IDLE_LENGTH, 6.0, (0.6 * calm, 0.0, 0.0), phase)}
            hurt[name] = {"rotation": _wave(HURT_LENGTH, 0.15, (1.5, 1.0, 1.0), phase, 4)}
        elif name.startswith("crystal_back_"):
            idle[name] = {"rotation": _spin(IDLE_LENGTH, 2 + tier.rank // 2, 1, 1.0 if index % 2 else -1.0)}
        elif name.startswith("mount_back_"):
            summon[name] = {"position": _keys([(0.0, (0.0, 0.0, 0.0)), (0.25, (0.0, 0.6, 0.6)),
                                               (1.1, (0.0, 0.0, 0.0))])}
        elif name.startswith("channel_"):
            summon[name] = {"scale": _keys([(0.0, (1.0, 1.0, 1.0)), (0.15, (1.25, 1.06, 1.6)),
                                            (0.5, (1.15, 1.03, 1.3)), (1.1, (1.0, 1.0, 1.0))])}
        elif name == "bubble":
            idle[name] = {"scale": _wave(IDLE_LENGTH, 6.0, (0.025, -0.03, 0.025), rest=UNIT)}
            move[name] = {"position": _wave(MOVE_LENGTH, 0.75, (0.0, 0.25, 0.0))}
            summon[name] = {"scale": _keys([(0.0, (1.0, 1.0, 1.0)), (0.2, (1.1, 1.08, 1.1)),
                                            (0.45, (0.97, 0.99, 0.97)), (1.1, (1.0, 1.0, 1.0))])}
        elif name.startswith("frame_halo"):
            idle[name] = {"rotation": _spin(IDLE_LENGTH, 1, 1, 1.0)}
        elif name.startswith("frame_crown"):
            idle[name] = {"rotation": _spin(IDLE_LENGTH, 1, 1, -1.0)}
        elif name.startswith("crystal_core"):
            idle[name] = {"scale": _wave(IDLE_LENGTH, 3.0, (0.06, 0.06, 0.06), rest=UNIT)}
    return {
        "format_version": "1.8.0",
        "animations": {
            f"{prefix}.idle": {"loop": True, "animation_length": IDLE_LENGTH, "bones": idle},
            f"{prefix}.move": {"loop": True, "animation_length": MOVE_LENGTH, "bones": move},
            f"{prefix}.summon": {"animation_length": 1.1, "bones": summon},
            f"{prefix}.hurt": {"loop": True, "animation_length": HURT_LENGTH, "bones": hurt},
        },
    }
