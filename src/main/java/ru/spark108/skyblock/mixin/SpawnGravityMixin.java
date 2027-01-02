package ru.spark108.skyblock.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.SpawnProtection;

@Mixin({FallingBlock.class, PointedDripstoneBlock.class, ScaffoldingBlock.class})
abstract class SpawnGravityMixin {
    // FallingBlockEntity.fall removes the source before posting the entity spawn event.
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void spark108$beforeFall(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (SpawnProtectionConfig.blockAutomation && SpawnProtection.active(level, pos)) ci.cancel();
    }
}
