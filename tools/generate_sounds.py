#!/usr/bin/env python3
"""Synthesize the sounds of the summoner expansion and write them as Ogg Vorbis files plus their entries in
``sounds.json``.

Every sound is built from a few simple synthesis pieces (decaying sines and bells, noise filtered into hisses
and whooshes, pitch sweeps, buzzes) so that each creature has its own character: soft pops and watery
glissandos for bubble creatures, bright inharmonic rings for crystal ones, fizzing hiss for amber ones, buzzing
for bees, a bleat for the foam ram.

Needs numpy and ffmpeg (with libvorbis) on the path.

Usage:
    python3 tools/generate_sounds.py [--resources DIR]
"""

from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
import tempfile
import wave
from dataclasses import dataclass
from pathlib import Path
from typing import Callable

import numpy as np

MOD_ID = "bubblegun"
RATE = 44100
DEFAULT_RESOURCES = Path("src/main/resources")
Signal = np.ndarray


# ---------------------------------------------------------------------------------------------------------------
# Synthesis pieces
# ---------------------------------------------------------------------------------------------------------------

def timeline(seconds: float) -> Signal:
    """Sample times of a sound of this length."""
    return np.arange(int(RATE * seconds)) / RATE


def envelope(t: Signal, attack: float, decay: float) -> Signal:
    """A quick linear attack and an exponential decay (decay = time constant, seconds)."""
    rise = np.clip(t / max(attack, 1e-4), 0.0, 1.0)
    return rise * np.exp(-np.maximum(t - attack, 0.0) / max(decay, 1e-4))


def sweep(t: Signal, start_hz: float, end_hz: float, curve: float = 1.0) -> Signal:
    """A sine gliding from one pitch to another (curve > 1 lingers at the start)."""
    span = max(t[-1], 1e-6) if len(t) else 1.0
    progress = (t / span) ** curve
    frequency = start_hz + (end_hz - start_hz) * progress
    return np.sin(2 * np.pi * np.cumsum(frequency) / RATE)


def bell(t: Signal, base_hz: float, ratios: tuple[float, ...], decay: float, rng: np.random.Generator) -> Signal:
    """Struck metal or crystal: decaying partials at the given frequency ratios, slightly detuned."""
    total = np.zeros_like(t)
    for index, ratio in enumerate(ratios):
        detune = 1.0 + rng.uniform(-0.003, 0.003)
        total += np.sin(2 * np.pi * base_hz * ratio * detune * t) * np.exp(-t / (decay / (1 + 0.35 * index)))
    return total / len(ratios)


def noise(t: Signal, rng: np.random.Generator) -> Signal:
    """White noise."""
    return rng.uniform(-1.0, 1.0, len(t))


def lowpass(signal: Signal, cutoff_hz: float) -> Signal:
    """A one-pole low-pass filter."""
    alpha = 1.0 - np.exp(-2 * np.pi * cutoff_hz / RATE)
    out = np.empty_like(signal)
    state = 0.0
    for i, sample in enumerate(signal):
        state += alpha * (sample - state)
        out[i] = state
    return out


def highpass(signal: Signal, cutoff_hz: float) -> Signal:
    """A one-pole high-pass filter."""
    return signal - lowpass(signal, cutoff_hz)


def pop(t: Signal, pitch_hz: float, rng: np.random.Generator, wet: float = 0.4) -> Signal:
    """A soap-bubble pop: a short downward-gliding plop with a wet click."""
    plop = sweep(t, pitch_hz * 1.6, pitch_hz * 0.6, 0.5) * envelope(t, 0.002, 0.05)
    click = highpass(noise(t, rng), 2500.0) * envelope(t, 0.0005, 0.008)
    return plop + wet * click


def at(signal: Signal, seconds: float, total: int) -> Signal:
    """The signal placed into a silent buffer of ``total`` samples, starting at ``seconds``."""
    out = np.zeros(total)
    start = int(seconds * RATE)
    end = min(total, start + len(signal))
    if start < total:
        out[start:end] = signal[:end - start]
    return out


def finish(signal: Signal, peak: float = 0.85) -> Signal:
    """Normalized to the peak, with tiny fades so there are no clicks at the ends."""
    fade = min(len(signal) // 2, int(0.004 * RATE))
    if fade > 0:
        signal = signal.copy()
        signal[:fade] *= np.linspace(0.0, 1.0, fade)
        signal[-fade:] *= np.linspace(1.0, 0.0, fade)
    loudest = float(np.max(np.abs(signal))) if len(signal) else 0.0
    return signal * (peak / loudest) if loudest > 0 else signal


# ---------------------------------------------------------------------------------------------------------------
# The sounds
# ---------------------------------------------------------------------------------------------------------------

def wand_summon(rng: np.random.Generator) -> Signal:
    """Bubble Wand: an upward watery glissando of three little pops and a soft sparkle."""
    t = timeline(0.7)
    total = len(t)
    out = np.zeros(total)
    for index, pitch in enumerate((520.0, 700.0, 940.0)):
        out += at(pop(timeline(0.15), pitch, rng), 0.08 * index, total)
    out += 0.4 * at(bell(timeline(0.5), 1760.0, (1.0, 2.01, 3.03), 0.18, rng), 0.25, total)
    return finish(out)


def bubbleling_shoot(rng: np.random.Generator) -> Signal:
    """Bubbleling shot: a bright little blip with a puff of air."""
    t = timeline(0.18)
    blip = sweep(t, 900.0, 1500.0, 0.6) * envelope(t, 0.002, 0.05)
    puff = lowpass(noise(t, rng), 1800.0) * envelope(t, 0.001, 0.03)
    return finish(blip + 0.5 * puff, 0.6)


def bubbleling_hurt(rng: np.random.Generator) -> Signal:
    """Bubbleling hurt: a squeaky wobble."""
    t = timeline(0.22)
    wobble = np.sin(2 * np.pi * (1100 + 250 * np.sin(2 * np.pi * 30 * t)) * t) * envelope(t, 0.003, 0.08)
    return finish(wobble, 0.6)


def bubbleling_death(rng: np.random.Generator) -> Signal:
    """Bubbleling death: a stretched swelling tone and a big pop."""
    t = timeline(0.5)
    swell = sweep(t, 600.0, 300.0, 1.5) * envelope(t, 0.15, 0.2) * 0.4
    return finish(swell + at(pop(timeline(0.2), 400.0, rng, 0.7), 0.25, len(t)))


def bell_summon(rng: np.random.Generator) -> Signal:
    """Foam Bell: a warm golden bell stroke with a foamy fizz under it."""
    t = timeline(1.2)
    ring = bell(t, 660.0, (1.0, 2.0, 2.76, 5.4), 0.6, rng)
    fizz = highpass(noise(t, rng), 4000.0) * envelope(t, 0.01, 0.15) * 0.15
    return finish(ring * envelope(t, 0.002, 0.6) + fizz)


def ram_butt(rng: np.random.Generator) -> Signal:
    """Foam Ram butt: a soft heavy thump into foam."""
    t = timeline(0.35)
    thud = sweep(t, 140.0, 60.0, 0.5) * envelope(t, 0.003, 0.09)
    foam = lowpass(noise(t, rng), 900.0) * envelope(t, 0.002, 0.07) * 0.8
    return finish(thud + foam)


def ram_hurt(rng: np.random.Generator) -> Signal:
    """Foam Ram hurt: a short bleat."""
    t = timeline(0.4)
    vibrato = 1.0 + 0.04 * np.sin(2 * np.pi * 22 * t)
    voice = np.sign(np.sin(2 * np.pi * 330 * vibrato * t)) * 0.5 + np.sin(2 * np.pi * 660 * vibrato * t)
    return finish(lowpass(voice, 1800.0) * envelope(t, 0.02, 0.15), 0.6)


def ram_death(rng: np.random.Generator) -> Signal:
    """Foam Ram death: a falling bleat dissolving into foam."""
    t = timeline(0.8)
    voice = sweep(t, 360.0, 180.0, 0.8) * envelope(t, 0.02, 0.3)
    foam = lowpass(noise(t, rng), 2500.0) * envelope(t, 0.3, 0.25) * 0.5
    return finish(voice + foam)


def lantern_summon(rng: np.random.Generator) -> Signal:
    """Jellyfish Lantern: a glassy chime and a soft rising hum."""
    t = timeline(1.0)
    chime = bell(t, 1320.0, (1.0, 2.4, 3.9), 0.4, rng)
    hum = sweep(t, 220.0, 330.0) * envelope(t, 0.3, 0.4) * 0.3
    return finish(chime + hum)


def jelly_zap(rng: np.random.Generator) -> Signal:
    """Glow Jellyfish zap: a crackling electric buzz."""
    t = timeline(0.25)
    buzz = np.sign(np.sin(2 * np.pi * 120 * t)) * 0.3 + highpass(noise(t, rng), 3000.0)
    crackle = (rng.uniform(0, 1, len(t)) > 0.985).astype(float) * rng.uniform(-1, 1, len(t))
    return finish((buzz + 2.0 * crackle) * envelope(t, 0.002, 0.07), 0.55)


def jelly_hurt(rng: np.random.Generator) -> Signal:
    """Glow Jellyfish hurt: a wobbly glassy wail."""
    t = timeline(0.3)
    return finish(np.sin(2 * np.pi * (900 + 200 * np.sin(2 * np.pi * 14 * t)) * t) * envelope(t, 0.01, 0.1), 0.55)


def jelly_death(rng: np.random.Generator) -> Signal:
    """Glow Jellyfish death: a fading chime and a fizzling spark."""
    t = timeline(0.9)
    chime = bell(t, 1100.0, (1.0, 2.4), 0.5, rng) * envelope(t, 0.005, 0.35)
    spark = highpass(noise(t, rng), 5000.0) * envelope(t, 0.01, 0.2) * 0.3
    return finish(chime + spark)


def hive_summon(rng: np.random.Generator) -> Signal:
    """Bubble Hive: a swelling buzz of a swarm taking off."""
    t = timeline(0.9)
    swarm = np.zeros_like(t)
    for base in (210.0, 233.0, 251.0):
        swarm += np.sign(np.sin(2 * np.pi * base * (1 + 0.02 * np.sin(2 * np.pi * 9 * t)) * t))
    return finish(lowpass(swarm, 2500.0) * envelope(t, 0.4, 0.4), 0.6)


def bee_sting(rng: np.random.Generator) -> Signal:
    """Soap Bee sting: a quick high zip and a tiny pop."""
    t = timeline(0.15)
    zip_sound = sweep(t, 1800.0, 2600.0) * envelope(t, 0.002, 0.03)
    return finish(zip_sound + at(pop(timeline(0.08), 1400.0, rng), 0.04, len(t)), 0.5)


def bee_hurt(rng: np.random.Generator) -> Signal:
    """Soap Bee hurt: an angry buzz."""
    t = timeline(0.2)
    return finish(lowpass(np.sign(np.sin(2 * np.pi * 320 * t)), 3000.0) * envelope(t, 0.005, 0.06), 0.45)


def bee_death(rng: np.random.Generator) -> Signal:
    """Soap Bee death: a falling buzz and a pop."""
    t = timeline(0.35)
    buzz = lowpass(np.sign(sweep(t, 300.0, 120.0)), 2000.0) * envelope(t, 0.005, 0.12)
    return finish(buzz + at(pop(timeline(0.1), 900.0, rng), 0.2, len(t)), 0.5)


def orb_summon(rng: np.random.Generator) -> Signal:
    """Crystal Soap Orb: a deep crystal resonance building up and ringing out."""
    t = timeline(1.6)
    ring = bell(t, 330.0, (1.0, 2.76, 5.4, 8.93), 0.9, rng) * envelope(t, 0.25, 0.9)
    shimmer = bell(t, 2640.0, (1.0, 1.5), 0.3, rng) * 0.3
    return finish(ring + shimmer)


def guardian_blast(rng: np.random.Generator) -> Signal:
    """Crystal Guardian blast: a charged crystal whoom."""
    t = timeline(0.6)
    whoom = sweep(t, 90.0, 220.0, 0.4) * envelope(t, 0.02, 0.2)
    ring = bell(t, 880.0, (1.0, 2.76), 0.25, rng) * 0.6
    return finish(whoom + ring)


def guardian_hurt(rng: np.random.Generator) -> Signal:
    """Crystal Guardian hurt: a cracking clink."""
    t = timeline(0.3)
    clink = bell(t, 1900.0, (1.0, 2.3, 3.7), 0.06, rng)
    crack = highpass(noise(t, rng), 2000.0) * envelope(t, 0.001, 0.02)
    return finish(clink + crack, 0.6)


def guardian_death(rng: np.random.Generator) -> Signal:
    """Crystal Guardian death: shattering crystal, shard by shard."""
    t = timeline(1.0)
    total = len(t)
    out = np.zeros(total)
    for index in range(7):
        pitch = rng.uniform(1500.0, 3500.0)
        out += at(bell(timeline(0.3), pitch, (1.0, 2.3), 0.08, rng), index * 0.06 + rng.uniform(0, 0.03), total)
    out += lowpass(noise(t, rng), 1200.0) * envelope(t, 0.001, 0.15) * 0.6
    return finish(out)


def minion_recall(rng: np.random.Generator) -> Signal:
    """Recalling minions: a soft descending arpeggio of chimes."""
    t = timeline(0.8)
    out = np.zeros(len(t))
    for index, pitch in enumerate((1568.0, 1319.0, 1047.0)):
        out += at(bell(timeline(0.5), pitch, (1.0, 2.0), 0.2, rng), index * 0.09, len(t))
    return finish(out, 0.6)


def spark_hit(rng: np.random.Generator) -> Signal:
    """An electric bubble bursting on a target."""
    t = timeline(0.2)
    return finish(highpass(noise(t, rng), 2500.0) * envelope(t, 0.001, 0.04) + pop(t, 800.0, rng) * 0.5, 0.5)


def crystal_hit(rng: np.random.Generator) -> Signal:
    """A heavy energy bubble bursting: a pop with a crystal ring."""
    t = timeline(0.5)
    return finish(pop(t, 300.0, rng, 0.8) + bell(t, 1400.0, (1.0, 2.76), 0.15, rng) * 0.5)



def gurgle(t: Signal, rng: np.random.Generator, rate: float, low_hz: float, high_hz: float) -> Signal:
    """Boiling liquid: a stream of little pops at random pitches, about ``rate`` per second."""
    total = len(t)
    out = np.zeros(total)
    count = max(1, int(rate * total / RATE))
    for _ in range(count):
        start = rng.uniform(0.0, max(0.0, total / RATE - 0.06))
        out += at(pop(timeline(0.08), rng.uniform(low_hz, high_hz), rng, 0.2), start, total) * rng.uniform(0.3, 1.0)
    return out


def cauldron_summon(rng: np.random.Generator) -> Signal:
    """Foam Cauldron: a pot coming to the boil and a hollow lid clang."""
    t = timeline(1.1)
    boil = gurgle(t, rng, 26.0, 160.0, 420.0) * np.clip(t / 0.6, 0.0, 1.0)
    clang = at(bell(timeline(0.6), 240.0, (1.0, 2.32, 4.25), 0.3, rng), 0.7, len(t)) * 0.8
    return finish(boil + clang)






def marionette_summon(rng: np.random.Generator) -> Signal:
    """Rainbow Marionette: a music-box arpeggio up a major chord."""
    t = timeline(1.0)
    out = np.zeros(len(t))
    for index, pitch in enumerate((1047.0, 1319.0, 1568.0, 2093.0)):
        out += at(bell(timeline(0.5), pitch, (1.0, 3.0, 5.2), 0.2, rng), 0.1 * index, len(t))
    return finish(out, 0.7)





def storm_summon(rng: np.random.Generator) -> Signal:
    """Storm Bubble Staff: distant rumble and a rising wind."""
    t = timeline(1.4)
    rumble = lowpass(noise(t, rng), 120.0) * envelope(t, 0.3, 0.6) * 3.0
    wind = highpass(lowpass(noise(t, rng), 2500.0), 500.0) * np.clip(t / 1.2, 0.0, 1.0) * 0.5
    return finish(rumble + wind)


def storm_thunder(rng: np.random.Generator) -> Signal:
    """Storm Bubble lightning: a sharp crackle and a short boom."""
    t = timeline(0.9)
    crackle = highpass(noise(t, rng), 2500.0) * envelope(t, 0.001, 0.05)
    crackle *= (rng.uniform(0, 1, len(t)) > 0.6)
    boom = lowpass(noise(t, rng), 180.0) * envelope(t, 0.02, 0.3) * 4.0
    return finish(crackle + boom)


def storm_hurt(rng: np.random.Generator) -> Signal:
    """Storm Bubble hurt: a gusty whine."""
    t = timeline(0.35)
    gust = highpass(lowpass(noise(t, rng), 1800.0), 600.0) * envelope(t, 0.05, 0.1)
    whine = sweep(t, 700.0, 450.0) * envelope(t, 0.02, 0.12) * 0.4
    return finish(gust + whine, 0.6)


def storm_death(rng: np.random.Generator) -> Signal:
    """Storm Bubble death: a rolling thunder fading out, then the bubble pops."""
    t = timeline(1.2)
    roll = lowpass(noise(t, rng), 160.0) * envelope(t, 0.05, 0.45) * (1.0 + 0.5 * np.sin(2 * np.pi * 5 * t)) * 3.0
    return finish(roll + at(pop(timeline(0.2), 320.0, rng, 0.6), 0.85, len(t)))


def egg_summon(rng: np.random.Generator) -> Signal:
    """Abyssal Bubble Egg: a deep underwater gurgle, then the egg cracks open."""
    t = timeline(1.2)
    deep = sweep(t, 70.0, 50.0) * envelope(t, 0.2, 0.5) * 0.6
    bubbles = gurgle(t, rng, 14.0, 90.0, 220.0) * 0.8
    crack = at(highpass(noise(timeline(0.1), rng), 1800.0) * envelope(timeline(0.1), 0.001, 0.02), 0.85, len(t))
    return finish(deep + bubbles + crack)


def angler_bite(rng: np.random.Generator) -> Signal:
    """Abyssal Angler bite: a heavy chomp with a click of teeth."""
    t = timeline(0.3)
    chomp = sweep(t, 160.0, 70.0, 0.5) * envelope(t, 0.003, 0.07)
    click = highpass(noise(t, rng), 3000.0) * envelope(t, 0.0005, 0.006)
    return finish(chomp + 0.8 * click)


def angler_hurt(rng: np.random.Generator) -> Signal:
    """Abyssal Angler hurt: a bubbly low grunt."""
    t = timeline(0.35)
    grunt = lowpass(np.sign(np.sin(2 * np.pi * 95 * t)), 600.0) * envelope(t, 0.01, 0.1)
    return finish(grunt + 0.5 * gurgle(t, rng, 20.0, 150.0, 300.0), 0.6)


def angler_death(rng: np.random.Generator) -> Signal:
    """Abyssal Angler death: it sinks away with a falling moan and rising bubbles."""
    t = timeline(1.2)
    moan = sweep(t, 140.0, 55.0, 0.8) * envelope(t, 0.05, 0.5)
    bubbles = gurgle(t, rng, 18.0, 300.0, 900.0) * np.clip(t / 0.8, 0.0, 1.0) * 0.6
    return finish(moan + bubbles)


def core_summon(rng: np.random.Generator) -> Signal:
    """Celestial Soap Core: a soft choir-like chord swelling up under a shimmer of chimes."""
    t = timeline(1.8)
    chord = sum(np.sin(2 * np.pi * pitch * t) + 0.3 * np.sin(2 * np.pi * pitch * 2.0 * t)
                for pitch in (392.0, 494.0, 587.0, 784.0))
    pad = chord * envelope(t, 0.6, 0.7) * (1.0 + 0.03 * np.sin(2 * np.pi * 5 * t))
    shimmer = bell(t, 3136.0, (1.0, 1.5, 2.0), 0.4, rng) * envelope(t, 0.5, 0.6) * 0.5
    return finish(pad + shimmer)


def spirit_beam(rng: np.random.Generator) -> Signal:
    """Celestial Spirit star shot: a clear high ping with a shimmering tail."""
    t = timeline(0.5)
    ping = bell(t, 2349.0, (1.0, 2.0, 3.0), 0.15, rng)
    tail = sweep(t, 3000.0, 4200.0) * envelope(t, 0.01, 0.15) * 0.2
    return finish(ping + tail, 0.6)



def spirit_hurt(rng: np.random.Generator) -> Signal:
    """Celestial Spirit hurt: a glassy tone that bends down."""
    t = timeline(0.35)
    return finish(sweep(t, 1800.0, 1300.0) * envelope(t, 0.005, 0.12) + bell(t, 2600.0, (1.0,), 0.05, rng) * 0.4,
                  0.55)


def spirit_death(rng: np.random.Generator) -> Signal:
    """Celestial Spirit death: a great shimmering chord fading into silence."""
    t = timeline(2.0)
    chord = sum(bell(t, pitch, (1.0, 2.0, 3.0), 1.0, rng) for pitch in (784.0, 988.0, 1175.0, 1568.0))
    sparkle = highpass(noise(t, rng), 6000.0) * envelope(t, 0.3, 0.6) * 0.15
    return finish(chord * envelope(t, 0.02, 0.9) + sparkle)


def star_hit(rng: np.random.Generator) -> Signal:
    """A star bolt bursting: a twinkle and a soft pop."""
    t = timeline(0.4)
    twinkle = bell(t, 2794.0, (1.0, 1.5, 2.0), 0.1, rng)
    return finish(twinkle + 0.6 * pop(t, 600.0, rng, 0.3), 0.6)



def clicks(t: Signal, rng: np.random.Generator, count: int, pitch_hz: float) -> Signal:
    """A few dry clicks spread over the sound, like a crab's claws tapping."""
    total = len(t)
    out = np.zeros(total)
    for _ in range(count):
        tick = bell(timeline(0.04), pitch_hz * rng.uniform(0.85, 1.2), (1.0, 2.3), 0.008, rng)
        out += at(tick, rng.uniform(0.0, max(0.0, total / RATE - 0.05)), total)
    return out


def crab_ambient(rng: np.random.Generator) -> Signal:
    """Bubble Crab idle: claws tapping and a bubble blip."""
    t = timeline(0.6)
    return finish(clicks(t, rng, 5, 2400.0) + 0.5 * at(pop(timeline(0.1), 900.0, rng), 0.4, len(t)), 0.5)


def crab_pinch(rng: np.random.Generator) -> Signal:
    """Bubble Crab pinch: a sharp snap."""
    t = timeline(0.2)
    snap = bell(t, 1900.0, (1.0, 2.6), 0.02, rng) + highpass(noise(t, rng), 3000.0) * envelope(t, 0.0005, 0.01)
    return finish(snap, 0.65)


def crab_hurt(rng: np.random.Generator) -> Signal:
    """Bubble Crab hurt: a frantic clatter."""
    t = timeline(0.3)
    return finish(clicks(t, rng, 8, 2000.0) + 0.4 * sweep(t, 900.0, 600.0) * envelope(t, 0.005, 0.08), 0.55)


def crab_death(rng: np.random.Generator) -> Signal:
    """Bubble Crab death: a clatter and its bubble popping."""
    t = timeline(0.6)
    return finish(clicks(t, rng, 6, 1700.0) + at(pop(timeline(0.2), 420.0, rng, 0.6), 0.25, len(t)))


def golem_ambient(rng: np.random.Generator) -> Signal:
    """Foam Golem idle: a deep squelching groan."""
    t = timeline(1.0)
    groan = lowpass(np.sign(np.sin(2 * np.pi * (70 + 8 * np.sin(2 * np.pi * 2 * t)) * t)), 400.0)
    squelch = gurgle(t, rng, 8.0, 100.0, 200.0) * 0.6
    return finish(groan * envelope(t, 0.2, 0.35) + squelch, 0.6)


def golem_slam(rng: np.random.Generator) -> Signal:
    """Foam Golem slam: a heavy wet thud."""
    t = timeline(0.5)
    thud = sweep(t, 110.0, 45.0, 0.4) * envelope(t, 0.003, 0.12)
    splat = lowpass(noise(t, rng), 1200.0) * envelope(t, 0.002, 0.1)
    return finish(thud + splat)


def golem_hurt(rng: np.random.Generator) -> Signal:
    """Foam Golem hurt: a grunt and a splash of foam."""
    t = timeline(0.4)
    grunt = lowpass(np.sign(np.sin(2 * np.pi * 85 * t)), 500.0) * envelope(t, 0.01, 0.12)
    return finish(grunt + gurgle(t, rng, 15.0, 150.0, 300.0) * 0.5, 0.65)


def golem_death(rng: np.random.Generator) -> Signal:
    """Foam Golem death: it collapses into a hissing heap of foam."""
    t = timeline(1.3)
    fall = sweep(t, 90.0, 35.0, 0.6) * envelope(t, 0.02, 0.4)
    hiss = highpass(noise(t, rng), 2500.0) * envelope(t, 0.3, 0.5) * 0.4
    return finish(fall + hiss + gurgle(t, rng, 20.0, 120.0, 320.0) * 0.5)


def hopper_ambient(rng: np.random.Generator) -> Signal:
    """Amber Hopper idle: a fizzy croak."""
    t = timeline(0.45)
    croak = lowpass(np.sign(np.sin(2 * np.pi * 180 * t)), 900.0) * envelope(t, 0.01, 0.12)
    fizz = highpass(noise(t, rng), 5000.0) * envelope(t, 0.05, 0.2) * 0.3
    return finish(croak + fizz, 0.55)


def hopper_hop(rng: np.random.Generator) -> Signal:
    """Amber Hopper bite: a sticky splat with a fizz."""
    t = timeline(0.3)
    splat = lowpass(noise(t, rng), 1500.0) * envelope(t, 0.002, 0.05)
    return finish(splat + pop(t, 500.0, rng, 0.3) + highpass(noise(t, rng), 5000.0) * envelope(t, 0.02, 0.1) * 0.3,
                  0.6)


def hopper_hurt(rng: np.random.Generator) -> Signal:
    """Amber Hopper hurt: a squeaky croak."""
    t = timeline(0.3)
    return finish(lowpass(np.sign(sweep(t, 320.0, 240.0)), 1500.0) * envelope(t, 0.005, 0.08), 0.55)


def hopper_death(rng: np.random.Generator) -> Signal:
    """Amber Hopper death: it bursts in a cloud of fizz."""
    t = timeline(0.9)
    burst = pop(t, 260.0, rng, 0.8)
    fizz = highpass(noise(t, rng), 4000.0) * envelope(t, 0.05, 0.4) * 0.5
    return finish(burst + fizz)


def moth_ambient(rng: np.random.Generator) -> Signal:
    """Soap Moth idle: a soft papery flutter with a faint chime."""
    t = timeline(0.6)
    flutter = highpass(lowpass(noise(t, rng), 3000.0), 800.0) * (0.5 + 0.5 * np.sin(2 * np.pi * 28 * t))
    chime = bell(t, 3520.0, (1.0, 2.0), 0.2, rng) * 0.15
    return finish(flutter * envelope(t, 0.1, 0.2) + chime, 0.4)


def moth_hurt(rng: np.random.Generator) -> Signal:
    """Soap Moth hurt: a quick startled flutter."""
    t = timeline(0.25)
    flutter = highpass(noise(t, rng), 1500.0) * (0.5 + 0.5 * np.sin(2 * np.pi * 45 * t))
    return finish(flutter * envelope(t, 0.005, 0.08), 0.45)


def moth_death(rng: np.random.Generator) -> Signal:
    """Soap Moth death: a fading flutter and a twinkle of dust."""
    t = timeline(0.8)
    flutter = highpass(noise(t, rng), 1200.0) * (0.5 + 0.5 * np.sin(2 * np.pi * 20 * t)) * envelope(t, 0.01, 0.25)
    twinkle = at(bell(timeline(0.4), 2637.0, (1.0, 1.5, 2.0), 0.15, rng), 0.3, len(t)) * 0.5
    return finish(flutter + twinkle, 0.5)


def turtle_ambient(rng: np.random.Generator) -> Signal:
    """Pearl Turtle idle: a slow contented hum."""
    t = timeline(0.7)
    return finish(sweep(t, 160.0, 140.0) * envelope(t, 0.15, 0.25) * (1.0 + 0.2 * np.sin(2 * np.pi * 6 * t)), 0.45)


def turtle_hide(rng: np.random.Generator) -> Signal:
    """Pearl Turtle hides: a hollow shell clunk with a pearly ring."""
    t = timeline(0.5)
    clunk = bell(t, 320.0, (1.0, 2.4), 0.05, rng)
    ring = bell(t, 2093.0, (1.0, 2.76), 0.2, rng) * 0.4
    return finish(clunk + ring, 0.6)


def turtle_hurt(rng: np.random.Generator) -> Signal:
    """Pearl Turtle hurt: a low startled grunt."""
    t = timeline(0.3)
    return finish(sweep(t, 220.0, 150.0) * envelope(t, 0.005, 0.1), 0.5)


def turtle_death(rng: np.random.Generator) -> Signal:
    """Pearl Turtle death: a sinking hum and a pearl rolling off."""
    t = timeline(1.0)
    hum = sweep(t, 180.0, 90.0) * envelope(t, 0.02, 0.35)
    roll = sum(at(bell(timeline(0.2), 2400.0 - 150.0 * k, (1.0,), 0.05, rng), 0.4 + 0.08 * k, len(t))
               for k in range(4)) * 0.4
    return finish(hum + roll)


def mimic_reveal(rng: np.random.Generator) -> Signal:
    """Bubble Mimic reveal: a wet tearing pop and a deep snarl."""
    t = timeline(0.9)
    tear = highpass(noise(t, rng), 800.0) * envelope(t, 0.005, 0.12)
    snarl = lowpass(np.sign(np.sin(2 * np.pi * (60 + 20 * np.sin(2 * np.pi * 9 * t)) * t)), 700.0)
    return finish(tear + pop(t, 220.0, rng, 0.8) + snarl * envelope(t, 0.1, 0.35) * 0.8)


def mimic_chomp(rng: np.random.Generator) -> Signal:
    """Bubble Mimic bite: a big wet chomp."""
    t = timeline(0.35)
    chomp = sweep(t, 130.0, 55.0, 0.5) * envelope(t, 0.002, 0.08)
    teeth = highpass(noise(t, rng), 2500.0) * envelope(t, 0.0005, 0.01)
    return finish(chomp + teeth + 0.4 * gurgle(t, rng, 15.0, 150.0, 300.0))


def mimic_ambient(rng: np.random.Generator) -> Signal:
    """Bubble Mimic idle, revealed: a hungry gurgling growl."""
    t = timeline(1.0)
    growl = lowpass(np.sign(np.sin(2 * np.pi * (55 + 6 * np.sin(2 * np.pi * 3 * t)) * t)), 500.0)
    return finish(growl * envelope(t, 0.2, 0.4) + 0.5 * gurgle(t, rng, 10.0, 100.0, 220.0), 0.55)


def mimic_hurt(rng: np.random.Generator) -> Signal:
    """Bubble Mimic hurt: a rubbery squeal."""
    t = timeline(0.35)
    return finish(sweep(t, 500.0, 260.0) * envelope(t, 0.005, 0.1) + pop(t, 300.0, rng, 0.3) * 0.5, 0.6)


def mimic_death(rng: np.random.Generator) -> Signal:
    """Bubble Mimic death: a long deflating moan and a big burst."""
    t = timeline(1.4)
    moan = sweep(t, 150.0, 40.0, 0.7) * envelope(t, 0.05, 0.5)
    return finish(moan + at(pop(timeline(0.3), 180.0, rng, 1.0), 0.9, len(t)))



def sacrifice_save(rng: np.random.Generator) -> Signal:
    """Sacrificial Bubble: a big bubble bursts, then a warm rising chord as the owner is saved."""
    t = timeline(1.6)
    burst = pop(timeline(0.4), 240.0, rng, 1.0)
    chord = sum(np.sin(2 * np.pi * pitch * t) for pitch in (523.0, 659.0, 784.0, 1047.0))
    rise = chord * envelope(t, 0.3, 0.6) * (1.0 + 0.04 * np.sin(2 * np.pi * 6 * t)) * 0.4
    return finish(at(burst, 0.0, len(t)) + rise + bell(t, 2093.0, (1.0, 2.0), 0.6, rng) * 0.3)




def slime_lob(rng: np.random.Generator) -> Signal:
    """Foam Slime Bomber launch: a deep gloopy squelch that pops up into the air."""
    t = timeline(0.5)
    gloop = sweep(t, 120.0, 260.0, 0.5) * envelope(t, 0.02, 0.12)
    return finish(gloop + 0.6 * gurgle(t, rng, 30.0, 150.0, 320.0) + at(pop(timeline(0.15), 500.0, rng), 0.18, len(t)))


def slime_hurt(rng: np.random.Generator) -> Signal:
    """Foam Slime Bomber hurt: a wobbling squelch."""
    t = timeline(0.35)
    wobble = sweep(t, 220.0, 140.0) * (1.0 + 0.4 * np.sin(2 * np.pi * 18 * t)) * envelope(t, 0.01, 0.1)
    return finish(wobble + 0.4 * gurgle(t, rng, 20.0, 200.0, 400.0), 0.6)


def slime_death(rng: np.random.Generator) -> Signal:
    """Foam Slime Bomber death: it slumps and fizzes away into a puddle."""
    t = timeline(1.1)
    slump = sweep(t, 160.0, 50.0, 0.6) * envelope(t, 0.02, 0.35)
    fizz = highpass(noise(t, rng), 3500.0) * envelope(t, 0.2, 0.5) * 0.35
    return finish(slump + fizz + 0.5 * gurgle(t, rng, 25.0, 150.0, 350.0))


def dancer_strike(rng: np.random.Generator) -> Signal:
    """Soap Dancer blow: a quick airy swish and a soft pop."""
    t = timeline(0.25)
    swish = highpass(lowpass(noise(t, rng), 5000.0), 1500.0) * envelope(t, 0.01, 0.05)
    return finish(swish + 0.6 * pop(t, 900.0, rng, 0.2), 0.55)


def dancer_dodge(rng: np.random.Generator) -> Signal:
    """Soap Dancer dodge: a fast twirling swish and a bright little chime."""
    t = timeline(0.45)
    swirl = highpass(noise(t, rng), 2000.0) * envelope(t, 0.02, 0.1) * (0.6 + 0.4 * np.sin(2 * np.pi * 14 * t))
    chime = bell(t, 2637.0, (1.0, 2.0), 0.12, rng) * 0.5
    return finish(swirl + chime, 0.55)


def dancer_hurt(rng: np.random.Generator) -> Signal:
    """Soap Dancer hurt: a glassy squeak."""
    t = timeline(0.25)
    return finish(sweep(t, 1500.0, 1100.0) * envelope(t, 0.005, 0.07), 0.5)


def dancer_death(rng: np.random.Generator) -> Signal:
    """Soap Dancer death: a music box winding down and a last pop."""
    t = timeline(1.4)
    total = len(t)
    out = np.zeros(total)
    for index, pitch in enumerate((1568.0, 1319.0, 1175.0, 1047.0, 880.0)):
        out += at(bell(timeline(0.4), pitch, (1.0, 3.0), 0.15, rng), 0.12 * index * (1.0 + 0.25 * index), total)
    return finish(out + at(pop(timeline(0.2), 700.0, rng), 1.1, total), 0.6)


def jelly_charge(rng: np.random.Generator) -> Signal:
    """Storm Jellyfish charge: a rising electric whine with crackles."""
    t = timeline(0.7)
    whine = sweep(t, 300.0, 1400.0, 0.3) * np.clip(t / 0.6, 0.0, 1.0) * 0.5
    crackle = highpass(noise(t, rng), 3000.0) * (rng.uniform(0, 1, len(t)) > 0.85) * np.clip(t / 0.6, 0.0, 1.0)
    return finish(whine + 0.6 * crackle, 0.6)


def kraken_grab(rng: np.random.Generator) -> Signal:
    """Bubble Kraken grab: a wet slap and a sucking squelch."""
    t = timeline(0.45)
    slap = lowpass(noise(t, rng), 1800.0) * envelope(t, 0.002, 0.04)
    suck = sweep(t, 400.0, 160.0) * envelope(t, 0.05, 0.12) * 0.6
    return finish(slap + suck + 0.4 * gurgle(t, rng, 20.0, 150.0, 300.0))


def kraken_throw(rng: np.random.Generator) -> Signal:
    """Bubble Kraken fling: a heavy whoosh."""
    t = timeline(0.5)
    whoosh = highpass(lowpass(noise(t, rng), 1500.0), 200.0) * envelope(t, 0.08, 0.15)
    return finish(whoosh * (1.0 + 0.5 * np.sin(2 * np.pi * 3 * t)), 0.6)


def guardian_shield(rng: np.random.Generator) -> Signal:
    """Astral Guardian shield: a soft shimmering chord as the bubble closes around its owner."""
    t = timeline(1.2)
    chord = sum(np.sin(2 * np.pi * pitch * t) for pitch in (659.0, 831.0, 988.0))
    shimmer = bell(t, 2637.0, (1.0, 1.5, 2.0), 0.5, rng) * 0.3
    return finish(chord * envelope(t, 0.15, 0.5) * 0.4 + shimmer)


def foam_splat(rng: np.random.Generator) -> Signal:
    """A foam glob landing: a wet splat and a spray of popping bubbles."""
    t = timeline(0.5)
    splat = lowpass(noise(t, rng), 1500.0) * envelope(t, 0.002, 0.06)
    return finish(splat + 0.7 * gurgle(t, rng, 40.0, 400.0, 900.0))


def shield_pop(rng: np.random.Generator) -> Signal:
    """Sacrificial Bubble shield taking a blow: a firm pop with a glassy ring."""
    t = timeline(0.5)
    return finish(pop(t, 300.0, rng, 0.6) + bell(t, 1760.0, (1.0, 2.76), 0.15, rng) * 0.4, 0.7)



# ---------------------------------------------------------------------------------------------------------------
# Warrior weapons: a kit of ten sounds per weapon, shaped by the weapon's profile
# ---------------------------------------------------------------------------------------------------------------

@dataclass(frozen=True)
class WeaponProfile:
    """The character of a warrior weapon's sounds.

    Attributes:
        swing_band: the whoosh's band (low, high Hz): long blades low and airy, small blades high and sharp.
        swing_seconds: length of a swing's whoosh.
        metal_hz: base pitch of the weapon's ring and clank.
        weight: 0..1, how much low thud its blows carry.
        shimmer: 0..1, how much soap-bubble sparkle colours its sounds.
        special: the special ability's own sound.
    """

    swing_band: tuple[float, float]
    swing_seconds: float
    metal_hz: float
    weight: float
    shimmer: float
    special: Callable[[np.random.Generator], Signal]


def whoosh(rng: np.random.Generator, band: tuple[float, float], seconds: float, attack: float = 0.06) -> Signal:
    """Air cut by a blade: band-passed noise swelling and fading, its pitch rising a little through the swing."""
    t = timeline(seconds)
    air = highpass(lowpass(noise(t, rng), band[1]), band[0])
    rise = sweep(t, band[0] * 0.6, band[0] * 1.1) * 0.15
    return (air + rise) * envelope(t, attack, seconds * 0.45)


def sparkle(rng: np.random.Generator, seconds: float, amount: float) -> Signal:
    """A few high soap-bubble chimes."""
    t = timeline(seconds)
    out = np.zeros(len(t))
    for index in range(4):
        out += at(bell(timeline(0.25), rng.uniform(2600.0, 4200.0), (1.0, 2.0), 0.08, rng),
                  index * seconds / 5.0, len(t))
    return out * amount * 0.35


def thud(t: Signal, weight: float) -> Signal:
    """A low body blow, heavier with weight."""
    return sweep(t, 140.0 - 60.0 * weight, 45.0, 0.5) * envelope(t, 0.003, 0.08 + 0.12 * weight) * (0.3 + weight)


def weapon_kit(profile: WeaponProfile) -> dict[str, Callable[[np.random.Generator], Signal]]:
    """The ten sounds of a warrior weapon (see ``WeaponSounds.java``)."""

    def equip(rng: np.random.Generator) -> Signal:
        t = timeline(0.8)
        shing = bell(t, profile.metal_hz * 2.0, (1.0, 2.76, 5.4), 0.25, rng) * 0.6
        scrape = highpass(noise(t, rng), 3000.0) * envelope(t, 0.02, 0.12) * 0.5
        return finish(shing + scrape + at(sparkle(rng, 0.5, profile.shimmer), 0.15, len(t)), 0.7)

    def swing(rng: np.random.Generator) -> Signal:
        return finish(whoosh(rng, profile.swing_band, profile.swing_seconds), 0.6)

    def hit(rng: np.random.Generator) -> Signal:
        t = timeline(0.35)
        slice_ = highpass(noise(t, rng), 2500.0) * envelope(t, 0.001, 0.03)
        return finish(thud(t, profile.weight) + slice_ + pop(t, 600.0, rng, 0.3) * 0.4, 0.8)

    def miss(rng: np.random.Generator) -> Signal:
        return finish(whoosh(rng, profile.swing_band, profile.swing_seconds * 0.8, 0.1), 0.35)

    def crit(rng: np.random.Generator) -> Signal:
        t = timeline(0.7)
        ring = bell(t, profile.metal_hz * 3.0, (1.0, 2.0, 3.0), 0.2, rng) * 0.5
        return finish(thud(t, profile.weight) * 1.3 + ring + sparkle(rng, 0.7, 0.4 + profile.shimmer), 0.9)

    def charge(rng: np.random.Generator) -> Signal:
        t = timeline(1.4)
        hum = sweep(t, 110.0 + 80.0 * (1.0 - profile.weight), 420.0) * np.clip(t / 1.2, 0.0, 1.0) * 0.5
        rush = highpass(lowpass(noise(t, rng), 2000.0), 300.0) * np.clip(t / 1.4, 0.0, 1.0) * 0.4
        return finish(hum + rush + sparkle(rng, 1.4, profile.shimmer) * 0.6, 0.6)

    def charged(rng: np.random.Generator) -> Signal:
        t = timeline(0.9)
        big = whoosh(rng, (profile.swing_band[0] * 0.7, profile.swing_band[1]), 0.9, 0.03)
        ring = at(bell(timeline(0.6), profile.metal_hz * 1.5, (1.0, 2.76), 0.2, rng), 0.12, len(t)) * 0.4
        return finish(big + ring + at(thud(timeline(0.4), profile.weight), 0.1, len(t)) * 1.2, 0.9)

    def block(rng: np.random.Generator) -> Signal:
        t = timeline(0.4)
        clank = bell(t, profile.metal_hz * 0.8, (1.0, 1.6, 2.9), 0.05, rng)
        return finish(clank + lowpass(noise(t, rng), 1500.0) * envelope(t, 0.001, 0.04) * 0.6, 0.75)

    def parry(rng: np.random.Generator) -> Signal:
        t = timeline(0.9)
        ping = bell(t, profile.metal_hz * 2.5, (1.0, 2.0, 4.1), 0.4, rng) * 0.7
        clank = bell(t, profile.metal_hz, (1.0, 1.6), 0.04, rng)
        return finish(ping + clank + at(sparkle(rng, 0.6, profile.shimmer), 0.0, len(t)), 0.85)

    return {"equip": equip, "swing": swing, "hit": hit, "miss": miss, "crit": crit, "charge": charge,
            "charged": charged, "special": profile.special, "block": block, "parry": parry}


def glaive_special(rng: np.random.Generator) -> Signal:
    """Abyssal Crescent: a long rising whoosh, a shimmering energy sweep and a chime as the crescent flies."""
    t = timeline(1.2)
    rush = whoosh(rng, (500.0, 4000.0), 1.2, 0.15)
    energy = sweep(t, 700.0, 2800.0, 1.5) * envelope(t, 0.2, 0.6) * 0.25
    chime = at(bell(timeline(0.8), 1760.0, (1.0, 1.5, 2.0), 0.4, rng), 0.35, len(t)) * 0.5
    return finish(rush + energy + chime + sparkle(rng, 1.2, 0.8), 0.85)


def rumble(rng: np.random.Generator, seconds: float, cutoff: float = 180.0) -> Signal:
    """Ground shaking: low-passed noise under a slow swell and long fade."""
    t = timeline(seconds)
    return lowpass(noise(t, rng), cutoff) * envelope(t, 0.01, seconds * 0.4) * 2.5


def slayer_special(rng: np.random.Generator) -> Signal:
    """Dragon Execution: the blade hauled up with a deep strain, a pause, then a crash, a roaring rumble running
    away and a low ring of the steel."""
    t = timeline(2.2)
    strain = sweep(t, 55.0, 90.0) * envelope(t, 0.4, 0.25) * 0.4
    crash = at(highpass(noise(timeline(0.5), rng), 400.0) * envelope(timeline(0.5), 0.001, 0.12), 0.55, len(t))
    boom = at(thud(timeline(0.8), 1.0) * 1.6, 0.55, len(t)) + at(rumble(rng, 1.6), 0.55, len(t))
    ring = at(bell(timeline(1.2), 220.0, (1.0, 2.76, 5.4), 0.6, rng) * 0.3, 0.6, len(t))
    return finish(strain + crash + boom + ring, 0.95)


def maul_special(rng: np.random.Generator) -> Signal:
    """Ground Collapse: a held breath, the slam, and the ground caving in with cracking stone and a long rumble."""
    t = timeline(2.0)
    slam = at(thud(timeline(0.7), 1.0) * 1.8, 0.35, len(t))
    cave = at(rumble(rng, 1.6, 140.0) * 1.3, 0.35, len(t))
    cracks = np.zeros(len(t))
    for index in range(6):
        cracks += at(pop(timeline(0.12), rng.uniform(900.0, 1800.0), rng, 0.6), 0.4 + index * 0.13, len(t)) * 0.35
    return finish(slam + cave + cracks, 0.95)


def axe_special(rng: np.random.Generator) -> Signal:
    """Titan Breaker: a trembling wind-up, the smash, a splitting crack running away and a hot sizzle."""
    t = timeline(1.8)
    tremble = sweep(t, 70.0, 75.0) * (0.5 + 0.5 * np.sin(t * 2.0 * np.pi * 14.0)) * envelope(t, 0.2, 0.15) * 0.3
    smash = at(thud(timeline(0.6), 0.9) * 1.6, 0.5, len(t)) + at(rumble(rng, 0.9), 0.5, len(t))
    split = at(highpass(noise(timeline(0.7), rng), 1200.0) * envelope(timeline(0.7), 0.005, 0.25) * 0.6, 0.5,
               len(t))
    sizzle = at(highpass(noise(timeline(0.9), rng), 5000.0) * envelope(timeline(0.9), 0.1, 0.3) * 0.25, 0.7, len(t))
    return finish(tremble + smash + split + sizzle, 0.9)


def blades_special(rng: np.random.Generator) -> Signal:
    """Phantom Dance: a flurry of quick high whooshes, each with a bright tick, rising in pitch, then two crossing
    rings and a sparkle as the final wave cuts."""
    t = timeline(2.0)
    out = np.zeros(len(t))
    for index in range(6):
        start = 0.12 + index * 0.2
        out += at(whoosh(rng, (1200.0 + 150.0 * index, 7000.0), 0.16, 0.02), start, len(t)) * 0.8
        out += at(bell(timeline(0.2), 2400.0 + 160.0 * index, (1.0, 2.0), 0.05, rng), start + 0.1, len(t)) * 0.3
    for offset, pitch in ((1.6, 1320.0), (1.64, 1760.0)):
        out += at(bell(timeline(0.4), pitch, (1.0, 2.76), 0.25, rng), offset, len(t)) * 0.45
    out += at(sparkle(rng, 0.4, 1.0), 1.6, len(t))
    return finish(out, 0.85)


def gauntlets_special(rng: np.random.Generator) -> Signal:
    """Bubble Barrage: a drum roll of punches popping bubbles, then one heavy blow and a rushing soap wave."""
    t = timeline(2.0)
    out = np.zeros(len(t))
    for index in range(8):
        start = 0.08 + index * 0.15
        out += at(thud(timeline(0.12), 0.5), start, len(t)) * 0.8
        out += at(pop(timeline(0.1), rng.uniform(500.0, 900.0), rng, 0.5), start + 0.01, len(t)) * 0.4
    out += at(thud(timeline(0.5), 0.9) * 1.6, 1.6, len(t))
    out += at(whoosh(rng, (300.0, 3000.0), 0.4, 0.03), 1.62, len(t)) * 0.8
    out += at(sparkle(rng, 0.4, 0.8), 1.65, len(t))
    return finish(out, 0.9)


def chakram_special(rng: np.random.Generator) -> Signal:
    """Royal Orbit: two whirling blades circling, their hums swelling and fading as they pass (each its own
    pitch), over a rising golden chime and a fizz of bubbles."""
    t = timeline(2.4)
    out = np.zeros(len(t))
    for pitch, rate, phase in ((620.0, 3.0, 0.0), (780.0, 3.0, np.pi)):
        hum = sweep(t, pitch * 0.9, pitch * 1.1) * 0.25 + highpass(noise(t, rng), 3000.0) * 0.15
        passing = 0.55 + 0.45 * np.sin(2.0 * np.pi * rate * t + phase)
        out += hum * passing * envelope(t, 0.3, 1.2)
    out += at(bell(timeline(1.0), 1046.0, (1.0, 2.0, 3.0), 0.4, rng) * 0.35, 0.05, len(t))
    out += sparkle(rng, 2.4, 1.2)
    return finish(out, 0.85)


def chain_special(rng: np.random.Generator) -> Signal:
    """Serpent Bind: a chain rattling out fast, a clank as it wraps, then a heavy pull with links grinding."""
    t = timeline(2.0)
    out = np.zeros(len(t))
    for index in range(14):
        start = 0.02 + index * 0.03
        out += at(bell(timeline(0.06), rng.uniform(2600.0, 3400.0), (1.0, 2.7), 0.015, rng), start, len(t)) * 0.4
    out += at(whoosh(rng, (500.0, 4000.0), 0.4, 0.02), 0.0, len(t)) * 0.6
    out += at(bell(timeline(0.6), 330.0, (1.0, 2.4, 5.1), 0.2, rng) * 0.7, 0.45, len(t))
    for index in range(10):
        start = 0.9 + index * 0.06
        out += at(bell(timeline(0.08), rng.uniform(1800.0, 2400.0), (1.0, 2.3), 0.02, rng), start, len(t)) * 0.3
    out += at(thud(timeline(0.4), 0.6), 0.9, len(t))
    return finish(out, 0.9)


def scythe_special(rng: np.random.Generator) -> Signal:
    """Eclipse Harvest: a dark hum swelling as the scythe rises, a great sweeping whoosh around, then soft chimes
    as the motes fly home."""
    t = timeline(2.2)
    hum = (sweep(t, 70.0, 110.0) + sweep(t, 105.0, 165.0) * 0.5) * envelope(t, 0.5, 0.35) * 0.35
    swirl = at(whoosh(rng, (250.0, 2800.0), 0.6, 0.15), 0.55, len(t)) * 1.1
    out = hum + swirl
    for index in range(5):
        out += at(bell(timeline(0.4), 1320.0 + 110.0 * index, (1.0, 2.0), 0.15, rng), 1.0 + index * 0.13,
                  len(t)) * 0.25
    return finish(out, 0.85)


def splitter_special(rng: np.random.Generator) -> Signal:
    """Worldsplitter: energy gathering in three rising pulses, then the world tearing: a crack, a deep boom, a
    ripping roar running away and a shimmering ring slowly fading."""
    t = timeline(3.4)
    out = np.zeros(len(t))
    for index, start in enumerate((0.15, 0.45, 0.75)):
        pulse = timeline(0.35)
        out += at(sweep(pulse, 180.0 + 90.0 * index, 360.0 + 140.0 * index) * envelope(pulse, 0.08, 0.12) * 0.35,
                  start, len(t))
    out += at(sweep(timeline(1.1), 120.0, 900.0, 2.0) * envelope(timeline(1.1), 0.9, 0.1) * 0.3, 0.1, len(t))
    crack = highpass(noise(timeline(0.4), rng), 1500.0) * envelope(timeline(0.4), 0.001, 0.08)
    out += at(crack, 1.2, len(t))
    out += at(thud(timeline(0.9), 1.0) * 2.0, 1.2, len(t))
    out += at(rumble(rng, 1.8, 220.0), 1.22, len(t))
    ring = bell(timeline(2.0), 520.0, (1.0, 1.5, 2.76, 4.2), 0.9, rng) * 0.3
    out += at(ring, 1.25, len(t))
    out += at(sparkle(rng, 1.6, 1.4), 1.3, len(t))
    return finish(out, 0.95)


def reaper_special(rng: np.random.Generator) -> Signal:
    """Reaper's Maelstrom: a whirling rush building as the four blades spin faster, a low pull drawing in, the
    thrum of each pass, then a ringing cross as the foes are flung out."""
    t = timeline(2.6)
    out = np.zeros(len(t))
    for index in range(7):
        start = 0.15 + index * 0.2
        out += at(whoosh(rng, (420.0 + 40.0 * index, 4200.0), 0.3, 0.05), start, len(t)) * (0.5 + 0.07 * index)
    pull = sweep(t, 60.0, 95.0) * envelope(t, 0.9, 0.5) * 0.4
    cross = at(bell(timeline(0.9), 660.0, (1.0, 2.0, 2.76), 0.5, rng), 1.65, len(t)) * 0.5
    out += pull + cross + at(thud(timeline(0.5), 0.6), 1.62, len(t))
    return finish(out, 0.9)


WARRIOR_PROFILES: dict[str, WeaponProfile] = {
    "abyssal_glaive": WeaponProfile((450.0, 3600.0), 0.5, 760.0, 0.25, 0.6, glaive_special),
    "dragon_slayer": WeaponProfile((160.0, 1800.0), 0.75, 330.0, 1.0, 0.2, slayer_special),
    "cataclysm_maul": WeaponProfile((140.0, 1500.0), 0.65, 260.0, 0.95, 0.3, maul_special),
    "titanbreaker_axe": WeaponProfile((220.0, 2400.0), 0.6, 420.0, 0.85, 0.15, axe_special),
    "twin_abyss_blades": WeaponProfile((900.0, 6000.0), 0.28, 1180.0, 0.15, 0.6, blades_special),
    "bubblebreaker_gauntlets": WeaponProfile((300.0, 2600.0), 0.25, 520.0, 0.6, 0.7, gauntlets_special),
    "royal_chakrams": WeaponProfile((700.0, 5200.0), 0.3, 980.0, 0.2, 0.8, chakram_special),
    "serpent_chainblade": WeaponProfile((500.0, 4200.0), 0.4, 640.0, 0.35, 0.5, chain_special),
    "eclipse_scythe": WeaponProfile((300.0, 3200.0), 0.45, 520.0, 0.4, 0.5, scythe_special),
    "quadruple_reaper": WeaponProfile((340.0, 3400.0), 0.45, 470.0, 0.5, 0.4, reaper_special),
    "worldsplitter_greatblade": WeaponProfile((180.0, 2600.0), 0.7, 300.0, 0.95, 0.4, splitter_special),
}

# ---------------------------------------------------------------------------------------------------------------
# Shared combat effects (any mod weapon)
# ---------------------------------------------------------------------------------------------------------------

def fx_crit(rng: np.random.Generator) -> Signal:
    """A critical hit: a bright glassy chime struck over a soft pop, with a short sparkling tail."""
    t = timeline(0.6)
    chime = bell(t, 1760.0, (1.0, 2.0, 2.99, 4.2), 0.18, rng) * 0.6
    snap = highpass(noise(t, rng), 4000.0) * envelope(t, 0.001, 0.015) * 0.5
    return finish(chime + snap + pop(t, 900.0, rng, 0.3) * 0.5 + at(sparkle(rng, 0.4, 0.8), 0.05, len(t)), 0.8)


def fx_kill(rng: np.random.Generator) -> Signal:
    """A kill: a soft breath of air and a rising shimmer as the bubbles of the fallen lift away."""
    t = timeline(1.1)
    rise = sweep(t, 520.0, 1560.0, 0.7) * envelope(t, 0.08, 0.5) * 0.35
    air = highpass(lowpass(noise(t, rng), 3000.0), 600.0) * envelope(t, 0.05, 0.3) * 0.3
    pops = sum(at(pop(timeline(0.2), rng.uniform(700.0, 1300.0), rng), 0.25 + 0.12 * i, len(t)) * 0.35
               for i in range(4))
    return finish(rise + air + pops + at(sparkle(rng, 0.7, 0.6), 0.3, len(t)), 0.7)


def fx_equip(rng: np.random.Generator) -> Signal:
    """Drawing a weapon: a soft sparkle over a faint whoosh."""
    t = timeline(0.6)
    air = highpass(lowpass(noise(t, rng), 5000.0), 1200.0) * envelope(t, 0.04, 0.12) * 0.25
    return finish(air + sparkle(rng, 0.6, 1.0), 0.55)


def fx_set_complete(rng: np.random.Generator) -> Signal:
    """A whole armour set put on: a rising major chord of soft bells with a shimmer on top."""
    t = timeline(1.2)
    chord = sum(at(bell(timeline(1.0), hz, (1.0, 2.0, 3.0), 0.5, rng) * 0.35, 0.09 * i, len(t))
                for i, hz in enumerate((523.25, 659.25, 783.99)))
    return finish(chord + at(sparkle(rng, 0.8, 0.8), 0.25, len(t)), 0.7)


def fx_pickup(rng: np.random.Generator) -> Signal:
    """A rare item picked up: two bright chime notes, a fifth apart."""
    t = timeline(0.7)
    first = bell(timeline(0.5), 1318.5, (1.0, 2.0, 3.0), 0.2, rng) * 0.5
    second = bell(timeline(0.5), 1975.5, (1.0, 2.0, 3.0), 0.25, rng) * 0.5
    return finish(at(first, 0.0, len(t)) + at(second, 0.09, len(t)), 0.65)


def fx_pickup_legendary(rng: np.random.Generator) -> Signal:
    """A legendary item picked up: a quick rising arpeggio of bells, a warm swell under it and a long sparkle."""
    t = timeline(1.8)
    notes = sum(at(bell(timeline(1.2), hz, (1.0, 2.0, 2.99, 4.2), 0.45, rng) * 0.4, 0.07 * i, len(t))
                for i, hz in enumerate((783.99, 987.77, 1174.66, 1567.98)))
    swell = sweep(t, 196.0, 392.0, 0.6) * envelope(t, 0.15, 0.6) * 0.25
    return finish(notes + swell + at(sparkle(rng, 1.2, 1.2), 0.3, len(t)), 0.8)


# ---------------------------------------------------------------------------------------------------------------
# Sound audit: the mod's own voices where it borrowed the game's
# ---------------------------------------------------------------------------------------------------------------

def gun_shot(rng: np.random.Generator) -> Signal:
    """Bubble Gun shot: a soft round air puff, a wet bubble leaving the barrel and a tiny glassy tail."""
    t = timeline(0.4)
    puff = lowpass(noise(t, rng), 1800.0) * envelope(t, 0.004, 0.05) * 0.8
    body = sweep(t, 420.0, 240.0, 0.4) * envelope(t, 0.003, 0.06) * 0.6
    tail = at(bell(timeline(0.2), rng.uniform(2200.0, 2600.0), (1.0, 2.0), 0.05, rng) * 0.2, 0.03, len(t))
    return finish(puff + body + pop(t, 700.0, rng, 0.25) * 0.4 + tail, 0.75)


def gun_mode_switch(rng: np.random.Generator) -> Signal:
    """Bubble Gun fire mode switch: a small latch click and a squeak of soap in the chamber."""
    t = timeline(0.25)
    latch = bell(t, 1800.0, (1.0, 2.6), 0.012, rng) * 0.7
    squeak = at(sweep(timeline(0.08), 1400.0, 2100.0) * envelope(timeline(0.08), 0.01, 0.03) * 0.25, 0.05, len(t))
    return finish(latch + squeak + at(pop(timeline(0.1), 1200.0, rng), 0.09, len(t)) * 0.3, 0.6)


def grenade_throw(rng: np.random.Generator) -> Signal:
    """Soap grenade thrown: a short whoosh and the slosh of soap inside."""
    t = timeline(0.45)
    slosh = gurgle(t, rng, 18.0, 250.0, 500.0) * envelope(t, 0.02, 0.15) * 0.5
    return finish(at(whoosh(rng, (500.0, 2500.0), 0.35), 0.0, len(t)) + slosh, 0.6)


def grenade_bounce(rng: np.random.Generator) -> Signal:
    """Soap grenade bouncing: a rubbery boing with a wet slap."""
    t = timeline(0.3)
    boing = sweep(t, 320.0, 180.0, 0.6) * envelope(t, 0.002, 0.06) * 0.7
    slap = lowpass(noise(t, rng), 2500.0) * envelope(t, 0.001, 0.02) * 0.5
    return finish(boing + slap, 0.6)


def grenade_burst(rng: np.random.Generator) -> Signal:
    """Soap grenade bursting: a deep foamy boom, a rush of foam and a shower of popping bubbles."""
    t = timeline(1.4)
    boom = sweep(t, 110.0, 38.0, 0.5) * envelope(t, 0.004, 0.25) * 0.9
    rush = lowpass(noise(t, rng), 2200.0) * envelope(t, 0.01, 0.35) * 0.6
    pops = at(gurgle(timeline(1.1), rng, 26.0, 500.0, 1600.0), 0.15, len(t)) * envelope(t, 0.2, 0.6) * 0.6
    return finish(boom + rush + pops, 0.9)


def soap_splash(rng: np.random.Generator) -> Signal:
    """Soap splashing over the ground: a wet slap, a fizz of foam and a few pops."""
    t = timeline(0.7)
    slap = lowpass(noise(t, rng), 3000.0) * envelope(t, 0.002, 0.05) * 0.7
    fizz = highpass(noise(t, rng), 4000.0) * envelope(t, 0.03, 0.25) * 0.25
    return finish(slap + fizz + gurgle(t, rng, 12.0, 700.0, 1500.0) * 0.4, 0.75)


def summon_jellyfish(rng: np.random.Generator) -> Signal:
    """Jellyfish Staff: bubbles rising in a column and a soft glassy bloom."""
    t = timeline(1.1)
    rising = gurgle(t, rng, 20.0, 500.0, 1200.0) * np.linspace(0.4, 1.0, len(t)) * 0.5
    bloom = at(bell(timeline(0.8), 1046.5, (1.0, 2.0, 3.0), 0.3, rng) * 0.5, 0.35, len(t))
    return finish(rising + bloom, 0.75)


def summon_slug(rng: np.random.Generator) -> Signal:
    """Slug Bell: a small damp hand bell and a slurp."""
    t = timeline(1.0)
    ring = bell(t, 880.0, (1.0, 2.4, 3.9), 0.35, rng) * lowpass(np.ones(len(t)), 50.0) * 0.6
    slurp = at(sweep(timeline(0.25), 300.0, 160.0) * envelope(timeline(0.25), 0.03, 0.08) * 0.4, 0.3, len(t))
    return finish(ring + slurp, 0.7)


def summon_variant(rng: np.random.Generator) -> Signal:
    """Switching a summon variant: two soft wooden ticks with a bubble between."""
    t = timeline(0.3)
    ticks = bell(t, 1300.0, (1.0, 2.2), 0.01, rng) + at(bell(timeline(0.1), 1600.0, (1.0, 2.2), 0.01, rng),
                                                         0.1, len(t))
    return finish(ticks * 0.6 + at(pop(timeline(0.1), 1000.0, rng), 0.05, len(t)) * 0.3, 0.55)


def slug_leap(rng: np.random.Generator) -> Signal:
    """Soap slug leaping: a sticky unpeeling and a springy boing."""
    t = timeline(0.4)
    peel = highpass(noise(t, rng), 1500.0) * envelope(t, 0.01, 0.04) * 0.4
    boing = at(sweep(timeline(0.25), 220.0, 480.0, 0.7) * envelope(timeline(0.25), 0.005, 0.08), 0.03, len(t))
    return finish(peel + boing * 0.7, 0.65)


def jellyfish_sting(rng: np.random.Generator) -> Signal:
    """Bubble jellyfish sting: a tiny electric zap and a wet bloop."""
    t = timeline(0.35)
    zap = np.sign(np.sin(2 * np.pi * 90.0 * t)) * highpass(noise(t, rng), 2000.0) * envelope(t, 0.002, 0.04) * 0.4
    return finish(zap + at(pop(timeline(0.2), 500.0, rng), 0.03, len(t)) * 0.6, 0.65)


def kamikaze_fuse(rng: np.random.Generator) -> Signal:
    """Kamikaze jellyfish fuse: a sizzling fizz rising in pitch, crackling as it burns."""
    t = timeline(1.2)
    fizz = highpass(noise(t, rng), 3000.0) * np.linspace(0.3, 1.0, len(t)) * 0.4
    whine = sweep(t, 600.0, 1400.0) * 0.12
    crackle = clicks(t, rng, 14, 2500.0) * 0.5
    return finish((fizz + whine + crackle) * envelope(t, 0.05, 2.0), 0.7)


def kamikaze_reform(rng: np.random.Generator) -> Signal:
    """Kamikaze jellyfish re-forming: a bubble inflating with a stretchy rising tone and a little plink."""
    t = timeline(0.8)
    inflate = sweep(t, 180.0, 520.0, 0.8) * envelope(t, 0.15, 0.4) * 0.5
    air = lowpass(noise(t, rng), 1200.0) * envelope(t, 0.1, 0.3) * 0.3
    plink = at(bell(timeline(0.3), 1567.98, (1.0, 2.0), 0.1, rng) * 0.4, 0.55, len(t))
    return finish(inflate + air + plink, 0.65)


def armor_equip_foam(rng: np.random.Generator) -> Signal:
    """Summoner armour put on: soft cloth and foam rustling with a faint chime."""
    t = timeline(0.7)
    rustle = lowpass(highpass(noise(t, rng), 600.0), 4000.0) * envelope(t, 0.03, 0.15) * 0.6
    chime = at(bell(timeline(0.5), 1318.5, (1.0, 2.0), 0.15, rng) * 0.3, 0.12, len(t))
    return finish(rustle + chime + gurgle(t, rng, 8.0, 900.0, 1500.0) * 0.2, 0.6)


def armor_equip_plate(rng: np.random.Generator) -> Signal:
    """Warrior armour put on: plates clanking together, a strap pulled tight and a foamy hiss."""
    t = timeline(0.8)
    clank = bell(t, 420.0, (1.0, 2.7, 4.1, 5.9), 0.12, rng) * 0.6
    second = at(bell(timeline(0.4), 520.0, (1.0, 2.7, 4.1), 0.08, rng) * 0.4, 0.12, len(t))
    strap = at(highpass(noise(timeline(0.12), rng), 1500.0) * envelope(timeline(0.12), 0.02, 0.04) * 0.3, 0.25,
               len(t))
    hiss = highpass(noise(t, rng), 5000.0) * envelope(t, 0.1, 0.2) * 0.12
    return finish(clank + second + strap + hiss, 0.7)


def ui_bag_open(rng: np.random.Generator) -> Signal:
    """Accessory bag opened: a soft drawstring pull and a bright bubble pop."""
    t = timeline(0.45)
    pull = highpass(lowpass(noise(t, rng), 3500.0), 800.0) * envelope(t, 0.04, 0.08) * 0.5
    return finish(pull + at(pop(timeline(0.15), 1100.0, rng), 0.12, len(t)) * 0.6
                  + at(sparkle(rng, 0.25, 0.6), 0.15, len(t)), 0.55)


def ui_bag_close(rng: np.random.Generator) -> Signal:
    """Accessory bag closed: a short drawstring and a soft low pop."""
    t = timeline(0.35)
    pull = highpass(lowpass(noise(t, rng), 2500.0), 600.0) * envelope(t, 0.02, 0.05) * 0.45
    return finish(pull + at(pop(timeline(0.15), 600.0, rng), 0.08, len(t)) * 0.6, 0.5)


def ui_click(rng: np.random.Generator) -> Signal:
    """A button of the mod's windows: a tiny glassy tick and a pop."""
    t = timeline(0.15)
    tick = bell(t, 2400.0, (1.0, 2.0), 0.015, rng) * 0.6
    return finish(tick + pop(t, 1300.0, rng, 0.2) * 0.3, 0.5)


def ui_ready(rng: np.random.Generator) -> Signal:
    """An ability ready again: a quiet bright two-note chime."""
    t = timeline(0.5)
    first = bell(timeline(0.4), 1567.98, (1.0, 2.0), 0.12, rng) * 0.4
    second = bell(timeline(0.4), 2093.0, (1.0, 2.0), 0.15, rng) * 0.4
    return finish(at(first, 0.0, len(t)) + at(second, 0.07, len(t)), 0.45)


def fx_heal(rng: np.random.Generator) -> Signal:
    """Healing: a warm rising shimmer, like light filling a bubble."""
    t = timeline(0.9)
    warm = sweep(t, 392.0, 587.33, 0.6) * envelope(t, 0.1, 0.4) * 0.35
    return finish(warm + at(sparkle(rng, 0.6, 0.9), 0.1, len(t)), 0.6)


def fx_effect_on(rng: np.random.Generator) -> Signal:
    """A soap effect taking hold: a wet splat and fizz settling on."""
    t = timeline(0.5)
    splat = lowpass(noise(t, rng), 2000.0) * envelope(t, 0.002, 0.04) * 0.6
    fizz = highpass(noise(t, rng), 5000.0) * envelope(t, 0.02, 0.2) * 0.25
    return finish(splat + fizz + gurgle(t, rng, 10.0, 800.0, 1500.0) * 0.25, 0.55)


def fx_effect_off(rng: np.random.Generator) -> Signal:
    """A soap effect wearing off: droplets shaken off with a few high pops."""
    t = timeline(0.5)
    shake = highpass(noise(t, rng), 2500.0) * envelope(t, 0.02, 0.08) * 0.35
    return finish(shake + gurgle(t, rng, 14.0, 1200.0, 2200.0) * 0.35, 0.5)


def puddle_step(rng: np.random.Generator) -> Signal:
    """Stepping in soap: a squelch."""
    t = timeline(0.25)
    squelch = sweep(t, 260.0, 140.0) * envelope(t, 0.005, 0.04) * 0.5
    wet = lowpass(noise(t, rng), 2500.0) * envelope(t, 0.004, 0.03) * 0.6
    return finish(squelch + wet, 0.5)


def puddle_break(rng: np.random.Generator) -> Signal:
    """A soap puddle wiped away: a splash and a handful of pops."""
    t = timeline(0.5)
    splash = lowpass(noise(t, rng), 3000.0) * envelope(t, 0.003, 0.06) * 0.6
    return finish(splash + gurgle(t, rng, 16.0, 800.0, 1800.0) * 0.4, 0.6)


def ambient_bubble(rng: np.random.Generator) -> Signal:
    """A lone bubble drifting up from water: a faint far-off blip."""
    t = timeline(0.3)
    return finish(lowpass(pop(t, rng.uniform(500.0, 800.0), rng, 0.1), 2500.0), 0.35)


WARRIOR_SUBTITLES = {
    "equip": "drawn", "swing": "swings", "hit": "hits", "miss": "misses", "crit": "strikes critically",
    "charge": "charges", "charged": "unleashes", "special": "special", "block": "blocks", "parry": "parries",
}


SOUNDS: dict[str, tuple[Callable[[np.random.Generator], Signal], str]] = {
    "bubble_wand.summon": (wand_summon, "Bubbleling summoned"),
    "bubbleling.shoot": (bubbleling_shoot, "Bubbleling shoots"),
    "bubbleling.hurt": (bubbleling_hurt, "Bubbleling hurts"),
    "bubbleling.death": (bubbleling_death, "Bubbleling pops"),
    "foam_bell.summon": (bell_summon, "Foam Bell rings"),
    "foam_ram.butt": (ram_butt, "Foam Ram butts"),
    "foam_ram.hurt": (ram_hurt, "Foam Ram hurts"),
    "foam_ram.death": (ram_death, "Foam Ram dissolves"),
    "jellyfish_lantern.summon": (lantern_summon, "Jellyfish Lantern glows"),
    "glow_jellyfish.zap": (jelly_zap, "Glow Jellyfish zaps"),
    "glow_jellyfish.hurt": (jelly_hurt, "Glow Jellyfish hurts"),
    "glow_jellyfish.death": (jelly_death, "Glow Jellyfish fades"),
    "bubble_hive.summon": (hive_summon, "Soap Bees swarm out"),
    "soap_bee.sting": (bee_sting, "Soap Bee stings"),
    "soap_bee.hurt": (bee_hurt, "Soap Bee hurts"),
    "soap_bee.death": (bee_death, "Soap Bee pops"),
    "crystal_orb.summon": (orb_summon, "Crystal Guardian rises"),
    "crystal_guardian.blast": (guardian_blast, "Crystal Guardian fires"),
    "crystal_guardian.hurt": (guardian_hurt, "Crystal Guardian cracks"),
    "crystal_guardian.death": (guardian_death, "Crystal Guardian shatters"),
    "minion.recall": (minion_recall, "Minions recalled"),
    "minion_projectile.spark": (spark_hit, "Spark bursts"),
    "minion_projectile.crystal": (crystal_hit, "Energy bubble bursts"),
    "foam_cauldron.summon": (cauldron_summon, "Foam Cauldron boils"),
    "foam_slime_bomber.lob": (slime_lob, "Foam Slime Bomber lobs foam"),
    "foam_slime_bomber.hurt": (slime_hurt, "Foam Slime Bomber squelches"),
    "foam_slime_bomber.death": (slime_death, "Foam Slime Bomber melts"),
    "rainbow_marionette.summon": (marionette_summon, "Music box plays"),
    "soap_dancer.strike": (dancer_strike, "Soap Dancer strikes"),
    "soap_dancer.dodge": (dancer_dodge, "Soap Dancer dodges"),
    "soap_dancer.hurt": (dancer_hurt, "Soap Dancer hurts"),
    "soap_dancer.death": (dancer_death, "Soap Dancer fades"),
    "storm_bubble_staff.summon": (storm_summon, "Storm gathers"),
    "storm_jellyfish.charge": (jelly_charge, "Storm Jellyfish charges"),
    "storm_jellyfish.wave": (storm_thunder, "Storm Jellyfish strikes"),
    "storm_jellyfish.hurt": (storm_hurt, "Storm Jellyfish gusts"),
    "storm_jellyfish.death": (storm_death, "Storm Jellyfish fades"),
    "abyssal_bubble_egg.summon": (egg_summon, "Abyssal egg hatches"),
    "bubble_kraken.grab": (kraken_grab, "Bubble Kraken grabs"),
    "bubble_kraken.throw": (kraken_throw, "Bubble Kraken flings"),
    "bubble_kraken.hurt": (angler_hurt, "Bubble Kraken grunts"),
    "bubble_kraken.death": (angler_death, "Bubble Kraken sinks"),
    "celestial_soap_core.summon": (core_summon, "Celestial chord swells"),
    "astral_guardian.shot": (spirit_beam, "Astral Guardian fires"),
    "astral_guardian.shield": (guardian_shield, "Shield bubble forms"),
    "astral_guardian.hurt": (spirit_hurt, "Astral Guardian hurts"),
    "astral_guardian.death": (spirit_death, "Astral Guardian fades"),
    "minion_projectile.foam": (foam_splat, "Foam glob splashes"),
    "minion_projectile.rainbow": (star_hit, "Rainbow bolt bursts"),
    "bubble_crab.ambient": (crab_ambient, "Bubble Crab clicks"),
    "bubble_crab.pinch": (crab_pinch, "Bubble Crab pinches"),
    "bubble_crab.hurt": (crab_hurt, "Bubble Crab hurts"),
    "bubble_crab.death": (crab_death, "Bubble Crab dies"),
    "foam_golem.ambient": (golem_ambient, "Foam Golem groans"),
    "foam_golem.slam": (golem_slam, "Foam Golem slams"),
    "foam_golem.hurt": (golem_hurt, "Foam Golem hurts"),
    "foam_golem.death": (golem_death, "Foam Golem collapses"),
    "amber_hopper.ambient": (hopper_ambient, "Amber Hopper croaks"),
    "amber_hopper.hop": (hopper_hop, "Amber Hopper bites"),
    "amber_hopper.hurt": (hopper_hurt, "Amber Hopper hurts"),
    "amber_hopper.death": (hopper_death, "Amber Hopper bursts"),
    "soap_moth.ambient": (moth_ambient, "Soap Moth flutters"),
    "soap_moth.hurt": (moth_hurt, "Soap Moth hurts"),
    "soap_moth.death": (moth_death, "Soap Moth dies"),
    "pearl_turtle.ambient": (turtle_ambient, "Pearl Turtle hums"),
    "pearl_turtle.hide": (turtle_hide, "Pearl Turtle hides"),
    "pearl_turtle.hurt": (turtle_hurt, "Pearl Turtle hurts"),
    "pearl_turtle.death": (turtle_death, "Pearl Turtle dies"),
    "bubble_mimic.reveal": (mimic_reveal, "Bubble Mimic awakens"),
    "bubble_mimic.chomp": (mimic_chomp, "Bubble Mimic chomps"),
    "bubble_mimic.ambient": (mimic_ambient, "Bubble Mimic growls"),
    "bubble_mimic.hurt": (mimic_hurt, "Bubble Mimic hurts"),
    "bubble_mimic.death": (mimic_death, "Bubble Mimic bursts"),
    "sacrificial_bubble.save": (sacrifice_save, "Sacrificial Bubble saves you"),
    "sacrificial_bubble.pop": (shield_pop, "Shield bubble pops"),
    "fx.crit": (fx_crit, "Critical hit"),
    "fx.kill": (fx_kill, "Foe vanquished"),
    "fx.equip": (fx_equip, "Weapon drawn"),
    "fx.set_complete": (fx_set_complete, "Armour set complete"),
    "fx.pickup": (fx_pickup, "Rare item picked up"),
    "fx.pickup_legendary": (fx_pickup_legendary, "Legendary item picked up"),
    "bubble_gun.shot": (gun_shot, "Bubble Gun fires"),
    "bubble_gun.mode_switch": (gun_mode_switch, "Fire mode switched"),
    "soap_grenade.throw": (grenade_throw, "Soap grenade thrown"),
    "soap_grenade.bounce": (grenade_bounce, "Soap grenade bounces"),
    "soap_grenade.burst": (grenade_burst, "Soap grenade bursts"),
    "soap.splash": (soap_splash, "Soap splashes"),
    "jellyfish_staff.summon": (summon_jellyfish, "Bubble jellyfish summoned"),
    "slug_bell.summon": (summon_slug, "Soap slug summoned"),
    "summon.variant": (summon_variant, "Summon switched"),
    "soap_slug.leap": (slug_leap, "Soap slug leaps"),
    "bubble_jellyfish.sting": (jellyfish_sting, "Jellyfish stings"),
    "kamikaze_jellyfish.fuse": (kamikaze_fuse, "Kamikaze fizzes"),
    "kamikaze_jellyfish.reform": (kamikaze_reform, "Kamikaze re-forms"),
    "armor.equip_foam": (armor_equip_foam, "Summoner armour equipped"),
    "armor.equip_plate": (armor_equip_plate, "Warrior armour equipped"),
    "ui.bag_open": (ui_bag_open, "Accessory bag opened"),
    "ui.bag_close": (ui_bag_close, "Accessory bag closed"),
    "ui.click": (ui_click, "Click"),
    "ui.ready": (ui_ready, "Ability ready"),
    "fx.heal": (fx_heal, "Healed"),
    "fx.effect_on": (fx_effect_on, "Soaked"),
    "fx.effect_off": (fx_effect_off, "Soap wears off"),
    "soap_puddle.step": (puddle_step, "Footsteps in soap"),
    "soap_puddle.break": (puddle_break, "Soap puddle wiped"),
    "ambient.bubble": (ambient_bubble, "Bubble drifts"),
}

# ---------------------------------------------------------------------------------------------------------------
# Summoner whips: the same ten sounds as a warrior weapon (they share WeaponSounds), voiced as a whip: a crack at
# the end of every swing, the lash uncoiling when drawn, a stinging snap on a hit
# ---------------------------------------------------------------------------------------------------------------

@dataclass(frozen=True)
class WhipProfile:
    """The character of a whip's sounds.

    Attributes:
        crack_hz: brightness of the crack (the high edge of its snap).
        body: what the lash is: "soap", "scale", "chain", "flesh" or "light".
        shimmer: 0..1, how much bubble sparkle colours it.
        special: the ability's own sound.
    """

    crack_hz: float
    body: str
    shimmer: float
    special: Callable[[np.random.Generator], Signal]


def crack(rng: np.random.Generator, brightness: float, strength: float = 1.0) -> Signal:
    """The snap of a whip's tip breaking the air: a very short bright burst with a ringing body."""
    t = timeline(0.18)
    snap = highpass(noise(t, rng), brightness) * envelope(t, 0.0008, 0.012) * 1.6
    body = sweep(t, 1800.0, 600.0) * envelope(t, 0.0008, 0.03) * 0.5
    return (snap + body) * strength


def lash_body(rng: np.random.Generator, body: str, seconds: float) -> Signal:
    """The lash's own sound as it moves: soap squeaks and fizzes, scales rasp, chains rattle, flesh slaps,
    light hums."""
    t = timeline(seconds)
    if body == "soap":
        return sum(at(pop(timeline(0.08), rng.uniform(700.0, 1500.0), rng, 0.3), rng.uniform(0.0, seconds * 0.8),
                      len(t)) for _ in range(4)) * 0.25
    if body == "scale":
        return highpass(lowpass(noise(t, rng), 3200.0), 900.0) * np.abs(np.sin(2 * np.pi * 34.0 * t)) * 0.35
    if body == "chain":
        out = np.zeros(len(t))
        for _ in range(7):
            out += at(bell(timeline(0.05), rng.uniform(2800.0, 4800.0), (1.0, 2.3), 0.01, rng),
                      rng.uniform(0.0, seconds * 0.8), len(t)) * 0.25
        return out
    if body == "flesh":
        return lowpass(noise(t, rng), 500.0) * envelope(t, seconds * 0.3, seconds * 0.3) * 0.8
    return sweep(t, 330.0, 660.0) * envelope(t, seconds * 0.2, seconds * 0.5) * 0.25


def whip_kit(profile: WhipProfile) -> dict[str, Callable[[np.random.Generator], Signal]]:
    """The ten sounds of a whip (the slots of ``WeaponSounds.java``)."""

    def equip(rng: np.random.Generator) -> Signal:
        t = timeline(0.9)
        uncoil = whoosh(rng, (500.0, 3000.0), 0.7, 0.3)
        out = np.concatenate([uncoil, np.zeros(len(t) - len(uncoil))]) + lash_body(rng, profile.body, 0.9)
        out += at(crack(rng, profile.crack_hz, 0.6), 0.62, len(t))
        return finish(out + sparkle(rng, 0.9, profile.shimmer), 0.7)

    def swing(rng: np.random.Generator) -> Signal:
        t = timeline(0.45)
        swish = whoosh(rng, (600.0, 4500.0), 0.32, 0.2)
        out = np.concatenate([swish, np.zeros(len(t) - len(swish))]) + at(crack(rng, profile.crack_hz), 0.28,
                                                                           len(t))
        return finish(out + lash_body(rng, profile.body, 0.45) * 0.5, 0.75)

    def hit(rng: np.random.Generator) -> Signal:
        t = timeline(0.3)
        sting = highpass(noise(t, rng), 1800.0) * envelope(t, 0.001, 0.02)
        return finish(sting + thud(t, 0.2) * 0.6 + pop(t, 900.0, rng, 0.3) * 0.3, 0.8)

    def miss(rng: np.random.Generator) -> Signal:
        return finish(whoosh(rng, (700.0, 4000.0), 0.3, 0.12), 0.35)

    def crit(rng: np.random.Generator) -> Signal:
        t = timeline(0.7)
        out = crack(rng, profile.crack_hz * 0.8, 1.3)
        out = np.concatenate([out, np.zeros(len(t) - len(out))])
        return finish(out + bell(t, 1400.0, (1.0, 2.0, 3.0), 0.25, rng) * 0.4 + sparkle(rng, 0.7, 0.5), 0.9)

    def charge(rng: np.random.Generator) -> Signal:
        t = timeline(1.4)
        whirl = highpass(lowpass(noise(t, rng), 2500.0), 400.0) * (0.5 + 0.5 * np.sin(2 * np.pi * 6.0 * t * t))
        return finish(whirl * np.clip(t / 1.2, 0.0, 1.0) * 0.6 + sparkle(rng, 1.4, profile.shimmer), 0.6)

    def charged(rng: np.random.Generator) -> Signal:
        t = timeline(0.8)
        swish = whoosh(rng, (400.0, 5000.0), 0.5, 0.25)
        out = np.concatenate([swish, np.zeros(len(t) - len(swish))])
        out += at(crack(rng, profile.crack_hz * 0.7, 1.6), 0.45, len(t)) + at(thud(timeline(0.3), 0.4), 0.45, len(t))
        return finish(out + lash_body(rng, profile.body, 0.8), 0.9)

    def quiet(rng: np.random.Generator) -> Signal:
        t = timeline(0.2)
        return finish(lowpass(noise(t, rng), 1500.0) * envelope(t, 0.002, 0.05), 0.3)

    return {"equip": equip, "swing": swing, "hit": hit, "miss": miss, "crit": crit, "charge": charge,
            "charged": charged, "special": profile.special, "block": quiet, "parry": quiet}


def tamer_special(rng: np.random.Generator) -> Signal:
    """Bubble Mark: the lash snaps out, a big bubble swells round the creature and seals with a bright chord."""
    t = timeline(1.4)
    snap = at(crack(rng, 3500.0, 1.2), 0.25, len(t))
    swell = sweep(t, 300.0, 900.0) * envelope(t, 0.5, 0.4) * 0.3
    chord = sum(at(bell(timeline(0.9), hz, (1.0, 2.0), 0.5, rng), 0.55, len(t)) for hz in (880.0, 1108.0, 1320.0))
    return finish(snap + swell + chord * 0.35 + at(pop(timeline(0.2), 500.0, rng, 0.5), 0.5, len(t))
                  + sparkle(rng, 1.4, 0.8), 0.85)


def hiss(rng: np.random.Generator, seconds: float, strength: float = 1.0) -> Signal:
    """A snake's hiss: bright noise swelling and fading."""
    t = timeline(seconds)
    return highpass(noise(t, rng), 4000.0) * envelope(t, seconds * 0.25, seconds * 0.35) * strength


def serpent_special(rng: np.random.Generator) -> Signal:
    """Serpent Coil: a long hiss, the lash snapping round the creature (0.6 s), then two squeezes, each a scaly
    rasp and a dull crush (0.9 s and 1.2 s)."""
    t = timeline(1.7)
    out = at(hiss(rng, 0.8, 0.5), 0.0, len(t)) + at(crack(rng, 3000.0, 1.2), 0.58, len(t))
    for moment, strength in ((0.9, 0.7), (1.2, 1.0)):
        out += at(lash_body(rng, "scale", 0.25) * 1.5 * strength, moment - 0.05, len(t))
        out += at(thud(timeline(0.3), 0.35) * strength, moment, len(t))
    out += at(hiss(rng, 0.5, 0.35), 1.15, len(t))
    return finish(out, 0.85)


def jelly_special(rng: np.random.Generator) -> Signal:
    """Electric Bloom: a rising charge, the crack down (0.6 s), then three discharges crackling out (0.6, 0.75,
    0.9 s) under a wobbling jelly hum."""
    t = timeline(1.4)
    charge = sweep(t, 200.0, 900.0, 0.7) * envelope(t, 0.5, 0.15) * 0.2
    out = charge + at(crack(rng, 4000.0, 1.0), 0.58, len(t))
    for index, moment in enumerate((0.6, 0.75, 0.9)):
        out += at(jelly_zap(rng) * (0.8 + 0.2 * index), moment, len(t))
    hum = sweep(t, 120.0, 90.0) * (0.6 + 0.4 * np.sin(2 * np.pi * 7.0 * t)) * envelope(t, 0.6, 0.4) * 0.25
    return finish(out + hum + sparkle(rng, 1.4, 0.4), 0.85)


def rainbow_special(rng: np.random.Generator) -> Signal:
    """Rainbow Storm: the lash whirling, then five arcs crashing down every 0.15 s from 0.6 s, each a bright
    chime a step higher over a soft thump, ending in a shimmering chord."""
    t = timeline(1.9)
    out = whoosh(rng, (500.0, 3000.0), 0.5, 0.2)
    out = np.concatenate([out, np.zeros(len(t) - len(out))])
    steps = (660.0, 740.0, 830.0, 990.0, 1110.0)
    for index, hz in enumerate(steps):
        moment = 0.6 + 0.15 * index
        out += at(bell(timeline(0.6), hz, (1.0, 2.0, 3.0), 0.25, rng) * 0.5, moment, len(t))
        out += at(thud(timeline(0.25), 0.25), moment, len(t))
        out += at(crack(rng, 3200.0, 0.5), moment - 0.02, len(t))
    chord = sum(at(bell(timeline(0.9), hz, (1.0, 2.0), 0.5, rng), 1.22, len(t)) for hz in (880.0, 1108.0, 1320.0))
    return finish(out + chord * 0.3 + sparkle(rng, 1.9, 0.9), 0.85)


def abyss_special(rng: np.random.Generator) -> Signal:
    """Abyssal Execution: a heavy slam (0.7 s), then four chains tearing out of the ground (0.7, 0.9, 1.1, 1.3 s),
    each a rattle over a deep crunch, a low hum of the deep under it all."""
    t = timeline(2.0)
    out = at(thud(timeline(0.5), 0.9), 0.68, len(t)) + at(rumble(rng, 0.8, 140.0) * 0.5, 0.7, len(t))
    for index, moment in enumerate((0.7, 0.9, 1.1, 1.3)):
        strength = 1.3 if index == 3 else 0.8
        out += at(lash_body(rng, "chain", 0.3) * 1.6 * strength, moment, len(t))
        out += at(thud(timeline(0.3), 0.5) * strength, moment, len(t))
    drone = sweep(t, 70.0, 55.0) * envelope(t, 0.4, 0.9) * 0.3
    return finish(out + drone, 0.9)


def dragon_special(rng: np.random.Generator) -> Signal:
    """Dragon's Wrath: the lash cracked at the sky (0.5 s), a distant roar answering and swelling as the dragon
    dives, its fiery strike (1.2 s) and the flames crackling after it (1.4 s)."""
    t = timeline(2.6)
    out = at(crack(rng, 3000.0, 1.3), 0.48, len(t))
    roar_t = timeline(1.0)
    roar = lowpass(noise(roar_t, rng), 600.0) * (1.0 + 0.6 * np.sin(2 * np.pi * 23.0 * roar_t))
    roar += sweep(roar_t, 110.0, 70.0) * 0.6
    roar *= np.clip(roar_t / 0.7, 0.0, 1.0) * np.exp(-np.maximum(roar_t - 0.75, 0.0) / 0.12)
    out += at(roar * 1.4, 0.3, len(t))
    out += at(thud(timeline(0.6), 1.0), 1.2, len(t)) + at(rumble(rng, 1.0, 160.0), 1.2, len(t))
    crackle_t = timeline(1.1)
    crackle = highpass(noise(crackle_t, rng), 1500.0) * (rng.uniform(0, 1, len(crackle_t)) > 0.92)
    out += at(crackle * envelope(crackle_t, 0.05, 0.5) * 0.6, 1.4, len(t))
    return finish(out, 0.9)


def chord(rng: np.random.Generator, notes: tuple[float, ...], seconds: float, decay: float) -> Signal:
    """Bells of several notes struck together."""
    t = timeline(seconds)
    return sum(bell(t, hz, (1.0, 2.0, 3.0), decay, rng) for hz in notes) / max(1, len(notes))


def celestial_special(rng: np.random.Generator) -> Signal:
    """Celestial Parade: a rising choir of chimes as the spirits are sent (0.4 s), a shimmer while they gather,
    then three bright strikes as they dive (1.1, 1.25 and 1.4 s)."""
    t = timeline(2.2)
    out = at(crack(rng, 4200.0, 0.8), 0.38, len(t))
    out += at(chord(rng, (660.0, 830.0, 990.0, 1320.0), 1.2, 0.6) * 0.6, 0.4, len(t))
    out += sweep(t, 400.0, 1400.0, 0.6) * envelope(t, 1.0, 0.2) * 0.12
    for index, moment in enumerate((1.1, 1.25, 1.4)):
        out += at(chord(rng, (1320.0 + 220.0 * index, 1980.0), 0.6, 0.3) * 0.7, moment, len(t))
        out += at(crack(rng, 5000.0, 0.6), moment - 0.01, len(t))
    return finish(out + sparkle(rng, 2.2, 1.0), 0.85)


def hydra_special(rng: np.random.Generator) -> Signal:
    """Triple Devour: three snapping bites and gulping bursts one after another (0.5, 0.7, 0.9 s), all three
    together (1.1 s), then the heads' bites exploding (1.3 s)."""
    t = timeline(2.0)
    out = np.zeros(len(t))
    for index, moment in enumerate((0.5, 0.7, 0.9, 1.1)):
        out += at(crack(rng, 2600.0, 0.7), moment - 0.02, len(t))
        out += at(pop(timeline(0.25), 300.0 + 60.0 * index, rng, 0.6), moment, len(t))
        out += at(thud(timeline(0.25), 0.3), moment, len(t))
    out += at(hiss(rng, 0.4, 0.4), 0.0, len(t))
    for offset in (0.0, 0.05, 0.1):
        out += at(thud(timeline(0.6), 0.8) + rumble(rng, 0.6, 220.0) * 0.4, 1.3 + offset, len(t))
        out += at(pop(timeline(0.3), 250.0, rng, 0.8), 1.3 + offset, len(t))
    return finish(out + sparkle(rng, 2.0, 0.5), 0.9)


def eater_special(rng: np.random.Generator) -> Signal:
    """World Devour: a heavy slam (0.7 s), four wet tentacles tearing up out of the ground (0.7, 0.95, 1.2,
    1.45 s) over a groan from deep below, and the great one crashing down (1.7 s)."""
    t = timeline(2.6)
    groan_t = timeline(2.2)
    groan = sweep(groan_t, 60.0, 40.0) * (1.0 + 0.3 * np.sin(2 * np.pi * 5.0 * groan_t))
    out = at(groan * envelope(groan_t, 0.6, 1.0) * 0.5, 0.3, len(t))
    out += at(thud(timeline(0.5), 0.9), 0.68, len(t))
    for moment in (0.7, 0.95, 1.2, 1.45):
        out += at(lash_body(rng, "flesh", 0.4) * 1.4 + rumble(rng, 0.4, 200.0) * 0.6, moment, len(t))
        out += at(pop(timeline(0.2), 180.0, rng, 0.7), moment + 0.05, len(t))
    out += at(thud(timeline(1.0), 1.2) + rumble(rng, 1.0, 140.0), 1.7, len(t))
    return finish(out, 0.9)


def divine_special(rng: np.random.Generator) -> Signal:
    """Divine Judgment: the seal opening with a great chord (0.6 s), a held choir, then five strikes of light
    from the sky (1.0 to 1.6 s), the last one ringing out."""
    t = timeline(2.6)
    out = at(chord(rng, (523.0, 659.0, 784.0, 1046.0), 1.6, 0.9) * 0.7, 0.6, len(t))
    choir_t = timeline(1.2)
    choir = sum(np.sin(2 * np.pi * hz * choir_t) for hz in (523.0, 784.0)) * envelope(choir_t, 0.4, 0.5) * 0.08
    out += at(choir, 0.6, len(t))
    for index, moment in enumerate((1.0, 1.15, 1.3, 1.45, 1.6)):
        strength = 1.4 if index == 4 else 0.8
        out += at(crack(rng, 6000.0, strength), moment, len(t))
        out += at(thud(timeline(0.3), 0.4) * strength, moment, len(t))
        out += at(chord(rng, (1046.0, 1568.0), 0.5, 0.25) * 0.4 * strength, moment, len(t))
    return finish(out + sparkle(rng, 2.6, 0.7), 0.88)


def chrono_special(rng: np.random.Generator) -> Signal:
    """Time Collapse: a whirling rise, the crack into the ground (0.6 s) with a deep bell, then a clock ticking
    slow and backwards, two pulses of the collapse (0.8 and 1.0 s) and the time slowly settling."""
    t = timeline(3.2)
    out = at(whoosh(rng, (300.0, 2500.0), 0.5, 0.3), 0.05, len(t))
    out += at(crack(rng, 3000.0, 1.0), 0.58, len(t))
    out += at(bell(timeline(2.0), 110.0, (1.0, 2.76, 5.4), 1.2, rng) * 0.7, 0.6, len(t))
    for index in range(9):
        moment = 0.7 + index * 0.27
        tick = bell(timeline(0.08), 2400.0 if index % 2 else 1800.0, (1.0, 1.5), 0.02, rng)
        out += at(tick[::-1] * 0.35, moment, len(t))
    for moment in (0.8, 1.0):
        out += at(sweep(timeline(0.4), 600.0, 200.0) * envelope(timeline(0.4), 0.01, 0.15) * 0.4, moment, len(t))
    return finish(out, 0.85)


def sovereign_special(rng: np.random.Generator) -> Signal:
    """SOVEREIGN DOMINION, beat by beat: the seal opening with a royal chord (0.4 s), the rings humming open
    (0.8 s), chains rattling out (1.1 s), the minions roused by a swelling fanfare (1.4 s), every one striking at
    once (1.7 s), the crown coming down with bells (2.0 s), and the rainbow blast (2.5 s) rolling away."""
    t = timeline(3.8)
    out = at(chord(rng, (392.0, 494.0, 587.0, 784.0), 1.2, 0.7) * 0.6, 0.4, len(t))
    out += at(crack(rng, 3500.0, 1.0), 0.38, len(t))
    out += at(sweep(timeline(0.8), 220.0, 660.0) * envelope(timeline(0.8), 0.2, 0.3) * 0.25, 0.8, len(t))
    out += at(lash_body(rng, "chain", 0.4) * 1.6, 1.1, len(t))
    fanfare = sum(at(bell(timeline(0.6), hz, (1.0, 2.0, 3.0), 0.3, rng) * 0.5, 1.4 + 0.07 * index, len(t))
                  for index, hz in enumerate((523.0, 659.0, 784.0, 1046.0)))
    out += fanfare
    out += at(crack(rng, 3000.0, 1.3) + thud(timeline(0.18), 0.6), 1.7, len(t))
    out += at(chord(rng, (1046.0, 1318.0, 1568.0), 0.8, 0.5) * 0.6, 2.0, len(t))
    out += at(thud(timeline(1.3), 1.4) + rumble(rng, 1.3, 160.0) * 1.2, 2.5, len(t))
    out += at(chord(rng, (523.0, 659.0, 784.0, 1046.0, 1318.0), 1.3, 0.8) * 0.5, 2.5, len(t))
    return finish(out + sparkle(rng, 3.8, 1.0), 0.92)


WHIP_PROFILES: dict[str, WhipProfile] = {
    "bubble_tamer": WhipProfile(3500.0, "soap", 0.7, tamer_special),
    "serpent_lash": WhipProfile(3200.0, "scale", 0.15, serpent_special),
    "jellyfish_tendril": WhipProfile(4200.0, "flesh", 0.45, jelly_special),
    "rainbow_catastrophe": WhipProfile(3800.0, "light", 0.9, rainbow_special),
    "abyssal_chainwhip": WhipProfile(2400.0, "chain", 0.05, abyss_special),
    "dragonheart_whip": WhipProfile(2800.0, "scale", 0.2, dragon_special),
    "celestial_ribbon": WhipProfile(4800.0, "light", 0.9, celestial_special),
    "bubble_hydra": WhipProfile(3000.0, "scale", 0.5, hydra_special),
    "world_eater_tendril": WhipProfile(2000.0, "flesh", 0.05, eater_special),
    "divine_soapwhip": WhipProfile(4500.0, "light", 0.8, divine_special),
    "chrono_lash": WhipProfile(3600.0, "chain", 0.3, chrono_special),
    "bubble_sovereign": WhipProfile(3300.0, "soap", 1.0, sovereign_special),
}

# ---------------------------------------------------------------------------------------------------------------
# The summoner's artefacts: held, not lashed, so they ring, pluck and chime where a whip would crack
# ---------------------------------------------------------------------------------------------------------------

@dataclass(frozen=True)
class ArtifactProfile:
    """The character of an artefact's sounds.

    Attributes:
        note: what it sounds like as it is used (equip, swing and charged blows).
        shimmer: 0..1, how much bubble sparkle colours it.
        special: the ability's own sound.
    """

    note: Callable[[np.random.Generator, float], Signal]
    shimmer: float
    special: Callable[[np.random.Generator], Signal]


def pluck(rng: np.random.Generator, seconds: float) -> Signal:
    """A taut string plucked: a bright, quickly fading tone with a soft twang."""
    t = timeline(seconds)
    tone = bell(t, rng.uniform(820.0, 900.0), (1.0, 2.0, 3.0, 4.0), 0.18, rng)
    twang = sweep(t, 1900.0, 1700.0) * envelope(t, 0.001, 0.04) * 0.3
    return tone * envelope(t, 0.001, 0.25) + twang


def toll(rng: np.random.Generator, seconds: float) -> Signal:
    """A bubble bell struck: a warm stroke with its overtones and a fizz."""
    t = timeline(seconds)
    ring = bell(t, 523.0, (1.0, 2.0, 2.76, 5.4), seconds * 0.5, rng)
    return ring + highpass(noise(t, rng), 4000.0) * envelope(t, 0.005, 0.1) * 0.12


def baton(rng: np.random.Generator, seconds: float) -> Signal:
    """A conductor's baton cutting the air, and the orchestra's deep note answering it."""
    t = timeline(seconds)
    swish = whoosh(rng, (1200.0, 6000.0), min(seconds, 0.25), 0.02)
    answer = chord(rng, (196.0, 294.0, 392.0), seconds, seconds * 0.4) * envelope(t, 0.03, seconds * 0.4)
    return np.concatenate([swish, np.zeros(len(t) - len(swish))]) * 0.6 + answer * 0.8


def chime(rng: np.random.Generator, seconds: float) -> Signal:
    """Crown crystals touching: a glassy chord, high and clear."""
    t = timeline(seconds)
    return chord(rng, (1318.0, 1568.0, 1976.0), seconds, seconds * 0.35) * envelope(t, 0.002, seconds * 0.4)


def artifact_kit(profile: ArtifactProfile) -> dict[str, Callable[[np.random.Generator], Signal]]:
    """The ten sounds of an artefact (the slots of ``WeaponSounds.java``)."""

    def equip(rng: np.random.Generator) -> Signal:
        return finish(profile.note(rng, 0.9) + sparkle(rng, 0.9, profile.shimmer), 0.6)

    def swing(rng: np.random.Generator) -> Signal:
        return finish(profile.note(rng, 0.45) + whoosh(rng, (900.0, 4500.0), 0.45, 0.04) * 0.4, 0.7)

    def hit(rng: np.random.Generator) -> Signal:
        t = timeline(0.3)
        return finish(pop(t, 900.0, rng, 0.5) * 0.6 + thud(t, 0.15) * 0.5 + profile.note(rng, 0.3) * 0.4, 0.75)

    def miss(rng: np.random.Generator) -> Signal:
        return finish(whoosh(rng, (900.0, 4000.0), 0.3, 0.1), 0.3)

    def crit(rng: np.random.Generator) -> Signal:
        t = timeline(0.7)
        return finish(profile.note(rng, 0.7) + bell(t, 1400.0, (1.0, 2.0, 3.0), 0.25, rng) * 0.4
                      + sparkle(rng, 0.7, 0.6), 0.85)

    def charge(rng: np.random.Generator) -> Signal:
        t = timeline(1.4)
        swell = sweep(t, 300.0, 900.0, 0.8) * np.clip(t / 1.2, 0.0, 1.0) * 0.25
        return finish(swell + sparkle(rng, 1.4, profile.shimmer), 0.55)

    def charged(rng: np.random.Generator) -> Signal:
        t = timeline(0.8)
        return finish(profile.note(rng, 0.8) * 1.2 + thud(t, 0.3) * 0.5 + sparkle(rng, 0.8, profile.shimmer), 0.85)

    def quiet(rng: np.random.Generator) -> Signal:
        t = timeline(0.2)
        return finish(lowpass(noise(t, rng), 1500.0) * envelope(t, 0.002, 0.05), 0.3)

    return {"equip": equip, "swing": swing, "hit": hit, "miss": miss, "crit": crit, "charge": charge,
            "charged": charged, "special": profile.special, "block": quiet, "parry": quiet}


def marionette_special(rng: np.random.Generator) -> Signal:
    """Puppet Master: strings plucked taut as the minions are taken (0.2 s), three pulls as they dash in (0.5, 0.8
    and 1.1 s), and a burst when the last one lands."""
    t = timeline(1.8)
    out = np.zeros(len(t))
    for index in range(5):
        out += at(pluck(rng, 0.5) * 0.6, 0.05 + 0.04 * index, len(t))
    for moment in (0.5, 0.8, 1.1):
        out += at(pluck(rng, 0.4) + thud(timeline(0.4), 0.3) * 0.6, moment, len(t))
        out += at(whoosh(rng, (800.0, 5000.0), 0.2, 0.02) * 0.5, moment - 0.1, len(t))
    out += at(pop(timeline(0.4), 400.0, rng, 0.7) + thud(timeline(0.4), 0.6), 1.15, len(t))
    return finish(out + sparkle(rng, 1.8, 0.5), 0.88)


def bell_special(rng: np.random.Generator) -> Signal:
    """Grand Resonance: three great tolls (0.6, 0.9 and 1.2 s), the middle one calling up the spirits with a
    rising shimmer, and the hum of the bell dying away."""
    t = timeline(3.0)
    out = np.zeros(len(t))
    for index, moment in enumerate((0.6, 0.9, 1.2)):
        stroke = bell(timeline(1.8), 392.0 if index != 1 else 330.0, (1.0, 2.0, 2.76, 5.4), 0.9, rng)
        out += at(stroke * (1.2 if index == 2 else 0.8), moment, len(t))
    rise_t = timeline(1.0)
    out += at(sweep(rise_t, 600.0, 1800.0, 0.7) * envelope(rise_t, 0.3, 0.3) * 0.15, 0.9, len(t))
    hum_t = timeline(1.6)
    out += at(np.sin(2 * np.pi * 196.0 * hum_t) * envelope(hum_t, 0.2, 0.6) * 0.2, 1.3, len(t))
    return finish(out + sparkle(rng, 3.0, 0.8), 0.88)


def conductor_special(rng: np.random.Generator) -> Signal:
    """Orchestra of the Abyss: the baton raised (0.3 s), then each minion's part one after another, a rising
    scale (0.5 to 1.7 s), and every one of them together on a great deep chord (1.9 s)."""
    t = timeline(3.2)
    out = at(whoosh(rng, (1200.0, 6000.0), 0.3, 0.05) * 0.6, 0.2, len(t))
    scale = (196.0, 220.0, 247.0, 262.0, 294.0, 330.0, 370.0)
    for index, hz in enumerate(scale):
        note_t = timeline(0.5)
        out += at(bell(note_t, hz * 2.0, (1.0, 2.0, 3.0), 0.3, rng) * 0.6 + thud(note_t, 0.2) * 0.4,
                  0.5 + 0.2 * index, len(t))
    out += at(chord(rng, (98.0, 147.0, 196.0, 294.0, 392.0), 1.3, 0.8) * 1.2, 1.9, len(t))
    out += at(thud(timeline(0.6), 0.9) + rumble(rng, 0.6, 160.0) * 0.6, 1.9, len(t))
    return finish(out, 0.9)


def crown_special(rng: np.random.Generator) -> Signal:
    """Eternal Court: the seal and the crown with a royal chord (0.5 s), the courtiers arriving to a fanfare (1.0
    s), and the whole court striking at once (1.5 s) under ringing crystal."""
    t = timeline(3.0)
    out = at(chord(rng, (392.0, 494.0, 587.0, 784.0), 1.2, 0.7) * 0.7, 0.5, len(t))
    out += at(chime(rng, 0.8) * 0.6, 0.5, len(t))
    for index, hz in enumerate((523.0, 659.0, 784.0, 1046.0, 1318.0)):
        out += at(bell(timeline(0.5), hz, (1.0, 2.0, 3.0), 0.25, rng) * 0.5, 1.0 + 0.06 * index, len(t))
    out += at(thud(timeline(0.8), 1.0) + rumble(rng, 0.8, 180.0) * 0.8, 1.5, len(t))
    out += at(chord(rng, (1046.0, 1318.0, 1568.0, 2093.0), 1.3, 0.6) * 0.6, 1.5, len(t))
    return finish(out + sparkle(rng, 3.0, 1.0), 0.92)


ARTIFACT_PROFILES: dict[str, ArtifactProfile] = {
    "marionette_strings": ArtifactProfile(pluck, 0.3, marionette_special),
    "bubble_bell": ArtifactProfile(toll, 0.6, bell_special),
    "abyssal_conductor": ArtifactProfile(baton, 0.1, conductor_special),
    "eternal_bubble_crown": ArtifactProfile(chime, 1.0, crown_special),
}

for _artifact, _artifact_profile in ARTIFACT_PROFILES.items():
    for _kind, _build in artifact_kit(_artifact_profile).items():
        SOUNDS[f"warrior.{_artifact}.{_kind}"] = (_build, f"{_artifact.replace('_', ' ').title()} "
                                                         f"{WARRIOR_SUBTITLES[_kind]}")

for _whip, _whip_profile in WHIP_PROFILES.items():
    for _kind, _build in whip_kit(_whip_profile).items():
        SOUNDS[f"warrior.{_whip}.{_kind}"] = (_build, f"{_whip.replace('_', ' ').title()} "
                                                     f"{WARRIOR_SUBTITLES[_kind]}")

for _weapon, _profile in WARRIOR_PROFILES.items():
    for _kind, _build in weapon_kit(_profile).items():
        SOUNDS[f"warrior.{_weapon}.{_kind}"] = (_build, f"{_weapon.replace('_', ' ').title()} "
                                                       f"{WARRIOR_SUBTITLES[_kind]}")


# ---------------------------------------------------------------------------------------------------------------
# Weapon whooshes: the air a striking weapon cuts, played by the client as each blow passes (WeaponWhooshes);
# several takes of each, so no two swings sound alike
# ---------------------------------------------------------------------------------------------------------------

WHOOSH_TAKES = 3
"""How many takes of every whoosh are made; the game picks one at random."""


def jitter(rng: np.random.Generator, value: float, amount: float = 0.08) -> float:
    """A value varied by up to ``amount`` of itself, for one take."""
    return value * (1.0 + rng.uniform(-amount, amount))


def whistle(t: Signal, start_hz: float, end_hz: float, strength: float) -> Signal:
    """The tone of air whistling over an edge, gliding from one pitch to another."""
    return sweep(t, start_hz, end_hz) * strength


def whoosh_short(rng: np.random.Generator) -> Signal:
    """A quick blade: a short, sharp hiss with a thin whistle."""
    seconds = jitter(rng, 0.28)
    t = timeline(seconds)
    air = whoosh(rng, (jitter(rng, 1500.0), 7500.0), seconds, 0.02)
    tone = whistle(t, jitter(rng, 2400.0), jitter(rng, 3400.0), 0.12) * envelope(t, 0.03, seconds * 0.35)
    return finish(air + tone, 0.7)


def whoosh_long(rng: np.random.Generator) -> Signal:
    """A long blade: a drawn-out sweep of air with a singing whistle along it."""
    seconds = jitter(rng, 0.62)
    t = timeline(seconds)
    air = whoosh(rng, (jitter(rng, 600.0), 5000.0), seconds, 0.12)
    tone = whistle(t, jitter(rng, 1150.0), jitter(rng, 1750.0), 0.14) * envelope(t, 0.15, seconds * 0.4)
    return finish(air + tone, 0.7)


def whoosh_heavy(rng: np.random.Generator) -> Signal:
    """A heavy weapon: a deep roar of displaced air with a low rumble under it."""
    seconds = jitter(rng, 0.78)
    t = timeline(seconds)
    air = whoosh(rng, (jitter(rng, 120.0), 1800.0), seconds, 0.16)
    rumble = sweep(t, jitter(rng, 55.0), jitter(rng, 95.0)) * envelope(t, 0.2, seconds * 0.45) * 0.45
    return finish(air + rumble, 0.8)


def whoosh_cut(rng: np.random.Generator) -> Signal:
    """A fast cut: air ripped open, a bright crack and a quick hiss."""
    seconds = jitter(rng, 0.22)
    t = timeline(seconds)
    rip = highpass(noise(t, rng), jitter(rng, 2500.0)) * envelope(t, 0.004, 0.05)
    hiss = whoosh(rng, (3000.0, 10000.0), seconds, 0.01) * 0.6
    return finish(rip + hiss, 0.7)


def whoosh_spin(rng: np.random.Generator) -> Signal:
    """A spinning weapon: a whirring rush pulsing faster as it turns."""
    seconds = jitter(rng, 0.7)
    t = timeline(seconds)
    air = whoosh(rng, (jitter(rng, 500.0), 4500.0), seconds, 0.12)
    turn = 0.5 + 0.5 * np.sin(2.0 * np.pi * np.cumsum(np.linspace(jitter(rng, 13.0), 21.0, len(t))) / RATE)
    return finish(air * (0.35 + 0.65 * turn), 0.7)


def whoosh_scythe(rng: np.random.Generator) -> Signal:
    """A scythe: a long reaping hiss through the air, a thin metallic ring trailing behind the hook."""
    seconds = jitter(rng, 0.66)
    t = timeline(seconds)
    air = whoosh(rng, (jitter(rng, 420.0), 3600.0), seconds, 0.14)
    hiss = highpass(noise(t, rng), 6000.0) * envelope(t, seconds * 0.4, seconds * 0.35) * 0.35
    ring = at(bell(timeline(0.4), jitter(rng, 1850.0), (1.0, 2.76), 0.18, rng), seconds * 0.35, len(t)) * 0.18
    return finish(air + hiss + ring, 0.7)


def whoosh_chain(rng: np.random.Generator) -> Signal:
    """A chain whipped out: links rattling, the chain creaking taut and the air it cuts."""
    seconds = jitter(rng, 0.5)
    t = timeline(seconds)
    air = whoosh(rng, (jitter(rng, 800.0), 4200.0), seconds, 0.06) * 0.7
    rattle = np.zeros(len(t))
    for _ in range(10):
        click = bell(timeline(0.05), rng.uniform(3200.0, 5200.0), (1.0, 2.3), 0.012, rng)
        rattle += at(click, rng.uniform(0.0, seconds * 0.6), len(t)) * rng.uniform(0.15, 0.35)
    creak = sweep(t, jitter(rng, 280.0), jitter(rng, 520.0)) * envelope(t, seconds * 0.3, 0.12) * 0.2
    return finish(air + rattle + creak, 0.7)


def whoosh_low(rng: np.random.Generator) -> Signal:
    """A great heavy wind-up: a slow, rising, low surge of air."""
    seconds = jitter(rng, 0.95)
    t = timeline(seconds)
    air = whoosh(rng, (jitter(rng, 80.0), 900.0), seconds, 0.4)
    surge = sweep(t, jitter(rng, 45.0), jitter(rng, 110.0)) * envelope(t, 0.45, 0.3) * 0.5
    return finish(air + surge, 0.8)


def whoosh_punch(rng: np.random.Generator) -> Signal:
    """A fist driven through the air: a short puff and a soft thump of pushed air."""
    seconds = jitter(rng, 0.2)
    t = timeline(seconds)
    puff = whoosh(rng, (jitter(rng, 300.0), 2600.0), seconds, 0.015)
    thump = sweep(t, jitter(rng, 110.0), 60.0) * envelope(t, 0.005, 0.05) * 0.5
    return finish(puff + thump, 0.7)


def charge_hum(rng: np.random.Generator) -> Signal:
    """Energy gathering in a held charge: a steady hum with a shimmer over it, looping seamlessly (its parts
    complete whole cycles over the loop)."""
    seconds = 2.0
    t = timeline(seconds)
    hum = sum(np.sin(2.0 * np.pi * hz * t) * gain for hz, gain in ((110.0, 0.45), (165.0, 0.25), (220.0, 0.18)))
    wobble = 0.8 + 0.2 * np.sin(2.0 * np.pi * 3.0 * t)
    texture = lowpass(noise(t, rng), 1800.0) * 0.12
    loop_fade = np.minimum(1.0, np.minimum(t, seconds - t) / 0.01)
    return finish((hum * wobble + texture) * loop_fade, 0.6)


def whoosh_whip(rng: np.random.Generator) -> Signal:
    """A whip: the lash hisses round, faster and faster, and its tip cracks at the end."""
    seconds = jitter(rng, 0.42)
    t = timeline(seconds)
    swish = whoosh(rng, (jitter(rng, 700.0), 5000.0), seconds * 0.8, seconds * 0.5)
    out = np.concatenate([swish, np.zeros(len(t) - len(swish))])
    return finish(out + at(crack(rng, jitter(rng, 3200.0)), seconds * 0.72, len(t)), 0.75)


WHOOSHES: dict[str, tuple[Callable[[np.random.Generator], Signal], str]] = {
    "warrior.whoosh.short": (whoosh_short, "Blade whistles"),
    "warrior.whoosh.long": (whoosh_long, "Long blade sweeps"),
    "warrior.whoosh.heavy": (whoosh_heavy, "Heavy weapon swings"),
    "warrior.whoosh.cut": (whoosh_cut, "Air is cut"),
    "warrior.whoosh.spin": (whoosh_spin, "Blade whirls"),
    "warrior.whoosh.scythe": (whoosh_scythe, "Scythe reaps the air"),
    "warrior.whoosh.chain": (whoosh_chain, "Chain whips"),
    "warrior.whoosh.low": (whoosh_low, "Heavy wind-up"),
    "warrior.whoosh.punch": (whoosh_punch, "Fist cuts the air"),
    "warrior.whoosh.whip": (whoosh_whip, "Whip cracks"),
}
"""The whooshes, each made in ``WHOOSH_TAKES`` takes (files ``<name>_<take>``)."""

SOUNDS["warrior.charge_hum"] = (charge_hum, "Charge hums")


# ---------------------------------------------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------------------------------------------

def write_ogg(path: Path, signal: Signal) -> None:
    """Write a mono signal as Ogg Vorbis (through a temporary WAV and ffmpeg).

    Raises:
        OSError: if ffmpeg is missing or fails.
    """
    ffmpeg = shutil.which("ffmpeg")
    if ffmpeg is None:
        raise OSError("ffmpeg is needed to encode the sounds")
    path.parent.mkdir(parents=True, exist_ok=True)
    pcm = (np.clip(signal, -1.0, 1.0) * 32767).astype(np.int16)
    with tempfile.TemporaryDirectory() as folder:
        wav_path = Path(folder) / "sound.wav"
        with wave.open(str(wav_path), "wb") as wav:
            wav.setnchannels(1)
            wav.setsampwidth(2)
            wav.setframerate(RATE)
            wav.writeframes(pcm.tobytes())
        result = subprocess.run([ffmpeg, "-y", "-loglevel", "error", "-i", str(wav_path), "-c:a", "libvorbis",
                                 "-q:a", "4", str(path)], capture_output=True, text=True, check=False)
        if result.returncode != 0:
            raise OSError(f"ffmpeg failed for {path}: {result.stderr.strip()}")


def update_sounds_json(path: Path) -> None:
    """Add (or replace) the synthesized events in sounds.json, keeping every other entry."""
    data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    for name in SOUNDS:
        data[name] = {
            "subtitle": f"subtitles.{MOD_ID}.{name}",
            "sounds": [{"name": f"{MOD_ID}:{name.replace('.', '/')}", "stream": False}],
        }
    for name in WHOOSHES:
        data[name] = {
            "subtitle": f"subtitles.{MOD_ID}.{name}",
            "sounds": [{"name": f"{MOD_ID}:{name.replace('.', '/')}_{take}", "stream": False}
                       for take in range(1, WHOOSH_TAKES + 1)],
        }
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Synthesize the summoner expansion sounds.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    assets = args.resources / "assets" / MOD_ID
    try:
        for index, (name, (build, _subtitle)) in enumerate(SOUNDS.items()):
            rng = np.random.default_rng(1000 + index)
            write_ogg(assets / "sounds" / f"{name.replace('.', '/')}.ogg", build(rng))
        for index, (name, (build, _subtitle)) in enumerate(WHOOSHES.items()):
            for take in range(1, WHOOSH_TAKES + 1):
                rng = np.random.default_rng(5000 + index * 17 + take)
                write_ogg(assets / "sounds" / f"{name.replace('.', '/')}_{take}.ogg", build(rng))
        update_sounds_json(assets / "sounds.json")
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {len(SOUNDS)} sounds and {len(WHOOSHES) * WHOOSH_TAKES} whoosh takes")
    return 0


if __name__ == "__main__":
    sys.exit(main())
