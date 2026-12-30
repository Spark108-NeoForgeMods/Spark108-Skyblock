package ru.spark108.skyblock.gui.network.handler;

import net.minecraft.core.registries.BuiltInRegistries;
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
import ru.spark108.skyblock.limits.LimitRules;
import ru.spark108.skyblock.protection.IslandAccess;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class RequestIslandLimits extends PacketHandler<RequestIslandLimits.Message> {
    public static final CustomPacketPayload.Type<Message> TYPE =
            new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("request_island_limits"));

    // Main thread only. Avoid retaining disconnected players for the lifetime of the server.
    private final Map<ServerPlayer, Integer> lastTick = new WeakHashMap<>();

    public RequestIslandLimits() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();
        int tick = player.server.getTickCount();
        Integer previous = lastTick.put(player, tick);
        if (previous != null && previous == tick) return;

        var level = player.serverLevel();
        var team = SkyblockSavedData.get(level).getTeam(msg.team);
        if (team == null || team.isSpawn() || !PermissionBridge.canView(player, team)) {
            PacketDistributor.sendToPlayer(player, new SyncIslandLimits.Message(msg.team, 0, 0, null, false, List.of()));
            return;
        }

        // LimitRules preserves registry ID order. Only read the counters on the requested page.
        var rules = LimitRules.all(player.server);
        int page = msg.clampedPage(rules.size());
        var chunk = IslandAccess.team(level) == team ? player.chunkPosition() : null;
        var entries = rules.entrySet().stream()
                .skip((long) page * SyncIslandLimits.PAGE_SIZE)
                .limit(SyncIslandLimits.PAGE_SIZE)
                .map(rule -> {
                    var block = rule.getKey();
                    var limit = rule.getValue();
                    return new SyncIslandLimits.Entry(BuiltInRegistries.BLOCK.getKey(block),
                            chunk == null ? -1 : IslandCounts.used(level, chunk, block), limit.chunk(),
                            IslandCounts.used(player.server, team, block), limit.island());
                }).toList();
        PacketDistributor.sendToPlayer(player, new SyncIslandLimits.Message(msg.team, page, rules.size(), chunk, true, entries));
    }

    public record Message(UUID team, int page) implements CustomPacketPayload {
        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> {
                    buffer.writeUUID(msg.team);
                    buffer.writeVarInt(msg.page);
                }, buffer -> new Message(buffer.readUUID(), buffer.readVarInt()));

        int clampedPage(int total) {
            return total == 0 ? 0 : Math.clamp(page, 0, (total - 1) / SyncIslandLimits.PAGE_SIZE);
        }

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
