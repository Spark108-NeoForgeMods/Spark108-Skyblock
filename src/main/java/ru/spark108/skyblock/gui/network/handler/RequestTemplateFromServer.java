package ru.spark108.skyblock.gui.network.handler;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;

import javax.annotation.Nonnull;

public class RequestTemplateFromServer extends PacketHandler<RequestTemplateFromServer.Message> {

    public static final CustomPacketPayload.Type<RequestTemplateFromServer.Message> TYPE =
            new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("request_template_from_server"));

    public RequestTemplateFromServer() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        if (PermissionBridge.has((ServerPlayer) ctx.player(), PermissionBridge.Node.OPEN)
                && PermissionBridge.has((ServerPlayer) ctx.player(), PermissionBridge.Node.CREATE)) {
            SkyBlock.getNetwork().sendTemplateToClient(ctx, msg.name());
        }
    }

    public record Message(String name) implements CustomPacketPayload {

        public static final StreamCodec<RegistryFriendlyByteBuf, Message> CODEC = StreamCodec.of(
                ((buffer, msg) -> buffer.writeUtf(msg.name)),
                buffer -> new Message(buffer.readUtf())
        );

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return RequestTemplateFromServer.TYPE;
        }
    }
}
