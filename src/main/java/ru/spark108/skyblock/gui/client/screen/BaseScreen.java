package ru.spark108.skyblock.gui.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public abstract class BaseScreen extends Screen {

    protected static final MutableComponent PREV_SCREEN_COMPONENT = ComponentBuilder.text("previous_screen");
    public static final MutableComponent OPEN_NEW_SCREEN = ComponentBuilder.text("new_screen").withStyle(ChatFormatting.ITALIC);

    @Nonnull
    protected final Minecraft minecraft = Minecraft.getInstance();
    protected int xSize;
    protected int ySize;
    protected int relX;
    protected int relY;

    public BaseScreen(Component component, int xSize, int ySize) {
        super(component);
        this.xSize = xSize;
        this.ySize = ySize;
    }

    protected boolean wideLayout() {
        return false;
    }

    protected boolean showCloseButton() {
        return this.xSize >= 260;
    }

    @Override
    protected final void init() {
        if (this.wideLayout()) {
            this.xSize = MenuLayout.widthFor(this.width);
            this.ySize = MenuLayout.heightFor(this.height);
        }
        this.relX = (this.width - this.xSize) / 2;
        this.relY = (this.height - this.ySize) / 2;
        this.initContent();
        if (this.showCloseButton()) {
            this.addRenderableWidget(Ui.close(this.x(this.xSize - 30), this.y(5), () -> this.minecraft.setScreen(null)));
        }
    }

    protected abstract void initContent();

    @Override
    public void setFocused(@Nullable GuiEventListener target) {
        // A tab can rebuild its page before mouseClicked assigns the old widget focus.
        if (target == null || this.children().contains(target)) super.setFocused(target);
    }

    @Override
    public final void render(@Nonnull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        this.renderForeground(guiGraphics, mouseX, mouseY, partialTick);
    }

    public void renderBackground(@Nonnull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        Ui.panel(guiGraphics, this.relX, this.relY, this.xSize, this.ySize);
    }

    public void renderForeground(@Nonnull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        //
    }

    public void renderTitle(@Nonnull GuiGraphics guiGraphics) {
        Ui.header(guiGraphics, this.title, this.relX, this.relY, this.xSize);
    }

    public int centeredX(int width) {
        return this.x((this.xSize - width) / 2);
    }

    public int getRelX() {
        return this.relX;
    }

    public int getRelY() {
        return this.relY;
    }

    public int x(int x) {
        return this.relX + x;
    }

    public int y(int y) {
        return this.relY + y;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        InputConstants.Key mapping = InputConstants.getKey(keyCode, scanCode);
        if (this.minecraft.options.keyInventory.isActiveAndMatches(mapping) && !(this.getFocused() instanceof EditBox)) {
            this.onClose();
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public interface OnConfirm {
        void onConfirm();
    }
}
