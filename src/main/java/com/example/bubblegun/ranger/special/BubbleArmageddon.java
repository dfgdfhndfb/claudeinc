package com.example.bubblegun.ranger.special;

import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ranger.core.CrownFormation;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.SpecialGeometry;
import com.example.bubblegun.ranger.core.SpecialKind;
import com.example.bubblegun.ranger.core.SpecialStage;
import com.example.bubblegun.ranger.core.VirtualFlight;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * Bubble Armageddon: portals open round the shooter and a crown of bubble cores gathers over their head, turning
 * faster and faster; then the cores are loosed one a tick, each at a foe (every foe once before any twice), and when
 * the last has struck a great wave rolls out from where the shooter looked. Clients add hundreds of sparks and
 * glints; the server flies only the twenty cores.
 */
public final class BubbleArmageddon extends ActiveSpecial {

    /** Ticks the crown gathers before it is loosed. */
    public static final int GATHER_TICKS = 50;
    /** How fast the crown turns, radians a tick (clients turn theirs the same). */
    public static final double TURN_PER_TICK = 0.08;
    private static final double SEEK_RANGE = 28.0;
    private static final double SPEED = 1.8;
    private static final double RANGE = 48.0;
    private static final double CORE_RADIUS = 0.5;
    private static final float CORE_SHARE = 0.6f;
    private static final double LOOK_DISTANCE = 16.0;
    private static final double FINALE_RADIUS = 10.0;
    private static final float FINALE_SHARE = 1.6f;
    private static final float FINALE_PUSH = 1.2f;
    private static final int FLIGHT_LIMIT = (int) Math.ceil(RANGE / SPEED) + 4;
    private static final int AFTER_TICKS = 40;

    private static final int STRIKE_CORE = 400;
    private static final int STRIKE_FINALE = 500;

    private final List<VirtualFlight> flights = new ArrayList<>();
    private final List<Integer> flightIndex = new ArrayList<>();
    private List<SpecialGeometry.Point> crown = List.of();
    private List<LivingEntity> targets = List.of();
    private Vec3d finale = Vec3d.ZERO;
    private int finaleAt = -1;

    /** A Bubble Armageddon. */
    public BubbleArmageddon(ServerPlayerEntity owner, int attackId, float damage, String weaponId,
                            ProjectileTraits traits, long seed) {
        super(owner, SpecialKind.BUBBLE_ARMAGEDDON, attackId, damage, weaponId, traits, seed);
    }

    @Override
    protected int maxTicks() {
        return GATHER_TICKS + CrownFormation.CORES + FLIGHT_LIMIT + AFTER_TICKS + 20;
    }

    @Override
    protected void begin() {
        send(SpecialStage.BEGIN, owner.getEyePos(), owner.getRotationVec(1.0f), CrownFormation.CORES, seed);
    }

    @Override
    protected boolean step() {
        if (age < GATHER_TICKS) {
            return false;
        }
        if (age == GATHER_TICKS) {
            crown = CrownFormation.cores(eye(), CrownFormation.CORES, GATHER_TICKS * TURN_PER_TICK);
            targets = RangerHits.targets(world, owner, owner.getPos(), SEEK_RANGE);
            finale = targets.isEmpty() ? owner.getEyePos().add(owner.getRotationVec(1.0f).multiply(LOOK_DISTANCE))
                    : targets.get(0).getPos();
        }
        int core = age - GATHER_TICKS;
        if (core < crown.size()) {
            loose(core);
        }
        advanceFlights();
        boolean loosed = core >= crown.size() - 1;
        if (loosed && flights.isEmpty() && finaleAt < 0) {
            finaleAt = age;
            send(SpecialStage.WAVE, finale, Vec3d.ZERO, 0, (float) FINALE_RADIUS);
            for (LivingEntity target : RangerHits.around(world, owner, finale, FINALE_RADIUS)) {
                if (strike(STRIKE_FINALE, target, FINALE_SHARE, finale, false)) {
                    RangerHits.knockAway(target, finale, FINALE_PUSH);
                }
            }
        }
        return finaleAt >= 0 && age - finaleAt >= AFTER_TICKS;
    }

    private void loose(int core) {
        Vec3d start = vec(crown.get(core));
        int pick = CrownFormation.targetOf(core, targets.size());
        Vec3d aim;
        if (pick >= 0 && targets.get(pick).isAlive()) {
            LivingEntity target = targets.get(pick);
            aim = target.getPos().add(0.0, target.getHeight() * 0.5, 0.0);
        } else {
            SpecialGeometry.Point spot = SpecialGeometry.inDisc(point(finale), 6.0, seed, core);
            aim = vec(spot);
        }
        Vec3d direction = aim.subtract(start);
        Vec3d velocity = direction.lengthSquared() < 1.0e-6 ? new Vec3d(0.0, -SPEED, 0.0)
                : direction.normalize().multiply(SPEED);
        flights.add(new VirtualFlight(point(start), point(velocity), 0.0));
        flightIndex.add(core);
        send(SpecialStage.LAUNCH, start, velocity, core, (float) RANGE);
    }

    private void advanceFlights() {
        for (int index = flights.size() - 1; index >= 0; index--) {
            VirtualFlight flight = flights.get(index);
            int core = flightIndex.get(index);
            Collision collision = fly(flight, CORE_RADIUS);
            boolean done = collision != null || flight.travelled() >= RANGE;
            if (collision != null && collision.entity() != null) {
                strike(STRIKE_CORE + core, collision.entity(), CORE_SHARE, collision.at(), true);
            }
            if (done) {
                Vec3d at = collision != null ? collision.at() : vec(flight.position());
                send(SpecialStage.IMPACT, at, Vec3d.ZERO, core, collision != null ? size(collision.entity()) : 0.0f);
                flights.remove(index);
                flightIndex.remove(index);
            }
        }
    }
}
