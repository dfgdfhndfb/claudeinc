package com.example.bubblegun.client;

import com.example.bubblegun.BubbleGunMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;

/**
 * A start-up check for continuous integration: launched with {@code -Dbubblegun.smokeTest=true} (the
 * {@code runSmokeClient} Gradle task), the client waits until the title screen is up with every resource loaded
 * (models, shaders, effects, sounds), logs {@value #PASSED} and quits, or, with {@code -Dbubblegun.smokeWorld=true},
 * hands over to {@link SmokeWorldRun} and quits when it is done. A crash on the way fails the run; so does never
 * reaching the title screen, by the CI step's timeout. Without the property nothing is registered.
 */
@Environment(EnvType.CLIENT)
public final class SmokeTest {

    /** The line CI looks for in the log. */
    public static final String PASSED = "Bubble Gun smoke test passed";
    /** The system property that turns the check on. */
    private static final String PROPERTY = "bubblegun.smokeTest";
    /** How long the title screen must stay up (ticks) before the run counts as healthy: first frames drawn. */
    private static final int SETTLE_TICKS = 60;

    private static int settled;
    /** Whether the in-world run ({@link SmokeWorldRun}) took over after the title screen. */
    private static boolean inWorld;

    private SmokeTest() {
    }

    /** Arms the check when the property is set. Call once from the client entrypoint. */
    public static void register() {
        if (!Boolean.getBoolean(PROPERTY)) {
            return;
        }
        BubbleGunMod.LOGGER.info("Bubble Gun smoke test armed: quitting once the title screen is up");
        ClientTickEvents.END_CLIENT_TICK.register(SmokeTest::tick);
    }

    private static void tick(MinecraftClient client) {
        if (inWorld) {
            if (SmokeWorldRun.tick(client)) {
                client.scheduleStop();
                inWorld = false;
            }
            return;
        }
        if (!(client.currentScreen instanceof TitleScreen) || client.getOverlay() != null) {
            settled = 0;
            return;
        }
        settled++;
        if (settled == SETTLE_TICKS) {
            BubbleGunMod.LOGGER.info(PASSED);
            if (SmokeWorldRun.enabled()) {
                inWorld = true;
            } else {
                client.scheduleStop();
            }
        }
    }
}
