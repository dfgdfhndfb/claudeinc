"""The frame every weapon of a category shares, and the rig its animations read.

A weapon model is a root bone ``weapon`` with the main grip at the origin (anchor ``grip_r``), the barrel or arrow
pointing to -z. Each category's frame puts the mechanisms the design names in place (``docs/ranger/DESIGN.md``
section 6) and records in a :class:`~tools.ranger_weapons.parts.Rig` where they rest and how far they travel, so
``animations.py`` moves them right for any weapon's proportions; the weapon's own builder dresses the frame.

Shared mechanism names: ``string``, ``string_top``, ``string_bottom``, ``limb_top``, ``limb_bottom``, ``arrow``
(bows; crossbows add ``limb_l``, ``limb_r``, ``string_l``, ``string_r``, ``crank``, ``feeder``, ``cover``,
``latch``), ``slide``, ``bolt``, ``bolt_handle``, ``hammer``, ``trigger``, ``cylinder``, ``magazine``,
``mag_round_<n>``, ``barrel_<n>``, ``chamber_<n>``, ``scope``, ``lens``, ``mode_light_<n>``, ``charge_<n>``,
``jaw``, ``eye_<n>``, ``tentacle_<n>``, ``ring_<n>``, ``float_<n>``, ``core``.
"""

from __future__ import annotations

import math
from dataclasses import dataclass

from tools.summoner_armor.geometry import Model, Vec3

from .palette import WeaponPalette
from .parts import Part, Rig, anchor, bezier, taper
from .roster import BY_ID


@dataclass
class Built:
    """A built weapon: its model and the rig its animations read."""

    model: Model
    rig: Rig


def engraving(palette: WeaponPalette) -> int:
    """How richly a weapon's main metal is engraved, by its rarity: plain for the first rarities, a border from
    rare, dragon scales from epic, runes from legendary (projectiles, not in the roster, get a border)."""
    weapon = BY_ID.get(palette.id)
    if weapon is None:
        return 1
    rank = weapon.rank
    return 0 if rank < 2 else 1 if rank < 3 else 2 if rank < 4 else 3


def start(weapon_id: str) -> tuple[Model, Part]:
    """A new model with its root bone and the main grip anchor."""
    model = Model(f"ranger_{weapon_id}")
    root = Part(model, "weapon", None, (0.0, 0.0, 0.0))
    anchor(model, "grip_r", "weapon", (0.0, 0.0, 0.0))
    return model, root


# ---------------------------------------------------------------------------------------------------------------
# Bows
# ---------------------------------------------------------------------------------------------------------------

@dataclass
class BowShape:
    """A bow's proportions (pixels): ``tip`` is the top limb's tip (y up, z towards the archer; the bottom tip
    mirrors it), ``limb_base`` where the limbs leave the riser, ``nock_y`` the arrow's height, ``draw`` how far
    the string comes back at full draw, ``bend`` how far the limbs bend then (degrees), ``arrow_length`` from nock
    to point, ``arrows`` how many arrows are nocked (fanned in y), ``muzzle_z`` where the ``muzzle`` anchor sits
    along the arrow (just ahead of the riser, unless something the arrow passes through stands further ahead)."""

    tip: tuple[float, float]
    limb_base: tuple[float, float]
    nock_y: float = 2.2
    draw: float = 8.0
    bend: float = 11.0
    arrow_length: float = 15.0
    arrows: int = 1
    arrow_spread: float = 1.6
    muzzle_z: float = -2.2


@dataclass
class Bow:
    """A bow under construction: its parts, ready for the builder to dress."""

    model: Model
    root: Part
    riser: Part
    limb_top: Part
    limb_bottom: Part
    string_top: Part
    string_bottom: Part
    string: Part
    arrow: Part
    shape: BowShape
    rig: Rig

    @property
    def top_tip(self) -> Vec3:
        """The top limb's tip, where the string ties on."""
        return (0.0, self.shape.tip[0], self.shape.tip[1])

    @property
    def bottom_tip(self) -> Vec3:
        """The bottom limb's tip."""
        return (0.0, -self.shape.tip[0], self.shape.tip[1])

    @property
    def nock(self) -> Vec3:
        """Where the arrow sits on the string at rest."""
        return (0.0, self.shape.nock_y, self.shape.tip[1])

    def built(self) -> Built:
        """The finished weapon."""
        return Built(self.model, self.rig)


def bow(weapon_id: str, shape: BowShape) -> Bow:
    """A bow's frame: the riser at the grip, limbs from ``limb_base`` (bending about it), a string tied at the tips
    in two segments meeting at the nock (``string``, which carries the drawing hand ``grip_l`` and the ``arrow``),
    and the ``muzzle`` ahead of the riser at the arrow's height (``BowShape.muzzle_z``). The limbs and string are
    left bare for the builder (see :func:`limb_pair` and :func:`string_pair`)."""
    model, root = start(weapon_id)
    riser = root.sub("riser", (0.0, 0.0, 0.0))
    base_y, base_z = shape.limb_base
    limb_top = riser.sub("limb_top", (0.0, base_y, base_z))
    limb_bottom = riser.sub("limb_bottom", (0.0, -base_y, base_z))
    tip_y, tip_z = shape.tip
    string_top = limb_top.sub("string_top", (0.0, tip_y, tip_z))
    string_bottom = limb_bottom.sub("string_bottom", (0.0, -tip_y, tip_z))
    nock = (0.0, shape.nock_y, tip_z)
    string = root.sub("string", nock)
    anchor(model, "grip_l", "string", nock)
    arrow = string.sub("arrow", nock)
    anchor(model, "muzzle", "riser", (0.0, shape.nock_y, shape.muzzle_z))
    rig = Rig({"category": "BOW", "tip": (tip_y, tip_z), "limb_base": (base_y, base_z), "nock_y": shape.nock_y,
               "draw": shape.draw, "bend": shape.bend, "arrows": shape.arrows})
    return Bow(model, root, riser, limb_top, limb_bottom, string_top, string_bottom, string, arrow, shape, rig)


def limb_pair(frame: Bow, controls: list[tuple[float, float]], width: tuple[float, float],
              depth: tuple[float, float], material: str, *, segments: int = 7, engrave: int = 0,
              x: float = 0.0) -> list[Vec3]:
    """Sweeps both limbs along a Bézier curve of (y, z) ``controls`` for the top limb (the bottom one mirrored),
    from the riser to the tip; ``width`` (x) and ``depth`` (in-plane) taper from base to tip. Returns the top
    limb's curve points (for decorating along it)."""
    points = bezier([(x, y, z) for y, z in controls], segments)
    widths = taper(width[0], width[1], segments)
    depths = taper(depth[0], depth[1], segments)
    frame.limb_top.sweep(points, widths, depths, material, engrave=engrave)
    mirrored = [(px, -py, pz) for px, py, pz in points]
    frame.limb_bottom.sweep(mirrored, widths, depths, material, engrave=engrave, seed=40)
    return points


def string_pair(frame: Bow, material: str = "string", thickness: float = 0.32, glow: str | None = "beam") -> None:
    """The two string segments from the tips to the nock, plus a thin glowing core in each (``glow`` material,
    shown as the string is drawn) and the nocking point's serving."""
    nock = frame.nock
    for part, tip in ((frame.string_top, frame.top_tip), (frame.string_bottom, frame.bottom_tip)):
        part.span(tip, (0.0, nock[1], nock[2]), thickness, thickness, material)
        if glow is not None:
            part.span(tip, (0.0, nock[1], nock[2]), thickness * 0.55, thickness * 0.55, glow)
    frame.string.box(nock, (thickness * 1.6, 0.9, thickness * 1.6), "trim")


def arrow_shaft(frame: Bow, head: str = "metal", fletch: str = "film", shaft: str = "wood",
                y_offsets: tuple[float, ...] = (0.0,)) -> None:
    """The nocked arrow(s): shaft from the nock forwards, fletching at the back and a head at the front."""
    nock = frame.nock
    length = frame.shape.arrow_length
    for index, dy in enumerate(y_offsets):
        y = nock[1] + dy
        z0 = nock[2]
        frame.arrow.span((0.0, y, z0 + 0.2), (0.0, y, z0 - length + 1.4), 0.36, 0.36, shaft, seed=index)
        frame.arrow.box((0.0, y, z0 - length + 0.9), (0.7, 0.7, 1.2), head, rotation=(0.0, 0.0, 45.0))
        frame.arrow.box((0.0, y, z0 - length + 0.2), (0.36, 0.36, 0.7), head, rotation=(0.0, 0.0, 45.0))
        for side in (-1, 1):
            frame.arrow.box((side * 0.45, y, z0 - 1.4), (0.5, 0.08, 2.2), fletch)
        frame.arrow.box((0.0, y + 0.45, z0 - 1.4), (0.08, 0.5, 2.2), fletch)
        frame.arrow.box((0.0, y, z0 + 0.15), (0.5, 0.5, 0.4), "trim")


# ---------------------------------------------------------------------------------------------------------------
# Guns and crossbows: small shared pieces
# ---------------------------------------------------------------------------------------------------------------

class Grip:
    """A raked grip (its bottom further back): places boxes in the grip's own frame, turned ``rake`` degrees
    about x round ``centre`` (a Bedrock turn about x of +t carries +y towards -z, so +rake leans the top
    forwards)."""

    def __init__(self, centre: Vec3 = (0.0, 0.0, 0.0), rake: float = 12.0) -> None:
        self.centre = centre
        self.rake = rake

    def point(self, local: Vec3) -> Vec3:
        """A point given in the grip's frame (offsets from its centre), in file space."""
        t = math.radians(self.rake)
        y, z = local[1], local[2]
        return (self.centre[0] + local[0], self.centre[1] + y * math.cos(t) + z * math.sin(t),
                self.centre[2] - y * math.sin(t) + z * math.cos(t))

    @property
    def down(self) -> Vec3:
        """The unit vector down the grip."""
        t = math.radians(self.rake)
        return (0.0, -math.cos(t), math.sin(t))

    def box(self, part: Part, local: Vec3, size: Vec3, material: str, **kwargs) -> None:
        """A box centred at ``local`` in the grip's frame, turned with the grip."""
        part.box(self.point(local), size, material, rotation=(self.rake, 0.0, 0.0), **kwargs)


def pistol_grip(part: Part, grip: Grip, *, top: float = 1.4, bottom: float = -4.0, width: float = 2.0,
                depth: float = 2.6, panel: str = "grip", frame: str = "metal", window: bool = False,
                strap: float = 0.5, wall: float = 0.3) -> tuple[float, float]:
    """A pistol grip with a magazine well: front and back straps, side panels (the left one, +x, with a window
    onto the magazine if asked) and a top; returns the inner width and depth left for the magazine body."""
    height = top - bottom
    mid = (top + bottom) / 2.0
    grip.box(part, (0.0, mid, -depth / 2.0 + strap / 2.0), (width - 0.05, height, strap), frame)
    grip.box(part, (0.0, mid + 0.1, depth / 2.0 - strap / 2.0), (width - 0.05, height + 0.2, strap), frame, seed=2)
    grip.box(part, (-(width / 2.0 - wall / 2.0), mid, 0.0), (wall, height - 0.1, depth - 0.1), panel, seed=3)
    if window:
        upper = height * 0.3
        grip.box(part, (width / 2.0 - wall / 2.0, top - upper / 2.0 - 0.05, 0.0), (wall, upper, depth - 0.1), panel)
        grip.box(part, (width / 2.0 - wall / 2.0, bottom + 0.75, 0.0), (wall, 1.4, depth - 0.1), panel, seed=5)
        span = height - upper - 1.5
        grip.box(part, (width / 2.0 - wall * 0.3, bottom + 1.45 + span / 2.0, 0.0), (0.08, span, depth - 0.7),
                 "film")
    else:
        grip.box(part, (width / 2.0 - wall / 2.0, mid, 0.0), (wall, height - 0.1, depth - 0.1), panel, seed=4)
    return width - 2.0 * wall - 0.06, depth - 2.0 * strap - 0.06


def trigger_assembly(root: Part, *, y: float = 1.2, z: float = -1.6, guard: str = "metal",
                     size: float = 1.0) -> Part:
    """A trigger guard round a ``trigger`` bone that pivots at its top (pulled back by the fire animation)."""
    root.box((0.0, y - 2.3 * size, z - 0.4 * size), (0.7, 0.45, 3.4 * size), guard)
    root.box((0.0, y - 1.2 * size, z - 2.0 * size), (0.7, 2.4 * size, 0.45), guard)
    trigger = root.sub("trigger", (0.0, y, z))
    trigger.box((0.0, y - 0.8 * size, z + 0.1), (0.4, 1.5 * size, 0.45), "trim", rotation=(-12.0, 0.0, 0.0))
    return trigger


def bubble_column(part: Part, name: str, start: Vec3, end: Vec3, radius: float, count: int) -> list[str]:
    """``count`` bubble orbs evenly spaced from ``start`` to ``end``; returns their bone names."""
    names = []
    for index in range(count):
        share = (index + 0.5) / count
        centre = tuple(a + (b - a) * share for a, b in zip(start, end))
        orb_name = f"orb_{name}_{index}"
        part.orb(orb_name, centre, radius * (0.8 + 0.4 * ((index * 37) % 5) / 4.0))
        names.append(orb_name)
    return names


def chamber(part: Part, centre: Vec3, radius: float, length: float, *, axis: str = "z", liquid: str = "liquid",
            cap: str = "metal", sides: int = 8, fill: float = 0.78, caps: bool = True) -> None:
    """A glass chamber: a soap-film prism with liquid inside and metal caps at both ends."""
    part.prism(centre, radius, length, "film", axis=axis, sides=sides)
    part.prism(centre, radius * fill, length - 0.3, liquid, axis=axis, sides=sides, spin=180.0 / sides)
    if caps:
        index = "xyz".index(axis)
        for end in (-1, 1):
            cap_centre = list(centre)
            cap_centre[index] += end * (length / 2.0 + 0.2)
            part.prism(tuple(cap_centre), radius * 1.12, 0.55, cap, axis=axis, sides=sides)


# ---------------------------------------------------------------------------------------------------------------
# Firearms: pistols, rifles and sniper rifles
# ---------------------------------------------------------------------------------------------------------------

@dataclass
class Gun:
    """A firearm under construction: its static ``body`` and the mechanisms added so far (each recorded in the
    rig for the animations)."""

    model: Model
    root: Part
    body: Part
    rig: Rig

    def built(self) -> Built:
        """The finished weapon.

        :raises ValueError: if an anchor the code reads is missing
        """
        for name in ("grip_r", "grip_l", "muzzle"):
            if not self.model.has(name):
                raise ValueError(f"{self.model.name} lacks its {name} anchor")
        return Built(self.model, self.rig)

    def anchors(self, *, muzzle: Vec3, grip_l: Vec3, eject: Vec3 | None = None, muzzle_parent: str = "body",
                scope_eye: Vec3 | None = None, scope_parent: str = "body") -> None:
        """The anchors the code reads: where shots leave, the support hand, the ejection port, the eye at the
        scope."""
        anchor(self.model, "muzzle", muzzle_parent, muzzle)
        anchor(self.model, "grip_l", "body", grip_l)
        if eject is not None:
            anchor(self.model, "eject", "body", eject)
        if scope_eye is not None:
            anchor(self.model, "scope_eye", scope_parent, scope_eye)

    def slide(self, back: float, travel: float, y: float = 3.0) -> Part:
        """The slide (pistols): pivots at its back, kicks back ``travel`` pixels on each shot."""
        self.rig["slide_travel"] = travel
        return self.root.sub("slide", (0.0, y, back))

    def bolt(self, pivot: Vec3, travel: float, handle: Vec3, lift: float = 0.0) -> tuple[Part, Part]:
        """The bolt (rifles and sniper rifles) running ``travel`` back along z, with its handle on the right
        (-x) turning ``lift`` degrees up about z before it can run (a bolt action) or none (a charging
        handle)."""
        self.rig["bolt_travel"] = travel
        self.rig["handle_lift"] = lift
        bolt = self.root.sub("bolt", pivot)
        return bolt, bolt.sub("bolt_handle", handle)

    def magazine(self, top: Vec3, drop: Vec3, rounds: int = 0) -> Part:
        """The magazine, seated at ``top``; it leaves along ``drop`` (the full travel, pixels) on a reload."""
        self.rig["mag_drop"] = drop
        self.rig["rounds"] = rounds
        return self.root.sub("magazine", top)

    def rounds(self, magazine: Part, points: list[Vec3], radius: float) -> None:
        """Visible rounds (bubbles) in the magazine, topmost first: ``mag_round_<n>``, each an orb."""
        for index, point in enumerate(points):
            holder = magazine.sub(f"mag_round_{index}", point)
            holder.orb(f"orb_round_{index}", point, radius)
        self.rig["rounds"] = len(points)
        self.rig["round_step"] = (tuple(b - a for a, b in zip(points[1], points[0])) if len(points) > 1
                                  else (0.0, 0.0, 0.0))

    def hammer(self, pivot: Vec3) -> Part:
        """A hammer pivoting at its foot (falls forward on a shot)."""
        self.rig["hammer"] = True
        return self.root.sub("hammer", pivot)

    def trigger(self, y: float = 1.2, z: float = -1.6, guard: str = "metal", size: float = 1.0) -> Part:
        """The trigger and its guard."""
        return trigger_assembly(self.body, y=y, z=z, guard=guard, size=size)

    def selector(self, pivot: Vec3, lights: list[Vec3], material: str = "glow") -> Part:
        """A fire selector lever (turns on a mode switch) and its ``mode_light_<n>`` lamps."""
        lever = self.root.sub("selector", pivot)
        lever.box((pivot[0] - 0.35, pivot[1], pivot[2]), (0.3, 0.5, 1.1), "trim")
        for index, point in enumerate(lights):
            lamp = self.body.sub(f"mode_light_{index}", point)
            lamp.box(point, (0.3, 0.45, 0.45), material if ":" in material else f"{material}:{index}")
        return lever


def gun(weapon_id: str, category: str) -> Gun:
    """A firearm's frame: the root, the grip anchor and the static body every other part hangs from."""
    model, root = start(weapon_id)
    body = root.sub("body", (0.0, 0.0, 0.0))
    return Gun(model, root, body, Rig({"category": category}))


def stepped(part: Part, z_front: float, z_back: float, y_low: float, y_high: float, width: float, material: str, *,
            bevel: float = 0.45, engrave: int = 0, seed: int = 0, top: bool = True, bottom: bool = False) -> None:
    """A long block with stepped bevels along its top (and bottom) edges, so it reads rounded: a full-width core
    and narrower strips on top (and below)."""
    low = y_low + (bevel if bottom else 0.0)
    high = y_high - (bevel if top else 0.0)
    part.box((0.0, (low + high) / 2.0, (z_front + z_back) / 2.0), (width, high - low, z_back - z_front), material,
             engrave=engrave, seed=seed)
    if top:
        part.box((0.0, high + bevel / 2.0, (z_front + z_back) / 2.0),
                 (width - bevel * 1.4, bevel, z_back - z_front - 0.1), material, seed=seed + 1)
    if bottom:
        part.box((0.0, low - bevel / 2.0, (z_front + z_back) / 2.0),
                 (width - bevel * 1.4, bevel, z_back - z_front - 0.1), material, seed=seed + 2)


def rail(part: Part, z_front: float, z_back: float, y: float, *, width: float = 1.0, material: str = "metal",
         teeth: int = 0) -> None:
    """A top rail, with ``teeth`` cross slots (small detail, dropped at a distance)."""
    part.box((0.0, y, (z_front + z_back) / 2.0), (width, 0.35, z_back - z_front), material)
    if teeth:
        fine = part.sub(f"fine_{part.name}_rail", part.pivot)
        step = (z_back - z_front) / teeth
        for index in range(teeth):
            fine.box((0.0, y + 0.3, z_front + step * (index + 0.5)), (width + 0.1, 0.25, step * 0.45), material)


def vents(part: Part, z_front: float, z_back: float, y: float, count: int, *, side: float = 1.0,
          height: float = 0.9, material: str = "dark", glow: str | None = "glow", x: float = 1.0) -> None:
    """A row of vent slats on both sides (``x`` off centre), with a glow behind them."""
    step = (z_back - z_front) / count
    for sign in (-1, 1):
        for index in range(count):
            part.box((sign * (x + 0.05), y, z_front + step * (index + 0.5)), (0.2, height, step * 0.5), material)
        if glow is not None:
            part.box((sign * (x - 0.1), y, (z_front + z_back) / 2.0), (0.15, height * 0.8, z_back - z_front - 0.2),
                     glow)


def scope(gun_frame: Gun, front: float, back: float, y: float, radius: float, *, material: str = "metal",
          lens: str = "lens", sides: int = 8, rings: str = "trim", mount: float = 1.2) -> Part:
    """A telescopic sight on a mount: tube, objective and ocular bells, a ``lens`` bone at the front (its cap
    flips on an inspection) and the ``scope_eye`` behind the ocular."""
    sight = gun_frame.root.sub("scope", (0.0, y, (front + back) / 2.0))
    length = back - front
    sight.prism((0.0, y, (front + back) / 2.0), radius, length * 0.7, material, sides=sides)
    sight.prism((0.0, y, front + length * 0.12), radius * 1.35, length * 0.24, material, sides=sides, seed=3)
    sight.prism((0.0, y, back - length * 0.08), radius * 1.2, length * 0.16, material, sides=sides, seed=5)
    for z in (front + length * 0.3, back - length * 0.3):
        sight.prism((0.0, y, z), radius * 1.12, 0.45, rings, sides=sides)
        sight.box((0.0, y - radius - mount / 2.0, z), (0.9, mount + 0.2, 0.8), material)
    sight.box((radius * 0.9, y + 0.2, (front + back) / 2.0), (0.6, 0.6, 0.6), rings)
    sight.box((0.0, y + radius * 0.95, (front + back) / 2.0), (0.6, 0.5, 0.6), rings)
    glass = sight.sub("lens", (0.0, y, front))
    glass.prism((0.0, y, front - 0.05), radius * 1.15, 0.2, lens, sides=sides)
    sight.prism((0.0, y, back + 0.1), radius * 0.9, 0.15, lens, sides=sides)
    gun_frame.rig["scope"] = True
    return sight


# ---------------------------------------------------------------------------------------------------------------
# Crossbows
# ---------------------------------------------------------------------------------------------------------------

@dataclass
class CrossbowBank:
    """One prod and string of a crossbow: ``suffix`` is ``""`` for the first and ``_1``, ``_2`` for more."""

    suffix: str
    limb_l: Part
    limb_r: Part
    string_l: Part
    string_r: Part
    string: Part
    arrow: Part
    tip: Vec3
    nock: Vec3
    span: float


@dataclass
class Crossbow:
    """A crossbow under construction: stock and rails (``body``), one or more prods (banks), and its cocking and
    loading mechanisms."""

    model: Model
    root: Part
    body: Part
    banks: list[CrossbowBank]
    rig: Rig

    def built(self) -> Built:
        """The finished weapon.

        :raises ValueError: if an anchor the code reads is missing
        """
        for name in ("grip_r", "grip_l", "muzzle"):
            if not self.model.has(name):
                raise ValueError(f"{self.model.name} lacks its {name} anchor")
        return Built(self.model, self.rig)


def string_yaw(tip: Vec3, nock: Vec3) -> float:
    """The rest turn about y (degrees) of a crossbow string half hanging from ``tip``: its cube lies along the
    bone's local x (towards -x from a tip on the left, +x from one on the right), and the turn lays it towards
    the nock, so the animation can stretch it along its own length with a scale on x.

    In the x-z plane a Bedrock turn of +t about y carries +x towards -z: it subtracts t from
    ``atan2(-z, x)`` of any vector.
    """
    target = math.atan2(-(nock[2] - tip[2]), nock[0] - tip[0])
    local = math.pi if tip[0] > nock[0] else 0.0
    return math.degrees(local - target)


def crossbow(weapon_id: str, *, prod_z: float, half_span: float, sweep: float, latch_z: float, prod_y: float = 3.0,
             banks: list[tuple[float, float]] | None = None) -> Crossbow:
    """A crossbow's frame: a ``body`` (stock and rail), and per bank (``(y, x)`` offsets; default one centred) a
    prod of two arms ``limb_l`` and ``limb_r`` pivoting near the rail at ``prod_z`` (their tips ``half_span`` out
    and swept ``sweep`` pixels back), string halves ``string_l`` and ``string_r`` hanging from the tips to the
    latch-held centre ``string`` at ``latch_z``, which carries the bolt ``arrow``. At rest the crossbow is spanned
    and loaded."""
    model, root = start(weapon_id)
    body = root.sub("body", (0.0, 0.0, 0.0))
    frames = []
    offsets = banks or [(0.0, 0.0)]
    for index, (dy, dx) in enumerate(offsets):
        suffix = "" if index == 0 else f"_{index}"
        y = prod_y + dy
        limb_l = root.sub(f"limb_l{suffix}", (dx + 0.6, y, prod_z))
        limb_r = root.sub(f"limb_r{suffix}", (dx - 0.6, y, prod_z))
        tip_l = (dx + half_span, y, prod_z + sweep)
        tip_r = (dx - half_span, y, prod_z + sweep)
        nock = (dx, y, latch_z)
        string_l = limb_l.sub(f"string_l{suffix}", tip_l, (0.0, string_yaw(tip_l, nock), 0.0))
        string_r = limb_r.sub(f"string_r{suffix}", tip_r, (0.0, string_yaw(tip_r, nock), 0.0))
        string = root.sub(f"string{suffix}", nock)
        arrow = string.sub(f"arrow{suffix}", nock)
        frames.append(CrossbowBank(suffix, limb_l, limb_r, string_l, string_r, string, arrow, tip_l, nock,
                                   half_span))
    rig = Rig({"category": "CROSSBOW", "banks": len(frames), "prod_z": prod_z, "half_span": half_span,
               "sweep": sweep, "latch_z": latch_z, "bank_offsets": list(offsets), "prod_y": prod_y})
    return Crossbow(model, root, body, frames, rig)


def crossbow_strings(frame: Crossbow, material: str = "string", thickness: float = 0.3,
                     glow: str | None = None) -> None:
    """Every bank's string halves (each laid along its bone's local x, see :func:`string_yaw`) and nock
    serving."""
    for bank in frame.banks:
        dx = bank.nock[0]
        for part, sign in ((bank.string_l, 1), (bank.string_r, -1)):
            tip = (dx + sign * bank.span, bank.nock[1], bank.tip[2])
            length = math.hypot(bank.nock[0] - tip[0], bank.nock[2] - tip[2])
            centre = (tip[0] - sign * length / 2.0, tip[1], tip[2])
            part.box(centre, (length, thickness, thickness), material)
            if glow is not None:
                part.box(centre, (length, thickness * 0.5, thickness * 0.5), glow)
        bank.string.box(bank.nock, (0.9, thickness * 1.8, 0.6), "trim")


def crossbow_bolt(bank: CrossbowBank, length: float, *, head: str = "metal", shaft: str = "metal",
                  fletch: str = "trim", thickness: float = 0.5) -> None:
    """A loaded bolt on a bank: shaft forward from the nock, vanes at the back, a head in front."""
    x, y, z = bank.nock
    y += 0.35
    bank.arrow.span((x, y, z - 0.1), (x, y, z - length + 1.2), thickness, thickness, shaft)
    bank.arrow.box((x, y, z - length + 0.7), (thickness * 1.9, thickness * 1.9, 1.3), head,
                   rotation=(0.0, 0.0, 45.0))
    bank.arrow.box((x, y, z - length + 0.05), (thickness * 0.9, thickness * 0.9, 0.6), head,
                   rotation=(0.0, 0.0, 45.0))
    for angle in (0.0, 90.0):
        bank.arrow.box((x, y, z - 0.9), (1.4, 0.12, 1.4), fletch, rotation=(0.0, 0.0, angle + 45.0))
