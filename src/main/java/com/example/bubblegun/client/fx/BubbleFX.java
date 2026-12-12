package com.example.bubblegun.client.fx;

import com.example.bubblegun.client.fx.game.FxEngine;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * The effects engine's public face. Effects are JSON files ({@code assets/<namespace>/fx/<name>.json}, see
 * {@link FxEffectParser} for the format) named by id: {@code bubblegun:big_pop} is
 * {@code assets/bubblegun/fx/big_pop.json}.
 *
 * <p>Everything here is client side and must be called on the render thread (in a client tick, an event, a
 * renderer). In multiplayer, call it from whatever the client already hears about: entities appearing and
 * disappearing, packets, sounds. Asking for an effect that does not exist logs one warning and does nothing.
 *
 * <pre>{@code
 * BubbleFX.spawn(BubbleFX.id("big_pop"), pos, FxParams.DEFAULT.withScale(1.5f));
 * BubbleFX.attachAura(player, BubbleFX.id("aura"));
 * BubbleFX.shake(pos, 0.4f, 16.0f, 0.5f);
 * }</pre>
 */
@Environment(EnvType.CLIENT)
public final class BubbleFX {

    private BubbleFX() {
    }

    /** An effect id in this mod's namespace ({@code bubblegun:<name>}). */
    public static Identifier id(String name) {
        return Identifier.of("bubblegun", name);
    }

    /**
     * Plays an effect once.
     *
     * @param id       the effect
     * @param position where
     * @param params   size, tint and strength for this playing ({@link FxParams#DEFAULT} as designed)
     * @return the playing effect, or null if it did not start (no world, no such effect, too far away)
     */
    public static @Nullable FxInstance spawn(Identifier id, Vec3d position, FxParams params) {
        return FxEngine.get().spawn(id, position, params);
    }

    /** Plays an effect once, as designed. */
    public static @Nullable FxInstance spawn(Identifier id, Vec3d position) {
        return spawn(id, position, FxParams.DEFAULT);
    }

    /**
     * Attaches an effect to a creature: it follows it until {@link #detachAura} or until the creature is gone
     * (dies, despawns, unloads), then winds down by itself. Attaching the same effect twice keeps the first.
     *
     * @return the playing effect, or null if it did not start
     */
    public static @Nullable FxInstance attachAura(Entity entity, Identifier id, FxParams params) {
        return FxEngine.get().attach(entity, id, params);
    }

    /** Attaches an effect to a creature, as designed. */
    public static @Nullable FxInstance attachAura(Entity entity, Identifier id) {
        return attachAura(entity, id, FxParams.DEFAULT);
    }

    /**
     * Attaches an effect to a bone of the model a creature is drawn with (its armour, say): it follows the bone as
     * the model moves and falls back to the creature's middle while the bone is not drawn (first person,
     * invisible). The model's renderer must record that bone ({@code GeoArmorRenderer.Animator#anchors}).
     *
     * @return the playing effect, or null if it did not start
     */
    public static @Nullable FxInstance attachAura(Entity entity, Identifier id, FxParams params, String bone) {
        return FxEngine.get().attach(entity, id, params, bone);
    }

    /** Takes an effect attached to a bone off a creature; its particles live out their lives. */
    public static void detachAura(Entity entity, Identifier id, String bone) {
        FxEngine.get().detach(entity, id, bone);
    }

    /** Takes an attached effect off a creature; its particles live out their lives. */
    public static void detachAura(Entity entity, Identifier id) {
        FxEngine.get().detach(entity, id);
    }

    /**
     * Shakes the camera, less the further the camera is from {@code position}.
     *
     * @param position where the shake comes from
     * @param strength how hard at the source (0..1)
     * @param radius   how far away it is felt at all, blocks
     * @param seconds  how long it takes to die away
     */
    public static void shake(Vec3d position, float strength, float radius, float seconds) {
        FxEngine.get().shake(position, strength, radius, seconds);
    }
}
