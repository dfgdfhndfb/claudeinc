"""The five summoner sets' palettes: dark metal, a trim metal, mother of pearl, and the set's accent colour that
runs in its channels and crystals. Restrained on purpose: the accent is the only strong colour."""

from __future__ import annotations

from dataclasses import dataclass

RGB = tuple[int, int, int]


@dataclass(frozen=True)
class Tier:
    """One set's look; ``rank`` 0 (first set) to 4 (best) decides how rich its models are."""

    id: str
    rank: int
    metal: RGB
    metal_light: RGB
    trim: RGB
    pearl: RGB
    suit: RGB
    accent: RGB
    accent_hot: RGB
    accent_deep: RGB
    bubble_tint: int
    film: float

    @property
    def glowing_inclusions(self) -> bool:
        """Whether the crystals growing from its plates glow (the two best sets)."""
        return self.rank >= 3


TIERS: tuple[Tier, ...] = (
    Tier("foam", 0, metal=(62, 70, 86), metal_light=(150, 162, 182), trim=(188, 196, 208), pearl=(206, 214, 226),
         suit=(30, 34, 44), accent=(120, 192, 232), accent_hot=(226, 246, 255), accent_deep=(40, 92, 134),
         bubble_tint=0x3078B8E0, film=360.0),
    Tier("jelly", 1, metal=(54, 62, 58), metal_light=(140, 154, 142), trim=(180, 140, 88), pearl=(198, 226, 210),
         suit=(26, 32, 30), accent=(64, 214, 150), accent_hot=(212, 255, 232), accent_deep=(20, 98, 66),
         bubble_tint=0x4446D28C, film=400.0),
    Tier("pearl", 2, metal=(84, 92, 110), metal_light=(198, 206, 222), trim=(222, 226, 236), pearl=(238, 240, 246),
         suit=(34, 38, 52), accent=(96, 190, 246), accent_hot=(222, 244, 255), accent_deep=(24, 80, 152),
         bubble_tint=0x3A6EC8F0, film=420.0),
    Tier("rainbow", 3, metal=(52, 46, 66), metal_light=(152, 140, 178), trim=(216, 186, 208), pearl=(242, 230, 244),
         suit=(30, 24, 40), accent=(226, 118, 238), accent_hot=(255, 228, 255), accent_deep=(100, 40, 142),
         bubble_tint=0x40DC78E6, film=460.0),
    Tier("bubble_king", 4, metal=(30, 28, 38), metal_light=(116, 106, 128), trim=(234, 186, 94),
         pearl=(248, 238, 222), suit=(20, 18, 28), accent=(255, 182, 72), accent_hot=(255, 246, 214),
         accent_deep=(146, 72, 20), bubble_tint=0x48FFB43C, film=500.0),
)
