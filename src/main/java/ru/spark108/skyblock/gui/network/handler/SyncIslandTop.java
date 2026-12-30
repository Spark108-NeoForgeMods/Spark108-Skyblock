package ru.spark108.skyblock.gui.network.handler;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.gui.ClientEventHandler;
import ru.spark108.skyblock.limits.IslandRanking;
import ru.spark108.skyblock.limits.IslandRanking.Entry;
import ru.spark108.skyblock.limits.IslandRanking.Page;

import javax.annotation.Nonnull;
import java.util.ArrayList;

public final class SyncIslandTop extends PacketHandler<SyncIslandTop.Message> {
    public static final CustomPacketPayload.Type<Message> TYPE =
            new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("sync_island_top"));

    public SyncIslandTop() {
        super(TYPE, PacketFlow.CLIENTBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ClientEventHandler.receiveTop(msg);
    }

    public record Message(Page data) implements CustomPacketPayload {
        private static final StreamCodec<FriendlyByteBuf, Entry> ENTRY = StreamCodec.of(
                (buffer, row) -> {
                    buffer.writeVarInt(row.rank());
                    buffer.writeUtf(row.name(), Team.MAX_NAME_LENGTH);
                    buffer.writeVarLong(row.score());
                }, buffer -> new Entry(buffer.readVarInt(), buffer.readUtf(Team.MAX_NAME_LENGTH), buffer.readVarLong()));

        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> {
                    Page page = msg.data;
                    buffer.writeVarInt(page.page());
                    buffer.writeVarInt(page.total());
                    buffer.writeVarInt(page.status());
                    buffer.writeNullable(page.mine(), ENTRY);
                    buffer.writeCollection(page.entries(), ENTRY);
                }, buffer -> new Message(new Page(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readNullable(ENTRY), buffer.readCollection(
                                FriendlyByteBuf.limitValue(ArrayList<Entry>::new, IslandRanking.PAGE_SIZE), ENTRY))));

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
