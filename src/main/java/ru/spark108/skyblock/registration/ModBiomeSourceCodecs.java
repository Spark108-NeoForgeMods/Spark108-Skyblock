package ru.spark108.skyblock.registration;

import com.mojang.serialization.MapCodec;
import ru.spark108.skyblock.world.biomesource.CustomMultiNoiseBiomeSource;
import ru.spark108.skyblock.world.biomesource.SkyBiomeSource;
import org.moddingx.libx.annotation.registration.RegisterClass;

@RegisterClass(registry = "BIOME_SOURCE")
public class ModBiomeSourceCodecs {

    public static final MapCodec<SkyBiomeSource> sky = SkyBiomeSource.CODEC;
    public static final MapCodec<CustomMultiNoiseBiomeSource> skyOverworld = CustomMultiNoiseBiomeSource.CODEC;
}
