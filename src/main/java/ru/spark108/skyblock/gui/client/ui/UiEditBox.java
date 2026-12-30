package ru.spark108.skyblock.gui.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;

public class UiEditBox extends EditBox {
    public UiEditBox(Font font, int x, int y, int width, int height, Component label) {
        super(font, x, y, width, height, label);
        this.setTextShadow(false);
    }

    // Keep EditBox's standard four-pixel padding and cursor math, skip only its sprite.
    @Override
    public boolean isBordered() {
        return false;
    }

    @Override
    public int getInnerWidth() {
        return this.getWidth() - 8;
    }

    @Override
    public void renderWidget(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Theme t = Ui.theme();
        Ui.box(g, this.getX(), this.getY(), this.getWidth(), this.getHeight(), this.isFocused() ? t.accent() : t.line());
        Ui.box(g, this.getX() + 1, this.getY() + 1, this.getWidth() - 2, this.getHeight() - 2, t.background());
        this.setTextColor(t.text());
        this.setTextColorUneditable(t.muted());
        super.renderWidget(g, mouseX, mouseY, partialTick);
    }
}
