package com.example.bubblegun.client.tide;

import com.example.bubblegun.client.anim.motion.warrior.WeaponAnchors;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.fx.render.FxRenderer;
import com.example.bubblegun.client.slash.BladeAnchors;
import com.example.bubblegun.client.slash.WeaponSlashes;
import com.example.bubblegun.client.tide.logic.TideHammerShapes;
import com.example.bubblegun.client.ultimate.logic.BudgetWriter;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.ultimate.logic.OceanShapes;
import com.example.bubblegun.client.vfx.game.VfxDirector;
import com.example.bubblegun.client.warrior.TideStageReceiver;
import com.example.bubblegun.client.warrior.WarriorAnimations;
import com.example.bubblegun.client.warrior.WarriorInput;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.tide.OceanPressure;
import com.example.bubblegun.warrior.tide.TidalBreakerPayload;
import com.example.bubblegun.warrior.tide.TideComponents;
import com.example.bubblegun.warrior.tide.TideRules;
import com.example.bubblegun.warrior.tide.TideStage;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Tidal Breaker's water, as every client draws it: the moments its server sends ({@link TidalBreakerPayload},
 * one per {@link TideStage}) each drawn and heard where they happen - hit splashes, the heavy blow's rings and wave,
 * the charge's whirlpool round the head and its pulsing shell, the critical's deep pulse, landing waves, Tidal
 * Impact, Ocean Breaker rolling forward and bursting, World Tidebreaker gathering and striking (or collapsing when
 * called off), synergy jets - and Ocean Pressure, read from every held hammer's item component, glowing on its head
 * with up to five small water rings (in first person too). The swings' own water arcs are the weapon's swing style
 * ({@code SlashStyles}); nothing here changes damage or hitboxes.
 */
@Environment(EnvType.CLIENT)
public final class TidalBreakerVfx implements FxGeometry {

    /** The hammer's item and model id. */
    public static final String ITEM = "tidal_breaker";
    private static final TidalBreakerVfx INSTANCE = new TidalBreakerVfx();
    /** Moments are drawn within this distance of the camera, blocks (World Tidebreaker reaches further). */
    private static final double REACH = 96.0;
    private static final double WORLD_REACH = 160.0;
    /** The most moments kept at once; the oldest give way. */
    private static final int MAX_MOMENTS = 96;
    /** A charge not refreshed for this long has ended, seconds. */
    private static final float CHARGE_HOLD = 0.6f;
    /** How long each kind of moment is drawn, seconds (the world blow's film lingers). */
    private static final float SHORT_LIFE = 1.5f;
    private static final float TIDAL_LIFE = 2.6f;
    private static final float BREAKER_LIFE = 3.0f;
    private static final float WORLD_LIFE = 7.0f;
    /** The World Tidebreaker's structure collapses over this long when it is called off, seconds. */
    private static final float CANCEL_FADE = 1.0f;
    /** The hammer's head in model space when its anchors are missing, blocks along −z from the grip. */
    private static final float FALLBACK_HEAD = 1.9f;
    /** Pixels per block. */
    private static final float PIXEL = 1.0f / 16.0f;
    /** Ocean Pressure's rings are drawn this much smaller in first person (the hand is close to the eye). */
    private static final double FIRST_PERSON_SCALE = 0.45;
    /** Holders' own sounds are followed within this distance of the camera, blocks, for at most so many. */
    private static final double HEARD = 32.0;
    private static final int MAX_HOLDERS = 16;
    /** The moves heard as a heavy swing (the framework's swing sound is the light one). */
    private static final Set<WarriorMove> HEAVY_MOVES = EnumSet.of(WarriorMove.COMBO_4, WarriorMove.AIR,
            WarriorMove.CHARGED, WarriorMove.SPECIAL);
    /** Each stack of Ocean Pressure gained is heard this much higher. */
    private static final float PRESSURE_PITCH_STEP = 0.06f;
    /** The wielder's hammer hums with the sea every so many ticks while it holds pressure, louder per stack. */
    private static final int HUM_TICKS = 80;
    private static final float HUM_VOLUME = 0.12f;
    private static final float HUM_VOLUME_PER_STACK = 0.05f;

    /** One moment the server sent. */
    private record Moment(TideStage stage, int entityId, Vec3d at, Vec3d direction, int level, float value, int seed,
                          float time) {
    }

    /** What the client last saw of a player holding the hammer, for the sounds no message carries. */
    private static final class Holder {
        @Nullable
        private WarriorAnimations.Playing move;
        /** Ocean Pressure's stacks last tick; −1 before the first look (a hammer picked up full is no gain). */
        private int stacks = -1;
        /** The wielder's age when the hum last played. */
        private int hummed = Integer.MIN_VALUE / 2;
        private long seen;
    }

    private final List<Moment> moments = new ArrayList<>();
    private final Map<Integer, Holder> holders = new HashMap<>();
    /** Every kind of moment heard since joining the world (for the CI run's checks). */
    private final Set<TideStage> heard = EnumSet.noneOf(TideStage.class);
    private final BudgetWriter budget = new BudgetWriter();
    private long ticks;
    /** Whether anyone in the world holds the hammer (its Ocean Pressure may show), refreshed every tick. */
    private boolean held;

    private TidalBreakerVfx() {
    }

    /** The one instance. */
    public static TidalBreakerVfx get() {
        return INSTANCE;
    }

    /** Hooks it into the effects renderer, the network and the game. Call once from the client entrypoint. */
    public static void register() {
        FxRenderer.addGeometry(INSTANCE);
        // One receiver for the hammer's stages is shared with the model's animations (TideStageReceiver).
        TideStageReceiver.listen(INSTANCE::onStage);
        ClientTickEvents.END_CLIENT_TICK.register(INSTANCE::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(INSTANCE::clear));
    }

    /** A moment from the server: remembered for drawing, heard now. */
    public void onStage(MinecraftClient client, TidalBreakerPayload payload) {
        TideStage stage = payload.tideStage();
        if (stage == null || client.world == null || stage == TideStage.WORLD_COOLDOWN) {
            return;
        }
        float now = VfxDirector.get().now();
        Vec3d at = new Vec3d(payload.x(), payload.y(), payload.z());
        Moment moment = new Moment(stage, payload.entityId(), at, new Vec3d(payload.dx(), payload.dy(), payload.dz()),
                payload.level(), payload.value(), payload.seed(), now);
        if (stage == TideStage.CHARGE) {
            moments.removeIf(old -> old.stage() == TideStage.CHARGE && old.entityId() == moment.entityId());
        }
        if (moments.size() >= MAX_MOMENTS) {
            moments.remove(0);
        }
        moments.add(moment);
        heard.add(stage);
        sound(moment);
        holdWielder(client, moment);
    }

    private static void sound(Moment moment) {
        Vec3d at = moment.at();
        switch (moment.stage()) {
            case CHARGE -> {
                if (moment.level() >= 3) {
                    TideAudio.play("hammer.charged", at, 0.8f, 1.0f);
                } else if (moment.level() == 1) {
                    TideAudio.play("hammer.charge", at, 0.8f, 1.0f);
                }
            }
            case SWING_SPLASH -> TideAudio.play("hammer.light_swing", at, 0.7f, 1.0f + 0.05f * moment.level());
            case HEAVY_WAVE, CHARGED_SLAM -> TideAudio.play("hammer.ground_impact", at, 1.0f,
                    moment.level() > 0 ? 0.9f : 1.0f);
            case OCEAN_BREAKER -> TideAudio.play("hammer.ocean_breaker", at, 1.0f, 1.0f);
            case OCEAN_BREAKER_END -> TideAudio.play("hammer.breaker_burst", at, 1.0f, 1.0f);
            case CRITICAL_PULSE -> TideAudio.play("hammer.critical", at, 1.0f, moment.level() > 0 ? 0.85f : 1.0f);
            case LANDING_WAVE -> TideAudio.play("hammer.landing", at, 0.9f, 1.0f);
            case TIDAL_RAISE -> TideAudio.play("hammer.charge", at, 0.9f, 1.2f);
            case TIDAL_SLAM -> TideAudio.play("hammer.tidal_impact", at, 1.0f, 1.0f);
            case TIDAL_JET, SYNERGY_JET -> TideAudio.play("hammer.soap_jet", at, 0.7f, 1.0f);
            case WORLD_RAISE -> TideAudio.play("hammer.world_gather", at, 1.0f, 1.0f);
            case WORLD_SLAM -> TideAudio.play("hammer.world_impact", at, 1.0f, 1.0f);
            case WORLD_COLUMN, WORLD_BLAST -> TideAudio.play("hammer.world_secondary", at, 0.9f, 1.0f);
            default -> {
            }
        }
    }

    /** Notes who holds the hammer and plays the sounds no message carries (heavy swings, pressure, hum). */
    private void tick(MinecraftClient client) {
        held = false;
        ClientWorld world = client.world;
        if (world == null) {
            holders.clear();
            return;
        }
        Vec3d camera = client.gameRenderer.getCamera().getPos();
        ticks++;
        for (AbstractClientPlayerEntity player : world.getPlayers()) {
            if (!holds(player)) {
                continue;
            }
            held = true;
            if (player.squaredDistanceTo(camera) > HEARD * HEARD) {
                continue;
            }
            Holder holder = holders.get(player.getId());
            if (holder == null) {
                if (holders.size() >= MAX_HOLDERS) {
                    continue;
                }
                holder = new Holder();
                holders.put(player.getId(), holder);
            }
            holder.seen = ticks;
            listen(client, world, player, holder);
        }
        holders.values().removeIf(holder -> holder.seen != ticks);
    }

    /** One holder's sounds: a heavy swing's whoosh, a stack of Ocean Pressure gained, the wielder's own hum. */
    private static void listen(MinecraftClient client, ClientWorld world, AbstractClientPlayerEntity player,
                               Holder holder) {
        Vec3d at = player.getEyePos();
        WarriorAnimations.Playing move = WarriorAnimations.move(player, 0.0f);
        if (move != null && !move.equals(holder.move) && HEAVY_MOVES.contains(move.move())) {
            TideAudio.play("hammer.heavy_swing", at, 0.8f, move.move() == WarriorMove.SPECIAL ? 0.85f : 1.0f);
        }
        holder.move = move;
        OceanPressure pressure = player.getMainHandStack().get(TideComponents.OCEAN_PRESSURE);
        int stacks = pressure == null ? 0 : pressure.at(world.getTime());
        if (holder.stacks >= 0 && stacks > holder.stacks) {
            TideAudio.play("hammer.pressure", at, 0.55f, 0.9f + PRESSURE_PITCH_STEP * stacks);
        }
        holder.stacks = stacks;
        if (player == client.player && stacks > 0 && player.age - holder.hummed >= HUM_TICKS) {
            holder.hummed = player.age;
            TideAudio.play("hammer.idle", at, HUM_VOLUME + HUM_VOLUME_PER_STACK * stacks, 1.0f);
        }
    }

    /** Whether a player holds the hammer in the main hand. */
    private static boolean holds(AbstractClientPlayerEntity player) {
        return player.getMainHandStack().getItem() instanceof WarriorWeaponItem weapon
                && ITEM.equals(weapon.spec().id());
    }

    /**
     * World Tidebreaker keeps the wielder busy from the raise until the slam plus {@link
     * TideRules#WORLD_RECOVERY_TICKS}: the local wielder's weapon inputs wait that long (the server ignores them
     * anyway), or until the move is called off.
     */
    private static void holdWielder(MinecraftClient client, Moment moment) {
        ClientPlayerEntity player = client.player;
        if (player == null || player.getId() != moment.entityId()) {
            return;
        }
        if (moment.stage() == TideStage.WORLD_RAISE) {
            WarriorInput.holdFor(player, moment.level() + TideRules.WORLD_RECOVERY_TICKS);
        } else if (moment.stage() == TideStage.WORLD_CANCEL) {
            WarriorInput.releaseHold(player);
        }
    }

    /** How long a moment is drawn, seconds. */
    private static float life(Moment moment) {
        return switch (moment.stage()) {
            case CHARGE -> CHARGE_HOLD;
            case TIDAL_RAISE -> moment.level() / 20.0f + 0.2f;
            case TIDAL_SLAM -> TIDAL_LIFE;
            case OCEAN_BREAKER -> Math.max(1, Math.round(moment.value())) / 20.0f + 0.4f;
            case OCEAN_BREAKER_END -> BREAKER_LIFE;
            case WORLD_RAISE -> moment.level() / 20.0f + 0.2f;
            case WORLD_SLAM -> WORLD_LIFE;
            case WORLD_CANCEL -> CANCEL_FADE;
            default -> SHORT_LIFE;
        };
    }

    // -------------------------------------------------------------------------------------------- Drawing.

    @Override
    public boolean hasGeometry() {
        return held || !moments.isEmpty();
    }

    @Override
    public void emit(FxGeometry.Writer writer) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (world == null) {
            return;
        }
        float now = VfxDirector.get().now();
        Iterator<Moment> iterator = moments.iterator();
        while (iterator.hasNext()) {
            Moment moment = iterator.next();
            float age = now - moment.time();
            if (age > life(moment) || age < -2.0f) {
                iterator.remove();
                continue;
            }
            boolean grand = moment.stage().name().startsWith("WORLD_");
            ExpansionDetail detail = TideDetail.at(moment.at(), grand ? WORLD_REACH : REACH);
            if (detail != null) {
                draw(budget.start(writer, detail.budget()), world, moment, age, now, detail);
            }
        }
        for (AbstractClientPlayerEntity player : world.getPlayers()) {
            pressure(writer, client, world, player, now);
        }
    }

    private void draw(FxGeometry.Writer writer, ClientWorld world, Moment moment, float age, float now,
                      ExpansionDetail detail) {
        Vec3d at = moment.at();
        long seed = moment.seed() * 31L + moment.entityId();
        switch (moment.stage()) {
            case CHARGE -> {
                Vec3d head = head(moment.entityId());
                Vec3d where = head == null ? at : head;
                Vec3d axis = axis(moment.entityId(), moment.direction());
                TideHammerShapes.whirlpool(writer, where.x, where.y, where.z, axis.x, axis.y, axis.z,
                        moment.level() / 3.0, moment.level() >= 3, now, detail, seed, 1.0f);
            }
            case SWING_SPLASH -> TideHammerShapes.splash(writer, at.x, at.y, at.z, Math.max(0.6, moment.value()),
                    age, detail, seed, 1.0f);
            case HEAVY_WAVE, CHARGED_SLAM -> {
                double size = Math.max(0.6, moment.value() / TideHammerShapes.WAVE.radius());
                TideHammerShapes.impactWave(writer, at.x, at.y, at.z, size, age, now, detail, seed, 1.0f);
                if (age < 0.4f) {
                    TideHammerShapes.head(writer, at.x, at.y + 0.6, at.z, 0.0, 1.0, 0.0, 1.0 - age / 0.4, now,
                            detail, 1.0f);
                }
            }
            case OCEAN_BREAKER -> breaker(writer, moment, age, now, detail, seed);
            case OCEAN_BREAKER_END -> TideHammerShapes.breakerBurst(writer, at.x, at.y, at.z, moment.level(), age,
                    now, detail, seed, 1.0f);
            case CRITICAL_PULSE -> TideHammerShapes.deepPulse(writer, at.x, at.y, at.z, age, detail, seed, 1.0f);
            case LANDING_WAVE -> TideHammerShapes.landing(writer, at.x, at.y, at.z, age, now, detail, seed, 1.0f);
            case TIDAL_RAISE -> TideHammerShapes.tidalImpact(writer, at.x, at.y, at.z, Math.max(1.0, moment.value()),
                    Math.min(1.0, age * 20.0 / Math.max(1, moment.level())), -1.0, now, detail, seed, 1.0f);
            case TIDAL_SLAM -> TideHammerShapes.tidalImpact(writer, at.x, at.y, at.z, Math.max(1.0, moment.value()),
                    1.0, age, now, detail, seed, 1.0f);
            case TIDAL_JET, SYNERGY_JET -> TideHammerShapes.groundSurge(writer, at.x, at.y, at.z,
                    Math.max(0.4, moment.value()), age, now, detail, seed, 1.0f);
            case WORLD_RAISE -> {
                Vec3d head = head(moment.entityId());
                Entity wielder = world.getEntityById(moment.entityId());
                Vec3d hammer = head != null ? head : wielder != null ? wielder.getPos().add(0.0, 3.0, 0.0) : at;
                double share = Math.min(1.0, age * 20.0 / Math.max(1, moment.level()));
                TideHammerShapes.worldGather(writer, at.x, at.y, at.z, Math.max(2.0, moment.value()), hammer.x,
                        hammer.y, hammer.z, share, now, detail, seed, cancelFade(moment, now));
            }
            case WORLD_SLAM -> TideHammerShapes.worldBlow(writer, at.x, at.y, at.z, Math.max(2.0, moment.value()),
                    age, WORLD_LIFE - 1.0, now, detail, seed, 1.0f);
            case WORLD_COLUMN -> TideHammerShapes.groundSurge(writer, at.x, at.y, at.z,
                    Math.max(0.8, moment.value()), age, now, detail, seed, 1.0f);
            case WORLD_BLAST -> OceanShapes.crash(writer, at.x, at.y, at.z, Math.max(1.0, moment.value()), 1.5, age,
                    now, detail, seed, 1.0f);
            default -> {
            }
        }
    }

    /** Ocean Breaker's wave rolling from its start along its way over its travel ticks, its wake behind it. */
    private static void breaker(FxGeometry.Writer writer, Moment moment, float age, float now,
                                ExpansionDetail detail, long seed) {
        int travel = Math.max(1, Math.round(moment.value()));
        double share = Math.min(1.0, age * 20.0 / travel);
        Vec3d way = moment.direction();
        Vec3d front = moment.at().add(way.multiply(share));
        OceanShapes.WaveFrame frame = TideHammerShapes.breakerFrame(front.x, front.y, front.z, way.x, way.z,
                moment.level());
        double width = moment.seed() > 0 ? moment.seed() / 10.0 : frame.width();
        OceanShapes.WaveFrame sized = new OceanShapes.WaveFrame(front.x, front.y, front.z, way.x, way.z, width,
                frame.height());
        float fade = share >= 1.0 ? (float) Math.max(0.0, 1.0 - (age - travel / 20.0) / 0.4) : 1.0f;
        TideHammerShapes.breaker(writer, sized, moment.level(), way.length() * share, now, detail, seed, fade);
    }

    /** How much of World Tidebreaker's gathering is left: it collapses when the wielder's raise is called off. */
    private float cancelFade(Moment raise, float now) {
        for (Moment moment : moments) {
            if (moment.stage() == TideStage.WORLD_CANCEL && moment.entityId() == raise.entityId()
                    && moment.time() >= raise.time()) {
                return Math.max(0.0f, 1.0f - (now - moment.time()) / CANCEL_FADE);
            }
        }
        return 1.0f;
    }

    /** Ocean Pressure glowing on a player's held hammer: a glow and one small water ring per stack. */
    private void pressure(FxGeometry.Writer writer, MinecraftClient client, ClientWorld world,
                          AbstractClientPlayerEntity player, float now) {
        if (!holds(player)) {
            return;
        }
        ItemStack stack = player.getMainHandStack();
        OceanPressure pressure = stack.get(TideComponents.OCEAN_PRESSURE);
        int stacks = pressure == null ? 0 : pressure.at(world.getTime());
        if (stacks <= 0) {
            return;
        }
        Vec3d head = head(player.getId());
        if (head == null) {
            return;
        }
        ExpansionDetail detail = TideDetail.at(head, REACH);
        if (detail == null) {
            return;
        }
        boolean firstPerson = player == client.player && client.options.getPerspective().isFirstPerson();
        Vec3d axis = axis(player.getId(), player.getRotationVec(1.0f));
        TideHammerShapes.pressure(budget.start(writer, detail.budget()), head.x, head.y, head.z, axis.x, axis.y,
                axis.z, stacks, firstPerson ? FIRST_PERSON_SCALE : 1.0, now, detail, 1.0f);
    }

    /** Where a wielder's hammer head is now in the world, or null if the hammer is not being drawn. */
    @Nullable
    private static Vec3d head(int entityId) {
        WeaponAnchors anchors = BladeAnchors.of(ITEM);
        if (anchors == null) {
            return WeaponSlashes.weaponPoint(entityId, 0.0f, 0.0f, -FALLBACK_HEAD);
        }
        WeaponAnchors.Point root = anchors.bladeRoot();
        WeaponAnchors.Point tip = anchors.bladeTip();
        return WeaponSlashes.weaponPoint(entityId, (root.x() + tip.x()) * 0.5f * PIXEL,
                (root.y() + tip.y()) * 0.5f * PIXEL, (root.z() + tip.z()) * 0.5f * PIXEL);
    }

    /** The way a wielder's haft points (grip to head), or {@code fallback} if the hammer is not being drawn. */
    private static Vec3d axis(int entityId, Vec3d fallback) {
        Vec3d head = head(entityId);
        Vec3d grip = WeaponSlashes.weaponPoint(entityId, 0.0f, 0.0f, 0.0f);
        if (head == null || grip == null || head.squaredDistanceTo(grip) < 1.0e-6) {
            return fallback.lengthSquared() > 1.0e-6 ? fallback.normalize() : new Vec3d(0.0, 1.0, 0.0);
        }
        return head.subtract(grip).normalize();
    }

    /** Clears every moment (leaving the world). */
    public void clear() {
        moments.clear();
        holders.clear();
        heard.clear();
        held = false;
    }

    /** Whether a moment of this kind has been heard since joining the world. */
    public boolean heard(TideStage stage) {
        return heard.contains(stage);
    }

    /** Moments drawn now (for the CI run and statistics). */
    public int count() {
        return moments.size();
    }
}
