package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.net.UltimateStatePayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;

/** What the client knows of its player's own ultimate, from the server's state messages. */
@Environment(EnvType.CLIENT)
public final class UltimateClientState {

    @Nullable
    private static UltimateKind kind;
    private static int left;
    private static int cooldown;
    private static boolean active;
    private static boolean rechoose = true;
    private static float range;
    private static float radius;
    /** The ultimates the player may choose (a mask of {@code UltimateKind.bit()}); the first two before any news. */
    private static int available = UltimateKind.BUBBLE_APOCALYPSE.bit() | UltimateKind.ABYSSAL_SINGULARITY.bit();
    private static long receivedAt;
    private static boolean known;

    private UltimateClientState() {
    }

    /** Takes a state message; {@code now} is the client's tick count. */
    static void accept(UltimateStatePayload payload, long now) {
        kind = UltimateKind.byIndex(payload.kind());
        left = Math.max(0, payload.left());
        cooldown = Math.max(0, payload.cooldown());
        active = payload.active();
        rechoose = payload.rechoose();
        range = payload.range();
        radius = payload.radius();
        available = payload.available();
        receivedAt = now;
        known = true;
    }

    /** Forgets everything (leaving the world). */
    static void clear() {
        kind = null;
        left = 0;
        cooldown = 0;
        active = false;
        known = false;
    }

    /** Whether the player may choose an ultimate (the expansion's are sealed until their sigil is broken). */
    public static boolean available(UltimateKind candidate) {
        return (available & candidate.bit()) != 0;
    }

    /** The chosen ultimate, or null. */
    @Nullable
    public static UltimateKind kind() {
        return kind;
    }

    /** Ticks until it is ready, counting down since the last message. */
    public static int left(long now) {
        return (int) Math.max(0L, left - (now - receivedAt));
    }

    /** How far through its cooldown it is, 0 (just used) to 1 (ready). */
    public static float readiness(long now) {
        if (cooldown <= 0) {
            return 1.0f;
        }
        return 1.0f - Math.min(1.0f, left(now) / (float) cooldown);
    }

    /** Whether one of the player's own is running. */
    public static boolean active() {
        return active;
    }

    /** Whether the server lets the player switch. */
    public static boolean rechoose() {
        return rechoose;
    }

    /** How far the chosen one can be cast, blocks. */
    public static float range() {
        return range;
    }

    /** How far the chosen one's blast reaches, blocks. */
    public static float radius() {
        return radius;
    }

    /** Whether the server has said anything yet (it has the mod). */
    public static boolean known() {
        return known;
    }
}
