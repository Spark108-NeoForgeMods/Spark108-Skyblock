package ru.spark108.skyblock.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import ru.spark108.skyblock.world.IslandWorldView;

@Mixin(Level.class)
abstract class IslandSkyMixin implements LevelAccessor, IslandWorldView.Owner {
    @Unique private final IslandWorldView spark108$worldView = new IslandWorldView();

    @Override
    public IslandWorldView spark108$worldView() {
        return spark108$worldView;
    }

    // Override only the sun angle. Both clock APIs, moon phases and network time remain physical.
    @Override
    public float getTimeOfDay(float partialTick) {
        var settings = spark108$worldView.settings();
        return settings.time() < 0 ? LevelAccessor.super.getTimeOfDay(partialTick)
                : dimensionType().timeOfDay(settings.skyTime(dayTime()));
    }

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z) {
        Holder<Biome> override = spark108$worldView.biome();
        return override != null ? override : LevelAccessor.super.getNoiseBiome(x, y, z);
    }
}
