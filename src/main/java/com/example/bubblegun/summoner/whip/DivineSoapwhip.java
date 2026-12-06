package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * Divine Soapwhip: a whip of pure soap light, white and gold with rainbow sheens and rings of light. Every crack
 * that lands puts a Divine Mark on its creature and washes it clean of every blessing it had (strength, regeneration,
 * resistance and the like), and blesses the player's minions instead with speed, strength and keener blows; now and
 * then it bursts in a bubble flash that strikes what stands near.
 *
 * <p><b>Divine Judgment</b> (ability): a great seal of light opens in the sky over the aimed spot and on the ground
 * under it, and the heavens strike every creature under it five times, the last strike hardest.
 */
public final class DivineSoapwhip extends WhipBehavior {

    public static final double LENGTH = 6.0;
    private static final int COLOR = 0xFFE7A0;
    private static final int WHITE = 0xFFFFFF;
    private static final float FLASH_CHANCE = 0.3f;
    private static final double FLASH_RADIUS = 1.6;
    private static final float FLASH_SHARE = 0.3f;
    private static final float DAMAGE_BLESSING = 0.15f;
    private static final float SPEED_BLESSING = 0.15f;
    private static final float CRIT_BLESSING = 0.1f;
    private static final int BLESSING_TICKS = 100;
    private static final double SPECIAL_REACH = 18.0;
    private static final double JUDGMENT_AHEAD = 8.0;
    private static final double SEAL_RADIUS = 6.5;
    private static final double SEAL_HEIGHT = 7.0;
    private static final int MAX_JUDGED = 10;

    public DivineSoapwhip() {
        super(LENGTH, MarkType.DIVINE, COLOR, WHITE);
    }

    @Override
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        super.onLash(hit, move, target);
        cleanse(target);
        MinionOrders.buff(hit.player(), MinionOrders.Buff.DAMAGE, DAMAGE_BLESSING, BLESSING_TICKS);
        MinionOrders.buff(hit.player(), MinionOrders.Buff.SPEED, SPEED_BLESSING, BLESSING_TICKS);
        MinionOrders.buff(hit.player(), MinionOrders.Buff.CRIT, CRIT_BLESSING, BLESSING_TICKS);
        Vec3d at = middle(target);
        hit.world().spawnParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, hit.particles(5), 0.3, 0.3, 0.3, 0.04);
        if (hit.player().getRandom().nextFloat() < FLASH_CHANCE) {
            CombatWaves.flash(hit.world(), at, FLASH_RADIUS, WHITE, COLOR, 0.8f);
            CombatWaves.burst(hit.world(), at, FLASH_RADIUS, COLOR, WHITE, 0.6f);
            for (LivingEntity near : hit.around(at, FLASH_RADIUS)) {
                if (near != target) {
                    hit.hit(near, FLASH_SHARE, 0.2, at);
                }
            }
        }
    }

    /** Washes a creature clean of every blessing (beneficial effect) on it. */
    private static void cleanse(LivingEntity target) {
        List<RegistryEntry<StatusEffect>> blessings = new ArrayList<>();
        for (StatusEffectInstance effect : target.getStatusEffects()) {
            if (effect.getEffectType().value().getCategory() == StatusEffectCategory.BENEFICIAL) {
                blessings.add(effect.getEffectType());
            }
        }
        for (RegistryEntry<StatusEffect> blessing : blessings) {
            target.removeStatusEffect(blessing);
        }
    }

    @Override
    protected void special(WarriorCombat.Context hit, int strike, boolean last) {
        if (strike == 0) {
            LivingEntity aimed = aimed(hit, SPECIAL_REACH);
            if (aimed != null) {
                hit.focus(aimed);
            }
        }
        LivingEntity focus = hit.focus();
        Vec3d spot = focus != null ? focus.getPos() : landing(hit, null, JUDGMENT_AHEAD);
        Vec3d sky = spot.add(0.0, SEAL_HEIGHT, 0.0);
        if (strike == 0) {
            CombatWaves.seal(hit.world(), sky, new Vec3d(0.0, -1.0, 0.0), SEAL_RADIUS, COLOR, WHITE, 1.0f);
            CombatWaves.seal(hit.world(), spot.add(0.0, 0.05, 0.0), new Vec3d(0.0, 1.0, 0.0), SEAL_RADIUS, COLOR,
                    WHITE, 0.7f);
            CombatWaves.flash(hit.world(), sky, 2.0, WHITE, COLOR, 1.0f);
            return;
        }
        List<LivingEntity> judged = hit.around(spot.add(0.0, 1.0, 0.0), SEAL_RADIUS);
        for (int index = 0; index < Math.min(MAX_JUDGED, judged.size()); index++) {
            LivingEntity target = judged.get(index);
            Vec3d at = middle(target);
            CombatWaves.cut(hit.world(), new Vec3d(at.x, sky.y, at.z), at, WHITE, COLOR, last ? 1.2f : 0.9f);
            CombatWaves.flash(hit.world(), at, last ? 1.8 : 1.1, COLOR, WHITE, last ? 1.0f : 0.7f);
            if (hit.hit(target, last ? 1.6f : 0.75f, last ? 0.5 : 0.1, new Vec3d(at.x, sky.y, at.z))) {
                MinionMarks.apply(hit.world(), hit.player(), target, MarkType.DIVINE, 1);
                cleanse(target);
            }
        }
        if (judged.isEmpty()) {
            CombatWaves.cut(hit.world(), sky, spot, WHITE, COLOR, 0.8f);
        }
        if (last) {
            CombatWaves.burst(hit.world(), spot.add(0.0, 1.0, 0.0), SEAL_RADIUS * 0.7, COLOR, WHITE, 1.1f);
            CombatWaves.ground(hit.world(), spot, SEAL_RADIUS, COLOR, WHITE, 1.0f);
            hit.shake(0.7f);
        }
    }
}
