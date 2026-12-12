"""The summoner sets' BubbleFX effects (``assets/bubblegun/fx/summoner/``):

* an aura per set (``aura_<set>``), growing with the set's rank: haze, circling bubbles that pop, rising sparks,
  glow; the Overload's crackles with plasma and bursting bubbles;
* a field for the two best sets (``field_<set>``, round the chest): the Sentinel's living fortress of hexagonal
  cells, the Primordial's three layers (a glassy outer field, a storm of plasma and crystal glints, a blinding
  core warping the air);
* the shared shields (``shield``, and ``shield_fortress`` with hexagonal cells for the two best sets), the summon
  burst, the helm orb's bubbles, the chest singularity of the Overload and up, the Overload's plasma vents, the
  crystals' bubbles and the pop.

Colours of the shared effects are near white: the game tints them with the wearer's set colour."""

from __future__ import annotations

from .palette import Tier


def _hex(colour: tuple[int, int, int], alpha: int = 255) -> str:
    return "#{:02X}{:02X}{:02X}{:02X}".format(alpha, *colour)


def aura(tier: Tier) -> dict:
    """A set's aura: haze strongest at the body fading outwards, circling bubbles of many sizes that pop with a
    splash and are replaced, rising sparks and a soft glow; everything stronger with the rank. The Overload's
    sparks are a crackling plasma and its bubbles burst on their own."""
    r = tier.rank
    emitters = [{
        "mode": "stream",
        "rate": round(0.8 + 0.9 * r, 2),
        "shape": {"type": "sphere", "radius": 0.5},
        "particle": {
            "type": "bubble",
            "lifetime": [3.0, 4.5],
            "size": [[0, 0], [0.12, 0.12 + 0.02 * r], [0.85, 0.2 + 0.03 * r], [1, 0.24 + 0.03 * r]],
            "alpha": [[0, 0], [0.1, 1], [0.92, 1], [1, 0]],
            "color": _hex(tuple(min(255, c // 2 + 128) for c in tier.accent)),
            "thickness": tier.film,
            "shimmer": 1.0 + 0.1 * r,
            "orbit": {"radius": round(0.95 + 0.08 * r, 2), "speed": 50 + 10 * r},
            "follow": True,
            "speed": [0.04, 0.2],
            "direction": [0, 1, 0],
            "spread": 30,
            "turbulence": 0.25,
            "on_death": "summoner/pop",
        },
    }]
    if r == 2:
        emitters.append({
            "mode": "stream",
            "rate": 6,
            "shape": {"type": "entity", "radius": 0.2},
            "particle": {
                "type": "bubble", "lifetime": [0.3, 0.7], "size": [[0, 0.03], [1, 0.09]],
                "alpha": [[0, 1], [0.85, 1], [1, 0]], "color": _hex(tier.accent_hot), "thickness": tier.film,
                "speed": [0.1, 0.4], "direction": "random", "turbulence": 0.8, "follow": True,
                "on_death": "summoner/pop",
            },
        })
    if r >= 1:
        emitters.append({
            "mode": "stream",
            "rate": 2 + 3 * r,
            "shape": {"type": "entity", "radius": 0.12},
            "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.3 + 0.2 * r,
                "lifetime": [0.6, 1.1],
                "size": [[0, 0.1], [1, 0]],
                "color": [[0, _hex(tier.accent_hot)], [1, _hex(tier.accent)]],
                "speed": [0.1, 0.35], "direction": [0, 1, 0], "spread": 35, "drag": 1, "follow": True,
                "spin": [-120, 120],
            },
        })
    emitters.append({
        "mode": "stream",
        "rate": 1.5,
        "particle": {
            "type": "sprite", "texture": "soft", "material": "emissive", "glow": 1.0 + 0.25 * r,
            "lifetime": 1.4,
            "size": [[0, 1.7], [0.5, 2.1], [1, 1.7]],
            "color": _hex(tier.accent),
            "alpha": [[0, 0], [0.5, 0.05 + 0.04 * r], [1, 0]],
            "follow": True,
        },
    })
    return {
        "emitters": emitters,
        "distortions": [{
            "shape": "cylinder", "radius": round(0.7 + 0.08 * r, 2), "strength": round(0.02 + 0.02 * r, 3),
            "width": 2.1, "duration": 2, "noise": round(0.45 + 0.1 * r, 2), "follow": True, "loop": True,
        }],
    }




def field(tier: Tier) -> dict | None:
    """The field round the chest of the two best sets, or None for the others."""
    if tier.rank == 3:
        return {
            "emitters": [{
                "mode": "stream", "rate": 0.55,
                "particle": {
                    "type": "shell", "pattern": "hex", "lifetime": 2.2, "size": [[0, 2.3], [1, 2.45]],
                    "alpha": [[0, 0], [0.3, 0.3], [0.7, 0.3], [1, 0]], "color": _hex(tier.accent),
                    "thickness": tier.film, "follow": True,
                },
            }, {
                "mode": "stream", "rate": 4,
                "shape": {"type": "sphere", "radius": 1.2, "surface": True},
                "particle": {
                    "type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.4,
                    "lifetime": [0.5, 0.9], "size": [[0, 0.08], [1, 0]], "color": _hex(tier.accent_hot),
                    "speed": [0.05, 0.2], "direction": [0, 1, 0], "spread": 20, "follow": True,
                },
            }],
        }
    if tier.rank == 4:
        return {
            "emitters": [{
                # The outer field: a glassy bubble round the whole body.
                "mode": "stream", "rate": 0.5,
                "particle": {
                    "type": "shell", "lifetime": 2.6, "size": [[0, 2.7], [1, 2.95]],
                    "alpha": [[0, 0], [0.35, 0.22], [0.7, 0.22], [1, 0]], "color": "#FFFFFF",
                    "thickness": tier.film, "follow": True,
                },
            }, {
                # The storm: plasma and crystal glints whirling round the body.
                "mode": "stream", "rate": 22,
                "shape": {"type": "sphere", "radius": 0.3},
                "particle": {
                    "type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.8,
                    "lifetime": [0.6, 1.2], "size": [[0, 0.12], [0.5, 0.09], [1, 0]],
                    "color": [[0, _hex(tier.accent_hot)], [1, _hex(tier.accent)]],
                    "orbit": {"radius": 1.15, "speed": 260}, "follow": True, "spin": [-300, 300],
                    "speed": [0.1, 0.5], "direction": [0, 1, 0], "spread": 60, "turbulence": 0.6,
                },
            }, {
                "mode": "stream", "rate": 5,
                "shape": {"type": "sphere", "radius": 0.3},
                "particle": {
                    "type": "bubble", "lifetime": [0.8, 1.4], "size": [[0, 0.05], [1, 0.1]],
                    "alpha": [[0, 1], [0.85, 1], [1, 0]], "thickness": tier.film,
                    "orbit": {"radius": 1.45, "speed": -160}, "follow": True, "on_death": "summoner/pop",
                },
            }],
            "flash": {"color": [[0, _hex(tier.accent_hot, 0x90)], [0.5, _hex(tier.accent, 0xB0)],
                                [1, _hex(tier.accent_hot, 0x90)]],
                      "size": [[0, 0.5], [0.5, 0.7], [1, 0.5]], "glow": 2.2, "duration": 1.6, "follow": True,
                      "loop": True},
            "distortions": [{
                "shape": "sphere", "radius": 1.5, "strength": 0.035, "width": 0.5, "duration": 2, "noise": 0.7,
                "follow": True, "loop": True,
            }],
        }
    return None


POP = {
    "emitters": [{
        "shape": {"type": "sphere", "radius": 0.05, "surface": True},
        "count": [4, 6],
        "particle": {
            "type": "sprite", "texture": "droplet", "material": "translucent",
            "lifetime": [0.3, 0.5], "size": [[0, 0.07], [1, 0.02]], "color": "#E8F6FF",
            "alpha": [[0, 0.9], [1, 0]], "speed": [0.8, 1.8], "direction": "outward", "gravity": 7, "drag": 1.5,
        },
    }],
    "distortions": [{"shape": "ring_wave", "radius": [[0, 0.05], [1, 0.45]], "strength": [[0, 0.1], [1, 0]],
                     "width": 0.15, "duration": 0.2}],
}


def _shield(pattern: str, size: float) -> dict:
    """A shield of soap film flashing round the wearer, rippling from where the blow struck."""
    return {
        "emitters": [{
            "count": 1,
            "particle": {
                "type": "shell", "pattern": pattern, "lifetime": 0.5, "size": [[0, size], [1, size + 0.4]],
                "alpha": [[0, 0], [0.08, 1], [1, 0]], "color": "#FFFFFF", "thickness": 420, "follow": True,
            },
        }, {
            "count": [10, 14],
            "shape": {"type": "sphere", "radius": size / 2.0, "surface": True},
            "particle": {
                "type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.8,
                "lifetime": [0.2, 0.35], "size": [[0, 0.12], [1, 0]], "color": "#FFFFFF",
                "speed": [0.5, 1.5], "direction": "outward", "drag": 3, "follow": True,
            },
        }],
        "distortions": [{"shape": "ring_wave", "radius": [[0, 0.4], [1, 2.4]], "strength": [[0, 0.18], [1, 0]],
                         "width": 0.5, "duration": 0.35, "follow": True}],
        "pulse": {"aberration": 0.25, "vignette": 0.0, "radius": 6, "duration": 0.25},
    }


SUMMON = {
    "emitters": [{
        "count": [14, 20],
        "shape": {"type": "sphere", "radius": 0.1},
        "particle": {
            "type": "bubble", "lifetime": [0.7, 1.3], "size": [[0, 0.06], [0.25, 0.16], [1, 0.12]],
            "alpha": [[0, 1], [0.85, 1], [1, 0]], "speed": [1.2, 2.6], "direction": "outward", "drag": 2.5,
            "gravity": -0.8, "turbulence": 0.8, "on_death": "summoner/pop",
        },
    }, {
        "count": 16,
        "particle": {
            "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2,
            "lifetime": [0.25, 0.45], "size": [[0, 0.2], [1, 0]], "color": "#FFFFFF",
            "speed": [3, 6], "direction": "random", "drag": 4,
        },
    }],
    "flash": {"color": [[0, "#FFFFFFFF"], [1, "#00FFFFFF"]], "size": [[0, 0.6], [0.3, 1.6], [1, 2.0]],
              "glow": 2, "duration": 0.3},
    "fov": {"amount": 3, "radius": 8, "duration": 0.35},
    "pulse": {"aberration": 0.3, "vignette": 0.0, "radius": 8, "duration": 0.3},
}

HELM_ORB = {
    "emitters": [{
        "mode": "stream",
        "rate": 3,
        "shape": {"type": "sphere", "radius": 0.04},
        "particle": {
            "type": "bubble", "lifetime": [0.9, 1.6], "size": [[0, 0], [0.2, 0.025], [1, 0.04]],
            "alpha": [[0, 0], [0.15, 1], [0.8, 1], [1, 0]], "color": "#FFFFFF", "thickness": 300,
            "speed": [0.08, 0.18], "direction": [0, 1, 0], "spread": 25, "turbulence": 0.2,
        },
    }],
}

SINGULARITY = {
    "emitters": [{
        "mode": "stream",
        "rate": 14,
        "shape": {"type": "sphere", "radius": 0.02},
        "particle": {
            "type": "sprite", "texture": "spark", "material": "emissive", "glow": 1.6,
            "lifetime": [0.25, 0.45], "size": [[0, 0.04], [1, 0.0]], "color": "#FFFFFF",
            "orbit": {"radius": 0.17, "speed": 540}, "follow": True,
        },
    }],
    "distortions": [{
        "shape": "sphere", "radius": 0.22, "strength": 0.3, "duration": 1.5, "noise": 0.6, "follow": True,
        "loop": True,
    }],
}

PLASMA_VENT = {
    "emitters": [{
        "mode": "stream",
        "rate": 9,
        "particle": {
            "type": "sprite", "texture": "soft", "material": "emissive", "glow": 1.6,
            "lifetime": [0.35, 0.6], "size": [[0, 0.1], [1, 0.32]], "color": "#FFFFFF",
            "alpha": [[0, 0.8], [1, 0]], "speed": [0.6, 1.2], "direction": [0, 1, 0], "spread": 30, "drag": 2.5,
            "turbulence": 0.6,
        },
    }, {
        "mode": "stream",
        "rate": 6,
        "particle": {
            "type": "sprite", "texture": "spark", "material": "emissive", "glow": 2,
            "lifetime": [0.2, 0.4], "size": [[0, 0.07], [1, 0]], "color": "#FFFFFF",
            "speed": [1.0, 2.0], "direction": [0, 1, 0], "spread": 45, "drag": 3,
        },
    }],
}

INCLUSION_BUBBLES = {
    "emitters": [{
        "mode": "stream",
        "rate": 0.35,
        "particle": {
            "type": "bubble", "lifetime": [1.5, 2.5], "size": [[0, 0.02], [0.3, 0.06], [1, 0.07]],
            "alpha": [[0, 1], [0.9, 1], [1, 0]], "color": "#FFFFFF", "speed": [0.15, 0.3],
            "direction": [0, 1, 0], "spread": 25, "turbulence": 0.3, "on_death": "summoner/pop",
        },
    }],
}


def all_effects(tiers: tuple[Tier, ...]) -> dict[str, dict]:
    """Every effect file by its name under ``fx/summoner/``."""
    effects = {f"aura_{tier.id}": aura(tier) for tier in tiers}
    for tier in tiers:
        tier_field = field(tier)
        if tier_field is not None:
            effects[f"field_{tier.id}"] = tier_field
    effects.update({"pop": POP, "shield": _shield("plain", 2.2), "shield_fortress": _shield("hex", 2.5),
                    "summon": SUMMON, "helm_orb": HELM_ORB, "singularity": SINGULARITY,
                    "plasma_vent": PLASMA_VENT, "inclusion_bubbles": INCLUSION_BUBBLES})
    return effects
