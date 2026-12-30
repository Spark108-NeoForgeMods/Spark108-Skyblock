package ru.spark108.skyblock.gui.client.screen.base;

import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;
import java.util.List;

public abstract class NotificationScreen extends BaseScreen {
    private static final int WIDTH = 286;
    private static final int TEXT_WIDTH = WIDTH - 28;
    private final List<Component> messages;

    protected NotificationScreen(List<Component> messages) {
        super(messages.getFirst(), WIDTH, 48 + messages.stream().mapToInt(message ->
                Minecraft.getInstance().font.split(message, TEXT_WIDTH).size() * 12 + 4).sum());
        this.messages = List.copyOf(messages);
    }

    @Override
    protected boolean showCloseButton() {
        return false;
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int y = this.y(13);
        int ink = Ui.theme().text();
        for (Component message : this.messages) {
            for (var line : this.font.split(message, TEXT_WIDTH)) {
                g.drawString(this.font, line, this.centeredX(this.font.width(line)), y, ink, false);
                y += 12;
            }
            ink = Ui.theme().muted();
            y += 4;
        }
    }

    @Override
    public void onClose() {
        this.minecraft.popGuiLayer();
    }
}
