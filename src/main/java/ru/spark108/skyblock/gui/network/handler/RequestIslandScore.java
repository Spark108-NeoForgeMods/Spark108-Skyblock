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
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.limits.IslandCounts;
import ru.spark108.skyblock.limits.IslandScore;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class RequestIslandScore extends PacketHandler<RequestIslandScore.Message> {
    public static final CustomPacketPayload.Type<Message> TYPE =
            new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("request_island_score"));

    /** Request just the header when viewing a third island remotely as an administrator. */
    public static final int LEVEL_ONLY = -1;
    private final Map<ServerPlayer, Integer> lastTick = new WeakHashMap<>();

    public RequestIslandScore() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();
        int tick = player.server.getTickCount();
        Integer previous = lastTick.put(player, tick);
        if (previous != null && previous == tick) return;

        var team = SkyblockSavedData.get(player.serverLevel()).getTeam(msg.team);
        if (team == null || team.isSpawn() || !PermissionBridge.canView(player, team)) {
            PacketDistributor.sendToPlayer(player, new SyncIslandScore.Message(msg.team, 0, 0, -2, 0, false, List.of()));
            return;
        }
        if (msg.page == LEVEL_ONLY) {
            SkyBlock.getNetwork().syncIslandLevel(player, team);
            return;
        }
        PacketDistributor.sendToPlayer(player, msg.response(IslandCounts.breakdown(team.getId())));
    }

    public record Message(UUID team, int page) implements CustomPacketPayload {
        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> {
                    buffer.writeUUID(msg.team);
                    buffer.writeVarInt(msg.page);
                }, buffer -> new Message(buffer.readUUID(), buffer.readVarInt()));

        SyncIslandScore.Message response(IslandScore score) {
            int total = score.entries().size();
            int size = SyncIslandScore.PAGE_SIZE;
            int current = Math.clamp(page, 0, (total - 1) / size);
            int start = current * size;
            int end = start + Math.min(size, total - start);
            var entries = score.entries().subList(start, end).stream()
                    .map(line -> new SyncIslandScore.Entry(line.block(), line.count(), line.unit())).toList();
            return new SyncIslandScore.Message(team, current, total, score.total(), score.other(), true, entries);
        }

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
