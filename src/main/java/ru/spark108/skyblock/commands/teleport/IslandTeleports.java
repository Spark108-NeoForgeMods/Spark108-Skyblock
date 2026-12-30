package ru.spark108.skyblock.commands.teleport;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.compat.infiniverse.InfiniverseCompat;
import ru.spark108.skyblock.config.common.PermissionsConfig.Teleports;
import ru.spark108.skyblock.data.SafeIslandDeletion;
import ru.spark108.skyblock.data.SkyMeta;
import ru.spark108.skyblock.data.SkyMeta.TeleportType;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.events.SkyblockHooks;
import ru.spark108.skyblock.events.SkyblockTeleportEvent;
import ru.spark108.skyblock.gui.network.handler.SyncTeleportTimes;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.permissions.PermissionManager.Permission;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.protection.TeleportTiming;
import ru.spark108.skyblock.util.RandomUtility;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.util.WorldUtil;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Only voluntary home, spawn and visit requests pass through the timers. */
@EventBusSubscriber(modid = SkyBlock.MOD_ID)
public final class IslandTeleports {
    private static final Map<UUID, Pending> QUEUE = new HashMap<>();
    private static final Map<UUID, SyncTeleportTimes.Message> SENT = new HashMap<>();

    private IslandTeleports() {}

    private record Pending(UUID team, TeleportType type, boolean menu, long due) {}

    public record Result(boolean accepted, Component message) {
        static Result reject(Component message) {
            return new Result(false, message);
        }
    }

    static int command(CommandSourceStack source, ServerPlayer player, Team team, TeleportType type) {
        Result result = request(player, team.getId(), type, false);
        if (!result.accepted) {
            source.sendFailure(result.message);
            return 0;
        }
        source.sendSuccess(result::message, false);
        return 1;
    }

    public static Result request(ServerPlayer player, UUID team, TeleportType type, boolean menu) {
        Pending pending = QUEUE.get(player.getUUID());
        long now = player.server.overworld().getGameTime();
        if (pending != null) {
            if (!IslandAccess.administrator(player)) return Result.reject(countdown(pending.due - now));
            QUEUE.remove(player.getUUID());
        }
        var timing = TeleportTiming.forPlayer(player, type);
        var request = new Pending(team, type, menu, now + timing.delayTicks());
        Result result = process(player, request, timing, now);
        sync(player);
        return result;
    }

    // Repeat authorization after waiting. Islands can be deleted, transferred or closed during the delay.
    private static Result process(ServerPlayer player, Pending request, TeleportTiming timing, long now) {
        var data = SkyblockSavedData.get(player.level());
        if (!player.isAlive() || player.isRemoved()) return Result.reject(ComponentBuilder.text("teleport_cancelled"));
        if (SafeIslandDeletion.isPending(request.team)) return Result.reject(ComponentBuilder.text("delete_pending"));
        Team team = data.getTeam(request.team);
        if (team == null) return Result.reject(SkyComponents.ERROR_TEAM_NOT_EXIST);
        var error = validate(player, team, data, request);
        if (error != null) return Result.reject(error);

        SkyMeta meta = data.getOrCreateMetaInfo(player);
        long until = deadline(meta.lastTeleport(), timing.cooldownTicks());
        if (until > now) return Result.reject(SkyComponents.ERROR_COOLDOWN.apply(RandomUtility.formattedCooldown(until - now)));
        // Preserve the command API's explicit ALLOW override without making a denied command wait.
        boolean permitted = request.menu || IslandAccess.administrator(player)
                || PermissionManager.INSTANCE.hasPermission(player, permission(request.type));
        if (request.due > now && permitted) return enqueue(player, request, now);
        var decision = switch (request.type) {
            case SPAWN -> SkyblockHooks.onTeleportToSpawn(player, team);
            case HOME -> SkyblockHooks.onTeleportHome(player, team);
            case VISIT -> SkyblockHooks.onTeleportToVisit(player, team);
        };
        if (decision == SkyblockTeleportEvent.Result.DENY) {
            return Result.reject(switch (request.type) {
                case SPAWN -> SkyComponents.DENIED_TELEPORT_TO_SPAWN;
                case HOME -> SkyComponents.DENIED_TELEPORT_HOME;
                case VISIT -> SkyComponents.DENIED_VISIT_TEAM;
            });
        }
        if (!permitted && decision == SkyblockTeleportEvent.Result.DEFAULT) return Result.reject(disabled(request.type));
        if (request.due > now) return enqueue(player, request, now);
        error = WorldUtil.tryTeleportToIsland(player, team);
        if (error != null) return Result.reject(error);
        if (!IslandAccess.administrator(player)) meta.setLastTeleport(request.type, now);
        return new Result(true, switch (request.type) {
            case SPAWN -> SkyComponents.SUCCESS_TELEPORT_TO_SPAWN;
            case HOME -> SkyComponents.SUCCESS_TELEPORT_HOME;
            case VISIT -> SkyComponents.SUCCESS_VISIT_TEAM.apply(team.getName());
        });
    }

    private static Result enqueue(ServerPlayer player, Pending request, long now) {
        QUEUE.put(player.getUUID(), request);
        return new Result(true, countdown(request.due - now));
    }

    @Nullable
    private static Component validate(ServerPlayer player, Team team, SkyblockSavedData data, Pending request) {
        if (request.type == TeleportType.HOME && (team.isSpawn() || data.getTeamFromPlayer(player) != team)) {
            return SkyComponents.DISABLED_TELEPORT_HOME;
        }
        if (request.type == TeleportType.SPAWN && !team.isSpawn()) return SkyComponents.DENIED_TELEPORT_TO_SPAWN;
        if (request.type == TeleportType.VISIT) {
            if (team.hasPlayer(player)) return SkyComponents.ERROR_VISIT_OWN_TEAM;
            if (team.isSpawn() || !IslandAccess.canVisit(player, team)) return SkyComponents.DISABLED_VISIT_TEAM;
        }
        if (IslandAccess.administrator(player)) return null;
        if (request.menu) {
            if (!PermissionBridge.has(player, PermissionBridge.Node.OPEN)
                    || !PermissionBridge.INSTANCE.hasPermission(player, permission(request.type))) return disabled(request.type);
            boolean staffVisit = request.type == TeleportType.VISIT
                    && IslandAccess.has(player, "ru.spark108.skyblockgui.moderator.visit");
            if (!staffVisit && !PermissionBridge.INSTANCE.hasPermission(player, Permission.TELEPORT_ACROSS_DIMENSIONS)
                    && player.level() != team.getLevel()) return SkyComponents.ERROR_TELEPORT_ACROSS_DIMENSIONS;
        } else if (!InfiniverseCompat.useInfiniverse()
                && !PermissionManager.INSTANCE.hasPermission(player, Permission.TELEPORT_ACROSS_DIMENSIONS)
                && player.level() != data.getLevel()) return SkyComponents.ERROR_TELEPORT_ACROSS_DIMENSIONS;
        if (!Teleports.teleportationDimensions.test(player.level().dimension().location())) {
            return SkyComponents.ERROR_TELEPORTATION_NOT_ALLOWED_DIMENSION;
        }
        if (Teleports.disallowTeleportationDuringFalling && player.fallDistance > 1) return SkyComponents.ERROR_PREVENT_WHILE_FALLING;
        return null;
    }

    private static Permission permission(TeleportType type) {
        return switch (type) {
            case HOME -> Permission.TELEPORT_HOME;
            case SPAWN -> Permission.TELEPORT_TO_SPAWN;
            case VISIT -> Permission.TELEPORT_TO_VISITING_ISLAND;
        };
    }

    private static Component disabled(TeleportType type) {
        return switch (type) {
            case HOME -> SkyComponents.DISABLED_TELEPORT_HOME;
            case SPAWN -> SkyComponents.DISABLED_TELEPORT_SPAWN;
            case VISIT -> SkyComponents.DISABLED_TEAM_VISIT;
        };
    }

    private static Component countdown(long remaining) {
        return ComponentBuilder.text("teleport_wait", Math.max(1L, (remaining + 19L) / 20L));
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        if (QUEUE.isEmpty()) return;
        long now = event.getServer().overworld().getGameTime();
        // A successful transfer fires synchronous dimension-change events.
        for (var entry : Map.copyOf(QUEUE).entrySet()) {
            UUID id = entry.getKey();
            var request = entry.getValue();
            var player = event.getServer().getPlayerList().getPlayer(id);
            if (player == null || !player.isAlive()) {
                QUEUE.remove(id);
                continue;
            }
            if (now < request.due) {
                if ((request.due - now) % 20 == 0) player.displayClientMessage(countdown(request.due - now), true);
                continue;
            }
            if (!QUEUE.remove(id, request)) continue;
            var result = process(player, request, TeleportTiming.forPlayer(player, request.type), now);
            player.sendSystemMessage(result.message);
            sync(player);
        }
    }

    static long deadline(long last, int cooldown) {
        return last <= 0 || cooldown <= 0 ? 0 : last + cooldown;
    }

    public static void sync(ServerPlayer player) {
        var home = TeleportTiming.forPlayer(player, TeleportType.HOME);
        var spawn = TeleportTiming.forPlayer(player, TeleportType.SPAWN);
        var visit = TeleportTiming.forPlayer(player, TeleportType.VISIT);
        long last = SkyblockSavedData.get(player.level()).getOrCreateMetaInfo(player).lastTeleport();
        var pending = QUEUE.get(player.getUUID());
        var message = new SyncTeleportTimes.Message(deadline(last, home.cooldownTicks()),
                deadline(last, spawn.cooldownTicks()), deadline(last, visit.cooldownTicks()),
                pending == null ? 0 : pending.due, home.delayTicks());
        if (!message.equals(SENT.put(player.getUUID(), message))) PacketDistributor.sendToPlayer(player, message);
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && QUEUE.remove(player.getUUID()) != null) {
            player.sendSystemMessage(ComponentBuilder.text("teleport_cancelled"));
            sync(player);
        }
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            QUEUE.remove(player.getUUID());
            sync(player);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        QUEUE.remove(event.getEntity().getUUID());
        SENT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        QUEUE.clear();
        SENT.clear();
    }
}
