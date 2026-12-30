package ru.spark108.skyblock.gui.client.screen.base.list;

import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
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

    private int buttonWidth() {
        return Math.clamp(this.listWidth() / 5, 68, 96);
    }

    private int infoWidth() {
        return this.listWidth() - 2 * (this.buttonWidth() + 4);
    }

    private int memberWidth() {
        return this.xSize >= 380 ? 72 : 0;
    }

    @Override
    protected void addHeader() {
        String title = ComponentBuilder.text("name").getString() + " (" + this.values.size() + ")";
        this.addRenderableOnly((g, mouseX, mouseY, partialTick) -> {
            Ui.text(g, title, this.x(15), this.y(HEADER_Y + 5), this.infoWidth() - this.memberWidth() - 10, Ui.theme().muted());
            if (this.memberWidth() > 0) {
                Ui.center(g, ComponentBuilder.text("members").getString(), this.x(10 + this.infoWidth() - this.memberWidth()),
                        this.y(HEADER_Y + 5), this.memberWidth(), Ui.theme().muted());
            }
        });
    }

    @Override
    protected void addRow(int slot, int x, int y, int width, int height) {
        int infoWidth = this.infoWidth();
        int memberWidth = this.memberWidth();
        int left = x + infoWidth + 4;
        int baseline = y + (height - 8) / 2;
        this.addRenderableOnly((g, mouseX, mouseY, partialTick) -> {
            Team team = this.entry(slot);
            String name = team.getName();
            boolean hovered = mouseX >= x && mouseX < x + infoWidth && mouseY >= y && mouseY < y + height;
            Ui.row(g, x, y, infoWidth, height, hovered);
            Ui.text(g, name, x + 5, baseline, infoWidth - memberWidth - 10, Ui.theme().text());
            if (memberWidth > 0) {
                Ui.center(g, Integer.toString(team.getPlayers().size()), x + infoWidth - memberWidth, baseline,
                        memberWidth, Ui.theme().accent());
            }
            if (hovered) this.setTooltipForNextRenderPass(Component.literal(name));
        });
        Button join = this.addRenderableWidget(Ui.primary(left, y, this.buttonWidth(), height,
                ComponentBuilder.button("join"), () -> this.answer(this.entry(slot), true)));
        Button ignore = this.addRenderableWidget(Ui.button(x + width - this.buttonWidth(), y, this.buttonWidth(), height,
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
