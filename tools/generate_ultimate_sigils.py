#!/usr/bin/env python3
"""Generate the icons of the four sigils that unseal the expansion's ultimates (``docs/ULTIMATES_EXPANSION.md``,
items ``<ultimate>_sigil``), in the mod's convention for special materials: 32 by 32 pixel art
(``ranger_pixel_art``) repainted at 64 by 64 in the painted item style, eight frames (a slow shimmer: the sigils
are late-game, legendary things), with a plain ``item/generated`` model.

Each is a seal: a silver rim catching a rainbow soap sheen that runs round it, rune ticks in the ultimate's light,
and its emblem on a deep face:

* **Ocean God**: a silver trident rising out of a curling turquoise wave on ocean blue;
* **Thousand Gate**: a ringed portal, rainbow rings turning round a white-hot centre, bubbles leaving it;
* **Heaven's Drop**: a pearl dome over the horizon, stars falling into it in streaks of cyan;
* **Abyss Hands**: a dark hand rising from the deep, rimmed in magenta, an eye open in its palm.

Usage:
    python3 tools/generate_ultimate_sigils.py [--resources DIR] [--sheet FILE] [--check]
"""

from __future__ import annotations

import argparse
import math
import sys
import tempfile
from collections.abc import Callable
from dataclasses import dataclass
from pathlib import Path

from generate_armor_assets import MOD_ID, write_json, write_png
from ranger_pixel_art import (WHITE, Icon, Pixels, Point, bubble, darker, disc, film_colour, finish, lighter, line,
                              polygon, rgba, ring, sparkle, stack_frames, star, write_mcmeta)

DEFAULT_RESOURCES = Path("src/main/resources")
GRID = 32
SCALE = 2
FRAMES = 8
FRAMETIME = 3
"""Ticks per frame: the shimmer goes round in 1.2 seconds."""

CENTRE = 16.0
RIM_RADIUS = 14.0
FACE_RADIUS = 12.4
SILVER = rgba((200, 212, 228))
SILVER_DARK = rgba((104, 116, 140))


@dataclass(frozen=True)
class Theme:
    """A sigil's colours: its face from the middle out, the light of its runes and the tint of its sheen."""

    face_inner: tuple[int, int, int]
    face_outer: tuple[int, int, int]
    rune: tuple[int, int, int]
    sheen: float
    """How much rainbow the rim's sheen carries, 0..1."""


def _mix(a: tuple[int, ...], b: tuple[int, ...], share: float) -> tuple[int, int, int]:
    return tuple(round(x + (y - x) * share) for x, y in zip(a[:3], b[:3]))  # type: ignore[return-value]


def seal(icon: Icon, theme: Theme, phase: float) -> None:
    """The seal every sigil shares: a deep face shaded from its middle out, a silver rim lit from the top left with
    a rainbow sheen running round it (one turn over the animation) and eight rune ticks."""
    sweep = phase * math.tau

    def face(x: float, y: float) -> tuple[int, int, int, int] | None:
        distance = math.hypot(x - CENTRE, y - CENTRE)
        if distance > FACE_RADIUS:
            return None
        share = min(1.0, distance / FACE_RADIUS) ** 1.4
        return rgba(_mix(theme.face_inner, theme.face_outer, share))

    icon.paint(face)

    def rim(theta: float) -> tuple[int, int, int, int]:
        lit = -math.cos(theta - math.radians(-135.0))
        base = lighter(SILVER, 0.25) if lit < -0.3 else SILVER if lit < 0.45 else SILVER_DARK
        glare = max(0.0, math.cos(theta - sweep)) ** 6
        sheen = film_colour(theta * 2.0 + sweep, 0.85)
        mixed = _mix(base, sheen, theme.sheen * glare * 0.85)
        return rgba(_mix(mixed, (255, 255, 255), glare * 0.35))

    ring(icon, CENTRE, CENTRE, RIM_RADIUS - 0.4, 3.0, rim)
    ring(icon, CENTRE, CENTRE, FACE_RADIUS - 0.2, 0.9, rgba(darker(rgba(theme.face_outer), 0.35)))
    for index in range(8):
        angle = index * math.tau / 8.0 + math.pi / 8.0
        x, y = CENTRE + math.cos(angle) * (RIM_RADIUS - 0.4), CENTRE + math.sin(angle) * (RIM_RADIUS - 0.4)
        pulse = 0.5 + 0.5 * math.cos(sweep * 2.0 - index * math.tau / 8.0)
        icon.put(int(x), int(y), rgba(_mix(theme.rune, (255, 255, 255), 0.4 * pulse)))


# ---------------------------------------------------------------------------------------------------------------
# The four sigils
# ---------------------------------------------------------------------------------------------------------------

OCEAN = Theme((40, 150, 210), (8, 30, 92), (80, 240, 230), 0.6)
GATE = Theme((70, 60, 140), (16, 14, 52), (255, 255, 255), 1.0)
HEAVEN = Theme((110, 190, 232), (20, 52, 112), (120, 236, 255), 0.7)
ABYSS = Theme((134, 70, 200), (10, 4, 30), (230, 80, 255), 0.5)


def _on_face(colour: Callable[[float, float], tuple[int, int, int, int] | None]
             ) -> Callable[[float, float], tuple[int, int, int, int] | None]:
    """A shader kept inside the seal's face."""
    return lambda x, y: colour(x, y) if math.hypot(x - CENTRE, y - CENTRE) <= FACE_RADIUS - 0.6 else None


def ocean_god(phase: float) -> Icon:
    """Sigil of the Ocean God: a silver trident rising out of a curling turquoise wave crested with foam."""
    icon = Icon(GRID)
    seal(icon, OCEAN, phase)
    turquoise, deep, foam = rgba((56, 220, 222)), rgba((16, 82, 150)), rgba((240, 252, 255))
    # The sea below, and the wave rising out of it on the left and curling over to the right.
    sea = [(3.0, 29.0), (3.0, 22.5), (8.0, 21.0), (12.0, 22.6), (17.0, 23.6), (22.0, 22.4), (29.0, 21.6), (29.0, 29.0)]
    polygon(icon, sea, _on_face(lambda x, y: deep if y > 24.5 else rgba((30, 128, 190))))
    ring(icon, 13.6, 20.0, 6.2, 3.4, lambda theta: turquoise if theta < -1.2 else lighter(turquoise, 0.25),
         arc=(-math.pi, -0.15))
    ring(icon, 13.6, 20.0, 4.3, 0.9, rgba(deep), arc=(-2.9, -0.5))
    ring(icon, 18.4, 19.0, 2.1, 1.4, turquoise, arc=(-0.6, 2.4))
    shimmer = int(phase * FRAMES) % 3
    for index, angle in enumerate((-2.6, -2.0, -1.4, -0.8, -0.25)):
        x, y = 13.6 + math.cos(angle) * 7.6, 20.0 + math.sin(angle) * 7.6
        disc(icon, x, y, 1.0 if (index + shimmer) % 3 else 1.35, foam)
    disc(icon, 17.4, 21.4, 0.9, foam)
    # The trident: a shaft out of the wave, three prongs above it.
    shaft = rgba((226, 234, 246))
    line(icon, (16.0, 27.0), (16.0, 9.0), darker(shaft, 0.25), 1.8)
    line(icon, (15.6, 26.5), (15.6, 9.5), shaft, 0.8)
    line(icon, (12.4, 10.5), (19.6, 10.5), shaft, 1.3)
    for x, top in ((12.4, 6.6), (16.0, 4.6), (19.6, 6.6)):
        line(icon, (x, 10.5), (x, top + 1.2), shaft, 1.0)
        polygon(icon, [(x - 1.4, top + 1.7), (x, top - 0.5), (x + 1.4, top + 1.7)], lighter(shaft, 0.4))
    icon.put(16, int(6.0 + phase * 19.0), rgba(WHITE))
    return icon


def thousand_gate(phase: float) -> Icon:
    """Sigil of the Thousand Gate: a ringed portal, rainbow rings turning round a white-hot centre, bubbles
    leaving it."""
    icon = Icon(GRID)
    seal(icon, GATE, phase)
    turn = phase * math.tau
    for radius, width, offset, direction in ((9.3, 1.8, 0.0, 1.0), (5.9, 1.6, 2.1, -1.0)):
        ring(icon, CENTRE, CENTRE, radius, width,
             lambda theta, o=offset, d=direction: film_colour(theta * 2.0 + d * turn + o, 0.55))
    ring(icon, CENTRE, CENTRE, 7.6, 0.9, SILVER)
    ring(icon, CENTRE, CENTRE, 4.4, 0.8, SILVER_DARK)
    disc(icon, CENTRE, CENTRE, 3.0, rgba((210, 250, 255)))
    disc(icon, CENTRE, CENTRE, 1.6, rgba(WHITE))
    for index in range(3):
        angle = math.radians(-60.0 + index * 120.0) + turn * 0.25
        reach = 10.5 + 1.5 * ((phase + index / 3.0) % 1.0)
        x, y = CENTRE + math.cos(angle) * reach, CENTRE + math.sin(angle) * reach
        bubble(icon, x, y, 1.6, rgba((200, 236, 255)), fill_alpha=70, rim_width=1.0, glint=False)
    return icon


def heavens_drop(phase: float) -> Icon:
    """Sigil of Heaven's Drop: a pearl dome over the horizon, stars falling into it in streaks of cyan."""
    icon = Icon(GRID)
    seal(icon, HEAVEN, phase)
    pearl, pearl_dark = rgba((252, 250, 255)), rgba((176, 190, 222))
    cyan = rgba((110, 236, 255))
    # The ground below the horizon, the dome over it glowing inside.
    polygon(icon, [(3.0, 23.2), (29.0, 23.2), (29.0, 29.0), (3.0, 29.0)],
            _on_face(lambda x, y: rgba((14, 40, 84))))
    icon.paint(lambda x, y: None if y > 23.0 or math.hypot(x - CENTRE, y - 23.0) > 7.0
               else rgba((150, 240, 255), 120), blend=True)
    ring(icon, CENTRE, 23.0, 7.8, 2.0, lambda theta: pearl if math.cos(theta + 2.3) > -0.2 else pearl_dark,
         arc=(-math.pi, 0.0))
    line(icon, (5.0, 23.2), (27.0, 23.2), pearl_dark, 1.2)
    # Falling stars: three, each a little further down its streak every frame.
    falls = (((9.0, 7.0), (13.0, 17.0), 2.6), ((21.0, 5.5), (18.0, 16.0), 2.1), ((25.0, 10.0), (21.0, 17.5), 1.7))
    for index, (start, end, size) in enumerate(falls):
        share = (phase + index * 0.37) % 1.0
        x = start[0] + (end[0] - start[0]) * share
        y = start[1] + (end[1] - start[1]) * share
        tail = (start[0] + (x - start[0]) * 0.35, start[1] + (y - start[1]) * 0.35)
        line(icon, tail, (x, y), cyan, 1.2)
        star(icon, x, y, size, size * 0.4, rgba(WHITE))
    sparkle(icon, 16, 19, rgba(WHITE), big=True)
    return icon


def abyss_hands(phase: float) -> Icon:
    """Sigil of the Abyss Hands: a dark hand rising from the deep, rimmed in magenta, an eye open in its palm."""
    icon = Icon(GRID)
    seal(icon, ABYSS, phase)
    rim, dark = rgba((236, 90, 255)), rgba((24, 12, 48))
    palm = [(11.0, 27.5), (10.6, 18.0), (11.6, 15.2), (20.4, 15.2), (21.2, 18.0), (21.0, 27.5)]
    fingers: list[list[Point]] = [
        [(11.6, 15.6), (11.0, 9.4), (13.2, 8.6), (13.8, 15.4)],
        [(14.0, 15.4), (14.2, 6.8), (16.4, 6.6), (16.4, 15.4)],
        [(16.6, 15.4), (17.0, 7.6), (19.2, 8.0), (18.8, 15.4)],
        [(19.0, 15.6), (20.0, 10.0), (21.8, 10.6), (20.8, 16.0)],
        [(20.6, 21.0), (24.6, 16.6), (25.8, 18.0), (21.4, 23.6)],
    ]
    for shape in [palm, *fingers]:
        polygon(icon, [(x - 0.8, y - 0.6) for x, y in shape], rim)
        polygon(icon, [(x + 0.8, y + 0.6) for x, y in shape], rim)
    for shape in [palm, *fingers]:
        polygon(icon, shape, lambda x, y: lighter(dark, 0.25) if x < 13.0 else dark)
    for x, top in ((12.1, 8.9), (15.3, 6.6), (18.1, 7.6), (20.9, 10.2)):
        polygon(icon, [(x - 1.1, top + 0.4), (x, top - 1.6), (x + 1.1, top + 0.4)], lighter(rim, 0.2))
    pulse = 0.5 + 0.5 * math.cos(phase * math.tau)
    disc(icon, CENTRE, 21.5, 2.8, rgba(_mix((40, 220, 255), (255, 255, 255), 0.2 * pulse)))
    disc(icon, CENTRE, 21.5, 1.6 + 0.4 * pulse, rgba((236, 90, 255)))
    icon.put(16, 21, rgba(WHITE))
    for x, y in ((12.2, 10.0), (15.2, 7.6), (18.0, 8.6), (20.8, 11.2)):
        icon.put(int(x), int(y), rgba(lighter(rim, 0.3)))
    return icon


SIGILS: dict[str, Callable[[float], Icon]] = {
    "ocean_god_sigil": ocean_god,
    "thousand_gate_sigil": thousand_gate,
    "heavens_drop_sigil": heavens_drop,
    "abyss_hands_sigil": abyss_hands,
}
"""Every sigil's icon, by item id (``UltimateItems``)."""


# ---------------------------------------------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------------------------------------------

def render(build: Callable[[float], Icon]) -> list[Pixels]:
    """Every frame of an icon, finished at 64 by 64."""
    return [finish(build(frame / FRAMES), SCALE) for frame in range(FRAMES)]


def write(resources: Path) -> list[Path]:
    """Writes every sigil's texture (frames stacked), its ``.mcmeta`` and its item model; returns the files.

    Raises:
        OSError: if a file cannot be written.
    """
    assets = resources / "assets" / MOD_ID
    written = []
    for name, build in SIGILS.items():
        texture = assets / "textures" / "item" / f"{name}.png"
        write_png(texture, stack_frames(render(build)))
        mcmeta = texture.with_name(texture.name + ".mcmeta")
        write_mcmeta(mcmeta, FRAMETIME)
        model = assets / "models" / "item" / f"{name}.json"
        write_json(model, {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD_ID}:item/{name}"}})
        written += [texture, mcmeta, model]
    return written


def sheet(path: Path) -> None:
    """Writes a preview: each sigil's first frame large, at slot size (32 and 16 pixels) on a slot-grey backdrop,
    and its frames in a row.

    Raises:
        OSError: if the file cannot be written.
    """
    from PIL import Image, ImageDraw

    rows = len(SIGILS)
    board = Image.new("RGBA", (128 + 80 + FRAMES * 70 + 20, rows * 140 + 10), (40, 40, 52, 255))
    draw = ImageDraw.Draw(board)
    for row, (name, build) in enumerate(SIGILS.items()):
        frames = render(build)
        images = [Image.frombytes("RGBA", (len(frame[0]), len(frame)),
                                  bytes(c for line_ in frame for pixel in line_ for c in pixel)) for frame in frames]
        top = row * 140 + 10
        board.alpha_composite(images[0].resize((128, 128), Image.NEAREST), (6, top))
        draw.rectangle((140, top, 176, top + 36), fill=(139, 139, 139, 255))
        board.alpha_composite(images[0].resize((32, 32), Image.BOX), (142, top + 2))
        draw.rectangle((140, top + 44, 160, top + 64), fill=(139, 139, 139, 255))
        board.alpha_composite(images[0].resize((16, 16), Image.BOX), (142, top + 46))
        for index, image in enumerate(images):
            board.alpha_composite(image, (200 + index * 70, top + 30))
        draw.text((200, top + 6), name, fill=(235, 235, 245, 255))
    path.parent.mkdir(parents=True, exist_ok=True)
    board.save(path)


def check(resources: Path) -> list[str]:
    """Generates into a scratch folder and lists the shipped files that differ or are missing."""
    with tempfile.TemporaryDirectory() as scratch:
        problems = []
        for made in write(Path(scratch)):
            shipped = resources / made.relative_to(scratch)
            if not shipped.is_file():
                problems.append(f"missing: {shipped}")
            elif shipped.read_bytes() != made.read_bytes():
                problems.append(f"out of date: {shipped}")
        return problems


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    parser = argparse.ArgumentParser(description="Generate the ultimate sigils' icons and item models.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    parser.add_argument("--sheet", type=Path, help="also write a preview sheet PNG here")
    parser.add_argument("--check", action="store_true", help="fail if the shipped files are out of date")
    args = parser.parse_args(argv)
    try:
        if args.check:
            problems = check(args.resources)
            for problem in problems:
                print(problem, file=sys.stderr)
            return 1 if problems else 0
        written = write(args.resources)
        if args.sheet is not None:
            sheet(args.sheet)
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {len(written)} files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
