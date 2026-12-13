package com.example.bubblegun.ranger;

import com.example.bubblegun.ModAttributes;
import com.example.bubblegun.ranger.core.RangerStats;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.entry.RegistryEntry;

/**
 * Reads a player's ranger attributes ({@code bubblegun:ranged_damage} and the rest, registered in
 * {@link ModAttributes}) into {@link RangerStats}. Works on both sides: the attributes are synced, so the client
 * predicts with the same numbers the server fires with.
 */
public final class RangerAttributes {

    private RangerAttributes() {
    }

    /** The player's ranger attributes right now. */
    public static RangerStats of(PlayerEntity player) {
        return new RangerStats(
                value(player, ModAttributes.RANGED_DAMAGE, 1.0),
                value(player, ModAttributes.RANGED_CRIT_CHANCE, RangerStats.BASE_CRIT_CHANCE),
                value(player, ModAttributes.PROJECTILE_VELOCITY, 1.0),
                value(player, ModAttributes.RELOAD_SPEED, 1.0),
                value(player, ModAttributes.DRAW_SPEED, 1.0),
                value(player, ModAttributes.ACCURACY, 1.0),
                Math.round(value(player, ModAttributes.PROJECTILE_PENETRATION, 0.0)),
                value(player, ModAttributes.AMMO_EFFICIENCY, 0.0),
                value(player, ModAttributes.SPECIAL_AMMO_DAMAGE, 1.0),
                value(player, ModAttributes.CHARGED_SHOT_DAMAGE, 1.0));
    }

    /** One attribute, or {@code fallback} if the player somehow lacks it (another mod replaced the container). */
    private static float value(PlayerEntity player, RegistryEntry<EntityAttribute> attribute, double fallback) {
        return (float) (player.getAttributeInstance(attribute) != null ? player.getAttributeValue(attribute)
                : fallback);
    }
}
