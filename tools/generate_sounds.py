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
}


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
        update_sounds_json(assets / "sounds.json")
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {len(SOUNDS)} sounds")
    return 0


if __name__ == "__main__":
    sys.exit(main())
