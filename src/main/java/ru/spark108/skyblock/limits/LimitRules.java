package ru.spark108.skyblock.limits;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nonnull;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** One rule set per server save. Retain registry IDs if a mod is temporarily absent. */
public final class LimitRules extends SavedData {
    private static final String NAME = "spark108_skyblock/limits";
    private static final Factory<LimitRules> FACTORY = new Factory<>(LimitRules::new, LimitRules::load);
    private final Map<String, BlockLimit> rules = new TreeMap<>();
    private Map<Block, BlockLimit> active = Map.of();

    private LimitRules() {}

    private static LimitRules get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    public static Map<Block, BlockLimit> all(MinecraftServer server) {
        return get(server).active;
    }

    static boolean set(MinecraftServer server, Block block, BlockLimit value) {
        LimitRules data = get(server);
        String id = BuiltInRegistries.BLOCK.getKey(block).toString();
        BlockLimit old = data.rules.getOrDefault(id, BlockLimit.NONE);
        if (old.equals(value)) return false;
        if (value.equals(BlockLimit.NONE)) data.rules.remove(id);
        else data.rules.put(id, value);
        data.refresh();
        data.setDirty();
        // Changes to the cap alone cannot affect the number of blocks already placed.
        if (old.equals(BlockLimit.NONE) || value.equals(BlockLimit.NONE)) IslandCounts.recount(server);
        else IslandCounts.updateRules(server);
        return true;
    }

    static boolean supported(Block block) {
        return block != null && !block.defaultBlockState().isAir()
                && !(block instanceof net.minecraft.world.level.block.LiquidBlock)
                && block != net.minecraft.world.level.block.Blocks.MOVING_PISTON
                && block != net.minecraft.world.level.block.Blocks.PISTON_HEAD;
    }

    private void refresh() {
        Map<Block, BlockLimit> snapshot = new LinkedHashMap<>();
        rules.forEach((name, value) -> BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(name))
                .filter(LimitRules::supported)
                .ifPresent(block -> snapshot.put(block, value)));
        active = Collections.unmodifiableMap(snapshot);
    }

    private static LimitRules load(CompoundTag root, HolderLookup.Provider provider) {
        LimitRules data = new LimitRules();
        CompoundTag blocks = root.getCompound("blocks");
        for (String name : blocks.getAllKeys()) {
            ResourceLocation key = ResourceLocation.tryParse(name);
            if (key == null) continue;
            CompoundTag entry = blocks.getCompound(name);
            int chunk = entry.contains("chunk", Tag.TAG_INT) ? entry.getInt("chunk") : -1;
            int island = entry.contains("island", Tag.TAG_INT) ? entry.getInt("island") : -1;
            if (chunk < -1 || island < -1 || (chunk == -1 && island == -1)) continue;
            data.rules.put(key.toString(), new BlockLimit(chunk, island));
        }
        data.refresh();
        return data;
    }

    @Nonnull
    @Override
    public CompoundTag save(@Nonnull CompoundTag root, @Nonnull HolderLookup.Provider provider) {
        CompoundTag blocks = new CompoundTag();
        rules.forEach((name, limit) -> {
            CompoundTag entry = new CompoundTag();
            entry.putInt("chunk", limit.chunk());
            entry.putInt("island", limit.island());
            blocks.put(name, entry);
        });
        root.put("blocks", blocks);
        return root;
    }
}
