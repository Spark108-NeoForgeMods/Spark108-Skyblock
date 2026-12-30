package ru.spark108.skyblock.gui.network.handler;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;

import javax.annotation.Nonnull;

public class SyncPermissions extends PacketHandler<SyncPermissions.Message> {

    public static final CustomPacketPayload.Type<Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("sync_permissions"));

    public SyncPermissions() {
        super(TYPE, PacketFlow.CLIENTBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        PermissionBridge.setClientMask(msg.mask);
    }

    public record Message(long mask) implements CustomPacketPayload {
        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> buffer.writeVarLong(msg.mask),
                buffer -> new Message(buffer.readVarLong())
        );

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
