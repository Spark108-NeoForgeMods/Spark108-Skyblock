package ru.spark108.skyblock.util;

import com.google.gson.JsonArray;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.compat.infiniverse.InfiniverseCompat;
import ru.spark108.skyblock.config.SpawnSettings;
import ru.spark108.skyblock.config.common.*;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.events.SkyblockHooks;
import ru.spark108.skyblock.events.SkyblockManageTeamEvent;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.registration.ModBlockTags;
import ru.spark108.skyblock.world.chunkgenerators.SkyblockEndChunkGenerator;
import ru.spark108.skyblock.world.chunkgenerators.SkyblockNoiseBasedChunkGenerator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Set;

public class WorldUtil {

    public static void teleportToIsland(ServerPlayer player, Team team) {
        Component failure = tryTeleportToIsland(player, team);
        if (failure != null) player.sendSystemMessage(failure);
    }

    /** Return a failure before consuming a teleport cooldown when there is no safe destination. */
    @Nullable
    public static Component tryTeleportToIsland(ServerPlayer player, Team team) {
        MinecraftServer server = player.serverLevel().getServer();

        if (WorldConfig.leaveToOverworld && team.isSpawn()) {
            Team playersTeam = SkyblockSavedData.get(player.serverLevel()).getTeamFromPlayer(player);
            if (playersTeam == null || playersTeam.isSpawn()) {
                ServerLevel overworld = server.overworld();
                BlockPos worldSpawn = overworld.getSharedSpawnPos();
                Vec3 target = IslandSpawn.nearby(overworld, team, worldSpawn);
                if (target != null) {
                    player.teleportTo(overworld, target.x, target.y, target.z, 0, 0);
                    return player.serverLevel() == overworld ? null : SkyComponents.DENIED_TELEPORT_TO_SPAWN;
                }
            }
        }

        ServerLevel level = team.getLevel();
        if (level == null) {
            SkyblockSavedData.get(server.overworld()).restoreTeamDimensions(team);
            level = team.getLevel();
        }
        if (level == null) {
            SkyBlock.getLogger().error("Team dimension {} is unavailable", team.getTeamLevelKey().location());
            return SkyComponents.ERROR_TEAM_NOT_EXIST;
        }

        var spawn = IslandSpawn.destination(level, team);
        if (spawn == null) return Component.translatable("spark108_skyblock.command.error.spawn_missing");
        Vec3 target = spawn.position();
        player.teleportTo(level, target.x, target.y, target.z, spawn.yaw(), 0);
        if (player.serverLevel() != level) return Component.translatable("screen.spark108_skyblock.gui.text.teleport_cancelled");

        if (team.hasPlayer(player) && (player.getRespawnPosition() == null || player.isRespawnForced())) {
            player.setRespawnPosition(level.dimension(), BlockPos.containing(target), spawn.yaw(), true, false);
        }

        if (PermissionsConfig.Teleports.negateFallDamage) {
            player.fallDistance = 0;
        }
        return null;
    }

    /** The client selects a team, never coordinates or a facing direction. */
    @Nullable
    public static Component updateIslandSpawn(ServerPlayer player, Team team) {
        if (team.isSpawn() || !PermissionBridge.canManage(player, team, PermissionBridge.Node.EDIT_SPAWNS)) {
            return SkyComponents.DISABLED_MODIFY_SPAWNS;
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition().immutable();
        if (team.getLevel() != level || !IslandSpawn.bounds(level, team).contains(pos)) {
            return Component.translatable("spark108_skyblock.command.error.spawn_world");
        }
        Vec3 landing = IslandSpawn.safePosition(level, pos);
        if (landing == null || Math.abs(landing.y - player.getY()) > 1.0E-4) {
            return Component.translatable("spark108_skyblock.command.error.spawn_unsafe");
        }
        Direction direction = player.getDirection();
        if (SkyblockHooks.onAddSpawn(player, team, pos, direction).getLeft() == SkyblockManageTeamEvent.Result.DENY) {
            return SkyComponents.DENIED_CREATE_SPAWN;
        }
        team.setPossibleSpawns(Set.of(new TemplatesConfig.Spawn(pos, SpawnDirection.fromDirection(direction))));
        return null;
    }

    public static boolean isSkyblock(Level level) {
        if (!(level instanceof ServerLevel)) return false;
        if (PermissionsConfig.forceSkyblockCheck) return true;

        MinecraftServer server = ((ServerLevel) level).getServer();

        if (DimensionsConfig.Overworld.isCustom) {
            return server.overworld().getChunkSource().getGenerator() instanceof SkyblockNoiseBasedChunkGenerator;
        }

        if (DimensionsConfig.Nether.isCustom) {
            ServerLevel nether = server.getLevel(Level.NETHER);
            return nether != null && nether.getChunkSource().getGenerator() instanceof SkyblockNoiseBasedChunkGenerator;
        }

        if (DimensionsConfig.End.isCustom) {
            ServerLevel end = server.getLevel(Level.END);
            return end != null && end.getChunkSource().getGenerator() instanceof SkyblockEndChunkGenerator;
        }

        return false;
    }

    // Check for spawn level is using Infiniverse
    public static boolean isSpawnDimension(Level level) {
        ResourceKey<Level> dimension = level.dimension();

        return dimension == SpawnConfig.spawnDimension || dimension == Team.SPAWN_LEVEL_KEY;
    }

    // The dimension a team dimension is a copy of, every other dimension is its own original.
    public static ResourceKey<Level> resolveOriginalDimension(ResourceKey<Level> dimension) {
        ResourceLocation location = dimension.location();
        if (!location.getNamespace().equals(SkyBlock.getInstance().modid)) {
            return dimension;
        }

        // the spawn island is a copy of the configured spawn dimension, just like the main dimension of a team
        if (dimension == Team.SPAWN_LEVEL_KEY) {
            return SpawnConfig.spawnDimension;
        }

        String path = location.getPath();

        if (path.endsWith("_overworld")) {
            return Level.OVERWORLD;
        }

        if (path.endsWith("_nether")) {
            return Level.NETHER;
        }

        if (path.endsWith("_main")) {
            return SpawnConfig.spawnDimension;
        }

        return dimension;
    }

    // Vanilla only allows portals in the overworld and the nether. A team dimension is never one of them, so the
    // dimensions replacing them for a team have to be allowed as well. Dimensions based on a custom spawn dimension
    // are not, as the dimension they are a copy of would not allow portals either.
    public static boolean isTeamPortalDimension(Level level) {
        if (!InfiniverseCompat.useInfiniverse()) {
            return false;
        }

        if (!level.dimension().location().getNamespace().equals(SkyBlock.getInstance().modid)) {
            return false;
        }

        ResourceKey<Level> original = WorldUtil.resolveOriginalDimension(level.dimension());

        return original == Level.OVERWORLD || original == Level.NETHER;
    }

    public static boolean isNetherDimension(Level level) {
        return WorldUtil.resolveOriginalDimension(level.dimension()) == Level.NETHER;
    }

    // Portals always lead to the vanilla dimensions. If the player belongs to a team, they have to lead to the
    // dimensions of that team instead. Dimensions a team does not have are left shared with everyone.
    public static ResourceKey<Level> resolvePortalDestination(Entity entity, Level currentLevel, ResourceKey<Level> destination) {
        if (!InfiniverseCompat.useInfiniverse() || (destination != Level.OVERWORLD && destination != Level.NETHER)) {
            return destination;
        }

        ResourceKey<Level> requestedDestination = WorldUtil.isNetherDimension(currentLevel) ? Level.OVERWORLD : Level.NETHER;

        return WorldUtil.resolveTeamDimension(entity, requestedDestination);
    }

    // Use this whenever the requested destination can be trusted, resolvePortalDestination has to find it out first
    public static ResourceKey<Level> resolveTeamDimension(Entity entity, ResourceKey<Level> destination) {
        if (!InfiniverseCompat.useInfiniverse() || (destination != Level.OVERWORLD && destination != Level.NETHER)) {
            return destination;
        }

        if (!(entity.level() instanceof ServerLevel serverLevel)) {
            return destination;
        }

        MinecraftServer server = serverLevel.getServer();
        SkyblockSavedData data = SkyblockSavedData.get(server.overworld());
        Team team = data.getTeamFromPlayer(entity.getUUID());
        if (team == null) {
            Team spawn = data.getSpawn();
            if (!spawn.getPlayers().contains(entity.getUUID())) {
                return destination;
            }

            team = spawn;
        }

        boolean toOverworld = destination == Level.OVERWORLD;
        ResourceKey<Level> teamLevelKey = toOverworld
                ? team.getTeamOverworldLevelKey()
                : team.getTeamNetherLevelKey();

        if (server.getLevel(teamLevelKey) != null) {
            return teamLevelKey;
        }

        // the spawn team has no own overworld, so the island itself is the way back
        if (toOverworld && server.getLevel(team.getTeamLevelKey()) != null) {
            return team.getTeamLevelKey();
        }

        return destination;
    }

    public static void checkSkyblock(CommandSourceStack source) throws CommandSyntaxException {
        if (!isSkyblock(source.getServer().overworld())) {
            throw new SimpleCommandExceptionType(SkyComponents.NO_SKYBLOCK).create();
        }
    }

    public static ServerLevel getConfiguredLevel(MinecraftServer server) {
        ResourceLocation location = SpawnConfig.spawnDimension.location();
        ResourceKey<Level> worldKey = ResourceKey.create(Registries.DIMENSION, location);
        ServerLevel configLevel = server.getLevel(worldKey);

        if (configLevel == null) {
            SkyBlock.getLogger().warn("Configured dimension for spawn does not exist: {}", location);
        }

        return configLevel != null ? configLevel : server.overworld();
    }

    public static boolean isValidSpawn(Level level, BlockPos pos) {
        return WorldUtil.isValidSpawn(level, pos, level.getMinBuildHeight(), level.getMaxBuildHeight());
    }

    public static boolean isValidSpawn(Level level, BlockPos pos, int bottom, int top) {
        return pos.getY() >= bottom
                && pos.getY() <= top
                && (level.getBlockState(pos.below()).canOcclude() || level.getBlockState(pos.below()).is(ModBlockTags.ADDITIONAL_VALID_SPAWN))
                && !level.getBlockState(pos).canOcclude()
                && !level.getBlockState(pos.above()).canOcclude();
    }

    public static int calcSpawnHeight(Level level, int x, int z) {
        int top = SpawnConfig.Height.range.top();
        int bottom = SpawnConfig.Height.range.bottom();

        int height = switch (SpawnConfig.Height.heightCalculationType) {
            case RANGE_TOP, RANGE_BOTTOM -> {
                BlockPos.MutableBlockPos spawn = new BlockPos.MutableBlockPos(x, top, z);
                while (!WorldUtil.isValidSpawn(level, spawn, bottom, top)) {
                    if (spawn.getY() <= level.getMinBuildHeight()) {
                        if (SpawnConfig.Height.heightCalculationType == SpawnSettings.Type.RANGE_TOP) {
                            spawn.setY(top);
                        } else {
                            spawn.setY(bottom);
                        }
                        break;
                    }

                    spawn.move(Direction.DOWN, 1);
                }
                yield spawn.getY() + SpawnConfig.Height.offset;
            }
            case SET -> bottom;
        };

        return Math.max(level.getMinBuildHeight(), height);
    }

    public static CompoundTag blockPosToTag(BlockPos pos) {
        CompoundTag posTag = new CompoundTag();
        posTag.putInt("posX", pos.getX());
        posTag.putInt("posY", pos.getY());
        posTag.putInt("posZ", pos.getZ());

        return posTag;
    }

    public static BlockPos blockPosFromTag(CompoundTag posTag) {
        return new BlockPos(
                posTag.getInt("posX"),
                posTag.getInt("posY"),
                posTag.getInt("posZ")
        );
    }

    public static BlockPos blockPosFromJsonArray(JsonArray json) {
        if (json.size() != 3) throw new IllegalStateException("Invalid BlockPos: " + json);
        return new BlockPos(
                json.get(0).getAsInt(),
                json.get(1).getAsInt(),
                json.get(2).getAsInt()
        );
    }

    public static JsonArray blockPosToJsonArray(BlockPos pos) {
        JsonArray array = new JsonArray();
        array.add(pos.getX());
        array.add(pos.getY());
        array.add(pos.getZ());
        return array;
    }

    public static Climate.ParameterPoint pointFor(ResourceKey<Biome> key) {
        long seed = key.location().toString().hashCode();
        seed ^= (seed >>> 33);
        seed *= 0xff51afd7ed558ccdL;
        seed ^= (seed >>> 33);
        seed *= 0xc4ceb9fe1a85ec53L;
        seed ^= (seed >>> 33);

        RandomSource r = RandomSource.create(seed);

        // climate params are generally in [-2, 2], offset in [0, 1]
        float t = r.nextFloat() * 4f - 2f;
        float h = r.nextFloat() * 4f - 2f;
        float c = r.nextFloat() * 4f - 2f;
        float e = r.nextFloat() * 4f - 2f;
        float d = r.nextFloat() * 4f - 2f;
        float w = r.nextFloat() * 4f - 2f;
        float o = r.nextFloat();

        return Climate.parameters(t, h, c, e, d, w, o);
    }

    public enum SpawnDirection {
        NORTH(180),
        EAST(270),
        SOUTH(0),
        WEST(90);

        private final int yRot;

        SpawnDirection(int yaw) {
            this.yRot = yaw;
        }

        public static SpawnDirection fromDirection(Direction direction) {
            return switch (direction) {
                case NORTH -> NORTH;
                case EAST -> EAST;
                case WEST -> WEST;
                default -> SOUTH;
            };
        }

        public int getYRot() {
            return this.yRot;
        }
    }
}
