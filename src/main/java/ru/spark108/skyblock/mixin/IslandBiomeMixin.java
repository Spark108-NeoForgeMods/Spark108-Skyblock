package ru.spark108.skyblock.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import ru.spark108.skyblock.world.IslandWorldView;

import javax.annotation.Nullable;

@Mixin(LevelChunkSection.class)
abstract class IslandBiomeMixin implements IslandWorldView.Section {
    @Unique @Nullable private IslandWorldView spark108$island;
    @Unique private boolean spark108$editingBiomes;

    @Override
    public void spark108$bindIsland(IslandWorldView world) {
        spark108$island = world;
    }

    // /fillbiome copies every unchanged cell through getNoiseBiome. Preserve the underlying
    // palette while rebuilding a section so a partial edit cannot bake in the island override.
    @WrapMethod(method = "fillBiomesFromNoise")
    private void spark108$editOriginalBiomes(BiomeResolver resolver, Climate.Sampler sampler, int x, int y, int z,
                                            Operation<Void> original) {
        boolean previous = spark108$editingBiomes;
        spark108$editingBiomes = true;
        try {
            original.call(resolver, sampler, x, y, z);
        } finally {
            spark108$editingBiomes = previous;
        }
    }

    @ModifyReturnValue(method = "getNoiseBiome", at = @At("RETURN"))
    private Holder<Biome> spark108$biome(Holder<Biome> original) {
        Holder<Biome> biome = spark108$island == null || spark108$editingBiomes ? null : spark108$island.biome();
        return biome == null ? original : biome;
    }

    // Chunk renderers also read the palette directly. Never replace the saved server palette.
    @ModifyReturnValue(method = "getBiomes", at = @At("RETURN"))
    private PalettedContainerRO<Holder<Biome>> spark108$clientBiomes(PalettedContainerRO<Holder<Biome>> original) {
        var palette = spark108$island == null ? null : spark108$island.clientPalette();
        return palette == null ? original : palette;
    }
}
