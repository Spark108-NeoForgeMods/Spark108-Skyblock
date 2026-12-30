package ru.spark108.skyblock.limits;

import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.config.common.IslandLevelConfig;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IslandPointsTest {

    @Test
    void unlistedBlocksAreWorthOneHundredthByDefault() {
        int fallback = IslandPoints.hundredths("defaultPoints", IslandLevelConfig.defaultPoints);
        assertEquals(1, fallback);
        assertEquals(1, IslandPoints.value("minecraft:oak_planks", Map.of(), fallback));
        assertEquals(1, IslandPoints.value("test:generator", IslandLevelConfig.blockPoints, fallback));
    }

    @Test
    void configuredValuesUseFullIdsAndExactHundredths() {
        var points = Map.of("test:machine", 75.0, "test:wire", 0.29, "minecraft:cobblestone", 0.0);
        assertEquals(7500, IslandPoints.value("test:machine", points, 4));
        assertEquals(29, IslandPoints.value("test:wire", points, 4));
        assertEquals(4, IslandPoints.value("other:machine", points, 4));
        assertEquals(0, IslandPoints.value("minecraft:cobblestone", points, 4));
        assertEquals(Integer.MAX_VALUE, IslandPoints.hundredths("test:machine", 21474836.47));
    }

    @Test
    void technicalBlocksAreAlwaysExcluded() {
        assertEquals(0, IslandPoints.value("minecraft:fire", Map.of("minecraft:fire", 1.0), 1));
        assertEquals(0, IslandPoints.value("minecraft:nether_portal", Map.of(), 1));
        assertEquals(0, IslandPoints.value("minecraft:end_gateway", Map.of(), 1));
        assertEquals(0, IslandPoints.value("minecraft:barrier", Map.of(), 1));
        assertEquals(0, IslandPoints.value("spark108_skyblock:spawn_block", Map.of(), 1));
    }

    @Test
    void invalidWeightsCannotRoundUpOrOverflow() {
        for (Double points : new Double[]{null, -0.01, 0.009, 1.005, Double.NaN, Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY, 21474836.48, Double.MAX_VALUE}) {
            assertEquals(0, IslandPoints.hundredths("test:block", points), String.valueOf(points));
        }
    }
}
