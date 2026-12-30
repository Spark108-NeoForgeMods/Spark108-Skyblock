package ru.spark108.skyblock.gui.network.handler;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.gui.network.handler.SyncIslandLimits.Entry;
import ru.spark108.skyblock.gui.network.handler.SyncIslandLimits.Message;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class IslandLimitsPacketTest {
    private static final UUID TEAM = UUID.randomUUID();
    private static final ResourceLocation FURNACE = ResourceLocation.parse("minecraft:furnace");

    @Test
    void requestedPageIsClampedBeforeComputingAnOffset() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var request = new RequestIslandLimits.Message(TEAM, Integer.MAX_VALUE);
            RequestIslandLimits.Message.CODEC.encode(buffer, request);
            assertEquals(request, RequestIslandLimits.Message.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
            assertEquals(0, request.clampedPage(0));
            assertEquals(0, request.clampedPage(6));
            assertEquals(1, request.clampedPage(7));
            assertEquals(1, request.clampedPage(12));
            assertEquals(2, request.clampedPage(13));
            assertEquals(0, new RequestIslandLimits.Message(TEAM, Integer.MIN_VALUE).clampedPage(13));
        } finally {
            buffer.release();
        }
    }

    @Test
    void lastPagePreservesNegativeChunkCoordinatesAndIndependentCaps() {
        var rows = new ArrayList<Entry>();
        rows.add(new Entry(FURNACE, 2, 2, 4, 5));
        rows.add(new Entry(ResourceLocation.parse("example:reactor"), 0, -1, 0, 0));
        Message message = new Message(TEAM, 1, 8, new ChunkPos(-16, 5), true, rows);
        rows.clear();
        assertEquals(2, message.entries().size());
        assertRoundTrip(message);
    }

    @Test
    void unavailableChunkAndRecountAreDistinctFromEmptyRulesAndDeniedAccess() {
        assertRoundTrip(new Message(TEAM, 0, 1, null, true, List.of(new Entry(FURNACE, -1, 1, 4, -1))));
        assertRoundTrip(new Message(TEAM, 0, 1, new ChunkPos(0, 0), true, List.of(new Entry(FURNACE, -1, 0, -1, 5))));
        assertRoundTrip(new Message(TEAM, 0, 0, null, true, List.of()));
        assertRoundTrip(new Message(TEAM, 0, 0, null, false, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Message(TEAM, 0, 0, new ChunkPos(1, 2), false, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Message(TEAM, 1, 6, null, true, List.of()));
    }

    @Test
    void oversizedPacketIsRejectedBeforeReadingAnyRows() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeUUID(TEAM);
            buffer.writeVarInt(0);
            buffer.writeVarInt(7);
            buffer.writeBoolean(false);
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
