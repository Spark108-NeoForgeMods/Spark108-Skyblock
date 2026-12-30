package ru.spark108.skyblock.gui.client.widget;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.client.ui.UiEditBox;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;

public class ValidatingEditBox extends UiEditBox {

    private boolean valid = true;
    private boolean renderOutline = false;

    public ValidatingEditBox(Font font, int x, int y, int width, int height, Component message, Runnable onTextChanged) {
        super(font, x, y, width, height, message);
        this.setResponder(value -> onTextChanged.run());
    }

    @Override
    public void renderWidget(@Nonnull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderWidget(guiGraphics, mouseX, mouseY, partialTick);

        if (this.renderOutline) {
            guiGraphics.renderOutline(this.getX(), this.getY(), this.getWidth(), this.getHeight(),
                    this.valid ? Ui.theme().accent() : Ui.theme().danger());
        }
    }

    public void setValid() {
        this.valid = true;
    }

    public void setInvalid() {
        this.valid = false;
    }

    public void updateOutlineRendering(boolean renderOutline) {
        this.renderOutline = renderOutline;
    }
}
