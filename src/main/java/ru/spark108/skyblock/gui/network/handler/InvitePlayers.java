package ru.spark108.skyblock.gui.network.handler;

import com.google.common.collect.Sets;
import ru.spark108.skyblock.commands.invitation.InviteCommand;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.network.SkyNetwork;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.LoadingResult;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;

import javax.annotation.Nonnull;
import java.util.Set;
import java.util.UUID;

public class InvitePlayers extends PacketHandler<InvitePlayers.Message> {

    public static final CustomPacketPayload.Type<Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("invite_players"));

    public InvitePlayers() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();
        SkyblockSavedData data = SkyblockSavedData.get(player.getCommandSenderWorld());
        Team team = data.getTeam(msg.teamName);

        SkyNetwork network = SkyBlock.getNetwork();
        if (team == null) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_TEAM_NOT_EXIST);
            return;
        }
        if (!PermissionBridge.canManage(player, team, PermissionBridge.Node.INVITES)) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text("missing_permissions"));
            return;
        }

        //noinspection ConstantConditions
        PlayerList playerList = player.getServer().getPlayerList();
        int i = 0;
        for (UUID id : msg.players) {
            if (player.getUUID().equals(id) || team.hasPlayer(id) || team.policy().banned().contains(id) || data.hasInviteFrom(team, id)) {
                continue;
            }

            data.addInvite(team, player, id);
            ServerPlayer toInvite = playerList.getPlayer(id);
            if (toInvite != null) {
                MutableComponent invite = SkyComponents.INFO_INVITED_TO_TEAM0.apply(player.getDisplayName().getString(), team.getName()).withStyle(ChatFormatting.GOLD);
                invite.append(Component.literal("/skyblock accept \"" + team.getName() + "\"").setStyle(Style.EMPTY
                        .withHoverEvent(InviteCommand.COPY_TEXT)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/skyblock accept \"" + team.getName() + "\""))
                        .applyFormat(ChatFormatting.UNDERLINE).applyFormat(ChatFormatting.GOLD)));
                invite.append(SkyComponents.INFO_INVITED_TO_TEAM1.withStyle(ChatFormatting.GOLD));
                toInvite.sendSystemMessage(invite);
            }
            i++;
        }

        network.handleLoadingResult(ctx, LoadingResult.Status.SUCCESS, ComponentBuilder.text("invite_multiple_users", i));
    }

    public record Message(String teamName, Set<UUID> players) implements CustomPacketPayload {

        public static final StreamCodec<RegistryFriendlyByteBuf, InvitePlayers.Message> CODEC = StreamCodec.of(
                ((buffer, msg) -> {
                    buffer.writeUtf(msg.teamName);
                    buffer.writeVarInt(msg.players.size());
                    for (UUID id : msg.players) {
                        buffer.writeUUID(id);
                    }
                }), buffer -> {
                    String teamName = buffer.readUtf();
                    int size = buffer.readVarInt();
                    Set<UUID> ids = Sets.newHashSet();
                    for (int i = 0; i < size; i++) {
                        ids.add(buffer.readUUID());
                    }

                    return new InvitePlayers.Message(teamName, ids);
                }
        );

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return InvitePlayers.TYPE;
        }
    }
}
