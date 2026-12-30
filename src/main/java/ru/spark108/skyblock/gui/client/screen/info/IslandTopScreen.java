package ru.spark108.skyblock.gui.client.screen.info;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.network.handler.SyncIslandTop;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.limits.IslandRanking;
import ru.spark108.skyblock.limits.IslandRanking.Entry;
import ru.spark108.skyblock.limits.IslandRanking.Page;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

public final class IslandTopScreen extends IslandPagedScreen {
    @Nullable private Page data;

    IslandTopScreen(BaseScreen parent) {
        super(label("title"), parent, IslandRanking.PAGE_SIZE);
    }

    private static Component label(String key, Object... args) {
        return ComponentBuilder.text("top." + key, args);
    }

    @Override
    protected void requestPage(int page) {
        SkyBlock.getNetwork().requestIslandTop(page);
    }

    public void receive(SyncIslandTop.Message message) {
        Page result = message.data();
        if (this.acceptPage(result.page(), result.total())) this.data = result;
    }

    @Override
    public void tick() {
        var player = this.minecraft.player;
        if (player == null || !PermissionBridge.has(player, PermissionBridge.Node.OPEN)) {
            this.minecraft.setScreen(null);
            return;
        }
        super.tick();
    }

    private String level(Entry entry) {
        return IslandLevelText.format(entry.score(), this.minecraft.getLanguageManager().getSelected());
    }

    private static int rankColor(int place) {
        return switch (place) {
            case 1 -> Ui.theme().accent();
            case 2 -> 0xFFD8E5F4;
            case 3 -> 0xFFFFAD77;
            default -> Ui.theme().muted();
        };
    }

    static int stride(int height) {
        return (height - FIRST_ROW - 34) / IslandRanking.PAGE_SIZE;
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        var colors = Ui.theme();
        int left = this.x(10);
        int width = this.xSize - 20;
        if (this.loading || this.data == null || this.data.status() != 0 || this.total == 0) {
            Component message = this.loading || this.data == null ? label("loading") : switch (this.data.status()) {
                case -2 -> ComponentBuilder.text("score.unavailable");
                case -1 -> ComponentBuilder.text("limits.counting");
                default -> label("empty");
            };
            int middle = this.y(this.ySize / 2);
            Ui.icon(g, "achievements", this.x(this.xSize / 2 - 18), middle - 34, 36);
            Ui.center(g, message.getString(), left, middle + 12, width, colors.muted());
            return;
        }

        int rank = Math.min(60, width / 6);
        int score = width / 3;
        int name = width - score - rank;
        Entry mine = this.data.mine();
        if (mine != null) {
            Ui.text(g, label("mine", mine.rank(), mine.name()).getString(), left + 5, this.y(35), width - score - 6, colors.accent());
            Ui.right(g, this.level(mine), left + width - score, this.y(35), score - 6, colors.accent());
        } else {
            Ui.text(g, label("no_team").getString(), left + 5, this.y(35), width - 10, colors.muted());
        }
        Ui.center(g, label("rank").getString(), left, this.y(50), rank, colors.muted());
        Ui.text(g, label("islands", this.total).getString(), left + rank, this.y(50), name - 4, colors.muted());
        Ui.right(g, label("level").getString(), left + width - score, this.y(50), score - 6, colors.muted());
        int step = stride(this.ySize);
        for (int i = 0; i < this.data.entries().size(); i++) {
            var row = this.data.entries().get(i);
            int top = this.y(FIRST_ROW + i * step);
            int textY = top + (step - 10) / 2;
            boolean selected = row.equals(mine);
            boolean hover = mouseX >= left && mouseX < left + width && mouseY >= top && mouseY < top + step - 2;
            Ui.row(g, left, top, width, step - 2, hover);
            if (selected) g.fill(left, top + 2, left + 2, top + step - 4, colors.accent());
            Ui.center(g, "#" + row.rank(), left + 2, textY, rank - 4, rankColor(row.rank()));
            Ui.text(g, row.name(), left + rank, textY, name - 5, selected ? colors.accent() : colors.text());
            Ui.right(g, this.level(row), left + width - score, textY, score - 6, rankColor(row.rank()));
        }
    }

    @Override
    public void renderForeground(@Nonnull GuiGraphics g, int x, int y, float partialTick) {
        if (this.loading || this.data == null || x < this.x(10) || x >= this.x(this.xSize - 10)) return;
        int offset = y - this.y(FIRST_ROW);
        int step = stride(this.ySize);
        if (offset < 0 || offset % step >= step - 2 || offset / step >= this.data.entries().size()) return;
        var row = this.data.entries().get(offset / step);
        g.renderComponentTooltip(this.font, List.of(
                Component.literal("#" + row.rank() + "  " + row.name()).withStyle(ChatFormatting.GOLD),
                ComponentBuilder.text("directory.island_level").append(" · ").append(this.level(row))
        ), x, y);
    }
}
