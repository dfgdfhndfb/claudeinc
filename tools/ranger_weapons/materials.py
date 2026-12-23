"""How the model builders' material names meet the designer's painting (``paint.py``) and the layer config.

Builders name a material per cube. Most names are ``paint.py``'s own (``metal``, ``scale``, ``ice``...); a few
are the builders' words for a part, resolved here:

* ``beam`` — a glowing bowstring core, painted as ``glow``;
* ``liquid`` — what fills a glass chamber: ``venom_glass`` for venom weapons, ``jelly`` for the rest;
* ``bone`` — teeth, claws and horn, painted as ``tooth``; ``ghost`` — a phantom body, painted as ``jelly``.

A name may end in ``:<n>`` to light it with energy number ``n`` of the palette: 0 its accent, 1 its energy colour,
2 its crystal colour (twin and triple weapons light each chamber in its own colour).

Each material also picks the layer its cube is drawn in (see ``parts.Part``), after ``paint.TRANSLUCENT`` and
``paint.EMISSIVE``: crystal-like and film-like materials go iridescent, liquids translucent, lights emissive.
"""

from __future__ import annotations

from dataclasses import replace

import numpy as np

from tools.summoner_armor import atlas
from tools.summoner_armor.geometry import Model

from . import paint as designer
from .palette import RGB, WeaponPalette

ALIASES = {"beam": "glow", "bone": "tooth", "ghost": "jelly"}

#: The layer group (the child bone prefix ``parts.Part`` gives it) of every material not drawn plain cut-out.
GROUPS: dict[str, str] = {
    "pearl": "pearl", "rainbow": "pearl",
    "crystal": "crystal", "ice": "crystal", "lens": "crystal", "inclusion": "crystal",
    "film": "film", "bubble": "film", "orb": "film",
    "channel": "channel",
    "glow": "glow", "magma": "glow", "beam": "glow",
    "eye": "eye",
    "membrane": "membrane",
    "jelly": "liquid", "clear_water": "liquid", "venom_glass": "liquid", "string": "liquid", "liquid": "liquid", "ghost": "liquid",
}


def split(material: str) -> tuple[str, int]:
    """A builder's material name as (its own base name, its energy number).

    :raises ValueError: if the base is neither a builder word nor a material ``paint.py`` knows, or the energy
        number is not a number
    """
    base, _, index = material.partition(":")
    if base != "liquid":
        designer.material_of(ALIASES.get(base, base))
    if index and not index.isdigit():
        raise ValueError(f"material {material!r}: the energy after the colon must be a number")
    return base, int(index) if index else 0


def group_of(material: str) -> str | None:
    """The layer group a material is drawn in, or None for plain cut-out."""
    base = split(material)[0]
    if base in GROUPS:
        return GROUPS[base]
    return GROUPS.get(designer.material_of(ALIASES.get(base, base)))


def resolved(material: str, palette: WeaponPalette) -> str:
    """The ``paint.py`` material a builder's name paints as, for this palette."""
    base = split(material)[0]
    if base == "liquid":
        return "venom_glass" if palette.family == "venom" else "jelly"
    return ALIASES.get(base, base)


def _mix(colour: RGB, other: RGB, share: float) -> RGB:
    return tuple(round(a + (b - a) * share) for a, b in zip(colour, other))  # type: ignore[return-value]


def lit_by(palette: WeaponPalette, energy: int) -> WeaponPalette:
    """The palette with its accent replaced by energy number ``energy`` (0 the accent itself, 1 the energy colour,
    2 the crystal colour), its core and shade derived from it."""
    if energy <= 0:
        return palette
    colour = palette.energy if energy == 1 else palette.crystal
    return replace(palette, accent=colour, accent_hot=_mix(colour, (255, 255, 255), 0.7),
                   accent_deep=_mix(colour, (0, 0, 0), 0.55), energy=palette.accent if energy == 1 else colour)


#: The smallest face the painters are asked for: some place a feature at random inside the face's border, which
#: a face one or two texels across does not have. Smaller faces are painted at this size and cropped.
MIN_FACE = 3


def _face(palette: WeaponPalette, material: str, width: int, height: int, seed: int, face: str,
          engrave: int) -> np.ndarray:
    """One face's texels from ``paint.paint_face``, painting tiny faces at a workable size and cropping them."""
    texels = designer.paint_face(palette, material, max(width, MIN_FACE), max(height, MIN_FACE), seed, face=face,
                                 engrave=engrave)
    return texels[:height, :width]


def paint(model: Model, palette: WeaponPalette, width: int, height: int) -> np.ndarray:
    """The whole texture of a model laid out by ``atlas.layout``, RGBA 0..255 uint8: every face painted by
    ``paint.paint_face`` and ringed by a gutter of its own edge texels so nothing bleeds."""
    gutter = atlas.GUTTER
    canvas = np.zeros((height, width, 4), dtype=np.float32)
    palettes: dict[int, WeaponPalette] = {}
    for bone_index, bone in enumerate(model.bones):
        for cube_index, cube in enumerate(bone.cubes):
            energy = split(cube.material)[1]
            lit = palettes.setdefault(energy, lit_by(palette, energy))
            material = resolved(cube.material, lit)
            for face, (u, v, w, h) in cube.uv.items():
                seed = cube.seed * 131 + bone_index * 17 + cube_index
                texels = _face(lit, material, w, h, seed, face, cube.engrave)
                canvas[v:v + h, u:u + w] = texels
                canvas[v - gutter:v, u:u + w] = texels[0:1]
                canvas[v + h:v + h + gutter, u:u + w] = texels[-1:]
                canvas[v - gutter:v + h + gutter, u - gutter:u] = canvas[v - gutter:v + h + gutter, u:u + 1]
                canvas[v - gutter:v + h + gutter, u + w:u + w + gutter] = canvas[
                    v - gutter:v + h + gutter, u + w - 1:u + w]
    return np.round(np.clip(canvas, 0.0, 1.0) * 255.0).astype(np.uint8)
