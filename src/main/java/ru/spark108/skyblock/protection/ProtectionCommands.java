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

import java.util.List;
import java.util.UUID;

public final class ProtectionCommands {
    private ProtectionCommands() {}

    public static ArgumentBuilder<CommandSourceStack, ?> register() {
        var root = Commands.literal("protection").executes(ProtectionCommands::show)
                .then(Commands.literal("show").executes(ProtectionCommands::show))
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
        Team team = SkyblockSavedData.get(source.getLevel()).getTeamFromPlayer(player);
        if (team == null || manage && !IslandAccess.manage(player, team)) {
            source.sendFailure(Component.literal(team == null ? "У вас нет острова" : "Требуются права владельца острова"));
            return null;
        }
        return team;
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var source = ctx.getSource();
        Team team = own(source, false);
        if (team == null) return 0;
        var bounds = IslandAccess.bounds(team);
        int r = bounds.radius();
        String text = !bounds.limited() ? "Без ограничений" : "Размер " + r*2 + " × " + r*2
                + " • X " + (bounds.x()-r) + " … " + (bounds.x()+r-1)
                + " • Z " + (bounds.z()-r) + " … " + (bounds.z()+r-1);
        source.sendSuccess(() -> Component.literal(team.getName() + " • " + text), false);
        if (team.policy().graceUntil() > System.currentTimeMillis()) {
            source.sendSuccess(() -> Component.literal("Срок демонтажа до " + java.time.Instant.ofEpochMilli(team.policy().graceUntil())), false);
        }
        return 1;
    }

    private static int toggle(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var source = ctx.getSource();
        Team team = own(source, true);
        if (team == null) return 0;
        String key = StringArgumentType.getString(ctx, "key");
        if ((!ProtectionConfig.allowOwnerCustomization && !IslandAccess.bypass(source.getPlayerOrException()))
                || !team.policy().toggle(key)) {
            source.sendFailure(Component.literal("Изменение этой настройки недоступно"));
            return 0;
        }
        team.updateLastChanged();
        source.sendSuccess(() -> Component.literal(key + (team.policy().enabled(key) ? " включено" : " выключено")), false);
        return 1;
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
        UUID id = resolve(source, StringArgumentType.getString(ctx, "player"));
        if (Util.NIL_UUID.equals(id)) {
            source.sendFailure(Component.literal("Игрок не найден. Укажите UUID или известное серверу имя."));
            return 0;
        }
        if ("transfer".equals(action)) {
            if (!team.hasPlayer(id) || team.policy().isOwner(id)) {
                source.sendFailure(Component.literal("Передать владение можно другому участнику своего острова"));
                return 0;
            }
            team.policy().transfer(id);
            IslandAccess.refresh(source.getServer(), team);
        } else {
            if (team.hasPlayer(id) || !team.policy().changeAccess(action, id)) {
                source.sendFailure(Component.literal("Нельзя применить это изменение к выбранному игроку"));
                return 0;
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
        source.sendSuccess(() -> Component.literal("Права на острове обновлены"), false);
        return 1;
    }

    private static int eject(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var source = ctx.getSource();
        var team = own(source, true);
        if (team == null) return 0;
        for (var player : List.copyOf(source.getServer().getPlayerList().getPlayers())) {
            if (IslandAccess.team(player.serverLevel()) == team && !team.hasPlayer(player) && !IslandAccess.bypass(player)) {
                IslandBorders.eject(player);
            }
        }
        source.sendSuccess(() -> Component.literal("Посетители отправлены на спавн"), false);
        return 1;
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
