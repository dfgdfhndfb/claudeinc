"""The ten sniper rifles (``docs/ranger/DESIGN.md`` section 2 and ``docs/ranger/LOOK.md`` section 3). Long and
heavy, each with its own optic (a ``scope`` with a ``lens`` whose cap flips on inspection, and the ``scope_eye``
anchor behind it). The bolt actions (``bolt`` with a ``bolt_handle`` lifted on the right) are worked by hand after
every shot; the energy rifles charge instead:

* **Pearlshot**: a slim long barrel ringed with pearl, a plain tube scope, a wooden stock;
* **Frostbite Sniper**: a frosted body, an ice-crystal prism for a scope, ice spikes along the barrel;
* **Venom Longshot**: a venom flask under the barrel, a living eye for a scope with tendrils;
* **Bubble Rail**: an open energy channel between two rails, rings floating round it, a glowing core at the back;
* **Portal Piercer**: two scopes stacked, a portal ring round the muzzle;
* **Celestial Longbow Rifle**: a rifle stock and receiver with bow limbs across the barrel and a string;
* **Abyssal Executioner**: massive dark silver with violet runes and a blade under the barrel;
* **Draconic Obliterator**: huge; the muzzle a dragon's head, a core in the receiver, scales;
* **Timebreaker**: a navy barrel turning inside three golden clock rings, a clock-face scope;
* **Bubble Singularity Cannon**: the biggest; a massive body, three floating rainbow cores, a huge lens.
"""

from __future__ import annotations

import math

from .kit import Built, Grip, Gun, engraving, gun, pistol_grip, scope, stepped
from .palette import WeaponPalette
from .parts import Part, bezier

BACK = 3.6


def _base(g: Gun, *, front: float = -6.0, low: float = 1.1, high: float = 4.2, width: float = 2.2,
          material: str = "metal", grip: str = "grip", frame: str = "dark", engrave: int = 0) -> None:
    """Grip, trigger and receiver every sniper rifle has."""
    hold = Grip((0.0, -0.2, 1.0), 18.0)
    pistol_grip(g.body, hold, top=1.4, bottom=-3.4, width=1.9, depth=2.4, panel=grip, frame=frame)
    g.body.box(hold.point((0.0, -3.65, 0.1)), (2.0, 0.4, 2.5), frame, rotation=(18.0, 0.0, 0.0))
    stepped(g.body, front, BACK, low, high, width, material, bevel=0.45, engrave=engrave, bottom=True)
    g.body.box((-width / 2.0 - 0.01, 3.2, -1.0), (0.05, 1.0, 2.4), "dark")
    g.trigger(y=1.0, z=-1.0)


def _bolt_action(g: Gun, *, knob: str = "trim", travel: float = 3.0, body: str = "metal") -> None:
    """A bolt with its handle on the right, lifted 65 degrees and drawn back by hand after every shot."""
    bolt, handle = g.bolt((0.0, 3.2, 0.0), travel, (0.0, 3.2, 0.6), lift=65.0)
    bolt.prism((0.0, 3.2, 1.6), 0.55, 2.8, body, sides=8)
    bolt.prism((0.0, 3.2, 3.2), 0.65, 0.5, knob, sides=8)
    handle.box((-1.1, 3.2, 0.6), (1.6, 0.35, 0.35), body)
    handle.box((-2.0, 3.0, 0.8), (0.7, 0.7, 0.7), knob, rotation=(0.0, 45.0, 0.0))


def _energy_bolt(g: Gun, material: str = "trim") -> None:
    """A charging block for energy rifles: it kicks back on each shot."""
    bolt, handle = g.bolt((0.0, 3.2, -1.0), 1.4, (0.0, 3.2, -1.0))
    bolt.box((-0.95, 3.2, -1.0), (0.3, 0.8, 2.2), material)
    handle.box((-1.4, 3.4, -1.8), (0.8, 0.4, 0.5), material)


def _stock(part: Part, length: float, *, material: str = "wood", pad: str = "dark", thumbhole: bool = True,
           height: float = 3.2) -> None:
    """A long stock: a comb on top, a thumbhole cut, a butt pad."""
    back = BACK + length
    part.span((0.0, 3.4, BACK), (0.0, 3.4, back - 0.4), 1.8, 1.2, material)
    part.sweep([(0.0, 1.2, BACK), (0.0, 0.6, BACK + length * 0.45), (0.0, 0.2, back - 0.4)], 1.8, 1.0, material)
    part.span((0.0, 2.0, BACK + length * 0.5), (0.0, 2.0, back - 0.4), 1.7, 2.0 if thumbhole else 2.4, material,
              seed=3)
    part.box((0.0, 2.0, back), (2.0, height + 0.6, 0.8), pad)


def _barrel(part: Part, back: float, front: float, *, y: float = 2.8, radius: float = 0.55,
            material: str = "metal", tip: str = "trim", sides: int = 8) -> None:
    part.prism((0.0, y, (back + front) / 2.0), radius, back - front, material, sides=sides)
    part.prism((0.0, y, front - 0.4), radius * 1.45, 0.9, tip, sides=sides)
    part.prism((0.0, y, front - 0.88), radius * 0.6, 0.06, "dark", sides=sides)


def _magazine(g: Gun, z: float, *, material: str = "metal", cap: str = "trim", rounds: int = 0) -> Part:
    magazine = g.magazine((0.0, 1.0, z), (0.0, -6.5, 0.5))
    magazine.box((0.0, -0.2, z), (1.4, 2.6, 2.2), material)
    magazine.box((0.0, -1.6, z), (1.7, 0.4, 2.5), cap)
    if rounds:
        g.rounds(magazine, [(0.75, 0.3 - index * 0.7, z) for index in range(rounds)], 0.32)
    return magazine


def pearlshot(palette: WeaponPalette) -> Built:
    g = gun("pearlshot", "SNIPER")
    body = g.body
    _base(g)
    _bolt_action(g, knob="pearl")
    _stock(body, 8.5, material="wood", pad="dark")
    body.box((0.0, 2.3, -9.0), (1.8, 2.0, 6.0), "wood")
    _barrel(body, -6.0, -28.0, radius=0.5)
    for z in (-12.0, -16.0, -20.0, -24.0):
        body.prism((0.0, 2.8, z), 0.68, 0.7, "pearl")
    sight = scope(g, -5.0, 2.5, 6.0, 0.8)
    for z in (-3.0, 0.6):
        sight.prism((0.0, 6.0, z), 0.92, 0.3, "pearl")
    _magazine(g, -3.6, rounds=0)
    g.anchors(muzzle=(0.0, 2.8, -29.0), grip_l=(0.0, 1.0, -9.0), eject=(-1.15, 3.2, -1.0),
              scope_eye=(0.0, 6.0, 3.6), scope_parent="scope")
    return g.built()


def frostbite_sniper(palette: WeaponPalette) -> Built:
    g = gun("frostbite_sniper", "SNIPER")
    body = g.body
    e = engraving(palette)
    _base(g, engrave=e)
    _bolt_action(g, knob="ice")
    _stock(body, 8.5, material="metal", pad="trim")
    body.box((0.0, 2.3, -9.5), (1.9, 2.0, 7.0), "metal")
    _barrel(body, -6.0, -29.0, radius=0.55, tip="trim")
    # Ice crusting the barrel and the body.
    for index, (z, length, tilt) in enumerate(((-9.0, 1.4, 25.0), (-13.5, 1.8, -10.0), (-18.0, 1.3, 20.0),
                                               (-22.0, 1.0, -15.0), (6.0, 1.2, 30.0))):
        y = 3.3 if z < 0 else 3.9
        body.crystal(f"crystal_frost_{index}", (0.0, y, z), length, 0.65, (tilt, 0.0, 0.0), material="ice")
    for sign in (-1, 1):
        body.box((sign * 1.12, 2.6, -2.0), (0.06, 0.3, 7.0), "channel")
    # The scope: an ice crystal prism in silver mounts.
    sight = g.root.sub("scope", (0.0, 6.2, -1.2))
    sight.prism((0.0, 6.2, -1.2), 1.05, 6.6, "ice", sides=6)
    sight.prism((0.0, 6.2, -1.2), 0.55, 7.0, "crystal", sides=6, spin=30.0)
    for z in (-3.2, 0.8):
        sight.prism((0.0, 6.2, z), 1.15, 0.4, "trim", sides=6)
        sight.box((0.0, 4.8, z), (0.8, 1.6, 0.7), "metal")
    sight.crystal("crystal_scope_tip", (0.0, 6.2, -4.5), 1.6, 0.9, (-90.0, 0.0, 0.0), material="ice")
    lens = sight.sub("lens", (0.0, 6.2, -4.55))
    lens.prism((0.0, 6.2, -4.55), 0.9, 0.15, "lens", sides=6)
    g.rig["scope"] = True
    _magazine(g, -3.6, cap="trim")
    g.anchors(muzzle=(0.0, 2.8, -30.0), grip_l=(0.0, 1.0, -9.5), eject=(-1.15, 3.2, -1.0),
              scope_eye=(0.0, 6.2, 2.6), scope_parent="scope")
    return g.built()


def venom_longshot(palette: WeaponPalette) -> Built:
    g = gun("venom_longshot", "SNIPER")
    body = g.body
    _base(g, material="dark", grip="flesh")
    _bolt_action(g, knob="venom_glass", body="dark")
    _stock(body, 8.0, material="dark", pad="flesh")
    _barrel(body, -6.0, -28.0, radius=0.5, material="dark", tip="flesh")
    for index in range(4):
        body.prism((0.0, 2.8, -24.5 - index * 0.7), 0.7 - index * 0.04, 0.3, "flesh")
    # The venom flask slung under the barrel.
    flask = body.sub("chamber_0", (0.0, 1.0, -11.0))
    flask.prism((0.0, 1.0, -11.0), 1.0, 7.0, "film", sides=8)
    flask.prism((0.0, 1.0, -11.0), 0.8, 6.7, "venom_glass", sides=8, spin=22.5)
    for z in (-7.4, -14.6):
        flask.prism((0.0, 1.0, z), 1.12, 0.45, "trim", sides=8)
    body.box((0.0, 2.0, -11.0), (0.8, 0.6, 6.0), "dark")
    body.orb("orb_venom", (0.0, 1.0, -9.0), 0.4)
    # A living eye for a scope, tendrils gripping the rail.
    sight = g.root.sub("scope", (0.0, 6.0, -1.0))
    sight.prism((0.0, 6.0, -1.0), 1.1, 3.6, "flesh", sides=8)
    sight.prism((0.0, 6.0, -1.0), 1.2, 0.5, "trim", sides=8)
    for sign in (-1, 1):
        sight.sweep([(sign * 0.7, 5.2, -2.5), (sign * 1.3, 4.4, -3.4), (sign * 1.0, 3.9, -4.4)], 0.35, 0.35,
                    "flesh")
        sight.sweep([(sign * 0.7, 5.2, 0.5), (sign * 1.3, 4.4, 1.2), (sign * 1.0, 3.9, 2.2)], 0.35, 0.35, "flesh")
    eye = sight.sub("eye_0", (0.0, 6.0, -3.0))
    eye.box((0.0, 6.0, -3.0), (1.7, 1.7, 0.6), "eye")
    lens = sight.sub("lens", (0.0, 6.0, -3.35))
    lens.box((0.0, 6.65, -3.35), (1.8, 0.5, 0.3), "flesh")
    sight.prism((0.0, 6.0, 1.0), 0.8, 0.3, "lens")
    g.rig["scope"] = True
    _magazine(g, -3.6, material="dark", cap="flesh")
    g.anchors(muzzle=(0.0, 2.8, -29.0), grip_l=(0.0, 2.0, -16.5), eject=(-1.15, 3.2, -1.0),
              scope_eye=(0.0, 6.0, 2.2), scope_parent="scope")
    return g.built()


def bubble_rail(palette: WeaponPalette) -> Built:
    g = gun("bubble_rail", "SNIPER")
    body = g.body
    e = engraving(palette)
    _base(g, engrave=e)
    _energy_bolt(g)
    _stock(body, 8.0, material="metal", pad="trim", thumbhole=False)
    # The open channel between two rails.
    for sign in (-1, 1):
        body.span((sign * 1.0, 2.8, -6.0), (sign * 1.0, 2.8, -30.0), 0.6, 1.6, "metal")
        body.span((sign * 0.7, 2.8, -6.5), (sign * 0.7, 2.8, -29.5), 0.1, 0.5, "trim")
    body.span((0.0, 1.9, -6.0), (0.0, 1.9, -30.0), 2.6, 0.5, "metal")
    body.span((0.0, 2.8, -6.2), (0.0, 2.8, -29.6), 0.45, 0.45, "channel")
    body.box((0.0, 2.8, -30.3), (2.6, 2.4, 0.7), "trim")
    for index in range(4):
        z = -9.0 - index * 5.6
        ring = body.sub(f"ring_{index}", (0.0, 2.8, z))
        ring.ring((0.0, 2.8, z), 1.7, 0.3, 0.45, "channel" if index % 2 else "trim", axis="z", count=14)
    g.rig["rings"] = {f"ring_{index}": (2, 1.0 if index % 2 else -1.0) for index in range(4)}
    core = body.sub("core", (0.0, 3.0, -4.0))
    core.prism((0.0, 3.0, -4.0), 0.8, 1.6, "glow", sides=8)
    body.orb("orb_core_rail", (0.0, 3.0, -4.0), 1.25)
    for index in range(5):
        lamp = body.sub(f"charge_{index}", (1.12, 2.0, 2.4 - index * 0.9))
        lamp.box((1.12, 2.0, 2.4 - index * 0.9), (0.08, 0.4, 0.6), "glow")
    scope(g, -5.0, 1.8, 6.2, 0.75, rings="channel")
    _magazine(g, -2.4, rounds=0)
    g.anchors(muzzle=(0.0, 2.8, -30.8), grip_l=(0.0, 1.4, -10.0), eject=(-1.15, 3.2, -1.0),
              scope_eye=(0.0, 6.2, 2.9), scope_parent="scope")
    return g.built()


def portal_piercer(palette: WeaponPalette) -> Built:
    g = gun("portal_piercer", "SNIPER")
    body = g.body
    e = engraving(palette)
    _base(g, material="dark", engrave=e)
    _bolt_action(g, knob="trim")
    _stock(body, 8.0, material="dark", pad="trim")
    body.box((0.0, 2.3, -9.5), (1.9, 2.0, 7.0), "dark")
    _barrel(body, -6.0, -27.0, radius=0.55, material="metal")
    for sign in (-1, 1):
        body.box((sign * 1.12, 3.0, -2.0), (0.06, 0.25, 7.0), "channel")
    # Two scopes stacked: the main one and a smaller one above it.
    sight = scope(g, -5.0, 2.0, 5.8, 0.75, material="dark", rings="trim")
    upper = sight.sub("scope_upper", (0.0, 7.9, -1.0))
    upper.prism((0.0, 7.9, -1.0), 0.5, 4.6, "dark")
    upper.prism((0.0, 7.9, -3.4), 0.66, 0.6, "trim")
    upper.prism((0.0, 7.9, -3.75), 0.55, 0.1, "lens")
    upper.box((0.0, 7.0, -1.0), (0.5, 1.0, 0.8), "trim")
    # The portal ring round the muzzle.
    portal = body.sub("ring_0", (0.0, 2.8, -27.0))
    portal.ring((0.0, 2.8, -27.0), 1.8, 0.35, 0.45, "channel", axis="z", count=16)
    portal.ring((0.0, 2.8, -27.0), 1.3, 0.2, 0.3, "channel:1", axis="z", count=14)
    body.orb("orb_core_portal", (0.0, 2.8, -27.0), 1.1)
    for angle in (90.0, 210.0, 330.0):
        rad = math.radians(angle)
        body.box((2.3 * math.cos(rad), 2.8 + 2.3 * math.sin(rad), -26.4), (0.4, 0.4, 1.6), "trim",
                 rotation=(0.0, 0.0, angle))
    g.rig["rings"] = {"ring_0": (2, 1.0)}
    _magazine(g, -3.6, material="dark")
    g.anchors(muzzle=(0.0, 2.8, -28.4), grip_l=(0.0, 1.0, -9.5), eject=(-1.15, 3.2, -1.0),
              scope_eye=(0.0, 5.8, 2.9), scope_parent="scope")
    return g.built()


def celestial_longbow_rifle(palette: WeaponPalette) -> Built:
    g = gun("celestial_longbow_rifle", "SNIPER")
    body = g.body
    e = engraving(palette)
    _base(g, material="metal", grip="grip", frame="gold", engrave=e)
    _energy_bolt(g, material="gold")
    _stock(body, 8.5, material="metal", pad="gold")
    for sign in (-1, 1):
        body.box((sign * 1.13, 2.5, 6.0), (0.06, 1.4, 5.0), "filigree")
    body.box((0.0, 2.3, -9.0), (1.9, 2.0, 6.0), "metal")
    _barrel(body, -6.0, -27.0, radius=0.55, tip="gold")
    for z in (-14.0, -20.0):
        body.prism((0.0, 2.8, z), 0.72, 0.5, "gold")
    # Bow limbs across the barrel and their string, drawn back by the charge.
    riser = body.sub("riser", (0.0, 2.8, -12.0))
    riser.box((0.0, 2.8, -12.0), (5.0, 1.4, 1.6), "gold")
    for name, sign in (("limb_l", 1), ("limb_r", -1)):
        limb = g.root.sub(name, (sign * 2.4, 2.8, -12.0))
        points = bezier([(sign * 2.4, 2.8, -12.0), (sign * 6.0, 2.8, -12.6), (sign * 8.6, 2.8, -11.2),
                         (sign * 9.6, 2.8, -9.8)], 5)
        for first, second in zip(points, points[1:]):
            centre = tuple((a + b) / 2.0 for a, b in zip(first, second))
            yaw = math.degrees(math.atan2(-(second[2] - first[2]), second[0] - first[0]))
            limb.box(centre, (math.dist(first, second) + 0.4, 1.0, 0.8), "metal", rotation=(0.0, yaw, 0.0))
            limb.box((centre[0], centre[1] + 0.55, centre[2]), (math.dist(first, second) + 0.3, 0.15, 0.5),
                     "filigree", rotation=(0.0, yaw, 0.0))
        limb.crystal(f"crystal_star_{name}", (sign * 9.6, 3.2, -9.8), 1.4, 0.8)
        string = limb.sub(f"string_{name[-1]}", (sign * 9.6, 2.8, -9.8))
        dx, dz = -sign * 9.6, -6.0 + 9.8
        length = math.hypot(dx, dz)
        string.box((sign * 9.6 + dx / 2.0, 2.8, -9.8 + dz / 2.0), (length, 0.25, 0.25), "string",
                   rotation=(0.0, math.degrees(math.atan2(-dz, dx)), 0.0))
        string.box((sign * 9.6 + dx / 2.0, 2.8, -9.8 + dz / 2.0), (length, 0.12, 0.12), "beam",
                   rotation=(0.0, math.degrees(math.atan2(-dz, dx)), 0.0))
    g.rig["crossbow_limbs"] = True
    sight = scope(g, -5.0, 2.0, 6.0, 0.8, material="metal", rings="gold")
    sight.crystal("crystal_star_scope", (0.0, 6.9, -1.5), 1.0, 0.6)
    for index in range(4):
        lamp = body.sub(f"charge_{index}", (1.12, 2.0, 2.0 - index * 0.9))
        lamp.box((1.12, 2.0, 2.0 - index * 0.9), (0.08, 0.4, 0.6), "glow")
    _magazine(g, -3.6, cap="gold")
    g.anchors(muzzle=(0.0, 2.8, -28.4), grip_l=(0.0, 1.0, -8.5), eject=(-1.15, 3.2, -1.0),
              scope_eye=(0.0, 6.0, 3.0), scope_parent="scope")
    return g.built()


def abyssal_executioner(palette: WeaponPalette) -> Built:
    g = gun("abyssal_executioner", "SNIPER")
    body = g.body
    e = engraving(palette)
    _base(g, material="dark_silver", width=2.6, high=4.6, engrave=e, frame="dark")
    for sign in (-1, 1):
        body.box((sign * 1.32, 2.8, -1.0), (0.08, 1.8, 7.0), "rune")
        body.box((sign * 1.33, 4.0, -1.0), (0.06, 0.2, 7.0), "channel")
    _bolt_action(g, knob="dark", travel=3.4, body="dark_silver")
    _stock(body, 9.0, material="dark_silver", pad="dark", height=3.6)
    # A heavy square shroud and a brake, and the blade under the barrel.
    body.box((0.0, 2.8, -11.0), (2.4, 2.4, 10.0), "dark_silver", engrave=e)
    for index in range(4):
        body.box((0.0, 2.8, -7.0 - index * 2.6), (2.6, 2.6, 0.4), "dark")
    _barrel(body, -16.0, -29.0, radius=0.7, material="dark_silver", tip="dark")
    for index in range(3):
        body.box((0.0, 2.8, -29.4 - index * 0.55), (2.4, 0.4, 0.3), "dark")
    blade = body.sub("blade", (0.0, 1.2, -16.0))
    blade.box((0.0, 0.9, -21.0), (0.35, 1.4, 10.0), "dark_silver")
    blade.box((0.0, 0.15, -21.0), (0.25, 0.3, 10.0), "trim")
    blade.box((0.0, 0.8, -26.6), (0.3, 1.0, 1.6), "dark_silver", rotation=(-30.0, 0.0, 0.0))
    blade.box((0.0, 1.0, -21.0), (0.4, 0.25, 8.0), "channel")
    sight = scope(g, -5.5, 2.5, 6.6, 1.0, material="dark", rings="dark_silver")
    sight.box((0.0, 7.7, -1.5), (0.8, 0.5, 4.0), "rune")
    g.selector((-1.35, 2.0, 1.8), [(1.32, 1.8, 2.2), (1.32, 1.8, 1.5)], "glow")
    _magazine(g, -3.6, material="dark_silver", cap="dark")
    g.anchors(muzzle=(0.0, 2.8, -30.4), grip_l=(0.0, 1.2, -11.0), eject=(-1.35, 3.2, -1.0),
              scope_eye=(0.0, 6.6, 3.7), scope_parent="scope")
    return g.built()


def draconic_obliterator(palette: WeaponPalette) -> Built:
    g = gun("draconic_obliterator", "SNIPER")
    body = g.body
    e = engraving(palette)
    _base(g, width=2.6, high=4.8, engrave=e, grip="scale", frame="dark")
    for sign in (-1, 1):
        body.box((sign * 1.32, 2.6, 0.6), (0.06, 1.8, 5.6), "scale")
    _bolt_action(g, knob="gold", travel=3.4)
    _stock(body, 9.5, material="metal", pad="gold", height=3.6)
    for index in range(5):
        body.box((0.0, 4.4 - index * 0.2, 4.6 + index * 1.6), (0.5, 1.0, 1.0), "gold", rotation=(40.0, 0.0, 0.0))
    # The core in the receiver's front.
    body.orb("orb_core_dragon", (0.0, 3.0, -4.6), 1.5)
    core = body.sub("core", (0.0, 3.0, -4.6))
    core.prism((0.0, 3.0, -4.6), 0.8, 1.6, "magma", sides=8)
    for z in (-3.0, -6.2):
        body.prism((0.0, 3.0, z), 1.55, 0.45, "gold")
    body.prism((0.0, 2.8, -12.0), 1.2, 12.0, "metal", engrave=e)
    for index in range(5):
        body.prism((0.0, 2.8, -7.5 - index * 2.3), 1.35, 0.7, "scale")
    # The dragon's head at the muzzle, its jaw opening on the shot.
    head = body.sub("head", (0.0, 2.8, -18.0))
    head.box((0.0, 3.7, -20.0), (2.6, 1.8, 4.4), "scale")
    head.box((0.0, 4.6, -19.4), (1.9, 0.6, 3.0), "scale", seed=3)
    head.box((0.0, 3.4, -22.8), (2.0, 1.1, 1.6), "scale", seed=5)
    for sign in (-1, 1):
        head.box((sign * 1.3, 4.1, -20.6), (0.2, 0.45, 0.7), "eye")
        horn = [(sign * 0.9, 4.8, -18.6), (sign * 1.4, 5.8, -17.0), (sign * 1.6, 6.4, -15.2)]
        head.sweep(horn, [0.6, 0.45], 0.6, "gold")
        for index in range(3):
            head.box((sign * 0.7, 2.9, -21.0 - index * 0.7), (0.25, 0.6, 0.25), "bone")
    jaw = g.root.sub("jaw", (0.0, 2.2, -18.5))
    jaw.box((0.0, 1.8, -20.6), (2.2, 0.9, 4.2), "scale")
    for sign in (-1, 1):
        for index in range(3):
            jaw.box((sign * 0.65, 2.4, -21.2 - index * 0.7), (0.25, 0.5, 0.25), "bone")
    body.prism((0.0, 2.8, -22.6), 0.55, 0.2, "magma")
    sight = scope(g, -5.5, 2.5, 6.8, 1.0, material="metal", rings="gold")
    sight.box((0.0, 7.9, -1.5), (0.4, 0.6, 3.0), "scale")
    for index in range(3):
        lamp = body.sub(f"charge_{index}", (1.32, 4.2, 2.4 - index * 0.9))
        lamp.box((1.32, 4.2, 2.4 - index * 0.9), (0.08, 0.4, 0.6), "glow")
    g.selector((-1.35, 2.0, 1.8), [(1.32, 1.8, 2.2), (1.32, 1.8, 1.5)], "glow")
    _magazine(g, -2.0, cap="gold")
    g.anchors(muzzle=(0.0, 2.8, -23.6), grip_l=(0.0, 1.0, -11.0), eject=(-1.35, 3.2, -1.0),
              scope_eye=(0.0, 6.8, 3.7), scope_parent="scope")
    return g.built()


def timebreaker(palette: WeaponPalette) -> Built:
    g = gun("timebreaker", "SNIPER")
    body = g.body
    e = engraving(palette)
    _base(g, material="metal", engrave=e, frame="gold")
    _bolt_action(g, knob="gold")
    _stock(body, 8.5, material="metal", pad="gold")
    for sign in (-1, 1):
        body.box((sign * 1.13, 2.6, 6.2), (0.06, 1.4, 4.6), "filigree")
    _barrel(body, -6.0, -28.0, radius=0.6, tip="gold")
    # The glowing mechanism: gears behind a window on the left.
    gear = body.sub("gear", (1.15, 2.8, -2.0))
    gear.hexagon((1.15, 2.8, -2.0), 0.9, 0.12, "gold", facing="x")
    gear.box((1.2, 2.8, -2.0), (0.1, 0.5, 0.5), "glow:1")
    # Three golden clock rings round the barrel, each turning at its own pace.
    for index, (z, radius) in enumerate(((-11.0, 2.1), (-16.0, 2.5), (-21.0, 2.1))):
        ring = body.sub(f"ring_{index}", (0.0, 2.8, z))
        ring.ring((0.0, 2.8, z), radius, 0.3, 0.45, "gold", axis="z", count=16)
        for mark in range(12):
            angle = math.radians(mark * 30.0)
            ring.box(((radius - 0.2) * math.cos(angle), 2.8 + (radius - 0.2) * math.sin(angle), z),
                     (0.15, 0.4 if mark % 3 else 0.7, 0.2), "glow", rotation=(0.0, 0.0, mark * 30.0 - 90.0))
        ring.box((0.0, 2.8 + radius * 0.45, z), (0.15, radius * 0.9, 0.15), "gold")
    g.rig["rings"] = {"ring_0": (2, 1.0), "ring_1": (2, -0.5), "ring_2": (2, 2.0)}
    # A clock-face scope.
    sight = scope(g, -5.0, 2.2, 6.2, 0.85, material="metal", rings="gold")
    sight.ring((0.0, 6.2, -4.9), 1.15, 0.2, 0.2, "gold", axis="z", count=12)
    _magazine(g, -3.6, cap="gold")
    g.anchors(muzzle=(0.0, 2.8, -29.0), grip_l=(0.0, 1.0, -9.0), eject=(-1.15, 3.2, -1.0),
              scope_eye=(0.0, 6.2, 3.2), scope_parent="scope")
    return g.built()


def bubble_singularity_cannon(palette: WeaponPalette) -> Built:
    g = gun("bubble_singularity_cannon", "SNIPER")
    body = g.body
    e = engraving(palette)
    _base(g, width=3.0, low=0.9, high=5.2, engrave=e, frame="gold")
    for sign in (-1, 1):
        body.box((sign * 1.52, 3.0, -1.0), (0.08, 2.4, 7.0), "filigree")
        body.box((sign * 1.53, 4.5, -1.0), (0.06, 0.25, 7.0), "channel:1")
    _energy_bolt(g, material="gold")
    _stock(body, 9.5, material="metal", pad="gold", height=4.0)
    # A massive barrel housing with chambers along it.
    body.prism((0.0, 3.0, -14.0), 1.8, 16.0, "metal", engrave=e)
    for index in range(4):
        z = -8.0 - index * 4.0
        chamber = body.sub(f"chamber_{index}", (0.0, 3.0, z))
        chamber.prism((0.0, 3.0, z), 1.95, 1.2, "gold")
        chamber.prism((0.0, 3.0, z), 2.0, 0.5, f"channel:{index % 3}")
    body.prism((0.0, 3.0, -23.4), 2.3, 2.8, "gold")
    body.prism((0.0, 3.0, -24.9), 1.2, 0.2, "glow")
    for index in range(8):
        angle = math.radians(index * 45.0)
        body.box((2.4 * math.cos(angle), 3.0 + 2.4 * math.sin(angle), -25.6), (0.4, 0.4, 1.6), "gold",
                 rotation=(0.0, 0.0, index * 45.0))
    # Three floating rainbow cores.
    for index, (x, y, z) in enumerate(((0.0, 7.6, -12.0), (3.4, 3.6, -16.0), (-3.4, 3.6, -16.0))):
        core = body.sub(f"float_{index}", (x, y, z))
        core.ring((x, y, z), 1.25, 0.2, 0.3, "gold", axis="z", count=12)
        core.orb(f"orb_core_{index}", (x, y, z), 1.0)
    # The huge optic.
    sight = scope(g, -6.5, 3.0, 8.0, 1.3, material="metal", rings="gold")
    sight.prism((0.0, 8.0, -7.0), 2.0, 1.4, "gold")
    g.selector((-1.55, 2.0, 1.8), [(1.52, 1.8, 2.2), (1.52, 1.8, 1.5)], "glow:2")
    _magazine(g, -2.6, cap="gold")
    g.anchors(muzzle=(0.0, 3.0, -26.0), grip_l=(0.0, 0.6, -12.0), eject=(-1.55, 3.2, -1.0),
              scope_eye=(0.0, 8.0, 4.1), scope_parent="scope")
    return g.built()


BUILDERS = {
    "pearlshot": pearlshot,
    "frostbite_sniper": frostbite_sniper,
    "venom_longshot": venom_longshot,
    "bubble_rail": bubble_rail,
    "portal_piercer": portal_piercer,
    "celestial_longbow_rifle": celestial_longbow_rifle,
    "abyssal_executioner": abyssal_executioner,
    "draconic_obliterator": draconic_obliterator,
    "timebreaker": timebreaker,
    "bubble_singularity_cannon": bubble_singularity_cannon,
}
