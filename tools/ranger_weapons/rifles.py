"""The ten automatic and assault rifles (``docs/ranger/DESIGN.md`` section 2). Every rifle has a pistol grip at the
origin, a receiver whose ``bolt`` carrier shows through the ejection port on the right (-x) and runs back on every
shot (its ``bolt_handle`` with it), a magazine in front of the trigger and a support hand on the handguard; what
it is built of makes it itself:

* **Bubble Carbine**: compact; short handguard, a curved see-through magazine of bubbles, a folding skeleton stock,
  blue energy lines;
* **Foamstorm AR**: long; a vented handguard glowing between its slats, a straight clear magazine, a carry handle
  and a muzzle brake;
* **Serpent Assault Rifle**: curved ribs like a serpent's body round the handguard, scales on the receiver, a
  turquoise core in a window, a serpent's head at the muzzle and a curved stock;
* **Frostline**: white and blue; two frost tubes along the sides, crystals sprouting along the top, a coolant drum
  magazine;
* **Emberstorm**: red and gold; a glowing heat chamber in the receiver, energy channels along a finned barrel
  shroud;
* **Tri-Bubble Rifle**: three chambers (cyan, magenta, yellow) stacked in a triangle round a triple barrel that
  turns to the chosen mode;
* **Arc Jelly Rifle**: a pulsing jelly chamber in a cage over the receiver and arc prongs at the muzzle that swing
  open as it fires;
* **Hivebreaker**: a hexagonal honeycomb magazine, insect wings along the handguard, a honey chamber and mandibles
  at the muzzle;
* **Draconic Assault**: dark metal with dragon scales, an energy core in the receiver, a claw-shaped handguard and
  a spiked muzzle;
* **Chaotic Bubble Rifle**: dark violet, rainbow channels in three colours, a heart-like core, broken plates
  floating along it.
"""

from __future__ import annotations

import math

from .kit import Built, Grip, Gun, engraving, gun, pistol_grip, rail, stepped, vents
from .palette import WeaponPalette
from .parts import Part, bezier

RECEIVER_BACK = 3.6


def _grip(g: Gun, material: str = "grip", frame: str = "dark", rake: float = 16.0) -> None:
    grip = Grip((0.0, -0.2, 0.9), rake)
    pistol_grip(g.body, grip, top=1.4, bottom=-3.6, width=1.9, depth=2.4, panel=material, frame=frame)
    g.body.box(grip.point((0.0, -3.85, 0.1)), (2.0, 0.4, 2.5), frame, rotation=(rake, 0.0, 0.0))


def _receiver(g: Gun, front: float, *, low: float = 1.1, high: float = 4.4, width: float = 2.2,
              material: str = "metal", engrave: int = 0) -> None:
    """The receiver from the stock to ``front``, with the ejection port on the right."""
    stepped(g.body, front, RECEIVER_BACK, low, high, width, material, bevel=0.45, engrave=engrave, bottom=True)
    g.body.box((-width / 2.0 - 0.01, 3.2, -1.2), (0.05, 1.1, 2.6), "dark")


def _bolt(g: Gun, travel: float = 2.4, handle_side: float = -1.0, material: str = "trim") -> None:
    """The bolt carrier behind the port and its charging handle sticking out on the right."""
    bolt, handle = g.bolt((0.0, 3.2, -1.2), travel, (0.0, 3.2, -1.2))
    bolt.box((-0.85, 3.2, -1.2), (0.3, 0.9, 2.4), material)
    handle.box((handle_side * 1.5, 3.4, -2.2), (1.0, 0.45, 0.5), material)
    handle.box((handle_side * 2.0, 3.4, -2.2), (0.4, 0.7, 0.7), "dark")


def _stock_solid(part: Part, length: float, *, material: str = "metal", pad: str = "dark", y: float = 2.4,
                 height: float = 3.0, drop: float = 0.8) -> None:
    """A solid stock from the receiver back ``length`` pixels, dropping a little towards the butt."""
    back = RECEIVER_BACK + length
    part.sweep([(0.0, y + 0.6, RECEIVER_BACK - 0.2), (0.0, y + 0.3, RECEIVER_BACK + length * 0.5),
                (0.0, y - drop + 0.4, back - 0.5)], [1.8, 1.8], height, material)
    part.box((0.0, y - drop + 0.2, back), (2.0, height + 0.6, 0.8), pad)


def _stock_skeleton(part: Part, length: float, material: str = "metal") -> None:
    """A folding skeleton stock: two struts and a butt plate."""
    back = RECEIVER_BACK + length
    part.span((0.0, 3.6, RECEIVER_BACK), (0.0, 3.6, back), 1.2, 0.6, material)
    part.sweep([(0.0, 1.6, RECEIVER_BACK), (0.0, 1.0, back - 0.3)], 1.0, 0.6, material)
    part.box((0.0, 2.3, back), (1.6, 3.6, 0.7), "dark")


def _handguard(part: Part, back: float, front: float, *, y: float = 2.9, radius: float = 1.35,
               material: str = "metal", sides: int = 8, engrave: int = 0) -> None:
    part.prism((0.0, y, (back + front) / 2.0), radius, back - front, material, sides=sides, engrave=engrave)


def _barrel(part: Part, back: float, front: float, *, y: float = 2.9, radius: float = 0.5,
            material: str = "metal", tip: str = "trim") -> None:
    part.prism((0.0, y, (back + front) / 2.0), radius, back - front, material)
    part.prism((0.0, y, front - 0.35), radius * 1.4, 0.8, tip)
    part.prism((0.0, y, front - 0.78), radius * 0.7, 0.06, "dark")


def _box_magazine(g: Gun, z: float, *, length: float = 5.5, width: float = 1.4, depth: float = 2.0,
                  curve: float = 12.0, body: str = "film", rounds: int = 5, radius: float = 0.38,
                  cap: str = "metal", segments: int = 3) -> Part:
    """A (curved) magazine under the receiver at ``z``: segments tilting more and more forward, with bubble
    rounds inside when it is see-through."""
    top = (0.0, 1.0, z)
    magazine = g.magazine(top, (0.0, -8.0, 1.2), rounds=0)
    y, cz = 1.2, z
    centres = []
    for index in range(segments):
        tilt = curve * (index + 0.5) / segments
        step = length / segments
        mid_y = y - step / 2.0 * math.cos(math.radians(tilt))
        mid_z = cz - step / 2.0 * math.sin(math.radians(tilt))
        magazine.box((0.0, mid_y, mid_z), (width, step + 0.12, depth), body, rotation=(-tilt, 0.0, 0.0),
                     seed=index)
        centres.append((0.0, mid_y, mid_z))
        y = mid_y - step / 2.0 * math.cos(math.radians(tilt))
        cz = mid_z - step / 2.0 * math.sin(math.radians(tilt))
    magazine.box((0.0, y - 0.25, cz), (width + 0.4, 0.5, depth + 0.4), cap, rotation=(-curve, 0.0, 0.0))
    magazine.box((0.0, 1.0, z), (width + 0.3, 0.5, depth + 0.3), cap)
    if rounds:
        points = []
        for index in range(rounds):
            share = (index + 0.5) / rounds
            point_y = 1.2 + (y - 1.2) * share
            point_z = z + (cz - z) * share * share
            points.append((0.0, point_y, point_z))
        g.rounds(magazine, points, radius)
    return magazine


def bubble_carbine(palette: WeaponPalette) -> Built:
    g = gun("bubble_carbine", "RIFLE")
    body = g.body
    _grip(g)
    _receiver(g, -6.0)
    _bolt(g)
    g.trigger(y=1.0, z=-1.0)
    rail(body, -5.8, 3.2, 4.65, teeth=8)
    _stock_skeleton(body, 7.0)
    _handguard(body, -6.0, -11.6, radius=1.3)
    for sign in (-1, 1):
        body.box((sign * 1.22, 2.9, -8.8), (0.1, 0.3, 4.6), "channel")
        body.box((sign * 1.12, 3.5, -0.6), (0.1, 0.25, 6.0), "channel")
    _barrel(body, -11.6, -15.0)
    body.box((0.0, 4.75, -13.6), (0.3, 1.0, 0.4), "trim")
    _box_magazine(g, -4.2, length=5.2, curve=16.0)
    g.selector((-1.15, 2.0, 1.6), [(1.12, 2.3, 1.9), (1.12, 2.3, 1.2)], "glow")
    g.anchors(muzzle=(0.0, 2.9, -15.9), grip_l=(0.0, 1.5, -9.0), eject=(-1.15, 3.2, -1.2))
    return g.built()


def foamstorm_ar(palette: WeaponPalette) -> Built:
    g = gun("foamstorm_ar", "RIFLE")
    body = g.body
    _grip(g)
    _receiver(g, -7.0)
    _bolt(g)
    g.trigger(y=1.0, z=-1.0)
    _stock_solid(body, 8.0)
    # Carry handle with a rear sight.
    body.box((0.0, 5.7, -1.6), (0.9, 0.5, 6.0), "metal")
    for z in (1.0, -4.2):
        body.box((0.0, 5.0, z), (0.9, 1.1, 0.7), "metal")
    body.box((0.0, 6.2, 0.8), (0.6, 0.5, 0.5), "trim")
    # Long vented handguard with a glow between the slats.
    _handguard(body, -7.0, -16.6, radius=1.4, material="dark")
    vents(body, -15.8, -7.6, 2.9, 8, height=1.4, x=1.3, material="metal", glow=None)
    heat = body.sub("chamber_0", (0.0, 2.9, -11.7))
    for sign in (-1, 1):
        heat.box((sign * 1.2, 2.9, -11.7), (0.15, 1.1, 8.0), "glow")
    _barrel(body, -16.6, -20.4)
    brake = body.sub("fine_brake", (0.0, 2.9, -20.6))
    for index in range(3):
        brake.box((0.0, 2.9, -19.8 - index * 0.5), (1.6, 0.25, 0.25), "dark")
    body.box((0.0, 4.6, -16.0), (0.35, 1.4, 0.5), "trim")
    magazine = _box_magazine(g, -4.6, length=5.6, curve=4.0, body="film", rounds=6, radius=0.4)
    magazine.box((0.0, -1.6, -4.6), (0.1, 4.4, 1.0), "liquid")
    g.selector((-1.15, 2.0, 1.6), [(1.12, 2.3, 1.9), (1.12, 2.3, 1.2)], "glow")
    g.anchors(muzzle=(0.0, 2.9, -21.3), grip_l=(0.0, 1.4, -11.0), eject=(-1.15, 3.2, -1.2))
    return g.built()


def serpent_assault_rifle(palette: WeaponPalette) -> Built:
    g = gun("serpent_assault_rifle", "RIFLE")
    body = g.body
    e = engraving(palette)
    _grip(g, material="scale")
    _receiver(g, -6.5, engrave=e)
    for sign in (-1, 1):
        body.box((sign * 1.12, 2.6, 0.6), (0.06, 1.6, 5.4), "scale")
    _bolt(g)
    g.trigger(y=1.0, z=-1.0, guard="trim")
    # The core in a window on the left.
    body.box((1.12, 3.1, -3.8), (0.06, 1.6, 2.0), "film")
    body.orb("orb_core_serpent", (0.6, 3.1, -3.8), 0.7)
    # A curved stock like a coiled tail.
    tail = bezier([(0.0, 3.4, RECEIVER_BACK), (0.0, 3.8, 7.0), (0.0, 0.4, 8.6), (0.0, -0.6, 11.0)], 6)
    body.sweep(tail, [1.9, 1.8, 1.7, 1.6, 1.4, 1.2], 1.6, "scale")
    body.sweep([(0.0, y - 1.0, z) for _, y, z in tail[:4]], [1.4, 1.4, 1.3], 0.8, "metal")
    _handguard(body, -6.5, -13.5, radius=1.1, material="metal")
    # Curved ribs round the handguard like a serpent's body.
    for index in range(5):
        z = -7.2 - index * 1.3
        body.ring((0.0, 2.9, z), 1.15, 0.35, 0.6, "scale", axis="z", count=10, start=-40.0, end=220.0,
                  seed=index)
    body.box((0.0, 1.55, -10.0), (0.4, 0.2, 6.0), "channel")
    # The serpent's head at the muzzle, jaws apart round the bore.
    head = body.sub("head", (0.0, 2.9, -13.5))
    head.box((0.0, 3.6, -14.8), (1.8, 1.0, 2.8), "scale")
    head.box((0.0, 4.2, -14.2), (1.3, 0.4, 1.8), "scale", seed=3)
    jaw = g.root.sub("jaw", (0.0, 2.3, -13.6))
    jaw.box((0.0, 2.0, -14.7), (1.6, 0.7, 2.4), "scale", seed=5)
    for sign in (-1, 1):
        head.box((sign * 0.95, 3.85, -14.3), (0.15, 0.35, 0.45), "eye")
        head.box((sign * 0.55, 2.75, -15.9), (0.25, 0.8, 0.25), "bone", rotation=(-20.0, 0.0, 0.0))
    _barrel(body, -13.5, -16.3, radius=0.45, tip="metal")
    _box_magazine(g, -4.0, length=5.4, curve=22.0, body="metal", rounds=0, cap="trim", segments=4)
    g.selector((-1.15, 2.0, 1.6), [(1.12, 2.3, 2.2), (1.12, 2.3, 1.6), (1.12, 2.3, 1.0)], "glow")
    g.anchors(muzzle=(0.0, 2.9, -16.8), grip_l=(0.0, 1.4, -10.0), eject=(-1.15, 3.2, -1.2))
    return g.built()


def frostline(palette: WeaponPalette) -> Built:
    g = gun("frostline", "RIFLE")
    body = g.body
    _grip(g, material="grip", frame="trim")
    _receiver(g, -7.0, material="metal")
    _bolt(g, material="trim")
    g.trigger(y=1.0, z=-1.0, guard="trim")
    _stock_solid(body, 7.5, material="metal", pad="trim", height=2.6)
    _handguard(body, -7.0, -15.0, radius=1.25, material="metal", sides=6)
    # Frost tubes along both sides.
    for index, sign in enumerate((-1, 1)):
        tube = body.sub(f"chamber_{index}", (sign * 1.55, 2.4, -6.0))
        tube.prism((sign * 1.55, 2.4, -6.0), 0.55, 9.0, "film", sides=6)
        tube.prism((sign * 1.55, 2.4, -6.0), 0.38, 8.6, "ice", sides=6, spin=30.0)
        for z in (-1.8, -6.0, -10.2):
            tube.prism((sign * 1.55, 2.4, z), 0.62, 0.45, "trim", sides=6)
    # Crystals sprouting along the top.
    for index, (z, length, tilt) in enumerate(((-8.0, 1.6, -15.0), (-10.0, 2.2, 0.0), (-12.0, 1.5, 15.0),
                                               (0.5, 1.4, -10.0))):
        body.crystal(f"crystal_top_{index}", (0.0, 4.1 if z > -7 else 3.9, z), length, 0.7, (tilt, 0.0, 0.0))
    _barrel(body, -15.0, -18.6, material="metal", tip="trim")
    body.prism((0.0, 2.9, -19.3), 0.45, 0.2, "ice")
    # A coolant drum magazine.
    magazine = g.magazine((0.0, 1.0, -4.0), (0.0, -8.0, 1.0), rounds=0)
    magazine.box((0.0, 0.6, -4.0), (1.4, 1.0, 1.8), "trim")
    magazine.prism((0.0, -1.4, -4.0), 2.0, 1.9, "metal", axis="x", sides=8)
    magazine.prism((0.0, -1.4, -4.0), 1.5, 2.0, "ice", axis="x", sides=8, spin=22.5)
    magazine.prism((0.0, -1.4, -4.0), 0.6, 2.1, "trim", axis="x", sides=8)
    g.anchors(muzzle=(0.0, 2.9, -19.5), grip_l=(0.0, 1.5, -11.0), eject=(-1.15, 3.2, -1.2))
    return g.built()


def emberstorm(palette: WeaponPalette) -> Built:
    g = gun("emberstorm", "RIFLE")
    body = g.body
    e = engraving(palette)
    _grip(g, material="dark", frame="gold")
    _receiver(g, -6.5, engrave=e)
    _bolt(g, material="gold")
    g.trigger(y=1.0, z=-1.0, guard="gold")
    # The heat chamber in the receiver, caged in gold.
    heat = body.sub("chamber_0", (0.0, 2.6, -4.0))
    heat.box((0.0, 2.6, -4.0), (2.3, 1.5, 3.2), "magma")
    for z in (-2.6, -3.5, -4.4, -5.3):
        heat.box((0.0, 2.6, z), (2.45, 1.7, 0.25), "gold")
    _stock_solid(body, 7.0, material="metal", pad="gold")
    # A finned shroud with channels down its length.
    _handguard(body, -6.5, -15.2, radius=1.35, material="metal", engrave=e)
    for index in range(7):
        body.prism((0.0, 2.9, -7.4 - index * 1.15), 1.55, 0.25, "gold")
    for angle in (90.0, 210.0, 330.0):
        rad = math.radians(angle)
        body.box((1.38 * math.cos(rad), 2.9 + 1.38 * math.sin(rad), -10.8), (0.3, 0.3, 8.4), "channel",
                 rotation=(0.0, 0.0, angle - 90.0))
    _barrel(body, -15.2, -18.4, tip="gold")
    body.prism((0.0, 2.9, -19.2), 0.55, 0.15, "glow")
    _box_magazine(g, -4.0, length=5.0, curve=10.0, body="metal", rounds=0, cap="gold")
    g.selector((-1.15, 2.0, 1.6), [(1.12, 2.3, 1.9), (1.12, 2.3, 1.2)], "glow:1")
    g.anchors(muzzle=(0.0, 2.9, -19.5), grip_l=(0.0, 1.4, -10.0), eject=(-1.15, 3.2, -1.2))
    return g.built()


def tri_bubble_rifle(palette: WeaponPalette) -> Built:
    g = gun("tri_bubble_rifle", "RIFLE")
    body = g.body
    e = engraving(palette)
    _grip(g)
    _receiver(g, -5.5, engrave=e, high=4.2)
    _bolt(g)
    g.trigger(y=1.0, z=-1.0)
    _stock_solid(body, 7.5, height=2.8)
    # Three bubble chambers in a row over the barrel, each its own colour (the current mode's one burns).
    body.box((0.0, 4.6, -9.0), (1.3, 0.6, 8.6), "metal", engrave=e)
    for index in range(3):
        z = -6.2 - index * 2.8
        chamber = body.sub(f"chamber_{index}", (0.0, 6.4, z))
        chamber.ring((0.0, 5.0, z), 0.9, 0.3, 0.5, "trim", axis="y", count=10)
        chamber.prism((0.0, 6.4, z), 0.55, 0.55, f"glow:{index}", sides=8)
        chamber.prism((0.0, 6.4, z), 0.55, 0.55, f"glow:{index}", sides=8, axis="x")
        chamber.orb(f"orb_chamber_{index}", (0.0, 6.4, z), 1.25)
        body.box((0.0, 5.1, z), (0.5, 0.6, 0.5), "trim")
    body.box((0.0, 2.9, -9.0), (2.2, 2.6, 7.0), "metal")
    # The triple barrel turning to the chosen mode.
    barrels = g.root.sub("barrel_0", (0.0, 2.9, -12.5))
    barrels.prism((0.0, 2.9, -13.0), 1.1, 1.0, "trim")
    for index in range(3):
        angle = math.radians(90.0 + index * 120.0)
        point = (0.6 * math.cos(angle), 2.9 + 0.6 * math.sin(angle), -14.8)
        barrels.prism(point, 0.4, 4.0, "metal", sides=6)
        barrels.prism((point[0], point[1], -16.85), 0.46, 0.5, "trim", sides=6)
        barrels.prism((point[0], point[1], -17.12), 0.24, 0.05, f"glow:{index}", sides=6)
    _box_magazine(g, -3.6, length=4.6, curve=8.0, body="metal", rounds=0, cap="trim")
    g.selector((-1.15, 2.0, 1.6), [(1.12, 2.4, 2.2), (1.12, 2.4, 1.5), (1.12, 2.4, 0.8)], "glow")
    g.anchors(muzzle=(0.0, 2.9, -17.4), grip_l=(0.0, 1.4, -9.0), eject=(-1.15, 3.2, -1.2))
    return g.built()


def arc_jelly_rifle(palette: WeaponPalette) -> Built:
    g = gun("arc_jelly_rifle", "RIFLE")
    body = g.body
    e = engraving(palette)
    _grip(g)
    _receiver(g, -6.5, engrave=e)
    _bolt(g)
    g.trigger(y=1.0, z=-1.0)
    _stock_solid(body, 7.0)
    # The pulsing jelly chamber in a cage over the receiver.
    jelly = body.sub("chamber_0", (0.0, 6.0, -2.4))
    jelly.prism((0.0, 6.0, -2.4), 1.5, 4.0, "liquid", sides=8)
    jelly.prism((0.0, 6.0, -2.4), 1.68, 3.6, "film", sides=8, spin=22.5)
    jelly.orb("orb_core_jelly", (0.0, 6.0, -2.4), 0.8)
    for z in (-0.4, -2.4, -4.4):
        body.ring((0.0, 6.0, z), 1.75, 0.25, 0.35, "trim", axis="z", count=12)
    for sign in (-1, 1):
        body.box((sign * 0.8, 4.7, -2.4), (0.4, 0.8, 3.6), "trim")
    _handguard(body, -6.5, -14.0, radius=1.25)
    for index in range(4):
        body.prism((0.0, 2.9, -7.4 - index * 1.8), 1.35, 0.3, "channel:1")
    _barrel(body, -14.0, -16.6, radius=0.5)
    # Arc prongs at the muzzle, swinging open as it fires.
    for index in range(3):
        angle = 90.0 + index * 120.0
        rad = math.radians(angle)
        base = (0.9 * math.cos(rad), 2.9 + 0.9 * math.sin(rad), -15.2)
        prong = g.root.sub(f"prong_{index}", base)
        tip = (1.5 * math.cos(rad), 2.9 + 1.5 * math.sin(rad), -18.0)
        spread = math.degrees(math.atan2(0.6, 2.8))
        prong.box(((base[0] + tip[0]) / 2.0, (base[1] + tip[1]) / 2.0, -16.6), (0.35, 0.35, 2.9), "metal",
                  rotation=(spread * math.sin(rad), -spread * math.cos(rad), 0.0))
        prong.box((tip[0], tip[1], tip[2]), (0.5, 0.5, 0.5), "glow")
    g.rig["prongs"] = 3
    _box_magazine(g, -4.0, length=5.0, curve=12.0, body="metal", rounds=0)
    g.anchors(muzzle=(0.0, 2.9, -17.3), grip_l=(0.0, 1.5, -10.2), eject=(-1.15, 3.2, -1.2))
    return g.built()


def hivebreaker(palette: WeaponPalette) -> Built:
    g = gun("hivebreaker", "RIFLE")
    body = g.body
    e = engraving(palette)
    _grip(g, material="flesh", frame="dark")
    _receiver(g, -6.5, engrave=e)
    for index in range(4):
        body.box((0.0, 4.45, 2.4 - index * 1.6), (2.0, 0.25, 0.7), "trim")
    _bolt(g)
    g.trigger(y=1.0, z=-1.0, guard="trim")
    _stock_solid(body, 7.0, material="flesh", pad="trim", height=2.6)
    # The honey chamber over the receiver.
    honey = body.sub("chamber_0", (0.0, 5.3, -2.4))
    honey.prism((0.0, 5.3, -2.4), 0.95, 4.2, "film", sides=6)
    honey.prism((0.0, 5.3, -2.4), 0.72, 3.9, "liquid", sides=6, spin=30.0)
    for z in (-0.2, -4.6):
        honey.prism((0.0, 5.3, z), 1.05, 0.4, "trim", sides=6)
    _handguard(body, -6.5, -13.5, radius=1.2, material="metal", sides=6)
    for index in range(5):
        body.prism((0.0, 2.9, -7.0 - index * 1.4), 1.32, 0.5, "flesh" if index % 2 else "trim", sides=6)
    # Insect wings along the handguard.
    for index, sign in enumerate((-1, 1)):
        wing = g.root.sub(f"wing_{index}", (sign * 1.3, 3.6, -7.0))
        wing.box((sign * 1.35, 4.5, -9.4), (0.08, 1.6, 5.0), "membrane", rotation=(-12.0, 0.0, sign * -18.0))
        wing.box((sign * 1.3, 4.8, -8.8), (0.1, 0.12, 4.4), "trim", rotation=(-12.0, 0.0, sign * -18.0))
    _barrel(body, -13.5, -15.8, radius=0.48, tip="trim")
    # Mandibles round the muzzle.
    for index, sign in enumerate((-1, 1)):
        mandible = g.root.sub(f"mandible_{index}", (sign * 0.7, 2.9, -15.2))
        mandible.box((sign * 0.95, 2.9, -16.3), (0.4, 0.55, 2.2), "dark", rotation=(0.0, sign * 16.0, 0.0))
        mandible.box((sign * 0.75, 2.9, -17.3), (0.35, 0.4, 0.7), "gold", rotation=(0.0, sign * -20.0, 0.0))
    # Honeycomb plates along the receiver.
    for sign in (-1, 1):
        for index, (z, y) in enumerate(((-3.4, 2.5), (-4.6, 3.2), (-4.6, 1.8), (-5.8, 2.5))):
            body.hexagon((sign * 1.12, y, z), 0.62, 0.12, "gold", facing="x", spin=30.0)
            body.hexagon((sign * 1.16, y, z), 0.44, 0.1, "liquid", facing="x", spin=30.0)
    # The striped abdomen magazine, curling back under the receiver.
    magazine = g.magazine((0.0, 1.0, -4.0), (0.0, -8.0, 1.0), rounds=0)
    magazine.box((0.0, 0.8, -4.0), (1.5, 0.6, 2.4), "gold")
    segments = bezier([(0.0, 0.4, -4.0), (0.0, -1.8, -4.6), (0.0, -3.6, -3.2), (0.0, -4.4, -1.6)], 5)
    for index, (first, second) in enumerate(zip(segments, segments[1:])):
        centre = tuple((a + b) / 2.0 for a, b in zip(first, second))
        tilt = math.degrees(math.atan2(second[2] - first[2], -(second[1] - first[1])))
        radius = 1.25 - index * 0.17
        magazine.box(centre, (radius * 1.6, math.dist(first, second) + 0.2, radius * 1.9),
                     "dark" if index % 2 else "gold", rotation=(tilt, 0.0, 0.0), seed=index)
    magazine.box((0.0, -4.5, -1.3), (0.35, 0.5, 0.6), "dark", rotation=(-60.0, 0.0, 0.0))
    g.selector((-1.15, 2.0, 1.6), [(1.12, 2.3, 1.9), (1.12, 2.3, 1.2)], "glow")
    g.anchors(muzzle=(0.0, 2.9, -16.6), grip_l=(0.0, 1.6, -10.0), eject=(-1.15, 3.2, -1.2))
    return g.built()


def draconic_assault(palette: WeaponPalette) -> Built:
    g = gun("draconic_assault", "RIFLE")
    body = g.body
    e = engraving(palette)
    _grip(g, material="scale", frame="dark")
    _receiver(g, -6.8, engrave=e, high=4.6)
    for sign in (-1, 1):
        body.box((sign * 1.13, 2.4, 0.8), (0.06, 1.6, 5.0), "scale")
    _bolt(g, material="trim")
    g.trigger(y=1.0, z=-1.0, guard="trim")
    core = body.sub("core", (0.0, 3.0, -4.6))
    core.prism((0.0, 3.0, -4.6), 1.0, 2.0, "channel", sides=8)
    body.orb("orb_core_dragon", (0.0, 3.0, -4.6), 1.15)
    for z in (-3.4, -5.8):
        body.prism((0.0, 3.0, z), 1.25, 0.4, "trim", sides=8)
    _stock_solid(body, 7.5, material="metal", pad="scale")
    for index in range(4):
        body.box((0.0, 4.0 - index * 0.15, 5.0 + index * 1.4), (0.5, 0.8, 0.8), "trim",
                 rotation=(35.0, 0.0, 0.0))
    # A claw-shaped handguard: three curved talons gripping the barrel.
    _handguard(body, -6.8, -13.8, radius=1.05, material="metal")
    for index, angle in enumerate((60.0, 180.0, 300.0)):
        rad = math.radians(angle)
        talon = [(0.0, 2.9 + 1.5 * math.sin(rad), -7.2), (0.0, 2.9 + 2.0 * math.sin(rad), -10.0),
                 (0.0, 2.9 + 1.2 * math.sin(rad), -13.4)]
        talon = [(1.5 * math.cos(rad) * (1.0 if i < 2 else 0.8), y, z) for i, (_, y, z) in enumerate(talon)]
        for first, second in zip(talon, talon[1:]):
            mid = tuple((a + b) / 2.0 for a, b in zip(first, second))
            length = math.dist(first, second)
            body.box(mid, (0.6, 0.6, length + 0.3), "scale", rotation=(0.0, 0.0, angle))
    _barrel(body, -13.8, -16.8, radius=0.55, tip="trim")
    for index in range(4):
        angle = math.radians(45.0 + index * 90.0)
        body.box((0.85 * math.cos(angle), 2.9 + 0.85 * math.sin(angle), -17.4), (0.3, 0.3, 1.2), "trim",
                 rotation=(0.0, 0.0, 45.0 + index * 90.0))
    _box_magazine(g, -2.6, length=5.0, curve=14.0, body="metal", rounds=0, cap="trim")
    g.selector((-1.15, 2.0, 1.6), [(1.12, 2.3, 2.2), (1.12, 2.3, 1.6), (1.12, 2.3, 1.0)], "glow")
    for index in range(4):
        lamp = body.sub(f"charge_{index}", (1.15, 4.0, 1.8 - index * 0.8))
        lamp.box((1.15, 4.0, 1.8 - index * 0.8), (0.08, 0.4, 0.55), "glow")
    g.anchors(muzzle=(0.0, 2.9, -17.8), grip_l=(0.0, 1.3, -10.2), eject=(-1.15, 3.2, -1.2))
    return g.built()


def chaotic_bubble_rifle(palette: WeaponPalette) -> Built:
    g = gun("chaotic_bubble_rifle", "RIFLE")
    body = g.body
    e = engraving(palette)
    _grip(g, material="dark", frame="trim")
    _receiver(g, -7.0, engrave=e, high=4.8)
    _bolt(g)
    g.trigger(y=1.0, z=-1.0, guard="trim")
    _stock_solid(body, 7.5, material="metal", pad="trim", height=3.2)
    # Rainbow channels in three colours along the receiver and the stock.
    for index, y in enumerate((2.0, 2.8, 3.6)):
        for sign in (-1, 1):
            body.box((sign * 1.14, y, -1.6), (0.08, 0.22, 10.0), f"channel:{index}")
    # The heart: a core in a cage of curved ribs.
    heart = body.sub("core", (0.0, 6.2, -3.0))
    heart.prism((0.0, 6.2, -3.0), 0.8, 1.6, "glow", sides=8)
    heart.prism((0.0, 6.2, -3.0), 0.8, 1.6, "glow:1", sides=8, axis="x")
    body.orb("orb_core_chaos", (0.0, 6.2, -3.0), 1.45)
    body.ring((0.0, 6.2, -3.0), 1.6, 0.22, 0.3, "trim", axis="y", count=12)
    for angle in (60.0, 120.0):
        body.ring((0.0, 6.2, -3.0), 1.6 + angle / 600.0, 0.22, 0.3, "trim", axis="z", count=12, start=angle,
                  end=angle + 180.0)
    body.box((0.0, 4.95, -3.0), (1.0, 0.5, 1.6), "trim")
    _handguard(body, -7.0, -15.0, radius=1.3, material="metal", engrave=e)
    for index in range(3):
        body.prism((0.0, 2.9, -8.4 - index * 2.4), 1.42, 0.35, f"channel:{index}")
    _barrel(body, -15.0, -18.6, radius=0.55)
    body.orb("orb_muzzle", (0.0, 2.9, -19.6), 0.7)
    # Broken plates floating along it.
    for index, (x, y, z, spin) in enumerate(((0.0, 5.0, -10.0, 20.0), (1.9, 3.6, -12.4, 40.0),
                                             (-1.9, 3.2, -9.2, -30.0), (0.0, 6.0, 5.6, 10.0),
                                             (1.8, 1.0, -13.8, 60.0))):
        shard = body.sub(f"float_{index}", (x, y, z))
        shard.box((x, y, z), (0.25, 1.1, 1.4), "metal", rotation=(spin, 0.0, 15.0))
        shard.box((x, y, z), (0.3, 0.3, 0.9), f"channel:{index % 3}", rotation=(spin, 0.0, 15.0))
    _box_magazine(g, -4.4, length=5.0, curve=12.0, body="film", rounds=4, radius=0.42, cap="trim")
    g.selector((-1.15, 2.0, 1.6), [(1.12, 2.3, 1.9), (1.12, 2.3, 1.2)], "glow")
    g.anchors(muzzle=(0.0, 2.9, -19.0), grip_l=(0.0, 1.4, -11.0), eject=(-1.15, 3.2, -1.2))
    return g.built()


BUILDERS = {
    "bubble_carbine": bubble_carbine,
    "foamstorm_ar": foamstorm_ar,
    "serpent_assault_rifle": serpent_assault_rifle,
    "frostline": frostline,
    "emberstorm": emberstorm,
    "tri_bubble_rifle": tri_bubble_rifle,
    "arc_jelly_rifle": arc_jelly_rifle,
    "hivebreaker": hivebreaker,
    "draconic_assault": draconic_assault,
    "chaotic_bubble_rifle": chaotic_bubble_rifle,
}
