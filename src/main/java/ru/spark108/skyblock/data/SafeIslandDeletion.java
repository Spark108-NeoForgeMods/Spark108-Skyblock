package ru.spark108.skyblock.data;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.config.common.InventoryConfig;
import ru.spark108.skyblock.compat.infiniverse.InfiniverseCompat;
import ru.spark108.skyblock.limits.IslandCounts;
import ru.spark108.skyblock.util.RandomUtility;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.util.WorldUtil;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@EventBusSubscriber(modid = SkyBlock.MOD_ID)
public final class SafeIslandDeletion {

    private static final Map<UUID, PendingDeletion> PENDING = new HashMap<>();
    private static final int MINIMUM_UNLOAD_TICKS = 100;

    private SafeIslandDeletion() {}

    static void enqueue(MinecraftServer server, SkyblockSavedData data, Team team,
            Set<ResourceKey<Level>> dimensions, @Nullable ServerPlayer requester) {
        relocatePlayers(server, data, dimensions, team.getPlayers(), true);
        enqueueCleanup(server, team, dimensions, requester);
    }

    // Failed creation has no departing players. Only dispose of the partial team's dimensions.
    static void enqueueCleanup(MinecraftServer server, Team team, Set<ResourceKey<Level>> dimensions,
                               @Nullable ServerPlayer requester) {
        for (ResourceKey<Level> key : dimensions) {
            ru.spark108.skyblock.compat.opac.OpacCompat.clearIsland(server, key);
            ServerLevel level = server.getLevel(key);
            if (level != null) ru.spark108.skyblock.protection.IslandForcing.prune(level, true);
        }
        if (!dimensions.isEmpty() || requester != null) {
            PENDING.put(team.getId(), new PendingDeletion(
                    requester == null ? null : requester.getUUID(), team.getName(),
                    Set.copyOf(dimensions), server.getTickCount() + MINIMUM_UNLOAD_TICKS));
        }
    }

    public static boolean isPending(UUID teamId) {
        return PENDING.containsKey(teamId);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PENDING.clear();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        Iterator<Map.Entry<UUID, PendingDeletion>> iterator = PENDING.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, PendingDeletion> entry = iterator.next();
            PendingDeletion pending = entry.getValue();
            if (server.getTickCount() < pending.earliestTick()) {
                continue;
            }

            SkyblockSavedData data = SkyblockSavedData.get(server.overworld());
            if (relocatePlayers(server, data, pending.dimensions(), Set.of(), false) > 0) {
                entry.setValue(new PendingDeletion(pending.requestedBy(), pending.teamName(), pending.dimensions(),
                        server.getTickCount() + MINIMUM_UNLOAD_TICKS));
                continue;
            }
            if (IslandCounts.isScanning() || hasLoadedChunks(server, pending.dimensions())) continue;

            for (ResourceKey<Level> dimension : pending.dimensions()) {
                if (server.getLevel(dimension) != null) {
                    InfiniverseCompat.enqueueUnloadedDimension(dimension);
                }
            }
            iterator.remove();

            ServerPlayer requester = pending.requestedBy() == null ? null : server.getPlayerList().getPlayer(pending.requestedBy());
            if (requester != null) {
                requester.sendSystemMessage(SkyComponents.SUCCESS_DELETE_ONE_TEAM.apply(pending.teamName()));
            }
        }
    }

    private static int relocatePlayers(MinecraftServer server, SkyblockSavedData data, Set<ResourceKey<Level>> dimensions, Set<UUID> members, boolean dropInventories) {
        Set<ServerPlayer> playersToRelocate = new HashSet<>();
        for (ServerPlayer onlinePlayer : server.getPlayerList().getPlayers()) {
            if (members.contains(onlinePlayer.getUUID()) || dimensions.contains(onlinePlayer.level().dimension())) {
                playersToRelocate.add(onlinePlayer);
            }
        }

        if (playersToRelocate.isEmpty()) {
            return 0;
        }
        Team spawn = data.getSpawn();
        boolean changed = false;
        for (ServerPlayer onlinePlayer : playersToRelocate) {
            if (dropInventories && members.contains(onlinePlayer.getUUID()) && InventoryConfig.dropItems) {
                RandomUtility.dropInventories(onlinePlayer);
                changed = true;
            }
            var failure = WorldUtil.tryTeleportToIsland(onlinePlayer, spawn);
            if (failure == null) changed = true;
            else onlinePlayer.sendSystemMessage(failure);
        }
        if (changed) server.getPlayerList().saveAll();
        return playersToRelocate.size();
    }

    private static boolean hasLoadedChunks(MinecraftServer server, Set<ResourceKey<Level>> dimensions) {
        for (ResourceKey<Level> dimension : dimensions) {
            ServerLevel level = server.getLevel(dimension);
            if (level != null && (!level.players().isEmpty() || !level.getForcedChunks().isEmpty()
                    || level.getChunkSource().getLoadedChunksCount() > 0)) {
                return true;
            }
        }
        return false;
    }

    private record PendingDeletion(@Nullable UUID requestedBy, String teamName,
            Set<ResourceKey<Level>> dimensions, int earliestTick) {}
}
