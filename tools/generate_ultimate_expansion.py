#!/usr/bin/env python3
"""Data of the four expansion ultimates (Java: ``ultimate/core/UltimateKind``, ``ultimate/item/UltimateItems``).

Writes the sigils' recipes (late game: each needs a sovereign core and a nether star) and merges the ultimates'
names, descriptions and the messages of unsealing into the language files (other keys untouched).

Usage:
    python3 tools/generate_ultimate_expansion.py [--resources DIR] [--check]
"""

from __future__ import annotations

import argparse
import json
import sys
from dataclasses import dataclass
from pathlib import Path

MOD_ID = "bubblegun"
DEFAULT_RESOURCES = Path("src/main/resources")
SOVEREIGN = f"{MOD_ID}:sovereign_core"
STAR = "minecraft:nether_star"


@dataclass(frozen=True)
class Ultimate:
    """One expansion ultimate: its id, its sigil's recipe and its texts."""

    id: str
    ring: str
    accent: str
    heart: str
    en: dict[str, str]
    ru: dict[str, str]


ULTIMATES: tuple[Ultimate, ...] = (
    Ultimate(
        "ocean_god", "minecraft:nautilus_shell", "minecraft:prismarine_crystals", "minecraft:heart_of_the_sea",
        en={
            "sigil": "Sigil of the Ocean God",
            "name": "OCEAN GOD",
            "subtitle": "WRATH OF THE ENDLESS TIDE",
            "description": "Call a fragment of the ancient ocean over the ground before you. Held in a gate of "
                           "water, it breaks into a colossal wave that sweeps everything in its path and crashes.",
            "mechanic1": "The wave hurts and sweeps foes as it rolls; heavy bodies are pushed less",
            "mechanic2": "The crash: an arch of water, a shock wave and jets bursting from the ground",
            "mechanic3": "Leaves foam that slows and stings, puddles and pools of soap solution",
            "visual": "A ring of water glyphs, a gate of held ocean, a crest with whirlpools and foam lines.",
        },
        ru={
            "sigil": "Сигил Бога океана",
            "name": "БОГ ОКЕАНА",
            "subtitle": "ГНЕВ БЕСКОНЕЧНОГО ПРИЛИВА",
            "description": "Призови осколок древнего океана над землёй перед собой. Удерживаемый водяными "
                           "вратами, он обрушивается колоссальной волной, сметающей всё на пути.",
            "mechanic1": "Волна ранит и сносит врагов на ходу; тяжёлых — слабее",
            "mechanic2": "Обрушение: водяная арка, ударная волна и столбы воды из земли",
            "mechanic3": "Оставляет жгучую пену, замедляющую врагов, лужи и пруды мыльного раствора",
            "visual": "Круг водяных знаков, врата удерживаемого океана, гребень с водоворотами и пеной.",
        },
    ),
    Ultimate(
        "thousand_gate", "minecraft:ender_pearl", "minecraft:amethyst_shard", "minecraft:ender_eye",
        en={
            "sigil": "Sigil of the Thousand Gate",
            "name": "GATE OF A THOUSAND BUBBLES",
            "subtitle": "THE CELESTIAL BARRAGE",
            "description": "Open portal after portal around you and over your foes, and loose an arsenal of "
                           "hundreds of bubble weapons in five patterns, ending in a synchronized judgment.",
            "mechanic1": "Six weapons: lances, prismatic orbs, abyssal spheres, foam bombs, homing and cluster "
                         "bubbles",
            "mechanic2": "Single target, barrage, spiral, rain, then the Thousand Bubble Judgment",
            "mechanic3": "Shots seek foes in range, retarget when theirs falls, never chase forever",
            "visual": "Ringed portals with rainbow membranes opening in waves, formations, coloured blasts.",
        },
        ru={
            "sigil": "Сигил Врат тысячи пузырей",
            "name": "ВРАТА ТЫСЯЧИ ПУЗЫРЕЙ",
            "subtitle": "НЕБЕСНЫЙ ШКВАЛ",
            "description": "Открой портал за порталом вокруг себя и над врагами и выпусти арсенал из сотен "
                           "пузырьковых снарядов в пяти режимах — до синхронного финального залпа.",
            "mechanic1": "Шесть снарядов: копья, призматические сферы, сферы бездны, пенные бомбы, "
                         "самонаводящиеся и кассетные пузыри",
            "mechanic2": "Одна цель, шквал, спираль, дождь, затем Суд Тысячи Пузырей",
            "mechanic3": "Снаряды ищут врагов в радиусе и меняют цель, если их цель пала",
            "visual": "Кольчатые порталы с радужными мембранами, раскрытие волнами, формации, цветные взрывы.",
        },
    ),
    Ultimate(
        "heavens_drop", "minecraft:phantom_membrane", "minecraft:glowstone_dust", "minecraft:end_crystal",
        en={
            "sigil": "Sigil of Heaven's Drop",
            "name": "HEAVEN'S DROP",
            "subtitle": "THE FALL OF A THOUSAND HEAVENS",
            "description": "Raise a heavenly dome over the battlefield. Water meteors gather in it and fall in "
                           "waves, until the dome pours what is left of itself into one divine meteor.",
            "mechanic1": "Small, medium, large and rainbow chain meteors, in waves, each marked before it lands",
            "mechanic2": "Large strikes can be dodged; rainbow ones leave dangerous zones",
            "mechanic3": "The divine meteor: a vast spherical wave that floods the area with soap",
            "visual": "A clear dome of water with rainbow rings, glowing cores with long trails.",
        },
        ru={
            "sigil": "Сигил Небесного падения",
            "name": "НЕБЕСНОЕ ПАДЕНИЕ",
            "subtitle": "ПАДЕНИЕ ТЫСЯЧИ НЕБЕС",
            "description": "Возведи над полем боя небесный купол. В нём собираются водяные метеориты и падают "
                           "волнами, пока купол не соберёт остаток силы в один божественный метеорит.",
            "mechanic1": "Малые, средние, крупные и радужные цепные метеориты, волнами; место удара видно заранее",
            "mechanic2": "От крупных ударов можно увернуться; радужные оставляют опасные зоны",
            "mechanic3": "Божественный метеорит: огромная сферическая волна и потоп из мыла",
            "visual": "Прозрачный водяной купол, радужные кольца, светящиеся ядра с длинными следами.",
        },
    ),
    Ultimate(
        "abyss_hands", "minecraft:echo_shard", "minecraft:ink_sac", "minecraft:sculk_catalyst",
        en={
            "sigil": "Sigil of the Abyssal Hands",
            "name": "HANDS OF THE ABYSS",
            "subtitle": "THE GRASP OF THE DEEP",
            "description": "Call giant hands of liquid, foam and dark energy up from the ground under your foes. "
                           "They grab, lift, slam and throw them, then clutch together in one final blow.",
            "mechanic1": "Grip, twin grasp, rising hand, crushing hands and a cage of hands",
            "mechanic2": "Hold, lift, slam, throw, knock foes together; players and bosses are held briefly",
            "mechanic3": "The hands can be broken; a foe let go cannot be grabbed again at once",
            "visual": "Dark circles, liquid fingers, layered translucent hands, a closing clutch of foam.",
        },
        ru={
            "sigil": "Сигил Рук бездны",
            "name": "РУКИ БЕЗДНЫ",
            "subtitle": "ХВАТКА ГЛУБИН",
            "description": "Призови из земли под врагами гигантские руки из жидкости, пены и тёмной энергии. "
                           "Они хватают, поднимают, швыряют и раздавливают, а затем смыкаются в финальном ударе.",
            "mechanic1": "Хватка, двойной захват, поднимающая рука, сдавливающие руки и клетка из рук",
            "mechanic2": "Удержание, подъём, удар о землю, бросок, столкновение врагов; игроков и боссов — "
                         "недолго",
            "mechanic3": "Руки можно разбить; отпущенного врага нельзя сразу схватить снова",
            "visual": "Тёмные круги, водяные пальцы, полупрозрачные слоистые руки, пенный финальный захват.",
        },
    ),
)

COMMON = {
    "en_us": {
        "ultimate.bubblegun.sealed": "%s is sealed: break its sigil to unseal it",
        "ultimate.bubblegun.unsealed": "Unsealed: %s",
        "ultimate.bubblegun.screen.sealed": "SEALED",
        "ultimate.bubblegun.screen.sealed_hint": "Craft and break its sigil to unseal it",
        "item.bubblegun.ultimate_sigil.tooltip": "Use to unseal this ultimate and make it yours",
    },
    "ru_ru": {
        "ultimate.bubblegun.sealed": "%s запечатана: разбей её сигил, чтобы открыть",
        "ultimate.bubblegun.unsealed": "Открыта ульта: %s",
        "ultimate.bubblegun.screen.sealed": "ЗАПЕЧАТАНО",
        "ultimate.bubblegun.screen.sealed_hint": "Скрафти и разбей её сигил, чтобы открыть",
        "item.bubblegun.ultimate_sigil.tooltip": "Используй, чтобы открыть эту ульту и выбрать её",
    },
}

def recipe(ultimate: Ultimate) -> dict:
    """A sigil's recipe: a sovereign core and a nether star round the ultimate's heart."""
    return {
        "type": "minecraft:crafting_shaped",
        "category": "misc",
        "pattern": ["RNR", "ASA", "RHR"],
        "key": {
            "R": {"item": ultimate.ring},
            "A": {"item": ultimate.accent},
            "N": {"item": STAR},
            "S": {"item": SOVEREIGN},
            "H": {"item": ultimate.heart},
        },
        "result": {"id": f"{MOD_ID}:{ultimate.id}_sigil", "count": 1},
    }


def translations() -> dict[str, dict[str, str]]:
    """Every name, by language file."""
    out = {language: dict(names) for language, names in COMMON.items()}
    for ultimate in ULTIMATES:
        for language, texts in (("en_us", ultimate.en), ("ru_ru", ultimate.ru)):
            for field, text in texts.items():
                if field != "sigil":
                    out[language][f"ultimate.{MOD_ID}.{ultimate.id}.{field}"] = text
            out[language][f"ultimate.{MOD_ID}.{ultimate.id}.title"] = f"{texts['name']} — {texts['subtitle']}"
            out[language][f"item.{MOD_ID}.{ultimate.id}_sigil"] = texts["sigil"]
    return out


def dump(value: dict) -> str:
    """JSON as the mod's resources are written: two-space indents, UTF-8 text, a final newline."""
    return json.dumps(value, indent=2, ensure_ascii=False) + "\n"


def planned(resources: Path) -> dict[Path, str]:
    """Every file's wanted contents."""
    out = {resources / f"data/{MOD_ID}/recipe/{u.id}_sigil.json": dump(recipe(u)) for u in ULTIMATES}
    for language, names in translations().items():
        target = resources / f"assets/{MOD_ID}/lang/{language}.json"
        try:
            lang = json.loads(target.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError) as error:
            raise SystemExit(f"cannot read {target}: {error}") from error
        lang.update(names)
        out[target] = dump(lang)
    return out


def main() -> int:
    """Writes the files, or with ``--check`` reports any that are out of date."""
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES)
    parser.add_argument("--check", action="store_true", help="only check that the files are up to date")
    args = parser.parse_args()
    stale = []
    for path, text in planned(args.resources).items():
        if path.exists() and path.read_text(encoding="utf-8") == text:
            continue
        stale.append(path)
        if not args.check:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
    if args.check and stale:
        for path in stale:
            print(f"out of date: {path}")
        return 1
    print(f"{'checked' if args.check else 'wrote'} expansion ultimate data ({len(stale)} changed)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
