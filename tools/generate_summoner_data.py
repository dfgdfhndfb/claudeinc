#!/usr/bin/env python3
"""Generate the data files of the summoner expansion: crafting recipes of the summoner weapons, the
advancements that unlock each recipe in the recipe book once the player picks up its key material, and the loot
tables of the wild bubble creatures.

Usage:
    python3 tools/generate_summoner_data.py [--resources DIR]
"""

from __future__ import annotations

import argparse
import json
import sys
from dataclasses import dataclass
from pathlib import Path

from generate_armor_assets import MOD_ID, write_json

DEFAULT_RESOURCES = Path("src/main/resources")


@dataclass(frozen=True)
class Recipe:
    """A shaped recipe of one expansion item.

    Attributes:
        result: item id (without the namespace).
        pattern: the crafting grid rows.
        key: pattern symbol -> item id (with the namespace).
        unlock: item id (with the namespace) whose pickup unlocks the recipe.
        category: recipe book category.
        count: how many the recipe makes.
    """

    result: str
    pattern: tuple[str, ...]
    key: dict[str, str]
    unlock: str
    category: str = "equipment"
    count: int = 1

    def validate(self) -> None:
        """Raise ValueError if the pattern and the key do not match each other."""
        if not 1 <= len(self.pattern) <= 3 or any(not 1 <= len(row) <= 3 for row in self.pattern):
            raise ValueError(f"{self.result}: the pattern must fit a 3x3 grid")
        if len({len(row) for row in self.pattern}) != 1:
            raise ValueError(f"{self.result}: all pattern rows must have the same width")
        used = {symbol for row in self.pattern for symbol in row if symbol != " "}
        if used != set(self.key):
            raise ValueError(f"{self.result}: pattern symbols {sorted(used)} do not match key {sorted(self.key)}")


def mod(name: str) -> str:
    """A namespaced id of this mod."""
    return f"{MOD_ID}:{name}"


RECIPES: tuple[Recipe, ...] = (
    Recipe("bubble_wand", ("  C", " S ", "S  "),
           {"C": mod("bubble_crystal"), "S": "minecraft:stick"}, mod("bubble_crystal")),
    Recipe("foam_bell", (" G ", "FFF", "F F"),
           {"G": "minecraft:gold_nugget", "F": mod("dense_foam")}, mod("dense_foam")),
    Recipe("jellyfish_lantern", (" P ", "GLG", " C "),
           {"P": mod("pearl_fragment"), "G": "minecraft:glow_ink_sac", "L": "minecraft:lantern",
            "C": mod("bubble_crystal")}, mod("pearl_fragment")),
    Recipe("bubble_hive", (" A ", "HCH", " A "),
           {"A": mod("amber_essence"), "H": "minecraft:honeycomb", "C": mod("bubble_crystal")},
           mod("amber_essence")),
    Recipe("crystal_soap_orb", ("CRC", "CDC", "PIP"),
           {"C": mod("bubble_crystal"), "R": mod("rainbow_dust"), "D": "minecraft:diamond",
            "P": mod("pearl_fragment"), "I": "minecraft:iron_ingot"}, mod("rainbow_dust")),
    Recipe("foam_cauldron", ("F F", "FAF", "FCF"),
           {"F": mod("dense_foam"), "A": mod("amber_essence"), "C": "minecraft:cauldron"}, mod("amber_essence")),
    Recipe("rainbow_marionette", ("RSR", " P ", "S S"),
           {"R": mod("rainbow_dust"), "S": "minecraft:string", "P": mod("pearl_fragment")}, mod("rainbow_dust")),
    Recipe("storm_bubble_staff", (" L ", "CRC", " B "),
           {"L": "minecraft:lightning_rod", "C": mod("bubble_crystal"), "R": mod("rainbow_dust"),
            "B": "minecraft:blaze_rod"}, mod("rainbow_dust")),
    Recipe("abyssal_bubble_egg", ("GPG", "GSG", "GGG"),
           {"G": mod("abyssal_gel"), "P": mod("pearl_fragment"), "S": "minecraft:prismarine_crystals"},
           mod("abyssal_gel")),
    Recipe("celestial_soap_core", ("DRD", "GCG", "DND"),
           {"D": mod("celestial_droplet"), "R": mod("rainbow_dust"), "G": mod("abyssal_gel"),
            "C": mod("bubble_crystal"), "N": "minecraft:nether_star"}, mod("celestial_droplet")),
    # Summoner accessories.
    Recipe("bubble_crown", ("CPC", "GGG"),
           {"C": mod("bubble_crystal"), "P": mod("pearl_fragment"), "G": "minecraft:gold_ingot"},
           mod("bubble_crystal")),
    Recipe("heavy_foam_pendant", (" S ", "FFF", " F "),
           {"S": "minecraft:string", "F": mod("dense_foam")}, mod("dense_foam")),
    Recipe("swift_soap_ring", (" A ", "N N", " N "),
           {"A": mod("amber_essence"), "N": "minecraft:gold_nugget"}, mod("amber_essence")),
    Recipe("volatile_bubble_core", ("GRG", "RTR", "GRG"),
           {"G": mod("abyssal_gel"), "R": mod("rainbow_dust"), "T": "minecraft:tnt"}, mod("abyssal_gel")),
    Recipe("pearl_of_loyalty", (" S ", "PCP", " P "),
           {"S": "minecraft:string", "P": mod("pearl_fragment"), "C": mod("bubble_crystal")},
           mod("pearl_fragment")),
    Recipe("conductors_whistle", ("RNR", " I "),
           {"R": mod("rainbow_dust"), "N": "minecraft:note_block", "I": "minecraft:iron_ingot"},
           mod("rainbow_dust")),
    Recipe("sacrificial_bubble", ("GCG", "CTC", "GCG"),
           {"G": mod("abyssal_gel"), "C": mod("bubble_crystal"), "T": "minecraft:totem_of_undying"},
           mod("abyssal_gel")),
    Recipe("overloaded_soap_battery", ("CDC", "ARA", "CCC"),
           {"C": "minecraft:copper_ingot", "D": mod("celestial_droplet"), "A": mod("amber_essence"),
            "R": "minecraft:redstone_block"}, mod("celestial_droplet")),
)

#: Warrior weapons (the Warrior expansion): each its own recipe shape and key material.
WARRIOR_RECIPES: tuple[Recipe, ...] = (
    # Stage 1, start (crab, golem): fists of foam and crystal.
    Recipe("bubblebreaker_gauntlets", ("CIC", "IFI", "L L"),
           {"C": mod("bubble_crystal"), "I": "minecraft:iron_ingot", "F": mod("dense_foam"),
            "L": "minecraft:leather"}, mod("dense_foam")),
    # Stage 2, early (hopper): the heavy pair on amber, a stone maul and an iron axe.
    Recipe("cataclysm_maul", ("SAS", "SCS", " H "),
           {"S": "minecraft:polished_blackstone", "A": "minecraft:amethyst_shard", "C": mod("amber_essence"),
            "H": "minecraft:breeze_rod"}, mod("amber_essence")),
    Recipe("titanbreaker_axe", ("GI ", "AHI", " H "),
           {"G": "minecraft:gold_ingot", "I": "minecraft:iron_block", "A": mod("amber_essence"),
            "H": "minecraft:blaze_rod"}, mod("amber_essence")),
    # Stage 3, middle (moth): chakrams of rare metal rings (gold, diamond) and crystal, lit by rainbow dust.
    Recipe("royal_chakrams", ("GCG", "RDR", "GCG"),
           {"G": "minecraft:gold_ingot", "C": mod("bubble_crystal"), "R": mod("rainbow_dust"),
            "D": "minecraft:diamond"}, mod("rainbow_dust")),
    # Stage 4, advanced (mimic): the abyssal weapons.
    Recipe("abyssal_glaive", (" PG", " IP", "I  "),
           {"P": mod("pearl_fragment"), "G": mod("abyssal_gel"), "I": "minecraft:iron_ingot"}, mod("abyssal_gel")),
    Recipe("twin_abyss_blades", ("A A", "B B", "P P"),
           {"A": mod("abyssal_gel"), "B": "minecraft:iron_ingot", "P": mod("pearl_fragment")}, mod("abyssal_gel")),
    Recipe("serpent_chainblade", ("  B", " C ", "H  "),
           {"B": mod("abyssal_gel"), "C": "minecraft:chain", "H": "minecraft:iron_ingot"}, mod("abyssal_gel")),
    Recipe("eclipse_scythe", ("IIG", " BR", "B  "),
           {"I": "minecraft:iron_block", "G": mod("abyssal_gel"), "R": mod("rainbow_dust"),
            "B": "minecraft:blaze_rod"}, mod("abyssal_gel")),
    # Stage 5, late (celestial droplets): a scythe given a second head and two more blades, the heaviest blade,
    # and the legendary one forged from it.
    Recipe("quadruple_reaper", ("C N", " S ", "N C"),
           {"C": mod("celestial_droplet"), "N": "minecraft:netherite_scrap", "S": mod("eclipse_scythe")},
           mod("celestial_droplet")),
    Recipe("dragon_slayer", (" BD", "BCB", "SB "),
           {"B": "minecraft:iron_block", "D": "minecraft:diamond", "C": mod("celestial_droplet"),
            "S": "minecraft:blaze_rod"}, mod("celestial_droplet")),
    Recipe("worldsplitter_greatblade", ("CSC", "RDR", "NGN"),
           {"C": mod("celestial_droplet"), "S": "minecraft:nether_star", "R": mod("rainbow_dust"),
            "D": mod("dragon_slayer"), "N": "minecraft:netherite_ingot", "G": mod("abyssal_gel")},
           mod("dragon_slayer")),
)

#: The summoner's whips (the summoner weapons overhaul): a handle of leather, a lash of string or better, and the
#: whip's key material at the tip.
WHIP_RECIPES: tuple[Recipe, ...] = (
    # Stage 1, start: a braided leather grip with a soapy string lash and a bubble crystal at its tip.
    Recipe("bubble_tamer", (" SC", "LS ", "L  "),
           {"S": "minecraft:string", "C": mod("bubble_crystal"), "L": "minecraft:leather"}, mod("bubble_crystal")),
    # Stage 2: a lash of prismarine scales on gold, a venomous eye at its tip.
    Recipe("serpent_lash", ("GPE", "LPG", "L  "),
           {"P": "minecraft:prismarine_shard", "E": "minecraft:fermented_spider_eye", "G": "minecraft:gold_ingot",
            "L": "minecraft:leather"}, "minecraft:prismarine_shard"),
    # Stage 2: a pearly tentacle, copper for the lightning, a glowing jelly at its tip.
    Recipe("jellyfish_tendril", ("CPJ", "LPC", "L  "),
           {"P": mod("pearl_fragment"), "J": "minecraft:glow_ink_sac", "C": "minecraft:copper_ingot",
            "L": "minecraft:leather"}, mod("pearl_fragment")),
    # Stage 3: rainbow dust for the lash, a diamond prism at the tip, pearl in the grip.
    Recipe("rainbow_catastrophe", ("RRD", "PRR", "P  "),
           {"R": mod("rainbow_dust"), "D": "minecraft:diamond", "P": mod("pearl_fragment")}, mod("rainbow_dust")),
    # Stage 4 (abyssal gel comes from the mimic): three lengths of abyssal chain, a barbed head of netherite
    # scrap, a heavy iron grip.
    Recipe("abyssal_chainwhip", (" AN", "IA ", "IA "),
           {"A": mod("abyssal_chain"), "N": "minecraft:netherite_scrap", "I": "minecraft:iron_ingot"},
           mod("abyssal_chain")),
    # Stage 4: dragon scales for the lash, a blaze heart, gold claws round an amber core.
    Recipe("dragonheart_whip", ("SSB", "GSS", "AG "),
           {"S": mod("dragon_scale"), "B": "minecraft:blaze_rod", "G": "minecraft:gold_ingot",
            "A": mod("amber_essence")}, mod("dragon_scale")),
    # Stage 4: a ribbon of celestial thread, a droplet of starlight at its tip, a pearl grip in gold.
    Recipe("celestial_ribbon", ("GTD", "PTG", "P  "),
           {"T": mod("celestial_thread"), "D": mod("celestial_droplet"), "G": "minecraft:gold_ingot",
            "P": mod("pearl_fragment")}, mod("celestial_thread")),
    # Stage 5: three hydra essences for the heads round a heart of the sea, a scaled lash, a foam grip.
    Recipe("bubble_hydra", ("EHE", "DS ", "D  "),
           {"E": mod("hydra_essence"), "H": "minecraft:heart_of_the_sea", "S": "minecraft:prismarine_crystals",
            "D": mod("dense_foam")}, mod("hydra_essence")),
    # Stage 5: something ancient from the deep dark, bound in abyssal chain and woken with hydra essence.
    Recipe("world_eater_tendril", ("ESH", "GSE", "G  "),
           {"E": "minecraft:echo_shard", "S": "minecraft:sculk_catalyst", "H": mod("hydra_essence"),
            "G": mod("abyssal_chain")}, mod("hydra_essence")),
    # Stage 5: celestial thread and droplets round a totem's undying light, a gold grip.
    Recipe("divine_soapwhip", ("TDU", "GTD", "G  "),
           {"T": mod("celestial_thread"), "D": mod("celestial_droplet"), "U": "minecraft:totem_of_undying",
            "G": "minecraft:gold_block"}, mod("celestial_thread")),
    # Stage 5: chrono fragments for the lash, a clock at its tip, a gold grip.
    Recipe("chrono_lash", ("FFC", "GF ", "G  "),
           {"F": mod("chrono_fragment"), "C": "minecraft:clock", "G": "minecraft:gold_ingot"},
           mod("chrono_fragment")),
    # Stage 5, the end: the Sovereign Core at the tip of a lash of celestial thread, gold and rainbow dust.
    Recipe("bubble_sovereign", ("TKT", "GTR", "G  "),
           {"T": mod("celestial_thread"), "K": mod("sovereign_core"), "G": "minecraft:gold_block",
            "R": mod("rainbow_dust")}, mod("sovereign_core")),
    # The artefacts, held rather than lashed. Stage 2: a stick cross strung with string, a pearl to steer it.
    Recipe("marionette_strings", ("SWS", "WPW", "S S"),
           {"S": "minecraft:string", "W": "minecraft:stick", "P": mod("pearl_fragment")}, mod("pearl_fragment")),
    # Stage 3: a bell between rainbow dust and two bubble crystals.
    Recipe("bubble_bell", (" C ", "RBR", " C "),
           {"C": mod("bubble_crystal"), "R": mod("rainbow_dust"), "B": "minecraft:bell"}, mod("rainbow_dust")),
    # Stage 4: a blaze rod baton, an ender eye in abyssal gel at its head, bound in abyssal chain.
    Recipe("abyssal_conductor", ("GEG", " A ", " B "),
           {"G": mod("abyssal_gel"), "E": "minecraft:ender_eye", "A": mod("abyssal_chain"),
            "B": "minecraft:blaze_rod"}, mod("abyssal_chain")),
    # Stage 5: a gold crown set with bubble crystals round a celestial droplet, crowned with hydra essence.
    Recipe("eternal_bubble_crown", ("CHC", "GDG", "CTC"),
           {"C": mod("bubble_crystal"), "H": mod("hydra_essence"), "G": "minecraft:gold_block",
            "D": mod("celestial_droplet"), "T": mod("celestial_thread")}, mod("celestial_thread")),
)

#: Materials made at a crafting table rather than dropped.
MATERIAL_RECIPES: tuple[Recipe, ...] = (
    # Four lengths of chain forged round a lump of abyssal gel.
    Recipe("abyssal_chain", ("ICI", "CGC", "ICI"),
           {"I": "minecraft:iron_ingot", "C": "minecraft:chain", "G": mod("abyssal_gel")}, mod("abyssal_gel"),
           category="misc", count=4),
    # Two threads spun from a celestial droplet, string and gold.
    Recipe("celestial_thread", ("SGS", "GDG", "SGS"),
           {"S": "minecraft:string", "G": "minecraft:gold_nugget", "D": mod("celestial_droplet")},
           mod("celestial_droplet"), category="misc", count=2),
    # Two shards of stopped time from a clock, echo shards and amethyst.
    Recipe("chrono_fragment", ("AEA", "ECE", "AEA"),
           {"A": "minecraft:amethyst_shard", "E": "minecraft:echo_shard", "C": "minecraft:clock"},
           "minecraft:echo_shard", category="misc", count=2),
    # Every rare material of the whips bound round a nether star.
    Recipe("sovereign_core", ("SHC", "TNA", "RBR"),
           {"S": mod("dragon_scale"), "H": mod("hydra_essence"), "C": mod("chrono_fragment"),
            "T": mod("celestial_thread"), "N": "minecraft:nether_star", "A": mod("abyssal_chain"),
            "R": mod("rainbow_dust"), "B": mod("bubble_crystal")}, "minecraft:nether_star", category="misc"),
)

#: Accessory kind tags (``bubblegun:accessory/<kind>``) the summoner accessories join; each kind decides which
#: accessory bag slots an accessory fits.
ACCESSORY_KINDS: dict[str, tuple[str, ...]] = {
    "crystals": ("bubble_crown",),
    "pendants": ("heavy_foam_pendant",),
    "rings": ("swift_soap_ring",),
    "artifacts": ("volatile_bubble_core", "overloaded_soap_battery"),
    "necklaces": ("pearl_of_loyalty",),
    "bracelets": ("conductors_whistle",),
    "bubble_talismans": ("sacrificial_bubble",),
}


def merged_tag(path: Path, additions: list[str]) -> dict[str, object]:
    """A tag file with ``additions`` added to the values already in the file at ``path`` (if any), in order and
    without duplicates.

    Raises:
        ValueError: if the existing file is not a tag file.
    """
    values: list[object] = []
    if path.exists():
        try:
            existing = json.loads(path.read_text(encoding="utf-8"))
        except json.JSONDecodeError as exc:
            raise ValueError(f"{path}: not valid JSON ({exc})") from exc
        if not isinstance(existing, dict) or not isinstance(existing.get("values"), list):
            raise ValueError(f"{path}: not a tag file")
        values = list(existing["values"])
    for value in additions:
        if value not in values:
            values.append(value)
    return {"replace": False, "values": values}


@dataclass(frozen=True)
class Drop:
    """One drop of a creature's loot table.

    Attributes:
        item: namespaced item id.
        low, high: how many drop (uniformly), before looting.
        looting_bonus: up to this many more per level of looting.
        chance: chance the drop happens at all without looting (1 = always).
        chance_per_looting: extra chance per level of looting.
        player_kill: only when a player killed the creature.
    """

    item: str
    low: int
    high: int
    looting_bonus: int = 1
    chance: float = 1.0
    chance_per_looting: float = 0.0
    player_kill: bool = False

    def validate(self) -> None:
        """Raise ValueError for impossible counts or chances."""
        if not 0 <= self.low <= self.high:
            raise ValueError(f"{self.item}: bad count range {self.low}..{self.high}")
        if not 0.0 < self.chance <= 1.0 or self.chance_per_looting < 0.0:
            raise ValueError(f"{self.item}: bad chance {self.chance} (+{self.chance_per_looting} per level)")


LOOT: dict[str, tuple[Drop, ...]] = {
    "bubble_crab": (Drop(mod("bubble_crystal"), 1, 2),),
    "foam_golem": (Drop(mod("dense_foam"), 1, 3), Drop(mod("bubble_crystal"), 0, 1)),
    "amber_hopper": (Drop(mod("amber_essence"), 1, 2), Drop("minecraft:slime_ball", 0, 1)),
    "soap_moth": (Drop(mod("rainbow_dust"), 1, 1, chance=0.75, chance_per_looting=0.08),
                  Drop(mod("celestial_droplet"), 1, 1, looting_bonus=0, chance=0.04, chance_per_looting=0.02,
                       player_kill=True)),
    "pearl_turtle": (Drop(mod("pearl_fragment"), 1, 2),),
    "bubble_mimic": (Drop(mod("abyssal_gel"), 1, 2), Drop(mod("bubble_crystal"), 2, 4),
                     Drop(mod("celestial_droplet"), 1, 1, looting_bonus=0, chance=0.06, chance_per_looting=0.03,
                          player_kill=True)),
}


def drop_pool(drop: Drop) -> dict[str, object]:
    """One loot pool rolling one drop."""
    functions: list[dict[str, object]] = [
        {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": drop.low, "max": drop.high}},
    ]
    if drop.looting_bonus > 0:
        functions.append({"function": "minecraft:enchanted_count_increase", "enchantment": "minecraft:looting",
                          "count": {"type": "minecraft:uniform", "min": 0, "max": drop.looting_bonus}})
    conditions: list[dict[str, object]] = []
    if drop.player_kill:
        conditions.append({"condition": "minecraft:killed_by_player"})
    if drop.chance < 1.0:
        conditions.append({
            "condition": "minecraft:random_chance_with_enchanted_bonus",
            "enchantment": "minecraft:looting",
            "unenchanted_chance": drop.chance,
            "enchanted_chance": {"type": "minecraft:linear", "base": drop.chance + drop.chance_per_looting,
                                 "per_level_above_first": drop.chance_per_looting},
        })
    pool: dict[str, object] = {
        "rolls": 1,
        "entries": [{"type": "minecraft:item", "name": drop.item, "functions": functions}],
    }
    if conditions:
        pool["conditions"] = conditions
    return pool


def loot_table_json(drops: tuple[Drop, ...]) -> dict[str, object]:
    """A creature's loot table: one pool per drop."""
    return {"type": "minecraft:entity", "pools": [drop_pool(drop) for drop in drops]}


def recipe_json(recipe: Recipe) -> dict[str, object]:
    """The recipe file."""
    return {
        "type": "minecraft:crafting_shaped",
        "category": recipe.category,
        "pattern": list(recipe.pattern),
        "key": {symbol: {"item": item} for symbol, item in recipe.key.items()},
        "result": {"id": mod(recipe.result), "count": recipe.count},
    }


def advancement_json(recipe: Recipe) -> dict[str, object]:
    """The hidden advancement that unlocks the recipe when the player gets its key material or already has it."""
    recipe_id = mod(recipe.result)
    return {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_material": {
                "trigger": "minecraft:inventory_changed",
                "conditions": {"items": [{"items": recipe.unlock}]},
            },
            "has_the_recipe": {
                "trigger": "minecraft:recipe_unlocked",
                "conditions": {"recipe": recipe_id},
            },
        },
        "requirements": [["has_material", "has_the_recipe"]],
        "rewards": {"recipes": [recipe_id]},
    }


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse command line arguments."""
    parser = argparse.ArgumentParser(description="Generate the summoner expansion data files.")
    parser.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES,
                        help="src/main/resources directory (default: %(default)s)")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Entry point. Returns the process exit code."""
    args = parse_args(argv)
    data = args.resources / "data" / MOD_ID
    try:
        for recipe in RECIPES + WARRIOR_RECIPES + WHIP_RECIPES + MATERIAL_RECIPES:
            recipe.validate()
            write_json(data / "recipe" / f"{recipe.result}.json", recipe_json(recipe))
            write_json(data / "advancement" / "recipes" / "combat" / f"{recipe.result}.json",
                       advancement_json(recipe))
        for kind, items in ACCESSORY_KINDS.items():
            tag_path = data / "tags" / "item" / "accessory" / f"{kind}.json"
            write_json(tag_path, merged_tag(tag_path, [mod(item) for item in items]))
        for creature, drops in LOOT.items():
            for drop in drops:
                drop.validate()
            write_json(data / "loot_table" / "entities" / f"{creature}.json", loot_table_json(drops))
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    recipes = len(RECIPES) + len(WARRIOR_RECIPES) + len(WHIP_RECIPES) + len(MATERIAL_RECIPES)
    print(f"wrote {2 * recipes + len(LOOT) + len(ACCESSORY_KINDS)} files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
