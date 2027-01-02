package ru.spark108.skyblock.protection;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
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
    private record Wall(ResourceKey<Level> dimension, IslandBounds bounds) {}
    private static final Map<UUID, Wall> SENT = new HashMap<>();
    private static final Map<UUID, Integer> RETRY = new HashMap<>();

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

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (server.getTickCount() % 100 != 0 || !WorldUtil.isSkyblock(server.overworld())) return;
        for (var level : server.getAllLevels()) {
            if (IslandAccess.team(level) != null) IslandForcing.prune(level, false);
        }
        var data = SkyblockSavedData.get(server.overworld());
        for (Team team : data.getTeams()) {
            if (team.isSpawn()) continue;
            if (team.policy().recalculate(System.currentTimeMillis())) team.updateLastChanged();
            if (team.policy().owner() != null && (server.getPlayerList().getPlayer(team.policy().owner()) != null
                    || server.getTickCount() % 1200 == 0 && server.getLevel(team.getTeamLevelKey()) != null)) {
                IslandAccess.refresh(server, team);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        Team team = IslandAccess.team(player.serverLevel());
        if (team == null || IslandAccess.bypass(player)) {
            reset(player);
            return;
        }

        if (player.tickCount < RETRY.getOrDefault(player.getUUID(), 0)) return;
        if (ProtectionConfig.enabled && !IslandAccess.canVisit(player, team)) {
            eject(player);
            return;
        }
        if (ProtectionConfig.enabled && !team.hasPlayer(player) && !team.policy().enabled("guest_flight")
                && !player.isCreative() && !player.isSpectator() && player.getAbilities().flying) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }

        IslandBounds travel = IslandAccess.travel(team);
        if (travel.limited() && BorderConfig.borderMode == BorderConfig.Mode.HARD_BORDER) {
            send(player, travel);
        } else {
            reset(player);
        }
        if (travel.limited() && BorderConfig.borderMode != BorderConfig.Mode.BUILD_ONLY
                && !travel.contains(player.getX(), player.getZ())) {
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
        if (player.tickCount % 20 == 0) {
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
        reset(player);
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
        Wall wall = new Wall(player.level().dimension(), bounds);
        if (wall.equals(SENT.get(player.getUUID()))) return;
        // Never mutate the shared server world border. Each client receives only its own island wall.
        WorldBorder border = new WorldBorder();
        border.setCenter(bounds.x(), bounds.z());
        border.setSize(2.0 * bounds.radius());
        border.setWarningBlocks(BorderConfig.warningDistance);
        player.connection.send(new ClientboundInitializeBorderPacket(border));
        SENT.put(player.getUUID(), wall);
    }

    private static void reset(ServerPlayer player) {
        if (SENT.remove(player.getUUID()) != null) {
            player.connection.send(new ClientboundInitializeBorderPacket(player.serverLevel().getWorldBorder()));
        }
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
        IslandAccess.clear();
        SpawnProtection.clear();
        if (ModList.get().isLoaded("luckperms")) IslandLuckPerms.clear();
    }
}
