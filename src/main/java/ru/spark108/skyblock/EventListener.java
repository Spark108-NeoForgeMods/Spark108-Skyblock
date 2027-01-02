package ru.spark108.skyblock;

import com.mojang.authlib.GameProfile;
import ru.spark108.skyblock.api.SkyBlockAPI;
import ru.spark108.skyblock.client.GameProfileCache;
import ru.spark108.skyblock.commands.CreateCommand;
import ru.spark108.skyblock.commands.LeaveCommand;
import ru.spark108.skyblock.commands.helper.*;
import ru.spark108.skyblock.commands.invitation.AcceptCommand;
import ru.spark108.skyblock.commands.invitation.DeclineCommand;
import ru.spark108.skyblock.commands.invitation.InviteCommand;
import ru.spark108.skyblock.commands.invitation.JoinCommand;
import ru.spark108.skyblock.commands.operator.GenerateCommand;
import ru.spark108.skyblock.commands.operator.ManageCommand;
import ru.spark108.skyblock.commands.team.TeamCommandBase;
import ru.spark108.skyblock.commands.teleport.HomeCommand;
import ru.spark108.skyblock.commands.teleport.SpawnCommand;
import ru.spark108.skyblock.commands.teleport.VisitCommand;
import ru.spark108.skyblock.compat.CadmusCompat;
import ru.spark108.skyblock.compat.infiniverse.InfiniverseCompat;
import ru.spark108.skyblock.protection.SpawnProtection;
import ru.spark108.skyblock.config.common.*;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.data.TemplateData;
import ru.spark108.skyblock.events.SkyblockChangeDimensionEvent;
import ru.spark108.skyblock.gui.GuiCommand;
import ru.spark108.skyblock.limits.TopCommand;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.registration.ModAttachmentTypes;
import ru.spark108.skyblock.template.TemplateLoader;
import ru.spark108.skyblock.util.RandomUtility;
import ru.spark108.skyblock.util.SkyPaths;
import ru.spark108.skyblock.util.WorldUtil;
import ru.spark108.skyblock.welcome.WelcomeConfig;
import ru.spark108.skyblock.welcome.WelcomeService;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.moddingx.libx.event.ConfigLoadedEvent;

import java.util.NoSuchElementException;
import java.util.Set;

@EventBusSubscriber(modid = SkyBlock.MOD_ID)
public class EventListener {

    private static final String SPAWNED_TAG = "alreadySpawned";

    @SubscribeEvent
    public static void resourcesReload(OnDatapackSyncEvent event) {
        if (event.getPlayer() != null) {
            return;
        }

        SkyPaths.generateDefaultFiles(event.getPlayerList().getServer());
        TemplateLoader.updateTemplates();
        event.getPlayerList().getPlayers().forEach(SkyBlock.getNetwork()::syncTemplates);
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(LocateCommand.register());
        for (String alias : SkyBlock.COMMAND_ALIASES) {
            var root = Commands.literal(alias)
                    .requires(source -> SkyBlockAPI.teamManagementEnabled())
                    .executes(GuiCommand::open)
                    .then(GuiCommand.register())
                    .then(WelcomeService.command())
                    .then(TopCommand.register())
                    .then(AcceptCommand.register())
                    .then(CreateCommand.register())
                    .then(DeclineCommand.register())
                    .then(HomeCommand.register())
                    .then(InviteCommand.register())
                    .then(JoinCommand.register())
                    .then(LeaveCommand.register())
                    .then(ListCommand.register())
                    .then(SpawnCommand.register())
                    .then(SpawnsCommand.register())
                    .then(TeamCommandBase.register())
                    .then(ru.spark108.skyblock.protection.ProtectionCommands.register())
                    .then(ru.spark108.skyblock.world.WorldCommands.register())
                    .then(ru.spark108.skyblock.limits.LimitCommands.register())
                    .then(VisitCommand.register());
            if (!alias.equals("sky")) {
                root.then(ConvertCommand.register()).then(GenerateCommand.register())
                        .then(InventoryCommand.register()).then(ManageCommand.register());
            }
            event.getDispatcher().register(root);
        }
        event.getDispatcher().register(Commands.literal("skydev")
                .requires(PermissionManager.INSTANCE::mayExecuteOpCommand)
                .then(ConvertCommand.register())
                .then(GenerateCommand.register())
                .then(InventoryCommand.register())
                .then(ManageCommand.register()));

        if (ModList.get().isLoaded(CadmusCompat.MODID)) {
            event.getDispatcher().register(CadmusCompat.spawnProtectionCommand());
        }
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof LightningBolt lightning && event.getLevel() instanceof ServerLevel level) {
            if (WorldUtil.isSkyblock(level)) {
                BlockPos pos = BlockPos.containing(lightning.getX(), level.getSeaLevel(), lightning.getZ());
                level.findLightningRod(pos).ifPresent(rod -> lightning.moveTo(Vec3.atBottomCenterOf(rod)));
            }
            if (SpawnProtectionConfig.blockFire && SpawnProtection.active(level, lightning.blockPosition())) {
                event.setCanceled(true);
            }
        }
    }

    // In 1.21.1 PlayerList resolves the saved dimension immediately after the player data is loaded.
    @SubscribeEvent
    public static void onPlayerLoad(PlayerEvent.LoadFromFile event) {
        if (event.getEntity() instanceof ServerPlayer player && InfiniverseCompat.useInfiniverse()
                && WorldUtil.isSkyblock(player.level())) {
            SkyblockSavedData data = SkyblockSavedData.get(player.level());
            Team team = data.getTeamFromPlayer(player);
            if (team != null) {
                data.restoreTeamDimensions(team);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        SkyBlock.getNetwork().forgetPermissions(player);
        WelcomeService.forget(player);
        if (InfiniverseCompat.useInfiniverse() && WorldUtil.isSkyblock(player.level())) {
            Team team = SkyblockSavedData.get(player.level()).getTeamFromPlayer(player);
            if (team != null) {
                team.setLastSeen(player.server.overworld().getGameTime());
            }
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkyBlock.getNetwork().syncPermissions(player);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        // LuckPerms grants and context changes can arrive while a player stays on the island.
        if (server.getTickCount() % 40 == 0) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                SkyBlock.getNetwork().syncPermissions(player);
                WelcomeService.refresh(player);
            }
        }
        if (WorldConfig.DimensionPerTeam.idleTimeout > 0
                && server.getTickCount() % WorldConfig.DimensionPerTeam.unloadCheckInterval == 0
                && InfiniverseCompat.useInfiniverse() && WorldUtil.isSkyblock(server.overworld())) {
            SkyblockSavedData.get(server.overworld()).unloadIdleDimensions();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        SkyblockSavedData data = SkyblockSavedData.get(level);
        Team island = data.getTeamFromPlayer(player);
        SkyBlock.getNetwork().syncPermissions(player);
        SkyBlock.getNetwork().updateData(player, data);
        SkyBlock.getNetwork().updateProfiles(level);
        WelcomeService.join(player, data, player.getPersistentData().getBoolean(SPAWNED_TAG));
        if (WorldUtil.isSkyblock(level) && SkyBlockAPI.isSpawnTeleportEnabled()) {
            GameProfileCache.addProfiles(Set.of(player.getGameProfile()));

            if (WorldConfig.DimensionPerTeam.enabled && !ModList.get().isLoaded(InfiniverseCompat.MODID) && player.hasPermissions(Commands.LEVEL_GAMEMASTERS)) {
                player.sendSystemMessage(Component.translatable("infiniverse.spark108_skyblock.not_loaded").withStyle(ChatFormatting.RED));
            }

            // A lost first-login marker must never reset an island member's inventory or team.
            if (island != null || data.hasPlayerTeam(player)) {
                player.getPersistentData().putBoolean(SPAWNED_TAG, true);
                if (island == null) {
                    SkyBlock.getLogger().warn("Multiple island memberships for {} without a valid team ID", player.getUUID());
                }
                return;
            }
            Team spawn = data.getSpawn();
            if (player.getPersistentData().getBoolean(SPAWNED_TAG)) {
                if (!spawn.hasPlayer(player)) {
                    if (InventoryConfig.dropItems) {
                        RandomUtility.dropInventories(player);
                    }

                    WorldUtil.teleportToIsland(player, spawn);
                    data.addPlayerToTeam(SkyblockSavedData.SPAWN_ID, player);
                    SkyBlock.getLogger().info("Put {} back into spawn team.", player.getDisplayName());
                }

                return;
            }
            player.getPersistentData().putBoolean(SPAWNED_TAG, true);
            data.getOrCreateMetaInfo(player);

            if (InventoryConfig.clearInitialInventory) {
                player.getInventory().clearContent();
            }

            SkyBlock.getLogger().info("First time {} joined. Putting into spawn team.", player.getDisplayName().getString());
            data.addPlayerToTeam(spawn, player);
            try {
                // the world spawn is always in the spawn dimension, the island is in another dimension if teams have their own
                if (!InfiniverseCompat.useInfiniverse()) {
                    //noinspection OptionalGetWithoutIsPresent
                    TemplatesConfig.Spawn spawnPos = !spawn.getDefaultPossibleSpawns().isEmpty() ?
                            spawn.getDefaultPossibleSpawns().stream().findFirst().get() :
                            spawn.getPossibleSpawns().stream().findFirst().get();

                    level.setDefaultSpawnPos(spawnPos.pos(), spawnPos.direction().getYRot());
                }
            } catch (NoSuchElementException e) {
                throw new IllegalStateException("No possible spawn point set for spawn", e);
            }

            WorldUtil.teleportToIsland(player, spawn);
        }
    }

    @SubscribeEvent
    public static void clonePlayer(PlayerEvent.Clone event) {
        Player newPlayer = event.getEntity();
        CompoundTag newData = newPlayer.getPersistentData();

        Player oldPlayer = event.getOriginal();
        CompoundTag oldData = oldPlayer.getPersistentData();

        newData.putBoolean(SPAWNED_TAG, oldData.getBoolean(SPAWNED_TAG));
    }

    @SubscribeEvent
    public static void onTravelToDimension(EntityTravelToDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (!InfiniverseCompat.useInfiniverse()) {
                return;
            }

            ResourceKey<Level> dimension = player.level().dimension();

            ResourceKey<Level> originalDimension;
            if (dimension == Team.SPAWN_LEVEL_KEY) {
                originalDimension = SpawnConfig.spawnDimension;
            } else if (!dimension.location().getNamespace().equals(SkyBlock.MOD_ID)) {
                originalDimension = dimension;
            } else {
                String dimensionPath = dimension.location().getPath();
                String normalizedDimensionName = dimensionPath.replaceFirst("[0-9a-fA-F]{32}_", "");
                originalDimension = switch(normalizedDimensionName) {
                    case "main" -> SpawnConfig.spawnDimension;
                    case "overworld" -> Level.OVERWORLD;
                    case "nether" -> Level.NETHER;
                    default -> dimension;
                };
            }

            player.setData(ModAttachmentTypes.data, originalDimension);
        }
    }

    @SubscribeEvent
    public static void onChangeDimension(SkyblockChangeDimensionEvent event) {
        event.setDimension(WorldUtil.resolveTeamDimension(event.getPlayer(), event.getDimension()));
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.getEntity().level().isClientSide) {
            ServerPlayer player = (ServerPlayer) event.getEntity();
            BlockPos pos = player.getRespawnPosition();

            ServerLevel level = (ServerLevel) player.level();

            if (!WorldUtil.isSkyblock(level)) {
                return;
            }

            if (pos == null || !level.getBlockState(pos).is(BlockTags.BEDS) && !level.getBlockState(pos).is(Blocks.RESPAWN_ANCHOR)) {
                SkyblockSavedData data = SkyblockSavedData.get(level);
                Team team = data.getTeamFromPlayer(player);
                if (team == null || WorldUtil.tryTeleportToIsland(player, team) != null) {
                    WorldUtil.teleportToIsland(player, data.getSpawn());
                }
            }
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        SkyPaths.generateDefaultFiles(server);

        if (WorldUtil.isSkyblock(server.overworld())) {
            WelcomeConfig.register(server);
            SkyBlock.getLogger().info("Successfully loaded [Spark108] SkyBlock!");
            TemplateLoader.updateTemplates();
            server.getPlayerList().getPlayers().forEach(SkyBlock.getNetwork()::syncTemplates);
            TemplateData.get(server.overworld());

            Set<GameProfile> profiles = RandomUtility.getGameProfiles(server.overworld());
            GameProfileCache.addProfiles(profiles);

            SkyblockSavedData data = SkyblockSavedData.get(server.overworld());
            if (InfiniverseCompat.useInfiniverse()) {
                data.restoreInfiniverseDimensions(server);
            } else if (WorldConfig.DimensionPerTeam.enabled) {
                SkyBlock.getLogger().warn("Infiniverse is missing. New islands will share a dimension.");
            }

            if (SkyBlockAPI.isSpawnTeleportEnabled()) {
                data.getSpawn();
            }
            data.getSpawnOption().ifPresent(spawn -> SpawnProtection.bind(data, spawn));
        }
    }

    @SubscribeEvent
    public static void onTabListName(PlayerEvent.TabListNameFormat event) {
        if (!CustomizationConfig.showTeamInTabList) {
            return;
        }

        Player player = event.getEntity();
        Team team = SkyblockSavedData.get(player.level()).getTeamFromPlayer(player);
        if (team != null) {
            MutableComponent name = (MutableComponent) player.getDisplayName();
            Style style = name.getStyle();
            if (style.getColor() == null) {
                style.withColor(ChatFormatting.WHITE);
            }
            MutableComponent teamName = Component.literal(team.getName()).withStyle(ChatFormatting.AQUA);
            event.setDisplayName(Component.empty()
                    .append(Component.literal("[").withStyle(style))
                    .append(teamName.withStyle(ChatFormatting.AQUA))
                    .append(Component.literal("] ").withStyle(style))
                    .append(name.withStyle(style))
            );
        } else {
            event.setDisplayName(null);
        }
    }

    @SubscribeEvent
    public static void onConfigChange(ConfigLoadedEvent event) {
        if (event.getConfigClass() == TemplatesConfig.class && event.getReason() != ConfigLoadedEvent.LoadReason.SHADOW) {
            TemplateLoader.updateTemplates();
        }

        if (event.getConfigClass() == PermissionsConfig.class) {
            if (PermissionsConfig.forceSkyblockCheck) {
                SkyBlock.getLogger().warn("'forceSkyblockCheck' is enabled");
            }
        }

        if (event.getConfigClass() == WorldConfig.class || event.getConfigClass() == DimensionsConfig.class || event.getConfigClass() == SpawnConfig.class) {
            int overworldCenterBiomesRadius = DimensionsConfig.Overworld.centeredBiomes.stream()
                    .mapToInt(DimensionsConfig.UnregisteredCenterBiome::radius)
                    .sum();

            int netherCenterBiomesRadius = DimensionsConfig.Nether.centeredBiomes.stream()
                    .mapToInt(DimensionsConfig.UnregisteredCenterBiome::radius)
                    .sum();

            if (SpawnConfig.spawnDimension == Level.OVERWORLD && overworldCenterBiomesRadius > WorldConfig.islandDistance) {
                SkyBlock.getLogger().warn("The overworld center biomes radius is higher than the island distance. This will result in unwanted behaviour.");
            }

            if (SpawnConfig.spawnDimension == Level.NETHER && netherCenterBiomesRadius > WorldConfig.islandDistance) {
                SkyBlock.getLogger().warn("The nether center biomes radius is higher than the island distance. This will result in unwanted behaviour.");
            }
        }
    }
}
