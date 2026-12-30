package ru.spark108.skyblock.gui.network.handler;

import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.LoadingResult;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.util.WorldUtil;
import ru.spark108.skyblock.util.SkyComponents;

import javax.annotation.Nonnull;
import java.util.UUID;

public final class UpdateIslandSpawn extends PacketHandler<UpdateIslandSpawn.Message> {
    public static final CustomPacketPayload.Type<Message> TYPE =
            new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("update_island_spawn"));

    public UpdateIslandSpawn() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();
        var data = SkyblockSavedData.get(player.level());
        Team team = data.getTeam(msg.team);
        Component error = team == null ? SkyComponents.ERROR_TEAM_NOT_EXIST : WorldUtil.updateIslandSpawn(player, team);
        if (error != null) {
            SkyBlock.getNetwork().handleLoadingResult(ctx, LoadingResult.Status.FAIL, error);
            return;
        }
        // Updating the spawn already broadcasts the refreshed team. Keep the menu open.
        player.displayClientMessage(ComponentBuilder.text("spawn_updated"), true);
    }

    public record Message(UUID team) implements CustomPacketPayload {
        public static final StreamCodec<RegistryFriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> buffer.writeUUID(msg.team), buffer -> new Message(buffer.readUUID()));

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
