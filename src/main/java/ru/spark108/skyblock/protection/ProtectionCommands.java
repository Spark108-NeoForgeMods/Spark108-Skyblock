package ru.spark108.skyblock.protection;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import ru.spark108.skyblock.client.GameProfileCache;
import ru.spark108.skyblock.config.common.ProtectionConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

public final class ProtectionCommands {
    private ProtectionCommands() {}

    public static ArgumentBuilder<CommandSourceStack, ?> register() {
        var root = Commands.literal("protection").executes(ProtectionCommands::show)
                .then(Commands.literal("show").executes(ProtectionCommands::show)
                        .then(Commands.literal("here").executes(ctx -> show(ctx, true))))
                .then(Commands.literal("toggle").then(Commands.argument("key", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(IslandPolicy.FLAGS, builder))
                        .executes(ProtectionCommands::toggle)))
                .then(Commands.literal("eject").executes(ProtectionCommands::eject))
                .then(Commands.literal("resize").requires(source -> source.hasPermission(3)
                        || source.getEntity() instanceof ServerPlayer player && IslandAccess.has(player, "ru.spark108.skyblock.admin.resize"))
                        .then(Commands.argument("team", StringArgumentType.string())
                                .then(Commands.argument("radius", IntegerArgumentType.integer(-1, IslandBounds.MAX_RADIUS))
                                        .executes(ProtectionCommands::resize))));
        for (String action : List.of("trust", "untrust", "ban", "unban", "transfer")) {
            root.then(Commands.literal(action).then(Commands.argument("player", StringArgumentType.word())
                    .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(ctx.getSource().getOnlinePlayerNames(), builder))
                    .executes(ctx -> change(ctx, action))));
        }
        return root;
    }

    private static Team own(CommandSourceStack source, boolean manage) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        SkyblockSavedData data = SkyblockSavedData.get(source.getLevel());
        Team team = data.getTeamFromPlayer(player);
        if (team == null && data.hasPlayerTeam(player)) {
            source.sendFailure(conflict());
            return null;
        }
        if (team == null || manage && !IslandAccess.manage(player, team)) {
            source.sendFailure(Component.literal(team == null ? "У вас нет острова" : "Требуются права владельца острова"));
            return null;
        }
        return team;
    }

    private static Component conflict() {
        return Component.literal("Вы числитесь на нескольких островах. Обратитесь к администратору для проверки привязки.");
    }

    /** Called on the server thread after the GUI has checked its own permission nodes. */
    @Nullable
    public static Component applyFromGui(ServerPlayer player, UUID teamId, String action, String argument, boolean enabled) {
        SkyblockSavedData data = SkyblockSavedData.get(player.serverLevel());
        Team team = data.getTeam(teamId);
        if (team == null || !PermissionBridge.canManage(player, team, PermissionBridge.protectionAction(action))) {
            return Component.literal("Недостаточно прав на выбранном острове");
        }
        if (team.hasPlayer(player) && data.getTeamFromPlayer(player) != team) return conflict();
        return switch (action) {
            case "toggle" -> setFlag(player, team, argument, enabled);
            case "trust", "untrust", "ban", "unban", "transfer" ->
                    change(player.createCommandSourceStack(), team, action, argument);
            case "eject" -> {
                eject(player.createCommandSourceStack(), team);
                yield null;
            }
            default -> Component.literal("Неизвестное действие с островом");
        };
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return show(ctx, false);
    }

    private static int show(CommandContext<CommandSourceStack> ctx, boolean current) throws CommandSyntaxException {
        var source = ctx.getSource();
        Team team = current ? IslandAccess.team(source.getPlayerOrException().serverLevel()) : own(source, false);
        if (team == null || current && !PermissionBridge.canView(source.getPlayerOrException(), team)) return 0;
        return showBounds(source, team);
    }

    public static int showBounds(CommandSourceStack source, Team team) {
        var bounds = IslandAccess.bounds(team);
        int r = bounds.radius();
        String text = !bounds.limited() ? "Без ограничений" : "Размер " + r*2 + " × " + r*2
                + " • X " + (bounds.x()-r) + " … " + (bounds.x()+r-1)
                + " • Z " + (bounds.z()-r) + " … " + (bounds.z()+r-1);
        source.sendSystemMessage(Component.literal(team.getName() + " • " + text));
        if (team.policy().graceUntil() > System.currentTimeMillis()) {
            source.sendSystemMessage(Component.literal("Срок демонтажа до " + java.time.Instant.ofEpochMilli(team.policy().graceUntil())));
        }
        return 1;
    }

    private static int toggle(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var source = ctx.getSource();
        Team team = own(source, true);
        if (team == null) return 0;
        String key = StringArgumentType.getString(ctx, "key");
        Component failure = setFlag(source.getPlayerOrException(), team, key, !team.policy().enabled(key));
        if (failure != null) {
            source.sendFailure(failure);
            return 0;
        }
        source.sendSuccess(() -> Component.literal(key + (team.policy().enabled(key) ? " включено" : " выключено")), false);
        return 1;
    }

    @Nullable
    private static Component setFlag(ServerPlayer player, Team team, String key, boolean enabled) {
        if (!IslandPolicy.FLAGS.contains(key) || !ProtectionConfig.allowOwnerCustomization && !IslandAccess.bypass(player)) {
            return Component.literal("Изменение этой настройки недоступно");
        }
        if (team.policy().enabled(key) != enabled) {
            team.policy().toggle(key);
            team.updateLastChanged();
        }
        return null;
    }

    private static UUID resolve(CommandSourceStack source, String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            var player = source.getServer().getPlayerList().getPlayerByName(value);
            return player != null ? player.getUUID() : GameProfileCache.getId(value);
        }
    }

    private static int change(CommandContext<CommandSourceStack> ctx, String action) throws CommandSyntaxException {
        var source = ctx.getSource();
        Team team = own(source, true);
        if (team == null) return 0;
        Component failure = change(source, team, action, StringArgumentType.getString(ctx, "player"));
        if (failure != null) {
            source.sendFailure(failure);
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Права на острове обновлены"), false);
        return 1;
    }

    @Nullable
    private static Component change(CommandSourceStack source, Team team, String action, String argument) {
        UUID id = resolve(source, argument);
        if (Util.NIL_UUID.equals(id)) {
            return Component.literal("Игрок не найден. Укажите UUID или известное серверу имя.");
        }
        if ("transfer".equals(action)) {
            if (!team.hasPlayer(id) || team.policy().isOwner(id)
                    || SkyblockSavedData.get(source.getLevel()).getTeamFromPlayer(id) != team) {
                return Component.literal("Передать владение можно другому участнику своего острова");
            }
            team.policy().transfer(id);
            IslandAccess.refresh(source.getServer(), team);
        } else {
            if (team.hasPlayer(id) || !team.policy().changeAccess(action, id)) {
                return Component.literal("Нельзя применить это изменение к выбранному игроку");
            }
            if ("ban".equals(action)) {
                team.removeJoinRequest(id);
                SkyblockSavedData.get(source.getLevel()).getInvites(id).remove(team.getId());
                var target = source.getServer().getPlayerList().getPlayer(id);
                if (target != null && IslandAccess.team(target.serverLevel()) == team && !IslandAccess.bypass(target)) {
                    IslandBorders.eject(target);
                }
            }
        }
        team.updateLastChanged();
        return null;
    }

    private static int eject(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var source = ctx.getSource();
        var team = own(source, true);
        if (team == null) return 0;
        eject(source, team);
        source.sendSuccess(() -> Component.literal("Посетители отправлены на спавн"), false);
        return 1;
    }

    private static void eject(CommandSourceStack source, Team team) {
        for (var player : List.copyOf(source.getServer().getPlayerList().getPlayers())) {
            if (IslandAccess.team(player.serverLevel()) == team && !team.hasPlayer(player) && !IslandAccess.bypass(player)
                    && player != source.getEntity()) {
                IslandBorders.eject(player);
            }
        }
    }

    private static int resize(CommandContext<CommandSourceStack> ctx) {
        var source = ctx.getSource();
        Team team = SkyblockSavedData.get(source.getLevel()).getTeam(StringArgumentType.getString(ctx, "team"));
        if (team == null || team.isSpawn()) {
            source.sendFailure(Component.literal("Укажите существующий остров игрока"));
            return 0;
        }
        team.policy().overrideRadius(IntegerArgumentType.getInteger(ctx, "radius"));
        team.updateLastChanged();
        source.sendSuccess(() -> Component.literal("Остров " + team.getName() + " • радиус " + team.policy().radius()), true);
        return 1;
    }
}
