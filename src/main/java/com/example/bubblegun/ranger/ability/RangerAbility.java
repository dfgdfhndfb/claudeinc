package com.example.bubblegun.ranger.ability;

import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.RangerWeaponSpec;
import com.example.bubblegun.ranger.core.ShotPlan;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.List;

/**
 * A weapon's own mechanic, where its {@link com.example.bubblegun.ranger.core.ProjectileTraits} alone cannot say
 * it: something every few shots, something built up hit by hit, a gauge, a special attack. Runs on the server only;
 * every method has a neutral default, so a mechanic implements just what it needs.
 */
public interface RangerAbility {

    /** A weapon with no mechanic beyond its traits. */
    RangerAbility NONE = new RangerAbility() {
    };

    /**
     * A shot about to be fired.
     *
     * @param player    the shooter
     * @param spec      the weapon
     * @param state     what the weapon's mechanic remembers
     * @param ammo      the ammunition fired
     * @param shotIndex the weapon's shot counter, counting this shot (1 for the first after drawing)
     * @param now       the server tick
     */
    record ShotContext(ServerPlayerEntity player, ServerWorld world, RangerWeaponSpec spec, AbilityState state,
                       AmmoKind ammo, int shotIndex, long now) {
    }

    /**
     * One of the weapon's own projectiles struck a creature.
     *
     * @param damage the damage dealt
     */
    record HitContext(ServerPlayerEntity player, ServerWorld world, RangerWeaponSpec spec, AbilityState state,
                      LivingEntity target, float damage, long now) {
    }

    /** Changes the projectiles of a shot before they are fired (more, fewer, other traits). */
    default List<ShotPlan.Projectile> beforeShot(ShotContext context, List<ShotPlan.Projectile> projectiles) {
        return projectiles;
    }

    /** After a shot's projectiles were fired. */
    default void afterShot(ShotContext context, ShotPlan plan) {
    }

    /** After one of the weapon's own projectiles struck a creature. */
    default void onHit(HitContext context) {
    }

    /** Whether the special attack may be used now (besides its cooldown). */
    default boolean canUseSpecial(AbilityState state, long now) {
        return true;
    }

    /** Whether the special attack fires a round, so needs one in the inventory. */
    default boolean specialNeedsAmmo() {
        return false;
    }

    /** The special attack. */
    default void special(ShotContext context) {
    }

    /** The weapon's own gauge 0..1 for the HUD (0 if it has none). */
    default float gauge(AbilityState state, int shotsFired, long now) {
        return 0.0f;
    }
}
