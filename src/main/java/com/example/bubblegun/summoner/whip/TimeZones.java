package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.warrior.WarriorCombat;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Areas where time runs slow (the Chrono Lash's Time Collapse): every creature the area's owner may hurt is slowed
 * hard while inside, with clock dust drifting through it. The owner, their minions and their pets, and anyone they
 * may not hurt, keep their own time. Areas last a fixed time and are forgotten when the server stops.
 */
public final class TimeZones {

    /** How often (ticks) the areas slow what is in them; each slowness lasts a little longer than that. */
    private static final int INTERVAL = 5;
    private static final int SLOW_TICKS = INTERVAL + 5;
    private static final int SLOW_LEVEL = 3;
    private static final DustParticleEffect DUST = new DustParticleEffect(new Vector3f(0.94f, 0.75f, 0.38f), 1.0f);

    /** One slowed area. */
    private record Zone(ServerWorld world, Vec3d center, double radius, long until, UUID owner) {
    }

    private static final List<Zone> ZONES = new ArrayList<>();

    private TimeZones() {
    }

    /** Starts slowing the areas each tick. Call once from the common entrypoint. */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(TimeZones::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ZONES.clear());
    }

    /** Slows time within {@code radius} of {@code center} for {@code ticks}, for {@code owner}'s enemies. */
    public static void open(ServerWorld world, PlayerEntity owner, Vec3d center, double radius, int ticks) {
        ZONES.add(new Zone(world, center, radius, world.getTime() + ticks, owner.getUuid()));
    }

    /** The creatures within {@code radius} of {@code center} that {@code owner} may hurt. */
    public static List<LivingEntity> inside(ServerWorld world, Vec3d center, double radius, PlayerEntity owner) {
        return world.getEntitiesByClass(LivingEntity.class, Box.of(center, radius * 2, radius * 2, radius * 2),
                entity -> entity.squaredDistanceTo(center) <= radius * radius && WarriorCombat.canHurt(owner, entity));
    }

    private static void tick(MinecraftServer server) {
        if (ZONES.isEmpty()) {
            return;
        }
        Iterator<Zone> iterator = ZONES.iterator();
        while (iterator.hasNext()) {
            Zone zone = iterator.next();
            long now = zone.world().getTime();
            if (now >= zone.until()) {
                iterator.remove();
                continue;
            }
            if (now % INTERVAL != 0) {
                continue;
            }
            Entity owner = zone.world().getEntity(zone.owner());
            if (!(owner instanceof PlayerEntity player)) {
                iterator.remove();
                continue;
            }
            for (LivingEntity target : inside(zone.world(), zone.center(), zone.radius(), player)) {
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, SLOW_TICKS, SLOW_LEVEL),
                        player);
            }
            zone.world().spawnParticles(DUST, zone.center().x, zone.center().y + 0.6, zone.center().z, 6,
                    zone.radius() * 0.5, 0.4, zone.radius() * 0.5, 0.0);
        }
    }
}
