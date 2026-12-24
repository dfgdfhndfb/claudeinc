"""Every weapon's model builder, by id, gathered from the category modules."""

from __future__ import annotations

from collections.abc import Callable

from . import bows, crossbows, pistols, rifles, snipers
from .kit import Built
from .palette import WeaponPalette

BUILDERS: dict[str, Callable[[WeaponPalette], Built]] = {
    **bows.BUILDERS, **crossbows.BUILDERS, **pistols.BUILDERS, **rifles.BUILDERS, **snipers.BUILDERS,
}


def builder(weapon_id: str) -> Callable[[WeaponPalette], Built]:
    """The builder of a weapon's model.

    :raises KeyError: if no category module builds it
    """
    try:
        return BUILDERS[weapon_id]
    except KeyError:
        raise KeyError(f"no model builder for {weapon_id}") from None
