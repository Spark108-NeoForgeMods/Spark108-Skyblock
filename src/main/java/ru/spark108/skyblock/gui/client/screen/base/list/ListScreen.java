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

    private static final int TOP = 50;
    private static final int ROW_HEIGHT = 19;
    private static final int ROWS = 8;
    protected final List<T> values;
    private ScrollbarWidget scrollbar;

    protected ListScreen(Component title, List<T> values) {
        super(title, 308, 232);
        this.values = values;
    }

    @Override
    protected void initContent() {
        int offset = this.scrollbar == null ? 0 : this.scrollbar.getOffset();
        this.scrollbar = new ScrollbarWidget(this, 286, TOP, 12, ROWS * ROW_HEIGHT - 1);
        this.scrollbar.setEnabled(this.values.size() > ROWS);
        this.scrollbar.setMaxOffset(Math.max(0, this.values.size() - ROWS));
        this.scrollbar.setOffset(offset);

        this.addHeader();
        // Keep only visible rows in the focus order. Slots follow the scrollbar,
        // while the actual selection is tied to values, including off-screen items.
        for (int slot = 0; slot < Math.min(ROWS, this.values.size()); slot++) {
            this.addRow(slot, this.y(TOP + slot * ROW_HEIGHT), this.scrollbar.isEnabled() ? 272 : 288);
        }
        this.addActions();
    }

    protected abstract void addHeader();

    protected abstract void addRow(int slot, int y, int width);

    protected abstract void addActions();

    protected T entry(int slot) {
        return this.values.get(this.scrollbar.getOffset() + slot);
    }

    protected void onScroll(Runnable refresh) {
        this.scrollbar.addListener((before, after) -> refresh.run());
    }

    protected Button action(int left, int width, Component label, Runnable onPress) {
        return this.addRenderableWidget(Button.builder(label, button -> onPress.run())
                .bounds(this.x(left), this.y(206), width, 18).build(Ui::button));
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        this.renderTitle(g);
        if (this.scrollbar.isEnabled()) this.scrollbar.render(g, mouseX, mouseY, partialTick);
        if (this.values.isEmpty()) {
            Component empty = ComponentBuilder.text("protection.empty");
            g.drawString(this.font, empty, this.centeredX(this.font.width(empty)), this.y(121), Ui.theme().muted(), false);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return this.scrollbar.pageKey(keyCode, ROWS) || super.keyPressed(keyCode, scanCode, modifiers);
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
