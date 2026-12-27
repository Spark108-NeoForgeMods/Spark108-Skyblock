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
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.protection.IslandAccess;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import java.util.function.ToIntBiFunction;

@EventBusSubscriber(modid = SkyBlock.MOD_ID)
public final class IslandCounts {
    private record Key(ResourceLocation dimension, long chunk) {
        static Key of(ServerLevel level, ChunkPos pos) { return new Key(level.dimension().location(), pos.toLong()); }
    }

    static final class Tally<T> {
        final Map<T, Integer> blocks = new IdentityHashMap<>();
        final Map<Long, T> moving = new HashMap<>();

        void add(T block, int delta) {
            if (blocks.merge(block, delta, Integer::sum) <= 0) blocks.remove(block);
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
    private static Map<Block, BlockLimit> rules = Map.of();
    private static ExecutorService reader;
    private static Future<?> scan;
    private static int generation;
    private static boolean pending;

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
        LIVE.clear();
        CHUNKS.clear();
        TOTALS.clear();
        TOUCHED.clear();
        pending = false;
        scan = null;
    }

    /** A cap change only needs a fresh immutable rule set when the block types are unchanged. */
    public static void updateRules(MinecraftServer server) {
        rules = Map.copyOf(LimitRules.all(server));
    }

    public static void recount(MinecraftServer server) {
        int pass = ++generation;
        if (scan != null) scan.cancel(true);
        updateRules(server);
        CHUNKS.clear();
        TOTALS.clear();
        TOUCHED.clear();
        pending = !rules.isEmpty();
        if (!pending) return;
        Map<String, Block> watched = new HashMap<>();
        rules.keySet().forEach(b -> watched.put(BuiltInRegistries.BLOCK.getKey(b).toString(), b));
        Path root = server.getWorldPath(LevelResource.ROOT).resolve("dimensions").resolve(SkyBlock.MOD_ID);
        Set<ResourceLocation> dimensions = new HashSet<>();
        for (Team team : SkyblockSavedData.get(server.overworld()).getTeams()) {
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
        scan = reader.submit(() -> {
            try {
                Map<Key, Tally<Block>> snapshot = new HashMap<>();
                for (var dimension : dimensions) {
                    if (Thread.currentThread().isInterrupted()) return;
                    RegionCounts.scan(root.resolve(dimension.getPath()).resolve("region"), watched, stores.get(dimension),
                            chunk -> loaded.contains(new Key(dimension, chunk)),
                            (chunk, tally) -> snapshot.put(new Key(dimension, chunk), tally));
                }
                server.execute(() -> {
                    if (pass != generation) return;
                    snapshot.forEach((key, tally) -> {
                        if (!TOUCHED.contains(key)) replace(key, tally);
                    });
                    pending = false;
                    TOUCHED.clear();
                    SkyBlock.getLogger().info("Island block census completed for {} limited blocks", watched.size());
                });
            } catch (Exception error) {
                if (!Thread.currentThread().isInterrupted()) {
                    SkyBlock.getLogger().error("Island census failed. New placements remain paused until /skyblock limits recount", error);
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
            if (!rules.isEmpty()) index(key, chunk);
        }
    }

    @SubscribeEvent
    public static void unload(ChunkEvent.Unload event) {
        if (event.getChunk() instanceof LevelChunk chunk && chunk.getLevel() instanceof ServerLevel level) {
            LIVE.remove(Key.of(level, chunk.getPos()), chunk);
        }
    }

    private static void index(Key key, LevelChunk chunk) {
        Tally<Block> count = new Tally<>();
        for (var section : chunk.getSections()) {
            if (section.hasOnlyAir() || !section.maybeHas(state -> rules.containsKey(state.getBlock()))) continue;
            section.getStates().count((state, number) -> {
                if (rules.containsKey(state.getBlock()) && number > 0) count.add(state.getBlock(), number);
            });
        }
        for (var entity : chunk.getBlockEntities().values()) {
            if (entity instanceof PistonMovingBlockEntity piston && rules.containsKey(piston.getMovedState().getBlock())) {
                count.reserve(entity.getBlockPos(), piston.getMovedState().getBlock());
            }
        }
        if (pending) TOUCHED.add(key);
        replace(key, count);
    }

    private static void replace(Key key, Tally<Block> tally) {
        Tally<Block> old = CHUNKS.remove(key);
        if (old == null && tally.blocks.isEmpty()) return;
        Tally<Block> total = TOTALS.computeIfAbsent(IslandAccess.islandId(key.dimension), id -> new Tally<>());
        if (old != null) old.blocks.forEach((block, count) -> total.add(block, -count));
        if (!tally.blocks.isEmpty()) {
            CHUNKS.put(key, tally);
            tally.blocks.forEach(total::add);
        }
    }

    public static int used(MinecraftServer server, Team team, Block block) {
        return pending ? -1 : amount(TOTALS.get(team.getId()), block);
    }

    public static int used(ServerLevel level, ChunkPos pos, Block block) {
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
        if (rules.isEmpty() || from == to) return true;
        if (!rules.containsKey(from) && !rules.containsKey(to) && from != Blocks.MOVING_PISTON) return true;
        Key key = Key.of(level, new ChunkPos(pos));
        Tally<Block> chunk = CHUNKS.get(key);
        if (from == Blocks.MOVING_PISTON && chunk != null) from = chunk.moving.getOrDefault(pos.asLong(), from);
        if (from != to && !level.restoringBlockSnapshots && !allows(level, team, pos, to)) return false;
        if (chunk != null) chunk.moving.remove(pos.asLong());
        if (from == to) return true;
        if (pending) TOUCHED.add(key);
        if (chunk == null) chunk = CHUNKS.computeIfAbsent(key, k -> new Tally<>());
        Tally<Block> total = TOTALS.computeIfAbsent(team.getId(), id -> new Tally<>());
        if (rules.containsKey(from)) {
            chunk.add(from, -1);
            total.add(from, -1);
        }
        if (rules.containsKey(to)) {
            chunk.add(to, 1);
            total.add(to, 1);
        }
        if (chunk.blocks.isEmpty()) CHUNKS.remove(key);
        return true;
    }

    public static void reserve(ServerLevel level, PistonMovingBlockEntity piston) {
        Block moved = piston.getMovedState().getBlock();
        if (!rules.containsKey(moved)) return;
        UUID id = IslandAccess.islandId(level.dimension().location());
        if (id == null) return;
        BlockPos pos = piston.getBlockPos();
        Key key = Key.of(level, new ChunkPos(pos));
        Tally<Block> tally = CHUNKS.computeIfAbsent(key, k -> new Tally<>());
        Block old = tally.moving.get(pos.asLong());
        tally.reserve(pos, moved);
        Tally<Block> total = TOTALS.computeIfAbsent(id, k -> new Tally<>());
        if (old != null) total.add(old, -1);
        total.add(moved, 1);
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
