package ru.spark108.skyblock.gui.client.screen;

import ru.spark108.skyblock.gui.client.ui.Theme;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.client.gui.GuiGraphics;

import javax.annotation.Nonnull;

/** A GUI layer keeps the underlying form, selection and scroll position intact. */
public final class ThemePickerScreen extends BaseScreen {
    private final BaseScreen parent;

    ThemePickerScreen(BaseScreen parent) {
        super(ComponentBuilder.text("themes"), 308, 199);
        this.parent = parent;
    }

    public BaseScreen parent() {
        return this.parent;
    }

    @Override
    protected boolean showThemes() {
        return false;
    }

    @Override
    protected void initContent() {
        for (Theme option : Theme.values()) {
            this.addRenderableWidget(Ui.themePreview(this.x(10), this.y(30 + option.ordinal() * 46), option, this::onClose));
        }
        this.addRenderableWidget(Ui.button(this.x(10), this.y(172), 288, 18, PREV_SCREEN_COMPONENT, this::onClose));
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        this.renderTitle(g);
    }

    @Override
    public void onClose() {
        this.minecraft.popGuiLayer();
    }
}
