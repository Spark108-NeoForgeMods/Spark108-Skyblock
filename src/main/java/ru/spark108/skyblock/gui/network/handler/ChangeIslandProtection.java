package ru.spark108.skyblock.gui.network.handler;

import ru.spark108.skyblock.gui.permissions.PermissionBridge;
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
import ru.spark108.skyblock.protection.ProtectionCommands;
import ru.spark108.skyblock.util.SkyComponents;

import javax.annotation.Nonnull;
import java.util.UUID;

public final class ChangeIslandProtection extends PacketHandler<ChangeIslandProtection.Message> {
    public static final CustomPacketPayload.Type<Message> TYPE =
            new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("change_island_protection"));

    public ChangeIslandProtection() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();
        if (!PermissionBridge.has(player, PermissionBridge.Node.OPEN)) {
            SkyBlock.getNetwork().handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text("missing_permissions"));
            return;
        }

        SkyblockSavedData data = SkyblockSavedData.get(player.level());
        Team team = data.getTeam(msg.team);
        Component failure;
        if (team == null) {
            failure = SkyComponents.ERROR_TEAM_NOT_EXIST;
        } else if (!PermissionBridge.canManage(player, team, PermissionBridge.protectionAction(msg.action))) {
            failure = ComponentBuilder.text("missing_permissions");
        } else {
            long before = team.getLastChanged();
            failure = ProtectionCommands.applyFromGui(player, msg.team, msg.action, msg.argument, msg.enabled);
            // Team.updateLastChanged already broadcasts the new snapshot to all players.
            if (failure == null && team.getLastChanged() != before && data.getLevel() != null) return;
        }

        // A refusal, repeated request or ejection may leave the policy unchanged.
        SkyBlock.getNetwork().updateData(player, data);
        if (failure != null) {
            SkyBlock.getNetwork().handleLoadingResult(ctx, LoadingResult.Status.FAIL, failure);
        }
    }

    public record Message(UUID team, String action, String argument, boolean enabled) implements CustomPacketPayload {
        public static final StreamCodec<RegistryFriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> {
                    buffer.writeUUID(msg.team);
                    buffer.writeUtf(msg.action, 12);
                    buffer.writeUtf(msg.argument, 36);
                    buffer.writeBoolean(msg.enabled);
                }, buffer -> new Message(buffer.readUUID(), buffer.readUtf(12), buffer.readUtf(36), buffer.readBoolean()));

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
