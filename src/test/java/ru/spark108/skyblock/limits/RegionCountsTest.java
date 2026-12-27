package ru.spark108.skyblock.limits;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RegionCountsTest {
    private static final String MACHINE = "test:machine";
    private static final String PIPE = "test:pipe";
    private static final Map<String, String> WATCHED = Map.of(MACHINE, MACHINE, PIPE, PIPE);

    @Test
    void sumsSingleValueSectionsAndDifferentStatesOfOneBlock() {
        var states = palette("minecraft:air", MACHINE, PIPE, MACHINE);
        states.getList("palette", Tag.TAG_COMPOUND).getCompound(3).put("Properties", property("facing", "north"));
        long[] data = new long[256];
        data[0] = 0x3211L;
        states.putLongArray("data", data);
        var tag = chunk(0, 0, states, palette(PIPE), palette("test:unlimited"));
        var counts = RegionCounts.count(tag, WATCHED);
        assertEquals(2, counts.blocks.size());
        assertEquals(3, counts.blocks.get(MACHINE));
        assertEquals(4097, counts.blocks.get(PIPE));
    }

    @Test
    void readsNonStraddlingPaletteIndicesAndIgnoresPadding() {
        for (int bits : new int[]{4, 5, 6, 7, 8, 9, 12}) {
            int watchedIndex = bits == 4 ? 1 : 1 << (bits - 1);
            String[] ids = new String[watchedIndex + 1];
            for (int i = 0; i < watchedIndex; i++) ids[i] = "test:block_" + i;
            ids[watchedIndex] = MACHINE;
            var states = palette(ids);
            int perLong = 64 / bits;
            long[] data = new long[(4096 + perLong - 1) / perLong];
            for (int position : new int[]{0, perLong - 1, perLong, 4095}) {
                data[position / perLong] |= (long) watchedIndex << ((position % perLong) * bits);
            }
            if (4096 % perLong != 0) {
                data[data.length - 1] |= (long) watchedIndex << ((4096 % perLong) * bits);
            }
            states.putLongArray("data", data);
            var counts = RegionCounts.count(chunk(0, 0, states), WATCHED);
            assertEquals(4, counts.blocks.get(MACHINE), "bits = " + bits);
        }
    }

    @Test
    void restoresTheReservationOfASavedMovingPiston() {
        var tag = chunk(-1, 0, palette("minecraft:air"));
        var entities = new ListTag();
        var piston = property("id", "minecraft:piston");
        piston.put("blockState", property("Name", MACHINE));
        piston.putInt("x", -1);
        piston.putInt("y", -32);
        piston.putInt("z", 4);
        entities.add(piston);
        var unrelated = piston.copy();
        unrelated.putString("id", "test:unrelated");
        unrelated.putInt("z", 5);
        entities.add(unrelated);
        tag.put("block_entities", entities);
        var counts = RegionCounts.count(tag, WATCHED);
        assertEquals(1, counts.blocks.get(MACHINE));
        assertEquals(MACHINE, counts.moving.get(BlockPos.asLong(-1, -32, 4)));
        assertEquals(1, counts.moving.size());
    }

    @Test
    void scansCompressedAndExternalChunksInANegativeRegion(@TempDir Path directory) throws IOException {
        Path path = directory.resolve("r.-2.1.mca");
        try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "rw")) {
            write(file, directory, 2, 1, false, chunk(-33, 37, palette(MACHINE)));
            write(file, directory, 3, 2, true, chunk(-62, 63, palette(PIPE)));
            write(file, directory, 4, 3, false, chunk(-63, 33, palette("minecraft:air")));
            write(file, directory, 5, 4, false, chunk(-64, 32, palette(MACHINE), palette(PIPE)));
        }
        Map<Long, IslandCounts.Tally<String>> found = new HashMap<>();
        RegionCounts.scan(directory, WATCHED, found::put);
        assertEquals(3, found.size());
        assertEquals(4096, found.get(ChunkPos.asLong(-33, 37)).blocks.get(MACHINE));
        assertEquals(4096, found.get(ChunkPos.asLong(-62, 63)).blocks.get(PIPE));
        assertEquals(2, found.get(ChunkPos.asLong(-64, 32)).blocks.size());
    }

    @Test
    void rejectsMisdirectedChunkAndInvalidAllocation(@TempDir Path directory) throws IOException {
        Path path = directory.resolve("r.0.0.mca");
        try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "rw")) {
            write(file, directory, 2, 3, false, chunk(32, 0, palette(MACHINE)));
        }
        assertThrows(IOException.class, () -> RegionCounts.scan(directory, WATCHED, (key, tally) -> fail()));
        try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "rw")) {
            file.seek(8192);
            file.writeInt(4096);
        }
        assertThrows(IOException.class, () -> RegionCounts.scan(directory, WATCHED, (key, tally) -> fail()));
    }

    private static CompoundTag property(String name, String value) {
        var tag = new CompoundTag();
        tag.putString(name, value);
        return tag;
    }

    private static CompoundTag palette(String... names) {
        var palette = new ListTag();
        for (String name : names) palette.add(property("Name", name));
        var states = new CompoundTag();
        states.put("palette", palette);
        return states;
    }

    private static CompoundTag chunk(int x, int z, CompoundTag... states) {
        var tag = new CompoundTag();
        tag.putInt("xPos", x);
        tag.putInt("zPos", z);
        var sections = new ListTag();
        for (var state : states) {
            var section = new CompoundTag();
            section.putByte("Y", (byte) (sections.size() - 4));
            section.put("block_states", state);
            sections.add(section);
        }
        tag.put("sections", sections);
        return tag;
    }

    private static void write(RandomAccessFile file, Path directory, int sector, int codec, boolean external,
            CompoundTag tag) throws IOException {
        int x = tag.getInt("xPos"), z = tag.getInt("zPos");
        var buffer = new ByteArrayOutputStream();
        try (var output = new DataOutputStream(RegionFileVersion.fromId(codec).wrap(buffer))) {
            NbtIo.write(tag, output);
        }
        assertTrue(buffer.size() <= 4091);
        file.seek(((x & 31) + (z & 31) * 32L) * 4);
        file.writeInt((sector << 8) | 1);
        file.setLength((sector + 1L) * 4096);
        file.seek(sector * 4096L);
        file.writeInt(external ? 1 : buffer.size() + 1);
        file.writeByte(external ? codec | 128 : codec);
        if (external) Files.write(directory.resolve("c." + x + "." + z + ".mcc"), buffer.toByteArray());
        else file.write(buffer.toByteArray());
    }
}
