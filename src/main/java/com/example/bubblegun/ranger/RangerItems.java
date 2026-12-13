package com.example.bubblegun.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.RangerSpecs;
import com.example.bubblegun.ranger.core.RangerWeaponSpec;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The ranger's items: the fifty weapons (ids from {@code RangerRoster}), the 31 kinds of ammunition (ids from
 * {@link AmmoKind}) and the class's new crafting materials. Materials the summoner already brought (bubble crystal,
 * dense foam, amber essence, rainbow dust, pearl fragment, abyssal gel, celestial droplet, dragon scale, hydra
 * essence, chrono fragment, sovereign core) are reused from {@code SummonerMaterials}.
 */
public final class RangerItems {

    private static final Map<String, RangerWeaponItem> WEAPONS_BY_ID = new LinkedHashMap<>();
    private static final Map<AmmoKind, RangerAmmoItem> AMMO_BY_KIND = new EnumMap<>(AmmoKind.class);

    /** Ice that never melts, for the frost weapons. */
    public static final Item FROST_CORE = material("frost_core", Rarity.UNCOMMON);
    /** A fang of a soap serpent, for the venom weapons. */
    public static final Item SERPENT_FANG = material("serpent_fang", Rarity.UNCOMMON);
    /** Ghostly essence for weapons that pass through things. */
    public static final Item PHANTOM_ESSENCE = material("phantom_essence", Rarity.RARE);
    /** A bubble folded into itself: the heart of the singularity weapons. */
    public static final Item BUBBLE_SINGULARITY_CORE = material("bubble_singularity_core", Rarity.EPIC);

    /** The new materials, in progression order. */
    public static final List<Item> MATERIALS = List.of(FROST_CORE, SERPENT_FANG, PHANTOM_ESSENCE,
            BUBBLE_SINGULARITY_CORE);

    /** The weapons, in roster order (bows, crossbows, pistols, rifles, sniper rifles). */
    public static final List<Item> WEAPONS;
    /** The ammunition, basic rounds first. */
    public static final List<Item> AMMO;

    static {
        List<Item> weapons = new ArrayList<>();
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            RangerWeaponItem item = Registry.register(Registries.ITEM, Identifier.of(BubbleGunMod.MOD_ID, spec.id()),
                    new RangerWeaponItem(spec));
            WEAPONS_BY_ID.put(spec.id(), item);
            weapons.add(item);
        }
        WEAPONS = Collections.unmodifiableList(weapons);
        List<Item> ammo = new ArrayList<>();
        for (AmmoKind kind : AmmoKind.values()) {
            RangerAmmoItem item = Registry.register(Registries.ITEM, Identifier.of(BubbleGunMod.MOD_ID, kind.id()),
                    new RangerAmmoItem(kind));
            AMMO_BY_KIND.put(kind, item);
            ammo.add(item);
        }
        AMMO = Collections.unmodifiableList(ammo);
    }

    private RangerItems() {
    }

    private static Item material(String name, Rarity rarity) {
        return Registry.register(Registries.ITEM, Identifier.of(BubbleGunMod.MOD_ID, name),
                new Item(new Item.Settings().rarity(rarity)));
    }

    /** The weapon item with this id, or {@code null}. */
    @Nullable
    public static RangerWeaponItem weapon(String id) {
        return WEAPONS_BY_ID.get(id);
    }

    /** The item of an ammunition kind. */
    public static RangerAmmoItem ammo(AmmoKind kind) {
        return AMMO_BY_KIND.get(kind);
    }

    /** Registers the items (via class loading). */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered {} ranger weapons, {} kinds of ammunition and {} materials",
                WEAPONS.size(), AMMO.size(), MATERIALS.size());
    }
}
