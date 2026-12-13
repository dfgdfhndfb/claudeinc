"""The four pieces of a ranger set, after ``docs/ranger/LOOK.md`` section 4.

A ranger is light and lopsided: the right shoulder is bare (the shooting arm), the left one under a pauldron; a
quiver, magazine pouches or floating shots ride the back; a mask or visor covers the lower face; hoods, straps,
bracers and sighting visors take the place of the summoner's wings and mantles. Each set is its own design:

* **Bubble Ranger** (rank 0): a soft hood with a silver circlet and a bubble lens on the brow, a cloth mask; a
  light jacket with a silver plate on the left breast, a bandolier and a quiver of foam arrows; leather breeches
  with a bubble on each knee plate; tall boots with silver toes;
* **Serpent Marksman** (1): a serpent's-head helm (the jaw is the face guard, slit eyes glow); a scaled jacket, a
  serpent coiled round the left shoulder; scaled greaves ringed in brass; boots with a tail spur;
* **Frostfoam Ranger** (2): a white hood ruffed with foam and an ice half-mask with a monocle; a short white cape
  on the left shoulder, crystal pauldrons and see-through energy plates; quilted breeches with ice knees; furred
  boots with crystals on the shafts;
* **Abyssal Sniper** (3): a sniper's mask with a monocular visor and a turquoise lens; dark violet plates on black
  silver with turquoise seams and runes, magazine pouches on the back; narrow plated greaves; pointed sabatons;
* **Draconic Ranger** (4): a horned dragon helm with glowing eye slits and a crest; heavy scale, a dragon-skull
  pauldron, the red-gold core in the chest, a quiver of dragon bolts; gold knee shields; clawed sabatons;
* **Chaotic Bubble Sovereign** (5): a crown of golden rings, dragon horns and a rainbow crystal on the brow; dark
  violet and indigo with a glowing heart, two energy rings round the torso and crystals floating; filigreed
  greaves with dragon knees; gold sabatons with crystals floating at the heels.

Root bones are the player's parts (``head``, ``body``, ``right_arm``, ``left_arm``, ``right_leg``,
``left_leg``). Bone names say what moves (``animations.py``): ``hood``, ``mask``, ``lens`` (the sighting optic,
it flares on aim), ``strap_front``, ``strap_back``, ``quiver``, ``quiver_arrows``, ``cape_<n>``,
``plate_pauldron_l_<n>``, ``pouch_<n>``, ``plate_knee_<l|r>``, ``ring_<n>``, ``float_<n>``, ``orb_*`` and
``core``; anchors for effects: ``visor`` (in front of the lens), ``quiver_vent`` (the quiver's mouth),
``shield_anchor`` (the chest's middle) and, where there is one, ``core`` and ``chest_vent``.
"""

from __future__ import annotations

import math

from tools.summoner_armor.geometry import Model, horn
from tools.ranger_weapons.parts import Part, anchor

from .palette import ArmourSet

#: (x sign, tag): the right side is -x.
SIDES = ((-1, "r"), (1, "l"))


def _roots(model: Model, names: tuple[str, ...]) -> dict[str, Part]:
    pivots = {"head": (0.0, 24.0, 0.0), "body": (0.0, 24.0, 0.0), "right_arm": (-5.0, 22.0, 0.0),
              "left_arm": (5.0, 22.0, 0.0), "right_leg": (-1.9, 12.0, 0.0), "left_leg": (1.9, 12.0, 0.0)}
    return {name: Part(model, name, None, pivots[name]) for name in names}


# ---------------------------------------------------------------------------------------------------------------
# Helmet
# ---------------------------------------------------------------------------------------------------------------

def _hood(head: Part, cloth: str, *, peak: float = 1.6, ruff: str | None = None) -> Part:
    """A soft hood over the head: a rounded crown, sides, a back falling to the neck, an arched rim round the
    face and a peak drooping behind; ``ruff`` trims the rim (foam on the frost set)."""
    hood = head.sub("hood", (0.0, 32.0, 2.0))
    hood.box((0.0, 32.75, 0.4), (8.6, 0.9, 8.6), cloth, hide=frozenset({"down"}))
    hood.ring((0.0, 31.6, 0.4), 4.15, 0.75, 1.4, cloth, axis="y", count=14)
    for side, _ in SIDES:
        hood.box((side * 4.75, 28.6, 0.9), (0.85, 6.6, 7.4), cloth, seed=3 + side)
    hood.box((0.0, 28.4, 4.75), (9.4, 7.8, 0.85), cloth, seed=7)
    hood.ring((0.0, 28.2, -3.7), 4.3, 0.8, 1.4, cloth, axis="z", count=10, start=-10.0, end=190.0, seed=9)
    hood.box((0.0, 33.0, 4.6), (3.6, 1.6, 2.4), cloth, rotation=(30.0, 0.0, 0.0), seed=11)
    hood.box((0.0, 31.8, 5.6 + peak * 0.4), (2.2, 1.4, peak + 1.0), cloth, rotation=(55.0, 0.0, 0.0), seed=13)
    hood.ring((0.0, 24.4, 0.4), 4.5, 0.9, 1.6, cloth, axis="y", count=14, seed=15)
    if ruff is not None:
        hood.ring((0.0, 28.2, -4.2), 4.8, 0.8, 1.0, ruff, axis="z", count=12, start=-15.0, end=195.0, seed=17)
        hood.ring((0.0, 24.6, 0.4), 5.2, 0.7, 1.2, ruff, axis="y", count=16, seed=19)
    return hood


def _cloth_mask(head: Part, material: str, trim: str) -> Part:
    """A mask over the nose and mouth, tied behind."""
    mask = head.sub("mask", (0.0, 26.0, -4.4))
    mask.box((0.0, 25.7, -4.55), (8.4, 3.0, 0.7), material)
    mask.box((0.0, 26.6, -4.95), (2.2, 1.8, 0.5), material, rotation=(10.0, 0.0, 0.0), seed=3)
    for side, _ in SIDES:
        mask.box((side * 4.55, 26.0, -1.5), (0.6, 0.6, 6.0), trim)
    return mask


def _visor_anchor(head: Part, point: tuple[float, float, float]) -> None:
    anchor(head.model, "visor", head.name, point)


def helmet(armour: ArmourSet) -> Model:
    """The set's helmet (see the module's notes)."""
    model = Model(f"{armour.id}_helmet")
    head = _roots(model, ("head",))["head"]
    builder = {
        "bubble_ranger": _bubble_helmet, "serpent_marksman": _serpent_helmet, "frostfoam_ranger": _frost_helmet,
        "abyssal_sniper": _abyssal_helmet, "draconic_ranger": _draconic_helmet,
        "chaotic_sovereign": _sovereign_helmet,
    }[armour.id]
    builder(head, armour)
    return model


def _bubble_helmet(head: Part, armour: ArmourSet) -> None:
    hood = _hood(head, "suit")
    hood.ring((0.0, 31.2, 0.0), 4.85, 0.35, 0.6, "trim", axis="y", count=16)
    _cloth_mask(head, "suit", "grip")
    lens = head.sub("lens", (0.0, 31.3, -5.3))
    lens.ring((0.0, 31.3, -5.1), 0.85, 0.3, 0.45, "trim", axis="z", count=10)
    lens.prism((0.0, 31.3, -5.05), 0.85, 0.15, "film")
    lens.orb("orb_lens", (0.0, 31.3, -5.35), 0.8)
    _visor_anchor(head, (0.0, 31.3, -6.2))


def _serpent_helmet(head: Part, armour: ArmourSet) -> None:
    e = armour.engrave
    skull = head.sub("plate_skull", (0.0, 32.0, 0.0))
    skull.box((0.0, 32.5, 0.0), (9.0, 1.0, 9.0), "scale", hide=frozenset({"down"}))
    for side, _ in SIDES:
        skull.box((side * 4.6, 29.4, 0.6), (0.9, 5.8, 8.2), "scale", seed=3 + side)
    skull.box((0.0, 28.6, 4.62), (9.0, 7.4, 0.9), "scale", seed=7)
    # The upper jaw over the brow, scales running back along the crown.
    skull.box((0.0, 31.4, -5.2), (7.6, 1.8, 2.6), "scale", rotation=(8.0, 0.0, 0.0), engrave=e, seed=9)
    skull.box((0.0, 31.1, -7.0), (5.2, 1.2, 1.6), "scale", rotation=(14.0, 0.0, 0.0), seed=11)
    for index in range(4):
        skull.box((0.0, 33.15, -2.8 + index * 1.9), (1.0, 0.5, 1.4), "trim", rotation=(0.0, 45.0, 0.0))
    for side, _ in SIDES:
        skull.box((side * 2.2, 30.1, -7.4), (0.35, 1.2, 0.35), "tooth", rotation=(10.0, 0.0, 0.0))
    lens = head.sub("lens", (0.0, 30.4, -6.0))
    for index, (side, _) in enumerate(SIDES):
        eye = lens.sub(f"eye_{index}", (side * 2.3, 30.5, -6.1))
        eye.box((side * 2.3, 30.5, -6.15), (1.8, 0.45, 0.3), "eye", rotation=(0.0, 0.0, side * -12.0))
    # The lower jaw is the face guard, with brass rings at the hinge.
    jaw = head.sub("mask", (0.0, 26.0, -1.0))
    jaw.box((0.0, 25.3, -4.7), (8.2, 2.6, 1.0), "scale", rotation=(-6.0, 0.0, 0.0), seed=13)
    jaw.box((0.0, 24.5, -5.4), (5.4, 1.0, 1.2), "scale", seed=15)
    for side, _ in SIDES:
        jaw.prism((side * 4.7, 26.4, -1.4), 0.75, 0.6, "trim", axis="x", sides=8)
        for index in range(3):
            jaw.box((side * (3.0 - index * 0.9), 26.75, -5.3), (0.3, 0.7, 0.3), "tooth")
    _visor_anchor(head, (0.0, 30.5, -6.8))


def _frost_helmet(head: Part, armour: ArmourSet) -> None:
    _hood(head, "pearl", ruff="foam")
    # The ice half-mask, with a crystal monocle over the right eye.
    mask = head.sub("mask", (0.0, 26.0, -4.4))
    mask.box((0.0, 25.9, -4.6), (8.2, 3.2, 0.7), "ice")
    mask.box((0.0, 26.7, -5.0), (2.0, 1.8, 0.5), "ice", rotation=(10.0, 0.0, 0.0), seed=3)
    for side, _ in SIDES:
        mask.box((side * 4.55, 26.2, -1.8), (0.5, 0.5, 5.6), "metal")
        mask.box((side * 3.2, 24.6, -4.9), (1.4, 0.6, 0.5), "ice", rotation=(0.0, 0.0, side * 30.0))
    lens = head.sub("lens", (-2.0, 28.8, -4.9))
    lens.ring((-2.0, 28.8, -4.85), 0.95, 0.3, 0.4, "metal", axis="z", count=10)
    lens.prism((-2.0, 28.8, -4.85), 0.95, 0.15, "ice")
    lens.box((-2.0, 28.8, -4.92), (0.5, 0.5, 0.1), "glow")
    head.crystal("crystal_brow", (2.6, 32.6, -3.6), 1.8, 0.7, (-30.0, 0.0, -25.0))
    _visor_anchor(head, (-2.0, 28.8, -5.6))


def _abyssal_helmet(head: Part, armour: ArmourSet) -> None:
    e = armour.engrave
    _hood(head, "suit", peak=2.2)
    face = head.sub("mask", (0.0, 26.5, -4.4))
    face.box((0.0, 25.8, -4.6), (8.4, 3.4, 0.8), "dark_silver", engrave=e)
    face.box((0.0, 26.0, -5.15), (3.0, 2.4, 0.5), "dark_silver", rotation=(0.0, 0.0, 45.0), seed=3)
    for index, y in enumerate((25.2, 26.0, 26.8)):
        face.box((0.0, y, -5.45), (2.0, 0.2, 0.2), "dark")
    for side, _ in SIDES:
        face.box((side * 3.3, 25.6, -5.0), (1.8, 2.2, 0.5), "rune", seed=5 + side)
        face.box((side * 4.6, 26.4, -1.6), (0.6, 2.4, 6.2), "dark_silver", seed=9 + side)
    face.box((0.0, 24.4, -5.0), (6.6, 0.3, 0.4), "channel")
    # The monocular sight over the right eye: a tube with its turquoise lens.
    lens = head.sub("lens", (-2.0, 28.9, -4.6))
    lens.prism((-2.0, 28.9, -5.8), 0.95, 2.6, "dark_silver", sides=8)
    lens.prism((-2.0, 28.9, -7.0), 1.1, 0.5, "dark", sides=8)
    lens.prism((-2.0, 28.9, -7.28), 0.85, 0.1, "lens", sides=8)
    lens.prism((-2.0, 28.9, -7.33), 0.4, 0.06, "glow", sides=8)
    lens.box((-4.2, 28.9, -3.0), (0.4, 0.5, 4.0), "dark_silver")
    lens.box((-3.0, 28.9, -5.2), (1.8, 0.4, 0.4), "dark_silver")
    head.box((2.0, 28.9, -4.6), (2.4, 0.5, 0.3), "channel")
    _visor_anchor(head, (-2.0, 28.9, -7.6))


def _draconic_helmet(head: Part, armour: ArmourSet) -> None:
    e = armour.engrave
    helm = head.sub("plate_skull", (0.0, 32.0, 0.0))
    helm.box((0.0, 32.55, 0.0), (9.2, 1.0, 9.2), "scale", hide=frozenset({"down"}), engrave=e)
    for side, _ in SIDES:
        helm.box((side * 4.65, 28.9, 0.3), (0.9, 7.0, 8.8), "scale", seed=3 + side)
    helm.box((0.0, 28.7, 4.65), (9.2, 7.6, 0.9), "scale", seed=7)
    # The faceplate: brow, eye slits, a fanged lower face.
    helm.box((0.0, 30.6, -4.7), (9.2, 1.8, 0.9), "metal", engrave=e, seed=9)
    helm.box((0.0, 26.2, -4.7), (9.2, 3.6, 0.9), "metal", engrave=e, seed=11)
    helm.box((0.0, 26.8, -5.3), (2.0, 3.6, 0.8), "gold", rotation=(8.0, 0.0, 0.0))
    for side, _ in SIDES:
        helm.box((side * 2.6, 30.0, -5.3), (3.4, 0.7, 0.8), "gold", rotation=(0.0, 0.0, -side * 16.0))
        for index in range(3):
            helm.box((side * (1.4 + index * 1.0), 24.4, -5.0), (0.35, 0.9, 0.35), "tooth")
    lens = head.sub("lens", (0.0, 28.65, -5.0))
    for side, _ in SIDES:
        lens.box((side * 2.4, 28.65, -5.0), (3.2, 0.5, 0.6), "eye", rotation=(0.0, 0.0, side * -8.0))
    # Horns sweeping back and a crest of spikes.
    for side, tag in SIDES:
        horn(head.model, f"horn_{tag}", "head", (side * 4.2, 31.6, 1.0), (-70.0, 0.0, side * 22.0), 9.5, 1.8,
             (9.0, 0.0, -side * 2.5), 5, "gold")
    for index in range(4):
        head.box((0.0, 33.4 + 0.3 * (index % 2), -2.4 + index * 1.8), (0.6, 1.4 - 0.15 * index, 1.4), "magma",
                 rotation=(-25.0, 0.0, 0.0))
    _visor_anchor(head, (0.0, 28.65, -5.8))


def _sovereign_helmet(head: Part, armour: ArmourSet) -> None:
    e = armour.engrave
    helm = head.sub("plate_skull", (0.0, 32.0, 0.0))
    helm.box((0.0, 32.55, 0.0), (9.2, 1.0, 9.2), "dark", hide=frozenset({"down"}), engrave=e)
    for side, _ in SIDES:
        helm.box((side * 4.65, 28.9, 0.3), (0.9, 7.0, 8.8), "dark", seed=3 + side)
        helm.box((side * 4.75, 29.4, 0.3), (0.15, 4.0, 6.0), "filigree")
    helm.box((0.0, 28.7, 4.65), (9.2, 7.6, 0.9), "dark", seed=7)
    face = head.sub("mask", (0.0, 26.0, -4.6))
    face.box((0.0, 25.9, -4.7), (8.8, 3.4, 0.9), "gold", engrave=e)
    face.box((0.0, 25.9, -5.25), (4.2, 2.0, 0.3), "filigree")
    for side, _ in SIDES:
        horn(head.model, f"horn_{tag_of(side)}", "head", (side * 4.0, 31.8, 1.4), (-58.0, 0.0, side * 26.0),
             8.5, 1.6, (11.0, 0.0, -side * 2.0), 5, "dark")
    # The crown visor: golden rings round the head, the eyes' band and a rainbow crystal on the brow.
    lens = head.sub("lens", (0.0, 28.8, -4.9))
    lens.box((0.0, 28.8, -4.9), (8.6, 0.8, 0.5), "glow")
    lens.box((0.0, 28.8, -5.15), (8.8, 1.2, 0.15), "crystal")
    for index, (y, radius, axis_tilt) in enumerate(((34.4, 5.2, 0.0), (33.4, 6.0, 15.0))):
        ring = head.sub(f"ring_{index}", (0.0, y, 0.0), (axis_tilt, 0.0, 0.0))
        ring.ring((0.0, y, 0.0), radius, 0.35, 0.4, "gold" if index == 0 else "channel:1", axis="y", count=18)
    head.crystal("crystal_brow", (0.0, 31.8, -5.0), 2.6, 1.0, (-18.0, 0.0, 0.0), material="rainbow")
    _visor_anchor(head, (0.0, 28.8, -5.8))


def tag_of(side: int) -> str:
    """The side tag of an x sign: ``r`` for -x, ``l`` for +x."""
    return "r" if side < 0 else "l"


# ---------------------------------------------------------------------------------------------------------------
# Chestplate
# ---------------------------------------------------------------------------------------------------------------

def _jacket(body: Part, cloth: str, belt: str) -> None:
    body.box((0.0, 18.0, 0.0), (8.0, 12.0, 4.0), cloth, inflate=0.35, hide=frozenset({"up", "down"}))
    body.box((0.0, 12.9, 0.0), (8.9, 1.0, 4.9), belt, hide=frozenset({"up", "down"}))
    body.ring((0.0, 24.3, 0.0), 2.7, 0.7, 0.9, cloth, axis="y", count=12, start=-40.0, end=220.0)


def _bandolier(body: Part, material: str, buckle: str, pockets: str) -> None:
    """A strap from the left shoulder across the chest to the right hip and back over the left shoulder, with a
    buckle and shot pockets."""
    front = body.sub("strap_front", (2.6, 24.2, -2.5))
    front.sweep([(3.4, 24.3, -2.55), (0.0, 19.0, -2.55), (-3.6, 13.4, -2.55)], [1.1, 1.1], 0.4, material)
    front.box((0.2, 19.3, -2.85), (1.3, 1.3, 0.35), buckle, rotation=(0.0, 0.0, 33.0))
    for index, t in enumerate((0.28, 0.62)):
        x, y = 3.4 - 7.0 * t, 24.3 - 10.9 * t
        front.box((x, y, -2.95), (0.9, 1.1, 0.6), pockets, rotation=(0.0, 0.0, 33.0), seed=index)
    back = body.sub("strap_back", (2.6, 24.2, 2.5))
    back.sweep([(3.4, 24.3, 2.55), (0.0, 19.0, 2.55), (-3.6, 13.4, 2.55)], [1.1, 1.1], 0.4, material)


def _quiver(body: Part, *, tube: str, band: str, fletch: str, arrows: int = 4,
            heads: str = "foam") -> None:
    """A quiver slung across the back, its mouth over the right shoulder, arrows standing in it."""
    quiver = body.sub("quiver", (-2.4, 23.0, 3.4), (0.0, 0.0, -24.0))
    quiver.prism((-2.4, 18.4, 3.6), 1.35, 9.0, tube, axis="y", sides=8)
    for y in (22.2, 15.2):
        quiver.prism((-2.4, y, 3.6), 1.5, 0.5, band, axis="y", sides=8)
    quiver.prism((-2.4, 13.8, 3.6), 1.4, 0.4, band, axis="y", sides=8)
    shafts = quiver.sub("quiver_arrows", (-2.4, 22.9, 3.6))
    for index in range(arrows):
        angle = math.radians(index * 360.0 / arrows + 20.0)
        x, z = -2.4 + 0.65 * math.cos(angle), 3.6 + 0.65 * math.sin(angle)
        top = 24.4 + 0.5 * (index % 2)
        shafts.box((x, top - 0.8, z), (0.25, 2.2, 0.25), "wood")
        shafts.box((x, top + 0.4, z), (0.55, 0.9, 0.12), fletch, rotation=(0.0, 30.0 * index, 0.0))
        if heads != "none":
            shafts.box((x, top - 2.0, z), (0.4, 0.4, 0.4), heads)
    anchor(body.model, "quiver_vent", "quiver", (-2.4, 23.4, 3.6))


def _pauldron_stack(arm: Part, armour: ArmourSet, count: int, material: str, edge: str, *,
                    size: float = 1.0) -> None:
    """The left shoulder's pauldron: ``count`` plates lapped from the shoulder down the arm."""
    parent = arm
    for index in range(count):
        y = 24.4 - index * 1.35 * size
        plate = parent.sub(f"plate_pauldron_l_{index}", (5.0, y + 0.6, 0.0))
        width = (5.2 - index * 0.4) * size
        plate.box((6.2, y, 0.0), (width, 1.1 * size, 5.4 * size - index * 0.3), material,
                  rotation=(0.0, 0.0, -18.0 - index * 6.0), engrave=armour.engrave, seed=31 + index)
        plate.box((6.4 + 0.2 * index, y - 0.55 * size, 0.0), (width - 0.6, 0.25, 5.6 * size - index * 0.3), edge,
                  rotation=(0.0, 0.0, -18.0 - index * 6.0))
        parent = plate


def _bracer(arm: Part, side: int, material: str, edge: str, *, length: float = 4.2) -> Part:
    """A bracer round the forearm, with a raised guard on the outside."""
    x = side * 6.0
    bracer = arm.sub(f"bracer_{tag_of(side)}", (x, 17.0, 0.0))
    bracer.box((x, 14.8 + length / 2.0 - 1.4, 0.0), (4.7, length, 4.7), material, hide=frozenset({"up", "down"}))
    for y in (14.0, 14.8 + length - 1.6):
        bracer.box((x, y, 0.0), (4.95, 0.35, 4.95), edge, hide=frozenset({"up", "down"}))
    bracer.box((x + side * 2.45, 15.6, 0.0), (0.4, 2.6, 2.4), edge)
    return bracer


def chestplate(armour: ArmourSet) -> Model:
    """The set's chestplate with both arms (see the module's notes)."""
    model = Model(f"{armour.id}_chestplate")
    roots = _roots(model, ("body", "right_arm", "left_arm"))
    body, right, left = roots["body"], roots["right_arm"], roots["left_arm"]
    anchor(model, "shield_anchor", "body", (0.0, 18.0, 0.0))
    {
        "bubble_ranger": _bubble_chest, "serpent_marksman": _serpent_chest, "frostfoam_ranger": _frost_chest,
        "abyssal_sniper": _abyssal_chest, "draconic_ranger": _draconic_chest, "chaotic_sovereign": _sovereign_chest,
    }[armour.id](model, body, right, left, armour)
    return model


def _bubble_chest(model: Model, body: Part, right: Part, left: Part, armour: ArmourSet) -> None:
    _jacket(body, "suit", "grip")
    body.box((2.2, 20.8, -2.55), (3.4, 3.6, 0.5), "metal", rotation=(0.0, 10.0, 0.0))
    body.box((2.2, 22.7, -2.75), (3.6, 0.3, 0.5), "trim", rotation=(0.0, 10.0, 0.0))
    for index in range(3):
        body.box((-1.6, 21.6 - index * 1.4, -2.55), (0.4, 0.4, 0.3), "trim")
    _bandolier(body, "grip", "trim", "grip")
    _quiver(body, tube="wood", band="trim", fletch="foam")
    _pauldron_stack(left, armour, 2, "metal", "trim", size=0.9)
    left.orb("orb_pauldron", (6.6, 24.2, -2.4), 0.55)
    right.box((-6.0, 18.0, 0.0), (4.0, 12.0, 4.0), "suit", inflate=0.3, hide=frozenset({"up", "down"}))
    left.box((6.0, 18.0, 0.0), (4.0, 12.0, 4.0), "suit", inflate=0.3, hide=frozenset({"up", "down"}))
    right.box((-6.0, 23.2, 0.0), (4.6, 0.6, 4.6), "grip", hide=frozenset({"up", "down"}))
    _bracer(right, -1, "grip", "trim")
    _bracer(left, 1, "grip", "trim", length=3.4)


def _serpent_chest(model: Model, body: Part, right: Part, left: Part, armour: ArmourSet) -> None:
    _jacket(body, "scale", "grip")
    for side, _ in SIDES:
        body.box((side * 2.3, 21.0, -2.6), (3.6, 4.2, 0.4), "scale", rotation=(0.0, side * 10.0, 0.0), seed=side)
    body.box((0.0, 18.0, -2.6), (0.5, 9.0, 0.5), "trim")
    _bandolier(body, "grip", "trim", "scale")
    _quiver(body, tube="scale", band="trim", fletch="channel", heads="trim")
    # The serpent coiled round the left shoulder, its head resting on the chest.
    coil = left.sub("plate_pauldron_l_0", (5.0, 24.0, 0.0))
    for index, y in enumerate((24.4, 23.2, 22.0)):
        coil.ring((6.0, y, 0.0), 2.4 + 0.1 * index, 0.9, 1.0, "scale", axis="y", count=12,
                  start=index * 25.0, end=index * 25.0 + 330.0, seed=index)
        coil.ring((6.0, y + 0.45, 0.0), 2.9 + 0.1 * index, 0.2, 0.2, "trim", axis="y", count=12,
                  start=index * 25.0 + 20.0, end=index * 25.0 + 300.0)
    coil.box((4.6, 24.6, -2.6), (1.8, 1.2, 2.2), "scale", rotation=(0.0, -30.0, 0.0), seed=5)
    eye = coil.sub("eye_0", (4.0, 24.95, -3.2))
    eye.box((4.0, 24.95, -3.4), (0.3, 0.3, 0.3), "eye")
    right.box((-6.0, 18.0, 0.0), (4.0, 12.0, 4.0), "suit", inflate=0.3, hide=frozenset({"up", "down"}))
    left.box((6.0, 18.0, 0.0), (4.0, 12.0, 4.0), "scale", inflate=0.3, hide=frozenset({"up", "down"}))
    _bracer(right, -1, "scale", "trim")
    _bracer(left, 1, "scale", "trim", length=3.4)


def _frost_chest(model: Model, body: Part, right: Part, left: Part, armour: ArmourSet) -> None:
    _jacket(body, "pearl", "metal")
    for side, _ in SIDES:
        plate = body.sub(f"film_plate_{tag_of(side)}", (side * 2.2, 21.0, -2.8))
        plate.box((side * 2.2, 20.6, -2.8), (3.2, 4.4, 0.15), "film", rotation=(0.0, side * 10.0, 0.0))
        body.box((side * 2.2, 22.9, -2.75), (3.4, 0.3, 0.4), "metal", rotation=(0.0, side * 10.0, 0.0))
        body.box((side * 2.2, 18.3, -2.75), (3.4, 0.3, 0.4), "metal", rotation=(0.0, side * 10.0, 0.0))
    channel = body.sub("channel_seam", (0.0, 18.0, -2.7))
    channel.box((0.0, 18.0, -2.72), (0.25, 9.0, 0.2), "channel")
    _bandolier(body, "grip", "metal", "foam")
    _quiver(body, tube="metal", band="ice", fletch="foam", heads="ice")
    # The short cape off the left shoulder, in three hanging panels.
    parent = left
    for index in range(3):
        y = 24.6 - index * 3.0
        panel = parent.sub(f"cape_{index}", (5.0, y, 2.6))
        panel.box((3.8, y - 1.5, 2.85 + 0.15 * index), (5.6 - index * 0.6, 3.1, 0.35), "pearl", seed=index)
        panel.box((3.8, y - 3.0, 2.95 + 0.15 * index), (5.4 - index * 0.6, 0.3, 0.4), "foam", seed=4 + index)
        parent = panel
    _pauldron_stack(left, armour, 2, "metal", "foam")
    for index, (x, z, tilt) in enumerate(((6.2, -1.6, (-20.0, 0.0, -30.0)), (7.2, 0.4, (0.0, 0.0, -50.0)),
                                          (6.0, 1.8, (25.0, 0.0, -25.0)))):
        left.crystal(f"crystal_pauldron_{index}", (x, 25.0, z), 2.2 - 0.3 * index, 0.8, tilt, material="ice")
    right.box((-6.0, 18.0, 0.0), (4.0, 12.0, 4.0), "pearl", inflate=0.3, hide=frozenset({"up", "down"}))
    left.box((6.0, 18.0, 0.0), (4.0, 12.0, 4.0), "pearl", inflate=0.3, hide=frozenset({"up", "down"}))
    _bracer(right, -1, "metal", "ice")
    _bracer(left, 1, "metal", "ice", length=3.4)


def _abyssal_chest(model: Model, body: Part, right: Part, left: Part, armour: ArmourSet) -> None:
    e = armour.engrave
    _jacket(body, "suit", "dark_silver")
    for side, _ in SIDES:
        body.box((side * 2.3, 20.4, -2.7), (3.8, 6.2, 0.6), "dark", rotation=(0.0, side * 10.0, 0.0), engrave=e,
                 seed=side)
        body.box((side * 2.3, 23.6, -2.85), (4.0, 0.4, 0.6), "dark_silver", rotation=(0.0, side * 10.0, 0.0))
    body.box((0.0, 19.6, 2.7), (7.6, 7.0, 0.6), "dark", engrave=e, seed=9)
    seams = body.sub("channel_seams", (0.0, 20.0, -3.0))
    for side, _ in SIDES:
        seams.box((side * 0.35, 20.4, -3.05), (0.18, 6.4, 0.2), "channel")
        seams.box((side * 2.3, 17.2, -3.0), (3.4, 0.18, 0.2), "channel", rotation=(0.0, side * 10.0, 0.0))
    body.box((0.0, 15.2, -2.6), (6.0, 2.2, 0.4), "rune")
    _bandolier(body, "grip", "dark_silver", "dark_silver")
    # Magazine pouches across the back in place of a quiver.
    pouches = body.sub("quiver", (0.0, 22.0, 2.8))
    for index, x in enumerate((-2.6, 0.0, 2.6)):
        pouches.box((x, 19.6, 3.4), (2.0, 3.6, 1.4), "dark_silver", seed=index)
        pouches.box((x, 21.6, 3.4), (2.2, 0.6, 1.6), "dark")
        pouches.box((x, 19.6, 4.12), (1.2, 0.2, 0.1), "channel")
    shafts = pouches.sub("quiver_arrows", (0.0, 22.0, 3.4))
    for x in (-2.6, 0.0, 2.6):
        shafts.box((x, 22.4, 3.4), (1.2, 0.9, 0.7), "metal")
    anchor(model, "quiver_vent", "quiver", (0.0, 22.6, 3.4))
    _pauldron_stack(left, armour, 3, "dark_silver", "channel")
    right.box((-6.0, 18.0, 0.0), (4.0, 12.0, 4.0), "suit", inflate=0.3, hide=frozenset({"up", "down"}))
    left.box((6.0, 18.0, 0.0), (4.0, 12.0, 4.0), "dark", inflate=0.3, hide=frozenset({"up", "down"}))
    _bracer(right, -1, "dark_silver", "channel")
    _bracer(left, 1, "dark_silver", "dark", length=3.8)
    left.crystal("crystal_pauldron_0", (7.4, 24.4, 0.0), 1.8, 0.7, (0.0, 0.0, -40.0))


def _core(model: Model, body: Part, radius: float, frame: str) -> None:
    """The chest's energy core: an orb in a ring frame, with the vent effects burst from."""
    centre = (0.0, 20.2, -3.3)
    core = body.sub("core", centre)
    core.ring((0.0, 20.2, -3.2), radius + 0.1, 0.5, 0.8, frame, axis="z", count=12)
    for corner in range(4):
        angle = math.radians(45.0 + 90.0 * corner)
        core.box((math.cos(angle) * (radius + 0.8), 20.2 + math.sin(angle) * (radius + 0.8), -3.25),
                 (0.5, 1.1, 0.6), frame, rotation=(0.0, 0.0, 45.0 + 90.0 * corner - 90.0))
    core.orb("orb_core", (0.0, 20.2, -3.6), radius)
    anchor(model, "chest_vent", "core", (0.0, 20.2, -3.6 - radius - 0.6))


def _draconic_chest(model: Model, body: Part, right: Part, left: Part, armour: ArmourSet) -> None:
    e = armour.engrave
    _jacket(body, "suit", "gold")
    for side, _ in SIDES:
        body.box((side * 2.35, 20.3, -2.75), (4.7, 7.0, 0.9), "scale", rotation=(0.0, side * 12.0, 0.0),
                 engrave=e, seed=side)
        body.box((side * 2.4, 23.9, -2.9), (4.8, 0.45, 0.95), "gold", rotation=(0.0, side * 12.0, 0.0))
    body.box((0.0, 19.6, 2.65), (8.4, 9.0, 0.9), "scale", engrave=e, seed=9)
    for index in range(3):
        body.box((0.0, 22.0 - index * 2.6, 3.4), (0.7, 1.3 - 0.2 * index, 0.9), "gold", rotation=(-30.0, 45.0, 0.0))
    for index in range(2):
        band = body.sub(f"plate_ab_{index}", (0.0, 15.6 - index * 1.6, -2.5))
        band.box((0.0, 15.0 - index * 1.6, -2.55), (8.4 - index * 0.3, 1.5, 0.7), "scale", rotation=(-7.0, 0.0, 0.0),
                 seed=11 + index)
    _core(model, body, 1.35, "gold")
    _bandolier(body, "scale", "gold", "gold")
    _quiver(body, tube="scale", band="gold", fletch="magma", heads="gold")
    # The dragon-skull pauldron on the left shoulder.
    skull = left.sub("plate_pauldron_l_0", (5.0, 24.4, 0.0))
    skull.box((6.4, 24.6, 0.2), (5.0, 2.0, 5.6), "scale", rotation=(0.0, 0.0, -14.0), engrave=e)
    skull.box((6.6, 24.2, -3.2), (3.6, 1.6, 2.4), "scale", rotation=(10.0, 0.0, -14.0), seed=3)
    skull.box((6.4, 23.5, -4.2), (2.8, 0.6, 1.0), "gold", rotation=(0.0, 0.0, -14.0))
    for index in range(3):
        skull.box((5.4 + index * 1.0, 23.2, -4.3), (0.3, 0.8, 0.3), "tooth")
    eye = skull.sub("eye_0", (7.6, 24.8, -3.0))
    eye.box((8.0, 24.6, -3.2), (0.25, 0.45, 0.8), "eye")
    horn(model, "horn_pauldron", "plate_pauldron_l_0", (7.6, 25.4, 1.0), (-60.0, 0.0, -40.0), 5.0, 1.2,
         (10.0, 0.0, 0.0), 3, "gold")
    right.box((-6.0, 18.0, 0.0), (4.0, 12.0, 4.0), "suit", inflate=0.3, hide=frozenset({"up", "down"}))
    left.box((6.0, 18.0, 0.0), (4.0, 12.0, 4.0), "scale", inflate=0.3, hide=frozenset({"up", "down"}))
    _bracer(right, -1, "scale", "gold")
    _bracer(left, 1, "scale", "gold", length=3.8)
    for side, arm in ((-1, right), (1, left)):
        arm.box((side * 8.4, 16.0, 0.0), (0.4, 0.4, 2.0), "magma")


def _sovereign_chest(model: Model, body: Part, right: Part, left: Part, armour: ArmourSet) -> None:
    e = armour.engrave
    _jacket(body, "suit", "gold")
    for side, _ in SIDES:
        body.box((side * 2.35, 20.3, -2.75), (4.7, 7.0, 0.9), "dark", rotation=(0.0, side * 12.0, 0.0), engrave=e,
                 seed=side)
        body.box((side * 2.35, 20.3, -3.2), (3.4, 5.4, 0.15), "filigree", rotation=(0.0, side * 12.0, 0.0))
        body.box((side * 2.4, 23.9, -2.9), (4.8, 0.45, 0.95), "gold", rotation=(0.0, side * 12.0, 0.0))
    body.box((0.0, 19.6, 2.65), (8.4, 9.0, 0.9), "dark", engrave=e, seed=9)
    channels = body.sub("channel_lines", (0.0, 18.0, -3.0))
    for index, side in enumerate((-1, 1)):
        channels.sweep([(side * 1.4, 17.6, -3.25), (side * 3.4, 15.2, -3.0)], 0.25, 0.25, f"channel:{index}")
    _core(model, body, 1.55, "gold")
    _bandolier(body, "filigree", "gold", "dark")
    # Two energy rings round the torso and crystals floating at the back.
    for index, (y, radius, tilt) in enumerate(((19.0, 6.4, 8.0), (15.8, 6.0, -10.0))):
        ring = body.sub(f"ring_{index}", (0.0, y, 0.0), (tilt, 0.0, tilt * 0.6))
        ring.ring((0.0, y, 0.0), radius, 0.3, 0.35, "channel" if index == 0 else "channel:1", axis="y", count=20)
    for index, (x, y, z) in enumerate(((-3.0, 24.4, 5.2), (0.0, 21.6, 6.0), (3.0, 24.0, 5.4))):
        floater = body.sub(f"float_{index}", (x, y, z))
        floater.crystal(f"crystal_float_{index}", (x, y - 1.0, z), 2.2, 0.9)
        floater.orb(f"orb_float_{index}", (x, y + 1.6, z), 0.6)
    anchor(model, "quiver_vent", "float_1", (0.0, 23.0, 6.0))
    _pauldron_stack(left, armour, 3, "gold", "filigree")
    left.crystal("crystal_pauldron_0", (7.6, 24.6, 0.0), 2.4, 0.8, (0.0, 0.0, -35.0), material="rainbow")
    right.box((-6.0, 18.0, 0.0), (4.0, 12.0, 4.0), "suit", inflate=0.3, hide=frozenset({"up", "down"}))
    left.box((6.0, 18.0, 0.0), (4.0, 12.0, 4.0), "dark", inflate=0.3, hide=frozenset({"up", "down"}))
    _bracer(right, -1, "gold", "channel")
    _bracer(left, 1, "dark", "gold", length=3.8)


# ---------------------------------------------------------------------------------------------------------------
# Leggings and boots
# ---------------------------------------------------------------------------------------------------------------

def leggings(armour: ArmourSet) -> Model:
    """A belt with pouches that swing, thigh straps and knee plates (see the module's notes)."""
    model = Model(f"{armour.id}_leggings")
    roots = _roots(model, ("body", "right_leg", "left_leg"))
    body = roots["body"]
    look = _LEGS[armour.id]
    body.box((0.0, 12.4, 0.0), (8.8, 1.6, 4.8), look["belt"], hide=frozenset({"up", "down"}), engrave=armour.engrave)
    body.box((0.0, 12.4, -2.55), (1.4, 1.2, 0.5), look["buckle"])
    for index, (x, z) in enumerate(((-3.6, -1.2), (3.8, 0.6), (-1.6, 2.7))):
        pouch = body.sub(f"pouch_{index}", (x, 11.8, z))
        pouch.box((x, 10.8, z + (-0.5 if z < 0 else 0.5 if z > 1 else 0.0)), (1.6, 2.0, 1.2), look["pouch"],
                  seed=index)
        pouch.box((x, 11.85, z + (-0.5 if z < 0 else 0.5 if z > 1 else 0.0)), (1.8, 0.4, 1.4), look["buckle"])
    for side, tag in SIDES:
        leg = roots["right_leg" if side < 0 else "left_leg"]
        x = side * 1.9
        leg.box((x, 6.0, 0.0), (4.0, 12.0, 4.0), look["cloth"], inflate=0.3, hide=frozenset({"up", "down"}))
        for y in (9.6, 7.8):
            leg.box((x, y, 0.0), (4.75, 0.45, 4.75), look["strap"], hide=frozenset({"up", "down"}))
        thigh = leg.sub(f"plate_thigh_{tag}", (x, 11.0, -2.4))
        thigh.box((x, 9.0, -2.5), (3.6, 3.6, 0.5), look["plate"], engrave=armour.engrave, seed=side)
        knee = leg.sub(f"plate_knee_{tag}", (x, 6.4, -2.6))
        knee.box((x, 5.4, -2.75), (3.6, 2.4, 0.8), look["plate"], seed=3 + side)
        knee.box((x, 5.4, -3.25), (2.2, 1.6, 0.4), look["knee"], rotation=(0.0, 0.0, 45.0))
        if look.get("knee_orb"):
            knee.orb(f"orb_knee_{tag}", (x, 5.4, -3.6), 0.7)
        if armour.channels:
            leg.sub(f"channel_leg_{tag}", (side * 4.3, 6.0, 0.0)).box((side * 4.32, 6.0, 0.0), (0.18, 7.0, 0.3),
                                                                      "channel")
        if armour.id == "serpent_marksman":
            for y in (3.4, 4.4):
                leg.box((x, y, 0.0), (4.7, 0.4, 4.7), "trim", hide=frozenset({"up", "down"}))
        if armour.id in ("draconic_ranger", "chaotic_sovereign"):
            horn(model, f"horn_knee_{tag}", f"plate_knee_{tag}", (x, 6.6, -3.2), (-20.0, 0.0, side * 10.0),
                 2.4, 0.9, (14.0, 0.0, 0.0), 2, look["knee"])
        if armour.id == "frostfoam_ranger":
            knee.crystal(f"crystal_knee_{tag}", (x, 5.6, -3.4), 1.4, 0.7, (70.0, 0.0, 0.0), material="ice")
    if armour.id == "abyssal_sniper":
        holster = roots["right_leg"].sub("holster", (-4.0, 10.0, 0.0))
        holster.box((-4.3, 8.0, 0.2), (0.9, 4.2, 2.0), "dark_silver")
        holster.box((-4.6, 8.0, 0.2), (0.15, 3.2, 0.3), "channel")
    return model


_LEGS: dict[str, dict[str, object]] = {
    "bubble_ranger": {"belt": "grip", "buckle": "trim", "pouch": "grip", "cloth": "grip", "strap": "suit",
                      "plate": "metal", "knee": "trim", "knee_orb": True},
    "serpent_marksman": {"belt": "grip", "buckle": "trim", "pouch": "scale", "cloth": "scale", "strap": "grip",
                         "plate": "scale", "knee": "trim"},
    "frostfoam_ranger": {"belt": "metal", "buckle": "ice", "pouch": "pearl", "cloth": "pearl", "strap": "foam",
                         "plate": "metal", "knee": "ice"},
    "abyssal_sniper": {"belt": "dark_silver", "buckle": "channel", "pouch": "dark_silver", "cloth": "suit",
                       "strap": "dark", "plate": "dark_silver", "knee": "dark"},
    "draconic_ranger": {"belt": "gold", "buckle": "magma", "pouch": "scale", "cloth": "suit", "strap": "scale",
                        "plate": "scale", "knee": "gold"},
    "chaotic_sovereign": {"belt": "gold", "buckle": "glow", "pouch": "dark", "cloth": "suit", "strap": "filigree",
                          "plate": "dark", "knee": "gold"},
}


def boots(armour: ArmourSet) -> Model:
    """Tall boots: shafts with cuffs, toe caps, soles, and what the set adds (see the module's notes)."""
    model = Model(f"{armour.id}_boots")
    roots = _roots(model, ("right_leg", "left_leg"))
    look = _BOOTS[armour.id]
    for side, tag in SIDES:
        leg = roots["right_leg" if side < 0 else "left_leg"]
        x = side * 1.9
        shaft = leg.sub(f"shaft_{tag}", (x, 6.0, 0.0))
        shaft.box((x, 3.0, 0.0), (4.0, 6.0, 4.0), look["shaft"], inflate=0.5, hide=frozenset({"up", "down"}))
        shaft.box((x, 6.3, 0.0), (5.3, 0.8, 5.3), look["cuff"], hide=frozenset({"down"}))
        shaft.box((x, 4.0, -2.65), (3.2, 2.8, 0.4), look["plate"], engrave=armour.engrave, seed=side)
        foot = leg.sub(f"sabaton_{tag}", (x, 1.0, -1.0))
        foot.box((x, 0.9, -2.9), (4.4, 1.8, 1.6), look["toe"], seed=3)
        foot.box((x, 0.6, -3.9), (3.6, 1.2, 0.8), look["toe"], rotation=(-14.0, 0.0, 0.0), seed=5)
        foot.box((x, 0.15, -0.9), (4.8, 0.3, 6.4), "dark", hide=frozenset({"down"}))
        if look.get("point"):
            foot.box((x, 0.5, -4.6), (1.6, 0.8, 1.6), look["toe"], rotation=(0.0, 45.0, 0.0))
        if look.get("claws"):
            for claw, offset in enumerate((-1.2, 0.0, 1.2)):
                horn(model, f"claw_{tag}_{claw}", f"sabaton_{tag}", (x + offset, 1.0, -4.1), (82.0, 0.0, 0.0),
                     1.8 - 0.2 * abs(offset), 0.7, (30.0, 0.0, 0.0), 3, look["claws"])
        if look.get("spur"):
            spur = foot.sub(f"spur_{tag}", (x, 1.4, 2.4), (-30.0, 0.0, 0.0))
            spur.box((x, 1.4, 3.4), (0.5, 0.5, 2.0), look["spur"], rotation=(0.0, 0.0, 45.0))
        if look.get("crystal"):
            shaft.crystal(f"crystal_shaft_{tag}", (side * 4.5, 4.6, 0.6), 1.8, 0.7, (0.0, 0.0, side * 70.0),
                          material=look["crystal"])
        if armour.channels:
            shaft.sub(f"channel_shin_{tag}", (x, 4.0, -2.9)).box((x, 4.0, -2.9), (0.25, 2.4, 0.15), "channel")
        if armour.id == "chaotic_sovereign":
            for index in range(2):
                floater = leg.sub(f"float_{tag}_{index}", (x + side * (0.6 + index), 1.6, 3.6 + index * 0.6))
                floater.crystal(f"crystal_heel_{tag}_{index}", (x + side * (0.6 + index), 1.0, 3.6 + index * 0.6),
                                1.4 - 0.3 * index, 0.6)
    return model


_BOOTS: dict[str, dict[str, object]] = {
    "bubble_ranger": {"shaft": "grip", "cuff": "suit", "plate": "grip", "toe": "trim"},
    "serpent_marksman": {"shaft": "scale", "cuff": "trim", "plate": "scale", "toe": "scale", "spur": "trim"},
    "frostfoam_ranger": {"shaft": "pearl", "cuff": "foam", "plate": "metal", "toe": "metal", "crystal": "ice"},
    "abyssal_sniper": {"shaft": "dark_silver", "cuff": "dark", "plate": "rune", "toe": "dark_silver",
                       "point": True},
    "draconic_ranger": {"shaft": "scale", "cuff": "gold", "plate": "scale", "toe": "scale", "claws": "gold"},
    "chaotic_sovereign": {"shaft": "dark", "cuff": "gold", "plate": "filigree", "toe": "gold"},
}

PIECES = (("helmet", helmet), ("chestplate", chestplate), ("leggings", leggings), ("boots", boots))
