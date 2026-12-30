package ru.spark108.skyblock.gui.network.handler;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;
import ru.spark108.skyblock.SkyBlock;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class SyncIslandLevel extends PacketHandler<SyncIslandLevel.Message> {

    public static final CustomPacketPayload.Type<Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("sync_island_level"));

    private static final Map<UUID, Long> LEVELS = new HashMap<>();

    public SyncIslandLevel() {
        super(TYPE, PacketFlow.CLIENTBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        LEVELS.put(msg.teamId(), msg.hundredths());
    }

    /** Client thread. Points in hundredths, -1 while counting, -2 when unavailable. */
    public static long current(UUID teamId) {
        return LEVELS.getOrDefault(teamId, -2L);
    }

    public static void clear() {
        LEVELS.clear();
    }

    public record Message(UUID teamId, long hundredths) implements CustomPacketPayload {
        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> {
                    buffer.writeUUID(msg.teamId());
                    buffer.writeVarLong(msg.hundredths());
                },
                buffer -> new Message(buffer.readUUID(), buffer.readVarLong())
        );

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
