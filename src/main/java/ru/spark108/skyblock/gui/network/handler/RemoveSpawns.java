package ru.spark108.skyblock.gui.network.handler;

import ru.spark108.skyblock.config.common.SpawnConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.events.SkyblockHooks;
import ru.spark108.skyblock.events.SkyblockManageTeamEvent;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.network.SkyNetwork;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.LoadingResult;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;

import javax.annotation.Nonnull;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class RemoveSpawns extends PacketHandler<RemoveSpawns.Message> {

    public static final CustomPacketPayload.Type<RemoveSpawns.Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("remove_spawns"));

    public RemoveSpawns() {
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

        if (level != team.getLevel()) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_WRONG_POSITION);
            return;
        }

        int failedRemovals = 0;
        for (BlockPos pos : msg.positions()) {
            SkyblockManageTeamEvent.Result result = SkyblockHooks.onRemoveSpawn(player, team, pos);
            switch (result) {
                case DENY -> failedRemovals++;
                case DEFAULT -> {
                    if (!PermissionBridge.INSTANCE.hasPermission(player, PermissionManager.Permission.EDIT_SPAWNS)) {
                        network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DISABLED_MODIFY_SPAWNS);
                        return;
                    }
                }
            }

            if (!team.removePossibleSpawn(pos)) {
                failedRemovals++;
            }
        }

        if (failedRemovals >= msg.positions().size()) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text("removed_spawns.failed"));
            return;
        }

        network.handleLoadingResult(ctx, LoadingResult.Status.SUCCESS, ComponentBuilder.text("removed_spawns", msg.positions().size() - failedRemovals, msg.positions().size()));
    }

    public record Message(UUID team, Set<BlockPos> positions) implements CustomPacketPayload {

        public static final StreamCodec<RegistryFriendlyByteBuf, Message> CODEC = StreamCodec.of(
                ((buffer, msg) -> {
                    buffer.writeUUID(msg.team);
                    buffer.writeVarInt(msg.positions.size());
                    msg.positions.forEach(buffer::writeBlockPos);
                }), buffer -> {
                    UUID team = buffer.readUUID();
                    Set<BlockPos> positions = new HashSet<>();
                    int size = buffer.readVarInt();
                    for (int i = 0; i < size; i++) {
                        positions.add(buffer.readBlockPos());
                    }
                    return new Message(team, positions);
                });

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return RemoveSpawns.TYPE;
        }
    }
}
