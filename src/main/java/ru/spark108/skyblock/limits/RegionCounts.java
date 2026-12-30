package ru.spark108.skyblock.limits;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.ChunkStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;

import java.io.*;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiConsumer;
import java.util.function.LongPredicate;

/** Read the persisted snapshot without generating chunks or opening a second writable region cache. */
final class RegionCounts {
    private RegionCounts() {}

    static <T> void scan(Path directory, Map<String, T> watched, BiConsumer<Long, IslandCounts.Tally<T>> accept) throws IOException {
        scan(directory, watched, null, ignored -> false, accept);
    }

    static <T> void scan(Path directory, Map<String, T> watched, ChunkStorage store, LongPredicate loaded,
                         BiConsumer<Long, IslandCounts.Tally<T>> accept) throws IOException {
        if (!Files.isDirectory(directory)) return;
        try (var files = Files.newDirectoryStream(directory, "r.*.*.mca")) {
            for (Path path : files) {
                if (Thread.currentThread().isInterrupted()) return;
                String[] parts = path.getFileName().toString().split("[.]");
                if (parts.length != 4 || !parts[1].matches("-?[0-9]+") || !parts[2].matches("-?[0-9]+")) continue;
                int baseX = Integer.parseInt(parts[1]) * 32;
                int baseZ = Integer.parseInt(parts[2]) * 32;
                try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "r")) {
                    if (file.length() == 0) continue;
                    int[] locations = new int[1024];
                    byte[] header = new byte[4096];
                    file.readFully(header);
                    java.nio.ByteBuffer.wrap(header).asIntBuffer().get(locations);
                    for (int i = 0; i < locations.length; i++) {
                        if (Thread.currentThread().isInterrupted()) return;
                        if (locations[i] == 0) continue;
                        int x = baseX + (i & 31), z = baseZ + (i >>> 5);
                        long key = ChunkPos.asLong(x, z);
                        if (loaded.test(key)) continue;
                        if (store != null) {
                            readQueued(store, key, watched, accept);
                            continue;
                        }
                        if ((locations[i] >>> 8) < 2) throw new IOException("Invalid region offset in " + path);
                        file.seek((long)(locations[i] >>> 8) * 4096);
                        int length = file.readInt() - 1;
                        int codec = file.readUnsignedByte();
                        RegionFileVersion version = RegionFileVersion.fromId(codec & 127);
                        if (version == null || length < 0 || length > (locations[i] & 255) * 4096 - 5) {
                            throw new IOException("Invalid chunk in " + path + " at " + x + "," + z);
                        }
                        InputStream raw;
                        if ((codec & 128) != 0) {
                            raw = Files.newInputStream(directory.resolve("c." + x + "." + z + ".mcc"));
                        } else {
                            byte[] bytes = new byte[length];
                            file.readFully(bytes);
                            raw = new ByteArrayInputStream(bytes);
                        }
                        try (raw; var in = new DataInputStream(new BufferedInputStream(version.wrap(raw)))) {
                            CompoundTag tag = NbtIo.read(in);
                            if (!tag.contains("xPos") || !tag.contains("zPos") || tag.getInt("xPos") != x || tag.getInt("zPos") != z) throw new IOException("Unexpected chunk coordinates in " + path + " at " + x + "," + z + " read " + tag.getInt("xPos") + "," + tag.getInt("zPos"));
                            var counts = count(tag, watched);
                            if (!counts.blocks.isEmpty()) accept.accept(net.minecraft.world.level.ChunkPos.asLong(x, z), counts);
                        }
                    }
                }
            }
        }
    }

    /** The I/O worker serves pending writes even before the region file header contains the chunk. */
    static <T> void readQueued(ChunkStorage store, long key, Map<String, T> watched,
                               BiConsumer<Long, IslandCounts.Tally<T>> accept) throws IOException {
        var pos = new ChunkPos(key);
        try {
            // Closing a dynamic dimension can drop pending reads. Never pin the only reader.
            var saved = store.read(pos).get(30, TimeUnit.SECONDS);
            if (saved.isPresent()) {
                var tally = count(saved.get(), watched);
                if (!tally.blocks.isEmpty()) accept.accept(key, tally);
            }
        } catch (InterruptedException cancelled) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException failure) {
            throw new IOException("Cannot read saved island chunk " + pos, failure);
        }
    }

    static <T> IslandCounts.Tally<T> count(CompoundTag chunk, Map<String, T> watched) {
        IslandCounts.Tally<T> counts = new IslandCounts.Tally<>();
        for (Tag section : chunk.getList("sections", Tag.TAG_COMPOUND)) {
            CompoundTag states = ((CompoundTag)section).getCompound("block_states");
            var palette = states.getList("palette", Tag.TAG_COMPOUND);
            List<T> index = new ArrayList<>(palette.size());
            boolean interesting = false;
            for (int i = 0; i < palette.size(); i++) {
                T block = watched.get(palette.getCompound(i).getString("Name"));
                index.add(block);
                if (block != null) interesting = true;
            }
            if (!interesting) continue;
            if (index.size() == 1) {
                counts.add(index.getFirst(), 4096);
                continue;
            }
            int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(index.size() - 1));
            SimpleBitStorage storage = new SimpleBitStorage(bits, 4096, states.getLongArray("data"));
            int[] frequencies = new int[index.size()];
            storage.getAll(id -> frequencies[id]++);
            for (int id = 0; id < frequencies.length; id++) {
                T block = index.get(id);
                if (block != null && frequencies[id] != 0) counts.add(block, frequencies[id]);
            }
        }
        for (Tag entry : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag be = (CompoundTag)entry;
            if (!"minecraft:piston".equals(be.getString("id"))) continue;
            T moved = watched.get(be.getCompound("blockState").getString("Name"));
            if (moved != null) counts.reserve(new BlockPos(be.getInt("x"), be.getInt("y"), be.getInt("z")), moved);
        }
        return counts;
    }
}
