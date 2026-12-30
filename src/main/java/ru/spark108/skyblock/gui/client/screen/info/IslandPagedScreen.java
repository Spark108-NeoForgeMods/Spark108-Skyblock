package ru.spark108.skyblock.gui.client.screen.info;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;

import javax.annotation.Nonnull;

/** Navigation for lists with server-side paging. */
abstract class IslandPagedScreen extends BaseScreen {
    protected static final int FIRST_ROW = 63;
    private static final int REFRESH_TICKS = 20;
    private final BaseScreen parent;
    private final int pageSize;
    private Button previous;
    private Button next;
    protected int total;
    private int page;
    private int refreshTicks;
    protected boolean loading = true;

    protected IslandPagedScreen(Component title, BaseScreen parent, int pageSize) {
        super(title, 308, 232);
        this.parent = parent;
        this.pageSize = pageSize;
    }

    static int pages(int total, int pageSize) {
        return Math.max(1, Math.ceilDiv(total, pageSize));
    }

    private int pageCount(int total) {
        return pages(total, this.pageSize);
    }

    private static Component label(String key, Object... args) {
        return ComponentBuilder.text("limits." + key, args);
    }

    @Override
    protected boolean wideLayout() { return true; }

    @Override
    protected void initContent() {
        int bottom = this.y(this.ySize - 29);
        int width = Math.min(102, (this.xSize - 148) / 2);
        this.addRenderableWidget(Ui.button(this.x(10), bottom, width, 19, label("refresh"), this::request));
        this.addRenderableWidget(Ui.primary(this.x(this.xSize - width - 10), bottom, width, 19,
                PREV_SCREEN_COMPONENT, this::onClose));
        int mid = this.x(this.xSize / 2);
        this.previous = this.addRenderableWidget(Ui.button(mid - 60, bottom, 22, 19,
                Component.literal("<"), () -> this.move(-1)));
        this.next = this.addRenderableWidget(Ui.button(mid + 38, bottom, 22, 19,
                Component.literal(">"), () -> this.move(1)));
        this.previous.setTooltip(Tooltip.create(label("previous")));
        this.next.setTooltip(Tooltip.create(label("next")));
        this.updateButtons();
        this.request();
    }

    private void updateButtons() {
        this.previous.active = this.page > 0;
        this.next.active = this.page + 1 < pageCount(this.total);
    }

    protected final void request() {
        this.refreshTicks = REFRESH_TICKS;
        this.requestPage(this.page);
    }

    protected abstract void requestPage(int page);

    protected boolean acceptPage(int page, int total) {
        // Ignore late replies, but allow a server-clamped page when the last row disappears.
        if (page != Math.min(this.page, pageCount(total) - 1)) return false;
        this.total = total;
        this.page = page;
        this.loading = false;
        this.updateButtons();
        return true;
    }

    @Override
    public void tick() {
        if (--this.refreshTicks <= 0) this.request();
    }

    private boolean move(int delta) {
        int target = Math.clamp(this.page + delta, 0, pageCount(this.total) - 1);
        if (target == this.page) return false;
        this.page = target;
        this.loading = true;
        this.updateButtons();
        this.request();
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_PAGE_UP && this.move(-1)) return true;
        if (keyCode == GLFW.GLFW_KEY_PAGE_DOWN && this.move(1)) return true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0 && x >= this.x(10) && x < this.x(this.xSize - 10)
                && y >= this.y(FIRST_ROW) && y < this.y(this.ySize - 30) && this.move(vertical > 0 ? -1 : 1)) return true;
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        this.renderTitle(g);
        var colors = Ui.theme();
        int footer = this.y(this.ySize - 23);
        Ui.center(g, (this.page + 1) + " / " + pageCount(total), this.x(this.xSize / 2 - 36), footer, 72, colors.muted());
    }
}
