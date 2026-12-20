package com.example.bubblegun.client.fx.game;

import com.example.bubblegun.client.fx.FxParams;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.FxSettings;
import com.example.bubblegun.client.fx.render.FxCompat;
import com.example.bubblegun.client.vfx.game.VfxDirector;
import com.example.bubblegun.client.vfx.game.VfxOverlay;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;

/**
 * {@code /bubblefx}, a client-side command for trying effects and changing their settings:
 * <ul>
 *   <li>{@code play <effect> [scale]}: plays an effect three blocks in front of you;</li>
 *   <li>{@code aura <effect>} / {@code aura off}: wears an effect as an aura (it comes back after respawning);</li>
 *   <li>{@code shake [strength]}: shakes the camera;</li>
 *   <li>{@code quality low|medium|high|ultra}, {@code toggle bloom|distortion|particles|shake|fov|pulses};</li>
 *   <li>{@code list}, {@code stats}, {@code overlay} (the profiling overlay).</li>
 * </ul>
 * Settings changed here are saved to {@code config/bubblegun-fx.json}.
 */
@Environment(EnvType.CLIENT)
public final class FxCommand {

    private static final SuggestionProvider<FabricClientCommandSource> EFFECTS = (context, builder) ->
            CommandSource.suggestIdentifiers(FxEngine.get().effects().keySet(), builder);

    private FxCommand() {
    }

    /** Registers the command. Call once from the client entrypoint. */
    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registries) -> register(dispatcher));
    }

    private static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        LiteralArgumentBuilder<FabricClientCommandSource> quality = ClientCommandManager.literal("quality");
        for (FxQuality preset : FxQuality.values()) {
            quality.then(ClientCommandManager.literal(preset.name().toLowerCase(Locale.ROOT))
                    .executes(context -> update(context, "quality", settings -> settings.withQuality(preset))));
        }
        LiteralArgumentBuilder<FabricClientCommandSource> toggle = ClientCommandManager.literal("toggle");
        toggle.then(switchFor("bloom", settings -> new FxSettings(settings.quality(), !settings.bloom(),
                settings.distortion(), settings.particles(), settings.shake(), settings.fov(),
                settings.screenPulses())));
        toggle.then(switchFor("distortion", settings -> new FxSettings(settings.quality(), settings.bloom(),
                !settings.distortion(), settings.particles(), settings.shake(), settings.fov(),
                settings.screenPulses())));
        toggle.then(switchFor("particles", settings -> new FxSettings(settings.quality(), settings.bloom(),
                settings.distortion(), !settings.particles(), settings.shake(), settings.fov(),
                settings.screenPulses())));
        toggle.then(switchFor("shake", settings -> new FxSettings(settings.quality(), settings.bloom(),
                settings.distortion(), settings.particles(), !settings.shake(), settings.fov(),
                settings.screenPulses())));
        toggle.then(switchFor("fov", settings -> new FxSettings(settings.quality(), settings.bloom(),
                settings.distortion(), settings.particles(), settings.shake(), !settings.fov(),
                settings.screenPulses())));
        toggle.then(switchFor("pulses", settings -> new FxSettings(settings.quality(), settings.bloom(),
                settings.distortion(), settings.particles(), settings.shake(), settings.fov(),
                !settings.screenPulses())));
        dispatcher.register(ClientCommandManager.literal("bubblefx")
                .then(ClientCommandManager.literal("play")
                        .then(ClientCommandManager.argument("effect", IdentifierArgumentType.identifier())
                                .suggests(EFFECTS)
                                .executes(context -> play(context, 1.0f))
                                .then(ClientCommandManager.argument("scale", FloatArgumentType.floatArg(0.1f, 10.0f))
                                        .executes(context -> play(context,
                                                FloatArgumentType.getFloat(context, "scale"))))))
                .then(ClientCommandManager.literal("aura")
                        .then(ClientCommandManager.literal("off").executes(FxCommand::auraOff))
                        .then(ClientCommandManager.argument("effect", IdentifierArgumentType.identifier())
                                .suggests(EFFECTS)
                                .executes(FxCommand::aura)))
                .then(ClientCommandManager.literal("shake")
                        .executes(context -> shake(context, 0.6f))
                        .then(ClientCommandManager.argument("strength", FloatArgumentType.floatArg(0.0f, 1.0f))
                                .executes(context -> shake(context, FloatArgumentType.getFloat(context, "strength")))))
                .then(quality)
                .then(toggle)
                .then(ClientCommandManager.literal("list").executes(FxCommand::list))
                .then(ClientCommandManager.literal("stats").executes(FxCommand::stats))
                .then(ClientCommandManager.literal("overlay").executes(context -> {
                    context.getSource().sendFeedback(Text.translatable(VfxOverlay.toggle()
                            ? "command.bubblegun.fx.overlay_on" : "command.bubblegun.fx.overlay_off"));
                    return 1;
                })));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> switchFor(
            String name, UnaryOperator<FxSettings> change) {
        return ClientCommandManager.literal(name).executes(context -> update(context, name, change));
    }

    private static int play(CommandContext<FabricClientCommandSource> context, float scale) {
        Identifier id = context.getArgument("effect", Identifier.class);
        if (!FxEngine.get().effects().containsKey(id)) {
            context.getSource().sendError(Text.translatable("command.bubblegun.fx.unknown", id.toString()));
            return 0;
        }
        PlayerEntity player = context.getSource().getPlayer();
        Vec3d at = player.getEyePos().add(player.getRotationVec(1.0f).multiply(3.0));
        FxEngine.get().spawn(id, at, FxParams.DEFAULT.withScale(scale));
        context.getSource().sendFeedback(Text.translatable("command.bubblegun.fx.played", id.toString()));
        return 1;
    }

    private static int aura(CommandContext<FabricClientCommandSource> context) {
        Identifier id = context.getArgument("effect", Identifier.class);
        if (!FxEngine.get().effects().containsKey(id)) {
            context.getSource().sendError(Text.translatable("command.bubblegun.fx.unknown", id.toString()));
            return 0;
        }
        FxEngine.get().setPlayerAura(id);
        context.getSource().sendFeedback(Text.translatable("command.bubblegun.fx.aura", id.toString()));
        return 1;
    }

    private static int auraOff(CommandContext<FabricClientCommandSource> context) {
        FxEngine.get().setPlayerAura(null);
        context.getSource().sendFeedback(Text.translatable("command.bubblegun.fx.aura_off"));
        return 1;
    }

    private static int shake(CommandContext<FabricClientCommandSource> context, float strength) {
        FxEngine.get().shake(context.getSource().getPlayer().getPos(), strength, 16.0f, 0.6f);
        if (!FxEngine.get().settings().shake()) {
            context.getSource().sendFeedback(Text.translatable("command.bubblegun.fx.shake_off"));
        }
        return 1;
    }

    private static int update(CommandContext<FabricClientCommandSource> context, String what,
                              UnaryOperator<FxSettings> change) {
        FxSettings updated = change.apply(FxEngine.get().settings());
        FxEngine.get().setSettings(updated);
        FxConfig.save(updated);
        context.getSource().sendFeedback(Text.translatable("command.bubblegun.fx.settings", describe(updated)));
        return 1;
    }

    private static int list(CommandContext<FabricClientCommandSource> context) {
        List<String> names = new ArrayList<>();
        for (Identifier id : FxEngine.get().effects().keySet()) {
            names.add(id.toString());
        }
        names.sort(null);
        context.getSource().sendFeedback(Text.translatable("command.bubblegun.fx.list", names.size(),
                String.join(", ", names)));
        return names.size();
    }

    private static int stats(CommandContext<FabricClientCommandSource> context) {
        FxEngine engine = FxEngine.get();
        context.getSource().sendFeedback(Text.translatable("command.bubblegun.fx.stats", engine.pool().size(),
                engine.pool().capacity(), engine.instanceCount(), engine.effects().size(), FxCompat.describe(),
                FxClient.postProcessingState()));
        context.getSource().sendFeedback(Text.translatable("command.bubblegun.fx.settings",
                describe(engine.settings())));
        context.getSource().sendFeedback(Text.translatable("command.bubblegun.fx.vfx_stats",
                VfxDirector.get().describe()));
        return 1;
    }

    private static String describe(FxSettings settings) {
        return "quality=" + settings.quality().name().toLowerCase(Locale.ROOT) + ", bloom=" + onOff(settings.bloom())
                + ", distortion=" + onOff(settings.distortion()) + ", particles=" + onOff(settings.particles())
                + ", shake=" + onOff(settings.shake()) + ", fov=" + onOff(settings.fov()) + ", pulses="
                + onOff(settings.screenPulses());
    }

    private static String onOff(boolean value) {
        return value ? "on" : "off";
    }
}
