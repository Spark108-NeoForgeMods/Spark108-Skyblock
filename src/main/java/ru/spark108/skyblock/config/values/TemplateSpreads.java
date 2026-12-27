package ru.spark108.skyblock.config.values;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import ru.spark108.skyblock.spreads.GroupWeightedSpreadEntry;
import ru.spark108.skyblock.spreads.SingleSpreadEntry;

import java.util.List;

public record TemplateSpreads(List<Either<SingleSpreadEntry, GroupWeightedSpreadEntry>> spreads) {

    public static final Codec<TemplateSpreads> CODEC = Codec.either(SingleSpreadEntry.CODEC, GroupWeightedSpreadEntry.CODEC).listOf()
            .xmap(TemplateSpreads::new, TemplateSpreads::spreads);
    public static final TemplateSpreads EMPTY = new TemplateSpreads(List.of());
}
