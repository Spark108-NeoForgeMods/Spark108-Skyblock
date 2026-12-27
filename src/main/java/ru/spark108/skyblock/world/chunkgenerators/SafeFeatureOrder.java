package ru.spark108.skyblock.world.chunkgenerators;

import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FeatureSorter;
import ru.spark108.skyblock.SkyBlock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

final class SafeFeatureOrder {

    private SafeFeatureOrder() {}

    static List<FeatureSorter.StepFeatureData> resolve(Supplier<List<FeatureSorter.StepFeatureData>> vanilla,
            BiomeSource biomeSource, Function<Holder<Biome>, BiomeGenerationSettings> settings, ResourceKey<Level> dimension) {
        try {
            return vanilla.get();
        } catch (IllegalStateException error) {
            if (error.getMessage() == null || !error.getMessage().startsWith("Feature order cycle found")) {
                throw error;
            }
            SkyBlock.getLogger().warn("Using stable feature order in {}: {}", dimension.location(), error.getMessage());
        }

        return orderedSteps(biomeSource.possibleBiomes().stream()
                .sorted(Comparator.comparing(SafeFeatureOrder::biomeName))
                .map(holder -> settings.apply(holder).features())
                .toList()).stream()
                .map(features -> new FeatureSorter.StepFeatureData(features, Util.createIndexIdentityLookup(features)))
                .toList();
    }

    static <T> List<List<T>> orderedSteps(List<List<HolderSet<T>>> biomes) {
        int stepCount = biomes.stream().mapToInt(List::size).max().orElse(0);

        List<List<T>> result = new ArrayList<>(stepCount);
        for (int step = 0; step < stepCount; step++) {
            // The index lookup uses identity. Equal but separately registered features need separate indices.
            Set<T> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            List<T> features = new ArrayList<>();
            for (List<HolderSet<T>> steps : biomes) {
                if (step < steps.size()) {
                    steps.get(step).stream().map(Holder::value).filter(seen::add).forEach(features::add);
                }
            }

            result.add(List.copyOf(features));
        }
        return List.copyOf(result);
    }

    private static String biomeName(Holder<Biome> biome) {
        return biome.unwrapKey()
                .map(key -> key.location().toString())
                .orElse("");
    }
}
