package com.mdk.cosmetic;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mdk.cosmetic.progression.ExpeditionAdmin;
import java.util.Arrays;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import com.mdk.cosmetic.platform.Events.RegisterCommandsEvent;

/** Explicit commands reuse the same grants and construction preflight as the equipment panel. */
final class CollectorAdminCommands {
    private CollectorAdminCommands() {}

    static void register(RegisterCommandsEvent event) {
        var root = Commands.literal("mdkadmin").requires(CollectorAdminCommands::permitted);
        root.then(Commands.literal("player").then(target().executes(context -> {
            var player = find(context);
            if (player == null) return missing(context);
            context.getSource().sendSuccess(() -> Component.literal(player.getGameProfile().name() + " · " + player.getUUID()), false);
            return 1;
        })));
        var grant = Commands.literal("give");
        var recipient = target();
        for (var group : CollectorAdminCatalog.Group.values()) {
            if (group == CollectorAdminCatalog.Group.BUILD || group == CollectorAdminCatalog.Group.WORLD
                    || group == CollectorAdminCatalog.Group.ENCOUNTER) continue;
            var id = Commands.argument("id", StringArgumentType.string())
                    .suggests((context, builder) -> SharedSuggestionProvider.suggest(CollectorAdminCatalog.entries(context.getSource().getServer())
                            .stream().filter(entry -> entry.group() == group).map(CollectorAdminCatalog.Entry::id).map(CollectorAdminCommands::quoted), builder))
                    .executes(context -> give(context, group, 1));
            id.then(Commands.argument("amount", IntegerArgumentType.integer(0, group == CollectorAdminCatalog.Group.WEAPON ? Integer.MAX_VALUE : CollectorAdminCatalog.ITEM_LIMIT))
                    .executes(context -> give(context, group, IntegerArgumentType.getInteger(context, "amount"))));
            recipient.then(Commands.literal(group.id()).then(id));
        }
        root.then(grant.then(recipient));
        var inspected = target();
        for (var group : CollectorAdminCatalog.Group.values()) {
            if (!CollectorAdminCatalog.supportsRead(group)) continue;
            inspected.then(Commands.literal(group.id()).then(Commands.argument("id", StringArgumentType.string())
                    .suggests((context, builder) -> SharedSuggestionProvider.suggest(CollectorAdminCatalog.entries(context.getSource().getServer())
                            .stream().filter(entry -> entry.group() == group).map(CollectorAdminCatalog.Entry::id).map(CollectorAdminCommands::quoted), builder))
                    .executes(context -> inspect(context, group))));
        }
        root.then(Commands.literal("inspect").then(inspected));
        root.then(Commands.literal("encounter").then(target().then(Commands.argument("operation", StringArgumentType.string())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                        ExpeditionAdmin.operations().stream().map(ExpeditionAdmin.Operation::id).map(CollectorAdminCommands::quoted), builder))
                .executes(context -> {
                    var recipientPlayer = find(context);
                    if (recipientPlayer == null) return missing(context);
                    String id = StringArgumentType.getString(context, "operation");
                    var operation = ExpeditionAdmin.operation(id);
                    if (operation == null) return invalid(context, id);
                    var outcome = ExpeditionAdmin.invoke(recipientPlayer, operation);
                    if (outcome.success()) {
                        context.getSource().sendSuccess(() -> CollectorAdminCatalog.text("inspect_title", recipientPlayer.getDisplayName(), id)
                                .copy().append("\n").append(outcome.message()), operation.action() != ExpeditionAdmin.Action.STATE);
                        return 1;
                    }
                    context.getSource().sendFailure(outcome.message());
                    return 0;
                }))));
        root.then(Commands.literal("locate").then(Commands.argument("id", StringArgumentType.string())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(CollectorAdminCatalog.entries(context.getSource().getServer())
                        .stream().filter(entry -> entry.group() == CollectorAdminCatalog.Group.WORLD).map(CollectorAdminCatalog.Entry::id)
                        .map(CollectorAdminCommands::quoted), builder))
                .executes(context -> CollectorAdmin.locate(context.getSource().getPlayerOrException(),
                        StringArgumentType.getString(context, "id")).success() ? 1 : 0)));
        root.then(Commands.literal("quick").then(target().then(Commands.argument("id", StringArgumentType.word())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(Arrays.stream(CollectorAdmin.Shortcut.values())
                        .map(CollectorAdmin.Shortcut::id), builder))
                .executes(context -> {
                    var target = find(context);
                    if (target == null) return missing(context);
                    String id = StringArgumentType.getString(context, "id");
                    var shortcut = CollectorAdmin.Shortcut.byId(id);
                    if (shortcut == null || !CollectorAdmin.applyShortcut(target, shortcut.action())) return invalid(context, id);
                    return success(context, id, target);
                }))));
        root.then(Commands.literal("build").then(Commands.argument("id", StringArgumentType.word())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(Arrays.stream(CollectorAdmin.Build.values())
                        .map(CollectorAdmin.Build::id), builder))
                .executes(context -> {
                    var player = context.getSource().getPlayerOrException();
                    String id = StringArgumentType.getString(context, "id");
                    var choice = CollectorAdmin.Build.byId(id);
                    return choice == null ? invalid(context, id) : CollectorAdmin.runBuild(player, choice) ? 1 : 0;
                })));
        root.then(Commands.literal("setting").then(Commands.argument("key", StringArgumentType.word())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(CollectorGameSettings.KEYS.stream()
                        .map(CollectorGameSettings.Key::path), builder))
                .executes(context -> {
                    var key = StringArgumentType.getString(context, "key");
                    var value = CollectorGameSettings.numeric(context.getSource().getServer(), key);
                    if (value == null) return invalid(context, key);
                    context.getSource().sendSuccess(() -> Component.literal(key + " = " + value), false);
                    return 1;
                })
                .then(Commands.argument("value", DoubleArgumentType.doubleArg()).executes(context -> {
                    String key = StringArgumentType.getString(context, "key");
                    double value = DoubleArgumentType.getDouble(context, "value");
                    return CollectorGameSettings.setNumeric(context.getSource().getServer(), key, value)
                            ? changed(context, key, value) : invalid(context, key);
                }))));
        root.then(Commands.literal("price").then(offerArgument(false)
                .then(Commands.argument("currency", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(List.of("shard", "coin", "purified"), builder))
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64)).executes(context -> {
                            String key = StringArgumentType.getString(context, "offer");
                            var amount = IntegerArgumentType.getInteger(context, "amount");
                            var currency = StringArgumentType.getString(context, "currency");
                            return CollectorGameSettings.setPrice(context.getSource().getServer(), key, currency, amount)
                                    ? changed(context, key, amount + " " + currency) : invalid(context, key);
                        })))));
        root.then(Commands.literal("odds").then(offerArgument(true)
                .then(Commands.argument("percent", DoubleArgumentType.doubleArg(0, 100)).executes(context -> {
                    String key = StringArgumentType.getString(context, "offer");
                    double percent = DoubleArgumentType.getDouble(context, "percent");
                    return CollectorGameSettings.setOdds(context.getSource().getServer(), key, percent)
                            ? changed(context, key, percent + "%") : invalid(context, key);
                }))));
        event.getDispatcher().register(root);
    }

    private static boolean permitted(CommandSourceStack source) {
        if (source.getEntity() instanceof ServerPlayer player) return CollectorAdmin.available(player);
        return source.getEntity() == null && source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_OWNER);
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> target() {
        return Commands.argument("target", StringArgumentType.string()).suggests((context, builder) ->
                SharedSuggestionProvider.suggest(context.getSource().getServer().getPlayerList().getPlayers().stream()
                        .map(player -> player.getGameProfile().name()), builder));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> offerArgument(boolean odds) {
        return Commands.argument("offer", StringArgumentType.string()).suggests((context, builder) ->
                SharedSuggestionProvider.suggest(java.util.stream.IntStream.range(0, CollectorOffers.COUNT)
                        .filter(i -> odds ? CollectorRoulette.eligible(i) : CollectorOffers.baseCost(i) > 0)
                        .mapToObj(CollectorOffers::id).map(CollectorAdminCommands::quoted), builder));
    }

    private static ServerPlayer find(CommandContext<CommandSourceStack> context) {
        var source = context.getSource();
        return CollectorAdmin.player(source.getServer(), source.getPlayer(), StringArgumentType.getString(context, "target"));
    }

    private static int give(CommandContext<CommandSourceStack> context, CollectorAdminCatalog.Group group, int amount) {
        var target = find(context);
        if (target == null) return missing(context);
        String id = StringArgumentType.getString(context, "id");
        var restriction = CollectorAdminCatalog.recipeRestriction(target, group, id, amount);
        if (restriction != null) {
            context.getSource().sendFailure(restriction);
            return 0;
        }
        if (!CollectorAdminCatalog.apply(target, group, id, amount)) return invalid(context, id);
        target.containerMenu.broadcastChanges();
        return success(context, id, target);
    }

    private static int inspect(CommandContext<CommandSourceStack> context, CollectorAdminCatalog.Group group) {
        var target = find(context);
        if (target == null) return missing(context);
        String id = StringArgumentType.getString(context, "id");
        var reading = CollectorAdminCatalog.read(target, group, id);
        if (reading == null) return invalid(context, id);
        context.getSource().sendSuccess(() -> CollectorAdminCatalog.text("inspect_title", target.getDisplayName(), id)
                .copy().append("\n").append(reading), false);
        return 1;
    }

    private static int success(CommandContext<CommandSourceStack> context, String id, ServerPlayer player) {
        context.getSource().sendSuccess(() -> feedback("applied_grant", id + " · " + player.getGameProfile().name()), true);
        return 1;
    }

    private static int missing(CommandContext<CommandSourceStack> context) {
        context.getSource().sendFailure(feedback("player_missing", StringArgumentType.getString(context, "target")));
        return 0;
    }

    private static int invalid(CommandContext<CommandSourceStack> context, String id) {
        context.getSource().sendFailure(feedback("invalid_grant", id));
        return 0;
    }

    private static int changed(CommandContext<CommandSourceStack> context, String key, Object value) {
        context.getSource().sendSuccess(() -> Component.literal(key + " = " + value), true);
        return 1;
    }

    private static Component feedback(String key, Object value) {
        return Component.translatable("screen.mdkcosmetic.admin.feedback." + key, value);
    }

    private static String quoted(String value) { return StringArgumentType.escapeIfRequired(value); }
}
