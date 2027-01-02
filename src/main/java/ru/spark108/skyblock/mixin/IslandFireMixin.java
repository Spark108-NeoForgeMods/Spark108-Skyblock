package ru.spark108.skyblock.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.spark108.skyblock.config.common.ProtectionConfig;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.protection.SpawnProtection;

@Mixin(FireBlock.class)
abstract class IslandFireMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void spark108$fireTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        var team = ProtectionConfig.enabled ? IslandAccess.team(level) : null;
        if (team != null && !team.policy().enabled("fire_spread")
                || SpawnProtectionConfig.blockFire && SpawnProtection.active(level, pos)) {
            level.scheduleTick(pos, state.getBlock(), 40);
            ci.cancel();
        }
    }

    // Outside flames can burn adjacent blocks or ignite empty cells inside the spawn boundary.
    @Inject(method = "checkBurnOut", at = @At("HEAD"), cancellable = true)
    private void spark108$beforeBurn(Level world, BlockPos pos, int chance, RandomSource random, int age,
                                      Direction face, CallbackInfo ci) {
        if (world instanceof ServerLevel level && SpawnProtectionConfig.blockFire
                && SpawnProtection.active(level, pos)) ci.cancel();
    }

    @Inject(method = "getIgniteOdds(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)I",
            at = @At("HEAD"), cancellable = true)
    private void spark108$beforeIgnition(LevelReader world, BlockPos pos, CallbackInfoReturnable<Integer> ci) {
        if (world instanceof ServerLevel level && SpawnProtectionConfig.blockFire
                && SpawnProtection.active(level, pos)) ci.setReturnValue(0);
    }
}
