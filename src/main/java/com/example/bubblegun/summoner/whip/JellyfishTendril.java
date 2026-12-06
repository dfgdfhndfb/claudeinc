package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.summoner.SummonerEffects;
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
 * Jellyfish Tendril: a see-through violet tentacle veined with light. Every crack shocks what it hits
 * ({@link SummonerEffects#SHOCKED}) and may slow it; its Jelly Mark makes the player's minions attack it faster.
 *
 * <p><b>Electric Bloom</b> (ability): round the creature the player aims at (or the spot ahead) a flower of
 * lightning tendrils opens and discharges three times into everything near, shocking, slowing and marking it.
 */
public final class JellyfishTendril extends WhipBehavior {

    public static final double LENGTH = 5.0;
    private static final int COLOR = 0x9C7CFF;
    private static final int BLUE = 0x6ED8FF;
    private static final double SPECIAL_REACH = 10.0;
    private static final double BLOOM_AHEAD = 6.0;
    private static final double BLOOM_RADIUS = 3.5;
    private static final int SHOCK_TICKS = 60;
    /** Chance a crack slows what it hits, and for how long. */
    private static final float SLOW_CHANCE = 0.35f;
    private static final int SLOW_TICKS = 40;

    public JellyfishTendril() {
        super(LENGTH, MarkType.JELLY, COLOR, BLUE);
    }

    @Override
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        super.onLash(hit, move, target);
        shock(hit, target, 0);
        if (hit.player().getRandom().nextFloat() < SLOW_CHANCE) {
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, SLOW_TICKS, 0), hit.player());
        }
    }

    private static void shock(WarriorCombat.Context hit, LivingEntity target, int level) {
        target.addStatusEffect(new StatusEffectInstance(SummonerEffects.SHOCKED, SHOCK_TICKS, level), hit.player());
        Vec3d at = middle(target);
        hit.world().spawnParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, hit.particles(8), 0.3, 0.4, 0.3,
                0.2);
    }

    @Override
    protected void special(WarriorCombat.Context hit, int strike, boolean last) {
        Vec3d center;
        if (strike == 0) {
            LivingEntity aimed = aimed(hit, SPECIAL_REACH);
            if (aimed != null) {
                hit.focus(aimed);
            }
            center = landing(hit, aimed, BLOOM_AHEAD);
            CombatWaves.bloom(hit.world(), center.add(0.0, 0.6, 0.0), BLOOM_RADIUS, COLOR, BLUE, 1.0f);
        } else {
            LivingEntity focus = hit.focus();
            center = focus != null ? focus.getPos() : landing(hit, null, BLOOM_AHEAD);
        }
        Vec3d heart = center.add(0.0, 0.8, 0.0);
        CombatWaves.burst(hit.world(), heart, BLOOM_RADIUS * (last ? 0.8 : 0.5), BLUE, COLOR, last ? 0.9f : 0.6f);
        WarriorFx.ring(hit.world(), heart, BLOOM_RADIUS * 0.7, WarriorFx.dust(BLUE, 0.8f), 16, 0.05);
        hit.world().spawnParticles(ParticleTypes.ELECTRIC_SPARK, heart.x, heart.y, heart.z, hit.particles(20),
                BLOOM_RADIUS * 0.4, 0.6, BLOOM_RADIUS * 0.4, 0.3);
        for (LivingEntity target : hit.around(heart, BLOOM_RADIUS)) {
            if (hit.hit(target, last ? 1.0f : 0.7f, 0.1, heart)) {
                MinionMarks.apply(hit.world(), hit.player(), target, MarkType.JELLY, 1);
                shock(hit, target, last ? 1 : 0);
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, SLOW_TICKS * 2, 1),
                        hit.player());
            }
        }
        if (last) {
            hit.shake(0.25f);
        }
    }
}
