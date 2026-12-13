"""The ten pistols, each with its own mechanism and silhouette (``docs/ranger/DESIGN.md`` section 2):

* **Soapshot**: a compact service pistol; a slide with blue inserts, a glass chamber of soap solution under the
  barrel, a window in the grip onto the bubble rounds;
* **Bubble Revolver**: a long octagonal barrel, a six-chamber cylinder on a crane (each chamber lit its own colour:
  the six bubble kinds), a hammer and a wooden bird's-head grip with brass;
* **Double Trouble**: a chunky break-action with two stacked barrel chambers (orange over blue) hinged at the front,
  twin hammers and a top lever;
* **Foamstorm**: a small body under an oversized bubble chamber in a cage, a four-port foam nozzle and a row of
  indicator lamps;
* **Venom Popper**: a curved purple body, a translucent venom sac and chamber, a flower-like tip whose petals open
  on each shot;
* **Magma Pop**: a heavy basalt body round a caged magma chamber, copper heat-sink fins on the slide and glowing
  vents;
* **Portal Pistol**: a sleek fork holding an energy centre at its tip, two rings turning round it on crossed axes;
* **Jellyfish Blaster**: a jelly bell over the frame with an electric core inside, tentacles trailing under the
  barrel, coils round it;
* **Mimic Maw**: a living creature: a fleshy head whose mouth (teeth, a hinged jaw, a bubble core inside) is the
  muzzle, several eyes, a ribbed grip with a claw guard;
* **Sovereign Handcannon**: massive navy and gold, a crowned muzzle, a rainbow core cradled at the back and gold
  shards floating round the barrel.
"""

from __future__ import annotations

import math

from .kit import Built, Grip, Gun, engraving, gun, pistol_grip, rail, stepped, vents
from .palette import WeaponPalette
from .parts import Part, arc_points, bezier


def _magazine(g: Gun, grip: Grip, inner: tuple[float, float], top: float, bottom: float, *, rounds: int = 4,
              plate: str = "metal", body: str = "dark", radius: float = 0.3, drop: float = 7.5,
              round_step: float = 0.78) -> Part:
    """A magazine in the grip's well: its body on the right half, rounds (bubbles) on the left behind the window,
    a base plate under the grip; it leaves down the grip on a reload."""
    width, depth = inner
    magazine = g.magazine(grip.point((0.0, top - 0.3, 0.0)), tuple(v * drop for v in grip.down))
    height = top - bottom - 0.4
    grip.box(magazine, (-width / 4.0, (top + bottom) / 2.0 - 0.1, 0.0), (width / 2.0, height, depth), body)
    grip.box(magazine, (width / 4.0, bottom + 0.6, 0.0), (width / 2.0, 0.9, depth), body, seed=2)
    grip.box(magazine, (0.0, bottom - 0.25, 0.1), (width + 0.75, 0.55, depth + 1.25), plate)
    if rounds:
        g.rounds(magazine, [grip.point((width / 4.0, top - 0.9 - index * round_step, 0.0))
                            for index in range(rounds)], radius)
    return magazine


def soapshot(palette: WeaponPalette) -> Built:
    g = gun("soapshot", "PISTOL")
    body = g.body
    grip = Grip((0.0, 0.0, 0.8), 12.0)
    inner = pistol_grip(body, grip, top=1.6, bottom=-3.6, width=2.0, depth=2.6, window=True)
    _magazine(g, grip, inner, 1.6, -3.6, rounds=4)
    # Lower frame and the soap chamber slung under the barrel.
    stepped(body, -2.6, 2.3, 1.0, 2.6, 2.0, "metal", bevel=0.35, top=False, bottom=True)
    body.box((0.0, 1.8, -2.75), (1.9, 1.6, 0.4), "metal")
    soap = body.sub("chamber_0", (0.0, 1.75, -4.6))
    soap.prism((0.0, 1.75, -4.6), 0.82, 3.6, "film")
    soap.prism((0.0, 1.75, -4.6), 0.62, 3.3, "liquid", spin=22.5)
    body.prism((0.0, 1.75, -6.55), 0.92, 0.5, "metal")
    body.box((0.0, 1.0, -4.6), (0.9, 0.3, 3.6), "metal")
    for z in (-3.6, -5.6):
        body.prism((0.0, 1.75, z), 0.88, 0.25, "trim")
    g.trigger(y=1.0, z=-1.3)
    slide = g.slide(back=2.8, travel=2.2, y=3.5)
    stepped(slide, -7.0, 2.8, 2.6, 4.5, 1.8, "metal", bevel=0.4)
    for sign in (-1, 1):
        slide.box((sign * 0.92, 3.3, -3.4), (0.12, 0.36, 4.6), "crystal")
    serrations = slide.sub("fine_slide_serrations", (0.0, 3.5, 2.8))
    for index in range(5):
        for sign in (-1, 1):
            serrations.box((sign * 0.92, 3.6, 2.4 - index * 0.38), (0.1, 1.2, 0.16), "dark")
    slide.box((0.0, 4.65, -6.4), (0.3, 0.35, 0.5), "trim")
    for sign in (-1, 1):
        slide.box((sign * 0.4, 4.7, 2.2), (0.35, 0.4, 0.5), "trim")
    slide.box((-0.91, 3.7, 0.2), (0.05, 0.9, 1.8), "dark")
    slide.prism((0.0, 3.5, -7.25), 0.55, 0.6, "trim")
    slide.box((0.0, 3.5, -7.56), (0.5, 0.5, 0.05), "dark")
    g.anchors(muzzle=(0.0, 3.5, -7.8), grip_l=(0.9, -1.2, 0.5), eject=(-1.0, 3.7, 0.2))
    return g.built()


def bubble_revolver(palette: WeaponPalette) -> Built:
    g = gun("bubble_revolver", "PISTOL")
    body = g.body
    e = engraving(palette)
    grip = Grip((0.0, -0.6, 1.9), 24.0)
    for index, (y, depth) in enumerate(((1.0, 2.4), (-0.6, 2.6), (-2.2, 2.7), (-3.4, 2.5))):
        grip.box(body, (0.0, y, 0.0), (1.9, 1.7, depth), "wood", seed=index)
    grip.box(body, (0.0, -4.35, 0.25), (2.05, 0.5, 2.3), "trim")
    grip.box(body, (0.0, 0.0, -1.3), (1.4, 5.4, 0.35), "trim")
    for sign in (-1, 1):
        grip.box(body, (sign * 1.0, -1.2, 0.1), (0.06, 1.0, 1.0), "trim")
    # Frame: recoil shield, top strap, bottom bar and the frame's front round the barrel.
    body.box((0.0, 2.7, 0.75), (1.9, 3.3, 0.9), "metal", engrave=e)
    body.box((0.0, 4.15, -1.0), (1.4, 0.4, 3.6), "metal")
    body.box((0.0, 1.05, -1.0), (1.6, 0.5, 4.2), "metal")
    body.box((0.0, 2.9, -2.85), (1.7, 3.4, 0.7), "metal", engrave=e)
    body.prism((0.0, 3.25, -5.8), 0.78, 5.6, "metal", engrave=e)
    body.box((0.0, 4.12, -5.7), (0.5, 0.35, 5.6), "metal")
    body.prism((0.0, 2.25, -4.8), 0.34, 3.6, "metal")
    body.prism((0.0, 3.25, -8.6), 0.9, 0.5, "trim")
    body.box((0.0, 4.5, -8.2), (0.25, 0.45, 0.7), "trim")
    body.box((0.0, 4.4, 0.55), (0.6, 0.3, 0.6), "dark")
    g.trigger(y=0.9, z=-0.9, guard="trim", size=0.9)
    crane = g.root.sub("crane", (0.0, 1.5, -2.3))
    crane.box((0.0, 1.5, -2.4), (0.5, 0.5, 0.4), "metal")
    cylinder = crane.sub("cylinder", (0.0, 2.65, -1.0))
    cylinder.prism((0.0, 2.65, -1.0), 1.3, 2.3, "metal", engrave=e)
    cylinder.prism((0.0, 2.65, -2.25), 1.0, 0.25, "trim")
    cylinder.prism((0.0, 2.65, -1.0), 0.45, 2.6, "trim")
    for index in range(6):
        angle = math.radians(90.0 + index * 60.0)
        cx, cy = 0.82 * math.cos(angle), 2.65 + 0.82 * math.sin(angle)
        cylinder.prism((cx, cy, -1.0), 0.36, 2.34, "film", sides=6)
        cylinder.prism((cx, cy, -1.0), 0.24, 2.36, f"glow:{index}", sides=6, spin=30.0)
        flute = math.radians(120.0 + index * 60.0)
        cylinder.box((1.3 * math.cos(flute), 2.65 + 1.3 * math.sin(flute), -1.0), (0.3, 0.3, 1.6), "dark",
                     rotation=(0.0, 0.0, math.degrees(flute) + 45.0))
    hammer = g.hammer((0.0, 2.3, 1.3))
    hammer.box((0.0, 3.2, 1.55), (0.6, 2.0, 0.6), "metal", rotation=(-14.0, 0.0, 0.0))
    hammer.box((0.0, 4.25, 2.1), (0.7, 0.4, 0.9), "trim", rotation=(-25.0, 0.0, 0.0))
    g.rig["cylinder"] = 6
    g.anchors(muzzle=(0.0, 3.25, -9.0), grip_l=(0.95, -1.4, 1.4), eject=(0.9, 2.65, -1.0))
    return g.built()


def double_trouble(palette: WeaponPalette) -> Built:
    g = gun("double_trouble", "PISTOL")
    body = g.body
    e = engraving(palette)
    grip = Grip((0.0, -0.6, 1.2), 15.0)
    inner = pistol_grip(body, grip, top=1.5, bottom=-3.8, width=2.3, depth=2.9, panel="grip")
    grip.box(body, (1.16, -1.1, 0.0), (0.06, 3.6, 1.4), "glow:0")
    grip.box(body, (-1.16, -1.1, 0.0), (0.06, 3.6, 1.4), "glow:1")
    _magazine(g, grip, inner, 1.5, -3.8, rounds=0, plate="trim")
    stepped(body, -3.3, 2.7, 1.0, 5.0, 2.4, "metal", bevel=0.5, engrave=e, bottom=True)
    body.box((0.0, 3.0, -3.15), (2.2, 3.4, 0.3), "dark")
    for sign, energy in ((1, 0), (-1, 1)):
        body.box((sign * 1.22, 3.6, -0.3), (0.08, 0.5, 4.0), f"channel:{energy}")
    g.trigger(y=0.9, z=-1.4, size=1.1)
    breech = g.root.sub("breech", (0.0, 1.4, -3.3))
    for index, (y, energy) in enumerate(((4.0, 0), (2.2, 1))):
        barrel = breech.sub(f"barrel_{index}", (0.0, y, -3.4))
        barrel.prism((0.0, y, -6.4), 0.88, 5.6, "film", sides=8)
        barrel.prism((0.0, y, -6.4), 0.66, 5.3, "liquid" if energy == 0 else "channel:1", sides=8, spin=22.5)
        for z in (-3.8, -6.4, -8.9):
            barrel.prism((0.0, y, z), 0.96, 0.55, "metal", engrave=e)
        barrel.prism((0.0, y, -9.5), 1.02, 0.7, "trim")
        barrel.prism((0.0, y, -9.88), 0.5, 0.08, f"glow:{energy}")
    breech.box((0.0, 3.1, -4.3), (1.3, 3.2, 1.4), "metal")
    breech.box((0.0, 3.1, -7.6), (1.0, 2.6, 0.6), "metal")
    latch = g.root.sub("latch", (0.0, 5.0, 1.6))
    latch.box((0.0, 5.25, 1.3), (0.7, 0.4, 1.6), "trim")
    latch.box((-0.5, 5.25, 0.7), (0.7, 0.4, 0.5), "trim")
    for index, x in enumerate((0.55, -0.55)):
        name = "hammer" if index == 0 else "hammer_1"
        hammer = g.root.sub(name, (x, 3.4, 2.6))
        hammer.box((x, 4.2, 2.85), (0.55, 1.6, 0.55), "metal", rotation=(-16.0, 0.0, 0.0))
        hammer.box((x, 5.0, 3.25), (0.6, 0.35, 0.8), "trim", rotation=(-28.0, 0.0, 0.0))
    g.rig["hammer"] = True
    g.rig["break"] = True
    g.anchors(muzzle=(0.0, 3.1, -10.0), grip_l=(1.05, -1.4, 0.8), eject=(0.0, 3.1, -3.2))
    return g.built()


def foamstorm(palette: WeaponPalette) -> Built:
    g = gun("foamstorm", "PISTOL")
    body = g.body
    grip = Grip((0.0, 0.0, 0.7), 10.0)
    inner = pistol_grip(body, grip, top=1.4, bottom=-3.2, width=1.9, depth=2.4, panel="dark", window=True)
    _magazine(g, grip, inner, 1.4, -3.2, rounds=4, radius=0.28, round_step=0.72)
    stepped(body, -5.0, 2.2, 1.0, 3.5, 1.9, "metal", bevel=0.4, bottom=True)
    body.box((0.0, 3.3, -1.4), (2.1, 0.6, 3.4), "trim")
    # The oversized bubble chamber in its cage.
    cage = body.sub("cage", (0.0, 5.6, -1.4))
    cage.ring((0.0, 5.6, -1.4), 2.15, 0.25, 0.45, "trim", axis="z", count=14)
    cage.ring((0.0, 5.6, -1.4), 2.15, 0.25, 0.45, "trim", axis="x", count=14)
    cage.box((0.0, 7.85, -1.4), (0.8, 0.4, 0.8), "trim")
    body.orb("orb_chamber", (0.0, 5.6, -1.4), 2.05)
    core = body.sub("core", (0.0, 5.6, -1.4))
    core.prism((0.0, 5.6, -1.4), 0.55, 1.1, "glow", sides=8)
    core.prism((0.0, 5.6, -1.4), 0.55, 1.1, "glow", axis="x", sides=8)
    body.prism((0.0, 3.85, -1.4), 0.5, 1.0, "metal", axis="y")
    # Four-port foam nozzle.
    body.box((0.0, 2.3, -5.4), (1.9, 2.2, 0.8), "metal")
    for dx in (-0.45, 0.45):
        for dy in (1.8, 2.8):
            body.prism((dx, dy, -6.2), 0.36, 1.0, "metal", sides=6)
            body.prism((dx, dy, -6.72), 0.22, 0.05, "glow", sides=6)
    lever = g.root.sub("selector", (-1.0, 2.0, 1.2))
    lever.box((-1.15, 2.0, 1.1), (0.3, 0.45, 1.0), "trim")
    for index in range(3):
        lamp = body.sub(f"mode_light_{index}", (0.98, 2.6, -0.4 - index * 0.9))
        lamp.box((0.98, 2.6, -0.4 - index * 0.9), (0.12, 0.5, 0.6), "glow")
    g.trigger(y=0.9, z=-1.2)
    slide = g.slide(back=2.6, travel=1.4, y=3.0)
    slide.box((0.0, 3.0, 1.8), (1.6, 1.2, 1.6), "metal")
    slide.box((0.0, 3.0, 2.7), (0.8, 0.8, 0.3), "trim")
    g.anchors(muzzle=(0.0, 2.3, -6.9), grip_l=(0.9, -1.1, 0.4), eject=(-1.0, 2.6, 0.6))
    return g.built()


def venom_popper(palette: WeaponPalette) -> Built:
    g = gun("venom_popper", "PISTOL")
    body = g.body
    grip = Grip((0.0, 0.0, 0.9), 16.0)
    inner = pistol_grip(body, grip, top=1.5, bottom=-3.4, width=1.9, depth=2.5, panel="metal", frame="dark")
    _magazine(g, grip, inner, 1.5, -3.4, rounds=0, plate="trim")
    # A curved body: a swept spine from the back over the sac to the tip.
    spine = bezier([(0.0, 2.2, 2.6), (0.0, 4.6, 0.4), (0.0, 3.6, -3.8), (0.0, 3.0, -6.2)], 6)
    body.sweep(spine, [2.0, 2.0, 1.9, 1.7, 1.5, 1.3], 1.4, "metal")
    body.box((0.0, 1.6, -1.2), (1.8, 1.3, 5.2), "metal")
    body.box((0.0, 0.95, -1.2), (1.4, 0.3, 4.6), "dark")
    # The venom chamber along the body and the sac bulging on the left.
    body.prism((0.0, 2.35, -2.2), 0.62, 4.4, "film", sides=8)
    body.prism((0.0, 2.35, -2.2), 0.45, 4.2, "liquid", sides=8, spin=22.5)
    sac = body.sub("chamber_0", (1.25, 3.0, -0.6))
    sac.prism((1.25, 3.0, -0.6), 0.95, 2.6, "liquid", sides=8)
    sac.prism((1.25, 3.0, -0.6), 1.12, 2.3, "film", sides=8, spin=22.5)
    for z in (-1.9, 0.7):
        sac.prism((1.25, 3.0, z), 1.05, 0.3, "trim", sides=8)
    body.orb("orb_sac_0", (1.3, 4.3, -1.6), 0.45)
    body.orb("orb_sac_1", (1.0, 4.65, -0.6), 0.32)
    # The tip: a bulb and four petals that open on each shot.
    body.prism((0.0, 3.0, -6.9), 0.7, 1.2, "trim", sides=8)
    body.prism((0.0, 3.0, -7.55), 0.4, 0.2, "glow", sides=8)
    for index in range(4):
        angle = 45.0 + index * 90.0
        rad = math.radians(angle)
        base = (0.55 * math.cos(rad), 3.0 + 0.55 * math.sin(rad), -7.3)
        petal = g.root.sub(f"petal_{index}", base)
        tip = (base[0] + 0.7 * math.cos(rad), base[1] + 0.7 * math.sin(rad), -8.6)
        petal.box(((base[0] + tip[0]) / 2.0, (base[1] + tip[1]) / 2.0, -7.95), (0.7, 0.18, 1.5), "metal",
                  rotation=(0.0, 0.0, angle + 90.0))
        petal.box(((base[0] + tip[0]) / 2.0, (base[1] + tip[1]) / 2.0, -7.95), (0.25, 0.2, 1.3), "glow:1",
                  rotation=(0.0, 0.0, angle + 90.0))
    g.rig["petals"] = 4
    g.trigger(y=0.9, z=-1.4)
    slide = g.slide(back=2.9, travel=1.2, y=3.2)
    slide.prism((0.0, 3.2, 2.6), 0.8, 1.3, "dark", sides=8)
    for z in (2.2, 2.6, 3.0):
        slide.prism((0.0, 3.2, z), 0.88, 0.14, "trim", sides=8)
    drips = body.sub("fine_drips", (0.0, 1.0, -4.0))
    for index, z in enumerate((-3.2, -4.6)):
        drips.box((0.0, 0.7 - index * 0.2, z), (0.25, 0.5, 0.25), "glow")
    g.anchors(muzzle=(0.0, 3.0, -8.4), grip_l=(0.9, -1.2, 0.5), eject=(-1.0, 3.2, 1.6))
    return g.built()


def magma_pop(palette: WeaponPalette) -> Built:
    g = gun("magma_pop", "PISTOL")
    body = g.body
    e = engraving(palette)
    grip = Grip((0.0, 0.0, 0.9), 13.0)
    inner = pistol_grip(body, grip, top=1.6, bottom=-3.6, width=2.1, depth=2.7, panel="dark", frame="metal",
                        window=True)
    _magazine(g, grip, inner, 1.6, -3.6, rounds=4, plate="trim", radius=0.32)
    stepped(body, -7.0, 2.6, 0.9, 2.7, 2.3, "metal", bevel=0.4, top=False, bottom=True, engrave=e)
    # The caged magma chamber in the frame.
    body.sub("chamber_0", (0.0, 1.85, -3.6)).box((0.0, 1.85, -3.6), (1.7, 1.2, 3.2), "magma")
    for z in (-2.0, -2.9, -3.8, -4.7):
        for sign in (-1, 1):
            body.box((sign * 1.0, 1.85, z), (0.35, 1.5, 0.35), "trim")
    vents(body, -6.6, -5.2, 1.8, 3, x=1.1)
    g.trigger(y=0.9, z=-1.3)
    slide = g.slide(back=3.0, travel=2.0, y=3.7)
    stepped(slide, -7.4, 3.0, 2.7, 4.6, 2.1, "metal", bevel=0.4, engrave=e)
    for index in range(6):
        z = 1.8 - index * 1.25
        slide.box((0.0, 5.05, z), (1.9 - 0.08 * index, 0.9, 0.22), "trim")
    slide.box((0.0, 4.75, -2.0), (0.6, 0.3, 7.0), "dark")
    for sign in (-1, 1):
        slide.box((sign * 1.07, 3.6, -3.6), (0.1, 0.5, 3.4), "glow")
    slide.prism((0.0, 3.6, -7.7), 0.8, 0.8, "metal", engrave=e)
    slide.prism((0.0, 3.6, -8.1), 0.62, 0.15, "glow", spin=22.5)
    slide.box((-1.06, 3.85, 0.6), (0.05, 0.9, 1.6), "dark")
    g.anchors(muzzle=(0.0, 3.6, -8.4), grip_l=(1.0, -1.2, 0.6), eject=(-1.1, 3.85, 0.6))
    return g.built()


def portal_pistol(palette: WeaponPalette) -> Built:
    g = gun("portal_pistol", "PISTOL")
    body = g.body
    e = engraving(palette)
    grip = Grip((0.0, 0.0, 0.8), 14.0)
    inner = pistol_grip(body, grip, top=1.5, bottom=-3.5, width=1.9, depth=2.5, panel="metal", frame="dark",
                        window=True)
    magazine = _magazine(g, grip, inner, 1.5, -3.5, rounds=3, plate="trim", radius=0.3, round_step=0.95)
    grip.box(magazine, (0.0, -1.0, 0.0), (0.2, 3.8, 0.3), "channel:1")
    stepped(body, -2.6, 2.4, 0.9, 3.9, 1.9, "metal", bevel=0.45, engrave=e, bottom=True)
    # The fork: two prongs holding the energy centre, swept forwards.
    for sign in (-1, 1):
        prong = bezier([(0.0, 2.4 + sign * 0.9, -2.4), (0.0, 2.4 + sign * 2.1, -4.0), (0.0, 2.4 + sign * 1.6,
                                                                                           -6.6)], 4)
        body.sweep(prong, [1.2, 1.1, 1.0, 0.9], 0.8, "metal")
        body.sweep([(0.0, y + sign * 0.0, z) for _, y, z in prong], [0.3] * 4, 0.95, "channel")
    body.orb("orb_core_portal", (0.0, 2.4, -6.0), 0.95)
    ring_a = body.sub("ring_0", (0.0, 2.4, -6.0))
    ring_a.ring((0.0, 2.4, -6.0), 1.75, 0.3, 0.35, "channel", axis="z", count=16)
    ring_b = body.sub("ring_1", (0.0, 2.4, -6.0))
    ring_b.ring((0.0, 2.4, -6.0), 1.35, 0.25, 0.3, "channel:1", axis="x", count=14)
    g.rig["rings"] = {"ring_0": (2, 1.0), "ring_1": (0, -2.0)}
    g.trigger(y=0.9, z=-1.2)
    slide = g.slide(back=2.8, travel=1.5, y=4.3)
    slide.box((0.0, 4.3, 0.6), (1.4, 0.8, 4.0), "metal")
    slide.box((0.0, 4.8, 0.6), (0.6, 0.3, 3.6), "channel")
    slide.box((0.0, 4.3, -1.6), (1.0, 0.6, 0.4), "trim")
    g.anchors(muzzle=(0.0, 2.4, -6.8), grip_l=(0.9, -1.2, 0.5), eject=(-1.0, 3.2, 0.4))
    return g.built()


def jellyfish_blaster(palette: WeaponPalette) -> Built:
    g = gun("jellyfish_blaster", "PISTOL")
    body = g.body
    grip = Grip((0.0, 0.0, 0.8), 12.0)
    inner = pistol_grip(body, grip, top=1.5, bottom=-3.4, width=1.9, depth=2.4, panel="metal", frame="dark")
    _magazine(g, grip, inner, 1.5, -3.4, rounds=0, plate="trim")
    stepped(body, -4.8, 2.4, 0.9, 2.8, 1.8, "metal", bevel=0.35, top=False, bottom=True)
    # The bell: stacked rings narrowing to a crown, jelly inside a film skin.
    bell = body.sub("chamber_0", (0.0, 3.0, -1.4))
    for index, (y, radius) in enumerate(((3.1, 2.3), (3.8, 2.15), (4.5, 1.85), (5.1, 1.35), (5.55, 0.7))):
        bell.ring((0.0, y, -1.4), radius - 0.3, 0.3, 0.75, "liquid", axis="y", count=12, seed=index)
    bell.prism((0.0, 5.7, -1.4), 0.75, 0.3, "liquid", axis="y")
    bell.ring((0.0, 3.0, -1.4), 2.25, 0.18, 0.3, "glow", axis="y", count=14)
    bell.orb("orb_core_jelly", (0.0, 4.1, -1.4), 0.85)
    for index in range(4):
        angle = math.radians(index * 90.0 + 45.0)
        bell.box((1.1 * math.cos(angle), 4.3, -1.4 + 1.1 * math.sin(angle)), (0.3, 1.2, 0.3), "glow:1")
    # Tentacles trailing from under the bell.
    for index, (x, z) in enumerate(((0.9, -2.6), (-0.9, -2.6), (0.6, -3.8), (-0.6, -3.8))):
        parent = body.sub(f"tentacle_{index}", (x, 1.0, z))
        y = 1.0
        segments = 3
        for segment in range(segments):
            name = f"tentacle_{index}_{segment}"
            link = parent.sub(name, (x, y, z)) if segment == 0 else link.sub(name, (x, y, z))
            length = 1.3 - segment * 0.2
            link.box((x, y - length / 2.0, z), (0.42 - segment * 0.09, length + 0.1, 0.42 - segment * 0.09),
                     "liquid")
            link.box((x, y - length / 2.0, z), (0.16, length, 0.16), "glow")
            y -= length
    # Barrel with electric coils.
    body.prism((0.0, 1.85, -6.0), 0.5, 3.0, "metal", sides=8)
    for index in range(3):
        body.prism((0.0, 1.85, -5.0 - index * 0.8), 0.68, 0.3, "channel", sides=8)
    body.orb("orb_emitter", (0.0, 1.85, -7.8), 0.6)
    g.trigger(y=0.9, z=-1.2)
    slide = g.slide(back=2.7, travel=1.2, y=3.0)
    slide.box((0.0, 3.1, 1.8), (1.6, 0.8, 1.8), "metal")
    g.selector((-0.95, 1.9, 1.4), [(0.92, 2.0, 0.6), (0.92, 2.0, -0.1)], "glow")
    g.anchors(muzzle=(0.0, 1.85, -8.3), grip_l=(0.9, -1.2, 0.5), eject=(-1.0, 3.0, 1.6))
    return g.built()


def mimic_maw(palette: WeaponPalette) -> Built:
    g = gun("mimic_maw", "PISTOL")
    body = g.body
    grip = Grip((0.0, 0.0, 0.9), 16.0)
    for index, y in enumerate((1.0, 0.0, -1.0, -2.0, -3.0)):
        grip.box(body, (0.0, y, 0.0), (1.9 - 0.06 * index, 0.86, 2.5 - 0.08 * index), "flesh", seed=index)
        grip.box(body, (0.0, y - 0.45, 0.0), (1.7, 0.12, 2.3), "bone", seed=10 + index)
    # The magazine: an egg sac of bubbles hanging under the grip, swallowed and spat out on a reload.
    sac = g.magazine(grip.point((0.0, -3.5, 0.1)), tuple(v * 5.0 for v in grip.down))
    grip.box(sac, (0.0, -3.8, 0.1), (1.6, 0.6, 2.0), "flesh")
    g.rounds(sac, [grip.point((0.0, -4.4, -0.4)), grip.point((0.0, -4.5, 0.5))], 0.42)
    # The claw guard.
    for index in range(3):
        body.box((0.0, 0.2 - index * 0.35, -1.5 - index * 0.55), (0.5, 0.5, 0.9), "bone",
                 rotation=(25.0 + index * 15.0, 0.0, 0.0))
    g.trigger(y=0.9, z=-1.3, guard="bone")
    # The head: an upper skull with teeth, the hinged jaw below and a bubble core in the mouth.
    head = body.sub("head", (0.0, 3.0, 1.0))
    head.box((0.0, 3.9, -1.8), (2.6, 1.8, 6.4), "flesh")
    head.box((0.0, 4.9, -1.2), (2.1, 0.5, 4.8), "flesh", seed=4)
    head.box((0.0, 3.0, 1.4), (2.4, 2.6, 1.2), "flesh", seed=6)
    head.box((0.0, 3.7, -5.6), (2.2, 1.3, 1.4), "flesh", seed=9)
    head.box((0.0, 4.35, -5.3), (1.6, 0.4, 1.0), "flesh", seed=11)
    for sign in (-1, 1):
        head.box((sign * 1.33, 3.9, -2.5), (0.1, 0.4, 4.0), "trim")
        head.box((sign * 1.0, 5.25, 0.6), (0.4, 0.9, 0.4), "bone", rotation=(-20.0, 0.0, sign * 20.0))
    for index in range(5):
        z = -4.6 + index * 0.75
        for sign in (-1, 1):
            head.box((sign * 1.0, 2.75, z), (0.32, 0.6, 0.32), "bone", rotation=(0.0, 45.0, 0.0))
    head.box((0.0, 2.75, -4.9), (0.32, 0.55, 0.32), "bone", rotation=(0.0, 45.0, 0.0))
    jaw = g.root.sub("jaw", (0.0, 2.2, 0.6))
    jaw.box((0.0, 1.75, -1.9), (2.4, 0.9, 5.4), "flesh")
    jaw.box((0.0, 1.25, -1.6), (2.0, 0.4, 4.6), "flesh", seed=3)
    for index in range(5):
        z = -4.2 + index * 0.75
        for sign in (-1, 1):
            jaw.box((sign * 0.95, 2.4, z), (0.3, 0.5, 0.3), "bone", rotation=(0.0, 45.0, 0.0))
    jaw.box((0.0, 2.25, -2.2), (1.4, 0.15, 3.6), "flesh", seed=8)
    jaw.box((0.0, 1.8, -5.3), (2.1, 0.8, 1.4), "flesh", seed=10)
    body.orb("orb_core_maw", (0.0, 2.6, -2.2), 0.75)
    for index, (x, y, z, radius) in enumerate(((0.75, 5.2, -2.6, 0.42), (-0.75, 5.2, -2.6, 0.42),
                                               (0.0, 5.35, -0.9, 0.5), (1.3, 4.5, -0.2, 0.32))):
        eye = head.sub(f"eye_{index}", (x, y, z))
        eye.box((x, y, z), (radius * 2.0, radius * 2.0, radius * 2.0), "eye")
        head.box((x, y + radius * 0.85, z), (radius * 2.3, radius * 0.6, radius * 2.3), "flesh", seed=20 + index)
    slide = g.slide(back=2.2, travel=0.9, y=3.4)
    for index in range(3):
        slide.box((0.0, 5.0 - index * 0.05, 1.6 - index * 0.7), (1.0, 0.5, 0.5), "bone",
                  rotation=(30.0, 0.0, 0.0))
    g.anchors(muzzle=(0.0, 2.6, -6.4), grip_l=(0.95, -1.2, 0.6), eject=(-1.3, 3.6, 0.6))
    return g.built()


def sovereign_handcannon(palette: WeaponPalette) -> Built:
    g = gun("sovereign_handcannon", "PISTOL")
    body = g.body
    e = engraving(palette)
    grip = Grip((0.0, -0.3, 0.6), 12.0)
    inner = pistol_grip(body, grip, top=1.6, bottom=-3.8, width=2.2, depth=2.8, panel="pearl", frame="gold",
                        window=True)
    _magazine(g, grip, inner, 1.6, -3.8, rounds=4, plate="gold", radius=0.32)
    stepped(body, -3.4, 2.8, 0.9, 2.9, 2.4, "metal", bevel=0.4, top=False, bottom=True, engrave=e)
    body.box((0.0, 1.9, -3.5), (2.2, 2.0, 0.3), "gold")
    g.trigger(y=0.9, z=-1.4, guard="gold", size=1.05)
    slide = g.slide(back=2.9, travel=2.0, y=4.0)
    stepped(slide, -5.4, 2.9, 2.9, 5.2, 2.3, "metal", bevel=0.45, engrave=e)
    for sign in (-1, 1):
        slide.box((sign * 1.17, 4.0, -1.1), (0.08, 0.35, 7.6), "gold")
        slide.box((sign * 1.17, 4.6, -1.1), (0.08, 0.15, 7.0), "channel:1")
    slide.box((-1.16, 4.1, 1.0), (0.05, 0.9, 1.6), "dark")
    # The barrel and its crowned muzzle.
    body.prism((0.0, 4.0, -7.3), 1.0, 4.0, "metal", engrave=e)
    for z in (-6.0, -7.8):
        body.prism((0.0, 4.0, z), 1.12, 0.4, "gold")
    body.prism((0.0, 4.0, -9.6), 1.3, 0.6, "gold")
    body.prism((0.0, 4.0, -9.94), 0.7, 0.08, "glow")
    for index in range(6):
        angle = math.radians(index * 60.0 + 30.0)
        body.box((1.3 * math.cos(angle), 4.0 + 1.3 * math.sin(angle), -10.1), (0.35, 0.35, 0.9), "gold",
                 rotation=(0.0, 0.0, index * 60.0 + 75.0))
    # The rainbow core in its cradle at the back.
    cradle = body.sub("cradle", (0.0, 6.4, 1.6))
    cradle.ring((0.0, 6.4, 1.6), 1.25, 0.25, 0.5, "gold", axis="x", count=12, start=200.0, end=520.0)
    cradle.box((0.0, 5.3, 1.6), (0.9, 0.6, 1.2), "gold")
    body.orb("orb_core_sovereign", (0.0, 6.4, 1.6), 1.1)
    for index, (x, y, z) in enumerate(((0.0, 6.2, -7.2), (1.8, 4.3, -8.4), (-1.8, 4.3, -8.4), (0.0, 6.0, -3.4))):
        shard = body.sub(f"float_{index}", (x, y, z))
        shard.box((x, y, z), (0.55, 1.2, 0.55), "gold", rotation=(0.0, 45.0, 0.0))
        shard.box((x, y, z), (0.25, 0.7, 0.25), "glow:2", rotation=(0.0, 45.0, 0.0))
    for index in range(3):
        lamp = body.sub(f"charge_{index}", (1.22, 2.2, -0.4 - index * 0.8))
        lamp.box((1.22, 2.2, -0.4 - index * 0.8), (0.1, 0.5, 0.55), f"glow:{index}")
    g.selector((-1.2, 2.2, 1.9), [(1.22, 2.9, 1.6), (1.22, 2.9, 0.9), (1.22, 2.9, 0.2)], "glow")
    g.anchors(muzzle=(0.0, 4.0, -10.5), grip_l=(1.05, -1.3, 0.7), eject=(-1.2, 4.1, 1.0))
    return g.built()


BUILDERS = {
    "soapshot": soapshot,
    "bubble_revolver": bubble_revolver,
    "double_trouble": double_trouble,
    "foamstorm": foamstorm,
    "venom_popper": venom_popper,
    "magma_pop": magma_pop,
    "portal_pistol": portal_pistol,
    "jellyfish_blaster": jellyfish_blaster,
    "mimic_maw": mimic_maw,
    "sovereign_handcannon": sovereign_handcannon,
}
