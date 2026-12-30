package ru.spark108.skyblock.gui.network.handler;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.ClientEventHandler;
import ru.spark108.skyblock.protection.IslandExpansion;
import ru.spark108.skyblock.protection.IslandExpansion.Offer;
import ru.spark108.skyblock.protection.IslandExpansion.Page;
import ru.spark108.skyblock.protection.IslandExpansion.Status;

import javax.annotation.Nonnull;
import java.util.ArrayList;

public final class SyncIslandExpansion extends PacketHandler<SyncIslandExpansion.Message> {
    public static final CustomPacketPayload.Type<Message> TYPE =
            new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("sync_island_expansion"));

    public SyncIslandExpansion() {
        super(TYPE, PacketFlow.CLIENTBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ClientEventHandler.receiveExpansion(msg.data);
    }

    public record Message(Page data) implements CustomPacketPayload {
        private static final StreamCodec<FriendlyByteBuf, Offer> OFFER = StreamCodec.of(
                (buffer, offer) -> {
                    buffer.writeVarInt(offer.radius());
                    buffer.writeDouble(offer.price());
                    buffer.writeUtf(offer.currency(), IslandExpansion.MAX_CURRENCY);
                    buffer.writeDouble(offer.balance());
                    buffer.writeEnum(offer.status());
                }, buffer -> new Offer(buffer.readVarInt(), buffer.readDouble(),
                        buffer.readUtf(IslandExpansion.MAX_CURRENCY), buffer.readDouble(), buffer.readEnum(Status.class)));

        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> {
                    Page page = msg.data;
                    buffer.writeUUID(page.team());
                    buffer.writeVarInt(page.page());
                    buffer.writeVarInt(page.total());
                    buffer.writeVarInt(page.radius());
                    buffer.writeVarInt(page.bonus());
                    buffer.writeUUID(page.token());
                    buffer.writeEnum(page.status());
                    buffer.writeCollection(page.offers(), OFFER);
                }, buffer -> new Message(new Page(buffer.readUUID(), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readVarInt(), buffer.readVarInt(), buffer.readUUID(), buffer.readEnum(Status.class),
                        buffer.readCollection(FriendlyByteBuf.limitValue(ArrayList<Offer>::new, IslandExpansion.PAGE_SIZE), OFFER))));

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
