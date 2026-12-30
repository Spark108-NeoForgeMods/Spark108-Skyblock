package ru.spark108.skyblock.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ru.spark108.skyblock.config.common.SpawnConfig;
import ru.spark108.skyblock.config.common.WorldConfig;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.protection.IslandBounds;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.function.Function;
import java.util.function.ToIntFunction;

final class IslandSpawn {
    private IslandSpawn() {}

    record Destination(Vec3 position, int yaw) {}

    static IslandBounds bounds(ServerLevel level, Team team) {
        if (team.isSpawn()) return new IslandBounds(0, 0, IslandBounds.UNLIMITED);
        if (IslandAccess.isIsland(level.dimension().location())) return IslandAccess.bounds(team);
        // A shared world has no team-specific dimension to prevent setting home on another island.
        BlockPos center = team.getIsland().getCenter();
        return new IslandBounds(center.getX(), center.getZ(), WorldConfig.islandDistance / 2);
    }

    @Nullable
    static Destination destination(ServerLevel level, Team team) {
        var home = team.getSpawnPoint();
        if (team.isSpawn() && team.getPossibleSpawns().size() > 1) {
            // Only the server lobby retains the template's multiple arrival points.
            var lobby = new ArrayList<>(team.getPossibleSpawns());
            Collections.shuffle(lobby);
            for (var point : lobby) {
                Vec3 target = safePosition(level, point.pos());
                if (target != null) return new Destination(target, point.direction().getYRot());
            }
        }
        BlockPos origin = bounds(level, team).contains(home.pos()) ? home.pos() : team.getIsland().getCenter();
        Vec3 target = nearby(level, team, origin);
        return target == null ? null : new Destination(target, home.direction().getYRot());
    }

    @Nullable
    static Vec3 nearby(ServerLevel level, Team team, BlockPos origin) {
        Vec3 exact = safePosition(level, origin);
        if (exact != null) return exact;
        return nearest(origin, SpawnConfig.radiusToFindValidSpawn, bounds(level, team),
                pos -> {
                    if (!level.getWorldBorder().isWithinBounds(pos)) return Integer.MIN_VALUE;
                    // Inspect saved columns without generating full chunks for empty parts of a void island.
                    var chunk = level.getChunk(SectionPos.blockToSectionCoord(pos.getX()),
                            SectionPos.blockToSectionCoord(pos.getZ()), ChunkStatus.EMPTY);
                    if (!chunk.getPersistedStatus().isOrAfter(ChunkStatus.FULL)) return Integer.MIN_VALUE;
                    int floor = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ());
                    return floor < level.getMinBuildHeight() ? Integer.MIN_VALUE : floor + 1;
                }, pos -> safePosition(level, pos));
    }

    /** Search columns outwards, keeping the closest usable floor and preferring a level landing on ties. */
    @Nullable
    static Vec3 nearest(BlockPos origin, int radius, IslandBounds bounds, ToIntFunction<BlockPos> top,
                        Function<BlockPos, Vec3> check) {
        Vec3 best = null;
        double closest = (double) radius * radius;
        int vertical = Integer.MAX_VALUE;
        for (BlockPos column : BlockPos.withinManhattan(origin, radius, 0, radius)) {
            double step = column.distManhattan(origin);
            if (step * step > 2 * closest) break;
            double horizontal = column.distSqr(origin);
            if (horizontal > closest || !bounds.contains(column)) continue;
            int highest = top.applyAsInt(column);
            if (highest < origin.getY() - radius) continue;
            for (int dy = 0; horizontal + (double) dy * dy <= closest; dy++) {
                double distance = horizontal + (double) dy * dy;
                if (distance == closest && dy >= vertical) break;
                Vec3 target = column.getY() - dy <= highest ? check.apply(column.below(dy)) : null;
                if (target == null && dy > 0 && column.getY() + dy <= highest) {
                    target = check.apply(column.above(dy));
                }
                if (target != null) {
                    best = target;
                    closest = distance;
                    vertical = dy;
                    break;
                }
            }
        }
        return best;
    }

    @Nullable
    static Vec3 safePosition(ServerLevel level, BlockPos pos) {
        if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)) return null;
        // Vanilla's standing-player collision test also handles glass, stairs and half slabs.
        Vec3 feet = DismountHelper.findSafeDismountLocation(EntityType.PLAYER, level, pos, true);
        if (feet == null) return null;
        AABB player = EntityType.PLAYER.getDimensions().makeBoundingBox(feet);
        if (player.maxY > level.getMaxBuildHeight() || level.noBlockCollision(null, player.move(0, -1.0E-5, 0))) {
            return null;
        }
        for (BlockPos cell : BlockPos.betweenClosed(pos, BlockPos.containing(feet.x, player.maxY - 1.0E-5, feet.z))) {
            var block = level.getBlockState(cell);
            if (!block.getFluidState().isEmpty() || EntityType.PLAYER.isBlockDangerous(block)
                    || block.is(Blocks.NETHER_PORTAL) || block.is(Blocks.END_PORTAL) || block.is(Blocks.END_GATEWAY)) {
                return null;
            }
        }
        return feet;
    }
}
