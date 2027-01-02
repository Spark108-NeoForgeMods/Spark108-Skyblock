package ru.spark108.skyblock.protection;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;

import java.util.List;

public final class SpawnMechanisms {
    private SpawnMechanisms() {}

    // Filter the vanilla detection query, including repeat ticks. Returning zero candidates lets
    // the block turn off normally when the last permitted player leaves a crowded plate or wire.
    public static List<? extends Entity> triggers(List<? extends Entity> entities, Level level, BlockPos pos) {
        if (entities.isEmpty() || !SpawnProtectionConfig.blockAutomation || !SpawnProtection.active(level, pos)) {
            return entities;
        }
        var id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock());
        if (SpawnProtectionConfig.allowedBlocks.test(id)) return entities;
        return entities.stream().filter(entity -> entity instanceof Player player && SpawnProtection.bypass(player)).toList();
    }
}
