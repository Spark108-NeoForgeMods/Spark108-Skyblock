package ru.spark108.skyblock.gui.network.handler;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.data.SkyMeta;

import javax.annotation.Nonnull;

public final class SyncTeleportTimes extends PacketHandler<SyncTeleportTimes.Message> {
    public static final CustomPacketPayload.Type<Message> TYPE =
            new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("sync_teleport_times"));

    private static final Message EMPTY = new Message(0, 0, 0, 0, 0);
    private static Message latest = EMPTY;

    public SyncTeleportTimes() {
        super(TYPE, PacketFlow.CLIENTBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        latest = msg;
    }

    public static Message current() {
        return latest;
    }

    public static void clear() {
        latest = EMPTY;
    }

    /** Deadlines are absolute game ticks, independent of the island's day/night settings. */
    public record Message(long homeUntil, long spawnUntil, long visitUntil, long pendingUntil, int delayTicks)
            implements CustomPacketPayload {
        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> {
                    buffer.writeVarLong(msg.homeUntil);
                    buffer.writeVarLong(msg.spawnUntil);
                    buffer.writeVarLong(msg.visitUntil);
                    buffer.writeVarLong(msg.pendingUntil);
                    buffer.writeVarInt(msg.delayTicks);
                },
                buffer -> new Message(buffer.readVarLong(), buffer.readVarLong(), buffer.readVarLong(),
                        buffer.readVarLong(), buffer.readVarInt())
        );

        public long cooldownTicks(SkyMeta.TeleportType type, long now) {
            long deadline = switch (type) {
                case HOME -> homeUntil;
                case SPAWN -> spawnUntil;
                case VISIT -> visitUntil;
            };
            return Math.max(0, deadline - now);
        }

        public long pendingSeconds(long now) {
            return Math.ceilDiv(Math.max(0, pendingUntil - now), 20);
        }

        public int delaySeconds() {
            return Math.ceilDiv(delayTicks, 20);
        }

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
