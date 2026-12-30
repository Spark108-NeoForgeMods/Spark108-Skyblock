package ru.spark108.skyblock.limits;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class IslandScoreTest {
    @Test
    void fallbackIsOneSumEvenWhenPriceMatchesOrAQuotaExists() {
        var raw = new IslandCounts.Tally<String>();
        raw.add("stone", 150);
        raw.add("dirt", 5);
        raw.add("unpriced", 7);
        raw.add("limited", 2);
        raw.add("zero", 1);
        var weights = Map.of("stone", 2, "dirt", 1, "limited", 1, "unpriced", 1);
        var counted = Set.of("stone", "dirt", "limited", "zero");
        var named = Map.of("stone", ResourceLocation.parse("minecraft:stone"),
                "dirt", ResourceLocation.parse("minecraft:dirt"), "zero", ResourceLocation.parse("test:zero"));
        var tally = raw.summarize(weights, counted);
        var result = IslandScore.from(tally.points, tally.blocks, weights, named);
        assertEquals(314, result.total());
        assertEquals(9, result.other());
        assertEquals(2, result.entries().size());
        assertEquals(300, result.entries().getFirst().points());
        assertEquals(5, result.entries().getLast().points());
        assertEquals(result.total(), result.other() + result.entries().stream().mapToLong(IslandScore.Line::points).sum());

        tally.adjust("stone", -150, weights, counted);
        tally.adjust("dirt", -5, weights, counted);
        tally.adjust("unpriced", 3, weights, counted);
        result = IslandScore.from(tally.points, tally.blocks, weights, named);
        assertEquals(12, result.other());
        assertEquals(result.total(), result.other());
        assertTrue(result.entries().isEmpty());
    }

    @Test
    void equalContributionsHaveStableOrderAndLargePointValuesStayExact() {
        var first = ResourceLocation.parse("test:a");
        var last = ResourceLocation.parse("test:b");
        var result = IslandScore.from(8_000_000_000L, Map.of(1, 4, 2, 2),
                Map.of(1, 1_000_000_000, 2, 2_000_000_000), Map.of(1, last, 2, first));
        assertEquals(0, result.other());
        assertEquals(first, result.entries().getFirst().block());
        assertEquals(last, result.entries().getLast().block());
        assertEquals(4_000_000_000L, result.entries().getFirst().points());
    }

    @Test
    void vanillaTableCoversTheMinecraft1211BlockList() {
        // Avoid bootstrapping a game registry in the unit test. Two field names differ from their IDs.
        var ids = Arrays.stream(Blocks.class.getDeclaredFields())
                .filter(field -> Modifier.isStatic(field.getModifiers()) && field.getType() == Block.class)
                .map(field -> field.getName().toLowerCase(Locale.ROOT))
                .map(name -> switch (name) {
                    case "potted_azalea", "potted_flowering_azalea" -> name + "_bush";
                    default -> name;
                }).map(name -> "minecraft:" + name)
                .collect(Collectors.toSet());
        var values = VanillaIslandPoints.defaults();
        assertEquals(1060, ids.size());
        assertEquals(ids, values.keySet());
        values.forEach((key, value) -> {
            assertTrue(value >= 0);
            assertEquals(value, IslandPoints.hundredths(key, value) / 100.0, key);
        });
        assertEquals(0.0, values.get("minecraft:water"));
        assertEquals(0.01, values.get("minecraft:dirt"));
        assertEquals(0.02, values.get("minecraft:stone"));
        assertEquals(50.0, values.get("minecraft:diamond_block"));
        assertTrue(values.get("minecraft:netherite_block") > values.get("minecraft:diamond_block"));
    }

    @Test
    void scoresDoNotDependOnQuotasAndFreeBlocksCanStillBeLimited() {
        var raw = new IslandCounts.Tally<String>();
        raw.add("stone", 150);
        raw.add("machine", 2);
        raw.add("free", 1);
        var weights = Map.of("stone", 2, "machine", 155);
        var limited = Set.of("machine", "free");
        var chunk = raw.summarize(weights, limited);
        assertEquals(610L, chunk.points);
        assertEquals(Map.of("machine", 2, "free", 1), chunk.blocks);
        var noLimits = raw.summarize(weights, Set.of());
        assertEquals(chunk.points, noLimits.points);
        assertFalse(noLimits.empty());
        assertTrue(noLimits.blocks.isEmpty());
        chunk.adjust("stone", -150, weights, limited);
        chunk.adjust("machine", -2, weights, limited);
        assertEquals(0L, chunk.points);
        assertFalse(chunk.empty());
        chunk.adjust("free", -1, weights, limited);
        assertTrue(chunk.empty());
    }

    @Test
    void outstandingPistonMovesAreScoredOnceEvenWithoutALimit() {
        var raw = new IslandCounts.Tally<String>();
        raw.reserve(BlockPos.ZERO, "stone");
        raw.reserve(BlockPos.ZERO, "stone");
        raw.reserve(BlockPos.ZERO, "diamond");
        var chunk = raw.summarize(Map.of("stone", 2, "diamond", 5000), Set.of());
        assertEquals(5000L, chunk.points);
        assertEquals("diamond", chunk.moving.get(BlockPos.ZERO.asLong()));
    }

    @Test
    void usesLongProductsAndExactHundredths() {
        var raw = new IslandCounts.Tally<String>();
        raw.add("section", 4096);
        raw.add("custom", 101);
        var weights = Map.of("section", Integer.MAX_VALUE, "custom", 1);
        var chunk = raw.summarize(weights, Set.of());
        assertEquals(4096L * Integer.MAX_VALUE + 101, chunk.points);
        chunk.adjust("section", -4096, weights, Set.of());
        for (int i = 0; i < 101; i++) chunk.adjust("custom", -1, weights, Set.of());
        assertTrue(chunk.empty());
    }
}
