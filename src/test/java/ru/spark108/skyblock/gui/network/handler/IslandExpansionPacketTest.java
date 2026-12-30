package ru.spark108.skyblock.gui.network.handler;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.protection.IslandExpansion;
import ru.spark108.skyblock.protection.IslandExpansion.Offer;
import ru.spark108.skyblock.protection.IslandExpansion.Page;
import ru.spark108.skyblock.protection.IslandExpansion.Status;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class IslandExpansionPacketTest {
    private final UUID island = UUID.randomUUID();
    private final UUID token = UUID.randomUUID();

    @Test
    void clientOnlySendsIslandPageAndSelection() {
        roundTrip(RequestIslandExpansion.Message.CODEC, new RequestIslandExpansion.Message(island, 1, null, -1));
        roundTrip(RequestIslandExpansion.Message.CODEC, new RequestIslandExpansion.Message(island, 1, token, 2));
    }

    @Test
    void keepsEachOffersPriceCurrencyBalanceAndAvailability() {
        var offers = List.of(new Offer(1, 1000, "монеты", 4000.75, Status.READY),
                new Offer(5, 3500, "монеты", 4000.75, Status.READY),
                new Offer(20, 100, "donate", 12, Status.INSUFFICIENT),
                new Offer(20, 150, "unknown", Double.NaN, Status.CURRENCY));
        for (Page page : List.of(new Page(island, 0, 5, 205, 5, token, Status.BOUGHT, offers),
                new Page(island, 1, 5, 125, 5, token, Status.STALE, offers.subList(1, 2)),
                new Page(island, 0, 0, -1, 5, token, Status.UNLIMITED, List.of()))) {
            roundTrip(SyncIslandExpansion.Message.CODEC, new SyncIslandExpansion.Message(page));
        }
    }

    @Test
    void rejectsOversizeBeforeReadingRows() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeUUID(island);
            buf.writeVarInt(0);
            buf.writeVarInt(99);
            buf.writeVarInt(128);
            buf.writeVarInt(0);
            buf.writeUUID(token);
            buf.writeEnum(Status.READY);
            buf.writeVarInt(IslandExpansion.PAGE_SIZE + 1);
            assertThrows(DecoderException.class, () -> SyncIslandExpansion.Message.CODEC.decode(buf));
        } finally {
            buf.release();
        }
    }

    private static <T> void roundTrip(StreamCodec<FriendlyByteBuf, T> codec, T message) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            codec.encode(buf, message);
            assertEquals(message, codec.decode(buf));
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }
}
