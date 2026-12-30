package ru.spark108.skyblock.gui.client.screen.notification;

import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.screen.base.NotificationScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.network.chat.Component;

import java.util.List;

public class YouSureScreen extends NotificationScreen {
    private final BaseScreen parent;
    private final OnConfirm onConfirm;

    public YouSureScreen(BaseScreen parent, Component question, OnConfirm onConfirm) {
        this(parent, List.of(question), onConfirm);
    }

    public YouSureScreen(BaseScreen parent, List<Component> messages, OnConfirm onConfirm) {
        super(messages);
        this.parent = parent;
        this.onConfirm = onConfirm;
    }

    @Override
    protected void initContent() {
        this.addRenderableWidget(Ui.button(this.x(10), this.y(this.ySize - 30), 131, 20,
                ComponentBuilder.button("confirm"), () -> {
                    this.onConfirm.onConfirm();
                    if (this.minecraft.screen == this) this.parent.onClose();
                }));
        this.addRenderableWidget(Ui.button(this.x(145), this.y(this.ySize - 30), 131, 20,
                ComponentBuilder.button("abort"), this::onClose));
    }
}
