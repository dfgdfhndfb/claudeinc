package com.example.bubblegun.client.warrior;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.anim.motion.warrior.TidalBreakerHead;
import com.example.bubblegun.client.anim.motion.warrior.TidalBreakerMotion;
import com.example.bubblegun.client.geo.AnimationController;
import com.example.bubblegun.client.geo.AnimationParameters;
import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoPose;
import com.example.bubblegun.client.geo.GeoRenderer;
import com.example.bubblegun.client.geo.GeoResources;
import com.example.bubblegun.client.geo.GeoStates;
import com.example.bubblegun.client.ranger.RangerModels;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.tide.OceanPressure;
import com.example.bubblegun.warrior.tide.TidalBreakerPayload;
import com.example.bubblegun.warrior.tide.TideComponents;
import com.example.bubblegun.warrior.tide.TideStage;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.MissingSprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Draws the Tidal Breaker with its detailed model ({@link TidalBreakerHead}): the core's whirlpool turning, bubbles
 * orbiting, water breathing and veins flashing always; the head's own part of every move (the core lighting on the
 * equip, flaring through each blow, a whirlpool forming as it charges, Tidal Impact and World Tidebreaker); and the
 * Ocean Pressure gauge (five rings on the shaft and the core's glow) following the hammer's stacks. In the inventory,
 * a frame or on the ground it shows its gauge as it is, without moving.
 *
 * <p>World Tidebreaker is not a warrior move: the hammer's stage messages ({@link TidalBreakerPayload}, through
 * {@link TideStageReceiver}) reach {@link #onStage}, which plays the raise and the slam on the holder
 * ({@link TidalBreakerMotion#WORLD_POWER} under {@link WarriorMove#CHARGE}); {@link #tick} ends it after the
 * recovery.
 */
@Environment(EnvType.CLIENT)
public final class TidalBreakerVisuals implements WarriorWeaponRenderer.Detailed {

    private static final Identifier MODEL = Identifier.of(BubbleGunMod.MOD_ID, TidalBreakerHead.MODEL);
    private static final Identifier TEXTURE = Identifier.of(BubbleGunMod.MOD_ID, TidalBreakerHead.TEXTURE);
    private static final float TICKS_PER_SECOND = 20.0f;
    private static final float IDLE_FADE = 0.2f;
    private static final String PRESSURE_LAYER = "pressure";
    private static final String MOVE_LAYER = "move";
    private static final String FLASH_LAYER = "flash";
    private static final String SPRINT_LAYER = "sprint";

    /** Players (entity ids) whose World Tidebreaker is under way here, ended by {@link #tick} after it. */
    private static final Set<Integer> WORLD_RUNS = new HashSet<>();

    /** The pressure each holder's gauge shows, and when (holder age, ticks) it was last moved. */
    private record Shown(float pressure, float time) {
    }

    private final Map<LivingEntity, Shown> shown = new WeakHashMap<>();
    private final AnimationParameters stillParameters = new AnimationParameters();
    /** The pose of the hammer where no one holds it, from its own controller (only its gauge is posed). */
    @Nullable
    private AnimationController still;
    @Nullable
    private GeoPose stillPose;
    private int stillGeneration = -1;

    @Override
    public void draw(@Nullable LivingEntity holder, ItemStack stack, MatrixStack matrices,
                     VertexConsumerProvider consumers, int light, float tickDelta) {
        GeoModel model = GeoResources.model(MODEL);
        GeoPose pose = holder == null ? still(model, pressure(stack)) : animate(holder, stack, model, tickDelta);
        Identifier skin = GeoResources.loaded(MODEL) ? TEXTURE : MissingSprite.getMissingSpriteId();
        matrices.push();
        RangerModels.toWeaponSpace(matrices);
        GeoRenderer.render(model, pose, skin, null, matrices, consumers, light, OverlayTexture.DEFAULT_UV, 0xFFFFFFFF,
                new GeoRenderer.Detail(0.0f, false, holder != null, null));
        matrices.pop();
    }

    /** Takes one of the hammer's stage messages ({@link TideStageReceiver}) for the entity it names. */
    public static void onPayload(MinecraftClient client, TidalBreakerPayload payload) {
        TideStage stage = TideStage.byIndex(payload.stage());
        Entity entity = client.world == null ? null : client.world.getEntityById(payload.entityId());
        if (stage != null && entity != null) {
            onStage(client, entity, stage);
        }
    }

    /**
     * What a stage message changes in the wielder's moves: World Tidebreaker's raise plays it (and holds the local
     * player's inputs through its slam and recovery), its cancel ends it; Tidal Impact's raise and a landing wave
     * join their moves at the moment they name (the raise and the AIR slam's impact) if their start went unheard.
     */
    public static void onStage(MinecraftClient client, Entity entity, TideStage stage) {
        boolean own = entity == client.player;
        switch (stage) {
            case WORLD_RAISE -> {
                WarriorAnimations.play(entity, WarriorMove.CHARGE, TidalBreakerMotion.WORLD_POWER);
                WORLD_RUNS.add(entity.getId());
                if (own) {
                    WarriorInput.holdFor(client.player, Math.round(TidalBreakerMotion.WORLD_TICKS));
                }
            }
            case WORLD_CANCEL -> {
                if (WORLD_RUNS.remove(entity.getId())) {
                    WarriorAnimations.play(entity, WarriorMove.CANCEL, 0.0f);
                }
                if (own) {
                    WarriorInput.releaseHold(client.player);
                }
            }
            case TIDAL_RAISE -> joinAtImpact(entity, WarriorMove.SPECIAL);
            case LANDING_WAVE -> joinAtImpact(entity, WarriorMove.AIR);
            default -> {
                // The other stages are effects only: the moves they belong to were animated from their own start.
            }
        }
    }

    /** Ends every World Tidebreaker that has run its course (or was replaced by another move). Once a tick. */
    public static void tick(MinecraftClient client) {
        if (WORLD_RUNS.isEmpty()) {
            return;
        }
        Iterator<Integer> runs = WORLD_RUNS.iterator();
        while (runs.hasNext()) {
            Entity entity = client.world == null ? null : client.world.getEntityById(runs.next());
            if (!(entity instanceof LivingEntity holder)) {
                runs.remove();
                continue;
            }
            WarriorAnimations.Playing playing = WarriorAnimations.move(holder, WarriorMove.CHARGE, 0.0f);
            if (playing == null || playing.power() < TidalBreakerMotion.WORLD_POWER) {
                runs.remove();
            } else if (playing.elapsed(holder, 0.0f) >= TidalBreakerMotion.WORLD_TICKS) {
                // Over: back to rest (the charge it rode on would otherwise be held).
                WarriorAnimations.play(holder, WarriorMove.CANCEL, 0.0f);
                runs.remove();
            }
        }
    }

    /** Forgets every World Tidebreaker under way (leaving a world). */
    public static void reset() {
        WORLD_RUNS.clear();
    }

    /** Joins a move at its first impact, unless the entity is already playing it. */
    private static void joinAtImpact(Entity entity, WarriorMove move) {
        WarriorWeaponItem weapon = WarriorAnimations.held(entity);
        if (weapon == null || !(entity instanceof LivingEntity living)
                || WarriorAnimations.move(living, move, 0.0f) != null) {
            return;
        }
        WarriorWeaponSpec.MoveTiming timing = weapon.spec().timing(move);
        if (timing != null) {
            WarriorAnimations.playFrom(entity, move, 1.0f, timing.impact());
        }
    }

    /** The stacks of Ocean Pressure on a hammer now (0 without a world or a component). */
    private static int pressure(ItemStack stack) {
        OceanPressure pressure = stack.get(TideComponents.OCEAN_PRESSURE);
        MinecraftClient client = MinecraftClient.getInstance();
        if (pressure == null || client.world == null) {
            return 0;
        }
        return pressure.at(client.world.getTime());
    }

    private GeoPose animate(LivingEntity holder, ItemStack stack, GeoModel model, float tickDelta) {
        GeoStates.State state = GeoStates.of(holder, model);
        AnimationController controller = state.controller();
        GeoAnimation idle = animation(TidalBreakerHead.IDLE);
        if (idle != null) {
            controller.play(idle, IDLE_FADE);
        }
        float now = holder.age + tickDelta;
        Shown before = shown.get(holder);
        float pressure = TidalBreakerHead.follow(before == null ? Float.NaN : before.pressure(), pressure(stack),
                before == null ? 0.0f : (now - before.time()) / TICKS_PER_SECOND);
        shown.put(holder, new Shown(pressure, now));
        stand(controller.layer(PRESSURE_LAYER), TidalBreakerHead.PRESSURE, pressure);

        WarriorAnimations.Playing playing = WarriorAnimations.move(holder, tickDelta);
        WarriorMove move = playing == null ? null : playing.move();
        boolean world = playing != null && move == WarriorMove.CHARGE
                && playing.power() >= TidalBreakerMotion.WORLD_POWER;
        String name = move == null ? null : TidalBreakerHead.forMove(move, world);
        if (name == null) {
            controller.layer(MOVE_LAYER).stop();
        } else {
            float ticks = playing.elapsed(holder, tickDelta);
            float seconds = TidalBreakerHead.CHARGE.equals(name) ? WarriorAnimations.charge(holder, tickDelta)
                    : ticks / TICKS_PER_SECOND;
            stand(controller.layer(MOVE_LAYER), name, seconds);
        }
        WarriorAnimations.Playing flash = WarriorAnimations.flash(holder, tickDelta);
        if (flash != null && flash.move() == WarriorMove.CRIT) {
            stand(controller.layer(FLASH_LAYER), TidalBreakerHead.CRIT, flash.elapsed(holder, tickDelta)
                    / TICKS_PER_SECOND);
        } else {
            controller.layer(FLASH_LAYER).stop();
        }
        GeoAnimation sprint = animation(TidalBreakerHead.SPRINT);
        if (sprint != null) {
            controller.layer(SPRINT_LAYER).play(sprint).weight(holder.isSprinting() && move == null ? 1.0f : 0.0f);
        }
        return state.pose(tickDelta);
    }

    /** The pose of a hammer nobody holds: its gauge showing its pressure. */
    private GeoPose still(GeoModel model, int pressure) {
        if (still == null || stillPose == null || stillGeneration != GeoResources.generation()) {
            still = new AnimationController(model);
            stillPose = new GeoPose(model.boneCount());
            stillGeneration = GeoResources.generation();
        }
        stand(still.layer(PRESSURE_LAYER), TidalBreakerHead.PRESSURE, pressure);
        still.pose(0.0f, stillParameters, stillPose);
        return stillPose;
    }

    /** Stands a layer at a moment of one of the head's animations (stops it if the model lacks it). */
    private static void stand(AnimationController.Layer layer, String name, float seconds) {
        GeoAnimation animation = animation(name);
        if (animation == null) {
            layer.stop();
            return;
        }
        layer.play(animation).time(seconds).weight(1.0f);
    }

    @Nullable
    private static GeoAnimation animation(String name) {
        return GeoResources.animation(TidalBreakerHead.animation(name));
    }
}
