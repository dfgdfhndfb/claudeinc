package com.example.bubblegun.summon;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.entity.EntityType;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * One kind of minion a summoner weapon can summon.
 *
 * @param id     short name, used for the translation key {@code minion.bubblegun.<id>}
 * @param type   the minion entity type; a supplier, because entity types are registered after the items
 * @param damage   base damage of one hit, shown in the tooltip
 * @param slotCost how many minion slots one minion of this kind takes
 */
public record MinionVariant(String id, Supplier<? extends EntityType<? extends MinionEntity>> type, float damage,
                            int slotCost) {

    public MinionVariant {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        if (id.isBlank()) {
            throw new IllegalArgumentException("a minion variant needs a name");
        }
        if (damage < 0.0f) {
            throw new IllegalArgumentException("damage must not be negative, got " + damage);
        }
        if (slotCost < 1) {
            throw new IllegalArgumentException("a minion takes at least one slot, got " + slotCost);
        }
    }

    /** A variant taking one minion slot. */
    public MinionVariant(String id, Supplier<? extends EntityType<? extends MinionEntity>> type, float damage) {
        this(id, type, damage, 1);
    }

    /** Translation key of the variant's display name. */
    public String translationKey() {
        return "minion." + BubbleGunMod.MOD_ID + "." + id;
    }
}
