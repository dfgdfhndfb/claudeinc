package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.entity.SoapPuddles;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.UltimateConfig;
import com.example.bubblegun.ultimate.core.OceanWave;
import com.example.bubblegun.ultimate.world.SolutionPools;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.WeaponBehavior;
import com.example.bubblegun.warrior.tide.OceanPressure;
import com.example.bubblegun.warrior.tide.TideHits;
import com.example.bubblegun.warrior.tide.TideMessages;
import com.example.bubblegun.warrior.tide.TidePressure;
import com.example.bubblegun.warrior.tide.TideRules;
import com.example.bubblegun.warrior.tide.TideStage;
import com.example.bubblegun.warrior.tide.TideSynergies;
import com.example.bubblegun.warrior.tide.TideTasks;
import com.example.bubblegun.warrior.tide.TideWeaponEvents;
import com.example.bubblegun.warrior.tide.WorldTidebreaker;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * TIDAL BREAKER — the Hammer of the Endless Ocean, the warrior's legendary ocean hammer: a massive two-handed head of
 * dark sea-metal round a churning water core that glows with its Ocean Pressure.
 *
 * <ul>
 *   <li><b>Light attack</b> (combo 1-3): fast side swings for a hammer, a short water arc, a local splash (wider
 *       and hurting from {@link TideRules#LIGHT_ENHANCED} stacks).</li>
 *   <li><b>Heavy attack</b> (combo 4): a two-handed overhead, water rings and a wave after the impact (hurting and
 *       wider from {@link TideRules#HEAVY_ENHANCED} stacks).</li>
 *   <li><b>Charged attack</b>: a whirlpool forms round the head, a pulsing shell at full charge; the release slams
 *       and slows; at full charge with {@link TideRules#BREAKER_MIN_PRESSURE} stacks it is <b>Ocean Breaker</b> (all
 *       pressure spent): a crested wave rolls forward along the ground, hits each creature once, leaves foam and
 *       ends in a big bubble blast; its trail variant follows the pressure spent.</li>
 *   <li><b>Critical</b>: a deep water pulse round the foe struck (deeper from {@link TideRules#CRIT_ENHANCED}).</li>
 *   <li><b>Air attack</b> and <b>landing waves</b> (a fall of 3+ blocks with pressure).</li>
 *   <li><b>Tidal Impact</b> (special): raised, then slammed: a ring wave, water cracks with foam jets, big bubbles,
 *       slowness, and a film of soap solution; wider with pressure (not spent).</li>
 *   <li><b>World Tidebreaker</b> (special while sneaking with full pressure): {@link WorldTidebreaker}.</li>
 * </ul>
 *
 * <p>Every strike that lands adds a stack of <b>Ocean Pressure</b> ({@link OceanPressure}). Blows away from the
 * head go through {@link TideHits} (each creature once per blow, control weaker on bosses); clients are told the
 * moments with {@link TideStage} messages.
 */
public final class TidalBreaker implements WeaponBehavior {

    public static final WarriorWeaponSpec SPEC = WarriorSpecs.TIDAL_BREAKER;

    private static final int WATER = 0x3FD8FF;
    private static final int DEEP = 0x1E5AC8;
    private static final int FOAM = 0xE8FBFF;
    /** Light swings: arc, damage, knockback, piercing; the splash round the first foe (plain, enhanced). */
    private static final double LIGHT_ARC = 80.0;
    private static final float LIGHT_DAMAGE = 0.75f;
    private static final double LIGHT_KNOCKBACK = 0.6;
    private static final double SPLASH_RADIUS = 1.0;
    private static final double SPLASH_ENHANCED_RADIUS = 1.8;
    private static final float SPLASH_DAMAGE = 0.3f;
    /** The heavy overhead and its wave (plain, enhanced). */
    private static final float HEAVY_DAMAGE = 1.6f;
    private static final double HEAVY_KNOCKBACK = 1.2;
    private static final double HEAVY_WAVE = 3.5;
    private static final double HEAVY_ENHANCED_WAVE = 5.0;
    private static final TideHits.Blow HEAVY_WAVE_BLOW = new TideHits.Blow(0.6f, 0.7, 0.25, 30, 0);
    private static final int HEAVY_WAVE_TICKS = 10;
    /** The air attack's slam. */
    private static final double PLUNGE_RADIUS = 3.0;
    private static final float PLUNGE_DAMAGE = 1.4f;
    /** The landing wave. */
    private static final double LANDING_RADIUS = 3.0;
    private static final TideHits.Blow LANDING_BLOW = new TideHits.Blow(0.9f, 0.8, 0.3, 20, 0);
    /** The critical pulse round the foe struck (plain, enhanced). */
    private static final double PULSE_RADIUS = 1.8;
    private static final double PULSE_ENHANCED_RADIUS = 2.6;
    private static final float PULSE_DAMAGE = 0.4f;
    private static final float PULSE_ENHANCED_DAMAGE = 0.6f;
    /** Ocean Breaker: the blow that starts it, the wave, the end blast. */
    private static final float BREAKER_STRIKE = 1.6f;
    private static final float BREAKER_WAVE_DAMAGE = 1.5f;
    private static final float BREAKER_WAVE_STEP = 0.25f;
    private static final double BREAKER_END_RADIUS = 3.5;
    private static final TideHits.Blow BREAKER_END = new TideHits.Blow(1.2f, 1.3, 0.5, 40, 1);
    /** Ocean Breaker's foam: a thin soap film every this many blocks of its path. */
    private static final double FOAM_SPACING = 2.0;
    /** Tidal Impact: the central blow, the ring wave, the jets, the film. */
    private static final double TIDAL_CORE = 2.2;
    private static final float TIDAL_CORE_DAMAGE = 1.8f;
    private static final TideHits.Blow TIDAL_RING = new TideHits.Blow(1.0f, 0.9, 0.4, 60, 1);
    private static final int TIDAL_RING_TICKS = 12;
    private static final double TIDAL_JET_RADIUS = 1.5;
    private static final double TIDAL_JET_RING = 0.75;
    private static final TideHits.Blow TIDAL_JET = new TideHits.Blow(0.35f, 0.2, 0.7, 0, 0);
    private static final double FILM_RADIUS = 2.5;
    private static final int FILM_SOURCES = 6;
    /** Ticks from the special's raise (its first strike) to Tidal Impact's slam (its second). */
    private static final int TIDAL_WINDUP = 16;
    /** The head is this high over the player's feet (the whirlpool forms there). */
    private static final double HEAD_HEIGHT = 2.2;

    /** Each charging player's last charge band told to clients. */
    private static final Map<UUID, Integer> CHARGE_BANDS = new HashMap<>();
    /** Each player's raised Tidal Impact: the seed of its jets (from the raise to the slam). */
    private static final Map<UUID, Integer> TIDAL_SEEDS = new HashMap<>();

    /** Whether a stack is a Tidal Breaker. */
    public static boolean is(ItemStack stack) {
        return stack.isOf(WarriorWeapons.TIDAL_BREAKER);
    }

    /** Forgets a player's per-move state (they left). */
    public static void forget(UUID player) {
        CHARGE_BANDS.remove(player);
        TIDAL_SEEDS.remove(player);
    }

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        switch (move) {
            case EQUIP -> equip(hit);
            case COMBO_1, COMBO_2, COMBO_3 -> light(hit, move);
            case COMBO_4 -> heavy(hit);
            case AIR -> plunge(hit);
            case CHARGED -> charged(hit, power);
            case SPECIAL -> special(hit);
            default -> {
                // Charging and flashes have no impact of their own.
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ Moves.

    /** Drawn: the core wakes, a small ring of water round the feet. */
    private static void equip(WarriorCombat.Context hit) {
        Vec3d feet = hit.player().getPos().add(0.0, 0.1, 0.0);
        WarriorFx.ring(hit.world(), feet, 1.2, WarriorFx.dust(WATER, 1.0f), 14, 0.02);
        WarriorFx.burst(hit.world(), hit.player().getPos().add(0.0, 1.2, 0.0), ParticleTypes.SPLASH, 8, 0.4, 0.05);
        hit.shake(0.3f);
    }

    /** A light side swing: the blow, then a splash round the first foe it hit. */
    private static void light(WarriorCombat.Context hit, WarriorMove move) {
        List<LivingEntity> struck = HeavyMoves.strike(hit, hit.sweep(hit.reach() + 0.6, LIGHT_ARC), LIGHT_DAMAGE,
                LIGHT_KNOCKBACK, 0.1f);
        if (!struck.isEmpty()) {
            LivingEntity first = struck.get(0);
            Vec3d at = first.getPos().add(0.0, first.getHeight() * 0.5, 0.0);
            boolean enhanced = TidePressure.held(hit.player()) >= TideRules.LIGHT_ENHANCED;
            double radius = enhanced ? SPLASH_ENHANCED_RADIUS : SPLASH_RADIUS;
            if (enhanced) {
                for (LivingEntity other : hit.around(at, radius)) {
                    if (!struck.contains(other)) {
                        hit.hit(other, SPLASH_DAMAGE, 0.3, at);
                    }
                }
            }
            WarriorFx.burst(hit.world(), at, ParticleTypes.SPLASH, enhanced ? 14 : 8, radius * 0.4, 0.15);
            TideMessages.send(hit.player(), TideStage.SWING_SPLASH, at, hit.facing(), move.comboIndex() + 1,
                    (float) radius, 0);
        }
        landed(hit, move, struck);
    }

    /** The two-handed overhead: the blow, water rings and a wave out of the impact. */
    private static void heavy(WarriorCombat.Context hit) {
        ServerPlayerEntity player = hit.player();
        List<LivingEntity> struck = HeavyMoves.strike(hit, hit.sweep(hit.reach() + 0.6, 50.0), HEAVY_DAMAGE,
                HEAVY_KNOCKBACK, 0.3f);
        Vec3d point = TideHits.onGround(hit.world(), HeavyMoves.groundAhead(player, 2.0));
        boolean enhanced = TidePressure.held(player) >= TideRules.HEAVY_ENHANCED;
        double radius = enhanced ? HEAVY_ENHANCED_WAVE : HEAVY_WAVE;
        WarriorFx.groundBurst(hit.world(), point, radius, enhanced ? 3 : 2, player.getRandom().nextLong());
        ring(hit, point, radius, HEAVY_WAVE_TICKS, WarriorFx.dust(WATER, 1.2f));
        if (enhanced) {
            TideHits.ringWave(player, WarriorMove.COMBO_4, point, radius, HEAVY_WAVE_TICKS, HEAVY_WAVE_BLOW,
                    ids(struck));
        }
        TideMessages.send(player, TideStage.HEAVY_WAVE, point, hit.facing(), enhanced ? 1 : 0, (float) radius, 0);
        TideWeaponEvents.BIG_IMPACT.invoker().onBigImpact(player, TideStage.HEAVY_WAVE, point, radius);
        TideSynergies.onImpact(player, point, radius);
        hit.shake(0.7f);
        landed(hit, WarriorMove.COMBO_4, struck);
    }

    /** From the air: the hammer driven into the ground, a ring round it. */
    private static void plunge(WarriorCombat.Context hit) {
        Vec3d landing = hit.player().getPos();
        List<LivingEntity> struck = HeavyMoves.strike(hit, hit.around(landing, PLUNGE_RADIUS), PLUNGE_DAMAGE, 0.9,
                0.2f);
        WarriorFx.groundBurst(hit.world(), landing, PLUNGE_RADIUS + 0.5, 2,
                hit.player().getRandom().nextLong());
        ring(hit, landing, PLUNGE_RADIUS + 0.5, 8, WarriorFx.dust(WATER, 1.1f));
        hit.shake(0.5f);
        landed(hit, WarriorMove.AIR, struck);
    }

    /** The charged release: Ocean Breaker at full charge with enough pressure, else a whirlpool slam. */
    private static void charged(WarriorCombat.Context hit, float power) {
        ServerPlayerEntity player = hit.player();
        CHARGE_BANDS.remove(player.getUuid());
        int pressure = TidePressure.held(player);
        if (TideRules.oceanBreaker(power, pressure)) {
            oceanBreaker(hit, pressure);
            return;
        }
        Vec3d point = TideHits.onGround(hit.world(), HeavyMoves.groundAhead(player, 1.5));
        double radius = 2.5 + 1.5 * power;
        WarriorFx.groundBurst(hit.world(), point, radius, power >= 0.85f ? 3 : 2, player.getRandom().nextLong());
        List<LivingEntity> struck = HeavyMoves.strike(hit, hit.around(point, radius), 1.2f + 1.6f * power,
                1.0 + 0.6 * power, 0.3f * power);
        TideHits.Blow slow = new TideHits.Blow(0.0f, 0.0, 0.0, Math.round(40 * power), 1);
        for (LivingEntity target : struck) {
            TideHits.control(target, player, slow);
        }
        ring(hit, point, radius + 1.0, 8, WarriorFx.dust(WATER, 1.3f));
        TideMessages.send(player, TideStage.CHARGED_SLAM, point, hit.facing(), Math.round(power * 100.0f),
                (float) radius, 0);
        TideWeaponEvents.BIG_IMPACT.invoker().onBigImpact(player, TideStage.CHARGED_SLAM, point, radius);
        TideSynergies.onImpact(player, point, radius);
        hit.shake(0.5f + 0.5f * power);
        landed(hit, WarriorMove.CHARGED, struck);
    }

    /** OCEAN BREAKER: all pressure spent; a crested wave rolls ahead and bursts into a big bubble blast. */
    private static void oceanBreaker(WarriorCombat.Context hit, int pressure) {
        ServerPlayerEntity player = hit.player();
        int variant = TideRules.breakerVariant(pressure);
        TidePressure.spend(player, player.getMainHandStack(), pressure);
        List<LivingEntity> struck = HeavyMoves.strike(hit, hit.sweep(hit.reach() + 1.0, 50.0), BREAKER_STRIKE,
                1.2, 0.3f);
        Vec3d facing = hit.facing();
        Vec3d start = TideHits.onGround(hit.world(), HeavyMoves.groundAhead(player, 1.5));
        double length = TideRules.breakerLength(variant);
        TideHits.Blow wave = new TideHits.Blow(BREAKER_WAVE_DAMAGE + BREAKER_WAVE_STEP * (variant - 1), 1.1, 0.35,
                30, 1);
        TideHits.lineWave(player, WarriorMove.CHARGED, start, facing, length, TideRules.BREAKER_WIDTH,
                TideRules.BREAKER_TICKS, wave, ids(struck));
        ShockwaveEntity.start(hit.world(), player, start, new ShockwaveEntity.Wave(ShockwaveEntity.Shape.LINE,
                length, TideRules.BREAKER_WIDTH, TideRules.BREAKER_TICKS, 0.0f, 0.0f, 0.0, 0.0, 0, 0,
                WarriorFx.dust(variant >= 3 ? DEEP : WATER, 1.3f)));
        TideMessages.send(player, TideStage.OCEAN_BREAKER, start, facing.multiply(length), variant,
                TideRules.BREAKER_TICKS, (int) Math.round(TideRules.BREAKER_WIDTH * 10.0));
        TideTasks.later(player, TideRules.BREAKER_TICKS, wielder -> breakerEnd(wielder, start, facing, length,
                variant));
        hit.sound(hit.sounds().charged(), 1.2f, 0.8f);
        hit.shake(0.9f);
        landed(hit, WarriorMove.CHARGED, struck);
    }

    /** Ocean Breaker's end: the big bubble blast, foam along the path and a little pool. */
    private static void breakerEnd(ServerPlayerEntity player, Vec3d start, Vec3d facing, double length, int variant) {
        ServerWorld world = player.getServerWorld();
        Vec3d end = TideHits.onGround(world, start.add(facing.multiply(length)));
        WarriorFx.groundBurst(world, end, BREAKER_END_RADIUS, Math.min(3, variant + 1),
                player.getRandom().nextLong());
        TideHits.blast(player, WarriorMove.CHARGED, end.add(0.0, 0.8, 0.0), BREAKER_END_RADIUS, BREAKER_END,
                new HashSet<>());
        WarriorFx.burst(world, end.add(0.0, 1.0, 0.0), ModParticles.SOAP_BUBBLE, 30, 1.5, 0.3);
        if (UltimateConfig.get().world.puddles) {
            for (double along = FOAM_SPACING; along < length; along += FOAM_SPACING) {
                BlockPos cell = BlockPos.ofFloored(TideHits.onGround(world, start.add(facing.multiply(along))));
                if (world.canPlayerModifyAt(player, cell)) {
                    SoapPuddles.placeFloor(world, cell, true);
                }
            }
        }
        SolutionPools.pour(world, player, BlockPos.ofFloored(end), 1.5, 3);
        TideMessages.send(player, TideStage.OCEAN_BREAKER_END, end, facing, variant, (float) BREAKER_END_RADIUS, 0);
        TideWeaponEvents.BIG_IMPACT.invoker().onBigImpact(player, TideStage.OCEAN_BREAKER_END, end,
                BREAKER_END_RADIUS);
        TideSynergies.onImpact(player, end, BREAKER_END_RADIUS);
    }

    /** The special: its first strike raises the hammer (World Tidebreaker or Tidal Impact), its second slams. */
    private static void special(WarriorCombat.Context hit) {
        ServerPlayerEntity player = hit.player();
        if (hit.strike() == 0) {
            if (WorldTidebreaker.tryStart(hit)) {
                return;
            }
            int seed = player.getRandom().nextInt();
            TIDAL_SEEDS.put(player.getUuid(), seed);
            Vec3d point = TideHits.onGround(hit.world(), HeavyMoves.groundAhead(player, 1.5));
            WarriorFx.ring(hit.world(), player.getPos().add(0.0, 0.1, 0.0), 1.6, WarriorFx.dust(WATER, 1.1f), 18,
                    0.05);
            TideMessages.send(player, TideStage.TIDAL_RAISE, point, hit.facing(), TIDAL_WINDUP,
                    (float) TideRules.tidalRadius(TidePressure.held(player)), seed);
            return;
        }
        Integer seed = TIDAL_SEEDS.remove(player.getUuid());
        if (WorldTidebreaker.active(player) || seed == null) {
            return;
        }
        tidalImpact(hit, seed);
    }

    /** TIDAL IMPACT's slam: the central blow, the ring wave, water cracks with foam jets, a film of soap solution. */
    private static void tidalImpact(WarriorCombat.Context hit, int seed) {
        ServerPlayerEntity player = hit.player();
        ServerWorld world = hit.world();
        double radius = TideRules.tidalRadius(TidePressure.held(player));
        Vec3d point = TideHits.onGround(world, HeavyMoves.groundAhead(player, 1.5));
        WarriorFx.groundBurst(world, point, Math.min(4.5, radius * 0.7), 3, Integer.toUnsignedLong(seed));
        List<LivingEntity> struck = HeavyMoves.strike(hit, hit.around(point, TIDAL_CORE), TIDAL_CORE_DAMAGE, 1.0,
                0.3f);
        for (LivingEntity target : struck) {
            HeavyMoves.stun(target, player, 30);
        }
        TideHits.ringWave(player, WarriorMove.SPECIAL, point, radius, TIDAL_RING_TICKS, TIDAL_RING, ids(struck));
        ring(hit, point, radius, TIDAL_RING_TICKS, WarriorFx.dust(WATER, 1.4f));
        Point[] jets = OceanWave.jetOffsets(seed, TideRules.TIDAL_JETS, radius * TIDAL_JET_RING);
        for (int index = 0; index < jets.length; index++) {
            Vec3d spot = point.add(jets[index].x(), 0.0, jets[index].z());
            int jet = index;
            TideTasks.later(player, TideRules.tidalJetDelay(index), wielder -> tidalJet(wielder, spot, jet));
        }
        WarriorFx.burst(world, point.add(0.0, 1.0, 0.0), ModParticles.SOAP_BUBBLE, 30, 1.5, 0.25);
        if (UltimateConfig.get().world.puddles) {
            SoapPuddles.spread(world, point, FILM_RADIUS);
        }
        SolutionPools.pour(world, player, BlockPos.ofFloored(point), FILM_RADIUS, FILM_SOURCES);
        TideMessages.send(player, TideStage.TIDAL_SLAM, point, hit.facing(), jets.length, (float) radius, seed);
        TideWeaponEvents.BIG_IMPACT.invoker().onBigImpact(player, TideStage.TIDAL_SLAM, point, radius);
        TideSynergies.onImpact(player, point, radius);
        hit.shake(1.0f);
        landed(hit, WarriorMove.SPECIAL, struck);
    }

    /** A foam jet out of one of Tidal Impact's water cracks. */
    private static void tidalJet(ServerPlayerEntity player, Vec3d spot, int index) {
        Vec3d at = TideHits.onGround(player.getServerWorld(), spot);
        TideMessages.send(player, TideStage.TIDAL_JET, at, index, (float) TIDAL_JET_RADIUS);
        TideHits.blast(player, WarriorMove.SPECIAL, at.add(0.0, 0.8, 0.0), TIDAL_JET_RADIUS, TIDAL_JET,
                new HashSet<>());
        WarriorFx.groundBurst(player.getServerWorld(), at, TIDAL_JET_RADIUS, 1,
                Integer.toUnsignedLong(index) ^ player.getUuid().getLeastSignificantBits());
        WarriorFx.burst(player.getServerWorld(), at.add(0.0, 0.12, 0.0), ParticleTypes.SPLASH, 4, 0.12, 0.08);
    }

    /**
     * A landing wave (from {@code TideLandings}): a fall of 3+ blocks with pressure sends a small wave round the
     * feet. Only while the hammer is held.
     */
    public static void landingWave(ServerPlayerEntity player, float fallDistance) {
        if (!is(player.getMainHandStack())) {
            return;
        }
        Vec3d feet = player.getPos();
        int pressure = TidePressure.held(player);
        TideHits.blast(player, WarriorMove.AIR, feet.add(0.0, 0.5, 0.0), LANDING_RADIUS, LANDING_BLOW,
                new HashSet<>());
        ShockwaveEntity.start(player.getServerWorld(), player, feet, new ShockwaveEntity.Wave(
                ShockwaveEntity.Shape.RING, LANDING_RADIUS + 0.5, 0.0, 8, 0.0f, 0.0f, 0.0, 0.0, 0, 0,
                WarriorFx.dust(WATER, 1.0f)));
        WarriorFx.groundBurst(player.getServerWorld(), feet, LANDING_RADIUS, Math.min(3, 1 + (int) fallDistance / 6),
                player.getRandom().nextLong());
        TideMessages.send(player, TideStage.LANDING_WAVE, feet, pressure, (float) LANDING_RADIUS);
        TideWeaponEvents.BIG_IMPACT.invoker().onBigImpact(player, TideStage.LANDING_WAVE, feet, LANDING_RADIUS);
        TideSynergies.onImpact(player, feet, LANDING_RADIUS);
    }

    // ------------------------------------------------------------------------------------------- Shared parts.

    /**
     * After a strike: a stack of pressure if it landed, a deep pulse if it was critical, and the combo event.
     */
    private static void landed(WarriorCombat.Context hit, WarriorMove move, List<LivingEntity> struck) {
        if (hit.hits() <= 0) {
            return;
        }
        int pressure = TidePressure.gain(hit.player(), 1);
        criticalPulse(hit, struck, pressure);
        TideWeaponEvents.COMBO_HIT.invoker().onComboHit(hit.player(), move, hit.hits(), pressure);
    }

    /** A critical blow's deep water pulse: the creatures round the foe struck (not those the blow hit) are hurt. */
    private static void criticalPulse(WarriorCombat.Context hit, List<LivingEntity> struck, int pressure) {
        LivingEntity critical = hit.lastCritical();
        if (critical == null) {
            return;
        }
        boolean enhanced = pressure >= TideRules.CRIT_ENHANCED;
        double radius = enhanced ? PULSE_ENHANCED_RADIUS : PULSE_RADIUS;
        float damage = enhanced ? PULSE_ENHANCED_DAMAGE : PULSE_DAMAGE;
        Vec3d at = critical.getPos().add(0.0, critical.getHeight() * 0.5, 0.0);
        for (LivingEntity other : hit.around(at, radius)) {
            if (other != critical && !struck.contains(other)) {
                hit.hit(other, damage, 0.5, at);
            }
        }
        WarriorFx.burst(hit.world(), at, WarriorFx.dust(DEEP, 1.3f), 10, radius * 0.4, 0.05);
        TideMessages.send(hit.player(), TideStage.CRITICAL_PULSE, at, enhanced ? 1 : 0, (float) radius);
    }

    /** A ring of water drawn over the ground from an impact (a look only: its blows are the move's own). */
    private static void ring(WarriorCombat.Context hit, Vec3d point, double radius, int ticks,
                             ParticleEffect particle) {
        ShockwaveEntity.start(hit.world(), hit.player(), point, new ShockwaveEntity.Wave(ShockwaveEntity.Shape.RING,
                radius, 0.0, ticks, 0.0f, 0.0f, 0.0, 0.0, 0, 0, particle));
    }

    private static Set<UUID> ids(List<LivingEntity> creatures) {
        Set<UUID> ids = new HashSet<>();
        for (LivingEntity creature : creatures) {
            ids.add(creature.getUuid());
        }
        return ids;
    }

    @Override
    public void chargeTick(WarriorCombat.Context hit, float charge) {
        ServerPlayerEntity player = hit.player();
        int band = TideRules.chargeBand(charge);
        if (band == 0) {
            CHARGE_BANDS.remove(player.getUuid());
        } else if (band > CHARGE_BANDS.getOrDefault(player.getUuid(), 0)) {
            CHARGE_BANDS.put(player.getUuid(), band);
            int pressure = TidePressure.held(player);
            Vec3d head = player.getPos().add(0.0, HEAD_HEIGHT, 0.0);
            TideMessages.send(player, TideStage.CHARGE, head, hit.facing(), band, pressure,
                    TideRules.oceanBreaker(charge, pressure) ? 1 : 0);
        }
        if (player.age % 3 != 0 || band == 0) {
            return;
        }
        Vec3d head = player.getPos().add(0.0, HEAD_HEIGHT, 0.0);
        WarriorFx.ring(hit.world(), head, 0.5 + 0.2 * band, WarriorFx.dust(band >= 3 ? FOAM : WATER, 0.9f),
                4 + 2 * band, 0.02);
    }
}
