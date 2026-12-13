"""Each weapon's animation signature: what only it does, on top of its category's mechanics."""

from __future__ import annotations

from collections.abc import Callable

from .clips import Clip
from .kit import Built
from .roster import Weapon

Signature = Callable[[Weapon, Built, dict[str, Clip]], None]

SIGNATURES: dict[str, Signature] = {}


def signature(weapon_id: str) -> Signature:
    """The signature of a weapon.

    :raises KeyError: if the weapon has none
    """
    try:
        return SIGNATURES[weapon_id]
    except KeyError:
        raise KeyError(f"no animation signature for {weapon_id}") from None


def _bubblewood_bow(weapon: Weapon, built: Built, clips: dict[str, Clip]) -> None:
    """Bubbles rise through the grip's window and the tip bubbles shiver as the string is loosed."""
    from .clips import IDLE_LENGTH_DEFAULT, wave, pulse
    for index in range(3):
        clips["idle"].pos(f"orb_grip_{index}", wave(IDLE_LENGTH_DEFAULT, 2.0, (0.0, 0.35, 0.0), phase=index * 2.1))
    for tip in ("orb_tip_top", "orb_tip_bottom"):
        clips["fire_charged"].scale(tip, pulse(0.0, 0.06, 0.4, 1.35))


SIGNATURES["bubblewood_bow"] = _bubblewood_bow
