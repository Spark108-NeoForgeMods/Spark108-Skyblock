package ru.spark108.skyblock.protection;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import ru.spark108.skyblock.mixin.IslandTicketOwner;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;

/** Revalidate persisted tickets after loading a dimension, reducing its radius or deleting its team. */
public final class IslandForcing {
    private IslandForcing() {}

    public static void prune(ServerLevel level, boolean deleted) {
        if (!IslandAccess.isIsland(level.dimension().location())) return;
        var data = level.getDataStorage().get(ForcedChunksSavedData.factory(), ForcedChunksSavedData.FILE_ID);
        if (data == null) return;
        for (long key : data.getChunks().toLongArray()) {
            int x = ChunkPos.getX(key), z = ChunkPos.getZ(key);
            if (deleted || !IslandAccess.canForce(level, x, z)) level.setChunkForced(x, z, false);
        }
        prune(level, data.getBlockForcedChunks().getChunks(), false, deleted);
        prune(level, data.getBlockForcedChunks().getTickingChunks(), true, deleted);
        prune(level, data.getEntityForcedChunks().getChunks(), false, deleted);
        prune(level, data.getEntityForcedChunks().getTickingChunks(), true, deleted);
    }

    private static void prune(ServerLevel level, Map<?, LongSet> tickets, boolean ticking, boolean deleted) {
        // Removing the final ticket also removes its map entry.
        for (var entry : new ArrayList<>(tickets.entrySet())) {
            var owner = (IslandTicketOwner) entry.getKey();
            for (long key : entry.getValue().toLongArray()) {
                int x = ChunkPos.getX(key), z = ChunkPos.getZ(key);
                if (!deleted && IslandAccess.canForce(level, x, z)) continue;
                TicketController controller = new TicketController(owner.spark108$controller());
                if (owner.spark108$owner() instanceof BlockPos pos) {
                    controller.forceChunk(level, pos, x, z, false, ticking);
                } else if (owner.spark108$owner() instanceof UUID id) {
                    controller.forceChunk(level, id, x, z, false, ticking);
                }
            }
        }
    }
}
