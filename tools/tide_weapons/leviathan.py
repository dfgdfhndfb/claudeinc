"""The Leviathan of the Divine Tidebreaker's Leviathan Tide (``docs/TIDE_WEAPONS.md``): a sea dragon of dense water,
drawn by ``LeviathanRenderer`` as its head at the entity and its body along the way the head has come
(``LeviathanEntity.bodySegments``: 14 segments 0.9 blocks apart at size 1).

Three ranger projectile models (``geo/ranger/projectile/<name>``, facing -z, middle at the origin), painted in the
``leviathan`` palette:

* ``leviathan_head`` (24 pixels long): a skull of dense water round a dark core, brows and horns of crystal, glowing
  turquoise eyes, an opening lower ``jaw`` with crystal fangs and a lit throat, barbels (``whisker_0..1``), fins of
  bubble membrane (``fin_0..1``), a foam mane and a ring of water round its neck (``ring_0``);
* ``leviathan_segment`` (15 pixels, so neighbours 14.4 apart overlap): dense water round a dark spine with a lit
  vein, belly plates of foam, a dorsal fin of bubble membrane (``fin``), small side fins (``fin_0..1``), a ring of
  water (``ring_0``, shown on every third segment by the renderer) and bubbles inside (``orb_burst_*``);
* ``leviathan_tail``: a tapering end with a fluke of two membrane lobes (``fluke``).

Animations (``animation.ranger.projectile.<model>.<name>``): every model ``swim`` (a one-second loop: fins and
barbels ripple, the ring turns, the jaw breathes); the head also ``form`` (0.8 s: assembling, its eyes lighting),
``jaws`` (0.7 s: the jaw gapes for the breath of water) and ``break`` (1.2 s); the body parts ``break`` (0.6 s:
the water swells into its bubbles, which burst). Lengths follow ``LeviathanPhase`` (form 16, jaws 14, break 24
ticks; each segment breaks in its turn, head to tail).
"""

from __future__ import annotations

import math
from collections.abc import Callable

from tools.summoner_armor.geometry import Model

from tools.ranger_weapons.clips import ONE, ZERO, Clip, spin, uniform, wave
from tools.ranger_weapons.kit import Built
from tools.ranger_weapons.palette import WeaponPalette
from tools.ranger_weapons.parts import Part, Rig

SWIM = 1.0
LENGTHS = {"form": 0.8, "jaws": 0.7, "break": 1.2, "segment_break": 0.6}


def _start(name: str) -> tuple[Model, Part]:
    model = Model(f"ranger_projectile_{name}")
    return model, Part(model, "root", None, (0.0, 0.0, 0.0))


def _membrane(part: Part, root: tuple[float, float, float], tip: tuple[float, float, float], width: float,
              ribs: int, seed: int) -> None:
    """A fin of bubble membrane from ``root`` to ``tip``: a film sheet with lit ribs and a bubble at the tip."""
    part.rod(root, tip, 0.08, width, "film", seed=seed)
    for index in range(ribs):
        share = (index + 1) / (ribs + 1)
        start = tuple(a + (b - a) * share * 0.2 for a, b in zip(root, tip))
        end = tuple(a + (b - a) * (0.75 + 0.25 * share) for a, b in zip(root, tip))
        part.rod(start, end, 0.14, 0.14, "channel", seed=seed + index + 1)
    part.orb(f"orb_{part.name}_{seed}", tip, 0.45)


def leviathan_head(palette: WeaponPalette) -> Built:
    """The head (see the module notes)."""
    model, root = _start("leviathan_head")
    head = root.sub("head", (0.0, 0.0, 2.0))
    # The skull: dense water round a dark core, the snout tapering forwards.
    head.box((0.0, 0.6, 2.6), (9.0, 7.4, 9.0), "jelly", seed=1)
    head.box((0.0, 0.2, -4.0), (7.0, 5.0, 6.0), "jelly", seed=2)
    head.box((0.0, -0.2, -8.6), (5.0, 3.6, 4.0), "jelly", seed=3)
    head.box((0.0, 0.6, 1.0), (5.2, 4.4, 10.0), "dark", seed=4)
    head.box((0.0, 2.9, -2.4), (6.6, 1.0, 8.0), "jelly:2", seed=5)
    # Brows and horns of crystal, swept back.
    for side in (-1, 1):
        head.rod((side * 3.0, 3.6, -1.0), (side * 3.6, 4.6, 3.6), 1.2, 0.8, "crystal", seed=side + 6)
        head.rod((side * 2.6, 4.2, 3.0), (side * 3.4, 7.2, 9.4), 1.0, 1.0, "crystal", seed=side + 8)
        head.rod((side * 3.4, 7.0, 9.0), (side * 3.0, 7.6, 11.6), 0.6, 0.6, "crystal", seed=side + 10)
        # Eyes: turquoise light set in the skull, a halo of lit water round each.
        head.box((side * 4.4, 2.0, -1.8), (0.3, 1.3, 2.0), "eye", seed=side + 12)
        head.box((side * 4.3, 2.0, -1.8), (0.25, 2.0, 2.8), "channel", seed=side + 14)
        # Upper fangs.
        for index, z in enumerate((-9.6, -7.6, -5.6)):
            head.rod((side * 1.8, -1.6, z), (side * 1.6, -3.0, z - 0.3), 0.5, 0.5, "crystal", seed=index + 20)
    head.box((0.0, -1.8, -5.0), (4.0, 0.4, 7.0), "glow", seed=16)
    # The mane of foam and the ring of water round the neck.
    for index in range(7):
        angle = math.radians(20.0 + 140.0 * index / 6.0)
        head.box((4.6 * math.cos(angle), 4.2 * math.sin(angle) + 0.6, 7.4), (2.2, 2.2, 2.4), "foam",
                 rotation=(15.0 * index, 30.0 * index, 0.0), seed=30 + index)
    ring = root.sub("ring_0", (0.0, 0.4, 8.8))
    ring.ring((0.0, 0.4, 8.8), 5.4, 0.5, 0.7, "jelly", axis="z", count=14)
    ring.ring((0.0, 0.4, 8.8), 6.1, 0.2, 0.3, "channel:1", axis="z", count=14, start=20.0, end=320.0)
    jaw = root.sub("jaw", (0.0, -1.4, 4.0))
    jaw.box((0.0, -2.6, -2.4), (6.4, 1.8, 11.0), "jelly", seed=1)
    jaw.box((0.0, -2.3, -2.0), (4.4, 1.0, 9.0), "dark", seed=2)
    jaw.box((0.0, -1.6, -3.0), (3.6, 0.3, 8.0), "glow", seed=3)
    for side in (-1, 1):
        for index, z in enumerate((-7.0, -5.0, -3.0)):
            jaw.rod((side * 2.0, -1.8, z), (side * 1.8, -0.4, z - 0.3), 0.5, 0.5, "crystal", seed=index + 4)
    for index, side in enumerate((-1, 1)):
        whisker = root.sub(f"whisker_{index}", (side * 2.4, -0.6, -8.4))
        whisker.rod((side * 2.4, -0.6, -8.4), (side * 4.6, -1.6, -4.0), 0.6, 0.6, "jelly", seed=index)
        whisker.rod((side * 4.6, -1.6, -4.0), (side * 6.0, -2.8, 1.6), 0.4, 0.4, "channel", seed=index + 2)
        fin = root.sub(f"fin_{index}", (side * 4.2, -0.4, 5.6))
        _membrane(fin, (side * 4.2, -0.4, 5.6), (side * 10.0, 1.6, 12.0), 3.0, 3, seed=index * 10)
    return Built(model, Rig({}))


def leviathan_segment(palette: WeaponPalette) -> Built:
    """A body segment (see the module notes)."""
    model, root = _start("leviathan_segment")
    body = root.sub("body", (0.0, 0.0, 0.0))
    body.prism((0.0, 0.0, 0.0), 5.0, 15.0, "jelly", sides=10)
    body.prism((0.0, 0.0, 0.0), 2.0, 15.4, "dark", sides=8, spin=22.5)
    body.span((0.0, 2.3, 7.6), (0.0, 2.3, -7.6), 0.5, 0.4, "channel")
    for index, z in enumerate((-5.0, 0.0, 5.0)):
        body.box((0.0, -4.4, z), (5.2, 1.4, 4.4), "foam", rotation=(8.0, 0.0, 0.0), seed=index)
    for index, (x, y, z, radius) in enumerate(((1.6, 1.0, -3.0, 1.1), (-1.8, -1.2, 2.4, 1.3),
                                               (0.4, 2.4, 5.0, 0.8))):
        body.orb(f"orb_burst_{index}", (x, y, z), radius)
    fin = root.sub("fin", (0.0, 4.8, 3.0))
    _membrane(fin, (0.0, 4.8, 3.0), (0.0, 10.4, 9.0), 6.0, 3, seed=0)
    for index, side in enumerate((-1, 1)):
        side_fin = root.sub(f"fin_{index}", (side * 4.6, -1.6, 1.0))
        _membrane(side_fin, (side * 4.6, -1.6, 1.0), (side * 8.4, -3.6, 6.0), 2.4, 2, seed=20 + index * 5)
    ring = root.sub("ring_0", (0.0, 0.0, 0.0))
    ring.ring((0.0, 0.0, 0.0), 6.0, 0.45, 0.8, "jelly", axis="z", count=14)
    ring.ring((0.0, 0.0, 0.0), 6.6, 0.2, 0.3, "channel:1", axis="z", count=14, start=200.0, end=520.0)
    return Built(model, Rig({}))


def leviathan_tail(palette: WeaponPalette) -> Built:
    """The tail's end (see the module notes)."""
    model, root = _start("leviathan_tail")
    body = root.sub("body", (0.0, 0.0, 0.0))
    body.prism((0.0, 0.0, -3.0), 4.0, 9.0, "jelly", sides=10)
    body.prism((0.0, 0.0, 4.0), 2.6, 6.0, "jelly", sides=8, spin=22.5)
    body.prism((0.0, 0.0, 0.0), 1.4, 14.0, "dark", sides=8)
    body.span((0.0, 1.6, 6.6), (0.0, 1.6, -7.0), 0.4, 0.3, "channel")
    body.orb("orb_burst_0", (0.0, 0.4, -2.0), 1.2)
    fluke = root.sub("fluke", (0.0, 0.0, 6.6))
    for index, side in enumerate((-1, 1)):
        _membrane(fluke, (0.0, 0.0, 6.6), (side * 8.0, 0.6, 13.4), 4.0, 3, seed=index * 10)
    return Built(model, Rig({}))


BUILDERS: dict[str, Callable[[WeaponPalette], Built]] = {
    "leviathan_head": leviathan_head, "leviathan_segment": leviathan_segment, "leviathan_tail": leviathan_tail,
}
"""The Leviathan's models, by name."""


def _swim(name: str, built: Built) -> Clip:
    clip = Clip(SWIM, True)
    if name == "leviathan_head":
        clip.rot("jaw", wave(SWIM, 0.5, (4.0, 0.0, 0.0), rest=(3.0, 0.0, 0.0)))
        for index in range(2):
            clip.rot(f"fin_{index}", wave(SWIM, 0.5, (0.0, 0.0, 14.0 * (1 if index else -1)), phase=index))
            clip.rot(f"whisker_{index}", wave(SWIM, 0.5, (10.0, 12.0, 0.0), phase=index * 1.6))
        clip.rot("ring_0", spin(SWIM, 0.5, 2))
    elif name == "leviathan_segment":
        clip.rot("fin", wave(SWIM, 0.5, (0.0, 0.0, 12.0)))
        for index in range(2):
            clip.rot(f"fin_{index}", wave(SWIM, 0.5, (0.0, 0.0, 16.0 * (1 if index else -1)), phase=index))
        clip.rot("ring_0", spin(SWIM, -0.5, 2))
        for index in range(3):
            clip.scale(f"orb_burst_{index}", wave(SWIM, 0.5, (0.1, 0.1, 0.1), phase=index * 2.0, rest=ONE))
    else:
        clip.rot("fluke", wave(SWIM, 0.5, (0.0, 22.0, 0.0)))
        clip.scale("orb_burst_0", wave(SWIM, 0.5, (0.1, 0.1, 0.1), rest=ONE))
    return clip


def _segment_break(name: str) -> Clip:
    """A body part bursts: its water swells into its bubbles, which grow huge and burst, leaving nothing."""
    length = LENGTHS["segment_break"]
    clip = Clip(length)
    gone = uniform(0.0)
    clip.scale("body", [(0.0, ONE), (0.15, (1.15, 1.15, 1.0)), (0.3, (0.6, 0.6, 0.8)), (0.45, gone), (length, gone)])
    bursts = 3 if name == "leviathan_segment" else 1
    for index in range(bursts):
        clip.scale(f"orb_burst_{index}", [(0.0, ONE), (0.2 + 0.05 * index, uniform(2.6)),
                                          (0.32 + 0.06 * index, uniform(3.2)), (0.36 + 0.06 * index, gone),
                                          (length, gone)])
    fins = ("fin", "fin_0", "fin_1", "ring_0") if name == "leviathan_segment" else ("fluke",)
    for bone in fins:
        clip.scale(bone, [(0.0, ONE), (0.2, uniform(0.6)), (0.35, gone), (length, gone)])
    return clip


def _head_clips(built: Built) -> dict[str, Clip]:
    form = Clip(LENGTHS["form"])
    gone = uniform(0.0)
    form.scale("head", [(0.0, uniform(0.3)), (0.4, uniform(1.08)), (0.6, ONE), (LENGTHS["form"], ONE)])
    form.scale("jaw", [(0.0, uniform(0.3)), (0.45, uniform(1.08)), (0.65, ONE), (LENGTHS["form"], ONE)])
    for index in range(2):
        form.scale(f"fin_{index}", [(0.0, gone), (0.3, gone), (0.6, uniform(1.1)), (LENGTHS["form"], ONE)])
        form.scale(f"whisker_{index}", [(0.0, gone), (0.4, gone), (0.7, ONE), (LENGTHS["form"], ONE)])
    form.scale("ring_0", [(0.0, gone), (0.5, gone), (0.7, uniform(1.15)), (LENGTHS["form"], ONE)])
    jaws = Clip(LENGTHS["jaws"])
    # A turn about x of +t swings the jaw's front (-z) down: it gapes for the breath of water and holds it.
    jaws.rot("jaw", [(0.0, (3.0, 0.0, 0.0)), (0.15, (38.0, 0.0, 0.0), "linear"), (0.55, (42.0, 0.0, 0.0)),
                     (LENGTHS["jaws"], (40.0, 0.0, 0.0))])
    jaws.rot("head", [(0.0, ZERO), (0.15, (-10.0, 0.0, 0.0)), (LENGTHS["jaws"], (-8.0, 0.0, 0.0))])
    for index in range(2):
        jaws.rot(f"fin_{index}", [(0.0, ZERO), (0.2, (0.0, 0.0, 30.0 * (1 if index else -1))),
                                  (LENGTHS["jaws"], (0.0, 0.0, 24.0 * (1 if index else -1)))])
    length = LENGTHS["break"]
    head_break = Clip(length)
    head_break.rot("jaw", [(0.0, (40.0, 0.0, 0.0)), (0.3, (52.0, 0.0, 0.0)), (length, (52.0, 0.0, 0.0))])
    for bone in ("head", "jaw"):
        head_break.scale(bone, [(0.0, ONE), (0.25, uniform(1.2)), (0.5, uniform(0.7)), (0.65, gone), (length, gone)])
    for bone in ("fin_0", "fin_1", "whisker_0", "whisker_1", "ring_0"):
        head_break.scale(bone, [(0.0, ONE), (0.3, uniform(0.6)), (0.45, gone), (length, gone)])
    return {"form": form, "jaws": jaws, "break": head_break}


def clips(name: str, built: Built) -> dict[str, Clip]:
    """A Leviathan model's clips: ``swim`` and ``break`` for every part, ``form`` and ``jaws`` for the head.

    :raises KeyError: for a model that is not the Leviathan's
    :raises ValueError: if a clip moves a bone the model lacks
    """
    if name not in BUILDERS:
        raise KeyError(f"{name} is not part of the Leviathan")
    result = {"swim": _swim(name, built)}
    if name == "leviathan_head":
        result.update(_head_clips(built))
    else:
        result["break"] = _segment_break(name)
    bones = {bone.name for bone in built.model.bones}
    for clip_name, clip in result.items():
        missing = sorted(set(clip.bones) - bones)
        if missing:
            raise ValueError(f"{name} {clip_name} moves bones it lacks: {missing}")
    return result
