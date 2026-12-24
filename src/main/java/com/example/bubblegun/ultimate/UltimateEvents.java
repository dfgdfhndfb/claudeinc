package com.example.bubblegun.ultimate;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.util.math.Vec3d;

/**
 * Server-side events of the ultimates, for other systems to react to them (fusing bubbles, environmental reactions,
 * combo destruction, weapon awakening...) without the ultimates knowing about them. Listeners run on the server
 * thread, inside the cast's tick; they must not end or start ultimates themselves.
 */
public final class UltimateEvents {

    /** A cast has started (after its first tick). */
    public static final Event<Cast> CAST = EventFactory.createArrayBacked(Cast.class, listeners -> ultimate -> {
        for (Cast listener : listeners) {
            listener.onCast(ultimate);
        }
    });

    /** A cast struck hard somewhere: a crash, a meteor, a clutch, a final volley. */
    public static final Event<Impact> IMPACT = EventFactory.createArrayBacked(Impact.class,
            listeners -> (ultimate, at, radius) -> {
                for (Impact listener : listeners) {
                    listener.onImpact(ultimate, at, radius);
                }
            });

    /** A cast has ended, by itself or stopped. */
    public static final Event<End> END = EventFactory.createArrayBacked(End.class, listeners -> ultimate -> {
        for (End listener : listeners) {
            listener.onEnd(ultimate);
        }
    });

    private UltimateEvents() {
    }

    /** Listens for casts starting. */
    @FunctionalInterface
    public interface Cast {

        /** A cast has started. */
        void onCast(ActiveUltimate ultimate);
    }

    /** Listens for heavy blows. */
    @FunctionalInterface
    public interface Impact {

        /**
         * A cast struck.
         *
         * @param at     where
         * @param radius how far the blow reached, blocks
         */
        void onImpact(ActiveUltimate ultimate, Vec3d at, double radius);
    }

    /** Listens for casts ending. */
    @FunctionalInterface
    public interface End {

        /** A cast has ended. */
        void onEnd(ActiveUltimate ultimate);
    }
}
