#!/usr/bin/env python3
"""Synthesize the ranger class's sounds and write them as Ogg Vorbis files plus their entries in ``sounds.json``
(and their subtitles in the language files).

Every weapon has its own set (``bubblegun:ranger.<weapon>.<kind>``, see ``docs/ranger/DESIGN.md`` section 7): the
kinds every weapon has (``fire``, ``fire_charged``, ``reload``, ``equip``, ``empty``, ``mode``, ``inspect``) and those
of its category (bows: ``draw``, ``full``, ``release``, ``whistle``; crossbows: ``cock``, ``load``, ``close``; pistols
and rifles: ``slide``, ``mag_out``, ``mag_in``; sniper rifles: ``bolt``, ``flyby``). A weapon's sounds are built by its
category's synthesizers from its *voice*: a pitch, a weight, a body material (wood, metal, crystal, organic, energy,
dragon) and an element layer (frost chimes, ember crackle, venom gurgle, an electric zap, an abyssal warble, a
celestial bell chord, a dragon's growl, a clock's tick...) with its own random seed, so no two weapons sound alike.
Special ammunition has its own hit and flight sounds (``ranger.ammo.<ammo>.hit`` / ``.fly``), fields their opening
(``ranger.field.<field>``), critters their attack (``ranger.critter.<critter>``), and there are shared
``ranger.hit``, ``ranger.crit`` and ``ranger.explosion`` (the ids ``RangerSounds`` registers).

The synthesis primitives come from ``generate_sounds.py``; the filters here are FFT convolutions so the ~550 files
are made in seconds. Needs numpy and ffmpeg (with libvorbis) on the path.

Usage:
    python3 tools/generate_ranger_sounds.py [--resources DIR] [--only WEAPON_AMMO_OR_KIND] [--force]

Only missing files are written unless ``--force`` is given (or ``--only`` names them): Vorbis files are not
byte-identical between encodings, so rewriting unchanged sounds would only churn the repository.
"""

from __future__ import annotations

import argparse
import json
import sys
import zlib
from dataclasses import dataclass, replace
from pathlib import Path
from typing import Callable

import numpy as np

from generate_sounds import RATE, Signal, at, bell, envelope, finish, noise, sweep, timeline, write_ogg
from ranger_fx import RARITIES, load_weapons

MOD_ID = "bubblegun"
DEFAULT_RESOURCES = Path("src/main/resources")
SOUND_FOLDER = "ranger"
LANGUAGES = ("en_us", "ru_ru")


# ---------------------------------------------------------------------------------------------------------------
# Fast filters and extra pieces
# ---------------------------------------------------------------------------------------------------------------

def _convolve(signal: Signal, kernel: Signal) -> Signal:
    """Linear convolution through the FFT, cut to the signal's length."""
    if len(signal) == 0:
        return signal
    size = 1 << int(np.ceil(np.log2(len(signal) + len(kernel) - 1)))
    out = np.fft.irfft(np.fft.rfft(signal, size) * np.fft.rfft(kernel, size), size)
    return out[:len(signal)]


def lowpass(signal: Signal, cutoff_hz: float) -> Signal:
    """A one-pole low-pass filter (the same response as ``generate_sounds.lowpass``), as an exponential kernel."""
    alpha = 1.0 - np.exp(-2.0 * np.pi * max(cutoff_hz, 1.0) / RATE)
    length = int(min(RATE, max(8.0, np.log(1e-6) / np.log(1.0 - alpha))))
    kernel = alpha * (1.0 - alpha) ** np.arange(length)
    return _convolve(signal, kernel)


def highpass(signal: Signal, cutoff_hz: float) -> Signal:
    """A one-pole high-pass filter."""
    return signal - lowpass(signal, cutoff_hz)


def bandpass(signal: Signal, low_hz: float, high_hz: float) -> Signal:
    """Keep the band between two frequencies."""
    return highpass(lowpass(signal, high_hz), low_hz)


def reverb(signal: Signal, seconds: float, rng: np.random.Generator, wet: float = 0.35) -> Signal:
    """A short room tail: the signal convolved with decaying noise, mixed under the dry signal."""
    t = timeline(seconds)
    impulse = noise(t, rng) * np.exp(-t / (seconds * 0.3))
    tail = _convolve(signal, impulse)
    loudest = float(np.max(np.abs(tail))) or 1.0
    return signal + wet * tail * (float(np.max(np.abs(signal))) / loudest)


def pluck(t: Signal, hz: float, decay: float, brightness: float = 0.5) -> Signal:
    """A plucked string: harmonics decaying faster the higher they are (brightness 0 dull .. 1 bright)."""
    out = np.zeros_like(t)
    for harmonic in range(1, 11):
        weight = (1.0 / harmonic) * (brightness ** (0.35 * (harmonic - 1)))
        out += np.sin(2 * np.pi * hz * harmonic * t) * np.exp(-t * (1.0 + 0.6 * harmonic) / decay) * weight
    return out


def click(rng: np.random.Generator, hz: float, decay: float = 0.012, length: float = 0.05) -> Signal:
    """A small mechanical click: a short metallic tick with a burst of noise."""
    t = timeline(length)
    tick = bell(t, hz, (1.0, 2.31, 3.9), decay, rng)
    snap = highpass(noise(t, rng), 3000.0) * envelope(t, 0.0003, decay * 0.4)
    return tick + 0.6 * snap


def thump(seconds: float, start_hz: float, end_hz: float, decay: float) -> Signal:
    """A falling low body: the weight behind a shot or a mechanism closing."""
    t = timeline(seconds)
    return sweep(t, start_hz, end_hz, 0.5) * envelope(t, 0.002, decay)


def scrape(rng: np.random.Generator, seconds: float, low_hz: float, high_hz: float) -> Signal:
    """Metal or wood sliding on itself: band-passed noise with a rough grain."""
    t = timeline(seconds)
    grain = 0.6 + 0.4 * np.abs(np.sin(2 * np.pi * rng.uniform(25.0, 45.0) * t))
    rise = np.minimum(1.0, t / max(seconds * 0.2, 1e-3))
    fall = np.minimum(1.0, (seconds - t) / max(seconds * 0.3, 1e-3))
    return bandpass(noise(t, rng), low_hz, high_hz) * grain * rise * fall


def crackle(t: Signal, rng: np.random.Generator, density: float, brightness: float = 2500.0) -> Signal:
    """Sparse random snaps (fire, ice, sparks); density is the share of samples that snap."""
    impulses = (rng.uniform(0.0, 1.0, len(t)) < density) * rng.uniform(-1.0, 1.0, len(t))
    return highpass(_convolve(impulses, np.exp(-np.arange(64) / 9.0)), brightness)


def bubble_pop(seconds: float, hz: float, rng: np.random.Generator, wet: float = 0.4) -> Signal:
    """A soap-bubble pop: a short plop gliding down with a wet click."""
    t = timeline(seconds)
    plop = sweep(t, hz * 1.6, hz * 0.6, 0.5) * envelope(t, 0.002, 0.05)
    wetness = highpass(noise(t, rng), 2500.0) * envelope(t, 0.0005, 0.008)
    return plop + wet * wetness


def pops(total: int, rng: np.random.Generator, count: int, low_hz: float, high_hz: float, start: float,
         spread: float, gain: float = 0.5) -> Signal:
    """A handful of pops scattered after ``start`` over ``spread`` seconds."""
    out = np.zeros(total)
    for _ in range(count):
        out += at(bubble_pop(0.12, rng.uniform(low_hz, high_hz), rng), start + rng.uniform(0.0, spread), total) \
            * rng.uniform(0.5, 1.0) * gain
    return out


def whoosh(rng: np.random.Generator, seconds: float, low_hz: float, high_hz: float, attack: float = 0.05,
           glide: float = 1.0) -> Signal:
    """Air rushing past: band-passed noise swelling and fading, its band gliding by ``glide``."""
    t = timeline(seconds)
    first = bandpass(noise(t, rng), low_hz, high_hz)
    second = bandpass(noise(t, rng), low_hz * glide, high_hz * glide)
    mix = np.linspace(0.0, 1.0, len(t))
    return (first * (1.0 - mix) + second * mix) * envelope(t, attack, seconds * 0.4)


def fit(signal: Signal, total: int) -> Signal:
    """The signal cut or padded with silence to ``total`` samples."""
    if len(signal) >= total:
        return signal[:total]
    return np.concatenate([signal, np.zeros(total - len(signal))])


# ---------------------------------------------------------------------------------------------------------------
# Voices
# ---------------------------------------------------------------------------------------------------------------

@dataclass(frozen=True)
class Voice:
    """How one weapon sounds.

    pitch:    multiplies every pitched part (1 = middle; heavy weapons lower)
    weight:   0 (light, short) .. 1 (massive, long tails, more sub)
    material: the body: wood, metal, crystal, organic, energy, dragon
    element:  the element layer on shots and charges (see ``ELEMENTS``)
    shine:    0..1, how much rarity sparkle goes on drawing and inspecting
    rank:     the weapon's rarity, 0 (Common) .. 6 (Supreme), from ``RangerRoster``: shots get louder with it, and
              from Legendary up roll on in a low rumble
    """

    pitch: float
    weight: float
    material: str
    element: str
    shine: float
    rank: int = 0


WEAPONS: dict[str, tuple[str, Voice]] = {
    # Bows
    "bubblewood_bow": ("bow", Voice(1.0, 0.25, "wood", "bubble", 0.0)),
    "serpent_longbow": ("bow", Voice(0.9, 0.35, "wood", "serpent", 0.1)),
    "rainbow_recurve": ("bow", Voice(1.15, 0.3, "crystal", "rainbow", 0.1)),
    "frostfoam_bow": ("bow", Voice(1.1, 0.4, "crystal", "frost", 0.25)),
    "ember_bubble_bow": ("bow", Voice(0.95, 0.45, "metal", "ember", 0.25)),
    "hydra_splitter": ("bow", Voice(0.85, 0.5, "organic", "hydra", 0.45)),
    "abyssal_eclipse_bow": ("bow", Voice(0.8, 0.55, "metal", "abyssal", 0.45)),
    "celestial_starbow": ("bow", Voice(1.25, 0.5, "crystal", "celestial", 0.65)),
    "draconic_annihilator": ("bow", Voice(0.7, 0.85, "dragon", "draconic", 0.85)),
    "bubble_singularity_bow": ("bow", Voice(0.75, 0.9, "energy", "singularity", 1.0)),
    "divine_tidebreaker": ("bow", Voice(0.72, 0.95, "crystal", "tidal", 1.0)),
    # Crossbows
    "foam_repeater": ("crossbow", Voice(1.1, 0.3, "wood", "foam", 0.0)),
    "twinshot_crossbow": ("crossbow", Voice(1.0, 0.4, "metal", "bubble", 0.1)),
    "hydra_crossbow": ("crossbow", Voice(0.9, 0.45, "organic", "hydra", 0.1)),
    "bubble_harpoon": ("crossbow", Voice(0.8, 0.65, "metal", "harpoon", 0.25)),
    "frostbite_launcher": ("crossbow", Voice(1.0, 0.5, "metal", "frost", 0.25)),
    "explosive_foam_crossbow": ("crossbow", Voice(0.85, 0.6, "metal", "explosive", 0.45)),
    "chain_reaper": ("crossbow", Voice(0.8, 0.6, "metal", "chain", 0.45)),
    "phantom_bolt": ("crossbow", Voice(1.1, 0.45, "crystal", "phantom", 0.65)),
    "bubble_beast_launcher": ("crossbow", Voice(0.9, 0.6, "organic", "beast", 0.85)),
    "draconic_cataclysm": ("crossbow", Voice(0.65, 1.0, "dragon", "draconic", 1.0)),
    # Pistols
    "soapshot": ("pistol", Voice(1.2, 0.15, "metal", "bubble", 0.0)),
    "bubble_revolver": ("pistol", Voice(1.05, 0.3, "metal", "revolver", 0.1)),
    "double_trouble": ("pistol", Voice(0.95, 0.45, "metal", "dual", 0.1)),
    "foamstorm": ("pistol", Voice(1.3, 0.15, "metal", "foam", 0.25)),
    "venom_popper": ("pistol", Voice(1.1, 0.25, "organic", "venom", 0.25)),
    "magma_pop": ("pistol", Voice(1.0, 0.35, "metal", "ember", 0.45)),
    "portal_pistol": ("pistol", Voice(1.05, 0.3, "energy", "portal", 0.45)),
    "jellyfish_blaster": ("pistol", Voice(1.15, 0.3, "organic", "jelly", 0.65)),
    "mimic_maw": ("pistol", Voice(0.9, 0.4, "organic", "beast", 0.85)),
    "sovereign_handcannon": ("pistol", Voice(0.8, 0.8, "energy", "sovereign", 1.0)),
    # Rifles
    "bubble_carbine": ("rifle", Voice(1.0, 0.3, "metal", "bubble", 0.0)),
    "foamstorm_ar": ("rifle", Voice(1.05, 0.3, "metal", "foam", 0.1)),
    "serpent_assault_rifle": ("rifle", Voice(0.95, 0.4, "metal", "serpent", 0.1)),
    "frostline": ("rifle", Voice(1.05, 0.4, "crystal", "frost", 0.25)),
    "emberstorm": ("rifle", Voice(0.9, 0.45, "metal", "ember", 0.25)),
    "tri_bubble_rifle": ("rifle", Voice(1.0, 0.45, "metal", "triple", 0.45)),
    "arc_jelly_rifle": ("rifle", Voice(1.1, 0.4, "energy", "electric", 0.45)),
    "hivebreaker": ("rifle", Voice(1.0, 0.45, "organic", "bee", 0.65)),
    "draconic_assault": ("rifle", Voice(0.8, 0.7, "dragon", "draconic", 0.85)),
    "chaotic_bubble_rifle": ("rifle", Voice(0.9, 0.6, "energy", "chaos", 1.0)),
    # Sniper rifles
    "pearlshot": ("sniper", Voice(1.0, 0.6, "metal", "pearl", 0.0)),
    "frostbite_sniper": ("sniper", Voice(0.95, 0.65, "crystal", "frost", 0.1)),
    "venom_longshot": ("sniper", Voice(0.9, 0.65, "organic", "venom", 0.1)),
    "bubble_rail": ("sniper", Voice(1.0, 0.7, "energy", "rail", 0.25)),
    "portal_piercer": ("sniper", Voice(0.95, 0.7, "energy", "portal", 0.25)),
    "celestial_longbow_rifle": ("sniper", Voice(1.05, 0.7, "crystal", "celestial", 0.45)),
    "abyssal_executioner": ("sniper", Voice(0.75, 0.85, "metal", "abyssal", 0.45)),
    "draconic_obliterator": ("sniper", Voice(0.7, 0.95, "dragon", "draconic", 0.65)),
    "timebreaker": ("sniper", Voice(0.9, 0.8, "metal", "time", 0.85)),
    "bubble_singularity_cannon": ("sniper", Voice(0.65, 1.0, "energy", "singularity", 1.0)),
}
"""Every weapon's category and voice. Must list exactly the weapons of ``RangerRoster``."""

COMMON_KINDS = ("fire", "fire_charged", "reload", "equip", "empty", "mode", "inspect")
CATEGORY_KINDS = {
    "bow": ("draw", "full", "release", "whistle"),
    "crossbow": ("cock", "load", "close"),
    "pistol": ("slide", "mag_out", "mag_in"),
    "rifle": ("slide", "mag_out", "mag_in"),
    "sniper": ("bolt", "flyby"),
}

SPECIAL_AMMO: dict[str, str] = {
    "frost_bubble_ammo": "frost", "ember_bubble_ammo": "ember", "venom_bubble_ammo": "venom",
    "electric_bubble_ammo": "electric", "abyssal_ammo": "abyssal", "celestial_ammo": "celestial",
    "bouncing_bubble_ammo": "bounce", "piercing_bubble_ammo": "pierce", "splitter_bubble_ammo": "split",
    "homing_bubble_ammo": "homing", "explosive_bubble_ammo": "explosive", "sticky_bubble_ammo": "sticky",
    "gravity_bubble_ammo": "gravity", "rainbow_ammo": "rainbow", "phantom_ammo": "phantom",
    "chain_lightning_ammo": "chain_lightning", "bubble_bee_ammo": "bee", "jellyfish_ammo": "jelly",
    "foam_hound_ammo": "hound", "hydra_burst_ammo": "hydra", "bubbleception_ammo": "bubbleception",
    "gunshot_bubble_ammo": "barrage", "soapworm_ammo": "worm", "recursive_bubble_ammo": "recursive",
    "bubble_barrage_ammo": "barrage", "mimic_projectile_ammo": "beast", "bubble_arsenal_ammo": "arsenal",
}
"""Special ammunition and the character of its hit and flight sounds."""

FIELDS: dict[str, tuple[str, float]] = {
    "frost_zone": ("frost", 1.0), "venom_cloud": ("venom", 1.0), "rift": ("abyssal", 0.9),
    "portal": ("portal", 1.1), "singularity": ("singularity", 0.8), "time_mark": ("time", 1.0),
    "ember_burst": ("ember", 1.0), "pulse_bubble": ("sovereign", 0.9),
}
"""Fields (``ranger.field.<field>``, a field opening): the character of each and its pitch."""

CRITTERS: dict[str, tuple[str, float]] = {
    "bee": ("bee", 1.2), "hound": ("hound", 1.0), "jellyfish": ("jelly", 1.1), "worm": ("worm", 0.9),
    "mimic": ("beast", 1.1), "hydra_head": ("hydra", 1.0), "bubble_beast": ("beast", 0.8),
    "arsenal_gun": ("arsenal", 1.0),
}
"""Critters (``ranger.critter.<critter>``, a critter attacking): the character of each and its pitch."""



# ---------------------------------------------------------------------------------------------------------------
# Rarity weight
# ---------------------------------------------------------------------------------------------------------------

LEGENDARY = RARITIES.index("LEGENDARY")
TAIL_SECONDS = 0.8
"""A Legendary shot's rumble, seconds (longer with each rank above)."""
CHARGED_TAIL_SECONDS = 1.3
SNIPER_TAIL_SECONDS = 1.1
RIFLE_TAIL_SECONDS = 0.3
TAIL_PER_RANK = 0.25
"""Each rank above Legendary lengthens the rumble by this share."""
PEAK_COMMON = 0.72
PEAK_PER_RANK = 0.03
PEAK_CHARGED = 0.03
PEAK_MAX = 0.95
"""Shot peaks: Common 0.72 up to Supreme 0.90 (charged shots a little more, never above 0.95). The game cannot play
a sound louder than its file (volumes above 1 only carry it further), so a rarer weapon's weight is in the file."""


def shot_peak(voice: Voice, charged: bool = False) -> float:
    """How loud a weapon's shot peaks: louder with its rarity, a charged one a little louder still."""
    return min(PEAK_MAX, PEAK_COMMON + PEAK_PER_RANK * voice.rank + (PEAK_CHARGED if charged else 0.0))


def rumble(voice: Voice, rng: np.random.Generator, seconds: float) -> Signal:
    """A Legendary or rarer shot's low rolling tail: a sub sweeping down under filtered thunder, longer and louder
    with each rank; nothing below Legendary."""
    level = voice.rank - LEGENDARY + 1
    if level <= 0:
        return np.zeros(0)
    length = seconds * (1.0 + TAIL_PER_RANK * (level - 1))
    t = timeline(length)
    sub = sweep(t, 62.0 * voice.pitch, 34.0 * voice.pitch, 0.6) * envelope(t, 0.03, length * 0.35)
    thunder = lowpass(noise(t, rng), 260.0) * envelope(t, 0.06, length * 0.4) * 2.5
    return (sub * 0.6 + thunder) * (0.3 + 0.12 * level)


def with_rumble(out: Signal, voice: Voice, rng: np.random.Generator, start: float, seconds: float) -> Signal:
    """The shot with its rumble (if its rarity has one) rolling in at ``start`` seconds, lengthened to hold it."""
    tail = rumble(voice, rng, seconds)
    if len(tail) == 0:
        return out
    total = max(len(out), int(start * RATE) + len(tail))
    return fit(out, total) + at(tail, start, total)


# ---------------------------------------------------------------------------------------------------------------
# Element layers
# ---------------------------------------------------------------------------------------------------------------

def _element(name: str, total: int, rng: np.random.Generator, pitch: float) -> Signal:
    """An element's colour over ``total`` samples (not normalised; roughly unit level)."""
    t = np.arange(total) / RATE
    seconds = max(total / RATE, 1e-3)
    fade = envelope(t, min(0.01, seconds * 0.1), seconds * 0.35)
    if name in ("bubble", "triple", "revolver"):
        count = 3 if name != "triple" else 5
        return pops(total, rng, count, 500.0 * pitch, 1100.0 * pitch, 0.0, seconds * 0.5, 1.0)
    if name == "foam":
        fizz = highpass(noise(t, rng), 4500.0) * (0.5 + 0.5 * rng.uniform(0, 1, total) ** 4)
        return fizz * fade * 0.8 + pops(total, rng, 2, 700.0, 1300.0, 0.02, seconds * 0.4, 0.5)
    if name == "serpent":
        hiss = bandpass(noise(t, rng), 3000.0, 9000.0) * envelope(t, seconds * 0.15, seconds * 0.4)
        rattle = crackle(t, rng, 0.004, 4000.0) * np.abs(np.sin(2 * np.pi * 28.0 * t)) * 0.6
        return hiss + rattle
    if name == "rainbow":
        notes = (1.0, 1.125, 1.25, 1.5, 1.6875, 2.0)
        out = np.zeros(total)
        for index, ratio in enumerate(notes):
            out += at(bell(timeline(0.35), 880.0 * pitch * ratio, (1.0, 2.0, 3.01), 0.12, rng),
                      index * seconds * 0.08, total) * 0.4
        return out
    if name == "frost":
        chimes = np.zeros(total)
        for _ in range(4):
            chimes += at(bell(timeline(0.4), rng.uniform(2200.0, 3600.0) * pitch, (1.0, 2.76, 5.4), 0.15, rng),
                         rng.uniform(0.0, seconds * 0.4), total) * 0.35
        return chimes + crackle(t, rng, 0.006, 5000.0) * fade
    if name == "ember":
        roar = lowpass(noise(t, rng), 600.0) * envelope(t, 0.02, seconds * 0.5) * 1.4
        return roar + crackle(t, rng, 0.01, 1500.0) * 1.2
    if name == "hydra":
        out = np.zeros(total)
        for index, ratio in enumerate((0.75, 1.0, 1.3)):
            growl = sweep(timeline(0.25), 220.0 * ratio * pitch, 140.0 * ratio * pitch)
            growl = np.sign(growl) * np.abs(growl) ** 0.5 * envelope(timeline(0.25), 0.01, 0.08)
            out += at(lowpass(growl, 1800.0), index * 0.05, total) * 0.5
        return out
    if name == "abyssal":
        warble = (np.sin(2 * np.pi * 62.0 * pitch * t) + np.sin(2 * np.pi * 66.5 * pitch * t)) * 0.6
        swell = bandpass(noise(t, rng), 200.0, 1200.0) * np.minimum(1.0, t / seconds) ** 2 * 0.7
        return (warble + swell) * envelope(t, seconds * 0.1, seconds * 0.5)
    if name == "celestial":
        chord = np.zeros(total)
        for ratio in (1.0, 1.25, 1.5, 2.0):
            chord += bell(t, 1046.0 * pitch * ratio, (1.0, 2.0, 3.0), seconds * 0.5, rng) * 0.4
        sparkle = crackle(t, rng, 0.003, 7000.0) * 0.5
        return chord + sparkle
    if name == "draconic":
        vibrato = 1.0 + 0.05 * np.sin(2 * np.pi * 7.0 * t)
        saw = 2.0 * ((t * 85.0 * pitch * vibrato) % 1.0) - 1.0
        growl = np.tanh(3.0 * lowpass(saw, 900.0)) * envelope(t, 0.03, seconds * 0.5)
        return growl * 1.2 + crackle(t, rng, 0.008, 1800.0)
    if name == "singularity":
        sub = sweep(t, 90.0 * pitch, 32.0, 0.7) * envelope(t, 0.02, seconds * 0.6) * 1.3
        suck = bandpass(noise(t, rng), 400.0, 3000.0) * np.minimum(1.0, t / seconds) ** 3
        return sub + suck + _element("rainbow", total, rng, pitch * 1.2) * 0.5
    if name == "harpoon":
        whirr = bandpass(noise(t, rng), 300.0, 1400.0) * (0.5 + 0.5 * np.sin(2 * np.pi * 34.0 * t)) * fade
        return whirr + at(click(rng, 900.0 * pitch, 0.05, 0.2), seconds * 0.3, total) * 0.8
    if name == "explosive":
        fuse = highpass(noise(t, rng), 5000.0) * (rng.uniform(0, 1, total) ** 3) * fade
        return fuse + at(thump(0.4, 110.0, 35.0, 0.12), seconds * 0.15, total)
    if name in ("chain", "chain_lightning"):
        out = np.zeros(total)
        for _ in range(9):
            out += at(click(rng, rng.uniform(2600.0, 4800.0), 0.015), rng.uniform(0.0, seconds * 0.6), total) * 0.4
        if name == "chain_lightning":
            out += _element("electric", total, rng, pitch)
        return out
    if name == "phantom":
        ghost = np.sin(2 * np.pi * 520.0 * pitch * t * (1.0 + 0.02 * np.sin(2 * np.pi * 5.0 * t)))
        breath = bandpass(noise(t, rng), 800.0, 3000.0) * 0.6
        return (ghost * 0.6 + breath) * envelope(t, seconds * 0.2, seconds * 0.4)
    if name in ("beast", "hound"):
        chomp = at(thump(0.12, 260.0 * pitch, 120.0, 0.03), 0.0, total) + at(click(rng, 700.0, 0.02), 0.05, total)
        growl = lowpass(np.sign(np.sin(2 * np.pi * 95.0 * pitch * t)) * (0.6 + 0.4 * np.sin(
            2 * np.pi * 23.0 * t)), 700.0) * envelope(t, 0.03, seconds * 0.3) * 0.6
        if name == "hound":
            yip = sweep(timeline(0.12), 900.0 * pitch, 1400.0 * pitch) * envelope(timeline(0.12), 0.005, 0.05)
            growl = growl + at(yip, seconds * 0.1, total)
        return chomp + growl
    if name == "dual":
        warm = sweep(t, 300.0 * pitch, 180.0 * pitch) * envelope(t, 0.005, seconds * 0.2)
        cold = bell(t, 1900.0 * pitch, (1.0, 2.7), seconds * 0.2, rng)
        return warm + cold * 0.6
    if name == "venom":
        gurgle = pops(total, rng, 6, 180.0 * pitch, 420.0 * pitch, 0.0, seconds * 0.6, 0.9)
        return gurgle + bandpass(noise(t, rng), 2000.0, 6000.0) * fade * 0.3
    if name == "portal":
        phase = sweep(t, 300.0 * pitch, 1400.0 * pitch, 0.6) * np.sin(np.pi * np.minimum(1.0, t / seconds))
        swoosh = bandpass(noise(t, rng), 600.0, 4000.0) * np.sin(np.pi * np.minimum(1.0, t / seconds))
        return phase * 0.5 + swoosh * 0.8
    if name in ("electric", "jelly", "rail"):
        buzz = np.sign(np.sin(2 * np.pi * 120.0 * pitch * t)) * 0.3 + highpass(noise(t, rng), 3000.0) * 0.5
        zap = buzz * fade + crackle(t, rng, 0.01, 3000.0) * 1.2
        if name == "jelly":
            wobble = np.sin(2 * np.pi * (600.0 + 180.0 * np.sin(2 * np.pi * 9.0 * t)) * pitch * t)
            zap = zap * 0.7 + wobble * envelope(t, 0.01, seconds * 0.3) * 0.5
        if name == "rail":
            zap = zap + sweep(t, 400.0 * pitch, 2400.0 * pitch, 0.4) * envelope(t, 0.005, seconds * 0.4) * 0.6
        return zap
    if name == "sovereign":
        regal = bell(t, 523.0 * pitch, (1.0, 1.5, 2.0, 3.0), seconds * 0.6, rng)
        return regal + _element("rainbow", total, rng, pitch) * 0.5 + fit(thump(seconds, 80.0, 40.0, 0.2), total) * 0.6
    if name == "bee":
        saw = 2.0 * ((t * 230.0 * pitch) % 1.0) - 1.0
        return lowpass(saw, 2500.0) * (0.6 + 0.4 * np.sin(2 * np.pi * 31.0 * t)) * fade
    if name == "chaos":
        picks = rng.choice(["frost", "ember", "electric", "abyssal", "rainbow", "venom", "beast"], 2, replace=False)
        return sum(_element(str(pick), total, rng, pitch * rng.uniform(0.8, 1.25)) for pick in picks) * 0.7
    if name == "tidal":
        surge = lowpass(noise(t, rng), 1400.0) * (0.65 + 0.35 * np.sin(2 * np.pi * 3.5 * t)) * envelope(
            t, min(0.05, seconds * 0.2), seconds * 0.45) * 1.2
        swell = sweep(t, 70.0 * pitch, 110.0 * pitch, 0.7) * envelope(t, seconds * 0.2, seconds * 0.5) * 0.5
        chime = bell(t, 1318.0 * pitch, (1.0, 2.0, 3.0), seconds * 0.3, rng) * 0.25
        return surge + swell + chime + pops(total, rng, 4, 300.0 * pitch, 800.0 * pitch, 0.0, seconds * 0.6, 0.6)
    if name == "pearl":
        return bell(t, 1568.0 * pitch, (1.0, 2.0, 2.98, 4.1), seconds * 0.4, rng) * 0.8
    if name == "time":
        ticks = np.zeros(total)
        for index in range(int(seconds / 0.12) + 1):
            ticks += at(click(rng, 2400.0 if index % 2 else 1800.0, 0.01), index * 0.12, total) * 0.6
        rewind = bandpass(noise(t, rng), 500.0, 3000.0) * np.minimum(1.0, t / seconds) ** 2 * 0.5
        return ticks + rewind
    if name == "bounce":
        return sweep(t, 220.0 * pitch, 660.0 * pitch, 0.4) * envelope(t, 0.003, seconds * 0.25) * \
            (1.0 + 0.5 * np.sin(2 * np.pi * 18.0 * t))
    if name == "pierce":
        return sweep(t, 2400.0 * pitch, 1200.0 * pitch) * envelope(t, 0.002, seconds * 0.3)
    if name in ("split", "recursive", "bubbleception"):
        waves = 3 if name == "recursive" else 2
        out = np.zeros(total)
        for wave in range(waves):
            out += pops(total, rng, 2 + 2 * wave, 600.0 * pitch * (1 + 0.3 * wave), 1200.0 * pitch * (1 + 0.3 * wave),
                        wave * seconds * 0.2, seconds * 0.15, 0.8)
        return out
    if name == "barrage":
        return pops(total, rng, 10, 700.0 * pitch, 1600.0 * pitch, 0.0, seconds * 0.6, 0.6)
    if name == "homing":
        return sweep(t, 700.0 * pitch, 1400.0 * pitch, 0.5) * (0.5 + 0.5 * np.sign(np.sin(
            2 * np.pi * 16.0 * t))) * fade * 0.6
    if name == "sticky":
        squelch = sweep(t, 300.0 * pitch, 140.0 * pitch) * envelope(t, 0.005, seconds * 0.2)
        return squelch + lowpass(noise(t, rng), 2200.0) * envelope(t, 0.004, seconds * 0.15) * 0.6
    if name == "gravity":
        return sweep(t, 160.0 * pitch, 50.0, 0.6) * envelope(t, 0.02, seconds * 0.5) * 1.2 + \
            bandpass(noise(t, rng), 200.0, 1500.0) * np.minimum(1.0, t / seconds) ** 2 * 0.6
    if name == "worm":
        wriggle = lowpass(noise(t, rng), 900.0) * (0.5 + 0.5 * np.sin(2 * np.pi * 6.0 * t)) * fade
        return wriggle + pops(total, rng, 3, 250.0, 500.0, 0.0, seconds * 0.6, 0.6)
    if name == "arsenal":
        out = np.zeros(total)
        for index in range(3):
            out += at(click(rng, 1500.0 + 300.0 * index, 0.02), index * 0.07, total) * 0.7
        return out + pops(total, rng, 9, 700.0, 1400.0, 0.2, seconds * 0.5, 0.5)
    raise ValueError(f"unknown element {name!r}")


def element(name: str, seconds: float, rng: np.random.Generator, pitch: float, gain: float) -> Signal:
    """An element layer ``seconds`` long, scaled to peak at ``gain``."""
    total = max(1, int(seconds * RATE))
    layer = _element(name, total, rng, pitch)
    loudest = float(np.max(np.abs(layer))) if len(layer) else 0.0
    return layer * (gain / loudest) if loudest > 0 else layer


def body_tick(voice: Voice, rng: np.random.Generator, strength: float = 1.0) -> Signal:
    """The weapon's body knocked lightly, by its material."""
    base = {"wood": 520.0, "metal": 1500.0, "crystal": 2600.0, "organic": 380.0, "energy": 1100.0,
            "dragon": 700.0}[voice.material] * voice.pitch
    decay = {"wood": 0.02, "metal": 0.04, "crystal": 0.09, "organic": 0.015, "energy": 0.05,
             "dragon": 0.035}[voice.material]
    return click(rng, base, decay, 0.25) * strength


def sparkle(voice: Voice, seconds: float, rng: np.random.Generator) -> Signal:
    """A rarity shimmer (silent for common weapons)."""
    if voice.shine <= 0.0:
        return np.zeros(int(seconds * RATE))
    t = timeline(seconds)
    chime = bell(t, 2093.0 * (1.0 + 0.25 * voice.shine), (1.0, 2.0, 3.0, 4.2), 0.25 + 0.3 * voice.shine, rng)
    return chime * voice.shine * 0.5 + crackle(t, rng, 0.002 * voice.shine, 7000.0) * voice.shine * 0.4


# ---------------------------------------------------------------------------------------------------------------
# Shared pieces of weapon sounds
# ---------------------------------------------------------------------------------------------------------------

def equip(voice: Voice, category: str, rng: np.random.Generator) -> Signal:
    """Drawing the weapon: it is lifted (a rustle or a slide), its body knocks, and rare ones shimmer."""
    seconds = 0.55 + 0.25 * voice.weight
    total = int(seconds * RATE)
    lift = fit(scrape(rng, 0.25, 600.0, 3500.0) * 0.5, total)
    knock = at(body_tick(voice, rng), 0.18, total)
    if category == "bow":
        knock += at(pluck(timeline(0.4), 196.0 * voice.pitch, 0.25, 0.3), 0.22, total) * 0.4
    elif category in ("pistol", "rifle", "sniper"):
        knock += at(click(rng, 2000.0 * voice.pitch, 0.02), 0.3, total) * 0.7
    else:
        knock += at(click(rng, 1200.0 * voice.pitch, 0.03), 0.28, total) * 0.7
    if voice.material in ("energy", "dragon"):
        hum = sweep(timeline(seconds - 0.1), 110.0 * voice.pitch, 220.0 * voice.pitch, 0.5)
        knock += at(hum * envelope(timeline(seconds - 0.1), 0.1, 0.2) * 0.4, 0.1, total)
    return finish(lift + knock + at(sparkle(voice, 0.5, rng), 0.25, total), 0.6)


def empty_click(voice: Voice, category: str, rng: np.random.Generator) -> Signal:
    """Trying to shoot with nothing loaded: a dry click (a bow: a dull, slack thrum)."""
    if category == "bow":
        t = timeline(0.3)
        return finish(lowpass(pluck(t, 98.0 * voice.pitch, 0.08, 0.1), 900.0), 0.4)
    total = int(0.2 * RATE)
    tick = at(click(rng, 3000.0 * voice.pitch, 0.008), 0.0, total)
    hollow = at(thump(0.1, 300.0 * voice.pitch, 200.0, 0.02), 0.005, total) * 0.3
    return finish(tick + hollow, 0.45)


def mode(voice: Voice, rng: np.random.Generator) -> Signal:
    """A fire mode clicking over: a selector click and a little blip in the weapon's element."""
    total = int(0.3 * RATE)
    selector = at(click(rng, 2200.0 * voice.pitch, 0.012), 0.0, total) + at(click(rng, 2600.0 * voice.pitch,
                                                                                    0.01), 0.04, total)
    blip = at(sweep(timeline(0.1), 880.0 * voice.pitch, 1320.0 * voice.pitch) * envelope(timeline(0.1), 0.005,
                                                                                          0.04), 0.08, total)
    return finish(selector + blip * 0.5 + at(element(voice.element, 0.2, rng, voice.pitch, 0.25), 0.08, total),
                  0.5)


def inspect(voice: Voice, category: str, rng: np.random.Generator) -> Signal:
    """Turning the weapon over to look at it: handling rustles, the mechanism worked once, a shimmer."""
    seconds = 1.6
    total = int(seconds * RATE)
    out = fit(scrape(rng, 0.4, 400.0, 2500.0) * 0.35, total)
    out += at(scrape(rng, 0.35, 500.0, 3000.0) * 0.3, 0.9, total)
    if category == "bow":
        out += at(pluck(timeline(0.6), 220.0 * voice.pitch, 0.3, 0.4), 0.5, total) * 0.4
        out += at(pluck(timeline(0.6), 330.0 * voice.pitch, 0.3, 0.4), 0.75, total) * 0.3
    elif category == "crossbow":
        for index in range(4):
            out += at(click(rng, 1400.0 * voice.pitch, 0.02), 0.45 + 0.07 * index, total) * 0.5
    elif voice.element == "revolver":
        for index in range(6):
            out += at(click(rng, 2400.0, 0.008), 0.4 + 0.06 * index, total) * 0.5
    else:
        out += at(click(rng, 1800.0 * voice.pitch, 0.015), 0.5, total) * 0.5
        out += at(click(rng, 2200.0 * voice.pitch, 0.012), 0.62, total) * 0.5
    out += at(body_tick(voice, rng, 0.6), 1.2, total)
    out += at(sparkle(voice, 0.6, rng), 0.7, total)
    return finish(out, 0.5)


# ---------------------------------------------------------------------------------------------------------------
# Bows
# ---------------------------------------------------------------------------------------------------------------

def bow_draw(voice: Voice, rng: np.random.Generator) -> Signal:
    """Drawing the string: a creak quickening with the tension, the string stretching, energy gathering."""
    seconds = 1.0
    t = timeline(seconds)
    total = len(t)
    creak = np.zeros(total)
    moment = 0.05
    while moment < seconds * 0.9:
        creak += at(click(rng, (300.0 if voice.material == "wood" else 900.0) * voice.pitch, 0.02), moment, total)
        moment += 0.12 * (1.0 - moment / seconds) + 0.025
    # The stretch brightens as the string tightens: a dull band fading into a bright one.
    brightening = np.minimum(1.0, t / seconds)
    stretch = (bandpass(noise(t, rng), 300.0, 1500.0) * (1.0 - brightening)
               + bandpass(noise(t, rng), 300.0, 4000.0) * brightening) * np.minimum(1.0, t / 0.6) * 0.35
    tension = sweep(t, 150.0 * voice.pitch, 290.0 * voice.pitch) * np.minimum(1.0, t / seconds) * 0.2
    glow = element(voice.element, seconds, rng, voice.pitch, 0.2) * np.minimum(1.0, t / seconds) ** 2
    return finish(creak * 0.4 + stretch + tension + glow, 0.55)


def bow_full(voice: Voice, rng: np.random.Generator) -> Signal:
    """Full draw: a bright ping and a surge of the element."""
    seconds = 0.5 + 0.2 * voice.weight
    total = int(seconds * RATE)
    ping = at(bell(timeline(0.4), 1320.0 * voice.pitch, (1.0, 2.0, 3.0), 0.18, rng), 0.0, total)
    return finish(ping * 0.6 + element(voice.element, seconds, rng, voice.pitch, 0.6)
                  + at(sparkle(voice, 0.4, rng), 0.05, total), 0.6)


def bow_release(voice: Voice, rng: np.random.Generator) -> Signal:
    """The string let go: a deep twang, the limbs thumping forward and a puff of air."""
    seconds = 0.55 + 0.25 * voice.weight
    t = timeline(seconds)
    twang = pluck(t, 150.0 * voice.pitch, 0.18 + 0.1 * voice.weight, 0.6)
    limbs = fit(thump(0.2, 160.0 * voice.pitch, 70.0, 0.05), len(t)) * (0.5 + 0.5 * voice.weight)
    air = bandpass(noise(t, rng), 800.0, 5000.0) * envelope(t, 0.002, 0.04) * 0.5
    return finish(twang + limbs + air, 0.8)


def bow_whistle(voice: Voice, rng: np.random.Generator) -> Signal:
    """The arrow in flight: a whistling rush falling in pitch as it passes."""
    seconds = 0.7
    t = timeline(seconds)
    rush = whoosh(rng, seconds, 1500.0 * voice.pitch, 5000.0 * voice.pitch, 0.08, 0.5)
    tone = sweep(t, 1900.0 * voice.pitch, 900.0 * voice.pitch) * envelope(t, 0.1, 0.25) * 0.15
    return finish(rush + tone + element(voice.element, seconds, rng, voice.pitch, 0.15), 0.55)


def bow_fire(voice: Voice, rng: np.random.Generator) -> Signal:
    """A shot: the release, the arrow whistling off and the element on it."""
    seconds = 0.8 + 0.3 * voice.weight
    total = int(seconds * RATE)
    out = fit(bow_release(voice, rng), total)
    out += at(bow_whistle(voice, rng), 0.04, total) * 0.45
    out += at(element(voice.element, 0.5, rng, voice.pitch, 0.35), 0.02, total)
    out = with_rumble(out, voice, rng, 0.03, TAIL_SECONDS)
    return finish(out, shot_peak(voice))


def bow_fire_charged(voice: Voice, rng: np.random.Generator) -> Signal:
    """A full-power shot: a lower, heavier release, a roaring rush and the element unleashed."""
    heavy = replace(voice, pitch=voice.pitch * 0.8, weight=min(1.0, voice.weight + 0.3))
    seconds = 1.2 + 0.3 * voice.weight
    total = int(seconds * RATE)
    out = fit(bow_release(heavy, rng), total)
    out += at(whoosh(rng, 0.9, 300.0, 3000.0, 0.03, 0.4), 0.02, total) * 0.6
    out += at(thump(0.35, 90.0 * voice.pitch, 35.0, 0.12), 0.0, total) * 0.7
    out += at(element(voice.element, 0.9, rng, voice.pitch, 0.9), 0.03, total)
    out = with_rumble(out, voice, rng, 0.03, CHARGED_TAIL_SECONDS)
    return finish(out, shot_peak(voice, charged=True))


def bow_reload(voice: Voice, rng: np.random.Generator) -> Signal:
    """Nocking a fresh arrow: drawn from the quiver, tapped onto the string."""
    total = int(0.6 * RATE)
    out = fit(scrape(rng, 0.3, 1200.0, 5000.0) * 0.4, total)
    out += at(click(rng, 900.0 * voice.pitch, 0.015), 0.32, total) * 0.6
    out += at(pluck(timeline(0.25), 196.0 * voice.pitch, 0.06, 0.3), 0.34, total) * 0.3
    return finish(out, 0.5)


# ---------------------------------------------------------------------------------------------------------------
# Crossbows
# ---------------------------------------------------------------------------------------------------------------

def crossbow_cock(voice: Voice, rng: np.random.Generator) -> Signal:
    """Cocking: a ratchet clicking quicker and quicker, the string creaking taut."""
    seconds = 0.7 + 0.3 * voice.weight
    t = timeline(seconds)
    total = len(t)
    out = np.zeros(total)
    moment = 0.02
    step = 0.11
    while moment < seconds * 0.85:
        out += at(click(rng, 1700.0 * voice.pitch, 0.012), moment, total) * 0.6
        moment += step
        step = max(0.04, step * 0.86)
    creak = sweep(t, 180.0 * voice.pitch, 380.0 * voice.pitch) * np.minimum(1.0, t / seconds) * 0.2
    out += creak + bandpass(noise(t, rng), 300.0, 1800.0) * np.minimum(1.0, t / seconds) * 0.2
    out += at(click(rng, 900.0 * voice.pitch, 0.05, 0.2), seconds * 0.86, total) * 0.9
    return finish(out, 0.6)


def crossbow_load(voice: Voice, rng: np.random.Generator) -> Signal:
    """Laying a bolt in the rail: a slide and a seat."""
    total = int(0.45 * RATE)
    out = fit(scrape(rng, 0.25, 900.0, 4000.0) * 0.5, total)
    out += at(click(rng, 1300.0 * voice.pitch, 0.02), 0.26, total) * 0.8
    out += at(element(voice.element, 0.15, rng, voice.pitch, 0.15), 0.27, total)
    return finish(out, 0.5)


def crossbow_close(voice: Voice, rng: np.random.Generator) -> Signal:
    """The mechanism latching shut: a clunk and a lock."""
    total = int(0.35 * RATE)
    out = fit(thump(0.15, 220.0 * voice.pitch, 110.0, 0.035), total) * 0.8
    out += at(click(rng, 1100.0 * voice.pitch, 0.04, 0.2), 0.01, total)
    out += at(click(rng, 2500.0 * voice.pitch, 0.01), 0.09, total) * 0.6
    return finish(out, 0.6)


def crossbow_fire(voice: Voice, rng: np.random.Generator) -> Signal:
    """A shot: a hard short twang, the stock thunking back, the bolt hissing off and the element."""
    seconds = 0.7 + 0.25 * voice.weight
    t = timeline(seconds)
    total = len(t)
    twang = pluck(t, 120.0 * voice.pitch, 0.1 + 0.05 * voice.weight, 0.7)
    thunk = fit(thump(0.15, 200.0 * voice.pitch, 70.0, 0.04), total) * (0.7 + 0.3 * voice.weight)
    latch = at(click(rng, 1600.0 * voice.pitch, 0.02), 0.0, total) * 0.7
    hiss = at(whoosh(rng, 0.4, 1200.0, 5000.0, 0.02, 0.6), 0.02, total) * 0.4
    out = twang + thunk + latch + hiss + at(element(voice.element, 0.45, rng, voice.pitch, 0.35), 0.02, total)
    return finish(with_rumble(out, voice, rng, 0.02, TAIL_SECONDS), shot_peak(voice))


def crossbow_fire_charged(voice: Voice, rng: np.random.Generator) -> Signal:
    """A charged bolt: the shot with a heavy boom under it and the element roaring."""
    total = int((1.1 + 0.3 * voice.weight) * RATE)
    out = fit(crossbow_fire(voice, rng), total)
    out += at(thump(0.5, 120.0 * voice.pitch, 30.0, 0.18), 0.0, total) * 0.8
    out += at(element(voice.element, 0.9, rng, voice.pitch, 0.9), 0.03, total)
    out = with_rumble(out, voice, rng, 0.03, CHARGED_TAIL_SECONDS)
    return finish(out, shot_peak(voice, charged=True))


def crossbow_reload(voice: Voice, rng: np.random.Generator) -> Signal:
    """A full reload: cocking, laying a bolt, latching shut."""
    cock = crossbow_cock(voice, rng)
    load = crossbow_load(voice, rng)
    close = crossbow_close(voice, rng)
    total = len(cock) + len(load) + len(close)
    out = at(cock, 0.0, total) + at(load, len(cock) / RATE, total) + at(close, (len(cock) + len(load)) / RATE, total)
    return finish(out, 0.6)


# ---------------------------------------------------------------------------------------------------------------
# Pistols and rifles
# ---------------------------------------------------------------------------------------------------------------

def gun_fire(voice: Voice, rng: np.random.Generator, rifle: bool) -> Signal:
    """A bubble shot: a sharp crack, a popping body falling in pitch, a bubbly tail and the element. Rifles are
    lower and shorter (they fire many times a second)."""
    seconds = (0.32 if rifle else 0.45) + 0.2 * voice.weight
    t = timeline(seconds)
    total = len(t)
    crack = highpass(noise(t, rng), 2500.0) * envelope(t, 0.0005, 0.006) * 1.4
    pitch = voice.pitch * (0.8 if rifle else 1.0)
    body = sweep(t, 950.0 * pitch, 180.0 * pitch, 0.4) * envelope(t, 0.001, 0.035 + 0.03 * voice.weight)
    low = fit(thump(0.2, 160.0 * pitch, 60.0, 0.04 + 0.04 * voice.weight), total) * (0.4 + 0.6 * voice.weight)
    tail = pops(total, rng, 2 if rifle else 3, 600.0 * pitch, 1300.0 * pitch, 0.03, seconds * 0.4, 0.25)
    out = crack + body + low + tail + element(voice.element, seconds, rng, pitch, 0.3)
    # Rifles fire many times a second: a short rumble, or the tails would blur into a drone.
    out = with_rumble(out, voice, rng, 0.01, RIFLE_TAIL_SECONDS if rifle else TAIL_SECONDS)
    return finish(reverb(out, 0.25, rng, 0.15), shot_peak(voice))


def gun_fire_charged(voice: Voice, rng: np.random.Generator, rifle: bool) -> Signal:
    """A charged shot: a swelling whine let go in a heavy blast with the element unleashed."""
    seconds = 1.0 + 0.4 * voice.weight
    total = int(seconds * RATE)
    whine = sweep(timeline(0.25), 600.0 * voice.pitch, 1800.0 * voice.pitch) * np.linspace(0.0, 1.0,
                                                                                           int(0.25 * RATE))
    out = fit(whine * 0.3, total)
    heavy = replace(voice, pitch=voice.pitch * 0.75, weight=min(1.0, voice.weight + 0.4))
    out += at(gun_fire(heavy, rng, rifle), 0.2, total)
    out += at(element(voice.element, 0.8, rng, voice.pitch, 0.9), 0.21, total)
    out = with_rumble(out, voice, rng, 0.22, CHARGED_TAIL_SECONDS)
    return finish(out, shot_peak(voice, charged=True))


def gun_slide(voice: Voice, rng: np.random.Generator) -> Signal:
    """The slide or charging handle racked: back with a scrape, forward with a snap."""
    total = int(0.35 * RATE)
    out = at(click(rng, 1900.0 * voice.pitch, 0.015), 0.0, total) * 0.6
    out += at(scrape(rng, 0.08, 1500.0, 6000.0) * 0.5, 0.01, total)
    out += at(click(rng, 1500.0 * voice.pitch, 0.03, 0.15), 0.14, total)
    out += at(thump(0.08, 300.0 * voice.pitch, 160.0, 0.02), 0.14, total) * 0.4
    return finish(out, 0.6)


def gun_mag_out(voice: Voice, rng: np.random.Generator) -> Signal:
    """The magazine released and pulled out: a catch click and a slide."""
    total = int(0.35 * RATE)
    out = at(click(rng, 2300.0 * voice.pitch, 0.012), 0.0, total) * 0.7
    out += at(scrape(rng, 0.18, 700.0, 3500.0) * 0.5, 0.04, total)
    out += pops(total, rng, 1, 500.0, 800.0, 0.2, 0.05, 0.3)
    return finish(out, 0.5)


def gun_mag_in(voice: Voice, rng: np.random.Generator) -> Signal:
    """A fresh magazine slid in and seated: a slide and a solid clunk."""
    total = int(0.35 * RATE)
    out = fit(scrape(rng, 0.12, 700.0, 3500.0) * 0.4, total)
    out += at(thump(0.1, 260.0 * voice.pitch, 130.0, 0.03), 0.12, total) * 0.6
    out += at(click(rng, 1700.0 * voice.pitch, 0.03, 0.15), 0.12, total) * 0.9
    return finish(out, 0.6)


def gun_reload(voice: Voice, rng: np.random.Generator, rifle: bool) -> Signal:
    """A reload: magazine out, a beat, magazine in, slide or handle racked (revolvers: the cylinder spun)."""
    seconds = 1.5 if rifle else 1.1
    total = int(seconds * RATE)
    if voice.element == "revolver":
        out = at(click(rng, 1600.0, 0.02), 0.0, total)
        for index in range(6):
            out += at(click(rng, 2600.0, 0.006), 0.3 + 0.05 * index, total) * 0.5
        out += at(click(rng, 1300.0, 0.04, 0.2), 0.75, total)
        return finish(out + pops(total, rng, 3, 500.0, 900.0, 0.1, 0.2, 0.3), 0.6)
    out = at(gun_mag_out(voice, rng), 0.0, total)
    out += at(gun_mag_in(voice, rng), seconds * 0.4, total)
    out += at(gun_slide(voice, rng), seconds * 0.72, total)
    return finish(out, 0.6)


# ---------------------------------------------------------------------------------------------------------------
# Sniper rifles
# ---------------------------------------------------------------------------------------------------------------

def sniper_fire(voice: Voice, rng: np.random.Generator) -> Signal:
    """A heavy shot: a deep boom, a hard crack, a long rolling tail and the element riding on it."""
    seconds = 1.3 + 0.5 * voice.weight
    t = timeline(seconds)
    total = len(t)
    boom = fit(thump(0.6, 170.0 * voice.pitch, 38.0, 0.12 + 0.08 * voice.weight), total) * 1.2
    crack = highpass(noise(t, rng), 1800.0) * envelope(t, 0.0005, 0.01) * 1.6
    roll = lowpass(noise(t, rng), 700.0) * envelope(t, 0.01, 0.35 + 0.2 * voice.weight) * 0.6
    out = boom + crack + roll + fit(element(voice.element, seconds * 0.7, rng, voice.pitch, 0.35), total)
    out = with_rumble(out, voice, rng, 0.05, SNIPER_TAIL_SECONDS)
    return finish(reverb(out, 0.6, rng, 0.3), shot_peak(voice))


def sniper_fire_charged(voice: Voice, rng: np.random.Generator) -> Signal:
    """A charged heavy shot: a charging whine, then the shot with an enormous sub drop and the element."""
    seconds = 1.9 + 0.4 * voice.weight
    total = int(seconds * RATE)
    whine = sweep(timeline(0.3), 400.0 * voice.pitch, 2000.0 * voice.pitch) * np.linspace(0.0, 1.0,
                                                                                          int(0.3 * RATE))
    out = fit(whine * 0.3, total)
    out += at(sniper_fire(voice, rng), 0.25, total)
    out += at(thump(0.8, 100.0 * voice.pitch, 25.0, 0.3), 0.25, total) * 0.9
    out += at(element(voice.element, 1.2, rng, voice.pitch, 0.9), 0.26, total)
    out = with_rumble(out, voice, rng, 0.3, CHARGED_TAIL_SECONDS)
    return finish(out, shot_peak(voice, charged=True))


def sniper_bolt(voice: Voice, rng: np.random.Generator) -> Signal:
    """Working the bolt: lifted, pulled back, pushed home, locked down."""
    total = int(0.75 * RATE)
    out = at(click(rng, 1400.0 * voice.pitch, 0.025), 0.0, total)
    out += at(scrape(rng, 0.14, 900.0, 4500.0) * 0.6, 0.06, total)
    out += at(click(rng, 1900.0 * voice.pitch, 0.02), 0.2, total) * 0.7
    out += at(scrape(rng, 0.12, 900.0, 4500.0) * 0.6, 0.34, total)
    out += at(click(rng, 1200.0 * voice.pitch, 0.04, 0.2), 0.48, total)
    out += at(thump(0.1, 240.0 * voice.pitch, 120.0, 0.03), 0.48, total) * 0.5
    return finish(out, 0.6)


def sniper_flyby(voice: Voice, rng: np.random.Generator) -> Signal:
    """The round passing: a long tearing rush swooping down in pitch, with the element trailing."""
    seconds = 1.2
    t = timeline(seconds)
    rush = whoosh(rng, seconds, 900.0 * voice.pitch, 6000.0 * voice.pitch, 0.25, 0.35)
    tone = sweep(t, 2600.0 * voice.pitch, 700.0 * voice.pitch, 0.6) * np.sin(np.pi * t / seconds) * 0.15
    return finish(rush + tone + element(voice.element, seconds, rng, voice.pitch, 0.2), 0.6)


def sniper_reload(voice: Voice, rng: np.random.Generator) -> Signal:
    """A reload: bolt open, a dense round pressed in, bolt closed."""
    total = int(1.4 * RATE)
    bolt = sniper_bolt(voice, rng)
    half = len(bolt) // 2
    out = at(bolt[:half], 0.0, total)
    out += at(click(rng, 1600.0 * voice.pitch, 0.03, 0.15), 0.55, total) * 0.8
    out += at(bell(timeline(0.3), 1400.0 * voice.pitch, (1.0, 2.4), 0.08, rng), 0.56, total) * 0.3
    out += at(bolt[half:], 0.85, total)
    return finish(out, 0.6)


# ---------------------------------------------------------------------------------------------------------------
# Ammunition and shared
# ---------------------------------------------------------------------------------------------------------------

def ammo_hit(character: str, rng: np.random.Generator) -> Signal:
    """A special round striking: a soft impact under the round's own character."""
    seconds = 0.7 if character not in ("explosive", "gravity", "barrage", "recursive") else 1.0
    total = int(seconds * RATE)
    impact = fit(thump(0.15, 240.0, 90.0, 0.04), total) * 0.6
    impact += fit(bubble_pop(0.2, 520.0, rng, 0.6), total) * 0.5
    return finish(impact + element(character, seconds, rng, 1.0, 1.0), 0.75)


def ammo_fly(character: str, rng: np.random.Generator) -> Signal:
    """A special round in flight: a rush of air carrying its character."""
    seconds = 0.8
    rush = whoosh(rng, seconds, 800.0, 4000.0, 0.1, 0.6) * 0.6
    return finish(rush + element(character, seconds, rng, 1.0, 0.5), 0.5)


def field_open(character: str, pitch: float, rng: np.random.Generator) -> Signal:
    """A field opening: a swelling whoosh into the field's character, settling into a soft hum."""
    seconds = 1.2
    t = timeline(seconds)
    total = len(t)
    swell = whoosh(rng, 0.6, 300.0 * pitch, 2500.0 * pitch, 0.25, 1.4) * 0.5
    hum = sweep(t, 110.0 * pitch, 90.0 * pitch) * envelope(t, 0.3, 0.6) * 0.3
    return finish(fit(swell, total) + hum + at(element(character, 0.9, rng, pitch, 0.9), 0.15, total), 0.7)


def critter_attack(character: str, pitch: float, rng: np.random.Generator) -> Signal:
    """A bubble critter striking: a small snap or sting in its character and a pop."""
    total = int(0.5 * RATE)
    snap = at(click(rng, 1400.0 * pitch, 0.02), 0.0, total) * 0.6
    body = at(element(character, 0.4, rng, pitch, 0.8), 0.01, total)
    return finish(snap + body + pops(total, rng, 2, 600.0 * pitch, 1100.0 * pitch, 0.05, 0.2, 0.4), 0.6)


def explosion(rng: np.random.Generator) -> Signal:
    """A foam explosion (never breaking blocks): a deep soft boom, a hiss of foam and a shower of pops."""
    seconds = 1.4
    t = timeline(seconds)
    total = len(t)
    boom = fit(thump(0.8, 120.0, 30.0, 0.22), total) * 1.2
    burst = lowpass(noise(t, rng), 1800.0) * envelope(t, 0.003, 0.18)
    foam = highpass(noise(t, rng), 3500.0) * envelope(t, 0.05, 0.5) * 0.35
    return finish(reverb(boom + burst + foam + pops(total, rng, 14, 400.0, 1300.0, 0.05, 0.8, 0.35), 0.5, rng,
                         0.25), 0.9)


def shared_hit(rng: np.random.Generator) -> Signal:
    """Any ranger shot striking: a dull thud with a burst of bubbles."""
    total = int(0.45 * RATE)
    out = fit(thump(0.15, 220.0, 80.0, 0.035), total)
    out += pops(total, rng, 3, 600.0, 1200.0, 0.0, 0.15, 0.5)
    return finish(out, 0.65)


def shared_crit(rng: np.random.Generator) -> Signal:
    """A critical shot: a bright two-note ding over a hard pop."""
    total = int(0.8 * RATE)
    out = fit(bubble_pop(0.2, 700.0, rng, 0.8), total)
    out += at(bell(timeline(0.6), 1760.0, (1.0, 2.0, 3.0), 0.25, rng), 0.0, total) * 0.7
    out += at(bell(timeline(0.6), 2637.0, (1.0, 2.0, 3.0), 0.25, rng), 0.07, total) * 0.6
    return finish(out, 0.75)


# ---------------------------------------------------------------------------------------------------------------
# The catalogue
# ---------------------------------------------------------------------------------------------------------------

Builder = Callable[[np.random.Generator], Signal]


def weapon_sounds(weapon: str, category: str, voice: Voice) -> dict[str, Builder]:
    """Every sound of one weapon by kind."""
    rifle = category == "rifle"
    common: dict[str, Builder] = {
        "equip": lambda rng: equip(voice, category, rng),
        "empty": lambda rng: empty_click(voice, category, rng),
        "mode": lambda rng: mode(voice, rng),
        "inspect": lambda rng: inspect(voice, category, rng),
    }
    if category == "bow":
        specific: dict[str, Builder] = {
            "fire": lambda rng: bow_fire(voice, rng),
            "fire_charged": lambda rng: bow_fire_charged(voice, rng),
            "reload": lambda rng: bow_reload(voice, rng),
            "draw": lambda rng: bow_draw(voice, rng),
            "full": lambda rng: bow_full(voice, rng),
            "release": lambda rng: bow_release(voice, rng),
            "whistle": lambda rng: bow_whistle(voice, rng),
        }
    elif category == "crossbow":
        specific = {
            "fire": lambda rng: crossbow_fire(voice, rng),
            "fire_charged": lambda rng: crossbow_fire_charged(voice, rng),
            "reload": lambda rng: crossbow_reload(voice, rng),
            "cock": lambda rng: crossbow_cock(voice, rng),
            "load": lambda rng: crossbow_load(voice, rng),
            "close": lambda rng: crossbow_close(voice, rng),
        }
    elif category in ("pistol", "rifle"):
        specific = {
            "fire": lambda rng: gun_fire(voice, rng, rifle),
            "fire_charged": lambda rng: gun_fire_charged(voice, rng, rifle),
            "reload": lambda rng: gun_reload(voice, rng, rifle),
            "slide": lambda rng: gun_slide(voice, rng),
            "mag_out": lambda rng: gun_mag_out(voice, rng),
            "mag_in": lambda rng: gun_mag_in(voice, rng),
        }
    elif category == "sniper":
        specific = {
            "fire": lambda rng: sniper_fire(voice, rng),
            "fire_charged": lambda rng: sniper_fire_charged(voice, rng),
            "reload": lambda rng: sniper_reload(voice, rng),
            "bolt": lambda rng: sniper_bolt(voice, rng),
            "flyby": lambda rng: sniper_flyby(voice, rng),
        }
    else:
        raise ValueError(f"{weapon}: unknown category {category!r}")
    sounds = {**common, **specific}
    expected = set(COMMON_KINDS) | set(CATEGORY_KINDS[category])
    if set(sounds) != expected:
        raise ValueError(f"{weapon}: sounds {sorted(sounds)} do not match the contract {sorted(expected)}")
    return sounds


def catalogue() -> dict[str, tuple[Builder, str]]:
    """Every ranger sound event (without the namespace) with its builder and its subtitle key's suffix."""
    sounds: dict[str, tuple[Builder, str]] = {}
    ranks = {weapon.id: weapon.rank for weapon in load_weapons()}
    if set(ranks) != set(WEAPONS):
        raise ValueError(f"the voices do not match RangerRoster: {sorted(set(ranks) ^ set(WEAPONS))}")
    for weapon, (category, voice) in WEAPONS.items():
        voice = replace(voice, rank=ranks[weapon])
        for kind, build in weapon_sounds(weapon, category, voice).items():
            sounds[f"ranger.{weapon}.{kind}"] = (build, f"ranger.{category}.{kind}")
    for ammo, character in SPECIAL_AMMO.items():
        sounds[f"ranger.ammo.{ammo}.hit"] = (lambda rng, c=character: ammo_hit(c, rng), "ranger.ammo.hit")
        sounds[f"ranger.ammo.{ammo}.fly"] = (lambda rng, c=character: ammo_fly(c, rng), "ranger.ammo.fly")
    for field, (character, pitch) in FIELDS.items():
        sounds[f"ranger.field.{field}"] = (lambda rng, c=character, p=pitch: field_open(c, p, rng), "ranger.field")
    for critter, (character, pitch) in CRITTERS.items():
        sounds[f"ranger.critter.{critter}"] = (lambda rng, c=character, p=pitch: critter_attack(c, p, rng),
                                               "ranger.critter")
    sounds["ranger.hit"] = (shared_hit, "ranger.hit")
    sounds["ranger.crit"] = (shared_crit, "ranger.crit")
    sounds["ranger.explosion"] = (explosion, "ranger.explosion")
    return sounds


KIND_SUBTITLES = {
    "fire": ("{} fires", "{}: выстрел"),
    "fire_charged": ("{} fires a charged shot", "{}: заряженный выстрел"),
    "reload": ("{} reloads", "{}: перезарядка"),
    "equip": ("{} drawn", "{} в руке"),
    "empty": ("{} clicks empty", "{}: пусто"),
    "mode": ("{} switches mode", "{}: смена режима"),
    "inspect": ("{} inspected", "{}: осмотр"),
    "draw": ("Bowstring drawn", "Тетива натягивается"),
    "full": ("Bow fully drawn", "Лук натянут до предела"),
    "release": ("Bowstring released", "Тетива отпущена"),
    "whistle": ("Arrow whistles", "Свист стрелы"),
    "cock": ("Crossbow cocked", "Арбалет взведён"),
    "load": ("Bolt loaded", "Болт заложен"),
    "close": ("Crossbow mechanism closes", "Механизм арбалета закрывается"),
    "slide": ("Slide racked", "Затвор передёрнут"),
    "mag_out": ("Magazine removed", "Магазин извлечён"),
    "mag_in": ("Magazine inserted", "Магазин вставлен"),
    "bolt": ("Rifle bolt worked", "Затвор винтовки"),
    "flyby": ("Round flies by", "Пролёт снаряда"),
}
CATEGORY_NAMES = {
    "bow": ("Bow", "Лук"), "crossbow": ("Crossbow", "Арбалет"), "pistol": ("Pistol", "Пистолет"),
    "rifle": ("Rifle", "Винтовка"), "sniper": ("Sniper rifle", "Снайперская винтовка"),
}
SHARED_SUBTITLES = {
    "ranger.ammo.hit": ("Special round bursts", "Особый снаряд лопается"),
    "ranger.ammo.fly": ("Special round flies", "Полёт особого снаряда"),
    "ranger.hit": ("Shot hits", "Попадание"),
    "ranger.crit": ("Critical shot", "Критический выстрел"),
    "ranger.explosion": ("Foam explodes", "Взрыв пены"),
    "ranger.field": ("Field opens", "Открывается поле"),
    "ranger.critter": ("Bubble critter attacks", "Пузырьковое существо атакует"),
}


def subtitles() -> dict[str, tuple[str, str]]:
    """Every subtitle key's suffix with its English and Russian text."""
    result = dict(SHARED_SUBTITLES)
    for category, kinds in CATEGORY_KINDS.items():
        english_name, russian_name = CATEGORY_NAMES[category]
        for kind in COMMON_KINDS + kinds:
            english, russian = KIND_SUBTITLES[kind]
            result[f"ranger.{category}.{kind}"] = (english.format(english_name), russian.format(russian_name))
    return result


# ---------------------------------------------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------------------------------------------

def update_sounds_json(path: Path, sounds: dict[str, tuple[Builder, str]]) -> None:
    """Add (or replace) the ranger events in sounds.json, keeping every other entry."""
    data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    for name, (_build, subtitle) in sounds.items():
        data[name] = {
            "subtitle": f"subtitles.{MOD_ID}.{subtitle}",
            "sounds": [{"name": f"{MOD_ID}:{sound_path(name)}", "stream": False}],
        }
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def update_languages(folder: Path) -> None:
    """Add (or replace) the ranger subtitles in the English and Russian language files, keeping the rest."""
    texts = subtitles()
    for index, language in enumerate(LANGUAGES):
        path = folder / f"{language}.json"
        data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
        for suffix, translations in texts.items():
            data[f"subtitles.{MOD_ID}.{suffix}"] = translations[index]
        path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def sound_path(event: str) -> str:
    """The file of an event under ``sounds/``: ``ranger.soapshot.fire`` is ``ranger/soapshot/fire``."""
    return event.replace(".", "/")


def seed(event: str) -> int:
    """A stable seed per event, so the files only change when the synthesis does."""
    return zlib.crc32(event.encode("utf-8"))


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Synthesize the ranger class's sounds.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    parser.add_argument("--only", help="only (re)write the sounds of this weapon or ammunition id, or of this kind "
                        "(fire, fire_charged...) for every weapon")
    parser.add_argument("--force", action="store_true", help="rewrite every sound, even those already there")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    assets = args.resources / "assets" / MOD_ID
    try:
        sounds = catalogue()
        written = 0
        for name, (build, _subtitle) in sounds.items():
            if args.only and f".{args.only}." not in f"{name}.":
                continue
            path = assets / "sounds" / f"{sound_path(name)}.ogg"
            if path.exists() and not args.force and not args.only:
                continue
            signal = build(np.random.default_rng(seed(name)))
            if not np.all(np.isfinite(signal)) or len(signal) == 0:
                raise ValueError(f"{name}: the synthesis produced no usable signal")
            write_ogg(path, signal)
            written += 1
        update_sounds_json(assets / "sounds.json", sounds)
        update_languages(assets / "lang")
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {written} of {len(sounds)} ranger sounds")
    return 0


if __name__ == "__main__":
    sys.exit(main())
