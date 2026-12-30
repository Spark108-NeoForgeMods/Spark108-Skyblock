package ru.spark108.skyblock.gui.network.handler;

import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.network.SkyNetwork;
import ru.spark108.skyblock.gui.util.LoadingResult;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;

import javax.annotation.Nonnull;
import java.util.UUID;

public class RequestToJoinTeam extends PacketHandler<RequestToJoinTeam.Message> {

    public static final CustomPacketPayload.Type<RequestToJoinTeam.Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("request_to_join_team"));

    public RequestToJoinTeam() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();

        SkyNetwork network = SkyBlock.getNetwork();
        if (!PermissionBridge.has(player, PermissionBridge.Node.JOIN_REQUESTS)) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DISABLED_JOIN_REQUEST);
            return;
        }

        SkyblockSavedData data = SkyblockSavedData.get(player.getCommandSenderWorld());
        Team team = data.getTeam(msg.team);
        if (team == null) {
            // should never be the case
            return;
        }

        if (data.hasPlayerTeam(player)) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_USER_HAS_TEAM);
            return;
        }

        if (team.isSpawn() || team.policy().banned().contains(player.getUUID()) || !team.allowsJoinRequests()) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DISABLED_TEAM_JOIN_REQUEST);
            return;
        }

        team.sendJoinRequest(player);
        network.handleLoadingResult(ctx, LoadingResult.Status.SUCCESS, SkyComponents.SUCCESS_JOIN_REQUEST.apply(team.getName()));
    }

    public record Message(UUID team) implements CustomPacketPayload {

        public static final StreamCodec<RegistryFriendlyByteBuf, RequestToJoinTeam.Message> CODEC = StreamCodec.of(
                ((buffer, msg) -> buffer.writeUUID(msg.team)),
                buffer -> new RequestToJoinTeam.Message(buffer.readUUID())
        );

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return RequestToJoinTeam.TYPE;
        }
    }
}
