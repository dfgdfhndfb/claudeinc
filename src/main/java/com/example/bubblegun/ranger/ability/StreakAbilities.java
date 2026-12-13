package com.example.bubblegun.ranger.ability;

import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.FieldKind;
import com.example.bubblegun.ranger.core.ProjectileTraits.FieldSpawn;
import com.example.bubblegun.ranger.entity.RangerFieldEntity;
import com.example.bubblegun.summoner.whip.WhipEffects;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;

/**
 * Mechanics built up hit by hit on one target: Frostline's deepening chill, Emberstorm's bursts and the Serpent
 * Assault Rifle's venom stacks.
 */
final class StreakAbilities {

    /** Frostline: hits in a row per extra level of slowness. */
    static final int FROST_HITS_PER_LEVEL = 4;
    /** Frostline: the deepest slowness, IV. */
    static final int FROST_MAX_AMPLIFIER = 3;
    private static final int FROST_TICKS = 40;
    /** Emberstorm: every this many hits on a target sets off a burst. */
    static final int EMBER_EVERY = 6;
    private static final float EMBER_BURST_RADIUS = 1.8f;
    private static final int EMBER_BURST_TICKS = 10;
    private static final float EMBER_BURST_DAMAGE = 1.5f;
    /** Serpent rifle: venom stacks up to five (amplifier 4), one more every two hits. */
    static final int VENOM_MAX_AMPLIFIER = 4;
    private static final int VENOM_TICKS = 100;

    private StreakAbilities() {
    }

    /** Frostline: hits in a row on one target deepen its slowness up to IV. */
    static final class Frostline implements RangerAbility {

        @Override
        public void onHit(HitContext context) {
            int streak = context.state().streaks().hit(context.target().getUuid(), context.now());
            int amplifier = Math.min(FROST_MAX_AMPLIFIER, 1 + streak / FROST_HITS_PER_LEVEL);
            context.target().addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, FROST_TICKS,
                    amplifier), context.player());
        }
    }

    /** Emberstorm: every sixth hit on one target bursts into burning bubbles around it. */
    static final class Emberstorm implements RangerAbility {

        @Override
        public void onHit(HitContext context) {
            int streak = context.state().streaks().hit(context.target().getUuid(), context.now());
            if (streak % EMBER_EVERY == 0) {
                RangerFieldEntity.open(context.world(), context.player(),
                        new FieldSpawn(FieldKind.EMBER_BURST, EMBER_BURST_RADIUS, EMBER_BURST_TICKS, 0.0f),
                        context.target().getPos().add(0.0, context.target().getHeight() * 0.5, 0.0),
                        context.damage() * EMBER_BURST_DAMAGE, Element.EMBER, context.spec().id(), null);
            }
        }
    }

    /** Serpent Assault Rifle: every second hit on one target adds a stack of soap venom, up to five. */
    static final class SerpentVenom implements RangerAbility {

        @Override
        public void onHit(HitContext context) {
            int streak = context.state().streaks().hit(context.target().getUuid(), context.now());
            int amplifier = Math.min(VENOM_MAX_AMPLIFIER, (streak - 1) / 2);
            context.target().addStatusEffect(new StatusEffectInstance(WhipEffects.SOAP_VENOM, VENOM_TICKS,
                    amplifier), context.player());
        }
    }
}
