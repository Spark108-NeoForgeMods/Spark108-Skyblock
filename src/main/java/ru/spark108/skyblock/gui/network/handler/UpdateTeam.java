package ru.spark108.skyblock.gui.network.handler;

import com.google.common.collect.Sets;
import ru.spark108.skyblock.config.common.InventoryConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.events.SkyblockHooks;
import ru.spark108.skyblock.util.RandomUtility;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.util.WorldUtil;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.network.SkyNetwork;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.LoadingResult;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.apache.commons.lang3.tuple.Pair;
import org.moddingx.libx.network.PacketHandler;

import javax.annotation.Nonnull;
import java.util.Set;
import java.util.UUID;

public class UpdateTeam extends PacketHandler<UpdateTeam.Message> {

    public static final CustomPacketPayload.Type<UpdateTeam.Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("update_team"));

    public UpdateTeam() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();
        SkyNetwork network = SkyBlock.getNetwork();

        ServerLevel level = (ServerLevel) player.level();
        SkyblockSavedData data = SkyblockSavedData.get(level);
        Team team = data.getTeam(msg.teamName);
        if (team == null) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_TEAM_NOT_EXIST);
            return;
        }
        if (!PermissionBridge.canManage(player, team, PermissionBridge.Node.MEMBERS)
                || msg.players.isEmpty() || msg.players.stream().anyMatch(id -> data.getTeamFromPlayer(id) != team || team.policy().isOwner(id))) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text("missing_permissions"));
            return;
        }

        PlayerList playerList = level.getServer().getPlayerList();
        Pair<Boolean, Set<ServerPlayer>> result = SkyblockHooks.onManageRemoveFromTeam(player.createCommandSourceStack(), team, msg.players.stream().map(playerList::getPlayer).filter(java.util.Objects::nonNull).toList());
        if (result.getLeft()) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DENIED_REMOVE_PLAYERS_FROM_TEAM);
            return;
        }

        if (team.getName().equalsIgnoreCase(msg.teamName)) {
            for (UUID id : msg.players) {
                if (data.getTeamFromPlayer(id) == team && data.removePlayerFromTeam(id)) {
                    ServerPlayer toRemove = playerList.getPlayer(id);
                    if (toRemove != null) {
                        if (InventoryConfig.dropItems) {
                            RandomUtility.dropInventories(toRemove);
                        }
                        WorldUtil.teleportToIsland(toRemove, data.getSpawn());
                    }
                }
            }
        } else {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text("player_not_in_team"));
            return;
        }

        network.handleLoadingResult(ctx, LoadingResult.Status.SUCCESS, SkyComponents.SUCCESS_REMOVE_MULTIPLE_PLAYERS.apply(msg.players.size(), team.getName()));
    }

    public record Message(String teamName, Set<UUID> players) implements CustomPacketPayload {

        public static final StreamCodec<RegistryFriendlyByteBuf, Message> CODEC = StreamCodec.of(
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
                    return new Message(teamName, ids);
                });

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return UpdateTeam.TYPE;
        }
    }
}
