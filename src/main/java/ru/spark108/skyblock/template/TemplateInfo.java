package ru.spark108.skyblock.template;

import ru.spark108.skyblock.config.common.TemplatesConfig;
import ru.spark108.skyblock.config.values.providers.SpawnsProvider;
import ru.spark108.skyblock.config.values.providers.SpreadsProvider;
import ru.spark108.skyblock.config.values.providers.SurroundingBlocksProvider;
import net.minecraft.core.BlockPos;

public record TemplateInfo(String name, String desc, String file, SpawnsProvider spawns, BlockPos offset,
                           SurroundingBlocksProvider surroundingBlocks, SpreadsProvider spreads,
                           boolean allowPaletteSelection) {

    public TemplateInfo(String name, String file, SpawnsProvider spawns) {
        this(name, "", file, spawns, new BlockPos(TemplatesConfig.defaultOffset, 0, TemplatesConfig.defaultOffset), new SurroundingBlocksProvider.Reference("default"), new SpreadsProvider.Reference("default"), true);
    }

    public TemplateInfo(String name, String file, SpawnsProvider spawns, BlockPos offset) {
        this(name, "", file, spawns, offset, new SurroundingBlocksProvider.Reference("default"), new SpreadsProvider.Reference("default"), true);
    }
}
