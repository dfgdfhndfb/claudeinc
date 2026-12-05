package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMastery;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.WeaponBehavior;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Serpent Chainblade: a short heavy handle, a long metal chain with small glowing inserts between its links, and a
 * curved sickle blade at its end, dark violet with turquoise veins. Every move sends the blade out on its chain
 * ({@link ChainBladeEntity}): lashes along an arc to either side, a spin with the chain at full length, a throw
 * that hooks a light foe and drags it back, a vertical lash from the air, and a charged spin that reaches farther
 * the longer it was held. A new move pulls back a blade still out and sends it again at once.
 *
 * <p><b>Serpent Bind</b> (special): the chain shoots at the foe under the crosshair and wraps around it. It is
 * slowed; a small foe is then pulled in to the player, a large one only slowed harder. With nobody in sight the
 * chain is thrown straight ahead and hooks what it meets.
 */
public final class SerpentChainblade implements WeaponBehavior {

    public static final WarriorWeaponSpec SPEC = WarriorSpecs.SERPENT_CHAINBLADE;

    private static final int VIOLET = 0x9A4BE0;
    private static final int TURQUOISE = 0x40E8D8;
    private static final double CHAIN_LENGTH = 4.5;
    private static final double BIND_RANGE = 12.0;
    private static final double MASTER_BIND_RANGE = 15.0;
    private static final double BIND_AIM_ANGLE = 25.0;
    private static final double RECALL_RANGE = 32.0;

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        ServerWorld world = hit.world();
        ServerPlayerEntity player = hit.player();
        if (move != WarriorMove.EQUIP && move != WarriorMove.CHARGE) {
            recall(world, player);
        }
        switch (move) {
            case EQUIP -> WarriorFx.burst(world, player.getPos().add(0.0, 1.0, 0.0),
                    WarriorFx.dust(VIOLET, 0.8f), 8, 0.4, 0.02);
            case COMBO_1 -> ChainBladeEntity.arc(world, player, hit.weapon(), move, false, -1.25, 1.3, CHAIN_LENGTH,
                    6, 0.25, 1.0f, 0.3);
            case COMBO_2 -> ChainBladeEntity.arc(world, player, hit.weapon(), move, false, 1.25, -1.3, CHAIN_LENGTH,
                    6, -0.15, 1.0f, 0.3);
            case COMBO_3 -> ChainBladeEntity.arc(world, player, hit.weapon(), move, false, 0.0, Math.PI * 2.5,
                    CHAIN_LENGTH - 0.5, 12, 0.3, 1.2f, 0.5);
            case COMBO_4 -> ChainBladeEntity.toss(world, player, hit.weapon(), move, 9.0, 6, true, 1.3f, 0.2);
            case AIR -> ChainBladeEntity.arc(world, player, hit.weapon(), move, true, 1.2, -1.0, CHAIN_LENGTH, 6,
                    0.0, 1.2f, 0.4);
            case CHARGED -> {
                ChainBladeEntity.arc(world, player, hit.weapon(), move, false, 0.0, Math.PI * 4.0,
                        4.0 + 2.0 * power, 16, 0.3, 1.0f + 1.5f * power, 0.6 + 0.6 * power);
                if (power >= 1.0f) {
                    hit.shake(0.2f);
                }
            }
            case SPECIAL -> serpentBind(hit, move);
            case COUNTER -> ChainBladeEntity.arc(world, player, hit.weapon(), move, false, -0.8, 0.9,
                    CHAIN_LENGTH - 0.5, 4, 0.1, 1.5f, 0.5);
            default -> {
                // Charging, blocking and flashes have no impact of their own.
            }
        }
    }

    /** Serpent Bind: the chain at the foe under the crosshair, or thrown ahead if there is none. */
    private static void serpentBind(WarriorCombat.Context hit, WarriorMove move) {
        boolean master = hit.masteryLevel() >= WarriorMastery.MAX_LEVEL;
        double range = master ? MASTER_BIND_RANGE : BIND_RANGE;
        LivingEntity target = aimed(hit, range);
        ChainBladeEntity.bind(hit.world(), hit.player(), hit.weapon(), move, target, range, master ? 2.0f : 1.6f,
                0.3);
        Vec3d at = hit.player().getEyePos().add(hit.look());
        WarriorFx.burst(hit.world(), at, WarriorFx.dust(TURQUOISE, 1.0f), 10, 0.2, 0.05);
    }

    /** The nearest foe within a narrow cone around the crosshair. */
    @Nullable
    private static LivingEntity aimed(WarriorCombat.Context hit, double range) {
        List<LivingEntity> ahead = hit.sweep(range, BIND_AIM_ANGLE);
        return ahead.isEmpty() ? null : ahead.get(0);
    }

    /** Pulls back a blade still out on its chain, so the next move can send it again. */
    private static void recall(ServerWorld world, ServerPlayerEntity player) {
        world.getEntitiesByClass(ChainBladeEntity.class, player.getBoundingBox().expand(RECALL_RANGE),
                blade -> blade.getOwner() == player).forEach(ChainBladeEntity::discard);
    }

    @Override
    public void chargeTick(WarriorCombat.Context hit, float charge) {
        if (hit.player().age % 2 != 0) {
            return;
        }
        // The chain whirls overhead: sparks circling above the player, wider as the charge builds.
        Vec3d center = hit.player().getPos().add(0.0, hit.player().getHeight() + 0.4, 0.0);
        double angle = hit.player().age * 0.8;
        double radius = 0.8 + 1.2 * charge;
        Vec3d at = center.add(Math.cos(angle) * radius, 0.0, Math.sin(angle) * radius);
        WarriorFx.burst(hit.world(), at, WarriorFx.dust(charge >= 1.0f ? TURQUOISE : VIOLET, 0.9f), 2, 0.05, 0.0);
    }
}
