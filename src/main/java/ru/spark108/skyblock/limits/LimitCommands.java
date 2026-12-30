package ru.spark108.skyblock.limits;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.protection.IslandAccess;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

public final class LimitCommands {
    private static final String MANAGE = "ru.spark108.skyblock.admin.limits";
    private static final int PAGE_SIZE = 8;
    private enum View { OWN, TEAM, RULES }

    private LimitCommands() {}

    public static ArgumentBuilder<CommandSourceStack, ?> register() {
        var set = blockArgument(true);
        var remove = blockArgument(false).executes(ctx -> change(ctx, -1, -1));
        for (String scope : List.of("chunk", "island")) {
            boolean chunk = scope.equals("chunk");
            set.then(Commands.literal(scope).then(Commands.argument("value", IntegerArgumentType.integer(-1))
                    .executes(ctx -> chunk ? change(ctx, number(ctx, "value"), null) : change(ctx, null, number(ctx, "value")))));
            remove.then(Commands.literal(scope).executes(ctx -> chunk ? change(ctx, -1, null) : change(ctx, null, -1)));
        }
        set.then(Commands.literal("both").then(Commands.argument("chunk", IntegerArgumentType.integer(-1))
                .executes(ctx -> change(ctx, number(ctx, "chunk"), number(ctx, "chunk")))
                .then(Commands.argument("island", IntegerArgumentType.integer(-1))
                        .executes(ctx -> change(ctx, number(ctx, "chunk"), number(ctx, "island"))))));
        remove.then(Commands.literal("both").executes(ctx -> change(ctx, -1, -1)));

        return Commands.literal("limits")
                .executes(ctx -> show(ctx, View.OWN, 1, false))
                .then(Commands.literal("page").then(pageArgument(View.OWN)))
                .then(blockArgument(false).executes(ctx -> show(ctx, View.OWN, 1, true)))
                .then(Commands.literal("set").requires(LimitCommands::mayManage).then(set))
                .then(Commands.literal("remove").requires(LimitCommands::mayManage).then(remove))
                .then(Commands.literal("list").requires(LimitCommands::mayManage)
                        .executes(ctx -> show(ctx, View.RULES, 1, false)).then(pageArgument(View.RULES)))
                .then(Commands.literal("team").requires(LimitCommands::mayManage)
                        .then(Commands.argument("team", StringArgumentType.string())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        SkyblockSavedData.get(ctx.getSource().getLevel()).getTeams().stream()
                                                .filter(team -> !team.isSpawn())
                                                .map(team -> StringArgumentType.escapeIfRequired(team.getName())), builder))
                                .executes(ctx -> show(ctx, View.TEAM, 1, false))
                                .then(pageArgument(View.TEAM))
                                .then(Commands.literal("block").then(blockArgument(false)
                                        .executes(ctx -> show(ctx, View.TEAM, 1, true))))))
                .then(Commands.literal("recount").requires(LimitCommands::mayManage).executes(ctx -> {
                    IslandCounts.recount(ctx.getSource().getServer());
                    ctx.getSource().sendSuccess(() -> Component.literal("Запущен пересчёт блоков на островах."), true);
                    return 1;
                }));
    }

    private static boolean mayManage(CommandSourceStack source) {
        return source.hasPermission(3) || (source.getEntity() instanceof ServerPlayer player && IslandAccess.has(player, MANAGE));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> blockArgument(boolean all) {
        return Commands.argument("block", ResourceLocationArgument.id())
                .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(all
                        ? BuiltInRegistries.BLOCK.keySet().stream()
                        : LimitRules.all(ctx.getSource().getServer()).keySet().stream().map(BuiltInRegistries.BLOCK::getKey), builder));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> pageArgument(View view) {
        return Commands.argument("page", IntegerArgumentType.integer(1))
                .executes(ctx -> show(ctx, view, number(ctx, "page"), false));
    }

    private static int number(CommandContext<CommandSourceStack> context, String argument) {
        return IntegerArgumentType.getInteger(context, argument);
    }

    private static int change(CommandContext<CommandSourceStack> ctx, @Nullable Integer chunk, @Nullable Integer island) {
        CommandSourceStack source = ctx.getSource();
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "block");
        Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
        if (!LimitRules.supported(block)) return fail(source, "Недопустимый блок " + id);
        BlockLimit current = LimitRules.all(source.getServer()).getOrDefault(block, BlockLimit.NONE);
        BlockLimit next = new BlockLimit(chunk == null ? current.chunk() : chunk, island == null ? current.island() : island);
        boolean changed = LimitRules.set(source.getServer(), block, next);
        source.sendSuccess(() -> Component.literal(id + "  •  чанк " + maximum(next.chunk())
                + "  •  остров " + maximum(next.island()) + (changed ? "" : "  (без изменений)")), changed);
        return 1;
    }

    private static int show(CommandContext<CommandSourceStack> ctx, View view, int page, boolean oneBlock) {
        CommandSourceStack source = ctx.getSource();
        Team team = null;
        if (view == View.TEAM) {
            team = SkyblockSavedData.get(source.getLevel()).getTeam(StringArgumentType.getString(ctx, "team"));
            if (team == null || team.isSpawn()) return fail(source, "Остров не найден.");
        } else if (view == View.OWN && source.getEntity() instanceof ServerPlayer player) {
            team = SkyblockSavedData.get(source.getLevel()).getTeamFromPlayer(player);
            if (team != null && team.isSpawn()) team = null;
        }

        Map<Block, BlockLimit> rules = LimitRules.all(source.getServer());
        List<Block> blocks;
        if (oneBlock) {
            ResourceLocation id = ResourceLocationArgument.getId(ctx, "block");
            Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
            if (block == null) return fail(source, "Неизвестный блок " + id);
            if (!rules.containsKey(block)) {
                source.sendSuccess(() -> Component.literal("Для " + id + " ограничений нет."), false);
                return 1;
            }
            blocks = List.of(block);
        } else {
            blocks = List.copyOf(rules.keySet());
        }
        if (blocks.isEmpty()) {
            source.sendSuccess(() -> Component.literal("Лимиты блоков не установлены."), false);
            return 1;
        }
        int pages = (blocks.size() - 1) / PAGE_SIZE + 1;
        if (page > pages) return fail(source, "Последняя страница — " + pages + ".");
        int start = (page - 1) * PAGE_SIZE;
        ServerPlayer viewer = source.getPlayer();
        boolean currentChunk = viewer != null && team != null && team == IslandAccess.team(viewer.serverLevel());
        String title = team == null ? "Лимиты блоков" : "Лимиты острова «" + team.getName() + "»";
        if (currentChunk) title += "  •  чанк " + viewer.chunkPosition();
        MutableComponent header = Component.literal(title).withStyle(ChatFormatting.GOLD);
        if (pages > 1) {
            String prefix = switch (view) {
                case OWN -> "/skyblock limits page ";
                case TEAM -> "/skyblock limits team " + StringArgumentType.escapeIfRequired(team.getName()) + " ";
                case RULES -> "/skyblock limits list ";
            };
            if (page > 1) header.append(link("  ‹ ", prefix + (page - 1)));
            header.append(" " + page + "/" + pages);
            if (page < pages) header.append(link(" ›", prefix + (page + 1)));
        }
        source.sendSuccess(() -> header, false);
        for (Block block : blocks.subList(start, Math.min(start + PAGE_SIZE, blocks.size()))) {
            BlockLimit limit = rules.get(block);
            Integer chunkUsed = currentChunk ? IslandCounts.used(viewer.serverLevel(), viewer.chunkPosition(), block) : null;
            Integer islandUsed = team == null ? null : IslandCounts.used(source.getServer(), team, block);
            MutableComponent line = Component.literal(BuiltInRegistries.BLOCK.getKey(block).toString())
                    .append("  •  чанк ").append(usage(chunkUsed, limit.chunk()))
                    .append("  •  остров ").append(usage(islandUsed, limit.island()));
            source.sendSuccess(() -> line, false);
        }
        if (!currentChunk && team != null) {
            source.sendSuccess(() -> Component.literal("Расход по чанку виден на территории этого острова.")
                    .withStyle(ChatFormatting.GRAY), false);
        }
        return 1;
    }

    private static MutableComponent link(String message, String command) {
        return Component.literal(message).withStyle(style -> style.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
    }

    private static String maximum(int limit) {
        return limit < 0 ? "∞" : Integer.toString(limit);
    }

    private static Component usage(@Nullable Integer count, int limit) {
        if (count == null) return Component.literal(maximum(limit));
        if (count == -2) return Component.literal("нет данных / " + maximum(limit)).withStyle(ChatFormatting.GRAY);
        if (count < 0) return Component.literal("пересчёт / " + maximum(limit)).withStyle(ChatFormatting.YELLOW);
        return Component.literal(count + " / " + maximum(limit)).withStyle(
                limit >= 0 && count >= limit ? ChatFormatting.RED : ChatFormatting.GREEN);
    }

    private static int fail(CommandSourceStack source, String reason) {
        source.sendFailure(Component.literal(reason));
        return 0;
    }
}
