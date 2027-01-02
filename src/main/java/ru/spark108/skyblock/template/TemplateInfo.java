package ru.spark108.skyblock.template;

import ru.spark108.skyblock.config.common.TemplatesConfig;
import ru.spark108.skyblock.config.values.providers.SpawnsProvider;
import ru.spark108.skyblock.config.values.providers.SpreadsProvider;
import ru.spark108.skyblock.config.values.providers.SurroundingBlocksProvider;
import net.minecraft.core.BlockPos;

public record TemplateInfo(String name, String desc, String file, SpawnsProvider spawns, BlockPos offset,
                           SurroundingBlocksProvider surroundingBlocks, SpreadsProvider spreads,
                           boolean allowPaletteSelection, String permissionDescription, double price, String currency) {

    public TemplateInfo {
        if (!Double.isFinite(price) || price < 0) throw new IllegalArgumentException("Invalid template price: " + name);
        currency = currency.strip();
        if (currency.isEmpty() || currency.length() > 128) throw new IllegalArgumentException("Invalid template currency: " + name);
    }

    public TemplateInfo(String name, String desc, String file, SpawnsProvider spawns, BlockPos offset,
                        SurroundingBlocksProvider surroundingBlocks, SpreadsProvider spreads, boolean allowPaletteSelection) {
        this(name, desc, file, spawns, offset, surroundingBlocks, spreads, allowPaletteSelection, "", 0, "auto");
    }

    public TemplateInfo(String name, String file, SpawnsProvider spawns) {
        this(name, "", file, spawns, new BlockPos(TemplatesConfig.defaultOffset, 0, TemplatesConfig.defaultOffset), new SurroundingBlocksProvider.Reference("default"), new SpreadsProvider.Reference("default"), true);
    }

    public TemplateInfo(String name, String file, SpawnsProvider spawns, BlockPos offset) {
        this(name, "", file, spawns, offset, new SurroundingBlocksProvider.Reference("default"), new SpreadsProvider.Reference("default"), true);
    }
}
