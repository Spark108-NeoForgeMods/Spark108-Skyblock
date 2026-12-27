package ru.spark108.skyblock.registration;

import com.mojang.serialization.MapCodec;
import ru.spark108.skyblock.world.chunkgenerators.SkyblockEndChunkGenerator;
import ru.spark108.skyblock.world.chunkgenerators.SkyblockNoiseBasedChunkGenerator;
import org.moddingx.libx.annotation.registration.RegisterClass;

@RegisterClass(registry = "CHUNK_GENERATOR")
public class ModChunkGenerators {

    public static final MapCodec<SkyblockNoiseBasedChunkGenerator> noiseBased = SkyblockNoiseBasedChunkGenerator.CODEC;
    public static final MapCodec<SkyblockEndChunkGenerator> theEnd = SkyblockEndChunkGenerator.CODEC;
}
