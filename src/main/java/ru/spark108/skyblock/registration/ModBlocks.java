package ru.spark108.skyblock.registration;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.blocks.SpawnBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.moddingx.libx.annotation.registration.RegisterClass;

@RegisterClass(registry = "BLOCK")
public class ModBlocks {

    public static final Block spawnBlock = new SpawnBlock(SkyBlock.getInstance(), BlockBehaviour.Properties.of().noCollission().instabreak());
}
