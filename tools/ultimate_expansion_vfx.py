"""The particles and stage profiles of the expansion's four ultimates (docs/ULTIMATES_EXPANSION.md), written by
``tools/ultimate_vfx.py`` with the other ultimates.

Each ability has its own look and voice; the client's code (``client/ultimate/expansion``) draws what is built in
code - the Ocean Gate's held water and the wave's body, the portals of the thousand gates, the sky dome and its
meteors, the liquid round the abyss's hands - and these particles go on top of it, played either by a stage's cues
(``vfx/projectile/ultimate/<id>.json``) or spawned by that code along its shapes (``CODE_SPAWNED``, kept small
because they are spawned often):

* Ocean God - deep ocean blue, turquoise, pearl foam: water glyphs and orbiting drops at the caster's feet, streams
  pouring from the gate, the wave's crest spray and foam wake, the crash's spray, foam rings and secondary jets;
* Gate of a Thousand Bubbles - pearl white, cyan and the rainbow: each portal opening in a ring of light, the
  charge drawn into every portal, the judgment's many-coloured bursts and splitting bubbles;
* Heaven's Drop - silver, cyan and pearl in a bright sky: the dome's rings and mist, the lights that turn into
  meteor cores, ground warnings, trails and four sizes of impact, the divine meteor's fall and crash, the rain;
* Hands of the Abyss - dark violet, deep blue and magenta: dark pools under foes, drips and foam round the hands,
  splashes as they slam and throw, big bubbles as they break, the clutch's shock wave of water.
"""

from __future__ import annotations

from ranger_fx import RAINBOW, bubbles, flash, shell, sparks
from ranger_vfx import ahead, distortion, inward, sprite, sphere
from ultimate_vfx import (FOAM_SHADE, Effect, Json, Tone, area, bloom_flash, bloom_hit, droplet_spray, foam_clouds, fxc,
                          inward_streaks, multiply_hit, multiply_launch, ring_shape, shatter_hit, shatter_launch, snd,
                          spanning, spill, streak, swell, tex, vtex, with_pop)

OCEAN_DEEP = "#0E3A7A"
TURQUOISE = "#40E8D8"
CYAN = "#5ADCEB"
PEARL = "#F2F6FF"
SILVER = "#C4CEDE"
VIOLET_DARK = "#3A1E7A"
MAGENTA = "#E04ACF"
SKY = "#9AF4FF"

SEA = [[0, "#FFFFFF"], [0.25, "#B8FFF8"], [0.55, TURQUOISE], [1, "#1E5AB0"]]
"""Sea water over a particle's life: white spray, turquoise body, deep blue."""
FOAM = [[0, "#FFFFFF"], [1, FOAM_SHADE]]
SOAP = [[0, SKY], [0.3, TURQUOISE], [0.55, "#B49CFF"], [0.8, "#FF9FE0"], [1, "#FFE6A0"]]
"""The soap film's run of colours."""
SILVER_SKY = [[0, "#FFFFFF"], [0.4, "#DDEBFF"], [1, SILVER]]
ABYSS = [[0, "#B46BFF"], [0.5, VIOLET_DARK], [1, "#0A0624"]]
ABYSS_GLOW = [[0, "#F0C8FF"], [0.5, MAGENTA], [1, VIOLET_DARK]]
DARK_WATER = [[0, "#7FB0FF"], [0.4, "#2A3AA0"], [1, "#0A0624"]]
INK = [[0, "#2A0E4A"], [1, "#08020F"]]

OCEAN_PALETTE = {"shell": TURQUOISE, "core": PEARL, "accent": CYAN, "glow": SKY, "rim": "#B8FFF8",
                 "dark": OCEAN_DEEP, "foam": PEARL, "deep": "#0A1E4A"}
"""Ocean God's water: turquoise body, pearl foam, sky-blue light, the deep sea."""
GATE_PALETTE = {"shell": "#EAF6FF", "core": "#FFFFFF", "accent": "#FF9FE0", "glow": CYAN, "rim": "#FFE6A0",
                "dark": "#2A3A8E", "gold": "#FFD45A", "violet": "#B49CFF"}
"""The thousand gates: pearl rings, cyan light, a magenta and gold rainbow edge."""
HEAVEN_PALETTE = {"shell": "#DDEBFF", "core": "#FFFFFF", "accent": SKY, "glow": "#C8F4FF", "rim": SILVER,
                  "dark": "#2A5AA8", "sea": TURQUOISE}
"""Heaven's Drop: silver and white sky water, cyan light, a blue under the dome."""
HANDS_PALETTE = {"shell": "#4A3AC8", "core": "#F0C8FF", "accent": MAGENTA, "glow": "#7A8CFF", "rim": "#B46BFF",
                 "dark": "#0A0624", "foam": "#C8C0F0"}
"""Hands of the Abyss: deep violet-blue liquid, a magenta pulse, the abyss's ink."""

CASCADE_STAGES = ("shatter_launch", "shatter_hit", "multiply_launch", "multiply_hit", "bloom_hit", "spill")
"""The cascade's stages: the shared cascade bubbles (``ActiveUltimate.launch``) burst in the casting ability's own
colours and voice."""
OCEAN_TONE = Tone(SEA, "#FFFFFF", TURQUOISE, OCEAN_DEEP, FOAM, "#BFF4FF", 480)
GATE_TONE = Tone(SOAP, "#FFFFFF", CYAN, "#2A3A8E", FOAM, "#EAF6FF", 600)
HEAVEN_TONE = Tone(SILVER_SKY, "#FFFFFF", SKY, "#2A5AA8", FOAM, "#DDEBFF", 540)
"""The cascade's colours for the three abilities that launch cascade bubbles (the abyss's hands launch none)."""

OCEAN_STAGES = ("cast", "ocean_awaken", "ocean_gate", "ocean_surge", "ocean_break", "ocean_jet", "settle",
                "end") + CASCADE_STAGES
GATE_STAGES = ("cast", "gate_pattern", "gate_charge", "gate_judgment", "settle", "end") + CASCADE_STAGES
HEAVEN_STAGES = ("cast", "heaven_dome", "heaven_align", "heaven_wave", "heaven_divine_form", "heaven_divine_fall",
                 "heaven_divine_impact", "settle", "end") + CASCADE_STAGES
HANDS_STAGES = ("cast", "hands_mark", "hands_clutch", "hands_crush", "settle", "end")
STAGES = {"ocean_god": OCEAN_STAGES, "thousand_gate": GATE_STAGES, "heavens_drop": HEAVEN_STAGES,
          "abyss_hands": HANDS_STAGES}
"""The stages each ability's server sends (``UltimateStage`` in lower case)."""
SILENT = {"end", "heaven_wave", "gate_pattern"}
"""Stages heard through the ones round them or through what the code plays (a wave's meteors, a pattern's shots)."""

AWAKEN_SECONDS = 1.6
GATE_SECONDS = 1.8
CHARGE_SECONDS = 1.5
DOME_SECONDS = 2.5
ALIGN_SECONDS = 2.0
DIVINE_FORM_SECONDS = 2.5
MARK_SECONDS = 1.2
SETTLE_SECONDS = 5.0
"""The configs' default timings (``UltimateConfig``): the cues' repeats span them."""


# ===============================================================================================================
# Ocean God
# ===============================================================================================================

def _ocean() -> dict[str, Effect]:
    return {
        "cast": {"emitters": [
            ahead(vtex("drop"), 12, 1.2, 0.55, [[0, 0.05], [0.5, 0.12], [1, 0]], SEA, spread=20,
                  orbit=(0.5, 480), material="translucent"),
            ahead("ring", 1, 1.2, 0.5, [[0, 0.3], [0.45, 1.0], [1, 1.4]], TURQUOISE, spread=0, alpha=0.8),
            bubbles(10, (0.6, 1.6), size=0.1, life=(0.6, 1.0), direction="random", spread=0, colour="#BFF4FF",
                    film=480),
        ]},
        "awaken_ring": {"emitters": [
            sprite(vtex("drop"), (1.2, 1.6), [[0, 0.05], [0.3, 0.12], [1, 0.08]], SEA, count=14,
                   material="translucent", orbit=(2.2, 90), speed=(0.3, 0.6), direction=[0, 1, 0],
                   alpha=swell(0.9)),
            with_pop(sprite("bubble", (1.4, 1.8), [[0, 0.05], [0.25, 0.14], [1, 0.12]], "#BFF4FF", count=8,
                            kind="bubble", orbit=(1.6, -70), speed=(0.4, 0.8), direction=[0, 1, 0], film=480)),
            sprite(tex("sigil"), 1.4, [[0, 0], [0.25, 0.5], [0.8, 0.5], [1, 0]], [[0, "#FFFFFF"], [1, TURQUOISE]],
                   count=6, shape=ring_shape(2.8), speed=(0.05, 0.1), direction=[0, 1, 0], glow_power=2.0),
        ]},
        "awaken_columns": {"emitters": [
            streak(4, (4.0, 6.0), SEA, life=(0.6, 0.9), width=0.14, length=12, direction=[0, 1, 0], spread=6,
                   gravity=9.0, shape=ring_shape(3.4)),
            droplet_spray(10, (2.0, 4.0), "#BFF4FF", size=0.07, life=(0.5, 0.8), direction=[0, 1, 0], spread=25,
                          shape=ring_shape(3.4)),
            sprite(tex("ripple"), 0.7, [[0, 0.4], [1, 2.0]], CYAN, count=3, shape=area(3.2),
                   alpha=[[0, 0.6], [1, 0]], glow_power=1.6),
        ]},
        "awaken_film": {"emitters": [
            sprite("soft", (1.2, 1.6), [[0, 1.0], [1, 2.4]], SOAP, count=6, material="translucent",
                   shape=area(4.5), alpha=[[0, 0], [0.3, 0.25], [1, 0]]),
            inward(tex("orb"), 0, 8.0, 0.8, 0.14, SEA, rate=36, duration=0.4),
        ]},
        "gate_form": {"emitters": [
            inward_streaks(4, 18.0, 0.9, SEA, width=0.3, length=10),
            sprite(tex("splash"), 0.8, [[0, 1.0], [1, 3.0]], SEA, count=4, material="translucent",
                   shape=sphere(6.0), alpha=[[0, 0.6], [1, 0]]),
        ]},
        "gate_pour": {"emitters": [
            streak(2, (1.0, 2.0), SEA, life=(0.8, 1.1), width=0.45, length=10, direction=[0, -1, 0], spread=8,
                   gravity=12.0, shape=area(6.0, 5.0)),
            droplet_spray(16, (0.5, 2.0), "#BFF4FF", size=0.12, life=(0.8, 1.2), direction=[0, -1, 0], spread=20,
                          gravity=12.0, shape=area(6.0)),
            sprite("bubble", (1.4, 2.0), [[0, 0.2], [0.3, 0.5], [1, 0.4]], "#BFF4FF", count=6, kind="bubble",
                   shape=sphere(5.0), speed=(0.5, 1.2), direction=[0, 1, 0], spread=40, film=520),
        ]},
        "surge_burst": {"emitters": [
            droplet_spray(60, (8.0, 14.0), SEA, size=0.18, life=(0.8, 1.3), direction="aim", spread=40,
                          gravity=10.0, shape=sphere(3.0)),
            foam_clouds(14, FOAM, size=3.0, life=(1.2, 2.0), speed=(3.0, 7.0), direction="aim", spread=50,
                        shape=sphere(3.0), alpha=0.7),
            bubbles(30, (2.0, 7.0), size=0.3, life=(1.4, 2.4), direction="random", spread=0, colour="#BFF4FF",
                    film=520),
        ], "distortions": [distortion("ring_wave", [[0, 2.0], [1, 14.0]], [[0, 0.3], [1, 0]], 0.7, width=1.6)],
            "shake": {"strength": 0.35, "radius": 40, "duration": 0.8}},
        "crest_spray": {"emitters": [
            droplet_spray(3, (2.0, 4.0), SEA, size=0.16, life=(0.6, 1.0), direction="aim", spread=40,
                          gravity=9.0, shape=sphere(0.8)),
            foam_clouds(1, FOAM, size=1.6, life=(0.8, 1.2), speed=(0.5, 1.5), direction="aim", spread=40,
                        alpha=0.55),
        ]},
        "wake": {"emitters": [
            sprite("bubble", (1.2, 1.8), [[0, 0.1], [0.3, 0.3], [1, 0.25]], "#BFF4FF", count=2, kind="bubble",
                   shape=sphere(1.0), speed=(0.4, 1.0), direction=[0, 1, 0], spread=30, film=480),
            sprite(tex("foam_puff"), (1.6, 2.2), [[0, 0.5], [1, 1.2]], FOAM, count=1, material="translucent",
                   alpha=[[0, 0.7], [1, 0]], speed=(0.1, 0.3), direction="random", spin=(-20, 20)),
        ]},
        "break_crash": {"emitters": [
            sprite(tex("splash"), (0.8, 1.1), [[0, 3.0], [0.5, 7.0], [1, 8.0]], SEA, count=5,
                   material="translucent", shape=ring_shape(4.0), alpha=[[0, 0.85], [1, 0]]),
            streak(18, (12.0, 20.0), SEA, life=(1.3, 1.8), width=0.4, length=24, direction="outward",
                   gravity=14.0, shape=area(3.0, 45.0)),
            droplet_spray(70, (8.0, 16.0), SEA, size=0.2, life=(1.2, 1.8), direction=[0, 1, 0], spread=55,
                          gravity=12.0, shape=area(4.0)),
            bubbles(40, (4.0, 11.0), size=0.4, life=(2.0, 3.2), direction="random", spread=0, drag=1.8,
                    gravity=-0.6, colour="#BFF4FF", film=520),
            foam_clouds(24, FOAM, size=5.0, life=(2.5, 4.0), speed=(6.0, 11.0), shape=ring_shape(3.0), drag=1.6,
                        gravity=0.0),
        ], "flash": bloom_flash("#E0FFFF", TURQUOISE, OCEAN_DEEP, 3.0, 12.0, 0.4, 2.6),
            "distortions": [distortion("ring_wave", [[0, 2.0], [1, 22.0]], [[0, 0.45], [1, 0]], 0.9, width=2.2)],
            "shake": {"strength": 0.8, "radius": 48, "duration": 1.2}},
        "jet": {"emitters": [
            streak(8, (12.0, 16.0), SEA, life=(0.9, 1.2), width=0.35, length=20, direction=[0, 1, 0], spread=10,
                   gravity=14.0, shape=area(0.8)),
            droplet_spray(24, (6.0, 10.0), SEA, size=0.14, life=(0.9, 1.3), direction=[0, 1, 0], spread=35,
                          gravity=12.0),
            sprite(tex("ripple"), 0.6, [[0, 0.5], [1, 4.0]], TURQUOISE, alpha=[[0, 0.8], [1, 0]], glow_power=1.8),
            foam_clouds(6, FOAM, size=1.8, life=(1.2, 1.8), speed=(2.0, 3.5), shape=ring_shape(0.8), gravity=0.0,
                        alpha=0.65),
        ], "shake": {"strength": 0.25, "radius": 20, "duration": 0.4}},
        "settle": {"emitters": [
            foam_clouds(10, FOAM, size=2.2, life=(3.0, 4.0), speed=(0.1, 0.4), shape=area(9.0, 25.0), gravity=0.2,
                        alpha=0.55),
            with_pop(sprite("bubble", (1.8, 2.6), [[0, 0.05], [0.3, 0.16], [1, 0.12]], "#BFF4FF", kind="bubble",
                            rate=10, duration=3.0, shape=area(9.0, 15.0), speed=(0.3, 0.8), direction="outward",
                            gravity=-0.3, film=480)),
            sprite("spark", (0.4, 0.8), [[0, 0.08], [1, 0]], SOAP, rate=8, duration=3.0, shape=area(9.0),
                   speed=(0.1, 0.4), direction="outward", glow_power=2.0),
        ]},
    }


def ocean_god() -> Json:
    """Ocean God - Wrath of the Endless Tide, stage by stage."""
    return {"archetype": "ultimate", "palette": dict(OCEAN_PALETTE), "stages": {
        "cast": [fxc(0.0, "ocean/cast"), snd(0.0, "ocean_god.activation", volume=1.0)],
        "ocean_awaken": [
            snd(0.0, "ocean_god.charge", volume=1.0),
            fxc(0.0, "ocean/awaken_ring", repeat=spanning(AWAKEN_SECONDS, 0.5)),
            fxc(0.1, "ocean/awaken_columns", repeat=spanning(AWAKEN_SECONDS, 0.4), quality="medium"),
            fxc(0.2, "ocean/awaken_film", repeat=spanning(AWAKEN_SECONDS, 0.5), quality="high"),
        ],
        "ocean_gate": [
            snd(0.0, "ocean_god.formation", volume=1.3),
            fxc(0.0, "ocean/gate_form", repeat=spanning(GATE_SECONDS * 0.6, 0.3)),
            fxc(0.3, "ocean/gate_pour", repeat=spanning(GATE_SECONDS, 0.35), quality="medium"),
        ],
        "ocean_surge": [
            snd(0.0, "ocean_god.motion", volume=1.5),
            fxc(0.0, "ocean/surge_burst"),
        ],
        "ocean_break": [
            snd(0.0, "ocean_god.impact", volume=1.5),
            fxc(0.0, "ocean/break_crash"),
        ],
        "ocean_jet": [
            snd(0.0, "ocean_god.secondary", volume=1.1),
            fxc(0.0, "ocean/jet"),
        ],
        "settle": [
            snd(0.0, "ocean_god.ending", volume=1.0),
            fxc(0.0, "ocean/settle", repeat=spanning(SETTLE_SECONDS - 1.0, 1.2)),
        ],
        "end": [fxc(0.0, "ocean/settle")],
        **cascade_cues("ocean", "ocean_god"),
    }}


# ===============================================================================================================
# Gate of a Thousand Bubbles
# ===============================================================================================================

def _gate() -> dict[str, Effect]:
    return {
        "cast": {"emitters": [
            ahead(tex("mark"), 1, 1.3, 0.6, [[0, 0.4], [0.45, 1.0], [1, 1.2]], SOAP, spread=0, alpha=0.9,
                  spin=(180, 180)),
            ahead("spark", 20, 1.3, 0.55, [[0, 0.03], [0.5, 0.08], [1, 0]], RAINBOW, spread=26,
                  orbit=(0.55, 600)),
        ], "pulse": {"aberration": 0.25, "vignette": 0.15, "radius": 6, "duration": 0.4}},
        "portal_open": {"emitters": [
            sprite("ring", 0.4, [[0, 0.3], [1, 2.4]], RAINBOW, alpha=[[0, 0.9], [1, 0]], glow_power=2.0),
            sprite("spark", (0.3, 0.6), [[0, 0.1], [1, 0]], [[0, "#FFFFFF"], [1, CYAN]], count=10,
                   shape=ring_shape(1.0), speed=(1.0, 3.0), direction="outward", glow_power=2.2),
            sprite("bubble", (0.6, 1.0), [[0, 0.05], [0.3, 0.12], [1, 0.1]], "#EAF6FF", count=2, kind="bubble",
                   speed=(0.5, 1.5), direction="random", film=520),
        ]},
        "portal_charge": {"emitters": [
            inward("spark", 6, 2.4, 0.4, 0.08, [[0, "#FFFFFF"], [1, "#FF9FE0"]]),
        ]},
        "pattern_mark": {"emitters": [
            sprite(tex("mark"), 0.8, [[0, 1.0], [0.3, 3.0], [1, 3.2]], SOAP, alpha=[[0, 0], [0.3, 0.8], [1, 0]],
                   spin=(90, 90), glow_power=2.0),
            sprite("spark", (0.4, 0.8), [[0, 0.1], [1, 0]], RAINBOW, count=16, shape=ring_shape(3.0),
                   speed=(0.5, 1.5), direction=[0, 1, 0], glow_power=2.2),
        ]},
        "charge_gather": {"emitters": [
            inward(tex("orb"), 0, 10.0, 0.7, 0.18, SOAP, rate=50, duration=0.5),
            inward_streaks(4, 9.0, 0.7, RAINBOW, width=0.08, length=12),
        ], "distortions": [distortion("sphere", 3.0, [[0, 0.08], [0.5, 0.2], [1, 0.08]], 0.5, noise=0.4)]},
        "judgment_wave": {"emitters": [
            sprite(vtex("shock"), 0.8, [[0, 1.0], [1, 24.0]], RAINBOW, alpha=[[0, 1], [1, 0]], glow_power=2.4),
        ] + [
            sprite("ring", 0.7, [[0, 1.0], [1, 20.0 - 4.0 * index]], colour, alpha=[[0, 0.9], [1, 0]],
                   delay=0.08 * index, glow_power=2.0)
            for index, colour in enumerate(("#FF9FE0", "#FFE6A0", CYAN))
        ] + [
            sprite("spark", (0.5, 0.9), [[0, 0.16], [1, 0]], RAINBOW, count=70, shape=ring_shape(1.0),
                   speed=(14.0, 20.0), direction="outward", drag=1.5, glow_power=2.4),
            with_pop(sprite("bubble", (1.2, 2.0), [[0, 0.2], [0.2, 0.55], [1, 0.45]], "#EAF6FF", count=20,
                            kind="bubble", speed=(4.0, 10.0), direction="random", drag=1.6, film=560)),
        ], "flash": bloom_flash("#FFFFFF", "#FF9FE0", "#2A3A8E", 3.0, 14.0, 0.4, 2.8),
            "distortions": [distortion("ring_wave", [[0, 1.0], [1, 20.0]], [[0, 0.4], [1, 0]], 0.8, width=1.8)],
            "shake": {"strength": 0.6, "radius": 48, "duration": 1.0}},
        "judgment_bloom": {"emitters": [
            sprite("ring", 0.4, [[0, 0.3], [1, 2.6]], colour, alpha=[[0, 0.9], [1, 0]], glow_power=2.2,
                   delay=0.05 * index, shape=sphere(4.0))
            for index, colour in enumerate(("#FF9FE0", "#FFE6A0", CYAN, "#B49CFF"))
        ] + [
            bubbles(24, (2.0, 6.0), size=0.14, life=(0.8, 1.4), direction="random", spread=0, colour="#EAF6FF",
                    film=560),
        ]},
        "settle": {"emitters": [
            sprite("spark", (0.5, 1.0), [[0, 0.1], [1, 0]], RAINBOW, rate=16, duration=2.0, shape=sphere(8.0),
                   speed=(0.2, 0.6), direction=[0, -1, 0], spread=30, glow_power=2.2),
            with_pop(sprite("bubble", (1.6, 2.4), [[0, 0.05], [0.3, 0.14], [1, 0.1]], "#EAF6FF", kind="bubble",
                            rate=8, duration=2.0, shape=area(7.0), speed=(0.3, 0.8), direction="outward",
                            gravity=-0.3, film=520)),
        ]},
    }


def thousand_gate() -> Json:
    """Gate of a Thousand Bubbles - the Celestial Barrage, stage by stage (each portal's opening and each shot are
    played by the code and the shots' own profiles)."""
    return {"archetype": "ultimate", "palette": dict(GATE_PALETTE), "stages": {
        "cast": [fxc(0.0, "gate/cast"), snd(0.0, "thousand_gate.activation", volume=1.1)],
        "gate_pattern": [fxc(0.0, "gate/pattern_mark")],
        "gate_charge": [
            snd(0.0, "thousand_gate.charge", volume=1.3),
            fxc(0.0, "gate/charge_gather", repeat=spanning(CHARGE_SECONDS, 0.4)),
        ],
        "gate_judgment": [
            snd(0.0, "thousand_gate.impact", volume=1.5),
            fxc(0.0, "gate/judgment_wave"),
            fxc(0.15, "gate/judgment_bloom", repeat=(0.18, 4), quality="medium"),
            snd(0.2, "thousand_gate.secondary", volume=0.9, repeat=(0.25, 4)),
        ],
        "settle": [snd(0.0, "thousand_gate.ending", volume=1.0), fxc(0.0, "gate/settle")],
        "end": [fxc(0.0, "gate/settle")],
        **cascade_cues("gate", "thousand_gate"),
    }}


# ===============================================================================================================
# Heaven's Drop
# ===============================================================================================================

METEOR_SIZES = ("small", "medium", "large", "special")
"""The four meteor sizes (``UltimatePlanPayload`` size 0..3), each with its own impact."""


def _meteor_impact(size: int) -> Effect:
    """A meteor's landing, scaled to its size; the special one leaves a shimmering hazard."""
    scale = (0.6, 1.0, 1.7, 1.0)[size]
    effect: Effect = {"emitters": [
        sprite(tex("splash"), 0.6, [[0, 0.8 * scale], [0.5, 2.6 * scale], [1, 3.0 * scale]], SILVER_SKY,
               material="translucent", alpha=[[0, 0.85], [1, 0]]),
        sprite("ring", 0.45, [[0, 0.3], [1, 3.6 * scale]], CYAN, alpha=[[0, 0.9], [1, 0]], glow_power=2.0),
        droplet_spray(round(14 * scale), (4.0 * scale, 8.0 * scale), SEA, size=0.12, life=(0.6, 1.0),
                      direction=[0, 1, 0], spread=60, gravity=12.0),
        bubbles(round(10 * scale), (1.5, 4.0 * scale), size=0.12 * scale, life=(0.9, 1.6), direction="random",
                spread=0, colour="#E0F4FF", film=520),
    ]}
    if size >= 1:
        effect["emitters"].append(foam_clouds(round(4 * scale), FOAM, size=1.6 * scale, life=(1.2, 2.0),
                                              speed=(1.5, 3.5), shape=ring_shape(0.8), gravity=0.0, alpha=0.6))
    if size >= 2:
        effect["distortions"] = [distortion("ring_wave", [[0, 1.0], [1, 7.0 * scale]], [[0, 0.3], [1, 0]], 0.5,
                                            width=1.2)]
        effect["shake"] = {"strength": 0.3, "radius": 24, "duration": 0.5}
    if size == 3:
        effect["emitters"].append(sprite("spark", (0.6, 1.0), [[0, 0.12], [1, 0]], SOAP, rate=14, duration=1.5,
                                         shape=area(3.0), speed=(0.3, 0.9), direction="outward", glow_power=2.4))
    return effect


def _heaven() -> dict[str, Effect]:
    effects = {
        "cast": {"emitters": [
            sprite(tex("orb"), (1.0, 1.4), [[0, 0.3], [1, 0.1]], SILVER_SKY, rate=30, duration=0.6,
                   speed=(16.0, 22.0), direction=[0, 1, 0], spread=2, glow_power=2.4),
            sprite("ring", 0.6, [[0, 0.5], [1, 3.0]], CYAN, alpha=[[0, 0.8], [1, 0]], glow_power=2.0),
        ]},
        "dome_form": {"emitters": [
            sprite("ring", 1.0, [[0, 4.0], [1, 30.0 - 6.0 * index]], colour, alpha=[[0, 0], [0.3, 0.7], [1, 0]],
                   delay=0.15 * index, glow_power=2.0)
            for index, colour in enumerate((SKY, "#FF9FE0", "#FFE6A0"))
        ] + [
            sprite("soft", (2.0, 2.6), [[0, 6.0], [1, 12.0]], SILVER_SKY, count=8, material="translucent",
                   shape=sphere(14.0), alpha=[[0, 0], [0.3, 0.18], [1, 0]]),
            sprite("spark", (1.0, 1.6), [[0, 0.2], [1, 0]], SOAP, count=40, shape=sphere(18.0, True),
                   speed=(0.2, 0.8), direction="random", glow_power=2.2),
        ]},
        "align_light": {"emitters": [
            sprite(tex("orb"), 0.5, [[0, 0.2], [0.5, 0.8], [1, 0.5]], [[0, "#FFFFFF"], [1, SKY]],
                   alpha=[[0, 0], [0.4, 1], [1, 0.6]], glow_power=2.6),
            sprite("spark", (0.3, 0.5), [[0, 0.1], [1, 0]], "#FFFFFF", count=4, speed=(1.0, 2.0),
                   direction="random", glow_power=2.4),
        ]},
        "meteor_trail": {"emitters": [
            sprite("bubble", (0.8, 1.2), [[0, 0.1], [0.3, 0.25], [1, 0.2]], "#E0F4FF", count=1, kind="bubble",
                   shape=sphere(0.6, True), speed=(0.2, 0.6), direction="random", film=520),
            droplet_spray(2, (0.5, 1.5), SEA, size=0.1, life=(0.5, 0.8), direction="random", spread=0,
                          gravity=4.0, shape=sphere(0.5, True)),
        ]},
        "warning": {"emitters": [
            sprite(tex("ripple"), 0.6, [[0, 0.4], [1, 1.0]], [[0, "#FFFFFF"], [1, CYAN]],
                   alpha=[[0, 0.7], [1, 0]], glow_power=1.8),
            sprite("spark", (0.4, 0.7), [[0, 0.08], [1, 0]], SKY, count=2, shape=ring_shape(1.0),
                   speed=(0.5, 1.0), direction=[0, 1, 0], glow_power=2.2),
        ]},
        "divine_form": {"emitters": [
            inward_streaks(6, 20.0, 1.0, SILVER_SKY, width=0.25, length=16),
            inward(tex("orb"), 20, 16.0, 0.9, 0.4, SOAP),
            sprite(vtex("tilt_ring"), 0.6, [[0, 2.0], [1, 7.0]], SOAP, alpha=[[0, 0.8], [1, 0]],
                   spin=(-40, 40), glow_power=2.0),
        ]},
        "divine_launch": {"emitters": [
            sprite(vtex("shock"), 0.6, [[0, 6.0], [1, 18.0]], SOAP, alpha=[[0, 0.9], [1, 0]], glow_power=2.2),
            sprite("spark", (0.4, 0.8), [[0, 0.25], [1, 0]], SILVER_SKY, count=30, shape=sphere(5.0, True),
                   speed=(5.0, 10.0), direction="outward", drag=2.0, glow_power=2.4),
        ], "distortions": [distortion("ring_wave", [[0, 5.0], [1, 20.0]], [[0, 0.3], [1, 0]], 0.6, width=2.0)]},
        "divine_trail": {"emitters": [
            foam_clouds(2, [[0, "#FFFFFF"], [1, "#DDEBFF"]], size=3.0, life=(1.0, 1.6), speed=(0.5, 1.5),
                        direction="random", shape=sphere(2.0), gravity=0.0, alpha=0.5),
            sprite("bubble", (1.0, 1.5), [[0, 0.2], [0.3, 0.5], [1, 0.4]], "#E0F4FF", count=2, kind="bubble",
                   shape=sphere(2.0), speed=(0.3, 1.0), direction="random", film=520),
        ]},
        "divine_impact": {"emitters": [
            sprite(vtex("flare"), 0.4, [[0, 3.0], [0.25, 11.0], [1, 7.0]], [[0, "#FFFFFF"], [1, SKY]],
                   alpha=[[0, 0.9], [1, 0]], glow_power=3.2),
            sprite("bubble", 0.8, [[0, 2.0], [1, 26.0]], "#E0F4FF", kind="shell", alpha=[[0, 0.5], [1, 0]], film=560),
            sprite(vtex("shock"), 0.9, [[0, 2.0], [1, 30.0]], SOAP, alpha=[[0, 1], [1, 0]], glow_power=2.4),
            streak(14, (14.0, 20.0), SEA, life=(1.3, 1.8), width=0.4, length=22, direction="outward",
                   gravity=13.0, shape=area(3.0, 45.0)),
            bubbles(50, (4.0, 13.0), size=0.45, life=(2.0, 3.4), direction="random", spread=0, drag=1.8,
                    gravity=-0.6, colour="#E0F4FF", film=560),
            foam_clouds(24, FOAM, size=5.5, life=(2.8, 4.2), speed=(3.0, 8.0), shape=sphere(4.0), drag=1.2,
                        alpha=0.8),
        ], "flash": bloom_flash("#FFFFFF", SKY, "#2A5AA8", 5.0, 22.0, 0.55, 3.4),
            "distortions": [distortion("ring_wave", [[0, 2.0], [1, 30.0]], [[0, 0.45], [1, 0]], 0.9, width=2.2)],
            "shake": {"strength": 0.8, "radius": 56, "duration": 1.3},
            "pulse": {"aberration": 0.45, "vignette": 0.25, "radius": 48, "duration": 0.8}},
        "settle": {"emitters": [
            sprite(vtex("drop"), (0.8, 1.2), [[0, 0.1], [1, 0.06]], SEA, rate=40, duration=3.0,
                   material="translucent", shape=area(16.0, 5.0), speed=(0.5, 1.0), direction=[0, -1, 0],
                   gravity=9.0),
            foam_clouds(8, FOAM, size=2.0, life=(3.0, 4.0), speed=(0.1, 0.3), shape=area(10.0, 25.0), gravity=0.2,
                        alpha=0.5),
        ]},
    }
    for size, name in enumerate(METEOR_SIZES):
        effects[f"impact_{name}"] = _meteor_impact(size)
    return effects


def heavens_drop() -> Json:
    """Heaven's Drop - the Fall of a Thousand Heavens, stage by stage (the meteors' warnings, trails and landings
    are timed by the code from the plan payloads)."""
    return {"archetype": "ultimate", "palette": dict(HEAVEN_PALETTE), "stages": {
        "cast": [fxc(0.0, "heaven/cast"), snd(0.0, "heavens_drop.activation", volume=1.2)],
        "heaven_dome": [
            snd(0.0, "heavens_drop.formation", volume=1.4),
            fxc(0.0, "heaven/dome_form", repeat=spanning(DOME_SECONDS, 0.8)),
        ],
        "heaven_align": [snd(0.0, "heavens_drop.charge", volume=1.3), fxc(0.0, "heaven/align_light")],
        "heaven_wave": [fxc(0.0, "heaven/align_light")],
        "heaven_divine_form": [
            snd(0.0, "heavens_drop.charge", volume=1.5, pitch=0.8),
            fxc(0.0, "heaven/divine_form", repeat=spanning(DIVINE_FORM_SECONDS, 0.5)),
        ],
        "heaven_divine_fall": [snd(0.0, "heavens_drop.motion", volume=1.5, pitch=0.7),
                               fxc(0.0, "heaven/divine_launch")],
        "heaven_divine_impact": [
            snd(0.0, "heavens_drop.secondary", volume=1.6),
            fxc(0.0, "heaven/divine_impact"),
        ],
        "settle": [snd(0.0, "heavens_drop.ending", volume=1.0), fxc(0.0, "heaven/settle")],
        "end": [fxc(0.0, "heaven/settle")],
        **cascade_cues("heaven", "heavens_drop"),
    }}


# ===============================================================================================================
# Hands of the Abyss
# ===============================================================================================================

def _hands() -> dict[str, Effect]:
    return {
        "cast": {"emitters": [
            ahead(tex("void"), 1, 1.3, 0.5, [[0, 0.3], [0.45, 0.9], [1, 0.6]], INK, spread=0, alpha=0.8,
                  material="translucent", spin=(-150, -150)),
            ahead("spark", 14, 1.3, 0.5, [[0, 0.03], [0.5, 0.08], [1, 0]], ABYSS_GLOW, spread=24,
                  orbit=(0.45, -540)),
        ]},
        "pool": {"emitters": [
            with_pop(sprite("bubble", (0.8, 1.2), [[0, 0.05], [0.3, 0.14], [1, 0.1]], "#7A6AE0", count=3,
                            kind="bubble", shape=area(1.4), speed=(0.4, 1.0), direction="outward", film=640)),
            sprite(tex("ripple"), 0.8, [[0, 0.6], [1, 2.6]], ABYSS_GLOW, alpha=[[0, 0.55], [1, 0]],
                   glow_power=1.6),
        ]},
        "emerge": {"emitters": [
            streak(8, (6.0, 9.0), DARK_WATER, life=(0.8, 1.1), width=0.25, length=16, direction=[0, 1, 0],
                   spread=25, gravity=12.0, shape=ring_shape(0.9)),
            droplet_spray(26, (3.0, 7.0), DARK_WATER, size=0.13, life=(0.7, 1.1), direction=[0, 1, 0],
                          spread=50, gravity=12.0, shape=ring_shape(0.8)),
            foam_clouds(6, [[0, "#C8C0F0"], [1, "#6A5AA8"]], size=1.6, life=(1.2, 1.8), speed=(1.5, 3.0),
                        shape=ring_shape(0.8), gravity=0.0, alpha=0.6),
        ], "shake": {"strength": 0.2, "radius": 16, "duration": 0.35}},
        "drip": {"emitters": [
            sprite(vtex("drop"), (0.5, 0.8), [[0, 0.09], [1, 0.05]], DARK_WATER, count=2, material="translucent",
                   speed=(0.0, 0.4), direction="random", gravity=10.0, shape=sphere(0.4)),
            sprite("bubble", (0.8, 1.2), [[0, 0.04], [0.3, 0.1], [1, 0.08]], "#7A6AE0", count=1, kind="bubble",
                   speed=(0.3, 0.8), direction=[0, 1, 0], spread=30, film=640),
        ]},
        "slam": {"emitters": [
            sprite(tex("splash"), 0.6, [[0, 1.2], [0.5, 3.2], [1, 3.6]], DARK_WATER, count=2,
                   material="translucent", shape=ring_shape(0.8), alpha=[[0, 0.85], [1, 0]]),
            droplet_spray(30, (4.0, 9.0), DARK_WATER, size=0.14, life=(0.7, 1.1), direction=[0, 1, 0],
                          spread=70, gravity=12.0, shape=ring_shape(1.0)),
            sprite("ring", 0.4, [[0, 0.4], [1, 5.0]], MAGENTA, alpha=[[0, 0.8], [1, 0]], glow_power=2.0),
            foam_clouds(6, [[0, "#C8C0F0"], [1, "#6A5AA8"]], size=2.0, life=(1.2, 1.8), speed=(3.0, 5.0),
                        shape=ring_shape(1.0), gravity=0.0, alpha=0.6),
        ], "distortions": [distortion("ring_wave", [[0, 0.6], [1, 6.0]], [[0, 0.3], [1, 0]], 0.5, width=1.0)],
            "shake": {"strength": 0.35, "radius": 18, "duration": 0.45}},
        "throw": {"emitters": [
            droplet_spray(20, (6.0, 11.0), DARK_WATER, size=0.11, life=(0.6, 1.0), direction="aim", spread=35,
                          gravity=10.0),
            streak(4, (8.0, 12.0), DARK_WATER, life=0.5, width=0.15, length=12, direction="aim", spread=20,
                   gravity=8.0),
        ]},
        "break": {"emitters": [
            with_pop(sprite("bubble", (1.2, 1.8), [[0, 0.2], [0.2, 0.6], [1, 0.5]], "#7A6AE0", count=14,
                            kind="bubble", shape=sphere(1.5), speed=(1.0, 3.0), direction="random", drag=1.4,
                            film=640)),
            droplet_spray(24, (2.0, 6.0), DARK_WATER, size=0.12, life=(0.7, 1.1), direction="random", spread=0,
                          gravity=10.0, shape=sphere(1.5)),
            sprite(tex("void"), 0.9, [[0, 1.5], [1, 3.0]], INK, material="translucent",
                   alpha=[[0, 0.6], [1, 0]], spin=(-90, -90)),
        ]},
        "clutch_gather": {"emitters": [
            inward_streaks(6, 10.0, 0.8, ABYSS_GLOW, width=0.2, length=14),
            inward(tex("orb"), 14, 9.0, 0.8, 0.25, ABYSS_GLOW),
        ], "distortions": [distortion("sphere", 4.0, [[0, 0.1], [0.5, 0.25], [1, 0.1]], 0.8, noise=0.5)]},
        "crush_wave": {"emitters": [
            sprite(vtex("shock"), 0.8, [[0, 1.0], [1, 20.0]], ABYSS_GLOW, alpha=[[0, 1], [1, 0]], glow_power=2.4),
            sprite("ring", 0.7, [[0, 1.0], [1, 16.0]], "#7A8CFF", alpha=[[0, 0.9], [1, 0]], delay=0.08,
                   glow_power=2.0),
            with_pop(sprite("bubble", (1.4, 2.2), [[0, 0.2], [0.2, 0.7], [1, 0.6]], "#7A6AE0", count=26,
                            kind="bubble", shape=sphere(3.0), speed=(4.0, 10.0), direction="outward", drag=1.6,
                            film=640)),
            streak(14, (10.0, 16.0), DARK_WATER, life=(1.0, 1.4), width=0.35, length=20, direction="outward",
                   gravity=10.0, shape=ring_shape(1.0)),
            foam_clouds(20, [[0, "#C8C0F0"], [1, "#6A5AA8"]], size=3.6, life=(2.0, 3.2), speed=(8.0, 12.0),
                        shape=ring_shape(1.5), drag=1.8, gravity=0.0, alpha=0.7),
        ], "flash": bloom_flash("#F0C8FF", MAGENTA, "#0A0624", 3.0, 12.0, 0.4, 2.6),
            "distortions": [distortion("ring_wave", [[0, 1.0], [1, 20.0]], [[0, 0.45], [1, 0]], 0.8, width=2.0)],
            "shake": {"strength": 0.7, "radius": 40, "duration": 1.0}},
        "settle": {"emitters": [
            sprite("soft", (2.5, 3.5), [[0, 2.0], [1, 3.0]], [[0, "#4A3AC8"], [1, "#0A0624"]], count=4,
                   material="translucent", shape=area(4.0), alpha=[[0, 0], [0.3, 0.35], [1, 0]]),
            with_pop(sprite("bubble", (1.6, 2.4), [[0, 0.05], [0.3, 0.16], [1, 0.12]], "#7A6AE0", kind="bubble",
                            rate=10, duration=3.0, shape=area(7.0, 15.0), speed=(0.3, 0.8), direction="outward",
                            gravity=-0.3, film=640)),
            foam_clouds(8, [[0, "#C8C0F0"], [1, "#6A5AA8"]], size=1.8, life=(2.5, 3.5), speed=(0.1, 0.3),
                        shape=area(7.0, 25.0), gravity=0.2, alpha=0.5),
        ]},
    }


def abyss_hands() -> Json:
    """Hands of the Abyss - the Grasp of the Deep, stage by stage (each hand's emergence, drips, slams, throws and
    breaking are played by the code from the hands' own state)."""
    return {"archetype": "ultimate", "palette": dict(HANDS_PALETTE), "stages": {
        "cast": [fxc(0.0, "hands/cast"), snd(0.0, "abyss_hands.activation", volume=1.1)],
        "hands_mark": [snd(0.0, "abyss_hands.charge", volume=1.1)] + [
            fxc(0.0, "hands/pool", repeat=spanning(MARK_SECONDS, 0.3))],
        "hands_clutch": [
            snd(0.0, "abyss_hands.formation", volume=1.3, pitch=0.8),
            fxc(0.0, "hands/clutch_gather", repeat=(0.4, 4)),
        ],
        "hands_crush": [
            snd(0.0, "abyss_hands.secondary", volume=1.6),
            fxc(0.0, "hands/crush_wave"),
        ],
        "settle": [snd(0.0, "abyss_hands.ending", volume=1.0), fxc(0.0, "hands/settle")],
        "end": [fxc(0.0, "hands/settle")],
    }}


# ===============================================================================================================
# What the generator writes
# ===============================================================================================================

def _cascade(tone: Tone) -> dict[str, Effect]:
    """The cascade's bursts, launches and spill in one ability's colours."""
    return {"shatter_launch": shatter_launch(tone), "shatter_hit": shatter_hit(tone),
            "multiply_launch": multiply_launch(tone), "multiply_hit": multiply_hit(tone),
            "bloom_hit": bloom_hit(tone), "spill": spill(tone)}


def cascade_cues(group: str, ability: str) -> dict[str, list]:
    """The cascade stages' cues for one ability: its own bursts and its own voice."""
    return {
        "shatter_launch": [fxc(0.0, f"{group}/shatter_launch"), snd(0.0, f"{ability}.motion", volume=0.8,
                                                                     pitch=1.2)],
        "shatter_hit": [fxc(0.0, f"{group}/shatter_hit"), snd(0.0, f"{ability}.secondary", volume=0.9)],
        "multiply_launch": [fxc(0.0, f"{group}/multiply_launch"), snd(0.0, f"{ability}.motion", volume=0.5,
                                                                       pitch=1.5)],
        "multiply_hit": [fxc(0.0, f"{group}/multiply_hit"), snd(0.0, f"{ability}.secondary", volume=0.6,
                                                                 pitch=1.3)],
        "bloom_hit": [fxc(0.0, f"{group}/bloom_hit"), snd(0.0, f"{ability}.secondary", volume=0.3, pitch=1.7)],
        "spill": [fxc(0.0, f"{group}/spill"), snd(0.0, f"{ability}.ending", volume=0.6, pitch=1.2)],
    }


def expansion_effects() -> dict[str, Effect]:
    """The four abilities' effects by name under ``fx/ultimate`` (``<group>/<name>``)."""
    effects: dict[str, Effect] = {}
    for group, build in (("ocean", _ocean), ("gate", _gate), ("heaven", _heaven), ("hands", _hands)):
        for name, effect in build().items():
            effects[f"{group}/{name}"] = effect
    for group, tone in (("ocean", OCEAN_TONE), ("gate", GATE_TONE), ("heaven", HEAVEN_TONE)):
        for name, effect in _cascade(tone).items():
            effects[f"{group}/{name}"] = effect
    return effects


def expansion_profiles() -> dict[str, Json]:
    """The four abilities' stage profiles by id under ``vfx/projectile/ultimate``."""
    return {"ocean_god": ocean_god(), "thousand_gate": thousand_gate(), "heavens_drop": heavens_drop(),
            "abyss_hands": abyss_hands()}


CODE_SPAWNED = {
    "ocean/crest_spray": 6, "ocean/wake": 3, "gate/portal_open": 14, "gate/portal_charge": 6,
    "heaven/align_light": 6, "heaven/meteor_trail": 3, "heaven/warning": 4, "heaven/divine_trail": 4,
    "hands/pool": 4, "hands/drip": 3, "hands/emerge": 40, "hands/slam": 40, "hands/throw": 24, "hands/break": 40,
    "heaven/impact_small": 24, "heaven/impact_medium": 40, "heaven/impact_large": 64, "heaven/impact_special": 52,
}
"""Effects the client's code spawns itself (along shapes, per portal, per meteor, per hand), with the most particles
each may make: the frequent ones stay tiny."""
