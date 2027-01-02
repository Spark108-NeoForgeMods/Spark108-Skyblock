package ru.spark108.skyblock.config.common;

import ru.spark108.skyblock.config.SpawnSettings;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.moddingx.libx.config.Config;
import org.moddingx.libx.config.validate.IntRange;

public class SpawnConfig {

    @Config("The radius to find a valid spawn if no given spawn is valid")
    @IntRange(min = 0)
    public static int radiusToFindValidSpawn = 50;

    @Config({"The dimension the islands will be generated in."})
    public static ResourceKey<Level> spawnDimension = Level.OVERWORLD;

    @Config({"If set to true, the first island will not be generated at 0 ~ 0, but start with the next coordinate.",
            "Useful if end dimension is used for spawns."})
    public static boolean skipCenterIslandCreation = false;

    public static class Height {

        @Config({"set:",
                "   Uses the bottom height of the 'range' setting",
                "range_top:",
                "   Searches from the top position down to the bottom position for a valid spawn.",
                "   If no valid position was found, the top position will be used.",
                "range_bottom:",
                "   Searches from the top position down to the bottom position for a valid spawn.",
                "   If no valid position was found, the bottom position will be used."})
        public static SpawnSettings.Type heightCalculationType = SpawnSettings.Type.SET;

        @Config({"You can set a range from minY to maxY. minY is the bottom spawn position. maxY is the top spawn dimension.",
                "If you set the spawn height type to \"set\", the bottom value will be used for a set height. " +
                        "Otherwise, the height will be calculated."})
        public static SpawnSettings.Range range = new SpawnSettings.Range(64, 319);

        @Config({"If the spawn height calculation type is set to \"range\", this offset will be used to slightly move the spawn height in any direction.",
                "Negative values go down, positive values go up."})
        public static int offset = 0;
    }
}
