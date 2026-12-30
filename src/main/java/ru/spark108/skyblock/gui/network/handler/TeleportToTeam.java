package ru.spark108.skyblock.gui.network.handler;

import ru.spark108.skyblock.data.SkyMeta;
import ru.spark108.skyblock.commands.teleport.IslandTeleports;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.util.LoadingResult;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;

import javax.annotation.Nonnull;
import java.util.UUID;

public class TeleportToTeam extends PacketHandler<TeleportToTeam.Message> {

    public static final CustomPacketPayload.Type<TeleportToTeam.Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("teleport_to_team"));

    public TeleportToTeam() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        var result = IslandTeleports.request((ServerPlayer) ctx.player(), msg.team, msg.teleportType, true);
        SkyBlock.getNetwork().handleLoadingResult(ctx, result.accepted() ? LoadingResult.Status.SUCCESS
                : LoadingResult.Status.FAIL, result.message());
    }

    public record Message(UUID team, SkyMeta.TeleportType teleportType) implements CustomPacketPayload {

        public static final StreamCodec<RegistryFriendlyByteBuf, Message> CODEC = StreamCodec.of(
                ((buffer, msg) -> {
                    buffer.writeUUID(msg.team);
                    buffer.writeEnum(msg.teleportType);
                }),
                buffer -> new Message(buffer.readUUID(), buffer.readEnum(SkyMeta.TeleportType.class))
        );

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TeleportToTeam.TYPE;
        }
    }
}
