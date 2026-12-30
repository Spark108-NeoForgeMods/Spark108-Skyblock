package ru.spark108.skyblock.gui.network.handler;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.compat.worldedit.IslandWorldEdit;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.protection.ProtectionCommands;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class RequestIslandBorders extends PacketHandler<RequestIslandBorders.Message> {
    public static final CustomPacketPayload.Type<Message> TYPE =
            new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("request_island_borders"));
    private final Map<ServerPlayer, Integer> lastTick = new WeakHashMap<>();

    public RequestIslandBorders() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();
        int tick = player.server.getTickCount();
        Integer last = lastTick.get(player);
        if (last != null && tick - last < 5) return;
        lastTick.put(player, tick);

        var level = player.serverLevel();
        var team = SkyblockSavedData.get(level).getTeam(msg.team);
        if (team == null || !PermissionBridge.canView(player, team)) return;
        ProtectionCommands.showBounds(player.createCommandSourceStack(), team);
        if (!ModList.get().isLoaded("worldedit")) return;

        var bounds = IslandAccess.bounds(team);
        if (!bounds.limited() || bounds.radius() <= 0) return;
        if (IslandAccess.team(level) != team) {
            player.displayClientMessage(ComponentBuilder.text("protection.show_here"), true);
            return;
        }
        try {
            IslandWorldEdit.select(player, bounds.selection(level.getMinBuildHeight(), level.getMaxBuildHeight()));
        } catch (RuntimeException | LinkageError failure) {
            SkyBlock.getLogger().warn("Could not select island {} in WorldEdit", team.getId(), failure);
        }
    }

    public record Message(UUID team) implements CustomPacketPayload {
        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> buffer.writeUUID(msg.team), buffer -> new Message(buffer.readUUID()));

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
