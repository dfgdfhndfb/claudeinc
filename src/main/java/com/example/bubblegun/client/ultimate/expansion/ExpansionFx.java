package com.example.bubblegun.client.ultimate.expansion;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.fx.BubbleFX;
import com.example.bubblegun.client.fx.FxParams;
import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.client.ultimate.UltimateClientConfig;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;

/**
 * What the expansion's ultimates play from code rather than from their stage profiles: particle effects along
 * their shapes (thinned by the player's effect intensity and the distance), their own sounds for single moments (a
 * portal opening, a meteor landing, a hand rising), never more than {@link #MAX_SOUNDS_PER_TICK} a tick, at the
 * ultimates' volume setting, and camera shakes at the ultimates' camera setting.
 */
@Environment(EnvType.CLIENT)
final class ExpansionFx {

    /** The most sounds the expansion plays from code in one client tick (a wave of meteors lands together). */
    static final int MAX_SOUNDS_PER_TICK = 3;
    /** Code-spawned effects of set pieces this size are seen from twice the usual effects range. */
    private static final float FAR = 2.0f;
    private static final Map<String, SoundEvent> SOUNDS = new HashMap<>();
    private static final Map<String, Identifier> EFFECTS = new HashMap<>();
    private static int soundsThisTick;

    private ExpansionFx() {
    }

    /** A new client tick: the sound budget starts again. */
    static void newTick() {
        soundsThisTick = 0;
    }

    /** The id of one of the expansion's effects, {@code fx/ultimate/<name>.json}. */
    static Identifier effect(String name) {
        return EFFECTS.computeIfAbsent(name, key -> BubbleFX.id("ultimate/" + key));
    }

    /** Plays one of the expansion's effects at a point, {@code scale} times its size. */
    static void spawn(String name, Vec3d at, float scale, ExpansionDetail detail) {
        spawn(name, at, scale, Vec3d.ZERO, detail);
    }

    /** Plays one of the expansion's effects at a point, aimed along a direction (zero for none). */
    static void spawn(String name, Vec3d at, float scale, Vec3d direction, ExpansionDetail detail) {
        if (!(scale > 0.0f) || !Float.isFinite(scale)) {
            return;
        }
        FxParams params = FxParams.DEFAULT.withScale(scale).withDensity(detail.density())
                .withDirection((float) direction.x, (float) direction.y, (float) direction.z);
        FxEngine.get().spawn(effect(name), at, params, FAR);
    }

    /**
     * Plays one of the ultimates' sounds ({@code ultimate.<name>}, e.g. {@code heavens_drop.impact}) at a point,
     * unless this tick's budget is spent.
     *
     * @return whether it played
     */
    static boolean sound(String name, Vec3d at, float volume, float pitch) {
        ClientWorld world = MinecraftClient.getInstance().world;
        float loudness = UltimateClientConfig.get().loudness();
        if (world == null || soundsThisTick >= MAX_SOUNDS_PER_TICK || !(volume > 0.0f) || !(loudness > 0.0f)
                || VisualConfig.get().effectsVolume() <= 0.0f) {
            return false;
        }
        soundsThisTick++;
        SoundEvent event = SOUNDS.computeIfAbsent(name, key -> SoundEvent.of(Identifier.of(BubbleGunMod.MOD_ID,
                "ultimate." + key)));
        world.playSound(at.x, at.y, at.z, event, SoundCategory.PLAYERS, volume * loudness,
                Math.max(0.5f, Math.min(2.0f, pitch)), false);
        return true;
    }

    /** Shakes the camera of players near a point, as strongly as the ultimates' camera setting allows. */
    static void shake(Vec3d at, float strength, float radius, float seconds) {
        float camera = UltimateClientConfig.get().camera();
        if (camera > 0.0f) {
            BubbleFX.shake(at, strength * camera, radius, seconds);
        }
    }
}
