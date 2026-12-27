package ru.spark108.skyblock.compat.opac;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.protection.IslandAccess;

/** Keeps all references to optional OpenPAC types outside the common event subscriber. */
@EventBusSubscriber(modid = SkyBlock.MOD_ID)
public final class OpacCompat {
    private static MinecraftServer activeServer;

    private OpacCompat() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onStarted(ServerStartedEvent event) {
        if (ModList.get().isLoaded("openpartiesandclaims")) {
            IslandClaims.register(event.getServer());
            activeServer = event.getServer();
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        activeServer = null;
    }

    public static boolean isServerClaim(ServerLevel level, BlockPos pos) {
        return level.getServer() == activeServer && IslandAccess.isIsland(level.dimension().location())
                && IslandClaims.isServerClaim(level, pos);
    }

    /** Called only when an island is deleted, never on a temporary dimension unload. */
    public static void clearIsland(MinecraftServer server, ResourceKey<Level> key) {
        if (server == activeServer && IslandAccess.isIsland(key.location())) {
            IslandClaims.clear(server, key.location());
        }
    }
}
