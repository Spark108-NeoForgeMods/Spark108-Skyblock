package ru.spark108.skyblock.protection;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.border.WorldBorder;
import ru.spark108.skyblock.config.common.BorderConfig;
import ru.spark108.skyblock.config.common.WorldConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;

import javax.annotation.Nullable;

/** Physical Minecraft borders. Smaller per-player travel limits are handled by IslandBorders. */
public final class WorldLimits {
    private WorldLimits() {}

    public static IslandBounds around(Team team) {
        BlockPos center = team.getIsland().getCenter();
        return new IslandBounds(center.getX(), center.getZ(),
                team.isSpawn() ? BorderConfig.spawnRadius : BorderConfig.maxRadius);
    }

    static boolean shared(ServerLevel level, SkyblockSavedData data) {
        return !data.hasSeparateIslandWorlds() && level == data.getLevel();
    }

    // Legacy maps have islands thousands of blocks apart. A single physical wall would cut them off.
    public static IslandBounds sharedBounds(Team team) {
        var world = around(team);
        return new IslandBounds(world.x(), world.z(), Math.min(world.radius(), WorldConfig.islandDistance / 2));
    }

    static IslandBounds sharedBounds(SkyblockSavedData data, double x, double z) {
        for (Team team : data.getTeams()) {
            IslandBounds bounds = sharedBounds(team);
            if (bounds.contains(x, z)) return bounds;
        }
        return data.getSpawnOption().map(WorldLimits::sharedBounds).orElseGet(() -> new IslandBounds(0, 0, BorderConfig.spawnRadius));
    }

    static IslandBounds bounds(ServerLevel level, SkyblockSavedData data, @Nullable Team island) {
        if (island != null) return around(island);
        if (level.dimension().equals(Team.SPAWN_LEVEL_KEY)) {
            return data.getSpawnOption().map(WorldLimits::around).orElseGet(() -> new IslandBounds(0, 0, BorderConfig.spawnRadius));
        }
        return new IslandBounds(0, 0, BorderConfig.maxRadius);
    }

    static boolean apply(WorldBorder border, IslandBounds bounds, double scale) {
        boolean changed = false;
        // Level divides the stored center by the dimension scale, but uses the diameter as-is.
        if (border.getCenterX() != bounds.x() || border.getCenterZ() != bounds.z()) {
            border.setCenter(bounds.x() * scale, bounds.z() * scale);
            changed = true;
        }
        double diameter = 2.0 * bounds.radius();
        if (border.getSize() != diameter || border.getLerpRemainingTime() > 0) {
            border.setSize(diameter);
            changed = true;
        }
        if (border.getWarningBlocks() != BorderConfig.warningDistance) {
            border.setWarningBlocks(BorderConfig.warningDistance);
            changed = true;
        }
        return changed;
    }

    static ClientboundInitializeBorderPacket packet(IslandBounds bounds, double scale, int absoluteMaxSize) {
        // The receiving Level divides the wire center by the dimension scale.
        WorldBorder wire = new WorldBorder();
        wire.setCenter(bounds.x() * scale, bounds.z() * scale);
        wire.setSize(2.0 * bounds.radius());
        wire.setWarningBlocks(BorderConfig.warningDistance);
        wire.setAbsoluteMaxSize(absoluteMaxSize);
        return new ClientboundInitializeBorderPacket(wire);
    }
}
