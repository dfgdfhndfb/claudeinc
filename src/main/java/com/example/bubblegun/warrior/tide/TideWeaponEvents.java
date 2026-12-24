package com.example.bubblegun.warrior.tide;

import com.example.bubblegun.warrior.WarriorMove;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Server-side events of the tide weapons, for systems still to come (Combo Destruction, Environmental Reactions,
 * Bubble Fusion, Living Projectiles) to react to them without the weapons knowing about them. Listeners run on the
 * server thread inside the blow; they must not start or cancel the weapon's moves themselves.
 */
public final class TideWeaponEvents {

    /** A strike of the Tidal Breaker (combo, air, charged, special) landed on at least one creature. */
    public static final Event<ComboHit> COMBO_HIT = EventFactory.createArrayBacked(ComboHit.class,
            listeners -> (player, move, hits, pressure) -> {
                for (ComboHit listener : listeners) {
                    listener.onComboHit(player, move, hits, pressure);
                }
            });

    /** A big impact of the Tidal Breaker: the heavy wave, a charged slam, Ocean Breaker, a landing, the abilities. */
    public static final Event<BigImpact> BIG_IMPACT = EventFactory.createArrayBacked(BigImpact.class,
            listeners -> (player, stage, at, radius) -> {
                for (BigImpact listener : listeners) {
                    listener.onBigImpact(player, stage, at, radius);
                }
            });

    private TideWeaponEvents() {
    }

    /** Listens for landed combo strikes. */
    @FunctionalInterface
    public interface ComboHit {

        /**
         * A strike landed.
         *
         * @param move     the move it belongs to
         * @param hits     how many creatures it hurt
         * @param pressure the Ocean Pressure after it (stacks)
         */
        void onComboHit(ServerPlayerEntity player, WarriorMove move, int hits, int pressure);
    }

    /** Listens for big impacts. */
    @FunctionalInterface
    public interface BigImpact {

        /**
         * An impact struck the ground.
         *
         * @param stage  which one (the stage clients were told about)
         * @param at     where
         * @param radius how far it reached, blocks
         */
        void onBigImpact(ServerPlayerEntity player, TideStage stage, Vec3d at, double radius);
    }
}
