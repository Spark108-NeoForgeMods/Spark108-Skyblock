package ru.spark108.skyblock.data;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.protection.IslandPolicy;
import ru.spark108.skyblock.commands.invitation.InviteCommand;
import ru.spark108.skyblock.compat.minemention.MineMentionCompat;
import ru.spark108.skyblock.config.common.SpawnConfig;
import ru.spark108.skyblock.config.common.TemplatesConfig;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.util.WorldUtil;
import ru.spark108.skyblock.world.IslandPos;
import ru.spark108.skyblock.world.IslandWorldSettings;
import ru.spark108.skyblock.protection.IslandAccess;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

public class Team {

    private static final String TEAM_ID = "team_id";
    private static final String ISLAND = "island";
    private static final String NAME = "name";
    private static final String VISITS = "visits";
    private static final String ALLOW_JOIN_REQUESTS = "allow_join_requests";
    private static final String NETHER_SPREADS_PLACED = "nether_spreads_placed";
    private static final String CREATED_AT = "created_at";
    private static final String LAST_SEEN = "last_seen";
    private static final String LAST_CHANGED = "last_changed";
    private static final String PLAYERS = "players";
    private static final String PLAYER = "player";
    private static final String SPAWNS = "spawns";
    private static final String DEFAULT_SPAWNS = "default_spawns";
    private static final String DIRECTION = "direction";
    private static final String JOIN_REQUESTS = "join_requests";
    private static final String ID = "player_id";
    private static final String PLACED_SPREADS = "placed_spreads";
    private static final String POS = "pos";
    private static final String SIZE = "size";

    public static final int MAX_NAME_LENGTH = 64;

    // Spawn level if using Infiniverse
    public static final ResourceKey<Level> SPAWN_LEVEL_KEY = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(SkyBlock.MOD_ID, "spawn"));

    private final SkyblockSavedData data;
    private final IslandPolicy policy;
    private final Map<ResourceLocation, IslandWorldSettings> worlds = new ConcurrentHashMap<>();

    public IslandWorldSettings worldSettings(ResourceLocation dimension) {
        return worlds.getOrDefault(dimension, IslandWorldSettings.DEFAULT);
    }

    public void setWorldSettings(ResourceLocation dimension, IslandWorldSettings settings) {
        if (isSpawn() || !teamId.equals(IslandAccess.islandId(dimension))) {
            throw new IllegalArgumentException("Dimension does not belong to this island");
        }
        if (settings.equals(IslandWorldSettings.DEFAULT)) worlds.remove(dimension);
        else worlds.put(dimension, settings);
        updateLastChanged();
    }

    public IslandPolicy policy() {
        return policy;
    }

    private void membersChanged() {
        if (!isSpawn()) this.policy.reconcileMembers(this.players);
    }
    private final Set<UUID> players = new CopyOnWriteArraySet<>();
    private final Set<UUID> joinRequests = new CopyOnWriteArraySet<>();
    private Set<TemplatesConfig.Spawn> possibleSpawns = Set.of();
    private Set<TemplatesConfig.Spawn> defaultPossibleSpawns = Set.of();
    private final Map<String, Set<PlacedSpread>> placedSpreads = new ConcurrentHashMap<>();

    private ResourceKey<Level> teamLevelKey;
    private UUID teamId;
    private IslandPos island;
    private String name;
    private boolean allowVisits;
    private boolean allowJoinRequests;
    private boolean netherSpreadsPlaced;
    private long createdAt;
    private long lastChanged;
    private long lastSeen = -1;

    private Team(SkyblockSavedData data) {
        this(data, null, null);
    }

    public Team(SkyblockSavedData data, IslandPos island) {
        this(data, island, UUID.randomUUID());
    }

    public Team(SkyblockSavedData data, IslandPos island, UUID teamId) {
        this.data = data;
        this.policy = new IslandPolicy(data::questRadius);
        this.island = island;
        this.teamId = teamId;
        this.allowVisits = false;
        this.createdAt = System.currentTimeMillis();
        this.lastChanged = System.currentTimeMillis();
    }

    public static Team create(SkyblockSavedData data, CompoundTag tag) {
        Team team = new Team(data);
        team.deserializeNBT(tag);

        return team;
    }

    public boolean isSpawn() {
        return Objects.equals(this.teamId, SkyblockSavedData.SPAWN_ID);
    }

    public String getName() {
        return this.name;
    }

    public UUID getId() {
        return this.teamId;
    }

    public ResourceKey<Level> getTeamLevelKey() {
        // need to do this in case id is null first
        if (this.teamLevelKey == null) {
            this.teamLevelKey = this.resolveTeamLevelKey();
        }

        return this.teamLevelKey;
    }

    // The island lives in the spawn dimension, so the team dimension holding it is named after it. This must only
    // depend on the configured id, never on whether that dimension exists, otherwise the team would be moved to
    // another dimension as soon as a missing spawn dimension gets added.
    private ResourceKey<Level> resolveTeamLevelKey() {
        if (this.isSpawn()) {
            return Team.SPAWN_LEVEL_KEY;
        }

        if (SpawnConfig.spawnDimension == Level.OVERWORLD) {
            return this.getTeamOverworldLevelKey();
        }

        if (SpawnConfig.spawnDimension == Level.NETHER) {
            return this.getTeamNetherLevelKey();
        }

        return this.getTeamMainLevelKey();
    }

    public ResourceKey<Level> getTeamMainLevelKey() {
        return this.getTeamLevelKey("main");
    }

    public ResourceKey<Level> getTeamOverworldLevelKey() {
        return this.getTeamLevelKey("overworld");
    }

    public ResourceKey<Level> getTeamNetherLevelKey() {
        return this.getTeamLevelKey("nether");
    }

    private ResourceKey<Level> getTeamLevelKey(String suffix) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(SkyBlock.MOD_ID,
                this.teamId.toString().replace("-", "") + "_" + suffix));
    }

    public void setName(String name) {
        this.name = name;
        this.updateLastChanged();
    }

    public IslandPos getIsland() {
        return this.island;
    }

    public void setIsland(IslandPos island) {
        this.island = island;
        this.updateLastChanged();
    }

    public Set<UUID> getPlayers() {
        return this.players;
    }

    public void setPlayers(Collection<UUID> players) {
        this.players.clear();
        this.players.addAll(players);
        this.membersChanged();
        players.forEach(this::updateMentions);
        this.updateLastChanged();
    }

    public Set<TemplatesConfig.Spawn> getPossibleSpawns() {
        return this.possibleSpawns;
    }

    public Set<TemplatesConfig.Spawn> getDefaultPossibleSpawns() {
        return this.defaultPossibleSpawns;
    }

    public TemplatesConfig.Spawn getSpawnPoint() {
        return this.preferredSpawn(this.possibleSpawns);
    }

    public void setPossibleSpawns(Collection<TemplatesConfig.Spawn> spawns) {
        this.possibleSpawns = this.isSpawn() ? Set.copyOf(spawns) : Set.of(this.preferredSpawn(spawns));
        this.defaultPossibleSpawns = this.possibleSpawns;
        this.updateLastChanged();
    }

    // Templates use sets, so their iteration order must not decide where an island starts.
    private TemplatesConfig.Spawn preferredSpawn(Collection<TemplatesConfig.Spawn> points) {
        BlockPos center = this.island.getCenter();
        return points.stream().min(Comparator
                        .comparingDouble((TemplatesConfig.Spawn point) -> point.pos().distSqr(center))
                        .thenComparing(TemplatesConfig.Spawn::pos)
                        .thenComparing(TemplatesConfig.Spawn::direction))
                .orElseGet(() -> new TemplatesConfig.Spawn(center, WorldUtil.SpawnDirection.SOUTH));
    }

    private void loadSpawns(CompoundTag nbt) {
        List<TemplatesConfig.Spawn> active = readSpawns(nbt.getList(SPAWNS, Tag.TAG_COMPOUND));
        Set<TemplatesConfig.Spawn> defaults = Set.copyOf(readSpawns(nbt.getList(DEFAULT_SPAWNS, Tag.TAG_COMPOUND)));
        if (this.isSpawn()) {
            this.possibleSpawns = active.isEmpty() ? defaults : Set.copyOf(active);
            this.defaultPossibleSpawns = defaults;
            return;
        }

        // Old saves appended manual additions after the template's points in insertion order.
        var home = active.reversed().stream().filter(point -> !defaults.contains(point)).findFirst()
                .orElseGet(() -> this.preferredSpawn(active.isEmpty() ? defaults : active));
        this.possibleSpawns = Set.of(home);
        this.defaultPossibleSpawns = this.possibleSpawns;
    }

    private static List<TemplatesConfig.Spawn> readSpawns(ListTag tags) {
        List<TemplatesConfig.Spawn> points = new ArrayList<>(tags.size());
        for (Tag tag : tags) {
            CompoundTag posTag = (CompoundTag) tag;
            points.add(new TemplatesConfig.Spawn(WorldUtil.blockPosFromTag(posTag),
                    WorldUtil.SpawnDirection.valueOf(posTag.getString(DIRECTION))));
        }
        return points;
    }

    public boolean allowsVisits() {
        return this.allowVisits;
    }

    public boolean toggleAllowVisits() {
        this.allowVisits = !this.allowVisits;
        this.updateLastChanged();
        return this.allowVisits;
    }

    public void setAllowVisit(boolean enabled) {
        if (this.allowVisits != enabled) {
            this.allowVisits = enabled;
            this.updateLastChanged();
        }
    }

    private void updateMentions(UUID id) {
        // The island can be unloaded while an operator edits membership.
        ServerLevel level = this.data.getLevel();
        if (level != null && ModList.get().isLoaded("minemention")) {
            ServerPlayer online = level.getServer().getPlayerList().getPlayer(id);
            if (online != null) {
                MineMentionCompat.updateMentions(online);
            }
        }
    }

    public boolean addPlayer(UUID player) {
        if (this.policy.banned().contains(player)) return false;
        boolean added = this.players.add(player);
        if (added) {
            this.membersChanged();
            this.data.restoreTeamDimensions(this);
            this.updateMentions(player);
            if (!this.isSpawn()) {
                this.data.getSpawn().removePlayer(player);
            }
            this.data.getOrCreateMetaInfo(player).setTeamId(this.teamId);
            this.updateLastChanged();
        }
        return added;
    }

    public boolean addPlayer(Player player) {
        return this.addPlayer(player.getGameProfile().getId());
    }

    public boolean addPlayers(Collection<UUID> players) {
        if (!Collections.disjoint(this.policy.banned(), players)) return false;
        boolean added = this.players.addAll(players);
        this.membersChanged();
        if (added) {
            for (UUID id : players) {
                this.data.getOrCreateMetaInfo(id).setTeamId(this.teamId);
                this.updateMentions(id);
            }
            this.updateLastChanged();
        }

        return added;
    }

    public boolean removePlayer(Player player) {
        return this.removePlayer(player.getGameProfile().getId());
    }

    public boolean removePlayer(UUID player) {
        boolean removed = this.players.remove(player);
        this.membersChanged();
        this.updateMentions(player);
        if (removed) {
            this.data.getOrCreateMetaInfo(player).addPreviousTeamId(this.teamId);
            this.lastChanged = System.currentTimeMillis();
        }
        this.data.setDirty();

        return removed;
    }

    public void removePlayers(Collection<UUID> players) {
        for (UUID id : players) {
            boolean removed = this.players.remove(id);
            this.updateMentions(id);
            if (removed) {
                this.data.getOrCreateMetaInfo(id).addPreviousTeamId(this.teamId);
            }
        }
        this.membersChanged();
        this.updateLastChanged();
    }

    public void removeAllPlayers() {
        this.removePlayers(this.players);
    }

    public boolean hasPlayer(UUID player) {
        return this.players.contains(player);
    }

    public boolean hasPlayer(Player player) {
        return this.hasPlayer(player.getGameProfile().getId());
    }

    public boolean isEmpty() {
        return this.players.isEmpty();
    }

    public boolean allowsJoinRequests() {
        return this.allowJoinRequests;
    }

    public boolean toggleAllowJoinRequest() {
        this.allowJoinRequests = !this.allowJoinRequests;
        this.updateLastChanged();
        return this.allowJoinRequests;
    }

    public void setAllowJoinRequest(boolean enabled) {
        if (this.allowJoinRequests != enabled) {
            this.allowJoinRequests = enabled;
            this.updateLastChanged();
        }
    }

    public Set<UUID> getJoinRequests() {
        return this.joinRequests;
    }

    public void addJoinRequest(Player player) {
        this.addJoinRequest(player.getGameProfile().getId());
    }

    public void addJoinRequest(UUID id) {
        this.joinRequests.add(id);
        this.data.setDirty();
    }

    public void removeJoinRequest(Player player) {
        this.removeJoinRequest(player.getGameProfile().getId());
    }

    public void removeJoinRequest(UUID id) {
        this.joinRequests.remove(id);
        this.data.setDirty();
    }

    public void resetJoinRequests() {
        this.joinRequests.clear();
        this.data.setDirty();
    }

    public void addSpread(String spreadName, BlockPos pos, BlockPos size) {
        this.addSpread(new PlacedSpread(spreadName, pos, size));
    }

    public void addSpread(PlacedSpread placedSpread) {
        this.placedSpreads.computeIfAbsent(placedSpread.name(), s -> new HashSet<>()).add(placedSpread);
        this.data.setDirty();
    }

    public Map<String, Set<PlacedSpread>> getPlacedSpreads() {
        return this.placedSpreads;
    }

    public Set<PlacedSpread> getPlacedSpreads(String spreadName) {
        return this.placedSpreads.containsKey(spreadName) ? this.placedSpreads.get(spreadName) : Set.of();
    }

    public Set<String> getAllSpreadNames() {
        return this.placedSpreads.keySet();
    }

    public void markNetherSpreadsPlaced() {
        this.netherSpreadsPlaced = true;
        this.data.setDirty();
    }

    public boolean isNetherSpreadsPlaced() {
        return this.netherSpreadsPlaced;
    }

    public void sendJoinRequest(Player requestingPlayer) {
        this.addJoinRequest(requestingPlayer.getGameProfile().getId());
        MutableComponent component = SkyComponents.EVENT_JOIN_REQUEST0.apply(requestingPlayer.getDisplayName());
        component.append(Component.literal("/skyblock team accept " + requestingPlayer.getDisplayName().getString()).setStyle(Style.EMPTY
                .withHoverEvent(InviteCommand.COPY_TEXT)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/skyblock team accept " + requestingPlayer.getDisplayName().getString()))
                .applyFormats(ChatFormatting.UNDERLINE, ChatFormatting.GOLD)));
        component.append(SkyComponents.EVENT_JOIN_REQUEST1);
        this.broadcast(component, Style.EMPTY.applyFormat(ChatFormatting.GOLD));
    }

    public long getCreatedAt() {
        return this.createdAt;
    }

    public long getLastSeen() {
        return this.lastSeen;
    }

    public void setLastSeen(long gameTime) {
        this.lastSeen = gameTime;
        this.data.setDirtySilently();
    }

    public long getLastChanged() {
        return this.lastChanged;
    }

    public void updateLastChanged() {
        this.lastChanged = System.currentTimeMillis();
        this.data.setDirty();
    }

    @Nullable
    public ServerLevel getLevel() {
        return this.data.getLevelFor(this);
    }

    public void broadcast(MutableComponent msg, Style style) {
        if (this.getLevel() == null || this.getLevel().isClientSide) {
            return;
        }

        PlayerList playerList = this.getLevel().getServer().getPlayerList();
        this.players.forEach(uuid -> {
            ServerPlayer player = playerList.getPlayer(uuid);
            if (player != null) {
                MutableComponent component = Component.literal("[" + this.name + "] ").setStyle(Style.EMPTY);
                player.sendSystemMessage(component.append(msg.withStyle(style)));
            }
        });
    }

    @Nonnull
    public CompoundTag serializeNBT() {
        return serializeNBT(null);
    }

    public CompoundTag serializeNBT(@Nullable UUID viewer) {
        return this.serializeNBT(viewer, false);
    }

    public CompoundTag serializeNBT(@Nullable UUID viewer, boolean seeAccess) {
        CompoundTag nbt = new CompoundTag();

        nbt.putUUID(TEAM_ID, this.teamId);
        if (!isSpawn()) nbt.put("protection", this.policy.save(viewer, seeAccess));
        if (!worlds.isEmpty()) {
            CompoundTag settings = new CompoundTag();
            worlds.forEach((key, value) -> settings.put(key.toString(), value.save()));
            nbt.put("world_settings", settings);
        }
        nbt.put(ISLAND, this.island.toTag());
        nbt.putString(NAME, this.name != null ? this.name : "");
        nbt.putBoolean(VISITS, this.allowVisits);
        nbt.putBoolean(ALLOW_JOIN_REQUESTS, this.allowJoinRequests);
        nbt.putBoolean(NETHER_SPREADS_PLACED, this.netherSpreadsPlaced);
        nbt.putLong(CREATED_AT, this.createdAt);
        nbt.putLong(LAST_CHANGED, this.lastChanged);
        nbt.putLong(LAST_SEEN, this.lastSeen);

        ListTag players = new ListTag();
        for (UUID player : this.players) {
            CompoundTag playerTag = new CompoundTag();
            playerTag.putUUID(PLAYER, player);
            players.add(playerTag);
        }

        ListTag spawns = new ListTag();
        for (TemplatesConfig.Spawn spawn : this.possibleSpawns) {
            CompoundTag posTag = WorldUtil.blockPosToTag(spawn.pos());
            posTag.putString(DIRECTION, spawn.direction().name());
            spawns.add(posTag);
        }

        ListTag defaultSpawns = new ListTag();
        for (TemplatesConfig.Spawn spawn : this.defaultPossibleSpawns) {
            CompoundTag posTag = WorldUtil.blockPosToTag(spawn.pos());
            posTag.putString(DIRECTION, spawn.direction().name());
            defaultSpawns.add(posTag);
        }

        ListTag joinRequests = new ListTag();
        for (UUID id : this.joinRequests) {
            CompoundTag idTag = new CompoundTag();
            idTag.putUUID(ID, id);
            joinRequests.add(idTag);
        }

        CompoundTag placedSpreads = new CompoundTag();
        for (Map.Entry<String, Set<PlacedSpread>> entry : this.placedSpreads.entrySet()) {
            ListTag namedSpreads = new ListTag();
            for (PlacedSpread placedSpread : entry.getValue()) {
                CompoundTag tag = new CompoundTag();
                tag.putString(NAME, placedSpread.name());
                tag.put(POS, WorldUtil.blockPosToTag(placedSpread.pos()));
                tag.put(SIZE, WorldUtil.blockPosToTag(placedSpread.size()));
                namedSpreads.add(tag);
            }
            placedSpreads.put(entry.getKey(), namedSpreads);
        }
        nbt.put(PLACED_SPREADS, placedSpreads);

        nbt.put(PLAYERS, players);
        nbt.put(SPAWNS, spawns);
        nbt.put(DEFAULT_SPAWNS, defaultSpawns);
        nbt.put(JOIN_REQUESTS, joinRequests);
        return nbt;
    }

    public void deserializeNBT(CompoundTag nbt) {
        this.teamId = nbt.getUUID(TEAM_ID);
        this.island = IslandPos.fromTag(nbt.getCompound(ISLAND));
        this.name = nbt.getString(NAME);
        this.allowVisits = nbt.getBoolean(VISITS);
        this.allowJoinRequests = nbt.getBoolean(ALLOW_JOIN_REQUESTS);
        this.netherSpreadsPlaced = nbt.getBoolean(NETHER_SPREADS_PLACED);
        this.createdAt = nbt.getLong(CREATED_AT);
        this.lastChanged = nbt.getLong(LAST_CHANGED);
        this.lastSeen = nbt.contains(LAST_SEEN) ? nbt.getLong(LAST_SEEN) : -1;

        ListTag players = nbt.getList(PLAYERS, Tag.TAG_COMPOUND);
        this.players.clear();
        for (Tag player : players) {
            this.players.add(((CompoundTag) player).getUUID(PLAYER));
        }

        if (!isSpawn()) this.policy.load(nbt.getCompound("protection"), this.players);
        worlds.clear();
        CompoundTag settings = nbt.getCompound("world_settings");
        for (String id : settings.getAllKeys()) {
            ResourceLocation key = ResourceLocation.tryParse(id);
            if (!isSpawn() && key != null && teamId.equals(IslandAccess.islandId(key))) {
                worlds.put(key, IslandWorldSettings.load(settings.getCompound(id)));
            }
        }

        this.loadSpawns(nbt);

        ListTag joinRequests = nbt.getList(JOIN_REQUESTS, Tag.TAG_COMPOUND);
        this.joinRequests.clear();
        for (Tag id : joinRequests) {
            this.joinRequests.add(((CompoundTag) id).getUUID(ID));
        }

        CompoundTag placedSpreads = nbt.getCompound(PLACED_SPREADS);
        this.placedSpreads.clear();
        for (String key : placedSpreads.getAllKeys()) {
            ListTag list = placedSpreads.getList(key, Tag.TAG_COMPOUND);
            Set<PlacedSpread> namedSpreads = new HashSet<>();
            for (Tag tag : list) {
                CompoundTag ctag = ((CompoundTag) tag);
                String name = ctag.getString(NAME);
                BlockPos pos = WorldUtil.blockPosFromTag(ctag.getCompound(POS));
                BlockPos size = WorldUtil.blockPosFromTag(ctag.getCompound(SIZE));

                PlacedSpread placedSpread = new PlacedSpread(name, pos, size);
                namedSpreads.add(placedSpread);
            }
            this.placedSpreads.put(key, namedSpreads);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        } else if (!(o instanceof Team)) {
            return false;
        }

        Team team = (Team) o;
        return this.name.equals(team.name) && this.island.equals(team.island);
    }

    @Override
    public int hashCode() {
        int result = this.name.hashCode();
        result = 31 * result * this.island.hashCode();
        return result;
    }

    public record PlacedSpread(String name, BlockPos pos, BlockPos size) {}
}
