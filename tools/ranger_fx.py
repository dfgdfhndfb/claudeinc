#!/usr/bin/env python3
"""The ranger class's BubbleFX effects (``assets/bubblegun/fx/ranger/*.json``).

Every weapon writes its shots in its own hand: ``muzzle_<weapon>``, ``trail_<weapon>`` and ``hit_<weapon>`` for
each weapon of ``RangerRoster`` - fifty and the legendary Divine Tidebreaker (colours from the server's
``RangerLooks``, read from the Java sources so there is one source of truth). Each is its kind's base (the kind's
muzzle in the weapon's colours; a ribbon as wide and long as the kind's; a burst sized to it), then the layers of
its rarity, then its signature:

* rarity: Common a short flash and a plain trail; Uncommon sparks; Rare a glow and rings; Epic bubbles spiralling
  round the line, bloom and air ripples at the muzzle; Legendary a second ribbon, a shockwave where it lands and a
  slight shake for the shooter; Mythic a long trail with motes left hanging and a chromatic kick on powerful shots;
  Supreme rainbow ribbons and rings, a screen pulse and a big explosion where it lands;
* signature (``SIGNATURES``): a serpent's double spiral, a rainbow band, frost shards and rime, flame tongues and
  embers, the hydra's three coloured wakes, an abyssal tear, stars and gold sparks, a dragon's ribbon with scale
  sparks, a singularity's lensing and rings pulling motes in, portal rings, a jellyfish's electric threads, bee
  sparks, a clock's rings with an echo of the trail, chaos's ever-changing colours...

Over these the client plays the projectile's element or ammunition as a second layer (``trail_<style>``,
``hit_<style>``), a full charge's ``trail_charged`` (and, for Supreme weapons, ``charged_flash``), and a critical
hit's ``crit_<rarity>``. Besides the shots there are the shared effects: the charged blast, the energy pulse,
the critical flare, ejected bubbles, charging in three stages round the weapon, and fields (frost zones, rifts,
singularities, portals...) as looping auras attached to their entity.

Colours: the weapon effects carry their weapon's colours and are played untinted; the shared muzzle, charge and
utility effects are near white and tinted by the game (``FxParams.withTint``); trails, hits and fields of a style
have their element's own colours. Screen effects (shake, chromatic pulse, ripples) are scaled by the shot's
strength, full only for a full charge. Counts are as designed for the highest quality: the engine thins them for
lower quality settings and distance, and at low quality the client leaves the second layers out.

Usage:
    python3 tools/ranger_fx.py [--resources DIR] [--check]

``--check`` only verifies that the files on disk match what would be written (for CI and reviews).
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Callable

MOD_ID = "bubblegun"
DEFAULT_RESOURCES = Path("src/main/resources")
FOLDER = "ranger"

Effect = dict
Emitter = dict


# ---------------------------------------------------------------------------------------------------------------
# Vocabulary of the format (see FxEffectParser): anything else would be silently ignored by the game, so it is an
# error here.
# ---------------------------------------------------------------------------------------------------------------

EFFECT_KEYS = {"emitters", "distortions", "flash", "shake", "fov", "pulse"}
EMITTER_KEYS = {"shape", "mode", "count", "rate", "duration", "delay", "particle"}
SHAPE_KEYS = {"type", "radius", "surface", "angle", "axis"}
PARTICLE_KEYS = {"type", "lifetime", "texture", "material", "size", "color", "alpha", "glow", "shimmer", "thickness",
                 "pattern", "speed", "direction", "spread", "inherit", "gravity", "drag", "turbulence", "bounce",
                 "collide", "spin", "speed_over_life", "orbit", "follow", "ribbon", "on_death"}
DISTORTION_KEYS = {"shape", "radius", "strength", "width", "duration", "noise", "follow", "loop", "offset"}
FLASH_KEYS = {"color", "size", "glow", "duration", "follow", "loop"}
SHAKE_KEYS = {"strength", "radius", "duration"}
FOV_KEYS = {"amount", "radius", "duration"}
PULSE_KEYS = {"aberration", "vignette", "radius", "duration"}
TEXTURES = {"bubble", "droplet", "ring", "soft", "spark", "trail"}
KINDS = {"sprite", "bubble", "ribbon", "shell"}
MATERIALS = {"additive", "emissive", "iridescent", "translucent"}
SHAPES = {"point", "sphere", "ring", "cone", "entity"}
DISTORTION_SHAPES = {"sphere", "cylinder", "ring", "ring_wave"}
DIRECTIONS = {"outward", "random", "aim"}
MAX_RIBBON = 32


class EffectError(ValueError):
    """An effect that the game would not read as intended."""


def _check_keys(where: str, value: dict, allowed: set[str]) -> None:
    unknown = set(value) - allowed
    if unknown:
        raise EffectError(f"{where}: unknown keys {sorted(unknown)}")


def validate(name: str, effect: Effect, known: set[str]) -> None:
    """Check an effect against the format and the other effects it chains to.

    Raises:
        EffectError: naming the effect and the place of the mistake.
    """
    _check_keys(name, effect, EFFECT_KEYS)
    for index, emitter in enumerate(effect.get("emitters", [])):
        where = f"{name}.emitters[{index}]"
        _check_keys(where, emitter, EMITTER_KEYS)
        shape = emitter.get("shape", "point")
        if isinstance(shape, dict):
            _check_keys(where + ".shape", shape, SHAPE_KEYS)
            shape = shape.get("type", "point")
        if shape not in SHAPES:
            raise EffectError(f"{where}.shape: unknown shape {shape!r}")
        if emitter.get("mode", "burst") == "stream" and not emitter.get("rate", 0) > 0:
            raise EffectError(f"{where}: a stream needs a rate above 0")
        particle = emitter.get("particle")
        if not isinstance(particle, dict):
            raise EffectError(f"{where}: lacks a particle")
        _check_keys(where + ".particle", particle, PARTICLE_KEYS)
        if "lifetime" not in particle:
            raise EffectError(f"{where}.particle: lacks a lifetime")
        if particle.get("type", "sprite") not in KINDS:
            raise EffectError(f"{where}.particle.type: {particle.get('type')!r}")
        if particle.get("texture", "soft") not in TEXTURES:
            raise EffectError(f"{where}.particle.texture: {particle.get('texture')!r}")
        if particle.get("material", "additive") not in MATERIALS:
            raise EffectError(f"{where}.particle.material: {particle.get('material')!r}")
        direction = particle.get("direction", "outward")
        if not isinstance(direction, list) and direction not in DIRECTIONS:
            raise EffectError(f"{where}.particle.direction: {direction!r}")
        ribbon = particle.get("ribbon")
        if ribbon is not None and not (2 <= ribbon.get("length", 12) <= MAX_RIBBON):
            raise EffectError(f"{where}.particle.ribbon.length out of 2..{MAX_RIBBON}")
        chained = particle.get("on_death")
        if chained is not None and chained not in known:
            raise EffectError(f"{where}.particle.on_death: no effect {chained!r}")
    for index, distortion in enumerate(effect.get("distortions", [])):
        where = f"{name}.distortions[{index}]"
        _check_keys(where, distortion, DISTORTION_KEYS)
        if distortion.get("shape") not in DISTORTION_SHAPES or "radius" not in distortion:
            raise EffectError(f"{where}: needs a known shape and a radius")
    if "flash" in effect:
        _check_keys(name + ".flash", effect["flash"], FLASH_KEYS)
        if "size" not in effect["flash"]:
            raise EffectError(f"{name}.flash: lacks a size")
    for key, allowed in (("shake", SHAKE_KEYS), ("fov", FOV_KEYS), ("pulse", PULSE_KEYS)):
        if key in effect:
            _check_keys(f"{name}.{key}", effect[key], allowed)


# ---------------------------------------------------------------------------------------------------------------
# Palettes
# ---------------------------------------------------------------------------------------------------------------

@dataclass(frozen=True)
class Palette:
    """An element's colours: ``hot`` for cores and sparks, ``main`` for bodies, ``dark`` for edges and smoke."""

    hot: str
    main: str
    dark: str
    film: int = 380


PALETTES: dict[str, Palette] = {
    "foam": Palette("#FFFFFF", "#E4F4FF", "#9CC8E8", 300),
    "bolt": Palette("#FFF4E0", "#D8E8F8", "#7894B0", 340),
    "bubble": Palette("#E8FCFF", "#7FE6F5", "#3A9AD8", 380),
    "pearl": Palette("#FFFFFF", "#F4ECFF", "#B8A8E0", 460),
    "frost": Palette("#F4FDFF", "#8FDCFF", "#3A7AE8", 320),
    "ember": Palette("#FFF0A0", "#FF8A2A", "#C8281E", 560),
    "venom": Palette("#E8FFA0", "#8AE84A", "#7A34C8", 520),
    "electric": Palette("#FFFFFF", "#8FD0FF", "#4A5AF0", 300),
    "abyssal": Palette("#E0C8FF", "#9A4BE0", "#2A1060", 600),
    "celestial": Palette("#FFFFF0", "#FFE48A", "#E8A830", 420),
    "rainbow": Palette("#FFFFFF", "#FF9FE0", "#7FA8FF", 400),
    "draconic": Palette("#FFF0A0", "#FF5A2A", "#8A1020", 580),
    "chain": Palette("#F0D8FF", "#B070FF", "#4A1E90", 540),
    "phantom": Palette("#F4FAFF", "#B8D0FF", "#6A80C8", 340),
    "gravity": Palette("#C8C0FF", "#6A5CF0", "#140A38", 620),
    "time": Palette("#FFF4C0", "#FFD45A", "#2A4AC8", 440),
    "sticky": Palette("#FFF0F8", "#FFB0D8", "#C060A0", 500),
    "explosive": Palette("#FFF4C0", "#FFA040", "#B04018", 520),
    "homing": Palette("#F0FFF8", "#7FF0C8", "#2AA880", 360),
    "rail": Palette("#FFFFFF", "#9FF4FF", "#3A6AF0", 360),
    "singularity": Palette("#FFFFFF", "#B48CFF", "#10082A", 640),
    "tidal": Palette("#EFFFFD", "#3FE6E0", "#3A2A9E", 480),
    "gate_lance": Palette("#F2FAFF", "#4FA8FF", "#10245A", 360),
    "gate_prism": Palette("#FFFFFF", "#FFE0F4", "#6A5AB8", 520),
    "gate_abyss": Palette("#E0C8FF", "#3A2AB8", "#0A0624", 620),
    "gate_foam": Palette("#FFFFFF", "#EAF4FF", "#8CA0C0", 300),
    "gate_homing": Palette("#FFFFFF", "#7FF0C8", "#1F4A86", 420),
    "gate_cluster": Palette("#FFFFFF", "#C8A8FF", "#4A3A9E", 460),
    "tide_arrow": Palette("#F2FFFE", "#40E8D8", "#0E3A7A", 480),
    "prismatic_tide": Palette("#FFFFFF", "#9AF4FF", "#3A2A9E", 560),
    "abyssal_pierce": Palette("#C8F4FF", "#2A6AD0", "#0A1E4A", 620),
}
"""Element colours. ``rainbow`` effects add a whole rainbow over the life of their particles; the ``gate_*`` styles
are the six shots of Gate of a Thousand Bubbles; ``tide_arrow``, ``prismatic_tide`` and ``abyssal_pierce`` the Divine
Tidebreaker's three charged arrows."""

RAINBOW = [[0, "#FF7A9A"], [0.2, "#FFC46A"], [0.4, "#F4F47A"], [0.6, "#7AF0A0"], [0.8, "#7AB8FF"], [1, "#C88CFF"]]
"""Colour curve sweeping the rainbow over a particle's life."""

WHITE_HOT = "#FFFFFF"
NEAR_WHITE = "#F2FAFF"
"""Tinted effects keep near-white colours so the weapon's tint shows true."""


def argb(colour: str, alpha: int) -> str:
    """``#RRGGBB`` with an alpha byte in front."""
    return "#{:02X}{}".format(alpha, colour.lstrip("#")[-6:])


# ---------------------------------------------------------------------------------------------------------------
# Building blocks
# ---------------------------------------------------------------------------------------------------------------

def sparks(count, speed, colour, *, size=0.12, life=(0.15, 0.35), spread=30, direction="aim", drag=5.0,
           gravity=0.0, glow=1.8, shape=None, spin=(-540, 540), mode="burst", rate=0.0, follow=False) -> Emitter:
    """Pixel sparks: bright emissive specks shooting out and shrinking (along the aim by default)."""
    emitter = {
        "count": count,
        "particle": {
            "type": "sprite", "texture": "spark", "material": "emissive", "glow": glow,
            "lifetime": list(life), "size": [[0, size], [1, 0]],
            "color": colour,
            "speed": list(speed), "direction": direction, "drag": drag, "spin": list(spin),
        },
    }
    if spread:
        emitter["particle"]["spread"] = spread
    if gravity:
        emitter["particle"]["gravity"] = gravity
    if follow:
        emitter["particle"]["follow"] = True
    if shape is not None:
        emitter["shape"] = shape
    if mode == "stream":
        emitter.pop("count")
        emitter["mode"] = "stream"
        emitter["rate"] = rate
    return emitter


def glow(size, colour, *, life=0.18, alpha=0.9, follow=False, growth=1.4, glow_power=1.6) -> Emitter:
    """A soft full-bright glow that swells a little and fades: the energy behind a flash."""
    particle = {
        "type": "sprite", "texture": "soft", "material": "emissive", "glow": glow_power, "lifetime": life,
        "size": [[0, size * 0.6], [0.3, size], [1, size * growth]], "color": colour,
        "alpha": [[0, alpha], [1, 0]],
    }
    if follow:
        particle["follow"] = True
    return {"count": 1, "particle": particle}


def ring(size, colour, *, life=0.25, alpha=0.8, follow=False, start=0.2) -> Emitter:
    """An expanding ring of light (an air ring off a bowstring, a shock ring)."""
    particle = {
        "type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.4, "lifetime": life,
        "size": [[0, size * start], [1, size]], "color": colour, "alpha": [[0, alpha], [0.6, alpha * 0.5], [1, 0]],
    }
    if follow:
        particle["follow"] = True
    return {"count": 1, "particle": particle}


def bubbles(count, speed, *, size=0.08, life=(0.4, 0.9), direction="aim", spread=40, colour=None, drag=3.0,
            gravity=-0.4, turbulence=0.8, shape=None, film=None, pop=True, follow=False, orbit=None,
            mode="burst", rate=0.0) -> Emitter:
    """Soap bubbles: they drift, wobble and pop with a little splash at the end of their life."""
    particle = {
        "type": "bubble", "lifetime": list(life),
        "size": [[0, size * 0.4], [0.25, size], [1, size * 0.85]],
        "alpha": [[0, 1], [0.85, 1], [1, 0]],
        "speed": list(speed), "direction": direction, "drag": drag, "turbulence": turbulence,
    }
    if spread:
        particle["spread"] = spread
    if gravity:
        particle["gravity"] = gravity
    if colour is not None:
        particle["color"] = colour
    if film is not None:
        particle["thickness"] = film
    if pop:
        particle["on_death"] = f"{FOLDER}/pop"
    if follow:
        particle["follow"] = True
    if orbit is not None:
        particle["orbit"] = {"radius": orbit[0], "speed": orbit[1]}
    emitter: Emitter = {"particle": particle}
    if mode == "stream":
        emitter["mode"] = "stream"
        emitter["rate"] = rate
    else:
        emitter["count"] = count
    if shape is not None:
        emitter["shape"] = shape
    return emitter


def droplets(count, speed, colour, *, size=0.07, life=(0.3, 0.6), direction="aim", spread=45,
             gravity=9.0) -> Emitter:
    """Soap droplets flung out, falling and bouncing."""
    return {
        "count": count,
        "particle": {
            "type": "sprite", "texture": "droplet", "material": "translucent", "lifetime": list(life),
            "size": [[0, size], [1, size * 0.5]], "color": colour, "alpha": [[0, 0.95], [0.8, 0.8], [1, 0]],
            "speed": list(speed), "direction": direction, "spread": spread, "gravity": gravity, "drag": 1.0,
            "collide": True, "bounce": 0.3,
        },
    }


def puff(count, colour, *, size=0.35, life=(0.4, 0.8), speed=(0.3, 1.2), direction="aim", spread=35,
         alpha=0.35, material="translucent", gravity=-0.3) -> Emitter:
    """Soft clouds (foam smoke, mist) that swell and fade."""
    return {
        "count": count,
        "particle": {
            "type": "sprite", "texture": "soft", "material": material, "lifetime": list(life),
            "size": [[0, size * 0.4], [0.4, size], [1, size * 1.5]], "color": colour,
            "alpha": [[0, alpha], [1, 0]], "speed": list(speed), "direction": direction, "spread": spread,
            "drag": 2.5, "gravity": gravity, "turbulence": 0.5, "spin": [-60, 60],
        },
    }


def shell(size, colour, *, life=0.3, alpha=0.5, film=380, pattern="plain", follow=False, start=0.3) -> Emitter:
    """A soap-film shell swelling round the point (a bursting bubble, a shock bubble)."""
    particle = {
        "type": "shell", "lifetime": life, "size": [[0, size * start], [1, size]], "color": colour,
        "alpha": [[0, alpha], [0.6, alpha * 0.6], [1, 0]], "thickness": film, "pattern": pattern,
    }
    if follow:
        particle["follow"] = True
    return {"count": 1, "particle": particle}


def ribbon(colour, width, length, *, alpha=0.75, glow_power=1.3, life=30.0, texture="trail") -> Emitter:
    """A ribbon trailing behind what the effect follows (a projectile)."""
    return {
        "count": 1,
        "particle": {
            "type": "ribbon", "texture": texture, "material": "emissive", "glow": glow_power, "lifetime": life,
            "follow": True, "ribbon": {"length": length, "width": width}, "color": colour, "alpha": alpha,
        },
    }


def flash(colour_curve, size, *, duration=0.12, glow_power=2.0, follow=False, loop=False) -> dict:
    """The effect's screen-space flash: a bright bloom at the point."""
    result = {"color": colour_curve, "size": size, "glow": glow_power, "duration": duration}
    if follow:
        result["follow"] = True
    if loop:
        result["loop"] = True
    return result


def wave(radius, strength, *, duration=0.4, width=0.8, shape="ring_wave") -> dict:
    """A ripple of the air spreading from the point."""
    return {"shape": shape, "radius": [[0, radius * 0.1], [1, radius]],
            "strength": [[0, strength], [0.4, strength * 0.6], [1, 0]], "width": width, "duration": duration}


def stream(emitter: Emitter, rate: float, *, follow: bool = True) -> Emitter:
    """The emitter turned into a stream (for trails and auras), its particles following the source if asked."""
    result = json.loads(json.dumps(emitter))
    result.pop("count", None)
    result["mode"] = "stream"
    result["rate"] = rate
    if follow:
        result["particle"]["follow"] = True
    return result


# ---------------------------------------------------------------------------------------------------------------
# Shared small effects
# ---------------------------------------------------------------------------------------------------------------

def pop() -> Effect:
    """The pop a ranger bubble ends with: a tiny splash of droplets and a glint."""
    return {"emitters": [
        droplets(4, (0.6, 1.4), "#E8F8FF", size=0.04, life=(0.2, 0.4), direction="random", spread=0, gravity=6.0),
        sparks(2, (0.5, 1.0), WHITE_HOT, size=0.05, life=(0.08, 0.14), direction="random", spread=0, glow=1.4),
    ]}


# ---------------------------------------------------------------------------------------------------------------
# Muzzle effects (tinted by the weapon)
# ---------------------------------------------------------------------------------------------------------------

def muzzle_bow() -> Effect:
    """A bowstring let go: a ring of air snapping out, a soft glow, a few bubbles shaken off the string, short
    sparks along the arrow's line."""
    return {
        "emitters": [
            ring(0.55, NEAR_WHITE, life=0.22, alpha=0.65),
            glow(0.35, NEAR_WHITE, life=0.16, alpha=0.6),
            bubbles(7, (0.6, 1.8), size=0.06, life=(0.4, 0.8), spread=55, drag=3.5),
            sparks(10, (5.0, 9.0), [[0, WHITE_HOT], [1, NEAR_WHITE]], size=0.09, spread=14, life=(0.1, 0.22)),
            droplets(5, (1.0, 2.5), "#E8F6FF", size=0.05, spread=70),
        ],
        "flash": flash([[0, argb(WHITE_HOT, 200)], [1, argb(NEAR_WHITE, 0)]], [[0, 0.3], [1, 0.7]],
                       duration=0.1, glow_power=1.4),
    }


def muzzle_crossbow() -> Effect:
    """A crossbow's limbs snapping forward: a hard ring, a puff of foam from the rail, sparks off the latch and a
    burst of bubbles where the bolt leaves."""
    return {
        "emitters": [
            ring(0.7, NEAR_WHITE, life=0.2, alpha=0.8, start=0.15),
            glow(0.45, NEAR_WHITE, life=0.14, alpha=0.75),
            puff(4, "#F4F8FC", size=0.28, life=(0.35, 0.6), speed=(0.6, 1.6), spread=40, alpha=0.3),
            bubbles(10, (1.2, 3.0), size=0.07, life=(0.35, 0.8), spread=35),
            sparks(14, (6.0, 11.0), [[0, WHITE_HOT], [1, NEAR_WHITE]], size=0.1, spread=22, life=(0.1, 0.25)),
            sparks(6, (1.5, 3.0), "#FFE8C0", size=0.06, spread=0, direction="random", gravity=8.0,
                   life=(0.2, 0.4), drag=1.5),
        ],
        "distortions": [wave(0.9, 0.12, duration=0.25, width=0.4)],
        "flash": flash([[0, argb(WHITE_HOT, 230)], [1, argb(NEAR_WHITE, 0)]], [[0, 0.4], [1, 0.9]],
                       duration=0.1, glow_power=1.8),
    }


def muzzle_pistol() -> Effect:
    """A pistol's sharp crack: a star of light at the muzzle, a hot glow, a tight burst of bubble energy forward,
    fast sparks and a fling of soap droplets."""
    return {
        "emitters": [
            {"count": 2, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.4, "lifetime": 0.07,
                "size": [[0, 0.5], [1, 0.2]], "color": WHITE_HOT, "spin": [-90, 90]}},
            glow(0.4, NEAR_WHITE, life=0.1, alpha=1.0, glow_power=2.0),
            bubbles(9, (2.0, 4.5), size=0.06, life=(0.25, 0.6), spread=22, drag=5.0),
            sparks(16, (8.0, 14.0), [[0, WHITE_HOT], [0.5, NEAR_WHITE], [1, "#C8E8FF"]], size=0.08, spread=18,
                   life=(0.08, 0.2), drag=7.0),
            droplets(6, (1.5, 3.5), "#E8F6FF", size=0.045, spread=50),
            puff(2, "#EEF6FF", size=0.2, life=(0.25, 0.45), speed=(0.8, 1.5), spread=15, alpha=0.25),
        ],
        "flash": flash([[0, argb(WHITE_HOT, 255)], [0.4, argb(NEAR_WHITE, 160)], [1, argb(NEAR_WHITE, 0)]],
                       [[0, 0.45], [1, 0.8]], duration=0.08, glow_power=2.2),
    }


def muzzle_rifle() -> Effect:
    """A rifle round: quicker and leaner than a pistol's (it repeats many times a second), a narrow spark jet and
    a short glow."""
    return {
        "emitters": [
            {"count": 1, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.2, "lifetime": 0.06,
                "size": [[0, 0.42], [1, 0.15]], "color": WHITE_HOT, "spin": [-120, 120]}},
            glow(0.32, NEAR_WHITE, life=0.08, alpha=0.95, glow_power=1.8),
            bubbles(5, (2.5, 5.0), size=0.05, life=(0.2, 0.5), spread=16, drag=5.5),
            sparks(10, (9.0, 15.0), [[0, WHITE_HOT], [1, NEAR_WHITE]], size=0.07, spread=12, life=(0.06, 0.16),
                   drag=8.0),
        ],
        "flash": flash([[0, argb(WHITE_HOT, 220)], [1, argb(NEAR_WHITE, 0)]], [[0, 0.35], [1, 0.6]],
                       duration=0.06, glow_power=1.8),
    }


def muzzle_sniper() -> Effect:
    """A sniper's heavy shot: a broad flash, a ring of air rippling out, a long jet of sparks, a cloud of
    bubbles and foam smoke rolling from the muzzle, and the air warping round it."""
    return {
        "emitters": [
            {"count": 3, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.6, "lifetime": 0.1,
                "size": [[0, 0.8], [1, 0.3]], "color": WHITE_HOT, "spin": [-60, 60]}},
            glow(0.8, NEAR_WHITE, life=0.18, alpha=1.0, glow_power=2.2),
            ring(1.4, NEAR_WHITE, life=0.3, alpha=0.7, start=0.1),
            bubbles(18, (2.0, 6.0), size=0.09, life=(0.5, 1.2), spread=30, drag=3.5),
            sparks(28, (12.0, 22.0), [[0, WHITE_HOT], [0.6, NEAR_WHITE], [1, "#BFD8FF"]], size=0.11, spread=10,
                   life=(0.12, 0.3), drag=6.0),
            sparks(10, (2.0, 5.0), NEAR_WHITE, size=0.07, spread=0, direction="random", life=(0.2, 0.4),
                   drag=3.0),
            puff(7, "#EEF4FA", size=0.5, life=(0.6, 1.2), speed=(0.6, 2.4), spread=30, alpha=0.3),
        ],
        "distortions": [wave(2.2, 0.2, duration=0.35, width=0.6),
                        {"shape": "sphere", "radius": [[0, 0.6], [1, 0.2]], "strength": [[0, 0.2], [1, 0]],
                         "duration": 0.18}],
        "flash": flash([[0, argb(WHITE_HOT, 255)], [0.3, argb(NEAR_WHITE, 200)], [1, argb(NEAR_WHITE, 0)]],
                       [[0, 0.8], [1, 1.8]], duration=0.14, glow_power=2.6),
    }


def muzzle_charged() -> Effect:
    """A charged shot let go: a blast of bubble energy on top of the weapon's own muzzle effect, a shell of film
    bursting outward, a storm of sparks, a heavy ring of air and a flash that blooms."""
    return {
        "emitters": [
            shell(1.6, NEAR_WHITE, life=0.32, alpha=0.6, start=0.2),
            glow(1.1, NEAR_WHITE, life=0.25, alpha=1.0, glow_power=2.4),
            ring(2.0, NEAR_WHITE, life=0.35, alpha=0.8, start=0.1),
            bubbles(22, (2.0, 7.0), size=0.1, life=(0.5, 1.3), spread=40, drag=3.0),
            sparks(34, (10.0, 20.0), [[0, WHITE_HOT], [1, NEAR_WHITE]], size=0.13, spread=25, life=(0.15, 0.35)),
            sparks(16, (3.0, 7.0), NEAR_WHITE, size=0.09, spread=0, direction="random", life=(0.25, 0.5),
                   drag=3.0),
        ],
        "distortions": [wave(3.0, 0.25, duration=0.45, width=0.9)],
        "flash": flash([[0, argb(WHITE_HOT, 255)], [0.35, argb(NEAR_WHITE, 220)], [1, argb(NEAR_WHITE, 0)]],
                       [[0, 1.0], [0.3, 2.4], [1, 2.8]], duration=0.22, glow_power=2.8),
        "pulse": {"aberration": 0.25, "vignette": 0.1, "radius": 10, "duration": 0.3},
    }


def muzzle_energy() -> Effect:
    """The extra impulse of energy weapons (epic and above): two rings of light and a ripple, on top of the
    muzzle effect."""
    return {
        "emitters": [
            ring(0.9, NEAR_WHITE, life=0.22, alpha=0.9, start=0.1),
            {"count": 1, "delay": 0.05, "particle": {
                "type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.8, "lifetime": 0.25,
                "size": [[0, 0.1], [1, 1.3]], "color": WHITE_HOT, "alpha": [[0, 0.7], [1, 0]]}},
            sparks(8, (1.0, 2.5), NEAR_WHITE, size=0.08, direction="random", spread=0),
        ],
        "distortions": [wave(1.2, 0.12, duration=0.25, width=0.35, shape="ring")],
    }


def crit() -> Effect:
    """A critical shot: a golden star flare, a ring and gold sparks bursting every way (the critical flash shows
    on the shooter's weapon; the hit shows its own)."""
    return {
        "emitters": [
            {"count": 2, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.6, "lifetime": 0.2,
                "size": [[0, 0.2], [0.3, 0.9], [1, 0]], "color": [[0, WHITE_HOT], [1, "#FFD45A"]],
                "spin": [-200, 200]}},
            ring(1.2, "#FFE48A", life=0.3, alpha=0.9, start=0.1),
            sparks(20, (3.0, 7.0), [[0, WHITE_HOT], [0.5, "#FFE48A"], [1, "#FFB13B"]], size=0.1, spread=0,
                   direction="random", life=(0.2, 0.45), drag=3.5),
        ],
        "flash": flash([[0, "#FFFFF4D0"], [1, "#00FFD45A"]], [[0, 0.5], [1, 1.4]], duration=0.18,
                       glow_power=2.4),
    }


def eject() -> Effect:
    """A spent bubble cartridge or a squirt of soap from the ejection port (aimed out to the side)."""
    return {"emitters": [
        droplets(5, (1.5, 3.0), "#E8F6FF", size=0.05, spread=25, gravity=10.0),
        bubbles(3, (1.0, 2.0), size=0.05, life=(0.3, 0.6), spread=30, gravity=2.0, drag=2.0),
        puff(1, "#F4F8FC", size=0.15, life=(0.2, 0.35), speed=(0.5, 1.0), spread=10, alpha=0.25),
    ]}


def empty() -> Effect:
    """A dry click: a wisp of foam and a couple of sad little bubbles."""
    return {"emitters": [
        puff(2, "#F4F8FC", size=0.12, life=(0.3, 0.5), speed=(0.2, 0.5), spread=40, alpha=0.25),
        bubbles(2, (0.2, 0.6), size=0.04, life=(0.4, 0.7), spread=60, gravity=-0.2),
    ]}


def jam() -> Effect:
    """A jam: foam fizzing out of the action, sputtering sparks."""
    return {"emitters": [
        puff(6, "#F0F4F8", size=0.22, life=(0.6, 1.1), speed=(0.3, 0.9), direction="random", spread=0, alpha=0.4),
        sparks(9, (1.5, 3.5), "#FFD8A0", size=0.06, spread=0, direction="random", gravity=6.0, life=(0.2, 0.45),
               drag=2.0),
        bubbles(6, (0.3, 1.0), size=0.05, life=(0.5, 1.0), direction="random", spread=0),
    ]}


def mode_switch() -> Effect:
    """A fire mode clicking over: a small ring and a glint (tinted)."""
    return {"emitters": [
        ring(0.35, NEAR_WHITE, life=0.18, alpha=0.8, start=0.2),
        sparks(5, (0.8, 1.6), NEAR_WHITE, size=0.05, direction="random", spread=0, life=(0.12, 0.22)),
    ]}


def reload_done() -> Effect:
    """A reload finishing: a glint along the weapon and a few fresh bubbles (tinted)."""
    return {"emitters": [
        glow(0.25, NEAR_WHITE, life=0.2, alpha=0.6),
        sparks(6, (0.4, 1.0), NEAR_WHITE, size=0.06, direction="random", spread=0, life=(0.2, 0.35), drag=2.0),
        bubbles(4, (0.2, 0.7), size=0.045, life=(0.5, 0.9), direction="random", spread=0),
    ]}


def special() -> Effect:
    """A special attack's activation: a swelling shell, a whirl of sparks drawn in and a bright release
    (tinted)."""
    return {
        "emitters": [
            shell(1.4, NEAR_WHITE, life=0.45, alpha=0.55, start=0.1, pattern="hex"),
            {"count": 18, "shape": {"type": "sphere", "radius": 1.4, "surface": True}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.0, "lifetime": 0.3,
                "size": [[0, 0.05], [0.7, 0.12], [1, 0]], "color": WHITE_HOT, "speed": [3.5, 4.5],
                "direction": "outward", "speed_over_life": [[0, -1], [1, -1]], "drag": 0.5}},
            glow(1.0, NEAR_WHITE, life=0.35, alpha=0.9, glow_power=2.2),
            ring(2.4, NEAR_WHITE, life=0.4, alpha=0.8, start=0.1),
            bubbles(16, (1.5, 4.0), size=0.09, life=(0.6, 1.2), direction="random", spread=0),
        ],
        "distortions": [wave(3.0, 0.2, duration=0.5, width=1.0)],
        "flash": flash([[0, argb(WHITE_HOT, 255)], [1, argb(NEAR_WHITE, 0)]], [[0, 0.8], [1, 2.2]],
                       duration=0.25, glow_power=2.4),
        "pulse": {"aberration": 0.3, "vignette": 0.15, "radius": 12, "duration": 0.35},
    }


def equip() -> Effect:
    """A ranger weapon drawn: a ring and a spiral of motes round the hand (tinted by rarity)."""
    return {"emitters": [
        ring(0.6, NEAR_WHITE, life=0.3, alpha=0.6, start=0.2),
        {"count": 10, "particle": {
            "type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.5, "lifetime": [0.4, 0.6],
            "size": [[0, 0.06], [1, 0]], "color": NEAR_WHITE, "orbit": {"radius": 0.35, "speed": 360},
            "speed": [0.3, 0.6], "direction": [0, 1, 0], "spread": 20}},
    ]}


# ---------------------------------------------------------------------------------------------------------------
# Charging (tinted by the weapon), attached to the weapon's muzzle while the shot charges
# ---------------------------------------------------------------------------------------------------------------

def charge(stage: int) -> Effect:
    """Charge build-up, stage 1..3: the weapon glows (1), bubbles start circling it (2), sparks race round and the
    air shimmers (3). Each stage replaces the last as the charge grows."""
    emitters = [{
        "mode": "stream", "rate": 3 + 2 * stage,
        "particle": {
            "type": "sprite", "texture": "soft", "material": "emissive", "glow": 1.2 + 0.4 * stage,
            "lifetime": 0.5, "size": [[0, 0.25 + 0.1 * stage], [1, 0.35 + 0.12 * stage]], "color": NEAR_WHITE,
            "alpha": [[0, 0], [0.5, 0.18 + 0.08 * stage], [1, 0]], "follow": True,
        },
    }, {
        "mode": "stream", "rate": 4 + 6 * stage,
        "shape": {"type": "sphere", "radius": 0.5 + 0.1 * stage, "surface": True},
        "particle": {
            "type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.6, "lifetime": [0.25, 0.4],
            "size": [[0, 0.03], [0.6, 0.06 + 0.02 * stage], [1, 0]], "color": WHITE_HOT,
            "speed": [1.2 + 0.3 * stage, 1.8 + 0.4 * stage], "direction": "outward",
            "speed_over_life": [[0, -1], [1, -1]], "follow": True,
        },
    }]
    if stage >= 2:
        emitters.append(bubbles(0, (0.0, 0.1), size=0.05 + 0.015 * stage, life=(0.8, 1.2), direction="random",
                                spread=0, drag=1.0, gravity=0.0, turbulence=0.2, follow=True,
                                orbit=(0.3 + 0.08 * stage, 220 + 80 * stage), mode="stream", rate=3 * stage))
    if stage >= 3:
        emitters.append(sparks(0, (0.0, 0.2), WHITE_HOT, size=0.07, life=(0.3, 0.5), direction="random",
                               spread=0, drag=0.5, mode="stream", rate=14, follow=True))
        emitters[-1]["particle"]["orbit"] = {"radius": 0.42, "speed": -480}
    effect: Effect = {"emitters": emitters}
    if stage >= 3:
        effect["distortions"] = [{"shape": "sphere", "radius": 0.45, "strength": 0.06, "duration": 0.6,
                                  "noise": 0.6, "follow": True, "loop": True}]
    return effect


def charge_full() -> Effect:
    """Fully charged: a ring snaps out, a burst of sparks and bubbles and a bright flash, so it is unmissable."""
    return {
        "emitters": [
            ring(1.0, NEAR_WHITE, life=0.28, alpha=0.95, start=0.1),
            sparks(18, (2.5, 5.0), WHITE_HOT, size=0.09, direction="random", spread=0, life=(0.2, 0.4)),
            bubbles(8, (0.8, 2.0), size=0.07, life=(0.5, 0.9), direction="random", spread=0),
            glow(0.6, NEAR_WHITE, life=0.22, alpha=1.0, glow_power=2.4),
        ],
        "flash": flash([[0, argb(WHITE_HOT, 255)], [1, argb(NEAR_WHITE, 0)]], [[0, 0.4], [1, 1.0]],
                       duration=0.15, glow_power=2.4),
    }


def draw_full() -> Effect:
    """A bow at full draw: a glint at the arrow's head and a slow shimmer of motes off the string (attached)."""
    return {"emitters": [
        {"mode": "stream", "rate": 6, "particle": {
            "type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.8, "lifetime": [0.3, 0.5],
            "size": [[0, 0.04], [0.5, 0.1], [1, 0]], "color": WHITE_HOT, "spin": [-180, 180], "follow": True}},
        {"mode": "stream", "rate": 5, "shape": {"type": "sphere", "radius": 0.2}, "particle": {
            "type": "sprite", "texture": "soft", "material": "emissive", "glow": 1.3, "lifetime": [0.4, 0.7],
            "size": [[0, 0.05], [1, 0.02]], "color": NEAR_WHITE, "speed": [0.1, 0.3], "direction": "random",
            "follow": True}},
    ]}


def charge_cancel() -> Effect:
    """A charge let go without a shot: the gathered light fizzles out in a wisp."""
    return {"emitters": [
        puff(3, "#F4F8FC", size=0.18, life=(0.3, 0.5), speed=(0.2, 0.6), direction="random", spread=0,
             alpha=0.3),
        sparks(6, (0.5, 1.5), NEAR_WHITE, size=0.05, direction="random", spread=0, gravity=3.0, life=(0.2, 0.4)),
    ]}


# ---------------------------------------------------------------------------------------------------------------
# Trails (attached to projectiles), by style
# ---------------------------------------------------------------------------------------------------------------

def trail(style: str) -> Effect:
    """The trail a projectile of a style draws behind it."""
    p = PALETTES[style]
    builders: dict[str, Callable[[Palette], list[Emitter]]] = {
        "foam": lambda c: [
            ribbon(c.main, 0.1, 12, alpha=0.55, glow_power=1.0),
            stream(puff(1, c.hot, size=0.14, life=(0.4, 0.7), speed=(0.05, 0.2), direction="random", spread=0,
                        alpha=0.35), 22, follow=False),
            bubbles(0, (0.05, 0.3), size=0.05, life=(0.4, 0.8), direction="random", spread=0, mode="stream",
                    rate=10),
        ],
        "bolt": lambda c: [
            ribbon(c.main, 0.08, 10, alpha=0.6, glow_power=1.1),
            stream(sparks(1, (0.1, 0.4), c.hot, size=0.05, direction="random", spread=0, life=(0.15, 0.3)), 16,
                   follow=False),
        ],
        "bubble": lambda c: [
            ribbon(c.main, 0.12, 14, alpha=0.65),
            bubbles(0, (0.1, 0.4), size=0.06, life=(0.5, 0.9), direction="random", spread=0, mode="stream",
                    rate=16, film=c.film),
        ],
        "pearl": lambda c: [
            ribbon(c.hot, 0.07, 32, alpha=0.9, glow_power=1.8),
            ribbon(c.main, 0.22, 20, alpha=0.35, glow_power=1.0),
            stream(sparks(1, (0.05, 0.2), c.hot, size=0.05, direction="random", spread=0, life=(0.3, 0.6),
                          drag=1.0), 30, follow=False),
            bubbles(0, (0.05, 0.2), size=0.04, life=(0.6, 1.0), direction="random", spread=0, mode="stream",
                    rate=8, film=c.film),
        ],
        "frost": lambda c: [
            ribbon(c.main, 0.12, 16, alpha=0.7, glow_power=1.4),
            {"mode": "stream", "rate": 18, "shape": {"type": "sphere", "radius": 0.08}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.4, "lifetime": [0.5, 0.9],
                "size": [[0, 0.09], [1, 0.02]], "color": [[0, c.hot], [1, c.main]], "speed": [0.2, 0.8],
                "direction": "random", "gravity": 3.0, "drag": 1.5, "spin": [-90, 90]}},
            stream(puff(1, c.hot, size=0.16, life=(0.5, 0.8), speed=(0.05, 0.15), direction="random", spread=0,
                        alpha=0.25, gravity=0.6), 8, follow=False),
        ],
        "ember": lambda c: [
            ribbon([[0, c.hot], [1, c.main]], 0.14, 16, alpha=0.8, glow_power=1.8),
            {"mode": "stream", "rate": 26, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.0, "lifetime": [0.3, 0.6],
                "size": [[0, 0.1], [1, 0]], "color": [[0, c.hot], [0.5, c.main], [1, c.dark]],
                "speed": [0.3, 1.2], "direction": "random", "gravity": -1.5, "drag": 1.5, "turbulence": 1.2}},
            stream(puff(1, "#5A3A30", size=0.16, life=(0.5, 0.9), speed=(0.1, 0.3), direction=[0, 1, 0], spread=20,
                        alpha=0.25, gravity=-0.6), 7, follow=False),
        ],
        "venom": lambda c: [
            ribbon([[0, c.main], [1, c.dark]], 0.12, 14, alpha=0.65, glow_power=1.3),
            bubbles(0, (0.05, 0.2), size=0.06, life=(0.6, 1.1), direction="random", spread=0, mode="stream",
                    rate=12, colour=c.main, film=c.film, gravity=1.0),
            stream(droplets(1, (0.1, 0.4), c.main, size=0.05, life=(0.4, 0.7), direction="random", spread=0,
                            gravity=8.0), 10, follow=False),
        ],
        "electric": lambda c: [
            ribbon(c.hot, 0.05, 12, alpha=0.95, glow_power=2.2),
            ribbon(c.main, 0.18, 10, alpha=0.3, glow_power=1.2),
            {"mode": "stream", "rate": 30, "shape": {"type": "sphere", "radius": 0.15}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.2, "lifetime": [0.05, 0.12],
                "size": [[0, 0.14], [1, 0.04]], "color": [[0, c.hot], [1, c.main]], "speed": [2.0, 5.0],
                "direction": "random", "drag": 8.0, "spin": [-720, 720]}},
        ],
        "abyssal": lambda c: [
            ribbon([[0, c.hot], [1, c.main]], 0.14, 18, alpha=0.7, glow_power=1.5),
            stream(puff(1, c.dark, size=0.22, life=(0.5, 0.9), speed=(0.05, 0.2), direction="random", spread=0,
                        alpha=0.5, gravity=0.0), 14, follow=False),
            {"mode": "stream", "rate": 12, "particle": {
                "type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.4, "lifetime": 0.35,
                "size": [[0, 0.05], [1, 0.35]], "color": "#40E8D8", "alpha": [[0, 0.6], [1, 0]]}},
        ],
        "celestial": lambda c: [
            ribbon([[0, c.hot], [1, c.main]], 0.12, 22, alpha=0.8, glow_power=1.8),
            {"mode": "stream", "rate": 20, "shape": {"type": "sphere", "radius": 0.12}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.2, "lifetime": [0.5, 1.0],
                "size": [[0, 0.0], [0.2, 0.14], [1, 0]], "color": [[0, c.hot], [1, c.main]], "speed": [0.05, 0.3],
                "direction": "random", "spin": [-120, 120], "gravity": 0.6}},
        ],
        "rainbow": lambda c: [
            ribbon(RAINBOW, 0.14, 24, alpha=0.75, glow_power=1.6),
            bubbles(0, (0.1, 0.3), size=0.06, life=(0.6, 1.0), direction="random", spread=0, mode="stream",
                    rate=14, film=c.film),
            stream(sparks(1, (0.1, 0.4), RAINBOW, size=0.06, direction="random", spread=0, life=(0.3, 0.6),
                          drag=1.5), 18, follow=False),
        ],
        "draconic": lambda c: [
            ribbon([[0, c.hot], [0.5, c.main], [1, c.dark]], 0.22, 22, alpha=0.85, glow_power=2.0),
            {"mode": "stream", "rate": 40, "shape": {"type": "sphere", "radius": 0.2}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.2, "lifetime": [0.3, 0.7],
                "size": [[0, 0.16], [1, 0]], "color": [[0, c.hot], [0.5, c.main], [1, c.dark]],
                "speed": [0.5, 2.0], "direction": "random", "gravity": -2.0, "drag": 2.0, "turbulence": 1.5}},
            stream(puff(1, "#3A1A18", size=0.3, life=(0.6, 1.1), speed=(0.1, 0.4), direction=[0, 1, 0], spread=25,
                        alpha=0.3, gravity=-0.8), 10, follow=False),
        ],
        "chain": lambda c: [
            ribbon(c.hot, 0.04, 20, alpha=0.95, glow_power=2.0),
            {"mode": "stream", "rate": 22, "particle": {
                "type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.8, "lifetime": 0.4,
                "size": [[0, 0.12], [1, 0.08]], "color": [[0, c.hot], [1, c.main]], "alpha": [[0, 0.9], [1, 0]],
                "spin": [-30, 30]}},
        ],
        "phantom": lambda c: [
            ribbon(c.main, 0.16, 20, alpha=0.4, glow_power=1.2),
            stream(puff(1, c.hot, size=0.2, life=(0.4, 0.7), speed=(0.02, 0.1), direction="random", spread=0,
                        alpha=0.22, material="emissive", gravity=0.0), 18, follow=False),
        ],
        "gravity": lambda c: [
            ribbon([[0, c.hot], [1, c.main]], 0.1, 14, alpha=0.7),
            {"mode": "stream", "rate": 16, "particle": {
                "type": "sprite", "texture": "soft", "material": "emissive", "glow": 1.4, "lifetime": 0.6,
                "size": [[0, 0.04], [1, 0.04]], "color": c.hot, "orbit": {"radius": 0.25, "speed": 540},
                "follow": True}},
            {"mode": "stream", "rate": 4, "particle": {
                "type": "sprite", "texture": "soft", "material": "translucent", "lifetime": 0.5,
                "size": [[0, 0.35], [1, 0.1]], "color": c.dark, "alpha": [[0, 0.4], [1, 0]], "follow": True}},
        ],
        "homing": lambda c: [
            ribbon([[0, c.hot], [1, c.main]], 0.1, 24, alpha=0.75, glow_power=1.5),
            stream(sparks(1, (0.05, 0.2), c.hot, size=0.05, direction="random", spread=0, life=(0.2, 0.4)), 14,
                   follow=False),
        ],
        "sticky": lambda c: [
            ribbon(c.main, 0.1, 10, alpha=0.6),
            stream(droplets(1, (0.1, 0.3), c.main, size=0.06, life=(0.4, 0.7), direction="random", spread=0,
                            gravity=7.0), 14, follow=False),
        ],
        "explosive": lambda c: [
            ribbon([[0, c.hot], [1, c.main]], 0.12, 12, alpha=0.75, glow_power=1.7),
            {"mode": "stream", "rate": 20, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.0, "lifetime": [0.2, 0.4],
                "size": [[0, 0.08], [1, 0]], "color": [[0, c.hot], [1, c.main]], "speed": [0.3, 1.0],
                "direction": "random", "drag": 2.0}},
            stream(puff(1, "#4A4038", size=0.16, life=(0.4, 0.7), speed=(0.05, 0.2), direction="random", spread=0,
                        alpha=0.3), 10, follow=False),
        ],
        "rail": lambda c: [
            ribbon(c.hot, 0.08, 32, alpha=1.0, glow_power=2.6, life=1.2),
            ribbon(c.main, 0.3, 32, alpha=0.35, glow_power=1.4, life=1.2),
            {"mode": "stream", "rate": 50, "shape": {"type": "ring", "radius": 0.25, "axis": [0, 0, 1]},
             "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.0, "lifetime": [0.3, 0.6],
                "size": [[0, 0.06], [1, 0]], "color": c.hot, "speed": [0.1, 0.4], "direction": "outward",
                "drag": 2.0}},
            bubbles(0, (0.05, 0.2), size=0.07, life=(0.8, 1.4), direction="random", spread=0, mode="stream",
                    rate=24, film=c.film),
        ],
        "singularity": lambda c: [
            ribbon([[0, c.hot], [1, c.main]], 0.16, 20, alpha=0.8, glow_power=1.8),
            {"mode": "stream", "rate": 20, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.0, "lifetime": 0.5,
                "size": [[0, 0.07], [1, 0.02]], "color": RAINBOW, "orbit": {"radius": 0.35, "speed": 720},
                "follow": True}},
            {"mode": "stream", "rate": 6, "particle": {
                "type": "sprite", "texture": "soft", "material": "translucent", "lifetime": 0.4,
                "size": [[0, 0.3], [1, 0.12]], "color": c.dark, "alpha": [[0, 0.6], [1, 0]], "follow": True}},
        ],
        "tidal": lambda c: [
            ribbon([[0, c.hot], [0.3, c.main], [1, "#7A4BFF"]], 0.26, 28, alpha=0.85, glow_power=1.8),
            ribbon([[0, c.main], [1, c.dark]], 0.5, 20, alpha=0.3, glow_power=1.2),
            {"mode": "stream", "rate": 26, "particle": {
                "type": "sprite", "texture": "droplet", "material": "translucent", "lifetime": [0.4, 0.7],
                "size": [[0, 0.1], [1, 0.05]], "color": [[0, c.hot], [1, c.main]], "alpha": [[0, 0.9], [1, 0]],
                "orbit": {"radius": 0.4, "speed": 900}, "speed": [0.2, 0.6], "direction": "random",
                "gravity": 3.0}},
            bubbles(0, (0.1, 0.6), size=0.1, life=(0.6, 1.1), direction="random", spread=0, mode="stream",
                    rate=22, film=c.film),
            stream(puff(1, "#F4FBFF", size=0.3, life=(0.6, 1.0), speed=(0.05, 0.3), direction="random", spread=0,
                        alpha=0.4, gravity=0.0), 10, follow=False),
        ],
        # Gate of a Thousand Bubbles: a lance's narrow blue line; a prism's colour-cycling wake; an abyssal
        # sphere's dark swirl; a foam bomb's shedding foam; a homing bubble's rainbow; a cluster's split strands.
        "gate_lance": lambda c: [
            ribbon([[0, c.hot], [0.2, c.main], [1, c.dark]], 0.06, 30, alpha=0.9, glow_power=2.0),
            stream(sparks(1, (0.05, 0.2), c.main, size=0.04, direction="random", spread=0, life=(0.15, 0.3)), 10,
                   follow=False),
        ],
        "gate_prism": lambda c: [
            ribbon(RAINBOW, 0.2, 18, alpha=0.7, glow_power=1.6),
            ribbon([[0, c.hot], [1, c.main]], 0.08, 14, alpha=0.8, glow_power=1.8),
            _orbit_stream(RAINBOW, 0.3, 540, 10, texture="ring", size=0.12),
        ],
        "gate_abyss": lambda c: [
            ribbon([[0, "#B46BFF"], [1, c.dark]], 0.18, 20, alpha=0.75, glow_power=1.4),
            stream(puff(1, c.dark, size=0.26, life=(0.5, 0.9), speed=(0.05, 0.2), direction="random", spread=0,
                        alpha=0.5, gravity=0.0), 12, follow=False),
            _orbit_stream("#46F0E0", 0.22, -720, 12, size=0.05),
        ],
        "gate_foam": lambda c: [
            ribbon([[0, c.hot], [1, c.dark]], 0.14, 12, alpha=0.5, glow_power=1.0),
            stream(puff(1, c.hot, size=0.22, life=(0.5, 0.9), speed=(0.05, 0.3), direction="random", spread=0,
                        alpha=0.45), 20, follow=False),
            bubbles(0, (0.1, 0.5), size=0.06, life=(0.5, 0.9), direction="random", spread=0, mode="stream",
                    rate=14, film=c.film),
        ],
        "gate_homing": lambda c: [
            ribbon(RAINBOW, 0.12, 30, alpha=0.8, glow_power=1.8),
            _orbit_stream([[0, c.hot], [1, "#FF9FE0"]], 0.16, 900, 10, size=0.05),
            _linger(RAINBOW, 10, (0.6, 1.0), size=0.05),
        ],
        "gate_cluster": lambda c: [
            ribbon([[0, c.hot], [1, c.main]], 0.1, 16, alpha=0.7, glow_power=1.5),
            _orbit_stream("#FFD45A", 0.14, 540, 8, size=0.05),
            _orbit_stream(c.main, 0.14, -540, 8, size=0.05),
        ],
        # Divine Tidebreaker's arrows: a tide arrow's thin rainbow line in a sheath of bubbles; a prismatic tide's
        # rainbow shell shedding bubbles; an abyssal pierce's narrow dark line round a bright energy thread.
        "tide_arrow": lambda c: [
            ribbon(RAINBOW, 0.05, 26, alpha=0.75, glow_power=1.6),
            ribbon([[0, c.hot], [1, c.main]], 0.1, 14, alpha=0.5, glow_power=1.0),
            bubbles(0, (0.05, 0.3), size=0.04, life=(0.3, 0.6), direction="random", spread=0, mode="stream",
                    rate=14, film=c.film),
        ],
        "prismatic_tide": lambda c: [
            ribbon(RAINBOW, 0.22, 20, alpha=0.65, glow_power=1.5),
            ribbon([[0, c.hot], [1, c.main]], 0.08, 14, alpha=0.8, glow_power=1.8),
            bubbles(0, (0.1, 0.5), size=0.07, life=(0.5, 0.9), direction="random", spread=0, mode="stream",
                    rate=16, film=c.film),
        ],
        "abyssal_pierce": lambda c: [
            ribbon([[0, c.hot], [0.3, c.main], [1, c.dark]], 0.05, 32, alpha=0.95, glow_power=2.2),
            stream(puff(1, c.dark, size=0.22, life=(0.4, 0.7), speed=(0.05, 0.2), direction="random", spread=0,
                        alpha=0.45, gravity=0.0), 12, follow=False),
        ],
        "time": lambda c: [
            ribbon([[0, c.hot], [1, c.dark]], 0.1, 18, alpha=0.75, glow_power=1.6),
            {"mode": "stream", "rate": 8, "particle": {
                "type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.6, "lifetime": 0.6,
                "size": [[0, 0.3], [1, 0.05]], "color": c.main, "alpha": [[0, 0.7], [1, 0]]}},
        ],
    }
    return {"emitters": builders[style](p)}


TRAIL_STYLES = ["foam", "bolt", "bubble", "pearl", "frost", "ember", "venom", "electric", "abyssal", "celestial",
                "rainbow", "draconic", "chain", "phantom", "gravity", "homing", "sticky", "explosive", "rail",
                "singularity", "time", "tidal", "gate_lance", "gate_prism", "gate_abyss", "gate_foam", "gate_homing",
                "gate_cluster", "tide_arrow", "prismatic_tide", "abyssal_pierce"]


# ---------------------------------------------------------------------------------------------------------------
# Hits, by style
# ---------------------------------------------------------------------------------------------------------------

def hit(style: str) -> Effect:
    """What a projectile of a style does where it strikes (aimed back along the way it came)."""
    c = PALETTES[style]
    if style in ("foam", "bolt"):
        return {"emitters": [
            puff(8, c.hot, size=0.35, life=(0.4, 0.8), speed=(0.8, 2.0), direction="random", spread=0, alpha=0.45),
            ring(1.0, c.main, life=0.3, alpha=0.6),
            bubbles(8, (0.8, 2.5), size=0.07, direction="random", spread=0),
            droplets(10, (1.5, 3.5), c.main, spread=60),
        ], "distortions": [wave(1.2, 0.1, duration=0.3, width=0.5)]}
    if style == "bubble":
        return {"emitters": [
            shell(0.8, c.hot, life=0.18, alpha=0.6, film=c.film),
            bubbles(12, (1.0, 3.0), size=0.08, direction="random", spread=0, film=c.film),
            droplets(10, (2.0, 4.0), c.hot, spread=70),
            sparks(10, (3.0, 6.0), c.hot, size=0.07, direction="aim", spread=60, life=(0.1, 0.25)),
        ], "flash": flash([[0, argb(c.hot, 200)], [1, argb(c.main, 0)]], [[0, 0.3], [1, 0.8]], duration=0.1)}
    if style == "pearl":
        return {"emitters": [
            shell(1.4, c.hot, life=0.25, alpha=0.7, film=c.film, start=0.1),
            ring(2.2, c.main, life=0.35, alpha=0.8, start=0.1),
            sparks(30, (6.0, 12.0), [[0, c.hot], [1, c.main]], size=0.1, direction="aim", spread=70,
                   life=(0.15, 0.35)),
            droplets(16, (2.5, 5.0), c.hot, spread=80),
            puff(6, "#E8ECF4", size=0.5, life=(0.6, 1.0), speed=(1.0, 2.5), direction="random", spread=0,
                 alpha=0.35),
        ], "distortions": [wave(2.5, 0.22, duration=0.4, width=0.8)],
            "flash": flash([[0, argb(c.hot, 255)], [1, argb(c.main, 0)]], [[0, 0.6], [1, 1.6]], duration=0.15),
            "shake": {"strength": 0.15, "radius": 8, "duration": 0.25}}
    if style == "frost":
        return {"emitters": [
            {"count": 22, "shape": {"type": "sphere", "radius": 0.2}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.6, "lifetime": [0.5, 1.0],
                "size": [[0, 0.16], [1, 0.03]], "color": [[0, c.hot], [1, c.main]], "speed": [2.0, 5.0],
                "direction": "outward", "gravity": 6.0, "drag": 2.0, "spin": [-300, 300], "collide": True,
                "bounce": 0.4}},
            puff(10, c.hot, size=0.55, life=(0.8, 1.4), speed=(0.5, 1.5), direction="random", spread=0,
                 alpha=0.4, gravity=0.3),
            ring(2.6, c.main, life=0.4, alpha=0.8, start=0.1),
            shell(1.8, c.hot, life=0.35, alpha=0.4, film=c.film, pattern="hex"),
        ], "distortions": [wave(2.6, 0.15, duration=0.45, width=0.9)],
            "flash": flash([[0, argb(c.hot, 230)], [1, argb(c.main, 0)]], [[0, 0.5], [1, 1.6]], duration=0.18)}
    if style == "ember":
        return {"emitters": [
            {"count": 26, "shape": {"type": "sphere", "radius": 0.2}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.2, "lifetime": [0.4, 0.9],
                "size": [[0, 0.16], [1, 0]], "color": [[0, c.hot], [0.4, c.main], [1, c.dark]],
                "speed": [2.0, 6.0], "direction": "outward", "gravity": -1.5, "drag": 2.5, "turbulence": 1.5}},
            glow(1.6, c.main, life=0.3, alpha=0.9, glow_power=2.4),
            shell(1.6, c.hot, life=0.25, alpha=0.5, film=c.film),
            puff(8, "#4A2A20", size=0.45, life=(0.8, 1.4), speed=(0.5, 1.5), direction=[0, 1, 0], spread=50,
                 alpha=0.35, gravity=-0.8),
            bubbles(8, (1.0, 2.5), size=0.07, direction="random", spread=0, colour=c.hot, film=c.film),
        ], "distortions": [{"shape": "sphere", "radius": [[0, 1.6], [1, 0.4]], "strength": [[0, 0.18], [1, 0]],
                            "duration": 0.5, "noise": 0.5}],
            "flash": flash([[0, argb(c.hot, 255)], [0.4, argb(c.main, 200)], [1, argb(c.dark, 0)]],
                           [[0, 0.6], [1, 2.0]], duration=0.2, glow_power=2.4)}
    if style == "venom":
        return {"emitters": [
            puff(12, c.main, size=0.55, life=(0.9, 1.6), speed=(0.3, 1.2), direction="random", spread=0,
                 alpha=0.35, gravity=0.0),
            bubbles(14, (0.6, 2.0), size=0.08, direction="random", spread=0, colour=c.main, film=c.film,
                    gravity=0.3),
            droplets(12, (1.5, 3.5), c.main, spread=80),
            ring(1.4, c.dark, life=0.35, alpha=0.6),
        ], "flash": flash([[0, argb(c.hot, 180)], [1, argb(c.main, 0)]], [[0, 0.4], [1, 1.0]], duration=0.14)}
    if style == "electric":
        return {"emitters": [
            {"count": 24, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.6, "lifetime": [0.05, 0.15],
                "size": [[0, 0.3], [1, 0.05]], "color": [[0, c.hot], [1, c.main]], "speed": [4.0, 10.0],
                "direction": "random", "drag": 10.0, "spin": [-900, 900]}},
            glow(1.2, c.main, life=0.15, alpha=1.0, glow_power=2.6),
            ring(1.8, c.hot, life=0.2, alpha=0.9, start=0.1),
            sparks(10, (1.0, 3.0), c.hot, size=0.06, direction="random", spread=0, gravity=4.0, life=(0.3, 0.6)),
        ], "flash": flash([[0, argb(c.hot, 255)], [0.3, argb(c.main, 230)], [1, argb(c.main, 0)]],
                          [[0, 0.8], [1, 1.6]], duration=0.12, glow_power=2.8),
            "pulse": {"aberration": 0.2, "radius": 6, "duration": 0.2}}
    if style == "rainbow":
        return {"emitters": [
            ring(3.0, RAINBOW, life=0.45, alpha=0.9, start=0.05),
            shell(2.2, WHITE_HOT, life=0.35, alpha=0.55, film=c.film),
            sparks(30, (3.0, 8.0), RAINBOW, size=0.1, direction="random", spread=0, life=(0.3, 0.6)),
            bubbles(16, (1.0, 3.5), size=0.09, direction="random", spread=0, film=c.film),
        ], "distortions": [wave(3.2, 0.2, duration=0.5, width=1.0)],
            "flash": flash([[0, "#FFFFFFFF"], [0.3, "#C0FFC4E0"], [1, "#00A0C0FF"]], [[0, 0.6], [1, 2.0]],
                           duration=0.2)}
    if style == "abyssal":
        return {"emitters": [
            {"count": 1, "particle": {
                "type": "sprite", "texture": "soft", "material": "translucent", "lifetime": 0.6,
                "size": [[0, 0.2], [0.3, 1.4], [1, 0.1]], "color": c.dark, "alpha": [[0, 0.8], [1, 0]]}},
            {"count": 20, "shape": {"type": "sphere", "radius": 1.6, "surface": True}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.0, "lifetime": 0.4,
                "size": [[0, 0.04], [1, 0.12]], "color": [[0, c.main], [1, c.hot]], "speed": [3.5, 4.5],
                "direction": "outward", "speed_over_life": [[0, -1], [1, -1]]}},
            ring(1.8, "#40E8D8", life=0.4, alpha=0.7),
        ], "distortions": [{"shape": "sphere", "radius": [[0, 0.4], [0.3, 1.5], [1, 0.2]],
                            "strength": [[0, 0.35], [1, 0]], "duration": 0.6, "noise": 0.7}]}
    if style == "celestial":
        return {"emitters": [
            {"count": 3, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.6, "lifetime": 0.3,
                "size": [[0, 0.2], [0.3, 1.2], [1, 0]], "color": [[0, c.hot], [1, c.main]],
                "spin": [-120, 120]}},
            sparks(26, (2.0, 6.0), [[0, c.hot], [1, c.main]], size=0.12, direction="random", spread=0,
                   life=(0.4, 0.8), gravity=1.0, drag=2.0),
            ring(2.0, c.main, life=0.4, alpha=0.8),
        ], "flash": flash([[0, argb(c.hot, 255)], [1, argb(c.main, 0)]], [[0, 0.6], [1, 1.8]], duration=0.2,
                          glow_power=2.6)}
    if style == "explosive":
        return {"emitters": [
            glow(2.6, c.main, life=0.3, alpha=1.0, glow_power=2.6),
            shell(3.0, c.hot, life=0.3, alpha=0.6, film=c.film, start=0.1),
            {"count": 36, "shape": {"type": "sphere", "radius": 0.3}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.2, "lifetime": [0.4, 0.9],
                "size": [[0, 0.18], [1, 0]], "color": [[0, c.hot], [0.5, c.main], [1, c.dark]],
                "speed": [4.0, 10.0], "direction": "outward", "gravity": 4.0, "drag": 2.0, "collide": True,
                "bounce": 0.3}},
            puff(16, "#F0ECE8", size=0.9, life=(0.9, 1.6), speed=(1.0, 3.0), direction="random", spread=0,
                 alpha=0.45, gravity=-0.4),
            bubbles(20, (2.0, 5.0), size=0.1, direction="random", spread=0, film=c.film),
        ], "distortions": [wave(4.0, 0.3, duration=0.5, width=1.2),
                           {"shape": "sphere", "radius": [[0, 2.5], [1, 0.5]], "strength": [[0, 0.25], [1, 0]],
                            "duration": 0.35}],
            "flash": flash([[0, argb(WHITE_HOT, 255)], [0.3, argb(c.main, 220)], [1, argb(c.dark, 0)]],
                           [[0, 1.0], [1, 3.0]], duration=0.25, glow_power=2.8),
            "shake": {"strength": 0.35, "radius": 14, "duration": 0.4},
            "fov": {"amount": 2.5, "radius": 10, "duration": 0.3}}
    if style == "gravity":
        return {"emitters": [
            {"count": 28, "shape": {"type": "sphere", "radius": 2.5, "surface": True}, "particle": {
                "type": "sprite", "texture": "soft", "material": "emissive", "glow": 1.6, "lifetime": 0.6,
                "size": [[0, 0.12], [1, 0.03]], "color": [[0, c.hot], [1, c.main]], "speed": [4.0, 4.5],
                "direction": "outward", "speed_over_life": [[0, -1], [1, -1]]}},
            ring(2.5, c.main, life=0.6, alpha=0.7, start=1.0),
        ], "distortions": [{"shape": "sphere", "radius": [[0, 2.0], [1, 0.3]], "strength": [[0, 0.1], [0.7, 0.3],
                                                                                         [1, 0]],
                            "duration": 0.7, "noise": 0.4}]}
    if style == "draconic":
        return {"emitters": [
            glow(2.8, c.main, life=0.35, alpha=1.0, glow_power=2.8),
            {"count": 44, "shape": {"type": "sphere", "radius": 0.4}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.4, "lifetime": [0.5, 1.1],
                "size": [[0, 0.22], [1, 0]], "color": [[0, c.hot], [0.4, c.main], [1, c.dark]],
                "speed": [3.0, 9.0], "direction": "outward", "gravity": -1.0, "drag": 2.0, "turbulence": 1.5}},
            ring(3.6, c.hot, life=0.45, alpha=0.9, start=0.05),
            puff(14, "#3A1A18", size=0.9, life=(1.0, 1.8), speed=(0.8, 2.5), direction="random", spread=0,
                 alpha=0.45, gravity=-0.8),
        ], "distortions": [wave(4.0, 0.3, duration=0.55, width=1.2)],
            "flash": flash([[0, argb(c.hot, 255)], [0.3, argb(c.main, 230)], [1, argb(c.dark, 0)]],
                           [[0, 1.2], [1, 3.2]], duration=0.28, glow_power=3.0),
            "shake": {"strength": 0.4, "radius": 16, "duration": 0.45},
            "pulse": {"aberration": 0.35, "vignette": 0.15, "radius": 12, "duration": 0.35}}
    if style == "chain":
        return {"emitters": [
            ring(1.2, c.hot, life=0.25, alpha=0.9),
            sparks(16, (3.0, 7.0), [[0, c.hot], [1, c.main]], size=0.09, direction="random", spread=0,
                   life=(0.15, 0.3)),
        ], "flash": flash([[0, argb(c.hot, 220)], [1, argb(c.main, 0)]], [[0, 0.4], [1, 1.0]], duration=0.12)}
    if style == "phantom":
        return {"emitters": [
            puff(8, c.hot, size=0.45, life=(0.5, 0.9), speed=(0.5, 1.5), direction="aim", spread=50, alpha=0.3,
                 material="emissive", gravity=0.0),
            ring(1.4, c.main, life=0.3, alpha=0.6),
        ]}
    if style == "sticky":
        return {"emitters": [
            droplets(14, (1.0, 3.0), c.main, spread=90),
            bubbles(6, (0.5, 1.5), size=0.07, direction="random", spread=0, colour=c.main, film=c.film),
        ]}
    if style == "homing":
        return {"emitters": [
            sparks(14, (2.0, 5.0), [[0, c.hot], [1, c.main]], size=0.08, direction="random", spread=0),
            ring(1.0, c.main, life=0.25, alpha=0.7),
            bubbles(6, (0.8, 2.0), size=0.06, direction="random", spread=0, film=c.film),
        ]}
    if style == "rail":
        return {"emitters": [
            shell(1.2, c.hot, life=0.2, alpha=0.6, film=c.film),
            sparks(24, (5.0, 10.0), [[0, c.hot], [1, c.main]], size=0.09, direction="aim", spread=40),
            ring(2.0, c.main, life=0.3, alpha=0.8, start=0.1),
        ], "distortions": [wave(2.0, 0.18, duration=0.35, width=0.6)],
            "flash": flash([[0, argb(c.hot, 255)], [1, argb(c.main, 0)]], [[0, 0.5], [1, 1.3]], duration=0.14)}
    if style == "singularity":
        return {"emitters": [
            {"count": 1, "particle": {
                "type": "sprite", "texture": "soft", "material": "translucent", "lifetime": 0.5,
                "size": [[0, 2.0], [0.6, 0.4], [1, 3.0]], "color": c.dark, "alpha": [[0, 0.6], [0.6, 0.9], [1, 0]]}},
            ring(6.0, RAINBOW, life=0.6, alpha=0.9, start=0.02),
            shell(5.0, WHITE_HOT, life=0.5, alpha=0.6, film=c.film, start=0.05),
            sparks(60, (5.0, 14.0), RAINBOW, size=0.14, direction="random", spread=0, life=(0.4, 0.9), drag=2.0),
            bubbles(30, (2.0, 7.0), size=0.12, direction="random", spread=0, film=c.film, life=(0.8, 1.6)),
        ], "distortions": [wave(6.5, 0.4, duration=0.7, width=1.6),
                           {"shape": "sphere", "radius": [[0, 3.0], [1, 0.5]], "strength": [[0, 0.4], [1, 0]],
                            "duration": 0.4}],
            "flash": flash([[0, "#FFFFFFFF"], [0.3, "#E0C8B4FF"], [1, "#0010082A"]], [[0, 2.0], [1, 6.0]],
                           duration=0.35, glow_power=3.0),
            "shake": {"strength": 0.55, "radius": 24, "duration": 0.6},
            "fov": {"amount": 4, "radius": 16, "duration": 0.4},
            "pulse": {"aberration": 0.6, "vignette": 0.3, "radius": 18, "duration": 0.5}}
    if style == "tidal":
        return {"emitters": [
            glow(3.0, c.main, life=0.3, alpha=1.0, glow_power=2.8),
            shell(4.5, c.hot, life=0.4, alpha=0.55, film=c.film, start=0.1),
            ring(5.5, RAINBOW, life=0.5, alpha=0.9, start=0.05),
            droplets(40, (5.0, 11.0), [[0, c.hot], [1, c.main]], size=0.12, life=(0.7, 1.2), direction="random",
                     spread=0, gravity=10.0),
            bubbles(36, (2.0, 7.0), size=0.14, life=(0.9, 1.8), direction="random", spread=0, film=c.film),
            puff(14, "#F4FBFF", size=1.2, life=(1.2, 2.0), speed=(1.5, 4.0), direction="random", spread=0,
                 alpha=0.5, gravity=-0.2),
        ], "distortions": [wave(6.0, 0.35, duration=0.6, width=1.4)],
            "flash": flash([[0, "#FFFFFFFF"], [0.3, argb(c.main, 230)], [1, argb(c.dark, 0)]], [[0, 1.6], [1, 4.5]],
                           duration=0.3, glow_power=3.0),
            "shake": {"strength": 0.45, "radius": 20, "duration": 0.5},
            "pulse": {"aberration": 0.4, "vignette": 0.15, "radius": 16, "duration": 0.45}}
    if style == "tide_arrow":
        return {"emitters": [
            droplets(14, (2.0, 5.0), [[0, c.hot], [1, c.main]], spread=70),
            ring(1.0, c.main, life=0.3, alpha=0.8, start=0.1),
            bubbles(8, (0.8, 2.2), size=0.06, direction="random", spread=0, film=c.film),
        ], "flash": flash([[0, argb(c.hot, 200)], [1, argb(c.main, 0)]], [[0, 0.3], [1, 0.8]], duration=0.1)}
    if style == "prismatic_tide":
        return {"emitters": [
            ring(2.2, RAINBOW, life=0.4, alpha=0.85, start=0.05),
            shell(1.8, c.hot, life=0.3, alpha=0.5, film=c.film),
            bubbles(14, (1.5, 4.0), size=0.12, life=(0.7, 1.3), direction="random", spread=0, film=c.film),
            puff(8, "#F4FBFF", size=0.7, life=(0.8, 1.4), speed=(0.5, 2.0), direction="random", spread=0,
                 alpha=0.45),
            droplets(16, (2.5, 5.5), c.main, spread=90),
        ], "distortions": [wave(2.4, 0.18, duration=0.4, width=0.8)],
            "flash": flash([[0, "#D0FFFFFF"], [0.4, "#909AF4FF"], [1, "#00B49CFF"]], [[0, 0.5], [1, 1.6]],
                           duration=0.16)}
    if style == "abyssal_pierce":
        return {"emitters": [
            sparks(26, (7.0, 13.0), [[0, c.hot], [1, c.main]], size=0.09, direction="aim", spread=20,
                   life=(0.15, 0.35)),
            {"count": 1, "particle": {
                "type": "sprite", "texture": "soft", "material": "translucent", "lifetime": 0.6,
                "size": [[0, 0.3], [0.3, 1.4], [1, 0.5]], "color": c.dark, "alpha": [[0, 0.7], [1, 0]]}},
            ring(1.6, c.main, life=0.35, alpha=0.9, start=0.1),
            droplets(10, (3.0, 6.0), c.hot, spread=50),
        ], "distortions": [wave(2.0, 0.25, duration=0.3, width=0.6)],
            "flash": flash([[0, argb(c.hot, 230)], [1, argb(c.dark, 0)]], [[0, 0.4], [1, 1.2]], duration=0.12),
            "shake": {"strength": 0.15, "radius": 8, "duration": 0.2}}
    if style == "gate_lance":
        return {"emitters": [
            sparks(20, (6.0, 12.0), [[0, c.hot], [1, c.main]], size=0.08, direction="aim", spread=25,
                   life=(0.12, 0.3)),
            ring(1.2, c.main, life=0.22, alpha=0.9, start=0.1),
            droplets(8, (2.0, 4.0), c.main, spread=60),
        ], "flash": flash([[0, argb(c.hot, 220)], [1, argb(c.main, 0)]], [[0, 0.3], [1, 0.9]], duration=0.1)}
    if style == "gate_prism":
        return {"emitters": [
            ring(2.6, RAINBOW, life=0.45, alpha=0.9, start=0.05),
            {"count": 1, "delay": 0.06, "particle": {
                "type": "sprite", "texture": "ring", "material": "emissive", "glow": 2.0, "lifetime": 0.4,
                "size": [[0, 0.2], [1, 2.0]], "color": [[0, "#FF9FE0"], [0.5, "#9AF4FF"], [1, "#FFE6A0"]],
                "alpha": [[0, 0.8], [1, 0]]}},
            shell(2.0, c.hot, life=0.3, alpha=0.5, film=c.film),
            sparks(24, (3.0, 7.0), RAINBOW, size=0.1, direction="random", spread=0, life=(0.3, 0.6)),
        ], "distortions": [wave(2.8, 0.2, duration=0.45, width=0.9)],
            "flash": flash([[0, "#E0FFFFFF"], [0.4, "#90FF9FE0"], [1, "#009AF4FF"]], [[0, 0.6], [1, 1.8]],
                           duration=0.18)}
    if style == "gate_abyss":
        return {"emitters": [
            {"count": 1, "particle": {
                "type": "sprite", "texture": "soft", "material": "translucent", "lifetime": 0.8,
                "size": [[0, 0.4], [0.3, 1.8], [1, 0.6]], "color": c.dark, "alpha": [[0, 0.7], [1, 0]]}},
            {"count": 24, "shape": {"type": "ring", "radius": 1.6, "axis": [0, 1, 0]}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.0, "lifetime": 0.6,
                "size": [[0, 0.1], [1, 0.03]], "color": [[0, "#46F0E0"], [1, "#B46BFF"]],
                "orbit": {"radius": 0.4, "speed": -540}, "speed": [2.4, 2.8], "direction": "outward",
                "speed_over_life": [[0, -1], [1, -1]]}},
            ring(1.8, "#B46BFF", life=0.6, alpha=0.7, start=1.0),
        ], "distortions": [{"shape": "sphere", "radius": [[0, 0.4], [0.4, 1.6], [1, 0.3]],
                            "strength": [[0, 0.3], [1, 0]], "duration": 0.7, "noise": 0.6}]}
    if style == "gate_foam":
        return {"emitters": [
            puff(14, c.hot, size=0.6, life=(0.6, 1.1), speed=(1.0, 3.0), direction="random", spread=0, alpha=0.5),
            bubbles(30, (1.5, 4.5), size=0.07, life=(0.6, 1.2), direction="random", spread=0, film=c.film),
            droplets(12, (2.0, 4.0), "#DDF4FF", spread=80),
        ], "distortions": [wave(1.8, 0.12, duration=0.35, width=0.6)]}
    if style == "gate_homing":
        return {"emitters": [
            ring(1.4, RAINBOW, life=0.3, alpha=0.9, start=0.1),
            sparks(16, (2.0, 5.0), RAINBOW, size=0.08, direction="random", spread=0),
            bubbles(6, (0.8, 2.0), size=0.06, direction="random", spread=0, film=c.film),
        ], "flash": flash([[0, argb(c.hot, 200)], [1, argb(c.main, 0)]], [[0, 0.3], [1, 0.8]], duration=0.1)}
    if style == "gate_cluster":
        return {"emitters": [
            {"count": 3, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.4, "lifetime": 0.2,
                "size": [[0, 0.2], [0.3, 0.9], [1, 0]], "color": [[0, c.hot], [1, "#FFD45A"]], "spin": [-90, 90]}},
            sparks(18, (3.0, 7.0), [[0, "#FFD45A"], [1, c.main]], size=0.08, direction="random", spread=0),
            bubbles(8, (1.0, 3.0), size=0.07, direction="random", spread=0, colour=c.main, film=c.film),
        ], "flash": flash([[0, argb(c.hot, 230)], [0.4, argb("#FFD45A", 150)], [1, argb(c.main, 0)]],
                          [[0, 0.4], [1, 1.2]], duration=0.12)}
    if style == "time":
        return {"emitters": [
            ring(1.6, c.main, life=0.5, alpha=0.9, start=1.0),
            ring(1.6, c.hot, life=0.5, alpha=0.6, start=0.1),
            sparks(14, (1.0, 3.0), [[0, c.hot], [1, c.main]], size=0.08, direction="random", spread=0,
                   life=(0.3, 0.6)),
        ], "distortions": [{"shape": "ring", "radius": 1.4, "strength": [[0, 0.2], [1, 0]], "duration": 0.5,
                            "width": 0.3}]}
    raise EffectError(f"no hit effect for style {style!r}")


HIT_STYLES = TRAIL_STYLES


def split() -> Effect:
    """A projectile dividing: it bursts into a cluster of bubbles flying apart, each popping (the new projectiles
    fly out of this)."""
    return {"emitters": [
        shell(0.9, NEAR_WHITE, life=0.2, alpha=0.6),
        bubbles(16, (2.0, 5.0), size=0.09, direction="random", spread=0, life=(0.3, 0.7)),
        sparks(12, (3.0, 6.0), NEAR_WHITE, size=0.07, direction="random", spread=0, life=(0.12, 0.25)),
    ], "flash": flash([[0, argb(WHITE_HOT, 200)], [1, argb(NEAR_WHITE, 0)]], [[0, 0.3], [1, 0.9]],
                      duration=0.1)}


# ---------------------------------------------------------------------------------------------------------------
# Fields (looping auras attached to field entities) and critters
# ---------------------------------------------------------------------------------------------------------------

def field(kind: str) -> Effect:
    """A lasting zone round a field entity; ends when the entity is gone."""
    if kind == "frost":
        c = PALETTES["frost"]
        return {"emitters": [
            {"mode": "stream", "rate": 20, "shape": {"type": "ring", "radius": 2.8, "surface": False},
             "particle": {
                 "type": "sprite", "texture": "soft", "material": "translucent", "lifetime": [1.2, 2.0],
                 "size": [[0, 0.3], [1, 0.8]], "color": c.hot, "alpha": [[0, 0], [0.3, 0.3], [1, 0]],
                 "speed": [0.05, 0.2], "direction": [0, 1, 0], "spread": 30, "follow": True}},
            {"mode": "stream", "rate": 14, "shape": {"type": "ring", "radius": 2.8}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.5, "lifetime": [0.8, 1.4],
                "size": [[0, 0.1], [1, 0]], "color": [[0, c.hot], [1, c.main]], "speed": [0.2, 0.6],
                "direction": [0, 1, 0], "spread": 20, "spin": [-90, 90], "follow": True}},
            {"mode": "stream", "rate": 0.8, "particle": {
                "type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.2, "lifetime": 1.8,
                "size": [[0, 5.6], [1, 6.0]], "color": c.main, "alpha": [[0, 0], [0.4, 0.4], [1, 0]],
                "follow": True}},
        ], "distortions": [{"shape": "cylinder", "radius": 3.0, "strength": 0.04, "width": 1.0, "duration": 2.0,
                            "noise": 0.5, "follow": True, "loop": True}]}
    if kind == "venom":
        c = PALETTES["venom"]
        return {"emitters": [
            {"mode": "stream", "rate": 16, "shape": {"type": "sphere", "radius": 1.4}, "particle": {
                "type": "sprite", "texture": "soft", "material": "translucent", "lifetime": [1.0, 1.8],
                "size": [[0, 0.4], [1, 1.0]], "color": c.main, "alpha": [[0, 0], [0.3, 0.35], [1, 0]],
                "speed": [0.05, 0.25], "direction": "random", "turbulence": 0.4, "follow": True}},
            bubbles(0, (0.1, 0.4), size=0.07, life=(0.8, 1.4), direction=[0, 1, 0], spread=40, colour=c.main,
                    film=c.film, mode="stream", rate=8, follow=True, shape={"type": "sphere", "radius": 1.2}),
        ]}
    if kind == "rift":
        c = PALETTES["abyssal"]
        return {"emitters": [
            {"mode": "stream", "rate": 3, "particle": {
                "type": "sprite", "texture": "soft", "material": "translucent", "lifetime": 0.8,
                "size": [[0, 0.8], [0.5, 1.4], [1, 0.8]], "color": c.dark, "alpha": [[0, 0], [0.5, 0.8], [1, 0]],
                "follow": True}},
            {"mode": "stream", "rate": 30, "shape": {"type": "sphere", "radius": 2.0, "surface": True},
             "particle": {
                 "type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.8, "lifetime": 0.45,
                 "size": [[0, 0.03], [1, 0.1]], "color": [[0, c.main], [1, "#40E8D8"]], "speed": [4.0, 4.5],
                 "direction": "outward", "speed_over_life": [[0, -1], [1, -1]], "follow": True}},
        ], "distortions": [{"shape": "sphere", "radius": 1.3, "strength": 0.3, "duration": 0.8, "noise": 0.8,
                            "follow": True, "loop": True}]}
    if kind == "singularity":
        c = PALETTES["singularity"]
        return {"emitters": [
            {"mode": "stream", "rate": 4, "particle": {
                "type": "sprite", "texture": "soft", "material": "translucent", "lifetime": 0.6,
                "size": [[0, 1.2], [1, 0.9]], "color": c.dark, "alpha": [[0, 0], [0.5, 0.9], [1, 0]],
                "follow": True}},
            {"mode": "stream", "rate": 50, "shape": {"type": "sphere", "radius": 5.0, "surface": True},
             "particle": {
                 "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.0, "lifetime": 0.9,
                 "size": [[0, 0.04], [1, 0.14]], "color": RAINBOW, "speed": [5.3, 5.6], "direction": "outward",
                 "speed_over_life": [[0, -1], [1, -1]], "follow": True}},
            {"mode": "stream", "rate": 12, "particle": {
                "type": "bubble", "lifetime": [1.0, 1.6], "size": [[0, 0.1], [1, 0.16]],
                "alpha": [[0, 0], [0.2, 1], [0.9, 1], [1, 0]], "thickness": c.film,
                "orbit": {"radius": 1.6, "speed": 300}, "follow": True, "on_death": f"{FOLDER}/pop"}},
            {"mode": "stream", "rate": 1.2, "particle": {
                "type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.6, "lifetime": 1.0,
                "size": [[0, 4.0], [1, 1.0]], "color": RAINBOW, "alpha": [[0, 0], [0.4, 0.7], [1, 0]],
                "follow": True}},
        ], "distortions": [{"shape": "sphere", "radius": 2.2, "strength": 0.45, "duration": 1.0, "noise": 0.6,
                            "follow": True, "loop": True}],
            "flash": flash([[0, "#60B48CFF"], [0.5, "#A0FFFFFF"], [1, "#60B48CFF"]], 1.6, duration=1.0,
                           glow_power=1.8, follow=True, loop=True)}
    if kind == "portal":
        c = PALETTES["abyssal"]
        return {"emitters": [
            {"mode": "stream", "rate": 40, "shape": {"type": "ring", "radius": 0.9, "axis": [0, 0, 1]},
             "particle": {
                 "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.0, "lifetime": 0.4,
                 "size": [[0, 0.1], [1, 0]], "color": [[0, "#7AB8FF"], [1, c.main]], "speed": [0.1, 0.3],
                 "direction": "random", "follow": True}},
            {"mode": "stream", "rate": 3, "particle": {
                "type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.8, "lifetime": 0.6,
                "size": [[0, 1.9], [1, 2.1]], "color": "#7AB8FF", "alpha": [[0, 0], [0.5, 0.9], [1, 0]],
                "follow": True}},
            {"mode": "stream", "rate": 3, "particle": {
                "type": "sprite", "texture": "soft", "material": "translucent", "lifetime": 0.6,
                "size": [[0, 1.4], [1, 1.5]], "color": c.dark, "alpha": [[0, 0], [0.5, 0.7], [1, 0]],
                "follow": True}},
        ], "distortions": [{"shape": "sphere", "radius": 0.9, "strength": 0.2, "duration": 0.6, "noise": 0.5,
                            "follow": True, "loop": True}]}
    if kind == "foam_bomb":
        c = PALETTES["explosive"]
        return {"emitters": [
            {"mode": "stream", "rate": 10, "particle": {
                "type": "sprite", "texture": "soft", "material": "emissive", "glow": 1.8, "lifetime": 0.25,
                "size": [[0, 0.3], [1, 0.55]], "color": c.main, "alpha": [[0, 0.8], [1, 0]], "follow": True}},
            bubbles(0, (0.2, 0.6), size=0.06, life=(0.3, 0.6), direction="random", spread=0, mode="stream",
                    rate=14, follow=True, film=c.film),
            sparks(0, (0.5, 1.5), c.hot, size=0.06, direction=[0, 1, 0], spread=50, life=(0.2, 0.4),
                   mode="stream", rate=12, follow=True),
        ]}
    if kind == "starfall":
        c = PALETTES["celestial"]
        return {"emitters": [
            {"mode": "stream", "rate": 1.5, "particle": {
                "type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.8, "lifetime": 0.7,
                "size": [[0, 3.0], [1, 0.5]], "color": c.main, "alpha": [[0, 0], [0.3, 0.8], [1, 0]],
                "follow": True}},
            {"mode": "stream", "rate": 18, "shape": {"type": "ring", "radius": 1.5}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.0, "lifetime": [0.5, 0.9],
                "size": [[0, 0.12], [1, 0]], "color": [[0, c.hot], [1, c.main]], "speed": [0.3, 0.8],
                "direction": [0, 1, 0], "spread": 15, "follow": True}},
        ]}
    if kind == "time":
        c = PALETTES["time"]
        return {"emitters": [
            {"mode": "stream", "rate": 2, "particle": {
                "type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.8, "lifetime": 1.0,
                "size": [[0, 2.4], [1, 0.4]], "color": c.main, "alpha": [[0, 0], [0.3, 0.9], [1, 0]],
                "follow": True}},
            {"mode": "stream", "rate": 16, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.8, "lifetime": 1.0,
                "size": [[0, 0.06], [1, 0.02]], "color": [[0, c.hot], [1, c.dark]],
                "orbit": {"radius": 0.9, "speed": -120}, "follow": True}},
        ], "distortions": [{"shape": "ring", "radius": 1.0, "strength": 0.08, "width": 0.2, "duration": 1.0,
                            "follow": True, "loop": True}]}
    if kind == "gravity":
        c = PALETTES["gravity"]
        return {"emitters": [
            {"mode": "stream", "rate": 36, "shape": {"type": "sphere", "radius": 4.0, "surface": True},
             "particle": {
                 "type": "sprite", "texture": "soft", "material": "emissive", "glow": 1.6, "lifetime": 0.8,
                 "size": [[0, 0.05], [1, 0.14]], "color": [[0, c.main], [1, c.hot]], "speed": [4.8, 5.2],
                 "direction": "outward", "speed_over_life": [[0, -1], [1, -1]], "follow": True}},
            {"mode": "stream", "rate": 3, "particle": {
                "type": "sprite", "texture": "soft", "material": "translucent", "lifetime": 0.5,
                "size": [[0, 0.8], [1, 0.6]], "color": c.dark, "alpha": [[0, 0], [0.5, 0.8], [1, 0]],
                "follow": True}},
        ], "distortions": [{"shape": "sphere", "radius": 1.2, "strength": 0.25, "duration": 0.6, "noise": 0.5,
                            "follow": True, "loop": True}]}
    if kind == "slice":
        c = PALETTES["abyssal"]
        return {"emitters": [
            {"mode": "stream", "rate": 30, "shape": {"type": "ring", "radius": 1.6}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.2, "lifetime": 0.25,
                "size": [[0, 0.3], [1, 0]], "color": [[0, c.hot], [1, c.main]], "speed": [3.0, 5.0],
                "direction": "random", "drag": 6.0, "spin": [-900, 900], "follow": True}},
            {"mode": "stream", "rate": 4, "particle": {
                "type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.8, "lifetime": 0.3,
                "size": [[0, 3.2], [1, 3.4]], "color": "#40E8D8", "alpha": [[0, 0.8], [1, 0]], "follow": True}},
        ], "distortions": [{"shape": "cylinder", "radius": 1.6, "strength": 0.2, "width": 1.6, "duration": 0.4,
                            "noise": 0.8, "follow": True, "loop": True}]}
    if kind == "ember":
        c = PALETTES["ember"]
        return {"emitters": [
            {"mode": "stream", "rate": 24, "shape": {"type": "ring", "radius": 1.6}, "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.0, "lifetime": [0.5, 0.9],
                "size": [[0, 0.14], [1, 0]], "color": [[0, c.hot], [0.5, c.main], [1, c.dark]],
                "speed": [0.5, 1.5], "direction": [0, 1, 0], "spread": 25, "turbulence": 1.0, "follow": True}},
        ]}
    raise EffectError(f"no field effect {kind!r}")


FIELD_KINDS = ["frost", "venom", "rift", "singularity", "portal", "foam_bomb", "starfall", "time", "gravity",
               "slice", "ember"]


def critter_trail() -> Effect:
    """A bubble critter's wake (bees, hounds, jellies, worms, mimics, hydra heads): a few bubbles and motes."""
    return {"emitters": [
        bubbles(0, (0.05, 0.3), size=0.05, life=(0.5, 0.9), direction="random", spread=0, mode="stream", rate=7),
        sparks(0, (0.05, 0.2), NEAR_WHITE, size=0.04, direction="random", spread=0, life=(0.3, 0.5),
               mode="stream", rate=6),
    ]}


def critter_pop() -> Effect:
    """A bubble critter bursting into a foam cloud (tinted by the critter)."""
    return {"emitters": [
        puff(10, "#F4F8FC", size=0.6, life=(0.7, 1.2), speed=(0.6, 2.0), direction="random", spread=0, alpha=0.5),
        bubbles(14, (1.0, 3.0), size=0.08, direction="random", spread=0),
        droplets(10, (1.5, 3.5), "#E8F6FF", direction="random", spread=0),
        shell(1.6, NEAR_WHITE, life=0.25, alpha=0.5),
    ], "distortions": [wave(2.0, 0.15, duration=0.4)]}


# ---------------------------------------------------------------------------------------------------------------
# Every weapon's shot signature: its muzzle flash, trail and hit, growing with its rarity
# ---------------------------------------------------------------------------------------------------------------

RARITIES = ["COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "SUPREME"]
"""Rarities in order; a weapon's rank is its index (0 Common .. 6 Supreme)."""

JAVA = Path(__file__).resolve().parents[1] / "src/main/java/com/example/bubblegun/ranger"


@dataclass(frozen=True)
class Weapon:
    """One ranger weapon as its effects need it (read from the Java sources, the single source of truth)."""

    id: str
    category: str
    rank: int
    accent: str
    secondary: str
    signature: str


SIGNATURES: dict[str, str] = {
    "bubblewood_bow": "bubble", "serpent_longbow": "serpent", "rainbow_recurve": "rainbow",
    "frostfoam_bow": "frost", "ember_bubble_bow": "fire", "hydra_splitter": "hydra",
    "abyssal_eclipse_bow": "abyss", "celestial_starbow": "celestial", "draconic_annihilator": "draconic",
    "bubble_singularity_bow": "singularity",
    "foam_repeater": "foam", "twinshot_crossbow": "twin", "hydra_crossbow": "hydra", "bubble_harpoon": "harpoon",
    "frostbite_launcher": "frost", "explosive_foam_crossbow": "explosive", "chain_reaper": "chain",
    "phantom_bolt": "phantom", "bubble_beast_launcher": "beast", "draconic_cataclysm": "draconic",
    "soapshot": "bubble", "bubble_revolver": "revolver", "double_trouble": "twin", "foamstorm": "foam",
    "venom_popper": "venom", "magma_pop": "fire", "portal_pistol": "portal", "jellyfish_blaster": "jelly",
    "mimic_maw": "beast", "sovereign_handcannon": "sovereign",
    "bubble_carbine": "bubble", "foamstorm_ar": "foam", "serpent_assault_rifle": "serpent", "frostline": "frost",
    "emberstorm": "fire", "tri_bubble_rifle": "hydra", "arc_jelly_rifle": "jelly", "hivebreaker": "hive",
    "draconic_assault": "draconic", "chaotic_bubble_rifle": "chaos",
    "pearlshot": "pearl", "frostbite_sniper": "frost", "venom_longshot": "venom", "bubble_rail": "rail",
    "portal_piercer": "portal", "celestial_longbow_rifle": "celestial", "abyssal_executioner": "abyss",
    "draconic_obliterator": "draconic", "timebreaker": "time", "bubble_singularity_cannon": "singularity",
    "divine_tidebreaker": "tidal",
}
"""The signature each weapon's shots carry (its theme from DESIGN.md section 2)."""


WEAPON_COUNT = 51
"""The weapons of ``RangerRoster``: ten in each of the five categories and the legendary Divine Tidebreaker."""


def load_weapons() -> list[Weapon]:
    """Every weapon of ``RangerRoster`` with its colours from the server's ``RangerLooks``.

    Raises:
        EffectError: if the sources cannot be read or disagree (a weapon without colours or a signature).
    """
    try:
        roster = (JAVA / "core/RangerRoster.java").read_text(encoding="utf-8")
        looks = (JAVA / "RangerLooks.java").read_text(encoding="utf-8")
    except OSError as exc:
        raise EffectError(f"cannot read the weapon sources: {exc}") from exc
    colours = {match[0]: (f"#{match[1]}", f"#{match[2]}") for match in re.findall(
        r'Map\.entry\("(\w+)", new int\[\] \{0x([0-9A-Fa-f]{6}), 0x([0-9A-Fa-f]{6})\}\)', looks)}
    weapons = []
    for weapon_id, category, rarity in re.findall(
            r'new Entry\("(\w+)", WeaponCategory\.(\w+), RangerRarity\.(\w+)', roster):
        if weapon_id not in colours or weapon_id not in SIGNATURES:
            raise EffectError(f"{weapon_id} has no colours in RangerLooks or no signature here")
        weapons.append(Weapon(weapon_id, category.lower(), RARITIES.index(rarity), colours[weapon_id][0],
                              colours[weapon_id][1], SIGNATURES[weapon_id]))
    if len(weapons) != WEAPON_COUNT:
        raise EffectError(f"expected {WEAPON_COUNT} weapons in RangerRoster, found {len(weapons)}")
    return weapons


@dataclass(frozen=True)
class Kind:
    """How a kind of weapon's shots look before rarity and signature: trail width and length, how far its muzzle
    sparks fly, how big its flash and hit are, and whether it fires so fast its muzzle must stay lean."""

    width: float
    length: int
    spark_speed: tuple[float, float]
    flash: float
    hit: float
    rapid: bool


WEAPON_KINDS: dict[str, Kind] = {
    "bow": Kind(0.10, 16, (5.0, 9.0), 0.55, 1.0, False),
    "crossbow": Kind(0.12, 14, (6.0, 11.0), 0.7, 1.1, False),
    "pistol": Kind(0.09, 10, (8.0, 14.0), 0.6, 0.9, False),
    "rifle": Kind(0.07, 9, (9.0, 15.0), 0.5, 0.8, True),
    "sniper": Kind(0.07, 24, (12.0, 22.0), 1.0, 1.4, False),
}

SHOOTER_RADIUS = 2
"""Blocks round a muzzle in which its shake and pulse reach a camera: the shooter's own, not a bystander's."""

CHAOS = [[0, "#FF3A6A"], [0.17, "#FFB13B"], [0.33, "#7AF07A"], [0.5, "#3AD8FF"], [0.67, "#9A4BE0"],
         [0.83, "#FF7AE0"], [1, "#FFFFFF"]]
"""Chaos's colours: a different colour every few hundredths of a second."""


def _orbit_stream(colour, radius: float, speed: float, rate: float, *, size: float = 0.06,
                  life: tuple[float, float] = (0.3, 0.5), texture: str = "spark") -> Emitter:
    """Motes circling the projectile's line as it flies (spirals, swarms)."""
    return {"mode": "stream", "rate": rate, "particle": {
        "type": "sprite", "texture": texture, "material": "emissive", "glow": 1.8, "lifetime": list(life),
        "size": [[0, size], [1, size * 0.3]], "color": colour, "orbit": {"radius": radius, "speed": speed},
        "follow": True}}


def _linger(colour, rate: float, life: tuple[float, float], *, size: float = 0.07,
            texture: str = "spark") -> Emitter:
    """Motes left hanging where the projectile passed (they do not follow it): a long trail."""
    return {"mode": "stream", "rate": rate, "particle": {
        "type": "sprite", "texture": texture, "material": "emissive", "glow": 1.5, "lifetime": list(life),
        "size": [[0, size], [1, 0]], "color": colour, "speed": [0.02, 0.12], "direction": "random", "drag": 1.0,
        "alpha": [[0, 0.9], [1, 0]]}}


def signature(weapon: Weapon, part: str) -> list[Emitter]:
    """The emitters of a weapon's signature for one part of its shot (``trail``, ``muzzle`` or ``hit``)."""
    a, b, sig = weapon.accent, weapon.secondary, weapon.signature
    big = 1.0 + 0.08 * weapon.rank
    if sig == "bubble":
        return {
            "trail": [bubbles(0, (0.05, 0.25), size=0.05, life=(0.5, 0.9), direction="random", spread=0,
                              colour=a, mode="stream", rate=10)],
            "muzzle": [bubbles(6, (1.0, 2.5), size=0.05, spread=40, colour=a)],
            "hit": [bubbles(10, (1.0, 3.0), size=0.07, direction="random", spread=0, colour=a)],
        }[part]
    if sig == "foam":
        return {
            "trail": [stream(puff(1, "#F4F8FC", size=0.16, life=(0.4, 0.7), speed=(0.05, 0.2), direction="random",
                                  spread=0, alpha=0.35), 16, follow=False)],
            "muzzle": [puff(4, "#F4F8FC", size=0.25, life=(0.3, 0.6), speed=(0.6, 1.6), spread=35, alpha=0.35)],
            "hit": [puff(10, "#F4F8FC", size=0.4 * big, life=(0.5, 0.9), speed=(1.0, 2.5), direction="random",
                         spread=0, alpha=0.4), wave_emitter(b, 1.6 * big)],
        }[part]
    if sig == "serpent":
        return {
            "trail": [_orbit_stream(a, 0.16, 720, 24), _orbit_stream(b, 0.16, -720, 24)],
            "muzzle": [_orbit_burst(a, 0.2, 600, 8), _orbit_burst(b, 0.2, -600, 8)],
            "hit": [_orbit_burst(a, 0.5, 400, 14), _orbit_burst(b, 0.5, -400, 14),
                    droplets(8, (1.5, 3.0), "#7CE05A", spread=70)],
        }[part]
    if sig in ("rainbow", "sovereign"):
        extra = [ring(1.2 * big, "#FFD45A", life=0.3)] if sig == "sovereign" and part != "trail" else []
        return {
            "trail": [ribbon(RAINBOW, 0.12, 22, alpha=0.7, glow_power=1.6),
                      stream(sparks(1, (0.1, 0.4), RAINBOW, size=0.06, direction="random", spread=0,
                                    life=(0.3, 0.6)), 14, follow=False)],
            "muzzle": [sparks(12, (4.0, 8.0), RAINBOW, size=0.08, spread=35, life=(0.15, 0.35))] + extra,
            "hit": [ring(2.2 * big, RAINBOW, life=0.4, start=0.05),
                    sparks(20, (3.0, 7.0), RAINBOW, size=0.09, direction="random", spread=0)] + extra,
        }[part]
    if sig == "frost":
        shards = {"type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.4,
                  "size": [[0, 0.1], [1, 0.02]], "color": [[0, "#F4FDFF"], [1, a]], "direction": "random",
                  "gravity": 4.0, "drag": 1.5, "spin": [-200, 200]}
        return {
            "trail": [{"mode": "stream", "rate": 16, "particle": {**shards, "lifetime": [0.5, 0.9],
                                                                  "speed": [0.2, 0.6]}},
                      stream(puff(1, "#E8FBFF", size=0.14, life=(0.5, 0.8), speed=(0.05, 0.15),
                                  direction="random", spread=0, alpha=0.25, gravity=0.6), 6, follow=False)],
            "muzzle": [{"count": 10, "particle": {**shards, "lifetime": [0.3, 0.6], "speed": [1.5, 3.5]}},
                       puff(3, "#E8FBFF", size=0.2, life=(0.4, 0.7), speed=(0.4, 1.0), spread=40, alpha=0.3)],
            "hit": [{"count": 18, "particle": {**shards, "lifetime": [0.5, 1.0], "speed": [2.0, 5.0],
                                               "collide": True, "bounce": 0.3}},
                    puff(8, "#E8FBFF", size=0.45 * big, life=(0.7, 1.2), speed=(0.5, 1.5), direction="random",
                         spread=0, alpha=0.35, gravity=0.3)],
        }[part]
    if sig == "fire":
        flames = {"type": "sprite", "texture": "soft", "material": "emissive", "glow": 2.0,
                  "size": [[0, 0.16], [0.4, 0.2], [1, 0.04]], "color": [[0, "#FFF0A0"], [0.4, a], [1, "#8A1A10"]],
                  "direction": [0, 1, 0], "spread": 25, "turbulence": 1.4, "gravity": -1.5}
        embers = sparks(0, (0.3, 1.2), [[0, "#FFE070"], [1, a]], size=0.06, direction="random", spread=0,
                        life=(0.5, 0.9), gravity=-1.0, drag=1.5, mode="stream", rate=14)
        return {
            "trail": [{"mode": "stream", "rate": 22, "particle": {**flames, "lifetime": [0.25, 0.45],
                                                                  "speed": [0.2, 0.6]}}, embers],
            "muzzle": [{"count": 8, "particle": {**flames, "lifetime": [0.2, 0.4], "speed": [0.8, 2.0],
                                                 "direction": "aim"}}],
            "hit": [{"count": 16, "particle": {**flames, "lifetime": [0.4, 0.8], "speed": [1.0, 3.0],
                                               "direction": "random", "spread": 0}},
                    sparks(14, (2.0, 5.0), [[0, "#FFE070"], [1, a]], size=0.08, direction="random", spread=0,
                           life=(0.4, 0.8), gravity=-1.0)],
        }[part]
    if sig == "hydra":
        heads = ["#5AF5B0", "#3AD8E8", "#3A5AE8"]
        return {
            "trail": [_orbit_stream(colour, 0.14 + 0.05 * index, 360 + 180 * index, 14)
                      for index, colour in enumerate(heads)],
            "muzzle": [sparks(5, (5.0, 9.0), colour, size=0.08, spread=30) for colour in heads],
            "hit": [sparks(8, (2.0, 5.0), colour, size=0.09, direction="random", spread=0) for colour in heads],
        }[part]
    if sig == "abyss":
        dark = {"type": "sprite", "texture": "soft", "material": "translucent", "color": "#12081E",
                "size": [[0, 0.18], [1, 0.32]], "alpha": [[0, 0.6], [1, 0]], "direction": "random"}
        return {
            "trail": [{"mode": "stream", "rate": 14, "particle": {**dark, "lifetime": [0.5, 0.9],
                                                                  "speed": [0.02, 0.1]}},
                      _orbit_stream("#40E8D8", 0.12, 900, 12, size=0.05)],
            "muzzle": [{"count": 5, "particle": {**dark, "lifetime": [0.4, 0.7], "speed": [0.3, 0.9]}},
                       sparks(8, (3.0, 6.0), "#40E8D8", size=0.07, spread=40)],
            "hit": [{"count": 10, "particle": {**dark, "lifetime": [0.6, 1.0], "speed": [0.5, 1.5],
                                               "size": [[0, 0.3], [1, 0.6]]}},
                    ring(1.6 * big, "#40E8D8", life=0.35)],
        }[part]
    if sig == "celestial":
        stars = {"type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.2,
                 "size": [[0, 0.0], [0.2, 0.14], [1, 0]], "color": [[0, "#FFFFF0"], [1, "#FFD45A"]],
                 "direction": "random", "spin": [-160, 160]}
        return {
            "trail": [{"mode": "stream", "rate": 16, "particle": {**stars, "lifetime": [0.6, 1.1],
                                                                  "speed": [0.05, 0.3], "gravity": 0.5}}],
            "muzzle": [{"count": 2, "particle": {**stars, "lifetime": 0.2, "size": [[0, 0.1], [0.3, 0.6], [1, 0]]}},
                       sparks(10, (4.0, 8.0), "#FFD45A", size=0.07, spread=30)],
            "hit": [{"count": 14, "particle": {**stars, "lifetime": [0.5, 0.9], "speed": [1.5, 4.0]}},
                    sparks(12, (2.0, 5.0), "#FFD45A", size=0.08, direction="random", spread=0)],
        }[part]
    if sig == "draconic":
        scales = {"type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.2,
                  "size": [[0, 0.12], [1, 0]], "color": [[0, "#FFD45A"], [0.5, a], [1, "#5A0A10"]],
                  "direction": "random", "spin": [-400, 400], "drag": 2.0}
        return {
            "trail": [ribbon([[0, "#FFE070"], [0.5, a], [1, "#5A0A10"]], 0.2, 22, alpha=0.85, glow_power=2.0),
                      {"mode": "stream", "rate": 26, "particle": {**scales, "lifetime": [0.4, 0.8],
                                                                  "speed": [0.3, 1.2], "gravity": -1.0}}],
            "muzzle": [{"count": 16, "particle": {**scales, "lifetime": [0.3, 0.6], "speed": [2.0, 5.0],
                                                  "direction": "aim", "spread": 35}},
                       glow(0.8 * big, a, life=0.2, glow_power=2.4)],
            "hit": [{"count": 30, "particle": {**scales, "lifetime": [0.5, 1.0], "speed": [3.0, 8.0],
                                               "gravity": -1.0}},
                    glow(2.4 * big, a, life=0.3, glow_power=2.6)],
        }[part]
    if sig == "singularity":
        pulled = {"type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.0,
                  "size": [[0, 0.03], [1, 0.1]], "color": RAINBOW, "direction": "outward",
                  "speed_over_life": [[0, -1], [1, -1]]}
        return {
            "trail": [{"mode": "stream", "rate": 24, "shape": {"type": "sphere", "radius": 0.6, "surface": True},
                       "particle": {**pulled, "lifetime": 0.3, "speed": [1.9, 2.1], "follow": True}},
                      _orbit_stream(RAINBOW, 0.3, 540, 10, texture="ring", size=0.12)],
            "muzzle": [{"count": 16, "shape": {"type": "sphere", "radius": 0.9, "surface": True},
                        "particle": {**pulled, "lifetime": 0.3, "speed": [2.9, 3.1]}},
                       ring(1.0 * big, b, life=0.3, start=1.0)],
            "hit": [{"count": 30, "shape": {"type": "sphere", "radius": 2.5 * big, "surface": True},
                     "particle": {**pulled, "lifetime": 0.4, "speed": [6.0 * big, 6.5 * big]}},
                    ring(3.0 * big, RAINBOW, life=0.5, start=1.0)],
        }[part]
    if sig == "tidal":
        drop = {"type": "sprite", "texture": "droplet", "material": "translucent", "color": [[0, "#FFFFFF"], [1, a]],
                "alpha": [[0, 0.95], [0.8, 0.8], [1, 0]], "gravity": 8.0, "drag": 1.0}
        return {
            "trail": [{"mode": "stream", "rate": 18, "particle": {**drop, "lifetime": [0.4, 0.7],
                                                                  "size": [[0, 0.08], [1, 0.04]],
                                                                  "speed": [0.2, 0.8], "direction": "random"}},
                      _orbit_stream([[0, "#FFFFFF"], [0.5, a], [1, b]], 0.18, 720, 12, size=0.06)],
            "muzzle": [{"count": 14, "particle": {**drop, "lifetime": [0.3, 0.6], "size": [[0, 0.1], [1, 0.05]],
                                                  "speed": [2.0, 5.0], "direction": "aim", "spread": 35}},
                       ring(1.0 * big, b, life=0.3, start=0.2)],
            "hit": [{"count": 24, "particle": {**drop, "lifetime": [0.5, 0.9], "size": [[0, 0.12], [1, 0.06]],
                                               "speed": [2.5, 6.0], "direction": "aim", "spread": 70,
                                               "collide": True, "bounce": 0.3}},
                    bubbles(12, (1.0, 3.0), size=0.09, direction="random", spread=0, colour=a),
                    ring(2.0 * big, a, life=0.35, start=0.1)],
        }[part]
    if sig == "portal":
        return {
            "trail": [{"mode": "stream", "rate": 8, "particle": {
                "type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.8, "lifetime": 0.3,
                "size": [[0, 0.15], [1, 0.35]], "color": [[0, a], [1, b]], "alpha": [[0, 0.8], [1, 0]]}}],
            "muzzle": [ring(0.8, a, life=0.25, start=0.1),
                       {"count": 1, "delay": 0.06, "particle": {
                           "type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.8,
                           "lifetime": 0.25, "size": [[0, 0.1], [1, 1.1]], "color": b,
                           "alpha": [[0, 0.8], [1, 0]]}}],
            "hit": [ring(1.6 * big, a, life=0.35, start=1.0), ring(1.6 * big, b, life=0.35, start=0.05)],
        }[part]
    if sig == "jelly":
        threads = {"type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.4,
                   "size": [[0, 0.16], [1, 0.03]], "color": [[0, "#FFFFFF"], [1, a]], "direction": "random",
                   "drag": 9.0, "spin": [-900, 900]}
        return {
            "trail": [{"mode": "stream", "rate": 26, "shape": {"type": "sphere", "radius": 0.12},
                       "particle": {**threads, "lifetime": [0.05, 0.12], "speed": [2.0, 4.0]}}],
            "muzzle": [{"count": 10, "particle": {**threads, "lifetime": [0.06, 0.14], "speed": [3.0, 7.0]}}],
            "hit": [{"count": 18, "particle": {**threads, "lifetime": [0.08, 0.18], "speed": [4.0, 9.0]}},
                    glow(1.0 * big, a, life=0.15, glow_power=2.6)],
        }[part]
    if sig == "hive":
        bees = {"type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.8,
                "size": [[0, 0.07], [1, 0.03]], "color": [[0, "#FFE070"], [1, "#FFB13B"]], "turbulence": 3.0,
                "direction": "random"}
        return {
            "trail": [{"mode": "stream", "rate": 12, "particle": {**bees, "lifetime": [0.6, 1.0],
                                                                  "speed": [0.3, 0.8],
                                                                  "orbit": {"radius": 0.22, "speed": 300},
                                                                  "follow": True}}],
            "muzzle": [{"count": 6, "particle": {**bees, "lifetime": [0.4, 0.7], "speed": [1.0, 2.5]}}],
            "hit": [{"count": 14, "particle": {**bees, "lifetime": [0.6, 1.1], "speed": [1.5, 3.5]}}],
        }[part]
    if sig == "time":
        clock = {"type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.8,
                 "color": [[0, "#FFE48A"], [1, b]], "alpha": [[0, 0.9], [1, 0]]}
        return {
            "trail": [{"mode": "stream", "rate": 6, "particle": {**clock, "lifetime": 0.5,
                                                                 "size": [[0, 0.35], [1, 0.05]]}},
                      # The echo: a fainter copy of the ribbon trailing a moment behind.
                      {"count": 1, "delay": 0.08, "particle": {
                          "type": "ribbon", "texture": "trail", "material": "emissive", "glow": 1.0,
                          "lifetime": 30.0, "follow": True, "ribbon": {"length": 20, "width": 0.16},
                          "color": "#FFE48A", "alpha": 0.3}},
                      sparks(0, (0.1, 0.3), "#FFE48A", size=0.05, direction="random", spread=0,
                             life=(0.3, 0.5), mode="stream", rate=8, spin=(-720, 720))],
            "muzzle": [{"count": 1, "particle": {**clock, "lifetime": 0.4, "size": [[0, 1.0], [1, 0.1]]}}],
            "hit": [{"count": 1, "particle": {**clock, "lifetime": 0.5, "size": [[0, 2.0 * big], [1, 0.1]]}},
                    {"count": 1, "delay": 0.25, "particle": {**clock, "lifetime": 0.5,
                                                             "size": [[0, 2.0 * big], [1, 0.1]]}}],
        }[part]
    if sig == "chaos":
        return {
            "trail": [ribbon(CHAOS, 0.12, 18, alpha=0.7, glow_power=1.6),
                      stream(sparks(1, (0.2, 0.8), CHAOS, size=0.07, direction="random", spread=0,
                                    life=(0.2, 0.5)), 20, follow=False)],
            "muzzle": [sparks(14, (4.0, 9.0), CHAOS, size=0.09, spread=45, life=(0.1, 0.3))],
            "hit": [sparks(24, (3.0, 8.0), CHAOS, size=0.1, direction="random", spread=0, life=(0.2, 0.5)),
                    ring(2.0 * big, CHAOS, life=0.35)],
        }[part]
    if sig == "venom":
        return {
            "trail": [stream(droplets(1, (0.1, 0.4), a, size=0.05, life=(0.4, 0.7), direction="random", spread=0,
                                      gravity=8.0), 10, follow=False),
                      bubbles(0, (0.05, 0.2), size=0.05, life=(0.5, 0.9), direction="random", spread=0, colour=a,
                              mode="stream", rate=8, gravity=0.8)],
            "muzzle": [droplets(6, (1.5, 3.0), a, spread=40)],
            "hit": [puff(8, a, size=0.4 * big, life=(0.8, 1.4), speed=(0.3, 1.0), direction="random", spread=0,
                         alpha=0.3, gravity=0.0), droplets(10, (1.5, 3.5), a, spread=80)],
        }[part]
    if sig in ("chain", "harpoon"):
        links = {"type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.6,
                 "color": [[0, b if sig == "chain" else "#C4CEDE"], [1, a]], "alpha": [[0, 0.9], [1, 0]]}
        return {
            "trail": [{"mode": "stream", "rate": 20, "particle": {**links, "lifetime": 0.4,
                                                                  "size": [[0, 0.1], [1, 0.07]]}}],
            "muzzle": [sparks(8, (3.0, 6.0), b, size=0.07, spread=30)],
            "hit": [{"count": 6, "particle": {**links, "lifetime": 0.4, "size": [[0, 0.2], [1, 0.1]],
                                              "speed": [1.0, 3.0], "direction": "random"}},
                    sparks(10, (2.0, 5.0), a, size=0.07, direction="random", spread=0)],
        }[part]
    if sig == "phantom":
        ghost = {"type": "sprite", "texture": "soft", "material": "emissive", "glow": 1.2, "color": a,
                 "alpha": [[0, 0.3], [1, 0]], "direction": "random"}
        return {
            "trail": [{"mode": "stream", "rate": 16, "particle": {**ghost, "lifetime": [0.5, 0.8],
                                                                  "size": [[0, 0.15], [1, 0.3]],
                                                                  "speed": [0.02, 0.08]}}],
            "muzzle": [{"count": 4, "particle": {**ghost, "lifetime": 0.4, "size": [[0, 0.2], [1, 0.5]],
                                                 "speed": [0.5, 1.2], "direction": "aim", "spread": 30}}],
            "hit": [{"count": 8, "particle": {**ghost, "lifetime": 0.6, "size": [[0, 0.3], [1, 0.7]],
                                              "speed": [0.6, 1.6]}}],
        }[part]
    if sig == "explosive":
        return {
            "trail": [stream(puff(1, "#4A4038", size=0.14, life=(0.4, 0.7), speed=(0.05, 0.2), direction="random",
                                  spread=0, alpha=0.3), 10, follow=False),
                      sparks(0, (0.2, 0.8), [[0, "#FFF4C0"], [1, a]], size=0.06, direction="random", spread=0,
                             life=(0.2, 0.4), mode="stream", rate=16)],
            "muzzle": [puff(5, "#F0ECE8", size=0.3, life=(0.4, 0.8), speed=(0.6, 1.6), spread=35, alpha=0.35)],
            "hit": [puff(10, "#F0ECE8", size=0.6 * big, life=(0.8, 1.3), speed=(1.0, 2.5), direction="random",
                         spread=0, alpha=0.4), glow(2.0 * big, a, life=0.25, glow_power=2.4)],
        }[part]
    if sig == "beast":
        return {
            "trail": [bubbles(0, (0.1, 0.4), size=0.06, life=(0.4, 0.8), direction="random", spread=0, colour=a,
                              mode="stream", rate=12, turbulence=1.6)],
            "muzzle": [bubbles(8, (1.5, 3.0), size=0.07, spread=45, colour=a),
                       droplets(5, (1.0, 2.5), b, spread=50)],
            "hit": [bubbles(14, (1.5, 4.0), size=0.09, direction="random", spread=0, colour=a),
                    puff(6, b, size=0.4 * big, life=(0.5, 0.9), speed=(0.8, 2.0), direction="random", spread=0,
                         alpha=0.35)],
        }[part]
    if sig == "pearl":
        return {
            "trail": [ribbon("#FFFFFF", 0.04, 30, alpha=0.95, glow_power=2.0),
                      stream(sparks(1, (0.05, 0.2), "#F4ECFF", size=0.05, direction="random", spread=0,
                                    life=(0.3, 0.6), drag=1.0), 16, follow=False)],
            "muzzle": [shell(0.5, "#F4ECFF", life=0.18, alpha=0.5)],
            "hit": [shell(1.0 * big, "#F4ECFF", life=0.25, alpha=0.6), droplets(10, (2.0, 4.0), "#FFFFFF",
                                                                                     spread=80)],
        }[part]
    if sig == "rail":
        return {
            "trail": [ribbon("#FFFFFF", 0.05, 32, alpha=1.0, glow_power=2.4, life=1.2),
                      {"mode": "stream", "rate": 30, "shape": {"type": "ring", "radius": 0.2, "axis": [0, 0, 1]},
                       "particle": {"type": "sprite", "texture": "spark", "material": "emissive", "glow": 2.0,
                                    "lifetime": [0.3, 0.6], "size": [[0, 0.05], [1, 0]], "color": a,
                                    "speed": [0.1, 0.4], "direction": "outward", "drag": 2.0}}],
            "muzzle": [ring(0.6, a, life=0.2, start=0.1), ring(1.0, b, life=0.25, start=0.1)],
            "hit": [sparks(18, (5.0, 10.0), a, size=0.08, direction="aim", spread=40), ring(1.8 * big, b, life=0.3)],
        }[part]
    if sig == "twin":
        return {
            "trail": [ribbon(b, round(weapon_width(weapon) * 0.7, 3), 12, alpha=0.5),
                      stream(sparks(2, (0.1, 0.3), a, size=0.06, direction="random", spread=0, life=(0.2, 0.4)),
                             10, follow=False)],
            "muzzle": [sparks(6, (4.0, 8.0), a, size=0.08, spread=25), sparks(6, (4.0, 8.0), b, size=0.08,
                                                                              spread=25)],
            "hit": [sparks(10, (2.0, 5.0), a, size=0.08, direction="random", spread=0),
                    sparks(10, (2.0, 5.0), b, size=0.08, direction="random", spread=0)],
        }[part]
    if sig == "revolver":
        chambers = ["#9FE8FF", "#FFB0D8", "#FFA040", "#8FDCFF", "#E8F8FF", "#C8C0FF"]
        return {
            "trail": [bubbles(0, (0.05, 0.25), size=0.05, life=(0.5, 0.9), direction="random", spread=0,
                              colour=a, mode="stream", rate=8)],
            "muzzle": [sparks(2, (4.0, 7.0), colour, size=0.07, spread=30) for colour in chambers],
            "hit": [bubbles(10, (1.0, 3.0), size=0.07, direction="random", spread=0, colour=a)],
        }[part]
    raise EffectError(f"{weapon.id}: unknown signature {sig!r}")


def _orbit_burst(colour, radius: float, speed: float, count: int) -> Emitter:
    """A ring of motes spinning out round a point (a coil)."""
    return {"count": count, "particle": {
        "type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.8, "lifetime": [0.3, 0.5],
        "size": [[0, 0.08], [1, 0]], "color": colour, "orbit": {"radius": radius, "speed": speed},
        "speed": [0.5, 1.2], "direction": "aim"}}


def wave_emitter(colour, size: float) -> Emitter:
    """An expanding ring of light (a shock ring as a sprite)."""
    return ring(size, colour, life=0.35, alpha=0.8, start=0.1)


def weapon_width(weapon: Weapon) -> float:
    """The width of a weapon's trail ribbon: its kind's, a little wider with rarity."""
    return round(WEAPON_KINDS[weapon.category].width * (1.0 + 0.1 * weapon.rank), 3)


def weapon_trail(weapon: Weapon) -> Effect:
    """A weapon's trail: its kind's ribbon in its colour, then per rarity sparks (Uncommon), a glow and rings
    (Rare), bubbles spiralling round the line (Epic), a second ribbon (Legendary), motes left hanging along the way
    (Mythic, a long trail), rainbow ribbons and rings (Supreme); and its signature on top."""
    kind = WEAPON_KINDS[weapon.category]
    r = weapon.rank
    a, b = weapon.accent, weapon.secondary
    length = min(MAX_RIBBON, kind.length + 2 * r + (8 if r >= 5 else 0))
    emitters: list[Emitter] = [ribbon([[0, "#FFFFFF"], [0.3, a], [1, b]] if r >= 2 else a, weapon_width(weapon),
                                      length, alpha=round(0.5 + 0.05 * r, 2), glow_power=round(1.0 + 0.2 * r, 2))]
    if r >= 1:
        emitters.append(stream(sparks(1, (0.1, 0.4), b, size=0.05 + 0.005 * r, direction="random", spread=0,
                                      life=(0.2, 0.4)), 6 + 4 * r, follow=False))
    if r >= 2:
        emitters.append({"mode": "stream", "rate": 6, "particle": {
            "type": "sprite", "texture": "soft", "material": "emissive", "glow": 1.4 + 0.15 * r, "lifetime": 0.3,
            "size": [[0, 0.25 + 0.04 * r], [1, 0.15]], "color": a, "alpha": [[0, 0.35], [1, 0]], "follow": True}})
        emitters.append({"mode": "stream", "rate": 3, "particle": {
            "type": "sprite", "texture": "ring", "material": "emissive", "glow": 1.4, "lifetime": 0.35,
            "size": [[0, 0.08], [1, 0.4]], "color": a, "alpha": [[0, 0.6], [1, 0]]}})
    if r >= 3:
        emitters.append(bubbles(0, (0.0, 0.05), size=0.04 + 0.006 * r, life=(0.4, 0.6), direction="random",
                                spread=0, drag=1.0, gravity=0.0, turbulence=0.1, follow=True, colour=a,
                                orbit=(0.14 + 0.02 * r, 540), mode="stream", rate=8 + 2 * r))
    if r >= 4:
        emitters.append(ribbon(b, round(weapon_width(weapon) * 2.2, 3), max(2, length - 4), alpha=0.28,
                               glow_power=1.2))
    if r >= 5:
        emitters.append(_linger(a, 10 + 2 * r, (1.4, 2.4)))
    if r >= 6:
        emitters.append(ribbon(RAINBOW, round(weapon_width(weapon) * 1.6, 3), MAX_RIBBON, alpha=0.6,
                               glow_power=1.8))
        emitters.append(_orbit_stream(RAINBOW, 0.3, -360, 6, texture="ring", size=0.14, life=(0.4, 0.6)))
    emitters.extend(signature(weapon, "trail"))
    effect: Effect = {"emitters": emitters}
    if weapon.signature == "singularity":
        # Lensing: the air round the core bends the world behind it all the way.
        effect["distortions"] = [{"shape": "sphere", "radius": 0.7, "strength": 0.25, "duration": 0.5,
                                  "follow": True, "loop": True}]
    return effect


CATEGORY_MUZZLES = {"bow": muzzle_bow, "crossbow": muzzle_crossbow, "pistol": muzzle_pistol,
                    "rifle": muzzle_rifle, "sniper": muzzle_sniper}
"""Each kind of weapon's muzzle, the base every weapon of the kind builds on."""

PALE_BLUES = ("#C8E8FF", "#BFD8FF")
"""The cool tints in the category muzzles' spark gradients: a weapon's secondary colour takes their place."""


def recolour(value, weapon: Weapon):
    """A category effect in a weapon's colours: near-white becomes its accent (keeping any alpha), the pale blues
    its secondary colour; white-hot cores and plain soap stay as they are."""
    if isinstance(value, dict):
        return {key: recolour(item, weapon) for key, item in value.items()}
    if isinstance(value, list):
        return [recolour(item, weapon) for item in value]
    if isinstance(value, str) and value.startswith("#"):
        if value.upper() == NEAR_WHITE:
            return weapon.accent
        if len(value) == 9 and value[3:].upper() == NEAR_WHITE[1:]:
            return argb(weapon.accent, int(value[1:3], 16))
        if value.upper() in PALE_BLUES:
            return weapon.secondary
    return value


def weapon_muzzle(weapon: Weapon) -> Effect:
    """A weapon's muzzle: its kind's muzzle in its colours (a bowstring's air ring, a crossbow's foam, a pistol's
    star, a rifle's lean jet, a sniper's heavy blast), its flash growing with rarity; then per rarity more sparks
    (Uncommon), a glow and a ring (Rare), bubbles spiralling out, bloom and ripples of air (Epic), a slight shake
    for the shooter (Legendary), a chromatic kick on powerful shots (Mythic; the game scales it with the shot's
    power), rainbow rings and a screen pulse (Supreme); and its signature on top."""
    kind = WEAPON_KINDS[weapon.category]
    r = weapon.rank
    a, b = weapon.accent, weapon.secondary
    lean = 0.6 if kind.rapid else 1.0
    base = recolour(CATEGORY_MUZZLES[weapon.category](), weapon)
    emitters: list[Emitter] = base["emitters"]
    grown = 1.0 + 0.12 * r
    base_flash = base["flash"]
    base_flash["size"] = [[time, round(size * grown, 3)] for time, size in base_flash["size"]]
    base_flash["glow"] = round(base_flash["glow"] + 0.15 * r, 2)
    effect: Effect = {"emitters": emitters, "flash": base_flash}
    # The air ripples of a kind's muzzle are a rarity layer: they come in at Epic with the rest of the bloom.
    category_ripples = base.get("distortions", [])
    if r >= 1:
        emitters.append(sparks(max(2, round((4 + 2 * r) * lean)), (kind.spark_speed[0] * 0.6,
                                                                    kind.spark_speed[1] * 0.6), b, size=0.06,
                               spread=40, life=(0.12, 0.28)))
    if r >= 2:
        emitters.append(ring(round(kind.flash * (0.9 + 0.1 * r), 3), a, life=0.2, alpha=0.8, start=0.15))
    if r >= 3:
        emitters.append(bubbles(max(3, round((4 + r) * lean)), (0.6, 1.4), size=0.05, life=(0.3, 0.6),
                                direction="aim", spread=25, colour=a, orbit=(0.18, 720)))
        emitters.append(glow(round(kind.flash * 1.4, 3), a, life=0.16, alpha=0.5, glow_power=2.6))
        bloom_ripple = {"shape": "sphere",
                        "radius": [[0, round(0.25 * kind.flash, 3)], [1, round(0.6 * kind.flash, 3)]],
                        "strength": [[0, 0.12], [1, 0]], "duration": 0.18}
        effect["distortions"] = category_ripples + [bloom_ripple]
    if r >= 4:
        effect["shake"] = {"strength": round(0.04 + 0.02 * (r - 4), 3), "radius": SHOOTER_RADIUS, "duration": 0.18}
    if r >= 5 and not kind.rapid:
        effect["pulse"] = {"aberration": round(0.2 + 0.1 * (r - 5), 2), "radius": SHOOTER_RADIUS, "duration": 0.22}
    if r >= 6:
        emitters.append(ring(round(kind.flash * 1.8, 3), RAINBOW, life=0.3, alpha=0.9, start=0.1))
        emitters.append({"count": 1, "delay": 0.05, "particle": {
            "type": "sprite", "texture": "ring", "material": "emissive", "glow": 2.0, "lifetime": 0.3,
            "size": [[0, 0.1], [1, round(kind.flash * 2.4, 3)]], "color": RAINBOW, "alpha": [[0, 0.7], [1, 0]]}})
        effect["pulse"] = {"aberration": 0.3, "vignette": 0.12, "radius": SHOOTER_RADIUS, "duration": 0.25}
    emitters.extend(signature(weapon, "muzzle"))
    return effect


def weapon_hit(weapon: Weapon) -> Effect:
    """A weapon's hit: a burst of its sparks and bubbles with a flash, then per rarity more sparks (Uncommon), a
    ring (Rare), a ripple and more bubbles (Epic), a shockwave and a shell of film (Legendary), motes that linger
    and a chromatic kick (Mythic), a big explosion with rainbow rings and a shake (Supreme); and its signature."""
    kind = WEAPON_KINDS[weapon.category]
    r = weapon.rank
    a, b = weapon.accent, weapon.secondary
    size = kind.hit * (1.0 + 0.12 * r)
    emitters: list[Emitter] = [
        sparks(8 + 3 * r, (2.0 * size, 5.0 * size), [[0, "#FFFFFF"], [1, a]], size=0.08, direction="aim",
               spread=70, life=(0.12, 0.3)),
        bubbles(4 + r, (0.8, 2.2), size=0.06, direction="random", spread=0, colour=a),
    ]
    effect: Effect = {"emitters": emitters,
                      "flash": flash([[0, argb("#FFFFFF", 220)], [0.4, argb(a, 180)], [1, argb(a, 0)]],
                                     [[0, round(0.3 * size, 3)], [1, round(0.8 * size, 3)]],
                                     duration=round(0.1 + 0.02 * r, 3), glow_power=round(1.8 + 0.15 * r, 2))}
    if r >= 1:
        emitters.append(sparks(6 + 2 * r, (1.5 * size, 3.5 * size), b, size=0.07, direction="random", spread=0,
                               life=(0.2, 0.4)))
    if r >= 2:
        emitters.append(ring(round(1.4 * size, 3), a, life=0.3, alpha=0.8, start=0.1))
    distortions = []
    if r >= 3:
        emitters.append(bubbles(6 + r, (1.0, 3.0), size=0.08, direction="random", spread=0, colour=b))
        distortions.append({"shape": "sphere", "radius": [[0, round(0.8 * size, 3)], [1, round(0.2 * size, 3)]],
                            "strength": [[0, 0.15], [1, 0]], "duration": 0.3})
    if r >= 4:
        distortions.append(wave(round(2.2 * size, 3), 0.2, duration=0.45, width=0.8))
        emitters.append(shell(round(1.2 * size, 3), a, life=0.25, alpha=0.5))
    if r >= 5:
        emitters.append({"count": 10 + 2 * r, "shape": {"type": "sphere", "radius": round(0.6 * size, 3)},
                         "particle": {"type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.6,
                                      "lifetime": [1.2, 2.0], "size": [[0, 0.07], [1, 0]], "color": [[0, a], [1, b]],
                                      "speed": [0.05, 0.25], "direction": "random", "drag": 1.0}})
        effect["pulse"] = {"aberration": 0.2, "radius": 6, "duration": 0.25}
    if r >= 6:
        emitters.append(shell(round(2.6 * size, 3), "#FFFFFF", life=0.35, alpha=0.6, start=0.05))
        emitters.append(ring(round(3.2 * size, 3), RAINBOW, life=0.5, alpha=0.9, start=0.05))
        emitters.append(sparks(30, (4.0 * size, 9.0 * size), RAINBOW, size=0.12, direction="random", spread=0,
                               life=(0.4, 0.8), drag=2.0))
        distortions.append(wave(round(4.0 * size, 3), 0.35, duration=0.6, width=1.4))
        effect["shake"] = {"strength": 0.3, "radius": 14, "duration": 0.4}
        effect["flash"]["size"] = [[0, round(0.8 * size, 3)], [1, round(2.6 * size, 3)]]
    if weapon.signature in ("abyss", "singularity"):
        # A tear in the air (abyss) or the pull of a collapsing core (singularity).
        distortions.append({"shape": "sphere", "radius": [[0, round(1.2 * size, 3)], [1, 0.1]],
                            "strength": [[0, 0.35], [1, 0]], "duration": 0.4})
    if distortions:
        effect["distortions"] = distortions
    emitters.extend(signature(weapon, "hit"))
    return effect


def trail_charged() -> Effect:
    """The second trail a fully charged shot draws over its own (tinted by the weapon): a wide bright ribbon and
    sparks streaming off it."""
    return {"emitters": [
        ribbon([[0, "#FFFFFF"], [1, NEAR_WHITE]], 0.28, 24, alpha=0.45, glow_power=2.0),
        stream(sparks(1, (0.3, 0.9), NEAR_WHITE, size=0.08, direction="random", spread=0, life=(0.3, 0.5)), 24,
               follow=False),
    ]}


def charged_flash() -> Effect:
    """The screen flash of a Supreme weapon's charged shot (tinted by the weapon): a blooming flash, a burst of
    rings and a strong pulse of the screen."""
    return {
        "emitters": [ring(3.0, RAINBOW, life=0.4, alpha=0.9, start=0.05), ring(2.0, NEAR_WHITE, life=0.3,
                                                                              alpha=0.9, start=0.05)],
        "flash": flash([[0, "#FFFFFFFF"], [0.3, argb(NEAR_WHITE, 220)], [1, argb(NEAR_WHITE, 0)]],
                       [[0, 1.5], [0.3, 4.0], [1, 5.0]], duration=0.3, glow_power=3.0),
        "pulse": {"aberration": 0.7, "vignette": 0.35, "radius": 8, "duration": 0.45},
        "shake": {"strength": 0.25, "radius": 6, "duration": 0.35},
    }


def crit_accent(rank: int) -> Effect:
    """A critical hit's accent by the weapon's rarity rank (tinted by the weapon): the critical flare grows with
    the weapon, a rainbow ring from Mythic up."""
    effect = crit()
    scale = 1.0 + 0.12 * rank
    effect["emitters"].append(ring(round(1.6 * scale, 3), RAINBOW if rank >= 5 else NEAR_WHITE, life=0.35,
                                   alpha=0.9, start=0.05))
    effect["emitters"].append(sparks(10 + 4 * rank, (3.0 * scale, 7.0 * scale), NEAR_WHITE, size=0.1,
                                     direction="random", spread=0, life=(0.25, 0.5)))
    return effect


# ---------------------------------------------------------------------------------------------------------------
# The catalogue and output
# ---------------------------------------------------------------------------------------------------------------

def catalogue() -> dict[str, Effect]:
    """Every effect by its name under ``fx/ranger/``."""
    effects: dict[str, Effect] = {
        "pop": pop(),
        "muzzle_charged": muzzle_charged(),
        "muzzle_energy": muzzle_energy(),
        "crit": crit(),
        "eject": eject(),
        "empty": empty(),
        "jam": jam(),
        "mode_switch": mode_switch(),
        "reload_done": reload_done(),
        "special": special(),
        "equip": equip(),
        "charge_1": charge(1),
        "charge_2": charge(2),
        "charge_3": charge(3),
        "charge_full": charge_full(),
        "draw_full": draw_full(),
        "charge_cancel": charge_cancel(),
        "split": split(),
        "critter_trail": critter_trail(),
        "critter_pop": critter_pop(),
    }
    for style in TRAIL_STYLES:
        effects[f"trail_{style}"] = trail(style)
    for style in HIT_STYLES:
        effects[f"hit_{style}"] = hit(style)
    for kind in FIELD_KINDS:
        effects[f"field_{kind}"] = field(kind)
    effects["trail_charged"] = trail_charged()
    effects["charged_flash"] = charged_flash()
    for rank, rarity in enumerate(RARITIES):
        effects[f"crit_{rarity.lower()}"] = crit_accent(rank)
    for weapon in load_weapons():
        effects[f"muzzle_{weapon.id}"] = weapon_muzzle(weapon)
        effects[f"trail_{weapon.id}"] = weapon_trail(weapon)
        effects[f"hit_{weapon.id}"] = weapon_hit(weapon)
    return effects


def render(effect: Effect) -> str:
    """The effect as the JSON text written to disk."""
    return json.dumps(effect, indent=2, ensure_ascii=False) + "\n"


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Write the ranger class's BubbleFX effects.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    parser.add_argument("--check", action="store_true",
                        help="only check that the files on disk are up to date")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    folder = args.resources / "assets" / MOD_ID / "fx" / FOLDER
    try:
        effects = catalogue()  # raises EffectError if the weapon sources cannot be read
        known = {f"{FOLDER}/{name}" for name in effects}
        for name, effect in effects.items():
            validate(name, effect, known)
    except EffectError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    stale = []
    for name, effect in effects.items():
        path = folder / f"{name}.json"
        text = render(effect)
        if args.check:
            if not path.exists() or path.read_text(encoding="utf-8") != text:
                stale.append(path)
            continue
        try:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
        except OSError as exc:
            print(f"error: could not write {path}: {exc}", file=sys.stderr)
            return 1
    if args.check:
        extra = sorted(p for p in folder.glob("*.json") if p.stem not in effects) if folder.exists() else []
        for path in stale:
            print(f"out of date: {path}", file=sys.stderr)
        for path in extra:
            print(f"not generated: {path}", file=sys.stderr)
        return 1 if stale or extra else 0
    print(f"wrote {len(effects)} effects to {folder}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
