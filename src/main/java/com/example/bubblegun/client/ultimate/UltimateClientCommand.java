package com.example.bubblegun.client.ultimate;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.text.Text;

import java.util.Locale;

/**
 * {@code /bubblefx ultimate intensity [value]}: shows or sets how much of the expansion's ultimates is drawn
 * ({@link UltimateClientConfig#effectIntensity}, {@value UltimateClientConfig#MIN_INTENSITY} to 1), saved with the
 * player's ultimate settings. It joins the effects command ({@code /bubblefx}); the two register the same root and
 * brigadier merges their branches.
 */
@Environment(EnvType.CLIENT)
public final class UltimateClientCommand {

    private UltimateClientCommand() {
    }

    /** Registers the command. Call once from the client entrypoint. */
    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registries) -> register(dispatcher));
    }

    private static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(ClientCommandManager.literal("bubblefx")
                .then(ClientCommandManager.literal("ultimate")
                        .then(ClientCommandManager.literal("intensity")
                                .executes(context -> {
                                    context.getSource().sendFeedback(Text.translatable(
                                            "command.bubblegun.fx.ultimate_intensity", percent(
                                                    UltimateClientConfig.get().intensity())));
                                    return 1;
                                })
                                .then(ClientCommandManager.argument("value", FloatArgumentType.floatArg(
                                                UltimateClientConfig.MIN_INTENSITY, 1.0f))
                                        .executes(context -> {
                                            UltimateClientConfig.setIntensity(
                                                    FloatArgumentType.getFloat(context, "value"));
                                            context.getSource().sendFeedback(Text.translatable(
                                                    "command.bubblegun.fx.ultimate_intensity_set", percent(
                                                            UltimateClientConfig.get().intensity())));
                                            return 1;
                                        })))));
    }

    private static String percent(float share) {
        return String.format(Locale.ROOT, "%d%%", Math.round(share * 100.0f));
    }
}
