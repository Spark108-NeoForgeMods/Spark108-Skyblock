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
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.limits.IslandRanking;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.WeakHashMap;

public final class RequestIslandTop extends PacketHandler<RequestIslandTop.Message> {
    public static final CustomPacketPayload.Type<Message> TYPE =
            new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("request_island_top"));
    private final Map<ServerPlayer, Integer> lastTick = new WeakHashMap<>();

    public RequestIslandTop() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();
        int tick = player.server.getTickCount();
        Integer previous = lastTick.put(player, tick);
        if (previous != null && previous == tick) return;
        if (!PermissionBridge.has(player, PermissionBridge.Node.OPEN)) return;
        var page = IslandRanking.page(player.server, player, msg.page);
        PacketDistributor.sendToPlayer(player, new SyncIslandTop.Message(page));
    }

    public record Message(int page) implements CustomPacketPayload {
        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> buffer.writeVarInt(msg.page), buffer -> new Message(buffer.readVarInt()));

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
