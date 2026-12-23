package com.example.bubblegun.ultimate;

import com.example.bubblegun.ultimate.core.UltimateKind;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.util.Collection;

/**
 * Commands of the ultimates.
 *
 * <ul>
 *   <li>{@code /ultimate menu | choose <id> | cast | cancel | info} — for every player: open the choice screen,
 *       choose, cast where they look, call it off, see what they have.</li>
 *   <li>{@code /bubblegun ultimate reset [players] | cooldown [players] | arena | demo <id> | reload} — for
 *       operators: make players choose again, end cooldowns, build the test arena, cast either one for show (no
 *       cooldown), reload the config.</li>
 * </ul>
 */
public final class UltimateCommands {

    private UltimateCommands() {
    }

    /** Registers the commands. */
    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("ultimate")
                .then(CommandManager.literal("menu").executes(context -> {
                    Ultimates.sync(context.getSource().getPlayerOrThrow(), true);
                    return 1;
                }))
                .then(CommandManager.literal("choose")
                        .then(CommandManager.argument("ultimate", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    for (UltimateKind kind : UltimateKind.values()) {
                                        builder.suggest(kind.id());
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(context -> {
                                    UltimateKind kind = kind(context);
                                    return Ultimates.choose(context.getSource().getPlayerOrThrow(), kind, false)
                                            ? 1 : 0;
                                })))
                .then(CommandManager.literal("cast").executes(context -> {
                    ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                    return Ultimates.cast(player, lookPoint(player), false) ? 1 : 0;
                }))
                .then(CommandManager.literal("cancel").executes(context ->
                        Ultimates.cancel(context.getSource().getPlayerOrThrow()) ? 1 : 0))
                .then(CommandManager.literal("info").executes(context -> {
                    ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                    UltimateData data = UltimateData.of(player);
                    UltimateKind kind = data.kind();
                    long left = data.left(player.getServer().getOverworld().getTime());
                    Text name = kind == null ? Text.translatable("ultimate.bubblegun.none_name")
                            : Text.translatable("ultimate.bubblegun." + kind.id() + ".name");
                    context.getSource().sendFeedback(() -> Text.translatable("command.bubblegun.ultimate.info",
                            name, (left + 19) / 20), false);
                    return 1;
                })));

        dispatcher.register(CommandManager.literal("bubblegun")
                .requires(source -> source.hasPermissionLevel(2))
                .then(admin()));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> admin() {
        return CommandManager.literal("ultimate")
                .then(CommandManager.literal("reset")
                        .executes(context -> {
                            Ultimates.reset(context.getSource().getPlayerOrThrow());
                            return 1;
                        })
                        .then(CommandManager.argument("players", EntityArgumentType.players())
                                .executes(context -> {
                                    Collection<ServerPlayerEntity> players =
                                            EntityArgumentType.getPlayers(context, "players");
                                    players.forEach(Ultimates::reset);
                                    return players.size();
                                })))
                .then(CommandManager.literal("cooldown")
                        .executes(context -> {
                            Ultimates.clearCooldown(context.getSource().getPlayerOrThrow());
                            return 1;
                        })
                        .then(CommandManager.argument("players", EntityArgumentType.players())
                                .executes(context -> {
                                    Collection<ServerPlayerEntity> players =
                                            EntityArgumentType.getPlayers(context, "players");
                                    players.forEach(Ultimates::clearCooldown);
                                    return players.size();
                                })))
                .then(CommandManager.literal("unseal")
                        .then(CommandManager.argument("ultimate", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    for (UltimateKind kind : UltimateKind.values()) {
                                        if (kind.expansion()) {
                                            builder.suggest(kind.id());
                                        }
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(context -> {
                                    Ultimates.unseal(context.getSource().getPlayerOrThrow(), kind(context));
                                    return 1;
                                })
                                .then(CommandManager.argument("players", EntityArgumentType.players())
                                        .executes(context -> {
                                            UltimateKind kind = kind(context);
                                            Collection<ServerPlayerEntity> players =
                                                    EntityArgumentType.getPlayers(context, "players");
                                            players.forEach(player -> Ultimates.unseal(player, kind));
                                            return players.size();
                                        }))))
                .then(CommandManager.literal("arena").executes(context -> {
                    UltimateArena.build(context.getSource().getPlayerOrThrow());
                    context.getSource().sendFeedback(() -> Text.translatable("command.bubblegun.ultimate.arena"),
                            false);
                    return 1;
                }))
                .then(CommandManager.literal("demo")
                        .then(CommandManager.argument("ultimate", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    for (UltimateKind kind : UltimateKind.values()) {
                                        builder.suggest(kind.id());
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(context -> {
                                    ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                                    Vec3d point = UltimateArena.demoTarget(player);
                                    return Ultimates.cast(player, kind(context), point, true) ? 1 : 0;
                                })))
                .then(CommandManager.literal("reload").executes(context -> {
                    UltimateConfig.load();
                    context.getSource().sendFeedback(
                            () -> Text.translatable("command.bubblegun.ultimate.reloaded"), true);
                    return 1;
                }));
    }

    private static UltimateKind kind(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        String id = StringArgumentType.getString(context, "ultimate");
        UltimateKind kind = UltimateKind.byId(id);
        if (kind == null) {
            throw new SimpleCommandExceptionType(
                    Text.translatable("command.bubblegun.ultimate.unknown", id)).create();
        }
        return kind;
    }

    /** The point a player looks at, as far as their ultimate reaches. */
    static Vec3d lookPoint(ServerPlayerEntity player) {
        UltimateKind kind = UltimateData.of(player).kind();
        double range = kind == null ? 48.0 : Ultimates.range(kind);
        return player.getEyePos().add(player.getRotationVec(1.0f).multiply(range));
    }
}
