package com.example.bubblegun.ranger;

import com.example.bubblegun.ranger.core.CataclysmRing;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.summoner.whip.WhipTargets;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualFx;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * THE OCEANIC CATACLYSM: what follows the Divine Tidebreaker Spear's own burst where it lands (its explosion, the
 * large bubbles that burst again, the soap and the crater are the spear's traits). A few ticks later a column of
 * water shoots up out of the impact, striking and lifting what stands in it; then three secondary blasts go off one
 * after another on a ring round it. Each step strikes each foe once; bosses take less from the column and are never
 * lifted. Purely server-side, shown with server particles and the ranger explosion's own blast; bounded
 * ({@link #MAX_RUNNING} at once), dropped when its shooter is gone and when the server stops.
 */
public final class OceanicCataclysm {

    /** The most cataclysms running at once on the whole server; more are not started. */
    public static final int MAX_RUNNING = 16;
    /** The water column: when it rises (ticks after the impact), how wide and high it is (blocks). */
    public static final int COLUMN_DELAY = CataclysmRing.COLUMN_DELAY_TICKS;
    public static final double COLUMN_RADIUS = 2.0;
    public static final double COLUMN_HEIGHT = 8.0;
    /** The column's damage as a share of the spear's, and its lift (blocks a tick, before knockback resistance). */
    public static final float COLUMN_SHARE = 0.45f;
    public static final double COLUMN_LIFT = 0.9;
    /** Bosses take this share of the column. */
    public static final float BOSS_SHARE = 0.6f;
    /** The secondary blasts: when each goes off (ticks after the impact), how far out, how big, how hard. */
    private static final int[] BLAST_DELAYS = {CataclysmRing.blastDelayTicks(0), CataclysmRing.blastDelayTicks(1),
        CataclysmRing.blastDelayTicks(2)};
    public static final double BLAST_RING = CataclysmRing.RADIUS;
    public static final float BLAST_RADIUS = 2.4f;
    public static final float BLAST_SHARE = 0.35f;
    private static final int COLUMN_PARTICLE_LAYERS = 6;

    private static final List<Cataclysm> RUNNING = new ArrayList<>();

    /** One cataclysm under way. */
    private static final class Cataclysm {
        final ServerWorld world;
        final ServerPlayerEntity owner;
        final Vec3d at;
        final float damage;
        final String weaponId;
        final ProjectileTraits traits;
        /** Where on the ring the first secondary blast goes off, radians. */
        final double turn;
        int age;

        Cataclysm(ServerWorld world, ServerPlayerEntity owner, Vec3d at, float damage, String weaponId,
                  ProjectileTraits traits, double turn) {
            this.world = world;
            this.owner = owner;
            this.at = at;
            this.damage = damage;
            this.weaponId = weaponId;
            this.traits = traits;
            this.turn = turn;
        }
    }

    private OceanicCataclysm() {
    }

    /** Hooks it into the server's ticks. Call once from the ranger's initialization. */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> tick());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> RUNNING.clear());
    }

    /**
     * Starts a cataclysm where a spear landed.
     *
     * @param damage   the spear's damage (its blows are shares of it)
     * @param weaponId the weapon the spear came from
     * @param traits   the spear's traits (its element and marks ride along on the blows)
     * @return whether it started (false when too many run)
     */
    public static boolean start(ServerWorld world, ServerPlayerEntity owner, Vec3d at, float damage, String weaponId,
                                ProjectileTraits traits) {
        if (RUNNING.size() >= MAX_RUNNING || !(damage > 0.0f) || !Float.isFinite(damage)) {
            return false;
        }
        // Clients place the blasts' water from the impact point they were sent, so the turn comes from it too.
        double turn = CataclysmRing.turn(at.x, at.y, at.z);
        RUNNING.add(new Cataclysm(world, owner, at, damage, weaponId, traits, turn));
        return true;
    }

    /** How many run now. */
    public static int running() {
        return RUNNING.size();
    }

    private static void tick() {
        Iterator<Cataclysm> iterator = RUNNING.iterator();
        while (iterator.hasNext()) {
            Cataclysm cataclysm = iterator.next();
            ServerPlayerEntity owner = cataclysm.owner;
            if (owner.isRemoved() || !owner.isAlive() || owner.getServerWorld() != cataclysm.world) {
                iterator.remove();
                continue;
            }
            cataclysm.age++;
            if (cataclysm.age == COLUMN_DELAY) {
                column(cataclysm);
            }
            for (int index = 0; index < BLAST_DELAYS.length; index++) {
                if (cataclysm.age == BLAST_DELAYS[index]) {
                    blast(cataclysm, index);
                }
            }
            if (cataclysm.age >= BLAST_DELAYS[BLAST_DELAYS.length - 1]) {
                iterator.remove();
            }
        }
    }

    /** The water column: every foe standing in it is struck once and thrown up (bosses less, and not thrown). */
    private static void column(Cataclysm cataclysm) {
        Vec3d at = cataclysm.at;
        ServerWorld world = cataclysm.world;
        ServerPlayerEntity owner = cataclysm.owner;
        Box column = new Box(at.x - COLUMN_RADIUS, at.y - 1.0, at.z - COLUMN_RADIUS, at.x + COLUMN_RADIUS,
                at.y + COLUMN_HEIGHT, at.z + COLUMN_RADIUS);
        RangerHits.HitSource source = new RangerHits.HitSource(world, owner, null, at, cataclysm.weaponId,
                cataclysm.traits, 0.0f);
        for (LivingEntity target : world.getEntitiesByClass(LivingEntity.class, column,
                entity -> RangerHits.isFoe(owner, entity) && inColumn(entity, at))) {
            boolean boss = WhipTargets.isBoss(target);
            float share = boss ? COLUMN_SHARE * BOSS_SHARE : COLUMN_SHARE;
            if (RangerHits.strike(source, target, cataclysm.damage * share, false) && !boss) {
                double resistance = 1.0 - Math.min(1.0,
                        target.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE));
                target.addVelocity(0.0, COLUMN_LIFT * resistance, 0.0);
                target.velocityModified = true;
            }
        }
        for (int layer = 0; layer < COLUMN_PARTICLE_LAYERS; layer++) {
            Vec3d height = at.add(0.0, COLUMN_HEIGHT * layer / COLUMN_PARTICLE_LAYERS, 0.0);
            VisualFx.burst(world, height, ParticleTypes.SPLASH, 14, COLUMN_RADIUS * 0.45, 0.2);
            VisualFx.burst(world, height, BubbleParticles.TINY_BUBBLE, 6, COLUMN_RADIUS * 0.4, 0.1);
        }
        VisualFx.ring(world, at.add(0.0, 0.2, 0.0), COLUMN_RADIUS, BubbleParticles.FOAM_PUFF, 16, 0.15);
        RangerHits.play(world, at, RangerSounds.EXPLOSION, 1.0f);
    }

    /** Whether a creature stands within the column's radius (to its nearest side). */
    private static boolean inColumn(LivingEntity entity, Vec3d at) {
        Vec3d nearest = RangerHits.closestPoint(entity.getBoundingBox(), at);
        double dx = nearest.x - at.x;
        double dz = nearest.z - at.z;
        return dx * dx + dz * dz <= COLUMN_RADIUS * COLUMN_RADIUS;
    }

    /** One secondary blast on the ring (the ring's three blasts are a third of a turn apart, never overlapping). */
    private static void blast(Cataclysm cataclysm, int index) {
        double angle = CataclysmRing.angle(cataclysm.turn, index);
        Vec3d point = cataclysm.at.add(Math.cos(angle) * BLAST_RING, 0.5, Math.sin(angle) * BLAST_RING);
        RangerHits.HitSource source = new RangerHits.HitSource(cataclysm.world, cataclysm.owner, null, point,
                cataclysm.weaponId, cataclysm.traits, 0.0f);
        RangerHits.explode(source, point, BLAST_RADIUS, cataclysm.damage * BLAST_SHARE, null);
    }
}
