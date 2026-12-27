package ru.spark108.skyblock.config.common;

import com.google.common.collect.Maps;
import ru.spark108.skyblock.world.flat.FlatLayers;
import net.minecraft.Util;
import net.minecraft.world.level.Level;
import org.moddingx.libx.annotation.config.RegisterConfig;
import org.moddingx.libx.config.Config;
import org.moddingx.libx.config.validate.IntRange;
import org.moddingx.libx.util.data.ResourceList;

import java.util.Map;

@RegisterConfig("world")
public class WorldConfig {

    @Config({"A list of biomes for each dimension.",
            "You can not use this for the end dimension. The end dimension will always have it's five biomes.",
            "Overworld has all oceans by default because animals cannot spawn in these biomes.",
            "A list of biomes will be generated at \"config/spark108_skyblock/data/biomes.txt\" each time joining a world.",
            "These are resource lists. See https://moddingx.org/libx/org/moddingx/libx/util/data/ResourceList.html#use_resource_lists_in_configs"})
    public static Map<String, ResourceList> biomes = Util.make(Maps.newHashMap(), map -> {
        map.put(Level.OVERWORLD.location().toString(), new ResourceList(false, b -> b.parse("minecraft:*ocean*")));
        map.put(Level.NETHER.location().toString(), ResourceList.DENY_LIST);
    });

    @Config("Should a surface be generated in the dimensions? [default: false]")
    public static boolean surface = false;

    @Config({"The block settings for generating the different dimensions surfaces.", "Same format as flat world generation settings (blocks only)"})
    public static Map<String, FlatLayers> surfaceSettings = Util.make(Maps.newHashMap(), map -> {
        map.put(Level.OVERWORLD.location().toString(), FlatLayers.of("minecraft:bedrock,2*minecraft:dirt,minecraft:grass_block"));
        map.put(Level.NETHER.location().toString(), FlatLayers.EMPTY);
        map.put(Level.END.location().toString(), FlatLayers.EMPTY);
    });

    @Config({"A list of carvers for each dimension.",
            "A list of carvers will be generated at \"config/spark108_skyblock/data/carvers.txt\" each time joining a world.",
            "These are resource lists. See https://moddingx.org/libx/org/moddingx/libx/util/data/ResourceList.html#use_resource_lists_in_configs"})
    public static Map<String, ResourceList> carvers = Util.make(Maps.newHashMap(), map -> {
        map.put(Level.OVERWORLD.location().toString(), ResourceList.ALLOW_LIST);
        map.put(Level.NETHER.location().toString(), ResourceList.ALLOW_LIST);
        map.put(Level.END.location().toString(), ResourceList.ALLOW_LIST);
    });

    @Config("Sea level in world [default: 63]")
    public static int seaHeight = 63;

    @Config({"Distance between islands in overworld [default: 8192]"})
    @IntRange(min = 64, max = 29999900)
    public static int islandDistance = 8192;

    @Config("Prevent scheduled ticks after generating the island")
    public static boolean preventScheduledTicks = true;

    @Config("Rescue players falling into the void onto a glass block at the lowest build height. [default: true]")
    public static boolean voidProtection = true;

    @Config("If a player is leaving a team, it will teleported to overworld spawn instead of spawn island.")
    public static boolean leaveToOverworld = false;

    public static class DimensionPerTeam {

        @Config({"Each island has its own dimension by default. Without Infiniverse, new worlds use shared dimensions.",
                "- https://www.curseforge.com/minecraft/mc-mods/infiniverse",
                "- https://modrinth.com/mod/infiniverse"})
        public static boolean enabled = true;

        @Config({"Should each team get its own overworld? If disabled, the vanilla overworld is shared with everyone.",
                "Always enabled if the spawn dimension is minecraft:overworld."})
        public static boolean overworld = false;

        @Config({"Should each team get its own nether? If disabled, the vanilla nether is shared with everyone.",
                "Always enabled if the spawn dimension is minecraft:the_nether."})
        public static boolean nether = false;

        @Config("Idle ticks before unloading empty team dimensions. Set to 0 to disable.")
        @IntRange(min = 0)
        public static int idleTimeout = 72000;

        @Config("Ticks between checks for idle team dimensions.")
        @IntRange(min = 20)
        public static int unloadCheckInterval = 6000;
    }
}
