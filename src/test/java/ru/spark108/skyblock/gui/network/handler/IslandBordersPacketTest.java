package ru.spark108.skyblock.gui.network.handler;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.protection.IslandBounds;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class IslandBordersPacketTest {
    @Test
    void serverDefinesInclusiveSelectionInCurrentWorld() {
        var bounds = new IslandBounds(0, 0, 128);
        var selection = bounds.selection(-64, 320);
        assertEquals(new BlockPos(-128, -64, -128), selection.min());
        assertEquals(new BlockPos(127, 319, 127), selection.max());
        var custom = new IslandBounds(100, -77, 1).selection(0, 128);
        assertEquals(new BlockPos(99, 0, -78), custom.min());
        assertEquals(new BlockPos(100, 127, -77), custom.max());
        assertThrows(IllegalArgumentException.class, () -> new IslandBounds(0, 0, -1).selection(0, 256));
    }

    @Test
    void clientRequestsOnlyTheIslandAndCannotSpecifySelectionCoordinates() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var request = new RequestIslandBorders.Message(UUID.randomUUID());
            RequestIslandBorders.Message.CODEC.encode(buf, request);
            assertEquals(16, buf.readableBytes());
            assertEquals(request, RequestIslandBorders.Message.CODEC.decode(buf));
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }
}
