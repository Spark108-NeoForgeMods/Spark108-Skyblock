package ru.spark108.skyblock.gui;

import ru.spark108.skyblock.SkyBlock;

import ru.spark108.skyblock.gui.tooltip.ClientSmallTextTooltip;
import ru.spark108.skyblock.gui.tooltip.SmallTextTooltip;
import ru.spark108.skyblock.gui.client.screen.CreateTeamScreen;
import ru.spark108.skyblock.gui.client.screen.ThemePickerScreen;
import net.minecraft.client.Minecraft;
import ru.spark108.skyblock.template.ConfiguredTemplate;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

public class ClientEventHandler {

    public ClientEventHandler(IEventBus modBus) {
        modBus.addListener(this::registerCustomTooltipComponents);
        modBus.addListener(this::registerKeys);
    }

    @SubscribeEvent
    public void onPressKey(InputEvent.Key event) {
        if (Minecraft.getInstance().screen == null) {
            while (Keybinds.ALL_TEAMS.consumeClick()) {
                SkyBlock.getNetwork().requestOpenGui();
            }
        }
    }

    @SubscribeEvent
    public void onPressKey(InputEvent.MouseButton.Pre event) {
        if (Minecraft.getInstance().screen == null) {
            while (Keybinds.ALL_TEAMS.consumeClick()) {
                SkyBlock.getNetwork().requestOpenGui();
            }
        }
    }

    // The packet type is registered on both sides. Resolve screens only on receipt by a client.
    public static void receiveTemplate(String name, ConfiguredTemplate template) {
        var current = Minecraft.getInstance().screen;
        if (current instanceof ThemePickerScreen picker) current = picker.parent();
        if (current instanceof CreateTeamScreen screen) screen.addStructureToCache(name, template);
    }

    public void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(Keybinds.ALL_TEAMS);
    }

    public void registerCustomTooltipComponents(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(SmallTextTooltip.class, ClientSmallTextTooltip::new);
    }
}
