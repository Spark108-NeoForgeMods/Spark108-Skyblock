package ru.spark108.skyblock.gui;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.network.handler.SyncIslandLevel;
import ru.spark108.skyblock.gui.network.handler.OpenWelcome;
import ru.spark108.skyblock.gui.network.handler.WelcomeAction;
import ru.spark108.skyblock.gui.client.screen.WelcomeScreen;
import ru.spark108.skyblock.gui.client.screen.notification.InformationScreen;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.welcome.WelcomeRewards;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import ru.spark108.skyblock.gui.network.handler.SyncIslandLimits;
import ru.spark108.skyblock.gui.client.screen.info.IslandLimitsScreen;
import ru.spark108.skyblock.gui.network.handler.SyncIslandScore;
import ru.spark108.skyblock.gui.client.screen.info.IslandScoreScreen;
import ru.spark108.skyblock.gui.client.screen.info.IslandExpansionScreen;
import ru.spark108.skyblock.protection.IslandExpansion;
import ru.spark108.skyblock.gui.client.screen.info.IslandTopScreen;
import ru.spark108.skyblock.gui.network.handler.SyncIslandTop;
import ru.spark108.skyblock.gui.network.handler.SyncTeleportTimes;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;

import ru.spark108.skyblock.gui.tooltip.ClientSmallTextTooltip;
import ru.spark108.skyblock.gui.tooltip.SmallTextTooltip;
import ru.spark108.skyblock.gui.client.screen.CreateTeamScreen;
import net.minecraft.client.Minecraft;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.gui.client.screen.info.AllTeamsScreen;
import ru.spark108.skyblock.gui.client.screen.info.TeamEditScreen;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.template.ConfiguredTemplate;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

import java.util.Locale;

public class ClientEventHandler {
    private static OpenWelcome.Message pendingWelcome;

    public ClientEventHandler(IEventBus modBus) {
        modBus.addListener(this::registerCustomTooltipComponents);
        modBus.addListener(this::registerKeys);
    }

    @SubscribeEvent
    public void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        pendingWelcome = null;
        PermissionBridge.setClientMask(0);
        SyncIslandLevel.clear();
        SyncTeleportTimes.clear();
    }

    public static void receiveWelcome(OpenWelcome.Message message) {
        if (message.update() && pendingWelcome == null) return;
        pendingWelcome = message;
        Minecraft client = Minecraft.getInstance();
        if (client.screen instanceof WelcomeScreen screen) {
            screen.updateRewards(message.hasIsland(), message.rewards());
            if (message.result() != WelcomeRewards.Result.NONE && message.result() != WelcomeRewards.Result.SUCCESS) {
                InformationScreen.open(ComponentBuilder.text("welcome.result." + message.result().name().toLowerCase(Locale.ROOT)));
            }
        }
    }

    @SubscribeEvent
    public void showWelcome(ClientTickEvent.Post event) {
        if (pendingWelcome == null) return;
        Minecraft client = Minecraft.getInstance();
        // Login may be followed by a spawn teleport or a resource pack prompt. Wait for normal play.
        if (client.level == null || client.player == null || !client.player.isAlive() || client.player.isRemoved()
                || client.screen != null || client.getOverlay() != null || client.getConnection() == null) return;
        client.setScreen(new WelcomeScreen(pendingWelcome.lines(), pendingWelcome.hasIsland(), pendingWelcome.rewards(),
                () -> PacketDistributor.sendToServer(WelcomeAction.Message.CLAIM), () -> {
                    pendingWelcome = null;
                    PacketDistributor.sendToServer(WelcomeAction.Message.ACKNOWLEDGE);
                }));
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
    public void onPressKey(InputEvent.MouseButton.Post event) {
        if (Minecraft.getInstance().screen == null) {
            while (Keybinds.ALL_TEAMS.consumeClick()) {
                SkyBlock.getNetwork().requestOpenGui();
            }
        }
    }

    // The packet type is registered on both sides. Resolve screens only on receipt by a client.
    public static void openIslandMenu() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;
        var data = SkyblockSavedData.get(client.level);
        var id = IslandAccess.islandId(client.level.dimension().location());
        var current = id == null ? null : data.getTeam(id);
        var target = current != null && PermissionBridge.canView(client.player, current)
                ? current : data.getTeamFromPlayer(client.player);
        client.setScreen(target == null ? new AllTeamsScreen() : new TeamEditScreen(target, null));
    }

    public static void receiveTop(SyncIslandTop.Message message) {
        if (Minecraft.getInstance().screen instanceof IslandTopScreen screen) screen.receive(message);
    }

    public static void receiveExpansion(IslandExpansion.Page page) {
        if (Minecraft.getInstance().screen instanceof IslandExpansionScreen screen) screen.receive(page);
    }

    public static void receiveScore(SyncIslandScore.Message message) {
        if (Minecraft.getInstance().screen instanceof IslandScoreScreen screen) screen.receive(message);
    }

    public static void receiveLimits(SyncIslandLimits.Message message) {
        if (Minecraft.getInstance().screen instanceof IslandLimitsScreen screen) screen.receive(message);
    }

    public static void receiveTemplate(String name, ConfiguredTemplate template) {
        var current = Minecraft.getInstance().screen;
        if (current instanceof CreateTeamScreen screen) screen.addStructureToCache(name, template);
    }

    public void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(Keybinds.ALL_TEAMS);
    }

    public void registerCustomTooltipComponents(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(SmallTextTooltip.class, ClientSmallTextTooltip::new);
    }
}
