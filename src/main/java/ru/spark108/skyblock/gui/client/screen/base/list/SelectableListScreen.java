package ru.spark108.skyblock.gui.client.screen.base.list;

import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import javax.annotation.Nonnull;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public abstract class SelectableListScreen<T> extends ListScreen<T> {

    private final Set<T> selected = new HashSet<>();
    protected final BaseScreen previous;
    private Button selectAll;
    private int selectableCount;

    protected SelectableListScreen(Component title, List<T> values, BaseScreen previous) {
        super(title, values);
        this.previous = previous;
    }

    protected abstract Component label(T value);

    protected abstract void renderIcon(GuiGraphics g, T value, int x, int y);

    protected Component tooltip(T value) {
        return this.label(value);
    }

    protected boolean selectable(T value) {
        return true;
    }

    protected abstract void updateActions(int count);

    protected Set<T> getSelectedValues() {
        return Set.copyOf(this.selected);
    }

    @Override
    protected int columnCount(int rows) {
        return this.xSize >= 400 && this.values.size() > rows ? 2 : 1;
    }

    @Override
    protected void initContent() {
        super.initContent();
        this.updateSelection();
    }

    @Override
    protected void addHeader() {
        this.selectableCount = (int) this.values.stream().filter(this::selectable).count();
        this.selectAll = this.addRenderableWidget(new SelectionRow(this.x(10), this.y(HEADER_Y), this.xSize / 2 - 12, 18, () -> {
            if (this.allSelected()) this.selected.clear();
            else this.values.stream().filter(this::selectable).forEach(this.selected::add);
            this.updateSelection();
        }));
        this.selectAll.active = this.selectableCount > 0;
    }

    private boolean allSelected() {
        return this.selectableCount > 0 && this.selected.size() == this.selectableCount;
    }

    private void updateSelection() {
        this.selectAll.setMessage(ComponentBuilder.text(this.allSelected() ? "unselect_all" : "select_all"));
        this.updateActions(this.selected.size());
    }

    @Override
    protected void addRow(int slot, int x, int y, int width, int height) {
        SelectionRow row = this.addRenderableWidget(new SelectionRow(x, y, width, height, () -> {
            T value = this.entry(slot);
            if (!this.selected.add(value)) this.selected.remove(value);
            this.updateSelection();
        }));
        Runnable refresh = () -> {
            // The final row of a two-column list can have an empty second cell.
            row.visible = this.hasEntry(slot);
            if (!row.visible) {
                row.active = false;
                return;
            }
            row.value = this.entry(slot);
            row.active = this.selectable(row.value);
            row.setMessage(this.label(row.value));
            row.setTooltip(Tooltip.create(this.tooltip(row.value)));
        };
        refresh.run();
        this.onScroll(refresh);
    }

    protected void addBack(int count) {
        this.action(count - 1, count, Action.NORMAL, PREV_SCREEN_COMPONENT, () -> this.minecraft.setScreen(this.previous));
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        Component count = ComponentBuilder.text("selected_amount", this.selected.size());
        Ui.right(g, count.getString() + " / " + this.selectableCount, this.x(this.xSize / 2 + 2),
                this.y(HEADER_Y + 5), this.xSize / 2 - 16, Ui.theme().muted());
    }

    private final class SelectionRow extends Button {

        private T value;

        SelectionRow(int x, int y, int width, int height, Runnable click) {
            super(x, y, width, height, Component.empty(), button -> click.run(), DEFAULT_NARRATION);
        }

        private boolean checked() {
            return this == selectAll ? allSelected() : selected.contains(this.value);
        }

        @Override
        protected MutableComponent createNarrationMessage() {
            return this.getMessage().copy().append(" ").append(ComponentBuilder.text(
                    this.checked() ? "protection.on" : "protection.off"));
        }

        @Override
        public void renderWidget(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean on = this.checked();
            boolean hot = this.active && this.isHoveredOrFocused();
            int x = this.getX() + 5;
            int y = this.getY() + (this.getHeight() - 10) / 2;
            var theme = Ui.theme();
            Ui.row(g, this.getX(), this.getY(), this.getWidth(), this.getHeight(), hot);
            Ui.box(g, x, y, 10, 10, !this.active ? theme.line() : on || hot ? theme.accent() : theme.muted());
            if (on) {
                for (int i = 0; i < 3; i++) g.fill(x + 2 + i, y + 4 + i, x + 3 + i, y + 6 + i, theme.background());
                for (int i = 1; i < 5; i++) g.fill(x + 4 + i, y + 6 - i, x + 5 + i, y + 8 - i, theme.background());
            } else {
                Ui.box(g, x + 1, y + 1, 8, 8, hot ? theme.hover() : theme.surface());
            }
            int left = x + 15;
            if (this != selectAll) {
                renderIcon(g, this.value, left, y - 1);
                left += 17;
            }
            Ui.text(g, this.getMessage().getString(), left, y + 1, this.getX() + this.getWidth() - left - 6,
                    !this.active ? theme.muted() : on ? theme.accent() : theme.text());
            if (this.isFocused() && this.active) g.renderOutline(this.getX(), this.getY(), this.getWidth(), this.getHeight(), theme.text());
        }
    }
}
