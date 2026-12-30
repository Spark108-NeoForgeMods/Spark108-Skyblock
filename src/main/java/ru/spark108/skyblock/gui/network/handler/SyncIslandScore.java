package ru.spark108.skyblock.gui.network.handler;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.ClientEventHandler;
import ru.spark108.skyblock.network.SkyNetwork;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class SyncIslandScore extends PacketHandler<SyncIslandScore.Message> {
    public static final CustomPacketPayload.Type<Message> TYPE =
            new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("sync_island_score"));
    public static final int PAGE_SIZE = SkyNetwork.BLOCK_ROWS;

    public SyncIslandScore() {
        super(TYPE, PacketFlow.CLIENTBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ClientEventHandler.receiveScore(msg);
    }

    public record Entry(ResourceLocation block, int count, int unit) {
        private static final StreamCodec<FriendlyByteBuf, Entry> CODEC = StreamCodec.of(
                (buffer, entry) -> {
                    buffer.writeResourceLocation(entry.block);
                    buffer.writeVarInt(entry.count);
                    buffer.writeVarInt(entry.unit);
                }, buffer -> new Entry(buffer.readResourceLocation(), buffer.readVarInt(), buffer.readVarInt()));

        public Entry {
            if (count <= 0 || unit <= 0) throw new IllegalArgumentException("Invalid scored block");
        }

        public long points() {
            return (long) count * unit;
        }
    }

    /** Total counts individual rows only. Score and other are island-wide hundredths of points. */
    public record Message(UUID team, int page, int total, long score, long other, boolean allowed, List<Entry> entries)
            implements CustomPacketPayload {
        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> {
                    buffer.writeUUID(msg.team);
                    buffer.writeVarInt(msg.page);
                    buffer.writeVarInt(msg.total);
                    buffer.writeVarLong(msg.score);
                    buffer.writeVarLong(msg.other);
                    buffer.writeBoolean(msg.allowed);
                    buffer.writeCollection(msg.entries, Entry.CODEC);
                }, buffer -> new Message(buffer.readUUID(), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readVarLong(), buffer.readVarLong(), buffer.readBoolean(),
                        buffer.readCollection(FriendlyByteBuf.limitValue(ArrayList<Entry>::new, PAGE_SIZE), Entry.CODEC)));

        public Message {
            if (total < 0 || page < 0 || page > (total - 1) / PAGE_SIZE
                    || entries.size() != Math.min(PAGE_SIZE, total - page * PAGE_SIZE)) {
                throw new IllegalArgumentException("Invalid island score page");
            }
            // Pending (-1), unavailable (-2) and denied responses must never carry old data.
            if (score < -2 || !allowed && score != -2 || score < 0 && (total != 0 || other != 0)) {
                throw new IllegalArgumentException("Invalid island score status");
            }
            if (score >= 0) {
                if (other < 0 || other > score) throw new IllegalArgumentException("Invalid other block points");
                long remaining = score - other;
                for (Entry entry : entries) {
                    if (entry.points() > remaining) throw new IllegalArgumentException("Block points exceed island score");
                    remaining -= entry.points();
                }
                int unseen = total - entries.size();
                if (remaining < unseen || unseen == 0 && remaining != 0) {
                    throw new IllegalArgumentException("Inconsistent island score");
                }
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
