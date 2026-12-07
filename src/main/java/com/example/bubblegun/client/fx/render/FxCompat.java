package com.example.bubblegun.client.fx.render;

import com.example.bubblegun.BubbleGunMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * What other rendering mods are doing. With an Iris shader pack active the game's frame goes through the pack's own
 * pipeline, so the engine's own framebuffers and shaders would fight it: post-processing turns off and the effects
 * draw with vanilla shaders and stand-ins (halo sprites for bloom, faint ripple sprites for distortion). Sodium only
 * changes how terrain is drawn and needs nothing.
 *
 * <p>Iris is asked through its public API by reflection, so it is not needed to build or run.
 */
@Environment(EnvType.CLIENT)
public final class FxCompat {

    private static final Logger LOGGER = BubbleGunMod.LOGGER;
    private static final String IRIS_API = "net.irisshaders.iris.api.v0.IrisApi";

    private static boolean probed;
    private static @Nullable Object irisApi;
    private static @Nullable Method shaderPackInUse;
    private static boolean irisBroken;

    private FxCompat() {
    }

    /** Whether Iris is installed. */
    public static boolean irisLoaded() {
        return FabricLoader.getInstance().isModLoaded("iris");
    }

    /** Whether Sodium is installed. */
    public static boolean sodiumLoaded() {
        return FabricLoader.getInstance().isModLoaded("sodium");
    }

    /**
     * Whether an Iris shader pack is drawing the world now. If Iris is installed but cannot be asked, the answer is
     * yes: turning post-processing off is the safe guess.
     */
    public static boolean shaderPackActive() {
        if (!probed) {
            probe();
        }
        Object api = irisApi;
        Method query = shaderPackInUse;
        if (api == null || query == null) {
            return irisBroken;
        }
        try {
            return Boolean.TRUE.equals(query.invoke(api));
        } catch (IllegalAccessException | InvocationTargetException | RuntimeException exception) {
            LOGGER.warn("Bubble Gun effects: could not ask Iris whether a shader pack is on; assuming it is",
                    exception);
            irisApi = null;
            irisBroken = true;
            return true;
        }
    }

    private static void probe() {
        probed = true;
        if (!irisLoaded()) {
            return;
        }
        try {
            Class<?> api = Class.forName(IRIS_API);
            irisApi = api.getMethod("getInstance").invoke(null);
            shaderPackInUse = api.getMethod("isShaderPackInUse");
            LOGGER.info("Bubble Gun effects: Iris found; post-processing turns off while a shader pack is on");
        } catch (ReflectiveOperationException | RuntimeException exception) {
            LOGGER.warn("Bubble Gun effects: Iris is installed but its API could not be found; post-processing "
                    + "stays off", exception);
            irisApi = null;
            irisBroken = true;
        }
    }

    /** A line for logs and the stats command: which rendering mods are present and active. */
    public static String describe() {
        return "iris=" + (irisLoaded() ? (shaderPackActive() ? "shader pack on" : "no shader pack") : "absent")
                + ", sodium=" + (sodiumLoaded() ? "present" : "absent");
    }
}
