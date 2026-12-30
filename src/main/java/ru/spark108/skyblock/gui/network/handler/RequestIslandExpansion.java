package ru.spark108.skyblock.gui.network.handler;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.protection.IslandExpansion;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class RequestIslandExpansion extends PacketHandler<RequestIslandExpansion.Message> {
    public static final CustomPacketPayload.Type<Message> TYPE =
            new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("request_island_expansion"));
    private final Map<ServerPlayer, Integer> lastTick = new WeakHashMap<>();

    public RequestIslandExpansion() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();
        int tick = player.server.getTickCount();
        Integer last = lastTick.put(player, tick);
        if (last != null && last == tick) return;
        var page = msg.token == null ? IslandExpansion.browse(player, msg.team, msg.page)
                : IslandExpansion.buy(player, msg.team, msg.page, msg.token, msg.slot);
        PacketDistributor.sendToPlayer(player, new SyncIslandExpansion.Message(page));
    }

    /** The client supplies only a position on the server's quoted page, never a price or a radius. */
    public record Message(UUID team, int page, @Nullable UUID token, int slot) implements CustomPacketPayload {
        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> {
                    buffer.writeUUID(msg.team);
                    buffer.writeVarInt(msg.page);
                    buffer.writeNullable(msg.token, (buf, id) -> buf.writeUUID(id));
                    if (msg.token != null) buffer.writeVarInt(msg.slot);
                }, buffer -> {
                    UUID team = buffer.readUUID();
                    int page = buffer.readVarInt();
                    UUID token = buffer.readNullable(buf -> buf.readUUID());
                    return new Message(team, page, token, token == null ? -1 : buffer.readVarInt());
                });

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
