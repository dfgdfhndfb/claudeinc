#!/usr/bin/env python3
"""The ranger's projectile VFX profiles (docs/ranger/VFX.md section 4) and everything they play.

Writes, from one description, so that the profiles, effects, sprites and sounds always agree:

* ``vfx/projectile/base/<archetype>.json`` - the visual languages of the brief's archetypes A-F (``bubble``,
  ``piercing``, ``explosive``, ``homing``, ``splitter``, ``living``) and of the projectile shapes they do not cover
  (``arrow``, ``bolt``, ``pearl``, ``harpoon``, ``dragon_bolt``, ``rail``, ``star``, ``singularity``, ``foam_glob``,
  ``giant_bubble``). Each has its own shells, model motion, trail layers and phase cues: a bubble squeezes and then
  bursts (A), a piercing shot flashes and leaves a wake where it passes through (B), an explosion is staged from
  contact through core, shell, wave, fragments and cloud to fading embers (C), a homing shot marks its target (D),
  a splitter grows segments and opens (E), a living shot tears its membrane and forms a creature (F);
* ``vfx/projectile/<weapon>.json`` for every weapon of ``RangerRoster`` (and ``<weapon>_charged.json`` for those
  whose full charge flies as another shape): ``extends`` its base, the weapon's palette (``palette.py`` and the
  server's ``RangerLooks``), its element's flavour and its rarity's layers - Common modest but complete, every
  rarity above adding shells, trail layers, cues and size, Supreme the full rainbow. Only what differs from the base
  is written; the generator checks that the merged profile is exactly what it described;
* ``vfx/projectile/special/<attack>.json`` - the five cinematic attacks (docs/ranger/VFX.md section 6): what each
  stage the server sends plays (``stages``) and their virtual projectiles' trails; and
  ``vfx/projectile/sovereign_handcannon/<look>.json`` - the four looks of Gate of Bubbles' volley;
* the Divine Tidebreaker's water arrow, its full draw's Tidebreaker Spear and the spear's two bubble looks
  (``divine_tidebreaker/giant_bubble``, ``mini_bubble``), with their own effects (``fx/ranger/vfx/tide``) and
  sounds (``ranger.vfx.special.tide_*``);
* ``fx/ranger/vfx/**.json`` - the BubbleFX effects the cues play (charge vortices, release flashes, impact cores,
  shock rings, fragments, after-glows, lock marks, shell openings, split segments, transformations, explosion
  stages) and each element style's trail motes, bursts and residue;
* ``textures/fx/vfx/*.png`` - the pixel sprites those effects draw (shards, flames, stars, runes, reticles,
  shock rings, swirls, segments...), white and grey so the game's tint colours them;
* ``sounds/ranger/vfx/**.ogg`` and their ``sounds.json`` entries and subtitles - the phase sounds (prepare, charge
  tick, full-charge signal, forming, release, flight, impact, explosion, fading residue) in eight characters (soap,
  frost, fire, space, portal, electric, living, radiant) and the archetype sounds (lock, pierce, ricochet, split,
  transform, squeeze) and the special attacks' own sounds, synthesized by ``tools/ranger_vfx_sounds.py``.

Everything is deterministic: no randomness without a seed (sounds are seeded by their id, as in
``generate_ranger_sounds.py``). Profiles, effects and sprites are rewritten every run (``--check`` compares them
with the files instead); Ogg files are written only when missing unless ``--force``, because Vorbis files are not
byte-identical between encodings.

Usage:
    python3 tools/ranger_vfx.py [--resources DIR] [--check] [--force] [--skip-sounds]
"""

from __future__ import annotations

import argparse
import copy
import json
import math
import re
import sys
import zlib
from dataclasses import dataclass, field, replace
from pathlib import Path
from typing import Callable

from PIL import Image

import ranger_fx
from ranger_fx import (NEAR_WHITE, RAINBOW, WHITE_HOT, EffectError, argb, bubbles, droplets, flash, glow, puff, ring,
                       shell, sparks)
from ranger_weapons.palette import PALETTES as WEAPON_PALETTES

MOD_ID = "bubblegun"
DEFAULT_RESOURCES = Path("src/main/resources")
REPO = Path(__file__).resolve().parents[1]
SPECS_JAVA = REPO / "src/main/java/com/example/bubblegun/ranger/core/RangerSpecs.java"
LANGUAGES = ("en_us", "ru_ru")

FX_FOLDER = "ranger/vfx"
"""Effects live in ``fx/ranger/vfx`` and are named ``ranger/vfx/<name>`` in profiles."""
SPRITE_FOLDER = "vfx"
"""Sprites live in ``textures/fx/vfx`` and are named ``vfx/<name>`` in effects."""
SOUND_PREFIX = "ranger.vfx"

Json = dict
Cue = dict
Emitter = dict
Effect = dict


class VfxError(ValueError):
    """Something the generator would write that the game would not read as intended."""


# ===============================================================================================================
# The profile format (mirrors VfxProfileParser): anything else would be a warning in the game, so it is an error
# here.
# ===============================================================================================================

PROFILE_KEYS = {"extends", "archetype", "palette", "model", "shells", "trail", "phases", "stages"}
MODEL_KEYS = {"scale", "wobble", "wobble_hertz", "spin"}
SHELL_KEYS = {"radius", "material", "color", "alpha", "wobble", "hertz", "pulse", "spin"}
TRAIL_KEYS = {"length", "layers", "emitters"}
LAYER_KEYS = {"kind", "width", "color", "alpha", "fade", "material", "count", "radius", "twist", "every",
              "min_quality"}
CUE_KEYS = {"at", "fx", "sound", "volume", "pitch", "scale", "strength", "tint", "follow", "repeat", "scale_by",
            "min_quality"}
PHASES = ["prepare", "charge", "charge_full", "release", "flight", "homing_lock", "pierce", "ricochet", "split",
          "transform", "impact", "explode", "residue", "fade"]
IMPACT_TARGETS = ["entity", "boss", "block", "liquid"]
LAYER_KINDS = {"core", "sheath", "bands", "afterimage"}
MATERIALS = {"additive", "emissive", "iridescent", "translucent"}
FOLLOWS = {"none", "projectile", "muzzle", "target"}
SCALE_BYS = {"none", "charge", "power", "target_size"}
QUALITIES = ["low", "medium", "high", "ultra"]
RAINBOW_TINT = "rainbow"
"""``VfxTint.RAINBOW``: a colour any profile may name, the hue running round with time (or along a trail)."""
MAX_PHASE_SECONDS = 15.0
"""``VfxTimeline.MAX_PHASE_SECONDS``: no cue may play later than this."""
MAX_REPEATS = 200
MIN_REPEAT = 0.02
MAX_TRAIL_SECONDS = 3.0
MAX_EXTENDS = 4
RANGES = {
    "model": {"scale": (0.05, 8.0), "wobble": (0.0, 0.6), "wobble_hertz": (0.0, 30.0), "spin": (-7200.0, 7200.0)},
    "shell": {"radius": (0.01, 8.0), "alpha": (0.0, 1.0), "wobble": (0.0, 0.6), "hertz": (0.0, 30.0),
              "pulse": (0.0, 1.0), "spin": (-7200.0, 7200.0)},
    "layer": {"alpha": (0.0, 1.0), "fade": (0.02, MAX_TRAIL_SECONDS), "count": (1, 8), "radius": (0.0, 2.0),
              "twist": (-7200.0, 7200.0), "every": (0.02, 1.0)},
    "cue": {"at": (0.0, MAX_PHASE_SECONDS), "volume": (0.0, 4.0), "pitch": (0.5, 2.0), "scale": (0.0, 16.0),
            "strength": (0.0, 4.0)},
}


def _check_number(where: str, value: object, low: float, high: float) -> None:
    if isinstance(value, bool) or not isinstance(value, (int, float)) or not math.isfinite(value):
        raise VfxError(f"{where} must be a finite number, is {value!r}")
    if not low <= value <= high:
        raise VfxError(f"{where} = {value} is outside {low}..{high}")


def _check_keys(where: str, value: dict, allowed: set[str]) -> None:
    unknown = set(value) - allowed
    if unknown:
        raise VfxError(f"{where}: unknown keys {sorted(unknown)}")


def _check_tint(where: str, value: object, palette: dict[str, str]) -> None:
    if not isinstance(value, str):
        raise VfxError(f"{where} must be a palette key or #RRGGBB")
    if value.startswith("#"):
        if not re.fullmatch(r"#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})", value):
            raise VfxError(f"{where}: {value} is not #RRGGBB or #AARRGGBB")
    elif value not in palette and value != RAINBOW_TINT:
        raise VfxError(f"{where} names {value!r}, which is not in the palette {sorted(palette)}")


def merge(base: Json, overlay: Json) -> Json:
    """``VfxProfileParser.merge``: objects merge key by key (the overlay winning), anything else is replaced."""
    merged = copy.deepcopy(base)
    for key, mine in overlay.items():
        theirs = merged.get(key)
        if isinstance(mine, dict) and isinstance(theirs, dict):
            merged[key] = merge(theirs, mine)
        else:
            merged[key] = copy.deepcopy(mine)
    return merged


def resolve(profile_id: str, profiles: dict[str, Json]) -> Json:
    """A profile with its ``extends`` chain merged in, as the game reads it.

    Raises:
        VfxError: if the chain names a missing profile, loops or is too deep.
    """
    seen = [profile_id]
    chain = [profiles[profile_id]]
    while "extends" in chain[-1]:
        parent = chain[-1]["extends"]
        if parent in seen or len(seen) > MAX_EXTENDS:
            raise VfxError(f"{profile_id}: extends chain {' > '.join(seen + [parent])} loops or is too deep")
        if parent not in profiles:
            raise VfxError(f"{profile_id}: extends unknown profile {parent}")
        seen.append(parent)
        chain.append(profiles[parent])
    resolved: Json = {}
    for layer in reversed(chain):
        own = {key: value for key, value in layer.items() if key != "extends"}
        resolved = merge(resolved, own)
    return resolved


def validate_profile(profile_id: str, profile: Json, effects: set[str], sounds: set[str]) -> None:
    """Check a resolved profile against ``VfxProfileParser``'s rules and against what exists.

    Args:
        profile_id: for messages.
        profile: the profile with its ``extends`` merged in.
        effects: every effect id that exists (``ranger/vfx/impact_core``).
        sounds: every sound id that exists (``ranger.vfx.fire.release``).

    Raises:
        VfxError: naming the profile and the place of the mistake.
    """
    where = profile_id
    _check_keys(where, profile, PROFILE_KEYS - {"extends"})
    palette = profile.get("palette", {})
    for key, colour in palette.items():
        if not isinstance(colour, str) or not re.fullmatch(r"#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})", colour):
            raise VfxError(f"{where}: palette colour {key} is not #RRGGBB")
    model = profile.get("model", {})
    _check_keys(where + ".model", model, MODEL_KEYS)
    for key, value in model.items():
        _check_number(f"{where}.model.{key}", value, *RANGES["model"][key])
    for index, shell_spec in enumerate(profile.get("shells", [])):
        place = f"{where}.shells[{index}]"
        _check_keys(place, shell_spec, SHELL_KEYS)
        for key, value in shell_spec.items():
            if key == "material":
                if value not in MATERIALS:
                    raise VfxError(f"{place}: unknown material {value}")
            elif key == "color":
                _check_tint(place + ".color", value, palette)
            else:
                _check_number(f"{place}.{key}", value, *RANGES["shell"][key])
    trail = profile.get("trail", {})
    _check_keys(where + ".trail", trail, TRAIL_KEYS)
    if "length" in trail:
        _check_number(where + ".trail.length", trail["length"], 0.0, MAX_TRAIL_SECONDS)
    for index, layer in enumerate(trail.get("layers", [])):
        place = f"{where}.trail.layers[{index}]"
        _check_keys(place, layer, LAYER_KEYS)
        if layer.get("kind") not in LAYER_KINDS:
            raise VfxError(f"{place}: kind must be one of {sorted(LAYER_KINDS)}")
        for key, value in layer.items():
            if key in ("kind",):
                continue
            if key == "material":
                if value not in MATERIALS:
                    raise VfxError(f"{place}: unknown material {value}")
            elif key == "color":
                _check_tint(place + ".color", value, palette)
            elif key == "min_quality":
                if value not in QUALITIES:
                    raise VfxError(f"{place}: min_quality {value}")
            elif key == "width":
                _check_width(place + ".width", value)
            else:
                _check_number(f"{place}.{key}", value, *RANGES["layer"][key])
    for index, emitter in enumerate(trail.get("emitters", [])):
        _check_cue(f"{where}.trail.emitters[{index}]", emitter, palette, effects, sounds)
    for stage, cues in profile.get("stages", {}).items():
        if stage not in SPECIAL_STAGES:
            raise VfxError(f"{where}: unknown stage {stage} (SpecialStage in lower case)")
        _check_phase(f"{where}.stage {stage}", cues, palette, effects, sounds)
    phases = profile.get("phases", {})
    for phase, cues in phases.items():
        if phase not in PHASES:
            raise VfxError(f"{where}: unknown phase {phase}")
        if phase == "impact":
            _check_keys(where + ".phases.impact", cues, set(IMPACT_TARGETS))
            for target, target_cues in cues.items():
                _check_phase(f"{where}.impact.{target}", target_cues, palette, effects, sounds)
        else:
            _check_phase(f"{where}.{phase}", cues, palette, effects, sounds)


def _check_width(where: str, value: object) -> None:
    if isinstance(value, (int, float)) and not isinstance(value, bool):
        _check_number(where, value, 0.0, 16.0)
        return
    if not isinstance(value, list) or not value:
        raise VfxError(f"{where}: a width is a number or [[t, value], ...]")
    last = -1.0
    for point in value:
        if not isinstance(point, list) or len(point) != 2:
            raise VfxError(f"{where}: a width point is [t, value]")
        time, amount = point
        _check_number(where + " t", time, 0.0, 1.0)
        _check_number(where + " value", amount, 0.0, 16.0)
        if time < last:
            raise VfxError(f"{where}: width points need rising t")
        last = time


def _check_phase(where: str, cues: object, palette: dict[str, str], effects: set[str], sounds: set[str]) -> None:
    if not isinstance(cues, list):
        raise VfxError(f"{where}: a phase is a list of cues")
    for index, cue_spec in enumerate(cues):
        _check_cue(f"{where}[{index}]", cue_spec, palette, effects, sounds)


def _check_cue(where: str, cue_spec: Cue, palette: dict[str, str], effects: set[str], sounds: set[str]) -> None:
    _check_keys(where, cue_spec, CUE_KEYS)
    if "fx" not in cue_spec and "sound" not in cue_spec:
        raise VfxError(f"{where}: a cue plays nothing")
    if "fx" in cue_spec and cue_spec["fx"] not in effects:
        raise VfxError(f"{where}: no effect {cue_spec['fx']}")
    if "sound" in cue_spec and cue_spec["sound"] not in sounds:
        raise VfxError(f"{where}: no sound {cue_spec['sound']}")
    for key in ("at", "volume", "pitch", "scale", "strength"):
        if key in cue_spec:
            _check_number(f"{where}.{key}", cue_spec[key], *RANGES["cue"][key])
    if cue_spec.get("scale", 1.0) <= 0.0:
        raise VfxError(f"{where}: a cue's scale must be above 0 (effects cannot play at size 0)")
    if "tint" in cue_spec:
        _check_tint(where + ".tint", cue_spec["tint"], palette)
    if cue_spec.get("follow", "none") not in FOLLOWS:
        raise VfxError(f"{where}: follow {cue_spec['follow']}")
    if cue_spec.get("scale_by", "none") not in SCALE_BYS:
        raise VfxError(f"{where}: scale_by {cue_spec['scale_by']}")
    if cue_spec.get("min_quality", "low") not in QUALITIES:
        raise VfxError(f"{where}: min_quality {cue_spec['min_quality']}")
    end = cue_spec.get("at", 0.0)
    if "repeat" in cue_spec:
        repeat = cue_spec["repeat"]
        _check_keys(where + ".repeat", repeat, {"every", "times"})
        if "times" not in repeat or "every" not in repeat:
            raise VfxError(f"{where}: a repeat needs both every and times (nothing repeats forever)")
        _check_number(where + ".repeat.every", repeat["every"], MIN_REPEAT, MAX_PHASE_SECONDS)
        _check_number(where + ".repeat.times", repeat["times"], 1, MAX_REPEATS)
        if int(repeat["times"]) != repeat["times"]:
            raise VfxError(f"{where}: repeat.times must be whole")
        end += repeat["every"] * (repeat["times"] - 1)
    if end > MAX_PHASE_SECONDS + 1e-6:
        raise VfxError(f"{where}: its last play is at {end:.2f} s, past {MAX_PHASE_SECONDS} s")


# ===============================================================================================================
# Pixel sprites (textures/fx/vfx): white and grey, hard pixel edges, a few stepped levels of light and alpha, so the
# game's tint colours them and they read as Minecraft pixels rather than smooth vector shapes.
# ===============================================================================================================

LEVELS: dict[str, tuple[int, int, int, int] | None] = {
    ".": None,
    "1": (255, 255, 255, 70),
    "2": (255, 255, 255, 140),
    "3": (226, 232, 238, 215),
    "4": (255, 255, 255, 255),
    "5": (168, 178, 192, 255),
}
"""Pixel levels: faint, soft, lit grey, white, shade (a darker grey for depth)."""

ASCII_SPRITES: dict[str, list[str]] = {
    "bolt": [
        "................",
        "..........444...",
        ".........443....",
        "........443.....",
        ".......443......",
        "......4444444...",
        ".......3444.....",
        "........443.....",
        ".......443......",
        "......443.......",
        ".....4444444....",
        "........344.....",
        ".......443......",
        "......43........",
        ".....3..........",
        "................",
    ],
    "glyph": [
        "................",
        "......4444......",
        ".....4....4.....",
        "....4..44..4....",
        "...4..4..4..4...",
        "...4.4....4.4...",
        "..44.4.44.4.44..",
        "..4..4.44.4..4..",
        "..4...4..4...4..",
        "..44...44...44..",
        "...4........4...",
        "...44......44...",
        "....44....44....",
        ".....444444.....",
        "................",
        "................",
    ],
}
"""Small sprites drawn pixel by pixel (16 x 16, ``LEVELS``)."""


def _image(size: int) -> Image.Image:
    return Image.new("RGBA", (size, size), (0, 0, 0, 0))


def _put(image: Image.Image, x: int, y: int, level: str) -> None:
    colour = LEVELS[level]
    if colour is not None and 0 <= x < image.width and 0 <= y < image.height:
        image.putpixel((x, y), colour)


def _from_ascii(rows: list[str]) -> Image.Image:
    size = len(rows)
    if any(len(row) != size for row in rows):
        raise VfxError("an ASCII sprite must be square")
    image = _image(size)
    for y, row in enumerate(rows):
        for x, level in enumerate(row):
            if level not in LEVELS:
                raise VfxError(f"unknown pixel level {level!r}")
            _put(image, x, y, level)
    return image


def _shard() -> Image.Image:
    """A crystal shard: a long diamond lying on the diagonal, its upper facet lit, its lower facet grey, with a
    pale rim."""
    image = _image(16)
    half_length, half_width = 8.2, 3.8
    for y in range(16):
        for x in range(16):
            px, py = x + 0.5 - 8.0, y + 0.5 - 8.0
            along = (px - py) / math.sqrt(2.0)
            across = (px + py) / math.sqrt(2.0)
            width = half_width * (1.0 - abs(along) / half_length)
            if width <= 0 or abs(across) > width:
                continue
            if abs(across) > width - 0.8:
                level = "2"
            elif across < 0:
                level = "4"
            else:
                level = "5" if along < 0 else "3"
            _put(image, x, y, level)
    return image


def _ember() -> Image.Image:
    """A tongue of flame: round at its base, narrowing to a tip that curls to one side, white-hot inside and
    softer at its rim."""
    image = _image(16)
    tip, base = 1.5, 14.5
    for y in range(16):
        for x in range(16):
            py = y + 0.5
            if not tip <= py <= base:
                continue
            rise = (base - py) / (base - tip)
            centre = 8.0 + 2.6 * rise ** 2.2 - 0.8 * math.sin(rise * math.pi)
            width = 5.6 * (1.0 - rise) ** 0.7
            if py > base - 3.0:
                width *= math.sqrt(max(0.0, (base - py) / 3.0)) * 0.35 + 0.65 * min(1.0, (base - py) / 3.0)
            offset = abs(x + 0.5 - centre)
            if offset > width:
                continue
            if offset > width - 1.0:
                level = "2" if rise > 0.6 else "3"
            elif offset < width * 0.5 and rise < 0.55:
                level = "4"
            else:
                level = "3"
            _put(image, x, y, level)
    return image


def _star() -> Image.Image:
    """A four-pointed glint: two-pixel rays fading in steps, a diamond core and short diagonal sparks."""
    image = _image(16)
    for y in range(16):
        for x in range(16):
            dx, dy = abs(x - 7.5), abs(y - 7.5)
            level = None
            if (dx < 1 and dy < 7.5) or (dy < 1 and dx < 7.5):
                reach = max(dx, dy)
                level = "4" if reach < 4 else "3" if reach < 6 else "2"
            if dx + dy < 3:
                level = "4"
            elif dx + dy < 4 and level is None:
                level = "3"
            if level is None and abs(dx - dy) < 0.6 and max(dx, dy) < 3.6:
                level = "2"
            if level is not None:
                _put(image, x, y, level)
    return image


def _hexagon() -> Image.Image:
    """A hexagonal cell outline, lit from the top (a segment of a shell, a honeycomb cell)."""
    image = _image(16)

    def inside(x: float, y: float, radius: float) -> bool:
        qx, qy = abs(x), abs(y)
        return qy <= radius * 0.866 and qx * 0.866 + qy * 0.5 <= radius * 0.866

    for y in range(16):
        for x in range(16):
            px, py = x - 7.5, y - 7.5
            if inside(px, py, 7.6) and not inside(px, py, 5.6):
                _put(image, x, y, "4" if py < 0 else "3")
            elif inside(px, py, 5.6) and not inside(px, py, 4.6):
                _put(image, x, y, "1")
    return image


def _foam() -> Image.Image:
    """A clump of foam: four overlapping blobs, lit top-left, shaded bottom-right."""
    image = _image(16)
    blobs = [(5.5, 9.0, 3.6), (10.5, 8.5, 3.1), (8.0, 5.0, 2.8), (11.0, 11.5, 2.3)]
    for y in range(16):
        for x in range(16):
            for cx, cy, radius in blobs:
                dx, dy = x + 0.5 - cx, y + 0.5 - cy
                if dx * dx + dy * dy <= radius * radius:
                    slope = (dx + dy) / radius
                    level = "4" if slope < -0.4 else "5" if slope > 0.8 else "3"
                    current = image.getpixel((x, y))
                    if current[3] == 0 or level == "4":
                        _put(image, x, y, level)
    return image


BAYER4 = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]
"""The 4 x 4 ordered-dither matrix: soft falloff drawn as a pattern of whole pixels."""


def _smoke() -> Image.Image:
    """A puff of smoke whose soft edge is an ordered dither of whole pixels, not a blur."""
    image = _image(16)
    for y in range(16):
        for x in range(16):
            distance = math.hypot(x + 0.5 - 8.0, y + 0.5 - 8.5) / 7.5
            density = 1.0 - distance
            if density <= 0:
                continue
            threshold = (BAYER4[y % 4][x % 4] + 0.5) / 16.0
            if density * 1.6 > threshold:
                level = "3" if density > 0.55 else "2" if density > 0.3 else "1"
                _put(image, x, y, level)
    return image


def _scale() -> Image.Image:
    """A dragon (or serpent) scale: a rounded shield, light at the top, a dark groove along its lower rim."""
    image = _image(16)
    for y in range(16):
        for x in range(16):
            px, py = x + 0.5, y + 0.5
            if py < 8.0:
                inside = 2.0 <= px <= 14.0 and py >= 2.0
                edge = px < 3.0 or px > 13.0 or py < 3.0
            else:
                reach = math.hypot(px - 8.0, py - 8.0)
                inside = reach <= 6.0
                edge = reach > 5.0
            if not inside:
                continue
            if edge:
                _put(image, x, y, "5")
            elif py < 6.0 or (px < 6.0 and py < 9.0):
                _put(image, x, y, "4")
            else:
                _put(image, x, y, "3")
    return image


def _eye() -> Image.Image:
    """A creature's eye: an almond outline, a lit iris and a slit pupil with a glint."""
    image = _image(16)
    for y in range(16):
        for x in range(16):
            px, py = x + 0.5 - 8.0, y + 0.5 - 8.0
            half = 4.6 * (1.0 - (px / 7.6) ** 2)
            if half <= 0 or abs(py) > half:
                continue
            if abs(py) > half - 1.0:
                level = "5"
            elif abs(px) < 1.0 and abs(py) < 3.2:
                level = "5"
            elif px * px + py * py < 10.0:
                level = "3"
            else:
                level = "4"
            _put(image, x, y, level)
    _put(image, 6, 6, "4")
    return image


def _ring_sprite(radius: float, thickness: float, *, faint_radius: float = 0.0, dither_radius: float = 0.0,
                 notches: int = 0, ticks: int = 0) -> Image.Image:
    """A 32-pixel ring: a bright band, optionally a faint inner ring, a dithered outer halo, notches pointing out
    and tick marks inside."""
    image = _image(32)
    for y in range(32):
        for x in range(32):
            px, py = x + 0.5 - 16.0, y + 0.5 - 16.0
            reach = math.hypot(px, py)
            angle = math.degrees(math.atan2(py, px)) % 360.0
            level = None
            if abs(reach - radius) <= thickness / 2:
                level = "4" if abs(reach - radius) <= thickness / 4 + 0.25 else "3"
            elif faint_radius and abs(reach - faint_radius) <= 0.5:
                level = "2"
            elif dither_radius and abs(reach - dither_radius) <= 0.9 and (x + y) % 2 == 0:
                level = "1"
            if notches and level is None and radius + thickness / 2 <= reach <= radius + thickness / 2 + 3:
                step = 360.0 / notches
                if min(angle % step, step - angle % step) < 5.5:
                    level = "3"
            if ticks and level is None and abs(reach - (radius - thickness - 2.5)) <= 0.6:
                step = 360.0 / ticks
                if min((angle + step / 2) % step, step - (angle + step / 2) % step) < 7.0:
                    level = "2"
            if level is not None:
                _put(image, x, y, level)
    return image


def _lock() -> Image.Image:
    """A target lock: four corner brackets, a diamond at the centre and four ticks pointing in."""
    image = _image(32)
    for corner_x, corner_y, step_x, step_y in ((2, 2, 1, 1), (29, 2, -1, 1), (2, 29, 1, -1), (29, 29, -1, -1)):
        for along in range(9):
            for across in range(2):
                _put(image, corner_x + step_x * along, corner_y + step_y * across, "4")
                _put(image, corner_x + step_x * across, corner_y + step_y * along, "4")
            _put(image, corner_x + step_x * along, corner_y + step_y * 2, "1")
            _put(image, corner_x + step_x * 2, corner_y + step_y * along, "1")
    for y in range(32):
        for x in range(32):
            reach = abs(x + 0.5 - 16.0) + abs(y + 0.5 - 16.0)
            if 2.5 <= reach <= 4.0:
                _put(image, x, y, "4")
            elif reach < 2.5:
                _put(image, x, y, "2")
    for offset in range(4):
        for x, y in ((15 + offset % 2, 7 + offset // 2), (15 + offset % 2, 23 + offset // 2),
                     (7 + offset // 2, 15 + offset % 2), (23 + offset // 2, 15 + offset % 2)):
            _put(image, x, y, "3")
    return image


def _swirl() -> Image.Image:
    """Three spiral arms wound towards a bright centre: a vortex, a singularity, a charge being drawn in."""
    image = _image(32)
    for arm in range(3):
        start = arm * 2.0 * math.pi / 3.0
        steps = 220
        for index in range(steps):
            turn = index / steps * 2.4 * math.pi
            reach = 1.5 + turn * 1.85
            if reach > 15.0:
                break
            x = 16.0 + reach * math.cos(start + turn)
            y = 16.0 + reach * math.sin(start + turn)
            width = 1.6 - reach / 15.0
            level = "4" if reach < 7 else "3" if reach < 11 else "2"
            for oy in range(-1, 2):
                for ox in range(-1, 2):
                    if math.hypot(ox, oy) <= width:
                        _put(image, int(x) + ox, int(y) + oy, level)
    for y in range(14, 18):
        for x in range(14, 18):
            _put(image, x, y, "4")
    return image


def _segment() -> Image.Image:
    """A curved segment of a shell (a quarter of a ring, square-cut ends): what opens when a projectile splits or
    a membrane tears."""
    image = _image(32)
    for y in range(32):
        for x in range(32):
            px, py = x + 0.5 - 6.0, y + 0.5 - 16.0
            reach = math.hypot(px, py)
            angle = math.degrees(math.atan2(py, px))
            if abs(angle) <= 48 and 13.0 <= reach <= 21.0:
                if reach > 19.5 or abs(angle) > 44:
                    level = "5"
                elif reach < 14.5:
                    level = "3"
                else:
                    level = "4"
                _put(image, x, y, level)
    return image


def _flare() -> Image.Image:
    """A release or impact flare: long horizontal and vertical rays narrowing in steps, short diagonals and a hot
    square core."""
    image = _image(32)
    for y in range(32):
        for x in range(32):
            dx, dy = abs(x + 0.5 - 16.0), abs(y + 0.5 - 16.0)
            level = None
            for along, across in ((dx, dy), (dy, dx)):
                width = 2.0 if along < 6 else 1.0
                if across < width and along < 15.5:
                    candidate = "4" if along < 5 else "3" if along < 9 else "2" if along < 13 else "1"
                    if level is None or candidate < level:
                        level = candidate
            if level is None and abs(dx - dy) < 0.8 and max(dx, dy) < 6.0:
                level = "2"
            if max(dx, dy) < 2.0:
                level = "4"
            elif max(dx, dy) < 3.0 and level is None:
                level = "3"
            if level is not None:
                _put(image, x, y, level)
    return image


def _crest() -> Image.Image:
    """An ocean wave's crest curling over: a thick band winding in on itself, foam-white on its outer edge, its
    body lit and shaded, a heavy swell under it and spray flying off the curl."""
    image = _image(32)
    cx, cy = 15.0, 14.0
    steps = 160
    for index in range(steps):
        t = index / (steps - 1)
        angle = -0.15 * math.pi + t * 1.65 * math.pi
        reach = 11.5 - 6.5 * t
        width = 4.2 - 3.0 * t
        x = cx + reach * math.cos(angle)
        y = cy + reach * math.sin(angle) * 0.9
        nx, ny = math.cos(angle), math.sin(angle)
        for offset in range(-int(width * 2), int(width * 2) + 1):
            depth = offset / 2.0
            if abs(depth) > width:
                continue
            px, py = int(round(x + nx * depth)), int(round(y + ny * depth))
            level = "4" if depth > width - 1.1 else "5" if depth < -width + 1.0 else "3"
            if level == "3" or image.getpixel((min(31, max(0, px)), min(31, max(0, py))))[3] == 0:
                _put(image, px, py, level)
    for x in range(32):
        top = 24 + round(1.5 * math.sin(x / 3.0))
        for y in range(top, 30):
            _put(image, x, y, "4" if y == top else "3" if y < top + 3 else "5")
    for x, y in ((9, 4), (7, 6), (12, 3), (5, 9), (10, 7)):
        _put(image, x, y, "4")
        _put(image, x + 1, y, "2")
    return image


def _drop() -> Image.Image:
    """A drop of water: a round belly drawn up to a point, lit at its upper left, shaded at its lower right, with
    a glint."""
    image = _image(16)
    for y in range(16):
        for x in range(16):
            px, py = x + 0.5, y + 0.5
            if py >= 9.5:
                inside = math.hypot(px - 8.0, py - 9.5) <= 4.6
            else:
                half = 4.6 * max(0.0, (py - 1.5) / 8.0) ** 0.8
                inside = abs(px - 8.0) <= half and py >= 1.5
            if not inside:
                continue
            slope = (px - 8.0) + (py - 10.0)
            _put(image, x, y, "5" if slope > 3.5 else "4" if slope < -4.0 else "3")
    for x, y in ((6, 8), (6, 9), (7, 7)):
        _put(image, x, y, "4")
    return image


def _tilt_ring() -> Image.Image:
    """A ring of soap film seen at a slant: a tilted ellipse, its near half bright and thick, its far half thin,
    with a few glints along it."""
    image = _image(32)
    tilt = math.radians(-20.0)
    for y in range(32):
        for x in range(32):
            px, py = x + 0.5 - 16.0, y + 0.5 - 16.0
            u = px * math.cos(tilt) - py * math.sin(tilt)
            v = px * math.sin(tilt) + py * math.cos(tilt)
            value = math.hypot(u / 14.0, v / 5.5)
            near = v > 0
            if abs(value - 1.0) < (0.11 if near else 0.06):
                _put(image, x, y, "4" if near else "2")
            elif near and abs(value - 0.86) < 0.05:
                _put(image, x, y, "1")
    for x, y in ((5, 19), (16, 22), (26, 15)):
        _put(image, x, y, "4")
    return image


def _vortex() -> Image.Image:
    """A whirlpool of water: three thick arms curling into a bright eye, foam beads at their outer tips."""
    image = _image(32)
    for arm in range(3):
        start = arm * 2.0 * math.pi / 3.0
        for index in range(150):
            t = index / 149
            angle = start + t * 1.7 * math.pi
            reach = 2.0 + t * 12.5
            width = 2.4 - 1.4 * t
            x = 16.0 + reach * math.cos(angle)
            y = 16.0 + reach * math.sin(angle)
            for oy in range(-3, 4):
                for ox in range(-3, 4):
                    distance = math.hypot(ox, oy)
                    if distance <= width:
                        _put(image, int(x) + ox, int(y) + oy, "4" if distance < width * 0.45 else "3")
        tip = start + 1.7 * math.pi
        _put(image, int(16.0 + 15.0 * math.cos(tip)), int(16.0 + 15.0 * math.sin(tip)), "4")
    for y in range(14, 18):
        for x in range(14, 18):
            _put(image, x, y, "4")
    return image


SPRITES: dict[str, Callable[[], Image.Image]] = {
    "shard": _shard,
    "ember": _ember,
    "bolt": lambda: _from_ascii(ASCII_SPRITES["bolt"]),
    "glyph": lambda: _from_ascii(ASCII_SPRITES["glyph"]),
    "star": _star,
    "hex": _hexagon,
    "foam": _foam,
    "smoke": _smoke,
    "scale": _scale,
    "eye": _eye,
    "shock": lambda: _ring_sprite(12.5, 3.2, faint_radius=9.0, dither_radius=14.6),
    "runering": lambda: _ring_sprite(11.5, 2.2, notches=8, ticks=8),
    "lock": _lock,
    "swirl": _swirl,
    "segment": _segment,
    "flare": _flare,
    "crest": _crest,
    "drop": _drop,
    "tilt_ring": _tilt_ring,
    "vortex": _vortex,
}
"""Every sprite by name (``textures/fx/vfx/<name>.png``)."""

SPRITE_MCMETA = {"texture": {"blur": False, "clamp": True}}
"""Pixel sprites are sampled without blur, as the other BubbleFX textures."""


def tex(name: str) -> str:
    """A VFX sprite's texture name as an effect writes it."""
    if name not in SPRITES:
        raise VfxError(f"no sprite {name}")
    return f"{SPRITE_FOLDER}/{name}"


# ===============================================================================================================
# Effect building blocks (on top of ranger_fx's sparks/glow/ring/bubbles/droplets/puff/shell/flash/wave)
# ===============================================================================================================

GREY = "#C6D0DA"
"""A light grey for the darker parts of tinted effects (smoke, debris), so the tint still shows."""
SHADE = "#8C98A6"
FIRE = [[0, "#FFFFFF"], [0.15, "#FFF0A0"], [0.45, "#FF9A2A"], [0.8, "#E0401E"], [1, "#6A1410"]]
"""Fire's colours over a flame's life: white-hot to deep red (fire effects keep their own colours)."""
SMOKE = [[0, "#5A4A44"], [1, "#2A2422"]]


def sprite(texture: str, life: float | tuple[float, float], size, colour, *, count: int = 1,
           material: str | None = None, glow_power: float = 1.6, alpha=None, speed: tuple[float, float] | None = None,
           direction=None, spread: float = 0.0, gravity: float = 0.0, drag: float = 0.0, turbulence: float = 0.0,
           spin: tuple[float, float] | None = None, shape: dict | None = None, speed_over_life=None,
           orbit: tuple[float, float] | None = None, follow: bool = False, collide: bool = False,
           bounce: float = 0.0, delay: float = 0.0, rate: float = 0.0, duration: float = 0.0,
           kind: str = "sprite", film: float | None = None) -> Emitter:
    """One emitter of sprites (or, by ``kind``, soap bubbles or film shells): a burst of ``count``, or a stream of
    ``rate`` a second for ``duration`` seconds when ``rate`` is given. Sprites are emissive unless ``material``
    says otherwise; bubbles and shells are soap film (their texture and material come from the engine). Only the
    keys that differ from the format's defaults are written."""
    particle: dict = {"type": kind, "lifetime": list(life) if isinstance(life, tuple) else life}
    if kind == "sprite":
        particle["texture"] = texture
        particle["material"] = material or "emissive"
        particle["glow"] = glow_power
    elif material is not None:
        particle["material"] = material
    particle["size"] = size
    particle["color"] = colour
    if alpha is not None:
        particle["alpha"] = alpha
    if speed is not None:
        particle["speed"] = list(speed)
    if direction is not None:
        particle["direction"] = direction
    if spread:
        particle["spread"] = spread
    for key, value in (("gravity", gravity), ("drag", drag), ("turbulence", turbulence), ("bounce", bounce)):
        if value:
            particle[key] = value
    if spin is not None:
        particle["spin"] = list(spin)
    if speed_over_life is not None:
        particle["speed_over_life"] = speed_over_life
    if orbit is not None:
        particle["orbit"] = {"radius": orbit[0], "speed": orbit[1]}
    if follow:
        particle["follow"] = True
    if collide:
        particle["collide"] = True
    if film is not None:
        particle["thickness"] = film
    emitter: Emitter = {"particle": particle}
    if shape is not None:
        emitter["shape"] = shape
    if rate:
        emitter["mode"] = "stream"
        emitter["rate"] = rate
        emitter["duration"] = duration
    else:
        emitter["count"] = count
    if delay:
        emitter["delay"] = delay
    return emitter


def sphere(radius: float, surface: bool = False) -> dict:
    """A ball (or its surface) to emit in."""
    result: dict = {"type": "sphere", "radius": radius}
    if surface:
        result["surface"] = True
    return result


def disc(radius: float, axis: tuple[float, float, float] = (0, 1, 0)) -> dict:
    """A circle to emit on, square to ``axis`` (level by default)."""
    return {"type": "ring", "radius": radius, "axis": list(axis)}


def inward(texture: str, count: int, radius: float, life: float, size: float, colour, *, delay: float = 0.0,
           rate: float = 0.0, duration: float = 0.0, glow_power: float = 1.8) -> Emitter:
    """Sprites born on a sphere's surface flying in to its centre over their life: energy being drawn in."""
    return sprite(texture, life, [[0, size * 0.4], [0.6, size], [1, 0]], colour, count=count, glow_power=glow_power,
                  speed=(radius / life * 0.9, radius / life), direction="outward",
                  speed_over_life=[[0, -1], [1, -1]], shape=sphere(radius, True), delay=delay, rate=rate,
                  duration=duration)


def distortion(shape: str, radius, strength, duration: float, *, width: float = 0.5, noise: float = 0.0,
               offset: tuple[float, float, float] | None = None) -> dict:
    """A bend of the air (never looping: phase effects end on their own)."""
    result = {"shape": shape, "radius": radius, "strength": strength, "duration": duration}
    if shape in ("ring", "ring_wave", "cylinder"):
        result["width"] = width
    if noise:
        result["noise"] = noise
    if offset is not None:
        result["offset"] = list(offset)
    return result


def timed(emitter: Emitter, seconds: float) -> Emitter:
    """A stream that stops after ``seconds`` (a phase effect must end by itself)."""
    if emitter.get("mode") != "stream" or seconds <= 0:
        raise VfxError("only a stream can be timed, and for a positive time")
    emitter["duration"] = seconds
    return emitter


def white_flash(size_from: float, size_to: float, duration: float, *, glow_power: float = 2.2,
                alpha: int = 230, colour: str = WHITE_HOT) -> dict:
    """A bright bloom fading from ``colour`` (tinted by the game)."""
    return flash([[0, argb(colour, alpha)], [1, argb(colour, 0)]], [[0, size_from], [1, size_to]],
                 duration=duration, glow_power=glow_power)


# ===============================================================================================================
# Shared phase effects (fx/ranger/vfx/<name>): near white, tinted by the profile's palette through the cue's tint.
# Played once where the cue says (VfxDirector spawns them), so every stream has a duration and nothing loops.
# ===============================================================================================================

def _fx_prepare() -> dict[str, Effect]:
    return {
        "prepare_glint": {"emitters": [
            glow(0.32, NEAR_WHITE, life=0.45, alpha=0.55, growth=1.5),
            sprite("spark", (0.3, 0.45), [[0, 0.02], [0.5, 0.06], [1, 0]], WHITE_HOT, rate=16, duration=0.45,
                   orbit=(0.32, 300), glow_power=1.8),
            sprite(tex("runering"), 0.45, [[0, 0.2], [1, 0.55]], NEAR_WHITE, alpha=[[0, 0], [0.4, 0.55], [1, 0]],
                   spin=(120, 120), glow_power=1.4),
        ]},
        "prepare_mech": {"emitters": [
            sparks(7, (1.0, 2.6), WHITE_HOT, size=0.05, life=(0.1, 0.22), direction="random", spread=0),
            puff(2, GREY, size=0.16, life=(0.3, 0.5), speed=(0.2, 0.5), direction="random", spread=0, alpha=0.25),
            sprite(tex("glyph"), 0.3, [[0, 0.1], [1, 0.22]], NEAR_WHITE, alpha=[[0, 0.7], [1, 0]],
                   glow_power=1.3),
        ]},
        "prepare_bubbles": {"emitters": [
            timed(bubbles(0, (0.0, 0.1), size=0.05, life=(0.5, 0.8), direction="random", spread=0, drag=1.0,
                          gravity=0.0, turbulence=0.3, orbit=(0.3, 240), mode="stream", rate=10), 0.5),
            glow(0.25, NEAR_WHITE, life=0.4, alpha=0.4),
        ]},
        "prepare_heat": {"emitters": [
            sprite(tex("ember"), (0.35, 0.6), [[0, 0.08], [1, 0.02]], NEAR_WHITE, rate=14, duration=0.5,
                   speed=(0.3, 0.8), direction=[0, 1, 0], spread=30, gravity=-1.5, shape=sphere(0.25)),
            glow(0.3, NEAR_WHITE, life=0.5, alpha=0.45),
        ], "distortions": [distortion("cylinder", 0.3, 0.05, 0.6, width=0.8, noise=0.6)]},
        "prepare_lens": {"emitters": [
            inward("spark", 0, 0.9, 0.35, 0.06, WHITE_HOT, rate=26, duration=0.5),
            sprite(tex("swirl"), 0.5, [[0, 0.6], [1, 0.25]], NEAR_WHITE, alpha=[[0, 0], [0.4, 0.5], [1, 0]],
                   spin=(-300, -300), glow_power=1.4),
        ], "distortions": [distortion("sphere", [[0, 0.5], [1, 0.25]], 0.08, 0.5, noise=0.4)]},
    }


def _fx_charge() -> dict[str, Effect]:
    return {
        "charge_vortex": {"emitters": [
            inward("spark", 0, 0.7, 0.3, 0.06, WHITE_HOT, rate=34, duration=0.3),
            sprite(tex("runering"), 0.3, [[0, 0.9], [1, 0.3]], NEAR_WHITE, alpha=[[0, 0], [0.3, 0.6], [1, 0]],
                   spin=(240, 240), glow_power=1.5),
            glow(0.22, NEAR_WHITE, life=0.3, alpha=0.4, growth=1.2),
        ]},
        "charge_core": {"emitters": [
            sprite("soft", 0.35, [[0, 0.18], [0.6, 0.36], [1, 0.3]], NEAR_WHITE,
                   alpha=[[0, 0.2], [0.5, 0.55], [1, 0]], glow_power=2.0),
            sprite("spark", 0.35, [[0, 0.08], [0.5, 0.14], [1, 0]], WHITE_HOT, spin=(-200, 200), glow_power=2.2),
        ]},
        "charge_bubbles": {"emitters": [
            sprite("bubble", (0.3, 0.4), [[0, 0.07], [1, 0.03]], NEAR_WHITE, kind="bubble", rate=12,
                   duration=0.3, speed=(1.6, 2.0), direction="outward", speed_over_life=[[0, -1], [1, -1]],
                   shape=sphere(0.6, True)),
            timed(bubbles(0, (0.0, 0.05), size=0.05, life=(0.4, 0.6), direction="random", spread=0, drag=1.0,
                          gravity=0.0, turbulence=0.2, orbit=(0.28, 320), mode="stream", rate=8, pop=False), 0.3),
            glow(0.2, NEAR_WHITE, life=0.3, alpha=0.35),
        ]},
        "charge_rings": {"emitters": [
            sprite("ring", 0.28, [[0, 0.7], [1, 0.2]], NEAR_WHITE, alpha=[[0, 0], [0.3, 0.8], [1, 0]],
                   delay=delay, glow_power=1.6) for delay in (0.0, 0.08, 0.16)
        ] + [inward("spark", 8, 0.5, 0.25, 0.05, WHITE_HOT)]},
        "charge_unstable": {"emitters": [
            sprite("spark", (0.06, 0.16), [[0, 0.08], [1, 0]], WHITE_HOT, count=10, speed=(0.8, 2.5),
                   direction="random", turbulence=6.0, glow_power=2.0, shape=sphere(0.3)),
            sprite(tex("bolt"), (0.05, 0.1), 0.18, NEAR_WHITE, count=2, spin=(-720, 720), shape=sphere(0.35),
                   glow_power=2.0),
            sprite("soft", 0.3, 0.35, NEAR_WHITE, alpha=[[0, 0.5], [0.2, 0.1], [0.4, 0.45], [0.7, 0.15], [1, 0]],
                   glow_power=1.8),
        ]},
        "charge_scan": {"emitters": [
            sprite(tex("lock"), 0.3, [[0, 0.75], [1, 0.55]], NEAR_WHITE, alpha=[[0, 0], [0.3, 0.6], [1, 0]],
                   spin=(360, 360), glow_power=1.5),
            sprite("spark", 0.3, [[0, 0.06], [1, 0]], WHITE_HOT, count=4, orbit=(0.4, 900), glow_power=1.8),
        ]},
        "charge_heartbeat": {"emitters": [
            sprite("soft", 0.18, [[0, 0.2], [0.3, 0.42], [1, 0.3]], NEAR_WHITE, alpha=[[0, 0.6], [1, 0]],
                   glow_power=1.8),
            sprite("soft", 0.18, [[0, 0.18], [0.3, 0.34], [1, 0.26]], NEAR_WHITE, alpha=[[0, 0.45], [1, 0]],
                   delay=0.14, glow_power=1.6),
            droplets(2, (0.3, 0.8), "#F4F8FC", size=0.04, life=(0.3, 0.5), direction="random", spread=0,
                     gravity=5.0),
        ]},
        "charge_heat": {"emitters": [
            sprite(tex("ember"), (0.25, 0.45), [[0, 0.09], [1, 0.02]], FIRE, rate=20, duration=0.3,
                   speed=(0.4, 1.2), direction=[0, 1, 0], spread=35, gravity=-2.0, shape=sphere(0.3)),
            sprite("soft", 0.3, 0.3, "#FFB060", alpha=[[0, 0.35], [1, 0]], glow_power=2.0),
        ], "distortions": [distortion("cylinder", 0.3, 0.06, 0.35, width=0.9, noise=0.7)]},
        "charge_lens": {"emitters": [
            inward("spark", 0, 0.9, 0.3, 0.05, WHITE_HOT, rate=30, duration=0.3),
            sprite(tex("swirl"), 0.3, [[0, 0.7], [1, 0.3]], NEAR_WHITE, alpha=[[0, 0], [0.3, 0.55], [1, 0]],
                   spin=(-420, -420), glow_power=1.5),
        ], "distortions": [distortion("sphere", [[0, 0.45], [1, 0.3]], 0.08, 0.35, noise=0.3)]},
        "charge_twinkle": {"emitters": [
            sprite(tex("star"), (0.15, 0.3), [[0, 0], [0.5, 0.12], [1, 0]], WHITE_HOT, count=4,
                   shape=sphere(0.45, True), spin=(-90, 90), glow_power=2.2),
            inward("soft", 6, 0.5, 0.3, 0.06, NEAR_WHITE),
        ]},
        "charge_distort": {"distortions": [distortion("sphere", [[0, 0.35], [0.5, 0.5], [1, 0.4]], 0.07, 0.4,
                                                      noise=0.5)]},
    }


def _fx_charge_full_and_release() -> dict[str, Effect]:
    effects: dict[str, Effect] = {
        "charge_full_flare": {"emitters": [
            sprite(tex("flare"), 0.25, [[0, 0.4], [0.3, 1.2], [1, 0.8]], WHITE_HOT, alpha=[[0, 1], [1, 0]],
                   glow_power=2.6),
            ring(1.0, NEAR_WHITE, life=0.28, alpha=0.9, start=0.1),
            sparks(16, (2.5, 5.0), WHITE_HOT, size=0.08, direction="random", spread=0, life=(0.2, 0.4)),
        ], "flash": white_flash(0.4, 1.1, 0.15, glow_power=2.4)},
        "charge_full_rings": {"emitters": [
            sprite(tex("runering"), 0.4, [[0, 0.3], [1, 1.6]], NEAR_WHITE, alpha=[[0, 0.9], [1, 0]],
                   spin=(180, 180), delay=delay, glow_power=1.8) for delay in (0.0, 0.1)
        ], "distortions": [distortion("ring_wave", [[0, 0.2], [1, 1.6]], [[0, 0.12], [1, 0]], 0.35,
                                      width=0.4)]},
        "form_shell": {"emitters": [
            sprite("soft", 0.14, [[0, 0.8], [1, 0.15]], NEAR_WHITE, kind="shell", alpha=[[0, 0.1], [1, 0.6]]),
            inward("spark", 14, 0.6, 0.13, 0.05, WHITE_HOT),
            sprite("soft", 0.16, [[0, 0.1], [1, 0.32]], WHITE_HOT, alpha=[[0, 0.4], [0.8, 0.9], [1, 0]],
                   glow_power=2.2),
        ]},
        "release_flash": {"emitters": [
            sprite(tex("flare"), 0.12, [[0, 0.4], [0.3, 1.4], [1, 1.0]], WHITE_HOT, alpha=[[0, 1], [1, 0]],
                   glow_power=2.6),
            ring(0.9, NEAR_WHITE, life=0.2, alpha=0.85, start=0.15),
            sparks(14, (8.0, 14.0), [[0, WHITE_HOT], [1, NEAR_WHITE]], size=0.08, spread=18, life=(0.08, 0.2)),
            glow(0.5, NEAR_WHITE, life=0.14, alpha=0.9, glow_power=2.4),
        ], "flash": white_flash(0.4, 1.0, 0.1, glow_power=2.2)},
        "release_impulse": {"emitters": [
            sprite("ring", 0.25, [[0, 0.2], [1, 1.4]], NEAR_WHITE, alpha=[[0, 0.85], [1, 0]], delay=delay,
                   glow_power=1.8) for delay in (0.0, 0.05)
        ] + [sprite(tex("shock"), 0.28, [[0, 0.2], [1, 1.7]], NEAR_WHITE, alpha=[[0, 0.8], [1, 0]],
                    glow_power=1.6)],
            "distortions": [distortion("ring_wave", [[0, 0.2], [1, 2.0]], [[0, 0.15], [0.5, 0.08], [1, 0]], 0.3,
                                       width=0.5)]},
        "release_pulse": {
            "emitters": [glow(0.9, NEAR_WHITE, life=0.18, alpha=0.8, glow_power=2.6)],
            "flash": white_flash(0.8, 2.0, 0.16, glow_power=2.6),
            "shake": {"strength": 0.18, "radius": 3, "duration": 0.22},
            "pulse": {"aberration": 0.22, "vignette": 0.08, "radius": 3, "duration": 0.28},
        },
        "release_rainbow": {"emitters": [
            sprite("ring", 0.3, [[0, 0.2], [1, 1.8]], RAINBOW, alpha=[[0, 0.9], [1, 0]], glow_power=2.0),
            sprite("spark", (0.2, 0.45), [[0, 0.1], [1, 0]], RAINBOW, count=24, speed=(3.0, 9.0),
                   direction="aim", spread=40, drag=3.0, spin=(-540, 540), glow_power=2.2),
            shell(1.2, NEAR_WHITE, life=0.25, alpha=0.5, film=520, start=0.2),
            bubbles(10, (1.5, 4.0), size=0.08, life=(0.5, 1.0), spread=45, film=560),
        ], "flash": flash([[0, "#E0FFFFFF"], [0.5, "#B0FF9FE0"], [1, "#007FA8FF"]], [[0, 0.6], [1, 1.8]],
                          duration=0.18, glow_power=2.6)},
        "bubble_spawn": {"emitters": [
            bubbles(10, (1.0, 3.0), size=0.07, life=(0.4, 0.8), spread=45),
            shell(0.6, NEAR_WHITE, life=0.2, alpha=0.45, start=0.2),
            droplets(6, (1.2, 3.0), "#F4F8FC", size=0.05, spread=55),
        ]},
        "release_lance": {"emitters": [
            sparks(12, (14.0, 22.0), WHITE_HOT, size=0.07, spread=5, life=(0.08, 0.16), drag=3.0),
            sprite("ring", 0.18, [[0, 0.15], [1, 0.6]], NEAR_WHITE, alpha=[[0, 0.9], [1, 0]], glow_power=1.8),
            sprite("ring", 0.18, [[0, 0.1], [1, 0.45]], NEAR_WHITE, alpha=[[0, 0.9], [1, 0]], delay=0.04,
                   glow_power=1.8),
            glow(0.28, WHITE_HOT, life=0.1, alpha=0.9, glow_power=2.4),
        ]},
        "release_smoke": {"emitters": [
            puff(5, GREY, size=0.3, life=(0.4, 0.8), speed=(0.8, 2.2), spread=28, alpha=0.32),
            sparks(8, (3.0, 6.0), WHITE_HOT, size=0.05, spread=35, life=(0.1, 0.25), gravity=4.0),
        ]},
        "release_spiral": {"emitters": [
            sprite("spark", (0.2, 0.3), [[0, 0.07], [1, 0]], WHITE_HOT, rate=60, duration=0.2, orbit=(0.25, 900),
                   glow_power=2.0),
            sparks(8, (6.0, 10.0), NEAR_WHITE, size=0.06, spread=12, life=(0.1, 0.2)),
            sprite(tex("lock"), 0.2, [[0, 0.2], [1, 0.7]], NEAR_WHITE, alpha=[[0, 0.8], [1, 0]], spin=(540, 540)),
        ]},
        "release_squelch": {"emitters": [
            droplets(10, (1.5, 3.5), "#F4F8FC", size=0.06, spread=60),
            shell(0.5, NEAR_WHITE, life=0.18, alpha=0.4, start=0.3, film=500),
            puff(2, NEAR_WHITE, size=0.2, life=(0.3, 0.5), speed=(0.5, 1.2), spread=40, alpha=0.3),
        ]},
        "release_string": {"emitters": [
            ring(0.6, NEAR_WHITE, life=0.2, alpha=0.7, start=0.2),
            sparks(8, (6.0, 10.0), WHITE_HOT, size=0.05, spread=8, life=(0.08, 0.16)),
            droplets(4, (1.0, 2.0), "#F4F8FC", size=0.04, spread=70),
        ]},
        "release_mech": {"emitters": [
            sparks(10, (2.0, 5.0), WHITE_HOT, size=0.05, spread=70, life=(0.08, 0.2), gravity=6.0),
            puff(2, GREY, size=0.18, life=(0.3, 0.5), speed=(0.6, 1.4), spread=30, alpha=0.28),
            sprite(tex("flare"), 0.08, [[0, 0.2], [1, 0.55]], WHITE_HOT, alpha=[[0, 0.9], [1, 0]]),
        ]},
        "release_fire": {"emitters": [
            sprite(tex("ember"), (0.25, 0.5), [[0, 0.14], [1, 0.03]], FIRE, count=16, speed=(3.0, 8.0),
                   direction="aim", spread=28, drag=3.0, gravity=-2.0, spin=(-90, 90)),
            puff(3, SMOKE[0][1], size=0.3, life=(0.5, 0.9), speed=(0.6, 1.6), spread=35, alpha=0.4),
            sprite("soft", 0.15, [[0, 0.3], [1, 0.8]], "#FFB060", alpha=[[0, 0.9], [1, 0]], glow_power=2.4),
        ], "flash": flash([[0, "#F0FFE0A0"], [1, "#00FF6A2A"]], [[0, 0.5], [1, 1.3]], duration=0.12,
                          glow_power=2.4),
            "distortions": [distortion("sphere", [[0, 0.3], [1, 0.7]], 0.08, 0.25, noise=0.6)]},
        "release_starburst": {"emitters": [
            sprite(tex("star"), (0.2, 0.4), [[0, 0.16], [1, 0]], WHITE_HOT, count=6, speed=(2.5, 6.0),
                   direction="aim", spread=40, drag=3.0, spin=(-240, 240), glow_power=2.4),
            sprite(tex("flare"), 0.14, [[0, 0.4], [1, 1.0]], WHITE_HOT, alpha=[[0, 1], [1, 0]], glow_power=2.4),
            ring(0.8, NEAR_WHITE, life=0.22, alpha=0.8),
        ]},
        "release_lens": {"emitters": [
            sprite(tex("swirl"), 0.3, [[0, 0.2], [1, 1.2]], NEAR_WHITE, alpha=[[0, 0.8], [1, 0]], spin=(600, 600)),
            sparks(14, (2.0, 5.0), WHITE_HOT, size=0.06, direction="random", spread=0, life=(0.15, 0.3)),
        ], "distortions": [distortion("sphere", [[0, 0.2], [1, 1.2]], [[0, 0.2], [1, 0]], 0.3, noise=0.2)]},
    }
    return effects


def _fx_flight() -> dict[str, Effect]:
    return {
        "flight_pulse": {"emitters": [
            sprite("ring", 0.2, [[0, 0.2], [1, 0.7]], NEAR_WHITE, alpha=[[0, 0.7], [1, 0]], glow_power=1.6),
            glow(0.18, NEAR_WHITE, life=0.15, alpha=0.5),
        ]},
        "flight_accel": {"emitters": [
            sprite("spark", (0.25, 0.4), [[0, 0.05], [1, 0]], WHITE_HOT, rate=40, duration=0.25,
                   speed=(0.1, 0.4), direction="random", glow_power=1.8),
            sprite("ring", 0.15, [[0, 0.1], [1, 0.45]], NEAR_WHITE, alpha=[[0, 0.8], [1, 0]]),
        ]},
        "flight_glint": {"emitters": [
            sprite(tex("star"), 0.22, [[0, 0], [0.4, 0.35], [1, 0]], WHITE_HOT, spin=(-120, 120), glow_power=2.4),
        ]},
        "inner_bubbles": {"emitters": [
            bubbles(4, (0.0, 0.1), size=0.03, life=(0.4, 0.6), direction="random", spread=0, drag=1.0,
                    gravity=0.0, turbulence=0.4, orbit=(0.08, 420), pop=False),
        ]},
        "homing_curve": {"emitters": [
            sprite("soft", (0.5, 0.7), [[0, 0.07], [1, 0.02]], NEAR_WHITE, rate=30, duration=0.3,
                   alpha=[[0, 0.7], [1, 0]], glow_power=1.6),
        ]},
    }


def _fx_lock_pierce_split() -> dict[str, Effect]:
    effects: dict[str, Effect] = {
        "lock_mark": {"emitters": [
            sprite(tex("lock"), 0.6, [[0, 2.2], [0.35, 1.0], [0.85, 1.0], [1, 1.25]], NEAR_WHITE,
                   alpha=[[0, 0], [0.15, 1], [0.8, 1], [1, 0]], spin=(90, 90), glow_power=1.8),
            sprite(tex("runering"), 0.6, [[0, 1.6], [0.35, 1.3], [1, 1.4]], NEAR_WHITE,
                   alpha=[[0, 0], [0.3, 0.6], [1, 0]], spin=(-140, -140), glow_power=1.4),
            sprite("ring", 0.25, [[0, 0.3], [1, 1.5]], WHITE_HOT, alpha=[[0, 0.9], [1, 0]], delay=0.2),
            inward("spark", 10, 1.3, 0.2, 0.06, WHITE_HOT),
        ]},
        "lock_ping": {"emitters": [
            sprite("ring", 0.16, [[0, 0.15], [1, 0.6]], NEAR_WHITE, alpha=[[0, 0.9], [1, 0]]),
            sparks(6, (1.5, 3.0), WHITE_HOT, size=0.05, direction="random", spread=0, life=(0.1, 0.2)),
        ], "flash": white_flash(0.2, 0.5, 0.08, glow_power=2.0)},
        "lock_shatter": {"emitters": [
            sprite(tex("segment"), (0.3, 0.45), [[0, 0.25], [1, 0.1]], NEAR_WHITE, count=6, speed=(2.5, 5.0),
                   direction="random", drag=3.0, spin=(-540, 540)),
            ring(0.9, NEAR_WHITE, life=0.2, alpha=0.8),
        ]},
        "pierce_flash": {"emitters": [
            sprite(tex("flare"), 0.1, [[0, 0.3], [0.3, 1.0], [1, 0.6]], WHITE_HOT, alpha=[[0, 1], [1, 0]],
                   glow_power=2.6),
            sparks(16, (6.0, 12.0), WHITE_HOT, size=0.07, spread=25, life=(0.1, 0.22)),
            sparks(6, (2.0, 4.0), NEAR_WHITE, size=0.05, spread=150, life=(0.1, 0.2)),
            ring(0.8, NEAR_WHITE, life=0.16, alpha=0.8, start=0.2),
        ], "flash": white_flash(0.3, 0.9, 0.08, glow_power=2.4)},
        "pierce_wake": {"emitters": [
            sprite("ring", 0.6, [[0, 0.3], [1, 1.2]], NEAR_WHITE, alpha=[[0, 0.7], [1, 0]], glow_power=1.5),
            sprite("spark", (0.6, 0.9), [[0, 0.05], [1, 0]], WHITE_HOT, rate=40, duration=0.2, speed=(0.5, 6.0),
                   direction="aim", spread=3, drag=4.0, glow_power=1.8),
            sprite("soft", 0.6, 0.4, NEAR_WHITE, alpha=[[0, 0.35], [1, 0]], glow_power=1.6),
        ]},
        "pierce_flex": {"emitters": [
            sprite("soft", 0.12, [[0, 0.3], [0.4, 0.6], [1, 0.3]], NEAR_WHITE, kind="shell",
                   alpha=[[0, 0.5], [1, 0]]),
            glow(0.3, NEAR_WHITE, life=0.12, alpha=0.6),
        ]},
        "ricochet_spark": {"emitters": [
            sparks(18, (3.0, 8.0), WHITE_HOT, size=0.06, spread=70, life=(0.2, 0.45), gravity=8.0),
            sprite(tex("shard"), (0.3, 0.5), [[0, 0.1], [1, 0.04]], NEAR_WHITE, count=4, speed=(2.0, 4.0),
                   direction="aim", spread=60, gravity=9.0, spin=(-720, 720), collide=True, bounce=0.4),
            ring(0.6, NEAR_WHITE, life=0.18, alpha=0.8),
        ], "flash": white_flash(0.2, 0.6, 0.08)},
        "split_segments": {"emitters": [
            sprite(tex("segment"), 0.55, [[0, 0], [0.3, 0.2], [1, 0.2]], NEAR_WHITE, count=4, orbit=(0.3, 360),
                   alpha=[[0, 0], [0.3, 0.9], [1, 0]], glow_power=1.6),
            sprite(tex("hex"), 0.55, [[0, 0], [0.3, 0.12], [1, 0.12]], NEAR_WHITE, count=3, orbit=(0.42, -240),
                   alpha=[[0, 0], [0.3, 0.8], [1, 0]], glow_power=1.6),
        ]},
        "split_core": {"emitters": [
            glow(0.5, WHITE_HOT, life=0.16, alpha=1.0, glow_power=2.6),
            sprite(tex("flare"), 0.12, [[0, 0.3], [1, 0.8]], WHITE_HOT, alpha=[[0, 1], [1, 0]], glow_power=2.4),
            sparks(10, (10.0, 16.0), WHITE_HOT, size=0.06, spread=8, life=(0.08, 0.16)),
        ], "flash": white_flash(0.3, 0.8, 0.1)},
    }
    for count in SPLIT_COUNTS:
        effects[f"split_open_{count}"] = {
            "emitters": [
                sprite(tex("segment"), (0.3, 0.4), [[0, 0.32], [1, 0.12]], NEAR_WHITE, count=count,
                       speed=(4.0, 6.0), direction="aim", spread=35, drag=3.0, spin=(-480, 480), glow_power=1.8),
                sparks(count * 2, (5.0, 9.0), WHITE_HOT, size=0.06, spread=40, life=(0.12, 0.25)),
                sprite("soft", 0.15, [[0, 0.2], [1, 0.9]], NEAR_WHITE, kind="shell", alpha=[[0, 0.45], [1, 0]]),
                ring(0.9, NEAR_WHITE, life=0.2, alpha=0.8),
            ],
            "flash": white_flash(0.3, 0.9, 0.1),
        }
    return effects


SPLIT_COUNTS = (2, 3, 5, 8)
"""Split openings exist for these numbers of pieces; a weapon uses the nearest to its own split count."""


def _fx_transform() -> dict[str, Effect]:
    return {
        "transform_open": {"emitters": [
            sprite(tex("segment"), (0.4, 0.6), [[0, 0.3], [1, 0.12]], NEAR_WHITE, count=6, speed=(2.0, 3.5),
                   direction="random", drag=2.0, gravity=3.0, spin=(-360, 360), material="translucent"),
            droplets(12, (1.5, 3.5), "#F4F8FC", size=0.06, direction="random", spread=0),
            sprite("soft", 0.2, [[0, 0.3], [1, 1.2]], NEAR_WHITE, kind="shell", alpha=[[0, 0.5], [1, 0]]),
            puff(3, NEAR_WHITE, size=0.25, life=(0.3, 0.6), speed=(0.4, 1.0), direction="random", spread=0,
                 alpha=0.3),
        ]},
        "transform_form": {"emitters": [
            inward("spark", 30, 1.2, 0.4, 0.07, WHITE_HOT),
            sprite("soft", 0.45, [[0, 0.2], [0.8, 0.8], [1, 0.6]], NEAR_WHITE, alpha=[[0, 0.3], [0.8, 0.7], [1, 0]],
                   glow_power=2.0),
            sprite("bubble", 0.4, [[0, 0.08], [1, 0.03]], NEAR_WHITE, kind="bubble", count=8, speed=(2.4, 3.0),
                   direction="outward", speed_over_life=[[0, -1], [1, -1]], shape=sphere(1.0, True)),
        ]},
        "transform_eyes": {"emitters": [
            sprite(tex("eye"), 0.5, [[0, 0], [0.2, 0.18], [0.55, 0.18], [0.6, 0.02], [0.65, 0.18], [1, 0.16]],
                   NEAR_WHITE, count=2, material="translucent", shape=sphere(0.2, True), speed=(0.0, 0.05),
                   direction="random"),
            sparks(4, (0.5, 1.2), WHITE_HOT, size=0.04, direction="random", spread=0, life=(0.15, 0.3)),
        ]},
        "transform_settle": {"emitters": [
            ring(0.9, NEAR_WHITE, life=0.25, alpha=0.7),
            bubbles(8, (0.8, 2.0), size=0.06, life=(0.4, 0.8), direction="random", spread=0),
        ], "flash": white_flash(0.3, 0.7, 0.1, glow_power=1.8)},
    }


def _fx_impact() -> dict[str, Effect]:
    return {
        "impact_contact": {"emitters": [
            sprite(tex("flare"), 0.08, [[0, 0.3], [1, 0.75]], WHITE_HOT, alpha=[[0, 1], [1, 0]], glow_power=2.6),
            sparks(12, (4.0, 9.0), WHITE_HOT, size=0.07, spread=50, life=(0.1, 0.25)),
        ], "flash": white_flash(0.3, 0.7, 0.07)},
        "impact_core": {"emitters": [
            sprite("soft", 0.22, [[0, 0.2], [0.25, 0.9], [1, 0.3]], NEAR_WHITE, alpha=[[0, 1], [0.5, 0.7], [1, 0]],
                   glow_power=2.6),
            sprite("spark", 0.18, [[0, 0.3], [1, 0]], WHITE_HOT, glow_power=2.8),
        ], "flash": white_flash(0.4, 1.2, 0.12, glow_power=2.4)},
        "impact_ring": {"emitters": [
            sprite(tex("shock"), 0.3, [[0, 0.2], [1, 1.8]], NEAR_WHITE, alpha=[[0, 0.9], [0.6, 0.4], [1, 0]],
                   glow_power=1.7),
        ], "distortions": [distortion("ring_wave", [[0, 0.2], [1, 1.8]], [[0, 0.15], [0.5, 0.08], [1, 0]], 0.3,
                                      width=0.5)]},
        "impact_fragments": {"emitters": [
            sprite(tex("shard"), (0.35, 0.6), [[0, 0.12], [1, 0.05]], NEAR_WHITE, count=10, speed=(3.0, 7.0),
                   direction="aim", spread=70, gravity=9.0, spin=(-720, 720), collide=True, bounce=0.3),
            sparks(8, (3.0, 6.0), WHITE_HOT, size=0.05, spread=60, life=(0.15, 0.3)),
        ]},
        "impact_glow": {"emitters": [
            sprite("soft", 1.0, [[0, 0.5], [1, 0.7]], NEAR_WHITE, alpha=[[0, 0.5], [1, 0]], glow_power=1.8),
            sprite("spark", (0.6, 1.0), [[0, 0.05], [1, 0]], WHITE_HOT, rate=8, duration=0.8, speed=(0.1, 0.4),
                   direction=[0, 1, 0], spread=50, glow_power=1.6),
        ]},
        "impact_splash": {"emitters": [
            droplets(16, (3.0, 6.0), "#F4F8FC", size=0.07, direction=[0, 1, 0], spread=35, gravity=12.0),
            sprite("ring", 0.35, [[0, 0.2], [1, 1.4]], NEAR_WHITE, alpha=[[0, 0.8], [1, 0]], glow_power=1.2),
            bubbles(10, (0.5, 1.5), size=0.06, life=(0.6, 1.1), direction=[0, 1, 0], spread=50, gravity=-1.5),
            puff(3, NEAR_WHITE, size=0.3, life=(0.4, 0.7), speed=(0.5, 1.2), direction=[0, 1, 0], spread=50,
                 alpha=0.3),
        ]},
        "impact_debris": {"emitters": [
            droplets(10, (2.0, 4.5), "#F4F8FC", size=0.06, spread=70),
            sparks(10, (3.0, 6.0), WHITE_HOT, size=0.05, spread=70, life=(0.15, 0.3), gravity=6.0),
            puff(3, GREY, size=0.25, life=(0.4, 0.8), speed=(0.4, 1.2), spread=60, alpha=0.3),
            sprite(tex("shard"), (0.4, 0.6), [[0, 0.09], [1, 0.04]], GREY, count=4, speed=(2.0, 4.0),
                   direction="aim", spread=70, gravity=10.0, spin=(-540, 540), collide=True, bounce=0.3,
                   material="translucent"),
        ]},
        "bubble_squeeze": {"emitters": [
            sprite("soft", 0.09, [[0, 0.75], [1, 0.32]], NEAR_WHITE, kind="shell", alpha=[[0, 0.35], [1, 0.75]]),
            inward("spark", 10, 0.6, 0.09, 0.05, WHITE_HOT),
            glow(0.22, NEAR_WHITE, life=0.09, alpha=0.6),
        ]},
        "bubble_burst": {"emitters": [
            sprite("soft", 0.22, [[0, 0.32], [1, 1.6]], NEAR_WHITE, kind="shell", alpha=[[0, 0.6], [1, 0]]),
            ring(1.4, NEAR_WHITE, life=0.25, alpha=0.8, start=0.15),
            bubbles(18, (2.0, 5.0), size=0.08, life=(0.4, 0.9), direction="random", spread=0),
            droplets(10, (2.0, 4.0), "#F4F8FC", size=0.06, direction="random", spread=0),
            puff(4, NEAR_WHITE, size=0.35, life=(0.4, 0.8), speed=(0.8, 2.0), direction="random", spread=0,
                 alpha=0.35),
            sparks(10, (3.0, 6.0), WHITE_HOT, size=0.06, direction="random", spread=0, life=(0.15, 0.3)),
        ], "flash": white_flash(0.4, 1.1, 0.1)},
        "impact_thunk": {"emitters": [
            sprite(tex("shard"), (0.3, 0.5), [[0, 0.08], [1, 0.03]], GREY, count=6, speed=(2.0, 4.5),
                   direction="aim", spread=60, gravity=10.0, spin=(-720, 720), material="translucent"),
            puff(2, NEAR_WHITE, size=0.2, life=(0.3, 0.5), speed=(0.4, 1.0), spread=50, alpha=0.3),
            ring(0.5, NEAR_WHITE, life=0.16, alpha=0.7),
            sparks(6, (2.0, 4.0), WHITE_HOT, size=0.05, spread=50, life=(0.1, 0.2)),
        ]},
        "impact_heavy": {"emitters": [
            sprite(tex("flare"), 0.1, [[0, 0.3], [1, 0.9]], WHITE_HOT, alpha=[[0, 1], [1, 0]], glow_power=2.6),
            sprite(tex("shard"), (0.35, 0.6), [[0, 0.11], [1, 0.04]], NEAR_WHITE, count=8, speed=(3.0, 6.0),
                   direction="aim", spread=65, gravity=10.0, spin=(-720, 720), collide=True, bounce=0.3),
            ring(1.0, NEAR_WHITE, life=0.22, alpha=0.8),
            puff(3, GREY, size=0.3, life=(0.4, 0.7), speed=(0.5, 1.4), spread=50, alpha=0.3),
            sparks(14, (4.0, 9.0), WHITE_HOT, size=0.06, spread=55, life=(0.12, 0.28)),
        ], "flash": white_flash(0.3, 0.9, 0.08), "shake": {"strength": 0.08, "radius": 4, "duration": 0.15}},
        "impact_nacre": {"emitters": [
            sprite("ring", 0.25, [[0, 0.2], [1, 1.1]], NEAR_WHITE, alpha=[[0, 0.85], [1, 0]], delay=delay,
                   glow_power=1.6) for delay in (0.0, 0.06)
        ] + [
            sprite(tex("shard"), (0.35, 0.55), [[0, 0.1], [1, 0.04]], NEAR_WHITE, count=8, speed=(3.0, 6.0),
                   direction="aim", spread=70, gravity=8.0, spin=(-600, 600), material="iridescent"),
            sprite(tex("flare"), 0.1, [[0, 0.3], [1, 0.8]], WHITE_HOT, alpha=[[0, 1], [1, 0]], glow_power=2.4),
            bubbles(4, (1.0, 2.5), size=0.05, life=(0.4, 0.7), direction="random", spread=0, film=460),
        ], "flash": white_flash(0.3, 0.8, 0.08)},
        "impact_hook": {"emitters": [
            sparks(16, (4.0, 9.0), WHITE_HOT, size=0.06, spread=30, life=(0.12, 0.25), gravity=5.0),
            sprite(tex("shard"), (0.3, 0.5), [[0, 0.1], [1, 0.04]], NEAR_WHITE, count=4, speed=(2.0, 4.0),
                   direction="aim", spread=50, gravity=9.0, spin=(-540, 540)),
            ring(0.6, NEAR_WHITE, life=0.18, alpha=0.8),
            droplets(6, (1.5, 3.0), "#F4F8FC", size=0.05, spread=60),
        ]},
        "impact_fire": {"emitters": [
            sprite(tex("ember"), (0.35, 0.7), [[0, 0.18], [1, 0.03]], FIRE, count=20, speed=(2.0, 6.0),
                   direction="random", drag=2.5, gravity=-1.5, spin=(-90, 90)),
            sprite("soft", 0.3, [[0, 0.4], [0.3, 1.3], [1, 0.9]], "#FFB060", alpha=[[0, 1], [1, 0]],
                   glow_power=2.8),
            puff(4, SMOKE[0][1], size=0.45, life=(0.7, 1.2), speed=(0.5, 1.5), direction="random", spread=0,
                 alpha=0.4),
        ], "flash": flash([[0, "#F0FFE0A0"], [1, "#00FF5A2A"]], [[0, 0.6], [1, 1.6]], duration=0.14,
                          glow_power=2.6),
            "distortions": [distortion("sphere", [[0, 0.4], [1, 1.1]], [[0, 0.12], [1, 0]], 0.35, noise=0.6)]},
        "fire_pillar": {"emitters": [
            sprite(tex("ember"), (0.4, 0.7), [[0, 0.2], [1, 0.04]], FIRE, rate=60, duration=0.5, speed=(6.0, 10.0),
                   direction=[0, 1, 0], spread=8, drag=1.0, shape=disc(0.4)),
            sprite("soft", 0.5, [[0, 0.5], [1, 0.9]], "#FFB060", alpha=[[0, 0.7], [1, 0]], glow_power=2.4),
        ], "distortions": [distortion("cylinder", 0.8, [[0, 0.1], [1, 0]], 0.6, width=3.0, noise=0.7,
                                      offset=(0, 1.5, 0))]},
        "impact_starburst": {"emitters": [
            sprite(tex("star"), (0.3, 0.6), [[0, 0.2], [1, 0]], WHITE_HOT, count=10, speed=(2.0, 5.0),
                   direction="random", drag=2.5, spin=(-240, 240), glow_power=2.4),
            sprite(tex("flare"), 0.14, [[0, 0.4], [1, 1.2]], WHITE_HOT, alpha=[[0, 1], [1, 0]], glow_power=2.6),
            ring(1.1, NEAR_WHITE, life=0.25, alpha=0.8),
            sprite(tex("star"), (0.5, 0.8), [[0, 0.12], [1, 0.04]], WHITE_HOT, count=6, speed=(0.5, 1.5),
                   direction="random", gravity=6.0, delay=0.1, shape=sphere(0.6), glow_power=2.0),
        ], "flash": white_flash(0.4, 1.2, 0.12)},
        "impact_collapse": {"emitters": [
            inward("spark", 30, 1.4, 0.25, 0.07, WHITE_HOT),
            sprite(tex("swirl"), 0.25, [[0, 1.4], [1, 0.1]], NEAR_WHITE, alpha=[[0, 0.3], [1, 0.9]],
                   spin=(-540, -540)),
            sprite("ring", 0.22, [[0, 0.2], [1, 1.6]], WHITE_HOT, alpha=[[0, 0.9], [1, 0]], delay=0.25),
            sparks(14, (3.0, 7.0), WHITE_HOT, size=0.06, direction="random", spread=0, life=(0.15, 0.3),
                   ),
        ], "distortions": [distortion("sphere", [[0, 1.2], [1, 0.2]], [[0, 0.1], [1, 0.25]], 0.25)]},
        "impact_splat": {"emitters": [
            droplets(18, (2.0, 5.0), "#F4F8FC", size=0.07, spread=80),
            sprite(tex("segment"), (0.35, 0.5), [[0, 0.2], [1, 0.08]], NEAR_WHITE, count=5, speed=(1.5, 3.0),
                   direction="random", gravity=6.0, spin=(-360, 360), material="translucent"),
            puff(3, NEAR_WHITE, size=0.3, life=(0.4, 0.7), speed=(0.5, 1.2), spread=60, alpha=0.3),
            bubbles(5, (0.8, 2.0), size=0.06, life=(0.4, 0.8), direction="random", spread=0),
        ]},
        "rail_burst": {"emitters": [
            sprite(tex("flare"), 0.12, [[0, 0.4], [1, 1.4]], WHITE_HOT, alpha=[[0, 1], [1, 0]], glow_power=2.8),
        ] + [sprite("ring", 0.22, [[0, 0.15], [1, 0.9 + 0.2 * index]], NEAR_WHITE, alpha=[[0, 0.9], [1, 0]],
                    delay=0.03 * index, glow_power=1.8) for index in range(3)] + [
            sparks(20, (12.0, 20.0), WHITE_HOT, size=0.06, spread=12, life=(0.08, 0.18)),
        ], "distortions": [distortion("ring_wave", [[0, 0.2], [1, 2.0]], [[0, 0.18], [1, 0]], 0.3, width=0.4)],
            "flash": white_flash(0.4, 1.3, 0.1, glow_power=2.6)},
        "impact_rainbow": {"emitters": [
            sprite("ring", 0.35, [[0, 0.3], [1, 2.2]], RAINBOW, alpha=[[0, 0.9], [1, 0]], glow_power=2.0),
            sprite("spark", (0.3, 0.6), [[0, 0.1], [1, 0]], RAINBOW, count=24, speed=(2.5, 7.0),
                   direction="random", drag=2.5, spin=(-540, 540), glow_power=2.4),
            shell(1.6, NEAR_WHITE, life=0.3, alpha=0.5, film=560, start=0.2),
            bubbles(12, (1.0, 3.5), size=0.08, life=(0.5, 1.1), direction="random", spread=0, film=520),
        ], "flash": flash([[0, "#E0FFFFFF"], [0.5, "#B0FFC46A"], [1, "#00C88CFF"]], [[0, 0.6], [1, 2.0]],
                          duration=0.2, glow_power=2.6)},
    }


def _fx_explosion() -> dict[str, Effect]:
    return {
        "blast_contact": {"emitters": [
            sprite(tex("flare"), 0.06, [[0, 0.3], [1, 0.7]], WHITE_HOT, alpha=[[0, 1], [1, 0]], glow_power=2.8),
            sparks(10, (5.0, 10.0), WHITE_HOT, size=0.07, spread=60, life=(0.08, 0.18)),
        ], "flash": white_flash(0.3, 0.6, 0.06)},
        "blast_core": {"emitters": [
            sprite("soft", 0.25, [[0, 0.3], [0.3, 1.4], [1, 0.6]], NEAR_WHITE, alpha=[[0, 1], [0.6, 0.8], [1, 0]],
                   glow_power=3.0),
            sprite(tex("flare"), 0.16, [[0, 0.6], [1, 1.8]], WHITE_HOT, alpha=[[0, 1], [1, 0]], glow_power=2.8),
            sprite("spark", 0.2, [[0, 0.5], [1, 0]], WHITE_HOT, glow_power=3.0),
        ], "flash": white_flash(0.8, 2.4, 0.18, glow_power=2.8)},
        "blast_shell": {"emitters": [
            sprite("soft", 0.3, [[0, 0.4], [1, 3.0]], NEAR_WHITE, kind="shell", alpha=[[0, 0.55], [1, 0]]),
            sprite("soft", 0.3, [[0, 0.6], [1, 2.6]], NEAR_WHITE, alpha=[[0, 0.4], [1, 0]], glow_power=1.8),
        ]},
        "blast_wave": {"emitters": [
            sprite(tex("shock"), 0.45, [[0, 0.5], [1, 4.5]], NEAR_WHITE, alpha=[[0, 0.9], [0.5, 0.5], [1, 0]],
                   glow_power=1.8),
            sprite("ring", 0.4, [[0, 0.4], [1, 3.6]], WHITE_HOT, alpha=[[0, 0.8], [1, 0]], delay=0.05,
                   glow_power=1.6),
        ], "distortions": [distortion("ring_wave", [[0, 0.5], [1, 5.0]], [[0, 0.25], [0.5, 0.12], [1, 0]], 0.45,
                                      width=0.9)],
            "shake": {"strength": 0.25, "radius": 10, "duration": 0.35}},
        "blast_fragments": {"emitters": [
            sprite(tex("shard"), (0.5, 0.9), [[0, 0.14], [1, 0.05]], NEAR_WHITE, count=18, speed=(5.0, 11.0),
                   direction="random", gravity=10.0, drag=0.6, spin=(-720, 720), collide=True, bounce=0.35),
            sparks(24, (6.0, 14.0), WHITE_HOT, size=0.07, direction="random", spread=0, life=(0.2, 0.45),
                   drag=2.5, gravity=3.0),
        ]},
        "blast_cloud": {"emitters": [
            puff(10, GREY, size=1.0, life=(1.2, 1.8), speed=(0.5, 2.0), direction="random", spread=0, alpha=0.35,
                 gravity=-0.4),
            sprite(tex("foam"), (0.8, 1.4), [[0, 0.2], [1, 0.35]], NEAR_WHITE, count=8, speed=(1.0, 3.0),
                   direction="random", drag=2.0, gravity=1.0, material="translucent", spin=(-60, 60)),
        ]},
        "blast_embers": {"emitters": [
            sprite("spark", (0.6, 1.2), [[0, 0.06], [1, 0]], WHITE_HOT, rate=16, duration=1.2, speed=(0.3, 1.0),
                   direction="random", gravity=2.0, shape=sphere(1.2), glow_power=1.8),
            sprite(tex("ember"), (0.5, 0.9), [[0, 0.08], [1, 0.02]], NEAR_WHITE, rate=8, duration=1.0,
                   speed=(0.2, 0.6), direction=[0, 1, 0], spread=40, gravity=-0.8, shape=sphere(1.0)),
        ]},
        "foam_blast": {"emitters": [
            sprite(tex("foam"), (0.5, 0.9), [[0, 0.3], [1, 0.15]], NEAR_WHITE, count=20, speed=(3.0, 7.0),
                   direction="random", gravity=6.0, drag=1.5, collide=True, bounce=0.2, material="translucent",
                   spin=(-120, 120)),
            puff(8, NEAR_WHITE, size=0.8, life=(0.8, 1.3), speed=(1.0, 2.5), direction="random", spread=0,
                 alpha=0.4),
            bubbles(20, (2.0, 6.0), size=0.09, life=(0.6, 1.2), direction="random", spread=0),
            droplets(16, (2.5, 5.0), "#F4F8FC", size=0.07, direction="random", spread=0),
        ]},
        "singularity_implode": {"emitters": [
            inward("spark", 24, 3.0, 0.5, 0.08, WHITE_HOT, delay=delay) for delay in (0.0, 0.15, 0.3)
        ] + [
            sprite(tex("swirl"), 0.55, [[0, 2.4], [1, 0.2]], NEAR_WHITE, alpha=[[0, 0.2], [0.7, 0.8], [1, 0]],
                   spin=(-600, -600)),
            sprite("soft", 0.55, [[0, 0.3], [0.6, 1.0], [1, 0.1]], SHADE, material="translucent",
                   alpha=[[0, 0.4], [0.7, 0.7], [1, 0]]),
        ], "distortions": [distortion("sphere", [[0, 2.5], [1, 0.3]], [[0, 0.1], [1, 0.35]], 0.55)]},
        "singularity_impulse": {"emitters": [
            sprite(tex("shock"), 0.45, [[0, 0.3], [1, 5.0]], NEAR_WHITE, alpha=[[0, 1], [1, 0]], glow_power=2.0),
            sparks(40, (8.0, 18.0), WHITE_HOT, size=0.08, direction="random", spread=0, life=(0.2, 0.45),
                   drag=2.0),
            sprite("soft", 0.25, [[0, 0.5], [1, 2.4]], WHITE_HOT, alpha=[[0, 1], [1, 0]], glow_power=3.0),
        ], "distortions": [distortion("ring_wave", [[0, 0.3], [1, 6.0]], [[0, 0.35], [1, 0]], 0.5, width=1.0)],
            "flash": white_flash(1.0, 3.0, 0.2, glow_power=3.0),
            "shake": {"strength": 0.3, "radius": 12, "duration": 0.4},
            "pulse": {"aberration": 0.3, "vignette": 0.12, "radius": 12, "duration": 0.4}},
        "residue_glow": {"emitters": [
            sprite("soft", 1.6, [[0, 0.8], [1, 1.0]], NEAR_WHITE, alpha=[[0, 0.35], [1, 0]], glow_power=1.6),
            sprite("spark", (0.8, 1.2), [[0, 0.05], [1, 0]], WHITE_HOT, rate=6, duration=1.2, speed=(0.1, 0.3),
                   direction=[0, 1, 0], spread=60, shape=sphere(0.6), glow_power=1.5),
        ]},
        "residue_motes": {"emitters": [
            sprite("spark", (0.8, 1.3), [[0, 0.05], [0.5, 0.07], [1, 0]], WHITE_HOT, rate=10, duration=1.4,
                   speed=(0.1, 0.4), direction="random", turbulence=0.8, shape=sphere(1.0), glow_power=1.6),
        ]},
        "residue_foam": {"emitters": [
            sprite(tex("foam"), (0.8, 1.2), [[0, 0.16], [1, 0.08]], NEAR_WHITE, rate=6, duration=1.0,
                   speed=(0.1, 0.4), direction="random", gravity=1.0, material="translucent", shape=sphere(0.6)),
            timed(bubbles(0, (0.1, 0.4), size=0.05, life=(0.6, 1.0), direction="random", spread=0, mode="stream",
                          rate=5), 1.0),
        ]},
        "residue_embers": {"emitters": [
            sprite(tex("ember"), (0.6, 1.1), [[0, 0.1], [1, 0.02]], FIRE, rate=10, duration=1.5, speed=(0.2, 0.6),
                   direction=[0, 1, 0], spread=40, gravity=-0.8, shape=sphere(0.8)),
            sprite(tex("smoke"), (1.0, 1.6), [[0, 0.3], [1, 0.7]], SMOKE, rate=4, duration=1.5, speed=(0.2, 0.5),
                   direction=[0, 1, 0], spread=25, material="translucent", alpha=[[0, 0.4], [1, 0]],
                   shape=sphere(0.5)),
        ]},
        "fade_wisp": {"emitters": [
            sprite("soft", 0.25, [[0, 0.3], [1, 0]], NEAR_WHITE, alpha=[[0, 0.7], [1, 0]], glow_power=1.8),
            sparks(5, (0.3, 0.8), WHITE_HOT, size=0.04, direction="random", spread=0, life=(0.2, 0.4)),
            puff(1, NEAR_WHITE, size=0.15, life=(0.3, 0.5), speed=(0.1, 0.3), direction="random", spread=0,
                 alpha=0.2),
        ]},
        "fade_pop": {"emitters": [
            sprite("soft", 0.1, [[0, 0.2], [1, 0.5]], NEAR_WHITE, kind="shell", alpha=[[0, 0.5], [1, 0]]),
            droplets(5, (0.8, 1.8), "#F4F8FC", size=0.04, direction="random", spread=0),
            sparks(3, (0.5, 1.0), WHITE_HOT, size=0.04, direction="random", spread=0, life=(0.08, 0.14)),
        ]},
    }


def shared_effects() -> dict[str, Effect]:
    """Every shared phase effect by its name under ``fx/ranger/vfx``."""
    effects: dict[str, Effect] = {}
    for part in (_fx_prepare, _fx_charge, _fx_charge_full_and_release, _fx_flight, _fx_lock_pierce_split,
                 _fx_transform, _fx_impact, _fx_explosion):
        for name, effect in part().items():
            if name in effects:
                raise VfxError(f"effect {name} is defined twice")
            effects[name] = effect
    return effects


# ===============================================================================================================
# Element styles: each element's own trail motes, burst and residue (fx/ranger/vfx/style/<style>_<part>). Elemental
# styles keep their own colours and play untinted; the neutral ones (soap, foam, pearl) are near white and take the
# weapon's palette.
# ===============================================================================================================

@dataclass(frozen=True)
class Style:
    """An element's flavour.

    name:    its id
    tinted:  whether its effects are near white and tinted by the weapon's palette (else they keep ``colours``)
    colours: hot, main and dark, or a colour curve over a particle's life for the many-coloured styles
    motif:   its signature sprite (a VFX sprite name, ``bubble`` for soap bubbles, ``droplet``, ``soft``, ``spark``)
    motion:  how its motes move: drift, rise, fall, flicker, orbit, inward
    smoke:   whether it leaves smoke
    warp:    whether it bends the air
    sound:   its sound character
    """

    name: str
    tinted: bool
    colours: tuple
    motif: str
    motion: str
    smoke: bool
    warp: bool
    sound: str


STYLES: dict[str, Style] = {style.name: style for style in (
    Style("bubble", True, (WHITE_HOT, NEAR_WHITE, GREY), "bubble", "drift", False, False, "bubble"),
    Style("foam", True, (WHITE_HOT, NEAR_WHITE, GREY), "foam", "fall", False, False, "bubble"),
    Style("pearl", True, (WHITE_HOT, NEAR_WHITE, GREY), "star", "drift", False, False, "radiant"),
    Style("frost", False, ("#F4FDFF", "#8FDCFF", "#3A7AE8"), "shard", "fall", False, False, "frost"),
    Style("ember", False, ("#FFF0A0", "#FF8A2A", "#C8281E"), "ember", "rise", True, True, "fire"),
    Style("venom", False, ("#E8FFA0", "#8AE84A", "#7A34C8"), "bubble", "fall", True, False, "living"),
    Style("electric", False, ("#FFFFFF", "#8FD0FF", "#4A5AF0"), "bolt", "flicker", False, False, "electric"),
    Style("abyssal", False, ("#E0C8FF", "#9A4BE0", "#2A1060"), "swirl", "inward", True, True, "space"),
    Style("celestial", False, ("#FFFFF0", "#FFE48A", "#E8A830"), "star", "drift", False, False, "radiant"),
    Style("draconic", False, ("#FFF0A0", "#FF5A2A", "#8A1020"), "scale", "rise", True, True, "fire"),
    Style("singularity", False, ("#FFFFFF", "#B48CFF", "#10082A"), "swirl", "inward", False, True, "space"),
    Style("portal", False, ("#E8E4FF", "#4A8CFF", "#A060FF"), "runering", "orbit", False, True, "portal"),
    Style("living", False, ("#FFECF4", "#FF6A9A", "#7A1A4A"), "eye", "drift", False, False, "living"),
    Style("chrono", False, ("#FFF4C0", "#FFD45A", "#2A4AC8"), "glyph", "orbit", False, True, "portal"),
    Style("hive", False, ("#FFF2B8", "#FFB02A", "#8A5010"), "hex", "flicker", False, False, "electric"),
    Style("chaos", False, (ranger_fx.CHAOS, ranger_fx.CHAOS, "#4A1E90"), "shard", "flicker", False, True,
          "space"),
    Style("serpent", False, ("#D8FFF6", "#40E8D8", "#0B4A48"), "scale", "orbit", False, False, "bubble"),
    Style("rainbow", False, (RAINBOW, RAINBOW, "#6A5AB8"), "star", "drift", False, False, "radiant"),
    Style("phantom", False, ("#F4FAFF", "#B8D0FF", "#6A80C8"), "soft", "drift", False, True, "space"),
    Style("hydra", False, ("#E0FFF0", "#5AF5B0", "#0E4A30"), "scale", "orbit", True, False, "living"),
    Style("tidal", False, ("#EFFFFD", "#3FE6E0", "#3A2A9E"), "drop", "fall", False, True, "bubble"),
)}
"""Every element style by id."""

HYDRA_HEADS = ["#5AF5B0", "#3A5AE8", "#FFD45A"]
"""The hydra's three heads each leave their own colour."""


def _motif_texture(style: Style) -> str:
    if style.motif in SPRITES:
        return tex(style.motif)
    return style.motif


def _motion(style: Style, *, burst: bool) -> dict:
    """The motion keys of a style's motes (for ``sprite``)."""
    if style.motion == "rise":
        return {"speed": (0.6, 2.4) if burst else (0.2, 0.7), "direction": [0, 1, 0] if not burst else "aim",
                "spread": 45 if burst else 35, "gravity": -2.0, "drag": 2.0}
    if style.motion == "fall":
        return {"speed": (1.5, 4.5) if burst else (0.1, 0.5), "direction": "aim" if burst else "random",
                "spread": 60 if burst else 0, "gravity": 7.0, "drag": 1.0}
    if style.motion == "flicker":
        return {"speed": (2.0, 6.0) if burst else (0.2, 1.0), "direction": "random", "turbulence": 5.0,
                "drag": 3.0}
    if style.motion == "orbit":
        return {"speed": (1.5, 4.0) if burst else (0.0, 0.1), "direction": "random", "drag": 2.5}
    if style.motion == "inward":
        return {"speed": (1.0, 3.0) if burst else (0.1, 0.4), "direction": "random", "drag": 2.0,
                "turbulence": 1.0}
    return {"speed": (1.0, 3.5) if burst else (0.05, 0.3), "direction": "aim" if burst else "random",
            "spread": 55 if burst else 0, "drag": 2.0, "turbulence": 0.6}


def _motes(style: Style, *, burst: bool, count: int = 0, rate: float = 0.0, duration: float = 0.0,
           size: float = 0.12, life: tuple[float, float] = (0.4, 0.8), colour=None) -> Emitter:
    """A style's signature motes, as a burst or a stream."""
    texture = _motif_texture(style)
    tint = colour if colour is not None else ([[0, style.colours[0]], [0.4, style.colours[1]], [1, style.colours[2]]]
                                              if isinstance(style.colours[1], str) else style.colours[1])
    motion = _motion(style, burst=burst)
    if style.motif == "bubble":
        emitter = bubbles(count, motion["speed"], size=size * 0.7, life=life, direction=motion["direction"],
                          spread=motion.get("spread", 0), colour=tint if not style.tinted else None,
                          gravity=-0.5 if style.motion != "fall" else 3.0, drag=motion.get("drag", 2.0),
                          mode="stream" if rate else "burst", rate=rate)
        if rate and duration:
            emitter["duration"] = duration
        return emitter
    material = "translucent" if style.motif in ("foam", "eye", "smoke") or style.name == "phantom" else "emissive"
    orbit = (0.18, 520) if style.motion == "orbit" and not burst else None
    return sprite(texture, life, [[0, size], [0.6, size * 0.8], [1, 0]], tint, count=count, rate=rate,
                  duration=duration, material=material, alpha=[[0, 0.95], [0.8, 0.8], [1, 0]],
                  speed=motion["speed"], direction=motion["direction"], spread=motion.get("spread", 0.0),
                  gravity=motion.get("gravity", 0.0), drag=motion.get("drag", 0.0),
                  turbulence=motion.get("turbulence", 0.0), spin=(-240, 240), orbit=orbit,
                  follow=orbit is not None, glow_power=2.0 if material == "emissive" else 1.0,
                  collide=style.motion == "fall", bounce=0.3 if style.motion == "fall" else 0.0)


def style_trail(style: Style) -> Effect:
    """The motes a style leaves along its projectile's flight (a trail emitter: its streams run while the
    projectile flies)."""
    hot, main, dark = style.colours
    emitters = [_motes(style, burst=False, rate=14, size=0.1, life=(0.5, 0.9))]
    emitters.append(sprite("spark", (0.3, 0.5), [[0, 0.05], [1, 0]], hot if isinstance(hot, str) else hot,
                           rate=18, speed=(0.05, 0.25), direction="random", glow_power=1.8))
    if style.smoke:
        emitters.append(sprite(tex("smoke"), (0.8, 1.3), [[0, 0.15], [1, 0.45]], dark if isinstance(dark, str)
                               else SHADE, rate=6, material="translucent", alpha=[[0, 0.3], [1, 0]],
                               speed=(0.1, 0.4), direction=[0, 1, 0], spread=40, gravity=-0.3))
    if style.name == "hydra":
        for colour in HYDRA_HEADS:
            emitters.append(sprite("spark", (0.4, 0.6), [[0, 0.06], [1, 0]], colour, rate=8, orbit=(0.15, 600),
                                   follow=True, glow_power=2.0))
    if style.name == "frost":
        emitters.append(sprite("soft", (0.6, 1.0), [[0, 0.1], [0.4, 0.25], [1, 0.35]], "#E8F8FF", rate=5,
                               material="translucent", alpha=[[0, 0.25], [1, 0]], speed=(0.05, 0.2),
                               direction="random", drag=2.5))
    return {"emitters": emitters}


def style_burst(style: Style) -> Effect:
    """A style's own layer over a release or an impact: its motes thrown along the aim, sparks, smoke and a bend
    of the air where the element calls for them."""
    hot, main, dark = style.colours
    spark_colour = [[0, hot], [1, main]] if isinstance(hot, str) and isinstance(main, str) else main
    emitters = [
        _motes(style, burst=True, count=12, size=0.14, life=(0.4, 0.8)),
        sparks(12, (3.0, 7.0), spark_colour, size=0.07, spread=55, life=(0.12, 0.3)),
        sprite("soft", 0.2, [[0, 0.3], [1, 0.8]], main if isinstance(main, str) else WHITE_HOT,
               alpha=[[0, 0.6], [1, 0]], glow_power=2.0),
    ]
    if style.smoke:
        emitters.append(puff(3, dark if isinstance(dark, str) else SHADE, size=0.35, life=(0.6, 1.0),
                             speed=(0.4, 1.2), direction="random", spread=0, alpha=0.35))
    if style.name == "frost":
        emitters.append(puff(4, "#E8F8FF", size=0.35, life=(0.6, 1.0), speed=(0.3, 0.9), direction="random",
                             spread=0, alpha=0.3))
    if style.name == "electric" or style.name == "hive":
        emitters.append(sprite(tex("bolt"), (0.06, 0.12), 0.3, hot, count=4, shape=sphere(0.5), spin=(-720, 720),
                               glow_power=2.4))
    if style.name == "hydra":
        for colour in HYDRA_HEADS:
            emitters.append(sparks(6, (3.0, 6.0), colour, size=0.07, spread=40, life=(0.15, 0.3)))
    if style.name == "living":
        emitters.append(droplets(10, (1.5, 3.5), "#FFC4D6", size=0.06, spread=70))
    effect: Effect = {"emitters": emitters}
    if style.warp:
        effect["distortions"] = [distortion("sphere", [[0, 0.3], [1, 0.9]], [[0, 0.1], [1, 0]], 0.3, noise=0.5)]
    return effect


def style_residue(style: Style) -> Effect:
    """What a style leaves where it struck: its motes lingering and fading over a second and a half."""
    hot, main, dark = style.colours
    emitters = [
        _motes(style, burst=False, rate=8, duration=1.2, size=0.09, life=(0.7, 1.2)),
        sprite("soft", 1.4, [[0, 0.6], [1, 0.9]], main if isinstance(main, str) else WHITE_HOT,
               alpha=[[0, 0.3], [1, 0]], glow_power=1.6),
    ]
    if style.smoke:
        emitters.append(sprite(tex("smoke"), (1.0, 1.6), [[0, 0.3], [1, 0.8]], dark if isinstance(dark, str)
                               else SHADE, rate=4, duration=1.2, material="translucent", alpha=[[0, 0.35], [1, 0]],
                               speed=(0.1, 0.4), direction=[0, 1, 0], spread=30, shape=sphere(0.5)))
    return {"emitters": emitters}


def style_effects() -> dict[str, Effect]:
    """Every style effect by its name under ``fx/ranger/vfx`` (``style/<style>_trail`` ...)."""
    effects: dict[str, Effect] = {}
    for style in STYLES.values():
        effects[f"style/{style.name}_trail"] = style_trail(style)
        effects[f"style/{style.name}_burst"] = style_burst(style)
        effects[f"style/{style.name}_residue"] = style_residue(style)
    return effects


def rainbow_trail() -> Effect:
    """Supreme's rainbow motes along the flight (a trail emitter)."""
    return {"emitters": [
        sprite("spark", (0.5, 0.8), [[0, 0.07], [1, 0]], RAINBOW, rate=24, speed=(0.05, 0.3), direction="random",
               glow_power=2.2),
        bubbles(0, (0.05, 0.2), size=0.05, life=(0.6, 1.0), direction="random", spread=0, film=520,
                mode="stream", rate=6, pop=False),
    ]}


def glint_trail() -> Effect:
    """Legendary-and-up glints left hanging along the flight (a trail emitter, tinted)."""
    return {"emitters": [
        sprite(tex("star"), (0.4, 0.7), [[0, 0], [0.4, 0.14], [1, 0]], WHITE_HOT, rate=7, spin=(-90, 90),
               glow_power=2.2),
    ]}


def all_effects() -> dict[str, Effect]:
    """Every effect the generator writes, by name under ``fx/ranger/vfx``."""
    effects = shared_effects()
    effects.update(style_effects())
    effects["trail_rainbow"] = rainbow_trail()
    effects["trail_glints"] = glint_trail()
    effects.update(special_effects())
    effects.update(tide_effects())
    effects.update({f"gate/{name}": effect for name, effect in _fx_gate().items()})
    return effects


TRAIL_EMITTERS = {"trail_rainbow", "trail_glints"} | {f"style/{name}_trail" for name in STYLES} | {
    "tide/spear_wake", "tide/spear_vortex", "tide/bubble_core"}
"""Effects that run along a projectile's flight (their streams last while it flies); every other effect is a
phase cue played once and must end by itself."""


def validate_effects(effects: dict[str, Effect], known: set[str]) -> None:
    """Check effects against the BubbleFX format (``ranger_fx.validate``), the sprites that exist, and the rule that
    a phase effect ends by itself (every stream has a duration, nothing loops).

    Raises:
        VfxError: naming the effect and the place of the mistake.
    """
    for name, effect in effects.items():
        stand_in = copy.deepcopy(effect)
        for index, emitter in enumerate(stand_in.get("emitters", [])):
            particle = emitter["particle"]
            texture = particle.get("texture", "soft")
            if texture.startswith(SPRITE_FOLDER + "/"):
                if texture[len(SPRITE_FOLDER) + 1:] not in SPRITES:
                    raise VfxError(f"{name}.emitters[{index}]: no sprite {texture}")
                particle["texture"] = "soft"
            if name not in TRAIL_EMITTERS and emitter.get("mode") == "stream" and not emitter.get("duration"):
                raise VfxError(f"{name}.emitters[{index}]: a phase effect's stream needs a duration")
            if particle.get("type") == "ribbon" and not name.startswith("tide/"):
                # The Tidebreaker's water streams trace their own flight; elsewhere ribbons are the trail renderer's.
                raise VfxError(f"{name}: ribbons are the trail renderer's layers, not phase effects")
        for part in ("flash",):
            if effect.get(part, {}).get("loop"):
                raise VfxError(f"{name}: a phase effect must not loop")
        for index, bend in enumerate(effect.get("distortions", [])):
            if bend.get("loop"):
                raise VfxError(f"{name}.distortions[{index}]: a phase effect must not loop")
        try:
            ranger_fx.validate(f"{FX_FOLDER}/{name}", stand_in, known)
        except EffectError as exc:
            raise VfxError(str(exc)) from exc


# ===============================================================================================================
# Weapons: their category, rarity, palette, element style and traits, read from the Java sources and palette.py.
# ===============================================================================================================

STYLE_OF_SIGNATURE = {
    "bubble": "bubble", "serpent": "serpent", "rainbow": "rainbow", "frost": "frost", "fire": "ember",
    "hydra": "hydra", "abyss": "abyssal", "celestial": "celestial", "draconic": "draconic",
    "singularity": "singularity", "foam": "foam", "twin": "bubble", "harpoon": "bubble", "explosive": "foam",
    "chain": "electric", "phantom": "phantom", "beast": "living", "revolver": "bubble", "venom": "venom",
    "portal": "portal", "jelly": "electric", "sovereign": "celestial", "hive": "hive", "chaos": "chaos",
    "pearl": "pearl", "rail": "electric", "time": "chrono", "tidal": "tidal",
}
"""Each weapon signature of ``ranger_fx.SIGNATURES`` played as an element style."""

ARCHETYPE_OF_WEAPON = {
    "bubblewood_bow": "arrow", "serpent_longbow": "homing", "rainbow_recurve": "splitter",
    "frostfoam_bow": "arrow", "ember_bubble_bow": "arrow", "hydra_splitter": "arrow",
    "abyssal_eclipse_bow": "arrow", "celestial_starbow": "arrow", "draconic_annihilator": "arrow",
    "bubble_singularity_bow": "arrow",
    "foam_repeater": "bolt", "twinshot_crossbow": "bolt", "hydra_crossbow": "bolt", "bubble_harpoon": "harpoon",
    "frostbite_launcher": "explosive", "explosive_foam_crossbow": "foam_glob", "chain_reaper": "bolt",
    "phantom_bolt": "piercing", "bubble_beast_launcher": "living", "draconic_cataclysm": "dragon_bolt",
    "soapshot": "bubble", "bubble_revolver": "bubble", "double_trouble": "bubble", "foamstorm": "bubble",
    "venom_popper": "bubble", "magma_pop": "bubble", "portal_pistol": "bubble", "jellyfish_blaster": "bubble",
    "mimic_maw": "living", "sovereign_handcannon": "bubble",
    "bubble_carbine": "bubble", "foamstorm_ar": "bubble", "serpent_assault_rifle": "bubble",
    "frostline": "bubble", "emberstorm": "bubble", "tri_bubble_rifle": "bubble", "arc_jelly_rifle": "bubble",
    "hivebreaker": "bubble", "draconic_assault": "bubble", "chaotic_bubble_rifle": "bubble",
    "pearlshot": "pearl", "frostbite_sniper": "explosive", "venom_longshot": "pearl", "bubble_rail": "rail",
    "portal_piercer": "homing", "celestial_longbow_rifle": "pearl", "abyssal_executioner": "piercing",
    "draconic_obliterator": "dragon_bolt", "timebreaker": "pearl", "bubble_singularity_cannon": "pearl",
    "divine_tidebreaker": "tide_arrow",
}
"""Each weapon's archetype: its projectile's shape (``ProjectileVisual``) and what it does (homing, splitting,
exploding, piercing, coming alive). Checked against the specs' visuals and traits in ``check_archetypes``."""

VISUAL_ARCHETYPE = {
    "ARROW": "arrow", "BOLT": "bolt", "FOAM_BOLT": "bolt", "BUBBLE": "bubble", "MINI_BUBBLE": "bubble",
    "GIANT_BUBBLE": "giant_bubble", "PEARL": "pearl", "HARPOON": "harpoon", "DRAGON_BOLT": "dragon_bolt",
    "RAIL_BUBBLE": "rail", "STAR": "star", "SINGULARITY_ORB": "singularity", "FOAM_GLOB": "foam_glob",
    "TIDEBREAKER_SPEAR": "harpoon", "BUBBLE_LANCE": "gate_lance", "PRISMATIC_ORB": "gate_prism",
    "ABYSSAL_SPHERE": "gate_abyss", "FOAM_BOMB": "gate_foam", "HOMING_BUBBLE": "gate_homing",
    "CLUSTER_BUBBLE": "gate_cluster", "TIDE_ARROW": "tide_arrow", "PRISMATIC_TIDE": "prismatic_tide",
    "ABYSSAL_PIERCE": "abyssal_pierce",
}
"""The base of each ``ProjectileVisual`` when no trait asks for another archetype."""

DEFAULT_VISUAL = {"bow": "ARROW", "crossbow": "BOLT", "pistol": "BUBBLE", "rifle": "BUBBLE", "sniper": "PEARL"}
DEFAULT_CHARGE_TICKS = {"bow": 20, "crossbow": 30, "pistol": 30, "rifle": 30, "sniper": 30}
"""``RangerWeaponSpec.Builder``'s charge time by category, ticks, when a spec does not set its own."""
CATEGORY_TRAITS = {"sniper": ("pierce",)}
"""Traits a whole category has by default (``RangerWeaponSpec.Builder``: sniper rounds pierce one creature)."""
TICKS_PER_SECOND = 20.0


@dataclass(frozen=True)
class WeaponInfo:
    """What a weapon's look needs to know about it."""

    id: str
    category: str
    rank: int
    primary: str
    secondary: str
    signature: str
    visual: str
    charged_visual: str
    charges: bool
    charge_ticks: int
    traits: frozenset[str]
    split: int


def _hex(colour: tuple[int, int, int]) -> str:
    return "#{:02X}{:02X}{:02X}".format(*colour)


def _spec_blocks(text: str) -> dict[str, str]:
    """Each weapon's builder chain in RangerSpecs, by id."""
    parts = re.split(r'RangerWeaponSpec\.builder\("', text)
    blocks = {}
    for part in parts[1:]:
        weapon_id = part.split('"', 1)[0]
        blocks[weapon_id] = part
    return blocks


def load_weapon_infos() -> list[WeaponInfo]:
    """Every weapon with its colours, rarity, visuals, charge and traits.

    Raises:
        VfxError: if the Java sources or palettes cannot be read or disagree with each other.
    """
    try:
        weapons = ranger_fx.load_weapons()
        specs = SPECS_JAVA.read_text(encoding="utf-8")
    except (EffectError, OSError) as exc:
        raise VfxError(f"cannot read the weapon sources: {exc}") from exc
    blocks = _spec_blocks(specs)
    infos = []
    for weapon in weapons:
        block = blocks.get(weapon.id)
        if block is None:
            raise VfxError(f"{weapon.id} has no spec in RangerSpecs")
        if weapon.id not in WEAPON_PALETTES and weapon.id not in OWN_PALETTES:
            raise VfxError(f"{weapon.id} has no palette in palette.py")
        visual_match = re.search(r"\.visual\(ProjectileVisual\.(\w+)", block)
        charged_match = re.search(r"\.fullChargeVisual\(ProjectileVisual\.(\w+)", block)
        visual = visual_match.group(1) if visual_match else DEFAULT_VISUAL[weapon.category]
        charge_match = re.search(r"\.charge\((\d+)\)", block)
        modes_match = re.search(r"\.modes\(([^)]*)\)", block)
        charges = weapon.category == "bow" or (modes_match is not None and "CHARGED" in modes_match.group(1))
        traits = set(CATEGORY_TRAITS.get(weapon.category, ()))
        for trait, pattern in (("homing", r"\.homing\("), ("pierce", r"\.pierce\("), ("explosion", r"explosion\("),
                               ("critter", r"critter\("), ("starfall", r"starfall\("), ("harpoon", r"harpoon\(\)"),
                               ("portal", r"portalDive\(\)"), ("chain", r"\.chain\("), ("sticky", r"sticky\("),
                               ("field", r"FieldSpawn\("), ("split", r"(flight|hit)Split\(")):
            if re.search(pattern, block):
                traits.add(trait)
        split_match = re.search(r"(?:flight|hit)Split\((\d+)", block)
        split = int(split_match.group(1)) if split_match else 3
        infos.append(WeaponInfo(weapon.id, weapon.category, weapon.rank, weapon.accent, weapon.secondary,
                                weapon.signature, visual, charged_match.group(1) if charged_match else visual,
                                charges, int(charge_match.group(1)) if charge_match
                                else DEFAULT_CHARGE_TICKS[weapon.category], frozenset(traits), split))
    check_archetypes(infos)
    return infos


def check_archetypes(infos: list[WeaponInfo]) -> None:
    """Every weapon has an archetype that fits its visual and traits.

    Raises:
        VfxError: if a weapon is missing, or its archetype contradicts what its spec says it fires.
    """
    if set(ARCHETYPE_OF_WEAPON) != {info.id for info in infos}:
        raise VfxError("ARCHETYPE_OF_WEAPON does not list exactly the roster's weapons")
    for info in infos:
        archetype = ARCHETYPE_OF_WEAPON[info.id]
        expected = {VISUAL_ARCHETYPE[info.visual]}
        if "critter" in info.traits:
            expected = {"living"}
        if "homing" in info.traits or "portal" in info.traits:
            expected.add("homing")
        if "split" in info.traits:
            expected.add("splitter")
        if "explosion" in info.traits and info.visual in ("BOLT", "PEARL"):
            expected.add("explosive")
        if "pierce" in info.traits and info.visual in ("BOLT", "PEARL", "DRAGON_BOLT"):
            expected.add("piercing")
        if info.signature == "beast":
            expected.add("living")
        if archetype not in expected:
            raise VfxError(f"{info.id}: archetype {archetype} does not fit its visual {info.visual} and traits "
                           f"{sorted(info.traits)} (expected one of {sorted(expected)})")


def weapon_palette(info: WeaponInfo) -> dict[str, str]:
    """A weapon's profile palette: ``core`` its hottest accent, ``shell`` and ``accent`` the colours the server
    gives its shots (``RangerLooks``), ``glow`` its energy colour and ``deep`` its deepest shade (palette.py)."""
    if info.id in OWN_PALETTES:
        return dict(OWN_PALETTES[info.id])
    colours = WEAPON_PALETTES[info.id]
    return {"core": _hex(colours.accent_hot), "shell": info.primary, "accent": info.secondary,
            "glow": _hex(colours.energy), "deep": _hex(colours.accent_deep)}


# ===============================================================================================================
# Profiles: the archetypes' visual languages, then the element and the rarity on top.
# ===============================================================================================================

CATEGORY_SIZE = {"bow": 1.0, "crossbow": 1.1, "pistol": 0.85, "rifle": 0.75, "sniper": 1.25}
"""How big a category's effects are against a bow's."""
CATEGORY_PITCH = {"bow": 1.0, "crossbow": 0.95, "pistol": 1.1, "rifle": 1.05, "sniper": 0.9}
"""How high a category's phase sounds are pitched (rarer weapons go lower, see ``Ctx.pitch``)."""
GROWTH_PER_RANK = 0.06
"""Each rank makes a weapon's cue effects this much larger (Supreme +36%)."""
MODEL_SCALE_PER_RANK = 0.03
"""Each rank draws the projectile this much larger (as ``ShotLooks``: Supreme +18%)."""
TRAIL_PER_RANK = 0.08
"""Each rank lengthens the trail by this share."""
PITCH_PER_RANK = 0.035
"""Each rank lowers a weapon's phase sounds by this share: rarer weapons sound heavier."""
CHARGED_SCALE = 1.35
"""``ShotLooks.CHARGED_SCALE``: a full charge's projectile and effects are this much larger."""
MIN_CHARGE_SECONDS = 0.5
"""The charge cues are spread over at least this long, however quick the weapon."""


@dataclass(frozen=True)
class Ctx:
    """Everything that varies a profile within its archetype.

    palette:  its colours
    style:    its element style
    sound:    its sound character
    pitch:    its phase sounds' pitch
    rank:     its rarity, 0 (Common) .. 6 (Supreme)
    rapid:    whether it fires in streams (rifles): lean cues, short trail
    charge_s: how long its charge takes, seconds
    split:    how many pieces it splits into
    size:     how big its effects are
    charged:  whether this is a full charge's profile
    """

    palette: dict
    style: Style
    sound: str
    pitch: float = 1.0
    rank: int = 0
    rapid: bool = False
    charge_s: float = 1.0
    split: int = 3
    size: float = 1.0
    charged: bool = False

    @property
    def grow(self) -> float:
        """How much larger its effects are for its rarity and charge."""
        return (1.0 + GROWTH_PER_RANK * self.rank) * (1.2 if self.charged else 1.0)

    def scale(self, value: float) -> float:
        """An effect's size for this weapon."""
        return r3(value * self.size * self.grow)

    def snd(self, kind: str) -> str:
        """The id of this weapon's phase sound of a kind."""
        return f"{SOUND_PREFIX}.{self.sound}.{kind}"


def r3(value: float) -> float:
    """A number rounded to three decimals (whole numbers stay whole)."""
    rounded = round(float(value), 3)
    return int(rounded) if rounded == int(rounded) else rounded


def fx(name: str) -> str:
    """An effect's id as profiles write it."""
    return f"{FX_FOLDER}/{name}"


LINGER = "_linger"
"""A cue marked as lingering on the spot (after-glow, residue): left out of boss impacts, which must not cover the
boss for longer than a normal hit."""


def cue(at: float, effect: str | None = None, sound: str | None = None, *, tint: str | None = None,
        follow: str | None = None, scale: float | None = None, strength: float | None = None,
        volume: float | None = None, pitch: float | None = None, repeat: tuple[float, int] | None = None,
        scale_by: str | None = None, quality: str = "low", linger: bool = False) -> Cue:
    """A cue, with only the keys that differ from the format's defaults."""
    result: Cue = {"at": r3(at)}
    if effect is not None:
        result["fx"] = fx(effect)
    if sound is not None:
        result["sound"] = sound
    if volume is not None:
        result["volume"] = r3(volume)
    if pitch is not None:
        result["pitch"] = r3(min(2.0, max(0.5, pitch)))
    if scale is not None and r3(scale) != 1:
        result["scale"] = r3(scale)
    if strength is not None:
        result["strength"] = r3(strength)
    if tint is not None:
        result["tint"] = tint
    if follow is not None and follow != "none":
        result["follow"] = follow
    if repeat is not None and repeat[1] > 1:
        result["repeat"] = {"every": r3(repeat[0]), "times": int(repeat[1])}
    if scale_by is not None:
        result["scale_by"] = scale_by
    if quality != "low":
        result["min_quality"] = quality
    if linger:
        result[LINGER] = True
    return result


def sound_cue(ctx: Ctx, kind: str, at: float = 0.0, *, volume: float = 1.0, pitch: float = 1.0,
              follow: str | None = None, repeat: tuple[float, int] | None = None, quality: str = "low") -> Cue:
    """A cue playing the weapon's phase sound of a kind."""
    return cue(at, sound=ctx.snd(kind), volume=volume, pitch=ctx.pitch * pitch, follow=follow, repeat=repeat,
               quality=quality)


def shared_sound(ctx: Ctx, name: str, at: float = 0.0, *, volume: float = 1.0, pitch: float = 1.0,
                 follow: str | None = None) -> Cue:
    """A cue playing an archetype sound (lock, pierce, ricochet, split, transform, squeeze)."""
    return cue(at, sound=f"{SOUND_PREFIX}.{name}", volume=volume, pitch=ctx.pitch * pitch, follow=follow)


def styled(ctx: Ctx, part: str) -> tuple[str, str | None]:
    """A style effect's name and the tint it is played with (neutral styles take the weapon's colour)."""
    return f"style/{ctx.style.name}_{part}", ("shell" if ctx.style.tinted else None)


@dataclass
class Look:
    """An archetype's own language: how its model moves, its shells, its trail and the cues of its phases (every
    phase it leaves out is played the generic way)."""

    model: dict
    shells: list
    length: float
    layers: list
    prepare: str
    charge: str
    release: list
    phases: dict = field(default_factory=dict)


def layer(kind: str, *, width=None, colour: str | None = None, alpha: float | None = None,
          fade: float | None = None, material: str | None = None, count: int | None = None,
          radius: float | None = None, twist: float | None = None, every: float | None = None,
          quality: str = "low") -> dict:
    """A trail layer, with only the keys given."""
    result: dict = {"kind": kind}
    for key, value in (("width", width), ("color", colour), ("alpha", alpha), ("fade", fade),
                       ("material", material), ("count", count), ("radius", radius), ("twist", twist),
                       ("every", every)):
        if value is not None:
            result[key] = value if not isinstance(value, float) else r3(value)
    if quality != "low":
        result["min_quality"] = quality
    return result


def shell_spec(radius: float, material: str, *, colour: str | None = None, alpha: float | None = None,
               wobble: float | None = None, hertz: float | None = None, pulse: float | None = None,
               spin: float | None = None) -> dict:
    """A shell, with only the keys given."""
    result: dict = {"radius": r3(radius), "material": material}
    for key, value in (("color", colour), ("alpha", alpha), ("wobble", wobble), ("hertz", hertz),
                       ("pulse", pulse), ("spin", spin)):
        if value is not None:
            result[key] = value if isinstance(value, str) else r3(value)
    return result


def taper(head: float, tail: float = 0.0, middle: float | None = None) -> list:
    """A width from the head to the tail (optionally through a middle at half way)."""
    points = [[0, r3(head)]]
    if middle is not None:
        points.append([0.5, r3(middle)])
    points.append([1, r3(tail)])
    return points


# ---------------------------------------------------------------------------------------------------------------
# Generic phases (what every archetype does unless it says otherwise; every profile dresses every phase, because
# special ammunition can make any projectile pierce, bounce, split, home, explode or come alive)
# ---------------------------------------------------------------------------------------------------------------

def charge_cues(ctx: Ctx, effect: str) -> list[Cue]:
    """A charge spread over the weapon's charge time: the archetype's charge effect drawn in again and again, the
    core growing, and ticks that quicken and rise in four steps (the brief's gradual build-up)."""
    window = max(MIN_CHARGE_SECONDS, ctx.charge_s)
    cues = [
        cue(0.0, effect, tint="glow", follow="muzzle", scale=ctx.scale(1.0), scale_by="charge",
            repeat=(0.25, max(1, math.ceil(window / 0.25)))),
        cue(0.1, "charge_core", tint="core", follow="muzzle", scale=ctx.scale(0.9), scale_by="charge",
            repeat=(0.35, max(1, math.ceil(window / 0.35)))),
    ]
    starts = [0.0, 0.3, 0.6, 0.85]
    gaps = [0.1, 0.075, 0.06, 0.05]
    pitches = [0.9, 1.0, 1.1, 1.22]
    volumes = [0.35, 0.42, 0.5, 0.58]
    for index, start in enumerate(starts):
        end = starts[index + 1] if index + 1 < len(starts) else 1.0
        span = (end - start) * window
        gap = max(0.05, gaps[index] * window)
        times = max(1, int(span / gap))
        cues.append(sound_cue(ctx, "charge", start * window, volume=volumes[index], pitch=pitches[index],
                              follow="muzzle", repeat=(gap, times)))
    return cues


def generic_phases(ctx: Ctx, look: Look) -> dict:
    """Every phase played the generic way, with the archetype's prepare, charge and release effects."""
    lean = ctx.rapid and not ctx.charged
    burst_name, burst_tint = styled(ctx, "burst")
    residue_name, residue_tint = styled(ctx, "residue")
    impact_entity = [
        cue(0.0, "impact_contact", tint="core", scale=ctx.scale(1.0), scale_by="target_size"),
        sound_cue(ctx, "impact", 0.0, volume=0.9),
        cue(0.02, "impact_core", tint="glow", scale=ctx.scale(0.8), scale_by="target_size"),
        cue(0.03, burst_name, tint=burst_tint, scale=ctx.scale(0.9), scale_by="target_size"),
    ]
    impact_block = [
        cue(0.0, "impact_contact", tint="core", scale=ctx.scale(1.0)),
        sound_cue(ctx, "impact", 0.0, volume=0.85, pitch=0.95),
        cue(0.02, "impact_debris", tint="shell", scale=ctx.scale(1.0)),
        cue(0.03, burst_name, tint=burst_tint, scale=ctx.scale(0.8)),
    ]
    split_count = min(SPLIT_COUNTS, key=lambda candidate: (abs(candidate - ctx.split), candidate))
    return {
        "prepare": [cue(0.0, look.prepare, tint="glow", follow="muzzle", scale=ctx.scale(1.0)),
                    sound_cue(ctx, "prepare", volume=0.55, follow="muzzle")],
        "charge": charge_cues(ctx, look.charge),
        "charge_full": [
            cue(0.0, "charge_full_flare", tint="glow", follow="muzzle", scale=ctx.scale(1.0)),
            sound_cue(ctx, "charge_full", volume=0.85, follow="muzzle"),
            cue(0.3, "charge_core", tint="core", follow="muzzle", scale=ctx.scale(1.0), repeat=(0.4, 10),
                quality="medium"),
        ],
        "release": [
            cue(0.0, "form_shell", tint="core", follow="muzzle", scale=ctx.scale(0.8),
                quality="medium" if lean else "low"),
            sound_cue(ctx, "form", volume=0.45, follow="muzzle", quality="medium" if lean else "low"),
            cue(0.02, "release_flash", tint="glow", follow="muzzle", scale=ctx.scale(1.0), scale_by="power"),
            sound_cue(ctx, "release", 0.02, volume=0.6 if lean else 0.9, follow="muzzle"),
        ] + [dict(item) for item in look.release],
        "flight": [sound_cue(ctx, "flight", 0.05, volume=0.25, follow="projectile", quality="medium")] if lean else [
            sound_cue(ctx, "flight", 0.05, volume=0.4, follow="projectile", repeat=(0.7, 4))],
        "homing_lock": [
            cue(0.0, "lock_mark", tint="accent", follow="target", scale=ctx.scale(1.0), scale_by="target_size"),
            cue(0.0, "lock_ping", tint="glow", follow="projectile", scale=ctx.scale(1.0)),
            shared_sound(ctx, "lock", volume=0.7, follow="projectile"),
        ],
        "pierce": [
            cue(0.0, "pierce_flash", tint="core", scale=ctx.scale(1.0), scale_by="target_size"),
            cue(0.0, "pierce_flex", tint="shell", follow="projectile", scale=ctx.scale(1.0)),
            shared_sound(ctx, "pierce", volume=0.8),
            cue(0.02, "pierce_wake", tint="glow", scale=ctx.scale(1.0), quality="medium"),
        ],
        "ricochet": [
            cue(0.0, "ricochet_spark", tint="glow", scale=ctx.scale(1.0)),
            shared_sound(ctx, "ricochet", volume=0.75),
        ],
        "split": [
            cue(0.0, f"split_open_{split_count}", tint="shell", scale=ctx.scale(1.0)),
            cue(0.0, "split_core", tint="core", scale=ctx.scale(0.9)),
            shared_sound(ctx, "split", volume=0.85),
        ],
        "transform": [
            cue(0.0, "transform_open", tint="shell", follow="projectile", scale=ctx.scale(1.0)),
            shared_sound(ctx, "transform", volume=0.85, follow="projectile"),
            cue(0.12, "transform_form", tint="glow", follow="projectile", scale=ctx.scale(1.0)),
            cue(0.35, "transform_eyes", tint="core", follow="projectile", scale=ctx.scale(1.0),
                quality="medium"),
            cue(0.5, "transform_settle", tint="accent", follow="projectile", scale=ctx.scale(1.0)),
        ],
        "impact": {
            "entity": impact_entity,
            "block": impact_block,
            "liquid": [
                cue(0.0, "impact_splash", tint="shell", scale=ctx.scale(1.0)),
                cue(0.02, "impact_contact", tint="core", scale=ctx.scale(0.6)),
                sound_cue(ctx, "impact", 0.0, volume=0.8, pitch=1.15),
                cue(0.1, "residue_foam", tint="shell", scale=ctx.scale(0.8), quality="medium"),
            ],
        },
        "explode": [
            cue(0.0, "blast_contact", tint="core", scale=ctx.scale(1.0)),
            sound_cue(ctx, "explode", 0.0, volume=1.0),
            cue(0.03, "blast_core", tint="core", scale=ctx.scale(1.0), scale_by="power"),
            cue(0.07, "blast_shell", tint="shell", scale=ctx.scale(1.0)),
            cue(0.1, "blast_wave", tint="glow", scale=ctx.scale(1.0), strength=1.0),
            cue(0.14, "blast_fragments", tint="accent", scale=ctx.scale(1.0)),
            cue(0.2, "blast_cloud", tint="shell", scale=ctx.scale(1.0), quality="medium"),
            cue(0.45, "blast_embers", tint="glow", scale=ctx.scale(1.0), quality="medium"),
            cue(0.9, "residue_glow", tint="glow", scale=ctx.scale(1.2), quality="high"),
        ],
        "residue": [
            cue(0.0, residue_name, tint=residue_tint, scale=ctx.scale(1.0), quality="medium"),
            cue(0.05, "residue_glow", tint="glow", scale=ctx.scale(0.9), quality="medium"),
            sound_cue(ctx, "residue", 0.05, volume=0.4),
        ],
        "fade": [
            cue(0.0, "fade_wisp", tint="glow", follow="projectile", scale=ctx.scale(1.0)),
            sound_cue(ctx, "residue", 0.0, volume=0.25, pitch=1.25, follow="projectile", quality="medium"),
        ],
    }


# ---------------------------------------------------------------------------------------------------------------
# The archetypes
# ---------------------------------------------------------------------------------------------------------------

def look_bubble(ctx: Ctx) -> Look:
    """A: a magic bubble, not a plain ball. Two films of soap at their own wobble and turn, a spinning glowing core,
    tiny bubbles inside, veins of energy twisting along a wide iridescent wake. On a hit the film first squeezes
    in, then bursts open in foam, rainbow film and little bubbles."""
    s = ctx.scale
    burst_name, burst_tint = styled(ctx, "burst")
    entity = [
        cue(0.0, "bubble_squeeze", tint="shell", follow="target", scale=s(1.0), scale_by="target_size"),
        shared_sound(ctx, "squeeze", volume=0.55),
        cue(0.08, "bubble_burst", tint="shell", scale=s(1.0), scale_by="target_size"),
        sound_cue(ctx, "impact", 0.08, volume=0.9),
        cue(0.08, "impact_core", tint="core", scale=s(0.7), scale_by="target_size"),
        cue(0.1, burst_name, tint=burst_tint, scale=s(0.8), scale_by="target_size"),
        cue(0.3, "residue_foam", tint="shell", scale=s(0.8), quality="medium", linger=True),
    ]
    block = [
        cue(0.0, "bubble_squeeze", tint="shell", scale=s(1.0)),
        shared_sound(ctx, "squeeze", volume=0.5),
        cue(0.08, "bubble_burst", tint="shell", scale=s(1.0)),
        sound_cue(ctx, "impact", 0.08, volume=0.85),
        cue(0.1, "impact_debris", tint="shell", scale=s(0.8)),
        cue(0.12, burst_name, tint=burst_tint, scale=s(0.7)),
        cue(0.3, "residue_foam", tint="shell", scale=s(0.8), quality="medium", linger=True),
    ]
    flight = [] if ctx.rapid else [cue(0.15, "inner_bubbles", tint="shell", follow="projectile", scale=s(1.0),
                                       repeat=(0.6, 5), quality="medium")]
    return Look(
        model={"scale": 1.0, "wobble": 0.12, "wobble_hertz": 3.0, "spin": 90},
        shells=[shell_spec(0.26, "iridescent", alpha=0.35, wobble=0.12, hertz=2.5, spin=60),
                shell_spec(0.2, "iridescent", alpha=0.22, wobble=0.08, hertz=3.4, spin=-90),
                shell_spec(0.1, "emissive", colour="core", alpha=0.8, pulse=0.12, hertz=6, spin=540)],
        length=0.45,
        layers=[layer("core", width=taper(0.04), colour="core", fade=0.15, material="emissive"),
                layer("sheath", width=taper(0.18, 0.02, 0.1), colour="shell", alpha=0.4, fade=0.4,
                      material="iridescent"),
                layer("bands", width=0.025, colour="accent", alpha=0.7, fade=0.3, count=2, radius=0.1,
                      twist=540, quality="medium"),
                layer("afterimage", colour="shell", alpha=0.35, fade=0.18, every=0.06, quality="high")],
        prepare="prepare_bubbles", charge="charge_bubbles",
        release=[cue(0.02, "bubble_spawn", tint="shell", follow="muzzle", scale=s(1.0),
                     quality="medium" if ctx.rapid else "low")],
        phases={"impact": {"entity": entity, "block": block}, "flight_extra": flight,
                "fade": [cue(0.0, "fade_pop", tint="shell", follow="projectile", scale=s(1.0)),
                         shared_sound(ctx, "squeeze", volume=0.3, pitch=1.3, follow="projectile")]},
    )


def look_giant_bubble(ctx: Ctx) -> Look:
    """A huge wobbling bubble: four films and a glowing heart, a slow heavy wobble; it squeezes twice, deeper the
    second time, before it bursts in a wave of foam."""
    s = ctx.scale
    base = look_bubble(ctx)
    burst_name, burst_tint = styled(ctx, "burst")
    entity = [
        cue(0.0, "bubble_squeeze", tint="shell", follow="target", scale=s(1.8), scale_by="target_size"),
        shared_sound(ctx, "squeeze", volume=0.7, pitch=0.8),
        cue(0.09, "bubble_squeeze", tint="accent", follow="target", scale=s(1.4), scale_by="target_size"),
        cue(0.17, "bubble_burst", tint="shell", scale=s(2.2), scale_by="target_size"),
        sound_cue(ctx, "impact", 0.17, volume=1.0, pitch=0.85),
        cue(0.17, "impact_core", tint="core", scale=s(1.2), scale_by="target_size"),
        cue(0.19, "impact_ring", tint="glow", scale=s(1.4), scale_by="target_size"),
        cue(0.2, burst_name, tint=burst_tint, scale=s(1.3), scale_by="target_size"),
        cue(0.35, "foam_blast", tint="shell", scale=s(0.8), quality="medium", linger=True),
    ]
    block = []
    for item in entity:
        on_block = {key: value for key, value in item.items() if key not in ("follow", "scale_by")}
        block.append(on_block)
    base.model = {"scale": 1.0, "wobble": 0.18, "wobble_hertz": 1.6, "spin": 45}
    base.shells = [shell_spec(0.6, "iridescent", alpha=0.3, wobble=0.18, hertz=1.6, spin=30),
                   shell_spec(0.5, "iridescent", alpha=0.2, wobble=0.12, hertz=2.3, spin=-45),
                   shell_spec(0.3, "emissive", colour="glow", alpha=0.25, pulse=0.1, hertz=3),
                   shell_spec(0.12, "emissive", colour="core", alpha=0.7, spin=360)]
    base.length = 0.6
    base.layers = [layer("sheath", width=taper(0.45, 0.05, 0.3), colour="shell", alpha=0.3, fade=0.5,
                         material="iridescent"),
                   layer("core", width=taper(0.06), colour="core", fade=0.2, material="emissive"),
                   layer("bands", width=0.03, colour="accent", alpha=0.6, fade=0.4, count=3, radius=0.25,
                         twist=300, quality="medium"),
                   layer("afterimage", colour="shell", alpha=0.3, fade=0.25, every=0.08, quality="high")]
    base.release = [cue(0.02, "bubble_spawn", tint="shell", follow="muzzle", scale=s(1.8)),
                    cue(0.04, "release_impulse", tint="glow", follow="muzzle", scale=s(1.2), quality="medium")]
    base.phases["impact"] = {"entity": entity, "block": block}
    return base


def look_piercing(ctx: Ctx) -> Look:
    """B: a lance of energy. A bright axis spinning fast inside a thin glow, rings twisting tight round a long
    intense line that lasts after it; it surges as it flies. Passing through a creature it flashes, leaves a wake
    and its shell flexes for an instant."""
    s = ctx.scale
    burst_name, burst_tint = styled(ctx, "burst")
    return Look(
        model={"scale": 1.0, "wobble": 0.0, "spin": 900},
        shells=[shell_spec(0.16, "emissive", colour="glow", alpha=0.25, pulse=0.05, hertz=10, spin=900),
                shell_spec(0.07, "emissive", colour="core", alpha=0.95, spin=1440)],
        length=0.8,
        layers=[layer("core", width=taper(0.035, 0.01), colour="core", fade=0.5, material="emissive"),
                layer("sheath", width=taper(0.08), colour="glow", alpha=0.5, fade=0.2, material="additive"),
                layer("bands", width=0.015, colour="shell", alpha=0.8, fade=0.25, count=3, radius=0.06,
                      twist=1440),
                layer("afterimage", colour="glow", alpha=0.5, fade=0.12, every=0.03, quality="medium")],
        prepare="prepare_glint", charge="charge_rings",
        release=[cue(0.02, "release_lance", tint="core", follow="muzzle", scale=s(1.0))],
        phases={
            "flight_extra": [cue(0.2, "flight_accel", tint="glow", follow="projectile", scale=s(1.0),
                                 repeat=(0.45, 5), quality="medium"),
                             cue(0.1, "flight_pulse", tint="shell", follow="projectile", scale=s(0.8),
                                 repeat=(0.3, 8), quality="high")],
            "pierce": [cue(0.0, "pierce_flash", tint="core", scale=s(1.2), scale_by="target_size"),
                       cue(0.0, "pierce_flex", tint="shell", follow="projectile", scale=s(1.0)),
                       shared_sound(ctx, "pierce", volume=0.9),
                       cue(0.02, "pierce_wake", tint="glow", scale=s(1.0)),
                       cue(0.03, "impact_ring", tint="shell", scale=s(0.6), quality="medium"),
                       cue(0.04, burst_name, tint=burst_tint, scale=s(0.5), quality="medium")],
            "impact": {"entity": [
                cue(0.0, "impact_contact", tint="core", scale=s(1.0), scale_by="target_size"),
                sound_cue(ctx, "impact", 0.0, volume=0.9),
                cue(0.01, "impact_core", tint="glow", scale=s(0.8), scale_by="target_size"),
                cue(0.02, "impact_ring", tint="shell", scale=s(0.9), scale_by="target_size"),
                cue(0.03, burst_name, tint=burst_tint, scale=s(0.8), scale_by="target_size"),
                cue(0.1, "impact_glow", tint="glow", scale=s(0.8), quality="medium", linger=True)]},
        },
    )


def look_rail(ctx: Ctx) -> Look:
    """A rail shot: a beam that hangs in the air, rings racing round it, frequent afterimages; it bursts in a
    narrow flash with rings stacked along its line."""
    s = ctx.scale
    base = look_piercing(ctx)
    burst_name, burst_tint = styled(ctx, "burst")
    base.model = {"scale": 1.0, "wobble": 0.0, "spin": 1440}
    base.shells = [shell_spec(0.12, "emissive", colour="shell", alpha=0.3, spin=1440),
                   shell_spec(0.06, "emissive", colour="core", alpha=1.0)]
    base.length = 1.5
    base.layers = [layer("core", width=taper(0.05, 0.03), colour="core", fade=0.9, material="emissive"),
                   layer("sheath", width=taper(0.14, 0.02), colour="shell", alpha=0.45, fade=0.5,
                         material="additive"),
                   layer("bands", width=0.015, colour="glow", alpha=0.9, fade=0.6, count=3, radius=0.08,
                         twist=2160),
                   layer("afterimage", colour="core", alpha=0.45, fade=0.1, every=0.02, quality="medium")]
    base.release = [cue(0.02, "release_lance", tint="core", follow="muzzle", scale=s(1.3)),
                    cue(0.03, "release_impulse", tint="shell", follow="muzzle", scale=s(1.0))]
    base.phases["flight_extra"] = [cue(0.05, "flight_pulse", tint="glow", follow="projectile", scale=s(0.7),
                                       repeat=(0.15, 12), quality="medium")]
    base.phases["impact"] = {"entity": [
        cue(0.0, "rail_burst", tint="core", scale=s(1.0), scale_by="target_size"),
        sound_cue(ctx, "impact", 0.0, volume=1.0),
        cue(0.02, "impact_ring", tint="shell", scale=s(1.0), scale_by="target_size"),
        cue(0.03, burst_name, tint=burst_tint, scale=s(0.9), scale_by="target_size"),
        cue(0.1, "impact_glow", tint="glow", scale=s(0.8), quality="medium", linger=True)]}
    base.phases["pierce"] = [cue(0.0, "rail_burst", tint="core", scale=s(0.6), scale_by="target_size"),
                             cue(0.0, "pierce_flex", tint="shell", follow="projectile", scale=s(1.0)),
                             shared_sound(ctx, "pierce", volume=0.9, pitch=1.1),
                             cue(0.02, "pierce_wake", tint="glow", scale=s(1.2))]
    return base


def look_explosive(ctx: Ctx) -> Look:
    """C: an unstable charge. A pulsing hot core in a jittering shell, a fuse of sparks spiralling over a smoke
    trail that widens behind it. Its burst is staged: contact, a bright core, an expanding shell, the shock wave,
    flung fragments, a cloud, embers and a fading glow."""
    s = ctx.scale
    burst_name, burst_tint = styled(ctx, "burst")
    residue_name, residue_tint = styled(ctx, "residue")
    explode = [
        cue(0.0, "blast_contact", tint="core", scale=s(1.0)),
        sound_cue(ctx, "explode", 0.0, volume=1.1),
        cue(0.04, "blast_core", tint="core", scale=s(1.1), scale_by="power"),
        cue(0.08, "blast_shell", tint="shell", scale=s(1.0), scale_by="power"),
        cue(0.12, "blast_wave", tint="glow", scale=s(1.0), strength=1.0, scale_by="power"),
        cue(0.16, "blast_fragments", tint="accent", scale=s(1.0)),
        cue(0.18, burst_name, tint=burst_tint, scale=s(1.2)),
        cue(0.24, "blast_cloud", tint="shell", scale=s(1.0), quality="medium"),
        cue(0.5, "blast_embers", tint="glow", scale=s(1.0), quality="medium"),
        cue(0.6, residue_name, tint=residue_tint, scale=s(1.0), quality="medium"),
        sound_cue(ctx, "residue", 0.6, volume=0.5),
        cue(1.0, "residue_glow", tint="glow", scale=s(1.3), quality="high"),
    ]
    return Look(
        model={"scale": 1.0, "wobble": 0.08, "wobble_hertz": 7.0, "spin": 240},
        shells=[shell_spec(0.22, "translucent", colour="shell", alpha=0.3, wobble=0.15, hertz=7),
                shell_spec(0.12, "emissive", colour="core", alpha=0.9, pulse=0.25, hertz=8)],
        length=0.6,
        layers=[layer("core", width=taper(0.06, 0.0, 0.04), colour="core", fade=0.12, material="emissive"),
                layer("sheath", width=taper(0.12, 0.35), colour="deep", alpha=0.35, fade=0.9,
                      material="translucent"),
                layer("bands", width=0.02, colour="accent", alpha=0.9, fade=0.2, count=1, radius=0.05,
                      twist=900, quality="medium")],
        prepare="prepare_heat", charge="charge_unstable",
        release=[cue(0.02, "release_smoke", tint="shell", follow="muzzle", scale=s(1.0))],
        phases={
            "flight_extra": [cue(0.1, "flight_pulse", tint="accent", follow="projectile", scale=s(0.7),
                                 repeat=(0.2, 12), quality="medium")],
            "impact": {"entity": [
                cue(0.0, "blast_contact", tint="core", scale=s(1.0), scale_by="target_size"),
                sound_cue(ctx, "impact", 0.0, volume=0.9),
                cue(0.03, "blast_core", tint="core", scale=s(0.7), scale_by="target_size"),
                cue(0.05, burst_name, tint=burst_tint, scale=s(0.9), scale_by="target_size")]},
            "explode": explode,
        },
    )


def look_foam_glob(ctx: Ctx) -> Look:
    """A glob of unstable foam: a thick wobbling shell round a flickering hot core, dripping foam. It splats and
    sticks, then bursts in a blast of foam, bubbles and droplets."""
    s = ctx.scale
    base = look_explosive(ctx)
    burst_name, burst_tint = styled(ctx, "burst")
    base.model = {"scale": 1.0, "wobble": 0.2, "wobble_hertz": 3.5, "spin": 120}
    base.shells = [shell_spec(0.3, "translucent", colour="shell", alpha=0.5, wobble=0.22, hertz=3.5),
                   shell_spec(0.14, "emissive", colour="core", alpha=0.8, pulse=0.3, hertz=6)]
    base.length = 0.5
    base.layers = [layer("sheath", width=taper(0.2, 0.06), colour="shell", alpha=0.5, fade=0.6,
                         material="translucent"),
                   layer("core", width=taper(0.05), colour="core", fade=0.15, material="emissive"),
                   layer("bands", width=0.02, colour="accent", alpha=0.8, fade=0.25, count=1, radius=0.08,
                         twist=420, quality="medium")]
    base.prepare = "prepare_bubbles"
    base.release = [cue(0.02, "release_smoke", tint="shell", follow="muzzle", scale=s(1.0)),
                    cue(0.03, "bubble_spawn", tint="shell", follow="muzzle", scale=s(1.2))]
    base.phases["impact"] = {"entity": [
        cue(0.0, "impact_splat", tint="shell", scale=s(1.0), scale_by="target_size"),
        sound_cue(ctx, "impact", 0.0, volume=0.9, pitch=0.9),
        cue(0.03, burst_name, tint=burst_tint, scale=s(0.8), scale_by="target_size")]}
    base.phases["explode"] = [
        cue(0.0, "blast_contact", tint="core", scale=s(1.0)),
        sound_cue(ctx, "explode", 0.0, volume=1.1),
        cue(0.03, "foam_blast", tint="shell", scale=s(1.2), scale_by="power"),
        cue(0.05, "blast_core", tint="core", scale=s(0.9)),
        cue(0.08, "blast_shell", tint="shell", scale=s(1.0)),
        cue(0.12, "blast_wave", tint="glow", scale=s(1.0), strength=1.0),
        cue(0.16, burst_name, tint=burst_tint, scale=s(1.1)),
        cue(0.2, "blast_cloud", tint="shell", scale=s(1.1), quality="medium"),
        cue(0.5, "residue_foam", tint="shell", scale=s(1.2), quality="medium"),
        sound_cue(ctx, "residue", 0.5, volume=0.5),
    ]
    return base


def look_homing(ctx: Ctx) -> Look:
    """D: a seeker. A glowing head in a pulsing halo, a wide helix and a long soft wake that shows every curve of
    its path. When it locks on, a reticle closes on its target and it surges; on the hit the reticle shatters."""
    s = ctx.scale
    burst_name, burst_tint = styled(ctx, "burst")
    return Look(
        model={"scale": 1.0, "wobble": 0.04, "wobble_hertz": 5.0, "spin": 360},
        shells=[shell_spec(0.2, "emissive", colour="glow", alpha=0.2, pulse=0.15, hertz=3, spin=360),
                shell_spec(0.09, "emissive", colour="core", alpha=0.9, spin=720)],
        length=1.0,
        layers=[layer("core", width=taper(0.04), colour="core", fade=0.3, material="emissive"),
                layer("sheath", width=taper(0.14, 0.04), colour="shell", alpha=0.45, fade=0.7, material="additive"),
                layer("bands", width=0.02, colour="accent", alpha=0.8, fade=0.5, count=1, radius=0.14, twist=360),
                layer("afterimage", colour="glow", alpha=0.35, fade=0.25, every=0.05, quality="high")],
        prepare="prepare_glint", charge="charge_scan",
        release=[cue(0.02, "release_spiral", tint="accent", follow="muzzle", scale=s(1.0))],
        phases={
            "flight_extra": [cue(0.15, "homing_curve", tint="shell", follow="projectile", scale=s(1.0),
                                 repeat=(0.3, 8), quality="medium")],
            "homing_lock": [
                cue(0.0, "lock_mark", tint="accent", follow="target", scale=s(1.1), scale_by="target_size"),
                cue(0.0, "lock_ping", tint="glow", follow="projectile", scale=s(1.0)),
                shared_sound(ctx, "lock", volume=0.8, follow="projectile"),
                cue(0.1, "flight_accel", tint="glow", follow="projectile", scale=s(1.0)),
                cue(0.3, "lock_mark", tint="core", follow="target", scale=s(0.8), scale_by="target_size",
                    quality="medium"),
            ],
            "impact": {"entity": [
                cue(0.0, "impact_contact", tint="core", scale=s(1.0), scale_by="target_size"),
                sound_cue(ctx, "impact", 0.0, volume=0.9),
                cue(0.0, "lock_shatter", tint="accent", follow="target", scale=s(1.0), scale_by="target_size"),
                cue(0.02, "impact_core", tint="glow", scale=s(0.8), scale_by="target_size"),
                cue(0.04, burst_name, tint=burst_tint, scale=s(0.8), scale_by="target_size"),
                cue(0.12, "impact_glow", tint="glow", scale=s(0.7), quality="medium", linger=True)]},
        },
    )


def look_splitter(ctx: Ctx) -> Look:
    """E: one projectile that will become several. Three strands twist round its core from the start; segments
    gather round it in flight; when it splits its shell opens into the weapon's number of pieces and the core
    breaks away forward."""
    s = ctx.scale
    burst_name, burst_tint = styled(ctx, "burst")
    split_count = min(SPLIT_COUNTS, key=lambda candidate: (abs(candidate - ctx.split), candidate))
    return Look(
        model={"scale": 1.0, "wobble": 0.05, "wobble_hertz": 4.0, "spin": 180},
        shells=[shell_spec(0.2, "iridescent", alpha=0.3, wobble=0.05, hertz=4, spin=240),
                shell_spec(0.15, "emissive", colour="accent", alpha=0.3, pulse=0.08, hertz=5, spin=-480),
                shell_spec(0.08, "emissive", colour="core", alpha=0.9)],
        length=0.5,
        layers=[layer("core", width=taper(0.05), colour="core", fade=0.2, material="emissive"),
                layer("bands", width=0.03, colour="shell", alpha=0.85, fade=0.35, count=3, radius=0.09, twist=480),
                layer("sheath", width=taper(0.12, 0.02), colour="glow", alpha=0.3, fade=0.3, material="additive",
                      quality="medium")],
        prepare="prepare_glint", charge="charge_vortex",
        release=[cue(0.02, "release_lance", tint="shell", follow="muzzle", scale=s(1.0))],
        phases={
            "flight_extra": [cue(0.12, "split_segments", tint="accent", follow="projectile", scale=s(1.0),
                                 repeat=(0.55, 5))],
            "split": [
                cue(0.0, "split_segments", tint="accent", follow="projectile", scale=s(1.1)),
                cue(0.06, f"split_open_{split_count}", tint="shell", scale=s(1.2)),
                cue(0.06, "split_core", tint="core", scale=s(1.0)),
                shared_sound(ctx, "split", 0.06, volume=0.9),
                cue(0.08, "impact_ring", tint="glow", scale=s(0.5), quality="medium"),
                cue(0.1, burst_name, tint=burst_tint, scale=s(0.6), quality="medium"),
            ],
            "impact": {"entity": [
                cue(0.0, "impact_contact", tint="core", scale=s(1.0), scale_by="target_size"),
                sound_cue(ctx, "impact", 0.0, volume=0.9),
                cue(0.02, "split_open_3", tint="accent", scale=s(0.7), scale_by="target_size"),
                cue(0.02, "impact_core", tint="glow", scale=s(0.8), scale_by="target_size"),
                cue(0.04, burst_name, tint=burst_tint, scale=s(0.8), scale_by="target_size")]},
        },
    )


def look_living(ctx: Ctx) -> Look:
    """F: a living bubble. A pink membrane breathing slowly round a film and a heartbeat core, a slimy wake with
    two tentacle bands wriggling in it. When it transforms its membrane tears, parts gather, eyes open and the
    creature settles; when it is done it shrinks and pops on its own."""
    s = ctx.scale
    burst_name, burst_tint = styled(ctx, "burst")
    return Look(
        model={"scale": 1.0, "wobble": 0.16, "wobble_hertz": 2.2, "spin": 0},
        shells=[shell_spec(0.24, "translucent", colour="shell", alpha=0.45, wobble=0.18, hertz=2.2),
                shell_spec(0.18, "iridescent", alpha=0.2, wobble=0.1, hertz=1.6),
                shell_spec(0.07, "emissive", colour="glow", alpha=0.8, pulse=0.3, hertz=1.8)],
        length=0.55,
        layers=[layer("sheath", width=taper(0.16, 0.03, 0.12), colour="shell", alpha=0.45, fade=0.5,
                      material="translucent"),
                layer("core", width=taper(0.03), colour="glow", fade=0.2, material="emissive"),
                layer("bands", width=0.03, colour="accent", alpha=0.7, fade=0.45, count=2, radius=0.12,
                      twist=200)],
        prepare="prepare_bubbles", charge="charge_heartbeat",
        release=[cue(0.02, "release_squelch", tint="shell", follow="muzzle", scale=s(1.0))],
        phases={
            "transform": [
                cue(0.0, "transform_open", tint="shell", follow="projectile", scale=s(1.1)),
                shared_sound(ctx, "transform", volume=0.9, follow="projectile"),
                cue(0.1, "transform_form", tint="glow", follow="projectile", scale=s(1.1)),
                cue(0.3, "transform_eyes", tint="core", follow="projectile", scale=s(1.0)),
                cue(0.45, "bubble_burst", tint="shell", follow="projectile", scale=s(0.6), quality="medium"),
                cue(0.55, "transform_settle", tint="accent", follow="projectile", scale=s(1.0)),
                cue(0.6, burst_name, tint=burst_tint, follow="projectile", scale=s(0.6), quality="medium"),
            ],
            "impact": {"entity": [
                cue(0.0, "impact_splat", tint="shell", scale=s(1.0), scale_by="target_size"),
                sound_cue(ctx, "impact", 0.0, volume=0.9),
                cue(0.02, "impact_core", tint="core", scale=s(0.6), scale_by="target_size"),
                cue(0.04, burst_name, tint=burst_tint, scale=s(0.8), scale_by="target_size")]},
            "fade": [
                cue(0.0, "bubble_squeeze", tint="shell", follow="projectile", scale=s(1.0)),
                shared_sound(ctx, "squeeze", volume=0.45, follow="projectile"),
                cue(0.08, "fade_pop", tint="shell", follow="projectile", scale=s(1.2)),
                cue(0.1, "residue_foam", tint="shell", scale=s(0.7), quality="medium"),
                sound_cue(ctx, "residue", 0.1, volume=0.3),
            ],
        },
    )


def look_arrow(ctx: Ctx) -> Look:
    """A foam arrow: the model does the talking. A faint glow at its tip, a thin line and a narrow sheath with the
    fletching's spiral; the string snaps a ring of air; on the hit it thunks in with splinters and a puff."""
    s = ctx.scale
    burst_name, burst_tint = styled(ctx, "burst")
    return Look(
        model={"scale": 1.0, "wobble": 0.0, "spin": 360},
        shells=[shell_spec(0.09, "emissive", colour="glow", alpha=0.35, pulse=0.06, hertz=4)],
        length=0.5,
        layers=[layer("core", width=taper(0.03), colour="core", fade=0.25, material="emissive"),
                layer("sheath", width=taper(0.07, 0.01), colour="shell", alpha=0.35, fade=0.3,
                      material="translucent"),
                layer("bands", width=0.012, colour="accent", alpha=0.7, fade=0.25, count=2, radius=0.04,
                      twist=260, quality="medium")],
        prepare="prepare_glint", charge="charge_vortex",
        release=[cue(0.02, "release_string", tint="shell", follow="muzzle", scale=s(1.0))],
        phases={"impact": {
            "entity": [cue(0.0, "impact_contact", tint="core", scale=s(0.9), scale_by="target_size"),
                       sound_cue(ctx, "impact", 0.0, volume=0.9),
                       cue(0.01, "impact_thunk", tint="shell", scale=s(1.0), scale_by="target_size"),
                       cue(0.03, burst_name, tint=burst_tint, scale=s(0.8), scale_by="target_size"),
                       cue(0.1, "impact_glow", tint="glow", scale=s(0.6), quality="high", linger=True)],
            "block": [cue(0.0, "impact_thunk", tint="shell", scale=s(1.0)),
                      sound_cue(ctx, "impact", 0.0, volume=0.85, pitch=0.95),
                      cue(0.01, "impact_debris", tint="shell", scale=s(0.8)),
                      cue(0.03, burst_name, tint=burst_tint, scale=s(0.7))]}},
    )


def look_bolt(ctx: Ctx) -> Look:
    """A crossbow bolt: heavier and spinning, a thicker line with one tight band; the latch sparks and the rail
    puffs on release; it strikes hard with fragments and a ring."""
    s = ctx.scale
    burst_name, burst_tint = styled(ctx, "burst")
    return Look(
        model={"scale": 1.0, "wobble": 0.0, "spin": 720},
        shells=[shell_spec(0.1, "emissive", colour="glow", alpha=0.3, spin=720)],
        length=0.45,
        layers=[layer("core", width=taper(0.045), colour="core", fade=0.2, material="emissive"),
                layer("sheath", width=taper(0.1, 0.01), colour="shell", alpha=0.3, fade=0.25,
                      material="translucent"),
                layer("bands", width=0.015, colour="accent", alpha=0.8, fade=0.2, count=1, radius=0.05,
                      twist=1080, quality="medium")],
        prepare="prepare_mech", charge="charge_vortex",
        release=[cue(0.02, "release_mech", tint="shell", follow="muzzle", scale=s(1.0)),
                 cue(0.04, "release_smoke", tint="shell", follow="muzzle", scale=s(0.7), quality="medium")],
        phases={"impact": {"entity": [
            cue(0.0, "impact_heavy", tint="core", scale=s(1.0), scale_by="target_size", strength=0.6),
            sound_cue(ctx, "impact", 0.0, volume=1.0),
            cue(0.03, burst_name, tint=burst_tint, scale=s(0.9), scale_by="target_size"),
            cue(0.04, "impact_ring", tint="glow", scale=s(0.8), quality="medium")]}},
    )


def look_pearl(ctx: Ctx) -> Look:
    """A dense pearl round: a nacre shell turning over a small hot core, a long thin line, a pearly sheath and
    afterimages; glints in flight; it breaks in rings and nacre shards."""
    s = ctx.scale
    burst_name, burst_tint = styled(ctx, "burst")
    return Look(
        model={"scale": 1.0, "wobble": 0.0, "spin": 540},
        shells=[shell_spec(0.12, "iridescent", alpha=0.4, spin=300),
                shell_spec(0.06, "emissive", colour="core", alpha=0.7)],
        length=0.9,
        layers=[layer("core", width=taper(0.03, 0.005), colour="core", fade=0.6, material="emissive"),
                layer("sheath", width=taper(0.1, 0.01), colour="shell", alpha=0.3, fade=0.45, material="iridescent"),
                layer("afterimage", colour="shell", alpha=0.4, fade=0.2, every=0.04, quality="medium")],
        prepare="prepare_mech", charge="charge_twinkle",
        release=[cue(0.02, "release_lance", tint="core", follow="muzzle", scale=s(1.0)),
                 cue(0.04, "release_smoke", tint="shell", follow="muzzle", scale=s(0.8), quality="medium")],
        phases={
            "flight_extra": [cue(0.1, "flight_glint", tint="core", follow="projectile", scale=s(1.0),
                                 repeat=(0.35, 6), quality="medium")],
            "impact": {"entity": [
                cue(0.0, "impact_nacre", tint="shell", scale=s(1.0), scale_by="target_size"),
                sound_cue(ctx, "impact", 0.0, volume=1.0),
                cue(0.01, "impact_core", tint="core", scale=s(0.8), scale_by="target_size"),
                cue(0.03, burst_name, tint=burst_tint, scale=s(0.8), scale_by="target_size"),
                cue(0.1, "impact_glow", tint="glow", scale=s(0.8), quality="medium", linger=True)]},
        },
    )


def look_harpoon(ctx: Ctx) -> Look:
    """A harpoon on its line: a bubble tip, a taut cable that stays in the air behind it and a thin glow round
    the cable; it hooks in with sparks and a splash."""
    s = ctx.scale
    burst_name, burst_tint = styled(ctx, "burst")
    return Look(
        model={"scale": 1.0, "wobble": 0.02, "wobble_hertz": 6.0, "spin": 0},
        shells=[shell_spec(0.18, "iridescent", alpha=0.35, wobble=0.06, hertz=3),
                shell_spec(0.07, "emissive", colour="glow", alpha=0.6)],
        length=1.5,
        layers=[layer("core", width=0.025, colour="shell", alpha=0.9, fade=1.2, material="emissive"),
                layer("sheath", width=taper(0.06, 0.02), colour="glow", alpha=0.4, fade=0.25, material="additive"),
                layer("bands", width=0.01, colour="accent", alpha=0.6, fade=0.6, count=2, radius=0.03, twist=120,
                      quality="medium")],
        prepare="prepare_mech", charge="charge_vortex",
        release=[cue(0.02, "release_mech", tint="shell", follow="muzzle", scale=s(1.2))],
        phases={"impact": {"entity": [
            cue(0.0, "impact_hook", tint="shell", scale=s(1.0), scale_by="target_size"),
            sound_cue(ctx, "impact", 0.0, volume=1.0),
            cue(0.01, "impact_contact", tint="core", scale=s(0.8), scale_by="target_size"),
            cue(0.03, burst_name, tint=burst_tint, scale=s(0.8), scale_by="target_size")]}},
    )


def look_dragon_bolt(ctx: Ctx) -> Look:
    """A dragon-shaped bolt of energy: three glowing layers undulating, a flame sheath swelling behind it over a
    widening smoke, two fire tongues twisting, afterimages. It strikes as a fire core with a pillar of flame and
    a shock ring, and burns on in embers; its explosion adds the pillar to the staged blast."""
    s = ctx.scale
    burst_name, burst_tint = styled(ctx, "burst")
    return Look(
        model={"scale": 1.0, "wobble": 0.06, "wobble_hertz": 4.0, "spin": 0},
        shells=[shell_spec(0.3, "emissive", colour="shell", alpha=0.25, wobble=0.1, hertz=5, spin=180),
                shell_spec(0.2, "emissive", colour="accent", alpha=0.35, pulse=0.12, hertz=7),
                shell_spec(0.1, "emissive", colour="core", alpha=0.95, pulse=0.15, hertz=9)],
        length=0.7,
        layers=[layer("core", width=taper(0.06), colour="core", fade=0.2, material="emissive"),
                layer("sheath", width=taper(0.22, 0.0, 0.3), colour="shell", alpha=0.55, fade=0.35,
                      material="additive"),
                layer("bands", width=0.03, colour="accent", alpha=0.85, fade=0.3, count=2, radius=0.12, twist=720),
                layer("sheath", width=taper(0.15, 0.5), colour="deep", alpha=0.3, fade=0.8, material="translucent",
                      quality="medium"),
                layer("afterimage", colour="shell", alpha=0.35, fade=0.2, every=0.05, quality="high")],
        prepare="prepare_heat", charge="charge_heat",
        release=[cue(0.02, "release_fire", follow="muzzle", scale=s(1.0)),
                 cue(0.04, "release_impulse", tint="accent", follow="muzzle", scale=s(1.0), quality="medium")],
        phases={
            "flight_extra": [cue(0.1, "flight_pulse", tint="accent", follow="projectile", scale=s(0.8),
                                 repeat=(0.25, 10), quality="medium")],
            "impact": {"entity": [
                cue(0.0, "impact_fire", scale=s(1.0), scale_by="target_size"),
                sound_cue(ctx, "impact", 0.0, volume=1.0),
                cue(0.02, "impact_core", tint="core", scale=s(0.9), scale_by="target_size"),
                cue(0.04, "impact_ring", tint="accent", scale=s(1.0), scale_by="target_size"),
                cue(0.05, burst_name, tint=burst_tint, scale=s(0.9), scale_by="target_size"),
                cue(0.08, "fire_pillar", scale=s(0.9), quality="medium", linger=True),
                cue(0.3, "residue_embers", scale=s(0.9), quality="medium", linger=True)]},
            "explode": [
                cue(0.0, "blast_contact", tint="core", scale=s(1.0)),
                sound_cue(ctx, "explode", 0.0, volume=1.2),
                cue(0.03, "impact_fire", scale=s(1.4), scale_by="power"),
                cue(0.07, "blast_shell", tint="shell", scale=s(1.0)),
                cue(0.1, "fire_pillar", scale=s(1.2)),
                cue(0.12, "blast_wave", tint="accent", scale=s(1.0), strength=1.0),
                cue(0.15, "blast_fragments", tint="core", scale=s(1.0)),
                cue(0.18, burst_name, tint=burst_tint, scale=s(1.2)),
                cue(0.25, "blast_cloud", tint="deep", scale=s(1.0), quality="medium"),
                cue(0.4, "residue_embers", scale=s(1.3), quality="medium"),
                sound_cue(ctx, "residue", 0.4, volume=0.6),
            ],
        },
    )


def look_star(ctx: Ctx) -> Look:
    """A falling star: a twinkling glow round a counter-spinning core, a sparkling sheath with four star-ray bands,
    glints in flight; it breaks in a starburst and stars rain down."""
    s = ctx.scale
    burst_name, burst_tint = styled(ctx, "burst")
    return Look(
        model={"scale": 1.0, "wobble": 0.05, "wobble_hertz": 6.0, "spin": 720},
        shells=[shell_spec(0.2, "emissive", colour="glow", alpha=0.25, pulse=0.2, hertz=6, spin=720),
                shell_spec(0.09, "emissive", colour="core", alpha=0.95, spin=-720)],
        length=0.7,
        layers=[layer("core", width=taper(0.04), colour="core", fade=0.3, material="emissive"),
                layer("sheath", width=taper(0.12, 0.01), colour="glow", alpha=0.4, fade=0.5, material="additive"),
                layer("bands", width=0.015, colour="accent", alpha=0.8, fade=0.35, count=4, radius=0.07, twist=900)],
        prepare="prepare_glint", charge="charge_twinkle",
        release=[cue(0.02, "release_starburst", tint="core", follow="muzzle", scale=s(1.0))],
        phases={
            "flight_extra": [cue(0.05, "flight_glint", tint="core", follow="projectile", scale=s(1.0),
                                 repeat=(0.2, 10), quality="medium")],
            "impact": {"entity": [
                cue(0.0, "impact_starburst", tint="core", scale=s(1.0), scale_by="target_size"),
                sound_cue(ctx, "impact", 0.0, volume=1.0),
                cue(0.02, "impact_core", tint="glow", scale=s(0.8), scale_by="target_size"),
                cue(0.04, burst_name, tint=burst_tint, scale=s(0.9), scale_by="target_size"),
                cue(0.12, "impact_glow", tint="glow", scale=s(0.8), quality="medium", linger=True)]},
        },
    )


def look_singularity(ctx: Ctx) -> Look:
    """A singularity orb: a dark heart inside a spinning ring shell and an outer film, a dark sheath with rings
    counter-turning, the air bending round it in flight. It collapses on what it hits; its burst draws everything
    in for half a second, then throws it out in one impulse."""
    s = ctx.scale
    burst_name, burst_tint = styled(ctx, "burst")
    return Look(
        model={"scale": 1.0, "wobble": 0.1, "wobble_hertz": 1.5, "spin": -360},
        shells=[shell_spec(0.38, "iridescent", alpha=0.3, wobble=0.06, hertz=1.2, spin=120),
                shell_spec(0.28, "emissive", colour="shell", alpha=0.3, pulse=0.05, hertz=3, spin=720),
                shell_spec(0.16, "translucent", colour="deep", alpha=0.9),
                shell_spec(0.08, "emissive", colour="core", alpha=0.8, pulse=0.2, hertz=2)],
        length=0.8,
        layers=[layer("sheath", width=taper(0.3, 0.05), colour="deep", alpha=0.6, fade=0.6, material="translucent"),
                layer("core", width=taper(0.05), colour="core", fade=0.3, material="emissive"),
                layer("bands", width=0.03, colour="shell", alpha=0.85, fade=0.45, count=3, radius=0.2, twist=600),
                layer("bands", width=0.02, colour="accent", alpha=0.7, fade=0.4, count=2, radius=0.28, twist=-420,
                      quality="medium"),
                layer("afterimage", colour="shell", alpha=0.3, fade=0.25, every=0.06, quality="high")],
        prepare="prepare_lens", charge="charge_lens",
        release=[cue(0.02, "release_lens", tint="shell", follow="muzzle", scale=s(1.0)),
                 cue(0.05, "release_impulse", tint="accent", follow="muzzle", scale=s(1.0))],
        phases={
            "flight_extra": [cue(0.1, "charge_lens", tint="shell", follow="projectile", scale=s(1.0),
                                 repeat=(0.4, 6), quality="high")],
            "impact": {"entity": [
                cue(0.0, "impact_collapse", tint="shell", scale=s(1.0), scale_by="target_size"),
                sound_cue(ctx, "impact", 0.0, volume=1.0),
                cue(0.25, "impact_core", tint="core", scale=s(1.0), scale_by="target_size"),
                cue(0.27, burst_name, tint=burst_tint, scale=s(0.9), scale_by="target_size")]},
            "explode": [
                cue(0.0, "singularity_implode", tint="shell", scale=s(1.0), scale_by="power"),
                sound_cue(ctx, "charge_full", 0.0, volume=0.9, pitch=0.7),
                cue(0.5, "blast_core", tint="core", scale=s(1.0)),
                sound_cue(ctx, "explode", 0.52, volume=1.2),
                cue(0.55, "singularity_impulse", tint="glow", scale=s(1.0), strength=1.0, scale_by="power"),
                cue(0.6, "blast_fragments", tint="accent", scale=s(1.0)),
                cue(0.62, burst_name, tint=burst_tint, scale=s(1.3)),
                cue(0.9, "residue_motes", tint="shell", scale=s(1.2), quality="medium"),
                sound_cue(ctx, "residue", 0.9, volume=0.5),
            ],
        },
    )


@dataclass(frozen=True)
class Archetype:
    """A base profile: its parent base (or None), its look, the style and sound character it plays when no
    weapon says otherwise, its default palette, and its own effects on top: ``hit_fx`` played on every impact and
    explosion, ``trail_fx`` running along its flight."""

    name: str
    parent: str | None
    look: Callable[[Ctx], Look]
    style: str
    sound: str
    palette: dict
    hit_fx: tuple[str, ...] = ()
    trail_fx: tuple[str, ...] = ()


def _gate_layers(core: float, sheath: float, length_glow: str = "glow") -> list:
    """A gate shot's trail: a bright core, a sheath, a band of its accent and afterimages."""
    return [layer("core", width=taper(core, core * 0.2), colour="core", fade=0.35, material="emissive"),
            layer("sheath", width=taper(sheath, sheath * 0.15), colour="shell", alpha=0.45, fade=0.45,
                  material="additive"),
            layer("bands", width=0.02, colour="accent", alpha=0.8, fade=0.35, count=2, radius=r3(sheath * 0.7),
                  twist=720, quality="medium"),
            layer("afterimage", colour=length_glow, alpha=0.35, fade=0.2, every=0.05, quality="high")]


def look_gate_lance(ctx: Ctx) -> Look:
    """Gate of a Thousand Bubbles' lance: a long dense bubble, very fast, piercing, its trail a narrow line of
    blue light; it strikes with a streak of drops and a needle of light."""
    look = look_piercing(ctx)
    return replace(look, model={"scale": 1.0, "wobble": 0.02, "wobble_hertz": 6.0, "spin": 1080}, length=1.2,
                   layers=[layer("core", width=taper(0.03, 0.005), colour="core", fade=0.6, material="emissive"),
                           layer("sheath", width=taper(0.06, 0.01), colour="shell", alpha=0.7, fade=0.5,
                                 material="additive"),
                           layer("afterimage", colour="glow", alpha=0.4, fade=0.12, every=0.03,
                                 quality="medium")])


def look_gate_prism(ctx: Ctx) -> Look:
    """The prismatic orb: a large rainbow sphere at a middling speed; it bursts heavily, ringed in colours."""
    look = look_giant_bubble(ctx)
    return replace(look, model={"scale": 1.1, "wobble": 0.1, "wobble_hertz": 2.0, "spin": 120}, length=0.7,
                   layers=_gate_layers(0.06, 0.3) + [layer("bands", width=0.03, colour=RAINBOW_TINT, alpha=0.85,
                                                           fade=0.5, count=2, radius=0.3, twist=-360)])


def look_gate_abyss(ctx: Ctx) -> Look:
    """The abyssal sphere: a dark blue bubble that bends the light round it; where it hits a small whirlpool
    opens."""
    look = look_singularity(ctx)
    return replace(look, model={"scale": 0.9, "wobble": 0.05, "wobble_hertz": 3.0, "spin": -360}, length=0.8,
                   layers=_gate_layers(0.05, 0.22))


def look_gate_foam(ctx: Ctx) -> Look:
    """The foam bomb: a dense ball of foam, slow and heavy; it breaks into many small bubbles and leaves foam."""
    look = look_foam_glob(ctx)
    return replace(look, model={"scale": 1.0, "wobble": 0.18, "wobble_hertz": 4.0, "spin": 240}, length=0.5,
                   layers=_gate_layers(0.05, 0.26, "shell"))


def look_gate_homing(ctx: Ctx) -> Look:
    """The homing bubble: it steers after its foe, a long rainbow trail showing every turn."""
    look = look_homing(ctx)
    return replace(look, length=1.4, layers=_gate_layers(0.035, 0.12) + [
        layer("bands", width=0.025, colour=RAINBOW_TINT, alpha=0.9, fade=0.9, count=1, radius=0.12, twist=540)])


def look_gate_cluster(ctx: Ctx) -> Look:
    """The cluster bubble: three strands round its core; it splits in flight with a flash."""
    look = look_splitter(ctx)
    return replace(look, model={"scale": 1.0, "wobble": 0.08, "wobble_hertz": 4.0, "spin": 540}, length=0.6)


def look_tide_arrow(ctx: Ctx) -> Look:
    """The Divine Tidebreaker's tide arrow (a draw under 40 %): an elongated arrow of dense water in a sheath of
    small bubbles, flying straight, a thin rainbow line behind it."""
    look = look_piercing(ctx)
    return replace(look, model={"scale": 1.0, "wobble": 0.01, "wobble_hertz": 5.0, "spin": 0}, length=1.0,
                   layers=[layer("core", width=taper(0.025, 0.004), colour="core", fade=0.5, material="emissive"),
                           layer("sheath", width=taper(0.08, 0.01), colour="shell", alpha=0.5, fade=0.45,
                                 material="additive"),
                           layer("bands", width=0.015, colour=RAINBOW_TINT, alpha=0.8, fade=0.6, count=1,
                                 radius=0.05, twist=360, quality="medium")])


def look_prismatic_tide(ctx: Ctx) -> Look:
    """The prismatic tide (40-80 %): a rainbow-shelled arrow of water; it bursts in a small blast with bubbles and
    a film of foam."""
    look = look_piercing(ctx)
    return replace(look, model={"scale": 1.1, "wobble": 0.04, "wobble_hertz": 3.0, "spin": 180}, length=0.9,
                   layers=_gate_layers(0.045, 0.22) + [layer("bands", width=0.025, colour=RAINBOW_TINT, alpha=0.85,
                                                             fade=0.5, count=2, radius=0.2, twist=-540)])


def look_abyssal_pierce(ctx: Ctx) -> Look:
    """The abyssal pierce (80-99 %): a dense dark-blue arrow, faster, piercing; a narrow line of energy behind it,
    a heavy hit."""
    look = look_piercing(ctx)
    return replace(look, model={"scale": 1.05, "wobble": 0.0, "wobble_hertz": 0.0, "spin": 0}, length=1.5,
                   layers=[layer("core", width=taper(0.02, 0.004), colour="glow", fade=0.7, material="emissive"),
                           layer("sheath", width=taper(0.07, 0.01), colour="deep", alpha=0.6, fade=0.5,
                                 material="additive"),
                           layer("afterimage", colour="shell", alpha=0.35, fade=0.15, every=0.03,
                                 quality="medium")])


GATE_SHOTS = ("gate_lance", "gate_prism", "gate_abyss", "gate_foam", "gate_homing", "gate_cluster")
"""The six shots of Gate of a Thousand Bubbles (``ProjectileVisual`` BUBBLE_LANCE .. CLUSTER_BUBBLE)."""


ARCHETYPES: dict[str, Archetype] = {archetype.name: archetype for archetype in (
    Archetype("bubble", None, look_bubble, "bubble", "bubble",
              {"core": "#FFFFFF", "shell": "#7FE7FF", "accent": "#FF7AE0", "glow": "#9AF4FF", "deep": "#24607A"}),
    Archetype("piercing", None, look_piercing, "pearl", "radiant",
              {"core": "#FFFFFF", "shell": "#9FF4FF", "accent": "#C8E8FF", "glow": "#5ADCEB", "deep": "#1F4A86"}),
    Archetype("explosive", None, look_explosive, "foam", "fire",
              {"core": "#FFF4C0", "shell": "#FFA040", "accent": "#FFE8BA", "glow": "#FF8A2A", "deep": "#4A3424"}),
    Archetype("homing", None, look_homing, "bubble", "electric",
              {"core": "#F0FFF8", "shell": "#7FF0C8", "accent": "#FFD45A", "glow": "#5CFFE0", "deep": "#0B4A48"}),
    Archetype("splitter", None, look_splitter, "bubble", "bubble",
              {"core": "#FFFFFF", "shell": "#C8A8FF", "accent": "#FFE8BA", "glow": "#E8DCFF", "deep": "#6A5AB8"}),
    Archetype("living", None, look_living, "living", "living",
              {"core": "#FFECF4", "shell": "#FF8AB8", "accent": "#5ADCEB", "glow": "#FFC4D6", "deep": "#7A1A4A"}),
    Archetype("arrow", None, look_arrow, "bubble", "bubble",
              {"core": "#DDFBFF", "shell": "#9FE8FF", "accent": "#C9A26B", "glow": "#8CEBF5", "deep": "#1F6E86"}),
    Archetype("bolt", None, look_bolt, "foam", "bubble",
              {"core": "#FFFFFF", "shell": "#D8E8F8", "accent": "#5ADCEB", "glow": "#7AE6F2", "deep": "#4A5260"}),
    Archetype("pearl", None, look_pearl, "pearl", "radiant",
              {"core": "#FFFFFF", "shell": "#F4F0FF", "accent": "#C4CEDE", "glow": "#C8E8FF", "deep": "#6A6290"}),
    Archetype("harpoon", None, look_harpoon, "bubble", "bubble",
              {"core": "#E8F8FF", "shell": "#8FD8FF", "accent": "#D0A050", "glow": "#6AC8FF", "deep": "#3E4A5A"}),
    Archetype("dragon_bolt", None, look_dragon_bolt, "draconic", "fire",
              {"core": "#FFEAA8", "shell": "#FF4A2E", "accent": "#FFD45A", "glow": "#FF7A2A", "deep": "#5A0E14"}),
    Archetype("rail", "piercing", look_rail, "electric", "electric",
              {"core": "#FFFFFF", "shell": "#5ADCEB", "accent": "#B0E4FF", "glow": "#4FA8FF", "deep": "#2A3446"}),
    Archetype("star", None, look_star, "celestial", "radiant",
              {"core": "#FFFFFF", "shell": "#FFE38A", "accent": "#FFF4C8", "glow": "#FFD45A", "deep": "#B07A20"}),
    Archetype("singularity", "explosive", look_singularity, "singularity", "space",
              {"core": "#FFFFFF", "shell": "#3A5AE8", "accent": "#FFD45A", "glow": "#A0C4FF", "deep": "#0A0E24"}),
    Archetype("foam_glob", "explosive", look_foam_glob, "foam", "bubble",
              {"core": "#FFF4C0", "shell": "#FFE8BA", "accent": "#FF8A2A", "glow": "#FFA040", "deep": "#3A3634"}),
    Archetype("giant_bubble", "bubble", look_giant_bubble, "bubble", "bubble",
              {"core": "#FFFFFF", "shell": "#7FE7FF", "accent": "#FF7AE0", "glow": "#E0E8FF", "deep": "#24607A"}),
    Archetype("gate_lance", "piercing", look_gate_lance, "bubble", "radiant",
              {"core": "#F2FAFF", "shell": "#4FA8FF", "accent": "#9AF4FF", "glow": "#3D7BFF", "deep": "#10245A"},
              hit_fx=("gate/lance_streak",)),
    Archetype("gate_prism", "giant_bubble", look_gate_prism, "rainbow", "radiant",
              {"core": "#FFFFFF", "shell": "#FFE0F4", "accent": "#FF9FE0", "glow": "#B8FFF8", "deep": "#6A5AB8"},
              hit_fx=("gate/prism_rings",), trail_fx=("trail_rainbow",)),
    Archetype("gate_abyss", "singularity", look_gate_abyss, "abyssal", "space",
              {"core": "#E0C8FF", "shell": "#3A2AB8", "accent": "#B46BFF", "glow": "#46F0E0", "deep": "#0A0624"},
              hit_fx=("gate/abyss_whirl",)),
    Archetype("gate_foam", "foam_glob", look_gate_foam, "foam", "bubble",
              {"core": "#FFFFFF", "shell": "#EAF4FF", "accent": "#9AF4FF", "glow": "#E0F4FF", "deep": "#8CA0C0"},
              hit_fx=("gate/foam_burst",)),
    Archetype("gate_homing", "homing", look_gate_homing, "rainbow", "electric",
              {"core": "#FFFFFF", "shell": "#7FF0C8", "accent": "#FF9FE0", "glow": "#9AF4FF", "deep": "#1F4A86"},
              hit_fx=("gate/homing_pop",), trail_fx=("trail_rainbow",)),
    Archetype("gate_cluster", "splitter", look_gate_cluster, "bubble", "bubble",
              {"core": "#FFFFFF", "shell": "#C8A8FF", "accent": "#FFD45A", "glow": "#E8DCFF", "deep": "#4A3A9E"},
              hit_fx=("gate/cluster_flash",)),
    Archetype("tide_arrow", "piercing", look_tide_arrow, "tidal", "bubble",
              {"core": "#F2FFFE", "shell": "#40E8D8", "accent": "#9AF4FF", "glow": "#5ADCEB", "deep": "#0E3A7A"},
              trail_fx=("trail_rainbow",)),
    Archetype("prismatic_tide", "piercing", look_prismatic_tide, "rainbow", "radiant",
              {"core": "#FFFFFF", "shell": "#9AF4FF", "accent": "#FF9FE0", "glow": "#B49CFF", "deep": "#3A2A9E"},
              trail_fx=("trail_rainbow",)),
    Archetype("abyssal_pierce", "piercing", look_abyssal_pierce, "abyssal", "space",
              {"core": "#C8F4FF", "shell": "#2A6AD0", "accent": "#5ADCEB", "glow": "#9AF4FF", "deep": "#0A1E4A"}),
)}
"""Every base profile, the brief's archetypes A-F first."""


def base_ctx(archetype: Archetype) -> Ctx:
    """The context a base profile is described in: Common, its own style, sound and palette."""
    return Ctx(palette=dict(archetype.palette), style=STYLES[archetype.style], sound=archetype.sound)


# ---------------------------------------------------------------------------------------------------------------
# Rarity and style on top of the archetype
# ---------------------------------------------------------------------------------------------------------------

def rarity_shells(shells: list, ctx: Ctx) -> list:
    """The archetype's shells with its rarity's on top (outermost first, as the renderer draws them)."""
    extra = []
    largest = max((item["radius"] for item in shells), default=0.1)
    if ctx.rank >= 2:
        extra.append(shell_spec(largest * 0.55, "emissive", colour="glow", alpha=0.35, pulse=0.1,
                                hertz=4 + ctx.rank * 0.5))
    if ctx.rank >= 4:
        extra.append(shell_spec(largest * 1.25, "emissive", colour="accent", alpha=0.2, pulse=0.06, hertz=2.5,
                                spin=180))
    if ctx.rank >= 5:
        extra.append(shell_spec(largest * 1.45, "iridescent", alpha=0.18, wobble=0.1, hertz=1.8, spin=-120))
    if ctx.rank >= 6:
        extra.append(shell_spec(largest * 1.7, "iridescent", alpha=0.15, wobble=0.08, hertz=1.2, spin=240))
        extra.append(shell_spec(largest * 0.3, "emissive", colour="core", alpha=0.9, pulse=0.2, hertz=9, spin=900))
    combined = [dict(item) for item in shells] + extra
    combined.sort(key=lambda item: -item["radius"])
    return combined


def rarity_layers(layers: list, ctx: Ctx) -> list:
    """The archetype's trail layers with its rarity's on top: glints from Uncommon, an outer glow from Rare,
    afterimages from Epic, a second gold or accent line from Legendary, a lingering veil from Mythic and
    counter-twisting rainbow and core bands at Supreme."""
    result = [dict(item) for item in layers]
    widest = 0.05
    for item in layers:
        width = item.get("width", 0.05)
        widest = max(widest, width if isinstance(width, (int, float)) else max(point[1] for point in width))
    kinds = {item["kind"] for item in layers}
    if ctx.rank >= 1:
        result.append(layer("bands", width=0.012, colour="glow", alpha=0.75, fade=0.25, count=1,
                            radius=r3(widest * 0.6), twist=720, quality="medium"))
    if ctx.rank >= 2:
        result.append(layer("sheath", width=taper(widest * 1.4), colour="glow", alpha=0.25, fade=0.25,
                            material="additive", quality="medium"))
    if ctx.rank >= 3 and "afterimage" not in kinds and (not ctx.rapid or ctx.rank >= 5):
        result.append(layer("afterimage", colour="shell", alpha=0.4, fade=0.2, every=0.05, quality="high"))
    if ctx.rank >= 4:
        result.append(layer("core", width=taper(0.02), colour="accent", fade=0.45, material="emissive",
                            quality="medium"))
    if ctx.rank >= 5:
        result.append(layer("sheath", width=taper(widest * 0.8, widest * 0.4), colour="shell", alpha=0.2,
                            fade=0.9, material="additive", quality="high"))
    if ctx.rank >= 6:
        result.append(layer("bands", width=0.02, colour=RAINBOW_TINT, alpha=0.9, fade=0.5, count=3,
                            radius=r3(widest * 0.9), twist=-900, quality="high"))
        result.append(layer("bands", width=0.015, colour="core", alpha=0.9, fade=0.4, count=2,
                            radius=r3(widest * 1.2), twist=1260, quality="high"))
    return result


def rarity_cues(phases: dict, ctx: Ctx) -> None:
    """Add the rarity's cues to the phases: an impulse from Rare, flight pulses and residue from Epic, a ring of
    runes, an after-glow and a kick for the shooter from Legendary, more of it from Mythic, the rainbow at
    Supreme. Rifles (fired in streams) keep their releases lean."""
    s = ctx.scale
    lean = ctx.rapid and not ctx.charged
    release, flight = phases["release"], phases["flight"]
    entity, block = phases["impact"]["entity"], phases["impact"]["block"]
    if ctx.rank >= 2 and not lean:
        release.append(cue(0.04, "release_impulse", tint="glow", follow="muzzle", scale=s(0.9), scale_by="power",
                           quality="medium"))
    if ctx.rank >= 2 and not any(item.get("fx") == fx("impact_ring") for item in entity):
        entity.append(cue(0.05, "impact_ring", tint="glow", scale=s(0.8), scale_by="target_size",
                          quality="medium"))
    if ctx.rank >= 3:
        if not lean:
            flight.append(cue(0.1, "flight_pulse", tint="accent", follow="projectile", scale=s(0.8),
                              repeat=(0.35, 8), quality="high"))
        phases["charge"].append(cue(max(MIN_CHARGE_SECONDS, ctx.charge_s) * 0.5, "charge_distort",
                                    follow="muzzle", scale=s(1.0), quality="high"))
    if ctx.rank >= 4:
        phases["charge_full"].append(cue(0.02, "charge_full_rings", tint="accent", follow="muzzle", scale=s(1.0),
                                         quality="medium"))
        entity.append(cue(0.12, "impact_glow", tint="accent", scale=s(0.8), quality="medium", linger=True))
        if not lean:
            release.append(cue(0.02, "release_pulse", tint="glow", follow="muzzle", scale=s(1.0),
                               strength=0.6 if ctx.rank < 5 else 1.0, scale_by="power", quality="medium"))
    if ctx.rank >= 5:
        entity.append(cue(0.2, "residue_motes", tint="glow", scale=s(0.8), quality="high", linger=True))
        block.append(cue(0.2, "residue_motes", tint="glow", scale=s(0.8), quality="high"))
    if ctx.rank >= 6:
        release.append(cue(0.03, "release_rainbow", follow="muzzle", scale=s(1.0), scale_by="power"))
        entity.append(cue(0.06, "impact_rainbow", scale=s(0.9), scale_by="target_size"))
        block.append(cue(0.06, "impact_rainbow", scale=s(0.9)))
        phases["explode"].append(cue(0.2, "impact_rainbow", scale=s(1.8), scale_by="power"))


def style_cues(phases: dict, ctx: Ctx) -> None:
    """Add the element's own release accent (from Uncommon; a rifle's only from Epic, it fires too often)."""
    burst_name, burst_tint = styled(ctx, "burst")
    if ctx.rank >= (3 if ctx.rapid else 1):
        phases["release"].append(cue(0.03, burst_name, tint=burst_tint, follow="muzzle", scale=ctx.scale(0.45)))


def boss_cues(entity: list[Cue]) -> list[Cue]:
    """A boss is struck as any creature, scaled by its size (within ``IMPACT_MAX_SCALE``) and without the cues that
    linger on the spot, so the hit never hides the boss for longer than a normal one."""
    result = []
    for item in entity:
        if item.get(LINGER):
            continue
        copied = dict(item)
        if "fx" in copied:
            copied["scale_by"] = "target_size"
        if "sound" in copied:
            copied["pitch"] = r3(max(0.5, copied.get("pitch", 1.0) * 0.85))
            copied["volume"] = r3(min(4.0, copied.get("volume", 1.0) * 1.15))
        result.append(copied)
    return result


def strip(value):
    """A copy without the generator's own markers."""
    if isinstance(value, dict):
        return {key: strip(item) for key, item in value.items() if key != LINGER}
    if isinstance(value, list):
        return [strip(item) for item in value]
    return value


def build_profile(archetype: Archetype, ctx: Ctx) -> Json:
    """A whole profile (as the game reads it once merged): the archetype's language, then the rarity's shells,
    layers and cues, then the element's accents."""
    look = archetype.look(ctx)
    phases = generic_phases(ctx, look)
    extra_flight = look.phases.get("flight_extra", [])
    for key, value in look.phases.items():
        if key == "flight_extra":
            continue
        if key == "impact":
            phases["impact"].update(copy.deepcopy(value))
        else:
            phases[key] = copy.deepcopy(value)
    phases["flight"] = phases["flight"] + copy.deepcopy(extra_flight)
    rarity_cues(phases, ctx)
    style_cues(phases, ctx)
    for name in archetype.hit_fx:
        for target in ("entity", "block", "liquid"):
            phases["impact"][target].append(cue(0.02, name, scale=ctx.scale(1.0)))
        phases["explode"].append(cue(0.05, name, scale=ctx.scale(1.3)))
    phases["impact"]["boss"] = boss_cues(phases["impact"]["entity"])
    trail_name, trail_tint = styled(ctx, "trail")
    emitters = [cue(0.0, trail_name, tint="glow" if trail_tint else None)]
    if ctx.rank >= 4:
        emitters.append(cue(0.0, "trail_glints", tint="core", quality="medium"))
    if ctx.rank >= 6:
        emitters.append(cue(0.0, "trail_rainbow", quality="medium"))
    for name in archetype.trail_fx:
        if not any(item.get("fx") == fx(name) for item in emitters):
            emitters.append(cue(0.0, name))
    length = look.length * (1.0 + TRAIL_PER_RANK * ctx.rank) * (0.6 if ctx.rapid and not ctx.charged else 1.0)
    model = dict(look.model)
    model["scale"] = r3(model.get("scale", 1.0) * (1.0 + MODEL_SCALE_PER_RANK * ctx.rank)
                        * (CHARGED_SCALE if ctx.charged else 1.0))
    if ctx.rank >= 3 and model.get("spin", 0):
        model["spin"] = r3(model["spin"] * (1.0 + 0.1 * (ctx.rank - 2)))
    ordered_phases = {name: phases[name] for name in PHASES}
    ordered_phases["impact"] = {target: phases["impact"][target] for target in IMPACT_TARGETS}
    return strip({
        "archetype": archetype.name,
        "palette": dict(ctx.palette),
        "model": model,
        "shells": rarity_shells(look.shells, ctx),
        "trail": {"length": r3(min(MAX_TRAIL_SECONDS, length)), "layers": rarity_layers(look.layers, ctx),
                  "emitters": emitters},
        "phases": ordered_phases,
    })


def diff(full: Json, base: Json) -> Json:
    """What a profile must say over its base so that merging gives ``full`` (objects compared key by key, lists
    whole)."""
    result: Json = {}
    for key, value in full.items():
        theirs = base.get(key)
        if isinstance(value, dict) and isinstance(theirs, dict):
            nested = diff(value, theirs)
            if nested:
                result[key] = nested
        elif value != theirs:
            result[key] = copy.deepcopy(value)
    for key in base:
        if key not in full:
            raise VfxError(f"a profile cannot drop the base's {key!r} (merging only adds and replaces)")
    return result


def weapon_ctx(info: WeaponInfo, archetype: Archetype, *, charged: bool) -> Ctx:
    """A weapon's context: its palette, style, pitch, rarity, charge time and size."""
    style = STYLES[STYLE_OF_SIGNATURE[info.signature]]
    jitter = 1.0 + ((zlib.crc32(info.id.encode("utf-8")) % 81) - 40) / 1000.0
    pitch = CATEGORY_PITCH[info.category] * (1.0 - PITCH_PER_RANK * info.rank) * jitter
    return Ctx(palette=weapon_palette(info), style=style, sound=style.sound, pitch=r3(max(0.55, min(1.9, pitch))),
               rank=info.rank, rapid=info.category == "rifle", split=info.split,
               charge_s=info.charge_ticks / TICKS_PER_SECOND if info.charges else 1.0,
               size=CATEGORY_SIZE[info.category], charged=charged)


def catalogue_profiles(infos: list[WeaponInfo]) -> dict[str, Json]:
    """Every profile as written to disk (bases, weapons, full charges, special attacks and Gate of Bubbles'
    volley looks), by id under ``vfx/projectile``.

    Raises:
        VfxError: if a written profile would not merge into what was described.
    """
    full_bases: dict[str, Json] = {}
    files: dict[str, Json] = {}
    for archetype in ARCHETYPES.values():
        full = build_profile(archetype, base_ctx(archetype))
        full_bases[archetype.name] = full
        if archetype.parent is None:
            files[f"base/{archetype.name}"] = full
        else:
            files[f"base/{archetype.name}"] = {"extends": f"base/{archetype.parent}",
                                               **diff(full, full_bases[archetype.parent])}
    for info in infos:
        archetype = ARCHETYPES[ARCHETYPE_OF_WEAPON[info.id]]
        files[info.id] = _weapon_file(archetype, weapon_ctx(info, archetype, charged=False), full_bases)
        if info.charged_visual != info.visual:
            charged = ARCHETYPES[VISUAL_ARCHETYPE[info.charged_visual]]
            files[f"{info.id}_charged"] = _weapon_file(charged, weapon_ctx(info, charged, charged=True), full_bases)
    for attack, build in SPECIAL_PROFILES.items():
        files[f"special/{attack}"] = build()
    for form in GATE_FORMS:
        files[f"{GATE_WEAPON}/{form}"] = gate_form_profile(form, full_bases)
    for info in infos:
        if info.id == TIDE_WEAPON:
            files.update(tide_profiles(info, full_bases))
    for profile_id in files:
        resolved = resolve(profile_id, files)
        expected = full_bases.get(profile_id[len("base/"):]) if profile_id.startswith("base/") else None
        if expected is not None and resolved != expected:
            raise VfxError(f"{profile_id} does not merge into its description")
    return files


def _weapon_file(archetype: Archetype, ctx: Ctx, full_bases: dict[str, Json]) -> Json:
    full = build_profile(archetype, ctx)
    written = {"extends": f"base/{archetype.name}", **diff(full, full_bases[archetype.name])}
    written["palette"] = dict(ctx.palette)
    merged = merge(full_bases[archetype.name], {key: value for key, value in written.items() if key != "extends"})
    if merged != full:
        raise VfxError(f"a {archetype.name} weapon profile does not merge into its description")
    return written


# ===============================================================================================================
# Special attacks (docs/ranger/VFX.md section 6): what each stage the server sends plays (``stages``), the trails of
# their virtual projectiles, and the four looks of Gate of Bubbles' real projectiles. RangerSpecialVfx draws the
# frames (rings, portals, pillars, the crown, waves) in code; the particles and sounds of each stage are these.
# ===============================================================================================================

SPECIAL_STAGES = ["begin", "launch", "impact", "pillar", "wave", "pull", "collapse", "merge", "portal_open", "emerge",
                  "breath", "burst", "end"]
"""``SpecialStage`` in lower case: the stage names a special profile may dress."""
SPECIAL_ATTACKS = ("phoenix_fuga", "infinity_bubble", "purple_collapse", "gate_of_bubbles", "bubble_armageddon",
                   "leviathan_tide")
"""``SpecialKind.id()`` of every attack: its profile is ``vfx/projectile/special/<id>.json``."""
SPECIAL_SOUND = f"{SOUND_PREFIX}.special"

GOLD = "#FFC84A"
TEAL = "#3DE0D0"
BLUE = "#3D7BFF"
RED = "#FF3D6E"
VIOLET = "#B04DFF"
GATE_GOLD = [[0, "#FFFFFF"], [0.3, GOLD], [1, "#A87420"]]
GATE_TEAL = [[0, "#FFFFFF"], [0.3, TEAL], [1, "#1E7A8C"]]

PARK = 0.35
"""Share of its life a parked mote spends flying out to its place before it stops (``ahead``)."""


def ahead(texture: str, count: int, distance: float, life: float, size, colour, *, spread: float = 8.0,
          orbit: tuple[float, float] | None = None, spin: tuple[float, float] | None = None, alpha: float = 1.0,
          glow_power: float = 2.0, material: str | None = None, kind: str = "sprite", rate: float = 0.0,
          duration: float = 0.0, delay: float = 0.0) -> Emitter:
    """Motes parked ``distance`` blocks ahead along the aim: they fly out unseen from the effect's position (a
    shooter's eyes) in the first ``PARK`` of their life, stop, and only then show, optionally circling the spot.
    This is how a forming special gathers in front of the shooter without covering their view."""
    speed = distance / (life * PARK)
    return sprite(texture, life, size, colour, count=count, rate=rate, duration=duration, delay=delay,
                  speed=(speed * 0.97, speed * 1.03), direction="aim", spread=spread,
                  speed_over_life=[[0, 1], [PARK, 1], [PARK + 0.02, 0], [1, 0]],
                  alpha=[[0, 0], [PARK * 0.9, 0], [PARK + 0.05, alpha], [0.8, alpha * 0.8], [1, 0]],
                  orbit=orbit, spin=spin, glow_power=glow_power, material=material, kind=kind)


def _fx_fuga() -> dict[str, Effect]:
    return {
        "fuga_gather": {"emitters": [
            ahead(tex("ember"), 8, 1.2, 0.5, [[0, 0.06], [0.45, 0.17], [1, 0.03]], FIRE, spread=4,
                  orbit=(0.3, 540), spin=(-90, 90)),
            ahead("spark", 10, 1.2, 0.45, [[0, 0.04], [0.5, 0.08], [1, 0]], "#FFE2A0", spread=18),
            ahead("soft", 1, 1.2, 0.5, [[0, 0.2], [0.45, 0.5], [1, 0.6]], "#FF9A2A", spread=0, alpha=0.5,
                  glow_power=2.4),
        ]},
        "fuga_rings": {"emitters": [
            ahead(tex("runering"), 1, 1.2, 0.45, [[0, 0.5], [0.45, 0.8], [1, 0.95]], GOLD, spread=0, alpha=0.8,
                  spin=(360, 360)),
            ahead("ring", 1, 1.2, 0.45, [[0, 1.1], [0.45, 0.9], [1, 0.4]], "#FF6A2A", spread=0, alpha=0.7),
            ahead(tex("ember"), 6, 1.2, 0.45, [[0, 0.05], [0.5, 0.12], [1, 0]], FIRE, spread=2, orbit=(0.55, -420)),
        ]},
        "fuga_launch": {"emitters": [
            sprite(tex("ember"), (0.3, 0.6), [[0, 0.24], [1, 0.04]], FIRE, count=30, speed=(6.0, 14.0),
                   direction="aim", spread=20, drag=2.5, gravity=-1.0, spin=(-120, 120)),
            sprite(tex("shock"), 0.3, [[0, 0.3], [1, 2.4]], "#FFC23D", alpha=[[0, 0.9], [1, 0]], glow_power=2.2),
            sprite(tex("flare"), 0.16, [[0, 0.6], [0.3, 2.2], [1, 1.4]], "#FFF4C8", alpha=[[0, 1], [1, 0]],
                   glow_power=3.0),
            puff(5, SMOKE[0][1], size=0.5, life=(0.6, 1.1), speed=(1.0, 3.0), spread=35, alpha=0.4),
        ], "flash": flash([[0, "#FFFFF0C0"], [0.4, "#C0FF8A2A"], [1, "#00FF3B1F"]], [[0, 1.0], [1, 3.0]],
                          duration=0.2, glow_power=3.0),
            "distortions": [distortion("sphere", [[0, 0.4], [1, 1.6]], [[0, 0.12], [1, 0]], 0.4, noise=0.7)]},
        "fuga_core": {"emitters": [
            sprite("soft", 0.45, [[0, 0.6], [0.25, 3.0], [1, 1.6]], "#FFB060", alpha=[[0, 1], [0.6, 0.7], [1, 0]],
                   glow_power=3.2),
            sprite(tex("ember"), (0.6, 1.1), [[0, 0.3], [1, 0.05]], FIRE, count=40, speed=(4.0, 10.0),
                   direction="random", drag=2.0, gravity=-1.5, spin=(-90, 90)),
            puff(8, SMOKE[0][1], size=1.0, life=(1.0, 1.6), speed=(1.0, 3.0), direction="random", spread=0,
                 alpha=0.45),
        ], "flash": flash([[0, "#FFFFF4C8"], [0.3, "#E0FFC23D"], [1, "#00FF3B1F"]], [[0, 1.5], [1, 4.5]],
                          duration=0.3, glow_power=3.2),
            "distortions": [distortion("sphere", [[0, 1.0], [1, 3.2]], [[0, 0.22], [1, 0]], 0.5, noise=0.7)],
            "shake": {"strength": 0.35, "radius": 16, "duration": 0.45}},
        "fuga_pillar_rise": {"emitters": [
            sprite(tex("ember"), (0.4, 0.6), [[0, 0.3], [1, 0.05]], FIRE, rate=90, duration=0.35,
                   speed=(10.0, 16.0), direction=[0, 1, 0], spread=6, drag=0.8, shape=disc(1.2)),
            sprite("spark", (0.3, 0.5), [[0, 0.08], [1, 0]], "#FFE2A0", rate=60, duration=0.35, speed=(3.0, 7.0),
                   direction="random", shape=disc(1.6), glow_power=2.2),
            sprite("soft", 0.5, [[0, 0.8], [1, 2.2]], "#FF8A1E", alpha=[[0, 0.6], [1, 0]], glow_power=2.4),
        ]},
        "fuga_wave": {"emitters": [
            sprite(tex("ember"), (0.6, 0.8), [[0, 0.35], [1, 0.08]], FIRE, count=60, speed=(14.0, 18.0),
                   direction="outward", drag=1.6, shape=disc(0.6), spin=(-90, 90)),
            sprite(tex("smoke"), (0.9, 1.3), [[0, 0.4], [1, 1.2]], SMOKE, count=16, speed=(8.0, 12.0),
                   direction="outward", drag=2.0, shape=disc(0.5), material="translucent",
                   alpha=[[0, 0.5], [1, 0]]),
        ], "distortions": [distortion("ring_wave", [[0, 0.5], [1, 8.0]], [[0, 0.3], [0.5, 0.15], [1, 0]], 0.7,
                                      width=1.2)],
            "shake": {"strength": 0.4, "radius": 18, "duration": 0.5}},
        "fuga_burning_bubbles": {"emitters": [
            bubbles(14, (0.5, 2.0), size=0.14, life=(2.0, 3.0), direction="random", spread=0, gravity=-0.3,
                    colour=[[0, "#FFE2A0"], [0.5, "#FF8A2A"], [1, "#8A2414"]], film=560),
            sprite(tex("ember"), (0.6, 1.0), [[0, 0.14], [1, 0.03]], FIRE, rate=16, duration=2.5,
                   speed=(0.3, 0.9), direction=[0, 1, 0], spread=40, gravity=-1.0, shape=sphere(3.0)),
            sprite(tex("smoke"), (1.2, 1.8), [[0, 0.4], [1, 1.0]], SMOKE, rate=5, duration=2.5, speed=(0.2, 0.5),
                   direction=[0, 1, 0], spread=30, material="translucent", alpha=[[0, 0.4], [1, 0]],
                   shape=sphere(3.0)),
        ]},
    }


def _fx_infinity_and_purple() -> dict[str, Effect]:
    return {
        "infinity_form": {"emitters": [
            ahead("soft", 1, 1.4, 0.5, [[0, 0.2], [0.45, 0.45], [1, 0.5]], NEAR_WHITE, spread=0, alpha=0.6),
            ahead("ring", 1, 1.4, 0.5, [[0, 1.1], [0.45, 0.9], [1, 0.3]], NEAR_WHITE, spread=0, alpha=0.8),
            ahead("spark", 14, 1.4, 0.5, [[0, 0.03], [0.5, 0.07], [1, 0]], WHITE_HOT, spread=26,
                  orbit=(0.45, -600)),
            ahead(tex("shard"), 6, 1.4, 0.5, [[0, 0.06], [0.5, 0.16], [1, 0]], NEAR_WHITE, spread=30,
                  spin=(-360, 360)),
        ]},
        "infinity_launch": {"emitters": [
            sprite("ring", 0.3, [[0, 0.2], [1, 1.6 + 0.3 * index]], NEAR_WHITE, alpha=[[0, 0.9], [1, 0]],
                   delay=0.05 * index, glow_power=1.8) for index in range(3)
        ] + [
            sprite(tex("swirl"), 0.35, [[0, 0.3], [1, 1.5]], NEAR_WHITE, alpha=[[0, 0.8], [1, 0]], spin=(720, 720)),
            sparks(20, (4.0, 9.0), WHITE_HOT, size=0.07, direction="random", spread=0, life=(0.15, 0.35)),
        ], "distortions": [distortion("sphere", [[0, 0.2], [1, 1.4]], [[0, 0.25], [1, 0]], 0.35, noise=0.2)],
            "flash": white_flash(0.6, 1.6, 0.14, glow_power=2.6)},
        "infinity_pull": {"emitters": [
            inward("spark", 0, 4.5, 0.5, 0.09, WHITE_HOT, rate=60, duration=0.5),
            inward("soft", 0, 3.5, 0.5, 0.14, NEAR_WHITE, rate=10, duration=0.5, glow_power=1.4),
            sprite(tex("swirl"), 0.5, [[0, 4.5], [1, 0.6]], NEAR_WHITE, alpha=[[0, 0], [0.4, 0.4], [1, 0]],
                   spin=(-360, -360), glow_power=1.4),
        ], "distortions": [distortion("sphere", [[0, 3.5], [1, 2.5]], 0.18, 0.5, noise=0.3)]},
        "purple_core": {"emitters": [
            ahead(tex("swirl"), 1, 1.6, 0.4, [[0, 0.3], [0.4, 0.5], [1, 0.4]], NEAR_WHITE, spread=0, alpha=0.8,
                  spin=(-540, -540)),
            ahead("spark", 12, 1.6, 0.4, [[0, 0.03], [0.5, 0.08], [1, 0]], WHITE_HOT, spread=0,
                  orbit=(0.5, 420)),
            ahead(tex("bolt"), 3, 1.6, 0.3, [[0, 0.1], [0.5, 0.2], [1, 0]], NEAR_WHITE, spread=12,
                  spin=(-720, 720)),
        ]},
        "purple_merge": {"emitters": [
            sprite(tex("flare"), 0.25, [[0, 0.6], [0.3, 3.2], [1, 2.0]], WHITE_HOT, alpha=[[0, 1], [1, 0]],
                   glow_power=3.4),
            sprite("soft", 0.3, [[0, 2.4], [1, 0.4]], NEAR_WHITE, kind="shell", alpha=[[0, 0.6], [1, 0]]),
            sprite("ring", 0.4, [[0, 0.3], [1, 2.6]], RAINBOW, alpha=[[0, 0.9], [1, 0]], glow_power=2.2),
            sparks(40, (6.0, 14.0), WHITE_HOT, size=0.08, direction="random", spread=0, life=(0.2, 0.4)),
        ], "flash": white_flash(1.0, 4.0, 0.3, glow_power=3.4),
            "distortions": [distortion("ring_wave", [[0, 0.3], [1, 3.0]], [[0, 0.3], [1, 0]], 0.35, width=0.8)],
            "fov": {"amount": -6, "radius": 8, "duration": 0.5},
            "pulse": {"aberration": 0.45, "vignette": 0.2, "radius": 8, "duration": 0.5}},
        "purple_launch": {"emitters": [
            sparks(20, (20.0, 30.0), WHITE_HOT, size=0.08, spread=4, life=(0.08, 0.18), drag=3.0),
        ] + [
            sprite("ring", 0.22, [[0, 0.2], [1, 1.0 + 0.25 * index]], VIOLET, alpha=[[0, 0.9], [1, 0]],
                   delay=0.03 * index, glow_power=2.0) for index in range(3)
        ], "distortions": [distortion("sphere", [[0, 0.3], [1, 1.2]], [[0, 0.3], [1, 0]], 0.3, noise=0.3)],
            "flash": flash([[0, "#FFFFFFFF"], [0.4, "#D0B04DFF"], [1, "#003D7BFF"]], [[0, 0.8], [1, 2.4]],
                           duration=0.2, glow_power=3.0),
            "shake": {"strength": 0.3, "radius": 6, "duration": 0.35}},
        "purple_wave": {"emitters": [
            sprite(tex("shock"), 0.6, [[0, 0.4], [1, 7.0]], VIOLET, alpha=[[0, 1], [1, 0]], glow_power=2.2),
            sprite("ring", 0.6, [[0, 0.3], [1, 6.0]], RAINBOW, alpha=[[0, 0.9], [1, 0]], delay=0.06,
                   glow_power=2.0),
            sprite("spark", (0.4, 0.7), [[0, 0.12], [1, 0]], [[0, BLUE], [0.5, VIOLET], [1, RED]], count=50,
                   speed=(12.0, 16.0), direction="outward", drag=2.0, shape=disc(0.5), glow_power=2.4),
        ], "distortions": [distortion("ring_wave", [[0, 0.4], [1, 7.0]], [[0, 0.35], [1, 0]], 0.6, width=1.2)],
            "shake": {"strength": 0.4, "radius": 14, "duration": 0.45}},
    }


def _fx_gate_and_armageddon() -> dict[str, Effect]:
    return {
        "gate_begin": {"emitters": [
            sprite(tex("glyph"), (0.6, 0.9), [[0, 0.1], [0.5, 0.22], [1, 0]], GATE_GOLD, count=16,
                   speed=(0.2, 0.5), direction="outward", shape=sphere(2.0, True), spin=(-90, 90),
                   alpha=[[0, 0], [0.3, 1], [1, 0]]),
            sprite("spark", (0.5, 0.8), [[0, 0.06], [1, 0]], GATE_TEAL, count=24, speed=(0.3, 0.8),
                   direction="outward", shape=sphere(2.2, True), alpha=[[0, 0], [0.3, 1], [1, 0]]),
        ]},
        "gate_portal": {"emitters": [
            sprite(tex("runering"), 0.5, [[0, 0.2], [0.4, 1.5], [1, 1.6]], GOLD, alpha=[[0, 1], [0.7, 0.7], [1, 0]],
                   spin=(180, 180), glow_power=2.2),
            sprite("ring", 0.45, [[0, 0.2], [1, 1.1]], TEAL, alpha=[[0, 0.9], [1, 0]], glow_power=2.0),
            sprite(tex("glyph"), 0.5, [[0, 0.08], [0.4, 0.16], [1, 0]], GATE_GOLD, count=8, orbit=(0.65, 300)),
            sprite("spark", (0.2, 0.4), [[0, 0.07], [1, 0]], GATE_TEAL, count=10, speed=(3.0, 6.0),
                   direction="aim", spread=25, drag=3.0),
        ], "flash": flash([[0, "#C0FFFFFF"], [0.4, "#803DE0D0"], [1, "#00FFC84A"]], [[0, 0.4], [1, 1.4]],
                          duration=0.18, glow_power=2.4)},
        "gate_launch": {"emitters": [
            sprite(tex("flare"), 0.12, [[0, 0.3], [1, 0.9]], GOLD, alpha=[[0, 1], [1, 0]], glow_power=2.6),
            sprite("ring", 0.2, [[0, 0.2], [1, 0.8]], TEAL, alpha=[[0, 0.9], [1, 0]]),
            sparks(8, (5.0, 9.0), GATE_GOLD, size=0.06, spread=15, life=(0.1, 0.2)),
        ]},
        "armageddon_gather": {"emitters": [
            sprite("spark", (0.8, 1.2), [[0, 0.05], [0.5, 0.1], [1, 0]], RAINBOW, rate=40, duration=0.25,
                   speed=(1.5, 3.0), direction=[0, 1, 0], spread=15, drag=0.5, shape=sphere(3.0, True),
                   alpha=[[0, 0], [0.2, 1], [1, 0]], glow_power=2.2),
            bubbles(4, (0.8, 1.6), size=0.08, life=(1.0, 1.4), direction=[0, 1, 0], spread=20, gravity=-0.6,
                    shape=sphere(3.0, True), film=540, pop=False),
            sprite(tex("star"), (0.5, 0.8), [[0, 0], [0.4, 0.16], [1, 0]], WHITE_HOT, count=3, speed=(1.0, 2.0),
                   direction=[0, 1, 0], spread=20, shape=sphere(2.6, True), glow_power=2.4),
        ]},
        "armageddon_launch": {"emitters": [
            sprite(tex("flare"), 0.1, [[0, 0.2], [1, 0.6]], RAINBOW, alpha=[[0, 1], [1, 0]], glow_power=2.4),
            sprite("ring", 0.18, [[0, 0.1], [1, 0.6]], RAINBOW, alpha=[[0, 0.9], [1, 0]]),
            sparks(6, (4.0, 8.0), WHITE_HOT, size=0.05, spread=20, life=(0.1, 0.2)),
        ]},
        "armageddon_impact": {"emitters": [
            sprite("ring", 0.3, [[0, 0.2], [1, 1.6]], RAINBOW, alpha=[[0, 0.9], [1, 0]], glow_power=2.0),
            sprite("spark", (0.25, 0.5), [[0, 0.1], [1, 0]], RAINBOW, count=16, speed=(3.0, 7.0),
                   direction="random", drag=2.5, glow_power=2.4),
            shell(1.2, NEAR_WHITE, life=0.22, alpha=0.45, film=540, start=0.2),
        ], "flash": white_flash(0.4, 1.0, 0.1)},
        "armageddon_wave": {"emitters": [
            sprite(tex("shock"), 0.8, [[0, 0.5], [1, 11.0]], RAINBOW, alpha=[[0, 1], [1, 0]], glow_power=2.4),
        ] + [
            sprite("ring", 0.75, [[0, 0.4], [1, 9.0 - index]], RAINBOW, alpha=[[0, 0.9], [1, 0]],
                   delay=0.08 * (index + 1), glow_power=2.0) for index in range(3)
        ] + [
            sprite("spark", (0.5, 0.8), [[0, 0.14], [1, 0]], RAINBOW, count=60, speed=(15.0, 19.0),
                   direction="outward", drag=1.5, shape=disc(0.6), glow_power=2.4),
            bubbles(30, (3.0, 8.0), size=0.12, life=(0.8, 1.4), direction="random", spread=0, film=560),
        ], "distortions": [distortion("ring_wave", [[0, 0.5], [1, 12.0]], [[0, 0.4], [1, 0]], 0.8, width=1.5)],
            "flash": flash([[0, "#FFFFFFFF"], [0.4, "#C0C77DFF"], [1, "#007DF9FF"]], [[0, 2.0], [1, 6.0]],
                           duration=0.35, glow_power=3.2),
            "shake": {"strength": 0.5, "radius": 24, "duration": 0.6},
            "pulse": {"aberration": 0.4, "vignette": 0.15, "radius": 20, "duration": 0.5}},
    }


def _fx_gate() -> dict[str, Effect]:
    """The six gate shots' own hits (``gate/<name>``): a lance's streak of drops and needle of light, a prism's
    rings of colour, an abyssal sphere's little whirlpool, a foam bomb's burst into small bubbles, a homing
    bubble's rainbow pop, a cluster's split flash."""
    return {
        "lance_streak": {"emitters": [
            sprite(tex("flare"), 0.1, [[0, 0.2], [0.3, 0.8], [1, 0.4]], "#BFE6FF", alpha=[[0, 1], [1, 0]],
                   glow_power=2.4),
            sprite("spark", (0.15, 0.3), [[0, 0.07], [1, 0]], [[0, "#FFFFFF"], [1, "#4FA8FF"]], count=14,
                   speed=(8.0, 14.0), direction="aim", spread=12, drag=3.0, glow_power=2.2),
            sprite(tex("drop"), (0.3, 0.5), [[0, 0.07], [1, 0.04]], [[0, "#FFFFFF"], [1, "#4FA8FF"]], count=8,
                   material="translucent", speed=(2.0, 4.0), direction="aim", spread=50, gravity=8.0),
        ]},
        "prism_rings": {"emitters": [
            sprite("ring", 0.4 + 0.05 * index, [[0, 0.2], [1, 1.6 + 0.5 * index]], colour,
                   alpha=[[0, 0.9], [1, 0]], delay=0.05 * index, glow_power=2.0)
            for index, colour in enumerate(("#FF9FE0", "#FFE6A0", "#9AF4FF", "#B49CFF"))
        ] + [
            sprite(tex("tilt_ring"), 0.45, [[0, 0.3], [1, 2.2]], RAINBOW, alpha=[[0, 0.8], [1, 0]],
                   spin=(-40, 40), glow_power=2.0),
        ]},
        "abyss_whirl": {"emitters": [
            sprite(tex("vortex"), 0.9, [[0, 0.4], [0.3, 2.0], [1, 1.2]], [[0, "#46F0E0"], [1, "#3A2AB8"]],
                   alpha=[[0, 0], [0.2, 0.8], [1, 0]], spin=(-540, -540), glow_power=1.8),
            sprite(tex("swirl"), 0.9, [[0, 1.6], [1, 0.4]], "#B46BFF", alpha=[[0, 0.6], [1, 0]],
                   spin=(-720, -720), glow_power=1.8),
            sprite("spark", 0.6, [[0, 0.06], [1, 0.1]], [[0, "#B46BFF"], [1, "#46F0E0"]], count=16,
                   speed=(2.6, 3.0), direction="outward", speed_over_life=[[0, -1], [1, -1]],
                   shape=sphere(1.6, True), glow_power=2.0),
        ], "distortions": [distortion("sphere", [[0, 0.4], [0.4, 1.5], [1, 0.2]], [[0, 0.3], [1, 0]], 0.8,
                                      noise=0.6)]},
        "foam_burst": {"emitters": [
            bubbles(36, (1.5, 5.0), size=0.08, life=(0.7, 1.3), direction="random", spread=0, film=300),
            sprite(tex("foam"), (0.8, 1.2), [[0, 0.2], [1, 0.4]], [[0, "#FFFFFF"], [1, "#C8D4EC"]], count=14,
                   material="translucent", alpha=[[0, 0.9], [1, 0]], speed=(1.5, 4.0), direction="random",
                   gravity=3.0, drag=1.5, spin=(-90, 90)),
            puff(6, "#F4FBFF", size=0.9, life=(0.8, 1.2), speed=(0.5, 1.5), direction="random", spread=0,
                 alpha=0.45),
        ]},
        "homing_pop": {"emitters": [
            sprite("ring", 0.3, [[0, 0.1], [1, 1.2]], RAINBOW, alpha=[[0, 0.9], [1, 0]], glow_power=2.2),
            sprite("spark", (0.3, 0.6), [[0, 0.08], [1, 0]], RAINBOW, count=12, speed=(2.0, 5.0),
                   direction="random", drag=2.0, glow_power=2.2),
        ]},
        "cluster_flash": {"emitters": [
            sprite(tex("flare"), 0.14, [[0, 0.3], [0.3, 1.2], [1, 0.6]], "#FFE6A0", alpha=[[0, 1], [1, 0]],
                   glow_power=2.6),
            sprite(tex("segment"), (0.4, 0.6), [[0, 0.4], [1, 0.2]], [[0, "#FFFFFF"], [1, "#C8A8FF"]], count=4,
                   speed=(3.0, 5.0), direction="random", drag=2.0, spin=(-360, 360), glow_power=1.8),
        ], "flash": flash([[0, "#C0FFE6A0"], [1, "#00C8A8FF"]], [[0, 0.3], [1, 1.0]], duration=0.1)},
    }


def _fx_leviathan() -> dict[str, Effect]:
    """Leviathan Tide's particles: water gathering at the bow, the emerging splash, the bursts it makes in foes,
    the torrent from its jaws, the huge bubbles of its body exploding and the foam it leaves."""
    sea = [[0, "#FFFFFF"], [0.3, "#9AF4FF"], [0.7, "#40E8D8"], [1, "#0E3A7A"]]
    return {
        "leviathan_begin": {"emitters": [
            inward("soft", 18, 3.0, 0.7, 0.12, sea),
            bubbles(10, (0.4, 1.2), size=0.08, life=(0.6, 1.0), direction="random", spread=0, film=480),
        ]},
        "leviathan_emerge": {"emitters": [
            droplets(40, (4.0, 9.0), sea, size=0.14, life=(0.7, 1.2), direction="random", spread=0, gravity=10.0),
            bubbles(24, (1.5, 5.0), size=0.16, life=(0.8, 1.6), direction="random", spread=0, film=480),
            puff(10, "#F4FBFF", size=1.0, life=(0.8, 1.4), speed=(1.0, 3.0), direction="random", spread=0,
                 alpha=0.5),
        ], "flash": flash([[0, "#C0E6FFFF"], [1, "#0040E8D8"]], [[0, 0.8], [1, 2.4]], duration=0.18)},
        "leviathan_hit": {"emitters": [
            droplets(24, (3.0, 7.0), sea, size=0.12, life=(0.5, 0.9), direction="random", spread=0, gravity=9.0),
            bubbles(12, (1.0, 3.0), size=0.12, life=(0.6, 1.1), direction="random", spread=0, film=480),
        ]},
        "leviathan_breath": {"emitters": [
            droplets(60, (8.0, 14.0), sea, size=0.14, life=(0.6, 1.0), direction="aim", spread=28, gravity=6.0),
            bubbles(20, (3.0, 7.0), size=0.12, life=(0.6, 1.2), direction="aim", spread=30, film=480),
        ]},
        "leviathan_burst": {"emitters": [
            shell(3.2, "#E6FFFB", life=0.3, alpha=0.5, film=520),
            bubbles(30, (2.0, 6.0), size=0.18, life=(0.8, 1.6), direction="random", spread=0, film=520),
            droplets(30, (3.0, 7.0), sea, size=0.12, life=(0.6, 1.1), direction="random", spread=0, gravity=9.0),
        ], "flash": flash([[0, "#A0FFFFFF"], [1, "#009AF4FF"]], [[0, 1.0], [1, 3.0]], duration=0.14)},
        "leviathan_foam": {"emitters": [
            puff(24, "#F4FBFF", size=1.6, life=(1.6, 2.8), speed=(1.0, 4.0), direction="random", spread=0,
                 alpha=0.55, gravity=-0.1),
            bubbles(30, (0.5, 2.0), size=0.12, life=(1.2, 2.4), direction="random", spread=0, film=480),
        ]},
    }


def special_effects() -> dict[str, Effect]:
    """Every special attack effect by its name under ``fx/ranger/vfx`` (``special/<name>``)."""
    effects: dict[str, Effect] = {}
    for part in (_fx_fuga, _fx_infinity_and_purple, _fx_gate_and_armageddon, _fx_leviathan):
        for name, effect in part().items():
            effects[f"special/{name}"] = effect
    return effects


SPECIAL_SOUNDS: dict[str, tuple[int, str, str]] = {
    "fuga_gather": (1, "Fire gathers into an arrow", "Огонь собирается в стрелу"),
    "fuga_launch": (1, "Phoenix arrow launches", "Огненная стрела срывается"),
    "fuga_whistle": (1, "Phoenix arrow whistles", "Свист огненной стрелы"),
    "fuga_impact": (1, "Phoenix core erupts", "Огненное ядро взрывается"),
    "fuga_pillar": (1, "Pillar of fire falls", "Падает огненный столб"),
    "fuga_wave": (1, "Fire wave rolls out", "Огненная волна"),
    "fuga_burn": (1, "Flames die down", "Пламя затихает"),
    "infinity_hum": (1, "Space hums round a core", "Пространство гудит вокруг ядра"),
    "infinity_launch": (1, "Space snaps", "Пространство щёлкает"),
    "infinity_pull": (1, "Space pulls in", "Пространство затягивает"),
    "infinity_collapse": (1, "Core collapses", "Ядро схлопывается"),
    "purple_blue": (1, "Blue core pulls", "Синее ядро притягивает"),
    "purple_red": (1, "Red core pushes", "Красное ядро отталкивает"),
    "purple_merge": (1, "Cores collide", "Ядра сталкиваются"),
    "purple_launch": (1, "Purple streak tears away", "Фиолетовый снаряд срывается"),
    "purple_wave": (1, "Purple wave bursts", "Фиолетовая волна"),
    "gate_begin": (1, "Gates resonate", "Врата звенят"),
    "gate_open": (3, "Portal opens", "Открывается портал"),
    "gate_pulse": (1, "Portal pulses", "Импульс портала"),
    "armageddon_gather": (1, "Crown of cores gathers", "Собирается корона ядер"),
    "armageddon_full": (1, "Crown is complete", "Корона собрана"),
    "armageddon_launch": (1, "Core launches", "Ядро срывается"),
    "armageddon_impact": (2, "Core strikes", "Удар ядра"),
    "armageddon_finale": (1, "Rainbow wave", "Радужная волна"),
    "tide_awaken": (1, "The ocean awakens in the bow", "В луке пробуждается океан"),
    "tide_charge": (1, "Water gathers on the arrow", "Вода собирается на стреле"),
    "tide_full": (1, "The bow strains to hold the ocean", "Лук едва сдерживает океан"),
    "tide_release": (2, "Tidebreaker Spear tears loose", "Копьё Волнолома срывается"),
    "tide_flight": (1, "Spear roars like a current", "Копьё ревёт, как течение"),
    "tide_judgment": (2, "The Ocean's Judgment", "Суд океана"),
    "tide_scatter": (1, "Large bubbles burst out of the foam", "Из пены вырываются крупные пузыри"),
    "tide_burst": (3, "Large bubble bursts", "Лопается крупный пузырь"),
    "tide_pop": (4, "Small bubbles pop", "Лопаются мелкие пузыри"),
    "tide_settle": (1, "Foam settles", "Оседает пена"),
    "tide_arrow": (2, "Water arrow splashes", "Всплеск водяной стрелы"),
    "tide_draw_roar": (1, "Water roars round the drawn bow", "Вода ревёт вокруг натянутого лука"),
    "tide_draw_flare": (2, "Water bursts from the full-drawn bow", "Вода вырывается из натянутого лука"),
}
"""Every special sound by name (``ranger.vfx.special.<name>``): its number of takes and its English and Russian
subtitle. The Divine Tidebreaker's own sounds (``tide_*``) live here too."""


def special_sound(name: str, at: float = 0.0, *, volume: float = 1.0, pitch: float = 1.0,
                  repeat: tuple[float, int] | None = None, quality: str = "low") -> Cue:
    """A cue playing a special attack's own sound."""
    if name not in SPECIAL_SOUNDS:
        raise VfxError(f"no special sound {name}")
    return cue(at, sound=f"{SPECIAL_SOUND}.{name}", volume=volume, pitch=pitch, repeat=repeat, quality=quality)


def build_up(sound: str, seconds: float, *, base_pitch: float = 1.0) -> list[Cue]:
    """A charge's ticks over ``seconds``: four steps, each quicker, higher and louder than the last."""
    cues = []
    starts = [0.0, 0.3, 0.6, 0.85]
    for index, start in enumerate(starts):
        end = starts[index + 1] if index + 1 < len(starts) else 1.0
        gap = max(0.05, (0.16 - 0.03 * index) * max(0.6, seconds / 1.4))
        times = max(1, int((end - start) * seconds / gap))
        cues.append(cue(start * seconds, sound=sound, volume=0.4 + 0.08 * index,
                        pitch=base_pitch * (0.9 + 0.11 * index), repeat=(gap, times)))
    return cues


def fx_cue(at: float, name: str, **keys) -> Cue:
    """A cue playing a special effect (``special/<name>``)."""
    return cue(at, f"special/{name}", **keys)


FUGA_FORM_SECONDS = (0.7, 1.0, 1.4)
"""How long Phoenix Fuga forms for each variant (``PhoenixFuga.FORM_TICKS``)."""


def phoenix_fuga() -> Json:
    """Phoenix Fuga: a fire arrow forms in front of the bow among turning rings with a rising roar, tears away in a
    flare with a long whistle, erupts as a fire core, pillars slam down and a fire wave rolls out, leaving burning
    bubble fragments. Its power (1, 1.5, 2 by variant) sizes the big moments."""
    form = FUGA_FORM_SECONDS[-1]
    return {
        "archetype": "special",
        "palette": {"core": "#FFF4C8", "shell": "#FF8A1E", "accent": "#FF3B1F", "glow": "#FFC23D",
                    "deep": "#5A0E14"},
        "trail": {"length": 1.4, "layers": [
            layer("core", width=taper(0.14, 0.02), colour="core", fade=0.4, material="emissive"),
            layer("sheath", width=taper(0.5, 0.0, 0.6), colour="shell", alpha=0.7, fade=0.6, material="additive"),
            layer("bands", width=0.05, colour="glow", alpha=0.9, fade=0.5, count=3, radius=0.22, twist=900),
            layer("sheath", width=taper(0.3, 1.0), colour="deep", alpha=0.35, fade=1.4, material="translucent",
                  quality="medium"),
            layer("afterimage", colour="accent", alpha=0.45, fade=0.3, every=0.04, quality="high")]},
        "stages": {
            "begin": [
                special_sound("fuga_gather", volume=1.0),
                fx_cue(0.0, "fuga_gather", repeat=(0.2, round(form / 0.2))),
                fx_cue(0.1, "fuga_rings", repeat=(0.35, round(form / 0.35)), quality="medium"),
                cue(0.35, "prepare_heat", tint="glow", scale=0.8, repeat=(0.5, 3), quality="high"),
                cue(0.6, sound=f"{SOUND_PREFIX}.fire.form", volume=0.6, pitch=0.8),
            ] + build_up(f"{SOUND_PREFIX}.fire.charge", form, base_pitch=0.85),
            "launch": [
                cue(0.0, sound=f"{SOUND_PREFIX}.fire.charge_full", volume=0.8, pitch=0.8),
                fx_cue(0.02, "fuga_launch", scale_by="power"),
                special_sound("fuga_launch", 0.02, volume=1.4),
                cue(0.03, "release_impulse", tint="glow", scale=1.4, scale_by="power"),
                cue(0.03, "release_pulse", tint="glow", strength=1.0, scale_by="power"),
                cue(0.04, "style/draconic_burst", scale=0.9),
                special_sound("fuga_whistle", 0.08, volume=0.9),
            ],
            "impact": [
                fx_cue(0.0, "fuga_core", scale_by="power"),
                special_sound("fuga_impact", volume=1.5),
                cue(0.02, "impact_fire", scale=1.8, scale_by="power"),
                cue(0.04, "blast_wave", tint="accent", scale=1.4, strength=1.0),
                cue(0.06, "blast_fragments", tint="glow", scale=1.3),
                cue(0.12, "blast_cloud", tint="deep", scale=1.4, quality="medium"),
            ],
            "pillar": [
                special_sound("fuga_pillar", volume=1.4),
                fx_cue(0.0, "fuga_pillar_rise", scale_by="power"),
                cue(0.3, "fire_pillar", scale=1.6, scale_by="power"),
                cue(0.33, "impact_fire", scale=1.5),
                cue(0.35, "blast_wave", tint="accent", scale=1.2, strength=0.8),
                cue(0.35, sound=f"{SOUND_PREFIX}.fire.explode", volume=1.1, pitch=0.75),
                cue(0.6, "residue_embers", scale=1.4, quality="medium"),
            ],
            "wave": [
                fx_cue(0.0, "fuga_wave", scale_by="power"),
                special_sound("fuga_wave", volume=1.6),
                cue(0.02, "blast_wave", tint="accent", scale=2.0, strength=1.0, scale_by="power"),
                cue(0.1, "blast_fragments", tint="glow", scale=1.6),
                fx_cue(0.3, "fuga_burning_bubbles", scale_by="power"),
                special_sound("fuga_burn", 0.45, volume=1.0),
                cue(1.2, "residue_embers", scale=1.6, repeat=(0.8, 3), quality="medium"),
            ],
            "end": [
                cue(0.0, "residue_embers", scale=1.0, quality="medium"),
                cue(0.0, sound=f"{SOUND_PREFIX}.fire.residue", volume=0.5, pitch=0.85),
            ],
        },
    }


def infinity_bubble() -> Json:
    """Infinity Bubble: a core gathers among concentric rings and lines of space over a low hum, snaps away bending
    the air, pulls everything round where it struck for two and a half seconds of rising pressure, then collapses
    and throws it out in one sharp impulse."""
    form = 0.8
    return {
        "archetype": "special",
        "palette": {"core": "#FFFFFF", "shell": "#4FA8FF", "accent": "#B8E6FF", "glow": "#7DB8FF",
                    "deep": "#0A0E24"},
        "trail": {"length": 1.2, "layers": [
            layer("sheath", width=taper(0.7, 0.1), colour="deep", alpha=0.55, fade=0.8, material="translucent"),
            layer("core", width=taper(0.1, 0.02), colour="core", fade=0.5, material="emissive"),
            layer("bands", width=0.04, colour="shell", alpha=0.9, fade=0.6, count=3, radius=0.35, twist=540),
            layer("bands", width=0.03, colour="accent", alpha=0.8, fade=0.5, count=2, radius=0.5, twist=-380,
                  quality="medium"),
            layer("afterimage", colour="shell", alpha=0.35, fade=0.3, every=0.06, quality="high")]},
        "stages": {
            "begin": [
                special_sound("infinity_hum", volume=1.0),
                fx_cue(0.0, "infinity_form", tint="shell", repeat=(0.2, 4)),
                fx_cue(0.1, "infinity_form", tint="accent", scale=0.7, repeat=(0.2, 4), quality="medium"),
                cue(0.55, sound=f"{SOUND_PREFIX}.space.charge_full", volume=0.7),
            ] + build_up(f"{SOUND_PREFIX}.space.charge", form),
            "launch": [
                fx_cue(0.0, "infinity_launch", tint="shell"),
                special_sound("infinity_launch", volume=1.3),
                cue(0.02, "release_impulse", tint="accent", scale=1.3),
                cue(0.03, "release_pulse", tint="shell", strength=1.0),
            ],
            "impact": [
                cue(0.0, "impact_collapse", tint="shell", scale=1.3),
                cue(0.0, sound=f"{SOUND_PREFIX}.space.impact", volume=1.1),
                cue(0.2, "impact_core", tint="core", scale=1.2),
            ],
            "pull": [
                special_sound("infinity_pull", volume=1.3),
                fx_cue(0.0, "infinity_pull", tint="shell", scale=1.8, repeat=(0.5, 5)),
                cue(0.25, "charge_lens", tint="accent", scale=2.0, repeat=(0.5, 5), quality="medium"),
                cue(0.4, "residue_motes", tint="accent", scale=2.4, repeat=(0.8, 3), quality="high"),
            ],
            "collapse": [
                cue(0.0, "impact_collapse", tint="shell", scale=2.4),
                special_sound("infinity_collapse", volume=1.6),
                cue(0.15, "singularity_impulse", tint="shell", scale=1.2, strength=1.0),
                cue(0.18, "blast_fragments", tint="accent", scale=1.4),
                cue(0.4, "residue_motes", tint="shell", scale=1.8, quality="medium"),
                cue(0.4, sound=f"{SOUND_PREFIX}.space.residue", volume=0.6),
            ],
            "end": [cue(0.0, "residue_glow", tint="shell", scale=1.2, quality="medium")],
        },
    }


def purple_collapse() -> Json:
    """Purple Collapse: a pulling blue core and a pushing red one circle the shooter, each with its own motes and
    voice, quickening until they meet in a white flash; the purple streak tears away and its wave bursts in
    violet and rainbow."""
    orbit = 1.5
    return {
        "archetype": "special",
        "palette": {"blue": BLUE, "red": RED, "core": "#FFFFFF", "shell": VIOLET, "accent": "#E0C8FF",
                    "glow": "#D8A8FF"},
        "trail": {"length": 1.6, "layers": [
            layer("core", width=taper(0.12, 0.03), colour="core", fade=0.6, material="emissive"),
            layer("sheath", width=taper(0.55, 0.05), colour="shell", alpha=0.7, fade=0.7, material="additive"),
            layer("bands", width=0.05, colour="blue", alpha=0.9, fade=0.6, count=1, radius=0.3, twist=1080),
            layer("bands", width=0.05, colour="red", alpha=0.9, fade=0.6, count=1, radius=0.3, twist=-1080),
            layer("bands", width=0.03, colour="rainbow", alpha=0.85, fade=0.8, count=2, radius=0.45, twist=600,
                  quality="medium"),
            layer("afterimage", colour="shell", alpha=0.4, fade=0.25, every=0.03, quality="high")]},
        "stages": {
            "begin": [
                special_sound("purple_blue", volume=1.0),
                special_sound("purple_red", 0.05, volume=0.9),
                fx_cue(0.0, "purple_core", tint="blue", repeat=(0.25, 6)),
                fx_cue(0.12, "purple_core", tint="red", repeat=(0.25, 6)),
                cue(0.6, "charge_distort", scale=1.4, repeat=(0.3, 3), quality="high"),
                cue(1.2, sound=f"{SOUND_PREFIX}.space.charge_full", volume=0.7, pitch=1.1),
            ] + build_up(f"{SOUND_PREFIX}.space.charge", orbit, base_pitch=1.1),
            "merge": [
                fx_cue(0.0, "purple_merge"),
                special_sound("purple_merge", volume=1.5),
                cue(0.05, "impact_rainbow", scale=1.4),
                cue(0.08, "release_impulse", tint="shell", scale=1.6),
            ],
            "launch": [
                fx_cue(0.0, "purple_launch"),
                special_sound("purple_launch", volume=1.4),
                cue(0.02, "release_pulse", tint="shell", strength=1.0),
            ],
            "impact": [
                cue(0.0, "pierce_flash", tint="shell", scale=1.6),
                cue(0.02, "impact_rainbow", scale=0.8),
                cue(0.0, sound=f"{SOUND_PREFIX}.space.impact", volume=1.1, pitch=1.1),
            ],
            "wave": [
                fx_cue(0.0, "purple_wave"),
                special_sound("purple_wave", volume=1.6),
                cue(0.04, "blast_wave", tint="shell", scale=1.4, strength=1.0),
                cue(0.06, "impact_rainbow", scale=1.8),
                cue(0.3, "residue_motes", tint="rainbow", scale=1.6, quality="medium"),
                cue(0.3, sound=f"{SOUND_PREFIX}.space.residue", volume=0.6, pitch=1.1),
            ],
            "end": [cue(0.0, "residue_glow", tint="shell", scale=1.2, quality="medium")],
        },
    }


def gate_of_bubbles() -> Json:
    """Gate of Bubbles: gold glyphs and turquoise sparks resonate round the shooter, then every portal opens with
    its own ring of runes, a pulse and one of three metallic-magical takes; the volley itself is the weapon's real
    projectiles (``sovereign_handcannon/<look>``)."""
    return {
        "archetype": "special",
        "palette": {"gold": GOLD, "teal": TEAL, "core": "#FFFFFF", "shell": GOLD, "accent": TEAL},
        "trail": {"length": 0.9, "layers": [
            layer("core", width=taper(0.08, 0.01), colour="core", fade=0.4, material="emissive"),
            layer("sheath", width=taper(0.3, 0.02), colour="gold", alpha=0.6, fade=0.5, material="additive"),
            layer("bands", width=0.03, colour="teal", alpha=0.9, fade=0.45, count=2, radius=0.2, twist=720)]},
        "stages": {
            "begin": [
                special_sound("gate_begin", volume=1.1),
                fx_cue(0.0, "gate_begin", repeat=(0.3, 3)),
            ],
            "portal_open": [
                fx_cue(0.0, "gate_portal"),
                special_sound("gate_open", volume=0.9),
                special_sound("gate_pulse", 0.14, volume=0.6),
                cue(0.1, "style/celestial_burst", scale=0.5, quality="medium"),
            ],
            "end": [
                cue(0.0, "residue_motes", tint="gold", scale=1.2, quality="medium"),
                cue(0.0, sound=f"{SOUND_PREFIX}.portal.residue", volume=0.5),
            ],
        },
    }


def bubble_armageddon() -> Json:
    """Bubble Armageddon: rainbow motes, bubbles and stars rise round the shooter into the crown for two and a half
    seconds to a swelling chord, a signal when it is complete; each core leaves with a small rainbow flash and
    strikes in a rainbow burst; the finale is a huge rainbow wave."""
    gather = 2.5
    return {
        "archetype": "special",
        "palette": {"core": "#FFFFFF", "shell": "#C77DFF", "glow": "#7DF9FF", "accent": "#FFD45A"},
        "trail": {"length": 0.8, "layers": [
            layer("core", width=taper(0.07, 0.01), colour="core", fade=0.3, material="emissive"),
            layer("sheath", width=taper(0.26, 0.02), colour="rainbow", alpha=0.65, fade=0.45, material="additive"),
            layer("bands", width=0.025, colour="glow", alpha=0.8, fade=0.35, count=1, radius=0.14, twist=900,
                  quality="medium")]},
        "stages": {
            "begin": [
                special_sound("armageddon_gather", volume=1.2),
                fx_cue(0.0, "armageddon_gather", repeat=(0.25, round(gather / 0.25))),
                cue(0.5, "residue_motes", tint="rainbow", scale=2.0, repeat=(0.7, 3), quality="medium"),
                special_sound("armageddon_full", 2.4, volume=1.2),
            ] + build_up(f"{SOUND_PREFIX}.radiant.charge", gather, base_pitch=0.9),
            "launch": [
                fx_cue(0.0, "armageddon_launch"),
                special_sound("armageddon_launch", volume=0.5),
            ],
            "impact": [
                fx_cue(0.0, "armageddon_impact"),
                special_sound("armageddon_impact", volume=0.8),
                cue(0.03, "impact_ring", tint="glow", scale=0.9, quality="medium"),
            ],
            "wave": [
                fx_cue(0.0, "armageddon_wave"),
                special_sound("armageddon_finale", volume=1.8),
                cue(0.02, "singularity_impulse", tint="shell", scale=2.0, strength=1.0),
                cue(0.05, "impact_rainbow", scale=3.0),
                cue(0.1, "blast_fragments", tint="rainbow", scale=2.0),
                cue(0.3, "residue_motes", tint="rainbow", scale=2.6, quality="medium"),
                cue(0.5, "blast_cloud", tint="shell", scale=2.0, quality="high"),
            ],
            "end": [cue(0.0, "residue_glow", tint="rainbow", scale=1.6, quality="medium")],
        },
    }


def leviathan_tide() -> Json:
    """Leviathan Tide: the drawn bow's core opens with a surge of water; the sea dragon bursts out of a splash and
    roars; every foe it passes through bursts in water; it opens its jaws in a torrent; its body breaks into huge
    bubbles that explode one after another, and foam spreads where it fell. Its sounds are the bow's own
    (``tide.bow.leviathan_*``); its water round the model is drawn in code (``LeviathanShapes``)."""
    return {
        "archetype": "special",
        "palette": {"core": "#F2FFFE", "shell": "#40E8D8", "accent": "#2A6AD0", "glow": "#9AF4FF",
                    "deep": "#0A1E4A"},
        "trail": {"length": 1.2, "layers": [
            layer("core", width=taper(0.1, 0.02), colour="core", fade=0.4, material="emissive"),
            layer("sheath", width=taper(0.45, 0.04), colour="shell", alpha=0.55, fade=0.5, material="additive"),
            layer("bands", width=0.04, colour="glow", alpha=0.8, fade=0.45, count=2, radius=0.3, twist=540)]},
        "stages": {
            "begin": [
                fx_cue(0.0, "leviathan_begin"),
                cue(0.0, sound="tide.bow.leviathan_form", volume=1.0),
            ],
            "emerge": [
                fx_cue(0.0, "leviathan_emerge"),
                cue(0.0, sound="tide.bow.leviathan_roar", volume=1.2),
            ],
            "impact": [
                fx_cue(0.0, "leviathan_hit"),
                cue(0.0, sound="tide.bow.leviathan_pass", volume=0.9),
            ],
            "breath": [
                fx_cue(0.0, "leviathan_breath"),
                cue(0.0, sound="tide.bow.leviathan_jaws", volume=1.1),
            ],
            "burst": [
                fx_cue(0.0, "leviathan_burst"),
                cue(0.0, sound="tide.bow.cataclysm_secondary", volume=0.9),
            ],
            "wave": [
                fx_cue(0.0, "leviathan_foam"),
                cue(0.0, sound="tide.bow.leviathan_break", volume=1.2),
                cue(0.1, "blast_wave", tint="shell", scale=1.6, strength=0.8),
            ],
            "end": [cue(0.0, "residue_glow", tint="shell", scale=1.2, quality="medium")],
        },
    }


SPECIAL_PROFILES: dict[str, Callable[[], Json]] = {
    "phoenix_fuga": phoenix_fuga, "infinity_bubble": infinity_bubble, "purple_collapse": purple_collapse,
    "gate_of_bubbles": gate_of_bubbles, "bubble_armageddon": bubble_armageddon, "leviathan_tide": leviathan_tide,
}

GATE_WEAPON = "sovereign_handcannon"
GATE_PALETTE = {"core": "#FFFFFF", "shell": GOLD, "accent": TEAL, "glow": "#FFE38A", "deep": "#141C40"}
"""Gate of Bubbles' gold and turquoise."""
GATE_FORMS = {
    "arrow": ("arrow", {"scale": 1.1, "wobble": 0.0, "spin": 720}),
    "harpoon": ("piercing", {"scale": 1.25, "wobble": 0.02, "wobble_hertz": 3.0, "spin": 0}),
    "rail_bubble": ("rail", {"scale": 1.0, "wobble": 0.0, "spin": 2160}),
    "foam_glob": ("foam_glob", {"scale": 1.2, "wobble": 0.2, "wobble_hertz": 4.5, "spin": 360}),
}
"""Each look of the volley (``ProjectileVisual`` in lower case) with the base it is played as and its own motion:
a fast spinning arrow, a heavy spear that does not turn and pierces (so it is played as a piercing shot), a blade
of light spinning fastest, a wobbling bubble rocket that bursts."""
GATE_RANK = 4
"""The volley's richness: a Legendary's layers (a volley is up to sixteen at once; the portals carry the show)."""


def gate_ctx() -> Ctx:
    """The volley's context: Gate's colours, celestial gold, the portal voice."""
    return Ctx(palette=dict(GATE_PALETTE), style=STYLES["celestial"], sound="portal", pitch=0.9, rank=GATE_RANK,
               size=1.0)


def gate_form_profile(form: str, full_bases: dict[str, Json]) -> Json:
    """One look of the volley: its base's language in Gate's colours, its own motion, released from its portal
    (not the shooter's muzzle) with a gold flare and a pulse.

    Raises:
        VfxError: if the written profile would not merge into what was described.
    """
    base_name, motion = GATE_FORMS[form]
    ctx = gate_ctx()
    full = build_profile(ARCHETYPES[base_name], ctx)
    full["model"] = dict(motion)
    full["phases"]["release"] = [
        fx_cue(0.0, "gate_launch", follow="projectile"),
        special_sound("gate_pulse", volume=0.5, pitch=1.0 + 0.1 * list(GATE_FORMS).index(form)),
    ]
    full["phases"]["charge"] = []
    full["phases"]["charge_full"] = []
    full["phases"]["prepare"] = []
    written = {"extends": f"base/{base_name}", **diff(full, full_bases[base_name])}
    written["palette"] = dict(ctx.palette)
    if merge(full_bases[base_name], {key: value for key, value in written.items() if key != "extends"}) != full:
        raise VfxError(f"{GATE_WEAPON}/{form} does not merge into its description")
    return written


# ===============================================================================================================
# Divine Tidebreaker - The Ocean's Wrath (fx/ranger/vfx/tide/*). A plain draw looses a water arrow; a full draw the
# Tidebreaker Spear, which bursts in the Ocean's Judgment, throws out six large bubbles that burst and split into
# small ones, and floods the ground. The client's code draws the frames (the huge sphere swelling and cracking, the
# spherical shock wave, the tilted film rings, the big fragments, the spiral streams, the pressure wave; a small
# sphere and rings for every large bubble); these effects and sounds go on top of them.
# ===============================================================================================================

TIDE_WEAPON = "divine_tidebreaker"
TIDE_TEAL = "#3FE6E0"
TIDE_VIOLET = "#7A4BFF"
TIDE_PALETTE = {"core": "#EFFFFD", "shell": TIDE_TEAL, "rim": "#9AF4FF", "glow": "#5AF0FF", "accent": TIDE_VIOLET,
                "foam": "#F2FBFF", "deep": "#123A6E"}
"""The Ocean's Wrath: a white-hot core, the server's turquoise and violet (``RangerLooks``), a sky-blue rim, a
bright water glow, pearl foam and the deep sea. The code colours the spear's frames from it."""
TIDE_WATER = [[0, "#FFFFFF"], [0.25, "#B8FFF8"], [0.6, TIDE_TEAL], [1, "#2A6AB8"]]
"""Water over a particle's life: white spray to turquoise to deep blue."""
TIDE_FILM = [[0, "#9AF4FF"], [0.3, TIDE_TEAL], [0.55, "#B49CFF"], [0.8, "#FF9FE0"], [1, "#FFE6A0"]]
"""The film's rainbow, starting in the sea's colours."""
PEARL_FOAM = [[0, "#FFFFFF"], [0.5, "#EAF4FF"], [1, "#C8D4EC"]]
TIDE_FILM_THICKNESS = 480
TIDE_CHARGE_SECONDS = 1.6
"""The full draw (``RangerSpecs``: 32 ticks)."""
TIDE_HOLD_SECONDS = 3.6
"""How long the full draw's straining mass keeps going while the string is held."""
TIDE_CHILDREN = ("giant_bubble", "mini_bubble")
"""The spear's split looks (``ProjectileVisual`` in lower case): their profiles are ``divine_tidebreaker/<look>``."""
MINI_RANK = 2
"""The small bubbles come by the dozen: they are dressed with a Rare's few shells, not a Supreme's many."""
OWN_PALETTES = {TIDE_WEAPON: TIDE_PALETTE}
"""Weapons whose profiles carry a palette of their own rather than one built from palette.py."""


def tide_area(radius: float, angle: float = 15.0) -> dict:
    """A level disc filled evenly (a cone's base): particles born on it go out upwards within ``angle`` degrees."""
    return {"type": "cone", "radius": radius, "angle": angle, "axis": [0, 1, 0]}


def jet(count: int, speed: tuple[float, float], colour, *, life, width: float, length: int, direction="aim",
        spread: float = 0.0, gravity: float = 0.0, drag: float = 0.0, shape: dict | None = None,
        orbit: tuple[float, float] | None = None, speed_over_life=None, alpha: float = 0.85,
        glow_power: float = 1.8, delay: float = 0.0, rate: float = 0.0, duration: float = 0.0) -> Emitter:
    """Streams of water that trace their own flight (ribbons): jets, arcs, spirals (with ``orbit``)."""
    if not 2 <= length <= ranger_fx.MAX_RIBBON:
        raise VfxError(f"a jet's length must be 2..{ranger_fx.MAX_RIBBON}")
    particle: dict = {"type": "ribbon", "lifetime": list(life) if isinstance(life, tuple) else life,
                      "texture": "trail", "material": "emissive", "glow": glow_power,
                      "ribbon": {"length": length, "width": width}, "color": colour,
                      "alpha": [[0, alpha], [0.7, alpha * 0.8], [1, 0]], "speed": list(speed),
                      "direction": direction}
    for key, value in (("spread", spread), ("gravity", gravity), ("drag", drag)):
        if value:
            particle[key] = value
    if orbit is not None:
        particle["orbit"] = {"radius": orbit[0], "speed": orbit[1]}
    if speed_over_life is not None:
        particle["speed_over_life"] = speed_over_life
    emitter: Emitter = {"particle": particle}
    if shape is not None:
        emitter["shape"] = shape
    if rate:
        emitter.update({"mode": "stream", "rate": rate})
        if duration:
            emitter["duration"] = duration
    else:
        emitter["count"] = count
    if delay:
        emitter["delay"] = delay
    return emitter


def with_pop(emitter: Emitter) -> Emitter:
    """The emitter's soap bubbles end in the little splash every ranger bubble ends with (``ranger/pop``)."""
    emitter["particle"]["on_death"] = f"{ranger_fx.FOLDER}/pop"
    return emitter


BACK = [[0, -1], [1, -1]]
"""``speed_over_life`` that sends an aimed particle the other way (back at the bow)."""


def water_drops(count: int, speed: tuple[float, float], *, size: float, life: tuple[float, float],
                direction="aim", spread: float = 0.0, gravity: float = 9.0, shape: dict | None = None,
                speed_over_life=None, orbit: tuple[float, float] | None = None, turbulence: float = 0.0,
                colour=None, collide: bool = False, rate: float = 0.0, duration: float = 0.0,
                delay: float = 0.0) -> Emitter:
    """Water drops (``drop``): spray, a ring of drops circling, drops flung back."""
    emitter = sprite(tex("drop"), life, [[0, size], [1, size * 0.6]], colour or TIDE_WATER, count=count,
                     material="translucent", alpha=[[0, 0.95], [0.8, 0.85], [1, 0]], speed=speed,
                     direction=direction, spread=spread, gravity=gravity, drag=0.8, turbulence=turbulence,
                     shape=shape, speed_over_life=speed_over_life, orbit=orbit, collide=collide,
                     bounce=0.3 if collide else 0.0, rate=rate, duration=duration, delay=delay)
    return emitter


def pearl_foam(count: int, *, size: float, life: tuple[float, float], speed: tuple[float, float],
               direction="outward", shape: dict | None = None, gravity: float = -0.15, drag: float = 1.4,
               alpha: float = 0.85, rate: float = 0.0, duration: float = 0.0, delay: float = 0.0) -> Emitter:
    """Pearl foam lumps: they swell, drift and thin out, drawn translucent so they cover rather than glow."""
    return sprite(tex("foam"), life, [[0, size * 0.35], [0.25, size * 0.8], [1, size]], PEARL_FOAM, count=count,
                  material="translucent", alpha=[[0, alpha], [0.65, alpha * 0.7], [1, 0]], speed=speed,
                  direction=direction, shape=shape, gravity=gravity, drag=drag, spin=(-40, 40), rate=rate,
                  duration=duration, delay=delay)


def _tide_charge() -> dict[str, Effect]:
    return {
        "awaken": {"emitters": [
            water_drops(10, (0.0, 0.0), size=0.07, life=(0.7, 0.9), gravity=0.0, orbit=(0.35, 420)),
            sprite("bubble", (0.4, 0.5), [[0, 0.02], [0.5, 0.05], [1, 0.03]], "#BFFAF6", count=8, kind="bubble",
                   speed=(2.2, 2.6), direction="outward", speed_over_life=[[0, -1], [1, -1]],
                   shape=sphere(1.1, True), film=TIDE_FILM_THICKNESS),
            jet(2, (0.5, 0.8), TIDE_WATER, life=0.8, width=0.025, length=14, orbit=(0.22, 720), alpha=0.7),
        ]},
        "charge_swirl": {"emitters": [
            water_drops(8, (0.0, 0.1), size=0.06, life=(0.4, 0.6), gravity=0.0, orbit=(0.3, 600)),
            jet(2, (0.4, 0.7), TIDE_WATER, life=0.45, width=0.03, length=12, orbit=(0.2, -900), alpha=0.75),
            sprite("bubble", 0.35, [[0, 0.02], [0.5, 0.05], [1, 0.02]], "#BFFAF6", count=5, kind="bubble",
                   speed=(2.6, 3.0), direction="outward", speed_over_life=[[0, -1.2], [1, -1.6]],
                   shape=sphere(0.9, True), film=TIDE_FILM_THICKNESS),
        ]},
        "charge_gather": {"emitters": [
            sprite(tex("foam"), 0.45, [[0, 0.06], [0.6, 0.16], [1, 0.12]], PEARL_FOAM, count=3,
                   material="translucent", alpha=[[0, 0], [0.3, 0.8], [1, 0]], shape=sphere(0.08),
                   spin=(-90, 90)),
            sprite("soft", 0.35, [[0, 0.15], [1, 0.35]], TIDE_TEAL, alpha=[[0, 0.45], [1, 0]], glow_power=2.0),
        ]},
        "charge_lines": {"emitters": [
            jet(2, (1.5, 1.8), RAINBOW, life=0.35, width=0.02, length=10, spread=8, speed_over_life=BACK,
                alpha=0.9, glow_power=2.2),
        ]},
        "full_flare": {"emitters": [
            sprite(tex("tilt_ring"), 0.35, [[0, 0.15], [1, 0.7]], TIDE_FILM, alpha=[[0, 0.8], [1, 0]],
                   spin=(-30, 30), glow_power=1.8),
            sprite("ring", 0.3, [[0, 0.1], [1, 0.55]], TIDE_TEAL, alpha=[[0, 0.7], [1, 0]], glow_power=1.6),
            water_drops(14, (1.0, 2.5), size=0.06, life=(0.3, 0.5), direction="random", gravity=4.0),
        ], "flash": flash([[0, argb(TIDE_TEAL, 150)], [0.4, argb("#2A8AD8", 90)], [1, argb(TIDE_VIOLET, 0)]],
                          [[0, 0.2], [1, 0.6]], duration=0.12, glow_power=1.8),
            "pulse": {"aberration": 0.2, "radius": 2, "duration": 0.25}},
        "full_mass": {"emitters": [
            sprite("bubble", 0.3, [[0, 0.5], [0.5, 0.75], [1, 0.55]], "#BFFAF6", kind="shell",
                   alpha=[[0, 0.55], [1, 0.2]], film=TIDE_FILM_THICKNESS),
            water_drops(8, (0.1, 0.3), size=0.05, life=(0.25, 0.35), direction="random", gravity=0.0,
                        turbulence=6.0, orbit=(0.28, 900)),
            sprite("spark", (0.15, 0.3), [[0, 0.05], [1, 0]], RAINBOW, count=4, speed=(0.5, 1.5),
                   direction="random", glow_power=2.4),
        ], "distortions": [distortion("sphere", 0.6, [[0, 0.15], [0.5, 0.28], [1, 0.15]], 0.3, noise=0.8)],
            "shake": {"strength": 0.06, "radius": 2, "duration": 0.3}},
    }


def _tide_release() -> dict[str, Effect]:
    return {
        "release_blast": {"emitters": [
            sprite(tex("shock"), 0.35, [[0, 0.3], [1, 3.2]], TIDE_FILM, alpha=[[0, 1], [1, 0]], glow_power=2.4),
            sprite(tex("tilt_ring"), 0.4, [[0, 0.3], [1, 2.6]], TIDE_FILM, alpha=[[0, 0.9], [1, 0]], delay=0.04,
                   spin=(-25, 25), glow_power=2.2),
            sprite(tex("flare"), 0.12, [[0, 0.3], [0.3, 0.9], [1, 0.5]], TIDE_TEAL, alpha=[[0, 0.8], [1, 0]],
                   glow_power=2.0),
            jet(8, (9.0, 13.0), [[0, "#B8FFF8"], [0.4, TIDE_TEAL], [1, "#2A6AB8"]], life=0.18, width=0.12, length=8,
                spread=14, alpha=0.75, glow_power=1.4),
            water_drops(30, (6.0, 12.0), size=0.09, life=(0.4, 0.7), spread=35, speed_over_life=BACK,
                        gravity=6.0),
            sprite("bubble", (0.5, 0.8), [[0, 0.04], [0.3, 0.1], [1, 0.08]], "#BFFAF6", count=16, kind="bubble",
                   speed=(4.0, 8.0), direction="aim", spread=40, speed_over_life=BACK, drag=2.0,
                   film=TIDE_FILM_THICKNESS),
        ], "distortions": [distortion("ring_wave", [[0, 0.3], [1, 5.0]], [[0, 0.35], [1, 0]], 0.4, width=0.8),
                           distortion("sphere", [[0, 0.3], [1, 1.6]], [[0, 0.3], [1, 0]], 0.3, noise=0.6)],
            "flash": flash([[0, argb(TIDE_TEAL, 170)], [0.3, argb("#2A8AD8", 110)], [1, argb(TIDE_VIOLET, 0)]],
                           [[0, 0.5], [1, 1.6]], duration=0.16, glow_power=2.0),
            "shake": {"strength": 0.25, "radius": 2, "duration": 0.35},
            "fov": {"amount": -5, "radius": 2, "duration": 0.3},
            "pulse": {"aberration": 0.35, "vignette": 0.15, "radius": 2, "duration": 0.35}},
        "spear_wake": {"emitters": [
            sprite("bubble", (0.8, 1.4), [[0, 0.05], [0.3, 0.14], [1, 0.11]], "#BFFAF6", kind="bubble", rate=30,
                   shape=sphere(0.45, True), speed=(0.5, 1.5), direction="outward", drag=1.2, gravity=-0.3,
                   film=TIDE_FILM_THICKNESS),
            pearl_foam(0, size=0.8, life=(0.8, 1.3), speed=(0.1, 0.5), direction="random", shape=sphere(0.4),
                       alpha=0.6, rate=14),
            water_drops(0, (0.5, 1.5), size=0.08, life=(0.4, 0.7), direction="random", gravity=8.0,
                        shape=sphere(0.4, True), rate=20),
        ]},
        "spear_vortex": {"emitters": [
            sprite(tex("drop"), (0.5, 0.8), [[0, 0.1], [1, 0.04]], TIDE_FILM, material="emissive",
                   glow_power=2.0, orbit=(0.6, 900), rate=24),
            sprite(tex("tilt_ring"), 0.4, [[0, 0.3], [1, 1.2]], TIDE_FILM, alpha=[[0, 0.7], [1, 0]],
                   spin=(-40, 40), rate=4, glow_power=2.0),
        ]},
        "flight_pulse": {"emitters": [
            sprite(tex("shock"), 0.35, [[0, 0.6], [1, 2.4]], TIDE_TEAL, alpha=[[0, 0.6], [1, 0]], glow_power=1.8),
        ], "distortions": [distortion("ring", 0.9, [[0, 0.2], [1, 0]], 0.3, width=0.4)]},
        "impact_contact": {"emitters": [
            sprite(tex("flare"), 0.16, [[0, 0.6], [0.3, 2.4], [1, 1.4]], "#E8FFFC", alpha=[[0, 1], [1, 0]],
                   glow_power=3.0),
            water_drops(24, (4.0, 9.0), size=0.12, life=(0.5, 0.9), spread=70, gravity=10.0, collide=True),
            sprite("ring", 0.3, [[0, 0.3], [1, 2.5]], TIDE_TEAL, alpha=[[0, 0.9], [1, 0]], glow_power=2.0),
        ]},
    }


def _tide_judgment() -> dict[str, Effect]:
    blast = 5.5
    return {
        "judgment_flash": {"emitters": [
            sprite(tex("flare"), 0.4, [[0, 3.0], [0.25, 12.0], [1, 7.0]], "#FFFFFF", alpha=[[0, 1], [1, 0]],
                   glow_power=4.0),
            sprite("soft", 0.7, [[0, 4.0], [1, 16.0]], [[0, "#FFFFFF"], [0.3, "#B8FFF8"], [1, TIDE_TEAL]],
                   alpha=[[0, 0.9], [1, 0]], glow_power=3.5),
        ], "flash": flash([[0, "#FFFFFFFF"], [0.3, argb(TIDE_TEAL, 220)], [1, argb("#123A6E", 0)]],
                          [[0, 4.0], [1, 18.0]], duration=0.5, glow_power=4.0),
            "distortions": [distortion("sphere", [[0, 2.0], [1, blast + 3.0]], [[0, 0.35], [1, 0]], 0.5, noise=0.6)],
            "shake": {"strength": 0.75, "radius": 40, "duration": 1.1},
            "pulse": {"aberration": 0.5, "vignette": 0.25, "radius": 40, "duration": 0.8},
            "fov": {"amount": -6, "radius": 30, "duration": 0.5}},
        "judgment_sphere": {"emitters": [
            sprite("bubble", 0.7, [[0, 2.0], [1, blast * 2.6]], "#BFFAF6", kind="shell", alpha=[[0, 0.5], [1, 0]],
                   film=TIDE_FILM_THICKNESS),
            water_drops(80, (16.0, 22.0), size=0.2, life=(0.6, 1.0), direction="outward", gravity=6.0,
                        shape=sphere(1.0, True)),
            sprite(tex("shock"), 0.7, [[0, 1.0], [1, 20.0]], TIDE_FILM, alpha=[[0, 1], [1, 0]], glow_power=2.4),
        ], "distortions": [distortion("ring_wave", [[0, 1.0], [1, 16.0]], [[0, 0.45], [1, 0]], 0.8, width=1.6)]},
        "judgment_rings": {"emitters": [
            sprite(tex("tilt_ring"), 0.7, [[0, 2.0], [1, 12.0 - 2.0 * index]], TIDE_FILM if index != 1 else RAINBOW,
                   alpha=[[0, 1], [1, 0]], spin=(-40, 40), delay=0.08 * index, glow_power=2.4)
            for index in range(3)
        ] + [
            sprite("ring", 0.6, [[0, 1.0], [1, 14.0]], RAINBOW, alpha=[[0, 0.8], [1, 0]], delay=0.05,
                   glow_power=2.0),
        ]},
        "judgment_eruption": {"emitters": [
            jet(14, (14.0, 22.0), TIDE_WATER, life=(1.4, 1.9), width=0.35, length=24, direction="outward",
                gravity=14.0, shape=tide_area(1.5, 50.0)),
            water_drops(70, (8.0, 16.0), size=0.16, life=(1.2, 1.8), direction=[0, 1, 0], spread=60,
                        gravity=12.0, shape=tide_area(1.5), collide=True),
            sprite(tex("crest"), (0.7, 1.0), [[0, 1.5], [0.4, 3.5], [1, 4.0]], TIDE_WATER, count=6,
                   material="translucent", alpha=[[0, 0.9], [1, 0]], shape={"type": "ring", "radius": 1.0,
                                                                              "axis": [0, 1, 0]},
                   speed=(6.0, 9.0), direction="outward", drag=2.0),
        ]},
        "judgment_foam": {"emitters": [
            pearl_foam(26, size=5.0, life=(2.5, 4.0), speed=(2.0, 6.0), shape=sphere(3.5), drag=1.2),
            sprite(tex("foam"), (2.0, 3.0), [[0, 0.3], [1, 0.5]], PEARL_FOAM, count=40, material="translucent",
                   shape=sphere(4.0), speed=(1.0, 4.0), direction=[0, 1, 0], spread=60, gravity=-0.3, drag=1.0,
                   alpha=[[0, 0.9], [0.7, 0.7], [1, 0]], spin=(-60, 60)),
        ]},
        "judgment_bubbles": {"emitters": [
            bubbles(60, (3.0, 14.0), size=0.2, life=(1.5, 3.0), direction="random", spread=0, drag=1.8,
                    gravity=-0.6, colour="#BFFAF6", film=TIDE_FILM_THICKNESS),
            sprite("bubble", (2.0, 3.0), [[0, 0.2], [0.2, 0.5], [1, 0.45]], "#BFFAF6", count=24, kind="bubble",
                   speed=(4.0, 10.0), direction="random", drag=1.6, gravity=-0.4, film=TIDE_FILM_THICKNESS),
            sprite("bubble", (2.5, 3.5), [[0, 0.4], [0.2, 1.1], [1, 1.0]], "#BFFAF6", count=8, kind="bubble",
                   speed=(2.0, 5.0), direction="random", drag=1.2, gravity=-0.3, film=TIDE_FILM_THICKNESS),
        ]},
        "judgment_shards": {"emitters": [
            sprite(tex("shard"), (1.0, 1.6), [[0, 0.8], [1, 0.4]], TIDE_FILM, count=30, material="translucent",
                   shape=sphere(2.0, True), speed=(10.0, 18.0), direction="outward", gravity=8.0, drag=0.8,
                   spin=(-360, 360), collide=True, bounce=0.3, alpha=[[0, 0.95], [0.75, 0.85], [1, 0]]),
            sprite(tex("segment"), (1.2, 1.8), [[0, 1.6], [1, 1.0]], [[0, "#FFFFFF"], [0.4, "#B8FFF8"],
                                                                         [1, TIDE_VIOLET]], count=10,
                   shape=sphere(2.5, True), speed=(8.0, 14.0), direction="outward", gravity=8.0, drag=0.8,
                   spin=(-240, 240), collide=True, bounce=0.3, alpha=[[0, 0.9], [0.75, 0.8], [1, 0]],
                   glow_power=2.0),
        ]},
        "judgment_spirals": {"emitters": [
            jet(6, (6.0, 9.0), TIDE_WATER, life=1.2, width=0.3, length=28, direction=[0, 1, 0],
                orbit=(2.5, 300), drag=0.5),
            jet(4, (4.0, 6.0), [[0, "#FFFFFF"], [0.5, "#B49CFF"], [1, TIDE_VIOLET]], life=1.4, width=0.22,
                length=28, direction=[0, 1, 0], orbit=(4.0, -220), drag=0.5, delay=0.1),
        ]},
        "judgment_wave": {"emitters": [
            pearl_foam(30, size=2.4, life=(1.6, 2.4), speed=(14.0, 18.0),
                       shape={"type": "ring", "radius": 1.0, "axis": [0, 1, 0]}, drag=1.6, gravity=0.0),
            water_drops(40, (14.0, 18.0), size=0.14, life=(0.8, 1.2), direction="outward", gravity=4.0,
                        shape={"type": "ring", "radius": 1.0, "axis": [0, 1, 0]}),
        ], "distortions": [distortion("ring_wave", [[0, 1.0], [1, 20.0]], [[0, 0.35], [1, 0]], 0.9, width=2.0)]},
        "split_burst": {"emitters": [
            sprite(tex("tilt_ring"), 0.35, [[0, 0.5], [1, 3.0]], TIDE_FILM, count=3, alpha=[[0, 1], [1, 0]],
                   shape=sphere(1.5, True), spin=(-40, 40), glow_power=2.2),
            bubbles(24, (6.0, 12.0), size=0.18, life=(0.8, 1.4), direction="random", spread=0, drag=2.0,
                    colour="#BFFAF6", film=TIDE_FILM_THICKNESS),
            pearl_foam(8, size=1.8, life=(1.0, 1.6), speed=(4.0, 8.0), direction="random", drag=2.0),
            sprite("spark", (0.3, 0.6), [[0, 0.14], [1, 0]], TIDE_FILM, count=20, speed=(6.0, 12.0),
                   direction="random", drag=2.5, glow_power=2.4),
        ]},
    }


def _tide_after() -> dict[str, Effect]:
    pool = 5.0
    return {
        "residue_pools": {"emitters": [
            sprite("spark", (0.3, 0.6), [[0, 0.1], [1, 0]], RAINBOW, rate=8, duration=2.5, shape=tide_area(pool),
                   speed=(0.1, 0.3), direction="outward", glow_power=2.4),
            sprite("soft", (2.0, 2.5), [[0, 0.8], [1, 1.2]], TIDE_FILM, count=10, material="translucent",
                   shape=tide_area(pool), alpha=[[0, 0], [0.3, 0.3], [0.8, 0.3], [1, 0]]),
            with_pop(sprite("bubble", (2.0, 3.0), [[0, 0.05], [0.3, 0.16], [1, 0.12]], "#BFFAF6", kind="bubble",
                            rate=6, duration=2.5, shape=tide_area(pool), speed=(0.2, 0.6), direction="outward",
                            gravity=-0.3, drag=0.8, film=TIDE_FILM_THICKNESS)),
            sprite(tex("foam"), (3.0, 4.0), [[0, 0.3], [1, 0.45]], PEARL_FOAM, count=16, material="translucent",
                   shape=tide_area(pool), speed=(0.05, 0.2), direction="random", gravity=0.3,
                   alpha=[[0, 0.8], [0.7, 0.6], [1, 0]], spin=(-30, 30)),
        ]},
        "residue_streams": {"emitters": [
            jet(4, (1.5, 2.5), TIDE_WATER, life=2.0, width=0.18, length=24, direction="outward",
                shape={"type": "ring", "radius": 1.0, "axis": [0, 1, 0]}, drag=0.5, alpha=0.5),
            sprite("soft", 2.0, [[0, 5.0], [1, 6.0]], TIDE_TEAL, alpha=[[0, 0.3], [1, 0]], glow_power=1.8),
        ]},
    }


def _tide_bubbles() -> dict[str, Effect]:
    return {
        "bubble_core": {"emitters": [
            water_drops(0, (0.0, 0.0), size=0.07, life=(0.3, 0.45), gravity=0.0, orbit=(0.2, 900), rate=16,
                        colour=TIDE_FILM),
            sprite("soft", 0.3, [[0, 0.3], [1, 0.22]], TIDE_TEAL, alpha=[[0, 0.5], [1, 0]], glow_power=2.0,
                   rate=6, follow=True),
        ]},
        "bubble_contact": {"emitters": [
            water_drops(8, (2.0, 5.0), size=0.09, life=(0.4, 0.7), spread=70, gravity=9.0),
            sprite("ring", 0.22, [[0, 0.2], [1, 1.2]], TIDE_TEAL, alpha=[[0, 0.9], [1, 0]], glow_power=2.0),
        ]},
        "bubble_burst": {"emitters": [
            sprite(tex("flare"), 0.16, [[0, 0.4], [0.3, 1.8], [1, 1.0]], "#E8FFFC", alpha=[[0, 1], [1, 0]],
                   glow_power=2.8),
            sprite("bubble", 0.25, [[0, 1.0], [1, 3.0]], "#BFFAF6", kind="shell", alpha=[[0, 0.5], [1, 0]],
                   film=TIDE_FILM_THICKNESS),
            sprite(tex("tilt_ring"), 0.45, [[0, 0.4], [1, 4.0]], TIDE_FILM, alpha=[[0, 1], [1, 0]],
                   spin=(-40, 40), glow_power=2.2),
            bubbles(18, (2.0, 6.0), size=0.12, life=(0.8, 1.4), direction="random", spread=0, colour="#BFFAF6",
                    film=TIDE_FILM_THICKNESS),
            water_drops(18, (4.0, 8.0), size=0.1, life=(0.5, 0.9), direction="random", gravity=10.0),
            pearl_foam(6, size=1.4, life=(0.9, 1.4), speed=(1.0, 3.0), direction="random", drag=2.0),
            jet(3, (8.0, 12.0), TIDE_WATER, life=0.7, width=0.16, length=14, direction=[0, 1, 0], spread=35,
                gravity=12.0),
        ], "flash": flash([[0, "#E0FFFFFF"], [0.4, argb(TIDE_TEAL, 160)], [1, argb(TIDE_VIOLET, 0)]],
                          [[0, 0.8], [1, 2.6]], duration=0.18, glow_power=2.8),
            "distortions": [distortion("ring_wave", [[0, 0.4], [1, 5.0]], [[0, 0.28], [1, 0]], 0.4, width=0.9)],
            "shake": {"strength": 0.15, "radius": 12, "duration": 0.3}},
        "bubble_split": {"emitters": [
            sprite("ring", 0.2, [[0, 0.2], [1, 1.4]], TIDE_FILM, alpha=[[0, 1], [1, 0]], glow_power=2.2),
            bubbles(6, (2.0, 4.0), size=0.08, life=(0.5, 0.9), direction="random", spread=0, colour="#BFFAF6",
                    film=TIDE_FILM_THICKNESS, pop=False),
        ]},
        "bubble_residue": {"emitters": [
            sprite("spark", (0.3, 0.6), [[0, 0.08], [1, 0]], RAINBOW, rate=5, duration=1.5, shape=tide_area(2.0),
                   speed=(0.1, 0.3), direction="outward", glow_power=2.2),
            sprite(tex("foam"), (2.0, 3.0), [[0, 0.25], [1, 0.35]], PEARL_FOAM, count=5, material="translucent",
                   shape=tide_area(2.0), speed=(0.05, 0.2), direction="random", gravity=0.3,
                   alpha=[[0, 0.75], [1, 0]]),
        ]},
        "mini_contact": {"emitters": [
            water_drops(4, (1.5, 3.0), size=0.06, life=(0.3, 0.5), spread=70, gravity=9.0),
        ]},
        "mini_pop": {"emitters": [
            sprite("ring", 0.18, [[0, 0.1], [1, 0.7]], TIDE_FILM, alpha=[[0, 1], [1, 0]], glow_power=2.4),
            water_drops(5, (1.5, 3.5), size=0.06, life=(0.3, 0.6), direction="random", gravity=9.0),
            bubbles(2, (0.3, 0.8), size=0.05, life=(0.8, 1.4), direction=[0, 1, 0], spread=40, colour="#BFFAF6",
                    gravity=-0.5, film=TIDE_FILM_THICKNESS, pop=False),
            sprite("spark", 0.4, [[0, 0.07], [1, 0]], RAINBOW, count=2, speed=(0.3, 0.8), direction="random",
                   glow_power=2.4),
        ]},
        "mini_glint": {"emitters": [
            sprite("spark", (0.3, 0.5), [[0, 0.06], [1, 0]], RAINBOW, rate=3, duration=1.0, shape=tide_area(0.8),
                   speed=(0.05, 0.2), direction="outward", glow_power=2.2),
        ]},
        "arrow_release": {"emitters": [
            jet(3, (14.0, 18.0), TIDE_WATER, life=0.2, width=0.06, length=8, spread=8),
            water_drops(10, (3.0, 6.0), size=0.06, life=(0.3, 0.5), spread=30, speed_over_life=BACK,
                        gravity=5.0),
            sprite("ring", 0.2, [[0, 0.1], [1, 0.9]], TIDE_TEAL, alpha=[[0, 0.9], [1, 0]], glow_power=2.0),
        ]},
        "arrow_splash": {"emitters": [
            sprite(tex("crest"), 0.4, [[0, 0.4], [0.4, 1.0], [1, 1.2]], TIDE_WATER, material="translucent",
                   alpha=[[0, 0.9], [1, 0]]),
            water_drops(14, (2.5, 6.0), size=0.09, life=(0.5, 0.8), spread=70, gravity=10.0, collide=True),
            bubbles(6, (1.0, 2.5), size=0.08, direction="random", spread=0, colour="#BFFAF6",
                    film=TIDE_FILM_THICKNESS),
        ]},
    }


def tide_effects() -> dict[str, Effect]:
    """The Divine Tidebreaker's effects by name under ``fx/ranger/vfx`` (``tide/<name>``)."""
    effects: dict[str, Effect] = {}
    for part in (_tide_charge, _tide_release, _tide_judgment, _tide_after, _tide_bubbles):
        for name, effect in part().items():
            effects[f"tide/{name}"] = effect
    return effects


def tcue(at: float, name: str, **keys) -> Cue:
    """A cue playing one of the Tidebreaker's effects (``tide/<name>``)."""
    return cue(at, f"tide/{name}", **keys)


def tide_sound(name: str, at: float = 0.0, **keys) -> Cue:
    """A cue playing one of the Tidebreaker's sounds (``ranger.vfx.special.tide_<name>``)."""
    return special_sound(f"tide_{name}", at, **keys)


def _tide_charge_ticks() -> list[Cue]:
    """The charge's water ticks at the arrow's tip: four steps, each quicker, higher and louder."""
    cues = []
    starts = (0.0, 0.3, 0.6, 0.85)
    for index, start in enumerate(starts):
        end = starts[index + 1] if index + 1 < len(starts) else 1.0
        gap = max(0.05, (0.17 - 0.03 * index) * TIDE_CHARGE_SECONDS / 1.4)
        times = max(1, int((end - start) * TIDE_CHARGE_SECONDS / gap))
        cues.append(tide_sound("charge", start * TIDE_CHARGE_SECONDS, volume=0.35 + 0.08 * index,
                               pitch=0.85 + 0.12 * index, repeat=(gap, times)))
    for item in cues:
        item["follow"] = "muzzle"
    return cues


def tide_draw_phases() -> dict[str, list[Cue]]:
    """The draw of the bow, whatever it looses: the ocean awakening round the arrow's tip, drops circling, bubbles
    drawn in, thin jets spiralling, foam gathering and rainbow lines to the core through the charge, then the
    straining mass of a full draw. (The water flame licking out of the spear is drawn in code, ``TidebreakerDrawFx``;
    these are the particles and sounds under it.) The bow plays its own profile's draw, so both its profiles carry
    these."""
    awaken_sound = tide_sound("awaken", volume=0.7)
    awaken_sound["follow"] = "muzzle"
    full_sound = tide_sound("full", volume=0.7)
    full_sound["follow"] = "muzzle"
    return {
        "prepare": [tcue(0.0, "awaken", follow="muzzle"), awaken_sound],
        "charge": [
            tcue(0.0, "charge_swirl", follow="muzzle", scale_by="charge", repeat=(0.2, 8)),
            tcue(0.1, "charge_gather", follow="muzzle", scale_by="charge", repeat=(0.3, 6)),
            tcue(0.3, "charge_lines", follow="muzzle", repeat=(0.25, 6), quality="medium"),
            cue(TIDE_CHARGE_SECONDS * 0.5, "charge_distort", follow="muzzle", quality="high"),
        ] + _tide_charge_ticks(),
        "charge_full": [
            tcue(0.0, "full_flare", follow="muzzle"),
            full_sound,
            tcue(0.1, "full_mass", follow="muzzle", repeat=(0.3, round(TIDE_HOLD_SECONDS / 0.3))),
        ],
    }


def tide_ctx(rank_ctx: Ctx, *, size: float = 1.0, charged: bool = False) -> Ctx:
    """The Tidebreaker's context for one of its looks: its palette and tidal style at its rarity."""
    return replace(rank_ctx, palette=dict(TIDE_PALETTE), style=STYLES["tidal"], size=size, charged=charged)


def _tide_file(base_name: str, full: Json, full_bases: dict[str, Json], profile_id: str) -> Json:
    """A Tidebreaker profile as written: what it says over its base, checked to merge into what was described."""
    written = {"extends": f"base/{base_name}", **diff(full, full_bases[base_name])}
    written["palette"] = dict(full["palette"])
    if merge(full_bases[base_name], {key: value for key, value in written.items() if key != "extends"}) != full:
        raise VfxError(f"{profile_id} does not merge into its description")
    return written


def tide_arrow(ctx: Ctx, full_bases: dict[str, Json]) -> Json:
    """The water arrow of a plain draw: the arrow's language at Supreme in the sea's colours, the ocean's draw
    (``tide_draw_phases``: the bow's draw plays this profile), a jet of water at the release with drops flung back,
    a curling splash where it lands."""
    full = build_profile(ARCHETYPES["arrow"], ctx)
    phases = full["phases"]
    phases.update(tide_draw_phases())
    phases["release"].append(tcue(0.02, "arrow_release", follow="muzzle"))
    for target in ("entity", "block", "liquid"):
        phases["impact"][target].append(tcue(0.0, "arrow_splash"))
        phases["impact"][target].append(tide_sound("arrow", 0.0, volume=0.8))
    phases["impact"]["boss"] = boss_cues(phases["impact"]["entity"])
    return _tide_file("arrow", full, full_bases, TIDE_WEAPON)


def tide_spear(ctx: Ctx, full_bases: dict[str, Json]) -> Json:
    """The Tidebreaker Spear (a full draw). The ocean awakens round the arrow's tip as the string is drawn - drops
    circling, bubbles drawn in, thin jets spiralling, foam gathering, rainbow lines to the core in the grip - then
    the arrow strains as a dense unstable mass; the release lashes out a pressure wave and flings water back; the
    spear flies as an ocean missile wrapped in a turning vortex; where it lands the Ocean's Judgment bursts, the
    large bubbles tear out of the foam, and the soaked ground glints, bubbles and settles."""
    full = build_profile(ARCHETYPES["harpoon"], ctx)
    full["model"] = {"scale": full["model"].get("scale", 1.0), "wobble": 0.03, "wobble_hertz": 4.0, "spin": 180}
    full["shells"] = [
        shell_spec(1.0, "iridescent", alpha=0.15, wobble=0.2, hertz=1.6, spin=-180),
        shell_spec(0.7, "iridescent", alpha=0.3, wobble=0.15, hertz=3.0, spin=240),
        shell_spec(0.42, "emissive", colour="glow", alpha=0.35, pulse=0.2, hertz=6.0),
        shell_spec(0.2, "emissive", colour="core", alpha=0.8, pulse=0.25, hertz=9.0, spin=720),
    ]
    full["trail"] = {"length": 2.4, "layers": [
        layer("core", width=taper(0.22, 0.03), colour="core", fade=0.6, material="emissive"),
        layer("sheath", width=taper(1.2, 0.1, 0.9), colour="shell", alpha=0.55, fade=1.0, material="additive"),
        layer("bands", width=0.06, colour="glow", alpha=0.9, fade=0.7, count=3, radius=0.6, twist=1080),
        layer("bands", width=0.05, colour="accent", alpha=0.85, fade=0.6, count=2, radius=0.9, twist=-720),
        layer("sheath", width=taper(1.6, 0.6), colour="deep", alpha=0.3, fade=1.6, material="translucent",
              quality="medium"),
        layer("bands", width=0.035, colour=RAINBOW_TINT, alpha=0.85, fade=0.8, count=2, radius=1.1, twist=540,
              quality="medium"),
        layer("sheath", width=taper(0.9, 1.4), colour="foam", alpha=0.35, fade=1.4, material="translucent",
              quality="high"),
        layer("afterimage", colour="rim", alpha=0.4, fade=0.3, every=0.04, quality="high"),
    ], "emitters": [
        tcue(0.0, "spear_wake"),
        tcue(0.0, "spear_vortex", quality="medium"),
        cue(0.0, "trail_rainbow", quality="high"),
    ]}
    phases = full["phases"]
    phases.update(tide_draw_phases())
    phases["release"] = [
        tcue(0.0, "release_blast", follow="muzzle"),
        tide_sound("release", volume=1.3),
    ]
    phases["release"][1]["follow"] = "muzzle"
    phases["flight"] = [
        tide_sound("flight", 0.05, volume=0.9, repeat=(0.9, 4)),
        tcue(0.1, "flight_pulse", follow="projectile", repeat=(0.2, 15), quality="medium"),
    ]
    phases["flight"][0]["follow"] = "projectile"
    contact = [tcue(0.0, "impact_contact")]
    phases["impact"] = {"entity": contact, "block": [dict(item) for item in contact],
                        "liquid": [dict(item) for item in contact], "boss": boss_cues(contact)}
    phases["explode"] = [
        tcue(0.0, "judgment_flash"),
        tide_sound("judgment", volume=1.5),
        tcue(0.02, "judgment_sphere"),
        tcue(0.03, "judgment_shards"),
        tcue(0.05, "judgment_eruption"),
        tcue(0.06, "judgment_rings", quality="medium"),
        tcue(0.08, "judgment_spirals", quality="medium"),
        tcue(0.1, "judgment_bubbles"),
        tcue(0.12, "judgment_foam"),
        tcue(0.15, "judgment_wave", quality="medium"),
        cue(0.2, "impact_rainbow", scale=2.0, quality="high"),
    ]
    phases["split"] = [
        tcue(0.25, "split_burst"),
        tide_sound("scatter", 0.25, volume=1.0),
    ]
    phases["residue"] = [
        tcue(1.0, "residue_pools", repeat=(2.5, 2)),
        tide_sound("settle", 1.2, volume=0.8),
        tcue(1.2, "residue_streams", quality="medium"),
        cue(0.9, "residue_glow", tint="glow", scale=2.0, quality="high"),
    ]
    full["palette"] = dict(TIDE_PALETTE)
    return _tide_file("harpoon", full, full_bases, f"{TIDE_WEAPON}_charged")


def tide_giant_bubble(ctx: Ctx, full_bases: dict[str, Json]) -> Json:
    """One of the six large bubbles the spear throws out: a small water core spinning inside its film, a film
    trail; it bursts as a small Judgment (a flash, its own shock ring and tilted rainbow ring, bubbles, spray,
    foam, a little eruption) and splits again."""
    full = build_profile(ARCHETYPES["giant_bubble"], ctx)
    full["trail"]["emitters"] = [tcue(0.0, "bubble_core"), cue(0.0, "style/tidal_trail", quality="medium")]
    phases = full["phases"]
    phases["flight"] = []
    contact = [tcue(0.0, "bubble_contact")]
    phases["impact"] = {"entity": contact, "block": [dict(item) for item in contact],
                        "liquid": [dict(item) for item in contact], "boss": boss_cues(contact)}
    phases["explode"] = [
        tcue(0.0, "bubble_burst"),
        tide_sound("burst", volume=1.0),
    ]
    phases["split"] = [
        tcue(0.05, "bubble_split"),
        tide_sound("scatter", 0.05, volume=0.6, pitch=1.35),
    ]
    phases["residue"] = [tcue(0.5, "bubble_residue", quality="medium")]
    return _tide_file("giant_bubble", full, full_bases, f"{TIDE_WEAPON}/giant_bubble")


def tide_mini_bubble(ctx: Ctx, full_bases: dict[str, Json]) -> Json:
    """The last, small bubbles: a short trail, a small pop with a splash, a glint of the puddle it leaves."""
    full = build_profile(ARCHETYPES["bubble"], ctx)
    full["trail"] = {"length": 0.35, "layers": [
        layer("core", width=taper(0.06, 0.01), colour="core", fade=0.2, material="emissive"),
        layer("bands", width=0.025, colour=RAINBOW_TINT, alpha=0.9, fade=0.25, count=1, radius=0.08, twist=1440),
    ], "emitters": []}
    phases = full["phases"]
    phases["flight"] = []
    contact = [tcue(0.0, "mini_contact")]
    phases["impact"] = {"entity": contact, "block": [dict(item) for item in contact],
                        "liquid": [dict(item) for item in contact], "boss": boss_cues(contact)}
    phases["explode"] = [
        tcue(0.0, "mini_pop"),
        tide_sound("pop", volume=0.45),
    ]
    phases["split"] = []
    phases["residue"] = [tcue(0.3, "mini_glint", quality="medium")]
    return _tide_file("bubble", full, full_bases, f"{TIDE_WEAPON}/mini_bubble")


def tide_profiles(info: WeaponInfo, full_bases: dict[str, Json]) -> dict[str, Json]:
    """The Divine Tidebreaker's profiles by id: its water arrow, its spear and the spear's two bubble looks."""
    arrow_ctx = tide_ctx(weapon_ctx(info, ARCHETYPES["arrow"], charged=False))
    spear_ctx = tide_ctx(weapon_ctx(info, ARCHETYPES["harpoon"], charged=True), charged=True)
    bubble_ctx = tide_ctx(weapon_ctx(info, ARCHETYPES["giant_bubble"], charged=False))
    return {
        TIDE_WEAPON: tide_arrow(arrow_ctx, full_bases),
        f"{TIDE_WEAPON}_charged": tide_spear(spear_ctx, full_bases),
        f"{TIDE_WEAPON}/giant_bubble": tide_giant_bubble(bubble_ctx, full_bases),
        f"{TIDE_WEAPON}/mini_bubble": tide_mini_bubble(replace(bubble_ctx, size=0.7, rank=MINI_RANK), full_bases),
    }


# ===============================================================================================================
# Sounds: the phase sounds of eight characters and the archetype sounds, synthesized like generate_ranger_sounds.
# ===============================================================================================================

SOUND_CHARACTERS = ("bubble", "frost", "fire", "space", "portal", "electric", "living", "radiant")
SOUND_KINDS = ("prepare", "charge", "charge_full", "form", "release", "flight", "impact", "explode", "residue")
SHARED_SOUNDS = ("lock", "pierce", "ricochet", "split", "transform", "squeeze")
IMPACT_TAKES = {"portal": 3}
"""How many takes an impact has (one is picked at random each time): portal attacks strike with several different
sounds; every other character has two."""

SUBTITLES = {
    "prepare": ("Weapon gathers energy", "Оружие набирает энергию"),
    "charge": ("Charge builds", "Заряд нарастает"),
    "charge_full": ("Fully charged", "Полный заряд"),
    "form": ("Projectile forms", "Снаряд формируется"),
    "release": ("Energy released", "Выброс энергии"),
    "flight": ("Projectile hums past", "Гул снаряда в полёте"),
    "impact": ("Projectile strikes", "Удар снаряда"),
    "explode": ("Energy bursts", "Взрыв энергии"),
    "residue": ("Residual energy fades", "Остаточная энергия затухает"),
    "lock": ("Target locked", "Цель захвачена"),
    "pierce": ("Projectile pierces", "Снаряд пробивает цель"),
    "ricochet": ("Projectile ricochets", "Снаряд рикошетит"),
    "split": ("Projectile splits", "Снаряд разделяется"),
    "transform": ("Projectile comes alive", "Снаряд оживает"),
    "squeeze": ("Bubble shell squeezes", "Оболочка пузыря сжимается"),
}
"""Subtitles by sound kind (``subtitles.bubblegun.ranger.vfx.<kind>``), English and Russian."""


def sound_events() -> dict[str, tuple[str, int]]:
    """Every sound event (without the namespace) with its subtitle kind and its number of takes."""
    events: dict[str, tuple[str, int]] = {}
    for character in SOUND_CHARACTERS:
        for kind in SOUND_KINDS:
            takes = IMPACT_TAKES.get(character, 2) if kind == "impact" else 1
            events[f"{SOUND_PREFIX}.{character}.{kind}"] = (kind, takes)
    for name in SHARED_SOUNDS:
        events[f"{SOUND_PREFIX}.{name}"] = (name, 1)
    for name, (takes, _english, _russian) in SPECIAL_SOUNDS.items():
        events[f"{SPECIAL_SOUND}.{name}"] = (f"special.{name}", takes)
    return events


def subtitle_texts() -> dict[str, tuple[str, str]]:
    """Every subtitle kind (``subtitles.bubblegun.ranger.vfx.<kind>``) with its English and Russian text."""
    texts = dict(SUBTITLES)
    for name, (_takes, english, russian) in SPECIAL_SOUNDS.items():
        texts[f"special.{name}"] = (english, russian)
    return texts


def sound_files(event: str, takes: int) -> list[str]:
    """The files of an event under ``sounds/`` (without ``.ogg``)."""
    path = event.replace(".", "/")
    return [path] if takes == 1 else [f"{path}_{take}" for take in range(1, takes + 1)]


def synthesize(event: str, take: int):
    """The signal of one take of an event (seeded by its id and take, so it only changes when the synthesis
    does)."""
    import numpy as np  # noqa: PLC0415 - only the sound step needs numpy

    import ranger_vfx_sounds  # noqa: PLC0415
    rng = np.random.default_rng(zlib.crc32(f"{event}#{take}".encode("utf-8")))
    parts = event.split(".")
    if len(parts) == 3:
        return ranger_vfx_sounds.shared(parts[2], rng)
    if parts[2] == "special":
        return ranger_vfx_sounds.special(parts[3], rng, take)
    return ranger_vfx_sounds.phase(parts[2], parts[3], rng, take)


def write_sounds(assets: Path, force: bool) -> int:
    """Write the missing (or, with ``force``, every) Ogg file and the events' sounds.json entries and subtitles.

    Returns:
        how many files were written.

    Raises:
        OSError: if ffmpeg is missing or a file cannot be written.
        ValueError: if a synthesis produced no usable signal.
    """
    import numpy as np  # noqa: PLC0415

    from generate_sounds import write_ogg  # noqa: PLC0415
    written = 0
    for event, (_kind, takes) in sound_events().items():
        for take, name in enumerate(sound_files(event, takes), start=1):
            path = assets / "sounds" / f"{name}.ogg"
            if path.exists() and not force:
                continue
            signal = synthesize(event, take)
            if len(signal) == 0 or not np.all(np.isfinite(signal)):
                raise ValueError(f"{event} take {take}: the synthesis produced no usable signal")
            write_ogg(path, signal)
            written += 1
    update_sounds_json(assets / "sounds.json")
    update_languages(assets / "lang")
    return written


def update_sounds_json(path: Path) -> None:
    """Add (or replace) the VFX sound events in sounds.json, keeping every other entry."""
    data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    for event, (kind, takes) in sound_events().items():
        data[event] = {
            "subtitle": f"subtitles.{MOD_ID}.{SOUND_PREFIX}.{kind}",
            "sounds": [{"name": f"{MOD_ID}:{name}", "stream": False} for name in sound_files(event, takes)],
        }
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def update_languages(folder: Path) -> None:
    """Add (or replace) the VFX subtitles in every language file, keeping the rest."""
    for index, language in enumerate(LANGUAGES):
        path = folder / f"{language}.json"
        data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
        for kind, translations in subtitle_texts().items():
            data[f"subtitles.{MOD_ID}.{SOUND_PREFIX}.{kind}"] = translations[index]
        path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def check_sounds(assets: Path) -> list[str]:
    """What is missing of the sounds: files, sounds.json entries and subtitles."""
    problems = []
    data = json.loads((assets / "sounds.json").read_text(encoding="utf-8"))
    for event, (kind, takes) in sound_events().items():
        if event not in data:
            problems.append(f"sounds.json lacks {event}")
        for name in sound_files(event, takes):
            if not (assets / "sounds" / f"{name}.ogg").is_file():
                problems.append(f"missing sounds/{name}.ogg")
    for language in LANGUAGES:
        texts = json.loads((assets / "lang" / f"{language}.json").read_text(encoding="utf-8"))
        for kind in subtitle_texts():
            if f"subtitles.{MOD_ID}.{SOUND_PREFIX}.{kind}" not in texts:
                problems.append(f"{language} lacks the subtitle of {kind}")
    return problems


# ===============================================================================================================
# Output
# ===============================================================================================================

INLINE_WIDTH = 150
"""Objects and lists that fit in this many characters (indentation included) are written on one line, so that a
cue, a layer or a shell reads as one line."""


def _is_leaf(value) -> bool:
    """Whether a value is one record (a cue, a layer, a shell, a palette): an object of numbers, strings, number
    lists and small objects of those, but no records of its own."""
    def simple(item) -> bool:
        if isinstance(item, list):
            return all(not isinstance(element, dict) and (not isinstance(element, list) or all(
                not isinstance(inner, (dict, list)) for inner in element)) for element in item)
        if isinstance(item, dict):
            return all(not isinstance(inner, (dict, list)) for inner in item.values())
        return True
    return isinstance(value, dict) and all(simple(item) for item in value.values())


def tidy(value):
    """A copy with every fractional number rounded to four decimals (no floating-point noise in the files)."""
    if isinstance(value, dict):
        return {key: tidy(item) for key, item in value.items()}
    if isinstance(value, list):
        return [tidy(item) for item in value]
    if isinstance(value, float):
        return round(value, 4)
    return value


def render(value, indent: int = 0) -> str:
    """JSON text: two-space indentation, every record (``_is_leaf``) on one line, and any other object or list
    that fits in ``INLINE_WIDTH`` on one line too."""
    value = tidy(value)
    inline = json.dumps(value, ensure_ascii=False, separators=(", ", ": "))
    if not isinstance(value, (dict, list)) or _is_leaf(value) or len(inline) + indent <= INLINE_WIDTH:
        return inline
    pad = " " * (indent + 2)
    if isinstance(value, dict):
        items = [f"{pad}{json.dumps(key, ensure_ascii=False)}: {render(item, indent + 2)}"
                 for key, item in value.items()]
        return "{\n" + ",\n".join(items) + "\n" + " " * indent + "}"
    items = [pad + render(item, indent + 2) for item in value]
    return "[\n" + ",\n".join(items) + "\n" + " " * indent + "]"


def existing_effects(resources: Path) -> set[str]:
    """The ids of every effect file already shipped (``ranger/pop`` ...), for chained ``on_death`` effects."""
    folder = resources / "assets" / MOD_ID / "fx"
    if not folder.exists():
        return set()
    return {path.relative_to(folder).with_suffix("").as_posix() for path in folder.rglob("*.json")}


def registered_sounds(resources: Path) -> set[str]:
    """The sound events other tools already registered in sounds.json (``tide.bow.leviathan_form``, written by
    ``tools/tide_sounds.py``), so profiles may cue them; a missing or broken file registers nothing."""
    path = resources / "assets" / MOD_ID / "sounds.json"
    if not path.exists():
        return set()
    try:
        events = json.loads(path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as error:
        print(f"warning: {path} is not valid JSON ({error}); only this tool's sounds can be cued", file=sys.stderr)
        return set()
    return set(events) if isinstance(events, dict) else set()


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Write the ranger's projectile VFX profiles, effects, sprites "
                                                 "and phase sounds.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    parser.add_argument("--check", action="store_true",
                        help="only check that the files on disk are up to date (writes nothing)")
    parser.add_argument("--force", action="store_true", help="rewrite every sound, even those already there")
    parser.add_argument("--skip-sounds", action="store_true", help="leave the sounds alone (no numpy or ffmpeg)")
    return parser.parse_args(argv)


def _outputs(resources: Path) -> tuple[dict[Path, str], dict[Path, Image.Image]]:
    assets = resources / "assets" / MOD_ID
    effects = all_effects()
    known = existing_effects(resources) | {f"{FX_FOLDER}/{name}" for name in effects}
    validate_effects(effects, known)
    infos = load_weapon_infos()
    profiles = catalogue_profiles(infos)
    effect_ids = {f"{FX_FOLDER}/{name}" for name in effects} | existing_effects(resources)
    sound_ids = set(sound_events()) | registered_sounds(resources)
    for profile_id in profiles:
        validate_profile(profile_id, resolve(profile_id, profiles), effect_ids, sound_ids)
    texts: dict[Path, str] = {}
    for name, effect in effects.items():
        texts[assets / "fx" / FX_FOLDER / f"{name}.json"] = render(effect) + "\n"
    for profile_id, profile in profiles.items():
        texts[assets / "vfx" / "projectile" / f"{profile_id}.json"] = render(profile) + "\n"
    images: dict[Path, Image.Image] = {}
    sprite_folder = assets / "textures" / "fx" / SPRITE_FOLDER
    for name, draw in SPRITES.items():
        images[sprite_folder / f"{name}.png"] = draw()
        texts[sprite_folder / f"{name}.png.mcmeta"] = json.dumps(SPRITE_MCMETA, indent=2) + "\n"
    return texts, images


FOREIGN_PROFILE_FOLDERS = ("ultimate",)
"""Folders of ``vfx/projectile`` another generator writes (``tools/ultimate_vfx.py``): not this one's to check."""


def _stale(texts: dict[Path, str], images: dict[Path, Image.Image], resources: Path) -> list[str]:
    problems = []
    for path, text in texts.items():
        if not path.exists() or path.read_text(encoding="utf-8") != text:
            problems.append(f"out of date: {path}")
    for path, image in images.items():
        if not path.exists():
            problems.append(f"missing: {path}")
            continue
        with Image.open(path) as shipped:
            if shipped.convert("RGBA").tobytes() != image.tobytes() or shipped.size != image.size:
                problems.append(f"out of date: {path}")
    assets = resources / "assets" / MOD_ID
    expected = set(texts) | set(images)
    foreign = [assets / "vfx" / "projectile" / folder for folder in FOREIGN_PROFILE_FOLDERS]
    for folder in (assets / "fx" / FX_FOLDER, assets / "vfx" / "projectile",
                   assets / "textures" / "fx" / SPRITE_FOLDER):
        if folder.exists():
            for path in folder.rglob("*"):
                if path.is_file() and path not in expected and not any(path.is_relative_to(other)
                                                                        for other in foreign):
                    problems.append(f"not generated: {path}")
    return problems


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    try:
        texts, images = _outputs(args.resources)
    except VfxError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    assets = args.resources / "assets" / MOD_ID
    if args.check:
        problems = _stale(texts, images, args.resources)
        if not args.skip_sounds:
            try:
                problems += check_sounds(assets)
            except (OSError, ValueError) as exc:
                problems.append(f"cannot read the sound files: {exc}")
        for problem in problems:
            print(problem, file=sys.stderr)
        return 1 if problems else 0
    try:
        for path, text in texts.items():
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
        for path, image in images.items():
            path.parent.mkdir(parents=True, exist_ok=True)
            image.save(path)
        written = 0 if args.skip_sounds else write_sounds(assets, args.force)
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    profiles = sum(1 for path in texts if "vfx/projectile" in path.as_posix())
    effects = sum(1 for path in texts if f"fx/{FX_FOLDER}/" in path.as_posix())
    print(f"wrote {profiles} profiles, {effects} effects, {len(images)} sprites"
          + ("" if args.skip_sounds else f", {written} sound files"))
    return 0


if __name__ == "__main__":
    sys.exit(main())
