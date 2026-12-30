package ru.spark108.skyblock.gui.network.handler;

import ru.spark108.skyblock.data.SafeIslandDeletion;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.events.SkyblockHooks;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.network.SkyNetwork;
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
import java.util.UUID;

public class DeleteTeam extends PacketHandler<DeleteTeam.Message> {

    public static final CustomPacketPayload.Type<Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("delete_team"));

    public DeleteTeam() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();
        SkyNetwork network = SkyBlock.getNetwork();
        SkyblockSavedData data = SkyblockSavedData.get(player.level());
        if (SafeIslandDeletion.isPending(msg.team())) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text("delete_pending"));
            return;
        }
        Team team = data.getTeam(msg.team());

        if (team == null || team.isSpawn()) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_TEAM_NOT_EXIST);
            return;
        }
        if (!PermissionBridge.canManage(player, team, PermissionBridge.Node.DELETE)) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text("missing_permissions"));
            return;
        }
        if (SkyblockHooks.onManageDeleteTeam(player.createCommandSourceStack(), team)) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DENIED_DELETE_TEAM);
            return;
        }

        if (data.deleteTeam(team.getId(), player)) {
            network.handleLoadingResult(ctx, LoadingResult.Status.SUCCESS, ComponentBuilder.text("delete_scheduled"));
        } else {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_TEAM_NOT_EXIST);
        }
    }

    public record Message(UUID team) implements CustomPacketPayload {

        public static final StreamCodec<RegistryFriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> buffer.writeUUID(msg.team()),
                buffer -> new Message(buffer.readUUID())
        );

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
