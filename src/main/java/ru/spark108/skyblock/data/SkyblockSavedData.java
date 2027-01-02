package ru.spark108.skyblock.data;

import com.google.common.collect.Lists;
import com.google.common.collect.Sets;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.client.GameProfileCache;
import ru.spark108.skyblock.compat.CadmusCompat;
import ru.spark108.skyblock.compat.infiniverse.InfiniverseCompat;
import ru.spark108.skyblock.limits.IslandCounts;
import ru.spark108.skyblock.protection.SpawnProtection;
import ru.spark108.skyblock.config.common.InventoryConfig;
import ru.spark108.skyblock.config.common.SpawnConfig;
import ru.spark108.skyblock.config.common.TemplatesConfig;
import ru.spark108.skyblock.config.common.WorldConfig;
import ru.spark108.skyblock.config.values.TemplateSurroundingBlocks;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.template.ConfiguredTemplate;
import ru.spark108.skyblock.template.TemplateAccess;
import ru.spark108.skyblock.template.TemplateLoader;
import ru.spark108.skyblock.util.*;
import ru.spark108.skyblock.world.IslandPos;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.fml.ModList;
import org.apache.commons.lang3.tuple.Pair;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Predicate;

/*
 * Credits go to Botania authors
 * https://github.com/VazkiiMods/Botania/blob/1.16.x-forge/src/main/java/vazkii/botania/common/world/SkyblockSavedData.java
 */
@SuppressWarnings({"unused", "UnusedReturnValue"})
public abstract class SkyblockSavedData extends SavedData {

    public static final String ISLANDS = "islands";
    public static final String ISLAND = "island";
    public static final String META_INFO = "meta_information";
    public static final String PLAYER = "player";
    public static final String META = "meta";
    public static final String SPIRAL_STATE = "spiral_state";

    private static final String NAME = "spark108_skyblock/main";
    private static SkyblockSavedData clientInstance;
    public static final UUID SPAWN_ID = Util.NIL_UUID;

    protected final TeamRegistry registry = new TeamRegistry();
    protected final ConcurrentMap<UUID, SkyMeta> metaInfo = new ConcurrentHashMap<>();
    private boolean clientSnapshot;

    protected abstract IslandPos nextIslandPos(ConfiguredTemplate template);

    protected abstract IslandPos nextSpawnPos(ConfiguredTemplate template);

    protected abstract void onTeamCreated(Team team, ConfiguredTemplate template);
    protected Set<ResourceKey<Level>> teamDimensions(Team team) {
        return Set.of();
    }

    @Nullable
    public abstract ServerLevel getLevelFor(Team team);

    public abstract void restoreInfiniverseDimensions(MinecraftServer server);

    public void restoreTeamDimensions(Team team) {
        if (this instanceof MultiWorldImpl multi && multi.server != null && this.getTeam(team.getId()) == team) {
            multi.getOrCreateTeamDimensions(team);
            team.setLastSeen(multi.server.overworld().getGameTime());
        }
    }

    public void unloadIdleDimensions() {
        // Shared worlds stay loaded.
    }

    public boolean hasSeparateIslandWorlds() {
        return this instanceof MultiWorldImpl;
    }

    public ServerLevel getLevel() {
        return this.getLevelFor(null);
    }

    public static SavedData.Factory<SkyblockSavedData> factory() {
        return new SavedData.Factory<>(
                () -> InfiniverseCompat.useInfiniverse() ? new MultiWorldImpl() : new SingleWorldImpl(),
                (nbt, provider) -> {
                    SkyblockSavedData data = load(nbt, nbt.getBoolean("MultiDimensional"));
                    data.restoreMemberships();
                    return data;
                }
        );
    }

    public static SkyblockSavedData get(Level level) {
        if (!level.isClientSide) {
            MinecraftServer server = ((ServerLevel) level).getServer();

            DimensionDataStorage storage = server.overworld().getDataStorage();
            SkyblockSavedData data = storage.computeIfAbsent(SkyblockSavedData.factory(), NAME);
            if (data instanceof MultiWorldImpl multi) {
                multi.server = server;
            } else if (data instanceof SingleWorldImpl single) {
                single.level = WorldUtil.getConfiguredLevel(server);
            }
            data.getOrCreateMetaInfo(Util.NIL_UUID);
            return data;
        } else {
            return clientInstance == null ? new SingleWorldImpl() : clientInstance;
        }
    }

    public static void updateClient(SkyblockSavedData data) {
        data.clientSnapshot = true;
        clientInstance = data;
    }

    public static SkyblockSavedData load(CompoundTag nbt, boolean multiDimensional) {
        SkyblockSavedData data;
        if (multiDimensional) {
            data = new MultiWorldImpl();
        } else {
            SingleWorldImpl single = new SingleWorldImpl();
            single.spiral = Spiral.fromArray(nbt.getIntArray(SPIRAL_STATE));
            data = single;
        }
        // Island policy reads the owner’s quest rewards while loading each team.
        for (Tag entry : nbt.getList(META_INFO, Tag.TAG_COMPOUND)) {
            CompoundTag tag = (CompoundTag) entry;
            UUID player = tag.getUUID(PLAYER);
            data.metaInfo.put(player, SkyMeta.read(data, player, tag.getCompound(META)));
        }
        data.registry.loadFromList(nbt.getList(ISLANDS, Tag.TAG_COMPOUND), data);
        return data;
    }

    public Team getSpawn() {
        if (this.registry.getById(SPAWN_ID) != null) {
            return this.registry.getById(SPAWN_ID);
        }

        SkyBlock.getLogger().info("Successfully generated spawn.");
        ServerLevel level = this.getLevel();
        ConfiguredTemplate template = TemplatesConfig.mainSpawnIsland.map(ConfiguredTemplate::new)
                .orElseGet(() -> TemplateData.get(level).getConfiguredTemplate());
        Team team = this.placeTeam("Spawn", template, new Team(this, this.nextSpawnPos(template), SPAWN_ID), null);
        //noinspection ConstantConditions
        team.addPlayer(Util.NIL_UUID);
        SpawnProtection.bind(this, team);

        if (ModList.get().isLoaded(CadmusCompat.MODID)) {
            CadmusCompat.protectSpawn(team, false);
        }

        this.setDirty();
        return team;
    }

    public Optional<Team> getSpawnOption() {
        return Optional.ofNullable(this.registry.getById(SPAWN_ID));
    }

    public Pair<IslandPos, Team> create(String teamName, ConfiguredTemplate template) {
        if ("spawn".equalsIgnoreCase(teamName)) throw new IllegalArgumentException("Reserved team name");
        return this.registerTeam(teamName, template, new Team(this, this.nextIslandPos(template)));
    }

    private Pair<IslandPos, Team> registerTeam(String teamName, ConfiguredTemplate template, Team team) {
        this.onTeamCreated(team, template);
        IslandPos islandPos = team.getIsland();

        Set<TemplatesConfig.Spawn> positions = initialPossibleSpawns(islandPos.getCenter(), template);

        team.setPossibleSpawns(positions);
        team.setName(teamName);

        this.registry.add(team);

        this.setDirty();
        return Pair.of(islandPos, team);
    }

    @Nonnull
    @Override
    public CompoundTag save(@Nonnull CompoundTag compound, @Nonnull HolderLookup.Provider registries) {
        return this.writeData(compound, this.metaInfo, null, team -> false);
    }

    public CompoundTag saveForPlayer(UUID recipient) {
        return this.saveForPlayer(recipient, team -> false);
    }

    public CompoundTag saveForPlayer(UUID recipient, java.util.function.Predicate<UUID> seeAccess) {
        SkyMeta meta = this.metaInfo.get(recipient);
        return this.writeData(new CompoundTag(), meta == null ? Map.of() : Map.of(recipient, meta), recipient, seeAccess);
    }

    private CompoundTag writeData(CompoundTag compound, Map<UUID, SkyMeta> metadata, @Nullable UUID viewer,
                                  java.util.function.Predicate<UUID> seeAccess) {
        ListTag metaInfoList = new ListTag();
        metadata.forEach((player, meta) -> {
            CompoundTag entryTag = new CompoundTag();
            entryTag.putUUID(PLAYER, player);
            entryTag.put(META, meta.save());
            metaInfoList.add(entryTag);
        });
        compound.put(ISLANDS, this.registry.saveToList(viewer, seeAccess));
        compound.put(META_INFO, metaInfoList);
        this.writeWorldSettings(compound);
        return compound;
    }

    protected abstract void writeWorldSettings(CompoundTag compound);

    @Nullable
    public IslandPos getTeamIsland(UUID teamId) {
        Team team = this.registry.getById(teamId);
        return team != null ? team.getIsland() : null;
    }

    public boolean hasPlayerTeam(Player player) {
        return this.hasPlayerTeam(player.getGameProfile().getId());
    }

    public boolean hasPlayerTeam(UUID player) {
        // Even a conflicting membership must block joining or creating another island.
        return linkedTeam(player) != null || this.registry.all().stream()
                .anyMatch(team -> !team.isSpawn() && team.hasPlayer(player));
    }

    public boolean addPlayerToTeam(UUID teamId, Player player) {
        return this.addPlayerToTeam(teamId, player.getGameProfile().getId());
    }

    public boolean addPlayerToTeam(UUID teamId, UUID playerId) {
        Team team = this.registry.getById(teamId);

        if (team != null) {
            return team.addPlayer(playerId);
        }

        return false;
    }

    public boolean addPlayerToTeam(String teamName, Player player) {
        return this.addPlayerToTeam(teamName, player.getGameProfile().getId());
    }

    public boolean addPlayerToTeam(String teamName, UUID player) {
        Team team = this.registry.getByName(teamName);
        if (team == null) return false;

        return this.addPlayerToTeam(team.getId(), player);
    }

    public boolean addPlayerToTeam(Team team, Player player) {
        return this.addPlayerToTeam(team, player.getGameProfile().getId());
    }

    public boolean addPlayerToTeam(Team team, UUID player) {
        if (team.policy().banned().contains(player)) return false;
        if (team.getLevel() == null) {
            this.restoreTeamDimensions(team);
        }
        if (!team.isSpawn()) {
            team.broadcast(SkyComponents.EVENT_PLAYER_JOINED.apply(GameProfileCache.getName(player)), Style.EMPTY.applyFormat(ChatFormatting.GOLD));
        }

        ServerLevel level = team.getLevel();
        if (level != null
                && (InventoryConfig.initialInventoryType == InventoryConfig.InitialInventoryType.SPAWN) == team.isSpawn()
                && !this.getOrCreateMetaInfo(player).getPreviousTeamIds().contains(team.getId())) {
            ServerPlayer onlinePlayer = level.getServer().getPlayerList().getPlayer(player);
            if (onlinePlayer != null) {
                RandomUtility.setStartInventory(onlinePlayer);
            }
        }

        this.getSpawn().removePlayer(player);
        team.addPlayer(player);
        this.setDirty();
        return true;
    }

    @Nullable
    public Team createTeam(String teamName) {
        ServerLevel level = this.getLevel();
        if (level == null) {
            return null;
        }

        if (teamName.length() > Team.MAX_NAME_LENGTH) {
            return null;
        }

        return this.createTeam(teamName, TemplateData.get(level).getConfiguredTemplate());
    }

    @Nullable
    public Team createTeam(String teamName, ConfiguredTemplate template) {
        return this.createTeam(teamName, template, null);
    }

    /** Keep the new identity through placement and owner assignment so a failed purchase can be rolled back. */
    @Nullable
    public Team createTeam(String teamName, ConfiguredTemplate template, @Nullable ServerPlayer owner) {
        if ("spawn".equalsIgnoreCase(teamName) || this.teamExists(teamName) || this.getLevel() == null) {
            return null;
        }
        Team team = new Team(this, this.nextIslandPos(template));
        Team spawn = this.registry.getById(SPAWN_ID);
        boolean atSpawn = owner != null && spawn != null && spawn.hasPlayer(owner);
        boolean complete = false;
        try {
            Team result = this.placeTeam(teamName, template, team, owner);
            complete = result != null;
            return result;
        } finally {
            if (!complete && !SafeIslandDeletion.isPending(team.getId())) {
                // Removing a normal island drops its members' inventories. A cancelled purchase must not.
                if (this.getTeam(team.getId()) == team) this.registry.remove(team.getId());
                if (owner != null) {
                    if (atSpawn) spawn.getPlayers().add(owner.getUUID());
                    this.repairBinding(owner.getUUID(), null);
                }
                this.setDirtySilently();
                SafeIslandDeletion.enqueueCleanup(this.getLevel().getServer(), team, this.teamDimensions(team), null);
                this.setDirty();
            }
        }
    }

    @Nullable
    private Team placeTeam(String teamName, ConfiguredTemplate template, Team team, @Nullable ServerPlayer owner) {
        this.registerTeam(teamName, template, team);
        List<TemplatesConfig.Spawn> possibleSpawns = new ArrayList<>(this.getPossibleSpawns(team.getIsland(), template));
        team.setPossibleSpawns(possibleSpawns);

        BlockPos center = team.getIsland().getCenter();

        ServerLevel teamLevel = this.getLevelFor(team);

        template.placeInWorld(teamLevel, team, TemplateUtil.STRUCTURE_PLACE_SETTINGS, RandomSource.create(), Block.UPDATE_CLIENTS);
        SkyblockSavedData.surround(teamLevel, center, template);

        if (owner != null && (!this.addPlayerToTeam(team, owner) || !team.hasPlayer(owner))) return null;

        SkyBlock.getLogger().info("Created team {} ({}) at {} with template {}", team.getName(), team.getId(), center, template.getName());
        this.setDirty();
        return team;
    }

    @Nullable
    public Team createTeamAndJoin(String teamName, Player player) {
        return this.createTeamAndJoin(teamName, player.getGameProfile().getId());
    }

    @Nullable
    public Team createTeamAndJoin(String teamName, UUID player) {
        ServerLevel level = this.getLevel();
        if (level == null || teamName.length() > Team.MAX_NAME_LENGTH) return null;
        ServerPlayer online = level.getServer().getPlayerList().getPlayer(player);
        // An offline player's effective LuckPerms contexts are unavailable.
        if (online == null && IslandAccess.luckPermsLoaded()) return null;
        ConfiguredTemplate template = online == null
                ? TemplateLoader.getConfiguredTemplate(TemplateData.get(level).getConfiguredTemplate().getName())
                : TemplateAccess.forCreation(level, online);
        if (template == null || TemplateLoader.requiresPayment(template.getName())) return null;
        Team team = this.createTeam(teamName, template);
        if (team == null) return null;

        team.addPlayer(player);
        this.setDirty();
        return team;
    }

    public boolean removePlayerFromTeam(Player player) {
        return this.removePlayerFromTeam(player.getGameProfile().getId());
    }

    public boolean removePlayerFromTeam(UUID player) {
        Team team = getTeamFromPlayer(player);
        if (team == null || !team.removePlayer(player)) return false;
        team.broadcast(SkyComponents.EVENT_REMOVE_PLAYER.apply(GameProfileCache.getName(player)), Style.EMPTY.applyFormat(ChatFormatting.RED));
        if (getTeamFromPlayer(player) == null && !hasPlayerTeam(player)) getSpawn().addPlayer(player);
        return true;
    }

    public void removeAllPlayersFromTeam(@Nonnull Team team) {
        Set<UUID> players = Sets.newHashSet(team.getPlayers());
        team.removeAllPlayers();
        Team spawn = this.getSpawn();
        for (UUID player : players) {
            this.addPlayerToTeam(spawn, player);
        }
        this.setDirty();
    }

    @Nullable
    public Team getTeam(String name) {
        return this.registry.getByName(name);
    }

    @Nullable
    public Team getTeam(UUID teamId) {
        return this.registry.getById(teamId);
    }

    public boolean deleteTeam(String team) {
        Team t = this.registry.getByName(team);
        if (t == null) return false;
        return this.deleteTeam(t.getId());
    }

    public boolean deleteTeam(UUID teamId) {
        return this.deleteTeam(teamId, null);
    }

    public boolean deleteTeam(UUID teamId, @Nullable ServerPlayer requester) {
        if (!this.removeTeam(teamId, requester)) {
            return false;
        }
        this.setDirty();
        return true;
    }

    public int deleteEmptyTeams(Predicate<Team> mayDelete) {
        int deleted = 0;
        for (Team team : List.copyOf(this.getTeams())) {
            if (team.isSpawn() || !team.isEmpty() || !mayDelete.test(team)) {
                continue;
            }
            // Event handlers may have changed membership or removed the team.
            if (team.isEmpty() && this.getTeam(team.getId()) == team && this.removeTeam(team.getId(), null)) {
                deleted++;
            }
        }
        if (deleted > 0) {
            this.setDirty();
        }
        return deleted;
    }

    private boolean removeTeam(UUID teamId, @Nullable ServerPlayer requester) {
        Team removedTeam = this.registry.getById(teamId);
        if (removedTeam == null || removedTeam.isSpawn()) {
            return false;
        }

        ServerLevel level = this.getLevel();
        Team spawn = level == null ? this.registry.getById(SPAWN_ID) : this.getSpawn();
        this.registry.remove(teamId);
        if (spawn != null && !removedTeam.isEmpty()) {
            for (UUID member : removedTeam.getPlayers()) {
                this.getOrCreateMetaInfo(member).addPreviousTeamId(teamId);
            }
            spawn.addPlayers(removedTeam.getPlayers());
        }

        this.setDirtySilently();
        if (level != null) {
            SafeIslandDeletion.enqueue(level.getServer(), this, removedTeam, this.teamDimensions(removedTeam), requester);
        }

        return true;
    }

    @Nullable
    public Team getTeamFromPlayer(Player player) {
        return this.getTeamFromPlayer(player.getGameProfile().getId());
    }

    @Nullable
    public Team getTeamFromPlayer(UUID player) {
        Team linked = linkedTeam(player);
        if (linked != null) return linked;

        Team found = null;
        for (Team team : this.registry.all()) {
            if (team.isSpawn() || !team.hasPlayer(player)) continue;
            if (found != null) return null;
            found = team;
        }
        // Network snapshots deliberately omit metadata for everyone except the recipient.
        if (!this.clientSnapshot) repairBinding(player, found);
        return found;
    }

    @Nullable
    private Team linkedTeam(UUID player) {
        SkyMeta meta = this.metaInfo.get(player);
        if (meta == null || SPAWN_ID.equals(meta.getTeamId())) return null;
        Team team = this.registry.getById(meta.getTeamId());
        return team != null && team.hasPlayer(player) ? team : null;
    }

    // Disk only. One pass over rosters also repairs offline players without loading dimensions.
    private void restoreMemberships() {
        Map<UUID, Team> memberships = new HashMap<>();
        Set<UUID> conflicts = new HashSet<>();
        for (Team team : this.registry.all()) {
            if (team.isSpawn()) continue;
            for (UUID player : team.getPlayers()) {
                if (memberships.putIfAbsent(player, team) != null) conflicts.add(player);
            }
        }
        memberships.forEach((player, team) -> {
            if (!conflicts.contains(player)) repairBinding(player, team);
        });
        this.metaInfo.forEach((player, meta) -> {
            if (!memberships.containsKey(player)) repairBinding(player, null);
        });
    }

    private void repairBinding(UUID player, @Nullable Team team) {
        SkyMeta meta = team == null ? this.metaInfo.get(player) : getOrCreateMetaInfo(player);
        UUID target = team == null ? SPAWN_ID : team.getId();
        if (meta != null && !target.equals(meta.getTeamId())) meta.setTeamId(target);
        // Do not call removePlayer here: recovery must not change history or broadcast mid-load.
        Team spawn = this.registry.getById(SPAWN_ID);
        if (team != null && spawn != null && spawn.getPlayers().remove(player)) setDirtySilently();
    }

    public boolean teamExists(String name) {
        return this.registry.containsName(name);
    }

    public boolean teamExists(UUID teamId) {
        return this.registry.containsId(teamId);
    }

    public Collection<Team> getTeams() {
        return Collections.unmodifiableCollection(this.registry.all());
    }

    public void addInvite(Team team, Player invitor, Player player) {
        this.addInvite(team, invitor, player.getGameProfile().getId());
    }

    public void addInvite(Team team, Player invitor, UUID id) {
        SkyMeta meta = this.getOrCreateMetaInfo(id);

        if (!meta.getInvites().contains(team.getId())) {
            meta.addInvite(team.getId());
            team.broadcast(SkyComponents.EVENT_INVITE_PLAYER.apply(invitor.getDisplayName(), GameProfileCache.getName(id)), Style.EMPTY.applyFormat(ChatFormatting.GOLD));
        }

        this.setDirty();
    }

    public boolean hasInvites(Player player) {
        return this.hasInvites(player.getGameProfile().getId());
    }

    public boolean hasInvites(UUID player) {
        SkyMeta meta = this.metaInfo.get(player);
        return meta != null && !meta.getInvites().isEmpty();
    }

    public boolean hasInviteFrom(Team team, Player player) {
        return this.hasInviteFrom(team, player.getGameProfile().getId());
    }

    public boolean hasInviteFrom(Team team, UUID player) {
        SkyMeta meta = this.metaInfo.get(player);

        return meta != null && meta.getInvites().contains(team.getId());
    }

    public List<UUID> getInvites(Player player) {
        return this.getInvites(player.getGameProfile().getId());
    }

    public List<UUID> getInvites(UUID player) {
        SkyMeta meta = this.metaInfo.get(player);
        return meta == null ? Lists.newArrayList() : meta.getInvites();
    }

    public boolean acceptInvite(Team team, Player player) {
        return this.acceptInvite(team, player.getGameProfile().getId());
    }

    public boolean acceptInvite(Team team, UUID id) {
        SkyMeta meta = this.metaInfo.get(id);

        if (meta == null) {
            return false;
        }

        if (meta.getInvites().contains(team.getId()) && !team.policy().banned().contains(id)) {
            team.broadcast(SkyComponents.EVENT_ACCEPT_INVITE.apply(GameProfileCache.getName(id)), Style.EMPTY.applyFormat(ChatFormatting.GOLD));

            this.addPlayerToTeam(team.getName(), id);
            meta.resetInvites();
            //noinspection ConstantConditions
            WorldUtil.teleportToIsland(this.getLevel().getServer().getPlayerList().getPlayer(id), team);
            this.setDirty();

            return true;
        }

        return false;
    }

    public boolean declineInvite(Team team, Player player) {
        return this.declineInvite(team, player.getGameProfile().getId());
    }

    public boolean declineInvite(Team team, UUID id) {
        SkyMeta meta = this.metaInfo.get(id);

        if (meta == null) {
            return false;
        }

        meta.removeInvite(team.getId());
        this.setDirty();
        return true;
    }

    public void renameTeam(Team team, @Nullable ServerPlayer player, String name) {
        String oldName = team.getName();
        // registry.rename internally calls team.setName(newName)
        this.registry.rename(team.getId(), name);

        Component playerName = player != null ? player.getDisplayName() : Component.literal("Server");

        team.broadcast(SkyComponents.EVENT_RENAME_TEAM.apply(playerName, oldName, name), Style.EMPTY.applyFormat(ChatFormatting.DARK_RED));

        this.setDirty();
    }

    int questRadius(UUID owner) {
        SkyMeta meta = this.metaInfo.get(owner);
        return meta == null ? 0 : meta.questRadius();
    }

    /** Returns whether the reward applies to the player's current island immediately. */
    public boolean grantQuestRadius(UUID player, int blocks) {
        if (this.clientSnapshot) throw new IllegalStateException("Client snapshots are read-only");
        this.getOrCreateMetaInfo(player).addQuestRadius(blocks);
        Team team = this.getTeamFromPlayer(player);
        if (team == null || team.isSpawn() || !team.policy().isOwner(player)) return false;
        int previous = team.policy().radius();
        team.policy().recalculate(System.currentTimeMillis());
        team.updateLastChanged();
        return this.hasSeparateIslandWorlds() && team.policy().radius() > previous;
    }

    public SkyMeta getOrCreateMetaInfo(Player player) {
        return this.getOrCreateMetaInfo(player.getGameProfile().getId());
    }

    public SkyMeta getOrCreateMetaInfo(UUID id) {
        return this.metaInfo.computeIfAbsent(id, meta -> new SkyMeta(this, id));
    }

    public Set<TemplatesConfig.Spawn> getPossibleSpawns(IslandPos pos, ConfiguredTemplate template) {
        if (!this.registry.containsPosition(pos)) {
            return initialPossibleSpawns(pos.getCenter(), template);
        }

        return this.registry.getByPosition(pos).getPossibleSpawns();
    }

    public static Set<TemplatesConfig.Spawn> initialPossibleSpawns(BlockPos center, ConfiguredTemplate template) {
        Set<TemplatesConfig.Spawn> positions = new HashSet<>();
        for (TemplatesConfig.Spawn spawn : template.getDefaultSpawns()) {
            positions.add(new TemplatesConfig.Spawn(center.offset(spawn.pos().immutable()), spawn.direction()));
        }

        return positions;
    }

    public static void surround(ServerLevel level, BlockPos zero, ConfiguredTemplate configuredTemplate) {
        if (configuredTemplate.getSurroundingBlocks().isEmpty() || configuredTemplate.getSurroundingMargin() <= 0) {
            return;
        }

        StructureTemplate template = configuredTemplate.getTemplate();
        BoundingBox box = new BoundingBox(zero.getX(), zero.getY(), zero.getZ(),
                zero.getX() + template.size.getX() - 1, zero.getY() + template.size.getY() - 1, zero.getZ() + template.size.getZ() - 1);
        BoundingBox outside = box.inflatedBy(configuredTemplate.getSurroundingMargin());
        RandomSource random = RandomSource.create();
        BlockPos.betweenClosedStream(outside).forEach(blockPos -> {
            if (!box.isInside(blockPos)) {
                Optional<TemplateSurroundingBlocks.WeightedBlock> optional = configuredTemplate.getSurroundingBlocks().getRandom(random);
                optional.ifPresent(weightedBlock -> level.setBlock(blockPos, weightedBlock.block().defaultBlockState(), Block.UPDATE_CLIENTS));
            }
        });
    }

    @Override
    public void setDirty() {
        super.setDirty();
        ServerLevel level = this.getLevel();
        if (level != null) {
            SkyBlock.getNetwork().updateData(level, this);
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                player.refreshTabListName();
            }
        }
    }

    public void setDirtySilently() {
        super.setDirty();
    }

    private static Path storagePath(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(NAME + ".dat");
    }

    /** Reject a purchase before withdrawing if the world data directory is already unwritable. */
    public static boolean canSavePurchase(MinecraftServer server) {
        Path path = storagePath(server);
        try {
            Files.createDirectories(path.getParent());
            return Files.isWritable(path.getParent()) && (Files.notExists(path)
                    || (Files.isRegularFile(path) && Files.isWritable(path)));
        } catch (IOException error) {
            SkyBlock.getLogger().error("Cannot prepare island data for a purchase at {}", path, error);
            return false;
        }
    }

    /** Save only SkyBlock data. SavedData.save normally hides write failures and clears the dirty flag. */
    public void saveAfterPurchase(MinecraftServer server) {
        Path path = storagePath(server);
        try {
            CompoundTag root = new CompoundTag();
            root.put("data", this.save(new CompoundTag(), server.registryAccess()));
            NbtUtils.addCurrentDataVersion(root);
            // Never let an earlier asynchronous world save overwrite the newer paid bonus.
            IOUtilities.waitUntilIOWorkerComplete();
            IOUtilities.writeNbtCompressed(root, path);
            this.setDirty(false);
        } catch (IOException | RuntimeException error) {
            this.setDirtySilently();
            SkyBlock.getLogger().error("Island purchase is active but could not be saved to {}. Will retry at world save.", path, error);
        }
    }

    @Override
    public void save(@Nonnull File file, @Nonnull HolderLookup.Provider registries) {
        if (this.isDirty()) {
            try {
                Files.createDirectories(file.toPath().getParent());
            } catch (IOException e) {
                SkyBlock.getLogger().error("Could not create directory: {}", file.getAbsolutePath(), e);
            }
        }

        super.save(file, registries);
    }

    private static final class SingleWorldImpl extends SkyblockSavedData {

        private ServerLevel level;
        private Spiral spiral = new Spiral();

        @Override
        protected IslandPos nextSpawnPos(ConfiguredTemplate template) {
            if (SpawnConfig.skipCenterIslandCreation) {
                int[] pos = this.spiral.next();
                return new IslandPos(this.level, pos[0], pos[1], template);
            }

            return new IslandPos(this.level, 0, 0, template);
        }

        @Override
        protected IslandPos nextIslandPos(ConfiguredTemplate template) {
            IslandPos islandPos;
            do {
                int[] pos = this.spiral.next();
                islandPos = new IslandPos(this.level, pos[0], pos[1], template);
            } while (this.registry.containsPosition(islandPos));
            return islandPos;
        }

        @Override
        protected void onTeamCreated(Team team, ConfiguredTemplate template) {
            // Nothing extra needed in single-world mode
        }

        @Nullable
        @Override
        public ServerLevel getLevelFor(Team team) {
            return this.level;
        }

        @Override
        public void restoreInfiniverseDimensions(MinecraftServer server) {
            // Nothing extra needed in single-world mode
        }

        @Override
        protected void writeWorldSettings(CompoundTag compound) {
            compound.putIntArray(SPIRAL_STATE, this.spiral.toIntArray());
        }
    }

    private static final class MultiWorldImpl extends SkyblockSavedData {

        private MinecraftServer server;

        @Override
        protected IslandPos nextIslandPos(ConfiguredTemplate template) {
            return IslandPos.CENTERED;
        }

        @Override
        protected IslandPos nextSpawnPos(ConfiguredTemplate template) {
            return IslandPos.CENTERED;
        }

        @Override
        protected void onTeamCreated(Team team, ConfiguredTemplate template) {
            ServerLevel level = this.getOrCreateTeamDimensions(team);
            team.setLastSeen(this.server.overworld().getGameTime());
            ResourceKey<Level> teamLevelKey = team.getTeamLevelKey();

            if (level == null) {
                throw new IllegalStateException("Failed to create dimension " + teamLevelKey.location());
            }

            team.setIsland(new IslandPos(level, 0, 0, template));
        }

        @Override
        protected Set<ResourceKey<Level>> teamDimensions(Team team) {
            Set<ResourceKey<Level>> keys = new LinkedHashSet<>();
            keys.add(team.getTeamLevelKey());
            if (!team.isSpawn() && WorldConfig.DimensionPerTeam.overworld) {
                keys.add(team.getTeamOverworldLevelKey());
            }
            if (!team.isSpawn() && WorldConfig.DimensionPerTeam.nether) {
                keys.add(team.getTeamNetherLevelKey());
            }
            return keys;
        }

        @Override
        public void unloadIdleDimensions() {
            int timeout = WorldConfig.DimensionPerTeam.idleTimeout;
            if (timeout <= 0 || IslandCounts.isScanning()) {
                return;
            }
            long now = this.server.overworld().getGameTime();
            for (Team team : this.registry.all()) {
                if (team.isSpawn() || now - team.getLastSeen() < timeout
                        || team.getPlayers().stream().anyMatch(id -> this.server.getPlayerList().getPlayer(id) != null)) {
                    continue;
                }

                List<ServerLevel> levels = this.teamDimensions(team).stream()
                        .map(this.server::getLevel).filter(Objects::nonNull).toList();
                // A visitor or a chunk loader can keep a dimension active without any team members online.
                if (levels.stream().anyMatch(level -> !level.players().isEmpty()
                        || !level.getForcedChunks().isEmpty() || level.getChunkSource().getLoadedChunksCount() > 0)) {
                    continue;
                }
                for (ServerLevel level : levels) {
                    InfiniverseCompat.enqueueUnloadedDimension(level.dimension());
                }
            }
        }

        @Override
        public ServerLevel getLevelFor(Team team) {
            if (this.server == null) {
                return null;
            }

            if (team == null) {
                return WorldUtil.getConfiguredLevel(this.server);
            }

            return this.server.getLevel(team.getTeamLevelKey());
        }

        @Override
        public void restoreInfiniverseDimensions(MinecraftServer server) {
            long now = server.overworld().getGameTime();
            for (Team team : this.registry.all()) {
                this.getOrCreateTeamDimensions(team);
                if (team.getLastSeen() < 0 || team.getLastSeen() > now) {
                    team.setLastSeen(now);
                }
            }
        }

        private ServerLevel getOrCreateTeamDimensions(Team team) {
            RegistryAccess registries = this.server.registryAccess();
            ResourceKey<Level> island = team.getTeamLevelKey();
            for (ResourceKey<Level> key : this.teamDimensions(team)) {
                if (this.server.getLevel(key) != null) {
                    continue;
                }
                if (key.equals(island)) {
                    InfiniverseCompat.getOrCreateLevel(this.server, key, registries);
                } else if (key.equals(team.getTeamOverworldLevelKey())) {
                    InfiniverseCompat.getOrCreateOverworldLevel(this.server, key, registries);
                } else {
                    InfiniverseCompat.getOrCreateNetherLevel(this.server, key, registries);
                }
            }
            return this.server.getLevel(island);
        }

        @Override
        protected void writeWorldSettings(CompoundTag compound) {
            compound.putBoolean("MultiDimensional", true);
        }
    }
}
