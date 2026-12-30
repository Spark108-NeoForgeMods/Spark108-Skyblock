package ru.spark108.skyblock.gui.client.screen.info;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.network.handler.SyncIslandScore.Entry;
import ru.spark108.skyblock.gui.network.handler.SyncIslandScore.Message;
import ru.spark108.skyblock.gui.util.ComponentBuilder;

import javax.annotation.Nonnull;
import java.util.List;

public final class IslandScoreScreen extends IslandBlockListScreen<Entry> {
    static final int SUMMARY_HEIGHT = 20;
    private long score;
    private long other;

    IslandScoreScreen(Team team, BaseScreen parent) {
        super(ComponentBuilder.text("directory.island_level"), team, parent, Entry::block, SUMMARY_HEIGHT);
    }

    private static Component label(String key, Object... args) {
        return ComponentBuilder.text("score." + key, args);
    }

    private String points(long value) {
        return IslandLevelText.format(value, this.minecraft.getLanguageManager().getSelected());
    }

    @Override
    protected void requestPage(int page) {
        SkyBlock.getNetwork().requestIslandScore(this.teamId, page);
    }

    public void receive(Message message) {
        if (this.accept(message.team(), message.page(), message.total(), message.allowed(), message.entries())) {
            this.score = message.score();
            this.other = message.other();
        }
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        if (this.loading || !this.allowed || this.score < 0) {
            var message = this.loading ? label("loading") : !this.allowed ? ComponentBuilder.text("missing_permissions")
                    : this.score == -1 ? ComponentBuilder.text("limits.counting") : label("unavailable");
            this.empty(g, message, !this.loading && (!this.allowed || this.score == -2));
            return;
        }

        var colors = Ui.theme();
        int left = this.x(10);
        int width = this.xSize - 20;
        int right = left + width;
        int amount = right - width * 58 / 100;
        int price = right - width * 42 / 100;
        int sum = right - width * 22 / 100;
        Ui.right(g, label("total", this.points(this.score)).getString(), left + width / 2, this.y(35),
                width - width / 2 - 4, colors.accent());

        int footer = this.y(this.ySize - 34 - SUMMARY_HEIGHT);
        boolean over = mouseX >= left && mouseX < right && mouseY >= footer && mouseY < footer + SUMMARY_HEIGHT;
        Ui.row(g, left, footer, width, SUMMARY_HEIGHT - 1, over);
        Ui.text(g, label("other").getString(), left + 6, footer + 5, width / 2 - 6, colors.muted());
        Ui.right(g, this.points(this.other), left + width / 2, footer + 5, width - width / 2 - 6, colors.text());

        if (this.total == 0) {
            this.empty(g, this.other > 0 ? label("only_other") : label("empty"), false);
            return;
        }

        Ui.text(g, ComponentBuilder.text("limits.block", this.total).getString(), left + 5, this.y(50), amount - left - 8, colors.muted());
        Ui.center(g, label("count").getString(), amount, this.y(50), price - amount, colors.muted());
        Ui.center(g, label("unit").getString(), price, this.y(50), sum - price, colors.muted());
        Ui.right(g, label("points").getString(), sum, this.y(50), right - sum - 6, colors.muted());
        int step = this.stride();
        for (int n = 0; n < this.rows.size(); n++) {
            var row = this.rows.get(n);
            var entry = row.entry();
            int top = this.y(FIRST_ROW + n * step);
            int middle = top + (step - 2) / 2;
            boolean hovered = mouseX >= left && mouseX < right && mouseY >= top && mouseY < top + step - 2;
            Ui.row(g, left, top, width, step - 2, hovered);
            row.draw(g, left, middle, amount - left);
            Ui.center(g, Integer.toString(entry.count()), amount, middle - 4, price - amount, colors.text());
            Ui.center(g, this.points(entry.unit()), price, middle - 4, sum - price, colors.muted());
            Ui.right(g, this.points(entry.points()), sum, middle - 4, right - sum - 6, colors.accent());
        }
    }

    @Override
    public void renderForeground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (this.loading || !this.allowed || this.score < 0) return;
        int footer = this.y(this.ySize - 34 - SUMMARY_HEIGHT);
        if (mouseX >= this.x(10) && mouseX < this.x(this.xSize - 10) && mouseY >= footer && mouseY < footer + SUMMARY_HEIGHT) {
            g.renderTooltip(this.font, label("other_hint"), mouseX, mouseY);
            return;
        }
        var row = this.hoveredRow(mouseX, mouseY);
        if (row == null) return;
        Entry entry = row.entry();
        g.renderComponentTooltip(this.font, List.of(
                Component.literal(row.name()).withStyle(ChatFormatting.GOLD),
                Component.literal(entry.block().toString()).withStyle(ChatFormatting.DARK_GRAY),
                Component.literal(entry.count() + " × " + this.points(entry.unit()) + " = " + this.points(entry.points()))
        ), mouseX, mouseY);
    }
}
