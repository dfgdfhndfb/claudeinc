"""The summoner sets' BubbleFX effects (``assets/bubblegun/fx/summoner/``): an aura per set, growing with the
set's rank, and the shared shield, summon, hat and crystal bubbles, and pop. Colours of the shared effects are
near white: the game tints them with the wearer's set colour."""

from __future__ import annotations

from .palette import Tier


def _hex(colour: tuple[int, int, int], alpha: int = 255) -> str:
    return "#{:02X}{:02X}{:02X}{:02X}".format(alpha, *colour)


def aura(tier: Tier) -> dict:
    """A set's aura: haze strongest at the body fading outwards, circling bubbles of many sizes that pop with a
    splash and are replaced, rising sparks and a soft glow; everything stronger with the rank."""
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

SHIELD = {
    "emitters": [{
        "count": 1,
        "particle": {
            "type": "shell", "lifetime": 0.45, "size": [[0, 2.2], [1, 2.6]],
            "alpha": [[0, 0], [0.08, 1], [1, 0]], "color": "#FFFFFF", "thickness": 420, "follow": True,
        },
    }, {
        "count": [10, 14],
        "shape": {"type": "sphere", "radius": 1.15, "surface": True},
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
}

HAT_BUBBLES = {
    "emitters": [{
        "mode": "stream",
        "rate": 5,
        "shape": {"type": "sphere", "radius": 0.2},
        "particle": {
            "type": "bubble", "lifetime": [1.2, 2.2], "size": [[0, 0], [0.2, 0.035], [1, 0.05]],
            "alpha": [[0, 0], [0.15, 1], [0.8, 1], [1, 0]], "color": "#FFFFFF", "thickness": 300,
            "speed": [0.04, 0.12], "direction": [0, 1, 0], "spread": 20, "turbulence": 0.15, "follow": True,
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
    effects.update({"pop": POP, "shield": SHIELD, "summon": SUMMON, "hat_bubbles": HAT_BUBBLES,
                    "inclusion_bubbles": INCLUSION_BUBBLES})
    return effects
