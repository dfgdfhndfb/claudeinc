"""The ten bows, each with its own silhouette (``docs/ranger/DESIGN.md`` section 2):

* **Bubblewood Bow**: a plain wooden flat bow; soap-film inserts along the limbs, a wrapped grip with a window of
  bubbles, brass tips with a bubble each, a see-through string that lights as it is drawn;
* **Serpent Longbow**: the tallest; a snake coiled round the grip, its body the limbs, its head (glowing fang and
  eyes) the top tip and its rattle the bottom one, scales all along; an energy arc springs between head and tail
  at full draw;
* **Rainbow Recurve**: a deep recurve of pearl, rainbow threads of three colours along both limbs, bubbles strung
  on the curve;
* **Frostfoam Bow**: silver limbs crusted with ice crystals, frozen bubbles locked in ice blocks on the riser;
* **Ember Bubble Bow**: an angular dark recurve with glass chambers of glowing liquid on each limb, vents at the
  riser and a glowing string;
* **Hydra Splitter**: three energy branches (top, bottom and a forward prong round a core), each ending in a hydra
  head; three arrows ride a nocking bar;
* **Abyssal Eclipse Bow**: a black crescent with violet crystals and a turquoise inner edge, an eclipse disc
  ringed in turquoise behind the grip;
* **Celestial Starbow**: white and gold, a slender recurve with a star at the riser and star crystals floating
  along the limbs;
* **Draconic Annihilator**: massive; a dragon head at the riser (opening jaw, glowing eyes, red-gold core in its
  throat), limbs as scaled wing bones with spikes;
* **Bubble Singularity**: angular navy and gold limbs, three energy rings turning round a rainbow core at the
  riser, crystals floating round;
* **Divine Tidebreaker** (the legendary bow beyond the line): limbs of condensed ocean water round a pearl spine,
  each a different wave frozen as it crashes towards the other, their crests capped with crystallised foam and
  a soap film stretched in each barrel; currents of clear water wound along them, bubbles set in silver; a riser
  of pearl, compressed foam and liquid crystal; the arrow threaded through the Abyssal Core, a whirlpool of
  water, light and bubbles round a dark violet heart, clasped in silver in front of the grip.
"""

from __future__ import annotations

import math

from tools.summoner_armor.geometry import Vec3

from .kit import Bow, BowShape, Built, arrow_shaft, bow, bubble_column, chamber, engraving, limb_pair, string_pair
from .palette import WeaponPalette
from .parts import Part, arc_points, taper
from .tidal import (CurvePoint, Placement, band, frames, helix, mirrored, offset_curve, smooth_curve, spiral_arm,
                    unchanged)


def _riser_core(frame: Bow, material: str, *, half: float, depth: float = 2.6, width: float = 1.8,
                grip: str = "grip", engrave: int = 0, window: tuple[float, float] | None = None) -> None:
    """The riser: a body from ``-half`` to ``half``, a wrapped grip round the origin and an arrow window above it
    (the riser steps to the archer's right, -x, so the arrow passes on its left)."""
    riser = frame.riser
    nock_y = frame.shape.nock_y
    low, high = window if window is not None else (nock_y - 0.8, nock_y + 1.4)
    riser.span((0.0, -half, 0.0), (0.0, low, 0.0), width, depth, material, engrave=engrave)
    riser.span((0.0, high, 0.0), (0.0, half, 0.0), width, depth, material, engrave=engrave, seed=3)
    riser.span((-width * 0.3, low - 0.05, 0.0), (-width * 0.3, high + 0.05, 0.0), width * 0.42, depth * 0.95,
               material, seed=5)
    riser.box((0.0, -0.1, 0.15), (width + 0.35, 3.6, depth + 0.3), grip)


def bubblewood_bow(palette: WeaponPalette) -> Built:
    shape = BowShape(tip=(14.2, 4.6), limb_base=(5.0, 0.2), draw=8.0, bend=11.0, arrow_length=15.5)
    frame = bow("bubblewood_bow", shape)
    _riser_core(frame, "wood", half=5.4, depth=2.4, width=1.7)
    riser = frame.riser
    # A soap-film window in the grip with small bubbles drifting in it.
    riser.box((0.95, -0.1, 0.15), (0.12, 2.8, 1.6), "film")
    bubble_column(riser, "grip", (0.55, -1.2, 0.2), (0.55, 1.1, 0.1), 0.28, 3)
    for y in (-5.0, 4.9):
        riser.box((0.0, y, 0.1), (2.0, 0.55, 2.7), "trim")
    controls = [(5.0, 0.2), (9.0, 0.3), (12.2, 1.6), (14.2, 4.6)]
    points = limb_pair(frame, controls, (1.6, 1.0), (1.5, 0.8), "wood")
    # Soap-film inserts along the belly of each limb.
    for part, sign in ((frame.limb_top, 1), (frame.limb_bottom, -1)):
        inlay = [(0.0, sign * y, z + 0.55) for _, y, z in points[1:5]]
        part.sweep(inlay, 0.5, 0.25, "film", overlap=0.1)
        tip = (0.0, sign * 14.2, 4.6)
        part.box(tip, (1.3, 1.1, 1.3), "trim", rotation=(0.0, 45.0, 0.0))
        part.orb(f"orb_tip_{'top' if sign > 0 else 'bottom'}", (0.0, sign * 15.1, 4.4), 0.55)
    string_pair(frame)
    arrow_shaft(frame, head="trim", fletch="film")
    frame.arrow.orb("orb_arrow", (0.0, shape.nock_y, shape.tip[1] - shape.arrow_length + 0.4), 0.5)
    frame.rig["string_glow"] = True
    return frame.built()


def serpent_longbow(palette: WeaponPalette) -> Built:
    shape = BowShape(tip=(15.2, 4.2), limb_base=(5.4, 0.2), draw=9.0, bend=10.0, arrow_length=17.0)
    frame = bow("serpent_longbow", shape)
    e = engraving(palette)
    _riser_core(frame, "scale", half=5.8, depth=2.4, width=1.7, grip="grip", engrave=e)
    # The serpent's coils wound round the grip.
    for index, y in enumerate((-1.6, -0.4, 0.8)):
        frame.riser.ring((0.0, y, 0.15), 1.25, 0.45, 0.6, "scale", axis="y", count=10, seed=index)
    controls = [(5.4, 0.2), (8.4, -1.6), (11.4, 2.4), (13.4, 1.6), (15.2, 4.2)]
    points = limb_pair(frame, controls, (1.6, 0.9), (1.5, 0.8), "scale", segments=8)
    for part, sign in ((frame.limb_top, 1), (frame.limb_bottom, -1)):
        belly = [(0.0, sign * y, z + 0.6) for _, y, z in points[1:7]]
        part.sweep(belly, 0.35, 0.2, "channel", overlap=0.1)
    # The head at the top tip: a skull, glowing eyes and a lit fang reaching forwards.
    head = frame.limb_top.sub("head", (0.0, 15.2, 4.2))
    head.box((0.0, 15.8, 3.6), (1.9, 1.4, 2.6), "scale")
    head.box((0.0, 16.3, 2.4), (1.4, 0.7, 1.4), "scale", seed=2)
    head.box((0.0, 15.2, 2.6), (1.2, 0.5, 1.6), "scale", seed=4)
    for sign in (-1, 1):
        head.box((sign * 0.96, 16.05, 3.0), (0.1, 0.4, 0.5), "eye")
    head.box((0.0, 15.4, 1.4), (0.3, 0.3, 1.2), "glow")
    head.box((0.0, 15.4, 0.7), (0.5, 0.2, 0.4), "glow")
    # The rattle at the bottom tip.
    for index in range(4):
        frame.limb_bottom.box((0.0, -15.4 - index * 0.55, 4.2 + index * 0.15), (1.2 - index * 0.15, 0.45,
                                                                               1.0 - index * 0.1), "trim")
    # The energy arc that springs between head and tail at full draw.
    arc = frame.root.sub("arc", (0.0, 0.0, -2.0))
    arc.sweep(arc_points((0.0, 0.0, 1.0), 15.3, 80.0, 280.0, 10, plane="yz", squash=0.28), 0.3, 0.3, "channel",
              overlap=0.15)
    string_pair(frame, glow="beam")
    arrow_shaft(frame, head="glow", fletch="scale", shaft="metal")
    frame.rig["full_draw"] = ["arc"]
    return frame.built()


def rainbow_recurve(palette: WeaponPalette) -> Built:
    shape = BowShape(tip=(12.4, 2.6), limb_base=(4.6, 0.2), draw=7.5, bend=12.0, arrow_length=14.0)
    frame = bow("rainbow_recurve", shape)
    _riser_core(frame, "pearl", half=5.0, depth=2.4, width=1.7, grip="grip")
    for y in (-4.7, 4.6):
        frame.riser.box((0.0, y, 0.1), (2.0, 0.5, 2.7), "trim")
    controls = [(4.6, 0.2), (8.8, 2.4), (11.6, 5.4), (13.6, 4.6), (12.4, 2.6)]
    points = limb_pair(frame, controls, (1.6, 1.0), (1.5, 0.8), "rainbow", segments=8)
    # Rainbow threads in three colours along each limb, and a bubble at each tip.
    for part, sign in ((frame.limb_top, 1), (frame.limb_bottom, -1)):
        for index, x in enumerate((-0.55, 0.0, 0.55)):
            thread = [(x, sign * y, z + 0.6 + 0.1 * index) for _, y, z in points[1:6]]
            part.sweep(thread, 0.18, 0.15, f"channel:{index}", overlap=0.1)
        for index in range(3):
            part.orb(f"orb_tip_{'top' if sign > 0 else 'bottom'}_{index}",
                     (0.0, sign * (13.2 + index * 0.9), 4.2 - index * 0.7), 0.5 - index * 0.08)
    string_pair(frame)
    arrow_shaft(frame, head="trim", fletch="film", shaft="pearl")
    return frame.built()


def frostfoam_bow(palette: WeaponPalette) -> Built:
    shape = BowShape(tip=(14.0, 4.2), limb_base=(5.0, 0.2), draw=8.0, bend=10.0, arrow_length=15.0)
    frame = bow("frostfoam_bow", shape)
    _riser_core(frame, "trim", half=5.4, depth=2.6, width=1.8, grip="grip")
    # Frozen bubbles locked in blocks of ice on the riser.
    for index, y in enumerate((-3.8, 4.0)):
        frame.riser.box((0.0, y, -0.6), (2.0, 1.8, 1.8), "ice")
        frame.riser.orb(f"orb_frozen_{index}", (0.0, y, -0.6), 0.6)
    # Angular limbs of ice: straight runs meeting at sharp corners.
    for part, sign in ((frame.limb_top, 1), (frame.limb_bottom, -1)):
        corners = [(0.0, sign * 5.0, 0.2), (0.0, sign * 9.2, -0.4), (0.0, sign * 12.4, 1.6), (0.0, sign * 14.0,
                                                                                                 4.2)]
        part.sweep(corners, [1.7, 1.4, 1.1], [1.6, 1.3, 1.0], "metal", overlap=0.45)
        part.sweep([(0.4, y, z - 0.4) for _, y, z in corners[:3]], [0.6, 0.5], [1.0, 0.9], "ice", overlap=0.3)
        tag = "top" if sign > 0 else "bottom"
        for index, (y, z, tilt) in enumerate(((9.4, -0.9, -60.0), (12.6, 1.0, -35.0), (14.4, 4.6, -10.0))):
            part.crystal(f"crystal_{tag}_{index}", (0.0, sign * y, z), 1.8 - index * 0.2, 0.75,
                         (tilt if sign > 0 else 180.0 - tilt, 0.0, 0.0), material="ice")
    string_pair(frame)
    arrow_shaft(frame, head="ice", fletch="ice", shaft="metal")
    return frame.built()


def ember_bubble_bow(palette: WeaponPalette) -> Built:
    shape = BowShape(tip=(13.6, 3.8), limb_base=(5.0, 0.2), draw=8.0, bend=10.0, arrow_length=15.0)
    frame = bow("ember_bubble_bow", shape)
    e = engraving(palette)
    _riser_core(frame, "metal", half=5.6, depth=2.8, width=2.0, grip="grip", engrave=e)
    for sign in (-1, 1):
        for index in range(3):
            frame.riser.box((sign * 1.02, -3.8 + index * 0.5 if sign > 0 else 3.6 + index * 0.5, 0.0),
                            (0.1, 0.25, 1.8), "glow")
    controls = [(5.0, 0.2), (9.0, -1.0), (12.6, 1.2), (13.6, 3.8)]
    limb_pair(frame, controls, (2.0, 1.1), (1.8, 0.9), "metal", engrave=e)
    # A chamber of glowing liquid on each limb.
    for part, sign in ((frame.limb_top, 1), (frame.limb_bottom, -1)):
        chamber(part, (0.0, sign * 8.2, -1.3), 0.85, 3.0, axis="y", liquid="magma", cap="trim")
        part.box((0.0, sign * 12.6, 1.4), (1.6, 1.0, 1.4), "trim")
    string_pair(frame, material="beam", glow=None)
    arrow_shaft(frame, head="magma", fletch="trim", shaft="metal")
    return frame.built()


def hydra_splitter(palette: WeaponPalette) -> Built:
    shape = BowShape(tip=(14.6, 4.4), limb_base=(5.2, 0.2), draw=8.5, bend=10.0, arrow_length=15.5)
    frame = bow("hydra_splitter", shape)
    e = engraving(palette)
    _riser_core(frame, "scale", half=5.6, depth=2.6, width=1.8, grip="grip", engrave=e)
    controls = [(5.2, 0.2), (9.0, -1.4), (12.6, 0.6), (14.6, 4.4)]
    limb_pair(frame, controls, (1.7, 1.0), (1.5, 0.9), "scale")

    def hydra_head(part, name: str, at: tuple[float, float, float], facing: float) -> None:
        head = part.sub(name, at)
        head.box((at[0], at[1], at[2] - 0.6 * facing), (1.4, 1.2, 1.8), "scale")
        head.box((at[0], at[1] - 0.45, at[2] - 1.3 * facing), (1.0, 0.4, 1.2), "scale", seed=2)
        for sign in (-1, 1):
            head.box((at[0] + sign * 0.72, at[1] + 0.25, at[2] - 0.9 * facing), (0.1, 0.3, 0.35), "eye")
        head.box((at[0], at[1] - 0.1, at[2] - 1.8 * facing), (0.4, 0.3, 0.6), "glow")

    hydra_head(frame.limb_top, "head_top", (0.0, 15.2, 4.0), 1.0)
    hydra_head(frame.limb_bottom, "head_bottom", (0.0, -15.2, 4.0), 1.0)
    # The forward prong round the core, ending in the third head.
    prong = frame.riser.sub("prong", (0.0, -0.8, -1.2))
    prong.sweep([(0.0, -0.8, -1.2), (0.0, -1.6, -3.6), (0.0, -1.2, -6.4)], [1.2, 1.0], 1.0, "scale")
    prong.sweep([(0.4, -0.8, -1.2), (0.4, -1.6, -3.6), (0.4, -1.2, -6.4)], [0.25, 0.25], 0.5, "channel")
    hydra_head(prong, "head_middle", (0.0, -1.2, -6.4), 1.0)
    frame.riser.orb("orb_core_hydra", (0.0, -0.6, -2.0), 1.0)
    frame.riser.ring((0.0, -0.6, -2.0), 1.1, 0.25, 0.35, "trim", axis="x", count=10)
    # Three arrows fanned on a nocking bar, three string strands meeting it.
    frame.string.box((0.0, shape.nock_y, shape.tip[1]), (0.4, 3.2, 0.4), "trim")
    string_pair(frame, glow="beam")
    arrow_shaft(frame, head="glow", fletch="scale", shaft="metal", y_offsets=(-1.3, 0.0, 1.3))
    frame.rig["arrows"] = 3
    return frame.built()


def abyssal_eclipse_bow(palette: WeaponPalette) -> Built:
    shape = BowShape(tip=(13.8, 6.4), limb_base=(4.8, 0.0), draw=8.0, bend=9.0, arrow_length=16.0)
    frame = bow("abyssal_eclipse_bow", shape)
    e = engraving(palette)
    _riser_core(frame, "dark_silver", half=5.2, depth=2.2, width=1.6, grip="grip", engrave=e)
    # A crescent: the limbs follow a circle round a point behind the grip.
    controls = [(4.8, 0.0), (9.6, -0.2), (12.8, 2.2), (13.8, 6.4)]
    points = limb_pair(frame, controls, (1.4, 0.7), (1.5, 0.9), "dark_silver", segments=8, engrave=e)
    for part, sign in ((frame.limb_top, 1), (frame.limb_bottom, -1)):
        inner = [(0.0, sign * y, z + 0.65) for _, y, z in points[1:8]]
        part.sweep(inner, 0.35, 0.2, "channel", overlap=0.1)
        tag = "top" if sign > 0 else "bottom"
        for index, share in enumerate((3, 5)):
            _, y, z = points[share]
            part.crystal(f"crystal_{tag}_{index}", (0.0, sign * y, z - 0.6), 1.4, 0.6,
                         (65.0 if sign > 0 else 115.0, 0.0, 0.0))
    # The eclipse: a black disc ringed in turquoise behind the grip.
    disc = frame.riser.sub("ring_0", (0.0, 0.0, 1.8))
    disc.prism((0.0, 0.0, 1.8), 3.0, 0.3, "dark", axis="x", sides=12)
    disc.ring((0.0, 0.0, 1.8), 3.0, 0.4, 0.45, "channel", axis="x", count=16)
    disc.ring((0.0, 0.0, 1.8), 3.45, 0.15, 0.3, "channel:1", axis="x", count=16, start=20.0, end=160.0)
    frame.rig["rings"] = {"ring_0": (0, 1.0)}
    string_pair(frame)
    arrow_shaft(frame, head="crystal", fletch="channel", shaft="dark")
    return frame.built()


def celestial_starbow(palette: WeaponPalette) -> Built:
    shape = BowShape(tip=(14.6, 3.2), limb_base=(5.0, 0.2), draw=8.5, bend=11.0, arrow_length=15.5)
    frame = bow("celestial_starbow", shape)
    e = engraving(palette)
    _riser_core(frame, "metal", half=5.4, depth=2.2, width=1.6, grip="grip", engrave=e)
    for sign in (-1, 1):
        frame.riser.box((sign * 0.82, 0.0, 0.0), (0.08, 9.0, 1.6), "filigree")
    controls = [(5.0, 0.2), (9.4, 1.6), (12.6, 5.2), (15.2, 4.8), (14.6, 3.2)]
    points = limb_pair(frame, controls, (1.4, 0.8), (1.3, 0.7), "metal", segments=8)
    for part, sign in ((frame.limb_top, 1), (frame.limb_bottom, -1)):
        part.sweep([(0.0, sign * y, z + 0.5) for _, y, z in points[1:7]], 0.3, 0.18, "gold", overlap=0.1)
    # The star at the riser: four crystal rays.
    star = frame.riser.sub("core", (0.0, -2.6, -1.4))
    for index, tilt in enumerate((0.0, 90.0, 180.0, 270.0)):
        star.crystal(f"crystal_star_{index}", (0.0, -2.6, -1.4), 1.6, 0.6, (tilt, 0.0, 0.0))
    # Star crystals floating along the limbs.
    for index, (y, z) in enumerate(((9.6, -1.2), (13.0, 1.6), (-9.6, -1.2), (-13.0, 1.6))):
        floater = frame.root.sub(f"float_{index}", (0.0, y, z))
        floater.crystal(f"crystal_float_{index}", (0.0, y - 1.0, z), 2.0, 0.9)
        floater.crystal(f"crystal_float_{index}_cross", (0.0, y, z), 1.0, 0.6, (90.0, 0.0, 0.0))
    string_pair(frame, material="beam", glow=None)
    arrow_shaft(frame, head="gold", fletch="crystal", shaft="metal")
    return frame.built()


def draconic_annihilator(palette: WeaponPalette) -> Built:
    shape = BowShape(tip=(15.8, 5.0), limb_base=(5.8, 0.4), draw=9.5, bend=9.0, arrow_length=18.0)
    frame = bow("draconic_annihilator", shape)
    e = engraving(palette)
    _riser_core(frame, "scale", half=6.2, depth=3.0, width=2.2, grip="grip", engrave=e)
    controls = [(5.8, 0.4), (10.2, -2.2), (14.0, 0.8), (15.8, 5.0)]
    points = limb_pair(frame, controls, (2.2, 1.2), (2.0, 1.0), "scale", segments=7, engrave=e)
    # Wing bones: gold spikes along the backs and membranes behind.
    for part, sign in ((frame.limb_top, 1), (frame.limb_bottom, -1)):
        for index in (2, 4, 6):
            _, y, z = points[index]
            part.box((0.0, sign * y, z - 1.0), (0.5, 0.5, 1.6), "gold",
                     rotation=((-40.0 if sign > 0 else 40.0), 0.0, 0.0))
        part.sweep([(0.0, sign * y, z + 1.3) for _, y, z in points[1:6]], 0.12, 1.6, "membrane", overlap=0.1)
    # The dragon's head at the riser: the arrow rides out between its jaws.
    head = frame.riser.sub("head", (0.0, shape.nock_y, -1.5))
    head.box((0.0, shape.nock_y + 1.3, -2.8), (2.6, 1.6, 3.2), "scale")
    head.box((0.0, shape.nock_y + 2.2, -2.2), (1.8, 0.6, 2.0), "scale", seed=3)
    for sign in (-1, 1):
        head.box((sign * 1.1, shape.nock_y, -3.0), (0.4, 1.0, 2.8), "scale", seed=5)
        head.box((sign * 1.32, shape.nock_y + 1.5, -3.4), (0.1, 0.45, 0.7), "eye")
        head.sweep([(sign * 0.9, shape.nock_y + 2.4, -1.6), (sign * 1.4, shape.nock_y + 3.6, -0.4),
                    (sign * 1.5, shape.nock_y + 4.2, 1.0)], [0.6, 0.45], 0.6, "gold")
        for index in range(3):
            head.box((sign * 0.7, shape.nock_y + 0.4, -3.6 - index * 0.5), (0.22, 0.5, 0.22), "bone")
    jaw = frame.riser.sub("jaw", (0.0, shape.nock_y - 0.6, -1.4))
    jaw.box((0.0, shape.nock_y - 0.9, -2.9), (2.2, 0.7, 3.0), "scale")
    jaw.box((0.0, shape.nock_y - 0.5, -3.6), (1.4, 0.2, 1.6), "magma")
    frame.riser.orb("orb_core_dragon", (0.0, shape.nock_y - 0.2, -3.2), 0.7)
    string_pair(frame, glow="beam")
    arrow_shaft(frame, head="magma", fletch="scale", shaft="gold")
    return frame.built()


def bubble_singularity_bow(palette: WeaponPalette) -> Built:
    shape = BowShape(tip=(15.4, 4.4), limb_base=(5.6, 0.0), draw=9.0, bend=10.0, arrow_length=16.5)
    frame = bow("bubble_singularity_bow", shape)
    e = engraving(palette)
    _riser_core(frame, "dark", half=6.0, depth=2.4, width=1.8, grip="grip", engrave=e)
    for sign in (-1, 1):
        frame.riser.box((sign * 0.92, 0.0, 0.0), (0.08, 10.0, 1.8), "filigree")
    # Angular limbs of navy and gold.
    for part, sign in ((frame.limb_top, 1), (frame.limb_bottom, -1)):
        corners = [(0.0, sign * 5.6, 0.0), (0.0, sign * 10.6, -1.8), (0.0, sign * 14.2, 0.4),
                   (0.0, sign * 15.4, 4.4)]
        part.sweep(corners, [1.8, 1.4, 1.0], [1.6, 1.3, 1.0], "dark", overlap=0.45, engrave=e)
        part.sweep([(0.0, y, z - 0.75) for _, y, z in corners[:3]], [0.5, 0.4], [0.3, 0.3], "gold", overlap=0.3)
        part.sweep([(0.0, y, z + 0.75) for _, y, z in corners[:3]], [0.3, 0.25], [0.2, 0.2], "channel:1",
                   overlap=0.2)
    # Three energy rings turning round the rainbow core.
    centre = (0.0, -0.4, -2.4)
    frame.riser.orb("orb_core_singularity", centre, 1.2)
    for index, axis in enumerate(("z", "y", "x")):
        ring = frame.riser.sub(f"ring_{index}", centre)
        ring.ring(centre, 2.4 + index * 0.5, 0.25, 0.3, f"channel:{index}" if index else "gold", axis=axis,
                  count=16)
    frame.rig["rings"] = {"ring_0": (2, 1.0), "ring_1": (1, -1.0), "ring_2": (0, 2.0)}
    for index, (y, z) in enumerate(((8.4, -3.6), (12.4, -1.8), (-8.4, -3.6), (-12.4, -1.8))):
        floater = frame.root.sub(f"float_{index}", (0.0, y, z))
        floater.crystal(f"crystal_float_{index}", (0.0, y - 0.6, z), 1.3, 0.6)
    string_pair(frame, glow="beam")
    arrow_shaft(frame, head="crystal", fletch="film", shaft="gold")
    return frame.built()


# ---------------------------------------------------------------------------------------------------------------
# Divine Tidebreaker
# ---------------------------------------------------------------------------------------------------------------

#: The Abyssal Core's centre: on the arrow's line, in front of the riser (the arrow is threaded through it).
TIDE_CORE: Vec3 = (0.0, 2.2, -3.5)
#: The limbs' curves, (y, z) Bézier controls from the riser to the tip, both worked out as the top limb (the
#: bottom one is mirrored in y when placed): two different waves that end at the same tip, so the string and the
#: draw stay true. The top one bulges far forward and hooks back like a towering wave; the bottom one runs
#: longer and lower and dips before it rises, an undertow.
TIDE_LIMBS = {
    "top": [(5.8, 0.2), (7.6, -1.8), (10.2, -3.0), (12.8, -2.8), (14.8, -1.2), (15.9, 1.4), (15.6, 4.6)],
    "bottom": [(5.8, 0.2), (8.0, -2.2), (10.0, -2.4), (11.6, -1.4), (13.4, -2.0), (15.0, -0.8), (15.7, 2.0),
               (15.6, 4.6)],
}
#: Each limb's crest (top-limb space, through these points from its root inside the limb): peeling off the
#: limb's front, rising and curling over back towards the core, so the two lips face each other across it like
#: waves meeting. The top one towers and rolls into a tight curl; the bottom one is lower and throws its lip
#: further, towards the core.
TIDE_CRESTS = {
    "top": [(7.4, -1.6), (9.2, -4.0), (11.4, -5.6), (13.2, -6.8), (13.8, -8.6), (12.8, -10.1), (11.0, -10.5),
            (9.6, -9.9)],
    "bottom": [(8.4, -1.8), (9.6, -4.4), (10.8, -6.2), (10.4, -8.3), (8.8, -9.2), (6.9, -8.9), (5.5, -7.8)],
}
#: The soap film in each crest's barrel (top-limb space): its centre (y, z) and radius.
TIDE_VEILS = {"top": ((10.8, -8.0), 1.2), "bottom": ((8.0, -6.9), 1.05)}
#: The crests' thickness in the bow's plane, from root to lip.
TIDE_CREST_DEPTH = (2.6, 0.5)
#: Bubbles set in each limb: (index of the limb point, radius, offset towards the belly).
TIDE_BUBBLES = {"top": [(6, 1.0, 0.1)], "bottom": [(4, 0.75, 0.15), (7, 0.55, 0.0)]}
TIDE_SEGMENTS = 10
TIDE_CREST_SEGMENTS = {"top": 13, "bottom": 10}


def _tide_riser(frame: Bow) -> None:
    """The riser round the pearl core: a wrap between silver bands, windows of liquid crystal with a vein of
    light behind them in both cheeks of its lower half, collars of compressed foam where the limbs leave, a vial
    of liquid down its back and a crystal pane above it."""
    riser = frame.riser
    for y in (1.85, -2.05):
        riser.box((0.0, y, 0.15), (2.42, 0.32, 3.24), "trim")
    for index, sign in enumerate((-1, 1)):
        riser.box((0.0, sign * 5.7, 0.2), (2.7, 1.0, 3.3), "foam", seed=index)
        riser.box((0.0, sign * 6.05, 0.2), (2.3, 0.9, 3.7), "foam", rotation=(0.0, 45.0, 0.0), seed=index + 2)
        riser.box((0.0, sign * 5.05, 0.2), (2.5, 0.3, 3.36), "trim", seed=index)
    # Liquid-crystal windows in both cheeks of the lower riser, a vein of light behind each.
    y, height = -4.0, 2.6
    for index, side in enumerate((-1, 1)):
        x = side * 0.98
        riser.box((x, y, 0.0), (0.1, height, 1.9), "crystal", seed=index)
        riser.box((x - side * 0.05, y, 0.0), (0.06, height - 0.4, 0.3), "channel", seed=index)
        for edge in (-1, 1):
            riser.box((x, y + edge * (height / 2.0 + 0.1), 0.0), (0.16, 0.22, 2.1), "trim", seed=index)
    chamber(riser, (0.0, -4.2, 1.85), 0.48, 2.4, axis="y", liquid="liquid", cap="trim")
    riser.box((0.0, 4.6, 1.46), (1.2, 1.6, 0.12), "crystal")


def _abyssal_core(frame: Bow) -> None:
    """The Abyssal Core in front of the riser, on the arrow's line: a soap-film shell round a whirlpool (``core``,
    turning about the arrow: three spiral arms of water, turquoise and violet light sinking towards a dark
    violet heart with a lit point, bubbles circling in it), clasped by silver arcs above and below and bezels
    front and back; round it a ring of water and a ring of violet light (``ring_0``, ``ring_1``)."""
    riser = frame.riser
    cx, cy, cz = TIDE_CORE
    riser.orb("orb_abyss_shell", TIDE_CORE, 1.7)
    core = riser.sub("core", TIDE_CORE)
    for index, material in enumerate(("jelly", "channel", "channel:1")):
        spiral_arm(core, (cx, cy, cz - 0.3), 1.45, 0.3, 300.0, index * 120.0, 0.6, material,
                   thickness=(0.26, 0.1))
    core.orb("orb_core_abyss", TIDE_CORE, 0.65)
    core.box(TIDE_CORE, (0.46, 0.46, 0.46), "glow", rotation=(45.0, 45.0, 0.0))
    core.box(TIDE_CORE, (0.9, 0.12, 0.12), "glow", rotation=(0.0, 0.0, 45.0))
    core.box(TIDE_CORE, (0.9, 0.12, 0.12), "glow", rotation=(0.0, 0.0, -45.0), seed=2)
    for index in range(3):
        angle = math.radians(60.0 + index * 120.0)
        core.orb(f"orb_vortex_{index}", (cx + 1.05 * math.cos(angle), cy + 1.05 * math.sin(angle),
                                         cz + 0.25 * (index - 1)), 0.17)
    # The clasp: arcs in the bow's plane above and below the shell, rooted on the riser's front, and bezels the
    # arrow passes through.
    for start, end in ((22.0, 158.0), (202.0, 338.0)):
        riser.sweep(arc_points(TIDE_CORE, 1.98, start, end, 6, plane="yz"), 0.36, 0.3, "trim", overlap=0.08)
    riser.ring((cx, cy, -1.72), 1.08, 0.3, 0.36, "trim", axis="z", count=8)
    riser.ring((cx, cy, -5.35), 0.82, 0.26, 0.34, "trim", axis="z", count=8)
    for y in (cy + 1.72, cy - 1.72):
        riser.box((0.0, y, -1.5), (0.5, 0.42, 0.5), "trim")
    water = riser.sub("ring_0", TIDE_CORE)
    water.ring(TIDE_CORE, 2.2, 0.24, 0.34, "jelly", axis="z", count=12)
    light = riser.sub("ring_1", TIDE_CORE)
    light.ring(TIDE_CORE, 2.65, 0.12, 0.2, "channel:1", axis="z", count=10, start=10.0, end=290.0)
    frame.rig["rings"] = {"ring_0": (2, 1.0), "ring_1": (2, -1.5)}


def _tilt_towards(normal: tuple[float, float]) -> Vec3:
    """The bone turn about x that points a crystal (grown along +y) along a direction (y, z) in the bow's plane:
    a Bedrock turn about x of +t carries +y towards -z."""
    return (math.degrees(math.atan2(-normal[1], normal[0])), 0.0, 0.0)


def _placed_normal(frame: CurvePoint, place: Placement) -> tuple[float, float]:
    """A curve point's normal (y, z) as it points once the point is placed."""
    start, end = place(frame.point), place(frame.offset(1.0))
    return (end[1] - start[1], end[2] - start[2])


def _wave_crest(limb: Part, tag: str, place: Placement) -> None:
    """A limb's crest (``wave_<tag>``, pivoting at its root inside the limb): dense water peeling off the limb's
    front, rising and curling over, lined with clear water on the inside of the curl; crystallised foam breaking
    along its outer edge from the peak to the lip, with spray and crystals growing from it; and a soap film
    stretched in its barrel (``veil_<tag>``)."""
    segments = TIDE_CREST_SEGMENTS[tag]
    points = smooth_curve(TIDE_CRESTS[tag], segments)
    curve = frames(points)
    depths = taper(*TIDE_CREST_DEPTH, segments + 1)
    widths = taper(2.3, 0.7, segments + 1)
    crest = limb.sub(f"wave_{tag}", place(points[0]))
    crest.sweep([place(p) for p in points], widths[:-1], depths[:-1], "jelly", overlap=0.14, seed=11)
    lining = offset_curve(curve[2:], [-d * 0.5 - 0.1 for d in depths[2:]])
    crest.sweep([place(p) for p in lining], [w * 0.7 for w in widths[2:-1]], 0.3, "crystal", overlap=0.1)
    # The curl turns away from its normal, so the outside of the wave is along it: foam breaks there.
    peak = segments // 3
    foam = offset_curve(curve[peak:], [d * 0.5 + 0.08 for d in depths[peak:]])
    crest.sweep([place(p) for p in foam], [w * 0.8 for w in widths[peak:-1]], taper(0.5, 0.3, segments - peak),
                "foam", overlap=0.12)
    for index, (at, reach, splay) in enumerate(((segments - 3, 0.8, -0.4), (segments - 1, 0.6, 0.5))):
        frame = curve[at]
        root = frame.offset(depths[at] * 0.5 + 0.2)
        end = (0.0, root[1] + (frame.normal[0] + frame.tangent[0] * splay) * reach,
               root[2] + (frame.normal[1] + frame.tangent[1] * splay) * reach)
        crest.rod(place(root), place(end), 0.28, 0.28, "foam", seed=index)
    for index, (at, length) in enumerate(((peak, 1.5), (peak + 2, 1.1))):
        frame = curve[at]
        crest.crystal(f"crystal_wave_{tag}_{index}", place(frame.offset(depths[at] * 0.5 + 0.3)), length, 0.5,
                      _tilt_towards(_placed_normal(frame, place)))
    # The barrel: a film disc in the bow's plane, stretched between the crest's rising face and its lip.
    (y, z), radius = TIDE_VEILS[tag]
    centre = place((0.0, y, z))
    veil = crest.sub(f"veil_{tag}", centre)
    veil.prism(centre, radius, 0.06, "film", axis="x", sides=8)


def _wave_limb(limb: Part, tag: str, place: Placement) -> None:
    """One limb: a thick body of dense water round a pearl spine, veins of turquoise (and on the top limb violet)
    light inside it, silver bands holding it, a current of clear water wound along it, bubbles set in silver,
    and its crest."""
    points = smooth_curve(TIDE_LIMBS[tag], TIDE_SEGMENTS)
    curve = frames(points)
    widths, depths = taper(2.5, 1.15, TIDE_SEGMENTS + 1), taper(2.2, 0.95, TIDE_SEGMENTS + 1)
    placed = [place(p) for p in points]
    limb.sweep(placed, widths[:-1], depths[:-1], "jelly", overlap=0.18, seed=7)
    limb.sweep(placed, taper(1.2, 0.55, TIDE_SEGMENTS), taper(1.05, 0.45, TIDE_SEGMENTS), "lens", overlap=0.2)
    veins = curve[1:-1]
    limb.sweep([place(p) for p in offset_curve(veins, [d * 0.22 for d in depths[1:-1]])], 0.22, 0.18,
               "channel", overlap=0.1)
    if tag == "top":
        limb.sweep([place(p) for p in offset_curve(veins[1:], [-d * 0.3 for d in depths[2:-1]])], 0.24, 0.2,
                   "channel:1", overlap=0.1)
    for index in (2, 5, 8):
        band(limb, curve[index], widths[index] + 0.18, depths[index] + 0.18, 0.42, "trim", place)
    span = curve[1:TIDE_SEGMENTS]
    helix(limb, span, [d * 0.5 + 0.14 for d in depths[1:TIDE_SEGMENTS]],
          [w * 0.5 + 0.14 for w in widths[1:TIDE_SEGMENTS]], 1.75 if tag == "top" else 1.4, "crystal",
          phase=0.6 if tag == "top" else 2.2, place=place)
    for index, (at, radius, belly) in enumerate(TIDE_BUBBLES[tag]):
        centre = place(curve[at].offset(belly))
        limb.orb(f"orb_wave_{tag}_{index}", centre, radius)
        limb.ring(centre, radius + 0.03, 0.2, 0.44, "trim", axis="x", count=8, seed=index)
    _wave_crest(limb, tag, place)


def _tide_tips(frame: Bow) -> None:
    """Silver nocks at the tips, a crystal and a curl of foam on the top one, two crystals fanning from the
    bottom one."""
    for limb, tip, sign in ((frame.limb_top, frame.top_tip, 1.0), (frame.limb_bottom, frame.bottom_tip, -1.0)):
        limb.box(tip, (1.25, 1.1, 1.25), "trim", rotation=(0.0, 45.0, 0.0))
        limb.box((0.0, tip[1] + sign * 0.45, tip[2] - 0.75), (0.9, 0.55, 1.2), "foam")
    frame.limb_top.crystal("crystal_tip_top", (0.0, 16.0, 4.3), 1.3, 0.5, (-30.0, 0.0, 0.0))
    frame.limb_bottom.crystal("crystal_tip_bottom_0", (0.0, -16.0, 4.4), 1.0, 0.42, (205.0, 0.0, 0.0))
    frame.limb_bottom.crystal("crystal_tip_bottom_1", (0.0, -15.9, 3.9), 0.8, 0.36, (150.0, 0.0, 0.0))


def _tide_floats(frame: Bow) -> None:
    """Small bubbles drifting near the crests and round the core (``float_<n>``)."""
    clusters = [((0.0, 6.3, -7.0), 0.34), ((0.0, -2.6, -7.6), 0.3), ((0.5, 12.0, -10.0), 0.26),
                ((-0.4, -9.4, -9.6), 0.28)]
    for index, (centre, radius) in enumerate(clusters):
        floater = frame.root.sub(f"float_{index}", centre)
        floater.orb(f"orb_float_{index}", centre, radius)
        floater.orb(f"orb_float_{index}_small", (centre[0] + 0.3, centre[1] + radius + 0.25, centre[2] + 0.2),
                    radius * 0.55)


def _tide_arrow(frame: Bow) -> None:
    """The arrow, gathered from water as the string comes back: its shaft of clear water round a violet core
    (``arrow_shaft``, growing forwards from the nock), its fletching of soap film (``arrow_fletch``), its crystal
    head (``arrow_head``) and a turquoise current wound round it (``arrow_spiral``)."""
    _, y, z0 = frame.nock
    tip = z0 - frame.shape.arrow_length
    head_base = tip + 3.2
    shaft = frame.arrow.sub("arrow_shaft", frame.nock)
    shaft.span((0.0, y, z0 - 0.1), (0.0, y, head_base + 0.2), 0.42, 0.42, "crystal")
    shaft.span((0.0, y, z0 - 0.3), (0.0, y, head_base + 0.4), 0.18, 0.18, "glow")
    head = frame.arrow.sub("arrow_head", (0.0, y, head_base))
    head.box((0.0, y, head_base - 1.0), (1.05, 1.05, 2.0), "crystal", rotation=(0.0, 0.0, 45.0))
    head.box((0.0, y, tip + 0.7), (0.55, 0.55, 1.4), "crystal", rotation=(0.0, 0.0, 45.0), seed=2)
    head.span((0.0, y, head_base - 0.1), (0.0, y, tip + 0.6), 0.26, 0.26, "glow")
    head.box((0.0, y, head_base + 0.1), (0.75, 0.75, 0.35), "trim", rotation=(0.0, 0.0, 45.0))
    for sign in (-1, 1):
        head.rod((sign * 0.45, y, head_base - 1.6), (sign * 1.05, y, head_base + 0.3), 0.12, 0.6, "ice")
    fletch = frame.arrow.sub("arrow_fletch", frame.nock)
    for index in range(3):
        angle = 90.0 + 120.0 * index
        rad = math.radians(angle)
        fletch.box((0.42 * math.cos(rad), y + 0.42 * math.sin(rad), z0 - 1.5), (0.7, 0.08, 2.4), "film",
                   rotation=(0.0, 0.0, angle))
    fletch.box((0.0, y, z0 + 0.1), (0.5, 0.5, 0.45), "trim")
    middle = (0.0, y, (z0 + head_base) / 2.0)
    spiral = frame.arrow.sub("arrow_spiral", middle)
    steps, turns = 14, 2.0
    start, end = z0 - 2.2, head_base + 0.6
    points = [(0.5 * math.cos(math.tau * turns * k / steps), y + 0.5 * math.sin(math.tau * turns * k / steps),
               start + (end - start) * k / steps) for k in range(steps + 1)]
    for first, second in zip(points, points[1:]):
        spiral.rod(first, second, 0.14, 0.14, "channel")


#: The draw's five stages (``docs/TIDE_WEAPONS.md``, ``TideChargeStages``): where each begins, as a share of the full
#: draw: Condensation, Bubble Formation, Tidal Compression, Abyssal Pressure, Divine Awakening.
TIDE_STAGES = (0.0, 0.2, 0.4, 0.6, 0.8)


def _tide_stages(frame: Bow) -> None:
    """What each stage of the draw brings out (``stage_*`` bones, hidden by their scale at rest, shown by the draw):
    drops of water round the core that gather into it (Condensation); bubbles strung on the string (Bubble
    Formation); parallel threads of light along each half of the string (Tidal Compression); two more rings of light
    round the core (Abyssal Pressure); and at the last stage (Divine Awakening) extra blades of water unfolding from
    both arcs' fronts and a membrane of water filling each half of the string."""
    cx, cy, cz = TIDE_CORE
    drops = frame.riser.sub("stage_drops", TIDE_CORE)
    for index in range(6):
        angle = math.tau * index / 6.0 + 0.3
        drops.orb(f"orb_drop_{index}", (cx, cy + 3.6 * math.sin(angle), cz + 3.6 * math.cos(angle)),
                  0.28 + 0.06 * (index % 2))
    nock = frame.nock
    for part, tip, tag in ((frame.string_top, frame.top_tip, "top"), (frame.string_bottom, frame.bottom_tip,
                                                                       "bottom")):
        bubbles = part.sub(f"stage_bubbles_{tag}", tip)
        for index, share in enumerate((0.3, 0.55, 0.8)):
            point = (0.0, tip[1] + (nock[1] - tip[1]) * share, tip[2])
            bubbles.orb(f"orb_string_{tag}_{index}", point, 0.32 - 0.05 * index)
        threads = part.sub(f"stage_threads_{tag}", tip)
        for side in (-1, 1):
            threads.span((side * 0.42, tip[1], tip[2]), (side * 0.42, nock[1], nock[2]), 0.1, 0.1, "beam:2",
                         seed=side + 2)
        membrane = part.sub(f"stage_membrane_{tag}", tip)
        membrane.span((0.0, tip[1], tip[2]), (0.0, nock[1], nock[2]), 1.0, 0.06, "film")
    rings = frame.riser.sub("stage_rings", TIDE_CORE)
    rings.ring(TIDE_CORE, 2.95, 0.12, 0.2, "channel", axis="x", count=12, start=20.0, end=340.0)
    rings.ring(TIDE_CORE, 3.25, 0.12, 0.2, "channel:1", axis="y", count=12, start=200.0, end=520.0)
    for limb, tag, place in ((frame.limb_top, "top", unchanged), (frame.limb_bottom, "bottom", mirrored)):
        curve = frames(smooth_curve(TIDE_LIMBS[tag], TIDE_SEGMENTS))
        root = curve[4]
        segments = limb.sub(f"stage_segments_{tag}", place(root.point))
        for index, (at, reach) in enumerate(((3, 3.2), (4, 4.4), (5, 3.6), (6, 2.6))):
            frame_point = curve[at]
            base = frame_point.offset(-0.9)
            end = frame_point.offset(-0.9 - reach)
            segments.rod(place(base), place(end), 1.6 - 0.2 * index, 0.5, "jelly", seed=index)
            segments.rod(place(end), place(frame_point.offset(-1.4 - reach)), 1.0, 0.45, "foam", seed=index + 5)


def _leviathan_unfold(frame: Bow) -> None:
    """What the core opens into for the Leviathan Tide (``unfold_*`` bones, shown only by the special): petals of
    water opening round the core like a whirlpool's mouth, and two jaws of dense water forming in front of it,
    above and below the arrow, with fangs of crystal."""
    cx, cy, cz = TIDE_CORE
    petals = frame.riser.sub("unfold_petals", TIDE_CORE)
    for index in range(6):
        angle = math.tau * index / 6.0
        inner = (cx, cy + 2.4 * math.sin(angle), cz + 2.4 * math.cos(angle))
        outer = (cx, cy + 5.2 * math.sin(angle + 0.35), cz + 5.2 * math.cos(angle + 0.35))
        petals.rod(inner, outer, 1.3, 0.4, "jelly", seed=index)
        petals.rod(outer, (cx, cy + 5.8 * math.sin(angle + 0.6), cz + 5.8 * math.cos(angle + 0.6)), 0.8, 0.3,
                   "channel", seed=index + 6)
    for sign, tag in ((1.0, "top"), (-1.0, "bottom")):
        hinge = (cx, cy + sign * 1.6, cz - 1.0)
        jaw = frame.riser.sub(f"unfold_jaw_{tag}", hinge)
        jaw.sweep([hinge, (cx, cy + sign * 2.8, cz - 3.4), (cx, cy + sign * 2.4, cz - 6.2),
                   (cx, cy + sign * 1.2, cz - 8.0)], [2.4, 1.9, 1.3], [1.2, 0.9, 0.7], "jelly", overlap=0.15)
        for index, z in enumerate((cz - 4.2, cz - 5.8, cz - 7.2)):
            jaw.rod((cx, cy + sign * 2.1, z), (cx, cy + sign * 1.1, z - 0.4), 0.3, 0.3, "crystal", seed=index)
        jaw.box((cx, cy + sign * 2.3, cz - 3.0), (0.3, 0.4, 0.4), "eye", seed=int(sign) + 2)


def divine_tidebreaker(palette: WeaponPalette) -> Built:
    """The Divine Tidebreaker, the Ocean's Wrath (see the module notes)."""
    # The arrow is long enough for its head to sit in the core's whirlpool at full draw.
    shape = BowShape(tip=(15.6, 4.6), limb_base=(5.8, 0.2), draw=8.5, bend=10.0, arrow_length=20.0,
                     muzzle_z=-5.7)
    frame = bow("divine_tidebreaker", shape)
    _riser_core(frame, "pearl", half=6.4, depth=2.8, width=1.9, grip="grip")
    _tide_riser(frame)
    _abyssal_core(frame)
    _wave_limb(frame.limb_top, "top", unchanged)
    _wave_limb(frame.limb_bottom, "bottom", mirrored)
    _tide_tips(frame)
    _tide_floats(frame)
    # A string of condensed water, nearly invisible at rest; its core of light shows as it is drawn.
    string_pair(frame, material="string", thickness=0.26, glow="beam:2")
    _tide_arrow(frame)
    _tide_stages(frame)
    _leviathan_unfold(frame)
    frame.rig["string_glow"] = True
    return frame.built()


BUILDERS = {
    "bubblewood_bow": bubblewood_bow,
    "serpent_longbow": serpent_longbow,
    "rainbow_recurve": rainbow_recurve,
    "frostfoam_bow": frostfoam_bow,
    "ember_bubble_bow": ember_bubble_bow,
    "hydra_splitter": hydra_splitter,
    "abyssal_eclipse_bow": abyssal_eclipse_bow,
    "celestial_starbow": celestial_starbow,
    "draconic_annihilator": draconic_annihilator,
    "bubble_singularity_bow": bubble_singularity_bow,
    "divine_tidebreaker": divine_tidebreaker,
}
