package ru.spark108.skyblock.gui.client.screen.base.list;

import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.TextHelper;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import javax.annotation.Nonnull;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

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
    protected void initContent() {
        super.initContent();
        this.updateSelection();
    }

    @Override
    protected void addHeader() {
        this.selectableCount = (int) this.values.stream().filter(this::selectable).count();
        this.selectAll = this.addRenderableWidget(new SelectionRow(this.y(27), 142, this::allSelected, () -> {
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
    protected void addRow(int slot, int y, int width) {
        SelectionRow row = this.addRenderableWidget(new SelectionRow(y, width,
                () -> this.selected.contains(this.entry(slot)), () -> {
                    T value = this.entry(slot);
                    if (!this.selected.add(value)) this.selected.remove(value);
                    this.updateSelection();
                }));
        Runnable refresh = () -> {
            T value = this.entry(slot);
            row.active = this.selectable(value);
            row.setMessage(this.label(value));
            row.setTooltip(Tooltip.create(this.tooltip(value)));
        };
        refresh.run();
        this.onScroll(refresh);
    }

    protected void addBack(int left) {
        this.action(left, 298 - left, PREV_SCREEN_COMPONENT, () -> this.minecraft.setScreen(this.previous));
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        Component count = ComponentBuilder.text("selected_amount", this.selected.size());
        g.drawString(this.font, count, this.x(294 - this.font.width(count)), this.y(32), Ui.theme().muted(), false);
    }

    private final class SelectionRow extends Button {

        private final BooleanSupplier checked;

        SelectionRow(int y, int width, BooleanSupplier checked, Runnable click) {
            super(SelectableListScreen.this.x(10), y, width, 18, Component.empty(), button -> click.run(), DEFAULT_NARRATION);
            this.checked = checked;
        }

        @Override
        protected MutableComponent createNarrationMessage() {
            return this.getMessage().copy().append(" ").append(ComponentBuilder.text(
                    this.checked.getAsBoolean() ? "protection.on" : "protection.off"));
        }

        @Override
        public void renderWidget(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean on = this.checked.getAsBoolean();
            boolean hot = this.active && this.isHoveredOrFocused();
            int x = this.getX() + 5;
            int y = this.getY() + 4;
            var theme = Ui.theme();
            Ui.row(g, this.getX(), this.getY(), this.getWidth(), this.getHeight(), hot);
            Ui.box(g, x, y, 10, 10, on || hot ? theme.accent() : theme.muted());
            if (on) {
                for (int i = 0; i < 3; i++) g.fill(x + 2 + i, y + 4 + i, x + 3 + i, y + 6 + i, theme.background());
                for (int i = 1; i < 5; i++) g.fill(x + 4 + i, y + 6 - i, x + 5 + i, y + 8 - i, theme.background());
            } else {
                Ui.box(g, x + 1, y + 1, 8, 8, hot ? theme.hover() : theme.surface());
            }
            String label = TextHelper.shorten(font, this.getMessage().getString(), this.getWidth() - 26);
            g.drawString(font, label, x + 15, y + 1, !this.active ? theme.muted() : on ? theme.accent() : theme.text(), false);
            if (this.isFocused() && this.active) g.renderOutline(this.getX(), this.getY(), this.getWidth(), this.getHeight(), theme.text());
        }
    }
}
