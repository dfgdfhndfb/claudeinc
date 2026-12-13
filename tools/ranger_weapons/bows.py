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
  riser, crystals floating round.
"""

from __future__ import annotations

import math

from .kit import Bow, BowShape, Built, arrow_shaft, bow, bubble_column, chamber, engraving, limb_pair, string_pair
from .palette import WeaponPalette
from .parts import Part, arc_points, bezier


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
    shape = BowShape(tip=(16.4, 4.2), limb_base=(5.4, 0.2), draw=9.0, bend=10.0, arrow_length=17.0)
    frame = bow("serpent_longbow", shape)
    e = engraving(palette)
    _riser_core(frame, "scale", half=5.8, depth=2.4, width=1.7, grip="grip", engrave=e)
    # The serpent's coils wound round the grip.
    for index, y in enumerate((-1.6, -0.4, 0.8)):
        frame.riser.ring((0.0, y, 0.15), 1.25, 0.45, 0.6, "scale", axis="y", count=10, seed=index)
    controls = [(5.4, 0.2), (8.6, -1.6), (12.0, 2.4), (14.4, 1.6), (16.4, 4.2)]
    points = limb_pair(frame, controls, (1.6, 0.9), (1.5, 0.8), "scale", segments=8)
    for part, sign in ((frame.limb_top, 1), (frame.limb_bottom, -1)):
        belly = [(0.0, sign * y, z + 0.6) for _, y, z in points[1:7]]
        part.sweep(belly, 0.35, 0.2, "channel", overlap=0.1)
    # The head at the top tip: a skull, glowing eyes and a lit fang reaching forwards.
    head = frame.limb_top.sub("head", (0.0, 16.4, 4.2))
    head.box((0.0, 17.0, 3.6), (1.9, 1.4, 2.6), "scale")
    head.box((0.0, 17.5, 2.4), (1.4, 0.7, 1.4), "scale", seed=2)
    head.box((0.0, 16.4, 2.6), (1.2, 0.5, 1.6), "scale", seed=4)
    for sign in (-1, 1):
        head.box((sign * 0.96, 17.25, 3.0), (0.1, 0.4, 0.5), "eye")
    head.box((0.0, 16.6, 1.4), (0.3, 0.3, 1.2), "glow")
    head.box((0.0, 16.6, 0.7), (0.5, 0.2, 0.4), "glow")
    # The rattle at the bottom tip.
    for index in range(4):
        frame.limb_bottom.box((0.0, -16.6 - index * 0.55, 4.2 + index * 0.15), (1.2 - index * 0.15, 0.45,
                                                                               1.0 - index * 0.1), "trim")
    # The energy arc that springs between head and tail at full draw.
    arc = frame.root.sub("arc", (0.0, 0.0, -2.0))
    arc.sweep(arc_points((0.0, 0.0, 1.0), 16.5, 80.0, 280.0, 10, plane="yz", squash=0.28), 0.3, 0.3, "channel",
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
    shape = BowShape(tip=(16.6, 5.0), limb_base=(5.8, 0.4), draw=9.5, bend=9.0, arrow_length=18.0)
    frame = bow("draconic_annihilator", shape)
    e = engraving(palette)
    _riser_core(frame, "scale", half=6.2, depth=3.0, width=2.2, grip="grip", engrave=e)
    controls = [(5.8, 0.4), (10.4, -2.2), (14.6, 0.8), (16.6, 5.0)]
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
}
