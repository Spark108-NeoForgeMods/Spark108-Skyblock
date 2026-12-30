package ru.spark108.skyblock.gui.network.handler;

import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.ToggleButtons;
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

public class ToggleStateButtonClick extends PacketHandler<ToggleStateButtonClick.Message> {

    public static final CustomPacketPayload.Type<ToggleStateButtonClick.Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("toggle_state_button_click"));

    public ToggleStateButtonClick() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();

        SkyblockSavedData data = SkyblockSavedData.get(player.getCommandSenderWorld());
        Team team = data.getTeam(msg.team);
        if (team != null && PermissionBridge.canManage(player, team, PermissionBridge.Node.SETTINGS)) {
            switch (msg.toggleButtonsType) {
                case VISITS -> team.setAllowVisit(!team.allowsVisits());
                case JOIN_REQUEST -> team.setAllowJoinRequest(!team.allowsJoinRequests());
            }
        }
    }

    public record Message(UUID team, ToggleButtons.Type toggleButtonsType) implements CustomPacketPayload {

        public static final StreamCodec<RegistryFriendlyByteBuf, ToggleStateButtonClick.Message> CODEC = StreamCodec.of(
                ((buffer, msg) -> {
                    buffer.writeUUID(msg.team);
                    buffer.writeEnum(msg.toggleButtonsType);
                }), buffer -> new ToggleStateButtonClick.Message(buffer.readUUID(), buffer.readEnum(ToggleButtons.Type.class)));

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ToggleStateButtonClick.TYPE;
        }
    }
}
