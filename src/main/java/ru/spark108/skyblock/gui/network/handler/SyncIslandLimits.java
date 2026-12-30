package ru.spark108.skyblock.gui.network.handler;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.ClientEventHandler;
import ru.spark108.skyblock.network.SkyNetwork;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class SyncIslandLimits extends PacketHandler<SyncIslandLimits.Message> {
    public static final CustomPacketPayload.Type<Message> TYPE =
            new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("sync_island_limits"));
    public static final int PAGE_SIZE = SkyNetwork.BLOCK_ROWS;

    public SyncIslandLimits() {
        super(TYPE, PacketFlow.CLIENTBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ClientEventHandler.receiveLimits(msg);
    }

    /** Usage is -1 while counting or outside the chunk, -2 when counts are unavailable. A limit of -1 is unlimited and zero forbids placement. */
    public record Entry(ResourceLocation block, int chunkUsed, int chunkLimit, int islandUsed, int islandLimit) {
        private static final StreamCodec<FriendlyByteBuf, Entry> CODEC = StreamCodec.of(
                (buffer, entry) -> {
                    buffer.writeResourceLocation(entry.block);
                    buffer.writeVarInt(entry.chunkUsed);
                    buffer.writeVarInt(entry.chunkLimit);
                    buffer.writeVarInt(entry.islandUsed);
                    buffer.writeVarInt(entry.islandLimit);
                }, buffer -> new Entry(buffer.readResourceLocation(), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readVarInt(), buffer.readVarInt()));
    }

    public record Message(UUID team, int page, int total, @Nullable ChunkPos chunk, boolean allowed, List<Entry> entries)
            implements CustomPacketPayload {
        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> {
                    buffer.writeUUID(msg.team);
                    buffer.writeVarInt(msg.page);
                    buffer.writeVarInt(msg.total);
                    buffer.writeNullable(msg.chunk, FriendlyByteBuf::writeChunkPos);
                    buffer.writeBoolean(msg.allowed);
                    buffer.writeCollection(msg.entries, Entry.CODEC);
                }, buffer -> new Message(buffer.readUUID(), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readNullable(FriendlyByteBuf::readChunkPos), buffer.readBoolean(),
                        buffer.readCollection(FriendlyByteBuf.limitValue(ArrayList<Entry>::new, PAGE_SIZE), Entry.CODEC)));

        public Message {
            if (total < 0 || page < 0 || page > (total - 1) / PAGE_SIZE
                    || entries.size() != Math.min(PAGE_SIZE, total - page * PAGE_SIZE)
                    || !allowed && (total != 0 || chunk != null)) {
                throw new IllegalArgumentException("Invalid island limit page");
            }
            entries = List.copyOf(entries);
        }

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
