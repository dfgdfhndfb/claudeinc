package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.fx.BubbleFX;
import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.fx.render.FxRenderer;
import com.example.bubblegun.client.vfx.EffectPool;
import com.example.bubblegun.client.vfx.PerformanceManager;
import com.example.bubblegun.client.vfx.SpecialShapes;
import com.example.bubblegun.client.vfx.TrailGeometry;
import com.example.bubblegun.client.vfx.TrailPath;
import com.example.bubblegun.client.vfx.VfxProfile;
import com.example.bubblegun.client.vfx.VfxProfileParser;
import com.example.bubblegun.client.vfx.VfxTint;
import com.example.bubblegun.client.vfx.game.VfxDirector;
import com.example.bubblegun.client.vfx.game.VfxSubject;
import com.example.bubblegun.ranger.core.CrownFormation;
import com.example.bubblegun.ranger.core.GateForm;
import com.example.bubblegun.ranger.core.SpecialGeometry;
import com.example.bubblegun.ranger.core.SpecialKind;
import com.example.bubblegun.ranger.core.SpecialStage;
import com.example.bubblegun.ranger.entity.LeviathanEntity;
import com.example.bubblegun.ranger.net.RangerSpecialPayload;
import com.example.bubblegun.visual.VisualConfig;
import com.google.gson.JsonParser;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Stages the cinematic special attacks on clients from the stages the server sends ({@link RangerSpecialPayload}):
 * the shapes of each attack (forming rings, portals, the crown, pillars, waves, collapsing space) are drawn here
 * in the effects engine's passes, timed from each stage's arrival; particles and sounds of each stage come from the
 * attack's profile, {@code vfx/projectile/special/<attack>.json} ({@code stages}), when there is one. Flights of the
 * attack's own projectiles are drawn from where and how they were launched until the server reports where they
 * struck. Nothing here deals damage or decides anything.
 */
@Environment(EnvType.CLIENT)
public final class RangerSpecialVfx implements FxGeometry {

    /** Attacks staged at once; the oldest makes room for a new one. */
    private static final int MAX_ATTACKS = 16;
    /** An ended attack's shapes fade for this long, seconds. */
    private static final float LINGER = 1.6f;
    /** No attack is staged longer than this, seconds, whatever the server said. */
    private static final float LONGEST = 30.0f;
    private static final float TICK = 1.0f / 20.0f;
    private static final String FALLBACK_SOUND = "bubblegun:ranger.explosion";

    private static final RangerSpecialVfx INSTANCE = new RangerSpecialVfx();

    private final Map<Integer, Attack> attacks = new HashMap<>();
    private final EffectPool<TrailPath> paths = new EffectPool<>("special trail paths", () -> new TrailPath(64),
            path -> path.reset(path.capacity()), 64);
    private final Map<SpecialKind, VfxProfile> fallbacks = new HashMap<>();
    private final Adapter adapter = new Adapter();

    /** One moment the server reported. */
    private record Event(SpecialStage stage, Vec3d at, Vec3d direction, int index, float value, float time) {
    }

    /** One of the attack's own projectiles in flight. */
    private static final class Flight {
        private final int index;
        private final Vec3d start;
        private final Vec3d velocity;
        private final float launched;
        private final double range;
        @Nullable
        private Vec3d end;
        private float endedAt = -1.0f;
        @Nullable
        private TrailPath path;

        Flight(int index, Vec3d start, Vec3d velocity, float launched, double range) {
            this.index = index;
            this.start = start;
            this.velocity = velocity;
            this.launched = launched;
            this.range = range;
        }

        /** Where it is drawn at {@code now}: on its straight flight, stopped at its end or its range. */
        Vec3d head(float now) {
            if (end != null) {
                return end;
            }
            double speed = velocity.length();
            double ticks = Math.max(0.0, (now - launched) / TICK);
            double limit = speed > 1.0e-6 ? range / speed : 0.0;
            return start.add(velocity.multiply(Math.min(ticks, limit)));
        }
    }

    /** One attack being staged. */
    private static final class Attack {
        private final int id;
        private final SpecialKind kind;
        @Nullable
        private final Entity shooter;
        private final float begun;
        private final int variant;
        private final long seed;
        private final List<Flight> flights = new ArrayList<>();
        private final List<Event> events = new ArrayList<>();
        private final Set<Integer> launchedCores = new HashSet<>();
        private float endedAt = -1.0f;

        Attack(int id, SpecialKind kind, @Nullable Entity shooter, float begun, int variant, long seed) {
            this.id = id;
            this.kind = kind;
            this.shooter = shooter;
            this.begun = begun;
            this.variant = variant;
            this.seed = seed;
        }
    }

    private RangerSpecialVfx() {
    }

    /** The stager. */
    public static RangerSpecialVfx get() {
        return INSTANCE;
    }

    /** Hooks it into the effects engine and the frame. Call once from the client entrypoint. */
    public static void register() {
        FxRenderer.addGeometry(INSTANCE);
        WorldRenderEvents.START.register(context -> INSTANCE.frame());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(INSTANCE::clear));
    }

    /** A stage from the server. */
    public void onStage(MinecraftClient client, RangerSpecialPayload payload) {
        SpecialKind kind = payload.specialKind();
        SpecialStage stage = payload.specialStage();
        if (kind == null || stage == null || client.world == null) {
            return;
        }
        float now = VfxDirector.get().now();
        Vec3d at = new Vec3d(payload.x(), payload.y(), payload.z());
        Vec3d direction = new Vec3d(payload.dirX(), payload.dirY(), payload.dirZ());
        Attack attack = attacks.get(payload.attack());
        if (stage == SpecialStage.BEGIN) {
            makeRoom();
            Entity shooter = client.world.getEntityById(payload.shooter());
            attack = new Attack(payload.attack(), kind, shooter, now, payload.index(), (long) payload.value());
            attacks.put(attack.id, attack);
            if (kind == SpecialKind.BUBBLE_ARMAGEDDON && shooter == client.player) {
                BubbleFX.shake(at, 0.25f, 12.0f, 2.4f);
            }
        }
        if (attack == null) {
            // The attack began before this client could see it: its stages are left out.
            return;
        }
        switch (stage) {
            case LAUNCH -> {
                Flight flight = new Flight(payload.index(), at, direction, now, payload.value());
                flight.path = paths.acquire();
                flight.path.reset(VfxDirector.get().performance().budget().trailPoints());
                flight.path.add(at.x, at.y, at.z, now);
                attack.flights.add(flight);
                if (attack.kind == SpecialKind.BUBBLE_ARMAGEDDON) {
                    attack.launchedCores.add(payload.index());
                }
            }
            case IMPACT -> {
                for (Flight flight : attack.flights) {
                    if (flight.index == payload.index() && flight.end == null) {
                        flight.end = at;
                        flight.endedAt = now;
                    }
                }
                attack.events.add(new Event(stage, at, direction, payload.index(), payload.value(), now));
            }
            case END -> attack.endedAt = now;
            default -> attack.events.add(new Event(stage, at, direction, payload.index(), payload.value(), now));
        }
        if (stage == SpecialStage.PILLAR || stage == SpecialStage.WAVE || stage == SpecialStage.COLLAPSE) {
            BubbleFX.shake(at, stage == SpecialStage.WAVE ? 0.55f : 0.4f, Math.max(8.0f, payload.value() * 2.5f),
                    0.5f);
        }
        playStage(attack, stage, at, direction);
    }

    /** Plays a stage's particles and sounds from the attack's profile (or a plain boom for the big moments). */
    private void playStage(Attack attack, SpecialStage stage, Vec3d at, Vec3d direction) {
        String name = stage.name().toLowerCase(Locale.ROOT);
        VfxProfile profile = profile(attack.kind);
        float power = 1.0f + attack.variant * 0.5f;
        VfxSubject subject = new VfxSubject(null, at, null, null, direction, 1.0f, power,
                PerformanceManager.Priority.SPECIAL, attack.shooter, null);
        if (!profile.stage(name).isEmpty()) {
            VfxDirector.get().startStage(profile, name, subject);
            return;
        }
        if (stage == SpecialStage.PILLAR || stage == SpecialStage.WAVE || stage == SpecialStage.COLLAPSE) {
            MinecraftClient client = MinecraftClient.getInstance();
            Identifier sound = Identifier.tryParse(FALLBACK_SOUND);
            if (client.world != null && sound != null && VisualConfig.get().effectsVolume() > 0.0f) {
                client.world.playSound(at.x, at.y, at.z, SoundEvent.of(sound), SoundCategory.PLAYERS, 1.4f,
                        stage == SpecialStage.COLLAPSE ? 0.6f : 0.8f, false);
            }
        }
    }

    /** Records the flights' paths and lets go of attacks that have faded; call once a frame. */
    private void frame() {
        float now = VfxDirector.get().now();
        Iterator<Attack> iterator = attacks.values().iterator();
        while (iterator.hasNext()) {
            Attack attack = iterator.next();
            // The clock follows the world's time, which the server may step back a few ticks: only a clock well
            // behind the start (a new world) lets an attack go.
            boolean over = (attack.endedAt >= 0.0f && now - attack.endedAt > LINGER) || now - attack.begun > LONGEST
                    || now < attack.begun - 2.0f;
            if (over) {
                release(attack);
                iterator.remove();
                continue;
            }
            for (Flight flight : attack.flights) {
                TrailPath path = flight.path;
                if (path != null && flight.end == null) {
                    Vec3d head = flight.head(now);
                    path.add(head.x, head.y, head.z, now);
                }
                if (path != null) {
                    path.trim(now, 1.5f);
                }
            }
        }
    }

    /** Stops staging everything (a world change); every path goes back to the pool. */
    public void clear() {
        for (Attack attack : attacks.values()) {
            release(attack);
        }
        attacks.clear();
    }

    /** Attacks staged now (for statistics). */
    public int count() {
        return attacks.size();
    }

    @Override
    public boolean hasGeometry() {
        return !attacks.isEmpty();
    }

    @Override
    public void emit(FxGeometry.Writer writer) {
        float now = VfxDirector.get().now();
        FxQuality quality = FxEngine.get().settings().quality();
        for (Attack attack : attacks.values()) {
            float fade = attack.endedAt < 0.0f ? 1.0f : Math.max(0.0f, 1.0f - (now - attack.endedAt) / LINGER);
            float age = now - attack.begun;
            VfxProfile profile = profile(attack.kind);
            switch (attack.kind) {
                case PHOENIX_FUGA -> phoenix(writer, attack, profile, age, now, fade);
                case INFINITY_BUBBLE -> infinity(writer, attack, profile, age, now, fade);
                case PURPLE_COLLAPSE -> purple(writer, attack, profile, age, now, fade);
                case GATE_OF_BUBBLES -> gate(writer, attack, profile, now, fade);
                case BUBBLE_ARMAGEDDON -> armageddon(writer, attack, profile, age, now, fade, quality);
                case LEVIATHAN_TIDE -> leviathan(writer, attack, profile, now, fade);
            }
            flights(writer, attack, profile, now, quality);
            waves(writer, attack, profile, now, fade);
        }
    }

    // ------------------------------------------------------------------------------------------ The attacks.

    /** The sea dragon's turquoise eyes. */
    private static final int LEVIATHAN_EYES = 0xFF40FFF0;
    private static final float[] PHOENIX_FORM = {14 * TICK, 20 * TICK, 28 * TICK};

    private void phoenix(FxGeometry.Writer writer, Attack attack, VfxProfile profile, float age, float now,
                         float fade) {
        int shell = color(profile, "shell", 0xFFFF8A1E);
        int accent = color(profile, "accent", 0xFFFF3B1F);
        int glow = color(profile, "glow", 0xFFFFC23D);
        if (attack.flights.isEmpty() && attack.shooter != null) {
            float progress = Math.min(1.0f, age / PHOENIX_FORM[Math.max(0, Math.min(2, attack.variant))]);
            Vec3d look = attack.shooter.getRotationVec(1.0f);
            Vec3d at = attack.shooter.getEyePos().add(look.multiply(1.2));
            SpecialShapes.orb(writer, at.x, at.y, at.z, 0.12f + 0.28f * progress, shell);
            int rings = 2 + attack.variant;
            for (int ring = 0; ring < rings; ring++) {
                double spin = (ring % 2 == 0 ? 1.0 : -1.0) * (4.0 + ring * 2.0) * age;
                SpecialShapes.ring(writer, at.x, at.y, at.z, look.x, look.y, look.z, 0.32 + 0.18 * ring,
                        0.035f, ring % 2 == 0 ? glow : accent, spin, progress);
            }
            SpecialShapes.converging(writer, at.x, at.y, at.z, 1.3, 1.0 - progress, 10, attack.seed, 0.03f,
                    SpecialShapes.fade(glow, 0.5f));
        }
        for (Event event : attack.events) {
            float since = now - event.time();
            Vec3d at = event.at();
            switch (event.stage()) {
                case IMPACT -> {
                    if (since < 0.5f) {
                        float size = (1.4f + attack.variant * 0.4f) * (1.0f - since / 0.5f);
                        SpecialShapes.orb(writer, at.x, at.y, at.z, size, SpecialShapes.fade(glow, fade));
                    }
                }
                case PILLAR -> pillar(writer, at, event.value(), since, shell, accent, fade);
                default -> {
                }
            }
        }
    }

    /** A pillar of fire: a thin column forms high above, slams down, burns and fades, a ring on the ground. */
    private static void pillar(FxGeometry.Writer writer, Vec3d at, float radius, float since, int shell,
                               int accent, float fade) {
        double height = 24.0;
        if (since < 0.15f) {
            float share = since / 0.15f;
            SpecialShapes.beam(writer, at.x, at.y + height, at.z, at.x, at.y, at.z, 0.12f,
                    SpecialShapes.fade(accent, share * 0.6f * fade));
            return;
        }
        float slam = Math.min(1.0f, (since - 0.15f) / 0.2f);
        float burn = Math.max(0.0f, 1.0f - (since - 0.35f) / 0.8f);
        if (burn <= 0.0f) {
            return;
        }
        double bottom = at.y + height * (1.0 - slam);
        SpecialShapes.beam(writer, at.x, at.y + height, at.z, at.x, bottom, at.z, radius * 0.9f,
                SpecialShapes.fade(shell, burn * fade));
        SpecialShapes.ring(writer, at.x, at.y + 0.1, at.z, 0.0, 1.0, 0.0, radius * slam, 0.25f,
                SpecialShapes.fade(accent, burn * fade), since * 3.0, 1.0);
    }

    private void infinity(FxGeometry.Writer writer, Attack attack, VfxProfile profile, float age, float now,
                          float fade) {
        int core = color(profile, "core", 0xFFFFFFFF);
        int shell = color(profile, "shell", 0xFF4FA8FF);
        int accent = color(profile, "accent", 0xFFB8E6FF);
        if (attack.flights.isEmpty() && attack.shooter != null) {
            float progress = Math.min(1.0f, age / (16 * TICK));
            Vec3d look = attack.shooter.getRotationVec(1.0f);
            Vec3d at = attack.shooter.getEyePos().add(look.multiply(1.4));
            SpecialShapes.orb(writer, at.x, at.y, at.z, 0.1f + 0.2f * progress, shell);
            sphereRings(writer, at, look, 0.45, 0.03f, accent, age * 3.0, progress);
            SpecialShapes.converging(writer, at.x, at.y, at.z, 1.6, 0.15 + 0.6 * (1.0 - progress), 12, attack.seed,
                    0.025f, SpecialShapes.fade(core, 0.6f));
        }
        for (Event event : attack.events) {
            float since = now - event.time();
            Vec3d at = event.at();
            if (event.stage() == SpecialStage.PULL && since < 2.5f) {
                double radius = event.value();
                SpecialShapes.orb(writer, at.x, at.y, at.z, 0.55f + 0.1f * (float) Math.sin(since * 12.0),
                        SpecialShapes.fade(shell, fade));
                for (int ring = 0; ring < 4; ring++) {
                    double cycle = (since * 0.9 + ring / 4.0) % 1.0;
                    double reach = radius * (1.0 - cycle);
                    SpecialShapes.ring(writer, at.x, at.y, at.z, 0.0, 1.0, 0.0, reach, 0.06f,
                            SpecialShapes.fade(accent, (float) cycle * 0.8f * fade), since * 1.5, 1.0);
                }
                sphereRings(writer, at, new Vec3d(0.0, 1.0, 0.0), radius * 0.35, 0.04f,
                        SpecialShapes.fade(core, 0.7f * fade), since * 0.8, 1.0);
                SpecialShapes.converging(writer, at.x, at.y, at.z, radius, 0.1, 24, attack.seed + 7, 0.03f,
                        SpecialShapes.fade(accent, 0.5f * fade));
            } else if (event.stage() == SpecialStage.COLLAPSE && since < 0.8f) {
                if (since < 0.15f) {
                    SpecialShapes.orb(writer, at.x, at.y, at.z, 1.0f - since / 0.15f, core);
                } else {
                    float grow = (since - 0.15f) / 0.65f;
                    sphereRings(writer, at, new Vec3d(0.0, 1.0, 0.0), event.value() * 1.1 * grow, 0.12f,
                            SpecialShapes.fade(shell, (1.0f - grow) * fade), since, 1.0);
                    SpecialShapes.orb(writer, at.x, at.y, at.z, 2.4f * (1.0f - grow), SpecialShapes.fade(core,
                            (1.0f - grow) * fade));
                }
            }
        }
    }

    private void purple(FxGeometry.Writer writer, Attack attack, VfxProfile profile, float age, float now,
                        float fade) {
        int blue = color(profile, "blue", 0xFF3D7BFF);
        int red = color(profile, "red", 0xFFFF3D6E);
        int core = color(profile, "core", 0xFFFFFFFF);
        int purple = color(profile, "shell", 0xFFB04DFF);
        float orbit = 30 * TICK;
        Event merge = first(attack, SpecialStage.MERGE);
        if (merge == null && attack.shooter != null && age < orbit + 0.3f) {
            float share = Math.min(1.0f, age / orbit);
            double angle = Math.PI * 2.0 * (age * 0.6 + 0.45 * age * age);
            double radius = 1.6 * (1.0 - smooth(Math.max(0.0f, (share - 0.45f) / 0.55f))) + 0.12;
            Vec3d look = attack.shooter.getRotationVec(1.0f);
            Vec3d centre = attack.shooter.getEyePos().add(look.multiply(0.6 + share));
            for (int side = 0; side < 2; side++) {
                int color = side == 0 ? blue : red;
                for (int trail = 0; trail < 10; trail++) {
                    double a0 = angle + side * Math.PI - trail * 0.12;
                    double a1 = a0 - 0.12;
                    Vec3d p0 = centre.add(Math.cos(a0) * radius, 0.25 * Math.sin(a0 * 2.0), Math.sin(a0) * radius);
                    Vec3d p1 = centre.add(Math.cos(a1) * radius, 0.25 * Math.sin(a1 * 2.0), Math.sin(a1) * radius);
                    float tail = 1.0f - trail / 10.0f;
                    writer.segment(p0.x, p0.y, p0.z, 0.12f * tail, SpecialShapes.fade(color, tail), p1.x, p1.y,
                            p1.z, 0.12f * (tail - 0.1f), SpecialShapes.fade(color, tail - 0.1f),
                            FxEffect.Material.EMISSIVE, 1.6f);
                }
                double a = angle + side * Math.PI;
                Vec3d at = centre.add(Math.cos(a) * radius, 0.25 * Math.sin(a * 2.0), Math.sin(a) * radius);
                SpecialShapes.orb(writer, at.x, at.y, at.z, 0.28f, color);
                SpecialShapes.ring(writer, at.x, at.y, at.z, look.x, look.y, look.z, 0.32, 0.03f, color,
                        age * (side == 0 ? 6.0 : -6.0), 1.0);
            }
        }
        if (merge != null) {
            float since = now - merge.time();
            Vec3d at = merge.at();
            if (since < 0.15f) {
                SpecialShapes.orb(writer, at.x, at.y, at.z, 2.2f * since / 0.15f, core);
            } else if (since < 0.6f) {
                SpecialShapes.orb(writer, at.x, at.y, at.z, 2.2f * (1.0f - (since - 0.15f) / 0.45f),
                        SpecialShapes.fade(core, fade));
            }
            if (attack.flights.isEmpty()) {
                SpecialShapes.orb(writer, at.x, at.y, at.z, 0.45f, purple);
                SpecialShapes.ring(writer, at.x, at.y, at.z, merge.direction().x, merge.direction().y,
                        merge.direction().z, 0.6, 0.05f, SpecialShapes.rainbow(since * 0.8), since * 8.0, 1.0);
            }
        }
    }

    private void gate(FxGeometry.Writer writer, Attack attack, VfxProfile profile, float now, float fade) {
        int gold = color(profile, "gold", 0xFFFFC84A);
        int teal = color(profile, "teal", 0xFF3DE0D0);
        for (Event event : attack.events) {
            if (event.stage() != SpecialStage.PORTAL_OPEN) {
                continue;
            }
            portal(writer, event.at(), event.direction(), now - event.time(), fade, gold, teal,
                    formColor(GateForm.byIndex((int) event.value()), gold, teal));
        }
    }

    /** A portal opening square to its facing: gold and turquoise rings turning, a glowing heart, its weapon's tip. */
    private static void portal(FxGeometry.Writer writer, Vec3d at, Vec3d facing, float since, float fade, int gold,
                               int teal, int tip) {
        float open = Math.min(1.0f, since / 0.25f) * fade;
        if (open <= 0.0f) {
            return;
        }
        SpecialShapes.ring(writer, at.x, at.y, at.z, facing.x, facing.y, facing.z, 0.85 * open, 0.07f, gold,
                since * 2.0, 1.0);
        SpecialShapes.ring(writer, at.x, at.y, at.z, facing.x, facing.y, facing.z, 0.6 * open, 0.05f, teal,
                -since * 3.0, 1.0);
        SpecialShapes.ring(writer, at.x, at.y, at.z, facing.x, facing.y, facing.z, 0.42 * open, 0.03f, gold,
                since * 5.0, 0.6);
        writer.glow(at.x, at.y, at.z, 1.1f * open, SpecialShapes.fade(teal, 0.35f),
                FxEffect.Material.EMISSIVE, 1.6f);
        Vec3d point = at.add(facing.normalize().multiply(0.25));
        SpecialShapes.orb(writer, point.x, point.y, point.z, 0.14f * open, tip);
    }

    /**
     * Leviathan Tide's sea dragon, drawn in code along the path its head entity ({@link LeviathanEntity}) has come:
     * a glowing head with turquoise eyes, a body of shrinking water cores and turning rings every few segments.
     * A model renderer of the entity may draw over it; this keeps the dragon readable at every quality.
     */
    private static void leviathan(FxGeometry.Writer writer, Attack attack, VfxProfile profile, float now,
                                  float fade) {
        ClientWorld world = MinecraftClient.getInstance().world;
        if (world == null || fade <= 0.0f) {
            return;
        }
        int shell = SpecialShapes.fade(color(profile, "shell", 0xFF3FE6E0), fade);
        int accent = SpecialShapes.fade(color(profile, "accent", 0xFF7A4BFF), fade);
        int eyes = SpecialShapes.fade(LEVIATHAN_EYES, fade);
        for (Entity entity : world.getEntities()) {
            if (!(entity instanceof LeviathanEntity dragon) || dragon.attackId() != attack.id) {
                continue;
            }
            float size = dragon.size();
            Vec3d head = dragon.getPos();
            Vec3d facing = dragon.getRotationVec(1.0f);
            SpecialShapes.orb(writer, head.x, head.y, head.z, 0.55f * size, shell);
            Vec3d side = facing.crossProduct(new Vec3d(0.0, 1.0, 0.0));
            side = side.lengthSquared() < 1.0e-6 ? new Vec3d(1.0, 0.0, 0.0) : side.normalize();
            Vec3d brow = head.add(facing.multiply(0.4 * size)).add(0.0, 0.2 * size, 0.0);
            for (int eye = -1; eye <= 1; eye += 2) {
                Vec3d at = brow.add(side.multiply(0.3 * size * eye));
                SpecialShapes.orb(writer, at.x, at.y, at.z, 0.1f * size, eyes);
            }
            List<Vec3d> body = dragon.bodySegments();
            Vec3d previous = head;
            for (int index = 0; index < body.size(); index++) {
                Vec3d segment = body.get(index);
                float radius = 0.5f * size * (1.0f - index / (float) (body.size() + 2));
                SpecialShapes.orb(writer, segment.x, segment.y, segment.z, radius, shell);
                Vec3d along = previous.subtract(segment);
                if (index % 3 == 1 && along.lengthSquared() > 1.0e-6) {
                    SpecialShapes.ring(writer, segment.x, segment.y, segment.z, along.x, along.y, along.z,
                            radius * 1.7, 0.05f * size, accent, now * 4.0 + index, 1.0);
                }
                previous = segment;
            }
        }
    }

    private void armageddon(FxGeometry.Writer writer, Attack attack, VfxProfile profile, float age, float now,
                            float fade, FxQuality quality) {
        if (attack.shooter == null) {
            return;
        }
        int core = color(profile, "core", 0xFFFFFFFF);
        int shell = color(profile, "shell", 0xFFC77DFF);
        int teal = color(profile, "glow", 0xFF7DF9FF);
        float gather = 50 * TICK;
        Vec3d eye = attack.shooter.getEyePos();
        double turn = Math.min(age, gather) / TICK * 0.08;
        // Portals round the shooter, opening one after another.
        for (int index = 0; index < 6; index++) {
            float since = age - index * 0.3f;
            if (since <= 0.0f) {
                continue;
            }
            double angle = Math.PI * 2.0 * index / 6.0 + age * 0.3;
            Vec3d at = eye.add(Math.cos(angle) * 3.0, -0.4, Math.sin(angle) * 3.0);
            Vec3d facing = new Vec3d(Math.cos(angle), 0.0, Math.sin(angle));
            portal(writer, at, facing, since, fade, shell, teal, SpecialShapes.rainbow(index / 6.0));
        }
        SpecialGeometry.Point eyePoint = new SpecialGeometry.Point(eye.x, eye.y, eye.z);
        List<SpecialGeometry.Point> crown = CrownFormation.cores(eyePoint, CrownFormation.CORES, turn);
        float grown = Math.min(1.0f, age / gather);
        for (int index = 0; index < crown.size(); index++) {
            if (attack.launchedCores.contains(index) || age < index * 0.1f) {
                continue;
            }
            SpecialGeometry.Point point = crown.get(index);
            SpecialShapes.orb(writer, point.x(), point.y(), point.z(), 0.22f,
                    SpecialShapes.fade(SpecialShapes.rainbow(index / (double) crown.size() + age * 0.2), fade));
        }
        if (attack.launchedCores.size() < CrownFormation.CORES) {
            double top = CrownFormation.HEIGHT + 1.6;
            SpecialShapes.orb(writer, eye.x, eye.y + top, eye.z, (0.3f + 0.6f * grown) * fade, core);
            SpecialShapes.ring(writer, eye.x, eye.y + top, eye.z, 0.0, 1.0, 0.0, 0.8 + 0.6 * grown, 0.05f,
                    SpecialShapes.fade(shell, fade), age * 2.0, grown);
            sparkles(writer, attack, eye, age, fade, quality);
        }
    }

    /** The hundreds of glints circling the crown: a count by quality, placed from the seed and time alone. */
    private static void sparkles(FxGeometry.Writer writer, Attack attack, Vec3d eye, float age, float fade,
                                 FxQuality quality) {
        int count = switch (quality) {
            case LOW -> 40;
            case MEDIUM -> 80;
            case HIGH -> 140;
            case ULTRA -> 220;
        };
        for (int index = 0; index < count; index++) {
            double start = SpecialGeometry.noise(attack.seed, index * 3) * Math.PI * 2.0;
            double speed = 0.4 + SpecialGeometry.noise(attack.seed, index * 3 + 1) * 1.4;
            double lift = SpecialGeometry.noise(attack.seed, index * 3 + 2);
            double angle = start + age * speed;
            double radius = 2.4 + 2.6 * lift;
            double height = CrownFormation.HEIGHT + 0.4 + 2.2 * Math.sin(lift * Math.PI * 4.0 + age);
            float appear = Math.min(1.0f, Math.max(0.0f, age * 2.0f - index / (float) count));
            writer.glow(eye.x + Math.cos(angle) * radius, eye.y + height, eye.z + Math.sin(angle) * radius,
                    0.09f, SpecialShapes.fade(SpecialShapes.rainbow(lift + age * 0.3), appear * fade),
                    FxEffect.Material.EMISSIVE, 1.6f);
        }
    }

    /** The attack's own projectiles: a glowing head and a trail from the attack's profile. */
    private void flights(FxGeometry.Writer writer, Attack attack, VfxProfile profile, float now,
                         FxQuality quality) {
        adapter.target = writer;
        VfxProfile trails = profile.trail().layers().isEmpty() ? fallback(attack.kind) : profile;
        int head = color(profile, "shell", color(trails, "shell", 0xFFFFFFFF));
        for (Flight flight : attack.flights) {
            Vec3d at = flight.head(now);
            if (flight.end == null) {
                float size = attack.kind == SpecialKind.BUBBLE_ARMAGEDDON ? 0.25f : 0.4f;
                SpecialShapes.orb(writer, at.x, at.y, at.z, size, attack.kind == SpecialKind.BUBBLE_ARMAGEDDON
                        ? SpecialShapes.rainbow(flight.index / 20.0) : head);
                SpecialShapes.ring(writer, at.x, at.y, at.z, flight.velocity.x, flight.velocity.y, flight.velocity.z,
                        size * 1.4, 0.03f, SpecialShapes.fade(head, 0.8f), now * 9.0, 1.0);
            }
            TrailPath path = flight.path;
            if (path != null && path.size() > 0) {
                TrailGeometry.Frame frame = flight.end == null
                        ? new TrailGeometry.Frame(now, at.x, at.y, at.z, 1.0f, PerformanceManager.Detail.FULL,
                        quality, true)
                        : new TrailGeometry.Frame(now, Double.NaN, Double.NaN, Double.NaN, 1.0f,
                        PerformanceManager.Detail.FULL, quality, true);
                TrailGeometry.draw(path, trails, frame, adapter);
            }
        }
        adapter.target = null;
    }

    /** Shock waves of every attack: rings rolling out, more of them for the stronger variants, rainbow at the end. */
    private void waves(FxGeometry.Writer writer, Attack attack, VfxProfile profile, float now, float fade) {
        int accent = color(profile, "accent", 0xFFFFE08A);
        for (Event event : attack.events) {
            if (event.stage() != SpecialStage.WAVE && !(event.stage() == SpecialStage.IMPACT
                    && attack.kind == SpecialKind.PURPLE_COLLAPSE)) {
                continue;
            }
            float since = now - event.time();
            float span = attack.kind == SpecialKind.BUBBLE_ARMAGEDDON ? 0.9f : 0.6f;
            double radius = event.stage() == SpecialStage.WAVE ? event.value() : 2.5;
            int rings = attack.kind == SpecialKind.PHOENIX_FUGA ? 1 + attack.variant
                    : attack.kind == SpecialKind.BUBBLE_ARMAGEDDON ? 4 : 2;
            for (int ring = 0; ring < rings; ring++) {
                float local = since - ring * 0.08f;
                if (local < 0.0f || local > span) {
                    continue;
                }
                float share = local / span;
                int color = attack.kind == SpecialKind.BUBBLE_ARMAGEDDON || attack.kind == SpecialKind.PURPLE_COLLAPSE
                        ? SpecialShapes.rainbow(ring * 0.22 + share * 0.5) : accent;
                double tilt = attack.kind == SpecialKind.PURPLE_COLLAPSE ? 0.35 * ring : 0.0;
                SpecialShapes.ring(writer, event.at().x, event.at().y + 0.2, event.at().z, Math.sin(tilt), 1.0,
                        0.0, radius * share, 0.35f * (1.0f - share * 0.6f), SpecialShapes.fade(color,
                                (1.0f - share) * fade), since, 1.0);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ Helpers.

    /** Three rings round a centre on three axes: the outline of a sphere. */
    private static void sphereRings(FxGeometry.Writer writer, Vec3d at, Vec3d axis, double radius, float width,
                                    int color, double turn, double arc) {
        Vec3d one = axis.lengthSquared() > 1.0e-6 ? axis.normalize() : new Vec3d(0.0, 1.0, 0.0);
        Vec3d two = one.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        if (two.lengthSquared() < 1.0e-6) {
            two = new Vec3d(1.0, 0.0, 0.0);
        }
        Vec3d three = one.crossProduct(two);
        SpecialShapes.ring(writer, at.x, at.y, at.z, one.x, one.y, one.z, radius, width, color, turn, arc);
        SpecialShapes.ring(writer, at.x, at.y, at.z, two.x, two.y, two.z, radius, width, color, -turn * 1.3, arc);
        SpecialShapes.ring(writer, at.x, at.y, at.z, three.x, three.y, three.z, radius, width, color, turn * 0.7,
                arc);
    }

    @Nullable
    private static Event first(Attack attack, SpecialStage stage) {
        for (Event event : attack.events) {
            if (event.stage() == stage) {
                return event;
            }
        }
        return null;
    }

    private static float smooth(float share) {
        float t = Math.max(0.0f, Math.min(1.0f, share));
        return t * t * (3.0f - 2.0f * t);
    }

    private static int formColor(GateForm form, int gold, int teal) {
        return switch (form) {
            case ARROW -> teal;
            case SPEAR -> gold;
            case BLADE -> 0xFFFFFFFF;
            case ROCKET -> 0xFFFF7AE0;
        };
    }

    /** A palette colour of the attack's profile, or a default. */
    private static int color(VfxProfile profile, String key, int fallback) {
        return profile.color(new VfxTint(key, fallback));
    }

    /** The attack's profile ({@code special/<attack>}), or an empty one. */
    private static VfxProfile profile(SpecialKind kind) {
        return VfxDirector.get().profile("special/" + kind.id());
    }

    /** A plain trail for an attack's flights when its profile has none: a bright core in a soft sheath. */
    private VfxProfile fallback(SpecialKind kind) {
        return fallbacks.computeIfAbsent(kind, key -> VfxProfileParser.parse("special/" + key.id() + "#fallback",
                JsonParser.parseString(switch (key) {
                    case PHOENIX_FUGA -> FALLBACK_TRAIL.formatted("#FFFFF0B0", "#FFFF7A1E", "#FFFF3B1F");
                    case INFINITY_BUBBLE -> FALLBACK_TRAIL.formatted("#FFFFFFFF", "#FF4FA8FF", "#FFB8E6FF");
                    case PURPLE_COLLAPSE -> FALLBACK_TRAIL.formatted("#FFFFFFFF", "#FFB04DFF", "#FFFF3D6E");
                    case GATE_OF_BUBBLES -> FALLBACK_TRAIL.formatted("#FFFFFFFF", "#FFFFC84A", "#FF3DE0D0");
                    case BUBBLE_ARMAGEDDON -> FALLBACK_TRAIL.formatted("#FFFFFFFF", "#FFC77DFF", "#FF7DF9FF");
                    case LEVIATHAN_TIDE -> FALLBACK_TRAIL.formatted("#FFE6FFFF", "#FF3FE6E0", "#FF7A4BFF");
                }).getAsJsonObject(), name -> null, warning -> { }));
    }

    private static final String FALLBACK_TRAIL = """
            {"palette": {"core": "%s", "shell": "%s", "accent": "%s"},
             "trail": {"length": 1.0, "layers": [
               {"kind": "core", "width": [[0, 0.12], [1, 0]], "color": "core", "fade": 0.3},
               {"kind": "sheath", "width": [[0, 0.45], [1, 0.05]], "color": "shell", "alpha": 0.7,
                "fade": 0.6, "material": "emissive"},
               {"kind": "bands", "count": 2, "radius": 0.18, "twist": 900, "width": 0.04, "color": "accent",
                "fade": 0.45}]}}""";

    private void makeRoom() {
        if (attacks.size() < MAX_ATTACKS) {
            return;
        }
        Attack oldest = null;
        for (Attack attack : attacks.values()) {
            if (oldest == null || attack.begun < oldest.begun) {
                oldest = attack;
            }
        }
        if (oldest != null) {
            release(oldest);
            attacks.remove(oldest.id);
        }
    }

    private void release(Attack attack) {
        for (Flight flight : attack.flights) {
            if (flight.path != null) {
                paths.release(flight.path);
                flight.path = null;
            }
        }
        attack.flights.clear();
    }

    /** Passes trail geometry on to the effects engine's writer. */
    private static final class Adapter implements TrailGeometry.Writer {
        @Nullable
        private FxGeometry.Writer target;

        @Override
        public void segment(double ax, double ay, double az, float widthA, int colorA, double bx, double by,
                            double bz, float widthB, int colorB, FxEffect.Material material, float glow) {
            FxGeometry.Writer writer = target;
            if (writer != null && writer.accepts(material)) {
                writer.segment(ax, ay, az, widthA, colorA, bx, by, bz, widthB, colorB, material, glow);
            }
        }

        @Override
        public void glow(double x, double y, double z, float size, int color,
                         FxEffect.Material material, float glow) {
            FxGeometry.Writer writer = target;
            if (writer != null && writer.accepts(material)) {
                writer.glow(x, y, z, size, color, material, glow);
            }
        }
    }
}
