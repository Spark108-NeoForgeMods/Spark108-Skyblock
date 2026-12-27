package ru.spark108.skyblock.compat.infiniverse;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.mixin.DimensionManagerAccessor;
import ru.spark108.skyblock.config.common.SpawnConfig;
import ru.spark108.skyblock.config.common.WorldConfig;
import ru.spark108.skyblock.world.presets.SkyblockPreset;
import net.commoble.infiniverse.api.InfiniverseAPI;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;

public class InfiniverseCompat {

    public static final String MODID = "infiniverse";

    public static void enqueueUnloadedDimension(ResourceKey<Level> key) {
        // Infiniverse 2.0.1.0 forces an extra synchronous save in its public method.
        // Only enqueue empty levels. Infiniverse does the final save during unregistration.
        DimensionManagerAccessor manager = (DimensionManagerAccessor) InfiniverseAPI.get();
        manager.spark108$getLevelsPendingUnregistration().add(key);
    }

    public static ServerLevel getOrCreateLevel(final MinecraftServer server, final ResourceKey<Level> levelKey, RegistryAccess registryAccess) {
        LevelStem spawnDimension = InfiniverseCompat.getSpawnDimension(registryAccess);

        if (spawnDimension == null) {
            SkyBlock.getLogger().warn("Configured spawn dimension {} does not exist, using the overworld", SpawnConfig.spawnDimension.location());
            return InfiniverseCompat.getOrCreateOverworldLevel(server, levelKey, registryAccess);
        }

        if (Level.OVERWORLD.equals(SpawnConfig.spawnDimension)) {
            return InfiniverseCompat.getOrCreateOverworldLevel(server, levelKey, registryAccess);
        }

        if (Level.NETHER.equals(SpawnConfig.spawnDimension)) {
            return InfiniverseCompat.getOrCreateNetherLevel(server, levelKey, registryAccess);
        }

        return InfiniverseAPI.get().getOrCreateLevel(server, levelKey, () -> {
            return new LevelStem(spawnDimension.type(), spawnDimension.generator());
        });
    }

    public static ServerLevel getOrCreateOverworldLevel(final MinecraftServer server, final ResourceKey<Level> levelKey, RegistryAccess registryAccess) {
        return InfiniverseAPI.get().getOrCreateLevel(server, levelKey, () -> {
            Registry<DimensionType> dimensionTypes = registryAccess.registryOrThrow(Registries.DIMENSION_TYPE);
            Registry<MultiNoiseBiomeSourceParameterList> noises = registryAccess.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
            Registry<NoiseGeneratorSettings> noiseGeneratorSettings = registryAccess.registryOrThrow(Registries.NOISE_SETTINGS);
            Registry<Biome> biomes = registryAccess.registryOrThrow(Registries.BIOME);

            return new LevelStem(
                    dimensionTypes.getHolderOrThrow(BuiltinDimensionTypes.OVERWORLD),
                    SkyblockPreset.configuredOverworldChunkGenerator(
                            noises.asLookup(),
                            biomes.asLookup(),
                            noiseGeneratorSettings.getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD)
                    )
            );
        });
    }

    public static ServerLevel getOrCreateNetherLevel(final MinecraftServer server, final ResourceKey<Level> levelKey, RegistryAccess registryAccess) {
        return InfiniverseAPI.get().getOrCreateLevel(server, levelKey, () -> {
            Registry<DimensionType> dimensionTypes = registryAccess.registryOrThrow(Registries.DIMENSION_TYPE);
            Registry<MultiNoiseBiomeSourceParameterList> noises = registryAccess.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
            Registry<NoiseGeneratorSettings> noiseGeneratorSettings = registryAccess.registryOrThrow(Registries.NOISE_SETTINGS);
            Registry<Biome> biomes = registryAccess.registryOrThrow(Registries.BIOME);

            return new LevelStem(
                    dimensionTypes.getHolderOrThrow(BuiltinDimensionTypes.NETHER),
                    SkyblockPreset.netherChunkGenerator(noises.asLookup(), noiseGeneratorSettings.asLookup(), biomes.asLookup())
            );
        });
    }

    @Nullable
    private static LevelStem getSpawnDimension(RegistryAccess registryAccess) {
        // Shares its id with Registries.DIMENSION, Infiniverse registers the dimensions it creates here as well
        Registry<LevelStem> levelStems = registryAccess.registryOrThrow(Registries.LEVEL_STEM);

        return levelStems.get(Registries.levelToLevelStem(SpawnConfig.spawnDimension));
    }

    public static boolean useInfiniverse() {
        return WorldConfig.DimensionPerTeam.enabled && ModList.get().isLoaded(MODID);
    }
}
