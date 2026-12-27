package ru.spark108.skyblock.world;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;

import javax.annotation.Nullable;

/** One instance per Level. Only immutable snapshots are published to render worker threads. */
public final class IslandWorldView {
    public interface Owner {
        IslandWorldView spark108$worldView();
    }

    public interface Section {
        void spark108$bindIsland(IslandWorldView world);
    }

    private record Snapshot(IslandWorldSettings settings, @Nullable Holder<Biome> biome,
                            @Nullable PalettedContainerRO<Holder<Biome>> clientPalette) {}

    private volatile Snapshot current = new Snapshot(IslandWorldSettings.DEFAULT, null, null);

    public static IslandWorldView of(Level level) {
        return ((Owner) level).spark108$worldView();
    }

    public IslandWorldSettings settings() {
        return current.settings;
    }

    @Nullable
    public Holder<Biome> biome() {
        return current.biome;
    }

    @Nullable
    public PalettedContainerRO<Holder<Biome>> clientPalette() {
        return current.clientPalette;
    }

    public void apply(Level level, IslandWorldSettings settings) {
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        Holder<Biome> biome = settings.biome() == null ? null
                : registry.getHolder(ResourceKey.create(Registries.BIOME, settings.biome())).orElse(null);
        // Keep the server's serialized section palettes untouched, including edits made with WorldEdit.
        var palette = level.isClientSide && biome != null
                ? new PalettedContainer<>(registry.asHolderIdMap(), biome, PalettedContainer.Strategy.SECTION_BIOMES)
                : null;
        current = new Snapshot(settings, biome, palette);
        level.updateSkyBrightness();
    }
}
