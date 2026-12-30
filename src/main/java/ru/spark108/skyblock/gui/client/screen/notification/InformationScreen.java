package ru.spark108.skyblock.gui.client.screen.notification;

import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.screen.base.NotificationScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;

public class InformationScreen extends NotificationScreen {
    private InformationScreen(Component component) {
        super(List.of(component));
    }

    public static void open(Component component) {
        Minecraft.getInstance().pushGuiLayer(new InformationScreen(component));
    }

    @Override
    protected void initContent() {
        this.addRenderableWidget(Ui.button(this.centeredX(100), this.y(this.ySize - 30), 100, 20,
                ComponentBuilder.button("ok"), this::onClose));
    }
}
