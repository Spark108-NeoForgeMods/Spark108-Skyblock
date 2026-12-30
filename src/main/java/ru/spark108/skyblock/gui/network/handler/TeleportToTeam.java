package ru.spark108.skyblock.gui.network.handler;

import ru.spark108.skyblock.config.common.PermissionsConfig;
import ru.spark108.skyblock.data.SkyMeta;
import ru.spark108.skyblock.data.SafeIslandDeletion;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.events.SkyblockHooks;
import ru.spark108.skyblock.events.SkyblockTeleportEvent;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.util.RandomUtility;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.util.WorldUtil;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.network.SkyNetwork;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.LoadingResult;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;

import javax.annotation.Nonnull;
import java.util.UUID;

public class TeleportToTeam extends PacketHandler<TeleportToTeam.Message> {

    public static final CustomPacketPayload.Type<TeleportToTeam.Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("teleport_to_team"));

    public TeleportToTeam() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();
        SkyNetwork network = SkyBlock.getNetwork();
        Level level = player.level();
        SkyblockSavedData data = SkyblockSavedData.get(level);
        if (SafeIslandDeletion.isPending(msg.team)) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text("delete_pending"));
            return;
        }
        Team team = data.getTeam(msg.team);
        if (team == null) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_TEAM_NOT_EXIST);
            return;
        }
        if (msg.teleportType == SkyMeta.TeleportType.HOME && (team.isSpawn() || !team.hasPlayer(player))) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DISABLED_TELEPORT_HOME);
            return;
        }
        if (msg.teleportType == SkyMeta.TeleportType.SPAWN && !team.isSpawn()) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DENIED_TELEPORT_TO_SPAWN);
            return;
        }
        if (msg.teleportType == SkyMeta.TeleportType.VISIT
                && (team.isSpawn() || team.hasPlayer(player) || !PermissionBridge.canVisit(player, team))) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DISABLED_VISIT_TEAM);
            return;
        }

        if (!PermissionBridge.INSTANCE.mayBypassLimitation(player) && !PermissionsConfig.Teleports.teleportationDimensions.test(level.dimension().location())) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_TELEPORTATION_NOT_ALLOWED_DIMENSION);
            return;
        }

        if (!PermissionBridge.INSTANCE.hasPermission(player, PermissionManager.Permission.TELEPORT_ACROSS_DIMENSIONS) && level != team.getLevel()) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_TELEPORT_ACROSS_DIMENSIONS);
            return;
        }

        if (!PermissionBridge.INSTANCE.mayBypassLimitation(player) && PermissionsConfig.Teleports.disallowTeleportationDuringFalling && player.fallDistance > 1) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_PREVENT_WHILE_FALLING);
            return;
        }

        switch (msg.teleportType) {
            case SPAWN -> {
                if (!PermissionBridge.INSTANCE.hasPermission(player, PermissionManager.Permission.TELEPORT_TO_SPAWN)) {
                    network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DISABLED_TELEPORT_SPAWN);
                    return;
                }
            }
            case HOME -> {
                if (!PermissionBridge.INSTANCE.hasPermission(player, PermissionManager.Permission.TELEPORT_HOME)) {
                    network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DISABLED_TELEPORT_HOME);
                    return;
                }
            }
            case VISIT -> {
                if (!PermissionBridge.INSTANCE.hasPermission(player, PermissionManager.Permission.TELEPORT_TO_VISITING_ISLAND)) {
                    network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DISABLED_TEAM_VISIT);
                    return;
                }
            }
        }

        if (!PermissionBridge.INSTANCE.mayBypassLimitation(player) && !data.getOrCreateMetaInfo(player).canTeleport(msg.teleportType, level.getGameTime())) {
            long cooldown = switch (msg.teleportType) {
                case SPAWN -> PermissionsConfig.Teleports.Cooldowns.spawnCooldown;
                case HOME -> PermissionsConfig.Teleports.Cooldowns.homeCooldown;
                case VISIT -> PermissionsConfig.Teleports.Cooldowns.visitCooldown;
            };
            long elapsed = level.getGameTime() - data.getOrCreateMetaInfo(player).getLastTeleport(msg.teleportType);
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_COOLDOWN.apply(
                    RandomUtility.formattedCooldown(cooldown - elapsed)));
            return;
        }

        SkyblockTeleportEvent.Result decision = switch (msg.teleportType) {
            case SPAWN -> SkyblockHooks.onTeleportToSpawn(player, team);
            case HOME -> SkyblockHooks.onTeleportHome(player, team);
            case VISIT -> SkyblockHooks.onTeleportToVisit(player, team);
        };
        if (decision == SkyblockTeleportEvent.Result.DENY) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, switch (msg.teleportType) {
                case SPAWN -> SkyComponents.DENIED_TELEPORT_TO_SPAWN;
                case HOME -> SkyComponents.DENIED_TELEPORT_HOME;
                case VISIT -> SkyComponents.DENIED_VISIT_TEAM;
            });
            return;
        }

        if (!PermissionBridge.INSTANCE.mayBypassLimitation(player)) {
            data.getOrCreateMetaInfo(player).setLastTeleport(msg.teleportType, level.getGameTime());
        }

        WorldUtil.teleportToIsland(player, team);
        network.handleLoadingResult(ctx, LoadingResult.Status.SUCCESS, this.getSuccessMessage(team, msg.teleportType));
    }

    private Component getSuccessMessage(Team team, SkyMeta.TeleportType teleportType) {
        return switch(teleportType) {
            case SPAWN -> SkyComponents.SUCCESS_TELEPORT_TO_SPAWN;
            case HOME -> SkyComponents.SUCCESS_TELEPORT_HOME;
            case VISIT -> SkyComponents.SUCCESS_VISIT_TEAM.apply(team.getName());
        };
    }

    public record Message(UUID team, SkyMeta.TeleportType teleportType) implements CustomPacketPayload {

        public static final StreamCodec<RegistryFriendlyByteBuf, Message> CODEC = StreamCodec.of(
                ((buffer, msg) -> {
                    buffer.writeUUID(msg.team);
                    buffer.writeEnum(msg.teleportType);
                }),
                buffer -> new Message(buffer.readUUID(), buffer.readEnum(SkyMeta.TeleportType.class))
        );

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TeleportToTeam.TYPE;
        }
    }
}
