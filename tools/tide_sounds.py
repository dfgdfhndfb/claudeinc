#!/usr/bin/env python3
"""The sounds of the two legendary tide weapons (docs/TIDE_WEAPONS.md): the warhammer Tidal Breaker
(``bubblegun:tide.hammer.*``) and the reworked bow Divine Tidebreaker (``bubblegun:tide.bow.*``).

Both are built of mass, pressure and moving water, and still never share a voice:

* the hammer is heavy and close to the ground - low thumps and stone-deep booms, water dragged through the air,
  slams that splash and crack, whirlpools that churn, foam fizzing after; its pressure stacks chime like a filling
  bottle, and its world-breaking blow is a sea falling on the arena;
* the bow is taut and bright - a bowstring of water humming into being, a draw that creaks and gurgles, five charge
  stages that climb from dripping condensation through bubble chimes to a divine choir, a release that whips, arrows
  that whistle, and two catastrophes: the cataclysm's pressure blast and the Leviathan's roar.

Every take is seeded by its event and take, so a file only changes when its synthesis does; signals are normalised
under full scale so nothing clips. Ogg files are written only when missing unless ``--force``; ``sounds.json``
entries and the subtitles in every language file are rewritten each run.

Usage:
    python3 tools/tide_sounds.py [--resources DIR] [--force] [--check]
"""

from __future__ import annotations

import argparse
import json
import sys
import zlib
from pathlib import Path
from typing import Callable

import numpy as np

from generate_ranger_sounds import bandpass, fit, highpass, lowpass, pops, reverb, thump, whoosh
from generate_sounds import RATE, Signal, at, envelope, finish, noise, sweep, timeline
from ultimate_sounds import (Sound, chord, choir, crack, falling, fizz, gurgle, mixed_noise, rising, shimmer,
                             soft_edges, surf, tremolo)

MOD_ID = "bubblegun"
DEFAULT_RESOURCES = Path("src/main/resources")
PREFIX = "tide"
LANGUAGES = ("en_us", "ru_ru")
PEAK = 0.8
"""Every take is normalised to this peak: room under full scale for the encoder."""

SOUNDS: dict[str, Sound] = {
    # Tidal Breaker
    "tide.hammer.equip": Sound(2, "Tidal Breaker hefted", "Взят Сокрушитель приливов", 16),
    "tide.hammer.idle": Sound(1, "Tidal Breaker hums with the sea", "Сокрушитель приливов гудит морем", 12),
    "tide.hammer.light_swing": Sound(3, "Hammer swings through water", "Молот рассекает воду", 16, (0.95, 1.0, 1.08)),
    "tide.hammer.heavy_swing": Sound(2, "Hammer heaves overhead", "Молот заносится над головой", 20),
    "tide.hammer.ground_impact": Sound(3, "Hammer slams the ground", "Молот бьёт о землю", 32),
    "tide.hammer.critical": Sound(2, "Deep water pulse", "Глубинный водяной импульс", 32),
    "tide.hammer.charge": Sound(1, "Whirlpool gathers round the hammer", "Вокруг молота собирается водоворот", 20),
    "tide.hammer.charged": Sound(1, "Hammer's water shell throbs", "Водяная оболочка молота пульсирует", 20),
    "tide.hammer.landing": Sound(2, "Landing wave", "Волна приземления", 24),
    "tide.hammer.pressure": Sound(3, "Ocean Pressure builds", "Нарастает Давление океана", 12, (1.0, 1.12, 1.26)),
    "tide.hammer.tidal_impact": Sound(2, "Tidal Impact", "Приливный удар", 48),
    "tide.hammer.ocean_breaker": Sound(1, "A crested wave rolls forward", "Вперёд катится волна с гребнем", 48),
    "tide.hammer.breaker_burst": Sound(2, "The wave bursts into bubbles", "Волна взрывается пузырями", 40),
    "tide.hammer.world_gather": Sound(1, "The sea gathers over the arena", "Над ареной собирается море", 96),
    "tide.hammer.world_impact": Sound(1, "World Tidebreaker strikes", "Удар Сокрушителя мира", 96),
    "tide.hammer.world_secondary": Sound(3, "Secondary tide blast", "Вторичный приливный взрыв", 48),
    "tide.hammer.soap_jet": Sound(3, "Soap solution jets up", "Взлетает струя мыльного раствора", 20),
    # Divine Tidebreaker
    "tide.bow.equip": Sound(2, "Divine Tidebreaker drawn", "Взят Божественный сокрушитель приливов", 16),
    "tide.bow.string_form": Sound(1, "A bowstring of water forms", "Формируется водяная тетива", 16),
    "tide.bow.draw": Sound(1, "Water bowstring creaks", "Скрипит водяная тетива", 16),
    "tide.bow.stage_condensation": Sound(1, "Water condenses on the arrow", "На стреле конденсируется вода", 16),
    "tide.bow.stage_bubbles": Sound(1, "A bubble sheath forms", "Формируется оболочка из пузырей", 16),
    "tide.bow.stage_compression": Sound(1, "Tide compresses into the arrow", "Прилив сжимается в стреле", 20),
    "tide.bow.stage_abyssal": Sound(1, "Abyssal pressure swells", "Нарастает давление бездны", 24),
    "tide.bow.stage_divine": Sound(1, "Divine awakening", "Божественное пробуждение", 32),
    "tide.bow.max_charge": Sound(1, "The tide is fully drawn", "Прилив натянут до предела", 32),
    "tide.bow.release": Sound(2, "Water arrow released", "Выпущена водяная стрела", 24),
    "tide.bow.release_full": Sound(1, "The tide spear is loosed", "Выпущено копьё прилива", 48),
    "tide.bow.flight": Sound(3, "Water arrow whistles", "Свистит водяная стрела", 16, (0.94, 1.0, 1.1)),
    "tide.bow.spear_flight": Sound(1, "Tide spear roars past", "Проносится копьё прилива", 48),
    "tide.bow.impact": Sound(3, "Water arrow hits", "Попадание водяной стрелы", 20),
    "tide.bow.prismatic_burst": Sound(2, "Prismatic tide bursts", "Взрыв призматического прилива", 24),
    "tide.bow.abyssal_hit": Sound(2, "Abyssal arrow pierces", "Пронзает стрела бездны", 24),
    "tide.bow.cataclysm": Sound(1, "Oceanic Cataclysm", "Океанический катаклизм", 96),
    "tide.bow.cataclysm_secondary": Sound(3, "Cataclysm aftershock", "Отголосок катаклизма", 48),
    "tide.bow.leviathan_form": Sound(1, "A leviathan of water forms", "Формируется левиафан из воды", 64),
    "tide.bow.leviathan_roar": Sound(1, "The leviathan roars", "Ревёт левиафан", 96),
    "tide.bow.leviathan_pass": Sound(3, "The leviathan surges through", "Левиафан прорывается насквозь", 40),
    "tide.bow.leviathan_jaws": Sound(1, "Water torrent from the jaws", "Поток воды из пасти", 64),
    "tide.bow.leviathan_break": Sound(1, "The leviathan bursts into bubbles", "Левиафан взрывается пузырями", 96),
    # The hammer's warrior-framework sounds (WeaponSounds.register("tidal_breaker"))
    "warrior.tidal_breaker.equip": Sound(1, "Tidal Breaker drawn", "Сокрушитель приливов в руке", 16),
    "warrior.tidal_breaker.swing": Sound(3, "Tidal Breaker swings", "Взмах Сокрушителя приливов", 16,
                                         (0.95, 1.0, 1.06)),
    "warrior.tidal_breaker.hit": Sound(3, "Tidal Breaker hits", "Удар Сокрушителя приливов", 16),
    "warrior.tidal_breaker.miss": Sound(1, "Tidal Breaker misses", "Сокрушитель приливов промахивается", 16),
    "warrior.tidal_breaker.crit": Sound(1, "Tidal Breaker strikes critically", "Критический удар Сокрушителя "
                                                                                 "приливов", 24),
    "warrior.tidal_breaker.charge": Sound(1, "Tidal Breaker charges", "Сокрушитель приливов заряжается", 16),
    "warrior.tidal_breaker.charged": Sound(1, "Tidal Breaker unleashes", "Сокрушитель приливов обрушивается", 24),
    "warrior.tidal_breaker.special": Sound(1, "Tidal Breaker special", "Особый удар Сокрушителя приливов", 32),
    "warrior.tidal_breaker.block": Sound(1, "Tidal Breaker blocks", "Сокрушитель приливов блокирует", 16),
    "warrior.tidal_breaker.parry": Sound(1, "Tidal Breaker parries", "Сокрушитель приливов парирует", 16),
}
"""Every sound by its event id (without the namespace): the two tide sets (``tide.hammer.*``, ``tide.bow.*``) and the
hammer's warrior-framework set (``warrior.tidal_breaker.*``, registered by ``WeaponSounds``)."""

WEAPON_KIT: dict[str, tuple[str, float]] = {
    "equip": ("equip", 1.0), "swing": ("light_swing", 1.0), "hit": ("ground_impact", 1.1),
    "miss": ("light_swing", 0.9), "crit": ("critical", 1.0), "charge": ("charge", 1.0),
    "charged": ("ground_impact", 0.85), "special": ("tidal_impact", 1.0), "block": ("landing", 1.15),
    "parry": ("pressure", 0.9),
}
"""The hammer's framework sounds, each made by one of the hammer's voices played at a pitch (a resampling)."""


# ---------------------------------------------------------------------------------------------------------------
# Shared voices
# ---------------------------------------------------------------------------------------------------------------

def mass(seconds: float, start_hz: float, end_hz: float, decay: float, total: int) -> Signal:
    """Weight: a falling low body fitted to a buffer."""
    return fit(thump(seconds, start_hz, end_hz, decay), total)


def splash(t: Signal, rng: np.random.Generator, low_hz: float, high_hz: float, decay: float) -> Signal:
    """Water thrown up: a band of noise bursting and fading."""
    return bandpass(noise(t, rng), low_hz, high_hz) * envelope(t, 0.01, decay)


def drag(t: Signal, rng: np.random.Generator, seconds: float, low_hz: float, high_hz: float) -> Signal:
    """Water dragged through the air: a wet whoosh with a gurgle under it."""
    out = fit(whoosh(rng, seconds, low_hz, high_hz, 0.08, 1.4), len(t)) * 1.4
    return out + gurgle(t, rng, 4, 200.0, 500.0, 0.05, seconds * 0.8, 0.25) * np.exp(-t / max(seconds, 1e-3))


def churn(t: Signal, rng: np.random.Generator, start_hz: float, end_hz: float | None = None) -> Signal:
    """A whirlpool: low noise swirling, its loudness turning round from ``start_hz`` to ``end_hz`` times a second."""
    rate = np.linspace(start_hz, start_hz if end_hz is None else end_hz, len(t))
    swirl = 0.6 + 0.4 * np.sin(2 * np.pi * np.cumsum(rate) / RATE)
    return bandpass(noise(t, rng), 120.0, 900.0) * swirl


def hum(t: Signal, frequencies: tuple[float, ...]) -> Signal:
    """A steady hum of sines."""
    out = np.zeros_like(t)
    for index, frequency in enumerate(frequencies):
        out += np.sin(2 * np.pi * frequency * t + index) / (index + 1)
    return out


# ---------------------------------------------------------------------------------------------------------------
# Tidal Breaker
# ---------------------------------------------------------------------------------------------------------------

def _hammer(cue: str, rng: np.random.Generator, take: int) -> Signal:
    shift = (1.0, 0.92, 1.08)[(take - 1) % 3]
    if cue == "equip":
        t = timeline(1.2)
        out = mass(0.6, 140.0 * shift, 60.0, 0.15, len(t)) * 0.8
        out += splash(t, rng, 300.0, 2600.0, 0.25) * 0.9
        out += chord(t, rng, 220.0 * shift, (1.0, 1.5, 2.0), 0.5) * 0.35
        return finish(reverb(out, 0.6, rng, 0.25), PEAK)
    if cue == "idle":
        seconds = 3.0
        t = timeline(seconds)
        out = hum(t, (73.4, 110.0, 146.8)) * 0.6 + churn(t, rng, 0.6) * 0.5
        out *= soft_edges(seconds, 0.6, 0.6)
        return finish(out, 0.5)
    if cue == "light_swing":
        t = timeline(0.55)
        out = drag(t, rng, 0.5, 500.0 * shift, 2800.0 * shift)
        return finish(out, PEAK * 0.9)
    if cue == "heavy_swing":
        t = timeline(0.95)
        out = drag(t, rng, 0.9, 250.0 * shift, 1800.0 * shift) * 1.3
        out += mass(0.9, 90.0, 55.0, 0.4, len(t)) * 0.4 * np.clip(t / 0.4, 0.0, 1.0)
        return finish(out, PEAK)
    if cue == "ground_impact":
        t = timeline(1.4)
        total = len(t)
        out = mass(1.2, 110.0 * shift, 40.0, 0.35, total) * 1.2
        out += crack(1.4, rng, 0.04) * 0.9
        out += splash(t, rng, 250.0, 3000.0, 0.4) * 1.2
        out += pops(total, rng, 8, 300.0, 900.0, 0.15, 0.9, 0.3)
        return finish(reverb(out, 0.7, rng, 0.3), PEAK)
    if cue == "critical":
        t = timeline(1.6)
        total = len(t)
        out = mass(1.4, 70.0 * shift, 30.0, 0.6, total) * 1.4
        out += sweep(t, 400.0 * shift, 90.0, 0.4) * envelope(t, 0.005, 0.3) * 0.5
        out += splash(t, rng, 150.0, 1400.0, 0.6) * 0.9
        return finish(reverb(out, 0.9, rng, 0.35), PEAK)
    if cue == "charge":
        seconds = 1.8
        t = timeline(seconds)
        rise = rising(seconds, 1.3)
        out = churn(t, rng, 1.5, 6.0) * rise * 1.4
        out += hum(t, (98.0, 147.0)) * rise * 0.4
        out += gurgle(t, rng, 12, 200.0, 650.0, 0.2, 1.5, 0.3) * rise
        return finish(out, PEAK * 0.9)
    if cue == "charged":
        seconds = 2.0
        t = timeline(seconds)
        throb = 0.55 + 0.45 * np.sin(2 * np.pi * 3.0 * t) ** 2
        out = hum(t, (82.4, 123.5, 164.8)) * throb * 0.7 + churn(t, rng, 3.0) * 0.5
        out *= soft_edges(seconds, 0.2, 0.4)
        return finish(out, PEAK * 0.8)
    if cue == "landing":
        t = timeline(1.0)
        total = len(t)
        out = mass(0.8, 120.0 * shift, 55.0, 0.25, total) + splash(t, rng, 300.0, 2600.0, 0.35) * 1.2
        out += pops(total, rng, 6, 400.0, 1000.0, 0.1, 0.6, 0.3)
        return finish(out, PEAK)
    if cue == "pressure":
        t = timeline(0.6)
        out = chord(t, rng, 523.3 * shift, (1.0, 1.5), 0.25) * 0.8 + fit(bubble_rise(rng, 0.5), len(t)) * 0.6
        return finish(out, PEAK * 0.7)
    if cue == "tidal_impact":
        seconds = 3.0
        t = timeline(seconds)
        total = len(t)
        out = mass(2.0, 85.0 * shift, 30.0, 0.7, total) * 1.4
        out += crack(seconds, rng, 0.06) * 1.0
        out += surf(t, rng, 2600.0, 0.9) * envelope(t, 0.05, 0.9) * 1.3
        out += at(crackles(timeline(1.2), rng) * falling(1.2, 0.5), 0.15, total) * 0.5
        out += pops(total, rng, 26, 250.0, 1200.0, 0.4, 2.2, 0.35)
        out += at(fizz(timeline(2.0), rng) * falling(2.0, 0.8), 0.8, total) * 0.3
        return finish(reverb(out, 1.0, rng, 0.3), PEAK)
    if cue == "ocean_breaker":
        seconds = 3.2
        t = timeline(seconds)
        out = surf(t, rng, 2400.0, 1.1) * soft_edges(seconds, 0.15, 0.7) * 2.0
        out += mass(1.0, 95.0, 50.0, 0.5, len(t)) * 0.8
        out += bandpass(noise(t, rng), 100.0, 600.0) * (0.6 + 0.4 * np.sin(2 * np.pi * 2.0 * t)) * 0.9
        out += pops(len(t), rng, 16, 300.0, 900.0, 0.3, seconds - 0.4, 0.25)
        return finish(out, PEAK)
    if cue == "breaker_burst":
        t = timeline(1.8)
        total = len(t)
        out = mass(1.0, 130.0 * shift, 50.0, 0.3, total) + splash(t, rng, 300.0, 3200.0, 0.5) * 1.3
        out += pops(total, rng, 30, 300.0, 1500.0, 0.05, 1.2, 0.45)
        return finish(reverb(out, 0.7, rng, 0.3), PEAK)
    if cue == "world_gather":
        seconds = 4.0
        t = timeline(seconds)
        rise = rising(seconds, 1.2)
        out = surf(t, rng, 1600.0, 0.4) * rise * 1.6 + hum(t, (55.0, 82.4, 110.0)) * rise * 0.7
        out += choir(t, 110.0, (1.0, 1.5, 2.0, 3.0)) * rise * 0.6
        out += gurgle(t, rng, 24, 150.0, 500.0, 0.5, 3.2, 0.35) * rise
        return finish(reverb(out, 1.4, rng, 0.35), PEAK)
    if cue == "world_impact":
        seconds = 5.0
        t = timeline(seconds)
        total = len(t)
        out = mass(3.0, 70.0, 24.0, 1.2, total) * 1.6
        out += mass(0.9, 200.0, 70.0, 0.25, total) * 0.8
        out += crack(seconds, rng, 0.08) * 1.2
        out += lowpass(noise(t, rng), 2400.0) * envelope(t, 0.01, 1.2) * 3.0
        out += surf(t, rng, 3000.0, 0.6) * envelope(t, 0.3, 2.0) * 1.6
        out += pops(total, rng, 50, 200.0, 1400.0, 0.4, 4.0, 0.3)
        return finish(reverb(out, 1.6, rng, 0.4), PEAK)
    if cue == "world_secondary":
        t = timeline(1.3)
        total = len(t)
        out = mass(0.8, 120.0 * shift, 50.0, 0.25, total) + splash(t, rng, 250.0, 2800.0, 0.4) * 1.2
        out += pops(total, rng, 10, 300.0, 1100.0, 0.1, 0.9, 0.3)
        return finish(out, PEAK * 0.9)
    t = timeline(0.9)
    out = splash(t, rng, 600.0 * shift, 4000.0, 0.25) * 1.2 + fizz(t, rng, 0.03) * falling(0.9, 0.35) * 0.5
    out += sweep(t, 500.0 * shift, 1400.0 * shift, 0.6) * envelope(t, 0.01, 0.15) * 0.3
    return finish(out, PEAK * 0.85)


def bubble_rise(rng: np.random.Generator, seconds: float) -> Signal:
    """A bubble rising through water: a plop climbing in pitch."""
    t = timeline(seconds)
    return sweep(t, 300.0 * rng.uniform(0.9, 1.1), 900.0, 0.7) * envelope(t, 0.01, seconds * 0.4)


def crackles(t: Signal, rng: np.random.Generator) -> Signal:
    """Water cracking over a surface: bright snaps crowding then thinning."""
    snaps = highpass(noise(t, rng), 2500.0) * (rng.uniform(0.0, 1.0, len(t)) < 0.01)
    return lowpass(snaps, 6000.0) * 6.0


# ---------------------------------------------------------------------------------------------------------------
# Divine Tidebreaker
# ---------------------------------------------------------------------------------------------------------------

def _bow(cue: str, rng: np.random.Generator, take: int) -> Signal:
    shift = (1.0, 1.07, 0.94)[(take - 1) % 3]
    if cue == "equip":
        t = timeline(1.0)
        out = chord(t, rng, 392.0 * shift, (1.0, 1.5, 2.0, 2.5), 0.45) * 0.6 + splash(t, rng, 800.0, 4000.0, 0.2)
        return finish(reverb(out, 0.6, rng, 0.3), PEAK)
    if cue == "string_form":
        t = timeline(1.0)
        out = sweep(t, 300.0, 900.0, 0.5) * rising(1.0, 0.8) * falling(1.0, 0.6) * 0.5
        out += shimmer(t, rng, 1800.0, 4200.0, 10, 0.8, 0.3) * 0.5
        out += gurgle(t, rng, 5, 400.0, 900.0, 0.0, 0.8, 0.2)
        return finish(out, PEAK * 0.8)
    if cue == "draw":
        seconds = 1.2
        t = timeline(seconds)
        out = bandpass(noise(t, rng), 200.0, 1200.0) * tremolo(t, 8.0, 18.0, 0.6) * rising(seconds, 1.0) * 0.8
        out += sweep(t, 180.0, 320.0, 1.0) * rising(seconds, 1.5) * 0.4
        return finish(out * soft_edges(seconds, 0.05, 0.1), PEAK * 0.8)
    if cue.startswith("stage_"):
        return _stage(cue[len("stage_"):], rng)
    if cue == "max_charge":
        seconds = 2.0
        t = timeline(seconds)
        out = choir(t, 261.6, (1.0, 1.25, 1.5, 2.0)) * envelope(t, 0.1, 1.2) * 0.9
        out += chord(t, rng, 523.3, (1.0, 1.5, 2.0), 0.9) * 0.5
        out += shimmer(t, rng, 2000.0, 5000.0, 16, 1.2, 0.4) * 0.5
        return finish(reverb(out, 1.0, rng, 0.35), PEAK)
    if cue == "release":
        t = timeline(0.8)
        out = fit(whoosh(rng, 0.6, 900.0 * shift, 5000.0, 0.01, 0.6), len(t)) * 1.3
        out += splash(t, rng, 600.0, 4000.0, 0.15) * 0.8 + mass(0.3, 200.0, 90.0, 0.08, len(t)) * 0.5
        return finish(out, PEAK)
    if cue == "release_full":
        seconds = 1.8
        t = timeline(seconds)
        out = fit(whoosh(rng, 1.2, 300.0, 3500.0, 0.02, 0.5), len(t)) * 1.6
        out += mass(1.2, 140.0, 45.0, 0.45, len(t)) * 1.0 + surf(t, rng, 2400.0, 1.2) * envelope(t, 0.02, 0.6)
        out += chord(t, rng, 293.7, (1.0, 1.5, 2.0), 0.8) * 0.4
        return finish(reverb(out, 0.9, rng, 0.3), PEAK)
    if cue == "flight":
        seconds = 1.0
        t = timeline(seconds)
        out = sweep(t, 1400.0 * shift, 900.0 * shift, 1.0) * soft_edges(seconds, 0.1, 0.3) * 0.4
        out += bandpass(noise(t, rng), 1500.0, 5000.0) * soft_edges(seconds, 0.1, 0.3) * 0.6
        return finish(out, PEAK * 0.7)
    if cue == "spear_flight":
        seconds = 2.4
        t = timeline(seconds)
        out = mixed_noise(t, rng, 600.0, 3000.0) * soft_edges(seconds, 0.2, 0.6) * 1.6
        out += hum(t, (110.0, 165.0)) * soft_edges(seconds, 0.3, 0.6) * 0.5
        out += pops(len(t), rng, 14, 400.0, 1200.0, 0.2, 2.0, 0.2)
        return finish(out, PEAK)
    if cue == "impact":
        t = timeline(0.8)
        total = len(t)
        out = splash(t, rng, 500.0 * shift, 3800.0, 0.18) * 1.3 + mass(0.3, 180.0, 80.0, 0.08, total) * 0.6
        out += pops(total, rng, 5, 500.0, 1300.0, 0.05, 0.5, 0.3)
        return finish(out, PEAK * 0.9)
    if cue == "prismatic_burst":
        t = timeline(1.2)
        total = len(t)
        out = splash(t, rng, 400.0, 3500.0, 0.3) * 1.2 + shimmer(t, rng, 1500.0, 4500.0, 12, 0.6, 0.3) * 0.6
        out += pops(total, rng, 16, 500.0, 1500.0, 0.05, 0.8, 0.4)
        return finish(out, PEAK)
    if cue == "abyssal_hit":
        t = timeline(1.0)
        total = len(t)
        out = mass(0.8, 90.0 * shift, 35.0, 0.3, total) * 1.3 + crack(1.0, rng, 0.03) * 0.9
        out += sweep(t, 700.0, 150.0, 0.5) * envelope(t, 0.005, 0.15) * 0.4
        return finish(reverb(out, 0.6, rng, 0.3), PEAK)
    if cue == "cataclysm":
        seconds = 5.5
        t = timeline(seconds)
        total = len(t)
        squeeze = sweep(t, 90.0, 300.0, 1.0) * np.clip(t / 0.45, 0.0, 1.0) * np.exp(-np.maximum(t - 0.45, 0.0)
                                                                                    / 0.02) * 0.8
        out = squeeze + at(crackles(timeline(0.4), rng), 0.25, total) * 0.6
        out += at(mass(3.0, 65.0, 22.0, 1.2, int(3.0 * RATE)), 0.5, total) * 1.6
        out += at(lowpass(noise(timeline(3.0), rng), 2600.0) * envelope(timeline(3.0), 0.01, 1.0), 0.5, total) * 3.0
        out += at(surf(timeline(4.0), rng, 3000.0, 0.7) * envelope(timeline(4.0), 0.3, 1.6), 0.8, total) * 1.5
        out += pops(total, rng, 60, 250.0, 1600.0, 1.2, 4.0, 0.3)
        out += at(fizz(timeline(3.0), rng) * falling(3.0, 1.2), 2.2, total) * 0.3
        return finish(reverb(out, 1.6, rng, 0.4), PEAK)
    if cue == "cataclysm_secondary":
        t = timeline(1.4)
        total = len(t)
        out = mass(0.9, 140.0 * shift, 55.0, 0.3, total) + splash(t, rng, 300.0, 3000.0, 0.45) * 1.2
        out += pops(total, rng, 12, 400.0, 1400.0, 0.1, 1.0, 0.35)
        return finish(out, PEAK * 0.9)
    if cue == "leviathan_form":
        seconds = 3.0
        t = timeline(seconds)
        rise = rising(seconds, 1.1)
        out = surf(t, rng, 1800.0, 0.5) * rise * 1.4 + choir(t, 98.0, (1.0, 1.5, 2.0)) * rise * 0.7
        out += gurgle(t, rng, 20, 150.0, 500.0, 0.2, 2.6, 0.35) * rise
        return finish(reverb(out, 1.2, rng, 0.35), PEAK)
    if cue == "leviathan_roar":
        seconds = 2.6
        t = timeline(seconds)
        growl = sweep(t, 70.0, 55.0, 1.0) * (0.6 + 0.4 * np.sin(2 * np.pi * 27.0 * t)) * envelope(t, 0.15, 1.2)
        out = growl * 1.4 + mixed_noise(t, rng, 500.0, 1500.0) * envelope(t, 0.1, 1.0) * 1.5
        out += choir(t, 73.4, (1.0, 1.5, 2.0)) * envelope(t, 0.2, 1.4) * 0.5
        return finish(reverb(out, 1.3, rng, 0.35), PEAK)
    if cue == "leviathan_pass":
        t = timeline(1.2)
        total = len(t)
        out = fit(whoosh(rng, 1.0, 200.0 * shift, 2000.0, 0.1, 1.2), total) * 1.4
        out += splash(t, rng, 300.0, 2800.0, 0.35) * 1.0 + pops(total, rng, 8, 300.0, 1000.0, 0.2, 0.8, 0.3)
        return finish(out, PEAK)
    if cue == "leviathan_jaws":
        seconds = 2.0
        t = timeline(seconds)
        out = mixed_noise(t, rng, 2000.0, 900.0) * soft_edges(seconds, 0.05, 0.5) * 2.0
        out += mass(0.6, 110.0, 60.0, 0.2, len(t)) * 0.8 + gurgle(t, rng, 18, 200.0, 700.0, 0.1, 1.6, 0.4)
        return finish(out, PEAK)
    seconds = 4.0
    t = timeline(seconds)
    total = len(t)
    out = mass(2.2, 80.0, 28.0, 0.9, total) * 1.4 + lowpass(noise(t, rng), 2200.0) * envelope(t, 0.01, 0.8) * 2.4
    out += pops(total, rng, 70, 200.0, 1500.0, 0.1, 3.2, 0.35)
    out += at(fizz(timeline(2.5), rng) * falling(2.5, 1.0), 1.2, total) * 0.35
    return finish(reverb(out, 1.4, rng, 0.35), PEAK)


def _stage(stage: str, rng: np.random.Generator) -> Signal:
    """One of the five charge stages, each a step up from the one before."""
    if stage == "condensation":
        t = timeline(1.0)
        out = pops(len(t), rng, 7, 1200.0, 2600.0, 0.0, 0.8, 0.4) + shimmer(t, rng, 2500.0, 4500.0, 5, 0.6) * 0.3
        return finish(out, PEAK * 0.7)
    if stage == "bubbles":
        t = timeline(1.0)
        out = pops(len(t), rng, 14, 500.0, 1400.0, 0.0, 0.8, 0.45) + chord(t, rng, 587.3, (1.0, 1.5), 0.4) * 0.3
        return finish(out, PEAK * 0.75)
    if stage == "compression":
        seconds = 1.2
        t = timeline(seconds)
        out = churn(t, rng, 4.0) * rising(seconds, 1.0) * 1.2 + sweep(t, 150.0, 260.0, 1.0) * 0.4
        out += chord(t, rng, 349.2, (1.0, 1.5, 2.0), 0.6) * 0.35
        return finish(out * soft_edges(seconds, 0.05, 0.2), PEAK * 0.8)
    if stage == "abyssal":
        seconds = 1.4
        t = timeline(seconds)
        out = hum(t, (55.0, 82.4, 110.0)) * rising(seconds, 0.8) * 0.8
        out += bandpass(noise(t, rng), 80.0, 500.0) * tremolo(t, 4.0, 10.0, 0.5) * 0.9
        out += chord(t, rng, 233.1, (1.0, 1.2, 1.5), 0.7) * 0.35
        return finish(out * soft_edges(seconds, 0.05, 0.3), PEAK * 0.85)
    seconds = 1.8
    t = timeline(seconds)
    out = choir(t, 329.6, (1.0, 1.25, 1.5, 2.0)) * envelope(t, 0.15, 1.0) * 0.9
    out += shimmer(t, rng, 2200.0, 5200.0, 14, 1.2, 0.4) * 0.5
    out += chord(t, rng, 659.3, (1.0, 1.5), 0.8) * 0.4
    return finish(reverb(out, 0.9, rng, 0.3), PEAK)


def _synth(name: str, rng: np.random.Generator, take: int) -> Signal:
    """One take of a sound by its event id."""
    if name.startswith("tide.hammer."):
        return _hammer(name[len("tide.hammer."):], rng, take)
    if name.startswith("tide.bow."):
        return _bow(name[len("tide.bow."):], rng, take)
    voice, pitch = WEAPON_KIT[name.rsplit(".", 1)[1]]
    return repitch(_hammer(voice, rng, take), pitch)


def repitch(signal: Signal, pitch: float) -> Signal:
    """The signal played faster (higher, shorter) or slower (lower, longer) by ``pitch``."""
    if abs(pitch - 1.0) < 1e-6 or len(signal) < 2:
        return signal
    positions = np.arange(0.0, len(signal) - 1, pitch)
    return np.interp(positions, np.arange(len(signal)), signal)


SYNTHS: dict[str, Callable[[np.random.Generator, int], Signal]] = {
    name: (lambda rng, take, name=name: _synth(name, rng, take)) for name in SOUNDS
}
"""How each sound is made, by name: a function of a seeded generator and the take (1-based)."""


# ---------------------------------------------------------------------------------------------------------------
# Files
# ---------------------------------------------------------------------------------------------------------------

def event_id(name: str) -> str:
    """A sound's event id without the namespace (the table's key, ``tide.hammer.equip``)."""
    return name


def subtitle_key(name: str) -> str:
    """A sound's subtitle key."""
    return f"subtitles.{MOD_ID}.{name}"


def sound_files(name: str) -> list[str]:
    """A sound's files under ``sounds/`` (without ``.ogg``): ``tide/hammer/<cue>``, ``tide/bow/<cue>`` or
    ``warrior/tidal_breaker/<kind>``."""
    takes = SOUNDS[name].takes
    path = name.replace(".", "/")
    return [path] if takes == 1 else [f"{path}_{take}" for take in range(1, takes + 1)]


def synthesize(name: str, take: int) -> Signal:
    """One take of a sound, seeded by its event and take.

    Raises:
        ValueError: if the synthesis produced no usable signal.
    """
    rng = np.random.default_rng(zlib.crc32(f"{event_id(name)}#{take}".encode("utf-8")))
    signal = SYNTHS[name](rng, take)
    if len(signal) == 0 or not np.all(np.isfinite(signal)):
        raise ValueError(f"{name} take {take}: the synthesis produced no usable signal")
    if float(np.max(np.abs(signal))) >= 1.0:
        raise ValueError(f"{name} take {take}: the signal would clip")
    return signal


def sounds_json_entry(name: str) -> dict:
    """A sound's ``sounds.json`` entry."""
    sound = SOUNDS[name]
    entries = []
    for index, file_name in enumerate(sound_files(name)):
        entry: dict = {"name": f"{MOD_ID}:{file_name}", "stream": False}
        if sound.reach is not None and sound.reach != 16:
            entry["attenuation_distance"] = sound.reach
        if sound.pitches:
            entry["pitch"] = sound.pitches[index % len(sound.pitches)]
        entries.append(entry)
    return {"subtitle": subtitle_key(name), "sounds": entries}


def update_sounds_json(path: Path) -> None:
    """Add (or replace) these events in sounds.json, drop ``tide.*`` events no longer made, keep the rest."""
    data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    for key in [key for key in data if key.startswith(PREFIX + ".") and key not in SOUNDS]:
        del data[key]
    for name in SOUNDS:
        data[event_id(name)] = sounds_json_entry(name)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def update_languages(folder: Path) -> None:
    """Add (or replace) the tide subtitles in every language file, keeping the rest."""
    for index, language in enumerate(LANGUAGES):
        path = folder / f"{language}.json"
        data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
        for name, sound in SOUNDS.items():
            text = (sound.english, sound.russian)[index]
            if text is not None:
                data[subtitle_key(name)] = text
        path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def write_sounds(assets: Path, force: bool) -> int:
    """Write the missing (or, with ``force``, every) Ogg file, the sounds.json entries and the subtitles.

    Returns:
        how many Ogg files were written.

    Raises:
        OSError: if ffmpeg is missing or a file cannot be written.
        ValueError: if a synthesis produced no usable signal.
    """
    from generate_sounds import write_ogg  # noqa: PLC0415 - only writing needs ffmpeg

    written = 0
    for name in SOUNDS:
        for take, file_name in enumerate(sound_files(name), start=1):
            path = assets / "sounds" / f"{file_name}.ogg"
            if path.exists() and not force:
                continue
            write_ogg(path, synthesize(name, take))
            written += 1
    update_sounds_json(assets / "sounds.json")
    update_languages(assets / "lang")
    return written


def check_sounds(assets: Path) -> list[str]:
    """What is missing or out of date: files, sounds.json entries and subtitles."""
    problems = []
    data = json.loads((assets / "sounds.json").read_text(encoding="utf-8"))
    for name in SOUNDS:
        if data.get(event_id(name)) != sounds_json_entry(name):
            problems.append(f"sounds.json: {event_id(name)} is missing or out of date")
        for file_name in sound_files(name):
            if not (assets / "sounds" / f"{file_name}.ogg").is_file():
                problems.append(f"missing sounds/{file_name}.ogg")
    for index, language in enumerate(LANGUAGES):
        texts = json.loads((assets / "lang" / f"{language}.json").read_text(encoding="utf-8"))
        for name, sound in SOUNDS.items():
            wanted = (sound.english, sound.russian)[index]
            if wanted is not None and texts.get(subtitle_key(name)) != wanted:
                problems.append(f"{language}: the subtitle of {name} is missing or out of date")
    return problems


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Synthesize the tide weapons' sounds.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    parser.add_argument("--force", action="store_true", help="rewrite every Ogg file, even those already there")
    parser.add_argument("--check", action="store_true", help="only check that everything is there (writes nothing)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    assets = args.resources / "assets" / MOD_ID
    try:
        if args.check:
            problems = check_sounds(assets)
            for problem in problems:
                print(problem, file=sys.stderr)
            return 1 if problems else 0
        written = write_sounds(assets, args.force)
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    files = sum(sound.takes for sound in SOUNDS.values())
    print(f"{len(SOUNDS)} tide sounds ({files} files), {written} written")
    return 0


if __name__ == "__main__":
    sys.exit(main())
