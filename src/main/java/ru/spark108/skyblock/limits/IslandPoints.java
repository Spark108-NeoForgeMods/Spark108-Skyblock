package ru.spark108.skyblock.limits;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import org.slf4j.LoggerFactory;
import ru.spark108.skyblock.config.common.IslandLevelConfig;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public final class IslandPoints {
    private static final Set<String> TECHNICAL_BLOCKS = Set.of(
            "minecraft:barrier", "minecraft:bubble_column", "minecraft:chain_command_block",
            "minecraft:command_block", "minecraft:end_gateway", "minecraft:end_portal",
            "minecraft:fire", "minecraft:frosted_ice", "minecraft:jigsaw", "minecraft:light",
            "minecraft:nether_portal", "minecraft:repeating_command_block", "minecraft:soul_fire",
            "minecraft:structure_block", "minecraft:structure_void", "spark108_skyblock:spawn_block");

    private IslandPoints() {}

    /** Resolve positive weights in hundredths of a point on the server thread before scanning chunks. */
    public static Map<Block, Integer> weights() {
        int fallback = hundredths("defaultPoints", IslandLevelConfig.defaultPoints);
        Map<String, Double> prices = IslandLevelConfig.blockPoints;
        Map<Block, Integer> weights = new HashMap<>();
        BuiltInRegistries.BLOCK.entrySet().forEach(entry -> {
            Block block = entry.getValue();
            if (!LimitRules.supported(block)) return;
            int points = value(entry.getKey().location().toString(), prices, fallback);
            if (points > 0) weights.put(block, points);
        });
        return Map.copyOf(weights);
    }

    static int value(String id, Map<String, Double> prices, int fallback) {
        if (TECHNICAL_BLOCKS.contains(id)) return 0;
        return prices.containsKey(id) ? hundredths(id, prices.get(id)) : fallback;
    }

    static int hundredths(String key, Double points) {
        if (points != null && Double.isFinite(points) && points >= 0) {
            try {
                return BigDecimal.valueOf(points).movePointRight(2).intValueExact();
            } catch (ArithmeticException ignored) {
                // More than two decimal places or outside the supported integer range.
            }
        }
        LoggerFactory.getLogger(IslandPoints.class).warn("Invalid island points for {} ({}), using zero", key, points);
        return 0;
    }
}
