package ru.spark108.skyblock.client;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.world.IslandWorldSettings;
import ru.spark108.skyblock.world.IslandWorldView;

import java.util.Objects;

@EventBusSubscriber(modid = SkyBlock.MOD_ID, value = Dist.CLIENT)
public final class IslandWorldClient {
    private IslandWorldClient() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Pre event) {
        var minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (level == null) return;
        var dimension = level.dimension().location();
        var id = IslandAccess.islandId(dimension);
        if (id == null) return;
        // A dimension switch and the team snapshot can arrive in either order.
        var team = SkyblockSavedData.get(level).getTeam(id);
        var next = team == null ? IslandWorldSettings.DEFAULT : team.worldSettings(dimension);
        var view = IslandWorldView.of(level);
        var previous = view.settings();
        if (next.equals(previous)) return;
        view.apply(level, next);
        if (!Objects.equals(next.biome(), previous.biome())) {
            level.clearTintCaches();
            minecraft.levelRenderer.allChanged();
        }
    }
}
