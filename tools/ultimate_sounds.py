#!/usr/bin/env python3
"""The sounds of the two ultimate abilities (``bubblegun:ultimate.*``) and of their selection screen.

Every sound is layered from the same few voices so the two abilities sound like one mod and still apart: a low
bass (sub booms, drones), the strike (cracks, thumps), air (whooshes, whistles, roars), magical resonance (struck
bells and chords, shimmering partials), soap (pops, plops) and liquid and foam (gushes, gurgles, fizz), ending in a
fading hum. Bubble Apocalypse is bright and airy - rising whistles, a choir over the meteor, a huge wet blast;
Abyssal Singularity is low and pulling - a beating hum, suction, an implosion and a dark minor chord when it erupts.

Every take is seeded by its event and take, so a file only changes when its synthesis does; signals are normalised
under full scale (``finish``) so nothing clips. Ogg files are written only when missing unless ``--force``, because
Vorbis files are not byte-identical between encodings; ``sounds.json`` entries and the subtitles in every language
file are rewritten each run.

Usage:
    python3 tools/ultimate_sounds.py [--resources DIR] [--force] [--check]
"""

from __future__ import annotations

import argparse
import json
import sys
import zlib
from dataclasses import dataclass
from pathlib import Path
from typing import Callable

import numpy as np

from generate_ranger_sounds import bandpass, bubble_pop, crackle, fit, highpass, lowpass, pops, reverb, thump, whoosh
from generate_sounds import RATE, Signal, at, bell, envelope, finish, noise, sweep, timeline

MOD_ID = "bubblegun"
DEFAULT_RESOURCES = Path("src/main/resources")
PREFIX = "ultimate"
LANGUAGES = ("en_us", "ru_ru")


@dataclass(frozen=True)
class Sound:
    """One sound event.

    takes:       how many files it has (the game picks one at random)
    english:     its subtitle in English, or None for interface sounds (they have none)
    russian:     its subtitle in Russian, or None
    reach:       how far it is heard, blocks (``attenuation_distance``; the game's default is 16), or None for
                 interface sounds
    pitches:     the pitch each take is played at (a spread of pitch for sounds heard many times at once), or empty
                 for all at 1
    """

    takes: int
    english: str | None
    russian: str | None
    reach: int | None
    pitches: tuple[float, ...] = ()


SOUNDS: dict[str, Sound] = {
    "cast": Sound(2, "Ultimate power awakens", "Пробуждается ультимативная сила", 24),
    "world_hush": Sound(1, "The world falls silent", "Мир затихает", 24),
    "energy_form": Sound(2, "Energy gathers", "Собирается энергия", 48),
    "power_rise": Sound(1, "Power rises", "Сила нарастает", 40),
    "meteor_appear": Sound(1, "Giant bubble forms in the sky", "В небе формируется гигантский пузырь", 80),
    "meteor_fall": Sound(1, "Bubble meteor roars down", "Ревёт падающий пузырь-метеорит", 80),
    "meteor_whistle": Sound(2, "Meteor whistles", "Свист метеорита", 80),
    "main_explosion": Sound(3, "Bubble meteor explodes", "Взрыв пузыря-метеорита", 96),
    "shell_rupture": Sound(2, "Giant shell shatters", "Гигантская оболочка разлетается", 64),
    "shatter_launch": Sound(2, "Bubbles are flung out", "Вылетают пузыри", 48),
    "shatter_explode": Sound(3, "Large bubble bursts", "Лопается большой пузырь", 48),
    "multiply_launch": Sound(2, "Bubble splits", "Пузырь делится", 24),
    "multiply_pop": Sound(3, "Bubble pops", "Хлопок пузыря", 32),
    "bloom_pop": Sound(4, "Tiny bubbles pop", "Лопаются мелкие пузырьки", 16, (0.9, 1.0, 1.12, 1.26)),
    "spill": Sound(2, "Bubble liquid spills", "Разливается пузырьковая жидкость", 32),
    "foam_settle": Sound(2, "Foam settles", "Оседает пена", 32),
    "singularity_seed": Sound(1, "Dark bubble appears", "Появляется тёмный пузырь", 48),
    "singularity_hum": Sound(1, "Singularity hums", "Гудит сингулярность", 48),
    "singularity_pull": Sound(1, "Singularity pulls everything in", "Сингулярность затягивает всё вокруг", 64),
    "singularity_collapse": Sound(1, "Singularity collapses", "Сингулярность схлопывается", 64),
    "singularity_release": Sound(2, "Abyssal eruption", "Бездонное извержение", 96),
    "fade": Sound(2, "Energy fades", "Энергия затухает", 48),
    "ui_open": Sound(1, None, None, None),
    "ui_hover": Sound(2, None, None, None),
    "ui_select": Sound(1, None, None, None),
    "ui_confirm": Sound(1, None, None, None),
    # Ocean God
    "ocean_god.activation": Sound(2, "The ocean answers a call", "Океан отвечает на зов", 32),
    "ocean_god.charge": Sound(1, "The tide rises", "Поднимается прилив", 40),
    "ocean_god.formation": Sound(1, "The Ocean Gate opens", "Открываются Врата океана", 80),
    "ocean_god.motion": Sound(1, "A colossal wave roars", "Ревёт исполинская волна", 96),
    "ocean_god.impact": Sound(2, "The wave crashes down", "Волна обрушивается", 96),
    "ocean_god.secondary": Sound(3, "A water jet bursts", "Вырывается струя воды", 40),
    "ocean_god.ending": Sound(1, "The water drains away", "Вода отступает", 40),
    # Gate of a Thousand Bubbles
    "thousand_gate.activation": Sound(1, "A thousand gates answer", "Отзываются тысячи врат", 48),
    "thousand_gate.charge": Sound(1, "Every portal gathers power", "Все порталы набирают силу", 64),
    "thousand_gate.formation": Sound(3, "A portal opens", "Открывается портал", 48),
    "thousand_gate.motion": Sound(3, "A bubble shot flies", "Летит пузырьковый снаряд", 24, (0.92, 1.0, 1.1)),
    "thousand_gate.impact": Sound(2, "The judgment strikes", "Удар суда", 96),
    "thousand_gate.secondary": Sound(3, "Coloured bubbles burst", "Лопаются цветные пузыри", 32),
    "thousand_gate.ending": Sound(1, "The gates close", "Врата закрываются", 48),
    # Heaven's Drop
    "heavens_drop.activation": Sound(1, "The heavens open", "Разверзаются небеса", 64),
    "heavens_drop.charge": Sound(1, "Lights align in the sky", "Огни выстраиваются в небе", 80),
    "heavens_drop.formation": Sound(1, "A dome of water hums above", "Над головой гудит водяной купол", 96),
    "heavens_drop.motion": Sound(3, "A water meteor falls", "Падает водяной метеор", 48),
    "heavens_drop.impact": Sound(3, "A water meteor lands", "Падение водяного метеора", 48),
    "heavens_drop.secondary": Sound(2, "The divine meteor crashes", "Удар божественного метеора", 96),
    "heavens_drop.ending": Sound(1, "Rain falls from the fading dome", "Из гаснущего купола падает дождь", 48),
    # Hands of the Abyss
    "abyss_hands.activation": Sound(1, "The abyss stirs", "Пробуждается бездна", 40),
    "abyss_hands.charge": Sound(1, "Dark pools open", "Открываются тёмные омуты", 32),
    "abyss_hands.formation": Sound(2, "A giant hand rises", "Поднимается гигантская рука", 40),
    "abyss_hands.motion": Sound(3, "A hand of water moves", "Движется водяная рука", 24),
    "abyss_hands.impact": Sound(3, "A hand slams down", "Рука обрушивается", 40),
    "abyss_hands.secondary": Sound(2, "The hands crush together", "Руки смыкаются", 80),
    "abyss_hands.ending": Sound(1, "The hands sink away", "Руки погружаются обратно", 32),
}
"""Every sound by its name (``ultimate.<name>``; the expansion's four have their own sets, ``<id>.<cue>``)."""
EXPANSION_CUES = ("activation", "charge", "formation", "motion", "impact", "secondary", "ending")
"""The cues every expansion ultimate has its own sound for (docs/ULTIMATES_EXPANSION.md)."""
EXPANSION_IDS = ("ocean_god", "thousand_gate", "heavens_drop", "abyss_hands")


# ---------------------------------------------------------------------------------------------------------------
# Voices
# ---------------------------------------------------------------------------------------------------------------

def rising(seconds: float, power: float = 1.5) -> Signal:
    """An envelope climbing from silence to full over the whole length."""
    t = timeline(seconds)
    return (t / max(seconds, 1e-3)) ** power


def falling(seconds: float, decay: float) -> Signal:
    """An exponential fade over the whole length (``decay``: time constant, seconds)."""
    return np.exp(-timeline(seconds) / max(decay, 1e-3))


def soft_edges(seconds: float, attack: float, release: float) -> Signal:
    """Full in the middle, ramping in over ``attack`` and out over ``release`` seconds (so repeats blend)."""
    t = timeline(seconds)
    return np.clip(t / max(attack, 1e-3), 0.0, 1.0) * np.clip((seconds - t) / max(release, 1e-3), 0.0, 1.0)


def chord(t: Signal, rng: np.random.Generator, base_hz: float, ratios: tuple[float, ...], decay: float) -> Signal:
    """Bells struck together: magical resonance."""
    out = np.zeros_like(t)
    for ratio in ratios:
        out += bell(t, base_hz * ratio, (1.0, 2.0, 3.0), decay, rng)
    return out / max(1, len(ratios))


def choir(t: Signal, base_hz: float, ratios: tuple[float, ...], vibrato_hz: float = 5.0) -> Signal:
    """Sustained voices: detuned sines with a gentle vibrato (to be shaped by an envelope)."""
    out = np.zeros_like(t)
    for index, ratio in enumerate(ratios):
        wobble = 1.0 + 0.004 * np.sin(2 * np.pi * (vibrato_hz + 0.3 * index) * t)
        for detune in (0.997, 1.003):
            out += np.sin(2 * np.pi * np.cumsum(np.full_like(t, base_hz * ratio * detune) * wobble) / RATE)
    return out / max(1, 2 * len(ratios))


def shimmer(t: Signal, rng: np.random.Generator, low_hz: float, high_hz: float, strikes: int, spread: float,
            decay: float = 0.4) -> Signal:
    """Glassy partials struck at random times within ``spread`` seconds: sparkle, a film catching the light."""
    total = len(t)
    out = np.zeros(total)
    for _ in range(strikes):
        length = timeline(min(decay * 4.0, max(0.05, t[-1] if total else 0.05)))
        partial = bell(length, rng.uniform(low_hz, high_hz), (1.0, 2.76), decay, rng)
        out += at(partial, rng.uniform(0.0, spread), total) * rng.uniform(0.4, 1.0)
    return out


def fizz(t: Signal, rng: np.random.Generator, density: float = 0.02) -> Signal:
    """Foam: bright noise broken into grains by sparse crackle."""
    grain = np.abs(crackle(t, rng, density, 2000.0))
    grain = grain / (float(np.max(grain)) or 1.0)
    return highpass(noise(t, rng), 3500.0) * (0.35 + grain)


def gurgle(t: Signal, rng: np.random.Generator, count: int, low_hz: float, high_hz: float, start: float,
           spread: float, gain: float = 0.6) -> Signal:
    """Liquid moving: deep bubbly plops at random times over a soft wash of low noise."""
    total = len(t)
    out = pops(total, rng, count, low_hz, high_hz, start, spread, gain)
    out += lowpass(noise(t, rng), 900.0) * 0.4
    return out


def crack(seconds: float, rng: np.random.Generator, decay: float = 0.05) -> Signal:
    """The strike's front: a sharp bright burst."""
    t = timeline(seconds)
    return highpass(noise(t, rng), 1800.0) * envelope(t, 0.0008, decay)


def mixed_noise(t: Signal, rng: np.random.Generator, low_cut: float, high_cut: float) -> Signal:
    """Noise whose brightness glides from ``low_cut`` to ``high_cut`` hertz over its length (a roar opening up)."""
    start = lowpass(noise(t, rng), low_cut)
    end = lowpass(noise(t, rng), high_cut)
    mix = np.linspace(0.0, 1.0, len(t))
    return start * (1.0 - mix) + end * mix


def tremolo(t: Signal, start_hz: float, end_hz: float, depth: float) -> Signal:
    """An amplitude wobble quickening from ``start_hz`` to ``end_hz`` (soap film trembling)."""
    frequency = np.linspace(start_hz, end_hz, len(t))
    return 1.0 - depth * 0.5 * (1.0 + np.sin(2 * np.pi * np.cumsum(frequency) / RATE))


# ---------------------------------------------------------------------------------------------------------------
# Bubble Apocalypse
# ---------------------------------------------------------------------------------------------------------------

def _cast(rng: np.random.Generator, take: int) -> Signal:
    seconds = 1.3
    t = timeline(seconds)
    total = len(t)
    base = (392.0, 440.0)[(take - 1) % 2]
    out = chord(t, rng, base, (1.0, 1.25, 1.5, 2.0), 0.7) * np.clip(t / 0.25, 0.0, 1.0)
    out += sweep(t, 300.0, 1200.0, 0.7) * envelope(t, 0.05, 0.3) * 0.25
    out += fit(whoosh(rng, 0.9, 500.0, 6000.0, attack=0.25, glide=1.5), total) * 0.6
    out += at(bubble_pop(0.15, 700.0, rng, 0.5), 0.04, total) * 0.6
    out += shimmer(t, rng, 2500.0, 5000.0, 8, 0.6, 0.25) * 0.4
    return finish(reverb(out, 0.6, rng, 0.25), 0.8)


def _world_hush(rng: np.random.Generator) -> Signal:
    seconds = 2.2
    t = timeline(seconds)
    swell = np.minimum(1.0, t / 0.6) * np.exp(-np.maximum(t - 0.6, 0.0) / 0.55)
    air = mixed_noise(t, rng, 3000.0, 180.0) * swell
    pressure = (np.sin(2 * np.pi * 38.0 * t) + 0.5 * np.sin(2 * np.pi * 71.0 * t)) * rising(seconds, 0.8) \
        * np.clip((seconds - t) / 0.4, 0.0, 1.0) * 0.3
    return finish(air * 1.6 + pressure, 0.6)


def _energy_form(rng: np.random.Generator, take: int) -> Signal:
    seconds = 2.0
    t = timeline(seconds)
    total = len(t)
    scale = ((1.0, 1.125, 1.25, 1.5, 1.667, 2.0, 2.25, 2.5), (1.0, 1.2, 1.333, 1.5, 1.8, 2.0, 2.4, 2.667))
    base = (330.0, 294.0)[(take - 1) % 2]
    out = np.zeros(total)
    for index, ratio in enumerate(scale[(take - 1) % 2]):
        out += at(bell(timeline(0.6), base * ratio, (1.0, 2.0, 3.0), 0.25, rng), 0.12 + 0.17 * index, total) * 0.5
    out += choir(t, base * 0.5, (1.0, 1.5, 2.0)) * rising(seconds, 1.2) * 0.8
    out += crackle(t, rng, 0.004, 6000.0) * rising(seconds) * 0.6
    return finish(out, 0.7)


def _power_rise(rng: np.random.Generator) -> Signal:
    seconds = 2.0
    t = timeline(seconds)
    rise = rising(seconds, 1.5)
    drone = (0.7 * sweep(t, 45.0, 110.0, 0.8) + 0.8 * sweep(t, 90.0, 220.0, 0.8)
             + 0.6 * sweep(t, 135.0, 330.0, 0.8) + 0.35 * sweep(t, 180.0, 440.0, 0.8))
    rumble = bandpass(noise(t, rng), 60.0, 700.0) * 1.8
    return finish((drone + rumble) * rise * tremolo(t, 4.0, 12.0, 0.35), 0.75)


def _meteor_appear(rng: np.random.Generator) -> Signal:
    seconds = 1.8
    t = timeline(seconds)
    total = len(t)
    out = fit(thump(1.4, 80.0, 34.0, 0.5), total) * 1.0
    voices = choir(t, 220.0, (1.0, 1.5, 2.0, 2.5)) * np.minimum(1.0, t / 0.3) * falling(seconds, 0.9)
    out += voices * 1.8
    out += sweep(t, 120.0, 60.0, 0.5) * envelope(t, 0.01, 0.4) * 0.8
    out += shimmer(t, rng, 2000.0, 4500.0, 14, 1.0, 0.35) * 0.5
    return finish(reverb(out, 1.0, rng, 0.3), 0.86)


def _meteor_fall(rng: np.random.Generator) -> Signal:
    seconds = 2.6
    t = timeline(seconds)
    rise = rising(seconds, 1.3)
    roar = mixed_noise(t, rng, 200.0, 1400.0) * 2.5
    sub = sweep(t, 30.0, 46.0) * 0.8
    return finish((roar + sub) * rise * tremolo(t, 6.0, 14.0, 0.25), 0.85)


def _meteor_whistle(rng: np.random.Generator, take: int) -> Signal:
    seconds = 2.5
    t = timeline(seconds)
    start, end = ((600.0, 1500.0), (700.0, 1800.0))[(take - 1) % 2]
    tone = sweep(t, start, end, 1.5) * 0.5
    air = bandpass(noise(t, rng), start * 1.2, end * 1.8) * 0.9
    return finish((tone + air) * rising(seconds, 1.6), 0.6)


def _main_explosion(rng: np.random.Generator, take: int) -> Signal:
    seconds = 4.5
    t = timeline(seconds)
    total = len(t)
    shift = (0.9, 1.0, 1.1)[(take - 1) % 3]
    out = fit(thump(2.5, 70.0 * shift, 26.0, 0.8), total) * 1.1
    out += fit(thump(0.9, 170.0 * shift, 70.0, 0.25), total) * 0.9
    out += fit(crack(0.4, rng, 0.05), total) * 1.5
    out += lowpass(noise(t, rng), 1500.0) * envelope(t, 0.005, 0.5) * 4.0
    out += bandpass(noise(t, rng), 200.0, 1500.0) * envelope(t, 0.02, 1.0) * 2.5
    out += fit(whoosh(rng, 2.0, 150.0, 3000.0, attack=0.02, glide=0.5), total)
    out += at(chord(timeline(3.5), rng, 196.0 * shift, (1.0, 1.5, 2.0, 3.0), 2.0), 0.05, total) * 0.5
    out += pops(total, rng, 40, 300.0, 1500.0, 0.1, 2.5, 0.35)
    foam = fizz(timeline(3.6), rng) * np.minimum(1.0, timeline(3.6) / 0.3) * falling(3.6, 1.5)
    out += at(foam, 0.4, total) * 0.35
    out += np.sin(2 * np.pi * 55.0 * shift * t) * falling(seconds, 1.5) * 0.3
    return finish(reverb(out, 1.2, rng, 0.35), 0.88)


def _shell_rupture(rng: np.random.Generator, take: int) -> Signal:
    seconds = 1.6
    t = timeline(seconds)
    total = len(t)
    low = (1800.0, 1600.0)[(take - 1) % 2]
    out = shimmer(t, rng, low, low * 2.4, 16, 0.3, 0.4)
    grain = 0.6 + 0.4 * np.abs(np.sin(2 * np.pi * rng.uniform(30.0, 60.0) * t))
    out += bandpass(noise(t, rng), 1500.0, 6000.0) * grain * envelope(t, 0.005, 0.25) * 1.2
    out += lowpass(noise(t, rng), 2500.0) * envelope(t, 0.01, 0.3) * 0.8
    out += pops(total, rng, 12, 500.0, 1600.0, 0.05, 0.8, 0.4)
    return finish(out, 0.85)


def _shatter_launch(rng: np.random.Generator) -> Signal:
    seconds = 1.0
    t = timeline(seconds)
    total = len(t)
    out = fit(whoosh(rng, 0.8, 300.0, 4000.0, attack=0.05, glide=2.0), total)
    out += pops(total, rng, 6, 500.0, 1200.0, 0.02, 0.4, 0.5)
    out += sweep(t, 300.0, 900.0, 0.6) * envelope(t, 0.01, 0.2) * 0.3
    out += fit(thump(0.3, 140.0, 60.0, 0.08), total) * 0.8
    return finish(out, 0.7)


def _shatter_explode(rng: np.random.Generator, take: int) -> Signal:
    seconds = 1.6
    t = timeline(seconds)
    total = len(t)
    shift = (0.9, 1.0, 1.12)[(take - 1) % 3]
    out = fit(thump(0.8, 140.0 * shift, 50.0, 0.2), total) * 1.0
    out += bandpass(noise(t, rng), 200.0, 1800.0) * envelope(t, 0.004, 0.3) * 1.6
    out += fit(crack(0.2, rng, 0.03), total)
    out += lowpass(noise(t, rng), 3000.0) * envelope(t, 0.003, 0.2) * 1.2
    out += pops(total, rng, 10, 400.0 * shift, 1300.0 * shift, 0.03, 0.6, 0.45)
    out += bell(t, 880.0 * shift, (1.0, 1.5, 2.0), 0.5, rng) * 0.3
    out += fizz(t, rng) * envelope(t, 0.1, 0.4) * 0.25
    return finish(reverb(out, 0.5, rng, 0.25), 0.85)


def _multiply_launch(rng: np.random.Generator, take: int) -> Signal:
    seconds = 0.6
    t = timeline(seconds)
    total = len(t)
    shift = (1.0, 1.15)[(take - 1) % 2]
    out = sweep(t, 500.0 * shift, 1500.0 * shift, 0.7) * envelope(t, 0.005, 0.12) * 0.6
    out += pops(total, rng, 2, 700.0, 1100.0, 0.0, 0.1, 0.6)
    out += highpass(noise(t, rng), 3000.0) * envelope(t, 0.001, 0.01) * 0.5
    return finish(out, 0.6)


def _multiply_pop(rng: np.random.Generator, take: int) -> Signal:
    seconds = 0.8
    t = timeline(seconds)
    total = len(t)
    hz = (320.0, 380.0, 440.0)[(take - 1) % 3]
    out = fit(bubble_pop(0.3, hz, rng, 0.6), total) * 1.4
    out += lowpass(noise(t, rng), 2000.0) * envelope(t, 0.002, 0.08) * 0.8
    out += fizz(t, rng) * envelope(t, 0.02, 0.35) * 0.25
    out += fit(thump(0.2, 160.0, 70.0, 0.05), total) * 0.6
    return finish(out, 0.75)


def _bloom_pop(rng: np.random.Generator, take: int) -> Signal:
    seconds = 0.25
    t = timeline(seconds)
    total = len(t)
    hz = (1000.0, 1150.0, 1300.0, 1450.0)[(take - 1) % 4]
    out = fit(bubble_pop(0.2, hz, rng, 0.5), total)
    out += bell(t, hz * 2.4, (1.0, 2.0), 0.05, rng) * 0.3
    return finish(out, 0.6)


def _spill(rng: np.random.Generator, take: int) -> Signal:
    seconds = 2.5
    t = timeline(seconds)
    low = (200.0, 170.0)[(take - 1) % 2]
    gush = lowpass(noise(t, rng), 1200.0) * envelope(t, 0.05, 0.8) * 2.0
    slosh = 1.0 - 0.3 * (0.5 + 0.5 * np.sin(2 * np.pi * 3.0 * t))
    out = gush * slosh + gurgle(t, rng, 25, low, low * 3.0, 0.1, 2.2, 0.5)
    out += highpass(noise(t, rng), 4000.0) * envelope(t, 0.01, 0.25) * 0.4
    return finish(out, 0.75)


def _foam_settle(rng: np.random.Generator, take: int) -> Signal:
    seconds = 3.0
    t = timeline(seconds)
    total = len(t)
    density = (0.02, 0.03)[(take - 1) % 2]
    out = fizz(t, rng, density) * np.minimum(1.0, t / 0.2) * falling(seconds, 1.2)
    out += pops(total, rng, 20, 1200.0, 2600.0, 0.1, 2.6, 0.15)
    out += lowpass(noise(t, rng), 600.0) * falling(seconds, 1.0) * 0.3
    return finish(out, 0.6)


def _fade(rng: np.random.Generator, take: int) -> Signal:
    seconds = 3.2
    t = timeline(seconds)
    base = (110.0, 98.0)[(take - 1) % 2]
    drone = (0.6 * np.sin(2 * np.pi * base * t) + 0.7 * np.sin(2 * np.pi * base * 1.5 * t)
             + 0.8 * np.sin(2 * np.pi * (base * 2.0 + 0.7) * t) + 0.4 * np.sin(2 * np.pi * (base * 3.0 - 0.5) * t))
    out = drone * np.minimum(1.0, t / 0.3) * falling(seconds, 1.1)
    out += shimmer(t, rng, 1500.0, 3500.0, 7, 2.2, 0.6) * falling(seconds, 1.4) * 0.5
    return finish(out, 0.55)


# ---------------------------------------------------------------------------------------------------------------
# Abyssal Singularity
# ---------------------------------------------------------------------------------------------------------------

def _singularity_seed(rng: np.random.Generator) -> Signal:
    seconds = 1.4
    t = timeline(seconds)
    total = len(t)
    out = sweep(t, 180.0, 50.0, 0.5) * envelope(t, 0.005, 0.3) * 1.2
    out += np.sin(2 * np.pi * 35.0 * t) * rising(seconds, 0.7) * np.clip((seconds - t) / 0.3, 0.0, 1.0) * 0.8
    out += shimmer(t, rng, 1200.0, 3000.0, 10, 0.4, 0.3)[::-1] * 0.5
    out += highpass(noise(t, rng), 3000.0) * envelope(t, 0.0005, 0.006) * 0.4
    return finish(out, 0.75)


def _singularity_hum(rng: np.random.Generator) -> Signal:
    seconds = 2.0
    t = timeline(seconds)
    wobble = 1.0 + 0.15 * np.sin(2 * np.pi * 0.7 * t)
    hum = (np.sin(2 * np.pi * 55.0 * t) + np.sin(2 * np.pi * 58.5 * t) + 0.9 * np.sin(2 * np.pi * 110.0 * t)
           + 0.7 * np.sin(2 * np.pi * 165.5 * t) + 0.45 * np.sin(2 * np.pi * 220.7 * t)
           + 0.25 * np.sin(2 * np.pi * 331.0 * t)) * wobble
    hum += bandpass(noise(t, rng), 80.0, 600.0) * 1.5
    return finish(hum * soft_edges(seconds, 0.2, 0.3), 0.7)


def _singularity_pull(rng: np.random.Generator) -> Signal:
    seconds = 2.6
    t = timeline(seconds)
    rise = rising(seconds, 1.2)
    suction = (bandpass(noise(t, rng), 200.0, 800.0) * (1.0 - np.linspace(0.0, 1.0, len(t)))
               + bandpass(noise(t, rng), 800.0, 3000.0) * np.linspace(0.0, 1.0, len(t))) * 2.0
    drone = sweep(t, 50.0, 90.0, 0.8) * 0.7
    return finish((suction + drone) * rise * tremolo(t, 5.0, 20.0, 0.4), 0.8)


def _singularity_collapse(rng: np.random.Generator) -> Signal:
    seconds = 1.1
    t = timeline(seconds)
    total = len(t)
    inhale = fit(whoosh(rng, 1.0, 200.0, 5000.0, attack=0.05, glide=1.6), total)[::-1] * 1.2
    fall = sweep(t, 400.0, 40.0, 0.6) * rising(seconds, 2.0) * 0.8
    snap = at(highpass(noise(timeline(0.03), rng), 2500.0) * np.exp(-timeline(0.03) / 0.005), 1.0, total) * 1.5
    out = inhale + fall + snap
    out *= np.clip((seconds - t) / 0.08, 0.0, 1.0)
    return finish(out, 0.85)


def _singularity_release(rng: np.random.Generator, take: int) -> Signal:
    seconds = 4.0
    t = timeline(seconds)
    total = len(t)
    shift = (1.0, 0.92)[(take - 1) % 2]
    out = fit(thump(2.4, 55.0 * shift, 22.0, 0.8), total) * 1.2
    out += fit(thump(0.8, 140.0 * shift, 55.0, 0.25), total) * 0.8
    out += fit(crack(0.3, rng, 0.04), total)
    out += lowpass(noise(t, rng), 1100.0) * envelope(t, 0.004, 0.6) * 3.5
    out += bandpass(noise(t, rng), 150.0, 1200.0) * envelope(t, 0.02, 1.1) * 2.0
    out += choir(t, 146.8 * shift, (1.0, 1.2, 1.5, 1.8)) * np.minimum(1.0, t / 0.08) * falling(seconds, 1.6) * 1.2
    arpeggio = np.zeros(total)
    for index, ratio in enumerate((4.0, 3.6, 3.0, 2.4, 2.0, 1.8, 1.5)):
        arpeggio += at(bell(timeline(0.8), 293.6 * shift * ratio, (1.0, 2.0), 0.3, rng), 0.1 + 0.12 * index, total)
    out += arpeggio * 0.3
    out += pops(total, rng, 50, 250.0, 1400.0, 0.15, 3.0, 0.3)
    out += fit(whoosh(rng, 2.2, 120.0, 2600.0, attack=0.02, glide=0.4), total)
    return finish(reverb(out, 1.4, rng, 0.35), 0.88)


# ---------------------------------------------------------------------------------------------------------------
# The selection screen
# ---------------------------------------------------------------------------------------------------------------

def _ui_open(rng: np.random.Generator) -> Signal:
    seconds = 0.55
    t = timeline(seconds)
    total = len(t)
    out = np.zeros(total)
    for index, hz in enumerate((1046.5, 1318.5, 1568.0)):
        out += at(bell(timeline(0.4), hz, (1.0, 2.0, 3.0), 0.15, rng), 0.06 * index, total) * 0.6
    out += fit(whoosh(rng, 0.4, 800.0, 6000.0, attack=0.12, glide=1.4), total) * 0.4
    out += fit(bubble_pop(0.12, 900.0, rng, 0.4), total) * 0.5
    return finish(out, 0.6)


def _ui_hover(rng: np.random.Generator, take: int) -> Signal:
    seconds = 0.09
    t = timeline(seconds)
    total = len(t)
    hz = (1800.0, 2000.0)[(take - 1) % 2]
    out = fit(bubble_pop(0.08, hz, rng, 0.3), total) + highpass(noise(t, rng), 4000.0) * envelope(t, 0.0004, 0.004)
    return finish(out, 0.4)


def _ui_select(rng: np.random.Generator) -> Signal:
    seconds = 0.3
    t = timeline(seconds)
    total = len(t)
    out = fit(bubble_pop(0.15, 800.0, rng, 0.5), total) + bell(t, 1318.5, (1.0, 2.0, 3.0), 0.1, rng) * 0.6
    return finish(out, 0.55)


def _ui_confirm(rng: np.random.Generator) -> Signal:
    seconds = 1.0
    t = timeline(seconds)
    total = len(t)
    out = np.zeros(total)
    for index, hz in enumerate((523.3, 784.0, 1046.5)):
        out += at(bell(timeline(0.9), hz, (1.0, 2.0, 3.0), 0.4, rng), 0.05 * index, total) * 0.6
    out += fit(whoosh(rng, 0.6, 400.0, 5000.0, attack=0.1, glide=1.6), total) * 0.4
    out += crackle(t, rng, 0.004, 6000.0) * envelope(t, 0.05, 0.3) * 0.5
    out += fit(thump(0.3, 120.0, 60.0, 0.1), total) * 0.6
    return finish(out, 0.7)


# ---------------------------------------------------------------------------------------------------------------
# The expansion: Ocean God (surf and depth), Gate of a Thousand Bubbles (portals and volleys), Heaven's Drop (a sky
# choir, falling water), Hands of the Abyss (low, wet, grasping). No two share a voice.
# ---------------------------------------------------------------------------------------------------------------

def surf(t: Signal, rng: np.random.Generator, cutoff: float, swell_hz: float) -> Signal:
    """Breaking surf: noise whose brightness and loudness swell and fall like waves on a shore."""
    swell = 0.55 + 0.45 * np.sin(2 * np.pi * swell_hz * t + rng.uniform(0.0, 6.0))
    return mixed_noise(t, rng, cutoff * 0.4, cutoff) * swell


def _ocean(cue: str, rng: np.random.Generator, take: int) -> Signal:
    if cue == "activation":
        seconds = 1.6
        t = timeline(seconds)
        total = len(t)
        base = (174.6, 196.0)[(take - 1) % 2]
        out = chord(t, rng, base, (1.0, 1.5, 2.0, 3.0), 0.9) * np.clip(t / 0.15, 0.0, 1.0) * 0.6
        out += surf(t, rng, 1800.0, 0.8) * envelope(t, 0.3, 0.6) * 1.2
        out += pops(total, rng, 10, 300.0, 800.0, 0.2, 1.0, 0.35)
        return finish(reverb(out, 0.8, rng, 0.3), 0.75)
    if cue == "charge":
        seconds = 2.2
        t = timeline(seconds)
        rise = rising(seconds, 1.4)
        tide = surf(t, rng, 1200.0, 0.6) * rise * 1.6
        hum = (0.6 * np.sin(2 * np.pi * 73.4 * t) + 0.8 * np.sin(2 * np.pi * 110.0 * t)
               + 0.5 * np.sin(2 * np.pi * 146.8 * t)) * rise * 0.5
        out = tide + hum + gurgle(t, rng, 18, 220.0, 600.0, 0.3, 1.8, 0.4) * rise
        return finish(out, 0.7)
    if cue == "formation":
        seconds = 3.0
        t = timeline(seconds)
        total = len(t)
        out = fit(thump(1.8, 90.0, 38.0, 0.6), total) * 0.9
        out += choir(t, 146.8, (1.0, 1.5, 2.0, 2.5)) * np.minimum(1.0, t / 0.6) * falling(seconds, 2.0) * 1.4
        out += surf(t, rng, 2200.0, 0.45) * np.minimum(1.0, t / 0.4) * 1.3
        out += shimmer(t, rng, 1600.0, 3600.0, 12, 2.2, 0.4) * 0.4
        return finish(reverb(out, 1.1, rng, 0.3), 0.8)
    if cue == "motion":
        seconds = 3.6
        t = timeline(seconds)
        roar = surf(t, rng, 2400.0, 0.9) * 2.2
        churn = bandpass(noise(t, rng), 120.0, 700.0) * (0.7 + 0.3 * np.sin(2 * np.pi * 2.3 * t)) * 1.4
        out = (roar + churn) * soft_edges(seconds, 0.3, 0.6)
        out += pops(len(t), rng, 30, 250.0, 900.0, 0.0, seconds, 0.25)
        return finish(out, 0.8)
    if cue == "impact":
        seconds = 4.2
        t = timeline(seconds)
        total = len(t)
        shift = (1.0, 0.9)[(take - 1) % 2]
        out = fit(thump(2.0, 75.0 * shift, 28.0, 0.7), total) * 1.0
        out += fit(thump(0.7, 180.0 * shift, 70.0, 0.2), total) * 0.8
        out += lowpass(noise(t, rng), 2600.0) * envelope(t, 0.01, 0.9) * 3.4
        out += surf(t, rng, 3000.0, 0.7) * envelope(t, 0.2, 1.6) * 1.6
        out += pops(total, rng, 40, 250.0, 1300.0, 0.2, 3.0, 0.3)
        out += at(fizz(timeline(3.0), rng) * falling(3.0, 1.2), 0.8, total) * 0.3
        return finish(reverb(out, 1.2, rng, 0.35), 0.8)
    if cue == "secondary":
        seconds = 1.4
        t = timeline(seconds)
        total = len(t)
        shift = (0.95, 1.05, 1.15)[(take - 1) % 3]
        gush = bandpass(noise(t, rng), 300.0 * shift, 3500.0) * envelope(t, 0.03, 0.45) * 2.0
        out = gush + fit(thump(0.3, 130.0 * shift, 55.0, 0.08), total) * 0.8
        out += sweep(t, 300.0 * shift, 900.0 * shift, 0.6) * envelope(t, 0.02, 0.2) * 0.25
        out += pops(total, rng, 8, 400.0, 1200.0, 0.1, 0.9, 0.3)
        return finish(out, 0.75)
    seconds = 3.2
    t = timeline(seconds)
    out = surf(t, rng, 900.0, 0.5) * falling(seconds, 1.2) * 1.4
    out += fizz(t, rng, 0.03) * np.minimum(1.0, t / 0.3) * falling(seconds, 1.4) * 0.5
    out += pops(len(t), rng, 14, 600.0, 1600.0, 0.2, 2.8, 0.2)
    return finish(out, 0.6)


def _portal_open(t: Signal, rng: np.random.Generator, base: float) -> Signal:
    """A portal opening: a ring of bells struck one after another and an airy swoosh rising through it."""
    total = len(t)
    out = np.zeros(total)
    for index, ratio in enumerate((1.0, 1.26, 1.5, 2.0)):
        out += at(bell(timeline(0.6), base * ratio, (1.0, 2.0, 3.0), 0.25, rng), 0.03 * index, total) * 0.5
    out += fit(whoosh(rng, 0.6, 600.0, 7000.0, attack=0.1, glide=1.7), total) * 0.6
    return out


def _gate(cue: str, rng: np.random.Generator, take: int) -> Signal:
    if cue == "activation":
        seconds = 1.8
        t = timeline(seconds)
        out = _portal_open(t, rng, 392.0) + _portal_open(t, rng, 523.3) * 0.6
        out += shimmer(t, rng, 2500.0, 6000.0, 16, 1.2, 0.3) * 0.5
        return finish(reverb(out, 0.9, rng, 0.3), 0.75)
    if cue == "charge":
        seconds = 1.8
        t = timeline(seconds)
        total = len(t)
        out = np.zeros(total)
        moment = 0.0
        step = 0.22
        while moment < seconds - 0.1:
            pulse = sweep(timeline(0.15), 300.0, 600.0 + 900.0 * moment / seconds, 0.5) * envelope(
                timeline(0.15), 0.005, 0.05)
            out += at(pulse, moment, total) * (0.4 + 0.6 * moment / seconds)
            moment += step
            step = max(0.06, step * 0.8)
        out += choir(t, 261.6, (1.0, 1.25, 1.5, 2.0)) * rising(seconds, 1.5) * 0.9
        return finish(out, 0.75)
    if cue == "formation":
        seconds = 0.9
        t = timeline(seconds)
        base = (440.0, 494.0, 587.3)[(take - 1) % 3]
        return finish(_portal_open(t, rng, base), 0.6)
    if cue == "motion":
        seconds = 0.4
        t = timeline(seconds)
        total = len(t)
        hz = (900.0, 1100.0, 1300.0)[(take - 1) % 3]
        out = fit(whoosh(rng, 0.35, 800.0, 6000.0, attack=0.02, glide=0.6), total)
        out += sweep(t, hz * 1.4, hz * 0.7, 0.5) * envelope(t, 0.005, 0.08) * 0.4
        out += fit(bubble_pop(0.12, hz, rng, 0.4), total) * 0.5
        return finish(out, 0.5)
    if cue == "impact":
        seconds = 3.6
        t = timeline(seconds)
        total = len(t)
        shift = (1.0, 0.92)[(take - 1) % 2]
        out = fit(thump(1.6, 85.0 * shift, 30.0, 0.6), total) * 0.9
        out += lowpass(noise(t, rng), 3000.0) * envelope(t, 0.005, 0.5) * 2.6
        for index, ratio in enumerate((1.0, 1.25, 1.5, 2.0, 2.5, 3.0)):
            out += at(bell(timeline(1.6), 349.2 * shift * ratio, (1.0, 2.0, 3.0), 0.8, rng), 0.02 * index,
                      total) * 0.22
        out += pops(total, rng, 60, 400.0, 2200.0, 0.05, 2.6, 0.3)
        return finish(reverb(out, 1.1, rng, 0.35), 0.8)
    if cue == "secondary":
        seconds = 0.9
        t = timeline(seconds)
        total = len(t)
        shift = (1.0, 1.2, 1.45)[(take - 1) % 3]
        out = pops(total, rng, 8, 600.0 * shift, 1800.0 * shift, 0.0, 0.3, 0.6)
        out += bell(t, 1046.5 * shift, (1.0, 1.5, 2.0), 0.25, rng) * 0.35
        out += lowpass(noise(t, rng), 2500.0) * envelope(t, 0.003, 0.08) * 0.8
        return finish(out, 0.65)
    seconds = 2.4
    t = timeline(seconds)
    out = shimmer(t, rng, 1500.0, 5000.0, 20, 1.8, 0.5) * falling(seconds, 1.0)
    out += sweep(t, 1200.0, 300.0, 0.7) * envelope(t, 0.05, 0.6) * 0.3
    return finish(out, 0.55)


def _heaven(cue: str, rng: np.random.Generator, take: int) -> Signal:
    if cue == "activation":
        seconds = 2.2
        t = timeline(seconds)
        out = choir(t, 329.6, (1.0, 1.25, 1.5, 2.0, 3.0)) * np.minimum(1.0, t / 0.4) * falling(seconds, 1.4) * 1.4
        out += fit(whoosh(rng, 1.6, 1500.0, 9000.0, attack=0.5, glide=1.3), len(t)) * 0.7
        return finish(reverb(out, 1.2, rng, 0.35), 0.75)
    if cue == "charge":
        seconds = 2.0
        t = timeline(seconds)
        out = shimmer(t, rng, 2000.0, 5500.0, 26, 1.8, 0.35) * rising(seconds, 0.8)
        out += choir(t, 659.3, (1.0, 1.5)) * rising(seconds, 1.5) * 0.4
        return finish(out, 0.65)
    if cue == "formation":
        seconds = 3.0
        t = timeline(seconds)
        hum = (np.sin(2 * np.pi * 98.0 * t) + 0.8 * np.sin(2 * np.pi * 147.0 * t) + 0.6 * np.sin(2 * np.pi * 196.5 * t)
               + 0.4 * np.sin(2 * np.pi * 294.0 * t)) * (1.0 + 0.12 * np.sin(2 * np.pi * 0.6 * t))
        out = hum * soft_edges(seconds, 0.6, 0.8) * 0.5
        out += surf(t, rng, 1400.0, 0.3) * soft_edges(seconds, 0.6, 0.8) * 0.8
        out += shimmer(t, rng, 3000.0, 7000.0, 18, 2.6, 0.4) * 0.3
        return finish(reverb(out, 1.0, rng, 0.3), 0.7)
    if cue == "motion":
        seconds = 1.6
        t = timeline(seconds)
        start, end = ((2400.0, 700.0), (2000.0, 550.0), (1600.0, 420.0))[(take - 1) % 3]
        tone = sweep(t, start, end, 0.8) * 0.35
        air = bandpass(noise(t, rng), end, start * 1.5) * 1.1
        return finish((tone + air) * rising(seconds, 1.2), 0.55)
    if cue == "impact":
        seconds = 1.8
        t = timeline(seconds)
        total = len(t)
        shift = (1.2, 1.0, 0.82)[(take - 1) % 3]
        out = fit(thump(0.9, 150.0 * shift, 50.0, 0.25), total) * 1.0
        out += lowpass(noise(t, rng), 2600.0) * envelope(t, 0.004, 0.25) * 2.0
        out += fit(bubble_pop(0.35, 260.0 * shift, rng, 0.8), total) * 0.8
        out += pops(total, rng, 14, 400.0, 1500.0, 0.05, 1.2, 0.35)
        return finish(reverb(out, 0.6, rng, 0.25), 0.82)
    if cue == "secondary":
        seconds = 4.6
        t = timeline(seconds)
        total = len(t)
        shift = (1.0, 0.9)[(take - 1) % 2]
        out = fit(thump(2.4, 65.0 * shift, 24.0, 0.8), total) * 1.0
        out += fit(thump(0.9, 160.0 * shift, 60.0, 0.25), total) * 0.8
        out += lowpass(noise(t, rng), 2200.0) * envelope(t, 0.005, 0.8) * 3.2
        out += choir(t, 220.0 * shift, (1.0, 1.5, 2.0, 2.5, 3.0)) * np.minimum(1.0, t / 0.05) * falling(
            seconds, 1.8) * 1.2
        out += pops(total, rng, 50, 300.0, 1600.0, 0.2, 3.5, 0.3)
        return finish(reverb(out, 1.3, rng, 0.35), 0.8)
    seconds = 3.4
    t = timeline(seconds)
    total = len(t)
    drops = np.zeros(total)
    for _ in range(60):
        length = timeline(0.06)
        hz = rng.uniform(1500.0, 3500.0)
        drops += at(sweep(length, hz, hz * 1.4) * envelope(length, 0.001, 0.015), rng.uniform(0.0, seconds - 0.1),
                    total) * rng.uniform(0.2, 0.6)
    out = drops * falling(seconds, 1.6) + highpass(noise(t, rng), 3000.0) * falling(seconds, 1.2) * 0.25
    return finish(out, 0.5)


def _hands(cue: str, rng: np.random.Generator, take: int) -> Signal:
    if cue == "activation":
        seconds = 2.0
        t = timeline(seconds)
        total = len(t)
        growl = lowpass(np.sign(np.sin(2 * np.pi * 48.0 * t)) * (0.6 + 0.4 * np.sin(2 * np.pi * 6.0 * t)), 400.0)
        out = growl * envelope(t, 0.3, 0.9) * 0.9
        out += gurgle(t, rng, 16, 90.0, 300.0, 0.1, 1.6, 0.6)
        out += choir(t, 73.4, (1.0, 1.2, 1.5)) * envelope(t, 0.4, 1.0) * 0.6
        return finish(fit(out, total), 0.75)
    if cue == "charge":
        seconds = 1.6
        t = timeline(seconds)
        out = gurgle(t, rng, 24, 70.0, 260.0, 0.0, 1.5, 0.7) * rising(seconds, 0.7)
        out += bandpass(noise(t, rng), 80.0, 500.0) * rising(seconds, 1.2) * 1.2
        return finish(out, 0.65)
    if cue == "formation":
        seconds = 1.6
        t = timeline(seconds)
        total = len(t)
        shift = (1.0, 0.8)[(take - 1) % 2]
        surge = bandpass(noise(t, rng), 120.0 * shift, 1800.0) * envelope(t, 0.15, 0.5) * 2.0
        creak = np.zeros(total)
        for index in range(5):
            creak += at(sweep(timeline(0.2), 160.0 * shift, 90.0 * shift) * envelope(timeline(0.2), 0.02, 0.08),
                        0.2 + 0.18 * index, total) * 0.4
        out = surge + creak + pops(total, rng, 10, 150.0, 450.0, 0.1, 1.2, 0.5)
        return finish(out, 0.75)
    if cue == "motion":
        seconds = 0.7
        t = timeline(seconds)
        total = len(t)
        shift = (0.9, 1.0, 1.15)[(take - 1) % 3]
        out = fit(whoosh(rng, 0.6, 150.0 * shift, 1800.0 * shift, attack=0.15, glide=0.7), total) * 1.2
        out += lowpass(noise(t, rng), 900.0) * envelope(t, 0.1, 0.2) * 0.8
        return finish(out, 0.55)
    if cue == "impact":
        seconds = 1.4
        t = timeline(seconds)
        total = len(t)
        shift = (0.85, 1.0, 1.15)[(take - 1) % 3]
        out = fit(thump(0.6, 120.0 * shift, 40.0, 0.18), total) * 1.1
        out += lowpass(noise(t, rng), 1800.0) * envelope(t, 0.003, 0.18) * 2.4
        out += gurgle(t, rng, 10, 120.0, 400.0, 0.1, 1.0, 0.5)
        return finish(out, 0.82)
    if cue == "secondary":
        seconds = 3.2
        t = timeline(seconds)
        total = len(t)
        shift = (1.0, 0.9)[(take - 1) % 2]
        out = fit(thump(1.8, 60.0 * shift, 22.0, 0.6), total) * 1.0
        out += fit(thump(0.6, 150.0 * shift, 55.0, 0.18), total) * 0.8
        out += lowpass(noise(t, rng), 1500.0) * envelope(t, 0.005, 0.6) * 3.0
        out += pops(total, rng, 36, 150.0, 900.0, 0.1, 2.4, 0.35)
        out += choir(t, 55.0, (1.0, 1.2, 1.5, 2.0)) * envelope(t, 0.02, 1.2) * 0.7
        return finish(reverb(out, 1.0, rng, 0.3), 0.8)
    seconds = 3.0
    t = timeline(seconds)
    out = gurgle(t, rng, 28, 80.0, 300.0, 0.0, 2.6, 0.6) * falling(seconds, 1.4)
    out += sweep(t, 140.0, 45.0, 0.7) * falling(seconds, 1.0) * 0.4
    return finish(out, 0.6)


EXPANSION_SYNTHS: dict[str, Callable[[str, np.random.Generator, int], Signal]] = {
    "ocean_god": _ocean, "thousand_gate": _gate, "heavens_drop": _heaven, "abyss_hands": _hands,
}
"""Each expansion ultimate's voice: a function of the cue, a seeded generator and the take."""


SYNTHS: dict[str, Callable[[np.random.Generator, int], Signal]] = {
    "cast": _cast,
    "world_hush": lambda rng, take: _world_hush(rng),
    "energy_form": _energy_form,
    "power_rise": lambda rng, take: _power_rise(rng),
    "meteor_appear": lambda rng, take: _meteor_appear(rng),
    "meteor_fall": lambda rng, take: _meteor_fall(rng),
    "meteor_whistle": _meteor_whistle,
    "main_explosion": _main_explosion,
    "shell_rupture": _shell_rupture,
    "shatter_launch": lambda rng, take: _shatter_launch(rng),
    "shatter_explode": _shatter_explode,
    "multiply_launch": _multiply_launch,
    "multiply_pop": _multiply_pop,
    "bloom_pop": _bloom_pop,
    "spill": _spill,
    "foam_settle": _foam_settle,
    "singularity_seed": lambda rng, take: _singularity_seed(rng),
    "singularity_hum": lambda rng, take: _singularity_hum(rng),
    "singularity_pull": lambda rng, take: _singularity_pull(rng),
    "singularity_collapse": lambda rng, take: _singularity_collapse(rng),
    "singularity_release": _singularity_release,
    "fade": _fade,
    "ui_open": lambda rng, take: _ui_open(rng),
    "ui_hover": _ui_hover,
    "ui_select": lambda rng, take: _ui_select(rng),
    "ui_confirm": lambda rng, take: _ui_confirm(rng),
    **{f"{ability}.{cue}": (lambda rng, take, ability=ability, cue=cue: EXPANSION_SYNTHS[ability](cue, rng, take))
       for ability in EXPANSION_IDS for cue in EXPANSION_CUES},
}
"""How each sound is made, by name: a function of a seeded generator and the take (1-based)."""


# ---------------------------------------------------------------------------------------------------------------
# Files
# ---------------------------------------------------------------------------------------------------------------

def event_id(name: str) -> str:
    """A sound's event id without the namespace (``ultimate.cast``)."""
    return f"{PREFIX}.{name}"


def subtitle_key(name: str) -> str:
    """A sound's subtitle key."""
    return f"subtitles.{MOD_ID}.{PREFIX}.{name}"


def sound_files(name: str) -> list[str]:
    """A sound's files under ``sounds/`` (without ``.ogg``; an expansion ultimate's sounds in its own folder)."""
    takes = SOUNDS[name].takes
    path = f"{PREFIX}/{name.replace('.', '/')}"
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
    result: dict = {}
    if sound.english is not None:
        result["subtitle"] = subtitle_key(name)
    result["sounds"] = entries
    return result


def update_sounds_json(path: Path) -> None:
    """Add (or replace) the ultimate events in sounds.json, drop ultimate events no longer made, keep the rest."""
    data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    for key in [key for key in data if key.startswith(PREFIX + ".") and key[len(PREFIX) + 1:] not in SOUNDS]:
        del data[key]
    for name in SOUNDS:
        data[event_id(name)] = sounds_json_entry(name)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def update_languages(folder: Path) -> None:
    """Add (or replace) the ultimate subtitles in every language file, keeping the rest."""
    for index, language in enumerate(LANGUAGES):
        path = folder / f"{language}.json"
        data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
        for name, sound in SOUNDS.items():
            texts = (sound.english, sound.russian)
            if texts[index] is not None:
                data[subtitle_key(name)] = texts[index]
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
    parser = argparse.ArgumentParser(description="Synthesize the ultimate abilities' sounds.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    parser.add_argument("--force", action="store_true", help="rewrite every Ogg file, even those already there")
    parser.add_argument("--check", action="store_true", help="only check that everything is there (writes nothing)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    assets = args.resources / "assets" / MOD_ID
    if set(SYNTHS) != set(SOUNDS):
        print(f"error: sounds without a synthesis or the other way round: {sorted(set(SYNTHS) ^ set(SOUNDS))}",
              file=sys.stderr)
        return 1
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
    files = sum(SOUNDS[name].takes for name in SOUNDS)
    print(f"{len(SOUNDS)} ultimate sounds ({files} files), {written} written")
    return 0


if __name__ == "__main__":
    sys.exit(main())
