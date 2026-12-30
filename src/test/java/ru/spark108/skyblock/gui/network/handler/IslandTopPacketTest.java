package ru.spark108.skyblock.gui.network.handler;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.limits.IslandRanking;
import ru.spark108.skyblock.limits.IslandRanking.Entry;
import ru.spark108.skyblock.limits.IslandRanking.Page;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class IslandTopPacketTest {
    @Test
    void publicRowsAndOffPageViewerRoundTrip() {
        var row = new Entry(9, "Маяк", 306);
        var mine = new Entry(1, "Южный остров", 9_000_000_000L);
        for (var page : List.of(new Page(1, 9, 0, mine, List.of(row)),
                new Page(0, 0, -1, null, List.of()), new Page(0, 0, -2, null, List.of()),
                new Page(0, 0, 0, null, List.of()))) {
            var buf = new FriendlyByteBuf(Unpooled.buffer());
            try {
                var response = new SyncIslandTop.Message(page);
                SyncIslandTop.Message.CODEC.encode(buf, response);
                assertEquals(response, SyncIslandTop.Message.CODEC.decode(buf));
                assertFalse(buf.isReadable());
            } finally {
                buf.release();
            }
        }
    }

    @Test
    void rejectsOversizeBeforeReadingRows() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeVarInt(0);
            buf.writeVarInt(99);
            buf.writeVarInt(0);
            buf.writeBoolean(false);
            buf.writeVarInt(IslandRanking.PAGE_SIZE + 1);
            assertThrows(DecoderException.class, () -> SyncIslandTop.Message.CODEC.decode(buf));
        } finally {
            buf.release();
        }
    }
}
