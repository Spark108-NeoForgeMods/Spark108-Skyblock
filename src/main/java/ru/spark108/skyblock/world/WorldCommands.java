package ru.spark108.skyblock.world;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.protection.IslandAccess;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

public final class WorldCommands {
    private WorldCommands() {}

    public static ArgumentBuilder<CommandSourceStack, ?> register() {
        var time = Commands.literal("time").then(Commands.argument("ticks", IntegerArgumentType.integer(0, 23999))
                .executes(ctx -> change(ctx, "time", Integer.toString(IntegerArgumentType.getInteger(ctx, "ticks")))));
        for (String preset : List.of("day", "noon", "night", "midnight", "reset")) {
            time.then(Commands.literal(preset).executes(ctx -> change(ctx, "time", preset)));
        }

        var weather = Commands.literal("weather");
        for (String option : IslandWorldSettings.WEATHER) {
            weather.then(Commands.literal(option).executes(ctx -> change(ctx, "weather", option)));
        }

        var biome = Commands.literal("biome")
                .then(Commands.literal("reset").executes(ctx -> change(ctx, "biome", "reset")))
                .then(Commands.argument("id", ResourceLocationArgument.id())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
                                ctx.getSource().registryAccess().registryOrThrow(Registries.BIOME).keySet(), builder))
                        .executes(ctx -> change(ctx, "biome", ResourceLocationArgument.getId(ctx, "id").toString())));

        return Commands.literal("world").executes(WorldCommands::show)
                .then(Commands.literal("show").executes(WorldCommands::show))
                .then(time).then(weather).then(biome)
                .then(Commands.literal("reset").executes(ctx -> change(ctx, "reset", "")));
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var source = ctx.getSource();
        var level = source.getPlayerOrException().serverLevel();
        Team team = IslandAccess.team(level);
        if (team == null) {
            source.sendFailure(Component.literal("Перейдите в отдельный мир острова"));
            return 0;
        }
        var settings = team.worldSettings(level.dimension().location());
        String time = settings.time() < 0 ? "серверное" : settings.time() + " тиков";
        String weather = switch (settings.weather()) {
            case "clear" -> "ясно";
            case "rain" -> "дождь";
            case "thunder" -> "гроза";
            default -> "серверная";
        };
        String biome = settings.biome() == null ? "исходный" : settings.biome().toString();
        source.sendSuccess(() -> Component.literal(team.getName() + " • время " + time
                + " • погода " + weather + " • биом " + biome), false);
        return 1;
    }

    private static int change(CommandContext<CommandSourceStack> ctx, String action, String value) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Team team = IslandAccess.team(player.serverLevel());
        if (team == null) {
            ctx.getSource().sendFailure(Component.literal("Перейдите в отдельный мир своего острова"));
            return 0;
        }
        if (!IslandAccess.manage(player, team) && !PermissionBridge.canManage(player, team, PermissionBridge.Node.WORLD)) {
            ctx.getSource().sendFailure(Component.literal("Недостаточно прав для изменения мира острова"));
            return 0;
        }
        Component error = change(player, team, action, value);
        if (error == null) return show(ctx);
        ctx.getSource().sendFailure(error);
        return 0;
    }

    @Nullable
    public static Component applyFromGui(ServerPlayer player, UUID teamId, ResourceLocation dimension,
                                         String action, String value) {
        Team team = IslandAccess.team(player.serverLevel());
        if (team == null || !team.getId().equals(teamId) || !player.level().dimension().location().equals(dimension)) {
            return Component.literal("Вы уже покинули этот мир острова");
        }
        if (!PermissionBridge.canManage(player, team, PermissionBridge.Node.WORLD)) {
            return Component.literal("Недостаточно прав для изменения мира острова");
        }
        return change(player, team, action, value);
    }

    @Nullable
    private static Component change(ServerPlayer player, Team team, String action, String value) {
        var level = player.serverLevel();
        if (team.hasPlayer(player) && SkyblockSavedData.get(level).getTeamFromPlayer(player) != team) {
            return Component.literal("Проверьте привязку игрока к острову");
        }
        var dimension = level.dimension().location();
        var type = level.dimensionType();
        var current = team.worldSettings(dimension);
        IslandWorldSettings next;
        switch (action) {
            case "time" -> {
                if (type.hasFixedTime() && !value.equals("reset")) {
                    return Component.literal("В этом измерении нет смены дня и ночи");
                }
                int ticks = parseTime(value);
                if (ticks < -1 || ticks >= 24000) return Component.literal("Укажите время от 0 до 23999 тиков");
                next = new IslandWorldSettings(ticks, current.weather(), current.biome());
            }
            case "weather" -> {
                if ((!type.hasSkyLight() || type.hasCeiling()) && !value.equals("reset")) {
                    return Component.literal("В этом измерении нет погоды");
                }
                if (!IslandWorldSettings.WEATHER.contains(value)) return Component.literal("Неизвестный тип погоды");
                next = new IslandWorldSettings(current.time(), value, current.biome());
            }
            case "biome" -> {
                ResourceLocation id = null;
                if (!value.equals("reset")) {
                    id = ResourceLocation.tryParse(value);
                    if (id == null || !level.registryAccess().registryOrThrow(Registries.BIOME).containsKey(id)) {
                        return Component.literal("Биом не найден в реестре сервера");
                    }
                }
                next = new IslandWorldSettings(current.time(), current.weather(), id);
            }
            case "reset" -> next = IslandWorldSettings.DEFAULT;
            default -> { return Component.literal("Неизвестная настройка мира"); }
        }
        if (!current.equals(next)) {
            IslandWorldEvents.apply(level, next);
            team.setWorldSettings(dimension, next);
        }
        return null;
    }

    static int parseTime(String value) {
        return switch (value) {
            case "day" -> 1000;
            case "noon" -> 6000;
            case "night" -> 13000;
            case "midnight" -> 18000;
            case "reset" -> -1;
            default -> {
                try {
                    int ticks = Integer.parseInt(value);
                    yield ticks >= 0 && ticks < 24000 ? ticks : -2;
                } catch (NumberFormatException invalid) {
                    yield -2;
                }
            }
        };
    }
}
