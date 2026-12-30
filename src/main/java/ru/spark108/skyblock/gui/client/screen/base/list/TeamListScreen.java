package ru.spark108.skyblock.gui.client.screen.base.list;

import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.TextHelper;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import ru.spark108.skyblock.data.Team;

import java.util.List;

public abstract class TeamListScreen extends ListScreen<Team> {

    protected TeamListScreen(Component title, List<Team> teams) {
        super(title, teams);
    }

    protected abstract void answer(Team team, boolean accept);

    @Override
    protected void addHeader() {
        this.addRenderableOnly((g, mouseX, mouseY, partialTick) -> g.drawString(this.font,
                ComponentBuilder.text("name").append(" (" + this.values.size() + ")"), this.x(15), this.y(32), Ui.theme().muted(), false));
    }

    @Override
    protected void addRow(int slot, int y, int width) {
        int nameWidth = width - 144;
        this.addRenderableOnly((g, mouseX, mouseY, partialTick) -> {
            String name = this.entry(slot).getName();
            boolean hovered = mouseX >= this.x(10) && mouseX < this.x(10 + nameWidth) && mouseY >= y && mouseY < y + 18;
            Ui.row(g, this.x(10), y, nameWidth, 18, hovered);
            g.drawString(this.font, TextHelper.shorten(this.font, name, nameWidth - 10), this.x(15), y + 5, Ui.theme().text(), false);
            if (hovered) this.setTooltipForNextRenderPass(Component.literal(name));
        });
        Button join = this.addRenderableWidget(Ui.button(this.x(10 + nameWidth + 4), y, 68, 18,
                ComponentBuilder.button("join"), () -> this.answer(this.entry(slot), true)));
        Button ignore = this.addRenderableWidget(Ui.button(this.x(10 + nameWidth + 76), y, 68, 18,
                ComponentBuilder.button("ignore"), () -> this.answer(this.entry(slot), false)));
        Runnable refresh = () -> {
            Component name = Component.literal(this.entry(slot).getName());
            join.setTooltip(Tooltip.create(name));
            ignore.setTooltip(Tooltip.create(name));
        };
        refresh.run();
        this.onScroll(refresh);
    }
}
