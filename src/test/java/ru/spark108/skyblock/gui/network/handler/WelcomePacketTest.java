package ru.spark108.skyblock.gui.network.handler;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.welcome.WelcomeRewards.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WelcomePacketTest {
    @Test
    void greetingAndRewardStateSurviveRoundTrip() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var slots = List.of(new Slot(null, 0, "coins", 500), new Slot("minecraft:diamond", 3, null, 0));
            for (var status : Status.values()) {
                var preview = new Preview(2, 0, 5, status, slots);
                var message = new OpenWelcome.Message(List.of("Привет!", "", "Island"), true, preview, Result.FULL, true);
                OpenWelcome.Message.CODEC.encode(buffer, message);
                assertEquals(message, OpenWelcome.Message.CODEC.decode(buffer));
                assertFalse(buffer.isReadable());
            }
        } finally {
            buffer.release();
        }
    }

    @Test
    void actionsContainOnlyAnIntent() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (var action : WelcomeAction.Message.values()) {
                WelcomeAction.Message.CODEC.encode(buffer, action);
                assertEquals(1, buffer.readableBytes());
                assertEquals(action, WelcomeAction.Message.CODEC.decode(buffer));
            }
        } finally {
            buffer.release();
        }
    }

    @Test
    void oversizedTextListIsRejectedBeforeAllocation() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeVarInt(257);
            assertThrows(DecoderException.class, () -> OpenWelcome.Message.CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
    }
}
