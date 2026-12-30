package ru.spark108.skyblock.gui.client.widget;

import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.util.Math2;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nonnull;
import java.util.LinkedList;
import java.util.List;

public class ScrollbarWidget implements GuiEventListener, Renderable {

    private static final int SCROLLER_HEIGHT = 15;

    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private final List<ScrollbarWidgetListener> listeners = new LinkedList<>();
    private final BaseScreen screen;
    private boolean enabled;
    private boolean focused;

    private int offset;
    private int maxOffset;

    private boolean clicked = false;


    public ScrollbarWidget(BaseScreen screen, int x, int y, int width, int height) {
        this.screen = screen;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public void addListener(ScrollbarWidgetListener listener) {
        this.listeners.add(listener);
    }

    public int getWidth() {
        return this.width;
    }

    public int getHeight() {
        return this.height;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return this.enabled;
    }

    @Override
    public void render(@Nonnull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (!this.enabled || this.maxOffset <= 0) return;
        int left = this.screen.x(this.x);
        int top = this.screen.y(this.y);
        int thumb = top + Math.round((float) this.offset / this.maxOffset * (this.height - SCROLLER_HEIGHT));
        boolean hovered = Math2.isInBounds(left, top, this.width, this.height, mouseX, mouseY);
        Ui.box(guiGraphics, left + 4, top, this.width - 8, this.height, Ui.theme().surface());
        Ui.box(guiGraphics, left + 2, thumb, this.width - 4, SCROLLER_HEIGHT,
                this.clicked || hovered ? Ui.theme().accent() : Ui.theme().muted());
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        mouseX -= this.screen.getRelX();
        mouseY -= this.screen.getRelY();

        if (this.clicked && Math2.isInBounds(this.x, this.y, this.width, this.height, mouseX, mouseY)) {
            this.updateOffset(mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        mouseX -= this.screen.getRelX();
        mouseY -= this.screen.getRelY();

        if (this.enabled && button == 0 && Math2.isInBounds(this.x, this.y, this.width, this.height, mouseX, mouseY)) {
            this.updateOffset(mouseY);

            this.clicked = true;

            return true;
        }

        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.clicked) {
            this.clicked = false;

            return true;
        }

        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.enabled) {
            this.setOffset(this.offset + Math.max(Math.min(-(int) scrollY, 1), -1));

            return true;
        }

        return false;
    }

    public boolean pageKey(int keyCode, int rows) {
        if (!this.enabled || (keyCode != GLFW.GLFW_KEY_PAGE_UP && keyCode != GLFW.GLFW_KEY_PAGE_DOWN)) return false;
        int target = this.offset + (keyCode == GLFW.GLFW_KEY_PAGE_UP ? -rows : rows);
        this.setOffset(Math.clamp(target, 0, this.maxOffset));
        return true;
    }

    public void updateOffset(double offset) {
        double fraction = (offset - this.y - SCROLLER_HEIGHT / 2.0) / (this.height - SCROLLER_HEIGHT);
        this.setOffset((int) Math.round(Math.clamp(fraction, 0, 1) * this.maxOffset));
    }

    public void setMaxOffset(int maxOffset) {
        this.maxOffset = Math.max(0, maxOffset);

        if (this.offset > maxOffset) {
            this.offset = Math.max(0, maxOffset);
        }
    }

    public void setOffset(int offset) {
        int oldOffset = this.offset;

        if (offset >= 0 && offset <= this.maxOffset) {
            this.offset = offset;

            this.listeners.forEach(l -> l.onOffsetChanged(oldOffset, offset));
        }
    }

    public int getOffset() {
        return this.offset;
    }

    @Override
    public void setFocused(boolean focused) {
        this.focused = focused;
    }

    @Override
    public boolean isFocused() {
        return this.focused;
    }
}
