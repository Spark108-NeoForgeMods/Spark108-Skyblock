package ru.spark108.skyblock.protection;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.config.common.BorderConfig;
import ru.spark108.skyblock.config.common.ProtectionConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.util.WorldUtil;

import java.util.*;

@EventBusSubscriber(modid = SkyBlock.MOD_ID)
public final class IslandBorders {
    private record Wall(ResourceKey<Level> dimension, IslandBounds bounds, int warningDistance) {}
    private static final Map<UUID, Wall> SENT = new HashMap<>();
    private static final Map<UUID, Integer> RETRY = new HashMap<>();
    private static int lastMax, lastSpawn, lastDefault;

    private IslandBorders() {}

    @SubscribeEvent
    public static void onTravel(EntityTravelToDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !ProtectionConfig.enabled) return;
        var id = event.getDimension().location();
        if (!IslandAccess.isIsland(id)) return;
        Team team = IslandAccess.team(player.serverLevel().getServer(), id);
        if (team == null || !IslandAccess.canVisit(player, team)) {
            event.setCanceled(true);
            player.displayClientMessage(Component.literal("Посещение острова запрещено"), true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void start(ServerStartedEvent event) {
        updateWorlds(event.getServer());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Pre event) {
        updateWorlds(event.getServer());
    }

    private static void updateWorlds(MinecraftServer server) {
        if (!WorldUtil.isSkyblock(server.overworld())) return;
        var data = SkyblockSavedData.get(server.overworld());
        boolean changed = lastMax != BorderConfig.maxRadius || lastDefault != BorderConfig.defaultRadius;
        if (changed || lastSpawn != BorderConfig.spawnRadius) SENT.clear();
        lastMax = BorderConfig.maxRadius;
        lastSpawn = BorderConfig.spawnRadius;
        lastDefault = BorderConfig.defaultRadius;
        boolean periodic = server.getTickCount() % 100 == 0;
        if (changed || periodic) refreshTeams(server, data, periodic);

        // Vanilla broadcasts overworld changes to every client and copies them into other levels.
        // Apply it first, then restore the independent centers and sizes of all other dimensions.
        if (applyWorld(server.overworld(), data)) SENT.clear();
        for (var level : server.getAllLevels()) {
            if (level != server.overworld()) applyWorld(level, data);
            if (periodic && IslandAccess.isIsland(level.dimension().location())) IslandForcing.prune(level, false);
        }
    }

    private static boolean applyWorld(ServerLevel level, SkyblockSavedData data) {
        if (WorldLimits.shared(level, data)) {
            // Undo overworld delegation when the shared island grid lives in another dimension.
            return WorldLimits.apply(level.getWorldBorder(), new IslandBounds(0, 0, IslandBounds.MAX_RADIUS), 1.0);
        }
        UUID id = IslandAccess.islandId(level.dimension().location());
        var bounds = WorldLimits.bounds(level, data, id == null ? null : data.getTeam(id));
        return WorldLimits.apply(level.getWorldBorder(), bounds, level.dimensionType().coordinateScale());
    }

    private static void refreshTeams(MinecraftServer server, SkyblockSavedData data, boolean periodic) {
        boolean changed = false;
        long now = System.currentTimeMillis();
        for (Team team : data.getTeams()) {
            if (team.isSpawn()) continue;
            changed |= team.policy().recalculate(now);
            if (periodic && team.policy().owner() != null && (server.getPlayerList().getPlayer(team.policy().owner()) != null
                    || server.getTickCount() % 1200 == 0 && server.getLevel(team.getTeamLevelKey()) != null)) {
                IslandAccess.refresh(server, team);
            }
        }
        if (changed) data.setDirty();
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        ServerLevel level = player.serverLevel();
        if (!WorldUtil.isSkyblock(level)) return;
        if (player.tickCount < RETRY.getOrDefault(player.getUUID(), 0)) return;
        var data = SkyblockSavedData.get(level);
        Team team = IslandAccess.team(level);
        boolean personal = team != null && !IslandAccess.bypass(player);
        if (personal && ProtectionConfig.enabled && !IslandAccess.canVisit(player, team)) {
            eject(player);
            return;
        }
        if (personal && ProtectionConfig.enabled && !team.hasPlayer(player) && !team.policy().enabled("guest_flight")
                && !player.isCreative() && !player.isSpectator() && player.getAbilities().flying) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }

        IslandBounds world;
        if (WorldLimits.shared(level, data)) {
            Wall last = SENT.get(player.getUUID());
            world = last != null && last.dimension().equals(level.dimension()) && last.bounds().contains(player.getX(), player.getZ())
                    ? last.bounds() : WorldLimits.sharedBounds(data, player.getX(), player.getZ());
        } else {
            world = WorldLimits.bounds(level, data, team);
        }
        IslandBounds travel = personal && BorderConfig.borderMode != BorderConfig.Mode.BUILD_ONLY
                ? IslandAccess.travel(team) : world;
        send(player, BorderConfig.borderMode == BorderConfig.Mode.HARD_BORDER ? travel : world);
        if (!travel.contains(player.getX(), player.getZ())) {
            if (team == null) {
                eject(player);
                return;
            }
            // Return to a checked island spawn rather than pushing a player into a solid wall.
            player.stopRiding();
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
            if (WorldUtil.tryTeleportToIsland(player, team) != null) {
                eject(player);
                return;
            }
            player.connection.resetPosition();
            player.displayClientMessage(Component.literal("Вы достигли границы острова"), true);
        }
        if (personal && player.tickCount % 20 == 0) {
            var bounds = IslandAccess.bounds(team);
            if (!bounds.limited()) return;
            double distance = bounds.distance(player.getX(), player.getZ());
            if (distance < 0 && team.policy().graceUntil() > System.currentTimeMillis()) {
                player.displayClientMessage(Component.literal("За новой границей можно только разобрать постройки"), true);
            } else if (distance <= BorderConfig.warningDistance && distance >= 0) {
                player.displayClientMessage(Component.literal("До границы острова " + (int)Math.ceil(distance) + " бл."), true);
            }
        }
    }

    public static void eject(ServerPlayer player) {
        if (player.tickCount < RETRY.getOrDefault(player.getUUID(), 0)) return;
        SENT.remove(player.getUUID());
        player.stopRiding();
        player.resetFallDistance();
        player.setDeltaMovement(Vec3.ZERO);
        var data = SkyblockSavedData.get(player.serverLevel());
        var error = WorldUtil.tryTeleportToIsland(player, data.getSpawn());
        if (error != null) {
            var home = data.getTeamFromPlayer(player);
            if (home == null || home == IslandAccess.team(player.serverLevel())
                    || WorldUtil.tryTeleportToIsland(player, home) != null) {
                RETRY.put(player.getUUID(), player.tickCount + 100);
                player.sendSystemMessage(error);
                return;
            }
        }
        RETRY.remove(player.getUUID());
        player.connection.resetPosition();
    }

    private static void send(ServerPlayer player, IslandBounds bounds) {
        Wall wall = new Wall(player.level().dimension(), bounds, BorderConfig.warningDistance);
        if (wall.equals(SENT.get(player.getUUID()))) return;
        player.connection.send(WorldLimits.packet(bounds, player.level().dimensionType().coordinateScale(),
                player.serverLevel().getWorldBorder().getAbsoluteMaxSize()));
        SENT.put(player.getUUID(), wall);
    }

    @SubscribeEvent
    public static void changedLevel(PlayerEvent.PlayerChangedDimensionEvent event) {
        SENT.remove(event.getEntity().getUUID());
        RETRY.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        SENT.remove(event.getEntity().getUUID());
        RETRY.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        SENT.remove(event.getEntity().getUUID());
        RETRY.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        SENT.clear();
        RETRY.clear();
        lastMax = lastSpawn = lastDefault = 0;
        IslandAccess.clear();
        SpawnProtection.clear();
        if (ModList.get().isLoaded("luckperms")) IslandLuckPerms.clear();
    }
}
