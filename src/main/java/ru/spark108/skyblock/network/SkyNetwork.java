package ru.spark108.skyblock.network;

import com.mojang.authlib.GameProfile;
import ru.spark108.skyblock.data.SkyMeta;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.template.TemplateLoader;
import ru.spark108.skyblock.util.WorldUtil;
import ru.spark108.skyblock.gui.network.handler.*;
import ru.spark108.skyblock.gui.util.LoadingResult;
import ru.spark108.skyblock.gui.util.ToggleButtons;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.Optional;
import java.util.UUID;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.item.StructureSaverSettings;
import ru.spark108.skyblock.util.RandomUtility;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import org.moddingx.libx.mod.ModX;
import org.moddingx.libx.network.NetworkX;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SkyNetwork extends NetworkX {

    public SkyNetwork(ModX mod) {
        super(mod);

        // send to server
        this.register(new SaveStructureHandler());
        this.register(new DeleteTagsHandler());
        this.register(new CreateSkyblockDumpHandler());
        this.register(new GiveItemHandler());
        this.register(new UpdateStructureSaverTypeHandler());
        this.register(new UpdateStructureSaverSettingsHandler());

        // send to client
        this.register(new SkyblockDataUpdateHandler());
        this.register(new ProfilesUpdateHandler());
        this.register(new UpdateTemplateNamesHandler());
        this.register(new ExportErrorHandler());

        // Island menu: serverbound
        this.register(new AnswerInvitation());
        this.register(new ChangeIslandProtection());
        this.register(new ChangeIslandWorld());
        this.register(new CreateTeamScreenClick());
        this.register(new DeleteTeam());
        this.register(new EditSpawns());
        this.register(new InvitePlayers());
        this.register(new HandleJoinRequests());
        this.register(new LeaveTeam());
        this.register(new RemoveSpawns());
        this.register(new RequestTemplateFromServer());
        this.register(new RequestOpenGui());
        this.register(new RequestToJoinTeam());
        this.register(new TeleportToTeam());
        this.register(new ToggleStateButtonClick());
        this.register(new UpdateSkyblockSavedData());
        this.register(new UpdateTeam());

        // Island menu: clientbound
        this.register(new OpenGui());
        this.register(new SendLoadingResult());
        this.register(new SendTemplateToClient());
        this.register(new SyncPermissions());
    }

    @Override
    protected String getVersion() {
        return "15";
    }

    public void updateData(Level level, SkyblockSavedData data) {
        if (!level.isClientSide) {
            for (ServerPlayer player : ((ServerLevel) level).getServer().getPlayerList().getPlayers()) {
                this.updateData(player, data);
            }
        }
    }

    public void updateData(Player player, @Nullable SkyblockSavedData data) {
        if (!player.getCommandSenderWorld().isClientSide) {
            SkyblockDataUpdateHandler.Message msg = new SkyblockDataUpdateHandler.Message(data != null ? data : SkyblockSavedData.get(player.getCommandSenderWorld()), player.getGameProfile().getId());
            PacketDistributor.sendToPlayer((ServerPlayer) player, msg);
        }
    }

    public void deleteTags() {
        PacketDistributor.sendToServer(new DeleteTagsHandler.Message());
    }

    public void createSkyblockDump(boolean includeConfigs, boolean includeTemplates, boolean includeLevelDat, boolean includeLog, boolean includeCrashReport, boolean includeSkyBlockWorldData) {
        PacketDistributor.sendToServer(new CreateSkyblockDumpHandler.Message(includeConfigs, includeTemplates, includeLevelDat, includeLog, includeCrashReport, includeSkyBlockWorldData));
    }

    public void saveStructure(ItemStack stack, StructureSaverSettings settings) {
        PacketDistributor.sendToServer(new SaveStructureHandler.Message(stack, settings));
    }

    public void giveItem(Item item) {
        PacketDistributor.sendToServer(new GiveItemHandler.Message(item));
    }

    public void changeStructureSaverType(ItemStack stack, StructureSaverSettings.Type type) {
        PacketDistributor.sendToServer(new UpdateStructureSaverTypeHandler.Message(stack, type));
    }

    public void updateStructureSaverSettings(ItemStack stack, StructureSaverSettings settings) {
        PacketDistributor.sendToServer(new UpdateStructureSaverSettingsHandler.Message(stack, settings));
    }

    public void updateProfiles(Player player) {
        if (player.getCommandSenderWorld().isClientSide) {
            return;
        }

        this.sendProfilesInBatches((ServerPlayer) player, RandomUtility.getGameProfiles((ServerLevel) player.getCommandSenderWorld()));
    }

    public void updateProfiles(Level level) {
        if (level.isClientSide) {
            return;
        }

        Set<GameProfile> gameProfiles = RandomUtility.getGameProfiles((ServerLevel) level);
        this.sendProfilesInBatches(null, gameProfiles);
    }

    public void updateTemplateNames(Player player, List<String> names) {
        if (player.level().isClientSide) {
            return;
        }

        PacketDistributor.sendToPlayer((ServerPlayer) player, new UpdateTemplateNamesHandler.Message(names));
    }

    public void updateTemplateNames(List<String> names) {
        PacketDistributor.sendToAllPlayers(new UpdateTemplateNamesHandler.Message(names));
    }

    private void sendProfilesInBatches(ServerPlayer player, Set<GameProfile> allGameProfiles) {
        final int batchSize = 1000;
        Set<GameProfile> currentBatch = new HashSet<>(batchSize);

        for (GameProfile profile : allGameProfiles) {
            currentBatch.add(profile);

            if (currentBatch.size() == batchSize) {
                this.sendProfileBatch(player, currentBatch);
                currentBatch.clear();
            }
        }

        // send any remaining profiles in the last batch
        if (!currentBatch.isEmpty()) {
            this.sendProfileBatch(player, currentBatch);
        }
    }

    private void sendProfileBatch(ServerPlayer player, Set<GameProfile> profiles) {
        ProfilesUpdateHandler.Message msg = new ProfilesUpdateHandler.Message(profiles);
        if (player == null) {
            PacketDistributor.sendToAllPlayers(msg);
        } else {
            PacketDistributor.sendToPlayer(player, msg);
        }
    }

    public void handleCreateTeam(String name, String shape, Optional<Integer> paletteIndex, boolean allowVisits, boolean allowJoinRequests) {
        PacketDistributor.sendToServer(new CreateTeamScreenClick.Message(name, shape, paletteIndex, allowVisits, allowJoinRequests));
    }

    public void handleKickPlayers(String teamName, Set<UUID> players) {
        PacketDistributor.sendToServer(new UpdateTeam.Message(teamName, players));
    }

    public void deleteTeam(Team team) {
        PacketDistributor.sendToServer(new DeleteTeam.Message(team.getId()));
    }

    public void handleInvitePlayers(String teamName, Set<UUID> players) {
        PacketDistributor.sendToServer(new InvitePlayers.Message(teamName, players));
    }

    public void handleInvitationAnswer(String teamName, AnswerInvitation.Type type) {
        PacketDistributor.sendToServer(new AnswerInvitation.Message(teamName, type));
    }

    public void handleEditSpawns(UUID team, EditSpawns.Type type, BlockPos pos, WorldUtil.SpawnDirection direction) {
        PacketDistributor.sendToServer(new EditSpawns.Message(team, type, pos, direction));
    }

    public void handleJoinRequests(UUID team, Set<UUID> players, boolean accept) {
        PacketDistributor.sendToServer(new HandleJoinRequests.Message(team, players, accept));
    }

    public void handleRemoveSpawns(UUID team, Set<BlockPos> positions) {
        PacketDistributor.sendToServer(new RemoveSpawns.Message(team, positions));
    }

    public void leaveTeam(Player player) {
        this.leaveTeam(player.getGameProfile().getId());
    }

    public void leaveTeam(UUID player) {
        PacketDistributor.sendToServer(new LeaveTeam.Message(player));
    }

    public void handleLoadingResult(IPayloadContext ctx, LoadingResult.Status result, Component reason) {
        PacketDistributor.sendToPlayer((ServerPlayer) ctx.player(), new SendLoadingResult.Message(result, reason));
    }

    public void requestTemplateFromServer(String name) {
        PacketDistributor.sendToServer(new RequestTemplateFromServer.Message(name));
    }

    public void sendTemplateToClient(IPayloadContext ctx, String name) {
        PacketDistributor.sendToPlayer((ServerPlayer) ctx.player(), new SendTemplateToClient.Message(name, TemplateLoader.getConfiguredTemplate(name)));
    }

    public void teleportToSpawn() {
        this.teleportToTeam(SkyblockSavedData.SPAWN_ID, SkyMeta.TeleportType.SPAWN);
    }

    public void teleportToTeam(Team team, SkyMeta.TeleportType teleportType) {
        this.teleportToTeam(team.getId(), teleportType);
    }

    public void teleportToTeam(UUID team, SkyMeta.TeleportType teleportType) {
        PacketDistributor.sendToServer(new TeleportToTeam.Message(team, teleportType));
    }

    public void requestToJoinTeam(Team team) {
        this.requestToJoinTeam(team.getId());
    }

    public void requestToJoinTeam(UUID team) {
        PacketDistributor.sendToServer(new RequestToJoinTeam.Message(team));
    }

    public void toggleState(Team team, ToggleButtons.Type type) {
        this.toggleState(team.getId(), type);
    }

    public void toggleState(UUID team, ToggleButtons.Type type) {
        PacketDistributor.sendToServer(new ToggleStateButtonClick.Message(team, type));
    }

    public void changeIslandProtection(UUID team, String action, String argument, boolean enabled) {
        PacketDistributor.sendToServer(new ChangeIslandProtection.Message(team, action, argument, enabled));
    }

    public void changeIslandWorld(UUID team, ResourceLocation dimension, String action, String value) {
        PacketDistributor.sendToServer(new ChangeIslandWorld.Message(team, dimension, action, value));
    }

    public void updateSkyblockSavedData() {
        PacketDistributor.sendToServer(new UpdateSkyblockSavedData.Message());
    }

    public void requestOpenGui() {
        PacketDistributor.sendToServer(new RequestOpenGui.Message());
    }

    public void openFor(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new SyncPermissions.Message(ru.spark108.skyblock.gui.permissions.PermissionBridge.snapshot(player)));
        PacketDistributor.sendToPlayer(player, new OpenGui.Message());
    }
}
