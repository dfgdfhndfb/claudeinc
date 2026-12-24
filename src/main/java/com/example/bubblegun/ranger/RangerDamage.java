package com.example.bubblegun.ranger;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The ranger's damage type, {@code bubblegun:ranger_shot} (defined in {@code data/bubblegun/damage_type/}): a
 * projectile hit, tagged {@code minecraft:is_projectile} (projectile protection works against it) and
 * {@code minecraft:no_knockback} (the ranger code pushes targets itself, by its own knockback numbers).
 */
public final class RangerDamage {

    /** The damage type's key. */
    public static final RegistryKey<DamageType> SHOT = RegistryKey.of(RegistryKeys.DAMAGE_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, "ranger_shot"));

    private RangerDamage() {
    }

    /**
     * A ranger hit.
     *
     * @param source   what struck (a projectile, field or critter), or {@code null} if the shooter struck directly
     * @param attacker the shooter
     */
    public static DamageSource shot(ServerWorld world, @Nullable Entity source, @Nullable Entity attacker) {
        return new DamageSource(world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(SHOT),
                source, attacker);
    }
}
