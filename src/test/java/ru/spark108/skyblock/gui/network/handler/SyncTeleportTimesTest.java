package ru.spark108.skyblock.gui.network.handler;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.data.SkyMeta.TeleportType;
import ru.spark108.skyblock.gui.network.handler.SyncTeleportTimes.Message;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SyncTeleportTimesTest {
    @Test
    void cooldownsUseTheSelectedDestinationAndExpireOnTheDeadline() {
        Message times = new Message(101, 120, 0, 0, 0);
        assertEquals(1, times.cooldownTicks(TeleportType.HOME, 100));
        assertEquals(20, times.cooldownTicks(TeleportType.SPAWN, 100));
        assertEquals(0, times.cooldownTicks(TeleportType.VISIT, 100));
        assertEquals(0, times.cooldownTicks(TeleportType.HOME, 101));
        assertEquals(0, times.cooldownTicks(TeleportType.SPAWN, 121));
    }

    @Test
    void pendingAndConfiguredDelayRoundPartialSecondsUp() {
        Message times = new Message(0, 0, 0, 121, 21);
        assertEquals(2, times.delaySeconds());
        assertEquals(2, times.pendingSeconds(100));
        assertEquals(1, times.pendingSeconds(101));
        assertEquals(1, times.pendingSeconds(120));
        assertEquals(0, times.pendingSeconds(121));
        assertEquals(0, times.pendingSeconds(122));
        assertEquals(0, new Message(0, 0, 0, 0, 0).delaySeconds());
    }

    @Test
    void packetPreservesLongDeadlinesAndPayloadOrder() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            Message original = new Message(3_000_000_000L, 400, 800, 127, 60);
            Message.CODEC.encode(buffer, original);
            assertEquals(original, Message.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }
}
