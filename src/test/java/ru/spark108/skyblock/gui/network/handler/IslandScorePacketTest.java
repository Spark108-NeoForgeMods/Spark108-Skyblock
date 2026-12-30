package ru.spark108.skyblock.gui.network.handler;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.gui.network.handler.SyncIslandScore.Entry;
import ru.spark108.skyblock.gui.network.handler.SyncIslandScore.Message;
import ru.spark108.skyblock.limits.IslandScore;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class IslandScorePacketTest {
    private static final UUID TEAM = UUID.randomUUID();
    private static final ResourceLocation BLOCK = ResourceLocation.parse("test:machine");

    @Test
    void requestUsesSortedRowsAndRepeatsOnlyTheIslandTotalsOnEachPage() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        var request = new RequestIslandScore.Message(TEAM, Integer.MAX_VALUE);
        try {
            RequestIslandScore.Message.CODEC.encode(buffer, request);
            assertEquals(request, RequestIslandScore.Message.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }

        for (int size : new int[]{0, 1, 6, 7, 12, 13}) {
            var lines = IntStream.range(0, size).mapToObj(index -> new IslandScore.Line(
                    ResourceLocation.parse("test:block_" + index), size - index, 1)).toList();
            var score = new IslandScore(7 + size * (size + 1) / 2, 7, lines);
            var first = new RequestIslandScore.Message(TEAM, Integer.MIN_VALUE).response(score);
            var last = request.response(score);
            assertEquals(0, first.page());
            assertEquals(Math.min(size, 6), first.entries().size());
            assertEquals(Math.max(0, Math.ceilDiv(size, 6) - 1), last.page());
            assertEquals(size - last.page() * 6, last.entries().size());
            if (size > 0) {
                assertEquals(lines.getFirst().block(), first.entries().getFirst().block());
                assertEquals(lines.getLast().block(), last.entries().getLast().block());
            }
            for (var message : List.of(first, last)) {
                assertEquals(size, message.total());
                assertEquals(score.total(), message.score());
                assertEquals(7, message.other());
                assertTrue(message.allowed());
                assertRoundTrip(message);
            }
        }
    }

    @Test
    void rowProductsAndFallbackPointsRetainLongPrecision() {
        var rows = new ArrayList<Entry>();
        rows.add(new Entry(BLOCK, 100_000, 50_000));
        long other = 3_000_000_001L;
        var message = new Message(TEAM, 0, 1, 8_000_000_001L, other, true, rows);
        rows.clear();
        assertEquals(5_000_000_000L, message.entries().getFirst().points());
        assertRoundTrip(message);
    }

    @Test
    void emptyIslandPendingUnavailableAndDeniedAreDistinct() {
        for (long score : new long[]{0, -1, -2}) {
            var message = new RequestIslandScore.Message(TEAM, 9).response(new IslandScore(score, 0, List.of()));
            assertEquals(new Message(TEAM, 0, 0, score, 0, true, List.of()), message);
            assertRoundTrip(message);
        }
        assertRoundTrip(new Message(TEAM, 0, 0, -2, 0, false, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Message(TEAM, 0, 0, 1, 1, false, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Message(TEAM, 0, 0, -1, 1, true, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Message(TEAM, 0, 0, -3, 0, true, List.of()));
    }

    @Test
    void invalidRowsPageAndTotalsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Entry(BLOCK, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> new Entry(BLOCK, 1, 0));
        var rows = List.of(new Entry(BLOCK, 2, 5));
        assertThrows(IllegalArgumentException.class, () -> new Message(TEAM, 0, 1, -2, 0, false, rows));
        assertThrows(IllegalArgumentException.class, () -> new Message(TEAM, 0, 1, 10, 1, true, rows));
        assertThrows(IllegalArgumentException.class, () -> new Message(TEAM, 0, 1, 12, 1, true, rows));
        assertThrows(IllegalArgumentException.class, () -> new Message(TEAM, 0, 2, 12, 1, true, rows));
        assertThrows(IllegalArgumentException.class, () -> new Message(TEAM, 1, 6, 10, 0, true, List.of()));
    }

    @Test
    void oversizedPacketIsRejectedBeforeReadingAnyRows() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeUUID(TEAM);
            buffer.writeVarInt(0);
            buffer.writeVarInt(7);
            buffer.writeVarLong(7);
            buffer.writeVarLong(0);
            buffer.writeBoolean(true);
            buffer.writeVarInt(7);
            assertThrows(DecoderException.class, () -> Message.CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
    }

    private static void assertRoundTrip(Message message) {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            Message.CODEC.encode(buffer, message);
            assertEquals(message, Message.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }
}
