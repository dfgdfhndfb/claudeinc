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


BUILDERS = {
    "bubblewood_bow": bubblewood_bow,
}
