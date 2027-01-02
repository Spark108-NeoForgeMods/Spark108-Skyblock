package ru.spark108.skyblock.gui.network.handler;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.ClientEventHandler;
import ru.spark108.skyblock.welcome.WelcomeRewards;
import ru.spark108.skyblock.welcome.WelcomeRewards.*;

import java.util.ArrayList;
import java.util.List;

public final class OpenWelcome extends PacketHandler<OpenWelcome.Message> {
    public static final CustomPacketPayload.Type<Message> TYPE = new CustomPacketPayload.Type<>(
            SkyBlock.getInstance().resource("open_welcome"));

    public OpenWelcome() {
        super(TYPE, PacketFlow.CLIENTBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message message, IPayloadContext ctx) {
        ClientEventHandler.receiveWelcome(message);
    }

    public record Message(List<String> lines, boolean hasIsland, Preview rewards, Result result, boolean update)
            implements CustomPacketPayload {
        public Message {
            lines = List.copyOf(lines);
        }

        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of((buf, message) -> {
            buf.writeCollection(message.lines, FriendlyByteBuf::writeUtf);
            buf.writeBoolean(message.hasIsland);
            Preview view = message.rewards;
            buf.writeVarInt(view.place());
            buf.writeVarInt(view.remaining());
            buf.writeVarInt(view.limit());
            buf.writeEnum(view.status());
            buf.writeVarInt(view.slots().size());
            for (Slot slot : view.slots()) {
                buf.writeUtf(slot.item(), 256);
                buf.writeVarInt(slot.count());
                buf.writeUtf(slot.currency(), 128);
                buf.writeDouble(slot.amount());
            }
            buf.writeEnum(message.result);
            buf.writeBoolean(message.update);
        }, buf -> {
            int length = buf.readVarInt();
            if (length < 0 || length > 256) throw new DecoderException("Invalid welcome text size");
            List<String> lines = new ArrayList<>();
            int budget = 32767;
            for (int i = 0; i < length; i++) {
                String line = buf.readUtf(budget);
                budget -= line.length();
                lines.add(line);
            }
            boolean member = buf.readBoolean();
            int place = buf.readVarInt(), remaining = buf.readVarInt(), limit = buf.readVarInt();
            Status status = buf.readEnum(Status.class);
            int size = buf.readVarInt();
            if (size < 0 || size > WelcomeRewards.MAX_SLOTS) throw new DecoderException("Invalid welcome reward size");
            List<Slot> slots = new ArrayList<>();
            for (int i = 0; i < size; i++) {
                slots.add(new Slot(buf.readUtf(256), buf.readVarInt(), buf.readUtf(128), buf.readDouble()));
            }
            return new Message(lines, member, new Preview(place, remaining, limit, status, slots),
                    buf.readEnum(Result.class), buf.readBoolean());
        });

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
