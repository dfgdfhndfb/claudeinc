"""Synthesis of the projectile VFX phase sounds (``bubblegun:ranger.vfx.*``), used by ``tools/ranger_vfx.py``.

Every phase of a shot has its sound (docs/ranger/VFX_SPEC.md section 10): preparing, a charge tick (the profile
repeats it, quicker and higher as the charge grows), the full-charge signal, the projectile forming, the release,
its flight, the impact, an explosion and the residue fading. Each comes in eight *characters*, built from the
element layers of ``generate_ranger_sounds.py`` and shaped for the phase:

* fire - a rising roar, a sharp launch crack, a whistle in flight, a deep low thud and a long fading crackle;
* space - a low hum, warbling distortion, pressure building, then one short sharp impulse; impacts implode;
* portal - rings opening with a phasing swoosh, metallic magical pulses as ticks, several different impacts;
* frost, electric, living, radiant and soap (``bubble``) - chimes and shattering ice, zaps and buzz, wet
  squelches and heartbeats, bell chords, plops and pops.

Plus the archetype sounds: a target lock, a pierce, a ricochet, a split, a transformation and a bubble's squeeze.
Every function takes a seeded generator and returns a mono signal at ``RATE`` normalised to its peak.
"""

from __future__ import annotations

from dataclasses import dataclass

import numpy as np

from generate_ranger_sounds import (bandpass, bubble_pop, click, crackle, element, fit, highpass, lowpass, pops,
                                    reverb, thump, whoosh)
from generate_sounds import RATE, Signal, at, bell, envelope, finish, noise, sweep, timeline


@dataclass(frozen=True)
class Character:
    """How one character sounds.

    layers: the element layers of ``generate_ranger_sounds`` it is coloured with, main first
    hz:     its centre pitch
    low:    the bottom of its air band, hertz
    high:   the top of its air band, hertz
    tail:   how long its residue lasts, seconds
    """

    layers: tuple[str, ...]
    hz: float
    low: float
    high: float
    tail: float


CHARACTERS: dict[str, Character] = {
    "bubble": Character(("bubble", "foam"), 700.0, 600.0, 5000.0, 1.4),
    "frost": Character(("frost",), 1800.0, 1500.0, 9000.0, 1.6),
    "fire": Character(("ember", "draconic"), 220.0, 200.0, 3200.0, 2.2),
    "space": Character(("abyssal", "singularity"), 90.0, 150.0, 2400.0, 1.8),
    "portal": Character(("portal", "chain"), 420.0, 400.0, 5000.0, 1.6),
    "electric": Character(("electric", "jelly"), 1200.0, 1500.0, 8000.0, 1.3),
    "living": Character(("venom", "beast"), 300.0, 200.0, 2600.0, 1.5),
    "radiant": Character(("celestial", "pearl"), 1050.0, 1000.0, 8000.0, 1.8),
}
"""Every sound character by name."""

PEAKS = {"prepare": 0.55, "charge": 0.6, "charge_full": 0.75, "form": 0.55, "release": 0.8, "flight": 0.5,
         "impact": 0.75, "explode": 0.9, "residue": 0.5}
"""How loud each phase peaks: releases and explosions carry, flight and residue sit under the rest."""


def _colour(character: Character, seconds: float, rng: np.random.Generator, gain: float,
            pitch: float = 1.0) -> Signal:
    """The character's element layers over ``seconds``, the main one loudest."""
    total = max(1, int(seconds * RATE))
    out = np.zeros(total)
    for index, name in enumerate(character.layers):
        out += fit(element(name, seconds, rng, pitch, gain * (1.0 if index == 0 else 0.45)), total)
    return out


def _rising(seconds: float, power: float = 1.5) -> Signal:
    """An envelope climbing from silence to full over the whole length."""
    t = timeline(seconds)
    return (t / max(seconds, 1e-3)) ** power


def _falling(seconds: float, decay: float) -> Signal:
    """An exponential fade over the whole length."""
    t = timeline(seconds)
    return np.exp(-t / max(decay, 1e-3))


def prepare(name: str, rng: np.random.Generator) -> Signal:
    """The weapon gathering energy: air swelling in the character's band over its hum and colour."""
    character = CHARACTERS[name]
    seconds = 0.8
    t = timeline(seconds)
    total = len(t)
    rise = _rising(seconds)
    swell = fit(whoosh(rng, seconds, character.low, character.high * 0.6, attack=seconds * 0.6, glide=1.3), total)
    hum = np.sin(2 * np.pi * character.hz * 0.5 * t) * rise * 0.3
    if name == "space":
        hum = (np.sin(2 * np.pi * 55.0 * t) + np.sin(2 * np.pi * 58.5 * t)) * rise * 0.5
    if name == "fire":
        hum = hum + lowpass(noise(t, rng), 500.0) * rise * 1.2
    return finish(swell * 0.5 + hum + _colour(character, seconds, rng, 0.6) * rise, PEAKS["prepare"])


def charge_tick(name: str, rng: np.random.Generator) -> Signal:
    """One tick of a charge, short enough to repeat quickly."""
    seconds = 0.14
    t = timeline(seconds)
    total = len(t)
    if name == "bubble":
        out = fit(bubble_pop(seconds, 900.0, rng, 0.5), total)
    elif name == "frost":
        out = bell(t, 2600.0, (1.0, 2.76, 5.4), 0.05, rng)
    elif name == "fire":
        out = crackle(t, rng, 0.03, 1500.0) * envelope(t, 0.001, 0.04) + fit(thump(seconds, 140.0, 60.0, 0.03),
                                                                               total)
    elif name == "space":
        out = sweep(t, 180.0, 90.0) * envelope(t, 0.002, 0.04) + lowpass(noise(t, rng), 900.0) * envelope(
            t, 0.001, 0.02) * 0.6
    elif name == "portal":
        out = fit(click(rng, 1500.0, 0.02, seconds), total) + bell(t, 900.0, (1.0, 1.5, 2.0), 0.05, rng) * 0.6
    elif name == "electric":
        out = np.sign(np.sin(2 * np.pi * 160.0 * t)) * envelope(t, 0.001, 0.03) * 0.5 + highpass(
            noise(t, rng), 3000.0) * envelope(t, 0.001, 0.02)
    elif name == "living":
        out = fit(thump(seconds, 90.0, 50.0, 0.04), total)
    else:
        out = bell(t, 1568.0, (1.0, 2.0, 3.0), 0.06, rng)
    return finish(out, PEAKS["charge"])


def charge_full(name: str, rng: np.random.Generator) -> Signal:
    """The full-charge signal: a rising two-note chord in the character's voice, unmistakable over the charge."""
    character = CHARACTERS[name]
    seconds = 0.9
    t = timeline(seconds)
    total = len(t)
    base = max(260.0, character.hz * (2.0 if character.hz < 400 else 1.0))
    out = fit(bell(timeline(0.7), base, (1.0, 2.0, 3.0), 0.3, rng), total)
    out += at(bell(timeline(0.7), base * 1.5, (1.0, 2.0, 3.0), 0.3, rng), 0.08, total) * 0.9
    out += crackle(t, rng, 0.003, 6000.0) * envelope(t, 0.01, 0.3) * 0.4
    out += fit(whoosh(rng, 0.5, character.low, character.high, attack=0.05, glide=1.4), total) * 0.3
    if name == "fire":
        out += lowpass(noise(t, rng), 700.0) * envelope(t, 0.15, 0.25) * 1.5
    if name == "space":
        out += sweep(t, 40.0, 60.0) * envelope(t, 0.2, 0.3) * 0.9 + at(click(rng, 2200.0, 0.01), 0.1, total)
    return finish(out + _colour(character, seconds, rng, 0.35), PEAKS["charge_full"])


def form(name: str, rng: np.random.Generator) -> Signal:
    """The projectile forming: noise and a pitch drawn upwards into a point, ending on the release."""
    character = CHARACTERS[name]
    seconds = 0.55
    t = timeline(seconds)
    rise = _rising(seconds, 3.0)
    gather = bandpass(noise(t, rng), character.low, character.high) * rise
    pull = sweep(t, character.hz * 0.5, character.hz * 1.2, 0.8) * _rising(seconds, 2.0) * 0.5
    return finish(gather + pull + _colour(character, seconds, rng, 0.4) * rise, PEAKS["form"])


def release(name: str, rng: np.random.Generator) -> Signal:
    """The release: a body of energy let go, in the character's voice (a fire crack and roar, a space impulse,
    a portal's magical pulse, a zap, a plop...)."""
    character = CHARACTERS[name]
    seconds = 0.9
    t = timeline(seconds)
    total = len(t)
    body = fit(thump(0.4, max(60.0, character.hz * 0.6), 40.0, 0.08), total)
    burst = lowpass(noise(t, rng), 2500.0) * envelope(t, 0.001, 0.06)
    out = body + burst * 0.8 + _colour(character, seconds, rng, 0.8)
    if name == "fire":
        out += highpass(noise(t, rng), 2500.0) * envelope(t, 0.0005, 0.012) * 1.5
        out += lowpass(noise(t, rng), 600.0) * envelope(t, 0.02, 0.3) * 1.4
    elif name == "space":
        out = fit(click(rng, 2400.0, 0.01), total) * 1.2 + sweep(t, 120.0, 30.0, 0.5) * envelope(t, 0.002, 0.12) \
            * 1.5 + burst * 0.4
    elif name == "portal":
        for ratio in (1.0, 1.26, 1.5):
            out += bell(t, character.hz * 2.0 * ratio, (1.0, 2.0, 3.0), 0.25, rng) * 0.4
        out += fit(whoosh(rng, 0.6, 500.0, 5000.0, attack=0.04, glide=1.6), total) * 0.6
    elif name == "electric":
        out += crackle(t, rng, 0.02, 3000.0) * envelope(t, 0.001, 0.1) * 1.5
    elif name == "bubble":
        out += fit(bubble_pop(0.25, 420.0, rng, 0.8), total) * 1.2 + pops(total, rng, 5, 600.0, 1400.0, 0.02,
                                                                              0.3, 0.5)
    elif name == "living":
        out += sweep(t, 300.0, 120.0) * envelope(t, 0.005, 0.12) + lowpass(noise(t, rng), 1800.0) * envelope(
            t, 0.002, 0.08)
    elif name == "radiant":
        for ratio in (1.0, 1.25, 1.5, 2.0):
            out += bell(t, character.hz * ratio, (1.0, 2.0, 3.0), 0.35, rng) * 0.35
    else:
        out += crackle(t, rng, 0.01, 5000.0) * envelope(t, 0.001, 0.15) + bell(t, 2800.0, (1.0, 2.76), 0.2,
                                                                                rng) * 0.4
    return finish(reverb(out, 0.4, rng, 0.2), PEAKS["release"])


def flight(name: str, rng: np.random.Generator) -> Signal:
    """A pass of the projectile: air gliding down as it goes by, under its character (a fire whistle, a space
    warble, an electric buzz)."""
    character = CHARACTERS[name]
    seconds = 0.75
    t = timeline(seconds)
    total = len(t)
    rush = fit(whoosh(rng, seconds, character.low, character.high, attack=0.3, glide=0.6), total) * 0.6
    out = rush + _colour(character, seconds, rng, 0.35)
    shape = np.sin(np.pi * np.minimum(1.0, t / seconds))
    if name == "fire":
        out += sweep(t, 2400.0, 1500.0) * shape * 0.35
    elif name == "space":
        out += (np.sin(2 * np.pi * 62.0 * t) + np.sin(2 * np.pi * 66.5 * t)) * (0.6 + 0.4 * np.sin(
            2 * np.pi * 4.0 * t)) * shape * 0.5
    elif name == "electric":
        out += np.sign(np.sin(2 * np.pi * 120.0 * t)) * shape * 0.15
    return finish(out, PEAKS["flight"])


def impact(name: str, rng: np.random.Generator, take: int) -> Signal:
    """The projectile striking, a little different in each take (portal strikes have three distinct ones)."""
    character = CHARACTERS[name]
    seconds = 0.7
    t = timeline(seconds)
    total = len(t)
    shift = 1.0 + 0.12 * (take - 1)
    out = fit(thump(0.2, 220.0 * shift, 80.0, 0.04), total) * 0.8 + _colour(character, seconds, rng, 0.8, shift)
    if name == "fire":
        out += fit(thump(0.6, 90.0 * shift, 28.0, 0.2), total) * 1.3 + crackle(t, rng, 0.01, 1500.0)
    elif name == "space":
        gather = noise(t, rng) * np.clip(t / 0.15, 0.0, 1.0) ** 3 * (t < 0.15)
        out = lowpass(gather, 1500.0) + at(thump(0.4, 110.0 * shift, 30.0, 0.1), 0.15, total) * 1.3 + out * 0.4
    elif name == "portal":
        ratios = ((1.0, 2.4, 3.9), (1.0, 1.5, 2.7), (1.0, 2.76, 5.4))[(take - 1) % 3]
        out += bell(t, 1200.0 * shift, ratios, 0.2, rng) * 0.7 + fit(whoosh(rng, 0.4, 600.0, 4000.0, 0.02, 0.7),
                                                                      total) * 0.5
    elif name == "frost":
        out += crackle(t, rng, 0.03, 5000.0) * envelope(t, 0.001, 0.15) * 1.4
    elif name == "electric":
        out += crackle(t, rng, 0.03, 2500.0) * envelope(t, 0.001, 0.12) * 1.4
    elif name == "living":
        out += lowpass(noise(t, rng), 1500.0) * envelope(t, 0.001, 0.06) * 1.2 + sweep(t, 260.0 * shift, 110.0) \
            * envelope(t, 0.003, 0.08)
    elif name == "radiant":
        out += bell(t, 1568.0 * shift, (1.0, 2.0, 3.0, 4.2), 0.3, rng) * 0.6 + crackle(t, rng, 0.004, 7000.0)
    else:
        out += fit(bubble_pop(0.25, 520.0 * shift, rng, 0.7), total) + pops(total, rng, 4, 600.0, 1300.0, 0.02,
                                                                             0.2, 0.5)
    return finish(out, PEAKS["impact"])


def explode(name: str, rng: np.random.Generator) -> Signal:
    """An explosion in stages to match the staged blast: the contact, the core's deep boom, the burst of the
    shell, then the character's tail (space draws in for half a second first and then throws out)."""
    character = CHARACTERS[name]
    seconds = 2.0 if name == "fire" else 1.6
    t = timeline(seconds)
    total = len(t)
    if name == "space":
        gather = bandpass(noise(t, rng), 200.0, 2000.0) * np.clip(t / 0.5, 0.0, 1.0) ** 3 * (t < 0.5)
        hit = at(click(rng, 2600.0, 0.01), 0.5, total) * 1.2 + at(thump(1.0, 100.0, 22.0, 0.3), 0.5, total) * 1.6
        out = gather + hit + at(_colour(character, 1.0, rng, 0.8), 0.52, total)
    else:
        out = fit(click(rng, 1800.0, 0.01), total) * 0.8
        out += at(thump(0.9, 110.0, 25.0, 0.25), 0.03, total) * 1.4
        out += lowpass(noise(t, rng), 1800.0) * envelope(t, 0.003, 0.2)
        out += at(_colour(character, 1.2, rng, 0.9), 0.05, total)
        out += crackle(t, rng, 0.006, 2000.0) * envelope(t, 0.1, 0.6) * 0.6
        if name == "fire":
            out += lowpass(noise(t, rng), 500.0) * envelope(t, 0.05, 0.8) * 1.4
        if name == "bubble":
            out += pops(total, rng, 16, 400.0, 1300.0, 0.05, 0.9, 0.35)
    return finish(reverb(out, 0.5, rng, 0.25), PEAKS["explode"])


def residue(name: str, rng: np.random.Generator) -> Signal:
    """The residual energy fading: the character's colour dying away (fire burns on longest)."""
    character = CHARACTERS[name]
    seconds = character.tail
    t = timeline(seconds)
    total = len(t)
    fade = _falling(seconds, seconds * 0.35)
    out = _colour(character, seconds, rng, 0.6) * fade
    if name == "bubble":
        out += highpass(noise(t, rng), 4500.0) * fade * 0.4 + pops(total, rng, 6, 600.0, 1400.0, 0.0,
                                                                   seconds * 0.7, 0.4)
    elif name == "fire":
        out += crackle(t, rng, 0.012, 1500.0) * fade + lowpass(noise(t, rng), 400.0) * fade * 0.8
    elif name == "space":
        out += sweep(t, 90.0, 40.0) * fade * 0.6
    elif name == "portal":
        out += sweep(t, 1400.0, 500.0, 0.6) * fade * 0.3
    elif name == "frost":
        for _ in range(5):
            out += at(bell(timeline(0.4), rng.uniform(2400.0, 3800.0), (1.0, 2.76), 0.15, rng),
                      rng.uniform(0.0, seconds * 0.6), total) * 0.3
    elif name == "electric":
        out += crackle(t, rng, 0.008, 3000.0) * fade
    elif name == "living":
        out += pops(total, rng, 5, 180.0, 400.0, 0.1, seconds * 0.6, 0.6)
    else:
        for ratio in (1.0, 1.25, 1.5):
            out += bell(t, 1046.0 * ratio, (1.0, 2.0), seconds * 0.4, rng) * 0.3
    return finish(out, PEAKS["residue"])


def phase(name: str, kind: str, rng: np.random.Generator, take: int = 1) -> Signal:
    """One phase sound of a character.

    Raises:
        ValueError: for an unknown character or kind.
    """
    if name not in CHARACTERS:
        raise ValueError(f"unknown sound character {name!r}")
    builders = {"prepare": prepare, "charge": charge_tick, "charge_full": charge_full, "form": form,
                "release": release, "flight": flight, "explode": explode, "residue": residue}
    if kind == "impact":
        return impact(name, rng, take)
    if kind not in builders:
        raise ValueError(f"unknown phase sound {kind!r}")
    return builders[kind](name, rng)


def shared(name: str, rng: np.random.Generator) -> Signal:
    """An archetype sound: ``lock``, ``pierce``, ``ricochet``, ``split``, ``transform`` or ``squeeze``.

    Raises:
        ValueError: for an unknown name.
    """
    if name == "lock":
        seconds = 0.45
        t = timeline(seconds)
        total = len(t)
        beep = np.tanh(3.0 * np.sin(2 * np.pi * 1320.0 * timeline(0.08))) * envelope(timeline(0.08), 0.003, 0.04)
        high = np.tanh(3.0 * np.sin(2 * np.pi * 1760.0 * timeline(0.1))) * envelope(timeline(0.1), 0.003, 0.05)
        out = at(beep, 0.0, total) + at(high, 0.12, total) + sweep(t, 900.0, 1800.0) * envelope(t, 0.01, 0.12) * 0.2
        return finish(out, 0.6)
    if name == "pierce":
        seconds = 0.4
        t = timeline(seconds)
        total = len(t)
        out = sweep(t, 3000.0, 900.0) * envelope(t, 0.002, 0.08) + at(thump(0.12, 220.0, 90.0, 0.03), 0.02, total)
        out += highpass(noise(t, rng), 3000.0) * envelope(t, 0.001, 0.02) * 0.6
        return finish(out, 0.7)
    if name == "ricochet":
        seconds = 0.5
        t = timeline(seconds)
        total = len(t)
        ping = sweep(t, 2600.0, 1800.0) * envelope(t, 0.001, 0.12) + bell(t, 2400.0, (1.0, 2.3, 3.7), 0.1, rng)
        return finish(ping + fit(whoosh(rng, 0.3, 1500.0, 7000.0, 0.01, 0.6), total) * 0.4, 0.65)
    if name == "split":
        seconds = 0.6
        t = timeline(seconds)
        total = len(t)
        out = highpass(noise(t, rng), 2500.0) * envelope(t, 0.0005, 0.008) * 1.5
        for index, start in enumerate((0.03, 0.08, 0.13)):
            out += at(bubble_pop(0.15, 600.0 * (1.0 + 0.3 * index), rng, 0.6), start, total) * 0.8
        out += fit(thump(0.2, 200.0, 90.0, 0.04), total) * 0.6
        return finish(out, 0.7)
    if name == "transform":
        seconds = 1.3
        t = timeline(seconds)
        total = len(t)
        squelch = lowpass(noise(t, rng), 1200.0) * (0.6 + 0.4 * np.sin(2 * np.pi * 9.0 * t)) * envelope(t, 0.02,
                                                                                                        0.2)
        chord = sweep(t, 300.0, 600.0) * 0.4 + sweep(t, 450.0, 900.0) * 0.3
        chord = chord * np.clip((t - 0.2) / 0.3, 0.0, 1.0) * np.exp(-np.maximum(t - 0.6, 0.0) / 0.3)
        chirp = at(sweep(timeline(0.15), 900.0, 1600.0) * envelope(timeline(0.15), 0.005, 0.05), 0.9, total)
        return finish(squelch + chord + chirp + pops(total, rng, 4, 500.0, 1100.0, 0.5, 0.5, 0.4), 0.7)
    if name == "squeeze":
        seconds = 0.25
        t = timeline(seconds)
        squeak = sweep(t, 300.0, 900.0) * (0.7 + 0.3 * np.sin(2 * np.pi * 40.0 * t)) * envelope(t, 0.05, 0.1)
        return finish(squeak + lowpass(noise(t, rng), 2000.0) * envelope(t, 0.02, 0.05) * 0.3, 0.55)
    raise ValueError(f"unknown archetype sound {name!r}")
