package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;

/**
 * Serpent Lash: a lash of turquoise scales with a snake's head at its tip. Every crack bites with soap venom
 * ({@link WhipEffects#SOAP_VENOM}), longer and stronger as its Serpent Mark stacks up (up to three); the player's
 * minions hit envenomed creatures it marked harder still.
 *
 * <p><b>Serpent Coil</b> (ability): the lash snaps round the creature the player aims at and binds it in coils of
 * light: it is held fast and envenomed to the full, and the coils tighten twice more, crushing it.
 */
public final class SerpentLash extends WhipBehavior {

    public static final double LENGTH = 5.0;
    private static final int COLOR = 0x2FC9A4;
    private static final int GOLD = 0xE8C050;
    private static final double SPECIAL_REACH = 10.0;
    /** Venom: ticks at one stack and per stack more; its level is the stacks less one. */
    private static final int VENOM_TICKS = 60;
    private static final int VENOM_TICKS_PER_STACK = 30;
    /** Ticks the coils hold their creature. */
    private static final int BIND_TICKS = 50;
    /** Extra damage share minions deal an envenomed creature per stack of the mark. */
    private static final float ENVENOMED_BONUS = 0.05f;

    public SerpentLash() {
        super(LENGTH, MarkType.SERPENT, COLOR, GOLD);
    }

    /** Makes minions hit envenomed creatures wearing the Serpent Mark harder. Call once at start-up. */
    public static void registerMarkEffects() {
        MinionMarks.bonus(MarkType.SERPENT, (target, mark) ->
                target.hasStatusEffect(WhipEffects.SOAP_VENOM) ? ENVENOMED_BONUS * mark.stacks() : 0.0f);
    }

    @Override
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        MinionMarks.Mark mark = MinionMarks.apply(hit.world(), hit.player(), target, MarkType.SERPENT, 1);
        envenom(hit, target, mark.stacks());
    }

    /** Bites {@code target} with venom worth {@code stacks} stacks (it never weakens venom already there). */
    private static void envenom(WarriorCombat.Context hit, LivingEntity target, int stacks) {
        int level = Math.max(0, stacks - 1);
        target.addStatusEffect(new StatusEffectInstance(WhipEffects.SOAP_VENOM,
                VENOM_TICKS + VENOM_TICKS_PER_STACK * stacks, level), hit.player());
        Vec3d at = middle(target);
        hit.world().spawnParticles(ParticleTypes.ITEM_SLIME, at.x, at.y, at.z, hit.particles(4 + 2 * stacks), 0.3,
                0.3, 0.3, 0.05);
        WarriorFx.burst(hit.world(), at, WarriorFx.dust(COLOR, 0.8f), 6, 0.3, 0.02);
    }

    @Override
    protected void special(WarriorCombat.Context hit, int strike, boolean last) {
        LivingEntity target = strike == 0 ? aimed(hit, SPECIAL_REACH) : hit.focus();
        if (target == null) {
            if (strike == 0) {
                CombatWaves.burst(hit.world(), hit.player().getEyePos().add(hit.facing().multiply(LENGTH)), 1.0,
                        COLOR, GOLD, 0.6f);
            }
            return;
        }
        Vec3d at = middle(target);
        if (strike == 0) {
            hit.focus(target);
            CombatWaves.coil(hit.world(), target.getPos(), target.getHeight(), target.getWidth() * 0.5 + 0.35,
                    COLOR, GOLD, 1.0f);
            CombatWaves.cut(hit.world(), WarriorFx.chest(hit.player()), at, COLOR, GOLD, 0.7f);
            if (hit.hit(target, 1.3f, 0.0)) {
                MinionMarks.Mark mark = MinionMarks.apply(hit.world(), hit.player(), target, MarkType.SERPENT,
                        MarkType.SERPENT.maxStacks());
                envenom(hit, target, mark.stacks());
            }
        } else {
            // The coils tighten: a crushing squeeze, harder on the last.
            hit.hit(target, last ? 0.9f : 0.5f, 0.0);
            CombatWaves.pulse(hit.world(), at, new Vec3d(0.0, 1.0, 0.0), target.getWidth() + 0.8, GOLD, COLOR,
                    last ? 0.9f : 0.6f);
            WarriorFx.ring(hit.world(), at, target.getWidth() * 0.5 + 0.4, WarriorFx.dust(GOLD, 0.7f), 14, 0.0);
        }
        // Held fast while the coils are on it (a boss only slowed).
        WhipTargets.hinder(target, StatusEffects.SLOWNESS, BIND_TICKS, 4, hit.player());
        if (!WhipTargets.isBoss(target)) {
            target.setVelocity(0.0, Math.min(0.0, target.getVelocity().y), 0.0);
            target.velocityModified = true;
        }
        if (last) {
            CombatWaves.burst(hit.world(), at, 1.4, COLOR, GOLD, 0.9f);
            hit.shake(0.3f);
        }
    }
}
