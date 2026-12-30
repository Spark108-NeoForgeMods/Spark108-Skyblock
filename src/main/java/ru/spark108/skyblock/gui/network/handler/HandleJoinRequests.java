package ru.spark108.skyblock.gui.network.handler;

import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.events.SkyblockHooks;
import ru.spark108.skyblock.events.SkyblockJoinRequestEvent;
import ru.spark108.skyblock.util.WorldUtil;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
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
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class HandleJoinRequests extends PacketHandler<HandleJoinRequests.Message> {

    public static final CustomPacketPayload.Type<Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("handle_join_requests"));

    public HandleJoinRequests() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer actor = (ServerPlayer) ctx.player();
        SkyblockSavedData data = SkyblockSavedData.get(actor.level());
        Team team = data.getTeam(msg.team);
        if (team == null || !PermissionBridge.canManage(actor, team, PermissionBridge.Node.JOIN_REQUESTS)) {
            SkyBlock.getNetwork().handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text("missing_permissions"));
            return;
        }

        int processed = 0;
        for (UUID id : msg.players) {
            if (actor.getUUID().equals(id) || !team.getJoinRequests().contains(id)) continue;
            ServerPlayer applicant = actor.getServer().getPlayerList().getPlayer(id);
            if (applicant == null) continue;

            if (msg.accept) {
                if (data.hasPlayerTeam(applicant) || team.policy().banned().contains(id)) {
                    team.removeJoinRequest(id);
                    continue;
                }
                SkyblockJoinRequestEvent.AcceptRequest event = SkyblockHooks.onAcceptJoinRequest(actor, applicant, team);
                if (event.getResult() == SkyblockJoinRequestEvent.Result.DENY) continue;
                if (!data.addPlayerToTeam(team, applicant)) continue;
                team.removeJoinRequest(id);
                WorldUtil.teleportToIsland(applicant, team);
            } else {
                SkyblockJoinRequestEvent.DenyRequest event = SkyblockHooks.onDenyJoinRequest(actor, applicant, team);
                if (event.getResult() == SkyblockJoinRequestEvent.Result.DENY) continue;
                team.removeJoinRequest(id);
            }
            processed++;
        }

        SkyBlock.getNetwork().handleLoadingResult(ctx, LoadingResult.Status.SUCCESS,
                ComponentBuilder.text(msg.accept ? "join_requests_accepted" : "join_requests_denied", processed));
    }

    public record Message(UUID team, Set<UUID> players, boolean accept) implements CustomPacketPayload {
        public static final StreamCodec<RegistryFriendlyByteBuf, Message> CODEC = StreamCodec.of((buffer, msg) -> {
            buffer.writeUUID(msg.team);
            buffer.writeVarInt(msg.players.size());
            msg.players.forEach(buffer::writeUUID);
            buffer.writeBoolean(msg.accept);
        }, buffer -> {
            UUID team = buffer.readUUID();
            Set<UUID> players = new HashSet<>();
            int size = buffer.readVarInt();
            for (int i = 0; i < size; i++) players.add(buffer.readUUID());
            return new Message(team, players, buffer.readBoolean());
        });

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
