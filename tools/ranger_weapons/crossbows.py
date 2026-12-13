"""The ten crossbows (``docs/ranger/DESIGN.md`` section 2 and ``docs/ranger/LOOK.md`` section 3). Every crossbow
has a pistol grip at the origin, a stock behind it, a rail ahead with the bolt (``arrow``) in its groove, a prod
of two arms (``limb_l``, ``limb_r``) across the front and a string held back by the ``latch``; most have a
``crank`` to span it, a ``feeder`` that lays the next bolt in and a ``cover`` over the groove:

* **Foam Repeater**: short, a wooden stock, a see-through magazine of foam bolts on top worked by a lever;
* **Twinshot Crossbow**: two prods and rails stacked, a green lamp for each;
* **Hydra Crossbow**: three rails fanned out, each ending in a hydra's head, three bolts at once;
* **Bubble Harpoon**: a thick barrel-like body, a harpoon with a great bubble head, a reel of blue rope;
* **Frostbite Launcher**: silver, ice gears on its crank, blue channels, crystals at the prod's tips;
* **Explosive Foam Crossbow**: a thick short rail, a barrel of seething foam on top, orange lamps;
* **Chain Reaper**: angular dark silver, the prod's tips curved like scythes, chains of glowing links hanging
  from the arms;
* **Phantom Bolt**: a skeletal frame half see-through, its glowing feed core visible inside;
* **Bubble Beast Launcher**: a living belly-chamber with blinking eyes and feelers;
* **Draconic Cataclysm**: massive: a dragon's skull at the front, wing-like prod arms with membranes, three
  burning chambers and a core.
"""

from __future__ import annotations

import math

from .kit import Built, Crossbow, CrossbowBank, Grip, crossbow, crossbow_bolt, crossbow_strings, engraving, \
    pistol_grip, trigger_assembly
from .palette import WeaponPalette
from .parts import Part, anchor, bezier


def _grip(frame: Crossbow, panel: str = "grip", strap: str = "metal") -> None:
    hold = Grip((0.0, -0.3, 0.6), 14.0)
    pistol_grip(frame.body, hold, top=1.3, bottom=-3.4, width=1.9, depth=2.4, panel=panel, frame=strap)
    frame.body.box(hold.point((0.0, -3.65, 0.1)), (2.0, 0.4, 2.5), strap, rotation=(14.0, 0.0, 0.0))


def _stock(part: Part, *, back: float = 9.0, material: str = "wood", pad: str = "metal", y: float = 2.2) -> None:
    part.sweep([(0.0, y + 0.6, 0.8), (0.0, y + 0.2, back * 0.5), (0.0, y - 0.6, back - 0.3)], [1.9, 1.8], 2.4,
               material)
    part.box((0.0, y - 0.6, back), (2.1, 3.0, 0.7), pad)


def _rail(part: Part, front: float, *, y: float = 2.4, width: float = 2.0, height: float = 1.6,
          material: str = "metal", engrave: int = 0) -> None:
    """The rail from the grip to the prod, with its groove (a darker strip) on top."""
    part.box((0.0, y, (front + 1.0) / 2.0), (width, height, 1.0 - front), material, engrave=engrave)
    part.box((0.0, y + height / 2.0 + 0.05, (front + 1.0) / 2.0), (0.5, 0.1, 0.8 - front), "dark")


def _prod(bank: CrossbowBank, material: str, *, prod_z: float, sweep: float, bulge: float = 1.6,
          thickness: float = 0.9, depth: float = 0.8, tip: str | None = "trim", engrave: int = 0) -> None:
    """Both arms of a bank's prod: a curve from the rail out to the tip, bowed forwards."""
    dx, y = bank.nock[0], bank.nock[1]
    span = bank.span
    for part, sign in ((bank.limb_l, 1.0), (bank.limb_r, -1.0)):
        points = bezier([(dx + sign * 0.6, y, prod_z), (dx + sign * span * 0.45, y, prod_z - bulge),
                         (dx + sign * span * 0.85, y, prod_z - bulge * 0.4), (dx + sign * span, y, prod_z + sweep)],
                        5)
        depths = [depth * (1.0 - 0.08 * index) for index in range(5)]
        part.sweep(points, depths, thickness, material, engrave=engrave, overlap=0.25)
        if tip is not None:
            part.box((dx + sign * span, y, prod_z + sweep), (0.8, thickness + 0.4, 0.8), tip,
                     rotation=(0.0, 45.0, 0.0))


def _front(frame: Crossbow, z: float, y: float = 2.6, material: str = "metal", size: float = 2.4) -> None:
    """The block the prod is fixed to."""
    frame.body.box((0.0, y, z), (size, size * 0.8, 1.6), material)


def _latch(frame: Crossbow, z: float, y: float = 3.2) -> None:
    latch = frame.root.sub("latch", (0.0, y, z + 0.4))
    latch.box((0.0, y + 0.1, z + 0.5), (1.2, 0.6, 0.6), "trim")


def _finish(frame: Crossbow, *, muzzle_z: float, muzzle_y: float, grip_l: tuple[float, float, float]) -> Built:
    anchor(frame.model, "muzzle", "body", (0.0, muzzle_y, muzzle_z))
    anchor(frame.model, "grip_l", "body", grip_l)
    frame.rig["arrow_rest"] = muzzle_z
    return frame.built()


def foam_repeater(palette: WeaponPalette) -> Built:
    frame = crossbow("foam_repeater", prod_z=-9.0, half_span=7.0, sweep=2.2, latch_z=-1.0, prod_y=3.3)
    bank = frame.banks[0]
    _grip(frame)
    _stock(frame.body, back=8.0)
    _rail(frame.body, -10.0)
    _front(frame, -9.2)
    _prod(bank, "wood", prod_z=-9.0, sweep=2.2, tip="trim")
    crossbow_strings(frame)
    crossbow_bolt(bank, 8.4, head="foam", shaft="wood", fletch="foam", thickness=0.45)
    trigger_assembly(frame.body, y=1.2, z=-0.6)
    _latch(frame, -1.0)
    # The magazine of foam bolts on top, and the lever that works it.
    magazine = frame.root.sub("magazine", (0.0, 5.4, -4.0))
    magazine.prism((0.0, 5.4, -4.5), 1.25, 7.0, "film", sides=8)
    for z in (-1.1, -7.9):
        magazine.prism((0.0, 5.4, z), 1.38, 0.5, "metal", sides=8)
    for index in range(3):
        bolt = magazine.sub(f"mag_round_{index}", (0.0, 5.0 + index * 0.6, -4.5))
        bolt.box((0.35 * (index - 1), 5.0 + index * 0.45, -4.5), (0.4, 0.4, 5.6), "foam")
    frame.rig["mag_drop"] = (0.0, 5.0, 1.5)
    frame.rig["rounds"] = 0
    frame.rig["repeater"] = True
    feeder = frame.root.sub("feeder", (0.0, 4.0, -4.5))
    feeder.box((0.0, 4.0, -4.5), (1.4, 0.3, 5.0), "metal")
    crank = frame.root.sub("crank", (0.0, 4.6, 0.6))
    crank.box((0.0, 5.8, 0.2), (0.45, 2.6, 0.45), "metal", rotation=(-15.0, 0.0, 0.0))
    crank.box((0.0, 7.1, -0.1), (1.4, 0.5, 0.5), "wood")
    return _finish(frame, muzzle_z=-10.2, muzzle_y=3.8, grip_l=(0.0, 1.4, -6.0))


def twinshot_crossbow(palette: WeaponPalette) -> Built:
    frame = crossbow("twinshot_crossbow", prod_z=-10.0, half_span=7.5, sweep=2.3, latch_z=-0.8, prod_y=4.6,
                     banks=[(0.0, 0.0), (-2.4, 0.0)])
    _grip(frame)
    _stock(frame.body, back=8.5)
    for index, bank in enumerate(frame.banks):
        y = bank.nock[1] - 0.9
        _rail(frame.body, -10.8, y=y, height=1.2)
        _prod(bank, "metal", prod_z=-10.0, sweep=2.3, tip="trim", bulge=1.4)
        crossbow_bolt(bank, 9.6, head="metal", shaft="wood", fletch="trim", thickness=0.42)
        lamp = frame.body.sub(f"charge_{index}", (1.05, y, -3.0))
        lamp.box((1.05, y, -3.0), (0.12, 0.6, 1.2), "glow")
    frame.body.box((0.0, 3.4, -10.2), (2.2, 3.8, 1.4), "metal")
    frame.body.box((0.0, 3.4, -10.95), (1.6, 3.2, 0.2), "trim")
    crossbow_strings(frame)
    trigger_assembly(frame.body, y=1.2, z=-0.6)
    _latch(frame, -0.8, y=4.4)
    crank = frame.root.sub("crank", (-1.2, 3.0, 2.0))
    crank.box((-1.2, 3.0, 2.0), (0.4, 0.8, 0.8), "trim")
    crank.box((-1.5, 3.8, 2.0), (0.3, 1.8, 0.3), "metal")
    crank.box((-1.9, 4.6, 2.0), (0.8, 0.4, 0.4), "wood")
    selector = frame.root.sub("selector", (-1.05, 1.6, 0.8))
    selector.box((-1.15, 1.6, 0.6), (0.3, 0.45, 1.0), "trim")
    return _finish(frame, muzzle_z=-11.2, muzzle_y=4.1, grip_l=(0.0, 0.8, -6.5))


def hydra_crossbow(palette: WeaponPalette) -> Built:
    frame = crossbow("hydra_crossbow", prod_z=-10.0, half_span=8.0, sweep=2.6, latch_z=-1.0, prod_y=3.3)
    bank = frame.banks[0]
    e = engraving(palette)
    _grip(frame, panel="scale")
    _stock(frame.body, back=8.5, material="metal", pad="trim")
    _rail(frame.body, -10.8, engrave=e)
    _front(frame, -10.2, material="metal")
    _prod(bank, "scale", prod_z=-10.0, sweep=2.6, tip="trim")
    crossbow_strings(frame)
    # Three bolts fanned in the groove.
    x, y, z = bank.nock
    for index, yaw in enumerate((-9.0, 0.0, 9.0)):
        rad = math.radians(yaw)
        tip = (x - math.sin(rad) * 10.0, y + 0.4, z - math.cos(rad) * 10.0)
        bank.arrow.rod((x, y + 0.4, z), tip, 0.42, 0.42, "metal", seed=index)
        bank.arrow.box(tip, (0.8, 0.8, 1.1), "trim", rotation=(0.0, yaw, 45.0))
    # Three rails fanned out, each with a hydra's head.
    for index, yaw in enumerate((-16.0, 0.0, 16.0)):
        rad = math.radians(yaw)
        start = (0.0, 2.4, -6.0)
        end = (-math.sin(rad) * 7.0, 2.4, -6.0 - math.cos(rad) * 7.0)
        if yaw:
            frame.body.rod(start, end, 1.0, 1.0, "metal")
        head = frame.body.sub(f"head_{index}", end)
        head.box((end[0], end[1] + 0.3, end[2] - 0.6), (1.3, 1.2, 1.6), "scale")
        head.box((end[0], end[1] - 0.3, end[2] - 1.0), (1.0, 0.4, 1.3), "scale", seed=2)
        eye = head.sub(f"eye_{index}", (end[0], end[1] + 0.7, end[2] - 0.8))
        for sign in (-1, 1):
            eye.box((end[0] + sign * 0.62, end[1] + 0.6, end[2] - 0.9), (0.1, 0.3, 0.35), "eye")
        jaw = frame.root.sub(f"jaw_{index}", (end[0], end[1] - 0.1, end[2]))
        jaw.box((end[0], end[1] - 0.25, end[2] - 1.2), (0.9, 0.3, 1.4), "scale")
        jaw.box((end[0], end[1] - 0.05, end[2] - 1.7), (0.6, 0.3, 0.2), "bone")
    trigger_assembly(frame.body, y=1.2, z=-0.6)
    _latch(frame, -1.0)
    crank = frame.root.sub("crank", (-1.2, 2.4, 3.0))
    crank.hexagon((-1.2, 2.4, 3.0), 0.8, 0.3, "trim", facing="x")
    crank.box((-1.5, 3.3, 3.0), (0.3, 1.8, 0.3), "metal")
    selector = frame.root.sub("selector", (-1.05, 1.6, 0.8))
    selector.box((-1.15, 1.6, 0.6), (0.3, 0.45, 1.0), "trim")
    return _finish(frame, muzzle_z=-13.6, muzzle_y=3.0, grip_l=(0.0, 1.4, -6.0))


def bubble_harpoon(palette: WeaponPalette) -> Built:
    frame = crossbow("bubble_harpoon", prod_z=-9.0, half_span=8.0, sweep=2.5, latch_z=0.2, prod_y=4.0)
    bank = frame.banks[0]
    e = engraving(palette)
    _grip(frame)
    _stock(frame.body, back=9.0, material="metal", pad="trim", y=2.6)
    # The thick barrel-like body round the groove.
    frame.body.prism((0.0, 3.4, -4.5), 1.8, 10.0, "metal", engrave=e)
    for z in (-0.4, -4.5, -8.6):
        frame.body.prism((0.0, 3.4, z), 1.95, 0.5, "trim")
    frame.body.box((0.0, 5.2, -4.5), (0.6, 0.2, 9.0), "dark")
    _prod(bank, "metal", prod_z=-9.0, sweep=2.5, thickness=1.2, depth=1.1, tip="trim", bulge=1.8)
    crossbow_strings(frame, thickness=0.36)
    # The harpoon: a long shaft and a great bubble head with barbs.
    x, y, z = bank.nock
    bank.arrow.span((x, y, z), (x, y, z - 13.0), 0.5, 0.5, "metal")
    bank.arrow.orb("orb_harpoon", (x, y, z - 14.2), 1.4)
    for angle in (45.0, 135.0, 225.0, 315.0):
        rad = math.radians(angle)
        bank.arrow.box((x + 0.9 * math.cos(rad), y + 0.9 * math.sin(rad), z - 12.6), (0.3, 0.3, 1.6), "trim",
                       rotation=(0.0, 0.0, angle))
    # The reel of energy rope on the left.
    crank = frame.root.sub("crank", (1.9, 3.4, -2.0))
    crank.prism((1.9, 3.4, -2.0), 1.4, 1.0, "metal", axis="x")
    crank.ring((2.0, 3.4, -2.0), 0.9, 0.35, 0.7, "channel", axis="x", count=12)
    crank.box((2.6, 4.6, -2.0), (0.3, 1.6, 0.3), "trim")
    frame.body.span((1.2, 3.4, -2.0), (1.2, 3.4, -10.0), 0.2, 0.2, "channel")
    trigger_assembly(frame.body, y=1.2, z=-0.4)
    _latch(frame, 0.2, y=4.4)
    cover = frame.root.sub("cover", (0.0, 5.3, 0.6))
    cover.box((0.0, 5.4, -1.4), (1.6, 0.3, 4.0), "metal")
    return _finish(frame, muzzle_z=-15.0, muzzle_y=4.0, grip_l=(0.0, 1.6, -6.0))


def frostbite_launcher(palette: WeaponPalette) -> Built:
    frame = crossbow("frostbite_launcher", prod_z=-10.0, half_span=8.0, sweep=2.4, latch_z=-1.0, prod_y=3.3)
    bank = frame.banks[0]
    e = engraving(palette)
    _grip(frame, strap="trim")
    _stock(frame.body, back=8.5, material="metal", pad="trim")
    _rail(frame.body, -10.8, engrave=e)
    for sign in (-1, 1):
        frame.body.box((sign * 1.02, 2.4, -5.0), (0.08, 0.35, 9.0), "channel")
    _front(frame, -10.2, material="trim")
    _prod(bank, "metal", prod_z=-10.0, sweep=2.4, tip=None)
    for part, sign in ((bank.limb_l, 1), (bank.limb_r, -1)):
        part.crystal(f"crystal_tip_{'l' if sign > 0 else 'r'}", (sign * 8.0, 3.3, -7.6), 1.8, 0.8,
                     (0.0, 0.0, -sign * 70.0), material="ice")
    crossbow_strings(frame)
    crossbow_bolt(bank, 9.6, head="ice", shaft="metal", fletch="trim")
    trigger_assembly(frame.body, y=1.2, z=-0.6, guard="trim")
    _latch(frame, -1.0)
    # Ice gears on the crank.
    crank = frame.root.sub("crank", (-1.4, 2.4, 2.4))
    crank.hexagon((-1.4, 2.4, 2.4), 1.2, 0.4, "ice", facing="x")
    crank.hexagon((-1.4, 2.4, 2.4), 1.2, 0.35, "ice", facing="x", spin=30.0)
    crank.box((-1.7, 3.6, 2.4), (0.3, 2.0, 0.3), "trim")
    frame.body.hexagon((-1.2, 3.5, 0.8), 0.7, 0.3, "ice", facing="x")
    cover = frame.root.sub("cover", (0.0, 3.4, 0.6))
    cover.box((0.0, 3.45, -2.0), (1.4, 0.2, 4.6), "trim")
    return _finish(frame, muzzle_z=-11.2, muzzle_y=3.6, grip_l=(0.0, 1.4, -6.5))


def explosive_foam_crossbow(palette: WeaponPalette) -> Built:
    frame = crossbow("explosive_foam_crossbow", prod_z=-8.5, half_span=7.2, sweep=2.2, latch_z=-0.6, prod_y=3.6)
    bank = frame.banks[0]
    e = engraving(palette)
    _grip(frame)
    _stock(frame.body, back=8.0, material="metal", pad="trim")
    _rail(frame.body, -9.4, width=2.8, height=2.4, engrave=e)
    _front(frame, -8.8, size=3.0)
    _prod(bank, "metal", prod_z=-8.5, sweep=2.2, thickness=1.2, depth=1.0)
    crossbow_strings(frame)
    x, y, z = bank.nock
    bank.arrow.span((x, y + 0.3, z), (x, y + 0.3, z - 8.0), 0.5, 0.5, "metal")
    bank.arrow.orb("orb_bomb", (x, y + 0.3, z - 9.0), 0.9)
    bank.arrow.box((x, y + 0.3, z - 9.0), (0.5, 0.5, 0.5), "glow")
    # The barrel of seething foam on top, banded, with its lamps.
    tank = frame.body.sub("chamber_0", (0.0, 6.0, -3.8))
    tank.prism((0.0, 6.0, -3.8), 1.6, 5.2, "film", sides=8)
    tank.prism((0.0, 6.0, -3.8), 1.4, 5.0, "liquid", sides=8, spin=22.5)
    tank.prism((0.0, 6.4, -3.8), 0.9, 4.0, "foam", sides=8)
    for zz in (-1.4, -3.8, -6.2):
        tank.prism((0.0, 6.0, zz), 1.72, 0.4, "trim", sides=8)
    frame.body.box((0.0, 4.4, -3.8), (1.0, 0.8, 3.0), "metal")
    for index in range(3):
        lamp = frame.body.sub(f"mode_light_{index}", (1.42, 2.4, -2.0 - index * 1.4))
        lamp.box((1.42, 2.4, -2.0 - index * 1.4), (0.1, 0.6, 0.8), "glow")
    trigger_assembly(frame.body, y=1.0, z=-0.4)
    _latch(frame, -0.6, y=3.9)
    crank = frame.root.sub("crank", (-1.6, 2.4, 2.0))
    crank.prism((-1.6, 2.4, 2.0), 0.6, 0.5, "trim", axis="x")
    crank.box((-1.9, 3.4, 2.0), (0.3, 2.0, 0.3), "metal")
    selector = frame.root.sub("selector", (-1.45, 1.8, 0.6))
    selector.box((-1.55, 1.8, 0.4), (0.3, 0.45, 1.0), "trim")
    return _finish(frame, muzzle_z=-10.0, muzzle_y=3.9, grip_l=(0.0, 1.0, -6.0))


def chain_reaper(palette: WeaponPalette) -> Built:
    frame = crossbow("chain_reaper", prod_z=-10.0, half_span=8.5, sweep=3.0, latch_z=-1.0, prod_y=3.3)
    bank = frame.banks[0]
    e = engraving(palette)
    _grip(frame, panel="dark", strap="dark_silver")
    _stock(frame.body, back=8.5, material="dark_silver", pad="dark")
    _rail(frame.body, -10.8, material="dark_silver", engrave=e)
    frame.body.box((0.0, 2.4, -5.0), (2.05, 0.4, 8.0), "rune")
    _front(frame, -10.2, material="dark")
    _prod(bank, "dark_silver", prod_z=-10.0, sweep=3.0, tip=None, bulge=2.0)
    for part, sign in ((bank.limb_l, 1), (bank.limb_r, -1)):
        # A scythe blade curving back from each tip.
        blade = bezier([(sign * 8.5, 3.3, -7.0), (sign * 9.8, 3.3, -5.2), (sign * 9.0, 3.3, -3.2)], 3)
        part.sweep(blade, [0.5, 0.4, 0.3], 0.25, "dark_silver")
        part.sweep([(sign * 8.3, 3.3, -6.8), (sign * 9.4, 3.3, -5.2), (sign * 8.7, 3.3, -3.6)], [0.15, 0.15],
                   0.3, "channel")
        # A chain of glowing links hanging from the arm.
        side = "l" if sign > 0 else "r"
        root = part.sub(f"chain_{side}", (sign * 4.5, 3.0, -11.0))
        parent = root
        y = 3.0
        for link in range(4):
            name = f"chain_{side}_{link}"
            node = parent.sub(name, (sign * 4.5, y, -11.0))
            node.box((sign * 4.5, y - 0.45, -11.0), (0.15 if link % 2 else 0.55, 0.9, 0.55 if link % 2 else 0.15),
                     "dark_silver")
            node.box((sign * 4.5, y - 0.45, -11.0), (0.1, 0.5, 0.1), "channel")
            parent = node
            y -= 0.8
    crossbow_strings(frame, glow="beam")
    crossbow_bolt(bank, 9.8, head="dark_silver", shaft="dark", fletch="channel")
    trigger_assembly(frame.body, y=1.2, z=-0.6, guard="dark_silver")
    _latch(frame, -1.0)
    crank = frame.root.sub("crank", (-1.3, 2.4, 2.6))
    crank.prism((-1.3, 2.4, 2.6), 0.7, 0.5, "dark", axis="x")
    crank.box((-1.6, 3.5, 2.6), (0.3, 2.0, 0.3), "dark_silver")
    return _finish(frame, muzzle_z=-11.2, muzzle_y=3.6, grip_l=(0.0, 1.4, -6.5))


def phantom_bolt(palette: WeaponPalette) -> Built:
    frame = crossbow("phantom_bolt", prod_z=-9.5, half_span=7.8, sweep=2.4, latch_z=-1.0, prod_y=3.3)
    bank = frame.banks[0]
    _grip(frame, panel="ghost", strap="metal")
    # A skeletal frame: thin struts round see-through panels.
    for y in (1.6, 3.0):
        frame.body.span((0.0, y, 1.0), (0.0, y, -10.0), 0.5, 0.35, "metal")
    frame.body.box((0.0, 2.3, -4.5), (1.2, 1.2, 10.4), "ghost")
    frame.body.sweep([(0.0, 3.0, 0.8), (0.0, 2.8, 4.6), (0.0, 1.6, 8.0)], 0.5, 0.4, "metal")
    frame.body.sweep([(0.0, 1.6, 0.8), (0.0, 1.0, 4.4), (0.0, 0.6, 8.0)], 0.5, 0.4, "metal")
    frame.body.box((0.0, 1.6, 4.4), (0.9, 2.4, 6.6), "ghost")
    frame.body.box((0.0, 1.0, 8.2), (1.6, 2.6, 0.5), "trim")
    # The glowing feed core, seen through the frame.
    feeder = frame.root.sub("feeder", (0.0, 2.3, -3.0))
    feeder.prism((0.0, 2.3, -3.0), 0.4, 5.0, "glow", sides=6)
    feeder.orb("orb_core_feed", (0.0, 2.3, -5.8), 0.7)
    _front(frame, -9.7, material="metal", size=1.8)
    _prod(bank, "ghost", prod_z=-9.5, sweep=2.4, tip="trim", thickness=0.8)
    for part in (bank.limb_l, bank.limb_r):
        sign = 1 if part is bank.limb_l else -1
        part.sweep([(sign * 0.8, 3.3, -9.6), (sign * 4.0, 3.3, -10.6), (sign * 7.6, 3.3, -7.3)], [0.18, 0.18],
                   0.25, "beam")
    crossbow_strings(frame, glow="beam")
    crossbow_bolt(bank, 9.4, head="crystal", shaft="ghost", fletch="glow")
    trigger_assembly(frame.body, y=1.2, z=-0.6, guard="metal")
    _latch(frame, -1.0)
    return _finish(frame, muzzle_z=-10.6, muzzle_y=3.6, grip_l=(0.0, 1.0, -6.5))


def bubble_beast_launcher(palette: WeaponPalette) -> Built:
    frame = crossbow("bubble_beast_launcher", prod_z=-10.0, half_span=7.6, sweep=2.6, latch_z=-1.0, prod_y=3.6)
    bank = frame.banks[0]
    _grip(frame, panel="flesh", strap="metal")
    _stock(frame.body, back=8.0, material="flesh", pad="metal")
    _rail(frame.body, -10.6, material="metal")
    # The living belly-chamber under the rail, with eyes and feelers.
    belly = frame.body.sub("chamber_0", (0.0, 0.8, -5.5))
    belly.prism((0.0, 0.8, -5.5), 1.7, 5.6, "liquid", sides=8)
    belly.prism((0.0, 0.8, -5.5), 1.85, 5.0, "film", sides=8, spin=22.5)
    for zz in (-3.0, -5.5, -8.0):
        belly.prism((0.0, 0.8, zz), 1.9, 0.5, "flesh", sides=8)
    belly.orb("orb_core_beast", (0.0, 0.7, -5.5), 1.0)
    for index, (x, y, z) in enumerate(((1.4, 1.9, -4.0), (-1.4, 1.9, -5.4), (1.2, 0.2, -7.2))):
        eye = frame.body.sub(f"eye_{index}", (x, y, z))
        eye.box((x, y, z), (0.6, 0.6, 0.6), "eye")
        frame.body.box((x, y + 0.42, z), (0.75, 0.25, 0.75), "flesh", seed=index)
    for index, sign in enumerate((1, -1)):
        root = frame.body.sub(f"tentacle_{index}", (sign * 1.6, 0.4, -3.0))
        parent = root
        x = sign * 1.6
        for segment in range(3):
            name = f"tentacle_{index}_{segment}"
            node = parent.sub(name, (x, 0.4 - segment * 0.1, -3.0 + segment * 0.9))
            node.box((x + sign * 0.3, 0.3 - segment * 0.1, -2.6 + segment * 0.9), (0.45 - segment * 0.1, 0.45 -
                                                                                     segment * 0.1, 1.1), "flesh")
            parent = node
            x += sign * 0.5
    _front(frame, -10.2, material="metal")
    _prod(bank, "flesh", prod_z=-10.0, sweep=2.6, tip="tooth", thickness=1.0)
    crossbow_strings(frame)
    # The bolt is a small bubble creature riding the groove.
    x, y, z = bank.nock
    bank.arrow.span((x, y + 0.3, z), (x, y + 0.3, z - 6.0), 0.4, 0.4, "metal")
    bank.arrow.orb("orb_beast_bolt", (x, y + 0.8, z - 7.6), 1.1)
    for sign in (-1, 1):
        bank.arrow.box((x + sign * 0.45, y + 1.2, z - 8.4), (0.3, 0.3, 0.2), "eye")
    trigger_assembly(frame.body, y=1.2, z=-0.6, guard="metal")
    _latch(frame, -1.0, y=3.5)
    return _finish(frame, muzzle_z=-10.8, muzzle_y=4.0, grip_l=(0.0, 1.8, -9.5))


def draconic_cataclysm(palette: WeaponPalette) -> Built:
    frame = crossbow("draconic_cataclysm", prod_z=-11.0, half_span=10.0, sweep=3.4, latch_z=-0.6, prod_y=3.8)
    bank = frame.banks[0]
    e = engraving(palette)
    _grip(frame, panel="scale", strap="gold")
    _stock(frame.body, back=10.0, material="metal", pad="gold", y=2.6)
    frame.body.box((0.0, 2.2, 6.0), (0.08, 1.6, 4.0), "filigree")
    _rail(frame.body, -12.0, width=2.6, height=2.0, engrave=e)
    # Three burning chambers along the rail and a core.
    for index in range(3):
        z = -2.0 - index * 2.6
        chamber = frame.body.sub(f"chamber_{index}", (0.0, 1.0, z))
        chamber.prism((0.0, 1.0, z), 0.9, 1.9, "magma", axis="x", sides=8)
        chamber.prism((0.0, 1.0, z), 1.0, 1.6, "gold", axis="x", sides=8, spin=22.5)
    frame.body.orb("orb_core_cataclysm", (0.0, 5.8, -3.0), 1.2)
    frame.body.ring((0.0, 5.8, -3.0), 1.35, 0.25, 0.4, "gold", axis="z", count=12)
    frame.body.box((0.0, 4.4, -3.0), (0.8, 1.0, 0.8), "gold")
    # The dragon's skull at the front, its jaw hinged under it.
    skull = frame.body.sub("skull", (0.0, 3.4, -12.0))
    skull.box((0.0, 3.8, -12.6), (3.2, 2.4, 2.6), "scale")
    skull.box((0.0, 4.8, -12.0), (2.4, 0.7, 2.0), "scale", seed=3)
    skull.box((0.0, 3.6, -14.6), (2.2, 1.5, 1.8), "scale", seed=5)
    for sign in (-1, 1):
        skull.box((sign * 1.62, 4.2, -13.0), (0.1, 0.5, 0.8), "eye")
        skull.sweep([(sign * 1.1, 5.0, -11.6), (sign * 1.8, 6.4, -10.2), (sign * 2.0, 7.0, -8.6)], [0.7, 0.5],
                    0.7, "gold")
        for index in range(3):
            skull.box((sign * 0.8, 2.7, -14.0 - index * 0.5), (0.25, 0.6, 0.25), "bone")
    jaw = frame.root.sub("jaw", (0.0, 2.8, -12.0))
    jaw.box((0.0, 2.3, -13.6), (2.0, 0.8, 3.2), "scale")
    jaw.box((0.0, 2.6, -14.4), (1.4, 0.4, 1.4), "magma")
    # Wing-like prod arms with membranes behind them.
    _prod(bank, "scale", prod_z=-11.0, sweep=3.4, thickness=1.2, depth=1.1, tip="gold", bulge=2.4)
    for part, sign in ((bank.limb_l, 1), (bank.limb_r, -1)):
        for index in range(3):
            share = (index + 1) / 4.0
            part.box((sign * 10.0 * share, 3.3, -10.5 + share * 3.4 + 0.9), (0.15, 0.2, 2.2), "gold")
        part.box((sign * 5.0, 3.35, -9.8), (8.6, 0.08, 1.8), "membrane")
    crossbow_strings(frame, thickness=0.36, glow="beam")
    x, y, z = bank.nock
    bank.arrow.span((x, y + 0.3, z), (x, y + 0.3, z - 13.0), 0.7, 0.7, "gold")
    bank.arrow.span((x, y + 0.3, z - 2.0), (x, y + 0.3, z - 12.0), 0.35, 0.8, "channel")
    bank.arrow.box((x, y + 0.3, z - 14.0), (1.4, 1.4, 2.0), "magma", rotation=(0.0, 0.0, 45.0))
    trigger_assembly(frame.body, y=1.0, z=-0.4, guard="gold")
    _latch(frame, -0.6, y=3.8)
    for sign, name in ((-1, "crank"), (1, "crank_1")):
        crank = frame.root.sub(name, (sign * 1.6, 2.4, 2.4))
        crank.hexagon((sign * 1.6, 2.4, 2.4), 1.1, 0.4, "gold", facing="x")
        crank.box((sign * 1.9, 3.5, 2.4), (0.3, 2.0, 0.3), "metal")
    cover = frame.root.sub("cover", (0.0, 4.9, 0.8))
    cover.box((0.0, 5.0, -1.4), (1.8, 0.3, 4.4), "scale")
    selector = frame.root.sub("selector", (-1.35, 1.6, 0.8))
    selector.box((-1.45, 1.6, 0.6), (0.3, 0.45, 1.0), "gold")
    return _finish(frame, muzzle_z=-15.4, muzzle_y=4.1, grip_l=(0.0, 1.6, -7.0))


BUILDERS = {
    "foam_repeater": foam_repeater,
    "twinshot_crossbow": twinshot_crossbow,
    "hydra_crossbow": hydra_crossbow,
    "bubble_harpoon": bubble_harpoon,
    "frostbite_launcher": frostbite_launcher,
    "explosive_foam_crossbow": explosive_foam_crossbow,
    "chain_reaper": chain_reaper,
    "phantom_bolt": phantom_bolt,
    "bubble_beast_launcher": bubble_beast_launcher,
    "draconic_cataclysm": draconic_cataclysm,
}
