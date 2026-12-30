package ru.spark108.skyblock.limits;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.math.BigDecimal;

public final class TopCommand {
    private TopCommand() {}

    public static ArgumentBuilder<CommandSourceStack, ?> register() {
        return Commands.literal("top")
                .executes(ctx -> show(ctx.getSource(), 0))
                .then(Commands.argument("page", IntegerArgumentType.integer(1))
                        .executes(ctx -> show(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "page") - 1)));
    }

    private static int show(CommandSourceStack source, int page) {
        var viewer = source.getEntity() instanceof ServerPlayer player ? player : null;
        var result = IslandRanking.page(source.getServer(), viewer, page);
        if (result.status() == -2) {
            source.sendFailure(Component.literal("Данные об уровнях островов недоступны."));
            return 0;
        }
        if (result.status() == -1 || result.total() == 0) {
            String message = result.status() == -1 ? "Идёт пересчёт уровней островов." : "В рейтинге пока нет островов.";
            source.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.GRAY));
            return 1;
        }

        int current = result.page() + 1;
        int pages = Math.ceilDiv(result.total(), IslandRanking.PAGE_SIZE);
        var title = Component.literal("Топ островов").withStyle(ChatFormatting.GOLD);
        if (pages > 1) {
            if (current > 1) title.append(link("  ‹ ", current - 1));
            title.append("  " + current + "/" + pages);
            if (current < pages) title.append(link("  ›", current + 1));
        }
        source.sendSystemMessage(title);
        for (var entry : result.entries()) {
            var color = entry.equals(result.mine()) ? ChatFormatting.GREEN : ChatFormatting.WHITE;
            source.sendSystemMessage(Component.literal("#" + entry.rank() + "  ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(entry.name()).withStyle(color))
                    .append(Component.literal("  •  " + level(entry.score())).withStyle(ChatFormatting.AQUA)));
        }
        var mine = result.mine();
        if (mine != null) {
            source.sendSystemMessage(Component.literal("Ваш остров  •  #" + mine.rank() + " из " + result.total()
                    + "  •  уровень " + level(mine.score())).withStyle(ChatFormatting.GREEN));
        }
        return 1;
    }

    private static Component link(String text, int page) {
        return Component.literal(text).withStyle(style -> style.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/skyblock top " + page)));
    }

    static String level(long hundredths) {
        return BigDecimal.valueOf(hundredths, 2).stripTrailingZeros().toPlainString().replace('.', ',');
    }
}
