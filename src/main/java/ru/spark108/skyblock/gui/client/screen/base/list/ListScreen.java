package ru.spark108.skyblock.gui.client.screen.base.list;

import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.client.widget.ScrollbarWidget;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;
import java.util.List;

public abstract class ListScreen<T> extends BaseScreen {

    protected enum Action { NORMAL, PRIMARY, DANGER }

    protected static final int HEADER_Y = 30;
    private static final int TOP = 52;
    private static final int FOOTER = 28;
    private static final int GAP = 4;
    protected final List<T> values;
    private ScrollbarWidget scrollbar;
    private int rows;
    private int columns;
    private int scrollAnchor;

    protected ListScreen(Component title, List<T> values) {
        super(title, 308, 232);
        this.values = values;
    }

    @Override
    protected boolean wideLayout() {
        return true;
    }

    protected int columnCount(int rows) {
        return 1;
    }

    protected int listWidth() {
        return this.xSize - 20 - (this.scrollbar.isEnabled() ? 16 : 0);
    }

    @Override
    protected void initContent() {
        int listHeight = this.ySize - FOOTER - GAP - TOP;
        this.rows = (listHeight + 1) / 18;
        this.columns = this.columnCount(this.rows);
        int maxOffset = Math.max(0, Math.ceilDiv(this.values.size(), this.columns) - this.rows);
        this.scrollbar = new ScrollbarWidget(this, this.xSize - 22, TOP, 12, listHeight);
        this.scrollbar.setEnabled(maxOffset > 0);
        this.scrollbar.setMaxOffset(maxOffset);
        // Resizing may temporarily reveal the whole list. Keep the user's last scroll position.
        this.scrollbar.setOffset(Math.min(this.scrollAnchor / this.columns, maxOffset));
        this.scrollbar.addListener((before, after) -> this.scrollAnchor = after * this.columns);

        this.addHeader();
        // Keep only visible rows in the focus order. Slots follow the scrollbar,
        // while the actual selection is tied to values, including off-screen items.
        int span = this.listWidth() + GAP;
        for (int slot = 0; slot < Math.min(this.rows * this.columns, this.values.size()); slot++) {
            int column = slot % this.columns;
            int row = slot / this.columns;
            int left = column * span / this.columns;
            int top = row * (listHeight + 1) / this.rows;
            int width = (column + 1) * span / this.columns - left - GAP;
            int height = (row + 1) * (listHeight + 1) / this.rows - top - 1;
            this.addRow(slot, this.x(10 + left), this.y(TOP + top), width, height);
        }
        this.addActions();
    }

    protected abstract void addHeader();

    protected abstract void addRow(int slot, int x, int y, int width, int height);

    protected abstract void addActions();

    protected boolean hasEntry(int slot) {
        return this.scrollbar.getOffset() * this.columns + slot < this.values.size();
    }

    protected T entry(int slot) {
        return this.values.get(this.scrollbar.getOffset() * this.columns + slot);
    }

    protected void onScroll(Runnable refresh) {
        this.scrollbar.addListener((before, after) -> refresh.run());
    }

    protected Button action(int index, int count, Action style, Component label, Runnable onPress) {
        int span = this.xSize - 20 + GAP;
        int left = index * span / count;
        int width = (index + 1) * span / count - left - GAP;
        int x = this.x(10 + left);
        int y = this.y(this.ySize - FOOTER);
        return this.addRenderableWidget(switch (style) {
            case NORMAL -> Ui.button(x, y, width, 19, label, onPress);
            case PRIMARY -> Ui.primary(x, y, width, 19, label, onPress);
            case DANGER -> Ui.danger(x, y, width, 19, label, onPress);
        });
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        this.renderTitle(g);
        if (this.scrollbar.isEnabled()) this.scrollbar.render(g, mouseX, mouseY, partialTick);
        if (this.values.isEmpty()) {
            int center = this.y((TOP + this.ySize - FOOTER - GAP) / 2);
            Ui.icon(g, "quests", this.centeredX(32), center - 23, 32);
            Ui.center(g, ComponentBuilder.text("protection.empty").getString(),
                    this.x(10), center + 12, this.listWidth(), Ui.theme().muted());
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return this.scrollbar.pageKey(keyCode, this.rows) || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return (this.scrollbar.isEnabled() && this.scrollbar.mouseClicked(mouseX, mouseY, button))
                || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        this.scrollbar.mouseMoved(mouseX, mouseY);
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return this.scrollbar.mouseReleased(mouseX, mouseY, button) || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return this.scrollbar.mouseScrolled(mouseX, mouseY, scrollX, scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
