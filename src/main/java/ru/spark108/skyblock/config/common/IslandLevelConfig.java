package ru.spark108.skyblock.config.common;

import org.moddingx.libx.annotation.config.RegisterConfig;
import org.moddingx.libx.config.Config;
import org.moddingx.libx.config.validate.DoubleRange;
import ru.spark108.skyblock.limits.VanillaIslandPoints;

import java.util.Map;

@RegisterConfig("island_levels")
public class IslandLevelConfig {

    @Config("Points per block without an individual value, including blocks from other mods.")
    @DoubleRange(min = 0, max = Integer.MAX_VALUE / 100.0)
    public static double defaultPoints = 0.01;

    @Config({"The island level is the sum of points for blocks on the island.",
            "Use a full block ID such as minecraft:iron_block or modid:machine. Set a value to 0 to exclude a block.",
            "Use 0 to 21474836.47 points with at most two decimal places. Invalid values count as zero.",
            "Air, liquids, fire, portals, technical blocks and temporary piston parts are never counted."})
    public static Map<String, Double> blockPoints = VanillaIslandPoints.defaults();
}
