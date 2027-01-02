package ru.spark108.skyblock.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.effects.ReplaceBlock;
import net.minecraft.world.item.enchantment.effects.ReplaceDisk;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.SpawnProtection;

@Mixin({ReplaceDisk.class, ReplaceBlock.class})
abstract class SpawnEnchantmentMixin {
    // Frost Walker writes each block directly. Check the actual target and the item's owner,
    // since the entity affected by an enchantment can be a different player.
    @WrapOperation(method = "apply", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean spark108$beforeReplace(ServerLevel level, BlockPos pos, BlockState replacement, Operation<Boolean> original,
                                           ServerLevel source, int enchantmentLevel, EnchantedItemInUse item) {
        if (SpawnProtection.active(level, pos)
                && (SpawnProtectionConfig.blockPlacement || SpawnProtectionConfig.blockFluids
                    && (!level.getFluidState(pos).isEmpty() || !replacement.getFluidState().isEmpty()))
                && !(item.owner() instanceof Player player && SpawnProtection.bypass(player))) {
            return false;
        }
        return original.call(level, pos, replacement);
    }
}
