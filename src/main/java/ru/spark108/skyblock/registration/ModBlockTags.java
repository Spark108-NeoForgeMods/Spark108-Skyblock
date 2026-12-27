package ru.spark108.skyblock.registration;

import ru.spark108.skyblock.SkyBlock;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

public class ModBlockTags {

    public static final TagKey<Block> ADDITIONAL_VALID_SPAWN = BlockTags.create(SkyBlock.getInstance().resource("additional_valid_spawn"));
    public static final TagKey<Block> PREVENT_SCHEDULED_TICK = BlockTags.create(SkyBlock.getInstance().resource("prevent_scheduled_tick"));
}
