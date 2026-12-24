package com.example.bubblegun.client.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ranger.RangerLooks;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.example.bubblegun.ranger.core.RangerSpecs;
import com.example.bubblegun.ranger.core.RangerWeaponSpec;
import com.example.bubblegun.visual.WeaponVisuals;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Which ranger weapon an item is, found by its id in {@link RangerRoster} (the contract's single source of ids), its
 * numbers in {@link RangerSpecs} and its colours in {@link RangerLooks}. Looked up once per item and remembered.
 */
@Environment(EnvType.CLIENT)
public final class RangerHeld {

    /**
     * A ranger weapon as the client sees it.
     *
     * @param entry its roster entry (id, category, rarity)
     * @param spec  its numbers
     * @param item  the item
     */
    public record Weapon(RangerRoster.Entry entry, RangerWeaponSpec spec, Item item) {

        /** The weapon's id ({@code bubblewood_bow}). */
        public String id() {
            return entry.id();
        }

        /** Its glow colour, 0xFF_RRGGBB (muzzle flashes, charge, the HUD). */
        public int accent() {
            WeaponVisuals.Look look = RangerLooks.of(entry.id());
            return 0xFF000000 | (look == null ? DEFAULT_ACCENT : look.accent());
        }

        /** Its second colour, 0xFF_RRGGBB. */
        public int secondary() {
            WeaponVisuals.Look look = RangerLooks.of(entry.id());
            return 0xFF000000 | (look == null ? DEFAULT_SECONDARY : look.secondary());
        }
    }

    /** Colours of a weapon without a look of its own: soap blue on foam white. */
    private static final int DEFAULT_ACCENT = 0x7FE6F5;
    private static final int DEFAULT_SECONDARY = 0xE4F4FF;

    /** Items looked up so far; items that are not ranger weapons map to an empty result. */
    private static final Map<Item, Optional<Weapon>> BY_ITEM = new IdentityHashMap<>();

    private RangerHeld() {
    }

    /** The ranger weapon an item is, or null. */
    @Nullable
    public static Weapon of(Item item) {
        return BY_ITEM.computeIfAbsent(item, RangerHeld::lookUp).orElse(null);
    }

    /** The ranger weapon a stack holds, or null. */
    @Nullable
    public static Weapon of(ItemStack stack) {
        return stack.isEmpty() ? null : of(stack.getItem());
    }

    /** The ranger weapon an entity holds in its main hand, or null. */
    @Nullable
    public static Weapon held(@Nullable Entity entity) {
        return entity instanceof LivingEntity living ? of(living.getMainHandStack()) : null;
    }

    /** The ranger weapon with this raw item id (as sent in {@code RangerEventPayload}), or null. */
    @Nullable
    public static Weapon byRawId(int rawId) {
        Item item = Registries.ITEM.get(rawId);
        return item == null ? null : of(item);
    }

    private static Optional<Weapon> lookUp(Item item) {
        Identifier id = Registries.ITEM.getId(item);
        if (!BubbleGunMod.MOD_ID.equals(id.getNamespace())) {
            return Optional.empty();
        }
        Optional<RangerRoster.Entry> entry = RangerRoster.find(id.getPath());
        Optional<RangerWeaponSpec> spec = RangerSpecs.find(id.getPath());
        if (entry.isEmpty() || spec.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Weapon(entry.get(), spec.get(), item));
    }
}
