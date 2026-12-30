package ru.spark108.skyblock.gui.network.handler;

import ru.spark108.skyblock.config.common.PermissionsConfig;
import ru.spark108.skyblock.config.common.SpawnConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.data.TemplateData;
import ru.spark108.skyblock.events.SkyblockHooks;
import ru.spark108.skyblock.events.SkyblockManageTeamEvent;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.util.WorldUtil;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.network.SkyNetwork;
import ru.spark108.skyblock.gui.util.LoadingResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;

import javax.annotation.Nonnull;
import java.util.UUID;

public class EditSpawns extends PacketHandler<EditSpawns.Message> {

    public static final CustomPacketPayload.Type<EditSpawns.Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("edit_spawns"));

    public EditSpawns() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();

        SkyNetwork network = SkyBlock.getNetwork();
        ServerLevel level = (ServerLevel) player.getCommandSenderWorld();
        SkyblockSavedData data = SkyblockSavedData.get(level);
        Team team = data.getTeam(msg.team);

        if (team == null) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_TEAM_NOT_EXIST);
            return;
        }
        if (!PermissionBridge.canManage(player, team, PermissionBridge.Node.EDIT_SPAWNS)) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DISABLED_MODIFY_SPAWNS);
            return;
        }

        switch (msg.editSpawnsType) {
            // handle adding spawns
            case ADD -> {
                if (level != team.getLevel() || level.isOutsideBuildHeight(msg.pos) || !IslandAccess.bounds(team).contains(msg.pos)) {
                    network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_WRONG_POSITION);
                    return;
                }
                Direction vanillaDirection = switch (msg.direction) {
                    case NORTH -> Direction.NORTH;
                    case SOUTH -> Direction.SOUTH;
                    case EAST -> Direction.EAST;
                    case WEST -> Direction.WEST;
                };
                SkyblockManageTeamEvent.Result result = SkyblockHooks.onAddSpawn(player, team, msg.pos, vanillaDirection).getLeft();
                switch (result) {
                    case DENY -> {
                        network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DENIED_CREATE_SPAWN);
                        return;
                    }
                    case DEFAULT -> {
                        if (!PermissionBridge.INSTANCE.hasPermission(player, PermissionManager.Permission.EDIT_SPAWNS)) {
                            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DISABLED_MODIFY_SPAWNS);
                            return;
                        }

                        Vec3i templateSize = TemplateData.get(level).getConfiguredTemplate().getTemplate().getSize();
                        BlockPos center = team.getIsland().getCenter().mutable();
                        center.offset(templateSize.getX() / 2, templateSize.getY() / 2, templateSize.getZ() / 2);
                        if (!msg.pos.closerThan(center, PermissionsConfig.Spawns.range)) {
                            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_POSITION_TOO_FAR_AWAY);
                            return;
                        }
                    }
                }

                team.addPossibleSpawn(msg.pos, msg.direction);
                network.handleLoadingResult(ctx, LoadingResult.Status.SUCCESS, SkyComponents.SUCCESS_SPAWN_ADDED.apply(
                        msg.pos.getX(), msg.pos.getY(), msg.pos.getZ()
                ));
            }

            // handle removing spawns
            case REMOVE -> {
                if (level != team.getLevel()) {
                    network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_WRONG_POSITION);
                    return;
                }

                SkyblockManageTeamEvent.Result result = SkyblockHooks.onRemoveSpawn(player, team, msg.pos);
                switch (result) {
                    case DENY -> {
                        network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DENIED_MODIFY_SPAWNS0);
                        return;
                    }
                    case DEFAULT -> {
                        if (!PermissionBridge.INSTANCE.hasPermission(player, PermissionManager.Permission.EDIT_SPAWNS)) {
                            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DISABLED_MODIFY_SPAWNS);
                            return;
                        }
                    }
                }

                if (!team.removePossibleSpawn(msg.pos)) {
                    MutableComponent answer = SkyComponents.ERROR_REMOVE_SPAWN0;
                    if (team.getPossibleSpawns().size() <= 1) {
                        answer.append(" ").append(SkyComponents.ERROR_REMOVE_SPAWN1);
                    }
                    network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, answer);
                    return;
                }

                network.handleLoadingResult(ctx, LoadingResult.Status.SUCCESS, SkyComponents.SUCCESS_SPAWN_REMOVED.apply(
                        msg.pos.getX(), msg.pos.getY(), msg.pos.getZ()
                ));
            }

            case RESET -> {
                switch (SkyblockHooks.onResetSpawns(player, team)) {
                    case DENY -> {
                        network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DENIED_MODIFY_SPAWNS0);
                        return;
                    }
                    case DEFAULT -> {
                        if (!PermissionBridge.INSTANCE.hasPermission(player, PermissionManager.Permission.EDIT_SPAWNS)) {
                            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DISABLED_MODIFY_SPAWNS);
                            return;
                        }
                    }
                }

                team.setPossibleSpawns(team.getDefaultPossibleSpawns());
            }
        }
    }

    public record Message(UUID team, EditSpawns.Type editSpawnsType, BlockPos pos, WorldUtil.SpawnDirection direction) implements CustomPacketPayload {

        public static final StreamCodec<RegistryFriendlyByteBuf, EditSpawns.Message> CODEC = StreamCodec.of(
                ((buffer, msg) -> {
                    buffer.writeUUID(msg.team);
                    buffer.writeEnum(msg.editSpawnsType);
                    buffer.writeBlockPos(msg.pos);
                    buffer.writeEnum(msg.direction);
                }), buffer -> new EditSpawns.Message(
                        buffer.readUUID(),
                        buffer.readEnum(EditSpawns.Type.class),
                        buffer.readBlockPos(),
                        buffer.readEnum(WorldUtil.SpawnDirection.class)
                ));

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return EditSpawns.TYPE;
        }
    }

    public enum Type {
        ADD,
        REMOVE,
        RESET
    }
}
