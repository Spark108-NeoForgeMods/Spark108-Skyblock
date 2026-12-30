package ru.spark108.skyblock.limits;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.moddingx.libx.event.ConfigLoadedEvent;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.config.common.IslandLevelConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.protection.IslandAccess;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.ToIntBiFunction;

@EventBusSubscriber(modid = SkyBlock.MOD_ID)
public final class IslandCounts {
    private record Key(ResourceLocation dimension, long chunk) {
        static Key of(ServerLevel level, ChunkPos pos) { return new Key(level.dimension().location(), pos.toLong()); }
    }

    static final class Tally<T> {
        final Map<T, Integer> blocks = new IdentityHashMap<>(2);
        long points;
        final Map<Long, T> moving = new HashMap<>();

        void add(T block, int delta) {
            if (blocks.merge(block, delta, Integer::sum) <= 0) blocks.remove(block);
        }

        // Only quotas and individually priced blocks need counts. The rest contribute to the sum.
        Tally<T> summarize(Map<T, Integer> weights, Set<T> counted) {
            Tally<T> result = new Tally<>();
            blocks.forEach((block, count) -> result.adjust(block, count, weights, counted));
            result.moving.putAll(moving);
            return result;
        }

        void adjust(T block, int count, Map<T, Integer> weights, Set<T> counted) {
            points += (long) count * weights.getOrDefault(block, 0);
            if (counted.contains(block)) add(block, count);
        }

        boolean empty() {
            return points == 0 && blocks.isEmpty() && moving.isEmpty();
        }

        void reserve(BlockPos pos, T block) {
            T old = moving.put(pos.asLong(), block);
            if (old != null) add(old, -1);
            add(block, 1);
        }
    }

    // Only the server thread mutates these maps. The reader builds a detached snapshot.
    private static final Map<Key, LevelChunk> LIVE = new HashMap<>();
    private static final Map<Key, Tally<Block>> CHUNKS = new HashMap<>();
    private static final Map<UUID, Tally<Block>> TOTALS = new HashMap<>();
    private static final Set<Key> TOUCHED = new HashSet<>();
    // Unload fires before the asynchronous save. Retain the position until a census sees its region entry.
    private static final Set<Key> RECENT_UNLOADS = new HashSet<>();
    private static final Set<UUID> DIRTY = new HashSet<>();
    private static Map<Block, Integer> weights = Map.of();
    private static Map<Block, ResourceLocation> named = Map.of();
    private static Set<Block> counted = Set.of();
    private static Map<Block, BlockLimit> rules = Map.of();
    private static ExecutorService reader;
    private static Future<?> scan;
    private static int generation;
    private static boolean pending;
    private static boolean available;
    private static boolean syncAll;

    private IslandCounts() {}

    @SubscribeEvent
    public static void start(ServerStartedEvent event) {
        reader = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("SkyBlock island census").factory());
        recount(event.getServer());
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        generation++;
        if (reader != null) reader.shutdownNow();
        reader = null;
        rules = Map.of();
        weights = Map.of();
        named = Map.of();
        counted = Set.of();
        available = false;
        syncAll = false;
        DIRTY.clear();
        LIVE.clear();
        RECENT_UNLOADS.clear();
        CHUNKS.clear();
        TOTALS.clear();
        TOUCHED.clear();
        pending = false;
        scan = null;
    }

    @SubscribeEvent
    public static void onConfigChange(ConfigLoadedEvent event) {
        if (event.getConfigClass() != IslandLevelConfig.class || event.getReason() == ConfigLoadedEvent.LoadReason.SHADOW) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) server.execute(() -> {
            if (reader != null) recount(server);
        });
    }

    /** Zero when the current snapshot is ready, -1 while counting, -2 when unavailable. */
    public static int status() {
        return !available ? -2 : pending ? -1 : 0;
    }

    /** Points in hundredths, or the negative census status. */
    public static long score(UUID teamId) {
        int status = status();
        if (status < 0) return status;
        var total = TOTALS.get(teamId);
        return total == null ? 0 : total.points;
    }

    /** Server thread. The total and its breakdown come from the same census and live changes. */
    public static IslandScore breakdown(UUID teamId) {
        long score = score(teamId);
        var total = TOTALS.get(teamId);
        if (score <= 0 || total == null) return new IslandScore(score, 0, List.of());
        return IslandScore.from(score, total.blocks, weights, named);
    }

    @SubscribeEvent
    public static void syncScores(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if ((!syncAll && DIRTY.isEmpty()) || server.getTickCount() % 20 != 0) return;
        var data = SkyblockSavedData.get(server.overworld());
        for (var player : server.getPlayerList().getPlayers()) {
            UUID id = data.getOrCreateMetaInfo(player).getTeamId();
            if (syncAll || DIRTY.contains(id)) {
                Team team = data.getTeam(id);
                if (team != null) SkyBlock.getNetwork().syncIslandLevel(player, team);
            }
            UUID current = IslandAccess.islandId(player.level().dimension().location());
            if (current != null && !current.equals(id) && (syncAll || DIRTY.contains(current))) {
                Team team = data.getTeam(current);
                if (team != null) SkyBlock.getNetwork().syncIslandLevel(player, team);
            }
        }
        syncAll = false;
        DIRTY.clear();
    }

    /** A cap change only needs a fresh immutable rule set when the block types are unchanged. */
    public static void updateRules(MinecraftServer server) {
        rules = Map.copyOf(LimitRules.all(server));
    }

    /** Keep the dimension's chunk storage open until the background reader finishes. */
    public static boolean isScanning() {
        return scan != null && !scan.isDone();
    }

    public static void recount(MinecraftServer server) {
        int pass = ++generation;
        if (scan != null) scan.cancel(true);
        updateRules(server);
        CHUNKS.clear();
        TOTALS.clear();
        TOUCHED.clear();
        var data = SkyblockSavedData.get(server.overworld());
        available = data.hasSeparateIslandWorlds();
        weights = available ? IslandPoints.weights() : Map.of();
        Map<Block, ResourceLocation> names = new IdentityHashMap<>();
        for (Block block : weights.keySet()) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (IslandLevelConfig.blockPoints.containsKey(id.toString())) names.put(block, id);
        }
        named = Map.copyOf(names);
        Set<Block> individual = new HashSet<>(rules.keySet());
        individual.addAll(named.keySet());
        counted = Set.copyOf(individual);
        syncAll = true;
        pending = !rules.isEmpty() || !weights.isEmpty();
        if (!pending) return;
        // A cancelled reader must not observe the new pass's config.
        var passWeights = weights;
        var passCounted = counted;
        var limited = rules.keySet();
        Map<String, Block> watched = new HashMap<>();
        limited.forEach(b -> watched.put(BuiltInRegistries.BLOCK.getKey(b).toString(), b));
        passWeights.keySet().forEach(b -> watched.put(BuiltInRegistries.BLOCK.getKey(b).toString(), b));
        Path root = server.getWorldPath(LevelResource.ROOT).resolve("dimensions").resolve(SkyBlock.MOD_ID);
        Set<ResourceLocation> dimensions = new HashSet<>();
        for (Team team : data.getTeams()) {
            if (team.isSpawn()) continue;
            dimensions.add(team.getTeamMainLevelKey().location());
            dimensions.add(team.getTeamOverworldLevelKey().location());
            dimensions.add(team.getTeamNetherLevelKey().location());
        }
        // Live dimensions can be saving while the census runs. Use Minecraft's I/O queue for them.
        Map<ResourceLocation, net.minecraft.server.level.ChunkMap> stores = new HashMap<>();
        for (ServerLevel level : server.getAllLevels()) {
            stores.put(level.dimension().location(), level.getChunkSource().chunkMap);
        }
        LIVE.forEach(IslandCounts::index);
        Set<Key> loaded = Set.copyOf(LIVE.keySet());
        Set<Key> unindexed = new HashSet<>(RECENT_UNLOADS);
        scan = reader.submit(() -> {
            try {
                Map<Key, Tally<Block>> snapshot = new HashMap<>();
                Set<Key> indexed = new HashSet<>();
                BiConsumer<Key, Tally<Block>> accept = (key, tally) ->
                        snapshot.put(key, tally.summarize(passWeights, passCounted));
                for (var dimension : dimensions) {
                    if (Thread.currentThread().isInterrupted()) return;
                    RegionCounts.scan(root.resolve(dimension.getPath()).resolve("region"), watched, stores.get(dimension),
                            chunk -> {
                                Key key = new Key(dimension, chunk);
                                if (unindexed.remove(key)) indexed.add(key);
                                return loaded.contains(key);
                            }, (chunk, tally) -> accept.accept(new Key(dimension, chunk), tally));
                }
                // A just-created chunk can be absent even from the first region header. Read by position
                // through the live world's I/O queue, without generating a chunk or waiting on the tick thread.
                for (Key key : unindexed) {
                    if (Thread.currentThread().isInterrupted()) return;
                    var store = stores.get(key.dimension);
                    if (store == null || !dimensions.contains(key.dimension)) indexed.add(key);
                    else RegionCounts.readQueued(store, key.chunk, watched, (chunk, tally) -> accept.accept(key, tally));
                }
                if (Thread.currentThread().isInterrupted()) return;
                server.execute(() -> {
                    if (pass != generation) return;
                    RECENT_UNLOADS.removeAll(indexed);
                    snapshot.forEach((key, tally) -> {
                        if (!TOUCHED.contains(key)) replace(key, tally);
                    });
                    pending = false;
                    TOUCHED.clear();
                    syncAll = true;
                    SkyBlock.getLogger().info("Island census completed for {} limited and {} scored block types", limited.size(), passWeights.size());
                });
            } catch (Exception error) {
                if (!Thread.currentThread().isInterrupted()) {
                    server.execute(() -> {
                        if (pass != generation) return;
                        available = false;
                        syncAll = true;
                        SkyBlock.getLogger().error("Island census failed. Limited placements remain paused until /skyblock limits recount", error);
                    });
                }
            }
        });
    }

    @SubscribeEvent
    public static void load(ChunkEvent.Load event) {
        if (event.getChunk() instanceof LevelChunk chunk && chunk.getLevel() instanceof ServerLevel level
                && IslandAccess.isIsland(level.dimension().location())) {
            Key key = Key.of(level, chunk.getPos());
            LIVE.put(key, chunk);
            RECENT_UNLOADS.remove(key);
            if (!rules.isEmpty() || !weights.isEmpty()) index(key, chunk);
        }
    }

    @SubscribeEvent
    public static void unload(ChunkEvent.Unload event) {
        if (event.getChunk() instanceof LevelChunk chunk && chunk.getLevel() instanceof ServerLevel level) {
            Key key = Key.of(level, chunk.getPos());
            if (!LIVE.remove(key, chunk)) return;
            // Do not retain coordinates of empty chunks explored beyond the island.
            if (CHUNKS.containsKey(key) || chunk.isUnsaved() && chunk.getHighestFilledSectionIndex() >= 0) {
                RECENT_UNLOADS.add(key);
            }
        }
    }

    private static boolean tracked(Block block) {
        return weights.containsKey(block) || rules.containsKey(block);
    }

    private static void index(Key key, LevelChunk chunk) {
        Tally<Block> count = new Tally<>();
        for (var section : chunk.getSections()) {
            if (section.hasOnlyAir() || !section.maybeHas(state -> tracked(state.getBlock()))) continue;
            section.getStates().count((state, number) -> {
                if (tracked(state.getBlock()) && number > 0) count.add(state.getBlock(), number);
            });
        }
        for (var entity : chunk.getBlockEntities().values()) {
            if (entity instanceof PistonMovingBlockEntity piston && tracked(piston.getMovedState().getBlock())) {
                count.reserve(entity.getBlockPos(), piston.getMovedState().getBlock());
            }
        }
        if (pending) TOUCHED.add(key);
        replace(key, count.summarize(weights, counted));
    }

    private static void replace(Key key, Tally<Block> tally) {
        Tally<Block> old = CHUNKS.remove(key);
        if (old == null && tally.empty()) return;
        UUID teamId = IslandAccess.islandId(key.dimension);
        Tally<Block> total = TOTALS.computeIfAbsent(teamId, id -> new Tally<>());
        long delta = tally.points - (old == null ? 0 : old.points);
        total.points += delta;
        if (delta != 0 && !pending) DIRTY.add(teamId);
        if (old != null) old.blocks.forEach((block, count) -> total.add(block, -count));
        if (!tally.empty()) {
            CHUNKS.put(key, tally);
            tally.blocks.forEach(total::add);
        }
    }

    /** Negative counts distinguish an ongoing census (-1) from unavailable island data (-2). */
    public static int used(MinecraftServer server, Team team, Block block) {
        if (!available) return -2;
        return pending ? -1 : amount(TOTALS.get(team.getId()), block);
    }

    public static int used(ServerLevel level, ChunkPos pos, Block block) {
        if (!available) return -2;
        return pending ? -1 : amount(CHUNKS.get(Key.of(level, pos)), block);
    }

    private static int amount(Tally<Block> count, Block block) {
        return count == null ? 0 : count.blocks.getOrDefault(block, 0);
    }

    public static boolean allows(ServerLevel level, Team team, BlockPos pos, Block block) {
        BlockLimit limit = rules.get(block);
        if (limit == null) return true;
        return !pending && (limit.chunk() < 0 || used(level, new ChunkPos(pos), block) < limit.chunk())
                && (limit.island() < 0 || used(level.getServer(), team, block) < limit.island());
    }

    public static boolean change(ServerLevel level, Team team, BlockPos pos, Block from, Block to) {
        if (from == to || (!tracked(from) && !tracked(to) && from != Blocks.MOVING_PISTON)) return true;
        Key key = Key.of(level, new ChunkPos(pos));
        Tally<Block> chunk = CHUNKS.get(key);
        if (from == Blocks.MOVING_PISTON && chunk != null) from = chunk.moving.getOrDefault(pos.asLong(), from);
        if (from != to && !level.restoringBlockSnapshots && !allows(level, team, pos, to)) return false;
        if (chunk != null) chunk.moving.remove(pos.asLong());
        if (from == to) return true;
        if (pending) TOUCHED.add(key);
        if (chunk == null) {
            if (!tracked(to)) return true;
            from = null;
            chunk = CHUNKS.computeIfAbsent(key, k -> new Tally<>());
        }
        transition(team.getId(), chunk, from, to);
        if (chunk.empty()) CHUNKS.remove(key);
        return true;
    }

    private static void transition(UUID id, Tally<Block> chunk, Block from, Block to) {
        if (from == to) return;
        Tally<Block> total = TOTALS.computeIfAbsent(id, k -> new Tally<>());
        long before = total.points;
        if (from != null && tracked(from)) {
            chunk.adjust(from, -1, weights, counted);
            total.adjust(from, -1, weights, counted);
        }
        if (tracked(to)) {
            chunk.adjust(to, 1, weights, counted);
            total.adjust(to, 1, weights, counted);
        }
        if (before != total.points && !pending) DIRTY.add(id);
    }

    public static void reserve(ServerLevel level, PistonMovingBlockEntity piston) {
        Block moved = piston.getMovedState().getBlock();
        if (!tracked(moved)) return;
        UUID id = IslandAccess.islandId(level.dimension().location());
        if (id == null) return;
        BlockPos pos = piston.getBlockPos();
        Key key = Key.of(level, new ChunkPos(pos));
        Tally<Block> tally = CHUNKS.computeIfAbsent(key, k -> new Tally<>());
        Block old = tally.moving.put(pos.asLong(), moved);
        transition(id, tally, old, moved);
        if (pending) TOUCHED.add(key);
    }

    public static boolean canMove(ServerLevel level, List<BlockPos> sources, Direction direction) {
        return canMove(sources, direction, pos -> level.getBlockState(pos).getBlock(), rules, pending,
                (chunk, block) -> used(level, chunk, block));
    }

    static <T> boolean canMove(List<BlockPos> sources, Direction direction, Function<BlockPos, T> blockAt,
            Map<T, BlockLimit> rules, boolean pending, ToIntBiFunction<ChunkPos, T> used) {
        if (rules.isEmpty()) return true;
        Map<T, Map<ChunkPos, Integer>> deltas = new HashMap<>();
        for (BlockPos source : sources) {
            T block = blockAt.apply(source);
            if (!rules.containsKey(block)) continue;
            if (pending) return false;
            var chunks = deltas.computeIfAbsent(block, b -> new HashMap<>());
            chunks.merge(new ChunkPos(source), -1, Integer::sum);
            chunks.merge(new ChunkPos(source.relative(direction)), 1, Integer::sum);
        }
        for (var entry : deltas.entrySet()) {
            int cap = rules.get(entry.getKey()).chunk();
            if (cap < 0) continue;
            for (var delta : entry.getValue().entrySet()) {
                if (delta.getValue() > 0 && used.applyAsInt(delta.getKey(), entry.getKey()) + delta.getValue() > cap) return false;
            }
        }
        return true;
    }
}
