#!/usr/bin/env python3
"""Generate the data files of the ranger class: the damage type and its tags, item tags, the crafting recipes of
all fifty-one weapons, the 31 kinds of ammunition (in packs), the six armour sets and the new materials, the
advancements that unlock each recipe once the player gets its key material, the flat item models of the
ammunition, materials and armour (the weapons' models come from tools/ranger_weapons), and the English and Russian
translations (merged into the existing language files, other keys untouched).

Usage:
    python3 tools/generate_ranger_data.py [--resources DIR]
"""

from __future__ import annotations

import argparse
import json
import sys
from dataclasses import dataclass
from pathlib import Path

MOD_ID = "bubblegun"
DEFAULT_RESOURCES = Path("src/main/resources")


def mod(name: str) -> str:
    """A namespaced id of this mod."""
    return f"{MOD_ID}:{name}"


def mc(name: str) -> str:
    """A namespaced vanilla id."""
    return f"minecraft:{name}"


@dataclass(frozen=True)
class Recipe:
    """A shaped recipe.

    Attributes:
        result: item id (without the namespace).
        pattern: the crafting grid rows.
        key: pattern symbol -> item id (namespaced), or '#tag' for an item tag.
        unlock: item id (namespaced) whose pickup unlocks the recipe.
        count: how many it makes.
        category: recipe book category.
    """

    result: str
    pattern: tuple[str, ...]
    key: dict[str, str]
    unlock: str
    count: int = 1
    category: str = "equipment"

    def validate(self) -> None:
        """Raise ValueError if the pattern and the key do not match each other."""
        if not 1 <= len(self.pattern) <= 3 or any(not 1 <= len(row) <= 3 for row in self.pattern):
            raise ValueError(f"{self.result}: the pattern must fit a 3x3 grid")
        if len({len(row) for row in self.pattern}) != 1:
            raise ValueError(f"{self.result}: all pattern rows must have the same width")
        used = {symbol for row in self.pattern for symbol in row if symbol != " "}
        if used != set(self.key):
            raise ValueError(f"{self.result}: pattern symbols {sorted(used)} do not match key {sorted(self.key)}")
        if not 1 <= self.count <= 64:
            raise ValueError(f"{self.result}: count {self.count} out of 1..64")


# ------------------------------------------------------------------------------------------------ Materials.

C, F, A, P = mod("bubble_crystal"), mod("dense_foam"), mod("amber_essence"), mod("pearl_fragment")
R, G, D = mod("rainbow_dust"), mod("abyssal_gel"), mod("celestial_droplet")
CHAIN, SCALE, THREAD = mod("abyssal_chain"), mod("dragon_scale"), mod("celestial_thread")
HYDRA, CHRONO, SOVEREIGN = mod("hydra_essence"), mod("chrono_fragment"), mod("sovereign_core")
FROST, FANG, PHANTOM, SINGULARITY = mod("frost_core"), mod("serpent_fang"), mod("phantom_essence"), \
    mod("bubble_singularity_core")

#: The frame of every weapon of a stage, 1..5.
FRAMES = {1: mc("iron_ingot"), 2: mc("gold_ingot"), 3: mc("diamond"), 4: CHAIN, 5: mc("netherite_ingot")}

#: Crafting shapes by category: M main material, K key part, F stage frame, S string, T tripwire hook.
SHAPES = {
    "bow": ((" MS", "KFS", " MS"), {"S": mc("string")}),
    "crossbow": (("MKM", "STS", " F "), {"S": mc("string"), "T": mc("tripwire_hook")}),
    "pistol": (("FFK", " M "), {}),
    "rifle": (("FFK", "MMF", "M  "), {}),
    "sniper": (("  K", "MFM", "F  "), {}),
}


@dataclass(frozen=True)
class Weapon:
    """One ranger weapon: its id, category, stage, crafting parts and texts.

    Attributes:
        id: item id.
        category: bow, crossbow, pistol, rifle or sniper.
        stage: progression stage 1..5 (as in RangerRoster).
        main: the main material.
        key: the key part.
        en: English name, role and special.
        ru: Russian name, role and special.
    """

    id: str
    category: str
    stage: int
    main: str
    key: str
    en: tuple[str, str, str]
    ru: tuple[str, str, str]

    def recipe(self) -> Recipe:
        """The weapon's recipe, from its category's shape."""
        pattern, fixed = SHAPES[self.category]
        key = dict(fixed)
        key.update({"M": self.main, "K": self.key, "F": FRAMES[self.stage]})
        used = {symbol for row in pattern for symbol in row if symbol != " "}
        key = {symbol: item for symbol, item in key.items() if symbol in used}
        unlock = next((item for item in (self.key, self.main, FRAMES[self.stage]) if item.startswith(MOD_ID)),
                      self.key)
        return Recipe(self.id, pattern, key, unlock)


W = Weapon
WEAPONS: tuple[Weapon, ...] = (
    # Bows.
    W("bubblewood_bow", "bow", 1, mc("stick"), C,
      ("Bubblewood Bow", "Starter bow: a steady draw, soap inlays.", "Hits leave a soap mark: marked foes take more ranged damage."),
      ("Лук из пузырчатого дерева", "Первый лук: ровное натяжение, мыльные вставки.", "Попадание оставляет мыльную метку: по отмеченным урон выше.")),
    W("serpent_longbow", "bow", 1, F, mc("prismarine_shard"),
      ("Serpent Longbow", "A long serpent bow with a slow, strong draw.", "A full draw makes the arrow bend towards the nearest foe."),
      ("Змеиный длинный лук", "Длинный лук-змея: медленное, сильное натяжение.", "При полном натяжении стрела доворачивает к ближайшему врагу.")),
    W("rainbow_recurve", "bow", 2, mc("stick"), P,
      ("Rainbow Recurve", "An iridescent recurve with rainbow strings.", "A full draw splits the arrow into five rainbow shots."),
      ("Радужный рекурсивный лук", "Переливающийся лук с радужными нитями.", "Полностью натянутая стрела делится на пять радужных снарядов.")),
    W("frostfoam_bow", "bow", 2, mc("stick"), FROST,
      ("Frostfoam Bow", "Ice crystals and frozen bubbles.", "Hits leave a frost zone that slows everything inside."),
      ("Морозно-пенный лук", "Ледяные кристаллы и замёрзшие пузырьки.", "Попадание оставляет морозную зону, замедляющую всех внутри.")),
    W("ember_bubble_bow", "bow", 3, mc("blaze_rod"), A,
      ("Ember Bubble Bow", "Chambers of molten foam, a glowing string.", "Arrows burst into burning bubbles that set foes alight."),
      ("Огненный пузырьковый лук", "Камеры с раскалённой пеной, светящаяся тетива.", "Стрелы лопаются огненной вспышкой и поджигают врагов.")),
    W("hydra_splitter", "bow", 3, mc("prismarine_shard"), R,
      ("Hydra Splitter", "Three energy limbs around a core.", "Looses three arrows that curve in to meet at the target."),
      ("Гидра-разделитель", "Три энергетические ветви вокруг ядра.", "Выпускает три стрелы, сходящиеся у цели по дугам.")),
    W("abyssal_eclipse_bow", "bow", 4, G, mc("echo_shard"),
      ("Abyssal Eclipse Bow", "Dark violet and black metal, turquoise light.", "Hits tear a rift that pulls foes in and cuts them."),
      ("Лук затмения Бездны", "Тёмно-фиолетовый корпус, чёрный металл, бирюзовый свет.", "Попадание открывает разрыв: тянет врагов и режет их.")),
    W("celestial_starbow", "bow", 4, mc("end_rod"), D,
      ("Celestial Starbow", "White and gold, with floating star crystals.", "A full draw leaves a star trail and calls three stars down on the target."),
      ("Небесный звёздный лук", "Бело-золотой, с парящими звёздными кристаллами.", "Полный заряд: звёздный след и три звезды с неба на цель.")),
    W("draconic_annihilator", "bow", 5, SCALE, mc("dragon_breath"),
      ("Draconic Annihilator", "A dragon's head over a red-gold core.", "A full draw looses a dragon bolt: pierces, burns, explodes. Special: three at once."),
      ("Драконий аннигилятор", "Драконья голова над красно-золотым ядром.", "Полный заряд — драконий снаряд: пробивает, жжёт, взрывается. Особая: три сразу.")),
    W("bubble_singularity_bow", "bow", 5, THREAD, SINGULARITY,
      ("Bubble Singularity", "Rings of energy round a rainbow heart.", "A full draw makes a singularity that pulls foes in, then bursts. Special: at once."),
      ("Пузырьковая сингулярность", "Кольца энергии вокруг радужной сердцевины.", "Полный заряд создаёт сингулярность: притягивает и взрывается. Особая: сразу.")),
    W("divine_tidebreaker", "bow", 5, SOVEREIGN, mc("heart_of_the_sea"),
      ("Divine Tidebreaker", "The Ocean's Wrath: limbs of living water round an abyssal vortex.", "The draw grows through five stages and looses a tide arrow, a prismatic tide that bursts in bubbles, an abyssal pierce, or at full draw the Tidebreaker Spear and its Oceanic Cataclysm. Special at full draw: the Leviathan Tide, a sea dragon of water."),
      ("Божественный Волнолом", "Гнев океана: плечи из живой воды вокруг бездонного вихря.", "Натяжение проходит пять стадий: приливная стрела, призматический прилив с пузырями, бездонное пронзание, а на полном заряде — Копьё Волнолома и Океанский катаклизм. Особая атака на полном натяжении: Прилив Левиафана — морской дракон из воды.")),
    # Crossbows.
    W("foam_repeater", "crossbow", 1, F, C,
      ("Foam Repeater", "Compact, with a bubble magazine.", "Six foam bolts in quick succession; burst mode."),
      ("Пенный повторитель", "Компактный, с пузырьковым магазином.", "Шесть пенных болтов подряд; режим очереди.")),
    W("twinshot_crossbow", "crossbow", 1, mc("stick"), mc("copper_ingot"),
      ("Twinshot Crossbow", "Two rails, two mechanisms.", "Fires its two bolts in turn, or both at once."),
      ("Двузарядный арбалет", "Две направляющие, два механизма.", "Стреляет двумя болтами по очереди или одновременно.")),
    W("hydra_crossbow", "crossbow", 2, P, mc("prismarine_crystals"),
      ("Hydra Crossbow", "Three rails crowned with hydra heads.", "Spread mode: three bolts along different paths."),
      ("Арбалет гидры", "Три направляющие с головами гидры.", "Режим разброса: три болта по разным траекториям.")),
    W("bubble_harpoon", "crossbow", 2, mc("stick"), mc("lead"),
      ("Bubble Harpoon", "A reinforced launcher on an energy line.", "Reels small foes in, or pulls you to the wall it strikes."),
      ("Пузырьковый гарпун", "Усиленный гарпун на энергетическом тросе.", "Подтягивает мелких врагов к вам или вас — к стене.")),
    W("frostbite_launcher", "crossbow", 3, mc("blue_ice"), FROST,
      ("Frostbite Launcher", "Silver with icy mechanisms.", "Ice bolts burst in a frost blast that slows hard."),
      ("Морозный метатель", "Серебристый, с ледяными механизмами.", "Ледяные болты взрываются морозом и сильно замедляют.")),
    W("explosive_foam_crossbow", "crossbow", 3, mc("gunpowder"), A,
      ("Explosive Foam Crossbow", "A thick rail and a chamber of unstable foam.", "Sticky foam that bursts after a moment; explosive mode bursts at once. Never breaks blocks."),
      ("Взрывной пенный арбалет", "Толстая направляющая и камера нестабильной пены.", "Липкая пена взрывается с задержкой; взрывной режим — сразу. Блоки не ломает.")),
    W("chain_reaper", "crossbow", 4, mc("chain"), G,
      ("Chain Reaper", "Dark chain segments and violet energy.", "Chains of energy leap from the hit to three more foes."),
      ("Цепной жнец", "Цепные сегменты, тёмный металл, фиолетовая энергия.", "От попадания цепи бьют ещё трёх ближайших врагов.")),
    W("phantom_bolt", "crossbow", 4, mc("phantom_membrane"), PHANTOM,
      ("Phantom Bolt", "A see-through crossbow with glowing parts.", "Bolts pass through five foes, a little weaker each time."),
      ("Призрачный болт", "Полупрозрачный арбалет со светящимися деталями.", "Болт проходит сквозь пять врагов, чуть слабея с каждым.")),
    W("bubble_beast_launcher", "crossbow", 5, HYDRA, mc("slime_block"),
      ("Bubble Beast Launcher", "A living bubble chamber full of eyes.", "Launches a bubble beast that hunts for six seconds, then bursts into foam."),
      ("Пусковик пузырьковых зверей", "Живая пузырьковая камера с глазками.", "Выпускает пузырькового зверя: гонится 6 секунд и взрывается пеной.")),
    W("draconic_cataclysm", "crossbow", 5, SCALE, SOVEREIGN,
      ("Draconic Cataclysm", "A massive draconic engine with a glowing core.", "A huge bolt that splits into eight after the hit. Special: three at once."),
      ("Драконий катаклизм", "Массивная драконья конструкция со светящимся ядром.", "Огромный болт делится на восемь после попадания. Особая: три сразу.")),
    # Pistols.
    W("soapshot", "pistol", 1, mc("copper_ingot"), C,
      ("Soapshot", "A compact pistol with a soap chamber.", "Quick soap rounds, twelve to a magazine."),
      ("Мыльный выстрел", "Компактный пистолет с камерой раствора.", "Быстрые мыльные пули, двенадцать в магазине.")),
    W("bubble_revolver", "pistol", 1, F, C,
      ("Bubble Revolver", "A turning cylinder of six bubble chambers.", "With basic rounds each chamber fires its own bubble: plain, bouncing, sticky, explosive, frost, electric."),
      ("Пузырьковый револьвер", "Вращающийся барабан на шесть пузырьковых камор.", "С обычными патронами каждая камора — свой пузырь: обычный, отскок, липкий, взрывной, ледяной, электрический.")),
    W("double_trouble", "pistol", 2, mc("copper_ingot"), A,
      ("Double Trouble", "Two chambers, orange and blue.", "Two heavy shots from two barrels, then a reload."),
      ("Двойная беда", "Две камеры: оранжевая и голубая.", "Два мощных выстрела из двух стволов, затем перезарядка.")),
    W("foamstorm", "pistol", 2, P, F,
      ("Foamstorm", "A small body with a big bubble chamber.", "Bursts of four foam rounds, or full auto."),
      ("Пенный шторм", "Маленький корпус, большая пузырьковая камера.", "Очереди по четыре пенных снаряда или автомат.")),
    W("venom_popper", "pistol", 3, mc("fermented_spider_eye"), FANG,
      ("Venom Popper", "Green and violet, with a strange nozzle.", "Bubbles burst into venom clouds."),
      ("Ядовитый хлопушник", "Зелёно-фиолетовый, со странным наконечником.", "Пузыри лопаются ядовитыми облаками.")),
    W("magma_pop", "pistol", 3, A, mc("magma_cream"),
      ("Magma Pop", "A red-hot chamber with glowing vents.", "Molten bubbles burst in fire and set foes alight."),
      ("Магма-хлопок", "Раскалённая камера и светящиеся вентиляции.", "Раскалённые пузыри взрываются огнём и поджигают.")),
    W("portal_pistol", "pistol", 4, G, mc("ender_eye"),
      ("Portal Pistol", "Two spinning rings round an energy core.", "Hits open a portal that fires a second shot at the nearest foe."),
      ("Портальный пистолет", "Два вращающихся кольца вокруг энергоядра.", "Попадание открывает портал, из него — второй выстрел в ближайшего врага.")),
    W("jellyfish_blaster", "pistol", 4, D, mc("glow_ink_sac"),
      ("Jellyfish Blaster", "A see-through dome with moving tentacles.", "Electric bubbles leap to two more foes and shock them."),
      ("Медузий бластер", "Прозрачный купол с подвижными щупальцами.", "Электрические пузыри перескакивают ещё на двух врагов и бьют током.")),
    W("mimic_maw", "pistol", 5, G, HYDRA,
      ("Mimic Maw", "A living pistol with a mouth and many eyes.", "Every fifth shot is a bubble mimic that pounces on the nearest foe."),
      ("Пасть мимика", "Живой пистолет с пастью и глазами.", "Каждый пятый выстрел — пузырьковый мимик, бросающийся на ближайшего врага.")),
    W("sovereign_handcannon", "pistol", 5, mc("gold_block"), SOVEREIGN,
      ("Sovereign Handcannon", "Royal gold, deep blue and a rainbow core.", "A charged shot makes a giant bubble that gives off four pulses. Special: at once."),
      ("Ручная пушка Владыки", "Королевское золото, тёмно-синий, радужное ядро.", "Заряженный выстрел — гигантский пузырь с четырьмя импульсами. Особая: сразу.")),
    # Rifles.
    W("bubble_carbine", "rifle", 1, mc("copper_ingot"), C,
      ("Bubble Carbine", "A compact carbine with a bubble magazine.", "Steady automatic fire, thirty rounds."),
      ("Пузырьковый карабин", "Компактный карабин с пузырьковым магазином.", "Стабильный автоматический огонь, тридцать патронов.")),
    W("foamstorm_ar", "rifle", 1, mc("copper_ingot"), F,
      ("Foamstorm AR", "A long body with vents and a clear magazine.", "High rate of fire, bursts or full auto."),
      ("Штурмовая «Пенный шторм»", "Длинный корпус, вентиляция, прозрачный магазин.", "Высокая скорострельность: очередь или автомат.")),
    W("serpent_assault_rifle", "rifle", 2, mc("copper_ingot"), FANG,
      ("Serpent Assault Rifle", "Curved scales round a turquoise core.", "Hits stack soap venom on a foe, up to five times."),
      ("Змеиная штурмовая винтовка", "Изогнутая чешуя вокруг бирюзового ядра.", "Попадания накапливают мыльный яд на враге, до пяти раз.")),
    W("frostline", "rifle", 2, mc("copper_ingot"), FROST,
      ("Frostline", "White and blue, with frost chambers.", "Hits in a row slow a foe more and more, up to Slowness IV."),
      ("Линия мороза", "Бело-голубая, с морозными камерами.", "Серия попаданий всё сильнее замедляет врага, до Замедления IV.")),
    W("emberstorm", "rifle", 3, mc("blaze_rod"), A,
      ("Emberstorm", "Red and gold with a red-hot chamber.", "Rounds burn; every sixth hit on a foe bursts into fire."),
      ("Огненный шторм", "Красно-золотая, с раскалённой камерой.", "Пули поджигают; каждое шестое попадание по врагу — огненный всплеск.")),
    W("tri_bubble_rifle", "rifle", 3, P, R,
      ("Tri-Bubble Rifle", "Three chambers you can tell apart.", "Modes: one big bubble, a burst, or a fan of five."),
      ("Трёхпузырьковая винтовка", "Три различимые камеры.", "Режимы: большой пузырь, очередь или веер из пяти.")),
    W("arc_jelly_rifle", "rifle", 4, mc("lightning_rod"), D,
      ("Arc Jelly Rifle", "A pulsing chamber and moving arcs.", "Every hit chains lightning to two more foes."),
      ("Дуговая медузья винтовка", "Пульсирующая камера и подвижные разрядники.", "Каждое попадание бьёт разрядом ещё двух врагов.")),
    W("hivebreaker", "rifle", 4, G, mc("honeycomb"),
      ("Hivebreaker", "A segmented magazine and insect parts.", "Every eighth shot releases a bubble bee that hunts foes."),
      ("Разрушитель ульев", "Сегментированный магазин и насекомые детали.", "Каждый восьмой выстрел выпускает пузырьковую пчелу-охотницу.")),
    W("draconic_assault", "rifle", 5, mc("blaze_rod"), SCALE,
      ("Draconic Assault", "Dark metal, dragon scales and an energy core.", "Hits charge the energy gauge; special when full: six seconds of burning, harder rounds."),
      ("Драконий штурм", "Тёмный металл, драконья чешуя, энергоядро.", "Попадания копят энергию; особая при полной шкале — 6 секунд огненных усиленных пуль.")),
    W("chaotic_bubble_rifle", "rifle", 5, CHRONO, SINGULARITY,
      ("Chaotic Bubble Rifle", "Dark violet with rainbow channels and floating parts.", "Every shot rolls chaos: a volley, a blast, lightning or a critter. Special: chaos surge."),
      ("Хаотическая пузырьковая винтовка", "Тёмно-фиолетовая, радужные каналы, парящие детали.", "Каждый выстрел — случайный хаос: залп, взрыв, молния или существо. Особая: всплеск хаоса.")),
    # Sniper rifles.
    W("pearlshot", "sniper", 1, C, mc("spyglass"),
      ("Pearlshot", "A long rifle with pearl inlays and a simple scope.", "Accurate single shots that pierce."),
      ("Жемчужный выстрел", "Длинная винтовка с жемчугом и простой оптикой.", "Точные одиночные выстрелы с пробитием.")),
    W("frostbite_sniper", "sniper", 1, mc("packed_ice"), mc("spyglass"),
      ("Frostbite Sniper", "A frosted body and a crystal scope.", "Hits burst in an ice blast."),
      ("Морозная снайперская", "Заиндевелый корпус и кристаллический прицел.", "Попадание вызывает ледяной взрыв.")),
    W("venom_longshot", "sniper", 2, FANG, mc("spyglass"),
      ("Venom Longshot", "Green and violet with a living scope.", "A long venom mark: the foe takes more damage."),
      ("Ядовитый дальнобой", "Зелёно-фиолетовая, с живым прицелом.", "Долгая ядовитая метка: враг получает больше урона.")),
    W("bubble_rail", "sniper", 2, mc("redstone_block"), mc("spyglass"),
      ("Bubble Rail", "A long energy channel with floating rings.", "Charge for a second and a half: a rail bubble pierces everything in line."),
      ("Пузырьковый рельсотрон", "Длинный энергоканал с парящими кольцами.", "Заряд полторы секунды: рельсовый пузырь пробивает всех на линии.")),
    W("portal_piercer", "sniper", 3, P, mc("ender_eye"),
      ("Portal Piercer", "Twin scopes and portal rings.", "The round dives into a portal and comes out behind its target."),
      ("Портальный пронзатель", "Двойная оптика и портальные кольца.", "Снаряд уходит в портал и выходит у цели за спиной.")),
    W("celestial_longbow_rifle", "sniper", 3, R, mc("spyglass"),
      ("Celestial Longbow Rifle", "Bow limbs on a white-gold rifle.", "A full charge fires a star round with a starfall."),
      ("Небесная винтовка-лук", "Плечи лука на бело-золотой винтовке.", "Полный заряд — звёздный снаряд со звездопадом.")),
    W("abyssal_executioner", "sniper", 4, G, mc("spyglass"),
      ("Abyssal Executioner", "Dark silver, violet, massive.", "Hits cut space around the target; charged shots cut wider."),
      ("Палач Бездны", "Тёмное серебро, фиолетовый, массивная.", "Попадание разрезает пространство вокруг цели; заряженный — шире.")),
    W("draconic_obliterator", "sniper", 4, mc("magma_block"), mc("blaze_rod"),
      ("Draconic Obliterator", "A huge rifle with a dragon's head.", "A burning energy round that pierces three. Special: a lance through everything."),
      ("Драконий истребитель", "Огромная винтовка с драконьей головой.", "Огненный энергоснаряд пробивает троих. Особая: копьё сквозь всех.")),
    W("timebreaker", "sniper", 5, mc("clock"), CHRONO,
      ("Timebreaker", "Deep blue with golden time rings.", "Hits leave a time mark: two seconds later part of the hit strikes again."),
      ("Разрушитель времени", "Тёмно-синяя, с золотыми кольцами времени.", "Попадание ставит метку времени: через 2 секунды часть урона повторяется.")),
    W("bubble_singularity_cannon", "sniper", 5, SOVEREIGN, SINGULARITY,
      ("Bubble Singularity Cannon", "Floating bubble cores and a huge scope.", "A full charge opens a singularity: a vortex, a pull, a rainbow blast. Special: at once."),
      ("Пушка пузырьковой сингулярности", "Парящие пузырьковые ядра и огромная оптика.", "Полный заряд — сингулярность: воронка, притяжение, радужный взрыв. Особая: сразу.")),
)

# ------------------------------------------------------------------------------------------------- Ammunition.

BASE_AMMO_TAG = "#" + mod("ranger/base_ammo")


@dataclass(frozen=True)
class Ammo:
    """One kind of ammunition: id, recipe material and texts (name, description) in both languages."""

    id: str
    material: str
    count: int
    en: tuple[str, str]
    ru: tuple[str, str]
    base_recipe: tuple[tuple[str, ...], dict[str, str]] | None = None

    def recipe(self) -> Recipe:
        """A basic round's own recipe, or a special charge's: eight basic rounds round one material."""
        if self.base_recipe is not None:
            pattern, key = self.base_recipe
            return Recipe(self.id, pattern, key, self.material, self.count, "misc")
        return Recipe(self.id, ("BBB", "BMB", "BBB"), {"B": BASE_AMMO_TAG, "M": self.material},
                      self.material if self.material.startswith(MOD_ID) else mod("standard_bubble_ammo"),
                      self.count, "misc")


AMMO: tuple[Ammo, ...] = (
    Ammo("foam_arrow", C, 16, ("Foam Arrow", "Basic arrow for bows."), ("Пенная стрела", "Обычная стрела для луков."),
         (("I", "S", "C"), {"I": mc("flint"), "S": mc("stick"), "C": C})),
    Ammo("reinforced_bolt", C, 16, ("Reinforced Bolt", "Basic bolt for crossbows."),
         ("Усиленный болт", "Обычный болт для арбалетов."),
         (("N", "S", "C"), {"N": mc("iron_nugget"), "S": mc("stick"), "C": C})),
    Ammo("standard_bubble_ammo", C, 24, ("Standard Bubble Ammo", "Basic rounds for pistols and rifles."),
         ("Стандартные пузырьковые патроны", "Обычные патроны для пистолетов и винтовок."),
         (("KCK",), {"K": mc("copper_ingot"), "C": C})),
    Ammo("dense_pearl_round", C, 16, ("Dense Pearl Round", "Basic rounds for sniper rifles."),
         ("Плотный жемчужный патрон", "Обычный патрон для снайперских винтовок."),
         (("N", "C", "N"), {"N": mc("iron_nugget"), "C": C})),
    Ammo("frost_bubble_ammo", mc("packed_ice"), 8, ("Frost Bubble", "Slows, leaves an icy trail, bursts in frost."),
         ("Морозный пузырь", "Замедляет, оставляет ледяной след, взрывается морозом.")),
    Ammo("ember_bubble_ammo", mc("blaze_powder"), 8, ("Ember Bubble", "Sets foes alight in a burst of fire."),
         ("Огненный пузырь", "Поджигает врагов огненным всплеском.")),
    Ammo("venom_bubble_ammo", FANG, 8, ("Venom Bubble", "Soap venom and a poison trail."),
         ("Ядовитый пузырь", "Мыльный яд и ядовитый след.")),
    Ammo("electric_bubble_ammo", mc("copper_ingot"), 8, ("Electric Bubble", "Shocks, and leaps to one more foe."),
         ("Электрический пузырь", "Бьёт током и перескакивает на ещё одного врага.")),
    Ammo("abyssal_ammo", G, 8, ("Abyssal Projectile", "A violet trail and a small rift."),
         ("Снаряд Бездны", "Фиолетовый след и маленький разрыв.")),
    Ammo("celestial_ammo", D, 16, ("Celestial Projectile", "A star trail; more critical hits."),
         ("Небесный снаряд", "Звёздный след; больше критических попаданий.")),
    Ammo("bouncing_bubble_ammo", mc("slime_ball"), 8, ("Bouncing Bubble", "Ricochets off walls three times."),
         ("Прыгучий пузырь", "Трижды рикошетит от стен.")),
    Ammo("piercing_bubble_ammo", mc("prismarine_shard"), 8, ("Piercing Bubble", "Passes through three more foes."),
         ("Пробивной пузырь", "Проходит ещё сквозь трёх врагов.")),
    Ammo("splitter_bubble_ammo", mc("quartz"), 8, ("Splitter Bubble", "Splits into three on a hit."),
         ("Делящийся пузырь", "При попадании делится на три.")),
    Ammo("homing_bubble_ammo", mc("compass"), 8, ("Homing Bubble", "Seeks out its target."),
         ("Самонаводящийся пузырь", "Сам находит цель.")),
    Ammo("explosive_bubble_ammo", mc("gunpowder"), 8, ("Explosive Bubble", "Bursts on impact; never breaks blocks."),
         ("Взрывной пузырь", "Взрывается при попадании; блоки не ломает.")),
    Ammo("sticky_bubble_ammo", mc("honey_bottle"), 8, ("Sticky Bubble", "Sticks to its target and pops a second later."),
         ("Липкий пузырь", "Прилипает к цели и лопается через секунду.")),
    Ammo("gravity_bubble_ammo", mc("ender_pearl"), 8, ("Gravity Bubble", "Pulls foes in for a second."),
         ("Гравитационный пузырь", "Секунду притягивает врагов.")),
    Ammo("rainbow_ammo", R, 8, ("Rainbow Projectile", "Cycles frost, fire, venom and lightning, shot by shot."),
         ("Радужный снаряд", "По очереди: лёд, огонь, яд, молния.")),
    Ammo("phantom_ammo", PHANTOM, 16, ("Phantom Projectile", "Passes through four foes and thin walls."),
         ("Призрачный снаряд", "Проходит сквозь четырёх врагов и тонкие стены.")),
    Ammo("chain_lightning_ammo", mc("lightning_rod"), 8, ("Chain Lightning Bubble", "Lightning leaps to three more foes."),
         ("Пузырь цепной молнии", "Молния перескакивает ещё на трёх врагов.")),
    Ammo("bubble_bee_ammo", mc("honeycomb"), 8, ("Bubble Bee", "Releases a little bubble bee that hunts."),
         ("Пузырьковая пчела", "Выпускает маленькую пчелу-охотницу.")),
    Ammo("jellyfish_ammo", mc("glow_ink_sac"), 8, ("Jellyfish Projectile", "Turns into a jellyfish that stings for three seconds."),
         ("Медузий снаряд", "Превращается в медузку, жалящую три секунды.")),
    Ammo("foam_hound_ammo", mc("bone"), 8, ("Foam Hound", "A foam dog that chases, leaps and bursts into a soap cloud."),
         ("Пенный пёс", "Пёс из пены: гонится, прыгает и взрывается мыльным облаком.")),
    Ammo("hydra_burst_ammo", HYDRA, 16, ("Hydra Burst", "Splits into three homing hydra heads."),
         ("Взрыв гидры", "Делится на три самонаводящиеся головы гидры.")),
    Ammo("bubbleception_ammo", P, 8, ("Bubbleception Ammo", "A bubble with a shot inside: when it pops, the shot flies on."),
         ("Пузырь в пузыре", "Пузырь со снарядом внутри: лопнув, выпускает второй.")),
    Ammo("gunshot_bubble_ammo", mc("fire_charge"), 8, ("Gunshot Bubble", "Bursts into four mini bubbles that finish foes off."),
         ("Стреляющий пузырь", "Выпускает четыре мини-пузыря, которые добивают врагов.")),
    Ammo("soapworm_ammo", F, 8, ("Soapworm", "A soap worm that crawls along the ground and bites."),
         ("Мыльный червь", "Мыльный червь ползёт по земле и кусает.")),
    Ammo("recursive_bubble_ammo", A, 8, ("Recursive Bubble", "Splits in two, and again: up to seven bubbles."),
         ("Рекурсивный пузырь", "Делится надвое, потом ещё раз: до семи пузырей.")),
    Ammo("bubble_barrage_ammo", mc("firework_rocket"), 8, ("Bubble Barrage", "One shot becomes a volley of eight bubbles."),
         ("Пузырьковый залп", "Один выстрел — залп из восьми пузырьков.")),
    Ammo("mimic_projectile_ammo", mc("chest"), 8, ("Mimic Projectile", "A little mimic that throws itself at the nearest foe."),
         ("Снаряд-мимик", "Маленький мимик бросается на ближайшего врага.")),
    Ammo("bubble_arsenal_ammo", mc("dispenser"), 8, ("Bubble Arsenal", "Opens into three small copies of the weapon, each firing bubbles."),
         ("Пузырьковый арсенал", "Раскрывается в три мини-копии оружия, каждая стреляет пузырями.")),
)

# ---------------------------------------------------------------------------------------- Armour and materials.

ARMOR_SETS = (
    ("bubble_ranger", mc("leather"), C, ("Bubble Ranger", "+5% ranged damage, +15% draw speed"),
     ("Пузырьковый стрелок", "+5% урона дальнего боя, +15% скорости натяжения")),
    ("serpent_marksman", mc("prismarine_shard"), FANG, ("Serpent Marksman", "Stronger venom, +25% accuracy, +10% damage to marked foes"),
     ("Змеиный стрелок", "Сильнее яд, +25% точности, +10% урона по отмеченным")),
    ("frostfoam_ranger", mc("packed_ice"), FROST, ("Frostfoam Ranger", "Stronger and longer frost, special attacks recover 20% faster"),
     ("Морозно-пенный стрелок", "Мороз сильнее и дольше, особые атаки восстанавливаются на 20% быстрее")),
    ("abyssal_sniper", mc("diamond"), G, ("Abyssal Sniper", "+8% critical chance, +1 penetration, +15% charged shot damage"),
     ("Снайпер Бездны", "+8% шанса крита, +1 пробитие, +15% урона заряженных выстрелов")),
    ("draconic_ranger", mc("diamond"), SCALE, ("Draconic Ranger", "+12% ranged damage, +15% elemental damage, +10% charged damage and draw speed"),
     ("Драконий стрелок", "+12% урона дальнего боя, +15% стихийного урона, +10% урона и скорости заряда")),
    ("chaotic_sovereign", mc("netherite_scrap"), SINGULARITY, ("Chaotic Bubble Sovereign", "+15% ranged damage, +25% reload speed, +20% special ammo damage, homing bubbles of its own"),
     ("Хаотический пузырьковый владыка", "+15% урона дальнего боя, +25% скорости перезарядки, +20% урона особых патронов, свои самонаводящиеся пузыри")),
)
PIECES = {
    "helmet": (("XYX", "X X"), ("Helmet", "шлем")),
    "chestplate": (("X X", "XYX", "XXX"), ("Chestplate", "нагрудник")),
    "leggings": (("XYX", "X X", "X X"), ("Leggings", "поножи")),
    "boots": (("X X", "Y Y"), ("Boots", "ботинки")),
}

MATERIALS = (
    Recipe("frost_core", (" I ", "ICI", " I "), {"I": mc("packed_ice"), "C": C}, C, 1, "misc"),
    Recipe("serpent_fang", ("E", "B", "S"), {"E": mc("spider_eye"), "B": mc("bone"), "S": mc("slime_ball")},
           mc("spider_eye"), 2, "misc"),
    Recipe("phantom_essence", ("MGM",), {"M": mc("phantom_membrane"), "G": G}, mc("phantom_membrane"), 2, "misc"),
    Recipe("bubble_singularity_core", ("RDR", "GNG", "RDR"), {"R": R, "D": D, "G": G, "N": mc("nether_star")},
           mc("nether_star"), 1, "misc"),
)
MATERIAL_TEXTS = {
    "frost_core": (("Frost Core", "Ice that never melts, for frost weapons."),
                   ("Морозное ядро", "Лёд, который не тает, для морозного оружия.")),
    "serpent_fang": (("Serpent Fang", "A soap serpent's fang, for venom weapons."),
                     ("Змеиный клык", "Клык мыльного змея, для ядовитого оружия.")),
    "phantom_essence": (("Phantom Essence", "Ghostly essence for weapons that pass through things."),
                        ("Призрачная эссенция", "Призрачная суть для оружия, проходящего сквозь преграды.")),
    "bubble_singularity_core": (("Bubble Singularity Core", "A bubble folded into itself."),
                                ("Ядро пузырьковой сингулярности", "Пузырь, свёрнутый сам в себя.")),
}


def armor_recipes() -> list[Recipe]:
    """The four pieces of every ranger set: the set's material all round, its key part once."""
    recipes = []
    for set_id, main, key, _, _ in ARMOR_SETS:
        for piece, (pattern, _) in PIECES.items():
            recipes.append(Recipe(f"{set_id}_{piece}", pattern, {"X": main, "Y": key}, key))
    return recipes


# ------------------------------------------------------------------------------------------------ Translations.

CATEGORY_NAMES = {
    "bow": ("Bow", "Лук"), "crossbow": ("Crossbow", "Арбалет"), "pistol": ("Pistol", "Пистолет"),
    "rifle": ("Rifle", "Винтовка"), "sniper": ("Sniper Rifle", "Снайперская винтовка"),
}
RARITY_NAMES = {
    "common": ("Common", "Обычное"), "uncommon": ("Uncommon", "Необычное"), "rare": ("Rare", "Редкое"),
    "epic": ("Epic", "Эпическое"), "legendary": ("Legendary", "Легендарное"), "mythic": ("Mythic", "Мифическое"),
    "supreme": ("Supreme", "Высшее"),
}
MODE_NAMES = {
    "single": ("Single", "Одиночный"), "burst": ("Burst", "Очередь"), "auto": ("Automatic", "Автомат"),
    "charged": ("Charged", "Заряд"), "spread": ("Spread", "Разброс"), "explosive": ("Explosive", "Взрывной"),
}
CONTROLS = {
    "bow": ("LMB hold: draw, release: loose · RMB aim · B ammo · N inspect · G special",
            "Зажать ЛКМ — натянуть, отпустить — выстрел · ПКМ прицел · B патроны · N осмотр · G особая"),
    "crossbow": ("LMB fire · R cock and load · RMB aim · V mode · B ammo · N inspect · G special",
                 "ЛКМ выстрел · R взвести и зарядить · ПКМ прицел · V режим · B патроны · N осмотр · G особая"),
    "pistol": ("LMB fire (hold: charge) · R reload · RMB aim · V mode · B ammo · N inspect · G special",
               "ЛКМ огонь (зажать — заряд) · R перезарядка · ПКМ прицел · V режим · B патроны · N осмотр · G особая"),
    "rifle": ("LMB fire · R reload · RMB aim · V mode · B ammo · N inspect · G special",
              "ЛКМ огонь · R перезарядка · ПКМ прицел · V режим · B патроны · N осмотр · G особая"),
    "sniper": ("RMB scope · LMB fire (hold: charge) · R reload · V mode · B ammo · N inspect · G special",
               "ПКМ оптика · ЛКМ огонь (зажать — заряд) · R перезарядка · V режим · B патроны · N осмотр · G особая"),
}
ATTRIBUTES = {
    "ranged_damage": ("Ranged Damage", "Урон дальнего боя"),
    "ranged_crit_chance": ("Ranged Critical Chance", "Шанс крита дальнего боя"),
    "projectile_velocity": ("Projectile Velocity", "Скорость снарядов"),
    "reload_speed": ("Reload Speed", "Скорость перезарядки"),
    "draw_speed": ("Draw Speed", "Скорость натяжения"),
    "accuracy": ("Accuracy", "Точность"),
    "projectile_penetration": ("Projectile Penetration", "Пробитие снарядов"),
    "ammo_efficiency": ("Ammo Efficiency", "Экономия патронов"),
    "special_ammo_damage": ("Special Ammo Damage", "Урон особых патронов"),
    "charged_shot_damage": ("Charged Shot Damage", "Урон заряженных выстрелов"),
}
GENERAL = {
    "tooltip.bubblegun.ranger_stage": ("%s %s · stage %s", "%s %s · этап %s"),
    "tooltip.bubblegun.ranger_stats": ("Damage %s · %s shots/s · magazine %s", "Урон %s · %s выстр./с · магазин %s"),
    "tooltip.bubblegun.ranger_quiver": ("from the quiver", "из колчана"),
    "tooltip.bubblegun.ranger_mode": ("Mode: %s", "Режим: %s"),
    "tooltip.bubblegun.ranger_ammo": ("Ammo: %s", "Патроны: %s"),
    "tooltip.bubblegun.ranger_ammo_basic": ("basic", "обычные"),
    "tooltip.bubblegun.ranger_special_cooldown": ("Special attack: every %s s", "Особая атака: раз в %s с"),
    "tooltip.bubblegun.ranger_ammo_fits": ("Fits: %s", "Подходит: %s"),
    "tooltip.bubblegun.ranger_ammo_special": ("Special charge: fired in place of a basic round",
                                              "Особый заряд: расходуется вместо обычного патрона"),
    "tooltip.bubblegun.ranger_ammo_base": ("Basic round", "Обычный патрон"),
    "tooltip.bubblegun.ranger_armor": ("Ranger armour", "Броня стрелка"),
    "tooltip.bubblegun.ranger_set_bonus": ("Full set:", "Полный комплект:"),
    "tooltip.bubblegun.ranger_piece_bonus": ("+%s%% ranged damage, +%s%% ammo efficiency",
                                             "+%s%% урона дальнего боя, +%s%% экономии патронов"),
    "effect.bubblegun.ranger_mark": ("Ranger Mark", "Метка стрелка"),
    "entity.bubblegun.ranger_projectile": ("Ranger Projectile", "Снаряд стрелка"),
    "entity.bubblegun.ranger_field": ("Ranger Field", "Поле стрелка"),
    "entity.bubblegun.ranger_critter": ("Bubble Critter", "Пузырьковое существо"),
    # Vanilla passes (victim, shooter) to the plain key, and (victim, the foe they fought) to ".player" when the
    # shot came from nowhere (a field outliving its shooter).
    "death.attack.bubblegun.ranger_shot": ("%1$s was shot full of bubbles by %2$s",
                                           "%1$s изрешечён пузырями: стрелял %2$s"),
    "death.attack.bubblegun.ranger_shot.player": ("%1$s was shot full of bubbles while fighting %2$s",
                                                  "%1$s изрешечён пузырями в бою с %2$s"),
    "death.attack.bubblegun.ranger_shot.item": ("%1$s was shot by %2$s using %3$s",
                                                "%1$s подстрелен игроком %2$s из оружия %3$s"),
}


def translations() -> tuple[dict[str, str], dict[str, str]]:
    """Every ranger key in English and Russian."""
    en: dict[str, str] = {}
    ru: dict[str, str] = {}

    def put(key: str, english: str, russian: str) -> None:
        en[key] = english
        ru[key] = russian

    for weapon in WEAPONS:
        base = f"item.{MOD_ID}.{weapon.id}"
        put(base, weapon.en[0], weapon.ru[0])
        put(base + ".role", weapon.en[1], weapon.ru[1])
        put(base + ".special", weapon.en[2], weapon.ru[2])
    for ammo in AMMO:
        base = f"item.{MOD_ID}.{ammo.id}"
        put(base, ammo.en[0], ammo.ru[0])
        put(base + ".desc", ammo.en[1], ammo.ru[1])
    for material, (english, russian) in MATERIAL_TEXTS.items():
        put(f"item.{MOD_ID}.{material}", english[0], russian[0])
    for set_id, _, _, english, russian in ARMOR_SETS:
        put(f"armor_set.{MOD_ID}.{set_id}", f"set «{english[0]}»", f"сет «{russian[0]}»")
        put(f"armor_set.{MOD_ID}.{set_id}.bonus", english[1], russian[1])
        for piece, (_, (piece_en, piece_ru)) in PIECES.items():
            put(f"item.{MOD_ID}.{set_id}_{piece}", f"{english[0]} {piece_en}",
                f"{piece_ru[0].upper()}{piece_ru[1:]} «{russian[0]}»")
    for category, (english, russian) in CATEGORY_NAMES.items():
        put(f"ranger_category.{MOD_ID}.{category}", english, russian)
        put(f"tooltip.{MOD_ID}.ranger_controls.{category}", *CONTROLS[category])
    for rarity, (english, russian) in RARITY_NAMES.items():
        put(f"ranger_rarity.{MOD_ID}.{rarity}", english, russian)
    for mode, (english, russian) in MODE_NAMES.items():
        put(f"ranger_mode.{MOD_ID}.{mode}", english, russian)
    for attribute, (english, russian) in ATTRIBUTES.items():
        put(f"attribute.name.{MOD_ID}.{attribute}", english, russian)
    for key, (english, russian) in GENERAL.items():
        put(key, english, russian)
    return en, ru


# ---------------------------------------------------------------------------------------------------- Output.

def write_json(path: Path, data: object) -> None:
    """Write pretty JSON (non-ASCII kept as is), creating folders as needed."""
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def ingredient(item: str) -> dict[str, str]:
    """A recipe ingredient: an item, or an item tag for '#namespace:path'."""
    return {"tag": item[1:]} if item.startswith("#") else {"item": item}


def recipe_json(recipe: Recipe) -> dict[str, object]:
    """A shaped crafting recipe."""
    return {
        "type": "minecraft:crafting_shaped",
        "category": recipe.category,
        "pattern": list(recipe.pattern),
        "key": {symbol: ingredient(item) for symbol, item in recipe.key.items()},
        "result": {"id": mod(recipe.result), "count": recipe.count},
    }


def advancement_json(recipe: Recipe) -> dict[str, object]:
    """The hidden advancement that unlocks the recipe once the player gets its key material."""
    recipe_id = mod(recipe.result)
    return {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_material": {"trigger": "minecraft:inventory_changed",
                             "conditions": {"items": [{"items": recipe.unlock}]}},
            "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipe": recipe_id}},
        },
        "requirements": [["has_material", "has_the_recipe"]],
        "rewards": {"recipes": [recipe_id]},
    }


def merged_tag(path: Path, additions: list[str]) -> dict[str, object]:
    """A tag file with {@code additions} merged into what it already lists."""
    values: list[str] = []
    if path.exists():
        try:
            existing = json.loads(path.read_text(encoding="utf-8"))
        except json.JSONDecodeError as exc:
            raise ValueError(f"{path}: not valid JSON ({exc})") from exc
        values = [value for value in existing.get("values", []) if isinstance(value, str)]
    for value in additions:
        if value not in values:
            values.append(value)
    return {"replace": False, "values": values}


def merge_lang(path: Path, additions: dict[str, str]) -> None:
    """Adds (or updates) keys in a language file, keeping every other key and their order."""
    try:
        current = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    except json.JSONDecodeError as exc:
        raise ValueError(f"{path}: not valid JSON ({exc})") from exc
    current.update(additions)
    write_json(path, current)


def item_model(texture: str) -> dict[str, object]:
    """A flat item model."""
    return {"parent": "minecraft:item/generated", "textures": {"layer0": texture}}


def all_recipes() -> list[Recipe]:
    """Every ranger recipe, checked: valid shapes and no two recipes on the same grid."""
    recipes = [weapon.recipe() for weapon in WEAPONS] + [ammo.recipe() for ammo in AMMO] + armor_recipes() \
        + list(MATERIALS)
    seen: dict[object, str] = {}
    for recipe in recipes:
        recipe.validate()
        grid = tuple("".join("." if s == " " else s for s in row) for row in recipe.pattern), \
            tuple(sorted(recipe.key.items()))
        if grid in seen:
            raise ValueError(f"recipes {seen[grid]} and {recipe.result} are the same grid")
        seen[grid] = recipe.result
    return recipes


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate the ranger class data files.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    data = args.resources / "data"
    assets = args.resources / "assets" / MOD_ID
    if len(WEAPONS) != 51 or len(AMMO) != 31:
        print(f"error: expected 51 weapons and 31 kinds of ammunition, have {len(WEAPONS)} and {len(AMMO)}",
              file=sys.stderr)
        return 1
    try:
        recipes = all_recipes()
        for recipe in recipes:
            write_json(data / MOD_ID / "recipe" / f"{recipe.result}.json", recipe_json(recipe))
            write_json(data / MOD_ID / "advancement" / "recipes" / "combat" / f"{recipe.result}.json",
                       advancement_json(recipe))
        write_json(data / MOD_ID / "damage_type" / "ranger_shot.json",
                   {"message_id": f"{MOD_ID}.ranger_shot", "scaling": "when_caused_by_living_non_player",
                    "exhaustion": 0.1})
        for tag in ("is_projectile", "no_knockback"):
            path = data / "minecraft" / "tags" / "damage_type" / f"{tag}.json"
            write_json(path, merged_tag(path, [mod("ranger_shot")]))
        weapons = [mod(weapon.id) for weapon in WEAPONS]
        ammo = [mod(kind.id) for kind in AMMO]
        armor = [mod(f"{set_id}_{piece}") for set_id, *_ in ARMOR_SETS for piece in PIECES]
        write_json(data / MOD_ID / "tags" / "item" / "ranger" / "base_ammo.json",
                   {"replace": False, "values": ammo[:4]})
        write_json(data / MOD_ID / "tags" / "item" / "ranger" / "ammo.json", {"replace": False, "values": ammo})
        write_json(data / MOD_ID / "tags" / "item" / "ranger" / "weapons.json",
                   {"replace": False, "values": weapons})
        durability = data / "minecraft" / "tags" / "item" / "enchantable" / "durability.json"
        write_json(durability, merged_tag(durability, weapons + armor))
        for piece, tag in (("helmet", "head_armor"), ("chestplate", "chest_armor"), ("leggings", "leg_armor"),
                           ("boots", "foot_armor")):
            path = data / "minecraft" / "tags" / "item" / f"{tag}.json"
            write_json(path, merged_tag(path, [mod(f"{set_id}_{piece}") for set_id, *_ in ARMOR_SETS]))
        for kind in AMMO:
            write_json(assets / "models" / "item" / f"{kind.id}.json",
                       item_model(f"{MOD_ID}:item/{kind.id}"))
        for material in MATERIAL_TEXTS:
            write_json(assets / "models" / "item" / f"{material}.json", item_model(f"{MOD_ID}:item/{material}"))
        for item in armor:
            name = item.split(":", 1)[1]
            write_json(assets / "models" / "item" / f"{name}.json",
                       item_model(f"{MOD_ID}:item/ranger/armor/{name}"))
        en, ru = translations()
        merge_lang(assets / "lang" / "en_us.json", en)
        merge_lang(assets / "lang" / "ru_ru.json", ru)
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"wrote {2 * len(recipes)} recipe files, {len(AMMO) + len(MATERIAL_TEXTS) + len(armor)} item models, "
          f"{len(en)} translations per language")
    return 0


if __name__ == "__main__":
    sys.exit(main())
