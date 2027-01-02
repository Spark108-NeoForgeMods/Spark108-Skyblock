package ru.spark108.skyblock.gui.network.handler;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.welcome.WelcomeService;

public final class WelcomeAction extends PacketHandler<WelcomeAction.Message> {
    public static final CustomPacketPayload.Type<Message> TYPE = new CustomPacketPayload.Type<>(
            SkyBlock.getInstance().resource("welcome_action"));

    public WelcomeAction() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message message, IPayloadContext ctx) {
        WelcomeService.handle((ServerPlayer) ctx.player(), message);
    }

    /** The player, membership, position in the queue, items and amounts are all resolved by the server. */
    public enum Message implements CustomPacketPayload {
        ACKNOWLEDGE, CLAIM;

        public static final StreamCodec<FriendlyByteBuf, Message> CODEC =
                StreamCodec.of((buf, value) -> buf.writeEnum(value), buf -> buf.readEnum(Message.class));

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
