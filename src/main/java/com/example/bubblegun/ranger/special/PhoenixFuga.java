package com.example.bubblegun.ranger.special;

import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.SpecialKind;
import com.example.bubblegun.ranger.core.SpecialStage;
import com.example.bubblegun.ranger.core.VirtualFlight;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Phoenix Fuga: a burning arrow forms before the bow, ringed and heating the air, flies out in a long fiery trail,
 * and where it strikes a core flares, pillars of fire fall on the spot and a shock wave rolls out, leaving foes
 * burning. Its three variants, by how far the bow was drawn when it was used, are different compositions rather
 * than one scaled: a plain Fuga drops one pillar, an empowered one two in turn, a full one a flare of the core and
 * three pillars closing in, with a wider wave and longer burning.
 */
public final class PhoenixFuga extends ActiveSpecial {

    /** The variants. */
    public static final int NORMAL = 0;
    public static final int EMPOWERED = 1;
    public static final int FULL = 2;

    private static final int[] FORM_TICKS = {14, 20, 28};
    private static final double[] SPEED = {2.4, 2.8, 3.2};
    private static final double RANGE = 64.0;
    private static final double ARROW_RADIUS = 0.45;
    /** Pillars after the strike: delays (ticks), radii (blocks), per variant. */
    private static final int[][] PILLAR_DELAYS = {{10}, {8, 16}, {8, 14, 20}};
    private static final double[][] PILLAR_RADII = {{3.5}, {3.5, 4.5}, {4.0, 5.0, 6.0}};
    private static final float PILLAR_SHARE = 0.9f;
    private static final float ARROW_SHARE = 1.4f;
    private static final float CORE_SHARE = 1.2f;
    private static final double CORE_RADIUS = 3.0;
    private static final double[] WAVE_RADIUS = {6.0, 8.0, 10.0};
    private static final float WAVE_SHARE = 0.5f;
    private static final float WAVE_PUSH = 1.0f;
    private static final int WAVE_AFTER_LAST_PILLAR = 6;
    private static final int[] BURN_SECONDS = {4, 6, 8};
    /** Ticks the ground keeps burning (clients show embers) before the attack ends. */
    private static final int EMBER_TICKS = 40;

    private static final int STRIKE_ARROW = 1;
    private static final int STRIKE_CORE = 2;
    private static final int STRIKE_PILLAR = 10;
    private static final int STRIKE_WAVE = 50;

    private final int variant;
    @Nullable
    private VirtualFlight flight;
    private int struckAt = -1;
    @Nullable
    private Vec3d struck;

    /** A Phoenix Fuga of a variant ({@link #NORMAL}, {@link #EMPOWERED} or {@link #FULL}). */
    public PhoenixFuga(ServerPlayerEntity owner, int attackId, float damage, String weaponId,
                       ProjectileTraits traits, long seed, int variant) {
        super(owner, SpecialKind.PHOENIX_FUGA, attackId, damage, weaponId, traits, seed);
        this.variant = Math.max(NORMAL, Math.min(FULL, variant));
    }

    /** The variant for how far the bow was drawn when the special was used (0..1). */
    public static int variantFor(float draw) {
        if (!Float.isFinite(draw) || draw < 0.5f) {
            return NORMAL;
        }
        return draw < 0.999f ? EMPOWERED : FULL;
    }

    @Override
    protected int maxTicks() {
        return FORM_TICKS[FULL] + (int) Math.ceil(RANGE / SPEED[NORMAL]) + PILLAR_DELAYS[FULL][2]
                + WAVE_AFTER_LAST_PILLAR + EMBER_TICKS + 20;
    }

    @Override
    protected void begin() {
        send(SpecialStage.BEGIN, owner.getEyePos(), owner.getRotationVec(1.0f), variant, seed);
    }

    @Override
    protected boolean step() {
        if (flight == null && struck == null) {
            if (age >= FORM_TICKS[variant]) {
                launch();
            }
            return false;
        }
        if (struck == null) {
            fly();
            return false;
        }
        return afterStrike(age - struckAt);
    }

    private void launch() {
        Vec3d look = owner.getRotationVec(1.0f);
        Vec3d start = owner.getEyePos().add(look.multiply(1.2));
        Vec3d velocity = look.multiply(SPEED[variant]);
        flight = new VirtualFlight(point(start), point(velocity), 0.0);
        send(SpecialStage.LAUNCH, start, velocity, 0, (float) RANGE);
    }

    private void fly() {
        VirtualFlight arrow = flight;
        if (arrow == null) {
            return;
        }
        Collision collision = fly(arrow, ARROW_RADIUS);
        if (collision != null) {
            if (collision.entity() != null) {
                strike(STRIKE_ARROW, collision.entity(), ARROW_SHARE, collision.at(), true);
            }
            land(collision.at(), collision.entity());
        } else if (arrow.travelled() >= RANGE) {
            land(vec(arrow.position()), null);
        }
    }

    private void land(Vec3d at, @Nullable LivingEntity entity) {
        struck = at;
        struckAt = age;
        flight = null;
        send(SpecialStage.IMPACT, at, Vec3d.ZERO, 0, size(entity));
        if (variant == FULL) {
            area(STRIKE_CORE, at, CORE_RADIUS, CORE_SHARE);
        }
    }

    /** The pillars, the wave and the embers, {@code since} ticks after the strike; true when it is over. */
    private boolean afterStrike(int since) {
        Vec3d at = struck;
        if (at == null) {
            return true;
        }
        int[] delays = PILLAR_DELAYS[variant];
        for (int pillar = 0; pillar < delays.length; pillar++) {
            if (since == delays[pillar]) {
                double radius = PILLAR_RADII[variant][pillar];
                send(SpecialStage.PILLAR, at, new Vec3d(0.0, -1.0, 0.0), pillar, (float) radius);
                area(STRIKE_PILLAR + pillar, at, radius, PILLAR_SHARE);
                burn(at, radius);
            }
        }
        int waveAt = delays[delays.length - 1] + WAVE_AFTER_LAST_PILLAR;
        if (since == waveAt) {
            double radius = WAVE_RADIUS[variant];
            send(SpecialStage.WAVE, at, Vec3d.ZERO, variant, (float) radius);
            for (LivingEntity target : RangerHits.around(world, owner, at, radius)) {
                if (strike(STRIKE_WAVE, target, WAVE_SHARE, at, false)) {
                    RangerHits.knockAway(target, at, WAVE_PUSH);
                }
            }
        }
        return since >= waveAt + EMBER_TICKS;
    }

    private void burn(Vec3d at, double radius) {
        for (LivingEntity target : RangerHits.around(world, owner, at, radius)) {
            target.setOnFireFor(BURN_SECONDS[variant]);
        }
    }
}
