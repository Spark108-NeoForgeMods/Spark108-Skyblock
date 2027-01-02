package ru.spark108.skyblock.protection;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;

import javax.annotation.Nullable;

public final class SpawnProtection {
    private static final ResourceLocation HUB = Team.SPAWN_LEVEL_KEY.location();
    private static final String BYPASS = "ru.spark108.skyblock.spawn.bypass";
    // Generation workers may check mob placement. Never load SavedData or create a team from a protection hook.
    private static volatile SharedSpawn shared;

    private record SharedSpawn(ServerLevel level, int chunkX, int chunkZ) {}

    private SpawnProtection() {}

    public static void bind(SkyblockSavedData data, Team spawn) {
        if (data.hasSeparateIslandWorlds()) {
            shared = null;
        } else {
            BlockPos center = spawn.getIsland().getCenter();
            shared = new SharedSpawn(spawn.getLevel(), center.getX() >> 4, center.getZ() >> 4);
        }
    }

    public static void clear() {
        shared = null;
    }

    static boolean active(ResourceLocation dimension, boolean separate, ResourceLocation configured) {
        return SpawnProtectionConfig.enabled && (separate ? HUB : configured).equals(dimension);
    }

    /** True only where the entire dimension is protected. */
    public static boolean active(Level level) {
        return shared == null && level instanceof ServerLevel && active(level.dimension().location(), true, HUB);
    }

    public static boolean active(Level level, BlockPos pos) {
        return active(level) || sharedArea(level, pos.getX() >> 4, pos.getZ() >> 4);
    }

    public static boolean hasProtectedArea(Level level) {
        SharedSpawn current = shared;
        return active(level) || SpawnProtectionConfig.enabled && current != null && current.level == level
                && SpawnProtectionConfig.sharedRadiusInChunks > 0;
    }

    public static boolean claimRestricted(MinecraftServer server, ResourceLocation dimension, int chunkX, int chunkZ) {
        if (!SpawnProtectionConfig.enabled || !SpawnProtectionConfig.blockClaims) return false;
        SharedSpawn current = shared;
        if (current == null) return HUB.equals(dimension);
        return current.level.getServer() == server && active(dimension, false, current.level.dimension().location())
                && inSharedArea(chunkX, chunkZ, current.chunkX, current.chunkZ, SpawnProtectionConfig.sharedRadiusInChunks);
    }

    private static boolean sharedArea(Level level, int chunkX, int chunkZ) {
        SharedSpawn current = shared;
        return SpawnProtectionConfig.enabled && current != null && current.level == level
                && inSharedArea(chunkX, chunkZ, current.chunkX, current.chunkZ, SpawnProtectionConfig.sharedRadiusInChunks);
    }

    static boolean inSharedArea(int x, int z, int centerX, int centerZ, int radius) {
        return Math.abs((long) x - centerX) < radius && Math.abs((long) z - centerZ) < radius;
    }

    public static boolean bypass(@Nullable Player player) {
        if (!(player instanceof ServerPlayer actor)) return false;
        boolean fake = actor instanceof FakePlayer;
        boolean op = !fake && actor.server.getPlayerList().isOp(actor.getGameProfile());
        return bypass(fake, op, !fake && !op && IslandAccess.has(actor, BYPASS));
    }

    static boolean bypass(boolean fake, boolean op, boolean permission) {
        return !fake && (op || permission);
    }

    public static boolean denyBlockUse(boolean bypass, boolean listed) {
        return SpawnProtectionConfig.blockBlockUse && !bypass && !listed;
    }

    public static boolean denyItemUse(boolean bypass, boolean listed) {
        return SpawnProtectionConfig.blockItemUse && !bypass && !listed;
    }

    public static boolean naturalSpawn(MobSpawnType type) {
        return switch (type) {
            case NATURAL, CHUNK_GENERATION, PATROL, REINFORCEMENT, JOCKEY, EVENT, STRUCTURE -> true;
            default -> false;
        };
    }
}
