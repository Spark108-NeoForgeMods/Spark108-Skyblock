package ru.spark108.skyblock.network;

import com.mojang.authlib.GameProfile;
import ru.spark108.skyblock.data.SkyMeta;
import ru.spark108.skyblock.commands.teleport.IslandTeleports;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.template.TemplateLoader;
import ru.spark108.skyblock.template.TemplateCatalog;
import ru.spark108.skyblock.template.TemplateOffer;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.gui.network.handler.*;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.LoadingResult;
import ru.spark108.skyblock.gui.util.ToggleButtons;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.Optional;
import java.util.UUID;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.item.StructureSaverSettings;
import ru.spark108.skyblock.limits.IslandCounts;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;

public class SkyNetwork extends NetworkX {
    public static final int BLOCK_ROWS = 6;

    private final Map<UUID, Long> lastGuiPermissions = new HashMap<>();
    private final Map<UUID, TemplateCatalog> lastCatalogs = new HashMap<>();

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
        this.register(new UpdateIslandSpawn());
        this.register(new InvitePlayers());
        this.register(new HandleJoinRequests());
        this.register(new LeaveTeam());
        this.register(new RequestTemplateFromServer());
        this.register(new RequestOpenGui());
        this.register(new WelcomeAction());
        this.register(new RequestIslandLimits());
        this.register(new RequestToJoinTeam());
        this.register(new TeleportToTeam());
        this.register(new ToggleStateButtonClick());
        this.register(new UpdateSkyblockSavedData());
        this.register(new UpdateTeam());

        // Island menu: clientbound
        this.register(new OpenGui());
        this.register(new OpenWelcome());
        this.register(new SendLoadingResult());
        this.register(new SendTemplateToClient());
        this.register(new SyncIslandLevel());
        this.register(new SyncIslandLimits());
        this.register(new RequestIslandScore());
        this.register(new SyncIslandScore());
        this.register(new RequestIslandTop());
        this.register(new SyncIslandTop());
        this.register(new RequestIslandBorders());
        this.register(new RequestIslandExpansion());
        this.register(new SyncIslandExpansion());
        this.register(new SyncPermissions());
        this.register(new SyncTeleportTimes());
    }

    @Override
    protected String getVersion() {
        return "24";
    }

    public void updateData(Level level, SkyblockSavedData data) {
        if (!level.isClientSide) {
            for (ServerPlayer player : ((ServerLevel) level).getServer().getPlayerList().getPlayers()) {
                this.updateData(player, data);
            }
        }
    }

    public void updateData(Player player, @Nullable SkyblockSavedData data) {
        if (player instanceof ServerPlayer serverPlayer) {
            SkyblockSavedData saved = data != null ? data : SkyblockSavedData.get(serverPlayer.serverLevel());
            Team current = IslandAccess.team(serverPlayer.serverLevel());
            boolean admin = PermissionBridge.has(serverPlayer, PermissionBridge.Node.ADMIN);
            boolean access = current != null && PermissionBridge.canManage(serverPlayer, current, PermissionBridge.Node.ACCESS);
            // Resolve role and dimension on the server thread, never in the network encoder.
            var snapshot = saved.saveForPlayer(serverPlayer.getUUID(), id -> admin || access && current.getId().equals(id));
            PacketDistributor.sendToPlayer(serverPlayer, new SkyblockDataUpdateHandler.Message(snapshot));
            Team own = saved.getTeam(saved.getOrCreateMetaInfo(serverPlayer).getTeamId());
            if (own != null) this.syncIslandLevel(serverPlayer, own);
            if (current != null && current != own) this.syncIslandLevel(serverPlayer, current);
        }
    }

    public void syncIslandLevel(ServerPlayer player, Team team) {
        if (PermissionBridge.canView(player, team)) {
            PacketDistributor.sendToPlayer(player, new SyncIslandLevel.Message(team.getId(), IslandCounts.score(team.getId())));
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

    public void syncTemplates(ServerPlayer player) {
        TemplateCatalog catalog = TemplateLoader.catalogFor(player);
        if (!catalog.equals(this.lastCatalogs.get(player.getUUID()))) {
            this.lastCatalogs.put(player.getUUID(), catalog);
            PacketDistributor.sendToPlayer(player, new UpdateTemplateNamesHandler.Message(catalog));
        }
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

    public void handleCreateTeam(String name, String shape, Optional<Integer> paletteIndex, boolean allowVisits,
                                 boolean allowJoinRequests, TemplateOffer confirmed) {
        PacketDistributor.sendToServer(new CreateTeamScreenClick.Message(name, shape, paletteIndex, allowVisits, allowJoinRequests, confirmed));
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

    public void updateIslandSpawn(UUID team) {
        PacketDistributor.sendToServer(new UpdateIslandSpawn.Message(team));
    }

    public void handleJoinRequests(UUID team, Set<UUID> players, boolean accept) {
        PacketDistributor.sendToServer(new HandleJoinRequests.Message(team, players, accept));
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
        var template = TemplateLoader.getConfiguredTemplate(name);
        if (template != null) {
            PacketDistributor.sendToPlayer((ServerPlayer) ctx.player(), new SendTemplateToClient.Message(name, template));
        }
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

    public void requestExpansionOffers(UUID team, int page) {
        PacketDistributor.sendToServer(new RequestIslandExpansion.Message(team, page, null, -1));
    }

    public void purchaseExpansion(UUID team, int page, UUID token, int slot) {
        PacketDistributor.sendToServer(new RequestIslandExpansion.Message(team, page, token, slot));
    }

    public void requestIslandBorders(UUID team) {
        PacketDistributor.sendToServer(new RequestIslandBorders.Message(team));
    }

    public void requestIslandTop(int page) {
        PacketDistributor.sendToServer(new RequestIslandTop.Message(page));
    }

    public void requestIslandLevel(UUID team) {
        this.requestIslandScore(team, RequestIslandScore.LEVEL_ONLY);
    }

    public void requestIslandScore(UUID team, int page) {
        PacketDistributor.sendToServer(new RequestIslandScore.Message(team, page));
    }

    public void requestIslandLimits(UUID team, int page) {
        PacketDistributor.sendToServer(new RequestIslandLimits.Message(team, page));
    }

    public void requestOpenGui() {
        PacketDistributor.sendToServer(new RequestOpenGui.Message());
    }

    /** Server thread only. Reuse the menu packet so the HUD can work before the first menu visit. */
    public void syncPermissions(ServerPlayer player) {
        this.syncTemplates(player);
        long mask = PermissionBridge.snapshot(player);
        Long previous = this.lastGuiPermissions.put(player.getUUID(), mask);
        if (previous == null || previous != mask) {
            PacketDistributor.sendToPlayer(player, new SyncPermissions.Message(mask));
            if (previous != null) this.updateData(player, null);
        }
        IslandTeleports.sync(player);
    }

    public void forgetPermissions(ServerPlayer player) {
        this.lastGuiPermissions.remove(player.getUUID());
        this.lastCatalogs.remove(player.getUUID());
    }

    public void openFor(ServerPlayer player) {
        this.syncPermissions(player);
        this.updateData(player, null);
        PacketDistributor.sendToPlayer(player, new OpenGui.Message());
    }
}
